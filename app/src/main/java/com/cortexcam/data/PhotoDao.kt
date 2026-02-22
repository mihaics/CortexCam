package com.cortexcam.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PhotoDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(photo: PhotoEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(photos: List<PhotoEntity>): List<Long>

    @Update
    suspend fun update(photo: PhotoEntity)

    @Query("SELECT * FROM photos ORDER BY dateTaken DESC")
    fun getAllPhotos(): Flow<List<PhotoEntity>>

    @Query("SELECT * FROM photos WHERE id = :id")
    suspend fun getById(id: Long): PhotoEntity?

    @Query("SELECT * FROM photos WHERE id = :id")
    fun getByIdFlow(id: Long): Flow<PhotoEntity?>

    @Query("SELECT * FROM photos WHERE mediaStoreId = :mediaStoreId")
    suspend fun getByMediaStoreId(mediaStoreId: Long): PhotoEntity?

    @Query("SELECT * FROM photos WHERE status = :status ORDER BY dateTaken DESC")
    fun getByStatus(status: PhotoStatus): Flow<List<PhotoEntity>>

    @Query("SELECT * FROM photos WHERE status = :status AND retryCount < :maxRetries ORDER BY dateTaken ASC LIMIT :limit")
    suspend fun getPendingBatch(
        status: PhotoStatus = PhotoStatus.PENDING,
        maxRetries: Int = 3,
        limit: Int = 20
    ): List<PhotoEntity>

    @Query("SELECT * FROM photos WHERE status = 'FAILED' AND retryCount < :maxRetries ORDER BY dateTaken ASC LIMIT :limit")
    suspend fun getFailedForRetry(maxRetries: Int = 3, limit: Int = 20): List<PhotoEntity>

    @Query("SELECT * FROM photos WHERE (label LIKE '%' || :query || '%' OR scene LIKE '%' || :query || '%' OR mood LIKE '%' || :query || '%' OR objects LIKE '%' || :query || '%' OR description LIKE '%' || :query || '%') ORDER BY dateTaken DESC")
    fun search(query: String): Flow<List<PhotoEntity>>

    @Query("SELECT * FROM photos WHERE (:scene IS NULL OR scene = :scene) AND (:mood IS NULL OR mood = :mood) AND (:minDate IS NULL OR dateTaken >= :minDate) AND (:maxDate IS NULL OR dateTaken <= :maxDate) ORDER BY dateTaken DESC")
    fun filter(scene: String? = null, mood: String? = null, minDate: Long? = null, maxDate: Long? = null): Flow<List<PhotoEntity>>

    @Query("SELECT DISTINCT scene FROM photos WHERE scene IS NOT NULL ORDER BY scene")
    fun getAllScenes(): Flow<List<String>>

    @Query("SELECT DISTINCT mood FROM photos WHERE mood IS NOT NULL ORDER BY mood")
    fun getAllMoods(): Flow<List<String>>

    @Query("SELECT COUNT(*) FROM photos")
    fun getTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM photos WHERE status = 'DONE'")
    fun getProcessedCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM photos WHERE status = 'PENDING' OR status = 'PROCESSING'")
    fun getQueueCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM photos WHERE status = 'FAILED'")
    fun getFailedCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM photos WHERE status = 'DISCOVERED'")
    fun getDiscoveredCount(): Flow<Int>

    @Query("UPDATE photos SET status = :status, retryCount = 0 WHERE id IN (:ids)")
    suspend fun updateStatusForIds(ids: List<Long>, status: PhotoStatus)

    @Query("UPDATE photos SET status = 'PENDING' WHERE status = 'PROCESSING'")
    suspend fun resetStuckProcessing(): Int

    @Query("SELECT EXISTS(SELECT 1 FROM photos WHERE mediaStoreId = :mediaStoreId)")
    suspend fun existsByMediaStoreId(mediaStoreId: Long): Boolean

    @Query("DELETE FROM photos")
    suspend fun deleteAll()
}
