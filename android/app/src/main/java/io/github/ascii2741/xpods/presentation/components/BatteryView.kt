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

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.data.Battery
import io.github.ascii2741.xpods.data.BatteryComponent
import io.github.ascii2741.xpods.data.BatteryStatus
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsTheme
import kotlinx.coroutines.delay

/** Left, right and case gauges side by side. A missing or disconnected part shows as unknown. */
@Composable
fun BatteryView(
    batteryList: List<Battery>,
    modifier: Modifier = Modifier
) {
    fun part(component: Int) =
        batteryList.find { it.component == component }?.takeIf { it.status != BatteryStatus.DISCONNECTED }

    val case = part(BatteryComponent.CASE)
    Row(modifier = modifier.fillMaxWidth()) {
        BatteryIndicator(part(BatteryComponent.LEFT), stringResource(R.string.left), Modifier.weight(1f)) {
            BudArt(BudSide.Left)
        }
        BatteryIndicator(part(BatteryComponent.RIGHT), stringResource(R.string.right), Modifier.weight(1f)) {
            BudArt(BudSide.Right)
        }
        BatteryIndicator(
            case,
            stringResource(R.string.case_alt),
            Modifier.weight(1f),
            note = case?.seenAtMillis?.takeIf { it > 0 }?.let { advertAge(it) }
        ) { statusColor ->
            CaseArt(statusColor = statusColor)
        }
    }
}

/** "Updated …" for a case reading taken from the case's own advert, ticking while shown. */
@Composable
private fun advertAge(seenAtMillis: Long): String {
    val now by produceState(System.currentTimeMillis(), seenAtMillis) {
        while (true) {
            value = System.currentTimeMillis()
            // Wake when the whole-minute age changes, so "just now" never outlives its minute.
            delay(60_000 - (System.currentTimeMillis() - seenAtMillis).coerceAtLeast(0) % 60_000)
        }
    }
    val minutes = ageMinutes(seenAtMillis, now)
    return if (minutes == 0) {
        stringResource(R.string.home_battery_updated_now)
    } else {
        pluralStringResource(R.plurals.home_battery_updated_minutes, minutes, minutes)
    }
}

/** Whole minutes from [seenAtMillis] to [nowMillis]; 0 under a minute or when the clock went back. */
internal fun ageMinutes(seenAtMillis: Long, nowMillis: Long): Int =
    ((nowMillis - seenAtMillis).coerceAtLeast(0) / 60_000).toInt()

@Preview(uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
fun BatteryViewPreview() {
    XpodsTheme {
        BatteryView(
            batteryList = listOf(
                Battery(BatteryComponent.LEFT, 86, BatteryStatus.NOT_CHARGING),
                Battery(BatteryComponent.RIGHT, 18, BatteryStatus.CHARGING),
                Battery(BatteryComponent.CASE, 0, BatteryStatus.DISCONNECTED)
            ),
            modifier = Modifier
                .background(Xpods.colors.surface)
                .padding(16.dp)
        )
    }
}
