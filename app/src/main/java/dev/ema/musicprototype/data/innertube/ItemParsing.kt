package dev.ema.musicprototype.data.innertube

import dev.ema.musicprototype.domain.Artist
import dev.ema.musicprototype.domain.Artwork
import dev.ema.musicprototype.domain.BrowseItem
import dev.ema.musicprototype.domain.LibraryMembership
import dev.ema.musicprototype.domain.Playlist
import dev.ema.musicprototype.domain.PlaylistKind
import dev.ema.musicprototype.domain.Release
import dev.ema.musicprototype.domain.ReleaseKind
import dev.ema.musicprototype.domain.ServiceAction
import dev.ema.musicprototype.domain.ServiceToggle
import dev.ema.musicprototype.domain.Track

/**
 * Maps InnerTube list/card renderers to domain values (port of the iOS `ItemParsing`).
 * Renderer kinds the domain can't represent yet (podcasts, episodes, profiles) return null.
 */
object ItemParsing {
    private const val SEPARATOR = " • "

    private fun bylineOf(text: String?): Pair<List<String>, List<String>> {
        val texts = (text ?: "").split(SEPARATOR).filter { it.isNotEmpty() }
        val byline = if (texts.firstOrNull()?.let(::isTypeLabel) == true) texts.drop(1) else texts
        return texts to byline
    }

    // Cards (musicTwoRowItemRenderer)

    fun card(node: Json): BrowseItem? {
        val title = node["title"]?.text ?: ""
        val runs = node.at("subtitle.runs")?.array.orEmpty()
        // Split the joined line, not the runs: bylines also carry ", " runs.
        val (_, byline) = bylineOf(node["subtitle"]?.text)
        val artwork = artwork(node.at("thumbnailRenderer.musicThumbnailRenderer.thumbnail.thumbnails"))
        val artists = artistRuns(runs)

        val browse = node.at("navigationEndpoint.browseEndpoint")
        val id = browse?.get("browseId")?.string
        val pageType = pageType(browse)
        if (id != null && pageType != null) {
            val item = page(id, pageType, title, node["subtitle"] ?: Json.Null, artwork)
            // Library cards say who owns a playlist through their menu: edit (own) or save (others').
            if (item is BrowseItem.PlaylistItem) {
                ownership(node["menu"])?.let { return BrowseItem.PlaylistItem(item.playlist.copy(isOwned = it)) }
            }
            return item
        }
        val videoId = node.at("navigationEndpoint.watchEndpoint.videoId")?.string ?: return null
        return BrowseItem.TrackItem(
            Track(
                id = videoId, title = title,
                artist = if (artists.isEmpty()) byline.firstOrNull() ?: "" else artists.joinToString(", ") { it.first },
                artistId = artists.firstOrNull()?.second, album = "", releaseId = null,
                artwork = artwork, duration = null, isExplicit = isExplicit(node),
            )
        )
    }

    // Rows (musicResponsiveListItemRenderer)

    /** A row that is either a playable item or a page (search results, library lists). */
    fun row(node: Json): BrowseItem? {
        val endpoint = node.at("navigationEndpoint.browseEndpoint")
        val id = endpoint?.get("browseId")?.string
        val pageType = pageType(endpoint)
        if (id == null || pageType == null) return track(node)?.let { BrowseItem.TrackItem(it) }
        val columns = flexColumns(node)
        return page(
            id, pageType, columns.firstOrNull()?.text ?: "", columns.getOrNull(1) ?: Json.Null,
            artwork(node.at("thumbnail.musicThumbnailRenderer.thumbnail.thumbnails")),
        )
    }

