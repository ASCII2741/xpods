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

package io.github.ascii2741.xpods.announce

/**
 * One posted notification as the listener sees it. [title] and [text] are notification content:
 * keep them in memory only and never log them. [toString] leaves them (and the key, which can
 * carry an app's tag) out, so printing a candidate cannot leak content.
 */
data class AnnounceCandidate(
    val key: String,
    val packageName: String,
    val category: String?,
    val ongoing: Boolean,
    val groupSummary: Boolean,
    val title: String?,
    val text: String?,
    val secret: Boolean,
    val onlyAlertOnce: Boolean,
    val importance: Int
) {
    override fun toString(): String =
        "AnnounceCandidate(packageName=$packageName, category=$category, ongoing=$ongoing, " +
            "groupSummary=$groupSummary, title=${redacted(title)}, text=${redacted(text)}, " +
            "secret=$secret, onlyAlertOnce=$onlyAlertOnce, importance=$importance)"

    private fun redacted(value: String?): String = if (value == null) "null" else "<${value.length} chars>"
}

/** The user's Announce Notifications settings. */
data class AnnounceSettings(
    val enabled: Boolean,
    val allowedPackages: Set<String>,
    val senderOnly: Boolean,
    val onlyWhenLocked: Boolean
)

/** Which notifications are read aloud, and what is said. Pure; no Android dependencies. */
object AnnouncementPolicy {
    /** NotificationManager.IMPORTANCE_DEFAULT: the lowest importance that makes a sound. */
    const val MIN_IMPORTANCE = 3

    /** Longest announcement, in UTF-16 chars. */
    const val MAX_SPOKEN_LENGTH = 300

    /**
     * Notification.CATEGORY_* values that are never read aloud: calls (the VoIP gesture handler
     * owns those), alarms, media transport, progress, background services and navigation.
     */
    val EXCLUDED_CATEGORIES: Set<String> = setOf("call", "alarm", "transport", "progress", "service", "navigation")

    private val WHITESPACE = Regex("\\s+")

    /**
     * True only for a new, alerting notification from an allowed app while the user wears the
     * connected AirPods. [alreadyAnnounced] = this key was announced before; [sameContent] = its
     * title and text are unchanged since then. An update is read again only when its content
     * changed and the app did not ask to alert once.
     */
    fun shouldAnnounce(
        c: AnnounceCandidate,
        s: AnnounceSettings,
        ownPackage: String,
        wearing: Boolean,
        connected: Boolean,
        deviceLocked: Boolean,
        dndBlocks: Boolean,
        alreadyAnnounced: Boolean,
        sameContent: Boolean
    ): Boolean {
        if (!s.enabled || !connected || !wearing || dndBlocks) return false
        if (c.packageName == ownPackage || c.packageName !in s.allowedPackages) return false
        if (c.ongoing || c.groupSummary || c.secret) return false
        if (c.importance < MIN_IMPORTANCE) return false
        if (c.category != null && c.category in EXCLUDED_CATEGORIES) return false
        if (c.title.isNullOrBlank() && c.text.isNullOrBlank()) return false
        if (s.onlyWhenLocked && !deviceLocked) return false
        if (alreadyAnnounced && (sameContent || c.onlyAlertOnce)) return false
        return true
    }

    /**
     * "App. Title: Text", or "App. Title" when [AnnounceSettings.senderOnly] is set or there is no
     * text. Runs of whitespace (line breaks included) become one space; the result is cut to
     * [MAX_SPOKEN_LENGTH] chars without splitting a surrogate pair.
     */
    fun spokenText(appLabel: String, c: AnnounceCandidate, s: AnnounceSettings): String {
        val app = clean(appLabel)
        val title = clean(c.title)
        val text = clean(c.text)
        val body = when {
            s.senderOnly || text.isEmpty() -> title
            title.isEmpty() -> text
            else -> "$title: $text"
        }
        val spoken = listOf(app, body).filter { it.isNotEmpty() }.joinToString(". ")
        return truncate(spoken, MAX_SPOKEN_LENGTH)
    }

    private fun clean(value: String?): String = value?.replace(WHITESPACE, " ")?.trim().orEmpty()

    private fun truncate(value: String, max: Int): String {
        if (value.length <= max) return value
        var end = max
        if (Character.isHighSurrogate(value[end - 1])) end--
        return value.substring(0, end)
    }
}
