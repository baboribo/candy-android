package dev.ema.musicprototype.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.ema.musicprototype.R
import dev.ema.musicprototype.app.SettingsCategory
import dev.ema.musicprototype.ui.components.*
import dev.ema.musicprototype.ui.icons.AppIcons
import dev.ema.musicprototype.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
internal fun ambientBody(): LazyListScope.() -> Unit {
    // The launcher/dialogs belong to the whole settings detail, not a disposable lazy row.
    val files = rememberAmbientFileActions()
    return {
    item("ambient-master") {
        val settings=LocalGraph.current.settings
        SwitchRow(stringResource(R.string.settings_art_color),stringResource(R.string.settings_art_color_summary),
            settings.artColor.value,Segment.Single){settings.artColor.value=it}
    }
    item("ambient-preview") { AmbientSettingsPreview() }
    item("ambient-files") { AmbientFiles(files) }
    for(group in AmbientGroup.entries) {
        groupGap()
        groupLabel(group.label)
        for(option in AmbientOption.entries.filter { it.group==group }) {
            item("ambient-"+option.name) { AmbientOptionRow(option) }
        }
    }
    note(R.string.settings_motion_note)
    }
}

@Composable
private fun AmbientOptionRow(option: AmbientOption) {
    val settings=LocalGraph.current.settings
    val title=stringResource(option.title)
    val summary=stringResource(option.summary)
    val value=settings.ambientTuning[option]
    if(option.unit==AmbientUnit.SWITCH) {
        SwitchRow(title,summary,value>=.5f,Segment.Single) { settings.setAmbient(option,if(it) 1f else 0f) }
    } else {
        AppValueSlider(title,summary,valueText(option,value),value,option.min..option.max,
            { settings.setAmbient(option,it) },Modifier.padding(horizontal=pageMargin,vertical=Space.s).testTag("ambient-"+option.name))
    }
}

@Composable
private fun valueText(option: AmbientOption,v: Float): String = when(option.unit) {
    AmbientUnit.PERCENT -> stringResource(R.string.ambient_percent,v.toInt())
    AmbientUnit.PASSES -> stringResource(R.string.ambient_passes,v.toInt())
    AmbientUnit.MS -> stringResource(R.string.ambient_ms,v.toInt())
    AmbientUnit.FPS -> stringResource(R.string.ambient_fps,v.toInt())
    AmbientUnit.PX -> stringResource(R.string.ambient_px,v.toInt())
    else -> String.format(Locale.ROOT,"%.3f",v).trimEnd('0').trimEnd('.')
}

@Composable
private fun AmbientSettingsPreview() {
    val settings=LocalGraph.current.settings
    val tuning=settings.ambientTuning
    var video by rememberSaveable { mutableStateOf(false) }
    val w=128; val h=if(video) 72 else 128
    val pixels=remember(video) {
        IntArray(w*h){i->
            val x=(i%w).toFloat()/w
            val y=(i/w).toFloat()/h
            val top=lerp(Color(0xffde885e),Color(0xff90c8ff),x)
            val bottom=lerp(Color(0xff683ea2),Color(0xff25655f),x)
            lerp(top,bottom,y).toArgb()
        }
    }
    val bitmap=remember(pixels){ Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888).asImageBitmap() }
    val config=tuning.preprocess(video)
    var texture by remember(video){ mutableStateOf<AmbientTexture?>(null) }
    LaunchedEffect(pixels,config) {
        texture=withContext(Dispatchers.Default){ AmbientTexture.fromArgb(pixels,w,h,video,config) }
    }
    Column(Modifier.fillMaxWidth().padding(pageMargin),verticalArrangement=Arrangement.spacedBy(Space.s)) {
        Text(stringResource(R.string.ambient_preview),style=AppType.titleS)
        Text(stringResource(R.string.ambient_preview_summary),style=AppType.bodyS,color=AppColors.textSecondary)
        Row(horizontalArrangement=Arrangement.spacedBy(Space.s)) {
            AppChip(stringResource(R.string.ambient_preview_album),!video,{video=false},Modifier.testTag("ambient-preview-album"))
            AppChip(stringResource(R.string.ambient_preview_video),video,{video=true},Modifier.testTag("ambient-preview-video"))
        }
        BoxWithConstraints(Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(Radius.l)).testTag("ambient-settings-preview")) {
            val aspect=if(video) 16f/9f else 1f
            val mediaW=minOf(maxWidth*.66f,maxHeight*.50f*aspect)
            val mediaH=mediaW/aspect
            val top=maxHeight*.12f
            val left=(maxWidth-mediaW)/2
            val bounds=Rect(left.value/maxWidth.value,top.value/maxHeight.value,
                (left+mediaW).value/maxWidth.value,(top+mediaH).value/maxHeight.value)
            AmbientBackdrop(texture,Modifier.fillMaxSize().testTag(if(texture==null) "ambient-preview-loading" else "ambient-preview-ready"),bounds,settings.artColor.value,video,
                animateAlbum=true,videoHaloBounds=if(video) Rect(0f,0f,1f,.76f) else null,tuning=tuning)
            Image(bitmap,null,Modifier.offset(x=left,y=top).size(mediaW,mediaH).clip(RoundedCornerShape(Radius.l)))
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal=Space.xl)) {
                Text("Candy",style=AppType.titleM,color=AppColors.textPrimary)
                Playhead(.45f,{}, {},enabled=false,trackColor=AppColors.ambientTrack)
            }
        }
    }
}

