package com.patronhubdevs.securephone.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.patronhubdevs.securephone.core.common.model.CallRecord
import com.patronhubdevs.securephone.core.common.model.CallType
import com.patronhubdevs.securephone.core.crypto.BackupException
import com.patronhubdevs.securephone.core.crypto.BackupKdfParams
import com.patronhubdevs.securephone.core.database.repo.BlockResult
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

/** DEVICE/EMULATOR tests (not run in the authoring sandbox). */
@RunWith(AndroidJUnit4::class)
class EncryptedDatabaseTest {
    private val dbName = "enc-test.db"
    private lateinit var f: Fixture

    @Before fun setUp() { Fixture(dbName).also { it.context.deleteDatabase(dbName); it.close() }; f = Fixture(dbName) }
    @After fun tearDown() { f.close(); f.context.deleteDatabase(dbName) }

    private fun rec(i: Int, number: String = "+1415555012$i", name: String? = "Alice$i", type: CallType = CallType.INCOMING) =
        CallRecord(0, "ext-$i", 1_000L + i, 30, type, number, name, "lk$i", "SIM 1")

    @Test fun rawDatabaseBytesContainNoPlaintext() = runBlocking {
        f.calls.add(rec(1)); f.blocklist.add("+19995550000", "SpamCorp Label"); f.favorites.add("contact-lookup-key-xyz")
        f.db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        f.close()
        val dir = f.context.getDatabasePath(dbName).parentFile!!
        val all = dir.listFiles { x -> x.name.startsWith(dbName) }!!.joinToString("") { String(it.readBytes(), Charsets.ISO_8859_1) }
        for (secret in listOf("4155550121", "Alice1", "SpamCorp", "9995550000", "contact-lookup-key-xyz", "SIM 1", "lk1"))
            assertFalse("plaintext '$secret' found in database files", all.contains(secret))
        f = Fixture(dbName)
    }

    @Test fun roundTripThroughRepositories() = runBlocking {
        assertTrue(f.calls.add(rec(1)))
        val page = f.calls.page(null, null, null, 10)
        assertEquals(1, page.items.size); assertEquals("+14155550121", page.items[0].number); assertEquals("Alice1", page.items[0].displayName)
    }

    @Test fun duplicateExternalIdIsIgnoredNotOverwritten() = runBlocking {
        assertTrue(f.calls.add(rec(1))); assertFalse(f.calls.add(rec(1, name = "Changed")))
        assertEquals("Alice1", f.calls.page(null, null, null, 10).items.single().displayName)
    }

    @Test fun paginationIsStableAndComplete() = runBlocking {
        repeat(120) { f.calls.add(rec(it)) }
        val seen = HashSet<String>(); var cur: com.patronhubdevs.securephone.core.database.repo.CallCursor? = null
        do { val p = f.calls.page(null, null, cur, 50); p.items.forEach { assertTrue(seen.add(it.externalId)) }; cur = p.next } while (cur != null)
        assertEquals(120, seen.size)
    }

    @Test fun typeFilterAndSearchWorkOverEncryptedRows() = runBlocking {
        f.calls.add(rec(1, type = CallType.MISSED)); f.calls.add(rec(2, name = "Bob")); f.calls.add(rec(3, number = "+442071234567", name = null))
        assertEquals(1, f.calls.page(CallType.MISSED, null, null, 10).items.size)
        assertEquals("Bob", f.calls.page(null, "bo", null, 10).items.single().displayName)
        assertEquals(1, f.calls.page(null, "2071234", null, 10).items.size)
    }

    @Test fun rowSwapAttackIsDetected() = runBlocking {
        f.calls.add(rec(1)); f.calls.add(rec(2))
        val dao = f.db.callRecords(); val rows = dao.page(null, null, null, 10)
        val a = rows.first { it.externalId == "ext-1" }; val b = rows.first { it.externalId == "ext-2" }
        // Attacker copies row 1's ciphertext into row 2: AAD binds externalId, so row 2 becomes unreadable.
        dao.update(com.patronhubdevs.securephone.core.database.model.CallRecordEntity(b.id, b.externalId, b.timestampMs, b.type, b.numberIndex, b.keyVersion, a.payload))
        val page = f.calls.page(null, null, null, 10)
        assertEquals(1, page.items.size); assertEquals(1, page.unreadable)
    }

    @Test fun deleteAndClear() = runBlocking {
        repeat(3) { f.calls.add(rec(it)) }
        f.calls.delete(f.calls.page(null, null, null, 10).items.first().id)
        assertEquals(2, f.calls.count()); f.calls.clear(); assertEquals(0, f.calls.count())
    }

