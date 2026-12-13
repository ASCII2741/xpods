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

package io.github.ascii2741.xpods.services

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.NotificationListenerService.Ranking
import android.service.notification.NotificationListenerService.RankingMap
import android.service.notification.StatusBarNotification
import android.util.Log
import io.github.ascii2741.xpods.BuildConfig
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.announce.AnnounceCandidate
import io.github.ascii2741.xpods.announce.AnnounceSettings
import io.github.ascii2741.xpods.announce.AnnouncementPolicy
import io.github.ascii2741.xpods.announce.Announcer
import io.github.ascii2741.xpods.announce.BackgroundIntents
import io.github.ascii2741.xpods.announce.CallNotificationHandler

private const val TAG = "AnnounceNotifications"

/** Notification keys remembered for repeat detection. */
private const val MAX_TRACKED_KEYS = 200

/** Packages remembered for sorting the app list. */
private const val MAX_RECENT_PACKAGES = 50

/** Clears a stuck in-flight announcement: engine start, the longest speech and the gesture window. */
private const val MAX_IN_FLIGHT_MS = 90_000L

/**
 * Announce Notifications: reads new notifications from the apps the user ticked aloud through
 * the AirPods, then lets a head shake dismiss the notification and a nod mark it as read (or
 * open it). Also the entry point for head gestures on ringing calls of other apps
 * ([CallNotificationHandler]).
 *
 * Privacy: notification content stays in memory for as long as one announcement takes. Only a
 * hash of the title and text of announced notifications (for repeat detection) and the names of
 * recently notifying packages (for sorting the app list) are kept, in memory, and nothing about
 * a notification is logged. Inert when [BuildConfig.FEATURE_NOTIFICATION_ACCESS] is false; the
 * play manifest does not declare this service at all.
 *
 * Every callback runs on the main thread.
 */
class AnnounceNotificationService : NotificationListenerService() {

    companion object {
        /** Preferences file shared with the rest of the app. */
        internal const val PREFS_NAME = "settings"
        internal const val PREF_ENABLED = "announce_enabled"
        internal const val PREF_PACKAGES = "announce_packages"
        internal const val PREF_SENDER_ONLY = "announce_sender_only"
        internal const val PREF_ONLY_LOCKED = "announce_only_locked"
        internal const val PREF_GESTURES = "announce_gestures"
        internal const val PREF_NOD_ACTION = "announce_nod_action"

        internal const val NOD_MARK_READ = "mark_read"
        internal const val NOD_OPEN = "open"
        internal const val NOD_NONE = "none"

        /** How long a head gesture is awaited after an announcement. */
        internal const val GESTURE_TIMEOUT_MS = 8_000L

        /** Most recent last. Guarded by itself; read from the settings screen. */
        private val recent = LinkedHashSet<String>()

        /** Apps that recently posted a notification that could be read aloud, most recent first. Memory only. */
        internal val recentPackages: Set<String>
            get() = synchronized(recent) { LinkedHashSet(recent.toList().asReversed()) }

        private fun rememberPackage(packageName: String) {
            synchronized(recent) {
                recent.remove(packageName)
                recent.add(packageName)
                val oldest = recent.iterator()
                while (recent.size > MAX_RECENT_PACKAGES && oldest.hasNext()) {
                    oldest.next()
                    oldest.remove()
                }
            }
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())

    /** One handler for the whole listener lifetime; it keeps the ringing-call state between callbacks. */
    private val callHandler by lazy { CallNotificationHandler(this) }

    private var announcer: Announcer? = null

    /** Notification key to the hash of the title and text that were read aloud. */
    private val announced = cappedMap<Int>()

    /** Keys of notifications seen since the listener connected, announced or not. */
    private val seen = cappedMap<Boolean>()

    /** Id of the announcement being spoken or waiting for a gesture; 0 when none. */
    private var inFlight = 0L
    private var lastAnnouncementId = 0L

    /** Key of the notification the running gesture prompt acts on; cleared when it is removed. */
    private var gestureKey: String? = null

    private val prefs: SharedPreferences by lazy { getSharedPreferences(PREFS_NAME, MODE_PRIVATE) }

    private fun <V> cappedMap(): LinkedHashMap<String, V> = object : LinkedHashMap<String, V>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, V>?): Boolean =
            size > MAX_TRACKED_KEYS
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        if (!BuildConfig.FEATURE_NOTIFICATION_ACCESS) return
        // What is already in the shade is not new: an alert-once update of it must stay silent,
        // and its apps go to the top of the app list.
        try {
            val active = activeNotifications ?: return
            val rankingMap = currentRanking
            val ranking = Ranking()
            for (sbn in active) {
                val key = sbn?.key ?: continue
                seen[key] = true
                val ranked = rankingMap?.getRanking(key, ranking) == true
                val candidate = candidateOf(sbn, if (ranked) ranking else null)
                if (couldBeRead(candidate)) rememberPackage(candidate.packageName)
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "active notifications not read: ${e.javaClass.simpleName}")
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        stopAnnouncing()
    }

