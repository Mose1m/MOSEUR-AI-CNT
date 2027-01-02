package com.example.core

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import android.view.KeyEvent
import com.example.model.ParsedCommand
import com.example.model.TaskExecutionState

data class ExecutionResult(
    val actionName: String,
    val target: String,
    val state: TaskExecutionState,
    val spokenReply: String,
    val evidence: String,
    val newTorchState: Boolean? = null
)

class DeviceController(private val context: Context) {

    @Volatile
    private var torchEnabled: Boolean = false

    fun isTorchOn(): Boolean = torchEnabled

    fun execute(command: ParsedCommand): ExecutionResult {
        return when (command) {
            is ParsedCommand.SetTorch -> setTorch(command.enable)
            is ParsedCommand.ToggleTorch -> setTorch(!torchEnabled)
            is ParsedCommand.SetAlarm -> setAlarm(command.hour, command.minute, command.label)
            is ParsedCommand.SetTimer -> setTimer(command.seconds, command.label)
            is ParsedCommand.OpenApp -> openApp(command.appName, command.packageCandidates)
            is ParsedCommand.DialNumber -> openDialer(command.target)
            is ParsedCommand.SendSmsDraft -> openSmsDraft(command.recipient, command.message)
            is ParsedCommand.SendEmailDraft -> openEmailDraft(command.recipient, command.subject, command.body)
            is ParsedCommand.SearchYouTube -> searchYouTube(command.query)
            is ParsedCommand.SearchWeb -> searchWeb(command.query)
            is ParsedCommand.OpenMaps -> openMaps(command.query)
            is ParsedCommand.OpenSettings -> openSettings(command.section)
            is ParsedCommand.AdjustVolume -> adjustVolume(command.direction)
            is ParsedCommand.MediaControl -> dispatchMediaKey(command.action)
            ParsedCommand.OpenCamera -> openCamera()
            is ParsedCommand.AddCalendarEvent -> addCalendarEvent(command.title, command.notes)
            is ParsedCommand.AccessibilityAction -> runAccessibilityAction(command.action)
            is ParsedCommand.TapOnScreen -> runTapOnScreen(command.query)
            is ParsedCommand.PlayYouTubeMusic -> playYouTubeMusic(command.query)
            is ParsedCommand.OpenWhatsAppChat -> openWhatsAppChat(
                command.contactOrPhone,
                command.message,
                command.preferBusiness,
                command.sendNow
            )
            is ParsedCommand.OpenChatInCurrentApp -> runOpenChatInCurrentApp(
                command.contactOrPhone,
                command.message,
                command.sendNow
            )
            is ParsedCommand.TypeMessageAndSend -> runTypeMessageAndSend(command.text, command.sendNow)
            ParsedCommand.TapSendButton -> runTapSendButton()
            ParsedCommand.ReadScreen -> runReadScreen()
            else -> ExecutionResult(
                actionName = "NOOP",
                target = "Local",
                state = TaskExecutionState.BLOCKED,
                spokenReply = "That command is handled by Cortex directly.",
                evidence = "Delegated"
            )
        }
    }

    private fun setTorch(enable: Boolean): ExecutionResult {
        return runCatching {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val cameraId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return ExecutionResult(
                actionName = "TORCH",
                target = "Flashlight",
                state = TaskExecutionState.FAILED,
                spokenReply = "No flashlight hardware detected on this device.",
                evidence = "FLASH_INFO_AVAILABLE=false"
            )
            cm.setTorchMode(cameraId, enable)
            torchEnabled = enable
            ExecutionResult(
                actionName = "TORCH",
                target = if (enable) "Flashlight ON" else "Flashlight OFF",
                state = TaskExecutionState.SUCCEEDED,
                spokenReply = if (enable) "Flashlight turned on." else "Flashlight turned off.",
                evidence = "CameraManager.setTorchMode($cameraId, $enable)",
                newTorchState = enable
            )
        }.getOrElse { e ->
            ExecutionResult(
                actionName = "TORCH",
                target = "Flashlight",
                state = TaskExecutionState.FAILED,
                spokenReply = "Could not toggle flashlight: ${e.localizedMessage ?: "hardware busy"}.",
                evidence = e.javaClass.simpleName
            )
        }
    }

