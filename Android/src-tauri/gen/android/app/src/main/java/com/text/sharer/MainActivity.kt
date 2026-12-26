package com.text.sharer

import android.content.Intent
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import android.widget.Toast
import android.util.Base64
import java.io.ByteArrayOutputStream
import org.json.JSONObject


class MainActivity : TauriActivity() {
    private var webViewRef: WebView? = null
    private val pendingSharedTexts = mutableListOf<String>()
    private val pendingSharedFiles = mutableListOf<JSONObject>()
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
        webView.setDownloadListener { url, _, contentDisposition, mimeType, _ ->
            if (url.startsWith("blob:")) {
                Toast.makeText(this, "Use the Download button in Text Sharer", Toast.LENGTH_LONG).show()
                return@setDownloadListener
            }
            val name = getDownloadFileName(contentDisposition, Uri.parse(url))
            try {
                val request = DownloadManager.Request(Uri.parse(url))
                    .setMimeType(mimeType)
                    .setTitle(name)
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
                (getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
            } catch (error: Exception) {
                Toast.makeText(this, "Could not download file: ${error.message}", Toast.LENGTH_LONG).show()
            }
        }
        flushPendingShares()
    }

    private fun handleShareIntent(intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_SEND -> {
                if (intent.type == "text/plain") {
                    intent.getStringExtra(Intent.EXTRA_TEXT)?.let(pendingSharedTexts::add)
                } else {
                    intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)?.let { addSharedFile(it) }
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.forEach(::addSharedFile)
            }
        }
        flushPendingShares()
    }

    private fun addSharedFile(uri: Uri) {
        try {
            val name = getContentName(uri)
            val mimeType = contentResolver.getType(uri) ?: "application/octet-stream"
            val bytes = contentResolver.openInputStream(uri)?.use { input ->
                val output = ByteArrayOutputStream()
                input.copyTo(output)
                output.toByteArray()
            } ?: return
            if (bytes.size > 25 * 1024 * 1024) {
                Toast.makeText(this, "Shared file is larger than 25 MB", Toast.LENGTH_LONG).show()
                return
            }
            pendingSharedFiles.add(JSONObject().apply {
                put("name", name)
                put("type", mimeType)
                put("size", bytes.size)
                put("data", Base64.encodeToString(bytes, Base64.NO_WRAP))
            })
        } catch (error: Exception) {
            Toast.makeText(this, "Could not read shared file: ${error.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun getContentName(uri: Uri): String {
        if (uri.scheme == "content") {
            contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && cursor.moveToFirst()) return cursor.getString(index)
            }
        }
        return uri.lastPathSegment ?: "shared-file"
    }

    private fun getDownloadFileName(contentDisposition: String?, uri: Uri): String {
        val match = contentDisposition?.let {
            Regex("filename=[\"']?([^\"';]+)").find(it)
        }
        return match?.groupValues?.get(1)?.trim()
            ?: uri.lastPathSegment
            ?: "download"
    }

    private fun flushPendingShares() {
        if (isFinishing || isDestroyed) return
        val webView = webViewRef ?: return
        if (checkingShareHandler) return

        val js = if (pendingSharedTexts.isNotEmpty()) {
            val text = pendingSharedTexts.first()
            val escapedText = JSONObject.quote(text)
            """(function() {
                if (window.__shareTextReady !== true) return false;
                window.dispatchEvent(Object.assign(new CustomEvent('share-text'), { text: $escapedText }));
                return true;
            })()"""
        } else if (pendingSharedFiles.isNotEmpty()) {
            val file = pendingSharedFiles.first()
            val escapedFile = file.toString()
            """(function() {
                if (window.__shareTextReady !== true) return false;
                window.dispatchEvent(Object.assign(new CustomEvent('share-file'), { file: $escapedFile }));
                return true;
            })()"""
        } else {
            return
        }

        checkingShareHandler = true

        webView.post {
            webView.evaluateJavascript(js) { result ->
                checkingShareHandler = false
                if (result == "true") {
                    if (pendingSharedTexts.isNotEmpty()) {
                        pendingSharedTexts.removeAt(0)
                    } else if (pendingSharedFiles.isNotEmpty()) {
                        pendingSharedFiles.removeAt(0)
                    }
                    flushPendingShares()
                } else if (!isFinishing && !isDestroyed) {
                    mainHandler.postDelayed(retryShareDelivery, 100)
                }
            }
        }
    }
}
