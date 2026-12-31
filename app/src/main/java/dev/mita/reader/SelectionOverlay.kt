package dev.mita.reader

import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import kotlin.math.abs

// Only this short-lived mode intercepts touches over the application.
internal class SelectionOverlay(private val ctx: ReaderService, items: List<Target>,
                                choose: (Target) -> Unit, cancel: () -> Unit) {
    private val manager = ctx.getSystemService(WindowManager::class.java)
    private val root = object : FrameLayout(ctx) {
        private var from = 0
        private var dragging = false
        override fun dispatchTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                from = event.rawY.toInt()
                dragging = false
            }
            return super.dispatchTouchEvent(event)
        }
        override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_MOVE && abs(from - event.rawY) > ctx.dp(16)
                && items.any { it.kind == Kind.SECTION }) dragging = true
            return dragging
        }
        override fun performClick(): Boolean = super.performClick()

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (!dragging) return if (event.actionMasked == MotionEvent.ACTION_UP) performClick() else true
            if (event.actionMasked == MotionEvent.ACTION_UP)
                band(items, from, event.rawY.toInt())?.let(choose)
            return true
        }
    }
    init {
        val params = WindowManager.LayoutParams(-1, -1,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_SECURE,
            PixelFormat.TRANSLUCENT)
        root.setBackgroundColor(0x22000000)
        root.setOnClickListener { cancel() }
        manager.addView(root, params)
        root.post {
            if (!root.isAttachedToWindow) return@post
            val xy = IntArray(2)
            root.getLocationOnScreen(xy)
            for ((index, item) in items.sortedBy { it.kind == Kind.VISUAL }.withIndex()) {
                val b = item.bounds
                val outline = View(ctx).apply {
                    background = GradientDrawable().apply {
                        cornerRadius = ctx.dp(8).toFloat()
                        setStroke(ctx.dp(2), if (item.kind == Kind.SECTION) 0xffee795d.toInt() else 0xff008b75.toInt())
                        setColor(0x1378efd1)
                    }
                    contentDescription = "Select ${item.kind.name.lowercase()} ${index + 1}"
                    setOnClickListener { choose(item) }
                }
                root.addView(outline, FrameLayout.LayoutParams(b.right - b.left, b.bottom - b.top).apply {
                    leftMargin = b.left - xy[0]
                    topMargin = b.top - xy[1]
                })
            }
            val hint = if (items.any { it.kind == Kind.SECTION }) "Tap a box or drag over orange blocks" else "Tap a highlighted section"
            root.addView(ctx.row().apply {
                setPadding(ctx.dp(8), ctx.dp(4), ctx.dp(8), ctx.dp(4))
                background = ctx.rounded(INK)
                flex(ctx.label(hint, 14, Color.WHITE, true))
                addView(ctx.pill("Cancel", MINT, INK, cancel))
            }, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply {
                setMargins(ctx.dp(6), 0, ctx.dp(6), ctx.dp(6))
            })
        }
    }

    fun remove() = manager.removeViewImmediate(root)
}
