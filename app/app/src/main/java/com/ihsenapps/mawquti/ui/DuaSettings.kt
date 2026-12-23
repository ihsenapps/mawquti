package com.ihsenapps.mawquti.ui

import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.ihsenapps.mawquti.R
import com.ihsenapps.mawquti.alarm.DuaScheduler
import com.ihsenapps.mawquti.data.Dua
import com.ihsenapps.mawquti.data.DuaPack
import com.ihsenapps.mawquti.data.DuaStore
import java.time.LocalTime

private fun hm(min: Int): String = LocalTime.of(min / 60 % 24, min % 60).format(hhmm())

/** Section « Du'a du jour » de la carte Rappels. */
@Composable
fun DuaSection(d: DuaStore, onChoose: (DuaPack?) -> Unit) {
    val pal = LocalPalette.current
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.dua_today), style = q(15f, FontWeight.Bold), color = pal.cardText, modifier = Modifier.weight(1f))
        Switch(
            checked = d.enabled, onCheckedChange = d::putEnabled,
            colors = SwitchDefaults.colors(checkedTrackColor = pal.current.first(), checkedThumbColor = pal.currentText),
        )
    }
    Text(stringResource(R.string.dua_hint), style = q(13f, FontWeight.Medium), color = pal.cardTextMuted, modifier = Modifier.padding(bottom = 6.dp))
    Column(Modifier.alpha(if (d.enabled) 1f else 0.4f)) {
        fun pick(min: Int, done: (Int) -> Unit) {
            if (!d.enabled) return
            TimePickerDialog(ctx, { _, h, m -> done(h * 60 + m) }, min / 60, min % 60, DateFormat.is24HourFormat(ctx)).show()
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.dua_window), style = q(14f, FontWeight.Medium), color = pal.cardTextMuted, modifier = Modifier.weight(1f))
            TimeChip(hm(d.start)) { pick(d.start) { d.putWindow(it, d.end) } }
            Text("–", style = q(15f, FontWeight.Bold), color = pal.cardText, modifier = Modifier.padding(horizontal = 6.dp))
            TimeChip(hm(d.end)) { pick(d.end) { d.putWindow(d.start, it) } }
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = d.enabled) { onChoose(null) }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.duas_selected, d.selected().size, d.all().size),
                style = q(15f, FontWeight.Bold), color = pal.cardText, modifier = Modifier.weight(1f),
            )
            Icon(Icons.ChevronRight, null, tint = pal.cardTextMuted, modifier = Modifier.size(20.dp))
        }
        // les trois paquets : appui sur le nom → page de choix dépliée sur ce paquet ; case → tout le paquet
        for (pack in DuaPack.entries) {
            val list = d.of(pack)
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = d.enabled) { onChoose(pack) }.padding(start = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(packTitle(pack)), style = q(15f, FontWeight.Medium), color = pal.cardText, modifier = Modifier.weight(1f))
                Text("${list.count(d::isOn)} / ${list.size}", style = q(14f, FontWeight.Medium), color = pal.cardTextMuted)
                PackCheck(list.count(d::isOn), list.size, enabled = d.enabled) { on -> d.putOn(list.map { it.id }, on) }
            }
        }
        val sent = stringResource(R.string.dua_sent)
        Text(
            stringResource(R.string.dua_preview), style = q(14f, FontWeight.Bold), color = pal.accent,
            modifier = Modifier.clip(RoundedCornerShape(12.dp))
                .clickable(enabled = d.enabled) {
                    DuaScheduler.post(ctx, d.pick(advance = false))
                    // pas de bandeau : on dit où la trouver
                    android.widget.Toast.makeText(ctx, sent, android.widget.Toast.LENGTH_LONG).show()
                }.padding(vertical = 6.dp),
        )
    }
}

@Composable
private fun TimeChip(label: String, onClick: () -> Unit) {
    val pal = LocalPalette.current
    Text(
        label, style = q(15f, FontWeight.Bold), color = pal.cardText,
        modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, pal.cardTextMuted.copy(alpha = 0.5f), RoundedCornerShape(50))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 6.dp),
    )
}

