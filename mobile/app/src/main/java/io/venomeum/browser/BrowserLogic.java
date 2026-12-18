package io.venomeum.browser;

import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.net.URLEncoder;
import java.util.Set;
import java.util.regex.Pattern;

/** Pure, testable logic: URL-vs-search, match patterns, blocklist hosts. */
public final class BrowserLogic {
    private BrowserLogic() {}

    public static String searchUrl(String engine, String query) {
        String q;
        try { q = URLEncoder.encode(query, "UTF-8"); }
        catch (UnsupportedEncodingException e) { q = query; }
        if ("google".equals(engine)) return "https://www.google.com/search?q=" + q;
        if ("bing".equals(engine)) return "https://www.bing.com/search?q=" + q;
        if ("brave".equals(engine)) return "https://search.brave.com/search?q=" + q;
        return "https://duckduckgo.com/?q=" + q; // default
    }

    /** Built-in fallback TLDs used until assets/tlds.txt loads (lazy, v0.4.4). */
    public static final java.util.Set<String> FALLBACK_TLDS =
        new java.util.HashSet<>(java.util.Arrays.asList(
            "com","net","org","io","co","ai","app","dev","me","info","biz","xyz",
            "site","online","store","tech","blog","news","id","uk","us","de","jp",
            "edu","gov","mil","int","onion","local","tv","cc","gg","sh","fm","ly","to"));
    /** True when host's final label is a known TLD (or punycode xn--). */
    public static boolean hasKnownTld(String host, java.util.Set<String> tlds) {
        if (host == null) return false;
        String h = host.trim().toLowerCase();
        int colon = h.lastIndexOf(':');
        if (colon > 0 && h.substring(colon + 1).matches("[0-9]+")) h = h.substring(0, colon);
        int dot = h.lastIndexOf('.');
        if (dot < 0 || dot == h.length() - 1) return false;
        String tld = h.substring(dot + 1);
        if (tld.startsWith("xn--")) return true;
        java.util.Set<String> set = (tlds == null || tlds.isEmpty()) ? FALLBACK_TLDS : tlds;
        return set.contains(tld);
    }
    /** Parse assets/tlds.txt content (one TLD/line, # comments). */
    public static java.util.Set<String> parseTldList(String text) {
        java.util.Set<String> out = new java.util.HashSet<>();
        if (text == null) return out;
        for (String line : text.split("\\n")) {
            String t = line.trim().toLowerCase();
            if (t.startsWith(".")) t = t.substring(1);
            if (!t.isEmpty() && !t.startsWith("#") && t.matches("[a-z0-9-]+")) out.add(t);
        }
        return out;
    }
    /** Turn address-bar text into a URL (or a search URL). */
    public static String normalizeInput(String raw, String engine) {
        return normalizeInput(raw, engine, null);
    }
    /**
     * Smart URL-vs-search (v0.4.4, TLD-aware): "example.com" navigates,
     * "notes.txt" / "hello.worldx" search (unknown TLD), localhost/IP/
     * host:port navigate, spaces always search.
     */
    public static String normalizeInput(String raw, String engine,
            java.util.Set<String> tlds) {
        if (raw == null) return "about:home";
        String s = raw.trim();
        if (s.isEmpty() || s.equals("about:home") || s.equals("venomeum://home")) return "about:home";
        String lower = s.toLowerCase();
        if (lower.startsWith("http://") || lower.startsWith("https://")
                || lower.startsWith("about:") || lower.startsWith("data:")) return s;
        boolean hasSpace = s.contains(" ") || s.contains("\t");
        if (hasSpace) return searchUrl(engine, s);
        String hostPart = s.split("[/?#]")[0];
        boolean ip = hostPart.matches("[0-9]+(\\.[0-9]+){3}(:[0-9]+)?");
        boolean localhost = hostPart.equalsIgnoreCase("localhost")
                || hostPart.toLowerCase().startsWith("localhost:");
        boolean hostShape = hostPart.matches("(?i)[a-z0-9-]+(\\.[a-z0-9-]+)+(:[0-9]+)?");
        boolean looksHost = ip || localhost || (hostShape && hasKnownTld(hostPart, tlds));
        if (!looksHost) return searchUrl(engine, s);
        return "https://" + s;
    }
    /**
     * Inline history autocomplete (v0.4.4): best candidate whose
     * scheme/www-stripped form starts with the typed prefix. Returns the
     * full completion text to show (typed prefix + remainder), or null.
     */
    public static String inlineCompletion(String typed,
            java.util.List<String> candidates) {
        if (typed == null || candidates == null) return null;
        String q = typed.trim().toLowerCase();
        if (q.length() < 2 || q.contains(" ") || q.contains("://")) return null;
        String best = null;
        for (String c : candidates) {
            if (c == null) continue;
            String v = c.trim();
            String stripped = v.replaceFirst("(?i)^https?://", "")
                               .replaceFirst("(?i)^www\\.", "");
            String low = stripped.toLowerCase();
            // URL-like only: titles ("GitHub home") never inline-complete.
            if (stripped.contains(" ") || !stripped.split("[/?#]")[0].contains(".")) continue;
            if (low.startsWith(q) && low.length() > q.length()
                    && (best == null || stripped.length() < best.length()))
                best = stripped;
        }
        return best == null ? null : typed.trim() + best.substring(q.length());
    }
    // ---------- v0.4.4: reader mode ----------
    public static int clampReaderFont(int sp) { return Math.max(14, Math.min(24, sp)); }
    public static int readerWordCount(String text) {
        if (text == null || text.trim().isEmpty()) return 0;
        return text.trim().split("\\s+").length;
    }
    /** Collapse 3+ blank lines / trailing spaces from extracted article text. */
    public static String cleanReaderText(String text) {
        if (text == null) return "";
        String t = text.replace("\r\n", "\n").replaceAll("[ \t]+\n", "\n");
        t = t.replaceAll("\n{3,}", "\n\n").trim();
        return t;
    }
    public static boolean isReaderCandidate(String text) {
        return readerWordCount(text) >= 40;
    }
    public static int readerMinutes(String text) {
        return Math.max(1, (readerWordCount(text) + 199) / 200);
    }
    // ---------- v0.4.4: performance / memory trim ----------
    /** Trim action for ComponentCallbacks2 levels: 0 none, 1 caches, 2 caches+logs. */
    public static int trimAction(int level) {
        if (level >= 80) return 2;       // TRIM_MEMORY_COMPLETE / onLowMemory
        if (level >= 40) return 2;       // BACKGROUND+
        if (level >= 15) return 1;       // RUNNING_LOW / UI_HIDDEN(20)
        return 0;
    }
    public static String coldStartLabel(long ms) {
        if (ms < 0) return "not measured yet";
        return ms + " ms (onCreate → first frame)";
    }
    /** Crypto quick links are built only on demand; label is honest about keys. */
    public static final String CRYPTO_BOUNDARY =
        "No keys live in this browser and it never signs. "
        + "Wallet/dApp links open pages only — signing, if any, happens in Venomeum Wallet.";


    public static String hostOf(String url) {
        try {
            String h = new URI(url).getHost();
            return h == null ? "" : h.toLowerCase();
        } catch (Exception e) { return ""; }
    }