    /** Search's highlighted result card (musicCardShelfRenderer). */
    fun topResult(card: Json): BrowseItem? {
        val artwork = artwork(card.at("thumbnail.musicThumbnailRenderer.thumbnail.thumbnails"))
        val title = card["title"] ?: Json.Null
        val endpoint = title.at("runs.0.navigationEndpoint.browseEndpoint")
        val id = endpoint?.get("browseId")?.string
        val pageType = pageType(endpoint)
        if (id != null && pageType != null) return page(id, pageType, title.text ?: "", card["subtitle"] ?: Json.Null, artwork)
        val videoId = card.first("videoId")?.string ?: return null
        val artists = artistRuns(card.at("subtitle.runs")?.array.orEmpty())
        val (_, byline) = bylineOf(card["subtitle"]?.text)
        return BrowseItem.TrackItem(
            Track(
                id = videoId, title = title.text ?: "",
                artist = if (artists.isEmpty()) byline.firstOrNull() ?: "" else artists.joinToString(", ") { it.first },
                artistId = artists.firstOrNull()?.second, album = "", releaseId = null,
                artwork = artwork, duration = null, isExplicit = isExplicit(card),
                libraryToggle = libraryToggle(card), pinToggle = pinToggle(card),
            )
        )
    }

    /** Album, playlist or artist from a title and a "종류 • 아티스트 • 연도" byline. */
    private fun page(id: String, pageType: String, title: String, subtitle: Json, artwork: Artwork): BrowseItem? {
        val runs = subtitle["runs"]?.array.orEmpty()
        val (texts, byline) = bylineOf(subtitle.text)
        val artists = artistRuns(runs)
        return when (pageType) {
            "MUSIC_PAGE_TYPE_ALBUM" -> BrowseItem.ReleaseItem(
                Release(
                    id = id, title = title, kind = releaseKind(texts.firstOrNull()),
                    artistName = if (artists.isEmpty()) byline.firstOrNull { year(it) == null } ?: "" else artists.joinToString(", ") { it.first },
                    artistId = artists.firstOrNull()?.second, year = texts.mapNotNull(::year).lastOrNull(),
                    artwork = artwork, trackIds = emptyList(),
                )
            )
            "MUSIC_PAGE_TYPE_PLAYLIST" -> BrowseItem.PlaylistItem(
                Playlist(
                    id = id, title = title, kind = playlistKind(id, byline.firstOrNull()),
                    // The owner only; own lists have none, so a count ("트랙 479개", "78곡") can come first.
                    owner = byline.firstOrNull { !isCount(it) } ?: "", description = null,
                    artwork = artwork, trackIds = emptyList(),
                )
            )
            "MUSIC_PAGE_TYPE_ARTIST" -> BrowseItem.ArtistItem(
                Artist(id, title, artwork, null, byline.joinToString(SEPARATOR).ifEmpty { null })
            )
            // Library artists browse as "MPLA" + the channel id; the app opens the artist page.
            "MUSIC_PAGE_TYPE_LIBRARY_ARTIST" -> BrowseItem.ArtistItem(
                Artist(id.removePrefix("MPLA"), title, artwork, null, byline.joinToString(SEPARATOR).ifEmpty { null })
            )
            else -> null
        }
    }

    private fun flexColumns(node: Json): List<Json> =
        node["flexColumns"]?.array.orEmpty().map { it.at("musicResponsiveListItemFlexColumnRenderer.text") ?: Json.Null }

