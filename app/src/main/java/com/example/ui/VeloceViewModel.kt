package com.example.ui

import android.app.Application
import android.content.Intent
import android.util.Patterns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiImageState
import com.example.ai.AiRepository
import com.example.ai.AiStreamState
import com.example.ai.AiToolMode
import com.example.ai.PlaceholderAiRepository
import com.example.data.local.BookmarkEntity
import com.example.data.local.BrowserDatabase
import com.example.data.local.BrowserSettings
import com.example.data.local.DnsPreset
import com.example.data.local.DownloadEntity
import com.example.data.local.HistoryEntity
import com.example.data.local.ProxyMode
import com.example.data.local.SettingsStore
import com.example.data.local.ThemeMode
import com.example.download.BoostDownloadManager
import com.example.network.NetworkBenchmarkResult
import com.example.network.VeloceNetworkClient
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.URLEncoder
import java.util.UUID

enum class MainNavDestination {
    BROWSER,
    DOWNLOADS,
    NETWORK,
    AI_STUDIO
}

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "Veloce Beranda",
    val url: String = HOME_URL,
    val isIncognito: Boolean = false,
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val blockedAdsOnPage: Int = 0,
    val detectedStreams: List<String> = emptyList(),
    val reloadSignal: Int = 0,
    val stopSignal: Int = 0,
    val backSignal: Int = 0,
    val forwardSignal: Int = 0,
    val pendingLoadUrl: String? = null
) {
    val isHome: Boolean get() = url == HOME_URL
}

const val HOME_URL = "veloce://home"

class VeloceViewModel(application: Application) : AndroidViewModel(application) {
    private val db = BrowserDatabase.getInstance(application)
    private val bookmarkDao = db.bookmarkDao()
    private val historyDao = db.historyDao()
    private val downloadDao = db.downloadDao()

    val settingsStore = SettingsStore(application)
    val networkClient = VeloceNetworkClient()
    val downloadManager = BoostDownloadManager(application, downloadDao, networkClient)
    val aiRepository: AiRepository = PlaceholderAiRepository()

