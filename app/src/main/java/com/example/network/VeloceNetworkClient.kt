package com.example.network

import android.os.SystemClock
import com.example.data.local.BrowserSettings
import com.example.data.local.DnsPreset
import com.example.data.local.ProxyMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import org.json.JSONObject
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class NetworkBenchmarkResult(
    val dnsPresetName: String,
    val dnsLatencyMs: Long,
    val resolvedIp: String,
    val googleTtfbMs: Long,
    val dohVerified: Boolean,
    val proxyActive: Boolean,
    val error: String? = null
)

private data class CachedDnsEntry(
    val addresses: List<InetAddress>,
    val expiresAtMs: Long
)

class VeloceNetworkClient {
    private val dnsCache = ConcurrentHashMap<String, CachedDnsEntry>()
    private val connectionPool = ConnectionPool(16, 5, TimeUnit.MINUTES)

    @Volatile
    private var currentSettings: BrowserSettings = BrowserSettings()

    @Volatile
    var lastDnsLatencyMs: Long = 0L
        private set

    @Volatile
    var lastResolvedHost: String = "1.1.1.1"
        private set

    private val bootstrapClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .connectionPool(ConnectionPool(4, 2, TimeUnit.MINUTES))
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .dns(object : Dns {
                override fun lookup(hostname: String): List<InetAddress> {
                    val preset = currentSettings.dnsPreset
                    val endpointHost = preset.endpoint.toHttpUrlOrNull()?.host
                    if (hostname == endpointHost && preset.bootstrapIps.isNotEmpty()) {
                        return preset.bootstrapIps.mapNotNull { ip ->
                            runCatching { InetAddress.getByName(ip) }.getOrNull()
                        }.ifEmpty { Dns.SYSTEM.lookup(hostname) }
                    }
                    return Dns.SYSTEM.lookup(hostname)
                }
            })
            .build()
    }

    private val dohDns: Dns = object : Dns {
        override fun lookup(hostname: String): List<InetAddress> {
            val preset = currentSettings.dnsPreset
            if (preset == DnsPreset.SYSTEM || preset.endpoint.isBlank()) {
                return Dns.SYSTEM.lookup(hostname)
            }

            // Direct IP literal check
            if (hostname.matches(Regex("^\\d+\\.\\d+\\.\\d+\\.\\d+$"))) {
                return listOf(InetAddress.getByName(hostname))
            }

            val now = SystemClock.elapsedRealtime()
            val cached = dnsCache[hostname]
            if (cached != null && cached.expiresAtMs > now) {
                return cached.addresses
            }

            val start = SystemClock.elapsedRealtime()
            val resolved = resolveViaDoh(preset, hostname)
            val elapsed = (SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)

            return if (resolved.isNotEmpty()) {
                lastDnsLatencyMs = elapsed
                lastResolvedHost = "$hostname -> ${resolved.first().hostAddress}"
                dnsCache[hostname] = CachedDnsEntry(
                    addresses = resolved,
                    expiresAtMs = now + TimeUnit.MINUTES.toMillis(5)
                )
                resolved
            } else {
                Dns.SYSTEM.lookup(hostname)
            }
        }
    }

    @Volatile
    private var activeClient: OkHttpClient = buildClient(BrowserSettings())

    fun updateSettings(settings: BrowserSettings) {
        val dnsChanged = settings.dnsPreset != currentSettings.dnsPreset
        val proxyChanged = settings.proxyEnabled != currentSettings.proxyEnabled ||
            settings.proxyMode != currentSettings.proxyMode ||
            settings.proxyHost != currentSettings.proxyHost ||
            settings.proxyPort != currentSettings.proxyPort
        currentSettings = settings
        if (dnsChanged) {
            dnsCache.clear()
        }
        if (dnsChanged || proxyChanged) {
            activeClient = buildClient(settings)
        }
    }

    fun client(): OkHttpClient = activeClient

    private fun buildClient(settings: BrowserSettings): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .connectionPool(connectionPool)
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .retryOnConnectionFailure(true)
            .dns(dohDns)

        if (settings.proxyEnabled && settings.proxyHost.isNotBlank()) {
            val type = when (settings.proxyMode) {
                ProxyMode.HTTP -> Proxy.Type.HTTP
                ProxyMode.SOCKS -> Proxy.Type.SOCKS
            }
            val proxy = Proxy(type, InetSocketAddress(settings.proxyHost, settings.proxyPort))
            builder.proxy(proxy)
        }
        return builder.build()
    }

    private fun resolveViaDoh(preset: DnsPreset, hostname: String): List<InetAddress> {
        return try {
            val url = "${preset.endpoint}?name=$hostname&type=A"
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/dns-json")
                .build()
            bootstrapClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val body = response.body?.string() ?: return emptyList()
                val json = JSONObject(body)
                val answers = json.optJSONArray("Answer") ?: return emptyList()
                val list = mutableListOf<InetAddress>()
                for (i in 0 until answers.length()) {
                    val item = answers.optJSONObject(i) ?: continue
                    val type = item.optInt("type", -1)
                    val data = item.optString("data", "")
                    if ((type == 1 || type == 28) && data.isNotBlank()) {
                        runCatching { InetAddress.getByName(data) }.getOrNull()?.let { list.add(it) }
                    }
                }
                list
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun prefetchHost(hostname: String) = withContext(Dispatchers.IO) {
        runCatching {
            dohDns.lookup(hostname)
        }
    }

    suspend fun runPingBenchmark(): NetworkBenchmarkResult = withContext(Dispatchers.IO) {
        val settings = currentSettings
        val preset = settings.dnsPreset
        val proxyActive = settings.proxyEnabled && settings.proxyHost.isNotBlank()
        try {
            dnsCache.remove("www.google.com")
            val dnsStart = SystemClock.elapsedRealtime()
            val dohIps = if (preset != DnsPreset.SYSTEM) {
                resolveViaDoh(preset, "www.google.com")
            } else {
                emptyList()
            }
            val addresses = dohIps.ifEmpty {
                try {
                    Dns.SYSTEM.lookup("www.google.com")
                } catch (e: UnknownHostException) {
                    emptyList()
                }
            }
            val dnsElapsed = (SystemClock.elapsedRealtime() - dnsStart).coerceAtLeast(1L)
            val resolvedIp = addresses.firstOrNull()?.hostAddress ?: "Tidak terjangkau"

            val httpStart = SystemClock.elapsedRealtime()
            val req = Request.Builder()
                .url("https://www.google.com/generate_204")
                .head()
                .build()
            val ttfb = activeClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 204) {
                    throw IllegalStateException("HTTP ${resp.code}")
                }
                (SystemClock.elapsedRealtime() - httpStart).coerceAtLeast(1L)
            }

            NetworkBenchmarkResult(
                dnsPresetName = preset.displayName,
                dnsLatencyMs = dnsElapsed,
                resolvedIp = resolvedIp,
                googleTtfbMs = ttfb,
                dohVerified = dohIps.isNotEmpty(),
                proxyActive = proxyActive
            )
        } catch (e: Exception) {
            NetworkBenchmarkResult(
                dnsPresetName = preset.displayName,
                dnsLatencyMs = 0L,
                resolvedIp = "-",
                googleTtfbMs = 0L,
                dohVerified = false,
                proxyActive = proxyActive,
                error = e.localizedMessage ?: "Gagal terhubung ke jaringan"
            )
        }
    }
}
