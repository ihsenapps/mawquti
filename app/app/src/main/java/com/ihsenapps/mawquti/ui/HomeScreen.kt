package com.ihsenapps.mawquti.ui

import com.ihsenapps.mawquti.data.hijri

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalContext
import com.ihsenapps.mawquti.R
import com.ihsenapps.mawquti.calc.DayTimes
import com.ihsenapps.mawquti.calc.Prayer
import com.ihsenapps.mawquti.data.AppSettings
import com.ihsenapps.mawquti.data.Hijri
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

val PrayerAr = mapOf(
    Prayer.Fajr to "الفجر", Prayer.Sunrise to "الشروق", Prayer.Dhuhr to "الظهر", Prayer.Asr to "العصر",
    Prayer.Sunset to "الغروب", Prayer.Maghrib to "المغرب", Prayer.Isha to "العشاء",
    Prayer.Midnight to "منتصف الليل", Prayer.Tahajjud to "الثلث الأخير",
)

/** Formats d'heure, avec les chiffres de la langue (arabes orientaux, persans, bengalis…). */
private var hhmm: Pair<Locale, DateTimeFormatter>? = null
internal fun hhmm(): DateTimeFormatter {
    val loc = Locale.getDefault()
    return hhmm?.takeIf { it.first == loc }?.second
        ?: DateTimeFormatter.ofPattern("HH:mm", loc).withDecimalStyle(java.time.format.DecimalStyle.of(loc)).also { hhmm = loc to it }
}
fun fmt(ms: Double): String =
    if (ms.isNaN()) "--:--" else Instant.ofEpochMilli(ms.toLong()).atZone(ZoneId.systemDefault()).format(hhmm())

/** « 1 h 12 », « 12 min 05 s » (selon la langue). */
fun countdown(ctx: android.content.Context, ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = (s / 3600).toInt()
    val m = ((s % 3600) / 60).toInt()
    return if (h > 0) ctx.getString(R.string.countdown_hm, h, m) else ctx.getString(R.string.countdown_ms, m, (s % 60).toInt())
}

/** « Samedi 19 décembre », dans la langue de l'interface. */
fun longDate(ctx: android.content.Context, d: LocalDate): String {
    val loc = ctx.resources.configuration.locales[0]
    return DateTimeFormatter.ofPattern(ctx.getString(R.string.date_pattern), loc).withDecimalStyle(java.time.format.DecimalStyle.of(loc)).format(d).replaceFirstChar { it.uppercase(loc) }
}

class NextPrayer(val prayer: Prayer, val time: Double)

/** Prochaine des 5 prières (Fajr du lendemain après ʿIchā). */
fun nextPrayer(now: Long, today: DayTimes?, tomorrow: DayTimes?): NextPrayer? {
    for (d in listOfNotNull(today, tomorrow)) {
        for (p in Prayer.entries.filter { it.isPrayer }) {
            val t = d[p]
            if (!t.isNaN() && t >= now) return NextPrayer(p, t)
        }
    }
    return null
}

