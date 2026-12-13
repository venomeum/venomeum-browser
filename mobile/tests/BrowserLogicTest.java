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
        System.out.println(pass + " passed, " + fail + " failed");
        if (fail > 0) System.exit(1);
    }
}
