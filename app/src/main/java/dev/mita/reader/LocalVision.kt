package dev.mita.reader

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import androidx.annotation.RequiresApi
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

internal class Budget(private val deadline: Long, private val clock: () -> Long) {
    fun remaining(): Long {
        if (Thread.currentThread().isInterrupted) throw InterruptedException()
        return (deadline - clock()).takeIf { it > 0 } ?: throw Halt("Analysis timed out")
    }
}

// One selected visual, one window-only request, no full-display fallback.
// All blocking work runs on the scan worker. Late callbacks only release resources.
internal class LocalVision(private val service: AccessibilityService,
                          private val provider: DescriptionProvider = LocalDescription) {
    companion object {
        // Numerical device-test information only. No source identifiers or results.
        var lastCheck: String? = null
        private var initialized = false
        @Synchronized private fun initialize(service: AccessibilityService) {
            if (!initialized) {
                com.google.mlkit.common.MlKit.initialize(service.applicationContext)
                initialized = true
            }
        }
    }

    fun analyze(target: Target, visual: Visual, validate: () -> Boolean): String? {
        if (Build.VERSION.SDK_INT < 34 || !target.cropAllowed) return null
        val budget = Budget(SystemClock.elapsedRealtime() + 6000, SystemClock::elapsedRealtime)
        if (!validate()) throw Halt("Selection changed")
        val bitmap = crop(target, budget) ?: return null
        val inFlight = mutableListOf<Task<*>>()
        val clients = mutableListOf<java.io.Closeable>()
        try {
            if (!validate()) throw Halt("Selection changed")
            budget.remaining()
            initialize(service)
            val input = InputImage.fromBitmap(bitmap, 0)
            val text = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            clients += text
            val labels = ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS)
            clients += labels
            val words = text.process(input)
            inFlight += words
            val objects = labels.process(input)
            inFlight += objects
            val tasks = Tasks.whenAllComplete(words, objects)
            Tasks.await(tasks, budget.remaining(), TimeUnit.MILLISECONDS)
            budget.remaining()
            val lines = if (words.isSuccessful) words.result.textBlocks.flatMap { it.lines }
                .map { it.text to it.confidence } else emptyList()
            val tags = if (objects.isSuccessful) objects.result.map { it.text to it.confidence } else emptyList()
            if (!validate()) throw Halt("Selection changed")
            val result = provider.describe(visual, Evidence(tags, lines))
            budget.remaining()
            return result
        } finally {
            fun release() {
                clients.forEach { runCatching { it.close() } }
                bitmap.recycle()
            }
            if (inFlight.all { it.isComplete }) release()
            else Tasks.whenAllComplete(inFlight).addOnCompleteListener { release() }
        }
    }

    @RequiresApi(34)
    private fun crop(target: Target, budget: Budget): Bitmap? {
        val window = service.windows.singleOrNull { it.id == target.source.window && it.isActive &&
            it.isFocused && it.displayId == 0 } ?: return null
        val area = Rect().also { window.getBoundsInScreen(it) }
        val b = target.bounds
        val rect = Rect(b.left, b.top, b.right, b.bottom)
        if (!area.contains(rect) || rect.width().toLong() * rect.height() > 5_000_000L) return null
        rect.offset(-area.left, -area.top)
        val request = CompletableFuture<AccessibilityService.ScreenshotResult?>()
        service.takeScreenshotOfWindow(window.id, service.mainExecutor,
            object : AccessibilityService.TakeScreenshotCallback {
                override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                    if (!request.complete(result)) result.hardwareBuffer.close()
                }
                override fun onFailure(errorCode: Int) { request.complete(null) }
            })
        val result = try {
            request.get(minOf(1800L, budget.remaining()), TimeUnit.MILLISECONDS)
        } catch (failure: Exception) {
            if (!request.complete(null)) request.getNow(null)?.hardwareBuffer?.close()
            throw failure
        } ?: return null
        result.hardwareBuffer.use { buffer ->
            if (buffer.width != area.width() || buffer.height != area.height()) return null
            val full = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace) ?: return null
            try {
                val region = Bitmap.createBitmap(full, rect.left, rect.top, rect.width(), rect.height())
                try { return region.copy(Bitmap.Config.ARGB_8888, false) }
                finally { if (region !== full) region.recycle() }
            } finally { full.recycle() }
        }
    }
}
