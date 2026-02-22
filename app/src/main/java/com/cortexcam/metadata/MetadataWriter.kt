package com.cortexcam.metadata

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import com.ashampoo.kim.Kim
import com.ashampoo.kim.model.MetadataUpdate
import com.cortexcam.ai.AiResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MetadataWriter(private val context: Context) {

    companion object {
        private const val TAG = "MetadataWriter"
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

    suspend fun writeAll(
        uri: Uri,
        result: AiResult,
        writeExif: Boolean = true,
        writeIptc: Boolean = true,
        writeFilename: Boolean = true
    ) = withContext(Dispatchers.IO) {
        Log.d(TAG, "Writing metadata to $uri")

        // IMPORTANT: Kim (IPTC/XMP) must run FIRST because it does a full-file rewrite.
        // ExifInterface runs SECOND because it does in-place EXIF edits on the Kim output.
        // Reversing this order causes Kim's rewrite to corrupt ExifInterface's EXIF structure.

        if (writeIptc) {
            try {
                writeXmpAndIptc(uri, result)
                Log.d(TAG, "XMP/IPTC written (title, description, keywords)")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to write XMP/IPTC", e)
                throw e
            }
        }

        if (writeExif) {
            try {
                writeExifUserComment(uri, result.toJson())
                Log.d(TAG, "EXIF UserComment written")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to write EXIF", e)
                throw e
            }
        }

        // Update MediaStore description (visible in Samsung Gallery details)
        try {
            updateMediaStoreDescription(uri, result)
            Log.d(TAG, "MediaStore description updated")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to update MediaStore description", e)
        }

        if (writeFilename) {
            try {
                renameWithAiPrefix(uri, result.scene, result.label)
                Log.d(TAG, "File renamed")
            } catch (e: Exception) {
                Log.w(TAG, "Failed to rename file", e)
            }
        }

        // Trigger MediaStore re-scan so galleries pick up changes
        triggerMediaScan(uri)
    }

    private fun writeExifUserComment(uri: Uri, jsonComment: String) {
        context.contentResolver.openFileDescriptor(uri, "rw")?.use { pfd ->
            val exif = ExifInterface(pfd.fileDescriptor)
            exif.setAttribute(ExifInterface.TAG_USER_COMMENT, jsonComment)
            exif.setAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION, jsonComment.take(200))
            exif.saveAttributes()
        }
    }

    private fun writeXmpAndIptc(uri: Uri, result: AiResult) {
        val originalBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Could not read file bytes from $uri")

        // Chain Kim.update calls: Keywords → Title → Description
        // Each call preserves all other metadata and only modifies its target field
        var bytes = Kim.update(
            bytes = originalBytes,
            update = MetadataUpdate.Keywords(result.toKeywords())
        )
        Log.d(TAG, "Kim: keywords written (${result.toKeywords().size} tags)")

        bytes = Kim.update(
            bytes = bytes,
            update = MetadataUpdate.Title(result.label)
        )
        Log.d(TAG, "Kim: XMP dc:title written = ${result.label}")

        val descriptionText = buildString {
            append(result.description)
            if (result.scene.isNotBlank()) append(" | Scene: ${result.scene}")
            if (result.mood.isNotBlank()) append(" | Mood: ${result.mood}")
        }
        bytes = Kim.update(
            bytes = bytes,
            update = MetadataUpdate.Description(descriptionText)
        )
        Log.d(TAG, "Kim: XMP dc:description written")

        context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
            out.write(bytes)
        } ?: throw IllegalStateException("Could not open output stream for $uri")
        Log.d(TAG, "Kim: file rewritten (${bytes.size} bytes)")
    }

    private fun updateMediaStoreDescription(uri: Uri, result: AiResult) {
        val description = buildString {
            append(result.label)
            if (result.scene.isNotBlank()) append(" | ${result.scene}")
            if (result.description.isNotBlank()) append(" | ${result.description}")
            val tags = result.toKeywords().joinToString(", ")
            if (tags.isNotBlank()) append(" | Tags: $tags")
        }
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DESCRIPTION, description)
        }
        context.contentResolver.update(uri, values, null, null)
    }

    private fun triggerMediaScan(uri: Uri) {
        // Resolve file path from content URI for MediaScanner
        val filePath = try {
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.Images.Media.DATA),
                null, null, null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) { null }

        if (filePath != null) {
            MediaScannerConnection.scanFile(context, arrayOf(filePath), null) { path, scannedUri ->
                Log.d(TAG, "Media scan complete: $path -> $scannedUri")
            }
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
}
