package com.cortexcam.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "photos",
    indices = [
        Index(value = ["mediaStoreId"], unique = true),
        Index(value = ["status"]),
        Index(value = ["scene"]),
        Index(value = ["label"]),
        Index(value = ["mood"]),
        Index(value = ["dateTaken"])
    ]
)
data class PhotoEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val mediaStoreId: Long,
    val uri: String,
    val displayName: String,
    val dateTaken: Long,
    val label: String? = null,
    val scene: String? = null,
    val mood: String? = null,
    val objects: String? = null,
    val colors: String? = null,
    val description: String? = null,
    val status: PhotoStatus = PhotoStatus.DISCOVERED,
    val retryCount: Int = 0,
    val processedAt: Long? = null,
    val rawAiResponse: String? = null
)
