package com.ihsenapps.mawquti.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.time.LocalDate

/**
 * Compteurs des adhkar du jour (un compteur par dhikr et par créneau) et taille du texte du lecteur.
 * Gardés dans les SharedPreferences ; ceux des jours passés sont effacés.
 */
class AdhkarProgress(ctx: Context) {
    private val app = ctx.applicationContext
    private val sp = ctx.getSharedPreferences("adhkar", Context.MODE_PRIVATE)
    private val cache = mutableStateMapOf<String, Map<Int, Int>>()

    var textSize by mutableFloatStateOf(sp.getFloat(KEY_SIZE, 26f))
        private set

    /** Afficher les sections Traduction / Référence (réglage). */
    var showTranslation by mutableStateOf(sp.getBoolean("show_tr", true))
        private set
    var showReference by mutableStateOf(sp.getBoolean("show_ref", true))
        private set

    /** Sections dépliées : l'état est gardé d'un dhikr à l'autre et d'une fois sur l'autre (pliées au départ). */
    var openTranslation by mutableStateOf(sp.getBoolean("open_tr", false))
        private set
    var openReference by mutableStateOf(sp.getBoolean("open_ref", false))
        private set

    /** Notifications des adhkar activées : toutes (interrupteur général) et par créneau. N'agit que sur les notifications. */
    var allOn by mutableStateOf(sp.getBoolean("all_on", false))
        private set
    private val slotOn = mutableStateMapOf<Slot, Boolean>().apply { Slot.entries.forEach { put(it, sp.getBoolean("on_${it.name}", true)) } }

    fun isOn(slot: Slot) = allOn && slotOn[slot] != false
    fun slotSwitch(slot: Slot) = slotOn[slot] != false
    fun putAllOn(v: Boolean) { allOn = v; sp.edit().putBoolean("all_on", v).apply(); reschedule() }
    fun putSlotOn(slot: Slot, v: Boolean) { slotOn[slot] = v; sp.edit().putBoolean("on_${slot.name}", v).apply(); reschedule() }

    /** Rappel des jours blancs (veille du 13 hégirien), indépendant de l'interrupteur général. */
    var whiteOn by mutableStateOf(sp.getBoolean("white_on", false))
        private set
    fun putWhiteOn(v: Boolean) { whiteOn = v; sp.edit().putBoolean("white_on", v).apply(); reschedule() }

    private fun reschedule() = com.ihsenapps.mawquti.alarm.AdhkarAlarm.schedule(app)

    fun putShowTranslation(v: Boolean) { showTranslation = v; sp.edit().putBoolean("show_tr", v).apply() }
    fun putShowReference(v: Boolean) { showReference = v; sp.edit().putBoolean("show_ref", v).apply() }
    fun putOpenTranslation(v: Boolean) { openTranslation = v; sp.edit().putBoolean("open_tr", v).apply() }
    fun putOpenReference(v: Boolean) { openReference = v; sp.edit().putBoolean("open_ref", v).apply() }

    init {
        // on ne garde que les compteurs d'hier et d'aujourd'hui
        val keep = setOf(LocalDate.now().toString(), LocalDate.now().minusDays(1).toString())
        val old = sp.all.keys.filter { '/' in it && it.substringBefore('/') !in keep }
        if (old.isNotEmpty()) sp.edit().apply { old.forEach { remove(it) } }.apply()
    }

    private fun key(day: LocalDate, slot: Slot) = "$day/${slot.name}"

    /** Compteurs du créneau, un par dhikr (0 si pas encore commencé). */
    fun counts(day: LocalDate, slot: Slot): List<Int> {
        val m = stored(key(day, slot))
        // rangés par identifiant de dhikr : un changement d'ordre ne mélange pas les compteurs
        return AdhkarText.of(slot).map { (m[it.id] ?: 0).coerceAtMost(it.times) }
    }

    fun set(day: LocalDate, slot: Slot, index: Int, value: Int) {
        val k = key(day, slot)
        save(k, stored(k) + (AdhkarText.of(slot)[index].id to value))
    }

    fun reset(day: LocalDate, slot: Slot) = save(key(day, slot), emptyMap())

    /** « id:compte,id:compte » ; l'ancien format (comptes par position) est ignoré. */
    private fun stored(k: String): Map<Int, Int> = cache[k] ?: sp.getString(k, null).orEmpty().split(',').mapNotNull {
        val p = it.split(':'); if (p.size == 2) p[0].toIntOrNull()?.let { id -> p[1].toIntOrNull()?.let { c -> id to c } } else null
    }.toMap()

    /** Nombre d'adhkar terminés dans le créneau. */
    fun doneCount(day: LocalDate, slot: Slot): Int {
        val c = counts(day, slot)
        return AdhkarText.of(slot).withIndex().count { (i, d) -> c[i] >= d.times }
    }

    fun isDone(day: LocalDate, slot: Slot) = doneCount(day, slot) == AdhkarText.of(slot).size

    fun changeTextSize(delta: Float) {
        textSize = (textSize + delta).coerceIn(18f, 44f)
        sp.edit().putFloat(KEY_SIZE, textSize).apply()
    }

    private fun save(k: String, m: Map<Int, Int>) {
        cache[k] = m
        sp.edit().putString(k, m.entries.joinToString(",") { "${it.key}:${it.value}" }).apply()
    }

    private companion object {
        const val KEY_SIZE = "text_size"
    }
}
