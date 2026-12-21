package dev.ema.musicprototype.ui.player

import android.graphics.Bitmap
import android.view.TextureView
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.state.rememberPresentationState
import dev.ema.musicprototype.R
import dev.ema.musicprototype.playback.ExoPlaybackEngine
import dev.ema.musicprototype.playback.PlayerModel
import dev.ema.musicprototype.ui.components.AmbientMetrics
import dev.ema.musicprototype.ui.components.AmbientTexture
import dev.ema.musicprototype.ui.theme.animationsEnabled
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import kotlinx.coroutines.isActive

/** Own the same single TextureView the video is rendered into. The Media3 presentation
 * state still controls the shutter. There is never a second Player, decoder, or surface.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
internal fun VideoPicture(player: PlayerModel, engine: ExoPlaybackEngine, modifier: Modifier = Modifier, artwork: @Composable () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var visible by remember(lifecycle) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    DisposableEffect(lifecycle, player) {
        var shown = false
        fun show(on: Boolean) {
            if (on != shown) player.videoShown(on)
            shown = on
            visible = on
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) show(true)
            if (event == Lifecycle.Event.ON_STOP) show(false)
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            show(false)
        }
    }
    val mediaPlayer = engine.videoPlayer
    val presentation = rememberPresentationState(mediaPlayer, keepContentOnReset = false)
    var texture by remember { mutableStateOf<TextureView?>(null) }
    var size by remember(mediaPlayer) { mutableStateOf(mediaPlayer.videoSize) }
    DisposableEffect(mediaPlayer) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) { size = videoSize }
        }
        mediaPlayer.addListener(listener)
        onDispose { mediaPlayer.removeListener(listener) }
    }
    DisposableEffect(mediaPlayer, texture) {
        val view = texture
        if (view != null && mediaPlayer.isCommandAvailable(Player.COMMAND_SET_VIDEO_SURFACE)) {
            mediaPlayer.setVideoTextureView(view)
        }
        onDispose {
            if (view != null && mediaPlayer.isCommandAvailable(Player.COMMAND_SET_VIDEO_SURFACE)) {
                mediaPlayer.clearVideoTextureView(view)
            }
        }
    }

    val ambient = LocalPlayerAmbient.current
    val motion = animationsEnabled()
    val covered = presentation.coverSurface
    val captureVisible=visible&&ambientPlayerTargetVisible()
    // A retained timestamp avoids copying the same displayed frame repeatedly,
    // including during pause, buffering and media-item changes.
    val reader = remember(texture, ambient,size) { VideoAmbientReader() }
    LaunchedEffect(texture, ambient, captureVisible, covered, motion,size) {
        val view = texture ?: return@LaunchedEffect
        val session = ambient ?: return@LaunchedEffect
        if (!session.enabled || !captureVisible || covered) return@LaunchedEffect
        // Reduced motion retains the first available frame, even after foreground resume.
        if(!motion&&session.videoTexture!=null) return@LaunchedEffect
        val ratio=size.pictureAspect().coerceIn(.1f,10f)
        val longEdge=session.sampleLongEdge
        val w=if(ratio>=1f) longEdge else (longEdge*ratio).roundToInt().coerceAtLeast(8)
        val h=if(ratio>=1f) (longEdge/ratio).roundToInt().coerceAtLeast(8) else longEdge
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(w*h)
        try {
            while (isActive) {
                if (mediaPlayer.currentMediaItem?.mediaId == session.trackId &&
                    player.currentItem?.id == session.entryId && player.currentTrack?.id == session.trackId &&
                    !presentation.coverSurface && view.isAvailable && view.isShown) {
                    val stamp = view.surfaceTexture?.timestamp ?: 0L
                    if (stamp > 0L && stamp != reader.lastTimestamp) {
                        val image = runCatching { view.getBitmap(bitmap) }.getOrNull()
                        if (image != null) {
                            image.getPixels(pixels,0,w,0,0,w,h)
                            // Read back only the existing visible surface; the multi-pass
                            // texture preparation never blocks the UI thread.
                            val frame = withContext(Dispatchers.Default) {
                                AmbientTexture.fromArgb(pixels,w,h,video=true,config=session.preprocess)
                            }
                            ensureActive()
                            if (frame != null && mediaPlayer.currentMediaItem?.mediaId == session.trackId &&
                                player.currentItem?.id == session.entryId && player.currentTrack?.id == session.trackId &&
                                !presentation.coverSurface && view.isAvailable && view.isShown) {
                                reader.lastTimestamp = stamp
                                session.publishVideo(session.entryId, session.trackId, frame)
                                if (!motion) break
                            }
                        }
                    }
                }
                delay(if (player.isPlaying) session.sampleIntervalMs else maxOf(session.sampleIntervalMs,AmbientMetrics.videoIdleSampleMs))
            }
        } finally { bitmap.recycle() }
    }

    // Preserve the fit behavior of the existing ContentFrame inside the rounded
    // 16:9 artwork slot; shutter remains the current artwork until first frame.
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val ratio = size.pictureAspect()
        val w = minOf(maxWidth, maxHeight * ratio)
        AndroidView(factory = { context -> TextureView(context).apply { texture = this } },
            modifier = Modifier.width(w).height(w / ratio)
                .ambientBounds(ambient,AmbientBoundsSlot.VIDEO,captureVisible&&!covered),
            onReset = null, onRelease = { if (texture === it) texture = null },
            update = { if (texture !== it) texture = it })
        if (covered) artwork()
    }
}

private fun VideoSize.pictureAspect(): Float =
    (if(width>0&&height>0) width.toFloat()*pixelWidthHeightRatio/height else 16f/9f)
        .takeIf { it.isFinite()&&it>0f } ?: (16f/9f)

private class VideoAmbientReader(var lastTimestamp: Long = 0L)

@Composable
internal fun videoQualityLabel(player: PlayerModel): String {
    val chosen = player.chosenVideoHeight
    val playing = player.videoHeight
    val value = when {
        chosen != null -> stringResource(R.string.video_quality_height, chosen)
        playing != null -> stringResource(R.string.video_quality_auto_playing, playing)
        else -> stringResource(R.string.video_quality_auto)
    }
    return stringResource(R.string.video_quality_menu, value)
}
