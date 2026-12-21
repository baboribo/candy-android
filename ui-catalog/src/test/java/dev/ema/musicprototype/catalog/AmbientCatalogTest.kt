package dev.ema.musicprototype.catalog

import androidx.compose.ui.test.*
import android.content.Context
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.ema.musicprototype.ui.components.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
import com.github.takahirom.roborazzi.captureRoboImage
import dev.ema.musicprototype.ui.theme.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk=[35],qualifiers="w444dp-h820dp-xhdpi")
class AmbientCatalogTest {
    @get:Rule val compose=createComposeRule()

    @Test fun changingTransitionDurationWhileFadingStillReachesTarget() {
        // Isolate interpolation from source preprocessing; default dark tint alters primaries.
        val preprocess=AmbientPreprocess(tint=0f)
        val red=AmbientTexture.gradient(Color.Red,Color.Red,preprocess)
        val blue=AmbientTexture.gradient(Color.Blue,Color.Blue,preprocess)
        val texture=mutableStateOf(red)
        val initial=AmbientTuning().with(AmbientOption.ALBUM_OPACITY,100f)
            .with(AmbientOption.ALBUM_DITHER,0f).with(AmbientOption.ALBUM_SATURATION,1f)
            .with(AmbientOption.ALBUM_TINT,0f).with(AmbientOption.ALBUM_TRANSITION,1000f)
        val tuning=mutableStateOf(initial)
        compose.setContent { MusicTheme {
            Box(Modifier.size(96.dp).testTag("fade-test")) {
                AmbientBackdrop(texture.value,Modifier.fillMaxSize(),animateAlbum=false,tuning=tuning.value)
            }
        } }
        val node=compose.onNodeWithTag("fade-test")
        fun read()=node.captureToImage().toPixelMap().let { it[it.width/2,it.height/2] }
        assertTrue(read().red>.98f)
        compose.mainClock.autoAdvance=false
        try {
            compose.runOnIdle { texture.value=blue }
            // Robolectric must drain composition/layout/draw between manual clock steps.
            // A bulk advance can finish before the LaunchedEffect's first frame is scheduled.
            var mid=read()
            var steps=0
            while(!(mid.red>.05f&&mid.blue>.05f)&&steps<60) {
                compose.mainClock.advanceTimeByFrame()
                compose.waitForIdle()
                mid=read()
                steps++
            }
            assertTrue("must interrupt a real in-progress transition: "+mid,mid.red>.05f&&mid.blue>.05f)
            compose.runOnIdle { tuning.value=initial.with(AmbientOption.ALBUM_TRANSITION,200f) }
        } finally {
            compose.mainClock.autoAdvance=true
        }
        compose.waitUntil(timeoutMillis=10_000) { read().blue>.98f&&read().red<.02f }
    }

