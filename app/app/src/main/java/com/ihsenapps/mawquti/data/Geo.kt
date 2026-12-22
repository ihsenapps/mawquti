package com.ihsenapps.mawquti.data

import android.content.Context
import com.ihsenapps.mawquti.calc.Madhab
import java.text.Normalizer
import java.util.Locale
import kotlin.math.cos
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Une ville de la base hors ligne (GeoNames, CC-BY 4.0, reprise d'al-azan). */
class City(val name: String, val lat: Double, val lng: Double, val country: String, internal val keys: String) {
    val countryName: String get() = countryName(country)
}

fun countryName(code: String): String =
    Locale("", code).getDisplayCountry(Locale.getDefault()).ifEmpty { code }

object Geo {
    /** Gardée tant qu'Android a de la mémoire à revendre (≈ 30 Mo) ; sinon relue au besoin. */
    @Volatile private var cities: java.lang.ref.SoftReference<List<City>>? = null
    private val marks = Regex("\\p{M}+")

    private fun norm(s: String): String =
        if (s.all { it.code < 128 }) s.lowercase(Locale.ROOT).replace('-', ' ').trim() // cas courant, rapide
        else marks.replace(Normalizer.normalize(s.lowercase(Locale.ROOT), Normalizer.Form.NFD), "")
        .replace('-', ' ').replace('’', '\'').trim()

    /** Charge la base (≈ 140 000 villes) ; à appeler hors du fil principal. Les noms sont normalisés une fois pour toutes. */
    fun load(ctx: Context): List<City> = cities?.get() ?: synchronized(this) {
        cities?.get() ?: ctx.assets.open("cities.txt").bufferedReader().useLines { lines ->
            lines.mapNotNull { l ->
                val p = l.split('|')
                if (p.size != 5) null
                else {
                    // clés : |nom|autre1|autre2|  (tout normalisé)
                    val keys = buildString {
                        append('|').append(norm(p[0])).append('|')
                        if (p[1].isNotEmpty()) for (a in p[1].split(';')) append(norm(a)).append('|')
                    }
                    City(p[0], p[2].toDouble(), p[3].toDouble(), p[4], keys)
                }
            }.toList()
        }.also { cities = java.lang.ref.SoftReference(it) }
    }

    /** Recherche tolérante (accents, majuscules) ; les noms exacts d'abord. Annulable. */
    suspend fun search(ctx: Context, query: String, limit: Int = 30): List<City> {
        val q = norm(query).replace("|", "")
        if (q.length < 2) return emptyList()
        val all = load(ctx)
        val scored = ArrayList<Pair<Int, City>>()
        for ((i, c) in all.withIndex()) {
            if (i % 4096 == 0) currentCoroutineContext().ensureActive()
            val k = c.keys
            if (!k.contains(q)) continue
            val end = k.indexOf('|', 1)
            val nameExact = end == q.length + 1 && k.startsWith(q, 1)
            val score = when {
                nameExact -> 0
                k.indexOf("|$q|", end) >= 0 -> 1
                k.startsWith(q, 1) -> 2
                k.indexOf("|$q", end) >= 0 -> 3
                q.length >= 4 && k.indexOf(q) in 1 until end -> 4
                else -> -1
            }
            if (score >= 0) scored += score to c
        }
        // à score égal : les pays francophones / musulmans courants d'abord, puis le nom le plus court
        val first = setOf("FR", "BE", "CH", "MA", "DZ", "TN", "SN", "CA", "LU")
        return scored.sortedWith(compareBy({ it.first }, { if (it.second.country in first) 0 else 1 }, { it.second.name.length }))
            .take(limit).map { it.second }
    }

/** Ville la plus proche d'un point (pour nommer une position GPS). */
    fun nearest(ctx: Context, lat: Double, lng: Double): City? {
        val k = cos(Math.toRadians(lat))
        return load(ctx).minByOrNull { c ->
            val dy = c.lat - lat
            val dx = (c.lng - lng) * k
            dx * dx + dy * dy
        }
    }
}

/** Méthode de calcul et école conseillées selon le pays (on peut toujours changer). */
object Recommend {
    private val method = mapOf(
        "FR" to "France", "BE" to "MuslimWorldLeague", "CH" to "MuslimWorldLeague", "LU" to "MuslimWorldLeague",
        "DZ" to "Algeria", "TN" to "Tunisia", "MA" to "MuslimWorldLeague", "TR" to "Turkey",
        "SA" to "UmmAlQura", "YE" to "UmmAlQura", "AE" to "Dubai", "QA" to "Qatar", "KW" to "Kuwait",
        "BH" to "Gulf", "OM" to "Gulf",
        "EG" to "Egyptian", "SD" to "Egyptian", "LY" to "Egyptian", "SY" to "Egyptian", "LB" to "Egyptian",
        "IQ" to "Egyptian", "JO" to "Egyptian", "PS" to "Egyptian",
        "PK" to "Karachi", "IN" to "Karachi", "BD" to "Karachi", "AF" to "Karachi",
        "ID" to "Kemenag", "MY" to "Singapore", "SG" to "Singapore", "BN" to "Brunei",
        "US" to "NorthAmerica", "CA" to "NorthAmerica", "IR" to "Tehran", "RU" to "Russia",
        "GB" to "MoonsightingCommittee",
    )

    fun method(country: String?): String = method[country] ?: "MuslimWorldLeague"

    fun madhab(country: String?): Madhab =
        if (country in setOf("PK", "IN", "BD", "AF")) Madhab.Hanafi else Madhab.Shafi
}
