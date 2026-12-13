# Venomeum Browser v0.2.1 ✌

Spec-polish release — 157 KiB APK (160,860 bytes, budget <160 KiB), package
`io.venomeum.browser`, Android 8.0+, same official Venomeum signer as
Venomeum Wallet (updates v0.2.0 in place).

**Honest model (unchanged):** original clean-room WebView browser. Via is
the canonical UX baseline/model and Kiwi the feature model — not a Via fork,
not Chromium, no Via/Kiwi code or assets copied. Extensions remain the
documented extension-lite subset (userscripts + content-script zip
injection; no Web Store, background pages, or chrome.* APIs).

## What's new (gap fixes vs the zero-dependency XML spec)

v0.2.0 already implemented the per-site sheet and 12-tab recovery
programmatically. v0.2.1 closes the remaining spec gaps only:

- **Native XML resources:** `bg_sheet_surface`, `bg_dialog_surface`,
  `bg_pill_primary`, `bg_pill_secondary` drawables with exact tokens
  (`#121212/#161616` surfaces, 1px `#262626/#2E2E2E/#3A3A3A` borders,
  16dp sheet / 12dp dialog / 8dp pill radii), plus
  `sheet_per_site_controls.xml` and `dialog_tab_limit.xml` layouts now
  inflated by the app — zero third-party dependencies, no Material bloat.
- **Sheet metrics:** 32×4dp drag handle, 54dp toggle rows (was 48dp),
  36dp footer actions, PRIVATE badge/note, HTTP note, Reset/Reload pill
  states, auto-reload on dismiss, internal-page disabling (unchanged
  behavior, spec layout).
- **Tab-limit dialog metrics:** 44dp primary/secondary actions, 40dp
  tertiary actions, incoming-URL preview strip, shared-pool copy
  (12 across normal + private).
- **Open in current tab:** internal `target=_blank` / `window.open` links
  are now captured as an internal-link trigger; at the 12-tab cap the
  prompt offers Open in current tab (external intents still show
  Dismiss link, new-tab button shows Cancel).
- **Eviction priority:** Replace oldest evicts the oldest non-private
  background tab first; a private tab is evicted only when all 12 tabs
  are private (previously private could be evicted when the only normal
  tab was current). Single-slot pending URL still auto-opens on tab close.

Theme: Venomeum Wallet selective monochrome halftone —
`#060606/#0A0A0A`, surfaces `#121212/#161616`, ink `#F5F5F5`,
muted `#8E8E8E`. Halftone motif on home/About/empty states only.

Credits: muse.ai main builder · gemini.google.com UI/UX · claude.ai auditor.

- APK: `venomeum-browser-v0.2.1.apk`
- Size: 160,860 bytes (157 KiB)
- SHA-256: `b6835bbbf87e4efff5fd2ff84c2856c06feebffdc90d73c537432cddf910b8d6`
- Signer certificate SHA-256: `edfd30851c83e4e9a103c60625bb0925cf47105ec63a5b438ce41ac8f342820b`
  (same official Venomeum signer as Venomeum Wallet; v2+v3 verified)
- Tests: 69/69 logic checks (adds eviction priority, open-in-current
  trigger visibility, cancel-label rules)
