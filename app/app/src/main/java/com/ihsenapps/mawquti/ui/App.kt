package com.ihsenapps.mawquti.ui

import com.ihsenapps.mawquti.data.hijri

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
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.DisposableEffect
import kotlin.math.roundToInt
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
import androidx.compose.ui.res.stringResource
import com.ihsenapps.mawquti.R
import com.ihsenapps.mawquti.calc.Prayer
import com.ihsenapps.mawquti.calc.computeDay
import com.ihsenapps.mawquti.calc.methodByKey
import com.ihsenapps.mawquti.data.AdhkarProgress
import com.ihsenapps.mawquti.data.AppSettings
import com.ihsenapps.mawquti.data.Slot
import com.ihsenapps.mawquti.data.Hijri
import com.ihsenapps.mawquti.data.ThemeMode
import com.ihsenapps.mawquti.alarm.NextAlarm
import com.ihsenapps.mawquti.data.PrayerAlarm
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

enum class Tab(val label: Int, val icon: ImageVector) {
    Prayers(R.string.tab_prayers, Icons.Home), Qibla(R.string.tab_qibla, Icons.Qibla), Month(R.string.tab_month, Icons.Calendar), Reminders(R.string.tab_reminders, Icons.Lantern), Settings(R.string.tab_settings, Icons.Settings),
}

@Composable
fun App(settings: AppSettings, onSettings: (AppSettings) -> Unit, onImport: () -> Unit, message: String?, onMessageShown: () -> Unit, alarmUi: AlarmUi, locate: Locate, onExport: () -> Unit, onReset: () -> Unit, openSlot: Slot? = null, onSlotOpened: () -> Unit = {}, startTab: Tab = Tab.Prayers) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // l'horloge ne tourne que quand l'appli est visible
    val started = rememberStarted()
    LaunchedEffect(started) {
        while (started) {
            now = System.currentTimeMillis()
            delay(1000 - now % 1000)
        }
    }
    val today = rememberToday(now)
    var date by remember { mutableStateOf(today) }
    var tab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(startTab) }
    var reading by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<Slot?>(null) }
    var duaPage by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    // paquet à déplier en ouvrant la page de choix ("" : aucun)
    var duaOpen by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val adhkar = remember { AdhkarProgress(ctx.applicationContext) }
    val duas = remember { com.ihsenapps.mawquti.data.DuaStore(ctx.applicationContext) }
    // appui sur une notification d'adhkar : le lecteur s'ouvre sur ce créneau
    LaunchedEffect(openSlot) {
        if (openSlot != null) { tab = Tab.Reminders; duaPage = false; reading = openSlot; onSlotOpened() }
    }
    BackHandler(enabled = tab != Tab.Prayers && reading == null) { tab = Tab.Prayers }
    BackHandler(enabled = reading != null) { reading = null }

    val calc = settings.calc
    val ram = { d: java.time.LocalDate -> Hijri.isRamadan(d, calc.hijri) }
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
                    val r = reading
                    if (setup) Onboarding(settings, locate, onImport, onSettings)
                    else if (r != null) AdhkarReader(r, today, adhkar) { reading = null }
                    else when (tab) {
                        Tab.Prayers -> HomeScreen(settings, now, date, times, todayTimes, tomorrowTimes, { date = it }, onImport)
                        Tab.Settings -> SettingsScreen(settings, onSettings, onImport, alarmUi, locate, onExport, onReset, adhkar)
                        Tab.Qibla -> QiblaScreen(settings, onSettings, locate)
                        Tab.Month -> MonthScreen(settings, today) { date = it; tab = Tab.Prayers }
                        Tab.Reminders ->
                            if (duaPage) SubPage(stringResource(R.string.duas_choose), { duaPage = false }) { DuaPicker(duas, Modifier.weight(1f), initialOpen = com.ihsenapps.mawquti.data.DuaPack.entries.firstOrNull { it.name == duaOpen }) }
                            else RemindersScreen(
                                now, todayTimes, tomorrowTimes, on = { true }, done = { adhkar.isDone(today, it) }, onOpen = { reading = it },
                                below = {
                                    RemCard { AdhkarNotifSection(adhkar) }
                                    RemCard { DuaSection(duas) { pack -> duaOpen = pack?.name ?: ""; duaPage = true } }
                                },
                            )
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
                if (!setup && reading == null) NavBar(tab) { tab = it; if (it == Tab.Prayers) date = today }
            }
        }
    }
}

