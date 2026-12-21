@file:OptIn(ExperimentalMaterial3Api::class)

package dev.ema.musicprototype.ui.screens

import dev.ema.musicprototype.ui.icons.AppIcons
import dev.ema.musicprototype.ui.components.AppIconBadge
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ema.musicprototype.R
import dev.ema.musicprototype.app.LibraryActions
import dev.ema.musicprototype.domain.BrowseItem
import dev.ema.musicprototype.domain.CatalogScope
import dev.ema.musicprototype.domain.HomeSection
import dev.ema.musicprototype.domain.QuickPick
import dev.ema.musicprototype.domain.ServiceToggle
import dev.ema.musicprototype.domain.Track
import dev.ema.musicprototype.ui.components.ArtworkImage
import dev.ema.musicprototype.ui.components.LocalGraph
import dev.ema.musicprototype.ui.components.PhaseContent
import dev.ema.musicprototype.ui.components.PinMenuItem
import dev.ema.musicprototype.ui.components.ProfileButton
import dev.ema.musicprototype.ui.components.RootTopBar
import dev.ema.musicprototype.ui.components.RetryRow
import dev.ema.musicprototype.ui.components.RowLeading
import dev.ema.musicprototype.ui.components.Segment
import dev.ema.musicprototype.ui.components.Shelf
import dev.ema.musicprototype.ui.components.ShelfHeader
import dev.ema.musicprototype.ui.components.SongRow
import dev.ema.musicprototype.ui.components.description
import dev.ema.musicprototype.ui.components.pageMargin
import dev.ema.musicprototype.ui.components.rememberLoader
import dev.ema.musicprototype.ui.components.rememberOpen
import dev.ema.musicprototype.ui.components.sharedPageArt
import dev.ema.musicprototype.ui.state.Loader
import dev.ema.musicprototype.ui.theme.Space

/** Home: the service's shelves in its order, 빠른 선곡 first (H1). Pull down to refresh. */
@Composable
fun HomeScreen(contentPadding: PaddingValues) {
    val graph = LocalGraph.current
    val loader = rememberLoader("home", listOf(CatalogScope.Home), graph.catalog::homeProgressively) { graph.catalog.home() }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Column(Modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection)) {
        RootTopBar(stringResource(R.string.tab_home), scroll) { ProfileButton(graph.account) }
        PhaseContent(loader, stringResource(R.string.home_failed)) { feed ->
            Refreshable(loader) {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(Space.xl)) {
                    items(feed.sections, key = { it.id }) { section -> HomeSectionView(section, feed.pins, Modifier.animateItem()) }
                    if (feed.isSample) item {
                        Text(stringResource(R.string.home_sample_note), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = pageMargin))
                    }
                    if (loader.hasPartialFailure) item { RetryRow(loader::refresh) }
                }
            }
        }
    }
}

/** Pull to refresh; the page stays while it loads. */
@Composable
fun Refreshable(loader: Loader<*>, content: @Composable () -> Unit) {
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = loader.isRefreshing,
        onRefresh = loader::refresh,
        modifier = Modifier.fillMaxSize(),
        state = state,
        indicator = {
            if (loader.isRefreshing || state.distanceFraction > 0f) {
                dev.ema.musicprototype.ui.components.AppProgress(Modifier.align(Alignment.TopCenter).padding(Space.s))
            }
        },
    ) { content() }
}

@Composable
private fun HomeSectionView(section: HomeSection, pins: Map<String, ServiceToggle>, modifier: Modifier) {
    val player = LocalGraph.current.player
    Column(modifier) {
        ShelfHeader(section.title)
        when (val content = section.content) {
            is HomeSection.Content.QuickPicks -> QuickPicksGrid(content.picks, pins)
            is HomeSection.Content.Songs -> if (content.rowsPerPage == null) {
                Column {
                    // YouTube Music starts a mix from a Home song.
                    content.tracks.forEachIndexed { i, t -> SongRow(t, RowLeading.Artwork, t.artist, Segment(i, content.tracks.size)) { player.startMix(t) } }
                }
            } else PagedSongs(content.tracks, content.rowsPerPage)
            is HomeSection.Content.Items -> Shelf(content.items, pins)
        }
    }
}

