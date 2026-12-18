package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.veloceDataStore: DataStore<Preferences> by preferencesDataStore(name = "veloce_settings")

enum class DnsPreset(
    val displayName: String,
    val subtitle: String,
    val endpoint: String,
    val bootstrapIps: List<String>
) {
    CLOUDFLARE_1111(
        displayName = "Cloudflare 1.1.1.1",
        subtitle = "Tercepat & Privasi DoH",
        endpoint = "https://1.1.1.1/dns-query",
        bootstrapIps = listOf("1.1.1.1", "1.0.0.1")
    ),
    CLOUDFLARE_SECURITY(
        displayName = "Cloudflare 1.1.1.2",
        subtitle = "Anti-Malware & Phishing",
        endpoint = "https://security.cloudflare-dns.com/dns-query",
        bootstrapIps = listOf("1.1.1.2", "1.0.0.2")
    ),
    CLOUDFLARE_FAMILY(
        displayName = "Cloudflare 1.1.1.3",
        subtitle = "Filter Malware & Konten Dewasa",
        endpoint = "https://family.cloudflare-dns.com/dns-query",
        bootstrapIps = listOf("1.1.1.3", "1.0.0.3")
    ),
    GOOGLE_8888(
        displayName = "Google Public 8.8.8.8",
        subtitle = "DoH Server Google Global",
        endpoint = "https://dns.google/resolve",
        bootstrapIps = listOf("8.8.8.8", "8.8.4.4")
    ),
    QUAD9_9999(
        displayName = "Quad9 9.9.9.9",
        subtitle = "Blokir Ancaman Keamanan",
        endpoint = "https://dns.quad9.net:5053/dns-query",
        bootstrapIps = listOf("9.9.9.9", "149.112.112.112")
    ),
    SYSTEM(
        displayName = "DNS Sistem",
        subtitle = "Gunakan jaringan bawaan ISP",
        endpoint = "",
        bootstrapIps = emptyList()
    )
}

enum class ProxyMode(val label: String) {
    HTTP("HTTP"),
    SOCKS("SOCKS5")
}

enum class ThemeMode(val label: String) {
    DARK("Gelap"),
    LIGHT("Terang"),
    SYSTEM("Sistem")
}

data class BrowserSettings(
    val dnsPreset: DnsPreset = DnsPreset.CLOUDFLARE_1111,
    val adBlockEnabled: Boolean = true,
    val strictTrackerBlock: Boolean = true,
    val liveStreamBoostEnabled: Boolean = true,
    val dataSaverEnabled: Boolean = false,
    val dohWebTunnelEnabled: Boolean = false,
    val proxyEnabled: Boolean = false,
    val proxyMode: ProxyMode = ProxyMode.HTTP,
    val proxyHost: String = "",
    val proxyPort: Int = 8080,
    val downloadThreads: Int = 6,
    val desktopMode: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.DARK
)

class SettingsStore(private val context: Context) {
    private object Keys {
        val DNS_PRESET = stringPreferencesKey("dns_preset")
        val AD_BLOCK = booleanPreferencesKey("ad_block")
        val STRICT_TRACKER = booleanPreferencesKey("strict_tracker")
        val LIVE_STREAM_BOOST = booleanPreferencesKey("live_stream_boost")
        val DATA_SAVER = booleanPreferencesKey("data_saver")
        val DOH_WEB_TUNNEL = booleanPreferencesKey("doh_web_tunnel")
        val PROXY_ENABLED = booleanPreferencesKey("proxy_enabled")
        val PROXY_MODE = stringPreferencesKey("proxy_mode")
        val PROXY_HOST = stringPreferencesKey("proxy_host")
        val PROXY_PORT = intPreferencesKey("proxy_port")
        val DOWNLOAD_THREADS = intPreferencesKey("download_threads")
        val DESKTOP_MODE = booleanPreferencesKey("desktop_mode")
        val THEME_MODE = stringPreferencesKey("theme_mode")
    }

    val settingsFlow: Flow<BrowserSettings> = context.veloceDataStore.data.map { prefs ->
        BrowserSettings(
            dnsPreset = prefs[Keys.DNS_PRESET]?.let { runCatching { DnsPreset.valueOf(it) }.getOrNull() }
                ?: DnsPreset.CLOUDFLARE_1111,
            adBlockEnabled = prefs[Keys.AD_BLOCK] ?: true,
            strictTrackerBlock = prefs[Keys.STRICT_TRACKER] ?: true,
            liveStreamBoostEnabled = prefs[Keys.LIVE_STREAM_BOOST] ?: true,
            dataSaverEnabled = prefs[Keys.DATA_SAVER] ?: false,
            dohWebTunnelEnabled = prefs[Keys.DOH_WEB_TUNNEL] ?: false,
            proxyEnabled = prefs[Keys.PROXY_ENABLED] ?: false,
            proxyMode = prefs[Keys.PROXY_MODE]?.let { runCatching { ProxyMode.valueOf(it) }.getOrNull() }
                ?: ProxyMode.HTTP,
            proxyHost = prefs[Keys.PROXY_HOST] ?: "",
            proxyPort = prefs[Keys.PROXY_PORT] ?: 8080,
            downloadThreads = (prefs[Keys.DOWNLOAD_THREADS] ?: 6).coerceIn(1, 8),
            desktopMode = prefs[Keys.DESKTOP_MODE] ?: false,
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.DARK
        )
    }

    suspend fun setDnsPreset(preset: DnsPreset) {
        context.veloceDataStore.edit { it[Keys.DNS_PRESET] = preset.name }
    }

    suspend fun setAdBlockEnabled(enabled: Boolean) {
        context.veloceDataStore.edit { it[Keys.AD_BLOCK] = enabled }
    }

    suspend fun setStrictTrackerBlock(enabled: Boolean) {
        context.veloceDataStore.edit { it[Keys.STRICT_TRACKER] = enabled }
    }

    suspend fun setLiveStreamBoostEnabled(enabled: Boolean) {
        context.veloceDataStore.edit { it[Keys.LIVE_STREAM_BOOST] = enabled }
    }

    suspend fun setDataSaverEnabled(enabled: Boolean) {
        context.veloceDataStore.edit { it[Keys.DATA_SAVER] = enabled }
    }

    suspend fun setDohWebTunnelEnabled(enabled: Boolean) {
        context.veloceDataStore.edit { it[Keys.DOH_WEB_TUNNEL] = enabled }
    }

    suspend fun updateProxy(enabled: Boolean, mode: ProxyMode, host: String, port: Int) {
        context.veloceDataStore.edit {
            it[Keys.PROXY_ENABLED] = enabled
            it[Keys.PROXY_MODE] = mode.name
            it[Keys.PROXY_HOST] = host.trim()
            it[Keys.PROXY_PORT] = port.coerceIn(1, 65535)
        }
    }

    suspend fun setDownloadThreads(threads: Int) {
        context.veloceDataStore.edit { it[Keys.DOWNLOAD_THREADS] = threads.coerceIn(1, 8) }
    }

    suspend fun setDesktopMode(enabled: Boolean) {
        context.veloceDataStore.edit { it[Keys.DESKTOP_MODE] = enabled }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.veloceDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }
}
