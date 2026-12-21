@file:OptIn(ExperimentalMaterial3Api::class)

package dev.ema.musicprototype.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.clearAndSetSemantics
import kotlinx.coroutines.isActive
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.ema.musicprototype.ui.LocalSnackbarHost
import dev.ema.musicprototype.ui.components.LocalGraph
import dev.ema.musicprototype.ui.components.removeQueueTrack
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import dev.ema.musicprototype.R
import dev.ema.musicprototype.domain.LibraryCategory
import dev.ema.musicprototype.domain.QueueItem
import dev.ema.musicprototype.domain.QueueSource
import dev.ema.musicprototype.domain.Route
import dev.ema.musicprototype.playback.PlayerModel
import dev.ema.musicprototype.playback.RepeatMode
import dev.ema.musicprototype.ui.components.AppIconButton
import dev.ema.musicprototype.ui.components.AppListRow
import dev.ema.musicprototype.ui.components.AppOutlineButton
import dev.ema.musicprototype.ui.components.AppProgress
import dev.ema.musicprototype.ui.components.AppInlineStatus
import dev.ema.musicprototype.ui.components.AppInlineLayout
import dev.ema.musicprototype.ui.components.ArtworkImage
import dev.ema.musicprototype.ui.components.label
import dev.ema.musicprototype.ui.components.segment
import dev.ema.musicprototype.ui.icons.AppIcons
import dev.ema.musicprototype.ui.navigation.LocalNavigator
import dev.ema.musicprototype.ui.state.isNearEnd
import dev.ema.musicprototype.ui.theme.AppColors
import dev.ema.musicprototype.ui.theme.AppType
import dev.ema.musicprototype.ui.theme.Radius
import dev.ema.musicprototype.ui.theme.Size
import dev.ema.musicprototype.ui.theme.Space

@Composable
internal fun QueueHeader(player: PlayerModel,openTimer: () -> Unit,showTimer: Boolean=true) {
    val source = player.queueSource
    val navigator = LocalNavigator.current
    val destination = when (source) {
        is QueueSource.Page -> source.destination
        is QueueSource.ArtistSongs -> source.artistId?.let { Route.ArtistPage(it) }
        QueueSource.LibrarySongs -> Route.LibraryPage(LibraryCategory.SONGS)
        else -> null
    }
    val open = if (destination != null) Modifier.clickable(
        onClickLabel = stringResource(R.string.open_queue_source),
    ) { navigator.navigate(destination) } else Modifier
    Row(
        Modifier.fillMaxWidth().segment(Space.l).heightIn(min = Size.row),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier.weight(1f).heightIn(min = Size.touch).then(open).padding(vertical = Space.s),
            horizontalAlignment = Alignment.Start,
        ) {
            Text(stringResource(R.string.playing_from), style = AppType.label, color = AppColors.ambientTextSecondary,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(
                    source?.label() ?: stringResource(R.string.queue_source_unknown),
                    style = AppType.titleM, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (destination != null) Icon(AppIcons.ChevronRight, null, Modifier.size(Space.l))
            }
        }
        // These are the same controls as transport, not a second independent playback state.
        // Distinct accessibility labels disambiguate the two visible sets.
        AppIconButton(AppIcons.Shuffle, stringResource(R.string.queue_shuffle), player::toggleShuffle,
            modifier = Modifier.semantics { toggleableState = ToggleableState(player.isShuffling) },
            tint = if (player.isShuffling) AppColors.accent else AppColors.ambientMuted)
        val repeat = player.repeatMode
        val repeatState = stringResource(when (repeat) {
            RepeatMode.OFF -> R.string.repeat_off
            RepeatMode.ALL -> R.string.repeat_all
            RepeatMode.ONE -> R.string.repeat_one
        })
        AppIconButton(if (repeat == RepeatMode.ONE) AppIcons.Repeat1 else AppIcons.Repeat,
            stringResource(R.string.queue_repeat), player::toggleRepeat,
            modifier = Modifier.semantics { stateDescription = repeatState },
            tint = if (repeat == RepeatMode.OFF) AppColors.ambientMuted else AppColors.accent)
        if(showTimer) SleepTimerButton(player,openTimer,inQueue=true)
    }
}

