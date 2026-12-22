package com.ihsenapps.mawquti.data

import com.ihsenapps.mawquti.R
import com.ihsenapps.mawquti.calc.DayTimes
import com.ihsenapps.mawquti.calc.Prayer

/**
 * Créneaux des adhkar, bornés par les heures de prière du jour :
 * matin = Fajr → Chourouq, soir = ʿAṣr → Maghrib, nuit = Maghrib → milieu de la nuit.
 */
enum class Slot(val label: Int, val ar: String, val start: Prayer, val end: Prayer) {
    Morning(R.string.slot_morning, "أذكار الصباح", Prayer.Fajr, Prayer.Sunrise),
    Evening(R.string.slot_evening, "أذكار المساء", Prayer.Asr, Prayer.Maghrib),
    Night(R.string.slot_night, "أذكار النوم", Prayer.Maghrib, Prayer.Midnight),
}

/** Un créneau daté : début et fin en millisecondes. */
class SlotTime(val slot: Slot, val start: Double, val end: Double) {
    fun contains(now: Long) = now >= start && now < end
}

object Adhkar {
    /** Créneaux du jour ; [on] filtre les créneaux activés dans les réglages. */
    fun slots(day: DayTimes, on: (Slot) -> Boolean = { true }): List<SlotTime> =
        Slot.entries.filter(on).map { SlotTime(it, day[it.start], day[it.end]) }.filter { !it.start.isNaN() && !it.end.isNaN() }

    /** Créneau en cours, sinon null. */
    fun current(now: Long, today: DayTimes?, on: (Slot) -> Boolean = { true }): SlotTime? =
        today?.let { slots(it, on).firstOrNull { s -> s.contains(now) } }

    /** Prochain créneau à venir (aujourd'hui, sinon demain). */
    fun next(now: Long, today: DayTimes?, tomorrow: DayTimes?, on: (Slot) -> Boolean = { true }): Pair<SlotTime, Boolean>? {
        today?.let { d -> slots(d, on).firstOrNull { it.start > now }?.let { return it to false } }
        tomorrow?.let { d -> slots(d, on).firstOrNull()?.let { return it to true } }
        return null
    }
}
