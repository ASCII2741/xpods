/*
    Xpods - your AirPods, fully featured on Android
    Copyright (C) 2026 ASCII2741 and Xpods contributors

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

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.data.AirPodsModels
import io.github.ascii2741.xpods.find.LastSeen
import io.github.ascii2741.xpods.presentation.components.ListItemOrientation
import io.github.ascii2741.xpods.presentation.components.MaterialButtonStyle
import io.github.ascii2741.xpods.presentation.components.StyledButton
import io.github.ascii2741.xpods.presentation.components.StyledList
import io.github.ascii2741.xpods.presentation.components.StyledListItem
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsDimens
import io.github.ascii2741.xpods.services.KnownPair

/**
 * Every paired set of AirPods, one card each. [onUse] gets the id of the pair Xpods should control;
 * null leaves the button out.
 */
@Composable
fun MyAirPodsScreen(pairs: List<KnownPair>, now: Long, onUse: ((String) -> Unit)?) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(XpodsDimens.gutter),
        verticalArrangement = Arrangement.spacedBy(XpodsDimens.cardGap)
    ) {
        if (pairs.isEmpty()) {
            val phone = readPhoneState(context)
            Text(
                text = stringResource(
                    when {
                        !phone.bluetoothOn -> R.string.home_bluetooth_off
                        !phone.mayConnect -> R.string.home_permission_missing
                        else -> R.string.my_airpods_empty
                    }
                ),
                style = Xpods.type.body,
                color = Xpods.colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp)
            )
        } else {
            for (pair in pairs) {
                // StyledList keeps the rows it was first built with, so a changed pair needs a new card.
                key(pair) { PairCard(pair, now, onUse) }
            }
            Text(
                text = stringResource(R.string.my_airpods_note),
                style = Xpods.type.description,
                color = Xpods.colors.textTertiary,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
        }
        StyledButton(
            onClick = {
                try {
                    context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                } catch (_: ActivityNotFoundException) {
                }
            },
            modifier = Modifier.fillMaxWidth(),
            materialButtonStyle = MaterialButtonStyle.Outlined
        ) {
            Text(text = stringResource(R.string.my_airpods_bluetooth_settings), textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun PairCard(pair: KnownPair, now: Long, onUse: ((String) -> Unit)?) {
    val state = when {
        pair.connected -> R.string.my_airpods_in_use
        pair.linked -> R.string.my_airpods_connected
        else -> R.string.my_airpods_not_connected
    }
    StyledList {
        StyledListItem(name = pair.name, description = stringResource(state))
        pair.modelNumber?.let {
            StyledListItem(
                name = stringResource(R.string.model_name),
                description = AirPodsModels.resolve(it).displayName
            )
        }
        // Written when a pair disconnects, so it is out of date for the one in use.
        pair.lastSeen?.takeUnless { pair.connected }?.let {
            StyledListItem(
                name = stringResource(
                    R.string.my_airpods_last_seen,
                    // Never in the future, even when the phone's clock was set back.
                    DateUtils.getRelativeTimeSpanString(minOf(it.atMillis, now), now, DateUtils.SECOND_IN_MILLIS)
                ),
                description = batteryText(it),
                orientation = ListItemOrientation.Vertical
            )
        }
        if (pair.linked && !pair.connected && onUse != null) {
            item { _, _ ->
                StyledButton(
                    onClick = { onUse(pair.id) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = XpodsDimens.rowHPad, vertical = XpodsDimens.rowVPad)
                ) {
                    Text(text = stringResource(R.string.my_airpods_use), textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** The levels that were reported, or null when there are none. */
@Composable
private fun batteryText(seen: LastSeen): String? = listOfNotNull(
    seen.left?.let { stringResource(R.string.my_airpods_part, stringResource(R.string.left), it) },
    seen.right?.let { stringResource(R.string.my_airpods_part, stringResource(R.string.right), it) },
    seen.case?.let { stringResource(R.string.my_airpods_part, stringResource(R.string.case_alt), it) }
).joinToString(stringResource(R.string.my_airpods_separator)).ifEmpty { null }
