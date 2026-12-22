package com.ihsenapps.mawquti.ui

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import com.ihsenapps.mawquti.R
import com.ihsenapps.mawquti.calc.DayTimes
import com.ihsenapps.mawquti.data.Adhkar
import com.ihsenapps.mawquti.data.Slot
import com.ihsenapps.mawquti.data.SlotTime

/** Onglet Rappels : créneau d'adhkar en cours (ou le prochain) et créneaux du jour. */
@Composable
fun RemindersScreen(
    now: Long, today: DayTimes?, tomorrow: DayTimes?, on: (Slot) -> Boolean, done: (Slot) -> Boolean, onOpen: (Slot) -> Unit,
    below: @Composable () -> Unit = {},
) {
    val pal = LocalPalette.current
    Column(Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 18.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp, start = 4.dp)) {
            if (!isArabicUi()) {
                Text(stringResource(R.string.tab_reminders), style = q(28f, FontWeight.Bold), color = pal.onSky, modifier = Modifier.alignByBaseline())
                Spacer(Modifier.width(10.dp))
            }
            Text("الأذكار", style = ar(26f, FontWeight.Bold), color = pal.onSky.copy(alpha = 0.9f), modifier = Modifier.alignByBaseline())
        }
        if (today == null) return@Column

        // ---- en ce moment, sinon le prochain créneau
        val cur = Adhkar.current(now, today, on)
        val next = if (cur == null) Adhkar.next(now, today, tomorrow, on) else null
        val shown = next?.first
        if (shown != null) {
            // aucun créneau en cours : le prochain, compact, sur une ligne (le créneau en cours est surligné dans la liste)
            val active = cur != null
            val fg = if (active) pal.currentText else pal.cardText
            Column(
                Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(20.dp))
                    .then(if (active) Modifier.background(Brush.horizontalGradient(pal.current)) else Modifier.background(pal.card))
                    .border(1.dp, pal.cardBorder, RoundedCornerShape(20.dp)).clickable { onOpen(shown.slot) }.padding(horizontal = 18.dp, vertical = 12.dp),
            ) {
                Text(
                    stringResource(if (active) R.string.slot_now else R.string.slot_next),
                    style = q(11f, FontWeight.Bold).copy(letterSpacing = TextUnit(2f, TextUnitType.Sp)), color = fg.copy(alpha = if (active) 0.85f else 0.55f),
                )
                Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                    if (!isArabicUi()) {
                        Text(stringResource(shown.slot.label), style = q(17f, FontWeight.Bold), color = fg, maxLines = 1, modifier = Modifier.alignByBaseline())
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(shown.slot.ar, style = ar(16f), color = fg.copy(alpha = 0.85f), maxLines = 1, modifier = Modifier.weight(1f).alignByBaseline())
                    Text(
                        when {
                            active -> stringResource(R.string.until_time, fmt(shown.end))
                            next?.second == true -> stringResource(R.string.tomorrow_at, fmt(shown.start))
                            else -> stringResource(R.string.from_time, fmt(shown.start))
                        },
                        style = q(15f, FontWeight.Medium), color = fg, maxLines = 1, modifier = Modifier.alignByBaseline(),
                    )
                }
            }
        }

        // ---- créneaux du jour
        Text(
            stringResource(R.string.today), style = q(13f, FontWeight.Bold), color = pal.onSky.copy(alpha = 0.85f),
            modifier = Modifier.padding(start = 6.dp, top = 18.dp, bottom = 6.dp),
        )
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(pal.card)
                .border(1.dp, pal.cardBorder, RoundedCornerShape(24.dp)).padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            for (s in Adhkar.slots(today, on)) SlotRow(s, cur = s.slot == cur?.slot, past = s.end <= now, done = done(s.slot)) { onOpen(s.slot) }
        }
        // ---- notifications, du'a du jour
        below()
        Spacer(Modifier.height(18.dp))
    }
}

/** Carte de l'onglet Rappels. */
@Composable
fun RemCard(content: @Composable () -> Unit) {
    val pal = LocalPalette.current
    Column(
        Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(24.dp)).background(pal.card)
            .border(1.dp, pal.cardBorder, RoundedCornerShape(24.dp)).padding(16.dp),
    ) { content() }
}

@Composable
private fun SlotRow(s: SlotTime, cur: Boolean, past: Boolean, done: Boolean, onClick: () -> Unit) {
    val pal = LocalPalette.current
    val fg = if (cur) pal.currentText else pal.cardText
    Row(
        Modifier.fillMaxWidth().height(58.dp).alpha(if (past && !cur) 0.55f else 1f)
            .clip(RoundedCornerShape(16.dp))
            .then(if (cur) Modifier.background(Brush.horizontalGradient(pal.current)) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f)) {
            if (isArabicUi()) Text(s.slot.ar, style = ar(18f, FontWeight.Bold), color = fg, maxLines = 1, modifier = Modifier.weight(1f).alignByBaseline())
            else {
                Text(stringResource(s.slot.label), style = q(16f, FontWeight.Bold), color = fg, maxLines = 1, modifier = Modifier.alignByBaseline())
                Text(s.slot.ar, style = ar(16f), color = fg.copy(alpha = 0.85f), textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.weight(1f).padding(end = 12.dp).alignByBaseline())
            }
            Text("${fmt(s.start)} – ${fmt(s.end)}", style = q(16f, FontWeight.Bold), color = fg, textAlign = TextAlign.End, modifier = Modifier.alignByBaseline())
        }
        if (done) Icon(Icons.Check, null, tint = if (cur) fg else DoneGreen, modifier = Modifier.padding(start = 10.dp).size(22.dp))
    }
}
