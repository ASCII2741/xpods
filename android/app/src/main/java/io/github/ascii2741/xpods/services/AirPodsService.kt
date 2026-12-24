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

package io.github.ascii2741.xpods.services

//import io.github.ascii2741.xpods.utils.CrossDevice
//import io.github.ascii2741.xpods.utils.CrossDevicePackets
import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.appwidget.AppWidgetManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.content.res.Resources
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ParcelUuid
import android.os.SystemClock
import android.os.UserHandle
import android.provider.Settings
import android.telecom.TelecomManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.Log
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import io.github.ascii2741.xpods.BuildConfig
import io.github.ascii2741.xpods.MainActivity
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.announce.Announcer
import io.github.ascii2741.xpods.bluetooth.AACPManager
import io.github.ascii2741.xpods.bluetooth.AACPManager.Companion.StemPressType
import io.github.ascii2741.xpods.bluetooth.ATTHandles
import io.github.ascii2741.xpods.bluetooth.ATTManagerv2
import io.github.ascii2741.xpods.bluetooth.AdvertisedCapabilities
import io.github.ascii2741.xpods.bluetooth.BLEManager
import io.github.ascii2741.xpods.bluetooth.BluetoothConnectionManager
import io.github.ascii2741.xpods.bluetooth.CaseStatus
import io.github.ascii2741.xpods.bluetooth.HeartRateHub
import io.github.ascii2741.xpods.bluetooth.HeartRateState
import io.github.ascii2741.xpods.bluetooth.MotionReport
import io.github.ascii2741.xpods.bluetooth.PacketRedactor
import io.github.ascii2741.xpods.bluetooth.RtBuddyFrame
import io.github.ascii2741.xpods.bluetooth.createBluetoothSocket
import io.github.ascii2741.xpods.data.AirPodsBase
import io.github.ascii2741.xpods.data.AirPodsInstance
import io.github.ascii2741.xpods.data.AirPodsModels
import io.github.ascii2741.xpods.data.AirPodsNotifications
import io.github.ascii2741.xpods.data.Battery
import io.github.ascii2741.xpods.data.BatteryComponent
import io.github.ascii2741.xpods.data.BatteryStatus
import io.github.ascii2741.xpods.data.Capability
import io.github.ascii2741.xpods.data.CustomEq
import io.github.ascii2741.xpods.data.EffectiveCapabilities
import io.github.ascii2741.xpods.data.StemAction
import io.github.ascii2741.xpods.data.XposedRemotePrefProvider
import io.github.ascii2741.xpods.find.LastSeen
import io.github.ascii2741.xpods.find.LastSeenStore
import io.github.ascii2741.xpods.find.LeftBehindMonitor
import io.github.ascii2741.xpods.health.HeartRateController
import io.github.ascii2741.xpods.insights.BatteryEstimator
import io.github.ascii2741.xpods.insights.UsageStore
import io.github.ascii2741.xpods.insights.UsageTracker
import io.github.ascii2741.xpods.presentation.overlays.IslandType
import io.github.ascii2741.xpods.presentation.overlays.IslandWindow
import io.github.ascii2741.xpods.presentation.overlays.PopupWindow
import io.github.ascii2741.xpods.presentation.widgets.BatteryWidget
import io.github.ascii2741.xpods.presentation.widgets.NoiseControlWidget
import io.github.ascii2741.xpods.presentation.widgets.spokenBattery
import io.github.ascii2741.xpods.routines.RoutineEngine
import io.github.ascii2741.xpods.routines.RoutineStore
import io.github.ascii2741.xpods.utils.GestureDetector
import io.github.ascii2741.xpods.utils.HeadTracking
import io.github.ascii2741.xpods.utils.MediaController
import io.github.ascii2741.xpods.utils.SleepTimer
import io.github.ascii2741.xpods.utils.SystemApisUtils
import io.github.ascii2741.xpods.utils.SystemApisUtils.DEVICE_TYPE_UNTETHERED_HEADSET
import io.github.ascii2741.xpods.utils.SystemApisUtils.METADATA_COMPANION_APP
import io.github.ascii2741.xpods.utils.SystemApisUtils.METADATA_DEVICE_TYPE
import io.github.ascii2741.xpods.utils.SystemApisUtils.METADATA_MANUFACTURER_NAME
import io.github.ascii2741.xpods.utils.SystemApisUtils.METADATA_MODEL_NAME
import io.github.ascii2741.xpods.utils.SystemApisUtils.METADATA_UNTETHERED_CASE_BATTERY
import io.github.ascii2741.xpods.utils.SystemApisUtils.METADATA_UNTETHERED_CASE_CHARGING
import io.github.ascii2741.xpods.utils.SystemApisUtils.METADATA_UNTETHERED_CASE_ICON
import io.github.ascii2741.xpods.utils.SystemApisUtils.METADATA_UNTETHERED_CASE_LOW_BATTERY_THRESHOLD
import io.github.ascii2741.xpods.utils.SystemApisUtils.METADATA_UNTETHERED_LEFT_BATTERY
import io.github.ascii2741.xpods.utils.SystemApisUtils.METADATA_UNTETHERED_LEFT_CHARGING
import io.github.ascii2741.xpods.utils.SystemApisUtils.METADATA_UNTETHERED_LEFT_ICON
import io.github.ascii2741.xpods.utils.SystemApisUtils.METADATA_UNTETHERED_LEFT_LOW_BATTERY_THRESHOLD
import io.github.ascii2741.xpods.utils.SystemApisUtils.METADATA_UNTETHERED_RIGHT_BATTERY
import io.github.ascii2741.xpods.utils.SystemApisUtils.METADATA_UNTETHERED_RIGHT_CHARGING
import io.github.ascii2741.xpods.utils.SystemApisUtils.METADATA_UNTETHERED_RIGHT_ICON
import io.github.ascii2741.xpods.utils.SystemApisUtils.METADATA_UNTETHERED_RIGHT_LOW_BATTERY_THRESHOLD
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

private const val TAG = "AirPodsService"

/** Channel of the entry Android requires while the service runs. */
private const val SERVICE_CHANNEL = "background_service_status"

/** Channel of the AirPods status, which takes the place of that entry while they are connected. */
private const val STATUS_CHANNEL = "airpods_connection_status"

private const val ACTION_SET_LISTENING_MODE = "io.github.ascii2741.xpods.SET_LISTENING_MODE"

/** A case advert older than this is not shown in place of a disconnected AACP case entry. */
private const val CASE_ADVERT_MAX_AGE_MS = 10 * 60_000L

/** The AACP service UUID; a bonded device listing it over SDP is taken to be AirPods. */
private val AACP_UUID: ParcelUuid = ParcelUuid.fromString("74ec2172-0bad-4d01-8f77-997b2be0722a")

/**
 * Sets listening [mode] (1 to 4) from a notification or widget button. It starts the service in the
 * foreground instead of sending a broadcast: Android then lets the app change the volume again.
 */
internal fun listeningModeIntent(context: Context, mode: Int): PendingIntent =
    PendingIntent.getForegroundService(
        context,
        10 + mode,
        Intent(context, AirPodsService::class.java).setAction(ACTION_SET_LISTENING_MODE).putExtra("mode", mode),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

object ServiceManager {
    private var service: AirPodsService? = null

    @Synchronized
    fun getService(): AirPodsService? {
        return service
    }

    @Synchronized
    fun setService(service: AirPodsService?) {
        this.service = service
    }
}

// @Suppress("unused")
class AirPodsService : Service(), SharedPreferences.OnSharedPreferenceChangeListener, PairHost {
    /** The saved (active) pair; read by connect threads, so volatile. */
    @Volatile var macAddress = ""
    var localMac = ""
    lateinit var aacpManager: AACPManager
    lateinit var attManager: ATTManagerv2
    @Volatile var airpodsInstance: AirPodsInstance? = null
        private set
    @Volatile private var cameraRemote: StemPressType? = null
    private val shutterEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val cameraPresses = shutterEvents.asSharedFlow()
    private var disconnectedBecauseReversed = false
    private var otherDeviceTookOver = false

    /** The AACP socket owned by the current reader; only [onSocketClosed] clears it. */
    private val activeSocket = AtomicReference<BluetoothSocket?>()
    private val _connected = MutableStateFlow(false)
    /** True while the AACP socket is up. */
    val connected: StateFlow<Boolean> = _connected.asStateFlow()
    private val _wearing = MutableStateFlow(false)
    /** True while at least one bud is in an ear. */
    val wearing: StateFlow<Boolean> = _wearing.asStateFlow()

    /** Addresses with a Bluetooth link up, and the bonded AirPods among them (AACP UUID seen this link). */
    private val aclUp: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val linkedPairs: MutableSet<String> = ConcurrentHashMap.newKeySet()
    /** One SDP fetch per link for a device whose UUIDs are not cached yet. */
    private val sdpRequested: MutableSet<String> = ConcurrentHashMap.newKeySet()
    /** The pair a connect is running for, its waits for the next attempt included; cleared when that ends. */
    private val pendingAddress = AtomicReference<String?>()
    /** The series [startConnect] runs. Main thread. */
    private var connectJob: Job? = null
    /** Ends the wait for the next attempt of [connectJob]; it then checks whether it may go on. */
    private val retryNow = Channel<Unit>(Channel.CONFLATED)
    private val _connecting = MutableStateFlow(false)
    /** True while [connectJob] runs. */
    override val connecting: StateFlow<Boolean> = _connecting.asStateFlow()
    /** When the current or last connection came up, in elapsedRealtime. */
    @Volatile private var connectedAtElapsed = 0L
    /** The pair the user disconnected; UUID and A2DP events do not reopen it while its link stays up. */
    @Volatile private var userDisconnected: String? = null
    @Volatile private var destroyed = false

    /** true = no pause/resume and no A2DP disconnect from ear or in-case state. Reset on disconnect. */
    @Volatile var suppressEarDetectionActions = false

    private val heartRateScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** One shared heart-rate session for every screen. Firmware comes only from the connected pair. */
    internal val heartRateHub by lazy {
        HeartRateHub(heartRateScope, aacpManager.heartRate) {
            airpodsInstance?.version3?.takeIf { it.isNotBlank() }
        }
    }

    /** Kept as a Lazy so teardown does not build a controller only to stop it. */
    private val heartRateControllerDelegate = lazy {
        HeartRateController(this, CoroutineScope(SupervisorJob() + Dispatchers.Default), heartRateHub) {
            airpodsInstance?.model?.displayName ?: "AirPods"
        }
    }

    /** Measuring session, statistics, alerts and Health Connect sync behind the heart-rate screen. */
    internal val heartRateController: HeartRateController by heartRateControllerDelegate

    private val batteryAlerts by lazy { BatteryAlertNotifier(this) }
    private val lastSeenStore by lazy { LastSeenStore(this) }
    private val leftBehind by lazy {
        LeftBehindMonitor(this, CoroutineScope(SupervisorJob() + Dispatchers.Default), lastSeenStore)
    }

    /** Guards the tracker and the estimator: the reader, the main thread and the teardown use them. */
    private val usageLock = Any()
    private val usageTracker = UsageTracker()
    private val usageStore by lazy { UsageStore(this) }
    private val estimator by lazy { BatteryEstimator(savedDrain()) }

    private val routineStore by lazy { RoutineStore(this) }

    /** Guards the three fields below: the reader, the main thread and the teardown use them. */
    private val routineLock = Any()

    /**
     * The last state in which the ears were known. It outlives the connection: AirPods often go in before the
     * next one is up, so the first ear report of a connection is compared with this.
     */
    private var routinePrev = RoutineEngine.Snapshot(false, null, false)

    /** The mode a routine sent, for [askModeAgain]; 0 once there is nothing to check. */
    private var askedMode = 0

    /** The mode that [askedMode] replaces; 0 until the AirPods have reported it. */
    private var replacedMode = 0

    /** Written on the main thread, read by [routineTick] on any thread. */
    @Volatile private var callActive = false

    /** Ringing and calls of every app; unlike the phone state this needs no permission. */
    private val audioModeListener = AudioManager.OnModeChangedListener { mode ->
        val inCall = ServiceLogic.inCall(mode)
        if (inCall != callActive) {
            callActive = inCall
            setupStemActions()
        }
        routineTick()
    }

    /** Speaks the battery level; created for the first time it is asked for. Main thread. */
    private var announcer: Announcer? = null

    /** Collects the case's own BLE advert; cancelled in onDestroy. */
    private val caseAdvertScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Latest reading from the case's own BLE advert; shown only while AACP reports the case DISCONNECTED. */
    @Volatile private var bleCaseStatus: CaseStatus? = null

    /** Pinged when the AACP or BLE-only battery changes, so [watchCaseAdverts] re-checks the case. */
    private val batteryChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    @Volatile private var lastNotificationKey: Int? = null

    /** Id of the AirPods status notification, 0 while it is not shown. Only [updateNotificationContent] uses it, under its lock. */
    private var statusId = 0

    /** True once Android accepted the foreground start; it can refuse one from the background. */
    @Volatile private var inForeground = false

    data class ServiceConfig(
        var deviceName: String = "AirPods",
        var earDetectionEnabled: Boolean = true,
        var conversationAwarenessPauseMusic: Boolean = false,
        var showPhoneBatteryInWidget: Boolean = true,
        var relativeConversationAwarenessVolume: Boolean = true,
        var headGestures: Boolean = true,
        var disconnectWhenNotWearing: Boolean = false,
        var conversationAwarenessVolume: Int = 43,
        var qsClickBehavior: String = "cycle",
        var bleOnlyMode: Boolean = false,

        // AirPods state-based takeover
        var takeoverWhenDisconnected: Boolean = true,
        var takeoverWhenIdle: Boolean = true,
        var takeoverWhenMusic: Boolean = false,
        var takeoverWhenCall: Boolean = true,

        // Phone state-based takeover
        var takeoverWhenRingingCall: Boolean = true,
        var takeoverWhenMediaStart: Boolean = true,

        var leftSinglePressAction: StemAction = StemAction.defaultActions[StemPressType.SINGLE_PRESS]!!,
        var rightSinglePressAction: StemAction = StemAction.defaultActions[StemPressType.SINGLE_PRESS]!!,

        var leftDoublePressAction: StemAction = StemAction.defaultActions[StemPressType.DOUBLE_PRESS]!!,
        var rightDoublePressAction: StemAction = StemAction.defaultActions[StemPressType.DOUBLE_PRESS]!!,

        var leftTriplePressAction: StemAction = StemAction.defaultActions[StemPressType.TRIPLE_PRESS]!!,
        var rightTriplePressAction: StemAction = StemAction.defaultActions[StemPressType.TRIPLE_PRESS]!!,

        var leftLongPressAction: StemAction = StemAction.defaultActions[StemPressType.LONG_PRESS]!!,
        var rightLongPressAction: StemAction = StemAction.defaultActions[StemPressType.LONG_PRESS]!!,

        // AirPods device information
        var airpodsName: String = "",
        var airpodsModelNumber: String = "",
        var airpodsManufacturer: String = "",
        var airpodsSerialNumber: String = "",
        var airpodsLeftSerialNumber: String = "",
        var airpodsRightSerialNumber: String = "",
        var airpodsVersion1: String = "",
        var airpodsVersion2: String = "",
        var airpodsVersion3: String = "",
        var airpodsHardwareRevision: String = "",
        var airpodsUpdaterIdentifier: String = "",

        // phone's mac, needed for tipi
        var selfMacAddress: String = ""
    )

    private lateinit var config: ServiceConfig

    inner class LocalBinder : Binder() {
        fun getService(): AirPodsService = this@AirPodsService
    }

    private lateinit var sharedPreferences: SharedPreferences

    /** Memory only, redacted, both directions. */
    private val packetLog = PacketLog()
    val packetLogsFlow: StateFlow<Set<String>> get() = packetLog.entries

    private lateinit var telephonyManager: TelephonyManager
    private lateinit var phoneStateListener: TelephonyCallback
    private var phoneStateRegistered = false
    private var lookedForAirPods = false

    private var handleIncomingCallOnceConnected = false

    lateinit var bleManager: BLEManager

    companion object {
        init {
            System.loadLibrary("bluetooth_socket")
        }

        /** [showAudioHint] shows it once per process. Main thread. */
        private var audioHintShown = false
    }

    private val bleStatusListener = object : BLEManager.AirPodsStatusListener {
        @SuppressLint("NewApi")
        override fun onDeviceStatusChanged(
            device: BLEManager.AirPodsStatus, previousStatus: BLEManager.AirPodsStatus?
        ) {
            // Not while another pair is the phone's audio device: the saved pair is not in use then.
            if (device.connectionState == "Disconnected" && BluetoothConnectionManager.aacpSocket?.isConnected != true && !otherPairInUse()) { // should never happen unless android messes up and sends us a stale broadcast
                Log.d(TAG, "Seems no device has taken over, we will.")
                mainHandler.post { reconnectFromSavedMac(manual = false) }
            }
            Log.d(TAG, "Device status changed")
            if (BluetoothConnectionManager.aacpSocket?.isConnected == true) return
            setBatteryFromBle()
            updateBattery()
        }

        /** BLE-only battery; unknown levels stay unknown so the case advert can fill the case. */
        private fun setBatteryFromBle() {
            val status = bleManager.getMostRecentStatus()
            batteryNotification.setBatteryDirect(
                leftLevel = status?.leftBattery,
                leftCharging = status?.isLeftCharging == true,
                rightLevel = status?.rightBattery,
                rightCharging = status?.isRightCharging == true,
                caseLevel = status?.caseBattery,
                caseCharging = status?.isCaseCharging == true
            )
            batteryChanged.tryEmit(Unit)
        }

        override fun onBroadcastFromNewAddress(device: BLEManager.AirPodsStatus) {
            Log.d(TAG, "New address detected")
        }

        override fun onLidStateChanged(
            lidOpen: Boolean,
        ) {
            if (lidOpen) {
                Log.d(TAG, "Lid opened")
                showPopup(
                    this@AirPodsService,
                    getSharedPreferences("settings", MODE_PRIVATE).getString("name", "AirPods Pro")
                        ?: "AirPods"
                )
                if (BluetoothConnectionManager.aacpSocket?.isConnected == true) return
                setBatteryFromBle()
                sendBatteryBroadcast()
            } else {
                Log.d(TAG, "Lid closed")
            }
        }

        override fun onEarStateChanged(
            device: BLEManager.AirPodsStatus, leftInEar: Boolean, rightInEar: Boolean
        ) {
            Log.d(TAG, "Ear state changed - Left: $leftInEar, Right: $rightInEar")

            // In BLE-only mode, ear detection is purely based on BLE data
            if (config.bleOnlyMode) {
                Log.d(TAG, "BLE-only mode: ear detection from BLE data")
            }
        }

        override fun onBatteryChanged(device: BLEManager.AirPodsStatus) {
            if (BluetoothConnectionManager.aacpSocket?.isConnected == true) return
            setBatteryFromBle()
            updateBattery()
            Log.d(TAG, "Battery changed")
        }

        override fun onDeviceDisappeared() {
            // The connection notification follows the AACP socket (onSocketClosed), not BLE adverts.
            Log.d(TAG, "All disappeared")
        }
    }

    fun isBluetoothSocketExempted(): Boolean {
        return try {
            BluetoothSocket::class.java.declaredConstructors // will throw if still blocked
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }


    @SuppressLint("MissingPermission", "UnspecifiedRegisterReceiverFlag", "HardwareIds")
    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "lib exempt worked: ${isBluetoothSocketExempted()}")

        // Older builds stored the packet log (keys and serials included) on disk. Drop it once.
        getSharedPreferences("packet_logs", MODE_PRIVATE).takeIf { it.all.isNotEmpty() }
            ?.edit { clear() }

        sharedPreferences = getSharedPreferences("settings", MODE_PRIVATE)
        // Stale settings of the removed camera-app listener and the old camera action.
        val stalePrefs = sharedPreferences.all.keys.filter {
            it == "camera_action" || it.startsWith("custom_camera")
        }
        if (stalePrefs.isNotEmpty()) sharedPreferences.edit { stalePrefs.forEach { remove(it) } }
        initializeConfig()

        aacpManager = AACPManager()
        initializeAACPManagerCallback()
        aacpManager.sentPacketListener = {
            if (!AACPManager.isStreamPacket(it)) packetLog.add("Phone", it)
        }
        aacpManager.capabilitiesListener = {
            sendBroadcast(
                Intent(AirPodsNotifications.AIRPODS_INFORMATION_UPDATED).setPackage(packageName)
            )
        }

        attManager = ATTManagerv2()

        sharedPreferences.registerOnSharedPreferenceChangeListener(this)

        localMac = config.selfMacAddress
        if (localMac.isEmpty()) {
            if (checkSelfPermission("android.permission.LOCAL_MAC_ADDRESS") == PackageManager.PERMISSION_GRANTED) {
                val bluetoothManager = getSystemService(BluetoothManager::class.java)
                val bluetoothAdapter = bluetoothManager.adapter
                localMac = bluetoothAdapter.address
            } else {
                localMac = try {
                    val process = Runtime.getRuntime().exec(
                        arrayOf("su", "-c", "settings get secure bluetooth_address")
                    )

                    val exitCode = process.waitFor()

                    if (exitCode == 0) {
                        process.inputStream.bufferedReader().use { it.readLine()?.trim().orEmpty() }
                    } else {
                        ""
                    }
                } catch (_: Exception) {
                    Log.d(TAG, "Local address not readable without root; learning it from the AirPods")
                    ""
                }
            }
            config.selfMacAddress = localMac
            sharedPreferences.edit {
                putString("self_mac_address", localMac)
            }
        }

        ServiceManager.setService(this)
        // A status notification left behind by a process that died.
        getSystemService(NotificationManager::class.java).cancel(2)
        startForegroundNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            initGestureDetector()
        } else {
            gestureDetector = null
            config.headGestures = false
            sharedPreferences.edit { putBoolean("head_gestures", false) }
            Log.d(TAG, "Head gestures disabled as device is running Android 9 or below")
        }

        bleManager = BLEManager(this)
        bleManager.setAirPodsStatusListener(bleStatusListener)
        watchCaseAdverts()

        sharedPreferences = getSharedPreferences("settings", MODE_PRIVATE)

        seedDefaultPrefs()

        initializeConfig()

        externalBroadcastReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == "io.github.ascii2741.xpods.SET_ANC_MODE") {
                    if (intent.hasExtra("mode")) {
                        setListeningMode(intent.getIntExtra("mode", -1))
                    } else {
                        // Some AirPods (Pro 3) never report which modes the cycle uses; then the saved choice counts.
                        val reported = aacpManager.getControlCommandStatus(
                            AACPManager.Companion.ControlCommandIdentifiers.LISTENING_MODE_CONFIGS
                        )?.value?.firstOrNull()?.toInt()
                        cycleListeningMode(
                            reported ?: sharedPreferences.getInt("long_press_byte", StemPolicy.DEFAULT_CYCLE_MODES)
                        )
                    }
                } else  if (intent?.action == "io.github.ascii2741.xpods.CONVO_DETECT") {
                    if (intent.hasExtra("enabled")) {
                        val enabled = intent.getBooleanExtra("enabled", false)
                        aacpManager.sendControlCommand(
                            AACPManager.Companion.ControlCommandIdentifiers.CONVERSATION_DETECT_CONFIG.value,
                            enabled
                        )
                    }
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(externalBroadcastReceiver, externalBroadcastFilter, RECEIVER_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag") registerReceiver(
                externalBroadcastReceiver, externalBroadcastFilter
            )
        }
        val audioManager = this@AirPodsService.getSystemService(AUDIO_SERVICE) as AudioManager
        MediaController.initialize(
            audioManager, this@AirPodsService.getSharedPreferences(
                "settings", MODE_PRIVATE
            )
        )
        MediaController.onVolumeIgnored = ::showAudioHint
        SleepTimer.initialize(this) {
            MediaController.sendPause(force = true)
            // Putting an AirPod back in must not start the playback again.
            MediaController.iPausedTheMedia = false
        }
        callActive = ServiceLogic.inCall(audioManager.mode)
        audioManager.addOnModeChangedListener(mainExecutor, audioModeListener)
