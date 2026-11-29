package kz.studyplanner.data.backup

import android.content.ContentResolver
import android.net.Uri
import java.io.IOException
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

    suspend fun writeBackup(
        resolver: ContentResolver,
        uri: Uri,
        content: String
    ) {
        withContext(Dispatchers.IO) {
            val stream = resolver.openOutputStream(uri, "wt")
                ?: throw IOException(
                    "Could not open the selected file."
                )

            stream.bufferedWriter(Charsets.UTF_8).use { writer ->
                writer.write(content)
            }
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