@Composable
private fun NavBar(tab: Tab, onTab: (Tab) -> Unit) {
    val pal = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 12.dp, top = 4.dp)
            .clip(RoundedCornerShape(22.dp)).background(pal.nav).height(62.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (t in Tab.entries) {
            val c = if (pal.dark) pal.onSky else pal.navText
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable { onTab(t) }.padding(horizontal = 2.dp, vertical = 6.dp)
                    .alpha(if (t == tab) 1f else 0.55f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(t.icon, stringResource(t.label), tint = c, modifier = Modifier.size(23.dp))
                FitText(stringResource(t.label), q(11f, FontWeight.Bold), c)
            }
        }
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
fun SettingsScreen(s: AppSettings, onSettings: (AppSettings) -> Unit, onImport: () -> Unit, alarmUi: AlarmUi, locate: Locate, onExport: () -> Unit, onReset: () -> Unit, adhkar: AdhkarProgress) {
    val pal = LocalPalette.current
    var confirmReset by remember { mutableStateOf(false) }
    var page by remember { mutableStateOf<String?>(null) }
    when (page) {
        "lieu" -> return SubPage(stringResource(R.string.place), { page = null }) {
            PlacePicker(locate, onPick = { onSettings(s.withPlace(it)); page = null }, modifier = Modifier.weight(1f))
        }
        "methode" -> return SubPage(stringResource(R.string.method_title), { page = null }) {
            MethodList(s.calc.methodKey, s.country, onPick = { onSettings(s.copy(calc = s.calc.copy(methodKey = it))); page = null },
                modifier = Modifier.weight(1f).padding(bottom = 12.dp))
        }
        "son_notif" -> return SubPage(stringResource(R.string.notif_sound), { page = null }) {
            SoundPicker(
                s.notifSound, listOf(com.ihsenapps.mawquti.data.SoundKind.None, com.ihsenapps.mawquti.data.SoundKind.Default, com.ihsenapps.mawquti.data.SoundKind.Tone, com.ihsenapps.mawquti.data.SoundKind.File),
                android.media.RingtoneManager.TYPE_NOTIFICATION, "notif", android.media.AudioAttributes.USAGE_NOTIFICATION, 1f,
            ) { onSettings(s.copy(notifSound = it)) }
        }
        "son_adhan" -> return SubPage(stringResource(R.string.adhan_sound), { page = null }) {
            SoundPicker(
                s.adhanSound, listOf(com.ihsenapps.mawquti.data.SoundKind.Builtin, com.ihsenapps.mawquti.data.SoundKind.File, com.ihsenapps.mawquti.data.SoundKind.Tone),
                android.media.RingtoneManager.TYPE_ALARM or android.media.RingtoneManager.TYPE_RINGTONE, "adhan",
                com.ihsenapps.mawquti.alarm.Sounds.usage(s.adhanStream), s.adhanVolume / 100f,
            ) { onSettings(s.copy(adhanSound = it)) }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        Text(stringResource(R.string.settings_title), style = q(28f, FontWeight.Bold), color = pal.onSky, modifier = Modifier.padding(top = 10.dp, start = 4.dp))

        Card(stringResource(R.string.sec_place_calc)) {
            val c = s.calc
            EditLine(stringResource(R.string.place), s.cityName ?: "—", if (c.latitude != null) "%.4f, %.4f".format(c.latitude, c.longitude) else null) { page = "lieu" }
            EditLine(stringResource(R.string.method), methodLabel(c.methodKey), null) { page = "methode" }
            Spacer(Modifier.height(10.dp))
            MadhabRow(s, onSettings)
            Spacer(Modifier.height(14.dp))
            Text(stringResource(R.string.adjustments), style = q(14f, FontWeight.Bold), color = pal.cardText)
            val adj = c.adjustments
            fun set(a: com.ihsenapps.mawquti.calc.Adjustments) = onSettings(s.copy(calc = c.copy(adjustments = a)))
            AdjustRow(prayerName(Prayer.Fajr), adj.fajr) { set(adj.copy(fajr = it)) }
            AdjustRow(prayerName(Prayer.Sunrise), adj.sunrise) { set(adj.copy(sunrise = it)) }
            AdjustRow(prayerName(Prayer.Dhuhr), adj.dhuhr) { set(adj.copy(dhuhr = it)) }
            AdjustRow(prayerName(Prayer.Asr), adj.asr) { set(adj.copy(asr = it)) }
            AdjustRow(prayerName(Prayer.Maghrib), adj.maghrib) { set(adj.copy(maghrib = it)) }
            AdjustRow(prayerName(Prayer.Isha), adj.isha) { set(adj.copy(isha = it)) }

            // ---- date hégirienne : calendrier et décalage (−2 à +2 jours)
            Spacer(Modifier.height(14.dp))
            Text(stringResource(R.string.hijri_date), style = q(14f, FontWeight.Bold), color = pal.cardText)
            Text(stringResource(R.string.hijri_hint), style = q(13f, FontWeight.Medium), color = pal.cardTextMuted, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
            Segmented(
                listOf(stringResource(R.string.cal_astro), stringResource(R.string.cal_umm)),
                if (c.hijriUmmAlQura) 1 else 0, Modifier.fillMaxWidth(),
            ) { onSettings(s.copy(calc = c.copy(hijriUmmAlQura = it == 1))) }
            Spacer(Modifier.height(6.dp))
            AdjustRow(stringResource(R.string.hijri_adjust), c.hijriDateAdjustment.toDouble(), unit = R.string.days_fmt) {
                onSettings(s.copy(calc = c.copy(hijriDateAdjustment = it.toInt().coerceIn(-2, 2))))
            }
            val todayH = com.ihsenapps.mawquti.data.Hijri.of(java.time.LocalDate.now(), c.hijri)
            Text(
                stringResource(R.string.today) + " : " + com.ihsenapps.mawquti.data.Hijri.local(androidx.compose.ui.platform.LocalContext.current, todayH) + "  ·  " + com.ihsenapps.mawquti.data.Hijri.arabic(todayH),
                style = q(13f, FontWeight.Medium), color = pal.cardTextMuted, modifier = Modifier.padding(top = 4.dp),
            )

        }

        AlarmCard(s, onSettings, alarmUi) { page = it }

        Card(stringResource(R.string.sec_appearance)) {
            Text(
                stringResource(R.string.theme_auto_hint),
                style = q(13f, FontWeight.Medium), color = pal.cardTextMuted, modifier = Modifier.padding(bottom = 8.dp),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((m, l) in listOf(ThemeMode.Light to stringResource(R.string.theme_light), ThemeMode.Dark to stringResource(R.string.theme_dark), ThemeMode.Auto to stringResource(R.string.theme_auto))) {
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

        WidgetCard(s, onSettings)

        Card(stringResource(R.string.sec_shown)) {
            for (p in Prayer.entries) {
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(prayerName(p), style = q(15f, FontWeight.Bold), color = pal.cardText)
                        if (!isArabicUi()) Text(PrayerAr.getValue(p), style = ar(13f), color = pal.cardTextMuted)
                    }
                    Switch(
                        checked = p !in s.hidden,
                        onCheckedChange = { on -> onSettings(s.copy(hidden = if (on) s.hidden - p else s.hidden + p)) },
                        colors = SwitchDefaults.colors(checkedTrackColor = pal.current.first(), checkedThumbColor = pal.currentText),
                    )
                }
            }
        }
        AdhkarCard(adhkar)
        LanguageCard(s, onSettings)
        Card(stringResource(R.string.sec_backup)) {
            Text(
                stringResource(R.string.backup_hint),
                style = q(13f, FontWeight.Medium), color = pal.cardTextMuted, modifier = Modifier.padding(bottom = 10.dp),
            )
            PillButton(stringResource(R.string.export_settings), primary = false, onClick = onExport)
            Spacer(Modifier.height(8.dp))
            PillButton(stringResource(R.string.import_backup), primary = false, onClick = onImport)
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.erase_all), style = q(15f, FontWeight.Bold), textAlign = TextAlign.Center, maxLines = 1,
                color = androidx.compose.ui.graphics.Color(0xFFD9534F),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50))
                    .border(1.dp, androidx.compose.ui.graphics.Color(0xFFD9534F), RoundedCornerShape(50))
                    .clickable { confirmReset = true }.padding(vertical = 12.dp),
            )
        }
        if (confirmReset) androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.erase_confirm_title), style = q(20f, FontWeight.Bold)) },
            text = { Text(stringResource(R.string.erase_confirm_text), style = q(15f, FontWeight.Medium)) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { confirmReset = false; onReset() }) {
                    Text(stringResource(R.string.erase), style = q(15f, FontWeight.Bold), color = androidx.compose.ui.graphics.Color(0xFFD9534F))
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.cancel), style = q(15f, FontWeight.Bold)) }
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
private fun AlarmCard(s: AppSettings, onSettings: (AppSettings) -> Unit, ui: AlarmUi, onPage: (String) -> Unit) {
    val pal = LocalPalette.current
    Card(stringResource(R.string.sec_alarms)) {
        // autorisations manquantes
        val missing = buildList {
            if (!ui.perms.notifications) add(Perm.Notifications to R.string.perm_notif)
            if (!ui.perms.exact) add(Perm.Exact to R.string.perm_exact)
            if (!ui.perms.fullScreen) add(Perm.FullScreen to R.string.perm_fullscreen)
        }
        for ((perm, label) in missing) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(14.dp))
                    .background(androidx.compose.ui.graphics.Color(0xFFE0784F).copy(alpha = 0.22f))
                    .clickable { ui.onFix(perm) }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(label), style = q(14f, FontWeight.Bold), color = pal.cardText, modifier = Modifier.weight(1f))
                Text(stringResource(R.string.allow), style = q(14f, FontWeight.Bold), color = pal.accent)
            }
        }
        val next = ui.next
        Text(
            if (next == null) stringResource(R.string.no_alarm)
            else stringResource(R.string.next_alarm, prayerName(next.prayer), fmt(next.time.toDouble())),
            style = q(14f, FontWeight.Bold), color = pal.cardText, modifier = Modifier.padding(bottom = 6.dp),
        )
        AlarmRows(s, onSettings = onSettings)
        Spacer(Modifier.height(10.dp))
        // ---- sons : notification, adhan et volume suivi par l'adhan
        EditLine(stringResource(R.string.notif_sound), soundLabel(s.notifSound), null) { onPage("son_notif") }
        EditLine(stringResource(R.string.adhan_sound), soundLabel(s.adhanSound), null) { onPage("son_adhan") }
        Spacer(Modifier.height(10.dp))
        Text(stringResource(R.string.adhan_stream), style = q(14f, FontWeight.Bold), color = pal.cardText, modifier = Modifier.padding(bottom = 6.dp))
        val streams = com.ihsenapps.mawquti.data.AdhanStream.entries
        Segmented(
            listOf(stringResource(R.string.stream_alarm), stringResource(R.string.stream_ring), stringResource(R.string.stream_media)),
            streams.indexOf(s.adhanStream), Modifier.fillMaxWidth(),
        ) { onSettings(s.copy(adhanStream = streams[it])) }
        Text(
            stringResource(
                when (s.adhanStream) {
                    com.ihsenapps.mawquti.data.AdhanStream.Alarm -> R.string.stream_alarm_hint
                    com.ihsenapps.mawquti.data.AdhanStream.Ring -> R.string.stream_ring_hint
                    com.ihsenapps.mawquti.data.AdhanStream.Media -> R.string.stream_media_hint
                },
            ),
            style = q(13f, FontWeight.Medium), color = pal.cardTextMuted, modifier = Modifier.padding(top = 6.dp),
        )
        Spacer(Modifier.height(10.dp))
        SettingSlider(s.adhanVolume, steps = 19, label = { stringResource(R.string.adhan_volume, it) }) { onSettings(s.copy(adhanVolume = it)) }
        PillButton(stringResource(R.string.test_adhan), onClick = ui.onTest)
    }
}

