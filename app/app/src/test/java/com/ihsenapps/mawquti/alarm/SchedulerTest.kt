package com.ihsenapps.mawquti.alarm

import com.ihsenapps.mawquti.calc.Adjustments
import com.ihsenapps.mawquti.calc.CalcSettings
import com.ihsenapps.mawquti.calc.Prayer
import com.ihsenapps.mawquti.data.AppSettings
import com.ihsenapps.mawquti.data.PrayerAlarm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.TimeZone

/** Réglages du téléphone du parent : Toulouse, ISNA, Maghrib +5, notifications Dhohr → ʿIchā. */
class SchedulerTest {
    init { TimeZone.setDefault(TimeZone.getTimeZone("Europe/Paris")) }
    private val zone = ZoneId.of("Europe/Paris")
    private val s = AppSettings(
        calc = CalcSettings(43.60426, 1.44367, "NorthAmerica", adjustments = Adjustments(maghrib = 5.0)),
        alarms = listOf(Prayer.Dhuhr, Prayer.Asr, Prayer.Maghrib, Prayer.Isha).associateWith { PrayerAlarm(notify = true) },
    )
    private fun at(h: Int, m: Int, d: Int = 19) = ZonedDateTime.of(2026, 12, d, h, m, 0, 0, zone).toInstant().toEpochMilli()
    private fun hm(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(zone).let { "%02d:%02d".format(it.hour, it.minute) }

    @Test fun apresMidi() {
        val a = Scheduler.next(s, at(14, 5))!!
        assertEquals(Prayer.Asr, a.prayer); assertEquals("15:02", hm(a.time))
    }

    @Test fun apresIchaOnPasseAuDhohrDuLendemain() {
        val a = Scheduler.next(s, at(19, 0))!!
        assertEquals(Prayer.Dhuhr, a.prayer); assertEquals("12:53", hm(a.time))
    }

    @Test fun pileALHeureCompte() {
        val a = Scheduler.next(s, at(17, 24))!!
        assertEquals(Prayer.Maghrib, a.prayer)
    }

    @Test fun milieuDeLaNuitApresMinuit() {
        val n = s.copy(alarms = mapOf(Prayer.Midnight to PrayerAlarm(notify = true)))
        val a = Scheduler.next(n, at(0, 1, 20))!!
        assertEquals(Prayer.Midnight, a.prayer); assertEquals("00:08", hm(a.time))
    }

    @Test fun rienDemande() {
        assertNull(Scheduler.next(s.copy(alarms = emptyMap()), at(12, 0)))
    }
}
