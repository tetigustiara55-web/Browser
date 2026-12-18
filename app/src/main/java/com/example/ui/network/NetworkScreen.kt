package com.example.ui.network

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.DnsPreset
import com.example.data.local.ProxyMode
import com.example.data.local.ThemeMode
import com.example.ui.VeloceViewModel
import com.example.ui.theme.AmberTurbo
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldShield

@Composable
fun NetworkScreen(
    viewModel: VeloceViewModel,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val benchmark by viewModel.benchmarkResult.collectAsStateWithLifecycle()
    val isBenchmarking by viewModel.isBenchmarkRunning.collectAsStateWithLifecycle()
    val totalAdsBlocked by viewModel.totalAdsBlocked.collectAsStateWithLifecycle()

    var proxyEnabled by remember(settings.proxyEnabled) { mutableStateOf(settings.proxyEnabled) }
    var proxyMode by remember(settings.proxyMode) { mutableStateOf(settings.proxyMode) }
    var proxyHost by remember(settings.proxyHost) { mutableStateOf(settings.proxyHost) }
    var proxyPort by remember(settings.proxyPort) { mutableStateOf(settings.proxyPort.toString()) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Live DNS & Ping Benchmark Card
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.NetworkCheck, null, tint = ElectricCyan)
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Diagnostik Jaringan & DNS", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Aktif: ${settings.dnsPreset.displayName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = { viewModel.runNetworkBenchmark() },
                                enabled = !isBenchmarking,
                                modifier = Modifier.testTag("run_ping_test_button")
                            ) {
                                if (isBenchmarking) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Text("Uji Ping")
                                }
                            }
                        }

                        if (benchmark != null) {
                            val res = benchmark!!
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (res.error != null) {
                                        Text(
                                            text = "Error: ${res.error}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    } else {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            MetricChip("DNS Lookup", "${res.dnsLatencyMs} ms")
                                            MetricChip("Google TTFB", "${res.googleTtfbMs} ms")
                                            MetricChip(
                                                "DoH Status",
                                                if (res.dohVerified) "Terverifikasi" else "Sistem"
                                            )
                                        }
                                        Text(
                                            text = "Resolved google.com -> ${res.resolvedIp} • Proxy: ${if (res.proxyActive) "Aktif" else "Langsung"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // DNS 1.1.1.1 & DoH Resolver Card
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Dns, null, tint = ElectricCyan)
                            Spacer(Modifier.width(8.dp))
                            Text("DNS over HTTPS (1.1.1.1)", style = MaterialTheme.typography.titleMedium)
                        }

                        DnsPreset.entries.forEach { preset ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.setDnsPreset(preset) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = settings.dnsPreset == preset,
                                    onClick = { viewModel.setDnsPreset(preset) }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(preset.displayName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        preset.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Tunnel WebView via DoH / Proxy", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Rutekan permintaan GET browser lewat resolver DNS 1.1.1.1 & Proxy kustom.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.dohWebTunnelEnabled,
                                onCheckedChange = { viewModel.setDohWebTunnel(it) }
                            )
                        }
                    }
                }
            }

            // Custom Proxy Card
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Router, null, tint = AmberTurbo)
                                Spacer(Modifier.width(8.dp))
                                Text("Konfigurasi Proxy", style = MaterialTheme.typography.titleMedium)
                            }
                            Switch(
                                checked = proxyEnabled,
                                onCheckedChange = {
                                    proxyEnabled = it
                                    viewModel.updateProxy(
                                        enabled = it,
                                        mode = proxyMode,
                                        host = proxyHost,
                                        port = proxyPort.toIntOrNull() ?: 8080
                                    )
                                }
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ProxyMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = proxyMode == mode,
                                    onClick = { proxyMode = mode },
                                    label = { Text(mode.label) }
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = proxyHost,
                                onValueChange = { proxyHost = it },
                                label = { Text("Host / IP Proxy") },
                                placeholder = { Text("127.0.0.1") },
                                singleLine = true,
                                modifier = Modifier.weight(2f)
                            )
                            OutlinedTextField(
                                value = proxyPort,
                                onValueChange = { proxyPort = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Port") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Button(
                            onClick = {
                                val parsedPort = proxyPort.toIntOrNull()?.coerceIn(1, 65535) ?: 8080
                                proxyPort = parsedPort.toString()
                                viewModel.updateProxy(proxyEnabled, proxyMode, proxyHost, parsedPort)
                                onShowMessage("Pengaturan Proxy diterapkan")
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Simpan & Terapkan Proxy")
                        }
                    }
                }
            }

            // Ad-Blocker & Tracker Shield Card
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Shield, null, tint = EmeraldShield)
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text("Ad-Blocker & Pelindung", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "$totalAdsBlocked iklan/pelacak diblokir sesi ini",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldShield
                                    )
                                }
                            }
                            Switch(
                                checked = settings.adBlockEnabled,
                                onCheckedChange = { viewModel.setAdBlock(it) }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Blokir Pelacak & Analitik Ketat", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Hentikan skrip pelacakan pihak ketiga untuk loading lebih cepat.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.strictTrackerBlock,
                                onCheckedChange = { viewModel.setStrictTrackers(it) }
                            )
                        }
                    }
                }
            }

            // Speed, Streaming Boost & Appearance Card
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Speed, null, tint = ElectricCyan)
                            Spacer(Modifier.width(8.dp))
                            Text("Optimasi Streaming & Kecepatan", style = MaterialTheme.typography.titleMedium)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.Bolt, null, tint = AmberTurbo, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Live Streaming Mode Boost", style = MaterialTheme.typography.titleSmall)
                                }
                                Text(
                                    "Akselerasi hardware GPU, deteksi stream otomatis & layar tetap menyala.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.liveStreamBoostEnabled,
                                onCheckedChange = { viewModel.setLiveStreamBoost(it) }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Mode Hemat Data (Lite)", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Kirim header Save-Data & tunda pemuatan gambar berat.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.dataSaverEnabled,
                                onCheckedChange = { viewModel.setDataSaver(it) }
                            )
                        }

                        Column {
                            Text(
                                text = "Thread Paralel Download Boost: ${settings.downloadThreads} Koneksi",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Slider(
                                value = settings.downloadThreads.toFloat(),
                                onValueChange = { viewModel.setDownloadThreads(it.toInt()) },
                                valueRange = 1f..8f,
                                steps = 6
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Tema Tampilan", style = MaterialTheme.typography.titleSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ThemeMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = settings.themeMode == mode,
                                        onClick = { viewModel.setThemeMode(mode) },
                                        label = { Text(mode.label) }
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
private fun MetricChip(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = ElectricCyan
        )
    }
}
