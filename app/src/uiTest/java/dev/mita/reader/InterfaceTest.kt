package dev.mita.reader

import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w384dp-h824dp-xxhdpi")
class InterfaceTest {
    private fun views(v: View): List<View> = listOf(v) +
        if (v is ViewGroup) (0 until v.childCount).flatMap { views(v.getChildAt(it)) } else emptyList()

    @Test fun homeSwitchEnablesOtherApps() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val all = views(activity.window.decorView)
        val toggle = all.filterIsInstance<Switch>().single()
        assertFalse(toggle.isChecked)
        toggle.performClick()
        assertTrue(activity.getSharedPreferences(PREFS, 0).getBoolean(ENABLED, false))
        assertTrue(all.filterIsInstance<TextView>().any { it.text.contains("browser") })
    }

    @Test fun voiceSettingsOpensSystemPageWithoutPassingAnyText() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        val button = views(activity.window.decorView).single { it.contentDescription == "Open voice settings" }
        assertTrue(button.performClick())
        val intent = shadowOf(activity).nextStartedActivity
        assertEquals("com.android.settings.TTS_SETTINGS", intent.action)
        assertEquals("com.android.settings", intent.`package`)
        assertNull(intent.extras)
        assertNull(intent.data)
    }

    @Test fun bubbleToCompactPlayerAndBack() {
        val service = Robolectric.buildService(ReaderService::class.java).create().get()
        val panel = Panel(service)
        val root = Panel::class.java.getDeclaredField("container").apply {
            isAccessible = true
        }.get(panel) as View
        fun tap(name: String) {
            val button = views(root).first { it.contentDescription?.toString()?.startsWith(name) == true }
            assertTrue(button.performClick())
        }
        fun assertHouse(title: String) {
            val house = views(root).filterIsInstance<ImageView>().single {
                it.contentDescription?.toString()?.startsWith(title) == true
            }
            assertEquals(R.drawable.mita_house, shadowOf(house.drawable).createdFromResId)
            assertNull(house.colorFilter)
        }
        var clicked = false
        panel.idle { clicked = true }
        assertTrue(root.measuredHeight >= 100)
        assertHouse("Open reader")
        tap("Open reader")
        assertTrue(clicked)
        clicked = false
        var opened = false
        panel.launcher({ opened = true }, { fail("Unexpected mic") }, { opened = false })
        tap("Read")
        assertTrue(opened)
        panel.manual({ clicked = true }, { fail("Unexpected selection") }, { opened = false })
        assertFalse(clicked)
        tap("Back")
        assertFalse(opened)
        panel.manual({ clicked = true }, { fail("Unexpected selection") }, {})
        tap("Read from here")
        assertTrue(clicked)
        panel.collecting(0, {}, {})
        panel.collecting(123, {}, { clicked = false })
        tap("Stop & listen")
        assertFalse(clicked)
        val playback = Robolectric.buildService(PlaybackService::class.java).create().get()
        panel.attachPlayer(playback) { clicked = true }
        panel.playback(PlayerState(0, 10, true, 1f))
        panel.playback(PlayerState(2, 10, true, 1f))
        assertEquals(2, views(root).filterIsInstance<SeekBar>().single().progress)
        val rates = views(root).filterIsInstance<TextView>().filter { it.text.toString() in speeds.map { it.label() } }
        assertEquals(listOf("1×", "1.25×", "1.5×", "2×"), rates.map { it.text.toString() })
        assertEquals("1×", rates.single { it.isSelected }.text.toString())
        tap("Collapse")
        assertTrue(views(root).none { it is SeekBar })
        assertHouse("Expand player")
        tap("Expand player")
        assertEquals(2, views(root).filterIsInstance<SeekBar>().single().progress)
        tap("End reading")
        assertTrue(clicked)
        panel.remove()
    }

    @Test fun upgradeStartsAtOneThenRemembersNewMaximum() {
        val service = Robolectric.buildService(PlaybackService::class.java).create().get()
        val prefs = service.getSharedPreferences(PREFS, 0)
        prefs.edit().putFloat("speed", 2f).putBoolean(ENABLED, true).apply()
        val states = mutableListOf<PlayerState>()
        try {
            service.begin("Example", { states.add(it) }, { fail(it) })
            assertEquals(1f, states.last().speed)
            assertTrue(prefs.getBoolean(ENABLED, false))
            service.rate(2f)
            service.release()
            service.begin("Next example", { states.add(it) }, { fail(it) })
            assertEquals(2f, states.last().speed)
        } finally {
            service.release()
        }
    }

    @Test fun serviceTransportAndRememberedSpeed() {
        val service = Robolectric.buildService(PlaybackService::class.java).create().get()
        val states = mutableListOf<PlayerState>()
        service.begin("First\n\nSecond\n\nThird", { states.add(it) }, { fail(it) })
        try {
            assertEquals(PlayerState(0, 3, true, 1f), states.last())
            service.play(false)
            service.step(1)
            service.rate(1.5f)
            assertEquals(PlayerState(1, 3, false, 1.5f), states.last())
            service.seek(2)
            service.play(true)
            assertEquals(PlayerState(2, 3, true, 1.5f), states.last())
            assertEquals(1.5f, service.getSharedPreferences(PREFS, 0).getFloat(SPEED, 0f))
        } finally {
            service.release()
        }
    }

    @Test fun punctuationAloneEndsWithoutOpeningThePlayer() {
        val service = Robolectric.buildService(PlaybackService::class.java).create().get()
        var message = ""
        service.begin(").\n\n...\n\n[ ]", { fail("Unexpected playback") }, { message = it })
        assertEquals("No words to read", message)
    }

    @Test fun dismissLauncherDoesNotStartAReadingOrMicrophone() {
        val controller = Robolectric.buildService(ReaderService::class.java).create()
        val service = controller.get()
        ReaderService::class.java.getDeclaredMethod("onServiceConnected").apply {
            isAccessible = true
        }.invoke(service)
        fun field(name: String) = ReaderService::class.java.getDeclaredField(name).apply {
            isAccessible = true
        }.get(service)
        val root = Panel::class.java.getDeclaredField("container").apply {
            isAccessible = true
        }.get(field("panel")) as View
        fun button(name: String) = views(root).single { it.contentDescription == name }
        button("Open reader. Drag to move.").performClick()
        button("Read")
        button("Voice")
        assertNull(field("task"))
        assertNull(field("picker"))
        assertNull(CommandSession.current)
        button("Dismiss").performClick()
        button("Open reader. Drag to move.")
        assertNull(field("task"))
        assertNull(CommandSession.current)
        controller.destroy()
    }

    @Test fun deniedMicrophoneClosesDialogAndRejectsLateResults() {
        val results = mutableListOf<Command>()
        CommandSession.current = CommandSession { results.add(it) }
        val controller = Robolectric.buildActivity(VoiceActivity::class.java).create().start().resume()
        val activity = controller.get()
        activity.onRequestPermissionsResult(1, arrayOf(android.Manifest.permission.RECORD_AUDIO),
            intArrayOf(android.content.pm.PackageManager.PERMISSION_DENIED))
        assertTrue(activity.isFinishing)
        assertNull(CommandSession.current)
        activity.onResults(android.os.Bundle())
        controller.pause().stop().destroy()
        assertEquals(listOf(Command.Denied), results)
    }

    @Test fun ineligibleImageDoesNotRequestCaptureOrAnalysis() {
        val controller = Robolectric.buildService(ReaderService::class.java).create()
        val target = Target(Source(1, CHATGPT), Kind.VISUAL, Bounds(10, 50, 350, 400),
            "image", cropAllowed = false)
        val vision = LocalVision(controller.get()) { _, _ -> error("Unexpected analysis") }
        assertNull(vision.analyze(target, Visual("Image omitted.", null, null)) {
            error("Unexpected window access")
        })
        controller.destroy()
    }
}
