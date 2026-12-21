package dev.ema.musicprototype.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Rect
import dev.ema.musicprototype.ui.theme.AppColors

// Simplex noise, warp and output are ported from @kawarp/core's DOMAIN_WARP_SHADER
// and OUTPUT_SHADER at f4a4b29464d2d045d73748fe3c94aa7e311bc09d.
// MIT, Copyright (c) 2026 Better Lyrics; see third_party/kawarp/LICENSE.
// The video projection and contrast limit are Candy adaptations.
private const val SOURCE = """
uniform shader uRoomA;
uniform shader uRoomB;
uniform shader uEdgeA;
uniform shader uEdgeB;
uniform float2 uSize;
uniform float4 uMedia;
uniform float4 uArea;
uniform float3 uBase;
uniform float uBlend;
uniform float uTime;
uniform float uWarp;
uniform float uScale;
uniform float uSaturation;
uniform float uOpacity;
uniform float uDithering;
uniform float uRoomLimit;
uniform float uProtectText;
uniform float uVignette;
uniform float uHaloLimit;
uniform float uHaloBlend;
uniform float uHaloScale;
uniform float uHaloSize;
uniform float uHaloSpan;
uniform float uBrightness;
uniform float uHaloBrightness;
uniform float uVideo;
uniform float uTextureSize;

  float3 mod289(float3 x) { return x - floor(x * (1.0 / 289.0)) * 289.0; }
  float2 mod289(float2 x) { return x - floor(x * (1.0 / 289.0)) * 289.0; }
  float3 permute(float3 x) { return mod289(((x*34.0)+1.0)*x); }

  float snoise(float2 v) {
    const float4 C = float4(0.211324865405187, 0.366025403784439,
                        -0.577350269189626, 0.024390243902439);
    float2 i  = floor(v + dot(v, C.yy));
    float2 x0 = v - i + dot(i, C.xx);
    float2 i1 = (x0.x > x0.y) ? float2(1.0, 0.0) : float2(0.0, 1.0);
    float4 x12 = x0.xyxy + C.xxzz;
    x12.xy -= i1;
    i = mod289(i);
    float3 p = permute(permute(i.y + float3(0.0, i1.y, 1.0)) + i.x + float3(0.0, i1.x, 1.0));
    float3 m = max(0.5 - float3(dot(x0,x0), dot(x12.xy,x12.xy), dot(x12.zw,x12.zw)), 0.0);
    m = m*m; m = m*m;
    float3 x = 2.0 * fract(p * C.www) - 1.0;
    float3 h = abs(x) - 0.5;
    float3 ox = floor(x + 0.5);
    float3 a0 = x - ox;
    m *= 1.79284291400159 - 0.85373472095314 * (a0*a0 + h*h);
    float3 g = float3(0.0);
    g.x = a0.x * x0.x + h.x * x0.y;
    g.yz = a0.yz * x12.xz + h.yz * x12.yw;
    return 130.0 * dot(m, g);
  }


  float hash(float3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
  }


float3 sampleRoom(float2 uv) {
    return mix(float3(uRoomA.eval(uv*uTextureSize).rgb),float3(uRoomB.eval(uv*uTextureSize).rgb),uBlend);
}
float4 sampleEdge(float2 uv) {
    return mix(float4(uEdgeA.eval(uv*uHaloSize)),float4(uEdgeB.eval(uv*uHaloSize)),uBlend);
}
float3 bounded(float3 color,float limit) {
    float3 c=clamp(color,0.0,1.0);
    if(limit>=1.0) return c;
    float3 lin=mix(c/12.92,pow((c+0.055)/1.055,float3(2.4)),step(float3(0.04045),c));
    float l=dot(lin,float3(0.2126,0.7152,0.0722));
    lin*=min(1.0,limit/max(l,0.000001));
    return clamp(mix(lin*12.92,1.055*pow(lin,float3(1.0/2.4))-0.055,step(float3(0.0031308),lin)),0.0,1.0);
}
half4 main(float2 p) {
    float2 outputUV=p/uSize;
    float2 uv=clamp((outputUV-0.5)/uScale+0.5,0.0,1.0);
    float t = uTime * 0.05;

    float2 center = uv - 0.5;
    float centerWeight = 1.0 - smoothstep(0.0, 0.7, length(center));

    // Large-scale movement (slow, big blobs)
    float n1 = snoise(uv * 0.35 + float2(t, t * 0.7));
    float n2 = snoise(uv * 0.35 + float2(-t * 0.8, t * 0.5) + float2(50.0, 50.0));

    // Medium-scale detail (adds organic movement)
    float n3 = snoise(uv * 0.9 + float2(t * 1.2, -t) + float2(100.0, 0.0));
    float n4 = snoise(uv * 0.9 + float2(-t, t * 1.1) + float2(0.0, 100.0));

    // Combine two octaves
    float2 warp = float2(
      n1 * 0.65 + n3 * 0.35,
      n2 * 0.65 + n4 * 0.35
    ) * centerWeight;

    float2 warpedUV = uv + warp * uWarp;
    warpedUV = clamp(warpedUV, 0.0, 1.0);


    float3 c=sampleRoom(warpedUV);
    float2 centered=outputUV-0.5;
    c*=1.0-dot(centered,centered)*2.0*uVignette;
    float gray=dot(c,float3(0.299,0.587,0.114));
    c=mix(float3(gray),c,uSaturation);
    c+=(hash(float3(floor(p),floor(uTime*60.0)))-0.5)*uDithering;
    float3 room=mix(uBase,bounded(clamp(c,0.0,1.0)*uBrightness,uRoomLimit),uOpacity);
    if(uVideo>0.5) {
        // Transparent padded frame, convolved in premultiplied RGBA.
        // The area caps luminance only with protection enabled; it never clips the blur.
        float2 ext=uMedia.zw-uMedia.xy;
        float2 mediaUV=(p-(uMedia.xy+uMedia.zw)*0.5)/(ext*uHaloScale*uHaloSpan)+0.5;
        if(mediaUV.x>=0.0 && mediaUV.x<=1.0 && mediaUV.y>=0.0 && mediaUV.y<=1.0) {
            float4 blurred=sampleEdge(mediaUV);
            if(blurred.a>0.0001) {
                float limit=uHaloLimit;
                if(uProtectText>0.5) {
                    float2 clear=min(p-uArea.xy,uArea.zw-p);
                    float safe=smoothstep(0.0,max(1.0,min(ext.x,ext.y)*0.30),min(clear.x,clear.y));
                    limit=mix(min(uRoomLimit,uHaloLimit),uHaloLimit,safe);
                }
                float3 light=bounded(blurred.rgb/blurred.a*uHaloBrightness,limit);
                float a=(1.0-exp(-4.0*blurred.a))*uHaloBlend;
                room=mix(room,light,a);
            }
        }
    }
    return half4(room,1.0);
}
"""

