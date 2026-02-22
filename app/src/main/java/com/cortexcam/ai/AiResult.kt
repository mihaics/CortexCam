package com.cortexcam.ai

import org.json.JSONObject

/**
 * Holds the result of an AI analysis pass on a photo.
 * This is a minimal data class; the full AI Analyzer (Task 5) will flesh it out.
 */
data class AiResult(
    val scene: String,
    val label: String,
    val confidence: Float = 0f
) {
    /** Serialise the result as a compact JSON string suitable for EXIF UserComment. */
    fun toJson(): String = JSONObject().apply {
        put("scene", scene)
        put("label", label)
        put("confidence", confidence)
    }.toString()

    /** Flatten the result into a set of IPTC-compatible keywords. */
    fun toKeywords(): Set<String> = buildSet {
        if (scene.isNotBlank()) add(scene)
        if (label.isNotBlank()) add(label)
    }
}