//        Log.d(TAG, "Initializing CrossDevice")
//        CoroutineScope(Dispatchers.IO).launch {
//            CrossDevice.init(this@AirPodsService)
//            Log.d(TAG, "CrossDevice initialized")
//        }

        sharedPreferences = getSharedPreferences("settings", MODE_PRIVATE)
        macAddress = sharedPreferences.getString("mac_address", "") ?: ""

        telephonyManager = getSystemService(TELEPHONY_SERVICE) as TelephonyManager
        phoneStateListener = object: TelephonyCallback(), TelephonyCallback.CallStateListener {
            override fun onCallStateChanged(state: Int) {
                when (state) {
                    TelephonyManager.CALL_STATE_RINGING -> {
                        // The phone call takes the gesture detector over from a notification or
                        // VoIP prompt (that prompt reports null); startDetection ignores a second caller.
                        headGesturePrompt?.finish(null, stopDetector = true)
                        val leAvailableForAudio =
                            bleManager.getMostRecentStatus()?.isLeftInEar == true || bleManager.getMostRecentStatus()?.isRightInEar == true
//                        if ((CrossDevice.isAvailable && !isConnectedLocally && earDetectionNotification.status.contains(0x00)) || leAvailableForAudio) CoroutineScope(Dispatchers.IO).launch {
                        if (leAvailableForAudio) takeOver("call")
                        // While a takeover connects, the connect path starts the gestures once it is up.
                        if (config.headGestures && (_connected.value || !handleIncomingCallOnceConnected)) {
                            handleIncomingCall()
                        }
                    }

                    TelephonyManager.CALL_STATE_OFFHOOK -> {
                        val leAvailableForAudio =
                            bleManager.getMostRecentStatus()?.isLeftInEar == true || bleManager.getMostRecentStatus()?.isRightInEar == true
//                        if ((CrossDevice.isAvailable && !isConnectedLocally && earDetectionNotification.status.contains(0x00)) || leAvailableForAudio) CoroutineScope(
                        if (leAvailableForAudio) CoroutineScope(
                            Dispatchers.IO
                        ).launch {
                            takeOver("call")
                        }
                        isInCall = true
                    }

                    TelephonyManager.CALL_STATE_IDLE -> {
                        isInCall = false
                        // A connect that comes up after the call has ended must not wait for a nod.
                        handleIncomingCallOnceConnected = false
                        gestureDetector?.stopDetection()
                    }
                }
            }
        }
        registerPhoneStateIfAllowed()

        if (config.showPhoneBatteryInWidget) {
            widgetMobileBatteryEnabled = true
            val batteryChangedIntentFilter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            batteryChangedIntentFilter.addAction(AirPodsNotifications.DISCONNECT_RECEIVERS)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(
                    BatteryChangedIntentReceiver, batteryChangedIntentFilter, RECEIVER_EXPORTED
                )
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag") registerReceiver(
                    BatteryChangedIntentReceiver, batteryChangedIntentFilter
                )
            }
        }
        val serviceIntentFilter = IntentFilter().apply {
            addAction("android.bluetooth.device.action.ACL_CONNECTED")
            addAction("android.bluetooth.device.action.ACL_DISCONNECTED")
            addAction("android.bluetooth.device.action.BOND_STATE_CHANGED")
            addAction("android.bluetooth.device.action.NAME_CHANGED")
            addAction("android.bluetooth.adapter.action.CONNECTION_STATE_CHANGED")
            addAction("android.bluetooth.adapter.action.STATE_CHANGED")
            addAction("android.bluetooth.headset.profile.action.CONNECTION_STATE_CHANGED")
            addAction("android.bluetooth.headset.action.VENDOR_SPECIFIC_HEADSET_EVENT")
            addAction("android.bluetooth.a2dp.profile.action.CONNECTION_STATE_CHANGED")
            addAction("android.bluetooth.a2dp.profile.action.PLAYING_STATE_CHANGED")
            addAction("android.bluetooth.device.action.UUID")
        }

        connectionReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == AirPodsNotifications.AIRPODS_CONNECTION_DETECTED) {
                    val detected = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra("device", BluetoothDevice::class.java)
                    } else {
                        intent.getParcelableExtra("device") as BluetoothDevice?
                    }
                    val bonded = runCatching {
                        getSystemService(BluetoothManager::class.java).adapter.bondedDevices
                    }.getOrNull()
                    if (detected == null || bonded?.contains(detected) != true) {
                        Log.d(TAG, "Ignoring connection broadcast for a device that is not bonded")
                        return
                    }
                    activatePair(detected)
                } else if (intent?.action == AirPodsNotifications.AIRPODS_DISCONNECTED) {
                    // Teardown already ran in onSocketClosed, which sent this broadcast.
                }
            }
        }
        val showIslandReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == "io.github.ascii2741.xpods.cross_device_island") {
                    showIsland(
                        this@AirPodsService,
                        getBattery()
                            .find { it.component == BatteryComponent.LEFT }?.level!!.coerceAtMost(
                                getBattery()
                                    .find { it.component == BatteryComponent.RIGHT }?.level!!
                            )
                    )
                } else if (intent?.action == AirPodsNotifications.DISCONNECT_RECEIVERS) {
                    try {
                        context?.unregisterReceiver(this)
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }
            }
        }

        val showIslandIntentFilter = IntentFilter().apply {
            addAction("io.github.ascii2741.xpods.cross_device_island")
            addAction(AirPodsNotifications.DISCONNECT_RECEIVERS)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Only this app sends these actions.
            registerReceiver(showIslandReceiver, showIslandIntentFilter, RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag") registerReceiver(
                showIslandReceiver, showIslandIntentFilter
            )
        }

        val deviceIntentFilter = IntentFilter().apply {
            addAction(AirPodsNotifications.AIRPODS_CONNECTION_DETECTED)
            addAction(AirPodsNotifications.AIRPODS_DISCONNECTED)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Only this app sends these actions (onDeviceEvent and onSocketClosed).
            registerReceiver(connectionReceiver, deviceIntentFilter, RECEIVER_NOT_EXPORTED)
            registerReceiver(bluetoothReceiver, serviceIntentFilter, RECEIVER_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag") registerReceiver(
                connectionReceiver, deviceIntentFilter
            )
            registerReceiver(bluetoothReceiver, serviceIntentFilter)
        }

        lookForAirPodsIfAllowed()
    }

    /**
     * Finds AirPods that are connected already and starts the BLE scan, once. The calls in here throw without
     * BLUETOOTH_CONNECT, which can be granted long after the app has bound this service. Main thread.
     */
    @SuppressLint("MissingPermission")
    private fun lookForAirPodsIfAllowed() {
        if (lookedForAirPods ||
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) return
        lookedForAirPods = true
        val bluetoothAdapter = getSystemService(BluetoothManager::class.java).adapter

        // A fresh bond may not have its UUIDs cached yet; the answer comes back as ACTION_UUID.
        bluetoothAdapter.bondedDevices.forEach { if (it.uuids.isNullOrEmpty()) it.fetchUuidsWithSdp() }
        // AirPods already connected when the service starts: the saved pair if it is one of them.
        bluetoothAdapter.getProfileProxy(this, object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                val connectedDevices = proxy.connectedDevices
                bluetoothAdapter.closeProfileProxy(profile, proxy)
                for (d in connectedDevices) {
                    aclUp.add(d.address)
                    if (d.bondState == BluetoothDevice.BOND_BONDED && d.uuids?.contains(AACP_UUID) == true) {
                        linkedPairs.add(d.address)
                    }
                }
                val chosen = ServiceLogic.choosePair(linkedPairs, macAddress)?.let { bondedDevice(it) } ?: return
                activatePair(chosen)
                sendBroadcast(Intent(AirPodsNotifications.AIRPODS_CONNECTED).setPackage(packageName))
            }

            override fun onServiceDisconnected(profile: Int) {}
        }, BluetoothProfile.A2DP)

