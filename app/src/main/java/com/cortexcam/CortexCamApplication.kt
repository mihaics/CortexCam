package com.cortexcam

import android.app.Application
import androidx.work.WorkManager

class CortexCamApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Cancel all legacy per-photo processing jobs from previous versions
        WorkManager.getInstance(this).cancelAllWorkByTag("photo_processing")
    }
}
