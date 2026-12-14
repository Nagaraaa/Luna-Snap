package me.rhunk.snapenhance.common.config

import com.google.gson.JsonParser
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

data class ConfigBackup(val id: String, val timestamp: Long, val size: Int)

/** Never exported. Only the app process owns this directory. */
class ConfigArchive(private val directory: File) {
    companion object {
        const val LIMIT = 2 * 1024 * 1024

        fun readImport(input: InputStream): String {
            val result = ByteArrayOutputStream()
            val block = ByteArray(8192)
            while (true) {
                val n = input.read(block)
                if (n < 0) break
                require(n > 0 && result.size() + n <= LIMIT)
                result.write(block, 0, n)
            }
            return result.toByteArray().decodeToString(throwOnInvalidSequence = true)
        }

        private fun id(bytes: ByteArray) = MessageDigest.getInstance("SHA-256")
            .digest(bytes).joinToString("") { "%02x".format(it) }
    }

    private val slots = (1..3).map { directory.resolve("backup-$it.json") }

    private fun read(file: File): Pair<ConfigBackup, ByteArray>? {
        if (!file.isFile || file.length() !in 1..LIMIT.toLong()) return null
        return runCatching {
            val bytes = file.readBytes()
            require(JsonParser.parseString(bytes.decodeToString(throwOnInvalidSequence = true)).isJsonObject)
            ConfigBackup(id(bytes), file.lastModified(), bytes.size) to bytes
        }.getOrNull()
    }

    @Synchronized fun list(): List<ConfigBackup> =
        slots.mapNotNull { read(it)?.first }.sortedByDescending { it.timestamp }

    @Synchronized fun bytes(backup: ConfigBackup): ByteArray =
        checkNotNull(slots.firstNotNullOfOrNull { file -> read(file)?.takeIf { it.first == backup }?.second })

    @Synchronized fun remember(bytes: ByteArray) {
        require(bytes.size <= LIMIT && JsonParser.parseString(bytes.decodeToString(throwOnInvalidSequence = true)).isJsonObject)
        val digest = id(bytes)
        val entries = slots.associateWith { read(it)?.first }
        val newest = entries.values.filterNotNull().maxByOrNull { it.timestamp }
        if (newest?.id == digest) return
        val slot = entries.entries.find { it.value?.id == digest }?.key
            ?: entries.minBy { it.value?.timestamp ?: Long.MIN_VALUE }.key
        atomicWrite(slot, bytes)
        if (newest != null && slot.lastModified() <= newest.timestamp) {
            check(slot.setLastModified(newest.timestamp + 1))
        }
    }

    fun preserveDamaged(bytes: ByteArray) {
        atomicWrite(directory.resolve("unreadable-${id(bytes)}.bin"), bytes)
    }
}

internal fun atomicWrite(file: File, bytes: ByteArray) {
    val parent = requireNotNull(file.parentFile)
    check(parent.isDirectory || parent.mkdirs())
    val pending = File(parent, file.name + ".pending")
    FileOutputStream(pending).use { stream ->
        stream.write(bytes)
        stream.fd.sync()
    }
    Files.move(pending.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
}
