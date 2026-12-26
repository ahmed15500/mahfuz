package com.ahmed.mahfuz

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaMetadata
import android.media.MediaPlayer
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.KeyEvent
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

// صوت القارئ آية آية: تنزيل عند الطلب من EveryAyah مع الإسناد، بلا تضمين في الـAPK
// (لا ترخيص إعادة نشر واضح للتلاوات — انظر NOTICE). الملفات المنزلة تتخزن محليًا
// فتشتغل أوفلاين بعد أول مرة، وزر السماعة يسجل «تلخبطت».
object ReciterAudio {
    val FOLDERS = listOf("Alafasy_128kbps", "Husary_128kbps",
        "Minshawy_Murattal_128kbps", "Abdul_Basit_Murattal_192kbps")
    fun url(reciter: Int, surah: Int, ayah: Int) =
        "https://everyayah.com/data/${FOLDERS[reciter.coerceIn(0, 3)]}/%03d%03d.mp3".format(surah, ayah)
    fun file(ctx: Context, reciter: Int, surah: Int, ayah: Int) =
        File(File(ctx.filesDir, "audio/${FOLDERS[reciter.coerceIn(0, 3)]}").apply { mkdirs() },
            "%03d%03d.mp3".format(surah, ayah))

    fun ensure(ctx: Context, reciter: Int, surah: Int, ayah: Int): File? {
        val f = file(ctx, reciter, surah, ayah)
        if (f.exists() && f.length() > 1000) return f
        return try {
            val c = URL(url(reciter, surah, ayah)).openConnection() as HttpURLConnection
            c.setRequestProperty("User-Agent", "Mahfuz-Android")
            c.connectTimeout = 10000; c.readTimeout = 30000
            if (c.responseCode != 200) null else {
                val tmp = File(f.parent, f.name + ".tmp")
                c.inputStream.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
                if (tmp.length() > 1000) { tmp.renameTo(f); f } else { tmp.delete(); null }
            }
        } catch (e: Exception) { null }
    }
}