@Composable
private fun LanguageCard(s: AppSettings, onSettings: (AppSettings) -> Unit) {
    val pal = LocalPalette.current
    var open by remember { mutableStateOf(false) }
    val current = Lang.all.firstOrNull { it.first == s.language }?.second ?: stringResource(R.string.lang_system)
    Card(stringResource(R.string.sec_language)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { open = !open }.padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(current, style = q(15f, FontWeight.Bold), color = pal.cardText, modifier = Modifier.weight(1f))
            Icon(Icons.ChevronRight, null, tint = pal.cardTextMuted, modifier = Modifier.size(20.dp))
        }
        if (open) {
            val options = listOf<Pair<String?, String>>(null to stringResource(R.string.lang_system)) + Lang.all
            for ((code, name) in options) {
                val on = code == s.language
                Text(
                    name, style = q(15f, if (on) FontWeight.Bold else FontWeight.Medium),
                    color = if (on) pal.currentText else pal.cardText,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .then(if (on) Modifier.background(Brush.horizontalGradient(pal.current)) else Modifier)
                        .clickable { open = false; if (!on) onSettings(s.copy(language = code)) }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                )
            }
        }
    }
}

/** Carte « Lecteur d'adhkar » : ce qui est affiché sous chaque dhikr. */
@Composable
private fun AdhkarCard(a: AdhkarProgress) {
    val pal = LocalPalette.current
    Card(stringResource(R.string.sec_reader)) {
        @Composable
        fun toggle(label: String, on: Boolean, enabled: Boolean = true, change: (Boolean) -> Unit) =
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp).alpha(if (enabled) 1f else 0.4f), verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = q(15f, FontWeight.Bold), color = pal.cardText, modifier = Modifier.weight(1f))
                Switch(
                    checked = on, onCheckedChange = change, enabled = enabled,
                    colors = SwitchDefaults.colors(checkedTrackColor = pal.current.first(), checkedThumbColor = pal.currentText),
                )
            }
        toggle(stringResource(R.string.translation), a.showTranslation, change = a::putShowTranslation)
        toggle(stringResource(R.string.reference), a.showReference, change = a::putShowReference)
    }
}

