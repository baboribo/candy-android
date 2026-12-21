package dev.ema.musicprototype.data.auth

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WebSessionCacheTest {
    private fun session() = WebSession(ApplicationProvider.getApplicationContext<Context>())

    @Test fun sameSignedInCookieReusesVerifiedAccountRouting() {
        val web = session()
        web.forgetPageConfig()
        try {
            val config = WebSession.PageConfig(true, "1.20261123.00.00", "2", "brand-channel", "visitor")
            web.rememberPageConfig("cookie-A", config, nowMillis = 10_000L)
            assertEquals(config, session().cachedPageConfig("cookie-A", nowMillis = 11_000L))
            assertNull(session().cachedPageConfig("cookie-B", nowMillis = 11_000L))
        } finally {
            web.forgetPageConfig()
        }
    }

    @Test fun expiredAndRejectedConfigsCannotSkipPageVerification() {
        val web = session()
        web.forgetPageConfig()
        try {
            web.rememberPageConfig("cookie-A", WebSession.PageConfig(false, "1.0", "0", null, null), 10_000L)
            assertNull(web.cachedPageConfig("cookie-A", 11_000L))
            web.rememberPageConfig("cookie-A", WebSession.PageConfig(true, "1.0", "0", null, null), 10_000L)
            assertNull(web.cachedPageConfig("cookie-A", 10_000L + 24L * 60 * 60 * 1000))
            assertNull(web.cachedPageConfig("cookie-A", 9_000L))
            web.forgetPageConfig()
            assertNull(web.cachedPageConfig("cookie-A", 11_000L))
        } finally {
            web.forgetPageConfig()
        }
    }
}
