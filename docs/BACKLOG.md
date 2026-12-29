# Mini Launcher — Backlog & Change Tracker

This document tracks all requested features, completed work, open backlog items, design decisions, and future suggestions so any developer or agent can immediately continue work while honoring the launcher's core philosophy.

> **Core Philosophy:** Keep the APK tiny (well under ~100–120 KB), keep RAM minimal (lazy views, no idle threads, no bundled assets/fonts, no third-party libraries), zero ads/analytics, no `INTERNET` permission, pure Java on Android framework APIs.

---

## Status Summary

| Area | Status | Notes |
| --- | --- | --- |
| Build script fix (`build-tools` sorting) | Done | Ignores non-version directories like `debian` in `app/build.sh` |
| `GenStrings` newline escape fix | Done | Emits `\n` instead of `\u000a` in generated `S.java` |
| Reduce themes to 3 (OLED Black, White, Dracula) | Done | Removes Ink/Paper/Dusk/Moss/Sand/Cocoa; adds visible theme labels |
| Remove icon packs | Done | Removes `PackScreen`, manifest `<queries>`, `Apps` pack loader, prefs & strings |
| Settings cleanup (remove Support, About, 4-button bottom bar) | Done | Moves `Permissions` row into Settings → `More` dropdown |
| Font installer, preview & download sources | Done | Built-in zero-byte system Typefaces + SAF `.ttf`/`.otf` import + live preview + browser links |
| Home screen bar size customization | Done | Year/Day bar width & height sliders (live update) |
| Deduplicate Recent apps from All apps | Done | Apps shown in `Recent` are hidden from the main alphabetical list (still searchable) |
| Left-swipe native AppWidget panel | Done | Real Android `AppWidgetHost` supporting Google Tasks, WhatsApp & any app widget |
| Black & white (grayscale) app icons | Done | Toggle in Settings → `More`; `ColorMatrix` saturation `0` baked into cached icon bitmap (+0 APK bytes) |
| Double-tap-to-lock fixes | Done | Cancels child touch on double-tap, checks `LockService.live`, exposes Device Admin fallback, handles Android 13+ restricted settings & rebind prompt (+0 APK bytes) |
| Custom wallpaper with blur & opacity | Done | Settings → `Wallpaper`; SAF picker saved as downscaled `RGB_565` JPEG, `0–100%` opacity, `RenderEffect` blur (API 31+) / box-blur fallback (API 21–30) |
| `DexMark.java` Android 15 DEX verifier fix | Done | Preserves original `~~R8{...}` string length (filled with `'~'`) instead of truncating/zeroing, which broke ART when `"×"` sorted after `~~R8` |
| Free-form Widgets canvas (title-less, drag move/resize) | Done | Live `AppWidgetHostView` reuse across edit toggles, persistent `pending_w`, inline error labels, `fillViewport`, `Gravity.TOP\|LEFT`, Pager mid-slide fix |
| Remove bottom charging line (`100% • Full`) | Done | Removed `chgLine` below the call button; top-right battery icon/% stays |
| Live Home overlays (wallpaper + bar sizing) | Done | Settings launches compact translucent live cards directly over Home (`openLive`/`closeLive`) |
| Arrange Home elements freely | Done | Drag clock/date/battery, Year bar, Day bar, and pinned apps list freely (`Prefs.H_POS`) with Reset/Done |
| Fonts link paste + `.zip` import | Done | Converts Google Fonts specimen/CSS links to download URLs (zero `INTERNET` permission) and extracts `.ttf`/`.otf` from `.zip` |
| Top notch / cutout wallpaper fix | Done | `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS` (API 30+) / `SHORT_EDGES` (API 28–29) verified live on V2307 |
| All Apps grid view & icons-only mode | Done | `GridView` (`3–6` cols slider) + deduplicated `Recent` row + `Icons only` mode (48 dp grid icons, 36 dp list icons, grayscale compatible) |
| Unclipped Home dragging + per-element resizing | Done | All 10 Home widgets are direct `HomeView` children (`clipChildren=false`), freely draggable edge-to-edge with live `50%–220%` `Size` slider |
| Extra built-in zero-bloat Home widgets | Done | Month bar, Week bar, Countdown/days-since rounded square card (big bold day number + caption + annual cycle bar), RAM & storage, Next alarm, Pinned note |
| Async smooth Grid/icon-only loading + hide A–Z strip | Done | 12 MB icon `LruCache`, API 21-safe `iconAsync`, preload when Grid/icon-only/Home icons on, stable adapter IDs, `Show alphabet strip` toggle |
| Merge `Fonts` & `Font` in Settings | Done | `Font size` moved into `FontScreen`; `Status bar` moved into `Settings → Home`; separate `Font` group removed |
| Home apps multi-add + Text / Icons-only / Icons+text | Done | Moved `Home apps` multi-select picker into `Settings → Home`; added `Home apps style` (5 icons/row wrap in Icons-only) |
| Split Clock/Date & Battery + visual style pickers | Done | 11 independent movable/resizable Home entities; 4 Clock styles, 5 Battery styles (incl. Ring gauge), 5 Progress bar styles (incl. Percent cards) (+0 APK bytes) |
| **Bonus +3m time via mini chess puzzle** (`maximum-feature`) | Done (QA pending) | Verified 30 easy-to-friendly puzzles (19 M1 + 11 forcing M2, 30/30 JVM pass), pure-Java engine, vector board, retry + Hint after 2 fails; see [MAXIMUM_FEATURE_LOG.md](MAXIMUM_FEATURE_LOG.md) |
| **Quit anytime + bank unused time** (`maximum-feature`) | Done (QA pending) | Tappable floating countdown pill (`Quit now • +MM:SS`), deferred rollover bank with anti-exploit guards (6/6 state checks pass), saved-time badge in `Screen time`; see [MAXIMUM_FEATURE_LOG.md](MAXIMUM_FEATURE_LOG.md) |
| **Protect limits (strict mode)** (`maximum-feature`) | Done (QA pending) | Toggle in `Screen time`; adding stays instant, disabling/editing/deleting limits or groups (or turning protection off / switching challenge) requires `Wait 15s`, `Chess`, or `Math` |
| **App groups & schedules** (`maximum-feature`) | Done (QA pending) | Named app groups sharing one combined rule/usage/session/bank/bonus, plus day masks (`Every day` / `Weekdays` / `Weekends` / custom `M–S`) and time windows (incl. overnight `22:00–07:00`) |

