# Maximum Feature Branch — Engineering Log & Backlog

- **Branch:** `maximum-feature` (branched from `master` at `a6c7c5b`)
- **Base branch (`master`):** Kept untouched so it stays focused on core minimal launcher features and the smallest possible APK footprint (~109 KB).
- **Goal of this branch:** Add richer focus/screen-time features without altering or bloating `master`, while keeping a full written record of decisions, design, expected output, issues encountered, and remaining work.

---

## 1. What We Are Doing

Two connected enhancements to Mini Launcher's App Limits / Screen Time experience:

1. **Bonus time via a short chess puzzle ("Use it a little more")**
   - When a limited app's time ends (`Session expired`, `Cooldown`, or `Daily limit`), show a **"Use it a little more"** option.
   - Tapping it opens an interactive mini chess puzzle (Mate-in-1 or forcing Mate-in-2 — approachable 1- to 2-move checkmates, White to move).
   - Wrong moves show red feedback and let the user retry as many times as needed; after 2 wrong attempts, a subtle **Hint** button appears to highlight which piece to move.
   - Solving the puzzle (checkmate) grants **+3 minutes** (`Limits.BONUS_MIN = 3`) of extra app time and opens the app.

2. **Quit anytime + bank unused time (Tappable floating countdown pill)**
   - While a timed app is running, the existing draggable floating countdown pill (`LockService`) can now be **tapped** (distinguished from dragging via system touch slop).
   - Tapping opens a compact floating action card with the remaining time, a **`Quit now • +MM:SS`** (or **`Quit now • MM:SS left`** for daily-only rules) button, and a **`Keep using`** button.
   - Quitting early exits the app to Home immediately and **saves the unused remaining time** (e.g., use 1:00 out of 3:00 → save **2:00**).
   - For session-limited apps, that saved **2:00** rolls over into the next fresh session after the break window (`max(cooldownMin, 1)` min), so the next session gets **`3:00 + 2:00 = 5:00`**.
   - The `Screen time` tab displays saved time right on the app's rule card (`• 02:00 saved`).

4. **Protect limits (Strict mode — disable/edit friction)**
   - Toggle in `Settings → Screen time` (`Protect limits`, off by default) with 3 unlock challenge choices: **`Wait 15s`** (default), **`Chess`**, and **`Math`**.
   - **Adding stays instant** (new app limit, new group, re-enabling a paused rule/group, turning protection ON).
   - **Weakening/disabling requires the challenge** (turning protection OFF, switching challenge type while ON, toggling a rule/group OFF, deleting a rule/group, or opening an existing rule/group to edit — from both `Screen time` and long-press app menu).

5. **App Groups (shared combined limits)**
   - Create named groups of apps (e.g., `"Social"` = Instagram + TikTok + YouTube) via the **`+ New group`** button and a searchable multi-app picker.
   - All apps in a group share **one combined rule, daily usage total, session timer, cooldown, rollover time bank, chess bonus extension, and schedule**.

6. **Day & Time-of-Day Schedules (for both individual apps and groups)**
   - Pick **`Every day`**, **`Weekdays`**, **`Weekends`**, or toggle individual **`M T W T F S S`** days.
   - Optionally set a **`From` / `To`** time window via Android's native `TimePickerDialog` (or **`All day`**).
   - Supports both **same-day windows** (e.g., `09:00–17:00`) and **overnight windows** (e.g., `22:00–07:00` — e.g. Weekdays `22:00–07:00` blocks Fri night through Sat morning, not Sun morning).
   - Outside the scheduled window, the app opens freely; `LockService` automatically schedules a kick at `nextScheduledInMs()` so apps opened before the window begins are closed the moment the window starts.

7. **Documentation & tracking on this branch**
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
- **30 curated, offline-verified easy-to-friendly puzzles** (**19 Mate-in-1 + 11 forcing Mate-in-2**, zero obscure quiet moves, zero Mate-in-3s, interleaved so easy 1-move wins alternate with clean 2-move checkmates):
  - **Mate-in-1 (19):** Scholar's Mate, Back-Rank Rook, Arabian Mate, Ladder Mate, Smothered Knight, Bishop-Supported Kiss, Queen + Knight Strike, Bishop + Rook Lift, Queenside Battery, Diagonal Ambush, Pawn-Guarded Finish, Corridor Rook, Corner Rook, Knight & Rook Pin, Queenside Strike, Corridor Queen, King & Queen Edge, Knight & Queen Mate, Damiano Kiss.
  - **Forcing Mate-in-2 (11):** Opera Game, Smothered Mate, Back-Rank Sacrifice, Queen & Bishop Battery, Legal's Trap, Corner Mate, Pawn Promotion (`e7e8` auto-Queen), Double Rook Sacrifice, Rook Deflection, Deflecting the Guard, Pinned Back Rank.
