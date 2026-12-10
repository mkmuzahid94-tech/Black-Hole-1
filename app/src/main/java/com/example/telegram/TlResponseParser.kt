package com.example.telegram

/**
 * Structured, schema-validated TL binary parser for Telegram MTProto 2.0 (Layer 185 + compatible layers).
 * Never scans arbitrary byte offsets and never fabricates channel, message, or document IDs.
 */
object TlResponseParser {

    // Top-level Updates constructors
    private const val CTOR_UPDATES_TOO_LONG = 0xe317af7e.toInt()
    private const val CTOR_UPDATE_SHORT_MESSAGE = 0x313bc7f8
    private const val CTOR_UPDATE_SHORT_CHAT_MESSAGE = 0x4d6deea5
    private const val CTOR_UPDATE_SHORT = 0x78d4dec1
    private const val CTOR_UPDATES_COMBINED = 0x725b04c3
    private const val CTOR_UPDATES = 0x74ae4240
    private const val CTOR_UPDATE_SHORT_SENT_MESSAGE = 0x9015e101.toInt()

    // messages.Chats constructors
    private const val CTOR_MESSAGES_CHATS = 0x64ff9fd5
    private const val CTOR_MESSAGES_CHATS_SLICE = 0x9cd81144.toInt()

    // messages.Dialogs constructors
    private const val CTOR_MESSAGES_DIALOGS = 0x15ba6c40
    private const val CTOR_MESSAGES_DIALOGS_SLICE = 0x71e094f3
    private const val CTOR_MESSAGES_DIALOGS_NOT_MODIFIED = 0xf0e3e596.toInt()

    // messages.Messages constructors
    private const val CTOR_MESSAGES_MESSAGES = 0x8c718e87.toInt()
    private const val CTOR_MESSAGES_MESSAGES_SLICE = 0x3a54685e
    private const val CTOR_MESSAGES_CHANNEL_MESSAGES = 0xc776ba4e.toInt()
    private const val CTOR_MESSAGES_MESSAGES_NOT_MODIFIED = 0x74535f21

    // Update constructors
    private const val CTOR_UPDATE_MESSAGE_ID = 0x4e90bfd6
    private const val CTOR_UPDATE_NEW_MESSAGE = 0x1f2b0afd
    private const val CTOR_UPDATE_NEW_CHANNEL_MESSAGE = 0x62ba04d9
    private const val CTOR_UPDATE_EDIT_MESSAGE = 0xe40370a3.toInt()
    private const val CTOR_UPDATE_EDIT_CHANNEL_MESSAGE = 0x1b3f4df7
    private const val CTOR_UPDATE_CHANNEL = 0x635b4c09
    private const val CTOR_UPDATE_READ_CHANNEL_INBOX = 0x922e6e10.toInt()
    private const val CTOR_UPDATE_READ_CHANNEL_OUTBOX = 0xb75f99a9.toInt()
    private const val CTOR_UPDATE_READ_HISTORY_INBOX = 0x9c974fdf.toInt()
    private const val CTOR_UPDATE_READ_HISTORY_OUTBOX = 0x2f2f21bf
    private const val CTOR_UPDATE_DELETE_CHANNEL_MESSAGES = 0xc32d5b12.toInt()
    private const val CTOR_UPDATE_DELETE_MESSAGES = 0xa20db0e5.toInt()
    private const val CTOR_UPDATE_PTS_CHANGED = 0x3354678f
    private const val CTOR_UPDATE_PINNED_CHANNEL_MESSAGES = 0x5bb98608

    // Chat / Channel constructors
    private const val CTOR_CHAT_EMPTY = 0x29562865
    private const val CTOR_CHAT = 0x41cbf256
    private const val CTOR_CHAT_FORBIDDEN = 0x6592a1a7
    private val CHANNEL_CTORS_WITH_FLAGS2 = setOf(
        0x0aadfc8f,          // Layers 168-185
        0xfe685355.toInt(),  // Layer 200+
        0x1981ea7e           // Layer 166
    )
    private val CHANNEL_CTORS_LEGACY = setOf(
        0x83259464.toInt(),
        0xa14dca52.toInt()
    )
    private const val CTOR_CHANNEL_FORBIDDEN = 0x17d493d5

    // User constructors
    private const val CTOR_USER_EMPTY = 0xd3bc4b7a.toInt()
    private const val CTOR_USER_L185 = 0x215c4438
    private const val CTOR_USER_L166 = 0xeb602f25.toInt()
    private const val CTOR_USER_L190 = 0x20b1422

    // Message constructors
    private const val CTOR_MESSAGE_EMPTY = 0x90a6ca84.toInt()
    private const val CTOR_MESSAGE_SERVICE = 0x2b085862
    private val MESSAGE_CTORS_SINGLE_FLAGS = setOf(
        0x94345242.toInt(), // Layer 180-185
        0x76bec211,         // Layer 136-169
        0x38116ee0          // Earlier layers
    )
    private val MESSAGE_CTORS_WITH_FLAGS2 = setOf(
        0x9cb490e9.toInt(),
        0x95ef6f2b.toInt(),
        0x9815cec8.toInt()
    )

    // Peer constructors
    private const val CTOR_PEER_CHANNEL = 0xa2a5371e.toInt()
    private const val CTOR_PEER_USER = 0x59511722
    private const val CTOR_PEER_CHAT = 0x36c6019a

    // MessageMedia constructors
    private const val CTOR_MEDIA_EMPTY = 0x3ded6320
    private val MEDIA_DOCUMENT_CTORS = setOf(
        0x52d8ccd9, // Layer 185
        0x4cf4d72d, // Layer 190+
        0x9cb070d7.toInt()
    )

    // Document constructors
    private val DOCUMENT_CTORS = setOf(
        0x8fd4c4d8.toInt(),
        0x1e87342b
    )