@Composable
private fun WidgetCard(s: AppSettings, onSettings: (AppSettings) -> Unit) {
    val pal = LocalPalette.current
    val w = s.widget
    fun set(n: com.ihsenapps.mawquti.data.WidgetStyle) = onSettings(s.copy(widget = n))
    Card(stringResource(R.string.sec_widget)) {
        Text(stringResource(R.string.widget_hint), style = q(13f, FontWeight.Medium), color = pal.cardTextMuted, modifier = Modifier.padding(bottom = 8.dp))
        Text(stringResource(R.string.widget_bg), style = q(14f, FontWeight.Bold), color = pal.cardText, modifier = Modifier.padding(bottom = 6.dp))
        val bgs = listOf(com.ihsenapps.mawquti.data.WidgetBg.Auto, com.ihsenapps.mawquti.data.WidgetBg.Dark, com.ihsenapps.mawquti.data.WidgetBg.Light)
        Segmented(
            listOf(stringResource(R.string.theme_auto), stringResource(R.string.theme_dark), stringResource(R.string.theme_light)),
            bgs.indexOf(w.bg), Modifier.fillMaxWidth(),
        ) { set(w.copy(bg = bgs[it])) }
        Spacer(Modifier.height(10.dp))
        SettingSlider(w.opacity, steps = 9, label = { stringResource(R.string.widget_opacity, it) }) { set(w.copy(opacity = it)) }
        @Composable
        fun toggle(label: String, on: Boolean, change: (Boolean) -> com.ihsenapps.mawquti.data.WidgetStyle) =
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = q(15f, FontWeight.Bold), color = pal.cardText, modifier = Modifier.weight(1f))
                Switch(
                    checked = on, onCheckedChange = { set(change(it)) },
                    colors = SwitchDefaults.colors(checkedTrackColor = pal.current.first(), checkedThumbColor = pal.currentText),
                )
            }
        toggle(stringResource(R.string.p_sunrise), w.sunrise) { w.copy(sunrise = it) }
        toggle(stringResource(R.string.place), w.city) { w.copy(city = it) }
        toggle(stringResource(R.string.w_gregorian), w.gregorian) { w.copy(gregorian = it) }
        toggle(stringResource(R.string.w_hijri), w.hijri) { w.copy(hijri = it) }
    }
}

