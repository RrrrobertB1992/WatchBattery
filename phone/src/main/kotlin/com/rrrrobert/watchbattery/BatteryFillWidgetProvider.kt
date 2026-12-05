package com.rrrrobert.watchbattery

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews

/** The fill-style widget (watch icon fills from the bottom). Shares data, refresh and settings with the ring widget. */
class BatteryFillWidgetProvider : AppWidgetProvider() {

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
        // Keep refreshing while any ring widget is still on the home screen.
        if (!BatteryWidgetProvider.hasRingWidgets(context)) Scheduler.cancel(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == BatteryWidgetProvider.ACTION_REFRESH) Scheduler.refreshNow(context)
    }

    companion object {
        private const val BITMAP_W = 360
        private const val BITMAP_H = 360

        fun hasFillWidgets(context: Context): Boolean =
            AppWidgetManager.getInstance(context)
                .getAppWidgetIds(ComponentName(context, BatteryFillWidgetProvider::class.java)).isNotEmpty()

        fun updateAllFill(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            manager.getAppWidgetIds(ComponentName(context, BatteryFillWidgetProvider::class.java))
                .forEach { update(context, manager, it) }
        }

        private fun update(context: Context, manager: AppWidgetManager, id: Int) {
            val bitmap = FillRenderer.render(context, Prefs.state(context), BITMAP_W, BITMAP_H)
            val views = RemoteViews(context.packageName, R.layout.widget_battery)
            views.setImageViewBitmap(R.id.widget_image, bitmap)
            views.setInt(R.id.widget_bg, "setImageAlpha", Prefs.bgAlpha(context) * 255 / 100)

            val tap = Intent(context, BatteryFillWidgetProvider::class.java).setAction(BatteryWidgetProvider.ACTION_REFRESH)
            val pi = PendingIntent.getBroadcast(
                context, 1, tap, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, pi)
            manager.updateAppWidget(id, views)
        }
    }
}