    @Test fun motionPreferenceUpdatesWithoutRecreatingTheme() {
        val context=ApplicationProvider.getApplicationContext<Context>()
        val resolver=context.contentResolver
        val key=Settings.Global.ANIMATOR_DURATION_SCALE
        val saved=Settings.Global.getFloat(resolver,key,1f)
        try {
            Settings.Global.putFloat(resolver,key,1f)
            compose.setContent { MusicTheme { Text(if(animationsEnabled()) "Motion on" else "Motion off") } }
            compose.onNodeWithText("Motion on").assertIsDisplayed()
            compose.runOnIdle {
                Settings.Global.putFloat(resolver,key,0f)
                resolver.notifyChange(Settings.Global.getUriFor(key),null)
            }
            compose.waitUntil(timeoutMillis=5000) { compose.onAllNodesWithText("Motion off").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Motion off").assertIsDisplayed()
        } finally {
            Settings.Global.putFloat(resolver,key,saved)
            resolver.notifyChange(Settings.Global.getUriFor(key),null)
        }
    }

    @Test fun missingHaloTextureDoesNotProducePhantomLightOnNativeCanvas() {
        val texture=AmbientTexture.fromArgb(IntArray(32*18){Color.White.toArgb()},32,18,true,
            AmbientPreprocess(0,0f,AmbientHalo(enabled=false)))!!
        val tuning=AmbientTuning().with(AmbientOption.VIDEO_OPACITY,0f)
        compose.setContent {
            Box(Modifier.size(96.dp).testTag("absent-halo")) {
                AmbientBackdrop(texture,Modifier.fillMaxSize(),mediaBounds=Rect(.2f,.2f,.8f,.8f),
                    video=true,animateAlbum=false,videoHaloBounds=Rect(0f,0f,1f,1f),tuning=tuning)
            }
        }
        val pixels=compose.onNodeWithTag("absent-halo").captureToImage().toPixelMap()
        assertEquals(AppColors.bgBase.toArgb(),pixels[pixels.width/2,pixels.height/2].toArgb())
    }

    @Test fun realCanvasHonorsMaximumOpacityBrightnessAndProtectionInBothModes() {
        val video=mutableStateOf(false)
        val settings=mutableStateOf(AmbientTuning().with(AmbientOption.ALBUM_OPACITY,100f)
            .with(AmbientOption.ALBUM_DITHER,0f).with(AmbientOption.VIDEO_DITHER,0f))
        val white=AmbientTexture.gradient(Color.White,Color.White)
        compose.setContent {
            Box(Modifier.size(128.dp).testTag("brightness-test")) {
                AmbientBackdrop(white,Modifier.fillMaxSize(),video=video.value,animateAlbum=false,tuning=settings.value)
            }
        }
        val node=compose.onNodeWithTag("brightness-test").assertIsDisplayed()
        fun read()=node.captureToImage().toPixelMap().let { it[it.width/2,it.height/2] }
        fun corner()=node.captureToImage().toPixelMap().let { it[4,4] }
        for(isVideo in listOf(false,true)) {
            val cap=if(isVideo) AmbientOption.VIDEO_LUMINANCE_LIMIT else AmbientOption.ALBUM_LUMINANCE_LIMIT
            val protect=if(isVideo) AmbientOption.VIDEO_PROTECT_TEXT else AmbientOption.ALBUM_PROTECT_TEXT
            val opacity=if(isVideo) AmbientOption.VIDEO_OPACITY else AmbientOption.ALBUM_OPACITY
            val vignette=if(isVideo) AmbientOption.VIDEO_VIGNETTE else AmbientOption.ALBUM_VIGNETTE
            val base=settings.value
            compose.runOnIdle { video.value=isVideo }
            assertTrue("unrestricted white",read().luminance()>.98f)
            assertTrue("no default corner darkening",corner().luminance()>.98f)
            compose.runOnIdle { settings.value=base.with(cap,10f) }
            assertEquals(.1f,read().luminance(),.008f)
            compose.runOnIdle { settings.value=base.with(cap,10f).with(opacity,0f) }
            assertEquals(AppColors.bgBase.toArgb(),read().toArgb())
            compose.runOnIdle { settings.value=base.with(protect,1f) }
            assertTrue(read().luminance()<=AmbientMetrics.roomLuminance+.008f)
            compose.runOnIdle { settings.value=base.with(vignette,50f) }
            assertTrue(read().luminance()>.98f)
            assertTrue(corner().luminance()<.4f)
            compose.runOnIdle { settings.value=base }
        }
    }

    @Test fun actualRendererSwitchesMediaAndDisablesToNeutral() {
        compose.setContent { CandyUiCatalog(WindowLayout(WidthClass.COMPACT)) }
        compose.onNodeWithText("Ambient").performClick()
        compose.onNodeWithTag("ambient-motion").performClick().assertIsOff()
        compose.onNodeWithTag("ambient-protect").performClick().assertIsOn()
        val node=compose.onNodeWithTag("ambient-example").assertIsDisplayed()
        File("build/screenshots").mkdirs()
        node.captureRoboImage("build/screenshots/candy_ui_ambient_album.png")
        val album=node.captureToImage().toPixelMap().let { it[it.width / 2, 4].toArgb() }
        compose.onNodeWithText("Video sample").performClick()
        node.captureRoboImage("build/screenshots/candy_ui_ambient_video_sample.png")
        val video=node.captureToImage().toPixelMap().let { it[it.width / 2, 4].toArgb() }
        assertNotEquals(album,video)
        val rendered=node.captureToImage().toPixelMap()
        // Inspect the real rendered backdrop between the old eight point-light positions.
        for(i in 0..12) {
            val x=(rendered.width*(.25f+.5f*i/12)).toInt()
            val y=(rendered.height*.12f).toInt()
            assertTrue("continuous video edge at "+i,rendered[x,y].luminance()>.065f)
        }
        assertTrue(rendered[(rendered.width*.04f).toInt(),(rendered.height*.70f).toInt()].luminance()<.05f)
        compose.onNodeWithTag("ambient-protect").performClick().assertIsOff()
        val unrestricted=node.captureToImage().toPixelMap()
        assertTrue(unrestricted[(unrestricted.width*.04f).toInt(),(unrestricted.height*.70f).toInt()].luminance()>.08f)
        node.captureRoboImage("build/screenshots/candy_ui_ambient_video_unrestricted.png")
        compose.onNodeWithTag("ambient-enabled").performClick().assertIsOff()
        val disabled=node.captureToImage().toPixelMap().let { it[it.width / 2, 4].toArgb() }
        assertEquals(AppColors.bgBase.toArgb(),disabled)
        node.captureRoboImage("build/screenshots/candy_ui_ambient_disabled.png")
    }
}
