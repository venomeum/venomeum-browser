# Venomeum Browser ✌

Lightweight, private Android browser — **v0.1.0**, 137 KB APK.

- Download: https://github.com/venomeum/venomeum-browser/releases/tag/v0.1.0
- Package: `io.venomeum.browser` · Android 8.0+ (API 26) · target SDK 34

## Honest architecture (read this first)

Venomeum Browser is an **original, clean-room Android WebView browser**
(single-activity Java, no Gradle, built with aapt2 + javac + d8 + apksigner,
same toolchain/signing family as Venomeum Wallet).

- **Via as canonical UX baseline/model only.** Via
  (https://github.com/tuyafeng/Via) is a localization-only repo with no app
  source and no license; its APK is closed-source. **No Via code, assets, or
  text were copied, decompiled, or rebranded.** We adopt its model:
  lightweight/small/fast, adless, highly customizable, per-site config
  (JavaScript / user-agent / adblock per site), QR scanning.
- **Kiwi as feature model only.** Kiwi Browser
  (https://github.com/kiwibrowser/src.next) is a BSD-3 Chromium fork,
  archived/unmaintained since January 2025 with stale security, and a
  Chromium build is far beyond a small VM. **This is not a Chromium fork and
  contains no Kiwi/Chromium code.** We adopt its model: extension support,
  desktop mode, bottom toolbar, install extensions from file — as an honest
  **extension-lite subset** (below).
- No keys are held in this browser. Signing belongs in Venomeum Wallet:
  https://github.com/venomeum/venomeum-wallet

## Theme

Same family as **Venomeum Wallet v0.4.6/v0.4.7** selective monochrome
halftone theme: pitch-black `#060606` / `#0A0A0A`, surfaces `#121212` /
`#161616`, ink `#F5F5F5`, muted `#8E8E8E`, white-on-black, line icons.
The halftone snake victory-hand motif appears only on home/new-tab, About,
and empty states — never behind page content.

## Features (v0.1.0)

- Tabs: up to 12 WebView tabs, tab list, close/switch, session restore,
  per-tab back/forward history.
- Address/search bar: bottom toolbar (Kiwi-style, top position optional in
  Settings), URL-vs-search detection, DuckDuckGo (default) / Google / Bing /
  Brave, refresh/stop, progress bar.
- Home/new-tab: search entry, quick links (Venomeum, Wallet, GitHub, …),
  favorites grid (add/remove).
- Bookmarks, history (clear), downloads via Android DownloadManager (list).
- Ad/tracker blocking: built-in curated host blocklist
  (`mobile/app/src/main/assets/blocklist.txt`, subdomains included),
  per-site toggle, blocked count per page. The list ships with the app;
  user-imported lists are a future version.
- Per-site config (Via model): JavaScript on/off, desktop/mobile UA,
  adblock on/off — stored per origin.
- Desktop mode (global + per-site), dark web content (CSS invert filter),
  text zoom (85–150%).
- Private tabs: no history/bookmark/favorite saving, not restored in
  session; closing clears cookies/site data best-effort (WebView storage is
  app-global — documented limit).
- Find in page, share, copy link, open externally (with confirm).
- QR scan via installed ZXing-compatible scanner intent (no bundled decoder
  in v0.1.0 — the app says so if none is installed).
- Settings: search engine, homepage, JS default, adblock default, cookies,
  toolbar position, text zoom, clear browsing data.
- Security: Safe Browsing on, mixed content blocked, file/content access
  off, **no JavaScript bridge exposed to web content** (extension injection
  via `evaluateJavascript` only), TLS certificate errors block the page with
  a warning (never proceed silently), external-app schemes need confirm.

## Extension-lite subset (Kiwi model)

Supported:

- Userscripts (`.user.js`) with `@name` / `@match` / `@include`.
- Unpacked extension `.zip` containing `manifest.json` with
  `content_scripts` (`js` / `css` / `matches`).
- Match patterns subset: `*://*.domain/*` style, exact host, `<all_urls>`.
- `GM_addStyle` and `GM_log` shims for userscripts.
- Injection at page start (best effort) and page finish; enable/disable/
  remove list; install only from a file you pick.

**Not supported — no fake full-extension claims:** Chrome Web Store or any
remote install, background pages/service workers, popup/options UI,
`chrome.*` APIs, `webRequest`, native messaging. Extensions needing those
will not work. Only install scripts you trust: they run inside pages.

## Build

Requires the Venomeum Wallet toolchain (Temurin JDK 17, Android platform 34,
build-tools 34.0.0) and the official Venomeum signer in the wallet workspace
(referenced in place, never copied here):

```bash
bash mobile/scripts/build-apk.sh
# tests
export JAVA_HOME=../venomeum-wallet/mobile/toolchain/jdk
export PATH=$JAVA_HOME/bin:$PATH
javac -d mobile/build/test-classes \
  mobile/app/src/main/java/io/venomeum/browser/BrowserLogic.java \
  mobile/tests/BrowserLogicTest.java
java -cp mobile/build/test-classes BrowserLogicTest
```

Tests cover URL-vs-search, match patterns, and blocklist host matching
(25 checks).

## Credits

- muse.ai — main builder
- gemini.google.com — UI/UX
- claude.ai — auditor
- Inspiration (models only, no code/assets): Via (UX model),
  Kiwi Browser / Chromium (extension model, BSD-3)

## License

MIT — see `LICENSE`. Original Venomeum code and artwork.
