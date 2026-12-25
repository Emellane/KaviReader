package com.kavita.android.data.local

import android.content.Context
import com.kavita.android.data.api.KavitaApiClient
import com.kavita.android.data.model.BookChapterItemDto
import com.kavita.android.data.model.ChapterDto
import com.kavita.android.data.model.DownloadedChapterMeta
import com.kavita.android.data.model.ProgressDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class OfflineDownloadManager(
    context: Context,
    private val apiClient: KavitaApiClient
) {
    private val rootDir = File(context.applicationContext.filesDir, "offline_chapters").apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _downloads = MutableStateFlow<List<DownloadedChapterMeta>>(emptyList())
    val downloads: StateFlow<List<DownloadedChapterMeta>> = _downloads.asStateFlow()

    private val _storageBytes = MutableStateFlow(0L)
    val storageBytes: StateFlow<Long> = _storageBytes.asStateFlow()

    private val _activeProgress = MutableStateFlow<Map<Int, Float>>(emptyMap())
    val activeProgress: StateFlow<Map<Int, Float>> = _activeProgress.asStateFlow()

    init {
        scope.launch { refreshDownloads() }
    }

    private fun chapterDir(chapterId: Int): File = File(rootDir, "chapter_$chapterId")
    private fun metaFile(chapterId: Int): File = File(chapterDir(chapterId), "meta.json")

    fun refreshDownloads() {
        val list = rootDir.listFiles()
            ?.filter { it.isDirectory && it.name.startsWith("chapter_") }
            ?.mapNotNull { dir ->
                val mf = File(dir, "meta.json")
                if (!mf.exists()) null
                else runCatching { json.decodeFromString<DownloadedChapterMeta>(mf.readText()) }.getOrNull()
            }
            ?.sortedByDescending { it.downloadedAt }
            ?: emptyList()
        _downloads.value = list
        _storageBytes.value = rootDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun getDownloadedMeta(chapterId: Int): DownloadedChapterMeta? =
        _downloads.value.firstOrNull { it.chapterId == chapterId }
            ?: run {
                val mf = metaFile(chapterId)
                if (mf.exists()) runCatching { json.decodeFromString<DownloadedChapterMeta>(mf.readText()) }.getOrNull()
                else null
            }

    fun isDownloaded(chapterId: Int): Boolean =
        _downloads.value.any { it.chapterId == chapterId } || metaFile(chapterId).exists()

    fun getOfflineImageFile(chapterId: Int, page: Int): File? {
        val f = File(chapterDir(chapterId), "page_$page.img")
        return if (f.exists() && f.length() > 0L) f else null
    }

    suspend fun getOfflineEpubHtml(chapterId: Int, page: Int): String? = withContext(Dispatchers.IO) {
        val f = File(chapterDir(chapterId), "page_$page.html")
        if (f.exists()) f.readText() else null
    }

    suspend fun getOfflineEpubToc(chapterId: Int): List<BookChapterItemDto> = withContext(Dispatchers.IO) {
        val f = File(chapterDir(chapterId), "toc.json")
        if (!f.exists()) return@withContext emptyList()
        runCatching { json.decodeFromString<List<BookChapterItemDto>>(f.readText()) }.getOrDefault(emptyList())
    }

    fun getOfflinePdfFile(chapterId: Int): File? {
        val f = File(chapterDir(chapterId), "book.pdf")
        return if (f.exists() && f.length() > 0L) f else null
    }

    fun updateLocalProgress(chapterId: Int, page: Int, markDirty: Boolean = false) {
        val mf = metaFile(chapterId)
        if (!mf.exists()) return
        scope.launch {
            runCatching {
                val current = json.decodeFromString<DownloadedChapterMeta>(mf.readText())
                val updated = current.copy(
                    lastPageRead = page,
                    dirtyProgress = current.dirtyProgress || markDirty
                )
                mf.writeText(json.encodeToString(updated))
                _downloads.update { list ->
                    list.map { if (it.chapterId == chapterId) updated else it }
                }
            }
        }
    }

    suspend fun syncPendingProgress(): Int = withContext(Dispatchers.IO) {
        var synced = 0
        for (meta in _downloads.value.filter { it.dirtyProgress }) {
            val ok = apiClient.saveProgress(
                ProgressDto(
                    volumeId = meta.volumeId,
                    chapterId = meta.chapterId,
                    pageNum = meta.lastPageRead,
                    seriesId = meta.seriesId,
                    libraryId = meta.libraryId
                )
            )
            if (ok) {
                runCatching {
                    val mf = metaFile(meta.chapterId)
                    if (mf.exists()) {
                        mf.writeText(json.encodeToString(meta.copy(dirtyProgress = false)))
                        synced += 1
                    }
                }
            }
        }
        if (synced > 0) refreshDownloads()
        synced
    }

    fun downloadSeriesChapters(
        chapters: List<ChapterDto>,
        seriesName: String,
        format: Int
    ) {
        chapters.filter { !isDownloaded(it.id) }.forEach { ch ->
            downloadChapter(
                chapterId = ch.id,
                fallbackSeriesName = seriesName,
                fallbackChapterTitle = ch.displayTitle,
                fallbackFormat = format
            )
        }
    }

    private suspend fun downloadPagesInParallel(
        chapterId: Int,
        totalPages: Int,
        concurrency: Int,
        block: suspend (Int) -> Unit
    ) = coroutineScope {
        val semaphore = Semaphore(concurrency)
        val completed = AtomicInteger(0)
        val lastEmitMs = AtomicLong(0L)
        (0 until totalPages).map { page ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    block(page)
                    val done = completed.incrementAndGet()
                    val now = System.currentTimeMillis()
                    val prev = lastEmitMs.get()
                    if (done == totalPages || (now - prev >= 200L && lastEmitMs.compareAndSet(prev, now))) {
                        _activeProgress.update { it + (chapterId to done.toFloat() / totalPages.toFloat()) }
                    }
                }
            }
        }.awaitAll()
    }

    fun downloadChapter(
        chapterId: Int,
        fallbackSeriesName: String,
        fallbackChapterTitle: String,
        fallbackFormat: Int
    ) {
        if (_activeProgress.value.containsKey(chapterId)) return
        scope.launch {
            _activeProgress.update { it + (chapterId to 0.01f) }
            val dir = chapterDir(chapterId)
            try {
                dir.mkdirs()
                val info = apiClient.getChapterInfo(chapterId)
                val progress = apiClient.getProgress(chapterId)
                val format = info.seriesFormat.takeIf { it in 0..4 } ?: fallbackFormat
                val totalPages = info.pages.coerceAtLeast(1)

                when (format) {
                    4 -> {
                        // PDF
                        _activeProgress.update { it + (chapterId to 0.25f) }
                        apiClient.downloadPdfToFile(chapterId, File(dir, "book.pdf"))
                        _activeProgress.update { it + (chapterId to 0.95f) }
                    }

                    3 -> {
                        // EPUB
                        val toc = apiClient.getBookChapters(chapterId)
                        File(dir, "toc.json").writeText(json.encodeToString(toc))
                        downloadPagesInParallel(chapterId, totalPages, concurrency = 3) { page ->
                            val html = apiClient.getBookPageHtml(chapterId, page)
                            File(dir, "page_$page.html").writeText(html)
                        }
                    }

                    else -> {
                        // Images / Manga / CBZ / CBR
                        downloadPagesInParallel(chapterId, totalPages, concurrency = 4) { page ->
                            apiClient.downloadReaderImageToFile(chapterId, page, File(dir, "page_$page.img"))
                        }
                    }
                }

                val meta = DownloadedChapterMeta(
                    chapterId = chapterId,
                    seriesId = info.seriesId,
                    volumeId = info.volumeId,
                    libraryId = info.libraryId,
                    seriesName = info.seriesName.ifBlank { fallbackSeriesName },
                    chapterTitle = info.chapterTitle.ifBlank { fallbackChapterTitle },
                    format = format,
                    totalPages = totalPages,
                    lastPageRead = progress.pageNum.coerceIn(0, (totalPages - 1).coerceAtLeast(0)),
                    downloadedAt = System.currentTimeMillis()
                )
                metaFile(chapterId).writeText(json.encodeToString(meta))
                refreshDownloads()
            } catch (_: Exception) {
                dir.deleteRecursively()
            } finally {
                _activeProgress.update { it - chapterId }
            }
        }
    }

    suspend fun deleteChapter(chapterId: Int) = withContext(Dispatchers.IO) {
        chapterDir(chapterId).deleteRecursively()
        refreshDownloads()
    }

    suspend fun deleteAll() = withContext(Dispatchers.IO) {
        rootDir.listFiles()?.forEach { it.deleteRecursively() }
        refreshDownloads()
    }
}