---

## Detailed Requirements & Decisions

### 1. Themes (3 only)
- **Themes:**
  - `0` — **OLED Black** (`#000000` background, high-contrast crisp white/grey text & subtle dark surfaces)
  - `1` — **White** (`#FFFFFF` background, dark text, soft grey surfaces)
  - `2` — **Dracula** (`#282A36` background, `#343746` surface, `#44475A` field/track, `#F8F8F2` text, `#A8B0D4` readable dim text)
- Existing theme indices `>= 3` safely clamp to `0` (OLED Black).
- `ThemeScreen` displays visible theme names on cards so each option is immediately clear.

### 2. Icon Pack Removal
- Completely removed: `PackScreen.java`, `Prefs.PACK`, `Act` case 8, `SettingsScreen` row, `Apps` pack loading/resolution (`PACK_ACTIONS`, `pack`, `packRes`, `packName`, `packIcon`, `loadPack`, `packs`), manifest `<queries>` for ADW/Nova/Apex themes, unused strings.
- Kept: `Show app icons` toggle (system icons only) in Settings → `More` because the request asked to remove icon packs, not app icons.

### 3. Fonts (zero-bloat design)
- **No bundled font files in APK** (keeps APK tiny).
- Built-in Android Typefaces (0 bytes added):
  - `Default` (system sans-serif)
  - `Sans Light` (`sans-serif-light`)
  - `Sans Condensed` (`sans-serif-condensed`)
  - `Serif` (`Typeface.SERIF`)
  - `Monospace` (`Typeface.MONOSPACE`)
