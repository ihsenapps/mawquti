package com.ihsenapps.mawquti.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.ihsenapps.mawquti.R
import com.ihsenapps.mawquti.calc.Madhab
import com.ihsenapps.mawquti.calc.Methods
import com.ihsenapps.mawquti.calc.Prayer
import com.ihsenapps.mawquti.data.AppSettings
import com.ihsenapps.mawquti.data.City
import com.ihsenapps.mawquti.data.Geo
import com.ihsenapps.mawquti.data.PrayerAlarm
import com.ihsenapps.mawquti.data.Recommend
import com.ihsenapps.mawquti.data.countryName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Demande une position (autorisation comprise) ; rend null si impossible. */
typealias Locate = (precise: Boolean, onResult: (Pair<Double, Double>?) -> Unit) -> Unit

/** Lieu choisi : nom affiché, coordonnées, pays. */
data class Place(val name: String, val lat: Double, val lng: Double, val country: String?)

fun AppSettings.withPlace(p: Place) =
    copy(calc = calc.copy(latitude = p.lat, longitude = p.lng), cityName = p.name, country = p.country)

// ------------------------------------------------------------------ petits éléments communs

@Composable
fun PillButton(label: String, modifier: Modifier = Modifier, primary: Boolean = true, onClick: () -> Unit) {
    val pal = LocalPalette.current
    Text(
        label, style = q(15f, FontWeight.Bold), textAlign = TextAlign.Center, maxLines = 1,
        color = if (primary) pal.currentText else pal.cardText,
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(50))
            .then(if (primary) Modifier.background(Brush.horizontalGradient(pal.current)) else Modifier.border(1.dp, pal.cardTextMuted, RoundedCornerShape(50)))
            .clickable(onClick = onClick).padding(vertical = 12.dp),
    )
}

@Composable
fun Segmented(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    val pal = LocalPalette.current
    Row(modifier.clip(RoundedCornerShape(50)).border(1.dp, pal.cardTextMuted.copy(alpha = 0.5f), RoundedCornerShape(50))) {
        for ((i, l) in options.withIndex()) {
            val on = i == selected
            Text(
                l, style = q(13f, FontWeight.Bold), textAlign = TextAlign.Center, maxLines = 1,
                color = if (on) pal.currentText else pal.cardText,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(50))
                    .then(if (on) Modifier.background(Brush.horizontalGradient(pal.current)) else Modifier)
                    .clickable { onSelect(i) }.padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
fun SetupCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val pal = LocalPalette.current
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(pal.card)
            .border(1.dp, pal.cardBorder, RoundedCornerShape(22.dp)).padding(16.dp),
    ) { content() }
}

/** Les réglages d'alarme de chaque prière : Rien / Notif. / Adhan. */
@Composable
fun AlarmRows(s: AppSettings, prayers: List<Prayer> = Prayer.entries, onSettings: (AppSettings) -> Unit) {
    val pal = LocalPalette.current
    for (p in prayers) {
        val a = s.alarm(p)
        val mode = if (a.sound) 2 else if (a.notify) 1 else 0
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(prayerName(p), style = q(14f, FontWeight.Bold), color = pal.cardText, maxLines = 1, modifier = Modifier.weight(1f))
            Segmented(listOf(stringResource(R.string.alarm_none), stringResource(R.string.alarm_notif), stringResource(R.string.alarm_adhan)), mode, Modifier.width(210.dp)) { i ->
                val v = when (i) { 0 -> PrayerAlarm(); 1 -> PrayerAlarm(notify = true); else -> PrayerAlarm(notify = true, sound = true) }
                onSettings(s.copy(alarms = s.alarms + (p to v)))
            }
        }
    }
}

@Composable
fun MadhabRow(s: AppSettings, onSettings: (AppSettings) -> Unit) {
    val pal = LocalPalette.current
    Text(stringResource(R.string.asr_time), style = q(14f, FontWeight.Bold), color = pal.cardText)
    Text(
        stringResource(R.string.madhab_hint),
        style = q(12f, FontWeight.Medium), color = pal.cardTextMuted, modifier = Modifier.padding(bottom = 6.dp),
    )
    Segmented(listOf(stringResource(R.string.madhab_majority), stringResource(R.string.madhab_hanafi)), if (s.calc.madhab == Madhab.Hanafi) 1 else 0, Modifier.fillMaxWidth()) { i ->
        onSettings(s.copy(calc = s.calc.copy(madhab = if (i == 1) Madhab.Hanafi else Madhab.Shafi)))
    }
}

