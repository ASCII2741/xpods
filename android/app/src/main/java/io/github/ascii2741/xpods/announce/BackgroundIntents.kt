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

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.Log

/**
 * Sends other apps' notification PendingIntents (mark as read, open, answer or decline a call)
 * from the notification listener, where Xpods is usually in the background. On API 34+ the
 * send opts in to passing on the background-activity-start privileges Xpods has. The system
 * can still refuse to start an activity; that refusal is silent and not reported here.
 */
object BackgroundIntents {
    private const val TAG = "BackgroundIntents"

    /** Sends [intent] with the background activity-start opt-in. Returns false when cancelled or refused. */
    fun send(context: Context, intent: PendingIntent): Boolean = try {
        intent.send(context, 0, null, null, null, null, options())
        Log.d(TAG, "PendingIntent sent")
        true
    } catch (e: PendingIntent.CanceledException) {
        Log.w(TAG, "PendingIntent not sent: ${e.javaClass.simpleName}")
        false
    } catch (e: RuntimeException) {
        // SecurityException and anything else the system throws: never crash the listener.
        Log.w(TAG, "PendingIntent not sent: ${e.javaClass.simpleName}")
        false
    }

    /**
     * API 36 deprecated MODE_BACKGROUND_ACTIVITY_START_ALLOWED in favour of ALLOW_ALWAYS, which
     * grants the same privileges plus those of a privileged permission. API 33 has no opt-in, so
     * no options are sent there.
     */
    @Suppress("DEPRECATION")
    private fun options(): Bundle? = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA -> ActivityOptions.makeBasic()
            .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS)
            .toBundle()
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> ActivityOptions.makeBasic()
            .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
            .toBundle()
        else -> null
    }
}
