package dev.mita.reader

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

// Android snapshots speech rate when speak() is called. Keep only a short
// phrase in flight and read the most recent rate at each new submission.
internal class SpeechPlayer(
    context: Context,
    private val reading: Reading,
    private val update: (PlayerState) -> Unit,
    private val finish: (String) -> Unit
) {
    private val main = Handler(Looper.getMainLooper())
    private var engine: TextToSpeech? = null
    private val queue = SpeechQueue(reading)
    private var ready = false
    private var appliedRate: Float? = null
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
                    if (queue.complete(id)) fillQueue()
                }
            }
            @Deprecated("Required by Android")
            override fun onError(id: String) {
                main.post { if (queue.contains(id)) fail("Check your offline voice") }
            }
        })
        ready = true
        restart()
    }

    private fun mark(id: String, start: Int) {
        main.post {
            val before = reading.state
            if (!queue.mark(id, start)) return@post
            if (before != reading.state) update(reading.state)
            if (queue.canPrefetch()) fillQueue()
        }
    }

    fun restart() {
        val tts = engine ?: return
        if (!ready) return
        queue.reset()
        main.removeCallbacks(timeout)
        tts.stop()
        if (reading.state.playing) fillQueue()
    }

    private fun fillQueue() {
        val tts = engine ?: return
        main.removeCallbacks(timeout)
        val part = queue.next(TextToSpeech.getMaxSpeechInputLength())
        if (queue.finished) return finish("")
        main.postDelayed(timeout, 180_000)
        if (part == null) return
        if (part.engineRate != appliedRate) {
            if (tts.setSpeechRate(part.engineRate) != TextToSpeech.SUCCESS) return fail("Speed unavailable")
            appliedRate = part.engineRate
        }
        if (tts.speak(part.text, TextToSpeech.QUEUE_ADD, null, part.id) != TextToSpeech.SUCCESS) {
            fail("Voice unavailable")
        }
    }

    private fun fail(reason: String) {
        if (engine != null) finish(reason)
    }

    fun close() {
        main.removeCallbacksAndMessages(null)
        queue.clear()
        engine?.setOnUtteranceProgressListener(null)
        engine?.stop()
        engine?.shutdown()
        engine = null
    }
}
