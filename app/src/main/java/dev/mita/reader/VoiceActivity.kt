package dev.mita.reader

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.view.WindowManager
import android.widget.TextView

// A visible activity keeps microphone access foreground-only. Never invoke
// the default recognizer, even if the phone lacks an offline language pack.
class VoiceActivity : Activity(), RecognitionListener {
    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var session: CommandSession? = null
    private lateinit var status: TextView

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val pending = CommandSession.current
        if (pending == null || pending.dismiss != null) return finish()
        session = pending
        pending.dismiss = { release(); finish() }
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setFinishOnTouchOutside(true)
        setContentView(column().apply {
            background = rounded(INK)
            val pad = dp(20)
            setPadding(pad, pad, pad, pad)
            status = label("Getting ready…", 21, Color.WHITE, true)
            addView(status)
            gap(8)
            addView(label("Try “Read this response” or “Read from here”.", 16, Color.WHITE))
            gap(14)
            addView(pill("Cancel", MINT, INK) { pending.end(Command.Cancel) })
        })
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
            listen()
        else requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (code != 1 || isFinishing || session == null) return
        if (results.firstOrNull() == PackageManager.PERMISSION_GRANTED) listen()
        else session?.end(Command.Denied)
    }

    private fun listen() {
        val pending = session ?: return
        try {
            if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) return pending.end(Command.Unavailable)
            recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
            recognizer!!.setRecognitionListener(this)
            status.setText(R.string.listening)
            main.postDelayed({ pending.end(Command.Timeout) }, 10_000)
            recognizer!!.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-US")
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            })
        } catch (_: SecurityException) {
            pending.end(Command.Denied)
        } catch (_: RuntimeException) {
            pending.end(Command.Unavailable)
        }
    }

    override fun onResults(results: Bundle) {
        val first = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
        session?.end(parseCommand(first))
    }
    override fun onError(error: Int) {
        session?.end(when (error) {
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> Command.Denied
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> Command.Timeout
            SpeechRecognizer.ERROR_NO_MATCH -> Command.Unsupported
            else -> Command.Unavailable
        })
    }
    override fun onEndOfSpeech() { status.setText(R.string.checking) }
    override fun onReadyForSpeech(params: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onRmsChanged(rmsdB: Float) {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onPartialResults(partialResults: Bundle?) {}
    override fun onEvent(eventType: Int, params: Bundle?) {}

    private fun release() {
        main.removeCallbacksAndMessages(null)
        session = null
        val active = recognizer
        recognizer = null
        try { active?.cancel() } finally { active?.destroy() }
    }
    override fun onStop() {
        session?.end(Command.Cancel)
        super.onStop()
    }
    override fun onDestroy() {
        session?.end(Command.Cancel)
        release()
        super.onDestroy()
    }
}
