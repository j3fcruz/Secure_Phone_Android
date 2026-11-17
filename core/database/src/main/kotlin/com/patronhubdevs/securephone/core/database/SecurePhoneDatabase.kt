package com.patronhubdevs.securephone.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.patronhubdevs.securephone.core.database.dao.BlockedNumberDao
import com.patronhubdevs.securephone.core.database.dao.CallRecordDao
import com.patronhubdevs.securephone.core.database.dao.FavoriteDao
import com.patronhubdevs.securephone.core.database.model.BlockedNumberEntity
import com.patronhubdevs.securephone.core.database.model.CallRecordEntity
import com.patronhubdevs.securephone.core.database.model.FavoriteEntity

@Database(
    entities = [CallRecordEntity::class, BlockedNumberEntity::class, FavoriteEntity::class],
    version = SecurePhoneDatabase.VERSION,
    exportSchema = true,
)
abstract class SecurePhoneDatabase : RoomDatabase() {
    abstract fun callRecords(): CallRecordDao
    abstract fun blockedNumbers(): BlockedNumberDao
    abstract fun favorites(): FavoriteDao

    companion object {
        const val VERSION = 1
        const val NAME = "securephone.db"

        /**
         * Explicit, additive migrations only. There is deliberately NO fallbackToDestructiveMigration():
         * a missing migration must fail loudly instead of silently deleting a user's data.
         * When VERSION is bumped, add the Migration here AND keep the exported schema JSON (schemas/) so
         * MigrationTest (androidTest) can verify it.
         */
        val MIGRATIONS: Array<Migration> = emptyArray()

        fun build(context: Context): SecurePhoneDatabase =
            Room.databaseBuilder(context, SecurePhoneDatabase::class.java, NAME)
                .addMigrations(*MIGRATIONS)
                .addCallback(object : Callback() {
                    override fun onOpen(db: SupportSQLiteDatabase) {
                        // Overwrite deleted content with zeros so deleted records do not linger in free pages.
                        db.query("PRAGMA secure_delete = ON").use { it.moveToFirst() }   // a PRAGMA only runs once the cursor is stepped
                    }
                })
                .build()
    }
}
