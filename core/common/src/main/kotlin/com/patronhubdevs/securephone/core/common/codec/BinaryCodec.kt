package com.patronhubdevs.securephone.core.common.codec

import com.patronhubdevs.securephone.core.common.model.BlockedNumber
import com.patronhubdevs.securephone.core.common.model.CallRecord
import com.patronhubdevs.securephone.core.common.model.CallType
import com.patronhubdevs.securephone.core.common.model.Favorite
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

class CodecException(message: String) : Exception(message)

/** Bounded, versioned binary writer/reader used for encrypted row payloads and backup snapshots. */
internal class W {
    val bos = ByteArrayOutputStream()
    private val out = DataOutputStream(bos)
    fun u8(v: Int) = out.writeByte(v)
    fun i32(v: Int) = out.writeInt(v)
    fun i64(v: Long) = out.writeLong(v)
    fun str(s: String?) {
        if (s == null) { u8(0); return }
        val b = s.toByteArray(Charsets.UTF_8)
        require(b.size <= R.MAX_STRING) { "string too long" }
        u8(1); i32(b.size); out.write(b)
    }
    fun bytes(): ByteArray { out.flush(); return bos.toByteArray() }
}

internal class R(data: ByteArray) {
    private val bis = ByteArrayInputStream(data)
    private val inp = DataInputStream(bis)
    fun remaining(): Int = bis.available()
    private inline fun <T> guard(block: () -> T): T =
        try { block() } catch (e: IOException) { throw CodecException("Truncated or malformed data") }
    fun u8(): Int = guard { inp.readUnsignedByte() }
    fun i32(): Int = guard { inp.readInt() }
    fun i64(): Long = guard { inp.readLong() }
    fun str(): String? {
        when (u8()) { 0 -> return null; 1 -> {}; else -> throw CodecException("Bad string flag") }
        val n = i32()
        if (n < 0 || n > MAX_STRING || n > remaining()) throw CodecException("Bad string length")
        val b = ByteArray(n); guard { inp.readFully(b) }
        return String(b, Charsets.UTF_8)
    }
    fun requireStr(): String = str() ?: throw CodecException("Missing required string")
    fun count(minEntryBytes: Int): Int {
        val n = i32()
        if (n < 0 || n > MAX_COUNT || n.toLong() * minEntryBytes > remaining()) throw CodecException("Bad entry count")
        return n
    }
    fun requireEnd() { if (remaining() != 0) throw CodecException("Trailing data") }
    companion object { const val MAX_STRING = 4096; const val MAX_COUNT = 1_000_000 }
}

/** Row payload codecs (the part of a DB row that is encrypted). */
object PayloadCodec {
    private const val V1 = 1

    data class CallPayload(val number: String, val displayName: String?, val lookupKey: String?, val simLabel: String?, val durationSec: Long)
    data class BlockedPayload(val number: String, val label: String?, val createdAtMs: Long)
    data class FavoritePayload(val lookupKey: String, val createdAtMs: Long)

    fun encodeCall(p: CallPayload): ByteArray = W().apply {
        u8(V1); str(p.number); str(p.displayName); str(p.lookupKey); str(p.simLabel); i64(p.durationSec)
    }.bytes()

    fun decodeCall(b: ByteArray): CallPayload = R(b).run {
        if (u8() != V1) throw CodecException("Unsupported payload version")
        CallPayload(requireStr(), str(), str(), str(), i64()).also { requireEnd() }
    }

    fun encodeBlocked(p: BlockedPayload): ByteArray = W().apply { u8(V1); str(p.number); str(p.label); i64(p.createdAtMs) }.bytes()
    fun decodeBlocked(b: ByteArray): BlockedPayload = R(b).run {
        if (u8() != V1) throw CodecException("Unsupported payload version")
        BlockedPayload(requireStr(), str(), i64()).also { requireEnd() }
    }

    fun encodeFavorite(p: FavoritePayload): ByteArray = W().apply { u8(V1); str(p.lookupKey); i64(p.createdAtMs) }.bytes()
    fun decodeFavorite(b: ByteArray): FavoritePayload = R(b).run {
        if (u8() != V1) throw CodecException("Unsupported payload version")
        FavoritePayload(requireStr(), i64()).also { requireEnd() }
    }
}

/** Plaintext snapshot that is encrypted by the backup container (never written to disk unencrypted). */
data class BackupSnapshot(
    val createdAtMs: Long,
    val calls: List<CallRecord>,
    val blocked: List<BlockedNumber>,
    val favorites: List<Favorite>,
)

object BackupSnapshotCodec {
    const val SNAPSHOT_VERSION = 1

    fun encode(s: BackupSnapshot): ByteArray = W().apply {
        u8(SNAPSHOT_VERSION); i64(s.createdAtMs)
        i32(s.calls.size)
        s.calls.forEach { c ->
            str(c.externalId); i64(c.timestampMs); i64(c.durationSec); u8(c.type.code)
            str(c.number); str(c.displayName); str(c.contactLookupKey); str(c.simLabel)
        }
        i32(s.blocked.size)
        s.blocked.forEach { b -> str(b.externalId); str(b.number); str(b.label); i64(b.createdAtMs) }
        i32(s.favorites.size)
        s.favorites.forEach { f -> str(f.externalId); str(f.contactLookupKey); i32(f.position); i64(f.createdAtMs) }
    }.bytes()

    /** Fully validates structure and value ranges; throws [CodecException] on any inconsistency. */
    fun decode(bytes: ByteArray): BackupSnapshot = R(bytes).run {
        val v = u8()
        if (v != SNAPSHOT_VERSION) throw CodecException("Unsupported snapshot version $v")
        val created = i64()
        if (created < 0) throw CodecException("Bad timestamp")
        val calls = List(count(minEntryBytes = 30)) {
            val ext = requireStr(); val ts = i64(); val dur = i64()
            val type = CallType.fromCode(u8()) ?: throw CodecException("Bad call type")
            if (ts < 0 || dur < 0) throw CodecException("Bad call values")
            CallRecord(0, ext, ts, dur, type, requireStr(), str(), str(), str())
        }
        val blocked = List(count(minEntryBytes = 15)) {
            BlockedNumber(0, requireStr(), requireStr(), str(), i64())
        }
        val favs = List(count(minEntryBytes = 15)) {
            Favorite(0, requireStr(), requireStr(), i32(), i64())
        }
        requireEnd()
        BackupSnapshot(created, calls, blocked, favs)
    }
}
