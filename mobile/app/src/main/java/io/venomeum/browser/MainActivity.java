package io.venomeum.browser;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.SslErrorHandler;
import android.webkit.URLUtil;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Venomeum Browser v0.1.0 — original clean-room WebView browser.
 * UX model inspired by Via (lightweight, per-site config); extension model
 * inspired by Kiwi (extension-lite subset). No Via/Kiwi/Chromium code.
 * Credits: muse.ai main builder, gemini.google.com UI/UX, claude.ai auditor.
 */
public class MainActivity extends Activity {
    static final int MAX_TABS = 12;
    static final int REQ_FILE = 41;
    static final int REQ_QR = 42;
    static final String DESKTOP_UA =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";
    // Venomeum Wallet v0.4.6/v0.4.7 selective monochrome halftone theme tokens
    static final int BG = Color.parseColor("#060606");
    static final int BG2 = Color.parseColor("#0A0A0A");
    static final int SURFACE2 = Color.parseColor("#121212");
    static final int SURFACE = Color.parseColor("#161616");
    static final int INK = Color.parseColor("#F5F5F5");
    static final int MUTED = Color.parseColor("#8E8E8E");

    static class Tab {
        WebView wv; boolean incognito; boolean home = true;
        int blocked; String title = "Home"; String url = "about:home";
    }

    final List<Tab> tabs = new ArrayList<>();
    int current = 0;
    SharedPreferences prefs;
    Set<String> blocklist = new HashSet<>();
    LinearLayout root, toolbar;
    FrameLayout container;
    LinearLayout homeView;
    EditText address;
    Button tabsBtn, refreshBtn;
    ProgressBar progress;
    String defaultMobileUA = "";

