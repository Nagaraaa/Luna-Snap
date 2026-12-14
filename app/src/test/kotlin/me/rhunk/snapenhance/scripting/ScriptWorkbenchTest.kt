package me.rhunk.snapenhance.scripting

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ScriptWorkbenchTest {
    @get:Rule val folder = TemporaryFolder()

    private val source = """// ==SE_module==
        |// name: example
        |// author: Test
        |// version: 1
        |// executionSides: manager
        |// permissions: a, b
        |// ==/SE_module==
        |const greeting = (name) => "Hello " + name
        |throw Error("must never be run")
    """.trimMargin()
    private fun inspect(text: String) = ScriptInspector.inspect("test.js", text.toByteArray())

    @Test fun es6IsParsedWithoutExecutionAndNeverApproved() {
        val file = inspect(source)
        assertNull(file.issue)
        assertFalse(file.approved)
        assertEquals(listOf("manager"), file.info?.executionSides)
        assertEquals(listOf("a", "b"), file.info?.grantedPermissions)
    }

    @Test fun syntaxErrorsIncludeHeaderInLineNumbersAndNoSource() {
        val problem = inspect(source + "\nconst privateInformation = ;").issue!!
        assertEquals(ScriptProblem.SYNTAX, problem.problem)
        assertEquals(10, problem.line)
        assertTrue(problem.column > 0)
        assertFalse(problem.toString().contains("privateInformation"))
    }

    @Test fun rejectsBadHeadersWithoutHidingTheFile() {
        assertEquals(ScriptProblem.HEADER, inspect("invalid").issue?.problem)
        assertEquals(ScriptProblem.NAME, inspect(source.replace("example", "Bad")).issue?.problem)
        assertEquals(ScriptProblem.AUTHOR, inspect(source.replace("// author:", "// info:")).issue?.problem)
        assertEquals(ScriptProblem.VERSION, inspect(source.replace("// version:", "// info:")).issue?.problem)
        assertNotNull(inspect("invalid").digest)
    }

    @Test fun malformedUtf8AndLargeInputAreRejected() {
        assertEquals(ScriptProblem.READ, ScriptInspector.inspect("test.js", byteArrayOf(0x80.toByte())).issue?.problem)
        assertEquals(ScriptProblem.LIMIT, ScriptInspector.inspect("test.js", ByteArray(ScriptReview.LIMIT + 1)).issue?.problem)
    }

    @Test fun duplicateModulesCannotAppearApproved() {
        val file = inspect(source)
        val approved = file.copy(decision = file.digest)
        assertTrue(approved.approved)
        val items = ScriptInspector.unique(listOf(approved, file.copy(path = "other.js")))
        assertEquals(2, items.size)
        assertTrue(items.all { !it.approved && it.issue?.problem == ScriptProblem.DUPLICATE })
    }

    @Test fun editedBodyOrPermissionsRequireFreshApproval() {
        val file = inspect(source)
        for (next in listOf(source + "\n// new", source.replace("a, b", "a, b, c"))) {
            assertFalse(inspect(next).copy(decision = file.digest).approved)
            assertFalse(ScriptReview.accepts(next.toByteArray(), file.digest))
        }
    }

    @Test fun caretStaysInRangeEvenForAnOlderError() {
        assertEquals(6, ScriptInspector.offset("abc\ndef", ScriptIssue(ScriptProblem.SYNTAX, 2, 3)))
        assertEquals(3, ScriptInspector.offset("abc\ndef", ScriptIssue(ScriptProblem.SYNTAX, 1, 200)))
        assertEquals(0, ScriptInspector.offset("", ScriptIssue(ScriptProblem.SYNTAX, 9, 8)))
    }

    @Test fun draftsArePrivateAndAcceptUnfinishedWork() {
        val drafts = ScriptDrafts(folder.newFolder())
        val key = drafts.save("moon.js", "unfinished", null)
        assertEquals(ScriptProblem.HEADER, drafts.list().single().issue?.problem)
        drafts.save("moon.js", source, key)
        val restored = drafts.list().single()
        assertTrue(restored.draft)
        assertFalse(restored.approved)
        assertNull(restored.issue)
        assertEquals(source, drafts.read("moon.js").decodeToString())
    }

    @Test fun conflictsCannotOverwriteNewWork() {
        val drafts = ScriptDrafts(folder.newFolder())
        val key = drafts.save("moon.js", source, null)
        drafts.save("moon.js", source + "// v2", key)
        listOf(key, null).forEach {
            assertThrows(IllegalStateException::class.java) { drafts.save("moon.js", "lost", it) }
        }
        assertThrows(IllegalStateException::class.java) { drafts.remove("moon.js", key) }
        assertEquals(source + "// v2", drafts.read("moon.js").decodeToString())
    }

    @Test fun onlySafeNamesAndNoAccidentalOverwrites() {
        for (path in listOf("../x.js", "a/b.js", "a\\b.js", ".js", "a", "a..js", "x.js\n", "a:stream.js")) {
            assertFalse(path, ScriptDrafts.validName(path))
        }
        assertEquals("luna_3.js", ScriptDrafts.suggest("../unsafe.js", setOf("luna.js", "luna_2.js")))
    }

    @Test fun consoleIsBoundedDeduplicatedAndScopedToThisSession() {
        val console = ScriptConsole()
        val issue = ScriptIssue(ScriptProblem.SYNTAX, 1, 8)
        repeat(75) { console.report("$it.js", false, issue) }
        console.report("73.js", false, issue)
        assertEquals(50, console.events.value.size)
        assertEquals("73.js", console.events.value.first().path)
        assertEquals(1, console.events.value.count { it.path == "73.js" })
        assertTrue(ScriptConsole().events.value.isEmpty())
        console.clear()
        assertTrue(console.events.value.isEmpty())
    }
}
