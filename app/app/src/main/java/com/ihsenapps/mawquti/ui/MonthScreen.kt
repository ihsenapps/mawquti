package com.ihsenapps.mawquti.ui

import com.ihsenapps.mawquti.data.hijri

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.ihsenapps.mawquti.calc.Prayer
import com.ihsenapps.mawquti.calc.computeDay
import com.ihsenapps.mawquti.data.AppSettings
import com.ihsenapps.mawquti.data.Hijri
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale


/** Toutes les heures d'un mois hégirien, visibles sans défiler. */
@Composable
fun MonthScreen(settings: AppSettings, today: LocalDate, onPick: (LocalDate) -> Unit) {
    val pal = LocalPalette.current
    val ctx = LocalContext.current
    val loc = ctx.resources.configuration.locales[0]
    val arUi = isArabicUi()
    val calc = settings.calc
    val adj = calc.hijri
    // un jour quelconque du mois hégirien affiché
    var anchor by remember { mutableStateOf(today) }
    val (start, end) = remember(anchor, adj) { Hijri.monthRange(anchor, adj) }
    val thisMonth = today in start..end
    val next = { anchor = end.plusDays(1) }
    val prev = { anchor = start.minusDays(1) }
    // les 6 colonnes de la journée (on retire celles que l'utilisateur a masquées)
    val cols = listOf(Prayer.Fajr, Prayer.Sunrise, Prayer.Dhuhr, Prayer.Asr, Prayer.Maghrib, Prayer.Isha)
        .filter { it !in settings.hidden }
    val days = remember(calc, start, end) {
        generateSequence(start) { it.plusDays(1) }.takeWhile { it <= end }.map { date ->
            date to computeDay(calc, date) { Hijri.isRamadan(it, adj) }
        }.toList()
    }
    val h = Hijri.of(start, adj)
    fun gm(d: LocalDate) = d.month.getDisplayName(TextStyle.FULL_STANDALONE, loc)
    val gregRange = when {
        start.month == end.month -> gm(start) + String.format(" %d", start.year)
        start.year == end.year -> gm(start) + " – " + gm(end) + String.format(" %d", end.year)
        else -> gm(start) + String.format(" %d – ", start.year) + gm(end) + String.format(" %d", end.year)
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 14.dp)
            .pointerInput(start) {
                var acc = 0f
                detectHorizontalDragGestures(
                    onDragStart = { acc = 0f },
                    onDragEnd = { if (acc < -120) next() else if (acc > 120) prev() },
                ) { _, d -> acc += d }
            },
    ) {
        // ---- en-tête : mois, mois hégiriens, flèches
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row {
                    if (!arUi) {
                        Text(Hijri.monthName(ctx, h.month) + " " + String.format("%d", h.year), style = q(21f, FontWeight.Bold), color = pal.onSky, maxLines = 1, modifier = Modifier.alignByBaseline())
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(Hijri.monthAr(h.month) + if (arUi) " " + Hijri.arDigits(h.year) else "", style = ar(23f, FontWeight.Bold), color = pal.onSky, maxLines = 1, modifier = Modifier.alignByBaseline())
                }
                Text(gregRange, style = q(13f, FontWeight.Medium), color = pal.onSky.copy(alpha = 0.85f))
            }
            if (!thisMonth) {
                Text(
                    stringResource(R.string.this_month), style = q(12f, FontWeight.Bold), color = pal.onSky,
                    modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.2f))
                        .clickable { anchor = today }.padding(horizontal = 10.dp, vertical = 6.dp),
                )
                Spacer(Modifier.width(6.dp))
            }
            Arrow(Icons.ChevronLeft, stringResource(R.string.prev_month), prev)
            Spacer(Modifier.width(6.dp))
            Arrow(Icons.ChevronRight, stringResource(R.string.next_month), next)
        }

        // ---- tableau
        Column(
            Modifier.fillMaxWidth().weight(1f).padding(bottom = 6.dp)
                .clip(RoundedCornerShape(20.dp)).background(pal.card)
                .border(1.dp, pal.cardBorder, RoundedCornerShape(20.dp))
                .padding(horizontal = 6.dp, vertical = 4.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.day), style = q(11f, FontWeight.Bold), color = pal.cardTextMuted, modifier = Modifier.weight(1.75f).padding(start = 6.dp))
                for (p in cols) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (arUi) Text(PrayerAr.getValue(p), style = ar(12f, FontWeight.Bold), color = pal.cardTextMuted, maxLines = 1)
                        else {
                            Text(stringResource(prayerShortRes(p)), style = q(11f, FontWeight.Bold), color = pal.cardTextMuted, maxLines = 1)
                            Text(PrayerAr.getValue(p), style = ar(11f), color = pal.cardTextMuted, maxLines = 1)
                        }
                    }
                }
            }
            for ((date, t) in days) {
                val isToday = date == today
                val friday = date.dayOfWeek == DayOfWeek.FRIDAY
                val fg = if (isToday) pal.currentText else pal.cardText
                val hd = Hijri.of(date, adj).day
                val white = hd in 13..15 // jours blancs (ayyām al-bīḍ)
                Row(
                    Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(10.dp))
                        .then(
                            when {
                                isToday -> Modifier.background(Brush.horizontalGradient(pal.current))
                                white -> Modifier.background(
                                    if (pal.dark) Brush.horizontalGradient(listOf(Color(0xFFF4F1EA).copy(alpha = 0.30f), Color(0xFFDCE4F2).copy(alpha = 0.16f)))
                                    else Brush.horizontalGradient(listOf(Color.White, Color(0xFFEFF3FA)))
                                ).border(1.dp, Color.White.copy(alpha = if (pal.dark) 0.35f else 0.9f), RoundedCornerShape(10.dp))
                                friday -> Modifier.background(pal.cardText.copy(alpha = 0.07f))
                                else -> Modifier
                            },
                        )
                        .clickable { onPick(date) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(Modifier.weight(1.75f).padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(String.format("%d", hd), style = q(14f, FontWeight.Bold), color = fg, modifier = Modifier.width(21.dp))
                        Box(Modifier.width(9.dp)) {
                            if (white) Box(Modifier.size(7.dp).clip(RoundedCornerShape(50)).background(Color(0xFFFFFBEF)).border(1.dp, fg.copy(alpha = 0.45f), RoundedCornerShape(50)))
                        }
                        Text(
                            // le 1er du mois grégorien (et le 1er jour affiché) : le mois à la place du jour de semaine
                            if (date.dayOfMonth == 1 || date == start) String.format("%d ", date.dayOfMonth) + date.month.getDisplayName(TextStyle.SHORT, loc)
                            else date.dayOfWeek.getDisplayName(TextStyle.SHORT, loc).let { w -> if (w.first().code < 0x250) w.take(4).trimEnd('.') else w } + String.format(" %d", date.dayOfMonth),
                            style = q(10f, FontWeight.Medium), color = fg.copy(alpha = 0.65f), maxLines = 1,
                        )
                    }
                    for (p in cols) {
                        Text(
                            t?.let { fmt(it[p]) } ?: "--:--", style = q(12.5f, if (isToday) FontWeight.Bold else FontWeight.Medium),
                            color = fg, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Arrow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val pal = LocalPalette.current
    Box(
        Modifier.size(36.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.18f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = pal.onSky, modifier = Modifier.size(20.dp)) }
}
