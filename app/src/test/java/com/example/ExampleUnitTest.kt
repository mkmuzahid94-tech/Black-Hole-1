package com.example

import com.example.telegram.MtProtoCrypto
import com.example.telegram.TlReader
import com.example.telegram.TlWriter
import com.example.util.FileCategoryUtils
import org.junit.Assert.*
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `pollard rho factorizes semiprime pq accurately`() {
        val pExpected = 179424673L
        val qExpected = 198491317L
        val pq = pExpected * qExpected
        val (p, q) = MtProtoCrypto.factorizePq(pq)
        assertEquals(pExpected, p)
        assertEquals(qExpected, q)
    }

    @Test
    fun `aes ige encrypt decrypt round trip`() {
        val key = ByteArray(32) { (it * 7 + 3).toByte() }
        val iv = ByteArray(32) { (it * 11 + 5).toByte() }
        val plain = "Hello Telegram MTProto 2.0 AES-IGE Block!".padEnd(48, ' ').toByteArray()

        val cipher = MtProtoCrypto.aesIgeEncrypt(plain, key, iv)
        val decrypted = MtProtoCrypto.aesIgeDecrypt(cipher, key, iv)
        assertArrayEquals(plain, decrypted)
    }

    @Test
    fun `tl buffer round trip string bytes int long`() {
        val bytes = TlWriter()
            .writeInt(0x12345678)
            .writeLong(0x0FEDCBA987654321L)
            .writeString("My Black Hole")
            .writeBool(true)
            .toByteArray()

        val reader = TlReader(bytes)
        assertEquals(0x12345678, reader.readInt())
        assertEquals(0x0FEDCBA987654321L, reader.readLong())
        assertEquals("My Black Hole", reader.readString())
        assertTrue(reader.readBool())
    }

    @Test
    fun `file category classifier maps extensions accurately`() {
        assertEquals("IMAGES", FileCategoryUtils.classifyMime("image/png", "photo.png"))
        assertEquals("VIDEOS", FileCategoryUtils.classifyMime("video/mp4", "clip.mp4"))
        assertEquals("AUDIO", FileCategoryUtils.classifyMime("audio/mpeg", "track.mp3"))
        assertEquals("DOCUMENTS", FileCategoryUtils.classifyMime("application/pdf", "report.pdf"))
        assertEquals("ARCHIVES", FileCategoryUtils.classifyMime("application/zip", "backup.zip"))
        assertEquals("APPLICATIONS", FileCategoryUtils.classifyMime("application/octet-stream", "app.apk"))
    }

    @Test
    fun `share backend url normalization handles empty and valid https values cleanly`() {
        assertNull(com.example.telegram.TelegramConfig.normalizeShareBackendUrl(null))
        assertNull(com.example.telegram.TelegramConfig.normalizeShareBackendUrl(""))
        assertNull(com.example.telegram.TelegramConfig.normalizeShareBackendUrl("   "))
        assertNull(com.example.telegram.TelegramConfig.normalizeShareBackendUrl("NOT_CONFIGURED"))
        assertNull(com.example.telegram.TelegramConfig.normalizeShareBackendUrl("http://insecure.example.com"))
        assertNull(com.example.telegram.TelegramConfig.normalizeShareBackendUrl("https://"))
        assertEquals(
            "https://share.myblackhole.example",
            com.example.telegram.TelegramConfig.normalizeShareBackendUrl("  https://share.myblackhole.example/  ")
        )
    }

    @Test
    fun `external share backend client refuses requests cleanly when url is empty`() = kotlinx.coroutines.runBlocking {
        val client = com.example.data.share.ExternalShareBackendClient(baseUrlProvider = { "" })
        assertFalse(client.isConfigured())

        val dummyFile = com.example.data.local.CloudFileEntity(
            folderId = 1L,
            name = "archive.zip",
            mimeType = "application/zip",
            category = "ARCHIVES",
            sizeBytes = 1024L
        )
        val createRes = client.createShareLink(dummyFile, expiresInHours = 24, password = null)
        assertTrue(createRes.isFailure)

        val revokeRes = client.revokeShareLink("share-123")
        assertTrue(revokeRes.isFailure)
    }

    @Test
    fun `telegram config reports clear non-secret configuration errors when missing`() {
        val secretHash = "abcdef1234567890abcdef1234567890"
        val bothMissing = com.example.telegram.TelegramConfig.configurationErrorMessage("CONFIGURE_IN_SECRETS", "")
        assertNotNull(bothMissing)
        assertTrue(bothMissing!!.contains("Configuration Error"))

        val idMissing = com.example.telegram.TelegramConfig.configurationErrorMessage("", secretHash)
        assertNotNull(idMissing)
        assertTrue(idMissing!!.contains("TELEGRAM_API_ID"))
        assertFalse(idMissing.contains(secretHash))

        val hashMissing = com.example.telegram.TelegramConfig.configurationErrorMessage("123456", "CONFIGURE_IN_SECRETS")
        assertNotNull(hashMissing)
        assertTrue(hashMissing!!.contains("TELEGRAM_API_HASH"))
        assertFalse(hashMissing.contains("123456"))

        assertNull(com.example.telegram.TelegramConfig.configurationErrorMessage("123456", secretHash))
    }

    @Test
    fun `tl response parser extracts real channel id and access hash without fabrication`() {
        val expectedChannelId = 2198765432L
        val expectedAccessHash = -712345678901234567L
        val flags = (1 shl 0) or (1 shl 5) or (1 shl 13) // creator + broadcast + access_hash

        val updatesPayload = TlWriter()
            .writeInt(0x74ae4240) // updates#74ae4240
            .writeInt(TlWriter.TL_VECTOR)
            .writeInt(0) // updates count
            .writeInt(TlWriter.TL_VECTOR)
            .writeInt(0) // users count
            .writeInt(TlWriter.TL_VECTOR)
            .writeInt(1) // chats count
            .writeInt(0x0aadfc8f) // channel#0aadfc8f
            .writeInt(flags)
            .writeInt(0) // flags2
            .writeLong(expectedChannelId)
            .writeLong(expectedAccessHash)
            .writeString("My Black Hole Storage")
            .writeInt(1700000000) // date
            .writeInt(1) // seq
            .toByteArray()

        val parsed = com.example.telegram.TlResponseParser.parseCreatedChannel(
            resp = updatesPayload,
            expectedTitle = "My Black Hole Storage",
            dcId = 2
        )
        assertEquals(expectedChannelId, parsed.channelId)
        assertEquals(expectedAccessHash, parsed.accessHash)
        assertEquals("My Black Hole Storage", parsed.title)
        assertEquals(2, parsed.dcId)
    }

    @Test
    fun `tl response parser extracts real message id, document id, access hash, file reference, and dc id`() {
        val channelId = 2198765432L
        val expectedMsgId = 4821
        val expectedRandomId = 998877665544L
        val expectedDocId = 54321987654321L
        val expectedDocAccessHash = 8877665544332211L
        val expectedFileRef = byteArrayOf(0x02, 0x1a, 0x7f.toByte(), 0x44, 0x9b.toByte(), 0x0c)

        val updatesPayload = TlWriter()
            .writeInt(0x74ae4240) // updates#74ae4240
            .writeInt(TlWriter.TL_VECTOR)
            .writeInt(2) // 2 updates
            // Update 1: updateMessageID#4e90bfd6
            .writeInt(0x4e90bfd6)
            .writeInt(expectedMsgId)
            .writeLong(expectedRandomId)
            // Update 2: updateNewChannelMessage#62ba04d9
            .writeInt(0x62ba04d9)
            .writeInt(0x94345242.toInt()) // message#94345242
            .writeInt(1 shl 9) // flags: media present
            .writeInt(expectedMsgId)
            .writeInt(0xa2a5371e.toInt()) // peerChannel
            .writeLong(channelId)
            .writeInt(1700000100) // date
            .writeString("[MyBlackHole] photo.jpg")
            .writeInt(0x52d8ccd9) // messageMediaDocument#52d8ccd9
            .writeInt(1) // flags: document present
            .writeInt(0x8fd4c4d8.toInt()) // document#8fd4c4d8
            .writeInt(1) // doc flags: thumbs present
            .writeLong(expectedDocId)
            .writeLong(expectedDocAccessHash)
            .writeBytes(expectedFileRef)
            .writeInt(1700000100) // date
            .writeString("image/jpeg")
            .writeLong(1048576L)
            .writeInt(TlWriter.TL_VECTOR) // thumbs vector
            .writeInt(1)
            .writeInt(0x75c78e60) // photoSize#75c78e60
            .writeString("m")
            .writeInt(320)
            .writeInt(240)
            .writeInt(12345)
            .writeInt(4) // dc_id = 4
            .writeInt(TlWriter.TL_VECTOR) // attributes
            .writeInt(0)
            .writeInt(100) // pts
            .writeInt(1) // pts_count
            .writeInt(TlWriter.TL_VECTOR)
            .writeInt(0) // users
            .writeInt(TlWriter.TL_VECTOR)
            .writeInt(0) // chats
            .writeInt(1700000100)
            .writeInt(2)
            .toByteArray()

        val parsed = com.example.telegram.TlResponseParser.parseSentMediaResult(
            resp = updatesPayload,
            channelId = channelId,
            expectedRandomId = expectedRandomId,
            fallbackDcId = 2
        )
        assertEquals(channelId, parsed.channelId)
        assertEquals(expectedMsgId.toLong(), parsed.messageId)
        assertEquals(expectedDocId, parsed.documentId)
        assertEquals(expectedDocAccessHash, parsed.accessHash)
        assertEquals("021a7f449b0c", parsed.fileReferenceHex)
        assertEquals(4, parsed.dcId)
    }

    @Test
    fun `telegram config rejects 29-char, non-hex, and invalid numeric api id cleanly`() {
        val validHash = "abcdef1234567890abcdef1234567890"
        val truncatedHash29 = "abcdef1234567890abcdef1234567"
        val nonHexHash32 = "zzzzef1234567890abcdef1234567890"

        assertNull(com.example.telegram.TelegramConfig.parseApiHash(truncatedHash29))
        assertNull(com.example.telegram.TelegramConfig.parseApiHash(nonHexHash32))
        assertEquals(validHash, com.example.telegram.TelegramConfig.parseApiHash("  $validHash  "))

        assertNull(com.example.telegram.TelegramConfig.parseApiId("0"))
        assertNull(com.example.telegram.TelegramConfig.parseApiId("-100"))
        assertNull(com.example.telegram.TelegramConfig.parseApiId("abc"))
        assertEquals(123456, com.example.telegram.TelegramConfig.parseApiId("123456"))

        val err = com.example.telegram.TelegramConfig.configurationErrorMessage("123456", truncatedHash29)
        assertNotNull(err)
        assertTrue(err!!.contains("32 hexadecimal"))
        assertFalse(err.contains(truncatedHash29))
        assertFalse(err.contains("123456"))
    }

    @Test
    fun `tl response parser handles updateShortSentMessage, dialogs, channelMessages, and rejects truncated payloads`() {
        val shortSent = TlWriter()
            .writeInt(0x9015e101.toInt()) // updateShortSentMessage#9015e101
            .writeInt(1 shl 9) // flags: media present
            .writeInt(777) // id
            .writeInt(10) // pts
            .writeInt(1) // pts_count
            .writeInt(1700000200) // date
            .writeInt(0x52d8ccd9) // messageMediaDocument
            .writeInt(1)
            .writeInt(0x8fd4c4d8.toInt())
            .writeInt(0) // no thumbs
            .writeLong(9911223344L) // docId
            .writeLong(4433221199L) // accessHash
            .writeBytes(byteArrayOf(0x0a, 0x0b, 0x0c))
            .writeInt(1700000200)
            .writeString("application/pdf")
            .writeLong(4096L)
            .writeInt(2) // dc_id
            .writeInt(TlWriter.TL_VECTOR)
            .writeInt(0)
            .toByteArray()

        val shortRes = com.example.telegram.TlResponseParser.parseSentMediaResult(
            resp = shortSent,
            channelId = 555L,
            expectedRandomId = 0L,
            fallbackDcId = 2
        )
        assertEquals(777L, shortRes.messageId)
        assertEquals(9911223344L, shortRes.documentId)
        assertEquals("0a0b0c", shortRes.fileReferenceHex)

        // Dialogs parsing
        val dialogsPayload = TlWriter()
            .writeInt(0x15ba6c40) // messages.dialogs
            .writeInt(TlWriter.TL_VECTOR)
            .writeInt(0) // dialogs
            .writeInt(TlWriter.TL_VECTOR)
            .writeInt(0) // messages
            .writeInt(TlWriter.TL_VECTOR)
            .writeInt(1) // chats
            .writeInt(0x0aadfc8f) // channel#0aadfc8f
            .writeInt((1 shl 5) or (1 shl 13)) // broadcast + access_hash
            .writeInt(0) // flags2
            .writeLong(33445566L)
            .writeLong(-123456789L)
            .writeString("My Black Hole Index")
            .writeInt(1700000300)
            .writeInt(TlWriter.TL_VECTOR)
            .writeInt(0) // users
            .toByteArray()

        val dialogs = com.example.telegram.TlResponseParser.parseDialogs(dialogsPayload, fallbackDcId = 2)
        assertEquals(1, dialogs.size)
        assertEquals(33445566L, dialogs.first().channelId)
        assertEquals(-123456789L, dialogs.first().accessHash)
        assertEquals("My Black Hole Index", dialogs.first().title)

        // ChannelMessages with DocumentAttributeFilename
        val channelMsgsPayload = TlWriter()
            .writeInt(0xc776ba4e.toInt()) // messages.channelMessages
            .writeInt(0) // flags
            .writeInt(12) // pts
            .writeInt(1) // count
            .writeInt(TlWriter.TL_VECTOR)
            .writeInt(1) // 1 message
            .writeInt(0x94345242.toInt()) // message
            .writeInt(1 shl 9) // flags: media
            .writeInt(901) // msg id
            .writeInt(0xa2a5371e.toInt()) // peerChannel
            .writeLong(33445566L)
            .writeInt(1700000400)
            .writeString("[MyBlackHoleIndex] my_black_hole_manifest_v1")
            .writeInt(0x52d8ccd9) // messageMediaDocument
            .writeInt(1)
            .writeInt(0x8fd4c4d8.toInt())
            .writeInt(0)
            .writeLong(7788990011L)
            .writeLong(1122334455L)
            .writeBytes(byteArrayOf(0x01, 0x02))
            .writeInt(1700000400)
            .writeString("application/json")
            .writeLong(512L)
            .writeInt(2)
            .writeInt(TlWriter.TL_VECTOR)
            .writeInt(1)
            .writeInt(0x15590068) // documentAttributeFilename
            .writeString("mbh_index_manifest_v1.json")
            .toByteArray()

        val history = com.example.telegram.TlResponseParser.parseChannelMessages(
            resp = channelMsgsPayload,
            expectedChannelId = 33445566L,
            fallbackDcId = 2
        )
        assertEquals(1, history.size)
        assertEquals(901L, history.first().messageId)
        assertEquals("mbh_index_manifest_v1.json", history.first().document?.fileName)
        assertEquals("0102", history.first().document?.fileReferenceHex)

        // Malformed / truncated response must throw instead of silently returning garbage
        try {
            com.example.telegram.TlResponseParser.parseCreatedChannel(byteArrayOf(1, 2, 3), "Test", 2)
            fail("Expected truncated response to fail")
        } catch (_: IllegalStateException) {
            // Expected
        }
    }

    @Test
    fun `mtproto computeMsgKey detects tampered ciphertext bytes`() {
        val authKey = ByteArray(256) { (it * 13 + 7).toByte() }
        val plain = ByteArray(48) { (it + 1).toByte() }
        val msgKey = MtProtoCrypto.computeMsgKey(authKey, plain, isClientToServer = false)
        assertEquals(16, msgKey.size)

        val tampered = plain.copyOf()
        tampered[20] = (tampered[20].toInt() xor 0xFF).toByte()
        val tamperedMsgKey = MtProtoCrypto.computeMsgKey(authKey, tampered, isClientToServer = false)
        assertFalse(msgKey.contentEquals(tamperedMsgKey))
    }
}
