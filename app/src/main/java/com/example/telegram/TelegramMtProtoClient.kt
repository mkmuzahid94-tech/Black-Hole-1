package com.example.telegram

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.math.min

data class SentCodeInfo(
    val phoneNumber: String,
    val phoneCodeHash: String,
    val codeLength: Int = 5,
    val timeoutSeconds: Int = 60
)

sealed interface TelegramAuthResult {
    data class Authenticated(
        val userId: Long,
        val firstName: String,
        val lastName: String,
        val username: String,
        val phoneNumber: String,
        val isPremium: Boolean,
        val dcId: Int
    ) : TelegramAuthResult

    data class TwoFactorRequired(
        val hint: String
    ) : TelegramAuthResult
}

data class RemoteChannelInfo(
    val channelId: Long,
    val accessHash: Long,
    val title: String,
    val username: String?,
    val dialogType: String,
    val isPrivate: Boolean,
    val dcId: Int
)

data class UploadedRemoteMessage(
    val channelId: Long,
    val messageId: Long,
    val documentId: Long,
    val accessHash: Long,
    val fileReferenceHex: String,
    val dcId: Int
)

data class RemoteHistoryItem(
    val messageId: Long,
    val senderName: String,
    val textPreview: String,
    val hasMedia: Boolean,
    val fileName: String?,
    val mimeType: String?,
    val sizeBytes: Long,
    val timestampMs: Long,
    val documentId: Long = 0L,
    val documentAccessHash: Long = 0L,
    val fileReferenceHex: String = "",
    val dcId: Int = 2
)

/**
 * Direct Telegram MTProto 2.0 client using user-owned Telegram account.
 * Never uses Telegram Bot API; never fabricates credentials, channels, or message IDs.
 */
