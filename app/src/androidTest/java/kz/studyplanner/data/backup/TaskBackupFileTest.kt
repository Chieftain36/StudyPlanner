package kz.studyplanner.data.backup

import android.net.Uri
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kz.studyplanner.data.StudyTask
import kz.studyplanner.data.local.PlannerDatabase
import kz.studyplanner.viewmodel.TaskBackupViewModel
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TaskBackupFileTest {

    private lateinit var database: PlannerDatabase
    private lateinit var repository: TaskBackupRepository
    private lateinit var viewModel: TaskBackupViewModel
    private lateinit var file: File

    private val store = ViewModelStore()

    private val context
        get() = InstrumentationRegistry
            .getInstrumentation()
            .targetContext

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            context,
            PlannerDatabase::class.java
        ).build()

        repository = TaskBackupRepository(
            database.taskDao()
        )

        file = File.createTempFile(
            "backup-test-",
            ".json",
            context.cacheDir
        )

        onMain {
            viewModel = TaskBackupViewModel(repository)
            store.put("file-backup", viewModel)
        }
    }

    @After
    fun tearDown() {
        onMain {
            store.clear()
        }

        database.close()
        file.delete()
    }

    @Test
    fun writeBackupUsesUtf8AndTruncatesOldContent() =
        runBlocking {
            file.writeText("x".repeat(10000))

            val content = "{\"message\":\"Привет\"}"

            repository.writeBackup(
                context.contentResolver,
                Uri.fromFile(file),
                content
            )

            assertEquals(
                content,
                file.readText(Charsets.UTF_8)
            )
        }

    @Test
    fun exportToFilePreservesTasksAndReportsSuccess() =
        runBlocking {
            database.taskDao().insertTask(
                StudyTask(
                    title = "Exported",
                    course = "CSS",
                    dueDate = "2026-12-01",
                    notes = "Saved note",
                    isCompleted = true
                )
            )

            val before = database.taskDao().getTasksForBackup()

            onMain {
                viewModel.exportToFile(
                    Uri.fromFile(file),
                    context.contentResolver
                )
            }

            val state = withTimeout(5000) {
                viewModel.uiState.first {
                    !it.isBusy
                }
            }

            assertNull(state.error)
            assertTrue(state.exportSaved)

            assertEquals(
                before.map { it.copy(id = 0) },
                TaskBackupCodec.decode(
                    file.readText(Charsets.UTF_8)
                )
            )

            assertEquals(
                before,
                database.taskDao().getTasksForBackup()
            )

            onMain {
                viewModel.dismissMessage()
            }

            assertFalse(
                viewModel.uiState.value.exportSaved
            )
        }

    @Test
    fun failedWriteShowsErrorWithoutChangingTasks() =
        runBlocking {
            val before = database.taskDao().getTasksForBackup()

            val unavailable = File(
                context.cacheDir,
                "missing-${System.nanoTime()}/backup.json"
            )

            onMain {
                viewModel.exportToFile(
                    Uri.fromFile(unavailable),
                    context.contentResolver
                )
            }

            val state = withTimeout(5000) {
                viewModel.uiState.first {
                    !it.isBusy
                }
            }

            assertNotNull(state.error)
            assertFalse(state.exportSaved)

            assertEquals(
                before,
                database.taskDao().getTasksForBackup()
            )
        }

    private fun onMain(action: () -> Unit) {
        InstrumentationRegistry
            .getInstrumentation()
            .runOnMainSync {
                action()
            }
    }
}