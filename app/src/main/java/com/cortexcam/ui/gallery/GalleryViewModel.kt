package com.cortexcam.ui.gallery

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cortexcam.data.PhotoEntity
import com.cortexcam.data.PhotoRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class GalleryFilters(
    val searchQuery: String = "",
    val scene: String? = null,
    val mood: String? = null,
    val minDate: Long? = null,
    val maxDate: Long? = null,
    val sortOrder: SortOrder = SortOrder.DATE_DESC
)

enum class SortOrder {
    DATE_DESC, DATE_ASC, SCENE_AZ, LABEL_AZ
}

@OptIn(ExperimentalCoroutinesApi::class)
class GalleryViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = PhotoRepository(application)

    private val _filters = MutableStateFlow(GalleryFilters())
    val filters: StateFlow<GalleryFilters> = _filters.asStateFlow()

    val photos: StateFlow<List<PhotoEntity>> = _filters
        .flatMapLatest { f ->
            when {
                f.searchQuery.isNotBlank() -> repository.search(f.searchQuery)
                f.scene != null || f.mood != null || f.minDate != null || f.maxDate != null ->
                    repository.filter(f.scene, f.mood, f.minDate, f.maxDate)
                else -> repository.getAllPhotos()
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val scenes: StateFlow<List<String>> = repository.getAllScenes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val moods: StateFlow<List<String>> = repository.getAllMoods()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totalCount: StateFlow<Int> = repository.getTotalCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val processedCount: StateFlow<Int> = repository.getProcessedCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedIds: StateFlow<Set<Long>> = _selectedIds.asStateFlow()

    private val _isSelectionMode = MutableStateFlow(false)
    val isSelectionMode: StateFlow<Boolean> = _isSelectionMode.asStateFlow()

    init {
        // Reset any photos stuck in PROCESSING from a killed worker
        viewModelScope.launch {
            repository.resetStuckProcessing()
        }
        // Initial scan: populate Room DB from existing MediaStore photos
        viewModelScope.launch {
            repository.handleNewMedia(null)
        }
        // Watch for future new photos
        viewModelScope.launch {
            repository.observeMediaChanges().collect { uri ->
                repository.handleNewMedia(uri)
            }
        }
    }

    fun toggleSelection(id: Long) {
        _selectedIds.value = _selectedIds.value.let {
            if (id in it) it - id else it + id
        }
        if (_selectedIds.value.isEmpty()) {
            _isSelectionMode.value = false
        }
    }

    fun enterSelectionMode(id: Long) {
        _isSelectionMode.value = true
        _selectedIds.value = setOf(id)
    }

    fun clearSelection() {
        _selectedIds.value = emptySet()
        _isSelectionMode.value = false
    }

    fun selectAll() {
        _selectedIds.value = photos.value.map { it.id }.toSet()
    }

    fun analyzeSelected() {
        val ids = _selectedIds.value.toList()
        clearSelection()
        viewModelScope.launch {
            repository.enqueueProcessingForPhotos(ids)
        }
    }

    fun analyzeSelectedWithCloud() {
        val ids = _selectedIds.value.toList()
        clearSelection()
        viewModelScope.launch {
            repository.enqueueCloudProcessing(ids)
        }
    }

    fun updateSearch(query: String) {
        _filters.value = _filters.value.copy(searchQuery = query)
    }

    fun updateSceneFilter(scene: String?) {
        _filters.value = _filters.value.copy(scene = scene)
    }

    fun updateMoodFilter(mood: String?) {
        _filters.value = _filters.value.copy(mood = mood)
    }

    fun updateDateRange(min: Long?, max: Long?) {
        _filters.value = _filters.value.copy(minDate = min, maxDate = max)
    }

    fun clearFilters() {
        _filters.value = GalleryFilters()
    }

    fun reanalyze(photoId: Long) {
        viewModelScope.launch { repository.reanalyze(photoId) }
    }
}
