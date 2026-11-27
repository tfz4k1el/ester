# ester

A zero-animation, standalone widget-focused Android Home launcher optimized for e-ink tablets (built and tested for the Onyx Boox C69 M Star at `758×1024`, `212 dpi`, Android 11).

## Features

- **Pure E-Ink UI:** High-contrast `#FFFFFF` / `#000000` layout, crisp borders, zero ripples/animations, custom font support (`.ttf`/`.otf`), wallpaper dimming/grayscale, per-widget and global transparent widget backgrounds, and hardware page/volume key page flipping.
- **Long-Press Grid Dial (No Dragging):** Long-press any widget (built-in, shortcut, quick tile, or third-party) to dial **Columns (Width)**, **Rows (Height)**, **Start Column**, **Start Row**, **Desktop Page**, and **Transparent Background** with live occupancy preview.
- **Built-in Standalone Widgets:**
  - **Calendar** & **Digital Clock**
  - **Weather** (Open-Meteo city forecast)
  - **Photo Frame** (in-app gallery picker)
  - **Habit Tracker** (asks for habit name when added; binary GitHub-style contribution heatmap with streak logic)
  - **Streaks** (asks for streak name & goal when added; circular progress ring + start/end timeline)
  - **Reading Analytics** (daily reading goal, streak & 7-day bar chart)
  - **Currently Reading** (book cover, title, author, time left & progress bar)
  - **Quick Tiles** (Wi-Fi, Bluetooth, Brightness, etc.) & **Moon Phase**
  - **App Shortcuts** & **Third-Party Android Widgets**
- **Local SQLite Storage & Backup:** Habit check-ins, streaks, reading goals/logs, and currently reading state are stored locally in `ester_data.db`. Use **Launcher Settings -> Data & Backup -> Backup DB / Restore DB** to export or restore the `.db` file when switching devices.
- **Swipe-Down Notification / Control Panel Gesture:** Swipe down anywhere on the homescreen to expand the notification or control panel (left half prefers notifications; right half prefers quick settings / control panel).
- **Icon Pack Support & App Drawer:** External monochrome/icon packs, full-screen search, list/grid drawer toggle, hide/unhide apps, and pin shortcuts to Desktop.

## Building

Requires JDK 17 and Android SDK (`platforms;android-35`):

```sh
./gradlew assembleDebug
./gradlew testDebugUnitTest
```
