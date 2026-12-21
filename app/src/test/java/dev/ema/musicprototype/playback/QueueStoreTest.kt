package dev.ema.musicprototype.playback

import dev.ema.musicprototype.domain.Artwork
import dev.ema.musicprototype.domain.CatalogContinuation
import dev.ema.musicprototype.domain.MediaKind
import dev.ema.musicprototype.domain.QueueItem
import dev.ema.musicprototype.domain.QueueSource
import dev.ema.musicprototype.domain.QueueVariant
import dev.ema.musicprototype.domain.Route
import dev.ema.musicprototype.domain.SegmentMap
import dev.ema.musicprototype.testing.track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class QueueStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private val store by lazy { QueueStore(folder.root.resolve("queue.json")) }

    private val paired = QueueItem(
        id = "set1",
        primary = QueueVariant(track("NnRjwEhFU70").copy(artwork = Artwork.Remote("https://img.test/a.jpg")), MediaKind.SONG, isLiked = true),
        counterpart = QueueVariant(track("BzYnNdJhZQw", duration = 283.0), MediaKind.OFFICIAL_VIDEO),
        segmentMap = SegmentMap(listOf(SegmentMap.Segment(0.0, 24.013, 250.487))),
    )
    private val untimed = QueueItem.local(track("u", duration = null))
    private val blocked = QueueItem.local(track("x", playable = false))

    @Test fun aQueueComesBackAsItWas() {
        val saved = SavedQueue(listOf(paired, untimed, blocked), index = 1, position = 42.5, prefersVideo = true, source = QueueSource.Page("Palette"))
        store.save(saved)
        val loaded = store.load()!!
        assertEquals(saved.items, loaded.items)
        assertEquals(1, loaded.index)
        assertEquals(42.5, loaded.position, 0.0)
        assertEquals(true, loaded.prefersVideo)
        assertEquals(QueueSource.Page("Palette"), loaded.source)
    }

    @Test fun repeatScopeAndShuffleOrderSurviveTogether() {
        val anotherCopy = untimed.copy(id = "duplicate-video")
        val recommended = QueueItem.local(track("recommended"))
        val saved = SavedQueue(
            items = listOf(anotherCopy, paired, untimed, recommended),
            index = 0,
            position = 42.5,
            prefersVideo = true,
            source = QueueSource.Page("Palette"),
            repeatMode = RepeatMode.ALL,
            isShuffling = true,
            originalOrder = listOf(paired.id, untimed.id, anotherCopy.id, recommended.id),
            repeatScopeSize = 3,
        )
        store.save(saved)
        assertEquals(saved, store.load())

        val unfinished = saved.copy(
            items = saved.items.dropLast(1),
            originalOrder = saved.originalOrder.dropLast(1),
            originalContinuation = CatalogContinuation("original-next"),
        )
        store.save(unfinished)
        assertEquals(unfinished, store.load())
    }

    @Test fun infiniteQueueKeepsOneTrackRepeatWithoutAnOriginalScope() {
        val saved = SavedQueue(
            items = listOf(untimed),
            index = 0,
            position = 12.0,
            prefersVideo = false,
            source = QueueSource.Radio("Station"),
            repeatMode = RepeatMode.ONE,
            isShuffling = true,
        )
        store.save(saved)
        assertEquals(saved, store.load())
        assertNull(store.load()!!.repeatScopeSize)
    }

    @Test fun versionOneQueueLoadsWithPlaybackDefaults() {
        writeVersionOneQueue("""{"page": "Playlist", "playlistId": "VLexample"}""")
        val loaded = store.load()!!
        assertEquals("song", loaded.items[loaded.index].track.id)
        assertEquals(17.5, loaded.position, 0.0)
        assertEquals(QueueSource.Page("Playlist", Route.PlaylistPage("VLexample")), loaded.source)
        assertEquals(RepeatMode.OFF, loaded.repeatMode)
        assertEquals(false, loaded.isShuffling)
        assertEquals(listOf("set1"), loaded.originalOrder)
        assertEquals(1, loaded.repeatScopeSize)
        assertNull(loaded.originalContinuation)
    }

    @Test fun versionOneQueueInfersScopeFromKnownSources() {
        writeVersionOneQueue("""{"page": "Mix", "playlistId": "VLRDexample"}""")
        assertNull(store.load()!!.repeatScopeSize)

        writeVersionOneQueue("""{"page": "Editorial", "playlistId": "VLRDCLAKexample"}""")
        assertEquals(1, store.load()!!.repeatScopeSize)

        writeVersionOneQueue("null")
        assertNull(store.load()!!.repeatScopeSize)
    }

    @Test fun queueAndOriginalOrderMustAgreeOnRepeatScopeMembership() {
        store.save(
            SavedQueue(
                items = listOf(paired, blocked, untimed),
                index = 0,
                position = 0.0,
                prefersVideo = false,
                source = QueueSource.Page("Palette"),
                originalOrder = listOf(paired.id, untimed.id, blocked.id),
                repeatScopeSize = 2,
            ),
        )
        assertNull(store.load())
    }

    @Test fun everySourceSurvives() {
        for (source in listOf(
            QueueSource.Mix("a"), QueueSource.Radio("b"), QueueSource.ArtistSongs("c"),
            QueueSource.ArtistSongs("d", "artist-id"), QueueSource.LibrarySongs,
            QueueSource.Page("old saved title"),
            QueueSource.Page("album", Route.ReleasePage("release-id")),
            QueueSource.Page("playlist", Route.PlaylistPage("playlist-id")), null,
        )) {
            store.save(SavedQueue(listOf(untimed), 0, 0.0, false, source))
            assertEquals(source, store.load()!!.source)
        }
    }

    @Test fun nothingSavedOrUnreadableGivesNothing() {
        assertNull(store.load())
        folder.root.resolve("queue.json").writeText("""{"version": 99, "items": []}""")
        assertNull(store.load())
        folder.root.resolve("queue.json").writeText("not json")
        assertNull(store.load())
        store.save(SavedQueue(listOf(untimed), 0, 0.0, false, null))
        store.clear()
        assertNull(store.load())
    }

    private fun writeVersionOneQueue(source: String) {
        folder.root.resolve("queue.json").writeText(
            """
            {
              "version": 1, "index": 0, "position": 17.5, "prefersVideo": false,
              "source": $source,
              "items": [{
                "id": "set1", "primary": {"kind": "SONG", "liked": true,
                  "track": {"id": "song", "title": "Song", "duration": 60, "playable": true}
                },
                "counterpart": null, "segments": null, "unplayable": null
              }]
            }
            """.trimIndent(),
        )
    }

    @Test fun failedReplacementIsReportedAndNextSaveCanRecover() {
        val target = folder.root.resolve("queue.json")
        target.mkdir()
        val saved = SavedQueue(listOf(paired), 0, 9.0, false, null)
        assertEquals(true, runCatching { store.save(saved) }.isFailure)
        target.delete()
        store.save(saved)
        assertEquals(9.0, store.load()!!.position, 0.0)
    }
}
