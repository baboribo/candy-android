@file:OptIn(ExperimentalMaterial3Api::class)

package dev.ema.musicprototype.ui.components

import dev.ema.musicprototype.ui.icons.AppIcons
import dev.ema.musicprototype.ui.LocalSnackbarHost
import androidx.compose.ui.platform.LocalContext
import dev.ema.musicprototype.playback.PlayerModel
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ema.musicprototype.R
import dev.ema.musicprototype.app.LibraryActions
import dev.ema.musicprototype.domain.BrowseItem
import dev.ema.musicprototype.domain.Route
import dev.ema.musicprototype.domain.Track
import dev.ema.musicprototype.ui.navigation.LocalNavigator
import dev.ema.musicprototype.ui.theme.AppColors
import dev.ema.musicprototype.ui.theme.AppType
import dev.ema.musicprototype.ui.theme.Radius
import dev.ema.musicprototype.ui.theme.Size
import dev.ema.musicprototype.ui.theme.Space

/**
 * Kept so callers can still say which row they are. Rows no longer change shape by place.
 */
@Immutable
data class Segment(val index: Int, val count: Int) {
    companion object {
        /** A group of one row. */
        val Single = Segment(0, 1)
    }
}

/** A hand-written group of rows: each row is told its place, so no count goes out of date. */
fun LazyListScope.segmentedGroup(vararg rows: @Composable (Segment) -> Unit) {
    rows.forEachIndexed { i, row -> item { row(Segment(i, rows.size)) } }
}

/** The page's horizontal inset. Rows sit flush, with no gap card between them. */
fun Modifier.segment(horizontal: Dp): Modifier = padding(horizontal = horizontal)

/**
 * Keys that stay with each entry when the list changes, for lists that may hold the same id twice
 * (a playlist can): the id plus which occurrence of it this is.
 */
fun <T> List<T>.keyed(id: (T) -> String): List<Pair<String, T>> {
    val seen = HashMap<String, Int>()
    return map { item ->
        val base = id(item)
        val n = (seen[base] ?: 0) + 1
        seen[base] = n
        "$base#$n" to item
    }
}

sealed interface RowLeading {
    data class Number(val n: Int) : RowLeading
    data object Artwork : RowLeading
}

/**
 * One row type for every song list, as a [segment] of its list. The song that's playing shows
 * selected; long press or the trailing button opens the song's menu.
 */
