import io.venomeum.browser.BrowserLogic;
import java.util.*;

public class BrowserLogicTest {
    static int pass = 0, fail = 0;
    static void eq(String name, Object got, Object want) {
        if (Objects.equals(got, want)) pass++;
        else { fail++; System.out.println("FAIL " + name + ": got=" + got + " want=" + want); }
    }
    public static void main(String[] args) throws Exception {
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
        // v0.4.0 ABP engine
        eq("abp network", BrowserLogic.parseAbpLine("||ads.example.com^")[1], "ads.example.com");
        eq("abp network type", BrowserLogic.parseAbpLine("||ads.example.com^$third-party")[0], "network");
        eq("abp exception", BrowserLogic.parseAbpLine("@@||good.example.com^")[0], "exception");
        eq("abp plain host", BrowserLogic.parseAbpLine("tracker.example.net")[1], "tracker.example.net");
        eq("abp cosmetic global", BrowserLogic.parseAbpLine("##.banner")[1], ".banner");
        eq("abp cosmetic domain", BrowserLogic.parseAbpLine("example.com##.ad")[2], "example.com");
        eq("abp cosmetic exception", BrowserLogic.parseAbpLine("example.com#@#.ad")[0], "cosmetic-exception");
        eq("abp comment", BrowserLogic.parseAbpLine("! comment"), null);
        eq("abp header", BrowserLogic.parseAbpLine("[Adblock Plus 2.0]"), null);
        eq("abp unsupported regex", BrowserLogic.parseAbpLine("/ads[0-9]+/"), null);
        eq("abp wildcard host rejected", BrowserLogic.parseAbpLine("||*.example.com^")[1], "example.com");
        java.util.List<String[]> cos = new java.util.ArrayList<>();
        cos.add(BrowserLogic.parseAbpLine("##.global-ad"));
        cos.add(BrowserLogic.parseAbpLine("example.com##.local-ad"));
        cos.add(BrowserLogic.parseAbpLine("other.com##.nope"));
        cos.add(BrowserLogic.parseAbpLine("example.com#@#.global-ad"));
        eq("cosmetic for host", BrowserLogic.cosmeticSelectorsFor("www.example.com", cos).toString(), "[.local-ad]");
        eq("cosmetic css", BrowserLogic.cosmeticCss(java.util.Arrays.asList(".a", "#b")),
            ".a,#b{display:none!important}");
        eq("cosmetic css unsafe dropped",
            BrowserLogic.cosmeticCss(java.util.Arrays.asList(".a{color:red}")), "");
        eq("validate filter ok", BrowserLogic.validateCustomFilter("||x.example.com^"), null);
        eq("validate filter bad", BrowserLogic.validateCustomFilter("hello world") != null, true);
        eq("mark as ad", BrowserLogic.markAsAdFilter("Example.com", ".banner"), "example.com##.banner");
        eq("mark as ad unsafe", BrowserLogic.markAsAdFilter("example.com", ".a{}"), null);
        // downloads / resources
        eq("dl status done", BrowserLogic.downloadStatusLabel(8), "Done");
        eq("dl status running", BrowserLogic.downloadStatusLabel(2), "Running");
        eq("dl percent", BrowserLogic.downloadPercent(50, 200), 25);
        eq("dl percent unknown", BrowserLogic.downloadPercent(50, 0), -1);
        eq("bytes kb", BrowserLogic.formatBytes(2048), "2.0 KB");
        eq("bytes mb", BrowserLogic.formatBytes(5 * 1024 * 1024), "5.0 MB");
        eq("classify image", BrowserLogic.classifyResource("https://x.io/a.PNG?v=1"), "image");
        eq("classify script", BrowserLogic.classifyResource("https://x.io/app.js"), "script");
        eq("classify media", BrowserLogic.classifyResource("https://x.io/v.mp4"), "media");
        eq("data block image", BrowserLogic.shouldBlockForData("https://x.io/a.png", true, false, false), true);
        eq("data main frame kept", BrowserLogic.shouldBlockForData("https://x.io/a.png", true, true, true), false);
        eq("data saver media", BrowserLogic.shouldBlockForData("https://x.io/v.mp4", false, true, false), true);
        eq("data saver script kept", BrowserLogic.shouldBlockForData("https://x.io/a.js", false, true, false), false);
        // gestures
        eq("edge swipe back", BrowserLogic.edgeSwipeAction(10, 120, 10, 1000), -1);
        eq("edge swipe forward", BrowserLogic.edgeSwipeAction(990, -120, 10, 1000), 1);
        eq("edge swipe middle none", BrowserLogic.edgeSwipeAction(500, 200, 0, 1000), 0);
        eq("edge swipe vertical none", BrowserLogic.edgeSwipeAction(10, 120, 300, 1000), 0);
        eq("pull refresh", BrowserLogic.isPullRefresh(200, 0), true);
        eq("pull refresh scrolled", BrowserLogic.isPullRefresh(200, 500), false);
        eq("autohide down", BrowserLogic.autoHideChrome(500, 400, true), 1);
        eq("autohide up", BrowserLogic.autoHideChrome(300, 400, true), -1);
        eq("autohide disabled", BrowserLogic.autoHideChrome(500, 400, false), 0);
        // privacy / UA / bookmarks / backup
        eq("ua desktop", BrowserLogic.uaPreset("desktop", "M").contains("X11"), true);
        eq("ua iphone", BrowserLogic.uaPreset("iphone", "M").contains("iPhone"), true);
        eq("ua mobile fallback", BrowserLogic.uaPreset("mobile", "MOBILE"), "MOBILE");
        eq("popup blocked no gesture", BrowserLogic.popupAllowed(true, false), false);
        eq("popup user gesture", BrowserLogic.popupAllowed(true, true), true);
        eq("search by image", BrowserLogic.searchByImageUrl("https://x.io/a b.png")
            .contains("lens.google.com"), true);
        eq("escape html", BrowserLogic.escapeHtml("<a>&\""), "&lt;a&gt;&amp;&quot;");
        String bmLine = BrowserLogic.bookmarkHtmlLine("My <Site>", "https://example.com/?a=1&b=2", "Crypto");
        eq("bookmark html folder", bmLine.contains("data-folder=\"Crypto\""), true);
        String[] bm = BrowserLogic.parseBookmarkHtmlLine(bmLine);
        eq("bookmark parse url", bm[1], "https://example.com/?a=1&b=2");
        eq("bookmark parse folder", bm[2], "Crypto");
        eq("bookmark parse rejects js", BrowserLogic.parseBookmarkHtmlLine(
            "<DT><A HREF=\"javascript:alert(1)\">x</A>"), null);
        eq("backup detect", BrowserLogic.looksLikeBackupJson("{\"venomeum_backup\":1}"), true);
        eq("backup reject", BrowserLogic.looksLikeBackupJson("{\"x\":1}"), false);
        eq("shortcut id", BrowserLogic.shortcutId("https://www.example.com/a"), "vmh-www-example-com");
        eq("cert summary", BrowserLogic.certSummary("example.com", "CA", "2026", "2027")
            .contains("Issued to: example.com"), true);
        // v0.4.1
        eq("prompt trusted same origin", BrowserLogic.isTrustedPromptUrl(
            "https://example.com/page", "https://example.com/other"), true);
        eq("prompt subframe rejected", BrowserLogic.isTrustedPromptUrl(
            "https://ads.evil.com/frame", "https://example.com/"), false);
        eq("prompt scheme mismatch", BrowserLogic.isTrustedPromptUrl(
            "http://example.com/", "https://example.com/"), false);
        eq("prompt empty rejected", BrowserLogic.isTrustedPromptUrl("", "https://example.com/"), false);
        eq("translate url", BrowserLogic.translateUrl("https://example.com/a b", "id")
            .contains("tl=id"), true);
        eq("translate encodes", BrowserLogic.translateUrl("https://example.com/a b", "en")
            .contains("a+b"), true);
        eq("night alpha 0", BrowserLogic.nightFilterAlpha(0), 0f);
        eq("night alpha max", BrowserLogic.nightFilterAlpha(60), 0.35f);
        eq("night alpha clamp", BrowserLogic.nightFilterAlpha(999), 0.35f);
        // v0.4.2 popup + settings stack
        eq("engine ddg", BrowserLogic.engineIndex("duckduckgo"), 0);
        eq("engine google", BrowserLogic.engineIndex("google"), 1);
        eq("engine brave", BrowserLogic.engineIndex("brave"), 3);
        eq("engine unknown default", BrowserLogic.engineIndex("wat"), 0);
        eq("engine null default", BrowserLogic.engineIndex(null), 0);
        eq("ssl expired", BrowserLogic.sslErrorLabel(1), "certificate has expired");
        eq("ssl mismatch", BrowserLogic.sslErrorLabel(2).contains("hostname"), true);
        eq("ssl untrusted", BrowserLogic.sslErrorLabel(3).contains("not trusted"), true);
        eq("ssl unknown", BrowserLogic.sslErrorLabel(99), "unknown certificate error");
        eq("settings back pops nested", BrowserLogic.settingsBackPops(2), true);
        eq("settings back dismiss root", BrowserLogic.settingsBackPops(1), false);
        eq("settings back empty", BrowserLogic.settingsBackPops(0), false);

        // v0.4.3 per-site / suggestions / toolbar / gestures / session
        eq("site kinds count", BrowserLogic.SITE_KINDS.length, 13);
        eq("site kind wifi", BrowserLogic.isSiteKind("wifi_images"), true);
        eq("site kind bogus", BrowserLogic.isSiteKind("nope"), false);
        eq("images wifi on wifi", BrowserLogic.imagesAllowed(true, true, true), true);
        eq("images wifi on mobile blocked", BrowserLogic.imagesAllowed(true, true, false), false);
        eq("images off always", BrowserLogic.imagesAllowed(false, false, true), false);
        eq("images normal mobile", BrowserLogic.imagesAllowed(true, false, false), true);
        eq("suggest ddg url", BrowserLogic.suggestionUrl("duckduckgo", "a b")
            .contains("duckduckgo.com/ac/?q=a+b"), true);
        eq("suggest google url", BrowserLogic.suggestionUrl("google", "x")
            .contains("suggestqueries.google.com"), true);
        eq("suggest bing url", BrowserLogic.suggestionUrl("bing", "x")
            .contains("api.bing.com/osjson"), true);
        eq("suggest brave url", BrowserLogic.suggestionUrl("brave", "x")
            .contains("search.brave.com/api/suggest"), true);
        eq("parse ddg suggestions", BrowserLogic.parseSuggestions(
            "[{\"phrase\":\"venomeum wallet\"},{\"phrase\":\"venomeum browser\"}]", 8).toString(),
            "[venomeum wallet, venomeum browser]");
        eq("parse google suggestions", BrowserLogic.parseSuggestions(
            "[\"veno\",[\"venomeum\",\"venom\"]]", 8).toString(), "[venomeum, venom]");
        eq("parse suggestions max", BrowserLogic.parseSuggestions(
            "[\"q\",[\"a\",\"b\",\"c\"]]", 2).size(), 2);
        eq("parse suggestions empty", BrowserLogic.parseSuggestions("", 8).size(), 0);
        eq("parse suggestions null", BrowserLogic.parseSuggestions(null, 8).size(), 0);
        java.util.List<String> cand = Arrays.asList("Venomeum Wallet",
            "https://venomeum.github.io/", "Example", "venomeum browser");
        eq("offline prefix first", BrowserLogic.offlineSuggestions("veno", cand, 4).get(0),
            "Venomeum Wallet");
        eq("offline contains", BrowserLogic.offlineSuggestions("github", cand, 4).size(), 1);
        eq("offline short query", BrowserLogic.offlineSuggestions("v", cand, 4).size(), 0);
        eq("merge dedupe", BrowserLogic.mergeSuggestions(
            Arrays.asList("Venomeum", "a"), Arrays.asList("venomeum", "b"), 8).toString(),
            "[Venomeum, a, b]");
        eq("toolbar default order", BrowserLogic.toolbarOrder("").toString(),
            "[back, forward, home, tabs, menu]");
        eq("toolbar custom order", BrowserLogic.toolbarOrder("menu,tabs,back").toString(),
            "[menu, tabs, back, forward, home]");
        eq("toolbar bogus dropped", BrowserLogic.toolbarOrder("x,menu,menu").toString(),
            "[menu, back, forward, home, tabs]");
        eq("toolbar move down", BrowserLogic.moveToolbarButton(
            BrowserLogic.toolbarOrder(""), "back", 1).toString(),
            "[forward, back, home, tabs, menu]");
        eq("toolbar move clamp", BrowserLogic.moveToolbarButton(
            BrowserLogic.toolbarOrder(""), "menu", 5).get(4), "menu");
        eq("toolbar csv roundtrip", BrowserLogic.toolbarOrderCsv(
            BrowserLogic.toolbarOrder("tabs,menu")), "tabs,menu,back,forward,home");
        eq("theme color ok", BrowserLogic.parseThemeColor("#112233"), 0xFF112233);
        eq("theme color alpha", BrowserLogic.parseThemeColor("#80112233"), 0x80112233);
        eq("theme color bad", BrowserLogic.parseThemeColor("red"), -1);
        eq("theme color null", BrowserLogic.parseThemeColor(null), -1);
        eq("luminance white", BrowserLogic.luminance(0xFFFFFFFF) > 0.99, true);
        eq("luminance black", BrowserLogic.luminance(0xFF000000), 0.0);
        eq("gesture valid", BrowserLogic.isGestureAction("tabs"), true);
        eq("gesture invalid", BrowserLogic.isGestureAction("explode"), false);
        eq("gesture fallback", BrowserLogic.gestureActionOr("explode", "back"), "back");
        eq("session excludes private", BrowserLogic.sessionUrlsToSave(
            Arrays.asList("https://a.io", "https://secret.io", "about:home"),
            Arrays.asList(false, true, false)).toString(),
            "[https://a.io, about:home]");
        eq("session all private empty", BrowserLogic.sessionUrlsToSave(
            Arrays.asList("https://secret.io"), Arrays.asList(true)).size(), 0);
        eq("webview health ok", BrowserLogic.webViewHealthLabel(
            "com.google.android.webview", "159.0.8154.58").contains("OK"), true);
        eq("webview health missing", BrowserLogic.webViewHealthLabel("", "")
            .contains("not found"), true);

        // v0.4.4 TLD-aware URL-vs-search
        java.util.Set<String> tlds = BrowserLogic.parseTldList("# c\ncom\nio\nid\nmuseum\n.co\nbad line!\n");
        eq("tld parse size", tlds.size(), 5);
        eq("tld known", BrowserLogic.hasKnownTld("example.museum", tlds), true);
        eq("tld unknown", BrowserLogic.hasKnownTld("example.worldx", tlds), false);
        eq("tld punycode", BrowserLogic.hasKnownTld("example.xn--p1ai", tlds), true);
        eq("tld port", BrowserLogic.hasKnownTld("example.com:8443", tlds), true);
        eq("tld no dot", BrowserLogic.hasKnownTld("localhost", tlds), false);
        eq("smart domain", BrowserLogic.normalizeInput("example.io/x", "duckduckgo", tlds), "https://example.io/x");
        eq("smart cc", BrowserLogic.normalizeInput("venomeum.id", "duckduckgo", tlds), "https://venomeum.id");
        eq("smart txt searches", BrowserLogic.normalizeInput("notes.txt", "duckduckgo", tlds), "https://duckduckgo.com/?q=notes.txt");
        eq("smart unknown tld searches", BrowserLogic.normalizeInput("hello.worldx", "google", tlds), "https://www.google.com/search?q=hello.worldx");
        eq("smart version searches", BrowserLogic.normalizeInput("1.2.3", "duckduckgo", tlds), "https://duckduckgo.com/?q=1.2.3");
        eq("smart ip still url", BrowserLogic.normalizeInput("10.0.0.2:8080/a", "duckduckgo", tlds), "https://10.0.0.2:8080/a");
        eq("smart localhost still url", BrowserLogic.normalizeInput("localhost:3000", "duckduckgo", tlds), "https://localhost:3000");
        eq("smart fallback tld", BrowserLogic.normalizeInput("example.com", "duckduckgo", null), "https://example.com");
        eq("smart fallback unknown", BrowserLogic.normalizeInput("example.zzzqq", "duckduckgo", null).startsWith("https://duckduckgo.com/"), true);
        // inline autocomplete
        java.util.List<String> hist = Arrays.asList(
            "https://www.github.com/venomeum", "https://github.com/venomeum/venomeum-browser",
            "GitHub home", "https://duckduckgo.com/");
        eq("inline completion", BrowserLogic.inlineCompletion("git", hist), "github.com/venomeum");
        eq("inline keeps typed case", BrowserLogic.inlineCompletion("Git", hist), "Github.com/venomeum");
        eq("inline too short", BrowserLogic.inlineCompletion("g", hist), null);
        eq("inline space none", BrowserLogic.inlineCompletion("git hub", hist), null);
        eq("inline exact none", BrowserLogic.inlineCompletion("duckduckgo.com/", hist), null);
        eq("inline no match", BrowserLogic.inlineCompletion("zzz", hist), null);
        // reader mode
        eq("reader font clamp lo", BrowserLogic.clampReaderFont(10), 14);
        eq("reader font clamp hi", BrowserLogic.clampReaderFont(99), 24);
        eq("reader font ok", BrowserLogic.clampReaderFont(17), 17);
        eq("reader words", BrowserLogic.readerWordCount("one two  three\nfour"), 4);
        eq("reader words empty", BrowserLogic.readerWordCount("  "), 0);
        eq("reader clean", BrowserLogic.cleanReaderText("a  \n\n\n\nb\n"), "a\n\nb");
        eq("reader candidate short", BrowserLogic.isReaderCandidate("too short"), false);
        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 50; i++) longText.append("word ");
        eq("reader candidate long", BrowserLogic.isReaderCandidate(longText.toString()), true);
        eq("reader minutes min", BrowserLogic.readerMinutes("hi"), 1);
        // perf / trim / crypto boundary
        eq("trim none", BrowserLogic.trimAction(5), 0);
        eq("trim caches", BrowserLogic.trimAction(15), 1);
        eq("trim ui hidden", BrowserLogic.trimAction(20), 1);
        eq("trim background", BrowserLogic.trimAction(40), 2);
        eq("trim complete", BrowserLogic.trimAction(80), 2);
        eq("cold label", BrowserLogic.coldStartLabel(123).contains("123 ms"), true);
        eq("cold label none", BrowserLogic.coldStartLabel(-1), "not measured yet");
        eq("crypto boundary no keys", BrowserLogic.CRYPTO_BOUNDARY.contains("No keys"), true);
        eq("crypto boundary never signs", BrowserLogic.CRYPTO_BOUNDARY.contains("never signs"), true);

