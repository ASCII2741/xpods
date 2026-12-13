package io.github.ascii2741.xpods.presentation.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_NO
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.ascii2741.xpods.BuildConfig
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.data.updates.UpdateItem
import io.github.ascii2741.xpods.data.updates.updates
import io.github.ascii2741.xpods.presentation.components.DonateCard
import io.github.ascii2741.xpods.presentation.components.MaterialButtonStyle
import io.github.ascii2741.xpods.presentation.components.StyledButton
import io.github.ascii2741.xpods.presentation.components.StyledListItem
import io.github.ascii2741.xpods.presentation.screens.onboarding.OnboardingPageLayout
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsTheme
import io.github.ascii2741.xpods.presentation.theme.xpodsCard
import io.github.ascii2741.xpods.utils.XpodsLinks

@Composable
fun ReleaseNotesScreen(
    updates: List<UpdateItem>,
    releaseNotesShown: () -> Unit
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val versionName = BuildConfig.VERSION_NAME.removeSuffix("-debug").removeSuffix("-play")
    val releasesUrl = XpodsLinks.projectUrl(context) + "/releases"

    XpodsTheme {
        OnboardingPageLayout(
            title = stringResource(R.string.what_s_new),
            modifier = Modifier.windowInsetsPadding(WindowInsets.systemBars),
            actions = {
                StyledButton(
                    onClick = releaseNotesShown,
                    modifier = Modifier.fillMaxWidth(),
                    materialButtonStyle = MaterialButtonStyle.Filled
                ) {
                    Text(stringResource(R.string.release_notes_done))
                }
            }
        ) {
            updates.forEach { update ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .xpodsCard()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(update.titleRes),
                        style = Xpods.type.cardTitle,
                        color = Xpods.colors.text,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = stringResource(update.descriptionRes),
                        style = Xpods.type.body,
                        color = Xpods.colors.textSecondary
                    )
                }
            }
            StyledListItem(
                name = stringResource(R.string.version),
                description = versionName,
                onClick = { runCatching { uriHandler.openUri(releasesUrl) } }
            )
            val donateUrl = XpodsLinks.donateUrl(context)
            if (donateUrl.isNotBlank()) DonateCard(donateUrl)
        }
    }
}

@Preview(uiMode = UI_MODE_NIGHT_YES)
@Preview(uiMode = UI_MODE_NIGHT_NO)
@Composable
fun ReleaseNotesScreenPreview() {
    ReleaseNotesScreen(
        updates = updates,
        releaseNotesShown = { }
    )
}
