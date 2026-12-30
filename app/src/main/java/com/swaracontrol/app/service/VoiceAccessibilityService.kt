package com.swaracontrol.app.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Core AccessibilityService that performs system navigation, reliable scrolling,
 * Voice Access-style numbered button clicking, double-tap likes, text editing,
 * copy/paste, IME Enter, and safe screen reading.
 *
 * Security rule: Password fields are never automated or inspected for values.
 */
class VoiceAccessibilityService : AccessibilityService() {

    private var numberOverlay: NumberOverlayManager? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        numberOverlay = NumberOverlayManager(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Commands run on demand from voice input rather than passive event scraping.
    }

    override fun onInterrupt() {
        numberOverlay?.hide()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        numberOverlay?.hide()
        numberOverlay = null
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }

    fun goBack(): Boolean {
        numberOverlay?.hide()
        return performGlobalAction(GLOBAL_ACTION_BACK)
    }

    fun goHome(): Boolean {
        numberOverlay?.hide()
        return performGlobalAction(GLOBAL_ACTION_HOME)
    }

    fun openRecents(): Boolean {
        numberOverlay?.hide()
        return performGlobalAction(GLOBAL_ACTION_RECENTS)
    }

    fun clearAllRecents(): Boolean {
        val opened = openRecents()
        if (!opened) return false
        mainHandler.postDelayed({
            val labels = listOf("clear all", "close all", "clear", "అన్నీ తీసివేయి", "క్లియర్ ఆల్")
            for (label in labels) {
                if (clickByText(label)) break
            }
        }, 650L)
        return true
    }

