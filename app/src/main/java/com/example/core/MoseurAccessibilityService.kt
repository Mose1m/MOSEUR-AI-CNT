package com.example.core

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ScreenSnapshot(
    val packageName: String,
    val visibleLabels: List<String>,
    val hasEditableField: Boolean,
    val hasSendButton: Boolean
) {
    fun toCompactPrompt(): String {
        val labels = visibleLabels.take(28).joinToString(" | ")
        return "foreground_app=$packageName; has_text_box=$hasEditableField; has_send_btn=$hasSendButton; visible=[$labels]"
    }
}

/**
 * Owner-enabled Android Accessibility Service for Hey Moseur Jarvis-grade hands-free control.
 * Supports:
 * - Global actions (Home, Back, Recents, Notifications, Quick Settings, Screenshot, Lock, Split Screen)
 * - Directional swipes (up/down/left/right)
 * - 3-tier text/description tap + coordinate gesture tap fallback
 * - Reliable typing into focused/message EditText (ACTION_SET_TEXT + clipboard paste fallback)
 * - Send button detection & click (WhatsApp, WhatsApp Business, Telegram, Instagram, SMS)
 * - Smart polling chat search -> open chat -> type message -> optional auto-send
 * - Live foreground package & screen snapshot for AI Agent tool decisions
 */
class MoseurAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString().orEmpty()
        if (pkg.isNotBlank() && pkg != packageName && event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            _currentForegroundPackage.value = pkg
        }
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        mainHandler.removeCallbacksAndMessages(null)
        if (instance === this) {
            instance = null
            _isConnected.value = false
        }
    }

    fun getActivePackage(): String {
        return rootInActiveWindow?.packageName?.toString()
            ?.takeIf { it.isNotBlank() }
            ?: _currentForegroundPackage.value
    }

    fun goHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    fun goBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

    fun openRecents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)

    fun openNotifications(): Boolean = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)

    fun openQuickSettings(): Boolean = performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)

    fun openPowerDialog(): Boolean = performGlobalAction(GLOBAL_ACTION_POWER_DIALOG)

    fun toggleSplitScreen(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            performGlobalAction(GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)
        } else false
    }

    fun takeScreenshot(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
        } else false
    }

    fun lockScreen(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        } else false
    }

    fun scroll(down: Boolean): Boolean = scrollDirection(if (down) "down" else "up")

    fun scrollDirection(direction: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        val metrics: DisplayMetrics = resources.displayMetrics
        val w = metrics.widthPixels.toFloat()
        val h = metrics.heightPixels.toFloat()
        val path = Path()
        when (direction.lowercase()) {
            "down" -> {
                path.moveTo(w * 0.5f, h * 0.75f)
                path.lineTo(w * 0.5f, h * 0.24f)
            }
            "up" -> {
                path.moveTo(w * 0.5f, h * 0.26f)
                path.lineTo(w * 0.5f, h * 0.76f)
            }
            "left" -> {
                path.moveTo(w * 0.80f, h * 0.5f)
                path.lineTo(w * 0.20f, h * 0.5f)
            }
            "right" -> {
                path.moveTo(w * 0.20f, h * 0.5f)
                path.lineTo(w * 0.80f, h * 0.5f)
            }
            else -> {
                path.moveTo(w * 0.5f, h * 0.75f)
                path.lineTo(w * 0.5f, h * 0.24f)
            }
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 280L))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun dispatchTapAt(x: Float, y: Float): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 65L))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun clickNode(node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 6) {
            if (current.isClickable && current.isEnabled) {
                if (current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
            }
            current = current.parent
            depth++
        }
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        if (!bounds.isEmpty && bounds.centerX() > 0 && bounds.centerY() > 0) {
            return dispatchTapAt(bounds.centerX().toFloat(), bounds.centerY().toFloat())
        }
        return false
    }

    fun tapByText(query: String): Boolean {
        val target = query.trim().lowercase()
        if (target.isBlank()) return false
        val root = rootInActiveWindow ?: return false
        val allNodes = mutableListOf<AccessibilityNodeInfo>()
        collectNodes(root, allNodes)

        val exact = allNodes.firstOrNull { nodeMatchesExact(it, target) }
        if (exact != null) return clickNode(exact)

        val starts = allNodes.firstOrNull { nodeStartsWith(it, target) }
        if (starts != null) return clickNode(starts)

        val contains = allNodes.firstOrNull { nodeContains(it, target) }
        if (contains != null) return clickNode(contains)

        return false
    }

    fun readScreenSnapshot(maxItems: Int = 35): ScreenSnapshot {
        val root = rootInActiveWindow
            ?: return ScreenSnapshot(getActivePackage(), emptyList(), hasEditableField = false, hasSendButton = false)
        val allNodes = mutableListOf<AccessibilityNodeInfo>()
        collectNodes(root, allNodes)
        val labels = LinkedHashSet<String>()
        var hasEditable = false
        var hasSend = false
        for (node in allNodes) {
            if (isEditableInput(node)) hasEditable = true
            if (isSendButtonCandidate(node)) hasSend = true
            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            if (text.isNotBlank() && text.length <= 60) labels.add(text)
            else if (desc.isNotBlank() && desc.length <= 60 && (node.isClickable || node.isLongClickable)) labels.add(desc)
            if (labels.size >= maxItems) break
        }
        return ScreenSnapshot(
            packageName = root.packageName?.toString().orEmpty().ifBlank { getActivePackage() },
            visibleLabels = labels.toList(),
            hasEditableField = hasEditable,
            hasSendButton = hasSend
        )
    }

    fun typeTextIntoFocusedOrVisible(
        text: String,
        submitAfter: Boolean,
        preferMessageBox: Boolean = true,
        onComplete: ((Boolean) -> Unit)? = null
    ): Boolean {
        val clean = text.trim()
        if (clean.isBlank()) {
            onComplete?.invoke(false)
            return false
        }
        val root = rootInActiveWindow ?: run {
            onComplete?.invoke(false)
            return false
        }
        val editables = mutableListOf<AccessibilityNodeInfo>()
        collectEditables(root, editables)
        val targetNode = when {
            editables.isEmpty() -> null
            preferMessageBox -> {
                // Prefer focused or non-search message composer (usually bottom-most EditText on screen)
                editables.firstOrNull { it.isFocused && !isSearchInput(it) }
                    ?: editables.filterNot { isSearchInput(it) }.maxByOrNull { nodeCenterY(it) }
                    ?: editables.firstOrNull { it.isFocused }
                    ?: editables.last()
            }
            else -> editables.firstOrNull { it.isFocused } ?: editables.first()
        }
        if (targetNode == null) {
            onComplete?.invoke(false)
            return false
        }
        val typed = setTextOnNode(targetNode, clean)
        if (!typed) {
            onComplete?.invoke(false)
            return false
        }
        if (submitAfter) {
            // WhatsApp/WA Business swaps the mic button to Send icon right after text is entered (~200-400ms)
            pollForSendAndClick(attempt = 0, maxAttempts = 6) { sent ->
                onComplete?.invoke(sent)
            }
        } else {
            onComplete?.invoke(true)
        }
        return true
    }

    fun clickSendButton(): Boolean {
        val root = rootInActiveWindow ?: return false
        val allNodes = mutableListOf<AccessibilityNodeInfo>()
        collectNodes(root, allNodes)
        val sendNode = allNodes.firstOrNull { isSendButtonCandidate(it) }
        return if (sendNode != null) clickNode(sendNode) else false
    }

    private fun pollForSendAndClick(attempt: Int, maxAttempts: Int, onDone: (Boolean) -> Unit) {
        mainHandler.postDelayed({
            if (clickSendButton()) {
                onDone(true)
            } else if (attempt < maxAttempts) {
                pollForSendAndClick(attempt + 1, maxAttempts, onDone)
            } else {
                onDone(false)
            }
        }, if (attempt == 0) 320L else 280L)
    }

    private fun setTextOnNode(node: AccessibilityNodeInfo, text: String): Boolean {
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) {
            return true
        }
        // Fallback: clipboard paste for apps that reject direct ACTION_SET_TEXT
        return runCatching {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("moseur_input", text))
            node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        }.getOrDefault(false)
    }

    /**
     * Works inside WhatsApp, WhatsApp Business, Telegram, Instagram, Messenger, or any chat list app.
     * Polls every 350ms so slower devices still succeed reliably.
     */
    fun openChatInCurrentApp(
        contactName: String,
        message: String = "",
        sendNow: Boolean = false
    ) {
        val target = contactName.trim()
        if (target.isBlank()) {
            if (message.isNotBlank()) {
                typeTextIntoFocusedOrVisible(message, submitAfter = sendNow, preferMessageBox = true)
            }
            return
        }
        // Step 1: Wait until search icon or search box appears, then tap it
        pollStep(attempt = 0, maxAttempts = 10, intervalMs = 350L) {
            val root = rootInActiveWindow ?: return@pollStep false
            val existingSearch = findSearchInput(root)
            if (existingSearch != null) {
                return@pollStep true
            }
            val searchBtn = findSearchTrigger(root)
            if (searchBtn != null) {
                return@pollStep clickNode(searchBtn)
            }
            false
        }.onSuccess {
            // Step 2: Type contact name into the search box
            pollStep(attempt = 0, maxAttempts = 10, intervalMs = 300L) {
                val root = rootInActiveWindow ?: return@pollStep false
                val searchBox = findSearchInput(root) ?: findFirstEditable(root) ?: return@pollStep false
                setTextOnNode(searchBox, target)
            }.onSuccess {
                // Step 3: Tap the matching chat row (excluding search input itself)
                mainHandler.postDelayed({
                    pollStep(attempt = 0, maxAttempts = 12, intervalMs = 350L) {
                        val root = rootInActiveWindow ?: return@pollStep false
                        val row = findContactRow(root, target.lowercase()) ?: return@pollStep false
                        clickNode(row)
                    }.onSuccess {
                        // Step 4: If user also dictated a message, type it and optionally tap Send!
                        if (message.isNotBlank()) {
                            mainHandler.postDelayed({
                                pollStep(attempt = 0, maxAttempts = 10, intervalMs = 350L) {
                                    val root = rootInActiveWindow ?: return@pollStep false
                                    val composer = findMessageComposer(root) ?: return@pollStep false
                                    setTextOnNode(composer, message.trim())
                                }.onSuccess {
                                    if (sendNow) {
                                        pollForSendAndClick(attempt = 0, maxAttempts = 7) {}
                                    }
                                }
                            }, 450L)
                        }
                    }
                }, 550L)
            }
        }
    }

    fun automateWhatsAppChat(contactName: String, message: String, sendNow: Boolean = false) {
        val target = contactName.trim()
        // Wait for WhatsApp or WhatsApp Business to actually arrive on screen first
        pollStep(attempt = 0, maxAttempts = 14, intervalMs = 300L) {
            val pkg = getActivePackage()
            pkg == "com.whatsapp" || pkg == "com.whatsapp.w4b"
        }.onSuccess {
            mainHandler.postDelayed({
                if (target.isBlank() && message.isNotBlank()) {
                    typeTextIntoFocusedOrVisible(message, submitAfter = sendNow, preferMessageBox = true)
                } else {
                    openChatInCurrentApp(target, message, sendNow)
                }
            }, 400L)
        }
    }

    private fun pollStep(
        attempt: Int,
        maxAttempts: Int,
        intervalMs: Long,
        check: () -> Boolean
    ): PollChain {
        val chain = PollChain()
        fun run(idx: Int) {
            val ok = runCatching { check() }.getOrDefault(false)
            if (ok) {
                chain.triggerSuccess()
            } else if (idx < maxAttempts) {
                mainHandler.postDelayed({ run(idx + 1) }, intervalMs)
            }
        }
        mainHandler.postDelayed({ run(attempt) }, 120L)
        return chain
    }

    private class PollChain {
        private var callback: (() -> Unit)? = null
        private var succeeded = false
        fun onSuccess(block: () -> Unit): PollChain {
            callback = block
            if (succeeded) block()
            return this
        }
        fun triggerSuccess() {
            succeeded = true
            callback?.invoke()
        }
    }

    private fun findSearchTrigger(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val all = mutableListOf<AccessibilityNodeInfo>()
        collectNodes(root, all)
        val tokens = listOf("search", "খুঁজুন", "অনুসন্ধান", "खोजें")
        return all.firstOrNull { node ->
            val id = node.viewIdResourceName?.lowercase().orEmpty()
            val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
            val text = node.text?.toString()?.lowercase().orEmpty()
            id.contains("menuitem_search") ||
                id.contains("search_bar") ||
                id.contains("search_icon") ||
                id.contains("my_search_bar") ||
                tokens.any { desc == it || text == it || (desc.contains(it) && desc.length <= 24) }
        }
    }

    private fun findSearchInput(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val editables = mutableListOf<AccessibilityNodeInfo>()
        collectEditables(root, editables)
        return editables.firstOrNull { isSearchInput(it) }
    }

    private fun findFirstEditable(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val editables = mutableListOf<AccessibilityNodeInfo>()
        collectEditables(root, editables)
        return editables.firstOrNull()
    }

    private fun findMessageComposer(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val editables = mutableListOf<AccessibilityNodeInfo>()
        collectEditables(root, editables)
        return editables.firstOrNull { node ->
            val id = node.viewIdResourceName?.lowercase().orEmpty()
            !isSearchInput(node) && (id.contains("entry") || id.contains("message") || id.contains("composer") || id.contains("chat"))
        } ?: editables.filterNot { isSearchInput(it) }.maxByOrNull { nodeCenterY(it) }
    }

    private fun findContactRow(root: AccessibilityNodeInfo, targetLower: String): AccessibilityNodeInfo? {
        val all = mutableListOf<AccessibilityNodeInfo>()
        collectNodes(root, all)
        val metrics = resources.displayMetrics
        val minY = (metrics.heightPixels * 0.13f).toInt()
        val candidates = all.filter { node ->
            if (isEditableInput(node) || isSearchInput(node)) return@filter false
            val bounds = Rect()
            node.getBoundsInScreen(bounds)
            if (bounds.centerY() < minY) return@filter false
            val text = node.text?.toString()?.lowercase()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.lowercase()?.trim().orEmpty()
            if (text.isBlank() && desc.isBlank()) return@filter false
            text.contains(targetLower) || desc.contains(targetLower)
        }
        return candidates.firstOrNull { node ->
            val text = node.text?.toString()?.lowercase()?.trim().orEmpty()
            val id = node.viewIdResourceName?.lowercase().orEmpty()
            text == targetLower || id.contains("contact_name") || id.contains("row_contact") || id.contains("conversations_row_contact_name")
        } ?: candidates.firstOrNull()
    }

    private fun isEditableInput(node: AccessibilityNodeInfo): Boolean {
        val cls = node.className?.toString().orEmpty()
        return node.isEditable || cls.contains("EditText", ignoreCase = true)
    }

    private fun isSearchInput(node: AccessibilityNodeInfo): Boolean {
        val id = node.viewIdResourceName?.lowercase().orEmpty()
        val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) node.hintText?.toString()?.lowercase().orEmpty() else ""
        val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
        return id.contains("search") || hint.contains("search") || hint.contains("খুঁজুন") || desc.contains("search")
    }

    private fun isSendButtonCandidate(node: AccessibilityNodeInfo): Boolean {
        val id = node.viewIdResourceName?.lowercase().orEmpty()
        val desc = node.contentDescription?.toString()?.lowercase()?.trim().orEmpty()
        val text = node.text?.toString()?.lowercase()?.trim().orEmpty()
        val combined = "$id $desc $text"
        if (combined.contains("voice") || combined.contains("audio") || combined.contains("mic") || combined.contains("record")) {
            return false
        }
        val idMatch = id.endsWith(":id/send") || id.contains("send_btn") || id.contains("send_button") ||
            id.contains("composer_send") || id.contains("conversation_send") || id.contains("chat_send")
        val labelMatch = desc == "send" || text == "send" || desc == "পাঠান" || desc == "পাঠাও" ||
            text == "পাঠান" || desc == "भेजें" || text == "भेजें" || desc.contains("send message")
        return (idMatch || labelMatch) && node.isEnabled
    }

    private fun nodeMatchesExact(node: AccessibilityNodeInfo, targetLower: String): Boolean {
        val text = node.text?.toString()?.lowercase()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.lowercase()?.trim().orEmpty()
        return text == targetLower || desc == targetLower
    }

    private fun nodeStartsWith(node: AccessibilityNodeInfo, targetLower: String): Boolean {
        val text = node.text?.toString()?.lowercase()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.lowercase()?.trim().orEmpty()
        return text.startsWith(targetLower) || desc.startsWith(targetLower)
    }

    private fun nodeContains(node: AccessibilityNodeInfo, targetLower: String): Boolean {
        val text = node.text?.toString()?.lowercase()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.lowercase()?.trim().orEmpty()
        return text.contains(targetLower) || desc.contains(targetLower)
    }

    private fun nodeCenterY(node: AccessibilityNodeInfo): Int {
        val r = Rect()
        node.getBoundsInScreen(r)
        return r.centerY()
    }

    private fun collectEditables(node: AccessibilityNodeInfo?, out: MutableList<AccessibilityNodeInfo>) {
        if (node == null) return
        if (isEditableInput(node)) out.add(node)
        for (i in 0 until node.childCount) {
            collectEditables(node.getChild(i), out)
        }
    }

    private fun collectNodes(node: AccessibilityNodeInfo?, out: MutableList<AccessibilityNodeInfo>, limit: Int = 260) {
        if (node == null || out.size >= limit) return
        out.add(node)
        for (i in 0 until node.childCount) {
            if (out.size >= limit) return
            collectNodes(node.getChild(i), out, limit)
        }
    }

    companion object {
        @Volatile
        private var instance: MoseurAccessibilityService? = null

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _currentForegroundPackage = MutableStateFlow("")
        val currentForegroundPackage: StateFlow<String> = _currentForegroundPackage.asStateFlow()

        fun getInstance(): MoseurAccessibilityService? = instance
    }
}
