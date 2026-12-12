package com.shilapi.xcertplay.legacy

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout

/**
 * Shared dark-cockpit styling tokens and API-18-safe Drawable factories for CarPlayLegacy44.
 *
 * Uses pure [GradientDrawable] + [StateListDrawable] (no RippleDrawable, no elevation, no
 * Material/Compose) so every button, card, and chip renders identically on Android 4.3/4.4 Dalvik
 * and modern Android head units.
 */
internal object LegacyUiTheme {
    val BG = Color.rgb(11, 16, 26)
    val SURFACE = Color.rgb(20, 29, 45)
    val SURFACE_ALT = Color.rgb(27, 39, 59)
    val SURFACE_PRESSED = Color.rgb(38, 55, 82)
    val SURFACE_DISABLED = Color.rgb(17, 24, 37)
    val BORDER = Color.rgb(38, 54, 79)
    val BORDER_STRONG = Color.rgb(61, 86, 122)

    val ACCENT = Color.rgb(104, 168, 255)
    val ACCENT_PRESSED = Color.rgb(78, 145, 240)
    val ACCENT_SOFT = Color.argb(38, 104, 168, 255)

    val OK = Color.rgb(75, 211, 139)
    val OK_SOFT = Color.argb(34, 75, 211, 139)
    val BUSY = Color.rgb(246, 184, 92)
    val BUSY_SOFT = Color.argb(36, 246, 184, 92)
    val WARN = Color.rgb(255, 159, 104)
    val WARN_SOFT = Color.argb(36, 255, 159, 104)
    val DANGER = Color.rgb(242, 109, 109)
    val DANGER_SOFT = Color.argb(42, 242, 109, 109)
    val DANGER_PRESSED = Color.argb(78, 242, 109, 109)

    val TEXT = Color.rgb(241, 245, 252)
    val TEXT_ON_ACCENT = Color.rgb(9, 16, 28)
    val MUTED = Color.rgb(159, 176, 201)
    val DIM = Color.rgb(112, 130, 158)
    val DIVIDER = Color.argb(74, 88, 114, 152)

    fun dp(context: Context, value: Int, scale: Float = 1f): Int =
        (value * context.resources.displayMetrics.density * scale + 0.5f).toInt()

    fun typefaceMedium(): Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    fun typefaceRegular(): Typeface = Typeface.create("sans-serif", Typeface.NORMAL)

    fun rounded(
        radiusPx: Float,
        fill: Int,
        stroke: Int = Color.TRANSPARENT,
        strokeWidthPx: Int = 0,
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = radiusPx
        setColor(fill)
        if (strokeWidthPx > 0 && stroke != Color.TRANSPARENT) {
            setStroke(strokeWidthPx, stroke)
        }
    }

    fun pressableRounded(
        radiusPx: Float,
        normalFill: Int,
        pressedFill: Int,
        stroke: Int = Color.TRANSPARENT,
        strokeWidthPx: Int = 0,
        disabledFill: Int = SURFACE_DISABLED,
        disabledStroke: Int = BORDER,
    ): Drawable = StateListDrawable().apply {
        addState(
            intArrayOf(-android.R.attr.state_enabled),
            rounded(radiusPx, disabledFill, disabledStroke, strokeWidthPx),
        )
        addState(
            intArrayOf(android.R.attr.state_pressed),
            rounded(radiusPx, pressedFill, stroke, strokeWidthPx),
        )
        addState(
            intArrayOf(android.R.attr.state_focused),
            rounded(radiusPx, pressedFill, ACCENT, strokeWidthPx.coerceAtLeast(1)),
        )
        addState(
            IntArray(0),
            rounded(radiusPx, normalFill, stroke, strokeWidthPx),
        )
    }

    fun dot(color: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    fun divider(context: Context, horizontalMarginPx: Int = 0): View = View(context).apply {
        setBackgroundColor(DIVIDER)
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            1.coerceAtLeast((context.resources.displayMetrics.density * 0.75f).toInt()),
        ).apply {
            leftMargin = horizontalMarginPx
            rightMargin = horizontalMarginPx
        }
    }
}
