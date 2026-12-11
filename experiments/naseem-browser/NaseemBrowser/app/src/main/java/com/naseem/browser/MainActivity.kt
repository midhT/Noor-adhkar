package com.naseem.browser

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private var pendingUpload: ValueCallback<Array<Uri>>? = null

    private val documentPicker =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val callback = pendingUpload
            pendingUpload = null

            if (callback == null) return@registerForActivityResult

            val returnedUri = if (result.resultCode == Activity.RESULT_OK) {
                result.data?.data
            } else {
                null
            }

            if (returnedUri == null) {
                callback.onReceiveValue(null)
                return@registerForActivityResult
            }

            // Keep the content:// URI. Do not convert it to a filesystem path.
            // Chromium/WebView can query OpenableColumns.DISPLAY_NAME from this URI.
            val displayName = queryDisplayName(returnedUri)
            val mimeType = contentResolver.getType(returnedUri).orEmpty()
            val isJpegName = displayName.endsWith(".jpg", true) ||
                    displayName.endsWith(".jpeg", true)
            val isJpegMime = mimeType.equals("image/jpeg", ignoreCase = true)

            if (!isJpegName && !isJpegMime) {
                Toast.makeText(
                    this,
                    "Please select a JPG/JPEG image. Selected: $displayName",
                    Toast.LENGTH_LONG
                ).show()
                callback.onReceiveValue(null)
                return@registerForActivityResult
            }

            Toast.makeText(this, "Selected: $displayName", Toast.LENGTH_SHORT).show()
            callback.onReceiveValue(arrayOf(returnedUri))
        }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        webView = WebView(this)
        setContentView(webView)

        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            allowFileAccess = false
            allowContentAccess = true
            builtInZoomControls = false
            displayZoomControls = false
            userAgentString = userAgentString // Keep the normal WebView UA.
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val url = request?.url ?: return false
                // Keep HTTPS navigation inside this focused browser.
                return url.scheme != "https" && url.scheme != "http"
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                // Finish any previous chooser request before replacing it.
                pendingUpload?.onReceiveValue(null)
                pendingUpload = filePathCallback

                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)

                    // Use a broad document filter so Downloads and folders remain
                    // navigable. The returned selection is checked as JPG/JPEG above.
                    type = "*/*"
                    putExtra(
                        Intent.EXTRA_MIME_TYPES,
                        arrayOf("image/jpeg", "image/jpg")
                    )
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }

                return try {
                    documentPicker.launch(intent)
                    true
                } catch (_: ActivityNotFoundException) {
                    pendingUpload?.onReceiveValue(null)
                    pendingUpload = null
                    Toast.makeText(
                        this@MainActivity,
                        "No document picker is available on this device.",
                        Toast.LENGTH_LONG
                    ).show()
                    false
                } catch (_: Exception) {
                    pendingUpload?.onReceiveValue(null)
                    pendingUpload = null
                    false
                }
            }
        }

        if (savedInstanceState == null) {
            webView.loadUrl(UPSC_URL)
        } else {
            webView.restoreState(savedInstanceState)
        }
    }

    private fun queryDisplayName(uri: Uri): String {
        contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            val nameColumn = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameColumn >= 0 && cursor.moveToFirst()) {
                return cursor.getString(nameColumn) ?: "unknown"
            }
        }
        return uri.lastPathSegment ?: "unknown"
    }

    override fun onSaveInstanceState(outState: Bundle) {
        webView.saveState(outState)
        super.onSaveInstanceState(outState)
    }

    @Deprecated("Deprecated in Android API; retained for simple WebView back navigation.")
    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        pendingUpload?.onReceiveValue(null)
        pendingUpload = null
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.destroy()
        }
        super.onDestroy()
    }

    companion object {
        private const val UPSC_URL = "https://upsconline.nic.in/"
    }
}
