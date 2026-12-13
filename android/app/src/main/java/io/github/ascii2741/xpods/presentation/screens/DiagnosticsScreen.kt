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

package io.github.ascii2741.xpods.presentation.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import io.github.ascii2741.xpods.BuildConfig
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.bluetooth.AACPManager.Companion.StemPressBudType
import io.github.ascii2741.xpods.bluetooth.AdvertisedCapabilities
import io.github.ascii2741.xpods.presentation.components.ListItemOrientation
import io.github.ascii2741.xpods.presentation.components.StyledButton
import io.github.ascii2741.xpods.presentation.components.StyledList
import io.github.ascii2741.xpods.presentation.components.StyledListItem
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsDimens
import io.github.ascii2741.xpods.services.AirPodsService
import io.github.ascii2741.xpods.services.ServiceLogic
import io.github.ascii2741.xpods.utils.PlatformProbes
import io.github.ascii2741.xpods.utils.ProbeResult
import io.github.ascii2741.xpods.utils.PublishGates
import io.github.ascii2741.xpods.utils.XposedState
import java.util.Locale

/** How often the AirPods sections re-read the connection state while the screen is resumed. */
private const val REFRESH_MS = 1_000L

/** Upper bound for one clipboard copy, so a full packet log never exceeds the binder limit. */
private const val CLIP_CHAR_LIMIT = 100_000

/**
 * What the AirPods advertise and report on this connection, and what the phone supports, so the
 * capture experiments can be read off the device. With [service] null only the phone sections are shown.
 * Never shows serial numbers, Bluetooth addresses, key material or heart rates.
 * [navigateToTroubleshooting] adds the root log collector row on rooted foss builds.
 */