    // ---------- lifecycle ----------
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("venomeum-browser", MODE_PRIVATE);
        loadBlocklist();
        buildUi();
        Intent in = getIntent();
        if (in != null && Intent.ACTION_VIEW.equals(in.getAction()) && in.getData() != null) {
            newTab(false, in.getData().toString());
        } else {
            restoreSession();
        }
        if (tabs.isEmpty()) newTab(false, prefs.getString("homepage", "about:home"));
        showTab(Math.min(current, tabs.size() - 1));
    }

    @Override protected void onNewIntent(Intent in) {
        super.onNewIntent(in);
        if (in != null && Intent.ACTION_VIEW.equals(in.getAction()) && in.getData() != null)
            newTab(false, in.getData().toString());
    }

    @Override protected void onPause() { super.onPause(); saveSession(); }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_BACK) {
            Tab t = cur();
            if (t != null && !t.home && t.wv.canGoBack()) { t.wv.goBack(); return true; }
        }
        return super.onKeyDown(code, e);
    }

    Tab cur() { return tabs.isEmpty() ? null : tabs.get(current); }
    String engine() { return prefs.getString("engine", "duckduckgo"); }

    // ---------- UI ----------
    Button btn(String label) {
        Button b = new Button(this);
        b.setText(label); b.setTextColor(INK); b.setBackgroundColor(SURFACE);
        b.setAllCaps(false); b.setMinWidth(0); b.setPadding(18, 8, 18, 8);
        return b;
    }
    TextView tv(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        t.setPadding(24, 14, 24, 14);
        return t;
    }

    void buildUi() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

        container = new FrameLayout(this);
        container.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100); progress.setVisibility(View.GONE);

        toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setBackgroundColor(SURFACE2);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        Button back = btn("◀"), fwd = btn("▶"), home = btn("⌂");
        refreshBtn = btn("↻");
        address = new EditText(this);
        address.setHint("Search or type URL");
        address.setHintTextColor(MUTED); address.setTextColor(INK);
        address.setBackgroundColor(BG2); address.setSingleLine(true);
        address.setImeOptions(EditorInfo.IME_ACTION_GO);
        address.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tabsBtn = btn("1");
        Button menu = btn("☰");
        toolbar.addView(back); toolbar.addView(fwd); toolbar.addView(home);
        toolbar.addView(address); toolbar.addView(refreshBtn);
        toolbar.addView(tabsBtn); toolbar.addView(menu);

        back.setOnClickListener(v -> { Tab t = cur(); if (t != null && t.wv.canGoBack()) t.wv.goBack(); });
        fwd.setOnClickListener(v -> { Tab t = cur(); if (t != null && t.wv.canGoForward()) t.wv.goForward(); });
        home.setOnClickListener(v -> loadIn(cur(), "about:home"));
        refreshBtn.setOnClickListener(v -> {
            Tab t = cur(); if (t == null || t.home) return;
            if (progress.getVisibility() == View.VISIBLE) t.wv.stopLoading(); else t.wv.reload();
        });
        tabsBtn.setOnClickListener(v -> tabsDialog());
        menu.setOnClickListener(v -> menuDialog());
        address.setOnEditorActionListener((v, action, ev) -> {
            loadIn(cur(), BrowserLogic.normalizeInput(address.getText().toString(), engine()));
            address.clearFocus();
            return true;
        });
        address.setOnFocusChangeListener((v, focus) -> { if (focus) address.selectAll(); });

        boolean top = prefs.getBoolean("toolbar_top", false);
        if (top) { root.addView(toolbar); root.addView(progress); root.addView(container); }
        else { root.addView(container); root.addView(progress); root.addView(toolbar); }
        setContentView(root);
    }

    void rebuildHome() {
        if (homeView != null) container.removeView(homeView);
        homeView = new LinearLayout(this);
        homeView.setOrientation(LinearLayout.VERTICAL);
        homeView.setBackgroundColor(BG); // motif only here/About/empty, never behind page content
        homeView.setGravity(Gravity.CENTER_HORIZONTAL);
        ScrollView scroll = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        try (InputStream is = getAssets().open("halftone-motif.jpg")) {
            Bitmap bmp = BitmapFactory.decodeStream(is);
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(bmp);
            iv.setLayoutParams(new LinearLayout.LayoutParams(420, 420));
            col.addView(iv);
        } catch (Exception ignored) {}
        col.addView(tv("VENOMEUM BROWSER", 22, INK));
        col.addView(tv("Lightweight · private · extension-lite", 13, MUTED));
        EditText search = new EditText(this);
        search.setHint("Search or type URL");
        search.setHintTextColor(MUTED); search.setTextColor(INK);
        search.setBackgroundColor(SURFACE); search.setSingleLine(true);
        search.setImeOptions(EditorInfo.IME_ACTION_GO);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(32, 24, 32, 24);
        search.setLayoutParams(lp);
        search.setOnEditorActionListener((v, a, e) -> {
            loadIn(cur(), BrowserLogic.normalizeInput(search.getText().toString(), engine()));
            return true;
        });
        col.addView(search);
        col.addView(tv("Quick links", 15, INK));
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(3);
        String[][] links = {
            {"Venomeum", "https://venomeum.github.io/"},
            {"Wallet", "https://github.com/venomeum/venomeum-wallet"},
            {"GitHub", "https://github.com/venomeum"},
            {"DuckDuckGo", "https://duckduckgo.com/"},
            {"Wikipedia", "https://en.wikipedia.org/"},
            {"Extensions", "venomeum://extensions"},
        };
        for (String[] l : links) {
            Button b = btn(l[0]);
            b.setOnClickListener(v -> {
                if (l[1].equals("venomeum://extensions")) extensionsDialog();
                else loadIn(cur(), l[1]);
            });
            grid.addView(b);
        }
        col.addView(grid);
        JSONArray favs = loadArray("favorites");
        if (favs.length() > 0) {
            col.addView(tv("Favorites (long-press to remove)", 15, INK));
            for (int i = 0; i < favs.length(); i++) {
                JSONObject o = favs.optJSONObject(i);
                if (o == null) continue;
                final int idx = i;
                Button b = btn(o.optString("title", o.optString("url")));
                b.setOnClickListener(v -> loadIn(cur(), o.optString("url")));
                b.setOnLongClickListener(v -> {
                    JSONArray a = loadArray("favorites"); a.remove(idx);
                    saveArray("favorites", a); rebuildHome(); showTab(current);
                    return true;
                });
                col.addView(b);
            }
        }
        scroll.addView(col);
        homeView.addView(scroll);
        container.addView(homeView, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    // ---------- tabs & WebView ----------
    void loadBlocklist() {
        try (InputStream is = getAssets().open("blocklist.txt")) {
            String text = new String(readAll(is), StandardCharsets.UTF_8);
            for (String line : text.split("\n")) {
                line = line.trim();
                if (!line.isEmpty() && !line.startsWith("#")) blocklist.add(line.toLowerCase());
            }
        } catch (Exception ignored) {}
    }

    static byte[] readAll(InputStream is) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192]; int n;
        while ((n = is.read(buf)) > 0) out.write(buf, 0, n);
        return out.toByteArray();
    }

    WebView makeWebView(final Tab tab) {
        WebView wv = new WebView(this);
        if (defaultMobileUA.isEmpty()) defaultMobileUA = wv.getSettings().getUserAgentString();
        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(prefs.getBoolean("js_default", true));
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        if (Build.VERSION.SDK_INT >= 26) s.setSafeBrowsingEnabled(true);
        s.setSupportZoom(true); s.setBuiltInZoomControls(true); s.setDisplayZoomControls(false);
        s.setLoadWithOverviewMode(true); s.setUseWideViewPort(true);
        s.setTextZoom(prefs.getInt("text_zoom", 100));
        CookieManager.getInstance().setAcceptCookie(prefs.getBoolean("cookies", true));
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, false);
        wv.setBackgroundColor(BG);
        wv.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView v, int p) {
                if (tab == cur()) {
                    progress.setProgress(p);
                    progress.setVisibility(p >= 100 ? View.GONE : View.VISIBLE);
                    refreshBtn.setText(p >= 100 ? "↻" : "✕");
                }
            }
            @Override public void onReceivedTitle(WebView v, String title) {
                if (title != null) tab.title = title;
            }
        });
        wv.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                String url = req.getUrl().toString();
                if (url.startsWith("http://") || url.startsWith("https://") || url.startsWith("about:"))
                    return false;
                confirmExternal(url);
                return true;
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest req) {
                String url = req.getUrl().toString();
                String origin = BrowserLogic.originOf(tab.url);
                boolean adblock = prefs.getBoolean("site_adblock_" + origin,
                    prefs.getBoolean("adblock_default", true));
                if (adblock && BrowserLogic.isBlockedHost(BrowserLogic.hostOf(url), blocklist)) {
                    tab.blocked++;
                    return new WebResourceResponse("text/plain", "utf-8",
                        new ByteArrayInputStream(new byte[0]));
                }
                return null;
            }
            @Override public void onPageStarted(WebView v, String url, Bitmap fav) {
                tab.url = url; tab.blocked = 0;
                applySiteSettings(tab, url);
                if (tab == cur()) address.setText(url);
                injectExtensions(tab, url);
            }
            @Override public void onPageFinished(WebView v, String url) {
                tab.url = url;
                if (v.getTitle() != null) tab.title = v.getTitle();
                if (tab == cur()) address.setText(url);
                if (!tab.incognito && (url.startsWith("http://") || url.startsWith("https://")))
                    addHistory(tab.title, url);
                if (prefs.getBoolean("dark_web", false)) injectDark(tab);
                injectExtensions(tab, url);
                saveSession();
            }
            @Override public void onReceivedSslError(WebView v, SslErrorHandler h, SslError e) {
                h.cancel(); // never proceed silently
                new AlertDialog.Builder(MainActivity.this)
                    .setTitle("Blocked: certificate error")
                    .setMessage("The site's TLS certificate could not be verified, so the page was not loaded.\n\n" + e.getUrl())
                    .setPositiveButton("OK", null).show();
            }
        });
        wv.setDownloadListener((url, ua, cd, mime, len) -> startDownload(url, ua, cd, mime));
        return wv;
    }

    void applySiteSettings(Tab tab, String url) {
        String origin = BrowserLogic.originOf(url);
        WebSettings s = tab.wv.getSettings();
        s.setJavaScriptEnabled(prefs.getBoolean("site_js_" + origin,
            prefs.getBoolean("js_default", true)));
        boolean desktop = prefs.getBoolean("site_desktop_" + origin,
            prefs.getBoolean("desktop_default", false));
        s.setUserAgentString(desktop ? DESKTOP_UA : defaultMobileUA);
        s.setTextZoom(prefs.getInt("text_zoom", 100));
    }

    void injectDark(Tab tab) {
        tab.wv.evaluateJavascript(
            "(function(){var id='vmh-dark';if(document.getElementById(id))return;"
            + "var st=document.createElement('style');st.id=id;"
            + "st.textContent='html{filter:invert(1) hue-rotate(180deg);background:#111}"
            + "img,video,canvas{filter:invert(1) hue-rotate(180deg)}';"
            + "document.documentElement.appendChild(st);})();", null);
    }

    void newTab(boolean incognito, String url) {
        if (tabs.size() >= MAX_TABS) { toast("Tab limit (" + MAX_TABS + ") reached"); return; }
        Tab t = new Tab(); t.incognito = incognito;
        t.wv = makeWebView(t);
        tabs.add(t);
        container.addView(t.wv, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        current = tabs.size() - 1;
        loadIn(t, url == null ? "about:home" : url);
        showTab(current);
    }

    void loadIn(Tab t, String url) {
        if (t == null) return;
        if (url == null || url.equals("about:home")) {
            t.home = true; t.url = "about:home"; t.title = "Home";
            t.wv.stopLoading();
        } else {
            t.home = false; t.url = url;
            applySiteSettings(t, url);
            t.wv.loadUrl(url);
        }
        if (t == cur()) showTab(current);
        saveSession();
    }

    void showTab(int idx) {
        if (tabs.isEmpty()) return;
        current = Math.max(0, Math.min(idx, tabs.size() - 1));
        rebuildHome();
        for (int i = 0; i < tabs.size(); i++)
            tabs.get(i).wv.setVisibility(i == current && !tabs.get(i).home ? View.VISIBLE : View.GONE);
        homeView.setVisibility(cur().home ? View.VISIBLE : View.GONE);
        address.setText(cur().home ? "" : cur().url);
        tabsBtn.setText(String.valueOf(tabs.size()));
    }

    void closeTab(int idx) {
        if (idx < 0 || idx >= tabs.size()) return;
        Tab t = tabs.remove(idx);
        container.removeView(t.wv);
        t.wv.destroy();
        if (t.incognito) { // best-effort: WebView cookies/cache are app-global
            CookieManager.getInstance().removeAllCookies(null);
            WebStorage.getInstance().deleteAllData();
        }
        if (tabs.isEmpty()) { newTab(false, "about:home"); return; }
        showTab(Math.min(idx, tabs.size() - 1));
        saveSession();
    }

    void saveSession() {
        JSONArray a = new JSONArray();
        for (Tab t : tabs) if (!t.incognito) a.put(t.url);
        prefs.edit().putString("session", a.toString()).putInt("session_idx", current).apply();
    }

    void restoreSession() {
        try {
            JSONArray a = new JSONArray(prefs.getString("session", "[]"));
            for (int i = 0; i < a.length() && i < MAX_TABS; i++) {
                Tab t = new Tab(); t.wv = makeWebView(t); tabs.add(t);
                container.addView(t.wv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                String url = a.optString(i, "about:home");
                if (url.equals("about:home")) { t.home = true; }
                else { t.home = false; t.url = url; applySiteSettings(t, url); t.wv.loadUrl(url); }
            }
            current = prefs.getInt("session_idx", 0);
        } catch (Exception ignored) {}
    }

    void confirmExternal(String url) {
        new AlertDialog.Builder(this)
            .setTitle("Open in another app?")
            .setMessage(url)
            .setPositiveButton("Open", (d, w) -> {
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
                catch (Exception e) { toast("No app can open this link"); }
            })
            .setNegativeButton("Cancel", null).show();
    }

    void startDownload(String url, String ua, String cd, String mime) {
        try {
            String name = URLUtil.guessFileName(url, cd, mime);
            DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
            req.setMimeType(mime);
            if (ua != null) req.addRequestHeader("User-Agent", ua);
            String cookie = CookieManager.getInstance().getCookie(url);
            if (cookie != null) req.addRequestHeader("Cookie", cookie);
            req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
            DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            dm.enqueue(req);
            JSONArray a = loadArray("downloads");
            JSONObject o = new JSONObject();
            o.put("name", name); o.put("url", url); o.put("time", System.currentTimeMillis());
            a.put(o); saveArray("downloads", a);
            toast("Downloading " + name);
        } catch (Exception e) { toast("Download failed: " + e.getMessage()); }
    }

    // ---------- storage ----------
    JSONArray loadArray(String key) {
        try { return new JSONArray(prefs.getString(key, "[]")); }
        catch (Exception e) { return new JSONArray(); }
    }
    void saveArray(String key, JSONArray a) {
        prefs.edit().putString(key, a.toString()).apply();
    }
    void addHistory(String title, String url) {
        JSONArray a = loadArray("history");
        JSONArray out = new JSONArray();
        try {
            JSONObject o = new JSONObject();
            o.put("title", title == null ? url : title); o.put("url", url);
            o.put("time", System.currentTimeMillis()); out.put(o);
            for (int i = 0; i < a.length() && out.length() < 300; i++) {
                JSONObject x = a.optJSONObject(i);
                if (x != null && !x.optString("url").equals(url)) out.put(x);
            }
        } catch (Exception ignored) {}
        saveArray("history", out);
    }
    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    // ---------- dialogs ----------
    void tabsDialog() {
        String[] items = new String[tabs.size() + 2];
        for (int i = 0; i < tabs.size(); i++) {
            Tab t = tabs.get(i);
            items[i] = (i == current ? "● " : "○ ") + (t.incognito ? "[Private] " : "")
                + t.title + "\n" + t.url;
        }
        items[tabs.size()] = "+ New tab";
        items[tabs.size() + 1] = "+ New private tab";
        new AlertDialog.Builder(this).setTitle("Tabs (" + tabs.size() + "/" + MAX_TABS + ") — long-press a tab in list to close via menu")
            .setItems(items, (d, w) -> {
                if (w == tabs.size()) newTab(false, "about:home");
                else if (w == tabs.size() + 1) newTab(true, "about:home");
                else showTab(w);
            })
            .setNeutralButton("Close current", (d, w) -> closeTab(current))
            .setNegativeButton("Cancel", null).show();
    }

    void menuDialog() {
        Tab t = cur();
        String[] items = {
            "New tab", "New private tab", "Close tab",
            "Bookmark this page", "Add to favorites", "Bookmarks", "History", "Downloads",
            "Per-site settings", "Extensions (extension-lite)", "Find in page",
            "Share", "Copy link", "Open externally", "QR scan (intent)",
            "Desktop mode: " + (prefs.getBoolean("desktop_default", false) ? "ON" : "OFF"),
            "Dark web content: " + (prefs.getBoolean("dark_web", false) ? "ON" : "OFF"),
            "Blocked on this page: " + (t == null ? 0 : t.blocked),
            "Settings", "About Venomeum Browser"
        };
        new AlertDialog.Builder(this).setTitle("Venomeum Browser")
            .setItems(items, (d, w) -> {
                switch (w) {
                    case 0: newTab(false, "about:home"); break;
                    case 1: newTab(true, "about:home"); break;
                    case 2: closeTab(current); break;
                    case 3: addToList("bookmarks"); break;
                    case 4: addToList("favorites"); break;
                    case 5: listDialog("Bookmarks", "bookmarks"); break;
                    case 6: listDialog("History", "history"); break;
                    case 7: listDialog("Downloads", "downloads"); break;
                    case 8: perSiteDialog(); break;
                    case 9: extensionsDialog(); break;
                    case 10: findDialog(); break;
                    case 11: sharePage(); break;
                    case 12: copyLink(); break;
                    case 13: if (t != null && !t.home) confirmExternal(t.url); break;
                    case 14: qrScan(); break;
                    case 15: togglePref("desktop_default"); if (t != null && !t.home) { applySiteSettings(t, t.url); t.wv.reload(); } break;
                    case 16: togglePref("dark_web"); if (t != null && !t.home) t.wv.reload(); break;
                    case 17: toast("Blocked " + (t == null ? 0 : t.blocked) + " ad/tracker requests on this page"); break;
                    case 18: settingsDialog(); break;
                    case 19: aboutDialog(); break;
                }
            }).show();
    }

    void togglePref(String key) {
        prefs.edit().putBoolean(key, !prefs.getBoolean(key, false)).apply();
    }

    void addToList(String key) {
        Tab t = cur();
        if (t == null || t.home) { toast("Open a page first"); return; }
        if (t.incognito) { toast("Private tab: not saved"); return; }
        JSONArray a = loadArray(key);
        try {
            JSONObject o = new JSONObject();
            o.put("title", t.title); o.put("url", t.url); a.put(o);
        } catch (Exception ignored) {}
        saveArray(key, a); toast("Saved");
    }

    void listDialog(String title, String key) {
        JSONArray a = loadArray(key);
        if (a.length() == 0) {
            new AlertDialog.Builder(this).setTitle(title)
                .setMessage("Nothing here yet.\n\n✌ VENOMEUM").setPositiveButton("OK", null).show();
            return;
        }
        String[] items = new String[a.length()];
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            items[i] = o == null ? "" : o.optString("title", o.optString("name", o.optString("url")))
                + "\n" + o.optString("url");
        }
        new AlertDialog.Builder(this).setTitle(title)
            .setItems(items, (d, w) -> {
                JSONObject o = a.optJSONObject(w);
                if (o != null) loadIn(cur(), o.optString("url"));
            })
            .setNeutralButton("Clear all", (d, w) -> { saveArray(key, new JSONArray()); toast("Cleared"); })
            .setNegativeButton("Close", null).show();
    }

    void perSiteDialog() {
        Tab t = cur();
        if (t == null || t.home) { toast("Open a site first"); return; }
        String origin = BrowserLogic.originOf(t.url);
        boolean js = prefs.getBoolean("site_js_" + origin, prefs.getBoolean("js_default", true));
        boolean desk = prefs.getBoolean("site_desktop_" + origin, prefs.getBoolean("desktop_default", false));
        boolean ad = prefs.getBoolean("site_adblock_" + origin, prefs.getBoolean("adblock_default", true));
        String[] items = {
            "JavaScript: " + (js ? "ON" : "OFF"),
            "Desktop UA: " + (desk ? "ON" : "OFF"),
            "Ad/tracker blocking: " + (ad ? "ON" : "OFF") + " (blocked " + t.blocked + " here)",
            "Reset site settings"
        };
        new AlertDialog.Builder(this).setTitle("Per-site: " + origin)
            .setItems(items, (d, w) -> {
                SharedPreferences.Editor e = prefs.edit();
                if (w == 0) e.putBoolean("site_js_" + origin, !js);
                else if (w == 1) e.putBoolean("site_desktop_" + origin, !desk);
                else if (w == 2) e.putBoolean("site_adblock_" + origin, !ad);
                else {
                    e.remove("site_js_" + origin); e.remove("site_desktop_" + origin);
                    e.remove("site_adblock_" + origin);
                }
                e.apply(); applySiteSettings(t, t.url); t.wv.reload();
            }).show();
    }

    void settingsDialog() {
        String[] items = {
            "Search engine: " + engine(),
            "Homepage: " + prefs.getString("homepage", "about:home"),
            "JavaScript default: " + (prefs.getBoolean("js_default", true) ? "ON" : "OFF"),
            "Ad blocking default: " + (prefs.getBoolean("adblock_default", true) ? "ON" : "OFF"),
            "Cookies: " + (prefs.getBoolean("cookies", true) ? "ON" : "OFF"),
            "Toolbar: " + (prefs.getBoolean("toolbar_top", false) ? "TOP" : "BOTTOM") + " (restart applies)",
            "Text zoom: " + prefs.getInt("text_zoom", 100) + "%",
            "Clear browsing data"
        };
        new AlertDialog.Builder(this).setTitle("Settings")
            .setItems(items, (d, w) -> {
                switch (w) {
                    case 0: engineDialog(); break;
                    case 1: homepageDialog(); break;
                    case 2: prefs.edit().putBoolean("js_default", !prefs.getBoolean("js_default", true)).apply(); settingsDialog(); break;
                    case 3: prefs.edit().putBoolean("adblock_default", !prefs.getBoolean("adblock_default", true)).apply(); settingsDialog(); break;
                    case 4: {
                        boolean v = !prefs.getBoolean("cookies", true);
                        prefs.edit().putBoolean("cookies", v).apply();
                        CookieManager.getInstance().setAcceptCookie(v);
                        settingsDialog(); break;
                    }
                    case 5: togglePref("toolbar_top"); toast("Restart app to move toolbar"); break;
                    case 6: zoomDialog(); break;
                    case 7: clearData(); break;
                }
            }).show();
    }

    void engineDialog() {
        String[] names = {"DuckDuckGo (default)", "Google", "Bing", "Brave"};
        String[] keys = {"duckduckgo", "google", "bing", "brave"};
        new AlertDialog.Builder(this).setTitle("Search engine")
            .setItems(names, (d, w) -> prefs.edit().putString("engine", keys[w]).apply()).show();
    }

    void homepageDialog() {
        EditText input = new EditText(this);
        input.setText(prefs.getString("homepage", "about:home"));
        input.setTextColor(INK);
        new AlertDialog.Builder(this).setTitle("Homepage (about:home = Venomeum home)")
            .setView(input)
            .setPositiveButton("Save", (d, w) ->
                prefs.edit().putString("homepage", input.getText().toString().trim()).apply())
            .setNegativeButton("Cancel", null).show();
    }

    void zoomDialog() {
        String[] items = {"85%", "100%", "115%", "130%", "150%"};
        int[] vals = {85, 100, 115, 130, 150};
        new AlertDialog.Builder(this).setTitle("Text zoom")
            .setItems(items, (d, w) -> {
                prefs.edit().putInt("text_zoom", vals[w]).apply();
                for (Tab t : tabs) t.wv.getSettings().setTextZoom(vals[w]);
            }).show();
    }

    void clearData() {
        saveArray("history", new JSONArray());
        CookieManager.getInstance().removeAllCookies(null);
        CookieManager.getInstance().flush();
        WebStorage.getInstance().deleteAllData();
        for (Tab t : tabs) { t.wv.clearCache(true); t.wv.clearHistory(); }
        toast("Browsing data cleared");
    }

    void findDialog() {
        Tab t = cur();
        if (t == null || t.home) { toast("Open a page first"); return; }
        EditText input = new EditText(this); input.setTextColor(INK);
        new AlertDialog.Builder(this).setTitle("Find in page").setView(input)
            .setPositiveButton("Find", (d, w) -> t.wv.findAllAsync(input.getText().toString()))
            .setNeutralButton("Next", (d, w) -> t.wv.findNext(true))
            .setNegativeButton("Close", (d, w) -> t.wv.clearMatches()).show();
    }

    void sharePage() {
        Tab t = cur(); if (t == null || t.home) return;
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_SUBJECT, t.title);
        i.putExtra(Intent.EXTRA_TEXT, t.url);
        startActivity(Intent.createChooser(i, "Share"));
    }

    void copyLink() {
        Tab t = cur(); if (t == null) return;
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("url", t.url));
        toast("Link copied");
    }

    void qrScan() {
        // No bundled decoder in v0.1.0: delegate to an installed scanner app.
        Intent i = new Intent("com.google.zxing.client.android.SCAN");
        i.putExtra("SCAN_MODE", "QR_CODE_MODE");
        try { startActivityForResult(i, REQ_QR); }
        catch (Exception e) {
            new AlertDialog.Builder(this).setTitle("QR scanner")
                .setMessage("No QR scanner app found. Venomeum Browser v0.1.0 scans via an installed scanner intent (no bundled decoder yet). Install any ZXing-compatible scanner, or paste the link in the address bar.")
                .setPositiveButton("OK", null).show();
        }
    }

    void aboutDialog() {
        new AlertDialog.Builder(this).setTitle("Venomeum Browser v0.1.0")
            .setMessage("✌ VENOMEUM\n\nOriginal clean-room WebView browser.\n"
                + "UX model inspired by Via (lightweight, per-site config). "
                + "Extension model inspired by Kiwi Browser (extension-lite subset). "
                + "Not a Via fork, not Chromium; no Via/Kiwi code or assets copied.\n\n"
                + "Theme: Venomeum Wallet selective monochrome halftone.\n\n"
                + "Credits:\nmuse.ai — main builder\ngemini.google.com — UI/UX\nclaude.ai — auditor\n\n"
                + "No keys are held in this browser. Use Venomeum Wallet for signing.\n"
                + "https://github.com/venomeum/venomeum-wallet")
            .setPositiveButton("OK", null).show();
    }

    // ---------- extension-lite (Kiwi model, documented subset) ----------
    void extensionsDialog() {
        JSONArray exts = loadArray("extensions");
        List<String> labels = new ArrayList<>();
        labels.add("＋ Install from file (.user.js or .zip)");
        labels.add("ℹ Extension-lite limits");
        for (int i = 0; i < exts.length(); i++) {
            JSONObject o = exts.optJSONObject(i);
            if (o != null) labels.add((o.optBoolean("enabled", true) ? "● " : "○ ")
                + o.optString("name", "Extension") + " (" + o.optString("type") + ")");
        }
        new AlertDialog.Builder(this).setTitle("Extensions (extension-lite)")
            .setItems(labels.toArray(new String[0]), (d, w) -> {
                if (w == 0) pickExtensionFile();
                else if (w == 1) extensionLimitsDialog();
                else extensionItemDialog(w - 2);
            }).show();
    }

    void extensionLimitsDialog() {
        new AlertDialog.Builder(this).setTitle("Extension-lite subset")
            .setMessage("Supported:\n• Userscripts (.user.js) with @name/@match/@include\n"
                + "• Unpacked extension .zip with manifest.json content_scripts (js/css + matches)\n"
                + "• Match patterns: *://*.domain/* style subset, <all_urls>\n"
                + "• GM_addStyle and GM_log shims\n"
                + "• Injection at page start (best effort) and page finish\n\n"
                + "NOT supported (no fake claims):\n• Chrome Web Store / remote install\n"
                + "• background pages, popup UI, chrome.* APIs, webRequest, native messaging\n"
                + "• Extensions needing those APIs will not work.\n\n"
                + "Only install scripts you trust: they run inside pages you visit.")
            .setPositiveButton("OK", null).show();
    }

    void extensionItemDialog(int idx) {
        JSONArray exts = loadArray("extensions");
        JSONObject o = exts.optJSONObject(idx);
        if (o == null) return;
        String[] items = {
            o.optBoolean("enabled", true) ? "Disable" : "Enable", "Remove"
        };
        new AlertDialog.Builder(this).setTitle(o.optString("name", "Extension"))
            .setItems(items, (d, w) -> {
                try {
                    if (w == 0) o.put("enabled", !o.optBoolean("enabled", true));
                    else exts.remove(idx);
                    saveArray("extensions", exts);
                } catch (Exception ignored) {}
                extensionsDialog();
            }).show();
    }

    void pickExtensionFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        try { startActivityForResult(i, REQ_FILE); }
        catch (Exception e) { toast("No file picker available"); }
    }

    @Override protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (result != RESULT_OK || data == null) return;
        if (req == REQ_QR) {
            String contents = data.getStringExtra("SCAN_RESULT");
            if (contents != null)
                loadIn(cur(), BrowserLogic.normalizeInput(contents, engine()));
            return;
        }
        if (req == REQ_FILE && data.getData() != null) {
            try (InputStream is = getContentResolver().openInputStream(data.getData())) {
                byte[] bytes = readAll(is);
                if (bytes.length > 5_000_000) { toast("File too large (5MB limit)"); return; }
                installExtension(bytes);
            } catch (Exception e) { toast("Install failed: " + e.getMessage()); }
        }
    }

    void installExtension(byte[] bytes) throws Exception {
        JSONObject ext = new JSONObject();
        boolean isZip = bytes.length > 2 && bytes[0] == 'P' && bytes[1] == 'K';
        if (isZip) {
            Map<String, String> files = new HashMap<>();
            ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(bytes));
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.isDirectory()) continue;
                byte[] content = readAll(zis);
                if (content.length <= 2_000_000)
                    files.put(entry.getName(), new String(content, StandardCharsets.UTF_8));
            }
            String manifestText = null; String prefix = "";
            for (Map.Entry<String, String> e : files.entrySet()) {
                if (e.getKey().endsWith("manifest.json")) {
                    manifestText = e.getValue();
                    prefix = e.getKey().substring(0, e.getKey().length() - "manifest.json".length());
                    break;
                }
            }
            if (manifestText == null) { toast("No manifest.json in zip"); return; }
            JSONObject manifest = new JSONObject(manifestText);
            JSONArray matches = new JSONArray(), jsAll = new JSONArray(), cssAll = new JSONArray();
            JSONArray scripts = manifest.optJSONArray("content_scripts");
            if (scripts != null) {
                for (int i = 0; i < scripts.length(); i++) {
                    JSONObject cs = scripts.optJSONObject(i);
                    if (cs == null) continue;
                    JSONArray m = cs.optJSONArray("matches");
                    if (m != null) for (int j = 0; j < m.length(); j++) matches.put(m.optString(j));
                    JSONArray js = cs.optJSONArray("js");
                    if (js != null) for (int j = 0; j < js.length(); j++) {
                        String code = files.get(prefix + js.optString(j));
                        if (code != null) jsAll.put(code);
                    }
                    JSONArray css = cs.optJSONArray("css");
                    if (css != null) for (int j = 0; j < css.length(); j++) {
                        String code = files.get(prefix + css.optString(j));
                        if (code != null) cssAll.put(code);
                    }
                }
            }
            if (matches.length() == 0) { toast("No content_scripts matches found"); return; }
            ext.put("name", manifest.optString("name", "Extension"));
            ext.put("type", "zip content-scripts");
            ext.put("matches", matches); ext.put("js", jsAll); ext.put("css", cssAll);
        } else {
            String code = new String(bytes, StandardCharsets.UTF_8);
            String name = "Userscript";
            JSONArray matches = new JSONArray();
            for (String line : code.split("\n")) {
                String l = line.trim();
                if (l.startsWith("// @name")) name = l.substring(8).trim();
                else if (l.startsWith("// @match")) matches.put(l.substring(9).trim());
                else if (l.startsWith("// @include")) matches.put(l.substring(11).trim());
                if (l.contains("==/UserScript==")) break;
            }
            if (matches.length() == 0) matches.put("*://*/*");
            JSONArray jsAll = new JSONArray(); jsAll.put(code);
            ext.put("name", name); ext.put("type", "userscript");
            ext.put("matches", matches); ext.put("js", jsAll); ext.put("css", new JSONArray());
        }
        ext.put("enabled", true);
        JSONArray exts = loadArray("extensions");
        exts.put(ext); saveArray("extensions", exts);
        toast("Installed: " + ext.optString("name"));
    }

    void injectExtensions(Tab tab, String url) {
        if (url == null || !(url.startsWith("http://") || url.startsWith("https://"))) return;
        JSONArray exts = loadArray("extensions");
        for (int i = 0; i < exts.length(); i++) {
            JSONObject o = exts.optJSONObject(i);
            if (o == null || !o.optBoolean("enabled", true)) continue;
            JSONArray matches = o.optJSONArray("matches");
            boolean hit = false;
            if (matches != null)
                for (int j = 0; j < matches.length(); j++)
                    if (BrowserLogic.matchPattern(matches.optString(j), url)) { hit = true; break; }
            if (!hit) continue;
            StringBuilder sb = new StringBuilder();
            sb.append("(function(){try{");
            sb.append("window.GM_addStyle=function(css){var s=document.createElement('style');")
              .append("s.textContent=css;(document.head||document.documentElement).appendChild(s);};");
            sb.append("window.GM_log=function(m){console.log('[Venomeum ext]',m);};");
            JSONArray css = o.optJSONArray("css");
            if (css != null) for (int j = 0; j < css.length(); j++)
                sb.append("GM_addStyle(").append(JSONObject.quote(css.optString(j))).append(");");
            JSONArray js = o.optJSONArray("js");
            if (js != null) for (int j = 0; j < js.length(); j++)
                sb.append("\n").append(js.optString(j)).append("\n");
            sb.append("}catch(e){console.log('[Venomeum ext error]',e);}})();");
            tab.wv.evaluateJavascript(sb.toString(), null);
        }
    }
}
