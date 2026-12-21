package dev.ema.musicprototype.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import dev.ema.musicprototype.ui.player.contrastRatio
import dev.ema.musicprototype.ui.player.hslOf
import dev.ema.musicprototype.ui.player.miniCardBase
import dev.ema.musicprototype.ui.player.worstCaseOverBlur
import dev.ema.musicprototype.ui.screens.boldMatch
import dev.ema.musicprototype.ui.screens.settingPath
import dev.ema.musicprototype.ui.theme.WidthClass
import dev.ema.musicprototype.ui.theme.WindowLayout
import dev.ema.musicprototype.ui.theme.widthClassOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShellLayoutTest {
    @Test fun wideLayoutStartsAt500() {
        assertEquals(WidthClass.COMPACT, widthClassOf(443))
        assertEquals(WidthClass.COMPACT, widthClassOf(499))
        assertEquals(WidthClass.MEDIUM, widthClassOf(500))
        assertEquals(WidthClass.MEDIUM, widthClassOf(522))
        assertEquals(WidthClass.MEDIUM, widthClassOf(839))
        assertEquals(WidthClass.EXPANDED, widthClassOf(840))
        assertFalse(WindowLayout(WidthClass.COMPACT).usesRail)
        assertTrue(WindowLayout(WidthClass.MEDIUM).usesRail)
        assertTrue(WindowLayout(WidthClass.MEDIUM).fullFramePlayer)
    }

    @Test fun settingsSearchBoldsTheMatchAndShowsThePath() {
        val text = boldMatch("번역과 발음", "발음")
        assertEquals("번역과 발음", text.text)
        assertEquals(1, text.spanStyles.size)
        assertEquals(4, text.spanStyles[0].start)
        assertEquals(6, text.spanStyles[0].end)
        assertEquals("가사 › 번역과 발음", settingPath("가사", "번역과 발음"))
        assertEquals("재생", settingPath("재생", null))
    }

    @Test fun brightArtDarkensUntilWhiteClearsTheBlur() {
        val color = miniCardBase(hue = 48f, saturation = 1f, lightness = 0.72f)
        assertTrue(contrastRatio(Color.White, worstCaseOverBlur(color)) >= 4.5f)
        assertTrue(hslOf(color)[1] <= 0.55f + 0.02f)
    }

    @Test fun grayArtStaysNeutralAndReadable() {
        val color = miniCardBase(hue = 200f, saturation = 0.02f, lightness = 0.85f)
        val hsl = hslOf(color)
        assertTrue(hsl[1] < 0.08f)
        assertTrue(contrastRatio(Color.White, worstCaseOverBlur(color)) >= 4.5f)
        assertTrue(color.toArgb() != Color.White.toArgb())
    }
}
