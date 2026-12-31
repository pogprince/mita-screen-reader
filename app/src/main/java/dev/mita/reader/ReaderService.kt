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
    private var picker: SelectionOverlay? = null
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
        if (picker != null) reset()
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
        CommandSession.current?.end()
        picker?.remove()
        picker = null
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
        if (message.isEmpty()) panel?.idle(::launcher)
        else panel?.notice(message, listOf("Close" to { reset() }))
    }

    private fun launcher() {
        if (player != null || connection != null) return
        panel?.launcher(::manual, ::voice) { reset() }
    }

    private fun manual() {
        haltScan()
        panel?.manual({ startScan() }, { select(null) }, ::launcher)
    }

    private fun voice() {
        haltScan()
        val id = generation
        val across = prefs.getBoolean(ENABLED, false)
        panel?.notice("Opening voice…", listOf("Cancel" to { reset() }))
        task = worker.submit {
            val source = try { WindowProbe(this, ScrollSignal(), across).identify() }
            catch (e: Exception) {
                main.post { if (generation == id) reset((e as? Halt)?.reason ?: "Window unavailable") }
                return@submit
            }
            main.post {
                if (id != generation) return@post
                panel?.hide()
                val pending = CommandSession { command ->
                    // Wait for the dialog to leave the window stack. Both
                    // routes check the original source again before ingesting.
                    main.postDelayed({ if (id == generation) route(command, source) }, 350)
                }
                CommandSession.current = pending
                main.postDelayed({ pending.end(Command.Timeout) }, 35_000)
                try {
                    startActivity(Intent(this, VoiceActivity::class.java).addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK or
                            Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS))
                } catch (_: RuntimeException) { pending.end(Command.Unavailable) }
            }
        }
    }

    private fun route(command: Command, source: Source) {
        haltScan()
        val message = when (command) {
            Command.Cancel -> return reset()
            Command.FromHere -> return startScan(expected = source)
            is Command.Choose -> return select(command.kind, source)
            Command.Denied -> "Microphone off. Allow it in app settings or use Read."
            Command.Unavailable -> "Offline voice input unavailable. Check the offline English (US) speech pack or use Read."
            Command.Unsupported -> "Try “Read this article” or choose Read."
            Command.Timeout -> "Voice timed out. Try again or use Read."
        }
        panel?.notice(message, listOf("Read" to ::manual, "Retry" to ::voice, "Close" to { reset() }))
        main.postDelayed(expire, 45_000)
    }

    private fun watchSelection(id: Long, source: Source) {
        main.postDelayed({
            if (id == generation && picker != null) {
                val same = try {
                    windows.singleOrNull { it.isActive && it.isFocused &&
                        it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION }?.id == source.window
                } catch (_: RuntimeException) { false }
                if (!same) reset() else watchSelection(id, source)
            }
        }, 500)
    }

    private fun select(kind: Kind?, expected: Source? = null) {
        haltScan()
        val id = generation
        val across = prefs.getBoolean(ENABLED, false)
        panel?.notice("Finding sections…", listOf("Cancel" to { reset() }))
        main.postDelayed(expire, 45_000)
        task = worker.submit {
            try {
                val catalog = VisualCatalog()
                val window = WindowProbe(this, ScrollSignal(), across, catalog)
                val source = window.identify()
                if (expected != null && expected != source) throw Halt("Window changed")
                var options = emptyList<Target>()
                window.sample(source, { if (Thread.currentThread().isInterrupted) throw InterruptedException() }) {
                    options = candidates(it, kind)
                }
                main.post {
                    if (id != generation) return@post
                    when {
                        options.isEmpty() -> panel?.notice("No clear target. Choose a section manually.",
                            listOf("Read" to ::manual, "Close" to { reset() }))
                        kind != null && options.size == 1 && options.first().kind == kind ->
                            choose(options.first(), catalog)
                        else -> {
                            panel?.hide()
                            try {
                                picker = SelectionOverlay(this, options,
                                    { if (id == generation) choose(it, catalog) }, { reset() })
                                watchSelection(id, source)
                            } catch (_: RuntimeException) {
                                reset("Could not show selection")
                            }
                        }
                    }
                }
            } catch (_: InterruptedException) {
                return@submit
            } catch (e: Exception) {
                val message = (e as? Halt)?.reason ?: "No accessible section"
                main.post { if (id == generation) reset(message) }
            }
        }
    }

    private fun choose(target: Target, catalog: VisualCatalog) {
        val image = catalog.get(target.text)
        if (target.kind != Kind.VISUAL || image == null || image.label != null ||
            !target.cropAllowed || android.os.Build.VERSION.SDK_INT < 34) {
            startScan(target, catalog = catalog)
            return
        }
        haltScan()
        panel?.notice("Check the selected image offline? Android captures this app window. Only the image crop goes to local recognition. Nothing is saved.",
            listOf("Check" to { analyze(target, image, catalog) },
                "Cancel" to { reset() }))
        main.postDelayed(expire, 30_000)
    }

    private fun analyze(target: Target, image: Visual, catalog: VisualCatalog) {
        haltScan()
        val id = generation
        val across = prefs.getBoolean(ENABLED, false)
        panel?.notice("Checking image offline…", listOf("Cancel" to { reset() }))
        main.postDelayed({ if (generation == id) reset("Image check timed out") }, 7500)
        task = worker.submit {
            val window = WindowProbe(this, ScrollSignal(), across, catalog)
            val start = SystemClock.elapsedRealtime()
            val description = try {
                LocalVision(this).analyze(target, image) {
                    var current = false
                    if (window.identify() == target.source) {
                        window.sample(target.source, {
                            if (Thread.currentThread().isInterrupted) throw InterruptedException()
                        }) { current = it.singleOrNull { item -> item == target } != null }
                    }
                    current
                }
            } catch (_: InterruptedException) {
                return@submit
            } catch (e: Halt) {
                // A changed source invalidates even the omission announcement.
                if (e.reason != "Analysis timed out") {
                    main.post { if (id == generation) reset("Selection changed. Select again.") }
                    return@submit
                }
                null
            } catch (_: Exception) {
                null
            } catch (_: OutOfMemoryError) {
                null
            } catch (_: LinkageError) {
                null
            }
            val elapsed = SystemClock.elapsedRealtime() - start
            val memory = android.os.Debug.getPss() / 1024
            val document = catalog.document(target.source, target.text, true, description)
            main.post {
                if (id == generation) {
                    LocalVision.lastCheck = "Last image check · $elapsed ms · $memory MiB app memory"
                    begin(document.speech)
                }
            }
        }
    }

    private fun startScan(target: Target? = null, expected: Source? = target?.source,
                          catalog: VisualCatalog = VisualCatalog()) {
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
                val window = WindowProbe(this, movement, across, catalog)
                val source = window.identify()
                if (expected != null && expected != source) throw Halt("Window changed")
                submit {
                    signal = movement
                    activePackage = source.packageName
                    serviceInfo?.let { info ->
                        info.packageNames = arrayOf(source.packageName)
                        serviceInfo = info
                    }
                }
                val tracker = target?.let(::TargetTracker)
                val collected = Scan(source, { check ->
                    if (tracker == null) window.sample(source, check)
                    else {
                        var available = emptyList<Target>()
                        val sample = window.sample(source, check) { available = it }
                        tracker.constrain(sample, available)
                    }
                }, SystemClock::elapsedRealtime,
                    moved = movement::consume, committed = { text ->
                        val speech = catalog.document(source, text, false).speech
                        val count = countWords(speech)
                        submit {
                            snapshot = speech
                            scanning(count)
                        }
                    }).run {}
                val document = catalog.document(source, collected.text, collected.reachedEnd)
                collected.copy(text = document.speech)
            } catch (_: InterruptedException) {
                return@submit
            } catch (e: Halt) {
                Result(e.reason, "")
            } catch (_: RuntimeException) {
                // Framework exceptions can contain source data.
                Result("Window unavailable. Try again.", "")
            }
            submit { review(result, target, expected) }
        }
    }

    private fun review(result: Result, target: Target?, expected: Source?) {
        haltScan()
        if (result.reachedEnd && result.text.isNotBlank()) return begin(result.text)
        val buttons = mutableListOf<Pair<String, () -> Unit>>()
        if (result.text.isNotBlank()) buttons.add("Listen" to { begin(result.text) })
        buttons.add("Retry" to {
            if (target != null) select(null, target.source) else startScan(expected = expected)
        })
        buttons.add("Close" to { reset() })
        val message = if (target != null && result.text.isNotBlank()) {
            "Partial section · ${countWords(result.text)} words"
        } else if (result.text.isNotBlank()) {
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
