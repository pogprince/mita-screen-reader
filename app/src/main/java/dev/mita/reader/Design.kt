package dev.mita.reader

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

internal const val INK = 0xff102e3c.toInt()
internal const val SEA = 0xff204654.toInt()
internal const val MINT = 0xff78efd1.toInt()
internal const val PAPER = 0xfff5f7f4.toInt()

internal fun Context.dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()

internal fun Context.rounded(fill: Int, radius: Int = 22) = GradientDrawable().apply {
    cornerRadius = dp(radius).toFloat()
    setColor(fill)
}

internal fun Context.row() = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
internal fun Context.column() = row().apply { orientation = LinearLayout.VERTICAL }

internal fun Context.label(value: String, size: Int, color: Int = INK, bold: Boolean = false) =
    TextView(this).apply {
        text = value
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        gravity = Gravity.CENTER_VERTICAL
        includeFontPadding = false
        setLineSpacing(0f, 1.12f)
    }

internal fun View.action(description: String, fill: Int, onTap: () -> Unit) {
    contentDescription = description
    isFocusable = true
    filterTouchesWhenObscured = true
    background = RippleDrawable(ColorStateList.valueOf(0x307a9aa0),
        context.rounded(fill, 32), context.rounded(Color.WHITE, 32))
    setOnClickListener { onTap() }
    accessibilityDelegate = object : View.AccessibilityDelegate() {
        override fun onInitializeAccessibilityNodeInfo(host: View, info: android.view.accessibility.AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(host, info)
            info.className = "android.widget.Button"
        }
    }
}

internal fun Context.pill(title: String, fill: Int, color: Int, onTap: () -> Unit) =
    label(title, 15, color, true).apply {
        gravity = Gravity.CENTER
        minimumHeight = dp(48)
        minimumWidth = dp(48)
        setPadding(dp(8), dp(4), dp(8), dp(4))
        action(title, fill, onTap)
    }

internal fun LinearLayout.gap(width: Int) = addView(View(context), context.dp(width), context.dp(width))

internal fun LinearLayout.flex(view: View) =
    addView(view, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
