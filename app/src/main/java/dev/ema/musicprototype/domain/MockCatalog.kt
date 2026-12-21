package dev.ema.musicprototype.domain

// Fictional, local-only content (the same fixtures as the iOS prototype).

private sealed interface FixtureSection {
    val title: String
    data class Songs(override val title: String, val ids: List<String>) : FixtureSection
    data class Releases(override val title: String, val ids: List<String>) : FixtureSection
    data class Playlists(override val title: String, val ids: List<String>) : FixtureSection
    data class Artists(override val title: String, val ids: List<String>) : FixtureSection
}

object Fixtures {
    private val releaseSeeds = mapOf(
        "midnight-mail" to ("Midnight Mail" to "glass-orchard"),
        "night-parcel" to ("Night Parcel" to "glass-orchard"),
        "paper-tides" to ("Paper Tides" to "yoon-seoram"),
        "room-for-echoes" to ("Room for Echoes" to "blue-arc"),
        "afterimage" to ("환한 잔상" to "blue-arc"),
        "between-stations" to ("Between Stations" to "moon-portrait"),
        "violet-hours" to ("Violet Hours" to "soft-current"),
    )

    private fun t(id: String, title: String, artist: String, release: String, art: Artwork, duration: Double, explicit: Boolean = false): Track {
        val (album, artistId) = releaseSeeds.getValue(release)
        return Track(id, title, artist, artistId, album, release, art, duration, isExplicit = explicit)
    }

    val tracks: List<Track> = listOf(
        t("midnight-window", "Midnight Window", "Glass Orchard", "midnight-mail", Artwork.Midnight, 224.0),
        t("folded-night", "밤의 접힌 자리", "Glass Orchard", "midnight-mail", Artwork.Midnight, 251.0),
        t("letterbox", "Letterbox Blue", "Glass Orchard", "midnight-mail", Artwork.Midnight, 203.0),
        t("postmark", "소인이 찍힌 새벽 (feat. 윤서람)", "Glass Orchard, 윤서람", "midnight-mail", Artwork.Midnight, 238.0),
        t("night-parcel", "Night Parcel", "Glass Orchard", "night-parcel", Artwork.Midnight, 197.0),
        t("paper-sea", "종이 바다", "윤서람", "paper-tides", Artwork.Ocean, 208.0),
        t("quiet-map", "Quiet Map", "윤서람", "paper-tides", Artwork.Ocean, 186.0),
        t("sideways-rain", "Sideways Rain", "윤서람", "paper-tides", Artwork.Ocean, 263.0),
        t("low-tide", "썰물의 편지", "윤서람", "paper-tides", Artwork.Ocean, 219.0),
        t("lantern-circuit", "Lantern Circuit", "Blue Arc", "room-for-echoes", Artwork.Coral, 216.0, explicit = true),
        t("echo-room", "Echo Room", "Blue Arc", "room-for-echoes", Artwork.Coral, 199.0),
        t("static-bloom", "Static Bloom", "Blue Arc", "room-for-echoes", Artwork.Coral, 241.0),
        t("bright-afterimage", "환한 잔상", "Blue Arc", "afterimage", Artwork.Amber, 234.0),
        t("two-stations", "새벽의 두 정거장", "달의 초상", "between-stations", Artwork.Forest, 242.0),
        t("last-train", "After the Last Train", "달의 초상", "between-stations", Artwork.Forest, 278.0),
        t("platform-light", "승강장의 불빛", "달의 초상", "between-stations", Artwork.Forest, 226.0),
        t("window-weather", "Window Weather", "Soft Current", "violet-hours", Artwork.Violet, 205.0),
        t("three-seventeen", "03:17", "Soft Current", "violet-hours", Artwork.Violet, 197.0),
    )

