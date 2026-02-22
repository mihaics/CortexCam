package com.cortexcam.data

import android.content.ContentResolver
import android.content.ContentUris
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext

class MediaStoreRepository(private val contentResolver: ContentResolver) {

    fun observeMediaChanges(): Flow<Uri?> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                trySend(uri)
            }
        }
        contentResolver.registerContentObserver(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            true,
            observer
        )
        awaitClose { contentResolver.unregisterContentObserver(observer) }
    }.conflate()

    suspend fun queryAllImages(minDateAdded: Long? = null): List<MediaImage> =
        withContext(Dispatchers.IO) {
            val images = mutableListOf<MediaImage>()
            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATE_ADDED,
                MediaStore.Images.Media.MIME_TYPE,
                MediaStore.Images.Media.SIZE
            )
            val selection = if (minDateAdded != null) {
                "${MediaStore.Images.Media.DATE_ADDED} >= ?"
            } else null
            val selectionArgs = if (minDateAdded != null) {
                arrayOf((minDateAdded / 1000).toString())
            } else null

            contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    images.add(
                        MediaImage(
                            id = id,
                            uri = ContentUris.withAppendedId(
                                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                                id
                            ),
                            displayName = cursor.getString(nameCol),
                            dateAdded = cursor.getLong(dateCol) * 1000,
                            mimeType = cursor.getString(mimeCol) ?: "image/jpeg",
                            size = cursor.getLong(sizeCol)
                        )
                    )
                }
            }
            images
        }

    suspend fun getImageById(mediaStoreId: Long): MediaImage? =
        withContext(Dispatchers.IO) {
            val uri = ContentUris.withAppendedId(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                mediaStoreId
            )
            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATE_ADDED,
                MediaStore.Images.Media.MIME_TYPE,
                MediaStore.Images.Media.SIZE
            )
            contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    MediaImage(
                        id = mediaStoreId,
                        uri = uri,
                        displayName = cursor.getString(
                            cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                        ),
                        dateAdded = cursor.getLong(
                            cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                        ) * 1000,
                        mimeType = cursor.getString(
                            cursor.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
                        ) ?: "image/jpeg",
                        size = cursor.getLong(
                            cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                        )
                    )
                } else null
            }
        }
}
