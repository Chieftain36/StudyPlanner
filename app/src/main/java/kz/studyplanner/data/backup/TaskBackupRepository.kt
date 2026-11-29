package kz.studyplanner.data.backup

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kz.studyplanner.data.StudyTask
import kz.studyplanner.data.local.TaskDao

class TaskBackupRepository(
    private val dao: TaskDao
) {

    suspend fun createBackup(): String {
        val tasks = dao.getTasksForBackup()

        return withContext(Dispatchers.Default) {
            TaskBackupCodec.encode(tasks)
        }
    }

    suspend fun previewBackup(
        content: String
    ): List<StudyTask> {
        return withContext(Dispatchers.Default) {
            TaskBackupCodec.decode(content)
        }
    }

    suspend fun restoreBackup(content: String): Int {
        val tasks = previewBackup(content)

        if (tasks.isEmpty()) {
            return 0
        }

        return dao.insertTasks(tasks).size
    }
}