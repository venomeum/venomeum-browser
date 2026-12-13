# Venomeum Browser v0.1.0 ✌

First release — lightweight (137 KB), private, extension-lite Android browser.
Package `io.venomeum.browser`, Android 8.0+.

**Honest model:** original clean-room WebView browser. Via is the canonical
UX baseline/model (lightweight, per-site config) and Kiwi is the feature
model (extensions, desktop mode, bottom toolbar) — **not a Via fork, not
Chromium, no Via/Kiwi code or assets copied.** Chrome extensions are
supported only as a documented extension-lite subset (userscripts +
content-script zip injection; no Web Store, background pages, or chrome.*
APIs).

**Theme:** same family as Venomeum Wallet v0.4.6/v0.4.7 selective monochrome
halftone — pitch-black `#060606/#0A0A0A`, surfaces `#121212/#161616`, ink
`#F5F5F5`, muted `#8E8E8E`; halftone snake motif on home/About/empty states
only, never behind page content.

Features: 12 tabs + session restore, private tabs, bottom/top toolbar,
DuckDuckGo/Google/Bing/Brave search, bookmarks/favorites/history/downloads,
built-in ad/tracker host blocking with per-site toggles (JS/UA/adblock),
desktop mode, dark web content, text zoom, find in page, share/copy,
QR scan via scanner intent, extension-lite install from file.

Security: Safe Browsing, mixed content blocked, file access off, no JS
bridge to web content, TLS errors block with warning, external apps need
confirm. No keys in the browser — Venomeum Wallet does signing.

Credits: muse.ai main builder · gemini.google.com UI/UX · claude.ai auditor.

- APK: `venomeum-browser-v0.1.0.apk`
- Size: 137 KB
- SHA-256: `96a62342a6485c9a5fd17da08161dc3ae3699484a97735c8c2dc1d87b636375c`
- Signer certificate SHA-256: `edfd30851c83e4e9a103c60625bb0925cf47105ec63a5b438ce41ac8f342820b`
  (same official Venomeum signer as Venomeum Wallet)
- Tests: 25/25 logic checks (URL-vs-search, match patterns, blocklist)
