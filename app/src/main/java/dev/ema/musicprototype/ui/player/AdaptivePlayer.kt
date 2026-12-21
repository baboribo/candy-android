package dev.ema.musicprototype.ui.player

import androidx.compose.animation.core.AnimationVector4D
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateValueAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.ema.musicprototype.R
import dev.ema.musicprototype.app.PlayerSide
import dev.ema.musicprototype.playback.PlayerModel
import dev.ema.musicprototype.ui.components.AppChip
import dev.ema.musicprototype.ui.components.AppIconButton
import dev.ema.musicprototype.ui.icons.AppIcons
import dev.ema.musicprototype.ui.theme.*
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Geometry in dp inside safe drawing. The elements are persistent, not separate screens.
 * No animation reads detached lookahead coordinates during an external Fold resize.
 */
internal data class PlayerGeometry(
    val panel: Rect, val artworkArea: Rect, val art: Rect, val title: Rect,
    val seek: Rect, val transport: Rect, val actions: Rect, val bar: Rect, val tabs: Rect,
    val showMedia: Boolean, val showTitle: Boolean, val showActions: Boolean,
    val showTabs: Boolean, val narrowPanel: Boolean,
) {
    val slots get() = listOf(panel, artworkArea, art, title, seek, transport, actions, bar, tabs)
}

private fun rectangle(x: Float, y: Float, w: Float, h: Float) =
    Rect(x,y,x+w.coerceAtLeast(0f),y+h.coerceAtLeast(0f))

internal fun playerGeometry(w: Float, h: Float, wide: Boolean, side: PlayerSide, aspect: Float,
    fontScale: Float = 1f, controlsHidden: Boolean = false): PlayerGeometry {
    val x = Space.xl.value
    val m = Space.m.value
    val gap = Space.l.value
    val bottom = Space.xl.value
    val top = if (wide) Size.touch.value else Size.touch.value + Space.l.value
    val split = w / 2f
    val opened = side != PlayerSide.NONE
    val compactLyrics = !wide && side == PlayerSide.LYRICS
    val compactQueue = !wide && side == PlayerSide.QUEUE
    val standard = (Size.touch*2 + Size.transportSkipTouch*2 + Size.play).value
    val narrowPanel = wide && opened && split - 2*x < standard
    val horizontalSolo = wide && !opened && split - 3*x >= standard
    val panelOnLeft = wide && opened
    val rightX = if (panelOnLeft) split + x else if (horizontalSolo) split + x else x
    val rightW = if (panelOnLeft) split - 2*x else if (horizontalSolo) split - 3*x else minOf(w-2*x, if(wide) 520f-2*x else w)
    val contentX = if(wide && !opened && !horizontalSolo) (w-rightW)/2 else rightX
    val transportW = if (narrowPanel) minOf(w-2*x, 520f-2*x) else rightW
    val transportX = if (narrowPanel) (w-transportW)/2 else contentX
    val metadataH = maxOf(Size.touch.value, (AppType.titleL.lineHeight.value + AppType.body.lineHeight.value)*fontScale)
    val seekH = Size.touch.value + AppType.label.lineHeight.value*fontScale
    val transportH = when {
        transportW >= standard -> Size.play.value + m + gap
        transportW >= (Size.touch*4+Size.play).value -> Size.play.value + 2*Space.s.value
        else -> Size.play.value + Size.touch.value + Space.xs.value + 2*Space.s.value
    }
    val actionsH = if (narrowPanel) 0f else Size.touch.value + if (wide) 0f else 2*gap
    val areaBottom = if (wide) (h-bottom).coerceAtLeast(top) else h
    val showControls = !(compactLyrics && controlsHidden)
    val controlBottom = if (showControls) areaBottom else h + actionsH + transportH + seekH
    val actionsY = controlBottom-actionsH
    val transportY = actionsY-transportH
    val seekY = transportY-seekH
    val titleY = seekY-gap-metadataH
    var area = rectangle(contentX,top,rightW,(titleY-top).coerceAtLeast(0f))
    var art = rectangle(0f,0f,0f,0f)
    var title = rectangle(contentX,titleY,rightW,metadataH)
    var seek = rectangle(transportX,seekY,transportW,seekH)
    var transport = rectangle(transportX,transportY,transportW,transportH)
    var actions = rectangle(contentX,actionsY,rightW,actionsH)
    var panel = rectangle(-split,top,split,h-top)
    val bar = rectangle(if(panelOnLeft) split else 0f,0f,if(panelOnLeft) split else w,top)
    val tabs = rectangle(x,0f,(split-2*x).coerceAtLeast(0f),top)
    fun fitted(rect: Rect, inset: Float, cap: Float = Size.playerArtMax.value): Rect {
        val innerW = (rect.width-2*inset).coerceAtLeast(0f)
        val innerH = (rect.height-2*inset).coerceAtLeast(0f)
        val aw = minOf(innerW,innerH*aspect,if(aspect>1f) innerW else cap)
        val ah = aw/aspect
        return rectangle(rect.center.x-aw/2,rect.center.y-ah/2,aw,ah)
    }
    when {
        horizontalSolo -> {
            // Fold8 measured 870×657: equal columns, 48dp to artwork and right content.
            area = rectangle(x,top,split-x,areaBottom-top)
            art = fitted(area,x)
            val groupH = metadataH + Space.xxl.value + seekH + transportH + gap + actionsH
            val start = top + ((areaBottom-top-groupH)/2).coerceAtLeast(0f)
            title=rectangle(contentX,start,rightW,metadataH)
            seek=rectangle(contentX,start+metadataH+Space.xxl.value,rightW,seekH)
            transport=rectangle(contentX,seek.bottom,rightW,transportH)
            actions=rectangle(contentX,transport.bottom+gap,rightW,actionsH)
        }
        panelOnLeft -> {
            panel = rectangle(if(side==PlayerSide.QUEUE) Space.s.value else x,top,
                split-2*(if(side==PlayerSide.QUEUE) Space.s.value else x),
                (if(narrowPanel) seekY else h)-top)
            val rightBottom = if(narrowPanel) seekY else titleY
            if(narrowPanel) title=rectangle(contentX,(rightBottom-metadataH-gap).coerceAtLeast(top),rightW,metadataH)
            area=rectangle(contentX,top,rightW,title.top-top)
            art=fitted(area,if(narrowPanel) Space.s.value else x)
        }
        compactQueue -> {
            panel=rectangle(Space.s.value,top,w-2*Space.s.value,seekY-top)
            area=rectangle(0f,0f,0f,0f)
            title=rectangle(contentX,top,rightW,metadataH)
        }
        compactLyrics -> {
            val headerH=maxOf(56f, (AppType.titleM.lineHeight.value+AppType.body.lineHeight.value)*fontScale)
            val headerW= minOf(headerH*aspect,rightW/3f)
            art=rectangle(contentX,top+(headerH-headerW/aspect)/2,headerW,headerW/aspect)
            area=art
            title=rectangle(contentX+headerW+m,top,rightW-headerW-m,headerH)
            panel=rectangle(contentX,top+headerH,rightW,(if(showControls) seekY else h)-(top+headerH))
        }
        else -> art=fitted(area,if(wide) x else 0f)
    }
    // Reserve the entire media column for video spill, not just the inset art box.
    // The halo is still vertically bounded above metadata and never crosses a panel.
    val glowArea = when {
        compactQueue || compactLyrics -> area
        horizontalSolo -> rectangle(0f,area.top,split,area.height)
        panelOnLeft -> rectangle(split,area.top,w-split,area.height)
        else -> rectangle(0f,area.top,w,area.height)
    }
    return PlayerGeometry(panel,glowArea,art,title,seek,transport,actions,bar,tabs,!compactQueue,!compactQueue,
        !narrowPanel,wide&&opened,narrowPanel)
}

