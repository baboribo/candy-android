package dev.ema.musicprototype.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import dev.ema.musicprototype.domain.AudioStream
import dev.ema.musicprototype.domain.PlaybackException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import kotlin.random.Random

/** Ranges of [StreamDataSource.CHUNK_BYTES] from a fake server that can refuse a URL (403) partway. */
@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StreamDataSourceTest {
    @get:Rule val folder = TemporaryFolder()

    /** 2.5 chunks of audio. */
    private val file = Random(7).nextBytes((StreamDataSource.CHUNK_BYTES * 5 / 2).toInt())

    /** Serves [file] at any URL not in [refused], honoring the requested range. */
    private class FakeServer(private val file: ByteArray) : HttpDataSource {
        val refused = mutableSetOf<String>()
        val requests = mutableListOf<String>()
        /** Called after each range is served (lets a test refuse a URL partway). */
        var afterRange: (url: String) -> Unit = {}
        var emptyAtPosition: Int? = null
        private var spec: DataSpec? = null
        private var at = 0
        private var until = 0

        override fun open(dataSpec: DataSpec): Long {
            val url = dataSpec.uri.toString()
            requests += "$url ${dataSpec.position}"
            if (url in refused) throw HttpDataSource.InvalidResponseCodeException(403, "Forbidden", null, emptyMap(), dataSpec, ByteArray(0))
            spec = dataSpec
            at = dataSpec.position.toInt()
            until = if (dataSpec.length == C.LENGTH_UNSET.toLong()) file.size else minOf(file.size, at + dataSpec.length.toInt())
            if (at == emptyAtPosition) until = at
            return (until - at).toLong()
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (at >= until) return C.RESULT_END_OF_INPUT
            val n = minOf(length, until - at)
            file.copyInto(buffer, offset, at, at + n)
            at += n
            return n
        }

        override fun close() {
            spec?.let { afterRange(it.uri.toString()) }
            spec = null
        }

        override fun getResponseHeaders(): Map<String, List<String>> =
            mapOf("Content-Range" to listOf("bytes ${spec?.position}-${until - 1}/${file.size}"))
        override fun getUri() = spec?.uri
        override fun getResponseCode() = if (spec != null) 206 else -1
        override fun addTransferListener(transferListener: TransferListener) {}
        override fun setRequestProperty(name: String, value: String) {}
        override fun clearRequestProperty(name: String) {}
        override fun clearAllRequestProperties() {}
    }

    private val server = FakeServer(file)
    private var resolves = 0
    private val events by lazy { PlaybackEvents(folder.root) }
    private val source by lazy {
        StreamDataSource(server, StreamCache({ AudioStream("https://media.test/${++resolves}", null) }, events), events)
    }

    private fun readAll(): ByteArray {
        source.open(DataSpec(TrackUris.of("abc")))
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = source.read(buffer, 0, buffer.size)
            if (n == C.RESULT_END_OF_INPUT) break
            out.write(buffer, 0, n)
        }
        source.close()
        return out.toByteArray()
    }

    @Test fun theFileArrivesInOrderedRanges() {
        assertArrayEquals(file, readAll())
        val chunk = StreamDataSource.CHUNK_BYTES
        assertEquals(listOf("https://media.test/1 0", "https://media.test/1 $chunk", "https://media.test/1 ${chunk * 2}"), server.requests)
        val chunks = events.recent(Long.MAX_VALUE / 2).filter { it.kind == PlaybackEvents.Kind.CHUNK }
        assertEquals(3, chunks.size)
        // Reading to the end is a finished range, not one stopped early.
        assertTrue(chunks.none { "stopped early" in it.text })
    }

    @Test fun aTrackThatCantBeResolvedFailsWithItsReasonAndClosesCleanly() {
        val failing = StreamDataSource(server, StreamCache({ throw PlaybackException.SignedOut() }, events), events)
        // ExoPlayer always listens (its bandwidth meter); a listener is what got the bad "ended" call.
        failing.addTransferListener(object : TransferListener {
            override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}
            override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}
            override fun onBytesTransferred(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean, bytesTransferred: Int) {}
            override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) {}
        })
        val error = runCatching { failing.open(DataSpec(TrackUris.of("abc"))) }.exceptionOrNull()
        assertTrue(error is StreamException && error.cause is PlaybackException.SignedOut)
        // ExoPlayer closes a source whose open failed; that must not throw.
        failing.close()
        assertTrue(server.requests.isEmpty())
    }

    @Test fun emptyAudioRangeFailsInsteadOfRetryingTheSameByteForever() {
        server.emptyAtPosition = StreamDataSource.CHUNK_BYTES.toInt()
        source.open(DataSpec(TrackUris.of("abc")))
        val buffer = ByteArray(64 * 1024)
        val failure = try {
            runCatching {
                while (source.read(buffer, 0, buffer.size) != C.RESULT_END_OF_INPUT) { }
            }.exceptionOrNull()
        } finally {
            source.close()
        }
        assertTrue(failure is java.io.IOException)
        assertEquals(
            listOf("https://media.test/1 0", "https://media.test/1 ${StreamDataSource.CHUNK_BYTES}"),
            server.requests,
        )
    }

    @Test fun aUrlRefusedOnTheFirstAudioRequestIsResolvedAgain() {
        // No two-byte preflight: the real first range must recover from a refused URL.
        server.refused += "https://media.test/1"
        assertArrayEquals(file, readAll())
        assertEquals(2, resolves)
        assertEquals("https://media.test/1 0", server.requests[0])
        assertEquals("https://media.test/2 0", server.requests[1])
    }

    @Test fun aUrlRefusedPartwayIsResolvedAgainAndTheFileContinues() {
        // The first URL stops working after its first range, like an expired URL after a long pause.
        server.afterRange = { url -> if (url.endsWith("/1")) server.refused += url }
        assertArrayEquals(file, readAll())
        assertEquals(2, resolves)
        val chunk = StreamDataSource.CHUNK_BYTES
        assertEquals(
            listOf("https://media.test/1 0", "https://media.test/1 $chunk", "https://media.test/2 $chunk", "https://media.test/2 ${chunk * 2}"),
            server.requests,
        )
    }
}
