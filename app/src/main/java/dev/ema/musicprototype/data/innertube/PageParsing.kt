package dev.ema.musicprototype.data.innertube

import dev.ema.musicprototype.domain.AccountProfile
import dev.ema.musicprototype.domain.Artist
import dev.ema.musicprototype.domain.ArtistDetail
import dev.ema.musicprototype.domain.Artwork
import dev.ema.musicprototype.domain.BrowseItem
import dev.ema.musicprototype.domain.CatalogContinuation
import dev.ema.musicprototype.domain.DetailShelf
import dev.ema.musicprototype.domain.HomeFeed
import dev.ema.musicprototype.domain.HomeSection
import dev.ema.musicprototype.domain.LibraryFeed
import dev.ema.musicprototype.domain.LibraryPage
import dev.ema.musicprototype.domain.MediaKind
import dev.ema.musicprototype.domain.Playlist
import dev.ema.musicprototype.domain.PlaylistDetail
import dev.ema.musicprototype.domain.PlaylistKind
import dev.ema.musicprototype.domain.QueueItem
import dev.ema.musicprototype.domain.QueuePage
import dev.ema.musicprototype.domain.QueueSeed
import dev.ema.musicprototype.domain.QueueVariant
import dev.ema.musicprototype.domain.QuickPick
import dev.ema.musicprototype.domain.Release
import dev.ema.musicprototype.domain.ReleaseDetail
import dev.ema.musicprototype.domain.SearchFilter
import dev.ema.musicprototype.domain.SearchResults
import dev.ema.musicprototype.domain.SegmentMap
import dev.ema.musicprototype.domain.ServiceLinks
import dev.ema.musicprototype.domain.ServiceToggle
import dev.ema.musicprototype.domain.Track
import java.util.UUID

// Page-level parsers, ported from the iOS LiveMusicCatalog. Response shapes and the
// reasons behind each choice are recorded in the iOS spike's Spikes/HANDOFF.md (A1–A8).

object SearchParsing {
    /** The service's own filter chips (the values its search page sends). */
    val params: Map<SearchFilter, String> = mapOf(
        SearchFilter.SONGS to "EgWKAQIIAWoSEAUQCRADEA4QChAEEBAQFRAR",
        SearchFilter.ALBUMS to "EgWKAQIYAWoSEAUQCRADEA4QChAEEBAQFRAR",
        SearchFilter.ARTISTS to "EgWKAQIgAWoSEAUQCRADEA4QChAEEBAQFRAR",
        SearchFilter.PLAYLISTS to "EgeKAQQoADgBahIQBRAJEAMQDhAKEAQQEBAVEBE=",
    )

    /** The search page's 보관함 tab (`agIYBA==`) and the chips it offers there. */
    val libraryParams: Map<SearchFilter, String> = mapOf(
        SearchFilter.TOP to "agIYBA==",
        SearchFilter.SONGS to "EgWKAQIIAWoIEAUQCRADGAQ=",
        SearchFilter.ALBUMS to "EgWKAQIYAWoIEAUQCRADGAQ=",
        SearchFilter.ARTISTS to "EgWKAQIgAWoIEAUQCRADGAQ=",
        SearchFilter.PLAYLISTS to "agIYBA==",
    )

    fun results(root: Json): SearchResults {
        // The response carries every scope's tab; results sit in the selected one.
        val tabs = root.at("contents.tabbedSearchResultsRenderer.tabs")?.array.orEmpty()
        val tab = tabs.firstOrNull { it.at("tabRenderer.selected")?.bool == true } ?: tabs.firstOrNull()
        val list = tab?.at("tabRenderer.content.sectionListRenderer")
        var top: BrowseItem? = null
        val items = mutableListOf<BrowseItem>()
        for (node in list?.get("contents")?.array.orEmpty()) {
            node["musicCardShelfRenderer"]?.let { top = ItemParsing.topResult(it) }
            // Results arrive as one shelf (filtered) or one itemSection per result (all).
            val rows = node.at("musicShelfRenderer.contents")?.array.orEmpty() + node.at("itemSectionRenderer.contents")?.array.orEmpty()
            items += rows.mapNotNull { row -> row["musicResponsiveListItemRenderer"]?.let(ItemParsing::row) }
        }
        val seen = mutableSetOf<String>()
        top?.let { seen += it.id }
        return SearchResults(top, items.filter { seen.add(it.id) })
    }
}

