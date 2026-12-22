package com.ihsenapps.mawquti.data

import android.content.Context
import com.ihsenapps.mawquti.calc.Adjustments
import com.ihsenapps.mawquti.calc.CalcSettings
import com.ihsenapps.mawquti.calc.HighLatitudeRule
import com.ihsenapps.mawquti.calc.Madhab
import com.ihsenapps.mawquti.calc.MidnightMethod
import com.ihsenapps.mawquti.calc.PolarCircleResolution
import com.ihsenapps.mawquti.calc.Prayer
import com.ihsenapps.mawquti.calc.Rounding
import com.ihsenapps.mawquti.calc.Shafaq
import org.json.JSONObject

/** Automatique : clair du Chourouq au Maghrib, sombre sinon. */
enum class ThemeMode { Auto, Light, Dark }

/** Fond du widget : ciel automatique (jour / nuit), toujours sombre, toujours clair. */
enum class WidgetBg { Auto, Dark, Light }

/** Personnalisation du widget d'écran d'accueil. */
data class WidgetStyle(
    val bg: WidgetBg = WidgetBg.Auto,
    /** opacité du fond, 0 (transparent) à 100 */
    val opacity: Int = 100,
    val city: Boolean = true,
    val gregorian: Boolean = true,
    val hijri: Boolean = true,
    val sunrise: Boolean = true,
)

/**
 * Un son : aucun (vibration seule), son de notification du téléphone, adhan intégré,
 * sonnerie du téléphone (`uri`) ou fichier copié dans l'appli (`uri` = chemin). `name` : nom affiché.
 */
enum class SoundKind { None, Default, Builtin, Tone, File }
data class Sound(val kind: SoundKind, val uri: String? = null, val name: String? = null)

/** Volume du téléphone que suit l'adhan. */
enum class AdhanStream { Alarm, Ring, Media }

/** Ce que l'utilisateur veut pour une prière. */
data class PrayerAlarm(val notify: Boolean = false, val sound: Boolean = false)

data class AppSettings(
    val calc: CalcSettings = CalcSettings(),
    val cityName: String? = null,
    /** code pays ISO (FR, DZ…), pour conseiller une méthode */
    val country: String? = null,
    val theme: ThemeMode = ThemeMode.Auto,
    val hidden: Set<Prayer> = setOf(Prayer.Sunset, Prayer.Midnight, Prayer.Tahajjud),
    val alarms: Map<Prayer, PrayerAlarm> = emptyMap(),
    /** volume de l'adhan, 0 à 100 */
    val adhanVolume: Int = 70,
    val notifSound: Sound = Sound(SoundKind.None),
    val adhanSound: Sound = Sound(SoundKind.Builtin),
    val adhanStream: AdhanStream = AdhanStream.Alarm,
    /** langue de l'interface (code ISO) ; null = celle du téléphone */
    val language: String? = null,
    val widget: WidgetStyle = WidgetStyle(),
) {
    fun alarm(p: Prayer) = alarms[p] ?: PrayerAlarm()
}

/** Enregistrement des réglages (un objet JSON dans les SharedPreferences). */
object Prefs {
    private const val FILE = "mawquti"
    private const val KEY = "settings"

