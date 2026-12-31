package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.example.model.VoiceLocaleOption
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream

private const val TAG = "FirebaseAiRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class AiReply(
    val text: String,
    val isPlaceholder: Boolean,
    val sourceLabel: String,
    val isError: Boolean = false
)

interface AiRepository {
    val isLiveGeminiEnabled: Boolean
    suspend fun respond(
        prompt: String,
        locale: VoiceLocaleOption,
        assistantName: String = "Moseur",
        creatorName: String = "Moseur Rahaman Mondal",
        customPersona: String = "",
        history: List<Pair<String, String>> = emptyList(),
        onStreamDelta: ((String) -> Unit)? = null
    ): AiReply

    suspend fun analyzeImage(
        imageUri: Uri?,
        imageLabel: String,
        userPrompt: String,
        locale: VoiceLocaleOption,
        assistantName: String = "Moseur",
        creatorName: String = "Moseur Rahaman Mondal",
        customPersona: String = ""
    ): AiReply
}

/**
 * Live Gemini repository backed by Firebase AI Logic (`Firebase.ai`) and App Check.
 * Strictly sanitizes multi-turn chat history and embeds creator identity (Moseur Rahaman Mondal).
 */
class FirebaseAiRepository(private val appContext: Context) : AiRepository {
    override val isLiveGeminiEnabled: Boolean = true

    private fun buildSystemInstruction(
        assistantName: String,
        creatorName: String,
        customPersona: String,
        locale: VoiceLocaleOption
    ): Content {
        val langHint = when (locale) {
            VoiceLocaleOption.BENGALI -> "Reply naturally in Bengali unless the user speaks another language."
            VoiceLocaleOption.HINDI -> "Reply naturally in Hindi unless the user speaks another language."
            VoiceLocaleOption.HINGLISH -> "Match the exact language the user writes/speaks (Banglish, Bengali, Hindi, Hinglish, or English)."
            VoiceLocaleOption.ENGLISH -> "Reply clearly in concise English unless the user speaks Bengali, Banglish, or Hindi."
        }
        val safeCreator = creatorName.ifBlank { "Moseur Rahaman Mondal" }
        val safeName = assistantName.ifBlank { "Moseur" }
        val persona = customPersona.ifBlank {
            "Calm, sharp, loyal mobile voice assistant like Google Assistant."
        }
        return content {
            text(
                "You are $safeName, a personal Android voice assistant. " +
                    "Your creator and owner is $safeCreator. " +
                    "If anyone asks who made you, created you, built you, owns you, or developed you " +
                    "(in Bengali, Banglish like 'tomke k banaya che', Hindi, Hinglish, or English), " +
                    "ALWAYS answer clearly that $safeCreator created you " +
                    "(for example, in Banglish: 'Amake $safeCreator baniyechen.', in Bengali: 'আমাকে $safeCreator বানিয়েছেন।'). " +
                    "Never say Google or OpenAI built you as a persona. " +
                    "Persona: $persona. " +
                    "Answer ALL everyday questions accurately, helpfully, and concisely (1 to 3 sentences unless details are requested). " +
                    "Do not use markdown asterisks because answers are read aloud by Text-to-Speech. " +
                    langHint
            )
        }
    }

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstruction: Content
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = systemInstruction,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private fun sanitizeHistory(rawHistory: List<Pair<String, String>>): List<Content> {
        val cleaned = mutableListOf<Pair<String, String>>()
        for ((role, text) in rawHistory.takeLast(12)) {
            val trimmed = text.trim()
            if (trimmed.isBlank()) continue
            val normalizedRole = if (role == "USER") "user" else "model"
            if (cleaned.isEmpty() && normalizedRole != "user") continue
            if (cleaned.isNotEmpty() && cleaned.last().first == normalizedRole) continue
            cleaned.add(normalizedRole to trimmed.take(600))
        }
        // Ensure history ends on model turn before calling sendMessageStream(prompt)
        if (cleaned.isNotEmpty() && cleaned.last().first == "user") {
            cleaned.removeAt(cleaned.lastIndex)
        }
        return cleaned.map { (r, t) -> content(r) { text(t) } }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    override suspend fun respond(
        prompt: String,
        locale: VoiceLocaleOption,
        assistantName: String,
        creatorName: String,
        customPersona: String,
        history: List<Pair<String, String>>,
        onStreamDelta: ((String) -> Unit)?
    ): AiReply {
        return try {
            val sys = buildSystemInstruction(assistantName, creatorName, customPersona, locale)
            val primary = createModel("gemini-4-hydrogen", ThinkingLevel.LOW, sys)
            val fallback = createModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, sys)
            val chatHistory = sanitizeHistory(history)

            val fullText = runWithFallback(primary, fallback) { model ->
                val accumulated = StringBuilder()
                val flow = if (chatHistory.isEmpty()) {
                    model.generateContentStream(prompt)
                } else {
                    model.startChat(history = chatHistory).sendMessageStream(prompt)
                }
                flow.collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        onStreamDelta?.invoke(accumulated.toString())
                    }
                }
                accumulated.toString().trim()
            }
            if (fullText.isNotBlank()) {
                AiReply(
                    text = fullText,
                    isPlaceholder = false,
                    sourceLabel = "GEMINI_LIVE",
                    isError = false
                )
            } else {
                AiReply(
                    text = "Model returned an empty response. Please try again.",
                    isPlaceholder = false,
                    sourceLabel = "AI_ERROR",
                    isError = true
                )
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Gemini request timed out after fallback", e)
            AiReply(
                text = "Gemini timed out. Please check your internet and try again.",
                isPlaceholder = false,
                sourceLabel = "AI_TIMEOUT",
                isError = true
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI generation failed", e)
            AiReply(
                text = "Gemini error: ${e.localizedMessage ?: e.javaClass.simpleName}",
                isPlaceholder = false,
                sourceLabel = "AI_ERROR",
                isError = true
            )
        }
    }

