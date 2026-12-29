# Mini Launcher

<p align="center">
  <img src="docs/icon.png" alt="Mini Launcher icon" width="128">
</p>

<p align="center">
  A minimal, lightweight pure-Java Android launcher in an APK of ~109 KB (`111,549` bytes), with low RAM use, zero ads, zero analytics, zero third-party dependencies, and no <code>INTERNET</code> permission.
</p>

<p align="center">
  <strong>Application ID:</strong> <code>com.minilauncher</code> (<code>com.minilauncher.debug</code> with <code>DEBUG=1</code>) &nbsp;•&nbsp;
  <strong>Android:</strong> 5.0 (API 21) – 16 (API 36) &nbsp;•&nbsp;
  <strong>Java package:</strong> <code>app.mini</code>
</p>

> Looking for bonus time via mini chess puzzles, quit-and-bank rollover timers, strict-mode settings protection, app groups, and schedules? See the **`maximum-feature`** branch.

---

## Screenshots

<p align="center">
  <img src="docs/media/mini-launcher-promo.gif" alt="Mini Launcher — Swiss B&amp;W promo animation" width="100%">
  <br>
  <sub><a href="docs/media/mini-launcher-promo.mp4">Watch full-HD promo with music (MP4, 1280×720)</a></sub>
</p>

### Out of the Box (Default)

<p align="center">
  <img src="docs/screenshots/default-showcase.jpg" alt="Mini Launcher default setup — Widgets, Home, and App Drawer" width="100%">
</p>

| Default Home | Default App Drawer | Default Widgets |
| :---: | :---: | :---: |
| <img src="docs/screenshots/08-default-home.jpg" alt="Default Home" width="200"> | <img src="docs/screenshots/09-default-drawer.jpg" alt="Default App Drawer" width="200"> | <img src="docs/screenshots/10-default-widgets.jpg" alt="Default Widgets" width="200"> |

### Customized Setup

<p align="center">
  <img src="docs/screenshots/hero-showcase.jpg" alt="Mini Launcher customized setup — Widgets, Home Canvas, and App Drawer" width="100%">
</p>

| Home Canvas | App Drawer | Widgets Panel | Arrange & Resize |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/01-home.jpg" alt="Home Canvas" width="200"> | <img src="docs/screenshots/02-drawer.jpg" alt="App Drawer" width="200"> | <img src="docs/screenshots/03-widgets.jpg" alt="Widgets Panel" width="200"> | <img src="docs/screenshots/04-edit-home.jpg" alt="Arrange and Resize" width="200"> |

| Quick Menu | Screen Time | Focus Gate |
| :---: | :---: | :---: |
| <img src="docs/screenshots/05-menu.jpg" alt="Quick Menu" width="200"> | <img src="docs/screenshots/06-screentime.jpg" alt="Screen Time" width="200"> | <img src="docs/screenshots/07-focus-gate.jpg" alt="Focus Gate" width="200"> |

---

## Features

- **Minimal Home canvas:** unclipped free-drag & resize for Clock/Date, Battery, Year/Day/Month/Week bars, Countdown card, RAM & storage, Next alarm, Pinned note, Pinned apps, and Phone icon.
- **Inline Home editing:** long-press Home (or any widget) to move, resize, change styles, toggle cards, flip controls top/bottom, switch pinned apps between `Group` / `One` move and `Horizontal` / `Vertical` icon dock, and reset a single item, apps only, or all.
- **Smart snapping guides:** hairline alignment guides with haptic tick on Home and Widgets (move & resize).
- **App drawer & widgets:** searchable List or Grid (`3–6` cols), icons-only mode, rounded app cards, deduplicated `Recent` apps, grayscale icons, A–Z quick-jump strip, and a left-swipe free-form native `AppWidgetHost` canvas.
- **App limits & focus gates:** per-app `Wait` timer, `Math` puzzle, `Block`, `Random`, session limit, cooldown waiting period, daily cap, `Once` / `Grace window` unlock modes, and a draggable floating countdown pill via Accessibility (`canRetrieveWindowContent="false"`).
- **2-tab Settings:** **`Launcher`** (3 themes: OLED Black, White, Dracula; custom `.ttf`/`.otf`/`.zip` fonts; custom wallpaper with opacity & blur; Home, Drawer, Gestures, More) and **`Screen time`** (Today's usage summary + App limits).
- **Icons throughout:** compact inline SVG-path stroke icons across menus, tabs, controls, and delete actions.

---

## How to Install

### Option 1: Install via `adb`
```sh
adb install -r app/build/mini-launcher.apk
```

### Option 2: Build from Source
Requires JDK 17+, Android SDK with `build-tools;36.0.0` (or newer) and `platforms;android-36`, and `7z` (optional: Python `zopfli`). `ANDROID_SDK_ROOT` defaults to `~/Android/Sdk`.

```sh
app/build.sh            # writes app/build/mini-launcher.apk (debug-signed by default)
DEBUG=1 app/build.sh    # installs side-by-side as com.minilauncher.debug with FrameMeter
app/build-aab.sh        # writes app/build-aab/mini-launcher.aab (Play bundle; needs bundletool)
```

The version comes from [VERSION](VERSION). To sign with your own keystore set `MINI_KEYSTORE`, `MINI_KS_PASS`, and `MINI_KS_ALIAS` (plus optional `MINI_KEY_PASS`).

---

## Privacy

Mini Launcher collects and shares no data and requests no `INTERNET` permission. All settings, limits, and usage records stay on your device.
