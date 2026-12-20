package com.digitalmuslim.app

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews

/**
 * Stage 1: stable RemoteViews HUD shell.
 * Prayer-time calculations and live gauge updates are added in later tested stages.
 */
class DigitalMuslimWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = RemoteViews(context.packageName, R.layout.widget_digital_muslim)
        views.setTextViewText(R.id.widget_test_message, "DIGITAL MUSLIM")
        ids.forEach { manager.updateAppWidget(it, views) }
    }
}