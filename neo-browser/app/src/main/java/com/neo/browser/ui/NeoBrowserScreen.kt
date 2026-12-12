package com.neo.browser.ui

import android.content.Intent
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.neo.browser.ui.components.LastWavePlayerSheet
import com.neo.browser.ui.components.LiquidGlassBottomNavigation
import com.neo.browser.ui.components.NeoHomeScreen
import com.neo.browser.ui.components.TopEssentialToolbar
import com.neo.browser.ui.theme.NeoThemeMode
import com.neo.browser.viewmodel.ActiveSheet
import com.neo.browser.viewmodel.NeoViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NeoBrowserScreen(viewModel: NeoViewModel) {
    val context = LocalContext.current
    val tabs by viewModel.tabs.collectAsState()
    val activeIndex by viewModel.activeTabIndex.collectAsState()
    val themeMode by viewModel.themeMode.collectAsState()
    val shieldEnabled by viewModel.shieldEnabled.collectAsState()
    val blockedCount by viewModel.blockedCount.collectAsState()
    val isScrollCollapsed by viewModel.isScrollCollapsed.collectAsState()
    val activeSheet by viewModel.activeSheet.collectAsState()
    val findInPageVisible by viewModel.findInPageVisible.collectAsState()

    val playerState by viewModel.playerManager.state.collectAsState()
    val musicSource by viewModel.musicSource.collectAsState()
    val musicResults by viewModel.musicResults.collectAsState()
    val isSearchingMusic by viewModel.isSearchingMusic.collectAsState()

    val bookmarks by viewModel.bookmarks.collectAsState()
    val history by viewModel.history.collectAsState()

    val currentTab = tabs.getOrNull(activeIndex)
    val isHome = currentTab == null || currentTab.url == "about:blank"

    BackHandler(enabled = currentTab?.canGoBack == true) {
        viewModel.goBack()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (isHome) {
            NeoHomeScreen(
                blockedCount = blockedCount,
                isIncognito = currentTab?.isIncognito == true,
                onOpenUrl = { viewModel.loadInput(it) },
                onNewIncognitoTab = { viewModel.openNewTab("about:blank", isIncognito = true) },
                onOpenMusic = { viewModel.setActiveSheet(ActiveSheet.MUSIC_PLAYER) }
            )
        } else {
            currentTab?.webView?.let { webView ->
                AndroidView(
                    factory = {
                        (webView.parent as? ViewGroup)?.removeView(webView)
                        webView
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        // Keep the page viewport above the persistent bottom browser dock.
                        .padding(bottom = if (isHome || !isScrollCollapsed) 126.dp else 0.dp)
                )
            }
        }

        Column(modifier = Modifier.align(Alignment.TopCenter)) {
            TopEssentialToolbar(
                visible = !isHome && isScrollCollapsed,
                url = currentTab?.url ?: "",
                progress = currentTab?.progress ?: 0,
                canGoBack = currentTab?.canGoBack == true,
                shieldEnabled = shieldEnabled,
                onBack = { viewModel.goBack() },
                onReload = { viewModel.reloadOrStop() },
                onExpandBottomBar = { viewModel.setScrollCollapsed(false) },
                onOpenSettings = { viewModel.setActiveSheet(ActiveSheet.SETTINGS) }
            )

            if (findInPageVisible) {
                var findQuery by remember { mutableStateOf("") }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = findQuery,
                        onValueChange = {
                            findQuery = it
                            viewModel.findInPage(it)
                        },
                        placeholder = { Text("Find in page") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { viewModel.findNext(false) }) {
                        Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Previous match")
                    }
                    IconButton(onClick = { viewModel.findNext(true) }) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Next match")
                    }
                    IconButton(onClick = { viewModel.setFindInPageVisible(false) }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close find")
                    }
                }
            }
        }

        Box(modifier = Modifier.align(Alignment.BottomCenter)) {
            LiquidGlassBottomNavigation(
                visible = isHome || !isScrollCollapsed,
                currentUrl = currentTab?.url ?: "about:blank",
                tabCount = tabs.size,
                isMusicPlaying = playerState.isPlaying,
                onNavigateUrl = { viewModel.loadInput(it) },
                onHome = { viewModel.loadInput("about:blank") },
                onOpenTabs = { viewModel.setActiveSheet(ActiveSheet.TABS) },
                onOpenMusic = { viewModel.setActiveSheet(ActiveSheet.MUSIC_PLAYER) },
                onOpenLibrary = { viewModel.setActiveSheet(ActiveSheet.BOOKMARKS_HISTORY) },
                onOpenSettings = { viewModel.setActiveSheet(ActiveSheet.SETTINGS) }
            )
        }

        if (activeSheet != ActiveSheet.NONE) {
            ModalBottomSheet(
                onDismissRequest = { viewModel.setActiveSheet(ActiveSheet.NONE) },
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                when (activeSheet) {
                    ActiveSheet.TABS -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Tabs (${tabs.size})", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = {
                                        viewModel.openNewTab("about:blank", isIncognito = true)
                                        viewModel.setActiveSheet(ActiveSheet.NONE)
                                    }) {
                                        Icon(Icons.Rounded.VisibilityOff, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Private")
                                    }
                                    Button(onClick = {
                                        viewModel.openNewTab("about:blank", isIncognito = false)
                                        viewModel.setActiveSheet(ActiveSheet.NONE)
                                    }) {
                                        Icon(Icons.Rounded.Add, contentDescription = null)
                                        Spacer(Modifier.width(4.dp))
                                        Text("New Tab")
                                    }
                                }
                            }

                            LazyColumn(
                                modifier = Modifier.height(300.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                itemsIndexed(tabs) { idx, tab ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(
                                                if (idx == activeIndex) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                                else MaterialTheme.colorScheme.surfaceVariant
                                            )
                                            .clickable { viewModel.switchTab(idx) }
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = tab.title,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = tab.url,
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(onClick = { viewModel.closeTab(idx) }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Close tab")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    ActiveSheet.MUSIC_PLAYER -> {
                        LastWavePlayerSheet(
                            playerState = playerState,
                            activeSource = musicSource,
                            searchResults = musicResults,
                            isSearching = isSearchingMusic,
                            onSelectSource = { viewModel.setMusicSource(it) },
                            onSearch = { viewModel.searchMusic(it) },
                            onPlayTrack = { track, q -> viewModel.playerManager.playTrack(track, q) },
                            onTogglePlayPause = { viewModel.playerManager.togglePlayPause() },
                            onNext = { viewModel.playerManager.playNext() },
                            onPrevious = { viewModel.playerManager.playPrevious() },
                            onSeek = { viewModel.playerManager.seekTo(it) },
                            onToggleShuffle = { viewModel.playerManager.toggleShuffle() },
                            onToggleRepeat = { viewModel.playerManager.toggleRepeat() }
                        )
                    }

                    ActiveSheet.BOOKMARKS_HISTORY -> {
                        var showHistory by remember { mutableStateOf(false) }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = !showHistory,
                                    onClick = { showHistory = false },
                                    label = { Text("Bookmarks (${bookmarks.size})") }
                                )
                                FilterChip(
                                    selected = showHistory,
                                    onClick = { showHistory = true },
                                    label = { Text("History (${history.size})") }
                                )
                            }

                            LazyColumn(
                                modifier = Modifier.height(320.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!showHistory) {
                                    items(bookmarks) { bm ->
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                                .clickable {
                                                    viewModel.loadInput(bm.url)
                                                    viewModel.setActiveSheet(ActiveSheet.NONE)
                                                }
                                                .padding(12.dp)
                                        ) {
                                            Text(bm.title, fontWeight = FontWeight.Medium, maxLines = 1)
                                            Text(
                                                bm.url,
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                } else {
                                    items(history) { item ->
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                                .clickable {
                                                    viewModel.loadInput(item.url)
                                                    viewModel.setActiveSheet(ActiveSheet.NONE)
                                                }
                                                .padding(12.dp)
                                        ) {
                                            Text(item.title, fontWeight = FontWeight.Medium, maxLines = 1)
                                            Text(
                                                item.url,
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    ActiveSheet.SETTINGS -> {
                        val isSaved = bookmarks.any { it.url == currentTab?.url }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("Browser Tools & Appearance", fontWeight = FontWeight.Bold, fontSize = 18.sp)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                IconButton(onClick = { viewModel.goForward(); viewModel.setActiveSheet(ActiveSheet.NONE) }) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "Forward")
                                }
                                IconButton(onClick = { viewModel.reloadOrStop(); viewModel.setActiveSheet(ActiveSheet.NONE) }) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Reload")
                                }
                                IconButton(onClick = { viewModel.toggleBookmarkCurrentPage() }) {
                                    Icon(
                                        if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                        contentDescription = "Bookmark"
                                    )
                                }
                                IconButton(onClick = {
                                    viewModel.setFindInPageVisible(true)
                                    viewModel.setActiveSheet(ActiveSheet.NONE)
                                }) {
                                    Icon(Icons.Rounded.Search, contentDescription = "Find in page")
                                }
                                IconButton(onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, currentTab?.url ?: "")
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share URL"))
                                }) {
                                    Icon(Icons.Rounded.Share, contentDescription = "Share")
                                }
                            }

                            HorizontalDivider()

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Shield, contentDescription = null)
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text("Neo Shield (Ads, Trackers & Walls)")
                                        Text(
                                            "$blockedCount blocked this session",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(checked = shieldEnabled, onCheckedChange = { viewModel.toggleShield() })
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.DesktopWindows, contentDescription = null)
                                    Spacer(Modifier.width(10.dp))
                                    Text("Desktop Site")
                                }
                                Switch(
                                    checked = currentTab?.isDesktopMode == true,
                                    onCheckedChange = { viewModel.toggleDesktopMode() }
                                )
                            }

                            Text("Theme Mode", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    "Pure Black" to NeoThemeMode.PURE_BLACK,
                                    "Matte Dark" to NeoThemeMode.MATTE_DARK,
                                    "Android Dark" to NeoThemeMode.ANDROID_DYNAMIC_DARK,
                                    "Android Light" to NeoThemeMode.ANDROID_DYNAMIC_LIGHT
                                ).forEach { (label, mode) ->
                                    FilterChip(
                                        selected = themeMode == mode,
                                        onClick = { viewModel.setThemeMode(mode) },
                                        label = { Text(label, fontSize = 11.sp) }
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = { viewModel.clearAllBrowsingData() },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Clear History, Cookies & Cache")
                            }
                        }
                    }

                    ActiveSheet.NONE -> Unit
                }
            }
        }
    }
}
