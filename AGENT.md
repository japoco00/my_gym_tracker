# MyGymTracker - AI Agent Guidelines

## 1. Project Overview & Tech Stack
- **Platform**: Android (Min SDK 26, Compile SDK 37.2, Target SDK 37, JVM 17)
- **Language**: Kotlin 2.5 via AGP 9 built-in Kotlin (no `kotlin-android` plugin)
- **UI Toolkit**: Jetpack Compose with Material 3 (Expressive APIs); charts with Vico (`compose-m3`); home screen widgets with Glance; images and GIFs with Coil 3
- **Architecture**: Clean layered MVVM (`domain`, `data`, `di`, feature-organized `ui`) with Manual Dependency Injection
- **Persistence**: Room (SQLite) for routines and workouts; Preferences DataStore for user settings
- **Navigation**: Jetpack Navigation Compose with Kotlin Serialization (`kotlinx.serialization`) type-safe routes
- **Concurrency**: Kotlin Coroutines & `Flow` / `StateFlow`
- **Versions**: `gradle/libs.versions.toml` is the single source.
  - The Compose BOM sets every Compose version, `material3` (1.5, with the Expressive components) included; it requires Compile SDK 37.2.
  - Vico tracks recent Compose and Kotlin releases: upgrade Vico, the Compose BOM and Kotlin together, keeping the BOM at least as new as the one Vico requires.

---

## 2. Package Structure

```text
com.jacopo.mygymtracker
├── MyApplication.kt      # Owns AppContainer and Coil's image loader; creates notification channels; links the library and keeps the widgets updated
├── MainActivity.kt       # Single-activity Compose host; applies the theme from MainViewModel
├── MainViewModel.kt      # App-wide state the activity needs: settings (theme), screens asked for by widgets
├── di/                   # AppContainer + CreationExtras.appContainer()
├── domain/
│   ├── history/          # Pure history math: workouts grouped by week and by day, week streaks, month grids
│   ├── home/             # Pure Home logic: greeting, up-next routine, stats for the tiles
│   ├── model/            # Pure Kotlin business models
│   ├── plates/           # Pure plate math: the barbell (bar + owned plates), which plates to load on each side
│   ├── progress/         # Pure progress math: e1RM, volume, personal records, rep maxes
│   └── warmup/           # Pure warm-up math: ramp-up sets towards a working weight
├── data/
│   ├── backup/           # @Serializable DTOs: the backup file format
│   ├── library/          # ExerciseLibrary: the read-only exercise library bundled in assets/exdb/
│   ├── local/            # AppDatabase, migrations, dao/, entity/ (tables, @Relation POJOs, query rows)
│   ├── mapper/           # Entity <-> Domain and Backup <-> Domain extensions
│   └── repository/       # Repositories exposing Domain models & Flows (Room, DataStore)
├── resttimer/            # Rest timer: controller, foreground service, notifications
├── widget/               # Home screen widgets (Glance): their data, layouts and requests to the app
└── ui/
    ├── MyGymTrackerApp.kt  # App shell: floating dock + AppNavHost
    ├── components/       # Shared, feature-agnostic composables
    ├── format/           # Display formatting: dates, durations, weights, enum labels
    ├── navigation/       # AppNavHost, TopLevelDestination, one *Navigation.kt per feature
    ├── <feature>/        # home, routines, workout, history, progress, bodyweight, exercises, settings (list + detail screens together)
    └── theme/            # Material 3 Theme, Color, Typography
```

---