/** The current entry and actual upcoming groups in one scroll region. Past rows never appear. */
@Composable
internal fun QueueList(
    player: PlayerModel,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
) {
    val nearEnd by remember(state) { derivedStateOf { state.isNearEnd() } }
    LaunchedEffect(player, nearEnd) { if (nearEnd) player.loadMoreQueue() }
    val current = player.currentItem
    val groups = player.upcomingGroups
    val graph = LocalGraph.current
    val context = LocalContext.current
    val snacks = LocalSnackbarHost.current
    val drag = remember(state, current?.id, player.queueSource) { QueueDrag(state, player) }
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val edge = with(density) { Size.touch.toPx() }
    val handleInset = with(density) { Space.l.toPx() }
    val maxSpeed = with(density) { 600.dp.toPx() }
    fun remove(id: String) = removeQueueTrack(graph, snacks, context, id)
    DisposableEffect(drag) { onDispose { drag.cancel() } }
    LaunchedEffect(drag, drag.id, edge, maxSpeed) {
        if (drag.id == null) return@LaunchedEffect
        var previous = withFrameNanos { it }
        while (isActive && drag.id != null) {
            val now = withFrameNanos { it }
            if (!drag.valid()) { drag.cancel(); break }
            val dt = ((now - previous) / 1_000_000_000f).coerceIn(0f, .05f)
            previous = now
            val distance = drag.edgeVelocity(edge, maxSpeed) * dt
            if (abs(distance) > .01f) state.scrollBy(distance)
            drag.refreshTarget()
        }
    }
    // The pointer owner lives on the viewport, never on a lazy row. A row can
    // leave composition during edge scrolling without losing the active finger.
    Box(modifier.clipToBounds().pointerInput(drag, rtl, handleInset, edge) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val startX = if (rtl) down.position.x else size.width - down.position.x
            if (startX !in handleInset..(handleInset + edge)) return@awaitEachGesture
            val key = drag.keyAt(down.position.y) ?: return@awaitEachGesture
            if (!drag.canStart(key)) return@awaitEachGesture
            down.consume()
            val startY = down.position.y
            var lastY = startY
            var started = false
            var committed = false
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                        change.consume()
                        committed = started && drag.valid()
                        break
                    }
                    val y = change.position.y
                    if (!started && abs(y - startY) > viewConfiguration.touchSlop) {
                        started = drag.start(key, startY)
                        if (started) lastY = startY
                    }
                    if (started) drag.move(y - lastY)
                    lastY = y
                    change.consume()
                    if (started && !drag.valid()) break
                }
            } finally {
                if (started) drag.finish(key, committed)
            }
        }
    }) {
        LazyColumn(state = state, modifier = Modifier.matchParentSize().testTag("player-queue-list"),
            userScrollEnabled = drag.id == null, contentPadding = PaddingValues(bottom = Space.l)) {
            if (current != null) {
                item(key = "queue-section-current") { QueueSectionLabel(stringResource(R.string.queue_now_playing)) }
                item(key = "queue-current") {
                    QueueRow(current, player.prefersVideo, Modifier.testTag("queue-current-row"), current = true)
                }
            }
            if (groups.isEmpty()) item(key = "queue-section-next") { QueueSectionLabel(stringResource(R.string.queue_next)) }
            groups.forEachIndexed { groupIndex, group ->
                item(key = "queue-section-$groupIndex-${group.recommended}") {
                    QueueSectionLabel(stringResource(if (group.recommended) R.string.queue_recommended else R.string.queue_next))
                }
                itemsIndexed(group.items, key = { _, item -> item.id }) { index, item ->
                    val previous = group.items.getOrNull(index - 1)?.id
                    val next = group.items.getOrNull(index + 1)?.id
                    EditableQueueRow(item, player, drag, previous, next, Modifier.animateItem(), ::remove)
                }
            }
            queueStatus(player)
        }
        drag.item?.let { item ->
            // Keep a noninteractive visual copy under the finger even when the
            // source row is no longer composed. The real row retains its key.
            QueueRow(item, player.prefersVideo, Modifier.fillMaxWidth()
                .offset { IntOffset(0, (drag.centerY - drag.rowHeight / 2f).roundToInt()) }
                .zIndex(2f).background(AppColors.bgRaised).clearAndSetSemantics { },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(Size.touch), contentAlignment = Alignment.Center) {
                            Icon(AppIcons.X, null, Modifier.size(20.dp), tint = AppColors.ambientMuted)
                        }
                        Box(Modifier.size(Size.touch), contentAlignment = Alignment.Center) {
                            Icon(AppIcons.GripVertical, null, Modifier.size(Size.icon), tint = AppColors.ambientMuted)
                        }
                    }
                })
        }
    }
}

