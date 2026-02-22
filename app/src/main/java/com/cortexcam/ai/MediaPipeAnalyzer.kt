package com.cortexcam.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.google.mediapipe.tasks.genai.llminference.LlmInferenceSession
import com.google.mediapipe.tasks.genai.llminference.GraphOptions

class MediaPipeAnalyzer(private val modelPath: String) {

    companion object {
        private const val TAG = "MediaPipeAnalyzer"
        private const val ANALYSIS_PROMPT = """Analyze this photo. Return ONLY a valid JSON object with exactly these fields:
- "label": primary subject (string, 1-3 words)
- "scene": scene type (string, 1-2 words)
- "mood": emotional tone (string, 1 word)
- "objects": detected objects (string array, max 10 items)
- "colors": dominant colors (string array, max 5 items)
- "description": one-sentence description (string)
Do not include any text outside the JSON object."""

        fun isAvailable(context: Context): Boolean {
            val manager = ModelManager(context)
            return manager.isModelAvailable() && manager.hasEnoughRam()
        }
    }

    suspend fun analyze(context: Context, bitmap: Bitmap): AiResult {
        val options = LlmInference.LlmInferenceOptions.builder()
            .setModelPath(modelPath)
            .setMaxTokens(512)
            .setMaxTopK(64)
            .build()

        LlmInference.createFromOptions(context, options).use { engine ->
            val sessionOptions = LlmInferenceSession.LlmInferenceSessionOptions.builder()
                .setTopK(10)
                .setTemperature(0.2f)
                .setGraphOptions(
                    GraphOptions.builder()
                        .setEnableVisionModality(true)
                        .build()
                )
                .build()

            LlmInferenceSession.createFromOptions(engine, sessionOptions).use { session ->
                val mpImage = BitmapImageBuilder(bitmap).build()
                session.addImage(mpImage)
                session.addQueryChunk(ANALYSIS_PROMPT)

                val response = session.generateResponse()
                Log.d(TAG, "Raw response: $response")

                val jsonText = extractJson(response)
                return AiResult.fromJson(jsonText)
            }
        }
    }

    private fun extractJson(text: String): String {
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        return if (start >= 0 && end > start) text.substring(start, end + 1) else text
    }
}
