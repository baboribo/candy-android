@file:OptIn(ExperimentalMaterial3Api::class)

package dev.ema.musicprototype.ui.screens

import dev.ema.musicprototype.ui.icons.AppIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import dev.ema.musicprototype.ui.components.AppChip
import dev.ema.musicprototype.ui.components.AppIconButton
import dev.ema.musicprototype.ui.components.AppFilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import dev.ema.musicprototype.ui.components.AppSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.ema.musicprototype.R
import dev.ema.musicprototype.domain.ArtistDetail
import dev.ema.musicprototype.domain.Artwork
import dev.ema.musicprototype.domain.QueueSource
import dev.ema.musicprototype.domain.Route
import dev.ema.musicprototype.domain.Track
import dev.ema.musicprototype.ui.components.ArtworkImage
import dev.ema.musicprototype.ui.components.DetailTopBar
import dev.ema.musicprototype.ui.components.LocalGraph
import dev.ema.musicprototype.ui.components.PhaseContent
import dev.ema.musicprototype.ui.components.RowLeading
import dev.ema.musicprototype.ui.components.Segment
import dev.ema.musicprototype.ui.components.Shelf
import dev.ema.musicprototype.ui.components.ShelfHeader
import dev.ema.musicprototype.ui.components.SongRow
import dev.ema.musicprototype.ui.components.description
import dev.ema.musicprototype.ui.components.pageMargin
import dev.ema.musicprototype.ui.components.rememberLoader
import dev.ema.musicprototype.ui.components.sharedPageArt
import dev.ema.musicprototype.ui.theme.Space

/** The artist banner's crop: the service's banners are 2880×1200; fixtures are square. */
private const val BANNER_ASPECT = 4f / 3f

@Composable
fun ArtistScreen(id: String, contentPadding: PaddingValues) {
    val graph = LocalGraph.current
    val loader = rememberLoader("artist.$id") { graph.catalog.artist(id) }
    val list = rememberLazyListState()
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    var about by remember { mutableStateOf(false) }
    // Subscribing goes through the official page on the service (attestation); this is session-only.
    var subscribed by remember(id) { mutableStateOf(false) }
    val name = loader.value?.artist?.name ?: ""

    Box(Modifier.fillMaxSize().testTag("artist-page-$id").nestedScroll(scroll.nestedScrollConnection)) {
        PhaseContent(loader, stringResource(R.string.artist_failed)) { detail ->
            val artist = detail.artist
            LazyColumn(state = list, contentPadding = contentPadding) {
                item {
                    Box(Modifier.fillMaxWidth()) {
                        // Wide banners (2880×1200) on the service; fixtures are square and cropped.
                        ArtworkImage(artist.artwork, RectangleShape, Modifier.sharedPageArt(Route.ArtistPage(id)).fillMaxWidth().aspectRatio(BANNER_ASPECT), square = false)
                        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent, MaterialTheme.colorScheme.surface))))
                        Text(artist.name, style = MaterialTheme.typography.displaySmall,
                            modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = pageMargin).semantics { heading() })
                    }
                    Spacer(Modifier.height(Space.l))
                    Row(Modifier.fillMaxWidth().padding(horizontal = pageMargin), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                        AppChip(
                            if (subscribed) stringResource(R.string.artist_subscribed) else stringResource(R.string.artist_subscribe),
                            selected = subscribed,
                            onClick = { subscribed = !subscribed },
                        )
                        AppIconButton(AppIcons.Info, stringResource(R.string.artist_about), { about = true }, enabled = artist.description != null)
                        Spacer(Modifier.weight(1f))
                        AppFilledIconButton(
                            AppIcons.PlayFilled, stringResource(R.string.artist_play_radio, artist.name),
                            onClick = { graph.player.startRadio(artist, detail.songs, detail.radioPlaylistId) },
                            enabled = detail.songs.isNotEmpty() || detail.radioPlaylistId != null,
                        )
                    }
                }
                items(detail.sections, key = { it.id }) { section -> ArtistSectionView(detail, section, Modifier.animateItem()) }
            }
            if (about) AppSheet(onDismissRequest = { about = false }) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
                    Text(artist.name, style = MaterialTheme.typography.titleLarge)
                    Text(artist.description ?: "", style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        DetailTopBar(name, list.scrolledPastHeader, scroll, overContent = !list.scrolledPastHeader)
    }
}

@Composable
private fun ArtistSectionView(detail: ArtistDetail, section: ArtistDetail.Section, modifier: Modifier) {
    val graph = LocalGraph.current
    Column(modifier.padding(top = Space.xl)) {
        ShelfHeader(section.title)
        when (val content = section.content) {
            is ArtistDetail.Content.Songs -> Column {
                val playable = content.tracks.filter { it.isPlayable }
                val shown = content.tracks.take(5)
                shown.forEachIndexed { i, track ->
                    SongRow(track, RowLeading.Artwork, releaseLine(track), Segment(i, shown.size)) {
                        graph.player.play(track, playable, QueueSource.ArtistSongs(detail.artist.name, detail.artist.id), content.playlistId)
                    }
                }
            }
            is ArtistDetail.Content.Items -> Shelf(content.items)
        }
    }
}

/** "Room for Echoes" — the album the song comes from, as the artist page lists it. */
private fun releaseLine(track: Track): String = track.album.ifEmpty { track.artist }
