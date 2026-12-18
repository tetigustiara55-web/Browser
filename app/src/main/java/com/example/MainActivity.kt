package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.data.local.DownloadStatus
import com.example.data.local.ThemeMode
import com.example.ui.MainNavDestination
import com.example.ui.VeloceViewModel
import com.example.ui.ai.AiStudioScreen
import com.example.ui.browser.BrowserScreen
import com.example.ui.browser.WebViewPool
import com.example.ui.downloads.DownloadsScreen
import com.example.ui.network.NetworkScreen
import com.example.ui.theme.VeloceTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            val viewModel: VeloceViewModel = viewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val activeNav by viewModel.activeNav.collectAsStateWithLifecycle()
            val downloads by viewModel.downloads.collectAsStateWithLifecycle()
            val snackbarHostState = remember { SnackbarHostState() }
            val scope = rememberCoroutineScope()
            val webViewPool = remember { WebViewPool() }

            DisposableEffect(Unit) {
                onDispose { webViewPool.destroyAll() }
            }

            val useDarkTheme = when (settings.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            val activeDownloadCount = downloads.count {
                it.status == DownloadStatus.DOWNLOADING.name || it.status == DownloadStatus.QUEUED.name
            }

            if (activeNav != MainNavDestination.BROWSER) {
                BackHandler {
                    viewModel.selectNav(MainNavDestination.BROWSER)
                }
            }

            val showMessage: (String) -> Unit = { msg ->
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(msg)
                }
            }

            VeloceTheme(darkTheme = useDarkTheme) {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(
                                selected = activeNav == MainNavDestination.BROWSER,
                                onClick = { viewModel.selectNav(MainNavDestination.BROWSER) },
                                icon = {
                                    Icon(
                                        imageVector = if (activeNav == MainNavDestination.BROWSER) Icons.Filled.Public else Icons.Outlined.Public,
                                        contentDescription = stringResource(R.string.nav_browser)
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_browser)) },
                                modifier = Modifier.testTag("nav_browser")
                            )
                            NavigationBarItem(
                                selected = activeNav == MainNavDestination.DOWNLOADS,
                                onClick = { viewModel.selectNav(MainNavDestination.DOWNLOADS) },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (activeDownloadCount > 0) {
                                                Badge { Text(activeDownloadCount.toString()) }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (activeNav == MainNavDestination.DOWNLOADS) Icons.Filled.Download else Icons.Outlined.Download,
                                            contentDescription = stringResource(R.string.nav_downloads)
                                        )
                                    }
                                },
                                label = { Text(stringResource(R.string.nav_downloads)) },
                                modifier = Modifier.testTag("nav_downloads")
                            )
                            NavigationBarItem(
                                selected = activeNav == MainNavDestination.NETWORK,
                                onClick = { viewModel.selectNav(MainNavDestination.NETWORK) },
                                icon = {
                                    Icon(
                                        imageVector = if (activeNav == MainNavDestination.NETWORK) Icons.Filled.Speed else Icons.Outlined.Speed,
                                        contentDescription = stringResource(R.string.nav_network)
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_network)) },
                                modifier = Modifier.testTag("nav_network")
                            )
                            NavigationBarItem(
                                selected = activeNav == MainNavDestination.AI_STUDIO,
                                onClick = { viewModel.selectNav(MainNavDestination.AI_STUDIO) },
                                icon = {
                                    Icon(
                                        imageVector = if (activeNav == MainNavDestination.AI_STUDIO) Icons.Filled.AutoAwesome else Icons.Outlined.AutoAwesome,
                                        contentDescription = stringResource(R.string.nav_ai_studio)
                                    )
                                },
                                label = { Text(stringResource(R.string.nav_ai_studio)) },
                                modifier = Modifier.testTag("nav_ai_studio")
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        when (activeNav) {
                            MainNavDestination.BROWSER -> BrowserScreen(
                                viewModel = viewModel,
                                webViewPool = webViewPool,
                                onShowMessage = showMessage
                            )
                            MainNavDestination.DOWNLOADS -> DownloadsScreen(
                                viewModel = viewModel,
                                onShowMessage = showMessage
                            )
                            MainNavDestination.NETWORK -> NetworkScreen(
                                viewModel = viewModel,
                                onShowMessage = showMessage
                            )
                            MainNavDestination.AI_STUDIO -> AiStudioScreen(
                                viewModel = viewModel,
                                onShowMessage = showMessage
                            )
                        }
                    }
                }
            }
        }
    }
}
