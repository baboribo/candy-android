package dev.ema.musicprototype.catalog

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.ema.musicprototype.ui.components.*
import dev.ema.musicprototype.ui.theme.*

/** Real spatial fixture images exercise the same texture renderer; not decoded video. */
@Composable
internal fun AmbientCatalog() {
    var sample by remember { mutableStateOf("Album") }
    var enabled by remember { mutableStateOf(true) }
    var moving by remember { mutableStateOf(true) }
    var protect by remember { mutableStateOf(false) }
    val video = sample == "Video sample"
    val n = 128
    val h = if(video) 72 else n
    val pixels = remember(video) {
        IntArray(n*h) { i ->
            val x=(i%n).toFloat()/n
            val y=(i/n).toFloat()/h
            val color=if(video) {
                // A continuous pale top edge and real warm/cool regions, not point lights.
                if(y<.22f) lerp(Color(0xfffff2db),Color(0xffd6efff),x)
                else if(x<.43f) lerp(Color(0xfffa665e),Color(0xffffd794),y)
                else lerp(Color(0xff78baff),Color(0xff267b98),y)
            } else {
                val a=lerp(Color(0xff9655ea),Color(0xfff27b5d),x)
                val b=lerp(Color(0xff375cde),Color(0xff20c7b2),x)
                lerp(a,b,y)
            }
            color.toArgb()
        }
    }
    val texture = remember(pixels,video) { AmbientTexture.fromArgb(pixels,n,h,video) }
    val picture = remember(pixels) { Bitmap.createBitmap(pixels,n,h,Bitmap.Config.ARGB_8888).asImageBitmap() }
    Text("Ambient lighting", style = AppType.titleM, color = AppColors.textPrimary)
    Text("Synthetic media textures · not live video", style = AppType.bodyS, color = AppColors.textSecondary)
    Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        listOf("Album","Video sample","Fallback").forEach { name ->
            AppChip(name, sample == name, { sample = name })
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Space.m), verticalAlignment = Alignment.CenterVertically) {
        Text("Enabled", style = AppType.body)
        AppSwitch(enabled,{enabled=it},modifier=Modifier.testTag("ambient-enabled"))
        Text("Motion", style = AppType.body)
        AppSwitch(moving,{moving=it},modifier=Modifier.testTag("ambient-motion"))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Space.m),verticalAlignment=Alignment.CenterVertically) {
        Text("Protect text",style=AppType.body)
        AppSwitch(protect,{protect=it},modifier=Modifier.testTag("ambient-protect"))
    }
    val tuning=AmbientTuning()
        .with(AmbientOption.ALBUM_PROTECT_TEXT,if(protect) 1f else 0f)
        .with(AmbientOption.VIDEO_PROTECT_TEXT,if(protect) 1f else 0f)
    BoxWithConstraints(Modifier.fillMaxWidth().height(380.dp).clip(RoundedCornerShape(Radius.l)).testTag("ambient-example")) {
        val aspect=if(video) 16f/9f else 1f
        val mediaW=minOf(maxWidth*.64f,maxHeight*.46f*aspect)
        val mediaH=mediaW/aspect
        val top=maxHeight*.14f
        val left=(maxWidth-mediaW)/2
        val bounds=Rect(left.value/maxWidth.value,top.value/maxHeight.value,
            (left+mediaW).value/maxWidth.value,(top+mediaH).value/maxHeight.value)
        AmbientBackdrop(if(sample=="Fallback") null else texture,Modifier.fillMaxSize(),bounds,
            enabled=enabled,video=video,animateAlbum=moving,
            videoHaloBounds=if(video) Rect(.03f,.01f,.97f,.64f) else null,tuning=tuning)
        Image(picture,contentDescription=if(video) "Frame sample" else "Album sample",
            modifier=Modifier.offset(x=left,y=top).size(mediaW,mediaH).clip(RoundedCornerShape(Radius.l)))
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal=Space.xl,vertical=Space.s),
            horizontalAlignment=Alignment.CenterHorizontally) {
            Text("Media title", style=AppType.titleL,color=AppColors.textPrimary)
            Text("Artist · readable secondary text",style=AppType.body,color=AppColors.ambientTextSecondary)
            Playhead(.42f,{}, {},trackColor=AppColors.ambientTrack)
        }
    }
}
