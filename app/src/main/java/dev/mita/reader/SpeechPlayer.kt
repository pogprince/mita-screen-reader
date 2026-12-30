package dev.mita.reader

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

// Queue just one utterance ahead so the
// engine can prepare the next phrase while the current one is still playing.
internal class SpeechPlayer(
    context: Context,
    private val reading: Reading,
    private val update: (PlayerState) -> Unit,
    private val finish: (String) -> Unit
) {
    private val main = Handler(Looper.getMainLooper())
    private var engine: TextToSpeech? = null
    private data class Part(val id: String, val token: Int, val paragraph: Int, val start: Int)
    private var paragraph = 0
    private var cursor = 0
    private var ready = false
    private var sequence = 0
    private val pending = ArrayDeque<Part>()
    private val missing = "Install an offline English voice in Text-to-speech settings"
    private val timeout = Runnable { fail("Voice timed out") }

    init {
        main.postDelayed(timeout, 15_000)
        engine = TextToSpeech(context) { code ->
            main.post { if (code == TextToSpeech.SUCCESS) prepare() else fail(missing) }
        }
    }

    private fun chooseVoice(tts: TextToSpeech): Boolean {
        val voices = tts.voices.orEmpty().associateBy { it.name }
        val options = voices.values.map {
            VoiceOption(it.name, it.locale, it.quality, it.isNetworkConnectionRequired,
                TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty())
        }
        for (choice in offlineChoices(options, tts.voice?.name, Locale.getDefault())) {
            if (tts.setVoice(voices.getValue(choice.name)) != TextToSpeech.SUCCESS) continue
            val active = tts.voice ?: continue
            if (active.name == choice.name && !active.isNetworkConnectionRequired &&
                TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in active.features.orEmpty()) return true
        }
        return false
    }

    private fun prepare() {
        val tts = engine ?: return
        if (!chooseVoice(tts)) return fail(missing)
        tts.setAudioAttributes(speechAttributes)
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) = mark(id, 0)
            override fun onRangeStart(id: String, start: Int, end: Int, frame: Int) = mark(id, start)
            override fun onDone(id: String) {
                main.post {
                    if (pending.firstOrNull()?.id == id) {
                        pending.removeFirst()
                        fillQueue()
                    }
                }
            }
            @Deprecated("Required by Android")
            override fun onError(id: String) {
                main.post { if (pending.any { it.id == id }) fail("Check your offline voice") }
            }
        })
        ready = true
        restart()
    }

    private fun mark(id: String, start: Int) {
        main.post {
            val part = pending.firstOrNull() ?: return@post
            if (part.id != id) return@post
            val before = reading.state
            reading.entered(part.token, part.paragraph, part.start + start)
            if (before != reading.state) update(reading.state)
        }
    }

    fun restart() {
        val tts = engine ?: return
        if (!ready) return
        pending.clear()
        main.removeCallbacks(timeout)
        tts.stop()
        if (!reading.state.playing) return
        paragraph = reading.state.index
        cursor = reading.resumeOffset()
        if (tts.setSpeechRate(reading.state.speed) != TextToSpeech.SUCCESS) return fail("Speed unavailable")
        fillQueue()
    }

    private fun fillQueue() {
        val tts = engine ?: return
        main.removeCallbacks(timeout)
        if (paragraph == reading.paragraphs.size && pending.isEmpty()) return finish("")
        main.postDelayed(timeout, 180_000)
        while (paragraph < reading.paragraphs.size && pending.size < 2) {
            val text = reading.paragraphs[paragraph]
            val start = cursor
            cursor = chunkEnd(text, start, minOf(1200, TextToSpeech.getMaxSpeechInputLength()))
            val part = Part((++sequence).toString(), reading.generation, paragraph, start)
            pending.addLast(part)
            if (tts.speak(text.substring(start, cursor), TextToSpeech.QUEUE_ADD, null, part.id) !=
                TextToSpeech.SUCCESS) return fail("Voice unavailable")
            if (cursor == text.length) {
                paragraph++
                cursor = 0
            }
        }
    }

    private fun fail(reason: String) {
        if (engine != null) finish(reason)
    }

    fun close() {
        main.removeCallbacksAndMessages(null)
        pending.clear()
        engine?.setOnUtteranceProgressListener(null)
        engine?.stop()
        engine?.shutdown()
        engine = null
    }
}