object HomeParsing {
    /** The iOS app shows both listen-again modules as 빠른 선곡 (the web calls the first 다시 듣기). */
    const val QUICK_PICKS_TITLE = "빠른 선곡"

    fun feed(shelves: List<Json>): HomeFeed {
        val sections = mutableListOf<HomeSection>()
        val pins = mutableMapOf<String, ServiceToggle>()
        shelves.forEachIndexed { index, node ->
            val shelf = node["musicCarouselShelfRenderer"] ?: return@forEachIndexed
            val title = shelf.at("header.musicCarouselShelfBasicHeaderRenderer.title")?.text ?: ""
            val contents = shelf["contents"]?.array.orEmpty()
            val id = "$index.$title"
            when {
                isListenAgain(shelf) -> {
                    // The 3×3 grid, first on Home (H1); pinned items already lead.
                    val picks = contents.mapNotNull { c ->
                        val card = c["musicTwoRowItemRenderer"] ?: return@mapNotNull null
                        val item = ItemParsing.card(card) ?: return@mapNotNull null
                        ItemParsing.pinToggle(card)?.let { pins[item.id] = it }
                        QuickPick(item, ItemParsing.isPinned(card))
                    }
                    if (picks.isNotEmpty()) sections.add(0, HomeSection(id, QUICK_PICKS_TITLE, HomeSection.Content.QuickPicks(picks)))
                }
                contents.any { it["musicResponsiveListItemRenderer"] != null } -> {
                    val tracks = contents.mapNotNull { c -> c["musicResponsiveListItemRenderer"]?.let(ItemParsing::track) }
                    if (tracks.isNotEmpty()) {
                        val rows = shelf["numItemsPerColumn"]?.let { it.string?.toIntOrNull() ?: it.number?.toInt() }
                        // Song 빠른 선곡 stays where the server puts it, as a row-based shelf.
                        sections += HomeSection(id, if (isSongQuickPicks(shelf)) QUICK_PICKS_TITLE else title,
                            HomeSection.Content.Songs(tracks, rows ?: 4))
                    }
                }
                else -> {
                    val items = contents.mapNotNull { c ->
                        val card = c["musicTwoRowItemRenderer"] ?: return@mapNotNull null
                        val item = ItemParsing.card(card) ?: return@mapNotNull null
                        if (item.id !in pins) ItemParsing.pinToggle(card)?.let { pins[item.id] = it }
                        item
                    }
                    if (items.isNotEmpty()) sections += HomeSection(id, title, HomeSection.Content.Items(items))
                }
            }
        }
        return HomeFeed(sections, pins = pins)
    }

    /** The listen-again module: its "more" button browses `FEmusic_listen_again`. */
    fun isListenAgain(shelf: Json) =
        shelf.at("header.musicCarouselShelfBasicHeaderRenderer.moreContentButton.buttonRenderer.navigationEndpoint.browseEndpoint.browseId")?.string == BrowseIds.LISTEN_AGAIN

    /**
     * Song 빠른 선곡: a paged row shelf with a play-all button whose every item starts that
     * song's radio (`RDAMVM<videoId>`). "Shorts에서 들은 음악" has the same shape but plays bare videos.
     */
    fun isSongQuickPicks(shelf: Json): Boolean {
        if (shelf["numItemsPerColumn"] == null) return false
        if (shelf.at("header.musicCarouselShelfBasicHeaderRenderer.moreContentButton.buttonRenderer.navigationEndpoint.watchEndpoint") == null) return false
        val rows = shelf["contents"]?.array.orEmpty().mapNotNull { it["musicResponsiveListItemRenderer"] }
        return rows.isNotEmpty() && rows.all { row ->
            val watch = row.at("overlay.musicItemThumbnailOverlayRenderer.content.musicPlayButtonRenderer.playNavigationEndpoint.watchEndpoint")
            val videoId = watch?.get("videoId")?.string
            videoId != null && watch["playlistId"]?.string == PlaylistIds.songRadio(videoId)
        }
    }
}