        // v0.4.5 Route A Web Store import
        String extId = "abcdefghijklmnopabcdefghijklmnop";
        eq("store id detail", BrowserLogic.webStoreExtensionId(
            "https://chromewebstore.google.com/detail/some-ext/" + extId), extId);
        eq("store id bare", BrowserLogic.webStoreExtensionId(
            "https://chromewebstore.google.com/detail/" + extId + "?hl=en"), extId);
        eq("store id legacy", BrowserLogic.webStoreExtensionId(
            "https://chrome.google.com/webstore/detail/x/" + extId), extId);
        eq("store id wrong host", BrowserLogic.webStoreExtensionId(
            "https://example.com/detail/" + extId), null);
        eq("store id bad chars", BrowserLogic.webStoreExtensionId(
            "https://chromewebstore.google.com/detail/x/zzzzzzzzzzzzzzzzzzzzzzzzzzzzzzzz"), null);
        eq("store id null", BrowserLogic.webStoreExtensionId(null), null);
        eq("is ext id", BrowserLogic.isExtensionId(extId), true);
        eq("is ext id short", BrowserLogic.isExtensionId("abc"), false);
        eq("crx url", BrowserLogic.crxDownloadUrl(extId).contains("id%3D" + extId), true);
        eq("crx url bad id", BrowserLogic.crxDownloadUrl("nope"), null);
        // CRX3 fixture: header = signed_header_data(field 10000){crx_id(field1)=16 bytes}
        byte[] idBytes = new byte[16];
        for (int i = 0; i < 16; i++) idBytes[i] = (byte) (i * 17);
        java.io.ByteArrayOutputStream signed = new java.io.ByteArrayOutputStream();
        signed.write(0x0A); signed.write(16); signed.write(idBytes, 0, 16);
        byte[] signedBytes = signed.toByteArray();
        java.io.ByteArrayOutputStream header = new java.io.ByteArrayOutputStream();
        // field 10000, wire 2: tag varint = (10000<<3)|2 = 80002 -> 0x82 0xF1 0x04
        header.write(0x82); header.write(0xF1); header.write(0x04);
        header.write(signedBytes.length); header.write(signedBytes, 0, signedBytes.length);
        byte[] headerBytes = header.toByteArray();
        java.io.ByteArrayOutputStream crx = new java.io.ByteArrayOutputStream();
        crx.write(new byte[]{'C','r','2','4'}, 0, 4);
        crx.write(new byte[]{3,0,0,0}, 0, 4);
        crx.write(new byte[]{(byte) headerBytes.length,0,0,0}, 0, 4);
        crx.write(headerBytes, 0, headerBytes.length);
        crx.write(new byte[]{'P','K',3,4,1,2,3}, 0, 7);
        byte[] crxBytes = crx.toByteArray();
        String embedded = BrowserLogic.crxEmbeddedId(crxBytes);
        eq("crx3 embedded id shape", BrowserLogic.isExtensionId(embedded), true);
        eq("crx3 zip offset", crxBytes[BrowserLogic.crxZipOffset(crxBytes)], (byte) 'P');
        eq("crx3 verify ok", BrowserLogic.verifyCrx(crxBytes, embedded), null);
        eq("crx3 verify mismatch", BrowserLogic.verifyCrx(crxBytes, extId) != null, true);
        eq("crx verify garbage", BrowserLogic.verifyCrx(new byte[]{1,2,3}, null) != null, true);
        eq("crx offset zip not crx", BrowserLogic.crxZipOffset(new byte[]{'P','K',3,4,0,0,0,0,0,0,0,0,0,0,0,0}), -1);
        // CRX2 fixture: pubkey "test-key" -> derived id
        byte[] pub = "test-key".getBytes("UTF-8");
        java.io.ByteArrayOutputStream crx2 = new java.io.ByteArrayOutputStream();
        crx2.write(new byte[]{'C','r','2','4'}, 0, 4);
        crx2.write(new byte[]{2,0,0,0}, 0, 4);
        crx2.write(new byte[]{(byte) pub.length,0,0,0}, 0, 4);
        crx2.write(new byte[]{4,0,0,0}, 0, 4);
        crx2.write(pub, 0, pub.length);
        crx2.write(new byte[]{9,9,9,9}, 0, 4);
        crx2.write(new byte[]{'P','K',3,4}, 0, 4);
        byte[] crx2Bytes = crx2.toByteArray();
        eq("crx2 embedded id", BrowserLogic.crxEmbeddedId(crx2Bytes),
            BrowserLogic.extensionIdFromPublicKey(pub));
        eq("crx2 verify", BrowserLogic.verifyCrx(crx2Bytes,
            BrowserLogic.extensionIdFromPublicKey(pub)), null);
        // manifest reject reasons
        eq("manifest ok", BrowserLogic.manifestRejectReasons(
            "{\"name\":\"X\",\"content_scripts\":[{\"matches\":[\"*://*/*\"]}],\"permissions\":[\"storage\"]}").size(), 0);
        eq("manifest background", BrowserLogic.manifestRejectReasons(
            "{\"background\":{\"scripts\":[\"bg.js\"]},\"content_scripts\":[]}").toString()
            .contains("background"), true);
        eq("manifest service worker", BrowserLogic.manifestRejectReasons(
            "{\"background\":{\"service_worker\":\"sw.js\"},\"content_scripts\":[{}]}").toString()
            .contains("service_worker"), true);
        eq("manifest no content scripts", BrowserLogic.manifestRejectReasons(
            "{\"name\":\"X\"}").toString().contains("content_scripts"), true);
        eq("manifest webrequest perm", BrowserLogic.manifestRejectReasons(
            "{\"content_scripts\":[{}],\"permissions\":[\"webRequest\"]}").toString()
            .contains("webRequest"), true);
        eq("manifest null", BrowserLogic.manifestRejectReasons(null).size(), 1);
        // unsupported chrome APIs in code
        eq("api tabs", BrowserLogic.unsupportedChromeApis("chrome.tabs.query({})")
            .contains("chrome.tabs"), true);
        eq("api storage ok", BrowserLogic.unsupportedChromeApis(
            "chrome.storage.local.get('x');chrome.i18n.getMessage('a');chrome.runtime.id").size(), 0);
        eq("api runtime messaging", BrowserLogic.unsupportedChromeApis(
            "chrome.runtime.sendMessage({})").size(), 1);
        eq("api dedupe", BrowserLogic.unsupportedChromeApis(
            "chrome.tabs.a;chrome.tabs.b").size(), 1);
        // sensitive extensions + terms warning
        eq("sensitive wallet", BrowserLogic.isSensitiveExtension("MetaMask Wallet", "{}"), true);
        eq("sensitive password", BrowserLogic.isSensitiveExtension("X", "{\"description\":\"password manager\"}"), true);
        eq("sensitive normal", BrowserLogic.isSensitiveExtension("Dark Reader", "{}"), false);
        eq("terms warning api", BrowserLogic.WEB_STORE_TERMS_WARNING.contains("not a supported"), true);
        eq("terms warning wallet", BrowserLogic.WEB_STORE_TERMS_WARNING.contains("wallet"), true);
        eq("hub dyor blank", BrowserLogic.dyorSearchUrl("  ") == null, true);
        eq("hub dyor encodes", BrowserLogic.dyorSearchUrl("a&b").contains("a%26b"), true);
        eq("hub status next", BrowserLogic.nextTrackStatus("To do"), "Doing");
        eq("hub status wrap", BrowserLogic.nextTrackStatus("Avoid"), "To do");
        boolean https = true;
        for (String[] l : BrowserLogic.CRYPTO_HUB) https &= l.length == 3 && l[2].startsWith("https://");
        eq("hub links https", https, true);
        boolean fHttps = true;
        for (String[] f : BrowserLogic.FAUCETS) fHttps &= f.length == 3 && f[2].startsWith("https://");
        eq("faucet links https", fHttps, true);
        eq("faucet filter case", BrowserLogic.faucetMatches(new String[]{"Solana devnet SOL","Solana",""}, " SOLANA "), true);
        eq("faucet filter miss", BrowserLogic.faucetMatches(new String[]{"Sui","Sui",""}, "base"), false);
        eq("faucet filter blank", BrowserLogic.faucetMatches(new String[]{"Sui","Sui",""}, ""), true);
        // v0.4.7 outdated WebView warning (fixed 159.0.8154.58)
        eq("wv fixed const", BrowserLogic.WEBVIEW_FIXED_VERSION, "159.0.8154.58");
        eq("wv below", BrowserLogic.isWebViewOutdated("159.0.8154.57"), true);
        eq("wv below major", BrowserLogic.isWebViewOutdated("143.0.7499.34"), true);
        eq("wv at fixed", BrowserLogic.isWebViewOutdated("159.0.8154.58"), false);
        eq("wv above", BrowserLogic.isWebViewOutdated("160.0.1.2"), false);
        eq("wv above patch", BrowserLogic.isWebViewOutdated("159.0.8154.59"), false);
        eq("wv unknown null", BrowserLogic.isWebViewOutdated(null), false);
        eq("wv unknown empty", BrowserLogic.isWebViewOutdated(""), false);
        eq("wv unknown text", BrowserLogic.isWebViewOutdated("unknown"), false);
        eq("wv short below", BrowserLogic.isWebViewOutdated("159.0"), true);
        eq("wv suffix below", BrowserLogic.isWebViewOutdated("158.0.1.1-beta"), true);
        eq("wv cmp eq", BrowserLogic.compareVersions("159.0.8154.58", "159.0.8154.58"), 0);
        eq("wv cmp unknown", BrowserLogic.compareVersions("x", "159.0.8154.58"), null);
        eq("wv warn below", BrowserLogic.webViewWarningText(
            "com.google.android.webview", "143.0.1.1") != null, true);
        eq("wv warn names fixed", BrowserLogic.webViewWarningText(
            "com.google.android.webview", "143.0.1.1").contains("159.0.8154.58"), true);
        eq("wv warn quiet at", BrowserLogic.webViewWarningText(
            "com.google.android.webview", "159.0.8154.58"), null);
        eq("wv warn quiet unknown", BrowserLogic.webViewWarningText(
            "com.google.android.webview", ""), null);
        eq("wv health outdated", BrowserLogic.webViewHealthLabel(
            "com.google.android.webview", "143.0.1.1").contains("UPDATE NEEDED"), true);
        eq("wv health ok", BrowserLogic.webViewHealthLabel(
            "com.google.android.webview", "159.0.8154.58").contains("OK"), true);
        eq("wv market url", BrowserLogic.webViewUpdateMarketUrl(
            "com.google.android.webview"), "market://details?id=com.google.android.webview");
        eq("wv https url", BrowserLogic.webViewUpdateHttpsUrl("com.android.chrome"),
            "https://play.google.com/store/apps/details?id=com.android.chrome");
        eq("wv market fallback", BrowserLogic.webViewUpdateMarketUrl("bad pkg!"),
            "market://details?id=com.google.android.webview");
        eq("wv show", BrowserLogic.shouldShowWebViewWarning("143.0.1.1", false, 0, 1000), true);
        eq("wv dismissed", BrowserLogic.shouldShowWebViewWarning("143.0.1.1", true, 0, 1000), false);
        eq("wv snoozed", BrowserLogic.shouldShowWebViewWarning("143.0.1.1", false, 2000, 1000), false);
        eq("wv snooze over", BrowserLogic.shouldShowWebViewWarning("143.0.1.1", false, 2000, 2000), true);
        eq("wv current quiet", BrowserLogic.shouldShowWebViewWarning("159.0.8154.58", false, 0, 1000), false);
        // v0.4.7 content-access audit explicit settings
        eq("audit file on", BrowserLogic.ALLOW_FILE_ACCESS, true);
        eq("audit content on", BrowserLogic.ALLOW_CONTENT_ACCESS, true);
        eq("audit file-from-file off", BrowserLogic.ALLOW_FILE_ACCESS_FROM_FILE_URLS, false);
        eq("audit universal off", BrowserLogic.ALLOW_UNIVERSAL_ACCESS_FROM_FILE_URLS, false);
        eq("audit text", BrowserLogic.CONTENT_ACCESS_AUDIT.contains("explicit OFF"), true);
        System.out.println(pass + " passed, " + fail + " failed");
        if (fail > 0) System.exit(1);
    }
}