//        if (!isConnectedLocally && !CrossDevice.isAvailable) {
//            clearPacketLogs()
//        }

        CoroutineScope(Dispatchers.IO).launch {
            bleManager.startScanning()
        }
    }

    /**
     * Follows phone calls once READ_PHONE_STATE is granted, which can be long after onCreate: every start
     * and every connection asks again. Main thread.
     */
    private fun registerPhoneStateIfAllowed() {
        if (destroyed || phoneStateRegistered ||
            checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED
        ) return
        telephonyManager.registerTelephonyCallback(mainExecutor, phoneStateListener)
        phoneStateRegistered = true
    }

    /** Whether the connected AirPods have [capability]. An unknown model may have everything. */
    private fun mayHave(capability: Capability): Boolean = airpodsInstance?.let {
        capability in EffectiveCapabilities.of(it.model, aacpManager.advertisedCapabilities)
    } ?: true

    /** What the AirPods report, or the saved choice until they have reported it. */
    private fun offAllowed(): Boolean =
        aacpManager.getControlCommandStatus(AACPManager.Companion.ControlCommandIdentifiers.ALLOW_OFF_OPTION)
            ?.value?.firstOrNull()?.let { it == 0x01.toByte() }
            ?: sharedPreferences.getBoolean("off_listening_mode", true)

    /** Asks the AirPods for listening [mode] (1 to 4). False when they do not have it or it was not sent. */
    private fun setListeningMode(mode: Int): Boolean =
        ServiceLogic.modeAvailable(
            mode, mayHave(Capability.LISTENING_MODE), mayHave(Capability.ADAPTIVE_AUDIO), offAllowed()
        ) && aacpManager.sendControlCommand(
            AACPManager.Companion.ControlCommandIdentifiers.LISTENING_MODE.value, mode
        )

    /** Goes on to the next of [modes] (1 off, 2 noise cancellation, 4 transparency, 8 adaptive) that the AirPods have. */
    fun cycleListeningMode(modes: Int) {
        val offered = if (mayHave(Capability.ADAPTIVE_AUDIO)) modes else modes and 0b1000.inv()
        setListeningMode(ServiceLogic.nextMode(ancNotification.status, offered, offAllowed()))
    }

    /** Runs the routines after a change of the ears, a reported setting, a call or the connection. Any thread. */
    private fun routineTick() {
        synchronized(routineLock) {
            // A routine must not stop the packet handler or the teardown.
            try {
                val connected = _connected.value
                // Worn at a disconnect, they can come back with only one in yet: nothing was taken out.
                if (!connected && routinePrev.budsInEar == 2) routinePrev = routinePrev.copy(budsInEar = 1)
                val next = RoutineEngine.Snapshot(
                    connected = connected,
                    budsInEar = if (connected && earStatusReported) {
                        earDetectionNotification.status.count { it == 0x00.toByte() }
                    } else {
                        null
                    },
                    inCall = callActive
                )
                val awarenessId = AACPManager.Companion.ControlCommandIdentifiers.CONVERSATION_DETECT_CONFIG
                val reported = RoutineEngine.Device(
                    mode = if (modeReported) ancNotification.status else 0,
                    conversationAwareness = when (aacpManager.getControlCommandStatus(awarenessId)?.value?.firstOrNull()) {
                        0x01.toByte() -> true
                        0x02.toByte() -> false
                        else -> null
                    }
                )
                if (!connected || reported.mode == askedMode) askedMode = 0
                // Right after a connect the ears can come before the mode; the first mode reported is then the old one.
                if (replacedMode == 0) replacedMode = reported.mode

                val pending = routineStore.pending
                val result = RoutineEngine.step(routineStore.load(), routinePrev, next, reported, pending)
                if (next.budsInEar != null) routinePrev = next
                if (result.pending != pending) {
                    routineStore.pending = result.pending
                    // The routine that asked for a mode can be over now.
                    askedMode = 0
                }
                if (result.effects.isNotEmpty()) Log.d("Routines", "routine ran: ${result.effects.size}")
                // Two routines can start in one step; the AirPods get only the final value.
                result.effects.filterIsInstance<RoutineEngine.Effect.SetMode>().lastOrNull()?.let {
                    if (setListeningMode(it.mode)) {
                        askedMode = it.mode
                        replacedMode = reported.mode
                        mainHandler.removeCallbacks(askModeAgain)
                        mainHandler.postDelayed(askModeAgain, 1_500)
                    }
                }
                result.effects.filterIsInstance<RoutineEngine.Effect.SetConversationAwareness>().lastOrNull()?.let {
                    if (mayHave(Capability.CONVERSATION_AWARENESS)) aacpManager.sendControlCommand(awarenessId.value, it.on)
                }
            } catch (e: Exception) {
                Log.w("Routines", "routines failed: ${e.javaClass.simpleName}")
            }
        }
    }

    /**
     * AirPods can refuse a mode while they are just going in: sends it once more when they still report the old
     * one. Another mode is the user's choice. Main thread.
     */
    private val askModeAgain = Runnable {
        synchronized(routineLock) {
            if (askedMode != 0 && _wearing.value && ancNotification.status == replacedMode) setListeningMode(askedMode)
            askedMode = 0
        }
    }

    private fun savedDrain(): Float? = sharedPreferences.getFloat(BatteryEstimator.PREF_KEY, 0f).takeIf { it > 0f }

    /**
     * Counts how long the AirPods are worn in each listening mode: a call credits the time since the last one to
     * the state of that one. On a [batteryReport] it also learns how fast they drain; [wearing] false ends that
     * measurement. Any thread.
     */
    private fun usageTick(wearing: Boolean = _wearing.value, batteryReport: Boolean = false) {
        synchronized(usageLock) {
            // Counting must not stop the packet handler or the teardown.
            try {
                val now = SystemClock.elapsedRealtime()
                usageTracker.onState(now, wearing, if (modeReported) ancNotification.status else 0)
                    ?.let { usageStore.add(LocalDate.now().toEpochDay(), it.seconds, it.mode) }
                if ((batteryReport || !wearing) && estimator.onSample(now, BatteryEstimator.measurableLevel(batteryNotification.getBattery(), wearing))) {
                    estimator.minutesPerPercent?.let { sharedPreferences.edit { putFloat(BatteryEstimator.PREF_KEY, it) } }
                }
            } catch (e: Exception) {
                Log.w(TAG, "usage not counted: ${e.javaClass.simpleName}")
            }
        }
    }

    /** Fills in every missing setting with its default; existing values stay. */
    private fun seedDefaultPrefs() {
        with(sharedPreferences) {
            edit {
                if (!contains("conversation_awareness_pause_music")) putBoolean(
                    "conversation_awareness_pause_music", false
                )
                if (!contains("personalized_volume")) putBoolean("personalized_volume", false)
                if (!contains("automatic_ear_detection")) putBoolean(
                    "automatic_ear_detection", true
                )
                if (!contains("long_press_nc")) putBoolean("long_press_nc", true)
                if (!contains("show_phone_battery_in_widget")) putBoolean(
                    "show_phone_battery_in_widget", true
                )
                if (!contains("single_anc")) putBoolean("single_anc", true)
                if (!contains("long_press_transparency")) putBoolean(
                    "long_press_transparency", true
                )
                if (!contains("conversation_awareness")) putBoolean(
                    "conversation_awareness", true
                )
                if (!contains("relative_conversation_awareness_volume")) putBoolean(
                    "relative_conversation_awareness_volume", true
                )
                if (!contains("long_press_adaptive")) putBoolean("long_press_adaptive", true)
                if (!contains("loud_sound_reduction")) putBoolean("loud_sound_reduction", true)
                if (!contains("long_press_off")) putBoolean("long_press_off", false)
                if (!contains("volume_control")) putBoolean("volume_control", true)
                if (!contains("head_gestures")) putBoolean("head_gestures", true)
                if (!contains("disconnect_when_not_wearing")) putBoolean(
                    "disconnect_when_not_wearing", false
                )

                // AirPods state-based takeover
                if (!contains("takeover_when_disconnected")) putBoolean(
                    "takeover_when_disconnected", false
                )
                if (!contains("takeover_when_idle")) putBoolean("takeover_when_idle", false)
                if (!contains("takeover_when_music")) putBoolean("takeover_when_music", false)
                if (!contains("takeover_when_call")) putBoolean("takeover_when_call", false)

                // Phone state-based takeover
                if (!contains("takeover_when_ringing_call")) putBoolean(
                    "takeover_when_ringing_call", false
                )
                if (!contains("takeover_when_media_start")) putBoolean(
                    "takeover_when_media_start", false
                )

                if (!contains("adaptive_strength")) putInt("adaptive_strength", 51)
                if (!contains("tone_volume")) putInt("tone_volume", 75)
                if (!contains("conversation_awareness_volume")) putInt(
                    "conversation_awareness_volume", 43
                )

                if (!contains("qs_click_behavior")) putString("qs_click_behavior", "cycle")
                if (!contains("name")) putString("name", "AirPods")

                if (!contains("left_single_press_action")) putString(
                    "left_single_press_action",
                    StemAction.defaultActions[StemPressType.SINGLE_PRESS]!!.name
                )
                if (!contains("right_single_press_action")) putString(
                    "right_single_press_action",
                    StemAction.defaultActions[StemPressType.SINGLE_PRESS]!!.name
                )
                if (!contains("left_double_press_action")) putString(
                    "left_double_press_action",
                    StemAction.defaultActions[StemPressType.DOUBLE_PRESS]!!.name
                )
                if (!contains("right_double_press_action")) putString(
                    "right_double_press_action",
                    StemAction.defaultActions[StemPressType.DOUBLE_PRESS]!!.name
                )
                if (!contains("left_triple_press_action")) putString(
                    "left_triple_press_action",
                    StemAction.defaultActions[StemPressType.TRIPLE_PRESS]!!.name
                )
                if (!contains("right_triple_press_action")) putString(
                    "right_triple_press_action",
                    StemAction.defaultActions[StemPressType.TRIPLE_PRESS]!!.name
                )
                if (!contains("left_long_press_action")) putString(
                    "left_long_press_action",
                    StemAction.defaultActions[StemPressType.LONG_PRESS]!!.name
                )
                if (!contains("right_long_press_action")) putString(
                    "right_long_press_action",
                    StemAction.defaultActions[StemPressType.LONG_PRESS]!!.name
                )

            }
        }
    }

    fun setCameraRemote(action: StemPressType?) {
        if (action == cameraRemote) return
        cameraRemote = action
        setupStemActions()
    }

    fun setupStemActions() {
        // The connect path calls this again once the socket is up.
        if (activeSocket.get()?.isConnected != true) return
        // No stems (e.g. AirPods Max): send nothing. An unknown model still gets the packet, as before.
        if (airpodsInstance?.model?.capabilities?.contains(Capability.STEM_CONFIG) == false) return
        val singlePressCustomized = StemPolicy.customised(
            config.leftSinglePressAction, config.rightSinglePressAction, StemPressType.SINGLE_PRESS, cameraRemote, callActive
        )
        val doublePressCustomized = StemPolicy.customised(
            config.leftDoublePressAction, config.rightDoublePressAction, StemPressType.DOUBLE_PRESS, cameraRemote, callActive
        )
        val triplePressCustomized = StemPolicy.customised(
            config.leftTriplePressAction, config.rightTriplePressAction, StemPressType.TRIPLE_PRESS, cameraRemote, callActive
        )
        val longPressCustomized = StemPolicy.customised(
            config.leftLongPressAction, config.rightLongPressAction, StemPressType.LONG_PRESS, cameraRemote, callActive
        )
        Log.d(
            TAG,
            "Setting up stem actions: Single Press Customized: $singlePressCustomized, Double Press Customized: $doublePressCustomized, Triple Press Customized: $triplePressCustomized, Long Press Customized: $longPressCustomized"
        )
        aacpManager.sendStemConfigPacket(
            singlePressCustomized,
            doublePressCustomized,
            triplePressCustomized,
            longPressCustomized,
        )
    }

    @ExperimentalEncodingApi
    private fun initializeAACPManagerCallback() {
        aacpManager.setPacketCallback(object : AACPManager.PacketCallback {
            @SuppressLint("MissingPermission")
            override fun onBatteryInfoReceived(batteryInfo: ByteArray) {
                batteryNotification.setBattery(batteryInfo)
                batteryChanged.tryEmit(Unit)
                // Before the broadcast: the screens then read the drain again.
                usageTick(batteryReport = true)
                // Low-battery notifications follow AACP packets only; a notifier bug must not stop
                // the rest of this handler.
                try {
                    batteryAlerts.onBattery(getBattery())
                } catch (e: Exception) {
                    Log.w(TAG, "battery alerts failed: ${e.javaClass.simpleName}")
                }
                sendBroadcast(Intent(AirPodsNotifications.BATTERY_DATA).apply {
                    putParcelableArrayListExtra("data", ArrayList(getBattery()))
                    setPackage(packageName)
                })
                updateBattery()
                refreshStatusNotification()
//                CrossDevice.sendRemotePacket(batteryInfo)
//                CrossDevice.batteryBytes = batteryInfo

                for (battery in batteryNotification.getBattery()) {
                    Log.d(
                        "AirPodsParser",
                        "${battery.getComponentName()}: ${battery.getStatusName()} at ${battery.level}% "
                    )
                }

                val buds = batteryNotification.getBattery()
                fun inCase(index: Int) = buds.getOrNull(index)?.status.let {
                    it == BatteryStatus.CHARGING || it == BatteryStatus.OPTIMIZED_CHARGING
                }
                if (inCase(0) && inCase(1)) {
                    if (!suppressEarDetectionActions) disconnectAudio(this@AirPodsService, device)
                } else {
                    connectAudio(this@AirPodsService, device)
                }
            }

            override fun onEarDetectionReceived(earDetection: ByteArray) {
                sendBroadcast(Intent(AirPodsNotifications.EAR_DETECTION_DATA).apply {
                    val list = earDetectionNotification.status
                    val bytes = ByteArray(2)
                    bytes[0] = list[0]
                    bytes[1] = list[1]
                    putExtra("data", bytes)
                }.apply {
                    setPackage(packageName)
                })
                Log.d(
                    "AirPodsParser",
                    "Ear Detection: ${earDetectionNotification.status[0]} ${earDetectionNotification.status[1]}"
                )
                processEarDetectionChange(earDetection)
                _wearing.value = ServiceLogic.wearing(earDetectionNotification.status)
                earStatusReported = true
                usageTick()
                routineTick()
            }

            override fun onConversationAwarenessReceived(conversationAwareness: ByteArray) {
                conversationAwarenessNotification.setData(conversationAwareness)
                sendBroadcast(Intent(AirPodsNotifications.CA_DATA).apply {
                    putExtra("data", conversationAwarenessNotification.status)
                }.apply {
                    setPackage(packageName)
                })

                if (conversationAwarenessNotification.status == 1.toByte() || conversationAwarenessNotification.status == 2.toByte()) {
                    MediaController.startSpeaking()
                } else if (conversationAwarenessNotification.status == 6.toByte() ||conversationAwarenessNotification.status == 8.toByte() || conversationAwarenessNotification.status == 9.toByte()) {
                    MediaController.stopSpeaking()
                }

                Log.d(
                    "AirPodsParser",
                    "Conversation Awareness: ${conversationAwarenessNotification.status}"
                )
            }

            override fun onControlCommandReceived(controlCommand: ByteArray) {
                val command = AACPManager.ControlCommand.fromByteArray(controlCommand)
                if (command.identifier == AACPManager.Companion.ControlCommandIdentifiers.LISTENING_MODE.value) {
                    ancNotification.setStatus(byteArrayOf(command.value.takeIf { it.isNotEmpty() }
                        ?.get(0) ?: 0x00.toByte()))
                    modeReported = true
                    sendANCBroadcast()
                    updateNoiseControlWidget()
                    refreshStatusNotification()
                    usageTick()
                    routineTick()
                } else if (command.identifier == AACPManager.Companion.ControlCommandIdentifiers.CONVERSATION_DETECT_CONFIG.value) {
                    routineTick()
                }
            }

            override fun onOwnershipChangeReceived(owns: Boolean) {
                if (!owns) {
                    MediaController.recentlyLostOwnership = true
                    Handler(Looper.getMainLooper()).postDelayed({
                        MediaController.recentlyLostOwnership = false
                    }, 3000)
                    Log.d(TAG, "ownership lost")
                    MediaController.sendPause()
                    MediaController.pausedForOtherDevice = true
                    otherDeviceTookOver = true
                    if (!suppressEarDetectionActions) disconnectAudio(
                        this@AirPodsService, device
                    )
                }
            }

            override fun onOwnershipToFalseRequest(sender: String, reasonReverseTapped: Boolean) {
                // TODO: Show a reverse button, but that's a lot of effort -- i'd have to change the UI too, which i hate doing, and handle other device's reverses too, and disconnect audio etc... so for now, just pause the audio and show the island without asking to reverse.
                // handling reverse is a problem because we'd have to disconnect the audio, but there's no option connect audio again natively, so notification would have to be changed. I wish there was a way to just "change the audio output device".
                // (20 minutes later) i've done it nonetheless :]
                val senderName =
                    aacpManager.connectedDevices.find { it.mac == sender }?.type ?: getString(R.string.other_device)
                Log.d(
                    TAG,
                    "other device has hijacked the connection, reasonReverseTapped: $reasonReverseTapped"
                )
                aacpManager.sendControlCommand(
                    AACPManager.Companion.ControlCommandIdentifiers.OWNS_CONNECTION.value,
                    byteArrayOf(0x00)
                )
                otherDeviceTookOver = true
                if (!suppressEarDetectionActions) disconnectAudio(
                    this@AirPodsService, device
                )
                if (reasonReverseTapped) {
                    Log.d(TAG, "reverse tapped, disconnecting audio")
                    disconnectedBecauseReversed = true
                    refreshStatusNotification()
                    if (!suppressEarDetectionActions) disconnectAudio(this@AirPodsService, device)
                    showIsland(
                        this@AirPodsService,
                        (getBattery()
                            .find { it.component == BatteryComponent.LEFT }?.level
                            ?: 0).coerceAtMost(
                            getBattery()
                                .find { it.component == BatteryComponent.RIGHT }?.level ?: 0
                        ),
                        IslandType.MOVED_TO_OTHER_DEVICE,
                        reversed = true,
                        otherDeviceName = senderName
                    )
                }
                if (!aacpManager.owns) {
                    showIsland(
                        this@AirPodsService,
                        (getBattery()
                            .find { it.component == BatteryComponent.LEFT }?.level
                            ?: 0).coerceAtMost(
                            getBattery()
                                .find { it.component == BatteryComponent.RIGHT }?.level ?: 0
                        ),
                        IslandType.MOVED_TO_OTHER_DEVICE,
                        reversed = reasonReverseTapped,
                        otherDeviceName = senderName
                    )
                }
                MediaController.sendPause()
            }

            override fun onShowNearbyUI(sender: String) {
                val senderName =
                    aacpManager.connectedDevices.find { it.mac == sender }?.type ?: getString(R.string.other_device)
                showIsland(
                    this@AirPodsService,
                    (getBattery()
                        .find { it.component == BatteryComponent.LEFT }?.level ?: 0).coerceAtMost(
                        getBattery()
                            .find { it.component == BatteryComponent.RIGHT }?.level ?: 0
                    ),
                    IslandType.MOVED_TO_OTHER_DEVICE,
                    reversed = false,
                    otherDeviceName = senderName
                )
            }

            override fun onDeviceInformationReceived(deviceInformation: AACPManager.Companion.AirPodsInformation) {
                if (deviceInformation.modelNumber.isBlank()) return
                // A late packet of a pair that is no longer the active one must not land in this pair's prefs.
                if (!isActivePair()) return
                // Serial numbers and the name stay out of logcat.
                Log.d(
                    "AirPodsParser",
                    "Device Information: modelNumber: ${deviceInformation.modelNumber}, version3: ${deviceInformation.version3}"
                )
                // Store in SharedPreferences
                sharedPreferences.edit {
                    // The pair these values belong to; checked before seeding a later connection.
                    putString("airpods_info_mac", device?.address)
                    putString("name", deviceInformation.name)
                    putString("airpods_model_number", deviceInformation.modelNumber)
                    putString("airpods_manufacturer", deviceInformation.manufacturer)
                    putString("airpods_serial_number", deviceInformation.serialNumber)
                    putString("airpods_left_serial_number", deviceInformation.leftSerialNumber)
                    putString("airpods_right_serial_number", deviceInformation.rightSerialNumber)
                    putString("airpods_version1", deviceInformation.version1)
                    putString("airpods_version2", deviceInformation.version2)
                    putString("airpods_version3", deviceInformation.version3)
                    putString("airpods_hardware_revision", deviceInformation.hardwareRevision)
                    putString("airpods_updater_identifier", deviceInformation.updaterIdentifier)
                }
                // Update config
                config.airpodsName = deviceInformation.name
                config.airpodsModelNumber = deviceInformation.modelNumber
                config.airpodsManufacturer = deviceInformation.manufacturer
                config.airpodsSerialNumber = deviceInformation.serialNumber
                config.airpodsLeftSerialNumber = deviceInformation.leftSerialNumber
                config.airpodsRightSerialNumber = deviceInformation.rightSerialNumber
                config.airpodsVersion1 = deviceInformation.version1
                config.airpodsVersion2 = deviceInformation.version2
                config.airpodsVersion3 = deviceInformation.version3
                config.airpodsHardwareRevision = deviceInformation.hardwareRevision
                config.airpodsUpdaterIdentifier = deviceInformation.updaterIdentifier

                val model = AirPodsModels.resolve(config.airpodsModelNumber)
                airpodsInstance = AirPodsInstance(
                    name = config.airpodsName,
                    model = model,
                    actualModelNumber = config.airpodsModelNumber,
                    serialNumber = config.airpodsSerialNumber,
                    leftSerialNumber = config.airpodsLeftSerialNumber,
                    rightSerialNumber = config.airpodsRightSerialNumber,
                    version1 = config.airpodsVersion1,
                    version2 = config.airpodsVersion2,
                    version3 = config.airpodsVersion3,
                )
                device?.let { setMetadatas(it) }
                // A sensor left running by an earlier session (or another app) keeps draining the buds.
                stopStaleHeartRate(model)
                sendBroadcast(
                    Intent(AirPodsNotifications.AIRPODS_INFORMATION_UPDATED).setPackage(
                        packageName
                    )
                )
            }

            @SuppressLint("NewApi")
            override fun onHeadTrackingReceived(headTracking: ByteArray) {
                if (isHeadTrackingActive) {
                    HeadTracking.processPacket(headTracking)
                    processHeadTrackingData(headTracking)
                }
            }

            override fun onProximityKeysReceived(proximityKeys: ByteArray) {
                // Key material: never logged.
                if (!isActivePair()) return
                try {
                    val keys = aacpManager.parseProximityKeysResponse(proximityKeys)
                    sharedPreferences.edit {
                        for (key in keys) {
                            putString(key.key.name, Base64.encode(key.value))
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Proximity keys not stored: ${e.javaClass.simpleName}")
                }
            }

            override fun onStemPressReceived(stemPress: ByteArray) {

                val (stemPressType, bud) = try {
                    aacpManager.parseStemPressResponse(stemPress)
                } catch (_: IllegalArgumentException) {
                    return
                }
                if (stemPressType == cameraRemote) {
                    shutterEvents.tryEmit(Unit)
                } else {
                    val action = getActionFor(bud, stemPressType)
                    Log.d("AirPodsParser", "$bud $stemPressType action: $action")
                    action?.let { executeStemAction(it) }
                }
            }

            override fun onAudioSourceReceived(audioSource: ByteArray) {
                Log.d(
                    "AirPodsParser",
                    "Audio source changed, type: ${aacpManager.audioSource?.type?.name}"
                )
                if (localMac != "" && (aacpManager.audioSource?.type != AACPManager.Companion.AudioSourceType.NONE && aacpManager.audioSource?.mac != localMac)) {
                    Log.d(
                        "AirPodsParser",
                        "Audio source is another device, better to give up aacp control"
                    )
                    aacpManager.sendControlCommand(
                        AACPManager.Companion.ControlCommandIdentifiers.OWNS_CONNECTION.value,
                        byteArrayOf(0x00)
                    )
                    // this also means that the other device has start playing the audio, and if that's true, we can again start listening for audio config changes
//                    Log.d(TAG, "Another device started playing audio, listening for audio config changes again")
//                    MediaController.pausedForOtherDevice = false
// future me: what the heck is this? this just means it will not be taking over again if audio source doesn't change???
                }
            }

            override fun onConnectedDevicesReceived(connectedDevices: List<AACPManager.Companion.ConnectedDevice>) {
                Log.d(
                    "AirPodsParser",
                    "Connected devices: ${connectedDevices.size}, types: ${connectedDevices.map { it.type }}"
                )
                if (localMac.isEmpty()) {
                    // Without root the phone's address is unknown; the AirPods report it as the only
                    // connected host (and as the audio source). Never logged.
                    ServiceLogic.deriveSelfAddress(
                        connectedDevices.map { it.mac }, aacpManager.audioSource?.mac
                    )?.let { self ->
                        localMac = self
                        config.selfMacAddress = self
                        sharedPreferences.edit { putString("self_mac_address", self) }
                    }
                }
                val newDevices = connectedDevices.filter { newDevice ->
                    val notInOld =
                        aacpManager.oldConnectedDevices.none { oldDevice -> oldDevice.mac == newDevice.mac }
                    val notLocal = newDevice.mac != localMac
                    notInOld && notLocal
                }

                for (device in newDevices) {
                    Log.d(
                        "AirPodsParser",
                        "New connected device: type: ${device.type}, info1: ${device.info1}, info2: ${device.info2}"
                    )
                    Log.d(
                        TAG,
                        "Sending new Tipi packet and media info to the new device"
                    )
                    aacpManager.sendMediaInformationNewDevice(
                        selfMacAddress = localMac, targetMacAddress = device.mac
                    )
                    aacpManager.sendAddTiPiDevice(
                        selfMacAddress = localMac, targetMacAddress = device.mac
                    )
                }
            }

            override fun onHeadphoneAccommodationReceived(eqData: FloatArray) {
                sendBroadcast(
                    Intent(AirPodsNotifications.EQ_DATA).putExtra("eqData", eqData).apply {
                        setPackage(packageName)
                    })
            }

            override fun onCustomEqReceived(customEq: CustomEq) {
                // TODO
            }

            override fun onCapabilitiesReceived(capabilities: List<Capability>) {
                // TODO
            }

            override fun onUnknownPacketReceived(packet: ByteArray) {
                // Opcode and length only: unknown payloads can carry addresses (fw 9 sends the
                // phone's own address inside 0x2B STREAM_STATE_INFO).
                Log.d("AACPManager", "Unknown packet received: ${PacketRedactor.summary(packet)}")
            }
        })
    }

    private fun getActionFor(
        bud: AACPManager.Companion.StemPressBudType, type: StemPressType
    ): StemAction? {
        return when (type) {
            StemPressType.SINGLE_PRESS -> if (bud == AACPManager.Companion.StemPressBudType.LEFT) config.leftSinglePressAction else config.rightSinglePressAction
            StemPressType.DOUBLE_PRESS -> if (bud == AACPManager.Companion.StemPressBudType.LEFT) config.leftDoublePressAction else config.rightDoublePressAction
            StemPressType.TRIPLE_PRESS -> if (bud == AACPManager.Companion.StemPressBudType.LEFT) config.leftTriplePressAction else config.rightTriplePressAction
            StemPressType.LONG_PRESS -> if (bud == AACPManager.Companion.StemPressBudType.LEFT) config.leftLongPressAction else config.rightLongPressAction
        }
    }

    private fun executeStemAction(action: StemAction) {
        when (action) {
            // Raw stem events arrive for both buds once a press type is customised, so the
            // default play/pause of the other bud must be carried out here.
            StemAction.PLAY_PAUSE -> MediaController.sendPlayPause()
            StemAction.PREVIOUS_TRACK -> MediaController.sendPreviousTrack()
            StemAction.NEXT_TRACK -> MediaController.sendNextTrack()
            StemAction.DIGITAL_ASSISTANT -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val intent = Intent(Intent.ACTION_VOICE_COMMAND).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    // Throws when no assistant is installed.
                    runCatching { startActivity(intent) }.onFailure {
                        Log.w("AirPodsParser", "Digital Assistant not opened: ${it.javaClass.simpleName}")
                    }
                } else {
                    Log.w(
                        "AirPodsParser",
                        "Digital Assistant action is not supported on this Android version."
                    )
                }
            }

            StemAction.CYCLE_NOISE_CONTROL_MODES -> {
                Log.d("AirPodsParser", "Cycling noise control modes")
                sendBroadcast(Intent("io.github.ascii2741.xpods.SET_ANC_MODE").apply {
                    setPackage(packageName)
                })
            }

            StemAction.TOGGLE_CONVERSATION_AWARENESS -> {
                val id = AACPManager.Companion.ControlCommandIdentifiers.CONVERSATION_DETECT_CONFIG
                val on = aacpManager.getControlCommandStatus(id)?.value?.firstOrNull() == 0x01.toByte()
                aacpManager.sendControlCommand(id.value, !on)
            }

            StemAction.SAY_BATTERY -> mainHandler.post { sayBattery() }

            StemAction.NONE -> Unit
        }
    }

    /** Speaks the battery levels through the AirPods. Main thread. */
    private fun sayBattery() {
        if (destroyed) return
        val levels = StatusNotification.parts(getBattery())
        if (levels.isEmpty()) return
        val speaker = announcer ?: Announcer(this).also { announcer = it }
        speaker.speak(levels.joinToString(", ") { getString(R.string.status_part, batteryLabel(it.component), it.level) }) {}
    }

    private fun processEarDetectionChange(earDetection: ByteArray) {
        var inEar: Boolean
        val inEarData = listOf(
            earDetectionNotification.status[0] == 0x00.toByte(),
            earDetectionNotification.status[1] == 0x00.toByte()
        )
        var justEnabledA2dp = false
        earDetectionNotification.setStatus(earDetection)
        if (config.earDetectionEnabled) {
            val data = earDetection.copyOfRange(earDetection.size - 2, earDetection.size)
            inEar = data[0] == 0x00.toByte() && data[1] == 0x00.toByte()

            val newInEarData = listOf(
                data[0] == 0x00.toByte(), data[1] == 0x00.toByte()
            )

            if (inEarData.sorted() == listOf(false, false) && newInEarData.sorted() != listOf(
                    false, false
                ) && islandWindow?.isVisible != true
            ) {
                showIsland(
                    this@AirPodsService,
                    (getBattery()
                        .find { it.component == BatteryComponent.LEFT }?.level ?: 0).coerceAtMost(
                        getBattery()
                            .find { it.component == BatteryComponent.RIGHT }?.level ?: 0
                    )
                )
            }

            if (newInEarData == listOf(false, false) && islandWindow?.isVisible == true) {
                islandWindow?.close()
            }

            // A feature that needs the buds out of the ear (or in the case) owns media and routing.
            if (suppressEarDetectionActions) return

            if (newInEarData.contains(true) && inEarData == listOf(false, false)) {
                connectAudio(this@AirPodsService, device)
                justEnabledA2dp = true
                registerA2dpConnectionReceiver()
                if (MediaController.getMusicActive()) {
                    MediaController.userPlayedTheMedia = true
                }
            } else if (newInEarData == listOf(false, false)) {
                MediaController.sendPause(force = true)
                if (config.disconnectWhenNotWearing) {
                    disconnectAudio(this@AirPodsService, device)
                }
            }
            val wasNone = inEarData == listOf(false, false)
            val nowSingle = newInEarData.count { it } == 1

            if (wasNone && nowSingle) {
                MediaController.sendPlay()
                MediaController.iPausedTheMedia = false
                return
            }

            if (inEarData.contains(false) && newInEarData == listOf(true, true)) {
                Log.d("AirPodsParser", "User put in both AirPods from just one.")
                MediaController.userPlayedTheMedia = false
            }

            if (newInEarData.contains(false) && inEarData == listOf(true, true)) {
                Log.d("AirPodsParser", "User took one of two out.")
                MediaController.userPlayedTheMedia = false
            }

            Log.d(
                "AirPodsParser",
                "inEarData: ${inEarData.sorted()}, newInEarData: ${newInEarData.sorted()}"
            )

            if (newInEarData.sorted() != inEarData.sorted()) {
                if (inEar) {
                    if (!justEnabledA2dp) {
                        MediaController.sendPlay()
                        MediaController.iPausedTheMedia = false
                    }
                } else {
                    MediaController.sendPause()
                }
            }
        }
    }

    private fun registerA2dpConnectionReceiver() {
        val a2dpConnectionStateReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == "android.bluetooth.a2dp.profile.action.CONNECTION_STATE_CHANGED") {
                    val state = intent.getIntExtra(
                        BluetoothProfile.EXTRA_STATE, BluetoothProfile.STATE_DISCONNECTED
                    )
                    val previousState = intent.getIntExtra(
                        BluetoothProfile.EXTRA_PREVIOUS_STATE, BluetoothProfile.STATE_DISCONNECTED
                    )
                    val device =
                        intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)

                    Log.d(
                        "MediaController",
                        "A2DP state changed: $previousState -> $state"
                    )

                    if (state == BluetoothProfile.STATE_CONNECTED && previousState != BluetoothProfile.STATE_CONNECTED && device?.address == this@AirPodsService.device?.address) {

                        Log.d("MediaController", "A2DP connected, sending play command")
                        MediaController.sendPlay()
                        MediaController.iPausedTheMedia = false

                        context.unregisterReceiver(this)
                    }
                }
            }
        }

        val a2dpIntentFilter =
            IntentFilter("android.bluetooth.a2dp.profile.action.CONNECTION_STATE_CHANGED")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(a2dpConnectionStateReceiver, a2dpIntentFilter, RECEIVER_EXPORTED)
        } else {
            registerReceiver(a2dpConnectionStateReceiver, a2dpIntentFilter)
        }
    }

    /** The stored action of a stem press; a missing or unknown value is the default of [type]. */
    private fun stemAction(key: String, type: StemPressType): StemAction =
        StemPolicy.parse(sharedPreferences.getString(key, null), type)

    private fun initializeConfig() {
        config = ServiceConfig(
            deviceName = sharedPreferences.getString("name", "AirPods") ?: "AirPods",
            earDetectionEnabled = sharedPreferences.getBoolean("automatic_ear_detection", true),
            conversationAwarenessPauseMusic = sharedPreferences.getBoolean(
                "conversation_awareness_pause_music", false
            ),
            showPhoneBatteryInWidget = sharedPreferences.getBoolean(
                "show_phone_battery_in_widget", true
            ),
            relativeConversationAwarenessVolume = sharedPreferences.getBoolean(
                "relative_conversation_awareness_volume", true
            ),
            headGestures = sharedPreferences.getBoolean("head_gestures", true),
            disconnectWhenNotWearing = sharedPreferences.getBoolean(
                "disconnect_when_not_wearing", false
            ),
            conversationAwarenessVolume = sharedPreferences.getInt(
                "conversation_awareness_volume", 43
            ),
            qsClickBehavior = sharedPreferences.getString("qs_click_behavior", "cycle") ?: "cycle",

            // AirPods state-based takeover
            takeoverWhenDisconnected = sharedPreferences.getBoolean(
                "takeover_when_disconnected", false
            ),
            takeoverWhenIdle = sharedPreferences.getBoolean("takeover_when_idle", false),
            takeoverWhenMusic = sharedPreferences.getBoolean("takeover_when_music", false),
            takeoverWhenCall = sharedPreferences.getBoolean("takeover_when_call", false),

            // Phone state-based takeover
            takeoverWhenRingingCall = sharedPreferences.getBoolean(
                "takeover_when_ringing_call", false
            ),
            takeoverWhenMediaStart = sharedPreferences.getBoolean(
                "takeover_when_media_start", false
            ),

            // Stem actions
            leftSinglePressAction = stemAction("left_single_press_action", StemPressType.SINGLE_PRESS),
            rightSinglePressAction = stemAction("right_single_press_action", StemPressType.SINGLE_PRESS),

            leftDoublePressAction = stemAction("left_double_press_action", StemPressType.DOUBLE_PRESS),
            rightDoublePressAction = stemAction("right_double_press_action", StemPressType.DOUBLE_PRESS),

            leftTriplePressAction = stemAction("left_triple_press_action", StemPressType.TRIPLE_PRESS),
            rightTriplePressAction = stemAction("right_triple_press_action", StemPressType.TRIPLE_PRESS),

            leftLongPressAction = stemAction("left_long_press_action", StemPressType.LONG_PRESS),
            rightLongPressAction = stemAction("right_long_press_action", StemPressType.LONG_PRESS),

            // AirPods device information
            airpodsName = sharedPreferences.getString("airpods_name", "") ?: "",
            airpodsModelNumber = sharedPreferences.getString("airpods_model_number", "") ?: "",
            airpodsManufacturer = sharedPreferences.getString("airpods_manufacturer", "") ?: "",
            airpodsSerialNumber = sharedPreferences.getString("airpods_serial_number", "") ?: "",
            airpodsLeftSerialNumber = sharedPreferences.getString("airpods_left_serial_number", "")
                ?: "",
            airpodsRightSerialNumber = sharedPreferences.getString(
                "airpods_right_serial_number", ""
            ) ?: "",
            airpodsVersion1 = sharedPreferences.getString("airpods_version1", "") ?: "",
            airpodsVersion2 = sharedPreferences.getString("airpods_version2", "") ?: "",
            airpodsVersion3 = sharedPreferences.getString("airpods_version3", "") ?: "",
            airpodsHardwareRevision = sharedPreferences.getString("airpods_hardware_revision", "")
                ?: "",
            airpodsUpdaterIdentifier = sharedPreferences.getString("airpods_updater_identifier", "")
                ?: "",

            selfMacAddress = sharedPreferences.getString("self_mac_address", "") ?: ""
        )
    }

    override fun onSharedPreferenceChanged(preferences: SharedPreferences?, key: String?) {
        if (preferences == null || key == null) return

        when (key) {
            "name" -> config.deviceName = preferences.getString(key, "AirPods") ?: "AirPods"
            "mac_address" -> macAddress = preferences.getString(key, "") ?: ""
            "automatic_ear_detection" -> config.earDetectionEnabled =
                preferences.getBoolean(key, true)

            "conversation_awareness_pause_music" -> config.conversationAwarenessPauseMusic =
                preferences.getBoolean(key, false)

            "show_phone_battery_in_widget" -> {
                config.showPhoneBatteryInWidget = preferences.getBoolean(key, true)
                widgetMobileBatteryEnabled = config.showPhoneBatteryInWidget
                updateBattery()
            }

            "relative_conversation_awareness_volume" -> config.relativeConversationAwarenessVolume =
                preferences.getBoolean(key, true)

            "head_gestures" -> config.headGestures = preferences.getBoolean(key, true)
            "disconnect_when_not_wearing" -> config.disconnectWhenNotWearing =
                preferences.getBoolean(key, false)

            "conversation_awareness_volume" -> config.conversationAwarenessVolume =
                preferences.getInt(key, 43)

            "qs_click_behavior" -> config.qsClickBehavior =
                preferences.getString(key, "cycle") ?: "cycle"

            // AirPods state-based takeover
            "takeover_when_disconnected" -> config.takeoverWhenDisconnected =
                preferences.getBoolean(key, true)

            "takeover_when_idle" -> config.takeoverWhenIdle = preferences.getBoolean(key, true)
            "takeover_when_music" -> config.takeoverWhenMusic = preferences.getBoolean(key, false)
            "takeover_when_call" -> config.takeoverWhenCall = preferences.getBoolean(key, true)

            // Phone state-based takeover
            "takeover_when_ringing_call" -> config.takeoverWhenRingingCall =
                preferences.getBoolean(key, true)

            "takeover_when_media_start" -> config.takeoverWhenMediaStart =
                preferences.getBoolean(key, true)

            "left_single_press_action" -> {
                config.leftSinglePressAction = stemAction(key, StemPressType.SINGLE_PRESS)
                setupStemActions()
            }

            "right_single_press_action" -> {
                config.rightSinglePressAction = stemAction(key, StemPressType.SINGLE_PRESS)
                setupStemActions()
            }

            "left_double_press_action" -> {
                config.leftDoublePressAction = stemAction(key, StemPressType.DOUBLE_PRESS)
                setupStemActions()
            }

            "right_double_press_action" -> {
                config.rightDoublePressAction = stemAction(key, StemPressType.DOUBLE_PRESS)
                setupStemActions()
            }

            "left_triple_press_action" -> {
                config.leftTriplePressAction = stemAction(key, StemPressType.TRIPLE_PRESS)
                setupStemActions()
            }

            "right_triple_press_action" -> {
                config.rightTriplePressAction = stemAction(key, StemPressType.TRIPLE_PRESS)
                setupStemActions()
            }

            "left_long_press_action" -> {
                config.leftLongPressAction = stemAction(key, StemPressType.LONG_PRESS)
                setupStemActions()
            }

            "right_long_press_action" -> {
                config.rightLongPressAction = stemAction(key, StemPressType.LONG_PRESS)
                setupStemActions()
            }

            // AirPods device information
            "airpods_name" -> config.airpodsName = preferences.getString(key, "") ?: ""
            "airpods_model_number" -> config.airpodsModelNumber =
                preferences.getString(key, "") ?: ""

            "airpods_manufacturer" -> config.airpodsManufacturer =
                preferences.getString(key, "") ?: ""

            "airpods_serial_number" -> config.airpodsSerialNumber =
                preferences.getString(key, "") ?: ""

            "airpods_left_serial_number" -> config.airpodsLeftSerialNumber =
                preferences.getString(key, "") ?: ""

            "airpods_right_serial_number" -> config.airpodsRightSerialNumber =
                preferences.getString(key, "") ?: ""

            "airpods_version1" -> config.airpodsVersion1 = preferences.getString(key, "") ?: ""
            "airpods_version2" -> config.airpodsVersion2 = preferences.getString(key, "") ?: ""
            "airpods_version3" -> config.airpodsVersion3 = preferences.getString(key, "") ?: ""
            "airpods_hardware_revision" -> config.airpodsHardwareRevision =
                preferences.getString(key, "") ?: ""

            "airpods_updater_identifier" -> config.airpodsUpdaterIdentifier =
                preferences.getString(key, "") ?: ""

            "self_mac_address" -> config.selfMacAddress = preferences.getString(key, "") ?: ""

            // "Clear usage history" and a switch to another pair change it as well.
            BatteryEstimator.PREF_KEY -> synchronized(usageLock) { estimator.reset(savedDrain()) }
        }
    }

    fun clearLogs() {
        packetLog.clear()
    }

    override fun onBind(intent: Intent?): IBinder {
        return LocalBinder()
    }

    private var gestureDetector: GestureDetector? = null
    private var isInCall = false
    private var callNumber: String? = null

    private fun initGestureDetector() {
        if (gestureDetector == null) {
            gestureDetector = GestureDetector(this)
        }
    }


    var popupShown = false
    fun showPopup(service: Service, name: String) {
        if (!sharedPreferences.getBoolean("show_bottom_sheet_popup", true)) {
            return
        }
        if (!Settings.canDrawOverlays(service)) {
            Log.d(TAG, "No permission for SYSTEM_ALERT_WINDOW")
            return
        }
        if (popupShown) {
            return
        }
        val popupWindow = PopupWindow(service.applicationContext)
        popupWindow.open(name, getBattery())
        popupShown = true
    }

    var islandOpen = false
    var islandWindow: IslandWindow? = null

    @SuppressLint("MissingPermission")
    fun showIsland(
        service: Service,
        batteryPercentage: Int,
        type: IslandType = IslandType.CONNECTED,
        reversed: Boolean = false,
        otherDeviceName: String? = null
    ) {
        Log.d(TAG, "Showing island window")
        if (!sharedPreferences.getBoolean("show_island_popup", true)) {
            return
        }
        if (!Settings.canDrawOverlays(service)) {
            Log.d(TAG, "No permission for SYSTEM_ALERT_WINDOW")
            return
        }
        CoroutineScope(Dispatchers.Main).launch {
            islandWindow = IslandWindow(service.applicationContext)
            islandWindow!!.show(
                sharedPreferences.getString("name", "AirPods Pro").toString(),
                batteryPercentage,
                this@AirPodsService,
                type,
                reversed,
                otherDeviceName
            )
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    fun startMainActivity() {
        val intent = Intent(this, MainActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
    }

    //    var isConnectedLocally = false
    var device: BluetoothDevice? = null

    private lateinit var earReceiver: BroadcastReceiver
    var widgetMobileBatteryEnabled = false

    object BatteryChangedIntentReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent) {
            if (intent.action == Intent.ACTION_BATTERY_CHANGED) {
                ServiceManager.getService()?.updateBattery()
            } else if (intent.action == AirPodsNotifications.DISCONNECT_RECEIVERS) {
                try {
                    context?.unregisterReceiver(this)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    fun startForegroundNotification() {
        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.createNotificationChannel(
            NotificationChannel(
                SERVICE_CHANNEL, getString(R.string.channel_service_name), NotificationManager.IMPORTANCE_LOW
            ).apply { description = getString(R.string.channel_service_description) }
        )
        notificationManager.createNotificationChannel(
            NotificationChannel(
                STATUS_CHANNEL, getString(R.string.channel_status_name), NotificationManager.IMPORTANCE_LOW
            ).apply { description = getString(R.string.channel_status_description) }
        )
        // Older versions created this one.
        notificationManager.deleteNotificationChannel("socket_connection_failure")

        try {
            ServiceCompat.startForeground(
                this, 1, runningNotification(SERVICE_CHANNEL), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            )
            inForeground = true
            // A late start can replace a status that is showing, so the next update must post it again.
            lastNotificationKey = null
        } catch (e: Exception) {
            // Start sites check onboarding and BLUETOOTH_CONNECT first; stopSelf() would not
            // avoid the did-not-start-foreground crash, so carry on.
            Log.w(TAG, "startForeground failed: ${e.javaClass.simpleName}")
        }
    }

    /** The entry Android requires while the service runs. A tap opens the settings of [channel], which can hide it. */
    private fun runningNotification(channel: String): Notification {
        val settings = PendingIntent.getActivity(
            this,
            0,
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                putExtra(Settings.EXTRA_CHANNEL_ID, channel)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, channel)
            .setSmallIcon(R.drawable.airpods).setContentTitle(getString(R.string.service_running_title))
            .setContentText(getString(R.string.service_running_text))
            .setContentIntent(settings).setCategory(Notification.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW).setOngoing(true).build()
    }

    /** After a start in the background Android ignores volume changes until the app is opened: asks the user to do that. */
    private fun showAudioHint() {
        if (audioHintShown) return
        audioHintShown = true
        val text = getString(R.string.audio_hint_text)
        val open = PendingIntent.getActivity(
            this,
            4,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val hint = NotificationCompat.Builder(this, STATUS_CHANNEL)
            .setSmallIcon(R.drawable.airpods)
            .setContentTitle(getString(R.string.audio_hint_title)).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open).setAutoCancel(true).build()
        getSystemService(NotificationManager::class.java).notify(4, hint)
    }

    fun sendANCBroadcast() {
        sendBroadcast(Intent(AirPodsNotifications.ANC_DATA).apply {
            putExtra("data", ancNotification.status)
            setPackage(packageName)
        })
    }

    fun sendBatteryBroadcast() {
        broadcastBatteryInformation()
        sendBroadcast(Intent(AirPodsNotifications.BATTERY_DATA).apply {
            putParcelableArrayListExtra("data", ArrayList(getBattery()))
            setPackage(packageName)
        })
    }

    fun setBatteryMetadata() {
        // BluetoothDevice.setMetadata needs BLUETOOTH_PRIVILEGED (as in setMetadatas); without it
        // every call fails, six times per battery update.
        if (checkSelfPermission("android.permission.BLUETOOTH_PRIVILEGED") == PackageManager.PERMISSION_GRANTED) {
            device?.let { it ->
                SystemApisUtils.setMetadata(
                    it,
                    it.METADATA_UNTETHERED_CASE_BATTERY,
                    getBattery()
                        .find { it.component == BatteryComponent.CASE }?.level.toString()
                        .toByteArray()
                )
                SystemApisUtils.setMetadata(
                    it,
                    it.METADATA_UNTETHERED_CASE_CHARGING,
                    (if (getBattery()
                            .find { it.component == BatteryComponent.CASE }?.status == BatteryStatus.CHARGING
                    ) "1".toByteArray() else "0".toByteArray())
                )
                SystemApisUtils.setMetadata(
                    it,
                    it.METADATA_UNTETHERED_LEFT_BATTERY,
                    getBattery()
                        .find { it.component == BatteryComponent.LEFT }?.level.toString()
                        .toByteArray()
                )
                SystemApisUtils.setMetadata(
                    it,
                    it.METADATA_UNTETHERED_LEFT_CHARGING,
                    (if (getBattery()
                            .find { it.component == BatteryComponent.LEFT }?.status == BatteryStatus.CHARGING
                    ) "1".toByteArray() else "0".toByteArray())
                )
                SystemApisUtils.setMetadata(
                    it,
                    it.METADATA_UNTETHERED_RIGHT_BATTERY,
                    getBattery()
                        .find { it.component == BatteryComponent.RIGHT }?.level.toString()
                        .toByteArray()
                )
                SystemApisUtils.setMetadata(
                    it,
                    it.METADATA_UNTETHERED_RIGHT_CHARGING,
                    (if (getBattery()
                            .find { it.component == BatteryComponent.RIGHT }?.status == BatteryStatus.CHARGING
                    ) "1".toByteArray() else "0".toByteArray())
                )
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    fun updateBatteryWidget() {
        val appWidgetManager = AppWidgetManager.getInstance(this)
        val componentName = ComponentName(this, BatteryWidget::class.java)
        val widgetIds = appWidgetManager.getAppWidgetIds(componentName)

        val remoteViews = RemoteViews(packageName, R.layout.battery_widget).also { it ->
            val openActivityIntent = PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            it.setOnClickPendingIntent(R.id.battery_widget, openActivityIntent)

            val batteries = getBattery()
            // Unknown (DISCONNECTED, or -1 from a signed byte) shows the app's dash, not 0% or -1%.
            fun widgetLevel(battery: Battery?) =
                battery?.takeIf { it.status != BatteryStatus.DISCONNECTED && it.level in 0..100 }?.level
            fun widgetText(battery: Battery?) = widgetLevel(battery)?.let { "$it%" } ?: "–"
            fun charging(battery: Battery?) = widgetLevel(battery) != null &&
                (battery?.status == BatteryStatus.CHARGING || battery?.status == BatteryStatus.OPTIMIZED_CHARGING)
            val leftBattery = batteries.find { it.component == BatteryComponent.LEFT }
            val rightBattery = batteries.find { it.component == BatteryComponent.RIGHT }
            val caseBattery = batteries.find { it.component == BatteryComponent.CASE }

            it.setTextViewText(R.id.left_battery_widget, widgetText(leftBattery))
            it.setContentDescription(R.id.left_battery_widget, spokenBattery(R.string.left, widgetLevel(leftBattery)))
            it.setProgressBar(R.id.left_battery_progress, 100, widgetLevel(leftBattery) ?: 0, false)
            it.setViewVisibility(R.id.left_charging_icon, if (charging(leftBattery)) View.VISIBLE else View.GONE)

            it.setTextViewText(R.id.right_battery_widget, widgetText(rightBattery))
            it.setContentDescription(R.id.right_battery_widget, spokenBattery(R.string.right, widgetLevel(rightBattery)))
            it.setProgressBar(R.id.right_battery_progress, 100, widgetLevel(rightBattery) ?: 0, false)
            it.setViewVisibility(R.id.right_charging_icon, if (charging(rightBattery)) View.VISIBLE else View.GONE)

            it.setTextViewText(R.id.case_battery_widget, widgetText(caseBattery))
            it.setContentDescription(R.id.case_battery_widget, spokenBattery(R.string.case_alt, widgetLevel(caseBattery)))
            it.setProgressBar(R.id.case_battery_progress, 100, widgetLevel(caseBattery) ?: 0, false)
            it.setViewVisibility(R.id.case_charging_icon, if (charging(caseBattery)) View.VISIBLE else View.GONE)

            it.setViewVisibility(
                R.id.phone_battery_widget_container,
                if (widgetMobileBatteryEnabled) View.VISIBLE else View.GONE
            )
            if (widgetMobileBatteryEnabled) {
                val batteryManager = getSystemService(BatteryManager::class.java)
                val batteryLevel =
                    batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                val charging =
                    batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_STATUS) == BatteryManager.BATTERY_STATUS_CHARGING
                it.setTextViewText(
                    R.id.phone_battery_widget, "$batteryLevel%"
                )
                it.setContentDescription(R.id.phone_battery_widget, spokenBattery(R.string.widget_phone, batteryLevel))
                it.setViewVisibility(
                    R.id.phone_charging_icon, if (charging) View.VISIBLE else View.GONE
                )
                it.setProgressBar(
                    R.id.phone_battery_progress, 100, batteryLevel, false
                )
            }
        }
        // Android 17 rejects RemoteViews over its size limit; a stale widget beats a crashed service.
        try {
            appWidgetManager.updateAppWidget(widgetIds, remoteViews)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "battery widget not updated: ${e.javaClass.simpleName}")
        }
    }

    /**
     * Follows the case's own BLE advert. Adverts arrive often, so metadata, the widget, the app
     * screens (BATTERY_DATA) and, while connected, the notification are refreshed only when the
     * shown case entry changes; its advert time counts per minute so the app's "Updated" line
     * stays true. An advert-sourced entry is redrawn when it expires; a newer advert or battery
     * change (collectLatest) cancels that wait. The notification key covers the text, so a
     * changed level is always posted.
     */
    @SuppressLint("MissingPermission")
    private fun watchCaseAdverts() {
        caseAdvertScope.launch {
            var shown: Battery? = null
            merge(bleManager.caseStatus, batteryChanged).collectLatest {
                bleCaseStatus = bleManager.caseStatus.value
                while (true) {
                    val case = getBattery().find { it.component == BatteryComponent.CASE }
                    val key = case?.copy(seenAtMillis = case.seenAtMillis / 60_000)
                    if (key != shown) {
                        shown = key
                        try {
                            updateBattery()
                            if (activeSocket.get() != null) refreshStatusNotification()
                        } catch (e: Exception) {
                            Log.w(TAG, "case battery refresh failed: ${e.javaClass.simpleName}")
                        }
                    }
                    val seenAt = case?.seenAtMillis?.takeIf { it > 0 } ?: break
                    delay(seenAt + CASE_ADVERT_MAX_AGE_MS + 1 - System.currentTimeMillis())
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    @OptIn(ExperimentalMaterial3Api::class)
    fun updateBattery() {
        setBatteryMetadata()
        updateBatteryWidget()
        sendBatteryBroadcast()
        // The notification follows AACP battery packets only (onBatteryInfoReceived).
    }

    fun updateNoiseControlWidget() {
        val appWidgetManager = AppWidgetManager.getInstance(this)
        val componentName = ComponentName(this, NoiseControlWidget::class.java)
        val widgetIds = appWidgetManager.getAppWidgetIds(componentName)
        val remoteViews = RemoteViews(packageName, R.layout.listening_mode_widget).also { it ->
            val ancStatus = ancNotification.status
            val allowOffMode = offAllowed()
            NoiseControlWidget.bindClicks(this, it)
            it.setInt(
                R.id.widget_off_button,
                "setBackgroundResource",
                if (ancStatus == 1) R.drawable.widget_button_checked_shape_start else R.drawable.widget_button_shape_start
            )
            it.setInt(
                R.id.widget_transparency_button,
                "setBackgroundResource",
                if (ancStatus == 3) (if (allowOffMode) R.drawable.widget_button_checked_shape_middle else R.drawable.widget_button_checked_shape_start) else (if (allowOffMode) R.drawable.widget_button_shape_middle else R.drawable.widget_button_shape_start)
            )
            it.setInt(
                R.id.widget_adaptive_button,
                "setBackgroundResource",
                if (ancStatus == 4) R.drawable.widget_button_checked_shape_middle else R.drawable.widget_button_shape_middle
            )
            it.setInt(
                R.id.widget_anc_button,
                "setBackgroundResource",
                if (ancStatus == 2) R.drawable.widget_button_checked_shape_end else R.drawable.widget_button_shape_end
            )
            it.setViewVisibility(
                R.id.widget_off_button, if (allowOffMode) View.VISIBLE else View.GONE
            )
            it.setViewVisibility(
                R.id.widget_adaptive_button, if (mayHave(Capability.ADAPTIVE_AUDIO)) View.VISIBLE else View.GONE
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                it.setViewLayoutMargin(
                    R.id.widget_transparency_button,
                    RemoteViews.MARGIN_START,
                    if (allowOffMode) 2f else 12f,
                    TypedValue.COMPLEX_UNIT_DIP
                )
            } else {
                it.setViewPadding(
                    R.id.widget_transparency_button,
                    if (allowOffMode) 2.dpToPx() else 12.dpToPx(),
                    12.dpToPx(),
                    2.dpToPx(),
                    12.dpToPx()
                )
            }
            // Only the ring shows the current mode, so TalkBack gets it in words.
            listOf(
                Triple(R.id.widget_off_button, R.string.off, 1),
                Triple(R.id.widget_transparency_button, R.string.transparency, 3),
                Triple(R.id.widget_adaptive_button, R.string.adaptive, 4),
                Triple(R.id.widget_anc_button, R.string.noise_cancellation, 2),
            ).forEach { (id, label, status) ->
                val name = getString(label)
                it.setContentDescription(id, if (ancStatus == status) getString(R.string.widget_mode_selected, name) else name)
            }
        }

        // Android 17 rejects RemoteViews over its size limit; a stale widget beats a crashed service.
        try {
            appWidgetManager.updateAppWidget(widgetIds, remoteViews)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "listening mode widget not updated: ${e.javaClass.simpleName}")
        }
    }

    private fun refreshStatusNotification() =
        updateNotificationContent(true, sharedPreferences.getString("name", null), getBattery())

    /** Name of listening [mode] (1 to 4), or null for any other value. */
    private fun modeName(mode: Int): String? = when (mode) {
        1 -> getString(R.string.off)
        2 -> getString(R.string.noise_cancellation)
        3 -> getString(R.string.transparency)
        4 -> getString(R.string.adaptive)
        else -> null
    }

    private fun batteryLabel(component: Int): String = getString(
        when (component) {
            BatteryComponent.LEFT -> R.string.left
            BatteryComponent.RIGHT -> R.string.right
            else -> R.string.case_alt
        }
    )

    /**
     * Connected: shows the AirPods status in place of the service's own entry, so there is only one.
     * Not connected: puts that entry back. Skips the notify() call when nothing visible changed.
     * Callers: the AACP battery and listening-mode handlers, setName, the connect path and
     * onSocketClosed.
     */
    @Synchronized
    @OptIn(ExperimentalMaterial3Api::class)
    fun updateNotificationContent(
        connected: Boolean, airpodsName: String? = null, batteryList: List<Battery>? = null
    ) {
        val notificationManager = getSystemService(NotificationManager::class.java)
        // Off in the system settings: Android drops an update on such a channel and keeps the old content.
        fun isOff(channel: String) =
            notificationManager.getNotificationChannel(channel)?.importance == NotificationManager.IMPORTANCE_NONE

        if (connected && BluetoothConnectionManager.aacpSocket?.isConnected == true) {
            val title = airpodsName ?: config.deviceName
            // While the model is unknown, a reported mode is what proves that there are modes.
            val hasModes = if (airpodsInstance == null) modeReported else mayHave(Capability.LISTENING_MODE)
            val mode = if (hasModes && modeReported) modeName(ancNotification.status) else null
            val batteries = StatusNotification.parts(batteryList).map {
                getString(
                    if (it.charging) R.string.status_part_charging else R.string.status_part,
                    batteryLabel(it.component),
                    it.level
                )
            }
            val text = (listOfNotNull(mode) + batteries).joinToString(getString(R.string.status_separator))
            val modeButtons = StatusNotification.modeActions(
                hasModes, mayHave(Capability.ADAPTIVE_AUDIO), max = if (disconnectedBecauseReversed) 2 else 3
            )
            val key = ServiceLogic.notificationKey(true, title, "$text $modeButtons", disconnectedBecauseReversed)
            if (key == lastNotificationKey) return
            lastNotificationKey = key

            val notificationIntent = Intent(this, MainActivity::class.java)
            val pendingIntent = PendingIntent.getActivity(
                this,
                0,
                notificationIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            // The name of the AirPods stays off a locked screen.
            val publicVersion = NotificationCompat.Builder(this, STATUS_CHANNEL)
                .setSmallIcon(R.drawable.airpods)
                .setContentTitle(getString(R.string.status_public_title)).setContentText(text)
                .build()
            val updatedNotificationBuilder =
                NotificationCompat.Builder(this, STATUS_CHANNEL)
                    .setSmallIcon(R.drawable.airpods)
                    .setContentTitle(title).setContentText(text)
                    .setContentIntent(pendingIntent).setCategory(Notification.CATEGORY_STATUS)
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(publicVersion)
                    .setPriority(NotificationCompat.PRIORITY_LOW).setOngoing(true)

            if (disconnectedBecauseReversed) {
                updatedNotificationBuilder.addAction(
                    R.drawable.ic_bluetooth, getString(R.string.status_reconnect), PendingIntent.getForegroundService(
                        this, 0, Intent(this, AirPodsService::class.java).apply {
                            action = "io.github.ascii2741.xpods.RECONNECT_AFTER_REVERSE"
                        }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                )
            }
            for (button in modeButtons) {
                val icon = when (button) {
                    3 -> R.drawable.ic_mode_transparency
                    4 -> R.drawable.ic_mode_adaptive
                    else -> R.drawable.ic_mode_noise_cancellation
                }
                updatedNotificationBuilder.addAction(icon, modeName(button), listeningModeIntent(this, button))
            }

            // The service's own entry shows it. With one of the two channels off, each keeps an entry of its own,
            // so the user's choice holds for both.
            if (statusId == 0) statusId = if (isOff(SERVICE_CHANNEL) || isOff(STATUS_CHANNEL)) 2 else 1
            notificationManager.notify(statusId, updatedNotificationBuilder.build())
        } else if (!connected) {
            // No early return on a null socket here: teardown clears the socket first.
            val key = ServiceLogic.notificationKey(false, null, null, false)
            if (key == lastNotificationKey) return
            lastNotificationKey = key
            if (statusId == 1 && inForeground && !destroyed) {
                val channel = if (isOff(SERVICE_CHANNEL)) STATUS_CHANNEL else SERVICE_CHANNEL
                notificationManager.notify(1, runningNotification(channel))
            } else if (statusId != 0) {
                notificationManager.cancel(statusId)
            }
            statusId = 0
        }
    }

    fun handleIncomingCall() {
        if (isInCall) return
        if (config.headGestures) {
            initGestureDetector()
            startHeadTracking()
            gestureDetector?.startDetection { accepted ->
                if (accepted) {
                    answerCall()
                    handleIncomingCallOnceConnected = false
                } else {
                    rejectCall()
                    handleIncomingCallOnceConnected = false
                }
            }

        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun testHeadGestures(): Boolean {
        return suspendCancellableCoroutine { continuation ->
            gestureDetector?.startDetection(doNotStop = true) { accepted ->
                if (continuation.isActive) {
                    continuation.resume(accepted) { _, _, _ ->
                        gestureDetector?.stopDetection()
                    }
                }
            }
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    /** The [askHeadGesture] prompt in progress. Main thread only, except one read in [onSocketClosed]. */
    @Volatile private var headGesturePrompt: HeadGesturePrompt? = null

    /**
     * One [askHeadGesture] request; main thread only. [finish] delivers the result once: from the
     * gesture detector, from the timeout ([run]), or when a ringing phone call, the end of the
     * connection or onDestroy ends the prompt early.
     */
    private inner class HeadGesturePrompt(private val onResult: (Boolean?) -> Unit) : Runnable {
        private var done = false

        /** The timeout. */
        override fun run() = finish(null, stopDetector = true)

        /** [stopDetector] is false only when the detector already stopped itself after a gesture. */
        fun finish(result: Boolean?, stopDetector: Boolean) {
            if (done) return
            done = true
            mainHandler.removeCallbacks(this)
            if (headGesturePrompt === this) headGesturePrompt = null
            if (stopDetector) {
                // Also stops head tracking (GestureDetector.stopDetection without doNotStop).
                try {
                    gestureDetector?.stopDetection()
                } catch (e: Exception) {
                    Log.w(TAG, "gesture detector not stopped: ${e.javaClass.simpleName}")
                }
            }
            Log.d(TAG, "Head gesture prompt ended: ${headGestureName(result)}")
            deliverHeadGesture(onResult, result)
        }
    }

    private fun headGestureName(result: Boolean?): String = when (result) {
        true -> "nod"
        false -> "shake"
        null -> "none"
    }

    /** A failing caller callback must not take the service down. */
    private fun deliverHeadGesture(onResult: (Boolean?) -> Unit, result: Boolean?) {
        try {
            onResult(result)
        } catch (e: Exception) {
            Log.w(TAG, "head gesture callback failed: ${e.javaClass.simpleName}")
        }
    }

    /**
     * Asks the wearer for a nod (true) or a head shake (false), for Announce Notifications and
     * VoIP call gestures. [onResult] runs exactly once, on the main thread; null means timeout or
     * head tracking unavailable: no gesture detector, AirPods not connected or not worn, another
     * prompt in progress, or head tracking already in use (Head Tracking screen, a ringing or
     * active phone call, the connect-time probe), whose gesture detector must not be cut off.
     * GestureDetector.startDetection starts head tracking itself and stops it after a gesture;
     * the timeout stops both. Phone calls keep their own path (handleIncomingCall).
     */
    fun askHeadGesture(timeoutMs: Long = 8_000, onResult: (Boolean?) -> Unit) {
        mainHandler.post {
            val detector = gestureDetector
            val refusal = when {
                detector == null -> "no gesture detector"
                !_connected.value -> "not connected"
                !_wearing.value -> "not worn"
                headGesturePrompt != null -> "another prompt in progress"
                isHeadTrackingActive || isInCall -> "head tracking in use"
                else -> null
            }
            if (detector == null || refusal != null) {
                Log.d(TAG, "Head gesture prompt not started: $refusal")
                deliverHeadGesture(onResult, null)
                return@post
            }
            val prompt = HeadGesturePrompt(onResult)
            headGesturePrompt = prompt
            mainHandler.postDelayed(prompt, timeoutMs.coerceAtLeast(0L))
            Log.d(TAG, "Head gesture prompt started")
            try {
                detector.startDetection { accepted ->
                    // Posted, so the result arrives after the detector has stopped itself.
                    mainHandler.post { prompt.finish(accepted, stopDetector = false) }
                }
            } catch (e: Exception) {
                Log.w(TAG, "head gesture prompt failed: ${e.javaClass.simpleName}")
                prompt.finish(null, stopDetector = true)
            }
        }
    }

    private fun answerCall() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val telecomManager = getSystemService(TELECOM_SERVICE) as TelecomManager
                if (checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) != PackageManager.PERMISSION_GRANTED) {
                    throw SecurityException("ANSWER_PHONE_CALLS not granted")
                }
                telecomManager.acceptRingingCall() // TODO: Switch to InCallService (needs CDM association)
            } else {
                val telephonyService = getSystemService(TELEPHONY_SERVICE) as TelephonyManager
                val telephonyClass = Class.forName(telephonyService.javaClass.name)
                val method = telephonyClass.getDeclaredMethod("getITelephony")
                method.isAccessible = true
                val telephonyInterface = method.invoke(telephonyService)
                val answerCallMethod =
                    telephonyInterface.javaClass.getDeclaredMethod("answerRingingCall")
                answerCallMethod.invoke(telephonyInterface)
            }

            sendToast(getString(R.string.toast_call_answered))
        } catch (e: Exception) {
            e.printStackTrace()
            sendToast(getString(R.string.toast_call_answer_failed))
        } finally {
            islandWindow?.close()
        }
    }

    private fun rejectCall() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val telecomManager = getSystemService(TELECOM_SERVICE) as TelecomManager
                if (checkSelfPermission(Manifest.permission.ANSWER_PHONE_CALLS) != PackageManager.PERMISSION_GRANTED) {
                    throw SecurityException("ANSWER_PHONE_CALLS not granted")
                }
                telecomManager.endCall() // TODO: Switch to InCallService (needs CDM association)
            } else {
                val telephonyService = getSystemService(TELEPHONY_SERVICE) as TelephonyManager
                val telephonyClass = Class.forName(telephonyService.javaClass.name)
                val method = telephonyClass.getDeclaredMethod("getITelephony")
                method.isAccessible = true
                val telephonyInterface = method.invoke(telephonyService)
                val endCallMethod = telephonyInterface.javaClass.getDeclaredMethod("endCall")
                endCallMethod.invoke(telephonyInterface)
            }

            sendToast(getString(R.string.toast_call_declined))
        } catch (e: Exception) {
            e.printStackTrace()
            sendToast(getString(R.string.toast_call_decline_failed))
        } finally {
            islandWindow?.close()
        }
    }

    fun sendToast(message: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    fun processHeadTrackingData(data: ByteArray) {
        val (horizontal, vertical) = MotionReport.gestureAxes(data) ?: return
        try {
            gestureDetector?.processHeadOrientation(horizontal, vertical)
        } catch (e: Exception) {
            Log.w(TAG, "gesture detector failed: ${PacketRedactor.summary(data)} ${e.javaClass.simpleName}")
        }
    }

    private lateinit var connectionReceiver: BroadcastReceiver

    private fun resToUri(resId: Int): Uri? {
        return try {
            Uri.Builder().scheme(ContentResolver.SCHEME_ANDROID_RESOURCE)
                .authority("io.github.ascii2741.xpods")
                .appendPath(applicationContext.resources.getResourceTypeName(resId))
                .appendPath(applicationContext.resources.getResourceEntryName(resId)).build()
        } catch (_: Resources.NotFoundException) {
            null
        }
    }

    @Suppress("PrivatePropertyName")
    private val VENDOR_SPECIFIC_HEADSET_EVENT_IPHONEACCEV = "+IPHONEACCEV"

    @Suppress("PrivatePropertyName")
    private val VENDOR_SPECIFIC_HEADSET_EVENT_IPHONEACCEV_BATTERY_LEVEL = 1

    @Suppress("PrivatePropertyName")
    private val APPLE = 0x004C

    @Suppress("PrivatePropertyName")
    private val ACTION_BATTERY_LEVEL_CHANGED =
        "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"

    @Suppress("PrivatePropertyName")
    private val EXTRA_BATTERY_LEVEL = "android.bluetooth.device.extra.BATTERY_LEVEL"

    @Suppress("PrivatePropertyName")
    private val PACKAGE_ASI = "com.google.android.settings.intelligence"

    @Suppress("PrivatePropertyName")
    private val ACTION_ASI_UPDATE_BLUETOOTH_DATA = "batterywidget.impl.action.update_bluetooth_data"

    @SuppressLint("MissingPermission")
    fun broadcastBatteryInformation() {
        // The headset and battery-level broadcasts are system-protected; only a privileged build may send them.
        if (device == null || checkSelfPermission("android.permission.BLUETOOTH_PRIVILEGED") != PackageManager.PERMISSION_GRANTED) return

        val batteryList = getBattery()
        val leftBattery = batteryList.find { it.component == BatteryComponent.LEFT }
        val rightBattery = batteryList.find { it.component == BatteryComponent.RIGHT }

        // Calculate unified battery level (minimum of left and right)
        val batteryUnified = minOf(
            leftBattery?.level ?: 100, rightBattery?.level ?: 100
        )

        // Check charging status
        val isLeftCharging = leftBattery?.status == BatteryStatus.CHARGING
        val isRightCharging = rightBattery?.status == BatteryStatus.CHARGING
        isLeftCharging && isRightCharging

        // Create arguments for vendor-specific event
        val arguments = arrayOf<Any>(
            1, // Number of key/value pairs
            VENDOR_SPECIFIC_HEADSET_EVENT_IPHONEACCEV_BATTERY_LEVEL, // IndicatorType: Battery Level
            batteryUnified // Battery Level
        )

        // Broadcast vendor-specific event
        val intent = Intent(BluetoothHeadset.ACTION_VENDOR_SPECIFIC_HEADSET_EVENT).apply {
            putExtra(
                BluetoothHeadset.EXTRA_VENDOR_SPECIFIC_HEADSET_EVENT_CMD,
                VENDOR_SPECIFIC_HEADSET_EVENT_IPHONEACCEV
            )
            putExtra(
                BluetoothHeadset.EXTRA_VENDOR_SPECIFIC_HEADSET_EVENT_CMD_TYPE,
                BluetoothHeadset.AT_CMD_TYPE_SET
            )
            putExtra(BluetoothHeadset.EXTRA_VENDOR_SPECIFIC_HEADSET_EVENT_ARGS, arguments)
            putExtra(BluetoothDevice.EXTRA_DEVICE, device)
            putExtra(BluetoothDevice.EXTRA_NAME, device?.name)
            addCategory("${BluetoothHeadset.VENDOR_SPECIFIC_HEADSET_EVENT_COMPANY_ID_CATEGORY}.$APPLE")
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                sendBroadcastAsUser(
                    intent,
                    UserHandle.getUserHandleForUid(-1),
                    Manifest.permission.BLUETOOTH_CONNECT
                )
            } else {
                sendBroadcastAsUser(intent, UserHandle.getUserHandleForUid(-1))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send vendor-specific event: ${e.message}")
        }

        // Broadcast battery level changes
        val batteryIntent = Intent(ACTION_BATTERY_LEVEL_CHANGED).apply {
            putExtra(BluetoothDevice.EXTRA_DEVICE, device)
            putExtra(EXTRA_BATTERY_LEVEL, batteryUnified)
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                sendBroadcast(batteryIntent, Manifest.permission.BLUETOOTH_CONNECT)
            } else {
                sendBroadcastAsUser(batteryIntent, UserHandle.getUserHandleForUid(-1))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send battery level broadcast: ${e.message}")
        }

        // Update Android Settings Intelligence's battery widget
        val statusIntent = Intent(ACTION_ASI_UPDATE_BLUETOOTH_DATA).apply {
            setPackage(PACKAGE_ASI)
            putExtra(ACTION_BATTERY_LEVEL_CHANGED, intent)
        }

        try {
            sendBroadcastAsUser(statusIntent, UserHandle.getUserHandleForUid(-1))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to send ASI battery level broadcast: ${e.message}")
        }

        Log.d(TAG, "Broadcast battery level $batteryUnified% to system")
    }

    private fun setMetadatas(d: BluetoothDevice) {
        if (checkSelfPermission("android.permission.BLUETOOTH_PRIVILEGED") != PackageManager.PERMISSION_GRANTED) {
            Log.d(TAG, "no permission BLUETOOTH_PRIVILEGED, returning")
            return
        }
        Log.d(TAG, "has permission BLUETOOTH_PRIVILEGED, proceeding")
        d.let { device ->
            val instance = airpodsInstance
            if (instance != null) {
                val metadataSet = SystemApisUtils.setMetadata(
                    device, device.METADATA_MODEL_NAME, instance.model.name.toByteArray()
                ) && SystemApisUtils.setMetadata(
                    device,
                    device.METADATA_DEVICE_TYPE,
                    device.DEVICE_TYPE_UNTETHERED_HEADSET.toByteArray()
                ) && SystemApisUtils.setMetadata(
                    device,
                    device.METADATA_UNTETHERED_CASE_ICON,
                    resToUri(instance.model.caseRes).toString().toByteArray()
                ) && SystemApisUtils.setMetadata(
                    device,
                    device.METADATA_UNTETHERED_RIGHT_ICON,
                    resToUri(instance.model.rightBudsRes).toString().toByteArray()
                ) && SystemApisUtils.setMetadata(
                    device,
                    device.METADATA_UNTETHERED_LEFT_ICON,
                    resToUri(instance.model.leftBudsRes).toString().toByteArray()
                ) && SystemApisUtils.setMetadata(
                    device,
                    device.METADATA_MANUFACTURER_NAME,
                    instance.model.manufacturer.toByteArray()
                ) && SystemApisUtils.setMetadata(
                    device, device.METADATA_COMPANION_APP, "io.github.ascii2741.xpods".toByteArray()
                ) && SystemApisUtils.setMetadata(
                    device,
                    device.METADATA_UNTETHERED_CASE_LOW_BATTERY_THRESHOLD,
                    "20".toByteArray()
                ) && SystemApisUtils.setMetadata(
                    device,
                    device.METADATA_UNTETHERED_LEFT_LOW_BATTERY_THRESHOLD,
                    "20".toByteArray()
                ) && SystemApisUtils.setMetadata(
                    device,
                    device.METADATA_UNTETHERED_RIGHT_LOW_BATTERY_THRESHOLD,
                    "20".toByteArray()
                )
                Log.d(TAG, "Metadata set: $metadataSet")
            } else {
                Log.w(
                    TAG,
                    "AirPods demoInstance is not of type AirPodsInstance, skipping metadata setting"
                )
            }
        }
    }

    @Suppress("ClassName")
    private object bluetoothReceiver : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(context: Context?, intent: Intent) {
            val service = ServiceManager.getService() ?: return
            if (intent.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                // Scan results stop with the adapter; restart on, and drop the case advert and links off.
                when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                    BluetoothAdapter.STATE_ON -> service.bleManager.startScanning()
                    BluetoothAdapter.STATE_OFF -> {
                        service.bleManager.clearCaseStatus()
                        service.forgetLinks()
                    }
                }
                return
            }
            val bluetoothDevice = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(
                    "android.bluetooth.device.extra.DEVICE", BluetoothDevice::class.java
                )
            } else {
                intent.getParcelableExtra("android.bluetooth.device.extra.DEVICE") as BluetoothDevice?
            }
            val action = intent.action
            if (bluetoothDevice != null && !action.isNullOrEmpty()) {
                Log.d(TAG, "Received bluetooth connection broadcast: action=$action")
                service.onDeviceEvent(action, bluetoothDevice, intent)
            }
        }
    }

    /**
     * Finds AirPods as their link comes up (ACL, A2DP, a new bond or an SDP answer) and forgets
     * them as it goes. Main thread, from [bluetoothReceiver]. Logs the action only.
     */
    @SuppressLint("MissingPermission")
    private fun onDeviceEvent(action: String, device: BluetoothDevice, intent: Intent) {
        val address = device.address
        when (action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> aclUp.add(address)
            "android.bluetooth.a2dp.profile.action.CONNECTION_STATE_CHANGED" -> {
                if (intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1) != BluetoothProfile.STATE_CONNECTED) return
                aclUp.add(address)
            }
            BluetoothDevice.ACTION_UUID -> Unit
            BluetoothDevice.ACTION_BOND_STATE_CHANGED -> when (intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR)) {
                BluetoothDevice.BOND_BONDED -> Unit
                BluetoothDevice.BOND_NONE -> {
                    dropLinks(address)
                    // Unpaired: its saved slots hold its proximity keys and serial numbers.
                    val slots = PairPrefs.slotsOf(sharedPreferences.all.keys, address)
                    if (slots.isNotEmpty()) sharedPreferences.edit { slots.forEach { remove(it) } }
                    lastSeenStore.forget(address)
                    return
                }
                else -> return
            }
            BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                dropLinks(address)
                followLinkedPair()
                return
            }
            else -> return
        }
        val uuids = device.uuids
        @Suppress("DEPRECATION") val sdpAnswer = intent.getParcelableArrayExtra(BluetoothDevice.EXTRA_UUID)
        // Bonded only: a new bond can report its UUIDs before BOND_BONDED, which then retriggers.
        val hasAacp = device.bondState == BluetoothDevice.BOND_BONDED &&
            (uuids?.contains(AACP_UUID) == true || sdpAnswer?.contains(AACP_UUID) == true)
        val linkUp = address in aclUp
        val decision = ServiceLogic.detectAction(
            hasAacpUuid = hasAacp,
            linkUp = linkUp,
            newlyLinked = hasAacp && linkUp && linkedPairs.add(address),
            // After a user Disconnect only a newly linked pair reopens AACP, until that pair's link drops.
            anyActiveOrPending = pendingAddress.get() != null || activeSocket.get()?.isConnected == true ||
                userDisconnected != null,
            uuidsEmpty = uuids.isNullOrEmpty(),
            bondedOrBonding = device.bondState != BluetoothDevice.BOND_NONE,
            sdpRequested = address in sdpRequested
        )
        Log.d(TAG, "Bluetooth event: action=$action, decision=$decision")
        when (decision) {
            ServiceLogic.DetectAction.ACTIVATE -> sendBroadcast(
                Intent(AirPodsNotifications.AIRPODS_CONNECTION_DETECTED).putExtra("device", device).setPackage(packageName)
            )
            ServiceLogic.DetectAction.FETCH_UUIDS -> {
                sdpRequested.add(address)
                device.fetchUuidsWithSdp()
            }
            ServiceLogic.DetectAction.IGNORE -> Unit
        }
    }

    private fun dropLinks(address: String) {
        aclUp.remove(address)
        linkedPairs.remove(address)
        sdpRequested.remove(address)
        if (userDisconnected == address) userDisconnected = null
        // Nothing to wait for any more.
        if (address.equals(pendingAddress.get(), ignoreCase = true)) retryNow.trySend(Unit)
    }

    /** Bluetooth turned off: no link is up any more. */
    private fun forgetLinks() {
        aclUp.clear()
        linkedPairs.clear()
        sdpRequested.clear()
        userDisconnected = null
        retryNow.trySend(Unit)
    }

    /** True when the saved pair is not linked but another AirPods pair is, so the saved one is not in use. */
    private fun otherPairInUse(): Boolean =
        ServiceLogic.choosePair(linkedPairs, macAddress)?.equals(macAddress, ignoreCase = true) == false

    /** True when [device] (the connected socket's pair) is the saved pair whose prefs are live. */
    private fun isActivePair(): Boolean = device?.address?.equals(macAddress, ignoreCase = true) == true

    @SuppressLint("MissingPermission")
    private fun bondedDevice(address: String): BluetoothDevice? = runCatching {
        getSystemService(BluetoothManager::class.java).adapter.bondedDevices.find { it.address.equals(address, ignoreCase = true) }
    }.getOrNull()

    @SuppressLint("MissingPermission")
    override fun knownPairs(): List<KnownPair> = PairDirectory.build(
        prefs = sharedPreferences.all,
        // Empty without the Bluetooth permission.
        bonded = runCatching {
            getSystemService(BluetoothManager::class.java).adapter.bondedDevices
                .filter { it.uuids?.contains(AACP_UUID) == true }
                .map { it.address to it.name }
        }.getOrDefault(emptyList()),
        saved = macAddress,
        connectedAddress = device?.address.takeIf { _connected.value },
        linked = linkedPairs.toSet(),
        lastSeen = lastSeenStore::load
    )

    override fun usePair(id: String): Boolean {
        if (linkedPairs.none { it.equals(id, ignoreCase = true) }) return false
        val target = bondedDevice(id) ?: return false
        userDisconnected = null
        activatePair(target, userRequested = true)
        return true
    }

    /**
     * Once the saved pair's link is gone and nothing is connected or connecting, follows another
     * linked pair. A user disconnect while the buds stay linked therefore stays disconnected. Main thread.
     */
    private fun followLinkedPair() {
        if (destroyed || pendingAddress.get() != null || activeSocket.get() != null) return
        // Bluetooth turning off drops every link in no fixed order: never switch pairs for that.
        if (getSystemService(BluetoothManager::class.java).adapter?.isEnabled != true) return
        if (linkedPairs.any { it.equals(macAddress, ignoreCase = true) }) return
        ServiceLogic.choosePair(linkedPairs, macAddress)?.let { bondedDevice(it) }?.let { activatePair(it) }
    }

    /**
     * The only place that changes the active pair. Main thread. A different pair closes the current
     * socket, drops per-connection state, swaps the per-pair prefs ([PairPrefs]) and then connects;
     * the saved pair just connects, as before multi-pair support. [userRequested]: the user chose
     * [target], so a worn pair does not hold it back.
     */
    @SuppressLint("MissingPermission")
    private fun activatePair(target: BluetoothDevice, userRequested: Boolean = false) {
        val connected = activeSocket.get()?.takeIf { it.isConnected }
        val decision = ServiceLogic.pairSwitch(
            target = target.address,
            pending = pendingAddress.get(),
            activeAddress = connected?.let { device?.address },
            wearingActive = _wearing.value,
            saved = macAddress,
            userRequested = userRequested
        )
        Log.d(TAG, "Pair activation: $decision")
        // Its link came back while a connect waits for the next attempt.
        if (decision == ServiceLogic.PairSwitch.ALREADY_ACTIVE) retryNow.trySend(Unit)
        if (decision == ServiceLogic.PairSwitch.ALREADY_ACTIVE || decision == ServiceLogic.PairSwitch.KEEP_WORN) return
        // Another pair's socket: a hand-over, so no left-behind alert.
        activeSocket.get()?.let { onSocketClosed(it, expected = true) }
        if (decision == ServiceLogic.PairSwitch.SWITCH) {
            // Nothing of the previous pair may show for this one; the view model reloads on mac_address.
            batteryNotification.setBatteryDirect(null, false, null, false, null, false)
            batteryChanged.tryEmit(Unit)
            earDetectionNotification.status = listOf(0x01, 0x01)
            ancNotification.setStatus(byteArrayOf(1))
            otherDeviceTookOver = false
            disconnectedBecauseReversed = false
            handleIncomingCallOnceConnected = false
            isHeadTrackingActive = false
            gestureDetector?.stopDetection()
            HeadTracking.reset()
            MediaController.pausedWhileTakingOver = false
            bleManager.resetForPairChange()
            batteryAlerts.onPairChanged()
            synchronized(routineLock) { routinePrev = RoutineEngine.Snapshot(false, null, false) }
        }
        // One edit on the main thread: the listeners update config and macAddress before the connect.
        // Also for the saved pair: its live values can still belong to another pair (an older build
        // moved mac_address alone); otherwise this only re-puts the unchanged mac_address.
        sharedPreferences.edit {
            for ((key, value) in PairPrefs.planSwitch(sharedPreferences.all, macAddress, target.address) { bondedDevice(it) != null }) {
                when (value) {
                    null -> remove(key)
                    is String -> putString(key, value)
                    is Boolean -> putBoolean(key, value)
                    is Int -> putInt(key, value)
                    is Long -> putLong(key, value)
                    is Float -> putFloat(key, value)
                }
            }
        }
        // A connect that published its socket during the swap: connectToSocket re-checks macAddress
        // after publishing, this re-checks the socket after the swap, so one of the two closes it.
        activeSocket.get()?.let { onSocketClosed(it, expected = true) }
        if (config.deviceName == "AirPods") target.name?.let { name -> sharedPreferences.edit { putString("name", name) } }
        seedDefaultPrefs()
        setMetadatas(target)
        // An earlier Disconnect ends here, or connectToSocket would drop the new socket.
        userDisconnected = null
        pendingAddress.set(target.address)
        startConnect(target, manual = userRequested)
    }

    /**
     * Connects to [target] and tries again after a failure while its Bluetooth link stays up. One series at a
     * time; the caller has put the address into [pendingAddress]. [manual]: the user asked for it. Main thread.
     */
    private fun startConnect(target: BluetoothDevice, manual: Boolean) {
        val address = target.address
        val adapter = getSystemService(BluetoothManager::class.java).adapter
        // A series still running belongs to another pair.
        connectJob?.cancel()
        retryNow.tryReceive()
        _connecting.value = true
        val job = CoroutineScope(Dispatchers.IO).launch {
            try {
                var attempt = 0
                while (true) {
                    val result = connectToSocket(adapter, target, manual && attempt == 0)
                    if (result == ConnectRetryPolicy.Result.CONNECTED && manual) connectAudio(this@AirPodsService, target)
                    if (result != ConnectRetryPolicy.Result.FAILED) break
                    attempt++
                    val wait = ConnectRetryPolicy.delayMs(attempt) ?: break
                    if (!mayRetry(address, adapter)) break
                    if (withTimeoutOrNull(wait) { retryNow.receive() } != null) attempt = 0
                    if (!mayRetry(address, adapter)) break
                }
            } finally {
                pendingAddress.compareAndSet(address, null)
            }
        }
        connectJob = job
        job.invokeOnCompletion {
            mainHandler.post {
                if (connectJob !== job) return@post
                _connecting.value = false
                // It held pendingAddress until now, which keeps a linked pair from being followed.
                followLinkedPair()
            }
        }
    }

    private fun mayRetry(address: String, adapter: BluetoothAdapter): Boolean =
        !destroyed && adapter.isEnabled && linkedPairs.any { it.equals(address, ignoreCase = true) } &&
            !address.equals(userDisconnected, ignoreCase = true) && address.equals(macAddress, ignoreCase = true)

    val externalBroadcastFilter = IntentFilter().apply {
        addAction("io.github.ascii2741.xpods.SET_ANC_MODE")
        addAction("io.github.ascii2741.xpods.CONVO_DETECT")
    }
    var externalBroadcastReceiver: BroadcastReceiver? = null

    @SuppressLint("InlinedApi", "MissingPermission", "UnspecifiedRegisterReceiverFlag")
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "Service started with intent action: ${intent?.action}")

        // Refused earlier: Android ends the app when a foreground start is not followed by this.
        // Asked from Android, which can take the foreground state away while the service goes on.
        if (foregroundServiceType == ServiceInfo.FOREGROUND_SERVICE_TYPE_NONE) {
            startForegroundNotification()
            // It takes the place of a status that is showing.
            refreshStatusNotification()
        }
        // Permissions granted since onCreate.
        lookForAirPodsIfAllowed()
        registerPhoneStateIfAllowed()

        if (intent?.action == ACTION_SET_LISTENING_MODE) setListeningMode(intent.getIntExtra("mode", 0))
        if (intent?.action == SleepTimer.ACTION_CANCEL) SleepTimer.cancel()
        if (intent?.action == "io.github.ascii2741.xpods.RECONNECT_AFTER_REVERSE") {
            Log.d(TAG, "reconnect after reversed received, taking over")
            disconnectedBecauseReversed = false
            otherDeviceTookOver = false
            refreshStatusNotification()
            takeOver("music", manualTakeOverAfterReversed = true)
        }

        return START_STICKY
    }

    @RequiresApi(Build.VERSION_CODES.R)
    @SuppressLint("MissingPermission", "HardwareIds")
    fun takeOver(
        takingOverFor: String,
        manualTakeOverAfterReversed: Boolean = false,
        startHeadTrackingAgain: Boolean = false
    ) {
        if (takingOverFor == "reverse") {
            aacpManager.sendControlCommand(
                AACPManager.Companion.ControlCommandIdentifiers.OWNS_CONNECTION.value, 1
            )
            aacpManager.sendMediaInformataion(
                localMac
            )
            aacpManager.sendHijackReversed(
                localMac
            )
            connectAudio(
                this@AirPodsService, device
            )
            otherDeviceTookOver = false
        }
        val ownsConnection = aacpManager.getControlCommandStatus(AACPManager.Companion.ControlCommandIdentifiers.OWNS_CONNECTION)?.value?.get(0)?.toInt()
        Log.d(
            TAG, "owns connection: $ownsConnection"
        )
        if (BluetoothConnectionManager.aacpSocket?.isConnected == true) {
            if (!XposedRemotePrefProvider.create().getBoolean("vendor_id_hook", false) || ownsConnection == 0) {
                Log.d(TAG, "not taking over, vendorid is probably not set to apple")
                return
            }
            if (aacpManager.getControlCommandStatus(AACPManager.Companion.ControlCommandIdentifiers.OWNS_CONNECTION)?.value[0]?.toInt() != 1 || (aacpManager.audioSource?.mac != localMac && aacpManager.audioSource?.type != AACPManager.Companion.AudioSourceType.NONE)) {
                if (disconnectedBecauseReversed) {
                    if (manualTakeOverAfterReversed) {
                        Log.d(TAG, "forcefully taking over despite reverse as user requested")
                        disconnectedBecauseReversed = false
                    } else {
                        Log.d(
                            TAG,
                            "connected locally, but can not hijack as other device had reversed"
                        )
                        return
                    }
                }

                Log.d(TAG, "already connected locally, hijacking connection by asking AirPods")
                aacpManager.sendControlCommand(
                    AACPManager.Companion.ControlCommandIdentifiers.OWNS_CONNECTION.value, 1
                )
                aacpManager.sendMediaInformataion(
                    localMac
                )
                aacpManager.sendSmartRoutingShowUI(
                    localMac
                )
                aacpManager.sendHijackRequest(
                    localMac
                )
                otherDeviceTookOver = false
                connectAudio(this, device)
                showIsland(
                    this,
                    getBattery()
                        .find { it.component == BatteryComponent.LEFT }?.level!!.coerceAtMost(
                            getBattery()
                                .find { it.component == BatteryComponent.RIGHT }?.level!!
                        ),
                    IslandType.CONNECTED
                )

                CoroutineScope(Dispatchers.IO).launch {
                    delay(500) // a2dp takes time, and so does taking control + AirPods pause it for no reason after connecting
                    if (takingOverFor == "music") {
                        Log.d(TAG, "Resuming music after taking control")
                        MediaController.sendPlay(replayWhenPaused = true)
                    } else if (startHeadTrackingAgain) {
                        Log.d(TAG, "Starting head tracking again after taking control")
                        Handler(Looper.getMainLooper()).postDelayed({
                            startHeadTracking()
                        }, 500)
                    }
                    delay(1000) // should ideally have a callback when it's taken over because for some reason android doesn't dispatch when it's paused
                    if (takingOverFor == "music") {
                        Log.d(TAG, "resuming again just in case")
                        MediaController.sendPlay(force = true)
                    }
                }
            } else {
                Log.d(
                    TAG, "Already connected locally and already own connection, skipping takeover"
                )
            }
            return
        }

        // Another pair is the phone's audio device: never pull audio to the saved one.
        if (otherPairInUse()) {
            Log.d(TAG, "not taking over, another pair is connected")
            return
        }

        // A media takeover pauses the music and only ends (with the music resumed) once
        // connectAudio has connected A2DP, which needs BLUETOOTH_PRIVILEGED (root module).
        // Without it the music would stay paused and AACP would be reconnected against the
        // user's choice. Non-root phones reach this since they learn their own address
        // (onConnectedDevicesReceived), which lets MediaController ask for takeovers.
        if (takingOverFor == "music" &&
            checkSelfPermission("android.permission.BLUETOOTH_PRIVILEGED") != PackageManager.PERMISSION_GRANTED
        ) {
            Log.d(TAG, "not taking over for media: connecting A2DP needs BLUETOOTH_PRIVILEGED")
            return
        }

//        if (CrossDevice.isAvailable) {
//            Log.d(TAG, "CrossDevice is available, continuing")
//        }
//        else if (bleManager.getMostRecentStatus()?.isLeftInEar == true || bleManager.getMostRecentStatus()?.isRightInEar == true) {
//            Log.d(TAG, "At least one AirPod is in ear, continuing")
//        }
//        else {
//            Log.d(TAG, "CrossDevice not available and AirPods not in ear, skipping")
//            return
//        }

        if (bleManager.getMostRecentStatus()?.isLeftInEar == false && bleManager.getMostRecentStatus()?.isRightInEar == false) {
            Log.d(TAG, "Both AirPods are out of ear, not taking over audio")
            return
        }

        val shouldTakeOverPState = when (takingOverFor) {
            "music" -> config.takeoverWhenMediaStart
            "call" -> config.takeoverWhenRingingCall
            else -> false
        }

        if (!shouldTakeOverPState) {
            Log.d(TAG, "Not taking over audio, phone state takeover disabled")
            return
        }

        val shouldTakeOver = when (bleManager.getMostRecentStatus()?.connectionState) {
            "Disconnected" -> config.takeoverWhenDisconnected
            "Idle" -> config.takeoverWhenIdle
            "Music" -> config.takeoverWhenMusic
            "Call" -> config.takeoverWhenCall
            "Ringing" -> config.takeoverWhenCall
            "Hanging Up" -> config.takeoverWhenCall
            else -> false
        }

        if (!shouldTakeOver) {
            Log.d(TAG, "Not taking over audio, airpods state takeover disabled")
            return
        }

        if (takingOverFor == "music") {
            Log.d(TAG, "Pausing music so that it doesn't play through speakers")
            MediaController.pausedWhileTakingOver = true
            MediaController.sendPause(true)
        } else {
            handleIncomingCallOnceConnected = true
        }

        Log.d(TAG, "Taking over audio")
//        CrossDevice.sendRemotePacket(CrossDevicePackets.REQUEST_DISCONNECT.packet)

//        sharedPreferences.edit { putBoolean("CrossDeviceIsAvailable", false) }
        val bluetoothManager = getSystemService(BluetoothManager::class.java)
        val bluetoothAdapter = bluetoothManager.adapter
        // `device` is set only by connectToSocket, after the connect succeeded.
        val target = bluetoothAdapter.bondedDevices.find {
            it.address == macAddress
        }

        if (target != null) {
            if (config.bleOnlyMode) {
                // In BLE-only mode, just show connecting status without actual L2CAP connection
                Log.d(TAG, "BLE-only mode: showing connecting status without L2CAP connection")
                updateNotificationContent(
                    true, config.deviceName, getBattery()
                )
                // Set a temporary connecting state
//                isConnectedLocally = false // Keep as false since we're not actually connecting to L2CAP
            } else {
                // The takeover settings overrule an earlier Disconnect.
                userDisconnected = null
                // Pending, so neither the buds' own ACL event nor a second request starts another connect.
                if (!pendingAddress.compareAndSet(null, target.address)) {
                    retryNow.trySend(Unit)
                    connectAudio(this, target)
                    return
                }
                // The L2CAP connect blocks, and MediaController and the phone-state callback call this on the
                // main thread; connectAudio also resumes the music paused above, so a failure must reach it.
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        connectToSocket(bluetoothAdapter, target)
                    } finally {
                        pendingAddress.compareAndSet(target.address, null)
                    }
                    connectAudio(this@AirPodsService, target)
                }
//                isConnectedLocally = true
            }
        }
        showIsland(
            this,
            getBattery()
                .find { it.component == BatteryComponent.LEFT }?.level!!.coerceAtMost(
                    getBattery()
                        .find { it.component == BatteryComponent.RIGHT }?.level!!
                ),
            IslandType.TAKING_OVER
        )

