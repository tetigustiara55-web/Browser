package com.example.ui.ai

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ai.AiImageState
import com.example.ai.AiStreamState
import com.example.ai.AiToolMode
import com.example.ui.VeloceViewModel
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldShield
import com.example.ui.theme.JetBrainsMonoFamily
import java.io.File
import java.io.FileOutputStream

@Composable
fun AiStudioScreen(
    viewModel: VeloceViewModel,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val mode by viewModel.aiMode.collectAsStateWithLifecycle()
    val streamState by viewModel.aiStreamState.collectAsStateWithLifecycle()
    val imageState by viewModel.aiImageState.collectAsStateWithLifecycle()
    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val activeTabId by viewModel.activeTabId.collectAsStateWithLifecycle()
    val activeTab = tabs.find { it.id == activeTabId } ?: tabs.first()

    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var prompt by remember { mutableStateOf("") }
    var selectedAspectRatio by remember { mutableStateOf("16:9") }
    var selectedLanguage by remember { mutableStateOf("Kotlin") }
    var selectedVideoStyle by remember { mutableStateOf("Particle Pulse") }
    var liveVideoHtmlPreview by remember { mutableStateOf<String?>(null) }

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
            // Active Gemini AI Logic Status Banner
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                    border = BorderStroke(1.dp, EmeraldShield.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = EmeraldShield
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.firebase_ai_active),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }

            // Mode Selector Pills
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AiToolMode.entries.forEach { itemMode ->
                        val icon = when (itemMode) {
                            AiToolMode.ASSISTANT -> Icons.Filled.AutoAwesome
                            AiToolMode.IMAGE_GEN -> Icons.Filled.Image
                            AiToolMode.CODE_HELPER -> Icons.Filled.Code
                            AiToolMode.VIDEO_CODE -> Icons.Filled.Movie
                        }
                        FilterChip(
                            selected = mode == itemMode,
                            onClick = { viewModel.setAiMode(itemMode) },
                            label = { Text(itemMode.label) },
                            leadingIcon = { Icon(icon, null, modifier = Modifier.size(18.dp)) }
                        )
                    }
                }
            }

            // Prompt & Options Card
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
                        Text(text = mode.label, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = mode.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        when (mode) {
                            AiToolMode.IMAGE_GEN -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("1:1", "16:9", "9:16").forEach { ratio ->
                                        FilterChip(
                                            selected = selectedAspectRatio == ratio,
                                            onClick = { selectedAspectRatio = ratio },
                                            label = { Text(ratio) }
                                        )
                                    }
                                }
                            }
                            AiToolMode.CODE_HELPER -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("Kotlin", "Python", "JavaScript").forEach { lang ->
                                        FilterChip(
                                            selected = selectedLanguage == lang,
                                            onClick = { selectedLanguage = lang },
                                            label = { Text(lang) }
                                        )
                                    }
                                }
                            }
                            AiToolMode.VIDEO_CODE -> {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf("Particle Pulse", "Kinetic Title", "Audio Wave").forEach { style ->
                                        FilterChip(
                                            selected = selectedVideoStyle == style,
                                            onClick = { selectedVideoStyle = style },
                                            label = { Text(style) }
                                        )
                                    }
                                }
                            }
                            AiToolMode.ASSISTANT -> {
                                if (!activeTab.isHome) {
                                    AssistChip(
                                        onClick = {
                                            prompt = "Ringkas isi dan poin penting dari ${activeTab.title}"
                                            viewModel.runAiStream(AiToolMode.ASSISTANT, prompt)
                                        },
                                        label = { Text("Ringkas: ${activeTab.title.take(22)}") },
                                        leadingIcon = { Icon(Icons.Filled.AutoAwesome, null, modifier = Modifier.size(16.dp)) }
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = prompt,
                            onValueChange = { prompt = it },
                            label = {
                                Text(
                                    when (mode) {
                                        AiToolMode.ASSISTANT -> "Tanya apa saja atau minta ringkasan..."
                                        AiToolMode.IMAGE_GEN -> "Deskripsikan gambar yang ingin dibuat..."
                                        AiToolMode.CODE_HELPER -> "Jelaskan kode atau bug yang ingin dibantu..."
                                        AiToolMode.VIDEO_CODE -> "Judul atau konsep animasi video code..."
                                    }
                                )
                            },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_prompt_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    prompt = when (mode) {
                                        AiToolMode.ASSISTANT -> "Cara mengoptimalkan streaming video agar bebas buffering"
                                        AiToolMode.IMAGE_GEN -> "Kota futuristik neon biru malam hari bergaya sinematik"
                                        AiToolMode.CODE_HELPER -> "Fungsi Kotlin coroutine fetch URL lewat OkHttp cepat"
                                        AiToolMode.VIDEO_CODE -> "Intro Cyber Veloce 60 FPS dengan gelombang energi"
                                    }
                                }
                            ) {
                                Text("Contoh Prompt")
                            }

                            Button(
                                onClick = {
                                    if (prompt.isNotBlank()) {
                                        when (mode) {
                                            AiToolMode.IMAGE_GEN -> viewModel.runAiImageGeneration(prompt, selectedAspectRatio)
                                            AiToolMode.CODE_HELPER -> viewModel.runAiStream(mode, prompt, selectedLanguage)
                                            AiToolMode.VIDEO_CODE -> viewModel.runAiStream(mode, prompt, selectedVideoStyle)
                                            AiToolMode.ASSISTANT -> viewModel.runAiStream(mode, prompt)
                                        }
                                    }
                                },
                                enabled = prompt.isNotBlank(),
                                modifier = Modifier.testTag("ai_generate_button")
                            ) {
                                Icon(Icons.Filled.Send, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Jalankan")
                            }
                        }
                    }
                }
            }

            // Output Section
            item {
                if (mode == AiToolMode.IMAGE_GEN) {
                    AiImageOutputCard(
                        imageState = imageState,
                        onSaveBitmap = { bmp ->
                            val saved = saveGeneratedImage(context, bmp)
                            onShowMessage(if (saved) "Gambar disimpan ke galeri/unduhan" else "Gagal menyimpan gambar")
                        }
                    )
                } else {
                    AiStreamOutputCard(
                        streamState = streamState,
                        isCode = mode == AiToolMode.CODE_HELPER || mode == AiToolMode.VIDEO_CODE,
                        onCopy = { text ->
                            clipboard.setText(AnnotatedString(text))
                            onShowMessage("Teks/kode disalin ke papan klip")
                        },
                        onLaunchVideoPreview = { html ->
                            liveVideoHtmlPreview = html
                        }
                    )
                }
            }
        }
    }

    if (!liveVideoHtmlPreview.isNullOrBlank()) {
        VideoCodeLivePreviewDialog(
            htmlContent = liveVideoHtmlPreview!!,
            onClose = { liveVideoHtmlPreview = null }
        )
    }
}

