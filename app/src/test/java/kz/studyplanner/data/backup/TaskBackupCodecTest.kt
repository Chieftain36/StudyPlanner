package kz.studyplanner.data.backup

import kotlinx.serialization.SerializationException
import kz.studyplanner.data.StudyTask
import org.junit.Assert.*
import org.junit.Test

class TaskBackupCodecTest {

    @Test
    fun roundTripPreservesTaskFieldsButResetsDatabaseId() {
        val original = StudyTask(
            id = 42,
            title = "Review Kotlin",
            course = "Mobile Programming",
            dueDate = "2026-12-01",
            notes = "Read \"Coroutines\"\nhttps://example.com/question",
            isCompleted = true
        )

        val content = TaskBackupCodec.encode(
            listOf(original)
        )

        val restored = TaskBackupCodec.decode(
            content
        ).single()

        assertEquals(
            original.copy(id = 0),
            restored
        )
    }

    @Test
    fun emptyBackupRestoresEmptyList() {
        val content = TaskBackupCodec.encode(
            emptyList()
        )

        assertTrue(
            TaskBackupCodec.decode(content).isEmpty()
        )
    }

    @Test
    fun unsupportedVersionIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            TaskBackupCodec.decode(
                """
                {
                  "formatVersion": 99,
                  "tasks": []
                }
                """.trimIndent()
            )
        }
    }

    @Test
    fun impossibleCalendarDateIsRejected() {
        val task = StudyTask(
            title = "Task",
            course = "CSS",
            dueDate = "2026-02-30"
        )

        val content = TaskBackupCodec.encode(
            listOf(task)
        )

        assertThrows(IllegalArgumentException::class.java) {
            TaskBackupCodec.decode(content)
        }
    }

    @Test
    fun malformedJsonIsRejected() {
        assertThrows(SerializationException::class.java) {
            TaskBackupCodec.decode(
                "This is not JSON"
            )
        }
    }
}