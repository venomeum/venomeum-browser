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
}