- Every Mate-in-2 starts with a **check** and has no mate-in-1 shortcut. Every single position is legal (both kings present, Black not already in check, no pawns on rank 1 or 8, unique key move).
- Persists `chess_idx` in `Prefs` and advances only when a puzzle is solved, so users cycle cleanly through all 30 without repeating back-to-back.
- Accepts **any** legal White move delivering immediate checkmate.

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
  - Adds `showChess()` view using a `ScrollView` + dynamic board sizing + `Retry` + progressive `Hint` (shown after 2 wrong moves).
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

### 3.5 Strict Mode, App Groups & Schedules (`Limits.java`, `StrictGuard.java`, `LimitsScreen.java`)
- **Rule serialization (backwards compatible):** Extended from 9 to 12 comma-separated fields (`...,daysMask,startMin,endMin`). Existing 9-field rules parse seamlessly as `ALL_DAYS (127), 0, 0` (Every day, All day).
- **Group storage:** `lim_groups` (StringSet of IDs) + `lim_grp:<id>` (`name\n<pkgs;csv>\n<rule.pack()>`). All runtime limit keys reuse a shared `subjectKey` (`pkg` for individual apps, `"grp:" + id` for groups) so cooldowns, sessions, banks, and chess bonuses work identically for both.
- **Strict mode keys:** `lim_strict_on` (boolean, default `false`), `lim_strict_mode` (`0=Wait 15s`, `1=Chess`, `2=Math`). `StrictGuard.guard(a, action)` shows a cancellable `BottomSheet` challenge and executes `action` only after passing. Guarding inside `LimitsScreen.editSheet()` protects both `Settings → Screen time` and long-press app menu → `Limit`.
- **Scheduled hard blocks:** New `Limits.REASON_SCHEDULE = 5` displays `"Blocked during scheduled time (<summary>)."` with a live countdown to `activeEndInMs()` in `GateActivity`.
- **APK note:** Uses Android's native `TimePickerDialog` and reuses `ChessBoardView` + `BottomSheet` + `Toggle` to keep APK overhead minimal.

---

## 4. Expected Output

| Scenario | Expected Behavior |
| --- | --- |
| Session (3 min) expires, no cooldown | Gate shows `Session limit (3 min) reached.` with `Go home`, `Open again`, and **`Use it a little more`** (`Win a short chess puzzle for +3 min`). |
| Session (3 min) expires, with cooldown (e.g., 5 min) | Gate shows cooldown timer + **`Use it a little more`**. |
| Daily limit reached | Gate shows reset countdown to midnight + **`Use it a little more`**. |
| User taps **Use it a little more** | Opens interactive chessboard (`Mate in 1 • +3 min` or `Mate in 2 • +3 min`). Only legal White moves can be played. |
| User plays a wrong move | Square flashes red, `"Not the winning move — try again."` shows for 700 ms, then board reverts cleanly. After 2 failed moves, **Hint** button appears and outlines the piece to move. |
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
| 8 | Original 12 puzzles felt too hard (included quiet move `Qh6` and 3 Mate-in-3s) | User requested easier puzzles and more variety (~30 games). | Replaced with **30 distinct verified puzzles** (**19 Mate-in-1 + 11 forcing Mate-in-2**, zero quiet moves, zero Mate-in-3s) and lowered the **Hint** threshold from `3` → `2` wrong attempts. Also fixed 4 visual polish details caught via rendered previews (filled King cross polygon, square-aware legal-dot contrast, inward coordinate margin, theme-aware red/green status text). |
| 9 | Duplicate `openGroupSheet` / `openGroupSheetState` method drafted in `LimitsScreen.java` | Initial draft duplicated the group editor setup block. | Consolidated `openGroupSheet()` to delegate directly into `openGroupSheetState(..., showEmptyWarn, ...)`, removing ~85 duplicate lines. |
| 10 | `BottomSheet` clipped under status bar/cutout when keyboard opened + clipped hard-to-drag `SeekBar` sliders (found in live `V2307` screenshot) | `BottomSheet.ins()` omitted top inset (`Ins.t`), `LimitsScreen` used a fixed `0.62 * height` `ScrollView` ignoring keyboard height `Ins.b`, `Panel.onInterceptTouchEvent` hijacked downward drags inside `ScrollView`, and `SeekBar` had `padding=0` cutting off half the thumb circle. | Kept `scrim` full-screen while applying `Ins.l/t/r/b` margins to `panel`, added `BottomSheet.scrollView()` + exact `Panel.onMeasure()` clamping (so header & `Cancel/OK` stay 100% visible above the keyboard), guarded drag-to-dismiss with `canScrollUpUnder()`, added `IME_ACTION_DONE` hide-keyboard handling on group name input, and replaced all 5 `SeekBar` sliders in `LimitsScreen` with crisp `− / value / +` steppers + 1-tap preset chips. |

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
- [x] Design and mathematically verify **30 easy-to-friendly puzzles** (19 Mate-in-1 + 11 forcing Mate-in-2, zero quiet moves, zero Mate-in-3s, all unique key moves).
- [x] Lower progressive **Hint** unlock threshold from `3` → `2` failed attempts.
- [x] Fix 4 visual polish items spotted in rendered previews (filled King cross on light squares, square-aware legal-dot contrast, inward edge coordinates, White-theme red/green status text).
- [x] Re-verify full 30-puzzle JVM test suite (`30 / 30` pass) and full release APK build (`132,405` bytes signed, `+0` bytes APK delta from 12-puzzle build), then remove temporary scratch files.
- [x] Implement **`Protect limits` (Strict mode)** toggle + `StrictGuard` challenge sheet (`Wait 15s`, `Chess`, `Math`); instant ON/add, guarded OFF/edit/delete/downgrade.
- [x] Implement **App groups** (`Limits.Group`, searchable multi-app picker, shared daily usage, shared session/bank/cooldown/chess bonus, group subtitle in `GateActivity` & timer pill).
- [x] Implement **Day & Time-of-Day Schedules** (`Every day`, `Weekdays`, `Weekends`, custom `M–S`, `From`/`To` `TimePickerDialog`, `All day`, overnight window handling, `REASON_SCHEDULE`, `nextScheduledInMs()` auto-kick).
- [x] Verify schedule/overnight/legacy CSV math + full release APK build (`144,693` bytes signed, `+24.0 KB` total vs `master`) + clean scratch files.
- [ ] Commit & push latest local revision — **held locally until user explicitly asks to push**.

