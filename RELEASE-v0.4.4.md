# Venomeum Browser v0.4.4

Claude packaging-audit closure (suggestions/history/bookmarks/downloads/
find-in-page/ABP adblock/desktop/dark/UA/per-site/crash recovery were
already live — verified, not duplicated).

- **TLD-aware address bar:** `assets/tlds.txt` with 634 common gTLDs +
  ccTLDs for smart URL-vs-search — `example.com` navigates,
  `notes.txt` / `hello.worldx` (unknown TLD) search, localhost and IPs
  still navigate, spaces always search. List loads off-thread with a
  built-in fallback set until it lands.
- **Inline history autocomplete:** best URL-like history/bookmark match
  completes inline in the address bar, shown selected so typing or
  backspace overwrites it and Enter accepts it. Titles never complete.
- **Reader mode:** menu → Reader mode extracts the article (article/main
  clone, nav/ads/scripts stripped) into a clean monochrome reading view
  with title, host, word count, read time, A−/A+ font size (14–24sp,
  persisted), selectable text, and Exit. Pages without enough article
  text say so honestly.
- **Performance:** ABP subscription cache + TLD list lazy-loaded off the
  main thread (synchronized rule sets), one shared WebView setup for
  every tab, cold-start timing (onCreate → first frame) shown in
  About/Diagnostics with TLD/ABP/WebView status, and memory trim on
  `onTrimMemory`/`onLowMemory` (favicon/suggestion caches, then
  resource/network logs — never tabs or user data).
- **Lazy crypto layer:** Wallet / dApps quick links (Venomeum Wallet,
  Venomeum home, NFT mint, source) are built only on first tap — zero
  startup cost. Honest boundary: no keys live in this browser and it
  never signs; signing happens in Venomeum Wallet.

APK 226,596 bytes (221 KiB), versionCode 10, package io.venomeum.browser,
same official Venomeum signer, tests 243/243, permissions unchanged (3:
INTERNET, ACCESS_NETWORK_STATE, CAMERA).
SHA-256: 8c26d898b1a3471a463a81c743a604ca8fe8d3072e2dde9198d44e5ffe9db228

Credits: muse.ai main builder, gemini.google.com UI/UX, claude.ai auditor.
