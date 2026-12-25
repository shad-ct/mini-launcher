# Changelog

## 1.0.5 - 2026-12-25 (Mini Launcher rebrand)

- Rebranded app name to **Mini Launcher**, Java package to `app.mini`, and application ID to `com.minilauncher` (`com.minilauncher.debug` for debug builds).
- Replaced launcher icon with a minimal 2×2 rounded-square app-grid emblem on dark charcoal (adaptive + monochrome themed icon + API 21–25 fallback).
- Added system-wide app limits & focus gates (`Wait`, `Math`, `Block`, `Random`, session limit, cooldown, daily cap, `Once` / `Grace window` unlock modes) and a draggable floating countdown pill via `TYPE_ACCESSIBILITY_OVERLAY`.
- Split Settings into a 2-tab bar (`Launcher` and `Screen time` with today's usage summary).
- Added inline Home Arrange & resize controls with live widget/app/phone style pickers, `Group` / `One` pinned app dragging, `Horizontal` / `Vertical` icon dock toggle, smart snapping guides with haptic tick (Home & Widgets), and scoped Reset menu.
- Added rounded card style for Home pinned apps and All Apps drawer (list, grid, icons-only, recent).
- Added compact vector stroke icons across menus, tabs, controls, and delete actions.
- Removed old marketing site, store graphics, and comparison assets.
