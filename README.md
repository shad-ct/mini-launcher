# Mini Launcher

<p align="center">
  <img src="docs/icon.png" alt="Mini Launcher icon" width="128">
</p>

A minimal, lightweight pure-Java Android launcher in an APK of ~109 KB (`111,549` bytes), with low RAM use, zero ads, zero analytics, zero third-party dependencies, and no `INTERNET` permission.

- **Application ID:** `com.minilauncher` (`com.minilauncher.debug` with `DEBUG=1`)
- **Java package:** `app.mini`
- **Supported Android versions:** Android 5.0 (API 21) – Android 16 (API 36)

## Features

- **Minimal Home canvas:** unclipped free-drag & resize for Clock/Date, Battery, Year/Day/Month/Week bars, Countdown card, RAM & storage, Next alarm, Pinned note, Pinned apps, and Phone icon.
- **Inline Home editing:** long-press Home (or any widget) to move, resize, change styles, toggle cards, flip controls top/bottom, switch pinned apps between `Group` / `One` move and `Horizontal` / `Vertical` icon dock, and reset a single item, apps only, or all.
- **Smart snapping guides:** hairline alignment guides with haptic tick on Home and Widgets (move & resize).
- **App drawer & widgets:** searchable List or Grid (`3–6` cols), icons-only mode, rounded app cards, deduplicated `Recent` apps, grayscale icons, A–Z quick-jump strip, and a left-swipe free-form native `AppWidgetHost` canvas.
- **App limits & focus gates:** per-app `Wait` timer, `Math` puzzle, `Block`, `Random`, session limit, cooldown waiting period, daily cap, `Once` / `Grace window` unlock modes, and a draggable floating countdown pill via Accessibility (`canRetrieveWindowContent="false"`).
- **2-tab Settings:** **`Launcher`** (3 themes: OLED Black, White, Dracula; custom `.ttf`/`.otf`/`.zip` fonts; custom wallpaper with opacity & blur; Home, Drawer, Gestures, More) and **`Screen time`** (Today's usage summary + App limits).
- **Icons throughout:** compact inline SVG-path stroke icons across menus, tabs, controls, and delete actions.

## Build

Requires JDK 17+, Android SDK with `build-tools;36.0.0` (or newer) and `platforms;android-36`, and `7z` (optional: Python `zopfli`). `ANDROID_SDK_ROOT` defaults to `~/Android/Sdk`.

```sh
app/build.sh            # writes app/build/mini-launcher.apk (debug-signed by default)
DEBUG=1 app/build.sh    # installs side-by-side as com.minilauncher.debug with FrameMeter
app/build-aab.sh        # writes app/build-aab/mini-launcher.aab (Play bundle; needs bundletool)
```

The version comes from [VERSION](VERSION). To sign with your own keystore set `MINI_KEYSTORE`, `MINI_KS_PASS`, and `MINI_KS_ALIAS` (plus optional `MINI_KEY_PASS`). See [CONTRIBUTING.md](CONTRIBUTING.md).

## Privacy

Mini Launcher collects and shares no data and requests no `INTERNET` permission. All settings, limits, and usage records stay on your device.

## Screenshots

Stale screenshots from before the Mini Launcher rebrand were removed. Capture fresh device screenshots into `docs/screenshots/` after installing `app/build/mini-launcher.apk`.
