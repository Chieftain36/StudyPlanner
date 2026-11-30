package kz.studyplanner.ui.screens

import android.content.ActivityNotFoundException
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import kz.studyplanner.data.StudyTask
import kz.studyplanner.viewmodel.TaskBackupUiState
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TaskBackupRecoveryTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun unavailableFileManagerReportsErrorAndAllowsRetry() {
        val errors = mutableListOf<String>()
        var launches = 0

        launchBackupPicker(
            action = {
                throw ActivityNotFoundException()
            },
            onError = {
                errors.add(it)
            }
        )

        assertEquals(1, errors.size)

        assertTrue(
            errors.single().contains("No file manager")
        )

        launchBackupPicker(
            action = {
                launches++
            },
            onError = {
                errors.add(it)
            }
        )

        assertEquals(1, launches)
        assertEquals(1, errors.size)
    }

    @Test
    fun blockedPickerReportsErrorInsteadOfThrowing() {
        val errors = mutableListOf<String>()

        launchBackupPicker(
            action = {
                throw SecurityException()
            },
            onError = {
                errors.add(it)
            }
        )

        assertEquals(1, errors.size)

        assertTrue(
            errors.single().contains("blocked")
        )
    }

    @Test
    fun clearingPreviewDoesNotReuseOldConfirmationForNewPreview() {
        var restoreCalls = 0

        val state = mutableStateOf(
            TaskBackupUiState(
                previewTasks = listOf(exampleTask())
            )
        )

        composeRule.setContent {
            MaterialTheme {
                TaskBackupScreen(
                    uiState = state.value,
                    isPickerOpen = false,
                    onExport = {},
                    onImport = {},
                    onConfirmImport = {
                        restoreCalls++
                    },
                    onCancelPreview = {},
                    onDismissMessage = {}
                )
            }
        }

        composeRule.onNodeWithText("Restore tasks")
            .performScrollTo()
            .performClick()

        composeRule.onNodeWithText("Restore backup?")
            .assertIsDisplayed()

        composeRule.runOnIdle {
            state.value = TaskBackupUiState()
        }

        composeRule.waitForIdle()

        composeRule.runOnIdle {
            state.value = TaskBackupUiState(
                previewTasks = listOf(
                    exampleTask().copy(
                        title = "New preview"
                    )
                )
            )
        }

        composeRule.onNodeWithText("Restore backup?")
            .assertDoesNotExist()

        composeRule.runOnIdle {
            assertEquals(0, restoreCalls)
        }
    }

    @Test
    fun savedConfirmationStateRestoresWithoutImportingAutomatically() {
        var restoreCalls = 0

        val restorationTester =
            StateRestorationTester(composeRule)

        val state = TaskBackupUiState(
            previewTasks = listOf(exampleTask())
        )

        restorationTester.setContent {
            MaterialTheme {
                TaskBackupScreen(
                    uiState = state,
                    isPickerOpen = false,
                    onExport = {},
                    onImport = {},
                    onConfirmImport = {
                        restoreCalls++
                    },
                    onCancelPreview = {},
                    onDismissMessage = {}
                )
            }
        }

        composeRule.onNodeWithText("Restore tasks")
            .performScrollTo()
            .performClick()

        restorationTester.emulateSavedInstanceStateRestore()

        composeRule.onNodeWithText("Restore backup?")
            .assertIsDisplayed()

        composeRule.runOnIdle {
            assertEquals(0, restoreCalls)
        }
    }

    private fun exampleTask() = StudyTask(
        title = "Recovery test",
        course = "CSS 216",
        dueDate = "2026-12-01"
    )
}