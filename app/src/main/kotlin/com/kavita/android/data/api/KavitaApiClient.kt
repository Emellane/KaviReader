package com.kavita.android.data.api

import com.kavita.android.data.local.SessionStore
import com.kavita.android.data.model.BookChapterItemDto
import com.kavita.android.data.model.BookmarkDto
import com.kavita.android.data.model.ChapterDto
import com.kavita.android.data.model.ChapterInfoDto
import com.kavita.android.data.model.CollectionDto
import com.kavita.android.data.model.FileDimensionDto
import com.kavita.android.data.model.FilterStatementDto
import com.kavita.android.data.model.LibraryDto
import com.kavita.android.data.model.LoginRequest
import com.kavita.android.data.model.MarkReadRequest
import com.kavita.android.data.model.ProgressDto
import com.kavita.android.data.model.ReadingListDto
import com.kavita.android.data.model.ReadingListItemDto
import com.kavita.android.data.model.SearchResultGroupDto
import com.kavita.android.data.model.SeriesDto
import com.kavita.android.data.model.SeriesFilterV2Request
import com.kavita.android.data.model.SeriesMetadataDto
import com.kavita.android.data.model.TokenRequestDto
import com.kavita.android.data.model.TokenResponseDto
import com.kavita.android.data.model.UserDto
import com.kavita.android.data.model.VolumeDto
import com.kavita.android.data.model.WantToReadRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.net.URLEncoder

