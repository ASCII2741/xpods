/*
    Xpods - your AirPods, fully featured on Android
    Copyright (C) 2026 ASCII2741 and Xpods contributors
    See THIRD_PARTY_NOTICES.md for the original 2026 notice.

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

package io.github.ascii2741.xpods.presentation.components

import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.companion.CompanionDeviceManager
import android.content.Context
import android.content.SharedPreferences
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.companion.CompanionLink
import io.github.ascii2741.xpods.presentation.theme.Xpods

private const val SETTINGS_PREFS = "settings"
private const val PREF_MAC_ADDRESS = "mac_address"

/** Longest wait for Android's dialog or an error after asking for the association. */
private const val RESPONSE_TIMEOUT_MS = 30_000L

/** Dialog results (Android 14+) that mean the association failed, not that the user declined it. */
private val FAILURE_RESULTS = setOf(
    CompanionDeviceManager.RESULT_DISCOVERY_TIMEOUT,
    CompanionDeviceManager.RESULT_INTERNAL_ERROR,
    CompanionDeviceManager.RESULT_SECURITY_ERROR
)

/**
 * App Settings toggle for the optional companion association ([CompanionLink]). Hidden on phones
 * without Companion Device Manager. Turning it on asks Android to associate the saved AirPods
 * (Android shows its own dialog); turning it off removes the association.
 */
@Composable
fun KeepConnectedSetting() {
    val context = LocalContext.current
    val supported = remember(context) { CompanionLink.isSupported(context) }
    if (!supported) return

    val activity = LocalActivity.current
    val prefs = remember(context) { context.getSharedPreferences(SETTINGS_PREFS, Context.MODE_PRIVATE) }
    var address by remember { mutableStateOf(savedAddress(prefs)) }
    var associated by remember { mutableStateOf(CompanionLink.isAssociated(context)) }
    // False when the association is with other AirPods than the saved ones.
    var forSavedAirPods by remember { mutableStateOf(true) }
    var pending by remember { mutableStateOf(false) }
    var dialogShown by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }

    val refresh = {
        associated = CompanionLink.isAssociated(context)
        forSavedAirPods = !associated || address.isEmpty() || CompanionLink.isAssociatedWith(context, address)
    }

    // The AirPods may connect for the first time while this screen is open.
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { changed, key ->
            if (key == PREF_MAC_ADDRESS) {
                address = savedAddress(changed)
                refresh()
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        pending = false
        if (result.resultCode == Activity.RESULT_OK) CompanionLink.onAssociated(context)
        refresh()
        // Android 13 reports every cancellation as RESULT_CANCELED; onError tells those apart.
        failed = when {
            associated || result.resultCode == CompanionDeviceManager.RESULT_USER_REJECTED -> false
            result.resultCode in FAILURE_RESULTS -> true
            else -> failed
        }
    }

    // Neither the dialog nor an error within the timeout: Android did not take the request up.
    LaunchedEffect(attempt) {
        if (attempt == 0) return@LaunchedEffect
        delay(RESPONSE_TIMEOUT_MS)
        if (pending && !dialogShown) {
            pending = false
            refresh()
            failed = !associated
        }
    }

    // Picks up changes made in Android settings. Starting observation again is harmless and
    // covers a dialog result that never reached the app (results arrive before onResume, so a
    // request whose dialog was shown is over once the screen resumes).
    LifecycleResumeEffect(context) {
        if (pending && dialogShown) pending = false
        refresh()
        if (associated) CompanionLink.onAssociated(context)
        onPauseOrDispose { }
    }

    val canAssociate = address.isNotEmpty() && activity != null
    val description = when {
        pending -> stringResource(R.string.companion_waiting)
        associated && !forSavedAirPods -> stringResource(R.string.companion_other_airpods)
        !associated && address.isEmpty() -> stringResource(R.string.companion_no_airpods)
        else -> stringResource(R.string.companion_description)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        StyledToggle(
            title = stringResource(R.string.companion_title),
            label = stringResource(R.string.companion_toggle),
            description = description,
            checked = associated || pending,
            enabled = !pending && (associated || canAssociate),
            onCheckedChange = { on ->
                val host = activity
                if (on && !associated && !pending && host != null && address.isNotEmpty()) {
                    failed = false
                    dialogShown = false
                    pending = true
                    attempt++
                    CompanionLink.startAssociation(
                        activity = host,
                        macAddress = address,
                        launcher = launcher,
                        onDialogShown = { dialogShown = true },
                        onCreated = {
                            pending = false
                            failed = false
                            refresh()
                        },
                        onError = { reason ->
                            pending = false
                            refresh()
                            // A declined or closed dialog is the user's choice, not a failure.
                            failed = !associated && !CompanionLink.isUserDecline(reason)
                        }
                    )
                } else if (!on && associated && !pending) {
                    CompanionLink.disassociate(context)
                    failed = false
                    refresh()
                }
            }
        )
        if (failed && !associated) {
            Text(
                text = stringResource(R.string.companion_failed),
                style = Xpods.type.description,
                color = Xpods.colors.error,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)
            )
        }
    }
}

/** The saved AirPods address in the upper-case form Android uses, or "" when none is saved. */
private fun savedAddress(prefs: SharedPreferences): String =
    prefs.getString(PREF_MAC_ADDRESS, null)
        ?.uppercase()
        ?.takeIf { BluetoothAdapter.checkBluetoothAddress(it) }
        .orEmpty()
