# Venomeum Browser v0.4.0 ✌

Closing the Claude audit gaps vs Via — clean-room, no Via code/assets.

## New
- **Adblock ABP engine:** `||host^` network rules, `##selector` /
  `domain##selector` cosmetic hiding, `@@` exceptions, custom filters
  add/remove, filter-list subscription URL (fetch + cache + rule count),
  mark-as-ad element picker, expanded 207-host built-in list, blocked count.
- **Download manager:** list with status/progress/size, open file/source,
  copy URL, delete/remove, download location setting (public Downloads /
  Documents / app folder). Android DownloadManager has no pause API —
  stated honestly in-app; delete cancels.
- **Page tools:** resource sniffer, network log (newest first, BLOCK/GET),
  page info + TLS certificate viewer, view source, save as PDF,
  save offline page (.mht).
- **Gestures:** edge swipe back/forward, pull-to-refresh, volume-key
  scrolling, scroll to top/bottom, auto-hide toolbar on scroll.
- **Privacy:** block third-party cookies, block popups, clear data on
  exit, Do Not Track (DNT + Sec-GPC), location and clipboard prompts.
- **Long-press menu:** open / new tab / background tab, copy link/text,
  share, view/save image, copy image URL, search by image.
- **Bookmarks:** folders, grouped list, HTML/JSON import, HTML export,
  full JSON backup export/import, add to homepage, launcher shortcuts.
- **Integration:** WEB_SEARCH/SEARCH, local HTML/text and SEND intent
  filters, set-as-default-browser (role request), UA presets
  (mobile/desktop/iPhone/iPad/tablet), custom CSS, image blocking,
  data saver (media/fonts).
- **Dark mode:** framework algorithmic darkening (API 33+, reflection)
  + force-dark, CSS invert fallback on older WebViews.

Permissions stay lean: INTERNET, ACCESS_NETWORK_STATE, CAMERA only —
no QUERY_ALL_PACKAGES / REQUEST_INSTALL_PACKAGES / storage.

## Package
- `io.venomeum.browser` · versionName 0.4.0 · versionCode 6
- Android 8.0+ (API 26), target SDK 34
- 197,724 bytes (193 KiB), tests 144/144
- SHA-256 `62dc35b89b08260cb1b8d10df073985597d8354ae1e6e6c8399e33de9b5179c0`
- Same official Venomeum signer
  `edfd30851c83e4e9a103c60625bb0925cf47105ec63a5b438ce41ac8f342820b`
  (apksigner v2+v3) — updates v0.3.1 in place.

Credits: muse.ai main builder, gemini.google.com UI/UX,
claude.ai auditor. Via/Kiwi inspiration only, no code/assets copied.

Device proof outstanding: ABP subscription update, mark-as-ad picker,
download open/delete, page tools, gestures, long-press, backup round-trip.
