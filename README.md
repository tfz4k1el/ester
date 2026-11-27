# ester

A zero-animation, widget-focused Android Home launcher optimized for e-ink tablets (built and tested for the Onyx Boox C69 M Star at `758×1024`, `212 dpi`, Android 11).

## Features

- **Pure E-Ink UI:** High-contrast `#FFFFFF` / `#000000` layout, crisp borders, zero ripples/animations, custom font support (`.ttf`/`.otf`), wallpaper dimming/grayscale, and hardware page/volume key page flipping.
- **Long-Press Grid Dial (No Dragging):** Long-press any widget (built-in, JSON, shortcut, quick tile, or third-party) to dial **Columns (Width)**, **Rows (Height)**, **Start Column**, **Start Row**, and **Desktop Page** with live occupancy preview.
- **Built-in Widgets:** Calendar, Digital Clock, Weather (Open-Meteo), Photo Frame, Habit Tracker, Reading Analytics (with 7-day bar chart), Quick Tiles (Wi-Fi, Bluetooth, Brightness, etc.), Month/Matrix Progress, Moon Phase, App Shortcuts.
- **Icon Pack Support:** Supports external symbol/monochrome icon packs (e.g., [Arcticons Black](https://github.com/Arcticons-Team/Arcticons/releases)) with optional monochrome black tinting and show/hide app label + status bar toggles in Settings.
- **Full-Screen App Drawer:** Instant search, list/grid views, hide/unhide apps, pin shortcuts to Desktop.
- **Third-Party Android Widgets:** Standard `AppWidgetHost` integration.
- **JSON-Fed Custom Widgets:** Supports Inline JSON, Local JSON Files (`Documents/ester/`), HTTP JSON URLs, and external `ACTION_UPDATE_WIDGET` broadcasts. See [WIDGET_JSON_SPEC.md](WIDGET_JSON_SPEC.md).

## Building

Requires JDK 17 and Android SDK (`platforms;android-35`):

```sh
./gradlew assembleDebug
./gradlew testDebugUnitTest
```
