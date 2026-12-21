package dev.ema.musicprototype.ui.components

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.ema.musicprototype.R
import dev.ema.musicprototype.app.LoadFailure
import dev.ema.musicprototype.domain.LibraryArtistScope
import dev.ema.musicprototype.domain.LibraryCategory
import dev.ema.musicprototype.domain.LibraryEdit
import dev.ema.musicprototype.domain.PlaybackException
import dev.ema.musicprototype.domain.QueueSource
import dev.ema.musicprototype.domain.ReleaseKind
import dev.ema.musicprototype.domain.SearchFilter
import dev.ema.musicprototype.domain.SearchScope
import dev.ema.musicprototype.domain.Track

// The words for domain values. The domain says what something is; how it reads on screen
// lives here and in strings.xml.

@get:StringRes
val ReleaseKind.label: Int
    get() = when (this) {
        ReleaseKind.ALBUM -> R.string.kind_album
        ReleaseKind.SINGLE -> R.string.kind_single
        ReleaseKind.EP -> R.string.kind_ep
    }

@get:StringRes
val LibraryCategory.title: Int
    get() = when (this) {
        LibraryCategory.PLAYLISTS -> R.string.kind_playlist
        LibraryCategory.SONGS -> R.string.kind_song
        LibraryCategory.ALBUMS -> R.string.kind_album
        LibraryCategory.ARTISTS -> R.string.kind_artist
    }

@get:StringRes
val LibraryArtistScope.title: Int
    get() = when (this) {
        LibraryArtistScope.LIBRARY -> R.string.library_artists
        LibraryArtistScope.SUBSCRIBED -> R.string.library_subscriptions
    }

@get:StringRes
val SearchFilter.title: Int
    get() = when (this) {
        SearchFilter.TOP -> R.string.search_filter_top
        SearchFilter.SONGS -> R.string.kind_song
        SearchFilter.ALBUMS -> R.string.kind_album
        SearchFilter.ARTISTS -> R.string.kind_artist
        SearchFilter.PLAYLISTS -> R.string.kind_playlist
    }

@get:StringRes
val SearchScope.title: Int
    get() = when (this) {
        SearchScope.CATALOG -> R.string.search_scope_catalog
        SearchScope.LIBRARY -> R.string.search_scope_library
    }

/** What couldn't be done, from the write that was tried. */
@get:StringRes
val LibraryEdit.failureTitle: Int
    get() = when (this) {
        is LibraryEdit.Like -> if (liked) R.string.failed_like else R.string.failed_unlike
        is LibraryEdit.Save -> if (saved) R.string.failed_save else R.string.failed_remove
        is LibraryEdit.SongInLibrary -> if (inLibrary) R.string.failed_save else R.string.failed_remove
        is LibraryEdit.Pin -> if (pinned) R.string.failed_pin else R.string.failed_unpin
    }

/** Why a request failed, in a sentence. */
@Composable
fun LoadFailure.message(): String = when (reason) {
    LoadFailure.Reason.SIGNED_OUT -> stringResource(R.string.error_signed_out)
    LoadFailure.Reason.HTTP -> stringResource(R.string.error_http, status ?: 0)
    LoadFailure.Reason.UNEXPECTED_RESPONSE -> stringResource(R.string.error_unexpected_response)
    LoadFailure.Reason.NOT_FOUND -> stringResource(R.string.error_not_found)
    LoadFailure.Reason.OFFLINE -> stringResource(R.string.error_offline)
    LoadFailure.Reason.OTHER -> detail ?: stringResource(R.string.error_unknown)
}

/** Why a song stopped playing, in a sentence. */
@Composable
fun playbackFailureMessage(error: Throwable): String = when (error) {
    is PlaybackException.SignedOut -> stringResource(R.string.error_signed_out)
    is PlaybackException.Unplayable -> stringResource(R.string.playback_unplayable)
    is PlaybackException.NoAudioFormat -> stringResource(R.string.playback_no_format)
    is PlaybackException.SolverOutdated -> stringResource(R.string.playback_solver_outdated, error.playerId)
    is PlaybackException.SolverFailed, is PlaybackException.UnexpectedResponse -> stringResource(R.string.playback_solver)
    is PlaybackException.NoVideoFormat -> stringResource(R.string.playback_no_video)
    is PlaybackException.Http -> stringResource(R.string.playback_http, error.status)
    is PlaybackException.Offline -> stringResource(R.string.error_offline)
    else -> stringResource(R.string.error_unknown)
}

/** The queue header's second line. */
@Composable
fun QueueSource.label(): String = when (this) {
    is QueueSource.Mix -> stringResource(R.string.source_mix, title)
    is QueueSource.Radio -> stringResource(R.string.source_radio, name)
    is QueueSource.Page -> title
    QueueSource.LibrarySongs -> stringResource(R.string.library_songs)
    is QueueSource.ArtistSongs -> stringResource(R.string.source_artist_songs, artist)
}

/** "18곡, 64분" for fixture lists; the service supplies its own line. */
@Composable
fun durationSummary(tracks: List<Track>): String =
    stringResource(R.string.duration_summary, tracks.size, Math.round(tracks.sumOf { it.duration ?: 0.0 } / 60).toInt())

/** Parts of a line joined with " · ". */
@Composable
fun dotted(vararg parts: String?): String = parts.filterNotNull().filter { it.isNotEmpty() }.joinToString(stringResource(R.string.separator_dot))