object ReleaseParsing {
    fun detail(root: Json, id: String): ReleaseDetail? {
        val columns = root.at("contents.twoColumnBrowseResultsRenderer")
        val header = columns?.at("tabs.0.tabRenderer.content.sectionListRenderer.contents.0.musicResponsiveHeaderRenderer") ?: return null
        // "앨범 • 2017년"; the artist is the strapline above the title.
        val subtitle = (header["subtitle"]?.text ?: "").split(" • ")
        val artistRuns = header.at("straplineTextOne.runs")?.array.orEmpty().filter { it.at("navigationEndpoint.browseEndpoint.browseId") != null }
        val artistName = header["straplineTextOne"]?.text ?: ""
        val artistId = artistRuns.firstOrNull()?.at("navigationEndpoint.browseEndpoint.browseId")?.string
        val artwork = ItemParsing.artwork(header.at("thumbnail.musicThumbnailRenderer.thumbnail.thumbnails"))
        val title = header["title"]?.text ?: ""

        val secondary = columns.at("secondaryContents.sectionListRenderer.contents")?.array.orEmpty()
        val rows = secondary.firstNotNullOfOrNull { it.at("musicShelfRenderer.contents")?.array } ?: emptyList()
        val tracks = rows.mapNotNull { r -> r["musicResponsiveListItemRenderer"]?.let(ItemParsing::track) }.map { t ->
            // Rows omit the artist when it's the release's own, and never repeat the album.
            t.copy(
                artist = t.artist.ifEmpty { artistName }, artistId = t.artistId ?: artistId,
                album = title, releaseId = id,
                artwork = if (t.artwork == Artwork.Midnight) artwork else t.artwork,
            )
        }
        val release = Release(
            id = id, title = title, kind = ItemParsing.releaseKind(subtitle.firstOrNull()),
            artistName = artistName, artistId = artistId,
            year = subtitle.mapNotNull(ItemParsing::year).lastOrNull(), artwork = artwork, trackIds = tracks.map { it.id },
        )
        val shelves = secondary.mapIndexedNotNull { index, node ->
            val carousel = node["musicCarouselShelfRenderer"] ?: return@mapIndexedNotNull null
            val items = carousel["contents"]?.array.orEmpty().mapNotNull { c -> c["musicTwoRowItemRenderer"]?.let(ItemParsing::card) }
            if (items.isEmpty()) null
            else DetailShelf("$index", carousel.at("header.musicCarouselShelfBasicHeaderRenderer.title")?.text ?: "", items = items)
        }
        return ReleaseDetail(
            release, tracks,
            queuePlaylistId = root.all("playlistId").mapNotNull { it.string }.firstOrNull { it.startsWith(PlaylistIds.RELEASE_PREFIX) },
            shelves = shelves, membership = ItemParsing.membership(header),
        )
    }
}

object ArtistParsing {
    fun detail(root: Json, id: String): ArtistDetail? {
        val header = root.at("header.musicImmersiveHeaderRenderer") ?: root.at("header.musicVisualHeaderRenderer") ?: return null
        val artist = Artist(
            id = id, name = header["title"]?.text ?: "",
            // Hero images are wide banners (up to 2880×1200); keep their own size.
            artwork = ItemParsing.artwork(header.at("thumbnail.musicThumbnailRenderer.thumbnail.thumbnails"), resize = false),
            description = header["description"]?.text,
        )
        val contents = root.at("contents.singleColumnBrowseResultsRenderer.tabs.0.tabRenderer.content.sectionListRenderer.contents")?.array.orEmpty()
        val sections = contents.mapIndexedNotNull { index, node ->
            node["musicShelfRenderer"]?.let { shelf ->
                val tracks = shelf["contents"]?.array.orEmpty().mapNotNull { r -> r["musicResponsiveListItemRenderer"]?.let(ItemParsing::track) }
                // The shelf's 더보기 opens the playlist of all the artist's songs (VL + id).
                val playlistId = shelf.at("bottomEndpoint.browseEndpoint.browseId")?.string?.removePrefix("VL")
                return@mapIndexedNotNull if (tracks.isEmpty()) null
                else ArtistDetail.Section("$index", shelf["title"]?.text ?: "", ArtistDetail.Content.Songs(tracks, playlistId))
            }
            val carousel = node["musicCarouselShelfRenderer"] ?: return@mapIndexedNotNull null
            val items = carousel["contents"]?.array.orEmpty()
                .mapNotNull { c -> c["musicTwoRowItemRenderer"]?.let(ItemParsing::card) }
                .map { attributed(it, artist) }
            if (items.isEmpty()) null
            else ArtistDetail.Section("$index", carousel.at("header.musicCarouselShelfBasicHeaderRenderer.title")?.text ?: "", ArtistDetail.Content.Items(items))
        }
        return ArtistDetail(
            artist, sections,
            radioPlaylistId = header.at("startRadioButton.buttonRenderer.navigationEndpoint.watchEndpoint.playlistId")?.string,
            shufflePlaylistId = header.at("playButton.buttonRenderer.navigationEndpoint.watchEndpoint.playlistId")?.string,
        )
    }

