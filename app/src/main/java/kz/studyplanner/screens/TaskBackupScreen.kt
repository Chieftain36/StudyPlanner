package kz.studyplanner.ui.screens

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDate
import kz.studyplanner.data.StudyTask
import kz.studyplanner.viewmodel.TaskBackupUiState
import kz.studyplanner.viewmodel.TaskBackupViewModel

internal fun launchBackupPicker(
    action: () -> Unit,
    onError: (String) -> Unit
) {
    try {
        action()
    } catch (exception: ActivityNotFoundException) {
        onError(
            "No file manager is available on this device."
        )
    } catch (exception: SecurityException) {
        onError(
            "The system blocked access to the file picker. Please try again."
        )
    }
}

@Composable
fun TaskBackupRoute(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val resolver = context.applicationContext.contentResolver

    val backupViewModel: TaskBackupViewModel = viewModel(
        factory = TaskBackupViewModel.factory(context)
    )

    val uiState by backupViewModel
        .uiState
        .collectAsStateWithLifecycle()

    var isPickerOpen by rememberSaveable {
        mutableStateOf(false)
    }

    var pickerError by rememberSaveable {
        mutableStateOf<String?>(null)
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/json"
        )
    ) { uri ->
        isPickerOpen = false

        if (uri != null) {
            backupViewModel.exportToFile(uri, resolver)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        isPickerOpen = false

        if (uri != null) {
            backupViewModel.previewImportFile(uri, resolver)
        }
    }

    fun openPicker(action: () -> Unit) {
        if (uiState.isBusy || isPickerOpen) {
            return
        }

        pickerError = null
        backupViewModel.dismissMessage()
        isPickerOpen = true

        launchBackupPicker(action) { message ->
            isPickerOpen = false
            pickerError = message
        }
    }

    TaskBackupScreen(
        uiState = uiState.copy(
            error = pickerError ?: uiState.error
        ),
        isPickerOpen = isPickerOpen,
        onExport = {
            openPicker {
                exportLauncher.launch(
                    "studyplanner-backup-${LocalDate.now()}.json"
                )
            }
        },
        onImport = {
            openPicker {
                importLauncher.launch(
                    arrayOf(
                        "application/json",
                        "text/plain",
                        "application/octet-stream"
                    )
                )
            }
        },
        onConfirmImport = backupViewModel::confirmImport,
        onCancelPreview = backupViewModel::cancelPreview,
        onDismissMessage = {
            pickerError = null
            backupViewModel.dismissMessage()
        },
        modifier = modifier
    )
}

@Composable
fun TaskBackupScreen(
    uiState: TaskBackupUiState,
    isPickerOpen: Boolean,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onConfirmImport: () -> Unit,
    onCancelPreview: () -> Unit,
    onDismissMessage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val actionsEnabled =
        !uiState.isBusy && !isPickerOpen

    val previewTasks = uiState.previewTasks

    var showRestoreDialog by rememberSaveable {
        mutableStateOf(false)
    }

    LaunchedEffect(previewTasks) {
        if (previewTasks == null) {
            showRestoreDialog = false
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Backup",
                    style = MaterialTheme.typography.headlineLarge
                )

                Text(
                    text = "Export your saved tasks or restore them from a backup.",
                    style = MaterialTheme.typography.bodyLarge
                )

                Text(
                    text = "JSON files up to 1 MB.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        item {
            Card(Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "What is included?",
                        style = MaterialTheme.typography.titleMedium
                    )

                    Text(
                        "All saved active and completed tasks, courses, deadlines and notes."
                    )

                    Text(
                        "Exporting and previewing do not change your saved tasks."
                    )
                }
            }
        }

        item {
            Button(
                onClick = onExport,
                enabled = actionsEnabled,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Export tasks")
            }
        }

        item {
            OutlinedButton(
                onClick = onImport,
                enabled = actionsEnabled,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Import tasks")
            }
        }

        if (uiState.isBusy) {
            item {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator()
                    Text("Processing backup...")
                }
            }
        }

        if (uiState.exportSaved) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Backup saved.",
                            style = MaterialTheme.typography.titleMedium
                        )

                        TextButton(onClick = onDismissMessage) {
                            Text("Dismiss")
                        }
                    }
                }
            }
        }

        uiState.importedCount?.let { count ->
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Restored tasks: $count",
                            style = MaterialTheme.typography.titleMedium
                        )

                        Text("Open Tasks to view them.")

                        TextButton(onClick = onDismissMessage) {
                            Text("Dismiss")
                        }
                    }
                }
            }
        }

        uiState.error?.let { message ->
            item {
                Column {
                    Text(
                        text = message,
                        color = MaterialTheme.colorScheme.error
                    )

                    TextButton(onClick = onDismissMessage) {
                        Text("Dismiss")
                    }
                }
            }
        }

        if (previewTasks != null) {
            item {
                Card(Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Import preview",
                            style = MaterialTheme.typography.titleLarge
                        )

                        Text(
                            "Tasks in backup: ${previewTasks.size}"
                        )

                        Text(
                            "Preview only. No tasks have been added."
                        )

                        Button(
                            onClick = {
                                showRestoreDialog = true
                            },
                            enabled = actionsEnabled &&
                                    previewTasks.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Restore tasks")
                        }

                        TextButton(
                            onClick = onCancelPreview,
                            enabled = actionsEnabled
                        ) {
                            Text("Close preview")
                        }
                    }
                }
            }

            if (previewTasks.isEmpty()) {
                item {
                    Text("No tasks in this backup.")
                }
            } else {
                items(previewTasks) { task ->
                    BackupTaskPreviewCard(task)
                }
            }
        }
    }

    if (showRestoreDialog && !previewTasks.isNullOrEmpty()) {
        AlertDialog(
            onDismissRequest = {
                showRestoreDialog = false
            },
            title = {
                Text("Restore backup?")
            },
            text = {
                Text(
                    "Add ${previewTasks.size} tasks to your planner? " +
                            "Existing tasks will stay unchanged. " +
                            "Importing the same backup again creates additional copies."
                )
            },
            confirmButton = {
                TextButton(
                    enabled = actionsEnabled,
                    onClick = {
                        showRestoreDialog = false
                        onConfirmImport()
                    }
                ) {
                    Text("Restore")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showRestoreDialog = false
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun BackupTaskPreviewCard(
    task: StudyTask
) {
    Card(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = task.title,
                style = MaterialTheme.typography.titleMedium
            )

            Text(
                text = task.course,
                color = MaterialTheme.colorScheme.primary
            )

            Text("Due: ${task.dueDate}")

            Text(
                if (task.isCompleted) {
                    "Completed"
                } else {
                    "Active"
                }
            )

            if (task.notes.isNotBlank()) {
                Text(
                    text = task.notes,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}