    fun load(ctx: Context): AppSettings {
        val s = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null) ?: return AppSettings()
        return runCatching { fromJson(JSONObject(s)) }.getOrDefault(AppSettings())
    }

    fun save(ctx: Context, a: AppSettings) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, toJson(a).toString()).apply()
    }

    private fun JSONObject.optD(k: String): Double? = if (has(k) && !isNull(k)) optDouble(k).takeUnless { it.isNaN() } else null

    fun toJson(a: AppSettings): JSONObject = JSONObject().apply {
        val c = a.calc
        put("lat", c.latitude); put("long", c.longitude); put("method", c.methodKey)
        put("highLat", c.highLatitudeRule?.key); put("madhab", c.madhab.key); put("shafaq", c.shafaq.key)
        put("polar", c.polarResolution.key); put("midnightMethod", c.midnightMethod.key); put("rounding", c.rounding?.key)
        put("fajrAngle", c.fajrAngleOverride); put("ishaAngle", c.ishaAngleOverride)
        put("maghribAngle", c.maghribAngleOverride); put("ishaInterval", c.ishaIntervalOverride)
        val j = c.adjustments
        put("adj", JSONObject().apply {
            put("fajr", j.fajr); put("sunrise", j.sunrise); put("dhuhr", j.dhuhr); put("asr", j.asr)
            put("sunset", j.sunset); put("maghrib", j.maghrib); put("isha", j.isha)
        })
        put("midnightAdj", c.midnightAdjustment); put("hijriAdj", c.hijriDateAdjustment); put("hijriUmm", c.hijriUmmAlQura)
        put("city", a.cityName); put("country", a.country); put("theme", a.theme.name); put("adhanVolume", a.adhanVolume)
        put("language", a.language)
        fun snd(x: Sound) = JSONObject().put("kind", x.kind.name).put("uri", x.uri).put("name", x.name)
        put("notifSound", snd(a.notifSound)); put("adhanSound", snd(a.adhanSound)); put("adhanStream", a.adhanStream.name)
        val w = a.widget
        put("widget", JSONObject().put("bg", w.bg.name).put("opacity", w.opacity).put("city", w.city)
            .put("gregorian", w.gregorian).put("hijri", w.hijri).put("sunrise", w.sunrise))
        put("hidden", a.hidden.joinToString(",") { it.key })
        put("alarms", JSONObject().apply {
            a.alarms.forEach { (p, v) -> put(p.key, JSONObject().put("notify", v.notify).put("sound", v.sound)) }
        })
    }

    fun fromJson(o: JSONObject): AppSettings {
        val adj = o.optJSONObject("adj") ?: JSONObject()
        val calc = CalcSettings(
            latitude = o.optD("lat"), longitude = o.optD("long"), methodKey = o.optString("method").ifEmpty { null },
            highLatitudeRule = HighLatitudeRule.entries.firstOrNull { it.key == o.optString("highLat") },
            madhab = Madhab.entries.firstOrNull { it.key == o.optString("madhab") } ?: Madhab.Shafi,
            shafaq = Shafaq.entries.firstOrNull { it.key == o.optString("shafaq") } ?: Shafaq.General,
            polarResolution = PolarCircleResolution.entries.firstOrNull { it.key == o.optString("polar") } ?: PolarCircleResolution.Unresolved,
            midnightMethod = MidnightMethod.entries.firstOrNull { it.key == o.optString("midnightMethod") } ?: MidnightMethod.SunsetToFajr,
            rounding = Rounding.entries.firstOrNull { it.key == o.optString("rounding") },
            fajrAngleOverride = o.optD("fajrAngle"), ishaAngleOverride = o.optD("ishaAngle"),
            maghribAngleOverride = o.optD("maghribAngle"), ishaIntervalOverride = o.optD("ishaInterval"),
            adjustments = Adjustments(
                fajr = adj.optDouble("fajr", 0.0), sunrise = adj.optDouble("sunrise", 0.0), dhuhr = adj.optDouble("dhuhr", 0.0),
                asr = adj.optDouble("asr", 0.0), sunset = adj.optDouble("sunset", 0.0), maghrib = adj.optDouble("maghrib", 0.0),
                isha = adj.optDouble("isha", 0.0),
            ),
            midnightAdjustment = o.optDouble("midnightAdj", 0.0), hijriDateAdjustment = o.optInt("hijriAdj", 0), hijriUmmAlQura = o.optBoolean("hijriUmm", false),
        )
        val alarmsO = o.optJSONObject("alarms") ?: JSONObject()
        fun snd(k: String, def: Sound) = o.optJSONObject(k)?.let { j ->
            SoundKind.entries.firstOrNull { it.name == j.optString("kind") }?.let {
                Sound(it, j.optString("uri").ifEmpty { null }, j.optString("name").ifEmpty { null })
            }
        } ?: def
        return AppSettings(
            notifSound = snd("notifSound", Sound(SoundKind.None)),
            adhanSound = snd("adhanSound", Sound(SoundKind.Builtin)),
            adhanStream = AdhanStream.entries.firstOrNull { it.name == o.optString("adhanStream") } ?: AdhanStream.Alarm,
            calc = calc,
            cityName = o.optString("city").ifEmpty { null },
            country = o.optString("country").ifEmpty { null },
            theme = ThemeMode.entries.firstOrNull { it.name == o.optString("theme") } ?: ThemeMode.Auto,
            adhanVolume = o.optInt("adhanVolume", 70),
            language = o.optString("language").ifEmpty { null },
            widget = (o.optJSONObject("widget") ?: JSONObject()).let { w ->
                WidgetStyle(
                    bg = WidgetBg.entries.firstOrNull { it.name == w.optString("bg") } ?: WidgetBg.Auto,
                    opacity = w.optInt("opacity", 100).coerceIn(0, 100),
                    city = w.optBoolean("city", true), hijri = w.optBoolean("hijri", true),
                    gregorian = w.optBoolean("gregorian", true), sunrise = w.optBoolean("sunrise", true),
                )
            },
            hidden = o.optString("hidden").split(',').mapNotNull { k -> Prayer.entries.firstOrNull { it.key == k } }.toSet(),
            alarms = Prayer.entries.mapNotNull { p ->
                alarmsO.optJSONObject(p.key)?.let { p to PrayerAlarm(it.optBoolean("notify"), it.optBoolean("sound")) }
            }.toMap(),
        )
    }
}
