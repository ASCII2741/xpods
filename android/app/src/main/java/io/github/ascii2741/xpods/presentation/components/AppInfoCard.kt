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

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.ascii2741.xpods.BuildConfig
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsDimens
import io.github.ascii2741.xpods.utils.PublishGates
import io.github.ascii2741.xpods.utils.XpodsLinks

/**
 * About shows the app version, developer, donation link, license, privacy policy and open-source licences.
 * Debug builds also show build details.
 */
@Composable
fun AppInfoCard(
    navigateToReleaseNotesScreen: (() -> Unit)? = null,
    navigateToPrivacyPolicy: (() -> Unit)? = null,
    navigateToOpenSourceLicenses: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val colors = Xpods.colors
    val version = stringResource(R.string.version) + " " + BuildConfig.VERSION_NAME
    // The wordmark is silent for TalkBack; the header row is read as the app name and version.
    val appName = stringResource(R.string.app_name)

    StyledList(title = stringResource(R.string.about)) {
        item { index, count ->
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (navigateToReleaseNotesScreen != null) {
                                Modifier.clickable(role = Role.Button, onClick = navigateToReleaseNotesScreen)
                            } else {
                                Modifier.semantics(mergeDescendants = true) {}
                            }
                        )
                        .heightIn(min = XpodsDimens.rowMinHeight)
                        .padding(horizontal = XpodsDimens.rowHPad, vertical = XpodsDimens.rowVPad),
                    horizontalArrangement = Arrangement.spacedBy(HeaderGap),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    XpodsMark(Modifier.size(MarkSize))
                    Column(modifier = Modifier.weight(1f)) {
                        XpodsWordmark(
                            modifier = Modifier.semantics { contentDescription = appName },
                            style = Xpods.type.cardTitle
                        )
                        Text(text = version, style = Xpods.type.description, color = colors.textTertiary)
                    }
                }
                if (index + 1 < count) {
                    HorizontalDivider(
                        modifier = Modifier.padding(
                            start = XpodsDimens.rowHPad + MarkSize + HeaderGap,
                            end = XpodsDimens.rowHPad
                        ),
                        thickness = 1.dp,
                        color = colors.hairline
                    )
                }
            }
        }

        StyledListItem(
            name = stringResource(R.string.about_developer),
            description = stringResource(R.string.about_developer_name),
            onClick = { runCatching { uriHandler.openUri(XpodsLinks.projectUrl(context)) } }
        )

        // Blank in the play flavor: Google Play does not allow external donation links.
        val donateUrl = XpodsLinks.donateUrl(context)
        if (donateUrl.isNotBlank()) {
            StyledListItem(
                name = stringResource(R.string.about_donate),
                description = stringResource(R.string.about_donate_description),
                // Opens in the browser (ACTION_VIEW); runCatching covers a phone without one.
                onClick = { runCatching { uriHandler.openUri(donateUrl) } },
                orientation = ListItemOrientation.Vertical
            )
        }

        StyledListItem(
            name = stringResource(R.string.about_license),
            description = stringResource(
                R.string.about_license_description,
                stringResource(R.string.xpods_copyright)
            ),
            onClick = { runCatching { uriHandler.openUri(XpodsLinks.licenseUrl(context)) } },
            orientation = ListItemOrientation.Vertical
        )

        if (navigateToPrivacyPolicy != null) {
            StyledListItem(
                name = stringResource(R.string.privacy_policy),
                onClick = navigateToPrivacyPolicy
            )
        }

        if (navigateToOpenSourceLicenses != null) {
            StyledListItem(
                name = stringResource(R.string.open_source_licenses),
                onClick = navigateToOpenSourceLicenses
            )
        }

        if (PublishGates.showDeveloperDetails) {
            StyledListItem(
                name = stringResource(R.string.version_code),
                description = BuildConfig.VERSION_CODE.toString(),
            )
            StyledListItem(
                name = stringResource(R.string.flavor),
                description = BuildConfig.FLAVOR,
            )
            StyledListItem(
                name = stringResource(R.string.build_type),
                description = BuildConfig.BUILD_TYPE,
            )
        }
    }
}

/**
 * The "Buy me a coffee" row as a standalone card, for the home and What's new screens.
 * Callers leave it out while XpodsLinks.donateUrl is blank (the play flavor).
 */
@Composable
fun DonateCard(url: String) {
    val uriHandler = LocalUriHandler.current
    StyledListItem(
        name = stringResource(R.string.about_donate),
        description = stringResource(R.string.about_donate_description),
        // Opens in the browser (ACTION_VIEW); runCatching covers a phone without one.
        onClick = { runCatching { uriHandler.openUri(url) } },
        orientation = ListItemOrientation.Vertical
    )
}

private val MarkSize = 40.dp
private val HeaderGap = 14.dp
