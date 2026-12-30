package dev.mita.reader

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.content.SharedPreferences
import android.content.res.Configuration
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import java.util.concurrent.Executors
import java.util.concurrent.Future

class ReaderService : AccessibilityService() {
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences(PREFS, MODE_PRIVATE) }
    private var signal: ScrollSignal? = null
    private var activePackage: String? = null
    private var task: Future<*>? = null
    private var panel: Panel? = null
    private var generation = 0L
    private var connection: ServiceConnection? = null
    private var player: PlaybackService? = null
    private var snapshot = ""
    private val expire = Runnable { reset() }
    private val preferenceListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == ENABLED && task != null) reset()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        detach()
        prefs.registerOnSharedPreferenceChangeListener(preferenceListener)
        panel = Panel(this)
        reset()
    }

    override fun onConfigurationChanged(config: Configuration) {
        super.onConfigurationChanged(config)
        panel?.reposition()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val active = signal ?: return
        if (event?.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED &&
            event.packageName?.toString() == activePackage) {
            active.observe(event.windowId, event.eventTime, event.scrollDeltaY)
        }
    }

    private fun haltScan() {
        signal = null
        generation++
        task?.cancel(true)
        task = null
        main.removeCallbacksAndMessages(null)
        snapshot = ""
        if (activePackage != null) {
            activePackage = null
            serviceInfo?.let { info ->
                info.packageNames = arrayOf(CHATGPT)
                serviceInfo = info
            }
        }
    }

    private fun reset(message: String = "") {
        haltScan()
        player?.release()
        player = null
        connection?.let { unbindService(it) }
        connection = null
        if (message.isEmpty()) panel?.idle(::startScan)
        else panel?.notice(message, listOf("Close" to { reset() }))
    }

    private fun startScan() {
        haltScan()
        val id = generation
        val across = prefs.getBoolean(ENABLED, false)
        val movement = ScrollSignal()
        fun submit(action: () -> Unit) {
            main.post { if (id == generation) action() }
        }
        fun scanning(count: Int) {
            panel?.collecting(count, { reset() }) {
                if (snapshot.isNotBlank()) begin(snapshot)
            }
        }
        scanning(0)
        task = worker.submit {
            val result = try {
                val window = WindowProbe(this, movement, across)
                val source = window.identify()
                submit {
                    signal = movement
                    activePackage = source.packageName
                    serviceInfo?.let { info ->
                        info.packageNames = arrayOf(source.packageName)
                        serviceInfo = info
                    }
                }
                Scan(source, { check -> window.sample(source, check) }, SystemClock::elapsedRealtime,
                    moved = movement::consume, committed = { text ->
                        val count = countWords(text)
                        submit {
                            snapshot = text
                            scanning(count)
                        }
                    }).run {}
            } catch (_: InterruptedException) {
                return@submit
            } catch (e: Halt) {
                Result(e.reason, "")
            } catch (_: RuntimeException) {
                // Framework exceptions can contain source data.
                Result("Window unavailable. Try again.", "")
            }
            submit { review(result) }
        }
    }

    private fun review(result: Result) {
        haltScan()
        if (result.reachedEnd && result.text.isNotBlank()) return begin(result.text)
        val buttons = mutableListOf<Pair<String, () -> Unit>>()
        if (result.text.isNotBlank()) buttons.add("Listen" to { begin(result.text) })
        buttons.add("Retry" to ::startScan)
        buttons.add("Close" to { reset() })
        val message = if (result.text.isNotBlank()) {
            "${stopExplanation(result.summary.substringBefore('\n'))}\n${countWords(result.text)} words collected"
        } else result.summary.substringBefore('\n').removePrefix("Partial · ")
        panel?.notice(message, buttons)
        main.postDelayed(expire, 120_000)
    }

    private fun begin(text: String) {
        haltScan()
        val id = generation
        panel?.notice("Opening player…", listOf("Cancel" to { reset() }))
        val link = object : ServiceConnection {
            override fun onServiceConnected(component: ComponentName, binder: IBinder) {
                if (id != generation) return
                val service = (binder as PlaybackService.Local).player
                player = service
                panel?.attachPlayer(service) { reset() }
                service.begin(text, { state ->
                    if (id == generation) panel?.playback(state)
                }, { message -> if (id == generation) reset(message) })
            }

            override fun onServiceDisconnected(component: ComponentName) {
                if (id == generation) reset("Playback interrupted")
            }
        }
        if (bindService(Intent(this, PlaybackService::class.java), link, BIND_AUTO_CREATE)) {
            connection = link
        } else reset("Unable to open player")
    }

    override fun onInterrupt() { reset() }

    private fun detach() {
        prefs.unregisterOnSharedPreferenceChangeListener(preferenceListener)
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
