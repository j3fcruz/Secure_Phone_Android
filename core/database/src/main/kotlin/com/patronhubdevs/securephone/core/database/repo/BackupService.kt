package com.patronhubdevs.securephone.core.database.repo

import androidx.room.withTransaction
import com.patronhubdevs.securephone.core.common.codec.BackupSnapshot
import com.patronhubdevs.securephone.core.common.codec.BackupSnapshotCodec
import com.patronhubdevs.securephone.core.common.codec.CodecException
import com.patronhubdevs.securephone.core.crypto.BackupCodec
import com.patronhubdevs.securephone.core.crypto.BackupException
import com.patronhubdevs.securephone.core.crypto.BackupStage
import com.patronhubdevs.securephone.core.crypto.wipe
import com.patronhubdevs.securephone.core.database.SecurePhoneDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton

data class ExportReport(val calls: Int, val blocked: Int, val favorites: Int, val unreadableSkipped: Int)
data class RestoreReport(
    val callsAdded: Int, val callsSkipped: Int,
    val blockedAdded: Int, val blockedSkipped: Int,
    val favoritesAdded: Int, val favoritesSkipped: Int,
)

/**
 * Encrypted export/restore. The plaintext snapshot exists only in memory and is wiped after sealing.
 * Restore is a MERGE inside one transaction: existing rows are never overwritten or deleted, rows already
 * present (same externalId, or same blocked number/favorite) are skipped, and any failure rolls back everything.
 */
@Singleton
class BackupService @Inject constructor(
    private val db: SecurePhoneDatabase,
    private val calls: CallHistoryRepository,
    private val blocklist: BlocklistRepository,
    private val favorites: FavoritesRepository,
) {
    private val codec = BackupCodec()

    /** @throws BackupException.WeakPassword if the password is too short. Always wipes [password]. */
    suspend fun export(password: CharArray, out: OutputStream, progress: (BackupStage) -> Unit = {}): ExportReport =
        withContext(Dispatchers.Default) {
            val c = calls.exportAll(); val b = blocklist.exportAll(); val f = favorites.exportAll()
            val snapshot = BackupSnapshot(System.currentTimeMillis(), c.items, b.items, f.items)
            val plain = BackupSnapshotCodec.encode(snapshot)
            try {
                val sealed = codec.seal(plain, password, progress = progress)
                withContext(Dispatchers.IO) { out.write(sealed); out.flush() }
            } finally { plain.wipe() }
            ExportReport(c.items.size, b.items.size, f.items.size, c.unreadable + b.unreadable + f.unreadable)
        }

    /**
     * @throws BackupException for wrong password, corruption, unsupported version, oversize input.
     * Always wipes [password].
     */
    suspend fun restore(input: InputStream, password: CharArray, progress: (BackupStage) -> Unit = {}): RestoreReport =
        withContext(Dispatchers.Default) {
            val file = try { readBounded(input) } catch (e: BackupException) { password.wipe(); throw e }
            val plain = codec.open(file, password, progress)
            val snapshot = try { BackupSnapshotCodec.decode(plain) }
                catch (e: CodecException) { throw BackupException.Corrupted() }
                finally { plain.wipe() }
            withContext(Dispatchers.IO) {
                db.withTransaction {
                    var ca = 0; var cs = 0; var ba = 0; var bs = 0; var fa = 0; var fs = 0
                    snapshot.calls.forEach { if (calls.add(it)) ca++ else cs++ }
                    snapshot.blocked.forEach { if (blocklist.insert(it) == BlockResult.Added) ba++ else bs++ }
                    snapshot.favorites.forEach { if (favorites.insert(it)) fa++ else fs++ }
                    RestoreReport(ca, cs, ba, bs, fa, fs)
                }
            }
        }

    private fun readBounded(input: InputStream): ByteArray {
        val bos = ByteArrayOutputStream(); val buf = ByteArray(64 * 1024); var total = 0
        while (true) {
            val n = input.read(buf); if (n < 0) break
            total += n
            if (total > BackupCodec.MAX_FILE) throw BackupException.TooLarge()
            bos.write(buf, 0, n)
        }
        return bos.toByteArray()
    }
}
