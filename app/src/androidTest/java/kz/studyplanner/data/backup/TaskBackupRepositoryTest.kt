package kz.studyplanner.data.backup

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kz.studyplanner.data.StudyTask
import kz.studyplanner.data.local.PlannerDatabase
import kz.studyplanner.data.local.TaskDao
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TaskBackupRepositoryTest {

    private lateinit var database: PlannerDatabase
    private lateinit var dao: TaskDao
    private lateinit var repository: TaskBackupRepository

    @Before
    fun setUp() {
        val context = InstrumentationRegistry
            .getInstrumentation()
            .targetContext

        database = Room.inMemoryDatabaseBuilder(
            context,
            PlannerDatabase::class.java
        ).build()

        dao = database.taskDao()
        repository = TaskBackupRepository(dao)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun exportIncludesActiveAndCompletedTasks() = runBlocking {
        dao.insertTask(
            StudyTask(
                title = "Active",
                course = "CSS",
                dueDate = "2026-12-01"
            )
        )

        dao.insertTask(
            StudyTask(
                title = "Completed",
                course = "DevOps",
                dueDate = "2026-12-02",
                notes = "Keep this note",
                isCompleted = true
            )
        )

        val exported = TaskBackupCodec.decode(
            repository.createBackup()
        )

        assertEquals(2, exported.size)

        assertEquals("Active", exported[0].title)
        assertFalse(exported[0].isCompleted)

        assertEquals("Completed", exported[1].title)
        assertEquals("Keep this note", exported[1].notes)
        assertTrue(exported[1].isCompleted)
    }

    @Test
    fun previewDoesNotWriteAndRestoreKeepsExistingTasks() =
        runBlocking {
            val existingId = dao.insertTask(
                StudyTask(
                    title = "Existing",
                    course = "CSS",
                    dueDate = "2026-12-01"
                )
            )

            val original = dao.getTasksForBackup().single()

            val imported = StudyTask(
                id = existingId,
                title = "Imported",
                course = "Cloud",
                dueDate = "2026-12-03",
                notes = "Saved note",
                isCompleted = true
            )

            val content = TaskBackupCodec.encode(
                listOf(imported)
            )

            val preview = repository.previewBackup(content)

            assertEquals(
                listOf(imported.copy(id = 0)),
                preview
            )

            assertEquals(
                listOf(original),
                dao.getTasksForBackup()
            )

            assertEquals(
                1,
                repository.restoreBackup(content)
            )

            val tasks = dao.getTasksForBackup()

            assertEquals(2, tasks.size)

            assertEquals(
                original,
                tasks.single { it.id == existingId }
            )

            val restored = tasks.single {
                it.id != existingId
            }

            assertEquals(
                imported.copy(id = restored.id),
                restored
            )
        }

    @Test
    fun invalidTaskRejectsWholeBackupBeforeWriting() =
        runBlocking {
            dao.insertTask(
                StudyTask(
                    title = "Existing",
                    course = "CSS",
                    dueDate = "2026-12-01"
                )
            )

            val before = dao.getTasksForBackup()

            val valid = StudyTask(
                title = "Valid",
                course = "CSS",
                dueDate = "2026-12-02"
            )

            val invalid = valid.copy(
                title = "Invalid date",
                dueDate = "2026-02-30"
            )

            val content = TaskBackupCodec.encode(
                listOf(valid, invalid)
            )

            try {
                repository.restoreBackup(content)

                fail("Invalid backup must be rejected")
            } catch (expected: IllegalArgumentException) {
                assertEquals(
                    before,
                    dao.getTasksForBackup()
                )
            }
        }

    @Test
    fun emptyBackupDoesNotChangeDatabase() = runBlocking {
        dao.insertTask(
            StudyTask(
                title = "Existing",
                course = "CSS",
                dueDate = "2026-12-01"
            )
        )

        val before = dao.getTasksForBackup()

        val content = TaskBackupCodec.encode(
            emptyList()
        )

        assertEquals(
            0,
            repository.restoreBackup(content)
        )

        assertEquals(
            before,
            dao.getTasksForBackup()
        )
    }

    @Test
    fun batchInsertRollsBackIfAnyTaskConflicts() = runBlocking {
        val existingId = dao.insertTask(
            StudyTask(
                title = "Existing",
                course = "CSS",
                dueDate = "2026-12-01"
            )
        )

        val before = dao.getTasksForBackup()

        val newTask = StudyTask(
            id = existingId + 100,
            title = "New",
            course = "CSS",
            dueDate = "2026-12-02"
        )

        val conflictingTask = newTask.copy(
            id = existingId
        )

        try {
            dao.insertTasks(
                listOf(newTask, conflictingTask)
            )

            fail("Conflicting insert must fail")
        } catch (expected: SQLiteConstraintException) {
            assertEquals(
                before,
                dao.getTasksForBackup()
            )
        }
    }
}