//        CrossDevice.isAvailable = false
    }

    /**
     * One connect to [device]: blocks until the socket is up and set up, or has failed; the reader then runs
     * on its own. Never on the main thread. [manual]: the user waits for it, so a failure shows a toast.
     */
    @SuppressLint("MissingPermission", "UnspecifiedRegisterReceiverFlag")
    private fun connectToSocket(
        adapter: BluetoothAdapter, device: BluetoothDevice, manual: Boolean = false
    ): ConnectRetryPolicy.Result {
        if (BluetoothConnectionManager.aacpSocket?.isConnected == true) return ConnectRetryPolicy.Result.SKIPPED
        Log.d(TAG, "<LogCollector:Start> Connecting to socket")
        val uuid: ParcelUuid = ParcelUuid.fromString("74ec2172-0bad-4d01-8f77-997b2be0722a")
//        if (!isConnectedLocally) {
        val socket = try {
            createBluetoothSocket(adapter, device, uuid, 4097)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create BluetoothSocket: ${e.javaClass.simpleName}")
            if (manual) sendToast(getString(R.string.toast_connect_failed))
            // Another attempt would fail the same way.
            return ConnectRetryPolicy.Result.SKIPPED
        }

        // Another pair became active (its prefs are live now), the user disconnected or the service
        // stopped while this connect was in flight.
        fun superseded() = destroyed || !device.address.equals(macAddress, ignoreCase = true) ||
            device.address.equals(userDisconnected, ignoreCase = true)

        fun failed(): ConnectRetryPolicy.Result {
            if (manual) sendToast(getString(R.string.toast_connect_failed))
            return ConnectRetryPolicy.Result.FAILED
        }

        try {
            try {
                // connect() has no timeout of its own; closing the socket from another thread ends it.
                val closer = CoroutineScope(Dispatchers.Default).launch {
                    delay(ConnectRetryPolicy.CONNECT_TIMEOUT_MS)
                    runCatching { socket.close() }
                }
                try {
                    socket.connect()
                } finally {
                    closer.cancel()
                }
                // Drop this socket before it touches any shared state.
                if (superseded()) {
                    Log.d(TAG, "<LogCollector:Complete:Failed> connect superseded")
                    runCatching { socket.close() }
                    return ConnectRetryPolicy.Result.SKIPPED
                }
                // A previous reader that has not noticed its socket died yet: finish its
                // teardown now, before this socket's state is set up.
                activeSocket.get()?.let { stale -> if (stale !== socket) onSocketClosed(stale) }
                this@AirPodsService.device = device
                val xposedRemotePref = XposedRemotePrefProvider.create()
                val attSocket = if (xposedRemotePref.getBoolean("vendor_id_hook", false)) {
                    createBluetoothSocket(
                        adapter,
                        device,
                        ParcelUuid.fromString("00000000-0000-0000-0000-000000000000"),
                        31
                    )
                } else null
                attSocket?.connect()
                // Before the reader starts: it and the reads below use the shared socket.
                BluetoothConnectionManager.attSocket = attSocket

                if (attSocket != null) {
                    attManager.startReader()
                    attManager.readCharacteristic(ATTHandles.LOUD_SOUND_REDUCTION)
                    attManager.readCharacteristic(ATTHandles.TRANSPARENCY)
                    attManager.readCharacteristic(ATTHandles.HEARING_AID)
                }

                activeSocket.set(socket)
                // A switch or a Disconnect during the setup above: activatePair and disconnectAirPods look at
                // activeSocket after their change, this looks at the change after publishing; one side closes it.
                if (superseded()) {
                    Log.d(TAG, "<LogCollector:Complete:Failed> connect superseded")
                    onSocketClosed(socket, expected = true)
                    return ConnectRetryPolicy.Result.SKIPPED
                }
                // After the re-check, so a superseded socket never blocks the new pair's connect.
                BluetoothConnectionManager.aacpSocket = socket
                // The reader of the connection before can have set them once more after its teardown.
                earStatusReported = false
                modeReported = false
                connectedAtElapsed = SystemClock.elapsedRealtime()
                _connected.value = true
                mainHandler.post { registerPhoneStateIfAllowed() }
                // Back in range: no left-behind alert for the last disconnect.
                try {
                    leftBehind.onConnected()
                } catch (e: Exception) {
                    Log.w(TAG, "left-behind monitor failed: ${e.javaClass.simpleName}")
                }

                // Model-specific controls come from saved info only when it was saved for
                // this same pair; otherwise they wait for this socket's 0x1D packet.
                // (mac_address cannot be used: connectionReceiver overwrites it before this.)
                val seed = ServiceLogic.seedModelNumber(
                    device.address,
                    sharedPreferences.getString("airpods_info_mac", null),
                    config.airpodsModelNumber
                )
                airpodsInstance = seed?.let {
                    AirPodsInstance(
                        name = config.airpodsName,
                        model = AirPodsModels.resolve(it),
                        actualModelNumber = it,
                        serialNumber = config.airpodsSerialNumber,
                        leftSerialNumber = config.airpodsLeftSerialNumber,
                        rightSerialNumber = config.airpodsRightSerialNumber,
                        version1 = config.airpodsVersion1,
                        version2 = config.airpodsVersion2,
                        version3 = config.airpodsVersion3,
                    )
                }
                if (airpodsInstance != null) setMetadatas(device)

                updateNotificationContent(
                    true, config.deviceName, getBattery()
                )
                Log.d(TAG, "<LogCollector:Complete:Success> Socket connected")
                sharedPreferences.edit { putBoolean("connection_successful", true) }
                if (!sharedPreferences.contains("first_connection_successful_time")) {
                    sharedPreferences.edit {
                        putLong(
                            "first_connection_successful_time",
                            System.currentTimeMillis()
                        )
                    }
                }
                sendBroadcast(
                    Intent(AirPodsNotifications.AIRPODS_L2CAP_CONNECTED).setPackage(packageName)
                )
            } catch (e: Exception) {
                Log.d(
                    TAG, "<LogCollector:Complete:Failed> Socket not connected, ${e.javaClass.simpleName}"
                )
            }
            if (!socket.isConnected) {
                Log.d(TAG, "<LogCollector:Complete:Failed> socket not connected")
                if (activeSocket.get() === socket) onSocketClosed(socket) else runCatching { socket.close() }
                return failed()
            }
            if (activeSocket.get() !== socket) {
                // Setup failed after connect() (for example the ATT socket); no reader will own it.
                Log.d(TAG, "<LogCollector:Complete:Failed> socket setup did not finish")
                runCatching { socket.close() }
                return failed()
            }
            this@AirPodsService.device = device
            aacpManager.sendPacket(aacpManager.createHandshakePacket())
            aacpManager.sendSetFeatureFlagsPacket()
            aacpManager.sendNotificationRequest()
            Log.d(TAG, "Requesting proximity keys")
            aacpManager.sendRequestProximityKeys((AACPManager.Companion.ProximityKeyType.IRK.value + AACPManager.Companion.ProximityKeyType.ENC_KEY.value).toByte())
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    delay(200)
                    aacpManager.sendPacket(aacpManager.createHandshakePacket())
                    delay(200)
                    aacpManager.sendSetFeatureFlagsPacket()
                    delay(200)
                    aacpManager.sendNotificationRequest()
                    delay(200)
                    aacpManager.sendSomePacketIDontKnowWhatItIs()
                    delay(200)
                    aacpManager.sendRequestProximityKeys((AACPManager.Companion.ProximityKeyType.IRK.value + AACPManager.Companion.ProximityKeyType.ENC_KEY.value).toByte())
                    // Connect-time probe only: never take the connection over for it.
                    if (!handleIncomingCallOnceConnected) startHeadTracking(takeOverIfNeeded = false) else handleIncomingCall()
                    Handler(Looper.getMainLooper()).postDelayed({
                        // A later connection owns the socket now; leave it alone.
                        if (activeSocket.get() === socket) {
                            aacpManager.sendPacket(aacpManager.createHandshakePacket())
                            aacpManager.sendSetFeatureFlagsPacket()
                            aacpManager.sendNotificationRequest()
                            aacpManager.sendRequestProximityKeys(AACPManager.Companion.ProximityKeyType.IRK.value)
                            if (!handleIncomingCallOnceConnected) stopHeadTracking()
                        }
                    }, 5000)

                    setupStemActions()

                    val buffer = ByteArray(maxOf(2048, socket.maxReceivePacketSize))
                    while (socket.isConnected) {
                        val bytesRead = try {
                            socket.inputStream.read(buffer)
                        } catch (e: Exception) {
                            Log.d(TAG, "Socket read ended: ${e.javaClass.simpleName}")
                            break
                        }
                        if (bytesRead > 0) {
                            val data = buffer.copyOf(bytesRead)
                            try {
                                // Biometric reports and microphone audio never enter the packet log.
                                if (!AACPManager.isStreamPacket(data)) packetLog.add("AirPods", data)
                                if (BuildConfig.DEBUG && data.size > 4 && data[4] == 0x17.toByte()) {
                                    RtBuddyFrame.parse(data)?.let { frame -> Log.d(TAG, frame.describe(data)) }
                                }
                            } catch (e: Exception) {
                                Log.w(TAG, "Packet log failed: ${PacketRedactor.summary(data)} ${e.javaClass.simpleName}")
                            }
                            // A handler bug must not end the reader.
                            try {
                                aacpManager.receivePacket(data)
                            } catch (e: Exception) {
                                Log.w(TAG, "Packet handler failed: ${PacketRedactor.summary(data)} ${e.javaClass.simpleName}")
                            }
                        } else if (bytesRead == -1) {
                            Log.d(TAG, "socket closed (bytesRead = -1)")
                            break
                        }
                    }
                } finally {
                    onSocketClosed(socket)
                }
            }
            return ConnectRetryPolicy.Result.CONNECTED
        } catch (e: Exception) {
            Log.d(TAG, "Failed to connect to BluetoothConnectionManager.aacpSocket?: ${e.javaClass.simpleName}")
//                isConnectedLocally = false
            // The first packets could not be sent, so no reader owns the socket.
            if (activeSocket.get() === socket) onSocketClosed(socket) else runCatching { socket.close() }
            return failed()
        }
