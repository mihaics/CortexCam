package com.cortexcam.ui.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.cortexcam.data.PhotoRepository
import com.cortexcam.data.UserPreferences
import kotlinx.coroutines.flow.Flow

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    val preferences = UserPreferences(application)
    private val repository = PhotoRepository(application)

    val totalCount: Flow<Int> = repository.getTotalCount()
    val processedCount: Flow<Int> = repository.getProcessedCount()
    val queueCount: Flow<Int> = repository.getQueueCount()

    fun startBackfill() {
        val minDate = when (preferences.backfillMode) {
            UserPreferences.BackfillMode.ALL -> null
            UserPreferences.BackfillMode.SINCE_DATE -> preferences.backfillMinDate
            UserPreferences.BackfillMode.NEW_ONLY -> System.currentTimeMillis()
        }
        repository.startBackfill(minDate)
        preferences.backfillCompleted = true
    }
}