- Custom font install via Storage Access Framework (`Intent.ACTION_OPEN_DOCUMENT`, zero storage permission needed):
  - Copies `.ttf` / `.otf` to `getFilesDir()/fonts/` (validated via `Typeface.createFromFile`, max 10 MB per file to protect storage/RAM).
  - Supports deleting installed custom fonts.
  - Applied app-wide via `UI.tf` (all `TextView`s, search bar, clock/date, title bars, A-Z index, usage badges).
- **Live Preview:** Top card renders sample clock, date, heading, and pangram/digits in the active font; each row previews itself in its own Typeface.
- **Download Sources (browser links only, no `INTERNET` permission):**
  - Google Fonts (`https://fonts.google.com`)
  - Fontshare (`https://www.fontshare.com`)
  - Open Foundry (`https://open-foundry.com`)
  - Nerd Fonts (`https://www.nerdfonts.com/font-downloads`)

### 4. Settings Cleanup
- Removed from `SettingsScreen`:
  - `Support` group (Buy a coffee, GitHub Sponsors, Website, Source, Bug report)
  - `About` group (brand row, Privacy, Version, `aboutSheet`)
  - 4-button bottom bar (`Back`, `Permissions`, `Share`, `About`) — removes the duplicate Back button while keeping the title bar Back arrow (and optional `Bottom bar` toggle).
- Moved `Permissions` (`SetupScreen`) into Settings → `More` dropdown.
- Removed unused link drawable XMLs (`ic_cup.xml`, `ic_github.xml`, `ic_bug.xml`, `ic_web.xml`) to save APK bytes.
- Trimmed `Links.java` to a minimal browser-opener + row builder used by `FontScreen`.

### 5. Home Screen Customization
- **Implemented:**
  - `Year/Day bar height` slider (`2–24 dp`, step `2 dp`, default `6 dp`, live update)
  - `Year/Day bar width` slider (`80–300 dp`, step `10 dp`, default `140 dp`, clamped to container width, live update)
  - Proportional corner radius in `Bar.java` so thick bars stay clean pills.
- **Suggested Future Home Customizations (Backlog):**
  - [ ] **Clock size slider** (`75%–175%`) independent of app font size
  - [ ] **Clock format toggle** (12h / 24h / seconds / bold vs light weight)
  - [ ] **Home alignment** (left / center / right for clock, date, progress bars, and pinned apps)
  - [ ] **Bar style** (solid rounded bar, segmented ticks, thin hairline, or percentage-only text)
  - [ ] **Separate Year vs Day bar styling** (individual colors/thickness or custom Dracula accent `#BD93F9`)
  - [ ] **Pinned home apps spacing & font size** (compact vs airy spacing, independent text scale)
  - [ ] **Custom date pattern** (e.g., `EEE, d MMM`, `YYYY-MM-DD`, ISO week number)
  - [ ] **Element vertical position / top margin** (push clock block lower for one-handed reach)
  - [ ] **Wallpaper dim/tint overlay** (0–100% opacity over system wallpaper on OLED Black / Dracula)
  - [ ] **Countdown / custom goal bar** (a 3rd optional progress bar to a user-picked date)

### 6. Recent Apps Deduplication
- When `Recent apps first` is enabled and the search bar is empty:
  - The up to 4 apps shown in the `Recent` header are excluded from the main alphabetical `All apps` list below it.
  - Searching still searches across **all** visible apps (including recent ones).
  - Empty state (`No apps found`) only shows when both `Recent` and `All apps` are empty.

### 7. Native Android AppWidget Panel (Left Page)
- **Swipe direction decision:**
  - `Pager` now manages 3 horizontal positions: `Widgets (-1)` ← `Home (0)` → `All Apps (+1)`.
  - Swiping **right** from Home reveals the **left** Widgets page (standard Android home screen left-hand panel), preserving the existing swipe-left gesture for the All Apps drawer.
  - Also accessible via Home's More (`...`) menu → `Widgets`.
  - *Note:* If the user prefers swapping left/right gestures, only the direction signs in `Pager.java` need to be inverted.
