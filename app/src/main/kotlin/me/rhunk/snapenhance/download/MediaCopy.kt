package me.rhunk.snapenhance.download

import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/** Hold the identifier from the first history lookup through the end of the job. */
internal class DownloadReservations {
    private val active = ConcurrentHashMap.newKeySet<String>()
    fun reserve(key: String) = active.add(key)
    fun release(key: String) { active.remove(key) }
}

internal object MediaCopy {
    fun availableName(requested: String, exists: (String) -> Boolean): String {
        if (!exists(requested)) return requested
        val stem = requested.substringBeforeLast('.')
        val suffix = requested.removePrefix(stem)
        for (number in 2..1000) {
            val name = "$stem ($number)$suffix"
            if (!exists(name)) return name
        }
        error("No available media name")
    }

    /** Providers can return different lengths for the same read. Compare whole streams. */
    fun digest(source: InputStream, checkActive: () -> Unit, output: OutputStream? = null): ByteArray {
        val hash = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            checkActive()
            val n = source.read(buffer)
            if (n == -1) break
            check(n > 0)
            output?.write(buffer, 0, n)
            hash.update(buffer, 0, n)
        }
        checkActive()
        return hash.digest()
    }

    fun verify(expected: ByteArray, source: InputStream, checkActive: () -> Unit) {
        check(expected.contentEquals(digest(source, checkActive))) { "Incomplete media copy" }
    }
}
