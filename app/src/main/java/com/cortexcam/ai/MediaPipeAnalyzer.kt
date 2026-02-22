package com.cortexcam.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import java.io.ByteArrayOutputStream

class MediaPipeAnalyzer(private val modelPath: String) : AutoCloseable {

    companion object {
        private const val TAG = "MediaPipeAnalyzer"
        private const val MAX_DIMENSION = 512
        private const val ANALYSIS_PROMPT = """Analyze this photo and return ONLY a compact single-line JSON object (no newlines, no markdown).
Example for a photo of a golden retriever on a beach: {"label":"Golden Retriever","scene":"Beach Sunset","mood":"Joyful","objects":["dog","sand","waves","sky"],"colors":["golden","blue","orange"],"description":"A golden retriever playing on a sandy beach at sunset."}
Now analyze the given photo. Max 5 objects, 3 colors. Description under 15 words."""

        fun isAvailable(context: Context): Boolean {
            val manager = ModelManager(context)
            return manager.isModelAvailable() && manager.hasEnoughRam()
        }
    }

    private var engine: Engine? = null

    fun initialize(context: Context) {
        val cacheDir = context.cacheDir.absolutePath
        val engineConfig = EngineConfig(
            modelPath = modelPath,
            backend = Backend.GPU,
            visionBackend = Backend.GPU,
            maxNumTokens = 512,
            cacheDir = cacheDir,
        )
        val eng = Engine(engineConfig)
        Log.d(TAG, "Initializing LiteRT-LM engine (GPU backend)...")
        eng.initialize()
        Log.d(TAG, "Engine initialized")
        engine = eng
    }

    suspend fun analyze(context: Context, bitmap: Bitmap): AiResult {
        if (engine == null) initialize(context)

        val scaled = scaleBitmap(bitmap, MAX_DIMENSION)
        Log.d(TAG, "Image scaled to ${scaled.width}x${scaled.height} (from ${bitmap.width}x${bitmap.height})")

        val conversationConfig = ConversationConfig(
            samplerConfig = SamplerConfig(
                topK = 10,
                topP = 0.9,
                temperature = 0.2,
            ),
        )

        val conversation = engine!!.createConversation(conversationConfig)
        try {
            val imageBytes = bitmapToPngBytes(scaled)
            val contents = Contents.of(
                Content.ImageBytes(imageBytes),
                Content.Text(ANALYSIS_PROMPT),
            )

            Log.d(TAG, "Sending image + prompt to model...")
            val response = conversation.sendMessage(contents)
            val responseText = response.toString()
            Log.d(TAG, "Raw response: $responseText")

            val jsonText = extractJson(responseText)
            return AiResult.fromJson(jsonText)
        } finally {
            conversation.close()
        }
    }

    override fun close() {
        engine?.close()
        engine = null
    }

    private fun bitmapToPngBytes(bitmap: Bitmap): ByteArray {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        return stream.toByteArray()
    }

    private fun scaleBitmap(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val scale = maxDim.toFloat() / maxOf(w, h)
        return Bitmap.createScaledBitmap(bitmap, (w * scale).toInt(), (h * scale).toInt(), true)
    }

    private fun extractJson(text: String): String {
        val cleaned = text
            .replace(Regex("```json\\s*"), "")
            .replace(Regex("```\\s*"), "")
            .replace(Regex("<end_of_turn>"), "")
            .trim()
        val start = cleaned.indexOf('{')
        if (start < 0) return cleaned
        val end = cleaned.lastIndexOf('}')
        if (end > start) return cleaned.substring(start, end + 1)

        var json = cleaned.substring(start)
        json = json.replace(Regex(",\\s*\"[^\"]*$"), "")
        json = json.replace(Regex(",\\s*\"[^\"]*\"\\s*:\\s*\"[^\"]*$"), "")
        json = json.replace(Regex(",\\s*\"[^\"]*\"\\s*:\\s*\\[[^]]*$"), "")
        val openBrackets = json.count { it == '[' } - json.count { it == ']' }
        val openBraces = json.count { it == '{' } - json.count { it == '}' }
        repeat(openBrackets) { json += "]" }
        repeat(openBraces) { json += "}" }
        return json
    }
}
