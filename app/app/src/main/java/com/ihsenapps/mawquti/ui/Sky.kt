package com.ihsenapps.mawquti.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.ihsenapps.mawquti.calc.DayTimes
import com.ihsenapps.mawquti.calc.Prayer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Moment de la journée, pour la couleur du ciel en mode clair. */
enum class Phase(val top: Color, val mid: Color, val bottom: Color) {
    Night(Color(0xFF26346E), Color(0xFF3F4F92), Color(0xFF6E73AE)),
    Dawn(Color(0xFF3D5A9E), Color(0xFFB993B8), Color(0xFFF2C0A0)),
    Morning(Color(0xFF5E98DA), Color(0xFF9EC5EC), Color(0xFFF4D6B6)),
    Day(Color(0xFF4A8BD4), Color(0xFF82B2E5), Color(0xFFC9E0F5)),
    Afternoon(Color(0xFF4F8FD6), Color(0xFF86B5E6), Color(0xFFF2C79A)),
    Sunset(Color(0xFF55699F), Color(0xFFE0937A), Color(0xFFF4AE6C)),
    Dusk(Color(0xFF2E3A78), Color(0xFF6E5E9E), Color(0xFFC98486)),
}

fun phaseAt(now: Long, t: DayTimes?): Phase {
    if (t == null) return Phase.Day
    fun at(p: Prayer) = t[p].toLong()
    val h = 3_600_000L
    return when {
        now < at(Prayer.Fajr) -> Phase.Night
        now < at(Prayer.Sunrise) -> Phase.Dawn
        now < at(Prayer.Sunrise) + h -> Phase.Morning
        now < at(Prayer.Asr) -> Phase.Day
        now < at(Prayer.Maghrib) - 45 * 60_000L -> Phase.Afternoon
        now < at(Prayer.Maghrib) + 20 * 60_000L -> Phase.Sunset
        now < at(Prayer.Isha) -> Phase.Dusk
        else -> Phase.Night
    }
}

@Composable
fun SkyBackground(phase: Phase, dark: Boolean, content: @Composable BoxScope.() -> Unit) {
    val anim = tween<Color>(1500)
    val top by animateColorAsState(phase.top, anim, label = "top")
    val mid by animateColorAsState(phase.mid, anim, label = "mid")
    val bottom by animateColorAsState(phase.bottom, anim, label = "bottom")
    val stars = remember { List(70) { i -> Triple((i * 73 % 360) / 360f, (i * 131 % 520) / 780f, if (i % 3 == 0) 1.4f else 0.8f) } }
    val night = dark || phase == Phase.Night || phase == Phase.Dusk
    val brush = if (dark) {
        Brush.radialGradient(
            0f to Color(0xFF2A3470), 0.45f to Color(0xFF141A3F), 1f to Color(0xFF0A0D24),
            center = Offset(540f, 0f), radius = 2200f,
        )
    } else {
        Brush.verticalGradient(0f to top, 0.42f to mid, 1f to bottom)
    }
    Box(Modifier.fillMaxSize().background(brush)) {
        if (night) {
            Canvas(Modifier.fillMaxSize()) {
                stars.forEachIndexed { i, (x, y, r) ->
                    drawCircle(Color.White.copy(alpha = (0.25f + (i % 5) / 8f) * if (dark) 1f else 0.7f), r * density, Offset(x * size.width, y * size.height))
                }
            }
        }
        content()
    }
}

/** Arc de la course du soleil entre Fajr et ʿIchā, avec un point par prière et l'astre « maintenant ». */
fun DrawScope.sunArc(t: DayTimes, now: Long, dark: Boolean, prayers: List<Prayer>) {
    val w = size.width
    val h = size.height
    val cx = w / 2
    val rx = w * 0.47f
    val ry = h * 0.80f
    val baseY = h * 0.94f
    val start = t[Prayer.Fajr]
    val end = t[Prayer.Isha]
    fun pos(time: Double): Offset {
        val u = ((time - start) / (end - start)).coerceIn(0.0, 1.0)
        val th = PI * (1 - u)
        return Offset(cx + rx * cos(th).toFloat(), baseY - ry * sin(th).toFloat())
    }
    val path = Path().apply { arcTo(Rect(cx - rx, baseY - ry, cx + rx, baseY + ry), 180f, 180f, true) }
    drawPath(
        path, Color.White.copy(alpha = 0.38f),
        style = Stroke(width = 1.5f * density, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3 * density, 5 * density))),
    )
    val inDay = now >= start && now <= end
    // hors du jour : après ʿIchā la lune reste au bout droit de l'arc, avant Fajr au bout gauche (jamais sur le texte)
    val c = pos(now.toDouble())
    for (p in prayers) {
        val v = t[p]
        if (v.isNaN() || v < start || v > end) continue
        val d = pos(v)
        // pas de point sous la lune ou le soleil : il se verrait dans le creux du croissant
        if ((d - c).getDistance() < 14f * density) continue
        drawCircle(Color.White.copy(alpha = 0.9f), 3.2f * density, d)
    }
    if (dark || !inDay) {
        // croissant de lune
        val r = 9f * density
        drawCircle(Color(0xFFF6D58B).copy(alpha = 0.18f), r * 1.7f, c)
        val moon = Path().apply {
            addOval(Rect(c.x - r, c.y - r, c.x + r, c.y + r))
        }
        val bite = Path().apply {
            addOval(Rect(c.x - r * 0.35f, c.y - r * 1.15f, c.x + r * 1.45f, c.y + r * 0.65f))
        }
        drawPath(Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, moon, bite), Color(0xFFF6D58B))
    } else {
        drawCircle(Color(0xFFFFF6D6).copy(alpha = 0.35f), 17f * density, c)
        drawCircle(Color(0xFFFFF3C4), 9.5f * density, c)
    }
}
