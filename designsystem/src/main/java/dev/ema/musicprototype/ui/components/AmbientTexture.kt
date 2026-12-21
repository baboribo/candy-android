package dev.ema.musicprototype.ui.components

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import dev.ema.musicprototype.ui.theme.AppColors
import kotlin.math.*

/** Texture pipeline derived from @kawarp/core (MIT, Copyright (c) 2026 Better Lyrics).
 *  See third_party/kawarp/LICENSE. No palette quantization: each texel retains its position.
 */
object AmbientMetrics {
    const val sampleSize = 128
    const val haloSize = 192
    const val haloSpan = 4f
    const val videoSampleWidth = 128
    const val videoSampleHeight = 72
    const val videoSampleMs = 83L
    const val videoIdleSampleMs = 250L
    const val blurPasses = 8
    const val edgeBlurPasses = 4
    const val warpIntensity = 1f
    const val animationSpeed = 1f
    const val scale = 1f
    const val saturation = 1.5f
    const val tintIntensity = .15f
    const val dithering = .008f
    const val albumOpacity = .75f
    const val videoOpacity = 1f
    const val albumTransitionMs = 1000
    const val videoTransitionMs = 83
    // Legacy contrast ceilings used ONLY by the opt-in text protection mode.
    const val roomLuminance = .038f
    const val videoHaloLuminance = .23f
    const val videoHaloBlend = .95f
    const val videoHaloSpread = .46f
    const val minimumContrast = 4.5f
    const val gpuFps = 30
    const val fallbackFps = 12
    const val fallbackSize = 128
}

internal data class AmbientRgb(val r: Float, val g: Float, val b: Float) {
    fun mix(to: AmbientRgb, t: Float) = AmbientRgb(r+(to.r-r)*t,g+(to.g-g)*t,b+(to.b-b)*t)
    fun scale(t: Float) = AmbientRgb(r*t,g*t,b*t)
    fun add(t: Float) = AmbientRgb(r+t,g+t,b+t)
    fun clamp() = AmbientRgb(r.coerceIn(0f,1f),g.coerceIn(0f,1f),b.coerceIn(0f,1f))
    fun color() = clamp().let { Color(it.r,it.g,it.b) }
    fun argb(): Int = clamp().let {
        (0xff shl 24) or ((it.r*255).roundToInt() shl 16) or ((it.g*255).roundToInt() shl 8) or (it.b*255).roundToInt()
    }
    companion object {
        fun from(p: Int) = AmbientRgb(((p ushr 16) and 255)/255f,((p ushr 8) and 255)/255f,(p and 255)/255f)
    }
}
private val ambientBase get() = AmbientRgb.from(AppColors.bgBase.toArgb())
private fun smooth(a: Float,b: Float,v: Float): Float {
    val t=((v-a)/(b-a)).coerceIn(0f,1f)
    return t*t*(3f-2f*t)
}
private fun linear(v: Float) = if(v<=.04045f) v/12.92f else ((v+.055f)/1.055f).pow(2.4f)
private fun srgb(v: Float) = if(v<=.0031308f) v*12.92f else 1.055f*v.pow(1f/2.4f)-.055f
private fun AmbientRgb.bounded(maxL: Float): AmbientRgb {
    val c=clamp()
    if(maxL>=1f) return c
    val r=linear(c.r); val g=linear(c.g); val b=linear(c.b)
    val l=.2126f*r+.7152f*g+.0722f*b
    val k=if(l>maxL) maxL/l else 1f
    return AmbientRgb(srgb(r*k),srgb(g*k),srgb(b*k)).clamp()
}
/** Protected-mode contrast reference; not the default rendering path. */
fun ambientSafeColor(source: Color): Color = ambientBase.mix(AmbientRgb(source.red,source.green,source.blue)
    .bounded(AmbientMetrics.roomLuminance),AmbientMetrics.albumOpacity).color()
fun ambientVideoHaloColor(source: Color): Color = AmbientRgb(source.red,source.green,source.blue).bounded(AmbientMetrics.videoHaloLuminance).color()

