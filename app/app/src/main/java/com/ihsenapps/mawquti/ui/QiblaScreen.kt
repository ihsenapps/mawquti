package com.ihsenapps.mawquti.ui

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.ihsenapps.mawquti.R
import com.ihsenapps.mawquti.data.Geo
import kotlinx.coroutines.launch
import com.ihsenapps.mawquti.calc.Coordinates
import com.ihsenapps.mawquti.calc.qibla
import com.ihsenapps.mawquti.data.AppSettings
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Distance à la Kaaba (km), formule de haversine. */
fun distanceToKaaba(c: Coordinates): Double {
    val r = 6371.0
    val la1 = Math.toRadians(c.latitude); val la2 = Math.toRadians(21.4225241)
    val dLa = la2 - la1; val dLo = Math.toRadians(39.8261818 - c.longitude)
    val a = sin(dLa / 2) * sin(dLa / 2) + cos(la1) * cos(la2) * sin(dLo / 2) * sin(dLo / 2)
    return 2 * r * asin(sqrt(a))
}

/** « 2 345 » : distance arrondie, avec séparateur de milliers de la langue. */
fun kmText(km: Double): String = java.text.NumberFormat.getIntegerInstance().format(km.roundToInt())

/** Cap du téléphone (degrés depuis le nord vrai), lu par le capteur de rotation. */
@Composable
private fun rememberHeading(c: Coordinates?): Pair<Float?, Int> {
    val ctx = LocalContext.current
    var heading by remember { mutableStateOf<Float?>(null) }
    var accuracy by remember { mutableStateOf(SensorManager.SENSOR_STATUS_UNRELIABLE) }
    // capteur coupé dès que l'appli n'est plus visible
    val started = rememberStarted()
    DisposableEffect(c, started) {
        if (!started) return@DisposableEffect onDispose { }
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        // déclinaison magnétique : différence entre le nord magnétique et le nord vrai
        val decl = c?.let {
            GeomagneticField(it.latitude.toFloat(), it.longitude.toFloat(), 0f, System.currentTimeMillis()).declination
        } ?: 0f
        val rot = FloatArray(9)
        val ori = FloatArray(3)
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rot, e.values)
                SensorManager.getOrientation(rot, ori)
                val az = (Math.toDegrees(ori[0].toDouble()).toFloat() + decl + 360f) % 360f
                // lissage léger pour éviter que l'aiguille tremble
                val h = heading
                heading = if (h == null) az else {
                    var d = az - h
                    if (d > 180) d -= 360 else if (d < -180) d += 360
                    (h + d * 0.15f + 360f) % 360f
                }
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) { accuracy = a }
        }
        if (sensor != null) sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(l) }
    }
    return heading to accuracy
}

