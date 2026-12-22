package com.ihsenapps.mawquti.ui

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.ihsenapps.mawquti.R
import com.ihsenapps.mawquti.data.AdhkarProgress
import com.ihsenapps.mawquti.data.AdhkarText
import com.ihsenapps.mawquti.data.Dhikr
import com.ihsenapps.mawquti.data.Slot
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Couleur « fait » (vert émeraude, lisible sur le ciel clair comme sombre). */
val DoneGreen = Color(0xFF2E9E6E)
private const val BASMALA = "بِسْمِ اللَّهِ الرَّحْمَنِ الرَّحِيمِ"

/** Lecteur des adhkar d'un créneau : un dhikr par page ; toute la carte se touche pour compter ; une page finale. */
@Composable
fun AdhkarReader(slot: Slot, day: LocalDate, store: AdhkarProgress, onClose: () -> Unit) {
    val pal = LocalPalette.current
    val list = AdhkarText.of(slot)
    val n = list.size
    val counts = store.counts(day, slot)
    // on reprend au premier dhikr non terminé
    val first = remember(slot, day) { list.indices.firstOrNull { counts[it] < list[it].times } ?: n }
    val pager = rememberPagerState(initialPage = first) { n + 1 }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val page = pager.currentPage

    fun tap(p: Int) {
        val c = counts[p]; val t = list[p].times
        if (c >= t) return
        store.set(day, slot, p, c + 1)
        // compte atteint : double vibration ; l'utilisateur glisse lui-même vers la suite
        if (c + 1 == t) vibrateTwice(ctx) else vibrate(ctx, 12)
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        // ---- en-tête : fermer, créneau, position, taille du texte
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(Icons.Close, onClick = onClose)
            // « Soir · أذكار المساء » sur une seule ligne, au niveau des boutons
            Row(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                if (!isArabicUi()) {
                    Text(stringResource(slot.label), style = q(18f, FontWeight.Bold), color = pal.onSky, maxLines = 1, modifier = Modifier.alignByBaseline())
                    Text(" · ", style = q(18f, FontWeight.Bold), color = pal.onSky.copy(alpha = 0.7f), modifier = Modifier.alignByBaseline())
                }
                Text(slot.ar, style = ar(17f, FontWeight.Bold), color = pal.onSky.copy(alpha = 0.9f), maxLines = 1, modifier = Modifier.weight(1f, fill = false).alignByBaseline())
            }
            SizeButton("A−") { store.changeTextSize(-2f) }
            Spacer(Modifier.width(6.dp))
            SizeButton("A+") { store.changeTextSize(2f) }
        }
        // ---- progression
        val frac by animateFloatAsState(store.doneCount(day, slot) / n.toFloat(), label = "progress")
        Box(Modifier.fillMaxWidth().padding(top = 10.dp).height(5.dp).clip(RoundedCornerShape(50)).background(pal.onSky.copy(alpha = 0.22f))) {
            Box(Modifier.fillMaxWidth(frac).fillMaxHeight().clip(RoundedCornerShape(50)).background(DoneGreen))
        }

        HorizontalPager(pager, Modifier.weight(1f).padding(top = 12.dp), pageSpacing = 16.dp) { p ->
            if (p < n) DhikrCard(list[p], counts[p], store, onTap = { tap(p) }, onReset = { store.set(day, slot, p, 0); vibrate(ctx, 30) })
            else DonePage(
                onRestart = { store.reset(day, slot); scope.launch { pager.scrollToPage(0) } },
                onClose = onClose,
            )
        }

        // ---- tout en bas : position dans la liste (≡, sans fond) et répétitions (pastille qui se touche)
        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.ListIcon, null, tint = pal.onSky, modifier = Modifier.size(22.dp))
            Text(
                " ${(page + 1).coerceAtMost(n)} / $n", style = q(20f, FontWeight.Bold), color = pal.onSky, maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            if (page < n) {
                val done = counts[page] >= list[page].times
                val fg = if (done) Color.White else pal.cardText
                Row(
                    Modifier.clip(RoundedCornerShape(50)).background(if (done) DoneGreen else pal.card)
                        .clickable { tap(page) }.padding(horizontal = 26.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${counts[page]} / ${list[page].times}", style = q(20f, FontWeight.Bold), color = fg, maxLines = 1)
                }
            }
        }
    }
}

