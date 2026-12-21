package dev.ema.musicprototype.data.innertube

import dev.ema.musicprototype.domain.AccountProfile
import dev.ema.musicprototype.domain.ArtistDetail
import dev.ema.musicprototype.domain.BrowseItem
import dev.ema.musicprototype.domain.CatalogContinuation
import dev.ema.musicprototype.domain.CatalogException
import dev.ema.musicprototype.domain.CatalogScope
import dev.ema.musicprototype.domain.HomeFeed
import dev.ema.musicprototype.domain.LibraryArtistScope
import dev.ema.musicprototype.domain.LibraryCategory
import dev.ema.musicprototype.domain.LibraryEdit
import dev.ema.musicprototype.domain.LibraryFeed
import dev.ema.musicprototype.domain.LibraryPage
import dev.ema.musicprototype.domain.MusicCatalog
import dev.ema.musicprototype.domain.PlaylistDetail
import dev.ema.musicprototype.domain.QueueItem
import dev.ema.musicprototype.domain.QueuePage
import dev.ema.musicprototype.domain.QueueSeed
import dev.ema.musicprototype.domain.ReleaseDetail
import dev.ema.musicprototype.domain.SearchFilter
import dev.ema.musicprototype.domain.SearchResults
import dev.ema.musicprototype.domain.SearchScope
import dev.ema.musicprototype.domain.ServiceAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** One InnerTube request/response exchange. */
fun interface InnerTubeTransport {
    suspend fun post(endpoint: String, body: Map<String, Json>): Json
}

/** Browse data from the user's own YouTube Music session. */
class LiveMusicCatalog(private val client: InnerTubeTransport) : MusicCatalog {
    override val likedSongsPageId = PlaylistIds.LIKED_SONGS_PAGE

    override suspend fun home(): HomeFeed = homeProgressively {}

    override suspend fun homeProgressively(onPage: (HomeFeed) -> Unit): HomeFeed {
        val shelves = mutableListOf<Json>()
        var page = client.post("browse", mapOf("browseId" to Json.of(BrowseIds.HOME)))
        var list = page.at("contents.singleColumnBrowseResultsRenderer.tabs.0.tabRenderer.content.sectionListRenderer")
            ?: throw CatalogException.UnexpectedResponse()
        var requests = 1
        var feed = HomeFeed(emptyList())
        // Publish each page immediately; the remaining continuations do not block the first shelf.
        while (true) {
            shelves += list["contents"]?.array.orEmpty()
            feed = withContext(Dispatchers.Default) { HomeParsing.feed(shelves) }
            if (feed.sections.isNotEmpty()) onPage(feed)
            val token = list.at("continuations.0.nextContinuationData.continuation")?.string
            if (token == null || requests >= HOME_MAX_PAGES) break
            page = browseContinuation(token)
            list = page.at("continuationContents.sectionListContinuation") ?: break
            requests++
        }
        return feed
    }

    /** Retry transient browse continuation failures without losing loaded Home or Library pages. */
    private suspend fun browseContinuation(token: String): Json {
        var retryDelayMs = 1_000L
        repeat(3) {
            try {
                return client.post("browse", mapOf("continuation" to Json.of(token)))
            } catch (e: CatalogException) {
                if (e !is CatalogException.Offline &&
                    (e !is CatalogException.Http || e.status != 408 && e.status != 429 && e.status !in 500..599)
                ) throw e
                delay(retryDelayMs)
                retryDelayMs *= 2
            }
        }
        return client.post("browse", mapOf("continuation" to Json.of(token)))
    }

    override suspend fun search(query: String, filter: SearchFilter, scope: SearchScope): SearchResults {
        val body = mutableMapOf("query" to Json.of(query))
        val params = if (scope == SearchScope.LIBRARY) SearchParsing.libraryParams[filter] else SearchParsing.params[filter]
        params?.let { body["params"] = Json.of(it) }
        val response = client.post("search", body)
        return withContext(Dispatchers.Default) {
            var results = SearchParsing.results(response)
            if (scope == SearchScope.LIBRARY) {
                var items = results.items.map(LibraryParsing::inLibrary)
                // No playlist chip is known for the library tab; narrow its own results by kind.
                if (filter == SearchFilter.PLAYLISTS) items = items.filterIsInstance<BrowseItem.PlaylistItem>()
                results = results.copy(items = items)
            }
            results
        }
    }

    override suspend fun release(id: String): ReleaseDetail =
        ReleaseParsing.detail(client.post("browse", mapOf("browseId" to Json.of(id))), id) ?: throw CatalogException.UnexpectedResponse()

    override suspend fun artist(id: String): ArtistDetail =
        ArtistParsing.detail(client.post("browse", mapOf("browseId" to Json.of(id))), id) ?: throw CatalogException.UnexpectedResponse()

    override suspend fun playlist(id: String): PlaylistDetail =
        PlaylistParsing.detail(client.post("browse", mapOf("browseId" to Json.of(id))), id) ?: throw CatalogException.UnexpectedResponse()

    override suspend fun playlistPage(continuation: CatalogContinuation): PlaylistDetail.Page =
        PlaylistParsing.page(client.post("browse", mapOf("continuation" to Json.of(continuation.token))))

    override suspend fun library(): LibraryFeed {
        val response = client.post("browse", mapOf("browseId" to Json.of(BrowseIds.LIBRARY_LANDING)))
        return withContext(Dispatchers.Default) { LibraryParsing.feed(response) }
    }

