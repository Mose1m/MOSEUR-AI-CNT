package com.example.ai

import com.example.model.VoiceLocaleOption

data class AiReply(
    val text: String,
    val isPlaceholder: Boolean,
    val sourceLabel: String
)

interface AiRepository {
    val isLiveGeminiEnabled: Boolean
    suspend fun respond(prompt: String, locale: VoiceLocaleOption): AiReply
    suspend fun analyzeImage(imageLabel: String, userPrompt: String, locale: VoiceLocaleOption): AiReply
}

/**
 * Placeholder implementation used while Firebase AI Logic is not enabled.
 * Keeps every deep-path AI call cleanly behind AiRepository without embedding API keys
 * or calling external Gemini REST endpoints.
 */
class PlaceholderAiRepository : AiRepository {
    override val isLiveGeminiEnabled: Boolean = false

    override suspend fun respond(prompt: String, locale: VoiceLocaleOption): AiReply {
        val sampleText = when (locale) {
            VoiceLocaleOption.BENGALI ->
                "[Placeholder AI • Firebase প্রয়োজন]\nআপনার প্রশ্নটি পেয়েছি: \"${prompt.take(120)}\"\nলাইভ Gemini উত্তর ও গভীর বিশ্লেষণের জন্য AI Studio-তে Firebase AI Logic চালু করুন। তবে ফ্ল্যাশলাইট, অ্যালার্ম, অ্যাপ খোলা, ব্যাটারি, YouTube সার্চ ও টাস্ক/মেমোরি কমান্ড এখনই অফলাইনে কাজ করছে!"
            VoiceLocaleOption.HINDI ->
                "[Placeholder AI • Firebase आवश्यक]\nआपका सवाल मिला: \"${prompt.take(120)}\"\nलाइव Gemini उत्तर के लिए AI Studio में Firebase AI Logic चालू करें। अभी टॉर्च, अलार्म, ऐप खोलना, बैटरी, YouTube सर्च और टास्क/मेमोरी कमांड ऑफलाइन काम कर रहे हैं।"
            else ->
                "[Placeholder AI • Requires Firebase]\nReceived: \"${prompt.take(120)}\"\nLive Gemini reasoning and multimodal chat require Firebase AI Logic to be enabled. All local Hey Moseur controls (flashlight, alarm, timer, apps, dialer, drafts, settings, YouTube/web search, telemetry, and Room memory) work immediately offline."
        }
        return AiReply(
            text = sampleText,
            isPlaceholder = true,
            sourceLabel = "AI_PLACEHOLDER"
        )
    }

    override suspend fun analyzeImage(imageLabel: String, userPrompt: String, locale: VoiceLocaleOption): AiReply {
        val message = when (locale) {
            VoiceLocaleOption.BENGALI ->
                "[Placeholder Vision • Firebase প্রয়োজন]\nছবি নির্বাচন সম্পন্ন ($imageLabel)। লাইভ ভিশন বিশ্লেষণের জন্য Firebase AI Logic চালু করুন।"
            VoiceLocaleOption.HINDI ->
                "[Placeholder Vision • Firebase आवश्यक]\nइमेज सिलेक्ट हो गई ($imageLabel)। लाइव विज़न एनालिसिस के लिए Firebase AI Logic चालू करें।"
            else ->
                "[Placeholder Vision • Requires Firebase]\nImage selected safely via Android Photo Picker ($imageLabel). Prompt: \"${userPrompt.ifBlank { "Describe this image" }}\". Live multimodal analysis requires Firebase AI Logic."
        }
        return AiReply(
            text = message,
            isPlaceholder = true,
            sourceLabel = "VISION_PLACEHOLDER"
        )
    }
}
