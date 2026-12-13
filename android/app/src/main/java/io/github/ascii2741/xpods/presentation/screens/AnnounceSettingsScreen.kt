/*
    Xpods - your AirPods, fully featured on Android
    Copyright (C) 2026 ASCII2741 and Xpods contributors
    See THIRD_PARTY_NOTICES.md for the original 2026 notice.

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
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import io.github.ascii2741.xpods.BuildConfig
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.announce.CallNotificationHandler
import io.github.ascii2741.xpods.presentation.components.MaterialButtonStyle
import io.github.ascii2741.xpods.presentation.components.StyledButton
import io.github.ascii2741.xpods.presentation.components.StyledList
import io.github.ascii2741.xpods.presentation.components.StyledListItem
import io.github.ascii2741.xpods.presentation.components.StyledSwitchTrack
import io.github.ascii2741.xpods.presentation.components.StyledToggle
import io.github.ascii2741.xpods.presentation.theme.Xpods
import io.github.ascii2741.xpods.presentation.theme.xpodsCard
import io.github.ascii2741.xpods.services.AnnounceNotificationService
import java.text.Collator

/** Size of the app icons in the allow-list. */
private val ANNOUNCE_ICON_SIZE = 32.dp

/**
 * Settings of Announce Notifications: the master switch, notification access (with the
 * disclosure shown before the system screen), options, the nod action, head gestures for calls
 * from other apps (which use the same access) and the app allow-list.
 * In the Play build ([BuildConfig.FEATURE_NOTIFICATION_ACCESS] false) only a one-line notice.
 */
