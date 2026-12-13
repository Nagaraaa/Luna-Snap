package me.rhunk.snapenhance.scripting

import me.rhunk.snapenhance.common.scripting.type.readModuleInfo
import org.junit.Assert.*
import org.junit.Test

class ScriptReviewTest {
    private val source = """// ==SE_module==
        |// name: example
        |// author: Test
        |// version: 1
        |// ==/SE_module==
        |throw Error("must never execute in review")
    """.trimMargin()

    @Test fun reviewingOnlyParsesTheHeader() {
        val stream = source.reader().buffered()
        assertEquals("example", stream.readModuleInfo().name)
        assertTrue(stream.readLine().startsWith("throw "))
    }
    @Test fun approvalIsBoundToExactBytes() {
        val bytes = source.toByteArray()
        val key = ScriptReview.digest(bytes)
        assertEquals(64, key.length)
        assertTrue(ScriptReview.accepts(bytes, key))
        assertFalse(ScriptReview.accepts(bytes, null))
        assertFalse(ScriptReview.accepts(bytes + 0, key))
    }
    @Test fun unexpectedEndIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            source.substringBefore("// ==/SE_module==").reader().buffered().readModuleInfo()
        }
    }
    @Test fun duplicateMetadataIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            source.replace("// author:", "// name: second\n// author:").reader().buffered().readModuleInfo()
        }
    }
    @Test fun permissionNeverFollowsFromDeclaredSide() {
        val target = listOf("manager")
        assertFalse(ScriptReview.executableFor(false, target, target))
        assertFalse(ScriptReview.executableFor(false, null, target))
        assertFalse(ScriptReview.executableFor(true, listOf("core"), target))
        assertTrue(ScriptReview.executableFor(true, target, target))
    }
    @Test fun boundedSnapshot() {
        assertArrayEquals(source.toByteArray(), ScriptReview.snapshot(source.byteInputStream()))
        assertThrows(IllegalArgumentException::class.java) {
            ScriptReview.snapshot(ByteArray(1024 * 1024 + 1).inputStream())
        }
    }
}
