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

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.RemoteViews
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.bluetooth.AACPManager
import io.github.ascii2741.xpods.services.ServiceManager
import kotlin.io.encoding.ExperimentalEncodingApi

class NoiseControlWidget : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val views = RemoteViews(context.packageName, R.layout.listening_mode_widget)

        val offIntent = Intent(context, NoiseControlWidget::class.java).apply {
            action = "ACTION_SET_ANC_MODE"
            putExtra("ANC_MODE", 1)
        }
        val transparencyIntent = Intent(context, NoiseControlWidget::class.java).apply {
            action = "ACTION_SET_ANC_MODE"
            putExtra("ANC_MODE", 3)
        }
        val adaptiveIntent = Intent(context, NoiseControlWidget::class.java).apply {
            action = "ACTION_SET_ANC_MODE"
            putExtra("ANC_MODE", 4)
        }
        val ancIntent = Intent(context, NoiseControlWidget::class.java).apply {
            action = "ACTION_SET_ANC_MODE"
            putExtra("ANC_MODE", 2)
        }

        views.setOnClickPendingIntent(
            R.id.widget_off_button,
            PendingIntent.getBroadcast(context, 0, offIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        )
        views.setOnClickPendingIntent(
            R.id.widget_transparency_button,
            PendingIntent.getBroadcast(context, 1, transparencyIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        )
        views.setOnClickPendingIntent(
            R.id.widget_adaptive_button,
            PendingIntent.getBroadcast(context, 2, adaptiveIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        )
        views.setOnClickPendingIntent(
            R.id.widget_anc_button,
            PendingIntent.getBroadcast(context, 3, ancIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        )
        ServiceManager.getService()?.updateNoiseControlWidget()
        // Android 17 rejects RemoteViews over its size limit; a stale widget beats a crash.
        try {
            appWidgetManager.updateAppWidget(appWidgetIds, views)
        } catch (e: IllegalArgumentException) {
            Log.w("NoiseControlWidget", "widget not updated: ${e.javaClass.simpleName}")
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == "ACTION_SET_ANC_MODE") {
            val mode = intent.getIntExtra("ANC_MODE", 1)
            Log.d("NoiseControlWidget", "Setting ANC mode to $mode")
            val service = ServiceManager.getService()

            if (service == null) {
                Log.w("NoiseControlWidget", "Service unavailable")
                return
            }

             service.aacpManager
                .sendControlCommand(
                    AACPManager.Companion.ControlCommandIdentifiers.LISTENING_MODE.value,
                    mode.toByte()
                )
        }
    }
}
