package com.ihsenapps.mawquti.ui

import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.ihsenapps.mawquti.R
import com.ihsenapps.mawquti.calc.Coordinates
import com.ihsenapps.mawquti.data.LocalPlan
import com.ihsenapps.mawquti.data.Plan
import com.ihsenapps.mawquti.data.Shape
import com.ihsenapps.mawquti.data.World
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin

private const val R_EARTH = 6371.0
private const val KAABA_LAT = 21.4225
private const val KAABA_LNG = 39.8262

/**
 * Projection azimutale équidistante centrée sur l'utilisateur : les distances et les directions
 * depuis le centre sont justes, donc la route la plus courte vers La Mecque (la qibla) est une droite.
 * Rend (x est, y sud) en km, ou null au-delà de 150° (trop déformé).
 */
private class AzEq(lat0: Double, lng0: Double) {
    private val f0 = Math.toRadians(lat0)
    private val l0 = Math.toRadians(lng0)
    private val sf0 = sin(f0)
    private val cf0 = cos(f0)

    fun project(lat: Double, lng: Double, out: FloatArray): Boolean {
        val f = Math.toRadians(lat)
        val dl = Math.toRadians(lng) - l0
        val sf = sin(f); val cf = cos(f); val cdl = cos(dl)
        val cc = (sf0 * sf + cf0 * cf * cdl).coerceIn(-1.0, 1.0)
        val c = acos(cc)
        if (c > 2.6) return false
        val k = if (c < 1e-9) 1.0 else c / sin(c)
        out[0] = (R_EARTH * k * cf * sin(dl)).toFloat()
        out[1] = (-R_EARTH * k * (cf0 * sf - sf0 * cf * cdl)).toFloat()
        return true
    }
}

private fun pathOf(shapes: List<Shape>, proj: AzEq, close: Boolean): Path {
    val path = Path()
    val o = FloatArray(2)
    for (s in shapes) {
        var pen = false
        var i = 0
        while (i < s.pts.size) {
            if (proj.project(s.pts[i + 1].toDouble(), s.pts[i].toDouble(), o)) {
                if (pen) path.lineTo(o[0], o[1]) else { path.moveTo(o[0], o[1]); pen = true }
            } else pen = false
            i += 2
        }
        if (close && pen) path.close()
    }
    return path
}

/** Les chemins de la carte, en km autour du centre. */
private class MapPaths(
    val land: Path, val lakes: Path, val borders: Path,
    val water: Path, val rivers: Path, val buildings: Path, val paths: Path, val minor: Path, val major: Path,
    val green: Path, val rail: Path,
    val labels: List<Label>, val mosques: List<Pair<Offset, String?>>,
    val kaaba: Offset,
)

/** Nom de rue : points projetés (km), grande route ou non. */
private class Label(val name: String, val pts: FloatArray, val major: Boolean)

private fun projectAll(s: Shape, proj: AzEq): FloatArray? {
    val out = FloatArray(s.pts.size)
    val o = FloatArray(2)
    var i = 0
    while (i < s.pts.size) {
        if (!proj.project(s.pts[i + 1].toDouble(), s.pts[i].toDouble(), o)) return null
        out[i] = o[0]; out[i + 1] = o[1]; i += 2
    }
    return out
}

private class MapColors(
    val sea: Color, val land: Color, val lake: Color, val border: Color, val building: Color,
    val path: Color, val minor: Color, val major: Color, val casing: Color, val label: Color,
    val green: Color = Color(0xFFD5E8C4), val rail: Color = Color(0xFF9C98A8),
)

