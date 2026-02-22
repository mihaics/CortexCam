package com.cortexcam.data

import android.content.Context
import android.net.Uri
import com.cortexcam.ai.AiResult
import com.cortexcam.metadata.MetadataWriter
import com.cortexcam.worker.PhotoSyncManager
import kotlinx.coroutines.flow.Flow

class PhotoRepository(private val context: Context) {

    private val db = CortexCamDatabase.getDatabase(context)
    private val dao = db.photoDao()
    private val mediaStore = MediaStoreRepository(context.contentResolver)
    private val syncManager = PhotoSyncManager(context)

    suspend fun resetStuckProcessing() = dao.resetStuckProcessing()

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
    fun getFailedCount(): Flow<Int> = dao.getFailedCount()
    fun getDiscoveredCount(): Flow<Int> = dao.getDiscoveredCount()

    suspend fun getPhotoById(id: Long): PhotoEntity? = dao.getById(id)

    fun getPhotoByIdFlow(id: Long): Flow<PhotoEntity?> = dao.getByIdFlow(id)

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
                dao.insert(entity)
            }
        }
    }

    suspend fun reanalyze(photoId: Long) {
        val photo = dao.getById(photoId) ?: return
        dao.update(photo.copy(status = PhotoStatus.PENDING, retryCount = 0))
        syncManager.enqueueBatchProcessing(longArrayOf(photoId))
    }

    suspend fun enqueueProcessingForPhotos(photoIds: List<Long>) {
        if (photoIds.isEmpty()) return
        dao.updateStatusForIds(photoIds, PhotoStatus.PENDING)
        syncManager.enqueueBatchProcessing(photoIds.toLongArray())
    }

    suspend fun enqueueCloudProcessing(photoIds: List<Long>) {
        if (photoIds.isEmpty()) return
        dao.updateStatusForIds(photoIds, PhotoStatus.PENDING)
        syncManager.enqueueBatchProcessing(photoIds.toLongArray(), useCloud = true)
    }

    suspend fun retryAllFailed() {
        val failed = dao.getFailedForRetry(maxRetries = 100, limit = 500)
        if (failed.isEmpty()) return
        val ids = failed.map { it.id }
        dao.updateStatusForIds(ids, PhotoStatus.PENDING)
        syncManager.enqueueBatchProcessing(ids.toLongArray())
    }

    suspend fun writeMetadataToFile(photoId: Long) {
        val photo = dao.getById(photoId) ?: return
        if (photo.status != PhotoStatus.DONE) return
        val aiResult = AiResult(
            label = photo.label ?: "",
            scene = photo.scene ?: "",
            mood = photo.mood ?: "",
            objects = photo.objects?.split(",")?.filter { it.isNotBlank() } ?: emptyList(),
            colors = photo.colors?.split(",")?.filter { it.isNotBlank() } ?: emptyList(),
            description = photo.description ?: ""
        )
        val uri = Uri.parse(photo.uri)
        val prefs = UserPreferences(context)
        val writer = MetadataWriter(context)
        writer.writeAll(uri, aiResult, prefs.writeExif, prefs.writeIptc, prefs.writeFilename)
    }

    suspend fun deleteAllData() {
        dao.deleteAll()
    }

    fun startBackfill(minDate: Long? = null) {
        syncManager.enqueueBackfill(minDate)
    }
}
