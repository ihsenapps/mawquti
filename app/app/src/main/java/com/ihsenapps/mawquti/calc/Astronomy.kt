package com.ihsenapps.mawquti.calc

/*
 * Traduction fidèle de adhan-extended 6.1.0 (MIT, Batoul Apps), la bibliothèque
 * utilisée par al-azan. On utilise StrictMath (fdlibm), comme le moteur V8,
 * pour obtenir exactement les mêmes nombres que le code JavaScript d'origine.
 */

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.floor

internal object M {
    fun sin(x: Double) = StrictMath.sin(x)
    fun cos(x: Double) = StrictMath.cos(x)
    fun tan(x: Double) = StrictMath.tan(x)
    fun asin(x: Double) = StrictMath.asin(x)
    fun acos(x: Double) = StrictMath.acos(x)
    fun atan(x: Double) = StrictMath.atan(x)
    fun atan2(y: Double, x: Double) = StrictMath.atan2(y, x)
    fun pow(x: Double, y: Double) = StrictMath.pow(x, y)

    fun dtr(d: Double) = d * Math.PI / 180.0
    fun rtd(r: Double) = r * 180.0 / Math.PI
    fun normalizeToScale(num: Double, max: Double) = num - max * floor(num / max)
    fun unwindAngle(a: Double) = normalizeToScale(a, 360.0)
    fun quadrantShiftAngle(a: Double): Double {
        if (a >= -180 && a <= 180) return a
        return a - 360 * jsRound(a / 360)
    }

    /** Math.round de JavaScript : .5 arrondi vers +∞. */
    fun jsRound(x: Double): Double {
        if (x.isNaN() || x.isInfinite()) return x
        val f = floor(x)
        return if (x - f >= 0.5) f + 1 else f
    }

    /** Math.trunc de JavaScript. */
    fun trunc(x: Double): Double = if (x < 0) kotlin.math.ceil(x) else floor(x)
}

/** Instant en millisecondes, comme un Date JavaScript (NaN = date invalide). */
internal object JsDate {
    private const val MAX = 8.64e15

    fun timeClip(t: Double): Double =
        if (t.isNaN() || abs(t) > MAX) Double.NaN else M.trunc(t) + 0.0

    fun addSeconds(t: Double, s: Double) = timeClip(t + s * 1000)
    fun addMinutes(t: Double, m: Double) = addSeconds(t, m * 60)

    fun utcSeconds(t: Double): Double =
        if (t.isNaN()) Double.NaN else M.normalizeToScale(floor(t / 1000), 60.0)

    fun roundedMinute(t: Double, rounding: Rounding = Rounding.Nearest): Double {
        val seconds = utcSeconds(t)
        var offset = if (seconds >= 30) 60 - seconds else -1 * seconds
        if (rounding == Rounding.Up) offset = 60 - seconds
        else if (rounding == Rounding.None) offset = 0.0
        return addSeconds(t, offset)
    }
}

internal fun isLeapYear(year: Int): Boolean {
    if (year % 4 != 0) return false
    if (year % 100 == 0 && year % 400 != 0) return false
    return true
}

internal fun dayOfYear(d: LocalDate): Int {
    val feb = if (isLeapYear(d.year)) 29 else 28
    val months = intArrayOf(31, feb, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)
    var r = 0
    for (i in 0 until d.monthValue - 1) r += months[i]
    return r + d.dayOfMonth
}

/** Heure décimale → instant UTC à la date donnée (TimeComponents.utcDate). */
internal fun utcDate(num: Double, d: LocalDate): Double {
    val hours = floor(num)
    val minutes = floor((num - hours) * 60)
    val seconds = floor((num - (hours + minutes / 60)) * 60 * 60)
    val t = d.toEpochDay() * 86_400_000.0 + hours * 3_600_000.0 + minutes * 60_000.0 + seconds * 1000.0
    return JsDate.timeClip(t)
}

internal object Astronomical {
    fun meanSolarLongitude(T: Double): Double =
        M.unwindAngle(280.4664567 + 36000.76983 * T + 0.0003032 * M.pow(T, 2.0))

    fun meanLunarLongitude(T: Double): Double = M.unwindAngle(218.3165 + 481267.8813 * T)

