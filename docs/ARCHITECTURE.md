# Architecture

TODOing is a single-module app (`:app`) with simple layering and manual dependency injection.

```
 Compose UI ─┐                         ┌─ Room (tasks, item_states, google_tasks, item_order)
 Glance widget ─► TodoRepository ──────┼─ CalendarSource (CalendarContract.Instances)
 Notifications ─┘      ▲               ├─ SettingsRepository (DataStore)
                       │               └─ Google Tasks cache (synced by GoogleTasksWorker)
               AppContainer (TodongApp)
```

## Dependency wiring

`TodongApp` creates one `AppContainer`, reachable through `context.appContainer`. The container holds:
- the database
- settings
- the calendar source
- auth
- the jokes repo
- the reminder scheduler
- the Google Tasks client
- the repositories

`onDataChanged()` refreshes every surface (widget and reminders). It also queues a Google Tasks push whenever local changes are waiting to upload.

## The agenda model

Everything shown for a day is an `AgendaItem`, and each item has a **key**:

| Prefix | Source |
|---|---|
| `t:<taskId>` | the user's own task (Room `tasks`) |
| `e:<stableId>` | a calendar event or birthday (stableId = iCal UID or a fallback) |
| `g:<googleTaskId>` | a Google Task (Room `google_tasks`) |

Per-day state (done, skipped, postponed to another date) is stored in `item_states`, keyed by `(itemKey, date)`. Calendar events are read-only, so they can still be ticked off, skipped, or postponed locally. Google Tasks are the exception: Google is the source of truth for whether one is done. Toggling a Google Task marks its row `dirty`, and the worker then patches Google.

`TodoRepository.buildAgenda()` is a pure function, unit-tested in `AgendaBuilderTest`. It:
- merges tasks, events, and Google Tasks
- applies the per-day states
- creates the "postponed from …" copies
- hides skipped items unless the user wants to see them

## Repeating tasks

A task has `repeat` (`Repeat` enum) and an optional `repeatUntil`. `domain/Recurrence.kt` is pure and unit-tested in `RecurrenceTest`:
- `occurrenceStart(date)` returns the start of the occurrence covering a date. The task's span (start..end) is repeated every period.
- Monthly and yearly repeats clamp to short months (31 Jan → 28 Feb).
- Per-day state is still keyed by `(itemKey, date)`, so ticking, skipping or postponing one occurrence never affects the others.
- Editing or deleting a repeating task changes the whole series. To drop a single occurrence, skip it.

Google Tasks doesn't expose repeat rules through its API. The sync fetches every **open** task with no date window, plus completed tasks inside the window, so the current occurrence of a Google repeating task is never filtered out.

## Sorting

`SortMode` is a global preference. `TodoRepository.sortItems()` applies it, so the app and the widget always show the same order. **Custom** order is stored per day in `item_order`, as `(date, uid, position)`, where `uid = "$key@$stateDate"`. Items without a saved position (for example, new ones) go to the end in smart order. Dragging in the app calls `saveOrder()`, which also switches the mode to Custom.

## Widget

- `TodayWidget` is a `GlanceAppWidget` with responsive sizes.
- Each widget instance stores its own selected date in `PreferencesGlanceStateDefinition`.
- Date navigation uses a rolling day strip (`DayStrip` + `SetDateAction`). RemoteViews can't detect horizontal swipes or scroll horizontally, so the strip re-centres on whichever day is tapped.
- Row actions use `ActionCallback`s that call the repository and then refresh every widget.
- `MidnightReceiver` uses an inexact alarm to reset each widget to today.
- `QuickAddActivity` is a translucent dialog-themed activity. It reuses the app's `EditTaskSheet`, so adding a task from the widget never opens the full app.

## Background work

| Worker / receiver | Purpose |
|---|---|
| `MaintenanceWorker` (hourly) | refresh the widget, re-arm reminders, rotate the daily joke |
| `GoogleTasksWorker` (30 min + on demand) | push dirty completions, then pull Google Tasks from −90 to +365 days |
| `SyncWorker` | Firestore two-way sync; a no-op until Firebase is configured |
| `ReminderScheduler` | exact alarms (inexact fallback) for the next 7 days of reminders |
| `SystemEventsReceiver` | re-arm alarms after reboot, time changes, and app updates |

## Database migrations

Room schemas are exported to `app/schemas`, and each version bump ships an `AutoMigration`:
- **v1 → v2**: Google Tasks cache and the custom vibe column.
- **v2 → v3**: the custom order table.
- **v3 → v4**: the `repeat` and `repeatUntil` columns on `tasks`.

Always bump the version and add an auto-migration. Never use destructive migration.
