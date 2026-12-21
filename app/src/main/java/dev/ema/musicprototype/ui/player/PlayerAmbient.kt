package dev.ema.musicprototype.ui.player

import android.content.Context
import androidx.compose.animation.EnterExitState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
import dev.ema.musicprototype.domain.Artwork
import dev.ema.musicprototype.playback.PlayerModel
import dev.ema.musicprototype.ui.components.AmbientBackdrop
import dev.ema.musicprototype.ui.components.AmbientOption
import dev.ema.musicprototype.ui.components.AmbientPreprocess
import dev.ema.musicprototype.ui.components.AmbientBeat
import dev.ema.musicprototype.ui.theme.animationsEnabled
import dev.ema.musicprototype.ui.components.AmbientMetrics
import dev.ema.musicprototype.ui.components.AmbientTexture
import dev.ema.musicprototype.ui.components.LocalGraph
import dev.ema.musicprototype.ui.components.LocalPlayerVisibility
import dev.ema.musicprototype.ui.components.colors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A frame can only be published into the media session that requested it. */
internal class PlayerAmbientSession(val entryId: String?, val trackId: String?, val enabled: Boolean,
    val preprocess: AmbientPreprocess=AmbientPreprocess(),val sampleLongEdge: Int=128,
    val sampleIntervalMs: Long=83L) {
    var mediaRect by mutableStateOf<Rect?>(null)
    var videoRect by mutableStateOf<Rect?>(null)
    var glowRect by mutableStateOf<Rect?>(null)
    var videoTexture by mutableStateOf<AmbientTexture?>(null)
        private set

    fun publishVideo(entry: String?, track: String?, texture: AmbientTexture) {
        if (enabled && entry == entryId && track == trackId) videoTexture = texture
    }
}
internal val LocalPlayerAmbient = compositionLocalOf<PlayerAmbientSession?> { null }

internal enum class AmbientBoundsSlot { MEDIA, VIDEO, GLOW }

/** Layout callbacks need not run again when only a shutter or session changes.
 * Replay the last measured rect to the current owner, without a forced relayout. */
internal class AmbientBoundsBinding(private val slot: AmbientBoundsSlot) {
    private var session: PlayerAmbientSession?=null
    private var measured: Rect?=null
    private var active=false

    private fun write(owner: PlayerAmbientSession,rect: Rect?) {
        when(slot) {
            AmbientBoundsSlot.MEDIA -> owner.mediaRect=rect
            AmbientBoundsSlot.VIDEO -> owner.videoRect=rect
            AmbientBoundsSlot.GLOW -> owner.glowRect=rect
        }
    }
    private fun publish() { session?.let { write(it,if(active) measured else null) } }
    fun attach(owner: PlayerAmbientSession?,visible: Boolean) {
        if(session!==owner) session?.let { write(it,null) }
        session=owner
        active=visible
        publish()
    }
    fun measure(rect: Rect?) {
        measured=rect?.takeIf { it.width>0f&&it.height>0f&&it.left.isFinite()&&it.top.isFinite()&&it.right.isFinite()&&it.bottom.isFinite() }
        publish()
    }
    fun detach() { attach(null,false) }
}

@Composable
internal fun Modifier.ambientBounds(session: PlayerAmbientSession?,slot: AmbientBoundsSlot,
    visible: Boolean=true): Modifier {
    val binding=remember(slot) { AmbientBoundsBinding(slot) }
    DisposableEffect(binding) { onDispose { binding.detach() } }
    SideEffect { binding.attach(session,visible) }
    return onGloballyPositioned { binding.measure(it.boundsInRoot()) }
}

@Composable
internal fun ambientPlayerTargetVisible(): Boolean =
    LocalPlayerVisibility.current?.transition?.targetState?.let { it==EnterExitState.Visible } ?: true

