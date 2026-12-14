package me.rhunk.snapenhance

import me.rhunk.snapenhance.updates.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.URI
import java.util.concurrent.CancellationException

class ReleaseFeedTest {
    private val digest = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
    private val name = "LunaSnap-0.2.0-armv8-release.apk"
    private val asset = """{"name":"$name","id":13,"size":3,"state":"uploaded","digest":"sha256:$digest"}"""
    private fun release(tag: String = "v0.2.0", assets: String = asset) =
        """{"tag_name":"$tag","draft":false,"prerelease":false,"body":"Notes","assets":[$assets]}"""
    private fun parse(json: String) = ReleaseFeed.parse("[$json]")

    @Test fun orderIsNumericAndTagsAreStrict() {
        val tags = listOf("0.9.9", "v0.10.0", "v1.0.0", "v0.9.9")
        assertEquals(listOf("1.0.0", "0.10.0", "0.9.9"),
            parse(tags.joinToString { release(it) }).map { it.version.toString() })
        listOf("v1", "1.2", "1.2.3-beta", "../1.2.3", "02.0.0", "99999999999.0.0", "1.0.0 ").forEach {
            assertNull(Version.parse(it))
        }
    }

    @Test fun noReleaseIsDistinctFromInvalidResponse() {
        assertTrue(ReleaseFeed.parse("[]").isEmpty())
        assertTrue(runCatching { ReleaseFeed.parse("""{"message":"rate limit"}""") }.isFailure)
        assertTrue(runCatching { ReleaseFeed.parse("not json") }.isFailure)
    }

    @Test fun privateAndPreviewVersionsAreExcluded() {
        assertTrue(parse(release().replace("false", "true")).isEmpty())
        assertTrue(parse(release().replace("\"prerelease\":false", "\"prerelease\":true")).isEmpty())
        assertTrue(parse(release().replace("\"draft\":false,", "")).isEmpty())
        assertTrue(parse(release("v0.2.0-rc.1")).isEmpty())
    }

    @Test fun releaseTextIsPlainAndBounded() {
        val text = "abc" + 0x202e.toChar() + "def" + "x".repeat(5000)
        val notes = parse(release().replace("Notes", text)).single().notes
        assertTrue(notes.startsWith("abcdef"))
        assertTrue(notes.length <= 4096)
    }

    @Test fun assetMustMatchTheReleaseAndHaveADigest() {
        assertEquals(PackageAsset(13, name, 3, digest), parse(release()).single().asset)
        val invalid = listOf(asset.replace("sha256:", "md5:"), asset.replace(digest, digest.dropLast(1)),
            asset.replace("uploaded", "open"), asset.replace(":13", ":-1"),
            asset.replace(":3,", ":536870913,"), asset.replace(":3,", ":0,"),
            asset.replace(name, "LunaSnap-Manager.apk"), asset.replace("release.apk", "debug.apk"),
            asset.replace("0.2.0", "0.1.0"), asset.replace(name, "../$name"), "$asset,$asset", "")
        for (bad in invalid) assertNull(parse(release(assets = bad)).single().asset)
    }

    @Test fun onlyGithubHttpsHostsAreAccepted() {
        assertTrue(GitHubReleases.allowed(URI(ReleaseFeed.API)))
        assertTrue(GitHubReleases.allowed(URI("https://release-assets.githubusercontent.com/download?sig=value")))
        listOf("https://github.com.invalid/asset", "https://github.com@other.example/", "https://user@github.com/",
            "http://github.com", "https://api.github.com:8080/", "file:///local", "//github.com").forEach {
            assertFalse(GitHubReleases.allowed(URI(it)))
        }
    }

    @Test fun knownDigestAndLengthAcceptTheExactBytes() {
        val sink = ByteArrayOutputStream()
        var received = 0L
        verifyStream("abc".byteInputStream(), sink, PackageAsset(13, name, 3, digest)) { received = it }
        assertEquals(3L, received)
        assertArrayEquals("abc".toByteArray(), sink.toByteArray())
    }

    @Test fun corruptShortAndOversizedFilesAreRejected() {
        for (bad in listOf("ab", "abd", "abcd", "")) {
            val result = runCatching {
                verifyStream(bad.byteInputStream(), ByteArrayOutputStream(), PackageAsset(13, name, 3, digest)) {}
            }
            assertTrue(result.exceptionOrNull() is UpdateRejected)
        }
    }

    @Test(expected = CancellationException::class)
    fun cancelledTransferCannotComplete() {
        verifyStream("abc".byteInputStream(), ByteArrayOutputStream(), PackageAsset(13, name, 3, digest)) {
            throw CancellationException()
        }
    }
}
