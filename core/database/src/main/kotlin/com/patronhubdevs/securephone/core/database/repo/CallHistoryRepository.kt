package com.patronhubdevs.securephone.core.database.repo

import androidx.room.withTransaction
import com.patronhubdevs.securephone.core.common.codec.PayloadCodec
import com.patronhubdevs.securephone.core.common.model.CallRecord
import com.patronhubdevs.securephone.core.common.model.CallType
import com.patronhubdevs.securephone.core.common.phone.PhoneNumbers
import com.patronhubdevs.securephone.core.crypto.AeadCryptoEngine
import com.patronhubdevs.securephone.core.crypto.BlindIndexer
import com.patronhubdevs.securephone.core.crypto.wipe
import com.patronhubdevs.securephone.core.database.SecurePhoneDatabase
import com.patronhubdevs.securephone.core.database.model.CallRecordEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

data class CallCursor(val timestampMs: Long, val id: Long)
data class CallPage(val items: List<CallRecord>, val next: CallCursor?, val unreadable: Int)

/** Application-private, encrypted call history. NOT the Android system call log (see ARCHITECTURE.md). */
@Singleton
class CallHistoryRepository @Inject constructor(
    private val db: SecurePhoneDatabase,
    private val engine: AeadCryptoEngine,
    private val blind: BlindIndexer,
) {
    private val dao get() = db.callRecords()

    /** @return false when a record with the same externalId already exists (nothing is overwritten). */
    suspend fun add(r: CallRecord): Boolean = withContext(Dispatchers.IO) {
        val payload = PayloadCodec.encodeCall(PayloadCodec.CallPayload(r.number, r.displayName, r.contactLookupKey, r.simLabel, r.durationSec))
        try {
            val env = engine.encrypt(payload, Contexts.call(r.externalId))
            val v = engine.keyVersionOf(env)
            val key = PhoneNumbers.matchKey(r.number)
            val idx = if (key.isEmpty()) null else blind.index(v, IndexDomains.CALL_NUMBER, key)
            dao.insert(CallRecordEntity(0, r.externalId, r.timestampMs, r.type.code, idx, v, env)) != -1L
        } finally { payload.wipe() }
    }

    /**
     * Newest-first page. With a non-blank [query] rows are decrypted in bounded batches and filtered in memory
     * (the database holds no plaintext to search), so cost is proportional to rows scanned, not total rows.
     */
    suspend fun page(type: CallType?, query: String?, cursor: CallCursor?, limit: Int = 50): CallPage = withContext(Dispatchers.IO) {
        val q = query?.trim().orEmpty()
        val out = ArrayList<CallRecord>(limit)
        val batch = if (q.isEmpty()) limit else SCAN_BATCH
        var cur = cursor; var unreadable = 0; var exhausted = false
        while (out.size < limit) {
            val rows = dao.page(type?.code, cur?.timestampMs, cur?.id, batch)
            if (rows.isEmpty()) { exhausted = true; break }
            for (row in rows) {
                cur = CallCursor(row.timestampMs, row.id)
                val rec = decode(row)
                if (rec == null) { unreadable++; continue }
                if (q.isEmpty() || matches(rec, q)) { out += rec; if (out.size >= limit) break }
            }
            if (rows.size < batch && out.size < limit) { exhausted = true; break }
        }
        CallPage(out, if (exhausted) null else cur, unreadable)
    }

    suspend fun forNumber(number: String, limit: Int = 50): List<CallRecord> = withContext(Dispatchers.IO) {
        val key = PhoneNumbers.matchKey(number)
        if (key.isEmpty()) return@withContext emptyList()
        blind.allIndexes(IndexDomains.CALL_NUMBER, key).flatMap { dao.byNumberIndex(it, limit) }
            .sortedByDescending { it.timestampMs }.take(limit).mapNotNull(::decode)
    }

    suspend fun delete(id: Long) = withContext(Dispatchers.IO) { dao.delete(id) }

    /** Deletes all private history and truncates the WAL so deleted pages do not linger. */
    suspend fun clear() = withContext(Dispatchers.IO) {
        db.withTransaction { dao.deleteAll() }
        db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
    }

    fun changes(): Flow<Int> = dao.observeCount()
    suspend fun count(): Int = withContext(Dispatchers.IO) { dao.count() }

    suspend fun exportAll(): Loaded<CallRecord> = withContext(Dispatchers.IO) {
        val items = ArrayList<CallRecord>(); var bad = 0; var after = 0L
        while (true) {
            val rows = dao.batchAfter(after, SCAN_BATCH); if (rows.isEmpty()) break
            rows.forEach { row -> after = row.id; decode(row)?.let(items::add) ?: run { bad++ } }
        }
        Loaded(items, bad)
    }

    suspend fun existingExternalIds(): Set<String> = withContext(Dispatchers.IO) { dao.allExternalIds().toHashSet() }

    private fun decode(row: CallRecordEntity): CallRecord? {
        val type = CallType.fromCode(row.type) ?: return null
        val p = decodeOrNull { engine.decryptUse(row.payload, Contexts.call(row.externalId)) { PayloadCodec.decodeCall(it) } } ?: return null
        return CallRecord(row.id, row.externalId, row.timestampMs, p.durationSec, type, p.number, p.displayName, p.lookupKey, p.simLabel)
    }

    private fun matches(r: CallRecord, q: String): Boolean {
        if (r.displayName?.contains(q, ignoreCase = true) == true) return true
        val qd = PhoneNumbers.digitsOnly(q)
        return qd.isNotEmpty() && PhoneNumbers.digitsOnly(r.number).contains(qd)
    }

    private companion object { const val SCAN_BATCH = 200 }
}
