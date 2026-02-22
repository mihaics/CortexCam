package com.cortexcam.ai

import android.graphics.Bitmap
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.imagedescription.ImageDescription
import com.google.mlkit.genai.imagedescription.ImageDescriberOptions
import com.google.mlkit.genai.imagedescription.ImageDescriptionRequest
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.ImagePart
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import androidx.concurrent.futures.await

class AiAnalyzer(private val contextProvider: () -> android.content.Context) {

    private val generativeModel: GenerativeModel by lazy { Generation.getClient() }

    companion object {
        private const val ANALYSIS_PROMPT = """Analyze this photo. Return ONLY a valid JSON object with exactly these fields:
- "label": primary subject (string, 1-3 words)
- "scene": scene type (string, 1-2 words)
- "mood": emotional tone (string, 1 word)
- "objects": detected objects (string array, max 10 items)
- "colors": dominant colors (string array, max 5 items)
- "description": one-sentence description (string)
Do not include any text outside the JSON object."""
    }

    suspend fun checkAvailability(): @FeatureStatus Int {
        return generativeModel.checkStatus()
    }

    suspend fun downloadModelIfNeeded() {
        val status = generativeModel.checkStatus()
        if (status == FeatureStatus.DOWNLOADABLE) {
            generativeModel.download().collect { /* wait for completion */ }
        }
    }

    suspend fun analyze(bitmap: Bitmap): AiResult {
        val response = generativeModel.generateContent(
            generateContentRequest(ImagePart(bitmap), TextPart(ANALYSIS_PROMPT)) {
                temperature = 0.2f
                topK = 10
                candidateCount = 1
                maxOutputTokens = 256
            }
        )
        val text = response.candidates[0].text.trim()
        val jsonText = extractJson(text)
        return AiResult.fromJson(jsonText)
    }

    suspend fun describeFallback(bitmap: Bitmap): String {
        val context = contextProvider()
        val options = ImageDescriberOptions.builder(context).build()
        val describer = ImageDescription.getClient(options)
        return try {
            val status = describer.checkFeatureStatus().await()
            if (status != FeatureStatus.AVAILABLE) {
                throw IllegalStateException("Image description not available (status=$status)")
            }
            val request = ImageDescriptionRequest.builder(bitmap).build()
            val result = describer.runInference(request).await()
            result.description
        } finally {
            describer.close()
        }
    }

    fun close() {
        generativeModel.close()
    }

    private fun extractJson(text: String): String {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        return if (start >= 0 && end > start) text.substring(start, end + 1) else text
    }
}
