package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.MyBlackHoleApp
import com.example.data.local.*
import com.example.data.preferences.UserPreferencesState
import com.example.telegram.TelegramAuthResult
import com.example.telegram.TelegramConfig
import com.example.ui.theme.AccentOption
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File

data class TelegramAuthUiState(
    val countryCode: String = "+880",
    val phoneNumber: String = "",
    val phoneCodeHash: String = "",
    val verificationCode: String = "",
    val twoStepHint: String = "",
    val twoStepPassword: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val resendSecondsRemaining: Int = 0,
    val needsTwoStep: Boolean = false,
    val authenticated: Boolean = false
)

data class StorageSetupUiState(
    val channelTitle: String = "My Black Hole Storage",
    val createIndexChannel: Boolean = true,
    val isSettingUp: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val completed: Boolean = false
)

data class VaultUiState(
    val isUnlocked: Boolean = false,
    val hasPinConfigured: Boolean = false,
    val errorMessage: String? = null,
    val generatedRecoveryCode: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as MyBlackHoleApp
    val repository = app.repository

    val preferences: StateFlow<UserPreferencesState> = repository.preferences.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferencesState())

    val account: StateFlow<UserAccountEntity?> = repository.accountFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val allFolders: StateFlow<List<CloudFolderEntity>> = repository.allFoldersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allFiles: StateFlow<List<CloudFileEntity>> = repository.allFilesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentFiles: StateFlow<List<CloudFileEntity>> = repository.recentFilesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val galleryMedia: StateFlow<List<CloudFileEntity>> = repository.galleryMediaFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val audioFiles: StateFlow<List<CloudFileEntity>> = repository.audioFilesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteFiles: StateFlow<List<CloudFileEntity>> = repository.favoriteFilesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteFolders: StateFlow<List<CloudFolderEntity>> = repository.favoriteFoldersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val fileMetadata: StateFlow<List<FileMetadataEntity>> = repository.fileMetadataFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val telegramChannels: StateFlow<List<TelegramChannelEntity>> = repository.telegramChannelsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val uploadTasks: StateFlow<List<UploadTaskEntity>> = repository.uploadTasksFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloadTasks: StateFlow<List<DownloadTaskEntity>> = repository.downloadTasksFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val backupTasks: StateFlow<List<BackupTaskEntity>> = repository.backupTasksFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activityLogs: StateFlow<List<ActivityLogEntity>> = repository.activityLogsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pairedDevices: StateFlow<List<PairedDeviceEntity>> = repository.pairedDevicesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val shareRecords: StateFlow<List<ShareRecordEntity>> = repository.shareRecordsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val vaultItems: StateFlow<List<VaultMetadataEntity>> = repository.vaultItemsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val totalFileCount: StateFlow<Int> = repository.totalFileCountFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val totalIndexedBytes: StateFlow<Long> = repository.totalIndexedBytesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val pendingUploadCount: StateFlow<Int> = repository.pendingUploadCountFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val completedBackupCount: StateFlow<Int> = repository.completedBackupCountFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val failedBackupCount: StateFlow<Int> = repository.failedBackupCountFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val pendingBackupCount: StateFlow<Int> = repository.pendingBackupCountFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val vaultTotalBytes: StateFlow<Long> = repository.vaultTotalBytesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    val isOnline: StateFlow<Boolean> = repository.networkMonitor.isOnline
    val isWifi: StateFlow<Boolean> = repository.networkMonitor.isWifi

    private val _localCacheBytes = MutableStateFlow(0L)
    val localCacheBytes: StateFlow<Long> = _localCacheBytes.asStateFlow()

    private val _authUi = MutableStateFlow(TelegramAuthUiState())
    val authUi: StateFlow<TelegramAuthUiState> = _authUi.asStateFlow()

    private val _storageSetupUi = MutableStateFlow(StorageSetupUiState())
    val storageSetupUi: StateFlow<StorageSetupUiState> = _storageSetupUi.asStateFlow()

    private val _vaultUi = MutableStateFlow(
        VaultUiState(hasPinConfigured = repository.crypto.hasPinConfigured())
    )
    val vaultUi: StateFlow<VaultUiState> = _vaultUi.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isCreatingExternalShare = MutableStateFlow(false)
    val isCreatingExternalShare: StateFlow<Boolean> = _isCreatingExternalShare.asStateFlow()

    private val _isSyncingTelegram = MutableStateFlow(false)
    val isSyncingTelegram: StateFlow<Boolean> = _isSyncingTelegram.asStateFlow()

    private val _selectedExplorerChannelId = MutableStateFlow<Long?>(null)
    val selectedExplorerChannelId: StateFlow<Long?> = _selectedExplorerChannelId.asStateFlow()

    val selectedChannelMessages: StateFlow<List<TelegramMessageEntity>> = _selectedExplorerChannelId
        .flatMapLatest { cid ->
            if (cid == null) flowOf(emptyList()) else repository.observeChannelMessages(cid)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isAppLocked = MutableStateFlow(false)
    val isAppLocked: StateFlow<Boolean> = _isAppLocked.asStateFlow()

    init {
        viewModelScope.launch {
            repository.recoverInterruptedTasks()
            repository.ensureInitialFoldersExist()
            refreshCacheSize()
            val prefsNow = repository.preferences.preferencesFlow.first()
            if (prefsNow.appLockEnabled && repository.crypto.hasPinConfigured()) {
                _isAppLocked.value = true
            }
        }
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun refreshCacheSize() {
        viewModelScope.launch {
            _localCacheBytes.value = repository.calculateLocalCacheBytes()
        }
    }

    fun clearLocalCache() {
        viewModelScope.launch {
            _localCacheBytes.value = repository.clearLocalCache()
            _actionMessage.value = "Local cache cleared."
        }
    }

    fun isTelegramApiConfigured(): Boolean = TelegramConfig.isApiConfigured()
    fun isShareBackendConfigured(): Boolean = TelegramConfig.isShareBackendConfigured()

    // --- Onboarding & Preferences ---
    fun completeOnboarding() {
        viewModelScope.launch { repository.preferences.setOnboardingComplete(true) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.preferences.setThemeMode(mode) }
    }

    fun setAccentOption(accent: AccentOption) {
        viewModelScope.launch { repository.preferences.setAccentOption(accent) }
    }

    fun setAnimationsEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.preferences.setAnimationsEnabled(enabled) }
    }

    fun setLanguageCode(code: String) {
        viewModelScope.launch { repository.preferences.setLanguageCode(code) }
    }

    fun setFaceGroupingEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.preferences.setFaceGroupingEnabled(enabled)
            if (enabled) repository.runOnDeviceFaceScan()
        }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.preferences.setAppLockEnabled(enabled) }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.preferences.setBiometricEnabled(enabled) }
    }

    fun setUploadConcurrency(count: Int) {
        viewModelScope.launch { repository.preferences.setUploadConcurrency(count) }
    }

    fun setWifiOnlyUpload(enabled: Boolean) {
        viewModelScope.launch { repository.preferences.setWifiOnlyUpload(enabled) }
    }

    fun setNotificationPrefs(upload: Boolean, download: Boolean, backup: Boolean) {
        viewModelScope.launch {
            repository.preferences.setUploadNotifications(upload)
            repository.preferences.setDownloadNotifications(download)
            repository.preferences.setBackupNotifications(backup)
        }
    }

    // --- Telegram MTProto Authentication ---
    fun updatePhone(countryCode: String, phone: String) {
        _authUi.update { it.copy(countryCode = countryCode, phoneNumber = phone, errorMessage = null) }
    }

    fun updateVerificationCode(code: String) {
        _authUi.update { it.copy(verificationCode = code.filter { ch -> ch.isDigit() }, errorMessage = null) }
    }

    fun updateTwoStepPassword(pwd: String) {
        _authUi.update { it.copy(twoStepPassword = pwd, errorMessage = null) }
    }

    fun requestVerificationCode(onCodeSent: () -> Unit) {
        val state = _authUi.value
        val fullPhone = "${state.countryCode}${state.phoneNumber.trim()}"
        if (state.phoneNumber.trim().length < 6) {
            _authUi.update { it.copy(errorMessage = "Enter a valid phone number.") }
            return
        }
        viewModelScope.launch {
            _authUi.update { it.copy(isLoading = true, errorMessage = null) }
            val res = repository.sendTelegramCode(fullPhone)
            if (res.isSuccess) {
                val info = res.getOrThrow()
                _authUi.update {
                    it.copy(
                        isLoading = false,
                        phoneCodeHash = info.phoneCodeHash,
                        resendSecondsRemaining = info.timeoutSeconds
                    )
                }
                startResendTimer()
                onCodeSent()
            } else {
                _authUi.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = res.exceptionOrNull()?.message ?: "Unable to request verification code."
                    )
                }
            }
        }
    }

    private fun startResendTimer() {
        viewModelScope.launch {
            while (_authUi.value.resendSecondsRemaining > 0) {
                delay(1000L)
                _authUi.update { it.copy(resendSecondsRemaining = (it.resendSecondsRemaining - 1).coerceAtLeast(0)) }
            }
        }
    }

    fun submitVerificationCode(
        onAuthenticated: () -> Unit,
        onTwoStepRequired: () -> Unit
    ) {
        val state = _authUi.value
        val fullPhone = "${state.countryCode}${state.phoneNumber.trim()}"
        if (state.verificationCode.length < 4) {
            _authUi.update { it.copy(errorMessage = "Enter the verification code sent by Telegram.") }
            return
        }
        viewModelScope.launch {
            _authUi.update { it.copy(isLoading = true, errorMessage = null) }
            val res = repository.verifyTelegramCode(fullPhone, state.phoneCodeHash, state.verificationCode)
            res.fold(
                onSuccess = { auth ->
                    when (auth) {
                        is TelegramAuthResult.Authenticated -> {
                            _authUi.update { it.copy(isLoading = false, authenticated = true) }
                            onAuthenticated()
                        }
                        is TelegramAuthResult.TwoFactorRequired -> {
                            _authUi.update {
                                it.copy(
                                    isLoading = false,
                                    needsTwoStep = true,
                                    twoStepHint = auth.hint
                                )
                            }
                            onTwoStepRequired()
                        }
                    }
                },
                onFailure = { err ->
                    _authUi.update {
                        it.copy(isLoading = false, errorMessage = err.message ?: "Verification failed.")
                    }
                }
            )
        }
    }

    fun submitTwoStepPassword(onAuthenticated: () -> Unit) {
        val state = _authUi.value
        val fullPhone = "${state.countryCode}${state.phoneNumber.trim()}"
        if (state.twoStepPassword.isEmpty()) {
            _authUi.update { it.copy(errorMessage = "Enter your Telegram Two-Step Verification password.") }
            return
        }
        viewModelScope.launch {
            _authUi.update { it.copy(isLoading = true, errorMessage = null) }
            val res = repository.verifyTwoStepPassword(fullPhone, state.twoStepPassword)
            res.fold(
                onSuccess = {
                    _authUi.update { it.copy(isLoading = false, authenticated = true, twoStepPassword = "") }
                    onAuthenticated()
                },
                onFailure = { err ->
                    _authUi.update {
                        it.copy(isLoading = false, errorMessage = err.message ?: "Incorrect cloud password.")
                    }
                }
            )
        }
    }

    fun updateStorageSetup(title: String, createIndex: Boolean) {
        _storageSetupUi.update { it.copy(channelTitle = title, createIndexChannel = createIndex, errorMessage = null) }
    }

    fun runStorageSetup(onDone: () -> Unit) {
        val state = _storageSetupUi.value
        viewModelScope.launch {
            _storageSetupUi.update { it.copy(isSettingUp = true, errorMessage = null, statusMessage = "Provisioning private Telegram storage channel...") }
            val res = repository.setupStorageChannels(state.channelTitle, state.createIndexChannel)
            res.fold(
                onSuccess = { msg ->
                    _storageSetupUi.update {
                        it.copy(isSettingUp = false, statusMessage = msg, completed = true)
                    }
                    onDone()
                },
                onFailure = { err ->
                    _storageSetupUi.update {
                        it.copy(isSettingUp = false, errorMessage = err.message ?: "Storage setup failed.")
                    }
                }
            )
        }
    }

    fun disconnectTelegram() {
        viewModelScope.launch {
            repository.disconnectTelegram()
            _authUi.value = TelegramAuthUiState()
            _actionMessage.value = "Telegram session disconnected."
        }
    }

    fun syncTelegramDialogs() {
        viewModelScope.launch {
            _isSyncingTelegram.value = true
            val res = repository.syncTelegramDialogs()
            _isSyncingTelegram.value = false
            _actionMessage.value = res.fold(
                onSuccess = { count -> "Synced $count accessible Telegram dialog(s)." },
                onFailure = { err -> err.message ?: "Unable to sync Telegram dialogs." }
            )
        }
    }

    fun inspectExplorerChannel(channelId: Long) {
        _selectedExplorerChannelId.value = channelId
        viewModelScope.launch {
            _isSyncingTelegram.value = true
            val res = repository.syncChannelMessages(channelId)
            _isSyncingTelegram.value = false
            res.onFailure { err ->
                _actionMessage.value = err.message ?: "Unable to load channel messages."
            }
        }
    }

    fun closeExplorerChannelMessages() {
        _selectedExplorerChannelId.value = null
    }

    fun verifyExplorerChannel(channelId: Long) {
        viewModelScope.launch {
            _isSyncingTelegram.value = true
            val res = repository.verifyStorageChannel(channelId)
            _isSyncingTelegram.value = false
            _actionMessage.value = res.fold(
                onSuccess = { ch -> "Verified access to \"${ch.title}\"." },
                onFailure = { err -> err.message ?: "Channel verification failed." }
            )
        }
    }

    fun syncMetadataToIndexChannel() {
        viewModelScope.launch {
            _isSyncingTelegram.value = true
            val res = repository.syncMetadataToIndexChannel()
            _isSyncingTelegram.value = false
            _actionMessage.value = res.fold(
                onSuccess = { remote -> "Index manifest synced to Telegram (message #${remote.messageId})." },
                onFailure = { err -> err.message ?: "Failed to sync index metadata." }
            )
        }
    }

    fun restoreFromIndexChannel() {
        viewModelScope.launch {
            _isSyncingTelegram.value = true
            val res = repository.restoreFromIndexChannel()
            _isSyncingTelegram.value = false
            _actionMessage.value = res.fold(
                onSuccess = { count -> "Restored $count file reference(s) from Index channel." },
                onFailure = { err -> err.message ?: "Failed to restore from Index channel." }
            )
        }
    }

    // --- Folders & Files ---
    fun createFolder(name: String, parentId: Long?, colorHex: Long) {
        viewModelScope.launch {
            val res = repository.createFolder(name, parentId, colorHex)
            _actionMessage.value = if (res.isSuccess) "Folder \"$name\" created." else res.exceptionOrNull()?.message
        }
    }

    fun renameFolder(folderId: Long, newName: String) {
        viewModelScope.launch { repository.renameFolder(folderId, newName) }
    }

    fun updateFolderColor(folderId: Long, colorHex: Long) {
        viewModelScope.launch { repository.updateFolderColor(folderId, colorHex) }
    }

    fun togglePinFolder(folderId: Long) {
        viewModelScope.launch { repository.togglePinFolder(folderId) }
    }

    fun toggleFavoriteFolder(folderId: Long) {
        viewModelScope.launch { repository.toggleFavoriteFolder(folderId) }
    }

    fun deleteFolder(folderId: Long) {
        viewModelScope.launch { repository.deleteFolder(folderId) }
    }

    fun enqueueUploads(uris: List<Uri>, folderId: Long, wifiOnly: Boolean) {
        viewModelScope.launch {
            val res = repository.enqueueUploads(uris, folderId, wifiOnly)
            _actionMessage.value = res.fold(
                onSuccess = { count -> if (count > 0) "Queued $count file(s) for MTProto upload." else "No new files queued." },
                onFailure = { err -> err.message ?: "Unable to queue upload." }
            )
        }
    }

    fun pauseUpload(taskId: Long) { viewModelScope.launch { repository.pauseUpload(taskId) } }
    fun resumeOrRetryUpload(taskId: Long) { repository.startUploadJob(taskId) }
    fun cancelUpload(taskId: Long) { viewModelScope.launch { repository.cancelUpload(taskId) } }

    fun downloadFile(file: CloudFileEntity) {
        viewModelScope.launch {
            val res = repository.downloadFile(file)
            _actionMessage.value = res.fold(
                onSuccess = { "Downloaded ${file.name}." },
                onFailure = { it.message ?: "Download failed." }
            )
            refreshCacheSize()
        }
    }

    fun toggleFavoriteFile(fileId: Long) { viewModelScope.launch { repository.toggleFavoriteFile(fileId) } }
    fun renameFile(fileId: Long, newName: String) { viewModelScope.launch { repository.renameFile(fileId, newName) } }
    fun moveFiles(fileIds: List<Long>, targetFolderId: Long) { viewModelScope.launch { repository.moveFiles(fileIds, targetFolderId) } }
    fun copyFiles(fileIds: List<Long>, targetFolderId: Long) { viewModelScope.launch { repository.copyFiles(fileIds, targetFolderId) } }
    fun deleteFiles(fileIds: List<Long>, deleteRemote: Boolean) {
        viewModelScope.launch {
            val res = repository.deleteFiles(fileIds, deleteRemote)
            res.onFailure { err ->
                _actionMessage.value = err.message ?: "Failed to delete file(s)."
            }
        }
    }
    fun markFileAccessed(fileId: Long) { viewModelScope.launch { repository.markFileAccessed(fileId) } }

    fun scanFacesOnDevice() {
        viewModelScope.launch {
            val found = repository.runOnDeviceFaceScan()
            _actionMessage.value = "On-device face scan finished ($found face detection(s) grouped locally)."
        }
    }

    // --- Backup ---
    fun updateAutoBackupConfig(
        enabled: Boolean,
        frequencyHours: Int,
        wifiOnly: Boolean,
        chargingOnly: Boolean
    ) {
        viewModelScope.launch {
            repository.applyAutoBackupConfig(enabled, frequencyHours, wifiOnly, chargingOnly)
        }
    }

    fun updateBackupFileTypes(images: Boolean, videos: Boolean, docs: Boolean, other: Boolean) {
        viewModelScope.launch {
            repository.preferences.setBackupIncludeImages(images)
            repository.preferences.setBackupIncludeVideos(videos)
            repository.preferences.setBackupIncludeDocs(docs)
            repository.preferences.setBackupIncludeOther(other)
        }
    }

    fun setBackupDestinationFolder(folderId: Long) {
        viewModelScope.launch { repository.preferences.setBackupDestinationFolderId(folderId) }
    }

    fun addBackupSourceFolder(uriString: String) {
        viewModelScope.launch { repository.preferences.addBackupSourceFolderUri(uriString) }
    }

    fun removeBackupSourceFolder(uriString: String) {
        viewModelScope.launch { repository.preferences.removeBackupSourceFolderUri(uriString) }
    }

    fun triggerManualBackup() {
        repository.runBackupNow(preferences.value.backupWifiOnly)
        _actionMessage.value = "Backup worker scheduled."
    }

    // --- Private Vault ---
    fun setupVaultPin(pin: String) {
        if (pin.length < 4) {
            _vaultUi.update { it.copy(errorMessage = "PIN must be at least 4 digits.") }
            return
        }
        repository.crypto.setPin(pin)
        val recovery = repository.crypto.generateAndStoreRecoveryCode()
        viewModelScope.launch { repository.preferences.setVaultRecoveryConfigured(true) }
        _vaultUi.update {
            it.copy(
                hasPinConfigured = true,
                isUnlocked = true,
                errorMessage = null,
                generatedRecoveryCode = recovery
            )
        }
    }

    fun unlockVaultWithPin(pin: String): Boolean {
        val ok = repository.crypto.verifyPin(pin)
        _vaultUi.update {
            it.copy(
                isUnlocked = ok,
                errorMessage = if (ok) null else "Incorrect Vault PIN."
            )
        }
        return ok
    }

    fun unlockVaultWithBiometric() {
        _vaultUi.update { it.copy(isUnlocked = true, errorMessage = null) }
    }

    fun lockVault() {
        repository.clearVaultPreviewCache()
        _vaultUi.update { it.copy(isUnlocked = false, errorMessage = null) }
    }

    fun onAppBackgrounded() {
        lockVault()
        if (preferences.value.appLockEnabled && _vaultUi.value.hasPinConfigured) {
            _isAppLocked.value = true
        }
    }

    fun unlockAppWithPin(pin: String): Boolean {
        val ok = repository.crypto.verifyPin(pin)
        if (ok) {
            _isAppLocked.value = false
        }
        return ok
    }

    fun unlockAppWithBiometric() {
        _isAppLocked.value = false
    }

    fun changeVaultPin(currentPin: String, newPin: String): Boolean {
        if (!repository.crypto.verifyPin(currentPin)) {
            _vaultUi.update { it.copy(errorMessage = "Current PIN is incorrect.") }
            return false
        }
        if (newPin.length < 4) {
            _vaultUi.update { it.copy(errorMessage = "New PIN must be at least 4 digits.") }
            return false
        }
        repository.crypto.setPin(newPin)
        _vaultUi.update { it.copy(errorMessage = null) }
        _actionMessage.value = "Vault PIN updated."
        return true
    }

    fun recoverVaultPin(recoveryCode: String, newPin: String): Boolean {
        if (newPin.length < 4) {
            _vaultUi.update { it.copy(errorMessage = "New PIN must be at least 4 digits.") }
            return false
        }
        val ok = repository.crypto.verifyRecoveryCodeAndResetPin(recoveryCode, newPin)
        _vaultUi.update {
            it.copy(
                isUnlocked = ok,
                errorMessage = if (ok) null else "Invalid recovery code."
            )
        }
        return ok
    }

    fun importToVault(uris: List<Uri>) {
        viewModelScope.launch {
            val res = repository.importIntoPrivateVault(uris)
            _actionMessage.value = res.fold(
                onSuccess = { count -> "Encrypted $count file(s) into Private Vault." },
                onFailure = { it.message ?: "Vault encryption failed." }
            )
        }
    }

    suspend fun openVaultItemPreview(item: VaultMetadataEntity): File? =
        repository.decryptVaultItemToPreviewFile(item)

    fun exportVaultItem(item: VaultMetadataEntity, destUri: Uri) {
        viewModelScope.launch {
            val ok = repository.exportVaultItemToUri(item, destUri)
            _actionMessage.value = if (ok) "Exported ${item.originalName}." else "Export failed."
        }
    }

    fun deleteVaultItem(item: VaultMetadataEntity) {
        viewModelScope.launch { repository.deleteVaultItem(item) }
    }

    fun recordShare(file: CloudFileEntity, shareType: String) {
        viewModelScope.launch { repository.recordShare(file, shareType) }
    }

    fun createExternalShareLink(file: CloudFileEntity, expiresInHours: Int, password: String?) {
        if (!isShareBackendConfigured()) {
            _actionMessage.value = "External share link feature is disabled because SHARE_BACKEND_BASE_URL is not configured."
            return
        }
        viewModelScope.launch {
            _isCreatingExternalShare.value = true
            val res = repository.createExternalShareLink(file, expiresInHours, password)
            _isCreatingExternalShare.value = false
            _actionMessage.value = res.fold(
                onSuccess = { "External downloadable share link created." },
                onFailure = { it.message ?: "Unable to create external share link." }
            )
        }
    }

    fun revokeShare(recordId: Long) {
        viewModelScope.launch {
            val res = repository.revokeShare(recordId)
            res.onFailure { err ->
                _actionMessage.value = err.message ?: "Unable to revoke share record."
            }
        }
    }

    fun clearActivityLogs() {
        viewModelScope.launch { repository.clearActivityLogs() }
    }
}
