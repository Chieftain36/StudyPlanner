package kz.studyplanner.data.backup

import kotlinx.serialization.Serializable

@Serializable
data class TaskBackupDocument(
    val formatVersion: Int,
    val tasks: List<TaskBackupItem>
)

@Serializable
data class TaskBackupItem(
    val title: String,
    val course: String,
    val dueDate: String,
    val notes: String = "",
    val isCompleted: Boolean = false
)