    val releases: List<Release> = listOf(
        Release("midnight-mail", "Midnight Mail", ReleaseKind.ALBUM, "Glass Orchard", "glass-orchard", 2024, Artwork.Midnight,
            listOf("midnight-window", "folded-night", "letterbox", "postmark")),
        Release("night-parcel", "Night Parcel", ReleaseKind.SINGLE, "Glass Orchard", "glass-orchard", 2025, Artwork.Midnight, listOf("night-parcel")),
        Release("paper-tides", "Paper Tides", ReleaseKind.ALBUM, "윤서람", "yoon-seoram", 2023, Artwork.Ocean,
            listOf("paper-sea", "quiet-map", "sideways-rain", "low-tide")),
        Release("room-for-echoes", "Room for Echoes", ReleaseKind.EP, "Blue Arc", "blue-arc", 2025, Artwork.Coral,
            listOf("lantern-circuit", "echo-room", "static-bloom")),
        Release("afterimage", "환한 잔상", ReleaseKind.SINGLE, "Blue Arc", "blue-arc", 2024, Artwork.Amber, listOf("bright-afterimage")),
        Release("between-stations", "Between Stations", ReleaseKind.ALBUM, "달의 초상", "moon-portrait", 2022, Artwork.Forest,
            listOf("two-stations", "last-train", "platform-light")),
        Release("violet-hours", "Violet Hours", ReleaseKind.EP, "Soft Current", "soft-current", 2024, Artwork.Violet,
            listOf("window-weather", "three-seventeen")),
    )

    val playlists: List<Playlist> = listOf(
        Playlist("liked", "좋아요 표시한 음악", PlaylistKind.AUTOMATIC, "나", null, Artwork.Violet,
            listOf("quiet-map", "lantern-circuit", "midnight-window", "three-seventeen", "last-train")),
        Playlist("rainy-afternoon", "비 오는 오후", PlaylistKind.USER, "나", null, Artwork.Ocean,
            listOf("sideways-rain", "folded-night", "platform-light", "low-tide")),
        Playlist("indie-starter", "잔잔한 인디 입문", PlaylistKind.EDITORIAL, "YouTube Music",
            "처음 듣기 좋은 차분한 인디 곡 모음.", Artwork.Forest,
            listOf("two-stations", "paper-sea", "echo-room", "window-weather", "letterbox")),
        Playlist("my-mix-1", "나만의 믹스 1", PlaylistKind.MIX, "YouTube Music", "Glass Orchard, 윤서람, Blue Arc 외", Artwork.Coral,
            listOf("midnight-window", "quiet-map", "static-bloom", "night-parcel", "platform-light", "three-seventeen")),
        Playlist("discover-mix", "새로운 발견 믹스", PlaylistKind.MIX, "YouTube Music", "Soft Current, 달의 초상 외", Artwork.Amber,
            listOf("window-weather", "last-train", "echo-room", "low-tide")),
    )

    val artists: List<Artist> = listOf(
        Artist("glass-orchard", "Glass Orchard", Artwork.Midnight, "밤과 편지를 주제로 한 드림 팝 밴드."),
        Artist("yoon-seoram", "윤서람", Artwork.Ocean, null),
        Artist("blue-arc", "Blue Arc", Artwork.Coral, null),
        Artist("moon-portrait", "달의 초상", Artwork.Forest, null),
        Artist("soft-current", "Soft Current", Artwork.Violet, null),
    )

    private val artistSections: Map<String, List<FixtureSection>> = mapOf(
        "glass-orchard" to listOf(
            FixtureSection.Songs("노래", listOf("midnight-window", "night-parcel", "postmark", "folded-night", "letterbox")),
            FixtureSection.Releases("앨범", listOf("midnight-mail")),
            FixtureSection.Releases("싱글", listOf("night-parcel")),
            FixtureSection.Playlists("추천 재생목록", listOf("indie-starter", "my-mix-1")),
            FixtureSection.Artists("팬들이 좋아하는 아티스트", listOf("yoon-seoram", "soft-current", "blue-arc")),
        ),
        "yoon-seoram" to listOf(
            FixtureSection.Songs("노래", listOf("quiet-map", "paper-sea", "sideways-rain", "low-tide")),
            FixtureSection.Releases("앨범", listOf("paper-tides")),
            FixtureSection.Artists("팬들이 좋아하는 아티스트", listOf("glass-orchard", "moon-portrait")),
        ),
        "blue-arc" to listOf(
            FixtureSection.Songs("노래", listOf("lantern-circuit", "bright-afterimage", "echo-room", "static-bloom")),
            FixtureSection.Releases("싱글", listOf("room-for-echoes", "afterimage")),
            FixtureSection.Artists("팬들이 좋아하는 아티스트", listOf("soft-current", "glass-orchard")),
        ),
        "moon-portrait" to listOf(
            FixtureSection.Songs("노래", listOf("last-train", "two-stations", "platform-light")),
            FixtureSection.Releases("앨범", listOf("between-stations")),
            FixtureSection.Artists("팬들이 좋아하는 아티스트", listOf("yoon-seoram")),
        ),
        "soft-current" to listOf(
            FixtureSection.Songs("노래", listOf("window-weather", "three-seventeen")),
            FixtureSection.Releases("싱글", listOf("violet-hours")),
            FixtureSection.Artists("팬들이 좋아하는 아티스트", listOf("blue-arc", "glass-orchard")),
        ),
    )

