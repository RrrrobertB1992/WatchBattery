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
        Scheduler.cancel(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) Scheduler.refreshNow(context)
    }

    companion object {
        const val ACTION_REFRESH = "com.rrrrobert.watchbattery.REFRESH"
        private const val MAX_BITMAP_SIDE = 400

        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, BatteryWidgetProvider::class.java))
            ids.forEach { update(context, manager, it) }
        }

        private fun update(context: Context, manager: AppWidgetManager, id: Int) {
            val options = manager.getAppWidgetOptions(id)
            val density = context.resources.displayMetrics.density
            val wDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0).takeIf { it > 0 } ?: 72
            val hDp = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0).takeIf { it > 0 } ?: 72
            var w = (wDp * density).toInt().coerceAtLeast(64)
            var h = (hDp * density).toInt().coerceAtLeast(64)
            val longest = maxOf(w, h)
            if (longest > MAX_BITMAP_SIDE) { // keep the RemoteViews bitmap small
                val k = MAX_BITMAP_SIDE.toFloat() / longest
                w = (w * k).toInt()
                h = (h * k).toInt()
            }

            val bitmap = WidgetRenderer.render(context, Prefs.state(context), w, h)
            val views = RemoteViews(context.packageName, R.layout.widget_battery)
            views.setImageViewBitmap(R.id.widget_image, bitmap)

            val tap = Intent(context, BatteryWidgetProvider::class.java).setAction(ACTION_REFRESH)
            val pi = PendingIntent.getBroadcast(
                context, 0, tap, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, pi)
            manager.updateAppWidget(id, views)
        }
    }
}
