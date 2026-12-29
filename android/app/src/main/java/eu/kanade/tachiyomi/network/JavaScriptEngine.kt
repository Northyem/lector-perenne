package eu.kanade.tachiyomi.network

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Evaluates JavaScript snippets for extensions using an off-screen Android [WebView]
 * on the main thread (no extra native JS runtime required).
 */
class JavaScriptEngine(private val context: Context) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @Suppress("UNCHECKED_CAST")
    @SuppressLint("SetJavaScriptEnabled")
    suspend fun <T> evaluate(script: String): T = suspendCancellableCoroutine { cont ->
        mainHandler.post {
            if (!cont.isActive) return@post
            val webView = WebView(context.applicationContext)
            try {
                webView.settings.javaScriptEnabled = true
                webView.settings.domStorageEnabled = false
                webView.evaluateJavascript(script) { rawResult ->
                    runCatching { webView.destroy() }
                    if (!cont.isActive) return@evaluateJavascript
                    try {
                        val decoded: Any? = if (rawResult == null || rawResult == "null") {
                            null
                        } else {
                            // WebView returns JSON-encoded result
                            val arr = JSONArray("[$rawResult]")
                            arr.opt(0)
                        }
                        cont.resume(decoded as T)
                    } catch (e: Throwable) {
                        cont.resumeWithException(e)
                    }
                }
                cont.invokeOnCancellation {
                    mainHandler.post { runCatching { webView.destroy() } }
                }
            } catch (e: Throwable) {
                runCatching { webView.destroy() }
                if (cont.isActive) cont.resumeWithException(e)
            }
        }
    }
}
