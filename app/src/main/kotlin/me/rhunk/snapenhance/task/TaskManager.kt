package me.rhunk.snapenhance.task

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import me.rhunk.snapenhance.RemoteSideContext
import me.rhunk.snapenhance.common.util.SQLiteDatabaseHelper
import me.rhunk.snapenhance.common.util.ktx.getLong
import me.rhunk.snapenhance.common.util.ktx.getStringOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

class TaskManager(
    private val remoteSideContext: RemoteSideContext
) {
    private lateinit var taskDatabase: SQLiteDatabase
    private val queueExecutor = Executors.newSingleThreadExecutor()

    private val changes = MutableStateFlow(0L)
    val revision = changes.asStateFlow()

    @Synchronized
    fun init() {
        if (::taskDatabase.isInitialized && taskDatabase.isOpen) return
        taskDatabase = remoteSideContext.androidContext.openOrCreateDatabase("tasks", Context.MODE_PRIVATE, null).apply {
            SQLiteDatabaseHelper.createTablesFromSchema(this, mapOf(
                "tasks" to listOf(
                    "id INTEGER PRIMARY KEY AUTOINCREMENT",
                    "hash VARCHAR UNIQUE",
                    "title VARCHAR(255) NOT NULL",
                    "author VARCHAR(255)",
                    "type VARCHAR(255) NOT NULL",
                    "status VARCHAR(255) NOT NULL",
                    "extra TEXT"
                )
            ))
        }
    }

    private val activeTasks = ConcurrentHashMap<Long, PendingTask>()

    private fun readTaskFromCursor(cursor: android.database.Cursor): Task {
        val task = Task(
            type = TaskType.fromKey(cursor.getStringOrNull("type")!!),
            title = cursor.getStringOrNull("title")!!,
            author = cursor.getStringOrNull("author"),
            hash = cursor.getStringOrNull("hash")!!
        )
        task.status = TaskStatus.fromKey(cursor.getStringOrNull("status")!!)
        task.extra = cursor.getStringOrNull("extra")
        // A stored row is a detached snapshot. Only an active job may write its status.
        return task
    }

    private fun putNewTask(task: Task): Long {
        taskDatabase.rawQuery("SELECT id FROM tasks WHERE hash = ?", arrayOf(task.hash)).use { cursor ->
            if (cursor.moveToNext()) return cursor.getLong("id")
        }
        return taskDatabase.insertOrThrow("tasks", null, ContentValues().apply {
            put("type", task.type.key)
            put("hash", task.hash)
            put("author", task.author)
            put("title", task.title)
            put("status", task.status.key)
            put("extra", task.extra)
        })
    }

    private fun persist(pending: PendingTask) {
        val status = pending.status
        val extra = pending.task.extra
        queueExecutor.execute {
            // A retry can reuse the same database id. Ignore callbacks from the previous job.
            if (activeTasks[pending.taskId] !== pending) return@execute
            try {
                taskDatabase.execSQL("UPDATE tasks SET status = ?, extra = ? WHERE id = ?",
                    arrayOf(status.key, extra, pending.taskId.toString()))
            } catch (e: Exception) {
                remoteSideContext.log.error("Failed to persist task status", e)
            } finally {
                if (status.isFinalStage()) {
                    activeTasks.remove(pending.taskId, pending)
                    pending.task.changeListener = {}
                    changes.value++
                }
            }
        }
    }

    fun clearAllTasks() {
        val cancelled = queueExecutor.submit<List<PendingTask>> {
            taskDatabase.execSQL("DELETE FROM tasks")
            val jobs = activeTasks.values.toList()
            activeTasks.clear()
            changes.value++
            jobs
        }.get()
        cancelled.forEach(::cancel)
    }

    private fun cancel(pending: PendingTask) {
        pending.task.changeListener = {}
        if (!pending.status.isFinalStage()) {
            runCatching { pending.cancel() }.onFailure { remoteSideContext.log.warn("Failed to cancel task") }
        }
    }

    fun removeTask(task: Task) {
        queueExecutor.submit<PendingTask?> {
            taskDatabase.execSQL("DELETE FROM tasks WHERE hash = ?", arrayOf(task.hash))
            val id = activeTasks.entries.firstOrNull { it.value.task.hash == task.hash }?.key
            val pending = id?.let { activeTasks.remove(it) }
            changes.value++
            pending
        }.get()?.let(::cancel)
    }

    fun createPendingTask(task: Task): PendingTask = queueExecutor.submit<PendingTask> {
        val id = putNewTask(task)
        val pending = PendingTask(id, task)
        task.changeListener = { persist(pending) }
        activeTasks[id] = pending
        changes.value++
        pending
    }.get()

    fun getTaskByHash(hash: String?): Task? {
        if (hash == null) return null
        taskDatabase.rawQuery("SELECT * FROM tasks WHERE hash = ?", arrayOf(hash)).use { cursor ->
            if (!cursor.moveToNext()) return null
            return activeTasks[cursor.getLong("id")]?.task ?: readTaskFromCursor(cursor).asHistory()
        }
    }

    fun getActiveTasks(): Map<Long, PendingTask> = HashMap(activeTasks)

    fun fetchStoredTasks(lastId: Long = Long.MAX_VALUE, limit: Int = 10): Map<Long, Task> {
        val tasks = linkedMapOf<Long, Task>()
        val active = getActiveTasks()
        val args = arrayOf(lastId.toString(), (limit + active.size).toString())
        taskDatabase.rawQuery("SELECT * FROM tasks WHERE id < ? ORDER BY id DESC LIMIT ?", args).use { cursor ->
            while (tasks.size < limit && cursor.moveToNext()) {
                val id = cursor.getLong("id")
                if (id in active) continue
                runCatching {
                    tasks[id] = readTaskFromCursor(cursor).asHistory()
                }.onFailure {
                    remoteSideContext.log.warn("Could not display task $id")
                }
            }
        }
        return tasks
    }
}
