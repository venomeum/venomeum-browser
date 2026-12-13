package io.venomeum.browser;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.DownloadManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.LayoutInflater;
import android.os.Message;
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
import android.widget.SeekBar;
import android.widget.Switch;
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
 * Venomeum Browser v0.3.1 — original clean-room WebView browser.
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
    static final int BORDER = Color.parseColor("#262626");   // v0.2.0 OLED 1px borders
    static final int DIVIDER = Color.parseColor("#242424");  // chrome/WebView divider
    static final int HANDLE = Color.parseColor("#3A3A3A");

    static class Tab {
        WebView wv; boolean incognito; boolean home = true;
        int blocked; String title = "Home"; String url = "about:home";
        long lastUsed = System.currentTimeMillis();
    }

    final List<Tab> tabs = new ArrayList<>();
    int current = 0;
    SharedPreferences prefs;
    Set<String> blocklist = new HashSet<>();
    LinearLayout root, toolbar;
    FrameLayout container;
    LinearLayout homeView;
    EditText address;
    EditText homeSearch;
    Button tabsBtn, refreshBtn, siteBtn, privateBadge;
    String pendingUrl; boolean pendingIncognito; // tab-limit pending link buffer
    // Private-tab per-site overrides: session-only, never persisted.
    final Map<String, Boolean> privateSite = new HashMap<>();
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
            newTab(false, in.getData().toString(), true);
        } else {
            restoreSession();
        }
        if (tabs.isEmpty()) newTab(false, prefs.getString("homepage", "about:home"));
        showTab(Math.min(current, tabs.size() - 1));
    }

    @Override protected void onNewIntent(Intent in) {
        super.onNewIntent(in);
        if (in != null && Intent.ACTION_VIEW.equals(in.getAction()) && in.getData() != null)
            newTab(false, in.getData().toString(), true);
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
    int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    GradientDrawable box(int fill, int stroke, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill); g.setCornerRadius(dp(radiusDp));
        g.setStroke(Math.max(1, dp(1) / 2), stroke);
        return g;
    }
    View divider() {
        View v = new View(this);
        v.setBackgroundColor(DIVIDER);
        v.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1) / 2)));
        return v;
    }
    Button btn(String label) {
        Button b = new Button(this);
        b.setText(label); b.setTextColor(INK);
        b.setBackground(box(SURFACE, BORDER, 8));
        b.setAllCaps(false); b.setMinWidth(0); b.setPadding(18, 8, 18, 8);
        return b;
    }
    TextView tv(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        t.setPadding(24, 14, 24, 14);
        return t;
    }

    // v0.3.1 Via-style chrome: address row + standardized 5-button toolbar
    // (Back / Forward / Home / Tabs badge / Menu), each 48dp, evenly spaced.
    TextView iconBtn(String glyph, String desc) {
        TextView b = new TextView(this);
        b.setText(glyph); b.setTextColor(INK); b.setTextSize(22); b.setTypeface(android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL));
        b.setGravity(Gravity.CENTER);
        b.setContentDescription(desc);
        b.setBackground(box(Color.TRANSPARENT, Color.TRANSPARENT, 8));
        b.setLayoutParams(new LinearLayout.LayoutParams(0, dp(45), 1f));
        return b;
    }

    void buildUi() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        // Gesture/navigation inset padding: chrome never clips at screen edge.
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(0, 0, 0, insets.getSystemWindowInsetBottom());
            return insets;
        });

        container = new FrameLayout(this);
        container.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100); progress.setVisibility(View.GONE);

        // Address row: site icon, PRIVATE badge, pill address, refresh/stop.
        LinearLayout addressRow = new LinearLayout(this);
        addressRow.setOrientation(LinearLayout.HORIZONTAL);
        addressRow.setBackgroundColor(Color.parseColor("#E6121212")); // translucent overlay chrome
        addressRow.setGravity(Gravity.CENTER_VERTICAL);
        addressRow.setPadding(dp(10), dp(4), dp(10), dp(4));
        siteBtn = btn("◉");
        siteBtn.setContentDescription("Site controls");
        siteBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
        privateBadge = btn("PRIVATE");
        privateBadge.setTextSize(10); privateBadge.setVisibility(View.GONE);
        address = new EditText(this);
        address.setHint("Search or type URL");
        address.setHintTextColor(MUTED); address.setTextColor(INK);
        address.setBackground(box(BG2, BORDER, 24)); // pill, 1px #262626
        address.setSingleLine(true);
        address.setPadding(dp(16), dp(6), dp(16), dp(6)); address.setTextSize(14);
        address.setImeOptions(EditorInfo.IME_ACTION_GO);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(0, dp(40), 1f);
        alp.setMargins(dp(6), 0, dp(6), 0);
        address.setLayoutParams(alp);
        refreshBtn = btn("↻");
        refreshBtn.setContentDescription("Reload or stop");
        refreshBtn.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
        addressRow.addView(siteBtn); addressRow.addView(privateBadge);
        addressRow.addView(address); addressRow.addView(refreshBtn);

        // Standardized 5-button toolbar.
        toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setBackgroundColor(Color.parseColor("#E6121212"));
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(4), 0, dp(4), 0);
        TextView back = iconBtn("‹", "Back");
        TextView fwd = iconBtn("›", "Forward");
        TextView home = iconBtn("⌂", "Home");
        tabsBtn = btn("1"); // rounded-square badge with open-tab count
        tabsBtn.setContentDescription("Tabs");
        tabsBtn.setTextSize(14);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, dp(45), 1f);
        tabsBtn.setLayoutParams(tlp);
        TextView menu = iconBtn("☰", "Menu");
        toolbar.addView(back); toolbar.addView(fwd); toolbar.addView(home);
        toolbar.addView(tabsBtn); toolbar.addView(menu);

        back.setOnClickListener(v -> { Tab t = cur(); if (t != null && t.wv.canGoBack()) t.wv.goBack(); });
        fwd.setOnClickListener(v -> { Tab t = cur(); if (t != null && t.wv.canGoForward()) t.wv.goForward(); });
        home.setOnClickListener(v -> loadIn(cur(), "about:home"));
        refreshBtn.setOnClickListener(v -> {
            Tab t = cur(); if (t == null || t.home) return;
            if (progress.getVisibility() == View.VISIBLE) t.wv.stopLoading(); else t.wv.reload();
        });
        siteBtn.setOnClickListener(v -> perSiteSheet());
        privateBadge.setOnClickListener(v -> perSiteSheet());
        tabsBtn.setOnClickListener(v -> tabsDialog());
        menu.setOnClickListener(v -> menuDialog());
        address.setOnEditorActionListener((v, action, ev) -> {
            loadIn(cur(), BrowserLogic.normalizeInput(address.getText().toString(), engine()));
            address.clearFocus();
            return true;
        });
        address.setOnFocusChangeListener((v, focus) -> {
            if (focus) address.selectAll();
            address.setBackground(box(BG2, focus ? INK : BORDER, 24));
        });

        LinearLayout chrome = new LinearLayout(this);
        chrome.setOrientation(LinearLayout.VERTICAL);
        chrome.addView(addressRow); chrome.addView(toolbar);
        boolean top = prefs.getBoolean("toolbar_top", false);
        // 1px divider keeps chrome distinct from bright web pages (v0.2.0)
        if (top) { root.addView(chrome); root.addView(divider()); root.addView(progress); root.addView(container); }
        else { root.addView(container); root.addView(progress); root.addView(divider()); root.addView(chrome); }
        setContentView(root);
        root.requestApplyInsets();
    }

    // v0.3.1 Via-style start page: minimal top bar, centered mark, pill
    // search, dense 6-column monogram quick-link grid (18 = even 3 rows).
    void rebuildHome() {
        if (homeView != null) container.removeView(homeView);
        homeView = new LinearLayout(this);
        homeView.setOrientation(LinearLayout.VERTICAL);
        homeView.setBackgroundColor(BG); // motif only here/About/empty
        ScrollView scroll = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(dp(16), dp(4), dp(16), dp(24));

        // Minimal top bar: search trigger | Homepage | QR
        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        TextView searchIcon = iconBtn("⌕", "Search");
        searchIcon.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        TextView homepageLabel = tv("Homepage", 15, INK);
        homepageLabel.setGravity(Gravity.CENTER);
        homepageLabel.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView qr = iconBtn("▣", "QR scanner");
        qr.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
        searchIcon.setOnClickListener(v -> { if (homeSearch != null) homeSearch.requestFocus(); });
        qr.setOnClickListener(v -> qrScan());
        topBar.addView(searchIcon); topBar.addView(homepageLabel); topBar.addView(qr);
        col.addView(topBar);

        try (InputStream is = getAssets().open("halftone-motif.jpg")) {
            Bitmap bmp = BitmapFactory.decodeStream(is);
            ImageView iv = new ImageView(this);
            iv.setImageBitmap(bmp);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(120), dp(120));
            ilp.gravity = Gravity.CENTER_HORIZONTAL;
            ilp.setMargins(0, dp(12), 0, dp(4));
            iv.setLayoutParams(ilp);
            col.addView(iv);
        } catch (Exception ignored) {}
        TextView brand = tv("VENOMEUM", 18, INK); brand.setLetterSpacing(0.18f);
        brand.setGravity(Gravity.CENTER); brand.setPadding(0, 0, 0, 0);
        col.addView(brand);
        TextView sub = tv("Lightweight · private · extension-lite", 12, MUTED);
        sub.setGravity(Gravity.CENTER); sub.setPadding(0, dp(2), 0, dp(16));
        col.addView(sub);

        homeSearch = new EditText(this);
        homeSearch.setHint("Search or type URL");
        homeSearch.setHintTextColor(MUTED); homeSearch.setTextColor(INK);
        homeSearch.setBackground(box(BG2, BORDER, 24)); // pill, 1px #262626
        homeSearch.setSingleLine(true);
        homeSearch.setPadding(dp(18), dp(10), dp(18), dp(10));
        homeSearch.setImeOptions(EditorInfo.IME_ACTION_GO);
        homeSearch.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(45)));
        homeSearch.setOnFocusChangeListener((v, focus) ->
            homeSearch.setBackground(box(BG2, focus ? INK : BORDER, 24)));
        homeSearch.setOnEditorActionListener((v, a, e) -> {
            loadIn(cur(), BrowserLogic.normalizeInput(homeSearch.getText().toString(), engine()));
            return true;
        });
        col.addView(homeSearch);

        TextView ql = tv("Quick links", 13, MUTED);
        ql.setPadding(0, dp(16), 0, dp(4));
        ql.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        col.addView(ql);

        String[][] links = {
            {"Venomeum", "https://venomeum.github.io/"},
            {"Wallet", "https://github.com/venomeum/venomeum-wallet"},
            {"GitHub", "https://github.com/venomeum"},
            {"Search", "https://duckduckgo.com/"},
            {"Wiki", "https://en.wikipedia.org/"},
            {"Extensions", "venomeum://extensions"},
            {"Browser", "https://github.com/venomeum/venomeum-browser"},
            {"Arc", "https://testnet.arcscan.app"},
            {"Robinhood", "https://explorer.testnet.chain.robinhood.com"},
            {"LitVM", "https://explorer.testnet.liteforge.zeeve.net"},
            {"DogeOS", "https://dogeos-testnet.l2scan.co"},
            {"Faucet", "https://faucet.circle.com"},
            {"DogeTap", "https://faucet.testnet.dogeos.com"},
            {"Sepolia", "https://sepolia.etherscan.io"},
            {"BaseSep", "https://sepolia.basescan.org"},
            {"Solana", "https://explorer.solana.com/?cluster=devnet"},
            {"Zora", "https://zora.co/@venomeum"},
            {"Mint", "https://venomeum.github.io/mint.html"},
        };
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(6);
        grid.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        for (int i = 0; i < links.length; i++) {
            final String label = links[i][0], url = links[i][1];
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setPadding(0, dp(8), 0, dp(8));
            cell.setContentDescription(label);
            TextView mono = new TextView(this);
            mono.setText(BrowserLogic.monogramFor(label, url));
            mono.setTextColor(INK); mono.setTextSize(15);
            mono.setGravity(Gravity.CENTER);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(SURFACE);
            circle.setStroke(Math.max(1, dp(1) / 2), BORDER);
            mono.setBackground(circle);
            mono.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(48)));
            TextView lab = new TextView(this);
            lab.setText(label); lab.setTextColor(MUTED); lab.setTextSize(11);
            lab.setGravity(Gravity.CENTER); lab.setSingleLine(true);
            lab.setEllipsize(android.text.TextUtils.TruncateAt.END);
            lab.setPadding(0, dp(4), 0, 0);
            cell.addView(mono); cell.addView(lab);
            GridLayout.LayoutParams glp = new GridLayout.LayoutParams(
                GridLayout.spec(i / 6), GridLayout.spec(i % 6, 1f));
            glp.width = 0;
            glp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            cell.setLayoutParams(glp);
            cell.setOnClickListener(v -> {
                if (url.equals("venomeum://extensions")) extensionsDialog();
                else loadIn(cur(), url);
            });
            grid.addView(cell);
        }
        col.addView(grid);

        JSONArray favs = loadArray("favorites");
        if (favs.length() > 0) {
            TextView fh = tv("Favorites (long-press to remove)", 13, MUTED);
            fh.setPadding(0, dp(18), 0, dp(8));
            fh.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            col.addView(fh);
            for (int i = 0; i < favs.length(); i++) {
                JSONObject o = favs.optJSONObject(i);
                if (o == null) continue;
                final int idx = i;
                Button b = btn(o.optString("title", o.optString("url")));
                b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
                blp.setMargins(0, dp(3), 0, dp(3));
                b.setLayoutParams(blp);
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
        s.setSupportZoom(true); s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(false); s.setBuiltInZoomControls(true); s.setDisplayZoomControls(false);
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
            @Override public boolean onCreateWindow(WebView v, boolean dialog,
                    boolean userGesture, Message resultMsg) {
                // target=_blank / window.open: internal-link trigger (v0.2.1).
                WebView transport = new WebView(MainActivity.this);
                transport.setWebViewClient(new WebViewClient() {
                    @Override public boolean shouldOverrideUrlLoading(
                            WebView tv, WebResourceRequest req) {
                        String u = req.getUrl().toString();
                        if (u.startsWith("http://") || u.startsWith("https://"))
                            newTab(tab.incognito, u,
                                BrowserLogic.TAB_SOURCE_INTERNAL_LINK);
                        else confirmExternal(u);
                        return true;
                    }
                });
                WebView.WebViewTransport t =
                    (WebView.WebViewTransport) resultMsg.obj;
                t.setWebView(transport);
                resultMsg.sendToTarget();
                return true;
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
                boolean adblock = siteBool(tab, "adblock", origin,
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
                String host = BrowserLogic.hostOf(e.getUrl());
                new AlertDialog.Builder(MainActivity.this)
                    .setTitle("Connection blocked — certificate problem")
                    .setMessage("Venomeum could not verify that " + (host.isEmpty() ? "this site" : host)
                        + " is really who it claims to be (its TLS certificate failed checking), "
                        + "so the page was not loaded. This can happen on a misconfigured site, "
                        + "or if someone is intercepting the connection. Nothing was sent to the site.\n\n"
                        + e.getUrl() + "\n\nGo back, or check the address and try again later.")
                    .setPositiveButton("Go back safely", null).show();
            }
        });
        wv.setDownloadListener((url, ua, cd, mime, len) -> startDownload(url, ua, cd, mime));
        return wv;
    }

    // Per-site setting resolution: private overrides are session-only (memory),
    // normal overrides persist per origin; both win over the global default.
    Boolean siteOverride(Tab tab, String kind, String origin) {
        if (origin == null || origin.isEmpty()) return null;
        if (tab != null && tab.incognito) return privateSite.get(kind + "_" + origin);
        String key = "site_" + kind + "_" + origin;
        return prefs.contains(key) ? prefs.getBoolean(key, false) : null;
    }
    boolean siteBool(Tab tab, String kind, String origin, boolean globalDefault) {
        return BrowserLogic.resolveSiteSetting(siteOverride(tab, kind, origin), globalDefault);
    }
    void setSiteBool(Tab tab, String kind, String origin, boolean value) {
        if (tab.incognito) privateSite.put(kind + "_" + origin, value);
        else prefs.edit().putBoolean("site_" + kind + "_" + origin, value).apply();
    }
    boolean hasSiteOverride(Tab tab, String origin) {
        return siteOverride(tab, "js", origin) != null
            || siteOverride(tab, "desktop", origin) != null
            || siteOverride(tab, "adblock", origin) != null;
    }
    void resetSite(Tab tab, String origin) {
        if (tab.incognito) {
            privateSite.remove("js_" + origin);
            privateSite.remove("desktop_" + origin);
            privateSite.remove("adblock_" + origin);
        } else {
            prefs.edit().remove("site_js_" + origin)
                .remove("site_desktop_" + origin)
                .remove("site_adblock_" + origin).apply();
        }
    }

    void applySiteSettings(Tab tab, String url) {
        String origin = BrowserLogic.originOf(url);
        WebSettings s = tab.wv.getSettings();
        s.setJavaScriptEnabled(siteBool(tab, "js", origin,
            prefs.getBoolean("js_default", true)));
        boolean desktop = siteBool(tab, "desktop", origin,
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

    void newTab(boolean incognito, String url) { newTab(incognito, url, false); }

    void newTab(boolean incognito, String url, boolean external) {
        newTab(incognito, url, external
            ? BrowserLogic.TAB_SOURCE_EXTERNAL_INTENT
            : BrowserLogic.TAB_SOURCE_NEW_BUTTON);
    }

    void newTab(boolean incognito, String url, int source) {
        if (tabs.size() >= MAX_TABS) { tabLimitPrompt(incognito, url, source); return; }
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
        cur().lastUsed = System.currentTimeMillis();
        tabsBtn.setText(String.valueOf(tabs.size()));
        privateBadge.setVisibility(cur().incognito ? View.VISIBLE : View.GONE);
        siteBtn.setText(cur().incognito ? "◐"
            : cur().url.startsWith("https://") ? "◉"
            : cur().url.startsWith("http://") ? "⚠" : "◎");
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
        if (pendingUrl != null && tabs.size() < MAX_TABS) {
            String url = pendingUrl; boolean inc = pendingIncognito;
            pendingUrl = null;
            toast("Opening pending link");
            newTab(inc, url);
        }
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
        String scheme = BrowserLogic.schemeOf(url);
        String host = BrowserLogic.hostOf(url);
        boolean walletish = scheme.contains("wallet") || scheme.contains("venomeum")
            || scheme.equals("ethereum") || scheme.equals("wc") || url.toLowerCase().contains("sign");
        String msg = "This page wants to leave Venomeum Browser and open another app.\n\n"
            + "Scheme: " + (scheme.isEmpty() ? "(none)" : scheme + "://")
            + (host.isEmpty() ? "" : "\nTarget: " + host)
            + "\nLink: " + url
            + (walletish ? "\n\nWallet boundary: no keys live in this browser and it never signs. "
                + "Signing, if any, happens in Venomeum Wallet — check what it asks you to approve there."
                : "\n\nOnly continue if you expected this handoff.");
        new AlertDialog.Builder(this)
            .setTitle("Open in another app?")
            .setMessage(msg)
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
    // 12-tab limit recovery prompt (v0.2.1: dialog_tab_limit.xml spec).
    void tabLimitPrompt(boolean incognito, String url, int source) {
        View col = LayoutInflater.from(this).inflate(R.layout.dialog_tab_limit, null);
        TextView preview = col.findViewById(R.id.tvIncomingUrl);
        if (url != null && !url.equals("about:home")) {
            preview.setVisibility(View.VISIBLE);
            preview.setText(url);
        }
        AlertDialog dlg = new AlertDialog.Builder(this).setView(col).create();
        TextView replace = col.findViewById(R.id.btnReplaceOldest);
        replace.setOnClickListener(v -> {
            dlg.dismiss();
            long[] used = new long[tabs.size()]; boolean[] inc = new boolean[tabs.size()];
            for (int i = 0; i < tabs.size(); i++) { used[i] = tabs.get(i).lastUsed; inc[i] = tabs.get(i).incognito; }
            int victim = BrowserLogic.oldestReplaceableTab(used, inc, current);
            if (victim < 0) { toast("No replaceable tab — private tabs are preserved"); return; }
            Tab t = tabs.remove(victim);
            container.removeView(t.wv); t.wv.destroy();
            if (t.incognito) {
                CookieManager.getInstance().removeAllCookies(null);
                WebStorage.getInstance().deleteAllData();
            }
            newTab(incognito, url == null ? "about:home" : url);
        });
        TextView manage = col.findViewById(R.id.btnManageTabs);
        manage.setOnClickListener(v -> {
            // Single-slot pending queue: auto-opens when a tab closes.
            pendingUrl = url == null ? "about:home" : url; pendingIncognito = incognito;
            dlg.dismiss(); tabsDialog();
        });
        TextView openCurrent = col.findViewById(R.id.btnOpenInCurrent);
        if (BrowserLogic.showOpenInCurrent(source, url)) {
            openCurrent.setVisibility(View.VISIBLE);
            openCurrent.setOnClickListener(v -> {
                dlg.dismiss();
                loadIn(cur(), url);
            });
        }
        TextView cancel = col.findViewById(R.id.btnCancelLimit);
        cancel.setText(BrowserLogic.tabLimitCancelLabel(source));
        cancel.setOnClickListener(v -> dlg.dismiss());
        dlg.show();
    }

    // v0.3.1 translucent overlay tab switcher: compact rows over dimmed page.
    void tabsDialog() {
        Dialog dlg = new Dialog(this, android.R.style.Theme_Translucent_NoTitleBar);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(Color.parseColor("#D90A0A0A")); // translucent overlay (Via-style)
        col.setPadding(dp(16), dp(16), dp(16), dp(12));
        TextView head = tv("Tabs (" + tabs.size() + "/" + MAX_TABS + " total, normal + private)", 15, INK);
        head.setPadding(0, 0, 0, dp(8)); col.addView(head);
        if (pendingUrl != null) {
            TextView pend = tv("Pending link opens when a tab closes:\n" + pendingUrl, 12, MUTED);
            pend.setBackground(box(SURFACE, BORDER, 8));
            pend.setPadding(dp(10), dp(8), dp(10), dp(8));
            col.addView(pend);
        }
        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < tabs.size(); i++) {
            final int idx = i; Tab t = tabs.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(8), dp(4), dp(8)); row.setMinimumHeight(dp(56));
            GradientDrawable bg = box(i == current ? SURFACE : Color.TRANSPARENT,
                t.incognito ? Color.parseColor("#4A4A4A") : Color.TRANSPARENT, 8);
            if (t.incognito) bg.setStroke(Math.max(1, dp(1) / 2),
                Color.parseColor("#4A4A4A"), dp(6), dp(4)); // dashed = private
            row.setBackground(bg);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.setMargins(0, dp(2), 0, dp(2)); row.setLayoutParams(rlp);

            TextView mono = new TextView(this);
            mono.setText(BrowserLogic.monogramFor(t.title, t.url));
            mono.setTextColor(INK); mono.setTextSize(13);
            mono.setGravity(Gravity.CENTER);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(SURFACE2);
            circle.setStroke(Math.max(1, dp(1) / 2), BORDER);
            mono.setBackground(circle);
            mono.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(40)));
            row.addView(mono);

            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams tlp2 = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tlp2.setMargins(dp(12), 0, dp(8), 0);
            texts.setLayoutParams(tlp2);
            TextView title = new TextView(this);
            title.setText((t.incognito ? "◐ PRIVATE · " : "") + t.title);
            title.setTextColor(i == current ? INK : MUTED);
            title.setTextSize(14); title.setSingleLine(true);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            if (i == current) title.setTypeface(null, android.graphics.Typeface.BOLD);
            TextView url = new TextView(this);
            url.setText(t.url); url.setTextColor(MUTED); url.setTextSize(11);
            url.setSingleLine(true);
            url.setEllipsize(android.text.TextUtils.TruncateAt.END);
            texts.addView(title); texts.addView(url);
            row.addView(texts);

            TextView close = iconBtn("✕", "Close tab");
            close.setTextSize(16);
            close.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
            close.setOnClickListener(v -> { dlg.dismiss(); closeTab(idx); });
            row.addView(close);
            row.setOnClickListener(v -> { dlg.dismiss(); showTab(idx); });
            list.addView(row);
        }
        scroll.addView(list);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        col.addView(scroll);

        // Centered + above bottom bar, plus private-tab action.
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER);
        TextView plus = iconBtn("+", "New tab");
        plus.setTextSize(28);
        plus.setLayoutParams(new LinearLayout.LayoutParams(dp(56), dp(52)));
        plus.setOnClickListener(v -> { dlg.dismiss(); newTab(false, "about:home"); });
        Button np = btn("+ Private");
        np.setOnClickListener(v -> { dlg.dismiss(); newTab(true, "about:home"); });
        actions.addView(plus); actions.addView(np);
        col.addView(actions);

        col.setTranslationY(dp(32)); col.setAlpha(0f);
        col.animate().translationY(0).alpha(1f).setDuration(160).start();
        dlg.setContentView(col);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setGravity(Gravity.BOTTOM);
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
            w.setDimAmount(0.85f);
        }
        dlg.show();
    }

    // v0.3.1 slide-up menu sheet: #1A1A1A, 5x2 grid, 2 pages with dots +
    // swipe, Exit + dismiss chevron. All actions wired to existing features.
    void menuDialog() {
        Tab t = cur();
        // {glyph, label, action-id}
        String[][] actions = {
            {"⚙", "Settings", "settings"}, {"◧", "Extensions", "extensions"},
            {"☆", "Add bookmark", "bookmark"}, {"↻", "Reload", "reload"},
            {"⇪", "Share", "share"}, {"⌫", "Clear data", "clear"},
            {"◷", "History", "history"}, {"⌕", "Find in page", "find"},
            {"♥", "Save", "save"}, {"▭", "Desktop site", "desktop"},
            // page 2
            {"+", "New tab", "newtab"}, {"◐", "Private tab", "private"},
            {"✕", "Close tab", "closetab"}, {"☰", "Bookmarks", "bookmarks"},
            {"↓", "Downloads", "downloads"}, {"⧉", "Copy link", "copy"},
            {"↗", "Open externally", "external"}, {"▣", "QR scan", "qr"},
            {"◑", "Dark web", "dark"}, {"◉", "Site controls", "site"},
        };
        Dialog dlg = new Dialog(this, android.R.style.Theme_Translucent_NoTitleBar);
        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setBackground(box(Color.parseColor("#E61A1A1A"), BORDER, 16)); // translucent sheet
        sheet.setPadding(dp(12), dp(16), dp(12), dp(8));

        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(5);
        sheet.addView(grid);

        TextView dots = tv("● ○", 12, MUTED);
        dots.setGravity(Gravity.CENTER);
        dots.setPadding(0, dp(8), 0, dp(4));
        sheet.addView(dots);

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        TextView exit = iconBtn("⏻", "Exit");
        exit.setLayoutParams(new LinearLayout.LayoutParams(dp(52), dp(48)));
        TextView blocked = tv("Blocked here: " + (t == null ? 0 : t.blocked), 11, MUTED);
        blocked.setGravity(Gravity.CENTER);
        blocked.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView dismiss = iconBtn("⌄", "Dismiss");
        dismiss.setLayoutParams(new LinearLayout.LayoutParams(dp(52), dp(48)));
        exit.setOnClickListener(v -> { dlg.dismiss(); finish(); });
        dismiss.setOnClickListener(v -> dlg.dismiss());
        bottom.addView(exit); bottom.addView(blocked); bottom.addView(dismiss);
        sheet.addView(bottom);

        int[] page = {0};
        Runnable[] render = new Runnable[1];
        render[0] = () -> {
            grid.removeAllViews();
            int start = BrowserLogic.menuPageStart(page[0]);
            int end = BrowserLogic.menuPageEnd(page[0], actions.length);
            for (int i = start; i < end; i++) {
                final String id = actions[i][2];
                LinearLayout cell = new LinearLayout(this);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                cell.setPadding(0, dp(8), 0, dp(8));
                cell.setContentDescription(actions[i][1]);
                TextView glyph = new TextView(this);
                glyph.setText(actions[i][0]);
                glyph.setTextColor(INK); glyph.setTextSize(22); glyph.setTypeface(android.graphics.Typeface.create("sans-serif-light", android.graphics.Typeface.NORMAL));
                glyph.setGravity(Gravity.CENTER);
                glyph.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(36)));
                TextView lab = new TextView(this);
                lab.setText(actions[i][1]);
                lab.setTextColor(MUTED); lab.setTextSize(11);
                lab.setGravity(Gravity.CENTER); lab.setSingleLine(true);
                lab.setEllipsize(android.text.TextUtils.TruncateAt.END);
                cell.addView(glyph); cell.addView(lab);
                GridLayout.LayoutParams glp = new GridLayout.LayoutParams(
                    GridLayout.spec((i - start) / 5), GridLayout.spec((i - start) % 5, 1f));
                glp.width = 0;
                glp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                cell.setLayoutParams(glp);
                cell.setOnClickListener(v -> { dlg.dismiss(); menuAction(id); });
                grid.addView(cell);
            }
            dots.setText(page[0] == 0 ? "● ○" : "○ ●");
        };
        render[0].run();
        dots.setOnClickListener(v -> {
            page[0] = (page[0] + 1) % BrowserLogic.menuPageCount(actions.length);
            render[0].run();
        });
        float[] downX = {0};
        sheet.setOnTouchListener((v, ev) -> {
            if (ev.getAction() == MotionEvent.ACTION_DOWN) downX[0] = ev.getX();
            if (ev.getAction() == MotionEvent.ACTION_UP) {
                float dx = ev.getX() - downX[0];
                if (Math.abs(dx) > dp(48)) {
                    int pages = BrowserLogic.menuPageCount(actions.length);
                    page[0] = dx < 0 ? Math.min(pages - 1, page[0] + 1)
                                     : Math.max(0, page[0] - 1);
                    render[0].run();
                    return true;
                }
            }
            return false;
        });

        sheet.setTranslationY(dp(48)); sheet.setAlpha(0f);
        sheet.animate().translationY(0).alpha(1f).setDuration(180).start();
        dlg.setContentView(sheet);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setGravity(Gravity.BOTTOM);
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        }
        dlg.show();
    }

    void menuAction(String id) {
        Tab t = cur();
        switch (id) {
            case "settings": settingsDialog(); break;
            case "extensions": extensionsDialog(); break;
            case "bookmark": addToList("bookmarks"); break;
            case "save": addToList("favorites"); break;
            case "reload": if (t != null && !t.home) t.wv.reload(); break;
            case "share": sharePage(); break;
            case "clear":
                new AlertDialog.Builder(this).setTitle("Clear browsing data?")
                    .setMessage("History, cookies, cache and site data will be cleared. Bookmarks, favorites and extensions stay.")
                    .setPositiveButton("Clear", (d, w) -> clearData())
                    .setNegativeButton("Cancel", null).show();
                break;
            case "history": listDialog("History", "history"); break;
            case "find": findDialog(); break;
            case "desktop":
                if (t != null && !t.home && !BrowserLogic.isInternalUrl(t.url)) {
                    String origin = BrowserLogic.originOf(t.url);
                    boolean now = siteBool(t, "desktop", origin,
                        prefs.getBoolean("desktop_default", false));
                    setSiteBool(t, "desktop", origin, !now);
                    applySiteSettings(t, t.url); t.wv.reload();
                    toast("Desktop site " + (!now ? "ON" : "OFF") + " for this site");
                } else {
                    togglePref("desktop_default");
                    toast("Desktop mode " + (prefs.getBoolean("desktop_default", false) ? "ON" : "OFF"));
                }
                break;
            case "newtab": newTab(false, "about:home"); break;
            case "private": newTab(true, "about:home"); break;
            case "closetab": closeTab(current); break;
            case "bookmarks": listDialog("Bookmarks", "bookmarks"); break;
            case "downloads": listDialog("Downloads", "downloads"); break;
            case "copy": copyLink(); break;
            case "external": if (t != null && !t.home) confirmExternal(t.url); break;
            case "qr": qrScan(); break;
            case "dark":
                togglePref("dark_web");
                if (t != null && !t.home) t.wv.reload();
                toast("Dark web content " + (prefs.getBoolean("dark_web", false) ? "ON" : "OFF"));
                break;
            case "site": perSiteSheet(); break;
        }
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

    // Per-site control bottom sheet (v0.2.1: sheet_per_site_controls.xml spec).
    void perSiteSheet() {
        Tab t = cur();
        if (t == null) return;
        boolean internal = t.home || BrowserLogic.isInternalUrl(t.url);
        String origin = internal ? "" : BrowserLogic.originOf(t.url);
        String host = internal ? "Venomeum home" : BrowserLogic.hostOf(t.url);
        boolean[] initial = {
            siteBool(t, "js", origin, prefs.getBoolean("js_default", true)),
            siteBool(t, "desktop", origin, prefs.getBoolean("desktop_default", false)),
            siteBool(t, "adblock", origin, prefs.getBoolean("adblock_default", true))};
        boolean[] state = initial.clone();
        boolean[] reloaded = {false};
        String[] kinds = {"js", "desktop", "adblock"};

        View col = LayoutInflater.from(this)
            .inflate(R.layout.sheet_per_site_controls, null);
        TextView domain = col.findViewById(R.id.tvSiteHost);
        domain.setText(host.isEmpty() ? t.url : host);
        TextView status = col.findViewById(R.id.tvSiteStatus);
        if (t.incognito) {
            col.findViewById(R.id.tvPrivateBadge).setVisibility(View.VISIBLE);
            col.findViewById(R.id.tvPrivateNote).setVisibility(View.VISIBLE);
        }
        if (!internal && t.url.startsWith("http://"))
            col.findViewById(R.id.tvHttpNote).setVisibility(View.VISIBLE);
        TextView adSub = col.findViewById(R.id.tvAdblockSub);
        adSub.setText("Block known ad and telemetry hosts (blocked " + t.blocked + " here)");

        Switch[] switches = {
            col.findViewById(R.id.swJs),
            col.findViewById(R.id.swDesktopUa),
            col.findViewById(R.id.swAdblock)};
        TextView reloadBtn = col.findViewById(R.id.btnReloadSite);
        TextView resetBtn = col.findViewById(R.id.btnResetSite);
        Runnable refreshFooter = () -> {
            boolean dirty = state[0] != initial[0] || state[1] != initial[1] || state[2] != initial[2];
            reloadBtn.setVisibility(dirty && !internal ? View.VISIBLE : View.GONE);
            boolean custom = hasSiteOverride(t, origin);
            resetBtn.setEnabled(custom && !internal);
            resetBtn.setTextColor(custom && !internal ? INK : Color.parseColor("#4A4A4A"));
            status.setText(BrowserLogic.siteStatusLabel(t.url, custom));
        };
        int[] rowIds = {R.id.rowJs, R.id.rowUa, R.id.rowAdblock};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            Switch sw = switches[i];
            sw.setChecked(state[i]);
            sw.setEnabled(!internal);
            if (internal) col.findViewById(rowIds[i]).setAlpha(0.4f);
            sw.setOnCheckedChangeListener((v, checked) -> {
                state[idx] = checked;
                if (!internal) setSiteBool(t, kinds[idx], origin, checked);
                refreshFooter.run();
            });
        }
        resetBtn.setOnClickListener(v -> {
            if (internal) return;
            resetSite(t, origin);
            state[0] = prefs.getBoolean("js_default", true);
            state[1] = prefs.getBoolean("desktop_default", false);
            state[2] = prefs.getBoolean("adblock_default", true);
            for (int i = 0; i < 3; i++) switches[i].setChecked(state[i]);
            refreshFooter.run();
        });
        refreshFooter.run();

        AlertDialog dlg = new AlertDialog.Builder(this).setView(col).create();
        reloadBtn.setOnClickListener(v -> {
            reloaded[0] = true;
            if (!t.home) { applySiteSettings(t, t.url); t.wv.reload(); }
            dlg.dismiss();
        });
        dlg.setOnDismissListener(d -> {
            boolean dirty = state[0] != initial[0] || state[1] != initial[1] || state[2] != initial[2];
            if (dirty && !reloaded[0] && !t.home && !internal) {
                applySiteSettings(t, t.url); t.wv.reload(); // auto-reload on dismiss
            }
            showTab(current);
        });
        dlg.show();
        Window w = dlg.getWindow();
        if (w != null) {
            w.setGravity(Gravity.BOTTOM);
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        }
    }

    // v0.3.1 flat searchable settings hierarchy: 6 categories, flat 56dp
    // rows with muted current-value sublabels. No feature removed.
    static class SettingRow {
        final String label, value; final Runnable action;
        SettingRow(String l, String v, Runnable a) { label = l; value = v; action = a; }
    }

    void settingsDialog() {
        List<SettingRow> cats = new ArrayList<>();
        cats.add(new SettingRow("General", engine() + " · toolbar "
            + (prefs.getBoolean("toolbar_top", false) ? "top" : "bottom"),
            () -> settingsPage("General", generalSettings())));
        cats.add(new SettingRow("Customization", "text zoom "
            + prefs.getInt("text_zoom", 100) + "% · dark web "
            + (prefs.getBoolean("dark_web", false) ? "on" : "off"),
            () -> settingsPage("Customization", customizationSettings())));
        cats.add(new SettingRow("Privacy", "cookies "
            + (prefs.getBoolean("cookies", true) ? "on" : "off") + " · ad shield "
            + (prefs.getBoolean("adblock_default", true) ? "on" : "off"),
            () -> settingsPage("Privacy", privacySettings())));
        cats.add(new SettingRow("Advanced", "JavaScript "
            + (prefs.getBoolean("js_default", true) ? "on" : "off") + " · desktop "
            + (prefs.getBoolean("desktop_default", false) ? "on" : "off"),
            () -> settingsPage("Advanced", advancedSettings())));
        cats.add(new SettingRow("Scripts", loadArray("extensions").length()
            + " extension-lite installed",
            () -> settingsPage("Scripts", scriptsSettings())));
        cats.add(new SettingRow("About", "Venomeum Browser v0.3.1",
            () -> settingsPage("About", aboutSettings())));
        settingsPage("Settings", cats);
    }

    List<SettingRow> generalSettings() {
        List<SettingRow> r = new ArrayList<>();
        r.add(new SettingRow("Search engine", engine(), this::engineDialog));
        r.add(new SettingRow("Homepage", prefs.getString("homepage", "about:home"),
            this::homepageDialog));
        r.add(new SettingRow("Toolbar position",
            prefs.getBoolean("toolbar_top", false) ? "Top (restart applies)" : "Bottom (restart applies)",
            () -> { togglePref("toolbar_top"); toast("Restart app to move toolbar"); }));
        r.add(new SettingRow("Text zoom", prefs.getInt("text_zoom", 100) + "%", this::zoomDialog));
        return r;
    }
    List<SettingRow> customizationSettings() {
        List<SettingRow> r = new ArrayList<>();
        r.add(new SettingRow("Text zoom", prefs.getInt("text_zoom", 100) + "%", this::zoomDialog));
        r.add(new SettingRow("Dark web content",
            prefs.getBoolean("dark_web", false) ? "On (CSS invert)" : "Off",
            () -> { togglePref("dark_web"); Tab t = cur(); if (t != null && !t.home) t.wv.reload(); }));
        r.add(new SettingRow("Toolbar position",
            prefs.getBoolean("toolbar_top", false) ? "Top (restart applies)" : "Bottom (restart applies)",
            () -> { togglePref("toolbar_top"); toast("Restart app to move toolbar"); }));
        r.add(new SettingRow("Homepage", prefs.getString("homepage", "about:home"),
            this::homepageDialog));
        r.add(new SettingRow("Theme", "Monochrome halftone (home/About/empty only)", this::aboutDialog));
        return r;
    }
    List<SettingRow> privacySettings() {
        List<SettingRow> r = new ArrayList<>();
        r.add(new SettingRow("Cookies", prefs.getBoolean("cookies", true) ? "On" : "Off", () -> {
            boolean v = !prefs.getBoolean("cookies", true);
            prefs.edit().putBoolean("cookies", v).apply();
            CookieManager.getInstance().setAcceptCookie(v);
        }));
        r.add(new SettingRow("Ad & tracker shield default",
            prefs.getBoolean("adblock_default", true) ? "On" : "Off",
            () -> prefs.edit().putBoolean("adblock_default",
                !prefs.getBoolean("adblock_default", true)).apply()));
        r.add(new SettingRow("Per-site controls", "JS / desktop / shield per origin",
            this::perSiteSheet));
        r.add(new SettingRow("History", loadArray("history").length() + " entries",
            () -> listDialog("History", "history")));
        r.add(new SettingRow("Clear browsing data", "History, cookies, cache, site data",
            this::clearData));
        return r;
    }
    List<SettingRow> advancedSettings() {
        List<SettingRow> r = new ArrayList<>();
        r.add(new SettingRow("JavaScript default",
            prefs.getBoolean("js_default", true) ? "On" : "Off",
            () -> prefs.edit().putBoolean("js_default",
                !prefs.getBoolean("js_default", true)).apply()));
        r.add(new SettingRow("Desktop mode default",
            prefs.getBoolean("desktop_default", false) ? "On" : "Off",
            () -> { togglePref("desktop_default"); Tab t = cur();
                if (t != null && !t.home) { applySiteSettings(t, t.url); t.wv.reload(); } }));
        Tab t = cur();
        r.add(new SettingRow("Blocked on this page",
            (t == null ? 0 : t.blocked) + " ad/tracker requests",
            () -> toast("Blocked " + (cur() == null ? 0 : cur().blocked) + " here")));
        r.add(new SettingRow("Downloads", loadArray("downloads").length() + " saved",
            () -> listDialog("Downloads", "downloads")));
        r.add(new SettingRow("Bookmarks", loadArray("bookmarks").length() + " saved",
            () -> listDialog("Bookmarks", "bookmarks")));
        r.add(new SettingRow("QR scan", "Installed scanner intent", this::qrScan));
        return r;
    }
    List<SettingRow> scriptsSettings() {
        List<SettingRow> r = new ArrayList<>();
        r.add(new SettingRow("Extensions (extension-lite)",
            loadArray("extensions").length() + " installed", this::extensionsDialog));
        r.add(new SettingRow("Install script or zip", ".user.js / content-script .zip",
            this::pickExtensionFile));
        r.add(new SettingRow("Extension-lite limits",
            "No Web Store, background pages, or chrome.* APIs",
            this::extensionLimitsDialog));
        return r;
    }
    List<SettingRow> aboutSettings() {
        List<SettingRow> r = new ArrayList<>();
        r.add(new SettingRow("About Venomeum Browser", "v0.3.1 · clean-room WebView",
            this::aboutDialog));
        r.add(new SettingRow("Venomeum Wallet", "Signing lives there, never here",
            () -> loadIn(cur(), "https://github.com/venomeum/venomeum-wallet")));
        r.add(new SettingRow("Source code", "github.com/venomeum/venomeum-browser",
            () -> loadIn(cur(), "https://github.com/venomeum/venomeum-browser")));
        return r;
    }

    void settingsPage(String title, List<SettingRow> rows) {
        Dialog dlg = new Dialog(this, android.R.style.Theme_Translucent_NoTitleBar);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(BG);
        col.setPadding(dp(16), dp(16), dp(16), dp(16));
        TextView head = tv(title, 18, INK);
        head.setPadding(0, 0, 0, dp(10));
        col.addView(head);
        EditText search = new EditText(this);
        search.setHint("Search settings");
        search.setHintTextColor(MUTED); search.setTextColor(INK);
        search.setBackground(box(BG2, BORDER, 24)); // pill search
        search.setSingleLine(true);
        search.setPadding(dp(16), dp(8), dp(16), dp(8));
        search.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        col.addView(search);
        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        col.addView(scroll);
        Runnable[] render = new Runnable[1];
        render[0] = () -> {
            list.removeAllViews();
            String q = search.getText().toString();
            int shown = 0;
            for (SettingRow row : rows) {
                if (!BrowserLogic.settingsMatches(q, row.label, row.value)) continue;
                shown++;
                LinearLayout item = new LinearLayout(this);
                item.setOrientation(LinearLayout.VERTICAL);
                item.setGravity(Gravity.CENTER_VERTICAL);
                item.setMinimumHeight(dp(56));
                item.setPadding(dp(4), dp(8), dp(4), dp(8));
                TextView lab = new TextView(this);
                lab.setText(row.label); lab.setTextColor(INK); lab.setTextSize(15);
                TextView val = new TextView(this);
                val.setText(row.value); val.setTextColor(MUTED); val.setTextSize(12);
                item.addView(lab); item.addView(val);
                item.setOnClickListener(v -> { dlg.dismiss(); row.action.run(); });
                list.addView(item);
                list.addView(divider());
            }
            if (shown == 0) {
                TextView empty = tv("No settings match.\n\n✌ VENOMEUM", 13, MUTED);
                empty.setGravity(Gravity.CENTER);
                list.addView(empty);
            }
        };
        render[0].run();
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) { render[0].run(); }
            public void afterTextChanged(Editable s) {}
        });
        Button close = btn("Close");
        close.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        close.setOnClickListener(v -> dlg.dismiss());
        col.addView(close);
        dlg.setContentView(col);
        Window w = dlg.getWindow();
        if (w != null) w.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT);
        dlg.show();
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
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(BG2); col.setPadding(dp(16), dp(16), dp(16), dp(16));
        TextView label = tv("Text zoom: " + prefs.getInt("text_zoom", 100) + "%", 15, INK);
        label.setPadding(0, 0, 0, dp(8)); col.addView(label);
        SeekBar seek = new SeekBar(this);
        seek.setMin(85); seek.setMax(150);
        seek.setProgress(BrowserLogic.clampTextZoom(prefs.getInt("text_zoom", 100)));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int v, boolean user) {
                label.setText("Text zoom: " + v + "%");
            }
            public void onStartTrackingTouch(SeekBar sb) {}
            public void onStopTrackingTouch(SeekBar sb) {
                int v = BrowserLogic.clampTextZoom(sb.getProgress());
                prefs.edit().putInt("text_zoom", v).apply();
                for (Tab t : tabs) t.wv.getSettings().setTextZoom(v);
            }
        });
        col.addView(seek);
        Button reset = btn("Reset to 100%");
        reset.setOnClickListener(v -> {
            seek.setProgress(100);
            prefs.edit().putInt("text_zoom", 100).apply();
            for (Tab t : tabs) t.wv.getSettings().setTextZoom(100);
            label.setText("Text zoom: 100%");
        });
        col.addView(reset);
        new AlertDialog.Builder(this).setTitle("Text zoom").setView(col)
            .setPositiveButton("Done", null).show();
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
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(box(SURFACE2, BORDER, 8));
        row.setPadding(dp(8), dp(6), dp(8), dp(6));
        EditText input = new EditText(this);
        input.setHint("Find in page"); input.setHintTextColor(MUTED);
        input.setTextColor(INK); input.setSingleLine(true);
        input.setBackground(box(BG2, BORDER, 8));
        input.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView count = tv("0/0", 13, MUTED);
        Button prev = btn("▲"), next = btn("▼"), clear = btn("✕");
        row.addView(input); row.addView(count);
        row.addView(prev); row.addView(next); row.addView(clear);
        t.wv.setFindListener((active, total, done) ->
            count.setText(BrowserLogic.findCountLabel(active, total)));
        input.setOnEditorActionListener((v, a, e) -> {
            t.wv.findAllAsync(input.getText().toString()); return true;
        });
        prev.setOnClickListener(v -> t.wv.findNext(false));
        next.setOnClickListener(v -> {
            if (count.getText().toString().equals("0/0"))
                t.wv.findAllAsync(input.getText().toString());
            else t.wv.findNext(true);
        });
        AlertDialog dlg = new AlertDialog.Builder(this).setView(row).create();
        clear.setOnClickListener(v -> { t.wv.clearMatches(); count.setText("0/0"); dlg.dismiss(); });
        dlg.setOnDismissListener(d -> t.wv.setFindListener(null));
        dlg.show();
        Window w = dlg.getWindow();
        if (w != null) {
            w.setGravity(Gravity.BOTTOM);
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        }
        input.requestFocus();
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
        // No bundled decoder: delegate to an installed scanner app.
        Intent i = new Intent("com.google.zxing.client.android.SCAN");
        i.putExtra("SCAN_MODE", "QR_CODE_MODE");
        try { startActivityForResult(i, REQ_QR); }
        catch (Exception e) {
            new AlertDialog.Builder(this).setTitle("QR scanner")
                .setMessage("No QR scanner app found. Venomeum Browser scans via an installed scanner intent (no bundled decoder yet). Install any ZXing-compatible scanner, or paste the link in the address bar.")
                .setPositiveButton("OK", null).show();
        }
    }

    void aboutDialog() {
        new AlertDialog.Builder(this).setTitle("Venomeum Browser v0.3.1")
            .setMessage("✌ VENOMEUM\n\nOriginal clean-room WebView browser.\n"
                + "UX model inspired by Via (lightweight, per-site config). "
                + "Extension model inspired by Kiwi Browser (extension-lite subset). "
                + "Not a Via fork, not Chromium; no Via/Kiwi code or assets copied.\n\n"
                + "Theme: Venomeum Wallet selective monochrome halftone.\n\n"
                + "Credits:\nmuse.ai — main builder\ngemini.google.com — UI/UX\nclaude.ai — auditor\n\n"
                + "Wallet boundary: no keys are held in this browser and it never signs. Signing happens in Venomeum Wallet — check approvals there.\n"
                + "https://github.com/venomeum/venomeum-wallet")
            .setPositiveButton("OK", null).show();
    }

    // ---------- extension-lite (Kiwi model, documented subset) ----------
    void extensionsDialog() {
        JSONArray exts = loadArray("extensions");
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(BG2); col.setPadding(dp(12), dp(12), dp(12), dp(12));
        TextView head = tv("Extensions (extension-lite)", 16, INK);
        head.setPadding(0, 0, 0, dp(6)); col.addView(head);
        TextView cap = tv("Supports userscripts (.user.js) and content-script .zip bundles. "
            + "Background pages and chrome.* APIs are unsupported. No Chrome Web Store.", 12, MUTED);
        cap.setBackground(box(SURFACE, BORDER, 8));
        cap.setPadding(dp(10), dp(8), dp(10), dp(8));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.setMargins(0, 0, 0, dp(10)); cap.setLayoutParams(clp);
        col.addView(cap);
        AlertDialog[] holder = new AlertDialog[1];
        Button install = btn("＋ Install from file (.user.js or .zip)");
        install.setOnClickListener(v -> { if (holder[0] != null) holder[0].dismiss(); pickExtensionFile(); });
        col.addView(install);
        Button limits = btn("ℹ Extension-lite limits");
        limits.setOnClickListener(v -> extensionLimitsDialog());
        col.addView(limits);
        if (exts.length() == 0) {
            TextView empty = tv("No extensions installed yet.\n\n✌ VENOMEUM", 13, MUTED);
            empty.setGravity(Gravity.CENTER); col.addView(empty);
        }
        for (int i = 0; i < exts.length(); i++) {
            JSONObject o = exts.optJSONObject(i);
            if (o == null) continue;
            final int idx = i;
            JSONArray m = o.optJSONArray("matches");
            StringBuilder patterns = new StringBuilder();
            if (m != null) for (int k = 0; k < m.length(); k++)
                patterns.append(k == 0 ? "" : ", ").append(m.optString(k));
            Button b = btn((o.optBoolean("enabled", true) ? "● " : "○ ")
                + o.optString("name", "Extension") + " (" + o.optString("type") + ")"
                + "\n" + patterns);
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            b.setOnClickListener(v -> { if (holder[0] != null) holder[0].dismiss(); extensionItemDialog(idx); });
            col.addView(b);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(col);
        holder[0] = new AlertDialog.Builder(this).setView(scroll)
            .setNegativeButton("Close", null).create();
        holder[0].show();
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
                if (bytes.length > 5_000_000) {
                    installError("File is larger than the 5 MB extension-lite limit.");
                    return;
                }
                installExtension(bytes);
            } catch (Exception e) {
                installError("The file could not be read as a userscript or extension zip ("
                    + e.getMessage() + ").");
            }
        }
    }

    void installError(String reason) {
        new AlertDialog.Builder(this).setTitle("Could not install extension")
            .setMessage(reason + "\n\nExtension-lite supports userscripts (.user.js) and "
                + "content-script .zip bundles only — no Web Store, background pages, or chrome.* APIs.")
            .setPositiveButton("OK", null).show();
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
            if (manifestText == null) {
                installError(BrowserLogic.validateExtensionZip(false, false, false, 0, 0, 0, null));
                return;
            }
            JSONObject manifest;
            try { manifest = new JSONObject(manifestText); }
            catch (Exception e) {
                installError(BrowserLogic.validateExtensionZip(true, false, false, 0, 0, 0, null));
                return;
            }
            JSONArray matches = new JSONArray(), jsAll = new JSONArray(), cssAll = new JSONArray();
            int[] missing = {0};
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
                        if (code != null) jsAll.put(code); else missing[0]++;
                    }
                    JSONArray css = cs.optJSONArray("css");
                    if (css != null) for (int j = 0; j < css.length(); j++) {
                        String code = files.get(prefix + css.optString(j));
                        if (code != null) cssAll.put(code); else missing[0]++;
                    }
                }
            }
            String badPattern = null;
            for (int i = 0; i < matches.length(); i++) {
                badPattern = BrowserLogic.validateMatchPattern(matches.optString(i));
                if (badPattern != null) break;
            }
            String zipError = BrowserLogic.validateExtensionZip(true, true,
                scripts != null && scripts.length() > 0, matches.length(),
                jsAll.length() + cssAll.length(), missing[0], badPattern);
            if (zipError != null) { installError(zipError); return; }
            ext.put("name", manifest.optString("name", "Extension"));
            ext.put("type", "zip content-scripts");
            ext.put("matches", matches); ext.put("js", jsAll); ext.put("css", cssAll);
        } else {
            String code = new String(bytes, StandardCharsets.UTF_8);
            String scriptError = BrowserLogic.validateUserscript(code);
            if (scriptError != null) { installError(scriptError); return; }
            String name = "Userscript";
            JSONArray matches = new JSONArray();
            for (String line : code.split("\n")) {
                String l = line.trim();
                if (l.startsWith("// @name")) name = l.substring(8).trim();
                else if (l.startsWith("// @match")) matches.put(l.substring(9).trim());
                else if (l.startsWith("// @include")) matches.put(l.substring(11).trim());
                if (l.contains("==/UserScript==")) break;
            }
            for (int i = 0; i < matches.length(); i++) {
                String bad = BrowserLogic.validateMatchPattern(matches.optString(i));
                if (bad != null) { installError(bad); return; }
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
