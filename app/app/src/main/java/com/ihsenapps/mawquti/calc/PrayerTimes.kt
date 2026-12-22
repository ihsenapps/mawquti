package com.ihsenapps.mawquti.calc

/* Traduction fidèle de PrayerTimes / CalculationParameters / PolarCircleResolution
 * / SunnahTimes de adhan-extended 6.1.0 (MIT, Batoul Apps). */

import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.sign

data class Coordinates(val latitude: Double, val longitude: Double)

enum class Madhab(val key: String, val shadow: Double) { Shafi("shafi", 1.0), Hanafi("hanafi", 2.0) }
enum class HighLatitudeRule(val key: String) {
    MiddleOfTheNight("middleofthenight"), SeventhOfTheNight("seventhofthenight"), TwilightAngle("twilightangle");

    companion object {
        fun recommended(c: Coordinates) = if (c.latitude > 48) SeventhOfTheNight else MiddleOfTheNight
    }
}
enum class Rounding(val key: String) { Nearest("nearest"), Up("up"), None("none") }
enum class Shafaq(val key: String) { General("general"), Ahmer("ahmer"), Abyad("abyad") }
enum class PolarCircleResolution(val key: String) { AqrabBalad("AqrabBalad"), AqrabYaum("AqrabYaum"), Unresolved("Unresolved") }
enum class MidnightMethod(val key: String) { SunsetToSunrise("SunsetToSunrise"), SunsetToFajr("SunsetToFajr") }

/** Minutes à ajouter à chaque heure. */
data class Adjustments(
    val fajr: Double = 0.0, val sunrise: Double = 0.0, val dhuhr: Double = 0.0, val asr: Double = 0.0,
    val maghrib: Double = 0.0, val sunset: Double = 0.0, val isha: Double = 0.0,
)

data class CalculationParameters(
    /** "MoonsightingCommittee" déclenche des règles spéciales ; "Other" sinon. */
    val method: String,
    val fajrAngle: Double = 0.0,
    val ishaAngle: Double = 0.0,
    val ishaInterval: Double = 0.0,
    val maghribAngle: Double = 0.0,
    val madhab: Madhab = Madhab.Shafi,
    val highLatitudeRule: HighLatitudeRule = HighLatitudeRule.MiddleOfTheNight,
    val adjustments: Adjustments = Adjustments(),
    val methodAdjustments: Adjustments = Adjustments(),
    val polarCircleResolution: PolarCircleResolution = PolarCircleResolution.Unresolved,
    val rounding: Rounding = Rounding.Nearest,
    val shafaq: Shafaq = Shafaq.General,
) {
    fun nightPortions(): Pair<Double, Double> = when (highLatitudeRule) {
        HighLatitudeRule.MiddleOfTheNight -> 1.0 / 2 to 1.0 / 2
        HighLatitudeRule.SeventhOfTheNight -> 1.0 / 7 to 1.0 / 7
        HighLatitudeRule.TwilightAngle -> fajrAngle / 60 to ishaAngle / 60
    }
}

private class Resolved(val solarTime: SolarTime, val tomorrowSolarTime: SolarTime)

private fun SolarTime.valid() = !sunrise.isNaN() && !sunset.isNaN()

private fun aqrabYaum(c: Coordinates, date: LocalDate, daysAdded: Int = 1, direction: Int = 1): Resolved? {
    if (daysAdded > ceil(365 / 2.0)) return null
    val testDate = date.plusDays((direction * daysAdded).toLong())
    val s = SolarTime(testDate, c)
    val t = SolarTime(testDate.plusDays(1), c)
    if (!s.valid() || !t.valid()) {
        return aqrabYaum(c, date, daysAdded + (if (direction > 0) 0 else 1), -direction)
    }
    return Resolved(s, t)
}

private fun aqrabBalad(c: Coordinates, date: LocalDate, latitude: Double): Resolved? {
    val cc = c.copy(latitude = latitude)
    val s = SolarTime(date, cc)
    val t = SolarTime(date.plusDays(1), cc)
    if (!s.valid() || !t.valid()) {
        return if (kotlin.math.abs(latitude) >= 65) aqrabBalad(c, date, latitude - sign(latitude) * 0.5) else null
    }
    return Resolved(s, t)
}

private fun polarResolved(r: PolarCircleResolution, date: LocalDate, c: Coordinates): Resolved {
    val def = Resolved(SolarTime(date, c), SolarTime(date.plusDays(1), c))
    return when (r) {
        PolarCircleResolution.AqrabYaum -> aqrabYaum(c, date) ?: def
        PolarCircleResolution.AqrabBalad -> aqrabBalad(c, date, c.latitude - sign(c.latitude) * 0.5) ?: def
        PolarCircleResolution.Unresolved -> def
    }
}

/**
 * Horaires d'un jour civil local. Les valeurs sont des instants en millisecondes
 * (Double ; NaN si l'heure n'existe pas).
 */
