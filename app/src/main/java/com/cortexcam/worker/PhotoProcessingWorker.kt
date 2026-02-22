package com.cortexcam.worker

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.cortexcam.ai.AiAnalyzer
import com.cortexcam.ai.AiResult
import com.cortexcam.data.CortexCamDatabase
import com.cortexcam.data.PhotoStatus
import com.cortexcam.metadata.MetadataWriter

class PhotoProcessingWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val TAG = "PhotoProcessingWorker"
        const val KEY_PHOTO_ID = "photo_id"
        private const val MAX_IMAGE_DIMENSION = 1024
    }

    override suspend fun doWork(): Result {
        val photoId = inputData.getLong(KEY_PHOTO_ID, -1)
        if (photoId == -1L) return Result.failure()

        val db = CortexCamDatabase.getDatabase(applicationContext)
        val dao = db.photoDao()
        val photo = dao.getById(photoId) ?: return Result.failure()

        dao.update(photo.copy(status = PhotoStatus.PROCESSING))

        val analyzer = AiAnalyzer { applicationContext }
        val writer = MetadataWriter(applicationContext)

        return try {
            val uri = Uri.parse(photo.uri)
            val bitmap = loadScaledBitmap(uri) ?: return Result.failure()

            val aiResult = try {
                analyzer.analyze(bitmap)
            } catch (e: Exception) {
                Log.w(TAG, "Prompt API failed, trying fallback", e)
                val desc = analyzer.describeFallback(bitmap)
                AiResult(
                    label = "Photo",
                    scene = "Unknown",
                    mood = "Neutral",
                    objects = emptyList(),
                    colors = emptyList(),
                    description = desc
                )
            }

            try {
                writer.writeAll(uri, aiResult)
            } catch (e: Exception) {
                Log.w(TAG, "Metadata write partially failed", e)
            }

            dao.update(
                photo.copy(
                    label = aiResult.label,
                    scene = aiResult.scene,
                    mood = aiResult.mood,
                    objects = aiResult.objects.joinToString(","),
                    colors = aiResult.colors.joinToString(","),
                    description = aiResult.description,
                    status = PhotoStatus.DONE,
                    processedAt = System.currentTimeMillis(),
                    rawAiResponse = aiResult.toJson()
                )
            )
            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "Processing failed for photo $photoId", e)
            dao.update(
                photo.copy(
                    status = PhotoStatus.FAILED,
                    retryCount = photo.retryCount + 1
                )
            )
            if (photo.retryCount < 2) Result.retry() else Result.failure()
        } finally {
            analyzer.close()
        }
    }

    private fun loadScaledBitmap(uri: Uri): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        applicationContext.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        }
        val width = options.outWidth
        val height = options.outHeight
        var sampleSize = 1
        while (width / sampleSize > MAX_IMAGE_DIMENSION || height / sampleSize > MAX_IMAGE_DIMENSION) {
            sampleSize *= 2
        }
        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return applicationContext.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOptions)
        }
    }
}
