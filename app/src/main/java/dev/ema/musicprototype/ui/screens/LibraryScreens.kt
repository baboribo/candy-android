@file:OptIn(ExperimentalMaterial3Api::class)

package dev.ema.musicprototype.ui.screens

import dev.ema.musicprototype.ui.icons.AppIcons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import dev.ema.musicprototype.ui.components.AppChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import dev.ema.musicprototype.R
import dev.ema.musicprototype.domain.BrowseItem
import dev.ema.musicprototype.domain.CatalogScope
import dev.ema.musicprototype.domain.LibraryArtistScope
import dev.ema.musicprototype.domain.LibraryCategory
import dev.ema.musicprototype.domain.LibraryPage
import dev.ema.musicprototype.domain.QueueSource
import dev.ema.musicprototype.domain.Route
import dev.ema.musicprototype.ui.components.DetailTopBar
import dev.ema.musicprototype.ui.components.EmptyView
import dev.ema.musicprototype.ui.components.ItemRow
import dev.ema.musicprototype.ui.components.ItemTile
import dev.ema.musicprototype.ui.components.LocalGraph
import dev.ema.musicprototype.ui.components.Metrics
import dev.ema.musicprototype.ui.components.PhaseContent
import dev.ema.musicprototype.ui.components.AppListRow
import dev.ema.musicprototype.ui.components.PlaybackActions
import dev.ema.musicprototype.ui.components.RetryRow
import dev.ema.musicprototype.ui.components.RootTopBar
import dev.ema.musicprototype.ui.components.RowLeading
import dev.ema.musicprototype.ui.components.Segment
import dev.ema.musicprototype.ui.components.ShelfHeader
import dev.ema.musicprototype.ui.components.SongRow
import dev.ema.musicprototype.ui.components.pageMargin
import dev.ema.musicprototype.ui.components.rememberLoader
import dev.ema.musicprototype.ui.components.rememberOpen
import dev.ema.musicprototype.ui.components.segment
import dev.ema.musicprototype.ui.components.title
import dev.ema.musicprototype.ui.navigation.LocalNavigator
import dev.ema.musicprototype.ui.state.LoadMoreEffect
import dev.ema.musicprototype.ui.state.Page
import dev.ema.musicprototype.ui.state.PagedList
import dev.ema.musicprototype.ui.state.isNearEnd
import dev.ema.musicprototype.ui.theme.Space

private val LibraryCategory.icon
    get() = when (this) {
        LibraryCategory.PLAYLISTS -> AppIcons.ListMusic
        LibraryCategory.SONGS -> AppIcons.Music
        LibraryCategory.ALBUMS -> AppIcons.Disc
        LibraryCategory.ARTISTS -> AppIcons.User
    }

/** The library root's tile grids keep at least this many columns on the narrowest screen. */
private const val MIN_PINNED_COLUMNS = 3
private const val MIN_RECENT_COLUMNS = 2