    fun track(id: String) = tracks.firstOrNull { it.id == id }
    fun tracks(ids: List<String>) = ids.mapNotNull(::track)
    fun release(id: String) = releases.firstOrNull { it.id == id }
    fun playlist(id: String) = playlists.firstOrNull { it.id == id }
    fun artist(id: String) = artists.firstOrNull { it.id == id }

    fun artistDetail(id: String): ArtistDetail? {
        val artist = artist(id) ?: return null
        val sections = artistSections[id].orEmpty().mapIndexed { index, section ->
            val content: ArtistDetail.Content = when (section) {
                is FixtureSection.Songs -> ArtistDetail.Content.Songs(tracks(section.ids))
                is FixtureSection.Releases -> ArtistDetail.Content.Items(section.ids.mapNotNull(::release).map { BrowseItem.ReleaseItem(it) })
                is FixtureSection.Playlists -> ArtistDetail.Content.Items(section.ids.mapNotNull(::playlist).map { BrowseItem.PlaylistItem(it) })
                is FixtureSection.Artists -> ArtistDetail.Content.Items(section.ids.mapNotNull(::artist).map { BrowseItem.ArtistItem(it) })
            }
            ArtistDetail.Section("$index", section.title, content)
        }
        return ArtistDetail(artist, sections)
    }

    // Home (YouTube Music shelf semantics)
    val quickPicks: List<QuickPick> = listOf(
        QuickPick(BrowseItem.PlaylistItem(playlists[0]), pinned = true), QuickPick(BrowseItem.TrackItem(tracks[5]), false),
        QuickPick(BrowseItem.ReleaseItem(releases[5]), pinned = true),
        QuickPick(BrowseItem.TrackItem(tracks[0]), false), QuickPick(BrowseItem.TrackItem(tracks[9]), false), QuickPick(BrowseItem.TrackItem(tracks[13]), false),
        QuickPick(BrowseItem.TrackItem(tracks[16]), false), QuickPick(BrowseItem.PlaylistItem(playlists[3]), false), QuickPick(BrowseItem.TrackItem(tracks[4]), false),
        QuickPick(BrowseItem.TrackItem(tracks[7]), false), QuickPick(BrowseItem.TrackItem(tracks[1]), false), QuickPick(BrowseItem.ReleaseItem(releases[3]), false),
    )
    val forgottenFavorites = tracks(listOf("quiet-map", "last-train", "bright-afterimage", "three-seventeen"))
    val listenAgain: List<BrowseItem> = listOf(
        BrowseItem.ReleaseItem(releases[5]), BrowseItem.ArtistItem(artists[0]), BrowseItem.PlaylistItem(playlists[1]),
        BrowseItem.ReleaseItem(releases[0]), BrowseItem.ArtistItem(artists[2]),
    )
    val mixesForYou: List<BrowseItem> = listOf(playlists[3], playlists[4], playlists[2]).map { BrowseItem.PlaylistItem(it) }

    // Library
    val libraryPinned: List<BrowseItem> = listOf(
        BrowseItem.PlaylistItem(playlists[0]), BrowseItem.ReleaseItem(releases[2]), BrowseItem.ArtistItem(artists[0]),
        BrowseItem.PlaylistItem(playlists[1]), BrowseItem.ReleaseItem(releases[3]), BrowseItem.PlaylistItem(playlists[3]),
    )
    val libraryRecent: List<BrowseItem> = listOf(
        BrowseItem.ReleaseItem(releases[5]), BrowseItem.PlaylistItem(playlists[2]),
        BrowseItem.ReleaseItem(releases[0]), BrowseItem.ReleaseItem(releases[6]),
    )
    val librarySongs = tracks(listOf("quiet-map", "lantern-circuit", "midnight-window", "three-seventeen", "last-train", "sideways-rain", "folded-night"))
    val libraryReleases = listOf(releases[0], releases[2], releases[3], releases[5], releases[6])
    val subscribedArtists = listOf(artists[0], artists[4])
}

