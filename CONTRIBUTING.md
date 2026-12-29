# Contributing to Mini Launcher

Thank you for helping keep Mini Launcher fast, private, and tiny.

## Core Principles

1. **Zero bloat:** Pure Java on Android framework APIs only — no Gradle, no AndroidX, no third-party libraries, no bundled fonts/PNGs, and no `INTERNET` permission.
2. **Tiny APK & low RAM:** Every new feature should justify its byte and memory cost. Use lazy views, reuse `UI`/`Pal`/`Ic`/`BottomSheet`, and avoid idle background threads.
3. **Privacy first:** All data stays on the device. Accessibility (`LockService`) uses `canRetrieveWindowContent="false"`.

## Branch Strategy

| Branch | Purpose |
| --- | --- |
| `master` | Core minimal launcher with the smallest possible APK footprint (~112–120 KB). |
| `maximum-feature` | Extended screen-time & focus features (chess bonus time, rollover bank, strict mode, app groups, schedules) while still staying under ~145 KB. |

Please target the matching branch when opening a pull request, and keep documentation (`docs/BACKLOG.md`, `docs/ARCHITECTURE.md`, and `docs/MAXIMUM_FEATURE_LOG.md` on `maximum-feature`) in sync with your changes.

## Local Build & Tests

Requirements: JDK 17+, Android SDK (`platforms/android-36`, `build-tools/36.0.0`), and `7z`.

```sh
bash tests/run-tests.sh       # JVM tests (chess puzzles, schedules, time-bank anti-exploit math)
bash scripts/build-ci.sh      # Full release APK build (writes app/build/mini-launcher.apk)
```

If you have the optional local `tools/` helpers (`GenStrings`, `DexStrip`, `DexMark`), `app/build.sh` also runs full DEX stripping and optional `zopfli` recompression.

## Pull Request Checklist

- [ ] `bash tests/run-tests.sh` passes cleanly.
- [ ] `bash scripts/build-ci.sh` compiles with zero errors and passes `apksigner verify --min-sdk-version 21`.
- [ ] Report the signed APK byte size delta vs the target branch.
- [ ] Tested on at least one physical device or emulator across **OLED Black**, **White**, and **Dracula** themes.
- [ ] No new permissions added without clear justification.
