package dev.ema.musicprototype.ui.player

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/** Blurred art laid over the mini card. One place to tune after a Fold 8 check. */
internal const val MiniCardBlurAlpha = 0.20f

internal const val MiniCardBlurRadius = 24f

/** Art saturation cap before the card is darkened. */
internal const val MiniCardMaxSaturation = 0.55f

private const val GraySaturation = 0.08f
private const val ContrastMin = 4.5f

/**
 * Card color from an HSL swatch (hue 0–360, saturation and lightness 0–1).
 * Saturation is capped. The color is darkened until white text stays at 4.5:1
 * on the worst case: white art at [MiniCardBlurAlpha] over the base.
 * Near-gray art becomes a neutral dark gray.
 */
internal fun miniCardBase(hue: Float, saturation: Float, lightness: Float): Color {
    if (saturation < GraySaturation) return darkenUntilReadable(0f, 0f, minOf(lightness, 0.22f))
    return darkenUntilReadable(hue, minOf(saturation, MiniCardMaxSaturation), lightness)
}

/** White at [overlayAlpha] composited over [base]. The brightest blur the card can show. */
internal fun worstCaseOverBlur(base: Color, overlayAlpha: Float = MiniCardBlurAlpha): Color {
    val keep = 1f - overlayAlpha
    return Color(
        red = base.red * keep + overlayAlpha,
        green = base.green * keep + overlayAlpha,
        blue = base.blue * keep + overlayAlpha,
    )
}

internal fun contrastRatio(foreground: Color, background: Color): Float {
    val l1 = foreground.luminance() + 0.05f
    val l2 = background.luminance() + 0.05f
    return maxOf(l1, l2) / minOf(l1, l2)
}

private fun darkenUntilReadable(hue: Float, saturation: Float, startLightness: Float): Color {
    var lightness = startLightness.coerceIn(0f, 1f)
    var color = Color.hsl(hue, saturation, lightness)
    while (contrastRatio(Color.White, worstCaseOverBlur(color)) < ContrastMin && lightness > 0.01f) {
        lightness -= 0.01f
        color = Color.hsl(hue, saturation, lightness)
    }
    return color
}

internal fun hslOf(color: Color): FloatArray {
    val r = color.red
    val g = color.green
    val b = color.blue
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val l = (max + min) / 2f
    val d = max - min
    if (d == 0f) return floatArrayOf(0f, 0f, l)
    val s = d / (1f - kotlin.math.abs(2f * l - 1f))
    val hueSector = when (max) {
        r -> (g - b) / d
        g -> (b - r) / d + 2f
        else -> (r - g) / d + 4f
    }
    val h = ((hueSector % 6f) + 6f) % 6f * 60f
    return floatArrayOf(if (h < 0f) h + 360f else h, s.coerceIn(0f, 1f), l)
}
