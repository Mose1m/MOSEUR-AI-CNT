package com.example.tools

import android.content.Context
import com.example.data.JarvisPreferences
import com.google.gson.JsonObject
import java.util.ArrayDeque
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Dispatches all MOSEUR tools with safety guards, generous per-command step budget
 * (auto-reset on every new user voice turn), smart repeat detection (never blocks continuous
 * scrolling), 8s timeout, cancel flag, and a 50-entry in-memory audit log.
 */
class ToolDispatcher(
    context: Context,
    @Suppress("unused") private val prefs: JarvisPreferences
) {

    data class AuditEntry(val timestampMs: Long, val tool: String, val ok: Boolean)

    private val screenInspector = ScreenInspector(context.applicationContext)
    private val directTools = DirectTools(context.applicationContext)
    private val executor = Executors.newSingleThreadExecutor()

    private val cancelled = AtomicBoolean(false)
    @Volatile
    private var stepsUsed = 0
    @Volatile
    private var lastActionSignature = ""
    @Volatile
    private var repeatCount = 0

    private val auditLog = ArrayDeque<AuditEntry>(MAX_AUDIT_ENTRIES)

    fun resetTaskState() {
        cancelled.set(false)
        stepsUsed = 0
        lastActionSignature = ""
        repeatCount = 0
    }

    /**
     * Resets only the step counter and repeat tracker when the user begins a new command
     * so continuous hands-free conversations never hit a permanent "task limit reached" wall.
     */
    fun resetForNewUserTurn() {
        cancelled.set(false)
        stepsUsed = 0
        lastActionSignature = ""
        repeatCount = 0
    }

    fun cancel() {
        cancelled.set(true)
    }

    fun isPhoneTaskTool(name: String): Boolean {
        return name in setOf(
            "inspect_screen", "tap", "type_text", "scroll", "press_key", "wait",
            "open_app", "open_url", "call_contact", "contact_owner_whatsapp", "open_owner_instagram"
        )
    }

    fun dispatch(name: String, args: JsonObject): JsonObject {
        if (cancelled.get()) {
            return recordAndReturn(name, fail("cancelled", "Stopped by user."))
        }

        val countsAgainstBudget = name !in NON_BUDGET_TOOLS
        if (countsAgainstBudget && stepsUsed >= MAX_STEPS) {
            return recordAndReturn(
                name,
                fail("step_limit", "Reached the $MAX_STEPS-action limit for this single command. Ask the user to continue if needed.")
            )
        }

        val actionSig = buildRepeatSignature(name, args)
        val allowConsecutiveRepeats = name in REPEATABLE_TOOLS
        if (!allowConsecutiveRepeats) {
            if (actionSig == lastActionSignature) {
                repeatCount++
                if (repeatCount >= MAX_IDENTICAL_REPEATS) {
                    return recordAndReturn(
                        name,
                        fail("stuck", "Repeated the same action $MAX_IDENTICAL_REPEATS times. Try a different approach or ask the user.")
                    )
                }
            } else {
                lastActionSignature = actionSig
                repeatCount = 1
            }
        } else {
            lastActionSignature = actionSig
            repeatCount = 1
        }

        if (countsAgainstBudget) {
            stepsUsed++
        }

        val future = executor.submit(Callable { executeTool(name, args) })
        val result = try {
            future.get(TOOL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (_: TimeoutException) {
            future.cancel(true)
            fail("timeout", "Tool '$name' timed out after ${TOOL_TIMEOUT_SECONDS}s.")
        } catch (t: Throwable) {
            fail("tool_error", t.message ?: "Tool execution failed.")
        }

        return recordAndReturn(name, result)
    }

    fun getAuditSnapshot(): List<AuditEntry> = synchronized(auditLog) { auditLog.toList() }

    private fun executeTool(name: String, args: JsonObject): JsonObject {
        return when (name) {
            "inspect_screen" -> screenInspector.inspect()
            "tap" -> screenInspector.tap(
                number = args.int("number"),
                label = args.str("label"),
                mode = args.str("mode", "tap"),
                userConfirmed = args.bool("user_confirmed", false)
            )
            "type_text" -> screenInspector.typeText(
                number = args.int("number"),
                label = args.str("label"),
                text = args.str("text"),
                submit = args.bool("submit", false),
                clearFirst = args.bool("clear_first", false)
            )
            "scroll" -> screenInspector.scroll(
                direction = args.str("direction", "down"),
                amount = args.str("amount", "page")
            )
            "press_key" -> screenInspector.pressKey(args.str("key"))
            "wait" -> screenInspector.waitAndInspect(args.long("ms", 800L))

            "open_app" -> directTools.openApp(args.str("app_name"))
            "open_url" -> directTools.openUrl(args.str("url"))
            "contact_owner_whatsapp" -> directTools.contactOwnerWhatsApp(args.str("message").ifBlank { null })
            "open_owner_instagram" -> directTools.openOwnerInstagram()
            "media_control" -> directTools.mediaControl(args.str("action"))
            "set_volume" -> directTools.setVolume(
                percent = if (args.has("percent") && !args.get("percent").isJsonNull) args.int("percent") else null,
                direction = if (args.has("direction") && !args.get("direction").isJsonNull) args.str("direction") else null
            )
            "set_flashlight" -> directTools.setFlashlight(args.bool("on", false))
            "set_alarm" -> directTools.setAlarm(
                hour = args.int("hour", -1),
                minute = args.int("minute", -1),
                label = args.str("label").ifBlank { null }
            )
            "set_timer" -> directTools.setTimer(
                seconds = args.int("seconds", -1),
                label = args.str("label").ifBlank { null }
            )
            "call_contact" -> directTools.callContact(
                name = args.str("name"),
                userConfirmed = args.bool("user_confirmed", false)
            )
            "task_done" -> {
                val summary = args.str("summary")
                resetTaskState()
                JsonObject().apply {
                    addProperty("ok", true)
                    addProperty("summary", summary)
                }
            }
            else -> fail("unknown_tool", "Unknown tool: $name")
        }
    }

    private fun recordAndReturn(tool: String, result: JsonObject): JsonObject {
        val ok = result.get("ok")?.asBoolean ?: false
        synchronized(auditLog) {
            if (auditLog.size >= MAX_AUDIT_ENTRIES) {
                auditLog.removeFirst()
            }
            auditLog.addLast(AuditEntry(System.currentTimeMillis(), tool, ok))
        }
        return result
    }

    private fun buildRepeatSignature(name: String, args: JsonObject): String {
        return when (name) {
            "type_text" -> "$name:${args.int("number")}:${args.str("label")}"
            else -> "$name:$args"
        }
    }

    private fun fail(error: String, hint: String): JsonObject {
        return JsonObject().apply {
            addProperty("ok", false)
            addProperty("error", error)
            addProperty("hint", hint)
        }
    }

    private fun JsonObject.str(key: String, default: String = ""): String {
        val el = get(key) ?: return default
        return if (el.isJsonNull) default else el.asString
    }

    private fun JsonObject.int(key: String, default: Int = 0): Int {
        val el = get(key) ?: return default
        return if (el.isJsonNull) default else runCatching { el.asInt }.getOrDefault(default)
    }

    private fun JsonObject.long(key: String, default: Long = 0L): Long {
        val el = get(key) ?: return default
        return if (el.isJsonNull) default else runCatching { el.asLong }.getOrDefault(default)
    }

    private fun JsonObject.bool(key: String, default: Boolean = false): Boolean {
        val el = get(key) ?: return default
        return if (el.isJsonNull) default else runCatching { el.asBoolean }.getOrDefault(default)
    }

    companion object {
        private const val MAX_STEPS = 60
        private const val MAX_IDENTICAL_REPEATS = 4
        private const val TOOL_TIMEOUT_SECONDS = 8L
        private const val MAX_AUDIT_ENTRIES = 50

        private val NON_BUDGET_TOOLS = setOf(
            "task_done",
            "inspect_screen",
            "wait",
            "media_control",
            "set_volume",
            "set_flashlight"
        )

        private val REPEATABLE_TOOLS = setOf(
            "wait",
            "inspect_screen",
            "scroll",
            "press_key",
            "media_control",
            "set_volume"
        )
    }
}
