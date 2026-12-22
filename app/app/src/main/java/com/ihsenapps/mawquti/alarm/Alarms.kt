package com.ihsenapps.mawquti.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.VolumeProvider
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.util.Log
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import com.ihsenapps.mawquti.MainActivity
import com.ihsenapps.mawquti.R
import com.ihsenapps.mawquti.calc.Prayer
import com.ihsenapps.mawquti.data.Prefs
import com.ihsenapps.mawquti.ui.PrayerAr
import com.ihsenapps.mawquti.ui.Lang
import com.ihsenapps.mawquti.ui.prayerRes
import com.ihsenapps.mawquti.ui.fmt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object Notifs {
    const val CH_ADHAN = "adhan"
    const val CH_NOTIFY = "prayer"
    const val CH_TRACE = "trace"
    const val ID_ADHAN = 10
    const val ID_NOTIFY = 11

    fun channels(base: Context) {
        val ctx = Lang.wrap(base)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_ADHAN, ctx.getString(R.string.ch_adhan), NotificationManager.IMPORTANCE_HIGH).apply {
                description = ctx.getString(R.string.ch_adhan_desc)
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_NOTIFY, ctx.getString(R.string.ch_prayer), NotificationManager.IMPORTANCE_HIGH).apply {
                description = ctx.getString(R.string.ch_prayer_desc)
                setSound(null, null)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 400)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_TRACE, ctx.getString(R.string.ch_trace), NotificationManager.IMPORTANCE_LOW).apply {
                description = ctx.getString(R.string.ch_trace_desc)
            },
        )
        DuaScheduler.channel(base)
        AdhkarAlarm.channel(base)
    }

    fun title(base: Context, p: Prayer): String {
        val ctx = Lang.wrap(base)
        val name = ctx.getString(prayerRes(p))
        return if (Lang.current(ctx) == "ar") PrayerAr.getValue(p) else "$name · ${PrayerAr.getValue(p)}"
    }

    fun openApp(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 3, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Notification simple, sans son. */
    fun prayerTime(ctx: Context, p: Prayer, time: Long, quiet: Boolean = false) {
        val b = Notification.Builder(ctx, if (quiet) CH_TRACE else CH_NOTIFY)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title(ctx, p))
            .setContentText(Lang.wrap(ctx).getString(R.string.notif_time, fmt(time.toDouble())))
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentIntent(openApp(ctx))
            .setAutoCancel(true)
            .setWhen(time).setShowWhen(true)
        ctx.getSystemService(NotificationManager::class.java).notify(ID_NOTIFY, b.build())
    }
}

/** Reçoit l'alarme programmée par le Scheduler. */
class AlarmReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_FIRE = "com.ihsenapps.mawquti.FIRE"
        /** Au-delà de ce retard (téléphone éteint…), on ne sonne plus. */
        private const val TOO_LATE = 15 * 60_000L
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        val prayer = intent.getStringExtra(Scheduler.EXTRA_PRAYER)?.let { n -> Prayer.entries.firstOrNull { it.name == n } }
        val time = intent.getLongExtra(Scheduler.EXTRA_TIME, 0L)
        val sound = intent.getBooleanExtra(Scheduler.EXTRA_SOUND, false)
        if (prayer != null && time > Scheduler.lastDelivered(ctx)) {
            Scheduler.markDelivered(ctx, time)
            if (System.currentTimeMillis() - time < TOO_LATE) {
                Notifs.channels(ctx)
                if (sound) AdhanService.start(ctx, prayer, time)
                else {
                    Notifs.prayerTime(ctx, prayer, time)
                    // le son choisi est joué par l'appli : on garde le récepteur en vie le temps du son
                    Scheduler.schedule(ctx)   // d'abord : la prochaine alarme ne dépend pas du son
                    val pending = goAsync()
                    Sounds.playNotification(ctx, Prefs.load(ctx).notifSound) { pending.finish() }
                    return
                }
            }
        }
        Scheduler.schedule(ctx)
    }
}

/** Redémarrage, changement d'heure ou de fuseau, mise à jour : on reprogramme. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Scheduler.schedule(ctx)
        DuaScheduler.schedule(ctx)
        AdhkarAlarm.schedule(ctx)
        com.ihsenapps.mawquti.widget.PrayerWidget.update(ctx)
    }
}

/** Joue l'adhan au premier plan, avec un écran plein écran et un bouton « Arrêter ». */
class AdhanService : Service() {
    companion object {
        private const val ACTION_STOP = "com.ihsenapps.mawquti.STOP"
        private val _playing = MutableStateFlow<Pair<Prayer, Long>?>(null)
        /** Prière en cours d'adhan (null si rien ne joue). */
        val playing: StateFlow<Pair<Prayer, Long>?> = _playing

        fun start(ctx: Context, p: Prayer, time: Long) {
            ctx.startForegroundService(
                Intent(ctx, AdhanService::class.java).putExtra(Scheduler.EXTRA_PRAYER, p.name).putExtra(Scheduler.EXTRA_TIME, time),
            )
        }

        fun stop(ctx: Context) {
            ctx.startService(Intent(ctx, AdhanService::class.java).setAction(ACTION_STOP))
        }
    }