/** Carte d'un dhikr : texte en haut, puis Traduction et Référence repliables ; un appui compte, un appui long remet à zéro. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DhikrCard(d: Dhikr, count: Int, store: AdhkarProgress, onTap: () -> Unit, onReset: () -> Unit) {
    val pal = LocalPalette.current
    val size = store.textSize
    val done = count >= d.times
    val (head, body) = if (d.text.startsWith(BASMALA) && d.text.contains('\n')) BASMALA to d.text.substringAfter('\n') else null to d.text
    Column(
        Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)).background(pal.card)
            .border(if (done) 2.dp else 1.dp, if (done) DoneGreen else pal.cardBorder, RoundedCornerShape(24.dp))
            .combinedClickable(onLongClick = onReset, onClick = onTap)
            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 22.dp),
    ) {
        if (head != null) Text(
            head, style = ar(size * 0.8f), color = pal.cardText.copy(alpha = 0.8f), textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
        )
        Text(
            body,
            style = ar(size).copy(lineHeight = androidx.compose.ui.unit.TextUnit(size * 1.8f, androidx.compose.ui.unit.TextUnitType.Sp), textDirection = TextDirection.Rtl),
            color = pal.cardText, textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(18.dp))
        // pas de traduction quand l'interface est en arabe
        // langue de l'interface (anglais si la traduction manque)
        val lang = Lang.current(androidx.compose.ui.platform.LocalContext.current)
        if (store.showTranslation && !isArabicUi()) {
            Fold(stringResource(R.string.translation), d.translation(lang), store.openTranslation, store::putOpenTranslation)
        }
        // référence : le bienfait rapporté (s'il y en a un), puis la source
        if (store.showReference) {
            val merit = if (isArabicUi()) "" else d.merit(lang)
            Fold(stringResource(R.string.reference), d.ref, store.openReference, store::putOpenReference, lead = merit)
        }
    }
}

/** Section repliable ; l'état plié/déplié est commun à tous les adhkar. */
@Composable
private fun Fold(title: String, text: String, open: Boolean, onOpen: (Boolean) -> Unit, lead: String = "") {
    val pal = LocalPalette.current
    Box(Modifier.fillMaxWidth().height(1.dp).background(pal.cardTextMuted.copy(alpha = 0.2f)))
    Row(
        Modifier.fillMaxWidth().clickable { onOpen(!open) }.padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = q(15f, FontWeight.Bold), color = pal.cardText, modifier = Modifier.weight(1f))
        Icon(Icons.ChevronRight, null, tint = pal.cardTextMuted, modifier = Modifier.size(20.dp).rotate(if (open) 90f else 0f))
    }
    if (open) {
        val body = q(16f).copy(lineHeight = androidx.compose.ui.unit.TextUnit(24f, androidx.compose.ui.unit.TextUnitType.Sp))
        if (lead.isNotEmpty()) Text(lead, style = body, color = pal.cardText, modifier = Modifier.padding(bottom = 8.dp))
        Text(text, style = if (lead.isNotEmpty()) q(14f, FontWeight.Bold) else body, color = if (lead.isNotEmpty()) pal.cardTextMuted else pal.cardText, modifier = Modifier.padding(bottom = 12.dp))
    }
}

@Composable
private fun DonePage(onRestart: () -> Unit, onClose: () -> Unit) {
    val pal = LocalPalette.current
    Column(
        Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)).background(pal.card)
            .border(1.dp, pal.cardBorder, RoundedCornerShape(24.dp)).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(96.dp).clip(CircleShape).background(DoneGreen.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Check, null, tint = DoneGreen, modifier = Modifier.size(56.dp))
        }
        Text("الحمد لله", style = ar(34f, FontWeight.Bold), color = pal.cardText, modifier = Modifier.padding(top = 18.dp))
        Text(stringResource(R.string.adhkar_done), style = q(16f, FontWeight.Medium), color = pal.cardTextMuted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp, bottom = 28.dp))
        PillButton(stringResource(R.string.close), onClick = onClose)
        Spacer(Modifier.height(10.dp))
        PillButton(stringResource(R.string.restart), primary = false, onClick = onRestart)
    }
}

@Composable
private fun RoundIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    val pal = LocalPalette.current
    Box(Modifier.size(40.dp).clip(CircleShape).background(pal.card).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, stringResource(R.string.close), tint = pal.cardText, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun SizeButton(label: String, onClick: () -> Unit) {
    val pal = LocalPalette.current
    Box(Modifier.size(40.dp).clip(CircleShape).background(pal.card).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, style = q(14f, FontWeight.Bold), color = pal.cardText)
    }
}

/** Deux impulsions courtes : répétitions terminées. */
private fun vibrateTwice(ctx: Context) {
    val v = ctx.getSystemService(Vibrator::class.java) ?: return
    v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 45, 90, 45), -1))
}

private fun vibrate(ctx: Context, ms: Long) {
    val v = ctx.getSystemService(Vibrator::class.java) ?: return
    v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
}