/** Page « Du'as à tirer » : trois paquets repliables, tout coché par défaut. */
@Composable
fun DuaPicker(d: DuaStore, modifier: Modifier = Modifier, initialOpen: DuaPack? = null) {
    val open = remember { mutableStateOf(setOfNotNull(initialOpen)) }
    var editing by remember { mutableStateOf<Dua?>(null) }
    var removing by remember { mutableStateOf<Dua?>(null) }
    var adding by remember { mutableStateOf<DuaPack?>(null) }
    LazyColumn(modifier) {
        for (pack in DuaPack.entries) {
            val list = d.of(pack)
            item(key = "h-$pack") {
                PackHeader(
                    pack, list.count(d::isOn), list.size, pack in open.value,
                    onToggleOpen = { open.value = if (pack in open.value) open.value - pack else open.value + pack },
                    onAll = { on -> d.putOn(list.map { it.id }, on) },
                )
            }
            if (pack in open.value) {
                item(key = "hint-$pack") {
                    Text(
                        stringResource(R.string.dua_mine_hint), style = q(13f, FontWeight.Medium), color = LocalPalette.current.cardTextMuted,
                        modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 4.dp),
                    )
                }
                items(list, key = { it.id }) { dua ->
                    // du'a ajoutée : modifier ou supprimer ; du'a du Coran : seulement la retirer
                    DuaRow(dua, d.isOn(dua), onCheck = { d.putOn(listOf(dua.id), it) }, onLong = { if (d.isMine(dua)) editing = dua else removing = dua })
                }
                item(key = "add-$pack") {
                    Text(
                        "+  " + stringResource(R.string.dua_add), style = q(15f, FontWeight.Bold), color = LocalPalette.current.accent,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { adding = pack }.padding(12.dp),
                    )
                }
                val gone = d.removedIn(pack)
                if (gone > 0) item(key = "restore-$pack") {
                    Text(
                        stringResource(R.string.dua_restore, gone), style = q(14f, FontWeight.Bold), color = LocalPalette.current.cardTextMuted,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { d.restore(pack) }.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
    adding?.let { pk -> DuaDialog("", onDelete = null, onDismiss = { adding = null }) { d.addMine(it, pk); adding = null } }
    removing?.let { e ->
        AlertDialog(
            onDismissRequest = { removing = null },
            text = { Text(stringResource(R.string.dua_remove_confirm), style = q(16f, FontWeight.Medium)) },
            confirmButton = {
                TextButton(onClick = { d.remove(e); removing = null }) {
                    Text(stringResource(R.string.delete), style = q(15f, FontWeight.Bold), color = androidx.compose.ui.graphics.Color(0xFFD9534F))
                }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(stringResource(R.string.cancel), style = q(15f, FontWeight.Bold)) } },
        )
    }
    editing?.let { e ->
        DuaDialog(e.ar, onDelete = { d.deleteMine(e.id); editing = null }, onDismiss = { editing = null }) { d.editMine(e.id, it); editing = null }
    }
}

@Composable
private fun PackHeader(pack: DuaPack, on: Int, total: Int, open: Boolean, onToggleOpen: () -> Unit, onAll: (Boolean) -> Unit) {
    val pal = LocalPalette.current
    val title = stringResource(packTitle(pack))
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(18.dp)).background(pal.card)
            .border(1.dp, pal.cardBorder, RoundedCornerShape(18.dp)).clickable(onClick = onToggleOpen).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        Icon(
            Icons.ChevronRight, null, tint = pal.cardTextMuted,
            modifier = Modifier.size(20.dp).rotate(if (open) (if (rtl) -90f else 90f) else 0f),
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = q(16f, FontWeight.Bold), color = pal.cardText)
            Text("$on / $total", style = q(13f, FontWeight.Medium), color = pal.cardTextMuted)
        }
        PackCheck(on, total, onAll = onAll)
    }
}