    fun openNotifications(): Boolean = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)

    fun openQuickSettings(): Boolean = performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)

    fun openPowerDialog(): Boolean = performGlobalAction(GLOBAL_ACTION_POWER_DIALOG)

    fun toggleSplitScreen(): Boolean = performGlobalAction(GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN)

    fun lockScreen(): Boolean {
        numberOverlay?.hide()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        } else {
            false
        }
    }

    fun takeScreenshot(): Boolean {
        numberOverlay?.hide()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
        } else {
            false
        }
    }

    fun scroll(forward: Boolean): Boolean {
        numberOverlay?.hide()
        // Vertical gesture swipe works reliably on YouTube feed, YouTube Shorts,
        // Instagram Reels, Chrome, WhatsApp, and custom RecyclerViews.
        val gestureOk = if (forward) swipeUp() else swipeDown()
        if (gestureOk) return true

        val root = rootInActiveWindow ?: return false
        val action = if (forward) {
            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
        } else {
            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
        }
        val scrollable = findLargestVerticalScrollable(root)
        return scrollable != null && scrollable.performAction(action)
    }

    fun scrollMultiple(forward: Boolean, steps: Int = 3): Boolean {
        val first = scroll(forward)
        for (i in 1 until steps) {
            mainHandler.postDelayed({ scroll(forward) }, (i * 520L))
        }
        return first
    }

    // Use x = 0.45f so swipes stay safely away from a right-edge floating mic button.
    fun swipeUp(): Boolean = dispatchSwipe(0.45f, 0.78f, 0.45f, 0.20f, 360L)

    fun swipeDown(): Boolean = dispatchSwipe(0.45f, 0.24f, 0.45f, 0.80f, 360L)

    fun swipeLeft(): Boolean = dispatchSwipe(0.84f, 0.5f, 0.14f, 0.5f, 300L)

    fun swipeRight(): Boolean = dispatchSwipe(0.14f, 0.5f, 0.84f, 0.5f, 300L)

    fun tapAt(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
        return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
    }

    fun tapCenter(): Boolean {
        val m = resources.displayMetrics
        return tapAt(m.widthPixels * 0.5f, m.heightPixels * 0.5f)
    }

    fun doubleTapCenter(): Boolean {
        val m = resources.displayMetrics
        val cx = m.widthPixels * 0.5f
        val cy = m.heightPixels * 0.5f
        val path1 = Path().apply { moveTo(cx, cy) }
        val path2 = Path().apply { moveTo(cx, cy) }
        val stroke1 = GestureDescription.StrokeDescription(path1, 0L, 50L)
        val stroke2 = GestureDescription.StrokeDescription(path2, 130L, 50L)
        return dispatchGesture(
            GestureDescription.Builder().addStroke(stroke1).addStroke(stroke2).build(),
            null,
            null
        )
    }

    // --- Voice Access-style Numbered Screen Overlay ---

    fun isNumbersShowing(): Boolean = numberOverlay?.isShowing == true

    fun showNumbersOverlay(): Int {
        val root = rootInActiveWindow ?: return 0
        val targets = collectClickableTargets(root, maxCount = 24)
        return numberOverlay?.show(targets) ?: 0
    }

    fun hideNumbersOverlay() {
        numberOverlay?.hide()
    }

    fun clickNumber(number: Int): Boolean {
        val center = numberOverlay?.getCenterForNumber(number) ?: return false
        numberOverlay?.hide()
        // Wait 80ms so the overlay finishes detaching before dispatching the tap gesture
        mainHandler.postDelayed({ tapAt(center.first, center.second) }, 80L)
        return true
    }

    private fun collectClickableTargets(root: AccessibilityNodeInfo, maxCount: Int): List<Rect> {
        val m = resources.displayMetrics
        val screenW = m.widthPixels
        val screenH = m.heightPixels
        val results = mutableListOf<Rect>()

        fun walk(node: AccessibilityNodeInfo) {
            if (results.size >= maxCount || node.isPassword || !node.isVisibleToUser) return
            val rect = Rect()
            node.getBoundsInScreen(rect)
            val isOnScreen = rect.width() >= 28 && rect.height() >= 28 &&
                rect.left >= 0 && rect.top >= 0 &&
                rect.right <= screenW + 10 && rect.bottom <= screenH + 10
            val isInteractive = node.isClickable || node.isEditable

            if (isInteractive && isOnScreen) {
                val overlaps = results.any { existing ->
                    val dx = kotlin.math.abs(existing.centerX() - rect.centerX())
                    val dy = kotlin.math.abs(existing.centerY() - rect.centerY())
                    dx < 45 && dy < 45
                }
                if (!overlaps) {
                    results.add(rect)
                }
            }
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                walk(child)
            }
        }

        walk(root)
        return results
    }

    // --- Text & Keyboard Interaction ---

    fun clickByText(rawQuery: String): Boolean {
        val query = rawQuery.trim().lowercase()
        if (query.isEmpty()) return false
        val root = rootInActiveWindow ?: return false

        val matchedNode = findMatchingNode(root, query) ?: return false
        if (matchedNode.isPassword) return false

        numberOverlay?.hide()
        return clickNodeOrParent(matchedNode)
    }

    fun typeIntoFocusedField(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = findEditableNode(root) ?: return false
        if (target.isPassword) return false

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun clearFocusedField(): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = findEditableNode(root) ?: return false
        if (target.isPassword) return false

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "")
        }
        return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun pressEnterOnFocusedField(): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = findEditableNode(root)
        if (target != null && !target.isPassword && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (target.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)) {
                return true
            }
        }
        // Fallback: tap common Search/Send/Go button labels
        val actionLabels = listOf("search", "send", "go", "submit", "enter", "సెర్చ్", "పంపు")
        return actionLabels.any { clickByText(it) }
    }

    fun copyFromFocusedField(): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = findEditableNode(root) ?: return false
        if (target.isPassword) return false
        return target.performAction(AccessibilityNodeInfo.ACTION_COPY)
    }

    fun pasteIntoFocusedField(): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = findEditableNode(root) ?: return false
        if (target.isPassword) return false
        return target.performAction(AccessibilityNodeInfo.ACTION_PASTE)
    }

    fun readScreenSummary(maxItems: Int = 8): String {
        val root = rootInActiveWindow ?: return ""
        val snippets = LinkedHashSet<String>()

        fun walk(node: AccessibilityNodeInfo) {
            if (snippets.size >= maxItems || node.isPassword || !node.isVisibleToUser) return
            val candidate = node.text?.toString()?.trim()
                ?.takeIf { it.length in 2..60 }
                ?: node.contentDescription?.toString()?.trim()
                    ?.takeIf { it.length in 2..60 }
            if (!candidate.isNullOrBlank()) {
                snippets.add(candidate)
            }
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                walk(child)
            }
        }

        walk(root)
        return snippets.joinToString(", ")
    }

    private fun clickNodeOrParent(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 6) {
            if (current.isPassword) return false
            if (current.isClickable && current.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true
            }
            current = current.parent
            depth++
        }
        val rect = Rect()
        node.getBoundsInScreen(rect)
        return if (!rect.isEmpty) tapAt(rect.centerX().toFloat(), rect.centerY().toFloat()) else false
    }

    private fun findMatchingNode(node: AccessibilityNodeInfo, query: String): AccessibilityNodeInfo? {
        if (node.isPassword) return null

        val text = node.text?.toString()?.lowercase().orEmpty()
        val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
        val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            node.hintText?.toString()?.lowercase().orEmpty()
        } else {
            ""
        }

        if (text == query || desc == query) return node

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val match = findMatchingNode(child, query)
            if (match != null) return match
        }

        if (text.contains(query) || desc.contains(query) || hint.contains(query)) return node
        return null
    }

    private fun findLargestVerticalScrollable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val screenHeight = resources.displayMetrics.heightPixels
        var best: AccessibilityNodeInfo? = null
        var bestArea = 0L

        fun walk(current: AccessibilityNodeInfo) {
            if (current.isScrollable && current.isVisibleToUser) {
                val rect = Rect()
                current.getBoundsInScreen(rect)
                val isTallVertical = rect.height() > rect.width() && rect.height() >= (screenHeight * 0.28f)
                val area = rect.width().toLong() * rect.height().toLong()
                if (isTallVertical && area > bestArea) {
                    bestArea = area
                    best = current
                }
            }
            for (i in 0 until current.childCount) {
                val child = current.getChild(i) ?: continue
                walk(child)
            }
        }

        walk(node)
        return best
    }

    private fun findEditableNode(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val focused = node.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (focused != null && focused.isEditable) return focused
        return findAnyEditable(node)
    }

    private fun findAnyEditable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isEditable && node.isVisibleToUser) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val result = findAnyEditable(child)
            if (result != null) return result
        }
        return null
    }

    private fun dispatchSwipe(
        startXRatio: Float,
        startYRatio: Float,
        endXRatio: Float,
        endYRatio: Float,
        durationMs: Long
    ): Boolean {
        val m = resources.displayMetrics
        val path = Path().apply {
            moveTo(m.widthPixels * startXRatio, m.heightPixels * startYRatio)
            lineTo(m.widthPixels * endXRatio, m.heightPixels * endYRatio)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        return dispatchGesture(
            GestureDescription.Builder().addStroke(stroke).build(),
            null,
            null
        )
    }

    companion object {
        @Volatile
        var instance: VoiceAccessibilityService? = null
            private set

        fun isConnected(): Boolean = instance != null

        fun isEnabledInSettings(context: Context): Boolean {
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val expected = "${context.packageName}/${VoiceAccessibilityService::class.java.name}"
            val expectedShort = "${context.packageName}/.service.VoiceAccessibilityService"
            return enabledServices.split(':').any {
                it.equals(expected, ignoreCase = true) ||
                    it.equals(expectedShort, ignoreCase = true)
            }
        }

        fun isEnabled(context: Context): Boolean = isConnected() || isEnabledInSettings(context)
    }
}
