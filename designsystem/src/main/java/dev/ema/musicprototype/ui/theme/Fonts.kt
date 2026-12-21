package dev.ema.musicprototype.ui.theme

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import androidx.compose.ui.text.font.AndroidFont
import androidx.compose.ui.text.font.FontLoadingStrategy
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import dev.ema.musicprototype.designsystem.R
import java.io.File

/**
 * Pretendard for Latin and Hangul, Pretendard JP when the glyph is Japanese,
 * then the system sans for anything either file lacks. Both are variable fonts (OFL).
 */
val AppFontFamily = androidx.compose.ui.text.font.FontFamily(
    AppVariableFont(FontWeight.Normal),
    AppVariableFont(FontWeight.Medium),
    AppVariableFont(FontWeight.SemiBold),
    AppVariableFont(FontWeight.Bold),
)

private class AppVariableFont(weight: FontWeight) : AndroidFont(
    FontLoadingStrategy.Blocking,
    AppFontLoader,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
) {
    override val weight: FontWeight = weight
    override val style: FontStyle = FontStyle.Normal
}

private object AppFontLoader : AndroidFont.TypefaceLoader {
    private val cache = HashMap<Int, Typeface>()

    override fun loadBlocking(context: Context, font: AndroidFont): Typeface {
        val weight = (font as AppVariableFont).weight.weight
        synchronized(cache) {
            cache[weight]?.let { return it }
            val built = family(context, weight)
            cache[weight] = built
            return built
        }
    }

    override suspend fun awaitLoad(context: Context, font: AndroidFont): Typeface = loadBlocking(context, font)

    private fun family(context: Context, weight: Int): Typeface {
        val base = fontFamily(context, R.font.pretendard_variable, "pretendard.ttf", weight)
        val japanese = fontFamily(context, R.font.pretendard_jp_variable, "pretendard-jp.ttf", weight)
        return Typeface.CustomFallbackBuilder(base)
            .addCustomFallback(japanese)
            .setSystemFallback("sans-serif")
            .build()
    }

    /** Copies the resource once. A resource fd is a slice of the apk, which Font.Builder cannot take. */
    private fun fontFamily(context: Context, resId: Int, name: String, weight: Int): FontFamily {
        val file = File(context.cacheDir, name)
        if (!file.exists() || file.length() == 0L) {
            context.resources.openRawResource(resId).use { input -> file.outputStream().use { input.copyTo(it) } }
        }
        val face = Font.Builder(file).setWeight(weight).setFontVariationSettings("'wght' $weight").build()
        return FontFamily.Builder(face).build()
    }
}
