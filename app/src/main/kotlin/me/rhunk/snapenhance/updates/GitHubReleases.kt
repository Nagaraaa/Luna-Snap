package me.rhunk.snapenhance.updates

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URI
import javax.net.ssl.HttpsURLConnection

internal object GitHubReleases {
    private val hosts = setOf("api.github.com", "github.com", "release-assets.githubusercontent.com",
        "objects.githubusercontent.com", "github-releases.githubusercontent.com")

    internal fun allowed(uri: URI) = uri.scheme == "https" && uri.host in hosts &&
        uri.userInfo == null && uri.port in setOf(-1, 443) && uri.fragment == null

    private fun <T> read(endpoint: String, binary: Boolean, block: (InputStream) -> T): T {
        var uri = URI(endpoint)
        repeat(5) {
            if (!allowed(uri)) throw UpdateRejected()
            val connection = uri.toURL().openConnection() as HttpsURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.useCaches = false
                connection.connectTimeout = 8000
                connection.readTimeout = if (binary) 20000 else 10000
                connection.setRequestProperty("User-Agent", "LunaSnap-Android")
                connection.setRequestProperty("Accept", if (binary) "application/octet-stream" else "application/vnd.github+json")
                when (connection.responseCode) {
                    200 -> return connection.inputStream.use(block)
                    301, 302, 303, 307, 308 -> {
                        if (!binary) throw UpdateRejected()
                        val target = connection.getHeaderField("Location") ?: throw UpdateRejected()
                        uri = uri.resolve(target)
                    }
                    else -> throw IOException("GitHub request failed")
                }
            } finally {
                connection.disconnect()
            }
        }
        throw UpdateRejected()
    }

    fun list(): List<Release> = read(ReleaseFeed.API + "?per_page=30", false) { stream ->
        val buffer = ByteArray(8192)
        val data = ByteArrayOutputStream()
        while (true) {
            val n = stream.read(buffer)
            if (n < 0) break
            if (n == 0 || data.size() + n > 2 * 1024 * 1024) throw IOException("Invalid release list")
            data.write(buffer, 0, n)
        }
        ReleaseFeed.parse(data.toByteArray().decodeToString(throwOnInvalidSequence = true))
    }

    fun download(asset: PackageAsset, staging: java.io.File, progress: (Long) -> Unit) {
        // Use the numeric GitHub asset ID, never a URL from a release description.
        read(ReleaseFeed.API + "/assets/" + asset.id, true) { source ->
            staging.outputStream().use { verifyStream(source, it, asset, progress) }
        }
    }
}
