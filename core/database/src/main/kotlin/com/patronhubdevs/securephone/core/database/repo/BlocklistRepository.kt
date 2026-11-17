package com.patronhubdevs.securephone.core.database.repo

import com.patronhubdevs.securephone.core.common.codec.PayloadCodec
import com.patronhubdevs.securephone.core.common.model.BlockedNumber
import com.patronhubdevs.securephone.core.common.phone.EmergencyNumberChecker
import com.patronhubdevs.securephone.core.common.phone.PhoneNumbers
import com.patronhubdevs.securephone.core.crypto.AeadCryptoEngine
import com.patronhubdevs.securephone.core.crypto.BlindIndexer
import com.patronhubdevs.securephone.core.crypto.wipe
import com.patronhubdevs.securephone.core.database.SecurePhoneDatabase
import com.patronhubdevs.securephone.core.database.model.BlockedNumberEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

sealed interface BlockResult {
    data object Added : BlockResult
    data object Duplicate : BlockResult
    data object Invalid : BlockResult
    /** Emergency numbers can never be blocked. */
    data object Emergency : BlockResult
}

@Singleton
class BlocklistRepository @Inject constructor(
    private val db: SecurePhoneDatabase,
    private val engine: AeadCryptoEngine,
    private val blind: BlindIndexer,
    private val emergency: EmergencyNumberChecker,
) {
    private val dao get() = db.blockedNumbers()

    suspend fun add(number: String, label: String?, nowMs: Long = System.currentTimeMillis()): BlockResult =
        insert(BlockedNumber(0, UUID.randomUUID().toString(), number, label?.trim()?.takeIf { it.isNotEmpty() }, nowMs))

    /** Used by restore as well: never overwrites; duplicates (same number or externalId) are reported. */
    suspend fun insert(b: BlockedNumber): BlockResult = withContext(Dispatchers.IO) {
        val key = PhoneNumbers.matchKey(b.number)
        if (!PhoneNumbers.isPlausibleNumber(b.number) || key.length < 3) return@withContext BlockResult.Invalid
        if (emergency.isEmergency(b.number) || emergency.isEmergency(key)) return@withContext BlockResult.Emergency
        val payload = PayloadCodec.encodeBlocked(PayloadCodec.BlockedPayload(b.number, b.label, b.createdAtMs))
        try {
            val env = engine.encrypt(payload, Contexts.blocked(b.externalId))
            val v = engine.keyVersionOf(env)
            val idx = blind.index(v, IndexDomains.BLOCKED_NUMBER, key)
            if (dao.insert(BlockedNumberEntity(0, b.externalId, idx, v, env)) == -1L) BlockResult.Duplicate else BlockResult.Added
        } finally { payload.wipe() }
    }

    /** Hot path for call screening: O(1) indexed lookups, no decryption. Empty/private numbers are never blocked here. */
    suspend fun isBlocked(number: String): Boolean = withContext(Dispatchers.IO) {
        val key = PhoneNumbers.matchKey(number)
        if (key.isEmpty() || emergency.isEmergency(number)) return@withContext false
        blind.allIndexes(IndexDomains.BLOCKED_NUMBER, key).any { dao.findByIndex(it) != null }
    }

    suspend fun list(): Loaded<BlockedNumber> = withContext(Dispatchers.IO) {
        var bad = 0
        val items = dao.all().mapNotNull { decode(it) ?: run { bad++; null } }
        Loaded(items, bad)
    }

    suspend fun remove(id: Long) = withContext(Dispatchers.IO) { dao.delete(id) }
    fun changes(): Flow<Int> = dao.observeCount()

    suspend fun exportAll(): Loaded<BlockedNumber> = list().let { Loaded(it.items.reversed(), it.unreadable) }

    private fun decode(e: BlockedNumberEntity): BlockedNumber? {
        val p = decodeOrNull { engine.decryptUse(e.payload, Contexts.blocked(e.externalId)) { PayloadCodec.decodeBlocked(it) } } ?: return null
        return BlockedNumber(e.id, e.externalId, p.number, p.label, p.createdAtMs)
    }
}
