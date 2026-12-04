package com.rrrrobert.watchbattery

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

class PushWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        BatteryPusher.push(applicationContext)
        return Result.success()
    }
}

object WearScheduler {
    /** Backup push every 15 min, independent of the phone asking. Safe to call repeatedly. */
    fun ensurePeriodic(context: Context) {
        val req = PeriodicWorkRequestBuilder<PushWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork("battery-push", ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun pushNow(context: Context) {
        WorkManager.getInstance(context)
            .enqueueUniqueWork("battery-push-now", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<PushWorker>().build())
    }
}