/** The local fixtures behind the same interface as the service. */
class MockMusicCatalog : MusicCatalog {
    override val likedSongsPageId = "liked"
    private val likes = Fixtures.playlist(likedSongsPageId)!!.trackIds.toMutableSet()
    private val saves = (Fixtures.libraryReleases.map { it.id } + Fixtures.playlists.map { it.id }).toMutableSet()

    private fun saved(id: String) = synchronized(saves) { id in saves }

    override suspend fun home() = HomeFeed(
        sections = listOf(
            HomeSection("quickPicks", "빠른 선곡", HomeSection.Content.QuickPicks(Fixtures.quickPicks)),
            HomeSection("forgotten", "잊고 있던 좋은 음악", HomeSection.Content.Songs(Fixtures.forgottenFavorites, null)),
            HomeSection("listenAgain", "다시 듣기", HomeSection.Content.Items(Fixtures.listenAgain)),
            HomeSection("mixes", "나만의 믹스", HomeSection.Content.Items(Fixtures.mixesForYou)),
        ),
        isSample = true,
    )

    override suspend fun search(query: String, filter: SearchFilter, scope: SearchScope): SearchResults {
        val q = query.trim()
        fun String.has() = contains(q, ignoreCase = true)
        val inLibrary = scope == SearchScope.LIBRARY
        val artists = Fixtures.artists.filter { it.name.has() }.map { BrowseItem.ArtistItem(it) }
        val releases = Fixtures.releases.filter { (!inLibrary || saved(it.id)) && "${it.title} ${it.artistName}".has() }
            .map { BrowseItem.ReleaseItem(it) }
        // Like the service, the library scope finds only the listener's own playlists.
        val playlists = Fixtures.playlists
            .filter { (!inLibrary || (it.kind == PlaylistKind.USER && saved(it.id))) && "${it.title} ${it.owner}".has() }
            .map { BrowseItem.PlaylistItem(it) }
        val songs = (if (inLibrary) Fixtures.librarySongs else Fixtures.tracks)
            .filter { "${it.title} ${it.artist} ${it.album}".has() }.map { BrowseItem.TrackItem(it) }
        val items = when (filter) {
            SearchFilter.TOP -> artists + songs + releases + playlists
            SearchFilter.SONGS -> songs
            SearchFilter.ALBUMS -> releases
            SearchFilter.ARTISTS -> artists
            SearchFilter.PLAYLISTS -> playlists
        }
        return SearchResults(null, items)
    }

    override suspend fun release(id: String): ReleaseDetail {
        val release = Fixtures.release(id) ?: throw CatalogException.NotFound()
        val more = Fixtures.releases.filter { it.artistId == release.artistId && it.id != id }.map { BrowseItem.ReleaseItem(it) }
        return ReleaseDetail(
            release = release, tracks = Fixtures.tracks(release.trackIds),
            shelves = if (more.isEmpty()) emptyList() else listOf(
                DetailShelf("more", "${release.artistName}의 다른 음악", release.artistId?.let { Route.ArtistPage(it) }, more)
            ),
            membership = LibraryMembership(release.id, saved(release.id)),
        )
    }

    override suspend fun artist(id: String) = Fixtures.artistDetail(id) ?: throw CatalogException.NotFound()

    override suspend fun playlist(id: String): PlaylistDetail {
        val fixture = Fixtures.playlist(id) ?: throw CatalogException.NotFound()
        val playlist = if (id == likedSongsPageId) fixture.copy(trackIds = synchronized(likes) { likes.toList() }) else fixture
        return PlaylistDetail(
            playlist, Fixtures.tracks(playlist.trackIds),
            membership = if (playlist.isListenersOwn) null else LibraryMembership(playlist.id, saved(playlist.id)),
            membershipReadable = true,
        )
    }

