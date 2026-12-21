@file:OptIn(ExperimentalMaterial3Api::class)

package dev.ema.musicprototype.ui.screens

import dev.ema.musicprototype.ui.icons.AppIcons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.ema.musicprototype.R
import dev.ema.musicprototype.domain.Artwork
import dev.ema.musicprototype.domain.CatalogScope
import dev.ema.musicprototype.domain.PlaylistDetail
import dev.ema.musicprototype.domain.PlaylistKind
import dev.ema.musicprototype.domain.QueueSource
import dev.ema.musicprototype.domain.Route
import dev.ema.musicprototype.domain.Track
import dev.ema.musicprototype.ui.components.AppIconButton
import dev.ema.musicprototype.ui.components.AppTextButton
import dev.ema.musicprototype.ui.components.ArtworkImage
import dev.ema.musicprototype.ui.components.DetailTopBar
import dev.ema.musicprototype.ui.components.LocalGraph
import dev.ema.musicprototype.ui.components.PhaseContent
import dev.ema.musicprototype.ui.components.PlaybackActions
import dev.ema.musicprototype.ui.components.RetryRow
import dev.ema.musicprototype.ui.components.RowLeading
import dev.ema.musicprototype.ui.components.SaveButton
import dev.ema.musicprototype.ui.components.Segment
import dev.ema.musicprototype.ui.components.Shelf
import dev.ema.musicprototype.ui.components.ShelfHeader
import dev.ema.musicprototype.ui.components.SongRow
import dev.ema.musicprototype.ui.components.description
import dev.ema.musicprototype.ui.components.dotted
import dev.ema.musicprototype.ui.components.durationSummary
import dev.ema.musicprototype.ui.components.keyed
import dev.ema.musicprototype.ui.components.label
import dev.ema.musicprototype.ui.components.pageMargin
import dev.ema.musicprototype.ui.components.rememberLoader
import dev.ema.musicprototype.ui.components.sharedPageArt
import dev.ema.musicprototype.ui.navigation.LocalNavigator
import dev.ema.musicprototype.ui.state.LoadMoreEffect
import dev.ema.musicprototype.ui.state.Page
import dev.ema.musicprototype.ui.state.PagedList
import dev.ema.musicprototype.ui.state.isNearEnd
import dev.ema.musicprototype.ui.theme.Space

/** Largest size of a release or playlist cover in its page header. */
private val HeaderArtwork = 280.dp

internal val LazyListState.scrolledPastHeader: Boolean get() = firstVisibleItemIndex > 0

/**
 * Release and playlist header: the cover (grown from the tile that opened it), the title in
 * the title, a link to the artist and a meta line.
 */
@Composable
private fun DetailHeader(route: Route, artwork: Artwork, title: String, subtitle: String, subtitleRoute: Route? = null, meta: String? = null) {
    val navigator = LocalNavigator.current
    Column(Modifier.fillMaxWidth().padding(horizontal = pageMargin), horizontalAlignment = Alignment.CenterHorizontally) {
        ArtworkImage(artwork, MaterialTheme.shapes.extraLarge, Modifier.sharedPageArt(route).widthIn(max = HeaderArtwork).fillMaxWidth())
        Spacer(Modifier.height(Space.xl))
        Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() })
        if (subtitle.isNotEmpty()) {
            if (subtitleRoute != null) AppTextButton(subtitle,
                style = MaterialTheme.typography.titleMedium, onClick = { navigator.navigate(subtitleRoute) })
            else Text(subtitle, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Space.xs))
        }
        meta?.let {
            Text(it, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Space.xs))
        }
    }
}

