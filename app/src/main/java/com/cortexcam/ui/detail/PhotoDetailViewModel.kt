package com.cortexcam.ui.detail

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cortexcam.data.PhotoEntity
import com.cortexcam.data.PhotoRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class PhotoDetailViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = PhotoRepository(application)
    private val _photo = MutableStateFlow<PhotoEntity?>(null)
    val photo: StateFlow<PhotoEntity?> = _photo.asStateFlow()

    fun loadPhoto(photoId: Long) {
        viewModelScope.launch {
            _photo.value = repository.getPhotoById(photoId)
        }
    }

    fun reanalyze() {
        val id = _photo.value?.id ?: return
        viewModelScope.launch {
            repository.reanalyze(id)
            _photo.value = repository.getPhotoById(id)
        }
    }
}
