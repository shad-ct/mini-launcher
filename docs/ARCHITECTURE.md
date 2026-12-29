# Mini Launcher — Architecture Overview

Mini Launcher is an ultra-lightweight, pure-Java Android launcher built directly with `aapt2 + javac + d8/R8 + zipalign + apksigner` (no Gradle, no AndroidX, no third-party dependencies, no `INTERNET` permission).

- **Application ID:** `com.minilauncher` (`com.minilauncher.debug` when `DEBUG=1`)
- **Java package:** `app.mini`

## Build

```sh
app/build.sh            # builds app/build/mini-launcher.apk (release R8 shrink/optimize)
DEBUG=1 app/build.sh    # builds com.minilauncher.debug with FrameMeter enabled
```

Requirements: JDK 17+, Android SDK with `platforms/android-36`, numeric `build-tools` (e.g., `36.0.0`), `7z` (optional: Python `zopfli`).

- `tools/GenStrings.java` packs all used `res/values/strings.xml` entries into `S.java` (deflated inside `classes.dex`) instead of storing them uncompressed in `resources.arsc`.
- `tools/DexStrip.java` & `tools/DexMark.java` strip debug tables and R8 marker bytes.
- `Ic.java` renders UI icons from compact SVG path strings instead of XML vector drawables.

## Navigation & Pager Geometry

`MainActivity` hosts a single `Pager` with 3 horizontal pages:

```
[ WidgetsPage (-1) ]  <-- swipe right --  [ HomeView (0) ]  -- swipe left -->  [ AppListView (+1) ]
```

- `HomeView` is created immediately at launch.
- `AppListView` and `WidgetsPage` are **lazily instantiated** on first open/swipe and dropped under severe `onTrimMemory`.
- Modal screens (`SettingsScreen`, `ThemeScreen`, `FontScreen`, `WidgetPickerScreen`, `ManageScreen`, `SetupScreen`) extend `Screen` and push onto `MainActivity.stack`.
- All dialogs/menus use `BottomSheet` (with optional leading `Ic` stroke icons).

## Core Files (`app/src/app/mini/`)

| File | Responsibility |
| --- | --- |
| `MainActivity.java` | Activity lifecycle, insets, navigation stack, app launch & limit interception, `appMenu` with icons, `onActivityResult` |
| `Pager.java` | Horizontal 3-page gesture container (Widgets ↔ Home ↔ Apps), swipe-down shade, double-tap lock, pinch reveal |
| `HomeView.java` | Unclipped free-drag/resize Home canvas (12 movable items incl. Phone icon), inline style/edit bar, `Group`/`One` pinned app dragging, `Horizontal`/`Vertical` icon dock, scoped Reset, smart snap guides |
| `AppListView.java` | Searchable List or Grid (`3–6` cols) app drawer, icons-only mode, rounded app cards, A–Z index strip, usage badges, deduplicated `Recent` apps |
| `WidgetsPage.java` | Title-less free-form native `AppWidgetHost` canvas with smart snap guides on move & resize, configure, remove |
| `WidgetPickerScreen.java` | Searchable picker of installed Android `AppWidgetProviderInfo`s (including work profile) |
| `Limits.java` | Per-package app limits, **app groups (`lim_groups`/`lim_grp:`)**, **day & time-of-day schedules** (incl. overnight windows), **strict-mode protection settings**, gate rules, cooldowns, grace windows, today's tracked usage, **time bank rollover (`lim_bk`, `lim_qa`, `lim_sb`)**, and **chess bonus time (`lim_de`, `grantBonus`)** |
| `StrictGuard.java` | `BottomSheet` unlock challenge (`Wait 15s`, `Chess`, or `Math`) protecting disabling/editing/deleting limits, groups, and strict-mode settings (`maximum-feature` branch) |
| `GateActivity.java` | Isolated focus-gate overlay (`Wait` timer, `Math` puzzle, `Block`, **Scheduled block**, `Daily limit`, `Cooldown`, `Session expired`, group subtitle, and **interactive mini chess bonus screen**) |
| `ChessPuzzle.java` | Pure-Java chess rules engine (legal moves, check/checkmate) and 30 verified easy-to-friendly Mate-in-1 / forcing Mate-in-2 puzzles (`maximum-feature` branch) |
| `ChessBoardView.java` | Theme-aware vector `Canvas` chessboard with geometric Staunton-style piece silhouettes, legal move markers, check/error/hint highlights (`maximum-feature` branch) |
| `LimitsScreen.java` | `Screen time` tab content: Today usage summary card, **`Protect limits` strict-mode card**, **App groups**, limited app cards (incl. schedules & saved time bank), shared rule+schedule editor `BottomSheet`, searchable multi-app group picker, and 2-button `Add app` / `New group` bar |
| `LockService.java` | Optional `AccessibilityService`: double-tap lock, system-wide app limit enforcement (`eventTypes = 0` when no limits active, `canRetrieveWindowContent=false`), draggable & tappable `TYPE_ACCESSIBILITY_OVERLAY` countdown pill with **`Quit now`** early-exit banking menu + confirmation toast |
| `Snap.java` | Shared smart alignment guide math, haptic tick feedback, and hairline `Guides` overlay for Home & Widgets |
| `SettingsScreen.java` | Two-tab settings (`Launcher` & `Screen time`), no back icon; swipe right or system Back exits |
| `ThemeScreen.java` | 3 themes: OLED Black (`0`), White (`1`), Dracula (`2`) |
| `FontScreen.java` | Active font preview, zero-byte system Typefaces, SAF `.ttf`/`.otf`/`.zip` installer, font link resolver |
| `Wall.java` | Low-RAM custom wallpaper (`wall.jpg` downscaled `RGB_565`), opacity (`0–100%`), `RenderEffect`/box blur (`0–25`) |
| `Ic.java` | Compact SVG-path drawable icons rendered on demand |
| `Prefs.java` | Single `SharedPreferences("s", 0)` store for all settings, limits, recent log, and widget entries |
| `Apps.java` | Background app discovery, disk label cache, 12 MB icon LRU cache, foreground usage stats |