    /** The 앨범 shelf's cards carry only the year; the page's artist is implied. */
    private fun attributed(item: BrowseItem, artist: Artist): BrowseItem {
        if (item !is BrowseItem.ReleaseItem || item.release.artistName.isNotEmpty()) return item
        return BrowseItem.ReleaseItem(item.release.copy(artistName = artist.name, artistId = artist.id))
    }
}

object PlaylistParsing {
    fun detail(root: Json, id: String): PlaylistDetail? {
        val columns = root.at("contents.twoColumnBrowseResultsRenderer")
        val top = columns?.at("tabs.0.tabRenderer.content.sectionListRenderer.contents.0")
        // The listener's own playlists wrap the header in an editable one.
        val editable = top?.get("musicEditablePlaylistDetailHeaderRenderer")
        val header = top?.get("musicResponsiveHeaderRenderer") ?: editable?.at("header.musicResponsiveHeaderRenderer") ?: return null
        // "재생목록 • 2026", "자동 재생목록 • 2026", "믹스"; the owner is the facepile's text, when there is one.
        val label = (header["subtitle"]?.text ?: "").split(" • ").firstOrNull()
        val owner = header.at("facepile.avatarStackViewModel.text.content")?.string
        val kind = when (label) {
            "자동 재생목록", "Auto playlist" -> PlaylistKind.AUTOMATIC
            "믹스", "Mix" -> PlaylistKind.MIX
            else -> ItemParsing.playlistKind(id, owner)
        }
        val shelf = columns?.at("secondaryContents.sectionListRenderer.contents.0.musicPlaylistShelfRenderer")
        val rows = (shelf?.get("contents") as? Json.Arr)?.items
        val page = page(rows.orEmpty(), rows != null && shelf?.get("continuations") == null)
        val playlist = Playlist(
            id = id, title = header["title"]?.text ?: "", kind = kind, owner = owner ?: "",
            description = header.at("description.musicDescriptionShelfRenderer.description")?.text,
            artwork = ItemParsing.artwork(header.at("thumbnail.musicThumbnailRenderer.thumbnail.thumbnails")),
            trackIds = page.tracks.map { it.id },
            isOwned = if (editable != null) true else ItemParsing.ownership(header["buttons"]),
        )
        return PlaylistDetail(
            playlist, page.tracks, summary = header["secondSubtitle"]?.text, next = page.next,
            queuePlaylistId = PlaylistIds.ofPage(playlist.id),
            membership = if (editable != null) null else ItemParsing.membership(header),
            membershipReadable = page.membershipReadable,
        )
    }

    /** A continuation response: the next rows and, if more remain, the next token. */
    fun page(root: Json): PlaylistDetail.Page {
        val actions = (root["onResponseReceivedActions"] as? Json.Arr)?.items.orEmpty()
        val chunks = actions.mapNotNull { (it.at("appendContinuationItemsAction.continuationItems") as? Json.Arr)?.items }
        return page(chunks.flatten(), chunks.isNotEmpty() && chunks.size == actions.size)
    }

    private fun page(rows: List<Json>, readable: Boolean): PlaylistDetail.Page {
        val tracks = rows.mapNotNull { r -> r["musicResponsiveListItemRenderer"]?.let(ItemParsing::track) }
        val continuationRows = rows.filter { it["continuationItemRenderer"] != null }
        val token = continuationRows.firstNotNullOfOrNull { it.at("continuationItemRenderer.continuationEndpoint.continuationCommand.token")?.string }
        val allRowsRead = rows.none { it["musicResponsiveListItemRenderer"] != null && it["continuationItemRenderer"] != null } &&
            tracks.size + continuationRows.size == rows.size &&
            continuationRows.size <= 1 && (continuationRows.isEmpty() || !token.isNullOrBlank())
        return PlaylistDetail.Page(tracks, token?.takeIf { it.isNotBlank() }?.let(::CatalogContinuation), readable && allRowsRead)
    }
}

