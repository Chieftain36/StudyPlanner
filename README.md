# StudyPlanner

Android application for managing study tasks, exploring programming questions and exporting or restoring task backups.

CSS 216 Mobile Application Development.

## Contributor

**Aibek Zhanat - [Chieftain36](https://github.com/Chieftain36)**

Contribution: task CRUD and validation, Compose screens and navigation, MVVM and StateFlow, Stack Exchange API integration, Coil avatars, Room persistence, DataStore preferences, JSON backup import/export, automated tests and documentation.

## Features

### Task planner

- Create, view, edit and delete tasks.
- Assign a course, deadline and personal notes.
- Search by task title or course.
- Filter all, active and completed tasks.
- Validate required fields and calendar dates.
- Confirm task deletion.
- Persist tasks and completion status with Room.

### Study Lab

- Browse Stack Overflow questions related to university courses.
- Choose Mobile Programming (Kotlin), DevOps (Docker) or Cloud Computing (AWS).
- Load data using Retrofit and Kotlin Serialization.
- Display loading, success, empty and error states with Retry.
- Load author avatars using Coil.
- Open the original question in a browser.
- Create a task with a prefilled question title, course, author and source link.
- Remember the selected topic using Preferences DataStore.

### Backup: advanced Android feature

The project implements **File Storage: JSON export and import** using the Android Storage Access Framework.

- Export all saved tasks through the system file creation dialog.
- Select a backup through the system document picker.
- Preview tasks before importing.
- Confirm restoration with an explicit dialog.
- Add restored tasks without overwriting existing tasks.
- Preserve titles, courses, deadlines, notes and completion status.
- Display the number of restored tasks.
- Reject malformed JSON, unsupported versions, invalid fields and dates.
- Validate UTF-8 text and enforce a 1 MB limit (1,048,576 bytes).
- Handle file access and picker launch errors.
- Perform file I/O on Dispatchers.IO and JSON conversion on Dispatchers.Default.

Restored tasks receive new database IDs. Importing the same file again creates additional copies, as stated in the confirmation dialog.

Backups contain tasks only; the selected Study Lab topic is stored separately in DataStore.

## Screenshots

| Tasks | Study Lab | Backup |
| --- | --- | --- |
| <img src="docs/screenshots/task-list.png" width="240" alt="Task planner"> | <img src="docs/screenshots/study-lab.png" width="240" alt="Study Lab"> | <img src="docs/screenshots/backup.png" width="240" alt="Backup export and import"> |

## Technologies

Kotlin, Jetpack Compose, Material 3, ViewModel, StateFlow, Navigation Compose, Coroutines, Flow, Retrofit, Kotlin Serialization, Coil, Room, KSP, Preferences DataStore, Storage Access Framework, JUnit and Compose UI tests.

## Architecture

The application follows MVVM. Screens display state and send callbacks. ViewModels coordinate operations and expose read-only StateFlow. Repositories provide access to data sources.

```text
Task screens
  -> PlannerViewModel -> TaskRepository -> TaskDao -> Room

StudyLabScreen
  -> StudyLabViewModel -> StudyLabRepository -> StudyLabApi -> REST API
                      -> StudyPreferencesRepository -> DataStore

TaskBackupScreen
  -> TaskBackupViewModel -> TaskBackupRepository -> TaskDao -> Room
                                               -> ContentResolver -> JSON file
                                               -> TaskBackupCodec
```

Room returns task changes through Flow. PlannerViewModel collects them and updates StateFlow; Compose observes it with collectAsStateWithLifecycle.

Form fields and list controls use rememberSaveable. Backup operations run in viewModelScope, with busy-state protection against overlapping actions. Selecting or previewing a file does not write tasks to Room. Confirmed restoration validates the complete document before performing a transactional batch insert.

## Project structure

```text
app/src/main/java/kz/studyplanner/
  MainActivity.kt
  data/
    StudyTask.kt
    StudyTopic.kt
    TaskRepository.kt
    StudyLabRepository.kt
    StudyPreferencesRepository.kt
    backup/
      TaskBackup.kt
      TaskBackupCodec.kt
      TaskBackupRepository.kt
    local/
      TaskDao.kt
      PlannerDatabase.kt
    remote/
      ApiClient.kt
      StudyLabApi.kt
      QuestionResponse.kt
  viewmodel/
    PlannerViewModel.kt
    StudyLabViewModel.kt
    TaskBackupViewModel.kt
  screens/
    TaskListScreen.kt
    TaskFormScreen.kt
    StudyLabScreen.kt
    TaskBackupScreen.kt
  navigation/
    PlannerNavigation.kt
    StudyLabNavigation.kt
  ui/theme/
```

Files in screens/ declare the package kz.studyplanner.ui.screens. Task details are implemented inside PlannerNavigation.kt. TaskBackupScreen.kt also contains the route composable that connects its ViewModel and document pickers.

## REST API

Study Lab uses the [Stack Exchange questions endpoint](https://api.stackexchange.com/docs/questions).

Base URL: `https://api.stackexchange.com/2.3/`

Request parameters: `site=stackoverflow`, `sort=votes`, `order=desc`, `pagesize=20`, `filter=withbody` and `tagged=<topic tag>`.

Tags: `kotlin`, `docker`, `amazon-web-services`.

The repository checks API error responses, filters incomplete questions and respects the server's backoff value before the next request. API access is subject to service quotas.

## Storage

- **Room:** tasks table in study_planner.db; observable reads and CRUD operations.
- **DataStore:** selected_topic preference.
- **JSON document:** a portable task backup selected by the user through the system picker.

The system picker grants access to the selected document. No broad storage permission is requested.

### Backup format

```json
{
  "formatVersion": 1,
  "tasks": [
    {
      "title": "Review coroutines",
      "course": "Mobile Programming",
      "dueDate": "2026-12-01",
      "notes": "Read examples and write my own explanation.",
      "isCompleted": false
    }
  ]
}
```

formatVersion describes the JSON format and is separate from the Room schema version. Database IDs are intentionally excluded. An empty task array is valid and shown as an empty preview; the Restore button is disabled for it.

## Navigation

Bottom tabs: **Tasks**, **Study Lab**, **Backup**.

Task routes: `tasks`, `new`, `task/{taskId}`, `edit/{taskId}`. Task IDs are Long arguments.

Study Lab routes: `questions` and `study_task` with title, course, link and author arguments encoded using Uri.encode.

Backup uses the `backup` route, system file pickers and a restoration confirmation dialog.

## Run

1. Clone the repository:

   ```powershell
   git clone https://github.com/Chieftain36/StudyPlanner.git
   ```

2. Open StudyPlanner in Android Studio.
3. Install Android SDK 37 if requested.
4. Use the bundled Android Studio JDK and sync Gradle.
5. Select an emulator or device with Android API 26 or later.
6. Run the app configuration.

## Build and tests

From the project root:

```powershell
.\gradlew.bat assembleDebug testDebugUnitTest assembleDebugAndroidTest
```

Start an emulator or connect a device, then run:

```powershell
.\gradlew.bat connectedDebugAndroidTest
```

Local tests cover API JSON decoding and backup serialization, including invalid input.

Android tests cover Room CRUD and persistence, ViewModel validation and state updates, API repository error handling and retries, DataStore preferences, file reading and writing, UTF-8 and size validation, transactional imports, confirmation and cancellation, picker failures and saved Compose state.

Integration tests export tasks to a real file, restore into a separate database and verify the data after closing and reopening that database. They also verify recovery after invalid input and the documented repeated-import behavior.

Data tests use separate temporary databases and files. API repository tests use a fake API and do not require internet.

## Defense demonstration

1. Create a task, edit it and mark it completed.
2. Force-stop and reopen the app; verify the task remains.
3. Open Study Lab, switch topics and show questions and avatars.
4. Open an original question and create a study task from it.
5. Select DevOps, restart the app and verify the selected topic remains.
6. Disable internet, switch topics, show the error, enable internet and press Retry.
7. Open Backup and export tasks to Downloads.
8. Select the exported file and review its task count, fields and statuses.
9. Open the restoration dialog and press Cancel; verify no tasks were added.
10. Confirm restoration and show the reported count and added tasks.
11. Restart the app and verify restored tasks remain.
12. Show GitHub history and explain the contributed implementation.

## Limitations

- Tasks are local; there is no account or automatic cloud synchronization.
- Study Lab needs internet; question lists are not cached for offline browsing.
- Stack Overflow questions are independent learning resources, not official university assignments.
- Backups use JSON format version 1 and are limited to 1 MB.
- Imports append tasks and do not deduplicate or overwrite them.
- Unconfirmed preview data is held in the ViewModel and must be selected again after process termination.
- Clearing app storage or uninstalling removes local Room and DataStore data. A separately exported backup remains in its chosen location.
