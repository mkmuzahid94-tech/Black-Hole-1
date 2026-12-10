package com.example.telegram

import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class RpcException(
    val errorCode: Int,
    val errorMessage: String
) : IOException("Telegram RPC $errorCode: $errorMessage") {
    fun extractIntSuffix(prefix: String): Int? =
        if (errorMessage.startsWith(prefix)) errorMessage.removePrefix(prefix).toIntOrNull() else null
}

/**
 * Low-level MTProto 2.0 TCP Abridged transport implementing:
 * - Diffie-Hellman 2048-bit authorization key negotiation
 * - Encrypted MTProto 2.0 framing with SHA-256 msg_key and AES-256-IGE
 * - Layer 185 initConnection envelope
 * - msg_container, gzip_packed, bad_server_salt retry, and rpc_result parsing
 */
class MtProtoTransport(
    val dcId: Int,
    private val apiId: Int
) {
    private var socket: Socket? = null
    private var inputStream: InputStream? = null
    private var outputStream: OutputStream? = null

    private var authKey: ByteArray = ByteArray(0)
    private var authKeyId: Long = 0L
    private var serverSalt: Long = 0L
    private var sessionId: Long = ByteBuffer.wrap(MtProtoCrypto.randomBytes(8)).order(ByteOrder.LITTLE_ENDIAN).long
    private var initConnectionSent = false

    private val seqNoCounter = AtomicInteger(0)
    private val lastMsgId = AtomicLong(0L)
    private val rpcMutex = Mutex()

    fun loadAuth(authKey: ByteArray, authKeyId: Long, serverSalt: Long) {
        this.authKey = authKey
        this.authKeyId = authKeyId
        this.serverSalt = serverSalt
        this.initConnectionSent = false
    }

    fun currentAuth(): Triple<ByteArray, Long, Long> = Triple(authKey, authKeyId, serverSalt)

    val isConnected: Boolean get() = socket?.isConnected == true && socket?.isClosed == false

    suspend fun ensureConnected(): Unit = withContext(Dispatchers.IO) {
        if (isConnected && authKey.size == 256) return@withContext
        connectSocket()
        if (authKey.size != 256) {
            performDhHandshake()
        }
    }

    private fun connectSocket() {
        closeSocketOnly()
        val (host, port) = TelegramConfig.dcAddresses[dcId]
            ?: TelegramConfig.dcAddresses[2]!!
        val sock = Socket()
        sock.soTimeout = 25_000
        sock.connect(InetSocketAddress(host, port), 15_000)
        val out = sock.getOutputStream()
        // MTProto Abridged transport marker
        out.write(0xef)
        out.flush()
        socket = sock
        inputStream = sock.getInputStream()
        outputStream = out
        initConnectionSent = false
    }

    private fun closeSocketOnly() {
        try { socket?.close() } catch (_: Throwable) {}
        socket = null
        inputStream = null
        outputStream = null
    }

    fun close() {
        closeSocketOnly()
    }

    private fun nextMsgId(): Long {
        val nowMs = System.currentTimeMillis()
        var candidate = ((nowMs / 1000L) shl 32) or (((nowMs % 1000L) shl 22) and 0xFFFFFFFCL)
        candidate = candidate and -4L // divisible by 4 (client request)
        while (true) {
            val prev = lastMsgId.get()
            val next = if (candidate <= prev) prev + 4L else candidate
            if (lastMsgId.compareAndSet(prev, next)) return next
        }
    }

    private fun nextSeqNo(contentRelated: Boolean): Int {
        val cur = seqNoCounter.get()
        return if (contentRelated) {
            seqNoCounter.addAndGet(2) - 1
        } else {
            cur
        }
    }

    private fun writeAbridgedPacket(payload: ByteArray) {
        val out = outputStream ?: throw IOException("Socket not connected")
        val words = payload.size / 4
        if (words < 127) {
            out.write(words)
        } else {
            out.write(127)
            out.write(words and 0xFF)
            out.write((words ushr 8) and 0xFF)
            out.write((words ushr 16) and 0xFF)
        }
        out.write(payload)
        out.flush()
    }

    private fun readAbridgedPacket(): ByteArray {
        val inp = inputStream ?: throw IOException("Socket not connected")
        val dis = DataInputStream(inp)
        val first = dis.readUnsignedByte()
        val words = if (first < 127) {
            first
        } else {
            val b1 = dis.readUnsignedByte()
            val b2 = dis.readUnsignedByte()
            val b3 = dis.readUnsignedByte()
            b1 or (b2 shl 8) or (b3 shl 16)
        }
        if (words <= 0 || words > 8_000_000) {
            throw IOException("Invalid MTProto packet word length: $words")
        }
        val buf = ByteArray(words * 4)
        dis.readFully(buf)
        return buf
    }

    private fun sendUnencrypted(body: ByteArray): ByteArray {
        val msgId = nextMsgId()
        val packet = TlWriter(20 + body.size)
            .writeLong(0L)
            .writeLong(msgId)
            .writeInt(body.size)
            .writeRawBytes(body)
            .toByteArray()
        writeAbridgedPacket(packet)

        val resp = readAbridgedPacket()
        if (resp.size == 4) {
            val code = ByteBuffer.wrap(resp).order(ByteOrder.LITTLE_ENDIAN).int
            throw IOException("Telegram transport error code: $code")
        }
        val reader = TlReader(resp)
        reader.readLong() // auth_key_id == 0
        reader.readLong() // msg_id
        val len = reader.readInt()
        return reader.readRawBytes(len)
    }

    private fun performDhHandshake() {
        val nonce = MtProtoCrypto.randomBytes(16)
        // 1. req_pq_multi#be7e8ef1 nonce:int128
        val reqPq = TlWriter()
            .writeInt(0xbe7e8ef1.toInt())
            .writeRawBytes(nonce)
            .toByteArray()
        val resPqBytes = sendUnencrypted(reqPq)
        val resPq = TlReader(resPqBytes)
        val resPqCtor = resPq.readInt()
        if (resPqCtor != 0x05162463) {
            throw IOException("Unexpected resPQ constructor: 0x${resPqCtor.toUInt().toString(16)}")
        }
        resPq.readInt128() // nonce
        val serverNonce = resPq.readInt128()
        val pqBytes = resPq.readBytes()
        val pq = BigInteger(1, pqBytes).toLong()
        val (pVal, qVal) = MtProtoCrypto.factorizePq(pq)
        val pBytes = BigInteger.valueOf(pVal).toByteArray().let { if (it[0] == 0.toByte() && it.size > 1) it.copyOfRange(1, it.size) else it }
        val qBytes = BigInteger.valueOf(qVal).toByteArray().let { if (it[0] == 0.toByte() && it.size > 1) it.copyOfRange(1, it.size) else it }

        val vecCtor = resPq.readInt()
        if (vecCtor != TlWriter.TL_VECTOR) throw IOException("Expected vector of fingerprints")
        val fpCount = resPq.readInt()
        val fingerprints = LongArray(fpCount) { resPq.readLong() }

        val matchedKey = MtProtoCrypto.OFFICIAL_RSA_KEYS.firstOrNull { key ->
            fingerprints.contains(key.fingerprint)
        } ?: MtProtoCrypto.OFFICIAL_RSA_KEYS.first()

        // 2. p_q_inner_data_dc#a9f55f95
        val newNonce = MtProtoCrypto.randomBytes(32)
        val innerData = TlWriter()
            .writeInt(0xa9f55f95.toInt())
            .writeBytes(pqBytes)
            .writeBytes(pBytes)
            .writeBytes(qBytes)
            .writeRawBytes(nonce)
            .writeRawBytes(serverNonce)
            .writeRawBytes(newNonce)
            .writeInt(dcId)
            .toByteArray()

        val innerWithHash = MtProtoCrypto.sha1(innerData) + innerData
        val encryptedInner = MtProtoCrypto.rsaEncryptRaw(innerWithHash, matchedKey)

        // req_DH_params#d712e4be
        val reqDh = TlWriter()
            .writeInt(0xd712e4be.toInt())
            .writeRawBytes(nonce)
            .writeRawBytes(serverNonce)
            .writeBytes(pBytes)
            .writeBytes(qBytes)
            .writeLong(matchedKey.fingerprint)
            .writeBytes(encryptedInner)
            .toByteArray()

        val serverDhBytes = sendUnencrypted(reqDh)
        val serverDh = TlReader(serverDhBytes)
        val dhCtor = serverDh.readInt()
        if (dhCtor != 0xd0e8075c.toInt()) {
            throw IOException("server_DH_params failed: 0x${dhCtor.toUInt().toString(16)}")
        }
        serverDh.readInt128() // nonce
        serverDh.readInt128() // server_nonce
        val encryptedAnswer = serverDh.readBytes()

        // Derive temp_aes_key + temp_aes_iv
        val ns = MtProtoCrypto.sha1(newNonce + serverNonce)
        val sn = MtProtoCrypto.sha1(serverNonce + newNonce)
        val nn = MtProtoCrypto.sha1(newNonce + newNonce)
        val tmpAesKey = ns + sn.copyOfRange(0, 12)
        val tmpAesIv = sn.copyOfRange(12, 20) + nn + newNonce.copyOfRange(0, 4)

        val decryptedAnswer = MtProtoCrypto.aesIgeDecrypt(encryptedAnswer, tmpAesKey, tmpAesIv)
        val answerReader = TlReader(decryptedAnswer.copyOfRange(20, decryptedAnswer.size))
        val innerDhCtor = answerReader.readInt()
        if (innerDhCtor != 0xb5890dba.toInt()) {
            throw IOException("Unexpected server_DH_inner_data: 0x${innerDhCtor.toUInt().toString(16)}")
        }
        answerReader.readInt128() // nonce
        answerReader.readInt128() // server_nonce
        val g = answerReader.readInt()
        val dhPrimeBytes = answerReader.readBytes()
        val gABytes = answerReader.readBytes()
        answerReader.readInt() // server_time

        val dhPrime = BigInteger(1, dhPrimeBytes)
        val gA = BigInteger(1, gABytes)
        val b = BigInteger(1, MtProtoCrypto.randomBytes(256))
        val gB = BigInteger.valueOf(g.toLong()).modPow(b, dhPrime)
        val gBBytes = MtProtoCrypto.toFixed256(gB)

        // 3. client_DH_inner_data#6643b654
        val clientDhInner = TlWriter()
            .writeInt(0x6643b654)
            .writeRawBytes(nonce)
            .writeRawBytes(serverNonce)
            .writeLong(0L) // retry_id
            .writeBytes(gBBytes)
            .toByteArray()

        val clientDhHash = MtProtoCrypto.sha1(clientDhInner) + clientDhInner
        val paddingLen = (16 - (clientDhHash.size % 16)) % 16
        val clientDhPadded = clientDhHash + MtProtoCrypto.randomBytes(paddingLen)
        val encClientDh = MtProtoCrypto.aesIgeEncrypt(clientDhPadded, tmpAesKey, tmpAesIv)

        // set_client_DH_params#f5045f1f
        val setClientDh = TlWriter()
            .writeInt(0xf5045f1f.toInt())
            .writeRawBytes(nonce)
            .writeRawBytes(serverNonce)
            .writeBytes(encClientDh)
            .toByteArray()

        val dhGenResp = sendUnencrypted(setClientDh)
        val dhGenReader = TlReader(dhGenResp)
        val dhGenCtor = dhGenReader.readInt()
        if (dhGenCtor != 0x3bcbf734) {
            throw IOException("DH key exchange rejected by server: 0x${dhGenCtor.toUInt().toString(16)}")
        }

        val sharedKey = MtProtoCrypto.toFixed256(gA.modPow(b, dhPrime))
        val keySha1 = MtProtoCrypto.sha1(sharedKey)
        val newAuthKeyId = ByteBuffer.wrap(keySha1, 12, 8).order(ByteOrder.LITTLE_ENDIAN).long
        val newServerSalt = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).apply {
            for (i in 0 until 8) {
                put((newNonce[i].toInt() xor serverNonce[i].toInt()).toByte())
            }
        }.getLong(0)

        authKey = sharedKey
        authKeyId = newAuthKeyId
        serverSalt = newServerSalt
        initConnectionSent = false
    }

    suspend fun invokeRpc(methodPayload: ByteArray): ByteArray = rpcMutex.withLock {
        withContext(Dispatchers.IO) {
            var lastIo: IOException? = null
            for (reconnectAttempt in 0..1) {
                try {
                    ensureConnected()
                    val wrappedPayload = if (!initConnectionSent) {
                        initConnectionSent = true
                        wrapWithInitConnection(methodPayload)
                    } else {
                        methodPayload
                    }
                    return@withContext sendEncryptedAndAwaitResult(wrappedPayload, attempt = 0)
                } catch (rpc: RpcException) {
                    throw rpc
                } catch (io: IOException) {
                    lastIo = io
                    closeSocketOnly()
                    if (reconnectAttempt >= 1) break
                }
            }
            throw (lastIo ?: IOException("MTProto transport failure"))
        }
    }

    private fun wrapWithInitConnection(query: ByteArray): ByteArray {
        val deviceModel = Build.MODEL.ifBlank { "Android" }
        val systemVersion = "Android ${Build.VERSION.RELEASE}"
        // invokeWithLayer#da9b0d0d (Layer 185) + initConnection#c1cd5ea9
        return TlWriter()
            .writeInt(0xda9b0d0d.toInt())
            .writeInt(185)
            .writeInt(0xc1cd5ea9.toInt())
            .writeInt(0) // flags
            .writeInt(apiId)
            .writeString(deviceModel)
            .writeString(systemVersion)
            .writeString("1.0.0")
            .writeString("en")
            .writeString("android")
            .writeString("en")
            .writeRawBytes(query)
            .toByteArray()
    }

    private fun sendEncryptedAndAwaitResult(payload: ByteArray, attempt: Int): ByteArray {
        val msgId = nextMsgId()
        val seqNo = nextSeqNo(contentRelated = true)
        sendEncryptedPacket(msgId, seqNo, payload)

        while (true) {
            val rawPacket = readAbridgedPacket()
            if (rawPacket.size == 4) {
                val code = ByteBuffer.wrap(rawPacket).order(ByteOrder.LITTLE_ENDIAN).int
                if (code == -404 && attempt < 1) {
                    authKey = ByteArray(0)
                    connectSocket()
                    performDhHandshake()
                    return sendEncryptedAndAwaitResult(payload, attempt + 1)
                }
                throw IOException("Telegram transport error: $code")
            }

            val decrypted = decryptIncomingPacket(rawPacket)
            val result = processIncomingMessage(decrypted.first, decrypted.second, msgId, payload, attempt)
            if (result != null) return result
        }
    }

    private fun sendEncryptedPacket(msgId: Long, seqNo: Int, body: ByteArray) {
        val inner = TlWriter(32 + body.size)
            .writeLong(serverSalt)
            .writeLong(sessionId)
            .writeLong(msgId)
            .writeInt(seqNo)
            .writeInt(body.size)
            .writeRawBytes(body)
            .toByteArray()

        val mod = inner.size % 16
        val minPadding = 12
        var padLen = (16 - mod) % 16
        if (padLen < minPadding) padLen += 16
        val padded = inner + MtProtoCrypto.randomBytes(padLen)

        val msgKey = MtProtoCrypto.computeMsgKey(authKey, padded, isClientToServer = true)
        val (aesKey, aesIv) = MtProtoCrypto.deriveAesKeyIv(authKey, msgKey, isClientToServer = true)
        val encrypted = MtProtoCrypto.aesIgeEncrypt(padded, aesKey, aesIv)

        val packet = TlWriter(24 + encrypted.size)
            .writeLong(authKeyId)
            .writeRawBytes(msgKey)
            .writeRawBytes(encrypted)
            .toByteArray()
        writeAbridgedPacket(packet)
    }

    private fun decryptIncomingPacket(raw: ByteArray): Pair<Long, ByteArray> {
        if (raw.size < 40 || (raw.size - 24) % 16 != 0) {
            throw IOException("Malformed MTProto encrypted packet size: ${raw.size}")
        }
        val reader = TlReader(raw)
        val packetAuthId = reader.readLong()
        if (packetAuthId != authKeyId) throw IOException("Mismatched auth_key_id")
        val msgKey = reader.readInt128()
        val encrypted = reader.readRawBytes(reader.remaining)
        val (aesKey, aesIv) = MtProtoCrypto.deriveAesKeyIv(authKey, msgKey, isClientToServer = false)
        val padded = MtProtoCrypto.aesIgeDecrypt(encrypted, aesKey, aesIv)

        // Verify MTProto 2.0 incoming msg_key before accepting payload
        val expectedMsgKey = MtProtoCrypto.computeMsgKey(authKey, padded, isClientToServer = false)
        if (!MessageDigest.isEqual(msgKey, expectedMsgKey)) {
            throw IOException("MTProto packet authentication failed: invalid msg_key")
        }

        val innerReader = TlReader(padded)
        innerReader.readLong() // server_salt
        val incomingSessionId = innerReader.readLong()
        if (incomingSessionId != sessionId) {
            throw IOException("Mismatched MTProto session_id")
        }
        val msgId = innerReader.readLong()
        innerReader.readInt() // seq_no
        val len = innerReader.readInt()
        if (len < 4 || len > innerReader.remaining) {
            throw IOException("Invalid MTProto inner message length: $len")
        }
        val padLen = padded.size - (32 + len)
        if (padLen < 12 || padLen > 1024) {
            throw IOException("Invalid MTProto padding length: $padLen")
        }
        val body = innerReader.readRawBytes(len)
        return msgId to TlReader.unpackIfGzip(body)
    }

    private fun processIncomingMessage(
        incomingMsgId: Long,
        body: ByteArray,
        targetMsgId: Long,
        originalPayload: ByteArray,
        attempt: Int
    ): ByteArray? {
        val reader = TlReader(body)
        val ctor = reader.readInt()
        when (ctor) {
            0xf35c6d01.toInt() -> { // rpc_result
                val reqMsgId = reader.readLong()
                val innerBytes = TlReader.unpackIfGzip(reader.readRawBytes(reader.remaining))
                sendAck(incomingMsgId)
                if (reqMsgId == targetMsgId) {
                    val innerReader = TlReader(innerBytes)
                    val innerCtor = innerReader.readInt()
                    if (innerCtor == 0x2144ca19) { // rpc_error
                        val code = innerReader.readInt()
                        val msg = innerReader.readString()
                        throw RpcException(code, msg)
                    }
                    return innerBytes
                }
                return null
            }

            0x73f1f8dc -> { // msg_container
                val count = reader.readInt()
                repeat(count) {
                    val subMsgId = reader.readLong()
                    reader.readInt() // seqno
                    val subBytesLen = reader.readInt()
                    val subBody = TlReader.unpackIfGzip(reader.readRawBytes(subBytesLen))
                    val found = processIncomingMessage(subMsgId, subBody, targetMsgId, originalPayload, attempt)
                    if (found != null) return found
                }
                return null
            }

            0xedab447b.toInt() -> { // bad_server_salt
                val badMsgId = reader.readLong()
                reader.readInt() // bad_msg_seqno
                reader.readInt() // error_code
                val newSalt = reader.readLong()
                serverSalt = newSalt
                if (badMsgId == targetMsgId && attempt < 2) {
                    return sendEncryptedAndAwaitResult(originalPayload, attempt + 1)
                }
                return null
            }

            0xa7eff811.toInt() -> { // bad_msg_notification
                reader.readLong()
                reader.readInt()
                val errCode = reader.readInt()
                if (attempt < 2) {
                    return sendEncryptedAndAwaitResult(originalPayload, attempt + 1)
                }
                throw IOException("MTProto bad_msg_notification error $errCode")
            }

            0x9ec20908.toInt() -> { // new_session_created
                reader.readLong() // first_msg_id
                reader.readLong() // unique_id
                serverSalt = reader.readLong()
                sendAck(incomingMsgId)
                return null
            }

            else -> {
                // pong, msgs_ack, updates, etc.
                return null
            }
        }
    }

    private fun sendAck(msgId: Long) {
        val ack = TlWriter()
            .writeInt(0x62d6b459) // msgs_ack
            .writeInt(TlWriter.TL_VECTOR)
            .writeInt(1)
            .writeLong(msgId)
            .toByteArray()
        try {
            sendEncryptedPacket(nextMsgId(), nextSeqNo(contentRelated = false), ack)
        } catch (_: Throwable) {
        }
    }
}
