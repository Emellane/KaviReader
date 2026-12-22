package com.kavita.android.data

import android.content.Context
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.kavita.android.data.api.AppUpdateChecker
import com.kavita.android.data.api.KavitaApiClient
import com.kavita.android.data.local.OfflineDownloadManager
import com.kavita.android.data.local.SessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class KavitaAppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val sessionStore: SessionStore = SessionStore(appContext)

    @Volatile
    private var cachedToken: String = ""

    @Volatile
    private var cachedApiKey: String = ""

    init {
        appScope.launch {
            sessionStore.sessionFlow.collect { state ->
                cachedToken = state.token
                cachedApiKey = state.apiKey
            }
        }
    }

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

    val updateChecker: AppUpdateChecker = AppUpdateChecker(httpClient)

    val downloadManager: OfflineDownloadManager = OfflineDownloadManager(appContext, apiClient)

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
