package com.example.security

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

class VaultKeystoreException(message: String, cause: Throwable? = null) : SecurityException(message, cause)

fun interface KeyProvider {
    fun getOrCreateAesKey(alias: String): SecretKey
}

class AndroidKeyStoreKeyProvider : KeyProvider {
    override fun getOrCreateAesKey(alias: String): SecretKey {
        return try {
            val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            val existing = ks.getKey(alias, null) as? SecretKey
            if (existing != null) return existing

            val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            val spec = KeyGenParameterSpec.Builder(
                alias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGen.init(spec)
            keyGen.generateKey()
        } catch (t: Throwable) {
            throw VaultKeystoreException(
                "Android Keystore is unavailable or hardware-backed key generation failed. Refusing insecure plaintext fallback.",
                t
            )
        }
    }

    private companion object {
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    }
}

/**
 * Manages Android Keystore-backed AES-256-GCM encryption for:
 * 1) Telegram MTProto session persistence at rest
 * 2) Local Private Vault chunked AEAD file encryption (.nomedia isolated)
 * 3) PBKDF2-HMAC-SHA256 PIN hashing for Vault & App Lock
 */
class KeystoreCryptoManager(
    private val context: Context,
    private val keyProvider: KeyProvider = AndroidKeyStoreKeyProvider()
) {

    companion object {
        private const val VAULT_KEY_ALIAS = "my_black_hole_vault_master_v1"
        private const val SESSION_KEY_ALIAS = "my_black_hole_tg_session_v1"
        private const val GCM_TAG_BITS = 128
        private const val CHUNK_SIZE = 64 * 1024 // 64 KB chunks for memory-safe encryption
        private const val MAX_CHUNK_CIPHERTEXT = CHUNK_SIZE + 64
        private const val PREFS_PIN_FILE = "vault_security_meta"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_PIN_SALT = "pin_salt"
        private const val KEY_RECOVERY_HASH = "recovery_hash"
    }

    private val secureRandom = SecureRandom()
    private val securityPrefs by lazy {
        context.getSharedPreferences(PREFS_PIN_FILE, Context.MODE_PRIVATE)
    }

    val vaultDir: File by lazy {
        File(context.filesDir, "private_vault").apply {
            if (!exists()) mkdirs()
            val nomedia = File(this, ".nomedia")
            if (!nomedia.exists()) nomedia.createNewFile()
        }
    }

    private fun getOrCreateAesKey(alias: String): SecretKey = keyProvider.getOrCreateAesKey(alias)

    fun encryptSessionBytes(plainBytes: ByteArray): ByteArray {
        val key = getOrCreateAesKey(SESSION_KEY_ALIAS)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plainBytes)
        return ByteArray(1 + iv.size + ciphertext.size).apply {
            this[0] = iv.size.toByte()
            System.arraycopy(iv, 0, this, 1, iv.size)
            System.arraycopy(ciphertext, 0, this, 1 + iv.size, ciphertext.size)
        }
    }

    fun decryptSessionBytes(payload: ByteArray): ByteArray? {
        return try {
            if (payload.size < 14) return null
            val ivLen = payload[0].toInt() and 0xFF
            if (ivLen !in 12..16 || payload.size <= 1 + ivLen) return null
            val iv = payload.copyOfRange(1, 1 + ivLen)
            val ciphertext = payload.copyOfRange(1 + ivLen, payload.size)
            val key = getOrCreateAesKey(SESSION_KEY_ALIAS)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.doFinal(ciphertext)
        } catch (_: Throwable) {
            null
        }
    }

    data class EncryptedVaultResult(
        val encryptedFile: File,
        val ivBase64: String,
        val originalSize: Long,
        val sha256Hex: String
    )

