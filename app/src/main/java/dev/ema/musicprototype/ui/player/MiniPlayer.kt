@file:OptIn(ExperimentalMaterial3Api::class)

package dev.ema.musicprototype.ui.player

import android.os.Build
import dev.ema.musicprototype.ui.icons.AppIcons
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Size as CoilSize
import coil3.toBitmap
import dev.ema.musicprototype.R
import dev.ema.musicprototype.domain.Artwork
import dev.ema.musicprototype.ui.components.ArtworkImage
import dev.ema.musicprototype.ui.components.AppIconButton
import dev.ema.musicprototype.ui.components.LocalGraph
import dev.ema.musicprototype.ui.components.colors
import dev.ema.musicprototype.ui.components.description
import dev.ema.musicprototype.ui.components.sharedPlayerArt
import dev.ema.musicprototype.ui.theme.AppType
import dev.ema.musicprototype.ui.theme.Radius
import dev.ema.musicprototype.ui.theme.Size as UiSize
import dev.ema.musicprototype.ui.theme.Space
import dev.ema.musicprototype.ui.theme.animationsEnabled
import dev.ema.musicprototype.ui.theme.motionColor
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.material3.Text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/**
 * Floating mini card. Play, pause, and next use the full player's filled glyphs at 24dp.
 */
@Composable
fun MiniPlayerRow(open: () -> Unit, wide: Boolean = false, modifier: Modifier = Modifier) {
    val player = LocalGraph.current.player
    val track = player.currentTrack ?: return
    val motion = animationsEnabled()
    val base by animateColorAsState(
        rememberMiniCardColor(track.artwork),
        if (motion) motionColor() else snap(),
        label = "miniCard",
    )
    val songSlop = with(LocalDensity.current) { Space.xl.toPx() }
    val openDy = with(LocalDensity.current) { 48.dp.toPx() }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val description = stringResource(R.string.open_player, track.title, track.artist)
    val height = if (wide) UiSize.miniPlayer else UiSize.miniCard
    Box(
        modifier
            .height(height)
            .clip(RoundedCornerShape(Radius.l))
            .background(base)
            .pointerInput(open, rtl, songSlop, openDy) {
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown()
                    var totalX = 0f
                    var totalY = 0f
                    var horizontal: Boolean? = null
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            when {
                                horizontal == null -> open()
                                horizontal && abs(totalX) >= songSlop -> {
                                    val toNext = if (rtl) totalX > 0f else totalX < 0f
                                    if (toNext) player.next() else player.previous()
                                }
                                !horizontal && totalY <= -openDy -> open()
                            }
                            break
                        }
                        val delta = change.positionChange()
                        totalX += delta.x
                        totalY += delta.y
                        if (horizontal == null && (abs(totalX) > touchSlop || abs(totalY) > touchSlop)) {
                            horizontal = abs(totalX) >= abs(totalY)
                        }
                        if (horizontal != null) change.consume()
                    }
                }
            }
            .semantics(mergeDescendants = true) {
                contentDescription = description
                onClick { open(); true }
            },
    ) {
        if (motion && Build.VERSION.SDK_INT >= 31) {
            Crossfade(track.id to track.artwork, animationSpec = motionColor(), label = "miniBlur") { (_, artwork) ->
                Box(Modifier.fillMaxSize().graphicsLayer {
                    alpha = MiniCardBlurAlpha
                    renderEffect = BlurEffect(MiniCardBlurRadius, MiniCardBlurRadius, TileMode.Clamp)
                }) {
                    ArtworkImage(artwork, RectangleShape, Modifier.fillMaxSize(), square = false)
                }
            }
        }
        Row(Modifier.fillMaxSize().padding(horizontal = Space.s), verticalAlignment = Alignment.CenterVertically) {
            ArtworkImage(track.artwork, RoundedCornerShape(Radius.s), Modifier.sharedPlayerArt().size(40.dp))
            Spacer(Modifier.width(Space.s))
            AnimatedContent(
                targetState = Showing(track, player.selectedIndex), contentKey = { it.track.id }, label = "miniTitle",
                modifier = Modifier.weight(1f),
                transitionSpec = { if (motion) queueSlide() else EnterTransition.None togetherWith ExitTransition.None },
            ) { shown ->
                Column {
                    Text(shown.track.title, style = AppType.titleS, color = Color.White, maxLines = 1, modifier = Modifier.basicMarquee())
                    Text(shown.track.artist, style = AppType.bodyS, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            AppIconButton(
                if (player.isPlaying) AppIcons.PauseFilled else AppIcons.PlayFilled,
                stringResource(if (player.isPlaying) R.string.pause else R.string.play),
                player::togglePlayPause, tint = Color.White,
            )
            AppIconButton(AppIcons.SkipForwardFilled, stringResource(R.string.next_song), player::next,
                enabled = player.canGoNext, tint = Color.White)
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp).drawBehind {
            drawRect(Color.White.copy(alpha = 0.24f))
            drawRect(Color.White, size = Size(size.width * player.progress, size.height))
        })
    }
}

@Composable
private fun rememberMiniCardColor(artwork: Artwork): Color {
    val context = LocalContext.current
    val immediate = when (artwork) {
        is Artwork.Theme -> {
            val hsl = hslOf(artwork.theme.colors().first())
            miniCardBase(hsl[0], hsl[1], hsl[2])
        }
        is Artwork.Remote -> MiniCardCache.peek(artwork.url)
    }
    var color by remember(artwork) { mutableStateOf(immediate ?: miniCardBase(0f, 0f, 0.2f)) }
    if (artwork is Artwork.Remote && immediate == null) {
        LaunchedEffect(artwork.url) {
            MiniCardCache.of(context, artwork.url)?.let { color = it }
        }
    }
    return color
}

private object MiniCardCache {
    private const val CAPACITY = 32
    private val known = object : LinkedHashMap<String, Color>(CAPACITY, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Color>?) = size > CAPACITY
    }

    fun peek(url: String): Color? = synchronized(known) { known[url] }

    suspend fun of(context: android.content.Context, url: String): Color? {
        peek(url)?.let { return it }
        val request = ImageRequest.Builder(context).data(url).size(CoilSize(128, 128)).allowHardware(false).build()
        val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult ?: return null
        val bitmap = result.image.toBitmap()
        val swatch = withContext(Dispatchers.Default) {
            val palette = Palette.from(bitmap).clearFilters().generate()
            palette.vibrantSwatch ?: palette.lightVibrantSwatch ?: palette.darkVibrantSwatch ?: palette.dominantSwatch
        } ?: return null
        val hsl = swatch.hsl
        val color = miniCardBase(hsl[0], hsl[1], hsl[2])
        synchronized(known) { known[url] = color }
        return color
    }
}