/** The end of a release or playlist: its details in a quiet line or two. */
@Composable
private fun DetailFooter(lines: List<String>) {
    Column(Modifier.fillMaxWidth().padding(horizontal = pageMargin, vertical = Space.l), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

// Release (album, single, EP share one page)

@Composable
fun ReleaseScreen(id: String, contentPadding: PaddingValues) {
    val graph = LocalGraph.current
    val loader = rememberLoader("release.$id") { graph.catalog.release(id) }
    val list = rememberLazyListState()
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    val title = loader.value?.release?.title ?: ""
    Column(Modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection)) {
        DetailTopBar(title, list.scrolledPastHeader, scroll)
        PhaseContent(loader, stringResource(R.string.release_failed)) { detail ->
            val release = detail.release
            val playable = detail.tracks.filter { it.isPlayable }
            val source = QueueSource.Page(release.title, Route.ReleasePage(id))
            fun play(shuffled: Boolean) {
                val start = if (shuffled) playable.randomOrNull() else playable.firstOrNull()
                start?.let { graph.player.play(it, detail.tracks, source, detail.queuePlaylistId, shuffle = shuffled) }
            }
            val rows = detail.tracks.keyed { it.id }
            LazyColumn(state = list, contentPadding = contentPadding, modifier = Modifier.testTag("release-track-list")) {
                item {
                    DetailHeader(
                        Route.ReleasePage(id), release.artwork, release.title, release.artistName, release.artistId?.let { Route.ArtistPage(it) },
                        meta = dotted(release.kind?.let { stringResource(it.label) }, release.year?.let { stringResource(R.string.year, it) }).ifEmpty { null },
                    )
                    Spacer(Modifier.height(Space.l))
                    PlaybackActions({ play(true) }, { play(false) }, playable.isNotEmpty(),
                        trailing = detail.membership?.let { m -> { modifier -> SaveButton(m, modifier) } })
                    Spacer(Modifier.height(Space.xl))
                }
                itemsIndexed(rows, key = { _, row -> row.first }) { index, (_, track) ->
                    SongRow(track, RowLeading.Number(index + 1), subtitle = track.artist.takeIf { it != release.artistName },
                        segment = Segment(index, rows.size), modifier = Modifier.animateItem(), hideAlbumLink = true) {
                        graph.player.play(track, detail.tracks, source, detail.queuePlaylistId)
                    }
                }
                item { DetailFooter(listOfNotNull(release.year?.let { stringResource(R.string.year, it) }, durationSummary(detail.tracks))) }
                items(detail.shelves, key = { it.id }) { shelf ->
                    Column(Modifier.padding(top = Space.xl)) {
                        ShelfHeader(shelf.title, shelf.route)
                        Shelf(shelf.items)
                    }
                }
            }
        }
    }
}

// Playlist

@Composable
fun PlaylistScreen(id: String, contentPadding: PaddingValues) {
    val graph = LocalGraph.current
    val loader = rememberLoader("playlist.$id", listOf(CatalogScope.PlaylistScope(id))) { graph.actions.loadPlaylist(id) }
    val list = rememberLazyListState()
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    val title = loader.value?.detail?.playlist?.title ?: ""
    Column(Modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection)) {
        DetailTopBar(title, list.scrolledPastHeader, scroll)
        PhaseContent(loader, stringResource(R.string.playlist_failed)) { read ->
            PlaylistContent(Route.PlaylistPage(id), read.detail, read.likeTicket, list, contentPadding)
        }
    }
}

@Composable
private fun PlaylistContent(route: Route, detail: PlaylistDetail, likeTicket: Long?, list: LazyListState, contentPadding: PaddingValues) {
    val graph = LocalGraph.current
    val playlist = detail.playlist
    // Further pages append here; ordinary lists retain their later pages on first-page refresh.
    // Liked songs restart pagination because an unlike can shift every later page.
    // Even an equal first page gets a new ticket when freshly loaded; its old continuations must go.
    val pages = remember(playlist.id, likeTicket) {
        PagedList(Page(detail.tracks, detail.next), Track::id) { token ->
            graph.actions.loadPlaylistPage(playlist.id, token, likeTicket).let { Page(it.tracks, it.next) }
        }
    }
    LaunchedEffect(pages, detail) { pages.replaceFirstPage(Page(detail.tracks, detail.next)) }
    LoadMoreEffect(pages, list::isNearEnd)
    val tracks = pages.items

    val playable = tracks.filter { it.isPlayable }
    val queuePlaylistId = detail.queuePlaylistId
    val source = QueueSource.Page(playlist.title, route)
    val infinite = playlist.kind == PlaylistKind.MIX || playlist.kind == PlaylistKind.RADIO
    fun play(shuffled: Boolean) {
        val start = if (shuffled) playable.randomOrNull() else playable.firstOrNull()
        start?.let { graph.player.play(it, tracks, source, queuePlaylistId, shuffle = shuffled, infinite = infinite) }
    }
    val kindLine = when (playlist.kind) {
        // The page names no owner for user playlists; don't assume it's the listener's.
        PlaylistKind.USER -> when {
            playlist.isListenersOwn -> stringResource(R.string.playlist_mine)
            playlist.owner.isEmpty() -> stringResource(R.string.kind_playlist)
            else -> stringResource(R.string.playlist_by, playlist.owner)
        }
        PlaylistKind.EDITORIAL -> stringResource(R.string.playlist_by, playlist.owner)
        PlaylistKind.MIX -> stringResource(R.string.kind_mix)
        PlaylistKind.RADIO -> stringResource(R.string.kind_radio)
        PlaylistKind.AUTOMATIC -> stringResource(R.string.kind_automatic_playlist)
    }
    val rows = tracks.keyed { it.id }
    LazyColumn(state = list, contentPadding = contentPadding) {
        item {
            DetailHeader(route, playlist.artwork, playlist.title, playlist.owner, meta = detail.summary ?: durationSummary(tracks))
            Spacer(Modifier.height(Space.l))
            val membership = detail.membership
            PlaybackActions({ play(true) }, { play(false) }, playable.isNotEmpty(), trailing = when {
                membership != null -> { modifier -> SaveButton(membership, modifier) }
                // Own lists are already in the library; both reference apps show download here.
                playlist.isListenersOwn -> { modifier ->
                    AppIconButton(AppIcons.Download, stringResource(R.string.download_unavailable), {}, enabled = false, modifier = modifier)
                }
                else -> null
            })
            Spacer(Modifier.height(Space.xl))
        }
        itemsIndexed(rows, key = { _, row -> row.first }) { index, (_, track) ->
            SongRow(track, RowLeading.Artwork, track.artist, Segment(index, rows.size), Modifier.animateItem()) {
                graph.player.play(track, tracks, source, queuePlaylistId, infinite = infinite)
            }
        }
        if (pages.failed) item { RetryRow(pages::retry) }
        item { DetailFooter(listOfNotNull(playlist.description, kindLine)) }
    }
}
