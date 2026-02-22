package com.cortexcam.worker

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.cortexcam.BuildConfig
import com.cortexcam.ai.AiAnalyzer
import com.cortexcam.ai.AiResult
import com.cortexcam.ai.GeminiCloudAnalyzer
import com.cortexcam.ai.MediaPipeAnalyzer
import com.cortexcam.ai.ModelManager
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

        val writer = MetadataWriter(applicationContext)

        return try {
            val uri = Uri.parse(photo.uri)
            val bitmap = loadScaledBitmap(uri) ?: return Result.failure()

            val aiResult = analyzeWithBestAvailable(bitmap)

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
        }
    }

    private suspend fun analyzeWithBestAvailable(bitmap: Bitmap): AiResult {
        // 1. Try MediaPipe + Gemma 3n (preferred on-device)
        val modelManager = ModelManager(applicationContext)
        val modelPath = modelManager.modelPath()
        if (modelPath != null && modelManager.hasEnoughRam()) {
            try {
                val analyzer = MediaPipeAnalyzer(modelPath)
                return analyzer.analyze(applicationContext, bitmap)
            } catch (e: Exception) {
                Log.w(TAG, "MediaPipe analysis failed, trying ML Kit", e)
            }
        }

        // 2. Fall back to ML Kit GenAI on-device
        val analyzer = AiAnalyzer { applicationContext }
        try {
            return analyzer.analyze(bitmap)
        } catch (e: Exception) {
            Log.w(TAG, "On-device Prompt API failed, trying image description", e)
            val desc = analyzer.describeFallback(bitmap)
            return AiResult(
                label = "Photo",
                scene = "Unknown",
                mood = "Neutral",
                objects = emptyList(),
                colors = emptyList(),
                description = desc
            )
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