    public static String originOf(String url) {
        try {
            URI u = new URI(url);
            if (u.getScheme() == null || u.getHost() == null) return "";
            return u.getScheme().toLowerCase() + "://" + u.getHost().toLowerCase()
                    + (u.getPort() > 0 ? ":" + u.getPort() : "");
        } catch (Exception e) { return ""; }
    }

    /** True if host or any parent domain is in the blocklist set. */
    public static boolean isBlockedHost(String host, Set<String> blocklist) {
        if (host == null || host.isEmpty() || blocklist == null) return false;
        String h = host.toLowerCase();
        while (true) {
            if (blocklist.contains(h)) return true;
            int dot = h.indexOf('.');
            if (dot < 0) return false;
            h = h.substring(dot + 1);
            if (!h.contains(".")) return blocklist.contains(h);
        }
    }

    /**
     * Chrome match-pattern subset: scheme://host/path where scheme is
     * * (http+https), http or https; host is *, *.domain or exact host;
     * path is a glob where * matches anything. "<all_urls>" supported.
     */
    public static boolean matchPattern(String pattern, String url) {
        if (pattern == null || url == null) return false;
        if (pattern.equals("<all_urls>"))
            return url.startsWith("http://") || url.startsWith("https://");
        int sep = pattern.indexOf("://");
        if (sep < 0) return false;
        String pScheme = pattern.substring(0, sep).toLowerCase();
        String rest = pattern.substring(sep + 3);
        int slash = rest.indexOf('/');
        String pHost = (slash < 0 ? rest : rest.substring(0, slash)).toLowerCase();
        String pPath = slash < 0 ? "/*" : rest.substring(slash);
        URI u;
        try { u = new URI(url); } catch (Exception e) { return false; }
        String scheme = u.getScheme() == null ? "" : u.getScheme().toLowerCase();
        if (pScheme.equals("*")) {
            if (!scheme.equals("http") && !scheme.equals("https")) return false;
        } else if (!pScheme.equals(scheme)) return false;
        String host = u.getHost() == null ? "" : u.getHost().toLowerCase();
        if (pHost.equals("*")) {
            // any host
        } else if (pHost.startsWith("*.")) {
            String domain = pHost.substring(2);
            if (!host.equals(domain) && !host.endsWith("." + domain)) return false;
        } else if (!pHost.equals(host)) return false;
        String path = u.getRawPath() == null || u.getRawPath().isEmpty() ? "/" : u.getRawPath();
        if (u.getRawQuery() != null) path += "?" + u.getRawQuery();
        StringBuilder rb = new StringBuilder("^");
        for (String part : pPath.split("\\*", -1)) {
            if (rb.length() > 1) rb.append(".*");
            rb.append(Pattern.quote(part));
        }
        String regex = rb.append("$").toString();
        return Pattern.matches(regex, path);
    }

    // ---------- v0.2.0: per-site precedence ----------
    /** Per-site override wins over the global default; null = no override. */
    public static boolean resolveSiteSetting(Boolean override, boolean globalDefault) {
        return override != null ? override : globalDefault;
    }

    public static boolean isInternalUrl(String url) {
        if (url == null || url.isEmpty()) return true;
        String u = url.toLowerCase();
        return !(u.startsWith("http://") || u.startsWith("https://"));
    }

    public static String schemeOf(String url) {
        if (url == null) return "";
        int i = url.indexOf(':');
        return i <= 0 ? "" : url.substring(0, i).toLowerCase();
    }

    /** Human label for the site sheet header. */
    public static String siteStatusLabel(String url, boolean customRules) {
        if (isInternalUrl(url)) return "Internal page · Site rules unavailable";
        String scheme = schemeOf(url);
        String base = scheme.equals("https") ? "HTTPS"
            : scheme.equals("http") ? "HTTP (Unencrypted)" : scheme.toUpperCase();
        return base + (customRules ? " · Custom site rules active" : " · Using global defaults");
    }

    // ---------- v0.2.0: tab-limit recovery ----------
    // Tab-limit trigger sources (v0.2.1, spec TabTriggerSource).
    public static final int TAB_SOURCE_NEW_BUTTON = 0;
    public static final int TAB_SOURCE_INTERNAL_LINK = 1;
    public static final int TAB_SOURCE_EXTERNAL_INTENT = 2;

    /** "Open in current tab" is offered only for internal-link triggers with a URL. */
    public static boolean showOpenInCurrent(int source, String url) {
        return source == TAB_SOURCE_INTERNAL_LINK && url != null && !url.isEmpty()
            && !url.equals("about:home");
    }

    public static String tabLimitCancelLabel(int source) {
        return source == TAB_SOURCE_EXTERNAL_INTENT ? "Dismiss link" : "Cancel";
    }

    /**
     * Index of the tab to replace at the 12-tab cap (v0.2.1 eviction
     * priority): oldest non-private BACKGROUND tab first (never current);
     * a private tab is evicted only when ALL tabs are private. -1 if no
     * candidate under that rule.
     */
    public static int oldestReplaceableTab(long[] lastUsed, boolean[] incognito, int currentIdx) {
        boolean allPrivate = lastUsed.length > 0;
        for (boolean p : incognito) if (!p) { allPrivate = false; break; }
        int best = -1;
        for (int i = 0; i < lastUsed.length; i++) {
            if (i == currentIdx) continue;              // background only
            if (incognito[i] && !allPrivate) continue;   // private preserved
            if (best < 0 || lastUsed[i] < lastUsed[best]) best = i;
        }
        return best;
    }

    // ---------- v0.2.0: extension-lite validation ----------
    /** Null if the pattern is in the supported subset, else a plain reason. */
    public static String validateMatchPattern(String pattern) {
        if (pattern == null || pattern.trim().isEmpty()) return "Empty match pattern";
        String p = pattern.trim();
        if (p.equals("<all_urls>")) return null;
        int sep = p.indexOf("://");
        if (sep < 0) return "Match pattern \"" + p + "\" has no scheme (expected e.g. *://*.example.com/*)";
        String scheme = p.substring(0, sep).toLowerCase();
        if (!scheme.equals("*") && !scheme.equals("http") && !scheme.equals("https"))
            return "Match pattern \"" + p + "\" uses unsupported scheme \"" + scheme
                + "\" (only *, http, https, <all_urls>)";
        String rest = p.substring(sep + 3);
        String host = rest.split("/")[0];
        if (host.isEmpty()) return "Match pattern \"" + p + "\" has no host";
        if (host.contains(":"))
            return "Match pattern \"" + p + "\" includes a port, which extension-lite does not support";
        return null;
    }

