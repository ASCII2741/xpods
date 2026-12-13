package io.github.ascii2741.xpods.presentation.screens.onboarding

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.presentation.components.MaterialButtonStyle
import io.github.ascii2741.xpods.presentation.components.StyledButton
import io.github.ascii2741.xpods.presentation.components.XpodsMark
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsDimens
import io.github.ascii2741.xpods.presentation.theme.XpodsTheme
import io.github.ascii2741.xpods.utils.XposedState
import io.github.ascii2741.xpods.utils.bypassDeviceCheck
import io.github.ascii2741.xpods.utils.isSupported
import io.github.ascii2741.xpods.utils.removeDeviceCheckBypass

private enum class Step { Welcome, Privacy, NotSupported, Permissions }

@Composable
fun OnboardingScreen(
    onOnboardingComplete: () -> Unit,
) {
    val sharedPreferences = LocalContext.current.getSharedPreferences("settings", Context.MODE_PRIVATE)
    // Decided once, so bypassing the check does not drop the Not supported step from this run.
    val steps = remember {
        if (isSupported(sharedPreferences) || XposedState.bluetoothScopeEnabled) {
            listOf(Step.Welcome, Step.Privacy, Step.Permissions)
        } else {
            listOf(Step.Welcome, Step.Privacy, Step.NotSupported, Step.Permissions)
        }
    }
    val pagerState = rememberPagerState { steps.size }
    val animationScope = rememberCoroutineScope()

    fun goTo(page: Int) {
        animationScope.launch { pagerState.animateScrollToPage(page) }
    }

    fun back() {
        val page = pagerState.currentPage
        if (page == 0) return
        // Going back from Permissions on an unsupported phone undoes the bypass taken to get there.
        if (steps[page] == Step.Permissions && Step.NotSupported in steps) {
            removeDeviceCheckBypass(sharedPreferences)
        }
        goTo(page - 1)
    }

    BackHandler { back() }

    XpodsTheme {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars)
        ) {
            // The space is kept on the welcome page too, so the pages do not shift.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp),
                contentAlignment = Alignment.Center
            ) {
                if (pagerState.currentPage > 0) {
                    PageIndicator(current = pagerState.currentPage, count = steps.size)
                }
            }
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                userScrollEnabled = false
            ) { page ->
                when (steps[page]) {
                    Step.Welcome -> WelcomePage(onForward = { goTo(page + 1) })
                    Step.Privacy -> PrivacyPolicyPage(onForward = { goTo(page + 1) })
                    Step.NotSupported -> NotSupportedPage(
                        bypassCompatibilityCheck = {
                            bypassDeviceCheck(sharedPreferences)
                            goTo(page + 1)
                        }
                    )
                    Step.Permissions -> PermissionsPage(
                        onBackward = { back() },
                        onForward = onOnboardingComplete
                    )
                }
            }
        }
    }
}

@Composable
private fun WelcomePage(onForward: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = XpodsDimens.gutter)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically)
        ) {
            XpodsMark(Modifier.size(96.dp))
            Text(
                text = stringResource(R.string.onboarding_welcome),
                style = Xpods.type.display,
                color = Xpods.colors.text,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() }
            )
        }
        StyledButton(
            onClick = onForward,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = XpodsDimens.gutter),
            materialButtonStyle = MaterialButtonStyle.Filled
        ) {
            Text(stringResource(R.string.onboarding_continue))
        }
    }
}

/**
 * Page layout shared by the onboarding steps and What's New: a display heading, [content]
 * scrolling under it and [actions] kept at the bottom.
 */
@Composable
internal fun OnboardingPageLayout(
    title: String,
    modifier: Modifier = Modifier,
    actions: @Composable ColumnScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = XpodsDimens.gutter)
    ) {
        Text(
            text = title,
            style = Xpods.type.display,
            color = Xpods.colors.text,
            modifier = Modifier
                .padding(top = 8.dp, bottom = 16.dp)
                .semantics { heading() }
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(XpodsDimens.cardGap),
            content = content
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, bottom = XpodsDimens.gutter),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = actions
        )
    }
}

@Composable
private fun PageIndicator(current: Int, count: Int) {
    val colors = Xpods.colors
    val description = stringResource(R.string.onboarding_step, current + 1, count)
    Row(
        modifier = Modifier.semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(count) { index ->
            // The current step is a longer bar, so it does not rely on colour alone.
            Box(
                modifier = if (index == current) {
                    Modifier
                        .size(width = 20.dp, height = 6.dp)
                        .background(colors.accentBrush, CircleShape)
                } else {
                    Modifier
                        .size(6.dp)
                        .background(colors.textTertiary, CircleShape)
                }
            )
        }
    }
}

@Preview
@Composable
fun OnboardingScreenPreview(){
    OnboardingScreen {}
}