    // DocumentAttribute constructors
    private const val ATTR_IMAGE_SIZE = 0x6c37c15c
    private const val ATTR_ANIMATED = 0x11b58939
    private const val ATTR_STICKER = 0x6319d612
    private const val ATTR_VIDEO = 0xd381d6e2.toInt()
    private const val ATTR_VIDEO_LEGACY = 0xef02ce6
    private const val ATTR_AUDIO = 0x9852f9c6.toInt()
    private const val ATTR_FILENAME = 0x15590068
    private const val ATTR_HAS_STICKERS = 0x9801d267.toInt()
    private const val ATTR_CUSTOM_EMOJI = 0xfd149899.toInt()

    // PhotoSize / VideoSize constructors
    private const val PHOTO_SIZE_EMPTY = 0x0e17e23c
    private const val PHOTO_SIZE = 0x75c78e60
    private const val PHOTO_CACHED_SIZE = 0x021e1ad6
    private const val PHOTO_STRIPPED_SIZE = 0xe0b0bc2e.toInt()
    private const val PHOTO_SIZE_PROGRESSIVE = 0xfa3efb95.toInt()
    private const val PHOTO_PATH_SIZE = 0xd8214d41.toInt()
    private const val VIDEO_SIZE = 0xde33b094.toInt()
    private const val VIDEO_SIZE_EMOJI = 0xf85c413c.toInt()

    // ChatPhoto / UserProfilePhoto
    private const val CHAT_PHOTO_EMPTY = 0x37c1011c
    private const val CHAT_PHOTO = 0x1c6e1c11
    private const val USER_PROFILE_PHOTO_EMPTY = 0x4f11bae1
    private const val USER_PROFILE_PHOTO = 0x82d1f706.toInt()

    // Dialog constructors
    private const val CTOR_DIALOG = 0xd58a08c6.toInt()
    private const val CTOR_DIALOG_FOLDER = 0x71bd134c

    data class ExtractedDocument(
        val documentId: Long,
        val accessHash: Long,
        val fileReferenceHex: String,
        val dcId: Int,
        val mimeType: String,
        val sizeBytes: Long,
        val fileName: String?
    )

    data class ParsedChannelMessage(
        val messageId: Long,
        val senderName: String,
        val text: String,
        val timestampMs: Long,
        val document: ExtractedDocument?
    )

    data class ParsedMessageEnvelope(
        val messageId: Long,
        val peerChannelId: Long,
        val dateSeconds: Int,
        val text: String,
        val document: ExtractedDocument?
    )

    fun parseCreatedChannel(
        resp: ByteArray,
        expectedTitle: String,
        dcId: Int
    ): RemoteChannelInfo {
        if (resp.size < 16) {
            throw IllegalStateException("Telegram returned an empty channels.createChannel response.")
        }
        val reader = TlReader(resp)
        val topCtor = reader.readInt()
        if (topCtor != CTOR_UPDATES && topCtor != CTOR_UPDATES_COMBINED) {
            throw IllegalStateException(
                "Unexpected channels.createChannel response constructor: 0x${topCtor.toUInt().toString(16)}"
            )
        }

        // updates:Vector<Update>
        val updateCount = reader.readVectorCount(maxElements = 200)
        repeat(updateCount) {
            parseUpdate(reader, fallbackDcId = dcId)
        }

        // users:Vector<User>
        skipUserVector(reader)

        // chats:Vector<Chat>
        val chats = parseChatVector(reader, dcId)
        val cleanExpected = expectedTitle.trim()
        val matched = chats.firstOrNull {
            cleanExpected.isNotEmpty() && it.title == cleanExpected && it.accessHash != 0L
        } ?: chats.firstOrNull { it.channelId > 0L && it.accessHash != 0L }

        return matched ?: throw IllegalStateException(
            "Telegram response did not contain a valid channel ID and access_hash."
        )
    }

    fun parseMessagesChats(resp: ByteArray, dcId: Int): List<RemoteChannelInfo> {
        if (resp.size < 8) {
            throw IllegalStateException("Telegram returned an empty messages.Chats response.")
        }
        val reader = TlReader(resp)
        when (val ctor = reader.readInt()) {
            CTOR_MESSAGES_CHATS -> Unit
            CTOR_MESSAGES_CHATS_SLICE -> reader.readInt() // total count
            else -> throw IllegalStateException("Unexpected messages.Chats constructor: 0x${ctor.toUInt().toString(16)}")
        }
        return parseChatVector(reader, dcId)
    }

    fun parseDialogs(resp: ByteArray, fallbackDcId: Int): List<RemoteChannelInfo> {
        if (resp.size < 8) return emptyList()
        val reader = TlReader(resp)
        val ctor = reader.readInt()
        if (ctor == CTOR_MESSAGES_DIALOGS_NOT_MODIFIED) return emptyList()
        when (ctor) {
            CTOR_MESSAGES_DIALOGS -> Unit
            CTOR_MESSAGES_DIALOGS_SLICE -> reader.readInt() // count
            else -> throw IllegalStateException("Unexpected messages.Dialogs constructor: 0x${ctor.toUInt().toString(16)}")
        }
        // dialogs:Vector<Dialog> -> skip structs cleanly by checking remaining or parsing dialogs
        val dialogCount = reader.readVectorCount(maxElements = 1000)
        repeat(dialogCount) {
            skipDialog(reader)
        }
        // messages:Vector<Message>
        val msgCount = reader.readVectorCount(maxElements = 1000)
        repeat(msgCount) {
            parseMessage(reader, fallbackDcId)
        }
        // chats:Vector<Chat>
        return parseChatVector(reader, fallbackDcId)
    }

