package dev.ema.musicprototype.data.playback

import dev.ema.musicprototype.data.innertube.Json
import dev.ema.musicprototype.domain.CatalogException
import dev.ema.musicprototype.domain.PlaybackException
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.net.URLEncoder

/** `/player` shapes as HANDOFF B2 recorded them (WEB_REMIX, Premium cookie): ciphered adaptive audio with `n`. */
class PlaybackResolverTest {
    private val script = PlayerScript("c271e571", 20740, File("unused"))
    private val media = "https://rr1---sn-test.googlevideo.com/videoplayback?expire=1760000000&itag=141&n=CHALLENGE&mime=audio%2Fmp4"

    private fun cipher(url: String = media) =
        "s=SCRAMBLED&sp=sig&url=" + URLEncoder.encode(url, "UTF-8")

    private fun response(status: String = "OK", vararg formats: Json) = Json.obj(
        "playabilityStatus" to Json.obj("status" to Json.of(status)),
        "streamingData" to Json.obj("adaptiveFormats" to Json.Arr(formats.toList())),
    )

    private fun format(itag: Int, cipher: String? = null, url: String? = null) = Json.Obj(
        linkedMapOf<String, Json>("itag" to Json.Num(itag.toDouble())).apply {
            cipher?.let { put("signatureCipher", Json.of(it)) }
            url?.let { put("url", Json.of(it)) }
        },
    )

    private val solver = object : SignatureSolver {
        var calls = 0
        override suspend fun solve(script: PlayerScript, n: List<String>, signature: List<String>): SignatureSolver.Solved {
            calls++
            return SignatureSolver.Solved(n.associateWith { "solved-n" }, signature.associateWith { "solved-sig" })
        }
    }

    @Test fun picksTheBestAacFormat() {
        val chosen = PlaybackResolver.audioFormat(response("OK", format(251), format(140), format(141)))
        assertEquals(141.0, chosen["itag"]?.number)
        assertEquals(140.0, PlaybackResolver.audioFormat(response("OK", format(251), format(140)))["itag"]?.number)
    }

    @Test fun theListenersQualityChoosesTheFormat() = runTest {
        var itags = PlaybackResolver.HIGH_QUALITY_ITAGS
        val resolver = PlaybackResolver(
            { _, _ -> response("OK", format(140, url = media.replace("itag=141", "itag=140")), format(141, url = media)) },
            { script }, solver, probe = { 206 }, audioItags = { itags },
        )
        assertTrue(resolver.stream("x").format.startsWith("itag 141"))
        itags = PlaybackResolver.NORMAL_QUALITY_ITAGS
        assertTrue(resolver.stream("x").format.startsWith("itag 140"))
    }

    @Test fun anUnplayableResponseSaysWhy() {
        try {
            PlaybackResolver.audioFormat(response("LOGIN_REQUIRED"))
            fail()
        } catch (e: PlaybackException.Unplayable) {
            assertEquals("LOGIN_REQUIRED", e.status)
        }
        try {
            PlaybackResolver.audioFormat(response("OK", format(251)))
            fail()
        } catch (_: PlaybackException.NoAudioFormat) {
        }
    }

    @Test fun solvesBothChallengesInOneCallAndAppliesThem() = runTest {
        var requested: Map<String, Json>? = null
        val resolver = PlaybackResolver(
            client = { endpoint, body -> assertEquals("player", endpoint); requested = body; response("OK", format(141, cipher = cipher())) },
            scripts = { script }, solver = solver, probe = { 206 },
        )
        val stream = resolver.stream("NnRjwEhFU70")
        val url = stream.url.toHttpUrl()
        assertEquals("solved-n", url.queryParameter("n"))
        assertEquals("solved-sig", url.queryParameter("sig"))
        assertEquals("audio/mp4", url.queryParameter("mime"))
        assertEquals(1_760_000_000_000L, stream.expiresAtMillis)
        assertTrue(stream.format, stream.format.startsWith("itag 141"))
        assertEquals(listOf("script", "player", "solve"), stream.timings.keys.toList())
        assertEquals(1, solver.calls)
        assertEquals(20740.0, requested?.get("playbackContext")?.at("contentPlaybackContext.signatureTimestamp")?.number)
        assertEquals("NnRjwEhFU70", requested?.get("videoId")?.string)
    }