class PrayerTimes(val coordinates: Coordinates, val date: LocalDate, val params: CalculationParameters) {
    val fajr: Double
    val sunrise: Double
    val dhuhr: Double
    val asr: Double
    val sunset: Double
    val maghrib: Double
    val isha: Double

    init {
        var solarTime = SolarTime(date, coordinates)
        var dhuhrTime = utcDate(solarTime.transit, date)
        var sunriseTime = utcDate(solarTime.sunrise, date)
        var sunsetTime = utcDate(solarTime.sunset, date)
        val tomorrow = date.plusDays(1)
        var tomorrowSolarTime = SolarTime(tomorrow, coordinates)
        val resolver = params.polarCircleResolution

        if ((sunriseTime.isNaN() || sunsetTime.isNaN() || tomorrowSolarTime.sunrise.isNaN()) &&
            resolver != PolarCircleResolution.Unresolved
        ) {
            val r = polarResolved(resolver, date, coordinates)
            solarTime = r.solarTime
            tomorrowSolarTime = r.tomorrowSolarTime
            dhuhrTime = utcDate(solarTime.transit, date)
            sunriseTime = utcDate(solarTime.sunrise, date)
            sunsetTime = utcDate(solarTime.sunset, date)
        }

        val asrTime = utcDate(solarTime.afternoon(params.madhab.shadow), date)
        val tomorrowSunrise = utcDate(tomorrowSolarTime.sunrise, tomorrow)
        val night = (tomorrowSunrise - sunsetTime) / 1000
        val moon = params.method == "MoonsightingCommittee"

        var fajrTime = utcDate(solarTime.hourAngle(-1 * params.fajrAngle, false), date)
        if (moon && coordinates.latitude >= 55) {
            fajrTime = JsDate.addSeconds(sunriseTime, -(night / 7))
        }
        val safeFajr = if (moon) {
            Astronomical.seasonAdjustedMorningTwilight(coordinates.latitude, dayOfYear(date), date.year, sunriseTime)
        } else {
            JsDate.addSeconds(sunriseTime, -(params.nightPortions().first * night))
        }
        if (fajrTime.isNaN() || safeFajr > fajrTime) fajrTime = safeFajr

        var ishaTime: Double
        if (params.ishaInterval > 0) {
            ishaTime = JsDate.addMinutes(sunsetTime, params.ishaInterval)
        } else {
            ishaTime = utcDate(solarTime.hourAngle(-1 * params.ishaAngle, true), date)
            if (moon && coordinates.latitude >= 55) {
                ishaTime = JsDate.addSeconds(sunsetTime, night / 7)
            }
            val safeIsha = if (moon) {
                Astronomical.seasonAdjustedEveningTwilight(coordinates.latitude, dayOfYear(date), date.year, sunsetTime, params.shafaq)
            } else {
                JsDate.addSeconds(sunsetTime, params.nightPortions().second * night)
            }
            if (ishaTime.isNaN() || safeIsha < ishaTime) ishaTime = safeIsha
        }

        var maghribTime = sunsetTime
        if (params.maghribAngle != 0.0 && !params.maghribAngle.isNaN()) {
            val angleBased = utcDate(solarTime.hourAngle(-1 * params.maghribAngle, true), date)
            if (sunsetTime < angleBased && ishaTime > angleBased) maghribTime = angleBased
        }

        val a = params.adjustments
        val m = params.methodAdjustments
        val rd = params.rounding
        fajr = JsDate.roundedMinute(JsDate.addMinutes(fajrTime, a.fajr + m.fajr), rd)
        sunrise = JsDate.roundedMinute(JsDate.addMinutes(sunriseTime, a.sunrise + m.sunrise), rd)
        dhuhr = JsDate.roundedMinute(JsDate.addMinutes(dhuhrTime, a.dhuhr + m.dhuhr), rd)
        asr = JsDate.roundedMinute(JsDate.addMinutes(asrTime, a.asr + m.asr), rd)
        sunset = JsDate.roundedMinute(JsDate.addMinutes(sunsetTime, a.sunset + m.sunset), rd)
        maghrib = JsDate.roundedMinute(JsDate.addMinutes(maghribTime, a.maghrib + m.maghrib), rd)
        isha = JsDate.roundedMinute(JsDate.addMinutes(ishaTime, a.isha + m.isha), rd)
    }
}

/** Milieu et dernier tiers de la nuit (SunnahTimes). */
class SunnahTimes(pt: PrayerTimes, method: MidnightMethod) {
    val middleOfTheNight: Double
    val lastThirdOfTheNight: Double

    init {
        val next = PrayerTimes(pt.coordinates, pt.date.plusDays(1), pt.params)
        val dawn = if (method == MidnightMethod.SunsetToFajr) next.fajr else next.sunrise
        val nightSecs = (dawn - pt.sunset) / 1000.0
        middleOfTheNight = JsDate.roundedMinute(JsDate.addSeconds(pt.sunset, nightSecs / 2))
        lastThirdOfTheNight = JsDate.roundedMinute(JsDate.addSeconds(pt.sunset, nightSecs * (2.0 / 3)))
    }
}
