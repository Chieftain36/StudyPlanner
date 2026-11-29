package kz.studyplanner.data.backup

import java.time.LocalDate
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kz.studyplanner.data.StudyTask

object TaskBackupCodec {

    private const val FORMAT_VERSION = 1

    private val datePattern =
        Regex("""\d{4}-\d{2}-\d{2}""")

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
    }

    fun encode(tasks: List<StudyTask>): String {
        val document = TaskBackupDocument(
            formatVersion = FORMAT_VERSION,
            tasks = tasks.map { task ->
                TaskBackupItem(
                    title = task.title,
                    course = task.course,
                    dueDate = task.dueDate,
                    notes = task.notes,
                    isCompleted = task.isCompleted
                )
            }
        )

        return json.encodeToString(document)
    }

    fun decode(content: String): List<StudyTask> {
        val document =
            json.decodeFromString<TaskBackupDocument>(content)

        require(document.formatVersion == FORMAT_VERSION) {
            "Unsupported backup version: ${document.formatVersion}."
        }

        return document.tasks.mapIndexed { index, item ->
            val number = index + 1
            val date = item.dueDate.trim()

            require(item.title.isNotBlank()) {
                "Task $number: title is missing."
            }

            require(item.course.isNotBlank()) {
                "Task $number: course is missing."
            }

            require(
                datePattern.matches(date) &&
                        runCatching {
                            LocalDate.parse(date)
                        }.isSuccess
            ) {
                "Task $number: invalid date. Use YYYY-MM-DD."
            }

            StudyTask(
                id = 0,
                title = item.title.trim(),
                course = item.course.trim(),
                dueDate = date,
                notes = item.notes,
                isCompleted = item.isCompleted
            )
        }
    }
}