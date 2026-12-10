package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface UserAccountDao {
    @Query("SELECT * FROM user_accounts WHERE id = 1 LIMIT 1")
    fun observeAccount(): Flow<UserAccountEntity?>

    @Query("SELECT * FROM user_accounts WHERE id = 1 LIMIT 1")
    suspend fun getAccount(): UserAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(account: UserAccountEntity)

    @Query("DELETE FROM user_accounts")
    suspend fun clearAccount()
}

@Dao
interface CloudFolderDao {
    @Query("SELECT * FROM cloud_folders ORDER BY isPinned DESC, updatedAt DESC")
    fun observeAllFolders(): Flow<List<CloudFolderEntity>>

    @Query("SELECT * FROM cloud_folders WHERE parentFolderId IS NULL ORDER BY isPinned DESC, name ASC")
    fun observeRootFolders(): Flow<List<CloudFolderEntity>>

    @Query("SELECT * FROM cloud_folders WHERE parentFolderId = :parentId ORDER BY isPinned DESC, name ASC")
    fun observeChildFolders(parentId: Long): Flow<List<CloudFolderEntity>>

    @Query("SELECT * FROM cloud_folders WHERE id = :folderId LIMIT 1")
    fun observeFolder(folderId: Long): Flow<CloudFolderEntity?>

    @Query("SELECT * FROM cloud_folders WHERE id = :folderId LIMIT 1")
    suspend fun getFolderById(folderId: Long): CloudFolderEntity?

    @Query("SELECT * FROM cloud_folders WHERE telegramChannelId = :channelId LIMIT 1")
    suspend fun getFolderByTelegramChannelId(channelId: Long): CloudFolderEntity?

    @Query("SELECT * FROM cloud_folders")
    suspend fun getAllFoldersOnce(): List<CloudFolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolder(folder: CloudFolderEntity): Long

    @Update
    suspend fun updateFolder(folder: CloudFolderEntity)

    @Query("DELETE FROM cloud_folders WHERE id = :folderId")
    suspend fun deleteFolderById(folderId: Long)

    @Query("SELECT * FROM cloud_folders WHERE isFavorite = 1 ORDER BY name ASC")
    fun observeFavoriteFolders(): Flow<List<CloudFolderEntity>>
}

@Dao
interface CloudFileDao {
    @Query("SELECT * FROM cloud_files ORDER BY createdAt DESC")
    fun observeAllFiles(): Flow<List<CloudFileEntity>>

    @Query("SELECT * FROM cloud_files ORDER BY lastAccessedAt DESC LIMIT :limit")
    fun observeRecentFiles(limit: Int = 12): Flow<List<CloudFileEntity>>

    @Query("SELECT * FROM cloud_files WHERE folderId = :folderId ORDER BY createdAt DESC")
    fun observeFilesInFolder(folderId: Long): Flow<List<CloudFileEntity>>

    @Query("SELECT * FROM cloud_files WHERE category IN ('IMAGES', 'VIDEOS') ORDER BY createdAt DESC")
    fun observeGalleryMedia(): Flow<List<CloudFileEntity>>

    @Query("SELECT * FROM cloud_files WHERE category = 'AUDIO' ORDER BY name ASC")
    fun observeAudioFiles(): Flow<List<CloudFileEntity>>

    @Query("SELECT * FROM cloud_files WHERE isFavorite = 1 ORDER BY lastAccessedAt DESC")
    fun observeFavoriteFiles(): Flow<List<CloudFileEntity>>

    @Query("SELECT * FROM cloud_files WHERE id = :fileId LIMIT 1")
    fun observeFile(fileId: Long): Flow<CloudFileEntity?>

    @Query("SELECT * FROM cloud_files WHERE id = :fileId LIMIT 1")
    suspend fun getFileById(fileId: Long): CloudFileEntity?

    @Query("SELECT * FROM cloud_files WHERE sha256Checksum = :checksum LIMIT 1")
    suspend fun findByChecksum(checksum: String): CloudFileEntity?

    @Query("SELECT * FROM cloud_files WHERE telegramChannelId = :channelId AND telegramMessageId = :messageId LIMIT 1")
    suspend fun findByRemoteIds(channelId: Long, messageId: Long): CloudFileEntity?

    @Query("SELECT * FROM cloud_files WHERE folderId = :folderId")
    suspend fun getFilesInFolderOnce(folderId: Long): List<CloudFileEntity>

    @Query("SELECT * FROM cloud_files")
    suspend fun getAllFilesOnce(): List<CloudFileEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFile(file: CloudFileEntity): Long

    @Update
    suspend fun updateFile(file: CloudFileEntity)

    @Query("DELETE FROM cloud_files WHERE id = :fileId")
    suspend fun deleteFileById(fileId: Long)

    @Query("SELECT COUNT(*) FROM cloud_files")
    fun observeTotalFileCount(): Flow<Int>

    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM cloud_files")
    fun observeTotalIndexedBytes(): Flow<Long>
}

@Dao
interface FileMetadataDao {
    @Query("SELECT * FROM file_metadata")
    fun observeAllMetadata(): Flow<List<FileMetadataEntity>>

    @Query("SELECT * FROM file_metadata WHERE fileId = :fileId LIMIT 1")
    suspend fun getMetadata(fileId: Long): FileMetadataEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMetadata(metadata: FileMetadataEntity)
}

