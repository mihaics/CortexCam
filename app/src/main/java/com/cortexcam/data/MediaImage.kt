package com.cortexcam.data

import android.net.Uri

data class MediaImage(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val dateAdded: Long,
    val mimeType: String,
    val size: Long
)