private fun colors(dark: Boolean) = if (dark) MapColors(
    sea = Color(0xFF0B1030), land = Color(0xFF1A2350), lake = Color(0xFF0F1A45), border = Color(0x55FFFFFF),
    building = Color(0xFF2B3670), path = Color(0x668A9BE0), minor = Color(0xFF5363A8), major = Color(0xFF8193E0),
    casing = Color(0xFF111735), label = Color.White,
) else MapColors(
    sea = Color(0xFFB9D6F0), land = Color(0xFFF4F1E8), lake = Color(0xFFB9D6F0), border = Color(0x77556080),
    building = Color(0xFFDCD5C6), path = Color(0x99A8A090), minor = Color(0xFFFFFFFF), major = Color(0xFFFFE7B0),
    casing = Color(0xFFC6BEAD), label = Color(0xFF24406A),
)

/** Carte de la qibla : monde embarqué + plan du quartier (si téléchargé). */
@Composable
fun QiblaMap(
    home: Coordinates, homeName: String, dirDeg: Double, locate: Locate,
    onUseHere: (lat: Double, lng: Double) -> Unit, modifier: Modifier = Modifier,
) {
    val pal = LocalPalette.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var plan by remember { mutableStateOf<Plan?>(null) }
    var planLoaded by remember { mutableStateOf(false) }
    var phase by remember { androidx.compose.runtime.mutableIntStateOf(0) } // 0 rien, 1 GPS, 2 téléchargement
    var info by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        plan = withContext(Dispatchers.IO) { LocalPlan.load(ctx) }
        planLoaded = true
    }
    // centre : là où le plan a été pris s'il est proche du lieu réglé, sinon le lieu réglé
    val p = plan
    val center = if (p != null && distanceKm(p.lat, p.lng, home.latitude, home.longitude) < 60) Coordinates(p.lat, p.lng) else home
    val usePlan = p != null && center.latitude == p.lat
    val paths by produceState<MapPaths?>(null, center, plan) {
        value = withContext(Dispatchers.Default) {
            val proj = AzEq(center.latitude, center.longitude)
            val world = World.load(ctx)
            val sh = if (usePlan) p!!.shapes else emptyList()
            fun local(t: Int) = sh.filter { it.type == t }
            val k = FloatArray(2).also { proj.project(KAABA_LAT, KAABA_LNG, it) }
            MapPaths(
                land = pathOf(world.filter { it.type == World.LAND }, proj, true),
                lakes = pathOf(world.filter { it.type == World.LAKE }, proj, true),
                borders = pathOf(world.filter { it.type == World.BORDER }, proj, false),
                water = pathOf(local(LocalPlan.WATER), proj, true),
                rivers = pathOf(local(LocalPlan.RIVER), proj, false),
                buildings = pathOf(local(LocalPlan.BUILDING), proj, true),
                paths = pathOf(local(LocalPlan.PATH), proj, false),
                minor = pathOf(local(LocalPlan.ROAD_MINOR), proj, false),
                major = pathOf(local(LocalPlan.ROAD_MAJOR), proj, false),
                green = pathOf(local(LocalPlan.GREEN), proj, true),
                rail = pathOf(local(LocalPlan.RAIL), proj, false),
                labels = sh.filter { it.name != null && it.type != LocalPlan.MOSQUE }
                    .mapNotNull { sp -> projectAll(sp, proj)?.let { Label(sp.name!!, it, sp.type == LocalPlan.ROAD_MAJOR) } },
                mosques = local(LocalPlan.MOSQUE).mapNotNull { sp -> projectAll(sp, proj)?.let { Offset(it[0], it[1]) to sp.name } },
                kaaba = Offset(k[0], k[1]),
            )
        }
    }

    Column(modifier) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(22.dp))
                .border(1.dp, pal.cardBorder, RoundedCornerShape(22.dp)).clipToBounds(),
        ) {
            val density = LocalDensity.current
            val wPx = with(density) { maxWidth.toPx() }
            val hPx = with(density) { maxHeight.toPx() }
            val kaabaKm = remember(paths) { paths?.kaaba?.getDistance() ?: 4000f }
            val near = wPx / 0.9f                                   // ≈ 900 m de large : le quartier, noms lisibles
            val far = minOf(wPx, hPx) * 0.40f / kaabaKm             // La Mecque visible
            var scale by remember(usePlan, kaabaKm, paths != null, wPx, hPx) { mutableFloatStateOf(if (usePlan) near else far) } // px par km
            var origin by remember(usePlan, kaabaKm, paths != null, wPx, hPx) { mutableStateOf(Offset(wPx / 2, hPx / 2)) }        // centre à l'écran
            val col = colors(false) // la carte reste en clair, plus lisible
            val font = remember { runCatching { ctx.resources.getFont(com.ihsenapps.mawquti.R.font.quicksand_bold) }.getOrNull() }
            fun paint(sp: Float, c: Int) = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                typeface = font; textSize = sp * density.density * density.fontScale; color = c
            }
            val labelMajor = remember { paint(12f, 0xFF5A4A2A.toInt()) }
            val labelMinor = remember { paint(11f, 0xFF6A6458.toInt()) }
            val labelMosque = remember { paint(12f, 0xFF1F6B47.toInt()) }
            val labelHalo = remember {
                paint(11f, 0xF2FFFFFF.toInt()).apply { style = android.graphics.Paint.Style.STROKE; strokeWidth = 3.5f * density.density; strokeJoin = android.graphics.Paint.Join.ROUND }
            }
            val px = density.density
            val nice = listOf(0.02f, 0.05f, 0.1f, 0.2f, 0.5f, 1f, 2f, 5f, 10f, 20f, 50f, 100f, 200f, 500f, 1000f, 2000f, 5000f)
            val len = nice.lastOrNull { it * scale <= 110f * px } ?: nice.first()
            val scaleLabel = if (len < 1f) "${(len * 1000).toInt()} m" else "${len.toInt()} km"

            Canvas(
                Modifier.fillMaxSize().background(col.sea).pointerInput(Unit) {
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        val ns = (scale * zoom).coerceIn(minOf(wPx, hPx) / 30000f, wPx / 0.25f)
                        val z = ns / scale
                        origin = centroid - (centroid - origin) * z + pan
                        scale = ns
                    }
                },
            ) {
                val m = paths ?: return@Canvas
                withTransform({ translate(origin.x, origin.y); scale(scale, scale, Offset.Zero) }) {
                    val w = 1f / scale // 1 px en km
                    drawPath(m.land, col.land)
                    drawPath(m.lakes, col.lake)
                    drawPath(m.borders, col.border, style = Stroke(1.2f * px * w))
                    if (scale > 150f) { // le plan n'est lisible qu'en zoomant
                        val meters = scale / 1000f // px par mètre
                        drawPath(m.green, col.green)
                        drawPath(m.water, col.lake)
                        drawPath(m.rivers, col.lake, style = Stroke(maxOf(25f * meters, 3f * px) * w, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawPath(m.buildings, col.building)
                        drawPath(m.rail, col.rail, style = Stroke(maxOf(3f * meters, 1.5f * px) * w))
                        drawPath(m.paths, col.path, style = Stroke(maxOf(2f * meters, 1f * px) * w, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        val minorW = maxOf(7f * meters, 2f * px) * w
                        val majorW = maxOf(12f * meters, 3.5f * px) * w
                        drawPath(m.minor, col.casing, style = Stroke(minorW + 1.5f * px * w, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawPath(m.major, col.casing, style = Stroke(majorW + 1.5f * px * w, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawPath(m.minor, col.minor, style = Stroke(minorW, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawPath(m.major, col.major, style = Stroke(majorW, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                }
                // noms des rues, le long des rues, sans chevauchement
                if (scale > 450f) drawIntoCanvas { cv ->
                    val nc = cv.nativeCanvas
                    val placed = ArrayList<android.graphics.RectF>()
                    val done = HashMap<String, MutableList<Offset>>()
                    for (l in m.labels) {
                        if (!l.major && scale < 900f) continue // petites rues : seulement de près
                        val n = l.pts.size / 2
                        val sx = FloatArray(n) { origin.x + l.pts[2 * it] * scale }
                        val sy = FloatArray(n) { origin.y + l.pts[2 * it + 1] * scale }
                        if (sx.max() < 0 || sx.min() > size.width || sy.max() < 0 || sy.min() > size.height) continue
                        // partie la plus droite du tracé (virages de moins de 25°) : le texte y reste lisible
                        var bestA = 0; var bestB = 0; var bestLen = 0f
                        // la direction ne doit pas s'écarter de plus de 15° de celle du début de la partie (virages progressifs compris)
                        var a0 = 0; var runLen = 0f; var h0 = 0f
                        for (i in 1 until n) {
                            val d = kotlin.math.hypot(sx[i] - sx[i - 1], sy[i] - sy[i - 1])
                            val h = kotlin.math.atan2(sy[i] - sy[i - 1], sx[i] - sx[i - 1])
                            if (i == 1) h0 = h
                            var dh = kotlin.math.abs(h - h0); if (dh > Math.PI) dh = (2 * Math.PI - dh).toFloat()
                            if (dh > 0.26f) { a0 = i - 1; runLen = 0f; h0 = h }
                            runLen += d
                            if (runLen > bestLen) { bestLen = runLen; bestA = a0; bestB = i }
                        }
                        val tp = if (l.major) labelMajor else labelMinor
                        val tw = tp.measureText(l.name)
                        val len = bestLen
                        if (len < tw + 16f * px) continue
                        // milieu de cette partie
                        var acc = 0f; var mid = Offset(sx[bestA], sy[bestA])
                        for (i in bestA + 1..bestB) {
                            val d = kotlin.math.hypot(sx[i] - sx[i - 1], sy[i] - sy[i - 1])
                            if (acc + d >= len / 2) { val t = (len / 2 - acc) / d; mid = Offset(sx[i - 1] + (sx[i] - sx[i - 1]) * t, sy[i - 1] + (sy[i] - sy[i - 1]) * t); break }
                            acc += d
                        }
                        if (mid.x < 0 || mid.x > size.width || mid.y < 0 || mid.y > size.height) continue
                        if (done[l.name]?.any { (it - mid).getDistance() < 260f * px } == true) continue
                        val r = android.graphics.RectF(mid.x - tw / 2, mid.y - tw / 2, mid.x + tw / 2, mid.y + tw / 2)
                        if (placed.any { android.graphics.RectF.intersects(it, r) }) continue
                        placed += r; done.getOrPut(l.name) { ArrayList() } += mid
                        // sens de lecture : de gauche à droite (de bas en haut si la rue est verticale)
                        val dx = sx[bestB] - sx[bestA]; val dy = sy[bestB] - sy[bestA]
                        val rev = if (kotlin.math.abs(dx) > kotlin.math.abs(dy) * 0.25f) dx < 0 else dy > 0
                        val ap = android.graphics.Path()
                        val idx = if (rev) (bestB downTo bestA).toList() else (bestA..bestB).toList()
                        for ((j, i) in idx.withIndex()) if (j == 0) ap.moveTo(sx[i], sy[i]) else ap.lineTo(sx[i], sy[i])
                        val v = tp.textSize * 0.35f
                        nc.drawTextOnPath(l.name, ap, (len - tw) / 2, v, labelHalo.apply { textSize = tp.textSize })
                        nc.drawTextOnPath(l.name, ap, (len - tw) / 2, v, tp)
                    }
                }
                // trait de la qibla : de toi à la Kaaba
                val me = origin
                val k = origin + m.kaaba * scale
                val gold = Color(0xFFF6C56B)
                drawLine(Color(0xAA1A1D3D), me, k, strokeWidth = 7f * px, cap = StrokeCap.Round)
                drawLine(gold, me, k, strokeWidth = 4f * px, cap = StrokeCap.Round)
                // la Kaaba
                val ks = 7f * px
                drawRect(Color(0xFF1C1C22), Offset(k.x - ks, k.y - ks), Size(2 * ks, 2 * ks))
                drawRect(gold, Offset(k.x - ks, k.y - ks * 0.45f), Size(2 * ks, ks * 0.35f))
                // toi
                drawCircle(Color(0xFF3B82F6).copy(alpha = 0.25f), 16f * px, me)
                drawCircle(Color.White, 8f * px, me)
                drawCircle(Color(0xFF3B82F6), 5.5f * px, me)
                // échelle
                val y0 = size.height - 14f * px
                val x0 = 14f * px
                drawLine(col.label, Offset(x0, y0), Offset(x0 + len * scale, y0), strokeWidth = 2.5f * px)
                drawLine(col.label, Offset(x0, y0 - 5f * px), Offset(x0, y0), strokeWidth = 2.5f * px)
                drawLine(col.label, Offset(x0 + len * scale, y0 - 5f * px), Offset(x0 + len * scale, y0), strokeWidth = 2.5f * px)
            }
            // nord, échelle, crédits, boutons
            Text(ctx.resources.getStringArray(R.array.cardinals)[0] + " ↑", style = q(14f, FontWeight.Bold), color = col.label,
                modifier = Modifier.align(Alignment.TopStart).padding(10.dp).clip(RoundedCornerShape(50)).background(col.land.copy(alpha = 0.8f)).padding(horizontal = 8.dp, vertical = 3.dp))
            Text(scaleLabel, style = q(12f, FontWeight.Bold), color = col.label, modifier = Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = 20.dp))
            Text(if (usePlan) stringResource(R.string.osm_credit) else "Natural Earth",
                style = q(10f, FontWeight.Medium), color = col.label.copy(alpha = 0.75f),
                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp))
            Column(Modifier.align(Alignment.TopEnd).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.End) {
                MapChip(stringResource(R.string.my_position)) { scale = near; origin = Offset(wPx / 2, hPx / 2) }
                MapChip(stringResource(R.string.mecca)) {
                    scale = far
                    val k = paths?.kaaba ?: Offset.Zero
                    origin = Offset(wPx / 2, hPx / 2) - k * (far / 2)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        val pp = plan
        // certains systèmes (GrapheneOS…) coupent l'accès réseau par appli : on le détecte
        var netOk by remember { mutableStateOf(true) }
        @Suppress("DEPRECATION") val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
        androidx.compose.runtime.DisposableEffect(owner) {
            // au retour des réglages, on laisse réessayer
            val check = { if (!netOk) { netOk = true; info = null } }
            val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) check() }
            owner.lifecycle.addObserver(obs)
            onDispose { owner.lifecycle.removeObserver(obs) }
        }
        val start = {
            if (!netOk) {
                ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + ctx.packageName)))
            } else if (phase == 0) {
                phase = 1; info = null
                download(locate, ctx, scope, { phase = 2 }, { plan = it; phase = 0 }, { msg, noNet -> info = msg; phase = 0; if (noNet) netOk = false })
            }
        }
        if (planLoaded) Column(Modifier.fillMaxWidth().height(130.dp), verticalArrangement = Arrangement.Center) {
            if (phase != 0) Working(phase)
            else if (pp != null && !usePlan) {
                // plan pris loin du lieu réglé (voyage, ou lieu jamais mis à jour) : on propose de suivre la position
                Text(
                    stringResource(R.string.plan_far, kmText(distanceKm(pp.lat, pp.lng, home.latitude, home.longitude)), homeName),
                    style = q(13f, FontWeight.Medium), color = pal.onSky, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    PillButton(stringResource(R.string.use_my_position), Modifier.weight(1f)) { onUseHere(pp.lat, pp.lng) }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.update), style = q(13f, FontWeight.Bold), color = pal.onSky,
                        modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, pal.onSky.copy(alpha = 0.5f), RoundedCornerShape(50))
                            .clickable(onClick = start).padding(horizontal = 12.dp, vertical = 12.dp),
                    )
                }
            } else if (pp == null) {
                Text(
                    stringResource(R.string.map_hint),
                    style = q(13f, FontWeight.Medium), color = pal.onSky, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                )
                PillButton(stringResource(if (netOk) R.string.download_plan else R.string.open_permissions), onClick = start)
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.plan_of, DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.SHORT).withDecimalStyle(java.time.format.DecimalStyle.ofDefaultLocale()).format(Instant.ofEpochMilli(pp.time).atZone(ZoneId.systemDefault()))),
                        style = q(13f, FontWeight.Medium), color = pal.onSky.copy(alpha = 0.85f), modifier = Modifier.weight(1f),
                    )
                    Text(
                        stringResource(R.string.update), style = q(13f, FontWeight.Bold), color = pal.onSky,
                        modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, pal.onSky.copy(alpha = 0.5f), RoundedCornerShape(50))
                            .clickable(onClick = start).padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
            if (phase == 0) info?.let { Text(it, style = q(13f, FontWeight.Bold), color = pal.onSky, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) }
        }
    }
}

/** Carte animée « en cours » : roue qui tourne, texte qui pulse, temps écoulé. */
@Composable
private fun Working(phase: Int) {
    val pal = LocalPalette.current
    var secs by remember(phase) { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(phase) { while (true) { kotlinx.coroutines.delay(1000); secs++ } }
    val pulse by androidx.compose.animation.core.rememberInfiniteTransition(label = "pulse").animateFloat(
        0.55f, 1f,
        androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween<Float>(700), androidx.compose.animation.core.RepeatMode.Reverse),
        label = "a",
    )
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(androidx.compose.ui.graphics.Brush.horizontalGradient(pal.current.map { it.copy(alpha = 0.35f + 0.5f * pulse) }))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.CircularProgressIndicator(Modifier.size(26.dp), color = pal.currentText, strokeWidth = 3.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            if (phase == 2) Text(stringResource(R.string.position_found), style = q(13f, FontWeight.Bold), color = pal.currentText.copy(alpha = 0.9f))
            Text(
                stringResource(if (phase == 1) R.string.gps_searching else R.string.downloading_plan),
                style = q(15f, FontWeight.Bold), color = pal.currentText,
            )
            Text(
                stringResource(if (phase == 1) R.string.gps_wait_hint else R.string.server_busy_hint),
                style = q(12f, FontWeight.Medium), color = pal.currentText.copy(alpha = 0.85f),
            )
        }
        Text("%d:%02d".format(secs / 60, secs % 60), style = q(15f, FontWeight.Bold), color = pal.currentText)
    }
}

