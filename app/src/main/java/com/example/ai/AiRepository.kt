package com.example.ai

import android.graphics.Bitmap
import kotlinx.coroutines.flow.Flow

enum class AiToolMode(val label: String, val subtitle: String) {
    ASSISTANT("Asisten & Ringkas", "Tanya jawab & ringkas halaman web"),
    IMAGE_GEN("Buat Gambar", "Generator gambar AI Nano Banana"),
    CODE_HELPER("Bantu Code", "Tulis, debug & optimasi kode"),
    VIDEO_CODE("Video Code", "Kode animasi Canvas/WebGL live")
}

sealed interface AiStreamState {
    data object Idle : AiStreamState
    data object Loading : AiStreamState
    data class Streaming(val text: String) : AiStreamState
    data class Success(
        val text: String,
        val runnableHtmlPreview: String? = null
    ) : AiStreamState
    data class Error(val message: String) : AiStreamState
}

sealed interface AiImageState {
    data object Idle : AiImageState
    data object Loading : AiImageState
    data class Generated(
        val bitmap: Bitmap,
        val prompt: String,
        val aspectRatio: String
    ) : AiImageState
    data class Error(val message: String) : AiImageState
}

interface AiRepository {
    fun askAssistant(prompt: String, pageTitle: String?, pageUrl: String?): Flow<AiStreamState>
    suspend fun generateImage(prompt: String, aspectRatio: String): AiImageState
    fun generateCode(prompt: String, language: String): Flow<AiStreamState>
    fun generateVideoCode(prompt: String, style: String): Flow<AiStreamState>
}
