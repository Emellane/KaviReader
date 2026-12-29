package com.kavita.android.data.api

import com.kavita.android.data.model.GitHubReleaseDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

sealed interface UpdateCheckResult {
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class UpdateAvailable(
        val currentVersion: String,
        val latestVersion: String,
        val releaseNotes: String,
        val apkDownloadUrl: String?,
        val releasePageUrl: String
    ) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

class AppUpdateChecker(
    private val httpClient: OkHttpClient
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    suspend fun checkLatestRelease(currentVersion: String): UpdateCheckResult = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("https://api.github.com/repos/Emellane/KaviReader/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "KaviReader-Android/$currentVersion")
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (response.code == 404) {
                    return@withContext UpdateCheckResult.UpToDate(currentVersion)
                }
                if (!response.isSuccessful) {
                    return@withContext UpdateCheckResult.Error("Erreur GitHub (HTTP ${response.code})")
                }
                val body = response.body?.string().orEmpty()
                val release = json.decodeFromString<GitHubReleaseDto>(body)
                val latestClean = release.tag_name.removePrefix("v").trim()
                if (isNewerVersion(latestClean, currentVersion)) {
                    val apkUrl = release.assets
                        .firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
                        ?.browser_download_url
                        ?.takeIf { it.startsWith("https://", ignoreCase = true) }
                    val safeReleasePageUrl = release.html_url
                        .takeIf { it.startsWith("https://", ignoreCase = true) }
                        ?: "https://github.com/Emellane/KaviReader/releases/latest"
                    UpdateCheckResult.UpdateAvailable(
                        currentVersion = currentVersion,
                        latestVersion = release.tag_name.ifBlank { "v$latestClean" },
                        releaseNotes = release.body.trim().take(400),
                        apkDownloadUrl = apkUrl,
                        releasePageUrl = safeReleasePageUrl
                    )
                } else {
                    UpdateCheckResult.UpToDate(currentVersion)
                }
            }
        }.getOrElse { err ->
            UpdateCheckResult.Error(err.message ?: "Impossible de contacter GitHub.")
        }
    }

    private fun isNewerVersion(remote: String, current: String): Boolean {
        val rParts = remote.split(".").map { it.takeWhile { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        val cParts = current.removePrefix("v").split(".").map { it.takeWhile { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }
}