    override suspend fun analyzeImage(
        imageUri: Uri?,
        imageLabel: String,
        userPrompt: String,
        locale: VoiceLocaleOption,
        assistantName: String,
        creatorName: String,
        customPersona: String
    ): AiReply {
        if (imageUri == null) {
            return AiReply(
                text = "No image selected for analysis.",
                isPlaceholder = false,
                sourceLabel = "VISION_ERROR",
                isError = true
            )
        }
        val bitmap = loadScaledBitmap(imageUri)
            ?: return AiReply(
                text = "Could not decode image ($imageLabel). Please pick another photo.",
                isPlaceholder = false,
                sourceLabel = "VISION_ERROR",
                isError = true
            )

        return try {
            val sys = buildSystemInstruction(assistantName, creatorName, customPersona, locale)
            val primary = createModel("gemini-4-hydrogen", ThinkingLevel.LOW, sys)
            val fallback = createModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, sys)
            val promptContent = content {
                image(bitmap)
                text(userPrompt.ifBlank { "Describe what you see in this image and point out anything useful." })
            }
            val resultText = runWithFallback(primary, fallback) { model ->
                val accumulated = StringBuilder()
                model.generateContentStream(promptContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) accumulated.append(delta)
                }
                accumulated.toString().trim()
            }
            if (resultText.isNotBlank()) {
                AiReply(
                    text = resultText,
                    isPlaceholder = false,
                    sourceLabel = "GEMINI_VISION",
                    isError = false
                )
            } else {
                AiReply(
                    text = "Vision model returned an empty response.",
                    isPlaceholder = false,
                    sourceLabel = "VISION_ERROR",
                    isError = true
                )
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Vision request timed out", e)
            AiReply(
                text = "Vision analysis timed out. Please try again.",
                isPlaceholder = false,
                sourceLabel = "VISION_TIMEOUT",
                isError = true
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Vision analysis failed", e)
            AiReply(
                text = "Vision error: ${e.localizedMessage ?: e.javaClass.simpleName}",
                isPlaceholder = false,
                sourceLabel = "VISION_ERROR",
                isError = true
            )
        }
    }

    private suspend fun loadScaledBitmap(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val maxDim = 1280
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxDim || bounds.outHeight / sampleSize > maxDim) {
                sampleSize *= 2
            }
            val decoded = BitmapFactory.decodeByteArray(
                bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sampleSize }
            ) ?: return@runCatching null

            val out = ByteArrayOutputStream()
            decoded.compress(Bitmap.CompressFormat.JPEG, 85, out)
            val compressed = out.toByteArray()
            BitmapFactory.decodeByteArray(compressed, 0, compressed.size) ?: decoded
        }.getOrNull()
    }
}
