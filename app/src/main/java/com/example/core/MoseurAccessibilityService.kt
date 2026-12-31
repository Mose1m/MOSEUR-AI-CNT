package com.example.core

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.util.DisplayMetrics
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Owner-enabled Android Accessibility Service for Hey Moseur full hands-free device control.
 * Executes global system navigation, scrolling gestures, and text-targeted taps only when
 * explicitly requested by the owner. Never harvests hidden data or runs silently.
 */
class MoseurAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Intentionally passive: actions run only on explicit owner voice/UI commands.
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) {
            instance = null
            _isConnected.value = false
        }
    }

    fun goHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    fun goBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

    fun openRecents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)

    fun openNotifications(): Boolean = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)

    fun openQuickSettings(): Boolean = performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)

    fun openPowerDialog(): Boolean = performGlobalAction(GLOBAL_ACTION_POWER_DIALOG)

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

    fun scroll(down: Boolean): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        val metrics: DisplayMetrics = resources.displayMetrics
        val cx = metrics.widthPixels / 2f
        val startY = if (down) metrics.heightPixels * 0.72f else metrics.heightPixels * 0.28f
        val endY = if (down) metrics.heightPixels * 0.26f else metrics.heightPixels * 0.74f
        val path = Path().apply {
            moveTo(cx, startY)
            lineTo(cx, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 280L))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun tapByText(query: String): Boolean {
        val target = query.trim()
        if (target.isBlank()) return false
        val root = rootInActiveWindow ?: return false
        val found = findClickableNode(root, target.lowercase())
        if (found != null) {
            return found.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        }
        return false
    }

    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    fun automateWhatsAppChat(contactName: String, message: String) {
        val target = contactName.trim()
        if (target.isBlank()) return
        // Step 1: Wait for WhatsApp/WhatsApp Business UI, then tap Search icon/bar
        mainHandler.postDelayed({
            val root = rootInActiveWindow ?: return@postDelayed
            val searchNode = findClickableNodeByTokens(root, listOf("search", "খুঁজুন", "অনুসন্ধান", "chat"))
            if (searchNode != null) {
                searchNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            // Step 2: Type contact name into the search input
            mainHandler.postDelayed({
                val inputRoot = rootInActiveWindow ?: return@postDelayed
                val editable = findEditableNode(inputRoot)
                if (editable != null) {
                    val args = android.os.Bundle().apply {
                        putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, target)
                    }
                    editable.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                    editable.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                }
                // Step 3: Tap matching chat row
                mainHandler.postDelayed({
                    val resultsRoot = rootInActiveWindow ?: return@postDelayed
                    val row = findClickableNode(resultsRoot, target.lowercase())
                    row?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    // Step 4: If user also dictated a message, fill composer safely (leave Send to owner)
                    if (message.isNotBlank()) {
                        mainHandler.postDelayed({
                            val chatRoot = rootInActiveWindow ?: return@postDelayed
                            val msgBox = findEditableNode(chatRoot)
                            if (msgBox != null) {
                                val args = android.os.Bundle().apply {
                                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, message.trim())
                                }
                                msgBox.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
                            }
                        }, 900L)
                    }
                }, 1100L)
            }, 650L)
        }, 1200L)
    }

    private fun findEditableNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.isEditable && node.className?.toString()?.contains("EditText") == true) return node
        for (i in 0 until node.childCount) {
            val found = findEditableNode(node.getChild(i))
            if (found != null) return found
        }
        return null
    }

    private fun findClickableNodeByTokens(node: AccessibilityNodeInfo?, tokens: List<String>): AccessibilityNodeInfo? {
        if (node == null) return null
        val text = node.text?.toString()?.lowercase().orEmpty()
        val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
        val id = node.viewIdResourceName?.lowercase().orEmpty()
        if (tokens.any { text.contains(it) || desc.contains(it) || id.contains("menuitem_search") || id.contains("search_src_text") }) {
            var current: AccessibilityNodeInfo? = node
            while (current != null) {
                if (current.isClickable || current.isEditable) return current
                current = current.parent
            }
        }
        for (i in 0 until node.childCount) {
            val found = findClickableNodeByTokens(node.getChild(i), tokens)
            if (found != null) return found
        }
        return null
    }

    private fun findClickableNode(node: AccessibilityNodeInfo?, queryLower: String): AccessibilityNodeInfo? {
        if (node == null) return null
        val text = node.text?.toString()?.lowercase().orEmpty()
        val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
        if (text.contains(queryLower) || desc.contains(queryLower)) {
            var current: AccessibilityNodeInfo? = node
            while (current != null) {
                if (current.isClickable) return current
                current = current.parent
            }
        }
        for (i in 0 until node.childCount) {
            val childMatch = findClickableNode(node.getChild(i), queryLower)
            if (childMatch != null) return childMatch
        }
        return null
    }

    companion object {
        @Volatile
        private var instance: MoseurAccessibilityService? = null

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        fun getInstance(): MoseurAccessibilityService? = instance
    }
}
