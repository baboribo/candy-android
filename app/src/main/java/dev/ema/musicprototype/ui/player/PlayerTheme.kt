package dev.ema.musicprototype.ui.player

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
import com.materialkolor.hct.Hct
import com.materialkolor.ktx.themeColorOrNull
import dev.ema.musicprototype.domain.Artwork
import dev.ema.musicprototype.ui.components.LocalGraph
import dev.ema.musicprototype.ui.components.colors
import dev.ema.musicprototype.ui.theme.AppColors
import dev.ema.musicprototype.ui.theme.motionColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// The player keeps the app's mono colors. Only its background (and the raised surface
// inside it) picks up a faint tint from the artwork: the seed's hue, chroma at most 12.
// The mini player does not use this; it reads the raised and progress colors.

/** The player's scheme, made once by [ProvidePlayerColors]; null outside it (the app's colors are used). */
private val LocalPlayerColorScheme = compositionLocalOf<ColorScheme?> { null }

/**
 * Makes the player's scheme for [artwork] once, for every player surface under it, so a surface
 * that appears (the full player, the pane) already has the settled colors. The tint eases over
 * 400ms when the song changes; the last song's tint stays while nothing plays.
 */
@Composable
fun ProvidePlayerColors(artwork: Artwork?, content: @Composable () -> Unit) {
    val app = MaterialTheme.colorScheme
    val seed = rememberArtworkSeed(artwork)
    val tinted = LocalGraph.current.settings.artColor.value
    val (surface, raised) = remember(seed, tinted) { artSurfaces(if (tinted) seed else null) }
    val tint by animateColorAsState(surface, motionColor(), label = "artSurface")
    val tintRaised by animateColorAsState(raised, motionColor(), label = "artRaised")
    val scheme = app.copy(surface = tint, surfaceContainerLow = tintRaised, surfaceContainerHigh = tintRaised)
    CompositionLocalProvider(LocalPlayerColorScheme provides scheme, content = content)
}

/**
 * Player background from [seed]. Grey art, a missing seed, or a tint that cannot keep
 * [AppColors.textPrimary] at 4.5:1 falls back to the plain background.
 */
internal fun artSurfaces(seed: Color?): Pair<Color, Color> {
    val plain = AppColors.bgBase to AppColors.bgRaised
    if (seed == null) return plain
    val hct = Hct.fromInt(seed.toArgb())
    if (hct.chroma < 8.0) return plain
    val chroma = minOf(hct.chroma, 12.0)
    var tone = 16.0
    fun at(t: Double) = Color(Hct.from(hct.hue, chroma, t).toInt())
    var surface = at(tone)
    while (contrast(AppColors.textPrimary, surface) < 4.5f && tone > 1.0) {
        tone -= 1.0
        surface = at(tone)
    }
    if (contrast(AppColors.textPrimary, surface) < 4.5f) return plain
    return surface to at(tone + 6.0)
}

private fun contrast(a: Color, b: Color): Float {
    val la = a.luminance() + 0.05f
    val lb = b.luminance() + 0.05f
    return maxOf(la, lb) / minOf(la, lb)
}

/** A player surface's theme: the artwork tint on the app's type, shapes and mono colors. */
@Composable
fun PlayerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LocalPlayerColorScheme.current ?: MaterialTheme.colorScheme,
        shapes = MaterialTheme.shapes,
        typography = MaterialTheme.typography,
        content = content,
    )
}

/** The seed for [artwork]: fixtures carry their colors; service images are sampled once per URL. */
@Composable
private fun rememberArtworkSeed(artwork: Artwork?): Color? {
    val context = LocalContext.current
    var seed by remember { mutableStateOf<Color?>(null) }
    LaunchedEffect(artwork) {
        seed = when (artwork) {
            null -> seed
            is Artwork.Theme -> artwork.theme.colors().first()
            is Artwork.Remote -> ArtworkSeeds.of(context, artwork.url) ?: seed
        }
    }
    return seed
}

/** Seeds by image URL, the most recently used kept. */
private object ArtworkSeeds {
    private const val CAPACITY = 64
    /** A small software bitmap is plenty for picking colors. */
    private const val SAMPLE_SIZE = 128

    private val known = object : LinkedHashMap<String, Color>(CAPACITY, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Color>?) = size > CAPACITY
    }

    suspend fun of(context: Context, url: String): Color? {
        synchronized(known) { known[url] }?.let { return it }
        val request = ImageRequest.Builder(context).data(url).size(Size(SAMPLE_SIZE, SAMPLE_SIZE)).allowHardware(false).build()
        val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult ?: return null
        val color = withContext(Dispatchers.Default) { result.image.toBitmap().asImageBitmap().themeColorOrNull() } ?: return null
        synchronized(known) { known[url] = color }
        return color
    }
}
