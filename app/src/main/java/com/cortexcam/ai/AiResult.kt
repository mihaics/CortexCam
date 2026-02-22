package com.cortexcam.ai

import org.json.JSONArray
import org.json.JSONObject

data class AiResult(
    val label: String,
    val scene: String,
    val mood: String,
    val objects: List<String>,
    val colors: List<String>,
    val description: String
) {
    fun toJson(): String = JSONObject().apply {
        put("label", label)
        put("scene", scene)
        put("mood", mood)
        put("objects", JSONArray(objects))
        put("colors", JSONArray(colors))
        put("description", description)
    }.toString()

    fun toKeywords(): Set<String> = buildSet {
        add(label)
        add(scene)
        add(mood)
        addAll(objects)
    }

    companion object {
        fun fromJson(json: String): AiResult {
            val obj = JSONObject(json)
            return AiResult(
                label = obj.optString("label", "Unknown"),
                scene = obj.optString("scene", "Unknown"),
                mood = obj.optString("mood", "Unknown"),
                objects = obj.optJSONArray("objects")?.let { arr ->
                    (0 until arr.length()).map { arr.getString(it) }
                } ?: emptyList(),
                colors = obj.optJSONArray("colors")?.let { arr ->
                    (0 until arr.length()).map { arr.getString(it) }
                } ?: emptyList(),
                description = obj.optString("description", "")
            )
        }
    }
}
