package com.ihsenapps.mawquti.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.ihsenapps.mawquti.R

val Quicksand = FontFamily(
    Font(R.font.quicksand_light, FontWeight.Light),
    Font(R.font.quicksand_regular, FontWeight.Normal),
    Font(R.font.quicksand_medium, FontWeight.Medium),
    Font(R.font.quicksand_bold, FontWeight.Bold),
)
val Naskh = FontFamily(
    Font(R.font.naskh_regular, FontWeight.Normal),
    Font(R.font.naskh_bold, FontWeight.Bold),
)

/** Couleurs de la maquette A « Ciel ». */
data class Palette(
    val dark: Boolean,
    val onSky: Color,
    val card: Color,
    val cardBorder: Color,
    val cardText: Color,
    val cardTextMuted: Color,
    val current: List<Color>,
    val currentText: Color,
    val nav: Color,
    val navText: Color,
    val accent: Color,
)

val LightPalette = Palette(
    dark = false,
    onSky = Color.White,
    card = Color.White.copy(alpha = 0.62f),
    cardBorder = Color.White.copy(alpha = 0.70f),
    cardText = Color(0xFF24406A),
    cardTextMuted = Color(0xFF24406A).copy(alpha = 0.55f),
    current = listOf(Color(0xFF2F5F9E), Color(0xFF3B6FB0)),
    currentText = Color.White,
    nav = Color.White.copy(alpha = 0.55f),
    navText = Color(0xFF24406A),
    accent = Color(0xFF2F5F9E),
)

val DarkPalette = Palette(
    dark = true,
    onSky = Color.White,
    card = Color(0xFF10153A).copy(alpha = 0.78f),
    cardBorder = Color.White.copy(alpha = 0.10f),
    cardText = Color.White,
    cardTextMuted = Color.White.copy(alpha = 0.5f),
    current = listOf(Color(0xFFF6C56B), Color(0xFFF0A77D)),
    currentText = Color(0xFF1A1D3D),
    nav = Color(0xFF10153A).copy(alpha = 0.78f),
    navText = Color.White,
    accent = Color(0xFFF6C56B),
)

val LocalPalette = staticCompositionLocalOf { LightPalette }

@Composable
fun MawqutiTheme(dark: Boolean, content: @Composable () -> Unit) {
    val p = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) {
        darkColorScheme(primary = p.accent, onPrimary = p.currentText, surface = Color(0xFF141A3F), onSurface = Color.White)
    } else {
        lightColorScheme(primary = p.accent, onPrimary = Color.White, surface = Color(0xFFF4F7FC), onSurface = p.cardText)
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = MaterialTheme.typography.let { t ->
            t.copy(
                bodyLarge = t.bodyLarge.copy(fontFamily = Quicksand),
                bodyMedium = t.bodyMedium.copy(fontFamily = Quicksand),
                labelLarge = t.labelLarge.copy(fontFamily = Quicksand, fontWeight = FontWeight.Bold),
                titleLarge = t.titleLarge.copy(fontFamily = Quicksand, fontWeight = FontWeight.Bold),
                titleMedium = t.titleMedium.copy(fontFamily = Quicksand, fontWeight = FontWeight.Bold),
            )
        },
    ) {
        androidx.compose.runtime.CompositionLocalProvider(LocalPalette provides p, content = content)
    }
}

fun q(size: Float, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Quicksand, fontWeight = weight, fontSize = androidx.compose.ui.unit.TextUnit(size, androidx.compose.ui.unit.TextUnitType.Sp))

fun ar(size: Float, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Naskh, fontWeight = weight, fontSize = androidx.compose.ui.unit.TextUnit(size, androidx.compose.ui.unit.TextUnitType.Sp))

/** Icône à traits (chemins SVG 24×24 de la maquette). */
fun strokeIcon(name: String, vararg paths: String, filled: Boolean = false, mirror: Boolean = false): ImageVector {
    // mirror : retournée dans les langues écrites de droite à gauche
    val b = ImageVector.Builder(name, androidx.compose.ui.unit.Dp(24f), androidx.compose.ui.unit.Dp(24f), 24f, 24f, autoMirror = mirror)
    for (d in paths) {
        val nodes = addPathNodes(d)
        if (filled) b.addPath(nodes, fill = SolidColor(Color.Black))
        else b.addPath(
            nodes, stroke = SolidColor(Color.Black), strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        )
    }
    return b.build()
}

object Icons {
    val Home = strokeIcon("home", "M12 3c-2 2-5 3-5 7v10h10V10c0-4-3-5-5-7z", "M10 20v-4a2 2 0 0 1 4 0v4")
    val Qibla = strokeIcon("qibla", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18z", "M15.5 8.5l-2 5-5 2 2-5z")
    val Calendar = strokeIcon("cal", "M6 5h12a3 3 0 0 1 3 3v10a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3V8a3 3 0 0 1 3-3z", "M8 3v4M16 3v4M3 10h18")
    val Settings = strokeIcon(
        "set", "M12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6z",
        "M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z",
    )
    val Lantern = strokeIcon(
        "lantern", "M12 2.5v2", "M9.5 7h5l-1-2.5h-3z",
        "M9 7c-1.2 2-1.8 4-1.8 6.5S7.8 17.6 9 19h6c1.2-1.4 1.8-3.4 1.8-5.5S16.2 9 15 7z",
        "M8.8 19l-.6 2.2h7.6l-.6-2.2", "M12 10.5c-1.2 1.4-1.6 2.4-1.6 3.3a1.6 1.6 0 0 0 3.2 0c0-.9-.4-1.9-1.6-3.3z",
    )
    val Bell = strokeIcon("bell", "M12 22a2 2 0 0 0 2-2h-4a2 2 0 0 0 2 2zm6-6V11a6 6 0 0 0-5-5.9V4a1 1 0 0 0-2 0v1.1A6 6 0 0 0 6 11v5l-2 2v1h16v-1z", filled = true)
    val Speaker = strokeIcon("speaker", "M4 9h4l5-4v14l-5-4H4z", "M16.5 8.5a5 5 0 0 1 0 7M19 6a8.5 8.5 0 0 1 0 12")
    val Pin = strokeIcon("pin", "M12 2a7 7 0 0 0-7 7c0 5 7 13 7 13s7-8 7-13a7 7 0 0 0-7-7zm0 9.5A2.5 2.5 0 1 1 12 6.5a2.5 2.5 0 0 1 0 5z", filled = true)
    val ChevronLeft = strokeIcon("left", "M15 6l-6 6 6 6", mirror = true)
    val ChevronRight = strokeIcon("right", "M9 6l6 6-6 6", mirror = true)
    val Close = strokeIcon("close", "M6 6l12 12", "M18 6L6 18")
    val Check = strokeIcon("check", "M5 12.5l4.5 4.5L19 7")
    val ListIcon = strokeIcon("list", "M8 7h12", "M8 12h12", "M8 17h12", "M4 7h.01", "M4 12h.01", "M4 17h.01")
}
