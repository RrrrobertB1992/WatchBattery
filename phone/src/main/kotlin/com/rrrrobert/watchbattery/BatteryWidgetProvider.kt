package com.rrrrobert.watchbattery

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import kotlin.math.roundToInt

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
        private const val BITMAP_LONG_SIDE = 480

        fun updateAll(context: Context) {
            // Keep the history going even when no widget is on the home screen.
            PhoneBattery.read(context)?.let { History.record(context, "phone", it) }
            if (Prefs.headsetAddress(context) != null) HeadphoneBattery.read(context)?.let { History.record(context, "headset", it) }
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, BatteryWidgetProvider::class.java))
            ids.forEach { update(context, manager, it) }
        }

        private fun update(context: Context, manager: AppWidgetManager, id: Int) {
            // Draw at the widget's own proportions so side-by-side / stacked layouts fit it.
            val opts = manager.getAppWidgetOptions(id)
            val wDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
            val hDp = opts.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
            val ratio = if (wDp > 0 && hDp > 0) (wDp.toFloat() / hDp).coerceIn(0.4f, 2.5f) else 1f
            val bw = if (ratio >= 1f) BITMAP_LONG_SIDE else (BITMAP_LONG_SIDE * ratio).roundToInt()
            val bh = if (ratio >= 1f) (BITMAP_LONG_SIDE / ratio).roundToInt() else BITMAP_LONG_SIDE

            val bitmap = WidgetRenderer.render(context, bw, bh)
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
