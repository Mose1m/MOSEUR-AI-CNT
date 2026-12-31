package com.example.core

import com.example.model.ParsedCommand
import java.util.Locale

object CortexCommandRouter {

    private val WAKE_PREFIXES = listOf(
        "hey moseur", "he moseur", "hi moseur", "hello moseur", "ok moseur",
        "hey moser", "hey mozer", "moseur",
        "হে মোসিউর", "হে মসিউর", "হেই মোসিউর", "মোসিউর", "মসিউর",
        "हे मोसियर", "हे मोसेर", "हाय मोसियर", "ओके मोसियर", "मोसियर"
    )

    fun hasWakePhrase(raw: String): Boolean {
        val lower = raw.trim().lowercase(Locale.ROOT)
        return WAKE_PREFIXES.any { lower.startsWith(it) || lower.contains(" $it ") || lower == it }
    }

    fun stripWakePhrase(raw: String): String {
        var cleaned = raw.trim()
        for (prefix in WAKE_PREFIXES) {
            val regex = Regex("^${Regex.escape(prefix)}[,\\s:.!]*", RegexOption.IGNORE_CASE)
            if (regex.containsMatchIn(cleaned)) {
                cleaned = cleaned.replaceFirst(regex, "").trim()
                break
            }
        }
        return cleaned
    }

    fun parse(rawInput: String): ParsedCommand {
        val text = stripWakePhrase(rawInput)
        if (text.isBlank()) return ParsedCommand.MorningBriefing
        val lower = text.lowercase(Locale.ROOT)

        // Optical Core / Sharingan mode toggle
        if (lower.containsAny("sharingan", "mangekyo", "শারিঙ্গান", "ম্যাঙ্গেকিও", "शारिंगन", "optical mode")) {
            return ParsedCommand.ToggleSharingan
        }

        // Open master spec
        if (lower.containsAny("master prompt", "blueprint", "mobile spec", "মাস্টার প্রম্পট")) {
            return ParsedCommand.OpenMasterSpec
        }

        // Torch / Flashlight (EN / Hinglish / BN / HI)
        if (lower.containsAny("torch", "flashlight", "flash light", "লাইট", "টর্চ", "टॉर्च", "फ्लैशलाइट")) {
            return when {
                lower.containsAny("off", "band", "stop", "বন্ধ", "ऑफ", "बंद") -> ParsedCommand.SetTorch(false)
                lower.containsAny("on", "chalu", "jala", "অন", "চালু", "ऑन", "जलाओ") -> ParsedCommand.SetTorch(true)
                else -> ParsedCommand.ToggleTorch()
            }
        }

        // Battery
        if (lower.containsAny("battery", "charge", "ব্যাটারি", "চার্জ", "बैटरी")) {
            return ParsedCommand.CheckBattery
        }

        // Storage / Space
        if (lower.containsAny("storage", "space", "memory free", "স্টোরেজ", "জায়গা", "स्टोरेज")) {
            return ParsedCommand.CheckStorage
        }

        // Time
        if (lower.containsAny("what time", "time now", "সময় কত", "কয়টা বাজে", "টাইম", "समय", "टाइम", "kitna baja")) {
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
                lower.containsAny("up", "high", "raise", "increase", "badhao", "বাড়াও", "बढ़ाओ") -> ParsedCommand.AdjustVolume(1)
                lower.containsAny("down", "low", "kam", "decrease", "lower", "কমাও", "कम") -> ParsedCommand.AdjustVolume(-1)
                else -> ParsedCommand.OpenSettings("volume")
            }
        }

        // Media controls
        if (lower.containsAny("pause music", "pause song", "stop music", "গান থামাও", "म्यूजिक रोको")) {
            return ParsedCommand.MediaControl("pause")
        }
        if (lower.containsAny("play music", "resume music", "গান চালাও", "म्यूजिक चलाओ")) {
            return ParsedCommand.MediaControl("play")
        }
        if (lower.containsAny("next song", "skip song", "পরের গান")) {
            return ParsedCommand.MediaControl("next")
        }

        // Settings panels
        if (lower.containsAny("wifi", "wi-fi", "ওয়াইফাই", "वाईफाई")) {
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
        if (lower.contains("youtube") && lower.containsAny("search", "play", "for", "খোঁজো", "सर्च")) {
            val cleaned = text.replace(Regex("(?i)(search|play|on|in|for|youtube|video|খোঁজো|সার্চ)"), "").trim()
            if (cleaned.isNotBlank()) return ParsedCommand.SearchYouTube(cleaned)
        }

        // Camera
        if (lower.containsAny("camera", "photo click", "selfie", "ক্যামেরা", "कैमरा")) {
            return ParsedCommand.OpenCamera
        }

        // Open known apps (EN / Hinglish / BN / HI)
        if (lower.containsAny("open ", "launch ", "kholo", "খোলো", "খুলুন", "खोलो")) {
            val appLookup = listOf(
                "youtube" to listOf("com.google.android.youtube"),
                "ইউটিউব" to listOf("com.google.android.youtube"),
                "chrome" to listOf("com.android.chrome"),
                "browser" to listOf("com.android.chrome"),
                "whatsapp" to listOf("com.whatsapp"),
                "হোয়াটসঅ্যাপ" to listOf("com.whatsapp"),
                "spotify" to listOf("com.spotify.music"),
                "maps" to listOf("com.google.android.apps.maps"),
                "gmail" to listOf("com.google.android.gm"),
                "calendar" to listOf("com.google.android.calendar"),
                "clock" to listOf("com.google.android.deskclock"),
                "calculator" to listOf("com.google.android.calculator", "com.android.calculator2")
            )
            for ((keyword, pkgs) in appLookup) {
                if (lower.contains(keyword)) {
                    val pretty = if (keyword == "ইউটিউব") "YouTube" else if (keyword == "হোয়াটসঅ্যাপ") "WhatsApp" else keyword.replaceFirstChar { it.uppercase() }
                    return ParsedCommand.OpenApp(pretty, pkgs)
                }
            }
        }

        // Call / Dialer
        if (lower.containsAny("call ", "dial ", "কল করো", "फोन करो", "कॉल")) {
            val target = text.replace(Regex("(?i)(call|dial|number|কল করো|কॉल|कॉल|फोन करो)"), "").trim()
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

        // Everything else routes to Deep Path AI Repository
        return ParsedCommand.DeepAiQuery(text)
    }

    private fun String.containsAny(vararg tokens: String): Boolean {
        return tokens.any { this.contains(it) }
    }
}
