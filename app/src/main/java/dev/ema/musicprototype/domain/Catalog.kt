package dev.ema.musicprototype.domain

/** Home as the service lays it out: its shelves, titles and order. */
data class HomeFeed(
    val sections: List<HomeSection>,
    /** Fixture feeds say so on screen; live feeds don't. */
    val isSample: Boolean = false,
    /** Each card's 다시 듣기 pin switch, by item id. */
    val pins: Map<String, ServiceToggle> = emptyMap(),
)

data class HomeSection(val id: String, val title: String, val content: Content) {
    sealed interface Content {
        /** 빠른 선곡, shown first as the paged grid (H1). */
        data class QuickPicks(val picks: List<QuickPick>) : Content
        /** Song list; [rowsPerPage] pages it horizontally as the service does, null stacks it. */
        data class Songs(val tracks: List<Track>, val rowsPerPage: Int?) : Content
        data class Items(val items: List<BrowseItem>) : Content
    }
}

/** Result-type chips shared by Apple Music and YouTube Music search. */
enum class SearchFilter { TOP, SONGS, ALBUMS, ARTISTS, PLAYLISTS }

/**
 * YouTube Music searches its catalog or the listener's library. The library scope is the
 * service's own: library songs, albums, artists and the listener's own playlists, not
 * other people's saved playlists.
 */
enum class SearchScope { CATALOG, LIBRARY }

data class SearchResults(val top: BrowseItem?, val items: List<BrowseItem>)

/** Whether a release or playlist is saved, and the id the service saves it under. */
data class LibraryMembership(val listId: String, val isSaved: Boolean)

/** Opaque to the UI; only the catalog that issued it can use it. */
data class CatalogContinuation(val token: String)

data class DetailShelf(val id: String, val title: String, val route: Route? = null, val items: List<BrowseItem>)

data class ReleaseDetail(
    val release: Release,
    val tracks: List<Track>,
    /** The release's playlist on the service (`OLAK5uy_…`), which its queue is built from. */
    val queuePlaylistId: String? = null,
    /** Titled by the service ("맞춤 발표곡"); may hold other artists' releases. */
    val shelves: List<DetailShelf>,
    /** Null when the page offers no save toggle. */
    val membership: LibraryMembership? = null,
)

data class PlaylistDetail(
    val playlist: Playlist,
    val tracks: List<Track>,
    /** The service's own count line ("1,110곡 • 6시간 이상"); null computes it from [tracks]. */
    val summary: String? = null,
    val next: CatalogContinuation? = null,
    /** The service playlist behind the page, which its queue is built from (null on fixtures). */
    val queuePlaylistId: String? = null,
    /** Null for the listener's own lists (already in the library) and when unknown. */
    val membership: LibraryMembership? = null,
    /** True only if the response's playlist rows and continuation were structurally readable. */
    val membershipReadable: Boolean = false,
) {
    data class Page(val tracks: List<Track>, val next: CatalogContinuation?, val membershipReadable: Boolean = false)
}

data class ArtistDetail(
    val artist: Artist,
    val sections: List<Section>,
    /** The header's 믹스 (RDEM…) and 셔플 (RDAO…) queues. */
    val radioPlaylistId: String? = null,
    val shufflePlaylistId: String? = null,
) {
    data class Section(val id: String, val title: String, val content: Content)

    sealed interface Content {
        /** [playlistId]: the service's list of all the artist's songs, which a song tapped here plays on into. */
        data class Songs(val tracks: List<Track>, val playlistId: String? = null) : Content
        data class Items(val items: List<BrowseItem>) : Content
    }

    val songs: List<Track> get() = sections.flatMap { (it.content as? Content.Songs)?.tracks.orEmpty() }
}

/** The library root: the listener's pinned items, then recent activity. */
data class LibraryFeed(val pinned: List<BrowseItem>, val recent: List<BrowseItem>)

data class LibraryPage(val items: List<BrowseItem>, val next: CatalogContinuation? = null)

