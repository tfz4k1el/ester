# ester

A zero-animation, widget-focused Android Home launcher optimized for e-ink tablets (built and tested for the Onyx Boox C69 M Star at `758×1024`, `212 dpi`, Android 11).

## Features

- **Pure E-Ink UI:** High-contrast `#FFFFFF` / `#000000` layout, crisp borders, no ripples/animations, paginated app drawer, and hardware page/volume key support.
- **Long-Press Grid Dial (No Dragging):** Long-press any widget (built-in, JSON, shortcut, or third-party) to dial **Columns (Width)**, **Rows (Height)**, **Start Column**, **Start Row**, and **Desktop Page** with live occupancy preview.
- **Built-in Widgets:** Calendar, Digital Clock, Progress/Book Card, Month/Habit Matrix, Moon Phase, App Shortcuts.
- **Third-Party Android Widgets:** Standard `AppWidgetHost` integration.
- **JSON-Fed Custom Widgets:** Supports Inline JSON, Local JSON Files, HTTP JSON URLs, and external `ACTION_UPDATE_WIDGET` broadcasts. See [WIDGET_JSON_SPEC.md](WIDGET_JSON_SPEC.md).

## Building

Requires JDK 17 and Android SDK (`platforms;android-35`):

```sh
./gradlew assembleDebug
./gradlew testDebugUnitTest
```
