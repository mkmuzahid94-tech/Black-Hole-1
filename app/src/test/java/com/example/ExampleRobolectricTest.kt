package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.*
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.repository.BlackHoleRepository
import com.example.data.share.ExternalShareBackendClient
import com.example.security.KeyProvider
import com.example.security.KeystoreCryptoManager
import com.example.security.VaultKeystoreException
import com.example.telegram.EncryptedSessionStore
import com.example.telegram.MtProtoSession
import com.example.telegram.TelegramConfig
import com.example.telegram.TelegramMtProtoClient
import com.example.util.NetworkMonitor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private fun newTestKeyProvider(): KeyProvider {
        val keys = ConcurrentHashMap<String, SecretKey>()
        val rng = SecureRandom()
        return KeyProvider { alias ->
            keys.getOrPut(alias) {
                val raw = ByteArray(32).also { rng.nextBytes(it) }
                SecretKeySpec(raw, "AES")
            }
        }
    }

    @Test
    fun `app name matches My Black Hole`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("My Black Hole", context.getString(R.string.app_name))
    }

    @Test
    fun `production KeystoreCryptoManager fails closed without plaintext fallback when AndroidKeyStore is unavailable`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prodCrypto = KeystoreCryptoManager(context)
        try {
            prodCrypto.encryptSessionBytes("secret_session".toByteArray())
            // On a real Android device with AndroidKeyStore this succeeds; under Robolectric it must fail closed.
        } catch (ex: VaultKeystoreException) {
            assertTrue(ex.message!!.contains("Refusing insecure plaintext fallback"))
        }
        val fallbackFiles = context.filesDir.listFiles { _, name -> name.startsWith(".ks_fallback_") }
        assertTrue(fallbackFiles == null || fallbackFiles.isEmpty())
    }

    @Test
    fun `room database persists folders, files, vault metadata, enforces unique telegram messages, and recovers interrupted tasks`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, BlackHoleDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        try {
            val folderId = db.cloudFolderDao().insertFolder(
                CloudFolderEntity(name = "Astrophotography", colorHex = 0xFF69A9FFL)
            )
            assertTrue(folderId > 0L)

            val fileId = db.cloudFileDao().insertFile(
                CloudFileEntity(
                    folderId = folderId,
                    name = "orion_nebula.jpg",
                    mimeType = "image/jpeg",
                    category = "IMAGES",
                    sizeBytes = 2048L,
                    isFavorite = true
                )
            )
            assertTrue(fileId > 0L)

            val favs = db.cloudFileDao().observeFavoriteFiles().first()
            assertTrue(favs.any { it.name == "orion_nebula.jpg" })

            // Verify unique (channelId, messageId) replaces duplicates instead of accumulating
            db.telegramDataDao().insertMessages(
                listOf(
                    TelegramMessageEntity(channelId = 900L, messageId = 15L, senderName = "A", textPreview = "first"),
                    TelegramMessageEntity(channelId = 900L, messageId = 15L, senderName = "A", textPreview = "updated")
                )
            )
            val msgs = db.telegramDataDao().observeMessages(900L).first()
            assertEquals(1, msgs.size)
            assertEquals("updated", msgs.first().textPreview)

            // Verify interrupted task recovery
            db.transferDao().insertUpload(
                UploadTaskEntity(
                    fileName = "stuck.bin",
                    sourceUri = "content://test/1",
                    mimeType = "application/octet-stream",
                    fileSizeBytes = 100L,
                    destinationFolderId = folderId,
                    destinationFolderName = "Astrophotography",
                    status = "UPLOADING"
                )
            )
            db.transferDao().insertDownload(
                DownloadTaskEntity(fileId = fileId, fileName = "orion_nebula.jpg", fileSizeBytes = 2048L, status = "DOWNLOADING")
            )
            db.backupDao().insertBackupTask(
                BackupTaskEntity(sourceUri = "content://test/2", fileName = "cam.jpg", fileSizeBytes = 500L, destinationFolderId = folderId, status = "BACKING_UP")
            )

            val now = System.currentTimeMillis()
            assertEquals(1, db.transferDao().recoverInterruptedUploads(now))
            assertEquals(1, db.transferDao().recoverInterruptedDownloads(now))
            assertEquals(1, db.backupDao().recoverInterruptedBackups(now))
            assertEquals("PAUSED", db.transferDao().observeUploadTasks().first().first().status)
            assertEquals("FAILED", db.transferDao().observeDownloadTasks().first().first().status)
            assertEquals("PENDING", db.backupDao().observeBackupTasks().first().first().status)
        } finally {
            db.close()
        }
    }

    @Test
    fun `keystore vault encrypts, verifies checksum, rejects corrupted ciphertext, and tests PIN and recovery code`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val crypto = KeystoreCryptoManager(context, newTestKeyProvider())

        val plainText = "Obsidian Private Vault Payload • 2026".repeat(50).toByteArray()
        val enc = crypto.encryptStreamToVault(ByteArrayInputStream(plainText), "test_vault_item.mbhv")
        assertTrue(enc.encryptedFile.exists())
        assertEquals(plainText.size.toLong(), enc.originalSize)

        val out = ByteArrayOutputStream()
        assertTrue(crypto.decryptVaultFileToStream(enc.encryptedFile, out, expectedSha256 = enc.sha256Hex))
        assertArrayEquals(plainText, out.toByteArray())

        // Wrong SHA-256 must fail decryption verification
        assertFalse(crypto.decryptVaultFileToStream(enc.encryptedFile, ByteArrayOutputStream(), expectedSha256 = "deadbeef"))

        // Corrupted ciphertext byte must fail GCM authentication
        val corrupted = File(crypto.vaultDir, "corrupted_vault_item.mbhv")
        val rawBytes = enc.encryptedFile.readBytes()
        rawBytes[rawBytes.size - 10] = (rawBytes[rawBytes.size - 10].toInt() xor 0x55).toByte()
        corrupted.writeBytes(rawBytes)
        assertFalse(crypto.decryptVaultFileToStream(corrupted, ByteArrayOutputStream(), expectedSha256 = enc.sha256Hex))
        corrupted.delete()

        crypto.setPin("4829")
        assertTrue(crypto.verifyPin("4829"))
        assertFalse(crypto.verifyPin("0000"))

        val recovery = crypto.generateAndStoreRecoveryCode()
        assertTrue(crypto.verifyRecoveryCodeAndResetPin(recovery, "9173"))
        assertTrue(crypto.verifyPin("9173"))

        enc.encryptedFile.delete()
    }

    @Test
    fun `encrypted telegram session store round trip and clear`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val crypto = KeystoreCryptoManager(context, newTestKeyProvider())
        val store = EncryptedSessionStore(context, crypto)

        val session = MtProtoSession(
            dcId = 4,
            authKey = ByteArray(256) { (it % 251).toByte() },
            authKeyId = 987654321L,
            serverSalt = 123456789L,
            userId = 42L,
            phoneNumber = "+8801700000000",
            isAuthorized = true
        )
        store.save(session)
        val loaded = store.load()
        assertNotNull(loaded)
        assertEquals(4, loaded!!.dcId)
        assertEquals(42L, loaded.userId)
        assertTrue(loaded.isAuthorized)

        store.clear()
        assertNull(store.load())
    }

    @Test
    fun `repository exports and idempotently restores v1 manifest and clears vault preview cache`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, BlackHoleDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val crypto = KeystoreCryptoManager(context, newTestKeyProvider())
        val sessionStore = EncryptedSessionStore(context, crypto)
        val repo = BlackHoleRepository(
            context = context,
            db = db,
            preferences = AppPreferencesRepository(context),
            crypto = crypto,
            mtProto = TelegramMtProtoClient(sessionStore),
            networkMonitor = NetworkMonitor(context),
            shareBackendClient = ExternalShareBackendClient()
        )
        try {
            val fId = db.cloudFolderDao().insertFolder(
                CloudFolderEntity(name = "BackupVault", telegramChannelId = 7001L, telegramAccessHash = 999L)
            )
            db.cloudFileDao().insertFile(
                CloudFileEntity(
                    folderId = fId,
                    name = "contract.pdf",
                    mimeType = "application/pdf",
                    category = "DOCUMENTS",
                    sizeBytes = 12345L,
                    telegramChannelId = 7001L,
                    telegramMessageId = 88L,
                    telegramDocumentId = 555666L,
                    telegramAccessHash = 777888L,
                    fileReferenceHex = "010203",
                    dcId = 2,
                    sha256Checksum = "abc123"
                )
            )
            val manifest = repo.exportCloudManifestJson()
            assertTrue(manifest.contains("my_black_hole_manifest_v1"))

            // Clear tables to simulate new device restore
            db.cloudFileDao().getAllFilesOnce().forEach { db.cloudFileDao().deleteFileById(it.id) }
            db.cloudFolderDao().getAllFoldersOnce().forEach { db.cloudFolderDao().deleteFolderById(it.id) }

            val firstRestore = repo.restoreCloudManifestJson(manifest).getOrThrow()
            assertEquals(1, firstRestore)
            // Idempotent re-restore should add 0 duplicates
            val secondRestore = repo.restoreCloudManifestJson(manifest).getOrThrow()
            assertEquals(0, secondRestore)

            // Reject invalid schema
            val invalidRes = repo.restoreCloudManifestJson("{\"schema\":\"unknown_v99\",\"folders\":[],\"files\":[]}")
            assertTrue(invalidRes.isFailure)

            // Preview cache cleanup
            val previewDir = File(context.cacheDir, "vault_preview").apply { mkdirs() }
            val dummyPreview = File(previewDir, "temp_secret.pdf").apply { writeText("decrypted") }
            assertTrue(dummyPreview.exists())
            repo.clearVaultPreviewCache()
            assertFalse(dummyPreview.exists())
        } finally {
            db.close()
        }
    }

    @Test
    fun `telegram config detects placeholders, verifies buildconfig fields, and keeps optional share backend disabled`() {
        assertNull(TelegramConfig.parseApiId("CONFIGURE_IN_SECRETS"))
        assertNull(TelegramConfig.parseApiId(""))
        assertNull(TelegramConfig.parseApiHash("CONFIGURE_IN_SECRETS"))
        assertNull(TelegramConfig.parseApiHash(""))
        assertNotNull(BuildConfig.TELEGRAM_API_ID)
        assertNotNull(BuildConfig.TELEGRAM_API_HASH)
        assertFalse(TelegramConfig.isShareBackendConfigured())
        assertNull(TelegramConfig.shareBackendBaseUrl)
    }

    @Test
    fun `migration 3 to 4 deduplicates telegram_messages and adds v4 indices cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_${System.currentTimeMillis()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        val sqlite = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        sqlite.execSQL(
            """
            CREATE TABLE IF NOT EXISTS telegram_messages (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                channelId INTEGER NOT NULL,
                messageId INTEGER NOT NULL,
                senderName TEXT NOT NULL,
                textPreview TEXT NOT NULL,
                mediaMimeType TEXT,
                mediaFileName TEXT,
                mediaSizeBytes INTEGER NOT NULL,
                hasMedia INTEGER NOT NULL,
                timestamp INTEGER NOT NULL
            )
            """.trimIndent()
        )
        sqlite.execSQL("CREATE INDEX IF NOT EXISTS index_telegram_messages_channelId ON telegram_messages(channelId)")
        sqlite.execSQL("CREATE TABLE IF NOT EXISTS cloud_files (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, folderId INTEGER NOT NULL, name TEXT NOT NULL, mimeType TEXT NOT NULL, category TEXT NOT NULL, sizeBytes INTEGER NOT NULL, telegramChannelId INTEGER NOT NULL, telegramMessageId INTEGER NOT NULL, telegramDocumentId INTEGER NOT NULL, telegramAccessHash INTEGER NOT NULL, fileReferenceHex TEXT NOT NULL, dcId INTEGER NOT NULL, localCachePath TEXT, thumbnailPath TEXT, sha256Checksum TEXT NOT NULL, width INTEGER NOT NULL, height INTEGER NOT NULL, durationMs INTEGER NOT NULL, isFavorite INTEGER NOT NULL, isDownloaded INTEGER NOT NULL, createdAt INTEGER NOT NULL, lastAccessedAt INTEGER NOT NULL)")
        sqlite.execSQL("CREATE TABLE IF NOT EXISTS upload_tasks (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, fileName TEXT NOT NULL, sourceUri TEXT NOT NULL, mimeType TEXT NOT NULL, fileSizeBytes INTEGER NOT NULL, bytesUploaded INTEGER NOT NULL, destinationFolderId INTEGER NOT NULL, destinationFolderName TEXT NOT NULL, status TEXT NOT NULL, errorMessage TEXT, sha256Checksum TEXT NOT NULL, wifiOnly INTEGER NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
        sqlite.execSQL("CREATE TABLE IF NOT EXISTS download_tasks (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, fileId INTEGER NOT NULL, fileName TEXT NOT NULL, fileSizeBytes INTEGER NOT NULL, bytesDownloaded INTEGER NOT NULL, destinationPath TEXT NOT NULL, status TEXT NOT NULL, errorMessage TEXT, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
        sqlite.execSQL("CREATE TABLE IF NOT EXISTS backup_tasks (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, sourceUri TEXT NOT NULL, fileName TEXT NOT NULL, fileSizeBytes INTEGER NOT NULL, destinationFolderId INTEGER NOT NULL, status TEXT NOT NULL, errorMessage TEXT, attemptCount INTEGER NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")

        sqlite.execSQL("INSERT INTO telegram_messages (channelId, messageId, senderName, textPreview, mediaSizeBytes, hasMedia, timestamp) VALUES (101, 55, 'Alice', 'older', 0, 0, 1000)")
        sqlite.execSQL("INSERT INTO telegram_messages (channelId, messageId, senderName, textPreview, mediaSizeBytes, hasMedia, timestamp) VALUES (101, 55, 'Alice', 'newer', 0, 0, 2000)")
        sqlite.close()

        val reopened = android.database.sqlite.SQLiteDatabase.openDatabase(dbFile.absolutePath, null, android.database.sqlite.SQLiteDatabase.OPEN_READWRITE)
        val supportDb = object : androidx.sqlite.db.SupportSQLiteDatabase by androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory()
            .create(
                androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(dbName)
                    .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(4) {
                        override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {}
                        override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
                    })
                    .build()
            ).writableDatabase {}
        reopened.close()

        BlackHoleDatabase.MIGRATION_3_4.migrate(supportDb)
        supportDb.query("SELECT textPreview FROM telegram_messages WHERE channelId = 101 AND messageId = 55").use { c ->
            assertEquals(1, c.count)
            assertTrue(c.moveToFirst())
            assertEquals("newer", c.getString(0))
        }
        supportDb.close()
        dbFile.delete()
    }
}