class TelegramMtProtoClient(
    private val sessionStore: EncryptedSessionStore
) {
    private val transports = mutableMapOf<Int, MtProtoTransport>()
    private val random = SecureRandom()

    fun isApiConfigured(): Boolean = TelegramConfig.isApiConfigured()

    fun getStoredSession(): MtProtoSession? = sessionStore.load()

    private fun getOrCreateTransport(dcId: Int): MtProtoTransport {
        val (apiId, _) = TelegramConfig.requireCredentials()
        return transports.getOrPut(dcId) {
            val t = MtProtoTransport(dcId, apiId)
            val saved = sessionStore.load()
            if (saved != null && saved.dcId == dcId && saved.hasAuthKey) {
                t.loadAuth(saved.authKey, saved.authKeyId, saved.serverSalt)
            }
            t
        }
    }

    private suspend fun <T> executeWithDcMigration(
        initialDc: Int,
        block: suspend (MtProtoTransport) -> T
    ): T {
        var dc = initialDc
        repeat(3) {
            val transport = getOrCreateTransport(dc)
            try {
                val res = block(transport)
                persistTransportAuth(transport, dc)
                return res
            } catch (rpc: RpcException) {
                val migrateDc = rpc.extractIntSuffix("PHONE_MIGRATE_")
                    ?: rpc.extractIntSuffix("NETWORK_MIGRATE_")
                    ?: rpc.extractIntSuffix("USER_MIGRATE_")
                if (migrateDc != null && migrateDc != dc) {
                    dc = migrateDc
                    val existing = sessionStore.load()
                    if (existing != null) {
                        sessionStore.save(existing.copy(dcId = dc, authKey = ByteArray(0), authKeyId = 0L))
                    }
                } else {
                    throw rpc
                }
            }
        }
        throw IllegalStateException("Exceeded Telegram DC migration attempts")
    }

    private fun persistTransportAuth(transport: MtProtoTransport, dcId: Int) {
        val (key, keyId, salt) = transport.currentAuth()
        if (key.size == 256) {
            val prev = sessionStore.load() ?: MtProtoSession(dcId = dcId)
            sessionStore.save(
                prev.copy(
                    dcId = dcId,
                    authKey = key,
                    authKeyId = keyId,
                    serverSalt = salt
                )
            )
        }
    }

    suspend fun sendCode(phoneNumber: String): Result<SentCodeInfo> = runCatching {
        val (apiId, apiHash) = TelegramConfig.requireCredentials()
        val cleanPhone = phoneNumber.trim()
        val dc = sessionStore.load()?.dcId ?: 2

        executeWithDcMigration(dc) { transport ->
            // auth.sendCode#a677244f phone_number:string api_id:int api_hash:string settings:codeSettings
            val payload = TlWriter()
                .writeInt(0xa677244f.toInt())
                .writeString(cleanPhone)
                .writeInt(apiId)
                .writeString(apiHash)
                .writeInt(0xad253d78.toInt()) // codeSettings#ad253d78
                .writeInt(0) // flags
                .toByteArray()

            val resp = transport.invokeRpc(payload)
            val reader = TlReader(resp)
            val ctor = reader.readInt()
            if (ctor != 0x5e002502) {
                throw IllegalStateException("Unexpected auth.sendCode response: 0x${ctor.toUInt().toString(16)}")
            }
            val flags = reader.readInt()
            val codeLength = skipSentCodeTypeAndReadLen(reader)
            val phoneCodeHash = reader.readString()
            if ((flags and 2) != 0 && reader.remaining >= 4) {
                reader.readInt() // next_type:auth.CodeType
            }
            val timeoutSeconds = if ((flags and 4) != 0 && reader.remaining >= 4) {
                reader.readInt().coerceIn(15, 300)
            } else {
                60
            }
            SentCodeInfo(
                phoneNumber = cleanPhone,
                phoneCodeHash = phoneCodeHash,
                codeLength = codeLength,
                timeoutSeconds = timeoutSeconds
            )
        }
    }

    private fun skipSentCodeTypeAndReadLen(reader: TlReader): Int {
        return when (reader.readInt()) {
            0x3dbb5986 -> reader.readInt()
            0xc000bba2.toInt() -> reader.readInt()
            0x5353e5a7 -> reader.readInt()
            0xa5491dea.toInt() -> {
                reader.readString()
                reader.readInt()
            }
            else -> 5
        }
    }

    suspend fun signIn(
        phoneNumber: String,
        phoneCodeHash: String,
        code: String
    ): Result<TelegramAuthResult> = runCatching {
        val dc = sessionStore.load()?.dcId ?: 2
        val transport = getOrCreateTransport(dc)
        try {
            // auth.signIn#8d52a951 flags:# phone_number:string phone_code_hash:string phone_code:flags.0?string
            val payload = TlWriter()
                .writeInt(0x8d52a951.toInt())
                .writeInt(1)
                .writeString(phoneNumber.trim())
                .writeString(phoneCodeHash)
                .writeString(code.trim())
                .toByteArray()

            val resp = transport.invokeRpc(payload)
            parseAuthAuthorization(resp, phoneNumber.trim(), dc)
        } catch (rpc: RpcException) {
            if (rpc.errorMessage == "SESSION_PASSWORD_NEEDED") {
                val hint = fetchTwoFactorHint(transport)
                TelegramAuthResult.TwoFactorRequired(hint)
            } else {
                throw rpc
            }
        }
    }

    private suspend fun fetchTwoFactorHint(transport: MtProtoTransport): String {
        return try {
            val resp = transport.invokeRpc(TlWriter().writeInt(0x548a30f5).toByteArray())
            val reader = TlReader(resp)
            val ctor = reader.readInt()
            if (ctor == 0x957b50fb.toInt()) {
                val flags = reader.readInt()
                if ((flags and 16) != 0) "Two-Step Password Enabled" else ""
            } else ""
        } catch (_: Throwable) {
            ""
        }
    }

    suspend fun checkTwoStepPassword(
        phoneNumber: String,
        password: String
    ): Result<TelegramAuthResult> = runCatching {
        val dc = sessionStore.load()?.dcId ?: 2
        val transport = getOrCreateTransport(dc)
        val pwdResp = transport.invokeRpc(TlWriter().writeInt(0x548a30f5).toByteArray())
        val reader = TlReader(pwdResp)
        val ctor = reader.readInt()
        if (ctor != 0x957b50fb.toInt()) {
            throw IllegalStateException("Unexpected account.password constructor")
        }
        val flags = reader.readInt()
        val algoCtor = reader.readInt()
        if (algoCtor != 0x3cc44666) {
            throw IllegalStateException("Unsupported SRP KDF algorithm: 0x${algoCtor.toUInt().toString(16)}")
        }
        val salt1 = reader.readBytes()
        val salt2 = reader.readBytes()
        val g = reader.readInt()
        val pBytes = reader.readBytes()
        val srpId = if ((flags and 4) != 0) reader.readLong() else 0L
        val srpB = if ((flags and 4) != 0) reader.readBytes() else ByteArray(0)

        val (aPub, m1) = MtProtoCrypto.computeSrpProof(
            password = password,
            salt1 = salt1,
            salt2 = salt2,
            g = g,
            pBytes = pBytes,
            srpBBytes = srpB
        )

        val checkPayload = TlWriter()
            .writeInt(0xd18b4d16.toInt())
            .writeInt(0xd27ff082.toInt())
            .writeLong(srpId)
            .writeBytes(aPub)
            .writeBytes(m1)
            .toByteArray()

        val authResp = transport.invokeRpc(checkPayload)
        parseAuthAuthorization(authResp, phoneNumber, dc)
    }

    private fun parseAuthAuthorization(resp: ByteArray, phone: String, dcId: Int): TelegramAuthResult.Authenticated {
        val reader = TlReader(resp)
        val ctor = reader.readInt()
        if (ctor == 0x2ea2c0d4) {
            throw IllegalStateException("This phone number is not registered on Telegram yet.")
        }
        if (ctor != 0xcd050916.toInt() && ctor != 0x33fb7bb8) {
            throw IllegalStateException("Unexpected auth response: 0x${ctor.toUInt().toString(16)}")
        }
        val flags = reader.readInt()
        if ((flags and 1) != 0) reader.readInt() // tmp_sessions
        val userCtor = reader.readInt()
        var userId = 0L
        var firstName = "Telegram"
        var lastName = "User"
        var username = ""
        var isPremium = false

        if (userCtor == 0x215c4438 || userCtor == 0xeb602f25.toInt()) {
            val uFlags = reader.readInt()
            if (userCtor == 0x215c4438) reader.readInt()
            userId = reader.readLong()
            if ((uFlags and 1) != 0) reader.readLong()
            if ((uFlags and 2) != 0) firstName = reader.readString()
            if ((uFlags and 4) != 0) lastName = reader.readString()
            if ((uFlags and 8) != 0) username = reader.readString()
            isPremium = (uFlags and 67108864) != 0
        }

        val current = sessionStore.load() ?: MtProtoSession(dcId = dcId)
        sessionStore.save(
            current.copy(
                dcId = dcId,
                userId = userId,
                phoneNumber = phone,
                isAuthorized = true
            )
        )

        return TelegramAuthResult.Authenticated(
            userId = userId,
            firstName = firstName,
            lastName = lastName,
            username = username,
            phoneNumber = phone,
            isPremium = isPremium,
            dcId = dcId
        )
    }

    suspend fun createPrivateStorageChannel(title: String, about: String): Result<RemoteChannelInfo> = runCatching {
        val session = requireAuthorizedSession()
        val transport = getOrCreateTransport(session.dcId)
        // channels.createChannel#91006707 flags:# broadcast:flags.0?true title:string about:string
        val payload = TlWriter()
            .writeInt(0x91006707.toInt())
            .writeInt(1)
            .writeString(title)
            .writeString(about)
            .toByteArray()

        val resp = transport.invokeRpc(payload)
        TlResponseParser.parseCreatedChannel(
            resp = resp,
            expectedTitle = title,
            dcId = session.dcId
        )
    }

    suspend fun verifyChannelAccess(channelId: Long, accessHash: Long): Result<RemoteChannelInfo> = runCatching {
        val session = requireAuthorizedSession()
        if (channelId <= 0L || accessHash == 0L) {
            throw IllegalArgumentException("Channel ID and access_hash are required for channel verification.")
        }
        val transport = getOrCreateTransport(session.dcId)
        // channels.getChannels#0a7f6bbb id:Vector<InputChannel>
        val payload = TlWriter()
            .writeInt(0x0a7f6bbb)
            .writeInt(TlWriter.TL_VECTOR)
            .writeInt(1)
            .writeInt(0xf35aec28.toInt()) // inputChannel#f35aec28
            .writeLong(channelId)
            .writeLong(accessHash)
            .toByteArray()

        val resp = transport.invokeRpc(payload)
        val channels = TlResponseParser.parseMessagesChats(resp, session.dcId)
        channels.firstOrNull { it.channelId == channelId }
            ?: throw IllegalStateException("Channel #$channelId is not accessible on this Telegram account.")
    }

    suspend fun fetchDialogs(limit: Int = 50): Result<List<RemoteChannelInfo>> = runCatching {
        val session = requireAuthorizedSession()
        val transport = getOrCreateTransport(session.dcId)
        // messages.getDialogs#a0f4cb4f flags:# exclude_pinned:flags.0?true folder_id:flags.1?int offset_date:int offset_id:int offset_peer:InputPeer limit:int hash:long
        val payload = TlWriter()
            .writeInt(0xa0f4cb4f.toInt())
            .writeInt(0) // flags
            .writeInt(0) // offset_date
            .writeInt(0) // offset_id
            .writeInt(0x7f3b18ea) // inputPeerEmpty#7f3b18ea
            .writeInt(limit.coerceIn(1, 100))
            .writeLong(0L) // hash
            .toByteArray()

        val resp = transport.invokeRpc(payload)
        TlResponseParser.parseDialogs(resp, session.dcId)
    }

    suspend fun fetchChannelMessages(
        channelId: Long,
        accessHash: Long,
        limit: Int = 50,
        offsetId: Int = 0
    ): Result<List<RemoteHistoryItem>> = runCatching {
        val session = requireAuthorizedSession()
        val transport = getOrCreateTransport(session.dcId)
        // messages.getHistory#4423e6c5 peer:InputPeer offset_id:int offset_date:int add_offset:int limit:int max_id:int min_id:int hash:long
        val payload = TlWriter()
            .writeInt(0x4423e6c5)
            .writeInt(0x27bcbbfc) // inputPeerChannel#27bcbbfc
            .writeLong(channelId)
            .writeLong(accessHash)
            .writeInt(offsetId)
            .writeInt(0) // offset_date
            .writeInt(0) // add_offset
            .writeInt(limit.coerceIn(1, 100))
            .writeInt(0) // max_id
            .writeInt(0) // min_id
            .writeLong(0L) // hash
            .toByteArray()

        val resp = transport.invokeRpc(payload)
        TlResponseParser.parseChannelMessages(resp, channelId, session.dcId).map { msg ->
            RemoteHistoryItem(
                messageId = msg.messageId,
                senderName = msg.senderName,
                textPreview = msg.text,
                hasMedia = msg.document != null,
                fileName = msg.document?.fileName,
                mimeType = msg.document?.mimeType,
                sizeBytes = msg.document?.sizeBytes ?: 0L,
                timestampMs = msg.timestampMs,
                documentId = msg.document?.documentId ?: 0L,
                documentAccessHash = msg.document?.accessHash ?: 0L,
                fileReferenceHex = msg.document?.fileReferenceHex.orEmpty(),
                dcId = msg.document?.dcId ?: session.dcId
            )
        }
    }

    suspend fun refreshDocumentMetadata(
        channelId: Long,
        accessHash: Long,
        messageId: Int
    ): Result<UploadedRemoteMessage> = runCatching {
        val session = requireAuthorizedSession()
        if (channelId <= 0L || accessHash == 0L || messageId <= 0) {
            throw IllegalArgumentException("Valid channel and message IDs are required to refresh file_reference.")
        }
        val transport = getOrCreateTransport(session.dcId)
        // channels.getMessages#ad8c9a23 channel:InputChannel id:Vector<InputMessage>
        val payload = TlWriter()
            .writeInt(0xad8c9a23.toInt())
            .writeInt(0xf35aec28.toInt()) // inputChannel#f35aec28
            .writeLong(channelId)
            .writeLong(accessHash)
            .writeInt(TlWriter.TL_VECTOR)
            .writeInt(1)
            .writeInt(0xa676a322.toInt()) // inputMessageID#a676a322
            .writeInt(messageId)
            .toByteArray()

        val resp = transport.invokeRpc(payload)
        val msgs = TlResponseParser.parseChannelMessages(resp, channelId, session.dcId)
        val target = msgs.firstOrNull { it.messageId == messageId.toLong() }
            ?: throw IllegalStateException("Message #$messageId not found in channel #$channelId.")
        val doc = target.document
            ?: throw IllegalStateException("Message #$messageId no longer contains a document attachment.")
        UploadedRemoteMessage(
            channelId = channelId,
            messageId = target.messageId,
            documentId = doc.documentId,
            accessHash = doc.accessHash,
            fileReferenceHex = doc.fileReferenceHex,
            dcId = doc.dcId
        )
    }

    suspend fun uploadFileToChannel(
        channelId: Long,
        accessHash: Long,
        fileName: String,
        mimeType: String,
        totalSize: Long,
        caption: String = "[MyBlackHole] $fileName",
        openStream: () -> InputStream?,
        onProgress: suspend (Long) -> Unit
    ): Result<UploadedRemoteMessage> = runCatching {
        val session = requireAuthorizedSession()
        if (channelId <= 0L || accessHash == 0L) {
            throw IllegalStateException("Target Telegram storage channel is missing channelId or accessHash.")
        }
        if (totalSize <= 0L) {
            throw IllegalStateException("Cannot upload empty 0-byte file \"$fileName\" to Telegram.")
        }
        val transport = getOrCreateTransport(session.dcId)
        val fileId = random.nextLong()
        val partSize = 512 * 1024
        val isBigFile = totalSize > 10L * 1024L * 1024L
        val totalParts = ((totalSize + partSize - 1) / partSize).toInt().coerceAtLeast(1)

        withContext(Dispatchers.IO) {
            val stream = openStream() ?: throw IllegalStateException("Cannot open source file stream")
            stream.use { input ->
                val buffer = ByteArray(partSize)
                var partIndex = 0
                var uploaded = 0L
                while (true) {
                    val read = readFullChunk(input, buffer)
                    if (read <= 0) break
                    val chunk = if (read == buffer.size) buffer else buffer.copyOf(read)

                    val partPayload = if (isBigFile) {
                        TlWriter()
                            .writeInt(0xde7b673d.toInt())
                            .writeLong(fileId)
                            .writeInt(partIndex)
                            .writeInt(totalParts)
                            .writeBytes(chunk)
                            .toByteArray()
                    } else {
                        TlWriter()
                            .writeInt(0xb304a621.toInt())
                            .writeLong(fileId)
                            .writeInt(partIndex)
                            .writeBytes(chunk)
                            .toByteArray()
                    }

                    invokePartWithRetry(transport, partPayload)
                    uploaded += read
                    partIndex++
                    onProgress(min(uploaded, totalSize))
                }
            }
        }

        val randomMsgId = random.nextLong()
        val sendMediaPayload = TlWriter()
            .writeInt(0x7852834e) // messages.sendMedia#7852834e
            .writeInt(0)
            .writeInt(0x27bcbbfc) // inputPeerChannel#27bcbbfc
            .writeLong(channelId)
            .writeLong(accessHash)
            .writeInt(0x5b38c6c1) // inputMediaUploadedDocument#5b38c6c1
            .writeInt(0)
            .apply {
                if (isBigFile) {
                    writeInt(0xfa4f0bb5.toInt())
                    writeLong(fileId)
                    writeInt(totalParts)
                    writeString(fileName)
                } else {
                    writeInt(0xf52ff27f.toInt())
                    writeLong(fileId)
                    writeInt(totalParts)
                    writeString(fileName)
                    writeString("")
                }
            }
            .writeString(mimeType)
            .writeInt(TlWriter.TL_VECTOR)
            .writeInt(1)
            .writeInt(0x15590068) // documentAttributeFilename#15590068
            .writeString(fileName)
            .writeString(caption)
            .writeLong(randomMsgId)
            .toByteArray()

        val sendResp = transport.invokeRpc(sendMediaPayload)
        TlResponseParser.parseSentMediaResult(
            resp = sendResp,
            channelId = channelId,
            expectedRandomId = randomMsgId,
            fallbackDcId = session.dcId
        )
    }

    private suspend fun invokePartWithRetry(transport: MtProtoTransport, payload: ByteArray) {
        var lastError: IOException? = null
        repeat(3) { attempt ->
            try {
                val resp = transport.invokeRpc(payload)
                if (resp.size >= 4) {
                    val ctor = TlReader(resp).readInt()
                    if (ctor == TlWriter.TL_BOOL_FALSE) {
                        throw IOException("Telegram rejected uploaded file part")
                    }
                }
                return
            } catch (rpc: RpcException) {
                throw rpc
            } catch (io: IOException) {
                lastError = io
                if (attempt >= 2) throw io
            }
        }
        throw (lastError ?: IOException("Failed to upload file part"))
    }

    suspend fun downloadFileFromChannel(
        dcId: Int,
        documentId: Long,
        accessHash: Long,
        fileReferenceHex: String,
        totalSize: Long,
        destinationFile: File,
        channelId: Long = 0L,
        channelAccessHash: Long = 0L,
        messageId: Long = 0L,
        expectedSha256: String? = null,
        onRefreshedMetadata: (suspend (UploadedRemoteMessage) -> Unit)? = null,
        onProgress: suspend (Long) -> Unit
    ): Result<File> = runCatching {
        val session = requireAuthorizedSession()
        if (documentId == 0L || accessHash == 0L) {
            throw IllegalStateException("Missing remote Telegram document ID or access hash for this file.")
        }

        var currentDcId = dcId.takeIf { it in 1..5 } ?: session.dcId
        var currentDocId = documentId
        var currentAccessHash = accessHash
        var currentFileRef = decodeHexBytes(fileReferenceHex)
        if (currentFileRef.isEmpty()) {
            if (channelId > 0L && channelAccessHash != 0L && messageId > 0L) {
                val refreshed = refreshDocumentMetadata(channelId, channelAccessHash, messageId.toInt()).getOrThrow()
                currentDocId = refreshed.documentId
                currentAccessHash = refreshed.accessHash
                currentFileRef = decodeHexBytes(refreshed.fileReferenceHex)
                currentDcId = refreshed.dcId
                onRefreshedMetadata?.invoke(refreshed)
            } else {
                throw IllegalStateException("Missing Telegram file_reference for this document. Refresh channel metadata first.")
            }
        }

        val chunkLimit = 512 * 1024
        val parentDir = destinationFile.parentFile ?: throw IllegalStateException("Invalid download path")
        parentDir.mkdirs()
        val tempFile = File(parentDir, "${destinationFile.name}.tmp")
        if (tempFile.exists()) tempFile.delete()

        var refreshedFileRefOnce = false
        val digest = MessageDigest.getInstance("SHA-256")

        try {
            withContext(Dispatchers.IO) {
                tempFile.outputStream().use { out ->
                    var offset = 0L
                    while (totalSize <= 0L || offset < totalSize) {
                        val transport = getOrCreateTransport(currentDcId)
                        val payload = TlWriter()
                            .writeInt(0xbe5335be.toInt()) // upload.getFile#be5335be
                            .writeInt(0)
                            .writeInt(0xbad07584.toInt()) // inputDocumentFileLocation#bad07584
                            .writeLong(currentDocId)
                            .writeLong(currentAccessHash)
                            .writeBytes(currentFileRef)
                            .writeString("")
                            .writeLong(offset)
                            .writeInt(chunkLimit)
                            .toByteArray()

                        val resp = try {
                            transport.invokeRpc(payload)
                        } catch (rpc: RpcException) {
                            val migrateDc = rpc.extractIntSuffix("FILE_MIGRATE_")
                            if (migrateDc != null && migrateDc != currentDcId) {
                                currentDcId = migrateDc
                                continue
                            }
                            if (
                                rpc.errorMessage.startsWith("FILE_REFERENCE_") &&
                                !refreshedFileRefOnce &&
                                channelId > 0L &&
                                channelAccessHash != 0L &&
                                messageId > 0L
                            ) {
                                refreshedFileRefOnce = true
                                val refreshed = refreshDocumentMetadata(
                                    channelId,
                                    channelAccessHash,
                                    messageId.toInt()
                                ).getOrThrow()
                                currentDocId = refreshed.documentId
                                currentAccessHash = refreshed.accessHash
                                currentFileRef = decodeHexBytes(refreshed.fileReferenceHex)
                                currentDcId = refreshed.dcId
                                onRefreshedMetadata?.invoke(refreshed)
                                continue
                            }
                            throw rpc
                        }

                        val reader = TlReader(resp)
                        val ctor = reader.readInt()
                        if (ctor != 0x096a18d5) {
                            throw IllegalStateException("Unexpected upload.getFile response: 0x${ctor.toUInt().toString(16)}")
                        }
                        reader.readInt() // storage.fileType
                        reader.readInt() // mtime
                        val bytes = reader.readBytes()
                        if (bytes.isEmpty()) break
                        out.write(bytes)
                        digest.update(bytes)
                        offset += bytes.size
                        onProgress(if (totalSize > 0L) min(offset, totalSize) else offset)
                        if (bytes.size < chunkLimit) break
                    }
                    out.flush()
                }
            }

            if (totalSize > 0L && tempFile.length() != totalSize) {
                throw IOException("Downloaded size mismatch: expected $totalSize bytes, got ${tempFile.length()} bytes")
            }

            if (!expectedSha256.isNullOrBlank()) {
                val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actualSha.equals(expectedSha256.trim(), ignoreCase = true)) {
                    throw SecurityException("Downloaded file integrity check failed (SHA-256 mismatch).")
                }
            }

            if (destinationFile.exists()) destinationFile.delete()
            if (!tempFile.renameTo(destinationFile)) {
                tempFile.copyTo(destinationFile, overwrite = true)
                tempFile.delete()
            }
            destinationFile
        } catch (t: Throwable) {
            tempFile.delete()
            throw t
        }
    }

    suspend fun deleteRemoteMessages(
        channelId: Long,
        accessHash: Long,
        messageIds: List<Int>
    ): Result<Unit> = runCatching {
        val session = requireAuthorizedSession()
        if (channelId <= 0L || accessHash == 0L || messageIds.isEmpty()) {
            throw IllegalArgumentException("Valid channel and message IDs are required for remote deletion.")
        }
        val transport = getOrCreateTransport(session.dcId)
        // channels.deleteMessages#84c1fd4e channel:InputChannel id:Vector<int>
        val payload = TlWriter()
            .writeInt(0x84c1fd4e.toInt())
            .writeInt(0xf35aec28.toInt())
            .writeLong(channelId)
            .writeLong(accessHash)
            .writeInt(TlWriter.TL_VECTOR)
            .writeInt(messageIds.size)
            .apply { messageIds.forEach { writeInt(it) } }
            .toByteArray()
        val resp = transport.invokeRpc(payload)
        if (resp.size >= 4) {
            val ctor = TlReader(resp).readInt()
            if (ctor != 0x84d19185.toInt()) {
                throw IllegalStateException("Unexpected channels.deleteMessages response: 0x${ctor.toUInt().toString(16)}")
            }
        }
    }

    suspend fun logout(): Result<Unit> = runCatching {
        val session = sessionStore.load()
        if (session != null && session.hasAuthKey) {
            try {
                val transport = getOrCreateTransport(session.dcId)
                transport.invokeRpc(TlWriter().writeInt(0x3e72ba19).toByteArray())
                transport.close()
            } catch (_: Throwable) {
            }
        }
        transports.values.forEach { it.close() }
        transports.clear()
        sessionStore.clear()
    }

    private fun requireAuthorizedSession(): MtProtoSession {
        val session = sessionStore.load()
            ?: throw IllegalStateException("Telegram session not found. Connect your Telegram account first.")
        if (!session.isAuthorized) {
            throw IllegalStateException("Telegram session is not authorized.")
        }
        return session
    }

    private fun decodeHexBytes(hex: String): ByteArray {
        val clean = hex.trim()
        if (clean.length % 2 != 0 || clean.isEmpty()) return ByteArray(0)
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    private fun readFullChunk(input: InputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val r = input.read(buffer, total, buffer.size - total)
            if (r == -1) break
            total += r
        }
        return total
    }
}
