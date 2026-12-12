# Changelog

All notable changes to **ester** (`com.eink.launcher`) are documented in this file.

## [1.3.0] - 2026-12-12

### Added
- **Presets menu & built-in presets**:
  - Added a **Presets** button in the `ester` menu dialog (`EsterMenuDialog`) opening `PresetsDialog`.
  - Added `LauncherPresets` with the **Hafiz Reader** preset (4×5 two-page bento/reader grid, theme/wallpaper settings without media, and cleanly initialized widgets without book logs, habit logs, or image paths) and **Classic Default**.
  - Added `MainViewModel.applyPreset` sharing a clean layout/SQLite reset path with `resetToDefaultLayout`.
- **Homescreen swipe-down Control Center gesture**:
  - Swiping down anywhere on the homescreen pulls down the system Control Center via `EsterAccessibilityService` gesture dispatch (with fallback to `StatusBarManager` / `GLOBAL_ACTION_QUICK_SETTINGS`), supporting both visible and hidden status bar modes.

### Changed
- **System-only status bar**:
  - Removed the custom launcher status bar (`EInkStatusBar`) so only the Android system status bar is shown when **Show Status Bar** is enabled; disabling it simply hides the system status bar.
- **Widgets & touch refinements** (`NewWidgets`):
  - Refined spacing, icon sizing, stroke weights, progress layout, and contrast across `QuickTileWidget` and `CurrentlyReadingWidget`.

### Fixed
- Swiping down on the homescreen when the status bar is hidden now peeks the transient system bar before pulling down Control Center.
- Prevented repeated gesture dispatch while an accessibility pull-down gesture is already in progress.

## [1.2.1] - 2026-11-28

### Fixed
- Stability, reader sync, and widget configuration dialog bug fixes across `MainActivity`, `MainViewModel`, `EsterDatabase`, `ReaderSyncRepository`, and `KoreaderReader`.

## [1.2.0] - 2026-11-28

### Added
- Universal KOReader, NeoReader, and UsageStats synchronization for reading widgets.

## [1.1.0] - 2026-11-24

### Changed
- Renamed launcher to **ester** with icon pack support, refined widgets, and full-screen UI.
