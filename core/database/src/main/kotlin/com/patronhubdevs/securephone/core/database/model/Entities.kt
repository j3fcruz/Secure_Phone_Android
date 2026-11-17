package com.patronhubdevs.securephone.core.database.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Storage layout principle: everything that identifies a person (number, name, contact key, SIM label,
 * duration, label) lives ONLY inside [payload] (AES-256-GCM, row-bound AAD). Plaintext columns are limited to
 * what ordering/paging/filtering needs: id, external_id (random UUID), timestamp_ms, type, key_version, and
 * keyed blind indexes (HMAC) for equality lookups. See ENCRYPTION_DESIGN.md "Database" for the exact
 * metadata exposure.
 */
@Entity(
    tableName = "call_records",
    indices = [
        Index(value = ["external_id"], unique = true),
        Index(value = ["timestamp_ms", "id"]),
        Index(value = ["type", "timestamp_ms"]),
        Index(value = ["number_index"]),
    ],
)
class CallRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "external_id") val externalId: String,
    @ColumnInfo(name = "timestamp_ms") val timestampMs: Long,
    @ColumnInfo(name = "type") val type: Int,
    @ColumnInfo(name = "number_index", typeAffinity = ColumnInfo.BLOB) val numberIndex: ByteArray?,
    @ColumnInfo(name = "key_version") val keyVersion: Int,
    @ColumnInfo(name = "payload", typeAffinity = ColumnInfo.BLOB) val payload: ByteArray,
)

@Entity(
    tableName = "blocked_numbers",
    indices = [Index(value = ["external_id"], unique = true), Index(value = ["number_index"], unique = true)],
)
class BlockedNumberEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "external_id") val externalId: String,
    @ColumnInfo(name = "number_index", typeAffinity = ColumnInfo.BLOB) val numberIndex: ByteArray,
    @ColumnInfo(name = "key_version") val keyVersion: Int,
    @ColumnInfo(name = "payload", typeAffinity = ColumnInfo.BLOB) val payload: ByteArray,
)

@Entity(
    tableName = "favorites",
    indices = [Index(value = ["external_id"], unique = true), Index(value = ["lookup_index"], unique = true), Index(value = ["position"])],
)
class FavoriteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "external_id") val externalId: String,
    @ColumnInfo(name = "lookup_index", typeAffinity = ColumnInfo.BLOB) val lookupIndex: ByteArray,
    @ColumnInfo(name = "position") val position: Int,
    @ColumnInfo(name = "key_version") val keyVersion: Int,
    @ColumnInfo(name = "payload", typeAffinity = ColumnInfo.BLOB) val payload: ByteArray,
)
