package dev.mita.reader

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.KeyguardManager
import android.graphics.Path
import android.graphics.Region
import android.view.Display
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.view.accessibility.AccessibilityNodeInfo as Node
import android.view.accessibility.AccessibilityWindowInfo as Window

internal class Halt(val reason: String) : Exception()

private fun Node.bounds() = Rect().also { getBoundsInScreen(it) }
private fun Node.blocked() = packageName?.toString() != CHATGPT || isPassword ||
    isEditable || isTextEntryKey || className?.toString()?.endsWith("EditText") == true ||
    (Build.VERSION.SDK_INT >= 34 && isAccessibilityDataSensitive)

internal class WindowProbe(
    private val service: AccessibilityService,
    private val signal: ScrollSignal
) {
    private val power = service.getSystemService(PowerManager::class.java)
    private val lock = service.getSystemService(KeyguardManager::class.java)

    private fun foreground(): Window {
        if (!power.isInteractive || lock.isKeyguardLocked) throw Halt("Phone locked")
        val windows = service.windows
        if (windows.any { it.type == Window.TYPE_INPUT_METHOD }) throw Halt("Hide keyboard and retry")
        return windows.singleOrNull { it.type == Window.TYPE_APPLICATION && it.isActive &&
            it.isFocused && !it.isInPictureInPictureMode } ?: throw Halt("Use ChatGPT full screen")
    }

    fun identify(): Source {
        val window = foreground()
        val root = window.root ?: throw Halt("Window unavailable")
        if (root.packageName?.toString() != CHATGPT || root.windowId != window.id) {
            throw Halt("Open ChatGPT first")
        }
        return Source(window.id, CHATGPT)
    }

    private class Entry(val node: Node, val rect: Rect, val parent: Entry?)
    private data class TextBlock(val rect: Rect, val value: String, val uncertain: Boolean)

    private fun Node.action(): Int? {
        val actions = actionList.map { it.id }
        return when {
            Node.AccessibilityAction.ACTION_SCROLL_DOWN.id in actions ->
                Node.AccessibilityAction.ACTION_SCROLL_DOWN.id
            Node.ACTION_SCROLL_FORWARD in actions -> Node.ACTION_SCROLL_FORWARD
            else -> null
        }
    }

    // Retain nodes for one sample only. API 33+ manages node recycling.
    fun sample(source: Source, check: () -> Unit): Sample {
        // Avoid sampling an old Compose subtree after a scroll.
        service.clearCache()
        val window = foreground()
        if (source.window != window.id) throw Halt("Window changed")
        val root = window.root ?: throw Halt("Source unavailable")
        if (root.windowId != source.window || root.blocked()) throw Halt("Source unavailable")
        val screen = root.bounds()
        val entries = mutableListOf<Entry>()
        var seen = 0
        fun walk(node: Node, parent: Entry?, depth: Int) {
            check()
            if (++seen > 1200 || depth > 60) throw Halt("Tree limit")
            if (node.windowId != source.window || node.blocked()) return
            val rect = node.bounds()
            val entry = Entry(node, rect, parent)
            if (node.isVisibleToUser && Rect.intersects(screen, rect)) entries.add(entry)
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { walk(it, entry, depth + 1) }
            }
        }
        walk(root, null, 0)
        // Ignore small carousels, horizontally scrolling code and other nested controls.
        val content = entries.filter {
            (it.node.isScrollable || it.node.action() != null) &&
                it.rect.width() >= screen.width() * 0.6 && it.rect.height() >= screen.height() * 0.3 &&
                it.node.className?.toString() != "android.widget.HorizontalScrollView"
        }.maxByOrNull { it.rect.width().toLong() * it.rect.height() }
        val area = Rect(screen)
        if (content != null && !area.intersect(content.rect)) throw Halt("No viewport")
        val blocks = mutableListOf<TextBlock>()
        val suppressed = mutableSetOf<Entry>()
        val childValues = mutableMapOf<Entry, MutableList<String>>()
        var markers = 0
        var located = 0
        var textNodes = 0
        var size = 0
        // Resolve markers before reading descendants, then prefer child text over wrappers.
        val candidates = mutableListOf<Entry>()
        for (item in entries) {
            val parents = generateSequence(item.parent) { it.parent }.toList()
            if (content != null && item !== content && content !in parents) continue
            if (!Rect.intersects(area, item.rect) || parents.any { it in suppressed }) continue
            val n = item.node
            val role = n.className?.toString().orEmpty()
            if (role.endsWith("Button") || role.endsWith("Switch") || role.endsWith("CheckBox")) {
                suppressed += item
                continue
            }
            val label = marker(role) ?: marker(n.extras.getCharSequence("AccessibilityNodeInfo.roleDescription")?.toString().orEmpty())
                ?: marker(n.contentDescription?.toString().orEmpty())
            if (label != null) {
                suppressed += item
                if (!n.isClickable || item.rect.height() > area.height() / 10) {
                    blocks += TextBlock(item.rect, label, false)
                    markers++
                }
            } else candidates += item
        }
        for (item in candidates.asReversed()) {
            check()
            val n = item.node
            val raw = n.text?.toString()?.takeIf { it.isNotBlank() } ?: continue
            textNodes++
            if (raw.length > MAX_CHARS) throw Halt("Text node limit")
            if (n.isClickable && raw.length < 35 && !n.isHeading) continue
            if (childValues[item]?.any { it in raw } == true) continue
            val atEdge = item.rect.top <= area.top + 2 || item.rect.bottom >= area.bottom - 2
            val range = if (atEdge || item.rect.height() >= area.height() / 2 || raw.length > 500) {
                visibleRange(n, raw, area)
            } else null
            if (range != null) located++
            val value = clean(range ?: raw)
            if (value.isEmpty()) continue
            size += value.length
            if (size > MAX_CHARS) throw Halt("Viewport limit")
            blocks += TextBlock(item.rect, value, range == null && (atEdge || raw.length > 500))
            generateSequence(item.parent) { it.parent }.forEach {
                childValues.getOrPut(it) { mutableListOf() }.add(raw)
            }
        }
        val ordered = blocks.distinctBy { it.rect to it.value }
            .sortedWith(compareBy({ it.rect.top }, { it.rect.left }))
        val action = content?.node?.action()
        val scroll = when {
            content == null -> "no scroller"
            action == null -> "no forward action"
            else -> "scroll available"
        }
        val details = "$seen nodes · $textNodes text · $markers markers\n$located located · $scroll"
        if (identify() != source) throw Halt("Source changed")
        val frame = Frame(source, ordered.joinToString("\n\n") { it.value }, details,
            ordered.firstOrNull()?.uncertain == true)
        val node = content?.node ?: return Sample(frame, Move.NONE)
        if (action == null) return Sample(frame, Move.END)
        val precise = Build.VERSION.SDK_INT >= 35 && node.isGranularScrollingSupported
        return Sample(frame, if (precise) Move.GRANULAR else Move.SWIPE) {
            check()
            if (identify() != source || !node.refresh() || node.blocked() ||
                !node.isVisibleToUser || node.action() != action || node.bounds() != content.rect) {
                throw Halt("Scroller changed")
            }
            if (precise) {
                check()
                signal.arm(source, android.os.SystemClock.uptimeMillis())
                node.performAction(action, Bundle().apply {
                    putFloat(Node.ACTION_ARGUMENT_SCROLL_AMOUNT_FLOAT, 0.45f)
                })
            } else {
                shortSwipe(source, area, check)
            }
        }
    }

    private fun visibleRange(n: Node, raw: String, area: Rect): String? {
        val key = Node.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY
        if (key !in n.availableExtraData || raw.length > 5000) return null
        val args = Bundle().apply {
            putInt(Node.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_START_INDEX, 0)
            putInt(Node.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_LENGTH, raw.length)
        }
        if (!n.refreshWithExtraData(key, args) || n.blocked() || n.text?.toString() != raw) {
            throw Halt("Text changed during scan")
        }
        // The framework can return a Parcelable[] containing nulls, even on Android 13.
        @Suppress("DEPRECATION")
        val boxes = n.extras.getParcelableArray(key) ?: return null
        return clipToViewport(raw, boxes.size) {
            val box = boxes[it] as? RectF
            box != null && area.contains(box.centerX().toInt(), box.centerY().toInt())
        }
    }

    // Whole-page actions can skip every shared word. Only swipe inside the
    // selected scroll area, away from the panel, on the default display.
    private fun shortSwipe(source: Source, area: Rect, check: () -> Unit): Boolean {
        val window = foreground()
        if (window.id != source.window || window.displayId != Display.DEFAULT_DISPLAY ||
            area.height() < service.resources.displayMetrics.density * 160) {
            throw Halt("No safe swipe area")
        }
        val x = area.left + area.width() / 4
        val bottom = area.top + area.height() * 7 / 10
        val top = area.top + area.height() * 35 / 100
        val route = Rect(x - 2, top - 2, x + 2, bottom + 2)
        val region = Region()
        window.getRegionInScreen(region)
        val outside = Region(route)
        if (outside.op(region, Region.Op.DIFFERENCE)) throw Halt("Window partly covered")
        for (other in service.windows) {
            if (other.layer <= window.layer || other.displayId != window.displayId) continue
            other.getRegionInScreen(region)
            if (!region.quickReject(route)) throw Halt("Swipe area covered")
        }
        val path = Path().apply {
            moveTo(x.toFloat(), bottom.toFloat())
            lineTo(x.toFloat(), top.toFloat())
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 560))
            .build()
        val done = CountDownLatch(1)
        var completed = false
        val callback = object : AccessibilityService.GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription) {
                completed = true
                done.countDown()
            }
            override fun onCancelled(gestureDescription: GestureDescription) {
                done.countDown()
            }
        }
        if (identify() != source) throw Halt("Source changed")
        check()
        signal.arm(source, android.os.SystemClock.uptimeMillis())
        if (!service.dispatchGesture(gesture, callback, null)) return false
        if (!done.await(2, TimeUnit.SECONDS)) throw Halt("Swipe timed out")
        if (!completed) throw Halt("Swipe interrupted")
        return true
    }
}
