package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "user_accounts")
data class UserAccountEntity(
    @PrimaryKey val id: Long = 1L,
    val telegramUserId: Long = 0L,
    val phoneNumber: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val username: String = "",
    val isPremium: Boolean = false,
    val dcId: Int = 2,
    val isConnected: Boolean = false,
    val lastSyncAt: Long = 0L
)

@Entity(
    tableName = "cloud_folders",
    indices = [Index("parentFolderId"), Index("telegramChannelId")]
)
data class CloudFolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val parentFolderId: Long? = null,
    val telegramChannelId: Long = 0L,
    val telegramAccessHash: Long = 0L,
    val colorHex: Long = 0xFF69A9FFL,
    val iconName: String = "folder",
    val isPinned: Boolean = false,
    val isFavorite: Boolean = false,
    val itemCount: Int = 0,
    val totalSizeBytes: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "cloud_files",
    indices = [
        Index("folderId"),
        Index("category"),
        Index("telegramMessageId"),
        Index("telegramDocumentId"),
        Index("sha256Checksum")
    ]
)
data class CloudFileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val folderId: Long,
    val name: String,
    val mimeType: String,
    val category: String, // IMAGES, VIDEOS, AUDIO, DOCUMENTS, ARCHIVES, APPLICATIONS, OTHER
    val sizeBytes: Long,
    val telegramChannelId: Long = 0L,
    val telegramMessageId: Long = 0L,
    val telegramDocumentId: Long = 0L,
    val telegramAccessHash: Long = 0L,
    val fileReferenceHex: String = "",
    val dcId: Int = 2,
    val localCachePath: String? = null,
    val thumbnailPath: String? = null,
    val sha256Checksum: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0L,
    val isFavorite: Boolean = false,
    val isDownloaded: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val lastAccessedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "telegram_channels")
data class TelegramChannelEntity(
    @PrimaryKey val channelId: Long,
    val accessHash: Long = 0L,
    val title: String,
    val username: String? = null,
    val dialogType: String = "CHANNEL", // CHANNEL, GROUP, PRIVATE, SAVED_MESSAGES
    val isPrivate: Boolean = true,
    val isStorageChannel: Boolean = false,
    val isIndexChannel: Boolean = false,
    val memberCount: Int = 0,
    val dcId: Int = 2,
    val lastMessageId: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "telegram_messages",
    indices = [Index(value = ["channelId", "messageId"], unique = true)]
)
data class TelegramMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val channelId: Long,
    val messageId: Long,
    val senderName: String,
    val textPreview: String,
    val mediaMimeType: String? = null,
    val mediaFileName: String? = null,
    val mediaSizeBytes: Long = 0L,
    val hasMedia: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "file_metadata")
data class FileMetadataEntity(
    @PrimaryKey val fileId: Long,
    val artist: String? = null,
    val album: String? = null,
    val albumArtPath: String? = null,
    val pageCount: Int = 0,
    val faceClusterId: String? = null,
    val faceCount: Int = 0,
    val exifDateMs: Long = 0L,
    val customTags: String = ""
)

@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val targetType: String, // FILE or FOLDER
    val targetId: Long,
    val starredAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "upload_tasks",
    indices = [Index("status")]
)
data class UploadTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val fileName: String,
    val sourceUri: String,
    val mimeType: String,
    val fileSizeBytes: Long,
    val bytesUploaded: Long = 0L,
    val destinationFolderId: Long,
    val destinationFolderName: String,
    val status: String = "QUEUED", // QUEUED, UPLOADING, PAUSED, COMPLETED, FAILED, CANCELLED
    val errorMessage: String? = null,
    val sha256Checksum: String = "",
    val wifiOnly: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "download_tasks",
    indices = [Index("status")]
)
data class DownloadTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val fileId: Long,
    val fileName: String,
    val fileSizeBytes: Long,
    val bytesDownloaded: Long = 0L,
    val destinationPath: String = "",
    val status: String = "QUEUED", // QUEUED, DOWNLOADING, COMPLETED, FAILED, CANCELLED
    val errorMessage: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "backup_tasks",
    indices = [Index("status")]
)
data class BackupTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sourceUri: String,
    val fileName: String,
    val fileSizeBytes: Long,
    val destinationFolderId: Long,
    val status: String = "PENDING", // PENDING, BACKING_UP, COMPLETED, FAILED, SKIPPED_DUPLICATE
    val errorMessage: String? = null,
    val attemptCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "activity_logs")
data class ActivityLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val fileName: String,
    val operation: String, // UPLOAD, DOWNLOAD, BACKUP, DELETE, SYNC, VAULT
    val status: String, // IN_PROGRESS, COMPLETED, FAILED, CANCELLED
    val progress: Float = 0f,
    val destination: String,
    val details: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "paired_devices")
data class PairedDeviceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val deviceName: String,
    val platform: String = "Windows PC",
    val syncFolderPath: String = "",
    val status: String = "COMING_SOON",
    val conflictPolicy: String = "KEEP_BOTH",
    val lastSeenAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "share_records")
data class ShareRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val fileId: Long,
    val fileName: String,
    val shareType: String, // ANDROID_SHEET, TELEGRAM, EXTERNAL_LINK
    val externalShareId: String? = null,
    val shareUrl: String? = null,
    val expiresAt: Long? = null,
    val hasPassword: Boolean = false,
    val isRevoked: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "vault_metadata")
data class VaultMetadataEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val originalName: String,
    val mimeType: String,
    val category: String,
    val encryptedFilePath: String,
    val originalSizeBytes: Long,
    val ivBase64: String,
    val sha256Checksum: String,
    val importedAt: Long = System.currentTimeMillis(),
    val lastUnlockedAt: Long = 0L
)
