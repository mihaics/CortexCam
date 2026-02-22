package com.cortexcam.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhotoEntityTest {

    @Test
    fun `new photo entity has correct defaults`() {
        val photo = PhotoEntity(
            mediaStoreId = 42,
            uri = "content://media/external/images/media/42",
            displayName = "photo.jpg",
            dateTaken = 1708617600000
        )
        assertEquals(PhotoStatus.PENDING, photo.status)
        assertEquals(0, photo.retryCount)
        assertNull(photo.label)
        assertNull(photo.scene)
        assertNull(photo.processedAt)
    }
}
