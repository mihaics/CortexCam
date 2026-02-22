package com.cortexcam.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.cortexcam.data.CortexCamDatabase
import com.cortexcam.data.MediaStoreRepository
import com.cortexcam.data.PhotoEntity
import com.cortexcam.data.PhotoStatus

class BackfillWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val TAG = "BackfillWorker"
        const val KEY_MIN_DATE = "min_date"
    }

    override suspend fun doWork(): Result {
        val minDate = inputData.getLong(KEY_MIN_DATE, 0L).takeIf { it > 0 }
        val repo = MediaStoreRepository(applicationContext.contentResolver)
        val db = CortexCamDatabase.getDatabase(applicationContext)
        val dao = db.photoDao()

        val images = repo.queryAllImages(minDate)
        Log.d(TAG, "Found ${images.size} images to backfill")

        var inserted = 0
        for (image in images) {
            if (!dao.existsByMediaStoreId(image.id)) {
                val entity = PhotoEntity(
                    mediaStoreId = image.id,
                    uri = image.uri.toString(),
                    displayName = image.displayName,
                    dateTaken = image.dateAdded
                )
                val id = dao.insert(entity)
                if (id > 0) {
                    inserted++
                    val workRequest = OneTimeWorkRequestBuilder<PhotoProcessingWorker>()
                        .setInputData(workDataOf(PhotoProcessingWorker.KEY_PHOTO_ID to id))
                        .addTag("photo_processing")
                        .build()
                    WorkManager.getInstance(applicationContext).enqueue(workRequest)
                }
            }
        }
        Log.d(TAG, "Inserted $inserted new photos for processing")
        return Result.success()
    }
}
