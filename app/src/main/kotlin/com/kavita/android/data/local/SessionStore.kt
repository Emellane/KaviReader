package com.kavita.android.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.kavita.android.data.model.AppThemeMode
import com.kavita.android.data.model.EpubTheme
import com.kavita.android.data.model.ImageScaleMode
import com.kavita.android.data.model.ReaderMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "kavita_session")

data class SessionState(
    val serverUrl: String = "",
    val remoteServerUrl: String = "",
    val username: String = "",
    val token: String = "",
    val refreshToken: String = "",
    val apiKey: String = "",
    val kavitaVersion: String = "",
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val readerMode: ReaderMode = ReaderMode.PAGED_LTR,
    val epubTheme: EpubTheme = EpubTheme.DARK,
    val epubFontSize: Int = 18,
    val keepScreenOn: Boolean = true,
    val volumeKeyNav: Boolean = true,
    val dualPageLandscape: Boolean = true,
    val imageScaleMode: ImageScaleMode = ImageScaleMode.FIT,
    val nightFilterAlpha: Float = 0f,
    val libraryListView: Boolean = false
) {
    val isLoggedIn: Boolean get() = serverUrl.isNotBlank() && token.isNotBlank()
}

class SessionStore(private val context: Context) {

    private object Keys {
        val SERVER_URL = stringPreferencesKey("server_url")
        val REMOTE_SERVER_URL = stringPreferencesKey("remote_server_url")
        val USERNAME = stringPreferencesKey("username")
        val TOKEN = stringPreferencesKey("token")
        val REFRESH_TOKEN = stringPreferencesKey("refresh_token")
        val API_KEY = stringPreferencesKey("api_key")
        val KAVITA_VERSION = stringPreferencesKey("kavita_version")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val READER_MODE = stringPreferencesKey("reader_mode")
        val EPUB_THEME = stringPreferencesKey("epub_theme")
        val EPUB_FONT_SIZE = intPreferencesKey("epub_font_size")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val VOLUME_KEY_NAV = booleanPreferencesKey("volume_key_nav")
        val DUAL_PAGE_LANDSCAPE = booleanPreferencesKey("dual_page_landscape")
        val IMAGE_SCALE_MODE = stringPreferencesKey("image_scale_mode")
        val NIGHT_FILTER_ALPHA = floatPreferencesKey("night_filter_alpha")
        val LIBRARY_LIST_VIEW = booleanPreferencesKey("library_list_view")
    }

    val sessionFlow: Flow<SessionState> = context.dataStore.data.map { prefs ->
        SessionState(
            serverUrl = prefs[Keys.SERVER_URL] ?: "",
            remoteServerUrl = prefs[Keys.REMOTE_SERVER_URL] ?: "",
            username = prefs[Keys.USERNAME] ?: "",
            token = prefs[Keys.TOKEN] ?: "",
            refreshToken = prefs[Keys.REFRESH_TOKEN] ?: "",
            apiKey = prefs[Keys.API_KEY] ?: "",
            kavitaVersion = prefs[Keys.KAVITA_VERSION] ?: "",
            themeMode = AppThemeMode.fromKey(prefs[Keys.THEME_MODE]),
            readerMode = ReaderMode.fromKey(prefs[Keys.READER_MODE]),
            epubTheme = EpubTheme.fromKey(prefs[Keys.EPUB_THEME]),
            epubFontSize = prefs[Keys.EPUB_FONT_SIZE] ?: 18,
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
            volumeKeyNav = prefs[Keys.VOLUME_KEY_NAV] ?: true,
            dualPageLandscape = prefs[Keys.DUAL_PAGE_LANDSCAPE] ?: true,
            imageScaleMode = ImageScaleMode.fromKey(prefs[Keys.IMAGE_SCALE_MODE]),
            nightFilterAlpha = prefs[Keys.NIGHT_FILTER_ALPHA] ?: 0f,
            libraryListView = prefs[Keys.LIBRARY_LIST_VIEW] ?: false
        )
    }

    suspend fun current(): SessionState = sessionFlow.first()

    suspend fun saveLogin(
        serverUrl: String,
        username: String,
        token: String,
        refreshToken: String,
        apiKey: String,
        kavitaVersion: String,
        remoteServerUrl: String? = null
    ) {
        val cleanUrl = serverUrl.trim().trimEnd('/')
        context.dataStore.edit { prefs ->
            prefs[Keys.SERVER_URL] = cleanUrl
            if (remoteServerUrl != null) {
                prefs[Keys.REMOTE_SERVER_URL] = remoteServerUrl.trim().trimEnd('/')
            }
            prefs[Keys.USERNAME] = username
            prefs[Keys.TOKEN] = token
            prefs[Keys.REFRESH_TOKEN] = refreshToken
            prefs[Keys.API_KEY] = apiKey
            prefs[Keys.KAVITA_VERSION] = kavitaVersion
        }
    }

    suspend fun updateTokens(token: String, refreshToken: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.TOKEN] = token
            if (refreshToken.isNotBlank()) {
                prefs[Keys.REFRESH_TOKEN] = refreshToken
            }
        }
    }

    suspend fun setRemoteServerUrl(url: String) {
        val clean = url.trim().trimEnd('/')
        context.dataStore.edit { prefs ->
            prefs[Keys.REMOTE_SERVER_URL] = clean
        }
    }

    suspend fun setServerUrl(url: String) {
        val clean = url.trim().trimEnd('/')
        context.dataStore.edit { prefs ->
            prefs[Keys.SERVER_URL] = clean
        }
    }

    suspend fun logout() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.TOKEN)
            prefs.remove(Keys.REFRESH_TOKEN)
            prefs.remove(Keys.API_KEY)
        }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.key }
    }

    suspend fun setReaderMode(mode: ReaderMode) {
        context.dataStore.edit { it[Keys.READER_MODE] = mode.key }
    }

    suspend fun setEpubTheme(theme: EpubTheme) {
        context.dataStore.edit { it[Keys.EPUB_THEME] = theme.key }
    }

    suspend fun setEpubFontSize(size: Int) {
        context.dataStore.edit { it[Keys.EPUB_FONT_SIZE] = size.coerceIn(12, 32) }
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.dataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setVolumeKeyNav(enabled: Boolean) {
        context.dataStore.edit { it[Keys.VOLUME_KEY_NAV] = enabled }
    }

    suspend fun setDualPageLandscape(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DUAL_PAGE_LANDSCAPE] = enabled }
    }

    suspend fun setImageScaleMode(mode: ImageScaleMode) {
        context.dataStore.edit { it[Keys.IMAGE_SCALE_MODE] = mode.key }
    }

    suspend fun setNightFilterAlpha(alpha: Float) {
        context.dataStore.edit { it[Keys.NIGHT_FILTER_ALPHA] = alpha.coerceIn(0f, 0.55f) }
    }

    suspend fun setLibraryListView(isList: Boolean) {
        context.dataStore.edit { it[Keys.LIBRARY_LIST_VIEW] = isList }
    }
}
