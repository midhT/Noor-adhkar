package com.neo.browser.viewmodel

import android.app.Application
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebStorage
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.neo.browser.NeoApplication
import com.neo.browser.data.BookmarkEntity
import com.neo.browser.data.HistoryEntity
import com.neo.browser.engine.ContentShield
import com.neo.browser.engine.createConfiguredWebView
import com.neo.browser.model.BrowserTab
import com.neo.browser.music.MusicSource
import com.neo.browser.music.MusicStreamRepository
import com.neo.browser.music.MusicTrack
import com.neo.browser.player.NeoPlayerManager
import com.neo.browser.ui.theme.NeoThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job

enum class ActiveSheet {
    NONE, TABS, MUSIC_PLAYER, BOOKMARKS_HISTORY, SETTINGS
}

class NeoViewModel(application: Application) : AndroidViewModel(application) {

    private val dao = (application as NeoApplication).database.neoDao()
    private val musicRepo = MusicStreamRepository()
    val playerManager = NeoPlayerManager(application, musicRepo, viewModelScope)

    var fileChooserHandler: ((ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams) -> Boolean)? = null
        private set

    fun setFileChooserHandler(handler: (ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams) -> Boolean) {
        fileChooserHandler = handler
    }

    private val _tabs = MutableStateFlow<List<BrowserTab>>(emptyList())
    val tabs: StateFlow<List<BrowserTab>> = _tabs.asStateFlow()

    private val _activeTabIndex = MutableStateFlow(0)
    val activeTabIndex: StateFlow<Int> = _activeTabIndex.asStateFlow()

    private val _themeMode = MutableStateFlow(NeoThemeMode.PURE_BLACK)
    val themeMode: StateFlow<NeoThemeMode> = _themeMode.asStateFlow()

    private val _shieldEnabled = MutableStateFlow(true)
    val shieldEnabled: StateFlow<Boolean> = _shieldEnabled.asStateFlow()

    private val _blockedCount = MutableStateFlow(0)
    val blockedCount: StateFlow<Int> = _blockedCount.asStateFlow()

    private val _isScrollCollapsed = MutableStateFlow(false)
    val isScrollCollapsed: StateFlow<Boolean> = _isScrollCollapsed.asStateFlow()

    private val _activeSheet = MutableStateFlow(ActiveSheet.NONE)
    val activeSheet: StateFlow<ActiveSheet> = _activeSheet.asStateFlow()

    private val _findInPageVisible = MutableStateFlow(false)
    val findInPageVisible: StateFlow<Boolean> = _findInPageVisible.asStateFlow()

    private val _musicSource = MutableStateFlow(MusicSource.AUDIUS)
    val musicSource: StateFlow<MusicSource> = _musicSource.asStateFlow()

    private var musicSearchJob: Job? = null

    private val _musicResults = MutableStateFlow<List<MusicTrack>>(emptyList())
    val musicResults: StateFlow<List<MusicTrack>> = _musicResults.asStateFlow()

    private val _isSearchingMusic = MutableStateFlow(false)
    val isSearchingMusic: StateFlow<Boolean> = _isSearchingMusic.asStateFlow()

    val history = dao.getAllHistory().stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    val bookmarks = dao.getAllBookmarks().stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    init {
        openNewTab("about:blank", isIncognito = false)
        loadTrendingMusic()
        viewModelScope.launch { ContentShield.refreshHostList(getApplication()) }
    }

    val activeTab: BrowserTab?
        get() = _tabs.value.getOrNull(_activeTabIndex.value)

    fun setScrollCollapsed(collapsed: Boolean) {
        _isScrollCollapsed.value = collapsed
    }

    fun openNewTab(initialUrl: String = "about:blank", isIncognito: Boolean = false) {
        val tabId = java.util.UUID.randomUUID().toString()
        val webView = createConfiguredWebView(
            context = getApplication(),
            isIncognito = isIncognito,
            desktopMode = false,
            shieldEnabled = _shieldEnabled.value,
            onUrlChanged = { newUrl ->
                updateTab(tabId) {
                    it.copy(
                        url = newUrl,
                        canGoBack = it.webView?.canGoBack() ?: false,
                        canGoForward = it.webView?.canGoForward() ?: false
                    )
                }
                if (!isIncognito && newUrl.startsWith("http")) {
                    viewModelScope.launch {
                        dao.insertHistory(HistoryEntity(title = activeTab?.title ?: newUrl, url = newUrl))
                    }
                }
            },
            onTitleChanged = { title ->
                updateTab(tabId) { it.copy(title = title) }
            },
            onProgressChanged = { progress ->
                updateTab(tabId) { it.copy(progress = progress) }
            },
            onBlockedCountIncrement = {
                _blockedCount.value += 1
            },
            onDownloadRequested = { url, userAgent, contentDisposition, mimeType ->
                enqueueDownload(url, userAgent, contentDisposition, mimeType)
            },
            onFileChooserRequested = { callback, params ->
                fileChooserHandler?.invoke(callback, params) ?: false
            },
            onScrollDelta = { dy ->
                if (dy > 18 && !_isScrollCollapsed.value) {
                    _isScrollCollapsed.value = true
                } else if (dy < -18 && _isScrollCollapsed.value) {
                    _isScrollCollapsed.value = false
                }
            }
        )

        val newTab = BrowserTab(
            id = tabId,
            title = if (isIncognito) "Private Tab" else "New Tab",
            url = initialUrl,
            isIncognito = isIncognito,
            webView = webView
        )
        _tabs.value = _tabs.value + newTab
        _activeTabIndex.value = _tabs.value.lastIndex
        _isScrollCollapsed.value = false

        if (initialUrl != "about:blank") {
            loadInput(initialUrl)
        }
    }