/** Immutable low-resolution, opaque sRGB textures. The original spatial information survives
 *  all passes. Video has a separate, softer edge projection without the room's warp.
 *  Construction and blur belong on a worker thread for real artwork and video.
 */
class AmbientTexture private constructor(internal val room: IntArray, internal val edge: IntArray) {
    companion object {
        fun fromArgb(pixels: IntArray,width: Int,height: Int,video: Boolean=false,
            config: AmbientPreprocess=AmbientPreprocess()): AmbientTexture? {
            if(width<2||height<2||width.toLong()*height>pixels.size) return null
            if((0 until width*height).none { pixels[it] ushr 24 != 0 }) return null
            val n=AmbientMetrics.sampleSize
            val raw=FloatArray(n*n*3)
            val base=ambientBase
            // Decode/composite once, then resample packed channel arrays; avoid
            // allocating several RGB objects per texel on every video frame.
            val decoded=FloatArray(width*height*3)
            for(i in 0 until width*height) {
                val p=pixels[i]
                val a=(p ushr 24)/255f
                decoded[i*3]=base.r+(((p ushr 16) and 255)/255f-base.r)*a
                decoded[i*3+1]=base.g+(((p ushr 8) and 255)/255f-base.g)*a
                decoded[i*3+2]=base.b+((p and 255)/255f-base.b)*a
            }
            for(y in 0 until n) for(x in 0 until n) {
                val sx=((x+.5f)*width/n-.5f).coerceIn(0f,(width-1).toFloat())
                val sy=((y+.5f)*height/n-.5f).coerceIn(0f,(height-1).toFloat())
                val ix=floor(sx).toInt(); val iy=floor(sy).toInt()
                val jx=min(ix+1,width-1); val jy=min(iy+1,height-1)
                val fx=sx-ix; val fy=sy-iy
                val a=(iy*width+ix)*3; val b=(iy*width+jx)*3
                val c=(jy*width+ix)*3; val d=(jy*width+jx)*3
                val k=(y*n+x)*3
                for(ch in 0..2) {
                    val top=decoded[a+ch]+(decoded[b+ch]-decoded[a+ch])*fx
                    val bottom=decoded[c+ch]+(decoded[d+ch]-decoded[c+ch])*fx
                    raw[k+ch]=top+(bottom-top)*fy
                }
            }
            val tinted=raw.copyOf()
            for(i in tinted.indices step 3) {
                val l=.299f*tinted[i]+.587f*tinted[i+1]+.114f*tinted[i+2]
                val amount=(1f-smooth(0f,.5f,l))*config.tint.coerceIn(0f,1f)
                tinted[i]+=(base.r-tinted[i])*amount
                tinted[i+1]+=(base.g-tinted[i+1])*amount
                tinted[i+2]+=(base.b-tinted[i+2])*amount
            }
            val room=pack(kawase(tinted,n,config.blurPasses.coerceIn(0,40)))
            // Identity marks absent halo data; do not allocate a transparent
            // 192x192 texture for every frame when diffusion is disabled.
            val edge=if(video&&config.halo.enabled)
                blurredHalo(raw,n,width.toFloat()/height,config.halo.sigma) else room
            return AmbientTexture(room,edge)
        }

        /** Fixture art only. Real media never passes through a generated palette. */
        fun gradient(a: Color,b: Color,config: AmbientPreprocess=AmbientPreprocess()): AmbientTexture {
            val n=32
            val first=AmbientRgb(a.red,a.green,a.blue)
            val last=AmbientRgb(b.red,b.green,b.blue)
            return requireNotNull(fromArgb(IntArray(n*n){i->
                first.mix(last,((i%n)+(i/n))/(2f*(n-1))).argb()
            },n,n,config=config))
        }

        /**
         * Put the actual frame on a transparent padded surface, then convolve its RGBA
         * in premultiplied space. Three separable box passes approximate a Gaussian
         * with O(n²) sliding sums; zero padding, NOT clamp, is used outside the picture.
         * The padded surface spans four times the media in each axis, so its tails
         * naturally reach zero even at the largest supported sigma.
         */
        private fun blurredHalo(raw: FloatArray,n: Int,aspect: Float,sigma: Float): IntArray {
            val side=AmbientMetrics.haloSize
            val inner=side/4
            val pad=(side-inner)/2
            var a=FloatArray(side*side*4)
            var b=FloatArray(a.size)
            for(y in 0 until inner) for(x in 0 until inner) {
                // Area-average the source into the padded texture (not edge-color extension).
                val x0=x*n/inner; val x1=max(x0+1,(x+1)*n/inner)
                val y0=y*n/inner; val y1=max(y0+1,(y+1)*n/inner)
                val k=((pad+y)*side+pad+x)*4
                val count=(x1-x0)*(y1-y0)
                for(sy in y0 until y1) for(sx in x0 until x1) {
                    val src=(sy*n+sx)*3
                    for(c in 0..2) a[k+c]+=raw[src+c]/count
                }
                a[k+3]=1f
            }
            val s=sigma.coerceIn(.05f,.35f)*inner
            val ax=aspect.coerceIn(.1f,10f)
            fun radii(std: Float): IntArray {
                // For three identical box filters, variance is r(r+1). Mix adjacent
                // radii to approximate the requested standard deviation more closely.
                val ideal=(sqrt(1f+4f*std*std)-1f)/2f
                val lo=floor(ideal).toInt().coerceAtLeast(0)
                val hi=lo+1
                val target=std*std
                val l=lo*(lo+1f); val h=hi*(hi+1f)
                val higher=(3f*(target-l)/(h-l)).roundToInt().coerceIn(0,3)
                return IntArray(3){if(it<higher) hi else lo}
            }
            val rx=radii(s*minOf(1f,1f/ax))
            val ry=radii(s*minOf(1f,ax))
            fun pass(input: FloatArray,output: FloatArray,radius: Int,horizontal: Boolean) {
                if(radius==0){input.copyInto(output); return}
                val inv=1f/(2*radius+1)
                val stride=if(horizontal) 4 else side*4
                for(line in 0 until side) {
                    val start=if(horizontal) line*side*4 else line*4
                    for(c in 0..3) {
                        var sum=0f
                        for(i in 0..radius.coerceAtMost(side-1)) sum+=input[start+i*stride+c]
                        for(pos in 0 until side) {
                            output[start+pos*stride+c]=sum*inv
                            val remove=pos-radius
                            val add=pos+radius+1
                            if(remove>=0) sum-=input[start+remove*stride+c]
                            if(add<side) sum+=input[start+add*stride+c]
                        }
                    }
                }
            }
            repeat(3){i->pass(a,b,rx[i],true);pass(b,a,ry[i],false)}
            return IntArray(side*side){i->
                val k=i*4; val coverage=a[k+3].coerceIn(0f,1f)
                val alpha=(coverage*255f).roundToInt()
                if(alpha==0) 0 else {
                    fun channel(c: Int)=(a[k+c]/coverage*255f).roundToInt().coerceIn(0,255)
                    (alpha shl 24) or (channel(0) shl 16) or (channel(1) shl 8) or channel(2)
                }
            }
        }

        private fun pack(data: FloatArray) = IntArray(data.size/3) { i ->
            val r=(data[i*3].coerceIn(0f,1f)*255).roundToInt()
            val g=(data[i*3+1].coerceIn(0f,1f)*255).roundToInt()
            val b=(data[i*3+2].coerceIn(0f,1f)*255).roundToInt()
            (0xff shl 24) or (r shl 16) or (g shl 8) or b
        }

        /** Four diagonal bilinear taps at i + 0.5 from upstream Kawarp. Each axis has
         *  four equal-weight integer samples, so two separable passes are equivalent
         *  to all sixteen taps. Edges clamp rather than introducing black seams. */
        private fun kawase(source: FloatArray,n: Int,passes: Int): FloatArray {
            var a=source
            val h=FloatArray(source.size)
            var b=FloatArray(source.size)
            repeat(passes) { i ->
                for(y in 0 until n) for(x in 0 until n) {
                    val p0=(y*n+max(0,x-i-1))*3
                    val p1=(y*n+max(0,x-i))*3
                    val p2=(y*n+min(n-1,x+i))*3
                    val p3=(y*n+min(n-1,x+i+1))*3
                    val k=(y*n+x)*3
                    for(c in 0..2) h[k+c]=(a[p0+c]+a[p1+c]+a[p2+c]+a[p3+c])*.25f
                }
                for(y in 0 until n) for(x in 0 until n) {
                    val p0=(max(0,y-i-1)*n+x)*3
                    val p1=(max(0,y-i)*n+x)*3
                    val p2=(min(n-1,y+i)*n+x)*3
                    val p3=(min(n-1,y+i+1)*n+x)*3
                    val k=(y*n+x)*3
                    for(c in 0..2) b[k+c]=(h[p0+c]+h[p1+c]+h[p2+c]+h[p3+c])*.25f
                }
                val old=a; a=b; b=old
            }
            return a
        }
    }

