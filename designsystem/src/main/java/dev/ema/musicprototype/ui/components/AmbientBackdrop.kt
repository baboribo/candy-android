package dev.ema.musicprototype.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas as NativeCanvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.util.Log
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.nativeCanvas
import dev.ema.musicprototype.ui.theme.AppColors
import dev.ema.musicprototype.ui.theme.animationsEnabled
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

private data class AmbientBlend(val from: AmbientTexture?,val to: AmbientTexture?,val fraction: Float=1f)

/** Both album and actual video use the full low-resolution source texture. The room can
 *  warp; the bright video projection stays registered to the real picture bounds.
 *  The opaque base is always drawn; only opt-in contrast protection limits light outside the media area. */
@Composable
fun AmbientBackdrop(
    texture: AmbientTexture?,modifier: Modifier=Modifier,mediaBounds: Rect?=null,
    enabled: Boolean=true,video: Boolean=false,animateAlbum: Boolean=true,
    videoHaloBounds: Rect?=null,sourceKey: Any?=null,
    tuning: AmbientTuning=AmbientTuning(),beat: () -> AmbientBeat={AmbientBeat()},
) {
    val motion=animationsEnabled()
    val roomOn=tuning.on(if(video) AmbientOption.VIDEO_ENABLED else AmbientOption.ALBUM_ENABLED)
    val style=remember(tuning,video,roomOn){tuning.style(video).let { if(roomOn) it else it.copy(opacity=0f) }}
    val haloStyle=remember(tuning){tuning.halo()}
    var frames by remember(sourceKey,video,enabled) { mutableStateOf(AmbientBlend(texture,texture)) }
    LaunchedEffect(texture,sourceKey,video,enabled,motion,style.transitionMs) {
        val prior=frames
        val target=prior.to
        if(!enabled||!motion||style.transitionMs==0||texture==null||target==null) {
            frames=AmbientBlend(texture,texture)
            return@LaunchedEffect
        }
        if(texture===target&&prior.fraction>=1f) return@LaunchedEffect
        // A duration change can interrupt a fade without changing its target.
        // Use the displayed mixture and perform texture synthesis off the UI thread.
        val first=prior.from
        val start=when {
            first==null||prior.fraction>=1f -> target
            prior.fraction<=0f||first===target -> first
            else -> withContext(Dispatchers.Default) { first.blendTo(target,prior.fraction) }
        }
        if(start===texture) {
            frames=AmbientBlend(texture,texture)
            return@LaunchedEffect
        }
        frames=AmbientBlend(start,texture,0f)
        animate(0f,1f,animationSpec=tween(style.transitionMs,
            easing=if(video) LinearEasing else androidx.compose.animation.core.Easing { f ->
                (.5-.5*kotlin.math.cos(Math.PI*f)).toFloat()
            })) { value,_ ->
            frames=AmbientBlend(start,texture,value)
        }
        frames=AmbientBlend(texture,texture)
    }
    val held=remember { mutableFloatStateOf(0f) }
    val moving=enabled&&motion&&animateAlbum&&roomOn&&texture!=null
    val phase: State<Float>?=if(moving) {
        val animation=rememberInfiniteTransition(label="ambientWarp")
        val start=remember(animation){held.floatValue}
        val p=animation.animateFloat(start,start+3600f,infiniteRepeatable(tween(3_600_000,easing=LinearEasing),RepeatMode.Restart),label="ambientTime")
        DisposableEffect(animation) { onDispose { held.floatValue=p.value } }
        val fps=tuning[AmbientOption.RENDER_FPS]
        remember(p,fps){derivedStateOf { floor(p.value*fps)/fps }}
    } else null
    val renderer=remember { AmbientCanvasRenderer() }
    val clock=remember { AmbientMotionClock() }
    Canvas(modifier) {
        drawRect(AppColors.bgBase)
        if(!enabled||size.width<=0f||size.height<=0f) return@Canvas
        val drawn=frames
        val to=drawn.to ?: return@Canvas
        val from=drawn.from ?: to
        val frame=clock.update(phase?.value ?: held.floatValue,moving,video,tuning,style,
            if(moving&&tuning.responsive(video)) beat() else AmbientBeat())
        renderer.draw(drawContext.canvas.nativeCanvas,size.width,size.height,from,to,drawn.fraction,
            frame.time,video,mediaBounds,videoHaloBounds,style,haloStyle,frame.scale)
    }
}

/** Software and API 31/32 use the same image/edge equations, never a palette of dots.
 *  Low-res fallback is cached by actual draw inputs and capped at 12fps for the warp. */
private class AmbientCanvasRenderer {
    private var native: AmbientShader?=null
    private var nativeFailed=false
    private val paint=Paint(Paint.FILTER_BITMAP_FLAG)
    private var bitmap: Bitmap?=null
    private data class RasterKey(val w: Int,val h: Int,val aspect: Float,
        val from: AmbientTexture,val to: AmbientTexture,val blend: Float,val time: Float,
        val video: Boolean,val media: Rect?,val halo: Rect?,val style: AmbientStyle,val haloStyle: AmbientHalo,val scale: Float)
    private var last: RasterKey?=null

    fun draw(canvas: NativeCanvas,w: Float,h: Float,from: AmbientTexture,to: AmbientTexture,
        mix: Float,time: Float,video: Boolean,media: Rect?,halo: Rect?,style: AmbientStyle,haloStyle: AmbientHalo,zoom: Float) {
        if(Build.VERSION.SDK_INT>=33&&canvas.isHardwareAccelerated&&!nativeFailed) {
            try {
                val engine=native ?: AmbientShader().also { native=it }
                engine.draw(canvas,w,h,from,to,mix,time,video,media,halo,style,haloStyle,zoom)
                return
            } catch(e: RuntimeException) {
                nativeFailed=true; native=null
                Log.w("CandyAmbient","Native shader unavailable; using texture renderer",e)
            }
        }
        val scale=AmbientMetrics.fallbackSize/max(w,h)
        val rw=(w*scale).roundToInt().coerceAtLeast(2); val rh=(h*scale).roundToInt().coerceAtLeast(2)
        val key=RasterKey(rw,rh,w/h,from,to,mix,floor(time*AmbientMetrics.fallbackFps)/AmbientMetrics.fallbackFps,video,media,halo,style,haloStyle,zoom)
        if(last!=key||bitmap==null) {
            val pixels=IntArray(rw*rh){ i ->
                val x=i%rw; val y=i/rw
                AmbientReference.pixel(from,to,mix,(x+.5f)/rw,(y+.5f)/rh,w/h,key.time,video,media,halo,
                    AmbientReference.grain(x,y,key.time,style.dither),style,haloStyle,zoom).argb()
            }
            bitmap=Bitmap.createBitmap(pixels,rw,rh,Bitmap.Config.ARGB_8888)
            last=key
        }
        canvas.drawBitmap(requireNotNull(bitmap),null,RectF(0f,0f,w,h),paint)
    }
}
