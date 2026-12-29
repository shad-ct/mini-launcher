# Mini Launcher

<p align="center">
  <img src="docs/icon.png" alt="Mini Launcher icon" width="128">
</p>

<p align="center">
  A minimal, pure-Java Android launcher — ultra-small APK, low RAM, zero ads, zero analytics, zero third-party dependencies, and no <code>INTERNET</code> permission.
</p>

<p align="center">
  <strong>Application ID:</strong> <code>com.minilauncher</code> (<code>com.minilauncher.debug</code> with <code>DEBUG=1</code>) &nbsp;•&nbsp;
  <strong>Android:</strong> 5.0 (API 21) – 16 (API 36) &nbsp;•&nbsp;
  <strong>Java package:</strong> <code>app.mini</code>
</p>

---

## Branches

This repository maintains two active branches depending on how lightweight you want the APK:

| Branch | Focus | Approximate APK Size* |
| --- | --- | --- |
| **`master`** | Core minimal launcher, smallest possible footprint | ~`112 KB` (`120 KB` via CI build) |
| **`maximum-feature`** | Core launcher + bonus chess time, quit-and-bank timer pill, strict-mode protection, app groups & schedules | ~`136 KB` (`145 KB` via CI build) |

*\*Exact sizes depend on whether local `tools/` DEX stripping & `zopfli` are run. See [docs/MAXIMUM_FEATURE_LOG.md](docs/MAXIMUM_FEATURE_LOG.md) for byte-level comparisons.*

---

## Features

### Core (`master` & `maximum-feature`)
- **Minimal Home canvas:** unclipped free-drag & resize for Clock/Date, Battery, Year/Day/Month/Week bars, Countdown card, RAM & storage, Next alarm, Pinned note, Pinned apps, and Phone icon.
- **Inline Home editing:** long-press Home (or any widget) to move, resize, change styles, toggle cards, flip controls top/bottom, switch pinned apps between `Group`/`One` move and `Horizontal`/`Vertical` icon dock, and reset a single item, apps only, or all.
- **Smart snapping guides:** hairline alignment guides with haptic tick on Home and Widgets (move & resize).
- **App drawer & widgets:** searchable List or Grid (`3–6` cols), icons-only mode, rounded app cards, deduplicated `Recent` apps, grayscale icons, A–Z quick-jump strip, and a left-swipe free-form native `AppWidgetHost` canvas.
- **App limits & focus gates:** per-app `Wait` timer, `Math` puzzle, `Block`, `Random`, session limit, cooldown period, daily cap, `Once`/`Grace window` unlock modes, and a draggable floating countdown pill via Accessibility (`canRetrieveWindowContent="false"`).
- **2-tab Settings:** **`Launcher`** (3 themes: OLED Black, White, Dracula; custom `.ttf`/`.otf`/`.zip` fonts; custom wallpaper with opacity & blur; Home, Drawer, Gestures, More) and **`Screen time`** (Today's usage summary + App limits).
- **Compact vector icons:** inline SVG-path stroke icons across menus, tabs, controls, and actions.

### Extended Focus Features (`maximum-feature` branch)
- **"Use it a little more" (+3 min via mini chess):** when a limited app hits its session limit, cooldown, or daily limit, win a short verified chess puzzle (30 approachable puzzles: **19 Mate-in-1 + 11 forcing Mate-in-2**) to earn `+3 min` of extra time. Includes unlimited retries, vector piece silhouettes (works with any custom font), and a `Hint` button after 2 failed attempts.
- **Quit anytime & bank unused time:** tap the running floating countdown pill to open a quick card (**`Quit now • +MM:SS`** / **`Keep using`**). Quitting early exits to Home and banks your unused session time (e.g., quit at `1:00` of a `3:00` session → save `2:00` → next fresh session after the break starts at **`5:00`**). Anti-exploit guard prevents rapid quit/reopen farming and respects daily caps.
- **`Protect limits` (strict mode):** optional toggle in `Settings → Screen time`. Adding new limits/groups and turning protection ON stays instant; disabling, editing, deleting, or downgrading the challenge requires completing **`Wait 15s`**, **`Chess`**, or **`Math`**.
- **App groups:** bundle multiple apps (e.g., *Social media*) to share one combined rule, daily usage total, session timer, cooldown, rollover bank, chess bonus, and schedule.
- **Day & time-of-day schedules:** schedule both individual apps and groups by **`Every day`**, **`Weekdays`**, **`Weekends`**, or custom `M–S` days, plus optional **`From` / `To`** time windows (including overnight windows like `22:00–07:00`).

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

## How to Install

### Option 1: Download a Release APK
1. Open the repository's **Releases** page on GitHub and download either:
   - `mini-launcher-core.apk` (`master` branch — minimal footprint)
   - `mini-launcher-max.apk` (`maximum-feature` branch — full focus/chess/group/schedule suite)
2. Install the APK on Android 5.0+ (allow installing from your browser/Files app if prompted).
3. Set Mini Launcher as your default home app when prompted (or via Android Settings → Apps → Default apps).
4. **Optional permissions** (found in `Settings → More → Permissions`):
   - **Usage access** — shows today's screen time totals.
   - **Accessibility service** — enables double-tap-to-lock, system-wide app limit enforcement, and the floating countdown pill. *(Android 13+: if the toggle is greyed out on a sideloaded APK, open **App info → ⋮ → Allow restricted settings** first.)*

### Option 2: Install via `adb`
```sh
adb install -r app/build/mini-launcher.apk
```

### Option 3: Build from Source
Requires JDK 17+, Android SDK (`platforms;android-36` and `build-tools;36.0.0`), and `7z`.

```sh
# Run standalone JVM tests (chess puzzles, schedules, time-bank anti-exploit checks)
bash tests/run-tests.sh

# Build a verified release APK (no Gradle required; writes app/build/mini-launcher.apk)
bash scripts/build-ci.sh
```

Set `MINI_KEYSTORE`, `MINI_KS_PASS`, `MINI_KS_ALIAS` (and optional `MINI_KEY_PASS`) to sign with your own release keystore.

---

## Architecture & Docs

- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) — module map, navigation geometry, and build pipeline
- [docs/BACKLOG.md](docs/BACKLOG.md) — completed work, requirements, and open backlog
- [docs/MAXIMUM_FEATURE_LOG.md](docs/MAXIMUM_FEATURE_LOG.md) — detailed engineering log, design decisions, issues fixed, and APK size tracking for `maximum-feature`

---

## Privacy

Mini Launcher collects and shares **no data** and requests **no `INTERNET` permission**. All preferences, limits, groups, schedules, and usage records stay strictly on your device.

---

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for branch guidelines, core principles, build/test commands, and the PR checklist.
