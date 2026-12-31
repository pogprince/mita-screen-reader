package dev.mita.reader

import android.graphics.Rect

internal class TextBlock(val order: Int, val rect: Rect, val value: String,
                         val uncertain: Boolean, val link: Boolean = false)

// Children are collected in reverse to inspect wrappers last. Restore the
// accessibility order for web text runs on the same line. A wrapped link's
// bounding box can begin to the left of the words that precede it.
internal fun readingOrder(blocks: List<TextBlock>, browser: Boolean): List<TextBlock> {
    val sorted = blocks.sortedWith(compareBy({ it.rect.top }, { if (browser) it.order else it.rect.left },
        { it.order }))
    // Web siblings can share a paragraph-sized box, even for a deliberate
    // repeated word. Parent/child duplicates have already been resolved.
    return if (browser) sorted else sorted.distinctBy { it.rect to it.value }
}

// Use a complete paragraph only when it covers every eligible inline leaf
// in source order and the child-only representation would drop actual words.
internal fun hasSurroundingProse(parent: String, children: List<String>): Boolean {
    if (children.isEmpty()) return false
    var offset = 0
    var extra = false
    for (child in children) {
        val start = parent.indexOf(child, offset)
        if (start < 0) return false
        if (hasWords(parent.substring(offset, start))) extra = true
        offset = start + child.length
    }
    return extra || hasWords(parent.substring(offset))
}
