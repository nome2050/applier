package app.applier.agent

import android.annotation.SuppressLint
import android.webkit.WebView
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Android WebView flavour of [JsBridgeDriver]: evaluates the helper script inside the in-app browser. */
@SuppressLint("SetJavaScriptEnabled")
fun WebViewFormDriver(webView: WebView, helperJs: String): FormDriver = JsBridgeDriver(
    evalRaw = { script ->
        suspendCancellableCoroutine { c ->
            webView.post { webView.evaluateJavascript(script) { raw -> if (c.isActive) c.resume(raw ?: "null") } }
        }
    },
    helperJs = helperJs,
)
