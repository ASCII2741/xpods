package io.github.ascii2741.xpods.presentation.screens

import android.animation.ValueAnimator
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsTheme

/**
 * Indeterminate spinner: a signal-gradient arc turning on a surfaceTop ring. With animations
 * removed in the system settings the arc stands still.
 */
@Composable
fun LoadingScreen() {
    val colors = Xpods.colors
    val animate = remember { ValueAnimator.areAnimatorsEnabled() }
    val rotation = if (animate) {
        rememberInfiniteTransition(label = "loading").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(1000, easing = LinearEasing)),
            label = "loadingRotation"
        )
    } else {
        null
    }

    Canvas(
        Modifier
            .size(48.dp)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate }
    ) {
        val stroke = 4.dp.toPx()
        val topLeft = Offset(stroke / 2f, stroke / 2f)
        val arcSize = Size(size.width - stroke, size.height - stroke)
        drawArc(
            color = colors.surfaceTop,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(stroke)
        )
        // Read in the draw phase, so the turning arc redraws without recomposing.
        rotate(rotation?.value ?: 0f) {
            drawArc(
                brush = colors.accentBrush,
                startAngle = -90f,
                sweepAngle = 100f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round)
            )
        }
    }
}

@Preview
@Composable
fun LoadingScreenPreview() {
    XpodsTheme {
        LoadingScreen()
    }
}
