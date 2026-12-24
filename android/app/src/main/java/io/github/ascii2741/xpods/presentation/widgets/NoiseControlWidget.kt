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

@file:OptIn(ExperimentalEncodingApi::class)

package io.github.ascii2741.xpods.presentation.widgets

import android.Manifest
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import android.widget.RemoteViews
import io.github.ascii2741.xpods.MainActivity
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.services.ServiceManager
import io.github.ascii2741.xpods.services.listeningModeIntent
import kotlin.io.encoding.ExperimentalEncodingApi

class NoiseControlWidget : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        // The service also draws the current mode.
        ServiceManager.getService()?.let {
            it.updateNoiseControlWidget()
            return
        }
        val views = RemoteViews(context.packageName, R.layout.listening_mode_widget)
        bindClicks(context, views)
        // Android 17 rejects RemoteViews over its size limit; a stale widget beats a crash.
        try {
            appWidgetManager.updateAppWidget(appWidgetIds, views)
        } catch (e: IllegalArgumentException) {
            Log.w("NoiseControlWidget", "widget not updated: ${e.javaClass.simpleName}")
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        // From a button that an older version of the app has bound.
        if (intent.action == "ACTION_SET_ANC_MODE") {
            runCatching { listeningModeIntent(context, intent.getIntExtra("ANC_MODE", 1)).send() }
        }
    }

    companion object {
        /** Makes each button ask the service for its mode; a tap also starts a service that is not running. */
        fun bindClicks(context: Context, views: RemoteViews) {
            // The service cannot start without this permission; the app asks for it.
            val canStart = context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
            for ((button, mode) in listOf(
                R.id.widget_off_button to 1,
                R.id.widget_transparency_button to 3,
                R.id.widget_adaptive_button to 4,
                R.id.widget_anc_button to 2
            )) {
                val click = if (canStart) {
                    listeningModeIntent(context, mode)
                } else {
                    PendingIntent.getActivity(
                        context,
                        0,
                        Intent(context, MainActivity::class.java),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                }
                views.setOnClickPendingIntent(button, click)
            }
        }
    }
}
