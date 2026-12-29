#!/usr/bin/env bash
# Self-contained CI build for Mini Launcher (works without gitignored tools/).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
APP="$ROOT/app"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Android/Sdk}}"
BT="$SDK/build-tools/$(ls "$SDK/build-tools" | grep -E '^[0-9]' | sort -V | tail -1)"
JAR="$SDK/platforms/android-36/android.jar"
VERSION_NAME="$(sed -n 's/^VERSION_NAME=//p' "$ROOT/VERSION")"
VERSION_CODE="$(sed -n 's/^VERSION_CODE=//p' "$ROOT/VERSION")"
[ -n "$VERSION_NAME" ] && [ -n "$VERSION_CODE" ] || { echo "Missing VERSION_NAME or VERSION_CODE" >&2; exit 1; }

PKG="com.minilauncher"
OUT_NAME="${OUT_APK_NAME:-mini-launcher.apk}"
B="$APP/build"
KS="${MINI_KEYSTORE:-$B/debug.keystore}"
KPASS="${MINI_KS_PASS:-android}"
KALIAS="${MINI_KS_ALIAS:-debug}"

rm -rf "$B/gen" "$B/classes" "$B/dex" "$B/res" "$B/pack" "$B/res.zip" "$B/base.apk" "$B/opt.apk" "$B/unsigned.apk" "$B/aligned.apk" "$B/rules.pro" "$B/extra.pro"
mkdir -p "$B/gen/app/mini" "$B/classes" "$B/dex" "$B/res" "$B/pack"

printf 'package app.mini;\nfinal class Dbg { static final boolean ON = false; }\n' > "$B/gen/app/mini/Dbg.java"
java "$ROOT/scripts/GenStrings.java" "$APP/res" "$APP/src" "$B/res" "$B/gen"

"$BT/aapt2" compile --dir "$B/res" -o "$B/res.zip"
"$BT/aapt2" link -I "$JAR" --manifest "$APP/AndroidManifest.xml" --java "$B/gen" \
  --rename-manifest-package "$PKG" --min-sdk-version 21 --target-sdk-version 36 \
  --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
  --proguard "$B/rules.pro" --no-auto-version --no-xml-namespaces -o "$B/base.apk" "$B/res.zip"

javac -Xlint:-options -XDstringConcat=inline -source 8 -target 8 -g:none \
  -bootclasspath "$JAR:$BT/core-lambda-stubs.jar" \
  -d "$B/classes" $(find "$APP/src" "$B/gen" -name '*.java')

printf '%s\n' '-allowaccessmodification' "-repackageclasses ''" '-overloadaggressively' > "$B/extra.pro"
java -cp "$BT/lib/d8.jar" com.android.tools.r8.R8 --release --min-api 21 --lib "$JAR" \
  --pg-conf "$B/rules.pro" --pg-conf "$B/extra.pro" \
  --output "$B/dex" $(find "$B/classes" -name '*.class')

"$BT/aapt2" optimize --collapse-resource-names --shorten-resource-paths -o "$B/opt.apk" "$B/base.apk"
unzip -q "$B/opt.apk" -d "$B/pack"
cp "$B/dex/classes.dex" "$B/pack/"
find "$B/pack" -exec touch -d '2026-01-01 00:00:00' {} +
(cd "$B/pack" && 7z a -tzip -mx9 -mpass=15 -mfb=258 -mtc=off ../unsigned.apk AndroidManifest.xml classes.dex res >/dev/null \
  && 7z a -tzip -mx0 -mtc=off ../unsigned.apk resources.arsc >/dev/null)

"$BT/zipalign" -f -p 4 "$B/unsigned.apk" "$B/aligned.apk"
if [ ! -f "$KS" ]; then
  [ "$KS" = "$B/debug.keystore" ] || { echo "Keystore not found: $KS" >&2; exit 1; }
  keytool -genkeypair -keystore "$KS" -storepass "$KPASS" -keypass "$KPASS" \
    -alias "$KALIAS" -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Mini Launcher Debug" >/dev/null 2>&1
fi
"$BT/apksigner" sign --ks "$KS" --ks-pass "pass:$KPASS" --ks-key-alias "$KALIAS" \
  --key-pass "pass:${MINI_KEY_PASS:-$KPASS}" --min-sdk-version 21 --v3-signing-enabled false \
  --out "$B/$OUT_NAME" "$B/aligned.apk"
"$BT/apksigner" verify --min-sdk-version 21 "$B/$OUT_NAME"

APK_SZ=$(wc -c < "$B/$OUT_NAME")
DEX_SZ=$(wc -c < "$B/dex/classes.dex")
echo "Built $B/$OUT_NAME | APK: $APK_SZ bytes | raw classes.dex: $DEX_SZ bytes"
