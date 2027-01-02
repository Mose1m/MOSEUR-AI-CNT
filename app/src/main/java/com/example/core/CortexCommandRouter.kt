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
        if (lower.containsAny("stop listening", "turn off mic", "stop mic", "stop session", "মাইক বন্ধ", "লিসেনিং বন্ধ", "স্টপ করো")) {
            return ParsedCommand.StopSession
        }

        // Capabilities
        if (lower.containsAny(
                "what can you do", "your features", "what do you do",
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

        // Read current screen aloud
        if (lower.containsAny(
                "read screen", "read the screen", "what's on my screen", "what is on screen",
                "স্ক্রিনে কি আছে", "স্ক্রিনে কী আছে", "স্ক্রিন পড়ো", "স্ক্রিন পড়ো", "स्क्रीन पढ़ो"
            )
        ) {
            return ParsedCommand.ReadScreen
        }

        // Accessibility Device Control Actions (EN / BN / HI)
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
        if (lower.containsAny("split screen", "স্প্লিট স্ক্রিন")) {
            return ParsedCommand.AccessibilityAction("split_screen")
        }
        if (lower.containsAny("power menu", "পাওয়ার মেনু")) {
            return ParsedCommand.AccessibilityAction("power_dialog")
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
        if (lower.containsAny("scroll left", "swipe left", "বামে স্ক্রল", "বাম দিকে স্ক্রল")) {
            return ParsedCommand.AccessibilityAction("scroll_left")
        }
        if (lower.containsAny("scroll right", "swipe right", "ডানে স্ক্রল", "ডান দিকে স্ক্রল")) {
            return ParsedCommand.AccessibilityAction("scroll_right")
        }
        if (lower.startsWith("tap ") || lower.startsWith("click ") || lower.contains("ট্যাপ করো") || lower.contains("ক্লিক করো")) {
            val target = text.replace(Regex("(?i)^(tap|click|on|press|ট্যাপ করো|ক্লিক করো)[:\\s]*"), "")
                .replace(Regex("(?i)\\s*(ট্যাপ করো|ক্লিক করো)$"), "")
                .trim()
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

        // Torch / Flashlight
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

        // Volume controls (mute / max / 50% / up / down)
        if (lower.containsAny("mute", "মিউট")) {
            return ParsedCommand.AdjustVolume(-99)
        }
        if (lower.containsAny("full volume", "max volume", "ভলিউম ফুল")) {
            return ParsedCommand.AdjustVolume(99)
        }
        if (lower.containsAny("volume", "sound", "ভলিউম", "সাউন্ড", "वॉल्यूम", "आवाज")) {
            return when {
                lower.containsAny("up", "high", "raise", "increase", "badhao", "বাড়াও", "বাড়াও", "बढ़ाओ") -> ParsedCommand.AdjustVolume(1)
                lower.containsAny("down", "low", "kam", "decrease", "lower", "কমাও", "कम") -> ParsedCommand.AdjustVolume(-1)
                lower.containsAny("half", "50", "মিডিয়াম") -> ParsedCommand.AdjustVolume(-98)
                else -> ParsedCommand.OpenSettings("volume")
            }
        }

        // WhatsApp Business & WhatsApp (One-shot: open app + search chat + type message + optional auto-send!)
        val mentionsWhatsApp = lower.containsAny(
            "whatsapp", "what's app", "whats app", "হোয়াটসঅ্যাপ", "হোয়াটসঅ্যাপ", "হোয়াটস অ্যাপ", "হোয়াটস অ্যাপ", "ওয়াটসঅ্যাপ", "ওয়াটসঅ্যাপ"
        )
        if (mentionsWhatsApp) {
            val preferBusiness = lower.containsAny("business", "w4b", "বিজনেস", "বিসনেস", "ব্যবসা")
            val wantsSend = lower.containsAny("send", "pathao", "pathiye", "পাঠাও", "পাঠিয়ে", "পাঠিয়ে", "সেন্ড", "भेज")
            val wantsChat = wantsSend || lower.containsAny("chat", "message", "msg", "type", "write", "চ্যাট", "মেসেজ", "ম্যাসেজ", "লিখো", "লেখো", "লিখে")
            if (wantsChat) {
                var messageBody = ""
                val msgSplit = Regex("(?i)(saying|say|bole|text|message|likho|likhe|বলে|লিখে|লিখো|লেখো|মেসেজটা|মেসেজ)").findAll(text).lastOrNull()
                var contactPart = text
                if (msgSplit != null) {
                    val tail = text.substring(msgSplit.range.last + 1)
                        .replace(Regex("(?i)\\s*(and send|pathiye daw|pathao|পাঠিয়ে দাও|পাঠিয়ে দাও|পাঠাও|সেন্ড করো|করে দাও)$"), "")
                        .replace(Regex("(?i)^(is|that|je|যে|হলো|হল)\\s+"), "")
                        .trim()
                    if (tail.isNotBlank() && msgSplit.value.lowercase() !in listOf("message", "মেসেজ") || (tail.split(" ").size >= 2)) {
                        messageBody = tail
                        contactPart = text.substring(0, msgSplit.range.first)
                    }
                }
                val cleanedContact = contactPart
                    .replace(Regex("(?i)(open|and|the|on|in|to|with|for|whatsapp|whats app|what's app|business|chat|send|msg|er|ke|kore|ওপেন|অ্যান্ড|এন্ড|খুলে|খোলো|করে|এর|কে|চ্যাট|অন|পাঠাও|পাঠিয়ে|হোয়াটসঅ্যাপ|হোয়াটসঅ্যাপ|হোয়াটস অ্যাপ|হোয়াটস অ্যাপ|বিজনেস|বিসনেস)"), " ")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                if (cleanedContact.isNotBlank() || messageBody.isNotBlank()) {
                    return ParsedCommand.OpenWhatsAppChat(
                        contactOrPhone = cleanedContact,
                        message = messageBody,
                        preferBusiness = preferBusiness,
                        sendNow = wantsSend && messageBody.isNotBlank()
                    )
                }
            }
            return if (preferBusiness) {
                ParsedCommand.OpenApp("WhatsApp Business", listOf("com.whatsapp.w4b", "com.whatsapp"))
            } else {
                ParsedCommand.OpenApp("WhatsApp", listOf("com.whatsapp", "com.whatsapp.w4b"))
            }
        }

        // Standalone "Open chat <contact>" inside currently open app (WhatsApp / WA Business / Telegram / Instagram)
        if (lower.containsAny("open chat", "chat open", "চ্যাট ওপেন", "চ্যাট খোলো", "চ্যাট খুলো")) {
            val contact = text
                .replace(Regex("(?i)(open|the|chat|with|er|ke|ওপেন|খোলো|খুলো|করো|চ্যাট|এর|কে)"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (contact.isNotBlank()) {
                return ParsedCommand.OpenChatInCurrentApp(contactOrPhone = contact)
            }
        }

        // Standalone "Tap Send button" right now inside an open chat
        if (lower in listOf("send", "send it", "send now", "press send", "tap send", "পাঠাও", "পাঠিয়ে দাও", "পাঠিয়ে দাও", "সেন্ড", "সেন্ড করো", "भेज दो", "भेजो")) {
            return ParsedCommand.TapSendButton
        }

        // Standalone "Type this message and send" inside currently open chat (NO app switch!)
        val directTypeAndSend = Regex("(?i)(?:এই মেসেজটা|মেসেজটা|মেসেজ|message|msg|text)?\\s*(?:লিখে পাঠাও|লিখে পাঠিয়ে দাও|লিখে পাঠিয়ে দাও|টাইপ করে পাঠাও|type and send|write and send|likhe pathao|send message|send msg)\\s*[:\\-]?\\s*(.+)").find(text)
        if (directTypeAndSend != null) {
            val body = directTypeAndSend.groupValues[1].trim()
            if (body.isNotBlank()) return ParsedCommand.TypeMessageAndSend(text = body, sendNow = true)
        }
        val trailingSend = Regex("(?i)^(?:টাইপ করো|লেখো|লিখো|মেসেজ লেখো|type|write|say)\\s+(.+?)\\s+(?:and send|পাঠিয়ে দাও|পাঠিয়ে দাও|পাঠাও|সেন্ড করো|pathao)$").find(text)
        if (trailingSend != null) {
            val body = trailingSend.groupValues[1].trim()
            if (body.isNotBlank()) return ParsedCommand.TypeMessageAndSend(text = body, sendNow = true)
        }
        // Standalone "Type <text>" without sending
        val typeOnly = Regex("(?i)^(?:type|write|টাইপ করো|লেখো|লিখো)\\s+(.+)$").find(text)
        if (typeOnly != null) {
            val body = typeOnly.groupValues[1].trim()
            if (body.isNotBlank()) return ParsedCommand.TypeMessageAndSend(text = body, sendNow = false)
        }

        // YouTube Play Music
        if (lower.containsAny("youtube", "ইউটিউব") &&
            lower.containsAny("music", "song", "play", "মিউজিক", "প্লে", "গান", "गाना")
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
        if (lower.containsAny("previous song", "আগের গান")) {
            return ParsedCommand.MediaControl("previous")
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

        // Open known OR ANY dynamically installed app!
        if (lower.containsAny("open ", "launch ", "kholo", "ওপেন", "খোলো", "খুলুন", "खोलो")) {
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
                "ফোনপে" to listOf("com.phonepe.app"),
                "gpay" to listOf("com.google.android.apps.nbu.paisa.user"),
                "জিপে" to listOf("com.google.android.apps.nbu.paisa.user"),
                "paytm" to listOf("net.one97.paytm"),
                "পেটিএম" to listOf("net.one97.paytm")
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
                        "ফোনপে" -> "PhonePe"
                        "জিপে" -> "GPay"
                        "পেটিএম" -> "Paytm"
                        else -> keyword.replaceFirstChar { it.uppercase() }
                    }
                    return ParsedCommand.OpenApp(pretty, pkgs)
                }
            }
            // Fallback: extract app name for dynamic PackageManager resolution!
            val extractedApp = text
                .replace(Regex("(?i)(open|launch|kholo|app|অ্যাপ|ওপেন|খোলো|খুলুন|করো|खोलो)"), "")
                .trim()
            if (extractedApp.isNotBlank() && extractedApp.length <= 28) {
                return ParsedCommand.OpenApp(extractedApp, emptyList())
            }
        }

        // Call / Dialer
        if (lower.containsAny("call ", "dial ", "কল করো", "কল ", "फोन करो", "कॉल")) {
            val target = text.replace(Regex("(?i)(call|dial|number|কল করো|কল|कॉल|फोन करो)"), "").trim()
            return ParsedCommand.DialNumber(target)
        }

        // Explicit SMS draft (only when user says SMS explicitly so chat messages don't jump to SMS!)
        if (lower.containsAny("send sms", "sms ")) {
            val body = text.replace(Regex("(?i)(send sms|sms|to)"), "").trim()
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