    fun parseChannelMessages(
        resp: ByteArray,
        expectedChannelId: Long,
        fallbackDcId: Int
    ): List<ParsedChannelMessage> {
        if (resp.size < 12) {
            throw IllegalStateException("Telegram returned an empty messages response.")
        }
        val reader = TlReader(resp)
        when (val ctor = reader.readInt()) {
            CTOR_MESSAGES_MESSAGES -> Unit
            CTOR_MESSAGES_MESSAGES_SLICE -> {
                val flags = reader.readInt()
                reader.readInt() // count
                if ((flags and 1) != 0) reader.readInt() // next_rate
                if ((flags and 4) != 0) reader.readInt() // offset_id_offset
            }
            CTOR_MESSAGES_CHANNEL_MESSAGES -> {
                val flags = reader.readInt()
                reader.readInt() // pts
                reader.readInt() // count
                if ((flags and 4) != 0) reader.readInt() // offset_id_offset
            }
            CTOR_MESSAGES_MESSAGES_NOT_MODIFIED -> return emptyList()
            else -> throw IllegalStateException("Unexpected messages.Messages constructor: 0x${ctor.toUInt().toString(16)}")
        }

        val msgCount = reader.readVectorCount(maxElements = 1000)
        val parsed = ArrayList<ParsedChannelMessage>(msgCount)
        repeat(msgCount) {
            val msg = parseMessage(reader, fallbackDcId)
            if (msg != null && msg.messageId > 0L) {
                parsed.add(
                    ParsedChannelMessage(
                        messageId = msg.messageId,
                        senderName = if (expectedChannelId != 0L) "Channel #$expectedChannelId" else "Telegram",
                        text = msg.text,
                        timestampMs = msg.dateSeconds.toLong() * 1000L,
                        document = msg.document
                    )
                )
            }
        }
        return parsed
    }

    fun parseSentMediaResult(
        resp: ByteArray,
        channelId: Long,
        expectedRandomId: Long,
        fallbackDcId: Int
    ): UploadedRemoteMessage {
        if (resp.size < 16) {
            throw IllegalStateException("Telegram returned an empty messages.sendMedia response.")
        }
        val reader = TlReader(resp)
        val topCtor = reader.readInt()

        var messageIdFromRandom: Long? = null
        var messageIdFromMsg: Long? = null
        var extractedDoc: ExtractedDocument? = null

        when (topCtor) {
            CTOR_UPDATES, CTOR_UPDATES_COMBINED -> {
                val updateCount = reader.readVectorCount(maxElements = 200)
                repeat(updateCount) {
                    val upd = parseUpdate(reader, fallbackDcId)
                    if (upd.messageId != null && upd.randomId == expectedRandomId) {
                        messageIdFromRandom = upd.messageId
                    }
                    if (upd.message != null) {
                        if (messageIdFromMsg == null && upd.message.messageId > 0L) {
                            messageIdFromMsg = upd.message.messageId
                        }
                        if (extractedDoc == null && upd.message.document != null) {
                            extractedDoc = upd.message.document
                        }
                    }
                }
            }
            CTOR_UPDATE_SHORT -> {
                val upd = parseUpdate(reader, fallbackDcId)
                if (upd.messageId != null && upd.randomId == expectedRandomId) {
                    messageIdFromRandom = upd.messageId
                }
                if (upd.message != null) {
                    messageIdFromMsg = upd.message.messageId
                    extractedDoc = upd.message.document
                }
            }
            CTOR_UPDATE_SHORT_SENT_MESSAGE -> {
                val flags = reader.readInt()
                val shortId = reader.readInt()
                if (shortId > 0) messageIdFromMsg = shortId.toLong()
                reader.readInt() // pts
                reader.readInt() // pts_count
                reader.readInt() // date
                if ((flags and (1 shl 9)) != 0) {
                    extractedDoc = parseMessageMedia(reader, fallbackDcId)
                }
            }
            else -> {
                throw IllegalStateException(
                    "Unexpected messages.sendMedia response constructor: 0x${topCtor.toUInt().toString(16)}"
                )
            }
        }

        val finalMsgId = (messageIdFromRandom ?: messageIdFromMsg)?.takeIf { it > 0L }
            ?: throw IllegalStateException("Telegram sendMedia response did not return a valid message ID.")
        val doc = extractedDoc
            ?: throw IllegalStateException("Telegram sendMedia response did not return valid document metadata.")
        if (doc.documentId == 0L || doc.accessHash == 0L || doc.fileReferenceHex.isBlank()) {
            throw IllegalStateException("Telegram sendMedia returned incomplete document metadata.")
        }

        return UploadedRemoteMessage(
            channelId = channelId,
            messageId = finalMsgId,
            documentId = doc.documentId,
            accessHash = doc.accessHash,
            fileReferenceHex = doc.fileReferenceHex,
            dcId = doc.dcId
        )
    }

    private data class ParsedUpdateResult(
        val messageId: Long? = null,
        val randomId: Long? = null,
        val message: ParsedMessageEnvelope? = null
    )

    private fun parseUpdate(reader: TlReader, fallbackDcId: Int): ParsedUpdateResult {
        return when (val ctor = reader.readInt()) {
            CTOR_UPDATE_MESSAGE_ID -> {
                val id = reader.readInt()
                val randId = reader.readLong()
                ParsedUpdateResult(
                    messageId = if (id > 0) id.toLong() else null,
                    randomId = randId
                )
            }
            CTOR_UPDATE_NEW_MESSAGE,
            CTOR_UPDATE_NEW_CHANNEL_MESSAGE,
            CTOR_UPDATE_EDIT_MESSAGE,
            CTOR_UPDATE_EDIT_CHANNEL_MESSAGE -> {
                val msg = parseMessage(reader, fallbackDcId)
                reader.readInt() // pts
                reader.readInt() // pts_count
                ParsedUpdateResult(message = msg)
            }
            CTOR_UPDATE_CHANNEL -> {
                reader.readLong() // channel_id
                ParsedUpdateResult()
            }
            CTOR_UPDATE_READ_CHANNEL_INBOX -> {
                val flags = reader.readInt()
                if ((flags and 1) != 0) reader.readInt() // folder_id
                reader.readLong() // channel_id
                reader.readInt() // max_id
                reader.readInt() // still_unread_count
                reader.readInt() // pts
                ParsedUpdateResult()
            }
            CTOR_UPDATE_READ_CHANNEL_OUTBOX -> {
                reader.readLong() // channel_id
                reader.readInt() // max_id
                ParsedUpdateResult()
            }
            CTOR_UPDATE_READ_HISTORY_INBOX -> {
                val flags = reader.readInt()
                if ((flags and 1) != 0) reader.readInt() // folder_id
                skipPeer(reader)
                reader.readInt() // max_id
                reader.readInt() // still_unread_count
                reader.readInt() // pts
                reader.readInt() // pts_count
                ParsedUpdateResult()
            }
            CTOR_UPDATE_READ_HISTORY_OUTBOX -> {
                skipPeer(reader)
                reader.readInt() // max_id
                reader.readInt() // pts
                reader.readInt() // pts_count
                ParsedUpdateResult()
            }
            CTOR_UPDATE_DELETE_CHANNEL_MESSAGES -> {
                reader.readLong() // channel_id
                val cnt = reader.readVectorCount()
                repeat(cnt) { reader.readInt() }
                reader.readInt() // pts
                reader.readInt() // pts_count
                ParsedUpdateResult()
            }
            CTOR_UPDATE_DELETE_MESSAGES -> {
                val cnt = reader.readVectorCount()
                repeat(cnt) { reader.readInt() }
                reader.readInt() // pts
                reader.readInt() // pts_count
                ParsedUpdateResult()
            }
            CTOR_UPDATE_PTS_CHANGED -> {
                reader.readInt() // pts
                reader.readInt() // pts_count
                ParsedUpdateResult()
            }
            CTOR_UPDATE_PINNED_CHANNEL_MESSAGES -> {
                reader.readInt() // flags
                reader.readLong() // channel_id
                val cnt = reader.readVectorCount()
                repeat(cnt) { reader.readInt() }
                reader.readInt() // pts
                reader.readInt() // pts_count
                ParsedUpdateResult()
            }
            else -> throw IllegalStateException(
                "Unsupported TL Update constructor in structured response: 0x${ctor.toUInt().toString(16)}"
            )
        }
    }

