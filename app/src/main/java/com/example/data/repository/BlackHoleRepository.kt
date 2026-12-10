package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.room.withTransaction
import com.example.backup.AutoBackupWorker
import com.example.data.local.*
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.preferences.UserPreferencesState
import com.example.data.share.ExternalShareBackendClient
import com.example.media.OnDeviceFaceGrouper
import com.example.security.KeystoreCryptoManager
import com.example.telegram.TelegramAuthResult
import com.example.telegram.TelegramConfig
import com.example.telegram.TelegramMtProtoClient
import com.example.telegram.UploadedRemoteMessage
import com.example.util.FileCategoryUtils
import com.example.util.NetworkMonitor
import com.example.util.NotificationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class BlackHoleRepository(
    private val context: Context,
    private val db: BlackHoleDatabase,
    val preferences: AppPreferencesRepository,
    val crypto: KeystoreCryptoManager,
    val mtProto: TelegramMtProtoClient,
    val networkMonitor: NetworkMonitor,
    private val shareBackendClient: ExternalShareBackendClient = ExternalShareBackendClient()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val faceGrouper = OnDeviceFaceGrouper(db.fileMetadataDao())
    private val activeUploadJobs = ConcurrentHashMap<Long, Job>()

    val accountFlow: Flow<UserAccountEntity?> = db.userAccountDao().observeAccount()
    val allFoldersFlow: Flow<List<CloudFolderEntity>> = db.cloudFolderDao().observeAllFolders()
    val rootFoldersFlow: Flow<List<CloudFolderEntity>> = db.cloudFolderDao().observeRootFolders()
    val allFilesFlow: Flow<List<CloudFileEntity>> = db.cloudFileDao().observeAllFiles()
    val recentFilesFlow: Flow<List<CloudFileEntity>> = db.cloudFileDao().observeRecentFiles(12)
    val galleryMediaFlow: Flow<List<CloudFileEntity>> = db.cloudFileDao().observeGalleryMedia()
    val audioFilesFlow: Flow<List<CloudFileEntity>> = db.cloudFileDao().observeAudioFiles()
    val favoriteFilesFlow: Flow<List<CloudFileEntity>> = db.cloudFileDao().observeFavoriteFiles()
    val favoriteFoldersFlow: Flow<List<CloudFolderEntity>> = db.cloudFolderDao().observeFavoriteFolders()
    val fileMetadataFlow: Flow<List<FileMetadataEntity>> = db.fileMetadataDao().observeAllMetadata()
    val telegramChannelsFlow: Flow<List<TelegramChannelEntity>> = db.telegramDataDao().observeChannels()
    val uploadTasksFlow: Flow<List<UploadTaskEntity>> = db.transferDao().observeUploadTasks()
    val downloadTasksFlow: Flow<List<DownloadTaskEntity>> = db.transferDao().observeDownloadTasks()
    val backupTasksFlow: Flow<List<BackupTaskEntity>> = db.backupDao().observeBackupTasks()
    val activityLogsFlow: Flow<List<ActivityLogEntity>> = db.activityLogDao().observeLogs()
    val pairedDevicesFlow: Flow<List<PairedDeviceEntity>> = db.shareAndSyncDao().observePairedDevices()
    val shareRecordsFlow: Flow<List<ShareRecordEntity>> = db.shareAndSyncDao().observeShareRecords()
    val vaultItemsFlow: Flow<List<VaultMetadataEntity>> = db.vaultDao().observeVaultItems()

    val totalFileCountFlow: Flow<Int> = db.cloudFileDao().observeTotalFileCount()
    val totalIndexedBytesFlow: Flow<Long> = db.cloudFileDao().observeTotalIndexedBytes()
    val pendingUploadCountFlow: Flow<Int> = db.transferDao().observePendingUploadCount()
    val completedBackupCountFlow: Flow<Int> = db.backupDao().observeCompletedBackupCount()
    val failedBackupCountFlow: Flow<Int> = db.backupDao().observeFailedBackupCount()
    val pendingBackupCountFlow: Flow<Int> = db.backupDao().observePendingBackupCount()
    val vaultTotalBytesFlow: Flow<Long> = db.vaultDao().observeVaultTotalBytes()

    fun observeFolder(folderId: Long): Flow<CloudFolderEntity?> = db.cloudFolderDao().observeFolder(folderId)
    fun observeChildFolders(parentId: Long): Flow<List<CloudFolderEntity>> = db.cloudFolderDao().observeChildFolders(parentId)
    fun observeFilesInFolder(folderId: Long): Flow<List<CloudFileEntity>> = db.cloudFileDao().observeFilesInFolder(folderId)
    fun observeFile(fileId: Long): Flow<CloudFileEntity?> = db.cloudFileDao().observeFile(fileId)
    fun observeChannelMessages(channelId: Long): Flow<List<TelegramMessageEntity>> = db.telegramDataDao().observeMessages(channelId)

    suspend fun recoverInterruptedTasks() {
        val now = System.currentTimeMillis()
        db.withTransaction {
            db.transferDao().recoverInterruptedUploads(now)
            db.transferDao().recoverInterruptedDownloads(now)
            db.backupDao().recoverInterruptedBackups(now)
        }
    }

    suspend fun ensureInitialFoldersExist() {
        db.withTransaction {
            val existing = db.cloudFolderDao().getAllFoldersOnce()
            if (existing.isEmpty()) {
                val defaults = listOf(
                    Triple("Photos", 0xFF69A9FFL, "photo"),
                    Triple("Videos", 0xFF9E8CFFL, "video"),
                    Triple("Documents", 0xFFE8B66AL, "document"),
                    Triple("Music", 0xFF42C99AL, "music"),
                    Triple("Personal", 0xFF56D4E8L, "folder")
                )
                defaults.forEach { (name, color, icon) ->
                    db.cloudFolderDao().insertFolder(
                        CloudFolderEntity(name = name, colorHex = color, iconName = icon)
                    )
                }
            }
        }
    }

    suspend fun sendTelegramCode(phoneNumber: String) = mtProto.sendCode(phoneNumber)

    suspend fun verifyTelegramCode(phoneNumber: String, phoneCodeHash: String, code: String): Result<TelegramAuthResult> {
        val res = mtProto.signIn(phoneNumber, phoneCodeHash, code)
        val auth = res.getOrNull()
        if (auth is TelegramAuthResult.Authenticated) {
            persistAuthenticatedUser(auth)
        }
        return res
    }

    suspend fun verifyTwoStepPassword(phoneNumber: String, password: String): Result<TelegramAuthResult> {
        val res = mtProto.checkTwoStepPassword(phoneNumber, password)
        val auth = res.getOrNull()
        if (auth is TelegramAuthResult.Authenticated) {
            persistAuthenticatedUser(auth)
        }
        return res
    }

    private suspend fun persistAuthenticatedUser(auth: TelegramAuthResult.Authenticated) {
        db.withTransaction {
            db.userAccountDao().upsertAccount(
                UserAccountEntity(
                    id = 1L,
                    telegramUserId = auth.userId,
                    phoneNumber = auth.phoneNumber,
                    firstName = auth.firstName,
                    lastName = auth.lastName,
                    username = auth.username,
                    isPremium = auth.isPremium,
                    dcId = auth.dcId,
                    isConnected = true,
                    lastSyncAt = System.currentTimeMillis()
                )
            )
            db.telegramDataDao().upsertChannel(
                TelegramChannelEntity(
                    channelId = auth.userId,
                    title = "Saved Messages",
                    dialogType = "SAVED_MESSAGES",
                    isPrivate = true,
                    dcId = auth.dcId
                )
            )
        }
    }

    suspend fun setupStorageChannels(primaryChannelTitle: String, createIndexChannel: Boolean): Result<String> = runCatching {
        val session = mtProto.getStoredSession()
        if (session == null || !session.isAuthorized) {
            throw IllegalStateException("Connect your Telegram account first to provision private storage channels.")
        }
        val mainChannel = mtProto.createPrivateStorageChannel(
            title = primaryChannelTitle.ifBlank { "My Black Hole Storage" },
            about = "Private personal cloud storage channel managed by My Black Hole."
        ).getOrThrow()

        val idxChannel = if (createIndexChannel) {
            mtProto.createPrivateStorageChannel(
                title = "My Black Hole Index",
                about = "Encrypted metadata and folder manifest channel for My Black Hole cross-device recovery."
            ).getOrThrow()
        } else null

        db.withTransaction {
            db.telegramDataDao().upsertChannel(
                TelegramChannelEntity(
                    channelId = mainChannel.channelId,
                    accessHash = mainChannel.accessHash,
                    title = mainChannel.title,
                    dialogType = "CHANNEL",
                    isPrivate = true,
                    isStorageChannel = true,
                    isIndexChannel = false,
                    dcId = mainChannel.dcId
                )
            )

            // Attach existing unmapped folders to the provisioned storage channel
            db.cloudFolderDao().getAllFoldersOnce().forEach { folder ->
                if (folder.telegramChannelId == 0L) {
                    db.cloudFolderDao().updateFolder(
                        folder.copy(
                            telegramChannelId = mainChannel.channelId,
                            telegramAccessHash = mainChannel.accessHash
                        )
                    )
                }
            }

            if (idxChannel != null) {
                db.telegramDataDao().upsertChannel(
                    TelegramChannelEntity(
                        channelId = idxChannel.channelId,
                        accessHash = idxChannel.accessHash,
                        title = idxChannel.title,
                        dialogType = "CHANNEL",
                        isPrivate = true,
                        isStorageChannel = false,
                        isIndexChannel = true,
                        dcId = idxChannel.dcId
                    )
                )
            }
        }
        if (idxChannel != null) {
            preferences.setActiveIndexChannelId(idxChannel.channelId)
        }
        "Storage channel \"${mainChannel.title}\" verified and ready."
    }

    suspend fun syncTelegramDialogs(): Result<Int> = runCatching {
        val dialogs = mtProto.fetchDialogs(limit = 80).getOrThrow()
        db.withTransaction {
            val entities = dialogs.map { remote ->
                val existing = db.telegramDataDao().getChannelById(remote.channelId)
                val looksLikeStorage = existing?.isStorageChannel == true ||
                    remote.title.startsWith("MBH", ignoreCase = true) ||
                    remote.title.contains("My Black Hole Storage", ignoreCase = true)
                val looksLikeIndex = existing?.isIndexChannel == true ||
                    remote.title.equals("My Black Hole Index", ignoreCase = true)
                TelegramChannelEntity(
                    channelId = remote.channelId,
                    accessHash = remote.accessHash.takeIf { it != 0L } ?: (existing?.accessHash ?: 0L),
                    title = remote.title,
                    username = remote.username,
                    dialogType = remote.dialogType,
                    isPrivate = remote.isPrivate,
                    isStorageChannel = looksLikeStorage && !looksLikeIndex,
                    isIndexChannel = looksLikeIndex,
                    dcId = remote.dcId,
                    lastMessageId = existing?.lastMessageId ?: 0L,
                    updatedAt = System.currentTimeMillis()
                )
            }
            if (entities.isNotEmpty()) {
                db.telegramDataDao().upsertChannels(entities)
            }
        }
        dialogs.size
    }

    suspend fun verifyStorageChannel(channelId: Long): Result<TelegramChannelEntity> = runCatching {
        val ch = db.telegramDataDao().getChannelById(channelId)
            ?: throw IllegalStateException("Channel #$channelId not found locally. Sync dialogs first.")
        val verified = mtProto.verifyChannelAccess(ch.channelId, ch.accessHash).getOrThrow()
        val updated = ch.copy(
            accessHash = verified.accessHash.takeIf { it != 0L } ?: ch.accessHash,
            title = verified.title,
            username = verified.username,
            isPrivate = verified.isPrivate,
            dcId = verified.dcId,
            updatedAt = System.currentTimeMillis()
        )
        db.telegramDataDao().upsertChannel(updated)
        updated
    }

    suspend fun syncChannelMessages(channelId: Long): Result<Int> = runCatching {
        val ch = db.telegramDataDao().getChannelById(channelId)
            ?: throw IllegalStateException("Channel #$channelId not found.")
        val items = mtProto.fetchChannelMessages(ch.channelId, ch.accessHash, limit = 50).getOrThrow()
        db.withTransaction {
            val entities = items.map { msg ->
                TelegramMessageEntity(
                    channelId = channelId,
                    messageId = msg.messageId,
                    senderName = msg.senderName,
                    textPreview = msg.textPreview,
                    mediaMimeType = msg.mimeType,
                    mediaFileName = msg.fileName,
                    mediaSizeBytes = msg.sizeBytes,
                    hasMedia = msg.hasMedia,
                    timestamp = msg.timestampMs
                )
            }
            if (entities.isNotEmpty()) {
                db.telegramDataDao().insertMessages(entities)
                val maxId = entities.maxOf { it.messageId }
                if (maxId > ch.lastMessageId) {
                    db.telegramDataDao().upsertChannel(ch.copy(lastMessageId = maxId, updatedAt = System.currentTimeMillis()))
                }
            }
        }
        items.size
    }

    suspend fun disconnectTelegram(): Result<Unit> = runCatching {
        mtProto.logout()
        db.userAccountDao().clearAccount()
        db.activityLogDao().insertLog(
            ActivityLogEntity(
                fileName = "Telegram Session",
                operation = "SYNC",
                status = "COMPLETED",
                progress = 1f,
                destination = "Account",
                details = "Signed out and cleared encrypted local session."
            )
        )
    }

    suspend fun createFolder(name: String, parentFolderId: Long?, colorHex: Long): Result<Long> = runCatching {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Folder name cannot be empty" }
        var channelId = 0L
        var accessHash = 0L

        val session = mtProto.getStoredSession()
        if (session != null && session.isAuthorized && parentFolderId == null) {
            val channelRes = mtProto.createPrivateStorageChannel(
                title = "MBH • $cleanName",
                about = "My Black Hole cloud folder channel: $cleanName"
            )
            channelRes.getOrNull()?.let { ch ->
                channelId = ch.channelId
                accessHash = ch.accessHash
                db.telegramDataDao().upsertChannel(
                    TelegramChannelEntity(
                        channelId = ch.channelId,
                        accessHash = ch.accessHash,
                        title = ch.title,
                        dialogType = "CHANNEL",
                        isPrivate = true,
                        isStorageChannel = true,
                        dcId = ch.dcId
                    )
                )
            }
        } else if (parentFolderId != null) {
            val parent = db.cloudFolderDao().getFolderById(parentFolderId)
            channelId = parent?.telegramChannelId ?: 0L
            accessHash = parent?.telegramAccessHash ?: 0L
        }

        db.cloudFolderDao().insertFolder(
            CloudFolderEntity(
                name = cleanName,
                parentFolderId = parentFolderId,
                telegramChannelId = channelId,
                telegramAccessHash = accessHash,
                colorHex = colorHex
            )
        )
    }

    suspend fun renameFolder(folderId: Long, newName: String) {
        val folder = db.cloudFolderDao().getFolderById(folderId) ?: return
        val clean = newName.trim()
        if (clean.isNotEmpty()) {
            db.cloudFolderDao().updateFolder(folder.copy(name = clean, updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun updateFolderColor(folderId: Long, colorHex: Long) {
        val folder = db.cloudFolderDao().getFolderById(folderId) ?: return
        db.cloudFolderDao().updateFolder(folder.copy(colorHex = colorHex, updatedAt = System.currentTimeMillis()))
    }

    suspend fun togglePinFolder(folderId: Long) {
        val folder = db.cloudFolderDao().getFolderById(folderId) ?: return
        db.cloudFolderDao().updateFolder(folder.copy(isPinned = !folder.isPinned))
    }

    suspend fun toggleFavoriteFolder(folderId: Long) {
        val folder = db.cloudFolderDao().getFolderById(folderId) ?: return
        db.cloudFolderDao().updateFolder(folder.copy(isFavorite = !folder.isFavorite))
    }

    suspend fun deleteFolder(folderId: Long) {
        db.withTransaction {
            val files = db.cloudFileDao().getFilesInFolderOnce(folderId)
            files.forEach { file ->
                file.localCachePath?.let { File(it).delete() }
                db.cloudFileDao().deleteFileById(file.id)
            }
            db.cloudFolderDao().deleteFolderById(folderId)
        }
    }

    suspend fun enqueueUploads(
        uris: List<Uri>,
        destinationFolderId: Long,
        wifiOnly: Boolean
    ): Result<Int> = runCatching {
        val session = mtProto.getStoredSession()
        if (session == null || !session.isAuthorized) {
            throw IllegalStateException("Telegram account is not connected. Connect Telegram via MTProto before uploading to cloud.")
        }
        val account = db.userAccountDao().getAccount()
        val maxFileBytes = if (account?.isPremium == true) {
            TelegramConfig.PREMIUM_MAX_FILE_BYTES
        } else {
            TelegramConfig.FREE_MAX_FILE_BYTES
        }

        val folder = db.cloudFolderDao().getFolderById(destinationFolderId)
            ?: throw IllegalStateException("Selected destination folder does not exist.")
        if (folder.telegramChannelId == 0L) {
            throw IllegalStateException("Folder \"${folder.name}\" is not linked to a Telegram storage channel yet. Run Storage Setup first.")
        }

        var queued = 0
        for (uri in uris) {
            val meta = resolveUriMetadata(uri) ?: continue
            if (meta.sizeBytes > maxFileBytes) {
                db.transferDao().insertUpload(
                    UploadTaskEntity(
                        fileName = meta.name,
                        sourceUri = uri.toString(),
                        mimeType = meta.mimeType,
                        fileSizeBytes = meta.sizeBytes,
                        destinationFolderId = folder.id,
                        destinationFolderName = folder.name,
                        status = "FAILED",
                        errorMessage = "Exceeds Telegram file size limit (${FileCategoryUtils.formatBytes(maxFileBytes)})."
                    )
                )
                continue
            }

            val sha = computeUriSha256(uri) ?: ""
            val dup = if (sha.isNotEmpty()) db.cloudFileDao().findByChecksum(sha) else null
            if (dup != null) {
                db.transferDao().insertUpload(
                    UploadTaskEntity(
                        fileName = meta.name,
                        sourceUri = uri.toString(),
                        mimeType = meta.mimeType,
                        fileSizeBytes = meta.sizeBytes,
                        destinationFolderId = folder.id,
                        destinationFolderName = folder.name,
                        status = "FAILED",
                        sha256Checksum = sha,
                        errorMessage = "Duplicate detected: already indexed as \"${dup.name}\"."
                    )
                )
                continue
            }

            val taskId = db.transferDao().insertUpload(
                UploadTaskEntity(
                    fileName = meta.name,
                    sourceUri = uri.toString(),
                    mimeType = meta.mimeType,
                    fileSizeBytes = meta.sizeBytes,
                    destinationFolderId = folder.id,
                    destinationFolderName = folder.name,
                    status = "QUEUED",
                    sha256Checksum = sha,
                    wifiOnly = wifiOnly
                )
            )
            queued++
            startUploadJob(taskId)
        }
        queued
    }

    fun startUploadJob(taskId: Long) {
        if (activeUploadJobs[taskId]?.isActive == true) return
        val job = scope.launch {
            val task = db.transferDao().getUploadById(taskId) ?: return@launch
            val prefs = preferences.preferencesFlow.first()
            if ((task.wifiOnly || prefs.wifiOnlyUpload) && !networkMonitor.isWifi.value) {
                db.transferDao().updateUpload(
                    task.copy(
                        status = "PAUSED",
                        errorMessage = "Waiting for Wi-Fi connection.",
                        updatedAt = System.currentTimeMillis()
                    )
                )
                return@launch
            }
            if (!networkMonitor.isOnline.value) {
                db.transferDao().updateUpload(
                    task.copy(
                        status = "FAILED",
                        errorMessage = "No internet connection.",
                        updatedAt = System.currentTimeMillis()
                    )
                )
                return@launch
            }

            val folder = db.cloudFolderDao().getFolderById(task.destinationFolderId)
            if (folder == null || folder.telegramChannelId == 0L) {
                db.transferDao().updateUpload(
                    task.copy(status = "FAILED", errorMessage = "Destination Telegram channel unavailable.")
                )
                return@launch
            }

            db.transferDao().updateUpload(task.copy(status = "UPLOADING", errorMessage = null, updatedAt = System.currentTimeMillis()))
            val logId = db.activityLogDao().insertLog(
                ActivityLogEntity(
                    fileName = task.fileName,
                    operation = "UPLOAD",
                    status = "IN_PROGRESS",
                    progress = 0f,
                    destination = folder.name
                )
            )

            val uri = Uri.parse(task.sourceUri)
            val result = mtProto.uploadFileToChannel(
                channelId = folder.telegramChannelId,
                accessHash = folder.telegramAccessHash,
                fileName = task.fileName,
                mimeType = task.mimeType,
                totalSize = task.fileSizeBytes,
                openStream = { context.contentResolver.openInputStream(uri) },
                onProgress = { uploaded ->
                    db.transferDao().updateUpload(
                        task.copy(
                            status = "UPLOADING",
                            bytesUploaded = uploaded,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                    if (prefs.uploadNotifications && task.fileSizeBytes > 0) {
                        val pct = ((uploaded * 100) / task.fileSizeBytes).toInt()
                        NotificationHelper.postTransferNotification(
                            context,
                            taskId.toInt(),
                            "Uploading ${task.fileName}",
                            "$pct% to ${folder.name}",
                            pct
                        )
                    }
                }
            )

            if (result.isSuccess) {
                val remote = result.getOrThrow()
                val category = FileCategoryUtils.classifyMime(task.mimeType, task.fileName)
                val thumbPath = generateLocalThumbnail(uri, category, task.fileName)
                val insertedFileId = db.cloudFileDao().insertFile(
                    CloudFileEntity(
                        folderId = folder.id,
                        name = task.fileName,
                        mimeType = task.mimeType,
                        category = category,
                        sizeBytes = task.fileSizeBytes,
                        telegramChannelId = remote.channelId,
                        telegramMessageId = remote.messageId,
                        telegramDocumentId = remote.documentId,
                        telegramAccessHash = remote.accessHash,
                        fileReferenceHex = remote.fileReferenceHex,
                        dcId = remote.dcId,
                        thumbnailPath = thumbPath,
                        sha256Checksum = task.sha256Checksum
                    )
                )
                refreshFolderStats(folder.id)
                db.transferDao().updateUpload(
                    task.copy(
                        status = "COMPLETED",
                        bytesUploaded = task.fileSizeBytes,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                db.activityLogDao().insertLog(
                    ActivityLogEntity(
                        id = logId,
                        fileName = task.fileName,
                        operation = "UPLOAD",
                        status = "COMPLETED",
                        progress = 1f,
                        destination = folder.name
                    )
                )
                if (prefs.faceGroupingEnabled && category == "IMAGES") {
                    db.cloudFileDao().getFileById(insertedFileId)?.let { faceGrouper.analyzeLocalImage(it) }
                }
            } else {
                val err = result.exceptionOrNull()
                if (err is CancellationException) return@launch
                db.transferDao().updateUpload(
                    task.copy(
                        status = "FAILED",
                        errorMessage = err?.message ?: "Upload failed",
                        updatedAt = System.currentTimeMillis()
                    )
                )
                db.activityLogDao().insertLog(
                    ActivityLogEntity(
                        id = logId,
                        fileName = task.fileName,
                        operation = "UPLOAD",
                        status = "FAILED",
                        progress = 0f,
                        destination = folder.name,
                        details = err?.message ?: "Upload failed"
                    )
                )
            }
        }
        activeUploadJobs[taskId] = job
    }

    suspend fun pauseUpload(taskId: Long) {
        activeUploadJobs[taskId]?.cancel()
        activeUploadJobs.remove(taskId)
        val task = db.transferDao().getUploadById(taskId) ?: return
        db.transferDao().updateUpload(task.copy(status = "PAUSED", updatedAt = System.currentTimeMillis()))
    }

    suspend fun cancelUpload(taskId: Long) {
        activeUploadJobs[taskId]?.cancel()
        activeUploadJobs.remove(taskId)
        val task = db.transferDao().getUploadById(taskId) ?: return
        db.transferDao().updateUpload(task.copy(status = "CANCELLED", updatedAt = System.currentTimeMillis()))
    }

    suspend fun downloadFile(file: CloudFileEntity): Result<File> = runCatching {
        if (!file.localCachePath.isNullOrBlank()) {
            val cached = File(file.localCachePath)
            if (cached.exists() && cached.length() > 0L) return@runCatching cached
        }
        val downloadsDir = File(context.filesDir, "downloads").apply { if (!exists()) mkdirs() }
        val target = File(downloadsDir, "${file.id}_${file.name}")

        val channelAccessHash = db.telegramDataDao().getChannelById(file.telegramChannelId)?.accessHash
            ?: db.cloudFolderDao().getFolderById(file.folderId)?.telegramAccessHash
            ?: 0L

        val dlId = db.transferDao().insertDownload(
            DownloadTaskEntity(
                fileId = file.id,
                fileName = file.name,
                fileSizeBytes = file.sizeBytes,
                destinationPath = target.absolutePath,
                status = "DOWNLOADING"
            )
        )

        val res = mtProto.downloadFileFromChannel(
            dcId = file.dcId,
            documentId = file.telegramDocumentId,
            accessHash = file.telegramAccessHash,
            fileReferenceHex = file.fileReferenceHex,
            totalSize = file.sizeBytes,
            destinationFile = target,
            channelId = file.telegramChannelId,
            channelAccessHash = channelAccessHash,
            messageId = file.telegramMessageId,
            expectedSha256 = file.sha256Checksum.ifBlank { null },
            onRefreshedMetadata = { refreshed ->
                db.cloudFileDao().updateFile(
                    file.copy(
                        telegramDocumentId = refreshed.documentId,
                        telegramAccessHash = refreshed.accessHash,
                        fileReferenceHex = refreshed.fileReferenceHex,
                        dcId = refreshed.dcId
                    )
                )
            },
            onProgress = { downloaded ->
                db.transferDao().updateDownload(
                    DownloadTaskEntity(
                        id = dlId,
                        fileId = file.id,
                        fileName = file.name,
                        fileSizeBytes = file.sizeBytes,
                        bytesDownloaded = downloaded,
                        destinationPath = target.absolutePath,
                        status = "DOWNLOADING"
                    )
                )
            }
        )

        if (res.isSuccess) {
            val latestFile = db.cloudFileDao().getFileById(file.id) ?: file
            db.withTransaction {
                db.cloudFileDao().updateFile(
                    latestFile.copy(
                        isDownloaded = true,
                        localCachePath = target.absolutePath,
                        lastAccessedAt = System.currentTimeMillis()
                    )
                )
                db.transferDao().updateDownload(
                    DownloadTaskEntity(
                        id = dlId,
                        fileId = file.id,
                        fileName = file.name,
                        fileSizeBytes = file.sizeBytes,
                        bytesDownloaded = file.sizeBytes,
                        destinationPath = target.absolutePath,
                        status = "COMPLETED"
                    )
                )
                db.activityLogDao().insertLog(
                    ActivityLogEntity(
                        fileName = file.name,
                        operation = "DOWNLOAD",
                        status = "COMPLETED",
                        progress = 1f,
                        destination = "App Downloads"
                    )
                )
            }
            target
        } else {
            val msg = res.exceptionOrNull()?.message ?: "Download failed"
            db.transferDao().updateDownload(
                DownloadTaskEntity(
                    id = dlId,
                    fileId = file.id,
                    fileName = file.name,
                    fileSizeBytes = file.sizeBytes,
                    destinationPath = target.absolutePath,
                    status = "FAILED",
                    errorMessage = msg
                )
            )
            throw IllegalStateException(msg)
        }
    }

    suspend fun toggleFavoriteFile(fileId: Long) {
        val file = db.cloudFileDao().getFileById(fileId) ?: return
        db.cloudFileDao().updateFile(file.copy(isFavorite = !file.isFavorite))
    }

    suspend fun renameFile(fileId: Long, newName: String) {
        val file = db.cloudFileDao().getFileById(fileId) ?: return
        val clean = newName.trim()
        if (clean.isNotEmpty()) {
            db.cloudFileDao().updateFile(file.copy(name = clean))
        }
    }

    suspend fun moveFiles(fileIds: List<Long>, targetFolderId: Long) {
        db.withTransaction {
            val touchedFolders = mutableSetOf(targetFolderId)
            for (id in fileIds) {
                val file = db.cloudFileDao().getFileById(id) ?: continue
                touchedFolders.add(file.folderId)
                db.cloudFileDao().updateFile(file.copy(folderId = targetFolderId))
            }
            touchedFolders.forEach { refreshFolderStats(it) }
        }
    }

    suspend fun copyFiles(fileIds: List<Long>, targetFolderId: Long) {
        db.withTransaction {
            for (id in fileIds) {
                val file = db.cloudFileDao().getFileById(id) ?: continue
                db.cloudFileDao().insertFile(
                    file.copy(
                        id = 0L,
                        folderId = targetFolderId,
                        createdAt = System.currentTimeMillis()
                    )
                )
            }
            refreshFolderStats(targetFolderId)
        }
    }

    suspend fun deleteFiles(fileIds: List<Long>, deleteRemote: Boolean): Result<Unit> = runCatching {
        val files = fileIds.mapNotNull { db.cloudFileDao().getFileById(it) }
        if (files.isEmpty()) return@runCatching

        val touchedFolders = mutableSetOf<Long>()
        val byChannel = mutableMapOf<Long, MutableList<Int>>()
        files.forEach { file ->
            touchedFolders.add(file.folderId)
            if (deleteRemote && file.telegramChannelId != 0L && file.telegramMessageId != 0L) {
                byChannel.getOrPut(file.telegramChannelId) { mutableListOf() }
                    .add(file.telegramMessageId.toInt())
            }
        }

        if (deleteRemote) {
            for ((channelId, msgIds) in byChannel) {
                val channelAccessHash = db.telegramDataDao().getChannelById(channelId)?.accessHash
                    ?: db.cloudFolderDao().getFolderByTelegramChannelId(channelId)?.telegramAccessHash
                    ?: 0L
                mtProto.deleteRemoteMessages(channelId, channelAccessHash, msgIds).getOrThrow()
            }
        }

        db.withTransaction {
            files.forEach { file ->
                file.localCachePath?.let { File(it).delete() }
                db.cloudFileDao().deleteFileById(file.id)
            }
            touchedFolders.forEach { refreshFolderStats(it) }
        }
    }

    suspend fun markFileAccessed(fileId: Long) {
        val file = db.cloudFileDao().getFileById(fileId) ?: return
        db.cloudFileDao().updateFile(file.copy(lastAccessedAt = System.currentTimeMillis()))
    }

    private suspend fun refreshFolderStats(folderId: Long) {
        val folder = db.cloudFolderDao().getFolderById(folderId) ?: return
        val files = db.cloudFileDao().getFilesInFolderOnce(folderId)
        db.cloudFolderDao().updateFolder(
            folder.copy(
                itemCount = files.size,
                totalSizeBytes = files.sumOf { it.sizeBytes },
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun runOnDeviceFaceScan(): Int {
        val prefs = preferences.preferencesFlow.first()
        if (!prefs.faceGroupingEnabled) return 0
        var total = 0
        val media = db.cloudFileDao().getAllFilesOnce().filter { it.category == "IMAGES" }
        for (file in media) {
            total += faceGrouper.analyzeLocalImage(file)
        }
        return total
    }

    suspend fun importIntoPrivateVault(uris: List<Uri>): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            var count = 0
            for (uri in uris) {
                val meta = resolveUriMetadata(uri) ?: continue
                val encryptedName = "${UUID.randomUUID()}.mbhv"
                val encRes = context.contentResolver.openInputStream(uri)?.use { stream ->
                    crypto.encryptStreamToVault(stream, encryptedName)
                } ?: continue

                db.vaultDao().insertVaultItem(
                    VaultMetadataEntity(
                        originalName = meta.name,
                        mimeType = meta.mimeType,
                        category = FileCategoryUtils.classifyMime(meta.mimeType, meta.name),
                        encryptedFilePath = encRes.encryptedFile.absolutePath,
                        originalSizeBytes = encRes.originalSize,
                        ivBase64 = encRes.ivBase64,
                        sha256Checksum = encRes.sha256Hex
                    )
                )
                db.activityLogDao().insertLog(
                    ActivityLogEntity(
                        fileName = meta.name,
                        operation = "VAULT",
                        status = "COMPLETED",
                        progress = 1f,
                        destination = "Local Private Vault"
                    )
                )
                count++
            }
            count
        }
    }

    suspend fun decryptVaultItemToPreviewFile(item: VaultMetadataEntity): File? = withContext(Dispatchers.IO) {
        val previewDir = File(context.cacheDir, "vault_preview").apply { if (!exists()) mkdirs() }
        val out = File(previewDir, "${item.id}_${item.originalName}")
        val ok = out.outputStream().use {
            crypto.decryptVaultFileToStream(
                encryptedFile = File(item.encryptedFilePath),
                output = it,
                expectedSha256 = item.sha256Checksum
            )
        }
        if (ok) out else {
            out.delete()
            null
        }
    }

    suspend fun exportVaultItemToUri(item: VaultMetadataEntity, destUri: Uri): Boolean = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(destUri)?.use { out ->
            crypto.decryptVaultFileToStream(
                encryptedFile = File(item.encryptedFilePath),
                output = out,
                expectedSha256 = item.sha256Checksum
            )
        } ?: false
    }

    suspend fun deleteVaultItem(item: VaultMetadataEntity) = withContext(Dispatchers.IO) {
        File(item.encryptedFilePath).delete()
        db.vaultDao().deleteVaultItem(item.id)
    }

    fun clearVaultPreviewCache() {
        File(context.cacheDir, "vault_preview").deleteRecursively()
    }

    suspend fun calculateLocalCacheBytes(): Long = withContext(Dispatchers.IO) {
        folderByteSize(context.cacheDir) + folderByteSize(File(context.filesDir, "downloads"))
    }

    suspend fun clearLocalCache(): Long = withContext(Dispatchers.IO) {
        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        calculateLocalCacheBytes()
    }

    private fun folderByteSize(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    suspend fun recordShare(
        file: CloudFileEntity,
        shareType: String,
        externalShareId: String? = null,
        shareUrl: String? = null,
        expiresAt: Long? = null,
        hasPassword: Boolean = false
    ) {
        db.shareAndSyncDao().insertShareRecord(
            ShareRecordEntity(
                fileId = file.id,
                fileName = file.name,
                shareType = shareType,
                externalShareId = externalShareId,
                shareUrl = shareUrl,
                expiresAt = expiresAt,
                hasPassword = hasPassword
            )
        )
    }

    suspend fun createExternalShareLink(
        file: CloudFileEntity,
        expiresInHours: Int,
        password: String?
    ): Result<ShareRecordEntity> {
        val result = shareBackendClient.createShareLink(file, expiresInHours, password)
        return result.map { created ->
            val entity = ShareRecordEntity(
                fileId = file.id,
                fileName = file.name,
                shareType = "EXTERNAL_LINK",
                externalShareId = created.shareId,
                shareUrl = created.shareUrl,
                expiresAt = created.expiresAt,
                hasPassword = created.hasPassword
            )
            val id = db.shareAndSyncDao().insertShareRecord(entity)
            entity.copy(id = id)
        }
    }

    suspend fun revokeShare(id: Long): Result<Unit> {
        val record = db.shareAndSyncDao().getShareRecordById(id) ?: return Result.success(Unit)
        if (record.shareType == "EXTERNAL_LINK" && !record.externalShareId.isNullOrBlank()) {
            if (!shareBackendClient.isConfigured()) {
                return Result.failure(
                    IllegalStateException("Share backend URL is not configured; cannot revoke remote external link.")
                )
            }
            val remoteRes = shareBackendClient.revokeShareLink(record.externalShareId)
            if (remoteRes.isFailure) return remoteRes
        }
        db.shareAndSyncDao().revokeShareRecord(id)
        return Result.success(Unit)
    }

    suspend fun applyAutoBackupConfig(
        enabled: Boolean,
        frequencyHours: Int,
        wifiOnly: Boolean,
        chargingOnly: Boolean
    ) {
        preferences.setAutoBackupEnabled(enabled)
        preferences.setBackupFrequencyHours(frequencyHours)
        preferences.setBackupWifiOnly(wifiOnly)
        preferences.setBackupChargingOnly(chargingOnly)
        AutoBackupWorker.schedulePeriodic(context, enabled, frequencyHours, wifiOnly, chargingOnly)
    }

    fun runBackupNow(wifiOnly: Boolean) {
        AutoBackupWorker.triggerImmediateBackup(context, wifiOnly)
    }

    suspend fun exportCloudManifestJson(): String {
        val folders = db.cloudFolderDao().getAllFoldersOnce()
        val files = db.cloudFileDao().getAllFilesOnce()
        val root = JSONObject()
        root.put("schema", MANIFEST_SCHEMA_V1)
        root.put("exportedAt", System.currentTimeMillis())

        val folderArr = JSONArray()
        folders.forEach { f ->
            folderArr.put(
                JSONObject()
                    .put("id", f.id)
                    .put("name", f.name)
                    .put("parentId", f.parentFolderId ?: JSONObject.NULL)
                    .put("telegramChannelId", f.telegramChannelId)
                    .put("telegramAccessHash", f.telegramAccessHash)
                    .put("colorHex", f.colorHex)
                    .put("iconName", f.iconName)
            )
        }
        val fileArr = JSONArray()
        files.forEach { file ->
            fileArr.put(
                JSONObject()
                    .put("id", file.id)
                    .put("folderId", file.folderId)
                    .put("name", file.name)
                    .put("mimeType", file.mimeType)
                    .put("category", file.category)
                    .put("sizeBytes", file.sizeBytes)
                    .put("telegramChannelId", file.telegramChannelId)
                    .put("telegramMessageId", file.telegramMessageId)
                    .put("telegramDocumentId", file.telegramDocumentId)
                    .put("telegramAccessHash", file.telegramAccessHash)
                    .put("fileReferenceHex", file.fileReferenceHex)
                    .put("dcId", file.dcId)
                    .put("sha256", file.sha256Checksum)
            )
        }
        root.put("folders", folderArr)
        root.put("files", fileArr)
        return root.toString(2)
    }

    suspend fun restoreCloudManifestJson(json: String): Result<Int> = runCatching {
        val root = JSONObject(json)
        val schema = root.optString("schema", "")
        if (schema != MANIFEST_SCHEMA_V1) {
            throw IllegalArgumentException("Unsupported or invalid cloud index manifest schema: \"$schema\".")
        }
        val folderArr = root.optJSONArray("folders")
            ?: throw IllegalArgumentException("Invalid manifest: missing folders array.")
        val fileArr = root.optJSONArray("files")
            ?: throw IllegalArgumentException("Invalid manifest: missing files array.")

        var restoredCount = 0
        db.withTransaction {
            val existingFolders = db.cloudFolderDao().getAllFoldersOnce()
            val folderIdMap = mutableMapOf<Long, Long>()
            val pendingParents = mutableListOf<Pair<Long, Long>>() // newFolderId -> oldParentId

            for (i in 0 until folderArr.length()) {
                val obj = folderArr.getJSONObject(i)
                val oldId = obj.optLong("id", 0L)
                val name = obj.optString("name", "").trim()
                if (name.isEmpty()) continue
                val channelId = obj.optLong("telegramChannelId", 0L)
                val accessHash = obj.optLong("telegramAccessHash", 0L)
                val colorHex = obj.optLong("colorHex", 0xFF69A9FFL)
                val iconName = obj.optString("iconName", "folder")
                val oldParentId = if (obj.isNull("parentId")) null else obj.optLong("parentId", 0L).takeIf { it > 0L }

                val matched = existingFolders.firstOrNull {
                    (channelId != 0L && it.telegramChannelId == channelId && it.name.equals(name, ignoreCase = true)) ||
                        (it.parentFolderId == null && oldParentId == null && it.name.equals(name, ignoreCase = true))
                }
                val targetFolderId = matched?.id ?: db.cloudFolderDao().insertFolder(
                    CloudFolderEntity(
                        name = name,
                        parentFolderId = null,
                        telegramChannelId = channelId,
                        telegramAccessHash = accessHash,
                        colorHex = colorHex,
                        iconName = iconName
                    )
                )
                if (oldId > 0L) folderIdMap[oldId] = targetFolderId
                if (matched == null && oldParentId != null) {
                    pendingParents.add(targetFolderId to oldParentId)
                }
            }

            for ((childId, oldParent) in pendingParents) {
                val mappedParent = folderIdMap[oldParent] ?: continue
                val child = db.cloudFolderDao().getFolderById(childId) ?: continue
                db.cloudFolderDao().updateFolder(child.copy(parentFolderId = mappedParent))
            }

            val fallbackFolderId = db.cloudFolderDao().getAllFoldersOnce().firstOrNull()?.id
                ?: db.cloudFolderDao().insertFolder(CloudFolderEntity(name = "Restored", colorHex = 0xFF69A9FFL))

            val touchedFolders = mutableSetOf<Long>()
            for (i in 0 until fileArr.length()) {
                val obj = fileArr.getJSONObject(i)
                val name = obj.optString("name", "").trim()
                if (name.isEmpty()) continue
                val oldFolderId = obj.optLong("folderId", 0L)
                val destFolderId = folderIdMap[oldFolderId] ?: fallbackFolderId
                val mimeType = obj.optString("mimeType", "application/octet-stream")
                val category = obj.optString("category", "").ifBlank {
                    FileCategoryUtils.classifyMime(mimeType, name)
                }
                val sizeBytes = obj.optLong("sizeBytes", 0L)
                val channelId = obj.optLong("telegramChannelId", 0L)
                val messageId = obj.optLong("telegramMessageId", 0L)
                val documentId = obj.optLong("telegramDocumentId", 0L)
                val accessHash = obj.optLong("telegramAccessHash", 0L)
                val fileRefHex = obj.optString("fileReferenceHex", "")
                val dcId = obj.optInt("dcId", 2)
                val sha256 = obj.optString("sha256", "")

                val existingRemote = if (channelId != 0L && messageId != 0L) {
                    db.cloudFileDao().findByRemoteIds(channelId, messageId)
                } else null
                val existingChecksum = if (sha256.isNotBlank()) {
                    db.cloudFileDao().findByChecksum(sha256)
                } else null

                if (existingRemote == null && existingChecksum == null) {
                    db.cloudFileDao().insertFile(
                        CloudFileEntity(
                            folderId = destFolderId,
                            name = name,
                            mimeType = mimeType,
                            category = category,
                            sizeBytes = sizeBytes,
                            telegramChannelId = channelId,
                            telegramMessageId = messageId,
                            telegramDocumentId = documentId,
                            telegramAccessHash = accessHash,
                            fileReferenceHex = fileRefHex,
                            dcId = dcId,
                            sha256Checksum = sha256,
                            isDownloaded = false,
                            localCachePath = null
                        )
                    )
                    touchedFolders.add(destFolderId)
                    restoredCount++
                }
            }
            touchedFolders.forEach { refreshFolderStats(it) }
        }
        restoredCount
    }

    suspend fun syncMetadataToIndexChannel(): Result<UploadedRemoteMessage> = runCatching {
        val session = mtProto.getStoredSession()
        if (session == null || !session.isAuthorized) {
            throw IllegalStateException("Connect your Telegram account before syncing index metadata.")
        }
        val activeIdxId = preferences.preferencesFlow.first().activeIndexChannelId
        val idxChannel = (if (activeIdxId != 0L) db.telegramDataDao().getChannelById(activeIdxId) else null)
            ?: db.telegramDataDao().getIndexChannels().firstOrNull()
            ?: throw IllegalStateException("No My Black Hole Index channel is configured. Provision one in Storage Setup first.")

        val manifestJson = exportCloudManifestJson()
        val manifestBytes = manifestJson.toByteArray(Charsets.UTF_8)
        val remote = mtProto.uploadFileToChannel(
            channelId = idxChannel.channelId,
            accessHash = idxChannel.accessHash,
            fileName = INDEX_MANIFEST_FILENAME,
            mimeType = "application/json",
            totalSize = manifestBytes.size.toLong(),
            caption = "[MyBlackHoleIndex] $MANIFEST_SCHEMA_V1",
            openStream = { manifestBytes.inputStream() },
            onProgress = {}
        ).getOrThrow()

        db.activityLogDao().insertLog(
            ActivityLogEntity(
                fileName = INDEX_MANIFEST_FILENAME,
                operation = "SYNC",
                status = "COMPLETED",
                progress = 1f,
                destination = idxChannel.title,
                details = "Uploaded cloud index manifest (message #${remote.messageId})."
            )
        )
        remote
    }

    suspend fun restoreFromIndexChannel(): Result<Int> = runCatching {
        val session = mtProto.getStoredSession()
        if (session == null || !session.isAuthorized) {
            throw IllegalStateException("Connect your Telegram account before restoring from Index channel.")
        }

        val activeIdxId = preferences.preferencesFlow.first().activeIndexChannelId
        var idxChannel = (if (activeIdxId != 0L) db.telegramDataDao().getChannelById(activeIdxId) else null)
            ?: db.telegramDataDao().getIndexChannels().firstOrNull()

        if (idxChannel == null) {
            syncTelegramDialogs().getOrThrow()
            idxChannel = db.telegramDataDao().getIndexChannels().firstOrNull()
                ?: db.telegramDataDao().getChannelById(activeIdxId)
        }
        val resolvedIdx = idxChannel
            ?: throw IllegalStateException("Could not find a My Black Hole Index channel on this account.")

        preferences.setActiveIndexChannelId(resolvedIdx.channelId)
        val history = mtProto.fetchChannelMessages(resolvedIdx.channelId, resolvedIdx.accessHash, limit = 30).getOrThrow()
        val manifestMsg = history.firstOrNull {
            it.hasMedia &&
                it.documentId != 0L &&
                (it.fileName == INDEX_MANIFEST_FILENAME || it.fileName?.endsWith(".json", ignoreCase = true) == true)
        } ?: throw IllegalStateException("No index manifest backup was found in \"${resolvedIdx.title}\".")

        val tempDir = File(context.cacheDir, "index_restore").apply { if (!exists()) mkdirs() }
        val tempFile = File(tempDir, "restore_${System.currentTimeMillis()}.json")
        try {
            mtProto.downloadFileFromChannel(
                dcId = manifestMsg.dcId,
                documentId = manifestMsg.documentId,
                accessHash = manifestMsg.documentAccessHash,
                fileReferenceHex = manifestMsg.fileReferenceHex,
                totalSize = manifestMsg.sizeBytes,
                destinationFile = tempFile,
                channelId = resolvedIdx.channelId,
                channelAccessHash = resolvedIdx.accessHash,
                messageId = manifestMsg.messageId,
                onProgress = {}
            ).getOrThrow()

            val jsonText = tempFile.readText(Charsets.UTF_8)
            val restored = restoreCloudManifestJson(jsonText).getOrThrow()
            db.activityLogDao().insertLog(
                ActivityLogEntity(
                    fileName = INDEX_MANIFEST_FILENAME,
                    operation = "SYNC",
                    status = "COMPLETED",
                    progress = 1f,
                    destination = resolvedIdx.title,
                    details = "Restored $restored file reference(s) from Index channel."
                )
            )
            restored
        } finally {
            tempFile.delete()
        }
    }

    private companion object {
        private const val MANIFEST_SCHEMA_V1 = "my_black_hole_manifest_v1"
        private const val INDEX_MANIFEST_FILENAME = "mbh_index_manifest_v1.json"
    }

    suspend fun clearActivityLogs() {
        db.activityLogDao().clearLogs()
    }

    private data class UriMeta(val name: String, val mimeType: String, val sizeBytes: Long)

    private fun resolveUriMetadata(uri: Uri): UriMeta? {
        val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
        var name = "file_${System.currentTimeMillis()}"
        var size = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
            }
        }
        return UriMeta(name, mime, size)
    }

    private fun computeUriSha256(uri: Uri): String? {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            context.contentResolver.openInputStream(uri)?.use { input ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val r = input.read(buf)
                    if (r <= 0) break
                    digest.update(buf, 0, r)
                }
            } ?: return null
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (_: Throwable) {
            null
        }
    }

    private fun generateLocalThumbnail(uri: Uri, category: String, fileName: String): String? {
        return try {
            val thumbsDir = File(context.cacheDir, "thumbs").apply { if (!exists()) mkdirs() }
            val thumbFile = File(thumbsDir, "${System.currentTimeMillis()}_${fileName.hashCode()}.jpg")
            val bmp: Bitmap? = when (category) {
                "IMAGES" -> {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                        BitmapFactory.decodeStream(stream, null, opts)
                    }
                }
                "VIDEOS" -> {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(context, uri)
                        retriever.getFrameAtTime(500_000L)
                    } finally {
                        retriever.release()
                    }
                }
                else -> null
            }
            if (bmp != null) {
                thumbFile.outputStream().use { out ->
                    bmp.compress(Bitmap.CompressFormat.JPEG, 78, out)
                }
                bmp.recycle()
                thumbFile.absolutePath
            } else null
        } catch (_: Throwable) {
            null
        }
    }
}
