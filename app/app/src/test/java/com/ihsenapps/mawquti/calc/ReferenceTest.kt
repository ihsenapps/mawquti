package com.ihsenapps.mawquti.calc

import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

/**
 * Compare le calcul Kotlin au code JavaScript d'origine (adhan-extended + logique
 * d'al-azan) : référence produite par `make ref` dans ../tmp/mawquti/ref-out/UTC.
 * Exigence : exactement le même instant, à la milliseconde, pour toutes les heures.
 */
class ReferenceTest {
    private val dir = File(System.getProperty("ref.dir") ?: "../../../tmp/mawquti/ref-out/UTC")

    private fun d(s: String) = if (s.isEmpty()) null else s.toDouble()

    private fun settings(c: List<String>) = CalcSettings(
        latitude = c[1].toDouble(), longitude = c[2].toDouble(), methodKey = c[3],
        highLatitudeRule = HighLatitudeRule.entries.firstOrNull { it.key == c[4] },
        madhab = Madhab.entries.first { it.key == c[5] },
        shafaq = Shafaq.entries.first { it.key == c[6] },
        polarResolution = PolarCircleResolution.entries.first { it.key == c[7] },
        midnightMethod = MidnightMethod.entries.first { it.key == c[8] },
        rounding = Rounding.entries.firstOrNull { it.key == c[9] },
        fajrAngleOverride = d(c[10]), ishaAngleOverride = d(c[11]),
        maghribAngleOverride = d(c[12]), ishaIntervalOverride = d(c[13]),
        adjustments = Adjustments(
            fajr = c[14].toDouble(), sunrise = c[15].toDouble(), dhuhr = c[16].toDouble(), asr = c[17].toDouble(),
            sunset = c[18].toDouble(), maghrib = c[19].toDouble(), isha = c[20].toDouble(),
        ),
        midnightAdjustment = c[21].toDouble(), hijriDateAdjustment = c[22].toInt(),
    )

    @Test
    fun memesHorairesQueAlAzan() {
        assumeTrue("référence absente : lancer make ref", File(dir, "times.tsv").exists())
        val cases = File(dir, "cases.tsv").readLines().filter { it.isNotBlank() }
            .map { it.split('\t') }.associate { it[0].toInt() to settings(it) }
        var n = 0
        val errors = mutableListOf<String>()
        File(dir, "times.tsv").forEachLine { line ->
            if (line.isBlank()) return@forEachLine
            val f = line.split('\t')
            val s = cases.getValue(f[0].toInt())
            val date = LocalDate.parse(f[1])
            val ram = f[2] == "1"
            val got = computeDay(s, date) { ram }!!
            Prayer.entries.forEachIndexed { i, p ->
                val exp = f[3 + i]
                val g = got[p]
                val ok = if (exp == "NaN") g.isNaN() else (!g.isNaN() && g.toLong() == exp.toLong())
                if (!ok && errors.size < 30) errors += "cas ${f[0]} (${s.methodKey}, ${s.latitude}) $date ${p.key} : attendu $exp, obtenu ${if (g.isNaN()) "NaN" else g.toLong()}"
                if (!ok) n++
            }
        }
        assertEquals("écarts :\n" + errors.joinToString("\n"), 0, n)
    }
}
