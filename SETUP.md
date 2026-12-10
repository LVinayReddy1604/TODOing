# TODOing: setup guide

This guide covers everything needed to build TODOing and switch on the optional cloud features.

## 1. Prerequisites

- **Android Studio** (recent stable or canary that supports AGP 9.5). It bundles a JDK (JBR).
- **Android SDK 37** platform, installed through the SDK Manager.
- A device or emulator running **Android 13 (API 33)** or newer.

### Building from a terminal on Windows

`java` might not be on your `PATH`. Point Gradle at Android Studio's bundled JDK:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat :app:assembleDebug
```

## 2. Install on a phone

1. Enable **Developer options**, then turn on **USB debugging**.
2. Connect the phone and accept the RSA prompt.
3. Run `./gradlew :app:installDebug`, or press ▶ Run in Android Studio.

### Recommended phone settings (iQOO / vivo / Xiaomi / OnePlus and other aggressive OEMs)

Without these settings, reminders and widget refreshes can be delayed:

- **Battery → Background power consumption** → TODOing → *Allow*, or set it to unrestricted.
- **Settings → Apps → TODOing → Autostart** → on.
- **Alarms & reminders** permission → allowed. The app asks for it the first time you set a reminder.

## 3. Google Tasks import (optional)

Completed Google Calendar "tasks" aren't calendar events. They live in **Google Tasks**, which TODOing reads through the Tasks REST API. To use it, set up a Google Cloud project once:

1. Open <https://console.cloud.google.com/>. Create a project, or pick one you already have.
2. Go to **APIs & Services → Library** and **Enable** both:
   - **Google Tasks API**: normal tasks and ticking them off.
   - **Tasks MCP API**: needed for **repeating** tasks. Google's REST API doesn't expose upcoming occurrences of repeating tasks; this endpoint does when asked month by month.
3. Go to **APIs & Services → OAuth consent screen**:
   - User type **External** and publishing status **Testing**.
   - Add the scope `https://www.googleapis.com/auth/tasks`.
   - Under **Test users**, add every Google account that will connect.
4. Go to **APIs & Services → Credentials → Create credentials → OAuth client ID → Android**:
   - **Package name**: `com.aitestdevelop.todong`
   - **SHA-1**: your signing certificate fingerprint. For debug builds, run:
     ```bash
     ./gradlew :app:signingReport
     ```
     Copy the `SHA1` from the `debug` variant. Release builds need their own client, created with the release key's SHA-1.
5. In the app, open **Settings → Google Tasks → Connect** and pick your account.

Sync runs every 30 minutes, on app start, and when you tap **Sync now**. Ticking a Google Task in TODOing or in the widget pushes the change back to Google.

## 4. Cross-device sync with Firebase (optional)

The Firebase Gradle plugin is applied **only when `app/google-services.json` exists**, so the app builds fine without it.

1. Create a project at <https://console.firebase.google.com/>.
2. Add an **Android app** with package `com.aitestdevelop.todong`, and add the SHA-1 from step 3.4.
3. Download **`google-services.json`** and place it in `app/`.
   - This file is git-ignored. **Don't commit it.**
4. Go to **Authentication → Sign-in method** and enable **Google**.
5. Go to **Firestore Database** and create a database in production mode. Use these rules:

   ```
   rules_version = '2';
   service cloud.firestore {
     match /databases/{database}/documents {
       match /users/{uid}/{document=**} {
         allow read, write: if request.auth != null && request.auth.uid == uid;
       }
     }
   }
   ```
6. Rebuild. In the app, open **Settings → Sign in with Google**. Tasks then sync across every phone signed in with the same account.

## 5. Widget

Long-press the home screen, choose **Widgets → TODOing → TODOing · Today**, and drop it on the screen. Resize it vertically for the tall layout.

## 6. Troubleshooting

| Symptom | Fix |
|---|---|
| No calendar events | Grant the Calendar permission. Check **Settings → Calendars** to confirm none are hidden. |
| Repeating Google tasks (birthdays, etc.) are missing | Enable **Tasks MCP API** in the same Cloud project (§3 step 2), then tap **Sync now**. |
| Google Tasks fails with `UNREGISTERED_ON_API_CONSOLE` (error 8) | No Android OAuth client exists for this package + SHA-1. Follow §3 step 4, in the **same** project where the Tasks API is enabled. |
| Google Tasks "Connect" fails with error 10 / `DEVELOPER_ERROR` | The package name or SHA-1 in the OAuth Android client doesn't match the installed build. |
| Google Tasks "access blocked" | Add your account as a **test user** on the OAuth consent screen. |
| Reminders arrive late | Apply the battery and autostart settings above, and allow *Alarms & reminders*. |
| Widget shows yesterday | Open the app once. Check that battery optimisation isn't killing the midnight refresh alarm. |