    fun encryptStreamToVault(input: InputStream, targetFileName: String): EncryptedVaultResult {
        val key = getOrCreateAesKey(VAULT_KEY_ALIAS)
        val outFile = File(vaultDir, targetFileName)
        val digest = MessageDigest.getInstance("SHA-256")
        var totalSize = 0L
        var firstIvBase64 = ""

        try {
            DataOutputStream(outFile.outputStream().buffered()).use { dos ->
                val buffer = ByteArray(CHUNK_SIZE)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    val chunk = if (read == buffer.size) buffer else buffer.copyOf(read)
                    digest.update(chunk)
                    totalSize += read

                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.ENCRYPT_MODE, key)
                    val iv = cipher.iv
                    if (firstIvBase64.isEmpty()) {
                        firstIvBase64 = Base64.encodeToString(iv, Base64.NO_WRAP)
                    }
                    val encryptedChunk = cipher.doFinal(chunk)

                    dos.writeInt(iv.size)
                    dos.write(iv)
                    dos.writeInt(encryptedChunk.size)
                    dos.write(encryptedChunk)
                }
                dos.writeInt(-1) // EOF marker
            }
        } catch (t: Throwable) {
            outFile.delete()
            throw t
        }

        val hashHex = digest.digest().joinToString("") { "%02x".format(it) }
        return EncryptedVaultResult(
            encryptedFile = outFile,
            ivBase64 = firstIvBase64,
            originalSize = totalSize,
            sha256Hex = hashHex
        )
    }

    fun decryptVaultFileToStream(
        encryptedFile: File,
        output: OutputStream,
        expectedSha256: String? = null
    ): Boolean {
        if (!encryptedFile.exists() || !encryptedFile.isFile) return false
        return try {
            val key = getOrCreateAesKey(VAULT_KEY_ALIAS)
            val digest = if (!expectedSha256.isNullOrBlank()) MessageDigest.getInstance("SHA-256") else null
            DataInputStream(encryptedFile.inputStream().buffered()).use { dis ->
                while (true) {
                    val ivLen = dis.readInt()
                    if (ivLen == -1) break
                    if (ivLen !in 12..16) return false
                    val iv = ByteArray(ivLen)
                    dis.readFully(iv)
                    val cipherLen = dis.readInt()
                    if (cipherLen !in 16..MAX_CHUNK_CIPHERTEXT) return false
                    val cipherBytes = ByteArray(cipherLen)
                    dis.readFully(cipherBytes)

                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
                    val plain = cipher.doFinal(cipherBytes)
                    digest?.update(plain)
                    output.write(plain)
                }
            }
            if (digest != null && !expectedSha256.isNullOrBlank()) {
                val actualHex = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actualHex.equals(expectedSha256.trim(), ignoreCase = true)) {
                    return false
                }
            }
            output.flush()
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun hasPinConfigured(): Boolean =
        !securityPrefs.getString(KEY_PIN_HASH, null).isNullOrEmpty()

    fun setPin(pin: String) {
        val salt = ByteArray(16).also { secureRandom.nextBytes(it) }
        val hash = pbkdf2(pin, salt)
        securityPrefs.edit()
            .putString(KEY_PIN_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(KEY_PIN_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
            .apply()
    }

    fun verifyPin(pin: String): Boolean {
        val saltB64 = securityPrefs.getString(KEY_PIN_SALT, null) ?: return false
        val expectedB64 = securityPrefs.getString(KEY_PIN_HASH, null) ?: return false
        val salt = Base64.decode(saltB64, Base64.NO_WRAP)
        val expected = Base64.decode(expectedB64, Base64.NO_WRAP)
        val actual = pbkdf2(pin, salt)
        return MessageDigest.isEqual(expected, actual)
    }

    fun generateAndStoreRecoveryCode(): String {
        val bytes = ByteArray(12).also { secureRandom.nextBytes(it) }
        val code = bytes.joinToString("") { "%02X".format(it) }
            .chunked(4)
            .joinToString("-")
        val digest = MessageDigest.getInstance("SHA-256").digest(code.toByteArray())
        securityPrefs.edit()
            .putString(KEY_RECOVERY_HASH, Base64.encodeToString(digest, Base64.NO_WRAP))
            .apply()
        return code
    }

    fun verifyRecoveryCodeAndResetPin(recoveryCode: String, newPin: String): Boolean {
        val expectedB64 = securityPrefs.getString(KEY_RECOVERY_HASH, null) ?: return false
        val expected = Base64.decode(expectedB64, Base64.NO_WRAP)
        val actual = MessageDigest.getInstance("SHA-256").digest(recoveryCode.trim().uppercase().toByteArray())
        if (!MessageDigest.isEqual(expected, actual)) return false
        setPin(newPin)
        return true
    }

    private fun pbkdf2(pin: String, salt: ByteArray): ByteArray {
        val factory = SecretKeyFactory.getInstance(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) "PBKDF2WithHmacSHA256"
            else "PBKDF2WithHmacSHA1"
        )
        val spec = PBEKeySpec(pin.toCharArray(), salt, 60_000, 256)
        return factory.generateSecret(spec).encoded
    }
}
