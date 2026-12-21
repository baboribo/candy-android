package dev.ema.musicprototype.data.lyrics

import okhttp3.Request

/** Optional public gateway key. Never embed a server secret in the client. */
internal fun Request.Builder.supabaseApiKey(key: String): Request.Builder = header("apikey", key)
