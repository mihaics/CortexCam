package com.cortexcam.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class AiResultTest {

    @Test
    fun `fromJson parses valid JSON correctly`() {
        val json = """
            {
                "label": "Golden Retriever",
                "scene": "Beach",
                "mood": "Happy",
                "objects": ["dog", "ball", "sand"],
                "colors": ["golden", "blue"],
                "description": "A dog on a beach."
            }
        """.trimIndent()
        val result = AiResult.fromJson(json)
        assertEquals("Golden Retriever", result.label)
        assertEquals("Beach", result.scene)
        assertEquals("Happy", result.mood)
        assertEquals(listOf("dog", "ball", "sand"), result.objects)
        assertEquals(listOf("golden", "blue"), result.colors)
        assertEquals("A dog on a beach.", result.description)
    }

    @Test
    fun `fromJson handles missing fields with defaults`() {
        val result = AiResult.fromJson("{}")
        assertEquals("Unknown", result.label)
        assertEquals("Unknown", result.scene)
        assertEquals(emptyList<String>(), result.objects)
    }

    @Test
    fun `toJson round-trips correctly`() {
        val original = AiResult("Cat", "Indoor", "Calm", listOf("cat"), listOf("gray"), "A cat.")
        val roundTripped = AiResult.fromJson(original.toJson())
        assertEquals(original, roundTripped)
    }

    @Test
    fun `toKeywords includes label scene mood and objects`() {
        val result = AiResult("Dog", "Park", "Playful", listOf("ball", "grass"), listOf("green"), "A dog.")
        val keywords = result.toKeywords()
        assertEquals(setOf("Dog", "Park", "Playful", "ball", "grass"), keywords)
    }
}
