package dev.mita.reader

// One instance per scan. Only numerical movement evidence crosses from the
// accessibility callback to the scan worker. Never inspect event text or source nodes.
internal class ScrollSignal {
    private var armed: Source? = null
    private var since = 0L
    private var movement = false

    @Synchronized fun arm(source: Source, uptime: Long) {
        armed = source
        since = uptime
        movement = false
    }

    @Synchronized fun observe(window: Int, time: Long, deltaY: Int) {
        if (armed?.window == window && time >= since && deltaY >= 8) movement = true
    }

    @Synchronized fun consume(): Boolean {
        armed = null
        return movement.also { movement = false }
    }
}
