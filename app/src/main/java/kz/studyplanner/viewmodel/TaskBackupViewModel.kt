package kz.studyplanner.viewmodel

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import kz.studyplanner.data.StudyTask
import kz.studyplanner.data.backup.TaskBackupRepository
import kz.studyplanner.data.local.PlannerDatabase

data class TaskBackupUiState(
    val isBusy: Boolean = false,
    val exportJson: String? = null,
    val exportSaved: Boolean = false,
    val previewTasks: List<StudyTask>? = null,
    val importedCount: Int? = null,
    val error: String? = null
)

class TaskBackupViewModel(
    private val repository: TaskBackupRepository
) : ViewModel() {

    private val _uiState =
        MutableStateFlow(TaskBackupUiState())

    val uiState = _uiState.asStateFlow()

    private var pendingImport: String? = null

    fun prepareExport() {
        runOperation {
            _uiState.update {
                it.copy(exportJson = null)
            }

            val content = repository.createBackup()

            _uiState.update {
                it.copy(exportJson = content)
            }
        }
    }

    fun exportToFile(
        uri: Uri,
        resolver: ContentResolver
    ) {
        runOperation {
            val content = repository.createBackup()

            repository.writeBackup(
                resolver,
                uri,
                content
            )

            _uiState.update {
                it.copy(
                    exportJson = null,
                    exportSaved = true
                )
            }
        }
    }

    fun previewImport(content: String) {
        runOperation {
            pendingImport = null

            _uiState.update {
                it.copy(previewTasks = null)
            }

            val tasks = repository.previewBackup(content)

            pendingImport = content

            _uiState.update {
                it.copy(previewTasks = tasks)
            }
        }
    }

    fun previewImportFile(
        uri: Uri,
        resolver: ContentResolver
    ) {
        runOperation {
            pendingImport = null

            _uiState.update {
                it.copy(previewTasks = null)
            }

            val content = repository.readBackup(
                resolver,
                uri
            )

            val tasks = repository.previewBackup(content)

            pendingImport = content

            _uiState.update {
                it.copy(previewTasks = tasks)
            }
        }
    }

    fun confirmImport() {
        if (_uiState.value.isBusy) return

        val content = pendingImport

        if (content == null) {
            _uiState.update {
                it.copy(
                    error = "Choose and preview a backup first."
                )
            }
            return
        }

        runOperation {
            val count = repository.restoreBackup(content)

            pendingImport = null

            _uiState.update {
                it.copy(
                    previewTasks = null,
                    importedCount = count
                )
            }
        }
    }

    fun cancelPreview() {
        if (_uiState.value.isBusy) return

        pendingImport = null

        _uiState.update {
            it.copy(
                previewTasks = null,
                importedCount = null,
                error = null
            )
        }
    }

    fun clearExport() {
        if (_uiState.value.isBusy) return

        _uiState.update {
            it.copy(exportJson = null)
        }
    }

    fun dismissMessage() {
        _uiState.update {
            it.copy(
                error = null,
                exportSaved = false,
                importedCount = null
            )
        }
    }

    private fun runOperation(
        action: suspend () -> Unit
    ) {
        if (_uiState.value.isBusy) return

        _uiState.update {
            it.copy(
                isBusy = true,
                error = null,
                exportSaved = false,
                importedCount = null
            )
        }

        viewModelScope.launch {
            try {
                action()
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: SecurityException) {
                _uiState.update {
                    it.copy(
                        error = "No permission to access this file. Choose another file or location."
                    )
                }
            } catch (exception: IOException) {
                _uiState.update {
                    it.copy(
                        error = "Could not read or write the backup file. Choose another file or location."
                    )
                }
            } catch (exception: SerializationException) {
                _uiState.update {
                    it.copy(
                        error = "Invalid backup JSON. Choose a StudyPlanner backup."
                    )
                }
            } catch (exception: IllegalArgumentException) {
                _uiState.update {
                    it.copy(
                        error = exception.message
                            ?: "Invalid backup data."
                    )
                }
            } catch (exception: Exception) {
                _uiState.update {
                    it.copy(
                        error = "Could not complete the backup operation. Please try again."
                    )
                }
            } finally {
                _uiState.update {
                    it.copy(isBusy = false)
                }
            }
        }
    }

    companion object {

        fun factory(
            context: Context
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                TaskBackupViewModel(
                    TaskBackupRepository(
                        PlannerDatabase.getDatabase(
                            context.applicationContext
                        ).taskDao()
                    )
                )
            }
        }
    }
}