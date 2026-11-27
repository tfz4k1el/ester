# ester

A zero-animation, standalone widget-focused Android Home launcher optimized for e-ink tablets (built and tested for the Onyx Boox C69 M Star at `758×1024`, `212 dpi`, Android 11).

## Features

- **Pure E-Ink UI:** High-contrast `#FFFFFF` / `#000000` layout, crisp borders, zero ripples/animations, custom font support (`.ttf`/`.otf`), wallpaper dimming/grayscale, per-widget and global transparent widget backgrounds, and hardware page/volume key page flipping.
- **Long-Press Grid Dial (No Dragging):** Long-press any widget (built-in, shortcut, quick tile, or third-party) to dial **Columns (Width)**, **Rows (Height)**, **Start Column**, **Start Row**, **Desktop Page**, and **Transparent Background** with live occupancy preview.
- **Universal KOReader, NeoReader & Screen-Time Sync:**
  - **Currently Reading** automatically pulls your latest book from **KOReader** (both `org.koreader.launcher` and `org.koreader.launcher.fdroid`) and **Onyx NeoReader**, resolving progress across all three KOReader metadata modes (`doc`, `docsettings/`, and `hashdocsettings/` via `partialMD5`), calculating remaining reading time from `statistics.sqlite3`, extracting covers directly from **EPUB**, **PDF**, and **CBZ** files, and opening the book directly on tap.
  - **Reading Analytics** combines historical reading time/pages from KOReader's `statistics.sqlite3` with Android `UsageStatsManager` screen-time tracking across reading apps (persisting history beyond Android's 8-day event window) alongside manual check-ins.
  - Grant **All Files Access** (for `/sdcard/koreader/` and book covers) and **Usage Access** (for screen-time tracking across all reading apps) from **Launcher Settings -> Data & Backup** or directly from the reading widget dialogs.
- **Built-in Standalone Widgets:**
  - **Calendar** & **Digital Clock** (tap to open Calendar / Clock apps)
  - **Weather** (Open-Meteo city forecast with offline cache)
  - **Photo Frame** (in-app gallery picker)
  - **Habit Tracker** (asks for habit name when added; binary GitHub-style contribution heatmap with streak logic)
  - **Streaks** (asks for streak name & goal when added; circular progress ring + start/end timeline)
  - **Reading Analytics** (daily goal in minutes or pages, streak, 7-day bar chart, auto-sync + manual logs)
  - **Currently Reading** (book cover, title, author, time left & progress bar, tap to open book)
  - **Quick Tiles** (Wi-Fi, Bluetooth, Brightness, etc.) & **Moon Phase**
  - **App Shortcuts** & **Third-Party Android Widgets**
- **Local SQLite Storage & Backup:** Habit check-ins, streaks, reading goals/logs (both manual and synced), and currently reading state are stored locally in `ester_data.db`. Use **Launcher Settings -> Data & Backup -> Backup DB / Restore DB** to export or restore the `.db` file when switching devices.
- **Swipe-Down Notification / Control Panel Gesture:** Swipe down anywhere on the homescreen to expand the notification or control panel (left half prefers notifications; right half prefers quick settings / control panel).
- **Icon Pack Support & App Drawer:** External monochrome/icon packs, full-screen search, list/grid drawer toggle, hide/unhide apps, and pin shortcuts to Desktop.

## Building

Requires JDK 17 and Android SDK (`platforms;android-35`):

```sh
./gradlew assembleDebug
./gradlew testDebugUnitTest
```
