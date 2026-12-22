package com.ihsenapps.mawquti.calc

/* Les méthodes de calcul d'al-azan (src/adhan/calculation_methods.ts), mêmes clés,
 * mêmes paramètres, pour pouvoir importer un export d'al-azan tel quel. */

class Method(val key: String, val label: String, val info: String, val params: () -> CalculationParameters)

private fun p(
    method: String, fajr: Double, isha: Double, ishaInterval: Double = 0.0, maghrib: Double = 0.0,
    adj: Adjustments = Adjustments(), rounding: Rounding = Rounding.Nearest,
) = CalculationParameters(method, fajr, isha, ishaInterval, maghrib, methodAdjustments = adj, rounding = rounding)

private val dhuhr1 = Adjustments(dhuhr = 1.0)

val Methods: List<Method> = listOf(
    Method("Custom", "Personnalisée", "Angles de Fajr et ʿIchā à 0 (à régler soi-même).") { p("Other", 0.0, 0.0) },
    Method("MoonsightingCommittee", "Moonsighting Committee", "Fajr 18°, ʿIchā 18°, avec corrections saisonnières.") {
        p("MoonsightingCommittee", 18.0, 18.0, adj = Adjustments(dhuhr = 5.0, sunset = 3.0, maghrib = 3.0))
    },
    Method("MuslimWorldLeague", "Ligue islamique mondiale", "Fajr 18°, ʿIchā 17°.") { p("MuslimWorldLeague", 18.0, 17.0, adj = dhuhr1) },
    Method("Egyptian", "Autorité égyptienne de géodésie", "Fajr 19,5°, ʿIchā 17,5°.") { p("Egyptian", 19.5, 17.5, adj = dhuhr1) },
    Method("Karachi", "Université des sciences islamiques, Karachi (Pakistan)", "Fajr 18°, ʿIchā 18°.") { p("Karachi", 18.0, 18.0, adj = dhuhr1) },
    Method("UmmAlQura", "Université Umm al-Qura, La Mecque (Arabie saoudite)", "Fajr 18,5°, ʿIchā 90 min après le Maghrib (120 min pendant le Ramadan).") {
        p("UmmAlQura", 18.5, 0.0, 90.0)
    },
    Method("NorthAmerica", "ISNA (Amérique du Nord)", "Fajr 15°, ʿIchā 15°. Peu recommandée.") { p("NorthAmerica", 15.0, 15.0, adj = dhuhr1) },
    Method("Gulf", "Région du Golfe", "Umm al-Qura modifiée : Fajr 19,5°, ʿIchā 90 min.") { p("Other", 19.5, 0.0, 90.0) },
    Method("Dubai", "Région du Golfe (Dubaï)", "Fajr et ʿIchā 18,2°.") {
        p("Dubai", 18.2, 18.2, adj = Adjustments(sunrise = -3.0, dhuhr = 3.0, asr = 3.0, sunset = 3.0, maghrib = 3.0))
    },
    Method("Kuwait", "Koweït", "Fajr 18°, ʿIchā 17,5°.") { p("Kuwait", 18.0, 17.5) },
    Method("Qatar", "Qatar", "Umm al-Qura modifiée : Fajr 18°, ʿIchā 90 min.") { p("Qatar", 18.0, 0.0, 90.0) },
    Method("Singapore", "Singapour", "Fajr 20°, ʿIchā 18°.") { p("Singapore", 20.0, 18.0, adj = dhuhr1, rounding = Rounding.Up) },
    Method("France", "UOIF (France, 12°)", "Fajr 12°, ʿIchā 12°.") { p("Other", 12.0, 12.0) },
    Method("France15", "France, angle 15°", "Fajr 15°, ʿIchā 15°.") { p("Other", 15.0, 15.0) },
    Method("France18", "France, angle 18°", "Fajr 18°, ʿIchā 18°.") { p("Other", 18.0, 18.0) },
    Method("Turkey", "Diyanet (Turquie)", "Fajr 18°, ʿIchā 17°.") {
        p("Turkey", 18.0, 17.0, adj = Adjustments(sunrise = -7.0, dhuhr = 5.0, asr = 4.0, sunset = 7.0, maghrib = 7.0))
    },
    Method("Russia", "Administration spirituelle des musulmans de Russie", "Fajr 16°, ʿIchā 15°.") { p("Other", 16.0, 15.0) },
    Method("Jafari", "Chiite Ithna Ashari, Institut Leva, Qom (Iran)", "Fajr 16°, Maghrib 4°, ʿIchā 14°.") { p("Other", 16.0, 14.0, 0.0, 4.0) },
    Method("Tehran", "Chiite, Institut de géophysique, Université de Téhéran (Iran)", "Fajr 17,7°, Maghrib 4,5°, ʿIchā 14°.") {
        p("Tehran", 17.7, 14.0, 0.0, 4.5)
    },
    Method("Kemenag", "KEMENAG (Indonésie)", "Fajr 20°, ʿIchā 18°.") { p("Other", 20.0, 18.0) },
    Method("Algeria", "Ministère des Affaires religieuses (Algérie)", "Fajr 18°, ʿIchā 17°, Maghrib +3 min.") {
        p("Other", 18.0, 17.0, adj = Adjustments(sunset = 3.0, maghrib = 3.0))
    },
    Method("Brunei", "KHEU (Brunei Darussalam)", "Fajr 20°, ʿIchā 18°.") { p("Other", 20.0, 18.0) },
    Method("Tunisia", "Ministère des Affaires religieuses (Tunisie)", "Fajr 18°, ʿIchā 18°.") { p("Other", 18.0, 18.0) },
)

fun methodByKey(key: String?): Method? = Methods.firstOrNull { it.key == key }
