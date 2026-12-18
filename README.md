# Venomeum Browser ✌

Lightweight, private Android browser — **v0.4.7**, 233 KiB APK (238,884 bytes).

- Download: https://github.com/venomeum/venomeum-browser/releases/tag/v0.4.7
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

## Features (v0.4.7)

- **v0.4.7 WebView security update:** warns inside the app (home banner,
  startup dialog, Settings → Advanced/About) when Android System WebView
  is below **159.0.8154.58**, the version fixing a use-after-free flaw.
  Update button opens the Play Store page for your WebView provider;
  Remind later snoozes 24h, Dismiss hides for the session. Browsing is
  never blocked, and the warning stays quiet at/above the fixed version
  or when the version is unknown.
- **Content-access audit (Android 18 opt-in default):** every setting is
  explicit in code, never left to a platform default. File + content
  access stay ON only to open local HTML/text handed to the browser via
  `file://`/`content://` intents; file-to-file access and universal
  cross-origin file access are explicit OFF. Cleartext stays allowed
  only for `http://` sites you navigate to; mixed content inside https
  pages is still never allowed. No feature removed. Tests 317/317.

- **v0.4.6 Crypto Hub (claude.ai):** home tile + Wallet/dApps entry; research, Bitcoin, DYOR/scam checks, airdrops, testnets/faucets, bounties; DYOR search; local tracker (backup included, private tabs skipped); filterable multichain testnet faucet list. No keys/signing; giveaway warning included.


- **v0.4.5 Route A Web Store import (Claude):** opening a
  `chromewebstore.google.com/detail/…` page shows an **Install to
  Venomeum** banner; paste-link/ID install in Extensions/Settings too.
  CRX downloaded by extension ID, CRX3/CRX2 header parsed, embedded ID
  verified against the requested ID, manifest + content scripts fed to
  the existing installer. Extensions needing background pages, MV3
  service workers, unsupported permissions, or unsupported `chrome.*`
  APIs are **rejected with a reason list**. Shims: `chrome.storage`
  local/sync (page-origin localStorage), `chrome.i18n.getMessage`
  (bundled `_locales` messages), `chrome.runtime` id/getURL/getManifest.
  Scripts run in an IIFE with a local `chrome` shim — nothing hung on
  `window`, no native bridge exposed; the VMH_ prompt bridge stays
  top-frame-checked. Manual `.crx`/`.zip`/`.user.js` import too.
  ⚠ Honest limits: the CRX download uses Google's update endpoint,
  which is **not a supported public API** — Chrome Web Store terms may
  restrict it (warned in-app). Full CRX3 signature-chain verification
  is not performed (ID/header match is). **Never install wallet or
  password-manager extensions here** — scripts run in page context and
  a malicious site could tamper with them; a warning fires on
  wallet/password-looking extensions. Tests 276/276.
- **v0.4.4 packaging-audit closure (Claude):** TLD-aware smart
  URL-vs-search (`assets/tlds.txt`, 634 common gTLDs + ccTLDs, loaded
  off-thread with built-in fallback — `example.com` navigates,
  `notes.txt`/`hello.worldx` search, localhost/IP still navigate),
  inline history autocomplete in the address bar (completion shown
  selected, URL-like candidates only), reader mode (article extraction,
  clean monochrome view, word count/read time, A−/A+ font 14–24sp,
  selectable text, exit), performance (ABP cache + TLD list lazy-loaded
  off the main thread, shared WebView setup, cold-start timing
  onCreate→first frame in About/Diagnostics, `onTrimMemory`/
  `onLowMemory` cache+log trim that never drops tabs or user data),
  lazy crypto layer (Wallet/dApp quick links built only on first tap,
  zero startup cost, honest no-keys/never-signs boundary). Tests 243/243.
- **v0.4.3 remaining Via gaps:** expanded per-site sheet (13 toggles:
  JS, desktop, shield, cookies, third-party cookies, pop-ups, images,
  Wi-Fi-only images, force zoom, force dark, night filter, location,
  auto-open external apps — persisted per origin, private session-only,
  reset reverts all; wallet links always confirm), search suggestions
  (opensug-style per-engine API, 300ms debounce, history/bookmark offline
  suggestions first, privacy toggle), toolbar customization (button
  order + show/hide, never strands menu), adaptive toolbar color from
  page `theme-color`, gesture mapping (edge left/right, pull, volume
  up/down → back/forward/refresh/home/tabs/menu/top/bottom/none),
  WebView debugging toggle for `chrome://inspect` (default off, warning
  copy), WebView provider health check, session restore verified to
  exclude private tabs. Tests 204/204.