    /**
     * Validate a parsed extension zip. Returns null when installable, else a
     * specific, user-facing reason (never a bare "failed").
     */
    public static String validateExtensionZip(boolean hasManifest, boolean manifestParses,
            boolean hasContentScripts, int matchCount, int scriptFileCount,
            int missingFileCount, String firstBadPattern) {
        if (!hasManifest) return "No manifest.json found in the zip. Extension-lite needs an unpacked extension zip with manifest.json at its root (or in one top folder).";
        if (!manifestParses) return "manifest.json is not valid JSON, so it cannot be read.";
        if (!hasContentScripts) return "manifest.json has no content_scripts. Background pages, popups and chrome.* APIs are not supported by extension-lite — only content scripts inject into pages.";
        if (matchCount == 0) return "content_scripts declares no matches, so the script would never run on any page.";
        if (firstBadPattern != null) return firstBadPattern;
        if (scriptFileCount == 0 && missingFileCount == 0)
            return "content_scripts lists no js or css files to inject.";
        if (missingFileCount > 0)
            return missingFileCount + " file(s) named in manifest.json are missing from the zip.";
        return null;
    }

    /** Validate userscript source. Null when installable. */
    public static String validateUserscript(String code) {
        if (code == null || code.trim().isEmpty()) return "The file is empty.";
        String trimmed = code.trim();
        if (trimmed.startsWith("{") || trimmed.startsWith("["))
            return "This looks like JSON, not a userscript (.user.js) or extension zip.";
        if (trimmed.startsWith("<"))
            return "This looks like HTML/XML, not a userscript (.user.js) or extension zip.";
        return null;
    }

    // ---------- v0.2.0: find / zoom helpers ----------
    public static String findCountLabel(int activeIndex, int total) {
        if (total <= 0) return "0/0";
        int shown = Math.max(1, Math.min(activeIndex + 1, total));
        return shown + "/" + total;
    }

    public static int clampTextZoom(int pct) {
        return Math.max(85, Math.min(150, pct));
    }

    // ---------- v0.3.0: Via-style UI helpers ----------
    /** One/two-letter monochrome monogram for a shortcut or tab row. */
    public static String monogramFor(String label, String url) {
        String src = label == null ? "" : label.trim();
        if (src.isEmpty() || src.equalsIgnoreCase("Home")) {
            String h = hostOf(url == null ? "" : url);
            if (h.startsWith("www.")) h = h.substring(4);
            src = h;
        }
        StringBuilder letters = new StringBuilder();
        for (String word : src.split("[^A-Za-z0-9]+")) {
            if (!word.isEmpty()) letters.append(Character.toUpperCase(word.charAt(0)));
            if (letters.length() >= 2) break;
        }
        if (letters.length() == 0) return "✌";
        // Single long word: first letter only keeps the circle calm.
        if (letters.length() == 1) return letters.toString();
        return letters.toString();
    }

    /** Settings search: case-insensitive match on label or current value. */
    public static boolean settingsMatches(String query, String label, String value) {
        if (query == null || query.trim().isEmpty()) return true;
        String q = query.trim().toLowerCase();
        return (label != null && label.toLowerCase().contains(q))
            || (value != null && value.toLowerCase().contains(q));
    }

    /** Menu sheet paging: 5x2 grid = 10 actions per page. */
    public static int menuPageCount(int itemCount) {
        if (itemCount <= 0) return 1;
        return (itemCount + 9) / 10;
    }
    public static int menuPageStart(int page) { return Math.max(0, page) * 10; }
    public static int menuPageEnd(int page, int itemCount) {
        return Math.min(itemCount, menuPageStart(page) + 10);
    }

    /** Quick-link grid: 6 columns, rows needed for n shortcuts. */
    public static int quickLinkRows(int count, int columns) {
        if (count <= 0 || columns <= 0) return 0;
        return (count + columns - 1) / columns;
    }
    /** True when the grid fills its last row exactly (no empty right space). */
    public static boolean quickGridEven(int count, int columns) {
        return count > 0 && columns > 0 && count % columns == 0;
    }

    // ---------- v0.4.0: ABP filter engine (subset) ----------
    /**
     * Parse one Adblock Plus style line. Returns {type, value, domain} or
     * null for comments/blank/unsupported. Types: "network" (||host^ or
     * plain host), "exception" (@@||host^), "cosmetic" (##selector,
     * domain##selector), "cosmetic-exception" (domain#@#selector).
     * Unsupported options after $ are stripped for host rules.
     */
    public static String[] parseAbpLine(String raw) {
        if (raw == null) return null;
        String s = raw.trim();
        if (s.isEmpty() || s.startsWith("!") || s.startsWith("[Adblock")) return null;
        boolean exception = s.startsWith("@@");
        if (exception) s = s.substring(2);
        int cosEx = s.indexOf("#@#");
        int cos = s.indexOf("##");
        if (cosEx >= 0) {
            String dom = s.substring(0, cosEx).trim().toLowerCase();
            String sel = s.substring(cosEx + 3).trim();
            if (sel.isEmpty()) return null;
            return new String[]{"cosmetic-exception", sel, dom};
        }
        if (cos >= 0) {
            String dom = s.substring(0, cos).trim().toLowerCase();
            String sel = s.substring(cos + 2).trim();
            if (sel.isEmpty() || sel.contains("{") || sel.contains("}")) return null;
            return new String[]{"cosmetic", sel, dom};
        }
        String rule = s;
        int dollar = rule.indexOf('$');
        if (dollar >= 0) rule = rule.substring(0, dollar);
        String host = null;
        if (rule.startsWith("||")) {
            String rest = rule.substring(2);
            if (rest.startsWith("*.")) rest = rest.substring(2);
            int end = rest.length();
            for (char c : new char[]{'^', '/', '*', ':', '?'}) {
                int i = rest.indexOf(c); if (i >= 0) end = Math.min(end, i);
            }
            host = rest.substring(0, end);
        } else if (rule.matches("(?i)[a-z0-9-]+(\\.[a-z0-9-]+)+\\^?")) {
            host = rule.replace("^", "");
        } else if (rule.startsWith("|http")) {
            host = hostOf(rule.substring(1));
        }
        if (host == null) return null;
        host = host.trim().toLowerCase();
        if (host.startsWith("*.")) host = host.substring(2);
        if (!host.contains(".") || host.contains(" ") || host.contains("*")) return null;
        return new String[]{exception ? "exception" : "network", host, ""};
    }

    /** Cosmetic selectors applying to host (global + matching domain rules). */
    public static java.util.List<String> cosmeticSelectorsFor(String host,
            java.util.List<String[]> cosmeticRules) {
        java.util.List<String> out = new java.util.ArrayList<>();
        java.util.Set<String> excluded = new java.util.HashSet<>();
        if (cosmeticRules == null) return out;
        String h = host == null ? "" : host.toLowerCase();
        for (String[] r : cosmeticRules) {
            if (r == null || r.length < 3) continue;
            boolean domMatch = r[2].isEmpty() || h.equals(r[2]) || h.endsWith("." + r[2]);
            if (!domMatch) continue;
            if (r[0].equals("cosmetic-exception")) excluded.add(r[1]);
            else if (r[0].equals("cosmetic") && !out.contains(r[1])) out.add(r[1]);
        }
        out.removeAll(excluded);
        return out;
    }

    /** CSS hiding rule for selectors; unsafe selectors are dropped. */
    public static String cosmeticCss(java.util.List<String> selectors) {
        StringBuilder sb = new StringBuilder();
        if (selectors != null) for (String sel : selectors) {
            if (sel == null || sel.contains("{") || sel.contains("}")
                    || sel.contains("<") || sel.length() > 300) continue;
            if (sb.length() > 0) sb.append(",");
            sb.append(sel);
        }
        return sb.length() == 0 ? "" : sb + "{display:none!important}";
    }