/** A viewport drag session with bounded edge scrolling and ID-based commit. */
private class QueueDrag(private val list: LazyListState, private val player: PlayerModel) {
    var item by mutableStateOf<QueueItem?>(null)
        private set
    val id: String? get() = item?.id
    var centerY by mutableFloatStateOf(0f)
        private set
    var rowHeight by mutableFloatStateOf(0f)
        private set
    private var currentId: String? = null
    private var target: String? = null

    private fun center(row: androidx.compose.foundation.lazy.LazyListItemInfo): Float =
        row.offset + row.size / 2f - list.layoutInfo.viewportStartOffset

    fun keyAt(y: Float): String? = list.layoutInfo.visibleItemsInfo.firstOrNull {
        val top = it.offset - list.layoutInfo.viewportStartOffset
        y >= top && y < top + it.size
    }?.key as? String

    fun canStart(key: String): Boolean = player.canEditQueue && player.upcoming.any { it.id == key }

    fun start(key: String, fingerY: Float): Boolean {
        if (!canStart(key)) return false
        val row = list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key } ?: return false
        item = player.upcoming.firstOrNull { it.id == key } ?: return false
        currentId = player.currentItem?.id
        rowHeight = row.size.toFloat()
        centerY = center(row)
        target = key
        return true
    }

    fun valid(): Boolean = id?.let { player.currentItem?.id == currentId && canStart(it) } == true

    fun move(dy: Float) {
        val height = (list.layoutInfo.viewportEndOffset - list.layoutInfo.viewportStartOffset).toFloat()
        centerY = (centerY + dy).coerceIn(0f, height.coerceAtLeast(0f))
        refreshTarget()
    }

    private fun candidates(key: String) = list.layoutInfo.visibleItemsInfo.filter { row ->
        val targetId = row.key as? String
        targetId == key || (targetId != null && player.canMoveUpcoming(key, targetId))
    }

    fun refreshTarget() {
        val key = id ?: return
        if (!valid()) return
        candidates(key).minByOrNull { abs(center(it) - centerY) }?.let { target = it.key as String }
    }

    fun edgeVelocity(edge: Float, speed: Float): Float {
        val key = id ?: return 0f
        if (!valid() || edge <= 0f) return 0f
        val height = (list.layoutInfo.viewportEndOffset - list.layoutInfo.viewportStartOffset).toFloat()
        val rows = candidates(key)
        val upcoming = player.upcoming
        fun hasFurther(row: androidx.compose.foundation.lazy.LazyListItemInfo?, direction: Int): Boolean {
            val index = upcoming.indexOfFirst { it.id == row?.key }
            if (index < 0) return false
            val other = upcoming.getOrNull(index + direction) ?: return false
            return other.id == key || player.canMoveUpcoming(key, other.id)
        }
        return when {
            centerY < edge && list.canScrollBackward && hasFurther(rows.firstOrNull(), -1) ->
                -speed * ((edge - centerY) / edge).coerceIn(0f, 1f)
            centerY > height - edge && list.canScrollForward && hasFurther(rows.lastOrNull(), 1) ->
                speed * ((centerY - height + edge) / edge).coerceIn(0f, 1f)
            else -> 0f
        }
    }

    fun finish(key: String, commit: Boolean) {
        if (id != key) return
        if (commit && valid()) {
            refreshTarget()
            target?.takeIf { it != key }?.let { player.moveUpcoming(key, it) }
        }
        cancel()
    }

    fun cancel() {
        item = null
        target = null
        currentId = null
    }
}

