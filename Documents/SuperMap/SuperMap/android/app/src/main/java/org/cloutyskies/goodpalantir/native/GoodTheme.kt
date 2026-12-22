package org.cloutyskies.goodpalantir.native

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

@Immutable
data class GoodLook(
    val dark: Boolean,
    val accent: Color,
    val textScale: Float,
)

val LocalGoodLook = compositionLocalOf {
    GoodLook(dark = true, accent = Color(0xFF0A84FF), textScale = 1f)
}

/**
 * The fixed iPhone palette: GoodStyle.swift keeps these hex values instead of
 * Material You dynamic colour. Batman Mode and PPN paint with it; every other
 * screen keeps the Material colours.
 */
@Immutable
data class GoodPalette(
    val bg: Color,
    val panel: Color,
    val card: Color,
    val card2: Color,
    val line: Color,
    val ink: Color,
    val dim: Color,
    val accent: Color,
    val green: Color,
    val red: Color,
    val amber: Color,
    val violet: Color,
)

val LocalGoodPalette = compositionLocalOf<GoodPalette?> { null }

fun goodIosPalette(dark: Boolean, accent: Color): GoodPalette = if (dark) {
    GoodPalette(
        bg = Color(0xFF0D1013), panel = Color(0xFF14181C), card = Color(0xFF1A1F24), card2 = Color(0xFF242B32),
        line = Color(0xFF2E363E), ink = Color(0xFFEDF1F5), dim = Color(0xFF9AA4AE), accent = accent,
        green = Color(0xFF32D74B), red = Color(0xFFFF453A), amber = Color(0xFFFF9F0A), violet = Color(0xFFA78BFA),
    )
} else {
    GoodPalette(
        bg = Color(0xFFF2F2F7), panel = Color(0xFFFFFFFF), card = Color(0xFFFFFFFF), card2 = Color(0xFFF2F2F7),
        line = Color(0xFFD1D1D6), ink = Color(0xFF1C1C1E), dim = Color(0xFF6C6C70), accent = accent,
        green = Color(0xFF34C759), red = Color(0xFFFF3B30), amber = Color(0xFFFF9500), violet = Color(0xFF7C5CFF),
    )
}

/** Paints the screens inside with the fixed iPhone palette (not dynamic colour). */
@Composable
fun GoodIosPalette(dark: Boolean? = null, content: @Composable () -> Unit) {
    val look = LocalGoodLook.current
    val isDark = dark ?: look.dark
    val palette = remember(isDark, look.accent) { goodIosPalette(isDark, look.accent) }
    CompositionLocalProvider(
        LocalGoodPalette provides palette,
        LocalGoodLook provides look.copy(dark = isDark),
        content = content,
    )
}

fun goodHex(value: String?, fallback: Color = Color(0xFF0A84FF)): Color {
    val text = value?.trim()?.removePrefix("#") ?: return fallback
    if (text.length != 6) return fallback
    val parsed = text.toLongOrNull(16) ?: return fallback
    return Color(0xFF000000L.toInt() or parsed.toInt())
}

/**
 * Material 3 / Material You tokens for the native screens.
 *
 * Dynamic color supplies the surface and primary palette on Android 12+;
 * older devices get the branded charcoal/blue Material 3 fallback. A custom
 * accent picked in Good Palantir still overrides the primary colour while the
 * Material You neutral surfaces stay in place.
 */
object GoodStyle {
    val dark: Boolean @Composable get() = LocalGoodLook.current.dark
    val bg: Color @Composable get() = LocalGoodPalette.current?.bg ?: MaterialTheme.colorScheme.background
    val panel: Color @Composable get() = LocalGoodPalette.current?.panel ?: MaterialTheme.colorScheme.surfaceContainer
    val card: Color @Composable get() = LocalGoodPalette.current?.card ?: MaterialTheme.colorScheme.surfaceContainerHigh
    val card2: Color @Composable get() = LocalGoodPalette.current?.card2 ?: MaterialTheme.colorScheme.surfaceContainerHighest
    val line: Color @Composable get() = LocalGoodPalette.current?.line ?: MaterialTheme.colorScheme.outlineVariant
    val ink: Color @Composable get() = LocalGoodPalette.current?.ink ?: MaterialTheme.colorScheme.onBackground
    val dim: Color @Composable get() = LocalGoodPalette.current?.dim ?: MaterialTheme.colorScheme.onSurfaceVariant
    val blue: Color @Composable get() = LocalGoodPalette.current?.accent ?: MaterialTheme.colorScheme.primary
    val blueDeep: Color @Composable get() = (LocalGoodPalette.current?.accent ?: MaterialTheme.colorScheme.primary).copy(alpha = 0.78f)
    val accentSoft: Color @Composable get() = MaterialTheme.colorScheme.primaryContainer
    val onAccent: Color @Composable get() = MaterialTheme.colorScheme.onPrimary
    val green: Color @Composable get() = LocalGoodPalette.current?.green ?: if (dark) Color(0xFF32D74B) else Color(0xFF34C759)
    val red: Color @Composable get() = LocalGoodPalette.current?.red ?: MaterialTheme.colorScheme.error
    val amber: Color @Composable get() = LocalGoodPalette.current?.amber ?: if (dark) Color(0xFFFF9F0A) else Color(0xFFFF9500)
    val violet: Color @Composable get() = LocalGoodPalette.current?.violet ?: MaterialTheme.colorScheme.tertiary
}

@Composable
fun goodSp(size: Float): TextUnit = (size * LocalGoodLook.current.textScale).sp

@Composable
fun goodFs(size: Float): Float = size * LocalGoodLook.current.textScale

@Composable
fun GoodTheme(content: @Composable () -> Unit) {
    val dark = GoodPrefs.theme == "dark"
    val context = LocalContext.current
    val scale = when (GoodPrefs.textSize) {
        "small" -> 0.92f
        "large" -> 1.14f
        else -> 1f
    }
    val dynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val base = if (dark) {
        if (dynamic) {
            dynamicDarkColorScheme(context)
        } else {
            darkColorScheme(
                primary = Color(0xFF0A84FF),
                onPrimary = Color.White,
                background = Color(0xFF0D1013),
                onBackground = Color(0xFFEDF1F5),
                surface = Color(0xFF14181C),
                onSurface = Color(0xFFEDF1F5),
                outline = Color(0xFF2E363E),
            )
        }
    } else {
        if (dynamic) {
            dynamicLightColorScheme(context)
        } else {
            lightColorScheme(
                primary = Color(0xFF0A84FF),
                onPrimary = Color.White,
                background = Color(0xFFF2F2F7),
                onBackground = Color(0xFF1C1C1E),
                surface = Color.White,
                onSurface = Color(0xFF1C1C1E),
                outline = Color(0xFFD1D1D6),
            )
        }
    }
    val customAccent = GoodPrefs.accent != GoodPrefs.DEFAULT_ACCENT
    val scheme = if (customAccent) {
        val accent = goodHex(GoodPrefs.accent)
        base.copy(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = accent.copy(alpha = 0.22f),
            onPrimaryContainer = base.onSurface,
        )
    } else {
        base
    }
    val look = GoodLook(dark = dark, accent = scheme.primary, textScale = scale)
    CompositionLocalProvider(LocalGoodLook provides look) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
