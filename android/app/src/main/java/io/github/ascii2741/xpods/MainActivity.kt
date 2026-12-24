/*
    Xpods - your AirPods, fully featured on Android
    Copyright (C) 2026 ASCII2741 and Xpods contributors
    See THIRD_PARTY_NOTICES.md for the original 2025 notice.

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/

@file:OptIn(ExperimentalEncodingApi::class)

package io.github.ascii2741.xpods

// import io.github.ascii2741.xpods.screens.Onboarding
//import dagger.hilt.android.AndroidEntryPoint
import android.Manifest
import android.app.NotificationManager
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Context.MODE_PRIVATE
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import kotlinx.coroutines.launch
import io.github.ascii2741.xpods.data.AirPodsNotifications
import io.github.ascii2741.xpods.data.ControlCommandRepository
import io.github.ascii2741.xpods.presentation.navigation.NavigationRoot
import io.github.ascii2741.xpods.presentation.theme.XpodsTheme
import io.github.ascii2741.xpods.presentation.viewmodel.AirPodsViewModel
import io.github.ascii2741.xpods.services.AirPodsService
import io.github.ascii2741.xpods.utils.PlatformProbes
import io.github.ascii2741.xpods.utils.XposedState
import kotlin.io.encoding.ExperimentalEncodingApi

lateinit var serviceConnection: ServiceConnection

/** True from bindService until the matching unbind; onStop and onDestroy both unbind, only one may. */
private var serviceBound = false

/** Set once the release notes were seen. Names the version that the list in Updates.kt is about. */
private const val RELEASE_NOTES_SHOWN_KEY = "release_notes_shown_2.0"

/**
 * Intent extra that opens one screen once the app is past onboarding: "camera", "heart_rate",
 * "find" or "privacy". Sent by the Quick Settings camera tile, the launcher shortcuts and the
 * heart-rate and left-behind notifications.
 */
const val EXTRA_OPEN_SCREEN = "io.github.ascii2741.xpods.OPEN_SCREEN"

//@AndroidEntryPoint
// An opt-in rather than the @ExperimentalMaterial3Api marker itself: the marker made every
// reference to MainActivity (tiles, widgets, notification intents) need an opt-in of its own.
@OptIn(ExperimentalMaterial3Api::class)
class MainActivity : ComponentActivity() {
    companion object {
        init {
            if (XposedState.isAvailable && XposedState.bluetoothScopeEnabled) {
                System.loadLibrary("l2c_fcr_hook")
            }
        }
    }

    /** The [EXTRA_OPEN_SCREEN] value still to be opened; NavigationRoot clears it once handled. */
    private val openScreen = mutableStateOf<String?>(null)

    /** onStop ended a binding that onRestart has to make again. */
    private var bindAgain = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // A recreated activity (rotation, process restore) does not open the screen again.
        if (savedInstanceState == null) {
            openScreen.value = intent?.getStringExtra(EXTRA_OPEN_SCREEN)
        }

        // Debug builds log platform capabilities (speech, TTS, translation, Health Connect, ...)
        // under the XpodsProbe tag so device runs can check them without extra tooling.
        if (BuildConfig.DEBUG) lifecycleScope.launch { PlatformProbes.run(applicationContext) }

