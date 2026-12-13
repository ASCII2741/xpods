package io.github.ascii2741.xpods.presentation.screens.onboarding

import android.os.Build
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.ascii2741.xpods.BuildConfig
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.presentation.components.StyledListItem
import io.github.ascii2741.xpods.presentation.theme.Xpods

@Composable
fun NotSupportedPage(
    bypassCompatibilityCheck: () -> Unit
) {
    OnboardingPageLayout(title = stringResource(R.string.not_supported)) {
        Text(
            text = stringResource(R.string.not_compatible_update),
            style = Xpods.type.body,
            color = Xpods.colors.text
        )
        Text(
            text = stringResource(R.string.not_compatitble_description),
            style = Xpods.type.body,
            color = Xpods.colors.textSecondary
        )
        Text(
            text = stringResource(
                R.string.onboarding_this_phone,
                Build.MANUFACTURER,
                Build.MODEL,
                Build.VERSION.RELEASE
            ),
            style = Xpods.type.body,
            color = Xpods.colors.textSecondary
        )
        if (!BuildConfig.PLAY_BUILD) {
            StyledListItem(
                name = stringResource(R.string.bypass_compatibility_check),
                onClick = bypassCompatibilityCheck
            )
        }
    }
}
