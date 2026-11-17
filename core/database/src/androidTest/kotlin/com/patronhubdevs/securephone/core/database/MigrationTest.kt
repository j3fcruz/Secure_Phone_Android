package com.patronhubdevs.securephone.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Schema/migration verification. Requires the exported schema JSON (core/database/schemas/…/1.json), which
 * Room's compiler generates on the FIRST successful build and which MUST be committed. Not run in the authoring
 * sandbox (no Room compiler available there).
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    @get:Rule val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(), SecurePhoneDatabase::class.java, emptyList(), FrameworkSQLiteOpenHelperFactory(),
    )
    private val name = "migration-test.db"

    @Test fun version1CreatesWithExpectedTablesAndIndices() {
        val db = helper.createDatabase(name, 1)
        db.query("SELECT name FROM sqlite_master WHERE type='table'").use { c ->
            val tables = generateSequence { if (c.moveToNext()) c.getString(0) else null }.toSet()
            assertTrue(tables.containsAll(setOf("call_records", "blocked_numbers", "favorites")))
        }
        db.query("SELECT COUNT(*) FROM sqlite_master WHERE type='index' AND name LIKE 'index_%'").use { c -> c.moveToFirst(); assertTrue(c.getInt(0) >= 8) }
        db.close()
    }

    /** Generic "migrate every historical version to the latest" test: becomes meaningful once VERSION > 1. */
    @Test fun migrateAllVersionsToLatest() {
        helper.createDatabase(name, 1).apply {
            execSQL("INSERT INTO call_records (external_id, timestamp_ms, type, number_index, key_version, payload) VALUES ('e', 1, 1, NULL, 1, x'00')")
            close()
        }
        val migrated = helper.runMigrationsAndValidate(name, SecurePhoneDatabase.VERSION, true, *SecurePhoneDatabase.MIGRATIONS)
        migrated.query("SELECT COUNT(*) FROM call_records").use { c -> c.moveToFirst(); assertEquals(1, c.getInt(0)) }   // data survives
        migrated.close()
    }
}
