package dev.mita.reader

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowInsets
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import kotlin.math.hypot
import kotlin.math.roundToInt

internal class Panel(private val ctx: ReaderService) {
    private val manager = ctx.getSystemService(WindowManager::class.java)
    private val params = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_SECURE,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        title = "MITA Reader"
    }
    private var horizontal = 1f
    private var vertical = 0.46f
    private var width = 0
    private var height = 0
    private var dragging = false
    private var removed = false
    private var slider: SeekBar? = null
    private var position: TextView? = null
    private var compact = false
    private var current: PlayerState? = null
    private var service: PlaybackService? = null
    private var close: () -> Unit = {}
    private var counter: TextView? = null

    private val container = object : ScrollView(ctx) {
        private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
        private var downX = 0f
        private var downY = 0f
        private var leftAtDown = 0
        private var topAtDown = 0
        private var moveable = false

        override fun dispatchTouchEvent(event: MotionEvent): Boolean {
            val x = event.rawX
            val y = event.rawY
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                val area = Rect()
                moveable = slider?.getGlobalVisibleRect(area) != true ||
                    !area.contains(event.x.toInt(), event.y.toInt())
                if (canScrollVertically(1) || canScrollVertically(-1)) moveable = false
                dragging = false
                downX = x
                downY = y
                leftAtDown = params.x
                topAtDown = params.y
            }
            val dx = x - downX
            val dy = y - downY
            if (moveable && event.actionMasked == MotionEvent.ACTION_MOVE &&
                (dragging || hypot(dx, dy) > slop)) {
                if (!dragging) {
                    val cancel = MotionEvent.obtain(event)
                    cancel.action = MotionEvent.ACTION_CANCEL
                    super.dispatchTouchEvent(cancel)
                    cancel.recycle()
                    dragging = true
                }
                val margin = ctx.dp(8)
                horizontal = ((leftAtDown + dx - margin) / spanX()).coerceIn(0f, 1f)
                vertical = ((topAtDown + dy - margin) / spanY()).coerceIn(0f, 1f)
                place()
            }
            if (!dragging) super.dispatchTouchEvent(event)
            return true
        }
    }.apply { isVerticalScrollBarEnabled = false }

    init { manager.addView(container, params) }

    private fun spanX() = (width - params.width - ctx.dp(16)).coerceAtLeast(1)
    private fun spanY() = (height - params.height - ctx.dp(16)).coerceAtLeast(1)

    private fun place() {
        if (removed) return
        params.x = ctx.dp(8) + (spanX() * horizontal).roundToInt()
        params.y = ctx.dp(8) + (spanY() * vertical).roundToInt()
        manager.updateViewLayout(container, params)
    }

    private var desiredWidth = 0
    fun reposition() {
        val metrics = manager.currentWindowMetrics
        val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
            WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        width = metrics.bounds.width() - insets.left - insets.right
        height = metrics.bounds.height() - insets.top - insets.bottom
        params.width = minOf(ctx.dp(desiredWidth), width - ctx.dp(16)).coerceAtLeast(1)
        container.measure(View.MeasureSpec.makeMeasureSpec(params.width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        params.height = minOf(height - ctx.dp(16), container.measuredHeight).coerceAtLeast(1)
        place()
    }

    private fun show(view: View, size: Int, fill: Int = INK) {
        container.visibility = View.VISIBLE
        desiredWidth = size
        container.removeAllViews()
        container.background = ctx.rounded(fill, if (size < 200) 36 else 24)
        container.addView(view)
        container.scrollTo(0, 0)
        reposition()
    }

    private fun text(value: String, size: Int = 15) = ctx.label(value, size, Color.WHITE, true).apply {
        setShadowLayer(4f, 0f, 1f, Color.BLACK)
    }

    private fun icon(image: Int, title: String, tap: () -> Unit, accent: Boolean = false) =
        ImageView(ctx).apply {
            setImageResource(image)
            val pad = ctx.dp(10)
            setPadding(pad, pad, pad, pad)
            setColorFilter(if (accent) INK else Color.WHITE)
            action(title, if (accent) MINT else SEA, tap)
            layoutParams = LinearLayout.LayoutParams(ctx.dp(48), ctx.dp(48))
        }

    private fun clear() {
        current = null
        counter = null
        service = null
        close = {}
        position = null
        slider = null
    }

    private fun house(size: Int, title: String, tap: () -> Unit) = ImageView(ctx).apply {
        setImageResource(R.drawable.mita_house)
        layoutParams = LinearLayout.LayoutParams(ctx.dp(size), ctx.dp(size))
        action(title, Color.TRANSPARENT, tap)
    }

    fun idle(open: () -> Unit) {
        clear()
        show(house(56, "Open reader. Drag to move.", open), 56, Color.TRANSPARENT)
    }

    fun hide() { container.visibility = View.INVISIBLE }

    fun launcher(read: () -> Unit, voice: () -> Unit, dismiss: () -> Unit) {
        clear()
        show(ctx.row().apply {
            val pad = ctx.dp(6)
            setPadding(pad, pad, pad, pad)
            flex(ctx.pill("Read", MINT, INK, read))
            gap(5)
            flex(ctx.pill("Voice", SEA, Color.WHITE, voice))
            gap(5)
            addView(ctx.pill("×", SEA, Color.WHITE, dismiss).apply { contentDescription = "Dismiss" })
        }, 224)
    }

    fun manual(read: () -> Unit, select: () -> Unit, back: () -> Unit) {
        clear()
        show(ctx.column().apply {
            val pad = ctx.dp(8)
            setPadding(pad, pad, pad, pad)
            addView(ctx.pill("Read from here", MINT, INK, read))
            gap(5)
            addView(ctx.pill("Select section", SEA, Color.WHITE, select))
            gap(5)
            addView(ctx.pill("Back", SEA, Color.WHITE, back))
        }, 200)
    }

    fun notice(message: String, buttons: List<Pair<String, () -> Unit>>) {
        clear()
        show(ctx.column().apply {
            val pad = ctx.dp(12)
            setPadding(pad, pad, pad, pad)
            addView(text(message, 16))
            gap(12)
            addView(ctx.row().apply {
                buttons.forEachIndexed { i, (title, tap) ->
                    if (i > 0) gap(4)
                    flex(ctx.pill(title, if (i == 0) MINT else SEA, if (i == 0) INK else Color.WHITE, tap))
                }
            })
        }, 272)
    }

    fun collecting(words: Int, cancel: () -> Unit, stop: () -> Unit) {
        val title = if (words == 0) "Collecting…" else "Collecting · $words words"
        if (counter != null && words > 0) {
            counter?.text = title
            return
        }
        clear()
        // Keep the left side clear for short swipes.
        horizontal = 1f
        show(ctx.column().apply {
            val pad = ctx.dp(8)
            setPadding(pad, pad, pad, pad)
            val count = text(title)
            count.gravity = Gravity.CENTER
            addView(count)
            gap(6)
            if (words > 0) {
                counter = count
                addView(ctx.pill("Stop & listen", MINT, INK, stop))
                gap(4)
            }
            addView(ctx.pill("Cancel", SEA, Color.WHITE, cancel))
        }, 176)
    }

    fun attachPlayer(service: PlaybackService, close: () -> Unit) {
        clear()
        compact = false
        this.service = service
        this.close = close
    }

    fun playback(state: PlayerState) {
        val player = service ?: return
        val before = current
        current = state
        fun paragraph(i: Int) = "Paragraph ${i + 1} of ${state.total}"
        if (before?.copy(index = state.index) == state) {
            if (slider?.isPressed != true) {
                position?.text = paragraph(state.index)
                slider?.progress = state.index
            }
            return
        }
        fun toggleSize() {
            val latest = current ?: return
            compact = !compact
            current = null
            playback(latest)
        }
        fun playButton() = icon(
            if (state.playing) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
            if (state.playing) "Pause" else "Resume", { player.play(!state.playing) }, true)
        slider = null
        position = null
        if (compact) {
            show(ctx.row().apply {
                gravity = Gravity.CENTER
                val padding = ctx.dp(4)
                setPadding(padding, padding, padding, padding)
                addView(house(48, "Expand player", ::toggleSize))
                gap(4)
                addView(playButton())
                gap(4)
                flex(ctx.pill(state.speed.label(), SEA, Color.WHITE, ::toggleSize))
            }, 188)
            return
        }
        show(ctx.column().apply {
            val pad = ctx.dp(12)
            setPadding(pad, pad, pad, pad)
            addView(ctx.row().apply {
                flex(text("MITA Reader", 18))
                addView(ctx.pill("−", SEA, Color.WHITE, ::toggleSize).apply {
                    contentDescription = "Collapse"; textSize = 23f
                })
                gap(6)
                addView(ctx.pill("×", SEA, Color.WHITE, close).apply {
                    contentDescription = "End reading"; textSize = 23f
                })
            })
            gap(4)
            position = text(paragraph(state.index))
            addView(position)
            slider = SeekBar(ctx).apply {
                max = (state.total - 1).coerceAtLeast(1)
                progress = state.index
                isEnabled = state.total > 1
                minimumHeight = ctx.dp(48)
                progressTintList = ColorStateList.valueOf(MINT)
                thumbTintList = ColorStateList.valueOf(MINT)
                progressBackgroundTintList = ColorStateList.valueOf(INK)
                contentDescription = "Seek by paragraph"
                var touching = false
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onStartTrackingTouch(bar: SeekBar) { touching = true }
                    override fun onProgressChanged(bar: SeekBar, index: Int, user: Boolean) {
                        if (!user) return
                        position?.text = paragraph(index)
                        if (!touching) player.seek(index)
                    }
                    override fun onStopTrackingTouch(bar: SeekBar) {
                        touching = false
                        player.seek(bar.progress)
                    }
                })
            }
            addView(slider)
            addView(ctx.row().apply {
                gravity = Gravity.CENTER
                addView(icon(android.R.drawable.ic_media_previous, "Previous paragraph", { player.step(-1) }))
                gap(20)
                addView(playButton())
                gap(20)
                addView(icon(android.R.drawable.ic_media_next, "Next paragraph", { player.step(1) }))
            })
            gap(12)
            addView(ctx.row().apply {
                speeds.forEachIndexed { i, rate ->
                    if (i > 0) gap(4)
                    val active = rate == state.speed
                    flex(ctx.pill(rate.label(), if (active) MINT else SEA,
                        if (active) INK else Color.WHITE) { player.rate(rate) }.apply { isSelected = active })
                }
            })
        }, 320, 0x80071e29.toInt())
    }

    fun remove() {
        removed = true
        clear()
        manager.removeViewImmediate(container)
    }
}
