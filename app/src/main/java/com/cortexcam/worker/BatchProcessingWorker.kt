package com.cortexcam.worker

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.cortexcam.BuildConfig
import com.cortexcam.ai.AiAnalyzer
import com.cortexcam.ai.AiResult
import com.cortexcam.ai.GeminiCloudAnalyzer
import com.cortexcam.ai.MediaPipeAnalyzer
import com.cortexcam.ai.ModelManager
import com.cortexcam.data.CortexCamDatabase
import com.cortexcam.data.PhotoStatus
import kotlinx.coroutines.delay

class BatchProcessingWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val TAG = "BatchProcessingWorker"
        const val KEY_PHOTO_IDS = "photo_ids"
        const val KEY_USE_CLOUD = "use_cloud"
        private const val RATE_LIMIT_DELAY_MS = 13_000L
        private const val RATE_LIMIT_429_DELAY_MS = 60_000L
        private const val MAX_IMAGE_DIMENSION = 1024
        private const val KEY_PROGRESS_DONE = "progress_done"
        private const val KEY_PROGRESS_TOTAL = "progress_total"
    }

    override suspend fun doWork(): Result {
        val photoIds = inputData.getLongArray(KEY_PHOTO_IDS) ?: return Result.failure()
        if (photoIds.isEmpty()) return Result.failure()
        val useCloud = inputData.getBoolean(KEY_USE_CLOUD, false)

        val db = CortexCamDatabase.getDatabase(applicationContext)
        val dao = db.photoDao()

        Log.d(TAG, "Starting batch processing of ${photoIds.size} photos")

        var index = 0
        var done = 0
        while (index < photoIds.size) {
            if (isStopped) {
                Log.d(TAG, "Worker stopped at photo $index/${photoIds.size}")
                return Result.success()
            }

            val photoId = photoIds[index]
            val photo = dao.getById(photoId)
            if (photo == null) {
                Log.w(TAG, "Photo $photoId not found, skipping")
                index++
                continue
            }
            if (photo.status != PhotoStatus.PENDING) {
                Log.d(TAG, "Photo $photoId status is ${photo.status}, skipping")
                index++
                continue
            }

            dao.update(photo.copy(status = PhotoStatus.PROCESSING))

            try {
                val uri = Uri.parse(photo.uri)
                val bitmap = loadScaledBitmap(uri)
                if (bitmap == null) {
                    Log.w(TAG, "Could not load bitmap for photo $photoId")
                    dao.update(photo.copy(status = PhotoStatus.FAILED, retryCount = photo.retryCount + 1))
                    index++
                    continue
                }

                val aiResult = if (useCloud) analyzeWithCloud(bitmap) else analyzeOnDevice(bitmap)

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
                done++
                Log.d(TAG, "Processed photo $photoId ($done/${photoIds.size})")
                index++
            } catch (e: Exception) {
                val isRateLimited = e.message?.contains("429") == true || e.message?.contains("RESOURCE_EXHAUSTED") == true
                if (isRateLimited) {
                    Log.w(TAG, "Rate limited on photo $photoId, waiting ${RATE_LIMIT_429_DELAY_MS}ms then retrying")
                    dao.update(photo.copy(status = PhotoStatus.PENDING))
                    delay(RATE_LIMIT_429_DELAY_MS)
                    // Don't increment index — retry same photo
                } else {
                    Log.e(TAG, "Processing failed for photo $photoId", e)
                    dao.update(
                        photo.copy(
                            status = PhotoStatus.FAILED,
                            retryCount = photo.retryCount + 1
                        )
                    )
                    index++
                }
            }

            setProgress(workDataOf(
                KEY_PROGRESS_DONE to done,
                KEY_PROGRESS_TOTAL to photoIds.size
            ))

            // Rate limit: wait before next cloud API call (not needed for on-device)
            if (useCloud && index < photoIds.size) {
                delay(RATE_LIMIT_DELAY_MS)
            }
        }

        mediaPipeAnalyzer?.close()
        mediaPipeAnalyzer = null
        Log.d(TAG, "Batch processing complete: $done/${photoIds.size} photos succeeded")
        return Result.success()
    }

    private var mediaPipeAnalyzer: MediaPipeAnalyzer? = null

    private fun getOrCreateMediaPipeAnalyzer(): MediaPipeAnalyzer? {
        mediaPipeAnalyzer?.let { return it }
        val modelManager = ModelManager(applicationContext)
        val modelPath = modelManager.modelPath() ?: return null
        if (!modelManager.hasEnoughRam()) return null
        val analyzer = MediaPipeAnalyzer(modelPath)
        analyzer.initialize(applicationContext)
        mediaPipeAnalyzer = analyzer
        return analyzer
    }

    private suspend fun analyzeOnDevice(bitmap: Bitmap): AiResult {
        // 1. Try MediaPipe + Gemma 3n (preferred on-device, engine reused across batch)
        val mpAnalyzer = getOrCreateMediaPipeAnalyzer()
        if (mpAnalyzer != null) {
            try {
                return mpAnalyzer.analyze(applicationContext, bitmap)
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

    private suspend fun analyzeWithCloud(bitmap: Bitmap): AiResult {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isBlank()) {
            throw Exception("No API key configured for cloud analysis")
        }
        val cloudAnalyzer = GeminiCloudAnalyzer(apiKey)
        return cloudAnalyzer.analyze(bitmap)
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