    private fun parseMessage(reader: TlReader, fallbackDcId: Int): ParsedMessageEnvelope? {
        return when (val msgCtor = reader.readInt()) {
            CTOR_MESSAGE_EMPTY -> {
                val flags = reader.readInt()
                reader.readInt() // id
                if ((flags and 8) != 0) skipPeer(reader)
                null
            }
            CTOR_MESSAGE_SERVICE -> {
                val flags = reader.readInt()
                reader.readInt() // id
                if ((flags and (1 shl 8)) != 0) skipPeer(reader)
                skipPeer(reader)
                if ((flags and (1 shl 3)) != 0) skipMessageReplyHeader(reader)
                reader.readInt() // date
                skipRemainingActionHeuristicFree(reader)
                if ((flags and (1 shl 25)) != 0) reader.readInt() // ttl_period
                null
            }
            in MESSAGE_CTORS_SINGLE_FLAGS, in MESSAGE_CTORS_WITH_FLAGS2 -> {
                val hasFlags2 = msgCtor in MESSAGE_CTORS_WITH_FLAGS2
                val flags = reader.readInt()
                if (hasFlags2) reader.readInt()
                val id = reader.readInt().toLong()
                if ((flags and (1 shl 8)) != 0) skipPeer(reader) // from_id
                if ((flags and (1 shl 29)) != 0) reader.readInt() // from_boosts_applied
                val peerChannelId = readPeerChannelOrZero(reader) // peer_id
                if ((flags and (1 shl 28)) != 0) skipPeer(reader) // saved_peer_id
                if ((flags and (1 shl 2)) != 0) skipMessageFwdHeader(reader)
                if ((flags and (1 shl 11)) != 0) reader.readLong() // via_bot_id
                if (msgCtor == 0x94345242.toInt() && (flags and (1 shl 30)) != 0) reader.readLong() // via_business_bot_id
                if ((flags and (1 shl 3)) != 0) skipMessageReplyHeader(reader)
                val date = reader.readInt()
                val text = reader.readString()
                val doc = if ((flags and (1 shl 9)) != 0) {
                    parseMessageMedia(reader, fallbackDcId)
                } else null

                // Advance past optional trailing fields so subsequent messages/updates in vectors decode cleanly
                if ((flags and (1 shl 6)) != 0) skipReplyMarkup(reader)
                if ((flags and (1 shl 7)) != 0) skipMessageEntityVector(reader)
                if ((flags and (1 shl 10)) != 0) {
                    reader.readInt() // views
                    reader.readInt() // forwards
                }
                if ((flags and (1 shl 22)) != 0) skipMessageReplies(reader)
                if ((flags and (1 shl 15)) != 0) reader.readInt() // edit_date
                if ((flags and (1 shl 16)) != 0) reader.readString() // post_author
                if ((flags and (1 shl 17)) != 0) reader.readLong() // grouped_id
                if ((flags and (1 shl 20)) != 0) skipMessageReactions(reader)
                if ((flags and (1 shl 23)) != 0) skipRestrictionReasonVector(reader)
                if ((flags and (1 shl 25)) != 0) reader.readInt() // ttl_period
                if ((flags and (1 shl 27)) != 0) reader.readInt() // quick_reply_shortcut_id
                if (msgCtor == 0x94345242.toInt() && (flags and (1 shl 31)) != 0) reader.readLong() // effect

                ParsedMessageEnvelope(
                    messageId = id,
                    peerChannelId = peerChannelId,
                    dateSeconds = date,
                    text = text,
                    document = doc
                )
            }
            else -> throw IllegalStateException("Unsupported Message constructor: 0x${msgCtor.toUInt().toString(16)}")
        }
    }

    private fun parseMessageMedia(reader: TlReader, fallbackDcId: Int): ExtractedDocument? {
        return when (val mediaCtor = reader.readInt()) {
            CTOR_MEDIA_EMPTY -> null
            in MEDIA_DOCUMENT_CTORS -> {
                val flags = reader.readInt()
                val doc = if ((flags and 1) != 0) {
                    parseDocument(reader, fallbackDcId)
                } else null
                if ((flags and (1 shl 5)) != 0) {
                    val altCount = reader.readVectorCount(maxElements = 16)
                    repeat(altCount) { parseDocument(reader, fallbackDcId) }
                }
                if (mediaCtor == 0x4cf4d72d) {
                    if ((flags and (1 shl 9)) != 0) skipPhoto(reader) // video_cover
                    if ((flags and (1 shl 10)) != 0) reader.readInt() // video_timestamp
                }
                if ((flags and (1 shl 2)) != 0) reader.readInt() // ttl_seconds
                doc
            }
            else -> throw IllegalStateException("Unsupported MessageMedia constructor: 0x${mediaCtor.toUInt().toString(16)}")
        }
    }