## 3. Dependency Injection Policy
- **Manual DI via `AppContainer`**: All app-scoped singletons (database, repositories, settings DataStore, `RestTimerController`) are lazily created inside [`AppContainer`](class://com.jacopo.mygymtracker.di.AppContainer), held by [`MyApplication`](class://com.jacopo.mygymtracker.MyApplication). Its `applicationScope` runs work that must outlive a screen.
- **No external DI frameworks**: keep all wiring in `AppContainer`; do NOT introduce Hilt, Dagger, Koin, or similar DI libraries.
- **ViewModel Creation**: Each ViewModel's `companion object` exposes a `Factory`, or `factory(id)` when it needs a route argument, built with `viewModelFactory { initializer { ... } }` and resolving dependencies via `CreationExtras.appContainer()`. Repositories reach ViewModels only through the container.
- **Room repositories take the `AppDatabase`**, not DAOs, and get their DAOs from it (`database.exerciseDao()`), so the container and tests build each one with a single argument (plus the library for `ExerciseRepository`).

---

## 4. Data & Persistence Guidelines

### 4.1 Strict Three-Tier Model Separation
1. **`data/local/entity/*.kt`**: Room entities (`@Entity` with explicit `tableName`), `@Relation` POJOs and query result rows. One type per file.
2. **`domain/`**: Pure, immutable Kotlin models and logic (`val` properties, `List<T>`). Imports stay within Kotlin and `java.*`: no `android.*`, `androidx.room.*` or `androidx.compose.*`.
3. **`data/mapper/EntityMappers.kt`**: Bidirectional extension functions (`toEntity()`, `toDomain()`) live in the `data` layer so `domain` never depends on `data`. A plan and a log convert through `PlannedSet.toLoggedSet()` / `LoggedSet.toPlannedSet()` (`domain/model/WorkoutSession.kt`); the UI chains them with `SetUiState.toLoggedSet()` / `LoggedSet.toUiState()` (`ExerciseEdits.kt`) instead of copying fields by hand.
4. **`ui/<feature>/`**: Immutable presentation state (`*UiState`) consumed by Compose screens.

### 4.2 Relational Model & Catalog Rules
- **Exercise Catalog**: [`ExerciseEntity`](class://com.jacopo.mygymtracker.data.local.entity.ExerciseEntity) is the global exercise catalog ("your exercises"), unique by name ignoring case. Names are stored normalised (trimmed, single spaces); compare them with `isSameExerciseName` (`domain/model/Exercise.kt`), never by hand. Routines and workouts reference it; it never holds a `routineId`. A nullable `libraryId` links an exercise to its exercise library entry (see 4.6).
- **Ownership cascades**: `routines → routine_exercises → planned_sets` and `workout_sessions → workout_exercises → logged_sets` use `onDelete = CASCADE`.
- **Catalog references RESTRICT**: `routine_exercises.exerciseId` and `workout_exercises.exerciseId` block deleting an exercise still in use; `ExerciseRepository` checks first so the UI can explain why.
- **History outlives routines**: `workout_sessions.routineId` is `SET_NULL` and `routineName` is a snapshot taken at start.
- **Rest per exercise**: `routine_exercises.restSeconds` and `workout_exercises.restSeconds` are nullable; `null` means the settings default. A workout copies the routine's value at start; workout edits reach the routine only through "update routine" after finishing.
- **Supersets**: `routine_exercises.supersetId` and `workout_exercises.supersetId` are nullable; exercises sharing one form a superset (an id means nothing outside its routine or workout). It travels between routine and workout like `restSeconds`. Change it only through `linkSuperset` / `unlinkSuperset` / `removeExercise` (`ui/components/SupersetEdits.kt`): they keep a superset's exercises together and undo one left with a single exercise. Letters (A, B…) come from `supersetLetters()` (`domain/model/Supersets.kt`), never from the id.
- **Notes**: `routines.note`, `workout_sessions.note` and `workout_exercises.note` are nullable (`null` = none). A routine's note stays on the routine; workouts start without one. The UI holds a note as typed and saves it through `toSavedNote()` (`ui/components/NoteField.kt`): trimmed, `null` when blank. `exercises.note` belongs to the catalog exercise; nothing written during a workout goes there.
- **Warm-up sets never count**: they're left out of volume, personal records and progress charts. In Kotlin go through `domain/progress` (`volumeKg()`, the record and progress functions); SQL aggregates such as `WorkoutDao`'s history volume must skip `type = 'WARM_UP'` themselves.
- **Writing exercise lists**: Replace a routine's or a workout's exercises only through the `RoutineDao.writeExercises` / `WorkoutDao.writeExercises` extensions, shared by the repositories and the backup import. Insert a new routine or workout together with its exercises through `RoutineDao.insertWithExercises` / `WorkoutDao.insertWithExercises` (starting a workout, the imports), inside the caller's transaction.
- **Ordering**: Ordered children store a `position`. `@Relation` results come back unordered, so mappers sort by `position`; on save, list order becomes `position`.
- **Indexing**: Index every foreign key column (`indices = [Index("...")]`).

### 4.3 Schema & Migrations
- Version 4 is the baseline; versions 1-3 are dropped destructively (development data only).
- Every entity change from version 4 on: bump the version in [`AppDatabase`](class://com.jacopo.mygymtracker.data.local.AppDatabase), ship a `Migration` (or `@AutoMigration`) with a `MigrationsTest` case, and commit the exported schema JSON in `app/schemas/`. User history must survive app updates.
- There is no catalog seed: a new install starts with no exercises, and the user fills the catalog from the exercise library (or by creating their own).

### 4.4 Settings & Units
- `SettingsRepository` wraps Preferences DataStore and exposes `Flow<UserSettings>`. Change settings with `update { it.copy(...) }`: it writes every key in one DataStore edit, so related fields (rest and plates per unit) change together. Backup restore uses `replaceAll`.
- Weights are stored in kilograms everywhere. Convert only at the UI edge through `WeightUnit` (`format`, `fromKg`, `toKg`).
- Owned plates and the bar's weight are stored per unit (`UserSettings.plates`, `UserSettings.barWeights`); Settings offers `WeightUnit.barOptions`, and `defaultBar` (20 kg / 45 lb) applies until one is picked. `UserSettings.currentBarbell` hands both to the UI as one `BarbellSetup`. `domain/plates/platesPerSide(total, barbell)` takes the bar off, then splits the rest greedily into plates for each side; it returns `null` when the weight is lighter than the bar. `SetTable` shows it under the weight being typed, for exercises flagged `isBarbell`.
- Enums persisted by name (`WeightUnit`, `ThemeMode` in settings; `SetType` in the database and SQL): never rename an entry.
- Theme: `MainActivity` reads `ThemeMode` and dynamic colour from `MainViewModel` and holds the first frame until settings load, so the app never draws in the wrong theme. It also re-applies `enableEdgeToEdge` so the system bar icons follow the app theme, not the system's.
- Workout settings are read by `WorkoutViewModel` into `WorkoutUiState`: `autoStartRest` (off: each exercise shows a start button) and `keepScreenOn` (`Modifier.keepScreenOn()` on the workout screen, no wake lock).

### 4.5 Backup
- `BackupRepository` exports settings, the catalog, routines and finished workouts to one JSON `BackupFile`, and imports it back. Import validates the whole file, then replaces everything in one transaction; it refuses while a workout is in progress.
- The `@Serializable` DTOs in `data/backup/` are the file format, mapped in `data/mapper/BackupMappers.kt`. Exercises are referenced by name, routines by a file-local id.
- When you add a persisted field (entity column or setting), add it to the DTOs too, or backups silently drop it, and fill it in `BackupRepositoryTest.fill()` so the round-trip test covers it. When the DTOs change, bump `BackupFile.CURRENT_FORMAT_VERSION` and give new fields a default so older files still import.
- The JSON is written with `encodeDefaults = true`: every value is in the file, so changing a default later never changes what a restore brings back.
- Strong CSV import (`data/backup/StrongCsv.kt`) is a merge, not a restore: it only adds finished workouts, skipping any whose start time already exists, and links exercises by name through `resolveCatalogId`, creating missing ones. Columns are found by header name, because Strong's layout differs between versions and platforms. Like a backup import, it is refused while a workout is in progress (`ImportResult.WORKOUT_IN_PROGRESS`). Strong's workout and exercise notes land on the imported workout and its exercises (several notes on one exercise join one per line), never on the catalog exercise.
- The workouts CSV export (`data/backup/WorkoutCsv.kt`) writes one row per set; a workout's and an exercise's note repeat on each of their rows, so every row reads on its own.
- After a backup or Strong import, `BackupRepository` runs `ExerciseRepository.linkLibrary()`, so imported exercises get linked to the library like existing ones. Exports and imports run on `applicationScope`, so leaving Settings doesn't cancel one halfway.

### 4.6 Exercise Library
- A read-only library of ~1,260 curated exercises from [hasaneyldrm/exercises-dataset](https://github.com/hasaneyldrm/exercises-dataset) (data under MIT, pinned commit). It is **not** in the database: [`ExerciseLibrary`](class://com.jacopo.mygymtracker.data.library.ExerciseLibrary) parses `assets/exdb/library.json` once, off the main thread, through `AppContainer.exerciseLibrary()`. It offers `byId`, `entryOf(exercise)`, `match(name)` (name or alias, ignoring case and punctuation) and a ranked word `search`.
- **Generator**: `python tools/exdb/build_library.py [--preview OUT.html] [--strong STRONG.csv]` rewrites `library.json` (committed) from the pinned upstream commit. Names follow Strong's style ("Bench Press (Barbell)"). Hand curation (renames, aliases, categories, tracking types, drops) lives in `tools/exdb/overrides.json`, keyed by upstream id; never hand-edit `library.json`. `ExerciseLibrary.key` and the script's `key` must stay twins.
- **Media**: the stills and GIFs are © Gym visual, so they are not committed. The `downloadLibraryThumbs` Gradle task (`app/build.gradle.kts`) bundles the stills in every build as generated assets `exdb/thumbs/<id>.jpg`: it downloads them from the pinned commit into `tools/exdb/.cache/thumbs/` (gitignored, survives `clean`), so the first build needs internet and fails without it. Don't put stills in `src/main/assets/exdb/thumbs/`: they would clash with the generated ones. The How-to GIF is always fetched online from the pinned commit. Show `GymVisualCredit` wherever the pictures appear: the How-to sheet, and the top of every list showing stills so it's seen without scrolling (the Library list; the picker and your exercises whenever a row shows a still, `showsLibraryStills`, where your exercises put it under the create rows); Settings > About credits both sources.
- **Linking**: exercises become library exercises only through `ExerciseRepository`. `materialise(entry)` returns the catalog exercise for a picked entry: the linked one, else the one with its name, else a new one. A same-name exercise is linked now if unlinked; one already linked to another entry is returned as is, because names are unique. `linkLibrary()` links every exercise whose name matches an entry and merges duplicates into one; it writes only what changed, runs on every start (`MyApplication.startBackgroundWork`) and after imports, and skips while a workout is in progress.
- **UI**: the picker (`ui/exercises/AddExercisesSheet` + `ExercisePickerViewModel`) and the Exercises tab share `ExerciseSearch`, so both find the same exercises. Both read `ExerciseRepository.observeCatalogWithLibrary()` and build their list (`PickerList`, `ExerciseList`) off the main thread (`flowOn(Dispatchers.Default)`), only when the data, the query or a filter changes; the search field reads its own `query` flow, so typing never waits for the search. Picker rows are checkable `ListItem`s (`checked` / `onCheckedChange`), so Material draws and announces the selection. `ExerciseHowToSheet(libraryId)` (own ViewModel, keyed by id) shows the demo, muscles and steps; open it from the Exercises tab, every picker row linked to the library (yours or a library hit), the workout and routine exercise menus (`HowToMenuItem`) and the progress screen's top bar, only for library exercises.

---

## 5. UI & State Architecture

### 5.1 Unidirectional Data Flow & Immutability
- All UI state classes must be **immutable `data class`es** (`val` properties and read-only `List<T>`).
- ViewModels expose `StateFlow<UiState>`, collected in navigation destinations via `collectAsStateWithLifecycle()`. Derive it from repository flows with `combine(...).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)`; keep screen-only state in a private `MutableStateFlow` changed via `update { it.copy(...) }`.
- A screen's sheets and dialogs are one nullable sealed `overlay` in its `UiState` (`WorkoutOverlay`, `RoutineDetailOverlay`, `WorkoutDetailOverlay`), not a boolean or key per sheet: they are modal, so one at a time is all a screen needs. The ViewModel opens one with a typed opener and clears it with `closeOverlay()`; the screen renders it with a single `when`. An overlay carries the data it acts on (`WorkoutOverlay.RoutineQuestion.routine`) instead of a `pending*` field next to it.
- **Derived lists** that are costly to rebuild (searches) live in a nested data class (`ExerciseList`, `PickerList`) that computes its results once, from its own inputs. Unrelated changes (a dialog, a pick) `copy` the outer state and keep the same instance, so they never search again; a typed query still updates synchronously, so the field never lags.
- **"Now"**: a screen that shows today keeps it in a `MutableStateFlow` read from the injected `Clock`, and its destination rereads it from a `LifecycleResumeEffect` (`HomeViewModel.refreshNow`, `BodyWeightViewModel.refreshToday`), so a screen left open overnight catches up.
- Pass plain values down and event lambdas up; Composables never receive `MutableState`:
  ```kotlin
  TextField(
      value = uiState.name,
      onValueChange = onNameChange,
  )
  ```
- **One-off events** (navigate, show a snackbar) are state too: the ViewModel sets a value, a `LaunchedEffect` keyed on it acts, then calls back to clear it (`onWorkoutOpened`, `onBackupMessageShown`).

### 5.2 Compose Conventions
- **Feature Co-location**: Group each screen's `*Screen.kt`, `*ViewModel.kt`, `*UiState` and feature-specific components inside `ui/<feature>/`. Place reusable widgets shared by multiple features in `ui/components/`.
- **Stateless Screens**: `*Screen` composables accept `uiState`, event callbacks, and `modifier: Modifier = Modifier`, never a ViewModel instance.
- **Strings**: All user-visible text lives in `res/values/strings.xml`, read with `stringResource` / `pluralStringResource`. Join list fragments with `R.string.list_separator` (` · `), not a literal. Formatting of dates, durations and weights goes through `ui/format/`. A composable reads the locale from `LocalLocale.current.platformLocale`, not `Locale.getDefault()`, so it redraws when the locale changes (lint's `NonObservableLocale`).
- **Scaffolds**: Each screen owns its `Scaffold` and top bar, built with the shared `ui/components/AppHeader` (big collapsing title, `Pill` facts, rounded `surfaceContainer` block). The one exception is Home, whose poster greeting is the header. `MyGymTrackerApp` overlays the floating `ui/components/FloatingDock` (a `ShortNavigationBar`) only on tab roots (`TopLevelDestination`), so detail screens are full screen. Tab screens set `containerColor = TabScreenContainerColor` (transparent): the old tab slides out beneath the new one, which an opaque container would hide.
- **Create actions**: tabs have no FABs and the dock has no "+". Create lives in the content: Routines has a dashed "New routine" card above its routine list, and Exercises has a create row at the top of your exercises (a plain "New exercise", or "Create “name”" prefilled from a search with no exact match, each word capitalised: `rdl` → `Rdl`; at the top, not the end, so creating never needs a search or a scroll). When the search matches nothing, in your exercises or the library, the row grows into a big primary card, and Enter in the search field creates it too. When only the library matches, an "N more in the library" row replaces it. A Mine | Library toggle in the Exercises header switches between your exercises and the whole library; the Library view has no create row (its entries join yours from the picker). Tab screens end their lists with `FloatingDockClearance` so the last item scrolls clear of the dock. Home starts workouts from an in-page `SplitButtonLayout`.
- **Shared building blocks** (`ui/components/`): every screen follows the workout screen's Material 3 Expressive style. Reuse these instead of writing a feature-local variant:
  - `AppHeader`: a `String` title, or a composable `(expanded) -> Unit` title for custom content such as the routine editor's editable name. Expanded titles use `Typography.headerTitle`.
  - `Pill` for header facts (`Pill(icon, text)` for the usual icon + text), `SectionLabel` for list section titles, `ShapeBadge` for a short value + label inside a `MaterialShapes` shape in `AppHeader`'s actions (stays visible when collapsed). Animate only the shape through its `shapeModifier`.
  - `BackButton` leaves a detail screen; `EmptyStateText` is the grey line of an empty screen or list.
  - `PrTag`: the personal-record star tag, shared by the live workout and history.
  - `SetMarker`: a set's number or type letter in a circle (`SetTable`, the warm-up sets). `SetRow` is the read-only set line of a finished workout.
  - `ExerciseTitle` heads every exercise section (name over a subtitle, a "Superset X" label on top for a superset's exercises, trailing slot for its menu); `AddSetButton` and `AddExercisesButton` are the add actions under sets and at the end of the list.
  - `AppBottomSheet` wraps every modal sheet: it opens fully expanded, and its `hideThen` slides the sheet away before running an action. Its swipe thresholds default to Material 3's (56 dp, 125 dp/s) and can be lowered per sheet; the How-to sheet does. The sheet is padded below the status bar and its content only takes the bottom insets: Material 3's default (top inset minus drag offset) makes the sheet resize while dragging and flicker when the content barely overflows the screen.
  - `SetTable`: the only set editor, Strong-like: an exercise's sets as a table edited in place, one row per set with its values as text cells, in the workout, history and the routine editor. `SetTableMode` picks the columns: `Plan` (a routine), `Log` (a finished workout, adds RPE) and `Live` (the workout in progress: adds a PREVIOUS column, a tick per set, the next set highlighted and PR tags). PREVIOUS shows last time's set, paired by `matchLastTime` (warm-ups with warm-ups, working sets with working sets); tapping it copies it, RPE included (`SetEdit.UseLastTime`). Tapping a set's marker changes its type or deletes it; swiping the row deletes it too. Every change is reported as a `SetEdit` through `onEditSet`. `ExerciseUiState` / `SetUiState` / `SetEdit` live in `ExerciseEdits.kt` and are shared by workouts, history and routines; ViewModels reduce an edit with `List<ExerciseUiState>.apply(edit)` instead of their own copies. Screens showing a `SetTable` pad their list with `imePadding()` and close the keyboard on scroll (`rememberClearFocusOnDrag`). Picked exercises join a list through `plusExercises(picked, lastTime)` (with `exerciseIds()` to skip those already there), shared by the workout and history.
  - `RepsField` / `WeightField` / `DurationField` (`NumberFields.kt`): one number field core, drawn as a `NumberFieldStyle`: `Cell` (a plain text cell, `SetTable`) or `Stepper` (a labelled card with ± buttons: body weight, the rest editor, the Settings default rest). `RpeField` is always a cell; clearing it clears the RPE. Values never go below 0, or `DurationField`'s `min` (one rest step).
  - `RestChip` + `RestEditorSheet` show and edit an exercise's rest (`null` = the settings default) in the routine editor and the workout.
  - `BorderlessTextField`: a field drawn as the text it edits (the routine editor's name and note, `NoteField`). `NoteField` types a note in place and `NoteText` shows a saved one (`NoteField.kt`). The workout has its note field under the header and an exercise's once its ⋮ "Add note" (`AddNoteMenuItem`) is picked; an exercise note left blank goes away when its field loses focus. Workout detail shows notes read-only, and in edit mode a field for the workout and every exercise.
  - `Supersets.kt`: an exercise's ⋮ menu offers `SupersetWithMenuItem`, which opens `SupersetPickerSheet` (the other exercises; one already in a superset shows its label, as picking it joins that superset), and `RemoveFromSupersetMenuItem`, in the routine editor and the workout. A superset's exercises get `Modifier.supersetBar(supersetColor(letter))` and the `ExerciseTitle` label, in history too.
  - `ReorderExercisesSheet` + `ReorderExercisesMenuItem`: the header's ⋮ "Reorder exercises" item opens a sheet of the exercises with drag handles (the `sh.calvin.reorderable` library), in the routine editor and the live workout, shown only with 2+ exercises. The same menu ends with the screen's destructive action (delete the routine; discard the workout, after a confirm). Each drop reports `onMove(fromKey, toKey)`, and ViewModels reduce it with `List<ExerciseUiState>.move` (`ExerciseEdits.kt`). Order is saved from list order (`position = index`), so no schema change. In a workout, a new order counts as a plan change: finishing offers to update the routine.
  - `ExerciseEditorSheet` creates or edits a catalog exercise. Pass `isNameTaken` so duplicate names can't be saved.
  - `DestructiveOverflowMenu` ends with one destructive action, other `items` above it; `SwipeToDeleteContainer` wraps swipe-to-delete rows. The exercise picker, `AddExercisesSheet`, lives in `ui/exercises/` with the library code (see 4.6).
  - `ConnectedToggles`: a connected button group picking one option (theme, the Exercises tab's Mine | Library, History's List | Calendar, the progress metric). `fillWidth = true` splits the width evenly. It ticks (`ToggleOn`) when the pick changes.
  - `SegmentedColumn`: a fixed set of rows as one segmented group; each `row { shapes -> }` gets its shapes from its place, so nobody counts rows by hand (Settings sections, the warm-up sets). Lazy lists use `segmentedItems(items, key) { item, shapes -> }` from the same file, under a `LazyColumn` spaced by `ListItemDefaults.SegmentedGap`.
  - `LibraryThumbnail` (a library still on a grey box; there are no equipment glyphs), `ExerciseThumbnail` (the 40 dp row slot: the still, or an empty slot so the text lines up, for your own exercises that aren't linked to the library) and `GymVisualCredit` (`LibraryImage.kt`).
  - `DateLineChart`: the one line chart over dates (exercise progress, body weight). Callers format the y-axis (`formatY`); `highlightIndex` is `null` to highlight nothing.
  - `ActiveWorkoutCard` (resume the workout in progress), on Home and Routines. Their ViewModels expose a `workoutStarter` (`ui/workout/WorkoutStarter`, the start logic, whose `state` is one `WorkoutStartState`: `Idle`, `Starting` (more taps ignored), `Conflict` or `Started`), and their navigation destinations hand it to `ui/workout/WorkoutStartHost`, which opens each started workout and asks what to do when one is already in progress.
- **Editors save as you go**: the routine editor has no Save button. Its ViewModel debounces each edit into a save and flushes pending edits in `onCleared` on the app scope, so Back (and predictive back) never loses work. Saves (the routine editor's and the workout draft's) run under a `Mutex` (`saveLock`) and read the state inside it, so a slow save can't land after, and overwrite, a newer one.
- **Undoable deletes**: deleting a routine hides it at once (`RoutinesUiState.pendingDelete`) behind an undo snackbar. `RoutinesViewModel` deletes it for real when the snackbar closes without Undo, a newer delete replaces it, or the ViewModel is cleared (`onCleared`), on `applicationScope`, so leaving the tab neither loses the delete nor brings the routine back. The pending id lives in the ViewModel's `SavedStateHandle`, so after a process death the routine stays hidden and the snackbar comes back. The routine editor's delete takes the same path when opened from the list (`RoutineDetailRoute.undoableDelete`): it saves the routine as edited, closes, and hands its id to the list (`deleteRoutineWithUndo`, through the list's `SavedStateHandle`). Opened from elsewhere (Home, the widget) it deletes at once.
- **Duplicate**: a routine row's ⋮ Duplicate saves a copy named "X (copy)" (`RoutinesViewModel.duplicateRoutine`) and opens it in the editor once saved (`duplicatedRoutineId`, a one-off event).
- **Progressive overload**: `WorkoutUiState.overloadKg` holds, per weighted exercise with a working set still to do, the weight to add when last time beat every working set (`earnedOverload`, `overloadStepKg` in `domain/progress/Overload.kt`: a pair of the lightest owned plates on a barbell, else the unit step). The workout shows it as a hint under the exercise; applying it (`SetEdit.RaiseWeight`) raises the unticked working sets, after which the hint goes away by itself.
- **History calendar**: History's header toggles List | Calendar (`ConnectedToggles`; screen state in `rememberSaveable`, not the ViewModel). The calendar shows one month in weeks starting on the locale's first day (`monthWeeks`, `HistoryUiState.firstDayOfWeek`), from the first workout's month (`firstWorkoutMonth`) to the current one, and marks the days in `HistoryUiState.workoutsByDay` (`groupByDay`, both in `domain/history/MonthCalendar.kt`). Tapping a day with one workout opens it; with more, `DayWorkoutsSheet` lists them. The week strip shows only in the list.
- **Exercise records**: the progress screen lists the record for each metric (`ExerciseProgressUiState.records`, only metrics above 0) and, for weight × reps exercises, rep maxes (`repMaxes()` in `domain/progress/ExerciseProgress.kt`: the heaviest loaded working set with at least N reps, for N = 1..`MAX_REP_MAX_REPS` (12); a tie keeps the earliest). Records, rep maxes and session rows open the workout they come from.
- **Motion**: Take specs from `MaterialTheme.motionScheme` (`*SpatialSpec` for position/size, `*EffectsSpec` for alpha/color) instead of hand-written tweens. The exceptions: hand-timed sequences like the finish celebration; endless decorative loops (Home's morphing shapes), since springs can't repeat; and the old tab's quick accelerating exit on a tab switch (`AppNavHost`), since the scheme's springs only decelerate; and the rest timer's ring (`RestToolbar`), which drains linearly over each second to track the clock. Things that pop in and out (PR tags) use `popIn()` / `popOut()` (`ui/components/PopScale.kt`). Pair state changes with `LocalHapticFeedback` using the M3 types (`ToggleOn`/`ToggleOff`, `Confirm`, `GestureThresholdActivate`/`GestureEnd`, `SegmentFrequentTick` while a dragged row passes others), and fire them from the user's action, not from restored state. Wrap a checkable's `onCheckedChange` in `withToggleHaptics { … }` (`ui/components/ToggleHaptics.kt`) for the switch tick.
- **Previews**: Include private `@Preview` composables wrapped in `AppTheme` with realistic sample data.

---

## 6. Navigation Patterns
- Use **type-safe routes** with `kotlinx.serialization` (e.g., `@Serializable data object RoutinesRoute`, `@Serializable data class RoutineDetailRoute(val routineId: Int? = null)`). Use nullable parameters (`Int? = null`) rather than magic sentinel integers like `-1`.
- Each `ui/navigation/<Feature>Navigation.kt` provides:
  - Route declaration (`@Serializable`).
  - `NavGraphBuilder.<feature>Destination(...)`: creates the ViewModel, collects state, holds Activity Result launchers (e.g. the backup file pickers, so the screen stays previewable) and exposes navigation as lambdas wired in `AppNavHost`.
  - `NavController.navigateTo<Feature>(...)`.
- **Tabs**: Home (the start destination), Routines, History, Exercises. Settings is a pushed screen opened from Home's avatar. Switch tabs only through `navigateToTopLevelDestination`, which keeps one copy per tab and saves/restores each tab's back stack.
- **Closing screens**: Close a screen with `close<Route>()` (`AppNavHost`), which pops the current screen only if it is that route, so a double Back or a close racing with Back can't pop the screen below. Routes may link both ways (Workout detail ↔ Progress), so a route type can be on the back stack more than once.
- **Transitions**: `AppNavHost` owns the defaults: pushes slide horizontally with a fade. A tab switch slides the old tab out toward the side it came from, while the new tab's container stays still and its elements cascade in: each tab destination wraps its screen in `TabRoot(tab)` (`ui/navigation/TabRoot.kt`, which derives the direction from `RecentTabs`), and screens tag elements with `Modifier.tabCascade()` in reading order (once per element; each one's delay comes from its place in composition order, so compose them top to bottom; Home's blob uses `tabSpinIn()`). Both modifiers live in `ui/components/TabEntrance.kt` and do nothing outside a tab switch (cold start, back from a detail, previews); once the user scrolls, newly composed elements just appear. The dock's selection pill stretches between tabs. A destination overrides the defaults through `composable<Route>(enterTransition = …)`; return `null` to fall back to them.
- **Shared bounds**: `AppNavHost` wraps the `NavHost` in `SharedTransitionLayout` and provides `LocalSharedTransitionScope`. A destination taking part provides `LocalNavAnimatedVisibilityScope` and only fades, while both ends apply `Modifier.sharedContainer(key)` with the same key (a routine's row, or the "New routine" card, grows into its editor). Both locals live in `ui/components/`, so screens never import `ui/navigation`; without them the modifier does nothing, which keeps previews working.

---

## 7. Rest Timer
- [`RestTimerController`](class://com.jacopo.mygymtracker.resttimer.RestTimerController) is the single source of truth: an app-scoped `StateFlow` countdown based on wall-clock end time, living in `AppContainer`.
- `RestTimerService` is a `specialUse` foreground service that only mirrors the controller in a notification and holds a partial wake lock until the rest ends. It stops itself when the rest is over.
- The notification names the next set (`RestTimer.nextSet`, a snapshot taken when the rest starts), has −15 s, +15 s and Skip actions, and a `ProgressStyle` bar the service re-posts every second. On Android 16 it's a Live Update (`setRequestPromotedOngoing`, `POST_PROMOTED_NOTIFICATIONS`): keep it ongoing, non-colorized and without custom views, or it loses the promotion.
- **Supersets**: the workout goes through its sets by round (`WorkoutUiState.nextSetKey`): a lone exercise's set, or one set of each exercise of a superset, alternating them. Ticking a set mid-round starts no rest and skips one left over (`isMidRound`); the rest after the round is the last ticked exercise's.
- Notification channels are created in `MyApplication`; `POST_NOTIFICATIONS` is requested when a workout opens. Without it the timer still runs in-app.
- The rest-over sound and vibration belong to its notification channel: Settings > "Rest alert" opens the channel's system page (`RestTimerNotifications.restOverSettingsIntent`). Don't add an in-app sound setting; the channel's would override it.

---

## 8. Home Screen Widgets
- Built with Glance in `widget/`: `UpNextWidget` (start the next routine or resume the running workout) and `WeekWidget` (this week's training days, the streak, the next routine). Both draw one pure `widgetData(...)`, which reuses `domain/home` and `domain/history`.
- **Updates**: `MyApplication.startBackgroundWork()`, started by `MainActivity`, links the library and redraws both widgets whenever `observeWidgetData()` changes, until the process dies. Only the app writes their data, so nothing changes before it runs. Don't start it in `MyApplication.onCreate`: Robolectric creates the application in every test, and it would open the real database. `updatePeriodMillis` (1 h) moves "today" past midnight. Keep `WidgetData` small, so unrelated writes (typing a weight) don't redraw them.
- **Taps**: widgets never write data. Their buttons open `MainActivity` with a `WidgetRequest` (`Context.widgetIntent`). `MainViewModel.onWidgetRequest` resolves it into a `WidgetDestination`, starting the workout if needed, and the shell opens it once with `navigateFromWidget`. `MainActivity` is `singleTop`, so requests reach `onNewIntent`.
- Widget screens are pushed on top of whatever is open, so their route can already be lower in the stack. Closing still works: `close<Route>()` pops only the topmost copy.
- **Glance limits**: no animations, at most 10 children per `Row`/`Column`, rounded corners only on API 31+. Shapes are white vector drawables tinted with `GlanceTheme` colours. Widgets match the app's colours: the seed's palette, or the system's widget colours when the app uses wallpaper colours.

---

## 9. Testing
- JVM unit tests live in `app/src/test`. CI (`.github/workflows/ci.yml`) runs unit tests, lint and a debug build on every pull request; run its Gradle command locally before pushing.
- **Domain logic** (`domain/`): plain JUnit, no Android.
- **Room repositories**: Robolectric (`@RunWith(AndroidJUnit4::class)`) against an in-memory database from `createTestDatabase()` (empty, so each test owns its data). `AppDatabase.exerciseRepository(library)` builds an `ExerciseRepository` over an empty library by default; `libraryExercise(id, name, aliases…)` makes entries for a test library.
- **Migrations**: `MigrationsTest` (Robolectric + `MigrationTestHelper`) creates the old version from `app/schemas/`, inserts rows, runs `runMigrationsAndValidate` and checks the data survived. On Windows, Room 2.8's driver can't open the helper's absolute database path, so the test passes `AbsolutePathOpenHelperFactory`; drop it once androidx.sqlite fixes the path handling.
- **`SettingsRepository`**: plain JUnit with `InMemoryPreferencesDataStore`.
- **Time-based code** (`RestTimerController`): `runTest` with virtual time (`advanceTimeBy`).
- **ViewModels**: Robolectric with real repositories over `createTestDatabase()`. `MainDispatcherRule` puts `viewModelScope` on `runTest`'s virtual clock. Create them through a `ViewModelStore`, whose `clear()` plays leaving the screen (`onCleared`). Room writes on its own threads, outside the test scheduler: wait for results with `uiState.first { … }` or a Room flow's `first { … }`.
- Add or update a test with every repository query, domain rule, controller or ViewModel behaviour change.

---

## 10. Language & Code Style
- **English Only**: All code, identifiers, KDoc, commit messages, and comments MUST be written in English. Translate any Italian comments encountered.
- Prefer idiomatic Kotlin: immutable data classes, trailing commas, expression bodies where clear, and `Flow` operators (`combine`, `map`, `stateIn`).
