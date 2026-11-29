package kz.studyplanner.data.backup

import android.content.ContentResolver
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kz.studyplanner.data.StudyTask
import kz.studyplanner.data.local.TaskDao

class TaskBackupRepository(
    private val dao: TaskDao
) {

    companion object {
        const val MAX_FILE_SIZE_BYTES = 1024 * 1024
    }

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
            require(
                content.toByteArray(Charsets.UTF_8).size <=
                        MAX_FILE_SIZE_BYTES
            ) {
                "Backup is too large. Maximum size is 1 MB."
            }

            val stream = resolver.openOutputStream(uri, "wt")
                ?: throw IOException(
                    "Could not open the selected file."
                )

            stream.bufferedWriter(Charsets.UTF_8).use { writer ->
                writer.write(content)
            }
        }
    }

    suspend fun readBackup(
        resolver: ContentResolver,
        uri: Uri
    ): String {
        return withContext(Dispatchers.IO) {
            val stream = resolver.openInputStream(uri)
                ?: throw IOException(
                    "Could not open the selected file."
                )

            val output = ByteArrayOutputStream()

            stream.use { input ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)

                while (true) {
                    currentCoroutineContext().ensureActive()

                    val count = input.read(buffer)

                    if (count == -1) {
                        break
                    }

                    require(
                        output.size() + count <=
                                MAX_FILE_SIZE_BYTES
                    ) {
                        "Backup is too large. Maximum size is 1 MB."
                    }

                    output.write(buffer, 0, count)
                }
            }

            val content = try {
                Charsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(
                        ByteBuffer.wrap(output.toByteArray())
                    )
                    .toString()
                    .removePrefix("\uFEFF")
            } catch (exception: CharacterCodingException) {
                throw IllegalArgumentException(
                    "Backup file must be UTF-8 text."
                )
            }

            require(content.isNotBlank()) {
                "The selected file is empty."
            }

            content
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