package com.digitalmuslim.app

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews

/**
 * Known-good recovery baseline based on the diagnostic widget confirmed visible on-device.
 * Keep this deliberately simple until launcher rendering is stable.
 */
class DigitalMuslimWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = RemoteViews(context.packageName, R.layout.widget_digital_muslim)
        views.setTextViewText(R.id.widget_test_message, "DIGITAL MUSLIM\nWIDGET TEST OK")
        ids.forEach { manager.updateAppWidget(it, views) }
    }
}