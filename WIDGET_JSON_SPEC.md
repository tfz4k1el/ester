# ester — JSON Widget Specification

Custom widgets inside **ester** are driven by plain JSON so you can feed data from scripts, Termux, local files, or HTTP APIs without changing launcher code.

---

## 1. Data Sources (per widget)

Long-press any JSON-capable widget → **Settings** to choose how it loads data:

1. **Inline JSON** — stored directly inside the launcher.
2. **Local JSON File** — path on device (e.g. `/sdcard/Documents/ester/weather.json`, or relative filename inside `Documents/ester/`).
3. **HTTP JSON URL** — GET request returning JSON (refreshed on `↻` or app resume).
4. **External Broadcast Push** — push JSON directly from ADB, Termux, or Tasker:
   ```sh
   adb shell am broadcast -a com.eink.launcher.ACTION_UPDATE_WIDGET \
     --es widget_id "<WIDGET_ID>" \
     --es json '{"title":"Server","blocks":[{"type":"metric","label":"Load","value":"0.42"}]}'
   ```

---

## 2. Widget Types & Schemas

### A. `JSON_CARD` (Scalable Server-Driven UI Card)

```json
{
  "version": 1,
  "title": "System Monitor",
  "subtitle": "Updated 01:20",
  "blocks": [
    { "type": "header", "left": "Node 1", "right": "ONLINE" },
    { "type": "metric", "label": "CPU Load", "value": "18%", "detail": "42°C" },
    { "type": "row", "rowItems": [
      { "label": "Down", "value": "42 MB/s" },
      { "label": "Up", "value": "11 MB/s" }
    ]},
    { "type": "progress", "label": "Disk", "progress": 0.64, "caption": "64%" },
    { "type": "matrix", "total": 30, "filled": 14, "cols": 7 },
    { "type": "divider" },
    { "type": "list", "items": ["Backup OK", "Sync idle"] },
    { "type": "text", "text": "Tap to open Termux", "size": "sm", "bold": false }
  ],
  "tapAction": {
    "type": "launch_app",
    "packageName": "com.termux"
  }
}
```

Supported `blocks[].type`:
- `header` (`left`, `right`)
- `metric` (`label`, `value`, `detail`)
- `row` (`rowItems`: array of `{ "label", "value" }`)
- `progress` (`label`, `progress`: `0.0..1.0`, `caption`)
- `matrix` (`total`, `filled`, `cols`)
- `list` (`items`: string array)
- `divider`
- `text` (`text`, `size`: `"sm" | "md" | "lg"`, `bold`)

> **Tip:** Arbitrary flat JSON objects (e.g. `{"temp":"24C","humidity":"51%"}`) are also auto-rendered into key/value rows even without a `blocks` array.

### B. `READING_STREAK` (Reading Analytics)

```json
{
  "version": 1,
  "title": "Reading",
  "streak": 6,
  "todayAmount": 35,
  "dailyGoal": 45,
  "goalUnit": "min",
  "weeklyMinutes": [20, 45, 30, 50, 40, 25, 35]
}
```

### C. `MONTH_PROGRESS` (Matrix Progress Override)

```json
{
  "version": 1,
  "label": "Reading Goal",
  "total": 30,
  "completed": 14
}
```

### D. `MOON_PHASE` (Optional Override)

```json
{
  "version": 1,
  "dateLabel": "11-27",
  "phaseName": "Waning gibbous",
  "phaseFraction": 0.62,
  "moonrise": "20:52",
  "moonset": "08:52"
}
```

### E. `CURRENTLY_READING` (Currently Reading Card)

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

- `progress`: accepts `0.0..1.0` or `0..100`.
- `coverPath`: optional local file path to a book cover image.

### F. `STREAK` (Multi-Streak Ring Progress Card)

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

---

## 3. Resizing & Transparency (No Dragging)

Long-press **any** widget (built-in, JSON, shortcut, quick tile, or third-party Android widget) to open the **Grid Span Popup**:
- Dial **Columns (Width)** and **Rows (Height)** using `−` / `+`
- Dial **Start Column**, **Start Row**, and **Desktop Page**
- Toggle **Transparent Background** for that individual widget
- View the live cell occupancy grid (`Auto-Fit` resolves overlaps)
