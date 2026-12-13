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

package io.github.ascii2741.xpods.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.res.stringResource
import io.github.ascii2741.xpods.R
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * Hearing Protection and Hearing Aid entries. Hearing Aid works only with the Xpods root
 * module (vendor id hook); without it the row stays visible but disabled, with a note that it
 * needs the module, instead of being hidden.
 */
@Composable
fun HearingHealthSettings(
    hasPPECapability: Boolean,
    hasHearingAidCapability: Boolean,
    vendorIdHook: Boolean,
    navigateToHearingProtection: () -> Unit,
    navigateToHearingAid: () -> Unit
) {
    // Without the hook: no click target, no chevron, and the note under the name.
    val hearingAidClick: (() -> Unit)? = if (vendorIdHook) navigateToHearingAid else null
    val hearingAidDescription =
        if (vendorIdHook) null else stringResource(R.string.privacy_requires_root)
    val hearingAidOrientation =
        if (vendorIdHook) ListItemOrientation.Horizontal else ListItemOrientation.Vertical

    // Keyed on the hook: StyledListItem's tap handler (pointerInput(Unit)) keeps the click and
    // enabled values it first saw, so the rows are recreated when the hook is turned on or off.
    if (hasPPECapability && hasHearingAidCapability) {
        key(vendorIdHook) {
            StyledList(title = stringResource(R.string.hearing_health)) {
                StyledListItem(
                    name = stringResource(R.string.hearing_protection),
                    onClick = navigateToHearingProtection
                )

                StyledListItem(
                    name = stringResource(R.string.hearing_aid),
                    onClick = hearingAidClick,
                    description = hearingAidDescription,
                    enabled = vendorIdHook,
                    orientation = hearingAidOrientation
                )
            }
        }
    } else if (hasHearingAidCapability) {
        key(vendorIdHook) {
            StyledListItem(
                name = stringResource(R.string.hearing_aid),
                onClick = hearingAidClick,
                description = hearingAidDescription,
                enabled = vendorIdHook,
                orientation = hearingAidOrientation
            )
        }
    } else if (hasPPECapability) {
        StyledListItem(
            title = stringResource(R.string.hearing_health),
            name = stringResource(R.string.hearing_protection),
            onClick = navigateToHearingProtection
        )
    }
}
