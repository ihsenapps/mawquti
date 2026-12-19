package com.bdzapps.salat.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bdzapps.salat.calc.Prayer
import com.bdzapps.salat.calc.computeDay
import com.bdzapps.salat.calc.methodByKey
import com.bdzapps.salat.data.AppSettings
import com.bdzapps.salat.data.Hijri
import com.bdzapps.salat.data.ThemeMode
import com.bdzapps.salat.alarm.NextAlarm
import com.bdzapps.salat.data.PrayerAlarm
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import kotlinx.coroutines.delay

/** État des autorisations Android nécessaires aux alarmes. */
data class Perms(val notifications: Boolean = true, val fullScreen: Boolean = true, val exact: Boolean = true)
enum class Perm { Notifications, FullScreen, Exact }

/** Ce dont l'écran Réglages a besoin pour les alarmes. */
class AlarmUi(
    val next: NextAlarm?,
    val perms: Perms,
    val onFix: (Perm) -> Unit,
    val onTest: () -> Unit,
)

enum class Tab(val label: String, val icon: ImageVector) {
    Prayers("Prières", Icons.Home), Qibla("Qibla", Icons.Qibla), Month("Mois", Icons.Calendar), Settings("Réglages", Icons.Settings),
}

@Composable
fun App(settings: AppSettings, onSettings: (AppSettings) -> Unit, onImport: () -> Unit, message: String?, onMessageShown: () -> Unit, alarmUi: AlarmUi, locate: Locate, onExport: () -> Unit, onReset: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000 - now % 1000)
        }
    }
    val today = rememberToday(now)
    var date by remember { mutableStateOf(today) }
    var tab by remember { mutableStateOf(Tab.Prayers) }
    BackHandler(enabled = tab != Tab.Prayers) { tab = Tab.Prayers }

    val calc = settings.calc
    val ram = { d: java.time.LocalDate -> Hijri.isRamadan(d, calc.hijriDateAdjustment) }
    val todayTimes = remember(calc, today) { computeDay(calc, today, ram) }
    val tomorrowTimes = remember(calc, today) { computeDay(calc, today.plusDays(1), ram) }
    val times = remember(calc, date) { computeDay(calc, date, ram) }
    val systemDark = isSystemInDarkTheme()
    val dark = when (settings.theme) {
        ThemeMode.Auto -> todayTimes?.let { now < it[Prayer.Sunrise] || now >= it[Prayer.Maghrib] } ?: systemDark
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }

    MawqutiTheme(dark) {
        val pal = LocalPalette.current
        SkyBackground(phaseAt(now, todayTimes), dark) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                val setup = !calc.isComplete
                LaunchedEffect(setup) { if (setup) tab = Tab.Prayers }
                Box(Modifier.weight(1f)) {
                    if (setup) Onboarding(settings, locate, onImport, onSettings) else
                    when (tab) {
                        Tab.Prayers -> HomeScreen(settings, now, date, times, todayTimes, tomorrowTimes, { date = it }, onImport)
                        Tab.Settings -> SettingsScreen(settings, onSettings, onImport, alarmUi, locate, onExport, onReset)
                        Tab.Qibla -> QiblaScreen(settings, locate)
                        Tab.Month -> MonthScreen(settings, today) { date = it; tab = Tab.Prayers }
                        else -> Soon(tab)
                    }
                }
                if (message != null) {
                    LaunchedEffect(message) { delay(3500); onMessageShown() }
                    Text(
                        message, style = q(14f, FontWeight.Medium), color = pal.cardText, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(16.dp)).background(pal.card).padding(12.dp),
                    )
                }
                if (!setup) NavBar(tab) { tab = it; if (it == Tab.Prayers) date = today }
            }
        }
    }
}

@Composable
private fun NavBar(tab: Tab, onTab: (Tab) -> Unit) {
    val pal = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 12.dp, top = 4.dp)
            .clip(RoundedCornerShape(22.dp)).background(pal.nav).height(62.dp),
        horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.CenterVertically,
    ) {
        for (t in Tab.entries) {
            val c = if (pal.dark) pal.onSky else pal.navText
            Column(
                Modifier.clip(RoundedCornerShape(14.dp)).clickable { onTab(t) }.padding(horizontal = 12.dp, vertical = 6.dp)
                    .alpha(if (t == tab) 1f else 0.55f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(t.icon, t.label, tint = c, modifier = Modifier.size(23.dp))
                Text(t.label, style = q(11f, FontWeight.Bold), color = c)
            }
        }
    }
}

