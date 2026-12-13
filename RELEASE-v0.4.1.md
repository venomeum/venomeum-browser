# Venomeum Browser v0.4.1

WebChromeClient/WebViewClient gap closure (Claude audit) + prompt-bridge security fix.

- Fullscreen video: onShowCustomView/onHideCustomView, landscape + immersive, back exits
- HTTP basic-auth dialog: credentials used once, never stored
- Form resubmission confirm before repost
- Renderer-crash recovery: onRenderProcessGone replaces WebView and reloads the tab
- Favicons: onReceivedIcon cache per origin, shown in tab switcher, monogram fallback
- Translate page: external Google Translate, confirm first
- Night filter: warm overlay slider, separate from dark mode
- Security: VMH_ prompt bridge only trusted from top frame (same-origin); subframe spoofing rejected

APK 201,820 bytes (197 KiB), versionCode 7, minSdk 26, targetSdk 34.
SHA-256 `26da4f8661e26cb9381ca578379e2c30e6245320f21fbed2e6da836e079f44a0`
Signer cert SHA-256 `edfd30851c83e4e9a103c60625bb0925cf47105ec63a5b438ce41ac8f342820b` (same official Venomeum signer, updates in place).
Tests 153/153. Permissions: INTERNET, ACCESS_NETWORK_STATE, CAMERA only.

Credits: muse.ai main builder, gemini.google.com UI/UX, claude.ai auditor.
Clean-room: no Via/Kiwi code or assets. Halftone motif home/About/empty only.
Deferred: download pause/resume (custom downloader), sync, password saving (by design — no secrets in browser).