    @Test fun blocklistLookupWithoutDecryptionAndEmergencyProtection() = runBlocking {
        assertEquals(BlockResult.Added, f.blocklist.add("(415) 555-0123", "x"))
        assertTrue(f.blocklist.isBlocked("+1 415 555 0123"))          // format-insensitive
        assertFalse(f.blocklist.isBlocked("+1 415 555 0124"))
        assertEquals(BlockResult.Duplicate, f.blocklist.add("+14155550123", null))
        assertEquals(BlockResult.Emergency, f.blocklist.add("911", null))
        assertEquals(BlockResult.Invalid, f.blocklist.add("12", null))
        assertFalse(f.blocklist.isBlocked(""))                          // private callers never matched
        f.blocklist.remove(f.blocklist.list().items.single().id); assertFalse(f.blocklist.isBlocked("+14155550123"))
    }

    @Test fun keyRotationMigratesEverythingAndBlocklistStillMatches() = runBlocking {
        f.calls.add(rec(1)); f.blocklist.add("+14155550123", "x"); f.favorites.add("fav-1")
        f.pin.setPin("482915".toCharArray())
        val report = f.migration.rotate()
        assertEquals(0, report.failed); assertEquals(listOf(1), report.retiredVersions)
        assertEquals(listOf(2), f.keys.availableVersions())
        assertEquals("+14155550121", f.calls.page(null, null, null, 5).items.single().number)
        assertTrue(f.blocklist.isBlocked("+14155550123")); assertTrue(f.favorites.isFavorite("fav-1"))
        assertEquals(com.patronhubdevs.securephone.core.crypto.AuthResult.Success, f.pin.authenticate("482915".toCharArray()))
    }

    @Test fun oldKeysAreKeptWhenSomeRowCannotBeMigrated() = runBlocking {
        f.calls.add(rec(1)); f.calls.add(rec(2))
        val dao = f.db.callRecords(); val r = dao.page(null, null, null, 1).first()
        dao.update(com.patronhubdevs.securephone.core.database.model.CallRecordEntity(r.id, r.externalId, r.timestampMs, r.type, r.numberIndex, r.keyVersion, ByteArray(40)))
        val report = f.migration.rotate()
        assertTrue(report.failed > 0); assertTrue(report.retiredVersions.isEmpty()); assertEquals(listOf(1, 2), f.keys.availableVersions())
    }

    @Test fun backupRestoreRoundTripIntoEmptyDatabase() = runBlocking {
        f.calls.add(rec(1)); f.blocklist.add("+14155550123", "x"); f.favorites.add("fav-1")
        val out = ByteArrayOutputStream()
        val rep = f.backup.export("a long enough password".toCharArray(), out)
        assertEquals(1, rep.calls); assertEquals(1, rep.blocked); assertEquals(1, rep.favorites)
        val s = String(out.toByteArray(), Charsets.ISO_8859_1); assertFalse(s.contains("4155550121") || s.contains("Alice1"))
        f.calls.clear(); f.blocklist.list().items.forEach { f.blocklist.remove(it.id) }; f.favorites.list().items.forEach { f.favorites.remove(it.id) }
        val r = f.backup.restore(ByteArrayInputStream(out.toByteArray()), "a long enough password".toCharArray())
        assertEquals(1, r.callsAdded); assertEquals(1, r.blockedAdded); assertEquals(1, r.favoritesAdded)
        assertTrue(f.blocklist.isBlocked("+14155550123"))
    }

    @Test fun restoreMergesAndNeverOverwritesExistingData() = runBlocking {
        f.calls.add(rec(1, name = "Local edit"))
        val out = ByteArrayOutputStream(); f.calls.add(rec(2)); f.backup.export("a long enough password".toCharArray(), out)
        val r = f.backup.restore(ByteArrayInputStream(out.toByteArray()), "a long enough password".toCharArray())
        assertEquals(0, r.callsAdded); assertEquals(2, r.callsSkipped)
        assertEquals("Local edit", f.calls.page(null, null, null, 10).items.first { it.externalId == "ext-1" }.displayName)
    }

    @Test fun wrongPasswordAndCorruptBackupsAreRejectedWithoutChangingData() = runBlocking {
        f.calls.add(rec(1)); val out = ByteArrayOutputStream(); f.backup.export("a long enough password".toCharArray(), out)
        val bytes = out.toByteArray(); f.calls.clear()
        assertThrows(BackupException.WrongPassword::class.java) { runBlocking { f.backup.restore(ByteArrayInputStream(bytes), "some other long password".toCharArray()) } }
        val bad = bytes.copyOf().also { it[it.size - 3] = (it[it.size - 3].toInt() xor 1).toByte() }
        assertThrows(BackupException.Corrupted::class.java) { runBlocking { f.backup.restore(ByteArrayInputStream(bad), "a long enough password".toCharArray()) } }
        assertEquals(0, f.calls.count())
    }
}
