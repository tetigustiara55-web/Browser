package com.example.ai

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

class PlaceholderAiRepository : AiRepository {
    override val firebaseNotice: String =
        "Mode Pratinjau AI: Fitur Gemini memerlukan Firebase AI Logic. Aktifkan Firebase di AI Studio untuk respons AI real-time."

    override fun askAssistant(
        prompt: String,
        pageTitle: String?,
        pageUrl: String?
    ): Flow<AiStreamState> = flow {
        emit(AiStreamState.Loading)
        delay(300L)
        val contextInfo = if (!pageUrl.isNullOrBlank() && pageUrl != "veloce://home") {
            "Konteks halaman aktif: ${pageTitle ?: "Tab Web"} ($pageUrl)\n\n"
        } else {
            ""
        }
        val sampleResponse = buildString {
            append("[Contoh Respons AI — Memerlukan Firebase AI Logic]\n\n")
            append(contextInfo)
            append("Prompt Anda: \"$prompt\"\n\n")
            append("• Ringkasan Cepat: Setelah Firebase AI Logic diaktifkan, Gemini akan menganalisis konteks pertanyaan atau konten halaman web secara real-time dengan model latensi rendah.\n")
            append("• Optimasi Jaringan: Browser saat ini terhubung melalui profil DNS & Ad-Blocker lokal untuk menjaga pemuatan halaman tetap ringan.\n")
            append("• Langkah Lanjutan: Ketuk 'Bantu Code' atau 'Video Code' untuk melihat contoh keluaran terstruktur.")
        }
        emitStreaming(sampleResponse, null)
    }

    override suspend fun generateImagePreview(prompt: String, aspectRatio: String): AiImageState {
        delay(350L)
        return AiImageState.SamplePreview(
            prompt = prompt,
            aspectRatio = aspectRatio,
            summaryDescription = "[Pratinjau Sampel — Memerlukan Firebase AI Logic]\n" +
                "Model Gemini Nano Banana akan merender gambar beresolusi tinggi dengan rasio $aspectRatio berdasarkan deskripsi: \"$prompt\".",
            styleTags = listOf("Rasio $aspectRatio", "Resolusi 1K", "Sampel Lokal"),
            firebaseNotice = firebaseNotice
        )
    }

    override fun generateCode(prompt: String, language: String): Flow<AiStreamState> = flow {
        emit(AiStreamState.Loading)
        delay(300L)
        val sampleCode = when (language.lowercase()) {
            "kotlin" -> """
                // [Contoh Kode Sampel — Memerlukan Firebase AI Logic]
                // Prompt: $prompt
                import kotlinx.coroutines.Dispatchers
                import kotlinx.coroutines.withContext
                import okhttp3.OkHttpClient
                import okhttp3.Request

                suspend fun fetchFastWithDoh(client: OkHttpClient, url: String): String =
                    withContext(Dispatchers.IO) {
                        val request = Request.Builder().url(url).build()
                        client.newCall(request).execute().use { response ->
                            if (!response.isSuccessful) error("HTTP ${'$'}{response.code}")
                            response.body?.string().orEmpty()
                        }
                    }
            """.trimIndent()
            "python" -> """
                # [Contoh Kode Sampel — Memerlukan Firebase AI Logic]
                # Prompt: $prompt
                import asyncio
                import urllib.request

                async def check_latency(url: str) -> str:
                    loop = asyncio.get_running_loop()
                    status = await loop.run_in_executor(
                        None, lambda: urllib.request.urlopen(url, timeout=5).status
                    )
                    return f"OK ({status})"
            """.trimIndent()
            else -> """
                // [Contoh Kode Sampel — Memerlukan Firebase AI Logic]
                // Prompt: $prompt
                export async function boostStreamFetch(streamUrl) {
                  const controller = new AbortController();
                  const timer = setTimeout(() => controller.abort(), 8000);
                  try {
                    const res = await fetch(streamUrl, { signal: controller.signal });
                    return { ok: res.ok, status: res.status };
                  } finally {
                    clearTimeout(timer);
                  }
                }
            """.trimIndent()
        }
        emitStreaming(sampleCode, null)
    }

