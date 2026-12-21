package dev.ema.musicprototype.catalog

import android.graphics.RenderNode
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import dev.ema.musicprototype.ui.components.AmbientShader
import dev.ema.musicprototype.ui.components.AmbientTexture
import dev.ema.musicprototype.ui.components.AmbientTuning
import dev.ema.musicprototype.ui.components.AmbientOption
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** No fallback: exercise the production AGSL program and all uniforms on native Skia. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk=[35])
class AmbientShaderTest {
    @Test fun nativeProgramCompilesAndRecordsAlbumAndVideo() {
        val shader=AmbientShader()
        val album=AmbientTexture.gradient(Color.Magenta,Color.Blue)
        val frame=requireNotNull(AmbientTexture.fromArgb(IntArray(128*72) {
            if(it%128<64) Color.Red.toArgb() else Color.Cyan.toArgb()
        },128,72,true))
        val node=RenderNode("Candy ambient native")
        node.setPosition(0,0,320,240)
        val canvas=node.beginRecording()
        try {
            shader.draw(canvas,320f,240f,album,album,1f,1f,false,null,null)
            shader.draw(canvas,320f,240f,frame,frame,1f,2f,true,
                Rect(.2f,.2f,.8f,.6f),Rect(.03f,.03f,.97f,.75f))
            val protected=AmbientTuning().with(AmbientOption.VIDEO_PROTECT_TEXT,1f)
                .with(AmbientOption.VIDEO_VIGNETTE,15f).with(AmbientOption.HALO_LUMINANCE_LIMIT,65f)
            shader.draw(canvas,320f,240f,frame,frame,1f,3f,true,
                Rect(.2f,.2f,.8f,.6f),Rect(.03f,.03f,.97f,.75f),protected.style(true),protected.halo())
        } finally { node.endRecording() }
        assertTrue(node.hasDisplayList())
    }
}