    internal fun sample(u: Float,v: Float,halo: Boolean=false): AmbientRgb {
        if(halo && edge!==room) return sampleHalo(u,v).let { if(it.alpha>0f) it.rgb.scale(1f/it.alpha) else AmbientRgb(0f,0f,0f) }
        val n=AmbientMetrics.sampleSize
        val data=room
        val x=(u*n-.5f).coerceIn(0f,(n-1).toFloat())
        val y=(v*n-.5f).coerceIn(0f,(n-1).toFloat())
        val ix=floor(x).toInt(); val iy=floor(y).toInt()
        val jx=min(ix+1,n-1); val jy=min(iy+1,n-1)
        fun at(a: Int,b: Int)=AmbientRgb.from(data[b*n+a])
        return at(ix,iy).mix(at(jx,iy),x-ix).mix(at(ix,jy).mix(at(jx,jy),x-ix),y-iy)
    }

    internal data class Rgba(val rgb: AmbientRgb,val alpha: Float) {
        fun mix(to: Rgba,t: Float)=Rgba(rgb.mix(to.rgb,t),alpha+(to.alpha-alpha)*t)
        companion object {
            fun of(p: Int): Rgba {
                val a=(p ushr 24)/255f
                return Rgba(AmbientRgb.from(p).scale(a),a)
            }
        }
        fun argb(): Int = if(alpha<=1f/510f) 0 else
            ((alpha.coerceIn(0f,1f)*255).roundToInt() shl 24) or (rgb.scale(1f/alpha).argb() and 0xffffff)
    }

