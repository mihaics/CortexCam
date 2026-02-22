package com.cortexcam.ui.detail

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cortexcam.data.PhotoRepository
import com.cortexcam.metadata.MetadataReader
import com.cortexcam.metadata.PhotoExifData
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class PhotoDetailViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = PhotoRepository(application)
    private val metadataReader = MetadataReader(application)
    private val _photoId = MutableStateFlow<Long?>(null)

    val photo = _photoId
        .flatMapLatest { id ->
            if (id != null) repository.getPhotoByIdFlow(id) else flowOf(null)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _exifData = MutableStateFlow<PhotoExifData?>(null)
    val exifData: StateFlow<PhotoExifData?> = _exifData.asStateFlow()

    fun loadPhoto(photoId: Long) {
        _photoId.value = photoId
        viewModelScope.launch {
            val photo = repository.getPhotoById(photoId) ?: return@launch
            _exifData.value = metadataReader.readExif(Uri.parse(photo.uri))
        }
    }

    fun reanalyze() {
        val id = photo.value?.id ?: return
        viewModelScope.launch { repository.reanalyze(id) }
    }

    fun analyzePhoto() {
        val id = photo.value?.id ?: return
        viewModelScope.launch { repository.enqueueProcessingForPhotos(listOf(id)) }
    }

    fun analyzeWithCloud() {
        val id = photo.value?.id ?: return
        viewModelScope.launch { repository.enqueueCloudProcessing(listOf(id)) }
    }

    private val _writeResult = MutableStateFlow<String?>(null)
    val writeResult: StateFlow<String?> = _writeResult

    fun writeMetadataToFile() {
        val id = photo.value?.id ?: return
        viewModelScope.launch {
            try {
                repository.writeMetadataToFile(id)
                _writeResult.value = "Metadata written to file"
            } catch (e: Exception) {
                _writeResult.value = "Write failed: ${e.message?.take(60)}"
            }
        }
    }

    fun clearWriteResult() {
        _writeResult.value = null
    }
}
