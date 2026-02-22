package com.cortexcam.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf

class PhotoSyncManager(private val context: Context) {

    fun enqueueProcessing(photoDbId: Long) {
        val workRequest = OneTimeWorkRequestBuilder<PhotoProcessingWorker>()
            .setInputData(workDataOf(PhotoProcessingWorker.KEY_PHOTO_ID to photoDbId))
            .setConstraints(
                Constraints.Builder()
                    .setRequiresBatteryNotLow(true)
                    .setRequiresStorageNotLow(true)
                    .build()
            )
            .addTag("photo_processing")
            .build()
        WorkManager.getInstance(context).enqueue(workRequest)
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
