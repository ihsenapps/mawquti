package com.ihsenapps.mawquti.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

enum class DuaPack { Rabbana, Rabbi, Mine }

/** Une du'a : texte arabe seul ; `ref` (sourate:verset) ne sert qu'à la liste des réglages. */
class Dua(val id: String, val pack: DuaPack, val ar: String, val ref: String = "")

/**
 * « Du'a du jour » : réglages, du'as personnelles et cycle de tirage.
 * Tirage sans remise : on note les du'as déjà passées ; quand toutes les du'as
 * choisies sont passées, on recommence dans un nouvel ordre aléatoire.
 */
class DuaStore(ctx: Context) {
    private val app = ctx.applicationContext
    private val p = app.getSharedPreferences("duas", Context.MODE_PRIVATE)

    var enabled by mutableStateOf(p.getBoolean("enabled", true)); private set
    /** Plage horaire, en minutes depuis minuit (09:30–10:30 par défaut). */
    var start by mutableStateOf(p.getInt("start", 9 * 60 + 30)); private set
    var end by mutableStateOf(p.getInt("end", 10 * 60 + 30)); private set
    /** Du'as décochées (tout est coché par défaut, y compris les nouvelles). */
    var off by mutableStateOf(p.getStringSet("off", emptySet())!!.toSet()); private set
    /** Du'as ajoutées par l'utilisateur, dans n'importe quel paquet. */
    var mine by mutableStateOf(loadMine()); private set
    /** Du'as du Coran retirées par l'utilisateur (rétablissables). */
    var removed by mutableStateOf(p.getStringSet("removed", emptySet())!!.toSet()); private set

    fun putEnabled(v: Boolean) { enabled = v; p.edit().putBoolean("enabled", v).apply(); reschedule() }
    fun putWindow(s: Int, e: Int) {
        start = s; end = e
        p.edit().putInt("start", s).putInt("end", e).apply()
        reschedule()
    }

    fun isOn(d: Dua) = d.id !in off
    fun putOn(ids: Collection<String>, on: Boolean) {
        off = if (on) off - ids.toSet() else off + ids
        p.edit().putStringSet("off", off).apply()
    }

    private fun builtin(pack: DuaPack): List<Dua> = when (pack) {
        DuaPack.Rabbana -> DuaText.rabbana
        DuaPack.Rabbi -> DuaText.rabbi
        DuaPack.Mine -> emptyList()
    }

    fun of(pack: DuaPack): List<Dua> = builtin(pack).filter { it.id !in removed } + mine.filter { it.pack == pack }

    /** Du'a ajoutée par l'utilisateur (modifiable), par opposition à une du'a du Coran. */
    fun isMine(d: Dua) = mine.any { it.id == d.id }

    /** Nombre de du'as du Coran retirées dans ce paquet. */
    fun removedIn(pack: DuaPack) = builtin(pack).count { it.id in removed }

    fun remove(d: Dua) {
        if (isMine(d)) { deleteMine(d.id); return }
        removed = removed + d.id
        p.edit().putStringSet("removed", removed).apply()
        putOn(listOf(d.id), true)
    }

    fun restore(pack: DuaPack) {
        removed = removed - builtin(pack).map { it.id }.toSet()
        p.edit().putStringSet("removed", removed).apply()
    }

    fun all(): List<Dua> = DuaPack.entries.flatMap { of(it) }
    fun selected(): List<Dua> = all().filter(::isOn)

    // ---- du'as personnelles
    private fun loadMine(): List<Dua> {
        val a = runCatching { JSONArray(p.getString("mine", "[]")) }.getOrElse { JSONArray() }
        return (0 until a.length()).map {
            a.getJSONObject(it).let { o ->
                val pack = runCatching { DuaPack.valueOf(o.optString("pack", "Mine")) }.getOrDefault(DuaPack.Mine)
                Dua(o.getString("id"), pack, o.getString("ar"))
            }
        }
    }

    private fun saveMine(l: List<Dua>) {
        mine = l
        val a = JSONArray()
        l.forEach { a.put(JSONObject().put("id", it.id).put("ar", it.ar).put("pack", it.pack.name)) }
        p.edit().putString("mine", a.toString()).apply()
    }

    fun addMine(text: String, pack: DuaPack = DuaPack.Mine) {
        val n = p.getInt("mine_next", 1)
        p.edit().putInt("mine_next", n + 1).apply()
        saveMine(mine + Dua("m$n", pack, text.trim()))
    }

    fun editMine(id: String, text: String) = saveMine(mine.map { if (it.id == id) Dua(id, it.pack, text.trim()) else it })
    fun deleteMine(id: String) { saveMine(mine.filter { it.id != id }); putOn(listOf(id), true) }

    // ---- programmation (utilisé par DuaScheduler)
    var nextAt: Long
        get() = p.getLong("next_at", 0L)
        set(v) = p.edit().putLong("next_at", v).apply()
    /** Jour (epochDay) de la plage visée par nextAt, et plage utilisée pour le tirer. */
    var nextDay: Long
        get() = p.getLong("next_day", -1L)
        set(v) = p.edit().putLong("next_day", v).apply()
    var nextKey: String
        get() = p.getString("next_key", "")!!
        set(v) = p.edit().putString("next_key", v).apply()
    var lastDay: Long
        get() = p.getLong("last_day", -1L)
        set(v) = p.edit().putLong("last_day", v).apply()

    private fun reschedule() = com.ihsenapps.mawquti.alarm.DuaScheduler.schedule(app)

    /**
     * Du'as de la notification : autant qu'il en tient dans la notification dépliée.
     * Avec `advance`, le cycle avance (sinon simple aperçu).
     */
    fun pick(advance: Boolean = true): List<Dua> {
        val pool = selected()
        if (pool.isEmpty()) return emptyList()
        val ids = pool.map { it.id }.toSet()
        var seen = p.getStringSet("seen", emptySet())!!.filter { it in ids }.toMutableSet()
        val out = mutableListOf<Dua>()
        var lines = 0
        var left = pool.filter { it.id !in seen }.shuffled()
        while (true) {
            if (left.isEmpty()) {
                // toutes passées : nouveau cycle, dans un nouvel ordre
                seen = mutableSetOf()
                left = pool.filter { it !in out }.shuffled()
                if (left.isEmpty()) break
            }
            val d = left.first()
            val l = lines(d.ar)
            if (out.isNotEmpty() && lines + l > MAX_LINES) break
            out += d; lines += l; seen += d.id
            left = left.drop(1)
        }
        if (advance) p.edit().putStringSet("seen", seen).apply()
        return out
    }

    companion object {
        /** Lignes visibles d'une notification dépliée (texte arabe vocalisé). */
        const val MAX_LINES = 8
        private const val PER_LINE = 30

        /** Nombre de lignes estimé : on compte lettres et espaces, pas les voyelles. */
        fun lines(ar: String): Int {
            val n = ar.count { it == ' ' || it in 'ء'..'ي' || it in 'ٱ'..'ۓ' }
            return (n + PER_LINE - 1) / PER_LINE
        }
    }
}
