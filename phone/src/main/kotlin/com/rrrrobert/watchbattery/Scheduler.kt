package com.rrrrobert.watchbattery

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object Scheduler {
    private const val PERIODIC = "watch-battery-refresh"
    private const val NOW = "watch-battery-refresh-now"
    private const val SOON = "watch-battery-refresh-soon"

    private fun periodic(c: Context, policy: ExistingPeriodicWorkPolicy) {
        val req = PeriodicWorkRequestBuilder<RefreshWorker>(Prefs.intervalMinutes(c).toLong(), TimeUnit.MINUTES).build()
        WorkManager.getInstance(c).enqueueUniquePeriodicWork(PERIODIC, policy, req)
    }

    /** Keep the existing schedule if there is one. */
    fun ensure(c: Context) = periodic(c, ExistingPeriodicWorkPolicy.KEEP)

    /** Apply a changed interval. */
    fun reschedule(c: Context) = periodic(c, ExistingPeriodicWorkPolicy.UPDATE)

    fun cancel(c: Context) {
        WorkManager.getInstance(c).cancelUniqueWork(PERIODIC)
    }

    /** A refresh a little later, e.g. once a just-connected headset has reported its battery. */
    fun refreshSoon(c: Context) {
        WorkManager.getInstance(c).enqueueUniqueWork(
            SOON, ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<RefreshWorker>().setInitialDelay(20, TimeUnit.SECONDS).build(),
        )
    }

    fun refreshNow(c: Context) {
        WorkManager.getInstance(c)
            .enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<RefreshWorker>().build())
    }
}