@Dao
interface TelegramDataDao {
    @Query("SELECT * FROM telegram_channels ORDER BY isStorageChannel DESC, updatedAt DESC")
    fun observeChannels(): Flow<List<TelegramChannelEntity>>

    @Query("SELECT * FROM telegram_channels WHERE isStorageChannel = 1")
    suspend fun getStorageChannels(): List<TelegramChannelEntity>

    @Query("SELECT * FROM telegram_channels WHERE isIndexChannel = 1 ORDER BY updatedAt DESC")
    suspend fun getIndexChannels(): List<TelegramChannelEntity>

    @Query("SELECT * FROM telegram_channels WHERE channelId = :channelId LIMIT 1")
    suspend fun getChannelById(channelId: Long): TelegramChannelEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChannels(channels: List<TelegramChannelEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChannel(channel: TelegramChannelEntity)

    @Query("SELECT * FROM telegram_messages WHERE channelId = :channelId ORDER BY timestamp DESC")
    fun observeMessages(channelId: Long): Flow<List<TelegramMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessages(messages: List<TelegramMessageEntity>)

    @Query("DELETE FROM telegram_messages WHERE channelId = :channelId")
    suspend fun clearChannelMessages(channelId: Long)
}

@Dao
interface TransferDao {
    @Query("SELECT * FROM upload_tasks ORDER BY createdAt DESC")
    fun observeUploadTasks(): Flow<List<UploadTaskEntity>>

    @Query("SELECT COUNT(*) FROM upload_tasks WHERE status IN ('QUEUED', 'UPLOADING', 'PAUSED')")
    fun observePendingUploadCount(): Flow<Int>

    @Query("SELECT * FROM upload_tasks WHERE id = :id LIMIT 1")
    suspend fun getUploadById(id: Long): UploadTaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUpload(task: UploadTaskEntity): Long

    @Update
    suspend fun updateUpload(task: UploadTaskEntity)

    @Query("SELECT * FROM download_tasks ORDER BY createdAt DESC")
    fun observeDownloadTasks(): Flow<List<DownloadTaskEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDownload(task: DownloadTaskEntity): Long

    @Update
    suspend fun updateDownload(task: DownloadTaskEntity)

    @Query("UPDATE upload_tasks SET status = 'PAUSED', errorMessage = 'Upload interrupted; tap retry to restart.', updatedAt = :now WHERE status = 'UPLOADING'")
    suspend fun recoverInterruptedUploads(now: Long): Int

    @Query("UPDATE download_tasks SET status = 'FAILED', errorMessage = 'Download interrupted before completion.', updatedAt = :now WHERE status = 'DOWNLOADING'")
    suspend fun recoverInterruptedDownloads(now: Long): Int
}

@Dao
interface BackupDao {
    @Query("SELECT * FROM backup_tasks ORDER BY createdAt DESC")
    fun observeBackupTasks(): Flow<List<BackupTaskEntity>>

    @Query("SELECT COUNT(*) FROM backup_tasks WHERE status = 'COMPLETED'")
    fun observeCompletedBackupCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM backup_tasks WHERE status = 'FAILED'")
    fun observeFailedBackupCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM backup_tasks WHERE status IN ('PENDING', 'BACKING_UP')")
    fun observePendingBackupCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBackupTask(task: BackupTaskEntity): Long

    @Update
    suspend fun updateBackupTask(task: BackupTaskEntity)

    @Query("UPDATE backup_tasks SET status = 'PENDING', errorMessage = 'Interrupted; queued for next backup run.', updatedAt = :now WHERE status = 'BACKING_UP'")
    suspend fun recoverInterruptedBackups(now: Long): Int
}

@Dao
interface ActivityLogDao {
    @Query("SELECT * FROM activity_logs ORDER BY timestamp DESC LIMIT 150")
    fun observeLogs(): Flow<List<ActivityLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: ActivityLogEntity): Long

    @Query("DELETE FROM activity_logs")
    suspend fun clearLogs()
}

@Dao
interface ShareAndSyncDao {
    @Query("SELECT * FROM share_records ORDER BY createdAt DESC")
    fun observeShareRecords(): Flow<List<ShareRecordEntity>>

    @Query("SELECT * FROM share_records WHERE id = :id LIMIT 1")
    suspend fun getShareRecordById(id: Long): ShareRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertShareRecord(record: ShareRecordEntity): Long

    @Query("UPDATE share_records SET isRevoked = 1 WHERE id = :id")
    suspend fun revokeShareRecord(id: Long)

    @Query("SELECT * FROM paired_devices ORDER BY lastSeenAt DESC")
    fun observePairedDevices(): Flow<List<PairedDeviceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPairedDevice(device: PairedDeviceEntity): Long
}

@Dao
interface VaultDao {
    @Query("SELECT * FROM vault_metadata ORDER BY importedAt DESC")
    fun observeVaultItems(): Flow<List<VaultMetadataEntity>>

    @Query("SELECT * FROM vault_metadata WHERE id = :id LIMIT 1")
    suspend fun getVaultItem(id: Long): VaultMetadataEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVaultItem(item: VaultMetadataEntity): Long

    @Query("DELETE FROM vault_metadata WHERE id = :id")
    suspend fun deleteVaultItem(id: Long)

    @Query("SELECT COALESCE(SUM(originalSizeBytes), 0) FROM vault_metadata")
    fun observeVaultTotalBytes(): Flow<Long>
}
