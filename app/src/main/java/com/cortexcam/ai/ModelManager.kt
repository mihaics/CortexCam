package com.cortexcam.ai

import android.app.ActivityManager
import android.content.Context
import java.io.File

class ModelManager(private val context: Context) {

    companion object {
        private const val MODELS_DIR = "models"
        private const val MODEL_FILENAME = "gemma3n-e2b.litertlm"
        private const val MIN_RAM_MB = 6 * 1024L
    }

    private val modelsDir: File
        get() = File(context.filesDir, MODELS_DIR)

    private val modelFile: File
        get() = File(modelsDir, MODEL_FILENAME)

    fun isModelAvailable(): Boolean = modelFile.exists() && modelFile.length() > 0

    fun modelPath(): String? = if (isModelAvailable()) modelFile.absolutePath else null

    fun modelSizeBytes(): Long = if (modelFile.exists()) modelFile.length() else 0L

    fun deleteModel(): Boolean = modelFile.delete()

    fun hasEnoughRam(): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        return memInfo.totalMem / (1024 * 1024) >= MIN_RAM_MB
    }

    fun isDeviceSupported(): Boolean = hasEnoughRam()

    fun ensureModelsDir() {
        if (!modelsDir.exists()) modelsDir.mkdirs()
    }

    fun getTempFile(): File {
        ensureModelsDir()
        return File(modelsDir, "$MODEL_FILENAME.tmp")
    }

    fun getModelDestination(): File {
        ensureModelsDir()
        return modelFile
    }
}
