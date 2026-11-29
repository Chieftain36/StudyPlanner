package kz.studyplanner.ui.screens

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import kz.studyplanner.data.StudyTask
import kz.studyplanner.viewmodel.TaskBackupUiState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TaskBackupScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun cancelDialogDoesNotRestoreTasks() {
        var restoreCalls = 0

        val state = mutableStateOf(
            TaskBackupUiState(
                previewTasks = listOf(exampleTask())
            )
        )

        showScreen(state) {
            restoreCalls++
        }

        composeRule.runOnIdle {
            assertEquals(0, restoreCalls)
        }

        composeRule.onNodeWithText("Restore tasks")
            .performScrollTo()
            .performClick()

        composeRule.onNodeWithText("Restore backup?")
            .assertIsDisplayed()

        composeRule.onNodeWithText("Cancel")
            .performClick()

        composeRule.onNodeWithText("Restore backup?")
            .assertDoesNotExist()

        composeRule.runOnIdle {
            assertEquals(0, restoreCalls)
        }
    }

    @Test
    fun confirmationRestoresOnceAndDisplaysResult() {
        var restoreCalls = 0

        val state = mutableStateOf(
            TaskBackupUiState(
                previewTasks = listOf(exampleTask())
            )
        )

        showScreen(state) {
            restoreCalls++

            state.value = TaskBackupUiState(
                importedCount = 1
            )
        }

        composeRule.onNodeWithText("Restore tasks")
            .performScrollTo()
            .performClick()

        composeRule.runOnIdle {
            assertEquals(0, restoreCalls)
        }

        composeRule.onNodeWithText("Restore")
            .performClick()

        composeRule.onNodeWithText("Restored tasks: 1")
            .performScrollTo()
            .assertIsDisplayed()

        composeRule.onNodeWithText("Tasks in backup: 1")
            .assertDoesNotExist()

        composeRule.runOnIdle {
            assertEquals(1, restoreCalls)
        }
    }

    @Test
    fun emptyBackupCannotBeRestoredFromScreen() {
        var restoreCalls = 0

        val state = mutableStateOf(
            TaskBackupUiState(
                previewTasks = emptyList()
            )
        )

        showScreen(state) {
            restoreCalls++
        }

        composeRule.onNodeWithText("Restore tasks")
            .performScrollTo()
            .assertIsNotEnabled()

        composeRule.runOnIdle {
            assertEquals(0, restoreCalls)
        }
    }

    private fun showScreen(
        state: State<TaskBackupUiState>,
        onConfirm: () -> Unit
    ) {
        composeRule.setContent {
            MaterialTheme {
                TaskBackupScreen(
                    uiState = state.value,
                    isPickerOpen = false,
                    onExport = {},
                    onImport = {},
                    onConfirmImport = onConfirm,
                    onCancelPreview = {},
                    onDismissMessage = {}
                )
            }
        }
    }

    private fun exampleTask() = StudyTask(
        title = "Restore test",
        course = "CSS 216",
        dueDate = "2026-12-01"
    )
}