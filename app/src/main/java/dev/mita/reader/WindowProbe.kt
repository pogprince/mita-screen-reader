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

private fun Rect.box() = Bounds(left, top, right, bottom)
private fun Node.bounds() = Rect().also { getBoundsInScreen(it) }
private fun Node.blocked(source: Source) = packageName?.toString() != source.packageName || isPassword ||
    isEditable || isTextEntryKey || className?.toString()?.endsWith("EditText") == true ||
    (Build.VERSION.SDK_INT >= 34 && isAccessibilityDataSensitive)

internal class WindowProbe(
    private val service: AccessibilityService,
    private val signal: ScrollSignal,
    private val acrossApps: Boolean = false,
    private val catalog: VisualCatalog = VisualCatalog()
) {
    private var approved: Source? = null
    private val power = service.getSystemService(PowerManager::class.java)
    private val lock = service.getSystemService(KeyguardManager::class.java)

    private fun foreground(): Window {
        if (!power.isInteractive || lock.isKeyguardLocked) throw Halt("Phone locked")
        val windows = service.windows
        if (windows.any { it.type == Window.TYPE_INPUT_METHOD }) throw Halt("Hide keyboard and retry")
        return windows.singleOrNull { it.type == Window.TYPE_APPLICATION && it.isActive &&
            it.isFocused && !it.isInPictureInPictureMode } ?: throw Halt("Use one app full screen")
    }

    fun identify(): Source {
        val window = foreground()
        val root = window.root ?: throw Halt("Window unavailable")
        val id = root.packageName?.toString()
        if (id == null || root.windowId != window.id) throw Halt("Window unavailable")
        val source = Source(window.id, id)
        approved?.let {
            if (it != source) throw Halt("Window changed")
            return it
        }
        if (!acrossApps && id != CHATGPT) throw Halt("Turn on Read across apps in MITA Reader")
        if (!eligible(id, acrossApps)) throw Halt("Open a reading app")
        if (id != CHATGPT) {
            val pm = service.packageManager
            val launch = android.content.Intent(android.content.Intent.ACTION_MAIN)
                .addCategory(android.content.Intent.CATEGORY_LAUNCHER).setPackage(id)
            val home = android.content.Intent(android.content.Intent.ACTION_MAIN)
                .addCategory(android.content.Intent.CATEGORY_HOME).setPackage(id)
            if (pm.resolveActivity(launch, 0) == null || pm.resolveActivity(home, 0) != null) {
                throw Halt("Open a reading app")
            }
        }
        approved = source
        return source
    }

    private class Entry(val node: Node, val rect: Rect, val parent: Entry?, val order: Int)
    private class ChildText(val entry: Entry, val raw: String, val block: TextBlock)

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
    fun sample(source: Source, check: () -> Unit, discover: ((List<Target>) -> Unit)? = null): Sample {
        // Avoid sampling an old Compose subtree after a scroll.
        service.clearCache()
        val window = foreground()
        if (source.window != window.id) throw Halt("Window changed")
        val root = window.root ?: throw Halt("Source unavailable")
        if (root.windowId != source.window || root.blocked(source)) throw Halt("Source unavailable")
        val screen = root.bounds()
        val entries = mutableListOf<Entry>()
        val excludedParents = mutableSetOf<Entry>()
        val protectedAreas = mutableListOf<Rect>()
        var seen = 0
        fun walk(node: Node, parent: Entry?, depth: Int) {
            check()
            if (++seen > 1200 || depth > 60) throw Halt("Tree limit")
            if (node.windowId != source.window || node.blocked(source)) {
                protectedAreas += node.bounds()
                generateSequence(parent) { it.parent }.forEach { excludedParents.add(it) }
                return
            }
            val rect = node.bounds()
            val entry = Entry(node, rect, parent, seen)
            if (node.isVisibleToUser && Rect.intersects(screen, rect)) entries.add(entry)
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { walk(it, entry, depth + 1) }
            }
        }
        walk(root, null, 0)
        // Ignore small carousels, horizontally scrolling code and other nested controls.
        val browser = source.packageName in browsers
        val content = entries.filter {
            val web = it.node.className?.toString() == "android.webkit.WebView"
            (if (browser) web else
                it.node.isScrollable || it.node.action() != null) &&
                it.rect.width() >= screen.width() * 0.6 && it.rect.height() >= screen.height() * 0.3 &&
                it.node.className?.toString() != "android.widget.HorizontalScrollView"
        }.maxByOrNull { it.rect.width().toLong() * it.rect.height() }
        // Do not fall back to the entire browser (tabs, account or address bar).
        if (browser && content == null) throw Halt("Open an article in a browser tab")
        val area = Rect(screen)
        if (content != null && !area.intersect(content.rect)) throw Halt("No viewport")
        val blocks = mutableListOf<TextBlock>()
        val suppressed = mutableSetOf<Entry>()
        val visualNodes = mutableSetOf<Entry>()
        val descendants = mutableMapOf<Entry, MutableList<ChildText>>()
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
            val widget = marker(role)
            val semantic = marker(n.extras.getCharSequence("AccessibilityNodeInfo.roleDescription")?.toString().orEmpty())
                ?: marker(n.contentDescription?.toString().orEmpty())
            val label = if (widget == "Image omitted." || widget == null) semantic ?: widget else widget
            if (label != null) {
                suppressed += item
                if (!n.isClickable || item.rect.height() > area.height() / 10) {
                    val visual = label in setOf("Image omitted.", "Graph omitted.", "Diagram omitted.")
                    val value = if (visual && item !in excludedParents) {
                        visualNodes += item
                        val description = brief(n.contentDescription?.toString()) ?: brief(n.text?.toString())
                        catalog.mark(Visual(label, description, n.uniqueId))
                    } else label
                    blocks += TextBlock(item.order, item.rect, value, false)
                    markers++
                }
            } else candidates += item
        }
        for (item in candidates.asReversed()) {
            check()
            val n = item.node
            if (item in excludedParents) continue
            val raw = n.text?.toString()?.takeIf { it.isNotBlank() }
                ?: n.contentDescription?.toString()?.takeIf {
                    source.packageName != CHATGPT && n.childCount == 0 && it.length >= 40 &&
                        !n.className.toString().contains("Image")
                } ?: continue
            if (masked(raw)) continue
            textNodes++
            if (raw.length > MAX_CHARS) throw Halt("Text node limit")
            if (source.packageName == CHATGPT && n.isClickable && raw.length < 35 && !n.isHeading) continue
            val children = descendants[item].orEmpty()
            val overlaps = children.any { it.raw in raw }
            val atEdge = item.rect.top <= area.top + 2 || item.rect.bottom >= area.bottom - 2
            // Some paragraphs expose just the link again as a child. Only
            // consider fully visible prose with every direct leaf accounted for.
            if (overlaps && (item === content || atEdge || !area.contains(item.rect) ||
                    !(browser || n.className?.toString() == "android.widget.TextView") ||
                    children.size != n.childCount || children.any {
                        it.entry.parent !== item || it.entry.node.childCount != 0 ||
                            it.block.uncertain || !item.rect.contains(it.entry.rect)
                    })) continue
            val range = if (n.text != null && (atEdge || item.rect.height() >= area.height() / 2 || raw.length > 500)) {
                visibleRange(n, raw, area, source)
            } else null
            if (range != null) located++
            val value = clean(range ?: raw)
            if (value.isEmpty()) continue
            if (overlaps) {
                val leaves = children.asReversed().map { it.block }
                if (!hasSurroundingProse(value, leaves.map { it.value })) continue
                blocks.removeAll(leaves.toSet())
                size -= leaves.sumOf { it.value.length }
            }
            size += value.length
            if (size > MAX_CHARS) throw Halt("Viewport limit")
            val block = TextBlock(item.order, item.rect, value,
                range == null && (atEdge || raw.length > 500), n.isClickable)
            blocks += block
            val child = ChildText(item, raw, block)
            generateSequence(item.parent) { it.parent }.forEach {
                descendants.getOrPut(it) { mutableListOf() }.add(child)
            }
        }
        val ordered = readingOrder(blocks, browser)
        if (discover != null) {
            val byOrder = entries.associateBy { it.order }
            val fragments = ordered.mapNotNull { block ->
                val entry = byOrder.getValue(block.order)
                val rect = Rect(block.rect)
                if (!rect.intersect(area)) return@mapNotNull null
                var region: TargetRegion? = null
                for (parent in generateSequence(entry) { it.parent }) {
                    if (parent === content) break
                    val node = parent.node
                    val roles = listOfNotNull(node.viewIdResourceName?.substringAfterLast('/'),
                        node.extras.getCharSequence("AccessibilityNodeInfo.roleDescription")?.toString(),
                        node.extras.getCharSequence("AccessibilityNodeInfo.chromeRole")?.toString())
                        .map { it.lowercase().replace(' ', '_').replace('-', '_') }
                    if (roles.any(::excludedRole)) return@mapNotNull null
                    val kind = roles.firstNotNullOfOrNull { semanticKind(source.packageName, it) }
                    if (kind != null && region == null && parent !in excludedParents) {
                        val key = node.uniqueId ?: node.collectionItemInfo?.let {
                            if (it.rowIndex >= 0) "row/${it.rowIndex}/${it.columnIndex}" else null
                        }
                        region = TargetRegion(parent.order, kind, key, parent.rect.box())
                    }
                }
                val visual = entry in visualNodes
                val crop = visual && rect == entry.rect && entry.node.childCount == 0 &&
                    rect.width() >= 80 && rect.height() >= 80 &&
                    protectedAreas.none { it.isEmpty || Rect.intersects(it, rect) }
                Fragment(block.value, rect.box(), region, entry.node.isHeading, visual, crop)
            }
            discover(targets(source, fragments, area.box()))
        }
        val action = content?.node?.action()
        val scroll = when {
            content == null -> "no scroller"
            action == null -> "no forward action"
            else -> "scroll available"
        }
        val details = "$seen nodes · $textNodes text · $markers markers\n$located located · $scroll"
        if (identify() != source) throw Halt("Source changed")
        val web = if (source.packageName == FIREFOX) {
            val backwardOnly = action == null && content?.node?.actionList.orEmpty().any {
                it.id == Node.ACTION_SCROLL_BACKWARD || it.id == Node.AccessibilityAction.ACTION_SCROLL_UP.id
            }
            WebPage(area.height(), ordered.map {
                WebBlock(it.value, it.rect.top - area.top, it.rect.bottom - area.top, it.link)
            }, backwardOnly)
        } else null
        val frame = Frame(source, ordered.joinToString("\n\n") { it.value }, details,
            ordered.firstOrNull()?.uncertain == true, web)
        val node = content?.node ?: return Sample(frame, Move.NONE)
        // Gecko can keep a scrollable WebView but drop its forward action after
        // the toolbar collapses. An absent action alone is not proof of the end.
        if (action == null && (web == null || !node.isScrollable)) {
            return Sample(frame, if (node.isScrollable) Move.END else Move.NONE)
        }
        val precise = action != null && Build.VERSION.SDK_INT >= 35 && node.isGranularScrollingSupported
        return Sample(frame, if (precise) Move.GRANULAR else Move.SWIPE) {
            check()
            if (identify() != source || !node.refresh() || node.blocked(source) ||
                !node.isVisibleToUser || node.action() != action || node.bounds() != content.rect) {
                throw Halt("Scroller changed")
            }
            if (precise) {
                check()
                signal.arm(source, android.os.SystemClock.uptimeMillis())
                node.performAction(action, Bundle().apply {
                    putFloat(Node.ACTION_ARGUMENT_SCROLL_AMOUNT_FLOAT, if (web != null) 0.30f else 0.45f)
                })
            } else {
                shortSwipe(source, area, check)
            }
        }
    }

    private fun visibleRange(n: Node, raw: String, area: Rect, source: Source): String? {
        val key = Node.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY
        if (key !in n.availableExtraData || raw.length > 5000) return null
        val args = Bundle().apply {
            putInt(Node.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_START_INDEX, 0)
            putInt(Node.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_LENGTH, raw.length)
        }
        if (!n.refreshWithExtraData(key, args) || n.blocked(source) || n.text?.toString() != raw) {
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
        val top = area.top + area.height() * (if (source.packageName == FIREFOX) 44 else 35) / 100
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
