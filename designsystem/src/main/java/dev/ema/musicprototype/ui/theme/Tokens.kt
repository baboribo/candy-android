package dev.ema.musicprototype.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.provider.Settings
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper

/**
 * The only colors screens may use. See DESIGN.md. No light set: the app is dark
 * even when the system is light.
 */
object AppColors {
    val bgBase = Color(0xFF0E0E10)
    val bgRaised = Color(0xFF18181B)
    /** Raised content over ambient lighting; 60% opacity, not a replacement for opaque raised surfaces. */
    val bgRaisedTranslucent = bgRaised.copy(alpha = .60f)
    val bgOverlay = Color(0xFF222226)
    val lineSubtle = Color(0xFF2A2A2F)
    val lineStrong = Color(0xFF3F3F46)
    val textPrimary = Color(0xFFF4F4F5)
    val textSecondary = Color(0xFFA1A1AA)
    val textTertiary = Color(0xFF8A8A93)
    val accent = Color(0xFFF4F4F5)
    val accentMuted = Color(0xFF3F3F46)
    val statusError = Color(0xFFF87171)
    val statusWarning = Color(0xFFFBBF24)
    val scrim = Color(0x99000000)

    // Full-player overlays are derived from the existing mono tokens, not opaque grey.
    // The moving background remains visible through every low-emphasis element.
    val ambientTextSecondary = textPrimary.copy(alpha = .70f)
    val ambientLyricInactive = textPrimary.copy(alpha = .68f)
    val ambientMuted = accent.copy(alpha = .50f)
    val ambientTrack = ambientMuted
    val ambientTrackDisabled = accent.copy(alpha = .25f)
    val ambientSelection = accent.copy(alpha = .16f)
    val ambientSelectionDisabled = accent.copy(alpha = .08f)
    val ambientRailDisabled = scrim.copy(alpha = .25f)
}

/** Corner radii. Full is a circle (or a pill). */
object Radius {
    val s = 4.dp
    val m = 8.dp
    val l = 12.dp
    val xl = 16.dp
    val full = RoundedCornerShape(50)
}

/** Touch and art sizes from DESIGN.md. */
object Size {
    val touch = 48.dp
    val field = 44.dp
    val searchIcon = 20.dp
    val searchClearIcon = 18.dp
    val navRailWidth = 72.dp
    val navRailItem = 56.dp
    val navBottom = 64.dp
    val navLabelGap = 2.dp
    val icon = 24.dp
    val menuIcon = 22.dp
    val selectionIcon = 20.dp
    val accountAction = 56.dp
    val switchWidth = 40.dp
    val switchHeight = 24.dp
    val switchThumb = 18.dp
    val switchInset = 3.dp
    val mediaSwitchIcon = icon * 0.9f
    val play = 72.dp
    val detailPlay = 56.dp
    val detailPlayIcon = 26.dp
    val transportIcon = 32.dp
    val transportSkipTouch = 56.dp
    val playhead = 4.dp
    val playheadPressed = 8.dp
    val miniCard = 56.dp
    val miniPlayer = 64.dp
    val rowArt = 48.dp
    val row = 64.dp
    val shelfArtCompact = 144.dp
    val shelfArtWide = 168.dp
    val playerArtMax = 480.dp
    val lyricsHeaderArt = 48.dp
    val contentMax = 600.dp
}

object Motion {
    val easing: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    const val pressMs = 100
    const val shortMs = 200
    const val mediumMs = 300
    const val colorMs = 400
    const val lyricsMs = 450
}

private val LocalMotionEnabled=compositionLocalOf<State<Boolean>?> { null }

@Composable
private fun rememberMotionEnabled(): State<Boolean> {
    val resolver=LocalContext.current.contentResolver
    fun read()=Settings.Global.getFloat(resolver,Settings.Global.ANIMATOR_DURATION_SCALE,1f)>0f
    val enabled=remember(resolver) { mutableStateOf(read()) }
    DisposableEffect(resolver) {
        val observer=object: ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { enabled.value=read() }
        }
        resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),false,observer)
        enabled.value=read()
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return enabled
}

/** One live observer for the themed application; isolated previews may observe directly. */
@Composable
internal fun ProvideMotionPreference(content: @Composable ()->Unit) {
    CompositionLocalProvider(LocalMotionEnabled provides rememberMotionEnabled(),content=content)
}

/** False when the system "remove animations" scale is zero, including live changes. */
@Composable
fun animationsEnabled(): Boolean = (LocalMotionEnabled.current ?: rememberMotionEnabled()).value

@Composable
fun <T> motionSpec(durationMs: Int, easing: Easing = Motion.easing): FiniteAnimationSpec<T> =
    if (animationsEnabled()) tween(durationMs, easing = easing) else snap()

@Composable fun <T> motionShort(): FiniteAnimationSpec<T> = motionSpec(Motion.shortMs)
@Composable fun <T> motionMedium(): FiniteAnimationSpec<T> = motionSpec(Motion.mediumMs)
@Composable fun <T> motionColor(): FiniteAnimationSpec<T> = motionSpec(Motion.colorMs, LinearEasing)
@Composable fun <T> motionLyrics(): FiniteAnimationSpec<T> = motionSpec(Motion.lyricsMs)

/** Material shapes, each one of [Radius]. Nothing rounder than [Radius.xl]. */
val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(Radius.s),
    small = RoundedCornerShape(Radius.s),
    medium = RoundedCornerShape(Radius.m),
    large = RoundedCornerShape(Radius.l),
    extraLarge = RoundedCornerShape(Radius.xl),
)

/** One of the nine type tokens. 24sp and up tighten tracking; numbers are tabular. */
fun appStyle(size: TextUnit, line: TextUnit, weight: FontWeight): TextStyle = TextStyle(
    fontFamily = AppFontFamily,
    fontSize = size,
    lineHeight = line,
    fontWeight = weight,
    letterSpacing = if (size.value >= 24f) (-0.2).sp else 0.sp,
    fontFeatureSettings = "tnum",
)

object AppType {
    val display = appStyle(32.sp, 40.sp, FontWeight.Bold)
    val titleL = appStyle(24.sp, 32.sp, FontWeight.Bold)
    val titleM = appStyle(20.sp, 28.sp, FontWeight.SemiBold)
    val titleS = appStyle(16.sp, 22.sp, FontWeight.SemiBold)
    val body = appStyle(15.sp, 22.sp, FontWeight.Normal)
    val bodyS = appStyle(13.sp, 18.sp, FontWeight.Normal)
    val label = appStyle(12.sp, 16.sp, FontWeight.Medium)
    fun lyrics(compact: Boolean) = if (compact) appStyle(26.sp, 34.sp, FontWeight.Bold) else appStyle(32.sp, 42.sp, FontWeight.Bold)
    val lyricsSub = appStyle(15.sp, 22.sp, FontWeight.Medium)
}
