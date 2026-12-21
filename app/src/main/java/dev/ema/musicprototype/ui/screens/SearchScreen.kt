@file:OptIn(ExperimentalMaterial3Api::class)

package dev.ema.musicprototype.ui.screens

import dev.ema.musicprototype.ui.icons.AppIcons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import dev.ema.musicprototype.ui.components.AppChip
import dev.ema.musicprototype.ui.components.AppIconButton
import dev.ema.musicprototype.ui.components.AppTextButton
import dev.ema.musicprototype.ui.theme.AppColors
import dev.ema.musicprototype.ui.theme.Radius
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import dev.ema.musicprototype.ui.components.AppSearchField
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import dev.ema.musicprototype.R
import dev.ema.musicprototype.domain.BrowseItem
import dev.ema.musicprototype.domain.SearchFilter
import dev.ema.musicprototype.domain.SearchScope
import dev.ema.musicprototype.ui.components.EmptyView
import dev.ema.musicprototype.ui.components.ItemRow
import dev.ema.musicprototype.ui.components.LoadFailureView
import dev.ema.musicprototype.ui.components.LoadingView
import dev.ema.musicprototype.ui.components.LocalGraph
import dev.ema.musicprototype.ui.components.LocalSearchHistory
import dev.ema.musicprototype.ui.components.RowLeading
import dev.ema.musicprototype.ui.components.Segment
import dev.ema.musicprototype.ui.components.SongRow
import dev.ema.musicprototype.ui.components.description
import dev.ema.musicprototype.ui.components.dotted
import dev.ema.musicprototype.ui.components.label
import dev.ema.musicprototype.ui.components.pageMargin
import dev.ema.musicprototype.ui.components.title
import dev.ema.musicprototype.ui.navigation.LocalNavigator
import dev.ema.musicprototype.ui.state.SearchState
import dev.ema.musicprototype.ui.theme.Space

/**
 * Search: the search bar is the page's header; under it, where to search (catalog or library) and,
 * once there's a query, what kind of result.
 */
@Composable
fun SearchScreen(state: SearchState, contentPadding: PaddingValues) {
    val graph = LocalGraph.current
    val focus = LocalFocusManager.current
    val q = state.query.trim()

    LaunchedEffect(state) { state.searchAsTyped(graph.catalog) }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        // Material's SearchBar is only the collapsed half: it blocks the soft keyboard and expands into
        // a separate search screen on tap. This page shows results under the bar instead, so the bar is
        // drawn the same way (shape, color, elevation) around a plain field that keeps focus and the keyboard.
        AppSearchField(
            state = state.input,
            placeholder = stringResource(R.string.search_hint),
            clearLabel = stringResource(R.string.clear),
            showClear = state.query.isNotEmpty(),
            onClear = { state.clear() },
            onSearch = { focus.clearFocus() },
            modifier = Modifier.fillMaxWidth().padding(horizontal = pageMargin, vertical = Space.s),
        )
        Controls(state, showFilters = q.isNotEmpty())
        if (q.isEmpty()) Recents(contentPadding) else when (val shown = state.shown) {
            SearchState.Shown.Idle, SearchState.Shown.Loading -> LoadingView()
            is SearchState.Shown.Failed -> LoadFailureView(stringResource(R.string.search_failed), shown.failure, state::retry)
            is SearchState.Shown.Results -> {
                val all = listOfNotNull(shown.results.top) + shown.results.items
                if (all.isEmpty()) EmptyView(AppIcons.SearchX, stringResource(R.string.search_no_results, q), if (state.scope == SearchScope.LIBRARY)
                    stringResource(R.string.search_no_results_library) else stringResource(R.string.search_no_results_hint))
                else LazyColumn(contentPadding = PaddingValues(top = Space.s, bottom = contentPadding.calculateBottomPadding())) {
                    itemsIndexed(all, key = { _, it -> it.id }) { index, item -> ResultRow(item, Segment(index, all.size), Modifier.animateItem()) }
                }
            }
        }
    }
}

/** Where to search (a connected button pair) and, with a query, the result filters, in one row. */
@Composable
private fun Controls(state: SearchState, showFilters: Boolean) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = pageMargin),
        horizontalArrangement = Arrangement.spacedBy(Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                SearchScope.entries.forEach { scope ->
                    AppChip(stringResource(scope.title), selected = state.scope == scope, onClick = { state.scope = scope })
                }
            }
        }
        if (showFilters) {
            item { VerticalDivider(Modifier.height(Space.xl)) }
            items(SearchFilter.entries) { f ->
                AppChip(stringResource(f.title), selected = state.filter == f, onClick = { state.filter = f })
            }
        }
    }
}

@Composable
private fun Recents(contentPadding: PaddingValues) {
    val history = LocalSearchHistory.current
    if (history.recent.isEmpty()) {
        EmptyView(AppIcons.Search, stringResource(R.string.search_empty_title), stringResource(R.string.search_empty_hint))
        return
    }
    val recent = history.recent.toList()
    LazyColumn(contentPadding = PaddingValues(top = Space.s, bottom = contentPadding.calculateBottomPadding())) {
        item {
            Row(Modifier.fillMaxWidth().padding(start = pageMargin, end = pageMargin - Space.m), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.search_recent), style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f).semantics { heading() })
                AppTextButton(stringResource(R.string.clear), onClick = history::clear)
            }
        }
        itemsIndexed(recent, key = { _, it -> it.id }) { index, item -> ResultRow(item, Segment(index, recent.size), Modifier.animateItem()) }
    }
}

/** Songs play (with their menu); everything else opens its page. */
@Composable
private fun ResultRow(item: BrowseItem, segment: Segment, modifier: Modifier) {
    val graph = LocalGraph.current
    val history = LocalSearchHistory.current
    val navigator = LocalNavigator.current
    when (item) {
        is BrowseItem.TrackItem -> SongRow(item.track, RowLeading.Artwork, dotted(stringResource(R.string.kind_song), item.track.artist), segment, modifier) {
            history.record(item)
            graph.player.startMix(item.track)
        }
        else -> {
            val kind = when (item) {
                is BrowseItem.ReleaseItem -> dotted(stringResource(item.release.kind?.label ?: R.string.kind_album), item.release.artistName)
                is BrowseItem.PlaylistItem -> dotted(stringResource(R.string.kind_playlist), item.playlist.owner)
                is BrowseItem.ArtistItem -> dotted(stringResource(R.string.kind_artist), item.artist.byline)
                is BrowseItem.TrackItem -> ""
            }
            ItemRow(item, kind, segment, modifier) {
                history.record(item)
                item.route?.let(navigator::navigate)
            }
        }
    }
}
