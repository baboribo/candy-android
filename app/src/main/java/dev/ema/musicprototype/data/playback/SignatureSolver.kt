package dev.ema.musicprototype.data.playback

import android.content.Context
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.concurrent.futures.await
import androidx.javascriptengine.JavaScriptIsolate
import androidx.javascriptengine.JavaScriptSandbox
import dev.ema.musicprototype.data.innertube.InnerTubeClient
import dev.ema.musicprototype.data.innertube.Json
import dev.ema.musicprototype.data.innertube.await
import dev.ema.musicprototype.domain.PlaybackException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Solves a format's `n` and signature challenges with the player script's own code. */
interface SignatureSolver {
    /** [path]: how the solver got there (e.g. memory, disk, full), for developer views. */
    class Solved(val n: Map<String, String>, val signature: Map<String, String>, val path: String = "")

    suspend fun solve(script: PlayerScript, n: List<String>, signature: List<String>): Solved
}

/** A pinned solver release: exact files and their sha256. Never "latest". */
class SolverRelease(val name: String, val version: String, val baseUrl: String, val files: List<Pair<String, String>>) {
    companion object {
        /** The release the iOS app runs (HANDOFF B2–B3); still solves player c271e571 (2026-10-16). */
        val EJS_0_8_0 = SolverRelease(
            "yt-dlp/ejs", "0.8.0", "https://github.com/yt-dlp/ejs/releases/download/0.8.0/",
            listOf(
                "yt.solver.lib.js" to "770831df5c46474fbff06732315b28f4fb090e427ca669a51da61e2457d41c82",
                "yt.solver.core.js" to "ca259e4e3cdd37d92fc266d9af08d4fd66da8479e240f4d984f29da402c22ead",
            ),
        )
    }
}

/**
 * Runs a pinned ejs release in a JavaScriptSandbox isolate (V8 in WebView's sandboxed process,
 * Android's counterpart of the iOS app's JavaScriptCore). Files come from [dir] or the release URL
 * and run only if their hashes match; otherwise playback fails rather than running something else.
 *
 * One isolate lives as long as it works. Parsing the 2.6 MB player into ejs's preprocessed form
 * is the expensive step: it happens once per player version, then stays in the isolate (`__pre`)
 * and in [dir] for the next launch. Later solves take milliseconds.
 */