// ------------------------------------------------------------------ choix du lieu

@Composable
fun PlacePicker(locate: Locate, onPick: (Place) -> Unit, modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<City>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var searching by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { withContext(Dispatchers.Default) { Geo.load(ctx) } } // préchargement
    LaunchedEffect(query) {
        delay(250)
        searching = true
        results = withContext(Dispatchers.Default) { Geo.search(ctx, query) }
        searching = false
    }

    Column(modifier) {
        PillButton(stringResource(if (busy) R.string.locating else R.string.locate_me)) {
            if (busy) return@PillButton
            busy = true; error = null
            locate(false) { pos ->
                if (pos == null) {
                    busy = false
                    error = ctx.getString(R.string.locate_failed)
                } else scope.launch {
                    val c = withContext(Dispatchers.Default) { Geo.nearest(ctx, pos.first, pos.second) }
                    busy = false
                    onPick(Place(c?.name ?: ctx.getString(R.string.my_position), pos.first, pos.second, c?.country))
                }
            }
        }
        if (error != null) Text(error!!, style = q(13f, FontWeight.Medium), color = pal.onSky, modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(pal.card)
                .border(1.dp, pal.cardBorder, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 13.dp),
        ) {
            if (query.isEmpty()) Text(stringResource(R.string.search_city), style = q(16f, FontWeight.Medium), color = pal.cardTextMuted)
            BasicTextField(
                query, { query = it }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                textStyle = q(16f, FontWeight.Bold).copy(color = pal.cardText), cursorBrush = SolidColor(pal.cardText),
            )
        }
        Spacer(Modifier.height(8.dp))
        if (searching && query.length >= 2 && results.isEmpty())
            Text(stringResource(R.string.loading_cities), style = q(14f, FontWeight.Medium), color = pal.onSky, modifier = Modifier.padding(4.dp))
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f, fill = false).clip(RoundedCornerShape(16.dp))
                .background(if (results.isEmpty()) androidx.compose.ui.graphics.Color.Transparent else pal.card),
        ) {
            items(results) { c ->
                Column(
                    Modifier.fillMaxWidth().clickable { onPick(Place(c.name, c.lat, c.lng, c.country)) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Text(c.name, style = q(16f, FontWeight.Bold), color = pal.cardText)
                    Text(c.countryName, style = q(13f, FontWeight.Medium), color = pal.cardTextMuted)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ choix de la méthode

@Composable
fun MethodList(selected: String?, country: String?, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    val pal = LocalPalette.current
    val rec = Recommend.method(country)
    val list = Methods.filter { it.key != "Custom" }.sortedBy { if (it.key == rec) 0 else 1 }
    LazyColumn(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(pal.card)) {
        items(list) { m ->
            val on = m.key == selected
            Row(
                Modifier.fillMaxWidth().clickable { onPick(m.key) }
                    .then(if (on) Modifier.background(Brush.horizontalGradient(pal.current)) else Modifier)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(methodLabel(m.key), style = q(15f, FontWeight.Bold), color = if (on) pal.currentText else pal.cardText)
                    if (m.key == rec) Text(
                        country?.let { stringResource(R.string.recommended_for, countryName(it)) } ?: stringResource(R.string.recommended),
                        style = q(12f, FontWeight.Bold), color = if (on) pal.currentText else pal.accent,
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------------ page plein écran (réglages)

@Composable
fun SubPage(title: String, onBack: () -> Unit, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val pal = LocalPalette.current
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp).imePadding()) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.ChevronLeft, stringResource(R.string.back), tint = pal.onSky, modifier = Modifier.size(34.dp).clip(RoundedCornerShape(50)).clickable(onClick = onBack).padding(4.dp))
            Spacer(Modifier.width(6.dp))
            Text(title, style = q(24f, FontWeight.Bold), color = pal.onSky)
        }
        content()
    }
}

// ------------------------------------------------------------------ assistant du premier lancement

@Composable
fun Onboarding(initial: AppSettings, locate: Locate, onImport: () -> Unit, onDone: (AppSettings) -> Unit) {
    val pal = LocalPalette.current
    var step by remember { mutableIntStateOf(1) }
    var s by remember {
        // par défaut : une notification pour les cinq prières
        mutableStateOf(
            if (initial.alarms.isNotEmpty()) initial
            else initial.copy(alarms = listOf(Prayer.Fajr, Prayer.Dhuhr, Prayer.Asr, Prayer.Maghrib, Prayer.Isha).associateWith { PrayerAlarm(notify = true) }),
        )
    }
    BackHandler(enabled = step > 1) { step-- }

    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp).imePadding()) {
        // points d'étape
        Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp), horizontalArrangement = Arrangement.Center) {
            for (i in 1..3) Box(
                Modifier.padding(horizontal = 4.dp).size(if (i == step) 22.dp else 8.dp, 8.dp).clip(RoundedCornerShape(50))
                    .background(pal.onSky.copy(alpha = if (i <= step) 0.95f else 0.35f)),
            )
        }
        when (step) {
            1 -> {
                StepTitle(stringResource(R.string.where_title), stringResource(R.string.where_hint))
                Text(
                    stringResource(R.string.have_backup), style = q(14f, FontWeight.Bold), color = pal.onSky,
                    textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                    modifier = Modifier.offset(y = (-4).dp).clip(RoundedCornerShape(8.dp)).clickable(onClick = onImport).padding(vertical = 4.dp).padding(bottom = 8.dp),
                )
                PlacePicker(locate, onPick = { p ->
                    val c = s.withPlace(p)
                    s = c.copy(calc = c.calc.copy(methodKey = Recommend.method(p.country), madhab = Recommend.madhab(p.country)))
                    step = 2
                }, modifier = Modifier.weight(1f))
            }
            2 -> {
                StepTitle(stringResource(R.string.method_title), stringResource(R.string.method_hint, s.cityName ?: ""))
                MethodList(s.calc.methodKey, s.country, onPick = { s = s.copy(calc = s.calc.copy(methodKey = it)) }, modifier = Modifier.weight(1f))
                Spacer(Modifier.height(10.dp))
                SetupCard { MadhabRow(s) { s = it } }
                Spacer(Modifier.height(10.dp))
                PillButton(stringResource(R.string.continue_), Modifier.padding(bottom = 12.dp)) { step = 3 }
            }
            else -> {
                StepTitle(stringResource(R.string.alarms_title), stringResource(R.string.alarms_hint))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    SetupCard { AlarmRows(s, listOf(Prayer.Fajr, Prayer.Sunrise, Prayer.Dhuhr, Prayer.Asr, Prayer.Maghrib, Prayer.Isha)) { s = it } }
                }
                Spacer(Modifier.height(10.dp))
                PillButton(stringResource(R.string.finish), Modifier.padding(bottom = 12.dp)) { onDone(s) }
            }
        }
    }
}

