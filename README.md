<div align="center">
  <h1>Timenote</h1>
  <p><b>A local-first time tracker for focused work, with notes, folders and a graph of how your sessions connect.</b></p>

  <p>
    <img src="https://img.shields.io/badge/Kotlin-0095D5?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin" />
    <img src="https://img.shields.io/badge/Android-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Android" />
    <img src="https://img.shields.io/badge/Compose_Multiplatform-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Compose Multiplatform" />
  </p>

  <p>
    <i>Start a session, write down what matters while it runs, and see afterwards where your time went. Built with Kotlin and Compose Multiplatform.</i>
  </p>
  <p>
  <a href="https://play.google.com/store/apps/details?id=com.oblutack.timenote">
    <img alt="Get it on Google Play" src="https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png" height="60"/>
  </a>
</p>

<br>

<img src="https://github.com/user-attachments/assets/b6a40089-9b73-425e-942a-9e3fcc25327b" alt="Timenote App Banner" width="100%" />
  
</div>
<img src="https://github.com/user-attachments/assets/47ca0038-b7b0-4c31-a608-f2f0688a805d" width="100%" alt="Timenote Showcase" />

  <br><br>
---

## Overview

Timenote measures focused work and keeps the notes that belong to it. Everything is stored on your phone and works without an account or a connection. If you want, it can also sync through a private folder in your own Google Drive.

It runs on Android 7.0 and newer.

---

## Features

**While you work**
- A timer with pauses and interruptions that keeps the right time in the background and after the app was closed
- Notes, quick labels and voice memos on the session's timeline
- Focus blocks with a chime at the end, and templates for sessions you repeat
- An Inbox for notes taken while no session runs
- Controls in the notification, a quick settings tile and home screen widgets

**Afterwards**
- A Markdown editor with checklists, links between sessions, ratings and starred moments
- Folders, tags, smart folders, search operators and filters
- Branches: continue from any note of an earlier session
- A graph of all sessions as families, as a map or on a timeline
- Correct a session's times, split it, or log work you did without the timer

**The bigger picture**
- A weekly review, year and month heatmaps, goals and streaks
- A page for each day with a note and a plan for tomorrow
- Optional reminders with quiet hours

**Yours**
- Light, dark and black themes, or the colours of your wallpaper
- A backup file with everything in it, and export to CSV, Markdown and pictures
- Optional sync through your own Google Drive, merging changes from several phones
- Optional app lock

---

## Privacy

Timenote has no server, no ads and no analytics. Your data leaves the phone only when you export or share it, or when you turn on sync, which stores it in the app's private folder in your own Google Drive.

---

## Architecture

The interface, the logic and the data layer live in `commonMain`; `androidMain` holds what only Android can do, such as the timer service, notifications, widgets and the Google sign-in.

- **MVVM with StateFlow.** One session engine for the whole app is shared by the screens, the notification, the tile and the widgets.
- **Room** stores the data. Every change is stamped per field, which is what lets backups and sync merge instead of overwrite.
- **Manual dependency injection** through one container, so the logic can be tested without Android.

| Technology | Used for |
| :--- | :--- |
| **Kotlin Multiplatform** | Shared logic and data layer |
| **Compose Multiplatform** | User interface |
| **Room** (bundled SQLite) | Sessions, notes, folders and tags |
| **DataStore** | Settings |
| **Ktor** | Google Drive requests |
| **WorkManager** | Background sync and reminders |
| **kotlinx-datetime, coroutines, serialization** | Time, concurrency and file formats |

---

## Build

You need a recent Android Studio. Open the project, choose the `composeApp` run configuration and run it on an emulator or a phone.

From a terminal:
- Windows: `.\gradlew.bat :composeApp:assembleDebug`
- macOS or Linux: `./gradlew :composeApp:assembleDebug`

Tests: `./gradlew :composeApp:testDebugUnitTest`

---

<div align="center">
  <i>All rights reserved.</i>
</div>
