package dev.ema.musicprototype.domain

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueTest {
    private fun track(id: String) = Track(id, id, "a", null, "", null, Artwork.Midnight, 250.0)

    // 밤편지 on the service: the song at 0 ms is the video at 24,013 ms, for 250,487 ms.
    private val song = QueueVariant(track("ATV"), MediaKind.SONG)
    private val video = QueueVariant(track("OMV"), MediaKind.OFFICIAL_VIDEO)
    private val map = SegmentMap(listOf(SegmentMap.Segment(0.0, 24.013, 250.487)))

    @Test fun choosesTheSideTheListenerPrefersWhicheverIsPrimary() {
        val songFirst = QueueItem("1", song, video, map)
        val videoFirst = QueueItem("2", video, song, map)
        assertEquals(video, songFirst.variant(video = true))
        assertEquals(video, videoFirst.variant(video = true))
        assertEquals(song, videoFirst.variant(video = false))
        // An entry with one side shows it whatever the choice.
        assertEquals(song, QueueItem("3", song).variant(video = true))
    }

    @Test fun mapsPositionsThroughTheSegmentMapBothWays() {
        val item = QueueItem("1", song, video, map)
        assertEquals(124.013, item.mapPosition(song, video, 100.0)!!, 1e-9)
        assertEquals(100.0, item.mapPosition(video, song, 124.013)!!, 1e-9)
        // The video's intro has no song counterpart.
        assertNull(item.mapPosition(video, song, 10.0))
        assertEquals(42.0, item.mapPosition(song, song, 42.0)!!, 1e-9)
    }

    @Test fun fixtureQueuesHaveUniqueIdsAndSomeVideoPairs() = runBlocking {
        val t = Fixtures.tracks[0]
        val page = MockMusicCatalog().queue(QueueSeed.FromList(null, listOf(t, t, Fixtures.tracks[1]), t))
        assertEquals(3, page.items.map { it.id }.toSet().size)
        assertTrue(page.items[0].counterpart?.kind?.isVideo == true)
    }
}
