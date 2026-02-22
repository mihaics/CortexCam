package com.cortexcam.ui.detail

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cortexcam.data.PhotoEntity
import com.cortexcam.data.PhotoRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class PhotoDetailViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = PhotoRepository(application)
    private val _photoId = MutableStateFlow<Long?>(null)

    val photo: StateFlow<PhotoEntity?> = _photoId
        .flatMapLatest { id ->
            if (id != null) repository.getPhotoByIdFlow(id) else flowOf(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun loadPhoto(photoId: Long) {
        _photoId.value = photoId
    }

    fun reanalyze() {
        val id = photo.value?.id ?: return
        viewModelScope.launch {
            repository.reanalyze(id)
        }
    }

    fun analyzePhoto() {
        val id = photo.value?.id ?: return
        viewModelScope.launch {
            repository.enqueueProcessingForPhotos(listOf(id))
        }
    }

    fun analyzeWithCloud() {
        val id = photo.value?.id ?: return
        viewModelScope.launch {
            repository.enqueueCloudProcessing(listOf(id))
        }
    }
}
