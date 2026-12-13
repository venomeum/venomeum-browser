# Venomeum Browser v0.3.0 ✌

Via-style UI polish release. Additive only — every v0.2.1 feature kept
(per-site sheet, 12-tab recovery, private tabs, extension-lite, adblock).

- Package: `io.venomeum.browser` · versionName 0.3.0 · versionCode 4
- Android 8.0+ (API 26) · target SDK 34
- APK: 169,052 bytes (165 KiB)
- SHA-256: `b0cdfd670da76ba47862cbf1bdbf9913821e8957057c60b827713eabea9c5bcc`
- Signer: official Venomeum signer
  `edfd30851c83e4e9a103c60625bb0925cf47105ec63a5b438ce41ac8f342820b`
  (apksigner v2+v3 verified) — updates v0.2.1 in place.
- Logic tests: 89/89.

## What's new

- **Start page:** minimal top bar (search trigger, Homepage, QR), centered
  halftone mark, pill search bar with 1px `#262626` border and focus
  highlight, dense 6-column monogram quick-link grid — 18 shortcuts in an
  even 3 rows, no empty right space.
- **Toolbar:** standardized 5 evenly spaced 48dp buttons (Back, Forward,
  Home, Tabs badge with count, Menu) below a pill address row (site icon,
  PRIVATE badge, refresh/stop), with gesture-inset padding.
- **Menu sheet:** slide-up `#1A1A1A` sheet, 5×2 grid, 2 pages with dots
  and swipe — Settings, Extensions, Add bookmark, Reload, Share, Clear
  data, History, Find in page, Save, Desktop site, New/Private/Close tab,
  Bookmarks, Downloads, Copy link, Open externally, QR scan, Dark web,
  Site controls — Exit + dismiss chevron row. Desktop site now toggles
  per-site on web pages.
- **Tab switcher:** translucent overlay list over the dimmed page,
  monogram rows, active title highlighted, PRIVATE dashed rows, × close,
  centered + new tab, pending-link banner kept.
- **Settings:** flat searchable hierarchy — General, Customization,
  Privacy, Advanced, Scripts, About — pill search, flat 56dp rows with
  muted current-value sublabels. No setting removed.

Theme unchanged: selective monochrome halftone, motif only on
home/About/empty states, never behind page content. Zero dependencies.

## Honest limits (unchanged)

Extension-lite only (userscripts + content-script zips; no Web Store,
background pages, or `chrome.*` APIs). QR via installed scanner intent.
Private-tab clearing best-effort (WebView storage is app-global).
No keys in the browser; signing belongs in Venomeum Wallet.

Credits: muse.ai main builder, gemini.google.com UI/UX, claude.ai auditor.
Via/Kiwi are UX/feature models only — no code or assets copied.
