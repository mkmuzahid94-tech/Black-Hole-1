package com.example.telegram

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.GZIPInputStream

/**
 * Little-endian Type Language (TL) binary serializer and bounds-checked deserializer
 * for Telegram MTProto 2.0.
 */
class TlWriter(initialCapacity: Int = 256) {
    private val out = ByteArrayOutputStream(initialCapacity)

    fun writeInt(value: Int): TlWriter {
        val b = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(value).array()
        out.write(b)
        return this
    }

    fun writeLong(value: Long): TlWriter {
        val b = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putLong(value).array()
        out.write(b)
        return this
    }

    fun writeDouble(value: Double): TlWriter {
        val b = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putDouble(value).array()
        out.write(b)
        return this
    }

    fun writeBool(value: Boolean): TlWriter =
        writeInt(if (value) TL_BOOL_TRUE else TL_BOOL_FALSE)

    fun writeRawBytes(bytes: ByteArray): TlWriter {
        out.write(bytes)
        return this
    }

    fun writeBytes(bytes: ByteArray): TlWriter {
        val len = bytes.size
        val headerSize: Int
        if (len < 254) {
            out.write(len)
            headerSize = 1
        } else {
            out.write(254)
            out.write(len and 0xFF)
            out.write((len ushr 8) and 0xFF)
            out.write((len ushr 16) and 0xFF)
            headerSize = 4
        }
        out.write(bytes)
        val total = headerSize + len
        val padding = (4 - (total % 4)) % 4
        repeat(padding) { out.write(0) }
        return this
    }

    fun writeString(value: String): TlWriter = writeBytes(value.toByteArray(Charsets.UTF_8))

    fun toByteArray(): ByteArray = out.toByteArray()

    companion object {
        const val TL_BOOL_TRUE = 0x997275b5.toInt()
        const val TL_BOOL_FALSE = 0xbc799737.toInt()
        const val TL_VECTOR = 0x1cb5c415
    }
}

class TlReader(private val data: ByteArray) {
    private val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)

    val remaining: Int get() = buf.remaining()
    val position: Int get() = buf.position()

    fun readInt(): Int {
        if (remaining < 4) throw IllegalStateException("Unexpected end of TL buffer reading int at pos $position")
        return buf.int
    }

    fun readLong(): Long {
        if (remaining < 8) throw IllegalStateException("Unexpected end of TL buffer reading long at pos $position")
        return buf.long
    }

    fun readDouble(): Double {
        if (remaining < 8) throw IllegalStateException("Unexpected end of TL buffer reading double at pos $position")
        return buf.double
    }

    fun readBool(): Boolean {
        val ctor = readInt()
        return when (ctor) {
            TlWriter.TL_BOOL_TRUE -> true
            TlWriter.TL_BOOL_FALSE -> false
            else -> throw IllegalStateException("Unexpected Bool constructor: 0x${ctor.toUInt().toString(16)}")
        }
    }

    fun readVectorCount(maxElements: Int = 100_000): Int {
        val vec = readInt()
        if (vec != TlWriter.TL_VECTOR) {
            throw IllegalStateException("Expected TL Vector#1cb5c415, got 0x${vec.toUInt().toString(16)}")
        }
        val count = readInt()
        if (count < 0 || count > maxElements) {
            throw IllegalStateException("Invalid TL vector element count: $count")
        }
        return count
    }

    fun readRawBytes(count: Int): ByteArray {
        if (count < 0 || count > remaining) {
            throw IllegalStateException("Invalid raw byte read length $count (remaining=$remaining)")
        }
        val arr = ByteArray(count)
        buf.get(arr)
        return arr
    }

    fun readBytes(maxLen: Int = 16 * 1024 * 1024): ByteArray {
        if (remaining < 1) throw IllegalStateException("Unexpected end of TL buffer reading bytes length")
        val first = buf.get().toInt() and 0xFF
        val len: Int
        val headerSize: Int
        if (first < 254) {
            len = first
            headerSize = 1
        } else {
            if (remaining < 3) throw IllegalStateException("Truncated extended TL byte header")
            val b1 = buf.get().toInt() and 0xFF
            val b2 = buf.get().toInt() and 0xFF
            val b3 = buf.get().toInt() and 0xFF
            len = b1 or (b2 shl 8) or (b3 shl 16)
            headerSize = 4
        }
        if (len < 0 || len > maxLen || len > remaining) {
            throw IllegalStateException("Invalid TL byte string length $len (remaining=$remaining)")
        }
        val arr = ByteArray(len)
        buf.get(arr)
        val total = headerSize + len
        val padding = (4 - (total % 4)) % 4
        if (padding > 0) {
            if (padding > remaining) {
                throw IllegalStateException("Truncated TL byte padding (need=$padding, remaining=$remaining)")
            }
            buf.position(buf.position() + padding)
        }
        return arr
    }

    fun readString(): String = String(readBytes(maxLen = 2 * 1024 * 1024), Charsets.UTF_8)

    fun readInt128(): ByteArray = readRawBytes(16)

    fun readInt256(): ByteArray = readRawBytes(32)

    companion object {
        const val GZIP_PACKED = 0x3072cfa1

        fun unpackIfGzip(raw: ByteArray): ByteArray {
            if (raw.size < 4) return raw
            val reader = TlReader(raw)
            val ctor = reader.readInt()
            if (ctor != GZIP_PACKED) return raw
            val compressed = reader.readBytes()
            return GZIPInputStream(ByteArrayInputStream(compressed)).use { it.readBytes() }
        }
    }
}