- **Zero-bloat architecture:**
  - Uses Android framework `AppWidgetHost` + `AppWidgetManager` only (no libraries, no extra permissions).
  - Lazy creation on first swipe to Widgets; `startListening()` only when `widgets` list is non-empty and Activity is started; `stopListening()` on `onStop()`.
  - Persisted in `Prefs.WIDGETS` as `id:heightDp` entries.
  - Full bind flow (`bindAppWidgetIdIfAllowed` → fallback `ACTION_APPWIDGET_BIND`) and configure flow (`startAppWidgetConfigureActivityForResult`) so **Google Tasks** (list picker), **WhatsApp** (chat/feed), and all third-party widgets work properly.
  - Supports **Add**, **Resize height (shorter/taller)**, **Move up/down**, **Reconfigure**, **Remove**, and scrollable `RemoteViews` size updates (`updateAppWidgetOptions`).
  - Added `<intent><action android:name="android.appwidget.action.APPWIDGET_UPDATE" /></intent>` in `<queries>` for Android 11+ provider discovery.

---

## Backlog / Follow-up Verification Items

- [ ] **On-device testing checklist:**
  - [ ] Verify Google Tasks scrollable list widget adds, configures list, scrolls vertically, and resizes cleanly.
  - [x] Verified WhatsApp & Vivo Stickers widgets render cleanly flush at top and `Edit layout` toggles to `Done` on V2307 (Android 15).
  - [ ] Verify widget bind permission dialog on Android 12–16 (non-system launcher).
  - [ ] Verify custom `.ttf` and `.otf` font install via Files app, app-wide rendering, and deletion.
  - [ ] Verify Home bar height/width sliders live update and survive rotation/restart.
  - [ ] Verify Recent apps do not repeat in All apps when `Recent apps first` is on, and still appear in search.
  - [ ] Verify Black & white icons toggle converts adaptive & legacy icons cleanly to grayscale with no stale color icons.
  - [ ] Verify double-tap-to-lock via Accessibility service (and Device Admin fallback on Android 13–16 sideloaded APKs).
  - [ ] Verify custom wallpaper picking, opacity slider, blur slider (Android 12+ hardware & older box blur), and removal.
  - [ ] Verify Dracula, OLED Black, and White theme contrast across Home, Widgets, Drawer, Settings, BottomSheets.
  - [ ] Verify RAM usage (`dumpsys meminfo com.minilauncher`) with 0 widgets vs 2 active widgets.
- [ ] **Optional future improvements:**
  - [ ] Swap left/right swipe mapping if preferred (toggle in Gestures).
  - [ ] Widget grid / side-by-side half-width layout for compact 2×1 widgets.
  - [ ] Re-verify Play Store build (`app/build-aab.sh`) after removing `PackScreen` / support links.
  - [ ] Add `S.java` font download/widget unit smoke test script.
  - [ ] Update `README.md`, screenshots in `docs/screenshots/`, and web docs if distributing publicly.
- **Build baseline vs final APK size (verified via `app/build.sh`):**
  - Baseline (`v1.0.5`): `70,996 bytes` (`69.3 KB` / `0.068 MB`)
  - Updated: `111,549 bytes` (`108.9 KB` / `0.106 MB`) as **Mini Launcher** (`com.minilauncher`, `app.mini`), including app limits + gate UI, countdown pill, 2-tab Settings, inline Home style editor, phone icon styles, Group/One app move, vertical icon dock, smart snapping guides, vector icon menus, and new 2×2 rounded-square adaptive icon.
  - Note: Installed and verified live on V2307 (Android 15, API 35): zero crashes, `Java Heap: 7,884 KB` (with full async icon preload active). Complete the remaining interactive feature checklist above.

