package dev.mita.reader

import android.graphics.Rect
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReadingOrderTest {
    private fun block(order: Int, top: Int, left: Int, text: String) =
        TextBlock(order, Rect(left, top, 900, top + 80), text, false)

    @Test fun nativeRowsResolveIdenticalCoordinatesInSourceOrder() {
        val collected = listOf(block(3, 20, 10, "First"), block(2, 150, 10, "Third"),
            block(1, 150, 10, "Second"), block(0, 150, 310, "Fourth"))
        assertEquals(listOf("First", "Second", "Third", "Fourth"),
            readingOrder(collected, false).map { it.value })
    }

    @Test fun threeWebScreensReachSpeechInOrderWithInlineLinksAndRepeatedWords() {
        val source = Source(12, FIREFOX)
        fun screen(vararg blocks: TextBlock): Frame {
            val ordered = readingOrder(blocks.reversed(), true)
            val web = WebPage(1300, ordered.map { WebBlock(it.value, it.rect.top, it.rect.bottom) })
            return Frame(source, ordered.joinToString("\n\n") { it.value }, "", web = web)
        }
        val bridge = "Read the next section before you continue with the example."
        val screens = listOf(
            screen(block(1, 100, 0, "First paragraph."), block(2, 600, 300, "Open the"),
                block(3, 600, 0, "guide"), block(4, 600, 0, "(carefully"), block(5, 600, 0, ").")),
            screen(block(1, 100, 300, "Open the"), block(2, 100, 0, "guide"),
                block(3, 100, 0, "(carefully"), block(4, 100, 0, ")."),
                block(5, 620, 0, bridge)),
            screen(block(1, 120, 0, "New heading"), block(2, 260, 0, bridge),
                block(3, 620, 100, "Very"), block(4, 620, 100, "Very"), block(5, 620, 100, "last step."))
        )
        var index = 0
        val scan = Scan(source, {
            Sample(screens[index], if (index == 2) Move.END else Move.SWIPE) { index++; true }
        }, { 0L }, {}).run {}
        assertTrue(scan.reachedEnd)
        val parts = SpeechQueue(Reading(scan.text, 1f))
        val spoken = mutableListOf<String>()
        while (!parts.finished) {
            val part = parts.next(4000)!!
            spoken += part.text
            parts.complete(part.id)
        }
        assertEquals("First paragraph. Open the guide carefully. $bridge Very Very last step.",
            spoken.joinToString(" "))
    }
}
