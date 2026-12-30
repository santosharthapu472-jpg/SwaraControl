package com.swaracontrol.app.service

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView

/**
 * Renders numbered badges over clickable UI targets (similar to Google Voice Access)
 * so users can tap icon-only buttons on any app by saying "3 నొక్కు" or "click 5".
 */
class NumberOverlayManager(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private var containerView: FrameLayout? = null
    private val targetCenters = mutableMapOf<Int, Pair<Float, Float>>()

    val isShowing: Boolean
        get() = containerView != null

    fun show(rects: List<Rect>): Int {
        hide()
        if (!Settings.canDrawOverlays(context) || rects.isEmpty()) return 0

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        val badgeSizePx = dpToPx(24f)
        val container = FrameLayout(context)

        rects.forEachIndexed { idx, rect ->
            val number = idx + 1
            targetCenters[number] = rect.exactCenterX() to rect.exactCenterY()

            val badge = TextView(context).apply {
                text = number.toString()
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.parseColor("#E60F766E"))
                    setStroke(dpToPx(1.5f), Color.WHITE)
                }
            }

            val lp = FrameLayout.LayoutParams(badgeSizePx, badgeSizePx).apply {
                leftMargin = (rect.left + dpToPx(2f)).coerceAtLeast(0)
                topMargin = (rect.top + dpToPx(2f)).coerceAtLeast(0)
            }
            container.addView(badge, lp)
        }

        mainHandler.post {
            try {
                windowManager.addView(container, params)
                containerView = container
            } catch (_: Exception) {
                targetCenters.clear()
                containerView = null
            }
        }
        return rects.size
    }

    fun getCenterForNumber(number: Int): Pair<Float, Float>? = targetCenters[number]

    fun hide() {
        targetCenters.clear()
        val view = containerView ?: return
        containerView = null
        mainHandler.post {
            try {
                windowManager.removeView(view)
            } catch (_: Exception) {
                // Already removed
            }
        }
    }

    private fun dpToPx(dp: Float): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        dp,
        context.resources.displayMetrics
    ).toInt()
}
