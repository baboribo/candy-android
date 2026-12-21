package dev.ema.musicprototype.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PlaybackEventsTest {
    @get:Rule val folder = TemporaryFolder()
    private var now = 0L
    private val events by lazy { PlaybackEvents(folder.root, now = { now }, wallClock = { 1_760_000_000_000L + now }) }

    @Test fun theTimelineSeesOnlyTheRecentWindow() {
        events.record(PlaybackEvents.Kind.PLAYER, "old")
        now = 70_000
        events.record(PlaybackEvents.Kind.CHUNK, "new", durationMillis = 300)
        assertEquals(listOf("new"), events.recent(60_000).map { it.text })
        assertEquals(300L, events.recent(60_000).single().durationMillis)
    }

    @Test fun onlyRecordingWritesAFile() {
        events.record(PlaybackEvents.Kind.PLAYER, "before")
        assertNull(events.latestFile())
        val file = events.startRecording()
        events.record(PlaybackEvents.Kind.RESOLVE, "abc itag 141", durationMillis = 812)
        events.stopRecording()
        events.record(PlaybackEvents.Kind.PLAYER, "after")
        val lines = file.readLines()
        assertEquals(1, lines.size)
        assertTrue(lines[0], lines[0].endsWith("RESOLVE abc itag 141 (812 ms)"))
        assertEquals(file, events.latestFile())
        assertNull(events.recordingFile)
    }

    @Test fun onlyTheNewestFilesAreKept() {
        repeat(PlaybackEvents.KEPT_FILES + 3) { now += 1_000; events.startRecording() }
        events.stopRecording()
        val files = folder.root.listFiles()!!.map { it.name }.sorted()
        assertEquals(PlaybackEvents.KEPT_FILES, files.size)
        assertEquals(events.latestFile()!!.name, files.last())
    }

    @Test fun historyKeepsTheLatestEvents() {
        repeat(PlaybackEvents.HISTORY_SIZE + 10) { events.record(PlaybackEvents.Kind.CHUNK, "$it") }
        val kept = events.recent(Long.MAX_VALUE / 2)
        assertEquals(PlaybackEvents.HISTORY_SIZE, kept.size)
        assertEquals("10", kept.first().text)
    }
}
