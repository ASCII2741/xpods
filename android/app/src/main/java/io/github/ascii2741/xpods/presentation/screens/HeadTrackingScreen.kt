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


// this is absolutely unnecessary, why did I make this. a simple toggle would've sufficed

@file:OptIn(ExperimentalEncodingApi::class)

package io.github.ascii2741.xpods.presentation.screens

import android.content.Context
import android.graphics.Paint
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.presentation.components.ListItemOrientation
import io.github.ascii2741.xpods.presentation.components.StyledButton
import io.github.ascii2741.xpods.presentation.components.StyledListItem
import io.github.ascii2741.xpods.presentation.components.StyledListTitle
import io.github.ascii2741.xpods.presentation.components.StyledToggle
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.xpodsCard
import io.github.ascii2741.xpods.presentation.viewmodel.AirPodsViewModel
import io.github.ascii2741.xpods.services.ServiceManager
import io.github.ascii2741.xpods.utils.HeadTracking
import io.github.ascii2741.xpods.utils.PostureTracker
import io.github.ascii2741.xpods.utils.SlouchTimer
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.math.abs
import kotlin.math.roundToInt

/** "settings" preference: true (default) starts and stops head tracking with the alternate packets. */
private const val PREF_ALTERNATE_HEAD_TRACKING = "use_alternate_head_tracking_packets"

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun HeadTrackingScreen(viewModel: AirPodsViewModel) {
    val state by viewModel.uiState.collectAsState()
    // Tracking starts only from the top bar button; leaving the screen stops it and any gesture test.
    DisposableEffect(Unit) {
        onDispose {
            viewModel.stopHeadTracking()
        }
    }
    val colors = Xpods.colors
    val context = LocalContext.current
    val settings = remember(context) { context.getSharedPreferences("settings", Context.MODE_PRIVATE) }
    var compatibilityMode by remember(settings) {
        mutableStateOf(settings.getBoolean(PREF_ALTERNATE_HEAD_TRACKING, true))
    }

    var gestureText by remember { mutableStateOf("") }
    val coroutineScope = rememberCoroutineScope()

    var lastClickTime by remember { mutableLongStateOf(0L) }
    var shouldExplode by remember { mutableStateOf(false) }

    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column (
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .padding(horizontal = 16.dp)
        ) {
            StyledToggle(
                label = stringResource(R.string.head_gestures),
                checked = state.headGesturesEnabled,
                onCheckedChange = { viewModel.setHeadGesturesEnabled(it) },
                description = stringResource(R.string.head_gestures_details),
                header = true
            )

            Spacer(modifier = Modifier.height(16.dp))
            StyledListTitle(stringResource(R.string.head_tracking_velocity))
            Plot()

            Spacer(modifier = Modifier.height(16.dp))

            LaunchedEffect(gestureText) {
                if (gestureText.isNotEmpty()) {
                    lastClickTime = System.currentTimeMillis()
                    delay(3000)
                    if (System.currentTimeMillis() - lastClickTime >= 3000) {
                        shouldExplode = true
                    }
                }
            }
        }
        val gestureTextValue = stringResource(R.string.shake_your_head_or_nod)
        val gestureYes = stringResource(R.string.head_tracking_gesture_yes)
        val gestureNo = stringResource(R.string.head_tracking_gesture_no)
        StyledButton(
            onClick = {
                gestureText = gestureTextValue
                coroutineScope.launch {
                    val accepted = ServiceManager.getService()?.testHeadGestures() ?: false
                    gestureText = if (accepted) gestureYes else gestureNo
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            maxScale = 0.05f
        ) {
            Text(stringResource(R.string.head_tracking_test_gestures))
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(vertical = 8.dp)
        ) {
            AnimatedContent(
                targetState = gestureText,
                transitionSpec = {
                    (fadeIn(
                        animationSpec = tween(300)
                    ) + slideInVertically(
                        initialOffsetY = { 40 },
                        animationSpec = tween(300)
                    )).togetherWith(fadeOut(animationSpec = tween(150)))
                }
            ) { text ->
                if (text.isEmpty()) {
                    // No result yet: no empty title line between the button and Posture.
                } else if (shouldExplode) {
                    LaunchedEffect(Unit) {
                        CoroutineScope(coroutineScope.coroutineContext).launch {
                            delay(750)
                            gestureText = ""
                        }
                    }
                    Text(
                        text = text,
                        style = Xpods.type.title,
                        color = colors.text,
                        textAlign = TextAlign.Center
                    )
                } else {
                    Text(
                        text = text,
                        style = Xpods.type.title,
                        color = colors.text,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                    )
                }
            }
        }

        PostureSection(trackingActive = state.headTrackingActive)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            StyledToggle(
                label = stringResource(R.string.head_tracking_compat_title),
                description = stringResource(R.string.head_tracking_compat_description),
                checked = compatibilityMode,
                onCheckedChange = { on ->
                    // Stop with the packets tracking was started with, then start again with the new ones.
                    val wasActive = state.headTrackingActive
                    viewModel.stopHeadTracking()
                    settings.edit { putBoolean(PREF_ALTERNATE_HEAD_TRACKING, on) }
                    compatibilityMode = on
                    if (wasActive) viewModel.startHeadTracking()
                }
            )
        }
    }
}

