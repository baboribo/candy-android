package dev.ema.musicprototype.domain

// Domain values shared by the fixtures and the InnerTube catalog.
// Shapes follow what YouTube Music pages actually return (see the iOS spike HANDOFF):
// fields the service sometimes omits are nullable rather than invented.

enum class ArtworkTheme { MIDNIGHT, CORAL, AMBER, FOREST, OCEAN, VIOLET }

/** A fixture's local placeholder, or the service's own image. */
sealed interface Artwork {
    data class Theme(val theme: ArtworkTheme) : Artwork
    data class Remote(val url: String) : Artwork {
        /** The same image at [px] square, for Google's resizable image URLs (`…=w544-h544…`); other URLs as they are. */
        fun sized(px: Int): String = if ("googleusercontent.com" in url) SizePattern.replace(url, "=w$px-h$px") else url

        /** Stable URL sizes keep tiny list images cheap without changing the player artwork. */
        fun sizedFor(displayedPx: Int): String {
            if (displayedPx <= 0) return url
            return sized(RequestSizes.firstOrNull { it >= displayedPx } ?: RequestSizes.last())
        }

        private companion object {
            val SizePattern = Regex("""=w\d+-h\d+""")
            val RequestSizes = intArrayOf(96, 160, 256, 384, 544)
        }
    }

    companion object {
        val Midnight: Artwork = Theme(ArtworkTheme.MIDNIGHT)
        val Coral: Artwork = Theme(ArtworkTheme.CORAL)
        val Amber: Artwork = Theme(ArtworkTheme.AMBER)
        val Forest: Artwork = Theme(ArtworkTheme.FOREST)
        val Ocean: Artwork = Theme(ArtworkTheme.OCEAN)
        val Violet: Artwork = Theme(ArtworkTheme.VIOLET)
    }
}

/** An action the service offered on an item in one response. Opaque to the UI. */
data class ServiceAction(val token: String)

/**
 * A two-way switch the service offers on an item (보관함 저장, 다시 듣기 고정):
 * the action for each direction from the same response, and the state when the service says.
 */
data class ServiceToggle(
    val turnOn: ServiceAction,
    val turnOff: ServiceAction,
    /** Null when the response doesn't say (a song's library state outside the library). */
    val isOn: Boolean?,
)

data class Track(
    val id: String,
    val title: String,
    /** Display string as the service formats it (may list several artists). */
    val artist: String,
    val artistId: String?,
    val album: String,
    val releaseId: String?,
    val artwork: Artwork,
    /** Seconds; null where the listing omits it (Home shelves). */
    val duration: Double?,
    val isExplicit: Boolean = false,
    /** The service greys out rows it won't play here (region, removed uploads). */
    val isPlayable: Boolean = true,
    val libraryToggle: ServiceToggle? = null,
    val pinToggle: ServiceToggle? = null,
)

/** YouTube Music labels releases as Album, Single or EP; the page grammar is shared. */
enum class ReleaseKind { ALBUM, SINGLE, EP }

data class Release(
    val id: String,
    val title: String,
    /** Null when the listing doesn't say (artist carousels show only the year). */
    val kind: ReleaseKind?,
    val artistName: String,
    val artistId: String?,
    val year: Int?,
    val artwork: Artwork,
    val trackIds: List<String>,
)

/** Distinct because each comes from a different source and is edited and refreshed differently. */
enum class PlaylistKind { USER, EDITORIAL, MIX, RADIO, AUTOMATIC }

data class Playlist(
    val id: String,
    val title: String,
    val kind: PlaylistKind,
    val owner: String,
    val description: String?,
    val artwork: Artwork,
    val trackIds: List<String>,
    /** Whether the listener owns (can edit) it; null when the source doesn't say. */
    val isOwned: Boolean? = null,
) {
    /** Own lists offer download instead of save; fixtures infer it from the kind. */
    val isListenersOwn: Boolean get() = isOwned ?: (kind == PlaylistKind.USER || kind == PlaylistKind.AUTOMATIC)
}

data class Artist(
    val id: String,
    val name: String,
    val artwork: Artwork,
    val description: String?,
    /** The listing's own second line: "27곡" for library artists, "구독자 60.1만명" for subscriptions. */
    val byline: String? = null,
)

/** Anything a shelf, search result or library entry can point at. */
sealed interface BrowseItem {
    val id: String

    data class TrackItem(val track: Track) : BrowseItem { override val id get() = "track.${track.id}" }
    data class ReleaseItem(val release: Release) : BrowseItem { override val id get() = "release.${release.id}" }
    data class PlaylistItem(val playlist: Playlist) : BrowseItem { override val id get() = "playlist.${playlist.id}" }
    data class ArtistItem(val artist: Artist) : BrowseItem { override val id get() = "artist.${artist.id}" }

    val route: Route?
        get() = when (this) {
            is TrackItem -> null
            is ReleaseItem -> Route.ReleasePage(release.id)
            is PlaylistItem -> Route.PlaylistPage(playlist.id)
            is ArtistItem -> Route.ArtistPage(artist.id)
        }

    val title: String
        get() = when (this) {
            is TrackItem -> track.title
            is ReleaseItem -> release.title
            is PlaylistItem -> playlist.title
            is ArtistItem -> artist.name
        }

    val subtitle: String
        get() = when (this) {
            is TrackItem -> track.artist
            is ReleaseItem -> release.artistName
            is PlaylistItem -> if (playlist.kind == PlaylistKind.MIX) playlist.description ?: playlist.owner else playlist.owner
            is ArtistItem -> artist.byline.orEmpty()
        }

    val artwork: Artwork
        get() = when (this) {
            is TrackItem -> track.artwork
            is ReleaseItem -> release.artwork
            is PlaylistItem -> playlist.artwork
            is ArtistItem -> artist.artwork
        }

    val isArtist: Boolean get() = this is ArtistItem
}

/** Navigation values are identifiers so stacks stay cheap to store. */
sealed interface Route {
    data class ReleasePage(val id: String) : Route
    data class PlaylistPage(val id: String) : Route
    data class ArtistPage(val id: String) : Route
    data class LibraryPage(val category: LibraryCategory) : Route
    /** 설정 and the pages under it. */
    data object Settings : Route
    data object PlaybackSettings : Route
    data object LyricsSettings : Route
    data object DisplaySettings : Route
    data object AmbientSettings : Route
    data object StorageSettings : Route
    data object AboutSettings : Route
    data object DeveloperFlags : Route
    data object SettingsSearch : Route
}

/** The library categories YouTube Music exposes. */
enum class LibraryCategory { PLAYLISTS, SONGS, ALBUMS, ARTISTS }

/** A tile in the 빠른 선곡 grid: YouTube Music's listen-again module, pinned items first. */
data class QuickPick(val item: BrowseItem, val pinned: Boolean) {
    val id: String get() = item.id
}