/** Page width for horizontally paged shelves: the next page peeks in; capped on wide screens. */
@Composable
private fun pageWidth(available: Dp): Dp = minOf(available - pageMargin * 2 - Space.xxl, MaxPageWidth)

private val MaxPageWidth = 560.dp

/** The service pages long song shelves into columns; each page is one segmented group of rows. */
@Composable
private fun PagedSongs(tracks: List<Track>, rowsPerPage: Int) {
    val player = LocalGraph.current.player
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = pageWidth(maxWidth)
        val state = rememberLazyListState()
        LazyRow(
            state = state, flingBehavior = rememberSnapFlingBehavior(state),
            contentPadding = PaddingValues(horizontal = pageMargin), horizontalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            items(tracks.chunked(rowsPerPage), key = { page -> page.first().id }) { page ->
                Column(Modifier.width(width)) {
                    page.forEachIndexed { i, t -> SongRow(t, RowLeading.Artwork, t.artist, Segment(i, page.size), horizontalMargin = 0.dp) { player.startMix(t) } }
                }
            }
        }
    }
}

/**
 * YouTube Music's 빠른 선곡: a paged 3×3 grid of mixed items, row-major per page, pinned items
 * first. Tap plays (songs) or opens; long press offers the service's pin toggle.
 */
private const val QUICK_PICK_COLUMNS = 3
private const val QUICK_PICK_ROWS = 3

@Composable
private fun QuickPicksGrid(picks: List<QuickPick>, pins: Map<String, ServiceToggle>) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val width = pageWidth(maxWidth)
        val tile = (width - Space.m * (QUICK_PICK_COLUMNS - 1)) / QUICK_PICK_COLUMNS
        val state = rememberLazyListState()
        LazyRow(
            state = state, flingBehavior = rememberSnapFlingBehavior(state),
            contentPadding = PaddingValues(horizontal = pageMargin), horizontalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            items(picks.chunked(QUICK_PICK_COLUMNS * QUICK_PICK_ROWS), key = { page -> page.first().id }) { page ->
                Column(Modifier.width(width), verticalArrangement = Arrangement.spacedBy(Space.l)) {
                    page.chunked(QUICK_PICK_COLUMNS).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
                            row.forEach { QuickPickTile(it, tile, pins[it.id]) }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickPickTile(pick: QuickPick, width: Dp, pin: ServiceToggle?) {
    val graph = LocalGraph.current
    val open = rememberOpen()
    var menu by remember { mutableStateOf(false) }
    // A pin written this session shows over the (older) feed.
    val pinned = graph.actions.value(LibraryActions.Key.Pin(pick.id), pick.pinned) == true
    // Only a song tile can be the one playing (with nothing playing, null ids must not match).
    val current = graph.player.currentTrack?.id
    val playing = current != null && (pick.item as? BrowseItem.TrackItem)?.track?.id == current
    val shape = if (pick.item.isArtist) CircleShape else MaterialTheme.shapes.medium
    Box {
        Column(
            Modifier.width(width).clip(MaterialTheme.shapes.medium)
                .combinedClickable(onClick = { open(pick.item) }, onLongClick = { if (pin != null) menu = true })
                .description(pick.item.title + if (pinned) stringResource(R.string.pinned_suffix) else ""),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            Box {
                ArtworkImage(pick.item.artwork, shape, Modifier.sharedPageArt(pick.item.route).width(width), requestSize = width)
                if (pinned) AppIconBadge(AppIcons.Pin, MaterialTheme.colorScheme.secondaryContainer, Modifier.align(Alignment.TopEnd))
                if (playing) AppIconBadge(
                    if (graph.player.isPlaying) AppIcons.AudioLines else AppIcons.Pause,
                    MaterialTheme.colorScheme.primary, Modifier.align(Alignment.BottomEnd),
                )
            }
            Text(pick.item.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (pin != null) dev.ema.musicprototype.ui.components.AppMenu(menu, onDismissRequest = { menu = false }) { PinMenuItem(pick.id, pin) { menu = false } }
    }
}
