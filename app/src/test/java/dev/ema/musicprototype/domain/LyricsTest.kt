package dev.ema.musicprototype.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsTest {
    private fun line(ms: Long?, text: String) = Lyrics.Line(text, ms)

    @Test fun eachTimedLineKeepsItsTime() {
        val lines = Lrc.parse("[00:01.50]first\n[01:02.345]second\n[02:03]third")
        assertEquals(listOf(line(1_500, "first"), line(62_345, "second"), line(123_000, "third")), lines)
    }

    @Test fun aLineWithSeveralTimesIsRepeatedAtEachInTimeOrder() {
        val lines = Lrc.parse("[00:10.00]verse\n[00:05.00][00:20.00]chorus")
        assertEquals(listOf(line(5_000, "chorus"), line(10_000, "verse"), line(20_000, "chorus")), lines)
    }

    @Test fun aColonBeforeTheHundredthsReadsLikeAPoint() {
        assertEquals(listOf(line(83_450, "x")), Lrc.parse("[01:23:45]x"))
    }

    @Test fun anEmptyTimedLineIsABreak() {
        val lines = Lrc.parse("[00:01.00]a\n[00:04.00]\n[00:09.00]b")
        assertEquals(line(4_000, ""), lines[1])
        assertTrue(lines[1].isBreak)
    }

    @Test fun offsetMovesEveryLineEarlierWhenPositive() {
        // LRC: a positive offset shows the lines sooner.
        assertEquals(listOf(line(800, "a")), Lrc.parse("[offset:+200]\n[00:01.00]a"))
        assertEquals(listOf(line(1_300, "a")), Lrc.parse("[offset:-300]\n[00:01.00]a"))
    }

    @Test fun tagsWordTimesAndUntimedTextAreLeftOut() {
        val lines = Lrc.parse("[ti:Song]\n[ar:Artist]\nno time here\n[00:01.00]<00:01.00>one <00:01.50>two")
        assertEquals(listOf(line(1_000, "one two")), lines)
    }

    @Test fun plainTextBecomesUntimedLinesWithItsBreaks() {
        val lyrics = Lyrics.plain("a\nb\n\nc", source = "x")
        assertFalse(lyrics.synced)
        assertEquals(listOf(line(null, "a"), line(null, "b"), line(null, ""), line(null, "c")), lyrics.lines)
    }

    @Test fun theLineAtATimeIsTheLastOneStarted() {
        val lyrics = Lyrics(Lrc.parse("[00:02.00]a\n[00:05.00]b"), synced = true, source = "x")
        assertNull(lyrics.lineAt(1_000))
        assertEquals(0, lyrics.lineAt(2_000))
        assertEquals(0, lyrics.lineAt(4_999))
        assertEquals(1, lyrics.lineAt(60_000))
        assertNull(Lyrics.plain("a", source = "x").lineAt(3_000))
    }

    @Test fun aVideoIsLookedUpByItsSongSide() {
        val song = Track("song", "Song", "Artist", artistId = null, album = "", releaseId = null, artwork = Artwork.Midnight, duration = 200.0)
        val video = song.copy(id = "video", title = "Song (Official Video)", duration = 245.0)
        val item = QueueItem("e1", QueueVariant(video, MediaKind.OFFICIAL_VIDEO), counterpart = QueueVariant(song, MediaKind.SONG))
        // The video's id goes along: the web editor may have linked the song by its video.
        assertEquals(LyricsQuery("song", "Song", "Artist", 200.0, otherVideoId = "video"), item.lyricsQuery())
        val songOnly = QueueItem("e2", QueueVariant(song, MediaKind.SONG))
        assertEquals(null, songOnly.lyricsQuery().otherVideoId)
    }

    @Test fun videoTimingMapsOnlyKnownVideoRanges() {
        val main = "mainvideo01"
        val other = "othervideo1"
        val timing = LyricsMeta.VideoTiming(main, mapOf(other to listOf(
            LyricsMeta.VideoCut(2000, 8000, 1000),
            LyricsMeta.VideoCut(10000, 11000, 9000),
        )))
        assertEquals(4500L, timing.songTimeAt(main, 4500))
        assertEquals(listOf(4500L), timing.videoTimesAt(main, 4500))
        assertNull(timing.songTimeAt(main, -1))
        assertNull(timing.songTimeAt(other, 999))
        assertEquals(2000L, timing.songTimeAt(other, 1000))
        assertEquals(7999L, timing.songTimeAt(other, 6999))
        assertNull(timing.songTimeAt(other, 7000))
        assertNull(timing.songTimeAt(other, 8000))
        assertEquals(10000L, timing.songTimeAt(other, 9000))
        assertNull(timing.songTimeAt(other, 10000))
        assertEquals(listOf(4000L), timing.videoTimesAt(other, 5000))
        assertEquals(emptyList<Long>(), timing.videoTimesAt(other, 8000))
        assertNull(timing.songTimeAt("unknown", 4000))
        assertEquals(emptyList<Long>(), timing.videoTimesAt("unknown", 4000))
    }

    @Test fun adjacentCutsAndRepeatedSongSpansHaveUnambiguousVideoRanges() {
        val video = "othervideo1"
        val timing = LyricsMeta.VideoTiming(null, mapOf(video to listOf(
            LyricsMeta.VideoCut(0, 1000, 3000),
            LyricsMeta.VideoCut(0, 1000, 4000),
        )))
        assertEquals(999L, timing.songTimeAt(video, 3999))
        assertEquals(0L, timing.songTimeAt(video, 4000))
        assertEquals(listOf(3500L, 4500L), timing.videoTimesAt(video, 500))
        assertEquals(emptyList<Long>(), timing.videoTimesAt(video, 1000))
    }


    private fun media(id: String, kind: MediaKind = MediaKind.SONG) =
        QueueVariant(Track(id, "Song", "Artist", artistId = null, album = "", releaseId = null,
            artwork = Artwork.Midnight, duration = 200.0), kind)

    @Test fun mappedVideoFollowsAndSeeksOnlyWithinTheRegisteredCut() {
        val main = "mainvideo01"
        val mv = "othervideo1"
        val lyrics = Lyrics(listOf(line(0, "outside"), line(2000, "inside"), line(5000, "later"), line(8000, "end")),
            synced = true, source = "Candy", meta = LyricsMeta(videoTiming = LyricsMeta.VideoTiming(main,
                mapOf(mv to listOf(LyricsMeta.VideoCut(1000, 8000, 10000))))))
        val timing = lyrics.playbackTiming(media(mv, MediaKind.OFFICIAL_VIDEO), main)
        assertTrue(timing.canSync)
        assertTrue(timing.hasCuts)
        assertNull(timing.lineAt(9999))
        assertNull(timing.lineAt(10000)) // the line that started before the cut is not part of this video
        assertEquals(1, timing.lineAt(11000))
        assertEquals(2, timing.lineAt(16999))
        assertNull(timing.lineAt(17000))
        assertNull(timing.lineAt(20000))
        assertNull(timing.seekMs(lyrics.lines[0]))
        assertEquals(11000L, timing.seekMs(lyrics.lines[1]))
        assertEquals(14000L, timing.seekMs(lyrics.lines[2]))
        assertNull(timing.seekMs(lyrics.lines[3]))
        assertEquals(8000L, lyrics.lines.last().startMs)
    }

    @Test fun referenceVideoUsesItsOwnClockEvenWhenTheQueueSongIsDifferent() {
        val main = "mainvideo01"
        val audio = "othervideo1"
        val lyrics = Lyrics(listOf(line(2000, "a"), line(5000, "b")), true, "Candy",
            meta = LyricsMeta(videoTiming = LyricsMeta.VideoTiming(main,
                mapOf(audio to listOf(LyricsMeta.VideoCut(2000, 6000, 0))))))
        val original = lyrics.playbackTiming(media(main, MediaKind.OFFICIAL_VIDEO), audio)
        val other = lyrics.playbackTiming(media(audio), audio)
        assertTrue(original.canSync)
        assertFalse(original.hasCuts)
        assertEquals(0, original.lineAt(3000))
        assertEquals(2000L, original.seekMs(lyrics.lines[0]))
        assertEquals(0, other.lineAt(0))
        assertEquals(0L, other.seekMs(lyrics.lines[0]))
        assertEquals(1, other.lineAt(3000))
        assertNull(other.lineAt(4000))
    }

    @Test fun missingVideoTimingIsStaticWhileLegacySongTimingStillWorks() {
        val song = "mainvideo01"
        val mv = "othervideo1"
        val plain = Lyrics.plain("a", "external")
        val legacy = Lyrics(listOf(line(2000, "a")), true, "external")
        val known = legacy.copy(meta = LyricsMeta(videoTiming = LyricsMeta.VideoTiming(song, emptyMap())))
        for (lyrics in listOf(legacy, known, plain)) {
            val timing = lyrics.playbackTiming(media(mv, MediaKind.OFFICIAL_VIDEO), song)
            assertFalse(timing.canSync)
            assertNull(timing.lineAt(3000))
            assertNull(timing.seekMs(lyrics.lines.first()))
        }
        assertFalse(legacy.playbackTiming(media(mv, MediaKind.USER_VIDEO), mv).canSync)
        val audio = legacy.playbackTiming(media(song), song)
        assertTrue(audio.canSync)
        assertEquals(0, audio.lineAt(3000))
        assertEquals(2000L, audio.seekMs(legacy.lines[0]))
        assertFalse(legacy.playbackTiming(media(mv), song).canSync)
        assertFalse(known.playbackTiming(media(mv), mv).canSync)
        assertFalse(known.playbackTiming(null, song).canSync)
        assertFalse(plain.playbackTiming(media(song), song).canSync)
    }

    @Test fun gapsAndRepeatedCutsNeverSelectAnAmbiguousSeekDestination() {
        val mv = "othervideo1"
        val lyrics = Lyrics(listOf(line(0, "a"), line(500, "b")), true, "Candy",
            meta = LyricsMeta(videoTiming = LyricsMeta.VideoTiming(null, mapOf(mv to listOf(
                LyricsMeta.VideoCut(0, 1000, 3000),
                LyricsMeta.VideoCut(0, 1000, 5000),
            )))))
        val timing = lyrics.playbackTiming(media(mv, MediaKind.USER_VIDEO), mv)
        assertEquals(1, timing.lineAt(3999))
        assertNull(timing.lineAt(4000))
        assertNull(timing.lineAt(4999))
        assertEquals(0, timing.lineAt(5000))
        assertNull(timing.seekMs(lyrics.lines[0]))
    }


    @Test fun globalOffsetAndLeadingStampsKeepLiteralBrackets() {
        val input = "\uFEFF [00:01:20][00:03.4]<00:01.20>A [Chorus] [03:00]\ntext [01:00]\n[offset:+1500]"
        assertEquals(listOf(line(0, "A [Chorus] [03:00]"), line(1900, "A [Chorus] [03:00]")), Lrc.parse(input))
        assertEquals(listOf(line(100, "B")), Lrc.parse("[offset:-100]\n[00:00]B"))
    }

    @Test fun partialAndReversedTimesUseTheLatestStartedLine() {
        val lyrics = Lyrics(listOf(line(3000, "a"), line(null, "b"), line(1000, "c")), true, "Candy")
        assertNull(lyrics.lineAt(900))
        assertEquals(2, lyrics.lineAt(1200))
        assertEquals(0, lyrics.lineAt(3500))
    }
}