### What Still Has To Be Done (Next Steps & On-Device QA)
- [ ] **On-device verification** (install `app/build/mini-launcher.apk` on Android phone/emulator):
  - [ ] Verify session expiration (`3 min`) shows **"Use it a little more"** and opens chessboard cleanly without clipping on small screens and notches.
  - [ ] Verify cooldown and daily-limit screens both launch chess puzzle and grant full `+3:00` on checkmate.
  - [ ] Verify white/black piece readability and square contrast across all 3 themes (**OLED Black**, **White**, **Dracula**) and with custom fonts enabled.
  - [ ] Verify wrong moves flash red, revert cleanly, and unlock the **Hint** button after 2 failed attempts.
  - [ ] Verify tapping the floating countdown pill opens the action card while dragging still moves & saves pill position smoothly.
  - [ ] Verify tapping outside the floating action card dismisses it without closing the underlying app.
  - [ ] Verify **`Quit now`** at `1:00` used / `2:00` left exits to Home, shows toast, shows `• 02:00 saved` in `Screen time`, resumes `02:00` if reopened immediately, and grants **`05:00`** after the break window.
  - [ ] Verify daily-only limit (`session=0, daily=3m`) quits cleanly and preserves `02:00 left today` without double-counting.
  - [ ] Verify **`Protect limits`** toggle turns ON instantly, allows adding new limits/groups instantly, and requires `Wait 15s` / `Chess` / `Math` to pause, delete, edit, downgrade challenge, or turn protection OFF (from both `Screen time` and app long-press menu).
  - [ ] Verify **App groups** combine daily usage across member apps, share session countdown/bank/chess bonus, show `"<Group> group"` on `GateActivity`, and allow renaming / editing apps / deleting.
  - [ ] Verify **Schedules**: `Weekends` only allows opening on weekdays and blocks on Sat–Sun; `09:00–17:00` blocks during window only; overnight `22:00–07:00` (Weekdays) blocks Fri 22:00 → Sat 07:00 and not Sun morning; staying in an app as the scheduled start arrives automatically closes it.
  - [ ] Verify existing saved 9-field app limits migrate cleanly with `Every day, All day`.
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

### 7.1 Automated Chess Puzzle Test (`ChessTest30.java`)
- Executed directly against `app/src/app/mini/ChessPuzzle.java` on JVM (with minimal `Prefs` / `Context` stubs):
  - **30 / 30 puzzles PASSED** (**19 Mate-in-1 + 11 forcing Mate-in-2**).
  - Verified unique FENs and names (no duplicates), legality, no pawn on rank 1/8, no initial check on Black, zero extra mate-in-1 moves, every M2 starts with a forcing check, alternate legal move → `RES_WRONG` + exact `revertWrong()`, illegal move → `RES_ILLEGAL`, `revealHint()` origin square, full forced line → `RES_CHECKMATE`, `Queen & Bishop Battery` `Kh8` alternate branch, `Pawn Promotion` (`e7e8` auto-Queen), and `reset()`.

