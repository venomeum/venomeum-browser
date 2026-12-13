# Venomeum Browser v0.2.0 ✌

Friction-elimination release — 149 KB APK (budget <160 KB), package
`io.venomeum.browser`, Android 8.0+, same official Venomeum signer as
Venomeum Wallet (updates v0.1.0 in place).

**Honest model (unchanged):** original clean-room WebView browser. Via is
the canonical UX baseline/model and Kiwi the feature model — not a Via fork,
not Chromium, no Via/Kiwi code or assets copied. Extensions remain the
documented extension-lite subset (userscripts + content-script zip
injection; no Web Store, background pages, or chrome.* APIs).

## What's new

- **Per-site control bottom sheet (P0):** tap the site icon in the address
  bar — domain header, HTTPS / custom-rules status, PRIVATE badge, 48dp
  JavaScript / Desktop site / Ad & tracker shield toggles, Reset to
  defaults, Reload-to-apply pill when changed, auto-reload on dismiss.
  Internal pages disable the toggles; private-tab overrides are
  session-only (never persisted) with an explicit note.
- **12-tab limit recovery (P0):** at the cap (12 total across normal +
  private), Replace oldest tab / Manage open tabs (pending link opens when
  a tab closes) / Cancel — Dismiss link for external intents — with a
  target-URL preview strip.
- **Private tab separation (P0):** ◐ address-bar indicator, PRIVATE badge,
  dashed tab cards in the switcher, per-tab close buttons.
- **Extension-lite clarity (P1):** capability header in the manager
  ("Supports userscripts (.user.js) and content-script .zip bundles.
  Background pages and chrome.* APIs are unsupported"), match patterns per
  item, and specific validation errors (missing/invalid manifest, no
  content_scripts, no matches, unsupported pattern/port, missing files,
  wrong file type, size limit).
- **OLED contrast (P1):** 1px `#262626` borders on controls/cards and a
  `#242424` divider between chrome and WebView. Halftone snake motif stays
  on home/About/empty states only — never behind page content.
- **Plain-language security (P1):** TLS blocks explain what failed and that
  nothing was sent; external-app confirms show scheme + target; wallet
  boundary copy (no keys/signing in the browser — Venomeum Wallet signs).
- **Find & zoom (P2):** compact find bar with live match count (1/N),
  prev/next, clear/close; text-zoom slider 85–150% with % readout and
  one-tap 100% reset.

Theme: Venomeum Wallet selective monochrome halftone —
`#060606/#0A0A0A`, surfaces `#121212/#161616`, ink `#F5F5F5`,
muted `#8E8E8E`. No third-party UI libraries.

Credits: muse.ai main builder · gemini.google.com UI/UX · claude.ai auditor.

- APK: `venomeum-browser-v0.2.0.apk`
- Size: 152,190 bytes (149 KB)
- SHA-256: `961405faab14ab4dcf5761a278adee6822712a2a85d722061e2215068dd780c4`
- Signer certificate SHA-256: `edfd30851c83e4e9a103c60625bb0925cf47105ec63a5b438ce41ac8f342820b`
  (same official Venomeum signer as Venomeum Wallet; v2+v3 verified)
- Tests: 61/61 logic checks (URL-vs-search, match patterns, blocklist,
  per-site precedence, tab-limit recovery, extension-lite validation,
  find/zoom)