@Composable
fun SongRow(
    track: Track,
    leading: RowLeading,
    subtitle: String?,
    segment: Segment,
    modifier: Modifier = Modifier,
    hideAlbumLink: Boolean = false,
    horizontalMargin: Dp = pageMargin,
    play: () -> Unit,
) {
    val graph = LocalGraph.current
    val player = graph.player
    val isCurrent = player.currentTrack?.id == track.id
    val openInPage = LocalCatalogSongMenu.current
    var localMenu by remember(track.id) { mutableStateOf(false) }
    fun openMenu() {
        if (openInPage != null) openInPage(track, hideAlbumLink)
        else localMenu = true
    }

    AppListRow(
        selected = isCurrent,
        onClick = play,
        onLongClick = ::openMenu,
        onLongClickLabel = stringResource(R.string.song_options),
        enabled = track.isPlayable,
        modifier = modifier,
        horizontalContentPadding = horizontalMargin,
        leadingContent = {
            when (leading) {
                is RowLeading.Number -> Box(Modifier.size(Size.rowArt), contentAlignment = Alignment.Center) {
                    if (isCurrent) Icon(AppIcons.AudioLines, stringResource(R.string.now_playing), tint = AppColors.textPrimary)
                    else Text("${leading.n}", style = AppType.body, color = AppColors.textSecondary)
                }
                RowLeading.Artwork -> Box(Modifier.size(Size.rowArt)) {
                    ArtworkImage(track.artwork, RoundedCornerShape(Radius.s), Modifier.size(Size.rowArt), requestSize = Size.rowArt)
                    if (isCurrent) Icon(
                        AppIcons.AudioLines, stringResource(R.string.now_playing),
                        Modifier.align(Alignment.Center), tint = AppColors.textPrimary,
                    )
                }
            }
        },
        supportingContent = subtitle?.takeIf { it.isNotEmpty() }?.let {
            { Text(it, style = AppType.bodyS, color = AppColors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (track.isExplicit) Icon(AppIcons.OctagonAlert, stringResource(R.string.explicit), Modifier.size(IconButtonDefaults.extraSmallIconSize))
                if (player.isFavorite(track.id)) Icon(AppIcons.HeartFilled, stringResource(R.string.liked), Modifier.padding(start = Space.xs).size(IconButtonDefaults.extraSmallIconSize))
                AppIconButton(AppIcons.MoreVertical, stringResource(R.string.song_options_for, track.title), onClick = ::openMenu)
            }
        },
    ) {
        Text(track.title, style = AppType.titleS, color = if (track.isPlayable) AppColors.textPrimary else AppColors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    // Standalone component previews/tests may not have a navigation page host.
    if (openInPage == null && localMenu) SongMenu(track, true, hideAlbumLink) { localMenu = false }
}

private data class CatalogSongMenuRequest(val track: Track, val hideAlbumLink: Boolean)
private val LocalCatalogSongMenu = staticCompositionLocalOf<((Track, Boolean) -> Unit)?> { null }

/** The modal belongs to the navigation page, not to a lazily composed row or its icon box.
 *  A list refresh/scroll may dispose its source row while the sheet animates.
 *  A new page/account naturally disposes this host. No request is saved across navigation.
 */
@Composable
internal fun CatalogSongMenuHost(content: @Composable () -> Unit) {
    var request by remember { mutableStateOf<CatalogSongMenuRequest?>(null) }
    val open: (Track, Boolean) -> Unit = remember {
        { track, hideAlbumLink -> if (request == null) request = CatalogSongMenuRequest(track, hideAlbumLink) }
    }
    CompositionLocalProvider(LocalCatalogSongMenu provides open) { content() }
    request?.let { shown ->
        SongMenu(shown.track, true, shown.hideAlbumLink) { if (request == shown) request = null }
    }
}

@Composable
private fun SongMenu(track: Track, open: Boolean, hideAlbumLink: Boolean, close: () -> Unit) {
    if (!open) return
    val graph = LocalGraph.current
    val context = LocalContext.current
    val snacks = LocalSnackbarHost.current
    AppActionSheet(onDismissRequest = close, contentInset = 0.dp, tagPrefix = "song-menu-sheet") { closing, dismiss ->
        AppSheetTrackHeader(track)
        AppSheetActionRow(stringResource(R.string.queue_add_next), AppIcons.ListStart,
            enabled = !closing && track.isPlayable && graph.player.canAddToQueue) {
            dismiss { addQueueTrack(graph, snacks, context, track, PlayerModel.QueuePlacement.NEXT) }
        }
        AppSheetActionRow(stringResource(R.string.queue_add_end), AppIcons.ListEnd,
            enabled = !closing && track.isPlayable && graph.player.canAddToQueue) {
            dismiss { addQueueTrack(graph, snacks, context, track, PlayerModel.QueuePlacement.END) }
        }
        AppSheetActionRow(stringResource(R.string.start_radio), AppIcons.Radio, enabled = !closing && track.isPlayable) {
            dismiss { graph.player.startRadio(track) }
        }
        SheetTrackLinks(track, showAlbum = !hideAlbumLink, enabled = !closing, dismiss = dismiss)
        track.libraryToggle?.let { toggle ->
            val key = LibraryActions.Key.SongInLibrary(track.id)
            val inLibrary = graph.actions.value(key, toggle.isOn)
            val enabled = !closing && !graph.actions.isWriting(key)
            if (inLibrary != true) AppSheetActionRow(stringResource(R.string.save_to_library), AppIcons.CirclePlus, enabled = enabled) {
                dismiss { graph.actions.setInLibrary(track.id, toggle, true) }
            }
            if (inLibrary != false) AppSheetActionRow(stringResource(R.string.remove_from_library), AppIcons.CircleCheck, enabled = enabled) {
                dismiss { graph.actions.setInLibrary(track.id, toggle, false) }
            }
        }
        track.pinToggle?.let { toggle ->
            val itemId = "track.${track.id}"
            val key = LibraryActions.Key.Pin(itemId)
            val pinned = graph.actions.value(key, toggle.isOn) == true
            AppSheetActionRow(stringResource(if (pinned) R.string.unpin_from_listen_again else R.string.pin_to_listen_again),
                AppIcons.Pin, enabled = !closing && !graph.actions.isWriting(key)) {
                dismiss { graph.actions.setPinned(itemId, toggle, !pinned) }
            }
        }
    }
}

/** Actual artist/album destinations; the same link rows in both song menus. */
@Composable
internal fun SheetTrackLinks(track: Track, showAlbum: Boolean, enabled: Boolean = true, dismiss: (() -> Unit) -> Unit) {
    val navigator = LocalNavigator.current
    track.artistId?.takeIf { it.isNotBlank() }?.let { id ->
        AppSheetActionRow(stringResource(R.string.go_to_artist), AppIcons.UsersRound, enabled, trailingIcon = AppIcons.ChevronRight) {
            dismiss { navigator.navigate(Route.ArtistPage(id)) }
        }
    }
    track.releaseId?.takeIf { showAlbum && it.isNotBlank() }?.let { id ->
        AppSheetActionRow(stringResource(R.string.go_to_album), AppIcons.SquareBookmark, enabled, trailingIcon = AppIcons.ChevronRight) {
            dismiss { navigator.navigate(Route.ReleasePage(id)) }
        }
    }
}

/** A row that opens a page (album, playlist, artist), as a segment of its list. */
@Composable
fun ItemRow(
    item: BrowseItem, supporting: String?, segment: Segment, modifier: Modifier = Modifier,
    horizontalMargin: Dp = pageMargin, onClick: () -> Unit,
) {
    AppListRow(
        onClick = onClick,
        modifier = modifier,
        horizontalContentPadding = horizontalMargin,
        leadingContent = {
            ArtworkImage(
                item.artwork,
                RoundedCornerShape(if (item.isArtist) Radius.l else Radius.s),
                Modifier.sharedPageArt(item.route).size(Size.rowArt),
                requestSize = Size.rowArt,
            )
        },
        supportingContent = supporting?.takeIf { it.isNotEmpty() }?.let {
            { Text(it, style = AppType.bodyS, color = AppColors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        },
        trailingContent = { Icon(AppIcons.ChevronRight, null) },
    ) { Text(item.title, style = AppType.titleS, maxLines = 2, overflow = TextOverflow.Ellipsis) }
}
