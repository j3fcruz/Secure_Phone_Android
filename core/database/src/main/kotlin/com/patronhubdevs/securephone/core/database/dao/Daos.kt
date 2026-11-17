package com.patronhubdevs.securephone.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.patronhubdevs.securephone.core.database.model.BlockedNumberEntity
import com.patronhubdevs.securephone.core.database.model.CallRecordEntity
import com.patronhubdevs.securephone.core.database.model.FavoriteEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CallRecordDao {
    /** Returns -1 when ignored because external_id already exists. */
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(e: CallRecordEntity): Long
    @Update suspend fun update(e: CallRecordEntity)

    /** Keyset pagination (stable under inserts): newest first, optional type filter. */
    @Query(
        """SELECT * FROM call_records
           WHERE (:type IS NULL OR type = :type)
             AND (:beforeTs IS NULL OR timestamp_ms < :beforeTs OR (timestamp_ms = :beforeTs AND id < :beforeId))
           ORDER BY timestamp_ms DESC, id DESC LIMIT :limit"""
    )
    suspend fun page(type: Int?, beforeTs: Long?, beforeId: Long?, limit: Int): List<CallRecordEntity>

    @Query("SELECT * FROM call_records WHERE number_index = :index ORDER BY timestamp_ms DESC, id DESC LIMIT :limit")
    suspend fun byNumberIndex(index: ByteArray, limit: Int): List<CallRecordEntity>

    @Query("SELECT * FROM call_records WHERE id > :afterId ORDER BY id LIMIT :limit")
    suspend fun batchAfter(afterId: Long, limit: Int): List<CallRecordEntity>

    @Query("SELECT external_id FROM call_records") suspend fun allExternalIds(): List<String>
    @Query("SELECT COUNT(*) FROM call_records") suspend fun count(): Int
    @Query("SELECT COUNT(*) FROM call_records WHERE key_version < :version") suspend fun countOlderThan(version: Int): Int
    @Query("SELECT COUNT(*) FROM call_records") fun observeCount(): Flow<Int>
    @Query("DELETE FROM call_records WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM call_records") suspend fun deleteAll()
}

@Dao
interface BlockedNumberDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(e: BlockedNumberEntity): Long
    @Update suspend fun update(e: BlockedNumberEntity)
    @Query("SELECT * FROM blocked_numbers WHERE number_index = :index LIMIT 1") suspend fun findByIndex(index: ByteArray): BlockedNumberEntity?
    @Query("SELECT * FROM blocked_numbers ORDER BY id DESC") suspend fun all(): List<BlockedNumberEntity>
    @Query("SELECT * FROM blocked_numbers WHERE id > :afterId ORDER BY id LIMIT :limit") suspend fun batchAfter(afterId: Long, limit: Int): List<BlockedNumberEntity>
    @Query("SELECT external_id FROM blocked_numbers") suspend fun allExternalIds(): List<String>
    @Query("SELECT COUNT(*) FROM blocked_numbers WHERE key_version < :version") suspend fun countOlderThan(version: Int): Int
    @Query("SELECT COUNT(*) FROM blocked_numbers") fun observeCount(): Flow<Int>
    @Query("DELETE FROM blocked_numbers WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM blocked_numbers") suspend fun deleteAll()
}

@Dao
interface FavoriteDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(e: FavoriteEntity): Long
    @Update suspend fun update(e: FavoriteEntity)
    @Query("SELECT * FROM favorites ORDER BY position, id") suspend fun all(): List<FavoriteEntity>
    @Query("SELECT * FROM favorites WHERE lookup_index = :index LIMIT 1") suspend fun findByIndex(index: ByteArray): FavoriteEntity?
    @Query("SELECT * FROM favorites WHERE id > :afterId ORDER BY id LIMIT :limit") suspend fun batchAfter(afterId: Long, limit: Int): List<FavoriteEntity>
    @Query("SELECT external_id FROM favorites") suspend fun allExternalIds(): List<String>
    @Query("SELECT COALESCE(MAX(position), -1) FROM favorites") suspend fun maxPosition(): Int
    @Query("SELECT COUNT(*) FROM favorites WHERE key_version < :version") suspend fun countOlderThan(version: Int): Int
    @Query("SELECT COUNT(*) FROM favorites") fun observeCount(): Flow<Int>
    @Query("DELETE FROM favorites WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM favorites") suspend fun deleteAll()
}
