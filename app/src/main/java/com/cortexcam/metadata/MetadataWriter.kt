package com.cortexcam.metadata

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.ashampoo.kim.Kim
import com.ashampoo.kim.model.MetadataUpdate
import com.cortexcam.ai.AiResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MetadataWriter(private val context: Context) {

    suspend fun writeAll(
        uri: Uri,
        result: AiResult,
        writeExif: Boolean = true,
        writeIptc: Boolean = true,
        writeFilename: Boolean = true
    ) = withContext(Dispatchers.IO) {
        if (writeExif) writeExifUserComment(uri, result.toJson())
        if (writeIptc) writeIptcKeywords(uri, result.toKeywords())
        if (writeFilename) renameWithAiPrefix(uri, result.scene, result.label)
    }

    private fun writeExifUserComment(uri: Uri, jsonComment: String) {
        context.contentResolver.openFileDescriptor(uri, "rw")?.use { pfd ->
            val exif = ExifInterface(pfd.fileDescriptor)
            exif.setAttribute(ExifInterface.TAG_USER_COMMENT, jsonComment)
            exif.saveAttributes()
        }
    }

    private fun writeIptcKeywords(uri: Uri, keywords: Set<String>) {
        val originalBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return
        val updatedBytes = Kim.update(
            bytes = originalBytes,
            update = MetadataUpdate.Keywords(keywords)
        )
        context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
            out.write(updatedBytes)
        }
    }

    private fun renameWithAiPrefix(uri: Uri, scene: String, label: String) {
        val cursor = context.contentResolver.query(
            uri,
            arrayOf(MediaStore.Images.Media.DISPLAY_NAME),
            null, null, null
        ) ?: return
        val currentName = cursor.use {
            if (it.moveToFirst()) it.getString(0) else return
        }
        val newName = generateAiFilename(currentName, scene, label)
        if (newName == currentName) return
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, newName)
        }
        context.contentResolver.update(uri, values, null, null)
    }

    companion object {
        private val SANITIZE_REGEX = Regex("[^a-zA-Z0-9_]")

        fun generateAiFilename(currentName: String, scene: String, label: String): String {
            val sanitizedScene = scene.replace(SANITIZE_REGEX, "")
            val sanitizedLabel = label.replace(SANITIZE_REGEX, "")
            val prefix = "${sanitizedScene}_${sanitizedLabel}_"
            if (currentName.startsWith(prefix)) return currentName
            val newName = "$prefix$currentName"
            return if (newName.length > 255) {
                val ext = currentName.substringAfterLast('.', "")
                val maxBase = 255 - ext.length - 1
                newName.take(maxBase) + "." + ext
            } else {
                newName
            }
        }
    }
}
