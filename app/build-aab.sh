#!/usr/bin/env bash
# Mini Launcher Play bundle: aapt2 (proto) + javac + R8 + bundletool + jarsigner. No Gradle.
# Writes app/build-aab/mini-launcher.aab. Same sources and flags as build.sh (default build only).
# versionCode/versionName come from ../VERSION (VERSION_CODE, VERSION_NAME). If VERSION_CODE is
# missing it is derived from VERSION_NAME as major*10000 + minor*100 + patch (0.1.0 -> 100).
# Signing: MINI_KEYSTORE / MINI_KS_PASS / MINI_KS_ALIAS (+ optional MINI_KEY_PASS).
# Without them the local debug keystore is used: that bundle is for local testing only.
# bundletool: BUNDLETOOL_JAR, else ~/.cache/bundletool/bundletool-all-$BT_VER.jar (downloaded from
# github.com/google/bundletool releases); sha256 checked.
set -euo pipefail
cd "$(dirname "$0")"
SDK="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-$HOME/Android/Sdk}}"
BT="$SDK/build-tools/$(ls "$SDK/build-tools" | sort -V | tail -1)"
JAR="$SDK/platforms/android-36/android.jar"
BT_VER=1.18.3
BT_SHA=a099cfa1543f55593bc2ed16a70a7c67fe54b1747bb7301f37fdfd6d91028e29
VERSION_NAME="$(sed -n 's/^VERSION_NAME=//p' ../VERSION)"
VERSION_CODE="$(sed -n 's/^VERSION_CODE=//p' ../VERSION)"
[ -n "$VERSION_NAME" ] || { echo "VERSION file is missing VERSION_NAME" >&2; exit 1; }
if [ -z "$VERSION_CODE" ]; then
  IFS=. read -r MA MI PA <<<"${VERSION_NAME%%-*}"
  VERSION_CODE=$((MA * 10000 + MI * 100 + PA))
fi

KS="${MINI_KEYSTORE:-build/debug.keystore}"
KPASS="${MINI_KS_PASS:-android}"
KALIAS="${MINI_KS_ALIAS:-debug}"
if [ ! -f "$KS" ]; then
  [ "$KS" = "build/debug.keystore" ] || { echo "Keystore not found: $KS" >&2; exit 1; }
  mkdir -p build
  keytool -genkeypair -keystore "$KS" -storepass "$KPASS" -keypass "$KPASS" \
    -alias debug -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Mini Launcher Debug"
fi
[ -n "${MINI_KEYSTORE:-}" ] || echo "NOTE: signing with the debug key; testing only" >&2

BTJAR="${BUNDLETOOL_JAR:-}"
if [ -z "$BTJAR" ]; then
  BTJAR="$HOME/.cache/bundletool/bundletool-all-$BT_VER.jar"
  if [ ! -f "$BTJAR" ]; then
    mkdir -p "$(dirname "$BTJAR")"
    curl -fL -o "$BTJAR" "https://github.com/google/bundletool/releases/download/$BT_VER/bundletool-all-$BT_VER.jar"
    echo "$BT_SHA  $BTJAR" | sha256sum -c -
  fi
fi
java -jar "$BTJAR" version

B=build-aab
rm -rf $B; mkdir -p $B/gen/app/mini $B/classes $B/dex $B/base/manifest $B/base/dex $B/proto

printf 'package app.mini;\nfinal class Dbg { static final boolean ON = false; }\n' > $B/gen/app/mini/Dbg.java

# Play build: play_build=true (no donation rows, no device admin). Locks through LockService (accessibility, fingerprint still unlocks); AdminReceiver and device_admin.xml are left out.
mkdir -p $B/play/values
printf '<resources><bool name="play_build">true</bool></resources>\n' > $B/play/values/bools.xml
sed '/<receiver/,/<\/receiver>/d' AndroidManifest.xml > $B/AndroidManifest.xml
! grep -q AdminReceiver $B/AndroidManifest.xml && grep -q '\.LockService' $B/AndroidManifest.xml
# UI strings live in the dex (S.java), not resources.arsc, which is stored uncompressed.
rm -rf $B/res; mkdir -p $B/res
java ../tools/GenStrings.java res src $B/res $B/gen
rm $B/res/xml/device_admin.xml
"$BT/aapt2" compile --dir $B/res -o $B/res.zip
"$BT/aapt2" compile --dir $B/play -o $B/play.zip
"$BT/aapt2" link --proto-format -I "$JAR" --manifest $B/AndroidManifest.xml --java $B/gen \
  --rename-manifest-package com.minilauncher --min-sdk-version 21 --target-sdk-version 36 --version-code "$VERSION_CODE" --version-name "$VERSION_NAME" \
  --proguard $B/rules.pro --no-auto-version --no-xml-namespaces -o $B/proto.apk $B/res.zip -R $B/play.zip