    fun ascendingLunarNodeLongitude(T: Double): Double =
        M.unwindAngle(125.04452 - 1934.136261 * T + 0.0020708 * M.pow(T, 2.0) + M.pow(T, 3.0) / 450000)

    fun meanSolarAnomaly(T: Double): Double =
        M.unwindAngle(357.52911 + 35999.05029 * T - 0.0001537 * M.pow(T, 2.0))

    fun solarEquationOfTheCenter(T: Double, meanAnomaly: Double): Double {
        val Mrad = M.dtr(meanAnomaly)
        val term1 = (1.914602 - 0.004817 * T - 0.000014 * M.pow(T, 2.0)) * M.sin(Mrad)
        val term2 = (0.019993 - 0.000101 * T) * M.sin(2 * Mrad)
        val term3 = 0.000289 * M.sin(3 * Mrad)
        return term1 + term2 + term3
    }

    fun apparentSolarLongitude(T: Double, L0: Double): Double {
        val longitude = L0 + solarEquationOfTheCenter(T, meanSolarAnomaly(T))
        val Omega = 125.04 - 1934.136 * T
        val Lambda = longitude - 0.00569 - 0.00478 * M.sin(M.dtr(Omega))
        return M.unwindAngle(Lambda)
    }

    fun meanObliquityOfTheEcliptic(T: Double): Double =
        23.439291 - 0.013004167 * T - 0.0000001639 * M.pow(T, 2.0) + 0.0000005036 * M.pow(T, 3.0)

    fun apparentObliquityOfTheEcliptic(T: Double, Epsilon0: Double): Double {
        val O = 125.04 - 1934.136 * T
        return Epsilon0 + 0.00256 * M.cos(M.dtr(O))
    }

    fun meanSiderealTime(T: Double): Double {
        val JD = T * 36525 + 2451545.0
        val Theta = 280.46061837 + 360.98564736629 * (JD - 2451545) + 0.000387933 * M.pow(T, 2.0) - M.pow(T, 3.0) / 38710000
        return M.unwindAngle(Theta)
    }

    fun nutationInLongitude(L0: Double, Lp: Double, Omega: Double): Double {
        val term1 = -17.2 / 3600 * M.sin(M.dtr(Omega))
        val term2 = 1.32 / 3600 * M.sin(2 * M.dtr(L0))
        val term3 = 0.23 / 3600 * M.sin(2 * M.dtr(Lp))
        val term4 = 0.21 / 3600 * M.sin(2 * M.dtr(Omega))
        return term1 - term2 - term3 + term4
    }

    fun nutationInObliquity(L0: Double, Lp: Double, Omega: Double): Double {
        val term1 = 9.2 / 3600 * M.cos(M.dtr(Omega))
        val term2 = 0.57 / 3600 * M.cos(2 * M.dtr(L0))
        val term3 = 0.1 / 3600 * M.cos(2 * M.dtr(Lp))
        val term4 = 0.09 / 3600 * M.cos(2 * M.dtr(Omega))
        return term1 + term2 + term3 - term4
    }

    fun altitudeOfCelestialBody(Phi: Double, delta: Double, H: Double): Double {
        val term1 = M.sin(M.dtr(Phi)) * M.sin(M.dtr(delta))
        val term2 = M.cos(M.dtr(Phi)) * M.cos(M.dtr(delta)) * M.cos(M.dtr(H))
        return M.rtd(M.asin(term1 + term2))
    }

    fun approximateTransit(L: Double, Theta0: Double, a2: Double): Double {
        val Lw = L * -1
        return M.normalizeToScale((a2 + Lw - Theta0) / 360, 1.0)
    }

    fun correctedTransit(m0: Double, L: Double, Theta0: Double, a2: Double, a1: Double, a3: Double): Double {
        val Lw = L * -1
        val Theta = M.unwindAngle(Theta0 + 360.985647 * m0)
        val a = M.unwindAngle(interpolateAngles(a2, a1, a3, m0))
        val H = M.quadrantShiftAngle(Theta - Lw - a)
        val dm = H / -360
        return (m0 + dm) * 24
    }

