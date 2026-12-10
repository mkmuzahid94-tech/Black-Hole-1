package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        UserAccountEntity::class,
        CloudFolderEntity::class,
        CloudFileEntity::class,
        TelegramChannelEntity::class,
        TelegramMessageEntity::class,
        FileMetadataEntity::class,
        FavoriteEntity::class,
        UploadTaskEntity::class,
        DownloadTaskEntity::class,
        BackupTaskEntity::class,
        ActivityLogEntity::class,
        PairedDeviceEntity::class,
        ShareRecordEntity::class,
        VaultMetadataEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class BlackHoleDatabase : RoomDatabase() {
    abstract fun userAccountDao(): UserAccountDao
    abstract fun cloudFolderDao(): CloudFolderDao
    abstract fun cloudFileDao(): CloudFileDao
    abstract fun fileMetadataDao(): FileMetadataDao
    abstract fun telegramDataDao(): TelegramDataDao
    abstract fun transferDao(): TransferDao
    abstract fun backupDao(): BackupDao
    abstract fun activityLogDao(): ActivityLogDao
    abstract fun shareAndSyncDao(): ShareAndSyncDao
    abstract fun vaultDao(): VaultDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cloud_folders ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE share_records ADD COLUMN externalShareId TEXT")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "DELETE FROM telegram_messages WHERE id NOT IN " +
                        "(SELECT MAX(id) FROM telegram_messages GROUP BY channelId, messageId)"
                )
                db.execSQL("DROP INDEX IF EXISTS index_telegram_messages_channelId")
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_telegram_messages_channelId_messageId " +
                        "ON telegram_messages(channelId, messageId)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_cloud_files_telegramDocumentId " +
                        "ON cloud_files(telegramDocumentId)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_cloud_files_sha256Checksum " +
                        "ON cloud_files(sha256Checksum)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_upload_tasks_status " +
                        "ON upload_tasks(status)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_download_tasks_status " +
                        "ON download_tasks(status)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_backup_tasks_status " +
                        "ON backup_tasks(status)"
                )
            }
        }

        @Volatile
        private var INSTANCE: BlackHoleDatabase? = null

        fun getInstance(context: Context): BlackHoleDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BlackHoleDatabase::class.java,
                    "my_black_hole.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
