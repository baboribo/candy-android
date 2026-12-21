package dev.ema.musicprototype.data.playback

import dev.ema.musicprototype.data.innertube.InnerTubeClient
import dev.ema.musicprototype.data.innertube.await
import dev.ema.musicprototype.domain.PlaybackException
import dev.ema.musicprototype.domain.ServiceLinks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

/** The web player's script, whose own code solves a format's challenges. Public: music.youtube.com serves it to anyone. */
class PlayerScript(val id: String, val signatureTimestamp: Int, val file: File) {
    override fun toString() = "PlayerScript($id, sts $signatureTimestamp)"
}

fun interface PlayerScripts {
    suspend fun current(): PlayerScript
}

/**
 * The current player script, as music.youtube.com names it. The page is checked at most every
 * [RECHECK_MILLIS]; each version is downloaded once and kept in [dir] until a newer one replaces it.
 */
class WebPlayerScripts(private val http: OkHttpClient, private val dir: File) : PlayerScripts {
    private val mutex = Mutex()
    private var cached: PlayerScript? = null
    private var checkedAt = 0L

    override suspend fun current(): PlayerScript = mutex.withLock {
        cached?.takeIf { System.currentTimeMillis() - checkedAt < RECHECK_MILLIS }?.let { return it }
        val html = get(ServiceLinks.ORIGIN + "/")
        val path = JS_URL.find(html)?.groupValues?.get(1) ?: throw PlaybackException.UnexpectedResponse("jsUrl")
        // /s/player/<id>/player_es6.vflset/<locale>/base.js
        val id = path.split('/').getOrNull(3) ?: throw PlaybackException.UnexpectedResponse("jsUrl")
        checkedAt = System.currentTimeMillis()
        cached?.takeIf { it.id == id }?.let { return it }

        val file = File(dir, "player-$id.js")
        if (!file.exists()) {
            val source = get(ServiceLinks.ORIGIN + path)
            withContext(Dispatchers.IO) {
                dir.mkdirs()
                dir.listFiles { f -> f.name.startsWith("player-") && f.name != file.name }?.forEach { it.delete() }
                File(dir, "${file.name}.part").apply { writeText(source) }.renameTo(file)
            }
        }
        val sts = withContext(Dispatchers.IO) { STS.find(file.readText())?.groupValues?.get(1)?.toIntOrNull() }
            ?: throw PlaybackException.UnexpectedResponse("signatureTimestamp")
        PlayerScript(id, sts, file).also { cached = it }
    }

    private suspend fun get(url: String): String {
        val request = Request.Builder().url(url).header("User-Agent", InnerTubeClient.USER_AGENT).build()
        return try {
            withContext(Dispatchers.IO) { http.newCall(request).await() }.use { response ->
                if (!response.isSuccessful) throw PlaybackException.Http(response.code)
                response.body?.string() ?: ""
            }
        } catch (e: IOException) {
            throw PlaybackException.Offline()
        }
    }

    companion object {
        const val RECHECK_MILLIS = 30 * 60 * 1000L
        private val JS_URL = Regex(""""jsUrl":"([^"]+)"""")
        private val STS = Regex("""signatureTimestamp:(\d+)""")
    }
}
