package com.example.download

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.example.data.local.DownloadDao
import com.example.data.local.DownloadEntity
import com.example.data.local.DownloadStatus
import com.example.network.VeloceNetworkClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

private data class ProbeResult(
    val totalBytes: Long,
    val supportsRange: Boolean,
    val fileName: String,
    val mimeType: String
)

class BoostDownloadManager(
    private val context: Context,
    private val downloadDao: DownloadDao,
    private val networkClient: VeloceNetworkClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<Long, Job>()

    val downloadsFlow: Flow<List<DownloadEntity>> = downloadDao.observeAll()

    fun enqueueDownload(
        url: String,
        suggestedFileName: String? = null,
        mimeType: String? = null,
        threadCount: Int = 6
    ) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) return
        val initialName = resolveFileName(cleanUrl, null, suggestedFileName)
        val initialMime = mimeType ?: guessMimeType(initialName)
        val safeThreads = threadCount.coerceIn(1, 8)

        scope.launch {
            val id = downloadDao.insert(
                DownloadEntity(
                    url = cleanUrl,
                    fileName = initialName,
                    mimeType = initialMime,
                    status = DownloadStatus.QUEUED.name,
                    threadCount = safeThreads
                )
            )
            startJob(id, safeThreads)
        }
    }

    fun pauseDownload(id: Long) {
        activeJobs.remove(id)?.cancel()
        scope.launch {
            downloadDao.updateStatus(id, DownloadStatus.PAUSED.name)
        }
    }

    fun resumeDownload(id: Long, threadCount: Int = 6) {
        scope.launch {
            val entity = downloadDao.getById(id) ?: return@launch
            if (entity.status == DownloadStatus.DOWNLOADING.name) return@launch
            startJob(id, threadCount.coerceIn(1, 8))
        }
    }

    fun deleteDownload(entity: DownloadEntity) {
        activeJobs.remove(entity.id)?.cancel()
        scope.launch {
            if (entity.localPath.isNotBlank()) {
                runCatching { File(entity.localPath).delete() }
            }
            cleanupPartsDir(entity.id)
            downloadDao.deleteById(entity.id)
        }
    }

    fun openDownloadedFile(entity: DownloadEntity): Intent? {
        if (entity.localPath.isBlank()) return null
        val file = File(entity.localPath)
        if (!file.exists()) return null
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, entity.mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun startJob(id: Long, requestedThreads: Int) {
        activeJobs.remove(id)?.cancel()
        val job = scope.launch {
            val entity = downloadDao.getById(id) ?: return@launch
            try {
                downloadDao.updateStatus(id, DownloadStatus.DOWNLOADING.name)
                val probe = probeRemoteFile(entity.url, entity.fileName, entity.mimeType)
                val useThreads = if (probe.supportsRange && probe.totalBytes > 262_144L) {
                    requestedThreads.coerceIn(1, 8)
                } else {
                    1
                }

                val outDir = File(
                    context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
                    "Veloce"
                ).apply { mkdirs() }
                val finalFile = uniqueDestinationFile(outDir, probe.fileName)

                downloadDao.insert(
                    entity.copy(
                        fileName = finalFile.name,
                        mimeType = probe.mimeType,
                        totalBytes = probe.totalBytes,
                        downloadedBytes = 0L,
                        status = DownloadStatus.DOWNLOADING.name,
                        threadCount = useThreads,
                        supportsRange = probe.supportsRange,
                        localPath = finalFile.absolutePath,
                        errorMessage = null
                    )
                )

                val downloadedCounter = AtomicLong(0L)
                val monitorJob = launch {
                    var prevBytes = 0L
                    var prevTime = SystemClock.elapsedRealtime()
                    while (isActive) {
                        delay(400L)
                        val now = SystemClock.elapsedRealtime()
                        val currentBytes = downloadedCounter.get()
                        val dtMs = (now - prevTime).coerceAtLeast(1L)
                        val speed = ((currentBytes - prevBytes) * 1000L) / dtMs
                        prevBytes = currentBytes
                        prevTime = now
                        downloadDao.updateProgress(
                            id = id,
                            downloaded = currentBytes,
                            total = probe.totalBytes,
                            speed = speed.coerceAtLeast(0L),
                            status = DownloadStatus.DOWNLOADING.name,
                            threads = useThreads,
                            supportsRange = probe.supportsRange,
                            localPath = finalFile.absolutePath,
                            error = null
                        )
                    }
                }

                try {
                    if (useThreads > 1 && probe.totalBytes > 0L) {
                        downloadMultiThread(
                            id = id,
                            url = entity.url,
                            totalBytes = probe.totalBytes,
                            threads = useThreads,
                            outputFile = finalFile,
                            counter = downloadedCounter
                        )
                    } else {
                        downloadSingleStream(
                            url = entity.url,
                            outputFile = finalFile,
                            counter = downloadedCounter
                        )
                    }
                } finally {
                    monitorJob.cancel()
                }

                exportToSystemDownloads(finalFile, probe.mimeType)
                val finalSize = finalFile.length().coerceAtLeast(downloadedCounter.get())
                downloadDao.updateProgress(
                    id = id,
                    downloaded = finalSize,
                    total = if (probe.totalBytes > 0) probe.totalBytes else finalSize,
                    speed = 0L,
                    status = DownloadStatus.COMPLETED.name,
                    threads = useThreads,
                    supportsRange = probe.supportsRange,
                    localPath = finalFile.absolutePath,
                    error = null
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                downloadDao.updateStatus(
                    id = id,
                    status = DownloadStatus.FAILED.name,
                    error = e.localizedMessage ?: "Unduhan gagal"
                )
            } finally {
                activeJobs.remove(id)
                cleanupPartsDir(id)
            }
        }
        activeJobs[id] = job
    }

    private fun probeRemoteFile(
        url: String,
        fallbackName: String,
        fallbackMime: String
    ): ProbeResult {
        val client = networkClient.client()
        val headReq = Request.Builder()
            .url(url)
            .head()
            .header("User-Agent", "VeloceBrowser/1.0 (Android)")
            .build()

        runCatching {
            client.newCall(headReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val len = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                    val acceptRanges = resp.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true
                    val disp = resp.header("Content-Disposition")
                    val mime = resp.header("Content-Type")?.substringBefore(";")?.trim()
                        ?: fallbackMime
                    val name = resolveFileName(url, disp, fallbackName)
                    if (len > 0) {
                        return ProbeResult(len, acceptRanges, name, mime)
                    }
                }
            }
        }

        // Fallback range probe for servers that disallow HEAD
        val rangeReq = Request.Builder()
            .url(url)
            .get()
            .header("Range", "bytes=0-0")
            .header("User-Agent", "VeloceBrowser/1.0 (Android)")
            .build()

        return runCatching {
            client.newCall(rangeReq).execute().use { resp ->
                val contentRange = resp.header("Content-Range")
                val totalFromRange = contentRange?.substringAfterLast("/")?.toLongOrNull() ?: -1L
                val total = if (totalFromRange > 0) totalFromRange else {
                    resp.header("Content-Length")?.toLongOrNull() ?: -1L
                }
                val supportsRange = resp.code == 206 ||
                    resp.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true
                val disp = resp.header("Content-Disposition")
                val mime = resp.header("Content-Type")?.substringBefore(";")?.trim() ?: fallbackMime
                val name = resolveFileName(url, disp, fallbackName)
                ProbeResult(total, supportsRange, name, mime)
            }
        }.getOrElse {
            ProbeResult(-1L, false, fallbackName, fallbackMime)
        }
    }

    private suspend fun downloadMultiThread(
        id: Long,
        url: String,
        totalBytes: Long,
        threads: Int,
        outputFile: File,
        counter: AtomicLong
    ) = coroutineScope {
        val partsDir = File(context.cacheDir, "dl_parts/$id").apply { mkdirs() }
        val chunkSize = totalBytes / threads
        val client = networkClient.client()

        val partFiles = (0 until threads).map { index ->
            val start = index * chunkSize
            val end = if (index == threads - 1) totalBytes - 1 else (start + chunkSize - 1)
            val partFile = File(partsDir, "part_$index.tmp")
            async(Dispatchers.IO) {
                val req = Request.Builder()
                    .url(url)
                    .header("Range", "bytes=$start-$end")
                    .header("User-Agent", "VeloceBrowser/1.0 (Android)")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful && resp.code != 206) {
                        throw IllegalStateException("HTTP ${resp.code} pada thread #$index")
                    }
                    val body = resp.body ?: throw IllegalStateException("Body kosong")
                    body.byteStream().use { input ->
                        FileOutputStream(partFile).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (isActive) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                counter.addAndGet(read.toLong())
                            }
                        }
                    }
                }
                partFile
            }
        }.awaitAll()

        // Merge parts sequentially into final destination
        FileOutputStream(outputFile).use { finalOut ->
            val buffer = ByteArray(64 * 1024)
            for (part in partFiles) {
                FileInputStream(part).use { partIn ->
                    while (true) {
                        val read = partIn.read(buffer)
                        if (read == -1) break
                        finalOut.write(buffer, 0, read)
                    }
                }
                part.delete()
            }
        }
    }

    private suspend fun downloadSingleStream(
        url: String,
        outputFile: File,
        counter: AtomicLong
    ) = coroutineScope {
        val client = networkClient.client()
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "VeloceBrowser/1.0 (Android)")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code}")
            }
            val body = resp.body ?: throw IllegalStateException("Body kosong")
            body.byteStream().use { input ->
                FileOutputStream(outputFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (isActive) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        counter.addAndGet(read.toLong())
                    }
                }
            }
        }
    }

    private fun exportToSystemDownloads(sourceFile: File, mimeType: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, sourceFile.name)
                put(MediaStore.Downloads.MIME_TYPE, mimeType.ifBlank { "application/octet-stream" })
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Veloce")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out, 64 * 1024)
                }
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
    }

    private fun cleanupPartsDir(id: Long) {
        runCatching {
            File(context.cacheDir, "dl_parts/$id").deleteRecursively()
        }
    }

    private fun uniqueDestinationFile(dir: File, desiredName: String): File {
        var candidate = File(dir, desiredName)
        if (!candidate.exists()) return candidate
        val dotIdx = desiredName.lastIndexOf('.')
        val base = if (dotIdx > 0) desiredName.substring(0, dotIdx) else desiredName
        val ext = if (dotIdx > 0) desiredName.substring(dotIdx) else ""
        var counter = 1
        while (candidate.exists()) {
            candidate = File(dir, "${base}_($counter)$ext")
            counter++
        }
        return candidate
    }

    private fun resolveFileName(
        url: String,
        contentDisposition: String?,
        fallback: String?
    ): String {
        if (!contentDisposition.isNullOrBlank()) {
            val match = Regex("filename\\*?=(?:UTF-8''|\"?)([^\";]+)\"?")
                .find(contentDisposition)
            val extracted = match?.groupValues?.getOrNull(1)?.trim()
            if (!extracted.isNullOrBlank()) {
                return sanitizeFileName(extracted)
            }
        }
        val pathSegment = Uri.parse(url).lastPathSegment?.substringBefore("?")?.trim()
        if (!pathSegment.isNullOrBlank() && pathSegment.contains(".")) {
            return sanitizeFileName(pathSegment)
        }
        if (!fallback.isNullOrBlank()) {
            return sanitizeFileName(fallback)
        }
        return "veloce_file_${System.currentTimeMillis()}.bin"
    }

    private fun sanitizeFileName(name: String): String {
        return name.replace(Regex("[^a-zA-Z0-9._\\-() ]"), "_").take(120)
            .ifBlank { "veloce_download.bin" }
    }

    private fun guessMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: "application/octet-stream"
    }
}