/**
 * Curseur 0–100 : la valeur suit le doigt à l'écran, mais n'est enregistrée qu'au relâchement
 * (sinon : sauvegarde, alarme reprogrammée et widget redessiné à chaque pixel).
 */
@Composable
private fun SettingSlider(value: Int, steps: Int, label: @Composable (Int) -> String, onDone: (Int) -> Unit) {
    val pal = LocalPalette.current
    var live by remember(value) { mutableStateOf(value) }
    Text(label(live), style = q(14f, FontWeight.Medium), color = pal.cardTextMuted)
    Slider(
        value = live.toFloat(), valueRange = 0f..100f, steps = steps,
        onValueChange = { live = it.roundToInt() },
        onValueChangeFinished = { if (live != value) onDone(live) },
        colors = SliderDefaults.colors(thumbColor = pal.current.first(), activeTrackColor = pal.current.first()),
    )
}

/** Vrai tant que l'écran est visible (entre onStart et onStop). */
@Composable
fun rememberStarted(): Boolean {
    @Suppress("DEPRECATION") val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    var started by remember { mutableStateOf(owner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) }
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, _ ->
            started = owner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    return started
}

/** Texte sur une ligne, réduit si besoin pour tenir dans la largeur (libellés longs de certaines langues). */
@Composable
private fun FitText(text: String, style: androidx.compose.ui.text.TextStyle, color: androidx.compose.ui.graphics.Color) {
    var scale by remember(text) { mutableStateOf(1f) }
    Text(
        text, color = color, maxLines = 1, softWrap = false,
        style = style.copy(fontSize = style.fontSize * scale),
        onTextLayout = { if (it.didOverflowWidth && scale > 0.7f) scale -= 0.08f },
    )
}
