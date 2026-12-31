package dev.mita.reader

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Binder

internal val speechAttributes: AudioAttributes = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()

// The accessibility service binds locally. Captured content never travels in intents,
// notifications or media metadata. All transport commands run on the main thread.
class PlaybackService : Service() {
    internal inner class Local : Binder() { val player get() = this@PlaybackService }
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val notifications by lazy { getSystemService(NotificationManager::class.java) }
    private val prefs by lazy { getSharedPreferences(PREFS, MODE_PRIVATE) }
    private val channel = "reading"
    private val notice = 71
    private var session: MediaSession? = null
    private var document: Reading? = null
    private var speech: SpeechPlayer? = null
    private var changed: ((PlayerState) -> Unit)? = null
    private var ended: ((String) -> Unit)? = null
    private val focus by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(speechAttributes)
            .setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener { if (it < 0) play(false) }
            .build()
    }
    private val headphones = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) { play(false) }
    }

    override fun onCreate() {
        super.onCreate()
        notifications.createNotificationChannel(
            NotificationChannel(channel, "Reading controls", NotificationManager.IMPORTANCE_LOW))
        registerReceiver(headphones, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), RECEIVER_NOT_EXPORTED)
    }

    override fun onBind(intent: Intent): Binder = Local()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "previous" -> step(-1)
            "next" -> step(1)
            "pause" -> play(false)
            "play" -> play(true)
            "stop" -> end("")
        }
        if (document == null) stopSelf(startId)
        return START_NOT_STICKY
    }

    internal fun begin(text: String, render: (PlayerState) -> Unit, done: (String) -> Unit) {
        if (!hasWords(text)) return done("No words to read")
        val reading = Reading(text, prefs.getFloat(SPEED, DEFAULT_SPEED))
        document = reading
        changed = render
        ended = done
        session = MediaSession(this, "MITA Reader").apply {
            setPlaybackToLocal(speechAttributes)
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = play(true)
                override fun onPause() = play(false)
                override fun onSkipToNext() = step(1)
                override fun onSkipToPrevious() = step(-1)
                override fun onStop() = end("")
            })
            isActive = true
        }
        try {
            startForegroundService(Intent(this, PlaybackService::class.java))
            startForeground(notice, notification(reading.state))
        } catch (_: RuntimeException) {
            return end("Open MITA Reader and try again")
        }
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            return end("Audio in use. Try again later.")
        }
        publish(reading.state)
        speech = SpeechPlayer(this, reading, ::publish, ::end)
    }

    internal fun play(value: Boolean) {
        val reading = document ?: return
        if (reading.state.playing == value) return
        if (value && audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
        reading.change(playing = value)
        if (!value) audio.abandonAudioFocusRequest(focus)
        publish(reading.state)
        speech?.restart()
    }

    internal fun step(delta: Int) {
        val reading = document ?: return
        seek(reading.state.index + delta)
    }

    internal fun seek(index: Int) {
        val reading = document ?: return
        if (index !in reading.paragraphs.indices) return
        reading.change(target = index)
        publish(reading.state)
        speech?.restart()
    }

    internal fun rate(value: Float) {
        val reading = document ?: return
        if (value !in speeds || value == reading.state.speed) return
        reading.change(speed = value)
        prefs.edit().putFloat(SPEED, value).apply()
        publish(reading.state)
    }

    // Only an active MediaStyle session is posted. Android 13+ exempts these
    // notifications from POST_NOTIFICATIONS (notification-permission#exemptions).
    @android.annotation.SuppressLint("NotificationPermission")
    private fun publish(state: PlayerState) {
        val media = session ?: return
        val status = if (state.playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
        media.setMetadata(MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, "MITA Reader")
            .putString(MediaMetadata.METADATA_KEY_ARTIST, description(state)).build())
        media.setPlaybackState(PlaybackState.Builder()
            .setState(status, PlaybackState.PLAYBACK_POSITION_UNKNOWN, if (state.playing) state.speed else 0f)
            .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or
                PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_STOP).build())
        notifications.notify(notice, notification(state))
        changed?.invoke(state)
    }

    private fun description(state: PlayerState) =
        "Paragraph ${state.index + 1} of ${state.total}  ·  ${state.speed.label()}"

    private fun notification(state: PlayerState): Notification {
        fun action(id: String, icon: Int): Notification.Action {
            val intent = Intent(this, PlaybackService::class.java).setAction(id)
            val pending = PendingIntent.getService(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
            return Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, icon),
                id.replaceFirstChar { it.uppercase() }, pending).build()
        }
        return Notification.Builder(this, channel)
            .setSmallIcon(R.drawable.reader_icon).setContentTitle("MITA Reader")
            .setContentText(description(state)).setOnlyAlertOnce(true).setOngoing(true)
            .setStyle(Notification.MediaStyle().setMediaSession(session!!.sessionToken)
                .setShowActionsInCompactView(0, 1, 2))
            .addAction(action("previous", android.R.drawable.ic_media_previous))
            .addAction(if (state.playing) action("pause", android.R.drawable.ic_media_pause)
                else action("play", android.R.drawable.ic_media_play))
            .addAction(action("next", android.R.drawable.ic_media_next))
            .addAction(action("stop", android.R.drawable.ic_menu_close_clear_cancel))
            .build()
    }

    private fun end(message: String) {
        val callback = ended
        release()
        callback?.invoke(message)
    }

    internal fun release() {
        if (document == null) return
        document = null
        changed = null
        ended = null
        speech?.close()
        speech = null
        audio.abandonAudioFocusRequest(focus)
        session?.release()
        session = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        release()
        unregisterReceiver(headphones)
        super.onDestroy()
    }
}
