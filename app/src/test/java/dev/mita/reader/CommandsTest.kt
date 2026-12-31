package dev.mita.reader

import org.junit.Assert.*
import org.junit.Test

class CommandsTest {
    @Test fun routesWholeUtterancesOnly() {
        val requests = mapOf("Please read this article." to Kind.ARTICLE, "Read this tweet" to Kind.POST,
            "read that post please" to Kind.POST, "Read this Chat GPT response" to Kind.RESPONSE,
            "Read this message" to Kind.MESSAGE, "Read the thread" to Kind.THREAD,
            "Describe this image" to Kind.VISUAL, "Read this graph" to Kind.VISUAL)
        requests.forEach { (text, kind) -> assertEquals(Command.Choose(kind), parseCommand(text)) }
        assertEquals(Command.FromHere, parseCommand("Read from here"))
        assertEquals(Command.FromHere, parseCommand("Read this page"))
        assertEquals(Command.Cancel, parseCommand("Cancel!"))
        for (input in listOf("Read", "this", "Read this and send it", "Read this post or the page",
                "Read this message then read from here", "Describe the page", "", null))
            assertEquals(Command.Unsupported, parseCommand(input))
    }

    @Test fun timeoutDenialAndCancelDiscardLateResults() {
        for (result in listOf(Command.Timeout, Command.Denied, Command.Cancel, Command.Unavailable)) {
            val delivered = mutableListOf<Command>()
            var releases = 0
            val session = CommandSession { delivered.add(it) }
            CommandSession.current = session
            session.dismiss = { releases++ }
            session.end(result)
            session.end(Command.FromHere)
            assertEquals(1, releases)
            assertEquals(listOf(result), delivered)
            assertNull(CommandSession.current)
        }
    }

    @Test fun teardownReleasesWithoutDispatch() {
        val pending = CommandSession { fail("Unexpected scan") }
        pending.end()
        pending.end(Command.FromHere)
    }
}
