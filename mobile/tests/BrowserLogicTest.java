import io.venomeum.browser.BrowserLogic;
import java.util.*;

public class BrowserLogicTest {
    static int pass = 0, fail = 0;
    static void eq(String name, Object got, Object want) {
        if (Objects.equals(got, want)) pass++;
        else { fail++; System.out.println("FAIL " + name + ": got=" + got + " want=" + want); }
    }
    public static void main(String[] args) {
        // URL vs search
        eq("domain", BrowserLogic.normalizeInput("example.com", "duckduckgo"), "https://example.com");
        eq("domain path", BrowserLogic.normalizeInput("example.com/a?b=1", "duckduckgo"), "https://example.com/a?b=1");
        eq("https kept", BrowserLogic.normalizeInput("https://x.io/y", "duckduckgo"), "https://x.io/y");
        eq("http kept", BrowserLogic.normalizeInput("http://x.io", "duckduckgo"), "http://x.io");
        eq("search words", BrowserLogic.normalizeInput("hello world", "duckduckgo"), "https://duckduckgo.com/?q=hello+world");
        eq("search word", BrowserLogic.normalizeInput("venomeum", "google"), "https://www.google.com/search?q=venomeum");
        eq("localhost", BrowserLogic.normalizeInput("localhost:8080/a", "duckduckgo"), "https://localhost:8080/a");
        eq("ip", BrowserLogic.normalizeInput("192.168.1.1/admin", "duckduckgo"), "https://192.168.1.1/admin");
        eq("home", BrowserLogic.normalizeInput("", "duckduckgo"), "about:home");
        eq("bing", BrowserLogic.normalizeInput("test query", "bing"), "https://www.bing.com/search?q=test+query");
        eq("brave", BrowserLogic.normalizeInput("test query", "brave"), "https://search.brave.com/search?q=test+query");
        // match patterns
        eq("match wild sub", BrowserLogic.matchPattern("*://*.example.com/*", "https://www.example.com/a"), true);
        eq("match bare", BrowserLogic.matchPattern("*://*.example.com/*", "https://example.com/a"), true);
        eq("match no", BrowserLogic.matchPattern("*://*.example.com/*", "https://other.com/a"), false);
        eq("match exact", BrowserLogic.matchPattern("https://example.com/foo*", "https://example.com/foobar"), true);
        eq("match scheme no", BrowserLogic.matchPattern("https://example.com/*", "http://example.com/"), false);
        eq("match all urls", BrowserLogic.matchPattern("<all_urls>", "https://anything.io/x"), true);
        eq("match all host", BrowserLogic.matchPattern("*://*/*", "http://a.b/c"), true);
        eq("match path no", BrowserLogic.matchPattern("*://example.com/foo/*", "https://example.com/bar/"), false);
        // blocklist
        Set<String> bl = new HashSet<>(Arrays.asList("doubleclick.net", "ads.example.com"));
        eq("blocked exact", BrowserLogic.isBlockedHost("doubleclick.net", bl), true);
        eq("blocked sub", BrowserLogic.isBlockedHost("pagead.doubleclick.net", bl), true);
        eq("not blocked parent", BrowserLogic.isBlockedHost("example.com", bl), false);
        eq("blocked sub2", BrowserLogic.isBlockedHost("x.ads.example.com", bl), true);
        eq("not blocked lookalike", BrowserLogic.isBlockedHost("notdoubleclick.net", bl), false);
        eq("origin", BrowserLogic.originOf("https://Example.com:8443/a"), "https://example.com:8443");
        // per-site precedence (v0.2.0)
        eq("override wins on", BrowserLogic.resolveSiteSetting(Boolean.TRUE, false), true);
        eq("override wins off", BrowserLogic.resolveSiteSetting(Boolean.FALSE, true), false);
        eq("no override global on", BrowserLogic.resolveSiteSetting(null, true), true);
        eq("no override global off", BrowserLogic.resolveSiteSetting(null, false), false);
        eq("internal home", BrowserLogic.isInternalUrl("about:home"), true);
        eq("internal file", BrowserLogic.isInternalUrl("file:///x"), true);
        eq("not internal https", BrowserLogic.isInternalUrl("https://example.com"), false);
        eq("scheme", BrowserLogic.schemeOf("WalletConnect://x"), "walletconnect");
        eq("status https default", BrowserLogic.siteStatusLabel("https://example.com/a", false),
            "HTTPS · Using global defaults");
        eq("status http custom", BrowserLogic.siteStatusLabel("http://example.com/a", true),
            "HTTP (Unencrypted) · Custom site rules active");
        eq("status internal", BrowserLogic.siteStatusLabel("about:home", false),
            "Internal page · Site rules unavailable");
        // tab-limit recovery (v0.2.0)
        eq("lru non-private", BrowserLogic.oldestReplaceableTab(
            new long[]{100, 50, 10, 200}, new boolean[]{false, false, true, false}, 3), 1);
        eq("lru skips current", BrowserLogic.oldestReplaceableTab(
            new long[]{10, 50, 200}, new boolean[]{false, false, false}, 0), 1);
        eq("lru all private", BrowserLogic.oldestReplaceableTab(
            new long[]{100, 50, 200}, new boolean[]{true, true, true}, 2), 1);
        eq("lru none", BrowserLogic.oldestReplaceableTab(
            new long[]{100}, new boolean[]{false}, 0), -1);
        // v0.2.1 eviction priority + trigger options
        eq("private preserved if any normal", BrowserLogic.oldestReplaceableTab(
            new long[]{10, 50, 200}, new boolean[]{true, true, false}, 2), -1);
        eq("oldest normal background wins over older private",
            BrowserLogic.oldestReplaceableTab(
            new long[]{10, 90, 80, 200}, new boolean[]{true, false, false, false}, 3), 2);
        eq("current never evicted even if oldest normal",
            BrowserLogic.oldestReplaceableTab(
            new long[]{10, 90}, new boolean[]{false, false}, 0), 1);
        eq("open in current internal", BrowserLogic.showOpenInCurrent(
            BrowserLogic.TAB_SOURCE_INTERNAL_LINK, "https://example.com"), true);
        eq("open in current hidden external", BrowserLogic.showOpenInCurrent(
            BrowserLogic.TAB_SOURCE_EXTERNAL_INTENT, "https://example.com"), false);
        eq("open in current hidden new button", BrowserLogic.showOpenInCurrent(
            BrowserLogic.TAB_SOURCE_NEW_BUTTON, "about:home"), false);
        eq("cancel label external", BrowserLogic.tabLimitCancelLabel(
            BrowserLogic.TAB_SOURCE_EXTERNAL_INTENT), "Dismiss link");
        eq("cancel label internal", BrowserLogic.tabLimitCancelLabel(
            BrowserLogic.TAB_SOURCE_INTERNAL_LINK), "Cancel");
        // extension-lite validation (v0.2.0)
        eq("pattern ok", BrowserLogic.validateMatchPattern("*://*.example.com/*"), null);
        eq("pattern all_urls", BrowserLogic.validateMatchPattern("<all_urls>"), null);
        eq("pattern no scheme bad", BrowserLogic.validateMatchPattern("example.com/*") != null, true);
        eq("pattern bad scheme", BrowserLogic.validateMatchPattern("ftp://example.com/*") != null, true);
        eq("pattern port bad", BrowserLogic.validateMatchPattern("https://example.com:8443/*") != null, true);
        eq("zip ok", BrowserLogic.validateExtensionZip(true, true, true, 1, 1, 0, null), null);
        eq("zip no manifest", BrowserLogic.validateExtensionZip(false, false, false, 0, 0, 0, null) != null, true);
        eq("zip bad json", BrowserLogic.validateExtensionZip(true, false, false, 0, 0, 0, null) != null, true);
        eq("zip no content scripts", BrowserLogic.validateExtensionZip(true, true, false, 0, 0, 0, null) != null, true);
        eq("zip no matches", BrowserLogic.validateExtensionZip(true, true, true, 0, 1, 0, null) != null, true);
        eq("zip missing files", BrowserLogic.validateExtensionZip(true, true, true, 1, 0, 2, null) != null, true);
        eq("zip bad pattern passthrough",
            BrowserLogic.validateExtensionZip(true, true, true, 1, 1, 0, "bad pattern"), "bad pattern");
        eq("userscript ok", BrowserLogic.validateUserscript("// ==UserScript==\nconsole.log(1)"), null);
        eq("userscript empty", BrowserLogic.validateUserscript("  ") != null, true);
        eq("userscript json", BrowserLogic.validateUserscript("{\"name\":\"x\"}") != null, true);
        // find / zoom (v0.2.0)
        eq("find label", BrowserLogic.findCountLabel(0, 4), "1/4");
        eq("find label none", BrowserLogic.findCountLabel(0, 0), "0/0");
        eq("find label clamp", BrowserLogic.findCountLabel(9, 4), "4/4");
        eq("zoom clamp low", BrowserLogic.clampTextZoom(50), 85);
        eq("zoom clamp high", BrowserLogic.clampTextZoom(300), 150);
        eq("zoom in range", BrowserLogic.clampTextZoom(125), 125);
        // v0.3.0 Via-style UI helpers
        eq("monogram two words", BrowserLogic.monogramFor("Add bookmark", ""), "AB");
        eq("monogram one word", BrowserLogic.monogramFor("Venomeum", "https://venomeum.github.io/"), "V");
        eq("monogram from host", BrowserLogic.monogramFor("Home", "https://www.example.com/a"), "EC");
        eq("monogram empty", BrowserLogic.monogramFor("", "about:home"), "✌");
        eq("monogram extensions", BrowserLogic.monogramFor("Extensions", "venomeum://extensions"), "E");
        eq("settings match label", BrowserLogic.settingsMatches("cook", "Cookies", "On"), true);
        eq("settings match value", BrowserLogic.settingsMatches("duck", "Search engine", "duckduckgo"), true);
        eq("settings match case", BrowserLogic.settingsMatches("GENERAL", "General", "x"), true);
        eq("settings no match", BrowserLogic.settingsMatches("zzz", "General", "x"), false);
        eq("settings empty query", BrowserLogic.settingsMatches("", "General", "x"), true);
        eq("settings null query", BrowserLogic.settingsMatches(null, "General", "x"), true);
        eq("menu pages 20", BrowserLogic.menuPageCount(20), 2);
        eq("menu pages 10", BrowserLogic.menuPageCount(10), 1);
        eq("menu pages 11", BrowserLogic.menuPageCount(11), 2);
        eq("menu page start", BrowserLogic.menuPageStart(1), 10);
        eq("menu page end clamp", BrowserLogic.menuPageEnd(1, 20), 20);
        eq("menu page end partial", BrowserLogic.menuPageEnd(1, 15), 15);
        eq("quick rows 18/6", BrowserLogic.quickLinkRows(18, 6), 3);
        eq("quick grid even 18/6", BrowserLogic.quickGridEven(18, 6), true);
        eq("quick grid uneven 17/6", BrowserLogic.quickGridEven(17, 6), false);
        System.out.println(pass + " passed, " + fail + " failed");
        if (fail > 0) System.exit(1);
    }
}