    private fun setAlarm(hour: Int, minute: Int, label: String): ExecutionResult {
        val safeHour = hour.coerceIn(0, 23)
        val safeMin = minute.coerceIn(0, 59)
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, safeHour)
            putExtra(AlarmClock.EXTRA_MINUTES, safeMin)
            putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "Hey Moseur Alarm" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val labelTime = String.format("%02d:%02d", safeHour, safeMin)
        return launchIntent(intent, "SET_ALARM", "Alarm $labelTime", "Opening Clock to set alarm for $labelTime.")
    }

    private fun setTimer(seconds: Int, label: String): ExecutionResult {
        val safeSeconds = seconds.coerceAtLeast(1)
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, safeSeconds)
            putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "Hey Moseur Timer" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val minutesLabel = if (safeSeconds >= 60) "${safeSeconds / 60} min" else "$safeSeconds sec"
        return launchIntent(intent, "SET_TIMER", "Timer $minutesLabel", "Starting a $minutesLabel timer.")
    }

    fun listInstalledAppNames(maxCount: Int = 45): List<String> {
        return runCatching {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(intent, 0)
                .mapNotNull { it.loadLabel(pm)?.toString()?.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .sorted()
                .take(maxCount)
        }.getOrDefault(emptyList())
    }

    private fun findInstalledAppByName(query: String): Pair<String, String>? {
        val q = query.trim().lowercase()
        if (q.isBlank()) return null
        return runCatching {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val apps = pm.queryIntentActivities(intent, 0).mapNotNull { ri ->
                val pkg = ri.activityInfo?.packageName ?: return@mapNotNull null
                val label = ri.loadLabel(pm)?.toString()?.trim().orEmpty()
                if (label.isBlank()) null else label to pkg
            }
            apps.firstOrNull { it.first.equals(q, ignoreCase = true) }
                ?: apps.firstOrNull { it.first.lowercase().startsWith(q) }
                ?: apps.firstOrNull { it.first.lowercase().contains(q) }
                ?: apps.firstOrNull { it.second.lowercase().contains(q.replace(" ", "")) }
        }.getOrNull()
    }

    private fun openApp(appName: String, packageCandidates: List<String>): ExecutionResult {
        val pm = context.packageManager
        for (pkg in packageCandidates) {
            val launch = pm.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                return launchIntent(launch, "OPEN_APP", appName, "Opening $appName.")
            }
        }
        // Dynamic discovery: opens ANY installed app by label on Android 11+
        val dynamicMatch = findInstalledAppByName(appName)
        if (dynamicMatch != null) {
            val launch = pm.getLaunchIntentForPackage(dynamicMatch.second)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                return launchIntent(launch, "OPEN_APP", dynamicMatch.first, "Opening ${dynamicMatch.first}.")
            }
        }
        // Smart browser fallback for well-known services
        val webFallback = when (appName.lowercase()) {
            "youtube" -> "https://m.youtube.com"
            "gmail" -> "https://mail.google.com"
            "maps" -> "https://maps.google.com"
            "github" -> "https://github.com"
            "instagram" -> "https://instagram.com"
            "facebook" -> "https://facebook.com"
            else -> null
        }
        if (webFallback != null) {
            val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(webFallback)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return launchIntent(webIntent, "OPEN_APP_WEB", appName, "$appName app not found — opening in browser.")
        }
        return ExecutionResult(
            actionName = "OPEN_APP",
            target = appName,
            state = TaskExecutionState.BLOCKED,
            spokenReply = "$appName is not installed on this device.",
            evidence = "No launch intent for $appName / ${packageCandidates.joinToString()}"
        )
    }

    private fun openDialer(target: String): ExecutionResult {
        val digits = target.filter { it.isDigit() || it == '+' }
        val uri = if (digits.isNotEmpty()) Uri.parse("tel:$digits") else Uri.parse("tel:")
        val intent = Intent(Intent.ACTION_DIAL, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val spoken = if (digits.isNotEmpty()) "Opening dialer for $digits." else "Opening phone dialer."
        return launchIntent(intent, "DIAL_HANDOFF", digits.ifEmpty { "Dialer" }, spoken)
    }

    private fun openSmsDraft(recipient: String, message: String): ExecutionResult {
        val uri = Uri.parse("smsto:${recipient.trim()}")
        val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
            putExtra("sms_body", message)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntent(intent, "SMS_DRAFT", recipient.ifBlank { "SMS Draft" }, "Message draft ready. Review and tap send.")
    }

    fun openEmailDraft(recipient: String, subject: String, body: String): ExecutionResult {
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:")
            if (recipient.isNotBlank()) putExtra(Intent.EXTRA_EMAIL, arrayOf(recipient))
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntent(intent, "EMAIL_DRAFT", recipient.ifBlank { "Email Draft" }, "Email draft prepared. It will not be sent automatically.")
    }

    private fun searchYouTube(query: String): ExecutionResult {
        val q = query.trim()
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(q)}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntent(intent, "YOUTUBE_SEARCH", q, "Searching YouTube for $q.")
    }

    private fun searchWeb(query: String): ExecutionResult {
        val q = query.trim()
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=${Uri.encode(q)}")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntent(intent, "WEB_SEARCH", q, "Searching Google for $q.")
    }

    private fun openMaps(query: String): ExecutionResult {
        val uri = if (query.isBlank()) Uri.parse("geo:0,0") else Uri.parse("geo:0,0?q=${Uri.encode(query)}")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val spoken = if (query.isBlank()) "Opening Maps." else "Searching Maps for $query."
        return launchIntent(intent, "MAPS", query.ifBlank { "Maps" }, spoken)
    }

    private fun openSettings(section: String): ExecutionResult {
        val action = when (section.lowercase()) {
            "wifi", "wi-fi", "internet" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS
            "bluetooth", "bt" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "volume", "sound" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_VOLUME else Settings.ACTION_SOUND_SETTINGS
            "display", "brightness" -> Settings.ACTION_DISPLAY_SETTINGS
            "battery" -> Intent.ACTION_POWER_USAGE_SUMMARY
            "accessibility" -> Settings.ACTION_ACCESSIBILITY_SETTINGS
            "apps" -> Settings.ACTION_APPLICATION_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        return launchIntent(intent, "SETTINGS", section, "Opening $section settings.")
    }

    private fun adjustVolume(direction: Int): ExecutionResult {
        return runCatching {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            when (direction) {
                -99 -> {
                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, 0, AudioManager.FLAG_SHOW_UI)
                    ExecutionResult("VOLUME", "Muted", TaskExecutionState.SUCCEEDED, "Media volume muted.", "STREAM_MUSIC=0")
                }
                99 -> {
                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, max, AudioManager.FLAG_SHOW_UI)
                    ExecutionResult("VOLUME", "Max", TaskExecutionState.SUCCEEDED, "Media volume set to maximum.", "STREAM_MUSIC=$max")
                }
                -98 -> {
                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, (max / 2).coerceAtLeast(1), AudioManager.FLAG_SHOW_UI)
                    ExecutionResult("VOLUME", "50%", TaskExecutionState.SUCCEEDED, "Media volume set to fifty percent.", "STREAM_MUSIC=${max / 2}")
                }
                else -> {
                    val adjust = when {
                        direction > 0 -> AudioManager.ADJUST_RAISE
                        direction < 0 -> AudioManager.ADJUST_LOWER
                        else -> AudioManager.ADJUST_SAME
                    }
                    repeat(2) {
                        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, adjust, AudioManager.FLAG_SHOW_UI)
                    }
                    val current = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
                    val label = when {
                        direction > 0 -> "Volume raised to $current/$max."
                        direction < 0 -> "Volume lowered to $current/$max."
                        else -> "Media volume is $current/$max."
                    }
                    ExecutionResult("VOLUME", "$current/$max", TaskExecutionState.SUCCEEDED, label, "AudioManager.STREAM_MUSIC=$current/$max")
                }
            }
        }.getOrElse { e ->
            ExecutionResult("VOLUME", "Audio", TaskExecutionState.FAILED, "Could not adjust volume.", e.javaClass.simpleName)
        }
    }

    private fun dispatchMediaKey(action: String): ExecutionResult {
        val keyCode = when (action.lowercase()) {
            "next" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous", "prev" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "play" -> KeyEvent.KEYCODE_MEDIA_PLAY
            else -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        return runCatching {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
            ExecutionResult("MEDIA_CONTROL", action, TaskExecutionState.SUCCEEDED, "Media command '$action' sent.", "KeyEvent=$keyCode")
        }.getOrElse { e ->
            ExecutionResult("MEDIA_CONTROL", action, TaskExecutionState.FAILED, "Could not control media playback.", e.javaClass.simpleName)
        }
    }

    private fun openCamera(): ExecutionResult {
        val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntent(intent, "OPEN_CAMERA", "Camera", "Opening Camera.")
    }

    private fun addCalendarEvent(title: String, notes: String): ExecutionResult {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title.ifBlank { "Hey Moseur Block" })
            if (notes.isNotBlank()) putExtra(CalendarContract.Events.DESCRIPTION, notes)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntent(intent, "CALENDAR_DRAFT", title, "Opening Calendar to add '$title'.")
    }

    private fun playYouTubeMusic(query: String): ExecutionResult {
        val q = query.trim().ifBlank { "trending music" }
        val intent = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
            putExtra(android.app.SearchManager.QUERY, q)
            setPackage("com.google.android.youtube")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                return ExecutionResult("PLAY_MUSIC", q, TaskExecutionState.SUCCEEDED, "Playing '$q' on YouTube.", "MEDIA_PLAY_FROM_SEARCH")
            }
        }
        return searchYouTube(q)
    }

    private fun openWhatsAppChat(
        contactOrPhone: String,
        message: String,
        preferBusiness: Boolean,
        sendNow: Boolean
    ): ExecutionResult {
        val pm = context.packageManager
        val candidates = if (preferBusiness) {
            listOf("com.whatsapp.w4b", "com.whatsapp")
        } else {
            listOf("com.whatsapp", "com.whatsapp.w4b")
        }
        val installedPkg = candidates.firstOrNull { pm.getLaunchIntentForPackage(it) != null }
        val appLabel = if (installedPkg == "com.whatsapp.w4b") "WhatsApp Business" else "WhatsApp"

        if (installedPkg == null) {
            return ExecutionResult(
                actionName = "WHATSAPP_CHAT",
                target = if (preferBusiness) "WhatsApp Business" else "WhatsApp",
                state = TaskExecutionState.BLOCKED,
                spokenReply = "Neither WhatsApp Business nor WhatsApp is installed on this phone.",
                evidence = "No launch intent for com.whatsapp / com.whatsapp.w4b"
            )
        }

        val digits = contactOrPhone.filter { it.isDigit() || it == '+' }
        if (digits.length >= 8) {
            val encodedMsg = if (message.isNotBlank()) "&text=${Uri.encode(message)}" else ""
            val url = "https://api.whatsapp.com/send?phone=${digits.removePrefix("+")}$encodedMsg"
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                setPackage(installedPkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val launchRes = launchIntent(intent, "WHATSAPP_CHAT", "$appLabel • $digits", "Opening chat with $digits in $appLabel.")
            if (launchRes.state == TaskExecutionState.SUCCEEDED && sendNow && message.isNotBlank()) {
                val acc = MoseurAccessibilityService.getInstance()
                acc?.automateWhatsAppChat("", message, sendNow = true)
            }
            return launchRes
        }

        val launch = pm.getLaunchIntentForPackage(installedPkg)!!.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val launchRes = launchIntent(launch, "WHATSAPP_CHAT", "$appLabel • $contactOrPhone", "Opening $appLabel…")
        if (launchRes.state == TaskExecutionState.SUCCEEDED && (contactOrPhone.isNotBlank() || message.isNotBlank())) {
            val acc = MoseurAccessibilityService.getInstance()
            if (acc != null) {
                acc.automateWhatsAppChat(contactOrPhone, message, sendNow = sendNow)
                val msgNote = when {
                    message.isNotBlank() && sendNow -> " and sending '$message'"
                    message.isNotBlank() -> " and typing '$message'"
                    else -> ""
                }
                return ExecutionResult(
                    actionName = "WHATSAPP_CHAT",
                    target = "$appLabel • ${contactOrPhone.ifBlank { "Current Chat" }}",
                    state = TaskExecutionState.SUCCEEDED,
                    spokenReply = "Opening $appLabel, searching for $contactOrPhone$msgNote.",
                    evidence = "Accessibility automation triggered on $installedPkg (sendNow=$sendNow)"
                )
            } else {
                return ExecutionResult(
                    actionName = "WHATSAPP_CHAT",
                    target = "$appLabel • $contactOrPhone",
                    state = TaskExecutionState.SUCCEEDED,
                    spokenReply = "Opened $appLabel. Enable Accessibility Control in System tab for auto chat search & message sending.",
                    evidence = "Launched $installedPkg (Accessibility off)"
                )
            }
        }
        return launchRes
    }

    private fun runOpenChatInCurrentApp(contactOrPhone: String, message: String, sendNow: Boolean): ExecutionResult {
        val acc = MoseurAccessibilityService.getInstance()
            ?: return ExecutionResult(
                actionName = "OPEN_CHAT",
                target = contactOrPhone,
                state = TaskExecutionState.BLOCKED,
                spokenReply = "Enable Accessibility Control in System tab to open chats hands-free.",
                evidence = "Accessibility off"
            )
        acc.openChatInCurrentApp(contactOrPhone, message, sendNow)
        val note = when {
            message.isNotBlank() && sendNow -> " and sending '$message'"
            message.isNotBlank() -> " and typing '$message'"
            else -> ""
        }
        return ExecutionResult(
            actionName = "OPEN_CHAT",
            target = contactOrPhone,
            state = TaskExecutionState.SUCCEEDED,
            spokenReply = "Opening chat with $contactOrPhone$note.",
            evidence = "openChatInCurrentApp(${acc.getActivePackage()})"
        )
    }

    private fun runTypeMessageAndSend(text: String, sendNow: Boolean): ExecutionResult {
        val acc = MoseurAccessibilityService.getInstance()
            ?: return ExecutionResult(
                actionName = "TYPE_MESSAGE",
                target = text.take(24),
                state = TaskExecutionState.BLOCKED,
                spokenReply = "Enable Accessibility Control in System tab to type and send messages.",
                evidence = "Accessibility off"
            )
        val ok = acc.typeTextIntoFocusedOrVisible(text, submitAfter = sendNow, preferMessageBox = true)
        return ExecutionResult(
            actionName = if (sendNow) "TYPE_AND_SEND" else "TYPE_TEXT",
            target = text.take(28),
            state = if (ok) TaskExecutionState.SUCCEEDED else TaskExecutionState.FAILED,
            spokenReply = when {
                ok && sendNow -> "Typed and sending message: $text."
                ok -> "Typed: $text."
                else -> "Could not find a message box on this screen. Open a chat first."
            },
            evidence = "typeTextIntoFocusedOrVisible(sendNow=$sendNow)=$ok"
        )
    }

    private fun runTapSendButton(): ExecutionResult {
        val acc = MoseurAccessibilityService.getInstance()
            ?: return ExecutionResult(
                actionName = "TAP_SEND",
                target = "Send",
                state = TaskExecutionState.BLOCKED,
                spokenReply = "Enable Accessibility Control in System tab to press Send.",
                evidence = "Accessibility off"
            )
        val ok = acc.clickSendButton()
        return ExecutionResult(
            actionName = "TAP_SEND",
            target = "Send Button",
            state = if (ok) TaskExecutionState.SUCCEEDED else TaskExecutionState.FAILED,
            spokenReply = if (ok) "Message sent." else "Could not find the Send button on this screen.",
            evidence = "clickSendButton()=$ok"
        )
    }

    private fun runReadScreen(): ExecutionResult {
        val acc = MoseurAccessibilityService.getInstance()
            ?: return ExecutionResult(
                actionName = "READ_SCREEN",
                target = "Screen",
                state = TaskExecutionState.BLOCKED,
                spokenReply = "Enable Accessibility Control in System tab to read the screen.",
                evidence = "Accessibility off"
            )
        val snap = acc.readScreenSnapshot(maxItems = 18)
        val appName = snap.packageName.substringAfterLast('.').ifBlank { "this screen" }
        val summary = if (snap.visibleLabels.isEmpty()) {
            "I see $appName open, with no readable text buttons."
        } else {
            "On $appName, I see: ${snap.visibleLabels.take(8).joinToString(", ")}."
        }
        return ExecutionResult(
            actionName = "READ_SCREEN",
            target = snap.packageName,
            state = TaskExecutionState.SUCCEEDED,
            spokenReply = summary,
            evidence = "${snap.visibleLabels.size} nodes read"
        )
    }

    private fun runAccessibilityAction(action: String): ExecutionResult {
        val service = MoseurAccessibilityService.getInstance()
            ?: return ExecutionResult(
                actionName = "ACCESSIBILITY",
                target = action,
                state = TaskExecutionState.BLOCKED,
                spokenReply = "Enable Moseur Accessibility Service in System tab first.",
                evidence = "Service not enabled"
            )
        val ok = when (action) {
            "home" -> service.goHome()
            "back" -> service.goBack()
            "recents" -> service.openRecents()
            "notifications" -> service.openNotifications()
            "quick_settings" -> service.openQuickSettings()
            "power_dialog" -> service.openPowerDialog()
            "split_screen" -> service.toggleSplitScreen()
            "screenshot" -> service.takeScreenshot()
            "lock" -> service.lockScreen()
            "scroll_down" -> service.scrollDirection("down")
            "scroll_up" -> service.scrollDirection("up")
            "scroll_left" -> service.scrollDirection("left")
            "scroll_right" -> service.scrollDirection("right")
            else -> false
        }
        return ExecutionResult(
            actionName = "ACCESSIBILITY_${action.uppercase()}",
            target = action,
            state = if (ok) TaskExecutionState.SUCCEEDED else TaskExecutionState.FAILED,
            spokenReply = if (ok) "Done: $action." else "Could not perform $action on this Android version.",
            evidence = "MoseurAccessibilityService.$action()=$ok"
        )
    }

    private fun runTapOnScreen(query: String): ExecutionResult {
        val service = MoseurAccessibilityService.getInstance()
            ?: return ExecutionResult(
                actionName = "TAP_TEXT",
                target = query,
                state = TaskExecutionState.BLOCKED,
                spokenReply = "Enable Moseur Accessibility Service in System tab to tap buttons.",
                evidence = "Service not enabled"
            )
        val ok = service.tapByText(query)
        return ExecutionResult(
            actionName = "TAP_TEXT",
            target = query,
            state = if (ok) TaskExecutionState.SUCCEEDED else TaskExecutionState.FAILED,
            spokenReply = if (ok) "Tapped '$query'." else "Could not find clickable '$query' on screen.",
            evidence = "tapByText($query)=$ok"
        )
    }

    fun openAccessibilitySettings(): ExecutionResult {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntent(intent, "OPEN_ACCESSIBILITY", "Accessibility Settings", "Enable Hey Moseur in Accessibility Settings.")
    }

    fun openBatteryOptimizationSettings(): ExecutionResult {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntent(intent, "BATTERY_OPT", "Background Keep-Alive", "Allow background running without battery restrictions.")
    }

    fun shareText(title: String, content: String): ExecutionResult {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, content)
        }
        val chooser = Intent.createChooser(intent, title).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntent(chooser, "SHARE_EXPORT", title, "Share sheet opened for $title.")
    }

    private fun launchIntent(intent: Intent, actionName: String, target: String, successReply: String): ExecutionResult {
        return runCatching {
            val resolved = intent.resolveActivity(context.packageManager)
            if (resolved == null) {
                ExecutionResult(
                    actionName = actionName,
                    target = target,
                    state = TaskExecutionState.BLOCKED,
                    spokenReply = "No compatible app found for $target.",
                    evidence = "resolveActivity returned null"
                )
            } else {
                context.startActivity(intent)
                ExecutionResult(
                    actionName = actionName,
                    target = target,
                    state = TaskExecutionState.SUCCEEDED,
                    spokenReply = successReply,
                    evidence = "Launched ${resolved.packageName}"
                )
            }
        }.getOrElse { e ->
            ExecutionResult(
                actionName = actionName,
                target = target,
                state = TaskExecutionState.FAILED,
                spokenReply = "Could not launch $target.",
                evidence = e.localizedMessage ?: e.javaClass.simpleName
            )
        }
    }
}
