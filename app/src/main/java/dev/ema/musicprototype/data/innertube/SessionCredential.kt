package dev.ema.musicprototype.data.innertube

import java.security.MessageDigest

/**
 * The user's own signed-in music.youtube.com session, read from the app's WebView cookie store
 * at request time. Values stay in memory: never logged, persisted elsewhere or copied.
 * A cookie can stop working at any time (sign-out elsewhere, rotation), so it is only handed
 * out through the credential store.
 */
class SessionCredential(
    private val cookie: String,
    private val authUser: String = "0",
    /** The session's own visitor id; requests must not mix it with an anonymous one. */
    val visitorId: String? = null,
    /** The signed-in page's own client version, when known. */
    val clientVersion: String? = null,
    /** A brand channel's delegated session (`X-Goog-PageId`), when the page names one. */
    val pageId: String? = null,
) {
    /** What the web client itself sends for a signed-in request. */
    fun headers(origin: String, nowSeconds: Long = System.currentTimeMillis() / 1000): Map<String, String> {
        val headers = linkedMapOf("Cookie" to cookie, "X-Goog-AuthUser" to authUser, "X-Origin" to origin)
        // "<scheme> <ts>_<sha1(ts value origin)>", one per cookie variant present.
        val parts = listOf("SAPISIDHASH" to "SAPISID", "SAPISID1PHASH" to "__Secure-1PAPISID", "SAPISID3PHASH" to "__Secure-3PAPISID")
            .mapNotNull { (scheme, name) ->
                val value = cookieValue(name) ?: return@mapNotNull null
                "$scheme ${nowSeconds}_${sha1Hex("$nowSeconds $value $origin")}"
            }
        if (parts.isNotEmpty()) headers["Authorization"] = parts.joinToString(" ")
        return headers
    }

    /** Whether the cookie holds a signed-in session at all (no request is made). */
    val hasSignedInCookie: Boolean get() = cookieValue("SAPISID") != null || cookieValue("__Secure-3PAPISID") != null

    /** Identifies the signed-in cookie set without keeping values readable (SHA-256, memory only). */
    val fingerprint: String?
        get() {
            if (!hasSignedInCookie) return null
            val values = listOf("SAPISID", "__Secure-3PAPISID", "SID", "__Secure-3PSID").mapNotNull { n -> cookieValue(n)?.let { "$n=$it" } }
            return hex(MessageDigest.getInstance("SHA-256").digest(values.joinToString(";").toByteArray()))
        }

    private fun cookieValue(name: String): String? = cookie.split(';').firstNotNullOfOrNull { pair ->
        val kv = pair.trim().split('=', limit = 2)
        if (kv.size == 2 && kv[0] == name) kv[1] else null
    }

    override fun toString() = "SessionCredential(redacted)"

    companion object {
        fun sha1Hex(text: String) = hex(MessageDigest.getInstance("SHA-1").digest(text.toByteArray()))
        private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }
    }
}