- **v0.4.2 popup polish + Privacy sheet fix:** unified popup surface
  `#171717` / 1dp `#2C2C2C` border / 16dp radius across dialogs, menus and
  sheets, consistent scrim + 150ms scale/fade; search-engine selector with
  radio + checkmark on the active engine, 50dp rows; TLS warning card with
  icon+title, monospace URL line, DETAILS expand (SSL error code), GO BACK
  SAFELY pill, strict blocking kept. Settings is now a proper back-stack:
  toggling a Privacy option updates in place instead of kicking you home,
  nested rows show chevrons, back pops one level, Close pinned above the
  navigation inset.
- **v0.4.1 WebChromeClient fixes (Claude audit):** fullscreen video
  (onShowCustomView/onHideCustomView, landscape + immersive, back exits),
  HTTP basic-auth dialog (credentials used once, never stored), form
  resubmission confirm, renderer-crash recovery (onRenderProcessGone
  replaces WebView + reloads), favicon cache shown in tab switcher
  (monogram fallback), translate page (external Google Translate, confirm
  first), night filter warm overlay separate from dark mode, and
  **security:** VMH_ prompt bridge only trusted from the top frame
  (same-origin check; subframe spoofing rejected). Tests 153/153.
- **v0.4.0 Via-gap closure (Claude audit):** ABP adblock engine
  (`||host^` network, `##selector`/`domain##selector` cosmetic,
  `@@` exceptions, custom filters, list subscription URL fetch/cache,
  mark-as-ad element picker, expanded 207-host built-in list, blocked
  count); download manager (status/progress, open/delete, location
  setting — Android DownloadManager has no pause API, stated in-app);
  page tools (resource sniffer, network log, page info + certificate
  viewer, view source, save PDF, save offline .mht); gestures (edge
  swipe back/forward, pull-to-refresh, volume-key scroll, scroll
  top/bottom, auto-hide toolbar); privacy (third-party cookie block,
  popup block, clear on exit, DNT + Sec-GPC headers, location/clipboard
  prompts); long-press menu (background tab, copy, save/view image,
  search by image); bookmark folders + HTML/JSON import/export, full
  JSON backup export/import, homepage + launcher shortcuts; intent
  filters (WEB_SEARCH/SEARCH, local HTML/text, SEND), set-as-default
  browser, UA presets, custom CSS, image blocking/data saver;
  algorithmic darkening (framework API 33+ via reflection) with CSS
  invert fallback. Permissions stay lean: INTERNET,
  ACCESS_NETWORK_STATE, CAMERA only.
- Via-reference polish (v0.3.1): inspected the user-supplied Via 4.3.7 APK resources for structural metrics only (obfuscated names; common 45dp chrome, 8/12/16dp spacing scale) — no Via code/assets/icons/strings copied. 45dp translucent chrome, lighter 22sp glyphs, 40dp pill address, smaller 120dp home mark with letterspaced brand, 48dp quick-link circles/11sp labels, translucent menu sheet + tab overlay with slide-up animation, 56dp tab rows.


- Tabs: up to 12 WebView tabs (12 total across normal + private), tab
  switcher with per-tab close, session restore, per-tab history. At the cap,
  a recovery prompt offers Replace oldest tab / Manage open tabs (pending
  link opens when a tab closes) / Cancel (Dismiss link for external intents;
  internal target=_blank links also offer Open in current tab). Eviction
  replaces the oldest non-private background tab first; a private tab is
  evicted only when all 12 tabs are private.
- Per-site control sheet (v0.2.0): tap the site icon in the address bar for
  domain, HTTPS/custom-rules status, PRIVATE badge, and 54dp JavaScript /
  Desktop site / Ad & tracker shield toggles with Reset to defaults, a
  Reload-to-apply pill when changed, and auto-reload on dismiss. Private-tab
  overrides are session-only and never persisted; internal pages disable the
  toggles. Private tabs are visually separated (◐ indicator, PRIVATE badge,
  dashed tab cards).
- Via-style chrome (v0.3.0): pill address row (site icon, PRIVATE badge,
  refresh/stop) above a standardized 5-button toolbar — Back / Forward /
  Home / Tabs badge with count / Menu — each 48dp and evenly spaced, with
  gesture-inset padding so nothing clips. Top position optional in Settings.
  URL-vs-search detection, DuckDuckGo (default) / Google / Bing / Brave,
  progress bar.
- Home/new-tab (v0.3.0): minimal top bar (search trigger, Homepage, QR),
  centered halftone mark, pill search bar (1px `#262626`, focus highlight),
  dense 6-column monogram quick-link grid — 18 shortcuts in an even 3 rows
  (Venomeum, Wallet, GitHub, explorers, faucets, Extensions, …) — plus
  favorites (add/remove).
- Menu sheet (v0.3.0): slide-up `#1A1A1A` sheet, 5×2 action grid over
  2 pages (dots + swipe): Settings, Extensions, Add bookmark, Reload,
  Share, Clear data, History, Find in page, Save, Desktop site, plus
  New/Private/Close tab, Bookmarks, Downloads, Copy link, Open externally,
  QR scan, Dark web, Site controls; Exit + dismiss chevron row.