    override fun generateVideoCode(prompt: String, style: String): Flow<AiStreamState> = flow {
        emit(AiStreamState.Loading)
        delay(300L)
        val safeTitle = prompt.replace("<", "").replace(">", "").take(48)
            .ifBlank { "Veloce Motion Preview" }
        val htmlCanvasCode = buildSampleVideoHtml(safeTitle, style)
        val displayCode = """
            // [Contoh Video Code HTML5 Canvas — Memerlukan Firebase AI Logic]
            // Gaya: $style | Prompt: $safeTitle
            // Klik "Preview Video Live" di bawah untuk menjalankan animasi langsung di browser!
            
            $htmlCanvasCode
        """.trimIndent()
        emitStreaming(displayCode, htmlCanvasCode)
    }

    private suspend fun kotlinx.coroutines.flow.FlowCollector<AiStreamState>.emitStreaming(
        fullText: String,
        previewHtml: String?
    ) {
        val chunkSize = (fullText.length / 6).coerceAtLeast(18)
        var cursor = chunkSize
        while (cursor < fullText.length) {
            emit(AiStreamState.Streaming(fullText.substring(0, cursor), isPlaceholder = true))
            delay(35L)
            cursor += chunkSize
        }
        emit(
            AiStreamState.Success(
                text = fullText,
                isPlaceholder = true,
                runnableHtmlPreview = previewHtml
            )
        )
    }

    private fun buildSampleVideoHtml(title: String, style: String): String {
        val accent = when (style) {
            "Audio Wave" -> "#00E676"
            "Kinetic Title" -> "#FFB300"
            else -> "#00E5FF"
        }
        return """
<!DOCTYPE html>
<html>
<head>
<meta name="viewport" content="width=device-width,initial-scale=1.0">
<style>
  html, body { margin:0; padding:0; width:100%; height:100%; background:#070D18; overflow:hidden; font-family:sans-serif; }
  canvas { display:block; width:100%; height:100%; }
</style>
</head>
<body>
<canvas id="stage"></canvas>
<script>
const canvas = document.getElementById('stage');
const ctx = canvas.getContext('2d');
let w, h, t = 0;
function resize() { w = canvas.width = window.innerWidth; h = canvas.height = window.innerHeight; }
window.addEventListener('resize', resize); resize();
const particles = Array.from({length: 44}, (_, i) => ({
  x: Math.random(), y: Math.random(), r: 1.5 + (i % 4), speed: 0.002 + (i % 5) * 0.0008
}));
function draw() {
  t += 0.03;
  ctx.fillStyle = 'rgba(7, 13, 24, 0.25)';
  ctx.fillRect(0, 0, w, h);
  // Kinetic orbital rings
  ctx.strokeStyle = '$accent';
  ctx.lineWidth = 2;
  ctx.beginPath();
  for (let i = 0; i < 48; i++) {
    const px = (w / 48) * i;
    const py = h * 0.65 + Math.sin(t * 2 + i * 0.35) * 28;
    if (i === 0) ctx.moveTo(px, py); else ctx.lineTo(px, py);
  }
  ctx.stroke();
  // Particles
  particles.forEach(p => {
    p.y -= p.speed;
    if (p.y < 0) { p.y = 1; p.x = Math.random(); }
    ctx.fillStyle = '$accent';
    ctx.beginPath();
    ctx.arc(p.x * w, p.y * h, p.r, 0, Math.PI * 2);
    ctx.fill();
  });
  // Title
  ctx.fillStyle = '#F0F6FC';
  ctx.font = 'bold 20px sans-serif';
  ctx.textAlign = 'center';
  ctx.fillText('$title', w / 2, h * 0.42 + Math.sin(t) * 6);
  ctx.fillStyle = '$accent';
  ctx.font = '12px monospace';
  ctx.fillText('VELOCE VIDEO CODE • $style • 60 FPS', w / 2, h * 0.50);
  requestAnimationFrame(draw);
}
draw();
</script>
</body>
</html>
        """.trimIndent()
    }
}
