package com.bdzapps.salat.ui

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
import com.bdzapps.salat.calc.DayTimes
import com.bdzapps.salat.calc.Prayer
import com.bdzapps.salat.data.AppSettings
import com.bdzapps.salat.data.Hijri
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

val PrayerFr = mapOf(
    Prayer.Fajr to "Fajr", Prayer.Sunrise to "Chourouq", Prayer.Dhuhr to "Dhohr", Prayer.Asr to "ʿAṣr",
    Prayer.Sunset to "Coucher du soleil", Prayer.Maghrib to "Maghrib", Prayer.Isha to "ʿIchā",
    Prayer.Midnight to "Milieu de la nuit", Prayer.Tahajjud to "Dernier tiers",
)
val PrayerAr = mapOf(
    Prayer.Fajr to "الفجر", Prayer.Sunrise to "الشروق", Prayer.Dhuhr to "الظهر", Prayer.Asr to "العصر",
    Prayer.Sunset to "الغروب", Prayer.Maghrib to "المغرب", Prayer.Isha to "العشاء",
    Prayer.Midnight to "منتصف الليل", Prayer.Tahajjud to "الثلث الأخير",
)

private val hhmm = DateTimeFormatter.ofPattern("HH:mm")
fun fmt(ms: Double): String =
    if (ms.isNaN()) "--:--" else Instant.ofEpochMilli(ms.toLong()).atZone(ZoneId.systemDefault()).format(hhmm)

/** « 1 h 12 », « 12 min 05 s ». */
fun countdown(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    return if (h > 0) "$h h ${"%02d".format(m)}" else "$m min ${"%02d".format(s % 60)} s"
}

fun frenchDate(d: LocalDate): String {
    val day = d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.FRENCH).replaceFirstChar { it.uppercase() }
    val month = d.month.getDisplayName(TextStyle.FULL, Locale.FRENCH)
    return "$day ${d.dayOfMonth} $month"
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
    val hijri = Hijri.of(date, settings.calc.hijriDateAdjustment)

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
                    Text(settings.cityName ?: "Lieu non réglé", style = q(13f, FontWeight.Medium), color = pal.onSky.copy(alpha = 0.85f))
                }
                Text(frenchDate(date), style = q(17f, FontWeight.Bold), color = pal.onSky)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Hijri.arabic(hijri), style = ar(17f), color = pal.onSky.copy(alpha = 0.9f))
                    Text("  ·  " + Hijri.french(hijri), style = q(12f, FontWeight.Medium), color = pal.onSky.copy(alpha = 0.75f))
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
                    Text("PROCHAINE PRIÈRE", style = q(12f, FontWeight.Bold).copy(letterSpacing = androidx.compose.ui.unit.TextUnit(2f, androidx.compose.ui.unit.TextUnitType.Sp)), color = pal.onSky.copy(alpha = 0.9f))
                    Row {
                        Text(PrayerFr.getValue(next.prayer), style = q(40f, FontWeight.Bold), color = pal.onSky, modifier = Modifier.alignByBaseline())
                        Spacer(Modifier.width(14.dp))
                        Text(PrayerAr.getValue(next.prayer), style = ar(42f, FontWeight.Bold), color = pal.onSky, modifier = Modifier.alignByBaseline())
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("dans ", style = q(15f, FontWeight.Medium), color = pal.onSky)
                        Text(countdown(next.time.toLong() - now), style = q(22f, FontWeight.Bold), color = pal.onSky)
                        Text("  ·  ${fmt(next.time)}", style = q(15f, FontWeight.Medium), color = pal.onSky)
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
            if (date == today) DayButton(Icons.ChevronRight, "Lendemain", iconAfter = true) { onDate(today.plusDays(1)) }
            else DayButton(Icons.ChevronLeft, "Aujourd'hui") { onDate(today) }
        }
    }
}

@Composable
private fun PrayerRow(p: Prayer, t: Double, cur: Boolean, past: Boolean, alarm: com.bdzapps.salat.data.PrayerAlarm, modifier: Modifier) {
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
            Text(PrayerFr.getValue(p), style = q(16f, FontWeight.Bold), color = fg, maxLines = 1, modifier = Modifier.alignByBaseline())
            Text(PrayerAr.getValue(p), style = ar(17f), color = fg.copy(alpha = 0.85f), textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.weight(1f).alignByBaseline())
            Box(Modifier.width(34.dp).align(Alignment.CenterVertically), contentAlignment = Alignment.Center) {
                when {
                    alarm.sound -> Icon(Icons.Speaker, "Adhan", tint = fg.copy(alpha = 0.7f), modifier = Modifier.size(17.dp))
                    alarm.notify -> Icon(Icons.Bell, "Notification", tint = fg.copy(alpha = 0.6f), modifier = Modifier.size(15.dp))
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
            "Pour commencer, importe ta configuration depuis une sauvegarde (par exemple le fichier exporté par al-azan : Réglages > Sauvegarde > Exporter les données).",
            style = q(15f, FontWeight.Medium), color = pal.cardText, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        PillButton("Importer une sauvegarde", onClick = onImport)
    }
}

@Composable
fun rememberToday(now: Long): LocalDate = remember(now / 60_000) {
    Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
}
