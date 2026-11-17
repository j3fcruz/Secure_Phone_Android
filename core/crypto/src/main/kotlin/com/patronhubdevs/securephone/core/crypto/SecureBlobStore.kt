package com.patronhubdevs.securephone.core.crypto

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap

/** Tiny named-blob persistence used for small security records (PIN verifier, throttle state...). */
interface SecureBlobStore {
    fun read(name: String): ByteArray?
    fun write(name: String, data: ByteArray)
    fun delete(name: String)
}

class InMemoryBlobStore : SecureBlobStore {
    private val map = ConcurrentHashMap<String, ByteArray>()
    override fun read(name: String) = map[name]?.copyOf()
    override fun write(name: String, data: ByteArray) { map[name] = data.copyOf() }
    override fun delete(name: String) { map.remove(name) }
    /** Test hook for tamper simulation. */
    fun raw(name: String): ByteArray? = map[name]
}

/** Atomic (write temp + rename) file-backed store. Android passes `noBackupFilesDir` so nothing is auto-backed-up. */
class FileBlobStore(private val dir: File) : SecureBlobStore {
    init { dir.mkdirs() }
    private val nameRe = Regex("[a-z0-9._-]{1,64}")

    private fun file(name: String): File {
        require(nameRe.matches(name) && !name.contains("..")) { "invalid blob name" }
        return File(dir, name)
    }

    @Synchronized override fun read(name: String): ByteArray? = file(name).takeIf { it.isFile }?.readBytes()

    @Synchronized override fun write(name: String, data: ByteArray) {
        val target = file(name).toPath()
        val tmp = File(dir, "$name.tmp").toPath()
        Files.write(tmp, data)
        Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }

    @Synchronized override fun delete(name: String) { file(name).delete() }
}
