package dev.ema.musicprototype.data.lyrics

import dev.ema.musicprototype.data.innertube.Json
import dev.ema.musicprototype.domain.Lyrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/** Exercises the actual parser and clock against the same versioned fixture as the lyrics service. */
class CandyContractTest {
    private val fixture: Json = Json.parse(
        requireNotNull(javaClass.classLoader?.getResourceAsStream("contracts/phase1-v1.json"))
            .bufferedReader(Charsets.UTF_8).use { it.readText() },
    )

    @Test fun mainAndBackgroundExtrasFollowTheSameHumanOnlyContract() {
        assertEquals(1, fixture["version"]?.number?.toInt())
        for (case in requireNotNull(fixture["extraCases"]).array) {
            val id = requireNotNull(case["id"]?.string)
            val answer = requireNotNull(case["answer"])
            val expected = requireNotNull(case["expected"])
            val lyrics = requireNotNull(EditedLyrics.lyrics(answer)) { id }
            val line = lyrics.lines.single()
            val main = requireNotNull(lyrics.extras).lines.single()
            val bg = requireNotNull(line.background)
            assertEquals(id, answer["ai"]?.string == "blocked", lyrics.aiBlocked)
            assertEquals(id, expected["mainReading"]?.bool, main.pieces.any { it.reading.isNotEmpty() })
            assertEquals(id, expected["mainTranslation"]?.bool, main.translation.isNotEmpty())
            assertEquals(id, expected["backgroundReading"]?.bool, bg.pieces.any { it.reading.isNotEmpty() })
            assertEquals(id, expected["backgroundTranslation"]?.bool, bg.translation.isNotEmpty())
            assertEquals(id, "one two", line.text)
            assertEquals(id, "echo", bg.text)
            assertEquals(id, 0L, line.startMs)
            assertEquals(id, 300L, line.endMs)
            assertEquals(id, listOf(Lyrics.WordTime(0, 100), Lyrics.WordTime(100, 200)), line.wordTimes)
            assertEquals(id, listOf(Lyrics.WordTime(150, 250)), bg.wordTimes)
        }
    }

    @Test fun videoClockMapsOnlyTheReferenceOrStoredHalfOpenRanges() {
        val video = requireNotNull(fixture["video"])
        val answer = Json.obj(
            "main_video_id" to requireNotNull(video["main"]),
            "video_timing" to requireNotNull(video["timing"]),
        )
        val timing = EditedLyrics.meta(answer).videoTiming
        assertNotNull(timing)
        val clock = requireNotNull(timing)
        for (probe in requireNotNull(video["probes"]).array) {
            val id = requireNotNull(probe["video"]?.string)
            val ms = requireNotNull(probe["videoMs"]?.number).toLong()
            assertEquals("$id at $ms", probe["songMs"]?.number?.toLong(), clock.songTimeAt(id, ms))
        }
    }
}