//        } else {
//            Log.d(TAG, "Already connected locally, skipping BluetoothConnectionManager.aacpSocket? connection (isConnectedLocally = $isConnectedLocally, BluetoothConnectionManager.aacpSocket?.isConnected = ${this::BluetoothConnectionManager.aacpSocket?.isInitialized && BluetoothConnectionManager.aacpSocket?.isConnected})")
//        }
    }

    /**
     * The only teardown. Every disconnect path (remote close, read error, user request, takeover by
     * another device, service destroy) ends here; the compare-and-set makes it run once per socket
     * and keeps a late call from an old reader away from a newer connection.
     * The camera remote is deliberately kept: it survives a reconnect.
     *
     * [expected] is true for disconnects this phone asked for (user request, hand-over to another
     * device, service destroy): those record the last-seen state but never arm the left-behind alert.
     */
    private fun onSocketClosed(socket: BluetoothSocket, expected: Boolean = false) {
        if (!activeSocket.compareAndSet(socket, null)) return
        Log.d(TAG, "AACP connection closed")
        // Nobody answers raw stem presses any more: let the AirPods act on every press themselves again.
        if (expected && airpodsInstance?.model?.capabilities?.contains(Capability.STEM_CONFIG) != false) {
            runCatching { aacpManager.sendStemConfigPacket() }
        }
        // No gesture can arrive any more: report null now instead of at the prompt's timeout.
        headGesturePrompt?.let { prompt ->
            mainHandler.post { prompt.finish(null, stopDetector = true) }
        }
        // Feature hooks read the last battery and ear state, so they run before it is cleared.
        runFeatureTeardown(expected)
        runCatching { MediaController.onConnectionClosed() }
        earStatusReported = false
        modeReported = false
        runCatching { socket.close() }
        // Closes the ATT socket and drops its values, so the next pair never shows this pair's.
        runCatching { attManager.disconnected() }
        if (BluetoothConnectionManager.aacpSocket === socket) BluetoothConnectionManager.aacpSocket = null
        BluetoothConnectionManager.attSocket = null
        aacpManager.disconnected()
        val address = device?.address
        val uptime = SystemClock.elapsedRealtime() - connectedAtElapsed
        device = null
        airpodsInstance = null
        popupShown = false
        suppressEarDetectionActions = false
        _connected.value = false
        _wearing.value = false
        routineTick()
        lastNotificationKey = null
        updateNotificationContent(false)
        // The view model and the QS tile still listen for this.
        sendBroadcast(Intent(AirPodsNotifications.AIRPODS_DISCONNECTED).setPackage(packageName))
        // Another linked pair takes over once this one's link is down too (checked on the main thread).
        mainHandler.post { followLinkedPair() }
        // The socket alone was lost: open it again. Everything is checked when the delay is over.
        if (address != null) mainHandler.postDelayed({
            val reopen = activeSocket.get() == null && pendingAddress.get() == null &&
                address.equals(macAddress, ignoreCase = true) && ConnectRetryPolicy.shouldReopen(
                    expected = expected,
                    uptimeMs = uptime,
                    linked = linkedPairs.any { it.equals(address, ignoreCase = true) },
                    userDisconnected = address.equals(userDisconnected, ignoreCase = true),
                    destroyed = destroyed
                )
            if (reopen) bondedDevice(address)?.let { activatePair(it) }
        }, ConnectRetryPolicy.REOPEN_DELAY_MS)
    }

    /**
     * Tells the features that the connection ended, while the last battery and ear state is still
     * known: usage, last seen and the left-behind alert, the heart-rate controller and the
     * low-battery notifications. Each hook is isolated so none can stop the teardown. Nothing here
     * is logged except exception class names.
     */
    private fun runFeatureTeardown(expected: Boolean) {
        usageTick(wearing = false, batteryReport = true)
        val batteries = getBattery()
        fun level(component: Int): Int? = batteries.find { it.component == component }
            ?.takeIf { it.status != BatteryStatus.DISCONNECTED && it.level in 0..100 }
            ?.level
        fun charging(component: Int): Boolean =
            batteries.find { it.component == component }?.status.let {
                it == BatteryStatus.CHARGING || it == BatteryStatus.OPTIMIZED_CHARGING
            }
        try {
            val seen = LastSeen(
                atMillis = System.currentTimeMillis(),
                left = level(BatteryComponent.LEFT),
                right = level(BatteryComponent.RIGHT),
                case = level(BatteryComponent.CASE),
                wasWearing = _wearing.value,
                // The ear packet reports the case directly (0x02); buds that are full or on a
                // case that is not charging them do not report charging.
                inCase = ServiceLogic.bothInCase(
                    earStatus = earDetectionNotification.status.takeIf { earStatusReported },
                    primaryIsLeft = aacpManager.primaryBud?.let {
                        it == AACPManager.Companion.StemPressBudType.LEFT
                    },
                    leftCharging = charging(BatteryComponent.LEFT),
                    rightCharging = charging(BatteryComponent.RIGHT)
                )
            )
            device?.address?.let { lastSeenStore.recordFor(it, seen) }
            if (expected) lastSeenStore.record(seen) else leftBehind.onDisconnected(seen)
        } catch (e: Exception) {
            Log.w(TAG, "last-seen hook failed: ${e.javaClass.simpleName}")
        }
        // Stopping before aacpManager.disconnected() keeps the controller from retrying a session
        // on the NOT_CONNECTED state that follows.
        if (heartRateControllerDelegate.isInitialized()) {
            try {
                heartRateController.onDisconnected()
            } catch (e: Exception) {
                Log.w(TAG, "heart-rate controller hook failed: ${e.javaClass.simpleName}")
            }
        }
        try {
            batteryAlerts.onDisconnected()
        } catch (e: Exception) {
            Log.w(TAG, "battery alerts hook failed: ${e.javaClass.simpleName}")
        }
    }

    private fun hasHeartRateSensor(model: AirPodsBase? = airpodsInstance?.model): Boolean =
        model?.capabilities?.contains(Capability.HRM) == true ||
            aacpManager.advertisedCapabilities?.has(AdvertisedCapabilities.HEART_RATE_MONITOR) == true

    /** Turns off a sensor left running by an earlier session; only while no session of ours runs. */
    private fun stopStaleHeartRate(model: AirPodsBase? = airpodsInstance?.model) {
        if (!hasHeartRateSensor(model)) return
        if (heartRateHub.state.value != HeartRateState.Idle) return
        aacpManager.heartRate.stopStale(config.airpodsVersion3)
    }

    fun disconnectForCD() {
        activeSocket.get()?.let { onSocketClosed(it, expected = true) }
        MediaController.pausedWhileTakingOver = false
        Log.d(TAG, "Disconnected from AirPods, showing island.")
        showIsland(
            this,
            getBattery()
                .find { it.component == BatteryComponent.LEFT }?.level!!.coerceAtMost(
                    getBattery()
                        .find { it.component == BatteryComponent.RIGHT }?.level!!
                ),
            IslandType.MOVED_TO_REMOTE
        )
        val bluetoothAdapter = getSystemService(BluetoothManager::class.java).adapter
        bluetoothAdapter.getProfileProxy(this, object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                if (profile == BluetoothProfile.A2DP) {
                    val connectedDevices = proxy.connectedDevices
                    if (connectedDevices.isNotEmpty()) {
                        MediaController.sendPause()
                    }
                }
                bluetoothAdapter.closeProfileProxy(profile, proxy)
            }

            override fun onServiceDisconnected(profile: Int) {}
        }, BluetoothProfile.A2DP)
