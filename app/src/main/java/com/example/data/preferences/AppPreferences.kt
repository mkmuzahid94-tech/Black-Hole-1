package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.AccentOption
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.appDataStore: DataStore<Preferences> by preferencesDataStore(name = "black_hole_prefs")

data class UserPreferencesState(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentOption: AccentOption = AccentOption.ORBITAL_BLUE,
    val animationsEnabled: Boolean = true,
    val languageCode: String = "en",
    val onboardingComplete: Boolean = false,
    val faceGroupingEnabled: Boolean = false,
    val appLockEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val uploadConcurrency: Int = 2,
    val wifiOnlyUpload: Boolean = false,
    val uploadNotifications: Boolean = true,
    val downloadNotifications: Boolean = true,
    val backupNotifications: Boolean = true,
    val autoBackupEnabled: Boolean = false,
    val backupWifiOnly: Boolean = true,
    val backupChargingOnly: Boolean = false,
    val backupIncludeImages: Boolean = true,
    val backupIncludeVideos: Boolean = true,
    val backupIncludeDocs: Boolean = true,
    val backupIncludeOther: Boolean = false,
    val backupFrequencyHours: Int = 12,
    val lastBackupEpochMs: Long = 0L,
    val nextBackupEpochMs: Long = 0L,
    val backupDestinationFolderId: Long = 0L,
    val backupSourceFolderUris: Set<String> = emptySet(),
    val backupExcludedFolders: Set<String> = emptySet(),
    val vaultAutoLockMinutes: Int = 5,
    val vaultRecoveryConfigured: Boolean = false,
    val activeIndexChannelId: Long = 0L,
    val downloadLocationLabel: String = "App Private Downloads"
)

class AppPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_KEY = stringPreferencesKey("accent_key")
        val ANIMATIONS_ENABLED = booleanPreferencesKey("animations_enabled")
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val ONBOARDING_COMPLETE = booleanPreferencesKey("onboarding_complete")
        val FACE_GROUPING_ENABLED = booleanPreferencesKey("face_grouping_enabled")
        val APP_LOCK_ENABLED = booleanPreferencesKey("app_lock_enabled")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val UPLOAD_CONCURRENCY = intPreferencesKey("upload_concurrency")
        val WIFI_ONLY_UPLOAD = booleanPreferencesKey("wifi_only_upload")
        val UPLOAD_NOTIF = booleanPreferencesKey("upload_notif")
        val DOWNLOAD_NOTIF = booleanPreferencesKey("download_notif")
        val BACKUP_NOTIF = booleanPreferencesKey("backup_notif")
        val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
        val BACKUP_WIFI_ONLY = booleanPreferencesKey("backup_wifi_only")
        val BACKUP_CHARGING_ONLY = booleanPreferencesKey("backup_charging_only")
        val BACKUP_IMAGES = booleanPreferencesKey("backup_images")
        val BACKUP_VIDEOS = booleanPreferencesKey("backup_videos")
        val BACKUP_DOCS = booleanPreferencesKey("backup_docs")
        val BACKUP_OTHER = booleanPreferencesKey("backup_other")
        val BACKUP_FREQ_HOURS = intPreferencesKey("backup_freq_hours")
        val LAST_BACKUP_MS = longPreferencesKey("last_backup_ms")
        val NEXT_BACKUP_MS = longPreferencesKey("next_backup_ms")
        val BACKUP_DEST_FOLDER_ID = longPreferencesKey("backup_dest_folder_id")
        val BACKUP_SOURCE_URIS = stringSetPreferencesKey("backup_source_uris")
        val BACKUP_EXCLUDED_FOLDERS = stringSetPreferencesKey("backup_excluded_folders")
        val VAULT_AUTO_LOCK_MIN = intPreferencesKey("vault_auto_lock_min")
        val VAULT_RECOVERY_CONFIGURED = booleanPreferencesKey("vault_recovery_configured")
        val ACTIVE_INDEX_CHANNEL_ID = longPreferencesKey("active_index_channel_id")
        val DOWNLOAD_LOCATION_LABEL = stringPreferencesKey("download_location_label")
    }

    val preferencesFlow: Flow<UserPreferencesState> = context.appDataStore.data.map { prefs ->
        UserPreferencesState(
            themeMode = ThemeMode.fromKey(prefs[Keys.THEME_MODE] ?: "dark"),
            accentOption = AccentOption.fromKey(prefs[Keys.ACCENT_KEY] ?: "blue"),
            animationsEnabled = prefs[Keys.ANIMATIONS_ENABLED] ?: true,
            languageCode = prefs[Keys.LANGUAGE_CODE] ?: "en",
            onboardingComplete = prefs[Keys.ONBOARDING_COMPLETE] ?: false,
            faceGroupingEnabled = prefs[Keys.FACE_GROUPING_ENABLED] ?: false,
            appLockEnabled = prefs[Keys.APP_LOCK_ENABLED] ?: false,
            biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
            uploadConcurrency = prefs[Keys.UPLOAD_CONCURRENCY] ?: 2,
            wifiOnlyUpload = prefs[Keys.WIFI_ONLY_UPLOAD] ?: false,
            uploadNotifications = prefs[Keys.UPLOAD_NOTIF] ?: true,
            downloadNotifications = prefs[Keys.DOWNLOAD_NOTIF] ?: true,
            backupNotifications = prefs[Keys.BACKUP_NOTIF] ?: true,
            autoBackupEnabled = prefs[Keys.AUTO_BACKUP_ENABLED] ?: false,
            backupWifiOnly = prefs[Keys.BACKUP_WIFI_ONLY] ?: true,
            backupChargingOnly = prefs[Keys.BACKUP_CHARGING_ONLY] ?: false,
            backupIncludeImages = prefs[Keys.BACKUP_IMAGES] ?: true,
            backupIncludeVideos = prefs[Keys.BACKUP_VIDEOS] ?: true,
            backupIncludeDocs = prefs[Keys.BACKUP_DOCS] ?: true,
            backupIncludeOther = prefs[Keys.BACKUP_OTHER] ?: false,
            backupFrequencyHours = prefs[Keys.BACKUP_FREQ_HOURS] ?: 12,
            lastBackupEpochMs = prefs[Keys.LAST_BACKUP_MS] ?: 0L,
            nextBackupEpochMs = prefs[Keys.NEXT_BACKUP_MS] ?: 0L,
            backupDestinationFolderId = prefs[Keys.BACKUP_DEST_FOLDER_ID] ?: 0L,
            backupSourceFolderUris = prefs[Keys.BACKUP_SOURCE_URIS] ?: emptySet(),
            backupExcludedFolders = prefs[Keys.BACKUP_EXCLUDED_FOLDERS] ?: emptySet(),
            vaultAutoLockMinutes = prefs[Keys.VAULT_AUTO_LOCK_MIN] ?: 5,
            vaultRecoveryConfigured = prefs[Keys.VAULT_RECOVERY_CONFIGURED] ?: false,
            activeIndexChannelId = prefs[Keys.ACTIVE_INDEX_CHANNEL_ID] ?: 0L,
            downloadLocationLabel = prefs[Keys.DOWNLOAD_LOCATION_LABEL] ?: "App Private Downloads"
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) = update { it[Keys.THEME_MODE] = mode.key }
    suspend fun setAccentOption(accent: AccentOption) = update { it[Keys.ACCENT_KEY] = accent.key }
    suspend fun setAnimationsEnabled(enabled: Boolean) = update { it[Keys.ANIMATIONS_ENABLED] = enabled }
    suspend fun setLanguageCode(code: String) = update { it[Keys.LANGUAGE_CODE] = code }
    suspend fun setOnboardingComplete(done: Boolean) = update { it[Keys.ONBOARDING_COMPLETE] = done }
    suspend fun setFaceGroupingEnabled(enabled: Boolean) = update { it[Keys.FACE_GROUPING_ENABLED] = enabled }
    suspend fun setAppLockEnabled(enabled: Boolean) = update { it[Keys.APP_LOCK_ENABLED] = enabled }
    suspend fun setBiometricEnabled(enabled: Boolean) = update { it[Keys.BIOMETRIC_ENABLED] = enabled }
    suspend fun setUploadConcurrency(count: Int) = update { it[Keys.UPLOAD_CONCURRENCY] = count.coerceIn(1, 4) }
    suspend fun setWifiOnlyUpload(enabled: Boolean) = update { it[Keys.WIFI_ONLY_UPLOAD] = enabled }
    suspend fun setUploadNotifications(enabled: Boolean) = update { it[Keys.UPLOAD_NOTIF] = enabled }
    suspend fun setDownloadNotifications(enabled: Boolean) = update { it[Keys.DOWNLOAD_NOTIF] = enabled }
    suspend fun setBackupNotifications(enabled: Boolean) = update { it[Keys.BACKUP_NOTIF] = enabled }
    suspend fun setAutoBackupEnabled(enabled: Boolean) = update { it[Keys.AUTO_BACKUP_ENABLED] = enabled }
    suspend fun setBackupWifiOnly(enabled: Boolean) = update { it[Keys.BACKUP_WIFI_ONLY] = enabled }
    suspend fun setBackupChargingOnly(enabled: Boolean) = update { it[Keys.BACKUP_CHARGING_ONLY] = enabled }
    suspend fun setBackupIncludeImages(enabled: Boolean) = update { it[Keys.BACKUP_IMAGES] = enabled }
    suspend fun setBackupIncludeVideos(enabled: Boolean) = update { it[Keys.BACKUP_VIDEOS] = enabled }
    suspend fun setBackupIncludeDocs(enabled: Boolean) = update { it[Keys.BACKUP_DOCS] = enabled }
    suspend fun setBackupIncludeOther(enabled: Boolean) = update { it[Keys.BACKUP_OTHER] = enabled }
    suspend fun setBackupFrequencyHours(hours: Int) = update { it[Keys.BACKUP_FREQ_HOURS] = hours }
    suspend fun setBackupTimestamps(lastMs: Long, nextMs: Long) = update {
        it[Keys.LAST_BACKUP_MS] = lastMs
        it[Keys.NEXT_BACKUP_MS] = nextMs
    }
    suspend fun setBackupDestinationFolderId(folderId: Long) = update { it[Keys.BACKUP_DEST_FOLDER_ID] = folderId }
    suspend fun addBackupSourceFolderUri(uri: String) = update {
        val current = it[Keys.BACKUP_SOURCE_URIS] ?: emptySet()
        it[Keys.BACKUP_SOURCE_URIS] = current + uri
    }
    suspend fun removeBackupSourceFolderUri(uri: String) = update {
        val current = it[Keys.BACKUP_SOURCE_URIS] ?: emptySet()
        it[Keys.BACKUP_SOURCE_URIS] = current - uri
    }
    suspend fun setBackupExcludedFolders(names: Set<String>) = update { it[Keys.BACKUP_EXCLUDED_FOLDERS] = names }
    suspend fun setVaultAutoLockMinutes(minutes: Int) = update { it[Keys.VAULT_AUTO_LOCK_MIN] = minutes }
    suspend fun setVaultRecoveryConfigured(configured: Boolean) = update { it[Keys.VAULT_RECOVERY_CONFIGURED] = configured }
    suspend fun setActiveIndexChannelId(channelId: Long) = update { it[Keys.ACTIVE_INDEX_CHANNEL_ID] = channelId }
    suspend fun setDownloadLocationLabel(label: String) = update { it[Keys.DOWNLOAD_LOCATION_LABEL] = label }

    private suspend fun update(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.appDataStore.edit(block)
    }
}