    fun track(node: Json): Track? {
        val videoId = node.at("playlistItemData.videoId")?.string
            ?: node.at("overlay.musicItemThumbnailOverlayRenderer.content.musicPlayButtonRenderer.playNavigationEndpoint.watchEndpoint.videoId")?.string
            ?: return null
        if (node.first("musicVideoType")?.string == "MUSIC_VIDEO_TYPE_PODCAST_EPISODE") return null
        val columns = flexColumns(node)
        val second = columns.getOrNull(1) ?: Json.Null
        val artists = artistRuns(second["runs"]?.array.orEmpty())
        // The album sits in its own column (3rd on search/home, 4th on artist pages) or in the byline.
        val albumRun = columns.drop(1).asSequence().flatMap { it["runs"]?.array.orEmpty() }
            .firstOrNull { pageType(it.at("navigationEndpoint.browseEndpoint")) == "MUSIC_PAGE_TYPE_ALBUM" }
        val (_, byline) = bylineOf(second.text)
        val fixed = node.at("fixedColumns.0.musicResponsiveListItemFixedColumnRenderer.text")?.text
        return Track(
            id = videoId, title = columns.firstOrNull()?.text ?: "",
            artist = if (artists.isEmpty()) byline.firstOrNull() ?: "" else artists.joinToString(", ") { it.first },
            artistId = artists.firstOrNull()?.second,
            album = albumRun?.get("text")?.string ?: "",
            releaseId = albumRun?.at("navigationEndpoint.browseEndpoint.browseId")?.string,
            artwork = artwork(node.at("thumbnail.musicThumbnailRenderer.thumbnail.thumbnails")),
            // Fixed column on albums/search; a flex column on playlist rows.
            duration = (seconds(fixed) ?: columns.drop(1).firstNotNullOfOrNull { seconds(it.text) })?.toDouble(),
            isExplicit = isExplicit(node),
            isPlayable = node["musicItemRendererDisplayPolicy"]?.string != "MUSIC_ITEM_RENDERER_DISPLAY_POLICY_GREY_OUT",
            libraryToggle = libraryToggle(node), pinToggle = pinToggle(node),
        )
    }

    // Fields

    /** A page header's save toggle (`BOOKMARK_BORDER` / `BOOKMARK`): its target list and state. */
    fun membership(header: Json?): LibraryMembership? {
        val toggle = header?.all("toggleButtonRenderer")?.firstOrNull {
            it.at("defaultIcon.iconType")?.string?.startsWith("BOOKMARK") == true
        } ?: return null
        val id = toggle.at("defaultServiceEndpoint.likeEndpoint.target.playlistId")?.string ?: return null
        return LibraryMembership(id, toggle["isToggled"]?.bool == true)
    }

    /** `EDIT` → the listener's own list; `BOOKMARK*` (save toggle) → someone else's; neither → unknown. */
    fun ownership(node: Json?): Boolean? {
        val icons = node?.all("iconType")?.mapNotNull { it.string } ?: return null
        if ("EDIT" in icons) return true
        if ("BOOKMARK" in icons || "BOOKMARK_BORDER" in icons) return false
        return null
    }

    /** The item's 다시 듣기 pin switch (`KEEP` = pin, `KEEP_OFF` = unpin). */
    fun pinToggle(node: Json): ServiceToggle? = toggle(node, off = "KEEP", on = "KEEP_OFF", knowsState = true)

    /**
     * A song row's 보관함 저장/삭제 switch. Its default is always "저장" (`BOOKMARK_BORDER`),
     * even for songs already in the library, so the state stays unknown here.
     */
    fun libraryToggle(node: Json): ServiceToggle? = toggle(node, off = "BOOKMARK_BORDER", on = "BOOKMARK", knowsState = false)

    /** A menu toggle's two feedback actions. Its default side is the action for the current state. */
    private fun toggle(node: Json, off: String, on: String, knowsState: Boolean): ServiceToggle? {
        val toggles = node.at("menu.menuRenderer.items")?.array.orEmpty().mapNotNull { it["toggleMenuServiceItemRenderer"] }
        val item = toggles.firstOrNull { it.at("defaultIcon.iconType")?.string in listOf(off, on) } ?: return null
        val first = item.at("defaultServiceEndpoint.feedbackEndpoint.feedbackToken")?.string ?: return null
        val second = item.at("toggledServiceEndpoint.feedbackEndpoint.feedbackToken")?.string ?: return null
        val isOn = item.at("defaultIcon.iconType")?.string == on
        return ServiceToggle(
            turnOn = ServiceAction(if (isOn) second else first),
            turnOff = ServiceAction(if (isOn) first else second),
            isOn = if (knowsState) isOn else null,
        )
    }

