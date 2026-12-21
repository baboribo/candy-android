package dev.ema.musicprototype.ui.components

import kotlin.math.exp
import kotlin.math.roundToInt

/** Single source of truth for settings, persisted JSON, preview and the real renderer.
 * The UI uses percent, milliseconds, frames/second and native shader units as indicated.
 */
enum class AmbientGroup(val key: String) { ALBUM("album"), VIDEO("video"), HALO("halo"), AUDIO("audio"), PERFORMANCE("performance") }
enum class AmbientUnit { SWITCH, PERCENT, NUMBER, PASSES, MS, FPS, PX }
enum class AmbientOption(val group: AmbientGroup, val key: String, val initial: Float,
    val min: Float, val max: Float, val step: Float, val unit: AmbientUnit) {
    ALBUM_ENABLED(AmbientGroup.ALBUM,"enabled",1f,0f,1f,1f,AmbientUnit.SWITCH),
    ALBUM_OPACITY(AmbientGroup.ALBUM,"opacityPercent",75f,0f,100f,1f,AmbientUnit.PERCENT),
    ALBUM_BLUR(AmbientGroup.ALBUM,"blurPasses",8f,0f,40f,1f,AmbientUnit.PASSES),
    ALBUM_WARP(AmbientGroup.ALBUM,"warpIntensity",1f,0f,1f,.05f,AmbientUnit.NUMBER),
    ALBUM_SPEED(AmbientGroup.ALBUM,"animationSpeed",1f,0f,4f,.05f,AmbientUnit.NUMBER),
    ALBUM_SATURATION(AmbientGroup.ALBUM,"saturation",1.5f,0f,3f,.05f,AmbientUnit.NUMBER),
    ALBUM_DITHER(AmbientGroup.ALBUM,"dithering",.008f,0f,.1f,.001f,AmbientUnit.NUMBER),
    ALBUM_SCALE(AmbientGroup.ALBUM,"scale",1f,.7f,2f,.05f,AmbientUnit.NUMBER),
    ALBUM_TINT(AmbientGroup.ALBUM,"darkTintPercent",15f,0f,100f,1f,AmbientUnit.PERCENT),
    ALBUM_BRIGHTNESS(AmbientGroup.ALBUM,"brightnessPercent",100f,0f,100f,1f,AmbientUnit.PERCENT),
    ALBUM_LUMINANCE_LIMIT(AmbientGroup.ALBUM,"maxLuminancePercent",100f,1f,100f,1f,AmbientUnit.PERCENT),
    ALBUM_VIGNETTE(AmbientGroup.ALBUM,"vignettePercent",0f,0f,100f,1f,AmbientUnit.PERCENT),
    ALBUM_PROTECT_TEXT(AmbientGroup.ALBUM,"protectText",0f,0f,1f,1f,AmbientUnit.SWITCH),
    ALBUM_TRANSITION(AmbientGroup.ALBUM,"transitionMs",1000f,0f,2500f,50f,AmbientUnit.MS),

    VIDEO_ENABLED(AmbientGroup.VIDEO,"enabled",1f,0f,1f,1f,AmbientUnit.SWITCH),
    VIDEO_OPACITY(AmbientGroup.VIDEO,"opacityPercent",100f,0f,100f,1f,AmbientUnit.PERCENT),
    VIDEO_BLUR(AmbientGroup.VIDEO,"blurPasses",8f,0f,40f,1f,AmbientUnit.PASSES),
    VIDEO_WARP(AmbientGroup.VIDEO,"warpIntensity",1f,0f,1f,.05f,AmbientUnit.NUMBER),
    VIDEO_SPEED(AmbientGroup.VIDEO,"animationSpeed",1f,0f,4f,.05f,AmbientUnit.NUMBER),
    VIDEO_SATURATION(AmbientGroup.VIDEO,"saturation",1.5f,0f,3f,.05f,AmbientUnit.NUMBER),
    VIDEO_DITHER(AmbientGroup.VIDEO,"dithering",.008f,0f,.1f,.001f,AmbientUnit.NUMBER),
    VIDEO_SCALE(AmbientGroup.VIDEO,"scale",1f,.7f,2f,.05f,AmbientUnit.NUMBER),
    VIDEO_TINT(AmbientGroup.VIDEO,"darkTintPercent",15f,0f,100f,1f,AmbientUnit.PERCENT),
    VIDEO_BRIGHTNESS(AmbientGroup.VIDEO,"brightnessPercent",100f,0f,100f,1f,AmbientUnit.PERCENT),
    VIDEO_LUMINANCE_LIMIT(AmbientGroup.VIDEO,"maxLuminancePercent",100f,1f,100f,1f,AmbientUnit.PERCENT),
    VIDEO_VIGNETTE(AmbientGroup.VIDEO,"vignettePercent",0f,0f,100f,1f,AmbientUnit.PERCENT),
    VIDEO_PROTECT_TEXT(AmbientGroup.VIDEO,"protectText",0f,0f,1f,1f,AmbientUnit.SWITCH),
    VIDEO_RESPONSE(AmbientGroup.VIDEO,"colorResponseMs",250f,0f,1500f,25f,AmbientUnit.MS),

    HALO_ENABLED(AmbientGroup.HALO,"enabled",1f,0f,1f,1f,AmbientUnit.SWITCH),
    HALO_OPACITY(AmbientGroup.HALO,"opacityPercent",95f,0f,100f,1f,AmbientUnit.PERCENT),
    HALO_BLUR(AmbientGroup.HALO,"sigmaPercentOfShortSide",20f,5f,35f,1f,AmbientUnit.PERCENT),
    HALO_SCALE(AmbientGroup.HALO,"sourceScale",1.10f,1f,1.35f,.05f,AmbientUnit.NUMBER),
    HALO_BRIGHTNESS(AmbientGroup.HALO,"brightnessPercent",100f,0f,100f,1f,AmbientUnit.PERCENT),
    HALO_LUMINANCE_LIMIT(AmbientGroup.HALO,"maxLuminancePercent",100f,1f,100f,1f,AmbientUnit.PERCENT),

    ALBUM_BEAT(AmbientGroup.AUDIO,"albumResponsive",1f,0f,1f,1f,AmbientUnit.SWITCH),
    VIDEO_BEAT(AmbientGroup.AUDIO,"videoResponsive",1f,0f,1f,1f,AmbientUnit.SWITCH),
    BEAT_THRESHOLD(AmbientGroup.AUDIO,"threshold",.75f,.1f,1f,.05f,AmbientUnit.NUMBER),
    ALBUM_BEAT_SPEED(AmbientGroup.AUDIO,"albumSpeedMultiplier",4f,1f,8f,.25f,AmbientUnit.NUMBER),
    ALBUM_BEAT_ZOOM(AmbientGroup.AUDIO,"albumZoomPercent",2f,0f,30f,1f,AmbientUnit.PERCENT),
    VIDEO_BEAT_SPEED(AmbientGroup.AUDIO,"videoSpeedMultiplier",4f,1f,8f,.25f,AmbientUnit.NUMBER),
    VIDEO_BEAT_ZOOM(AmbientGroup.AUDIO,"videoZoomPercent",2f,0f,30f,1f,AmbientUnit.PERCENT),
    BEAT_ATTACK(AmbientGroup.AUDIO,"attackMs",80f,0f,500f,10f,AmbientUnit.MS),
    BEAT_RELEASE(AmbientGroup.AUDIO,"releaseMs",300f,50f,1500f,25f,AmbientUnit.MS),

    VIDEO_SAMPLE_WIDTH(AmbientGroup.PERFORMANCE,"videoSampleLongEdge",128f,64f,256f,16f,AmbientUnit.PX),
    VIDEO_FPS(AmbientGroup.PERFORMANCE,"videoSampleFps",12f,1f,24f,1f,AmbientUnit.FPS),
    RENDER_FPS(AmbientGroup.PERFORMANCE,"renderFps",30f,15f,60f,15f,AmbientUnit.FPS);

    fun normalize(value: Float): Float {
        if (!value.isFinite() || value==initial) return initial
        val snapped=min.toDouble()+((value.coerceIn(min,max)-min)/step).roundToInt()*step.toDouble()
        return (kotlin.math.round(snapped*1_000_000.0)/1_000_000.0).toFloat().coerceIn(min,max)
    }
}