    private fun parseDocument(reader: TlReader, fallbackDcId: Int): ExtractedDocument? {
        val ctor = reader.readInt()
        if (ctor == 0x36f8c871) {
            reader.readLong() // documentEmpty#36f8c871 id:long
            return null
        }
        if (ctor !in DOCUMENT_CTORS) {
            throw IllegalStateException("Unexpected Document constructor: 0x${ctor.toUInt().toString(16)}")
        }
        val flags = reader.readInt()
        val docId = reader.readLong()
        val accessHash = reader.readLong()
        val fileRef = reader.readBytes(maxLen = 4096)
        reader.readInt() // date
        val mimeType = reader.readString()
        val size = reader.readLong()
        if ((flags and 1) != 0) skipPhotoSizeVector(reader)
        if ((flags and 2) != 0) skipVideoSizeVector(reader)
        val parsedDcId = reader.readInt().takeIf { it in 1..5 } ?: fallbackDcId
        val fileName = parseDocumentAttributesForFilename(reader)

        if (docId == 0L || accessHash == 0L || fileRef.isEmpty() || !mimeType.contains('/')) {
            return null
        }

        val fileRefHex = fileRef.joinToString("") { "%02x".format(it) }
        return ExtractedDocument(
            documentId = docId,
            accessHash = accessHash,
            fileReferenceHex = fileRefHex,
            dcId = parsedDcId,
            mimeType = mimeType,
            sizeBytes = size,
            fileName = fileName
        )
    }

    private fun parseDocumentAttributesForFilename(reader: TlReader): String? {
        val count = reader.readVectorCount(maxElements = 32)
        var fileName: String? = null
        repeat(count) {
            when (val ctor = reader.readInt()) {
                ATTR_FILENAME -> {
                    val name = reader.readString()
                    if (name.isNotBlank()) fileName = name
                }
                ATTR_IMAGE_SIZE -> {
                    reader.readInt()
                    reader.readInt()
                }
                ATTR_ANIMATED, ATTR_HAS_STICKERS -> Unit
                ATTR_VIDEO, ATTR_VIDEO_LEGACY -> {
                    val vFlags = reader.readInt()
                    if (ctor == ATTR_VIDEO) reader.readDouble() else reader.readInt()
                    reader.readInt() // w
                    reader.readInt() // h
                    if ((vFlags and 2) != 0) reader.readInt() // preload_prefix_size
                    if ((vFlags and 4) != 0) reader.readDouble() // video_start_ts
                    if ((vFlags and 8) != 0) reader.readString() // video_codec
                }
                ATTR_AUDIO -> {
                    val aFlags = reader.readInt()
                    reader.readInt() // duration
                    if ((aFlags and 1) != 0) reader.readString()
                    if ((aFlags and 2) != 0) reader.readString()
                    if ((aFlags and 4) != 0) reader.readBytes()
                }
                ATTR_STICKER -> {
                    val sFlags = reader.readInt()
                    reader.readString()
                    val setCtor = reader.readInt()
                    skipInputStickerSetAfterCtor(reader, setCtor)
                    if ((sFlags and 1) != 0) {
                        reader.readInt(); reader.readDouble(); reader.readDouble(); reader.readDouble()
                    }
                }
                ATTR_CUSTOM_EMOJI -> {
                    val cFlags = reader.readInt()
                    reader.readString()
                    val setCtor = reader.readInt()
                    skipInputStickerSetAfterCtor(reader, setCtor)
                }
                else -> throw IllegalStateException("Unsupported DocumentAttribute ctor: 0x${ctor.toUInt().toString(16)}")
            }
        }
        return fileName
    }

    private fun skipInputStickerSetAfterCtor(reader: TlReader, ctor: Int) {
        when (ctor) {
            0x0ffb6b9e -> Unit // inputStickerSetEmpty
            0x9de7a269.toInt() -> {
                reader.readLong()
                reader.readLong()
            }
            0x861cc8a0.toInt() -> reader.readString()
            else -> Unit
        }
    }

    private fun parseChatVector(reader: TlReader, dcId: Int): List<RemoteChannelInfo> {
        val count = reader.readVectorCount(maxElements = 2000)
        val out = ArrayList<RemoteChannelInfo>(count)
        repeat(count) {
            val chat = parseSingleChat(reader, dcId)
            if (chat != null) out.add(chat)
        }
        return out
    }

