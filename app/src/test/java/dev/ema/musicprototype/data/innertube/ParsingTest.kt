package dev.ema.musicprototype.data.innertube

import dev.ema.musicprototype.domain.BrowseItem
import dev.ema.musicprototype.domain.CatalogException
import dev.ema.musicprototype.domain.CatalogScope
import dev.ema.musicprototype.domain.HomeSection
import dev.ema.musicprototype.domain.LibraryEdit
import dev.ema.musicprototype.domain.MediaKind
import dev.ema.musicprototype.domain.ArtistDetail
import dev.ema.musicprototype.domain.QueueSeed
import dev.ema.musicprototype.domain.PlaylistKind
import dev.ema.musicprototype.domain.ReleaseKind
import dev.ema.musicprototype.domain.SearchFilter
import dev.ema.musicprototype.domain.SearchScope
import dev.ema.musicprototype.domain.ServiceAction
import dev.ema.musicprototype.domain.ServiceToggle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Response fragments shaped like the renderers recorded in the iOS spike's HANDOFF.md
 * (A1–A8). Hand-written: recorded responses hold account data and stay out of the repository.
 */
class ParsingTest {

    private fun browse(id: String, pageType: String) =
        """{"browseId":"$id","browseEndpointContextSupportedConfigs":{"browseEndpointContextMusicConfig":{"pageType":"$pageType"}}}"""

    private fun artistRun(name: String, id: String) = """{"text":"$name","navigationEndpoint":{"browseEndpoint":${browse(id, "MUSIC_PAGE_TYPE_ARTIST")}}}"""

    private val albumCard = """
        {"musicTwoRowItemRenderer":{
          "title":{"runs":[{"text":"Palette"}]},
          "subtitle":{"runs":[{"text":"앨범"},{"text":" • "},${artistRun("아이유", "UCiu")},{"text":" • "},{"text":"2017"}]},
          "thumbnailRenderer":{"musicThumbnailRenderer":{"thumbnail":{"thumbnails":[
            {"url":"https://lh3.googleusercontent.com/abc=w60-h60-l90-rj","width":60},
            {"url":"https://lh3.googleusercontent.com/abc=w226-h226-l90-rj","width":226}]}}},
          "navigationEndpoint":{"browseEndpoint":${browse("MPREb_palette", "MUSIC_PAGE_TYPE_ALBUM")}},
          "menu":{"menuRenderer":{"items":[{"toggleMenuServiceItemRenderer":{
            "defaultIcon":{"iconType":"KEEP_OFF"},
            "defaultServiceEndpoint":{"feedbackEndpoint":{"feedbackToken":"unpin-token"}},
            "toggledServiceEndpoint":{"feedbackEndpoint":{"feedbackToken":"pin-token"}}}}]}}
        }}"""

    private fun songRow(id: String, title: String, extra: String = "") = """
        {"musicResponsiveListItemRenderer":{
          "playlistItemData":{"videoId":"$id"},
          "flexColumns":[
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"$title"}]}}},
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[${artistRun("아이유", "UCiu")}]}}},
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Palette","navigationEndpoint":{"browseEndpoint":${browse("MPREb_palette", "MUSIC_PAGE_TYPE_ALBUM")}}}]}}},
            {"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"3:37"}]}}}
          ]$extra
        }}"""

    @Test fun jsonRoundTripsEscapesAndUnicode() {
        val json = Json.parse("""{"a":"줄\n\"따옴표\" é","b":[1,2.5,true,null],"c":{}}""")
        assertEquals("줄\n\"따옴표\" é", json["a"]?.string)
        assertEquals(2.5, json.at("b.1")?.number)
        assertEquals(true, json.at("b.2")?.bool)
        assertEquals(json, Json.parse(json.encode()))
        assertEquals("""{"n":1,"s":"x"}""", Json.obj("n" to Json.Num(1.0), "s" to Json.of("x")).encode())
    }

    @Test fun albumCardReadsKindArtistYearArtworkAndPin() {
        val card = Json.parse(albumCard)["musicTwoRowItemRenderer"]!!
        val item = ItemParsing.card(card) as BrowseItem.ReleaseItem
        assertEquals(ReleaseKind.ALBUM, item.release.kind)
        assertEquals("아이유", item.release.artistName)
        assertEquals("UCiu", item.release.artistId)
        assertEquals(2017, item.release.year)
        assertEquals("https://lh3.googleusercontent.com/abc=w544-h544-l90-rj", (item.release.artwork as dev.ema.musicprototype.domain.Artwork.Remote).url)
        assertTrue(ItemParsing.isPinned(card))
        val toggle = ItemParsing.pinToggle(card)!!
        // Pinned now: the default side is the unpin action.
        assertEquals(ServiceToggle(ServiceAction("pin-token"), ServiceAction("unpin-token"), true), toggle)
    }

