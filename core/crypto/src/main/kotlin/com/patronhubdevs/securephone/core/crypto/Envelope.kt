package com.patronhubdevs.securephone.core.crypto

import java.nio.ByteBuffer

/**
 * Wire format of every encrypted field/blob:
 *
 *   [0]      magic 0xA7
 *   [1]      format version (1)
 *   [2..3]   key version, unsigned 16-bit big-endian
 *   [4]      IV length (12)
 *   [5..]    IV (96-bit, unique per encryption)
 *   [..end]  AES-256-GCM ciphertext || 128-bit tag
 *
 * The header bytes AND a caller-supplied context string are bound as GCM additional authenticated data, so a
 * ciphertext cannot be moved to another row/column/purpose or have its key version rewritten undetected.
 */
internal class Envelope(val formatVersion: Int, val keyVersion: Int, val iv: ByteArray, val body: ByteArray) {
    fun headerBytes(): ByteArray = header(formatVersion, keyVersion, iv)

    fun serialize(): ByteArray =
        ByteBuffer.allocate(5 + iv.size + body.size).put(headerBytes()).put(body).array()

    companion object {
        const val MAGIC = 0xA7.toByte()
        const val FORMAT_V1 = 1
        const val IV_LEN = 12
        const val TAG_LEN = 16
        const val MAX_KEY_VERSION = 0xFFFF
        private const val MIN_TOTAL = 5 + IV_LEN + TAG_LEN

        fun header(formatVersion: Int, keyVersion: Int, iv: ByteArray): ByteArray =
            ByteBuffer.allocate(5 + iv.size)
                .put(MAGIC).put(formatVersion.toByte()).putShort(keyVersion.toShort()).put(iv.size.toByte()).put(iv).array()

        fun parse(data: ByteArray): Envelope {
            if (data.size < MIN_TOTAL || data[0] != MAGIC) throw MalformedEnvelopeException()
            val fmt = data[1].toInt() and 0xFF
            if (fmt != FORMAT_V1) throw UnsupportedFormatException(fmt)
            val keyVersion = ((data[2].toInt() and 0xFF) shl 8) or (data[3].toInt() and 0xFF)
            val ivLen = data[4].toInt() and 0xFF
            if (ivLen != IV_LEN || data.size < 5 + ivLen + TAG_LEN) throw MalformedEnvelopeException()
            return Envelope(fmt, keyVersion, data.copyOfRange(5, 5 + ivLen), data.copyOfRange(5 + ivLen, data.size))
        }
    }
}

/** Length-prefixed context appended to the header to form the full AAD. */
internal fun buildAad(header: ByteArray, context: ByteArray): ByteArray =
    ByteBuffer.allocate(header.size + 4 + context.size).put(header).putInt(context.size).put(context).array()

fun ByteArray.wipe() { fill(0) }
fun CharArray.wipe() { fill('\u0000') }
