package io.github.ascii2741.xpods.presentation.screens.onboarding

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import com.google.accompanist.permissions.rememberPermissionState
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.presentation.XpodsIcons
import io.github.ascii2741.xpods.presentation.components.ListItemOrientation
import io.github.ascii2741.xpods.presentation.components.MaterialButtonStyle
import io.github.ascii2741.xpods.presentation.components.StyledButton
import io.github.ascii2741.xpods.presentation.components.StyledIconButton
import io.github.ascii2741.xpods.presentation.components.StyledList
import io.github.ascii2741.xpods.presentation.components.StyledListItem
import io.github.ascii2741.xpods.presentation.components.StyledListScope
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.XpodsDimens
import io.github.ascii2741.xpods.presentation.theme.XpodsShapes

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun PermissionsPage(
    onBackward: () -> Unit,
    onForward: () -> Unit
) {
    // Remembered, not a plain local: the permission results arrive after a recomposition.
    var grantingAll by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val canDrawOverlays = remember { mutableStateOf(Settings.canDrawOverlays(context)) }

    fun requestOverlay() {
        try {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:${context.packageName}".toUri())
            )
        } catch (_: ActivityNotFoundException) {
            // No overlay settings screen on this phone; the row stays ungranted.
        }
    }

    // Grant all asks in this order: Bluetooth, notifications, phone, overlay. Each answer asks for the next.
    val phonePermissionState = rememberMultiplePermissionsState(
        listOf(
            "android.permission.READ_PHONE_STATE",
            "android.permission.ANSWER_PHONE_CALLS"
        )
    ) {
        if (grantingAll && !canDrawOverlays.value) requestOverlay()
    }

    val notificationPermissionState = rememberPermissionState("android.permission.POST_NOTIFICATIONS") {
        if (grantingAll) {
            if (!phonePermissionState.allPermissionsGranted) phonePermissionState.launchMultiplePermissionRequest()
            else if (!canDrawOverlays.value) requestOverlay()
        }
    }

    val bluetoothPermissionsState = rememberMultiplePermissionsState(
        listOf(
            "android.permission.BLUETOOTH_CONNECT",
            "android.permission.BLUETOOTH_SCAN",
            "android.permission.BLUETOOTH",
            "android.permission.BLUETOOTH_ADMIN",
            "android.permission.BLUETOOTH_ADVERTISE"
        )
    ) {
        if (grantingAll) {
            if (!notificationPermissionState.status.isGranted) notificationPermissionState.launchPermissionRequest()
            else if (!phonePermissionState.allPermissionsGranted) phonePermissionState.launchMultiplePermissionRequest()
            else if (!canDrawOverlays.value) requestOverlay()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canDrawOverlays.value = Settings.canDrawOverlays(context)
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val bluetoothGranted = bluetoothPermissionsState.allPermissionsGranted
    val notificationsGranted = notificationPermissionState.status.isGranted
    val phoneGranted = phonePermissionState.allPermissionsGranted
    val overlayGranted = canDrawOverlays.value

    OnboardingPageLayout(
        title = stringResource(R.string.permissions),
        actions = {
            StyledButton(
                onClick = {
                    grantingAll = true
                    when {
                        !bluetoothGranted -> bluetoothPermissionsState.launchMultiplePermissionRequest()
                        !notificationsGranted -> notificationPermissionState.launchPermissionRequest()
                        !phoneGranted -> phonePermissionState.launchMultiplePermissionRequest()
                        !overlayGranted -> requestOverlay()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !(bluetoothGranted && notificationsGranted && phoneGranted && overlayGranted),
                materialButtonStyle = MaterialButtonStyle.Tonal
            ) {
                Text(stringResource(R.string.onboarding_grant_all))
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StyledIconButton(
                    icon = XpodsIcons.Back,
                    onClick = onBackward,
                    materialButtonStyle = MaterialButtonStyle.Tonal,
                    contentDescription = stringResource(R.string.back)
                )
                StyledButton(
                    onClick = onForward,
                    modifier = Modifier.weight(1f),
                    enabled = bluetoothGranted,
                    materialButtonStyle = MaterialButtonStyle.Filled
                ) {
                    Text(stringResource(R.string.onboarding_continue))
                }
            }
        }
    ) {
        StyledList(title = stringResource(R.string.onboarding_permissions_required)) {
            PermissionItem(
                icon = XpodsIcons.Bluetooth,
                name = R.string.onboarding_permission_bluetooth,
                description = R.string.onboarding_permission_bluetooth_description,
                granted = bluetoothGranted,
                onGrant = {
                    grantingAll = false
                    bluetoothPermissionsState.launchMultiplePermissionRequest()
                }
            )
        }
        StyledList(title = stringResource(R.string.onboarding_permissions_optional)) {
            PermissionItem(
                icon = XpodsIcons.Bell,
                name = R.string.onboarding_permission_notifications,
                description = R.string.onboarding_permission_notifications_description,
                granted = notificationsGranted,
                onGrant = {
                    grantingAll = false
                    notificationPermissionState.launchPermissionRequest()
                }
            )
            PermissionItem(
                icon = XpodsIcons.HeadGesture,
                name = R.string.onboarding_permission_phone,
                description = R.string.onboarding_permission_phone_description,
                granted = phoneGranted,
                onGrant = {
                    grantingAll = false
                    phonePermissionState.launchMultiplePermissionRequest()
                }
            )
            PermissionItem(
                icon = XpodsIcons.Overlay,
                name = R.string.onboarding_permission_overlay,
                description = R.string.onboarding_permission_overlay_description,
                granted = overlayGranted,
                onGrant = {
                    grantingAll = false
                    requestOverlay()
                }
            )
        }
    }
}

/** A permission row: icon badge, name and purpose; tappable until granted, then a check and "Granted". */
@Composable
private fun StyledListScope.PermissionItem(
    icon: ImageVector,
    @StringRes name: Int,
    @StringRes description: Int,
    granted: Boolean,
    onGrant: () -> Unit,
) {
    val colors = Xpods.colors
    StyledListItem(
        name = stringResource(name),
        description = stringResource(description),
        onClick = if (granted) null else onGrant,
        orientation = ListItemOrientation.Vertical,
        leadingContent = {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(colors.surfaceHigh, XpodsShapes.badge),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(XpodsDimens.iconSize),
                    tint = colors.accentText
                )
            }
        },
        trailingContent = if (granted) {
            {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .background(colors.accentStart.copy(alpha = 0.16f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = XpodsIcons.Check,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = colors.accentText
                        )
                    }
                    Text(
                        text = stringResource(R.string.onboarding_permission_granted),
                        style = Xpods.type.description,
                        color = colors.textSecondary
                    )
                }
            }
        } else {
            null
        }
    )
}
