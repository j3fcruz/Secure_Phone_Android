package com.patronhubdevs.securephone.core.crypto

import com.patronhubdevs.securephone.core.common.codec.BackupSnapshot
import com.patronhubdevs.securephone.core.common.codec.BackupSnapshotCodec
import com.patronhubdevs.securephone.core.common.model.CallRecord
import com.patronhubdevs.securephone.core.common.model.CallType
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {
    private val codec = BackupCodec()
    private val password = "correct horse battery staple"
    private val data = "secret call log: +14155550123 Alice".toByteArray()
    private fun sealed(p: String = password) = codec.seal(data, p.toCharArray(), FAST_BACKUP)

    @Test fun roundTrip() = assertArrayEquals(data, codec.open(sealed(), password.toCharArray()))

    @Test fun fileHasMagicVersionAndNoPlaintext() {
        val f = sealed()
        assertEquals("PSPB", String(f, 0, 4)); assertEquals(1, f[4].toInt())
        val s = String(f, Charsets.ISO_8859_1)
        assertFalse(s.contains("4155550123") || s.contains("Alice"))
    }
    @Test fun twoBackupsOfSameDataDiffer() = assertFalse(sealed().contentEquals(sealed()))

    @Test fun wrongPasswordIsReportedAsWrongPassword() {
        assertThrows(BackupException.WrongPassword::class.java) { codec.open(sealed(), "incorrect horse battery staple".toCharArray()) }
    }
    @Test fun weakPasswordRejectedOnSeal() {
        assertThrows(BackupException.WeakPassword::class.java) { codec.seal(data, "short".toCharArray(), FAST_BACKUP) }
    }
    @Test fun bodyTamperingIsReportedAsCorrupted() {
        val f = sealed(); f[f.size - 20] = (f[f.size - 20].toInt() xor 1).toByte()
        assertThrows(BackupException.Corrupted::class.java) { codec.open(f, password.toCharArray()) }
    }
    @Test fun tagTamperingIsReportedAsCorrupted() {
        val f = sealed(); f[f.size - 1] = (f[f.size - 1].toInt() xor 1).toByte()
        assertThrows(BackupException.Corrupted::class.java) { codec.open(f, password.toCharArray()) }
    }
    @Test fun headerTamperingNeverYieldsPlaintext() {
        val f = sealed()
        // Flip every bit of the header region (everything before the ciphertext length field).
        val headerEnd = 4 + 1 + 1 + 4 + 1 + 32 + 1 + 12 + 32
        for (i in 0 until headerEnd) {
            val t = f.copyOf(); t[i] = (t[i].toInt() xor 0x01).toByte()
            val ex = runCatching { codec.open(t, password.toCharArray()) }.exceptionOrNull()
            assertTrue("header byte $i accepted: $ex", ex is BackupException)
        }
    }
    @Test fun truncationAtEveryLengthIsRejected() {
        val f = sealed()
        for (n in 0 until f.size) {
            val ex = runCatching { codec.open(f.copyOf(n), password.toCharArray()) }.exceptionOrNull()
            assertTrue("truncated to $n accepted: $ex", ex is BackupException)
        }
    }
    @Test fun appendedBytesRejected() {
        assertThrows(BackupException::class.java) { codec.open(sealed() + byteArrayOf(1, 2, 3), password.toCharArray()) }
    }
    @Test fun notABackupRejected() {
        assertThrows(BackupException.NotABackup::class.java) { codec.open("hello world, definitely not a backup".toByteArray(), password.toCharArray()) }
        assertThrows(BackupException.NotABackup::class.java) { codec.open(ByteArray(0), password.toCharArray()) }
    }
    @Test fun futureVersionRejectedWithVersionNumber() {
        val f = sealed(); f[4] = 7
        val ex = assertThrows(BackupException.UnsupportedVersion::class.java) { codec.open(f, password.toCharArray()) }
        assertEquals(7, ex.version)
    }
    @Test fun absurdIterationCountRejectedBeforeDerivation() {
        val f = sealed(); f[6] = 0x7f                          // iterations high byte -> ~2 billion
        val t0 = System.nanoTime()
        assertThrows(BackupException.InvalidParameters::class.java) { codec.open(f, password.toCharArray()) }
        assertTrue("must fail fast, not derive", (System.nanoTime() - t0) < 1_000_000_000L)
    }
    @Test fun tooLowIterationCountRejected() {
        assertThrows(BackupException.InvalidParameters::class.java) {
            codec.seal(data, password.toCharArray(), BackupKdfParams(iterations = 1_000))
        }
    }
    @Test fun passwordIsWipedAfterUse() {
        val p = password.toCharArray(); codec.seal(data, p, FAST_BACKUP)
        assertTrue(p.all { it == '\u0000' })
    }
    @Test fun unicodePasswordRoundTripsRegardlessOfNormalisationForm() {
        val composed = "p\u00e4ssw\u00f6rd-\u00fcber-sicher"
        val decomposed = "pa\u0308sswo\u0308rd-u\u0308ber-sicher"
        val f = codec.seal(data, composed.toCharArray(), FAST_BACKUP)
        assertArrayEquals(data, codec.open(f, decomposed.toCharArray()))
    }
    @Test fun progressStagesAreReportedInOrder() {
        val seen = mutableListOf<BackupStage>()
        val f = codec.seal(data, password.toCharArray(), FAST_BACKUP) { seen += it }
        assertEquals(listOf(BackupStage.DERIVING_KEY, BackupStage.ENCRYPTING, BackupStage.DONE), seen)
        seen.clear(); codec.open(f, password.toCharArray()) { seen += it }
        assertEquals(listOf(BackupStage.DERIVING_KEY, BackupStage.VERIFYING_PASSWORD, BackupStage.DECRYPTING, BackupStage.DONE), seen)
    }
    @Test fun snapshotSurvivesFullBackupPipeline() {
        val snap = BackupSnapshot(1, listOf(CallRecord(0, "e1", 5, 9, CallType.MISSED, "+155501", "Bob", null, null)), emptyList(), emptyList())
        val f = codec.seal(BackupSnapshotCodec.encode(snap), password.toCharArray(), FAST_BACKUP)
        assertEquals(snap, BackupSnapshotCodec.decode(codec.open(f, password.toCharArray())))
    }
    @Test fun productionDefaultParametersWork() {
        val f = codec.seal(data, password.toCharArray())          // 600k iterations
        assertArrayEquals(data, codec.open(f, password.toCharArray()))
    }
}