private fun packTitle(pack: DuaPack) = when (pack) {
    DuaPack.Rabbana -> R.string.pack_rabbana; DuaPack.Rabbi -> R.string.pack_rabbi; DuaPack.Mine -> R.string.pack_mine
}

/** Case à trois états d'un paquet : toutes, une partie (tiret), aucune ; un appui coche tout, sauf si tout est déjà coché. */
@Composable
private fun PackCheck(on: Int, total: Int, enabled: Boolean = true, onAll: (Boolean) -> Unit) {
    val pal = LocalPalette.current
    val state = when {
        total == 0 || on == 0 -> androidx.compose.ui.state.ToggleableState.Off
        on == total -> androidx.compose.ui.state.ToggleableState.On
        else -> androidx.compose.ui.state.ToggleableState.Indeterminate
    }
    androidx.compose.material3.TriStateCheckbox(
        state = state, onClick = { onAll(on != total) }, enabled = enabled && total > 0,
        colors = CheckboxDefaults.colors(checkedColor = pal.current.first(), checkmarkColor = pal.currentText, uncheckedColor = pal.cardTextMuted),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DuaRow(dua: Dua, on: Boolean, onCheck: (Boolean) -> Unit, onLong: (() -> Unit)?) {
    val pal = LocalPalette.current
    // milieu de la première ligne du texte (px), pour y centrer la case à cocher
    var firstLine by remember { mutableStateOf(0f) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .combinedClickable(onClick = { onCheck(!on) }, onLongClick = onLong).padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Checkbox(
            checked = on, onCheckedChange = onCheck,
            modifier = Modifier.offset { androidx.compose.ui.unit.IntOffset(0, (firstLine - with(density) { 24.dp.toPx() }).toInt()) },
            colors = CheckboxDefaults.colors(checkedColor = pal.current.first(), checkmarkColor = pal.currentText, uncheckedColor = pal.onSky.copy(alpha = 0.7f)),
        )
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            // la référence en gris d'abord (à droite), puis la du'a en entier ;
            // isolée pour que « 2:285 » ne s'inverse pas, plus petite et centrée sur le corps des lettres arabes
            val text = androidx.compose.ui.text.buildAnnotatedString {
                if (dua.ref.isNotEmpty()) {
                    withStyle(
                        androidx.compose.ui.text.SpanStyle(
                            color = pal.onSky.copy(alpha = 0.5f), fontFamily = Quicksand,
                            fontSize = androidx.compose.ui.unit.TextUnit(14f, androidx.compose.ui.unit.TextUnitType.Sp),
                            baselineShift = androidx.compose.ui.text.style.BaselineShift(0.04f),
                        ),
                    ) { append("\u2066" + dua.ref + "\u2069") }
                    append("\u00A0\u00A0")
                }
                append(dua.ar)
            }
            Text(
                text, style = ar(19f).copy(textDirection = androidx.compose.ui.text.style.TextDirection.Rtl), color = pal.onSky,
                textAlign = androidx.compose.ui.text.style.TextAlign.Right,
                onTextLayout = { firstLine = (it.getLineTop(0) + it.getLineBottom(0)) / 2f },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun DuaDialog(initial: String, onDelete: (() -> Unit)?, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (onDelete == null) R.string.dua_add else R.string.pack_mine), style = q(20f, FontWeight.Bold)) },
        text = {
            OutlinedTextField(
                value = text, onValueChange = { text = it }, textStyle = ar(20f), minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(text) }, enabled = text.isNotBlank()) { Text(stringResource(R.string.save), style = q(15f, FontWeight.Bold)) }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (onDelete != null) TextButton(onClick = onDelete) {
                    Text(stringResource(R.string.delete), style = q(15f, FontWeight.Bold), color = androidx.compose.ui.graphics.Color(0xFFD9534F))
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), style = q(15f, FontWeight.Bold)) }
            }
        },
    )
}
