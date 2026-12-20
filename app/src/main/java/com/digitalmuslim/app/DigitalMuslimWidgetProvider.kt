package com.digitalmuslim.app

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews

/**
 * Temporary diagnostic implementation.
 * Deliberately avoids calculations, network calls, custom drawables and complex layouts.
 */
class DigitalMuslimWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = RemoteViews(context.packageName, R.layout.widget_digital_muslim)
        views.setTextViewText(R.id.widget_test_message, "DIGITAL MUSLIM\nWIDGET TEST OK")
        ids.forEach { manager.updateAppWidget(it, views) }
    }
}
