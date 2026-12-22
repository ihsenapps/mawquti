package com.ihsenapps.mawquti.data

import android.content.Context
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Une ligne ou un polygone : coordonnées [lon0, lat0, lon1, lat1, …] en degrés. */
class Shape(val type: Int, val pts: FloatArray, val name: String? = null)

/** Contours du monde embarqués (Natural Earth 1:50m, domaine public) — assets/world.bin. */
object World {
    const val LAND = 0
    const val LAKE = 1
    const val BORDER = 2

    @Volatile private var shapes: List<Shape>? = null

    fun load(ctx: Context): List<Shape> = shapes ?: synchronized(this) {
        shapes ?: run {
            val b = ByteBuffer.wrap(ctx.assets.open("world.bin").use { it.readBytes() }).order(ByteOrder.LITTLE_ENDIAN)
            val list = ArrayList<Shape>()
            while (b.hasRemaining()) {
                val type = b.get().toInt()
                val n = b.int
                val pts = FloatArray(2 * n)
                for (i in 0 until n) {
                    pts[2 * i] = b.short / 100f
                    pts[2 * i + 1] = b.short / 100f
                }
                list += Shape(type, pts)
            }
            list
        }.also { shapes = it }
    }
}

/**
 * Plan du quartier : rues, bâtiments et eau autour d'un point, téléchargés une fois
 * depuis OpenStreetMap (service Overpass, données ODbL) puis gardés dans le téléphone.
 */
class Plan(val lat: Double, val lng: Double, val time: Long, val shapes: List<Shape>)

object LocalPlan {
    const val ROAD_MAJOR = 0
    const val ROAD_MINOR = 1
    const val PATH = 2
    const val BUILDING = 3
    const val WATER = 4
    const val RIVER = 5
    const val GREEN = 6
    const val RAIL = 7
    const val MOSQUE = 8

    private const val MAGIC = 0x4D515031 // « MQP1 » : version du fichier

    private const val ROADS_RADIUS = 1200
    private const val BUILDINGS_RADIUS = 1000
    private val servers = listOf("https://overpass-api.de/api/interpreter")

    private fun file(ctx: Context) = File(ctx.filesDir, "plan.bin")

    fun delete(ctx: Context) { file(ctx).delete() }

    fun load(ctx: Context): Plan? = runCatching {
        DataInputStream(file(ctx).inputStream().buffered()).use { d ->
            if (d.readInt() != MAGIC) return null // ancien format : à retélécharger
            val lat = d.readDouble(); val lng = d.readDouble(); val time = d.readLong()
            val count = d.readInt()
            val list = ArrayList<Shape>(count)
            repeat(count) {
                val type = d.readByte().toInt()
                val n = d.readInt()
                val pts = FloatArray(n) { d.readFloat() }
                val name = d.readUTF().ifEmpty { null }
                list += Shape(type, pts, name)
            }
            Plan(lat, lng, time, list)
        }
    }.getOrNull()

    private fun save(ctx: Context, p: Plan) {
        val tmp = File(ctx.filesDir, "plan.tmp")
        DataOutputStream(tmp.outputStream().buffered()).use { d ->
            d.writeInt(MAGIC)
            d.writeDouble(p.lat); d.writeDouble(p.lng); d.writeLong(p.time)
            d.writeInt(p.shapes.size)
            for (s in p.shapes) {
                d.writeByte(s.type); d.writeInt(s.pts.size)
                for (v in s.pts) d.writeFloat(v)
                d.writeUTF(s.name?.take(200) ?: "")
            }
        }
        tmp.renameTo(file(ctx))
    }

    private fun classify(tags: Map<String, String>): Int? {
        val hw = tags["highway"] ?: ""
        return when {
            "building" in tags -> BUILDING
            tags["railway"] == "rail" -> RAIL
            tags["leisure"] in setOf("park", "garden", "pitch", "playground") ||
                tags["landuse"] in setOf("forest", "grass", "meadow", "recreation_ground", "cemetery", "village_green") ||
                tags["natural"] == "wood" -> GREEN
            tags["natural"] == "water" -> WATER
            tags["waterway"].let { it == "river" || it == "canal" } -> RIVER
            hw.removeSuffix("_link") in setOf("motorway", "trunk", "primary", "secondary", "tertiary") -> ROAD_MAJOR
            hw in setOf("unclassified", "residential", "living_street", "service", "pedestrian", "road") -> ROAD_MINOR
            hw in setOf("footway", "path", "cycleway", "track", "steps", "bridleway") -> PATH
            else -> null
        }
    }

