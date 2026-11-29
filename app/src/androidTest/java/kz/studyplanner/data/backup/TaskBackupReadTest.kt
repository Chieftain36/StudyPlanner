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
import kz.studyplanner.viewmodel.TaskBackupUiState
import kz.studyplanner.viewmodel.TaskBackupViewModel
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TaskBackupReadTest {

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
            "read-backup-",
            ".json",
            context.cacheDir
        )

        onMain {
            viewModel = TaskBackupViewModel(repository)
            store.put("read-backup", viewModel)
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
    fun readsUtf8AndRemovesOptionalBom() = runBlocking {
        file.writeText(
            "\uFEFFПривет\nStudyPlanner",
            Charsets.UTF_8
        )

        assertEquals(
            "Привет\nStudyPlanner",
            repository.readBackup(
                context.contentResolver,
                Uri.fromFile(file)
            )
        )
    }

    @Test
    fun emptyFileIsRejected() = runBlocking {
        file.writeText("   ")

        try {
            repository.readBackup(
                context.contentResolver,
                Uri.fromFile(file)
            )

            fail("Empty file must be rejected")
        } catch (expected: IllegalArgumentException) {
            assertEquals(
                "The selected file is empty.",
                expected.message
            )
        }
    }

    @Test
    fun oversizedFileIsRejected() = runBlocking {
        file.writeBytes(
            ByteArray(
                TaskBackupRepository.MAX_FILE_SIZE_BYTES + 1
            )
        )

        try {
            repository.readBackup(
                context.contentResolver,
                Uri.fromFile(file)
            )

            fail("Oversized file must be rejected")
        } catch (expected: IllegalArgumentException) {
            assertTrue(
                expected.message.orEmpty().contains("1 MB")
            )
        }
    }

    @Test
    fun invalidUtf8IsRejected() = runBlocking {
        file.writeBytes(
            byteArrayOf(0xC3.toByte(), 0x28)
        )

        try {
            repository.readBackup(
                context.contentResolver,
                Uri.fromFile(file)
            )

            fail("Invalid UTF-8 must be rejected")
        } catch (expected: IllegalArgumentException) {
            assertEquals(
                "Backup file must be UTF-8 text.",
                expected.message
            )
        }
    }

    @Test
    fun oversizedExportIsRejectedBeforeChangingFile() =
        runBlocking {
            file.writeText("Keep this content")

            try {
                repository.writeBackup(
                    context.contentResolver,
                    Uri.fromFile(file),
                    "x".repeat(
                        TaskBackupRepository.MAX_FILE_SIZE_BYTES + 1
                    )
                )

                fail("Oversized export must be rejected")
            } catch (expected: IllegalArgumentException) {
                assertEquals(
                    "Keep this content",
                    file.readText()
                )
            }
        }

    @Test
    fun filePreviewDoesNotWriteUntilConfirmation() =
        runBlocking {
            val task = exampleTask()

            file.writeText(
                TaskBackupCodec.encode(listOf(task))
            )

            onMain {
                viewModel.previewImportFile(
                    Uri.fromFile(file),
                    context.contentResolver
                )
            }

            val preview = awaitIdle()

            assertNull(preview.error)

            assertEquals(
                listOf(task),
                preview.previewTasks
            )

            assertTrue(
                database.taskDao()
                    .getTasksForBackup()
                    .isEmpty()
            )

            onMain {
                viewModel.confirmImport()
            }

            val result = awaitIdle()

            assertNull(result.error)
            assertEquals(1, result.importedCount)

            val saved = database.taskDao()
                .getTasksForBackup()
                .single()

            assertEquals(
                task.copy(id = saved.id),
                saved
            )
        }

    @Test
    fun unreadableFileClearsPreviouslyPendingImport() =
        runBlocking {
            val content = TaskBackupCodec.encode(
                listOf(exampleTask())
            )

            onMain {
                viewModel.previewImport(content)
            }

            awaitIdle()

            val missing = File(
                context.cacheDir,
                "missing-${System.nanoTime()}.json"
            )

            onMain {
                viewModel.previewImportFile(
                    Uri.fromFile(missing),
                    context.contentResolver
                )
            }

            val state = awaitIdle()

            assertNotNull(state.error)
            assertNull(state.previewTasks)

            onMain {
                viewModel.confirmImport()
            }

            assertTrue(
                database.taskDao()
                    .getTasksForBackup()
                    .isEmpty()
            )
        }

    private fun exampleTask() = StudyTask(
        title = "Imported",
        course = "CSS 216",
        dueDate = "2026-12-01",
        notes = "Мои заметки",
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