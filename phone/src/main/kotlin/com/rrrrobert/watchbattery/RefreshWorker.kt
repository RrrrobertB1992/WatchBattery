package com.rrrrobert.watchbattery

import android.content.Context
import android.net.Uri
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.DataMap
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import java.util.concurrent.TimeUnit

/**
 * 1. Asks the connected watch(es) for a fresh reading (the reply arrives via [WatchDataService]).
 * 2. Reads the last DataItem the watch left behind, so something sensible shows even if the watch is asleep.
 * 3. Redraws the widget (this also updates its "stale" dimming).
 */
class RefreshWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val ctx = applicationContext

        try {
            val nodes = Tasks.await(Wearable.getNodeClient(ctx).connectedNodes, 10, TimeUnit.SECONDS)
            val messages = Wearable.getMessageClient(ctx)
            for (node in nodes) {
                try {
                    Tasks.await(messages.sendMessage(node.id, Protocol.PATH_REQUEST, ByteArray(0)), 10, TimeUnit.SECONDS)
                } catch (e: Exception) {
                }
            }
        } catch (e: Exception) {
        }

        try {
            val uri = Uri.Builder().scheme(PutDataRequest.WEAR_URI_SCHEME).path(Protocol.PATH_BATTERY).build()
            val buffer = Tasks.await(Wearable.getDataClient(ctx).getDataItems(uri), 10, TimeUnit.SECONDS)
            try {
                var best: DataMap? = null
                for (item in buffer) {
                    val map = DataMapItem.fromDataItem(item).dataMap
                    val current = best
                    if (current == null || map.getLong(Protocol.KEY_TIME) > current.getLong(Protocol.KEY_TIME)) best = map
                }
                best?.let {
                    Prefs.saveState(
                        ctx,
                        it.getInt(Protocol.KEY_PERCENT),
                        it.getBoolean(Protocol.KEY_CHARGING),
                        it.getLong(Protocol.KEY_TIME),
                    )
                }
            } finally {
                buffer.release()
            }
        } catch (e: Exception) {
        }

        BatteryWidgetProvider.updateAll(ctx)
        return Result.success()
    }
}