@Composable
fun AnnounceSettingsScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, top = 16.dp, end = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (BuildConfig.FEATURE_NOTIFICATION_ACCESS) {
            AnnounceSettingsContent()
        } else {
            AnnounceNote(stringResource(R.string.announce_unavailable_play))
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun AnnounceSettingsContent() {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences(AnnounceNotificationService.PREFS_NAME, Context.MODE_PRIVATE)
    }
    var enabled by remember { mutableStateOf(prefs.getBoolean(AnnounceNotificationService.PREF_ENABLED, false)) }
    var senderOnly by remember {
        mutableStateOf(prefs.getBoolean(AnnounceNotificationService.PREF_SENDER_ONLY, false))
    }
    var onlyLocked by remember {
        mutableStateOf(prefs.getBoolean(AnnounceNotificationService.PREF_ONLY_LOCKED, false))
    }
    var gestures by remember { mutableStateOf(prefs.getBoolean(AnnounceNotificationService.PREF_GESTURES, true)) }
    // Read by CallNotificationHandler (same preferences file), independent of the switch above.
    var callGestures by remember {
        mutableStateOf(prefs.getBoolean(CallNotificationHandler.PREF_VOIP_HEAD_GESTURES, true))
    }
    var nodAction by remember {
        mutableStateOf(
            prefs.getString(AnnounceNotificationService.PREF_NOD_ACTION, null)
                ?: AnnounceNotificationService.NOD_MARK_READ
        )
    }
    var allowed by remember {
        mutableStateOf<Set<String>>(
            prefs.getStringSet(AnnounceNotificationService.PREF_PACKAGES, null)?.toSet() ?: emptySet()
        )
    }

    // Re-checked on every resume, so returning from the system screen updates it.
    var accessGranted by remember { mutableStateOf(announceAccessGranted(context)) }
    LifecycleResumeEffect(context) {
        accessGranted = announceAccessGranted(context)
        onPauseOrDispose { }
    }

    val iconPx = with(LocalDensity.current) { ANNOUNCE_ICON_SIZE.roundToPx() }
    var apps by remember { mutableStateOf<List<AnnounceAppEntry>?>(null) }
    LaunchedEffect(context, iconPx) {
        val ticked = allowed
        apps = withContext(Dispatchers.IO) { loadAnnounceApps(context, iconPx, ticked) }
    }

    // Click handlers read and write state only through the state objects, so a handler from an
    // earlier composition still acts on the current values.
    fun togglePackage(packageName: String) {
        val next = if (packageName in allowed) allowed - packageName else allowed + packageName
        allowed = next
        prefs.edit { putStringSet(AnnounceNotificationService.PREF_PACKAGES, HashSet(next)) }
    }

    fun selectNodAction(value: String) {
        nodAction = value
        prefs.edit { putString(AnnounceNotificationService.PREF_NOD_ACTION, value) }
    }

    StyledToggle(
        label = stringResource(R.string.announce_toggle),
        description = stringResource(R.string.announce_toggle_description),
        checked = enabled,
        onCheckedChange = { on ->
            enabled = on
            prefs.edit { putBoolean(AnnounceNotificationService.PREF_ENABLED, on) }
        },
        header = true
    )

    if (accessGranted) {
        StyledList {
            StyledListItem(
                name = stringResource(R.string.announce_access_title),
                description = stringResource(R.string.announce_access_allowed),
                onClick = { openAnnounceListenerSettings(context) }
            )
        }
    } else {
        // Prominent disclosure, shown before the user is sent to the system screen.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .xpodsCard()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.announce_access_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.announce_disclosure),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        StyledButton(
            onClick = { openAnnounceListenerSettings(context) },
            modifier = Modifier.fillMaxWidth(),
            maxScale = 0.05f,
            materialButtonStyle = MaterialButtonStyle.Filled
        ) {
            Text(text = stringResource(R.string.announce_grant_access))
        }
        Column(modifier = Modifier.fillMaxWidth()) {
            AnnounceNote(stringResource(R.string.announce_restricted_settings_hint))
            StyledButton(
                onClick = { openAnnounceAppInfo(context) },
                materialButtonStyle = MaterialButtonStyle.Normal
            ) {
                Text(stringResource(R.string.announce_open_app_info))
            }
        }
    }

    StyledList(title = stringResource(R.string.announce_options_title)) {
        StyledToggle(
            label = stringResource(R.string.announce_sender_only),
            description = stringResource(R.string.announce_sender_only_description),
            checked = senderOnly,
            onCheckedChange = { on ->
                senderOnly = on
                prefs.edit { putBoolean(AnnounceNotificationService.PREF_SENDER_ONLY, on) }
            }
        )
        StyledToggle(
            label = stringResource(R.string.announce_only_locked),
            description = stringResource(R.string.announce_only_locked_description),
            checked = onlyLocked,
            onCheckedChange = { on ->
                onlyLocked = on
                prefs.edit { putBoolean(AnnounceNotificationService.PREF_ONLY_LOCKED, on) }
            }
        )
        StyledToggle(
            label = stringResource(R.string.announce_gestures),
            description = stringResource(announceGestureDescription(nodAction)),
            checked = gestures,
            onCheckedChange = { on ->
                gestures = on
                prefs.edit { putBoolean(AnnounceNotificationService.PREF_GESTURES, on) }
            }
        )
    }

    if (gestures) {
        StyledList(
            title = stringResource(R.string.announce_nod_title),
            description = stringResource(R.string.announce_nod_description)
        ) {
            StyledListItem(
                name = stringResource(R.string.announce_nod_mark_read),
                onClick = { selectNodAction(AnnounceNotificationService.NOD_MARK_READ) },
                selected = nodAction != AnnounceNotificationService.NOD_OPEN &&
                    nodAction != AnnounceNotificationService.NOD_NONE
            )
            StyledListItem(
                name = stringResource(R.string.announce_nod_open),
                onClick = { selectNodAction(AnnounceNotificationService.NOD_OPEN) },
                selected = nodAction == AnnounceNotificationService.NOD_OPEN
            )
            StyledListItem(
                name = stringResource(R.string.announce_nod_none),
                onClick = { selectNodAction(AnnounceNotificationService.NOD_NONE) },
                selected = nodAction == AnnounceNotificationService.NOD_NONE
            )
        }
    }

    // Ringing calls from other apps use the same notification access, also while Announce
    // Notifications is off, so the switch lives here.
    StyledList(title = stringResource(R.string.announce_calls_title)) {
        StyledToggle(
            label = stringResource(R.string.announce_call_gestures),
            description = stringResource(R.string.announce_call_gestures_description),
            checked = callGestures,
            onCheckedChange = { on ->
                callGestures = on
                prefs.edit { putBoolean(CallNotificationHandler.PREF_VOIP_HEAD_GESTURES, on) }
            }
        )
    }

    if (enabled && allowed.isEmpty()) {
        AnnounceNote(stringResource(R.string.announce_apps_none_ticked), error = true)
    }
    val list = apps
    when {
        list == null -> StyledList(title = stringResource(R.string.announce_apps_title)) {
            StyledListItem(name = stringResource(R.string.announce_apps_loading))
        }
        list.isEmpty() -> StyledList(title = stringResource(R.string.announce_apps_title)) {
            StyledListItem(name = stringResource(R.string.announce_apps_empty))
        }
        // The list is built once per visit, so each row keeps its app.
        else -> key(list) {
            StyledList(
                title = stringResource(R.string.announce_apps_title),
                description = stringResource(R.string.announce_apps_description)
            ) {
                for (app in list) {
                    val ticked = app.packageName in allowed
                    StyledListItem(
                        name = app.label,
                        // The whole row is the switch: one focusable node, read once with its state.
                        modifier = Modifier.toggleable(
                            value = ticked,
                            role = Role.Switch,
                            onValueChange = { togglePackage(app.packageName) }
                        ),
                        leadingContent = { AnnounceAppIcon(app.icon) },
                        trailingContent = { StyledSwitchTrack(checked = ticked) }
                    )
                }
            }
        }
    }

    AnnounceNote(stringResource(R.string.announce_conditions_note))
    AnnounceNote(stringResource(R.string.announce_background_note))
}

