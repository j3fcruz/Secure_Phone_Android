package com.patronhubdevs.securephone.core.database.repo

import com.patronhubdevs.securephone.core.common.codec.PayloadCodec
import com.patronhubdevs.securephone.core.common.model.Favorite
import com.patronhubdevs.securephone.core.crypto.AeadCryptoEngine
import com.patronhubdevs.securephone.core.crypto.BlindIndexer
import com.patronhubdevs.securephone.core.crypto.wipe
import com.patronhubdevs.securephone.core.database.SecurePhoneDatabase
import com.patronhubdevs.securephone.core.database.model.FavoriteEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Favorites store only a REFERENCE (Contacts Provider lookup key), never a copy of the contact. */
@Singleton
class FavoritesRepository @Inject constructor(
    private val db: SecurePhoneDatabase,
    private val engine: AeadCryptoEngine,
    private val blind: BlindIndexer,
) {
    private val dao get() = db.favorites()

    suspend fun add(lookupKey: String, nowMs: Long = System.currentTimeMillis()): Boolean = withContext(Dispatchers.IO) {
        insert(Favorite(0, UUID.randomUUID().toString(), lookupKey, dao.maxPosition() + 1, nowMs))
    }

    suspend fun insert(f: Favorite): Boolean = withContext(Dispatchers.IO) {
        if (f.contactLookupKey.isBlank()) return@withContext false
        val payload = PayloadCodec.encodeFavorite(PayloadCodec.FavoritePayload(f.contactLookupKey, f.createdAtMs))
        try {
            val env = engine.encrypt(payload, Contexts.favorite(f.externalId))
            val v = engine.keyVersionOf(env)
            val idx = blind.index(v, IndexDomains.FAVORITE_LOOKUP, f.contactLookupKey)
            dao.insert(FavoriteEntity(0, f.externalId, idx, f.position, v, env)) != -1L
        } finally { payload.wipe() }
    }

    suspend fun isFavorite(lookupKey: String): Boolean = withContext(Dispatchers.IO) {
        blind.allIndexes(IndexDomains.FAVORITE_LOOKUP, lookupKey).any { dao.findByIndex(it) != null }
    }

    suspend fun list(): Loaded<Favorite> = withContext(Dispatchers.IO) {
        var bad = 0
        Loaded(dao.all().mapNotNull { decode(it) ?: run { bad++; null } }, bad)
    }

    /** Removes the favorite that references [lookupKey], if any. */
    suspend fun removeByLookupKey(lookupKey: String) = withContext(Dispatchers.IO) {
        blind.allIndexes(IndexDomains.FAVORITE_LOOKUP, lookupKey).forEach { idx -> dao.findByIndex(idx)?.let { dao.delete(it.id) } }
    }

    suspend fun remove(id: Long) = withContext(Dispatchers.IO) { dao.delete(id) }
    fun changes(): Flow<Int> = dao.observeCount()
    suspend fun exportAll(): Loaded<Favorite> = list()

    private fun decode(e: FavoriteEntity): Favorite? {
        val p = decodeOrNull { engine.decryptUse(e.payload, Contexts.favorite(e.externalId)) { PayloadCodec.decodeFavorite(it) } } ?: return null
        return Favorite(e.id, e.externalId, p.lookupKey, e.position, p.createdAtMs)
    }
}
