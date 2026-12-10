package com.example.backup

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MyBlackHoleApp
import com.example.data.local.ActivityLogEntity
import com.example.data.local.BackupTaskEntity
import com.example.data.local.BlackHoleDatabase
import com.example.data.local.CloudFileEntity
import com.example.data.preferences.AppPreferencesRepository
import com.example.security.KeystoreCryptoManager
import com.example.telegram.EncryptedSessionStore
import com.example.telegram.RpcException
import com.example.telegram.TelegramConfig
import com.example.telegram.TelegramMtProtoClient
import com.example.util.FileCategoryUtils
import com.example.util.NotificationHelper
import kotlinx.coroutines.flow.first
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class AutoBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = BlackHoleDatabase.getInstance(applicationContext)
        val prefsRepo = AppPreferencesRepository(applicationContext)
        val prefs = prefsRepo.preferencesFlow.first()

        if (!prefs.autoBackupEnabled && !inputData.getBoolean(KEY_MANUAL_RUN, false)) {
            return Result.success()
        }

        if (!TelegramConfig.isApiConfigured()) {
            val configErr = TelegramConfig.configurationErrorMessage()
                ?: "Telegram API credentials are not configured."
            logBackupFailure(db, configErr)
            return Result.failure()
        }

        val app = applicationContext as? MyBlackHoleApp
        val sessionStore = app?.sessionStore
            ?: EncryptedSessionStore(applicationContext, KeystoreCryptoManager(applicationContext))
        val mtProto = app?.mtProtoClient ?: TelegramMtProtoClient(sessionStore)

        val session = try {
            sessionStore.load()
        } catch (sec: SecurityException) {
            logBackupFailure(db, sec.message ?: "Secure Keystore session unavailable.")
            return Result.failure()
        }

        if (session == null || !session.isAuthorized) {
            logBackupFailure(db, "Telegram account is not connected. Connect your account to run cloud backup.")
            return Result.failure()
        }

        val folders = db.cloudFolderDao().getAllFoldersOnce()
        val destFolder = folders.firstOrNull { it.id == prefs.backupDestinationFolderId }
            ?: folders.firstOrNull { it.telegramChannelId != 0L }

        if (destFolder == null || destFolder.telegramChannelId == 0L || destFolder.telegramAccessHash == 0L) {
            logBackupFailure(db, "No verified destination Telegram storage channel configured.")
            return Result.failure()
        }

        // Recover any previously interrupted BACKING_UP entries before starting
        db.backupDao().recoverInterruptedBackups(System.currentTimeMillis())

        val sourceTrees = prefs.backupSourceFolderUris
        if (sourceTrees.isEmpty()) {
            return Result.success()
        }

        var backedUpCount = 0
        var transientFailureCount = 0
        var permanentFailureCount = 0

        for (treeUriStr in sourceTrees) {
            if (isStopped) return Result.retry()
            val treeUri = Uri.parse(treeUriStr)
            val children = queryTreeDocuments(treeUri)
            for (doc in children) {
                if (isStopped) return Result.retry()

                val category = FileCategoryUtils.classifyMime(doc.mimeType, doc.name)
                val included = when (category) {
                    "IMAGES" -> prefs.backupIncludeImages
                    "VIDEOS" -> prefs.backupIncludeVideos
                    "DOCUMENTS" -> prefs.backupIncludeDocs
                    else -> prefs.backupIncludeOther
                }
                if (!included) continue
                if (prefs.backupExcludedFolders.any { doc.relativeParent.contains(it, ignoreCase = true) }) {
                    continue
                }
                if (doc.sizeBytes <= 0L) continue

                val sha256 = computeUriSha256(doc.uri) ?: continue
                val duplicate = db.cloudFileDao().findByChecksum(sha256)
                val isVerifiedRemote = duplicate != null &&
                    duplicate.telegramChannelId != 0L &&
                    duplicate.telegramMessageId != 0L &&
                    duplicate.telegramDocumentId != 0L
                if (isVerifiedRemote) {
                    db.backupDao().insertBackupTask(
                        BackupTaskEntity(
                            sourceUri = doc.uri.toString(),
                            fileName = doc.name,
                            fileSizeBytes = doc.sizeBytes,
                            destinationFolderId = destFolder.id,
                            status = "SKIPPED_DUPLICATE"
                        )
                    )
                    continue
                }

                val taskId = db.backupDao().insertBackupTask(
                    BackupTaskEntity(
                        sourceUri = doc.uri.toString(),
                        fileName = doc.name,
                        fileSizeBytes = doc.sizeBytes,
                        destinationFolderId = destFolder.id,
                        status = "BACKING_UP",
                        attemptCount = runAttemptCount + 1
                    )
                )

                val uploadRes = mtProto.uploadFileToChannel(
                    channelId = destFolder.telegramChannelId,
                    accessHash = destFolder.telegramAccessHash,
                    fileName = doc.name,
                    mimeType = doc.mimeType,
                    totalSize = doc.sizeBytes,
                    openStream = { applicationContext.contentResolver.openInputStream(doc.uri) },
                    onProgress = { uploaded ->
                        if (prefs.backupNotifications) {
                            val pct = if (doc.sizeBytes > 0) ((uploaded * 100) / doc.sizeBytes).toInt() else 0
                            NotificationHelper.postTransferNotification(
                                applicationContext,
                                9001,
                                "Backing up ${doc.name}",
                                "$pct% uploaded to ${destFolder.name}",
                                pct,
                                NotificationHelper.CHANNEL_BACKUP
                            )
                        }
                    }
                )

                if (uploadRes.isSuccess) {
                    val remote = uploadRes.getOrThrow()
                    db.cloudFileDao().insertFile(
                        CloudFileEntity(
                            folderId = destFolder.id,
                            name = doc.name,
                            mimeType = doc.mimeType,
                            category = category,
                            sizeBytes = doc.sizeBytes,
                            telegramChannelId = remote.channelId,
                            telegramMessageId = remote.messageId,
                            telegramDocumentId = remote.documentId,
                            telegramAccessHash = remote.accessHash,
                            fileReferenceHex = remote.fileReferenceHex,
                            dcId = remote.dcId,
                            sha256Checksum = sha256
                        )
                    )
                    db.backupDao().updateBackupTask(
                        BackupTaskEntity(
                            id = taskId,
                            sourceUri = doc.uri.toString(),
                            fileName = doc.name,
                            fileSizeBytes = doc.sizeBytes,
                            destinationFolderId = destFolder.id,
                            status = "COMPLETED",
                            attemptCount = runAttemptCount + 1
                        )
                    )
                    backedUpCount++
                } else {
                    val err = uploadRes.exceptionOrNull()
                    val isTransient = isTransientBackupError(err)
                    if (isTransient) transientFailureCount++ else permanentFailureCount++
                    db.backupDao().updateBackupTask(
                        BackupTaskEntity(
                            id = taskId,
                            sourceUri = doc.uri.toString(),
                            fileName = doc.name,
                            fileSizeBytes = doc.sizeBytes,
                            destinationFolderId = destFolder.id,
                            status = if (isTransient && runAttemptCount < 2) "PENDING" else "FAILED",
                            errorMessage = err?.message ?: "Upload failed",
                            attemptCount = runAttemptCount + 1
                        )
                    )
                }
            }
        }

        if (backedUpCount > 0 || (transientFailureCount == 0 && permanentFailureCount == 0)) {
            val now = System.currentTimeMillis()
            val next = now + TimeUnit.HOURS.toMillis(prefs.backupFrequencyHours.toLong().coerceAtLeast(1L))
            prefsRepo.setBackupTimestamps(now, next)
        }

        if (backedUpCount > 0 && prefs.backupNotifications) {
            NotificationHelper.postTransferNotification(
                applicationContext,
                9002,
                "Auto Backup Complete",
                "Backed up $backedUpCount file(s) safely. Source files kept untouched.",
                null,
                NotificationHelper.CHANNEL_BACKUP
            )
        }

        return when {
            transientFailureCount > 0 && runAttemptCount < 3 -> Result.retry()
            transientFailureCount > 0 || permanentFailureCount > 0 -> {
                logBackupFailure(
                    db,
                    "Backup finished with failures ($backedUpCount uploaded, ${transientFailureCount + permanentFailureCount} failed)."
                )
                Result.failure()
            }
            else -> Result.success()
        }
    }

    private suspend fun logBackupFailure(db: BlackHoleDatabase, message: String) {
        db.activityLogDao().insertLog(
            ActivityLogEntity(
                fileName = "Auto Backup",
                operation = "BACKUP",
                status = "FAILED",
                progress = 0f,
                destination = "Telegram Cloud",
                details = message
            )
        )
    }

    private fun isTransientBackupError(error: Throwable?): Boolean {
        return when (error) {
            is IOException -> true
            is RpcException -> {
                val msg = error.errorMessage
                msg.startsWith("FLOOD_WAIT_") || msg == "TIMEOUT" || msg == "RPC_CALL_FAIL" || msg == "INTERNAL"
            }
            else -> false
        }
    }

    private data class SafDocItem(
        val uri: Uri,
        val name: String,
        val mimeType: String,
        val sizeBytes: Long,
        val relativeParent: String
    )

    private fun queryTreeDocuments(treeUri: Uri): List<SafDocItem> {
        val result = mutableListOf<SafDocItem>()
        return try {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE
            )
            applicationContext.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0)
                    val name = cursor.getString(1) ?: continue
                    val mime = cursor.getString(2) ?: "application/octet-stream"
                    val size = cursor.getLong(3)
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    val fileUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                    result.add(SafDocItem(fileUri, name, mime, size, treeUri.lastPathSegment ?: ""))
                }
            }
            result
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun computeUriSha256(uri: Uri): String? {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            applicationContext.contentResolver.openInputStream(uri)?.use { input ->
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

    companion object {
        private const val PERIODIC_WORK_NAME = "my_black_hole_auto_backup"
        private const val ONETIME_WORK_NAME = "my_black_hole_manual_backup"
        private const val KEY_MANUAL_RUN = "manual_run"

        fun schedulePeriodic(
            context: Context,
            enabled: Boolean,
            frequencyHours: Int,
            wifiOnly: Boolean,
            chargingOnly: Boolean
        ) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(PERIODIC_WORK_NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresCharging(chargingOnly)
                .build()
            val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(
                frequencyHours.toLong().coerceAtLeast(1L),
                TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .build()
            wm.enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun triggerImmediateBackup(context: Context, wifiOnly: Boolean) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<AutoBackupWorker>()
                .setConstraints(constraints)
                .setInputData(androidx.work.workDataOf(KEY_MANUAL_RUN to true))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                ONETIME_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
