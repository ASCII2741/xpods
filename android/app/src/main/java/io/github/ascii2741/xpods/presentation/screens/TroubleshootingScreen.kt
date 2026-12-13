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

package io.github.ascii2741.xpods.presentation.screens

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.presentation.components.ConfirmationDialog
import io.github.ascii2741.xpods.presentation.components.ListItemOrientation
import io.github.ascii2741.xpods.presentation.components.MaterialButtonStyle
import io.github.ascii2741.xpods.presentation.components.StyledBottomSheet
import io.github.ascii2741.xpods.presentation.components.StyledButton
import io.github.ascii2741.xpods.presentation.components.StyledList
import io.github.ascii2741.xpods.presentation.components.StyledListItem
import io.github.ascii2741.xpods.presentation.components.StyledListTitle
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsDimens
import io.github.ascii2741.xpods.presentation.theme.XpodsMotion
import io.github.ascii2741.xpods.presentation.theme.XpodsShapes
import io.github.ascii2741.xpods.presentation.theme.xpodsCard
import io.github.ascii2741.xpods.utils.LogCollector
import io.github.ascii2741.xpods.utils.PublishGates
import java.io.File
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 48dp icon button for the log rows. */
@Composable
private fun CustomIconButton(
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(XpodsDimens.touchTarget)
            .clip(XpodsShapes.control)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

/** Root log collector. Reached from Diagnostics only when root features are detected. */
@Composable
fun TroubleshootingScreen() {
    val context = LocalContext.current
    val resources = LocalResources.current
    val colors = Xpods.colors
    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()

    val logCollector = remember { LogCollector(context) }
    val savedLogs = remember { mutableStateListOf<File>() }
    // Step 0 (check the module scope in Xposed) only applies when the Xposed module is active.
    val firstStep = if (PublishGates.xposedAvailable()) 0 else 1

    var isCollectingLogs by remember { mutableStateOf(false) }
    var showTroubleshootingSteps by remember { mutableStateOf(false) }
    var currentStep by remember { mutableIntStateOf(firstStep) }
    var logContent by remember { mutableStateOf("") }
    var selectedLogFile by remember { mutableStateOf<File?>(null) }
    val showDeleteDialog = remember { mutableStateOf(false) }
    val showDeleteAllDialog = remember { mutableStateOf(false) }
    var isLoadingLogContent by remember { mutableStateOf(false) }
    var logContentLoaded by remember { mutableStateOf(false) }
    var showBottomSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            val logsDir = File(context.filesDir, "logs")
            if (logsDir.exists()) {
                savedLogs.clear()
                savedLogs.addAll(logsDir.listFiles()?.filter { it.name.endsWith(".txt") }
                    ?.sortedByDescending { it.lastModified() } ?: emptyList())
            }
        }
    }

    val saveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch(Dispatchers.IO) {
                try {
                    context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                        outputStream.write(logContent.toByteArray())
                    }
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, R.string.troubleshooting_log_saved, Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            context,
                            resources.getString(R.string.troubleshooting_save_failed, e.localizedMessage.orEmpty()),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }
    }

    val instructionText = stringResource(
        when (currentStep) {
            0 -> R.string.troubleshooting_step_xposed
            1 -> R.string.troubleshooting_step_disconnect
            2 -> R.string.troubleshooting_step_preparing
            3 -> R.string.troubleshooting_step_collecting
            else -> R.string.troubleshooting_step_done
        }
    )

    fun openLogBottomSheet(file: File) {
        selectedLogFile = file
        logContent = ""
        isLoadingLogContent = false
        logContentLoaded = false
        showBottomSheet = true
    }

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = XpodsDimens.gutter)
        ) {
            Spacer(modifier = Modifier.height(16.dp))

            StyledList(title = stringResource(R.string.saved_logs)) {
                if (savedLogs.isEmpty()) {
                    StyledListItem(name = stringResource(R.string.no_logs_found))
                }
                savedLogs.forEach { logFile ->
                    StyledListItem(
                        name = logFile.name,
                        description = formatLogDate(logFile.lastModified()),
                        orientation = ListItemOrientation.Vertical,
                        onClick = { openLogBottomSheet(logFile) },
                        trailingContent = {
                            CustomIconButton(
                                onClick = {
                                    selectedLogFile = logFile
                                    showDeleteDialog.value = true
                                }
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = stringResource(R.string.troubleshooting_delete),
                                    tint = colors.error
                                )
                            }
                        }
                    )
                }
            }

            if (savedLogs.size > 1) {
                StyledButton(
                    onClick = { showDeleteAllDialog.value = true },
                    modifier = Modifier.fillMaxWidth(),
                    tint = colors.error,
                    materialButtonStyle = MaterialButtonStyle.Normal
                ) {
                    Text(stringResource(R.string.troubleshooting_delete_all))
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            AnimatedVisibility(
                visible = !showTroubleshootingSteps,
                enter = fadeIn(animationSpec = tween(XpodsMotion.standardMillis)),
                exit = fadeOut(animationSpec = tween(XpodsMotion.standardMillis))
            ) {
                StyledButton(
                    onClick = {
                        currentStep = firstStep
                        showTroubleshootingSteps = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isCollectingLogs,
                    materialButtonStyle = MaterialButtonStyle.Filled
                ) {
                    Text(stringResource(R.string.collect_logs))
                }
            }

            AnimatedVisibility(
                visible = showTroubleshootingSteps,
                enter = fadeIn(animationSpec = tween(XpodsMotion.standardMillis)) +
                    slideInVertically(animationSpec = tween(XpodsMotion.standardMillis)) { it / 2 },
                exit = fadeOut(animationSpec = tween(XpodsMotion.standardMillis)) +
                    slideOutVertically(animationSpec = tween(XpodsMotion.standardMillis)) { it / 2 }
            ) {
                Column {
                    StyledListTitle(stringResource(R.string.troubleshooting_steps))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .xpodsCard()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = instructionText,
                            style = Xpods.type.body,
                            color = colors.text
                        )

                        when (currentStep) {
                            0 -> {
                                StyledButton(
                                    onClick = {
                                        coroutineScope.launch {
                                            logCollector.openXposedSettings(context)
                                            delay(2000)
                                            currentStep = 1
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(stringResource(R.string.troubleshooting_open_xposed))
                                }
                            }

                            1 -> {
                                StyledButton(
                                    onClick = {
                                        currentStep = 2
                                        isCollectingLogs = true

                                        coroutineScope.launch {
                                            try {
                                                logCollector.clearLogs()

                                                logCollector.addLogMarker(LogCollector.LogMarkerType.START)

                                                logCollector.killBluetoothService()

                                                withContext(Dispatchers.Main) {
                                                    delay(500)
                                                    currentStep = 3
                                                }

                                                val timestamp = SimpleDateFormat(
                                                    "yyyyMMdd_HHmmss",
                                                    Locale.US
                                                ).format(Date())

                                                logContent =
                                                    logCollector.startLogCollection(
                                                        listener = { /* Removed live log display */ },
                                                        connectionDetectedCallback = {
                                                            launch {
                                                                delay(5000)
                                                                withContext(Dispatchers.Main) {
                                                                    if (isCollectingLogs) {
                                                                        logCollector.stopLogCollection()
                                                                        currentStep = 4
                                                                        isCollectingLogs =
                                                                            false
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    )

                                                val logFile =
                                                    logCollector.saveLogToInternalStorage(
                                                        "airpods_log_$timestamp.txt",
                                                        logContent
                                                    )
                                                logFile?.let {
                                                    withContext(Dispatchers.Main) {
                                                        savedLogs.add(0, it)
                                                        selectedLogFile = it
                                                        Toast.makeText(
                                                            context,
                                                            resources.getString(R.string.troubleshooting_log_saved_named, it.name),
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                }
                                            } catch (e: Exception) {
                                                withContext(Dispatchers.Main) {
                                                    Toast.makeText(
                                                        context,
                                                        resources.getString(
                                                            R.string.troubleshooting_collect_failed,
                                                            e.localizedMessage.orEmpty()
                                                        ),
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                    isCollectingLogs = false
                                                    currentStep = firstStep
                                                }
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    materialButtonStyle = MaterialButtonStyle.Filled
                                ) {
                                    Text(stringResource(R.string.troubleshooting_continue))
                                }
                            }

                            2, 3 -> {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    CircularProgressIndicator(
                                        color = colors.accentStart,
                                        trackColor = colors.surfaceTop
                                    )

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Text(
                                        text = stringResource(
                                            if (currentStep == 2) {
                                                R.string.troubleshooting_preparing
                                            } else {
                                                R.string.troubleshooting_collecting
                                            }
                                        ),
                                        style = Xpods.type.description,
                                        color = colors.textSecondary
                                    )

                                    if (currentStep == 3) {
                                        Spacer(modifier = Modifier.height(16.dp))

                                        StyledButton(
                                            onClick = {
                                                coroutineScope.launch {
                                                    logCollector.addLogMarker(
                                                        LogCollector.LogMarkerType.CUSTOM,
                                                        "Manual stop requested by user"
                                                    )
                                                    delay(1000)
                                                    logCollector.stopLogCollection()
                                                    delay(500)

                                                    withContext(Dispatchers.Main) {
                                                        currentStep = 4
                                                        isCollectingLogs = false
                                                        Toast.makeText(
                                                            context,
                                                            R.string.troubleshooting_collection_stopped,
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(stringResource(R.string.troubleshooting_stop))
                                        }
                                    }
                                }
                            }

                            4 -> {
                                ShareSaveButtons(
                                    onShare = { selectedLogFile?.let { shareLog(context, it) } },
                                    onSave = { selectedLogFile?.let { saveLauncher.launch(it.name) } }
                                )

                                StyledButton(
                                    onClick = {
                                        currentStep = firstStep
                                        showTroubleshootingSteps = false
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    materialButtonStyle = MaterialButtonStyle.Filled
                                ) {
                                    Text(stringResource(R.string.troubleshooting_done))
                                }
                            }
                        }
                    }
                }
            }

            if (selectedLogFile != null) {
                ConfirmationDialog(
                    showDialog = showDeleteDialog,
                    title = stringResource(R.string.troubleshooting_delete_log_title),
                    message = stringResource(R.string.troubleshooting_delete_message),
                    confirmText = stringResource(R.string.troubleshooting_delete),
                    onConfirm = {
                        selectedLogFile?.let { file ->
                            if (file.delete()) {
                                savedLogs.remove(file)
                                Toast.makeText(context, R.string.troubleshooting_log_deleted, Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, R.string.troubleshooting_delete_failed, Toast.LENGTH_SHORT).show()
                            }
                        }
                        showDeleteDialog.value = false
                    }
                )
            }

            ConfirmationDialog(
                showDialog = showDeleteAllDialog,
                title = stringResource(R.string.troubleshooting_delete_all_title),
                message = stringResource(R.string.troubleshooting_delete_message),
                confirmText = stringResource(R.string.troubleshooting_delete_all),
                onConfirm = {
                    val files = savedLogs.toList()
                    coroutineScope.launch(Dispatchers.IO) {
                        val deletedCount = files.count { it.delete() }
                        withContext(Dispatchers.Main) {
                            if (deletedCount > 0) {
                                savedLogs.clear()
                                Toast.makeText(
                                    context,
                                    context.resources.getQuantityString(
                                        R.plurals.troubleshooting_logs_deleted,
                                        deletedCount,
                                        deletedCount
                                    ),
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                Toast.makeText(context, R.string.troubleshooting_delete_all_failed, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    showDeleteAllDialog.value = false
                }
            )

            Spacer(modifier = Modifier.height(16.dp))
        }

        StyledBottomSheet(
            visible = showBottomSheet,
            onDismiss = { showBottomSheet = false }
        ) {
            LaunchedEffect(selectedLogFile) {
                if (!logContentLoaded) {
                    delay(300)
                    withContext(Dispatchers.IO) {
                        isLoadingLogContent = true
                        logContent = try {
                            selectedLogFile?.readText() ?: ""
                        } catch (e: Exception) {
                            resources.getString(R.string.troubleshooting_log_load_failed, e.localizedMessage.orEmpty())
                        }
                        isLoadingLogContent = false
                        logContentLoaded = true
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column {
                    Text(
                        text = selectedLogFile?.name ?: stringResource(R.string.troubleshooting_log_content),
                        style = Xpods.type.cardTitle,
                        color = colors.text
                    )
                    Text(
                        text = formatLogDate(selectedLogFile?.lastModified() ?: 0),
                        style = Xpods.type.description,
                        color = colors.textTertiary
                    )
                }

                if (isLoadingLogContent) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = colors.accentStart, trackColor = colors.surfaceTop)
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp)
                            .background(colors.backgroundDeep, XpodsShapes.input)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp)
                                .horizontalScroll(rememberScrollState())
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = logContent,
                                style = Xpods.type.body.copy(fontFamily = FontFamily.Monospace),
                                color = colors.textSecondary,
                                softWrap = false
                            )
                        }
                    }
                }

                ShareSaveButtons(
                    onShare = { selectedLogFile?.let { shareLog(context, it) } },
                    onSave = { selectedLogFile?.let { saveLauncher.launch(it.name) } }
                )
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            logCollector.stopLogCollection()
        }
    }
}

@Composable
private fun ShareSaveButtons(onShare: () -> Unit, onSave: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        StyledButton(onClick = onShare, modifier = Modifier.weight(1f)) {
            // The label says it; the icons stay silent for TalkBack.
            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(20.dp))
            Text(stringResource(R.string.troubleshooting_share))
        }
        StyledButton(onClick = onSave, modifier = Modifier.weight(1f)) {
            Icon(painterResource(id = R.drawable.ic_save), contentDescription = null, modifier = Modifier.size(20.dp))
            Text(stringResource(R.string.troubleshooting_save))
        }
    }
}

private fun shareLog(context: Context, file: File) {
    val fileUri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_STREAM, fileUri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.troubleshooting_share_log)))
}

private fun formatLogDate(millis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(millis))