        setContent {
            XpodsTheme {
//                For demo screenshots
//                val windowInsetsController = WindowCompat.getInsetsController(window, window.decorView)
//                windowInsetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
//                windowInsetsController.hide(WindowInsetsCompat.Type.statusBars())

                Main(openScreen = openScreen)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openScreen.value = intent.getStringExtra(EXTRA_OPEN_SCREEN)
    }

    override fun onRestart() {
        super.onRestart()
        // Without the Bluetooth permission the service runs only while it is bound: it ended in
        // onStop, and the view model needs the new one.
        if (bindAgain) {
            bindService(Intent(this, AirPodsService::class.java), serviceConnection, BIND_AUTO_CREATE)
            serviceBound = true
        }
    }

    override fun onResume() {
        super.onResume()
        // Opening the app ends the limit that "Volume control is paused" reports.
        getSystemService(NotificationManager::class.java).cancel(4)
        // Tells the service about a permission that was just granted, and that the user is here:
        // Android limits a service that was started in the background. Not on the first resume,
        // because Main, which is composed after it, starts the service itself.
        if (serviceBound && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) {
            runCatching { startForegroundService(Intent(this, AirPodsService::class.java)) }
                .onFailure { Log.w("MainActivity", "Service not started: ${it.javaClass.simpleName}") }
        }
    }

    override fun onDestroy() {
        unbindAirPodsService()
        sendBroadcast(Intent(AirPodsNotifications.DISCONNECT_RECEIVERS).setPackage(packageName))
        super.onDestroy()
    }

    override fun onStop() {
        bindAgain = serviceBound
        unbindAirPodsService()
        super.onStop()
    }

    private fun unbindAirPodsService() {
        if (!serviceBound) return
        serviceBound = false
        try {
            unbindService(serviceConnection)
            Log.d("MainActivity", "Unbound service")
        } catch (e: Exception) {
            Log.e("MainActivity", "Error while unbinding service: $e")
        }
    }
}

@SuppressLint("MissingPermission", "InlinedApi", "UnspecifiedRegisterReceiverFlag")
@OptIn(ExperimentalPermissionsApi::class, ExperimentalMaterial3Api::class)
@Composable
fun Main(openScreen: MutableState<String?> = remember { mutableStateOf<String?>(null) }) {
    val context = LocalContext.current
    val sharedPreferences = context.getSharedPreferences("settings", MODE_PRIVATE)

    val airPodsService = remember { mutableStateOf<AirPodsService?>(null) }

    val airPodsViewModel: AirPodsViewModel = viewModel()

    LaunchedEffect(Unit) {
        if (BuildConfig.PLAY_BUILD) {
            val now = System.currentTimeMillis()
            val firstConn =
                sharedPreferences.getLong("first_connection_successful_time", 0L)

            val alreadyPrompted =
                sharedPreferences.getBoolean("review_prompted", false)

            val oneDay = 24 * 60 * 60 * 1000L

            if (
                firstConn != 0L &&
                !alreadyPrompted &&
                (now - firstConn) > oneDay
            ) {
                ReviewPrompt.launch(context as? Activity ?: return@LaunchedEffect)

                sharedPreferences.edit {
                    putBoolean("review_prompted", true)
                }
            }
        }
    }

    val onboardingComplete = sharedPreferences.getBoolean("onboarding_complete", false)
    val releaseNotesShown = sharedPreferences.getBoolean(RELEASE_NOTES_SHOWN_KEY, false)

    fun bindService() {
        // A connectedDevice foreground service cannot start without BLUETOOTH_CONNECT.
        // Binding stays unconditional: the app's own uid always passes the service's permission check.
        if (context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) {
            context.startForegroundService(Intent(context, AirPodsService::class.java))
        }
        serviceConnection = object: ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                val binder = service as AirPodsService.LocalBinder
                val service = binder.getService()
                airPodsService.value = service
                airPodsViewModel.init(
                    service = service,
                    controlRepo = ControlCommandRepository(service.aacpManager),
                    sharedPreferences = context.getSharedPreferences("settings", MODE_PRIVATE),
                    appContext = context.applicationContext
                )

                if (!sharedPreferences.contains("first_connection_successful_time")) {
                    sharedPreferences.edit {
                        putLong("first_connection_successful_time", System.currentTimeMillis())
                    }
                }
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                airPodsService.value = null
                // Rebind so onServiceConnected re-initialises the view model with the new instance.
                context.bindService(
                    Intent(context, AirPodsService::class.java),
                    this,
                    Context.BIND_AUTO_CREATE
                )
            }
        }

        context.bindService(
            Intent(context, AirPodsService::class.java),
            serviceConnection,
            Context.BIND_AUTO_CREATE
        )
        // Unbind later whatever bindService returned, as its documentation asks.
        serviceBound = true
    }

    if (onboardingComplete) {
        bindService()
    }

    DeepLinkNavigationRoot(
        openScreen = openScreen,
        showReleaseNotes = onboardingComplete && !releaseNotesShown,
        updatesShown = { sharedPreferences.edit { putBoolean(RELEASE_NOTES_SHOWN_KEY, true) } },
        showOnboarding = !onboardingComplete,
        onboardingComplete = {
            sharedPreferences.edit {
                putBoolean("onboarding_complete", true)
                // Nothing is new to someone who has just installed the app.
                putBoolean(RELEASE_NOTES_SHOWN_KEY, true)
            }
            bindService()
        },
        airPodsViewModel = airPodsViewModel
    )
}

/**
 * [NavigationRoot] with the deep-link value read here, in this function's own recompose scope.
 * [Main] binds the service in its body, so it must not read [openScreen] itself: a new
 * [EXTRA_OPEN_SCREEN] would recompose it and bind the service a second time.
 */
@Composable
private fun DeepLinkNavigationRoot(
    openScreen: MutableState<String?>,
    showReleaseNotes: Boolean,
    updatesShown: () -> Unit,
    showOnboarding: Boolean,
    onboardingComplete: () -> Unit,
    airPodsViewModel: AirPodsViewModel
) {
    NavigationRoot(
        showReleaseNotes = showReleaseNotes,
        updatesShown = updatesShown,
        showOnboarding = showOnboarding,
        onboardingComplete = onboardingComplete,
        airPodsViewModel = airPodsViewModel,
        openScreen = openScreen.value,
        // Cleared once handled, so the same screen can be requested again later.
        onOpenScreenHandled = { openScreen.value = null }
    )
}
