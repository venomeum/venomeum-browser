# Venomeum Browser v0.4.7 — WebView security update

Warns inside the app when Android System WebView is below **159.0.8154.58**,
the version fixing a use-after-free security flaw: home banner + startup
dialog + Settings → Advanced/About status. **Update now** opens the Play
Store page for your WebView provider (https fallback), **Remind later**
snoozes 24 hours, **Dismiss** hides it for the session. Browsing is never
blocked, and the warning stays quiet at/above the fixed version or when
the version cannot be read.

Content-access audit against Android 18's opt-in default: all settings are
explicit in code. File + content access stay ON only for local HTML/text
opened via `file://`/`content://` intents; file-to-file access and
universal cross-origin file access are explicit OFF. Cleartext is allowed
only for `http://` sites you navigate to; mixed content in https pages is
never allowed. No feature removed, no new permissions.

APK 238,884 bytes, versionCode 13, same signer. Tests 317/317.
Prior paused Crypto Hub expansion scope is not in this release — this is
the focused security update.

Credits: muse.ai — main builder · gemini.google.com — UI/UX · grok.com — UI/UX · claude.ai — auditor.
