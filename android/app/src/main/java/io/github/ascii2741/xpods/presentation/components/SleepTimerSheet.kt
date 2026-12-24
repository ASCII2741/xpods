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

package io.github.ascii2741.xpods.presentation.components

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsDimens
import io.github.ascii2741.xpods.utils.SleepTimer

private val TIMER_MINUTES = listOf(15, 30, 45, 60, 90)

/** Starts the [SleepTimer]; while it runs, shows the time left and cancels it. */
@Composable
fun SleepTimerSheet(visible: Boolean, onDismiss: () -> Unit) {
    StyledBottomSheet(visible = visible, onDismiss = onDismiss) {
        val minutesLeft = sleepTimerMinutesLeft()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(XpodsDimens.cardGap)
        ) {
            Text(
                text = stringResource(R.string.sleep_timer),
                style = Xpods.type.cardTitle,
                color = Xpods.colors.text,
                modifier = Modifier.semantics { heading() }
            )
            if (minutesLeft == null) {
                StyledList {
                    TIMER_MINUTES.forEach { minutes ->
                        StyledListItem(
                            name = stringResource(R.string.sleep_timer_minutes, minutes),
                            onClick = {
                                SleepTimer.start(minutes)
                                onDismiss()
                            },
                            // No chevron: the row starts the timer instead of opening a screen.
                            trailingContent = {}
                        )
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.sleep_timer_stops_in, minutesLeft),
                    style = Xpods.type.display,
                    color = Xpods.colors.text
                )
                StyledButton(
                    onClick = {
                        SleepTimer.cancel()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = stringResource(R.string.sleep_timer_cancel))
                }
            }
            Text(
                text = stringResource(R.string.sleep_timer_note),
                style = Xpods.type.description,
                color = Xpods.colors.textTertiary
            )
        }
    }
}

/** Whole minutes left on the [SleepTimer], refreshed every 30 s; null when it is off. */
@Composable
fun sleepTimerMinutesLeft(): Int? {
    val endsAt by SleepTimer.endsAt.collectAsState()
    var now by remember(endsAt) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(endsAt) {
        while (endsAt != null) {
            delay(30_000)
            now = SystemClock.elapsedRealtime()
        }
    }
    return SleepTimer.minutesLeft(endsAt, now)
}
