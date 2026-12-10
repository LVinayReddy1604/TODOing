# TODOing ✅✨

**A Gen-Z flavoured TODO app that lives on your home screen and vibes with your Google Calendar.**

TODOing combines your own tasks, Google Calendar events, birthdays, and Google Tasks into one daily agenda. You can tick items off, skip them, or postpone them from a tall home-screen widget without opening the app.

> Screenshots: _coming soon_ — drop images into `docs/screenshots/` and link them here.

---

## Features

### 📅 One agenda for everything
- **Your tasks**: for a single day or a date range.
- **Repeating tasks** 🔁: every day, weekdays, weekly, monthly or yearly, optionally ending on a date. Birthdays default to yearly. Each occurrence keeps its own done/skip/postpone state.
- **Google Calendar events**: read from every calendar on the device; you choose which calendars to hide.
- **Birthdays**: detected automatically and shown as 🎂 tasks.
- **Google Tasks**, including ones already completed: two-way completion sync over the Google Tasks API.
- **Repeating Google Tasks** 🔁: upcoming occurrences of repeating tasks (birthdays, etc.), loaded through Google's Tasks MCP endpoint because the REST API doesn't expose them. They show 🎂 for birthday titles.

### 🧱 Tall home-screen widget
- **Rolling day strip** and a **date picker**: tap any day in the strip (it re-centres, so tapping the edge days moves you through the calendar), or tap the date title to pick any date. The widget content follows the selected day.
- **Checkboxes** plus **⏭ skip** and **⏩ postpone to tomorrow** buttons on every row.
- A **🔗 link icon** opens the task's link (Meet, YouTube, Maps, …).
- **＋ quick add** opens a small pop-up, so you add a task without leaving the home screen.
- **Responsive layouts** for small, medium, and tall sizes; the widget resets to today at midnight.

### 🗂 Organise
- **Swipeable week strip** with month labels, plus a "↺ this week" shortcut.
- **Sorting**:
  - Smart (all-day items first, then by time)
  - By time
  - Recently added
  - By vibe/type
  - A–Z
  - **Custom**: long-press the ⠿ handle and drag tasks into any order. The order is saved per day and the widget shows it too.
- **Vibes**: each task type has its own icon (meet a friend, pickup, trip, learning, health, …). Pick **Other** to set your own emoji and/or text vibe.

### 🔔 Extras
- **Notify me**: an exact-time reminder per task, with *✅ Done*, *⏩ Tomorrow* and *🔗 Open link* actions in the notification.
- **📊 Stats**: completion rate, streaks, and a per-vibe breakdown, plus a verdict line.
- **Daily joke or meme**: safe-mode jokes, with an offline fallback.
- **Cloud sync and sharing** (optional): Firebase Auth and Firestore sync your tasks across phones.

---

## Tech stack

| Area | Library |
|---|---|
| UI | Jetpack Compose, Material 3, Navigation 3 |
| Widget | Jetpack Glance 1.2 (`SizeMode.Responsive`) |
| Storage | Room (with auto-migrations, schemas in `app/schemas`), DataStore Preferences |
| Background | WorkManager, AlarmManager |
| Calendar | `CalendarContract.Instances` (read-only) |
| Google Tasks | Play Services `AuthorizationClient` + Retrofit/Moshi (Tasks API v1) |
| Cloud sync | Firebase Auth (Credential Manager + Sign in with Google), Cloud Firestore |
| Drag & drop | [`sh.calvin.reorderable`](https://github.com/Calvin-LL/Reorderable) |
| Language | Kotlin 2.5, coroutines/Flow, KSP |

Requirements: **minSdk 33** (Android 13), **targetSdk 37**, AGP 9.5.

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for how the pieces fit together.

---

## Quick start

```bash
git clone https://github.com/LVinayReddy1604/TODOing.git
cd TODOing
./gradlew :app:assembleDebug        # Windows: gradlew.bat :app:assembleDebug
./gradlew :app:installDebug         # with a device connected over USB debugging
```

Or open the folder in **Android Studio** and press ▶ Run.

The app works **out of the box** with local tasks, calendar events, birthdays, the widget, reminders, and jokes.
Two features need a one-time cloud setup, described in **[SETUP.md](SETUP.md)**:

1. **Google Tasks import**: needs a Google Cloud OAuth client.
2. **Cross-device sync**: needs a Firebase project and `app/google-services.json`.

## Running tests

```bash
./gradlew :app:testDebugUnitTest
```

The unit tests cover agenda building (postpone/skip/range logic), vibe parsing, Google Task completion, and every sort mode.

## Project layout

```
app/src/main/java/com/aitestdevelop/todong/
├── domain/        # Models (AgendaItem, TaskType, SortMode), Vibe parser
├── data/
│   ├── local/     # Room entities + DAOs
│   ├── calendar/  # CalendarContract reader
│   ├── google/    # Google Tasks client + sync worker
│   ├── prefs/     # DataStore settings
│   ├── remote/    # Jokes / memes
│   └── repo/      # TodoRepository (single source of truth), StatsRepository
├── ui/            # Compose screens: home, edit sheet, stats, settings, onboarding
├── widget/        # Glance widget, quick-add pop-up, date picker
├── notify/        # Reminders and notification actions
├── sync/          # Firestore sync + maintenance workers
└── auth/          # Firebase sign-in
```

> The Kotlin package is still `com.aitestdevelop.todong` (the project's original name). It is kept on purpose so existing installs keep their data and the same application ID.

## License

Personal project; no license chosen yet. All rights reserved until one is added.
