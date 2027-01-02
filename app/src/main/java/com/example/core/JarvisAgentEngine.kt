package com.example.core

import com.example.model.ParsedCommand
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

data class JarvisPlanResult(
    val spokenReply: String,
    val executedActions: List<ExecutionResult>,
    val wasActionPlan: Boolean
)

/**
 * Lightweight AI Agent planner/executor for Hey Moseur.
 * Converts natural Bengali/Banglish/Hindi/English instructions + live screen context
 * into real sequential Android device actions (WhatsApp Business, open chat, type & send,
 * scroll, tap visible buttons, open any installed app, media, volume, settings, read screen).
 */
object JarvisAgentEngine {

    private val ACTION_HINT_KEYWORDS = listOf(
        "open", "launch", "chat", "message", "msg", "send", "type", "write", "tap", "click", "press",
        "scroll", "swipe", "back", "home", "screenshot", "lock", "torch", "flash", "volume", "mute",
        "alarm", "timer", "call", "play", "pause", "next", "youtube", "whatsapp", "business", "screen",
        "ওপেন", "খোলো", "খুলো", "খুলে", "চ্যাট", "মেসেজ", "ম্যাসেজ", "পাঠাও", "পাঠিয়ে", "পাঠিয়ে",
        "লিখো", "লেখো", "লিখে", "টাইপ", "ক্লিক", "ট্যাপ", "স্ক্রল", "ব্যাক", "হোম", "স্ক্রিন",
        "টর্চ", "লাইট", "ভলিউম", "অ্যালার্ম", "টাইমার", "কল", "গান", "চালাও", "থামাও", "বন্ধ",
        "kholo", "pathao", "pathiye", "likho", "likhe", "bolo", "chalu", "band", "koro",
        "खोलो", "भेजो", "भेज", "लिखो", "टाइप", "क्लिक", "टैप", "स्क्रॉल", "चलाओ"
    )

    fun mightNeedDeviceAction(text: String): Boolean {
        val lower = text.lowercase()
        return ACTION_HINT_KEYWORDS.any { lower.contains(it) }
    }

    fun buildAgentContextPrompt(
        userPrompt: String,
        deviceController: DeviceController
    ): String {
        val acc = MoseurAccessibilityService.getInstance()
        val accStatus = if (acc != null) "ENABLED" else "DISABLED"
        val screenInfo = acc?.readScreenSnapshot(maxItems = 26)?.toCompactPrompt()
            ?: "accessibility_disabled"
        val installedApps = deviceController.listInstalledAppNames(maxCount = 32).joinToString(", ")

        return """
            You are an autonomous Android control agent (like Google Assistant / Jarvis).
            Live phone context:
            - accessibility_service: $accStatus
            - screen: $screenInfo
            - installed_apps_sample: [$installedApps]

            User command: "$userPrompt"

            If the user wants to PERFORM an action on the phone (open app, open WhatsApp/WhatsApp Business, open a contact chat, type text in a chat, press Send, tap a button, scroll, go home/back, screenshot, torch, volume, alarm, timer, call, media, play YouTube, search web, read screen), respond ONLY with valid JSON (no markdown fences):
            {"reply":"short spoken reply matching user language","actions":[...]}

            Supported action objects:
            - {"type":"open_app","app_name":"WhatsApp Business"}
            - {"type":"whatsapp_chat","contact":"Rahul","message":"hi","business":true,"send_now":true}
            - {"type":"open_chat","contact":"Rahul","message":"","send_now":false}
            - {"type":"type_text","text":"hello","send_now":true}
            - {"type":"tap_send"}
            - {"type":"tap_text","text":"Send"}
            - {"type":"scroll","direction":"down|up|left|right"}
            - {"type":"system","action":"home|back|recents|notifications|quick_settings|screenshot|lock|split_screen"}
            - {"type":"torch","on":true}
            - {"type":"volume","direction":"up|down|mute|max|half"}
            - {"type":"media","action":"play|pause|next|previous"}
            - {"type":"play_youtube","query":"song name"}
            - {"type":"search_web","query":"query"}
            - {"type":"alarm","hour":7,"minute":0,"label":"Alarm"}
            - {"type":"timer","seconds":300}
            - {"type":"call","number":"12345"}
            - {"type":"settings","section":"wifi|bluetooth|display|volume|battery|accessibility|device"}
            - {"type":"read_screen"}

            Rules:
            1. If the user is ALREADY inside a chat (has_text_box=true) and says to write/send a message, use {"type":"type_text","text":"...","send_now":true}.
            2. If the user asks to open WhatsApp Business + chat + message/send, use {"type":"whatsapp_chat","contact":"...","message":"...","business":true,"send_now":true}.
            3. If this is just a normal knowledge/chat question requiring NO phone action, reply normally in plain text (NO JSON).
        """.trimIndent()
    }