private fun download(
    locate: Locate, ctx: android.content.Context, scope: kotlinx.coroutines.CoroutineScope,
    located: () -> Unit, ok: (Plan) -> Unit, fail: (String, Boolean) -> Unit,
) {
    locate(true) { pos ->
        if (pos == null) { fail(ctx.getString(R.string.gps_failed), false); return@locate }
        located()
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { LocalPlan.download(ctx, pos.first, pos.second) { isActive } } }
            if (!isActive) return@launch
            r.onSuccess(ok).onFailure { e ->
                // nom de serveur introuvable : pas de réseau, ou autorisation « Réseau » coupée (GrapheneOS…)
                if (e is java.net.UnknownHostException || e is SecurityException)
                    fail(ctx.getString(R.string.no_internet), true)
                else fail(ctx.getString(R.string.download_failed), false)
            }
        }
    }
}

@Composable
private fun MapChip(label: String, onClick: () -> Unit) {
    val pal = LocalPalette.current
    Text(
        label, style = q(13f, FontWeight.Bold), color = pal.currentText,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(androidx.compose.ui.graphics.Brush.horizontalGradient(pal.current))
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

private fun distanceKm(a1: Double, o1: Double, a2: Double, o2: Double): Double {
    val f1 = Math.toRadians(a1); val f2 = Math.toRadians(a2)
    val c = sin(f1) * sin(f2) + cos(f1) * cos(f2) * cos(Math.toRadians(o2 - o1))
    return R_EARTH * acos(c.coerceIn(-1.0, 1.0))
}
