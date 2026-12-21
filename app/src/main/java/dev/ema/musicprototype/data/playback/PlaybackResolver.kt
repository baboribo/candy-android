package dev.ema.musicprototype.data.playback

import android.util.Log
import dev.ema.musicprototype.data.innertube.InnerTubeTransport
import dev.ema.musicprototype.data.innertube.Json
import dev.ema.musicprototype.domain.AudioStream
import dev.ema.musicprototype.domain.AudioStreams
import dev.ema.musicprototype.domain.CatalogException
import dev.ema.musicprototype.domain.PlaybackException
import dev.ema.musicprototype.domain.StreamFormat
import dev.ema.musicprototype.domain.VideoStream
import dev.ema.musicprototype.domain.VideoStreams
import kotlinx.coroutines.CancellationException
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.IOException

/**
 * Direct format resolver: video id → a playable audio URL for the signed-in session, as the
 * iOS app does it (spike B2–B3, P2): WEB_REMIX `/player` with the current player's signature
 * timestamp → an AAC adaptive format → its `n` and signature solved by the web player's own
 * code → direct Range streaming (video URLs keep the 2-byte probe). No PO token, SABR or attestation was needed for a Premium session.
 *
 * Nothing here logs or keeps URLs, signatures, n values or cookies.
 */
