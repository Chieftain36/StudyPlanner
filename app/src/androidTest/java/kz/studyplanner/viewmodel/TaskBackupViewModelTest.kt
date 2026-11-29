package kz.studyplanner.viewmodel

import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kz.studyplanner.data.StudyTask
import kz.studyplanner.data.backup.TaskBackupCodec
import kz.studyplanner.data.backup.TaskBackupRepository
import kz.studyplanner.data.local.PlannerDatabase
import kz.studyplanner.data.local.TaskDao
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TaskBackupViewModelTest {

    private lateinit var database: PlannerDatabase
    private lateinit var dao: TaskDao
    private lateinit var viewModel: TaskBackupViewModel

    private val store = ViewModelStore()

    @Before
    fun setUp() {
        val instrumentation =
            InstrumentationRegistry.getInstrumentation()

        database = Room.inMemoryDatabaseBuilder(
            instrumentation.targetContext,
            PlannerDatabase::class.java
        ).build()

        dao = database.taskDao()

        onMain {
            viewModel = TaskBackupViewModel(
                TaskBackupRepository(dao)
            )

            store.put("backup", viewModel)
        }
    }

    @After
    fun tearDown() {
        onMain {
            store.clear()
        }

        database.close()
    }

    @Test
    fun prepareExportProvidesJsonWithoutChangingTasks() =
        runBlocking {
            dao.insertTask(exampleTask())

            val before = dao.getTasksForBackup()

            onMain {
                viewModel.prepareExport()
            }

            val state = awaitIdle()

            assertNull(state.error)

            assertEquals(
                listOf(exampleTask()),
                TaskBackupCodec.decode(state.exportJson!!)
            )

            assertEquals(
                before,
                dao.getTasksForBackup()
            )

            onMain {
                viewModel.clearExport()
            }

            assertNull(
                viewModel.uiState.value.exportJson
            )
        }

    @Test
    fun previewDoesNotWriteAndDoubleConfirmationImportsOnce() =
        runBlocking {
            val content = TaskBackupCodec.encode(
                listOf(exampleTask())
            )

            onMain {
                viewModel.previewImport(content)
            }

            val preview = awaitIdle()

            assertEquals(
                listOf(exampleTask()),
                preview.previewTasks
            )

            assertTrue(
                dao.getTasksForBackup().isEmpty()
            )

            onMain {
                viewModel.confirmImport()
                viewModel.confirmImport()
            }

            val result = awaitIdle()

            assertNull(result.error)
            assertEquals(1, result.importedCount)
            assertNull(result.previewTasks)

            assertEquals(
                1,
                dao.getTasksForBackup().size
            )

            onMain {
                viewModel.confirmImport()
            }

            assertNotNull(
                viewModel.uiState.value.error
            )

            assertEquals(
                1,
                dao.getTasksForBackup().size
            )
        }

    @Test
    fun cancelPreviewPreventsRestoringPendingBackup() =
        runBlocking {
            val content = TaskBackupCodec.encode(
                listOf(exampleTask())
            )

            onMain {
                viewModel.previewImport(content)
            }

            awaitIdle()

            onMain {
                viewModel.cancelPreview()
                viewModel.confirmImport()
            }

            assertNull(
                viewModel.uiState.value.previewTasks
            )

            assertNotNull(
                viewModel.uiState.value.error
            )

            assertTrue(
                dao.getTasksForBackup().isEmpty()
            )
        }

    @Test
    fun invalidPreviewClearsPreviouslyPendingBackup() =
        runBlocking {
            val content = TaskBackupCodec.encode(
                listOf(exampleTask())
            )

            onMain {
                viewModel.previewImport(content)
            }

            awaitIdle()

            onMain {
                viewModel.previewImport("This is not JSON")
            }

            val state = awaitIdle()

            assertNull(state.previewTasks)
            assertNotNull(state.error)

            onMain {
                viewModel.confirmImport()
            }

            assertTrue(
                dao.getTasksForBackup().isEmpty()
            )
        }

    private fun exampleTask() = StudyTask(
        title = "Backup task",
        course = "CSS 216",
        dueDate = "2026-12-01",
        notes = "Keep my notes",
        isCompleted = true
    )

    private fun onMain(action: () -> Unit) {
        InstrumentationRegistry
            .getInstrumentation()
            .runOnMainSync {
                action()
            }
    }

    private suspend fun awaitIdle(): TaskBackupUiState =
        withTimeout(5000) {
            viewModel.uiState.first {
                !it.isBusy
            }
        }
}