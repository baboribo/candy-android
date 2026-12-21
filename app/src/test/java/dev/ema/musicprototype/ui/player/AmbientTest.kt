package dev.ema.musicprototype.ui.player

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.compositeOver
import dev.ema.musicprototype.ui.components.AmbientTexture
import dev.ema.musicprototype.ui.components.AmbientMetrics
import dev.ema.musicprototype.ui.components.AmbientPreprocess
import dev.ema.musicprototype.ui.components.AmbientHalo
import dev.ema.musicprototype.ui.components.AmbientTuning
import dev.ema.musicprototype.ui.components.AmbientOption
import dev.ema.musicprototype.ui.components.AmbientReference
import dev.ema.musicprototype.ui.components.ambientVideoHaloColor
import dev.ema.musicprototype.ui.components.ambientSafeColor
import dev.ema.musicprototype.ui.theme.AppColors
import org.junit.Assert.*
import org.junit.Test

class AmbientTest {
    @Test fun measuredBoundsSurviveShutterAndSessionChangesWithoutRelayout() {
        val old=PlayerAmbientSession("entry1","video1",true)
        val next=PlayerAmbientSession("entry2","video2",true)
        val bounds=Rect(10f,20f,110f,80f)
        for(slot in AmbientBoundsSlot.entries) {
            fun rect(s: PlayerAmbientSession)=when(slot) {
                AmbientBoundsSlot.MEDIA -> s.mediaRect
                AmbientBoundsSlot.VIDEO -> s.videoRect
                AmbientBoundsSlot.GLOW -> s.glowRect
            }
            val binding=AmbientBoundsBinding(slot)
            binding.measure(bounds)
            binding.attach(old,false)
            assertNull(rect(old))
            binding.attach(old,true)
            assertEquals(bounds,rect(old))
            binding.attach(old,false)
            assertNull(rect(old))
            binding.attach(next,true)
            assertNull(rect(old))
            assertEquals(bounds,rect(next))
            binding.measure(Rect.Zero)
            assertNull(rect(next))
            binding.measure(bounds)
            binding.detach()
            assertNull(rect(next))
        }
    }

    @Test fun disabledHaloIsTransparentAndDoesNotChangeRoomOutput() {
        val config=AmbientPreprocess(0,0f,AmbientHalo(enabled=false))
        val texture=AmbientTexture.fromArgb(IntArray(128*72){Color.White.toArgb()},128,72,true,config)!!
        assertEquals(Color.Transparent.toArgb(),texture.textureColor(.5f,.5f,halo=true).toArgb())
        val tuning=AmbientTuning().with(AmbientOption.VIDEO_OPACITY,0f)
        val color=AmbientReference.colorAt(texture,.5f,.5f,video=true,
            media=Rect(.2f,.2f,.8f,.8f),halo=Rect(0f,0f,1f,1f),style=tuning.style(true),haloStyle=AmbientHalo())
        assertEquals(AppColors.bgBase.toArgb(),color.toArgb())
    }

    private fun protectedStyle(video: Boolean) = AmbientTuning()
        .with(if(video) AmbientOption.VIDEO_PROTECT_TEXT else AmbientOption.ALBUM_PROTECT_TEXT,1f)
        .style(video)

    @Test fun spatialVariationSurvivesInsideOneOldQuadrant() {
        val n=128
        val a=AmbientTexture.fromArgb(IntArray(n*n){ i ->
            when { i%n<32 -> Color.Red.toArgb(); i%n<64 -> Color.Green.toArgb(); else -> Color.Blue.toArgb() }
        },n,n,true)!!
        // The room texture preserves spatial information; the external halo is deliberately
        // a convolution of the whole image, not a sharp edge sample.
        val unblurred=AmbientTexture.fromArgb(IntArray(n*n){i->
            when { i%n<32 -> Color.Red.toArgb(); i%n<64 -> Color.Green.toArgb(); else -> Color.Blue.toArgb() }
        },n,n,config=AmbientPreprocess(blurPasses=0,tint=0f))!!
        val left=unblurred.textureColor(.12f,.12f)
        val middle=unblurred.textureColor(.37f,.12f)
        assertTrue(left.red>left.green+.5f)
        assertTrue(middle.green>middle.red+.5f)
        assertNull(AmbientTexture.fromArgb(IntArray(4),2,2))
        assertNull(AmbientTexture.fromArgb(IntArray(3),2,2))
        val partial=AmbientTexture.fromArgb(intArrayOf(Color.Red.toArgb(),0,0,0),2,2,
            config=AmbientPreprocess(blurPasses=0,tint=0f))!!
        assertTrue(partial.textureColor(.95f,.05f).red < .15f)
    }

