#!/usr/bin/env bash
# Core branch sanity tests (no Android SDK required; runs in CI test job before build).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"

# 1) VERSION file check
VERSION_NAME="$(sed -n 's/^VERSION_NAME=//p' "$ROOT/VERSION")"
VERSION_CODE="$(sed -n 's/^VERSION_CODE=//p' "$ROOT/VERSION")"
[ -n "$VERSION_NAME" ] && [ -n "$VERSION_CODE" ] || { echo "Missing VERSION fields" >&2; exit 1; }

# 2) Privacy check: no INTERNET permission in AndroidManifest.xml
if grep -q 'android\.permission\.INTERNET' "$ROOT/app/AndroidManifest.xml"; then
  echo "FAIL: INTERNET permission found in AndroidManifest.xml" >&2
  exit 1
fi

# 3) Well-formed XML check for manifest & string resources
python3 - <<PY
import glob, xml.etree.ElementTree as ET
for p in ["$ROOT/app/AndroidManifest.xml"] + sorted(glob.glob("$ROOT/app/res/values/*.xml")):
    ET.parse(p)
print("XML check PASS")
PY

# 4) Verify GenStrings packs core resources cleanly
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
mkdir -p "$TMP/res" "$TMP/gen/app/mini"
java "$ROOT/scripts/GenStrings.java" "$ROOT/app/res" "$ROOT/app/src" "$TMP/res" "$TMP/gen"
[ -s "$TMP/gen/app/mini/S.java" ] || { echo "FAIL: S.java not generated" >&2; exit 1; }
echo "CoreTest PASS: VERSION=$VERSION_NAME ($VERSION_CODE), no INTERNET, XML & GenStrings OK"
