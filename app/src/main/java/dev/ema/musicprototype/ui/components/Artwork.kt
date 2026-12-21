package dev.ema.musicprototype.ui.components

import dev.ema.musicprototype.ui.icons.AppIcons
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import dev.ema.musicprototype.domain.Artwork
import dev.ema.musicprototype.domain.ArtworkTheme

/** Fixture palette (the iOS system colors the prototype used). */
fun ArtworkTheme.colors(): List<Color> = when (this) {
    ArtworkTheme.MIDNIGHT -> listOf(Color(0xFF5856D6), Color(0xFF1A1447))
    ArtworkTheme.CORAL -> listOf(Color(0xFFFF9500), Color(0xFFFF2D55))
    ArtworkTheme.AMBER -> listOf(Color(0xFFFFCC00), Color(0xFFFF9500))
    ArtworkTheme.FOREST -> listOf(Color(0xFF00C7BE), Color(0xFF144D3B))
    ArtworkTheme.OCEAN -> listOf(Color(0xFF32ADE6), Color(0xFF007AFF))
    ArtworkTheme.VIOLET -> listOf(Color(0xFFAF52DE), Color(0xFF5856D6))
}

/**
 * The service's image, or the local fixture placeholder. Square unless [modifier] says
 * otherwise (artist banners pass their own aspect ratio).
 */
@Composable
fun ArtworkImage(artwork: Artwork, shape: Shape, modifier: Modifier = Modifier, square: Boolean = true, requestSize: Dp? = null) {
    val base = (if (square) modifier.aspectRatio(1f) else modifier).clip(shape)
    when (artwork) {
        is Artwork.Remote -> {
            val context = LocalContext.current
            val url = requestSize?.let { artwork.sizedFor(with(LocalDensity.current) { it.roundToPx() }) } ?: artwork.url
            // A previously loaded 160px list thumbnail appears immediately while its larger image loads.
            val preview = artwork.sizedFor(160).takeIf { it != url }
            val request = remember(context, url, preview) {
                ImageRequest.Builder(context)
                    .data(url)
                    .memoryCacheKey(url)
                    .apply { if (preview != null) placeholderMemoryCacheKey(preview) }
                    .build()
            }
            AsyncImage(
                model = request, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = base.background(Color.Gray.copy(alpha = 0.2f)),
            )
        }
        is Artwork.Theme -> FixtureArtwork(artwork.theme, base)
    }
}

@Composable
private fun FixtureArtwork(theme: ArtworkTheme, modifier: Modifier) {
    BoxWithConstraints(modifier.background(Brush.linearGradient(theme.colors()))) {
        val edge = minOf(maxWidth, maxHeight)
        Canvas(Modifier.fillMaxSize()) {
            val stroke = size.minDimension * 0.09f
            drawCircle(
                color = Color.White.copy(alpha = 0.22f),
                radius = size.minDimension / 2 - size.minDimension * 0.17f - stroke / 2,
                style = Stroke(width = stroke),
            )
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(AppIcons.AudioLines, null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(edge * 0.3f))
        }
    }
}