    val settings: StateFlow<BrowserSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, BrowserSettings())

    val bookmarks: StateFlow<List<BookmarkEntity>> = bookmarkDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val history: StateFlow<List<HistoryEntity>> = historyDao.observeRecent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloads: StateFlow<List<DownloadEntity>> = downloadManager.downloadsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeNav = MutableStateFlow(MainNavDestination.BROWSER)
    val activeNav: StateFlow<MainNavDestination> = _activeNav.asStateFlow()

    private val _tabs = MutableStateFlow(listOf(BrowserTab()))
    val tabs: StateFlow<List<BrowserTab>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow(_tabs.value.first().id)
    val activeTabId: StateFlow<String> = _activeTabId.asStateFlow()

    private val _totalAdsBlocked = MutableStateFlow(0)
    val totalAdsBlocked: StateFlow<Int> = _totalAdsBlocked.asStateFlow()

    private val _activeStreamPlayerUrl = MutableStateFlow<String?>(null)
    val activeStreamPlayerUrl: StateFlow<String?> = _activeStreamPlayerUrl.asStateFlow()

    private val _benchmarkResult = MutableStateFlow<NetworkBenchmarkResult?>(null)
    val benchmarkResult: StateFlow<NetworkBenchmarkResult?> = _benchmarkResult.asStateFlow()

    private val _isBenchmarkRunning = MutableStateFlow(false)
    val isBenchmarkRunning: StateFlow<Boolean> = _isBenchmarkRunning.asStateFlow()

    // AI Studio State
    private val _aiMode = MutableStateFlow(AiToolMode.ASSISTANT)
    val aiMode: StateFlow<AiToolMode> = _aiMode.asStateFlow()

    private val _aiStreamState = MutableStateFlow<AiStreamState>(AiStreamState.Idle)
    val aiStreamState: StateFlow<AiStreamState> = _aiStreamState.asStateFlow()

    private val _aiImageState = MutableStateFlow<AiImageState>(AiImageState.Idle)
    val aiImageState: StateFlow<AiImageState> = _aiImageState.asStateFlow()

    private var aiJob: Job? = null

    init {
        viewModelScope.launch {
            settings.collectLatest { updated ->
                networkClient.updateSettings(updated)
            }
        }
        viewModelScope.launch {
            if (bookmarkDao.count() == 0) {
                val defaults = listOf(
                    BookmarkEntity(title = "Google", url = "https://www.google.com", category = "Cari"),
                    BookmarkEntity(title = "YouTube Live", url = "https://www.youtube.com/live", category = "Stream"),
                    BookmarkEntity(title = "GitHub", url = "https://github.com", category = "Code"),
                    BookmarkEntity(title = "Speed Test", url = "https://speed.cloudflare.com", category = "Jaringan"),
                    BookmarkEntity(title = "Wikipedia", url = "https://id.wikipedia.org", category = "Referensi")
                )
                defaults.forEach { bookmarkDao.insert(it) }
            }
        }
    }

    fun selectNav(destination: MainNavDestination) {
        _activeNav.value = destination
    }

    fun activeTab(): BrowserTab {
        val currentId = _activeTabId.value
        return _tabs.value.find { it.id == currentId } ?: _tabs.value.first()
    }

    fun openUrlInActiveTab(rawInput: String) {
        val resolved = normalizeInputToUrl(rawInput)
        val tabId = _activeTabId.value
        _tabs.update { list ->
            list.map { tab ->
                if (tab.id == tabId) {
                    tab.copy(
                        url = resolved,
                        pendingLoadUrl = resolved,
                        blockedAdsOnPage = 0,
                        detectedStreams = emptyList()
                    )
                } else {
                    tab
                }
            }
        }
        _activeNav.value = MainNavDestination.BROWSER
        val host = runCatching { android.net.Uri.parse(resolved).host }.getOrNull()
        if (!host.isNullOrBlank()) {
            viewModelScope.launch { networkClient.prefetchHost(host) }
        }
    }

    fun openNewTab(url: String = HOME_URL, incognito: Boolean = false) {
        val resolved = if (url == HOME_URL) HOME_URL else normalizeInputToUrl(url)
        val newTab = BrowserTab(
            title = if (incognito) "Tab Privat" else "Veloce Beranda",
            url = resolved,
            isIncognito = incognito,
            pendingLoadUrl = if (resolved == HOME_URL) null else resolved
        )
        _tabs.update { it + newTab }
        _activeTabId.value = newTab.id
        _activeNav.value = MainNavDestination.BROWSER
    }

    fun switchTab(tabId: String) {
        if (_tabs.value.any { it.id == tabId }) {
            _activeTabId.value = tabId
        }
    }

    fun closeTab(tabId: String) {
        val current = _tabs.value
        if (current.size <= 1) {
            _tabs.value = listOf(BrowserTab())
            _activeTabId.value = _tabs.value.first().id
            return
        }
        val filtered = current.filterNot { it.id == tabId }
        _tabs.value = filtered
        if (_activeTabId.value == tabId) {
            _activeTabId.value = filtered.last().id
        }
    }

    fun goHomeInActiveTab() {
        val tabId = _activeTabId.value
        _tabs.update { list ->
            list.map {
                if (it.id == tabId) {
                    it.copy(
                        url = HOME_URL,
                        title = if (it.isIncognito) "Tab Privat" else "Veloce Beranda",
                        isLoading = false,
                        progress = 0,
                        pendingLoadUrl = null,
                        detectedStreams = emptyList()
                    )
                } else it
            }
        }
    }

    fun triggerBack() {
        val tabId = _activeTabId.value
        _tabs.update { list ->
            list.map { if (it.id == tabId) it.copy(backSignal = it.backSignal + 1) else it }
        }
    }

    fun triggerForward() {
        val tabId = _activeTabId.value
        _tabs.update { list ->
            list.map { if (it.id == tabId) it.copy(forwardSignal = it.forwardSignal + 1) else it }
        }
    }

    fun triggerReloadOrStop() {
        val tabId = _activeTabId.value
        _tabs.update { list ->
            list.map {
                if (it.id == tabId) {
                    if (it.isLoading) it.copy(stopSignal = it.stopSignal + 1)
                    else it.copy(reloadSignal = it.reloadSignal + 1)
                } else it
            }
        }
    }

    fun consumePendingLoad(tabId: String) {
        _tabs.update { list ->
            list.map { if (it.id == tabId) it.copy(pendingLoadUrl = null) else it }
        }
    }

    fun onWebPageStarted(tabId: String, url: String) {
        _tabs.update { list ->
            list.map {
                if (it.id == tabId) {
                    it.copy(url = url, isLoading = true, progress = 15, blockedAdsOnPage = 0, detectedStreams = emptyList())
                } else it
            }
        }
    }

    fun onWebPageProgress(tabId: String, progress: Int, canBack: Boolean, canForward: Boolean) {
        _tabs.update { list ->
            list.map {
                if (it.id == tabId) {
                    it.copy(
                        progress = progress,
                        isLoading = progress < 100,
                        canGoBack = canBack,
                        canGoForward = canForward
                    )
                } else it
            }
        }
    }

    fun onWebPageFinished(tabId: String, url: String, title: String, canBack: Boolean, canForward: Boolean) {
        val cleanTitle = title.ifBlank { url }
        var isIncognito = false
        _tabs.update { list ->
            list.map {
                if (it.id == tabId) {
                    isIncognito = it.isIncognito
                    it.copy(
                        url = url,
                        title = cleanTitle,
                        isLoading = false,
                        progress = 100,
                        canGoBack = canBack,
                        canGoForward = canForward
                    )
                } else it
            }
        }
        if (!isIncognito && url.startsWith("http")) {
            viewModelScope.launch {
                historyDao.insert(HistoryEntity(title = cleanTitle, url = url))
            }
        }
    }

    fun onAdBlocked(tabId: String) {
        _totalAdsBlocked.update { it + 1 }
        _tabs.update { list ->
            list.map {
                if (it.id == tabId) it.copy(blockedAdsOnPage = it.blockedAdsOnPage + 1) else it
            }
        }
    }

    fun onStreamDetected(tabId: String, streamUrl: String) {
        _tabs.update { list ->
            list.map { tab ->
                if (tab.id == tabId && streamUrl !in tab.detectedStreams && tab.detectedStreams.size < 8) {
                    tab.copy(detectedStreams = tab.detectedStreams + streamUrl)
                } else tab
            }
        }
    }

    fun launchStreamPlayer(url: String) {
        _activeStreamPlayerUrl.value = url
    }

    fun closeStreamPlayer() {
        _activeStreamPlayerUrl.value = null
    }

    fun toggleBookmarkCurrentPage() {
        val tab = activeTab()
        if (tab.isHome || !tab.url.startsWith("http")) return
        viewModelScope.launch {
            val existing = bookmarks.value.any { it.url == tab.url }
            if (existing) {
                bookmarkDao.deleteByUrl(tab.url)
            } else {
                bookmarkDao.insert(BookmarkEntity(title = tab.title.ifBlank { tab.url }, url = tab.url))
            }
        }
    }

    fun addBookmark(title: String, url: String, category: String = "Umum") {
        viewModelScope.launch {
            bookmarkDao.insert(
                BookmarkEntity(
                    title = title.ifBlank { url },
                    url = normalizeInputToUrl(url),
                    category = category
                )
            )
        }
    }

    fun deleteBookmark(id: Long) {
        viewModelScope.launch { bookmarkDao.deleteById(id) }
    }

    fun clearHistory() {
        viewModelScope.launch { historyDao.clearAll() }
    }

    // Download actions
    fun startDownload(url: String, fileName: String? = null, mimeType: String? = null) {
        downloadManager.enqueueDownload(
            url = url,
            suggestedFileName = fileName,
            mimeType = mimeType,
            threadCount = settings.value.downloadThreads
        )
    }

    fun pauseDownload(id: Long) = downloadManager.pauseDownload(id)

    fun resumeDownload(id: Long) = downloadManager.resumeDownload(id, settings.value.downloadThreads)

    fun deleteDownload(entity: DownloadEntity) = downloadManager.deleteDownload(entity)

    fun buildOpenFileIntent(entity: DownloadEntity): Intent? = downloadManager.openDownloadedFile(entity)

    // Network & Settings actions
    fun setDnsPreset(preset: DnsPreset) {
        viewModelScope.launch { settingsStore.setDnsPreset(preset) }
    }

    fun setAdBlock(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setAdBlockEnabled(enabled) }
    }

    fun setStrictTrackers(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setStrictTrackerBlock(enabled) }
    }

    fun setLiveStreamBoost(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setLiveStreamBoostEnabled(enabled) }
    }

    fun setDataSaver(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setDataSaverEnabled(enabled) }
    }

    fun setDohWebTunnel(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setDohWebTunnelEnabled(enabled) }
    }

    fun updateProxy(enabled: Boolean, mode: ProxyMode, host: String, port: Int) {
        viewModelScope.launch { settingsStore.updateProxy(enabled, mode, host, port) }
    }

    fun setDownloadThreads(threads: Int) {
        viewModelScope.launch { settingsStore.setDownloadThreads(threads) }
    }

    fun setDesktopMode(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setDesktopMode(enabled) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsStore.setThemeMode(mode) }
    }

    fun runNetworkBenchmark() {
        if (_isBenchmarkRunning.value) return
        viewModelScope.launch {
            _isBenchmarkRunning.value = true
            _benchmarkResult.value = networkClient.runPingBenchmark()
            _isBenchmarkRunning.value = false
        }
    }

    // AI Studio actions
    fun setAiMode(mode: AiToolMode) {
        _aiMode.value = mode
    }

    fun summarizeCurrentPageInAi() {
        val tab = activeTab()
        _aiMode.value = AiToolMode.ASSISTANT
        _activeNav.value = MainNavDestination.AI_STUDIO
        val prompt = if (tab.isHome) {
            "Berikan tips optimasi browsing cepat dan cara memakai DNS 1.1.1.1 + Download Boost di Veloce."
        } else {
            "Ringkas topik utama dan poin penting dari halaman: ${tab.title}"
        }
        runAiStream(AiToolMode.ASSISTANT, prompt)
    }

    fun runAiStream(mode: AiToolMode, prompt: String, option: String = "") {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isBlank()) return
        aiJob?.cancel()
        val tab = activeTab()
        aiJob = viewModelScope.launch {
            val flow = when (mode) {
                AiToolMode.ASSISTANT -> aiRepository.askAssistant(cleanPrompt, tab.title, tab.url)
                AiToolMode.CODE_HELPER -> aiRepository.generateCode(cleanPrompt, option.ifBlank { "Kotlin" })
                AiToolMode.VIDEO_CODE -> aiRepository.generateVideoCode(cleanPrompt, option.ifBlank { "Particle Pulse" })
                AiToolMode.IMAGE_GEN -> return@launch
            }
            flow.collect { state ->
                _aiStreamState.value = state
            }
        }
    }

    fun runAiImagePreview(prompt: String, aspectRatio: String) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isBlank()) return
        viewModelScope.launch {
            _aiImageState.value = AiImageState.Loading
            _aiImageState.value = aiRepository.generateImagePreview(cleanPrompt, aspectRatio)
        }
    }

    fun normalizeInputToUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank() || trimmed == HOME_URL) return HOME_URL
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
        if (!trimmed.contains(" ") && (Patterns.WEB_URL.matcher(trimmed).matches() || trimmed.contains("."))) {
            return "https://$trimmed"
        }
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        return "https://www.google.com/search?q=$encoded"
    }
}