@Composable
private fun Soon(tab: Tab) {
    val pal = LocalPalette.current
    Column(Modifier.fillMaxSize().padding(30.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(tab.icon, null, tint = pal.onSky, modifier = Modifier.size(56.dp))
        Spacer(Modifier.height(12.dp))
        Text(tab.label, style = q(24f, FontWeight.Bold), color = pal.onSky)
        Text("Bientôt, dans la version 2", style = q(15f, FontWeight.Medium), color = pal.onSky.copy(alpha = 0.85f))
    }
}

@Composable
private fun Card(title: String, content: @Composable () -> Unit) {
    val pal = LocalPalette.current
    Column(
        Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(22.dp)).background(pal.card)
            .border(1.dp, pal.cardBorder, RoundedCornerShape(22.dp)).padding(16.dp),
    ) {
        Text(title, style = q(13f, FontWeight.Bold), color = pal.cardTextMuted)
        Spacer(Modifier.height(6.dp))
        content()
    }
}

@Composable
private fun EditLine(label: String, value: String, sub: String?, onClick: () -> Unit) {
    val pal = LocalPalette.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = q(14f, FontWeight.Medium), color = pal.cardTextMuted, modifier = Modifier.weight(0.32f))
        Column(Modifier.weight(0.68f)) {
            Text(value, style = q(15f, FontWeight.Bold), color = pal.cardText)
            if (sub != null) Text(sub, style = q(12f, FontWeight.Medium), color = pal.cardTextMuted)
        }
        Icon(Icons.ChevronRight, null, tint = pal.cardTextMuted, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun Line(label: String, value: String) {
    val pal = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, style = q(14f, FontWeight.Medium), color = pal.cardTextMuted, modifier = Modifier.weight(0.42f))
        Text(value, style = q(14f, FontWeight.Bold), color = pal.cardText, modifier = Modifier.weight(0.58f))
    }
}

@Composable
fun SettingsScreen(s: AppSettings, onSettings: (AppSettings) -> Unit, onImport: () -> Unit, alarmUi: AlarmUi, locate: Locate, onExport: () -> Unit, onReset: () -> Unit) {
    val pal = LocalPalette.current
    var confirmReset by remember { mutableStateOf(false) }
    var page by remember { mutableStateOf<String?>(null) }
    when (page) {
        "lieu" -> return SubPage("Lieu", { page = null }) {
            PlacePicker(locate, onPick = { onSettings(s.withPlace(it)); page = null }, modifier = Modifier.weight(1f))
        }
        "methode" -> return SubPage("Méthode de calcul", { page = null }) {
            MethodList(s.calc.methodKey, s.country, onPick = { onSettings(s.copy(calc = s.calc.copy(methodKey = it))); page = null },
                modifier = Modifier.weight(1f).padding(bottom = 12.dp))
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Text("Réglages", style = q(28f, FontWeight.Bold), color = pal.onSky, modifier = Modifier.padding(top = 10.dp, start = 4.dp))

        Card("LIEU ET CALCUL") {
            val c = s.calc
            EditLine("Lieu", s.cityName ?: "—", if (c.latitude != null) "%.4f, %.4f".format(c.latitude, c.longitude) else null) { page = "lieu" }
            EditLine("Méthode", methodByKey(c.methodKey)?.label ?: "—", null) { page = "methode" }
            Spacer(Modifier.height(10.dp))
            MadhabRow(s, onSettings)
            Spacer(Modifier.height(14.dp))
            Text("Ajustements (minutes)", style = q(14f, FontWeight.Bold), color = pal.cardText)
            val adj = c.adjustments
            fun set(a: com.bdzapps.salat.calc.Adjustments) = onSettings(s.copy(calc = c.copy(adjustments = a)))
            AdjustRow("Fajr", adj.fajr) { set(adj.copy(fajr = it)) }
            AdjustRow("Chourouq", adj.sunrise) { set(adj.copy(sunrise = it)) }
            AdjustRow("Dhohr", adj.dhuhr) { set(adj.copy(dhuhr = it)) }
            AdjustRow("ʿAṣr", adj.asr) { set(adj.copy(asr = it)) }
            AdjustRow("Maghrib", adj.maghrib) { set(adj.copy(maghrib = it)) }
            AdjustRow("ʿIchā", adj.isha) { set(adj.copy(isha = it)) }

        }

        AlarmCard(s, onSettings, alarmUi)

        Card("APPARENCE") {
            Text(
                "Automatique : clair du Chourouq au Maghrib, sombre ensuite.",
                style = q(13f, FontWeight.Medium), color = pal.cardTextMuted, modifier = Modifier.padding(bottom = 8.dp),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((m, l) in listOf(ThemeMode.Light to "Clair", ThemeMode.Dark to "Sombre", ThemeMode.Auto to "Automatique")) {
                    val on = s.theme == m
                    Text(
                        l, style = q(13f, FontWeight.Bold), textAlign = TextAlign.Center, maxLines = 1,
                        color = if (on) pal.currentText else pal.cardText,
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(50))
                            .then(if (on) Modifier.background(Brush.horizontalGradient(pal.current)) else Modifier.border(1.dp, pal.cardTextMuted, RoundedCornerShape(50)))
                            .clickable { onSettings(s.copy(theme = m)) }.padding(vertical = 9.dp),
                    )
                }
            }
        }

        Card("HEURES AFFICHÉES") {
            for (p in Prayer.entries) {
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(PrayerFr.getValue(p), style = q(15f, FontWeight.Bold), color = pal.cardText)
                        Text(PrayerAr.getValue(p), style = ar(13f), color = pal.cardTextMuted)
                    }
                    Switch(
                        checked = p !in s.hidden,
                        onCheckedChange = { on -> onSettings(s.copy(hidden = if (on) s.hidden - p else s.hidden + p)) },
                        colors = SwitchDefaults.colors(checkedTrackColor = pal.current.first(), checkedThumbColor = pal.currentText),
                    )
                }
            }
        }
        Card("SAUVEGARDE") {
            Text(
                "Exporte tes réglages dans un fichier pour les garder ou les passer sur un autre téléphone. L'import remplace tous les réglages.",
                style = q(13f, FontWeight.Medium), color = pal.cardTextMuted, modifier = Modifier.padding(bottom = 10.dp),
            )
            PillButton("Exporter mes réglages", primary = false, onClick = onExport)
            Spacer(Modifier.height(8.dp))
            PillButton("Importer une sauvegarde", primary = false, onClick = onImport)
            Spacer(Modifier.height(8.dp))
            Text(
                "Tout effacer", style = q(15f, FontWeight.Bold), textAlign = TextAlign.Center, maxLines = 1,
                color = androidx.compose.ui.graphics.Color(0xFFD9534F),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50))
                    .border(1.dp, androidx.compose.ui.graphics.Color(0xFFD9534F), RoundedCornerShape(50))
                    .clickable { confirmReset = true }.padding(vertical = 12.dp),
            )
        }
        if (confirmReset) androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Tout effacer ?", style = q(20f, FontWeight.Bold)) },
            text = { Text("Lieu, méthode, alarmes et préférences seront effacés, et l'appli reviendra à la première utilisation.", style = q(15f, FontWeight.Medium)) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { confirmReset = false; onReset() }) {
                    Text("Effacer", style = q(15f, FontWeight.Bold), color = androidx.compose.ui.graphics.Color(0xFFD9534F))
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { confirmReset = false }) { Text("Annuler", style = q(15f, FontWeight.Bold)) }
            },
        )
        Text(
            "وَأَقِمِ الصَّلَاةَ لِذِكْرِي", style = ar(20f), color = pal.onSky.copy(alpha = 0.9f), textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 22.dp),
        )
        Text(
            "Mawqūtī " + androidx.compose.ui.platform.LocalContext.current.let { c -> runCatching { c.packageManager.getPackageInfo(c.packageName, 0).versionName }.getOrNull() ?: "" }, style = q(12f, FontWeight.Medium), color = pal.onSky.copy(alpha = 0.7f), textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp),
        )
    }
}

