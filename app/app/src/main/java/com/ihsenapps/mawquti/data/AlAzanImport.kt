package com.ihsenapps.mawquti.data

import com.ihsenapps.mawquti.calc.Adjustments
import com.ihsenapps.mawquti.calc.CalcSettings
import com.ihsenapps.mawquti.calc.HighLatitudeRule
import com.ihsenapps.mawquti.calc.Madhab
import com.ihsenapps.mawquti.calc.MidnightMethod
import com.ihsenapps.mawquti.calc.PolarCircleResolution
import com.ihsenapps.mawquti.calc.Prayer
import com.ihsenapps.mawquti.calc.Rounding
import com.ihsenapps.mawquti.calc.Shafaq
import com.ihsenapps.mawquti.calc.methodByKey
import org.json.JSONObject

/**
 * Lit le fichier « al_azan_settings.json » produit par al-azan
 * (Réglages > Sauvegarde > Exporter les données).
 */
object AlAzanImport {
    class Invalid(val res: Int, val arg: String = "") : Exception()

    private fun JSONObject.state(key: String): JSONObject? = optJSONObject(key)?.optJSONObject("state")
    private fun JSONObject.num(k: String): Double? {
        if (!has(k) || isNull(k)) return null
        val v = opt(k)
        return when (v) {
            is Number -> v.toDouble()
            is String -> v.toDoubleOrNull()
            else -> null
        }
    }

    /** true si le réglage est vrai, ou vrai pour au moins un jour de la semaine. */
    private fun JSONObject.flag(k: String): Boolean = when (val v = opt(k)) {
        is Boolean -> v
        is JSONObject -> v.keys().asSequence().any { v.optBoolean(it) }
        else -> false
    }

    fun parse(text: String, current: AppSettings): AppSettings {
        val root = runCatching { JSONObject(text) }.getOrElse { throw Invalid(com.ihsenapps.mawquti.R.string.imp_not_alazan) }
        val c = root.state("CALC_SETTINGS_STORAGE") ?: throw Invalid(com.ihsenapps.mawquti.R.string.imp_no_calc)

        val loc = c.optJSONObject("LOCATION")
        val lat = loc?.num("lat") ?: c.num("LOCATION_LAT")
        val long = loc?.num("long") ?: c.num("LOCATION_LONG")
        val city = loc?.optString("label")?.ifEmpty { null }
            ?: loc?.optJSONObject("city")?.let { it.optString("selectedName").ifEmpty { it.optString("name") } }?.ifEmpty { null }

        val country = loc?.optJSONObject("country")?.optString("code")?.ifEmpty { null }
            ?: loc?.optJSONObject("city")?.optString("country")?.ifEmpty { null }

        val method = c.optString("CALCULATION_METHOD_KEY").ifEmpty { null }
        if (methodByKey(method) == null) throw Invalid(com.ihsenapps.mawquti.R.string.imp_unknown_method, method ?: "")

        val calc = CalcSettings(
            latitude = lat, longitude = long, methodKey = method,
            highLatitudeRule = HighLatitudeRule.entries.firstOrNull { it.key == c.optString("HIGH_LATITUDE_RULE") },
            madhab = if (c.optString("ASR_CALCULATION") == Madhab.Hanafi.key) Madhab.Hanafi else Madhab.Shafi,
            shafaq = Shafaq.entries.firstOrNull { it.key == c.optString("SHAFAQ") } ?: Shafaq.General,
            polarResolution = PolarCircleResolution.entries.firstOrNull { it.key == c.optString("POLAR_RESOLUTION") }
                ?: PolarCircleResolution.Unresolved,
            midnightMethod = MidnightMethod.entries.firstOrNull { it.key == c.optString("MIDNIGHT_METHOD") }
                ?: MidnightMethod.SunsetToFajr,
            rounding = Rounding.entries.firstOrNull { it.key == c.optString("ROUNDING_METHOD") },
            fajrAngleOverride = c.num("FAJR_ANGLE_OVERRIDE"),
            ishaAngleOverride = c.num("ISHA_ANGLE_OVERRIDE"),
            maghribAngleOverride = c.num("MAGHRIB_ANGLE_OVERRIDE"),
            ishaIntervalOverride = c.num("ISHA_INTERVAL_OVERRIDE"),
            adjustments = Adjustments(
                fajr = c.num("FAJR_ADJUSTMENT") ?: 0.0, sunrise = c.num("SUNRISE_ADJUSTMENT") ?: 0.0,
                dhuhr = c.num("DHUHR_ADJUSTMENT") ?: 0.0, asr = c.num("ASR_ADJUSTMENT") ?: 0.0,
                sunset = c.num("SUNSET_ADJUSTMENT") ?: 0.0, maghrib = c.num("MAGHRIB_ADJUSTMENT") ?: 0.0,
                isha = c.num("ISHA_ADJUSTMENT") ?: 0.0,
            ),
            midnightAdjustment = c.num("MIDNIGHT_ADJUSTMENT") ?: 0.0,
            hijriDateAdjustment = (c.num("HIJRI_DATE_ADJUSTMENT") ?: 0.0).toInt(),
        )

        val alarm = root.state("ALARM_SETTINGS_STORAGE") ?: JSONObject()
        val alarms = Prayer.entries.associateWith { p ->
            val k = p.key.uppercase()
            PrayerAlarm(notify = alarm.flag("${k}_NOTIFY"), sound = alarm.flag("${k}_SOUND"))
        }

        val s = root.state("SETTINGS_STORAGE")
        val hidden = s?.optJSONArray("HIDDEN_PRAYERS")?.let { arr ->
            (0 until arr.length()).mapNotNull { i -> Prayer.entries.firstOrNull { it.key == arr.optString(i) } }.toSet()
        } ?: current.hidden
        // le thème n'est pas repris : Mawqūtī a son mode Automatique (choix du parent)

        val volume = s?.num("ADHAN_VOLUME")?.toInt()?.coerceIn(0, 100) ?: current.adhanVolume
        return current.copy(calc = calc, cityName = city, country = country, alarms = alarms, hidden = hidden, adhanVolume = volume)
    }
}
