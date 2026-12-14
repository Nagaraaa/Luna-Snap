package me.rhunk.snapenhance

import me.rhunk.snapenhance.common.data.FriendStreaks
import me.rhunk.snapenhance.common.data.MessagingFriendInfo
import me.rhunk.snapenhance.common.util.SQLiteDatabaseHelper
import me.rhunk.snapenhance.storage.resolveTileIds
import me.rhunk.snapenhance.task.*
import org.junit.Assert.*
import org.junit.Test

class StabilityTest {
    @Test fun changingConstraintsDoesNotRecreateExistingColumns() {
        val missing = SQLiteDatabaseHelper.missingColumns(
            listOf("ID", "title", "extra"),
            listOf("id INTEGER PRIMARY KEY", "title VARCHAR(255) NOT NULL", "size INTEGER", "enabled BOOLEAN DEFAULT 1")
        )
        assertEquals(listOf("size INTEGER", "enabled BOOLEAN DEFAULT 1"), missing)
        assertTrue(SQLiteDatabaseHelper.missingColumns(listOf("size", "enabled"), missing).isEmpty())
    }

    private fun friend(id: String, streak: FriendStreaks?) =
        MessagingFriendInfo(id, null, null, id, null, null, streak)

    @Test fun sameExpiryAndLengthKeepBothFriends() {
        val streak = FriendStreaks(true, System.currentTimeMillis() + 3_600_000L, 50)
        val friends = listOf(friend("Aa", streak), friend("BB", streak.copy()))
        assertEquals(listOf("Aa", "BB"), friends.dueReminders(13).map { it.second.userId })
    }

    @Test fun expiredMutedAndDistantRemindersStaySilent() {
        val now = System.currentTimeMillis()
        val friends = listOf(friend("a", null), friend("b", FriendStreaks(true, now - 1, 1)),
            friend("c", FriendStreaks(false, now + 60_000, 1)),
            friend("d", FriendStreaks(true, now + 86_400_000, 1)))
        assertTrue(friends.dueReminders(13).isEmpty())
    }

    @Test fun translatedTilesKeepOrderAndUnknownLabels() {
        val ids = setOf("theming", "file_imports")
        val labels = listOf(mapOf("theming" to "Thèmes"), mapOf("file_imports" to "File Imports"))
        val result = resolveTileIds(listOf("File Imports", "Thèmes", "theming", "legacy"), ids, labels)
        assertEquals(listOf("file_imports", "theming", "legacy"), result)
        assertEquals(result, resolveTileIds(result, ids, labels.reversed()))
    }

    @Test fun ambiguousLabelsNeverMapToAnotherAction() {
        val labels = listOf(mapOf("a" to "Duplicate", "b" to "Duplicate"))
        assertEquals(listOf("Duplicate"), resolveTileIds(listOf("Duplicate"), setOf("a", "b"), labels))
    }

    @Test fun cancellationWinsOverLateCallbacks() {
        val job = PendingTask(4, Task(TaskType.DOWNLOAD, "Example", null, "t"))
        val seen = mutableListOf<TaskStatus>()
        var callbacks = 0
        job.addListener(PendingTaskListener(onStateChange = { seen.add(it) }, onCancel = { callbacks++ }))
        job.status = TaskStatus.RUNNING
        job.cancel()
        job.fail("late failure")
        job.success()
        assertEquals(TaskStatus.CANCELLED, job.status)
        assertEquals(1, callbacks)
        assertEquals(listOf(TaskStatus.RUNNING, TaskStatus.CANCELLED), seen)
    }

    @Test fun completedJobStaysSuccessful() {
        val job = PendingTask(1, Task(TaskType.DOWNLOAD, "Example", null, "t"))
        var count = 0
        job.addListener(PendingTaskListener(onSuccess = { count++ }))
        job.success()
        job.success()
        job.cancel()
        assertEquals(TaskStatus.SUCCESS, job.status)
        assertEquals(1, count)
    }

    @Test fun historyKeepsFinalStatuses() {
        for (status in TaskStatus.entries) {
            val row = Task(TaskType.DOWNLOAD, "Example", null, "t").apply { this.status = status }
            assertEquals(if (status.isFinalStage()) status else TaskStatus.FAILURE, row.asHistory().status)
        }
    }
}
