package dev.ema.musicprototype.ui

import dev.ema.musicprototype.ui.icons.AppIcons
import android.annotation.SuppressLint
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import dev.ema.musicprototype.R
import dev.ema.musicprototype.data.auth.WebSession
import dev.ema.musicprototype.ui.components.description

/**
 * Google sign-in and YouTube Music on the official pages, in a WebView on the app's cookie
 * store. Nothing on the page is changed or scripted; closing re-reads the session.
 * Logs host and path only.
 */
@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SignInScreen(done: () -> Unit) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    var canGoBack by remember { mutableStateOf(false) }
    dev.ema.musicprototype.ui.components.AppFullScreenDialog(
        title = stringResource(R.string.sign_in_title), closeLabel = stringResource(R.string.close),
        doneLabel = stringResource(R.string.done), onDismissRequest = done,
        onBackRequest = { if (canGoBack) webView?.goBack() else done() },
    ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { context ->
                        WebView(context).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            CookieManager.getInstance().setAcceptCookie(true)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            webViewClient = object : WebViewClient() {
                                // Web pages stay in this view; app links (intent:, market:) don't leave the app.
                                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                    val scheme = request.url.scheme
                                    return scheme != "https" && scheme != "http"
                                }

                                override fun onPageFinished(view: WebView, url: String) {
                                    canGoBack = view.canGoBack()
                                    val uri = url.toUri()
                                    Log.i("WebSession", "sign-in: ${uri.host}${uri.path}")
                                }
                            }
                            loadUrl(WebSession.SIGN_IN_URL)
                            webView = this
                        }
                    },
                    onRelease = { it.destroy() },
                )
    }
}