@Composable
private fun AiImageOutputCard(
    imageState: AiImageState,
    onSaveBitmap: (Bitmap) -> Unit
) {
    when (imageState) {
        is AiImageState.Idle -> Unit
        is AiImageState.Loading -> {
            Card(shape = RoundedCornerShape(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    Text("Membuat gambar dengan Gemini Nano Banana (30–60 detik)...")
                }
            }
        }
        is AiImageState.Generated -> {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Image, null, tint = ElectricCyan)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Hasil Gambar (${imageState.aspectRatio})",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        OutlinedButton(onClick = { onSaveBitmap(imageState.bitmap) }) {
                            Icon(Icons.Filled.Download, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Simpan")
                        }
                    }
                    Image(
                        bitmap = imageState.bitmap.asImageBitmap(),
                        contentDescription = imageState.prompt,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                    )
                }
            }
        }
        is AiImageState.Error -> {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Text(
                    text = imageState.message,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    }
}

@Composable
private fun AiStreamOutputCard(
    streamState: AiStreamState,
    isCode: Boolean,
    onCopy: (String) -> Unit,
    onLaunchVideoPreview: (String) -> Unit
) {
    when (streamState) {
        is AiStreamState.Idle -> Unit
        is AiStreamState.Loading -> {
            Card(shape = RoundedCornerShape(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                    Text("Menghubungi Gemini...")
                }
            }
        }
        is AiStreamState.Streaming -> {
            OutputContentBox(
                text = streamState.text,
                isCode = isCode,
                previewHtml = null,
                onCopy = onCopy,
                onLaunchVideoPreview = onLaunchVideoPreview
            )
        }
        is AiStreamState.Success -> {
            OutputContentBox(
                text = streamState.text,
                isCode = isCode,
                previewHtml = streamState.runnableHtmlPreview,
                onCopy = onCopy,
                onLaunchVideoPreview = onLaunchVideoPreview
            )
        }
        is AiStreamState.Error -> {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
            ) {
                Text(
                    text = streamState.message,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    }
}

@Composable
private fun OutputContentBox(
    text: String,
    isCode: Boolean,
    previewHtml: String?,
    onCopy: (String) -> Unit,
    onLaunchVideoPreview: (String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Respons Gemini AI",
                    style = MaterialTheme.typography.labelMedium,
                    color = ElectricCyan
                )
                IconButton(onClick = { onCopy(text) }) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Salin hasil")
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Text(
                    text = text,
                    style = if (isCode) {
                        MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily)
                    } else {
                        MaterialTheme.typography.bodyMedium
                    },
                    modifier = Modifier.fillMaxWidth().padding(12.dp)
                )
            }

            if (!previewHtml.isNullOrBlank()) {
                Button(
                    onClick = { onLaunchVideoPreview(previewHtml) },
                    modifier = Modifier.fillMaxWidth().testTag("preview_video_code_button")
                ) {
                    Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Preview Video Live di Browser")
                }
            }
        }
    }
}

private fun saveGeneratedImage(context: Context, bitmap: Bitmap): Boolean {
    return runCatching {
        val filename = "veloce_ai_${System.currentTimeMillis()}.png"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Veloce")
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return false
            context.contentResolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        } else {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)?.apply { mkdirs() }
                ?: return false
            FileOutputStream(File(dir, filename)).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
        }
        true
    }.getOrDefault(false)
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun VideoCodeLivePreviewDialog(
    htmlContent: String,
    onClose: () -> Unit
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler { onClose() }
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF070D18)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Filled.Close, contentDescription = "Tutup Preview", tint = Color.White)
                    }
                    Spacer(Modifier.width(6.dp))
                    Column {
                        Text(
                            text = "LIVE VIDEO CODE PREVIEW",
                            style = MaterialTheme.typography.titleSmall,
                            color = ElectricCyan,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "HTML5 Canvas Hardware-Accelerated Sandbox",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF94A3B8)
                        )
                    }
                }
                AndroidView(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            setLayerType(View.LAYER_TYPE_HARDWARE, null)
                            settings.javaScriptEnabled = true
                            webChromeClient = WebChromeClient()
                            webViewClient = WebViewClient()
                            loadDataWithBaseURL("https://veloce.local/", htmlContent, "text/html", "utf-8", null)
                        }
                    }
                )
            }
        }
    }
}