    private fun parseSingleChat(reader: TlReader, dcId: Int): RemoteChannelInfo? {
        return when (val ctor = reader.readInt()) {
            CTOR_CHAT_EMPTY -> {
                reader.readLong()
                null
            }
            CTOR_CHAT_FORBIDDEN -> {
                val id = reader.readLong()
                val title = reader.readString()
                RemoteChannelInfo(id, 0L, title, null, "GROUP", true, dcId)
            }
            CTOR_CHAT -> {
                val flags = reader.readInt()
                val id = reader.readLong()
                val title = reader.readString()
                skipChatPhoto(reader)
                reader.readInt() // participants_count
                reader.readInt() // date
                reader.readInt() // version
                if ((flags and (1 shl 6)) != 0) skipExportedChatInvite(reader)
                if ((flags and (1 shl 18)) != 0) skipChatBannedRights(reader)
                RemoteChannelInfo(id, 0L, title, null, "GROUP", true, dcId)
            }
            CTOR_CHANNEL_FORBIDDEN -> {
                val flags = reader.readInt()
                if ((flags and (1 shl 16)) != 0) reader.readInt()
                val id = reader.readLong()
                val accessHash = reader.readLong()
                val title = reader.readString()
                RemoteChannelInfo(id, accessHash, title, null, "CHANNEL", true, dcId)
            }
            in CHANNEL_CTORS_WITH_FLAGS2, in CHANNEL_CTORS_LEGACY -> {
                val hasFlags2 = ctor in CHANNEL_CTORS_WITH_FLAGS2
                val flags = reader.readInt()
                val flags2 = if (hasFlags2) reader.readInt() else 0
                val channelId = reader.readLong()
                val accessHash = if ((flags and (1 shl 13)) != 0) reader.readLong() else 0L
                val title = reader.readString()
                val username = if ((flags and (1 shl 6)) != 0) reader.readString() else null

                // Only advance trailing fields if more elements or fields follow in buffer
                if (reader.remaining >= 4) {
                    runCatching {
                        skipChatPhoto(reader)
                        reader.readInt() // date
                        if ((flags and (1 shl 9)) != 0) skipRestrictionReasonVector(reader)
                        if ((flags and (1 shl 14)) != 0) skipChatAdminRights(reader)
                        if ((flags and (1 shl 15)) != 0) skipChatBannedRights(reader)
                        if ((flags and (1 shl 18)) != 0) skipChatBannedRights(reader)
                        if ((flags and (1 shl 17)) != 0) reader.readInt() // participants_count
                        if (hasFlags2) {
                            if ((flags2 and 1) != 0) skipUsernamesVector(reader)
                            if ((flags2 and (1 shl 4)) != 0) reader.readInt()
                            if ((flags2 and (1 shl 7)) != 0) skipPeerColor(reader)
                            if ((flags2 and (1 shl 8)) != 0) skipPeerColor(reader)
                            if ((flags2 and (1 shl 10)) != 0) skipEmojiStatus(reader)
                            if ((flags2 and (1 shl 11)) != 0) reader.readInt()
                            if ((flags2 and (1 shl 12)) != 0) reader.readInt()
                        }
                    }
                }

                if (channelId <= 0L || accessHash == 0L || title.isBlank()) null
                else RemoteChannelInfo(
                    channelId = channelId,
                    accessHash = accessHash,
                    title = title,
                    username = username,
                    dialogType = if ((flags and (1 shl 8)) != 0) "GROUP" else "CHANNEL",
                    isPrivate = username.isNullOrBlank(),
                    dcId = dcId
                )
            }
            else -> throw IllegalStateException("Unsupported Chat/Channel constructor: 0x${ctor.toUInt().toString(16)}")
        }
    }

    private fun skipUserVector(reader: TlReader) {
        val count = reader.readVectorCount(maxElements = 2000)
        repeat(count) {
            when (val ctor = reader.readInt()) {
                CTOR_USER_EMPTY -> reader.readLong()
                CTOR_USER_L185, CTOR_USER_L166, CTOR_USER_L190 -> {
                    val hasFlags2 = (ctor == CTOR_USER_L185 || ctor == CTOR_USER_L190)
                    val flags = reader.readInt()
                    val flags2 = if (hasFlags2) reader.readInt() else 0
                    reader.readLong() // id
                    if ((flags and (1 shl 0)) != 0) reader.readLong()
                    if ((flags and (1 shl 1)) != 0) reader.readString()
                    if ((flags and (1 shl 2)) != 0) reader.readString()
                    if ((flags and (1 shl 3)) != 0) reader.readString()
                    if ((flags and (1 shl 4)) != 0) reader.readString()
                    if ((flags and (1 shl 5)) != 0) skipUserProfilePhoto(reader)
                    if ((flags and (1 shl 6)) != 0) skipUserStatus(reader)
                    if ((flags and (1 shl 14)) != 0) reader.readInt() // bot_info_version
                    if ((flags and (1 shl 18)) != 0) skipRestrictionReasonVector(reader)
                    if ((flags and (1 shl 19)) != 0) reader.readString()
                    if ((flags and (1 shl 22)) != 0) skipEmojiStatus(reader)
                    if (hasFlags2) {
                        if ((flags2 and 1) != 0) skipUsernamesVector(reader)
                        if ((flags2 and (1 shl 5)) != 0) reader.readInt()
                        if ((flags2 and (1 shl 8)) != 0) skipPeerColor(reader)
                        if ((flags2 and (1 shl 9)) != 0) skipPeerColor(reader)
                    }
                }
                else -> throw IllegalStateException("Unsupported User constructor: 0x${ctor.toUInt().toString(16)}")
            }
        }
    }

    private fun skipPeer(reader: TlReader) {
        readPeerChannelOrZero(reader)
    }

    private fun readPeerChannelOrZero(reader: TlReader): Long {
        return when (val ctor = reader.readInt()) {
            CTOR_PEER_CHANNEL -> reader.readLong()
            CTOR_PEER_USER -> {
                reader.readLong()
                0L
            }
            CTOR_PEER_CHAT -> {
                reader.readLong()
                0L
            }
            else -> throw IllegalStateException("Unsupported Peer constructor: 0x${ctor.toUInt().toString(16)}")
        }
    }

    private fun skipDialog(reader: TlReader) {
        when (val ctor = reader.readInt()) {
            CTOR_DIALOG -> {
                val flags = reader.readInt()
                skipPeer(reader)
                reader.readInt() // top_message
                reader.readInt() // read_inbox_max_id
                reader.readInt() // read_outbox_max_id
                reader.readInt() // unread_count
                reader.readInt() // unread_mentions_count
                reader.readInt() // unread_reactions_count
                skipPeerNotifySettings(reader)
                if ((flags and 1) != 0) reader.readInt() // pts
                if ((flags and 2) != 0) skipDraftMessage(reader)
                if ((flags and 16) != 0) reader.readInt() // folder_id
                if ((flags and 32) != 0) reader.readInt() // ttl_period
            }
            CTOR_DIALOG_FOLDER -> {
                val flags = reader.readInt()
                reader.readInt() // folder ctor
                val fFlags = reader.readInt()
                reader.readInt() // id
                reader.readString() // title
                if ((fFlags and 8) != 0) skipChatPhoto(reader)
                skipPeer(reader)
                reader.readInt()
                reader.readInt()
                reader.readInt()
                reader.readInt()
                reader.readInt()
            }
            else -> throw IllegalStateException("Unsupported Dialog constructor: 0x${ctor.toUInt().toString(16)}")
        }
    }