    fun closeTab(index: Int) {
        val current = _tabs.value
        if (index !in current.indices) return
        current[index].webView?.destroy()
        val updated = current.toMutableList().apply { removeAt(index) }
        if (updated.isEmpty()) {
            _tabs.value = emptyList()
            openNewTab("about:blank", false)
        } else {
            _tabs.value = updated
            _activeTabIndex.value = _activeTabIndex.value.coerceIn(0, updated.lastIndex)
        }
    }

    fun switchTab(index: Int) {
        if (index in _tabs.value.indices) {
            _activeTabIndex.value = index
            _isScrollCollapsed.value = false
            _activeSheet.value = ActiveSheet.NONE
        }
    }

    fun loadInput(rawInput: String) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return
        val resolvedUrl = when {
            trimmed == "about:blank" -> "about:blank"
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> "https://duckduckgo.com/?q=${Uri.encode(trimmed)}"
        }
        val tab = activeTab ?: return
        updateTab(tab.id) { it.copy(url = resolvedUrl) }
        if (resolvedUrl == "about:blank") {
            tab.webView?.loadUrl("about:blank")
        } else {
            tab.webView?.loadUrl(resolvedUrl)
        }
    }

    fun goBack() {
        activeTab?.webView?.let { if (it.canGoBack()) it.goBack() }
    }

    fun goForward() {
        activeTab?.webView?.let { if (it.canGoForward()) it.goForward() }
    }

    fun reloadOrStop() {
        val tab = activeTab ?: return
        if (tab.progress in 1..99) {
            tab.webView?.stopLoading()
        } else {
            tab.webView?.reload()
        }
    }

    fun toggleDesktopMode() {
        val tab = activeTab ?: return
        val next = !tab.isDesktopMode
        tab.webView?.settings?.userAgentString = if (next) {
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
        } else {
            null
        }
        updateTab(tab.id) { it.copy(isDesktopMode = next) }
        tab.webView?.reload()
    }

    fun toggleShield() {
        _shieldEnabled.value = !_shieldEnabled.value
        activeTab?.webView?.reload()
    }

    fun setThemeMode(mode: NeoThemeMode) {
        _themeMode.value = mode
    }

    fun setActiveSheet(sheet: ActiveSheet) {
        _activeSheet.value = sheet
    }

    fun setFindInPageVisible(visible: Boolean) {
        _findInPageVisible.value = visible
        if (!visible) activeTab?.webView?.clearMatches()
    }

    fun findInPage(query: String) {
        activeTab?.webView?.findAllAsync(query)
    }

    fun findNext(forward: Boolean) {
        activeTab?.webView?.findNext(forward)
    }

    fun toggleBookmarkCurrentPage() {
        val tab = activeTab ?: return
        if (!tab.url.startsWith("http")) return
        viewModelScope.launch {
            val existing = bookmarks.value.find { it.url == tab.url }
            if (existing != null) {
                dao.deleteBookmark(existing)
            } else {
                dao.insertBookmark(BookmarkEntity(title = tab.title, url = tab.url))
            }
        }
    }

    fun clearAllBrowsingData() {
        viewModelScope.launch {
            dao.clearHistory()
            CookieManager.getInstance().removeAllCookies(null)
            WebStorage.getInstance().deleteAllData()
            activeTab?.webView?.clearCache(true)
        }
    }

    fun setMusicSource(source: MusicSource) {
        _musicSource.value = source
        loadTrendingMusic()
    }

    fun searchMusic(query: String) {
        musicSearchJob?.cancel()
        val cleanQuery = query.trim()
        if (cleanQuery.length < 2) {
            loadTrendingMusic()
            return
        }
        musicSearchJob = viewModelScope.launch {
            delay(300L)
            _isSearchingMusic.value = true
            try {
                _musicResults.value = musicRepo.search(cleanQuery, _musicSource.value)
            } finally {
                _isSearchingMusic.value = false
            }
        }
    }

    fun loadTrendingMusic() {
        musicSearchJob?.cancel()
        musicSearchJob = viewModelScope.launch {
            _isSearchingMusic.value = true
            try {
                _musicResults.value = musicRepo.getTrending(_musicSource.value)
            } finally {
                _isSearchingMusic.value = false
            }
        }
    }

    private fun enqueueDownload(
        url: String,
        userAgent: String,
        contentDisposition: String,
        mimeType: String
    ) {
        try {
            val ctx = getApplication<Application>()
            val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                setMimeType(mimeType)
                addRequestHeader("User-Agent", userAgent)
                CookieManager.getInstance().getCookie(url)?.let { addRequestHeader("Cookie", it) }
                setTitle(fileName)
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            }
            val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            dm.enqueue(request)
        } catch (_: Exception) {
        }
    }

    private fun updateTab(tabId: String, transform: (BrowserTab) -> BrowserTab) {
        _tabs.value = _tabs.value.map { if (it.id == tabId) transform(it) else it }
    }

    override fun onCleared() {
        _tabs.value.forEach { it.webView?.destroy() }
        playerManager.release()
        super.onCleared()
    }
}