@Composable
fun DiagnosticsScreen(
    service: AirPodsService?,
    navigateToTroubleshooting: (() -> Unit)? = null
) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = XpodsDimens.gutter)
    ) {
        DeviceSection()
        Spacer(modifier = Modifier.height(16.dp))

        if (service != null) {
            AirPodsSections(service)
        } else {
            Text(
                text = stringResource(R.string.diagnostics_service_unavailable),
                style = Xpods.type.description,
                color = Xpods.colors.textTertiary,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
        }

        PhoneSection()

        if (service != null) {
            Spacer(modifier = Modifier.height(16.dp))
            PacketLogSection(service)
        }

        if (navigateToTroubleshooting != null && !BuildConfig.PLAY_BUILD && PublishGates.rootFeaturesAvailable(context)) {
            Spacer(modifier = Modifier.height(16.dp))
            StyledList {
                StyledListItem(
                    name = stringResource(R.string.diagnostics_collect_logs_root),
                    onClick = navigateToTroubleshooting
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

/** This phone and this build, as shown and as copied for a bug report. No serials or addresses. */
@Composable
private fun DeviceSection() {
    val context = LocalContext.current
    val yes = stringResource(R.string.diagnostics_yes)
    val no = stringResource(R.string.diagnostics_no)
    val rows = buildList {
        add(stringResource(R.string.manufacturer) to Build.MANUFACTURER)
        add(stringResource(R.string.model_number) to Build.MODEL)
        add(
            stringResource(R.string.diagnostics_android_version) to
                "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        )
        add(stringResource(R.string.build_id) to Build.DISPLAY)
        add(stringResource(R.string.diagnostics_app_version) to BuildConfig.VERSION_NAME)
        add(stringResource(R.string.version_code) to BuildConfig.VERSION_CODE.toString())
        add(stringResource(R.string.flavor) to BuildConfig.FLAVOR)
        add(stringResource(R.string.build_type) to BuildConfig.BUILD_TYPE)
        if (PublishGates.xposedAvailable()) {
            add(stringResource(R.string.xposed_available) to yes)
            add(stringResource(R.string.app_enabled_in_xposed) to (if (XposedState.bluetoothScopeEnabled) yes else no))
        }
    }

    val buildId = stringResource(R.string.build_id)
    StyledList(title = stringResource(R.string.diagnostics_this_phone)) {
        rows.forEach { (name, value) ->
            StyledListItem(
                name = name,
                description = value,
                // The build ID is too long for the half-row value column and broke mid-string; it goes under its name.
                orientation = if (name == buildId) ListItemOrientation.Vertical else ListItemOrientation.Horizontal
            )
        }
    }

    Spacer(modifier = Modifier.height(8.dp))

    StyledButton(
        onClick = { copyDeviceDetails(context, rows) },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(stringResource(R.string.diagnostics_copy_device_details))
    }
}

/** Android shows its own confirmation for a copy, so only a failure is reported. */
private fun copyDeviceDetails(context: Context, rows: List<Pair<String, String>>) {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    val copied = clipboard != null && try {
        clipboard.setPrimaryClip(
            ClipData.newPlainText(
                context.getString(R.string.diagnostics_device_details_clip_label),
                rows.joinToString("\n") { (name, value) -> "$name: $value" }
            )
        )
        true
    } catch (e: RuntimeException) {
        false
    }
    if (!copied) Toast.makeText(context, R.string.diagnostics_device_details_copy_failed, Toast.LENGTH_SHORT).show()
}

/** A copy of the AirPods state shown on screen; equal snapshots cause no recomposition. */
private data class DiagnosticsSnapshot(
    val capabilities: AdvertisedCapabilities?,
    val primaryBud: StemPressBudType?,
    val leftInEar: Boolean?,
    val rightInEar: Boolean?,
    val descriptorServices: List<Int>,
    val ackServices: List<Int>,
    /** (status tail, times seen), most frequent first. Never heart rates. */
    val rejectedTails: List<Pair<Int, Int>>,
    /** `NAME (0xNN) = hex`, by id. */
    val controls: List<String>,
    /** `0xNN = hex` for ids without a name, by id. */
    val unknownControls: List<String>
) {
    companion object {
        fun read(service: AirPodsService): DiagnosticsSnapshot {
            val manager = service.aacpManager
            val primary = manager.primaryBud
            val (left, right) = ServiceLogic.earSides(
                service.earDetectionNotification.status,
                primary?.let { it == StemPressBudType.LEFT }
            )
            return DiagnosticsSnapshot(
                capabilities = manager.advertisedCapabilities,
                primaryBud = primary,
                leftInEar = left,
                rightInEar = right,
                descriptorServices = manager.rtBuddyDescriptorServices.sorted(),
                ackServices = manager.rtBuddyAckServices.sorted(),
                rejectedTails = manager.heartRate.rejectedTails.entries
                    .sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenBy { it.key })
                    .map { it.key to it.value },
                controls = manager.controlCommandStatusList
                    .sortedBy { unsigned(it.identifier.value) }
                    .map {
                        "%s (0x%02X) = %s".format(
                            Locale.ROOT, it.identifier.name, unsigned(it.identifier.value), hexBytes(it.value)
                        )
                    },
                unknownControls = manager.unknownControlCommands.entries
                    .sortedBy { unsigned(it.key) }
                    .map { "0x%02X = %s".format(Locale.ROOT, unsigned(it.key), hexBytes(it.value)) }
            )
        }
    }
}

private fun unsigned(value: Byte): Int = value.toInt() and 0xff

private fun hexBytes(bytes: ByteArray): String =
    if (bytes.isEmpty()) "-" else bytes.joinToString(" ") { "%02X".format(Locale.ROOT, unsigned(it)) }

/** `0xNN NAME = value`; values of 10 and above also in hex. */
private fun capabilityLine(id: Int, value: Long): String {
    val name = AdvertisedCapabilities.NAMES[id] ?: "UNKNOWN"
    val shown = if (value in 0L..9L) value.toString() else "%d (0x%X)".format(Locale.ROOT, value, value)
    return "0x%02X %s = %s".format(Locale.ROOT, id, name, shown)
}

@Composable
private fun AirPodsSections(service: AirPodsService) {
    val scope = rememberCoroutineScope()
    val connected by service.connected.collectAsState()
    var snapshot by remember(service) { mutableStateOf(DiagnosticsSnapshot.read(service)) }

    // The manager's fields are plain values, so re-read them while visible; a connection change re-reads at once.
    LifecycleResumeEffect(service, connected) {
        val refresh = scope.launch {
            while (true) {
                snapshot = DiagnosticsSnapshot.read(service)
                delay(REFRESH_MS)
            }
        }
        onPauseOrDispose { refresh.cancel() }
    }

    // The short bud summary goes first so it is visible without scrolling past a long capability list.
    BudsSection(connected, snapshot)
    Spacer(modifier = Modifier.height(16.dp))
    CapabilitiesSection(snapshot.capabilities)
    Spacer(modifier = Modifier.height(16.dp))
    SensorSection(snapshot)
    Spacer(modifier = Modifier.height(16.dp))
    ControlSection(snapshot)
    Spacer(modifier = Modifier.height(16.dp))
}

@Composable
private fun CapabilitiesSection(capabilities: AdvertisedCapabilities?) {
    if (capabilities == null) {
        StyledList(title = stringResource(R.string.diagnostics_capabilities)) {
            StyledListItem(name = stringResource(R.string.diagnostics_no_capabilities))
        }
    } else {
        AdvertisedSection(capabilities)
    }
}

@Composable
private fun AdvertisedSection(capabilities: AdvertisedCapabilities) {
    StyledList(title = stringResource(R.string.diagnostics_capabilities)) {
        // Packet order, so an incomplete list shows where reading stopped.
        for ((id, value) in capabilities.values) {
            StyledListItem(name = capabilityLine(id, value))
        }
        StyledListItem(
            name = if (capabilities.complete) {
                stringResource(R.string.diagnostics_capabilities_complete, capabilities.values.size)
            } else {
                stringResource(R.string.diagnostics_capabilities_incomplete, capabilities.values.size)
            }
        )
    }

    Spacer(modifier = Modifier.height(16.dp))

    StyledList(title = stringResource(R.string.diagnostics_no_protocol)) {
        listOf(
            R.string.diagnostics_ear_tip_fit_test to AdvertisedCapabilities.EAR_TIP_FIT_TEST,
            R.string.diagnostics_case_sound to AdvertisedCapabilities.CASE_SOUND,
            R.string.diagnostics_hearing_test to AdvertisedCapabilities.HEARING_TEST
        ).forEach { (label, id) ->
            StyledListItem(
                name = stringResource(label),
                description = stringResource(
                    when (capabilities.supports(id)) {
                        true -> R.string.diagnostics_advertised_no_protocol
                        false -> R.string.diagnostics_not_advertised
                        null -> R.string.diagnostics_unknown_incomplete
                    }
                ),
                orientation = ListItemOrientation.Vertical
            )
        }
    }
}

@Composable
private fun BudsSection(connected: Boolean, snapshot: DiagnosticsSnapshot) {
    val yes = stringResource(R.string.diagnostics_yes)
    val no = stringResource(R.string.diagnostics_no)
    val unknown = stringResource(R.string.diagnostics_unknown)
    fun yesNo(value: Boolean?): String = when (value) {
        true -> yes
        false -> no
        null -> unknown
    }

    StyledList(title = stringResource(R.string.diagnostics_buds)) {
        StyledListItem(
            name = stringResource(R.string.diagnostics_connection),
            description = stringResource(
                if (connected) R.string.diagnostics_connected else R.string.diagnostics_not_connected
            )
        )
        StyledListItem(
            name = stringResource(R.string.diagnostics_primary_bud),
            description = when (snapshot.primaryBud) {
                StemPressBudType.LEFT -> stringResource(R.string.diagnostics_left)
                StemPressBudType.RIGHT -> stringResource(R.string.diagnostics_right)
                null -> unknown
            }
        )
        StyledListItem(name = stringResource(R.string.diagnostics_left_in_ear), description = yesNo(snapshot.leftInEar))
        StyledListItem(name = stringResource(R.string.diagnostics_right_in_ear), description = yesNo(snapshot.rightInEar))
    }
}

@Composable
private fun SensorSection(snapshot: DiagnosticsSnapshot) {
    val none = stringResource(R.string.diagnostics_none)
    fun services(values: List<Int>): String = if (values.isEmpty()) none else values.joinToString(", ")

    StyledList(title = stringResource(R.string.diagnostics_sensor_services)) {
        StyledListItem(
            name = stringResource(R.string.diagnostics_descriptor_services),
            description = services(snapshot.descriptorServices),
            orientation = ListItemOrientation.Vertical
        )
        StyledListItem(
            name = stringResource(R.string.diagnostics_ack_services),
            description = services(snapshot.ackServices),
            orientation = ListItemOrientation.Vertical
        )
    }

    Spacer(modifier = Modifier.height(16.dp))

    StyledList(
        title = stringResource(R.string.diagnostics_rejected_tails),
        description = stringResource(R.string.diagnostics_rejected_tails_description)
    ) {
        if (snapshot.rejectedTails.isEmpty()) {
            StyledListItem(name = none)
        }
        snapshot.rejectedTails.forEach { (tail, count) ->
            StyledListItem(
                name = stringResource(R.string.diagnostics_rejected_tail, "%06X".format(Locale.ROOT, tail), count)
            )
        }
    }
}

@Composable
private fun ControlSection(snapshot: DiagnosticsSnapshot) {
    StyledList(
        title = stringResource(R.string.diagnostics_control_values),
        description = stringResource(R.string.diagnostics_control_values_description)
    ) {
        if (snapshot.controls.isEmpty() && snapshot.unknownControls.isEmpty()) {
            StyledListItem(name = stringResource(R.string.diagnostics_no_control_values))
        }
        snapshot.controls.forEach { StyledListItem(name = it) }
        snapshot.unknownControls.forEach { StyledListItem(name = it) }
    }
}

@Composable
private fun PhoneSection() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var probes by remember { mutableStateOf<List<ProbeResult>>(emptyList()) }
    var running by remember { mutableStateOf(false) }

    StyledList(
        title = stringResource(R.string.diagnostics_phone),
        description = stringResource(R.string.diagnostics_probes_description)
    ) {
        if (probes.isEmpty()) {
            StyledListItem(name = stringResource(R.string.diagnostics_probes_not_run))
        }
        probes.forEach {
            StyledListItem(name = it.name, description = it.value, orientation = ListItemOrientation.Vertical)
        }
    }

    Spacer(modifier = Modifier.height(8.dp))

    StyledButton(
        onClick = {
            if (!running) {
                running = true
                scope.launch {
                    try {
                        probes = PlatformProbes.run(context)
                    } finally {
                        running = false
                    }
                }
            }
        },
        modifier = Modifier.fillMaxWidth(),
        enabled = !running
    ) {
        Text(stringResource(if (running) R.string.diagnostics_running_probes else R.string.diagnostics_run_probes))
    }
}

@Composable
private fun PacketLogSection(service: AirPodsService) {
    val context = LocalContext.current
    // Entries are already redacted by PacketRedactor and live in memory only.
    val entries by service.packetLogsFlow.collectAsState()

    StyledList(
        title = stringResource(R.string.diagnostics_packet_log),
        description = stringResource(R.string.diagnostics_packet_log_description)
    ) {
        StyledListItem(
            name = stringResource(R.string.diagnostics_packet_log_entries),
            description = entries.size.toString()
        )
    }

    Spacer(modifier = Modifier.height(8.dp))

    StyledButton(
        onClick = { if (entries.isNotEmpty()) copyPacketLog(context, entries) },
        modifier = Modifier.fillMaxWidth(),
        enabled = entries.isNotEmpty()
    ) {
        Text(stringResource(R.string.diagnostics_copy_packet_log))
    }
}

/** The newest [entries] whose joined length stays within [limit] characters, oldest first. */
private fun newestEntries(entries: Collection<String>, limit: Int): List<String> {
    val all = entries.toList()
    var start = all.size
    var length = 0
    while (start > 0) {
        val next = length + all[start - 1].length + 1
        if (next > limit) break
        length = next
        start--
    }
    return all.subList(start, all.size)
}

/** Copies the redacted log. Android shows its own confirmation, so only a failure or a cut is reported. */
private fun copyPacketLog(context: Context, entries: Set<String>) {
    val lines = newestEntries(entries, CLIP_CHAR_LIMIT)
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    val copied = clipboard != null && lines.isNotEmpty() && try {
        clipboard.setPrimaryClip(
            ClipData.newPlainText(
                context.getString(R.string.diagnostics_packet_log_clip_label),
                lines.joinToString("\n")
            )
        )
        true
    } catch (e: RuntimeException) {
        false
    }
    when {
        !copied -> Toast.makeText(context, R.string.diagnostics_packet_log_copy_failed, Toast.LENGTH_SHORT).show()
        lines.size < entries.size -> Toast.makeText(
            context,
            context.getString(R.string.diagnostics_packet_log_copied_newest, lines.size),
            Toast.LENGTH_SHORT
        ).show()
    }
}
