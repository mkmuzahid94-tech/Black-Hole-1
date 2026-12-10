package com.example.telegram

import android.content.Context
import com.example.security.KeystoreCryptoManager
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

data class MtProtoSession(
    val dcId: Int = 2,
    val authKey: ByteArray = ByteArray(0),
    val authKeyId: Long = 0L,
    val serverSalt: Long = 0L,
    val userId: Long = 0L,
    val phoneNumber: String = "",
    val isAuthorized: Boolean = false
) {
    val hasAuthKey: Boolean get() = authKey.size == 256 && authKeyId != 0L
}

class EncryptedSessionStore(
    private val context: Context,
    private val crypto: KeystoreCryptoManager
) {
    private val sessionFile: File
        get() = File(context.filesDir, "tg_mtproto_session.enc")

    @Synchronized
    fun load(): MtProtoSession? {
        val file = sessionFile
        if (!file.exists()) return null
        return try {
            val decrypted = crypto.decryptSessionBytes(file.readBytes()) ?: return null
            DataInputStream(ByteArrayInputStream(decrypted)).use { dis ->
                val dcId = dis.readInt()
                val authKeyLen = dis.readInt()
                if (authKeyLen !in 0..4096) return null
                val authKey = ByteArray(authKeyLen).also { if (authKeyLen > 0) dis.readFully(it) }
                val authKeyId = dis.readLong()
                val serverSalt = dis.readLong()
                val userId = dis.readLong()
                val phone = dis.readUTF()
                val authorized = dis.readBoolean()
                MtProtoSession(
                    dcId = dcId,
                    authKey = authKey,
                    authKeyId = authKeyId,
                    serverSalt = serverSalt,
                    userId = userId,
                    phoneNumber = phone,
                    isAuthorized = authorized
                )
            }
        } catch (_: Throwable) {
            null
        }
    }

    @Synchronized
    fun save(session: MtProtoSession) {
        val baos = ByteArrayOutputStream()
        DataOutputStream(baos).use { dos ->
            dos.writeInt(session.dcId)
            dos.writeInt(session.authKey.size)
            dos.write(session.authKey)
            dos.writeLong(session.authKeyId)
            dos.writeLong(session.serverSalt)
            dos.writeLong(session.userId)
            dos.writeUTF(session.phoneNumber)
            dos.writeBoolean(session.isAuthorized)
        }
        val encrypted = crypto.encryptSessionBytes(baos.toByteArray())
        sessionFile.writeBytes(encrypted)
    }

    @Synchronized
    fun clear() {
        if (sessionFile.exists()) {
            sessionFile.delete()
        }
    }
}