data class AmbientStyle(val opacity: Float=.75f,val blurPasses: Int=8,val warp: Float=1f,
    val speed: Float=1f,val saturation: Float=1.5f,val dither: Float=.008f,
    val scale: Float=1f,val tint: Float=.15f,val brightness: Float=1f,val transitionMs: Int=1000,
    val maxLuminance: Float=1f,val vignette: Float=0f,val protectText: Boolean=false) {
    // Protection is an explicit user choice, not a hidden renderer-wide dimmer.
    val roomLimit: Float get() = if(protectText) minOf(maxLuminance,AmbientMetrics.roomLuminance) else maxLuminance
    fun haloLimit(halo: AmbientHalo): Float =
        if(protectText) minOf(halo.maxLuminance,AmbientMetrics.videoHaloLuminance) else halo.maxLuminance
}

data class AmbientHalo(val enabled: Boolean=true,val opacity: Float=.95f,val sigma: Float=.20f,
    val scale: Float=1.10f,val brightness: Float=1f,val maxLuminance: Float=1f)

data class AmbientPreprocess(val blurPasses: Int=8,val tint: Float=.15f,val halo: AmbientHalo=AmbientHalo())

data class AmbientTuning(private val values: Map<AmbientOption,Float> = emptyMap()) {
    operator fun get(option: AmbientOption): Float = values[option] ?: option.initial
    fun on(option: AmbientOption) = get(option)>=.5f
    fun with(option: AmbientOption,value: Float): AmbientTuning {
        val v=option.normalize(value)
        val next=if(v==option.initial) values-option else values+(option to v)
        return if(next==values) this else AmbientTuning(next)
    }
    fun style(video: Boolean): AmbientStyle {
        val k=if(video) listOf(AmbientOption.VIDEO_OPACITY,AmbientOption.VIDEO_BLUR,AmbientOption.VIDEO_WARP,
            AmbientOption.VIDEO_SPEED,AmbientOption.VIDEO_SATURATION,AmbientOption.VIDEO_DITHER,AmbientOption.VIDEO_SCALE,
            AmbientOption.VIDEO_TINT,AmbientOption.VIDEO_BRIGHTNESS,AmbientOption.VIDEO_RESPONSE)
        else listOf(AmbientOption.ALBUM_OPACITY,AmbientOption.ALBUM_BLUR,AmbientOption.ALBUM_WARP,
            AmbientOption.ALBUM_SPEED,AmbientOption.ALBUM_SATURATION,AmbientOption.ALBUM_DITHER,AmbientOption.ALBUM_SCALE,
            AmbientOption.ALBUM_TINT,AmbientOption.ALBUM_BRIGHTNESS,AmbientOption.ALBUM_TRANSITION)
        return AmbientStyle(get(k[0])/100,get(k[1]).roundToInt(),get(k[2]),get(k[3]),get(k[4]),get(k[5]),
            get(k[6]),get(k[7])/100,get(k[8])/100,get(k[9]).roundToInt(),
            maxLuminance=get(if(video) AmbientOption.VIDEO_LUMINANCE_LIMIT else AmbientOption.ALBUM_LUMINANCE_LIMIT)/100,
            vignette=get(if(video) AmbientOption.VIDEO_VIGNETTE else AmbientOption.ALBUM_VIGNETTE)/100,
            protectText=on(if(video) AmbientOption.VIDEO_PROTECT_TEXT else AmbientOption.ALBUM_PROTECT_TEXT))
    }
    fun halo()=AmbientHalo(on(AmbientOption.HALO_ENABLED),get(AmbientOption.HALO_OPACITY)/100,
        get(AmbientOption.HALO_BLUR)/100,get(AmbientOption.HALO_SCALE),get(AmbientOption.HALO_BRIGHTNESS)/100,
        get(AmbientOption.HALO_LUMINANCE_LIMIT)/100)
    fun preprocess(video: Boolean): AmbientPreprocess {
        val s=style(video)
        // Opacity/brightness, caps, protection and vignette are draw uniforms, not texture rebuilds.
        // The halo source scale is also a projection transform, not a blur parameter.
        val h=if(video) halo().let { AmbientHalo(it.enabled,1f,it.sigma,1f,1f) } else AmbientHalo()
        return AmbientPreprocess(s.blurPasses,s.tint,h)
    }
    fun responsive(video: Boolean)=on(if(video) AmbientOption.VIDEO_BEAT else AmbientOption.ALBUM_BEAT)
}

