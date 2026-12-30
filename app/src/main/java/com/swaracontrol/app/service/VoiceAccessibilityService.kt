package com.swaracontrol.app.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Core AccessibilityService that performs system navigation, scrolling,
 * swipe gestures, clicking UI elements by visible text, and typing text.
 *
 * Security rule: Password fields are never automated or inspected for values.
 */
class VoiceAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Commands run on demand from voice input rather than passive event scraping.
    }

    override fun onInterrupt() {
        // Nothing ongoing to cancel.
    }

    override fun onDestroy() {
        if (instance === this) {
            instance = null
        }
        super.onDestroy()
    }

    fun goBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)

    fun goHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)

    fun openRecents(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)

    fun openNotifications(): Boolean = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)

    fun openQuickSettings(): Boolean = performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)

    fun openPowerDialog(): Boolean = performGlobalAction(GLOBAL_ACTION_POWER_DIALOG)

    fun lockScreen(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
        } else {
            false
        }
    }

    fun takeScreenshot(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
        } else {
            false
        }
    }

    fun scroll(forward: Boolean): Boolean {
        // Vertical gesture swipe works reliably on YouTube feed, YouTube Shorts,
        // Instagram Reels, Chrome, WhatsApp, and custom RecyclerViews where
        // ACTION_SCROLL_FORWARD accidentally hits horizontal chip bars at the top.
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

    // Use x = 0.45f so swipes stay safely away from a right-edge floating mic button.
    fun swipeUp(): Boolean = dispatchSwipe(
        startXRatio = 0.45f,
        startYRatio = 0.78f,
        endXRatio = 0.45f,
        endYRatio = 0.20f,
        durationMs = 360L
    )

    fun swipeDown(): Boolean = dispatchSwipe(
        startXRatio = 0.45f,
        startYRatio = 0.24f,
        endXRatio = 0.45f,
        endYRatio = 0.80f,
        durationMs = 360L
    )

    fun swipeLeft(): Boolean = dispatchSwipe(
        startXRatio = 0.84f,
        startYRatio = 0.5f,
        endXRatio = 0.14f,
        endYRatio = 0.5f,
        durationMs = 300L
    )

    fun swipeRight(): Boolean = dispatchSwipe(
        startXRatio = 0.14f,
        startYRatio = 0.5f,
        endXRatio = 0.84f,
        endYRatio = 0.5f,
        durationMs = 300L
    )

    fun clickByText(rawQuery: String): Boolean {
        val query = rawQuery.trim().lowercase()
        if (query.isEmpty()) return false
        val root = rootInActiveWindow ?: return false

        val matchedNode = findMatchingNode(root, query) ?: return false
        if (matchedNode.isPassword) return false

        return clickNodeOrParent(matchedNode)
    }

    fun typeIntoFocusedField(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val target = findEditableNode(root) ?: return false

        // Safety safeguard: do not type into password fields via voice automation
        if (target.isPassword) return false

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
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
        // Fallback: tap center of node bounds using gesture
        val rect = android.graphics.Rect()
        node.getBoundsInScreen(rect)
        if (!rect.isEmpty) {
            val path = Path().apply {
                moveTo(rect.centerX().toFloat(), rect.centerY().toFloat())
            }
            val stroke = GestureDescription.StrokeDescription(path, 0L, 60L)
            return dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), null, null)
        }
        return false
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

        // Exact match takes priority inside current node
        if (text == query || desc == query) {
            return node
        }

        // Search children first for tighter match
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val match = findMatchingNode(child, query)
            if (match != null) return match
        }

        if (text.contains(query) || desc.contains(query) || hint.contains(query)) {
            return node
        }
        return null
    }

    private fun findLargestVerticalScrollable(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val screenHeight = resources.displayMetrics.heightPixels
        var best: AccessibilityNodeInfo? = null
        var bestArea = 0L

        fun walk(current: AccessibilityNodeInfo) {
            if (current.isScrollable && current.isVisibleToUser) {
                val rect = android.graphics.Rect()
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
        val metrics = resources.displayMetrics
        val startX = metrics.widthPixels * startXRatio
        val startY = metrics.heightPixels * startYRatio
        val endX = metrics.widthPixels * endXRatio
        val endY = metrics.heightPixels * endYRatio

        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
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