    @Test fun songRowFindsAlbumInAnyColumnAndDurationInFlexColumn() {
        val row = Json.parse(songRow("v1", "밤편지", ""","musicItemRendererDisplayPolicy":"MUSIC_ITEM_RENDERER_DISPLAY_POLICY_GREY_OUT""""))
        val track = ItemParsing.track(row["musicResponsiveListItemRenderer"]!!)!!
        assertEquals("밤편지", track.title)
        assertEquals("아이유", track.artist)
        assertEquals("MPREb_palette", track.releaseId)
        assertEquals(217.0, track.duration)
        assertFalse(track.isPlayable)
    }

    @Test fun playlistCardOwnerSkipsCountsAndMixIdsAreMixes() {
        val card = Json.parse("""{"title":{"runs":[{"text":"보카로"}]},"subtitle":{"runs":[{"text":"재생목록 • 트랙 479개"}]},
            "navigationEndpoint":{"browseEndpoint":${browse("VLPLabc", "MUSIC_PAGE_TYPE_PLAYLIST")}},
            "menu":{"menuRenderer":{"items":[{"menuNavigationItemRenderer":{"icon":{"iconType":"EDIT"}}}]}}}""")
        val playlist = (ItemParsing.card(card) as BrowseItem.PlaylistItem).playlist
        assertEquals("", playlist.owner)
        assertEquals(true, playlist.isOwned)
        assertEquals(PlaylistKind.MIX, ItemParsing.playlistKind("VLRDTMAKxyz", "YouTube Music"))
        assertEquals(PlaylistKind.EDITORIAL, ItemParsing.playlistKind("VLRDCLAKxyz", "YouTube Music"))
        assertEquals(PlaylistKind.AUTOMATIC, ItemParsing.playlistKind("VLLM", null))
    }

    @Test fun homePutsListenAgainFirstAndKeepsServerPaging() {
        val listenAgain = """{"musicCarouselShelfRenderer":{
            "header":{"musicCarouselShelfBasicHeaderRenderer":{"title":{"runs":[{"text":"다시 듣기"}]},
              "moreContentButton":{"buttonRenderer":{"navigationEndpoint":{"browseEndpoint":{"browseId":"FEmusic_listen_again"}}}}}},
            "contents":[$albumCard]}}"""
        val songs = """{"musicCarouselShelfRenderer":{
            "header":{"musicCarouselShelfBasicHeaderRenderer":{"title":{"runs":[{"text":"추천 음악"}]}}},
            "numItemsPerColumn":"4",
            "contents":[${songRow("v1", "밤편지")},${songRow("v2", "Palette")}]}}"""
        val feed = HomeParsing.feed(listOf(Json.parse(songs), Json.parse(listenAgain)))
        assertEquals(listOf("빠른 선곡", "추천 음악"), feed.sections.map { it.title })
        val picks = (feed.sections[0].content as HomeSection.Content.QuickPicks).picks
        assertTrue(picks.single().pinned)
        assertTrue("release.MPREb_palette" in feed.pins)
        assertEquals(4, (feed.sections[1].content as HomeSection.Content.Songs).rowsPerPage)
    }

    @Test fun homePublishesFirstPageBeforeContinuationFinishes() = runTest {
        val next = CompletableDeferred<Json>()
        var requests = 0
        val catalog = LiveMusicCatalog(InnerTubeTransport { endpoint, _ ->
            assertEquals("browse", endpoint)
            requests++
            if (requests == 1) Json.parse(
                """{"contents":{"singleColumnBrowseResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"sectionListRenderer":{
                  "contents":[{"musicCarouselShelfRenderer":{"header":{"musicCarouselShelfBasicHeaderRenderer":{"title":{"runs":[{"text":"추천 음악"}]}}},
                  "numItemsPerColumn":"4","contents":[${songRow("v1", "밤편지")}]}}],
                  "continuations":[{"nextContinuationData":{"continuation":"next-home"}}]
                }}}}]}}}"""
            ) else next.await()
        })
        val seen = mutableListOf<dev.ema.musicprototype.domain.HomeFeed>()
        val firstPage = CompletableDeferred<Unit>()
        val loading = async { catalog.homeProgressively { seen += it; firstPage.complete(Unit) } }
        firstPage.await()
        assertEquals(listOf("추천 음악"), seen.single().sections.map { it.title })
        assertTrue(!loading.isCompleted)
        next.complete(Json.parse("""{"continuationContents":{"sectionListContinuation":{"contents":[]}}}"""))
        assertEquals(seen.last(), loading.await())
    }


    private fun initialHomePage(): Json = Json.parse(
        """{"contents":{"singleColumnBrowseResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"sectionListRenderer":{
          "contents":[{"musicCarouselShelfRenderer":{"header":{"musicCarouselShelfBasicHeaderRenderer":{"title":{"runs":[{"text":"첫 목록"}]}}},
          "numItemsPerColumn":"4","contents":[${songRow("v1", "밤편지")}]}}],
          "continuations":[{"nextContinuationData":{"continuation":"next-home"}}]
        }}}}]}}}"""
    )

    private fun finalHomePage(): Json = Json.parse(
        """{"continuationContents":{"sectionListContinuation":{"contents":[
          {"musicCarouselShelfRenderer":{"header":{"musicCarouselShelfBasicHeaderRenderer":{"title":{"runs":[{"text":"추가 목록"}]}}},
          "numItemsPerColumn":"4","contents":[${songRow("v2", "Palette")}]}}
        ]}}}"""
    )

    @Test fun homeRetriesTransientContinuationWithoutReloadingPreviousPages() = runTest {
        val requests = mutableListOf<String>()
        val catalog = LiveMusicCatalog(InnerTubeTransport { endpoint, body ->
            assertEquals("browse", endpoint)
            val token = body["continuation"]?.string
            requests += token ?: "home"
            when {
                token == null -> initialHomePage()
                requests.count { it == token } == 1 -> throw CatalogException.Offline()
                requests.count { it == token } == 2 -> throw CatalogException.Http(503)
                else -> finalHomePage()
            }
        })
        val seen = mutableListOf<dev.ema.musicprototype.domain.HomeFeed>()
        val feed = catalog.homeProgressively { seen += it }
        assertEquals(listOf("home", "next-home", "next-home", "next-home"), requests)
        assertEquals(listOf("첫 목록"), seen.first().sections.map { it.title })
        assertEquals(listOf("첫 목록", "추가 목록"), feed.sections.map { it.title })
        assertEquals(feed, seen.last())
    }

    @Test fun libraryContinuationRetriesTheSameTokenOnTransientFailure() = runTest {
        val requests = mutableListOf<String>()
        val catalog = LiveMusicCatalog(InnerTubeTransport { endpoint, body ->
            assertEquals("browse", endpoint)
            val token = body["continuation"]?.string ?: error("missing continuation")
            requests += token
            if (requests.size == 1) throw CatalogException.Offline()
            Json.parse("""{"continuationContents":{"musicShelfContinuation":{"contents":[]}}}""")
        })
        val page = catalog.libraryPage(dev.ema.musicprototype.domain.CatalogContinuation("library-next"))
        assertEquals(listOf("library-next", "library-next"), requests)
        assertTrue(page.items.isEmpty())
    }

    @Test fun homeDoesNotRetryRejectedSessions() = runTest {
        var continuationRequests = 0
        val catalog = LiveMusicCatalog(InnerTubeTransport { _, body ->
            if (body["continuation"] == null) initialHomePage()
            else {
                continuationRequests++
                throw CatalogException.SignedOut()
            }
        })
        var published = 0
        try {
            catalog.homeProgressively { published++ }
            fail("signed-out sessions must not be retried")
        } catch (_: CatalogException.SignedOut) {
            assertEquals(1, continuationRequests)
            assertEquals(1, published)
        }
    }

    @Test fun ownPlaylistHeaderIsUnwrappedAndContinuationRead() {
        val root = Json.parse("""{"contents":{"twoColumnBrowseResultsRenderer":{
            "tabs":[{"tabRenderer":{"content":{"sectionListRenderer":{"contents":[{"musicEditablePlaylistDetailHeaderRenderer":{"header":{
              "musicResponsiveHeaderRenderer":{"title":{"runs":[{"text":"Made in Japan"}]},"subtitle":{"runs":[{"text":"재생목록 • 2026"}]},
                "secondSubtitle":{"runs":[{"text":"430곡 • 28시간 이상"}]}}}}}]}}}}],
            "secondaryContents":{"sectionListRenderer":{"contents":[{"musicPlaylistShelfRenderer":{"contents":[
              ${songRow("v1", "밤편지")},
              {"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"next-100"}}}}]}}]}}}}}""")
        val detail = PlaylistParsing.detail(root, "VLPLmine")!!
        assertEquals(true, detail.playlist.isOwned)
        assertNull(detail.membership)
        assertEquals("next-100", detail.next?.token)
        assertTrue(detail.membershipReadable)
        assertEquals("430곡 • 28시간 이상", detail.summary)
        assertEquals(PlaylistKind.USER, detail.playlist.kind)
    }

    @Test fun likedMembershipReadabilityRejectsUnknownOrBrokenContinuation() {
        val valid = PlaylistParsing.page(Json.parse("""{"onResponseReceivedActions":[{"appendContinuationItemsAction":{"continuationItems":[${songRow("v1", "밤편지")}]}}]}"""))
        assertTrue(valid.membershipReadable)
        assertEquals(listOf("v1"), valid.tracks.map { it.id })
        assertNull(valid.next)
        val malformed = PlaylistParsing.page(Json.parse("""{"onResponseReceivedActions":[{"appendContinuationItemsAction":{"continuationItems":[${songRow("v1", "밤편지")},{"continuationItemRenderer":{}}]}}]}"""))
        assertFalse(malformed.membershipReadable)
        assertEquals(listOf("v1"), malformed.tracks.map { it.id })
        assertFalse(PlaylistParsing.page(Json.parse("""{"unexpected":[]}""")).membershipReadable)
        assertFalse(PlaylistParsing.page(Json.parse("""{"onResponseReceivedActions":[{"appendContinuationItemsAction":{"continuationItems":{}}}]}""")).membershipReadable)
        assertFalse(PlaylistParsing.page(Json.parse("""{"onResponseReceivedActions":[{"appendContinuationItemsAction":{"continuationItems":null}}]}""")).membershipReadable)
        assertFalse(PlaylistParsing.page(Json.parse("""{"onResponseReceivedActions":[{"appendContinuationItemsAction":{"continuationItems":[{"unknownRenderer":{}}]}}]}""")).membershipReadable)
    }

    @Test fun queueReadsCounterpartSegmentsSelectionAndLike() {
        fun renderer(id: String, type: String, selected: Boolean, liked: Boolean) = """{"playlistPanelVideoRenderer":{
            "videoId":"$id","playlistSetVideoId":"set-$id","selected":$selected,"title":{"runs":[{"text":"밤편지"}]},
            "lengthText":{"runs":[{"text":"4:13"}]},
            "longBylineText":{"runs":[${artistRun("아이유", "UCiu")}]},
            "navigationEndpoint":{"watchEndpoint":{"watchEndpointMusicSupportedConfigs":{"watchEndpointMusicConfig":{"musicVideoType":"$type"}}}},
            "menu":{"menuRenderer":{"items":[{"toggleMenuServiceItemRenderer":{"defaultIcon":{"iconType":"${if (liked) "UNFAVORITE" else "FAVORITE"}"}}}]}}}}"""
        val root = Json.parse("""{"contents":{"singleColumnMusicWatchNextResultsRenderer":{"tabbedRenderer":{"watchNextTabbedResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"musicQueueRenderer":{"content":{"playlistPanelRenderer":{
            "isInfinite":true,
            "contents":[
              {"playlistPanelVideoWrapperRenderer":{"primaryRenderer":${renderer("ATV1", "MUSIC_VIDEO_TYPE_ATV", true, true)},
                "counterpart":[{"counterpartRenderer":${renderer("OMV1", "MUSIC_VIDEO_TYPE_OMV", false, false)},
                  "segmentMap":{"segment":[{"primaryVideoStartTimeMilliseconds":"0","counterpartVideoStartTimeMilliseconds":"24013","durationMilliseconds":"250487"}]}}]}},
              ${renderer("ATV2", "MUSIC_VIDEO_TYPE_ATV", false, false).dropLast(2)},"unplayableText":{"runs":[{"text":"거주 국가에서 차단된 동영상"}]}}}
            ],
            "continuations":[{"nextRadioContinuationData":{"continuation":"radio-2"}}]}}}}}}]}}}}}""")
        val page = QueueParsing.page(root)!!
        assertEquals(0, page.selectedIndex)
        assertTrue(page.isInfinite)
        assertEquals("radio-2", page.next?.token)
        val first = page.items[0]
        assertEquals(MediaKind.SONG, first.primary.kind)
        assertEquals(true, first.primary.isLiked)
        assertEquals(MediaKind.OFFICIAL_VIDEO, first.counterpart?.kind)
        assertEquals(124.013, first.segmentMap!!.counterpartPosition(100.0)!!, 1e-9)
        assertEquals(253.0, first.track.duration)
        assertFalse(page.items[1].isPlayable)
        assertEquals("거주 국가에서 차단된 동영상", page.items[1].unplayableReason)
    }

    @Test fun anAlbumsLastQueuePageOffersItsAutomix() {
        val root = Json.parse("""{"contents":{"singleColumnMusicWatchNextResultsRenderer":{"tabbedRenderer":{"watchNextTabbedResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"musicQueueRenderer":{"content":{"playlistPanelRenderer":{
            "contents":[
              {"playlistPanelVideoRenderer":{"videoId":"T10","playlistSetVideoId":"s10","title":{"runs":[{"text":"이름에게"}]}}},
              {"automixPreviewVideoRenderer":{"content":{"automixPlaylistVideoRenderer":{"navigationEndpoint":{
                "watchPlaylistEndpoint":{"playlistId":"RDAMPLOLAK5uy_palette","params":"OAHyAQIIAQ%3D%3D"}}}}}}
            ]}}}}}}]}}}}}""")
        val page = QueueParsing.page(root)!!
        assertEquals(listOf("T10"), page.items.map { it.track.id })
        assertEquals(QueueSeed.Automix("RDAMPLOLAK5uy_palette", "OAHyAQIIAQ%3D%3D"), page.automix)
        assertNull(page.next)
    }

    @Test fun artistSongsKnowTheirFullPlaylist() {
        val root = Json.parse("""{"header":{"musicImmersiveHeaderRenderer":{"title":{"runs":[{"text":"아이유"}]}}},
            "contents":{"singleColumnBrowseResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"sectionListRenderer":{"contents":[
              {"musicShelfRenderer":{"title":{"runs":[{"text":"노래"}]},"contents":[${songRow("v1", "밤편지")}],
                "bottomEndpoint":{"browseEndpoint":{"browseId":"VLOLAK5uy_iu_songs"}}}}
            ]}}}}]}}}""")
        val songs = ArtistParsing.detail(root, "UCiu")!!.sections.single().content as ArtistDetail.Content.Songs
        assertEquals("OLAK5uy_iu_songs", songs.playlistId)
        assertEquals(listOf("v1"), songs.tracks.map { it.id })
    }

    @Test fun signedRequestHeadersMatchTheWebClient() {
        val credential = SessionCredential("SID=s; SAPISID=abc; __Secure-3PAPISID=def", authUser = "1")
        val headers = credential.headers("https://music.youtube.com", nowSeconds = 1_700_000_000)
        val expected = "SAPISIDHASH 1700000000_" + SessionCredential.sha1Hex("1700000000 abc https://music.youtube.com") +
            " SAPISID3PHASH 1700000000_" + SessionCredential.sha1Hex("1700000000 def https://music.youtube.com")
        assertEquals(expected, headers["Authorization"])
        assertEquals("1", headers["X-Goog-AuthUser"])
        assertTrue(credential.hasSignedInCookie)
        assertNull(SessionCredential("PREF=x").fingerprint)
        assertEquals("SessionCredential(redacted)", credential.toString())
    }

    @Test fun catalogSendsTheWebClientsWritesAndChecksFeedback() = runBlocking {
        val sent = mutableListOf<Pair<String, String>>()
        var feedbackProcessed = true
        val catalog = LiveMusicCatalog { endpoint, body ->
            sent += endpoint to Json.Obj(body).encode()
            if (endpoint == "feedback") Json.parse("""{"feedbackResponses":[{"isProcessed":$feedbackProcessed}]}""") else Json.parse("{}")
        }
        val scopes = catalog.apply(LibraryEdit.Like("v1", true))
        assertEquals("like/like" to """{"target":{"videoId":"v1"}}""", sent.last())
        assertTrue(CatalogScope.PlaylistScope("VLLM") in scopes)
        catalog.apply(LibraryEdit.Save("OLAK5uy_x", false))
        assertEquals("like/removelike" to """{"target":{"playlistId":"OLAK5uy_x"}}""", sent.last())
        val toggle = ServiceToggle(ServiceAction("on"), ServiceAction("off"), null)
        catalog.apply(LibraryEdit.Pin(toggle, true))
        assertEquals("feedback" to """{"feedbackTokens":["on"]}""", sent.last())
        feedbackProcessed = false
        try {
            catalog.apply(LibraryEdit.SongInLibrary(toggle, false))
            fail("an unprocessed feedback must fail the write")
        } catch (_: CatalogException.UnexpectedResponse) {
        }
    }

    @Test fun librarySearchUsesTheLibraryTabAndKeepsOnlyPlaylists() = runBlocking {
        var body = ""
        val catalog = LiveMusicCatalog { _, b ->
            body = Json.Obj(b).encode()
            Json.parse("""{"contents":{"tabbedSearchResultsRenderer":{"tabs":[{"tabRenderer":{"selected":true,"content":{"sectionListRenderer":{"contents":[
              {"musicShelfRenderer":{"contents":[
                {"musicResponsiveListItemRenderer":{"navigationEndpoint":{"browseEndpoint":${browse("VLPLmine", "MUSIC_PAGE_TYPE_PLAYLIST")}},
                  "flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"보카로"}]}}}]}},
                ${songRow("v1", "밤편지")}]}}]}}}}]}}}""")
        }
        val results = catalog.search("보카로", SearchFilter.PLAYLISTS, SearchScope.LIBRARY)
        assertTrue(body.contains(""""params":"agIYBA==""""))
        assertEquals(listOf("playlist.VLPLmine"), results.items.map { it.id })
    }

    // account/account_menu, shaped as ytmusicapi and Metrolist read it (the channel link is our guess).
    private val accountMenu = """
        {"actions":[{"openPopupAction":{"popup":{"multiPageMenuRenderer":{
          "header":{"activeAccountHeaderRenderer":{
            "accountName":{"runs":[{"text":"에마"}]},
            "channelHandle":{"runs":[{"text":"@ema"}]},
            "accountPhoto":{"thumbnails":[{"url":"//yt3.ggpht.com/p=s48","width":48},{"url":"//yt3.ggpht.com/p=s88","width":88}]}}},
          "sections":[{"multiPageMenuSectionRenderer":{"items":[
            {"compactLinkRenderer":{"title":{"runs":[{"text":"내 채널"}]},"navigationEndpoint":{"browseEndpoint":{"browseId":"UCown"}}}},
            {"compactLinkRenderer":{"title":{"runs":[{"text":"설정"}]},"navigationEndpoint":{"browseEndpoint":{"browseId":"SPaccount_overview"}}}}]}}]}}}}]}
    """

    @Test fun accountMenuGivesProfile() {
        val profile = AccountParsing.profile(Json.parse(accountMenu))!!
        assertEquals("에마", profile.name)
        assertEquals("@ema", profile.handle)
        assertEquals(dev.ema.musicprototype.domain.Artwork.Remote("https://yt3.ggpht.com/p=s88"), profile.photo)
        assertEquals("https://music.youtube.com/channel/UCown", profile.channelUrl)
    }

    // What a real account sent (2026-10-15): the name as a plain string, no runs.
    @Test fun accountNameAsPlainString() {
        val menu = accountMenu.replace("""{"runs":[{"text":"에마"}]}""", "\"에마\"")
        val profile = AccountParsing.profile(Json.parse(menu))!!
        assertEquals("에마", profile.name)
        assertEquals("@ema", profile.handle)
    }

    @Test fun accountWithoutNameUsesHandle() {
        val menu = accountMenu.replace("""{"runs":[{"text":"에마"}]}""", "{}")
        val profile = AccountParsing.profile(Json.parse(menu))!!
        assertEquals("@ema", profile.name)
        assertNull(profile.handle)
        assertTrue(profile.photo != null)
    }

    @Test fun accountMenuWithoutHeaderIsNoProfile() {
        assertNull(AccountParsing.profile(Json.parse("""{"actions":[{"openPopupAction":{"popup":{"multiPageMenuRenderer":{"sections":[]}}}}]}""")))
    }

    @Test fun responseShapeHasNoValues() {
        val shape = Json.parse(accountMenu).shape()
        assertTrue("actions[].openPopupAction.popup.multiPageMenuRenderer.header.activeAccountHeaderRenderer.accountName.runs[].text: string" in shape)
        assertTrue(shape.any { it.endsWith("compactLinkRenderer.title.runs[].text = 내 채널") })
        assertFalse(shape.any { "에마" in it || "@ema" in it || "UCown" in it || "yt3" in it })
    }
}
