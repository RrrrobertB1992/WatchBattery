package com.rrrrobert.watchbattery

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews

class BatteryWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        Scheduler.ensure(context)
        ids.forEach { update(context, manager, it) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, newOptions: Bundle) {
        update(context, manager, id)
    }

    override fun onEnabled(context: Context) {
        Scheduler.ensure(context)
        Scheduler.refreshNow(context)
    }

    override fun onDisabled(context: Context) {
        // Keep refreshing while any fill widget is still on the home screen.
        if (!BatteryFillWidgetProvider.hasFillWidgets(context)) Scheduler.cancel(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) Scheduler.refreshNow(context)
    }

    companion object {
        const val ACTION_REFRESH = "com.rrrrobert.watchbattery.REFRESH"
        private const val BITMAP_SIDE = 360

        fun hasRingWidgets(context: Context): Boolean =
            AppWidgetManager.getInstance(context)
                .getAppWidgetIds(ComponentName(context, BatteryWidgetProvider::class.java)).isNotEmpty()

        /** Redraws every widget, ring and fill. */
        fun updateAll(context: Context) {
            BatteryFillWidgetProvider.updateAllFill(context)
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, BatteryWidgetProvider::class.java))
            ids.forEach { update(context, manager, it) }
        }

        private fun update(context: Context, manager: AppWidgetManager, id: Int) {
            val bitmap = WidgetRenderer.render(context, Prefs.state(context), BITMAP_SIDE)
            val views = RemoteViews(context.packageName, R.layout.widget_battery)
            views.setImageViewBitmap(R.id.widget_image, bitmap)
            views.setInt(R.id.widget_bg, "setImageAlpha", Prefs.bgAlpha(context) * 255 / 100)

            val tap = Intent(context, BatteryWidgetProvider::class.java).setAction(ACTION_REFRESH)
            val pi = PendingIntent.getBroadcast(
                context, 0, tap, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, pi)
            manager.updateAppWidget(id, views)
        }
    }
}
