# Venomeum Browser v0.4.2

Popup polish + Privacy sheet fix.

- Unified popup tokens: surface `#171717`, 1dp `#2C2C2C` border, 16dp radius
  across dialogs, menus and sheets; consistent scrim, 150ms scale/fade.
- Search engine selector: rounded card, radio + checkmark on the active
  engine, 50dp rows, tap outside to dismiss.
- TLS warning card: warning icon beside title, URL on its own monospace
  truncated line, DETAILS expand showing the SSL error code, GO BACK SAFELY
  high-contrast pill bottom-right. Certificate blocking stays strict.
- Privacy/settings premature-close fix: settings is a back-stack in one
  sheet — toggles update in place, row taps are consumed (never bubble to a
  dismiss), sub-dialogs return to the same page with refreshed values,
  nested rows show chevrons, system back pops one level, Close/Back pinned
  above the navigation inset. Other sheets audited for the same bug.

APK 206,055 bytes, versionCode 8, package io.venomeum.browser, same official
Venomeum signer, tests 165/165, permissions unchanged (3).

Credits: muse.ai main builder, gemini.google.com UI/UX, claude.ai auditor.
