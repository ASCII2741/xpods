package io.github.ascii2741.xpods.presentation.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.bluetooth.AACPManager
import io.github.ascii2741.xpods.presentation.components.StyledList
import io.github.ascii2741.xpods.presentation.components.StyledListItem
import io.github.ascii2741.xpods.presentation.viewmodel.AirPodsViewModel

@Composable
fun MicrophoneSettingsRoute(
    viewModel: AirPodsViewModel
) {
    val state by viewModel.uiState.collectAsState()

    val id = AACPManager.Companion.ControlCommandIdentifiers.MIC_MODE

    Box (
        modifier = Modifier
            .fillMaxSize()
    ) {
        MicrophoneSettingsScreen(
            selectedMode = state.controlStates[id]?.getOrNull(0)?.toInt() ?: 0,
            onMicrophoneSettingsChanged = {
                viewModel.setControlCommandInt(id, it)
            }
        )
    }
}

@Composable
fun MicrophoneSettingsScreen(
    selectedMode: Int,
    onMicrophoneSettingsChanged: (Int) -> Unit
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(top = 8.dp)
            .padding(horizontal = 16.dp)
    ) {
        StyledList {
            StyledListItem(
                name = stringResource(R.string.microphone_automatic),
                selected = selectedMode == 0,
                onClick = { onMicrophoneSettingsChanged(0) }
            )

            StyledListItem(
                name = stringResource(R.string.microphone_always_right),
                selected = selectedMode == 1,
                onClick = { onMicrophoneSettingsChanged(1) }
            )

            StyledListItem(
                name = stringResource(R.string.microphone_always_left),
                selected = selectedMode == 2,
                onClick = { onMicrophoneSettingsChanged(2) }
            )
        }
    }
}
