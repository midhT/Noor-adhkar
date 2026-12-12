package com.neo.browser.model

import com.neo.browser.engine.BackgroundMediaWebView
import java.util.UUID

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "New Tab",
    val url: String = "about:blank",
    val isIncognito: Boolean = false,
    val isDesktopMode: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val webView: BackgroundMediaWebView? = null
)
