package com.patronhubdevs.securephone.core.common

import com.patronhubdevs.securephone.core.common.codec.BackupSnapshot
import com.patronhubdevs.securephone.core.common.codec.BackupSnapshotCodec
import com.patronhubdevs.securephone.core.common.codec.CodecException
import com.patronhubdevs.securephone.core.common.codec.PayloadCodec
import com.patronhubdevs.securephone.core.common.log.Redactor
import com.patronhubdevs.securephone.core.common.log.SafeLog
import com.patronhubdevs.securephone.core.common.model.BlockedNumber
import com.patronhubdevs.securephone.core.common.model.CallRecord
import com.patronhubdevs.securephone.core.common.model.CallType
import com.patronhubdevs.securephone.core.common.model.Favorite
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CodecTest {
    private fun sample() = BackupSnapshot(
        createdAtMs = 1_700_000_000_000,
        calls = listOf(
            CallRecord(0, "e1", 1_000, 42, CallType.INCOMING, "+14155550123", "Zoë 😀", "lk1", "SIM 1"),
            CallRecord(0, "e2", 2_000, 0, CallType.MISSED, "", null, null, null),
        ),
        blocked = listOf(BlockedNumber(0, "b1", "5551234567", "spam", 5)),
        favorites = listOf(Favorite(0, "f1", "lookup-key", 2, 9)),
    )

    @Test fun snapshotRoundTrips() {
        val s = sample()
        assertEquals(s, BackupSnapshotCodec.decode(BackupSnapshotCodec.encode(s)))
    }
    @Test fun emptySnapshotRoundTrips() {
        val s = BackupSnapshot(1, emptyList(), emptyList(), emptyList())
        assertEquals(s, BackupSnapshotCodec.decode(BackupSnapshotCodec.encode(s)))
    }
    @Test fun truncatedSnapshotRejectedAtEveryLength() {
        val enc = BackupSnapshotCodec.encode(sample())
        for (n in 0 until enc.size) {
            assertThrows(CodecException::class.java) { BackupSnapshotCodec.decode(enc.copyOf(n)) }
        }
    }
    @Test fun trailingBytesRejected() {
        val enc = BackupSnapshotCodec.encode(sample()) + byteArrayOf(0)
        assertThrows(CodecException::class.java) { BackupSnapshotCodec.decode(enc) }
    }
    @Test fun hugeCountDoesNotAllocate() {
        // version=1, created=0, callCount=Int.MAX_VALUE
        val evil = byteArrayOf(1, 0,0,0,0,0,0,0,0, 0x7f, -1, -1, -1)
        assertThrows(CodecException::class.java) { BackupSnapshotCodec.decode(evil) }
    }
    @Test fun unknownVersionRejected() {
        val enc = BackupSnapshotCodec.encode(sample()).also { it[0] = 99 }
        assertThrows(CodecException::class.java) { BackupSnapshotCodec.decode(enc) }
    }
    @Test fun payloadRoundTrips() {
        val c = PayloadCodec.CallPayload("+1555", "Name", null, "SIM", 77)
        assertEquals(c, PayloadCodec.decodeCall(PayloadCodec.encodeCall(c)))
        val b = PayloadCodec.BlockedPayload("555", null, 3)
        assertEquals(b, PayloadCodec.decodeBlocked(PayloadCodec.encodeBlocked(b)))
        val f = PayloadCodec.FavoritePayload("k", 4)
        assertEquals(f, PayloadCodec.decodeFavorite(PayloadCodec.encodeFavorite(f)))
    }
    @Test fun payloadWrongVersionRejected() {
        val enc = PayloadCodec.encodeFavorite(PayloadCodec.FavoritePayload("k", 4)).also { it[0] = 7 }
        assertThrows(CodecException::class.java) { PayloadCodec.decodeFavorite(enc) }
    }
    @Test fun redactorMasksNumbersAndBlobs() {
        val r = Redactor.redact("call from +1 (415) 555-0123 key=deadbeefdeadbeefdeadbeef token QUJDREVGR0hJSktMTU5PUFFSU1RVVldY")
        assertFalse(r.contains("555"))
        assertFalse(r.contains("deadbeef"))
        assertFalse(r.contains("QUJDREVG"))
    }
    @Test fun safeLogRedactsBeforeSinkAndHasNoSinkByDefault() {
        assertNull(SafeLog.sink)
        val seen = mutableListOf<String>()
        SafeLog.sink = com.patronhubdevs.securephone.core.common.log.LogSink { _, _, m -> seen += m }
        try {
            SafeLog.d("T", "dialing 4155550123")
            SafeLog.e("T", "failed", IllegalStateException("secret 999999"))
        } finally { SafeLog.sink = null }
        assertEquals(2, seen.size)
        assertTrue(seen.none { it.contains("4155550123") || it.contains("secret") })
    }
}