object LibraryParsing {
    /** The library landing grid: pinned items carry a "고정됨" badge or KEEP_OFF toggle. */
    fun feed(root: Json): LibraryFeed {
        val (nodes, _) = container(root)
        val pinned = mutableListOf<BrowseItem>()
        val recent = mutableListOf<BrowseItem>()
        for (node in nodes) {
            val card = node["musicTwoRowItemRenderer"] ?: continue
            val item = ItemParsing.card(card) ?: continue
            if (ItemParsing.isPinned(card)) pinned += item else recent += item
        }
        return LibraryFeed(pinned, recent)
    }

    /**
     * A category page or its continuation: grid cards (playlists, albums) or shelf rows (songs, artists).
     * Action entries ("새 재생목록", "모두 셔플") aren't items and are skipped.
     */
    fun page(root: Json): LibraryPage {
        val (nodes, token) = container(root)
        val items = nodes.mapNotNull { node ->
            node["musicTwoRowItemRenderer"]?.let { return@mapNotNull ItemParsing.card(it) }
            node["musicResponsiveListItemRenderer"]?.let { return@mapNotNull ItemParsing.row(it) }
            null
        }.map(::inLibrary)
        return LibraryPage(items, token?.let(::CatalogContinuation))
    }

    /** Songs listed in the library are in it, whatever their row menus say. */
    fun inLibrary(item: BrowseItem): BrowseItem {
        if (item !is BrowseItem.TrackItem) return item
        val toggle = item.track.libraryToggle ?: return item
        return BrowseItem.TrackItem(item.track.copy(libraryToggle = toggle.copy(isOn = true)))
    }

    /** First pages nest a grid or shelf in the section list; continuations return it directly. */
    private fun container(root: Json): Pair<List<Json>, String?> {
        val sections = root.at("contents.singleColumnBrowseResultsRenderer.tabs.0.tabRenderer.content.sectionListRenderer.contents")?.array.orEmpty()
        val candidates = sections.flatMap { s ->
            listOfNotNull(
                s["gridRenderer"], s["musicShelfRenderer"],
                s.at("itemSectionRenderer.contents.0.gridRenderer"), s.at("itemSectionRenderer.contents.0.musicShelfRenderer"),
            )
        } + listOfNotNull(root.at("continuationContents.gridContinuation"), root.at("continuationContents.musicShelfContinuation"))
        val list = candidates.firstOrNull() ?: return emptyList<Json>() to null
        val nodes = list["items"]?.array ?: list["contents"]?.array ?: emptyList()
        return nodes to list.at("continuations.0.nextContinuationData.continuation")?.string
    }
}

object QueueParsing {
    /** The first page (watch-next panel) or a continuation. */
    fun page(root: Json): QueuePage? {
        val panel = root.at("contents.singleColumnMusicWatchNextResultsRenderer.tabbedRenderer.watchNextTabbedResultsRenderer.tabs.0.tabRenderer.content.musicQueueRenderer.content.playlistPanelRenderer")
            ?: root.at("continuationContents.playlistPanelContinuation") ?: return null
        var selected: Int? = null
        val items = mutableListOf<QueueItem>()
        for (node in panel["contents"]?.array.orEmpty()) {
            val plain = node["playlistPanelVideoRenderer"]
            if (plain != null) {
                val variant = variant(plain) ?: continue
                if (plain["selected"]?.bool == true) selected = items.size
                items += QueueItem(entryId(plain), variant, unplayableReason = plain["unplayableText"]?.text)
                continue
            }
            val wrapper = node["playlistPanelVideoWrapperRenderer"] ?: continue
            val renderer = wrapper.at("primaryRenderer.playlistPanelVideoRenderer") ?: continue
            val primary = variant(renderer) ?: continue
            if (renderer["selected"]?.bool == true) selected = items.size
            val pair = wrapper.at("counterpart.0")
            items += QueueItem(
                id = entryId(renderer), primary = primary,
                counterpart = pair?.at("counterpartRenderer.playlistPanelVideoRenderer")?.let(::variant),
                segmentMap = pair?.get("segmentMap")?.let(::segmentMap),
                unplayableReason = renderer["unplayableText"]?.text,
            )
        }
        val token = panel.at("continuations.0.nextRadioContinuationData.continuation")?.string
            ?: panel.at("continuations.0.nextContinuationData.continuation")?.string
        // An album's last page offers its 자동 믹스 as a preview row, not an entry.
        val automix = panel["contents"]?.array.orEmpty().firstNotNullOfOrNull {
            it.at("automixPreviewVideoRenderer.content.automixPlaylistVideoRenderer.navigationEndpoint.watchPlaylistEndpoint")
        }?.let { endpoint -> endpoint["playlistId"]?.string?.let { QueueSeed.Automix(it, endpoint["params"]?.string) } }
        return QueuePage(items, selected, token?.let(::CatalogContinuation), isInfinite = panel["isInfinite"]?.bool == true, automix = automix)
    }