    /** Padded texture coordinates. Bilinear interpolation is in premultiplied space,
     * matching the Android BitmapShader. Outside the padded texture is transparent. */
    internal fun sampleHalo(u: Float,v: Float): Rgba {
        val n=AmbientMetrics.haloSize
        if(edge===room||u<0f||u>1f||v<0f||v>1f) return Rgba(AmbientRgb(0f,0f,0f),0f)
        val x=(u*n-.5f).coerceIn(0f,(n-1).toFloat())
        val y=(v*n-.5f).coerceIn(0f,(n-1).toFloat())
        val ix=floor(x).toInt(); val iy=floor(y).toInt()
        val jx=min(ix+1,n-1); val jy=min(iy+1,n-1)
        fun at(a: Int,b: Int)=Rgba.of(edge[b*n+a])
        return at(ix,iy).mix(at(jx,iy),x-ix).mix(at(ix,jy).mix(at(jx,jy),x-ix),y-iy)
    }

    fun textureColor(u: Float,v: Float,halo: Boolean=false): Color =
        if(halo) sampleHalo((u-.5f)/AmbientMetrics.haloSpan+.5f,(v-.5f)/AmbientMetrics.haloSpan+.5f)
            .let { if(it.alpha>0f) it.rgb.scale(1f/it.alpha).color() else Color.Transparent }
        else sample(u,v).color()