    fun correctedHourAngle(
        m0: Double, h0: Double, c: Coordinates, afterTransit: Boolean, Theta0: Double,
        a2: Double, a1: Double, a3: Double, d2: Double, d1: Double, d3: Double,
    ): Double {
        val Lw = c.longitude * -1
        val term1 = M.sin(M.dtr(h0)) - M.sin(M.dtr(c.latitude)) * M.sin(M.dtr(d2))
        val term2 = M.cos(M.dtr(c.latitude)) * M.cos(M.dtr(d2))
        val H0 = M.rtd(M.acos(term1 / term2))
        val m = if (afterTransit) m0 + H0 / 360 else m0 - H0 / 360
        val Theta = M.unwindAngle(Theta0 + 360.985647 * m)
        val a = M.unwindAngle(interpolateAngles(a2, a1, a3, m))
        val delta = interpolate(d2, d1, d3, m)
        val H = Theta - Lw - a
        val h = altitudeOfCelestialBody(c.latitude, delta, H)
        val term3 = h - h0
        val term4 = 360 * M.cos(M.dtr(delta)) * M.cos(M.dtr(c.latitude)) * M.sin(M.dtr(H))
        val dm = term3 / term4
        return (m + dm) * 24
    }

    fun interpolate(y2: Double, y1: Double, y3: Double, n: Double): Double {
        val a = y2 - y1
        val b = y3 - y2
        val c = b - a
        return y2 + n / 2 * (a + b + n * c)
    }

    fun interpolateAngles(y2: Double, y1: Double, y3: Double, n: Double): Double {
        val a = M.unwindAngle(y2 - y1)
        val b = M.unwindAngle(y3 - y2)
        val c = b - a
        return y2 + n / 2 * (a + b + n * c)
    }

    fun julianDay(year: Int, month: Int, day: Int, hours: Double = 0.0): Double {
        val Y = M.trunc(if (month > 2) year.toDouble() else (year - 1).toDouble())
        val Mo = M.trunc(if (month > 2) month.toDouble() else (month + 12).toDouble())
        val D = day + hours / 24
        val A = M.trunc(Y / 100)
        val B = M.trunc(2 - A + M.trunc(A / 4))
        val i0 = M.trunc(365.25 * (Y + 4716))
        val i1 = M.trunc(30.6001 * (Mo + 1))
        return i0 + i1 + D + B - 1524.5
    }

    fun julianCentury(jd: Double) = (jd - 2451545.0) / 36525

    private fun seasonal(a: Double, b: Double, c: Double, d: Double, dyy: Int): Double = when {
        dyy < 91 -> a + (b - a) / 91.0 * dyy
        dyy < 137 -> b + (c - b) / 46.0 * (dyy - 91)
        dyy < 183 -> c + (d - c) / 46.0 * (dyy - 137)
        dyy < 229 -> d + (c - d) / 46.0 * (dyy - 183)
        dyy < 275 -> c + (b - c) / 46.0 * (dyy - 229)
        else -> b + (a - b) / 91.0 * (dyy - 275)
    }

    fun seasonAdjustedMorningTwilight(latitude: Double, doy: Int, year: Int, sunrise: Double): Double {
        val l = abs(latitude)
        val a = 75 + 28.65 / 55.0 * l
        val b = 75 + 19.44 / 55.0 * l
        val c = 75 + 32.74 / 55.0 * l
        val d = 75 + 48.1 / 55.0 * l
        val adj = seasonal(a, b, c, d, daysSinceSolstice(doy, year, latitude))
        return JsDate.addSeconds(sunrise, M.jsRound(adj * -60.0))
    }

    fun seasonAdjustedEveningTwilight(latitude: Double, doy: Int, year: Int, sunset: Double, shafaq: Shafaq): Double {
        val l = abs(latitude)
        val a: Double; val b: Double; val c: Double; val d: Double
        when (shafaq) {
            Shafaq.Ahmer -> { a = 62 + 17.4 / 55.0 * l; b = 62 - 7.16 / 55.0 * l; c = 62 + 5.12 / 55.0 * l; d = 62 + 19.44 / 55.0 * l }
            Shafaq.Abyad -> { a = 75 + 25.6 / 55.0 * l; b = 75 + 7.16 / 55.0 * l; c = 75 + 36.84 / 55.0 * l; d = 75 + 81.84 / 55.0 * l }
            Shafaq.General -> { a = 75 + 25.6 / 55.0 * l; b = 75 + 2.05 / 55.0 * l; c = 75 - 9.21 / 55.0 * l; d = 75 + 6.14 / 55.0 * l }
        }
        val adj = seasonal(a, b, c, d, daysSinceSolstice(doy, year, latitude))
        return JsDate.addSeconds(sunset, M.jsRound(adj * 60.0))
    }