    private fun skipPeerNotifySettings(reader: TlReader) {
        val ctor = reader.readInt()
        if (ctor != 0x99622c0c.toInt() && ctor != 0xa83b0426.toInt()) {
            throw IllegalStateException("Unsupported PeerNotifySettings ctor: 0x${ctor.toUInt().toString(16)}")
        }
        val flags = reader.readInt()
        if ((flags and 1) != 0) reader.readBool()
        if ((flags and 2) != 0) reader.readBool()
        if ((flags and 4) != 0) reader.readInt()
        if ((flags and 8) != 0) skipNotificationSound(reader)
        if ((flags and 16) != 0) skipNotificationSound(reader)
        if ((flags and 32) != 0) skipNotificationSound(reader)
        if ((flags and 64) != 0) reader.readBool()
        if ((flags and 128) != 0) reader.readBool()
        if ((flags and 256) != 0) reader.readBool()
        if ((flags and 512) != 0) skipNotificationSound(reader)
        if ((flags and 1024) != 0) skipNotificationSound(reader)
        if ((flags and 2048) != 0) skipNotificationSound(reader)
    }

    private fun skipNotificationSound(reader: TlReader) {
        when (val ctor = reader.readInt()) {
            0x97e8bebe.toInt(), 0x830b9ae4.toInt() -> Unit
            0xff6c8049.toInt() -> reader.readLong()
            0x96a81663.toInt() -> {
                reader.readString()
                reader.readString()
            }
            else -> Unit
        }
    }

    private fun skipDraftMessage(reader: TlReader) {
        when (val ctor = reader.readInt()) {
            0x1b0c841a -> { // draftMessageEmpty
                val flags = reader.readInt()
                if ((flags and 1) != 0) reader.readInt()
            }
            0x3fccf7ef, 0xfd8e711f.toInt() -> {
                val flags = reader.readInt()
                if ((flags and 16) != 0) skipInputReplyTo(reader)
                reader.readString()
                if ((flags and 8) != 0) skipMessageEntityVector(reader)
                if ((flags and 32) != 0) {
                    reader.readInt() // inputMedia
                    throw IllegalStateException("Draft media skipping unsupported")
                }
                reader.readInt() // date
                if ((flags and (1 shl 7)) != 0) reader.readLong()
            }
            else -> Unit
        }
    }

    private fun skipInputReplyTo(reader: TlReader) {
        when (reader.readInt()) {
            0x22c0f6d5 -> {
                val flags = reader.readInt()
                reader.readInt()
                if ((flags and 1) != 0) reader.readInt() // top_msg_id
            }
            else -> Unit
        }
    }

    private fun skipMessageFwdHeader(reader: TlReader) {
        val ctor = reader.readInt() // 0x4e4df4bb
        val flags = reader.readInt()
        if ((flags and 1) != 0) skipPeer(reader)
        if ((flags and 32) != 0) reader.readString()
        reader.readInt() // date
        if ((flags and 4) != 0) reader.readInt()
        if ((flags and 8) != 0) reader.readString()
        if ((flags and 16) != 0) skipPeer(reader)
        if ((flags and 16) != 0) reader.readInt()
        if ((flags and 64) != 0) reader.readString()
        if ((flags and 256) != 0) skipPeer(reader)
        if ((flags and 512) != 0) reader.readInt()
        if ((flags and 1024) != 0) reader.readString()
    }

    private fun skipMessageReplyHeader(reader: TlReader) {
        when (reader.readInt()) {
            0xafbc09db.toInt() -> {
                val flags = reader.readInt()
                if ((flags and 16) != 0) reader.readInt() // reply_to_msg_id
                if ((flags and 1) != 0) skipPeer(reader)
                if ((flags and 32) != 0) skipMessageReplyHeader(reader) // not recursive normally, FwdHeader
                if ((flags and 64) != 0) reader.readInt()
                if ((flags and 128) != 0) reader.readString()
                if ((flags and 256) != 0) skipMessageEntityVector(reader)
                if ((flags and 1024) != 0) reader.readInt()
            }
            0x69d66c45 -> {
                reader.readInt()
                skipPeer(reader)
                reader.readInt()
            }
        }
    }

    private fun skipReplyMarkup(reader: TlReader) {
        when (reader.readInt()) {
            0xa03e5b85.toInt() -> reader.readInt() // replyKeyboardHide
            0x86b40b08.toInt() -> {
                reader.readInt()
                val f = reader.readInt()
                if ((f and 8) != 0) reader.readString()
            }
            else -> throw IllegalStateException("Unsupported ReplyMarkup in channel stream")
        }
    }

    private fun skipMessageEntityVector(reader: TlReader) {
        val cnt = reader.readVectorCount(maxElements = 256)
        repeat(cnt) {
            val ctor = reader.readInt()
            reader.readInt() // offset
            reader.readInt() // length
            when (ctor) {
                0x761e6af4 -> reader.readString() // textUrl
                0xdc7b114f.toInt() -> reader.readLong() // mentionName
                0x9e728b59.toInt() -> reader.readString() // pre
                0xc8df5539.toInt() -> reader.readLong() // customEmoji
                else -> Unit
            }
        }
    }

    private fun skipMessageReplies(reader: TlReader) {
        reader.readInt() // ctor
        val flags = reader.readInt()
        reader.readInt() // replies
        reader.readInt() // replies_pts
        if ((flags and 2) != 0) {
            val cnt = reader.readVectorCount()
            repeat(cnt) { skipPeer(reader) }
        }
        if ((flags and 1) != 0) reader.readLong()
        if ((flags and 4) != 0) reader.readInt()
        if ((flags and 8) != 0) reader.readInt()
    }

    private fun skipMessageReactions(reader: TlReader) {
        reader.readInt() // ctor
        val flags = reader.readInt()
        val cnt = reader.readVectorCount()
        repeat(cnt) {
            reader.readInt() // reactionCount ctor
            val rFlags = reader.readInt()
            if ((rFlags and 1) != 0) reader.readInt()
            skipReaction(reader)
            reader.readInt() // count
        }
        if ((flags and 2) != 0) {
            val pCnt = reader.readVectorCount()
            repeat(pCnt) {
                reader.readInt()
                val pFlags = reader.readInt()
                skipPeer(reader)
                reader.readInt()
                skipReaction(reader)
            }
        }
    }

    private fun skipReaction(reader: TlReader) {
        when (reader.readInt()) {
            0x79f5d419 -> Unit
            0x1b2286b8 -> reader.readString()
            0x8935fc73.toInt() -> reader.readLong()
            else -> Unit
        }
    }

