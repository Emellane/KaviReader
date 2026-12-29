package com.kavita.android.data.local

import android.content.Context
import com.kavita.android.data.api.KavitaApiClient
import com.kavita.android.data.model.BookChapterItemDto
import com.kavita.android.data.model.ChapterDto
import com.kavita.android.data.model.DownloadedChapterMeta
import com.kavita.android.data.model.ProgressDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.util.concurrent.ConcurrentHashMap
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
    private val metaMutex = Mutex()
    private val chapterSemaphore = Semaphore(2)
    private val initialized = CompletableDeferred<Unit>()
    private val chapterSizes = mutableMapOf<Int, Long>()
    private val queuedChapterIds = ConcurrentHashMap.newKeySet<Int>()

    @Volatile
    private var downloadsById: Map<Int, DownloadedChapterMeta> = emptyMap()

    private val _downloads = MutableStateFlow<List<DownloadedChapterMeta>>(emptyList())
    val downloads: StateFlow<List<DownloadedChapterMeta>> = _downloads.asStateFlow()

    private val _storageBytes = MutableStateFlow(0L)
    val storageBytes: StateFlow<Long> = _storageBytes.asStateFlow()

    private val _activeProgress = MutableStateFlow<Map<Int, Float>>(emptyMap())
    val activeProgress: StateFlow<Map<Int, Float>> = _activeProgress.asStateFlow()

    private val _activeLabels = MutableStateFlow<Map<Int, String>>(emptyMap())
    val activeLabels: StateFlow<Map<Int, String>> = _activeLabels.asStateFlow()

    init {
        refreshDownloads()
    }

    suspend fun awaitInitialized() {
        initialized.await()
    }

    private fun chapterDir(chapterId: Int): File = File(rootDir, "chapter_$chapterId")
    private fun metaFile(chapterId: Int): File = File(chapterDir(chapterId), "meta.json")

    private fun directorySize(dir: File): Long =
        if (!dir.exists()) 0L else dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    private fun publishDownloadsLocked(list: List<DownloadedChapterMeta>) {
        val sorted = list.sortedByDescending { it.downloadedAt }
        _downloads.value = sorted
        downloadsById = sorted.associateBy { it.chapterId }
    }

    private fun readMeta(file: File): DownloadedChapterMeta? =
        if (!file.exists()) null
        else runCatching { json.decodeFromString<DownloadedChapterMeta>(file.readText()) }.getOrNull()

    private fun writeTextAtomically(file: File, content: String) {
        val parent = file.parentFile?.apply { mkdirs() }
        val tmp = File(parent, "${file.name}.tmp")
        tmp.writeText(content)
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }

    private fun writeMetaAtomically(file: File, meta: DownloadedChapterMeta) {
        writeTextAtomically(file, json.encodeToString(meta))
    }

    private fun refreshDownloadsLocked() {
        val list = mutableListOf<DownloadedChapterMeta>()
        val sizes = mutableMapOf<Int, Long>()
        var total = 0L
        rootDir.listFiles()
            ?.filter { it.isDirectory && it.name.startsWith("chapter_") }
            ?.forEach { dir ->
                val meta = readMeta(File(dir, "meta.json"))
                if (meta == null) {
                    val cid = dir.name.removePrefix("chapter_").toIntOrNull()
                    if (cid == null || !_activeProgress.value.containsKey(cid)) {
                        dir.deleteRecursively()
                    }
                    return@forEach
                }
                val dirSize = directorySize(dir)
                total += dirSize
                list.add(meta)
                sizes[meta.chapterId] = dirSize
            }
        chapterSizes.clear()
        chapterSizes.putAll(sizes)
        publishDownloadsLocked(list)
        _storageBytes.value = total
        if (!initialized.isCompleted) initialized.complete(Unit)
    }

    fun refreshDownloads() {
        scope.launch {
            metaMutex.withLock { refreshDownloadsLocked() }
        }
    }

    fun getDownloadedMeta(chapterId: Int): DownloadedChapterMeta? =
        downloadsById[chapterId]

    fun isDownloaded(chapterId: Int): Boolean =
        downloadsById.containsKey(chapterId)

    fun offlineImageFileHandle(chapterId: Int, page: Int): File =
        File(chapterDir(chapterId), "page_$page.img")

    suspend fun getOfflineImagePages(chapterId: Int): Set<Int> = withContext(Dispatchers.IO) {
        val dir = chapterDir(chapterId)
        val files = dir.listFiles() ?: return@withContext emptySet()
        buildSet {
            for (f in files) {
                val name = f.name
                if (name.startsWith("page_") && name.endsWith(".img") && f.length() > 0L) {
                    name.removePrefix("page_").removeSuffix(".img").toIntOrNull()?.let { add(it) }
                }
            }
        }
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

    suspend fun getOfflinePdfFile(chapterId: Int): File? = withContext(Dispatchers.IO) {
        val f = File(chapterDir(chapterId), "book.pdf")
        if (f.exists() && f.length() > 0L) f else null
    }

    fun updateLocalProgress(chapterId: Int, page: Int, markDirty: Boolean = false) {
        scope.launch {
            metaMutex.withLock {
                val mf = metaFile(chapterId)
                val current = readMeta(mf) ?: return@withLock
                runCatching {
                    val updated = current.copy(
                        lastPageRead = page,
                        dirtyProgress = current.dirtyProgress || markDirty
                    )
                    writeMetaAtomically(mf, updated)
                    val nextList = _downloads.value.map { if (it.chapterId == chapterId) updated else it }
                    publishDownloadsLocked(nextList)
                }
            }
        }
    }

    suspend fun syncPendingProgress(): Int = withContext(Dispatchers.IO) {
        val pending = metaMutex.withLock { _downloads.value.filter { it.dirtyProgress } }
        var synced = 0
        for (meta in pending) {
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
                metaMutex.withLock {
                    runCatching {
                        val mf = metaFile(meta.chapterId)
                        val latest = readMeta(mf) ?: return@withLock
                        // Only clear dirtyProgress if no newer page was saved while saveProgress was in flight
                        if (latest.lastPageRead == meta.lastPageRead) {
                            val cleaned = latest.copy(dirtyProgress = false)
                            writeMetaAtomically(mf, cleaned)
                            val nextList = _downloads.value.map { if (it.chapterId == meta.chapterId) cleaned else it }
                            publishDownloadsLocked(nextList)
                            synced += 1
                        }
                    }
                }
            }
        }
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
        if (!queuedChapterIds.add(chapterId)) return
        _activeProgress.update { it + (chapterId to 0.0f) }
        _activeLabels.update { it + (chapterId to "$fallbackSeriesName — $fallbackChapterTitle") }
        scope.launch {
            try {
                chapterSemaphore.withPermit {
                    _activeProgress.update { it + (chapterId to 0.01f) }
                    val dir = chapterDir(chapterId)
                    try {
                        dir.mkdirs()
                        val info = apiClient.getChapterInfo(chapterId)
                        val progress = apiClient.getProgress(chapterId)
                        val resolvedSeries = info.seriesName.ifBlank { fallbackSeriesName }
                        val resolvedTitle = info.chapterTitle.ifBlank { fallbackChapterTitle }
                        _activeLabels.update { it + (chapterId to "$resolvedSeries — $resolvedTitle") }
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
                                writeTextAtomically(File(dir, "toc.json"), json.encodeToString(toc))
                                downloadPagesInParallel(chapterId, totalPages, concurrency = 3) { page ->
                                    val html = apiClient.getBookPageHtml(chapterId, page)
                                    writeTextAtomically(File(dir, "page_$page.html"), html)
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
                            seriesName = resolvedSeries,
                            chapterTitle = resolvedTitle,
                            format = format,
                            totalPages = totalPages,
                            lastPageRead = progress.pageNum.coerceIn(0, (totalPages - 1).coerceAtLeast(0)),
                            downloadedAt = System.currentTimeMillis()
                        )
                        metaMutex.withLock {
                            writeMetaAtomically(metaFile(chapterId), meta)
                            val newSize = directorySize(dir)
                            val oldSize = chapterSizes.put(chapterId, newSize) ?: 0L
                            val updatedList = _downloads.value.filterNot { it.chapterId == chapterId } + meta
                            publishDownloadsLocked(updatedList)
                            _storageBytes.value = (_storageBytes.value - oldSize + newSize).coerceAtLeast(0L)
                        }
                    } catch (e: CancellationException) {
                        dir.deleteRecursively()
                        throw e
                    } catch (_: Exception) {
                        dir.deleteRecursively()
                    }
                }
            } finally {
                queuedChapterIds.remove(chapterId)
                _activeProgress.update { it - chapterId }
                _activeLabels.update { it - chapterId }
            }
        }
    }

    suspend fun deleteChapter(chapterId: Int) = withContext(Dispatchers.IO) {
        metaMutex.withLock {
            val dir = chapterDir(chapterId)
            val removedBytes = chapterSizes.remove(chapterId) ?: directorySize(dir)
            dir.deleteRecursively()
            publishDownloadsLocked(_downloads.value.filterNot { it.chapterId == chapterId })
            _storageBytes.value = (_storageBytes.value - removedBytes).coerceAtLeast(0L)
        }
    }

    suspend fun deleteAll() = withContext(Dispatchers.IO) {
        metaMutex.withLock {
            rootDir.listFiles()?.forEach { it.deleteRecursively() }
            chapterSizes.clear()
            publishDownloadsLocked(emptyList())
            _storageBytes.value = 0L
        }
    }
}
