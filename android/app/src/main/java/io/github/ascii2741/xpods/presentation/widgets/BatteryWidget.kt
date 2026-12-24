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
import android.os.BatteryManager
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import io.github.ascii2741.xpods.MainActivity
import io.github.ascii2741.xpods.R
import io.github.ascii2741.xpods.services.ServiceManager
import kotlin.io.encoding.ExperimentalEncodingApi

private const val TAG = "BatteryWidget"

/** Shown under each AirPods ring while Xpods has no connection. */
private const val NO_VALUE = "–"

/** Name to (text, progress ring, charging icon) of the left bud, the right bud and the case. */
private val AIRPODS_VIEWS = mapOf(
    R.string.left to Triple(R.id.left_battery_widget, R.id.left_battery_progress, R.id.left_charging_icon),
    R.string.right to Triple(R.id.right_battery_widget, R.id.right_battery_progress, R.id.right_charging_icon),
    R.string.case_alt to Triple(R.id.case_battery_widget, R.id.case_battery_progress, R.id.case_charging_icon)
)

/**
 * What a screen reader says for one level: a bare percentage does not say whose it is. Every update
 * has to set it, because a widget keeps the description of the update before.
 */
internal fun Context.spokenBattery(label: Int, level: Int?): String =
    if (level == null) {
        getString(R.string.home_battery_unknown, getString(label))
    } else {
        getString(R.string.widget_battery_part, getString(label), level)
    }

class BatteryWidget : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val service = ServiceManager.getService()
        if (service != null) {
            try {
                service.updateBattery()
            } catch (e: IllegalArgumentException) {
                // RemoteViews over the platform size limit; the next battery change tries again.
                Log.w(TAG, "battery widget update rejected: ${e.javaClass.simpleName}")
            }
            return
        }
        // Without the service there is no AirPods connection, so replace the last values shown
        // instead of leaving them on screen.
        try {
            appWidgetManager.updateAppWidget(appWidgetIds, notConnectedViews(context))
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "not-connected widget update rejected: ${e.javaClass.simpleName}")
        }
    }

    /**
     * The 'not connected' state: empty AirPods rings with a dash and no charging icons, plus the
     * phone battery when that option is on, as AirPodsService.updateBatteryWidget shows it.
     * Tapping opens the app, as it does when the service draws the widget. Only resource ids,
     * text and numbers, so the update stays far below the RemoteViews size limit.
     */
    private fun notConnectedViews(context: Context): RemoteViews =
        RemoteViews(context.packageName, R.layout.battery_widget).apply {
            setOnClickPendingIntent(
                R.id.battery_widget,
                PendingIntent.getActivity(
                    context,
                    0,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )

            for ((label, views) in AIRPODS_VIEWS) {
                val (text, progress, chargingIcon) = views
                setTextViewText(text, NO_VALUE)
                setContentDescription(text, context.spokenBattery(label, null))
                setProgressBar(progress, 100, 0, false)
                setViewVisibility(chargingIcon, View.GONE)
            }

            // Same preference and default as AirPodsService (it writes true on first start).
            val showPhoneBattery = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
                .getBoolean("show_phone_battery_in_widget", true)
            setViewVisibility(
                R.id.phone_battery_widget_container,
                if (showPhoneBattery) View.VISIBLE else View.GONE
            )
            if (showPhoneBattery) {
                val batteryManager: BatteryManager? =
                    context.getSystemService(BatteryManager::class.java)
                // getIntProperty returns Integer.MIN_VALUE when the property is not supported.
                val level = batteryManager
                    ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
                    ?.takeIf { it in 0..100 }
                val charging = batteryManager
                    ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_STATUS) ==
                    BatteryManager.BATTERY_STATUS_CHARGING
                setTextViewText(R.id.phone_battery_widget, level?.let { "$it%" } ?: NO_VALUE)
                setContentDescription(
                    R.id.phone_battery_widget, context.spokenBattery(R.string.widget_phone, level)
                )
                setProgressBar(R.id.phone_battery_progress, 100, level ?: 0, false)
                setViewVisibility(
                    R.id.phone_charging_icon,
                    if (charging) View.VISIBLE else View.GONE
                )
            }
        }
}
