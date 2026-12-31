package com.example.core

import com.example.model.ParsedCommand
import java.util.Locale

object CortexCommandRouter {

    private val DEFAULT_WAKE_PREFIXES = listOf(
        "hey moseur", "he moseur", "hi moseur", "hello moseur", "ok moseur", "okay moseur",
        "hey moser", "hey mozer", "hey mosaur", "hey mosor", "hey moshur", "hey muchi", "hey machi",
        "moseur", "moser", "mozer", "mosaur", "mosor", "moshur", "muchi", "machi", "musi",
        "হে মোসৌর", "হে মসৌর", "হেই মোসৌর", "ও মোসৌর", "মোসৌর", "মসৌর",
        "হে মোসিউর", "হে মসিউর", "হেই মোসিউর", "মোসিউর", "মসিউর", "মোসেউর", "মোসুর", "মৌসুর",
        "হে মুচি", "মুচি",
        "हे मोसौर", "हे मोसियर", "हे मोसेर", "हाय मोसियर", "ओके मोसियर", "मोसौर", "मोसियर"
    )

    private fun mergedWakePrefixes(customWakeWords: List<String>): List<String> {
        return (customWakeWords.map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() } + DEFAULT_WAKE_PREFIXES)
            .distinct()
            .sortedByDescending { it.length }
    }

    fun hasWakePhrase(raw: String, customWakeWords: List<String> = emptyList()): Boolean {
        val lower = raw.trim().lowercase(Locale.ROOT)
        if (lower.isBlank()) return false
        return mergedWakePrefixes(customWakeWords).any { wake ->
            lower == wake ||
                lower.startsWith("$wake ") ||
                lower.startsWith("$wake,") ||
                lower.endsWith(" $wake") ||
                lower.contains(" $wake ") ||
                lower.contains(", $wake") ||
                (wake.length >= 4 && lower.contains(wake))
        }
    }

    fun stripWakePhrase(raw: String, customWakeWords: List<String> = emptyList()): String {
        var cleaned = raw.trim()
        for (prefix in mergedWakePrefixes(customWakeWords)) {
            val leadRegex = Regex("^${Regex.escape(prefix)}[,\\s:.!]*", RegexOption.IGNORE_CASE)
            if (leadRegex.containsMatchIn(cleaned)) {
                cleaned = cleaned.replaceFirst(leadRegex, "").trim()
                break
            }
            val trailRegex = Regex("[,\\s]+${Regex.escape(prefix)}[.!?]*$", RegexOption.IGNORE_CASE)
            if (trailRegex.containsMatchIn(cleaned)) {
                cleaned = cleaned.replaceFirst(trailRegex, "").trim()
                break
            }
        }
        return cleaned
    }

    fun parse(rawInput: String, customWakeWords: List<String> = emptyList()): ParsedCommand {
        val text = stripWakePhrase(rawInput, customWakeWords)
        if (text.isBlank()) return ParsedCommand.MorningBriefing
        val lower = text.lowercase(Locale.ROOT)

        // Creator / Owner identity (EN / Bengali / Banglish / Hindi / Hinglish)
        if (lower.containsAny(
                "who made you", "who created you", "who built you", "who invented you",
                "who is your creator", "who is your owner", "who is your developer", "who is your boss",
                "your creator", "your owner", "your developer", "your boss", "made you", "created you",
                "tomke k banaya", "tomake ke banayeche", "tomake ke baniyeche", "ke baniyeche",
                "ke banayeche", "k banaya che", "ke toiri koreche", "tomar malik ke", "tomar boss ke",
                "তোমায় কে বানিয়েছে", "তোমাকে কে বানিয়েছে", "কে বানিয়েছে", "কে বানিয়েছে",
                "কে তৈরি করেছে", "তোমার মালিক কে", "তোমার বস কে", "তোমার ডেভেলপার কে",
                "तुम्हें किसने बनाया", "किसने बनाया", "तुम्हारा मालिक कौन"
            )
        ) {
            return ParsedCommand.LocalIdentity("creator")
        }

        // Stop continuous session voice command
        if (lower.containsAny("stop listening", "turn off mic", "stop mic", "মাইক বন্ধ", "লিসেনিং বন্ধ", "স্টপ করো", "থামো")) {
            return ParsedCommand.StopSession
        }

        // Capabilities / "what can you do" / "তুমি কি কি করতে পারবে"
        if (lower.containsAny(
                "what can you do", "your features", "help me", "what do you do",
                "tumi ki ki korte parbe", "ki ki korte paro",
                "তুমি কি কি করতে পারবে", "তুমি কী কী করতে পারবে", "তুমি কি করতে পারো", "কী কী করতে পারো",
                "तुम क्या कर सकते हो"
            )
        ) {
            return ParsedCommand.LocalIdentity("capabilities")
        }

        // Assistant self identity
        if (lower.containsAny(
                "who are you", "what is your name", "your name",
                "tomar naam ki", "tomar nam ki", "tumi ke",
                "তুমি কে", "তোমার নাম কি", "তোমার নাম কী",
                "तुम कौन हो", "तुम्हारा नाम क्या"
            )
        ) {
            return ParsedCommand.LocalIdentity("about")
        }

        // Accessibility Device Control Actions (EN / BN / HI — explicit phrases to avoid accidental triggers)
        if (lower.containsAny("go home", "go to home", "press home", "হোম স্ক্রিনে যাও", "হোমে যাও", "होम स्क्रीन पर जाओ")) {
            return ParsedCommand.AccessibilityAction("home")
        }
        if (lower.containsAny("go back", "press back", "ব্যাক করো", "পিছনে যাও", "बैक करो")) {
            return ParsedCommand.AccessibilityAction("back")
        }
        if (lower.containsAny("recent apps", "open recents", "রিসেন্ট অ্যাপ", "रिसेंट ऐप")) {
            return ParsedCommand.AccessibilityAction("recents")
        }
        if (lower.containsAny("open notification", "show notification", "নোটিফিকেশন খোলো", "नोटिफिकेशन खोलो")) {
            return ParsedCommand.AccessibilityAction("notifications")
        }
        if (lower.containsAny("quick settings", "control center", "কুইক সেটিংস খোলো")) {
            return ParsedCommand.AccessibilityAction("quick_settings")
        }
        if (lower.containsAny("take screenshot", "take a screenshot", "স্ক্রিনশট নাও", "স্ক্রিনশট তোলো", "स्क्रीनशॉट लो")) {
            return ParsedCommand.AccessibilityAction("screenshot")
        }
        if (lower.containsAny("lock my phone", "lock screen now", "lock the phone", "ফোন লক করো", "लॉक स्क्रीन करो")) {
            return ParsedCommand.AccessibilityAction("lock")
        }
        if (lower.containsAny("scroll down", "swipe down", "নিচে স্ক্রল", "স্ক্রল ডাউন", "नीचे स्क्रॉल")) {
            return ParsedCommand.AccessibilityAction("scroll_down")
        }
        if (lower.containsAny("scroll up", "swipe up", "উপরে স্ক্রল", "স্ক্রল আপ", "ऊपर स्क्रॉल")) {
            return ParsedCommand.AccessibilityAction("scroll_up")
        }
        if (lower.startsWith("tap ") || lower.startsWith("click ") || lower.contains("ট্যাপ করো") || lower.contains("ক্লিক করো")) {
            val target = text.replace(Regex("(?i)^(tap|click|on|ট্যাপ করো|ক্লিক করো)[:\\s]*"), "").trim()
            if (target.isNotBlank()) return ParsedCommand.TapOnScreen(target)
        }

        // Optical Core / Sharingan mode toggle
        if (lower.containsAny("sharingan", "mangekyo", "শারিঙ্গান", "ম্যাঙ্গেকিও", "शारिंगन", "optical mode")) {
            return ParsedCommand.ToggleSharingan
        }

        // Open master spec
        if (lower.containsAny("master prompt", "blueprint", "mobile spec", "মাস্টার প্রম্পট")) {
            return ParsedCommand.OpenMasterSpec
        }

        // Torch / Flashlight (includes Bangla ASR alias "কানন টাচ" for "turn on torch")
        if (lower.containsAny("torch", "flashlight", "flash light", "কানন টাচ", "ফ্ল্যাশলাইট", "লাইট", "টর্চ", "টচ", "टॉर्च", "फ्लैशलाइट")) {
            return when {
                lower.containsAny("off", "band", "stop", "বন্ধ", "অফ", "ऑफ", "बंद") -> ParsedCommand.SetTorch(false)
                lower.containsAny("on", "chalu", "jala", "কানন", "অন", "চালু", "ऑन", "जलाओ") -> ParsedCommand.SetTorch(true)
                else -> ParsedCommand.ToggleTorch()
            }
        }

        // Battery
        if (lower.containsAny("battery", "charge", "ব্যাটারি", "চার্জ", "बैटरी")) {
            return ParsedCommand.CheckBattery
        }

        // Storage
        if (lower.containsAny("storage", "space", "memory free", "স্টোরেজ", "জায়গা", "জায়গা", "स्टोरेज")) {
            return ParsedCommand.CheckStorage
        }

        // Time
        if (lower.containsAny("what time", "time now", "সময় কত", "সময় কত", "কয়টা বাজে", "কয়টা বাজে", "টাইম", "समय", "टाइम", "kitna baja")) {
            return ParsedCommand.CheckTime
        }

        // Briefing
        if (lower.containsAny("briefing", "morning report", "daily plan", "today plan", "status report", "ব্রিফিং")) {
            return ParsedCommand.MorningBriefing
        }

        // Alarm
        if (lower.containsAny("alarm", "অ্যালার্ম", "अलार्म")) {
            val timeRegex = Regex("""(\d{1,2})(?::(\d{2}))?\s*(am|pm|a\.m\.|p\.m\.|বাজে|baje)?""", RegexOption.IGNORE_CASE)
            val match = timeRegex.find(lower)
            if (match != null) {
                var hour = match.groupValues[1].toIntOrNull() ?: 7
                val min = match.groupValues[2].toIntOrNull() ?: 0
                val meridiem = match.groupValues[3].lowercase()
                if (meridiem.startsWith("p") && hour < 12) hour += 12
                if (meridiem.startsWith("a") && hour == 12) hour = 0
                return ParsedCommand.SetAlarm(hour, min, "Hey Moseur Alarm")
            }
            return ParsedCommand.SetAlarm(7, 0, "Hey Moseur Alarm")
        }

        // Timer
        if (lower.containsAny("timer", "টাইমার", "टाइमर")) {
            val secMatch = Regex("""(\d+)\s*(sec|second|সেকেন্ড|सेकंड)""").find(lower)
            val minMatch = Regex("""(\d+)\s*(min|minute|মিনিট|मिनट)""").find(lower)
            val seconds = when {
                secMatch != null -> secMatch.groupValues[1].toIntOrNull() ?: 60
                minMatch != null -> (minMatch.groupValues[1].toIntOrNull() ?: 5) * 60
                else -> 300
            }
            return ParsedCommand.SetTimer(seconds, "Hey Moseur Focus Timer")
        }

        // Volume
        if (lower.containsAny("volume", "sound", "ভলিউম", "সাউন্ড", "वॉल्यूम", "आवाज")) {
            return when {
                lower.containsAny("up", "high", "raise", "increase", "badhao", "বাড়াও", "বাড়াও", "बढ़ाओ") -> ParsedCommand.AdjustVolume(1)
                lower.containsAny("down", "low", "kam", "decrease", "lower", "কমাও", "कम") -> ParsedCommand.AdjustVolume(-1)
                else -> ParsedCommand.OpenSettings("volume")
            }
        }

        // Bengali-transliterated + EN YouTube Play Music (handles "ওপেন youtube এন্ড প্লে এনি মিউজিক"!)
        if (lower.containsAny("youtube", "ইউটিউব") &&
            lower.containsAny("music", "song", "play", "মিউজিক", "প্লে", "গান", "सर्च", "गाना")
        ) {
            val cleaned = text.replace(
                Regex("(?i)(open|and|play|any|on|in|for|youtube|music|song|video|search|ওপেন|এন্ড|প্লে|এনি|মিউজিক|ইউটিউব|গান|চালাও|সার্চ|খোঁজো)"),
                ""
            ).trim()
            return ParsedCommand.PlayYouTubeMusic(cleaned.ifBlank { "trending music" })
        }

        // Media controls
        if (lower.containsAny("pause music", "pause song", "stop music", "গান থামাও", "म्यूजिक रोको")) {
            return ParsedCommand.MediaControl("pause")
        }
        if (lower.containsAny("play music", "resume music", "গান চালাও", "প্লে মিউজিক", "মিউজিক চালাও", "म्यूजिक चलाओ")) {
            return ParsedCommand.PlayYouTubeMusic("trending music")
        }
        if (lower.containsAny("next song", "skip song", "পরের গান")) {
            return ParsedCommand.MediaControl("next")
        }

        // Settings panels
        if (lower.containsAny("wifi", "wi-fi", "ওয়াইফাই", "ওয়াইফাই", "वाईफाई")) {
            return ParsedCommand.OpenSettings("wifi")
        }
        if (lower.containsAny("bluetooth", "ব্লুটুথ", "ब्लूटूथ")) {
            return ParsedCommand.OpenSettings("bluetooth")
        }
        if (lower.containsAny("display setting", "brightness", "ব্রাইটনেস")) {
            return ParsedCommand.OpenSettings("display")
        }
        if (lower.containsAny("open settings", "settings", "সেটিংস", "सेटिंग्स")) {
            return ParsedCommand.OpenSettings("device")
        }

        // YouTube search
        if (lower.containsAny("youtube", "ইউটিউব") && lower.containsAny("search", "for", "খোঁজো", "সার্চ", "सर्च")) {
            val cleaned = text.replace(Regex("(?i)(search|play|on|in|for|youtube|ইউটিউব|video|খোঁজো|সার্চ)"), "").trim()
            if (cleaned.isNotBlank()) return ParsedCommand.SearchYouTube(cleaned)
        }

        // Camera
        if (lower.containsAny("camera", "photo click", "selfie", "ক্যামেরা", "कैमरा")) {
            return ParsedCommand.OpenCamera
        }

        // WhatsApp Business & WhatsApp (Open chat / message / launch app)
        val mentionsWhatsApp = lower.containsAny(
            "whatsapp", "what's app", "whats app", "হোয়াটসঅ্যাপ", "হোয়াটসঅ্যাপ", "হোয়াটস অ্যাপ", "হোয়াটস অ্যাপ"
        )
        if (mentionsWhatsApp) {
            val preferBusiness = lower.containsAny("business", "w4b", "বিজনেস", "বিসনেস", "ব্যবসা")
            val wantsChat = lower.containsAny("chat", "message", "send", "msg", "চ্যাট", "মেসেজ", "ম্যাসেজ", "লিখো", "পাঠাও")
            if (wantsChat) {
                var afterChat = text
                    .replace(Regex("(?i)(open|and|the|on|in|to|with|for|whatsapp|whats app|what's app|business|chat|message|send|msg|ওপেন|অ্যান্ড|এন্ড|চ্যাট|অন|মেসেজ|ম্যাসেজ|হোয়াটসঅ্যাপ|হোয়াটসঅ্যাপ|হোয়াটস অ্যাপ|হোয়াটস অ্যাপ|বিজনেস|বিসনেস)"), " ")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                var messageBody = ""
                val msgSplit = Regex("(?i)\\b(saying|say|bole|text|বলে|মেসেজ)\\b").find(text)
                if (msgSplit != null) {
                    val tail = text.substring(msgSplit.range.last + 1).trim()
                    if (tail.isNotBlank()) {
                        messageBody = tail
                        afterChat = afterChat.replace(tail, "").trim()
                    }
                }
                if (afterChat.isNotBlank()) {
                    return ParsedCommand.OpenWhatsAppChat(afterChat, messageBody, preferBusiness)
                }
            }
            return if (preferBusiness) {
                ParsedCommand.OpenApp("WhatsApp Business", listOf("com.whatsapp.w4b", "com.whatsapp"))
            } else {
                ParsedCommand.OpenApp("WhatsApp", listOf("com.whatsapp", "com.whatsapp.w4b"))
            }
        }

        // Open known apps (EN / Bengali transliterated / Hinglish / HI)
        if (lower.containsAny("open", "launch", "kholo", "ওপেন", "খোলো", "খুলুন", "खोलो")) {
            val appLookup = listOf(
                "youtube music" to listOf("com.google.android.apps.youtube.music"),
                "youtube" to listOf("com.google.android.youtube"),
                "ইউটিউব" to listOf("com.google.android.youtube"),
                "chrome" to listOf("com.android.chrome"),
                "ক্রোম" to listOf("com.android.chrome"),
                "browser" to listOf("com.android.chrome"),
                "spotify" to listOf("com.spotify.music"),
                "স্পটিফাই" to listOf("com.spotify.music"),
                "maps" to listOf("com.google.android.apps.maps"),
                "ম্যাপ" to listOf("com.google.android.apps.maps"),
                "gmail" to listOf("com.google.android.gm"),
                "জিমেইল" to listOf("com.google.android.gm"),
                "calendar" to listOf("com.google.android.calendar"),
                "clock" to listOf("com.google.android.deskclock"),
                "calculator" to listOf("com.google.android.calculator", "com.android.calculator2"),
                "instagram" to listOf("com.instagram.android"),
                "ইনস্টাগ্রাম" to listOf("com.instagram.android"),
                "facebook" to listOf("com.facebook.katana", "com.facebook.lite"),
                "ফেসবুক" to listOf("com.facebook.katana", "com.facebook.lite"),
                "telegram" to listOf("org.telegram.messenger"),
                "টেলিগ্রাম" to listOf("org.telegram.messenger"),
                "snapchat" to listOf("com.snapchat.android"),
                "phonepe" to listOf("com.phonepe.app"),
                "gpay" to listOf("com.google.android.apps.nbu.paisa.user"),
                "paytm" to listOf("net.one97.paytm")
            )
            for ((keyword, pkgs) in appLookup) {
                if (lower.contains(keyword)) {
                    val pretty = when (keyword) {
                        "ইউটিউব" -> "YouTube"
                        "ক্রোম" -> "Chrome"
                        "স্পটিফাই" -> "Spotify"
                        "ম্যাপ" -> "Maps"
                        "জিমেইল" -> "Gmail"
                        "ইনস্টাগ্রাম" -> "Instagram"
                        "ফেসবুক" -> "Facebook"
                        "টেলিগ্রাম" -> "Telegram"
                        else -> keyword.replaceFirstChar { it.uppercase() }
                    }
                    return ParsedCommand.OpenApp(pretty, pkgs)
                }
            }
        }

        // Call / Dialer
        if (lower.containsAny("call ", "dial ", "কল করো", "কল ", "फोन करो", "कॉल")) {
            val target = text.replace(Regex("(?i)(call|dial|number|কল করো|কল|कॉल|फोन करो)"), "").trim()
            return ParsedCommand.DialNumber(target)
        }

        // SMS draft
        if (lower.containsAny("send sms", "text ", "message ", "মেসেজ")) {
            val body = text.replace(Regex("(?i)(send sms|text|message|to|মেসেজ)"), "").trim()
            return ParsedCommand.SendSmsDraft("", body)
        }

        // Email draft
        if (lower.containsAny("send email", "draft email", "email ", "ইমেইল")) {
            val subject = text.replace(Regex("(?i)(send email|draft email|email|to|ইমেইল)"), "").trim()
            return ParsedCommand.SendEmailDraft("", subject.ifBlank { "Creator Collaboration" }, "Hi,\n\nSharing a quick update via Hey Moseur.")
        }

        // Maps / route
        if (lower.containsAny("navigate to", "route to", "maps ", "direction to")) {
            val dest = text.replace(Regex("(?i)(navigate to|route to|direction to|maps)"), "").trim()
            return ParsedCommand.OpenMaps(dest)
        }

        // Add Task
        if (lower.startsWith("add task") || lower.startsWith("remind me to") || lower.startsWith("task ") || lower.contains("টাস্ক যোগ")) {
            val taskTitle = text.replace(Regex("(?i)^(add task|remind me to|task|টাস্ক যোগ করো|টাস্ক যোগ)[:\\s]*"), "").trim()
            if (taskTitle.isNotBlank()) return ParsedCommand.AddTask(taskTitle)
        }

        // Save Memory
        if (lower.startsWith("remember ") || lower.startsWith("save note") || lower.startsWith("note ") || lower.contains("মনে রেখো")) {
            val note = text.replace(Regex("(?i)^(remember that|remember|save note|note|মনে রেখো)[:\\s]*"), "").trim()
            if (note.isNotBlank()) return ParsedCommand.SaveMemory(note)
        }

        // Calendar Event
        if (lower.containsAny("schedule ", "add event", "calendar event")) {
            val title = text.replace(Regex("(?i)(schedule|add event|calendar event)"), "").trim()
            return ParsedCommand.AddCalendarEvent(title.ifBlank { "Creator Session" }, "Created with Hey Moseur")
        }

        // Google Search
        if (lower.startsWith("search ") || lower.startsWith("google ") || lower.contains("সার্চ করো")) {
            val query = text.replace(Regex("(?i)^(search for|search|google|সার্চ করো)[:\\s]*"), "").trim()
            if (query.isNotBlank()) return ParsedCommand.SearchWeb(query)
        }

        return ParsedCommand.DeepAiQuery(text)
    }

    private fun String.containsAny(vararg tokens: String): Boolean {
        return tokens.any { this.contains(it) }
    }
}