private data class AmbientFileActions(val busy: Boolean,val export: ()->Unit,val reset: ()->Unit)

@Composable
private fun rememberAmbientFileActions(): AmbientFileActions {
    val graph=LocalGraph.current
    val settings=graph.settings
    val context=LocalContext.current.applicationContext
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    var result by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var reset by rememberSaveable { mutableStateOf(false) }
    val launcher=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){ uri ->
        val snapshot=pending
        if(uri==null||snapshot==null) pending=null
        else graph.scope.launch {
            // After the user selects a destination, finish that write even if the page
            // is navigated away from. Never read a newer preset in place of this snapshot.
            val saved=withContext(Dispatchers.IO) {
                runCatching {
                    requireNotNull(context.contentResolver.openOutputStream(uri,"wt")).use {
                        it.write(snapshot.toByteArray(Charsets.UTF_8))
                    }
                }.isSuccess
            }
            pending=null
            result=saved
        }
    }
    if(reset) AppMessageDialog(stringResource(R.string.ambient_reset),stringResource(R.string.ambient_reset_message),
        stringResource(R.string.ambient_confirm),{settings.resetAmbient();reset=false},{reset=false},
        stringResource(R.string.ambient_cancel),kind=AppDialogKind.CONFIRM)
    result?.let { ok ->
        AppMessageDialog(stringResource(R.string.ambient_export),
            stringResource(if(ok) R.string.ambient_export_ok else R.string.ambient_export_error),
            stringResource(R.string.ambient_confirm),{result=null},{result=null},
            kind=if(ok) AppDialogKind.NOTICE else AppDialogKind.ERROR)
    }
    return AmbientFileActions(pending!=null,{
        if(pending==null) {
            pending=settings.exportAmbientJson()
            try { launcher.launch("candy-ambient.json") } catch (_: RuntimeException) {
                pending=null;result=false
            }
        }
    },{ reset=true })
}

@Composable
private fun AmbientFiles(actions: AmbientFileActions) {
    Column(Modifier.fillMaxWidth().padding(pageMargin),verticalArrangement=Arrangement.spacedBy(Space.s)) {
        Text(stringResource(R.string.ambient_export_summary),style=AppType.bodyS,color=AppColors.textSecondary)
        AppButton(stringResource(R.string.ambient_export),actions.export,
            Modifier.fillMaxWidth().testTag("ambient-export"),enabled=!actions.busy,icon=AppIcons.Download)
        AppOutlineButton(stringResource(R.string.ambient_reset),actions.reset,Modifier.fillMaxWidth())
    }
}

@Composable
internal fun ambientSearchRows(): List<SettingRow> {
    val category=stringResource(R.string.settings_ambient)
    val rows=AmbientOption.entries.map { option ->
        SettingRow(category,stringResource(option.group.label),stringResource(option.title),
            stringResource(option.summary),SettingsCategory.AMBIENT)
    }
    return rows+SettingRow(category,null,stringResource(R.string.ambient_export),
        stringResource(R.string.ambient_export_summary),SettingsCategory.AMBIENT)
}

