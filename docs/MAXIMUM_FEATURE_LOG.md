# Maximum Feature Branch — Engineering Log & Backlog

- **Branch:** `maximum-feature` (branched from `master` at `a6c7c5b`)
- **Base branch (`master`):** Kept untouched so it stays focused on core minimal launcher features and the smallest possible APK footprint (~109 KB).
- **Goal of this branch:** Add richer focus/screen-time features without altering or bloating `master`, while keeping a full written record of decisions, design, expected output, issues encountered, and remaining work.

---

## 1. What We Are Doing

Two connected enhancements to Mini Launcher's App Limits / Screen Time experience:

1. **Bonus time via a short chess puzzle ("Use it a little more")**
   - When a limited app's time ends (`Session expired`, `Cooldown`, or `Daily limit`), show a **"Use it a little more"** option.
   - Tapping it opens an interactive mini chess puzzle (Mate-in-2 or Mate-in-3 — 2 to 3 moves away from winning, White to move).
   - Wrong moves show red feedback and let the user retry as many times as needed; after 3 wrong attempts, a subtle **Hint** button appears to highlight which piece to move.
   - Solving the puzzle (checkmate) grants **+3 minutes** (`Limits.BONUS_MIN = 3`) of extra app time and opens the app.

2. **Quit anytime + bank unused time (Tappable floating countdown pill)**
   - While a timed app is running, the existing draggable floating countdown pill (`LockService`) can now be **tapped** (distinguished from dragging via system touch slop).
   - Tapping opens a compact floating action card with the remaining time, a **`Quit now • +MM:SS`** (or **`Quit now • MM:SS left`** for daily-only rules) button, and a **`Keep using`** button.
   - Quitting early exits the app to Home immediately and **saves the unused remaining time** (e.g., use 1:00 out of 3:00 → save **2:00**).
   - For session-limited apps, that saved **2:00** rolls over into the next fresh session after the break window (`max(cooldownMin, 1)` min), so the next session gets **`3:00 + 2:00 = 5:00`**.
   - The `Screen time` tab displays saved time right on the app's rule card (`• 02:00 saved`).

3. **Documentation & tracking on this branch**
   - Track what is being built, why, how, expected output, what went wrong, and a living backlog of done / pending / future items (`docs/MAXIMUM_FEATURE_LOG.md`, `docs/BACKLOG.md`, `docs/ARCHITECTURE.md`).

---

## 2. Why We Are Doing This

- **Keep `master` minimal:** The user explicitly requested preserving `master` for core features and tiny APK size. All additions live strictly on `maximum-feature`.
- **Replace mindless bypasses with deliberate friction:** Earning +3 extra minutes by winning a genuine mate-in-2/3 puzzle introduces a brief, engaging mental challenge instead of an effortless "Snooze" button.
- **Reward stopping early:** Without rollover banking, stopping voluntarily at 1:00 of a 3:00 session either resumed the same 2:00 briefly or discarded it after a break. Banking unused time encourages quitting as soon as you're done while making future allowances feel fair.
- **Zero third-party bloat:** Everything stays pure Java using Android framework APIs only — zero Gradle, zero libraries, zero PNG assets, zero bundled fonts, zero `INTERNET` permission.

---

## 3. How We Are Implementing It

### 3.1 Verified Chess Engine & Puzzles (`ChessPuzzle.java`)
- Compact pure-Java rules engine supporting:
  - FEN piece-placement parsing (`a8` = index 0 ... `h1` = index 63).
  - Full legal move generation for Pawn (single/double push, capture, auto-Queen promotion), Knight, Bishop, Rook, Queen, King.
  - Pin/check filtering (disallows leaving own king in check), check detection, and checkmate detection.
- **12 curated, offline-verified classic puzzles** (9 Mate-in-2, 3 Mate-in-3):
  1. Opera Game (Morphy) — M2: `1. Qb8+ Nxb8 2. Rd8#`
  2. Smothered Mate — M2: `1. Qg8+ Rxg8 2. Nf7#`
  3. Back-Rank Sacrifice — M2: `1. Qe8+ Rxe8 2. Rxe8#`
  4. Legal's Trap — M2: `1. Nf6+ gxf6 2. Bxf7#`
  5. Queen & Bishop Battery — M2: `1. Qxf7+ Rxf7 2. Re8#` (or `...Kh8 2. Qxf8#`)
  6. Quiet Threat (Damiano) — M2: `1. Qh6` (`...g5 2. Qxg5#` or any other `2. Qg7#`)
  7. Corner Mate — M2: `1. Qxf7+ Kh8 2. Qg8#`
  8. Double Rook Sacrifice — M2: `1. Rxd8+ Rxd8 2. Rxd8#`
  9. Rook Deflection — M2: `1. Qxb8+ Rd8 2. Qxd8#`
  10. Lolli's Sacrifice — M3: `1. Qxh7+ Kxh7 2. Rh3+ Kg8 3. Rh8#`
  11. Philidor's Legacy — M3: `1. Nh6+ Kh8 2. Qg8+ Rxg8 3. Nf7#`
  12. Double Sacrifice — M3: `1. Rxd8+ Rxd8 2. Qe8+ Rxe8 3. Rxe8#`
