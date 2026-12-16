package com.text.sharer

import android.content.Intent
import android.os.Bundle
import android.webkit.WebView
import org.json.JSONObject


class MainActivity : TauriActivity() {
    private var webViewRef: WebView? = null
    private var pendingSharedText: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleShareIntent(intent)
        WebView.setWebContentsDebuggingEnabled(true)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
    }

    override fun onWebViewCreate(webView: WebView) {
        super.onWebViewCreate(webView)
        webViewRef = webView
        // Flush any text received before the WebView finished initializing
        pendingSharedText?.let { text ->
            sendTextToWebView(text)
            pendingSharedText = null
        }
    }

    private fun handleShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
            if (webViewRef != null) {
                sendTextToWebView(sharedText)
            } else {
                pendingSharedText = sharedText
            }
        }
    }

    private fun sendTextToWebView(text: String) {
        val escapedText = JSONObject.quote(text)
        val js = """window.dispatchEvent(Object.assign(new CustomEvent('share-text'), { text: $escapedText }));"""
        webViewRef?.post {
            webViewRef?.evaluateJavascript(js, null)
        }
    }
}
