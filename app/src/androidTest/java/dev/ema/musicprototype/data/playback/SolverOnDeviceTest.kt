package dev.ema.musicprototype.data.playback

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The pinned solver in WebView's JavaScriptSandbox, on today's public player script (network; no account).
 * Challenges are arbitrary strings, as in the iOS spike's B2.1 check.
 */
@RunWith(AndroidJUnit4::class)
class SolverOnDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun solvesTheCurrentPlayerAndReusesItsPreprocessedForm() = runBlocking {
        val dir = File(context.cacheDir, "solver-test").apply { deleteRecursively() }
        val http = OkHttpClient()
        val script = WebPlayerScripts(http, dir).current()

        var started = System.nanoTime()
        val cold = SandboxSolver(context, http, dir).let { solver ->
            val first = solver.solve(script, listOf(N), listOf(SIG))
            val coldMs = ms(started)
            started = System.nanoTime()
            val again = solver.solve(script, listOf(N), listOf(SIG))
            Log.i(TAG, "player ${script.id} sts ${script.signatureTimestamp}: cold $coldMs ms, in memory ${ms(started)} ms")
            assertEquals(first.n, again.n)
            solver.close()
            first
        }
        val n = cold.n[N]
        assertNotNull(n)
        assertNotEquals(N, n)
        assertNotNull(cold.signature[SIG])

        // A new solver (the next launch) starts from the saved preprocessed form.
        started = System.nanoTime()
        val warm = SandboxSolver(context, http, dir).solve(script, listOf(N), listOf(SIG))
        Log.i(TAG, "next launch (disk) ${ms(started)} ms")
        assertEquals(cold.n, warm.n)
        assertEquals(cold.signature, warm.signature)
        // node + the same release on the Mac gave these for player c271e571 (2026-10-16).
        if (script.id == "c271e571") assertEquals("7mG4m9mO6Kj7t", n)
    }

    private fun ms(since: Long) = (System.nanoTime() - since) / 1_000_000

    companion object {
        private const val TAG = "SolverTest"
        private const val N = "ZdZIqFPQK-Ty8wId"
        private const val SIG = "gN7a-hudCuAuPH6fByOk1_GNXN0yNMHShjZXS2VOgsEItAJz0tipeavEOmNdYN-wUtcEqD3bCXjc0iyKfAyZxCBGgIARwsSdQfJ2CJtt"
    }
}