/** The 아티스트 screen's two lists, which are different things on the service. */
enum class LibraryArtistScope {
    /** Artists of the songs in the library ("27곡"). */
    LIBRARY,
    /** Subscribed artist channels ("구독자 N명"). */
    SUBSCRIBED,
}

/** A reversible change to the listener's account. Each case has an exact inverse. */
sealed interface LibraryEdit {
    data class Like(val videoId: String, val liked: Boolean) : LibraryEdit
    data class Save(val listId: String, val saved: Boolean) : LibraryEdit
    data class SongInLibrary(val toggle: ServiceToggle, val inLibrary: Boolean) : LibraryEdit
    data class Pin(val toggle: ServiceToggle, val pinned: Boolean) : LibraryEdit
}

/** Data a write can make stale. Screens holding that data reload when its revision changes. */
sealed interface CatalogScope {
    data class PlaylistScope(val id: String) : CatalogScope
    data object Library : CatalogScope
    data object Home : CatalogScope
}

/** Why the catalog couldn't answer. The messages are for logs; screens word each case themselves. */
sealed class CatalogException(message: String) : Exception(message) {
    class SignedOut : CatalogException("not signed in, or the session expired")
    class Http(val status: Int) : CatalogException("HTTP $status")
    class UnexpectedResponse : CatalogException("unexpected response")
    class NotFound : CatalogException("not found")
    class Offline : CatalogException("offline")
}

/**
 * Where browse data comes from. The UI asks for domain values; how requests are
 * made and authenticated stays behind this boundary.
 */
interface MusicCatalog {
    /** Exact account-liked playlist page, not the general library or another automatic playlist. */
    val likedSongsPageId: String? get() = null
    suspend fun home(): HomeFeed
    /** Provides usable Home shelves before later continuations finish. */
    suspend fun homeProgressively(onPage: (HomeFeed) -> Unit): HomeFeed = home().also(onPage)
    suspend fun search(query: String, filter: SearchFilter, scope: SearchScope): SearchResults
    suspend fun release(id: String): ReleaseDetail
    suspend fun artist(id: String): ArtistDetail
    suspend fun playlist(id: String): PlaylistDetail
    suspend fun playlistPage(continuation: CatalogContinuation): PlaylistDetail.Page
    suspend fun library(): LibraryFeed
    suspend fun library(category: LibraryCategory): LibraryPage
    suspend fun libraryArtists(scope: LibraryArtistScope): LibraryPage
    suspend fun libraryPage(continuation: CatalogContinuation): LibraryPage
    suspend fun queue(seed: QueueSeed): QueuePage
    suspend fun queuePage(continuation: CatalogContinuation): QueuePage

    /** A read-only, exact media lookup; never install its radio or continuation into playback.
     * The existing watch-next endpoint preserves the service's media kind, counterpart and map.
     * A non-matching or blocked response is not permission to invent a song entry. */
    suspend fun resolveQueueItem(track: Track): QueueItem? {
        val page = queue(QueueSeed.Radio(track))
        fun matches(item: QueueItem) = item.track.id == track.id || item.counterpart?.track?.id == track.id
        val selected = page.selectedIndex?.let(page.items::getOrNull)
        return (selected?.takeIf(::matches) ?: page.items.firstOrNull(::matches))
            ?.takeIf { item -> item.isPlayable && listOfNotNull(item.primary, item.counterpart).any {
                it.track.id == track.id && it.track.isPlayable
            } }
    }

    /** Applies the edit on the service; returns the scopes whose data it changed. */
    suspend fun apply(edit: LibraryEdit): Set<CatalogScope>

    /** The signed-in account as the service's account menu shows it; null when it shows none. */
    suspend fun profile(): AccountProfile?
}

/** The signed-in account: what the service's account menu shows at its top. */
data class AccountProfile(
    /** The account's name, or its handle when it has no name; null when the menu shows neither. */
    val name: String?,
    /** "@handle"; null when the account has no channel handle. */
    val handle: String?,
    val photo: Artwork?,
    /** The account's own channel page on YouTube Music, when the menu links to it. */
    val channelUrl: String?,
)
