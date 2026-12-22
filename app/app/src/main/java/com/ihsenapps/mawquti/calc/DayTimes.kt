package com.ihsenapps.mawquti.calc

/* Réglages de calcul et application identique à al-azan
 * (src/adhan/prayer_times.ts : getPrayerTimesOptionsFromSettings + calculatePrayerTimes). */

import java.time.LocalDate

enum class Prayer(val key: String, val isPrayer: Boolean) {
    Fajr("fajr", true), Sunrise("sunrise", false), Dhuhr("dhuhr", true), Asr("asr", true),
    Sunset("sunset", false), Maghrib("maghrib", true), Isha("isha", true),
    Midnight("midnight", false), Tahajjud("tahajjud", false),
}

/** Mêmes noms et mêmes valeurs par défaut que le CalcSettingsStore d'al-azan. */
data class CalcSettings(
    val latitude: Double? = null,
    val longitude: Double? = null,
    val methodKey: String? = null,
    /** null = règle recommandée selon la latitude */
    val highLatitudeRule: HighLatitudeRule? = null,
    val madhab: Madhab = Madhab.Shafi,
    val shafaq: Shafaq = Shafaq.General,
    val polarResolution: PolarCircleResolution = PolarCircleResolution.Unresolved,
    val midnightMethod: MidnightMethod = MidnightMethod.SunsetToFajr,
    /** null = arrondi de la méthode */
    val rounding: Rounding? = null,
    val fajrAngleOverride: Double? = null,
    val ishaAngleOverride: Double? = null,
    val maghribAngleOverride: Double? = null,
    val ishaIntervalOverride: Double? = null,
    val adjustments: Adjustments = Adjustments(),
    val midnightAdjustment: Double = 0.0,
    val hijriDateAdjustment: Int = 0,
    /** calendrier hégirien : false = astronomique (comme al-azan), true = Umm al-Qura */
    val hijriUmmAlQura: Boolean = false,
) {
    val isComplete: Boolean
        get() = latitude != null && longitude != null && !latitude.isNaN() && !longitude.isNaN() &&
            latitude != 0.0 && longitude != 0.0 && methodByKey(methodKey) != null
}

/** Les 9 heures d'un jour (instants en ms, NaN si inexistante). */
class DayTimes(val date: LocalDate, private val t: Map<Prayer, Double>) {
    operator fun get(p: Prayer): Double = t.getValue(p)
}

/** En JavaScript, `x || y` : 0, NaN et undefined prennent la valeur par défaut. */
private fun Double?.orIfFalsy(d: Double) = if (this == null || this == 0.0 || this.isNaN()) d else this

/**
 * Calcule les horaires du jour `date`. `isRamadan` dit si ce jour est en Ramadan
 * (calendrier hégirien avec l'ajustement de l'utilisateur) ; il ne sert qu'à Umm al-Qura.
 */
fun computeDay(s: CalcSettings, date: LocalDate, isRamadan: (LocalDate) -> Boolean): DayTimes? {
    if (!s.isComplete) return null
    val method = methodByKey(s.methodKey)!!
    var coords = Coordinates(s.latitude!!, s.longitude!!)
    val base = method.params()

    var params = base.copy(
        rounding = s.rounding ?: base.rounding,
        adjustments = s.adjustments,
        fajrAngle = s.fajrAngleOverride.orIfFalsy(base.fajrAngle),
        ishaAngle = s.ishaAngleOverride.orIfFalsy(base.ishaAngle),
        ishaInterval = s.ishaIntervalOverride.orIfFalsy(base.ishaInterval),
        maghribAngle = s.maghribAngleOverride.orIfFalsy(base.maghribAngle),
        highLatitudeRule = s.highLatitudeRule ?: HighLatitudeRule.recommended(coords),
        madhab = s.madhab,
        shafaq = s.shafaq,
        polarCircleResolution = s.polarResolution,
    )

    if (method.key == "UmmAlQura" && isRamadan(date)) params = params.copy(ishaInterval = 120.0)
    // Diyanet, annexe (d) : au-delà de 62° on calcule à 62°.
    if (method.key == "Turkey" && coords.latitude >= 62) coords = coords.copy(latitude = 62.0)

    val pt = PrayerTimes(coords, date, params)
    val sunnah = SunnahTimes(pt, s.midnightMethod)
    return DayTimes(
        date,
        mapOf(
            Prayer.Fajr to pt.fajr, Prayer.Sunrise to pt.sunrise, Prayer.Dhuhr to pt.dhuhr,
            Prayer.Asr to pt.asr, Prayer.Sunset to pt.sunset, Prayer.Maghrib to pt.maghrib,
            Prayer.Isha to pt.isha,
            Prayer.Midnight to JsDate.timeClip(sunnah.middleOfTheNight + s.midnightAdjustment * 60 * 1000),
            Prayer.Tahajjud to sunnah.lastThirdOfTheNight,
        ),
    )
}
