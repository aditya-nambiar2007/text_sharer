package com.text.sharer

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import org.json.JSONObject


class MainActivity : TauriActivity() {
    private var webViewRef: WebView? = null
    private val pendingSharedTexts = mutableListOf<String>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val retryShareDelivery = Runnable { flushPendingShares() }
    private var checkingShareHandler = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleShareIntent(intent)
        WebView.setWebContentsDebuggingEnabled(true)
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(retryShareDelivery)
        webViewRef = null
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
    }

    override fun onWebViewCreate(webView: WebView) {
        super.onWebViewCreate(webView)
        webViewRef = webView
        flushPendingShares()
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
            pendingSharedTexts.add(sharedText)
            flushPendingShares()
        }
    }

    private fun flushPendingShares() {
        if (isFinishing || isDestroyed) return
        val webView = webViewRef ?: return
        if (checkingShareHandler || pendingSharedTexts.isEmpty()) return

        checkingShareHandler = true
        val text = pendingSharedTexts.first()
        val escapedText = JSONObject.quote(text)
        val js = """(function() {
            if (window.__shareTextReady !== true) return false;
            window.dispatchEvent(Object.assign(new CustomEvent('share-text'), { text: $escapedText }));
            return true;
        })()"""

        webView.post {
            webView.evaluateJavascript(js) { result ->
                checkingShareHandler = false
                if (result == "true") {
                    pendingSharedTexts.removeAt(0)
                    flushPendingShares()
                } else if (!isFinishing && !isDestroyed) {
                    mainHandler.postDelayed(retryShareDelivery, 100)
                }
            }
        }
    }
}