    internal fun blendTo(next: AmbientTexture,t: Float): AmbientTexture {
        if(this===next||t<=0f) return this
        if(t>=1f) return next
        fun mix(a: IntArray,b: IntArray) = IntArray(a.size){ i ->
            fun channel(shift: Int): Int {
                val x=(a[i] ushr shift) and 255
                val y=(b[i] ushr shift) and 255
                return (x+(y-x)*t).roundToInt()
            }
            (0xff shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
        }
        val room=mix(room,next.room)
        val halo=if(edge===this.room&&next.edge===next.room) room else {
            val a=if(edge===this.room) IntArray(AmbientMetrics.haloSize*AmbientMetrics.haloSize) else edge
            val b=if(next.edge===next.room) IntArray(AmbientMetrics.haloSize*AmbientMetrics.haloSize) else next.edge
            IntArray(a.size){i->
                val pa=a[i];val pb=b[i]
                val aa=(pa ushr 24).toFloat();val ab=(pb ushr 24).toFloat()
                val coverage=aa+(ab-aa)*t
                val alpha=coverage.roundToInt().coerceIn(0,255)
                if(alpha==0) 0 else {
                    fun c(shift: Int): Int {
                        val x=((pa ushr shift) and 255)*aa
                        val y=((pb ushr shift) and 255)*ab
                        return ((x+(y-x)*t)/coverage).roundToInt().coerceIn(0,255)
                    }
                    (alpha shl 24) or (c(16) shl 16) or (c(8) shl 8) or c(0)
                }
            }
        }
        return AmbientTexture(room,halo)
    }
}

/** CPU reference for pre-33 / software canvases and regression tests. The same normalized
 *  UV transform, two-octave simplex domain warp, output and continuous edge field as AGSL.
 */
object AmbientReference {
    private fun fract(v: Float)=v-floor(v)
    private fun mod289(v: Float)=v-floor(v/289f)*289f
    private fun permute(v: Float)=mod289((v*34f+1f)*v)
    private fun noise(x: Float,y: Float): Float {
        val c1=.211324865405187f; val c2=.366025403784439f
        val ix=floor(x+(x+y)*c2); val iy=floor(y+(x+y)*c2)
        val x0=x-ix+(ix+iy)*c1; val y0=y-iy+(ix+iy)*c1
        val a=if(x0>y0) 1f else 0f; val b=1f-a
        val x1=x0+c1-a; val y1=y0+c1-b
        val x2=x0-.577350269189626f; val y2=y0-.577350269189626f
        val i=mod289(ix); val j=mod289(iy)
        fun dotCorner(dx: Float,dy: Float,p: Float): Float {
            var m=max(.5f-dx*dx-dy*dy,0f)
            m*=m; m*=m
            val q=2f*fract(p*.024390243902439f)-1f
            val h=abs(q)-.5f
            val q0=q-floor(q+.5f)
            m*=1.79284291400159f-.85373472095314f*(q0*q0+h*h)
            return m*(q0*dx+h*dy)
        }
        return 130f*(dotCorner(x0,y0,permute(permute(j)+i))+
            dotCorner(x1,y1,permute(permute(j+b)+i+a))+
            dotCorner(x2,y2,permute(permute(j+1f)+i+1f)))
    }

