package com.patronhubdevs.securephone.core.database.repo

import androidx.room.withTransaction
import com.patronhubdevs.securephone.core.common.codec.PayloadCodec
import com.patronhubdevs.securephone.core.common.phone.PhoneNumbers
import com.patronhubdevs.securephone.core.crypto.AeadCryptoEngine
import com.patronhubdevs.securephone.core.crypto.AuthThrottle
import com.patronhubdevs.securephone.core.crypto.BlindIndexer
import com.patronhubdevs.securephone.core.crypto.KeyMaterialProvider
import com.patronhubdevs.securephone.core.crypto.PinAuthenticator
import com.patronhubdevs.securephone.core.database.SecurePhoneDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class MigrationReport(val migrated: Int, val failed: Int, val retiredVersions: List<Int>, val oldKeysRemainBecause: String?)

/**
 * Key rotation: create version N+1, re-encrypt every row (payload AND blind index) plus the PIN verifier and
 * throttle state under it, and ONLY THEN retire older keys. If anything fails to migrate, old keys are kept so
 * no data is ever stranded. Idempotent and resumable: re-running continues where it stopped.
 */
@Singleton
class KeyMigrationService @Inject constructor(
    private val db: SecurePhoneDatabase,
    private val keys: KeyMaterialProvider,
    private val engine: AeadCryptoEngine,
    private val blind: BlindIndexer,
    private val pin: PinAuthenticator,
    private val throttle: AuthThrottle,
) {
    private val mutex = Mutex()

    suspend fun rotate(): MigrationReport = mutex.withLock { keys.createNextVersion(); migrateLocked() }

    /** Migrates to the current version without creating a new one (e.g. resuming an interrupted rotation). */
    suspend fun migrate(): MigrationReport = mutex.withLock { migrateLocked() }

    private suspend fun migrateLocked(): MigrationReport = withContext(Dispatchers.IO) {
        val current = keys.currentVersion()
        var migrated = 0; var failed = 0

        var after = 0L
        while (true) {
            val rows = db.callRecords().batchAfter(after, BATCH); if (rows.isEmpty()) break
            db.withTransaction {
                for (r in rows) {
                    after = r.id
                    if (r.keyVersion == current) continue
                    try {
                        val ctx = Contexts.call(r.externalId)
                        val plain = engine.decrypt(r.payload, ctx)
                        try {
                            val number = PayloadCodec.decodeCall(plain).number
                            val env = engine.encrypt(plain, ctx); val v = engine.keyVersionOf(env)
                            val key = PhoneNumbers.matchKey(number)
                            val idx = if (key.isEmpty()) null else blind.index(v, IndexDomains.CALL_NUMBER, key)
                            db.callRecords().update(com.patronhubdevs.securephone.core.database.model.CallRecordEntity(r.id, r.externalId, r.timestampMs, r.type, idx, v, env))
                            migrated++
                        } finally { plain.fill(0) }
                    } catch (e: Exception) { failed++ }
                }
            }
        }

        after = 0L
        while (true) {
            val rows = db.blockedNumbers().batchAfter(after, BATCH); if (rows.isEmpty()) break
            db.withTransaction {
                for (r in rows) {
                    after = r.id
                    if (r.keyVersion == current) continue
                    try {
                        val ctx = Contexts.blocked(r.externalId)
                        val plain = engine.decrypt(r.payload, ctx)
                        try {
                            val key = PhoneNumbers.matchKey(PayloadCodec.decodeBlocked(plain).number)
                            val env = engine.encrypt(plain, ctx); val v = engine.keyVersionOf(env)
                            db.blockedNumbers().update(com.patronhubdevs.securephone.core.database.model.BlockedNumberEntity(r.id, r.externalId, blind.index(v, IndexDomains.BLOCKED_NUMBER, key), v, env))
                            migrated++
                        } finally { plain.fill(0) }
                    } catch (e: Exception) { failed++ }
                }
            }
        }

        after = 0L
        while (true) {
            val rows = db.favorites().batchAfter(after, BATCH); if (rows.isEmpty()) break
            db.withTransaction {
                for (r in rows) {
                    after = r.id
                    if (r.keyVersion == current) continue
                    try {
                        val ctx = Contexts.favorite(r.externalId)
                        val plain = engine.decrypt(r.payload, ctx)
                        try {
                            val lk = PayloadCodec.decodeFavorite(plain).lookupKey
                            val env = engine.encrypt(plain, ctx); val v = engine.keyVersionOf(env)
                            db.favorites().update(com.patronhubdevs.securephone.core.database.model.FavoriteEntity(r.id, r.externalId, blind.index(v, IndexDomains.FAVORITE_LOOKUP, lk), r.position, v, env))
                            migrated++
                        } finally { plain.fill(0) }
                    } catch (e: Exception) { failed++ }
                }
            }
        }

        if (!pin.migrateToCurrentKey()) failed++
        if (!throttle.migrateToCurrentKey()) failed++

        val remainingOld = db.callRecords().countOlderThan(current) + db.blockedNumbers().countOlderThan(current) + db.favorites().countOlderThan(current)
        val older = keys.availableVersions().filter { it < current }
        if (failed == 0 && remainingOld == 0) {
            older.forEach(keys::retireVersion)
            MigrationReport(migrated, 0, older, null)
        } else {
            MigrationReport(migrated, failed, emptyList(), "Some records could not be migrated; older keys were kept")
        }
    }

    private companion object { const val BATCH = 200 }
}