/** Actual audio analysis result; neutral means no valid current output sample. */
data class AmbientBeat(val loud: Boolean=false,val pulse: Float=0f)
data class AmbientMotionFrame(val time: Float,val scale: Float)

/** Integrate time instead of multiplying total elapsed time by speed (which jumps on a beat).
 * Attack/release are time constants in milliseconds, independent of render frame rate.
 */
class AmbientMotionClock {
    private var last: Float?=null
    private var time=0f
    private var speed=1f
    private var zoom=0f

    fun update(clockSeconds: Float,moving: Boolean,video: Boolean,tuning: AmbientTuning,
        style: AmbientStyle,beat: AmbientBeat): AmbientMotionFrame {
        val dt=(last?.let { clockSeconds-it } ?: 0f).coerceIn(0f,.2f)
        last=clockSeconds
        if(!moving) {
            speed=1f; zoom=0f
            return AmbientMotionFrame(time,style.scale)
        }
        val responsive=tuning.responsive(video)
        val pulse=if(responsive) beat.pulse.coerceIn(0f,1f) else 0f
        val loud=responsive&&beat.loud
        val speedOption=if(video) AmbientOption.VIDEO_BEAT_SPEED else AmbientOption.ALBUM_BEAT_SPEED
        val zoomOption=if(video) AmbientOption.VIDEO_BEAT_ZOOM else AmbientOption.ALBUM_BEAT_ZOOM
        val targetSpeed=if(loud) tuning[speedOption] else 1f
        val targetZoom=tuning[zoomOption]/100f*(if(video&&loud) 1f else pulse)
        fun ease(value: Float,target: Float): Float {
            val ms=tuning[if(target>value) AmbientOption.BEAT_ATTACK else AmbientOption.BEAT_RELEASE]
            return if(ms<=0f) target else value+(target-value)*(1f-exp(-dt*1000f/ms))
        }
        speed=ease(speed,targetSpeed); zoom=ease(zoom,targetZoom)
        time+=dt*style.speed*speed
        return AmbientMotionFrame(time,style.scale*(1f+zoom))
    }
}
