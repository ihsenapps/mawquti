package com.ihsenapps.mawquti.data

import android.icu.util.IslamicCalendar
import android.icu.util.TimeZone
import java.time.LocalDate

/**
 * Date hégirienne : calendrier ICU « islamic » (astronomique, comme al-azan) ou « Umm al-Qura »,
 * décalé de l'ajustement choisi par l'utilisateur (en jours).
 */
object Hijri {
    data class HDate(val day: Int, val month: Int, val year: Int)

    /** Réglage : décalage en jours et calendrier (astronomique ou Umm al-Qura). */
    data class Mode(val adjustment: Int = 0, val ummAlQura: Boolean = false)

    private val monthsAr = listOf(
        "مُحَرَّم", "صَفَر", "رَبِيع الأَوَّل", "رَبِيع الآخِر", "جُمَادَى الأُولَى", "جُمَادَى الآخِرَة",
        "رَجَب", "شَعْبَان", "رَمَضَان", "شَوَّال", "ذُو القَعْدَة", "ذُو الحِجَّة",
    )
    private val monthsFr = listOf(
        "Mouharram", "Safar", "Rabiʿ al-awwal", "Rabiʿ ath-thani", "Joumada al-oula", "Joumada ath-thania",
        "Rajab", "Chaʿbane", "Ramadan", "Chawwal", "Dhou al-qiʿda", "Dhou al-hijja",
    )

    fun of(date: LocalDate, mode: Mode): HDate {
        val d = date.plusDays(mode.adjustment.toLong())
        val cal = IslamicCalendar(TimeZone.GMT_ZONE, android.icu.util.ULocale.ROOT)
        cal.calculationType = if (mode.ummAlQura) IslamicCalendar.CalculationType.ISLAMIC_UMALQURA else IslamicCalendar.CalculationType.ISLAMIC
        cal.timeInMillis = d.toEpochDay() * 86_400_000L + 12 * 3_600_000L
        return HDate(cal.get(IslamicCalendar.DAY_OF_MONTH), cal.get(IslamicCalendar.MONTH) + 1, cal.get(IslamicCalendar.EXTENDED_YEAR))
    }

    fun isRamadan(date: LocalDate, mode: Mode) = of(date, mode).month == 9

    fun monthAr(m: Int) = monthsAr[m - 1]

    /** Premier et dernier jour (grégoriens) du mois hégirien qui contient [date]. */
    fun monthRange(date: LocalDate, adjustment: Mode): Pair<LocalDate, LocalDate> {
        val start = date.minusDays(of(date, adjustment).day - 1L)
        var end = start.plusDays(28)
        while (of(end.plusDays(1), adjustment).day != 1) end = end.plusDays(1)
        return start to end
    }

    fun arDigits(n: Int) = n.toString().map { '٠' + (it - '0') }.joinToString("")

    fun arabic(h: HDate) = "${arDigits(h.day)} ${monthsAr[h.month - 1]} ${arDigits(h.year)}"
    /** Nom du mois dans la langue de l'interface (le français a sa propre graphie, les autres viennent d'ICU). */
    fun monthName(ctx: android.content.Context, m: Int): String {
        val loc = ctx.resources.configuration.locales[0]
        return when (loc.language) {
            "fr" -> monthsFr[m - 1]
            "ar" -> monthsAr[m - 1]
            else -> android.icu.text.DateFormatSymbols(IslamicCalendar(android.icu.util.ULocale.forLocale(loc)), android.icu.util.ULocale.forLocale(loc))
                .getMonths(android.icu.text.DateFormatSymbols.STANDALONE, android.icu.text.DateFormatSymbols.WIDE)[m - 1]
        }
    }
    fun local(ctx: android.content.Context, h: HDate) =
        "${String.format("%d", h.day)} ${monthName(ctx, h.month)} ${String.format("%d", h.year)}"
}

/** Mode hégirien des réglages de calcul. */
val com.ihsenapps.mawquti.calc.CalcSettings.hijri get() = Hijri.Mode(hijriDateAdjustment, hijriUmmAlQura)