    override fun onDestroy() {
        stopAnnouncing()
        mainHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?, rankingMap: RankingMap?) {
        if (!BuildConfig.FEATURE_NOTIFICATION_ACCESS || sbn == null) return
        try {
            if (callHandler.onPosted(sbn)) return
            handlePosted(sbn, rankingMap ?: currentRanking)
        } catch (e: RuntimeException) {
            Log.w(TAG, "notification not handled: ${e.javaClass.simpleName}")
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (!BuildConfig.FEATURE_NOTIFICATION_ACCESS || sbn == null) return
        try {
            callHandler.onRemoved(sbn)
        } catch (e: RuntimeException) {
            Log.w(TAG, "removal not handled: ${e.javaClass.simpleName}")
        }
        val key = sbn.key ?: return
        announced.remove(key)
        seen.remove(key)
        if (gestureKey == key) gestureKey = null
    }

    private fun handlePosted(sbn: StatusBarNotification, rankingMap: RankingMap?) {
        val key = sbn.key ?: return
        val ranking = Ranking()
        val ranked = rankingMap?.getRanking(key, ranking) == true
        val candidate = candidateOf(sbn, if (ranked) ranking else null)
        val wasSeen = seen.containsKey(key)
        seen[key] = true
        if (couldBeRead(candidate)) rememberPackage(candidate.packageName)

        val settings = readSettings()
        if (!settings.enabled) return
        val service = ServiceManager.getService() ?: return

        val contentHash = contentHash(candidate)
        val alreadyAnnounced = announced.containsKey(key)
        val sameContent = announced[key] == contentHash
        // An alert-once update of a notification that was posted before it could be read aloud
        // (feature off, buds out, busy) does not alert in the system either.
        if (!alreadyAnnounced && wasSeen && candidate.onlyAlertOnce) return

        // Do Not Disturb, and apps paused by Focus mode or an app timer.
        val dndBlocks = ranked && (!ranking.matchesInterruptionFilter() || ranking.isSuspended)
        // The lock state matters only for "only when locked"; skip the system call otherwise.
        val locked = settings.onlyWhenLocked &&
            getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
        val announce = AnnouncementPolicy.shouldAnnounce(
            c = candidate,
            s = settings,
            ownPackage = packageName,
            wearing = service.wearing.value,
            connected = service.connected.value,
            deviceLocked = locked,
            dndBlocks = dndBlocks,
            alreadyAnnounced = alreadyAnnounced,
            sameContent = sameContent
        )
        if (!announce) return
        if (inFlight != 0L) {
            Log.i(TAG, "announce skipped: busy")
            return
        }

        announced[key] = contentHash
        val spoken = AnnouncementPolicy.spokenText(appLabel(candidate.packageName), candidate, settings)
        val id = ++lastAnnouncementId
        inFlight = id
        mainHandler.postDelayed({
            if (inFlight == id) {
                Log.w(TAG, "announcement did not finish in time")
                inFlight = 0L
                gestureKey = null
            }
        }, MAX_IN_FLIGHT_MS)
        Log.i(TAG, "announcing")
        val speaker = announcer ?: Announcer(this).also { announcer = it }
        speaker.speak(spoken) { completed ->
            if (inFlight != id) return@speak
            if (!completed || !prefs.getBoolean(PREF_GESTURES, true)) {
                inFlight = 0L
                return@speak
            }
            askGesture(id, sbn)
        }
    }

    /** Opens the head-gesture window for the notification that was just read aloud. */
    private fun askGesture(id: Long, sbn: StatusBarNotification) {
        val service = ServiceManager.getService()
        val key = sbn.key
        if (service == null || key == null) {
            inFlight = 0L
            return
        }
        gestureKey = key
        service.askHeadGesture(GESTURE_TIMEOUT_MS) { result ->
            if (inFlight == id) inFlight = 0L
            // Removed meanwhile (dismissed on the phone, or the listener went away): do nothing.
            if (gestureKey != key) return@askHeadGesture
            gestureKey = null
            try {
                when (result) {
                    false -> dismiss(key)
                    true -> nod(sbn)
                    null -> Unit
                }
            } catch (e: RuntimeException) {
                Log.w(TAG, "gesture action failed: ${e.javaClass.simpleName}")
            }
        }
    }

    private fun dismiss(key: String) {
        cancelNotification(key)
        Log.i(TAG, "gesture: shake, notification dismissed")
    }

    private fun nod(sbn: StatusBarNotification) {
        val notification = sbn.notification ?: return
        when (prefs.getString(PREF_NOD_ACTION, NOD_MARK_READ)) {
            NOD_NONE -> Log.i(TAG, "gesture: nod, no action set")
            NOD_OPEN -> {
                val content = notification.contentIntent
                if (content == null) {
                    Log.i(TAG, "gesture: nod, notification has nothing to open")
                } else {
                    Log.i(TAG, "gesture: nod, open sent=${BackgroundIntents.send(this, content)}")
                }
            }
            else -> {
                val markRead = markAsReadIntent(notification)
                if (markRead == null) {
                    Log.i(TAG, "gesture: nod, notification has no mark-as-read action")
                } else {
                    Log.i(TAG, "gesture: nod, mark as read sent=${BackgroundIntents.send(this, markRead)}")
                }
            }
        }
    }

    /**
     * The first mark-as-read action that needs no typed input: the notification's own actions
     * first, then those it publishes for watches (where several messaging apps keep it).
     */
    private fun markAsReadIntent(notification: Notification): PendingIntent? {
        val wearable = try {
            Notification.WearableExtender(notification).actions
        } catch (e: RuntimeException) {
            null
        }
        val actions = notification.actions?.toList().orEmpty() + wearable.orEmpty()
        return actions.firstOrNull { action ->
            action != null &&
                action.semanticAction == Notification.Action.SEMANTIC_ACTION_MARK_AS_READ &&
                action.remoteInputs.isNullOrEmpty() &&
                action.actionIntent != null
        }?.actionIntent
    }

    private fun candidateOf(sbn: StatusBarNotification, ranking: Ranking?): AnnounceCandidate {
        val notification: Notification? = sbn.notification
        val flags = notification?.flags ?: 0
        val extras = notification?.extras
        // The user can hide a channel from the lock screen; treat that like a secret notification.
        val hiddenOnLockScreen = ranking?.lockscreenVisibilityOverride == Notification.VISIBILITY_SECRET
        return AnnounceCandidate(
            key = sbn.key.orEmpty(),
            packageName = sbn.packageName.orEmpty(),
            category = notification?.category,
            ongoing = sbn.isOngoing || (flags and Notification.FLAG_FOREGROUND_SERVICE) != 0,
            groupSummary = (flags and Notification.FLAG_GROUP_SUMMARY) != 0,
            title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
            text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
            secret = notification?.visibility == Notification.VISIBILITY_SECRET || hiddenOnLockScreen,
            onlyAlertOnce = (flags and Notification.FLAG_ONLY_ALERT_ONCE) != 0,
            // Unknown ranking: treat as silent, so it is not read aloud.
            importance = ranking?.importance ?: NotificationManager.IMPORTANCE_UNSPECIFIED
        )
    }

    /** Whether this app's notification could be read aloud at all; decides the app-list order only. */
    private fun couldBeRead(c: AnnounceCandidate): Boolean =
        c.packageName.isNotEmpty() && c.packageName != packageName && !c.ongoing && !c.groupSummary &&
            c.importance >= AnnouncementPolicy.MIN_IMPORTANCE &&
            (!c.title.isNullOrBlank() || !c.text.isNullOrBlank())

    private fun readSettings(): AnnounceSettings = AnnounceSettings(
        enabled = prefs.getBoolean(PREF_ENABLED, false),
        allowedPackages = prefs.getStringSet(PREF_PACKAGES, null)?.toSet() ?: emptySet(),
        senderOnly = prefs.getBoolean(PREF_SENDER_ONLY, false),
        onlyWhenLocked = prefs.getBoolean(PREF_ONLY_LOCKED, false)
    )

    private fun contentHash(c: AnnounceCandidate): Int = 31 * (c.title?.hashCode() ?: 0) + (c.text?.hashCode() ?: 0)

    private fun appLabel(packageName: String): String = try {
        val info = packageManager.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
        packageManager.getApplicationLabel(info).toString().ifBlank { getString(R.string.announce_unknown_app) }
    } catch (e: PackageManager.NameNotFoundException) {
        getString(R.string.announce_unknown_app)
    }

    private fun stopAnnouncing() {
        announcer?.shutdown()
        announcer = null
        inFlight = 0L
        gestureKey = null
    }
}
