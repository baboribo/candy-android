package dev.ema.musicprototype.ui.player

import dev.ema.musicprototype.domain.Lyrics
import org.junit.Assert.assertEquals
import org.junit.Test

class VoicesTest {
    private val miku = Lyrics.Singer("v1", "初音ミク", null)
    private val teto = Lyrics.Singer("v2", "重音テト", null)
    private fun line(vararg singers: String) = Lyrics.Line("x", 0, singers.toList())

    @Test fun eachSingerChangeIsNamedOnceAndSideComesFromTheLine() {
        val lyrics = Lyrics(
            listOf(line("v1"), line("v1"), Lyrics.Line("x", 0, listOf("v2"), side = "right"), Lyrics.Line("", 0), Lyrics.Line("x", 0, listOf("v2"), side = "right"), line("v1", "v2"), line()),
            synced = true, source = "Candy", cast = listOf(miku, teto),
        )
        val voices = voices(lyrics)
        assertEquals(listOf(false, false, true, false, true, false, false), voices.map { it.end })
        // A break or an unassigned line doesn't make the same singer be named again.
        assertEquals(listOf(listOf(miku), emptyList(), listOf(teto), emptyList(), emptyList(), listOf(miku, teto), emptyList()), voices.map { it.named })
    }

    @Test fun lyricsWithoutSingersNameNoOneAndStayLeft() {
        val voices = voices(Lyrics.plain("a\nb", "LRCLIB"))
        assertEquals(listOf(Voice(false, emptyList()), Voice(false, emptyList())), voices)
    }
}