private val AmbientGroup.label: Int get()=when(this){
    AmbientGroup.ALBUM -> R.string.ambient_group_album
    AmbientGroup.VIDEO -> R.string.ambient_group_video
    AmbientGroup.HALO -> R.string.ambient_group_halo
    AmbientGroup.AUDIO -> R.string.ambient_group_audio
    AmbientGroup.PERFORMANCE -> R.string.ambient_group_performance
}
private val AmbientOption.title: Int get()=when(this){
    AmbientOption.ALBUM_ENABLED -> R.string.ambient_album_enabled
    AmbientOption.ALBUM_OPACITY -> R.string.ambient_album_opacity
    AmbientOption.ALBUM_BLUR -> R.string.ambient_album_blur
    AmbientOption.ALBUM_WARP -> R.string.ambient_album_warp
    AmbientOption.ALBUM_SPEED -> R.string.ambient_album_speed
    AmbientOption.ALBUM_SATURATION -> R.string.ambient_album_saturation
    AmbientOption.ALBUM_DITHER -> R.string.ambient_album_dither
    AmbientOption.ALBUM_SCALE -> R.string.ambient_album_scale
    AmbientOption.ALBUM_TINT -> R.string.ambient_album_tint
    AmbientOption.ALBUM_BRIGHTNESS -> R.string.ambient_album_brightness
    AmbientOption.ALBUM_LUMINANCE_LIMIT -> R.string.ambient_album_luminance_limit
    AmbientOption.ALBUM_VIGNETTE -> R.string.ambient_album_vignette
    AmbientOption.ALBUM_PROTECT_TEXT -> R.string.ambient_album_protect_text
    AmbientOption.ALBUM_TRANSITION -> R.string.ambient_album_transition
    AmbientOption.VIDEO_ENABLED -> R.string.ambient_video_enabled
    AmbientOption.VIDEO_OPACITY -> R.string.ambient_video_opacity
    AmbientOption.VIDEO_BLUR -> R.string.ambient_video_blur
    AmbientOption.VIDEO_WARP -> R.string.ambient_video_warp
    AmbientOption.VIDEO_SPEED -> R.string.ambient_video_speed
    AmbientOption.VIDEO_SATURATION -> R.string.ambient_video_saturation
    AmbientOption.VIDEO_DITHER -> R.string.ambient_video_dither
    AmbientOption.VIDEO_SCALE -> R.string.ambient_video_scale
    AmbientOption.VIDEO_TINT -> R.string.ambient_video_tint
    AmbientOption.VIDEO_BRIGHTNESS -> R.string.ambient_video_brightness
    AmbientOption.VIDEO_LUMINANCE_LIMIT -> R.string.ambient_video_luminance_limit
    AmbientOption.VIDEO_VIGNETTE -> R.string.ambient_video_vignette
    AmbientOption.VIDEO_PROTECT_TEXT -> R.string.ambient_video_protect_text
    AmbientOption.VIDEO_RESPONSE -> R.string.ambient_video_response
    AmbientOption.HALO_ENABLED -> R.string.ambient_halo_enabled
    AmbientOption.HALO_OPACITY -> R.string.ambient_halo_opacity
    AmbientOption.HALO_BLUR -> R.string.ambient_halo_blur
    AmbientOption.HALO_SCALE -> R.string.ambient_halo_scale
    AmbientOption.HALO_BRIGHTNESS -> R.string.ambient_halo_brightness
    AmbientOption.HALO_LUMINANCE_LIMIT -> R.string.ambient_halo_luminance_limit
    AmbientOption.ALBUM_BEAT -> R.string.ambient_album_beat
    AmbientOption.VIDEO_BEAT -> R.string.ambient_video_beat
    AmbientOption.BEAT_THRESHOLD -> R.string.ambient_beat_threshold
    AmbientOption.ALBUM_BEAT_SPEED -> R.string.ambient_album_beat_speed
    AmbientOption.ALBUM_BEAT_ZOOM -> R.string.ambient_album_beat_zoom
    AmbientOption.VIDEO_BEAT_SPEED -> R.string.ambient_video_beat_speed
    AmbientOption.VIDEO_BEAT_ZOOM -> R.string.ambient_video_beat_zoom
    AmbientOption.BEAT_ATTACK -> R.string.ambient_beat_attack
    AmbientOption.BEAT_RELEASE -> R.string.ambient_beat_release
    AmbientOption.VIDEO_SAMPLE_WIDTH -> R.string.ambient_video_sample_width
    AmbientOption.VIDEO_FPS -> R.string.ambient_video_fps
    AmbientOption.RENDER_FPS -> R.string.ambient_render_fps
}
private val AmbientOption.summary: Int get()=when(this){
    AmbientOption.ALBUM_ENABLED -> R.string.ambient_album_enabled_summary
    AmbientOption.ALBUM_OPACITY -> R.string.ambient_album_opacity_summary
    AmbientOption.ALBUM_BLUR -> R.string.ambient_album_blur_summary
    AmbientOption.ALBUM_WARP -> R.string.ambient_album_warp_summary
    AmbientOption.ALBUM_SPEED -> R.string.ambient_album_speed_summary
    AmbientOption.ALBUM_SATURATION -> R.string.ambient_album_saturation_summary
    AmbientOption.ALBUM_DITHER -> R.string.ambient_album_dither_summary
    AmbientOption.ALBUM_SCALE -> R.string.ambient_album_scale_summary
    AmbientOption.ALBUM_TINT -> R.string.ambient_album_tint_summary
    AmbientOption.ALBUM_BRIGHTNESS -> R.string.ambient_album_brightness_summary
    AmbientOption.ALBUM_LUMINANCE_LIMIT -> R.string.ambient_album_luminance_limit_summary
    AmbientOption.ALBUM_VIGNETTE -> R.string.ambient_album_vignette_summary
    AmbientOption.ALBUM_PROTECT_TEXT -> R.string.ambient_album_protect_text_summary
    AmbientOption.ALBUM_TRANSITION -> R.string.ambient_album_transition_summary
    AmbientOption.VIDEO_ENABLED -> R.string.ambient_video_enabled_summary
    AmbientOption.VIDEO_OPACITY -> R.string.ambient_video_opacity_summary
    AmbientOption.VIDEO_BLUR -> R.string.ambient_video_blur_summary
    AmbientOption.VIDEO_WARP -> R.string.ambient_video_warp_summary
    AmbientOption.VIDEO_SPEED -> R.string.ambient_video_speed_summary
    AmbientOption.VIDEO_SATURATION -> R.string.ambient_video_saturation_summary
    AmbientOption.VIDEO_DITHER -> R.string.ambient_video_dither_summary
    AmbientOption.VIDEO_SCALE -> R.string.ambient_video_scale_summary
    AmbientOption.VIDEO_TINT -> R.string.ambient_video_tint_summary
    AmbientOption.VIDEO_BRIGHTNESS -> R.string.ambient_video_brightness_summary
    AmbientOption.VIDEO_LUMINANCE_LIMIT -> R.string.ambient_video_luminance_limit_summary
    AmbientOption.VIDEO_VIGNETTE -> R.string.ambient_video_vignette_summary
    AmbientOption.VIDEO_PROTECT_TEXT -> R.string.ambient_video_protect_text_summary
    AmbientOption.VIDEO_RESPONSE -> R.string.ambient_video_response_summary
    AmbientOption.HALO_ENABLED -> R.string.ambient_halo_enabled_summary
    AmbientOption.HALO_OPACITY -> R.string.ambient_halo_opacity_summary
    AmbientOption.HALO_BLUR -> R.string.ambient_halo_blur_summary
    AmbientOption.HALO_SCALE -> R.string.ambient_halo_scale_summary
    AmbientOption.HALO_BRIGHTNESS -> R.string.ambient_halo_brightness_summary
    AmbientOption.HALO_LUMINANCE_LIMIT -> R.string.ambient_halo_luminance_limit_summary
    AmbientOption.ALBUM_BEAT -> R.string.ambient_album_beat_summary
    AmbientOption.VIDEO_BEAT -> R.string.ambient_video_beat_summary
    AmbientOption.BEAT_THRESHOLD -> R.string.ambient_beat_threshold_summary
    AmbientOption.ALBUM_BEAT_SPEED -> R.string.ambient_album_beat_speed_summary
    AmbientOption.ALBUM_BEAT_ZOOM -> R.string.ambient_album_beat_zoom_summary
    AmbientOption.VIDEO_BEAT_SPEED -> R.string.ambient_video_beat_speed_summary
    AmbientOption.VIDEO_BEAT_ZOOM -> R.string.ambient_video_beat_zoom_summary
    AmbientOption.BEAT_ATTACK -> R.string.ambient_beat_attack_summary
    AmbientOption.BEAT_RELEASE -> R.string.ambient_beat_release_summary
    AmbientOption.VIDEO_SAMPLE_WIDTH -> R.string.ambient_video_sample_width_summary
    AmbientOption.VIDEO_FPS -> R.string.ambient_video_fps_summary
    AmbientOption.RENDER_FPS -> R.string.ambient_render_fps_summary
}