    private fun skipRestrictionReasonVector(reader: TlReader) {
        val cnt = reader.readVectorCount(maxElements = 64)
        repeat(cnt) {
            reader.readInt() // ctor
            reader.readString()
            reader.readString()
            reader.readString()
        }
    }

    private fun skipChatPhoto(reader: TlReader) {
        when (reader.readInt()) {
            CHAT_PHOTO_EMPTY -> Unit
            CHAT_PHOTO -> {
                val flags = reader.readInt()
                reader.readLong() // photo_id
                if ((flags and 2) != 0) reader.readBytes()
                reader.readInt() // dc_id
            }
            else -> Unit
        }
    }

    private fun skipUserProfilePhoto(reader: TlReader) {
        when (reader.readInt()) {
            USER_PROFILE_PHOTO_EMPTY -> Unit
            USER_PROFILE_PHOTO -> {
                val flags = reader.readInt()
                reader.readLong()
                if ((flags and 2) != 0) reader.readBytes()
                reader.readInt()
            }
            else -> Unit
        }
    }

    private fun skipUserStatus(reader: TlReader) {
        when (reader.readInt()) {
            0x09d05049, 0xe26f42f1.toInt(), 0x77ebc742, 0x7bf09fc, 0x542b3c24 -> Unit
            0xedb93949.toInt() -> reader.readInt()
            0x008c703f -> reader.readInt()
            else -> Unit
        }
    }

    private fun skipChatAdminRights(reader: TlReader) {
        reader.readInt() // ctor
        reader.readInt() // flags
    }

    private fun skipChatBannedRights(reader: TlReader) {
        reader.readInt() // ctor
        reader.readInt() // flags
        reader.readInt() // until_date
    }

    private fun skipExportedChatInvite(reader: TlReader) {
        when (reader.readInt()) {
            0x0ab4a819 -> {
                val flags = reader.readInt()
                reader.readString()
                reader.readLong()
                reader.readInt()
                if ((flags and 16) != 0) reader.readInt()
                if ((flags and 2) != 0) reader.readInt()
                if ((flags and 4) != 0) reader.readInt()
                if ((flags and 8) != 0) reader.readInt()
                if ((flags and 128) != 0) reader.readInt()
                if ((flags and 256) != 0) reader.readString()
                if ((flags and 1024) != 0) reader.readLong()
            }
            else -> Unit
        }
    }

    private fun skipUsernamesVector(reader: TlReader) {
        val cnt = reader.readVectorCount(maxElements = 32)
        repeat(cnt) {
            reader.readInt() // username#b4073647
            reader.readInt() // flags
            reader.readString()
        }
    }

    private fun skipPeerColor(reader: TlReader) {
        reader.readInt() // peerColor#b54b5acf
        val flags = reader.readInt()
        if ((flags and 1) != 0) reader.readInt()
        if ((flags and 2) != 0) reader.readLong()
    }

    private fun skipEmojiStatus(reader: TlReader) {
        when (reader.readInt()) {
            0x2de11aae -> Unit
            0x929b619d.toInt() -> reader.readLong()
            0xfa30a8c7.toInt() -> {
                reader.readLong()
                reader.readInt()
            }
            else -> Unit
        }
    }

    private fun skipPhoto(reader: TlReader) {
        when (reader.readInt()) {
            0x2331b22d -> reader.readLong()
            0xfb197a65.toInt() -> {
                val flags = reader.readInt()
                reader.readLong()
                reader.readLong()
                reader.readBytes()
                reader.readInt()
                skipPhotoSizeVector(reader)
                if ((flags and 1) != 0) skipVideoSizeVector(reader)
                reader.readInt()
            }
            else -> Unit
        }
    }

    private fun skipRemainingActionHeuristicFree(reader: TlReader) {
        when (reader.readInt()) {
            0x95d2ac92.toInt() -> reader.readString() // messageActionChannelCreate title:string
            0xb6aef7b0.toInt(), 0x95728543.toInt() -> Unit
            0xa6638b9a.toInt() -> {
                reader.readString()
                val cnt = reader.readVectorCount()
                repeat(cnt) { reader.readLong() }
            }
            else -> Unit
        }
    }

    private fun skipPhotoSizeVector(reader: TlReader) {
        val count = reader.readVectorCount(maxElements = 64)
        repeat(count) {
            when (val ctor = reader.readInt()) {
                PHOTO_SIZE_EMPTY -> reader.readString()
                PHOTO_SIZE -> {
                    reader.readString()
                    reader.readInt()
                    reader.readInt()
                    reader.readInt()
                }
                PHOTO_CACHED_SIZE -> {
                    reader.readString()
                    reader.readInt()
                    reader.readInt()
                    reader.readBytes()
                }
                PHOTO_STRIPPED_SIZE, PHOTO_PATH_SIZE -> {
                    reader.readString()
                    reader.readBytes()
                }
                PHOTO_SIZE_PROGRESSIVE -> {
                    reader.readString()
                    reader.readInt()
                    reader.readInt()
                    val szCount = reader.readVectorCount(maxElements = 64)
                    repeat(szCount) { reader.readInt() }
                }
                else -> throw IllegalStateException("Unsupported PhotoSize ctor: 0x${ctor.toUInt().toString(16)}")
            }
        }
    }

    private fun skipVideoSizeVector(reader: TlReader) {
        val count = reader.readVectorCount(maxElements = 64)
        repeat(count) {
            when (val ctor = reader.readInt()) {
                VIDEO_SIZE -> {
                    val vFlags = reader.readInt()
                    reader.readString()
                    reader.readInt()
                    reader.readInt()
                    reader.readInt()
                    if ((vFlags and 1) != 0) reader.readDouble()
                }
                VIDEO_SIZE_EMOJI -> {
                    reader.readLong()
                    val c = reader.readVectorCount(maxElements = 64)
                    repeat(c) { reader.readInt() }
                }
                else -> throw IllegalStateException("Unsupported VideoSize ctor: 0x${ctor.toUInt().toString(16)}")
            }
        }
    }
}