@Composable
private fun EditableQueueRow(
    item: QueueItem, player: PlayerModel, drag: QueueDrag, previous: String?, next: String?,
    modifier: Modifier, remove: (String) -> Boolean,
) {
    val track = item.variant(player.prefersVideo).track
    val enabled = player.canEditQueue
    val scope = rememberCoroutineScope()
    // A swipe is ephemeral input, not saved row state. Undo must restore a settled row.
    val swipe = remember(item.id) { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, positionalThreshold = { it * .35f }) }
    val moveUp = stringResource(R.string.queue_move_up)
    val moveDown = stringResource(R.string.queue_move_down)
    val handleLabel = stringResource(R.string.queue_reorder_for, track.title)
    val moving = drag.id == item.id
    val swiping = swipe.dismissDirection != SwipeToDismissBoxValue.Settled
    SwipeToDismissBox(
        state = swipe,
        modifier = modifier.alpha(if (moving) 0f else 1f)
            .clipToBounds().testTag("queue-entry-${item.id}"),
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = true,
        gesturesEnabled = enabled && drag.id == null,
        backgroundContent = {
            if (swiping) Box(Modifier.fillMaxWidth().fillMaxHeight().background(AppColors.bgOverlay).padding(horizontal = Space.l),
                contentAlignment = Alignment.CenterEnd) {
                Text(stringResource(R.string.queue_remove), style = AppType.label, color = AppColors.ambientTextSecondary)
            }
        },
        onDismiss = { direction ->
            if (direction != SwipeToDismissBoxValue.EndToStart || !remove(item.id)) scope.launch { swipe.reset() }
        },
    ) {
        QueueRow(item, player.prefersVideo,
            Modifier.fillMaxWidth().background(if (moving || swiping) AppColors.bgRaised else androidx.compose.ui.graphics.Color.Transparent),
            select = { player.selectUpcoming(item) },
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIconButton(AppIcons.X, stringResource(R.string.queue_remove_for, track.title),
                        { remove(item.id) }, enabled = enabled, tint = AppColors.ambientMuted, iconSize = 20.dp)
                    Box(
                        Modifier.size(Size.touch).testTag("queue-handle-${item.id}")
                            .semantics {
                                contentDescription = handleLabel
                                customActions = buildList {
                                    if (previous != null && player.canMoveUpcoming(item.id, previous))
                                        add(CustomAccessibilityAction(moveUp) { player.moveUpcoming(item.id, previous) })
                                    if (next != null && player.canMoveUpcoming(item.id, next))
                                        add(CustomAccessibilityAction(moveDown) { player.moveUpcoming(item.id, next) })
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) { Icon(AppIcons.GripVertical, null, Modifier.size(Size.icon), tint = AppColors.ambientMuted) }
                }
            },
        )
    }
}

@Composable
private fun QueueSectionLabel(label: String) {
    Box(Modifier.fillMaxWidth().heightIn(min = Space.xxl).segment(Space.l), contentAlignment = Alignment.CenterStart) {
        Text(label, style = AppType.label, color = AppColors.ambientTextSecondary)
    }
}

/** Initial loading, failed (with retry), or empty. Preserve loaded rows and their source. */
internal fun LazyListScope.queueStatus(player: PlayerModel) {
    val empty = player.upcoming.isEmpty()
    when {
        player.queueStatus == PlayerModel.QueueStatus.LOADING -> item(key = "queue-status-loading") {
            AppInlineStatus("", Modifier.fillMaxWidth().padding(Space.xl), loading = true)
        }
        player.queueStatus == PlayerModel.QueueStatus.FAILED -> item(key = "queue-status-failed") {
            AppInlineStatus(stringResource(R.string.queue_failed), Modifier.fillMaxWidth().padding(Space.l),
                layout = AppInlineLayout.LEADING, actionLabel = stringResource(R.string.retry), onAction = player::retryQueue)
        }
        empty -> item(key = "queue-status-empty") {
            AppInlineStatus(stringResource(R.string.queue_empty), Modifier.padding(Space.l), layout = AppInlineLayout.LEADING)
        }
    }
}

@Composable
private fun QueueRow(
    item: QueueItem,
    video: Boolean,
    modifier: Modifier,
    current: Boolean = false,
    select: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    val track = item.variant(video).track
    val subtitle = item.unplayableReason?.ifEmpty { null } ?: listOfNotNull(
        track.artist.takeIf { it.isNotBlank() }, track.duration?.let(::time),
    ).joinToString(" · ")
    AppListRow(
        onClick = select, enabled = item.isPlayable,
        modifier = modifier,
        horizontalContentPadding = Space.l,
        trailingContent = trailing,
        supportingContent = { Text(subtitle, style = AppType.bodyS, color = AppColors.ambientTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingContent = {
            Box(Modifier.size(Size.rowArt)) {
                ArtworkImage(track.artwork, RoundedCornerShape(Radius.s), Modifier.size(Size.rowArt), requestSize = Size.rowArt)
                if (current) Icon(AppIcons.AudioLines, null, Modifier.align(Alignment.Center), tint = AppColors.textPrimary)
            }
        },
    ) {
        Text(track.title, style = AppType.titleS, fontWeight = if (current) FontWeight.SemiBold else null,
            color = if (item.isPlayable) AppColors.textPrimary else AppColors.ambientMuted,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
