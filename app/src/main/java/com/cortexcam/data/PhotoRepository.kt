package com.cortexcam.data

import android.content.Context
import android.net.Uri
import com.cortexcam.worker.PhotoSyncManager
import kotlinx.coroutines.flow.Flow

class PhotoRepository(private val context: Context) {

    private val db = CortexCamDatabase.getDatabase(context)
    private val dao = db.photoDao()
    private val mediaStore = MediaStoreRepository(context.contentResolver)
    private val syncManager = PhotoSyncManager(context)

    fun observeMediaChanges(): Flow<Uri?> = mediaStore.observeMediaChanges()

    fun getAllPhotos(): Flow<List<PhotoEntity>> = dao.getAllPhotos()

    fun search(query: String): Flow<List<PhotoEntity>> = dao.search(query)

    fun filter(
        scene: String? = null,
        mood: String? = null,
        minDate: Long? = null,
        maxDate: Long? = null
    ): Flow<List<PhotoEntity>> = dao.filter(scene, mood, minDate, maxDate)

    fun getAllScenes(): Flow<List<String>> = dao.getAllScenes()
    fun getAllMoods(): Flow<List<String>> = dao.getAllMoods()
    fun getTotalCount(): Flow<Int> = dao.getTotalCount()
    fun getProcessedCount(): Flow<Int> = dao.getProcessedCount()
    fun getQueueCount(): Flow<Int> = dao.getQueueCount()

    suspend fun getPhotoById(id: Long): PhotoEntity? = dao.getById(id)

    suspend fun handleNewMedia(changeUri: Uri?) {
        val images = mediaStore.queryAllImages()
        for (image in images) {
            if (!dao.existsByMediaStoreId(image.id)) {
                val entity = PhotoEntity(
                    mediaStoreId = image.id,
                    uri = image.uri.toString(),
                    displayName = image.displayName,
                    dateTaken = image.dateAdded
                )
                val id = dao.insert(entity)
                if (id > 0) {
                    syncManager.enqueueProcessing(id)
                }
            }
        }
    }

    suspend fun reanalyze(photoId: Long) {
        val photo = dao.getById(photoId) ?: return
        dao.update(photo.copy(status = PhotoStatus.PENDING, retryCount = 0))
        syncManager.enqueueProcessing(photoId)
    }

    fun startBackfill(minDate: Long? = null) {
        syncManager.enqueueBackfill(minDate)
    }
}
