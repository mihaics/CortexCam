package com.cortexcam.ui.settings

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.cortexcam.BuildConfig
import com.cortexcam.ai.GeminiCloudAnalyzer
import com.cortexcam.ai.MediaPipeAnalyzer
import com.cortexcam.ai.ModelManager
import com.cortexcam.data.PhotoRepository
import com.cortexcam.data.UserPreferences
import com.cortexcam.worker.ModelDownloadWorker
import com.cortexcam.worker.PhotoSyncManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

data class ModelStatus(
    val mediaPipeAvailable: Boolean = false,
    val modelDownloaded: Boolean = false,
    val modelSizeBytes: Long = 0L,
    val deviceSupported: Boolean = false,
    val mlKitAvailable: Boolean = false,
    val downloadProgress: Int? = null, // null = not downloading, 0-100 = in progress
    val isDownloading: Boolean = false
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    val preferences = UserPreferences(application)
    private val repository = PhotoRepository(application)
    private val syncManager = PhotoSyncManager(application)
    private val modelManager = ModelManager(application)

    val totalCount: Flow<Int> = repository.getTotalCount()
    val processedCount: Flow<Int> = repository.getProcessedCount()
    val queueCount: Flow<Int> = repository.getQueueCount()
    val failedCount: Flow<Int> = repository.getFailedCount()
    val discoveredCount: Flow<Int> = repository.getDiscoveredCount()

    private val _aiStatus = MutableStateFlow("Checking...")
    val aiStatus: StateFlow<String> = _aiStatus.asStateFlow()

    private val _modelStatus = MutableStateFlow(ModelStatus())
    val modelStatus: StateFlow<ModelStatus> = _modelStatus.asStateFlow()

    init {
        checkAiStatus()
        refreshModelStatus()
        observeModelDownload()
    }

    private fun checkAiStatus() {
        viewModelScope.launch {
            val parts = mutableListOf<String>()

            // Check on-device
            if (modelManager.isModelAvailable() && modelManager.hasEnoughRam()) {
                parts.add("On-device: MediaPipe + Gemma 3n (ready)")
            } else if (modelManager.isModelAvailable()) {
                parts.add("On-device: Model downloaded (insufficient RAM)")
            } else if (modelManager.hasEnoughRam()) {
                parts.add("On-device: Model not downloaded")
            } else {
                parts.add("On-device: Not supported (insufficient RAM)")
            }

            // Check cloud
            val apiKey = BuildConfig.GEMINI_API_KEY
            if (apiKey.isBlank()) {
                parts.add("Cloud: No API key configured")
            } else {
                try {
                    val cloud = GeminiCloudAnalyzer(apiKey)
                    val error = cloud.checkAvailability()
                    parts.add(if (error == null) {
                        "Cloud: Gemini 2.5 Flash Lite (ready)"
                    } else {
                        "Cloud: Unreachable - $error"
                    })
                } catch (e: Exception) {
                    Log.e("SettingsViewModel", "Cloud check failed", e)
                    parts.add("Cloud: Error - ${e.message?.take(40)}")
                }
            }

            _aiStatus.value = parts.joinToString("\n")
        }
    }

    fun refreshModelStatus() {
        _modelStatus.value = _modelStatus.value.copy(
            modelDownloaded = modelManager.isModelAvailable(),
            modelSizeBytes = modelManager.modelSizeBytes(),
            deviceSupported = modelManager.isDeviceSupported(),
            mediaPipeAvailable = MediaPipeAnalyzer.isAvailable(getApplication())
        )
    }

    private fun observeModelDownload() {
        viewModelScope.launch {
            WorkManager.getInstance(getApplication<Application>())
                .getWorkInfosForUniqueWorkFlow("model_download")
                .collect { workInfos ->
                    val info = workInfos.firstOrNull()
                    if (info != null) {
                        val isRunning = info.state == WorkInfo.State.RUNNING || info.state == WorkInfo.State.ENQUEUED
                        val progress = info.progress.getInt(ModelDownloadWorker.KEY_PROGRESS_PERCENT, -1)
                        _modelStatus.value = _modelStatus.value.copy(
                            isDownloading = isRunning,
                            downloadProgress = if (isRunning && progress >= 0) progress else null
                        )
                        if (info.state == WorkInfo.State.SUCCEEDED) {
                            refreshModelStatus()
                            checkAiStatus()
                        }
                    } else {
                        _modelStatus.value = _modelStatus.value.copy(
                            isDownloading = false,
                            downloadProgress = null
                        )
                    }
                }
        }
    }

    fun downloadModel() {
        val url = preferences.modelDownloadUrl
        syncManager.enqueueModelDownload(url)
    }

    fun cancelModelDownload() {
        syncManager.cancelModelDownload()
    }

    fun deleteModel() {
        modelManager.deleteModel()
        refreshModelStatus()
        checkAiStatus()
    }

    fun startBackfill() {
        val minDate = when (preferences.backfillMode) {
            UserPreferences.BackfillMode.ALL -> null
            UserPreferences.BackfillMode.NEW_ONLY -> System.currentTimeMillis()
        }
        repository.startBackfill(minDate)
        preferences.backfillCompleted = true
    }

    fun retryFailed() {
        viewModelScope.launch {
            repository.retryAllFailed()
        }
    }

    fun deleteAllData() {
        viewModelScope.launch {
            repository.deleteAllData()
        }
    }
}