    override suspend fun library(category: LibraryCategory): LibraryPage {
        val id = when (category) {
            LibraryCategory.PLAYLISTS -> BrowseIds.LIBRARY_PLAYLISTS
            LibraryCategory.SONGS -> BrowseIds.LIBRARY_SONGS
            LibraryCategory.ALBUMS -> BrowseIds.LIBRARY_ALBUMS
            LibraryCategory.ARTISTS -> BrowseIds.LIBRARY_SONG_ARTISTS
        }
        val response = client.post("browse", mapOf("browseId" to Json.of(id)))
        return withContext(Dispatchers.Default) { LibraryParsing.page(response) }
    }

    override suspend fun libraryArtists(scope: LibraryArtistScope): LibraryPage = when (scope) {
        LibraryArtistScope.LIBRARY -> library(LibraryCategory.ARTISTS)
        LibraryArtistScope.SUBSCRIBED -> {
            val response = client.post("browse", mapOf("browseId" to Json.of(BrowseIds.LIBRARY_SUBSCRIPTIONS)))
            withContext(Dispatchers.Default) { LibraryParsing.page(response) }
        }
    }

    override suspend fun libraryPage(continuation: CatalogContinuation): LibraryPage {
        val response = browseContinuation(continuation.token)
        return withContext(Dispatchers.Default) { LibraryParsing.page(response) }
    }

    /** The service's own queue (`/next`), as its web player requests it. */
    override suspend fun queue(seed: QueueSeed): QueuePage {
        val body = mutableMapOf("isAudioOnly" to Json.of(true), "enablePersistentPlaylistPanel" to Json.of(true))
        when (seed) {
            is QueueSeed.Radio -> {
                body["videoId"] = Json.of(seed.track.id)
                body["playlistId"] = Json.of(PlaylistIds.songRadio(seed.track.id))
                body["params"] = Json.of(RADIO_PARAMS)
            }
            is QueueSeed.FromList -> {
                // No service playlist to ask for: keep the list as shown.
                val playlistId = seed.playlistId
                    ?: return QueuePage(seed.tracks.mapIndexed { i, t -> QueueItem.local(t, "local.$i.${t.id}") },
                        seed.tracks.indexOfFirst { it.id == seed.start.id }.takeIf { it >= 0 })
                body["videoId"] = Json.of(seed.start.id)
                body["playlistId"] = Json.of(playlistId)
            }
            is QueueSeed.ArtistMix -> {
                val playlistId = seed.playlistId
                    ?: return QueuePage(seed.songs.mapIndexed { i, t -> QueueItem.local(t, "local.$i.${t.id}") }, if (seed.songs.isEmpty()) null else 0)
                body["playlistId"] = Json.of(playlistId)
            }
            is QueueSeed.Automix -> {
                body["playlistId"] = Json.of(seed.playlistId)
                seed.params?.let { body["params"] = Json.of(it) }
            }
        }
        return QueueParsing.page(client.post("next", body)) ?: throw CatalogException.UnexpectedResponse()
    }

    override suspend fun queuePage(continuation: CatalogContinuation): QueuePage =
        QueueParsing.page(client.post("next", mapOf("continuation" to Json.of(continuation.token)))) ?: throw CatalogException.UnexpectedResponse()

    /**
     * Writes send only ids or the response's own feedback tokens. Verified on the account (iOS, 2026-09-29):
     * `like/like` also adds the song to the library's songs; `like/removelike` leaves it there.
     */
    override suspend fun apply(edit: LibraryEdit): Set<CatalogScope> = when (edit) {
        is LibraryEdit.Like -> {
            client.post(if (edit.liked) "like/like" else "like/removelike", mapOf("target" to Json.obj("videoId" to Json.of(edit.videoId))))
            setOf(CatalogScope.PlaylistScope(PlaylistIds.LIKED_SONGS_PAGE), CatalogScope.Library)
        }
        is LibraryEdit.Save -> {
            client.post(if (edit.saved) "like/like" else "like/removelike", mapOf("target" to Json.obj("playlistId" to Json.of(edit.listId))))
            setOf(CatalogScope.Library)
        }
        is LibraryEdit.SongInLibrary -> {
            feedback(if (edit.inLibrary) edit.toggle.turnOn else edit.toggle.turnOff)
            setOf(CatalogScope.Library)
        }
        is LibraryEdit.Pin -> {
            feedback(if (edit.pinned) edit.toggle.turnOn else edit.toggle.turnOff)
            setOf(CatalogScope.Home, CatalogScope.Library)
        }
    }

    /**
     * Developer flag: the key paths of the last account menu response, without any values, to
     * check the response's shape on a real account.
     */
    var lastAccountMenuShape: List<String> = emptyList()
        private set

    override suspend fun profile(): AccountProfile? {
        val response = client.post("account/account_menu", emptyMap())
        lastAccountMenuShape = response.shape()
        return AccountParsing.profile(response)
    }

    private suspend fun feedback(action: ServiceAction) {
        val response = client.post("feedback", mapOf("feedbackTokens" to Json.arr(Json.of(action.token))))
        if (response.at("feedbackResponses.0.isProcessed")?.bool != true) throw CatalogException.UnexpectedResponse()
    }
}
