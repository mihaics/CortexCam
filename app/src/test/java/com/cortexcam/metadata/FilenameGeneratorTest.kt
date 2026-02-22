package com.cortexcam.metadata

import org.junit.Assert.assertEquals
import org.junit.Test

class FilenameGeneratorTest {

    @Test
    fun `generates AI prefixed filename`() {
        val result = MetadataWriter.generateAiFilename("20260222_143052.jpg", "Beach", "GoldenRetriever")
        assertEquals("Beach_GoldenRetriever_20260222_143052.jpg", result)
    }

    @Test
    fun `skips if already prefixed`() {
        val result = MetadataWriter.generateAiFilename("Beach_GoldenRetriever_20260222_143052.jpg", "Beach", "GoldenRetriever")
        assertEquals("Beach_GoldenRetriever_20260222_143052.jpg", result)
    }

    @Test
    fun `sanitizes special characters in label`() {
        val result = MetadataWriter.generateAiFilename("photo.jpg", "Beach/Park", "Dog & Cat")
        assertEquals("BeachPark_DogCat_photo.jpg", result)
    }

    @Test
    fun `truncates long names`() {
        val longScene = "A".repeat(50)
        val longLabel = "B".repeat(50)
        val result = MetadataWriter.generateAiFilename("photo.jpg", longScene, longLabel)
        assert(result.length <= 255)
    }
}
