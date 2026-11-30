package kz.studyplanner.data.backup

import android.net.Uri
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kz.studyplanner.data.StudyTask
import kz.studyplanner.data.TaskRepository
import kz.studyplanner.data.local.PlannerDatabase
import kz.studyplanner.viewmodel.TaskBackupUiState
import kz.studyplanner.viewmodel.TaskBackupViewModel
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TaskBackupIntegrationTest {

    private var sourceDatabase: PlannerDatabase? = null
    private var targetDatabase: PlannerDatabase? = null

    private lateinit var sourceName: String
    private lateinit var targetName: String
    private lateinit var file: File

    private val stores = mutableListOf<ViewModelStore>()

    private val context
        get() = InstrumentationRegistry
            .getInstrumentation()
            .targetContext

    @Before
    fun setUp() {
        val suffix = UUID.randomUUID().toString()

        sourceName = "backup-integration-source-$suffix.db"
        targetName = "backup-integration-target-$suffix.db"

        sourceDatabase = openDatabase(sourceName)
        targetDatabase = openDatabase(targetName)

        file = File.createTempFile(
            "backup-integration-",
            ".json",
            context.cacheDir
        )
    }

    @After
    fun tearDown() {
        clearViewModels()

        sourceDatabase?.close()
        targetDatabase?.close()

        file.delete()

        context.deleteDatabase(sourceName)
        context.deleteDatabase(targetName)
    }

    @Test
    fun exportFileRestoresIntoAnotherDatabaseAndSurvivesReopen() =
        runBlocking {
            val source = checkNotNull(sourceDatabase)
            val sourceTasks = TaskRepository(source.taskDao())

            sourceTasks.addTask(
                "Review Kotlin",
                "Mobile Programming",
                "2026-12-01",
                "Мои заметки\nhttps://example.com/question"
            )

            val completedId = sourceTasks.addTask(
                "Learn Docker",
                "DevOps",
                "2026-12-02",
                "Keep completion status"
            )

            sourceTasks.toggleTaskCompletion(completedId)

            val expected = source.taskDao()
                .getTasksForBackup()
                .map { it.copy(id = 0) }

            val exportViewModel = newViewModel(source)

            onMain {
                exportViewModel.exportToFile(
                    Uri.fromFile(file),
                    context.contentResolver
                )
            }

            val exportState = awaitIdle(exportViewModel)

            assertNull(exportState.error)
            assertTrue(exportState.exportSaved)
            assertTrue(file.length() > 0)

            clearViewModels()
            source.close()
            sourceDatabase = null

            val target = checkNotNull(targetDatabase)

            val existingId = TaskRepository(
                target.taskDao()
            ).addTask(
                "Existing task",
                "CSS 216",
                "2026-12-10",
                "Do not overwrite"
            )

            val existing = target.taskDao()
                .getTasksForBackup()
                .single()

            val importViewModel = newViewModel(target)

            onMain {
                importViewModel.previewImportFile(
                    Uri.fromFile(file),
                    context.contentResolver
                )
            }

            val preview = awaitIdle(importViewModel)

            assertNull(preview.error)
            assertEquals(expected, preview.previewTasks)

            assertEquals(
                listOf(existing),
                target.taskDao().getTasksForBackup()
            )

            onMain {
                importViewModel.confirmImport()
            }

            val result = awaitIdle(importViewModel)

            assertNull(result.error)
            assertEquals(2, result.importedCount)

            clearViewModels()
            target.close()
            targetDatabase = null

            targetDatabase = openDatabase(targetName)

            val saved = checkNotNull(targetDatabase)
                .taskDao()
                .getTasksForBackup()

            assertEquals(3, saved.size)

            assertEquals(
                existing,
                saved.single { it.id == existingId }
            )

            assertEquals(
                expected,
                saved.filterNot {
                    it.id == existingId
                }.map {
                    it.copy(id = 0)
                }
            )

            assertEquals(
                saved.size,
                saved.map { it.id }.toSet().size
            )

            assertTrue(
                saved.all { it.id > 0 }
            )
        }

    @Test
    fun invalidFileChangesNothingAndCorrectedFileCanBeRestored() =
        runBlocking {
            val target = checkNotNull(targetDatabase)

            TaskRepository(target.taskDao()).addTask(
                "Existing",
                "CSS",
                "2026-12-10",
                "Keep"
            )

            val before = target.taskDao()
                .getTasksForBackup()

            val valid = StudyTask(
                title = "Valid",
                course = "Cloud",
                dueDate = "2026-12-01",
                notes = "Saved note",
                isCompleted = true
            )

            val invalid = valid.copy(
                title = "Invalid",
                dueDate = "2026-02-30"
            )

            file.writeText(
                TaskBackupCodec.encode(
                    listOf(valid, invalid)
                ),
                Charsets.UTF_8
            )

            val viewModel = newViewModel(target)

            onMain {
                viewModel.previewImportFile(
                    Uri.fromFile(file),
                    context.contentResolver
                )
            }

            assertNotNull(
                awaitIdle(viewModel).error
            )

            onMain {
                viewModel.confirmImport()
            }

            assertEquals(
                before,
                target.taskDao().getTasksForBackup()
            )

            file.writeText(
                TaskBackupCodec.encode(listOf(valid)),
                Charsets.UTF_8
            )

            onMain {
                viewModel.previewImportFile(
                    Uri.fromFile(file),
                    context.contentResolver
                )
            }

            assertNull(
                awaitIdle(viewModel).error
            )

            onMain {
                viewModel.confirmImport()
            }

            val result = awaitIdle(viewModel)

            assertNull(result.error)
            assertEquals(1, result.importedCount)

            val saved = target.taskDao()
                .getTasksForBackup()

            assertEquals(2, saved.size)
            assertTrue(saved.containsAll(before))

            assertEquals(
                valid,
                saved.single {
                    it.title == "Valid"
                }.copy(id = 0)
            )
        }

    @Test
    fun importingSameFileTwiceAddsCopiesWithDifferentIds() =
        runBlocking {
            val target = checkNotNull(targetDatabase)

            val task = StudyTask(
                title = "Repeated import",
                course = "CSS",
                dueDate = "2026-12-01",
                notes = "Keep notes",
                isCompleted = true
            )

            file.writeText(
                TaskBackupCodec.encode(listOf(task)),
                Charsets.UTF_8
            )

            val viewModel = newViewModel(target)

            repeat(2) {
                onMain {
                    viewModel.previewImportFile(
                        Uri.fromFile(file),
                        context.contentResolver
                    )
                }

                assertNull(
                    awaitIdle(viewModel).error
                )

                onMain {
                    viewModel.confirmImport()
                }

                val result = awaitIdle(viewModel)

                assertNull(result.error)
                assertEquals(1, result.importedCount)
            }

            val saved = target.taskDao()
                .getTasksForBackup()

            assertEquals(2, saved.size)

            assertNotEquals(
                saved[0].id,
                saved[1].id
            )

            assertEquals(
                listOf(task, task),
                saved.map { it.copy(id = 0) }
            )
        }

    private fun openDatabase(
        name: String
    ): PlannerDatabase {
        return Room.databaseBuilder(
            context,
            PlannerDatabase::class.java,
            name
        ).build()
    }

    private fun newViewModel(
        database: PlannerDatabase
    ): TaskBackupViewModel {
        lateinit var viewModel: TaskBackupViewModel

        onMain {
            val store = ViewModelStore()

            viewModel = TaskBackupViewModel(
                TaskBackupRepository(database.taskDao())
            )

            store.put("integration-backup", viewModel)
            stores.add(store)
        }

        return viewModel
    }

    private fun clearViewModels() {
        onMain {
            stores.forEach {
                it.clear()
            }

            stores.clear()
        }
    }

    private fun onMain(action: () -> Unit) {
        InstrumentationRegistry
            .getInstrumentation()
            .runOnMainSync {
                action()
            }
    }

    private suspend fun awaitIdle(
        viewModel: TaskBackupViewModel
    ): TaskBackupUiState = withTimeout(10000) {
        viewModel.uiState.first {
            !it.isBusy
        }
    }
}