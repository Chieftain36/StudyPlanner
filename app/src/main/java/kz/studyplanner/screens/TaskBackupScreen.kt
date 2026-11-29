package kz.studyplanner.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.time.LocalDate
import kz.studyplanner.viewmodel.TaskBackupUiState
import kz.studyplanner.viewmodel.TaskBackupViewModel

@Composable
fun TaskBackupRoute(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val resolver =
        context.applicationContext.contentResolver

    val backupViewModel: TaskBackupViewModel = viewModel(
        factory = TaskBackupViewModel.factory(context)
    )

    val uiState by backupViewModel
        .uiState
        .collectAsStateWithLifecycle()

    var isPickerOpen by rememberSaveable {
        mutableStateOf(false)
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/json"
        )
    ) { uri ->
        isPickerOpen = false

        if (uri != null) {
            backupViewModel.exportToFile(
                uri,
                resolver
            )
        }
    }

    TaskBackupScreen(
        uiState = uiState,
        isPickerOpen = isPickerOpen,
        onExport = {
            if (!uiState.isBusy && !isPickerOpen) {
                isPickerOpen = true

                exportLauncher.launch(
                    "studyplanner-backup-${LocalDate.now()}.json"
                )
            }
        },
        onDismissMessage = backupViewModel::dismissMessage,
        modifier = modifier
    )
}

@Composable
fun TaskBackupScreen(
    uiState: TaskBackupUiState,
    isPickerOpen: Boolean,
    onExport: () -> Unit,
    onDismissMessage: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Backup",
            style = MaterialTheme.typography.headlineLarge
        )

        Text(
            text = "Save a copy of your study tasks to a JSON file.",
            style = MaterialTheme.typography.bodyLarge
        )

        Card(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "What is included?",
                    style = MaterialTheme.typography.titleMedium
                )

                Text(
                    "All active and completed tasks, courses, deadlines and notes."
                )

                Text(
                    "Exporting does not change or delete your tasks."
                )
            }
        }

        Button(
            onClick = onExport,
            enabled = !uiState.isBusy && !isPickerOpen,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                if (uiState.isBusy) {
                    "Exporting..."
                } else {
                    "Export tasks"
                }
            )
        }

        if (uiState.isBusy) {
            CircularProgressIndicator()
            Text("Saving your backup...")
        }

        if (uiState.exportSaved) {
            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Backup saved.",
                        style = MaterialTheme.typography.titleMedium
                    )

                    TextButton(
                        onClick = onDismissMessage
                    ) {
                        Text("Dismiss")
                    }
                }
            }
        }

        uiState.error?.let { message ->
            Text(
                text = message,
                color = MaterialTheme.colorScheme.error
            )

            TextButton(
                onClick = onDismissMessage
            ) {
                Text("Dismiss")
            }
        }
    }
}