package com.ihsenapps.mawquti.widget

import com.ihsenapps.mawquti.data.hijri

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import com.ihsenapps.mawquti.MainActivity
import com.ihsenapps.mawquti.R
import com.ihsenapps.mawquti.alarm.Scheduler
import com.ihsenapps.mawquti.calc.DayTimes
import com.ihsenapps.mawquti.calc.Prayer
import com.ihsenapps.mawquti.calc.computeDay
import com.ihsenapps.mawquti.data.AppSettings
import com.ihsenapps.mawquti.data.Hijri
import com.ihsenapps.mawquti.data.Prefs
import com.ihsenapps.mawquti.data.WidgetBg
import com.ihsenapps.mawquti.ui.Lang
import com.ihsenapps.mawquti.ui.fmt
import com.ihsenapps.mawquti.ui.prayerShortRes
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle

/**
 * Widget d'écran d'accueil (4×1 par défaut, comme al-azan) : lieu, dates grégorienne et hégirienne,
 * prières du jour, la dernière passée en doré terne, la prochaine en doré.
 * Deux mises en page selon la hauteur, le même contenu.
 * Mis à jour à chaque heure de prière, à minuit et quand les réglages changent.
 */
class PrayerWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) = update(ctx)

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, options: Bundle) = update(ctx)

    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == ACTION_REFRESH) update(ctx) else super.onReceive(ctx, intent)
    }

    override fun onDisabled(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java).cancel(refreshIntent(ctx))
    }

    companion object {
        private const val ACTION_REFRESH = "com.ihsenapps.mawquti.WIDGET_REFRESH"
        /** En dessous de cette hauteur (dp), mise en page compacte. */
        private const val COMPACT_MAX_DP = 100f
        private val cells = listOf(
            Triple(R.id.cell_0, R.id.name_0, R.id.time_0), Triple(R.id.cell_1, R.id.name_1, R.id.time_1),
            Triple(R.id.cell_2, R.id.name_2, R.id.time_2), Triple(R.id.cell_3, R.id.name_3, R.id.time_3),
            Triple(R.id.cell_4, R.id.name_4, R.id.time_4), Triple(R.id.cell_5, R.id.name_5, R.id.time_5),
        )
        private const val WHITE = 0xFFFFFFFF.toInt()
        private const val DARK = 0xFF2A2010.toInt()
        private const val MUTED = 0xE6FFFFFF.toInt()
        private const val INK = 0xFF1C2A4A.toInt()
        private const val INK_MUTED = 0xCC1C2A4A.toInt()

        private fun refreshIntent(ctx: Context) = PendingIntent.getBroadcast(
            ctx, 20, Intent(ctx, PrayerWidget::class.java).setAction(ACTION_REFRESH),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        /** Ce qu'affichent les deux mises en page. */
        private class Content(
            val s: AppSettings, val day: DayTimes?, val today: LocalDate,
            val shown: List<Prayer>, val highlight: Prayer?, val past: Prayer?, val night: Boolean,
        )

        /** « sam. 19 déc. · 10 Rajab 1448 », selon les réglages. */
        private fun dates(ctx: Context, c: Content): String {
            val w = c.s.widget
            val locale = ctx.resources.configuration.locales[0]
            val greg = if (!w.gregorian) null else DateTimeFormatter
                .ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEMMMd"), locale)
                .withDecimalStyle(DecimalStyle.of(locale)).format(c.today)
            val hijri = if (!w.hijri) null else Hijri.of(c.today, c.s.calc.hijri).let {
                if (Lang.current(ctx) == "ar") Hijri.arabic(it) else Hijri.local(ctx, it)
            }
            return listOfNotNull(greg, hijri).joinToString(" · ")
        }

        private fun build(base: Context, ctx: Context, c: Content, compact: Boolean): RemoteViews {
            val v = RemoteViews(base.packageName, if (compact) R.layout.widget_compact else R.layout.widget)
            v.setOnClickPendingIntent(
                R.id.root,
                PendingIntent.getActivity(
                    base, 21, Intent(base, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            val w = c.s.widget
            val light = w.bg == WidgetBg.Light
            v.setImageViewResource(
                R.id.bg,
                when (w.bg) {
                    WidgetBg.Light -> R.drawable.widget_bg_light
                    WidgetBg.Dark -> R.drawable.widget_bg_night
                    WidgetBg.Auto -> if (c.night) R.drawable.widget_bg_night else R.drawable.widget_bg_day
                },
            )
            v.setInt(R.id.bg, "setImageAlpha", w.opacity * 255 / 100)
            // texte foncé sur fond clair, blanc sinon
            val fg = if (light) INK else WHITE
            val muted = if (light) INK_MUTED else MUTED
            listOf(R.id.city, R.id.dates).forEach { v.setTextColor(it, muted) }
            val day = c.day
            if (day == null) {
                // lieu pas encore réglé
                cells.forEach { v.setViewVisibility(it.first, View.GONE) }
                v.setTextViewText(R.id.city, ctx.getString(R.string.place_unset))
                v.setTextViewText(R.id.dates, "")
                return v
            }
            for ((i, cell) in cells.withIndex()) {
                val (box, name, time) = cell
                val p = c.shown.getOrNull(i)
                if (p == null) { v.setViewVisibility(box, View.GONE); continue }
                v.setViewVisibility(box, View.VISIBLE)
                v.setTextViewText(name, ctx.getString(prayerShortRes(p)))
                v.setTextViewText(time, fmt(day[p]))
                val next = p == c.highlight
                v.setInt(
                    box, "setBackgroundResource",
                    when (p) { c.highlight -> R.drawable.widget_pill; c.past -> R.drawable.widget_pill_past; else -> 0 },
                )
                v.setTextColor(name, if (next) DARK else muted)
                v.setTextColor(time, if (next) DARK else fg)
            }
            val w2 = w.city && c.s.cityName != null
            val d = dates(ctx, c)
            v.setTextViewText(R.id.city, if (w2) c.s.cityName else "")
            v.setTextViewText(R.id.dates, d)
            v.setViewVisibility(R.id.dates, if (d.isEmpty()) View.GONE else View.VISIBLE)
            v.setViewVisibility(R.id.header, if (w2 || d.isNotEmpty()) View.VISIBLE else View.GONE)
            return v
        }

        /** Redessine tous les widgets posés (rien à faire s'il n'y en a pas). */
        fun update(base: Context) {
            val mgr = AppWidgetManager.getInstance(base)
            val ids = mgr.getAppWidgetIds(ComponentName(base, PrayerWidget::class.java))
            if (ids.isEmpty()) return
            val ctx = Lang.wrap(base)
            val s = Prefs.load(base)

            val now = System.currentTimeMillis()
            val zone = ZoneId.systemDefault()
            val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
            val adj = s.calc.hijri
            val ram = { d: LocalDate -> Hijri.isRamadan(d, adj) }
            val tToday = computeDay(s.calc, today, ram)
            val shown = listOf(Prayer.Fajr, Prayer.Sunrise, Prayer.Dhuhr, Prayer.Asr, Prayer.Maghrib, Prayer.Isha)
                .filter { if (it == Prayer.Sunrise) s.widget.sunrise else it !in s.hidden }

            val content = if (tToday == null) Content(s, null, today, shown, null, null, false)
            else {
                // après ʿIchā, on reste sur aujourd'hui jusqu'à minuit (ʿIchā en terne, rien de doré)
                val day = tToday
                val highlight = shown.firstOrNull { !day[it].isNaN() && day[it] >= now }
                // la dernière passée : celle d'avant la prochaine (avant Fajr : ʿIchā de la veille)
                val past = if (highlight == null) shown.lastOrNull { !day[it].isNaN() && day[it] < now }
                else shown.indexOf(highlight).let { i -> if (i > 0) shown[i - 1] else shown.last() }.takeIf { it != highlight }
                Content(s, day, today, shown, highlight, past, night = now < tToday[Prayer.Sunrise] || now >= tToday[Prayer.Maghrib])
            }

            for (id in ids) {
                val views = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    // Android choisit lui-même selon la taille donnée par le lanceur
                    RemoteViews(
                        mapOf(
                            SizeF(110f, 40f) to build(base, ctx, content, compact = true),
                            SizeF(110f, COMPACT_MAX_DP) to build(base, ctx, content, compact = false),
                        ),
                    )
                } else {
                    val h = mgr.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 200)
                    build(base, ctx, content, compact = h in 1 until COMPACT_MAX_DP.toInt())
                }
                mgr.updateAppWidget(id, views)
            }

            // prochaine mise à jour : la prochaine heure affichée (les pastilles avancent) ou minuit (les dates)
            content.day ?: return
            val midnight = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val exact = listOfNotNull(content.highlight?.let { content.day[it].toLong() }, midnight).filter { it > now }
            val at = (exact.minOrNull() ?: midnight) + 1000
            val am = base.getSystemService(AlarmManager::class.java)
            // sans réveiller le téléphone : le widget n'est vu qu'écran allumé
            if (Scheduler.canScheduleExact(base)) am.setExact(AlarmManager.RTC, at, refreshIntent(base))
            else am.setWindow(AlarmManager.RTC, at, 60_000, refreshIntent(base))
        }
    }
}