    private fun videoFormat(itag: Int, height: Int, mime: String, ranges: Boolean = true) = Json.Obj(
        linkedMapOf<String, Json>(
            "itag" to Json.Num(itag.toDouble()), "mimeType" to Json.of(mime), "bitrate" to Json.Num(height * 1000.0),
            "width" to Json.Num(height * 16 / 9.0), "height" to Json.Num(height.toDouble()), "fps" to Json.Num(30.0),
            "signatureCipher" to Json.of(cipher(media.replace("itag=141", "itag=$itag"))),
        ).apply {
            if (ranges) {
                put("initRange", Json.obj("start" to Json.of("0"), "end" to Json.of("740")))
                put("indexRange", Json.obj("start" to Json.of("741"), "end" to Json.of("1500")))
            }
        },
    )

    @Test fun aVideoOffersEverySegmentedQualityWithItsSoundFromOneSolve() = runTest {
        var probes = 0
        val resolver = PlaybackResolver(
            client = { _, _ ->
                response(
                    "OK", format(141, cipher = cipher()),
                    videoFormat(137, 1080, "video/mp4; codecs=\"avc1.640028\""),
                    videoFormat(248, 1080, "video/webm; codecs=\"vp9\""),
                    videoFormat(136, 720, "video/mp4; codecs=\"avc1.4d401f\""),
                    videoFormat(400, 1440, "video/mp4; codecs=\"av01.0.12M.08\"", ranges = false),
                )
            },
            scripts = { script }, solver = solver, probe = { probes++; 206 },
        )
        val video = resolver.video("BzYnNdJhZQw")
        assertEquals(listOf(137, 248, 136), video.video.map { it.itag })
        assertEquals(141, video.audio.itag)
        assertEquals(1, solver.calls)
        // The sound and the best picture are checked.
        assertEquals(2, probes)
        val best = video.video.first()
        assertEquals(0L..740L, best.initRange)
        assertEquals(741L..1500L, best.indexRange)
        assertEquals("solved-sig", best.url.toHttpUrl().queryParameter("sig"))
        assertEquals("137", best.url.toHttpUrl().queryParameter("itag"))
    }

    @Test fun aVideoWithoutSegmentedPicturesSaysSo() = runTest {
        val resolver = PlaybackResolver({ _, _ -> response("OK", format(141, cipher = cipher())) }, { script }, solver, probe = { 206 })
        try {
            resolver.video("x"); fail()
        } catch (_: PlaybackException.NoVideoFormat) {
        }
    }

    @Test fun aDirectUrlNeedsOnlyItsN() {
        val challenge = PlaybackResolver.challenge(format(141, url = media))
        assertEquals("CHALLENGE", challenge.n)
        assertNull(challenge.signature)
    }

    @Test fun audioStartsWithoutASeparateRangeProbe() = runTest {
        var probes = 0
        val resolver = PlaybackResolver({ _, _ -> response("OK", format(141, cipher = cipher())) }, { script }, solver, probe = { probes++; 403 })
        val stream = resolver.stream("x")
        assertEquals(0, probes)
        assertTrue("probe" !in stream.timings)
    }

    @Test fun videoKeepsCheckingItsSolvedStreamUrls() = runTest {
        val resolver = PlaybackResolver(
            { _, _ -> response("OK", format(141, cipher = cipher()), videoFormat(136, 720, "video/mp4")) },
            { script }, solver, probe = { 403 },
        )
        try {
            resolver.video("x"); fail()
        } catch (e: PlaybackException.Http) {
            assertEquals(403, e.status)
        }
    }

    @Test fun aSignedOutSessionIsAPlaybackFailure() = runTest {
        val resolver = PlaybackResolver({ _, _ -> throw CatalogException.SignedOut() }, { script }, solver, probe = { 206 })
        try {
            resolver.stream("x"); fail()
        } catch (e: PlaybackException) {
            assertTrue(e is PlaybackException.SignedOut)
        }
    }
}
