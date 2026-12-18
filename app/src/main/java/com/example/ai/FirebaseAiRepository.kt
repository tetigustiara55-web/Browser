package com.example.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "FirebaseAiRepository"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class FirebaseAiRepository : AiRepository {

    private fun createTextModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstructionText: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content { text(systemInstructionText) }
    )

    private val assistantInstruction =
        "Anda adalah asisten AI bawaan browser Veloce. Jawablah dalam bahasa Indonesia secara ringkas, akurat, dan terstruktur."

    private val primaryAssistantModel by lazy {
        createTextModel("gemini-4-hydrogen", ThinkingLevel.LOW, assistantInstruction)
    }

    private val fallbackAssistantModel by lazy {
        createTextModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, assistantInstruction)
    }

    private val codeInstruction =
        "Anda adalah asisten pemrograman senior. Berikan kode yang bersih, modern, siap pakai, dan penjelasan singkat dalam bahasa Indonesia."

    private val primaryCodeModel by lazy {
        createTextModel("gemini-4-hydrogen", ThinkingLevel.LOW, codeInstruction)
    }

    private val fallbackCodeModel by lazy {
        createTextModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, codeInstruction)
    }

    private val videoCodeInstruction =
        "Anda adalah spesialis animasi HTML5 Canvas & WebGL 60 FPS. Saat diminta membuat Video Code, berikan HANYA satu dokumen HTML lengkap mandiri mulai dari <!DOCTYPE html> hingga </html> dengan <canvas> responsif ukuran penuh dan loop requestAnimationFrame yang halus."

    private val primaryVideoCodeModel by lazy {
        createTextModel("gemini-4-hydrogen", ThinkingLevel.LOW, videoCodeInstruction)
    }

    private val fallbackVideoCodeModel by lazy {
        createTextModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, videoCodeInstruction)
    }

    private fun createImageModel(aspectRatio: String): GenerativeModel {
        val ratio = when (aspectRatio) {
            "16:9" -> AspectRatio.LANDSCAPE_16x9
            "9:16" -> AspectRatio.PORTRAIT_9x16
            else -> AspectRatio.SQUARE_1x1
        }
        return Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                imageConfig = ImageConfig.builder()
                    .setAspectRatio(ratio)
                    .setImageSize(ImageSize.SIZE_1K)
                    .build()
            }
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    override fun askAssistant(
        prompt: String,
        pageTitle: String?,
        pageUrl: String?
    ): Flow<AiStreamState> {
        val fullPrompt = if (!pageUrl.isNullOrBlank() && pageUrl != "veloce://home") {
            "Konteks halaman web aktif: ${pageTitle.orEmpty()} ($pageUrl)\n\nPertanyaan pengguna: $prompt"
        } else {
            prompt
        }
        return streamPrompt(primaryAssistantModel, fallbackAssistantModel, fullPrompt, extractHtml = false)
    }

    override fun generateCode(prompt: String, language: String): Flow<AiStreamState> {
        val fullPrompt = "Bahasa pemrograman: $language\nPermintaan: $prompt"
        return streamPrompt(primaryCodeModel, fallbackCodeModel, fullPrompt, extractHtml = false)
    }

    override fun generateVideoCode(prompt: String, style: String): Flow<AiStreamState> {
        val fullPrompt = "Buat animasi Video Code HTML5 Canvas 60 FPS dengan gaya visual '$style' untuk tema: $prompt. " +
            "Pastikan animasi menarik, latar belakang gelap modern (#070D18), dan teks/grafik terbaca jelas di layar ponsel."
        return streamPrompt(primaryVideoCodeModel, fallbackVideoCodeModel, fullPrompt, extractHtml = true)
    }

    private fun streamPrompt(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: String,
        extractHtml: Boolean
    ): Flow<AiStreamState> = flow {
        emit(AiStreamState.Loading)
        try {
            val fullText = runWithFallback(primary, fallback) { model ->
                emit(AiStreamState.Loading)
                val accumulated = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        accumulated.append(delta)
                        emit(AiStreamState.Streaming(accumulated.toString()))
                    }
                }
                accumulated.toString()
            }
            if (fullText.isNotBlank()) {
                val htmlPreview = if (extractHtml) extractHtmlDocument(fullText) else null
                emit(AiStreamState.Success(fullText, runnableHtmlPreview = htmlPreview))
            } else {
                emit(AiStreamState.Error("Model mengembalikan respons kosong."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Streaming timed out after fallback attempt", e)
            emit(AiStreamState.Error("Permintaan AI habis waktu. Silakan coba lagi."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI streaming failed", e)
            emit(AiStreamState.Error(e.localizedMessage ?: "Gagal menghubungi Gemini AI."))
        }
    }

    override suspend fun generateImage(prompt: String, aspectRatio: String): AiImageState {
        return try {
            val bitmap = withTimeout(IMAGE_TIMEOUT_MS) {
                val model = createImageModel(aspectRatio)
                val response = model.generateContent(prompt)
                val imagePart = response.candidates.firstOrNull()
                    ?.content?.parts?.filterIsInstance<ImagePart>()
                    ?.firstOrNull()
                imagePart?.image
            }
            if (bitmap != null) {
                AiImageState.Generated(bitmap = bitmap, prompt = prompt, aspectRatio = aspectRatio)
            } else {
                AiImageState.Error("Model tidak mengembalikan gambar.")
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Image generation timed out after ${IMAGE_TIMEOUT_MS}ms", e)
            AiImageState.Error("Pembuatan gambar habis waktu setelah 60 detik.")
        } catch (e: QuotaExceededException) {
            Log.e(TAG, "Image generation quota exceeded", e)
            AiImageState.Error("Kuota terlampaui atau proyek perlu paket Blaze untuk model gambar.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Image generation failed", e)
            AiImageState.Error(e.localizedMessage ?: "Gagal membuat gambar.")
        }
    }

    private fun extractHtmlDocument(raw: String): String? {
        val cleaned = raw
            .replace(Regex("^```html\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^```\\s*"), "")
            .replace(Regex("```\\s*$"), "")
            .trim()
        val start = cleaned.indexOf("<!DOCTYPE html", ignoreCase = true)
            .takeIf { it >= 0 } ?: cleaned.indexOf("<html", ignoreCase = true)
        val end = cleaned.lastIndexOf("</html>", ignoreCase = true)
        return if (start >= 0 && end > start) {
            cleaned.substring(start, end + "</html>".length)
        } else if (cleaned.contains("<canvas", ignoreCase = true)) {
            cleaned
        } else {
            null
        }
    }
}