class SandboxSolver(
    private val context: Context,
    private val http: OkHttpClient,
    private val dir: File,
    private val release: SolverRelease = SolverRelease.EJS_0_8_0,
) : SignatureSolver {
    private val mutex = Mutex()
    private var sandbox: JavaScriptSandbox? = null
    private var isolate: JavaScriptIsolate? = null
    /** Player whose preprocessed form is loaded in [isolate]. */
    private var loadedPlayer: String? = null

    override suspend fun solve(script: PlayerScript, n: List<String>, signature: List<String>): SignatureSolver.Solved = mutex.withLock {
        try {
            solveLocked(script, n, signature)
        } catch (e: CancellationException) {
            throw e
        } catch (e: PlaybackException) {
            throw e
        } catch (e: Exception) {
            // A dead isolate or sandbox: start over next time.
            Log.w(TAG, "solver failed: ${e.javaClass.simpleName}")
            close()
            throw PlaybackException.SolverFailed(e.javaClass.simpleName)
        }
    }

    private suspend fun solveLocked(script: PlayerScript, n: List<String>, signature: List<String>): SignatureSolver.Solved {
        val started = System.nanoTime()
        val isolate = readyIsolate()
        val requests = Json.arr(
            Json.obj("type" to Json.of("n"), "challenges" to Json.Arr(n.map(Json::of))),
            Json.obj("type" to Json.of("sig"), "challenges" to Json.Arr(signature.map(Json::of))),
        ).encode()

        if (loadedPlayer == script.id) {
            run(isolate, preprocessed(requests))?.takeIf { it.covers(n, signature) }?.let { return it.via("memory", started) }
            loadedPlayer = null
        }
        // Another version (or none yet): this version's copy from the last launch, if any.
        val saved = preprocessedFile(script.id)
        if (loadedPlayer == null) {
            dir.listFiles { f -> f.name.startsWith(PREPROCESSED) && f.name != saved.name }?.forEach { it.delete() }
            if (saved.exists()) {
                evaluate(isolate, saved)
                run(isolate, preprocessed(requests))?.takeIf { it.covers(n, signature) }?.let {
                    loadedPlayer = script.id
                    return it.via("disk", started)
                }
                saved.delete()
            }
        }
        // The whole player: solve, and keep its preprocessed form.
        val quoted = File(dir, "quoted-${script.id}.js")
        withContext(Dispatchers.IO) { quoted.writeText("__player = " + Json.of(script.file.readText()).encode() + ";\n0;") }
        try {
            evaluate(isolate, quoted)
        } finally {
            quoted.delete()
        }
        val solved = run(isolate, FULL_RUN.replace("__REQ__", requests))
            ?.takeIf { it.covers(n, signature) } ?: throw PlaybackException.SolverOutdated(script.id)
        loadedPlayer = script.id
        // Keep the preprocessed form for the next launch; a failure here only costs that launch a full run.
        runCatching {
            val text = isolate.evaluateJavaScriptAsync("JSON.stringify(__pre)").await()
            withContext(Dispatchers.IO) { File(dir, "${saved.name}.part").apply { writeText("__pre = $text;\n0;") }.renameTo(saved) }
        }.onFailure { Log.i(TAG, "preprocessed copy not saved: ${it.javaClass.simpleName}") }
        return solved.via("full", started)
    }

    private fun preprocessed(requests: String) =
        "JSON.stringify(jsc({type: 'preprocessed', preprocessed_player: __pre, requests: $requests}).responses)"

    /** One `jsc` call; only the small responses cross the bridge. Null when its output isn't the expected shape. */
    private suspend fun run(isolate: JavaScriptIsolate, code: String): SignatureSolver.Solved? {
        val output = isolate.evaluateJavaScriptAsync(code).await()
        val responses = runCatching { Json.parse(output) }.getOrNull()?.array ?: return null
        if (responses.size != 2) return null
        fun data(i: Int) = (responses[i]["data"] as? Json.Obj)?.fields.orEmpty().mapNotNull { (k, v) -> v.string?.let { k to it } }.toMap()
        return SignatureSolver.Solved(data(0), data(1))
    }

    private suspend fun readyIsolate(): JavaScriptIsolate {
        isolate?.let { return it }
        if (!JavaScriptSandbox.isSupported()) throw PlaybackException.SolverFailed("JavaScriptSandbox unsupported")
        val files = load()
        val sandbox = JavaScriptSandbox.createConnectedInstanceAsync(context.applicationContext).await().also { sandbox = it }
        // The player (2.6 MB) and its preprocessed form (3.6 MB) are too big for a binder transaction.
        if (!sandbox.isFeatureSupported(JavaScriptSandbox.JS_FEATURE_EVALUATE_FROM_FD)) {
            close()
            throw PlaybackException.SolverFailed("sandbox can't evaluate files")
        }
        val isolate = sandbox.createIsolate().also { isolate = it }
        evaluate(isolate, files[0])
        isolate.evaluateJavaScriptAsync("var meriyah = lib.meriyah, astring = lib.astring; var __pre, __player; 0").await()
        evaluate(isolate, files[1])
        loadedPlayer = null
        return isolate
    }

    private suspend fun evaluate(isolate: JavaScriptIsolate, file: File) {
        val descriptor = withContext(Dispatchers.IO) { ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY) }
        try {
            isolate.evaluateJavaScriptAsync(descriptor).await()
        } finally {
            descriptor.close()
        }
    }

    /** The release's files, verified; downloaded when missing or not matching. */
    private suspend fun load(): List<File> = withContext(Dispatchers.IO) {
        val folder = File(dir, "${release.version}").apply { mkdirs() }
        release.files.map { (name, sha256) ->
            val file = File(folder, name)
            if (!file.exists() || sha256(file.readBytes()) != sha256) {
                val bytes = try {
                    http.newCall(Request.Builder().url(release.baseUrl + name).header("User-Agent", InnerTubeClient.USER_AGENT).build())
                        .await().use { if (it.isSuccessful) it.body?.bytes() else null }
                } catch (e: IOException) {
                    throw PlaybackException.Offline()
                }
                if (bytes == null || sha256(bytes) != sha256) throw PlaybackException.SolverFailed("hash mismatch $name")
                file.writeBytes(bytes)
            }
            file
        }
    }

    private fun preprocessedFile(playerId: String) = File(dir, "$PREPROCESSED$playerId.js")

    /** Lets the sandbox go (one per process); the next solve starts a new one. */
    fun close() {
        runCatching { isolate?.close() }
        runCatching { sandbox?.close() }
        isolate = null; sandbox = null; loadedPlayer = null
    }

    /** The same result, labelled with how it was reached. */
    private fun SignatureSolver.Solved.via(path: String, started: Long): SignatureSolver.Solved {
        Log.i(TAG, "solved ($path) in ${(System.nanoTime() - started) / 1_000_000} ms")
        return SignatureSolver.Solved(n, signature, path)
    }

    private fun SignatureSolver.Solved.covers(n: List<String>, signature: List<String>) =
        n.all { it in this.n } && signature.all { it in this.signature }

    companion object {
        private const val TAG = "Solver"
        private const val PREPROCESSED = "preprocessed-"
        private val FULL_RUN = """
            (function () {
              const out = jsc({type: 'player', player: __player, requests: __REQ__, output_preprocessed: true});
              __pre = out.preprocessed_player; __player = undefined;
              return JSON.stringify(out.responses);
            })()
        """.trimIndent()

        fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
