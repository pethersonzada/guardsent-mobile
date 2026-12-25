package com.guardsent.app.updates

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

internal class UpdateWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        return try {
            val version = applicationContext.packageManager
                .getPackageInfo(applicationContext.packageName, 0).longVersionCode
            val store = UpdateStore(applicationContext)
            val selection = store.selection()
            val release = ReleaseClient(applicationContext.cacheDir)
                .checkForUpdate(version, selection.channel)
            store.save(release, selection)
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: IOException) {
            Result.retry()
        } catch (failure: Exception) {
            Log.e(TAG, "Periodic update check failed", failure)
            Result.failure()
        }
    }

    companion object {
        private const val TAG = "GuardsentUpdates"
    }
}

internal object UpdateWork {
    private const val UNIQUE_NAME = "guardsent-periodic-update-check"

    fun configure(context: Context, enabled: Boolean, intervalDays: Int) {
        val manager = WorkManager.getInstance(context)
        if (!enabled) {
            manager.cancelUniqueWork(UNIQUE_NAME)
            return
        }
        val interval = if (intervalDays == 7) 7L else 1L
        val request = PeriodicWorkRequestBuilder<UpdateWorker>(interval, TimeUnit.DAYS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()
        manager.enqueueUniquePeriodicWork(
            UNIQUE_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}
