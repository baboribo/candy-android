package dev.ema.musicprototype.data.lyrics

import dev.ema.musicprototype.domain.Lyrics
import dev.ema.musicprototype.domain.LyricsQuery
import dev.ema.musicprototype.domain.LyricsSource
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class LyricsFinderTest {
    private val query = LyricsQuery("v1", "Song", "Artist", 200.0)
    private val timedLyrics = Lyrics(listOf(Lyrics.Line("a", 1_000)), synced = true, source = "LRCLIB")
    private val plainFromTimed = Lyrics.plain("a", source = "LRCLIB")
    private val plainFromService = Lyrics.plain("a", source = "Musixmatch")

    @Test fun timedLyricsWinOverTheServicesPlainText() = runTest {
        assertEquals(timedLyrics, LyricsFinder(listOf(LyricsSource { timedLyrics }), { plainFromService }).find(query))
    }

    @Test fun withoutTimesTheServicesTextComesBeforeTheOtherPlainText() = runTest {
        assertEquals(plainFromService, LyricsFinder(listOf(LyricsSource { plainFromTimed }), { plainFromService }).find(query))
        assertEquals(plainFromTimed, LyricsFinder(listOf(LyricsSource { plainFromTimed }), { null }).find(query))
    }

    @Test fun oneSourceDownStillGivesTheOthers() = runTest {
        assertEquals(plainFromService, LyricsFinder(listOf(LyricsSource { throw IOException() }), { plainFromService }).find(query))
        assertEquals(timedLyrics, LyricsFinder(listOf(LyricsSource { timedLyrics }), { throw IOException() }).find(query))
    }

    @Test fun everySourceDownFailsAndIsTriedAgainLater() = runTest {
        var up = false
        val finder = LyricsFinder(listOf(LyricsSource { if (up) timedLyrics else throw IOException() }), { throw IOException() })
        assertTrue(runCatching { finder.find(query) }.exceptionOrNull() is IOException)
        up = true
        assertEquals(timedLyrics, finder.find(query))
    }

    @Test fun aSongIsLookedUpOnceEvenWhenNothingWasFound() = runTest {
        var asked = 0
        val finder = LyricsFinder(listOf(LyricsSource { asked++; null }), { null })
        assertNull(finder.find(query))
        assertNull(finder.find(query))
        assertEquals(1, asked)
    }

    @Test fun aLengthLearnedLaterIsLookedUpAgain() = runTest {
        // Home shelves list songs without a length; the audio tells it once it plays.
        val timed = LyricsFinder(listOf(LyricsSource { q -> if (q.durationSeconds != null) timedLyrics else plainFromTimed }), { plainFromService })
        assertEquals(plainFromService, timed.find(query.copy(durationSeconds = null)))
        assertEquals(timedLyrics, timed.find(query))
    }

    @Test fun plainTextGivenWhileTheTimedSourceWasDownIsNotKept() = runTest {
        var up = false
        val finder = LyricsFinder(listOf(LyricsSource { if (up) timedLyrics else throw IOException() }), { plainFromService })
        assertEquals(plainFromService, finder.find(query))
        up = true
        assertEquals(timedLyrics, finder.find(query))
    }

    private val qqTimed = Lyrics(listOf(Lyrics.Line("b", 1_000)), synced = true, source = "QQ Music")

    @Test fun theSecondTimedSourceIsAskedOnlyWhenTheFirstHasNoTimes() = runTest {
        var qqAsked = 0
        val qq = LyricsSource { qqAsked++; qqTimed }
        assertEquals(timedLyrics, LyricsFinder(listOf(LyricsSource { timedLyrics }, qq), { plainFromService }).find(query))
        assertEquals(0, qqAsked)
        assertEquals(qqTimed, LyricsFinder(listOf(LyricsSource { plainFromTimed }, qq), { plainFromService }).find(query))
        assertEquals(qqTimed, LyricsFinder(listOf(LyricsSource { null }, qq), { plainFromService }).find(query))
    }

    @Test fun aTimedSourceDownLetsTheNextOneAnswer() = runTest {
        assertEquals(qqTimed, LyricsFinder(listOf(LyricsSource { throw IOException() }, LyricsSource { qqTimed }), { plainFromService }).find(query))
    }

    @Test fun forgettingLooksUpAgain() = runTest {
        var asked = 0
        val finder = LyricsFinder(listOf(LyricsSource { asked++; null }), { null })
        finder.find(query)
        finder.forget()
        finder.find(query)
        assertEquals(2, asked)
    }

    private fun named(name: String, answer: suspend (LyricsQuery) -> Lyrics?) = object : LyricsSource {
        override val name = name
        override suspend fun find(query: LyricsQuery) = answer(query)
    }

    @Test fun eachSourceIsAnnouncedAsItIsWaitedFor() = runTest {
        val steps = mutableListOf<LyricsFinder.Step>()
        val finder = LyricsFinder(listOf(named("LRCLIB") { null }, named("QQ Music") { null }), named("YouTube Music") { plainFromService })
        finder.find(query, onStep = { steps += it })
        assertEquals(
            listOf(LyricsFinder.Step("LRCLIB", true), LyricsFinder.Step("QQ Music", true), LyricsFinder.Step("YouTube Music", false)),
            steps,
        )
        // Known already: nothing to wait for, nothing announced.
        steps.clear()
        finder.find(query, onStep = { steps += it })
        assertEquals(emptyList<LyricsFinder.Step>(), steps)
    }

    @Test fun timedLyricsFoundFirstEndTheSteps() = runTest {
        val steps = mutableListOf<LyricsFinder.Step>()
        LyricsFinder(listOf(named("LRCLIB") { timedLyrics }, named("QQ Music") { qqTimed }), named("YouTube Music") { plainFromService })
            .find(query, onStep = { steps += it })
        assertEquals(listOf(LyricsFinder.Step("LRCLIB", true)), steps)
    }

    @Test fun lyricsEditedOnTheWebComeFirstEvenWhenPlain() = runTest {
        val edited = Lyrics.plain("fixed by hand", source = "Candy")
        var askedLrclib = false
        val finder = LyricsFinder(listOf(named("LRCLIB") { askedLrclib = true; timedLyrics }), named("YouTube Music") { plainFromService }, edited = CandyLyricsSource { CandyLookup(lyrics = edited) })
        assertEquals(edited, finder.find(query))
        assertTrue(!askedLrclib)
    }

    @Test fun withoutEditedLyricsTheOtherSourcesAnswerAsBefore() = runTest {
        val noSong = LyricsFinder(listOf(named("LRCLIB") { timedLyrics }), named("YouTube Music") { plainFromService }, edited = CandyLyricsSource { CandyLookup(mayRequestExtras = true) })
        assertEquals(timedLyrics, noSong.find(query))
        val unreachable = LyricsFinder(listOf(named("LRCLIB") { timedLyrics }), named("YouTube Music") { plainFromService }, edited = CandyLyricsSource { CandyLookup(failure = IOException("offline")) })
        assertEquals(timedLyrics, unreachable.find(query))
    }

    @Test fun candyIsCheckedOnEveryLookupButExternalOriginalIsCached() = runTest {
        var askedCandy = 0
        var askedExternal = 0
        var answer = CandyLookup(mayRequestExtras = true)
        val finder = LyricsFinder(
            listOf(LyricsSource { askedExternal++; timedLyrics }), { plainFromService },
            edited = CandyLyricsSource { askedCandy++; answer },
        )
        assertEquals(LyricsFinder.Lookup(timedLyrics, true), finder.lookup(query))
        assertEquals(LyricsFinder.Lookup(timedLyrics, true), finder.lookup(query))
        val edited = Lyrics.plain("edited", "Candy")
        answer = CandyLookup(lyrics = edited)
        assertEquals(LyricsFinder.Lookup(edited), finder.lookup(query))
        answer = CandyLookup(lyrics = edited.copy(aiBlocked = true))
        assertEquals(LyricsFinder.Lookup(edited.copy(aiBlocked = true)), finder.lookup(query))
        answer = CandyLookup(blocked = true) // Full: never return the former Candy body.
        assertEquals(LyricsFinder.Lookup(timedLyrics.copy(aiBlocked = true)), finder.lookup(query))
        answer = CandyLookup(blocked = true, failure = IOException("offline"))
        assertEquals(LyricsFinder.Lookup(timedLyrics.copy(aiBlocked = true)), finder.lookup(query))
        answer = CandyLookup(blocked = true, mayRequestExtras = true) // Unlinked, online recheck allowed.
        assertEquals(LyricsFinder.Lookup(timedLyrics.copy(aiBlocked = true), true), finder.lookup(query))
        answer = CandyLookup(lyrics = edited)
        assertEquals(LyricsFinder.Lookup(edited), finder.lookup(query))
        assertEquals(8, askedCandy)
        assertEquals(1, askedExternal)
    }

    @Test fun aFullBlockWithNoExternalLyricsDoesNotResurrectAnOlderCandyResult() = runTest {
        var candy = CandyLookup(lyrics = Lyrics.plain("Candy", "Candy"))
        val finder = LyricsFinder(emptyList(), { null }, CandyLyricsSource { candy })
        assertEquals("Candy", finder.find(query)!!.lines.single().text)
        candy = CandyLookup(blocked = true)
        assertNull(finder.find(query))
        candy = CandyLookup(blocked = true, failure = IOException("offline"))
        assertNull(finder.find(query))
    }

    @Test fun reconnectOrRetryCanRetryANegativeExternalCache() = runTest {
        var answer: Lyrics? = null
        var asked = 0
        val finder = LyricsFinder(emptyList(), { asked++; answer }, CandyLyricsSource { CandyLookup(mayRequestExtras = true) })
        assertNull(finder.lookup(query).lyrics)
        answer = plainFromService
        assertNull(finder.lookup(query).lyrics)
        assertEquals(plainFromService, finder.lookup(query, retryEmpty = true).lyrics)
        assertEquals(2, asked)
    }

    @Test fun onlyAValidatedReconnectTriggersAnotherLookup() = runTest {
        assertEquals(emptyList<Unit>(), flowOf(true, true, true, false, false).reconnects().toList())
        assertEquals(listOf(Unit), flowOf(false, false, true, true).reconnects().toList())
        assertEquals(listOf(Unit, Unit), flowOf(true, false, false, true, true, false, true).reconnects().toList())
    }
}
