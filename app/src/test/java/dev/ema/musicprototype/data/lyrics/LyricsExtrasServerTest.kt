package dev.ema.musicprototype.data.lyrics

import dev.ema.musicprototype.data.innertube.Json
import dev.ema.musicprototype.domain.Lyrics
import dev.ema.musicprototype.domain.LyricsQuery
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
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class LyricsExtrasServerTest {
    private val lyrics = Lyrics(listOf(Lyrics.Line("外出た", 0), Lyrics.Line("", 1000), Lyrics.Line("I love", 7000)), synced = true, source = Lrclib.SOURCE)
    private val query = LyricsQuery("song", "t", "a", 100.0, otherVideoId = "video")

    /** What lyric-extras answers for [lyrics]: revision 2, lyrics from LRCLIB, readings and translation by the AI. */
    private val answer = """{"number":2,"singers":[],"doc":{"format":3,"cast":[],"lines":[
        {"start":0,"end":1000,"text":"{外|소토}{出た|데타}","tr":"밖에 나온","prov":{"text":{"src":"lrclib"},"time":{"src":"lrclib"},"reading":{"src":"ai","checked":false},"tr":{"src":"ai","checked":false}}},
        {"text":""},
        {"start":7000,"text":"I love","tr":"사랑해","prov":{"text":{"src":"lrclib"},"time":{"src":"lrclib"},"tr":{"src":"ai","checked":false}}}]}}"""

    /** A server that answers [code] and [body], and remembers what it was sent. */
    private class FakeServer(var code: Int, var body: String) {
        val sent = mutableListOf<Json>()
        val calls = mutableListOf<Request>()
        val http: OkHttpClient = OkHttpClient.Builder().addInterceptor { chain ->
            calls += chain.request()
            sent += Json.parse(Buffer().also { chain.request().body!!.writeTo(it) }.readUtf8())
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build()
    }

    private val dir: File = Files.createTempDirectory("edited").toFile()

    @Test fun theSongVideoTheSourceAndTheTimesAreSent() = runTest {
        val server = FakeServer(200, answer)
        LyricsExtrasServer(server.http, "https://s", "k", dir).make(lyrics, query)
        val sent = server.sent.single()
        assertEquals("song", sent["video_id"]?.string)
        assertEquals("lrclib", sent["source"]?.string)
        assertEquals(listOf("外出た", "", "I love"), sent["lines"]?.array?.map { it["text"]?.string })
        assertEquals(listOf(0.0, 1000.0, 7000.0), sent["lines"]?.array?.map { it["start"]?.number })
    }

    @Test fun theServerKeyIsSentOnTheApikeyHeader() = runTest {
        val server = FakeServer(200, answer)
        val alone = Files.createTempDirectory("edited-key").toFile()
        LyricsExtrasServer(server.http, "https://s", "server-key", alone).make(lyrics, query)
        val headers = server.calls.single().headers
        assertEquals("server-key", headers["apikey"])
        assertNull(headers["Authorization"])
    }

    @Test fun theMadeSongIsShownAndKeptWhereEditedLyricsLooksFirst() = runTest {
        val made = LyricsExtrasServer(FakeServer(200, answer).http, "https://s", "k", dir).make(lyrics, query)!!
        assertEquals("소토", made.extras!!.lines[0].pieces[0].reading)
        assertEquals(Lrclib.SOURCE, made.source)
        assertTrue(made.aiUnchecked)

        // Offline next time: lyrics-song can't be reached, and the kept copy is used.
        val offline = OkHttpClient.Builder().addInterceptor { throw java.io.IOException("offline") }.build()
        val again = EditedLyrics(offline, "https://s", "k", dir).find(query)
        assertEquals("사랑해", again?.extras?.lines?.last()?.translation)
    }

    @Test fun nothingWhenTheServerCant() = runTest {
        assertNull(LyricsExtrasServer(FakeServer(429, """{"error":"daily limit reached"}""").http, "https://s", "k", dir).make(lyrics, query))
        assertFalse(EditedLyrics.file(dir, "song").exists())
    }

    @Test fun koreanLyricsAndOtherSourcesAskNothing() = runTest {
        val server = FakeServer(200, answer)
        val extras = LyricsExtrasServer(server.http, "https://s", "k", dir)
        assertNull(extras.make(Lyrics.plain("오늘도 바람이 불어", Lrclib.SOURCE), query))
        assertNull(extras.make(lyrics.copy(source = EditedLyrics.SOURCE), query))
        assertTrue(server.sent.isEmpty())
    }

    @Test fun japaneseAndEnglishLyricsAreSentButNotKoreanOrChinese() {
        assertTrue(LyricsExtrasServer.needsExtras(lyrics))
        assertTrue(LyricsExtrasServer.needsExtras(Lyrics.plain("Is this the real life?\nIs this just fantasy?", "x")))
        // A Korean song with an English hook is still a Korean song.
        assertFalse(LyricsExtrasServer.needsExtras(Lyrics.plain("Hello\n강풍 올백 머리가 날려\n오늘도 바람이 불어", "x")))
        assertFalse(LyricsExtrasServer.needsExtras(Lyrics.plain("天青色等烟雨\n而我在等你", "x")))
    }
    @Test fun aKnownAiBlockKeepsExternalLyricsAndDoesNotRetryGenerationOrCacheAnError() = runTest {
        for (level in listOf("ai_off", "full")) {
            val server = FakeServer(403, """{"error":"ai is blocked for this artist","code":"ai_blocked","level":"$level"}""")
            val extras = LyricsExtrasServer(server.http, "https://s", "k", dir)
            val blocked = extras.make(lyrics, query)!!
            assertTrue(blocked.aiBlocked)
            assertEquals(lyrics, blocked.copy(aiBlocked = false))
            assertFalse(extras.wanted(blocked))
            assertNull(extras.make(blocked, query))
            assertEquals(1, server.calls.size)
            assertFalse(EditedLyrics.file(dir, query.videoId).exists())
        }
    }

    @Test fun anUnrelated403IsNotAnArtistBlock() = runTest {
        val server = FakeServer(403, """{"error":"forbidden","code":"forbidden"}""")
        assertNull(LyricsExtrasServer(server.http, "https://s", "k", dir).make(lyrics, query))
        assertFalse(EditedLyrics.file(dir, query.videoId).exists())
    }

    @Test fun fullBlockDropsAStaleCandyCopyWithoutRemovingExternalLyrics() = runTest {
        val cached = EditedLyrics.file(dir, query.videoId)
        cached.writeText(answer)
        val server = FakeServer(403, """{"code":"ai_blocked","level":"full"}""")
        val result = LyricsExtrasServer(server.http, "https://s", "k", dir).make(lyrics, query)!!
        assertEquals(lyrics.lines, result.lines)
        assertTrue(result.aiBlocked)
        assertFalse(cached.exists())
    }

    @Test fun knownUnlinkedRefusalIsRetainedOfflineAndMayBeRecheckedOnline() = runTest {
        val server = FakeServer(403, """{"code":"ai_blocked","level":"ai_off"}""")
        val extras = LyricsExtrasServer(server.http, "https://s", "k", dir)
        val blocked = extras.make(lyrics, query)!!
        assertTrue(blocked.aiBlocked)
        val offline = OkHttpClient.Builder().addInterceptor { throw java.io.IOException("offline") }.build()
        val lookup = EditedLyrics(offline, "https://s", "k", dir).lookup(query)
        assertTrue(lookup.blocked)
        assertFalse(lookup.mayRequestExtras)
        assertNull(extras.make(blocked, query))
        assertEquals(1, server.calls.size)

        // The view may pass recheckBlocked only after lyrics-song confirmed an online ordinary miss.
        server.code = 200
        server.body = answer
        val made = extras.make(blocked, query, recheckBlocked = true)!!
        assertFalse(made.aiBlocked)
        assertFalse(EditedLyrics.blockFile(dir, query.videoId).exists())
        assertEquals(made, EditedLyrics(offline, "https://s", "k", dir).lookup(query).lyrics)
    }
}