    fun daysSinceSolstice(doy: Int, year: Int, latitude: Double): Int {
        val southernOffset = if (isLeapYear(year)) 173 else 172
        val daysInYear = if (isLeapYear(year)) 366 else 365
        var r: Int
        if (latitude >= 0) {
            r = doy + 10
            if (r >= daysInYear) r -= daysInYear
        } else {
            r = doy - southernOffset
            if (r < 0) r += daysInYear
        }
        return r
    }
}

internal class SolarCoordinates(julianDay: Double) {
    val declination: Double
    val rightAscension: Double
    val apparentSiderealTime: Double

    init {
        val T = Astronomical.julianCentury(julianDay)
        val L0 = Astronomical.meanSolarLongitude(T)
        val Lp = Astronomical.meanLunarLongitude(T)
        val Omega = Astronomical.ascendingLunarNodeLongitude(T)
        val Lambda = M.dtr(Astronomical.apparentSolarLongitude(T, L0))
        val Theta0 = Astronomical.meanSiderealTime(T)
        val dPsi = Astronomical.nutationInLongitude(L0, Lp, Omega)
        val dEpsilon = Astronomical.nutationInObliquity(L0, Lp, Omega)
        val Epsilon0 = Astronomical.meanObliquityOfTheEcliptic(T)
        val EpsilonApparent = M.dtr(Astronomical.apparentObliquityOfTheEcliptic(T, Epsilon0))
        declination = M.rtd(M.asin(M.sin(EpsilonApparent) * M.sin(Lambda)))
        rightAscension = M.unwindAngle(M.rtd(M.atan2(M.cos(EpsilonApparent) * M.sin(Lambda), M.cos(Lambda))))
        apparentSiderealTime = Theta0 + dPsi * 3600 * M.cos(M.dtr(Epsilon0 + dEpsilon)) / 3600
    }
}

internal class SolarTime(date: LocalDate, val observer: Coordinates) {
    private val solar: SolarCoordinates
    private val prevSolar: SolarCoordinates
    private val nextSolar: SolarCoordinates
    val approxTransit: Double
    val transit: Double
    val sunrise: Double
    val sunset: Double

    init {
        val jd = Astronomical.julianDay(date.year, date.monthValue, date.dayOfMonth, 0.0)
        solar = SolarCoordinates(jd)
        prevSolar = SolarCoordinates(jd - 1)
        nextSolar = SolarCoordinates(jd + 1)
        val m0 = Astronomical.approximateTransit(observer.longitude, solar.apparentSiderealTime, solar.rightAscension)
        approxTransit = m0
        transit = Astronomical.correctedTransit(
            m0, observer.longitude, solar.apparentSiderealTime,
            solar.rightAscension, prevSolar.rightAscension, nextSolar.rightAscension,
        )
        val solarAltitude = -50.0 / 60.0
        sunrise = hourAngle(solarAltitude, false)
        sunset = hourAngle(solarAltitude, true)
    }

    fun hourAngle(angle: Double, afterTransit: Boolean): Double = Astronomical.correctedHourAngle(
        approxTransit, angle, observer, afterTransit, solar.apparentSiderealTime,
        solar.rightAscension, prevSolar.rightAscension, nextSolar.rightAscension,
        solar.declination, prevSolar.declination, nextSolar.declination,
    )

    fun afternoon(shadowLength: Double): Double {
        val tangent = abs(observer.latitude - solar.declination)
        val inverse = shadowLength + M.tan(M.dtr(tangent))
        val angle = M.rtd(M.atan(1.0 / inverse))
        return hourAngle(angle, true)
    }
}

/** Direction de la Qibla en degrés depuis le nord (sens horaire). */
fun qibla(c: Coordinates): Double {
    val mLat = 21.4225241
    val mLon = 39.8261818
    val term1 = M.sin(M.dtr(mLon) - M.dtr(c.longitude))
    val term2 = M.cos(M.dtr(c.latitude)) * M.tan(M.dtr(mLat))
    val term3 = M.sin(M.dtr(c.latitude)) * M.cos(M.dtr(mLon) - M.dtr(c.longitude))
    return M.unwindAngle(M.rtd(M.atan2(term1, term2 - term3)))
}