javac -Xlint:-options -XDstringConcat=inline -source 8 -target 8 -g:none -bootclasspath "$JAR:$BT/core-lambda-stubs.jar" \
  -d $B/classes $(find src $B/gen -name '*.java')
printf '%s\n' '-allowaccessmodification' "-repackageclasses ''" '-overloadaggressively' > $B/extra.pro
java -cp "$BT/lib/d8.jar" com.android.tools.r8.R8 --release --min-api 21 --lib "$JAR" --pg-conf $B/rules.pro --pg-conf $B/extra.pro \
  --output $B/dex $(find $B/classes -name '*.class')
# Blank R8's marker string (about 130 B deflated); fixes the dex checksum and signature.
java ../tools/DexStrip.java $B/dex/classes.dex
java ../tools/DexMark.java $B/dex/classes.dex

# base module layout: manifest/AndroidManifest.xml, dex/, res/, resources.pb
unzip -q $B/proto.apk -d $B/proto
mv $B/proto/AndroidManifest.xml $B/base/manifest/
mv $B/proto/resources.pb $B/base/
[ ! -d $B/proto/res ] || mv $B/proto/res $B/base/res
cp $B/dex/classes.dex $B/base/dex/
(cd $B/base && zip -q -r -X ../base.zip .)

# Baseline profile (same wildcard rules as build.sh), shipped as bundle metadata so Play installs it with the app.
MD=()
PG="$SDK/cmdline-tools/latest/bin/profgen"
if [ -x "$PG" ]; then
  (cd $B/dex && zip -q -X dex.apk classes.dex)
  "$PG" bin baseline-prof.txt --apk $B/dex/dex.apk --output $B/baseline.prof --output-meta $B/baseline.profm
  MD=(--metadata-file=com.android.tools.build.profiles/baseline.prof:$B/baseline.prof --metadata-file=com.android.tools.build.profiles/baseline.profm:$B/baseline.profm)
fi
# Same resource trimming as build.sh's aapt2 optimize: collapsed resource names, deduplicated entries.
printf '%s\n' '{"optimizations":{"resourceOptimizations":{"collapsedResourceNames":{"collapseResourceNames":true,"deduplicateResourceEntries":true}}}}' > $B/config.json
java -jar "$BTJAR" build-bundle --config=$B/config.json --modules=$B/base.zip --output=$B/unsigned.aab --overwrite "${MD[@]}"
cp $B/unsigned.aab $B/mini-launcher.aab
jarsigner -keystore "$KS" -storepass "$KPASS" -keypass "${MINI_KEY_PASS:-$KPASS}" \
  -sigalg SHA256withRSA -digestalg SHA-256 $B/mini-launcher.aab "$KALIAS" >/dev/null
jarsigner -verify $B/mini-launcher.aab | head -1

java -jar "$BTJAR" validate --bundle=$B/mini-launcher.aab
java -jar "$BTJAR" build-apks --bundle=$B/mini-launcher.aab --output=$B/universal.apks --mode=universal --overwrite \
  --ks="$KS" --ks-pass="pass:$KPASS" --ks-key-alias="$KALIAS" --key-pass="pass:${MINI_KEY_PASS:-$KPASS}"
unzip -q -o $B/universal.apks universal.apk -d $B
"$BT/aapt2" dump badging $B/universal.apk | grep -E "^(package|sdkVersion|targetSdkVersion|uses-permission)"
ls -l $B/mini-launcher.aab $B/universal.apk | awk '{print $5, $9}'