    internal fun pixel(previous: AmbientTexture,current: AmbientTexture,blend: Float,
        u: Float,v: Float,aspect: Float,time: Float,video: Boolean,media: Rect?,halo: Rect?,
        grain: Float=0f,style: AmbientStyle=AmbientTuning().style(video),
        haloStyle: AmbientHalo=AmbientHalo(),scale: Float=style.scale): AmbientRgb {
        val t=time*.05f
        // Output zoom precedes sampling of the warped texture, as in Kawarp.
        val x=((u-.5f)/scale+.5f).coerceIn(0f,1f)
        val y=((v-.5f)/scale+.5f).coerceIn(0f,1f)
        val weight=1f-smooth(0f,.7f,sqrt((x-.5f)*(x-.5f)+(y-.5f)*(y-.5f)))
        val n1=noise(x*.35f+t,y*.35f+t*.7f)
        val n2=noise(x*.35f-t*.8f+50f,y*.35f+t*.5f+50f)
        val n3=noise(x*.9f+t*1.2f+100f,y*.9f-t)
        val n4=noise(x*.9f-t,y*.9f+t*1.1f+100f)
        val wu=(x+(n1*.65f+n3*.35f)*weight*style.warp).coerceIn(0f,1f)
        val wv=(y+(n2*.65f+n4*.35f)*weight*style.warp).coerceIn(0f,1f)
        fun sample(x: Float,y: Float,edge: Boolean=false)=previous.sample(x,y,edge).mix(current.sample(x,y,edge),blend)
        // vignette is the fractional attenuation at the corners (15% reproduces upstream).
        val c=sample(wu,wv).scale(1f-((u-.5f)*(u-.5f)+(v-.5f)*(v-.5f))*2f*style.vignette)
        val gray=.299f*c.r+.587f*c.g+.114f*c.b
        val color=AmbientRgb(gray,gray,gray).mix(c,style.saturation).add(grain).clamp()
        // Cap the source BEFORE alpha composition, so opacity 0 always means base,
        // and the opacity slider is meaningful all the way to 100 even with protection.
        val room=ambientBase.mix(color.scale(style.brightness).bounded(style.roomLimit),style.opacity)
        if(!video||!haloStyle.enabled||media==null||halo==null||media.width<=0f||media.height<=0f) return room
        val pu=(u-media.center.x)/(media.width*haloStyle.scale*AmbientMetrics.haloSpan)+.5f
        val pv=(v-media.center.y)/(media.height*haloStyle.scale*AmbientMetrics.haloSpan)+.5f
        val blurred=previous.sampleHalo(pu,pv).mix(current.sampleHalo(pu,pv),blend)
        if(blurred.alpha<=.0001f) return room
        // The only falloff of opacity comes from the convolved transparent image.
        // Only optional text protection uses the safe region. Otherwise the halo's
        // independent ceiling applies everywhere; it never inherits the room ceiling.
        val haloLimit=style.haloLimit(haloStyle)
        val limit=if(style.protectText) {
            val clearance=min(min((u-halo.left)*aspect,(halo.right-u)*aspect),min(v-halo.top,halo.bottom-v))
            val feather=min(media.width*aspect,media.height)*.30f
            val safe=smooth(0f,feather.coerceAtLeast(.001f),clearance)
            val outsideLimit=minOf(style.roomLimit,haloLimit)
            outsideLimit+(haloLimit-outsideLimit)*safe
        } else haloLimit
        val colorAt=blurred.rgb.scale(haloStyle.brightness/blurred.alpha).bounded(limit)
        val a=(1f-exp(-4f*blurred.alpha))*haloStyle.opacity
        return room.mix(colorAt,a)
    }

    fun colorAt(texture: AmbientTexture,u: Float,v: Float,aspect: Float=1f,time: Float=0f,
        video: Boolean=false,media: Rect?=null,halo: Rect?=null,
        style: AmbientStyle=AmbientTuning().style(video),haloStyle: AmbientHalo=AmbientHalo()): Color =
        pixel(texture,texture,1f,u,v,aspect,time,video,media,halo,style=style,haloStyle=haloStyle).color()

    internal fun grain(x: Int,y: Int,time: Float,dither: Float=AmbientMetrics.dithering): Float {
        // A small, deterministic dither; no large or independently animated light shapes.
        val h=fract(sin(x*12.9898f+y*78.233f+floor(time*60f)*.317f)*43758.5453f)
        return (h-.5f)*dither
    }
}