class PlaybackResolver(
    private val client: InnerTubeTransport,
    private val scripts: PlayerScripts,
    private val solver: SignatureSolver,
    /** HTTP status of a 2-byte range request for video; audio validates when bytes are read. */
    private val probe: suspend (String) -> Int,
    /** Audio formats in order of preference (the listener's 음질), read at each resolve. */
    private val audioItags: () -> List<Int> = { HIGH_QUALITY_ITAGS },
) : AudioStreams, VideoStreams {

    override suspend fun stream(trackId: String): AudioStream {
        val timings = linkedMapOf<String, Long>()
        val (script, response) = fetch(trackId, timings)
        val format = audioFormat(response, audioItags())
        val solved = solve(script, listOf(format), timings)
        val url = solved.urls.single()
        val itag = format["itag"]?.number?.toInt()
        Log.i(TAG, "resolved itag $itag in ${timings.values.sum()} ms")
        val expire = url.queryParameter("expire")?.toLongOrNull()?.times(1000)
        val described = listOfNotNull("itag $itag", format["mimeType"]?.string, solved.path.ifEmpty { null }?.let { "solver $it" })
        return AudioStream(url.toString(), expire, described.joinToString(" · "), timings)
    }

    /** Every picture quality the video offers in segments, with the AAC sound, all solved in one solver call. */
    override suspend fun video(trackId: String): VideoStream {
        val timings = linkedMapOf<String, Long>()
        val (script, response) = fetch(trackId, timings)
        val audio = audioFormat(response, audioItags())
        val videos = videoFormats(response)
        if (videos.isEmpty()) throw PlaybackException.NoVideoFormat()
        val urls = solve(script, listOf(audio) + videos, timings).urls
        // The sound and the best picture stand for the rest: they all come from the same solve.
        check(urls[0], timings)
        check(urls[1 + videos.indices.maxBy { videos[it]["height"]?.number ?: 0.0 }], timings)
        val duration = response.at("videoDetails.lengthSeconds")?.string?.toDoubleOrNull()
            ?: audio["approxDurationMs"]?.string?.toDoubleOrNull()?.div(1000) ?: 0.0
        Log.i(TAG, "resolved ${videos.size} video formats in ${timings.values.sum()} ms")
        return VideoStream(
            video = videos.zip(urls.drop(1)) { format, url -> streamFormat(format, url) },
            audio = streamFormat(audio, urls[0]),
            durationSeconds = duration,
            timings = timings,
        )
    }

    /** The current player script and the track's `/player` response. */
    private suspend fun fetch(trackId: String, timings: MutableMap<String, Long>): Pair<PlayerScript, Json> {
        val script = timed("script", timings) { scripts.current() }
        val response = try {
            timed("player", timings) { client.post("player", playerRequest(trackId, script.signatureTimestamp)) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: CatalogException.SignedOut) {
            throw PlaybackException.SignedOut()
        } catch (e: CatalogException.Offline) {
            throw PlaybackException.Offline()
        } catch (e: CatalogException.Http) {
            throw PlaybackException.Http(e.status)
        } catch (e: CatalogException) {
            throw PlaybackException.UnexpectedResponse("player")
        }
        return script to response
    }

    private class Solved(val urls: List<HttpUrl>, val path: String)

    /** The playable URLs of [formats], in order: every challenge goes to the solver in one call. */
    private suspend fun solve(script: PlayerScript, formats: List<Json>, timings: MutableMap<String, Long>): Solved {
        val challenges = formats.map(::challenge)
        val solved = timed("solve", timings) {
            solver.solve(script, challenges.mapNotNull { it.n }.distinct(), challenges.mapNotNull { it.signature }.distinct())
        }
        return Solved(challenges.map { it.apply(solved) }, solved.path)
    }

    /** A wrong transform (a player the solver no longer understands) shows up as 403 here. */
    private suspend fun check(url: HttpUrl, timings: MutableMap<String, Long>) {
        val status = try {
            timed("probe", timings) { probe(url.toString()) }
        } catch (e: IOException) {
            throw PlaybackException.Offline()
        }
        if (status != 200 && status != 206) throw PlaybackException.Http(status)
    }

    /** Runs [step] and adds its milliseconds to [timings] under [name] (summed when a step repeats). */
    private inline fun <T> timed(name: String, timings: MutableMap<String, Long>, step: () -> T): T {
        val started = System.nanoTime()
        try {
            return step()
        } finally {
            timings[name] = (timings[name] ?: 0) + (System.nanoTime() - started) / 1_000_000
        }
    }

    /** An adaptive format URL and what must be solved before it plays. */
    class Challenge(private val url: HttpUrl, val n: String?, val signature: String?, private val signatureParam: String) {
        fun apply(solved: SignatureSolver.Solved): HttpUrl {
            val builder = url.newBuilder()
            if (n != null) builder.setQueryParameter("n", solved.n[n] ?: throw PlaybackException.SolverFailed("n unsolved"))
            if (signature != null) {
                builder.addQueryParameter(signatureParam, solved.signature[signature] ?: throw PlaybackException.SolverFailed("sig unsolved"))
            }
            return builder.build()
        }
    }

    companion object {
        private const val TAG = "Playback"

        /** AAC in fragmented MP4: 141 (256 kbps, Premium) first, 140 (128 kbps) if it's missing. */
        val HIGH_QUALITY_ITAGS = listOf(141, 140)
        /** 128 kbps first, to use less data. */
        val NORMAL_QUALITY_ITAGS = listOf(140, 141)

        fun playerRequest(videoId: String, signatureTimestamp: Int): Map<String, Json> = mapOf(
            "videoId" to Json.of(videoId),
            "contentCheckOk" to Json.of(true),
            "racyCheckOk" to Json.of(true),
            "playbackContext" to Json.obj(
                "contentPlaybackContext" to Json.obj(
                    "signatureTimestamp" to Json.Num(signatureTimestamp.toDouble()),
                    "html5Preference" to Json.of("HTML5_PREF_WANTS"),
                ),
            ),
        )

        /** The preferred audio format of a playable `/player` response. */
        fun audioFormat(response: Json, itags: List<Int> = HIGH_QUALITY_ITAGS): Json {
            val status = response.at("playabilityStatus.status")?.string
            if (status != "OK") throw PlaybackException.Unplayable(status ?: "-")
            val formats = response.at("streamingData.adaptiveFormats")?.array.orEmpty()
            return itags.firstNotNullOfOrNull { itag -> formats.firstOrNull { it["itag"]?.number?.toInt() == itag } }
                ?: throw PlaybackException.NoAudioFormat()
        }

        /**
         * Picture-only formats that can be played in segments: they say where their header and segment
         * table are (`initRange`, `indexRange`). Live-style formats without them are left out.
         */
        fun videoFormats(response: Json): List<Json> = response.at("streamingData.adaptiveFormats")?.array.orEmpty().filter {
            it["mimeType"]?.string?.startsWith("video/") == true && it["initRange"] != null && it["indexRange"] != null
        }

        fun streamFormat(format: Json, url: HttpUrl) = StreamFormat(
            url = url.toString(),
            itag = format["itag"]?.number?.toInt() ?: 0,
            mimeType = format["mimeType"]?.string.orEmpty(),
            bitrate = format["bitrate"]?.number?.toInt() ?: 0,
            width = format["width"]?.number?.toInt(),
            height = format["height"]?.number?.toInt(),
            fps = format["fps"]?.number?.toInt(),
            initRange = range(format["initRange"]),
            indexRange = range(format["indexRange"]),
        )

        /** `{"start": "0", "end": "740"}` (numbers as strings), inclusive. */
        private fun range(json: Json?): LongRange {
            val start = json?.get("start")?.string?.toLongOrNull()
            val end = json?.get("end")?.string?.toLongOrNull()
            return if (start != null && end != null) start..end else LongRange.EMPTY
        }

        fun challenge(format: Json): Challenge {
            format["url"]?.string?.let { direct ->
                val url = direct.toHttpUrlOrNull() ?: throw PlaybackException.UnexpectedResponse("url")
                return Challenge(url, url.queryParameter("n"), null, "")
            }
            val cipher = format["signatureCipher"]?.string ?: throw PlaybackException.NoAudioFormat()
            // A form-encoded query: s (the scrambled signature), sp (its parameter name), url.
            val fields = "https://cipher.invalid/?$cipher".toHttpUrlOrNull() ?: throw PlaybackException.UnexpectedResponse("signatureCipher")
            val s = fields.queryParameter("s")
            val url = fields.queryParameter("url")?.toHttpUrlOrNull()
            if (s == null || url == null) throw PlaybackException.UnexpectedResponse("signatureCipher")
            return Challenge(url, url.queryParameter("n"), s, fields.queryParameter("sp") ?: "signature")
        }
    }
}