    private fun readWay(r: android.util.JsonReader): Shape? {
        var type = ""
        val tags = HashMap<String, String>()
        val pts = ArrayList<Float>()
        var nLat = Double.NaN; var nLon = Double.NaN
        r.beginObject()
        while (r.hasNext()) {
            when (r.nextName()) {
                "type" -> type = r.nextString()
                "lat" -> nLat = r.nextDouble()
                "lon" -> nLon = r.nextDouble()
                "tags" -> { r.beginObject(); while (r.hasNext()) { val k = r.nextName(); tags[k] = r.nextString() }; r.endObject() }
                "geometry" -> {
                    r.beginArray()
                    while (r.hasNext()) {
                        var lat = 0.0; var lon = 0.0
                        r.beginObject()
                        while (r.hasNext()) when (r.nextName()) { "lat" -> lat = r.nextDouble(); "lon" -> lon = r.nextDouble(); else -> r.skipValue() }
                        r.endObject()
                        pts += lon.toFloat(); pts += lat.toFloat()
                    }
                    r.endArray()
                }
                else -> r.skipValue()
            }
        }
        r.endObject()
        val t = classify(tags) ?: return null
        val name = tags["name"] ?: tags["ref"] // une route sans nom garde son numéro (D2…)
        if (type == "node") return if (t == MOSQUE && !nLat.isNaN()) Shape(t, floatArrayOf(nLon.toFloat(), nLat.toFloat()), name) else null
        if (type != "way" || pts.size < 4) return null
        if (t == MOSQUE) { // une mosquée dessinée en contour : on garde son centre
            var x = 0f; var y = 0f; val k = pts.size / 2
            for (i in 0 until k) { x += pts[2 * i]; y += pts[2 * i + 1] }
            return Shape(t, floatArrayOf(x / k, y / k), name)
        }
        return Shape(t, pts.toFloatArray(), name?.takeIf { t == ROAD_MAJOR || t == ROAD_MINOR || t == RIVER })
    }

    /**
     * Télécharge (réseau, à appeler hors du fil principal) et enregistre le plan autour du point.
     * alive : faux quand l'écran est quitté, on abandonne alors au plus vite.
     */
    fun download(ctx: Context, lat: Double, lng: Double, alive: () -> Boolean = { true }): Plan {
        fun check() { if (!alive()) throw java.util.concurrent.CancellationException("abandon") }
        val around = { r: Int -> "(around:$r,$lat,$lng)" }
        val query = """
            [out:json][timeout:60][maxsize:60000000];
            (
              way["highway"]${around(ROADS_RADIUS)};
              way["building"]${around(BUILDINGS_RADIUS)};
              way["natural"="water"]${around(ROADS_RADIUS)};
              way["waterway"~"^(river|canal)$"]${around(ROADS_RADIUS * 2)};
              way["leisure"~"^(park|garden|pitch|playground)$"]${around(ROADS_RADIUS)};
              way["landuse"~"^(forest|grass|meadow|recreation_ground|cemetery|village_green)$"]${around(ROADS_RADIUS)};
              way["natural"="wood"]${around(ROADS_RADIUS)};
              way["railway"="rail"]${around(ROADS_RADIUS * 2)};
            );
            out geom qt;
        """.trimIndent()
        val version = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?"
        var last: Exception? = null
        // le serveur public est souvent saturé (429, 502, 503, 504) : on réessaie en espaçant
        val attempts = servers.flatMap { s -> List(4) { s } }
        for ((n, server) in attempts.withIndex()) {
            if (n > 0) repeat((listOf(0L, 4_000L, 10_000L, 20_000L)[n % 4] / 500).toInt()) { check(); Thread.sleep(500) }
            check()
            var c: HttpURLConnection? = null
            try {
                c = URL(server).openConnection() as HttpURLConnection
                c.requestMethod = "POST"
                c.doOutput = true
                c.connectTimeout = 20_000
                c.readTimeout = 120_000
                c.setRequestProperty("User-Agent", "Mawquti/$version (Android; carte de la qibla)")
                c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                c.outputStream.use { it.write(("data=" + URLEncoder.encode(query, "UTF-8")).toByteArray()) }
                val code = c.responseCode
                if (code in setOf(429, 502, 503, 504)) throw java.io.IOException("serveur occupé ($code)")
                if (code != 200) throw Exception("HTTP $code")
                if (c.contentType?.contains("json") != true) throw Exception("réponse non JSON : ${c.contentType}")
                // lecture au fil de l'eau : la réponse peut dépasser 10 Mo
                val shapes = ArrayList<Shape>()
                android.util.JsonReader(c.inputStream.bufferedReader()).use { r ->
                    r.beginObject()
                    while (r.hasNext()) {
                        if (r.nextName() != "elements") { r.skipValue(); continue }
                        r.beginArray()
                        var k = 0
                        while (r.hasNext()) { if (++k % 2000 == 0) check(); readWay(r)?.let { shapes += it } }
                        r.endArray()
                    }
                    r.endObject()
                }
                // bâtiments et eau d'abord, routes par-dessus
                shapes.sortBy { when (it.type) { GREEN -> 0; WATER -> 1; RIVER -> 2; BUILDING -> 3; RAIL -> 4; PATH -> 5; ROAD_MINOR -> 6; ROAD_MAJOR -> 7; else -> 8 } }
                return Plan(lat, lng, System.currentTimeMillis(), shapes).also { save(ctx, it) }
            } catch (e: java.util.concurrent.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("Mawquti", "plan : échec sur $server", e)
                last = e
            } finally {
                c?.disconnect()
            }
        }
        throw last ?: Exception("échec")
    }
}