- Persists `chess_idx` in `Prefs` and advances only when a puzzle is solved, so users cycle cleanly through all 12 without repeating back-to-back.
- Accepts **any** legal White move delivering immediate checkmate (handles alternate mates like Damiano's `Qg7#` / `Qxg5#` after `1...g5`).

### 3.2 Vector Chessboard (`ChessBoardView.java`)
- Custom `View` rendering an 8×8 rounded board directly on `Canvas`:
  - **Vector piece silhouettes** (`Path` geometry on a `0..100` unit grid per square) instead of Unicode glyphs (`♔♕...`), because custom `.ttf`/`.otf` fonts installed via `FontScreen` often lack chess glyphs and would show missing boxes.
  - Theme-tuned muted mid-tone squares for **OLED Black**, **White**, and **Dracula** so both light and dark pieces retain strong contrast.
  - Visual cues: selected square (green), legal empty targets (dots), legal captures (rings), last move (amber), check (red), wrong move (red), hint origin square (gold outline), faint rank/file coordinates.

### 3.3 Time Bank & Bonus Time (`Limits.java`)
New per-package `SharedPreferences` keys (all cleared on rule removal and at midnight rollover):

| Key | Purpose |
| --- | --- |
| `lim_sb:<pkg>` | Active session budget in ms (`sessionMin * 60_000 + bank`, or `BONUS_MIN * 60_000` for bonus sessions) |
| `lim_bk:<pkg>` | Banked rollover time in ms ready to be added to the next fresh session (capped at `MAX_BANK_MS = 60 min`) |
| `lim_qa:<pkg>` | Timestamp of explicit **Quit now**; non-zero tells `maybeResetSession()` to bank unused time after the break |
| `lim_de:<pkg>` | Daily extra ms earned from solved chess puzzles today, added onto `dailyMin * 60_000` via `effectiveDailyMs()` |
| `chess_idx` | Index of the next puzzle in `ChessPuzzle.ALL` |

Key methods:
- `effectiveDailyMs(c, r)`: `dailyMin * 60_000 + lim_de`.
- `remainingMs(c, pkg)`: shared single source of truth returning `min(dailyLeft, sessionOrBonusLeft)`.
- `quitAndBank(c, pkg)`: flushes active time, marks `P_QUIT_AT` & `P_SESS_AT` (for session rules), clears unlock, and returns preserved remaining time.
- `maybeResetSession(c, r, now)`: when the break window (`max(cooldownMin, 1)` min) has passed, folds leftover time into `P_BANK` **only** if `P_QUIT_AT > 0` (explicit quit early).
- `grantBonus(c, pkg, minutes)`: clears cooldown & old session, tops up `P_DAILY_EXT` if needed so the user always gets the full 3 minutes even after hitting the daily cap, and sets `P_SESS_BUDGET = 3 min` without wiping any existing `P_BANK`.
- `savedBankMs(c, pkg)`: computes saved time immediately (bank + pending quit-early remainder, capped by `dailyLeft` when daily cap is set).

**Anti-exploit design:**
- Quitting at `2:59` left and reopening 2 seconds later resumes `2:59` instead of minting `3:00 + 2:59 = 5:59`.
- Unused time only merges with a fresh `sessionMin` after a real break (`max(cooldownMin, 1)` min).
- Total banked rollover is capped at `60 min` (`MAX_BANK_MS`).
- Daily limits are still respected for rollover banking (a user cannot bypass `dailyMin` by banking session time; only solving a chess puzzle adds extra daily allowance via `P_DAILY_EXT`).

### 3.4 Gate Overlay & Floating Pill (`GateActivity.java`, `LockService.java`, `LimitsScreen.java`)
- **`GateActivity.java`:**
  - Adds `addBonusOffer(box)` ("Use it a little more" + "Win a short chess puzzle for +3 min") to `showDaily()`, `showCooldown()`, and `showSessionExpired()`.
  - Adds `showChess()` view using a `ScrollView` + dynamic board sizing + `Retry` + progressive `Hint` (shown after 3 wrong moves).
  - Handles `onPause()` / `onResume()` safely so delayed Black replies, wrong-move resets, and bonus-grant transitions never get stuck or dropped.
  - Uses `Limits.effectiveDailyMs()` in `showDaily()` tick and footer caption so bonus time displays accurately.
- **`LockService.java`:**
  - Distinguishes **tap** vs **drag** on the floating pill using `ViewConfiguration.getScaledTouchSlop()`.
  - Tapping opens a compact `TYPE_ACCESSIBILITY_OVERLAY` action card (`hudMenu`) with `FLAG_WATCH_OUTSIDE_TOUCH`, anchored near the pill and clamped inside the screen.
  - Shows live remaining time, **`Quit now • +MM:SS`** (session rules) or **`Quit now • MM:SS left`** (daily-only rules), and **`Keep using`**.
  - Clicking **Quit now** cancels timers, calls `Limits.quitAndBank()`, exits via `goHome()` (with `ACTION_HOME` fallback), and displays a 2.6 s confirmation pill toast (`"Saved 02:00 • adds after 1m break"` or `"Quit • 02:00 left today"`).
  - Updates `expire()`, `schedule()`, and `showHudIfTimed()` to use `Limits.effectiveDailyMs()` and `Limits.sessionBudgetMs()` so bonus sessions always display the pill and expire cleanly.
- **`LimitsScreen.java`:**
  - Shows `• MM:SS saved` on the rule card summary whenever `Limits.savedBankMs(a, r.pkg) >= 1000L`.

---

## 4. Expected Output

| Scenario | Expected Behavior |
| --- | --- |
| Session (3 min) expires, no cooldown | Gate shows `Session limit (3 min) reached.` with `Go home`, `Open again`, and **`Use it a little more`** (`Win a short chess puzzle for +3 min`). |
| Session (3 min) expires, with cooldown (e.g., 5 min) | Gate shows cooldown timer + **`Use it a little more`**. |
| Daily limit reached | Gate shows reset countdown to midnight + **`Use it a little more`**. |
| User taps **Use it a little more** | Opens interactive chessboard (`Mate in 2 • +3 min` or `Mate in 3 • +3 min`). Only legal White moves can be played. |
| User plays a wrong move | Square flashes red, `"Not the winning move — try again."` shows for 700 ms, then board reverts cleanly. After 3 failed moves, **Hint** button appears and outlines the piece to move. |
| User delivers checkmate | Green highlight, `"Checkmate! +3:00 unlocked"` shows for 900 ms, `chess_idx` advances, bonus `+3:00` is granted, app opens with floating pill at `03:00`. |
| User taps running timer pill (`02:00` left of `03:00`) | Compact card opens beside pill: `02:00 left`, **`Quit now • +02:00`**, `Keep using`. |
| User drags timer pill | Moves freely across screen and persists position (does **not** open menu). |
| User taps **Quit now** at `02:00` left | App closes to Home immediately, toast says `"Saved 02:00 • adds after 1m break"` (or cooldown min), `Screen time` rule card shows `• 02:00 saved`. |
| User reopens immediately (< break window) | Resumes remaining `02:00` (no exploit inflation). |
| User reopens after break window (>= `max(cooldownMin, 1)` min) | Fresh `03:00` + saved `02:00` = **`05:00`** timer pill! |
| Daily-only rule (`session=0, daily=3m`), quit at `02:00` left | App closes, toast says `"Quit • 02:00 left today"`, next open continues with `02:00` left today. |
| Hard-blocked app (`GATE_HARD`) | No bonus button shown; app stays blocked as before. |

---

## 5. What Went Wrong / Issues Found & Resolutions

| # | Issue | Cause | Resolution |
| --- | --- | --- | --- |
| 1 | `tools/` directory missing from repo | `.gitignore` ignores `tools/`, so `GenStrings.java`, `DexStrip.java`, and `DexMark.java` referenced by `app/build.sh` are not committed in Git. | Did **not** alter `.gitignore` or commit unrequested build scripts into the repo; built temporary equivalent `GenStrings` / `DexStrip` / `DexMark` helpers in scratch to verify full `aapt2 + javac + R8 + zipalign + apksigner` compilation and measure real APK size. Recorded below in remaining items. |
| 2 | Naive minimax verifier script stalled/returned few M3 puzzles | Broad search without check-first ordering explored large branches; also first draft of Philidor M3 (`5r1k/6pp/8/3Q2N1/8/8/5PPP/6K1`) had an unintended `Qd5-a8+` M2 shortcut. | Wrote a standalone fast check-first verifier (`verify_final.py` & `verify_more_m3.py`) that rejects any position with shorter mates and enforces a **unique** key move. Curated 12 mathematically proven puzzles (9 M2 + 3 M3). |
| 3 | Early-quit rollover spam exploit caught during design | If quitting at `02:59` immediately merged into `3:00 + 2:59 = 5:59`, users could tap Quit/reopen repeatedly for infinite time. | Used `P_QUIT_AT` deferred merge in `maybeResetSession()` + `MAX_BANK_MS = 60 min` cap + daily-cap clamping. Reopening before the break resumes the remaining time; waiting past the break awards `sessionMin + saved`. |
| 4 | Saved-time double-display edge case caught during review | Reopening during the break window while `P_QUIT_AT` remained set would have showed saved time while actively playing it. | `startActive()` clears `P_QUIT_AT` when resuming, and `savedBankMs()` clamps against remaining `dailyLeft`. |
| 5 | Custom fonts breaking Unicode chess pieces | `FontScreen` lets users install arbitrary `.ttf`/`.otf` fonts that often omit chess glyphs (`♔♕...`). | Replaced font glyphs with custom geometric `Path` silhouettes in `ChessBoardView.java` (+0 font/image assets, crisp at every DPI). |
| 6 | Minor status-text reset in `GateActivity.onResume()` | Returning to the app after pausing during a wrong-move flash on move 2/3 would have reset status text to `"White to move"` instead of `"1 move left to win!"`. | Updated `onResume()` to check `chessSession.movesLeft` just like the delayed handler does. |
| 7 | Scratch `GenStrings.java` initial omission of `lock_service_desc` and `values/usage.xml` | First test run of our temporary replacement script stripped `lock_service_desc` (referenced in `res/xml/lock_service.xml`) and skipped `values/usage.xml`. | Updated the scratch helper to preserve XML-referenced strings (`app_name`, `lock_service_desc`) and scan all `values/*.xml` files. Subsequent build succeeded cleanly on both `master` and `maximum-feature`. |

---

## 6. Backlog

### Done
- [x] Create `maximum-feature` branch from `master` without modifying `master`.
- [x] Design and mathematically verify 12 unique Mate-in-2 / Mate-in-3 chess puzzles (no mate-in-1 shortcuts, all legal defenses covered).
- [x] Implement pure-Java chess rules engine + session stepper (`ChessPuzzle.java`).
- [x] Implement theme-aware vector chessboard with tap-to-move, legal indicators, check/error/hint highlights, and coordinates (`ChessBoardView.java`).
- [x] Implement time banking (`P_BANK`, `P_QUIT_AT`, `P_SESS_BUDGET`) and chess bonus time (`P_DAILY_EXT`, `grantBonus`) with anti-exploit guards (`Limits.java`).
- [x] Wire **"Use it a little more"** offer and interactive chess screen into `GateActivity.java` (with retry, progressive hint after 3 fails, and lifecycle handling).
- [x] Wire tappable floating countdown pill (`hudMenu` with live **`Quit now • +MM:SS`** / **`Keep using`** and confirmation toast) into `LockService.java`.
- [x] Display saved bank balance (`• MM:SS saved`) on `LimitsScreen.java` rule cards.
- [x] Add strings to `app/res/values/strings.xml`.
- [x] Update documentation (`docs/MAXIMUM_FEATURE_LOG.md`, `docs/BACKLOG.md`, `docs/ARCHITECTURE.md`).
- [x] Run full JVM test harness for `ChessPuzzle` & compile/build APK via Android SDK (`aapt2 + javac + R8 + zipalign + apksigner`).
- [x] Commit `maximum-feature` branch (push status reported in final summary / remote check).

### What Still Has To Be Done (Next Steps & On-Device QA)
- [ ] **On-device verification** (install `app/build/mini-launcher.apk` on Android phone/emulator):
  - [ ] Verify session expiration (`3 min`) shows **"Use it a little more"** and opens chessboard cleanly without clipping on small screens and notches.
  - [ ] Verify cooldown and daily-limit screens both launch chess puzzle and grant full `+3:00` on checkmate.
  - [ ] Verify white/black piece readability and square contrast across all 3 themes (**OLED Black**, **White**, **Dracula**) and with custom fonts enabled.
  - [ ] Verify wrong moves flash red, revert cleanly, and unlock the **Hint** button after 3 failed attempts.
  - [ ] Verify tapping the floating countdown pill opens the action card while dragging still moves & saves pill position smoothly.
  - [ ] Verify tapping outside the floating action card dismisses it without closing the underlying app.
  - [ ] Verify **`Quit now`** at `1:00` used / `2:00` left exits to Home, shows toast, shows `• 02:00 saved` in `Screen time`, resumes `02:00` if reopened immediately, and grants **`05:00`** after the break window.
  - [ ] Verify daily-only limit (`session=0, daily=3m`) quits cleanly and preserves `02:00 left today` without double-counting.
  - [ ] Verify RAM usage and APK byte size against `master` baseline (`111,549` bytes).
- [ ] **Optional future enhancements (backlog ideas):**
  - [ ] Configurable chess bonus duration slider (1–15 min) per app rule in `LimitsScreen` (currently fixed at `Limits.BONUS_MIN = 3`).
  - [ ] Configurable chess difficulty filter (`Mate in 2 only` vs `Mate in 2 & 3` vs `Mate in 3 only`).
  - [ ] Option to make **Quit now** bank immediately vs after break (with an optional daily cap on banking).
  - [ ] Persist `P_BANK` across midnight (optional toggle if users want multi-day saved time rollover).
  - [ ] Daily limit on how many chess-bonus unlocks are allowed per app (e.g., max 2–3 per day).
  - [ ] Expand puzzle pack to 30–50 verified puzzles (or support optional pawn-promotion dialog if under-promotion puzzles are added).
  - [ ] Add `tools/` build helpers (or remove `.gitignore` entry for `tools/`) in a separate PR if standalone cloning/building via `app/build.sh` is desired.

---

## 7. Build & Verification Results

### 7.1 Automated Chess Puzzle Test (`ChessTest.java`)
- Executed directly against `app/src/app/mini/ChessPuzzle.java` on JVM (with minimal `Prefs` / `Context` stubs):
  - **12 / 12 puzzles PASSED** (9 Mate-in-2, 3 Mate-in-3).
  - Verified legality, no pawn on rank 1/8, no initial check on Black, alternate legal move → `RES_WRONG` + exact `revertWrong()`, illegal move → `RES_ILLEGAL`, `revealHint()` origin square, full forced winning line → `RES_CHECKMATE`, branching lines (`Queen & Bishop Battery` `Kh8` branch and `Quiet Threat` `g6g5` + `Re8` wildcard branch), and `reset()`.

### 7.2 Time-Bank State Machine Simulation
- Verified 6 end-to-end scenarios against the exact `Limits.java` math:
  1. `3m` session → use `1m` → quit (`2m` saved) → quick reopen (`2m` resumed, no exploit) → full break → **`5m`** budget.
  2. `3m` session + `5m` cooldown expired → chess bonus → **`3:00`**.
  3. Daily-only `3m` expired → chess bonus `3m` → quit at `1m` → **`2m` left today**.
  4. `3m` session + `5m` daily cap → quit at `1m` → `2m` saved → after break `min(5m, 4m) = 4m` (daily cap respected).
  5. Daily cap reached mid-banked session → chess bonus tops up exact **`3m`**.
  6. 20 rapid quit/reopen cycles (1s used per cycle) → cannot farm time (`2:40` left).

### 7.3 Apples-to-Apples Release APK Build (`aapt2 + javac + R8 + zipalign + apksigner`)
Built both branches with identical scratch `GenStrings` helper (without `DexStrip`/`DexMark`/`zopfli`, which live in gitignored `tools/`), targeting API 36 with `minSdk=21`:

| Branch | Signed APK Size | Raw `classes.dex` Size | `apksigner verify --min-sdk-version 21` |
| --- | --- | --- | --- |
| `master` (`a6c7c5b`) | `120,117` bytes | `209,952` bytes | Passed |
| `maximum-feature` | `132,405` bytes | `229,156` bytes | Passed |
| **Delta** | **`+12,288` bytes (`+12.0 KB`)** | **`+19,204` bytes** | — |

Note: Official `master` builds using the author's local `tools/` (`DexStrip` + `DexMark` + optional `zopfli`) are ~`111.5 KB`, so `maximum-feature` is expected to land around **~`124 KB` (`0.12 MB`)** with the full `tools/` pipeline — still dramatically smaller than typical launchers.