@Composable
internal fun PlayerAmbient(player: PlayerModel, content: @Composable () -> Unit) {
    val graph = LocalGraph.current
    val enabled = graph.settings.artColor.value
    val tuning = graph.settings.ambientTuning
    val entry = player.currentItem?.id
    val track = player.currentTrack
    val video = player.playsVideo
    val videoCapture=enabled&&video&&(tuning.on(AmbientOption.VIDEO_ENABLED)||tuning.on(AmbientOption.HALO_ENABLED))
    val videoConfig=tuning.preprocess(true)
    val albumConfig=tuning.preprocess(false)
    val sampleSize=tuning[AmbientOption.VIDEO_SAMPLE_WIDTH].toInt()
    val interval=(1000f/tuning[AmbientOption.VIDEO_FPS]).toLong().coerceAtLeast(41L)
    val session = remember(entry, track?.id, videoCapture,videoConfig,sampleSize,interval) {
        PlayerAmbientSession(entry,track?.id,videoCapture,videoConfig,sampleSize,interval)
    }
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lifecycleState by lifecycle.currentStateFlow.collectAsState()
    val visible = lifecycleState.isAtLeast(Lifecycle.State.STARTED)&&ambientPlayerTargetVisible()
    val artwork = track?.artwork
    val albumEnabled=enabled&&tuning.on(AmbientOption.ALBUM_ENABLED)
    // Keep the previous album texture during a pending album-to-album load, so
    // the real one-second crossfade isn't interrupted by a neutral blank frame.
    // A new video session may use ONLY artwork resolved for its current media.
    var album by remember(albumEnabled) { mutableStateOf<AmbientTexture?>(null) }
    var albumArtwork by remember(albumEnabled) { mutableStateOf<Artwork?>(null) }
    var preparedConfig by remember(albumEnabled) { mutableStateOf<AmbientPreprocess?>(null) }
    LaunchedEffect(artwork, albumEnabled, visible, albumConfig) {
        if (!albumEnabled || artwork == null) {
            album = null
            albumArtwork = null
        } else if (visible && (albumArtwork != artwork || album == null || preparedConfig != albumConfig)) {
            album = ArtworkAmbient.load(context, artwork,albumConfig)
            albumArtwork = artwork
            preparedConfig=albumConfig
        }
    }
    val currentArtwork = if (artwork != null && albumArtwork == artwork) album else null
    val displayAlbum = if (artwork == null) null else album
    var viewport by remember { mutableStateOf<Rect?>(null) }
    fun normalize(rect: Rect?): Rect? = viewport?.let { root ->
        if (rect == null || root.width <= 0f || root.height <= 0f) null else Rect(
            ((rect.left-root.left)/root.width).coerceIn(0f,1f),
            ((rect.top-root.top)/root.height).coerceIn(0f,1f),
            ((rect.right-root.left)/root.width).coerceIn(0f,1f),
            ((rect.bottom-root.top)/root.height).coerceIn(0f,1f),
        ).takeIf { it.width > 0f && it.height > 0f }
    }
    val videoSource = videoCapture && session.videoTexture != null
    val actualVideo = if (videoSource && visible) normalize(session.videoRect) else null
    val bounds = actualVideo ?: normalize(session.mediaRect)
    val haloBounds = if (actualVideo != null) normalize(session.glowRect) else null
    val motion=animationsEnabled()
    val roomOn=if(videoSource) tuning.on(AmbientOption.VIDEO_ENABLED) else albumEnabled
    val engine=graph.engine
    val audioActive=enabled&&visible&&motion&&roomOn&&tuning.responsive(videoSource)
    val threshold=tuning[AmbientOption.BEAT_THRESHOLD]
    DisposableEffect(engine,audioActive,threshold) {
        engine?.setAmbientBeatEnabled(audioActive,threshold)
        onDispose { engine?.setAmbientBeatEnabled(false,threshold) }
    }
    CompositionLocalProvider(LocalPlayerAmbient provides session) {
        Box(Modifier.fillMaxSize().onGloballyPositioned { viewport = it.boundsInRoot() }) {
            val texture=if(videoCapture) session.videoTexture ?: currentArtwork else displayAlbum
            AmbientBackdrop(texture,
                Modifier.fillMaxSize().testTag(if(texture==null) "player-ambient-loading" else "player-ambient-ready"),
                bounds, enabled = enabled&&(videoCapture||albumEnabled),
                video = videoSource, animateAlbum = visible && player.isPlaying && roomOn, videoHaloBounds = haloBounds,
                sourceKey = if (videoCapture) session else null,tuning=tuning,
                beat={engine?.ambientBeat() ?: AmbientBeat()})
            content()
        }
    }
}

private object ArtworkAmbient {
    private data class Key(val url: String,val preprocess: AmbientPreprocess)
    private val known = object : LinkedHashMap<Key, AmbientTexture>(32, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, AmbientTexture>?) = size > 32
    }

    suspend fun load(context: Context, artwork: Artwork,config: AmbientPreprocess): AmbientTexture? {
        if (artwork is Artwork.Theme) {
            val (a,b) = artwork.theme.colors()
            return withContext(Dispatchers.Default) { AmbientTexture.gradient(a,b,config) }
        }
        if (artwork !is Artwork.Remote) return null
        val url = artwork.url
        val key=Key(url,config)
        synchronized(known) { known[key] }?.let { return it }
        return try {
            val n = AmbientMetrics.sampleSize
            val request = ImageRequest.Builder(context).data(url).size(Size(n,n)).allowHardware(false).build()
            val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult ?: return null
            val texture = withContext(Dispatchers.Default) {
                val bitmap = result.image.toBitmap()
                val small = android.graphics.Bitmap.createScaledBitmap(bitmap, n, n, true)
                try {
                    val pixels = IntArray(n*n)
                    small.getPixels(pixels,0,n,0,0,n,n)
                    AmbientTexture.fromArgb(pixels,n,n,config=config)
                } finally { if (small !== bitmap) small.recycle() }
            }
            if (texture != null) synchronized(known) { known[key] = texture }
            texture
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { null }
    }
}