    suspend fun parseAndExecute(
        rawAiOutput: String,
        deviceController: DeviceController
    ): JarvisPlanResult {
        val jsonStr = extractJsonObject(rawAiOutput)
            ?: return JarvisPlanResult(rawAiOutput.trim(), emptyList(), wasActionPlan = false)

        val obj = runCatching { JSONObject(jsonStr) }.getOrNull()
            ?: return JarvisPlanResult(rawAiOutput.trim(), emptyList(), wasActionPlan = false)

        val actionsArr = obj.optJSONArray("actions")
        if (actionsArr == null || actionsArr.length() == 0) {
            val reply = obj.optString("reply").trim().ifBlank { rawAiOutput.trim() }
            return JarvisPlanResult(reply, emptyList(), wasActionPlan = false)
        }

        val results = mutableListOf<ExecutionResult>()
        for (i in 0 until actionsArr.length().coerceAtMost(5)) {
            val actionObj = actionsArr.optJSONObject(i) ?: continue
            val cmd = mapActionToCommand(actionObj) ?: continue
            val res = deviceController.execute(cmd)
            results.add(res)
            if (i < actionsArr.length() - 1) {
                delay(750L)
            }
        }

        val reply = obj.optString("reply").trim().ifBlank {
            results.lastOrNull()?.spokenReply ?: "Done."
        }
        return JarvisPlanResult(
            spokenReply = reply,
            executedActions = results,
            wasActionPlan = results.isNotEmpty()
        )
    }

    private fun extractJsonObject(raw: String): String? {
        val trimmed = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val candidate = trimmed.substring(start, end + 1)
        return if (candidate.contains("\"actions\"")) candidate else null
    }

    private fun mapActionToCommand(obj: JSONObject): ParsedCommand? {
        return when (obj.optString("type").lowercase()) {
            "open_app" -> {
                val name = obj.optString("app_name").trim()
                if (name.isBlank()) null else ParsedCommand.OpenApp(name, emptyList())
            }
            "whatsapp_chat" -> {
                ParsedCommand.OpenWhatsAppChat(
                    contactOrPhone = obj.optString("contact").trim(),
                    message = obj.optString("message").trim(),
                    preferBusiness = obj.optBoolean("business", false),
                    sendNow = obj.optBoolean("send_now", false)
                )
            }
            "open_chat" -> {
                ParsedCommand.OpenChatInCurrentApp(
                    contactOrPhone = obj.optString("contact").trim(),
                    message = obj.optString("message").trim(),
                    sendNow = obj.optBoolean("send_now", false)
                )
            }
            "type_text" -> {
                val text = obj.optString("text").trim()
                if (text.isBlank()) null else ParsedCommand.TypeMessageAndSend(text, obj.optBoolean("send_now", true))
            }
            "tap_send" -> ParsedCommand.TapSendButton
            "tap_text" -> {
                val text = obj.optString("text").trim()
                if (text.isBlank()) null else ParsedCommand.TapOnScreen(text)
            }
            "scroll" -> {
                val dir = obj.optString("direction", "down").lowercase()
                val mapped = when (dir) {
                    "up" -> "scroll_up"
                    "left" -> "scroll_left"
                    "right" -> "scroll_right"
                    else -> "scroll_down"
                }
                ParsedCommand.AccessibilityAction(mapped)
            }
            "system" -> {
                val act = obj.optString("action").lowercase()
                if (act.isBlank()) null else ParsedCommand.AccessibilityAction(act)
            }
            "torch" -> ParsedCommand.SetTorch(obj.optBoolean("on", true))
            "volume" -> {
                when (obj.optString("direction").lowercase()) {
                    "mute" -> ParsedCommand.AdjustVolume(-99)
                    "max" -> ParsedCommand.AdjustVolume(99)
                    "half" -> ParsedCommand.AdjustVolume(-98)
                    "down" -> ParsedCommand.AdjustVolume(-1)
                    else -> ParsedCommand.AdjustVolume(1)
                }
            }
            "media" -> ParsedCommand.MediaControl(obj.optString("action", "play"))
            "play_youtube" -> ParsedCommand.PlayYouTubeMusic(obj.optString("query", "trending music"))
            "search_web" -> ParsedCommand.SearchWeb(obj.optString("query"))
            "alarm" -> ParsedCommand.SetAlarm(
                obj.optInt("hour", 7),
                obj.optInt("minute", 0),
                obj.optString("label", "Hey Moseur Alarm")
            )
            "timer" -> ParsedCommand.SetTimer(obj.optInt("seconds", 300), "Hey Moseur Timer")
            "call" -> ParsedCommand.DialNumber(obj.optString("number"))
            "settings" -> ParsedCommand.OpenSettings(obj.optString("section", "device"))
            "read_screen" -> ParsedCommand.ReadScreen
            else -> null
        }
    }
}
