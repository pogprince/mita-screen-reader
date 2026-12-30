package dev.mita.reader

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import java.util.concurrent.Executors
import java.util.concurrent.Future

class ReaderService : AccessibilityService() {
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var task: Future<*>? = null
    private var panel: Panel? = null
    private var voice: SpeechProof? = null
    private var generation = 0L
    private val expire = Runnable { reset() }

    override fun onServiceConnected() {
        super.onServiceConnected()
        detach()
        panel = Panel(this)
        reset()
    }

    // Events never initiate a read. Re-resolve the active source at every user-requested sample.
    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    private fun reset(message: String = "") {
        generation++
        task?.cancel(true)
        task = null
        main.removeCallbacksAndMessages(null)
        voice?.close()
        voice = null
        panel?.show(message, "Scan" to ::startScan)
    }

    private fun startScan() {
        val id = ++generation
        fun scanning(count: Int) {
            panel?.show("Scanning · $count", "Cancel" to { reset() })
        }
        scanning(0)
        task = worker.submit {
            val result = try {
                val window = WindowProbe(this)
                val source = window.identify()
                Scan(source, { check -> window.sample(source, check) }, android.os.SystemClock::elapsedRealtime).run { pages ->
                    main.post { if (generation == id) scanning(pages) }
                }
            } catch (_: InterruptedException) {
                return@submit
            } catch (e: Halt) {
                Result(e.reason, "")
            } catch (_: RuntimeException) {
                // Framework exceptions may include source data. Do not log them.
                Result("Window unavailable. Retry.", "")
            }
            main.post { if (generation == id) review(id, result) }
        }
    }

    private fun review(id: Long, result: Result) {
        val close = "Close" to { reset() }
        if (result.text.isEmpty()) {
            panel?.show(result.summary, close)
        } else {
            panel?.show(result.summary, "Listen" to {
                main.removeCallbacks(expire)
                panel?.show("Speech test", close)
                voice = SpeechProof(this, result.text) { message ->
                    if (generation == id) reset(message)
                }
            }, close)
        }
        main.postDelayed(expire, 120_000)
    }

    override fun onInterrupt() { reset() }

    private fun detach() {
        panel?.remove()
        panel = null
        reset()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        detach()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        detach()
        worker.shutdownNow()
        super.onDestroy()
    }
}
