package com.example.ui.browser

import android.annotation.SuppressLint
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.BookmarkEntity
import com.example.data.local.BrowserSettings
import com.example.data.local.HistoryEntity
import com.example.ui.BrowserTab
import com.example.ui.HOME_URL
import com.example.ui.VeloceViewModel
import com.example.ui.theme.AmberTurbo
import com.example.ui.theme.CobaltBoost
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldShield
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserScreen(
    viewModel: VeloceViewModel,
    webViewPool: WebViewPool,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val activeTabId by viewModel.activeTabId.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val totalAdsBlocked by viewModel.totalAdsBlocked.collectAsStateWithLifecycle()
    val streamPlayerUrl by viewModel.activeStreamPlayerUrl.collectAsStateWithLifecycle()

    val activeTab = tabs.find { it.id == activeTabId } ?: tabs.first()
    val isCurrentBookmarked = bookmarks.any { it.url == activeTab.url }

    var showTabsSheet by remember { mutableStateOf(false) }
    var showLibrarySheet by remember { mutableStateOf(false) }
    var showStreamDialog by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }

    val focusManager = LocalFocusManager.current
    var omniboxText by remember(activeTab.id, activeTab.url) {
        mutableStateOf(if (activeTab.isHome) "" else activeTab.url)
    }

    LaunchedEffect(tabs) {
        webViewPool.pruneClosedTabs(tabs.map { it.id }.toSet())
    }

    if (!activeTab.isHome && activeTab.canGoBack) {
        BackHandler {
            viewModel.triggerBack()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Sleek Omnibox Toolbar
        Surface(
            tonalElevation = 3.dp,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { viewModel.goHomeInActiveTab() },
                        modifier = Modifier.testTag("browser_home_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Home,
                            contentDescription = "Beranda",
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    // Search / URL Omnibox Pill
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (activeTab.isIncognito) AmberTurbo.copy(alpha = 0.6f)
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = when {
                                    activeTab.isIncognito -> Icons.Filled.VisibilityOff
                                    activeTab.url.startsWith("https://") -> Icons.Filled.Lock
                                    else -> Icons.Filled.Search
                                },
                                contentDescription = "Status Keamanan",
                                tint = when {
                                    activeTab.isIncognito -> AmberTurbo
                                    activeTab.url.startsWith("https://") -> EmeraldShield
                                    else -> MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                if (omniboxText.isEmpty()) {
                                    Text(
                                        text = "Cari Google atau URL...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = omniboxText,
                                    onValueChange = { omniboxText = it },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                    keyboardActions = KeyboardActions(
                                        onGo = {
                                            focusManager.clearFocus()
                                            viewModel.openUrlInActiveTab(omniboxText)
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("omnibox_input")
                                )
                            }

                            if (settings.adBlockEnabled && activeTab.blockedAdsOnPage > 0) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.tertiaryContainer
                                ) {
                                    Text(
                                        text = "${activeTab.blockedAdsOnPage}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                            }

                            if (!activeTab.isHome) {
                                IconButton(
                                    onClick = { viewModel.triggerReloadOrStop() }
                                ) {
                                    Icon(
                                        imageVector = if (activeTab.isLoading) Icons.Filled.Close else Icons.Filled.Refresh,
                                        contentDescription = if (activeTab.isLoading) "Hentikan" else "Muat ulang",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Tabs Count Button
                    IconButton(
                        onClick = { showTabsSheet = true },
                        modifier = Modifier.testTag("tabs_button")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                        ) {
                            Text(
                                text = tabs.size.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    // Overflow Menu
                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.testTag("browser_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = "Menu Browser"
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            if (!activeTab.isHome) {
                                DropdownMenuItem(
                                    text = { Text(if (isCurrentBookmarked) "Hapus Bookmark" else "Simpan Bookmark") },
                                    leadingIcon = {
                                        Icon(
                                            if (isCurrentBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        viewModel.toggleBookmarkCurrentPage()
                                        onShowMessage(if (isCurrentBookmarked) "Bookmark dihapus" else "Tersimpan ke Bookmark")
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Ringkas dengan AI") },
                                    leadingIcon = { Icon(Icons.Filled.AutoAwesome, contentDescription = null) },
                                    onClick = {
                                        menuExpanded = false
                                        viewModel.summarizeCurrentPageInAi()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Bookmark & Riwayat") },
                                leadingIcon = { Icon(Icons.Filled.History, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    showLibrarySheet = true
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(if (settings.liveStreamBoostEnabled) "Live Boost: AKTIF" else "Live Boost: NONAKTIF")
                                },
                                leadingIcon = { Icon(Icons.Filled.Bolt, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    viewModel.setLiveStreamBoost(!settings.liveStreamBoostEnabled)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Buka Pemutar Live Stream") },
                                leadingIcon = { Icon(Icons.Filled.PlayArrow, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    showStreamDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(if (settings.desktopMode) "Mode Situs Seluler" else "Mode Situs Desktop")
                                },
                                leadingIcon = { Icon(Icons.Filled.Computer, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    viewModel.setDesktopMode(!settings.desktopMode)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Tab Privat Baru") },
                                leadingIcon = { Icon(Icons.Filled.VisibilityOff, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    viewModel.openNewTab(HOME_URL, incognito = true)
                                }
                            )
                        }
                    }
                }

                if (activeTab.isLoading && !activeTab.isHome) {
                    LinearProgressIndicator(
                        progress = { (activeTab.progress / 100f).coerceIn(0.05f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp),
                        color = ElectricCyan
                    )
                }
            }
        }

        // Live Stream Boost Detected Banner
        AnimatedVisibility(
            visible = !activeTab.isHome && activeTab.detectedStreams.isNotEmpty() && settings.liveStreamBoostEnabled
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = AmberTurbo,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Stream terdeteksi (${activeTab.detectedStreams.size})",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = {
                                viewModel.launchStreamPlayer(activeTab.detectedStreams.first())
                            }
                        ) {
                            Text("Boost Play")
                        }
                        TextButton(
                            onClick = {
                                viewModel.startDownload(activeTab.detectedStreams.first())
                                onShowMessage("Mengunduh media dengan Boost Multi-Thread")
                            }
                        ) {
                            Text("Unduh")
                        }
                    }
                }
            }
        }

        // Main Content: Speed Dial Home OR Live WebView
        Box(modifier = Modifier.weight(1f)) {
            if (activeTab.isHome) {
                SpeedDialHomeView(
                    settings = settings,
                    bookmarks = bookmarks,
                    totalAdsBlocked = totalAdsBlocked,
                    onSearchOrUrl = { viewModel.openUrlInActiveTab(it) },
                    onOpenStreamDialog = { showStreamDialog = true },
                    onSummarizeAi = { viewModel.summarizeCurrentPageInAi() },
                    onDeleteBookmark = { viewModel.deleteBookmark(it) }
                )
            } else {
                VeloceWebViewContainer(
                    tab = activeTab,
                    settings = settings,
                    pool = webViewPool,
                    networkClient = viewModel.networkClient,
                    onPageStarted = viewModel::onWebPageStarted,
                    onPageProgress = viewModel::onWebPageProgress,
                    onPageFinished = viewModel::onWebPageFinished,
                    onAdBlocked = viewModel::onAdBlocked,
                    onStreamDetected = viewModel::onStreamDetected,
                    onDownloadRequested = { dlUrl, disp, mime ->
                        viewModel.startDownload(dlUrl, disp, mime)
                        onShowMessage("Unduhan Boost dimulai (${settings.downloadThreads} thread)")
                    },
                    onConsumePendingLoad = viewModel::consumePendingLoad,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Subtle Web Navigation Control Bar when browsing web pages
        AnimatedVisibility(visible = !activeTab.isHome) {
            Surface(
                tonalElevation = 2.dp,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { viewModel.triggerBack() },
                        enabled = activeTab.canGoBack
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                    IconButton(
                        onClick = { viewModel.triggerForward() },
                        enabled = activeTab.canGoForward
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Maju")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            tint = if (settings.adBlockEnabled) EmeraldShield else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${settings.dnsPreset.displayName} • ${activeTab.blockedAdsOnPage} diblokir",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { viewModel.toggleBookmarkCurrentPage() }) {
                        Icon(
                            imageVector = if (isCurrentBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                            contentDescription = "Bookmark",
                            tint = if (isCurrentBookmarked) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showTabsSheet) {
        ModalBottomSheet(onDismissRequest = { showTabsSheet = false }) {
            TabsSwitcherSheet(
                tabs = tabs,
                activeTabId = activeTab.id,
                onSelectTab = {
                    viewModel.switchTab(it)
                    showTabsSheet = false
                },
                onCloseTab = { viewModel.closeTab(it) },
                onNewTab = { incognito ->
                    viewModel.openNewTab(HOME_URL, incognito = incognito)
                    showTabsSheet = false
                }
            )
        }
    }

    if (showLibrarySheet) {
        ModalBottomSheet(onDismissRequest = { showLibrarySheet = false }) {
            LibrarySheet(
                bookmarks = bookmarks,
                history = history,
                onOpenUrl = {
                    viewModel.openUrlInActiveTab(it)
                    showLibrarySheet = false
                },
                onDeleteBookmark = viewModel::deleteBookmark,
                onClearHistory = viewModel::clearHistory
            )
        }
    }

    if (showStreamDialog) {
        LaunchStreamDialog(
            detectedStreams = activeTab.detectedStreams,
            onDismiss = { showStreamDialog = false },
            onLaunch = { url ->
                showStreamDialog = false
                viewModel.launchStreamPlayer(url)
            }
        )
    }

    if (!streamPlayerUrl.isNullOrBlank()) {
        LiveStreamBoostPlayerDialog(
            streamUrl = streamPlayerUrl!!,
            dnsLabel = settings.dnsPreset.displayName,
            onDownload = {
                viewModel.startDownload(streamPlayerUrl!!)
                onShowMessage("Mengunduh stream ke Download Manager")
            },
            onClose = { viewModel.closeStreamPlayer() }
        )
    }
}

@Composable
private fun SpeedDialHomeView(
    settings: BrowserSettings,
    bookmarks: List<BookmarkEntity>,
    totalAdsBlocked: Int,
    onSearchOrUrl: (String) -> Unit,
    onOpenStreamDialog: () -> Unit,
    onSummarizeAi: () -> Unit,
    onDeleteBookmark: (Long) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val focusManager = LocalFocusManager.current

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Hero Speed Canvas Banner
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(148.dp)
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val grad = Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFF0A1628),
                                    Color(0xFF0E2547),
                                    Color(0xFF071526)
                                )
                            )
                            drawRect(grad)
                            for (i in 0..8) {
                                val y = size.height * (0.2f + i * 0.09f)
                                drawLine(
                                    color = ElectricCyan.copy(alpha = 0.08f + i * 0.015f),
                                    start = Offset(0f, y),
                                    end = Offset(size.width, y - 34f),
                                    strokeWidth = 2f
                                )
                            }
                            drawCircle(
                                color = CobaltBoost.copy(alpha = 0.22f),
                                radius = size.height * 0.65f,
                                center = Offset(size.width * 0.88f, size.height * 0.22f)
                            )
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "VELOCE",
                                        style = MaterialTheme.typography.displaySmall,
                                        color = Color(0xFFF0F6FC)
                                    )
                                    Text(
                                        text = "Browser Ringan • Server Google • Boost Engine",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ElectricCyan
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = ElectricCyan.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f))
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Bolt,
                                        contentDescription = null,
                                        tint = ElectricCyan,
                                        modifier = Modifier.padding(10.dp).size(24.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TelemetryPill(
                                    label = settings.dnsPreset.displayName,
                                    color = ElectricCyan
                                )
                                TelemetryPill(
                                    label = if (settings.adBlockEnabled) "AdBlock ($totalAdsBlocked)" else "AdBlock Off",
                                    color = EmeraldShield
                                )
                                TelemetryPill(
                                    label = "${settings.downloadThreads}x DL Boost",
                                    color = AmberTurbo
                                )
                                if (settings.proxyEnabled && settings.proxyHost.isNotBlank()) {
                                    TelemetryPill(
                                        label = "Proxy ${settings.proxyMode.label}",
                                        color = CobaltBoost
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Google Search Input Card
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Cari dengan Google atau ketik alamat web...") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailingIcon = {
                        if (query.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    focusManager.clearFocus()
                                    onSearchOrUrl(query)
                                }
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Cari")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            focusManager.clearFocus()
                            if (query.isNotBlank()) onSearchOrUrl(query)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_google_search_input")
                )
            }

            // Quick Boost Actions Row
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AssistChip(
                        onClick = { onSearchOrUrl("https://www.google.com") },
                        label = { Text("Google Search") },
                        leadingIcon = { Icon(Icons.Filled.Public, null, modifier = Modifier.size(18.dp)) }
                    )
                    AssistChip(
                        onClick = onOpenStreamDialog,
                        label = { Text("Live Stream Boost") },
                        leadingIcon = { Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp)) }
                    )
                    AssistChip(
                        onClick = onSummarizeAi,
                        label = { Text("AI Multi-Fungsi") },
                        leadingIcon = { Icon(Icons.Filled.AutoAwesome, null, modifier = Modifier.size(18.dp)) }
                    )
                    AssistChip(
                        onClick = { onSearchOrUrl("https://speed.cloudflare.com") },
                        label = { Text("Cek Speed 1.1.1.1") },
                        leadingIcon = { Icon(Icons.Filled.Speed, null, modifier = Modifier.size(18.dp)) }
                    )
                }
            }

            // Speed Dial Bookmarks Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Akses Cepat",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "${bookmarks.size} tersimpan",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Bookmarks Grid
            item {
                val rows = (bookmarks.size + 1) / 2
                val gridHeight = (rows * 88).coerceAtLeast(88).dp
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(gridHeight),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    userScrollEnabled = false
                ) {
                    items(bookmarks, key = { it.id }) { item ->
                        Card(
                            onClick = { onSearchOrUrl(item.url) },
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer)
                                ) {
                                    Text(
                                        text = item.title.take(1).uppercase(),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.category,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteBookmark(item.id) }
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Hapus bookmark",
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryPill(label: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.4f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun TabsSwitcherSheet(
    tabs: List<BrowserTab>,
    activeTabId: String,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = "Tab Terbuka (${tabs.size})", style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onNewTab(true) }) {
                    Icon(Icons.Filled.VisibilityOff, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Privat")
                }
                Button(onClick = { onNewTab(false) }) {
                    Icon(Icons.Filled.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Tab Baru")
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(tabs, key = { it.id }) { tab ->
                val selected = tab.id == activeTabId
                Card(
                    onClick = { onSelectTab(tab.id) },
                    colors = CardDefaults.cardColors(
                        containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant
                    ),
                    border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (tab.isIncognito) Icons.Filled.VisibilityOff else Icons.Filled.Public,
                            contentDescription = null,
                            tint = if (tab.isIncognito) AmberTurbo else MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tab.title.ifBlank { "Tab Baru" },
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (tab.isHome) "Beranda Veloce" else tab.url,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { onCloseTab(tab.id) }) {
                            Icon(Icons.Filled.Close, contentDescription = "Tutup tab")
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun LibrarySheet(
    bookmarks: List<BookmarkEntity>,
    history: List<HistoryEntity>,
    onOpenUrl: (String) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onClearHistory: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(0) }
    val timeFormatter = remember { SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (selectedTab == 0) {
                Button(onClick = { selectedTab = 0 }, modifier = Modifier.weight(1f)) {
                    Text("Bookmark (${bookmarks.size})")
                }
                OutlinedButton(onClick = { selectedTab = 1 }, modifier = Modifier.weight(1f)) {
                    Text("Riwayat (${history.size})")
                }
            } else {
                OutlinedButton(onClick = { selectedTab = 0 }, modifier = Modifier.weight(1f)) {
                    Text("Bookmark (${bookmarks.size})")
                }
                Button(onClick = { selectedTab = 1 }, modifier = Modifier.weight(1f)) {
                    Text("Riwayat (${history.size})")
                }
            }
        }

        if (selectedTab == 1 && history.isNotEmpty()) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onClearHistory) {
                    Icon(Icons.Filled.DeleteOutline, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Bersihkan Riwayat")
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .height(300.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (selectedTab == 0) {
                items(bookmarks, key = { it.id }) { bm ->
                    Card(
                        onClick = { onOpenUrl(bm.url) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(bm.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(bm.url, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { onDeleteBookmark(bm.id) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "Hapus")
                            }
                        }
                    }
                }
            } else {
                if (history.isEmpty()) {
                    item {
                        Text(
                            text = "Belum ada riwayat penjelajahan.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    items(history, key = { it.id }) { item ->
                        Card(
                            onClick = { onOpenUrl(item.url) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                                Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${timeFormatter.format(Date(item.visitedAt))} • ${item.url}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun LaunchStreamDialog(
    detectedStreams: List<String>,
    onDismiss: () -> Unit,
    onLaunch: (String) -> Unit
) {
    var streamUrl by remember {
        mutableStateOf(
            detectedStreams.firstOrNull()
                ?: "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4"
        )
    }
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Bolt, contentDescription = null, tint = AmberTurbo)
                    Spacer(Modifier.width(8.dp))
                    Text("Live Stream Mode Boost", style = MaterialTheme.typography.titleLarge)
                }
                Text(
                    text = "Putar tautan stream HLS (.m3u8) atau MP4 langsung dengan akselerasi hardware & layar tetap menyala.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = streamUrl,
                    onValueChange = { streamUrl = it },
                    label = { Text("URL Stream (.m3u8 / .mp4)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (detectedStreams.isNotEmpty()) {
                    Text("Terdeteksi di halaman:", style = MaterialTheme.typography.labelMedium)
                    detectedStreams.take(3).forEach { found ->
                        FilledTonalButton(
                            onClick = { streamUrl = found },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(found, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Batal") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { if (streamUrl.isNotBlank()) onLaunch(streamUrl.trim()) }
                    ) {
                        Text("Putar Boost")
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun LiveStreamBoostPlayerDialog(
    streamUrl: String,
    dnsLabel: String,
    onDownload: () -> Unit,
    onClose: () -> Unit
) {
    var playbackRate by remember { mutableStateOf(1.0f) }
    var playerWebView by remember { mutableStateOf<WebView?>(null) }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler { onClose() }
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF050A14)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(onClick = onClose) {
                            Icon(Icons.Filled.Close, contentDescription = "Tutup Player", tint = Color.White)
                        }
                        Column {
                            Text(
                                text = "LIVE STREAM BOOST PLAYER",
                                style = MaterialTheme.typography.titleSmall,
                                color = ElectricCyan,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "HW Accel • $dnsLabel • Speed ${playbackRate}x",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    }
                    FilledTonalButton(onClick = onDownload) {
                        Text("Unduh")
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                keepScreenOn = true
                                setLayerType(View.LAYER_TYPE_HARDWARE, null)
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.mediaPlaybackRequiresUserGesture = false
                                webChromeClient = WebChromeClient()
                                webViewClient = WebViewClient()
                                val html = buildStreamPlayerHtml(streamUrl)
                                loadDataWithBaseURL("https://veloce.local/", html, "text/html", "utf-8", null)
                                playerWebView = this
                            }
                        }
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(1.0f, 1.25f, 1.5f, 2.0f).forEach { rate ->
                        val selected = playbackRate == rate
                        AssistChip(
                            onClick = {
                                playbackRate = rate
                                playerWebView?.evaluateJavascript(
                                    "var v=document.getElementById('v');if(v){v.playbackRate=$rate;}",
                                    null
                                )
                            },
                            label = { Text("${rate}x") },
                            border = if (selected) BorderStroke(1.5.dp, ElectricCyan) else null,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun buildStreamPlayerHtml(url: String): String {
    val safeUrl = url.replace("\"", "&quot;")
    return """
<!DOCTYPE html>
<html>
<head>
<meta name="viewport" content="width=device-width,initial-scale=1.0">
<style>
  html,body { margin:0; padding:0; width:100%; height:100%; background:#050A14; display:flex; align-items:center; justify-content:center; }
  video { width:100%; max-height:100%; background:#000; }
</style>
</head>
<body>
  <video id="v" controls autoplay playsinline preload="auto" src="$safeUrl"></video>
</body>
</html>
    """.trimIndent()
}
