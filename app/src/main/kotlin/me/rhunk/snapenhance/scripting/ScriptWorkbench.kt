package me.rhunk.snapenhance.scripting

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import me.rhunk.snapenhance.common.scripting.type.ModuleInfo
import me.rhunk.snapenhance.common.scripting.type.readModuleInfo
import org.mozilla.javascript.CompilerEnvirons
import org.mozilla.javascript.Context
import org.mozilla.javascript.EvaluatorException
import org.mozilla.javascript.Parser
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal enum class ScriptProblem {
    HEADER, NAME, AUTHOR, VERSION, DUPLICATE, READ, SYNTAX, NESTING, LIMIT, CHANGED, WRITE, LOAD, RUNTIME
}

internal data class ScriptIssue(val problem: ScriptProblem, val line: Int = 0, val column: Int = 0)

internal data class ScriptFile(
    val path: String,
    val digest: String? = null,
    val info: ModuleInfo? = null,
    val issue: ScriptIssue? = null,
    val draft: Boolean = false,
    val decision: String? = null
) {
    val approved get() = decision != null && decision == digest && issue == null
}

internal object ScriptInspector {
    // Match the runtime's ES6 parser. Never enter a JS context, construct bindings or evaluate code.
    fun inspect(path: String, bytes: ByteArray, syntax: Boolean = true): ScriptFile {
        if (bytes.size > ScriptReview.LIMIT) return ScriptFile(path, issue = ScriptIssue(ScriptProblem.LIMIT))
        val digest = ScriptReview.digest(bytes)
        val text = try {
            bytes.decodeToString(throwOnInvalidSequence = true)
        } catch (_: CharacterCodingException) {
            return ScriptFile(path, digest, issue = ScriptIssue(ScriptProblem.READ))
        }
        val info = try {
            text.reader().buffered().use { it.readModuleInfo() }
        } catch (e: Exception) {
            val reason = when {
                e.message?.contains("module name") == true -> ScriptProblem.NAME
                e.message == "Missing module author" -> ScriptProblem.AUTHOR
                e.message == "Missing module version" -> ScriptProblem.VERSION
                else -> ScriptProblem.HEADER
            }
            val row = text.lineSequence().indexOfFirst {
                if (reason == ScriptProblem.NAME) it.startsWith("// name:") else !it.startsWith("//") || it.startsWith("// ==/SE_module==")
            }
            return ScriptFile(path, digest, issue = ScriptIssue(reason, if (row < 0) 1 else row + 1))
        }
        val issue = if (!syntax) null else try {
            val options = CompilerEnvirons().apply { languageVersion = Context.VERSION_ES6 }
            Parser(options).parse(text, "script", 1)
            null
        } catch (e: EvaluatorException) {
            ScriptIssue(ScriptProblem.SYNTAX, e.lineNumber().coerceAtLeast(1), e.columnNumber().coerceAtLeast(1))
        } catch (_: StackOverflowError) {
            ScriptIssue(ScriptProblem.NESTING)
        } catch (_: Exception) {
            ScriptIssue(ScriptProblem.SYNTAX)
        }
        return ScriptFile(path, digest, info, issue)
    }

    fun unique(files: List<ScriptFile>): List<ScriptFile> {
        val counts = files.mapNotNull { it.info?.name }.groupingBy { it }.eachCount()
        return files.map {
            if (it.info != null && counts[it.info.name] != 1) it.copy(issue = ScriptIssue(ScriptProblem.DUPLICATE))
            else it
        }
    }

    fun offset(source: String, issue: ScriptIssue): Int {
        var index = 0
        repeat((issue.line - 1).coerceIn(0, source.length)) {
            index = source.indexOf('\n', index).let { if (it < 0) return source.length else it + 1 }
        }
        val end = source.indexOf('\n', index).takeIf { it >= 0 } ?: source.length
        return index + (issue.column - 1).coerceIn(0, end - index)
    }
}

internal data class ScriptEvent(val path: String, val draft: Boolean, val issue: ScriptIssue, val time: Long)

// Session-only. Never collect exception messages, stack traces, script contents or log arguments.
internal class ScriptConsole {
    private val entries = MutableStateFlow<List<ScriptEvent>>(emptyList())
    val events = entries.asStateFlow()

    @Synchronized
    fun report(path: String, draft: Boolean, issue: ScriptIssue) {
        val rest = entries.value.filterNot { it.path == path && it.draft == draft && it.issue == issue }
        entries.value = listOf(ScriptEvent(path, draft, issue, System.currentTimeMillis())) + rest.take(49)
    }

    @Synchronized
    fun clear() { entries.value = emptyList() }
}

internal class ScriptDrafts(private val dir: File) {
    private fun file(path: String): File {
        require(validName(path))
        return dir.resolve(path)
    }

    fun read(path: String) = file(path).inputStream().use(ScriptReview::snapshot)

    @Synchronized
    fun list(): List<ScriptFile> = dir.listFiles().orEmpty().filter { validName(it.name) }
        .sortedByDescending { it.lastModified() }.map { file ->
            val item = runCatching { ScriptInspector.inspect(file.name, read(file.name)) }
                .getOrElse { ScriptFile(file.name, issue = ScriptIssue(ScriptProblem.READ)) }
            item.copy(draft = true)
        }

    @Synchronized
    fun save(path: String, text: String, expected: String?): String {
        val target = file(path)
        val bytes = text.encodeToByteArray(throwOnInvalidSequence = true)
        require(bytes.size <= ScriptReview.LIMIT)
        check(if (expected == null) !target.exists() else target.exists() && ScriptReview.accepts(read(path), expected))
        check(dir.isDirectory || dir.mkdirs())
        val pending = dir.resolve("$path.pending")
        pending.outputStream().use {
            it.write(bytes)
            it.fd.sync()
        }
        Files.move(pending.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        return ScriptReview.digest(bytes)
    }

    @Synchronized
    fun remove(path: String, expected: String) {
        check(ScriptReview.accepts(read(path), expected))
        check(file(path).delete())
    }

    companion object {
        private val namePattern = Regex("[a-zA-Z0-9_-][a-zA-Z0-9_.-]{0,62}\\.js")
        fun validName(name: String) = namePattern.matches(name) && ".." !in name

        fun suggest(base: String, taken: Set<String>): String {
            val stem = base.removeSuffix(".js").takeIf { validName("$it.js") }?.take(50) ?: "luna"
            return generateSequence(1) { it + 1 }.map { if (it == 1) "$stem.js" else "${stem}_$it.js" }
                .first { it !in taken }
        }
    }
}