//        isConnectedLocally = false
//        CrossDevice.isAvailable = true
    }

    fun disconnectAirPods() {
        // Before activeSocket is read: a connect that is just finishing looks at this after publishing its socket.
        pendingAddress.get()?.let { userDisconnected = it }
        val socket = activeSocket.get()
        if (socket == null) {
            // Ends the wait for the next attempt, if there is one.
            retryNow.trySend(Unit)
            return
        }
        // Teardown clears `device`; keep it for the profile disconnect below.
        val target = device
        userDisconnected = target?.address
        onSocketClosed(socket, expected = true)

        val bluetoothAdapter = getSystemService(BluetoothManager::class.java).adapter
        if (checkSelfPermission("android.permission.BLUETOOTH_PRIVILEGED") == PackageManager.PERMISSION_GRANTED){
            bluetoothAdapter.getProfileProxy(this, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                    if (profile == BluetoothProfile.A2DP) {
                        val connectedDevices = proxy.connectedDevices
                        if (connectedDevices.isNotEmpty()) {
                            MediaController.sendPause()
                        }
                    }
                    bluetoothAdapter.closeProfileProxy(profile, proxy)
                }

                override fun onServiceDisconnected(profile: Int) {}
            }, BluetoothProfile.A2DP)
            if (Build.VERSION.SDK_INT >= 37) {
                try {
                    target?.disconnect()
                } catch (e: Exception) {
                    Log.w(TAG, "device.disconnect() failed: ${e.javaClass.simpleName}")
                }
            }
        }
        if (checkSelfPermission("android.permission.MODIFY_PHONE_STATE") == PackageManager.PERMISSION_GRANTED){
            bluetoothAdapter.getProfileProxy(this, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                    if (profile == BluetoothProfile.HEADSET) {
                        val connectedDevices = proxy.connectedDevices
                        if (connectedDevices.isNotEmpty()) {
                            MediaController.sendPause()
                        }
                    }
                    bluetoothAdapter.closeProfileProxy(profile, proxy)
                }

                override fun onServiceDisconnected(profile: Int) {}
            }, BluetoothProfile.HEADSET)
        }
        Log.d(TAG, "Disconnected AirPods upon user request")
    }

    val earDetectionNotification = AirPodsNotifications.EarDetection()

    /**
     * True once the current connection sent an ear packet; [earDetectionNotification] keeps the
     * previous connection's bytes until then. Written by the reader, reset where a connection starts
     * and ends, read by the routines and the teardown.
     */
    @Volatile private var earStatusReported = false
    /** The same for the listening mode in [ancNotification]. */
    @Volatile private var modeReported = false
    val ancNotification = AirPodsNotifications.ANC()
    val batteryNotification = AirPodsNotifications.BatteryNotification()
    val conversationAwarenessNotification =
        AirPodsNotifications.ConversationAwarenessNotification()

    @Suppress("unused")
    fun setEarDetection(enabled: Boolean) {
        if (config.earDetectionEnabled != enabled) {
            config.earDetectionEnabled = enabled
            sharedPreferences.edit { putBoolean("automatic_ear_detection", enabled) }
        }
    }

    /**
     * The battery every screen shows: AACP levels, with the case taken from the case's own advert
     * while AACP reports it DISCONNECTED (see [ServiceLogic.withCaseAdvert]).
     */
    fun getBattery(): List<Battery> = ServiceLogic.withCaseAdvert(
        batteryNotification.getBattery(), bleCaseStatus, System.currentTimeMillis(), CASE_ADVERT_MAX_AGE_MS
    )

    fun getANC(): Int {
//        if (!isConnectedLocally && CrossDevice.isAvailable) {
//            ancNotification.setStatus(CrossDevice.ancBytes)
//        }
        return ancNotification.status
    }

    fun disconnectAudio(context: Context, device: BluetoothDevice?) {
        val bluetoothAdapter = context.getSystemService(BluetoothManager::class.java).adapter
        if (checkSelfPermission("android.permission.BLUETOOTH_PRIVILEGED") == PackageManager.PERMISSION_GRANTED) {
            bluetoothAdapter?.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                    if (profile == BluetoothProfile.A2DP) {
                        try {
                            if (proxy.getConnectionState(device) == BluetoothProfile.STATE_DISCONNECTED) {
                                Log.d(TAG, "Already disconnected from A2DP")
                                return
                            }
                            val method = proxy.javaClass.getMethod(
                                "setConnectionPolicy", BluetoothDevice::class.java, Int::class.java
                            )
                            Log.d(TAG, "calling A2DP.setConnectionPolicy to 0")
                            method.invoke(proxy, device, 0)
                        } catch (e: Exception) {
                            e.printStackTrace()
                        } finally {
                            bluetoothAdapter.closeProfileProxy(BluetoothProfile.A2DP, proxy)
                        }
                    }
                }

                override fun onServiceDisconnected(profile: Int) {}
            }, BluetoothProfile.A2DP)
        } else {
            Log.d(TAG, "not disconnecting A2DP, no BLUETOOTH_PRIVILEGED permission")
        }
        if (checkSelfPermission("android.permission.MODIFY_PHONE_STATE") == PackageManager.PERMISSION_GRANTED) {
            bluetoothAdapter?.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                    if (profile == BluetoothProfile.HEADSET) {
                        try {
                            val method =
                                proxy.javaClass.getMethod(
                                    "setConnectionPolicy",
                                    BluetoothDevice::class.java,
                                    Int::class.java
                                )
                            Log.d(TAG, "calling HEADSET.setConnectionPolicy to 0")
                            method.invoke(proxy, device, 0)
                        } catch (e: Exception) {
                            e.printStackTrace()
                        } finally {
                            bluetoothAdapter.closeProfileProxy(BluetoothProfile.HEADSET, proxy)
                        }
                    }
                }

                override fun onServiceDisconnected(profile: Int) {}
            }, BluetoothProfile.HEADSET)
        } else {
            Log.d(TAG, "not disconnecting HEADSET, no MODIFIY_PHONE_STATE permission")
        }
    }

    fun connectAudio(context: Context, device: BluetoothDevice?) {
        val bluetoothAdapter = context.getSystemService(BluetoothManager::class.java).adapter

        bluetoothAdapter?.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                if (profile == BluetoothProfile.A2DP) {
                    if (context.checkSelfPermission("android.permission.BLUETOOTH_PRIVILEGED") == PackageManager.PERMISSION_GRANTED) {
                        try {
                            val policyMethod = proxy.javaClass.getMethod(
                                "setConnectionPolicy",
                                BluetoothDevice::class.java,
                                Int::class.java
                            )
                            Log.d(TAG, "calling A2DP.setConnectionPolicy to 100")
                            policyMethod.invoke(proxy, device, 100)

                            val connectMethod =
                                proxy.javaClass.getMethod("connect", BluetoothDevice::class.java)
                            connectMethod.invoke(
                                proxy, device
                            )
                        } catch (e: Exception) {
                            e.printStackTrace()
                        } finally {
                            bluetoothAdapter.closeProfileProxy(BluetoothProfile.A2DP, proxy)
                            if (MediaController.pausedWhileTakingOver) {
                                MediaController.sendPlay()
                            }
                        }
                    }
                    else {
                        try {
                            val connectMethod =
                                proxy.javaClass.getMethod("connect", BluetoothDevice::class.java)
                            connectMethod.invoke(
                                proxy, device
                            )
                            Log.d(TAG, "not setting connection policy for A2DP, no BLUETOOTH_PRIVILEGED permission. just called connect")
                        } catch (e: Exception) {
                            // A hidden API that recent Android versions reserve for privileged apps.
                            Log.d(TAG, "A2DP connect not available: ${e.javaClass.simpleName}")
                        } finally {
                            bluetoothAdapter.closeProfileProxy(BluetoothProfile.A2DP, proxy)
                            // A2DP may not have connected: music paused for a takeover must not
                            // stay paused.
                            if (MediaController.pausedWhileTakingOver) {
                                MediaController.sendPlay()
                            }
                        }
                    }
                }
            }

            override fun onServiceDisconnected(profile: Int) {}
        }, BluetoothProfile.A2DP)

        bluetoothAdapter?.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                if (profile == BluetoothProfile.HEADSET) {
                    if (checkSelfPermission("android.permission.MODIFY_PHONE_STATE") == PackageManager.PERMISSION_GRANTED) {
                        try {
                            val policyMethod = proxy.javaClass.getMethod(
                                "setConnectionPolicy",
                                BluetoothDevice::class.java,
                                Int::class.java
                            )
                            Log.d(
                                TAG,
                                "calling HEADSET.setConnectionPolicy to 100"
                            )
                            policyMethod.invoke(proxy, device, 100)
                            val connectMethod =
                                proxy.javaClass.getMethod("connect", BluetoothDevice::class.java)
                            connectMethod.invoke(proxy, device)
                        } catch (e: Exception) {
                            e.printStackTrace()
                        } finally {
                            bluetoothAdapter.closeProfileProxy(BluetoothProfile.HEADSET, proxy)
                        }
                    } else {
                        Log.d(TAG, "not setting connection policy for HEADSET, no MODIFIY_PHONE_STATE permission")
                        // This runs for every battery packet; an unclosed proxy stays bound.
                        bluetoothAdapter.closeProfileProxy(BluetoothProfile.HEADSET, proxy)
                    }
                }
            }

            override fun onServiceDisconnected(profile: Int) {}
        }, BluetoothProfile.HEADSET)
    }

    fun setName(name: String) {
        aacpManager.sendRename(name)

        if (config.deviceName != name) {
            config.deviceName = name
            sharedPreferences.edit { putString("name", name) }
            // Needs a companion association (or privileges) on recent Android; the pref is enough.
            runCatching { device?.alias = name }.onFailure {
                Log.d(TAG, "alias not updated: ${it.javaClass.simpleName}")
            }
        }

        updateNotificationContent(true, name, getBattery())
        Log.d(TAG, "setName done")
    }

    @SuppressLint("MissingPermission")
    override fun onDestroy() {
        destroyed = true
        connectJob?.cancel()
        if (::aacpManager.isInitialized) {
            // Main thread: the waiting caller gets its single null result now.
            headGesturePrompt?.finish(null, stopDetector = true)
            runCatching { stopStaleHeartRate() }
            activeSocket.get()?.let { onSocketClosed(it, expected = true) }
            aacpManager.disconnected()
        }
        heartRateScope.cancel()
        caseAdvertScope.cancel()
        packetLog.clear()
        SleepTimer.shutdown()
        announcer?.shutdown()
        MediaController.onVolumeIgnored = null
        getSystemService(AudioManager::class.java).removeOnModeChangedListener(audioModeListener)
        Log.d(TAG, "Service stopped is being destroyed for some reason!")

        sharedPreferences.unregisterOnSharedPreferenceChangeListener(this)

        try {
            unregisterReceiver(bluetoothReceiver)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        try {
            unregisterReceiver(externalBroadcastReceiver)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        try {
            unregisterReceiver(connectionReceiver)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        try {
            unregisterReceiver(earReceiver)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        try {
            bleManager.stopScanning()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        if (phoneStateRegistered) telephonyManager.unregisterTelephonyCallback(phoneStateListener)
//        isConnectedLocally = false
//        CrossDevice.isAvailable = true
        super.onDestroy()
    }

    /** Written from the reader and main threads; read by [askHeadGesture] on the main thread. */
    @Volatile var isHeadTrackingActive = false

    fun startHeadTracking(takeOverIfNeeded: Boolean = true) {
        isHeadTrackingActive = true
        val useAlternatePackets =
            sharedPreferences.getBoolean("use_alternate_head_tracking_packets", true)
        if (!takeOverIfNeeded) {
            Log.d(TAG, "Starting head tracking without taking over")
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && aacpManager.getControlCommandStatus(
                AACPManager.Companion.ControlCommandIdentifiers.OWNS_CONNECTION
            )?.value?.get(0)?.toInt() != 1
        ) {
            takeOver("call", startHeadTrackingAgain = true)
            Log.d(TAG, "Taking over for head tracking")
        } else {
            Log.w(TAG, "Will not be taking over for head tracking, might not work.")
        }
        if (useAlternatePackets) {
            aacpManager.sendDataPacket(aacpManager.createAlternateStartHeadTrackingPacket())
        } else {
            aacpManager.sendStartHeadTracking()
        }
        HeadTracking.reset()
    }

    fun stopHeadTracking() {
        val useAlternatePackets =
            sharedPreferences.getBoolean("use_alternate_head_tracking_packets", true)
        if (useAlternatePackets) {
            aacpManager.sendDataPacket(aacpManager.createAlternateStopHeadTrackingPacket())
        } else {
            aacpManager.sendStopHeadTracking()
        }
        isHeadTrackingActive = false
        gestureDetector?.stopDetection()
    }

    /** Connects to the saved AirPods. [manual]: the user asked for it, so it overrules an earlier Disconnect. Main thread. */
    fun reconnectFromSavedMac(manual: Boolean = true) {
        if (manual) userDisconnected = null else if (userDisconnected != null) return
        // Another pair is the phone's audio device: follow it instead of pulling audio back to the
        // saved pair.
        if (otherPairInUse()) {
            ServiceLogic.choosePair(linkedPairs, macAddress)?.let { bondedDevice(it) }?.let { activatePair(it) }
            return
        }
        // `device` is set only by connectToSocket, after the connect succeeded.
        val target = bondedDevice(macAddress) ?: return
        // Pending, so the buds' own ACL event during this connect does not start a second one.
        if (!pendingAddress.compareAndSet(null, target.address)) {
            // A tap while a connect waits for its next attempt starts that attempt now.
            if (manual) retryNow.trySend(Unit)
            return
        }
        Log.d(TAG, "connecting to the saved AirPods")
        startConnect(target, manual)
    }
}

private fun Int.dpToPx(): Int {
    val density = Resources.getSystem().displayMetrics.density
    return (this * density).toInt()
}