    @Test fun roomContrastUsesTranslucentForegroundTokens() {
        for(r in 0..10) for(g in 0..10) for(b in 0..10) {
            val bg=ambientSafeColor(Color(r/10f,g/10f,b/10f))
            for(fg in listOf(AppColors.ambientTextSecondary,AppColors.ambientLyricInactive)) {
                val contrast=(fg.compositeOver(bg).luminance()+.05f)/(bg.luminance()+.05f)
                assertTrue("text contrast "+contrast,contrast>=AmbientMetrics.minimumContrast-.002f)
            }
            val contrast=(AppColors.ambientTrack.compositeOver(bg).luminance()+.05f)/(bg.luminance()+.05f)
            assertTrue("track contrast "+contrast,contrast>=3f)
        }
        assertEquals(AppColors.accent.red,AppColors.ambientTrack.red,.005f)
        assertEquals(.50f,AppColors.ambientTrack.alpha,.005f)
        assertEquals(.60f,AppColors.bgRaisedTranslucent.alpha,.005f)
    }

    @Test fun projectionIsContinuousAlongTheEntireVideoEdgeAndConfinedToMediaArea() {
        val a=AmbientTexture.fromArgb(IntArray(128*72){Color.White.toArgb()},128,72,true)!!
        val media=Rect(.2f,.30f,.8f,.60f)
        val area=Rect(.03f,.05f,.97f,.72f)
        // Between former light centers as well as at them: no dark gaps.
        for(i in 0..24) {
            val x=.23f+i*.54f/24
            val lit=AmbientReference.colorAt(a,x,.265f,1.3f,video=true,media=media,halo=area,style=protectedStyle(true))
            assertTrue("continuous blurred edge at "+x,lit.luminance()>.085f)
            assertTrue(lit.luminance()<=AmbientMetrics.videoHaloLuminance+.002f)
            val text=AmbientReference.colorAt(a,x,.76f,1.3f,video=true,media=media,halo=area,style=protectedStyle(true))
            assertTrue(text.luminance()<=AmbientMetrics.roomLuminance+.002f)
        }
        assertTrue(ambientVideoHaloColor(Color.White).luminance()>ambientSafeColor(Color.White).luminance())
    }

    @Test fun videoProjectionRetainsColorPositionAndFadesContinuously() {
        val a=AmbientTexture.fromArgb(IntArray(128*72){if(it%128<64) Color.Red.toArgb() else Color.Blue.toArgb()},128,72,true)!!
        val media=Rect(.2f,.30f,.8f,.60f)
        val area=Rect(.03f,.05f,.97f,.72f)
        fun at(x:Float,y:Float)=AmbientReference.colorAt(a,x,y,1.3f,video=true,media=media,halo=area,style=protectedStyle(true))
        val red=at(.31f,.275f); val blue=at(.69f,.275f)
        assertTrue(red.red>red.blue); assertTrue(blue.blue>blue.red)
        assertTrue(at(.31f,.275f).luminance()>at(.31f,.12f).luminance())
        val edge=at(.31f,.05f)
        assertTrue(edge.luminance()<=AmbientMetrics.roomLuminance+.002f)
    }

    @Test fun configuredKawasePassesAndHaloSigmaChangeActualTexture() {
        val n=128
        val checker=IntArray(n*n){i->if((i%n+i/n)%2==0) Color.White.toArgb() else Color.Black.toArgb()}
        val sharp=AmbientTexture.fromArgb(checker,n,n,config=AmbientPreprocess(0,0f))!!
        val blurred=AmbientTexture.fromArgb(checker,n,n,config=AmbientPreprocess(8,0f))!!
        val x=64.5f/n
        val y=64.5f/n
        assertTrue(sharp.textureColor(x,y).luminance()>.9f)
        assertTrue(blurred.textureColor(x,y).luminance()<.5f)
        val white=IntArray(128*72){Color.White.toArgb()}
        val thin=AmbientTexture.fromArgb(white,128,72,true,AmbientPreprocess(8,.15f,AmbientHalo(sigma=.05f)))!!
        val wide=AmbientTexture.fromArgb(white,128,72,true,AmbientPreprocess(8,.15f,AmbientHalo(sigma=.30f)))!!
        val media=Rect(.25f,.30f,.75f,.60f);val area=Rect(.04f,.02f,.96f,.92f)
        fun at(t:AmbientTexture,x:Float,y:Float)=AmbientReference.colorAt(t,x,y,1.6f,video=true,media=media,halo=area,style=protectedStyle(true)).luminance()
        assertTrue("wide blur spreads past narrow blur",at(wide,.50f,.20f)>at(thin,.50f,.20f)+.005f)
        // No rectangular cutoff at the protection boundary, and no dark holes between edges.
        assertTrue(kotlin.math.abs(at(wide,.5f,.919f)-at(wide,.5f,.921f))<.01f)
        val off=AmbientHalo(enabled=false)
        val room=AmbientReference.colorAt(wide,.5f,.27f,1.6f,video=true,media=media,halo=area,style=protectedStyle(true),haloStyle=off)
        assertTrue(room.luminance()<=AmbientMetrics.roomLuminance+.002f)
    }

