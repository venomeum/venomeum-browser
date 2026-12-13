# Venomeum Browser v0.4.5

Route A: Chrome Web Store import for extension-lite (Claude audit).
Android System WebView has no extension engine, so this is honestly a
content-script subset — not full Web Store support, no background
pages/service workers, no most-of-chrome.*.

- **Install to Venomeum banner** on `chromewebstore.google.com/detail/…`
  pages (once per URL), plus paste-link/ID install in Extensions and
  Settings → Scripts.
- **CRX download by extension ID** via Google's update endpoint.
  ⚠ That endpoint is not a supported public API; Chrome Web Store
  terms may restrict it — warned in-app and here.
- **CRX3/CRX2 parsing:** header parsed, embedded extension ID derived
  (signed_header_data crx_id / proof public key / CRX2 key) and
  verified against the requested ID; ZIP payload fed to the existing
  installer. Full CRX3 signature-chain verification is NOT performed.
- **Rejection with reasons:** background page, MV3 service_worker, no
  content_scripts, unsupported permissions (webRequest, tabs, cookies,
  nativeMessaging, …), unsupported `chrome.*` APIs found in content
  scripts. The dialog lists every reason.
- **Shims:** `chrome.storage.local/sync` (page-origin localStorage,
  namespaced per extension; get/set/remove/clear, callback + Promise),
  `chrome.i18n.getMessage` from bundled `_locales` messages (+
  getUILanguage), `chrome.runtime.id/getURL/getManifest/lastError`.
- **Security:** scripts run inside an IIFE with a local `chrome` shim —
  nothing exposed on `window`, no native bridge for extension code;
  VMH_ prompt bridge remains top-frame-checked. Wallet/password-looking
  extensions trigger a hard warning (page-context tampering risk; no
  keys/passwords here — signing belongs in Venomeum Wallet).
- Manual `.crx` / `.zip` / `.user.js` import; same-ID reinstall replaces.
- Tests 276/276 (was 243). Permissions unchanged (3).

APK: 230,692 bytes, versionCode 11, same official signer.

Credits: muse.ai — main builder · gemini.google.com — UI/UX ·
claude.ai — auditor.
