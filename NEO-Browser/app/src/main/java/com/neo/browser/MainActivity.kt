package com.neo.browser

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.DownloadListener
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID

private val Ink = Color(0xFF080B0D)
private val Panel = Color(0xFF141A1D)
private val Panel2 = Color(0xFF1B2427)
private val Mint = Color(0xFF9ADBC5)
private val Muted = Color(0xFF91A19D)

data class BrowserEntry(val title: String, val url: String)
class BrowserTab(val id: String = UUID.randomUUID().toString(), var title: String = "New tab",
                 var url: String = "https://www.google.com", var webView: WebView? = null,
                 var incognito: Boolean = false)

class MainActivity : ComponentActivity() {
    private var fileCallback: android.webkit.ValueCallback<Array<Uri>>? = null
    private val filePicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        fileCallback?.onReceiveValue(if (uri != null) arrayOf(uri) else null)
        fileCallback = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NeoBrowser(onChooseFile = { callback ->
            fileCallback?.onReceiveValue(null)
            fileCallback = callback
            filePicker.launch("*/*")
        }) }
    }

    override fun onDestroy() {
        fileCallback?.onReceiveValue(null)
        fileCallback = null
        super.onDestroy()
    }
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NeoBrowser(onChooseFile: (android.webkit.ValueCallback<Array<Uri>>) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("neo_browser", Context.MODE_PRIVATE) }
    val history = remember { mutableStateListOf<BrowserEntry>().apply { addAll(readEntries(prefs.getString("history", "[]")!!)) } }
    val bookmarks = remember { mutableStateListOf<BrowserEntry>().apply { addAll(readEntries(prefs.getString("bookmarks", "[]")!!)) } }
    val tabs = remember { mutableStateListOf(BrowserTab()) }
    var activeId by remember { mutableStateOf(tabs.first().id) }
    var address by remember { mutableStateOf("https://www.google.com") }
    var showMenu by remember { mutableStateOf(false) }
    var showTabs by remember { mutableStateOf(false) }
    var showBookmarks by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var pageTitle by remember { mutableStateOf("NEO") }
    var progress by remember { mutableFloatStateOf(0f) }
    var currentUrl by remember { mutableStateOf("https://www.google.com") }
    var incognito by remember { mutableStateOf(false) }
    val active = tabs.firstOrNull { it.id == activeId } ?: tabs.first()
    val webView = active.webView

    fun saveLists() {
        prefs.edit()
            .putString("history", entriesJson(history))
            .putString("bookmarks", entriesJson(bookmarks))
            .apply()
    }
    fun navigate(raw: String) {
        val input = raw.trim()
        if (input.isBlank()) return
        val target = when {
            input.startsWith("https://") || input.startsWith("http://") -> input
            input.contains(".") && !input.contains(" ") -> "https://$input"
            else -> "https://www.google.com/search?q=" + URLEncoder.encode(input, "UTF-8")
        }
        address = target
        active.url = target
        active.webView?.loadUrl(target) ?: run { currentUrl = target }
    }
    fun newTab(private: Boolean = false) {
        val tab = BrowserTab(incognito = private)
        tabs.add(tab)
        activeId = tab.id
        address = tab.url
        incognito = private
    }
    fun closeTab(tab: BrowserTab) {
        tab.webView?.apply { stopLoading(); loadUrl("about:blank"); destroy() }
        tabs.remove(tab)
        if (tabs.isEmpty()) tabs.add(BrowserTab())
        if (activeId == tab.id) activeId = tabs.last().id
        address = tabs.first { it.id == activeId }.url
    }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Ink, surface = Panel, primary = Mint, onPrimary = Ink,
        onBackground = Color.White, onSurface = Color.White, secondary = Muted
    )) {
        Column(Modifier.fillMaxSize().background(Ink)) {
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("N", color = Mint, fontSize = 24.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.width(8.dp))
                Text("NEO", color = Color.White, fontWeight = FontWeight.Bold, letterSpacing = 3.sp, fontSize = 17.sp)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { showTabs = true }) {
                    BadgedBox(badge = { Badge { Text(tabs.size.toString()) } }) {
                        Icon(Icons.Default.Tab, contentDescription = "Tabs", tint = Color.White)
                    }
                }
                IconButton(onClick = { showMenu = true }) { Icon(Icons.Default.MoreVert, null, tint = Color.White) }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false },
                    modifier = Modifier.background(Panel)) {
                    DropdownMenuItem(text = { Text("New tab") }, onClick = { newTab(false); showMenu = false }, leadingIcon = { Icon(Icons.Default.Add, null) })
                    DropdownMenuItem(text = { Text("New private tab") }, onClick = { newTab(true); showMenu = false }, leadingIcon = { Icon(Icons.Default.VisibilityOff, null) })
                    DropdownMenuItem(text = { Text("Bookmarks") }, onClick = { showBookmarks = true; showMenu = false }, leadingIcon = { Icon(Icons.Default.Bookmarks, null) })
                    DropdownMenuItem(text = { Text("History") }, onClick = { showHistory = true; showMenu = false }, leadingIcon = { Icon(Icons.Default.History, null) })
                    DropdownMenuItem(text = { Text("Share page") }, onClick = {
                        runCatching {
                            val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, currentUrl) }
                            context.startActivity(Intent.createChooser(send, "Share page"))
                        }; showMenu = false
                    }, leadingIcon = { Icon(Icons.Default.Share, null) })
                    DropdownMenuItem(text = { Text("Clear browsing data") }, onClick = {
                        history.clear(); saveLists()
                        CookieManager.getInstance().removeAllCookies(null)
                        WebView(context).apply { clearCache(true); clearHistory(); destroy() }
                        showMenu = false
                    }, leadingIcon = { Icon(Icons.Default.DeleteSweep, null) })
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(18.dp))
                    .background(Panel2).border(1.dp, Color.White.copy(alpha = .08f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Search, null, tint = Muted, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                BasicTextField(
                    value = address, onValueChange = { address = it }, singleLine = true,
                    modifier = Modifier.weight(1f),
                    textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { navigate(address) }),
                    decorationBox = { inner ->
                        if (address.isEmpty()) Text("Search or enter address", color = Muted, fontSize = 14.sp)
                        inner()
                    }
                )
                IconButton(onClick = { navigate(address) }, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Default.ArrowForward, null, tint = Mint, modifier = Modifier.size(19.dp))
                }
            }
            if (loading) LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(2.dp), color = Mint, trackColor = Ink)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                key(active.id) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            (active.webView ?: WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.loadsImagesAutomatically = true
                                settings.javaScriptCanOpenWindowsAutomatically = false
                                settings.setSupportMultipleWindows(false)
                                settings.mediaPlaybackRequiresUserGesture = true
                                settings.allowFileAccess = false
                                settings.allowContentAccess = true
                                if (active.incognito) {
                                    settings.cacheMode = android.webkit.WebSettings.LOAD_NO_CACHE
                                    CookieManager.getInstance().setAcceptCookie(false)
                                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                                }
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                        val uri = request?.url ?: return false
                                        return if (uri.scheme == "http" || uri.scheme == "https") false else {
                                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                                            true
                                        }
                                    }
                                    override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                        loading = true
                                        url?.let { currentUrl = it; address = it; active.url = it }
                                    }
                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        loading = false
                                        url?.let {
                                            currentUrl = it; active.url = it
                                            val title = view?.title ?: it
                                            active.title = title; pageTitle = title
                                            if (!active.incognito) {
                                                history.add(0, BrowserEntry(title, it))
                                                while (history.size > 300) history.removeAt(history.lastIndex)
                                                saveLists()
                                            }
                                        }
                                    }
                                }
                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        progress = newProgress / 100f
                                        loading = newProgress < 100
                                    }
                                    override fun onReceivedTitle(view: WebView?, title: String?) {
                                        title?.let { active.title = it; pageTitle = it }
                                    }
                                    override fun onShowFileChooser(
                                        webView: WebView?, filePathCallback: android.webkit.ValueCallback<Array<Uri>>?,
                                        fileChooserParams: FileChooserParams?
                                    ): Boolean {
                                        if (filePathCallback == null) return false
                                        onChooseFile(filePathCallback)
                                        return true
                                    }
                                }
                                setDownloadListener(DownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                                    runCatching {
                                        val request = DownloadManager.Request(Uri.parse(url))
                                            .setMimeType(mimeType)
                                            .addRequestHeader("User-Agent", userAgent)
                                            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                                            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,
                                                android.webkit.URLUtil.guessFileName(url, contentDisposition, mimeType))
                                        (ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
                                    }
                                })
                            }.also { active.webView = it; it.loadUrl(active.url) })
                        },
                        update = { }
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF202B2D), Color(0xFF101719))))
                    .border(1.dp, Color.White.copy(alpha = .10f), RoundedCornerShape(24.dp))
                    .padding(vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                NavAction(Icons.Default.ArrowBack, "Back") { active.webView?.goBack() }
                NavAction(Icons.Default.ArrowForward, "Forward") { active.webView?.goForward() }
                NavAction(Icons.Default.Home, "Home") { navigate("https://www.google.com") }
                NavAction(Icons.Default.BookmarkAdd, "Save") {
                    if (bookmarks.none { it.url == currentUrl }) {
                        bookmarks.add(0, BrowserEntry(pageTitle, currentUrl)); saveLists()
                    }
                }
                NavAction(Icons.Default.Refresh, "Reload") { active.webView?.reload() }
            }
            Spacer(Modifier.height(4.dp))
        }
        if (showTabs) {
            ModalBottomSheet(onDismissRequest = { showTabs = false }, containerColor = Panel) {
                Text("Your tabs", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(20.dp))
                LazyColumn {
                    items(tabs, key = { it.id }) { tab ->
                        Row(Modifier.fillMaxWidth().clickable {
                            activeId = tab.id; address = tab.url; incognito = tab.incognito; showTabs = false
                        }.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (tab.incognito) Icons.Default.VisibilityOff else Icons.Default.Language, null, tint = Mint)
                            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(tab.title, color = Color.White, maxLines = 1)
                                Text(tab.url, color = Muted, fontSize = 11.sp, maxLines = 1)
                            }
                            IconButton(onClick = { closeTab(tab) }) { Icon(Icons.Default.Close, null, tint = Muted) }
                        }
                    }
                }
                Button(onClick = { newTab(); showTabs = false }, modifier = Modifier.fillMaxWidth().padding(16.dp)) { Text("New tab") }
            }
        }
        if (showBookmarks || showHistory) {
            val list = if (showBookmarks) bookmarks else history
            ModalBottomSheet(onDismissRequest = { showBookmarks = false; showHistory = false }, containerColor = Panel) {
                Text(if (showBookmarks) "Bookmarks" else "History", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(20.dp))
                if (list.isEmpty()) Text("Nothing here yet.", color = Muted, modifier = Modifier.padding(20.dp))
                LazyColumn {
                    items(list.toList()) { entry ->
                        Column(Modifier.fillMaxWidth().clickable {
                            address = entry.url; navigate(entry.url); showBookmarks = false; showHistory = false
                        }.padding(horizontal = 20.dp, vertical = 12.dp)) {
                            Text(entry.title, color = Color.White, maxLines = 1)
                            Text(entry.url, color = Muted, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(CircleShape).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 5.dp)) {
        Icon(icon, contentDescription = label, tint = Mint, modifier = Modifier.size(21.dp))
        Text(label, color = Muted, fontSize = 9.sp)
    }
}

private fun readEntries(raw: String): List<BrowserEntry> = runCatching {
    val a = JSONArray(raw)
    (0 until a.length()).map { i -> a.getJSONObject(i).let { BrowserEntry(it.optString("title"), it.optString("url")) } }
}.getOrDefault(emptyList())

private fun entriesJson(entries: List<BrowserEntry>): String {
    val a = JSONArray()
    entries.forEach { e -> a.put(JSONObject().put("title", e.title).put("url", e.url)) }
    return a.toString()
}
