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

    /** Turn address-bar text into a URL (or a search URL). */
    public static String normalizeInput(String raw, String engine) {
        if (raw == null) return "about:home";
        String s = raw.trim();
        if (s.isEmpty() || s.equals("about:home") || s.equals("venomeum://home")) return "about:home";
        String lower = s.toLowerCase();
        if (lower.startsWith("http://") || lower.startsWith("https://")
                || lower.startsWith("about:") || lower.startsWith("data:")) return s;
        boolean hasSpace = s.contains(" ") || s.contains("\t");
        String hostPart = s.split("[/?#]")[0];
        boolean looksHost = hostPart.equals("localhost") || hostPart.startsWith("localhost:")
                || hostPart.matches("(?i)[a-z0-9-]+(\\.[a-z0-9-]+)+(:[0-9]+)?")
                || hostPart.matches("[0-9]+(\\.[0-9]+){3}(:[0-9]+)?");
        if (hasSpace || !looksHost) return searchUrl(engine, s);
        return "https://" + s;
    }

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
}
