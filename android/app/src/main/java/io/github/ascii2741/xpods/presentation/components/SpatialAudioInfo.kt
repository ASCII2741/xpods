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

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.Spatializer
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.ascii2741.xpods.R

/** What Android's spatializer reports for the current audio output. */
private data class SpatialAudioState(
    /** False when the state could not be read; the other fields are then meaningless. */
    val known: Boolean = false,
    /** The phone has a spatializer at all (immersive level is not NONE). */
    val supported: Boolean = false,
    /** It can work on the current audio output. */
    val available: Boolean = false,
    /** The user setting, as Android applies it to the current output. */
    val enabled: Boolean = false,
    val multichannel: Boolean = false,
    /** Stereo media would be spatialized on the current output. */
    val stereo: Boolean = false,
    /** Android has a head tracker for the current output. */
    val headTracker: Boolean = false
)

/**
 * Read-only status of Android's own spatial audio for the current output, with a line about head
 * tracking. Xpods adds no spatializer of its own and passes no head tracking to Android, so the
 * row only reports what the system does. Tapping it opens Android's sound settings.
 */
@Composable
fun SpatialAudioInfo() {
    val context = LocalContext.current
    // Spatializer is API 32 and isHeadTrackerAvailable API 33; minSdk is 33.
    val spatializer = remember(context) {
        context.getSystemService(AudioManager::class.java)?.spatializer
    }
    var spatial by remember(spatializer) { mutableStateOf(readSpatialAudioState(spatializer)) }

    // The output changes when the AirPods connect or another device takes the audio.
    DisposableEffect(spatializer) {
        val target = spatializer ?: return@DisposableEffect onDispose { }
        val refresh = { spatial = readSpatialAudioState(target) }
        val stateListener = object : Spatializer.OnSpatializerStateChangedListener {
            override fun onSpatializerEnabledChanged(source: Spatializer, enabled: Boolean) = refresh()
            override fun onSpatializerAvailableChanged(source: Spatializer, available: Boolean) = refresh()
        }
        val trackerListener = Spatializer.OnHeadTrackerAvailableListener { _, _ -> refresh() }
        val executor = context.mainExecutor
        val stateRegistered = runCatching {
            target.addOnSpatializerStateChangedListener(executor, stateListener)
        }.isSuccess
        val trackerRegistered = runCatching {
            target.addOnHeadTrackerAvailableListener(executor, trackerListener)
        }.isSuccess
        refresh()
        onDispose {
            if (stateRegistered) runCatching { target.removeOnSpatializerStateChangedListener(stateListener) }
            if (trackerRegistered) runCatching { target.removeOnHeadTrackerAvailableListener(trackerListener) }
        }
    }

    // Picks up a change made in Android settings while the app was in the background.
    LifecycleResumeEffect(spatializer) {
        spatial = readSpatialAudioState(spatializer)
        onPauseOrDispose { }
    }

    val status = when {
        !spatial.known -> stringResource(R.string.spatial_unknown)
        !spatial.supported -> stringResource(R.string.spatial_unsupported)
        !spatial.available -> stringResource(R.string.spatial_unavailable)
        !spatial.enabled -> stringResource(R.string.spatial_off)
        spatial.stereo -> stringResource(R.string.spatial_on_stereo)
        spatial.multichannel -> stringResource(R.string.spatial_on)
        else -> stringResource(R.string.spatial_on_other)
    }
    val headTrackingLine = stringResource(
        if (spatial.headTracker) R.string.spatial_head_tracker_available
        else R.string.spatial_head_tracking_note
    )

    StyledListItem(
        name = stringResource(R.string.spatial_audio),
        // Without a spatializer at all, head tracking is beside the point.
        description = if (spatial.known && spatial.supported) "$status\n$headTrackingLine" else status,
        onClick = { openSoundSettings(context) },
        orientation = ListItemOrientation.Vertical
    )
}

private fun readSpatialAudioState(spatializer: Spatializer?): SpatialAudioState {
    if (spatializer == null) return SpatialAudioState()
    return try {
        val level = spatializer.immersiveAudioLevel
        val available = spatializer.isAvailable
        SpatialAudioState(
            known = true,
            supported = level != Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_NONE,
            available = available,
            enabled = spatializer.isEnabled,
            multichannel = level == Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_MULTICHANNEL,
            // Details: a failure here drops only the detail.
            stereo = available && runCatching {
                spatializer.canBeSpatialized(stereoMediaAttributes(), stereoFormat())
            }.getOrDefault(false),
            headTracker = runCatching { spatializer.isHeadTrackerAvailable }.getOrDefault(false)
        )
    } catch (_: RuntimeException) {
        // The audio service can be briefly gone, for example while audioserver restarts.
        SpatialAudioState()
    }
}

private fun stereoMediaAttributes(): AudioAttributes = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_MEDIA)
    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
    .build()

private fun stereoFormat(): AudioFormat = AudioFormat.Builder()
    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
    .setSampleRate(48_000)
    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
    .build()

private fun openSoundSettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS))
    } catch (_: ActivityNotFoundException) {
    } catch (_: SecurityException) {
    }
}
