package com.ihsenapps.mawquti.alarm

import com.ihsenapps.mawquti.data.hijri

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.ihsenapps.mawquti.MainActivity
import com.ihsenapps.mawquti.calc.Prayer
import com.ihsenapps.mawquti.calc.computeDay
import com.ihsenapps.mawquti.data.AppSettings
import com.ihsenapps.mawquti.data.Hijri
import com.ihsenapps.mawquti.data.Prefs
import java.time.Instant
import java.time.ZoneId

/** Une alarme à venir. */
data class NextAlarm(val prayer: Prayer, val time: Long, val sound: Boolean)

/**
 * Programme UNE alarme exacte : la prochaine heure pour laquelle l'utilisateur
 * veut une notification ou l'adhan (comme setNextAdhan d'al-azan).
 */
object Scheduler {
    const val EXTRA_PRAYER = "prayer"
    const val EXTRA_TIME = "time"
    const val EXTRA_SOUND = "sound"
    private const val STATE = "alarm_state"
    private const val KEY_DELIVERED = "delivered"

    fun lastDelivered(ctx: Context): Long =
        ctx.getSharedPreferences(STATE, Context.MODE_PRIVATE).getLong(KEY_DELIVERED, 0L)

    fun markDelivered(ctx: Context, time: Long) =
        ctx.getSharedPreferences(STATE, Context.MODE_PRIVATE).edit().putLong(KEY_DELIVERED, time).apply()

    /** Cherche la prochaine alarme à partir de `from`, sur 8 jours au plus. */
    fun next(s: AppSettings, from: Long): NextAlarm? {
        val wanted = Prayer.entries.filter { s.alarm(it).notify || s.alarm(it).sound }
        if (wanted.isEmpty() || !s.calc.isComplete) return null
        val zone = ZoneId.systemDefault()
        // un jour plus tôt : le milieu de la nuit et le dernier tiers tombent après minuit
        val start = Instant.ofEpochMilli(from).atZone(zone).toLocalDate().minusDays(1)
        var best: NextAlarm? = null
        for (i in 0..8) {
            val day = start.plusDays(i.toLong())
            val t = computeDay(s.calc, day) { Hijri.isRamadan(it, s.calc.hijri) } ?: return null
            for (p in wanted) {
                val v = t[p]
                if (v.isNaN()) continue
                val ms = v.toLong()
                if (ms >= from && (best == null || ms < best.time)) best = NextAlarm(p, ms, s.alarm(p).sound)
            }
            if (best != null && i >= 2) break
        }
        return best
    }

    private fun alarmIntent(ctx: Context, a: NextAlarm?): PendingIntent {
        val i = Intent(ctx, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_FIRE)
        if (a != null) i.putExtra(EXTRA_PRAYER, a.prayer.name).putExtra(EXTRA_TIME, a.time).putExtra(EXTRA_SOUND, a.sound)
        return PendingIntent.getBroadcast(ctx, 1, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun canScheduleExact(ctx: Context): Boolean {
        val am = ctx.getSystemService(AlarmManager::class.java)
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
    }

    /** (Re)programme la prochaine alarme. Renvoie ce qui a été programmé. */
    fun schedule(ctx: Context, s: AppSettings = Prefs.load(ctx)): NextAlarm? {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val from = maxOf(System.currentTimeMillis(), lastDelivered(ctx) + 1000)
        val a = next(s, from)
        if (a == null) {
            am.cancel(alarmIntent(ctx, null))
            return null
        }
        val show = PendingIntent.getActivity(
            ctx, 2, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (canScheduleExact(ctx)) {
            am.setAlarmClock(AlarmManager.AlarmClockInfo(a.time, show), alarmIntent(ctx, a))
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, a.time, alarmIntent(ctx, a))
        }
        return a
    }
}
