package me.rhunk.snapenhance.scripting

import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Each file has at most one watch. Removing the last one also stops polling. */
internal class AutoReloadHandler(
    private val coroutineScope: CoroutineScope,
    private val onReload: (String) -> Unit
) {
    private val watches = ScriptWatches<DocumentFile>()
    private var worker: Job? = null

    @Synchronized fun addFile(path: String, file: DocumentFile) {
        watches.put(path, file, file.lastModified())
        if (worker?.isActive == true) return
        worker = coroutineScope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(1500)
                for ((name, file) in watches.snapshot()) {
                    val modified = runCatching { file.lastModified() }.getOrNull() ?: continue
                    if (watches.changed(name, file, modified)) onReload(name)
                }
            }
        }
    }

    @Synchronized fun remove(path: String) {
        watches.remove(path)
        if (watches.snapshot().isEmpty()) {
            worker?.cancel()
            worker = null
        }
    }

    @Synchronized fun clear() {
        watches.snapshot().keys.forEach(::remove)
    }
}

internal class ScriptWatches<T : Any> {
    private val files = mutableMapOf<String, Pair<T, Long>>()
    @Synchronized fun put(path: String, file: T, stamp: Long) { files[path] = file to stamp }
    @Synchronized fun snapshot() = files.mapValues { it.value.first }
    @Synchronized fun remove(path: String) { files.remove(path) }
    @Synchronized fun changed(path: String, file: T, stamp: Long): Boolean {
        val entry = files[path] ?: return false
        if (entry.first !== file || stamp <= entry.second) return false
        files[path] = file to stamp
        return true
    }
}
