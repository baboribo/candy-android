package dev.ema.musicprototype.data.lyrics

import dev.ema.musicprototype.data.innertube.Json
import dev.ema.musicprototype.domain.Lyrics
import dev.ema.musicprototype.domain.LyricsExtras
import dev.ema.musicprototype.domain.LyricsMeta
import dev.ema.musicprototype.domain.LyricsQuery
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class EditedLyricsTest {
    @Test fun legacyOrderDoesNotInsertAnInstrumentalOverAnotherVoice() {
        val result = requireNotNull(EditedLyrics.lyrics(Json.parse("""{"number":1,"doc":{"format":3,"lines":[
            {"text":"lead","start":0,"end":1000},{"text":"last","start":9000,"end":10000},
            {"text":"backing","start":500,"end":9000}]}}""")))
        assertEquals(listOf("lead", "last", "backing"), result.lines.map { it.text })
        assertEquals(2, result.lineAt(4500))
        assertEquals(1, result.lineAt(9500))
    }

    private fun read(text: String) = EditedLyrics.pieces(text).map { it.text to it.reading }

    @Test fun groupsAreCaptionedAndPlainTextSplitsAtSpaces() {
        assertEquals(
            listOf("外" to "소토", "出た" to "데타", " " to "", "終わった" to "오왓타", " " to "", "I" to "", " " to "", "love" to ""),
            read("{外|소토}{出た|데타} {終わった|오왓타} I love"),
        )
    }

    @Test fun aLineWithoutReadingsStaysOnePiece() {
        assertEquals(listOf("Is this the real life?" to ""), read("Is this the real life?"))
        assertEquals(emptyList<Pair<String, String>>(), read(""))
    }

    @Test fun syllablesOfAWordWithoutAReadingAreTheirOwnPieces() {
        // The web editor writes the syllables of "love" as {lo|}{ve|}; the line still reads "I love you".
        assertEquals(listOf("I" to "", " " to "", "lo" to "", "ve" to "", " " to "", "you" to ""), read("I {lo|}{ve|} you"))
        assertEquals("I love you", EditedLyrics.pieces("I {lo|}{ve|} you").joinToString("") { it.text })
    }

    @Test fun aBackslashKeepsTheMarksAsLetters() {
        assertEquals(listOf("a{b}" to "", " " to "", "c|d" to "씨"), read("""a\{b\} {c\|d|씨}"""))
        // Not closed: the brace is just a letter.
        assertEquals(listOf("{ドル" to ""), read("{ドル"))
    }

    // The shape lyrics-song answers with (a format 3 doc, docs/lyrics-format.md).
    private val answer = Json.parse(
        """{"number":7,"doc":{"format":3,"cast":[],"lines":[
            {"start":1000,"end":3950,"text":"{外|소토}{出た|데타}","tr":"밖에 나온"},
            {"start":4000,"text":""},
            {"start":5000,"text":"I love","tr":"사랑해"}]}}""",
    )

    @Test fun aTimedDocBecomesTimedLyricsWithItsReadingsAndTranslation() {
        val lyrics = EditedLyrics.lyrics(answer)!!
        assertTrue(lyrics.synced)
        assertEquals(listOf("外出た", "", "I love"), lyrics.lines.map { it.text })
        assertEquals(listOf(1000L, 4000L, 5000L), lyrics.lines.map { it.startMs })
        val extras = lyrics.extras!!
        assertEquals(7, extras.revision)
        assertEquals("소토", extras.lines[0].pieces[0].reading)
        assertEquals("사랑해", extras.lines[2].translation)
    }

    @Test fun format3WordTimesFollowTheEditorUnitsAndKeepBackgroundSeparate() {
        val answer = Json.parse(
            """{"number":1,"doc":{"format":3,"cast":[],"lines":[
                {"start":1000,"end":4500,"text":"{外|소토} I {lo|}{ve|} you","words":[[1000,1500],[1600,1800],[1900,2000],[2000,2200],[2300,3000]],
                 "bg":{"text":"oh yeah","words":[[3100,3500],[3600,4000]]}}]}}""",
        )
        val lyrics = EditedLyrics.lyrics(answer)!!
        val line = lyrics.lines.single()
        val pieces = lyrics.extras!!.lines.single().pieces
        assertEquals("外 I love you", line.text)
        assertEquals(listOf("外", "I", "lo", "ve", "you"), LyricsExtras.timedPieces(pieces).map { it.text })
        assertEquals("소토", LyricsExtras.timedPieces(pieces).first().reading)
        assertEquals(4500L, line.endMs)
        assertEquals(
            listOf(Lyrics.WordTime(1000, 1500), Lyrics.WordTime(1600, 1800), Lyrics.WordTime(1900, 2000),
                Lyrics.WordTime(2000, 2200), Lyrics.WordTime(2300, 3000)), line.wordTimes,
        )
        val bg = line.background!!
        assertEquals("oh yeah", bg.text)
        assertEquals(listOf(Lyrics.WordTime(3100, 3500), Lyrics.WordTime(3600, 4000)), bg.wordTimes)
    }

    @Test fun legacyWordStartsHaveDocumentedEndsButUnknownEndsStayUnknown() {
        val answer = Json.parse(
            """{"number":1,"doc":{"format":3,"cast":[],"lines":[
                {"start":0,"end":900,"text":"one two","words":[0,400]},
                {"start":1000,"text":"three four","words":[1000,1400]}]}}""",
        )
        val lyrics = EditedLyrics.lyrics(answer)!!
        assertEquals(listOf(Lyrics.WordTime(0, 400), Lyrics.WordTime(400, 900)), lyrics.lines[0].wordTimes)
        assertEquals(listOf(Lyrics.WordTime(1000, 1400), Lyrics.WordTime(1400, null)), lyrics.lines[1].wordTimes)
    }

    @Test fun wordTimingUsesTheSameUnicodeWhitespaceAsTheServer() {
        val answer = Json.parse(
            """{"number":1,"doc":{"format":3,"cast":[],"lines":[
                {"start":0,"text":"one　two three","words":[0,100,200]}]}}""",
        )
        val lyrics = EditedLyrics.lyrics(answer)!!
        assertEquals(listOf("one", "two", "three"), LyricsExtras.timedPieces(lyrics.extras!!.lines.single().pieces).map { it.text })
        assertEquals(3, lyrics.lines.single().wordTimes.size)
    }

    @Test fun malformedWordTimesFallBackToLineTimingWithoutLosingTextOrBackground() {
        for (words in listOf("null", "[]", "[0]", "[0,-1]", "[100,0]", "[0,1.5]",
            "[0,[1,2]]", "[[0,200],[100,300]]", "[[100,0],[200,300]]", "[[0],[200,300]]")) {
            val answer = Json.parse(
                """{"number":1,"doc":{"format":3,"cast":[],"lines":[
                    {"start":0,"end":1000,"text":"one two","words":$words,
                     "bg":{"text":"oh","words":[[500,700]]}}]}}""",
            )
            val line = EditedLyrics.lyrics(answer)!!.lines.single()
            assertEquals("one two", line.text)
            assertEquals(0L, line.startMs)
            assertEquals(emptyList<Lyrics.WordTime>(), line.wordTimes)
            assertEquals(listOf(Lyrics.WordTime(500, 700)), line.background!!.wordTimes)
        }
    }

    @Test fun aDocWithoutTimesIsPlainAndOneInAnotherFormatIsIgnored() {
        val plain = Json.parse("""{"number":1,"doc":{"format":3,"cast":[],"lines":[{"text":"a"},{"text":"b"}]}}""")
        assertFalse(EditedLyrics.lyrics(plain)!!.synced)
        assertNull(EditedLyrics.lyrics(Json.parse("""{"number":1,"doc":{"format":2,"lines":[]}}""")))
    }

    @Test fun aBreakGoesWhereTheSongIsSilentForMoreThanFiveSeconds() {
        val answer = Json.parse(
            """{"number":2,"doc":{"format":3,"cast":[],"lines":[
                {"start":6000,"end":8000,"text":"a"},
                {"start":9000,"end":10000,"text":"b"},
                {"text":""},
                {"start":16000,"end":17000,"text":"c"},
                {"start":16500,"end":21000,"text":"d"},
                {"start":24000,"end":25000,"text":"e"}]}}""",
        )
        val lyrics = EditedLyrics.lyrics(answer)!!
        assertTrue(lyrics.synced)
        // Silence before the first line and after b (6 s) become breaks; the blank line is only
        // spacing; d overlaps c, so the 3 s after d is too short for one.
        assertEquals(listOf("", "a", "b", "", "c", "d", "e"), lyrics.lines.map { it.text })
        assertEquals(listOf(0L, 6000L, 9000L, 10000L, 16000L, 16500L, 24000L), lyrics.lines.map { it.startMs })
        assertEquals(lyrics.lines.size, lyrics.extras!!.lines.size)
    }

    @Test fun theProviderIsCreditedUntilAPersonChangesTheTextAndUncheckedAiIsSaid() {
        fun lyricsWith(prov: String) = EditedLyrics.lyrics(
            Json.parse("""{"number":1,"doc":{"format":3,"cast":[],"lines":[{"start":0,"text":"a","prov":{"text":{"src":"lrclib"},"tr":{"src":"ai","checked":false}}},{"start":1,"text":"b","prov":$prov}]}}"""),
        )!!
        val asFound = lyricsWith("""{"text":{"src":"lrclib"},"tr":{"src":"ai","checked":true}}""")
        assertEquals(Lrclib.SOURCE, asFound.source)
        assertTrue(asFound.aiUnchecked)
        val edited = lyricsWith("""{"text":{"src":"human","by":"x","checked":true}}""")
        assertEquals(EditedLyrics.SOURCE, edited.source)
        // Checked everywhere: nothing left to say.
        val checked = EditedLyrics.lyrics(Json.parse("""{"number":1,"doc":{"format":3,"cast":[],"lines":[{"start":0,"text":"a","prov":{"tr":{"src":"ai","checked":true}}}]}}"""))!!
        assertFalse(checked.aiUnchecked)
        assertEquals(EditedLyrics.SOURCE, checked.source)
    }

    @Test fun aCharactersVoiceInThisSongIsNamed() {
        val answer = Json.parse(
            """{"number":1,"singers":[{"ref":"v1","name":"鳴海","image":null,"voice":"中島ヨシキ"}],
               "doc":{"format":3,"cast":[{"ref":"v1","artist":"a","voice":"b"}],"lines":[{"start":0,"text":"a","singers":["v1"]}]}}""",
        )
        val singer = EditedLyrics.lyrics(answer)!!.cast.single()
        assertEquals(Lyrics.Singer("v1", "鳴海", null, "中島ヨシキ"), singer)
        assertEquals("鳴海(CV.中島ヨシキ)", singer.label)
    }

    @Test fun singersAndBackgroundVocalsComeAlong() {
        val answer = Json.parse(
            """{"number":2,"singers":[{"ref":"v1","name":"初音ミク","image":"https://x/miku.png"},{"ref":"v2","name":"重音テト","image":null}],
               "doc":{"format":3,"cast":[{"ref":"v1","artist":"a"},{"ref":"v2","artist":"b"}],"lines":[
                 {"start":0,"text":"{歌|우타}","singers":["v1"]},
                 {"start":1000,"text":"{歌|우타}","singers":["v2"],"side":"right","bg":{"text":"{（ユーロ）|(유-로)}","tr":"(유로)","singers":["v1"]}},
                 {"start":2000,"text":"together","singers":["v1","v2"]}]}}""",
        )
        val lyrics = EditedLyrics.lyrics(answer)!!
        assertEquals(listOf(Lyrics.Singer("v1", "初音ミク", "https://x/miku.png"), Lyrics.Singer("v2", "重音テト", null)), lyrics.cast)
        assertEquals(LyricsMeta(), lyrics.meta)
        assertEquals(listOf(listOf("v1"), listOf("v2"), listOf("v1", "v2")), lyrics.lines.map { it.singers })
        assertEquals(listOf(null, "right", null), lyrics.lines.map { it.side })
        val bg = lyrics.lines[1].background!!
        assertEquals("（ユーロ）", bg.text)
        assertEquals("(유-로)", bg.pieces.single().reading)
        assertEquals("(유로)", bg.translation)
        assertNull(lyrics.lines[0].background)
    }

    @Test fun songMetadataIsReadAndABadFieldDoesNotDropTheLyrics() {
        val answer = Json.parse(
            """{"number":7,"lyrics_source":"piapro","lyrics_source_url":" https://piapro.jp/t/abc ",
               "lyrics_credits":[
                 {"role":"vocal","name":"初音ミク","name_original":"はつねみく"},
                 {"role":"lyricist","name":"데코"},
                 {"name":"빠진 역할"},
                 "nope"],
               "lyrics_terms":{"modify_allowed":"yes","permission":"granted","commercial_allowed":"no"},
               "lyrics_terms_extra":" piapro 원문 ","lyrics_terms_checked_at":"2026-10-24T00:00:00.000Z",
               "doc":{"format":3,"cast":[],"lines":[{"start":1000,"text":"a"}]}}""",
        )
        val lyrics = EditedLyrics.lyrics(answer)!!
        assertEquals("a", lyrics.lines.single().text)
        assertEquals(
            LyricsMeta(
                source = "piapro",
                sourceUrl = "https://piapro.jp/t/abc",
                credits = listOf(
                    LyricsMeta.Credit("vocal", "初音ミク", "はつねみく"),
                    LyricsMeta.Credit("lyricist", "데코"),
                ),
                terms = LyricsMeta.Terms(modifyAllowed = "yes", commercialAllowed = "no", permission = "granted"),
                termsExtra = "piapro 원문",
                termsCheckedAt = "2026-10-24T00:00:00.000Z",
            ),
            lyrics.meta,
        )
        val dirty = Json.parse(
            """{"number":1,"lyrics_source":" ","lyrics_credits":{"role":"vocal"},"lyrics_terms":[],
               "doc":{"format":3,"cast":[],"lines":[{"text":"b"}]}}""",
        )
        val plain = EditedLyrics.lyrics(dirty)!!
        assertEquals("b", plain.lines.single().text)
        assertEquals(LyricsMeta(), plain.meta)
    }

    @Test fun aLinkedArtistIsReadAndAnOldCreditWithoutOneStillDecodes() {
        val answer = Json.parse(
            """{"number":1,"lyrics_credits":[
                 {"role":"vocal","name":"그때의 미쿠","artist_id":"11111111-1111-4111-8111-111111111111",
                  "artist":{"id":"11111111-1111-4111-8111-111111111111","name":"하츠네 미쿠","kind":"voice","image_path":"miku/a.png"}},
                 {"role":"lyricist","name":"데코","artist_id":"22222222-2222-4222-8222-222222222222"},
                 {"role":"composer","name":"진","artist":"nope"}],
               "doc":{"format":3,"cast":[],"lines":[{"text":"a"}]}}""",
        )
        val credits = EditedLyrics.lyrics(answer)!!.meta.credits
        assertEquals(
            LyricsMeta.Credit(
                "vocal",
                "그때의 미쿠",
                artistId = "11111111-1111-4111-8111-111111111111",
                artist = LyricsMeta.Credit.Artist("11111111-1111-4111-8111-111111111111", "하츠네 미쿠", "voice", "miku/a.png"),
            ),
            credits[0],
        )
        assertEquals(LyricsMeta.Credit("lyricist", "데코", artistId = "22222222-2222-4222-8222-222222222222"), credits[1])
        assertNull(credits[1].artist)
        assertEquals(LyricsMeta.Credit("composer", "진"), credits[2])
    }

    /** A lyrics-song stand-in: answers [code] and [body] (or can't be reached), and remembers what it was sent. */
    private class FakeServer(var code: Int, var body: String, var reachable: Boolean = true) {
        val sent = mutableListOf<Json>()
        val calls = mutableListOf<Request>()
        val http: OkHttpClient = OkHttpClient.Builder().addInterceptor { chain ->
            if (!reachable) throw IOException("offline")
            calls += chain.request()
            sent += Json.parse(Buffer().also { chain.request().body!!.writeTo(it) }.readUtf8())
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build()
    }

    private fun revision(number: Int, line: String) = """{"number":$number,"doc":{"format":3,"cast":[],"lines":[{"start":0,"text":"$line"}]}}"""
    private val query = LyricsQuery("song", "t", "a", 100.0, otherVideoId = "video")

    @Test fun theDeviceKeepsItsCopyAndAsksOnlyWhetherItChanged() = runTest {
        val server = FakeServer(200, revision(3, "first"))
        val edited = EditedLyrics(server.http, "https://s", "k", Files.createTempDirectory("edited").toFile())
        assertEquals("first", edited.find(query)?.lines?.single()?.text)
        assertEquals(listOf("song", "video"), server.sent.last()["video_ids"]?.array?.map { it.string })
        assertEquals(Json.Null, server.sent.last()["have"] ?: Json.Null)
        assertEquals(Json.Null, server.sent.last()["have_meta"])

        // Unchanged (304): the device's copy, and the server was told which revision it is.
        server.code = 304; server.body = ""
        assertEquals("first", edited.find(query)?.lines?.single()?.text)
        assertEquals(3.0, server.sent.last()["have"]?.number)
        // The saved copy has no stamp, so the next ask says so instead of pretending it matches.
        assertEquals(Json.Null, server.sent.last()["have_meta"])

        // Offline: still the device's copy.
        server.reachable = false
        assertEquals("first", edited.find(query)?.lines?.single()?.text)

        // A newer revision replaces it; a song no longer linked (404) leaves nothing behind.
        server.reachable = true; server.code = 200; server.body = revision(4, "second")
        assertEquals("second", edited.find(query)?.lines?.single()?.text)
        server.code = 404; server.body = """{"error":"no song for this video"}"""
        assertNull(edited.find(query))
        server.reachable = false
        assertThrows(IOException::class.java) { runBlocking { edited.find(query) } }
    }

    @Test fun aSavedMetaStampIsSentWithTheRevision() = runTest {
        val body = """{"number":3,"lyrics_meta_stamp":"abc","doc":{"format":3,"cast":[],"lines":[{"start":0,"text":"first"}]}}"""
        val server = FakeServer(200, body)
        val edited = EditedLyrics(server.http, "https://s", "k", Files.createTempDirectory("edited").toFile())
        assertEquals("first", edited.find(query)?.lines?.single()?.text)
        server.code = 304; server.body = ""
        assertEquals("first", edited.find(query)?.lines?.single()?.text)
        assertEquals(3.0, server.sent.last()["have"]?.number)
        assertEquals("abc", server.sent.last()["have_meta"]?.string)
    }

    @Test fun theServerKeyIsSentOnTheApikeyHeader() = runTest {
        val server = FakeServer(200, revision(1, "line"))
        EditedLyrics(server.http, "https://s", "server-key", Files.createTempDirectory("edited").toFile()).find(query)
        val headers = server.calls.single().headers
        assertEquals("server-key", headers["apikey"])
        assertNull(headers["Authorization"])
    }
    @Test fun blockedAnswerKeepsHumanExtrasAndMarksTheBlock() {
        val answer = Json.parse(
            """{"number":3,"ai":"blocked","doc":{"format":3,"cast":[],"lines":[
                {"start":0,"text":"{歌|우타}","prov":{"reading":{"src":"human","checked":true}}},
                {"start":1000,"text":"world","tr":"세계","prov":{"tr":{"src":"human","checked":true}}}]}}""",
        )
        val lyrics = EditedLyrics.lyrics(answer)!!
        assertTrue(lyrics.aiBlocked)
        assertEquals("우타", lyrics.extras!!.lines[0].pieces.single().reading)
        assertEquals("세계", lyrics.extras!!.lines[1].translation)
        assertFalse(lyrics.aiUnchecked)
        assertFalse(EditedLyrics.lyrics(Json.parse(revision(1, "normal")))!!.aiBlocked)
    }

    @Test fun backgroundAiUncheckedCountsIndependentlyAndUnknownExtrasStayOnNormalSongs() {
        fun readBackground(prov: String) = EditedLyrics.lyrics(Json.parse(
            """{"number":1,"doc":{"format":3,"cast":[],"lines":[{"start":0,"text":"a","bg":{"text":"{空|소라}","tr":"하늘","prov":$prov}}]}}""",
        ))!!
        val unchecked = readBackground("""{"reading":{"src":"ai","checked":false}}""")
        assertTrue(unchecked.aiUnchecked)
        assertEquals("소라", unchecked.lines.single().background!!.pieces.single().reading)
        assertEquals("하늘", unchecked.lines.single().background!!.translation)
        val checked = readBackground("""{"reading":{"src":"ai","checked":true}}""")
        assertFalse(checked.aiUnchecked)
        val unknown = readBackground("null")
        assertFalse(unknown.aiUnchecked)
        assertEquals("소라", unknown.lines.single().background!!.pieces.single().reading)
        assertEquals("하늘", unknown.lines.single().background!!.translation)
    }

    @Test fun oldBlockedBodyKeepsOnlyHumanExtrasPerTrackAndPreservesTiming() {
        val answer = Json.parse(
            """{"number":3,"ai":"blocked","doc":{"format":3,"cast":[{"ref":"v1","artist":"a"}],"lines":[
                {"start":0,"end":100,"text":"{外|소토}","tr":"밖","words":[[0,100]],
                 "prov":{"reading":{"src":"human"},"tr":{"src":"ai","checked":true}},
                 "bg":{"text":"{空|소라}{へ|에}","tr":"하늘로","words":[[0,40],[40,100]],"singers":["v1"],
                       "prov":{"reading":{"src":"ai"},"tr":{"src":"human"}}}},
                {"start":100,"end":200,"text":"{光|히카리}","tr":"빛","words":[[100,200]],
                 "prov":{"tr":{"src":"qq","checked":true}},
                 "bg":{"text":"{風|카제}","tr":"바람","words":[[100,200]],
                       "prov":{"reading":{"src":"human","checked":true}}}}]}}""",
        )
        val lyrics = EditedLyrics.lyrics(answer)!!
        assertTrue(lyrics.aiBlocked)
        assertFalse(lyrics.aiUnchecked)
        assertEquals(listOf("外", "光"), lyrics.lines.map { it.text })
        assertEquals(listOf(100L, 200L), lyrics.lines.map { it.endMs })
        assertEquals("소토", lyrics.extras!!.lines[0].pieces.single().reading)
        assertTrue(lyrics.extras!!.lines[1].pieces.all { it.reading.isEmpty() })
        assertTrue(lyrics.extras!!.lines.all { it.translation.isEmpty() })
        val bg = lyrics.lines[0].background!!
        assertEquals("空へ", bg.text)
        assertTrue(bg.pieces.all { it.reading.isEmpty() })
        assertEquals("하늘로", bg.translation)
        assertEquals(listOf("v1"), bg.singers)
        assertEquals(listOf(Lyrics.WordTime(0, 40), Lyrics.WordTime(40, 100)), bg.wordTimes)
        assertEquals(listOf(Lyrics.WordTime(0, 100)), lyrics.lines[0].wordTimes)
        assertEquals("카제", lyrics.lines[1].background!!.pieces.single().reading)
        assertEquals("", lyrics.lines[1].background!!.translation)
        assertEquals(listOf(Lyrics.WordTime(100, 200)), lyrics.lines[1].background!!.wordTimes)
    }

    @Test fun oldAndNewBlockedCacheBodiesHaveTheSameSafeDisplayAndRefreshByStamp() = runTest {
        val old = """{"number":3,"ai":"blocked","lyrics_meta_stamp":"{\"ai\":\"blocked\"}","doc":{"format":3,"cast":[],"lines":[{"start":0,"end":100,"text":"{外|소토}","words":[[0,100]],"prov":{"reading":{"src":"human"}},"bg":{"text":"{空|소라}{へ|에}","tr":"하늘로","words":[[0,40],[40,100]],"prov":{"reading":{"src":"ai","checked":true},"tr":{"src":"human"}}}}]}}"""
        val filtered = """{"number":3,"ai":"blocked","lyrics_meta_stamp":"{\"ai\":\"blocked\",\"ai_policy\":2}","doc":{"format":3,"cast":[],"lines":[{"start":0,"end":100,"text":"{外|소토}","words":[[0,100]],"prov":{"reading":{"src":"human"}},"bg":{"text":"{空|}{へ|}","tr":"하늘로","words":[[0,40],[40,100]],"prov":{"tr":{"src":"human"}}}}]}}"""
        val server = FakeServer(200, old)
        val dir = Files.createTempDirectory("block-policy").toFile()
        val edited = EditedLyrics(server.http, "https://s", "k", dir)
        val first = edited.find(query)!!
        assertTrue(first.lines.single().background!!.pieces.all { it.reading.isEmpty() })
        assertEquals("하늘로", first.lines.single().background!!.translation)
        server.reachable = false
        assertEquals(first, edited.find(query)) // Known block remains enforced offline.
        server.reachable = true
        server.body = filtered
        assertEquals(first, edited.find(query))
        assertEquals(3.0, server.sent.last()["have"]?.number)
        assertEquals("""{"ai":"blocked"}""", server.sent.last()["have_meta"]?.string)
        server.code = 304
        server.body = ""
        assertEquals(first, edited.find(query))
        assertEquals("""{"ai":"blocked","ai_policy":2}""", server.sent.last()["have_meta"]?.string)
        server.code = 404
        server.body = """{"error":"no song for this video","code":"lyrics_blocked","level":"full"}"""
        assertNull(edited.find(query))
        assertFalse(EditedLyrics.file(dir, query.videoId).exists())
    }

    @Test fun clearingAReadingThatSpansMultipleWordsNeverReassignsAnOldTime() {
        // One captioned unit was timed as one, but removing the reading makes two word units.
        val answer = Json.parse(
            """{"number":1,"ai":"blocked","doc":{"format":3,"cast":[],"lines":[
                {"start":0,"end":1000,"text":"{two words|투 워즈}","words":[[0,1000]],
                 "bg":{"text":"oh","words":[[500,900]]}}]}}""",
        )
        val lyrics = EditedLyrics.lyrics(answer)!!
        assertEquals("two words", lyrics.lines.single().text)
        assertEquals(0L, lyrics.lines.single().startMs)
        assertEquals(1000L, lyrics.lines.single().endMs)
        assertTrue(lyrics.extras!!.lines.single().pieces.all { it.reading.isEmpty() })
        assertEquals(emptyList<Lyrics.WordTime>(), lyrics.lines.single().wordTimes)
        assertEquals(listOf(Lyrics.WordTime(500, 900)), lyrics.lines.single().background!!.wordTimes)
    }

    @Test fun aFullRefusalSurvivesOfflineAndAnOrdinaryMissDoesNotPretendItWasLifted() = runTest {
        val dir = Files.createTempDirectory("known-block").toFile()
        val server = FakeServer(200, revision(3, "old Candy"))
        val edited = EditedLyrics(server.http, "https://s", "k", dir)
        assertEquals("old Candy", edited.find(query)!!.lines.single().text)
        server.code = 404
        server.body = """{"error":"no song for this video","code":"lyrics_blocked","level":"full"}"""
        val full = edited.lookup(query)
        assertNull(full.lyrics)
        assertTrue(full.blocked)
        assertFalse(full.mayRequestExtras)
        assertFalse(EditedLyrics.file(dir, query.videoId).exists())

        // Simulate an old file that somehow remained on disk: the refusal marker still wins.
        EditedLyrics.file(dir, query.videoId).writeText(revision(3, "old Candy"))
        server.reachable = false
        val reopened = EditedLyrics(server.http, "https://s", "k", dir)
        val offline = reopened.lookup(query)
        assertNull(offline.lyrics)
        assertTrue(offline.blocked)
        assertFalse(offline.mayRequestExtras)
        server.reachable = true
        server.body = """{"error":"no song for this video"}"""
        val unlinked = reopened.lookup(query)
        assertTrue(unlinked.blocked)
        assertTrue(unlinked.mayRequestExtras)
        assertFalse(EditedLyrics.file(dir, query.videoId).exists())

        server.code = 200
        server.body = revision(4, "allowed again")
        assertEquals("allowed again", reopened.lookup(query).lyrics!!.lines.single().text)
        assertEquals(Json.Null, server.sent.last()["have"])
        assertFalse(EditedLyrics.blockFile(dir, query.videoId).exists())
        server.reachable = false
        assertEquals("allowed again", reopened.lookup(query).lyrics!!.lines.single().text)
    }

    @Test fun aServerFailureRetainsTheLastVerifiedBlockedBody() = runTest {
        val dir = Files.createTempDirectory("cached-block").toFile()
        val server = FakeServer(200, """{"number":3,"ai":"blocked","doc":{"format":3,"cast":[],"lines":[{"start":0,"text":"{歌|우타}","prov":{"reading":{"src":"human"}}}]}}""")
        val edited = EditedLyrics(server.http, "https://s", "k", dir)
        val initial = edited.lookup(query).lyrics!!
        assertTrue(initial.aiBlocked)
        server.code = 500
        server.body = "{}"
        val retry = edited.lookup(query)
        assertEquals(initial, retry.lyrics)
        assertFalse(retry.mayRequestExtras)
    }

    @Test fun revalidationUsesDiskStampAndNeverReturnsOldCandyAfterFullBlock() = runTest {
        val dir = Files.createTempDirectory("finder-recheck").toFile()
        val old = """{"number":3,"lyrics_meta_stamp":"old","doc":{"format":3,"cast":[],"lines":[{"start":0,"text":"Candy old","tr":"old AI","prov":{"tr":{"src":"ai"}}}]}}"""
        val server = FakeServer(200, old)
        val editor = EditedLyrics(server.http, "https://s", "k", dir)
        val external = Lyrics.plain("External original", "LRCLIB")
        var externalCalls = 0
        val finder = LyricsFinder(emptyList(), { externalCalls++; external }, editor)
        val first = finder.lookup(query).lyrics!!
        assertEquals("old AI", first.extras!!.lines.single().translation)
        server.code = 304
        server.body = ""
        assertEquals(first, finder.lookup(query).lyrics)
        assertEquals(3.0, server.sent.last()["have"]?.number)
        assertEquals("old", server.sent.last()["have_meta"]?.string)
        server.code = 200
        server.body = """{"number":3,"ai":"blocked","lyrics_meta_stamp":"policy-2","doc":{"format":3,"cast":[],"lines":[{"start":0,"text":"Candy old","tr":"human translation","prov":{"tr":{"src":"human","checked":true}}}]}}"""
        val blocked = finder.lookup(query).lyrics!!
        assertTrue(blocked.aiBlocked)
        assertEquals("human translation", blocked.extras!!.lines.single().translation)
        server.reachable = false
        assertEquals(blocked, finder.lookup(query).lyrics)
        server.reachable = true
        server.code = 404
        server.body = """{"error":"no song for this video","code":"lyrics_blocked","level":"full"}"""
        assertEquals(LyricsFinder.Lookup(external.copy(aiBlocked = true)), finder.lookup(query))
        assertFalse(EditedLyrics.file(dir, query.videoId).exists())
        server.reachable = false
        assertEquals(LyricsFinder.Lookup(external.copy(aiBlocked = true)), finder.lookup(query))
        assertEquals(1, externalCalls)
    }

    @Test fun aGateway404AndInvalid200DoNotEraseAConfirmedCopy() = runTest {
        val dir = Files.createTempDirectory("invalid-recheck").toFile()
        val server = FakeServer(200, revision(3, "confirmed"))
        val editor = EditedLyrics(server.http, "https://s", "k", dir)
        val first = editor.lookup(query).lyrics!!
        server.code = 404
        server.body = """{"error":"function not found"}"""
        assertEquals(first, editor.lookup(query).lyrics)
        server.code = 200
        server.body = """{"number":4,"doc":{"format":99}}"""
        assertEquals(first, editor.lookup(query).lyrics)
        assertEquals(3.0, server.sent.last()["have"]?.number)
        server.reachable = false
        assertEquals(first, editor.lookup(query).lyrics)
    }

    @Test fun anUnlinkedMissAfterACachedAiBlockRetainsTheConfirmedBlockOffline() = runTest {
        val dir = Files.createTempDirectory("blocked-before-unlink").toFile()
        val server = FakeServer(200, """{"number":3,"ai":"blocked","doc":{"format":3,"cast":[],"lines":[{"start":0,"text":"{歌|우타}","prov":{"reading":{"src":"human"}}}]}}""")
        val edited = EditedLyrics(server.http, "https://s", "k", dir)
        assertTrue(edited.lookup(query).lyrics!!.aiBlocked)
        assertFalse(EditedLyrics.blockFile(dir, query.videoId).exists())
        server.code = 404
        server.body = """{"error":"no song for this video"}"""
        val miss = edited.lookup(query)
        assertTrue(miss.blocked)
        assertTrue(miss.mayRequestExtras)
        assertFalse(EditedLyrics.file(dir, query.videoId).exists())
        server.reachable = false
        val offline = EditedLyrics(server.http, "https://s", "k", dir).lookup(query)
        assertTrue(offline.blocked)
        assertFalse(offline.mayRequestExtras)
    }
    @Test fun registeredSingerVoiceAndSongArtistsRetainTheirSeparateIdentities() {
        val singerId = "11111111-1111-4111-8111-111111111111"
        val voiceId = "22222222-2222-4222-8222-222222222222"
        val channel = "UC" + "a".repeat(22)
        val answer = Json.parse(
            """{"number":2,"singers":[
                 {"ref":"v1","name":"キャラ","image":"https://x/a.png","voice":"声優","artist_id":"$singerId","name_ko":"캐릭터","logo":"https://x/logo.svg","kind":"character","role":"singer",
                  "voice_artist":{"id":"$voiceId","name":"声優","name_ko":"성우","kind":"person","role":"voice_actor","ytm_artist_id":"$channel","image":null,"logo":null}}],
                "artists":[{"id":"$voiceId","name":"声優","name_ko":"성우","kind":"person","role":"voice_actor","ytm_artist_id":"$channel","image":null,"logo":null},
                           {"id":"$singerId","name":"キャラ","kind":"character","role":"singer","image":"https://x/a.png","logo":"https://x/logo.svg"}],
                "lyrics_credits":[{"role":"vocal","name":"voice","artist_id":"$voiceId","artist":{"id":"$voiceId","name":"声優","kind":"person","role":"voice_actor","name_ko":"성우","ytm_artist_id":"$channel","logo":"https://x/voice.svg"}}],
                "doc":{"format":3,"cast":[{"ref":"v1","artist":"$singerId","voice":"$voiceId"}],"lines":[{"text":"a","singers":["v1"]}]}}""",
        )
        val lyrics = EditedLyrics.lyrics(answer)!!
        val singer = lyrics.cast.single()
        val voice = Lyrics.Artist(voiceId, "声優", nameKo = "성우", kind = "person", role = "voice_actor", ytmArtistId = channel)
        assertEquals("v1", singer.ref)
        assertEquals(singerId, singer.artistId)
        assertEquals("캐릭터", singer.nameKo)
        assertEquals("https://x/logo.svg", singer.logo)
        assertEquals("character", singer.kind)
        assertEquals("singer", singer.role)
        assertNull(singer.ytmArtistId)
        assertEquals(voice, singer.voiceArtist)
        assertEquals("キャラ(CV.声優)", singer.label)
        assertEquals(listOf(voiceId, singerId), lyrics.meta.artists.map { it.id })
        assertEquals(voice, lyrics.meta.artists.first())
        assertNull(lyrics.meta.artists.last().ytmArtistId)
        val credit = lyrics.meta.credits.single().artist!!
        assertEquals("voice_actor", credit.role)
        assertEquals("성우", credit.nameKo)
        assertEquals(channel, credit.ytmArtistId)
        assertEquals("https://x/voice.svg", credit.logo)
        assertEquals(listOf("v1"), lyrics.lines.single().singers)
    }

    @Test fun absentAndMalformedArtistMetadataDoesNotInventNavigationOrLoseLyrics() {
        val id = "11111111-1111-4111-8111-111111111111"
        val old = EditedLyrics.lyrics(Json.parse(
            """{"number":1,"singers":[{"ref":"v1","name":"original","name_ko":"한국어","logo":"https://x/logo.svg","voice":"voice"}],
                "artists":[{"id":"$id","name":"artist","image":null,"logo":null}],
                "doc":{"format":3,"cast":[{"ref":"v1","artist":"$id"}],"lines":[{"text":"a","singers":["v1"]}]}}""",
        ))!!
        assertEquals("한국어", old.cast.single().nameKo)
        assertEquals("https://x/logo.svg", old.cast.single().logo)
        assertEquals("original(CV.voice)", old.cast.single().label)
        assertNull(old.cast.single().artistId)
        assertEquals(Lyrics.Artist(id, "artist"), old.meta.artists.single())

        val malformed = EditedLyrics.lyrics(Json.parse(
            """{"number":1,"singers":[{"ref":"v1","name":"original","artist_id":"v1","ytm_artist_id":"invalid","role":"unknown","voice_artist":{"id":"$id"}}],
                "artists":[null,{"id":"bad","name":"bad"},{"id":"$id","name":" "},{"id":"$id","name":"real","ytm_artist_id":12}],
                "doc":{"format":3,"lines":[{"text":"a","singers":["v1"]}]}}""",
        ))!!
        assertEquals("a", malformed.lines.single().text)
        assertNull(malformed.cast.single().artistId)
        assertNull(malformed.cast.single().ytmArtistId)
        assertNull(malformed.cast.single().voiceArtist)
        assertNull(malformed.cast.single().role)
        assertEquals(Lyrics.Artist(id, "real"), malformed.meta.artists.single())
    }

    @Test fun newArtistMetadataReplacesTheCachedCopyAtTheSameRevision() = runTest {
        val id = "11111111-1111-4111-8111-111111111111"
        val channel = "UC" + "b".repeat(22)
        fun body(stamp: String, fields: String) =
            """{"number":3,"lyrics_meta_stamp":"$stamp","singers":[{"ref":"v1","name":"singer"$fields}],
                "doc":{"format":3,"cast":[{"ref":"v1","artist":"$id"}],"lines":[{"text":"a","singers":["v1"]}]}}"""
        val dir = Files.createTempDirectory("artist-meta").toFile()
        val server = FakeServer(200, body("old", ""))
        val edited = EditedLyrics(server.http, "https://s", "k", dir)
        assertNull(edited.find(query)!!.cast.single().artistId)
        server.body = body("new", ",\"artist_id\":\"$id\",\"ytm_artist_id\":\"$channel\",\"name_ko\":\"가수\"")
        val refreshed = edited.find(query)!!
        assertEquals(3.0, server.sent.last()["have"]?.number)
        assertEquals("old", server.sent.last()["have_meta"]?.string)
        assertEquals(id, refreshed.cast.single().artistId)
        assertEquals(channel, refreshed.cast.single().ytmArtistId)
        assertEquals("가수", refreshed.cast.single().nameKo)
        server.code = 304
        server.body = ""
        assertEquals(refreshed, edited.find(query))
        assertEquals("new", server.sent.last()["have_meta"]?.string)
        server.code = 200
        server.body = body("removed", ",\"artist_id\":\"$id\"")
        assertNull(edited.find(query)!!.cast.single().ytmArtistId)
    }

    @Test fun videoTimingMetadataReadsMainAndOrderedCutsWithoutChangingSongLyrics() {
        val answer = Json.parse(
            """{"number":3,"main_video_id":"mainvideo01","video_timing":{
                 "othervideo1":[{"song_from_ms":2000,"song_to_ms":8000,"video_at_ms":1000},
                                {"song_from_ms":10000,"song_to_ms":11000,"video_at_ms":9000}]},
                "doc":{"format":3,"cast":[],"lines":[{"start":2000,"end":3000,"text":"{歌|우타}","words":[[2000,3000]],
                 "bg":{"text":"{空|소라}","words":[[2200,2600]],"tr":"하늘"},"tr":"노래"}]}}""",
        )
        val lyrics = EditedLyrics.lyrics(answer)!!
        val timing = lyrics.meta.videoTiming!!
        assertEquals("mainvideo01", timing.mainVideoId)
        assertEquals(listOf(LyricsMeta.VideoCut(2000, 8000, 1000), LyricsMeta.VideoCut(10000, 11000, 9000)),
            timing.cuts.getValue("othervideo1"))
        assertEquals(2000L, lyrics.lines.single().startMs)
        assertEquals(3000L, lyrics.lines.single().endMs)
        assertEquals(listOf(Lyrics.WordTime(2000, 3000)), lyrics.lines.single().wordTimes)
        assertEquals(listOf(Lyrics.WordTime(2200, 2600)), lyrics.lines.single().background!!.wordTimes)
        assertEquals("노래", lyrics.extras!!.lines.single().translation)
        assertEquals("하늘", lyrics.lines.single().background!!.translation)
    }

    @Test fun oldVideoTimingMetadataAndExplicitEmptyMapsRemainDistinct() {
        fun read(fields: String) = EditedLyrics.lyrics(Json.parse(
            """{"number":3$fields,"doc":{"format":3,"lines":[{"text":"a"}]}}""",
        ))!!
        assertNull(read("").meta.videoTiming)
        assertEquals(LyricsMeta.VideoTiming("mainvideo01", emptyMap()),
            read(",\"main_video_id\":\"mainvideo01\",\"video_timing\":{}").meta.videoTiming)
        assertEquals(LyricsMeta.VideoTiming(null, emptyMap()),
            read(",\"main_video_id\":null,\"video_timing\":{}").meta.videoTiming)
    }

    @Test fun invalidVideoCutsNeverBecomeGuessedOffsetsAndDoNotDropOtherVideos() {
        val cut = """{"song_from_ms":1,"song_to_ms":100,"video_at_ms":20}"""
        for (bad in listOf("null", "{}", "[]",
            """[{"song_from_ms":-1,"song_to_ms":100,"video_at_ms":20}]""",
            """[{"song_from_ms":0,"song_to_ms":0,"video_at_ms":20}]""",
            """[{"song_from_ms":0,"song_to_ms":100,"video_at_ms":0.5}]""",
            """[{"song_from_ms":0,"song_to_ms":2147483648,"video_at_ms":0}]""",
            """[{"song_from_ms":0,"song_to_ms":100,"video_at_ms":"20"}]""",
            """[$cut,$cut]""",
            """[$cut,{"song_from_ms":200,"song_to_ms":300,"video_at_ms":0}]""",
            """[$cut,{}]""")) {
            val lyrics = EditedLyrics.lyrics(Json.parse(
                """{"number":3,"main_video_id":"mainvideo01","video_timing":{
                    "othervideo1":$bad,"othervideo2":[$cut],"bad-id":[$cut],"mainvideo01":[$cut]},
                    "doc":{"format":3,"lines":[{"text":"a"}]}}""",
            ))!!
            assertEquals("a", lyrics.lines.single().text)
            val timing = lyrics.meta.videoTiming!!
            assertEquals(setOf("othervideo2"), timing.cuts.keys)
            assertNull(timing.songTimeAt("othervideo1", 20))
            assertEquals(1L, timing.songTimeAt("othervideo2", 20))
            assertEquals(20L, timing.songTimeAt("mainvideo01", 20))
        }
    }

    @Test fun changingVideoTimingAtTheSameRevisionUpdatesTheStoredResponse() = runTest {
        fun body(stamp: String, timing: String) =
            """{"number":3,"lyrics_meta_stamp":"$stamp","main_video_id":"mainvideo01",
                "video_timing":$timing,"doc":{"format":3,"lines":[{"start":0,"text":"a"}]}}"""
        fun cuts(at: Int) = """{"othervideo1":[{"song_from_ms":0,"song_to_ms":1000,"video_at_ms":$at}]}"""
        val server = FakeServer(200, body("old", cuts(5000)))
        val edited = EditedLyrics(server.http, "https://s", "k", Files.createTempDirectory("video-timing").toFile())
        assertEquals(0L, edited.find(query)!!.meta.videoTiming!!.songTimeAt("othervideo1", 5000))
        server.body = body("new", cuts(7000))
        val changed = edited.find(query)!!
        assertEquals(3.0, server.sent.last()["have"]?.number)
        assertEquals("old", server.sent.last()["have_meta"]?.string)
        assertNull(changed.meta.videoTiming!!.songTimeAt("othervideo1", 5000))
        assertEquals(0L, changed.meta.videoTiming!!.songTimeAt("othervideo1", 7000))
        server.code = 304
        server.body = ""
        assertEquals(changed, edited.find(query))
        assertEquals("new", server.sent.last()["have_meta"]?.string)
        server.code = 200
        server.body = body("removed", "{}")
        assertTrue(edited.find(query)!!.meta.videoTiming!!.cuts.isEmpty())
    }

}