@Composable
fun HomeScreen(
    settings: AppSettings,
    now: Long,
    date: LocalDate,
    times: DayTimes?,
    todayTimes: DayTimes?,
    tomorrowTimes: DayTimes?,
    onDate: (LocalDate) -> Unit,
    onImport: () -> Unit,
) {
    val pal = LocalPalette.current
    val today = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
    val visible = Prayer.entries.filter { it !in settings.hidden }
    val next = nextPrayer(now, todayTimes, tomorrowTimes)
    val hijri = Hijri.of(date, settings.calc.hijri)

    Column(
        Modifier
            .fillMaxSize()
            .pointerInput(date) {
                var acc = 0f
                detectHorizontalDragGestures(
                    onDragStart = { acc = 0f },
                    onDragEnd = {
                        // seulement aujourd'hui ⇄ lendemain (les autres jours : vue Mois)
                        if (acc < -120 && date == today) onDate(today.plusDays(1)) else if (acc > 120 && date != today) onDate(today)
                    },
                ) { _, d -> acc += d }
            }
            .padding(horizontal = 18.dp),
    ) {
        // ---- en-tête : lieu, date, date hégirienne
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, start = 4.dp, end = 4.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).clickable { onDate(today) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Pin, null, tint = pal.onSky.copy(alpha = 0.8f), modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(settings.cityName ?: stringResource(R.string.place_unset), style = q(13f, FontWeight.Medium), color = pal.onSky.copy(alpha = 0.85f))
                }
                Text(longDate(LocalContext.current, date), style = q(17f, FontWeight.Bold), color = pal.onSky)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Hijri.arabic(hijri), style = ar(17f), color = pal.onSky.copy(alpha = 0.9f))
                    if (!isArabicUi()) Text("  ·  " + Hijri.local(LocalContext.current, hijri), style = q(12f, FontWeight.Medium), color = pal.onSky.copy(alpha = 0.75f))
                }
            }
        }

        if (times == null) {
            Welcome(onImport)
            return@Column
        }

        // ---- arc du soleil + prochaine prière
        Box(Modifier.fillMaxWidth().height(196.dp).padding(top = 4.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                sunArc(todayTimes ?: times, now, pal.dark, visible)
            }
            Column(Modifier.fillMaxWidth().padding(top = 62.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (next != null) {
                    Text(stringResource(R.string.next_prayer), style = q(12f, FontWeight.Bold).copy(letterSpacing = androidx.compose.ui.unit.TextUnit(2f, androidx.compose.ui.unit.TextUnitType.Sp)), color = pal.onSky.copy(alpha = 0.9f))
                    Row {
                        if (!isArabicUi()) {
                            Text(prayerName(next.prayer), style = q(40f, FontWeight.Bold), color = pal.onSky, modifier = Modifier.alignByBaseline())
                            Spacer(Modifier.width(14.dp))
                        }
                        Text(PrayerAr.getValue(next.prayer), style = ar(42f, FontWeight.Bold), color = pal.onSky, modifier = Modifier.alignByBaseline())
                    }
                    Row {
                        // même taille partout, seul le compte à rebours en gras
                        val before = stringResource(R.string.in_before)
                        val after = stringResource(R.string.in_after)
                        if (before.isNotEmpty()) Text(before, style = q(17f, FontWeight.Medium), color = pal.onSky, modifier = Modifier.alignByBaseline())
                        Text(countdown(LocalContext.current, next.time.toLong() - now), style = q(17f, FontWeight.Bold), color = pal.onSky, modifier = Modifier.alignByBaseline())
                        if (after.isNotEmpty()) Text(after, style = q(17f, FontWeight.Medium), color = pal.onSky, modifier = Modifier.alignByBaseline())
                        Text("  ·  ${fmt(next.time)}", style = q(17f, FontWeight.Medium), color = pal.onSky, modifier = Modifier.alignByBaseline())
                    }
                }
            }
        }

        // ---- liste des horaires du jour affiché
        val highlight: Prayer? = when {
            date == today -> visible.firstOrNull { !times[it].isNaN() && times[it] >= now }
            date == today.plusDays(1) && todayTimes != null && visible.none { !todayTimes[it].isNaN() && todayTimes[it] >= now } -> visible.firstOrNull()
            else -> null
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).padding(top = 10.dp)
                .clip(RoundedCornerShape(24.dp)).background(pal.card)
                .border(1.dp, pal.cardBorder, RoundedCornerShape(24.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            for (p in visible) {
                val t = times[p]
                val past = date < today || (date == today && !t.isNaN() && t < now)
                PrayerRow(p, t, cur = p == highlight, past = past && p != highlight, alarm = settings.alarm(p), Modifier.weight(1f))
            }
        }

        // ---- changer de jour
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            if (date == today) DayButton(Icons.ChevronRight, stringResource(R.string.tomorrow), iconAfter = true) { onDate(today.plusDays(1)) }
            else DayButton(Icons.ChevronLeft, stringResource(R.string.today)) { onDate(today) }
        }
    }
}