- Tab switcher (v0.3.0): translucent overlay list over the dimmed page —
  monogram, single-line title (active highlighted), URL, PRIVATE dashed
  rows, × close, centered + new tab, pending-link banner kept.
- Settings (v0.3.0): flat searchable hierarchy — General, Customization,
  Privacy, Advanced, Scripts, About — pill search, flat 56dp rows with
  muted current-value sublabels; every prior setting still reachable.
- Bookmarks with folders, history (clear), download manager.
- Ad/tracker blocking: ABP engine + built-in host blocklist, custom
  filters, subscription lists, cosmetic hiding, mark-as-ad picker,
  per-site toggle, blocked count per page.
- Per-site config (Via model): JavaScript on/off, desktop/mobile UA,
  adblock on/off — stored per origin.
- Desktop mode (global + per-site), dark web content (algorithmic darkening + CSS invert fallback),
  text zoom (85–150%).
- Private tabs: no history/bookmark/favorite saving, not restored in
  session; closing clears cookies/site data best-effort (WebView storage is
  app-global — documented limit).
- Compact find in page with live match count (1/N), prev/next, clear/close;
  text zoom slider 85–150% with % readout and one-tap 100% reset; share,
  copy link, open externally (confirm shows scheme/target; wallet boundary
  copy — no keys/signing in the browser).
- QR scan via installed ZXing-compatible scanner intent (no bundled decoder
  — the app says so if none is installed).
- Settings categories cover: search engine, homepage, JS default, adblock
  default, cookies, toolbar position, text zoom, dark web, desktop default,
  downloads/bookmarks/history, scripts/extensions, clear browsing data.
- Security: Safe Browsing on, mixed content blocked, file/content access on for local
  HTML/text intents (file-to-file access stays off), **no JavaScript bridge exposed to web content** (extension injection
  via `evaluateJavascript` only), TLS certificate errors block the page with
  a plain-language explanation (never proceed silently), external-app
  schemes need confirm showing scheme/target.
- OLED chrome (v0.2.0): 1px `#262626` borders on controls/cards and a
  `#242424` divider between browser chrome and WebView, so bright pages
  never wash out the toolbar. Halftone motif stays on home/About/empty only.

## Extension-lite subset (Kiwi model)

Supported:

- Userscripts (`.user.js`) with `@name` / `@match` / `@include`.
- Extension `.zip` / `.crx` containing `manifest.json` with
  `content_scripts` (`js` / `css` / `matches`), plus Chrome Web Store
  import (Route A, v0.4.5 — see honest limits above).
- Match patterns subset: `*://*.domain/*` style, exact host, `<all_urls>`.
- `GM_addStyle` / `GM_log` shims, plus `chrome.storage` local/sync,
  `chrome.i18n.getMessage`, `chrome.runtime` id/getURL basics.
- Injection at page start (best effort) and page finish; enable/disable/
  remove list with match patterns shown; install only from a file you pick.
  The manager header states the subset up front, and failed installs explain
  the specific reason (missing/invalid manifest, no content_scripts, no
  matches, unsupported match pattern, missing files, wrong file type).

**Not supported — no fake full-extension claims:** background
pages/service workers, popup/options UI, most `chrome.*` APIs,
`webRequest`, native messaging. Extensions needing those are rejected
with reasons. Only install scripts you trust: they run inside pages.
No wallet/password extensions — ever.

## Build

Requires the Venomeum Wallet toolchain (Temurin JDK 17, Android platform 34,
build-tools 34.0.0) and the official Venomeum signer in the wallet workspace
(referenced in place, never copied here):

```bash
bash mobile/scripts/build-apk.sh
# tests
export JAVA_HOME=../venomeum-wallet/mobile/toolchain/jdk
export PATH=$JAVA_HOME/bin:$PATH
javac -encoding UTF-8 -d mobile/build/test-classes \
  mobile/app/src/main/java/io/venomeum/browser/BrowserLogic.java \
  mobile/tests/BrowserLogicTest.java
java -cp mobile/build/test-classes BrowserLogicTest
```

Tests cover URL-vs-search, match patterns, and blocklist host matching
(317 checks: URL-vs-search, match patterns, blocklist, per-site precedence, tab-limit recovery/eviction priority/open-in-current, extension-lite validation, find/zoom, monograms, settings search, menu paging, quick-link grid, ABP parsing/cosmetic, downloads/resources,
gestures, UA/privacy, bookmark HTML, backup detection).

## Credits

- muse.ai — main builder
- gemini.google.com — UI/UX
- grok.com — UI/UX
- claude.ai — auditor, Crypto Hub, faucets
- Inspiration (models only, no code/assets): Via (UX model),
  Kiwi Browser / Chromium (extension model, BSD-3)

## License

MIT — see `LICENSE`. Original Venomeum code and artwork.