    override suspend fun playlistPage(continuation: CatalogContinuation): PlaylistDetail.Page = throw CatalogException.NotFound()

    override suspend fun library() = LibraryFeed(Fixtures.libraryPinned, Fixtures.libraryRecent)

    override suspend fun library(category: LibraryCategory) = LibraryPage(
        when (category) {
            LibraryCategory.PLAYLISTS -> Fixtures.playlists.filter { saved(it.id) }.map { BrowseItem.PlaylistItem(it) }
            LibraryCategory.SONGS -> Fixtures.librarySongs.map { BrowseItem.TrackItem(it) }
            LibraryCategory.ALBUMS -> Fixtures.releases.filter { saved(it.id) }.map { BrowseItem.ReleaseItem(it) }
            LibraryCategory.ARTISTS -> Fixtures.artists.map { BrowseItem.ArtistItem(it) }
        }
    )

    override suspend fun libraryArtists(scope: LibraryArtistScope) = when (scope) {
        LibraryArtistScope.LIBRARY -> library(LibraryCategory.ARTISTS)
        LibraryArtistScope.SUBSCRIBED -> LibraryPage(Fixtures.subscribedArtists.map { BrowseItem.ArtistItem(it) })
    }

    override suspend fun libraryPage(continuation: CatalogContinuation): LibraryPage = throw CatalogException.NotFound()

    /** Fixture queues: the prototype's local mix order, or the list as given. */
    override suspend fun queue(seed: QueueSeed): QueuePage {
        val (tracks, start) = when (seed) {
            is QueueSeed.Radio -> {
                val others = Fixtures.tracks.filter { it.id != seed.track.id }
                val offset = Fixtures.tracks.indexOfFirst { it.id == seed.track.id }.coerceAtLeast(0) % others.size.coerceAtLeast(1)
                (listOf(seed.track) + others.drop(offset) + others.take(offset)) to seed.track
            }
            is QueueSeed.FromList -> seed.tracks to seed.start
            is QueueSeed.ArtistMix -> seed.songs to seed.songs.firstOrNull()
            // Fixtures offer no 자동 믹스.
            is QueueSeed.Automix -> return QueuePage(emptyList())
        }
        val items = tracks.mapIndexed { i, t -> fixtureVideo(t)?.let { video ->
            // A song/video pair with a 12 s video intro, so the 노래/동영상 switch can be tried on fixtures.
            QueueItem("local.$i.${t.id}", QueueVariant(t, MediaKind.SONG), QueueVariant(video, MediaKind.OFFICIAL_VIDEO),
                SegmentMap(listOf(SegmentMap.Segment(0.0, 12.0, t.duration ?: 0.0))))
        } ?: QueueItem.local(t, "local.$i.${t.id}") }
        return QueuePage(items, start?.let { s -> tracks.indexOfFirst { it.id == s.id }.takeIf { it >= 0 } })
    }

    override suspend fun queuePage(continuation: CatalogContinuation): QueuePage = throw CatalogException.NotFound()

    private val withVideo = setOf("midnight-window", "paper-sea", "lantern-circuit", "window-weather")

    private fun fixtureVideo(track: Track): Track? = if (track.id !in withVideo) null else
        track.copy(id = "${track.id}-mv", title = "${track.title} (Official Video)", duration = (track.duration ?: 0.0) + 18)

    /** Fixtures don't change; scopes are still reported so screens exercise their reload. */
    override suspend fun profile() = AccountProfile("샘플 사용자", "@sample", Artwork.Violet, channelUrl = null)

    override suspend fun apply(edit: LibraryEdit): Set<CatalogScope> = when (edit) {
        is LibraryEdit.Like -> {
            synchronized(likes) { if (edit.liked) likes += edit.videoId else likes -= edit.videoId }
            setOf(CatalogScope.PlaylistScope(likedSongsPageId), CatalogScope.Library)
        }
        is LibraryEdit.SongInLibrary -> setOf(CatalogScope.Library)
        is LibraryEdit.Pin -> setOf(CatalogScope.Home, CatalogScope.Library)
        is LibraryEdit.Save -> {
            synchronized(saves) { if (edit.saved) saves += edit.listId else saves -= edit.listId }
            setOf(CatalogScope.Library)
        }
    }
}