    private var player: MediaPlayer? = null
    private var volumeReceiver: BroadcastReceiver? = null
    private var session: MediaSession? = null
    private var wake: PowerManager.WakeLock? = null
    private var startedAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun attachBaseContext(base: Context) = super.attachBaseContext(Lang.wrap(base))

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            finish(); return START_NOT_STICKY
        }
        val p = intent?.getStringExtra(Scheduler.EXTRA_PRAYER)?.let { n -> Prayer.entries.firstOrNull { it.name == n } } ?: Prayer.Dhuhr
        val time = intent?.getLongExtra(Scheduler.EXTRA_TIME, System.currentTimeMillis()) ?: System.currentTimeMillis()
        Notifs.channels(this)

        val full = PendingIntent.getActivity(
            this, 4, Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopPi = PendingIntent.getService(
            this, 5, Intent(this, AdhanService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = Notification.Builder(this, Notifs.CH_ADHAN)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(Notifs.title(this, p))
            .setContentText(getString(R.string.notif_adhan, fmt(time.toDouble())))
            .setCategory(Notification.CATEGORY_ALARM)
            .setFullScreenIntent(full, true)
            .setContentIntent(full)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, getString(R.string.stop), stopPi).build())
            .setDeleteIntent(stopPi)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(Notifs.ID_ADHAN, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        } else {
            startForeground(Notifs.ID_ADHAN, n)
        }
        _playing.value = p to time
        play()
        return START_NOT_STICKY
    }

    private fun play() {
        player?.release()
        wake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "mawquti:adhan").apply { acquire(10 * 60_000L) }
        val s = Prefs.load(this)
        val vol = s.adhanVolume / 100f
        // son choisi, sur le volume choisi (alarme, sonnerie, multimédia) ; fichier introuvable : l'adhan intégré.
        // En cas d'échec de lecture, on arrête tout (sinon service et réveil restent jusqu'à 10 min).
        player = Sounds.player(this, s.adhanSound, Sounds.usage(s.adhanStream), fallback = com.ihsenapps.mawquti.data.Sound(com.ihsenapps.mawquti.data.SoundKind.Builtin))?.apply {
            setVolume(vol, vol)
            setOnCompletionListener { finish() }
            setOnErrorListener { _, what, extra -> Log.w("Mawquti", "adhan : erreur $what/$extra"); finish(); true }
            start()
        } ?: run {
            Log.w("Mawquti", "adhan : lecture impossible")
            finish(); return
        }
        startedAt = System.currentTimeMillis()
        // Les boutons de volume arrêtent l'adhan. 1) Session média « à distance » : Android lui
        // envoie les appuis sur les boutons de volume, même écran éteint, même volume au minimum.
        session = MediaSession(this, "mawquti-adhan").apply {
            setPlaybackToRemote(object : VolumeProvider(VOLUME_CONTROL_RELATIVE, 100, 50) {
                override fun onAdjustVolume(direction: Int) {
                    Log.i("Mawquti", "bouton de volume ($direction) : arrêt de l'adhan")
                    if (direction != 0) finish()
                }
            })
            setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING, 0, 1f).build())
            isActive = true
        }
        // 2) En secours, comme al-azan : le signal « volume changé ».
        volumeReceiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                Log.i("Mawquti", "volume changé : arrêt de l'adhan")
                if (System.currentTimeMillis() - startedAt > 800) finish()
            }
        }.also {
            val f = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(it, f, RECEIVER_EXPORTED) else registerReceiver(it, f)
        }
    }

    private fun finish() {
        val p = _playing.value
        player?.runCatching { stop() }
        player?.release()
        player = null
        volumeReceiver?.let { runCatching { unregisterReceiver(it) } }
        volumeReceiver = null
        session?.run { isActive = false; release() }
        session = null
        wake?.takeIf { it.isHeld }?.release()
        _playing.value = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        // une trace discrète reste dans les notifications
        if (p != null) Notifs.prayerTime(this, p.first, p.second, quiet = true)
        stopSelf()
    }

    override fun onDestroy() {
        if (player != null) finish()
        super.onDestroy()
    }
}
