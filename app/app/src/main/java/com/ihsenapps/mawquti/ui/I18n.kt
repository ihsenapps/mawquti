package com.ihsenapps.mawquti.ui

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.ihsenapps.mawquti.R
import com.ihsenapps.mawquti.calc.Prayer
import com.ihsenapps.mawquti.data.Prefs
import java.util.Locale

/** Langues proposées (celles d'al-azan), avec leur nom dans leur propre langue. */
object Lang {
    val all = listOf(
        "en" to "English", "fr" to "Français", "ar" to "العربية", "fa" to "فارسی", "ur" to "اردو",
        "tr" to "Türkçe", "id" to "Bahasa Indonesia", "hi" to "हिन्दी", "de" to "Deutsch", "bs" to "Bosanski",
        "vi" to "Tiếng Việt", "bn" to "বাংলা", "sw" to "Kiswahili",
    )

    /** Contexte dans la langue choisie dans les Réglages (null : celle du téléphone). */
    fun wrap(base: Context): Context {
        val code = Prefs.load(base).language
        if (code == null) {
            // langue du téléphone (on défait un éventuel choix précédent dans ce processus)
            Locale.setDefault(android.content.res.Resources.getSystem().configuration.locales[0])
            return base
        }
        val loc = Locale.forLanguageTag(code)
        Locale.setDefault(loc)
        val conf = Configuration(base.resources.configuration)
        conf.setLocale(loc)
        conf.setLayoutDirection(loc)
        return base.createConfigurationContext(conf)
    }

    /** Langue de l'interface affichée (code à deux lettres). */
    fun current(ctx: Context): String = ctx.resources.configuration.locales[0].language.let { if (it == "in") "id" else it }
}

/** L'interface est-elle en arabe ? (on n'affiche alors pas deux fois les noms arabes) */
@Composable
fun isArabicUi() = Lang.current(LocalContext.current) == "ar"

@StringRes
fun prayerRes(p: Prayer) = when (p) {
    Prayer.Fajr -> R.string.p_fajr; Prayer.Sunrise -> R.string.p_sunrise; Prayer.Dhuhr -> R.string.p_dhuhr
    Prayer.Asr -> R.string.p_asr; Prayer.Sunset -> R.string.p_sunset; Prayer.Maghrib -> R.string.p_maghrib
    Prayer.Isha -> R.string.p_isha; Prayer.Midnight -> R.string.p_midnight; Prayer.Tahajjud -> R.string.p_tahajjud
}

@StringRes
fun prayerShortRes(p: Prayer) = when (p) {
    Prayer.Sunrise -> R.string.ps_sunrise; Prayer.Sunset -> R.string.ps_sunset; Prayer.Maghrib -> R.string.ps_maghrib
    Prayer.Midnight -> R.string.ps_midnight; Prayer.Tahajjud -> R.string.ps_tahajjud
    else -> prayerRes(p)
}

@Composable
fun prayerName(p: Prayer) = stringResource(prayerRes(p))

@StringRes
fun methodRes(key: String?): Int? = when (key) {
    "Custom" -> R.string.m_Custom; "MoonsightingCommittee" -> R.string.m_MoonsightingCommittee
    "MuslimWorldLeague" -> R.string.m_MuslimWorldLeague; "Egyptian" -> R.string.m_Egyptian
    "Karachi" -> R.string.m_Karachi; "UmmAlQura" -> R.string.m_UmmAlQura; "NorthAmerica" -> R.string.m_NorthAmerica
    "Gulf" -> R.string.m_Gulf; "Dubai" -> R.string.m_Dubai; "Kuwait" -> R.string.m_Kuwait; "Qatar" -> R.string.m_Qatar
    "Singapore" -> R.string.m_Singapore; "France" -> R.string.m_France; "France15" -> R.string.m_France15
    "France18" -> R.string.m_France18; "Turkey" -> R.string.m_Turkey; "Russia" -> R.string.m_Russia
    "Jafari" -> R.string.m_Jafari; "Tehran" -> R.string.m_Tehran; "Kemenag" -> R.string.m_Kemenag
    "Algeria" -> R.string.m_Algeria; "Brunei" -> R.string.m_Brunei; "Tunisia" -> R.string.m_Tunisia
    else -> null
}

@Composable
fun methodLabel(key: String?) = methodRes(key)?.let { stringResource(it) } ?: "—"

/** N, NE, E… dans la langue de l'interface. */
fun cardinalOf(ctx: Context, deg: Double): String =
    ctx.resources.getStringArray(R.array.cardinals)[((deg + 22.5) / 45).toInt() % 8]
