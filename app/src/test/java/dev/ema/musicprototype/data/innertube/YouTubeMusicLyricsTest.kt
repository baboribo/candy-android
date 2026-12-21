package dev.ema.musicprototype.data.innertube

import dev.ema.musicprototype.domain.Lyrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Fragments shaped like the signed-in web responses (checked 2026-10-18); the words are made up. */
class YouTubeMusicLyricsTest {
    private val next = Json.parse(
        """{"contents":{"singleColumnMusicWatchNextResultsRenderer":{"tabbedRenderer":{"watchNextTabbedResultsRenderer":{"tabs":[
          {"tabRenderer":{"title":"다음 트랙","content":{}}},
          {"tabRenderer":{"title":"가사","endpoint":{"browseEndpoint":{"browseId":"MPLYt_abc-1"}}}},
          {"tabRenderer":{"title":"관련 항목","endpoint":{"browseEndpoint":{"browseId":"MPTRt_abc-1"}}}}
        ]}}}}}""",
    )
    private val page = Json.parse(
        """{"contents":{"sectionListRenderer":{"contents":[{"musicDescriptionShelfRenderer":{
          "description":{"runs":[{"text":"첫 줄\n둘째 줄\n\n셋째 줄"}]},
          "footer":{"runs":[{"text":"출처: Musixmatch"}]}}}]}}}""",
    )

    @Test fun theLyricsTabNamesItsPage() {
        assertEquals("MPLYt_abc-1", YouTubeMusicLyrics.lyricsPage(next))
        // A song without lyrics has no 가사 page among its tabs.
        assertNull(YouTubeMusicLyrics.lyricsPage(Json.parse("""{"contents":{}}""")))
    }

    @Test fun thePageGivesPlainLinesCreditedToTheProvider() {
        val lyrics = YouTubeMusicLyrics.lyrics(page)
        assertEquals(Lyrics.plain("첫 줄\n둘째 줄\n\n셋째 줄", source = "Musixmatch"), lyrics)
    }
}
