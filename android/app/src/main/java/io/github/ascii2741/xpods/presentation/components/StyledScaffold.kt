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

package io.github.ascii2741.xpods.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.presentation.XpodsIcons
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsDimens
import io.github.ascii2741.xpods.presentation.theme.XpodsShapes

/** DESIGN dark screen gradient stop at 45% (#1A1F4D to #0D1030 to #070916); not a colour token. */
private val ScreenGradientMid = Color(0xFF0D1030)

/**
 * The app's one scaffold: the screen background behind everything, an Xpods top bar (a back button
 * when there is one, then the mark and wordmark or, without [wordmark], the title) and content
 * padded below that bar and above [bottomBar].
 */
@Composable
fun StyledScaffold(
    modifier: Modifier = Modifier,
    visible: Boolean = true,
    title: String,
    showBackButton: Boolean = false,
    onNavigateBack: () -> Unit = {},
    actionButtons: List<@Composable () -> Unit> = emptyList(),
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    wordmark: Boolean = !showBackButton,
    bottomBar: @Composable () -> Unit = {},
    content: @Composable () -> Unit
) {
    val colors = Xpods.colors
    Scaffold(
        modifier = Modifier.drawWithCache {
            // Dark: the design's screen gradient, lit from just above the top centre. Light: flat.
            val brush = if (colors.isDark) {
                Brush.radialGradient(
                    0f to colors.surfaceHigh,
                    0.45f to ScreenGradientMid,
                    1f to colors.backgroundDeep,
                    center = Offset(size.width / 2f, -0.1f * size.height),
                    radius = (0.6f * size.height).coerceAtLeast(1f)
                )
            } else {
                SolidColor(colors.background)
            }
            onDrawBehind { drawRect(brush) }
        },
        containerColor = Color.Transparent,
        contentColor = colors.text,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn() + slideInVertically(initialOffsetY = { -it }),
                exit = fadeOut() + slideOutVertically(targetOffsetY = { -it })
            ) {
                TopBar(title, showBackButton, wordmark, onNavigateBack, actionButtons)
            }
        },
        bottomBar = bottomBar
    ) { innerPadding ->
        // With the bar hidden (onboarding, what's new) the screen handles the system bars itself.
        Box(
            modifier = modifier
                .then(if (visible) Modifier.padding(innerPadding) else Modifier)
                .fillMaxSize()
        ) {
            content()
        }
    }
}

@Composable
private fun TopBar(
    title: String,
    showBackButton: Boolean,
    wordmark: Boolean,
    onNavigateBack: () -> Unit,
    actionButtons: List<@Composable () -> Unit>
) {
    val colors = Xpods.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
            .heightIn(min = XpodsDimens.topBarHeight)
            .padding(start = if (showBackButton) 8.dp else XpodsDimens.gutter, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (showBackButton) {
            Box(
                modifier = Modifier
                    .size(XpodsDimens.touchTarget)
                    .clip(XpodsShapes.control)
                    .clickable(role = Role.Button, onClick = onNavigateBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = XpodsIcons.Back,
                    contentDescription = stringResource(R.string.back),
                    tint = colors.textSecondary,
                    modifier = Modifier.size(XpodsDimens.iconSize)
                )
            }
        }
        if (wordmark) {
            // The mark and wordmark stand in for the title. Both are decorative, so the row
            // carries the name for TalkBack.
            val appName = stringResource(R.string.app_name)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .semantics(mergeDescendants = true) {
                        heading()
                        contentDescription = appName
                    },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                XpodsMark(Modifier.size(30.dp))
                XpodsWordmark(style = Xpods.type.title.copy(fontWeight = FontWeight.ExtraBold))
            }
        } else {
            Crossfade(targetState = title, modifier = Modifier.weight(1f), label = "topBarTitle") {
                Text(
                    text = it,
                    style = Xpods.type.title,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() }
                )
            }
        }
        actionButtons.forEach { actionButton -> actionButton() }
    }
}