@Composable
private fun AnnounceNote(text: String, error: Boolean = false) {
    Text(
        text = text,
        style = Xpods.type.description,
        // textTertiary keeps notes at about 6:1; a 60% alpha text colour did not guarantee 4.5:1.
        color = if (error) Xpods.colors.error else Xpods.colors.textTertiary,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}

@Composable
private fun AnnounceAppIcon(icon: ImageBitmap?) {
    if (icon != null) {
        Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(ANNOUNCE_ICON_SIZE))
    } else {
        Spacer(modifier = Modifier.size(ANNOUNCE_ICON_SIZE))
    }
}

@StringRes
private fun announceGestureDescription(nodAction: String): Int = when (nodAction) {
    AnnounceNotificationService.NOD_OPEN -> R.string.announce_gestures_open
    AnnounceNotificationService.NOD_NONE -> R.string.announce_gestures_dismiss_only
    else -> R.string.announce_gestures_mark_read
}

/** One row of the allow-list. Identity equality: a loaded list is never rebuilt in place. */
private class AnnounceAppEntry(val packageName: String, val label: String, val icon: ImageBitmap?)

/**
 * Launcher apps (visible through the launcher `<queries>` entry), plus recently notifying and
 * already ticked apps without a launcher entry so they can still be ticked or unticked. Recently
 * notifying apps come first, the rest alphabetically. Runs off the main thread.
 */
private fun loadAnnounceApps(context: Context, iconPx: Int, ticked: Set<String>): List<AnnounceAppEntry> {
    val pm = context.packageManager
    val own = context.packageName
    val entries = LinkedHashMap<String, AnnounceAppEntry>()
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val resolved = try {
        pm.queryIntentActivities(launcher, PackageManager.ResolveInfoFlags.of(0L))
    } catch (e: RuntimeException) {
        emptyList()
    }
    for (info in resolved) {
        val packageName = info.activityInfo?.packageName ?: continue
        if (packageName == own || packageName in entries) continue
        val label = runCatching { info.loadLabel(pm).toString() }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: packageName
        val icon = runCatching { info.loadIcon(pm).toBitmap(iconPx, iconPx).asImageBitmap() }.getOrNull()
        entries[packageName] = AnnounceAppEntry(packageName, label, icon)
    }
    val recent = AnnounceNotificationService.recentPackages
    for (packageName in recent + ticked) {
        if (packageName == own || packageName in entries) continue
        entries[packageName] = installedAppEntry(pm, packageName, iconPx)
    }
    val recentRank = HashMap<String, Int>()
    recent.forEachIndexed { index, packageName -> recentRank[packageName] = index }
    val collator = Collator.getInstance()
    return entries.values.sortedWith(
        compareBy<AnnounceAppEntry> { recentRank[it.packageName] ?: Int.MAX_VALUE }
            .thenComparator { a, b -> collator.compare(a.label, b.label) }
    )
}

/** An app found by package name; an app that is not visible or not installed shows its package name. */
private fun installedAppEntry(pm: PackageManager, packageName: String, iconPx: Int): AnnounceAppEntry {
    val info = try {
        pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }
    val label = info?.let { runCatching { pm.getApplicationLabel(it).toString() }.getOrNull() }
        ?.takeIf { it.isNotBlank() } ?: packageName
    val icon = info?.let { runCatching { pm.getApplicationIcon(it).toBitmap(iconPx, iconPx).asImageBitmap() }.getOrNull() }
    return AnnounceAppEntry(packageName, label, icon)
}

private fun announceAccessGranted(context: Context): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

/** The listener's own access switch; the full listener list where that screen does not exist. */
private fun openAnnounceListenerSettings(context: Context) {
    val component = ComponentName(context, AnnounceNotificationService::class.java).flattenToString()
    val detail = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
        .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component)
    if (!startAnnounceActivity(context, detail) &&
        !startAnnounceActivity(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    ) {
        Toast.makeText(context, R.string.announce_settings_unavailable, Toast.LENGTH_SHORT).show()
    }
}

/** App info, where "Allow restricted settings" lives for sideloaded apps. */
private fun openAnnounceAppInfo(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    if (!startAnnounceActivity(context, intent)) {
        Toast.makeText(context, R.string.announce_settings_unavailable, Toast.LENGTH_SHORT).show()
    }
}

private fun startAnnounceActivity(context: Context, intent: Intent): Boolean = try {
    context.startActivity(intent)
    true
} catch (e: ActivityNotFoundException) {
    false
} catch (e: SecurityException) {
    false
}
