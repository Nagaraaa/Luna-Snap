package me.rhunk.snapenhance.maintenance

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File

internal enum class Incident { STARTUP, CRASH, CONFIG, SAVE, IMPORT, BACKUP, DOWNLOAD, MEDIA, SCRIPT, STORAGE }

internal data class JournalEntry(val time: Long, val issue: Incident)

internal object RecoveryPolicy {
    fun pause(requested: Boolean, interrupted: Boolean, crashed: Boolean) = requested || interrupted || crashed

    fun parse(encoded: String): List<JournalEntry> = encoded.lineSequence().take(32).mapNotNull { line ->
        val stamp = line.substringBefore('|').toLongOrNull() ?: return@mapNotNull null
        val code = Incident.entries.find { it.name == line.substringAfter('|') } ?: return@mapNotNull null
        JournalEntry(stamp, code)
    }.toList()

    fun record(current: List<JournalEntry>, next: JournalEntry) =
        if (current.firstOrNull()?.let { it.issue == next.issue && next.time - it.time in 0..2000 } == true)
            current else listOf(next) + current.take(31)
}

internal class Maintenance(context: Context) {
    private val prefs = context.getSharedPreferences("luna.maintenance", Context.MODE_PRIVATE)
    val journal = MutableStateFlow(RecoveryPolicy.parse(prefs.getString("events", null).orEmpty()))
    val paused = MutableStateFlow(prefs.getBoolean("paused", false))

    init {
        val interrupted = prefs.getBoolean("starting", false)
        val crashed = prefs.getBoolean("crash", false)
        if (RecoveryPolicy.pause(paused.value, interrupted, crashed)) {
            paused.value = true
            prefs.edit().putBoolean("paused", true).remove("starting").remove("crash").commit()
        }
        if (crashed) report(Incident.CRASH) else if (interrupted) report(Incident.STARTUP)
        if (context.packageName == "io.github.nagaraaa.lunasnap") installCrashMarker()
    }

    private fun installCrashMarker() {
        val previous = Thread.getDefaultUncaughtExceptionHandler() ?: return
        if (previous is Marker) return
        Thread.setDefaultUncaughtExceptionHandler(Marker(previous) {
            prefs.edit().putBoolean("crash", true).commit()
        })
    }

    private class Marker(
        val previous: Thread.UncaughtExceptionHandler,
        val mark: () -> Unit
    ) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(thread: Thread, failure: Throwable) {
            try { runCatching { mark() } } finally { previous.uncaughtException(thread, failure) }
        }
    }

    @Synchronized fun report(code: Incident) {
        val next = RecoveryPolicy.record(journal.value, JournalEntry(System.currentTimeMillis(), code))
        journal.value = next
        prefs.edit().putString("events", next.joinToString("\n") { "${it.time}|${it.issue.name}" }).apply()
    }

    @Synchronized fun pause(value: Boolean) {
        check(prefs.edit().putBoolean("paused", value).commit())
        paused.value = value
    }

    fun starting(value: Boolean): Boolean = prefs.edit().putBoolean("starting", value).commit()
}

internal data class StorageReport(val files: Long, val cache: Long, val temp: Long, val free: Long) {
    companion object {
        fun measure(root: File): Pair<Long, Long> {
            // Android may alias /data/user/0 to /data/data. Traverse the actual root once.
            var total = 0L
            var temporary = 0L
            root.canonicalFile.walkTopDown()
                .onEnter { !java.nio.file.Files.isSymbolicLink(it.toPath()) }
                .onFail { _, error -> throw error }
                .forEach { file ->
                    if (file.isFile && !java.nio.file.Files.isSymbolicLink(file.toPath())) {
                        val bytes = file.length()
                        total += bytes
                        if (file.extension in setOf("tmp", "part", "pending")) temporary += bytes
                    }
                }
            return total to temporary
        }

        fun scan(context: Context): StorageReport {
            val files = listOf(context.filesDir, context.noBackupFilesDir, context.dataDir.resolve("databases"),
                context.dataDir.resolve("shared_prefs")).sumOf { measure(it).first }
            val (cache, temp) = measure(context.cacheDir)
            return StorageReport(files, cache, temp, context.filesDir.usableSpace)
        }
    }
}