/** Library root: pinned grid, category rows, then recent activity (the service's landing order). */
@Composable
fun LibraryScreen(contentPadding: PaddingValues) {
    val graph = LocalGraph.current
    val navigator = LocalNavigator.current
    val open = rememberOpen()
    val loader = rememberLoader("library", listOf(CatalogScope.Library)) { graph.catalog.library() }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Column(Modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection)) {
        RootTopBar(stringResource(R.string.tab_library), scroll)
        PhaseContent(loader, stringResource(R.string.library_failed)) { feed ->
            Refreshable(loader) {
                BoxWithConstraints {
                    val margin = pageMargin
                    // Tile columns from the width: more of them when unfolded.
                    val pinnedColumns = maxOf(MIN_PINNED_COLUMNS, ((maxWidth - margin * 2) / Metrics.artistTile).toInt())
                    val recentColumns = maxOf(MIN_RECENT_COLUMNS, ((maxWidth - margin * 2) / Metrics.shelfTile).toInt())
                    LazyColumn(Modifier.fillMaxSize().testTag("library-root-list"), contentPadding = contentPadding) {
                        if (feed.pinned.isNotEmpty()) items(feed.pinned.chunked(pinnedColumns), key = { "pinned." + it.first().id }) { row ->
                            TileRow(row, pinnedColumns, showSubtitle = false, open)
                        }
                        item { Spacer(Modifier.height(Space.l)) }
                        val categories = LibraryCategory.entries
                        itemsIndexed(categories, key = { _, category -> "library.category.${category.name}" }) { index, category ->
                            AppListRow(
                                onClick = { navigator.navigate(Route.LibraryPage(category)) },
                                modifier = Modifier.testTag("library-category-${category.name}"),
                                horizontalContentPadding = margin,
                                leadingContent = { Icon(category.icon, null) },
                                trailingContent = { Icon(AppIcons.ChevronRight, null) },
                            ) { Text(stringResource(category.title)) }
                        }
                        if (feed.recent.isNotEmpty()) {
                            item { ShelfHeader(stringResource(R.string.library_recent), modifier = Modifier.padding(top = Space.xl)) }
                            items(feed.recent.chunked(recentColumns), key = { "recent." + it.first().id }) { row ->
                                TileRow(row, recentColumns, showSubtitle = true, open)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** One row of a fixed-column tile grid inside a list (pinned items, recent activity). */
@Composable
private fun TileRow(items: List<BrowseItem>, columns: Int, showSubtitle: Boolean, open: (BrowseItem) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = pageMargin).padding(bottom = Space.l), horizontalArrangement = Arrangement.spacedBy(Space.m)) {
        items.forEach { item -> ItemTile(item, null, onClick = { open(item) }, modifier = Modifier.weight(1f), showSubtitle = showSubtitle) }
        repeat(columns - items.size) { Spacer(Modifier.weight(1f)) }
    }
}

/** A library category in the service's order, paging as the list nears its end. */
@Composable
fun LibraryCategoryScreen(category: LibraryCategory, contentPadding: PaddingValues) {
    var artistScope by rememberSaveable { mutableStateOf(LibraryArtistScope.LIBRARY) }
    val graph = LocalGraph.current
    val key = if (category == LibraryCategory.ARTISTS) "library.${category.name}.${artistScope.name}" else "library.${category.name}"
    val loader = rememberLoader(key, listOf(CatalogScope.Library)) {
        if (category == LibraryCategory.ARTISTS) graph.catalog.libraryArtists(artistScope) else graph.catalog.library(category)
    }
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    Column(Modifier.fillMaxSize().testTag("library-category-page-${category.name}").nestedScroll(scroll.nestedScrollConnection)) {
        DetailTopBar(stringResource(category.title), showTitle = true, scrollBehavior = scroll)
        if (category == LibraryCategory.ARTISTS) {
            // Library artists ("27곡") and subscriptions are different lists on the service.
            Row(
                Modifier.padding(horizontal = pageMargin, vertical = Space.s),
                horizontalArrangement = Arrangement.spacedBy(Space.s),
            ) {
                LibraryArtistScope.entries.forEach { scope ->
                    AppChip(stringResource(scope.title), selected = artistScope == scope, onClick = { artistScope = scope })
                }
            }
        }
        PhaseContent(loader, stringResource(R.string.library_category_failed, stringResource(category.title))) { first -> CategoryList(category, first, contentPadding) }
    }
}

@Composable
private fun CategoryList(category: LibraryCategory, first: LibraryPage, contentPadding: PaddingValues) {
    val graph = LocalGraph.current
    val open = rememberOpen()
    val pages = remember(first) {
        PagedList(Page(first.items, first.next), BrowseItem::id) { token -> graph.catalog.libraryPage(token).let { Page(it.items, it.next) } }
    }
    val list = rememberLazyListState()
    val grid = rememberLazyGridState()
    LoadMoreEffect(pages) { if (category == LibraryCategory.ALBUMS) grid.isNearEnd() else list.isNearEnd() }
    val items = pages.items
    val failed = pages.failed
    val retry = pages::retry

    if (items.isEmpty()) {
        if (failed) RetryRow(retry)
        else EmptyView(AppIcons.Library, stringResource(R.string.library_category_empty, stringResource(category.title)), stringResource(R.string.library_category_empty_hint))
        return
    }
    when (category) {
        LibraryCategory.SONGS -> {
            val songs = items.filterIsInstance<BrowseItem.TrackItem>().map { it.track }
            val playable = songs.filter { it.isPlayable }
            LazyColumn(state = list, contentPadding = contentPadding) {
                item {
                    PlaybackActions(
                        shuffle = { playable.randomOrNull()?.let { graph.player.play(it, playable, QueueSource.LibrarySongs, shuffle = true) } },
                        play = { playable.firstOrNull()?.let { graph.player.play(it, playable, QueueSource.LibrarySongs) } },
                        enabled = playable.isNotEmpty(),
                    )
                    Spacer(Modifier.height(Space.l))
                }
                itemsIndexed(songs, key = { _, it -> it.id }) { index, track ->
                    SongRow(track, RowLeading.Artwork, track.artist, Segment(index, songs.size), Modifier.animateItem()) {
                        graph.player.play(track, playable, QueueSource.LibrarySongs)
                    }
                }
                if (failed) item { RetryRow(retry) }
            }
        }
        LibraryCategory.ALBUMS -> LazyVerticalGrid(
            state = grid,
            columns = GridCells.Adaptive(Metrics.shelfTile),
            contentPadding = PaddingValues(start = pageMargin, end = pageMargin, top = Space.s, bottom = contentPadding.calculateBottomPadding()),
            horizontalArrangement = Arrangement.spacedBy(Space.m),
            verticalArrangement = Arrangement.spacedBy(Space.l),
        ) {
            items(items.size, key = { items[it].id }) { i ->
                val item = items[i]
                ItemTile(item, null, onClick = { open(item) }, modifier = Modifier.animateItem())
            }
            if (failed) item(span = { GridItemSpan(maxLineSpan) }) { RetryRow(retry) }
        }
        else -> LazyColumn(state = list, contentPadding = contentPadding, modifier = Modifier.testTag("library-items-${category.name}")) {
            itemsIndexed(items, key = { _, it -> it.id }) { index, item ->
                ItemRow(item, item.subtitle.ifEmpty { if (item.isArtist) stringResource(R.string.kind_artist) else "" }, Segment(index, items.size),
                    Modifier.animateItem().testTag("library-item-${item.id}")) { open(item) }
            }
            if (failed) item { RetryRow(retry) }
        }
    }
}
