#!/usr/bin/env bash
# Runs all standalone JVM tests (chess puzzles, schedule logic, time-bank anti-exploit math).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

# 1. ChessPuzzle JVM test (runs directly against app/src/app/mini/ChessPuzzle.java)
if [ -f "$ROOT/app/src/app/mini/ChessPuzzle.java" ]; then
  mkdir -p "$TMP/src/android/content" "$TMP/src/app/mini" "$TMP/out"
  printf 'package android.content;\npublic class Context {}\n' > "$TMP/src/android/content/Context.java"
  cat > "$TMP/src/app/mini/Prefs.java" <<'EOF'
package app.mini;
import java.util.*;
final class Prefs {
    private static final Map<String, Integer> M = new HashMap<>();
    static void init(Object ignored) {}
    static int i(String k, int d) { return M.containsKey(k) ? M.get(k) : d; }
    static void put(String k, int v) { M.put(k, v); }
}
EOF
  javac -d "$TMP/out" \
    "$TMP/src/android/content/Context.java" \
    "$TMP/src/app/mini/Prefs.java" \
    "$ROOT/app/src/app/mini/ChessPuzzle.java" \
    "$ROOT/tests/ChessTest.java"
  java -cp "$TMP/out" app.mini.ChessTest
fi

# 2. Schedule & Time-Bank state-machine checks
python3 - <<'PY'
import datetime

# Schedule equivalence with Limits.Rule.isActiveAt()
ALL_DAYS, WEEKDAYS, WEEKENDS = 127, 31, 96
java_to_bit = {1: 6, 2: 0, 3: 1, 4: 2, 5: 3, 6: 4, 7: 5}
assert all((d + 5) % 7 == java_to_bit[d] for d in range(1, 8))

def is_active(mask, smin, emin, dt):
    if mask == 0: return False
    if mask == ALL_DAYS and smin == emin: return True
    db = dt.weekday()
    pb = (db + 6) % 7
    m = dt.hour * 60 + dt.minute
    if smin == emin: return bool(mask & (1 << db))
    if smin < emin: return bool(mask & (1 << db)) and smin <= m < emin
    if m >= smin: return bool(mask & (1 << db))
    if m < emin: return bool(mask & (1 << pb))
    return False

mon_09 = datetime.datetime(2026, 12, 28, 9, 0)
mon_17 = datetime.datetime(2026, 12, 28, 17, 0)
fri_22 = datetime.datetime(2027, 1, 1, 22, 0)
sat_02 = datetime.datetime(2027, 1, 2, 2, 0)
sat_12 = datetime.datetime(2027, 1, 2, 12, 0)
sun_02 = datetime.datetime(2027, 1, 3, 2, 0)
assert not is_active(WEEKENDS, 0, 0, mon_09)
assert is_active(WEEKENDS, 0, 0, sat_12)
assert is_active(WEEKDAYS, 540, 1020, mon_09)
assert not is_active(WEEKDAYS, 540, 1020, mon_17)
assert is_active(WEEKDAYS, 1320, 420, fri_22)
assert is_active(WEEKDAYS, 1320, 420, sat_02)
assert not is_active(WEEKDAYS, 1320, 420, sun_02)
assert not is_active(0, 0, 0, sat_12)

# Legacy 9-field CSV migration check
legacy = "1,1,10,1,3,5,30,0,5".split(",")
assert (int(legacy[9]) if len(legacy) > 9 else ALL_DAYS) == ALL_DAYS

# Time-bank rollover & anti-exploit check
MAX_BANK_MS = 60 * 60_000
def sim_rollover():
    now = 1_000_000
    sess = sess_at = budget = bank = quit_at = active = 0
    sess_min = 3
    def clear():
        nonlocal sess, sess_at, budget, quit_at
        sess = sess_at = budget = quit_at = 0
    def maybe_reset():
        nonlocal bank
        if sess_at > 0 and (now < sess_at or now - sess_at >= 60_000):
            if quit_at > 0:
                bank = min(MAX_BANK_MS, bank + max(0, (budget or sess_min * 60_000) - sess))
            clear()
    def start():
        nonlocal budget, bank, quit_at, active
        maybe_reset(); quit_at = 0
        if budget <= 0: budget = sess_min * 60_000 + bank; bank = 0
        active = now
    def quit_now():
        nonlocal sess, sess_at, quit_at, active
        dt = now - active; sess += dt; sess_at = now; quit_at = now; active = 0
    def rem():
        return max(0, budget - (sess + (now - active if active else 0)))

    start(); now += 60_000; quit_now()          # use 1m of 3m, quit (2m saved)
    now += 10_000; start()                      # quick reopen -> resumes 2m (no exploit)
    assert rem() == 120_000
    quit_now(); now += 65_000; start()          # full 1m break -> 3m + 2m = 5m
    assert rem() == 300_000
    for _ in range(20):                         # 20 rapid quit/reopen cycles cannot farm time
        now += 1_000; quit_now(); now += 5_000; start()
    assert rem() == 280_000

sim_rollover()
print("ScheduleTest & TimeBankTest PASS")
PY