/**
 * Neck angle from [PostureTracker] against the calibrated upright pose, a calibrate button and a
 * warning once the angle has stayed above the slouch threshold for 30 s. Tracking runs only
 * while this screen is open and sends no notifications.
 */
@Composable
private fun PostureSection(trackingActive: Boolean) {
    val flexion by PostureTracker.neckFlexionDegrees.collectAsState()
    var calibrationRequested by remember { mutableStateOf(false) }
    var stale by remember { mutableStateOf(false) }
    var slouching by remember { mutableStateOf(false) }

    // A value only comes from a report, so it is current; it also ends a requested calibration.
    val hasValue = flexion != null
    LaunchedEffect(hasValue) {
        if (hasValue) {
            calibrationRequested = false
            stale = false
        }
    }

    // While tracking runs: notices a stream that stopped, and times the slouch warning.
    LaunchedEffect(trackingActive) {
        calibrationRequested = false
        stale = false
        slouching = false
        if (!trackingActive) return@LaunchedEffect
        val timer = SlouchTimer()
        while (true) {
            delay(500)
            val fresh = PostureTracker.hasRecentReport()
            stale = !fresh
            slouching = timer.update(
                if (fresh) PostureTracker.neckFlexionDegrees.value else null,
                SystemClock.elapsedRealtime()
            )
        }
    }

    val value = flexion
    val showsValue = trackingActive && value != null && !stale
    val description = when {
        !trackingActive -> stringResource(R.string.posture_start_tracking)
        value != null && !stale -> stringResource(R.string.posture_degrees, value.roundToInt())
        value != null -> stringResource(R.string.posture_no_data)
        calibrationRequested -> stringResource(R.string.posture_waiting)
        else -> stringResource(R.string.posture_calibrate_hint)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        StyledListItem(
            title = stringResource(R.string.posture_title),
            name = stringResource(R.string.posture_neck_angle),
            description = description,
            onClick = null,
            orientation = ListItemOrientation.Vertical
        )

        if (showsValue && slouching) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(
                    R.string.posture_slouch_warning,
                    PostureTracker.SLOUCH_THRESHOLD_DEGREES.roundToInt(),
                    (PostureTracker.SLOUCH_HOLD_MILLIS / 1000).toInt()
                ),
                style = Xpods.type.body,
                color = Xpods.colors.error,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        StyledButton(
            onClick = {
                // Tracking may have stopped since this frame was drawn, so check again here.
                if (trackingActive) {
                    calibrationRequested = true
                    PostureTracker.calibrateUpright()
                }
            },
            modifier = Modifier.fillMaxWidth(),
            maxScale = 0.05f,
            enabled = trackingActive
        ) {
            Text(stringResource(R.string.posture_calibrate))
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.posture_note),
            style = Xpods.type.description,
            color = Xpods.colors.textTertiary,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun Plot() {
    val acceleration by HeadTracking.acceleration.collectAsState()
    val maxPoints = 100
    val points = remember { mutableStateListOf<Pair<Float, Float>>() }
    val colors = Xpods.colors

    var maxAbs by remember { mutableFloatStateOf(1000f) }

    LaunchedEffect(acceleration) {
        points.add(Pair(acceleration.horizontal, acceleration.vertical))
        if (points.size > maxPoints) {
            points.removeAt(0)
        }

        val currentMax = points.maxOf { maxOf(abs(it.first), abs(it.second)) }
        maxAbs = maxOf(currentMax * 1.2f, 1000f)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(300.dp)
            .xpodsCard()
            .padding(16.dp)
    ) {
        val horizontalColor = colors.accentStart
        val verticalColor = colors.accentEnd
        val labelColor = colors.textTertiary.toArgb()

        // Legend as text, not drawn, so it scales with the font size and fits translations.
        Row(
            modifier = Modifier.align(Alignment.End),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PlotLegend(horizontalColor, stringResource(R.string.head_tracking_axis_horizontal))
            PlotLegend(verticalColor, stringResource(R.string.head_tracking_axis_vertical))
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            val width = size.width
            val height = size.height
            val xScale = width / maxPoints
            val yScale = (height - 40.dp.toPx()) / (maxAbs * 2)
            val zeroY = height / 2

            val gridColor = colors.hairline

            for (i in 0..maxPoints step 10) {
                val x = i * xScale
                drawLine(
                    color = gridColor,
                    start = Offset(x, 0f),
                    end = Offset(x, height),
                    strokeWidth = 1.dp.toPx()
                )
            }

            val gridStep = maxAbs / 4
            for (value in (-maxAbs.toInt()..maxAbs.toInt()) step gridStep.toInt()) {
                val y = zeroY - value * yScale
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            drawLine(
                color = colors.outline,
                start = Offset(0f, zeroY),
                end = Offset(width, zeroY),
                strokeWidth = 1.5f.dp.toPx()
            )

            if (points.size > 1) {
                for (i in 0 until points.size - 1) {
                    val x1 = i * xScale
                    val x2 = (i + 1) * xScale

                    drawLine(
                        color = horizontalColor,
                        start = Offset(x1, zeroY - points[i].first * yScale),
                        end = Offset(x2, zeroY - points[i + 1].first * yScale),
                        strokeWidth = 2.dp.toPx()
                    )

                    drawLine(
                        color = verticalColor,
                        start = Offset(x1, zeroY - points[i].second * yScale),
                        end = Offset(x2, zeroY - points[i + 1].second * yScale),
                        strokeWidth = 2.dp.toPx()
                    )
                }
            }

            // Axis values are numbers only, so they can be drawn.
            drawContext.canvas.nativeCanvas.apply {
                val paint = Paint().apply {
                    color = labelColor
                    textSize = 12.sp.toPx()
                    textAlign = Paint.Align.RIGHT
                }

                // Baselines sit 4dp above their grid lines, so a trace along a line does not cross the digits.
                drawText("${maxAbs.toInt()}", 30.dp.toPx(), 16.dp.toPx(), paint)
                drawText("0", 30.dp.toPx(), zeroY - 4.dp.toPx(), paint)
                drawText("-${maxAbs.toInt()}", 30.dp.toPx(), height - 10.dp.toPx(), paint)
            }
        }
    }
}

/** One series of the velocity plot: its line colour and axis name. */
@Composable
private fun PlotLegend(color: Color, label: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(color, CircleShape)
        )
        Text(text = label, style = Xpods.type.description, color = Xpods.colors.textTertiary)
    }
}
