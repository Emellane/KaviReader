package com.kavita.android.data.local

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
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
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "kavita_session")

private object SessionCrypto {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "kavireader_session_key_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val ENC_PREFIX = "enc:v1:"
    private const val IV_LENGTH_BYTES = 12
    private const val TAG_LENGTH_BITS = 128

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            .apply { init(spec) }
            .generateKey()
    }

    fun encrypt(plain: String): String {
        if (plain.isBlank()) return ""
        if (plain.startsWith(ENC_PREFIX)) return plain
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + encrypted.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
            ENC_PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
        }.getOrElse { "" }
    }

    fun decrypt(stored: String): String {
        if (stored.isBlank()) return ""
        // Graceful migration for legacy plaintext values stored before Keystore encryption
        if (!stored.startsWith(ENC_PREFIX)) return stored
        return runCatching {
            val raw = Base64.decode(stored.removePrefix(ENC_PREFIX), Base64.NO_WRAP)
            if (raw.size <= IV_LENGTH_BYTES) return ""
            val iv = raw.copyOfRange(0, IV_LENGTH_BYTES)
            val ciphertext = raw.copyOfRange(IV_LENGTH_BYTES, raw.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_LENGTH_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.getOrElse { "" }
    }
}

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
            token = SessionCrypto.decrypt(prefs[Keys.TOKEN] ?: ""),
            refreshToken = SessionCrypto.decrypt(prefs[Keys.REFRESH_TOKEN] ?: ""),
            apiKey = SessionCrypto.decrypt(prefs[Keys.API_KEY] ?: ""),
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
            prefs[Keys.TOKEN] = SessionCrypto.encrypt(token)
            prefs[Keys.REFRESH_TOKEN] = SessionCrypto.encrypt(refreshToken)
            prefs[Keys.API_KEY] = SessionCrypto.encrypt(apiKey)
            prefs[Keys.KAVITA_VERSION] = kavitaVersion
        }
    }

    suspend fun updateTokens(token: String, refreshToken: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.TOKEN] = SessionCrypto.encrypt(token)
            if (refreshToken.isNotBlank()) {
                prefs[Keys.REFRESH_TOKEN] = SessionCrypto.encrypt(refreshToken)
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