    private fun entryId(renderer: Json) =
        renderer["playlistSetVideoId"]?.string ?: "${renderer["videoId"]?.string ?: "?"}.${UUID.randomUUID()}"

    /** A queue row: "아티스트 • 앨범 • 연도" byline with browse runs; unplayable rows carry only the id. */
    private fun variant(renderer: Json): QueueVariant? {
        val videoId = renderer["videoId"]?.string ?: return null
        val runs = renderer.at("longBylineText.runs")?.array.orEmpty()
        fun pageType(run: Json) = ItemParsing.pageType(run.at("navigationEndpoint.browseEndpoint"))
        val artists = runs.filter { pageType(it) == "MUSIC_PAGE_TYPE_ARTIST" }
        val album = runs.firstOrNull { pageType(it) == "MUSIC_PAGE_TYPE_ALBUM" }
        val byline = renderer["shortBylineText"]?.text ?: renderer["longBylineText"]?.text ?: ""
        val kind = when (renderer.at("navigationEndpoint.watchEndpoint.watchEndpointMusicSupportedConfigs.watchEndpointMusicConfig.musicVideoType")?.string) {
            "MUSIC_VIDEO_TYPE_ATV" -> MediaKind.SONG
            "MUSIC_VIDEO_TYPE_OMV" -> MediaKind.OFFICIAL_VIDEO
            "MUSIC_VIDEO_TYPE_UGC" -> MediaKind.USER_VIDEO
            else -> MediaKind.OTHER
        }
        val track = Track(
            id = videoId, title = renderer["title"]?.text ?: "",
            artist = if (artists.isEmpty()) byline else artists.mapNotNull { it["text"]?.string }.joinToString(", "),
            artistId = artists.firstOrNull()?.at("navigationEndpoint.browseEndpoint.browseId")?.string,
            album = album?.get("text")?.string ?: "",
            releaseId = album?.at("navigationEndpoint.browseEndpoint.browseId")?.string,
            artwork = ItemParsing.artwork(renderer.at("thumbnail.thumbnails")),
            duration = ItemParsing.seconds(renderer["lengthText"]?.text)?.toDouble(),
            isExplicit = ItemParsing.isExplicit(renderer),
            isPlayable = renderer["unplayableText"] == null,
        )
        // The row menu's like toggle shows the action it would take: UNFAVORITE = liked now.
        val likeIcon = renderer.at("menu.menuRenderer.items")?.array.orEmpty()
            .mapNotNull { it.at("toggleMenuServiceItemRenderer.defaultIcon.iconType")?.string }
            .firstOrNull { it == "FAVORITE" || it == "UNFAVORITE" }
        return QueueVariant(track, kind, likeIcon?.let { it == "UNFAVORITE" })
    }

    private fun segmentMap(node: Json): SegmentMap? {
        fun ms(value: Json?): Double? = (value?.string?.toDoubleOrNull() ?: value?.number)?.div(1000)
        val segments = node["segment"]?.array.orEmpty().mapNotNull { s ->
            val primary = ms(s["primaryVideoStartTimeMilliseconds"]) ?: return@mapNotNull null
            val counterpart = ms(s["counterpartVideoStartTimeMilliseconds"]) ?: return@mapNotNull null
            val duration = ms(s["durationMilliseconds"]) ?: return@mapNotNull null
            SegmentMap.Segment(primary, counterpart, duration)
        }
        return if (segments.isEmpty()) null else SegmentMap(segments)
    }
}