/** Shared native AGSL path. The bitmaps remain tiny; the expensive blur is done once per
 *  image/sample. No WebView, extra player, decoder or full-resolution offscreen bitmap. */
@RequiresApi(33)
class AmbientShader {
    private val shader=RuntimeShader(SOURCE)
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.shader=this@AmbientShader.shader }
    private val emptyEdge by lazy { Inputs.bitmapShader(intArrayOf(0),1) }
    private class Inputs(texture: AmbientTexture,emptyEdge: BitmapShader) {
        val room=bitmapShader(texture.room,AmbientMetrics.sampleSize)
        val edge=if(texture.edge===texture.room) emptyEdge else bitmapShader(texture.edge,AmbientMetrics.haloSize)
        companion object {
            fun bitmapShader(pixels: IntArray,n: Int): BitmapShader {
                return BitmapShader(Bitmap.createBitmap(pixels,n,n,Bitmap.Config.ARGB_8888),Shader.TileMode.CLAMP,Shader.TileMode.CLAMP)
                    .apply { setFilterMode(BitmapShader.FILTER_MODE_LINEAR) }
            }
        }
    }
    private var previous: AmbientTexture?=null
    private var current: AmbientTexture?=null
    private var a: Inputs?=null
    private var b: Inputs?=null

    fun draw(canvas: Canvas,w: Float,h: Float,from: AmbientTexture,to: AmbientTexture,
        blend: Float,time: Float,video: Boolean,media: Rect?,halo: Rect?,
        style: AmbientStyle=AmbientTuning().style(video),haloStyle: AmbientHalo=AmbientHalo(),scale: Float=style.scale) {
        if(previous!==from||current!==to) {
            val first=if(previous===from) a!! else if(current===from) b!! else Inputs(from,emptyEdge)
            val second=if(to===from) first else if(current===to) b!! else Inputs(to,emptyEdge)
            previous=from; current=to; a=first; b=second
            shader.setInputShader("uRoomA",first.room); shader.setInputShader("uRoomB",second.room)
            shader.setInputShader("uEdgeA",first.edge); shader.setInputShader("uEdgeB",second.edge)
        }
        shader.setFloatUniform("uSize",w,h)
        shader.setFloatUniform("uTime",time)
        shader.setFloatUniform("uBlend",blend)
        shader.setFloatUniform("uWarp",style.warp)
        shader.setFloatUniform("uScale",scale)
        shader.setFloatUniform("uSaturation",style.saturation)
        shader.setFloatUniform("uOpacity",style.opacity)
        shader.setFloatUniform("uDithering",style.dither)
        shader.setFloatUniform("uRoomLimit",style.roomLimit)
        shader.setFloatUniform("uHaloLimit",style.haloLimit(haloStyle))
        shader.setFloatUniform("uProtectText",if(style.protectText) 1f else 0f)
        shader.setFloatUniform("uVignette",style.vignette)
        shader.setFloatUniform("uHaloBlend",haloStyle.opacity)
        shader.setFloatUniform("uHaloScale",haloStyle.scale)
        shader.setFloatUniform("uHaloSize",AmbientMetrics.haloSize.toFloat())
        shader.setFloatUniform("uHaloSpan",AmbientMetrics.haloSpan)
        shader.setFloatUniform("uBrightness",style.brightness)
        shader.setFloatUniform("uHaloBrightness",haloStyle.brightness)
        shader.setFloatUniform("uTextureSize",AmbientMetrics.sampleSize.toFloat())
        shader.setFloatUniform("uBase",AppColors.bgBase.red,AppColors.bgBase.green,AppColors.bgBase.blue)
        val project=video&&haloStyle.enabled&&(from.edge!==from.room||to.edge!==to.room)&&media!=null&&halo!=null&&media.width>0f&&media.height>0f&&halo.width>0f&&halo.height>0f
        shader.setFloatUniform("uVideo",if(project) 1f else 0f)
        fun rect(name: String,r: Rect?) {
            if(r==null) shader.setFloatUniform(name,0f,0f,1f,1f)
            else shader.setFloatUniform(name,r.left*w,r.top*h,r.right*w,r.bottom*h)
        }
        rect("uMedia",media); rect("uArea",halo)
        canvas.drawRect(0f,0f,w,h,paint)
    }
}