    /**
     * Pinned with "다시 듣기에 고정". The menu toggle is authoritative (it offers `KEEP_OFF` when
     * pinned); the "고정됨" badge is missing on some pinned items, so it's only a fallback.
     */
    fun isPinned(node: Json): Boolean {
        val icon = node.at("menu.menuRenderer.items")?.array.orEmpty()
            .mapNotNull { it.at("toggleMenuServiceItemRenderer.defaultIcon.iconType")?.string }
            .firstOrNull { it == "KEEP" || it == "KEEP_OFF" }
        if (icon != null) return icon == "KEEP_OFF"
        return node["subtitleBadges"]?.all("iconType")?.any { it.string == "KEEP" } == true
    }

    fun pageType(endpoint: Json?): String? =
        endpoint?.at("browseEndpointContextSupportedConfigs.browseEndpointContextMusicConfig.pageType")?.string

    private fun artistRuns(runs: List<Json>): List<Pair<String, String>> = runs.mapNotNull { run ->
        if (pageType(run.at("navigationEndpoint.browseEndpoint")) != "MUSIC_PAGE_TYPE_ARTIST") return@mapNotNull null
        val id = run.at("navigationEndpoint.browseEndpoint.browseId")?.string ?: return@mapNotNull null
        val name = run["text"]?.string ?: return@mapNotNull null
        name to id
    }

    /** The service only exposes the kind as localized text. */
    fun releaseKind(label: String?): ReleaseKind? = when (label?.lowercase()) {
        "앨범", "album" -> ReleaseKind.ALBUM
        "싱글", "single" -> ReleaseKind.SINGLE
        "ep" -> ReleaseKind.EP
        else -> null
    }

    private val countPattern = Regex("""(트랙 )?[\d,.]+(만|천)?(곡|개|회)|[\d,]+ (tracks|songs|views)""")
    private fun isCount(text: String) = countPattern.matches(text) || text.startsWith("조회수")

    private val typeLabels = setOf("재생목록", "playlist", "노래", "song", "동영상", "video", "앨범", "album", "싱글", "single", "ep", "아티스트", "artist")
    private fun isTypeLabel(text: String) = text.lowercase() in typeLabels

    fun playlistKind(id: String, owner: String?): PlaylistKind {
        if (id == PlaylistIds.LIKED_SONGS_PAGE || id.startsWith(PlaylistIds.GENERATED_PAGE_PREFIX)) return PlaylistKind.AUTOMATIC
        // RDCLAK… are editorial lists; other RD… ids are generated mixes.
        if (id.startsWith(PlaylistIds.MIX_PAGE_PREFIX) && !id.startsWith(PlaylistIds.EDITORIAL_PAGE_PREFIX)) return PlaylistKind.MIX
        return if (owner == "YouTube Music") PlaylistKind.EDITORIAL else PlaylistKind.USER
    }

    private val yearPattern = Regex("""^(\d{4})(년)?$""")
    fun year(text: String): Int? = yearPattern.find(text)?.groupValues?.get(1)?.toIntOrNull()

    private val timePattern = Regex("""\d+(:\d{2})+""")
    fun seconds(text: String?): Int? {
        if (text == null || !timePattern.matches(text)) return null
        val parts = text.split(':').mapNotNull { it.toIntOrNull() }
        return if (parts.size >= 2) parts.fold(0) { acc, p -> acc * 60 + p } else null
    }

    fun isExplicit(node: Json) = node.all("iconType").any { it.string == "MUSIC_EXPLICIT_BADGE" }

    /** Square Google images are fetched at this size for tiles and rows. */
    private const val TILE_PX = 544

    /** Largest thumbnail; square Google image URLs are re-sized to tile resolution. Wide banners keep theirs. */
    fun artwork(thumbnails: Json?, resize: Boolean = true): Artwork {
        val best = thumbnails?.array.orEmpty().maxByOrNull { it["width"]?.number ?: 0.0 }
        var url = best?.get("url")?.string ?: return Artwork.Midnight
        if (resize) url = Artwork.Remote(url).sized(TILE_PX)
        // Some thumbnails are protocol-relative.
        if (url.startsWith("//")) url = "https:$url"
        return Artwork.Remote(url)
    }
}