class AudioService : Service() {
    private var player: MediaPlayer? = null
    private var session: MediaSession? = null
    private val handler = Handler(Looper.getMainLooper())
    private var surah = 11; private var fromA = 1; private var toA = 3
    private var reciter = 0; private var pauseSec = 3; private var label = ""
    private var current = 1; private var playing = false; private var gen = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> { stopAll(); return START_NOT_STICKY }
            ACTION_STUMBLE -> { broadcastStumble(); return START_STICKY }
            ACTION_TOGGLE -> { if (playing) pause() else resume(); return START_STICKY }
            else -> {
                surah = intent?.getIntExtra("surah", 11) ?: 11
                fromA = intent?.getIntExtra("from", 1) ?: 1
                toA = intent?.getIntExtra("to", 3) ?: 3
                reciter = intent?.getIntExtra("reciter", 0) ?: 0
                pauseSec = intent?.getIntExtra("pause", 3) ?: 3
                label = intent?.getStringExtra("label") ?: ""
                current = fromA
                startForegroundCompat()
                playCurrent()
            }
        }
        return START_STICKY
    }

    private fun startForegroundCompat() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, "تلاوة محفوظ",
            NotificationManager.IMPORTANCE_LOW))
        val n = notification()
        if (Build.VERSION.SDK_INT >= 29)
            startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(7, n)
        ensureSession()
    }

    private fun pi(action: String, code: Int): PendingIntent {
        val i = Intent(this, AudioService::class.java).setAction(action)
        return PendingIntent.getService(this, code, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CH)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("محفوظ · $label")
            .setContentText(if (playing) "بيتلو الآية $current — زر السماعة: تلخبطت"
                            else "واقف عند الآية $current")
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, if (playing) "إيقاف" else "تشغيل",
                pi(ACTION_TOGGLE, 1)).build())
            .addAction(Notification.Action.Builder(null, "تلخبطت", pi(ACTION_STUMBLE, 2)).build())
            .addAction(Notification.Action.Builder(null, "إنهاء", pi(ACTION_STOP, 3)).build())
            .setStyle(Notification.MediaStyle().setMediaSession(session?.sessionToken)
                .setShowActionsInCompactView(0, 1))
            .setOngoing(playing)
            .build()
    }

    private fun refresh() {
        getSystemService(NotificationManager::class.java).notify(7, notification())
        session?.setPlaybackState(PlaybackState.Builder()
            .setState(if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
            .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_STOP)
            .build())
        session?.setMetadata(MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, label)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, SettingsStore.RECITERS[reciter])
            .build())
    }

    private fun ensureSession() {
        if (session != null) return
        session = MediaSession(this, "Mahfuz").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = resume()
                override fun onPause() = pause()
                override fun onStop() = stopAll()
                override fun onSkipToNext() { advance() }
                override fun onMediaButtonEvent(e: Intent): Boolean {
                    val ke = if (Build.VERSION.SDK_INT >= 33)
                        e.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
                    else @Suppress("DEPRECATION") e.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
                    if (ke != null && ke.action == KeyEvent.ACTION_DOWN &&
                        (ke.keyCode == KeyEvent.KEYCODE_HEADSETHOOK ||
                         ke.keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)) {
                        // ضغطة زر السماعة أثناء التلاوة = تلخبطت، بلا فتح التليفون
                        broadcastStumble(); return true
                    }
                    return super.onMediaButtonEvent(e)
                }
            })
            isActive = true
        }
    }

    private fun broadcastStumble() {
        sendBroadcast(Intent(ACTION_STUMBLE_EVENT).setPackage(packageName)
            .putExtra("label", label))
        refresh()
    }

    private fun playCurrent() {
        val myGen = ++gen
        playing = true; refresh()
        Thread {
            val f = ReciterAudio.ensure(this, reciter, surah, current)
            handler.post {
                if (myGen != gen) return@post
                if (f == null) { playing = false; refresh(); return@post }
                try {
                    player?.release()
                    player = MediaPlayer().apply {
                        setAudioAttributes(AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                        setDataSource(f.absolutePath)
                        setOnCompletionListener {
                            // وقفة الترديد ثم الآية اللي بعدها، ولف المقطع كله
                            handler.postDelayed({ if (playing && myGen == gen) advance() },
                                pauseSec * 1000L)
                        }
                        prepare(); start()
                    }
                    refresh()
                } catch (e: Exception) { playing = false; refresh() }
            }
        }.start()
    }

    private fun advance() {
        current = if (current >= toA) fromA else current + 1
        playCurrent()
    }

    private fun pause() { playing = false; gen++; player?.pause(); refresh() }
    private fun resume() {
        if (player != null && !playing) { playing = true; player?.start(); refresh() }
        else playCurrent()
    }
    private fun stopAll() {
        playing = false; gen++; player?.release(); player = null
        session?.isActive = false; session?.release(); session = null
        stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
    }
    override fun onDestroy() { stopAll(); super.onDestroy() }

    companion object {
        const val CH = "mahfuz-audio"
        const val ACTION_STOP = "com.ahmed.mahfuz.AUDIO_STOP"
        const val ACTION_TOGGLE = "com.ahmed.mahfuz.AUDIO_TOGGLE"
        const val ACTION_STUMBLE = "com.ahmed.mahfuz.AUDIO_STUMBLE"
        const val ACTION_STUMBLE_EVENT = "com.ahmed.mahfuz.STUMBLE_EVENT"
        fun start(ctx: Context, surah: Int, from: Int, to: Int, reciter: Int,
                  pause: Int, label: String) {
            val i = Intent(ctx, AudioService::class.java)
                .putExtra("surah", surah).putExtra("from", from).putExtra("to", to)
                .putExtra("reciter", reciter).putExtra("pause", pause).putExtra("label", label)
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
        }
        fun stop(ctx: Context) {
            ctx.startService(Intent(ctx, AudioService::class.java).setAction(ACTION_STOP))
        }
    }
}
