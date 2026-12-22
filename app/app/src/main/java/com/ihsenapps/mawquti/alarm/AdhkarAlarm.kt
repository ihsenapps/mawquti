package com.ihsenapps.mawquti.alarm

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ihsenapps.mawquti.MainActivity
import com.ihsenapps.mawquti.R
import com.ihsenapps.mawquti.calc.Prayer
import com.ihsenapps.mawquti.calc.computeDay
import com.ihsenapps.mawquti.data.AdhkarProgress
import com.ihsenapps.mawquti.data.Hijri
import com.ihsenapps.mawquti.data.Prefs
import com.ihsenapps.mawquti.data.Slot
import com.ihsenapps.mawquti.data.hijri
import com.ihsenapps.mawquti.ui.Lang
import java.time.Instant
import java.time.ZoneId

/**
 * Notifications des adhkar : 20 min après la prière qui ouvre chaque créneau
 * (Fajr, ʿAṣr, Maghrib), et rappel des jours blancs le 12 du mois hégirien, 20 min après ʿIshā.
 * Une seule alarme : le prochain de ces rappels.
 */
object AdhkarAlarm {
    const val CH_ADHKAR = "adhkar"
    const val EXTRA_SLOT = "slot"
    private const val EXTRA_KIND = "kind"
    private const val EXTRA_TIME = "time"
    private const val EXTRA_END = "end"
    private const val WHITE = "white"
    private const val DELAY = 20 * 60_000L
    private const val ID_BASE = 13      // 13, 14, 15 : créneaux ; 16 : jours blancs
    private const val ID_WHITE = 16

    /** Un rappel à venir : un créneau (`kind` = nom du créneau) ou les jours blancs. */
    class Event(val kind: String, val time: Long, val end: Long)

    private fun state(ctx: Context) = ctx.getSharedPreferences("adhkar_alarm", Context.MODE_PRIVATE)

    fun next(ctx: Context, from: Long): Event? {
        val s = Prefs.load(ctx)
        if (!s.calc.isComplete) return null
        val a = AdhkarProgress(ctx)
        val slots = Slot.entries.filter(a::isOn)
        if (slots.isEmpty() && !a.whiteOn) return null
        val zone = ZoneId.systemDefault()
        val start = Instant.ofEpochMilli(from).atZone(zone).toLocalDate().minusDays(1)
        var best: Event? = null
        for (i in 0..3) {
            val day = start.plusDays(i.toLong())
            val t = computeDay(s.calc, day) { Hijri.isRamadan(it, s.calc.hijri) } ?: return null
            val cand = buildList {
                for (sl in slots) {
                    val b = t[sl.start]; val e = t[sl.end]
                    if (!b.isNaN() && !e.isNaN()) add(Event(sl.name, b.toLong() + DELAY, e.toLong()))
                }
                if (a.whiteOn && Hijri.of(day, s.calc.hijri).day == 12) {
                    val isha = t[Prayer.Isha]
                    if (!isha.isNaN()) add(Event(WHITE, isha.toLong() + DELAY, isha.toLong() + 12 * 3600_000L))
                }
            }
            for (c in cand) if (c.time >= from && c.time < c.end && (best == null || c.time < best.time)) best = c
            if (best != null && i >= 2) break
        }
        return best
    }

    private fun intent(ctx: Context, e: Event?): PendingIntent {
        val i = Intent(ctx, AdhkarReceiver::class.java).setAction(AdhkarReceiver.ACTION_FIRE)
        if (e != null) i.putExtra(EXTRA_KIND, e.kind).putExtra(EXTRA_TIME, e.time).putExtra(EXTRA_END, e.end)
        return PendingIntent.getBroadcast(ctx, 8, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val from = maxOf(System.currentTimeMillis(), state(ctx).getLong("delivered", 0L) + 1000)
        val e = next(ctx, from)
        if (e == null) { am.cancel(intent(ctx, null)); return }
        if (Scheduler.canScheduleExact(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, e.time, intent(ctx, e))
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, e.time, intent(ctx, e))
    }

    fun channel(base: Context) {
        val ctx = Lang.wrap(base)
        // son de notification habituel du téléphone, sans bandeau
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CH_ADHKAR, ctx.getString(R.string.ch_adhkar), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = ctx.getString(R.string.ch_adhkar_desc)
            },
        )
    }

    /** Reçu de l'alarme : affiche le rappel s'il est encore temps, puis programme le suivant. */
    fun fire(base: Context, kind: String?, time: Long, end: Long) {
        val st = state(base)
        val now = System.currentTimeMillis()
        if (kind != null && time > st.getLong("delivered", 0L)) {
            st.edit().putLong("delivered", time).apply()
            if (now < end) {
                channel(base)
                val ctx = Lang.wrap(base)
                val nm = ctx.getSystemService(NotificationManager::class.java)
                val slot = Slot.entries.firstOrNull { it.name == kind }
                if (slot != null) {
                    val title = ctx.getString(
                        when (slot) { Slot.Morning -> R.string.notif_adhkar_m; Slot.Evening -> R.string.notif_adhkar_e; Slot.Night -> R.string.notif_adhkar_n },
                    )
                    // un appui ouvre le lecteur sur ce créneau
                    val open = PendingIntent.getActivity(
                        ctx, 20 + slot.ordinal,
                        Intent(ctx, MainActivity::class.java).putExtra(EXTRA_SLOT, slot.name)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    nm.notify(
                        ID_BASE + slot.ordinal,
                        Notification.Builder(ctx, CH_ADHKAR)
                            .setSmallIcon(R.drawable.ic_stat_lantern)
                            .setContentTitle(if (Lang.current(ctx) == "ar") slot.ar else "$title · ${slot.ar}")
                            .setContentText(ctx.getString(R.string.notif_adhkar_text))
                            .setCategory(Notification.CATEGORY_REMINDER)
                            .setContentIntent(open)
                            .setAutoCancel(true)
                            .setWhen(time).setShowWhen(true)
                            // elle s'en va d'elle-même à la fin du créneau
                            .setTimeoutAfter(end - now)
                            .build(),
                    )
                } else if (kind == WHITE) {
                    val s = Prefs.load(ctx)
                    val tomorrow = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate().plusDays(1)
                    val month = Hijri.monthName(ctx, Hijri.of(tomorrow, s.calc.hijri).month)
                    val title = ctx.getString(R.string.white_days)
                    nm.notify(
                        ID_WHITE,
                        Notification.Builder(ctx, CH_ADHKAR)
                            .setSmallIcon(R.drawable.ic_stat_moon)
                            .setContentTitle(if (Lang.current(ctx) == "ar") "الأيام البيض" else "$title · الأيام البيض")
                            .setContentText(ctx.getString(R.string.white_text, month))
                            .setStyle(Notification.BigTextStyle().bigText(ctx.getString(R.string.white_text, month)))
                            .setCategory(Notification.CATEGORY_REMINDER)
                            .setContentIntent(Notifs.openApp(ctx))
                            .setAutoCancel(true)
                            .setWhen(time).setShowWhen(true)
                            .setTimeoutAfter(end - now)
                            .build(),
                    )
                }
            }
        }
        schedule(base)
    }
}

class AdhkarReceiver : BroadcastReceiver() {
    companion object { const val ACTION_FIRE = "com.ihsenapps.mawquti.ADHKAR" }

    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != ACTION_FIRE) return
        AdhkarAlarm.fire(ctx, intent.getStringExtra("kind"), intent.getLongExtra("time", 0L), intent.getLongExtra("end", 0L))
    }
}