@Composable
private fun AlarmCard(s: AppSettings, onSettings: (AppSettings) -> Unit, ui: AlarmUi) {
    val pal = LocalPalette.current
    Card("ALARMES") {
        // autorisations manquantes
        val missing = buildList {
            if (!ui.perms.notifications) add(Perm.Notifications to "Les notifications sont bloquées")
            if (!ui.perms.exact) add(Perm.Exact to "Les alarmes exactes ne sont pas autorisées")
            if (!ui.perms.fullScreen) add(Perm.FullScreen to "L'écran plein écran de l'adhan n'est pas autorisé")
        }
        for ((perm, label) in missing) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(14.dp))
                    .background(androidx.compose.ui.graphics.Color(0xFFE0784F).copy(alpha = 0.22f))
                    .clickable { ui.onFix(perm) }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, style = q(14f, FontWeight.Bold), color = pal.cardText, modifier = Modifier.weight(1f))
                Text("Autoriser", style = q(14f, FontWeight.Bold), color = pal.accent)
            }
        }
        val next = ui.next
        Text(
            if (next == null) "Aucune alarme programmée"
            else "Prochaine : ${PrayerFr.getValue(next.prayer)} à ${fmt(next.time.toDouble())}",
            style = q(14f, FontWeight.Bold), color = pal.cardText, modifier = Modifier.padding(bottom = 6.dp),
        )
        AlarmRows(s, onSettings = onSettings)
        Spacer(Modifier.height(10.dp))
        Text("Volume de l'adhan : ${s.adhanVolume} %", style = q(14f, FontWeight.Medium), color = pal.cardTextMuted)
        Slider(
            value = s.adhanVolume.toFloat(), valueRange = 0f..100f, steps = 19,
            onValueChange = { onSettings(s.copy(adhanVolume = it.toInt())) },
            colors = SliderDefaults.colors(thumbColor = pal.current.first(), activeTrackColor = pal.current.first()),
        )
        PillButton("Tester l'adhan", onClick = ui.onTest)
    }
}
