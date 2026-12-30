package dev.mita.reader

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

// Only static labels and counts are shown. Captured text never enters a view hierarchy.
internal class Panel(private val context: Context) {
    private val wm = context.getSystemService(WindowManager::class.java)
    private fun dp(size: Int) = (size * context.resources.displayMetrics.density).toInt()
    private val column = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(6), dp(4), dp(6), dp(4))
        background = GradientDrawable().apply {
            cornerRadius = dp(20).toFloat()
            setColor(0xff123446.toInt())
        }
    }
    private val container = ScrollView(context).apply { addView(column) }
    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_SECURE,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.END or Gravity.CENTER_VERTICAL
        x = dp(8)
        title = "MITA Reader"
    }

    init { wm.addView(container, params) }

    fun show(status: String, vararg actions: Pair<String, () -> Unit>) {
        column.removeAllViews()
        if (status.isNotEmpty()) {
            column.addView(TextView(context).apply {
                text = status
                textSize = 15f
                setTextColor(Color.WHITE)
                maxWidth = dp(250)
                setPadding(dp(8), dp(8), dp(8), dp(8))
            })
        }
        val row = LinearLayout(context)
        for ((label, action) in actions) {
            row.addView(Button(context).apply {
                text = label
                isAllCaps = false
                minHeight = dp(48)
                filterTouchesWhenObscured = true
                setOnClickListener { action() }
            })
        }
        column.addView(row)
    }

    fun remove() { wm.removeViewImmediate(container) }
}
