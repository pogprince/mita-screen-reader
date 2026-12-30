package dev.mita.reader

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

// One disposable engine per proof. Queue just one utterance ahead so the
// engine can prepare the next phrase while the current one is still playing.
internal class SpeechProof(
    context: Context,
    private var text: String,
    private val finish: (String) -> Unit
) {
    private val main = Handler(Looper.getMainLooper())
    private var engine: TextToSpeech? = null
    private var cursor = 0
    private val pending = ArrayDeque<String>()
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
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) = Unit
            override fun onDone(id: String) {
                main.post {
                    if (pending.firstOrNull() == id) {
                        pending.removeFirst()
                        fillQueue()
                    }
                }
            }
            @Deprecated("Required by Android")
            override fun onError(id: String) {
                main.post { if (id in pending) fail("Speech failed. Check offline voice.") }
            }
        })
        fillQueue()
    }

    private fun fillQueue() {
        val tts = engine ?: return
        main.removeCallbacks(timeout)
        if (cursor == text.length && pending.isEmpty()) {
            close()
            finish("Speech finished")
            return
        }
        main.postDelayed(timeout, 180_000)
        while (cursor < text.length && pending.size < 2) {
            val start = cursor
            cursor = chunkEnd(text, start, minOf(1200, TextToSpeech.getMaxSpeechInputLength()))
            val id = cursor.toString()
            pending.addLast(id)
            val mode = if (start == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            if (tts.speak(text.substring(start, cursor), mode, null, id) != TextToSpeech.SUCCESS) {
                return fail("Voice unavailable")
            }
        }
    }

    private fun fail(reason: String) {
        if (engine == null) return
        close()
        finish(reason)
    }

    fun close() {
        main.removeCallbacks(timeout)
        pending.clear()
        text = ""
        engine?.stop()
        engine?.shutdown()
        engine = null
    }
}
