package com.cortexcam.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf

class PhotoSyncManager(private val context: Context) {

    private val constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .setRequiresBatteryNotLow(true)
        .setRequiresStorageNotLow(true)
        .build()

    fun enqueueBatchProcessing(photoIds: LongArray, useCloud: Boolean = false) {
        val wm = WorkManager.getInstance(context)
        // WorkManager Data has a 10KB limit; chunk into groups of 100
        photoIds.toList().chunked(100).forEach { chunk ->
            val workRequest = OneTimeWorkRequestBuilder<BatchProcessingWorker>()
                .setInputData(workDataOf(
                    BatchProcessingWorker.KEY_PHOTO_IDS to chunk.toLongArray(),
                    BatchProcessingWorker.KEY_USE_CLOUD to useCloud
                ))
                .setConstraints(constraints)
                .addTag("batch_processing")
                .build()
            wm.enqueue(workRequest)
        }
    }

    fun enqueueModelDownload(downloadUrl: String) {
        val wifiConstraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.UNMETERED)
            .setRequiresStorageNotLow(true)
            .build()
        val workRequest = OneTimeWorkRequestBuilder<ModelDownloadWorker>()
            .setInputData(workDataOf(ModelDownloadWorker.KEY_DOWNLOAD_URL to downloadUrl))
            .setConstraints(wifiConstraints)
            .addTag("model_download")
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork("model_download", ExistingWorkPolicy.KEEP, workRequest)
    }

    fun cancelModelDownload() {
        WorkManager.getInstance(context).cancelUniqueWork("model_download")
    }

    fun enqueueBackfill(minDate: Long? = null) {
        val workRequest = OneTimeWorkRequestBuilder<BackfillWorker>()
            .setInputData(
                workDataOf(BackfillWorker.KEY_MIN_DATE to (minDate ?: 0L))
            )
            .addTag("backfill")
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork("backfill", ExistingWorkPolicy.KEEP, workRequest)
    }
}
