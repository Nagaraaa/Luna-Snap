package me.rhunk.snapenhance.scripting

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.MessageDigest

internal object ScriptReview {
    private const val LIMIT = 1024 * 1024

    fun snapshot(stream: InputStream): ByteArray {
        val sink = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) break
            require(count > 0 && sink.size() + count <= LIMIT) { "Script too large or unreadable" }
            sink.write(buffer, 0, count)
        }
        return sink.toByteArray()
    }

    fun digest(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes).joinToString("") { "%02x".format(it) }

    fun accepts(bytes: ByteArray, approved: String?): Boolean =
        approved != null && digest(bytes) == approved

    fun executableFor(enabled: Boolean, declared: List<String>?, requested: List<String>): Boolean =
        enabled && (declared == null || declared.any { it in requested })
}
