package com.cortexcam.ai

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

class GeminiCloudAnalyzer(private val apiKey: String) {

    companion object {
        private const val TAG = "GeminiCloudAnalyzer"
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
        private const val MODEL = "gemini-2.5-flash-lite"
        private const val ANALYSIS_PROMPT = """Analyze this photo. Return ONLY a valid JSON object with exactly these fields:
- "label": primary subject (string, 1-3 words)
- "scene": scene type (string, 1-2 words)
- "mood": emotional tone (string, 1 word)
- "objects": detected objects (string array, max 10 items)
- "colors": dominant colors (string array, max 5 items)
- "description": one-sentence description (string)
Do not include any text outside the JSON object."""
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun analyze(bitmap: Bitmap): AiResult = withContext(Dispatchers.IO) {
        val base64Image = bitmapToBase64(bitmap)

        val requestBody = JSONObject().apply {
            put("contents", JSONArray().put(
                JSONObject().put("parts", JSONArray().apply {
                    put(JSONObject().put("text", ANALYSIS_PROMPT))
                    put(JSONObject().put("inline_data", JSONObject().apply {
                        put("mime_type", "image/jpeg")
                        put("data", base64Image)
                    }))
                })
            ))
            put("generationConfig", JSONObject().apply {
                put("temperature", 0.2)
                put("maxOutputTokens", 256)
            })
        }

        val url = "$BASE_URL/$MODEL:generateContent?key=$apiKey"
        val request = Request.Builder()
            .url(url)
            .post(requestBody.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val response = client.newCall(request).execute()
        val responseBody = response.body?.string() ?: throw Exception("Empty response")

        if (!response.isSuccessful) {
            Log.e(TAG, "API error ${response.code}: $responseBody")
            throw Exception("Gemini API error ${response.code}: ${parseErrorMessage(responseBody)}")
        }

        val json = JSONObject(responseBody)
        val text = json
            .getJSONArray("candidates")
            .getJSONObject(0)
            .getJSONObject("content")
            .getJSONArray("parts")
            .getJSONObject(0)
            .getString("text")
            .trim()

        val jsonText = extractJson(text)
        AiResult.fromJson(jsonText)
    }

    /**
     * Returns null if the API is reachable, or an error description if not.
     */
    suspend fun checkAvailability(): String? = withContext(Dispatchers.IO) {
        try {
            // Use models.get metadata endpoint — doesn't count against generation quota
            val url = "$BASE_URL/$MODEL?key=$apiKey"
            val request = Request.Builder()
                .url(url)
                .get()
                .build()

            val response = client.newCall(request).execute()
            if (response.isSuccessful) {
                response.body?.close()
                null
            } else {
                val body = response.body?.string()
                val msg = parseErrorMessage(body ?: "")
                Log.e(TAG, "Availability check HTTP ${response.code}: $msg")
                "HTTP ${response.code}: $msg"
            }
        } catch (e: Exception) {
            Log.e(TAG, "Availability check failed", e)
            e.message ?: "Unknown network error"
        }
    }

    private fun bitmapToBase64(bitmap: Bitmap): String {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, stream)
        return Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
    }

    private fun extractJson(text: String): String {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        return if (start >= 0 && end > start) text.substring(start, end + 1) else text
    }

    private fun parseErrorMessage(body: String): String {
        return try {
            JSONObject(body).getJSONObject("error").getString("message")
        } catch (_: Exception) {
            body.take(100)
        }
    }
}
