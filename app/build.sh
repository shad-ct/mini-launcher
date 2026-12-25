#!/usr/bin/env bash
# Mini Launcher script build: aapt2 + javac + d8 + zipalign + apksigner. No Gradle.
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Android/Sdk}}"
BT="$SDK/build-tools/$(ls "$SDK/build-tools" | grep -E '^[0-9]' | sort -V | tail -1)"
JAR="$SDK/platforms/android-36/android.jar"
KS="${MINI_KEYSTORE:-build/debug.keystore}"
KPASS="${MINI_KS_PASS:-android}"
KALIAS="${MINI_KS_ALIAS:-debug}"
# Version comes from the single VERSION file at the repo root.
VERSION_NAME="$(sed -n 's/^VERSION_NAME=//p' ../VERSION)"
VERSION_CODE="$(sed -n 's/^VERSION_CODE=//p' ../VERSION)"
[ -n "$VERSION_NAME" ] && [ -n "$VERSION_CODE" ] || { echo "VERSION file is missing VERSION_NAME or VERSION_CODE" >&2; exit 1; }
B=build
OUT=mini-launcher.apk
# DEBUG=1: installs beside the release as com.minilauncher.debug, named "Mini Launcher Debug", with the frame meter on.
PKG=com.minilauncher; EXTRA=()
if [ "${DEBUG:-0}" = 1 ]; then
  PKG=com.minilauncher.debug; OUT=mini-launcher-debug.apk
  mkdir -p $B/dbg/values
  printf '<resources><string name="app_name">Mini Launcher Debug</string></resources>\n' > $B/dbg/values/debug.xml
fi
rm -rf $B/gen $B/classes $B/dex $B/res.zip $B/base.apk $B/unsigned.apk $B/aligned.apk $B/rules.pro $B/extra.pro
mkdir -p $B/gen/app/mini $B/classes $B/dex
# Compile-time constant: when false, javac drops the FrameMeter call and R8 removes the class from release builds.
printf 'package app.mini;\nfinal class Dbg { static final boolean ON = %s; }\n' "$([ "${DEBUG:-0}" = 1 ] && echo true || echo false)" > $B/gen/app/mini/Dbg.java

# UI strings live in the dex (S.java), not resources.arsc, which is stored uncompressed.
rm -rf $B/res; mkdir -p $B/res
java ../tools/GenStrings.java res src $B/res $B/gen
"$BT/aapt2" compile --dir $B/res -o $B/res.zip
if [ "${DEBUG:-0}" = 1 ]; then "$BT/aapt2" compile --dir $B/dbg -o $B/dbg.zip; EXTRA=(-R $B/dbg.zip); fi
"$BT/aapt2" link -I "$JAR" --manifest AndroidManifest.xml --java $B/gen \
  --rename-manifest-package $PKG --min-sdk-version 21 --target-sdk-version 36 --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
  --proguard $B/rules.pro --no-auto-version --no-xml-namespaces -o $B/base.apk $B/res.zip "${EXTRA[@]}"

javac -Xlint:-options -XDstringConcat=inline -source 8 -target 8 -g:none -bootclasspath "$JAR:$BT/core-lambda-stubs.jar" \
  -d $B/classes $(find src $B/gen -name '*.java')

printf '%s\n' '-allowaccessmodification' "-repackageclasses ''" '-overloadaggressively' > $B/extra.pro
# R8 ships inside d8.jar: shrink and optimize with no extra dependency. Resource shrinking needs Gradle, so it is not done.
java -cp "$BT/lib/d8.jar" com.android.tools.r8.R8 --release --min-api 21 --lib "$JAR" --pg-conf $B/rules.pro --pg-conf $B/extra.pro \
  --output $B/dex $(find $B/classes -name '*.class')
# Cut the debug_info section (R8's line=0 tables, about 1.5 KB raw).
java ../tools/DexStrip.java $B/dex/classes.dex
# Blank R8's marker string (about 130 B deflated); fixes the dex checksum and signature.
java ../tools/DexMark.java $B/dex/classes.dex

"$BT/aapt2" optimize --collapse-resource-names --shorten-resource-paths -o $B/opt.apk $B/base.apk
# Repack at 7z's maximum deflate (smaller than zip -9); resources.arsc stays stored (API 30+ needs it uncompressed).
rm -rf $B/pack $B/unsigned.apk; mkdir $B/pack
unzip -q $B/opt.apk -d $B/pack; cp $B/dex/classes.dex $B/pack/
find $B/pack -exec touch -d '2026-01-01 00:00:00' {} +
(cd $B/pack && 7z a -tzip -mx9 -mpass=15 -mfb=258 -mtc=off ../unsigned.apk AndroidManifest.xml classes.dex res >/dev/null \
  && 7z a -tzip -mx0 -mtc=off ../unsigned.apk resources.arsc >/dev/null)
# Optional: zopfli recompress the deflate entries (about 1 KB smaller); skipped when the python zopfli package is missing.
if PYTHONPATH="${ZOPFLI_PATH:-}" python3 -c 'import zopfli' 2>/dev/null; then
  PYTHONPATH="${ZOPFLI_PATH:-}" python3 ../tools/Zop.py $B/unsigned.apk $B/zop.apk 300 && mv $B/zop.apk $B/unsigned.apk
fi
"$BT/zipalign" -f -p 4 $B/unsigned.apk $B/aligned.apk

# v1 (API 21-23) + v2 only: v3 adds a second 2.5 KB block for key rotation this app never uses, which costs one 4 KB step with a 4096-bit key.
# A missing keystore is only auto-created for the local debug default; a custom keystore must exist.
if [ ! -f "$KS" ]; then
  [ "$KS" = "build/debug.keystore" ] || { echo "Keystore not found: $KS" >&2; exit 1; }
  keytool -genkeypair -keystore "$KS" -storepass "$KPASS" -keypass "$KPASS" \
  -alias debug -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Mini Launcher Debug"
fi
"$BT/apksigner" sign --ks "$KS" --ks-pass "pass:$KPASS" --ks-key-alias "$KALIAS" --key-pass "pass:${MINI_KEY_PASS:-$KPASS}" \
  --min-sdk-version 21 --v3-signing-enabled false --out $B/$OUT $B/aligned.apk
"$BT/apksigner" verify --min-sdk-version 21 $B/$OUT
ls -l $B/$OUT | awk '{print "APK bytes:", $5}'