@Composable
private fun PrayerRow(p: Prayer, t: Double, cur: Boolean, past: Boolean, alarm: com.ihsenapps.mawquti.data.PrayerAlarm, modifier: Modifier) {
    val pal = LocalPalette.current
    val fg = if (cur) pal.currentText else pal.cardText
    Row(
        modifier.fillMaxWidth().alpha(if (past) 0.55f else 1f)
            .clip(RoundedCornerShape(16.dp))
            .then(if (cur) Modifier.background(Brush.horizontalGradient(pal.current)) else Modifier)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // français · arabe (aligné à droite) · cloche · heure, sur une même ligne de base
        Row(Modifier.weight(1f)) {
            if (isArabicUi()) Text(PrayerAr.getValue(p), style = ar(18f, FontWeight.Bold), color = fg, maxLines = 1, modifier = Modifier.weight(1f).alignByBaseline())
            else {
                Text(prayerName(p), style = q(16f, FontWeight.Bold), color = fg, maxLines = 1, modifier = Modifier.alignByBaseline())
                Text(PrayerAr.getValue(p), style = ar(17f), color = fg.copy(alpha = 0.85f), textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.weight(1f).alignByBaseline())
            }
            Box(Modifier.width(34.dp).align(Alignment.CenterVertically), contentAlignment = Alignment.Center) {
                when {
                    alarm.sound -> Icon(Icons.Speaker, stringResource(R.string.cd_adhan), tint = fg.copy(alpha = 0.7f), modifier = Modifier.size(17.dp))
                    alarm.notify -> Icon(Icons.Bell, stringResource(R.string.cd_notification), tint = fg.copy(alpha = 0.6f), modifier = Modifier.size(15.dp))
                }
            }
            Text(fmt(t), style = q(18f, FontWeight.Bold), color = fg, textAlign = TextAlign.End, modifier = Modifier.width(58.dp).alignByBaseline())
        }
    }
}

@Composable
private fun DayArrow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val pal = LocalPalette.current
    Box(
        Modifier.size(38.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.16f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = pal.onSky, modifier = Modifier.size(20.dp)) }
}

@Composable
private fun DayButton(icon: androidx.compose.ui.graphics.vector.ImageVector?, label: String, iconAfter: Boolean = false, onClick: () -> Unit) {
    val pal = LocalPalette.current
    val c = if (pal.dark) pal.onSky else pal.navText
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(pal.nav).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null && !iconAfter) Icon(icon, null, tint = c, modifier = Modifier.size(18.dp))
        Text(label, style = q(13f, FontWeight.Bold), color = c, modifier = Modifier.padding(horizontal = 4.dp))
        if (icon != null && iconAfter) Icon(icon, null, tint = c, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun Welcome(onImport: () -> Unit) {
    val pal = LocalPalette.current
    Column(
        Modifier.fillMaxWidth().padding(top = 40.dp).clip(RoundedCornerShape(24.dp)).background(pal.card)
            .border(1.dp, pal.cardBorder, RoundedCornerShape(24.dp)).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("مَوْقُوتِي", style = ar(30f, FontWeight.Bold), color = pal.cardText)
        Text("كِتَابًا مَّوْقُوتًا", style = ar(18f), color = pal.cardTextMuted)
        Spacer(Modifier.height(14.dp))
        Text(
            stringResource(R.string.welcome_text),
            style = q(15f, FontWeight.Medium), color = pal.cardText, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        PillButton(stringResource(R.string.import_backup), onClick = onImport)
    }
}

@Composable
fun rememberToday(now: Long): LocalDate = remember(now / 60_000) {
    Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
}
