package io.github.bennydev28.dayandcash

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import org.json.JSONArray

/**
 * Plays the alarm. The sound belongs to this service, not to the notification, so opening the
 * notification panel or unlocking the phone does not silence it.
 */
class AlarmService : Service() {
    private var player: MediaPlayer? = null
    private var lock: PowerManager.WakeLock? = null
    private var oldVolume = -1
    private val main = Handler(Looper.getMainLooper())
    private val giveUp = Runnable { missed(); finish() }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        when (i?.action) {
            RING -> begin(Ring.list(JSONArray(i.getStringExtra("rings"))))
            SNOOZE -> { val r = current; foreground(); if (r.isNotEmpty()) Alarms.snooze(this, r.filter { it.key != "test" }); finish() }
            else -> { foreground(); finish() }
        }
        return START_NOT_STICKY
    }

    private fun begin(rings: List<Ring>) {
        current = (current + rings).distinctBy { it.key }
        foreground()
        changed()
        main.removeCallbacks(giveUp)
        main.postDelayed(giveUp, LIMIT)
        if (player != null) return
        lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dayandcash:alarm").apply { acquire(LIMIT + 60_000) }
        val audio = getSystemService(AudioManager::class.java)
        if (Store(this).loud) runCatching {
            oldVolume = audio.getStreamVolume(AudioManager.STREAM_ALARM)
            audio.setStreamVolume(AudioManager.STREAM_ALARM, audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
        }
        val f = Store(this).soundFile
        player = (if (f.exists()) play { it.setDataSource(f.path) } else null) ?: play { it.setDataSource(this, Uri.parse("android.resource://$packageName/${R.raw.alarm}")) }
        if (audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION) player?.setVolume(.1f, .1f)
        @Suppress("DEPRECATION")
        getSystemService(Vibrator::class.java).vibrate(VibrationEffect.createWaveform(longArrayOf(0, 700, 500), 0), sound)
    }

    private fun play(source: (MediaPlayer) -> Unit): MediaPlayer? {
        val m = MediaPlayer()
        return try { m.setAudioAttributes(sound); source(m); m.isLooping = true; m.prepare(); m.start(); m } catch (e: Exception) { m.release(); null }
    }

    private fun foreground() {
        val n = notification()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED) else startForeground(1, n)
    }

    private fun notification(): Notification {
        channels(this)
        val open = PendingIntent.getActivity(this, 3, Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
        val stop = action(4, STOP)
        return Notification.Builder(this, "ring").setSmallIcon(R.drawable.ic_bell).setColor(0xFF2F6FDE.toInt())
            .setContentTitle(current.joinToString(", ") { it.title }.ifEmpty { "Alarm" }).setContentText(current.firstOrNull()?.text ?: "")
            .setCategory(Notification.CATEGORY_ALARM).setVisibility(Notification.VISIBILITY_PUBLIC).setOngoing(true)
            .setFullScreenIntent(open, true).setContentIntent(open).setDeleteIntent(stop)
            .addAction(Notification.Action.Builder(null, "Snooze", action(5, SNOOZE)).build())
            .addAction(Notification.Action.Builder(null, "Stop", stop).build()).build()
    }

    private fun action(code: Int, a: String) = PendingIntent.getService(this, code, Intent(this, AlarmService::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE)

    private fun missed() {
        val open = PendingIntent.getActivity(this, 6, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        getSystemService(NotificationManager::class.java).notify(2, Notification.Builder(this, "info").setSmallIcon(R.drawable.ic_bell)
            .setContentTitle("Missed alarm").setContentText(current.joinToString(", ") { it.title }).setContentIntent(open).setAutoCancel(true).build())
    }

    private fun finish() {
        silence()
        current = emptyList()
        changed()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun silence() {
        main.removeCallbacks(giveUp)
        player?.run { runCatching { stop() }; release() }
        player = null
        getSystemService(Vibrator::class.java).cancel()
        if (oldVolume >= 0) runCatching { getSystemService(AudioManager::class.java).setStreamVolume(AudioManager.STREAM_ALARM, oldVolume, 0) }
        oldVolume = -1
        lock?.let { if (it.isHeld) it.release() }
        lock = null
    }

    override fun onCreate() { super.onCreate(); live = this }
    override fun onDestroy() { silence(); current = emptyList(); live = null; changed(); super.onDestroy() }

    companion object {
        const val RING = "ring"; const val STOP = "stop"; const val SNOOZE = "snooze"
        private const val LIMIT = 30 * 60_000L
        private val sound = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        @Volatile var current: List<Ring> = emptyList()
            private set
        private var live: AlarmService? = null
        var onChange: (() -> Unit)? = null
        private fun changed() { onChange?.invoke() }

        /** True while the alarm sound is really playing. */
        fun sounding() = runCatching { live?.player?.isPlaying == true }.getOrDefault(false)

        fun ring(c: Context, rings: List<Ring>) {
            c.startForegroundService(Intent(c, AlarmService::class.java).setAction(RING).putExtra("rings", Ring.array(rings).toString()))
        }
        fun send(c: Context, a: String) { c.startForegroundService(Intent(c, AlarmService::class.java).setAction(a)) }

        fun channels(c: Context) {
            val nm = c.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel("ring", "Alarms", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null); enableVibration(false); setBypassDnd(true); lockscreenVisibility = Notification.VISIBILITY_PUBLIC })
            nm.createNotificationChannel(NotificationChannel("info", "Missed alarms", NotificationManager.IMPORTANCE_DEFAULT))
        }
    }
}