### 7.2 Time-Bank State Machine Simulation
- Verified 6 end-to-end scenarios against the exact `Limits.java` math:
  1. `3m` session → use `1m` → quit (`2m` saved) → quick reopen (`2m` resumed, no exploit) → full break → **`5m`** budget.
  2. `3m` session + `5m` cooldown expired → chess bonus → **`3:00`**.
  3. Daily-only `3m` expired → chess bonus `3m` → quit at `1m` → **`2m` left today**.
  4. `3m` session + `5m` daily cap → quit at `1m` → `2m` saved → after break `min(5m, 4m) = 4m` (daily cap respected).
  5. Daily cap reached mid-banked session → chess bonus tops up exact **`3m`**.
  6. 20 rapid quit/reopen cycles (1s used per cycle) → cannot farm time (`2:40` left).

### 7.3 Schedule & Overnight Window Verification
- Verified Python equivalence of `(Calendar.DAY_OF_WEEK + 5) % 7` day-bit mapping, `Weekends` only (`Sat–Sun`), `Weekdays 09:00–17:00`, overnight `Weekdays 22:00–07:00` (`Fri 22:00` & `Sat 02:00` active; `Sun 02:00` & `Mon 02:00` inactive), `daysMask = 0` inactive, and legacy 9-field CSV defaulting to `(127, 0, 0)`.

### 7.4 Apples-to-Apples Release APK Build (`aapt2 + javac + R8 + zipalign + apksigner`)
Built with identical scratch `GenStrings` helper (without `DexStrip`/`DexMark`/`zopfli`, which live in gitignored `tools/`), targeting API 36 with `minSdk=21`:

| Branch / Revision | Signed APK Size | Raw `classes.dex` Size | `apksigner verify --min-sdk-version 21` |
| --- | --- | --- | --- |
| `master` (`a6c7c5b`) | `120,117` bytes | `209,952` bytes | Passed |
| `maximum-feature` (`2de937d`, 12 puzzles) | `132,405` bytes | `229,156` bytes | Passed |
| `maximum-feature` (local, 30 easy puzzles + polish) | `132,405` bytes | `231,020` bytes | Passed |
| `maximum-feature` (local, + strict mode + groups + schedules) | `144,693` bytes | `255,976` bytes | Passed |
| `maximum-feature` (local, + BottomSheet IME fix + steppers + session/group unlock fix + cleanups) | **`148,789` bytes** | **`258,272` bytes** | Passed |
| **Total delta vs `master`** | **`+28,672` bytes (`+28.0 KB`)** | **`+48,320` bytes** | — |

### 7.5 Post-Device Fixes & Cleanups (Vivo `V2307`)
- **Mid-session re-blocking fixed** (`Limits.java`, `LockService.java`): added `Limits.hasRunningSession()` so minimizing and reopening an app via Home or Recents while a session or `+3m` bonus timer runs no longer re-shows the gate (expiry, `Quit now`, or exceeding the break window still re-blocks). Replaced single `unlockOncePkg` with `unlockedOnce` set and added `Limits.groupContainsPkg()` so group and individual unlocks never wipe each other.
- **Group blocking confirmed working** on live device (`Mini Launcher Max`, `com.minilauncher.debug`). Removed temporary `MiniLauncher` `Log.i` diagnostics from `Limits.java`.
- **White top bar on text input & clipped sheet controls fixed** (`styles.xml`, `MainActivity.java`, `BottomSheet.java`, `LimitsScreen.java`): added explicit dark bar theme defaults, `MainActivity.syncBars()` (keeps the transparent themed status bar shown while the IME is open on API 30+, avoiding OEM `#F1F1F1` cutout shields when hidden), `BottomSheet` inset-aware `Panel.onMeasure()` + `scrollView()`, `pickAppsSheet` migrated to `.scrollView(sv)`, and replaced all 5 `SeekBar` sliders with `− / value / +` steppers + 1-tap preset chips.
- **Standalone tests:** `bash tests/run-tests.sh` passed (`ChessTest PASS: 30 puzzles (19 M1, 11 M2, 0 M3)` and `ScheduleTest & TimeBankTest PASS`).
- **Installed side-by-side on `V2307`:** `app/build/mini-launcher-max.apk` (`148,789` bytes) verified cleanly via `adb install -r`.

Note: Official `master` builds using the author's local `tools/` (`DexStrip` + `DexMark` + optional `zopfli`) are ~`111.5 KB`, so `maximum-feature` is expected to land around **~`124 KB` (`0.12 MB`)** with the full `tools/` pipeline — still dramatically smaller than typical launchers.