/** The server's own view of the session (`logged_in` tracking param). */
val Json.loggedIn: Boolean?
    get() = at("responseContext.serviceTrackingParams")?.array.orEmpty()
        .flatMap { it["params"]?.array.orEmpty() }
        .firstOrNull { it["key"]?.string == "logged_in" }?.get("value")?.string?.let { it == "1" }

/**
 * `account/account_menu`: the popup YouTube Music's web app opens from the profile photo. Its
 * header carries the account's name, handle and photo. ytmusicapi and Metrolist read the name
 * as runs; a real account (2026-10-15) sent it as a plain string, so either is accepted, and
 * whatever of name, handle and photo is there is used.
 */
object AccountParsing {
    private const val MENU = "actions.0.openPopupAction.popup.multiPageMenuRenderer"

    fun profile(json: Json): AccountProfile? {
        val header = json.at("$MENU.header.activeAccountHeaderRenderer") ?: return null
        val name = header["accountName"]?.label?.takeIf { it.isNotBlank() }
        val handle = header["channelHandle"]?.label?.takeIf { it.isNotBlank() }
        val photo = header["accountPhoto"]?.get("thumbnails")?.takeIf { it.array.isNotEmpty() }
            ?.let { ItemParsing.artwork(it, resize = false) }
        if (name == null && handle == null && photo == null) return null
        // Without a name, the handle takes its place (and isn't repeated under it).
        val shownName = name ?: handle
        return AccountProfile(
            name = shownName,
            handle = handle?.takeIf { it != shownName },
            photo = photo,
            channelUrl = channelUrl(json),
        )
    }

    /**
     * The account's own channel among the menu's links: a browse link to a channel page (a
     * `UC…` id or a channel page type). Its place in the menu isn't confirmed on a real account.
     */
    private fun channelUrl(json: Json): String? {
        val links = json.at("$MENU.sections")?.all("compactLinkRenderer").orEmpty()
        val browse = links.mapNotNull { it.at("navigationEndpoint.browseEndpoint") }.firstOrNull { endpoint ->
            val id = endpoint["browseId"]?.string.orEmpty()
            val pageType = endpoint.at("browseEndpointContextSupportedConfigs.browseEndpointContextMusicConfig.pageType")?.string.orEmpty()
            id.startsWith("UC") || "CHANNEL" in pageType
        } ?: return null
        browse["canonicalBaseUrl"]?.string?.takeIf { it.startsWith("/") }?.let { return ServiceLinks.path(it) }
        return browse["browseId"]?.string?.let { ServiceLinks.channel(it) }
    }
}

/** A text field either way the service sends it: a plain string, simpleText or runs. */
val Json.label: String? get() = string ?: text

/**
 * Every key path in [this], with array positions folded to `[]`, ending in the value's kind
 * (`: string`, `: {}` …) rather than the value, so it is safe to show. Values are kept only for
 * keys that name kinds of things (icon and page types, signals, styles) and the menu's own labels.
 */
fun Json.shape(): List<String> {
    val shown = setOf("iconType", "pageType", "signal", "style", "popupType", "target")
    val out = LinkedHashSet<String>()
    fun walk(node: Json, path: String, key: String) {
        when (node) {
            is Json.Obj -> if (node.fields.isEmpty()) out += "$path: {}" else node.fields.forEach { (k, v) -> walk(v, if (path.isEmpty()) k else "$path.$k", k) }
            is Json.Arr -> if (node.items.isEmpty()) out += "$path: []" else node.items.forEach { walk(it, "$path[]", key) }
            // Menu item labels ("내 채널", "로그아웃") are the service's own words, not account data.
            is Json.Str -> out += if (key in shown || path.endsWith("compactLinkRenderer.title.runs[].text")) "$path = ${node.value}" else "$path: string"
            is Json.Num -> out += "$path: number"
            is Json.Bool -> out += "$path: boolean"
            else -> out += "$path: null"
        }
    }
    walk(this, "", "")
    return out.toList()
}
