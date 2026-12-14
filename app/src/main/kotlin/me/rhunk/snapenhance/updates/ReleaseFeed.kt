package me.rhunk.snapenhance.updates

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

internal data class Version(val major: Int, val minor: Int, val patch: Int) : Comparable<Version> {
    override fun compareTo(other: Version) = compareValuesBy(this, other, Version::major, Version::minor, Version::patch)
    override fun toString() = "$major.$minor.$patch"

    companion object {
        private const val PART = "(0|[1-9][0-9]{0,8})"
        private val stable = Regex("v?$PART[.]$PART[.]$PART")
        fun parse(tag: String): Version? = stable.matchEntire(tag)?.destructured?.let { (a, b, c) ->
            Version(a.toInt(), b.toInt(), c.toInt())
        }
    }
}

internal data class PackageAsset(val id: Long, val name: String, val size: Long, val sha256: String)
internal data class Release(val version: Version, val notes: String, val asset: PackageAsset?)

internal object ReleaseFeed {
    const val REPO = "Nagaraaa/Luna-Snap"
    const val API = "https://api.github.com/repos/$REPO/releases"
    const val MAX_BYTES = 512L * 1024 * 1024
    private val digest = Regex("sha256:[0-9a-f]{64}")
    private val controls = Regex("[\\p{Cc}&&[^\\n]]|[\\u202A-\\u202E\\u2066-\\u2069]")

    private fun JsonObject.text(name: String) = get(name)?.takeIf {
        it.isJsonPrimitive && it.asJsonPrimitive.isString
    }?.asString

    private fun asset(json: JsonObject, version: Version): PackageAsset? {
        val name = json.text("name") ?: return null
        if (name !in setOf("LunaSnap-$version-armv8-release.apk", "LunaSnap-$version-armv8.apk",
                "LunaSnap-$version.apk")) return null
        if (json.text("state") != "uploaded") return null
        val id = json.get("id")?.toString()?.toLongOrNull()?.takeIf { it > 0 } ?: return null
        val size = json.get("size")?.toString()?.toLongOrNull()?.takeIf { it in 1..MAX_BYTES } ?: return null
        val hash = json.text("digest")?.takeIf(digest::matches) ?: return null
        return PackageAsset(id, name, size, hash.substringAfter(':'))
    }

    fun parse(body: String): List<Release> {
        val entries = JsonParser.parseString(body).asJsonArray
        return entries.mapNotNull { element ->
            val json = element.asJsonObject
            if (json["draft"]?.toString() != "false" || json["prerelease"]?.toString() != "false")
                return@mapNotNull null
            val version = Version.parse(json.text("tag_name") ?: return@mapNotNull null) ?: return@mapNotNull null
            val notes = json.text("body").orEmpty().take(4096).replace(controls, "").trim()
            val apk = json.getAsJsonArray("assets")?.mapNotNull { asset(it.asJsonObject, version) }?.singleOrNull()
            Release(version, notes, apk)
        }.sortedByDescending { it.version }.distinctBy { it.version }
    }
}

internal class UpdateRejected : Exception()

/** Only write to private staging. The caller must discard the whole file on any failure. */
internal fun verifyStream(
    source: InputStream, staging: OutputStream, asset: PackageAsset, progress: (Long) -> Unit
) {
    if (asset.size !in 1..ReleaseFeed.MAX_BYTES) throw UpdateRejected()
    val hash = MessageDigest.getInstance("SHA-256")
    var written = 0L
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val count = source.read(buffer)
        if (count < 0) break
        written += count
        if (count == 0 || written > asset.size) throw UpdateRejected()
        hash.update(buffer, 0, count)
        staging.write(buffer, 0, count)
        progress(written)
    }
    val actual = hash.digest().joinToString("") { "%02x".format(it) }
    if (written != asset.size || actual != asset.sha256) throw UpdateRejected()
}
