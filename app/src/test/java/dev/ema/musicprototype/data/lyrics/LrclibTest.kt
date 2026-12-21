package dev.ema.musicprototype.data.lyrics

import dev.ema.musicprototype.data.innertube.Json
import dev.ema.musicprototype.domain.Lyrics
import dev.ema.musicprototype.domain.LyricsQuery
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LrclibTest {
    private fun song(seconds: Double?) = LyricsQuery("v", "Some Title", "Some Artist", seconds)
    private fun results(vararg entries: String) = Json.parse("[${entries.joinToString(",")}]")
    private fun entry(duration: Double, synced: String? = null, plain: String? = null, instrumental: Boolean = false) =
        """{"duration":$duration,"instrumental":$instrumental,"syncedLyrics":${synced?.let { "\"$it\"" } ?: "null"},"plainLyrics":${plain?.let { "\"$it\"" } ?: "null"}}"""

    @Test fun theVersionAsLongAsTheSongIsTaken() {
        // A live take (269 s) and the album version (217 s) of the same song.
        val lyrics = Lrclib.pick(results(entry(269.0, synced = "[00:01.00]live"), entry(217.4, synced = "[00:01.00]album")), song(216.0))
        assertEquals("album", lyrics?.lines?.single()?.text)
    }

    @Test fun timedLyricsArePreferredAmongMatchingVersions() {
        val lyrics = Lrclib.pick(results(entry(200.0, plain = "only words"), entry(201.0, synced = "[00:01.00]timed")), song(200.0))
        assertTrue(lyrics!!.synced)
    }

    @Test fun plainTextWhenNoMatchingVersionHasTimes() {
        val lyrics = Lrclib.pick(results(entry(200.0, plain = "words")), song(200.0))
        assertEquals(Lyrics.plain("words", Lrclib.SOURCE), lyrics)
    }

    @Test fun nothingWithoutALengthAnInstrumentalOrADifferentLength() {
        assertNull(Lrclib.pick(results(entry(200.0, synced = "[00:01.00]a")), song(null)))
        assertNull(Lrclib.pick(results(entry(200.0, instrumental = true)), song(200.0)))
        assertNull(Lrclib.pick(results(entry(210.0, synced = "[00:01.00]a")), song(200.0)))
    }

    // Found by the title alone (the search by title and artist found nothing), as LRCLIB returned them 2026-10-18.
    private fun named(title: String, artist: String, duration: Double) =
        """{"trackName":"$title","artistName":"$artist","duration":$duration,"instrumental":false,"syncedLyrics":"[00:01.00]$title / $artist","plainLyrics":null}"""

    @Test fun byTitleTheSameSongUnderAnArtistNameInKoreanLettersIsTaken() {
        // YouTube Music in Korean names YOASOBI 요아소비; LRCLIB has YOASOBI.
        val lyrics = Lrclib.pickByTitle(results(named("怪物", "YOASOBI", 209.0)), LyricsQuery("v", "怪物", "요아소비", 209.0))
        assertEquals("怪物 / YOASOBI", lyrics?.lines?.single()?.text)
    }

    @Test fun byTitleTheRomanizedNameCountsAsTheTitle() {
        val lyrics = Lrclib.pickByTitle(results(named("勇者 - Yūsha", "YOASOBI", 204.0)), LyricsQuery("v", "Yūsha", "요아소비", 204.0))
        assertTrue(lyrics!!.synced)
    }

    @Test fun byTitleAnotherArtistsSongWithTheSameTitleAndLengthIsNotTaken() {
        // Each of these came first in a title-only search, and is another song.
        assertNull(Lrclib.pickByTitle(results(named("Biri Biri", "King Saha", 192.0)), LyricsQuery("v", "Biri-Biri", "요아소비", 192.0)))
        assertNull(Lrclib.pickByTitle(results(named("IDOL", "BTS", 226.0)), LyricsQuery("v", "Idol", "요아소비", 226.0)))
        assertNull(Lrclib.pickByTitle(results(named("怪物", "YOASOBI", 215.0)), LyricsQuery("v", "怪物", "요아소비", 209.0)))
    }

    @Test fun withOurTitleAndArtistAFewMoreSecondsAreAllowed() {
        // FX戦士くるみちゃん: 199 s on LRCLIB, 204 s on YouTube Music.
        val kurumi = LyricsQuery("v", "FX戦士くるみちゃん", "福賀くるみ（CV：鈴木愛奈）", 204.0)
        assertTrue(Lrclib.pick(results(named("FX戦士くるみちゃん", "福賀くるみ（CV：鈴木愛奈）", 199.0)), kurumi)!!.synced)
        // Another artist's entry gets no such leeway, nor does one six seconds off.
        assertNull(Lrclib.pick(results(named("FX戦士くるみちゃん", "Someone Else", 199.0)), kurumi))
        assertNull(Lrclib.pick(results(named("FX戦士くるみちゃん", "福賀くるみ（CV：鈴木愛奈）", 198.0)), kurumi))
    }

    @Test fun theClosestLengthIsTaken() {
        fun take(seconds: Int) = """{"trackName":"A","artistName":"B","duration":$seconds,"syncedLyrics":"[00:01.00]$seconds s"}"""
        val lyrics = Lrclib.pick(results(take(200), take(203)), LyricsQuery("v", "A", "B", 204.0))
        assertEquals("203 s", lyrics?.lines?.single()?.text)
    }
}