@Composable
fun QiblaScreen(settings: AppSettings, onSettings: (AppSettings) -> Unit, locate: Locate) {
    val pal = LocalPalette.current
    val ctx = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val c = settings.calc.let { if (it.latitude != null && it.longitude != null) Coordinates(it.latitude, it.longitude) else null }
    if (c == null) {
        Column(Modifier.fillMaxSize().padding(30.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.set_place_first), style = q(18f, FontWeight.Bold), color = pal.onSky, textAlign = TextAlign.Center)
        }
        return
    }
    val dir = qibla(c)
    val (heading, accuracy) = rememberHeading(c)
    // angle de l'aiguille de la Qibla à l'écran
    var last by remember { mutableFloatStateOf(0f) }
    val target = heading?.let { (dir.toFloat() - it + 360f) % 360f } ?: dir.toFloat()
    // on tourne par le plus court chemin
    var delta = target - (last % 360f)
    if (delta > 180) delta -= 360 else if (delta < -180) delta += 360
    last += delta
    val needle by animateFloatAsState(last, tween(250), label = "needle")
    val dial by animateFloatAsState(-(heading ?: 0f), tween(250), label = "dial")
    val aligned = heading != null && abs(((target + 540f) % 360f) - 180f) < 4f

    var mapMode by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!isArabicUi()) {
                Text(stringResource(R.string.tab_qibla), style = q(28f, FontWeight.Bold), color = pal.onSky, modifier = Modifier.alignByBaseline())
                Spacer(Modifier.width(10.dp))
            }
            Text("القبلة", style = ar(26f, FontWeight.Bold), color = pal.onSky.copy(alpha = 0.9f), modifier = Modifier.weight(1f).alignByBaseline())
            Segmented(listOf(stringResource(R.string.compass), stringResource(R.string.map)), if (mapMode) 1 else 0, Modifier.width(190.dp)) { mapMode = it == 1 }
        }
        if (mapMode) {
            Text(
                stringResource(R.string.qibla_summary, dir.roundToInt(), cardinalOf(ctx, dir), kmText(distanceToKaaba(c))),
                style = q(14f, FontWeight.Bold), color = pal.onSky, modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 2.dp, bottom = 8.dp),
            )
            QiblaMap(
                c, settings.cityName ?: stringResource(R.string.my_position), dir, locate,
                onUseHere = { lat, lng ->
                    scope.launch {
                        val city = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { Geo.nearest(ctx, lat, lng) }
                        onSettings(settings.withPlace(Place(city?.name ?: ctx.getString(R.string.my_position), lat, lng, city?.country)))
                    }
                },
                modifier = Modifier.weight(1f).padding(bottom = 10.dp),
            )
            return@Column
        }
        Spacer(Modifier.weight(1f))
        Box(Modifier.fillMaxWidth(0.88f).aspectRatio(1f), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2
                val ctr = Offset(size.width / 2, size.height / 2)
                drawCircle(if (aligned) Color(0xFFF6C56B).copy(alpha = 0.25f) else pal.card, r, ctr)
                drawCircle(Color.White.copy(alpha = 0.5f), r, ctr, style = Stroke(1.5f * density))
                // cadran : graduations, tourne avec le téléphone
                rotate(dial, ctr) {
                    for (i in 0 until 72) {
                        val a = Math.toRadians(i * 5.0)
                        val len = if (i % 18 == 0) 0.11f else if (i % 6 == 0) 0.07f else 0.035f
                        val o = Offset(ctr.x + (r * 0.96f) * sin(a).toFloat(), ctr.y - (r * 0.96f) * cos(a).toFloat())
                        val inn = Offset(ctr.x + (r * (0.96f - len)) * sin(a).toFloat(), ctr.y - (r * (0.96f - len)) * cos(a).toFloat())
                        drawLine(Color.White.copy(alpha = if (i % 18 == 0) 0.95f else 0.5f), o, inn, strokeWidth = (if (i % 18 == 0) 3f else 1.5f) * density)
                    }
                    // le nord en rouge
                    val n = Path().apply {
                        moveTo(ctr.x, ctr.y - r * 0.80f); lineTo(ctr.x - r * 0.05f, ctr.y - r * 0.68f); lineTo(ctr.x + r * 0.05f, ctr.y - r * 0.68f); close()
                    }
                    drawPath(n, Color(0xFFE0604F))
                }
                // aiguille de la Qibla avec la Kaaba au bout
                rotate(needle, ctr) {
                    val gold = Color(0xFFF6C56B)
                    drawLine(gold, ctr, Offset(ctr.x, ctr.y - r * 0.58f), strokeWidth = 5f * density, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    drawLine(Color.White.copy(alpha = 0.35f), ctr, Offset(ctr.x, ctr.y + r * 0.30f), strokeWidth = 3f * density, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    val k = r * 0.10f
                    val top = Offset(ctr.x - k, ctr.y - r * 0.58f - 2 * k)
                    drawRect(Color(0xFF1C1C22), top, androidx.compose.ui.geometry.Size(2 * k, 2 * k))
                    drawRect(gold, Offset(top.x, top.y + k * 0.45f), androidx.compose.ui.geometry.Size(2 * k, k * 0.28f))
                }
                drawCircle(Color.White, 6f * density, ctr)
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(String.format("%d° ", dir.roundToInt()) + cardinalOf(ctx, dir), style = q(34f, FontWeight.Bold), color = pal.onSky)
        Text(stringResource(R.string.from_north_dist, kmText(distanceToKaaba(c))), style = q(14f, FontWeight.Medium), color = pal.onSky.copy(alpha = 0.85f))
        if (heading != null) {
            // fiabilité de la boussole (précision annoncée par le capteur)
            val (label, color) = when (accuracy) {
                SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> R.string.rel_good to Color(0xFF5BC27A)
                SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> R.string.rel_medium to Color(0xFFF6C56B)
                SensorManager.SENSOR_STATUS_ACCURACY_LOW -> R.string.rel_low to Color(0xFFF08A5D)
                else -> R.string.rel_unreliable to Color(0xFFE0604F)
            }
            Row(
                Modifier.padding(top = 10.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.14f))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(50)).background(color))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.reliability, stringResource(label)), style = q(14f, FontWeight.Bold), color = pal.onSky)
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            when {
                heading == null -> stringResource(R.string.no_compass, dir.roundToInt())
                aligned -> stringResource(R.string.facing)
                accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW -> stringResource(R.string.calibrate)
                else -> stringResource(R.string.turn_until)
            },
            style = q(15f, FontWeight.Bold), color = if (aligned) Color(0xFFF6C56B) else pal.onSky, textAlign = TextAlign.Center,
        )
        Text(settings.cityName ?: "", style = q(13f, FontWeight.Medium), color = pal.onSky.copy(alpha = 0.7f), modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.weight(1f))
    }
}