    public static String validateCustomFilter(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "Filter is empty.";
        if (parseAbpLine(raw) == null)
            return "Unsupported filter. Use ||host^, plain host, ##selector or domain##selector.";
        return null;
    }

    public static String markAsAdFilter(String host, String selector) {
        if (host == null || host.isEmpty() || selector == null || selector.trim().isEmpty())
            return null;
        String sel = selector.trim();
        if (sel.contains("{") || sel.contains("}") || sel.length() > 300) return null;
        return host.toLowerCase() + "##" + sel;
    }

    // ---------- v0.4.0: downloads / resources / network ----------
    public static String downloadStatusLabel(int status) {
        switch (status) {
            case 1: return "Pending";    // STATUS_PENDING
            case 2: return "Running";    // STATUS_RUNNING
            case 4: return "Paused";     // STATUS_PAUSED
            case 8: return "Done";       // STATUS_SUCCESSFUL
            case 16: return "Failed";    // STATUS_FAILED
            default: return "Unknown";
        }
    }
    public static int downloadPercent(long done, long total) {
        if (total <= 0) return -1;
        return (int) Math.max(0, Math.min(100, done * 100 / total));
    }
    public static String formatBytes(long bytes) {
        if (bytes < 0) return "?";
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0);
        if (bytes < 1024L * 1024 * 1024)
            return String.format(java.util.Locale.US, "%.1f MB", bytes / 1048576.0);
        return String.format(java.util.Locale.US, "%.2f GB", bytes / 1073741824.0);
    }
    public static String classifyResource(String url) {
        String u = url == null ? "" : url.toLowerCase().split("[?#]")[0];
        if (u.matches(".*\\.(png|jpe?g|gif|webp|svg|ico|avif)$")) return "image";
        if (u.matches(".*\\.(js|mjs)$")) return "script";
        if (u.endsWith(".css")) return "style";
        if (u.matches(".*\\.(woff2?|ttf|otf|eot)$")) return "font";
        if (u.matches(".*\\.(mp4|webm|mp3|ogg|wav|m4a)$")) return "media";
        if (u.matches(".*\\.(json|xml|txt)$")) return "data";
        if (u.matches(".*\\.(html?|php|aspx?)$") || u.endsWith("/")) return "document";
        return "other";
    }
    /** Data-saver / image-blocking decision for a subresource. */
    public static boolean shouldBlockForData(String url, boolean blockImages,
            boolean dataSaver, boolean isMainFrame) {
        if (isMainFrame) return false;
        String kind = classifyResource(url);
        if (blockImages && kind.equals("image")) return true;
        return dataSaver && (kind.equals("media") || kind.equals("font"));
    }

    // ---------- v0.4.0: gestures ----------
    /** Edge swipe: -1 back, +1 forward, 0 none. startX/width in px. */
    public static int edgeSwipeAction(float startX, float dx, float dy, float width) {
        if (width <= 0 || Math.abs(dx) < 80 || Math.abs(dy) > Math.abs(dx)) return 0;
        if (startX < width * 0.08f && dx > 0) return -1;
        if (startX > width * 0.92f && dx < 0) return 1;
        return 0;
    }
    public static boolean isPullRefresh(float dy, int scrollY) {
        return scrollY <= 0 && dy > 140;
    }
    /** Auto-hide: hide chrome scrolling down past threshold, show scrolling up. */
    public static int autoHideChrome(int scrollY, int lastY, boolean enabled) {
        if (!enabled) return 0; // keep visible
        if (scrollY > lastY + 24 && scrollY > 160) return 1;  // hide
        if (scrollY < lastY - 24 || scrollY <= 40) return -1; // show
        return 0;
    }

    // ---------- v0.4.0: privacy / UA / misc ----------
    public static String uaPreset(String key, String mobileUa) {
        if ("desktop".equals(key))
            return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";
        if ("iphone".equals(key))
            return "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1";
        if ("ipad".equals(key))
            return "Mozilla/5.0 (iPad; CPU OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1";
        if ("tablet".equals(key))
            return "Mozilla/5.0 (Linux; Android 14; SM-X710) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";
        return mobileUa == null ? "" : mobileUa;
    }
    public static boolean popupAllowed(boolean blockPopups, boolean userGesture) {
        return !blockPopups || userGesture;
    }
    public static String searchByImageUrl(String imageUrl) {
        try {
            return "https://lens.google.com/uploadbyurl?url="
                + URLEncoder.encode(imageUrl == null ? "" : imageUrl, "UTF-8");
        } catch (UnsupportedEncodingException e) { return "https://lens.google.com/"; }
    }
    public static String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
    public static String bookmarkHtmlLine(String title, String url, String folder) {
        String t = escapeHtml(title == null || title.isEmpty() ? url : title);
        String f = folder == null || folder.trim().isEmpty() ? "" :
            " data-folder=\"" + escapeHtml(folder.trim()) + "\"";
        return "<DT><A HREF=\"" + escapeHtml(url) + "\"" + f + ">" + t + "</A>";
    }
    /** Extract {title,url,folder} from one Netscape bookmark HTML line. */
    public static String[] parseBookmarkHtmlLine(String line) {
        if (line == null) return null;
        java.util.regex.Matcher m = Pattern.compile(
            "(?i)<A\\s+[^>]*HREF=\"([^\"]+)\"[^>]*>(.*?)</A>").matcher(line);
        if (!m.find()) return null;
        String url = m.group(1).replace("&amp;", "&");
        String title = m.group(2).replaceAll("<[^>]+>", "").trim();
        java.util.regex.Matcher f = Pattern.compile(
            "(?i)data-folder=\"([^\"]*)\"").matcher(line);
        String folder = f.find() ? f.group(1) : "";
        if (!(url.startsWith("http://") || url.startsWith("https://"))) return null;
        return new String[]{title.isEmpty() ? url : title, url, folder};
    }
    public static boolean looksLikeBackupJson(String text) {
        if (text == null) return false;
        String s = text.trim();
        return s.startsWith("{") && s.contains("\"venomeum_backup\"");
    }
    public static String shortcutId(String url) {
        String h = hostOf(url == null ? "" : url);
        String id = (h.isEmpty() ? "page" : h).replaceAll("[^a-z0-9]+", "-");
        return "vmh-" + id;
    }
    // ---------- v0.4.1 ----------
    /** VMH_ prompt bridge trust: prompt URL must share origin with tab main frame. */
    public static boolean isTrustedPromptUrl(String promptUrl, String tabUrl) {
        String a = originOf(promptUrl == null ? "" : promptUrl);
        String b = originOf(tabUrl == null ? "" : tabUrl);
        return !a.isEmpty() && a.equals(b);
    }
    public static String translateUrl(String url, String lang) {
        String tl = lang == null || lang.trim().isEmpty() ? "en" : lang.trim();
        try {
            return "https://translate.google.com/translate?sl=auto&tl="
                + URLEncoder.encode(tl, "UTF-8") + "&u="
                + URLEncoder.encode(url == null ? "" : url, "UTF-8");
        } catch (UnsupportedEncodingException e) { return "https://translate.google.com/"; }
    }
    /** Night-filter overlay alpha: 0-60% setting -> 0..0.35 alpha. */
    public static float nightFilterAlpha(int pct) {
        int c = Math.max(0, Math.min(60, pct));
        return c / 60f * 0.35f;
    }
    public static String certSummary(String issuedTo, String issuedBy,
            String validFrom, String validTo) {
        return "Issued to: " + (issuedTo == null || issuedTo.isEmpty() ? "(unknown)" : issuedTo)
            + "\nIssued by: " + (issuedBy == null || issuedBy.isEmpty() ? "(unknown)" : issuedBy)
            + "\nValid from: " + (validFrom == null ? "?" : validFrom)
            + "\nValid until: " + (validTo == null ? "?" : validTo);
    }

    // v0.4.2 popup polish + settings back-stack
    public static int engineIndex(String key) {
        if ("google".equals(key)) return 1;
        if ("bing".equals(key)) return 2;
        if ("brave".equals(key)) return 3;
        return 0; // duckduckgo default / unknown
    }
    /** SslError primary error codes (android.net.http.SslError constants). */
    public static String sslErrorLabel(int code) {
        switch (code) {
            case 0: return "certificate is not yet valid (check device clock)";
            case 1: return "certificate has expired";
            case 2: return "certificate does not match this hostname";
            case 3: return "certificate authority is not trusted";
            case 4: return "certificate date is invalid";
            case 5: return "certificate is invalid";
            default: return "unknown certificate error";
        }
    }
    /** Settings back: pop a frame when nested, dismiss only at root. */
    public static boolean settingsBackPops(int stackDepth) { return stackDepth > 1; }

    // ---------- v0.4.3: per-site expansion / suggestions / toolbar / gestures ----------
    public static final String[] SITE_KINDS = {"js","desktop","adblock","cookies",
        "third_cookies","popups","images","wifi_images","force_zoom","force_dark",
        "night","location","external_apps"};
    public static boolean isSiteKind(String k) {
        if (k == null) return false;
        for (String x : SITE_KINDS) if (x.equals(k)) return true;
        return false;
    }
    /** Wi-Fi-only images: load only on unmetered/Wi-Fi; unknown network = block. */
    public static boolean imagesAllowed(boolean allowImages, boolean wifiOnly,
            boolean onWifiOrEthernet) {
        return allowImages && (!wifiOnly || onWifiOrEthernet);
    }
    public static String suggestionUrl(String engine, String query) {
        String q;
        try { q = URLEncoder.encode(query == null ? "" : query, "UTF-8"); }
        catch (UnsupportedEncodingException e) { q = query == null ? "" : query; }
        if ("google".equals(engine))
            return "https://suggestqueries.google.com/complete/search?client=firefox&q=" + q;
        if ("bing".equals(engine)) return "https://api.bing.com/osjson.aspx?query=" + q;
        if ("brave".equals(engine)) return "https://search.brave.com/api/suggest?q=" + q;
        return "https://duckduckgo.com/ac/?q=" + q + "&type=list";
    }
    /** Parse DDG [{phrase}], Google/Bing/Brave [query,[...]] suggestion JSON (no org.json dependency in logic). */
    public static java.util.List<String> parseSuggestions(String json, int max) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (json == null || max <= 0) return out;
        String s = json.trim();
        java.util.regex.Matcher phrase = Pattern.compile("\"phrase\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"").matcher(s);
        while (phrase.find() && out.size() < max) {
            String v = unescapeJson(phrase.group(1)).trim();
            if (!v.isEmpty() && !out.contains(v)) out.add(v);
        }
        if (!out.isEmpty()) return out;
        // Nested array form: ["query",["s1","s2"],...] — collect strings after first.
        java.util.regex.Matcher strs = Pattern.compile("\"((?:\\\\.|[^\"\\\\])*)\"").matcher(s);
        boolean first = true;
        while (strs.find() && out.size() < max) {
            String v = unescapeJson(strs.group(1)).trim();
            if (first) { first = false; continue; }
            if (!v.isEmpty() && !out.contains(v) && !v.startsWith("http")) out.add(v);
        }
        return out;
    }
    static String unescapeJson(String s) {
        return s.replace("\\\"", "\"").replace("\\/", "/")
            .replace("\\n", " ").replace("\\\\", "\\");
    }
    /** Offline suggestions from history/bookmark titles+urls, prefix/contains ranked. */
    public static java.util.List<String> offlineSuggestions(String query,
            java.util.List<String> candidates, int max) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (query == null || candidates == null || max <= 0) return out;
        String q = query.trim().toLowerCase();
        if (q.length() < 2) return out;
        for (int pass = 0; pass < 2 && out.size() < max; pass++) {
            for (String c : candidates) {
                if (c == null || c.trim().isEmpty() || out.contains(c.trim())) continue;
                String lc = c.trim().toLowerCase();
                boolean hit = pass == 0 ? lc.startsWith(q) : lc.contains(q);
                if (hit) { out.add(c.trim()); if (out.size() >= max) break; }
            }
        }
        return out;
    }
    public static java.util.List<String> mergeSuggestions(java.util.List<String> a,
            java.util.List<String> b, int max) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (java.util.List<String> src : new java.util.List[]{a, b}) {
            if (src == null) continue;
            for (String v : src) {
                if (v == null || v.trim().isEmpty()) continue;
                boolean dup = false;
                for (String o : out) if (o.equalsIgnoreCase(v.trim())) { dup = true; break; }
                if (!dup) out.add(v.trim());
                if (out.size() >= max) return out;
            }
        }
        return out;
    }
    public static final String[] TOOLBAR_BUTTONS = {"back","forward","home","tabs","menu"};
    /** Validate/normalize toolbar order CSV: known buttons once, missing appended. */
    public static java.util.List<String> toolbarOrder(String csv) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (csv != null) for (String part : csv.split(",")) {
            String k = part.trim().toLowerCase();
            for (String b : TOOLBAR_BUTTONS)
                if (b.equals(k) && !out.contains(k)) out.add(k);
        }
        for (String b : TOOLBAR_BUTTONS) if (!out.contains(b)) out.add(b);
        return out;
    }
    public static String toolbarOrderCsv(java.util.List<String> order) {
        return String.join(",", toolbarOrder(String.join(",", order == null
            ? java.util.Collections.emptyList() : order)));
    }
    public static java.util.List<String> moveToolbarButton(java.util.List<String> order,
            String key, int delta) {
        java.util.List<String> out = toolbarOrder(order == null ? "" : String.join(",", order));
        int i = out.indexOf(key);
        if (i < 0) return out;
        int j = Math.max(0, Math.min(out.size() - 1, i + delta));
        out.remove(i); out.add(j, key);
        return out;
    }
    /** Parse #RRGGBB / #AARRGGBB theme-color; -1 when invalid. */
    public static int parseThemeColor(String css) {
        if (css == null) return -1;
        String s = css.trim();
        if (!s.matches("#[0-9a-fA-F]{6}([0-9a-fA-F]{2})?")) return -1;
        try {
            long v = Long.parseLong(s.substring(1), 16);
            return s.length() == 7 ? (int) (0xFF000000L | v) : (int) v;
        } catch (Exception e) { return -1; }
    }
    /** Relative luminance 0..1 for adaptive chrome text choice. */
    public static double luminance(int argb) {
        double r = ((argb >> 16) & 0xFF) / 255.0;
        double g = ((argb >> 8) & 0xFF) / 255.0;
        double b = (argb & 0xFF) / 255.0;
        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
    }
    public static final String[] GESTURE_ACTIONS = {"back","forward","refresh","home",
        "tabs","menu","top","bottom","none"};
    public static boolean isGestureAction(String a) {
        if (a == null) return false;
        for (String x : GESTURE_ACTIONS) if (x.equals(a)) return true;
        return false;
    }
    public static String gestureActionOr(String a, String fallback) {
        return isGestureAction(a) ? a : fallback;
    }
    /** Session restore: private tabs are never persisted/restored. */
    public static java.util.List<String> sessionUrlsToSave(java.util.List<String> urls,
            java.util.List<Boolean> incognito) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (urls == null) return out;
        for (int i = 0; i < urls.size(); i++) {
            boolean priv = incognito != null && i < incognito.size()
                && Boolean.TRUE.equals(incognito.get(i));
            if (!priv && urls.get(i) != null) out.add(urls.get(i));
        }
        return out;
    }
    public static String webViewHealthLabel(String pkg, String version) {
        if (pkg == null || pkg.isEmpty())
            return "WebView provider not found — update Android System WebView / Chrome";
        String base = pkg + (version == null || version.isEmpty() ? "" : " " + version);
        if (isWebViewOutdated(version))
            return base + " · UPDATE NEEDED (fixed in " + WEBVIEW_FIXED_VERSION + ")";
        return base + " · OK";
    }

    // ---------- v0.4.7: outdated WebView warning + content-access audit ----------
    /** First Android System WebView version fixing the use-after-free flaw. */
    public static final String WEBVIEW_FIXED_VERSION = "159.0.8154.58";
    /**
     * Content-access audit outcome (Android 18 opt-in default): every
     * setting is explicit in code, never left to a platform default.
     * File + content access stay ON only because the browser must open
     * local HTML/text files handed to it via file:// and content://
     * intents (manifest intent filters). The dangerous escalations stay
     * OFF: a file:// page may not read other files, and no page gets
     * universal cross-origin file access. Cleartext stays allowed at
     * manifest level because a browser must load http:// sites the user
     * explicitly navigates to; mixed content inside https pages is
     * still NEVER_ALLOW in MainActivity.
     */
    public static final boolean ALLOW_FILE_ACCESS = true;
    public static final boolean ALLOW_CONTENT_ACCESS = true;
    public static final boolean ALLOW_FILE_ACCESS_FROM_FILE_URLS = false;
    public static final boolean ALLOW_UNIVERSAL_ACCESS_FROM_FILE_URLS = false;
    public static final String CONTENT_ACCESS_AUDIT =
        "File/content access explicit ON for local file intents; "
        + "file-to-file and universal file access explicit OFF; "
        + "cleartext allowed only for user-navigated http sites, "
        + "mixed content never allowed.";

    /** Numeric dotted-version compare; null if either side unparseable. */
    public static Integer compareVersions(String a, String b) {
        long[] x = parseVersion(a), y = parseVersion(b);
        if (x == null || y == null) return null;
        int n = Math.max(x.length, y.length);
        for (int i = 0; i < n; i++) {
            long xi = i < x.length ? x[i] : 0, yi = i < y.length ? y[i] : 0;
            if (xi != yi) return xi < yi ? -1 : 1;
        }
        return 0;
    }
    static long[] parseVersion(String v) {
        if (v == null) return null;
        String t = v.trim();
        // Keep the leading dotted-numeric part; ignore suffixes like
        // "-beta" or build metadata after '+'.
        int end = 0;
        while (end < t.length()
                && (Character.isDigit(t.charAt(end)) || t.charAt(end) == '.')) end++;
        if (end == 0) return null;
        String[] parts = t.substring(0, end).split("\\.");
        long[] out = new long[parts.length];
        for (int i = 0; i < parts.length; i++) {
            if (parts[i].isEmpty()) return null;
            try { out[i] = Long.parseLong(parts[i]); }
            catch (NumberFormatException e) { return null; }
        }
        return out;
    }
    /** True only when version is known AND below the fixed version. */
    public static boolean isWebViewOutdated(String version) {
        Integer c = compareVersions(version, WEBVIEW_FIXED_VERSION);
        return c != null && c < 0;
    }
    /** Warning text, or null when no warning should show. */
    public static String webViewWarningText(String pkg, String version) {
        if (!isWebViewOutdated(version)) return null;
        String name = (pkg != null && pkg.contains("chrome"))
            ? "Chrome / Android System WebView" : "Android System WebView";
        return "⚠ Update " + name + ": version " + version
            + " is below " + WEBVIEW_FIXED_VERSION
            + ", which fixes a use-after-free security flaw. "
            + "Browsing still works, but update as soon as you can.";
    }
    /** Play Store deep link for the current WebView provider package. */
    public static String webViewUpdateMarketUrl(String pkg) {
        return "market://details?id=" + webViewProviderPackage(pkg);
    }
    public static String webViewUpdateHttpsUrl(String pkg) {
        return "https://play.google.com/store/apps/details?id="
            + webViewProviderPackage(pkg);
    }
    static String webViewProviderPackage(String pkg) {
        if (pkg != null && pkg.matches("[A-Za-z0-9_.]+")) return pkg;
        return "com.google.android.webview";
    }
    /** Show warning unless dismissed this session or snoozed (remind-later). */
    public static boolean shouldShowWebViewWarning(String version,
            boolean dismissedThisSession, long remindAfterMs, long nowMs) {
        return isWebViewOutdated(version) && !dismissedThisSession
            && nowMs >= remindAfterMs;
    }

    // ---------- v0.4.5 Route A: Web Store import for extension-lite ----------
    public static boolean isExtensionId(String id) {
        return id != null && id.matches("[a-p]{32}");
    }
    /** Extract extension ID from a Chrome Web Store detail URL, else null. */
    public static String webStoreExtensionId(String url) {
        if (url == null) return null;
        java.util.regex.Matcher m = Pattern.compile(
            "(?i)^https://(chromewebstore\\.google\\.com/detail|chrome\\.google\\.com/webstore/detail)/([^?#]+)")
            .matcher(url.trim());
        if (!m.find()) return null;
        String[] parts = m.group(2).split("/");
        for (int i = parts.length - 1; i >= 0; i--)
            if (isExtensionId(parts[i].toLowerCase())) return parts[i].toLowerCase();
        return null;
    }
    /**
     * CRX download via Google's update endpoint. HONEST: this is not a
     * supported public API; store terms may restrict it (warned in UI/README).
     */
    public static String crxDownloadUrl(String id) {
        if (!isExtensionId(id)) return null;
        return "https://clients2.google.com/service/update2/crx?response=redirect"
            + "&prodversion=126.0.0.0&acceptformat=crx2,crx3&x=id%3D" + id
            + "%26installsource%3Dondemand%26uc";
    }
    /** Extension ID from a public key: SHA-256, first 16 bytes, nibbles a-p. */
    public static String extensionIdFromPublicKey(byte[] pub) {
        if (pub == null || pub.length == 0) return null;
        try {
            byte[] h = java.security.MessageDigest.getInstance("SHA-256").digest(pub);
            StringBuilder sb = new StringBuilder(32);
            for (int i = 0; i < 16; i++) {
                sb.append((char) ('a' + ((h[i] >> 4) & 0xF)));
                sb.append((char) ('a' + (h[i] & 0xF)));
            }
            return sb.toString();
        } catch (Exception e) { return null; }
    }
    static long le32(byte[] b, int off) {
        return (b[off] & 0xFFL) | ((b[off+1] & 0xFFL) << 8)
            | ((b[off+2] & 0xFFL) << 16) | ((b[off+3] & 0xFFL) << 24);
    }
    /** Offset of the ZIP payload inside a CRX2/CRX3 file; -1 if not a CRX. */
    public static int crxZipOffset(byte[] b) {
        if (b == null || b.length < 16) return -1;
        if (!(b[0]=='C' && b[1]=='r' && b[2]=='2' && b[3]=='4')) return -1;
        long version = le32(b, 4);
        if (version == 3) {
            long headerLen = le32(b, 8);
            long off = 12 + headerLen;
            return (off > 12 && off < b.length) ? (int) off : -1;
        }
        if (version == 2) {
            long off = 16 + le32(b, 8) + le32(b, 12);
            return (off > 16 && off < b.length) ? (int) off : -1;
        }
        return -1;
    }
    // Minimal protobuf scan: collect length-delimited fields by number.
    static java.util.List<byte[]> protoFields(byte[] b, int start, int end, int want) {
        java.util.List<byte[]> out = new java.util.ArrayList<>();
        int i = start;
        while (i < end) {
            long[] tag = readVarint(b, i, end); if (tag == null) break;
            i = (int) tag[1];
            int field = (int) (tag[0] >>> 3); int wire = (int) (tag[0] & 7);
            if (wire == 2) {
                long[] len = readVarint(b, i, end); if (len == null) break;
                i = (int) len[1];
                if (len[0] < 0 || i + len[0] > end) break;
                if (field == want) out.add(java.util.Arrays.copyOfRange(b, i, i + (int) len[0]));
                i += (int) len[0];
            } else if (wire == 0) {
                long[] v = readVarint(b, i, end); if (v == null) break;
                i = (int) v[1];
            } else if (wire == 5) i += 4;
            else if (wire == 1) i += 8;
            else break;
        }
        return out;
    }
    static long[] readVarint(byte[] b, int i, int end) {
        long v = 0; int shift = 0;
        while (i < end && shift < 64) {
            int x = b[i++] & 0xFF;
            v |= (long) (x & 0x7F) << shift;
            if ((x & 0x80) == 0) return new long[]{v, i};
            shift += 7;
        }
        return null;
    }
    /**
     * Embedded extension ID from a CRX header: CRX3 signed_header_data
     * (field 10000 -> SignedData.crx_id field 1, 16 bytes -> a-p), or a
     * CRX3 proof public key (fields 2/3 -> field 1), or the CRX2 public
     * key. Null when no ID can be derived. NOTE: this verifies the ID
     * matches the header/key; full CRX3 signature-chain verification is
     * not performed (stated honestly in UI/README).
     */
    public static String crxEmbeddedId(byte[] b) {
        int zip = crxZipOffset(b);
        if (zip < 0) return null;
        long version = le32(b, 4);
        if (version == 2) {
            int pubLen = (int) le32(b, 8);
            if (16 + pubLen > b.length) return null;
            return extensionIdFromPublicKey(
                java.util.Arrays.copyOfRange(b, 16, 16 + pubLen));
        }
        int headerEnd = zip;
        for (byte[] signed : protoFields(b, 12, headerEnd, 10000)) {
            for (byte[] idBytes : protoFields(signed, 0, signed.length, 1)) {
                if (idBytes.length == 16) {
                    StringBuilder sb = new StringBuilder(32);
                    for (byte x : idBytes) {
                        sb.append((char) ('a' + ((x >> 4) & 0xF)));
                        sb.append((char) ('a' + (x & 0xF)));
                    }
                    return sb.toString();
                }
            }
        }
        for (int proofField : new int[]{2, 3}) {
            for (byte[] proof : protoFields(b, 12, headerEnd, proofField)) {
                for (byte[] pub : protoFields(proof, 0, proof.length, 1)) {
                    String id = extensionIdFromPublicKey(pub);
                    if (id != null) return id;
                }
            }
        }
        return null;
    }
    /** Null when CRX is well-formed and (if expected given) ID matches. */
    public static String verifyCrx(byte[] b, String expectedId) {
        if (crxZipOffset(b) < 0) return "Not a valid CRX2/CRX3 file.";
        String embedded = crxEmbeddedId(b);
        if (embedded == null) return "CRX header has no verifiable extension ID.";
        if (expectedId != null && !embedded.equals(expectedId))
            return "CRX ID mismatch: file is " + embedded + ", expected " + expectedId + ".";
        return null;
    }
    public static final String[] UNSUPPORTED_PERMISSIONS = {
        "webRequest","webRequestBlocking","declarativeNetRequest",
        "declarativeNetRequestWithHostAccess","nativeMessaging","tabs",
        "cookies","history","bookmarks","downloads","debugger","proxy",
        "management","identity","browsingData","sessions","topSites",
        "webNavigation","contextMenus","notifications","alarms","offscreen",
        "sidePanel","tabCapture","desktopCapture","gcm","tts","wallpaper"};
    /** Reject reasons from manifest JSON text (string scan, no JSON lib). */
    public static java.util.List<String> manifestRejectReasons(String manifest) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (manifest == null) { out.add("manifest.json missing"); return out; }
        String m = manifest.replaceAll("\\s+", " ");
        if (Pattern.compile("\"background\"\\s*:").matcher(m).find())
            out.add("background page/script (no background context in WebView)");
        if (Pattern.compile("\"service_worker\"\\s*:").matcher(m).find())
            out.add("MV3 service_worker background (unsupported)");
        if (!Pattern.compile("\"content_scripts\"\\s*:").matcher(m).find())
            out.add("no content_scripts (nothing extension-lite can run)");
        for (String perm : UNSUPPORTED_PERMISSIONS)
            if (m.contains("\"" + perm + "\""))
                out.add("permission \"" + perm + "\" (chrome." + perm + " unsupported)");
        return out;
    }
    /** Unsupported chrome.* APIs used by content-script code. */
    public static java.util.List<String> unsupportedChromeApis(String code) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (code == null) return out;
        java.util.regex.Matcher m = Pattern.compile(
            "chrome\\.(tabs|webRequest|cookies|history|bookmarks|downloads|"
            + "contextMenus|notifications|alarms|identity|management|proxy|"
            + "debugger|nativeMessaging|declarativeNetRequest|browsingData|"
            + "scripting|action|browserAction|pageAction|sidePanel|offscreen)\\b")
            .matcher(code);
        while (m.find()) {
            String api = "chrome." + m.group(1);
            if (!out.contains(api)) out.add(api);
        }
        if (Pattern.compile("chrome\\.runtime\\.(sendMessage|connect|onMessage|onConnect)\\b")
                .matcher(code).find())
            out.add("chrome.runtime messaging (no background page to talk to)");
        if (Pattern.compile("chrome\\.storage\\.(managed|session)\\b").matcher(code).find())
            out.add("chrome.storage.managed/session (only local/sync shimmed)");
        return out;
    }
    /** Wallet/password extensions must never run in page context. */
    public static boolean isSensitiveExtension(String name, String manifest) {
        String hay = ((name == null ? "" : name) + " "
            + (manifest == null ? "" : manifest)).toLowerCase();
        String[] words = {"wallet","password","metamask","phantom","seed phrase",
            "private key","authenticator","1password","bitwarden","lastpass",
            "keepass","crypto signer","keystore"};
        for (String w : words) if (hay.contains(w)) return true;
        return false;
    }
    /** Crypto Hub: {category, label, url}. Grouped by category, in order. */
    public static final String[][] CRYPTO_HUB = {
        {"Research", "DefiLlama", "https://defillama.com/"},
        {"Research", "CoinGecko", "https://www.coingecko.com/"},
        {"Research", "Etherscan", "https://etherscan.io/"},
        {"Research", "Solscan", "https://solscan.io/"},
        {"Bitcoin", "mempool.space", "https://mempool.space/"},
        {"Bitcoin", "Blockstream explorer", "https://blockstream.info/"},
        {"Bitcoin", "BIPs", "https://github.com/bitcoin/bips"},
        {"Bitcoin", "Bitcoin Optech", "https://bitcoinops.org/"},
        {"Bitcoin", "Puzzle transaction list", "https://privatekeys.pw/puzzles/bitcoin-puzzle-tx"},
        {"DYOR and safety", "Revoke approvals", "https://revoke.cash/"},
        {"DYOR and safety", "Chainabuse scam reports", "https://www.chainabuse.com/"},
        {"DYOR and safety", "Token Sniffer", "https://tokensniffer.com/"},
        {"DYOR and safety", "Honeypot check", "https://honeypot.is/"},
        {"Airdrops and giveaways", "DefiLlama airdrops", "https://defillama.com/airdrops"},
        {"Airdrops and giveaways", "airdrops.io (unvetted listings)", "https://airdrops.io/"},
        {"Testnets and faucets", "Testnet4 explorer", "https://mempool.space/testnet4"},
        {"Testnets and faucets", "Signet faucet", "https://signetfaucet.com/"},
        {"Testnets and faucets", "Circle faucet", "https://faucet.circle.com/"},
        {"Testnets and faucets", "Google Cloud faucet", "https://cloud.google.com/application/web3/faucet"},
        {"Bounties", "Immunefi", "https://immunefi.com/"},
        {"Bounties", "HackerOne", "https://hackerone.com/"},
        {"Bounties", "Superteam Earn", "https://superteam.fun/earn"},
        {"Bounties", "Code4rena", "https://code4rena.com/"},
    };
    /** Testnet faucets: {network, label, url}. Test coins have no market value. */
    public static final String[][] FAUCETS = {
        {"Multichain", "Triangle", "https://faucet.triangleplatform.com/"},
        {"Multichain", "Chainlink", "https://faucets.chain.link/"},
        {"Multichain", "QuickNode", "https://faucet.quicknode.com/"},
        {"Multichain", "Alchemy", "https://www.alchemy.com/faucets"},
        {"Multichain", "L2 Faucet", "https://www.l2faucet.com/"},
        {"Multichain", "Circle test USDC / EURC", "https://faucet.circle.com/"},
        {"Directory", "Faucet status list", "https://testnetfaucets.dev/"},
        {"Ethereum Sepolia ETH", "pk910 mining faucet", "https://sepolia-faucet.pk910.de/"},
        {"Ethereum Hoodi ETH", "pk910 mining faucet", "https://hoodi-faucet.pk910.de/"},
        {"Base Sepolia ETH", "Coinbase Developer Platform", "https://portal.cdp.coinbase.com/products/faucet"},
        {"Optimism and Superchain ETH", "Optimism console", "https://console.optimism.io/faucet"},
        {"Polygon Amoy POL", "Polygon", "https://faucet.polygon.technology/"},
        {"BNB testnet tBNB", "BNB Chain", "https://www.bnbchain.org/en/testnet-faucet"},
        {"Avalanche Fuji AVAX", "Core", "https://core.app/tools/testnet-faucet/"},
        {"Monad testnet MON", "Monad", "https://faucet.monad.xyz/"},
        {"Solana devnet SOL", "Solana", "https://faucet.solana.com/"},
        {"Sui testnet SUI", "Sui", "https://faucet.sui.io/"},
        {"Aptos testnet APT", "Aptos", "https://aptos.dev/network/faucet"},
        {"Bitcoin signet sBTC", "Signet faucet", "https://signetfaucet.com/"},
        {"XRP Ledger test XRP", "XRPL", "https://xrpl.org/resources/dev-tools/xrp-faucets"},
        {"Cardano testnet tADA", "Cardano docs", "https://docs.cardano.org/cardano-testnets/tools/faucet"},
        {"TRON Nile TRX", "Nile", "https://nileex.io/join/getJoinPage"},
    };
    /** Case-insensitive match on network or label; blank matches all. */
    public static boolean faucetMatches(String[] f, String q) {
        if (q == null || q.trim().isEmpty()) return true;
        return (f[0] + " " + f[1]).toLowerCase(java.util.Locale.ROOT)
            .contains(q.trim().toLowerCase(java.util.Locale.ROOT));
    }
    public static final String HUB_WARNING =
        "A listing is not an endorsement. Real airdrops and giveaways never "
        + "ask for your seed phrase or private key, or for you to send coins first.";
    public static final String[] TRACK_STATUS = {"To do", "Doing", "Done", "Claimed", "Avoid"};
    public static String nextTrackStatus(String s) {
        for (int i = 0; i < TRACK_STATUS.length; i++)
            if (TRACK_STATUS[i].equals(s)) return TRACK_STATUS[(i + 1) % TRACK_STATUS.length];
        return TRACK_STATUS[0];
    }
    /** DYOR web search for a project name or contract address; null if blank. */
    public static String dyorSearchUrl(String q) {
        if (q == null || q.trim().isEmpty()) return null;
        try {
            return "https://duckduckgo.com/?q="
                + java.net.URLEncoder.encode(q.trim() + " scam OR audit OR exploit", "UTF-8");
        } catch (java.io.UnsupportedEncodingException e) { return null; }
    }
    public static final String WEB_STORE_TERMS_WARNING =
        "Downloads use Google's update endpoint, which is not a supported "
        + "public API — Chrome Web Store terms may restrict this. "
        + "Only simple content-script extensions can run; background pages "
        + "and most chrome.* APIs are unsupported. Never install wallet or "
        + "password-manager extensions here: scripts run in page context.";
}
