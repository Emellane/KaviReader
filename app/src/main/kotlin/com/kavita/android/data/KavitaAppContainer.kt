package com.kavita.android.data

import android.content.Context
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.kavita.android.data.api.AppUpdateChecker
import com.kavita.android.data.api.KavitaApiClient
import com.kavita.android.data.local.OfflineDownloadManager
import com.kavita.android.data.local.SessionStore
import com.kavita.android.data.model.BookmarkDto
import com.kavita.android.data.model.ChapterDto
import com.kavita.android.data.model.CollectionDto
import com.kavita.android.data.model.LibraryDto
import com.kavita.android.data.model.ProgressDto
import com.kavita.android.data.model.ReadingListDto
import com.kavita.android.data.model.SeriesDto
import com.kavita.android.data.model.SeriesMetadataDto
import com.kavita.android.data.model.VolumeDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

data class DashboardSnapshot(
    val libraries: List<LibraryDto>,
    val onDeck: List<SeriesDto>,
    val recentlyAdded: List<SeriesDto>,
    val wantToRead: List<SeriesDto>,
    val allSeries: List<SeriesDto>,
    val collections: List<CollectionDto>,
    val readingLists: List<ReadingListDto>,
    val bookmarks: List<BookmarkDto>,
    val fetchedAtMs: Long
) {
    fun isFresh(ttlMs: Long = 60_000L): Boolean =
        (System.currentTimeMillis() - fetchedAtMs) < ttlMs
}

data class SeriesDetailSnapshot(
    val series: SeriesDto,
    val metadata: SeriesMetadataDto?,
    val volumes: List<VolumeDto>,
    val continueChapter: ChapterDto?,
    val isWantToRead: Boolean,
    val fetchedAtMs: Long
) {
    fun isFresh(ttlMs: Long = 60_000L): Boolean =
        (System.currentTimeMillis() - fetchedAtMs) < ttlMs
}

class KavitaAppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val sessionStore: SessionStore = SessionStore(appContext)

    @Volatile
    private var cachedToken: String = ""

    @Volatile
    private var cachedApiKey: String = ""

    @Volatile
    private var cachedServerUrl: String = ""

    @Volatile
    private var cachedRemoteServerUrl: String = ""

    private val sessionGeneration = AtomicInteger(0)

    init {
        appScope.launch {
            sessionStore.sessionFlow.collect { state ->
                cachedToken = state.token
                cachedApiKey = state.apiKey
                cachedServerUrl = state.serverUrl
                cachedRemoteServerUrl = state.remoteServerUrl
            }
        }
    }

    private fun matchesOrigin(requestUrl: HttpUrl, configuredUrl: String): Boolean {
        val base = configuredUrl.toHttpUrlOrNull() ?: return false
        return requestUrl.scheme == base.scheme &&
            requestUrl.host.equals(base.host, ignoreCase = true) &&
            requestUrl.port == base.port
    }

    private fun isKavitaOrigin(url: HttpUrl): Boolean =
        matchesOrigin(url, cachedServerUrl) || matchesOrigin(url, cachedRemoteServerUrl)

    private val publicHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .dispatcher(
            Dispatcher().apply {
                maxRequests = 48
                maxRequestsPerHost = 12
            }
        )
        .connectionPool(ConnectionPool(12, 5, TimeUnit.MINUTES))
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val original = chain.request()
            if (!isKavitaOrigin(original.url)) {
                return@addInterceptor chain.proceed(original)
            }
            val builder = original.newBuilder()
            val token = cachedToken
            val apiKey = cachedApiKey
            if (original.header("Authorization") == null && token.isNotBlank()) {
                builder.header("Authorization", "Bearer $token")
            }
            if (original.header("x-api-key") == null && apiKey.isNotBlank()) {
                builder.header("x-api-key", apiKey)
            }
            chain.proceed(builder.build())
        }
        .build()

    val apiClient: KavitaApiClient = KavitaApiClient(httpClient, sessionStore)

    val updateChecker: AppUpdateChecker = AppUpdateChecker(publicHttpClient)

    val downloadManager: OfflineDownloadManager = OfflineDownloadManager(appContext, apiClient)

    @Volatile
    var dashboardCache: DashboardSnapshot? = null
        private set

    private val seriesDetailCacheLock = Any()
    private val seriesDetailCache = object : LinkedHashMap<Int, SeriesDetailSnapshot>(24, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, SeriesDetailSnapshot>?): Boolean =
            size > 25
    }

    fun currentSessionGeneration(): Int = sessionGeneration.get()

    fun invalidateDashboardCache() {
        dashboardCache = null
    }

    fun getSeriesDetailCache(seriesId: Int): SeriesDetailSnapshot? = synchronized(seriesDetailCacheLock) {
        seriesDetailCache[seriesId]
    }

    fun storeSeriesDetailCache(seriesId: Int, snapshot: SeriesDetailSnapshot, expectedGeneration: Int): Boolean {
        if (sessionGeneration.get() != expectedGeneration) return false
        synchronized(seriesDetailCacheLock) {
            seriesDetailCache[seriesId] = snapshot
        }
        return true
    }

    fun invalidateSeriesDetailCache(seriesId: Int) = synchronized(seriesDetailCacheLock) {
        seriesDetailCache.remove(seriesId)
    }

    fun flushProgressAsync(progress: ProgressDto) {
        appScope.launch {
            val synced = apiClient.saveProgress(progress)
            if (synced) {
                invalidateDashboardCache()
                invalidateSeriesDetailCache(progress.seriesId)
            }
            downloadManager.updateLocalProgress(progress.chapterId, progress.pageNum, markDirty = !synced)
        }
    }

    fun storeDashboardCache(snapshot: DashboardSnapshot, expectedGeneration: Int): Boolean {
        return if (sessionGeneration.get() == expectedGeneration) {
            dashboardCache = snapshot
            true
        } else {
            false
        }
    }

    fun clearSessionCaches() {
        sessionGeneration.incrementAndGet()
        dashboardCache = null
        apiClient.resetActiveBaseUrl()
        synchronized(seriesDetailCacheLock) {
            seriesDetailCache.clear()
        }
    }

    val imageLoader: ImageLoader = ImageLoader.Builder(appContext)
        .okHttpClient(httpClient)
        .respectCacheHeaders(false)
        .allowRgb565(true)
        .memoryCache {
            MemoryCache.Builder(appContext)
                .maxSizePercent(0.15)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(appContext.cacheDir.resolve("kavita_image_cache"))
                .maxSizeBytes(200L * 1024 * 1024)
                .build()
        }
        .crossfade(false)
        .build()
}
