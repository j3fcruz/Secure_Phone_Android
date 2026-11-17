package com.patronhubdevs.securephone.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.patronhubdevs.securephone.core.common.phone.EmergencyNumberChecker
import com.patronhubdevs.securephone.core.crypto.AeadCryptoEngine
import com.patronhubdevs.securephone.core.crypto.AuthThrottle
import com.patronhubdevs.securephone.core.crypto.BlindIndexer
import com.patronhubdevs.securephone.core.crypto.InMemoryBlobStore
import com.patronhubdevs.securephone.core.crypto.InMemoryKeyMaterialProvider
import com.patronhubdevs.securephone.core.crypto.JvmClock
import com.patronhubdevs.securephone.core.crypto.PinAuthenticator
import com.patronhubdevs.securephone.core.crypto.PinHasher
import com.patronhubdevs.securephone.core.database.repo.BackupService
import com.patronhubdevs.securephone.core.database.repo.BlocklistRepository
import com.patronhubdevs.securephone.core.database.repo.CallHistoryRepository
import com.patronhubdevs.securephone.core.database.repo.FavoritesRepository
import com.patronhubdevs.securephone.core.database.repo.KeyMigrationService

/** Real Room + real SQLite on device; software key provider so the logic is testable without Keystore state. */
class Fixture(val file: String? = null) {
    val context: Context = ApplicationProvider.getApplicationContext()
    val keys = InMemoryKeyMaterialProvider()
    val engine = AeadCryptoEngine(keys)
    val blind = BlindIndexer(keys)
    val store = InMemoryBlobStore()
    val db: SecurePhoneDatabase = if (file == null)
        Room.inMemoryDatabaseBuilder(context, SecurePhoneDatabase::class.java).build()
    else Room.databaseBuilder(context, SecurePhoneDatabase::class.java, file).build()
    val emergency = EmergencyNumberChecker { it.filter(Char::isDigit).let { d -> d == "911" || d == "112" || d == "999" } }
    val calls = CallHistoryRepository(db, engine, blind)
    val blocklist = BlocklistRepository(db, engine, blind, emergency)
    val favorites = FavoritesRepository(db, engine, blind)
    val throttle = AuthThrottle(engine, store, JvmClock())
    val pin = PinAuthenticator(engine, store, PinHasher(com.patronhubdevs.securephone.core.crypto.KdfParams(iterations = 10_000)), throttle)
    val migration = KeyMigrationService(db, keys, engine, blind, pin, throttle)
    val backup = BackupService(db, calls, blocklist, favorites)
    fun close() = db.close()
}