@Composable
private fun StepTitle(title: String, hint: String) {
    val pal = LocalPalette.current
    Text(title, style = q(26f, FontWeight.Bold), color = pal.onSky, modifier = Modifier.padding(top = 8.dp))
    Text(hint, style = q(14f, FontWeight.Medium), color = pal.onSky.copy(alpha = 0.85f), modifier = Modifier.padding(top = 2.dp, bottom = 12.dp))
}

/** Réglage d'un ajustement en minutes : − valeur +. */
@Composable
fun AdjustRow(label: String, value: Double, unit: Int = R.string.minutes_fmt, onChange: (Double) -> Unit) {
    val pal = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = q(14f, FontWeight.Bold), color = pal.cardText, modifier = Modifier.weight(1f))
        for ((sym, d) in listOf("−" to -1.0, "+" to 1.0)) {
            if (d > 0) Text(
                stringResource(unit, (if (value > 0) "+" else "") + String.format("%d", value.toInt())), style = q(14f, FontWeight.Bold), color = pal.cardText,
                textAlign = TextAlign.Center, modifier = Modifier.width(72.dp),
            )
            Text(
                sym, style = q(18f, FontWeight.Bold), color = pal.cardText, textAlign = TextAlign.Center,
                modifier = Modifier.size(36.dp).clip(RoundedCornerShape(50)).border(1.dp, pal.cardTextMuted.copy(alpha = 0.5f), RoundedCornerShape(50))
                    .clickable { onChange(value + d) }.padding(top = 4.dp),
            )
        }
    }
}

