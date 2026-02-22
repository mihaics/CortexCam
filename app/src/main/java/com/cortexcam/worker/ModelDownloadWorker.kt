package com.cortexcam.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.cortexcam.ai.ModelManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

class ModelDownloadWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    companion object {
        const val TAG = "ModelDownloadWorker"
        const val KEY_DOWNLOAD_URL = "download_url"
        const val KEY_PROGRESS_PERCENT = "progress_percent"
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val downloadUrl = inputData.getString(KEY_DOWNLOAD_URL)
        if (downloadUrl.isNullOrBlank()) {
            Log.e(TAG, "No download URL provided")
            return@withContext Result.failure()
        }

        val modelManager = ModelManager(applicationContext)
        val tempFile = modelManager.getTempFile()
        val modelFile = modelManager.getModelDestination()

        try {
            Log.d(TAG, "Starting model download from $downloadUrl")

            val url = URL(downloadUrl)
            val connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 30_000
            connection.readTimeout = 60_000
            connection.connect()

            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                Log.e(TAG, "HTTP error ${connection.responseCode}")
                return@withContext Result.failure()
            }

            val totalBytes = connection.contentLengthLong
            var downloadedBytes = 0L

            connection.inputStream.buffered().use { input ->
                tempFile.outputStream().buffered().use { output ->
                    val buffer = ByteArray(8192)
                    var bytesRead: Int
                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        if (isStopped) {
                            tempFile.delete()
                            return@withContext Result.success()
                        }
                        output.write(buffer, 0, bytesRead)
                        downloadedBytes += bytesRead
                        if (totalBytes > 0) {
                            val percent = ((downloadedBytes * 100) / totalBytes).toInt()
                            setProgress(workDataOf(KEY_PROGRESS_PERCENT to percent))
                        }
                    }
                }
            }

            // Atomic rename
            if (tempFile.renameTo(modelFile)) {
                Log.d(TAG, "Model download complete: ${modelFile.length()} bytes")
                setProgress(workDataOf(KEY_PROGRESS_PERCENT to 100))
                Result.success()
            } else {
                Log.e(TAG, "Failed to rename temp file to model file")
                tempFile.delete()
                Result.failure()
            }
        } catch (e: Exception) {
            Log.e(TAG, "Model download failed", e)
            tempFile.delete()
            Result.retry()
        }
    }
}
