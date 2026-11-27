# ester

A zero-animation, widget-focused Android Home launcher optimized for e-ink tablets (built and tested for the Onyx Boox C69 M Star at `758×1024`, `212 dpi`, Android 11).

## Features

- **Pure E-Ink UI:** High-contrast `#FFFFFF` / `#000000` layout, crisp borders, zero ripples/animations, custom font support (`.ttf`/`.otf`), wallpaper dimming/grayscale, transparent widget background support (global or per-widget), and hardware page/volume key page flipping.
- **Long-Press Grid Dial (No Dragging):** Long-press any widget (built-in, JSON, shortcut, quick tile, or third-party) to dial **Columns (Width)**, **Rows (Height)**, **Start Column**, **Start Row**, **Desktop Page**, and per-widget **Transparent Background** with live occupancy preview.
- **Built-in Widgets:** Calendar, Digital Clock, Weather (Open-Meteo), Photo Frame, Habit Tracker (binary GitHub-style heatmap), Reading Analytics (7-day bar chart), **Streaks** (circular progress rings + start/end date timeline), **Currently Reading** (book cover, title, author, time left & progress bar), Quick Tiles (Wi-Fi, Bluetooth, Brightness, etc.), Month/Matrix Progress, Moon Phase, and App Shortcuts.
- **Swipe-Down Notification / Control Panel Gesture:** Swipe down anywhere on the homescreen to expand the notification or control panel (left half prefers notifications; right half prefers quick settings / control panel). On Android 11+, enable **ester** under Android **Settings -> Accessibility** if your device blocks `StatusBarManager` reflection.
- **Icon Pack Support:** Supports external symbol/monochrome icon packs (e.g., [Arcticons Black](https://github.com/Arcticons-Team/Arcticons/releases)) with optional monochrome black tinting and show/hide app label + status bar toggles in Settings.
- **Full-Screen App Drawer:** Instant search, list/grid views, hide/unhide apps, pin shortcuts to Desktop, and horizontal scroll controls.
- **Third-Party Android Widgets:** Standard `AppWidgetHost` integration.
- **JSON-Fed Custom Widgets:** Supports Inline JSON, Local JSON Files (`Documents/ester/`), HTTP JSON URLs, and external `ACTION_UPDATE_WIDGET` broadcasts.

---

## Feeding Data via KOReader / Syncthing (JSON Guide)

### Can ester pull directly from KOReader on-device?
Not directly out of the box — KOReader stores reading stats in a SQLite database (`statistics.sqlite3`), whereas **ester** reads **JSON** (`Local JSON File`, `HTTP JSON URL`, `Inline JSON`, or `ACTION_UPDATE_WIDGET` broadcasts).

If you sync your phone and Boox tablet with **Syncthing**, have a small script (e.g., Python/Termux job or KOReader export script) write merged `.json` files into a Syncthing-shared folder on your tablet.

### How to feed synced JSON into a widget

1. Sync your generated `.json` file to **`/sdcard/Documents/ester/<name>.json`** (or anywhere else on shared storage).
2. Long-press the widget -> **Widget Settings** -> **Link External JSON** (or **Link Data File** for JSON/Month/Moon widgets).
3. Select **Local JSON File**, then pick the detected file from `Documents/ester/` or tap **Browse Files**.
4. Tap the header **Refresh (`↻`)** button anytime to reload external files, or push updates directly via ADB/Termux/Tasker broadcast:
   ```sh
   adb shell am broadcast -a com.eink.launcher.ACTION_UPDATE_WIDGET \
     --es widget_id "<WIDGET_ID>" \
     --es json '{"title":"In a Grove","author":"Ryunosuke Akutagawa","timeLeft":"15 min. to read","progress":0.20}'
   ```

### Supported JSON Formats

See [WIDGET_JSON_SPEC.md](WIDGET_JSON_SPEC.md) for the complete specification. Quick examples for synced widgets:

#### 1. Reading Analytics (`READING_STREAK`)
```json
{
  "version": 1,
  "title": "Dune · 64%",
  "streak": 7,
  "todayAmount": 35,
  "dailyGoal": 45,
  "goalUnit": "min",
  "weeklyMinutes": [20, 45, 30, 50, 40, 25, 35]
}
```
- `weeklyMinutes` contains up to the last 7 days ordered oldest -> newest (left -> right).

#### 2. Currently Reading (`CURRENTLY_READING`)
```json
{
  "version": 1,
  "title": "In a Grove",
  "author": "Ryunosuke Akutagawa",
  "timeLeft": "15 min. to read",
  "progress": 0.20,
  "coverPath": "/sdcard/Pictures/cover.jpg"
}
```
- `progress` accepts either `0.0..1.0` (`0.20`) or `0..100` (`20`).
- `coverPath` is an optional local file path to a synced cover image.

#### 3. Streaks (`STREAK`)
```json
{
  "version": 1,
  "streakItems": [
    {
      "title": "Workout",
      "currentDays": 90,
      "targetDays": 120,
      "startDate": "Jan 1, 2026",
      "endDate": "May 1, 2026"
    },
    {
      "title": "Sleep Early",
      "currentDays": 30,
      "targetDays": 60,
      "startDate": "Jan 1, 2026",
      "endDate": "Feb 1, 2026"
    }
  ]
}
```

#### 4. Month / Matrix Progress & Custom JSON Card
- Month Matrix (`MONTH_PROGRESS`): `{ "version": 1, "label": "Reading Goal", "total": 30, "completed": 14 }`
- Custom JSON (`JSON_CARD`): supports structured `blocks` (`header`, `row`, `metric`, `progress`, `matrix`, `list`, `divider`, `text`) or any flat key/value JSON object.

---

## Building

Requires JDK 17 and Android SDK (`platforms;android-35`):

```sh
./gradlew assembleDebug
./gradlew testDebugUnitTest
```