private val rectConverter = TwoWayConverter<Rect, AnimationVector4D>(
    convertToVector = { AnimationVector4D(it.left,it.top,it.right,it.bottom) },
    convertFromVector = { Rect(it.v1,it.v2,it.v3,it.v4) },
)

/** Each child has one identity for the lifetime of the full player. Only numeric target bounds
 * change across cover/inner and panel selection. No duplicate video view or transport is created.
 */
@Composable
internal fun AdaptivePlayer(
    player: PlayerModel, side: PlayerSide, wide: Boolean, queueScroll: LazyListState,
    lyricsViewport: LyricsViewportState, lyricSession: PlayerLyricsSession,
    selectSide: (PlayerSide)->Unit, toggleSide: (PlayerSide)->Unit, showCompactLyrics: Boolean,
    collapse: ()->Unit, openMenu: ()->Unit, openTimer: ()->Unit, modifier: Modifier = Modifier,
) {
    val compactLyrics = !wide && side==PlayerSide.LYRICS
    var hidden by remember(compactLyrics) { mutableStateOf(false) }
    var touches by remember { mutableIntStateOf(0) }
    LaunchedEffect(compactLyrics,hidden,touches) {
        if(compactLyrics && !hidden) { delay(3_000); hidden=true }
    }
    val compact by animateFloatAsState(if(compactLyrics) 1f else 0f,motionMedium(),label="headerType")
    val aspect by animateFloatAsState(if(player.isShowingVideo) VIDEO_ASPECT else 1f,motionMedium(),label="mediaAspect")
    val ambient=LocalPlayerAmbient.current
    val density=LocalDensity.current
    BoxWithConstraints(modifier.fillMaxSize().clipToBounds()) {
        val g=playerGeometry(maxWidth.value,maxHeight.value,wide,side,aspect,density.fontScale,hidden)
        val spec=motionMedium<Rect>()
        // Fixed number and order of slots; no state migration when the layout changes.
        val bounds=g.slots.mapIndexed { index,target ->
            key(index) { animateValueAsState(target,rectConverter,spec,label="playerSlot$index") }
        }
        val observeTouches=Modifier.pointerInput(Unit) {
            awaitPointerEventScope { while(true) { awaitPointerEvent(PointerEventPass.Initial); touches++ } }
        }
        Layout(content={
            Box(Modifier.fillMaxSize().clipToBounds().testTag("player-side-pane")) {
                when(side) {
                    PlayerSide.QUEUE -> Column(Modifier.fillMaxSize()) {
                        QueueHeader(player,openTimer,showTimer=!g.narrowPanel)
                        QueueList(player,Modifier.weight(1f).fillMaxWidth(),state=queueScroll)
                    }
                    PlayerSide.LYRICS -> {
                        LyricsView(player,Modifier.fillMaxSize(),buttonsAbove=if(hidden&&compactLyrics) 96.dp else 0.dp,
                            viewportState=lyricsViewport,session=lyricSession) { if(compactLyrics) hidden=true }
                        if(hidden&&compactLyrics) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(96.dp)
                            .clickable(onClickLabel=stringResource(R.string.show_controls),indication=null,interactionSource=null){hidden=false})
                    }
                    PlayerSide.NONE -> Unit
                }
                if(side!=PlayerSide.NONE) PlayerSnackbar(Modifier.align(Alignment.BottomCenter))
            }
            Box(Modifier.fillMaxSize().ambientBounds(ambient,AmbientBoundsSlot.GLOW)) {
                if(side==PlayerSide.NONE) PlayerSnackbar(Modifier.align(Alignment.BottomCenter))
            }
            Box(Modifier.fillMaxSize().testTag("player-media")) {
                if(g.showMedia) NowPlayingArt(player,{compact},Modifier.fillMaxSize())
            }
            Box(Modifier.fillMaxSize().testTag("player-metadata"),contentAlignment=Alignment.Center) {
                if(g.showTitle) TitleRow(player,{compact},Modifier.fillMaxWidth())
            }
            Column(Modifier.fillMaxSize().then(observeTouches).testTag("player-seek")) { Position(player) }
            Box(Modifier.fillMaxSize().then(observeTouches).testTag("player-transport")) { Transport(player) }
            Box(Modifier.fillMaxSize().then(observeTouches).testTag("player-actions")) {
                if(g.showActions) PlayerPanelActions(player,side,toggleSide,openTimer,showLyrics=wide||showCompactLyrics)
            }
            Box(Modifier.fillMaxSize().testTag("player-topbar"),contentAlignment=Alignment.Center) {
                PlayerTopBar(player,collapse,openMenu)
            }
            Row(Modifier.fillMaxSize().testTag("player-pane-tabs"),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(Space.s)) {
                if(g.showTabs) {
                    AppChip(stringResource(R.string.lyrics),side==PlayerSide.LYRICS,{selectSide(PlayerSide.LYRICS)},raisedColor=AppColors.bgRaisedTranslucent)
                    AppChip(stringResource(R.string.player_queue),side==PlayerSide.QUEUE,{selectSide(PlayerSide.QUEUE)},raisedColor=AppColors.bgRaisedTranslucent)
                    if(g.narrowPanel) { Spacer(Modifier.weight(1f));AppIconButton(AppIcons.X,stringResource(R.string.close_player_panel),{selectSide(PlayerSide.NONE)}) }
                }
            }
        },modifier=Modifier.fillMaxSize()) { measurables,constraints ->
            val width=constraints.maxWidth
            val height=constraints.maxHeight
            val measured=measurables.mapIndexed { index,m ->
                val r=bounds[index].value
                var ww=r.width.dp.roundToPx().coerceIn(0,width)
                val hh=r.height.dp.roundToPx().coerceIn(0,height)
                // Keep a single-row transport target while the device changes width.
                if(index==5 && g.transport.width>=(Size.touch*2+Size.transportSkipTouch*2+Size.play).value)
                    ww=ww.coerceAtLeast(minOf(width,(Size.touch*2+Size.transportSkipTouch*2+Size.play).roundToPx()))
                val xx=r.left.dp.roundToPx().let { if(index==0) it else it.coerceIn(0,(width-ww).coerceAtLeast(0)) }
                val yy=r.top.dp.roundToPx()
                Triple(m.measure(Constraints.fixed(ww,hh)),xx,yy)
            }
            layout(width,height) { measured.forEach { (placeable,x,y) -> placeable.place(x,y) } }
        }
    }
}
