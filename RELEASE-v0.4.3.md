# Venomeum Browser v0.4.3

Remaining Via-gap closure (audit items already in v0.4.2 verified, not duplicated).

- Expanded per-site control sheet: 13 toggles — JavaScript, desktop site,
  ad & tracker shield, cookies, third-party cookies, pop-ups, images,
  Wi-Fi-only images, force zoom, force dark, night filter, location access,
  auto-open external apps. Persisted per origin (private tabs session-only),
  reset cleanly reverts every override to global defaults. Wallet links
  always confirm, even with auto-open on.
- Search suggestions (opensug-style): per-engine suggestion API
  (DuckDuckGo/Google/Bing/Brave), 300ms debounce, history/bookmark offline
  suggestions shown first, merged + deduped, privacy toggle in
  General/Privacy (off = offline only, nothing sent).
- Toolbar customization: button order (↑↓) + show/hide for
  back/forward/home/tabs/menu, reset, menu can never be stranded.
  Adaptive toolbar color from page `theme-color` (toggle).
- Gesture mapping: edge swipe left/right, pull down, volume up/down each
  map to back/forward/refresh/home/tabs/menu/top/bottom/none.
- WebView debugging toggle (`chrome://inspect` via
  setWebContentsDebuggingEnabled, default off, warning copy) and WebView
  provider health check with graceful missing-provider dialog.
- Session restore verified: private tabs are never saved or restored.

APK 218,343 bytes (213 KiB), versionCode 9, package io.venomeum.browser,
same official Venomeum signer, tests 204/204, permissions unchanged (3).
SHA-256: 64880790a0ca344089e6d47ad6c0d96955a7fa41a2fa8cc71e8cd69081727e35

Credits: muse.ai main builder, gemini.google.com UI/UX, claude.ai auditor.
