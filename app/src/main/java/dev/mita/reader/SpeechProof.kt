package dev.mita.reader

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener

internal fun chunkEnd(text: String, start: Int, limit: Int): Int {
    val end = minOf(text.length, start + limit)
    if (end == text.length) return end
    val space = text.lastIndexOf(' ', end - 1)
    if (space > start + limit / 2) return space + 1
    return if (text[end - 1].isHighSurrogate()) end - 1 else end
}

// One disposable engine per proof. Only one utterance in flight, no synthesis files.
internal class SpeechProof(
    context: Context,
    private var text: String,
    private val finish: (String) -> Unit
) {
    private val main = Handler(Looper.getMainLooper())
    private var engine: TextToSpeech? = null
    private var cursor = 0
    private var pending = ""
    private val missing = "Install an offline English voice in Text-to-speech settings"
    private val timeout = Runnable { fail("Voice timed out") }

    init {
        main.postDelayed(timeout, 15_000)
        engine = TextToSpeech(context) { code ->
            main.post { if (code == TextToSpeech.SUCCESS) prepare() else fail(missing) }
        }
    }

    private fun prepare() {
        val tts = engine ?: return
        val voice = tts.voices.orEmpty().filter {
            it.locale.language == "en" && !it.isNetworkConnectionRequired &&
                TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty()
        }.sortedByDescending { it.locale.country == "US" }.firstOrNull()
        if (voice == null || tts.setVoice(voice) != TextToSpeech.SUCCESS ||
            tts.voice?.name != voice.name || tts.voice?.isNetworkConnectionRequired != false) {
            return fail(missing)
        }
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String) = Unit
            override fun onDone(id: String) {
                main.post { if (id == pending) next() }
            }
            @Deprecated("Required by Android")
            override fun onError(id: String) {
                main.post { if (id == pending) fail("Speech failed. Check offline voice.") }
            }
        })
        next()
    }

    private fun next() {
        val tts = engine ?: return
        main.removeCallbacks(timeout)
        if (cursor == text.length) {
            close()
            finish("Speech finished")
            return
        }
        main.postDelayed(timeout, 180_000)
        val start = cursor
        cursor = chunkEnd(text, start, minOf(1200, TextToSpeech.getMaxSpeechInputLength()))
        pending = cursor.toString()
        if (tts.speak(text.substring(start, cursor), TextToSpeech.QUEUE_FLUSH, null, pending) !=
            TextToSpeech.SUCCESS) fail("Voice unavailable")
    }

    private fun fail(reason: String) {
        if (engine == null) return
        close()
        finish(reason)
    }

    fun close() {
        main.removeCallbacks(timeout)
        pending = ""
        text = ""
        engine?.stop()
        engine?.shutdown()
        engine = null
    }
}