    @Test fun simplexWarpChangesSpatialTextureOverTimeButRespectsRoomBound() {
        val a=AmbientTexture.gradient(Color.Red,Color.Blue)
        var changes=0
        for(y in 1..9) for(x in 1..9) {
            val first=AmbientReference.colorAt(a,x/10f,y/10f,time=0f,style=protectedStyle(false))
            val later=AmbientReference.colorAt(a,x/10f,y/10f,time=13f,style=protectedStyle(false))
            if(first.toArgb()!=later.toArgb()) changes++
            assertTrue(later.luminance()<=AmbientMetrics.roomLuminance+.002f)
        }
        assertTrue("real UV motion",changes>30)
    }

    @Test fun fullOpacityAndBrightnessAreUnrestrictedUntilExplicitlyLimited() {
        val white=AmbientTexture.gradient(Color.White,Color.White)
        for(video in listOf(false,true)) {
            val opacity=if(video) AmbientOption.VIDEO_OPACITY else AmbientOption.ALBUM_OPACITY
            val brightness=if(video) AmbientOption.VIDEO_BRIGHTNESS else AmbientOption.ALBUM_BRIGHTNESS
            val ceiling=if(video) AmbientOption.VIDEO_LUMINANCE_LIMIT else AmbientOption.ALBUM_LUMINANCE_LIMIT
            val vignette=if(video) AmbientOption.VIDEO_VIGNETTE else AmbientOption.ALBUM_VIGNETTE
            val protect=if(video) AmbientOption.VIDEO_PROTECT_TEXT else AmbientOption.ALBUM_PROTECT_TEXT
            val tuning=AmbientTuning().with(opacity,100f).with(brightness,100f)
            fun at(t: AmbientTuning,u: Float=.5f,v: Float=.5f)=
                AmbientReference.colorAt(white,u,v,video=video,style=t.style(video))
            assertEquals(1f,tuning.style(video).roomLimit,0f)
            assertEquals(Color.White.toArgb(),at(tuning).toArgb())
            assertEquals(Color.White.toArgb(),at(tuning,0f,0f).toArgb())
            val restricted=tuning.with(ceiling,10f)
            assertEquals(.10f,at(restricted).luminance(),.002f)
            assertEquals(AppColors.bgBase.toArgb(),at(restricted.with(opacity,0f)).toArgb())
            val partial=at(restricted.with(opacity,50f))
            assertTrue(partial.luminance()<at(restricted).luminance())
            assertTrue(partial.luminance()>AppColors.bgBase.luminance())
            assertEquals(.5f,at(tuning.with(brightness,50f)).red,.005f)
            assertEquals(.85f,at(tuning.with(vignette,15f),0f,0f).red,.005f)
            assertEquals(1f,at(tuning.with(vignette,15f)).red,.005f)
            assertTrue(at(tuning.with(protect,1f)).luminance()<=AmbientMetrics.roomLuminance+.002f)
            assertEquals(Color.White.toArgb(),at(tuning.with(protect,1f).with(protect,0f)).toArgb())
            assertEquals(tuning.preprocess(video),tuning.with(ceiling,10f).with(vignette,15f).with(protect,1f).preprocess(video))
        }
    }

    @Test fun unrestrictedHaloUsesItsOwnCeilingWithoutRectangularProtection() {
        val white=AmbientTexture.fromArgb(IntArray(128*72){Color.White.toArgb()},128,72,true)!!
        val media=Rect(.2f,.30f,.8f,.60f);val area=Rect(.03f,.05f,.97f,.63f)
        val tuning=AmbientTuning().with(AmbientOption.VIDEO_OPACITY,0f)
            .with(AmbientOption.VIDEO_LUMINANCE_LIMIT,10f).with(AmbientOption.HALO_OPACITY,100f)
        fun at(t: AmbientTuning,y: Float)=AmbientReference.colorAt(white,.5f,y,1.3f,
            video=true,media=media,halo=area,style=t.style(true),haloStyle=t.halo()).luminance()
        assertTrue("halo no longer inherits room cap",at(tuning,.265f)>.4f)
        assertTrue(at(tuning.with(AmbientOption.HALO_LUMINANCE_LIMIT,10f),.265f)<=.102f)
        assertTrue(at(tuning.with(AmbientOption.VIDEO_PROTECT_TEXT,1f),.64f)<=AmbientMetrics.roomLuminance+.002f)
        assertTrue("natural tail not masked",at(tuning,.64f)>AmbientMetrics.roomLuminance+.02f)
        assertTrue(at(tuning,.64f)>at(tuning,.85f))
    }

    @Test fun onlyTheCurrentMediaSessionCanPublishFrames() {
        val session=PlayerAmbientSession("entry","video",true)
        val a=AmbientTexture.gradient(Color.Red,Color.Blue)
        session.publishVideo("old","video",a)
        assertNull(session.videoTexture)
        session.publishVideo("entry","old",a)
        assertNull(session.videoTexture)
        session.publishVideo("entry","video",a)
        assertSame(a,session.videoTexture)
        val disabled=PlayerAmbientSession("entry","video",false)
        disabled.publishVideo("entry","video",a)
        assertNull(disabled.videoTexture)
    }
}