class KavitaApiClient(
    private val httpClient: OkHttpClient,
    private val sessionStore: SessionStore
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        encodeDefaults = true
    }

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val refreshMutex = Mutex()

    @Volatile
    var activeBaseUrl: String = ""
        private set

    fun resetActiveBaseUrl() {
        activeBaseUrl = ""
    }

    fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isBlank()) return ""
        return if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "http://$trimmed"
        }
    }

    private suspend fun candidateUrls(): List<String> {
        val session = sessionStore.current()
        val local = normalizeUrl(session.serverUrl)
        val remote = normalizeUrl(session.remoteServerUrl)
        val list = mutableListOf<String>()
        if (activeBaseUrl.isNotBlank() && (activeBaseUrl == local || activeBaseUrl == remote)) {
            list.add(activeBaseUrl)
        }
        if (local.isNotBlank() && local !in list) list.add(local)
        if (remote.isNotBlank() && remote !in list) list.add(remote)
        return list
    }

    fun effectiveBaseUrl(fallbackServerUrl: String): String =
        activeBaseUrl.ifBlank { normalizeUrl(fallbackServerUrl) }

    suspend fun login(
        serverUrl: String,
        username: String,
        password: String,
        remoteServerUrl: String? = null
    ): UserDto = withContext(Dispatchers.IO) {
        val base = normalizeUrl(serverUrl)
        val cleanRemote = remoteServerUrl?.let { normalizeUrl(it) }
        val payload = json.encodeToString(LoginRequest(username = username, password = password))
        val request = runCatching {
            Request.Builder()
                .url("$base/api/Account/login")
                .post(payload.toRequestBody(jsonMediaType))
                .build()
        }.getOrElse {
            throw IOException("URL du serveur invalide : $base")
        }

        httpClient.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException(
                    if (response.code == 401) "Identifiants invalides."
                    else "Erreur serveur (${response.code}) : ${body.take(160)}"
                )
            }
            val user = json.decodeFromString<UserDto>(body)
            activeBaseUrl = base
            sessionStore.saveLogin(
                serverUrl = base,
                username = user.username.ifBlank { username },
                token = user.token,
                refreshToken = user.refreshToken,
                apiKey = user.apiKey,
                kavitaVersion = user.kavitaVersion,
                remoteServerUrl = cleanRemote
            )
            user
        }
    }

    private suspend fun tryRefreshToken(baseUrl: String, failedToken: String): Boolean = refreshMutex.withLock {
        val session = sessionStore.current()
        if (session.token.isNotBlank() && session.token != failedToken) {
            return@withLock true
        }
        if (session.refreshToken.isBlank() || session.token.isBlank()) return@withLock false
        return@withLock runCatching {
            val payload = json.encodeToString(
                TokenRequestDto(token = session.token, refreshToken = session.refreshToken)
            )
            val request = Request.Builder()
                .url("$baseUrl/api/Account/refresh-token")
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use false
                val body = resp.body?.string().orEmpty()
                val tokens = json.decodeFromString<TokenResponseDto>(body)
                if (tokens.token.isNotBlank()) {
                    sessionStore.updateTokens(tokens.token, tokens.refreshToken)
                    true
                } else {
                    false
                }
            }
        }.getOrDefault(false)
    }

    private suspend fun executeWithFailoverAndRefresh(
        path: String,
        method: String = "GET",
        jsonBody: String? = null
    ): Pair<Int, String> = withContext(Dispatchers.IO) {
        val urls = candidateUrls()
        if (urls.isEmpty()) throw IOException("Aucun serveur Kavita configuré.")

        var lastError: IOException? = null
        for (base in urls) {
            try {
                var token = sessionStore.current().token
                fun buildReq(tok: String): Request {
                    val b = Request.Builder()
                        .url("$base$path")
                        .header("Authorization", "Bearer $tok")
                    return if (method == "POST") {
                        b.post((jsonBody ?: "{}").toRequestBody(jsonMediaType)).build()
                    } else {
                        b.get().build()
                    }
                }

                httpClient.newCall(buildReq(token)).execute().use { resp ->
                    if (resp.code == 401 && tryRefreshToken(base, token)) {
                        val refreshedToken = sessionStore.current().token
                        httpClient.newCall(buildReq(refreshedToken)).execute().use { retryResp ->
                            activeBaseUrl = base
                            return@withContext Pair(retryResp.code, retryResp.body?.string().orEmpty())
                        }
                    }
                    activeBaseUrl = base
                    return@withContext Pair(resp.code, resp.body?.string().orEmpty())
                }
            } catch (e: IOException) {
                lastError = e
            }
        }
        throw lastError ?: IOException("Serveur Kavita injoignable.")
    }

    private suspend inline fun <reified T> getJson(path: String): T {
        val (code, body) = executeWithFailoverAndRefresh(path, method = "GET")
        if (code !in 200..299) throw IOException("Erreur HTTP $code sur $path")
        return json.decodeFromString<T>(body)
    }

    private suspend inline fun <reified Req, reified Res> postJson(path: String, payload: Req): Res {
        val bodyStr = json.encodeToString(payload)
        val (code, body) = executeWithFailoverAndRefresh(path, method = "POST", jsonBody = bodyStr)
        if (code !in 200..299) throw IOException("Erreur HTTP $code sur $path")
        return json.decodeFromString<Res>(body)
    }

    private suspend inline fun <reified Req> postExpectSuccess(path: String, payload: Req) {
        val bodyStr = json.encodeToString(payload)
        val (code, _) = executeWithFailoverAndRefresh(path, method = "POST", jsonBody = bodyStr)
        if (code !in 200..299) throw IOException("Erreur HTTP $code sur $path")
    }

    private suspend fun getText(path: String): String {
        val (code, body) = executeWithFailoverAndRefresh(path, method = "GET")
        if (code !in 200..299) throw IOException("Erreur HTTP $code sur $path")
        return body
    }

    suspend fun getLibraries(): List<LibraryDto> = getJson("/api/Library/libraries")

    suspend fun getOnDeck(pageNumber: Int = 1, pageSize: Int = 20): List<SeriesDto> =
        postJson("/api/Series/on-deck?pageNumber=$pageNumber&pageSize=$pageSize", SeriesFilterV2Request())

    suspend fun getRecentlyAdded(pageNumber: Int = 1, pageSize: Int = 20): List<SeriesDto> =
        postJson("/api/Series/recently-added-v2?pageNumber=$pageNumber&pageSize=$pageSize", SeriesFilterV2Request())

    suspend fun getSeriesByLibrary(libraryId: Int, pageNumber: Int = 1, pageSize: Int = 200): List<SeriesDto> =
        postJson(
            "/api/Series/all-v2?pageNumber=$pageNumber&pageSize=$pageSize",
            SeriesFilterV2Request(
                statements = listOf(
                    FilterStatementDto(
                        comparison = 0, // Equal
                        field = 19,     // Libraries
                        value = libraryId.toString()
                    )
                )
            )
        )

    suspend fun getSeriesByCollection(collectionId: Int): List<SeriesDto> =
        postJson(
            "/api/Series/all-v2?pageNumber=1&pageSize=200",
            SeriesFilterV2Request(
                statements = listOf(
                    FilterStatementDto(
                        comparison = 0, // Equal
                        field = 18,     // CollectionTags
                        value = collectionId.toString()
                    )
                )
            )
        )

    suspend fun getCollections(): List<CollectionDto> = runCatching {
        getJson<List<CollectionDto>>("/api/Collection?ownedOnly=false")
    }.getOrDefault(emptyList())

    suspend fun getReadingLists(): List<ReadingListDto> = runCatching {
        postJson<SeriesFilterV2Request, List<ReadingListDto>>(
            "/api/ReadingList/lists?includePromoted=true&sortByLastModified=true",
            SeriesFilterV2Request()
        )
    }.getOrDefault(emptyList())

    suspend fun getReadingListItems(readingListId: Int): List<ReadingListItemDto> = runCatching {
        getJson<List<ReadingListItemDto>>("/api/ReadingList/items?readingListId=$readingListId")
    }.getOrDefault(emptyList())

    suspend fun getWantToRead(): List<SeriesDto> = runCatching {
        postJson<SeriesFilterV2Request, List<SeriesDto>>(
            "/api/want-to-read/v2?pageNumber=1&pageSize=100",
            SeriesFilterV2Request()
        )
    }.getOrDefault(emptyList())

    suspend fun isSeriesWantToRead(seriesId: Int): Boolean = runCatching {
        getText("/api/want-to-read?seriesId=$seriesId").trim().equals("true", ignoreCase = true)
    }.getOrDefault(false)

    suspend fun addWantToRead(seriesId: Int) =
        postExpectSuccess("/api/want-to-read/add-series", WantToReadRequest(listOf(seriesId)))

    suspend fun removeWantToRead(seriesId: Int) =
        postExpectSuccess("/api/want-to-read/remove-series", WantToReadRequest(listOf(seriesId)))

    suspend fun getSeriesDetail(seriesId: Int): SeriesDto = getJson("/api/Series/$seriesId")

    suspend fun getSeriesMetadata(seriesId: Int): SeriesMetadataDto =
        getJson("/api/Series/metadata?seriesId=$seriesId")

    suspend fun getVolumes(seriesId: Int): List<VolumeDto> =
        getJson("/api/Series/volumes?seriesId=$seriesId")

    suspend fun getContinuePoint(seriesId: Int): ChapterDto? = runCatching {
        getJson<ChapterDto>("/api/Reader/continue-point?seriesId=$seriesId")
    }.getOrNull()

    suspend fun getChapterInfo(chapterId: Int): ChapterInfoDto =
        getJson("/api/Reader/chapter-info?chapterId=$chapterId")

    suspend fun getProgress(chapterId: Int): ProgressDto = runCatching {
        getJson<ProgressDto>("/api/Reader/get-progress?chapterId=$chapterId")
    }.getOrDefault(ProgressDto(chapterId = chapterId))

    suspend fun getNextChapter(seriesId: Int, volumeId: Int, currentChapterId: Int): Int? = runCatching {
        val id = getText("/api/Reader/next-chapter?seriesId=$seriesId&volumeId=$volumeId&currentChapterId=$currentChapterId")
            .trim().toIntOrNull()
        if (id != null && id > 0) id else null
    }.getOrNull()

    suspend fun getPrevChapter(seriesId: Int, volumeId: Int, currentChapterId: Int): Int? = runCatching {
        val id = getText("/api/Reader/prev-chapter?seriesId=$seriesId&volumeId=$volumeId&currentChapterId=$currentChapterId")
            .trim().toIntOrNull()
        if (id != null && id > 0) id else null
    }.getOrNull()

    suspend fun markSeriesRead(seriesId: Int) =
        postExpectSuccess("/api/Reader/mark-read", MarkReadRequest(seriesId = seriesId))

    suspend fun markSeriesUnread(seriesId: Int) =
        postExpectSuccess("/api/Reader/mark-unread", MarkReadRequest(seriesId = seriesId))

    suspend fun saveProgress(progress: ProgressDto): Boolean = runCatching {
        val bodyStr = json.encodeToString(progress)
        val (code, _) = executeWithFailoverAndRefresh("/api/Reader/progress", method = "POST", jsonBody = bodyStr)
        code in 200..299
    }.getOrDefault(false)

    suspend fun getAllSeries(pageSize: Int = 300): List<SeriesDto> = runCatching {
        postJson<SeriesFilterV2Request, List<SeriesDto>>(
            "/api/Series/all-v2?pageNumber=1&pageSize=$pageSize",
            SeriesFilterV2Request()
        )
    }.getOrDefault(emptyList())

    suspend fun getChapterBookmarks(chapterId: Int): List<BookmarkDto> = runCatching {
        getJson<List<BookmarkDto>>("/api/Reader/chapter-bookmarks?chapterId=$chapterId")
    }.getOrDefault(emptyList())

    suspend fun getAllBookmarks(): List<BookmarkDto> = runCatching {
        postJson<SeriesFilterV2Request, List<BookmarkDto>>(
            "/api/Reader/all-bookmarks",
            SeriesFilterV2Request()
        )
    }.getOrDefault(emptyList())

    suspend fun getFileDimensions(chapterId: Int): List<FileDimensionDto> = runCatching {
        getJson<List<FileDimensionDto>>("/api/Reader/file-dimensions?chapterId=$chapterId")
    }.getOrDefault(emptyList())

    suspend fun bookmarkPage(dto: BookmarkDto): Boolean = runCatching {
        val bodyStr = json.encodeToString(dto)
        val (code, _) = executeWithFailoverAndRefresh("/api/Reader/bookmark", method = "POST", jsonBody = bodyStr)
        code in 200..299
    }.getOrDefault(false)

    suspend fun unbookmarkPage(dto: BookmarkDto): Boolean = runCatching {
        val bodyStr = json.encodeToString(dto)
        val (code, _) = executeWithFailoverAndRefresh("/api/Reader/unbookmark", method = "POST", jsonBody = bodyStr)
        code in 200..299
    }.getOrDefault(false)

    suspend fun getBookChapters(chapterId: Int): List<BookChapterItemDto> = runCatching {
        getJson<List<BookChapterItemDto>>("/api/Book/$chapterId/chapters")
    }.getOrDefault(emptyList())

    suspend fun getBookPageHtml(chapterId: Int, page: Int): String =
        getText("/api/Book/$chapterId/book-page?page=$page")

    suspend fun search(query: String): SearchResultGroupDto {
        val encoded = URLEncoder.encode(query, "UTF-8")
        return getJson("/api/Search/search?queryString=$encoded&includeChapterAndFiles=false")
    }

    private suspend fun downloadBinary(path: String, destFile: File): File = withContext(Dispatchers.IO) {
        val urls = candidateUrls()
        var lastErr: IOException? = null
        for (base in urls) {
            try {
                fun buildReq(tok: String): Request = Request.Builder()
                    .url("$base$path")
                    .header("Authorization", "Bearer $tok")
                    .get()
                    .build()

                val initialToken = sessionStore.current().token
                val firstResponse = httpClient.newCall(buildReq(initialToken)).execute()
                val responseToRead: Response = if (firstResponse.code == 401 && tryRefreshToken(base, initialToken)) {
                    firstResponse.close()
                    val refreshedToken = sessionStore.current().token
                    httpClient.newCall(buildReq(refreshedToken)).execute()
                } else {
                    firstResponse
                }

                responseToRead.use { response: Response ->
                    if (!response.isSuccessful) {
                        throw IOException("Échec téléchargement (HTTP ${response.code})")
                    }
                    val body = response.body ?: throw IOException("Réponse vide")
                    destFile.parentFile?.mkdirs()
                    val partFile = File(destFile.parentFile, "${destFile.name}.part")
                    try {
                        body.byteStream().use { input ->
                            partFile.outputStream().use { output ->
                                input.copyTo(output)
                            }
                        }
                        if (destFile.exists() && !destFile.delete()) {
                            partFile.copyTo(destFile, overwrite = true)
                            partFile.delete()
                        } else if (!partFile.renameTo(destFile)) {
                            partFile.copyTo(destFile, overwrite = true)
                            partFile.delete()
                        }
                    } catch (e: Throwable) {
                        partFile.delete()
                        throw e
                    }
                    activeBaseUrl = base
                    return@withContext destFile
                }
            } catch (e: IOException) {
                lastErr = e
            }
        }
        throw lastErr ?: IOException("Impossible de télécharger le fichier.")
    }

    suspend fun downloadPdfToFile(chapterId: Int, destFile: File): File {
        val apiKey = sessionStore.current().apiKey
        return downloadBinary("/api/Reader/pdf?chapterId=$chapterId&apiKey=$apiKey", destFile)
    }

    suspend fun downloadReaderImageToFile(chapterId: Int, page: Int, destFile: File): File {
        val apiKey = sessionStore.current().apiKey
        return downloadBinary(
            "/api/Reader/image?chapterId=$chapterId&page=$page&apiKey=$apiKey&extractPdf=false",
            destFile
        )
    }

    fun seriesCoverUrl(baseUrl: String, apiKey: String, seriesId: Int): String {
        val root = effectiveBaseUrl(baseUrl)
        return "$root/api/Image/series-cover?seriesId=$seriesId&apiKey=$apiKey"
    }

    fun readerImageUrl(baseUrl: String, apiKey: String, chapterId: Int, page: Int): String {
        val root = effectiveBaseUrl(baseUrl)
        return "$root/api/Reader/image?chapterId=$chapterId&page=$page&apiKey=$apiKey&extractPdf=false"
    }
}
