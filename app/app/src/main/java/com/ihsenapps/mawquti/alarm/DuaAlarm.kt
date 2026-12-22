package com.ihsenapps.mawquti.alarm

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.ihsenapps.mawquti.R
import com.ihsenapps.mawquti.data.Dua
import com.ihsenapps.mawquti.data.DuaStore
import com.ihsenapps.mawquti.ui.Lang
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/**
 * Une notification « Du'a du jour » par jour, à une heure tirée au hasard dans la plage choisie.
 * Une seule alarme (peu précise : quelques minutes de retard ne gênent pas).
 */
object DuaScheduler {
    /** « dua » était silencieux ; l'importance d'un canal ne se relève pas, d'où un nouvel identifiant. */
    const val CH_DUA = "dua_sound"
    private const val ID_DUA = 12

    private fun intent(ctx: Context) = PendingIntent.getBroadcast(
        ctx, 6, Intent(ctx, DuaReceiver::class.java).setAction(DuaReceiver.ACTION_FIRE),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun schedule(ctx: Context) {
        val st = DuaStore(ctx)
        val am = ctx.getSystemService(AlarmManager::class.java)
        if (!st.enabled) {
            am.cancel(intent(ctx)); st.nextAt = 0L
            return
        }
        val now = System.currentTimeMillis()
        val key = "${st.start}-${st.end}"
        // on garde l'heure déjà tirée (redémarrage, réglage modifié ailleurs…)
        if (!(st.nextAt > now && st.nextKey == key && st.nextDay != st.lastDay)) {
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            var at = 0L
            for (d in listOf(today, today.plusDays(1))) {
                if (d.toEpochDay() == st.lastDay) continue
                val base = d.atStartOfDay(zone).toInstant().toEpochMilli()
                val s = base + st.start * 60_000L
                // plage qui passe minuit : la fin est le lendemain
                val e = base + (if (st.end > st.start) st.end else st.end + 1440) * 60_000L
                val lo = maxOf(s, now + 60_000L)
                if (lo < e) {
                    at = Random.nextLong(lo, e)
                    st.nextDay = d.toEpochDay()
                    break
                }
            }
            if (at == 0L) return
            st.nextAt = at; st.nextKey = key
        }
        val pi = intent(ctx)
        if (Scheduler.canScheduleExact(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, st.nextAt, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, st.nextAt, pi)
    }

    fun channel(base: Context) {
        val ctx = Lang.wrap(base)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.deleteNotificationChannel("dua")
        // son de notification habituel du téléphone, sans bandeau
        nm.createNotificationChannel(
            NotificationChannel(CH_DUA, ctx.getString(R.string.dua_today), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = ctx.getString(R.string.ch_dua_desc)
            },
        )
    }

    /** Affiche la notification ; un appui la ferme simplement. */
    fun post(base: Context, list: List<Dua>) {
        if (list.isEmpty()) return
        channel(base)
        val ctx = Lang.wrap(base)
        val tap = PendingIntent.getBroadcast(
            ctx, 7, Intent(ctx, DuaReceiver::class.java).setAction(DuaReceiver.ACTION_TAP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // Corps mis en page par l'appli : la notification standard suit le sens de l'interface
        // (arabe calé à gauche en français) et ignore les alignements ajoutés au texte.
        val title = ctx.getString(R.string.dua_today)
        fun view(layout: Int, text: String) = android.widget.RemoteViews(ctx.packageName, layout).apply {
            setTextViewText(R.id.dua_title, title)
            setTextViewText(R.id.dua_text, text)
        }
        val text = list.joinToString("\n") { it.ar }
        val n = Notification.Builder(ctx, CH_DUA)
            .setSmallIcon(R.drawable.ic_stat_dua)
            .setContentTitle(title)
            .setContentText(list.first().ar)
            .setStyle(Notification.DecoratedCustomViewStyle())
            .setCustomContentView(view(R.layout.notif_dua_small, list.first().ar))
            .setCustomBigContentView(view(R.layout.notif_dua, text))
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentIntent(tap)
            .setAutoCancel(true)
            .setShowWhen(true)
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(ID_DUA, n)
    }
}

class DuaReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_FIRE = "com.ihsenapps.mawquti.DUA"
        const val ACTION_TAP = "com.ihsenapps.mawquti.DUA_TAP"
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != ACTION_FIRE) return   // appui : la notification se ferme d'elle-même
        val st = DuaStore(ctx)
        if (st.enabled && st.nextDay != st.lastDay) {
            st.lastDay = st.nextDay
            DuaScheduler.post(ctx, st.pick())
        }
        st.nextAt = 0L
        DuaScheduler.schedule(ctx)
    }
}
