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
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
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
import android.webkit.GeolocationPermissions;
import android.webkit.HttpAuthHandler;
import android.webkit.RenderProcessGoneDetail;
import android.content.pm.ActivityInfo;
import android.text.InputType;
import android.webkit.JsPromptResult;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.database.Cursor;
import android.net.http.SslCertificate;
import android.print.PrintManager;
import android.provider.Settings;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.drawable.Icon;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Collections;
import java.util.HashMap;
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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Venomeum Browser v0.4.7 — original clean-room WebView browser.
 * UX model inspired by Via (lightweight, per-site config); extension model
 * inspired by Kiwi (extension-lite subset). No Via/Kiwi/Chromium code.
 * Credits: muse.ai main builder, gemini.google.com + grok.com UI/UX,
 * claude.ai auditor.
 */
public class MainActivity extends Activity {
    static final int MAX_TABS = 12;
    static final int REQ_FILE = 41;
    static final int REQ_QR = 42;
    static final int REQ_IMPORT = 43;
    static final int REQ_EXPORT = 44;
    static final int REQ_BACKUP_IMPORT = 45;
    static final int REQ_BACKUP_EXPORT = 46;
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
    // v0.4.2 unified popup tokens: dialogs/menus/sheets share one surface.
    static final int POPUP_SURFACE = Color.parseColor("#171717");
    static final int POPUP_BORDER = Color.parseColor("#2C2C2C");
    static final float POPUP_DIM = 0.55f;

    static class Tab {
        WebView wv; boolean incognito; boolean home = true;
        int blocked; String title = "Home"; String url = "about:home";
        long lastUsed = System.currentTimeMillis();
        final List<String> resources = new ArrayList<>();
        final List<String> netlog = new ArrayList<>();
        int lastScrollY; float touchDownX, touchDownY; boolean pullArmed;
        Bitmap favicon;
        String storePromptUrl; // v0.4.5 Web Store banner shown once per URL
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
    LinearLayout chrome;
    // v0.4.1 ABP engine state
    final Set<String> abpHosts = Collections.synchronizedSet(new HashSet<>());
    final Set<String> abpExceptions = Collections.synchronizedSet(new HashSet<>());
    final List<String[]> cosmeticRules = Collections.synchronizedList(new ArrayList<>());
    int abpRuleCount;
    // v0.4.1 favicon cache (origin -> icon, memory only) + fullscreen + night filter
    final Map<String, Bitmap> faviconCache = new HashMap<>();
    View customView; WebChromeClient.CustomViewCallback customViewCallback;
    View nightOverlay;
    // v0.4.3 toolbar customization / adaptive color / suggestions
    LinearLayout addressRow;
    final Map<String, View> toolbarButtons = new HashMap<>();
    LinearLayout suggestionBox;
    final Handler uiHandler = new Handler(Looper.getMainLooper());
    int suggestionGen;
    Runnable pendingSuggestion;
    // v0.4.5: TLD-aware address bar, cold-start timing, lazy crypto, reader
    volatile java.util.Set<String> tldSet; // assets/tlds.txt, loaded off-thread
    long coldStartMs = -1;
    boolean cryptoModuleLoaded; // wallet/dApp links built only on demand
    boolean applyingCompletion;
    boolean webViewWarningDismissed; // v0.4.7: per-session dismiss
    String normalize(String raw) {
        return BrowserLogic.normalizeInput(raw, engine(), tldSet);
    }

    // ---------- lifecycle ----------
    @Override protected void onCreate(Bundle b) {
        final long createStart = System.nanoTime();
        super.onCreate(b);
        prefs = getSharedPreferences("venomeum-browser", MODE_PRIVATE);
        // v0.4.3 WebView debugging (chrome://inspect), default OFF.
        try { WebView.setWebContentsDebuggingEnabled(
            prefs.getBoolean("webview_debugging", false)); } catch (Exception ignored) {}
        loadBlocklist(); // small built-in list, needed before first page
        // v0.4.5 lazy init: ABP subscription cache + TLD list load off the
        // main thread; browsing/adblock catch up when they land (sets are
        // synchronized). Crypto links are not built at startup at all.
        new Thread(() -> { loadAbpRules(); loadTldList(); }, "vmh-lazy-init").start();
        buildUi();
        Intent in = getIntent();
        String intentUrl = urlFromIntent(in);
        if (intentUrl != null) {
            newTab(false, intentUrl, true);
        } else {
            restoreSession();
        }
        if (tabs.isEmpty()) newTab(false, prefs.getString("homepage", "about:home"));
        showTab(Math.min(current, tabs.size() - 1));
        if (root != null) root.post(() -> {
            coldStartMs = (System.nanoTime() - createStart) / 1000000L;
            prefs.edit().putLong("last_cold_start_ms", coldStartMs).apply();
        });
        checkWebViewHealth();
    }

    @Override protected void onNewIntent(Intent in) {
        super.onNewIntent(in);
        String u = urlFromIntent(in);
        if (u != null) newTab(false, u, true);
    }
    /** VIEW / WEB_SEARCH / SEARCH / SEND text intents (v0.4.1). */
    String urlFromIntent(Intent in) {
        if (in == null) return null;
        String action = in.getAction();
        if (Intent.ACTION_VIEW.equals(action) && in.getData() != null) {
            String d = in.getData().toString();
            if (d.startsWith("file://") || d.startsWith("content://")) return d;
            return d;
        }
        if ("android.intent.action.WEB_SEARCH".equals(action)
                || "android.intent.action.SEARCH".equals(action)) {
            String q = in.getStringExtra("query");
            if (q == null) q = in.getStringExtra(android.app.SearchManager.QUERY);
            if (q != null && !q.trim().isEmpty())
                return normalize(q);
        }
        if (Intent.ACTION_SEND.equals(action)) {
            String text = in.getStringExtra(Intent.EXTRA_TEXT);
            if (text != null && !text.trim().isEmpty())
                return normalize(text.trim());
        }
        return null;
    }
    @Override protected void onDestroy() {
        if (prefs != null && prefs.getBoolean("clear_on_exit", false)) clearData();
        super.onDestroy();
    }

    @Override protected void onPause() { super.onPause(); saveSession(); }

    // v0.4.5 memory trim: drop caches/logs, never tabs or user data.
    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        trimMemory(BrowserLogic.trimAction(level));
    }
    @Override public void onLowMemory() {
        super.onLowMemory();
        trimMemory(2);
    }
    void trimMemory(int action) {
        if (action <= 0) return;
        faviconCache.clear();
        hideSuggestions();
        if (action >= 2) for (Tab t : tabs) { t.resources.clear(); t.netlog.clear(); }
    }
    void loadTldList() {
        try (InputStream is = getAssets().open("tlds.txt")) {
            tldSet = BrowserLogic.parseTldList(
                new String(readAll(is), StandardCharsets.UTF_8));
        } catch (Exception ignored) { /* fallback TLDs in BrowserLogic */ }
    }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_VOLUME_DOWN || code == KeyEvent.KEYCODE_VOLUME_UP) {
            boolean down = code == KeyEvent.KEYCODE_VOLUME_DOWN;
            String act = prefs.getString(down ? "gesture_volume_down" : "gesture_volume_up",
                prefs.getBoolean("volume_scroll", false) ? (down ? "bottom" : "top") : "none");
            if (!"none".equals(act)) { runGestureAction(act); return true; }
        }
        if (code == KeyEvent.KEYCODE_BACK && customView != null) {
            exitFullscreen(); return true;
        }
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

    // v0.4.2 popup helpers: unified surface/border/scrim + 150ms scale/fade.
    LinearLayout popupCard() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(box(POPUP_SURFACE, POPUP_BORDER, 16));
        c.setPadding(dp(20), dp(18), dp(20), dp(16));
        c.setClickable(true); // consume touches: never bubble to scrim dismiss
        return c;
    }
    Dialog showPopup(View content, int gravity) {
        Dialog dlg = new Dialog(this, android.R.style.Theme_Translucent_NoTitleBar);
        FrameLayout wrap = new FrameLayout(this);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(24), dp(24), dp(24), dp(24));
        lp.gravity = gravity;
        wrap.addView(content, lp);
        // Scrim tap dismisses; card taps are consumed by the card itself.
        wrap.setOnClickListener(v -> dlg.dismiss());
        content.setOnClickListener(v -> {});
        dlg.setContentView(wrap);
        dlg.setCanceledOnTouchOutside(true);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT);
            w.setDimAmount(POPUP_DIM);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        }
        content.setScaleX(0.96f); content.setScaleY(0.96f); content.setAlpha(0f);
        content.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(150).start();
        dlg.show();
        return dlg;
    }
    void styleSheetWindow(Dialog dlg, View sheet, int gravity) {
        Window w = dlg.getWindow();
        if (w != null) {
            w.setGravity(gravity);
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                gravity == Gravity.BOTTOM ? WindowManager.LayoutParams.WRAP_CONTENT
                    : WindowManager.LayoutParams.MATCH_PARENT);
            w.setDimAmount(POPUP_DIM);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        sheet.setClickable(true);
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
        addressRow = new LinearLayout(this);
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
        toolbarButtons.clear();
        toolbarButtons.put("back", back); toolbarButtons.put("forward", fwd);
        toolbarButtons.put("home", home); toolbarButtons.put("tabs", tabsBtn);
        toolbarButtons.put("menu", menu);
        applyToolbarCustomization();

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
            hideSuggestions();
            loadIn(cur(), normalize(address.getText().toString()));
            address.clearFocus();
            return true;
        });
        attachSuggestions(address);
        address.setOnFocusChangeListener((v, focus) -> {
            if (focus) address.selectAll();
            address.setBackground(box(BG2, focus ? INK : BORDER, 24));
        });

        chrome = new LinearLayout(this);
        chrome.setOrientation(LinearLayout.VERTICAL);
        chrome.addView(addressRow); chrome.addView(toolbar);
        boolean top = prefs.getBoolean("toolbar_top", false);
        // 1px divider keeps chrome distinct from bright web pages (v0.2.0)
        if (top) { root.addView(chrome); root.addView(divider()); root.addView(progress); root.addView(container); }
        else { root.addView(container); root.addView(progress); root.addView(divider()); root.addView(chrome); }
        // Night filter overlay sits above chrome+content, never intercepts touch.
        FrameLayout shell = new FrameLayout(this);
        shell.addView(root);
        nightOverlay = new View(this);
        nightOverlay.setBackgroundColor(Color.parseColor("#FF8C42"));
        nightOverlay.setAlpha(0f); nightOverlay.setClickable(false); nightOverlay.setFocusable(false);
        shell.addView(nightOverlay, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        suggestionBox = new LinearLayout(this);
        suggestionBox.setOrientation(LinearLayout.VERTICAL);
        suggestionBox.setBackground(box(POPUP_SURFACE, POPUP_BORDER, 16));
        suggestionBox.setPadding(dp(6), dp(6), dp(6), dp(6));
        suggestionBox.setVisibility(View.GONE);
        suggestionBox.setClickable(true);
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.setMargins(dp(12), dp(96), dp(12), dp(96));
        slp.gravity = prefs.getBoolean("toolbar_top", false) ? Gravity.TOP : Gravity.BOTTOM;
        shell.addView(suggestionBox, slp);
        setContentView(shell);
        applyNightFilter();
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
        addWebViewWarningBanner(col);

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
            hideSuggestions();
            loadIn(cur(), normalize(homeSearch.getText().toString()));
            return true;
        });
        attachSuggestions(homeSearch);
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
            {"Crypto Hub", "venomeum://crypto"},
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
                else if (url.equals("venomeum://crypto")) cryptoHubDialog();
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
        // v0.4.7 content-access audit (Android 18 opt-in default): explicit,
        // never platform-default. File/content ON only for local file:// and
        // content:// intents; file-to-file + universal file access OFF.
        s.setAllowFileAccess(BrowserLogic.ALLOW_FILE_ACCESS);
        s.setAllowContentAccess(BrowserLogic.ALLOW_CONTENT_ACCESS);
        s.setAllowFileAccessFromFileURLs(
            BrowserLogic.ALLOW_FILE_ACCESS_FROM_FILE_URLS);
        s.setAllowUniversalAccessFromFileURLs(
            BrowserLogic.ALLOW_UNIVERSAL_ACCESS_FROM_FILE_URLS);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        if (Build.VERSION.SDK_INT >= 26) s.setSafeBrowsingEnabled(true);
        s.setSupportZoom(true); s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(
            !prefs.getBoolean("block_popups", true));
        s.setBlockNetworkImage(prefs.getBoolean("block_images", false));
        s.setLoadsImagesAutomatically(!prefs.getBoolean("block_images", false)
            && !prefs.getBoolean("data_saver", false));
        applyDarkMode(s); s.setBuiltInZoomControls(true); s.setDisplayZoomControls(false);
        s.setLoadWithOverviewMode(true); s.setUseWideViewPort(true);
        s.setTextZoom(prefs.getInt("text_zoom", 100));
        CookieManager.getInstance().setAcceptCookie(prefs.getBoolean("cookies", true));
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv,
            !prefs.getBoolean("block_third_cookies", true));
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
                boolean allowPop = siteBool(tab, "popups", BrowserLogic.originOf(tab.url),
                    !prefs.getBoolean("block_popups", true));
                if (!BrowserLogic.popupAllowed(!allowPop, userGesture)) {
                    toast("Popup blocked");
                    return false;
                }
                // target=_blank / window.open: internal-link trigger (v0.2.1).
                WebView transport = new WebView(MainActivity.this);
                // v0.4.7 audit: same explicit content-access posture.
                transport.getSettings().setAllowFileAccess(
                    BrowserLogic.ALLOW_FILE_ACCESS);
                transport.getSettings().setAllowContentAccess(
                    BrowserLogic.ALLOW_CONTENT_ACCESS);
                transport.getSettings().setAllowFileAccessFromFileURLs(
                    BrowserLogic.ALLOW_FILE_ACCESS_FROM_FILE_URLS);
                transport.getSettings().setAllowUniversalAccessFromFileURLs(
                    BrowserLogic.ALLOW_UNIVERSAL_ACCESS_FROM_FILE_URLS);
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
            @Override public void onGeolocationPermissionsShowPrompt(String origin,
                    GeolocationPermissions.Callback cb) {
                Boolean locOverride = siteOverride(tab, "location", BrowserLogic.originOf(origin));
                if (locOverride != null) { cb.invoke(origin, locOverride, false); return; }
                if (!prefs.getBoolean("location_prompt", true)) { cb.invoke(origin, false, false); return; }
                new AlertDialog.Builder(MainActivity.this)
                    .setTitle("Location request")
                    .setMessage(BrowserLogic.hostOf(origin) + " wants your location.")
                    .setPositiveButton("Allow once", (d, w) -> cb.invoke(origin, true, false))
                    .setNegativeButton("Block", (d, w) -> cb.invoke(origin, false, false))
                    .setOnCancelListener(d -> cb.invoke(origin, false, false)).show();
            }
            @Override public void onReceivedIcon(WebView v, Bitmap icon) {
                if (icon != null) {
                    tab.favicon = icon;
                    String o = BrowserLogic.originOf(tab.url);
                    if (!o.isEmpty()) faviconCache.put(o, icon);
                }
            }
            @Override public void onShowCustomView(View view,
                    WebChromeClient.CustomViewCallback cb) {
                if (customView != null) { cb.onCustomViewHidden(); return; }
                customView = view; customViewCallback = cb;
                view.setBackgroundColor(Color.BLACK);
                ((FrameLayout) getWindow().getDecorView()).addView(view,
                    new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT));
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
                getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
            }
            @Override public void onHideCustomView() { exitFullscreen(); }
            @Override public boolean onJsPrompt(WebView v, String url, String message,
                    String defaultValue, JsPromptResult result) {
                // SECURITY v0.4.1: VMH_ bridge only from top frame (same origin
                // as the tab's main-frame URL); subframe spoofing is rejected.
                if (message != null && message.startsWith("VMH_")
                        && !BrowserLogic.isTrustedPromptUrl(url, tab.url)) {
                    result.cancel();
                    return true;
                }
                if (message != null && message.startsWith("VMH_PICK:")) {
                    String sel = message.substring(9);
                    String filter = BrowserLogic.markAsAdFilter(BrowserLogic.hostOf(url), sel);
                    if (filter != null) { addCustomFilter(filter); toast("Marked as ad: " + filter); v.reload(); }
                    result.confirm("");
                    return true;
                }
                if (message != null && message.startsWith("VMH_CLIPBOARD")) {
                    result.confirm("");
                    if (prefs.getBoolean("clipboard_prompt", true))
                        toast("Page tried to access clipboard (blocked prompt)");
                    return true;
                }
                return false;
            }
            @Override public void onPermissionRequest(PermissionRequest req) {
                new AlertDialog.Builder(MainActivity.this)
                    .setTitle("Site permission request")
                    .setMessage(BrowserLogic.hostOf(req.getOrigin().toString())
                        + " requests: " + String.join(", ", req.getResources()))
                    .setPositiveButton("Allow", (d, w) -> req.grant(req.getResources()))
                    .setNegativeButton("Block", (d, w) -> req.deny())
                    .setOnCancelListener(d -> req.deny()).show();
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
                String host = BrowserLogic.hostOf(url);
                boolean main = req.isForMainFrame();
                if (!main) {
                    synchronized (tab.resources) {
                        if (tab.resources.size() < 400 && !tab.resources.contains(url))
                            tab.resources.add(url);
                    }
                }
                String origin = BrowserLogic.originOf(tab.url);
                boolean adblock = siteBool(tab, "adblock", origin,
                    prefs.getBoolean("adblock_default", true));
                boolean blocked = adblock && !main
                    && !BrowserLogic.isBlockedHost(host, abpExceptions)
                    && (BrowserLogic.isBlockedHost(host, blocklist)
                        || BrowserLogic.isBlockedHost(host, abpHosts));
                boolean allowImages = siteBool(tab, "images", origin,
                    !prefs.getBoolean("block_images", false));
                boolean wifiOnly = siteBool(tab, "wifi_images", origin,
                    prefs.getBoolean("wifi_only_images", false));
                boolean imagesOk = BrowserLogic.imagesAllowed(allowImages, wifiOnly, onWifi());
                boolean dataBlocked = BrowserLogic.shouldBlockForData(url,
                    !imagesOk, prefs.getBoolean("data_saver", false), main);
                synchronized (tab.netlog) {
                    tab.netlog.add(0, (blocked || dataBlocked ? "BLOCK " : "GET   ")
                        + BrowserLogic.classifyResource(url) + " " + host + " "
                        + url.substring(0, Math.min(url.length(), 120)));
                    while (tab.netlog.size() > 200) tab.netlog.remove(tab.netlog.size() - 1);
                }
                if (blocked || dataBlocked) {
                    if (blocked) tab.blocked++;
                    return new WebResourceResponse("text/plain", "utf-8",
                        new ByteArrayInputStream(new byte[0]));
                }
                return null;
            }
            @Override public void onPageStarted(WebView v, String url, Bitmap fav) {
                tab.url = url; tab.blocked = 0;
                synchronized (tab.resources) { tab.resources.clear(); }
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
                if (siteBool(tab, "force_dark", BrowserLogic.originOf(url),
                        prefs.getBoolean("dark_web", false))) injectDark(tab);
                if (siteBool(tab, "force_zoom", BrowserLogic.originOf(url), false))
                    injectForceZoom(tab);
                if (tab == cur()) { applyNightFilter(); applyAdaptiveColor(tab); }
                injectCosmeticAndCustomCss(tab, url);
                if (prefs.getBoolean("clipboard_prompt", true)) injectClipboardGuard(tab);
                injectExtensions(tab, url);
                maybeWebStoreBanner(tab, url);
                saveSession();
            }
            @Override public void onReceivedHttpAuthRequest(WebView v,
                    HttpAuthHandler handler, String host, String realm) {
                // No-store: credentials are used once, never saved.
                LinearLayout form = new LinearLayout(MainActivity.this);
                form.setOrientation(LinearLayout.VERTICAL);
                form.setPadding(dp(20), dp(8), dp(20), dp(8));
                EditText user = new EditText(MainActivity.this);
                user.setHint("Username"); user.setTextColor(INK); user.setHintTextColor(MUTED);
                EditText pass = new EditText(MainActivity.this);
                pass.setHint("Password"); pass.setTextColor(INK); pass.setHintTextColor(MUTED);
                pass.setInputType(InputType.TYPE_CLASS_TEXT
                    | InputType.TYPE_TEXT_VARIATION_PASSWORD);
                form.addView(user); form.addView(pass);
                new AlertDialog.Builder(MainActivity.this)
                    .setTitle("Sign in required")
                    .setMessage(host + (realm == null || realm.isEmpty() ? "" : " · " + realm)
                        + "\nCredentials are sent once and never saved.")
                    .setView(form)
                    .setPositiveButton("Sign in", (d, w) -> handler.proceed(
                        user.getText().toString(), pass.getText().toString()))
                    .setNegativeButton("Cancel", (d, w) -> handler.cancel())
                    .setOnCancelListener(d -> handler.cancel()).show();
            }
            @Override public void onFormResubmission(WebView v, Message dontResend,
                    Message resend) {
                new AlertDialog.Builder(MainActivity.this)
                    .setTitle("Resubmit form?")
                    .setMessage("Going back would send this form again. "
                        + "That could repeat an order or payment.")
                    .setPositiveButton("Resubmit", (d, w) -> resend.sendToTarget())
                    .setNegativeButton("Don't resend", (d, w) -> dontResend.sendToTarget())
                    .setOnCancelListener(d -> dontResend.sendToTarget()).show();
            }
            @Override public boolean onRenderProcessGone(WebView v,
                    RenderProcessGoneDetail detail) {
                // Renderer died (crash/OOM): replace WebView, reload tab URL.
                String url = tab.url;
                int idx = tabs.indexOf(tab);
                container.removeView(tab.wv);
                try { tab.wv.destroy(); } catch (Exception ignored) {}
                tab.wv = makeWebView(tab);
                container.addView(tab.wv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                toast("Page renderer restarted — reloading");
                loadIn(tab, url == null ? "about:home" : url);
                if (idx >= 0) showTab(idx);
                return true;
            }
            @Override public void onReceivedSslError(WebView v, SslErrorHandler h, SslError e) {
                h.cancel(); // strict: never proceed, no bypass offered
                showTlsWarning(e);
            }
        });
        wv.setDownloadListener((url, ua, cd, mime, len) -> startDownload(url, ua, cd, mime));
        wv.setOnLongClickListener(v -> longPressMenu(tab));
        wv.setOnTouchListener((v, ev) -> {
            if (ev.getAction() == MotionEvent.ACTION_DOWN) {
                tab.touchDownX = ev.getX(); tab.touchDownY = ev.getY();
                tab.pullArmed = wv.getScrollY() <= 0;
            } else if (ev.getAction() == MotionEvent.ACTION_UP) {
                float dx = ev.getX() - tab.touchDownX;
                float dy = ev.getY() - tab.touchDownY;
                if (prefs.getBoolean("edge_swipe", true)) {
                    int act = BrowserLogic.edgeSwipeAction(
                        tab.touchDownX, dx, dy, wv.getWidth());
                    if (act == -1) { runGestureAction(prefs.getString(
                        "gesture_edge_left", "back")); return true; }
                    if (act == 1) { runGestureAction(prefs.getString(
                        "gesture_edge_right", "forward")); return true; }
                }
                if (prefs.getBoolean("pull_refresh", true) && tab.pullArmed
                        && BrowserLogic.isPullRefresh(dy, wv.getScrollY())
                        && Math.abs(dx) < Math.abs(dy)) {
                    runGestureAction(prefs.getString("gesture_pull", "refresh"));
                    return true;
                }
            }
            return false;
        });
        if (Build.VERSION.SDK_INT >= 23) wv.setOnScrollChangeListener((v, sx, sy, osx, osy) -> {
            int act = BrowserLogic.autoHideChrome(sy, tab.lastScrollY,
                prefs.getBoolean("auto_hide_toolbar", false));
            if (chrome != null && act == 1) chrome.setVisibility(View.GONE);
            else if (chrome != null && act == -1) chrome.setVisibility(View.VISIBLE);
            tab.lastScrollY = sy;
        });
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
        for (String k : BrowserLogic.SITE_KINDS)
            if (siteOverride(tab, k, origin) != null) return true;
        return false;
    }
    void resetSite(Tab tab, String origin) {
        if (tab.incognito) {
            for (String k : BrowserLogic.SITE_KINDS) privateSite.remove(k + "_" + origin);
        } else {
            SharedPreferences.Editor e = prefs.edit();
            for (String k : BrowserLogic.SITE_KINDS) e.remove("site_" + k + "_" + origin);
            e.apply();
        }
    }
    boolean onWifi() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            Network n = cm == null ? null : cm.getActiveNetwork();
            NetworkCapabilities cap = n == null ? null : cm.getNetworkCapabilities(n);
            return cap != null && (cap.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                || cap.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET));
        } catch (Exception e) { return false; }
    }

    void applySiteSettings(Tab tab, String url) {
        String origin = BrowserLogic.originOf(url);
        WebSettings s = tab.wv.getSettings();
        s.setJavaScriptEnabled(siteBool(tab, "js", origin,
            prefs.getBoolean("js_default", true)));
        boolean desktop = siteBool(tab, "desktop", origin,
            prefs.getBoolean("desktop_default", false));
        String preset = prefs.getString("ua_preset", "mobile");
        s.setUserAgentString(desktop ? DESKTOP_UA
            : BrowserLogic.uaPreset(preset, defaultMobileUA));
        s.setTextZoom(prefs.getInt("text_zoom", 100));
        boolean allowImages = siteBool(tab, "images", origin,
            !prefs.getBoolean("block_images", false));
        boolean wifiOnly = siteBool(tab, "wifi_images", origin,
            prefs.getBoolean("wifi_only_images", false));
        boolean imagesOk = BrowserLogic.imagesAllowed(allowImages, wifiOnly, onWifi());
        s.setBlockNetworkImage(!imagesOk);
        s.setLoadsImagesAutomatically(imagesOk && !prefs.getBoolean("data_saver", false));
        s.setJavaScriptCanOpenWindowsAutomatically(siteBool(tab, "popups", origin,
            !prefs.getBoolean("block_popups", true)));
        boolean forceZoom = siteBool(tab, "force_zoom", origin, false);
        s.setSupportZoom(true); s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        if (forceZoom) s.setUseWideViewPort(false);
        CookieManager cm = CookieManager.getInstance();
        cm.setAcceptCookie(siteBool(tab, "cookies", origin,
            prefs.getBoolean("cookies", true)));
        cm.setAcceptThirdPartyCookies(tab.wv, siteBool(tab, "third_cookies", origin,
            !prefs.getBoolean("block_third_cookies", true)));
        applyDarkMode(s, siteBool(tab, "force_dark", origin,
            prefs.getBoolean("dark_web", false)));
        if (tab == cur()) applyNightFilter();
    }
    void injectForceZoom(Tab tab) {
        tab.wv.evaluateJavascript("(function(){var m=document.querySelector('meta[name=viewport]');"
            + "if(!m){m=document.createElement('meta');m.name='viewport';document.head.appendChild(m);}"
            + "m.content='width=device-width,initial-scale=1,user-scalable=yes,maximum-scale=5';})();", null);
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
        hideSuggestions();
        if (url == null || url.equals("about:home")) {
            t.home = true; t.url = "about:home"; t.title = "Home";
            t.wv.stopLoading();
        } else {
            t.home = false; t.url = url;
            applySiteSettings(t, url);
            if (prefs.getBoolean("do_not_track", false)
                    && (url.startsWith("http://") || url.startsWith("https://"))) {
                Map<String, String> headers = new HashMap<>();
                headers.put("DNT", "1");
                headers.put("Sec-GPC", "1");
                t.wv.loadUrl(url, headers);
            } else t.wv.loadUrl(url);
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
        java.util.List<String> urls = new ArrayList<>();
        java.util.List<Boolean> priv = new ArrayList<>();
        for (Tab t : tabs) { urls.add(t.url); priv.add(t.incognito); }
        for (String u : BrowserLogic.sessionUrlsToSave(urls, priv)) a.put(u);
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

    // v0.4.2 TLS warning card: icon+title, monospace URL line, DETAILS
    // expand with SSL error code, GO BACK SAFELY pill bottom-right.
    void showTlsWarning(SslError e) {
        String host = BrowserLogic.hostOf(e.getUrl());
        LinearLayout card = popupCard();
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView warn = new TextView(this);
        warn.setText("⚠"); warn.setTextColor(INK); warn.setTextSize(22);
        warn.setPadding(0, 0, dp(10), 0);
        TextView title = new TextView(this);
        title.setText("Connection blocked — certificate problem");
        title.setTextColor(INK); title.setTextSize(16);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(warn); head.addView(title);
        card.addView(head);
        TextView body = new TextView(this);
        body.setText("Venomeum could not verify that " + (host.isEmpty() ? "this site" : host)
            + " is really who it claims to be (its TLS certificate failed checking), "
            + "so the page was not loaded. This can happen on a misconfigured site, "
            + "a wrong device clock, a proxy/captive portal, or if someone is intercepting "
            + "the connection. Nothing was sent to the site.");
        body.setTextColor(MUTED); body.setTextSize(13);
        body.setPadding(0, dp(10), 0, dp(10));
        card.addView(body);
        TextView urlLine = new TextView(this);
        urlLine.setText(e.getUrl());
        urlLine.setTextColor(INK); urlLine.setTextSize(12);
        urlLine.setTypeface(android.graphics.Typeface.MONOSPACE);
        urlLine.setSingleLine(true);
        urlLine.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        urlLine.setBackground(box(BG2, POPUP_BORDER, 8));
        urlLine.setPadding(dp(10), dp(8), dp(10), dp(8));
        card.addView(urlLine);
        TextView details = new TextView(this);
        String cert = "";
        try {
            SslCertificate c = e.getCertificate();
            if (c != null && c.getIssuedTo() != null)
                cert = "\n" + BrowserLogic.certSummary(c.getIssuedTo().getCName(),
                    c.getIssuedBy() == null ? "" : c.getIssuedBy().getCName(),
                    String.valueOf(c.getValidNotBeforeDate()),
                    String.valueOf(c.getValidNotAfterDate()));
        } catch (Exception ignored) {}
        details.setText("SSL error " + e.getPrimaryError() + ": "
            + BrowserLogic.sslErrorLabel(e.getPrimaryError()) + cert);
        details.setTextColor(MUTED); details.setTextSize(12);
        details.setPadding(0, dp(10), 0, 0);
        details.setVisibility(View.GONE);
        card.addView(details);
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setPadding(0, dp(14), 0, 0);
        TextView detBtn = new TextView(this);
        detBtn.setText("DETAILS"); detBtn.setTextColor(MUTED); detBtn.setTextSize(13);
        detBtn.setPadding(dp(4), dp(10), dp(12), dp(10));
        detBtn.setOnClickListener(v -> {
            boolean show = details.getVisibility() != View.VISIBLE;
            details.setVisibility(show ? View.VISIBLE : View.GONE);
            detBtn.setText(show ? "HIDE DETAILS" : "DETAILS");
        });
        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        TextView goBack = new TextView(this);
        goBack.setText("GO BACK SAFELY");
        goBack.setTextColor(BG); goBack.setTextSize(13);
        goBack.setTypeface(null, android.graphics.Typeface.BOLD);
        goBack.setGravity(Gravity.CENTER);
        goBack.setBackground(box(INK, INK, 24));
        goBack.setPadding(dp(18), dp(12), dp(18), dp(12));
        footer.addView(detBtn); footer.addView(spacer); footer.addView(goBack);
        card.addView(footer);
        Dialog dlg = showPopup(card, Gravity.CENTER);
        goBack.setOnClickListener(v -> dlg.dismiss());
    }

    void confirmExternal(String url) {
        Tab ct = cur();
        String scheme0 = BrowserLogic.schemeOf(url);
        boolean wallet0 = scheme0.contains("wallet") || scheme0.contains("venomeum")
            || scheme0.equals("ethereum") || scheme0.equals("wc");
        if (ct != null && !wallet0 && siteBool(ct, "external_apps",
                BrowserLogic.originOf(ct.url), false)) {
            try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
            catch (Exception e) { toast("No app can open this link"); }
            return;
        }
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
            String loc = prefs.getString("download_location", "public");
            if (loc.equals("app")) req.setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, name);
            else if (loc.equals("documents")) req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOCUMENTS, name);
            else req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
            DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            long id = dm.enqueue(req);
            JSONArray a = loadArray("downloads");
            JSONObject o = new JSONObject();
            o.put("name", name); o.put("url", url); o.put("time", System.currentTimeMillis());
            o.put("id", id); o.put("mime", mime == null ? "" : mime);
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
        col.setBackgroundColor(Color.parseColor("#E6171717")); col.setClickable(true); // unified popup surface, consumes taps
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
            Bitmap fav = t.favicon != null ? t.favicon
                : faviconCache.get(BrowserLogic.originOf(t.url));
            if (fav != null) {
                ImageView iv = new ImageView(this);
                iv.setImageBitmap(fav);
                iv.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(40)));
                iv.setPadding(dp(6), dp(6), dp(6), dp(6));
                row.addView(iv);
            } else row.addView(mono);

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
        col.animate().translationY(0).alpha(1f).setDuration(150).start();
        dlg.setContentView(col);
        styleSheetWindow(dlg, col, Gravity.BOTTOM);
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
            // page 3: v0.4.1 page tools
            {"▦", "Page tools", "pagetools"}, {"⛨", "Ad filters", "adfilters"},
            {"◎", "Mark as ad", "markad"}, {"⇩", "Downloads", "downloads"},
            {"↑", "Scroll top", "scrolltop"}, {"↓", "Scroll bottom", "scrollbottom"},
            {"⌂", "Add to home", "addhome"}, {"⇪", "Backup", "backup"},
            {"⚙", "Default browser", "defaultbrowser"}, {"ℹ", "Page info", "pageinfo"},
            {"文", "Translate", "translate"}, {"☾", "Night filter", "night"},
            {"☰", "Reader mode", "reader"}, {"✌", "Wallet / dApps", "crypto"},
        };
        Dialog dlg = new Dialog(this, android.R.style.Theme_Translucent_NoTitleBar);
        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setBackground(box(Color.parseColor("#F2171717"), POPUP_BORDER, 16)); // unified popup surface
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
            StringBuilder db = new StringBuilder();
            for (int pi = 0; pi < BrowserLogic.menuPageCount(actions.length); pi++)
                db.append(pi == page[0] ? "● " : "○ ");
            dots.setText(db.toString().trim());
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
        sheet.animate().translationY(0).alpha(1f).setDuration(150).start();
        dlg.setContentView(sheet);
        styleSheetWindow(dlg, sheet, Gravity.BOTTOM);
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
            case "bookmarks": bookmarksDialog(); break;
            case "downloads": downloadsDialog(); break;
            case "copy": copyLink(); break;
            case "external": if (t != null && !t.home) confirmExternal(t.url); break;
            case "qr": qrScan(); break;
            case "dark":
                togglePref("dark_web");
                if (t != null && !t.home) t.wv.reload();
                toast("Dark web content " + (prefs.getBoolean("dark_web", false) ? "ON" : "OFF"));
                break;
            case "site": perSiteSheet(); break;
            case "pagetools": pageToolsDialog(); break;
            case "adfilters": adFiltersDialog(); break;
            case "markad": markAsAd(); break;
            case "scrolltop": if (t != null && !t.home) t.wv.pageUp(true); break;
            case "scrollbottom": if (t != null && !t.home) t.wv.pageDown(true); break;
            case "addhome": addShortcutDialog(); break;
            case "backup": backupDialog(); break;
            case "defaultbrowser": defaultBrowserSettings(); break;
            case "pageinfo": pageInfoDialog(); break;
            case "translate": translatePage(); break;
            case "night": nightFilterDialog(); break;
            case "reader": readerMode(); break;
            case "crypto": cryptoDialog(); break;
        }
    }

    // ---------- v0.4.5: reader mode ----------
    void readerMode() {
        Tab t = cur();
        if (t == null || t.home || BrowserLogic.isInternalUrl(t.url)) {
            toast("Open an article page first"); return;
        }
        String js = "(function(){try{"
            + "var root=document.querySelector('article')||document.querySelector('main')"
            + "||document.body;var clone=root.cloneNode(true);"
            + "clone.querySelectorAll('script,style,nav,header,footer,aside,form,button,"
            + "iframe,svg,noscript,figure,video,audio').forEach(function(e){e.remove();});"
            + "var parts=[];clone.querySelectorAll('h1,h2,h3,p,li,blockquote,pre')"
            + ".forEach(function(e){var x=(e.innerText||'').trim();"
            + "if(x.length>1)parts.push(x);});"
            + "var text=parts.length?parts.join('\n\n'):(clone.innerText||'').trim();"
            + "return JSON.stringify({title:document.title||'',"
            + "text:text.substring(0,60000)});"
            + "}catch(e){return JSON.stringify({title:'',text:''});}})();";
        t.wv.evaluateJavascript(js, value -> {
            String title = t.title, text = "";
            try {
                String inner = new JSONObject("{\"v\":" + value + "}").optString("v", "");
                JSONObject o = new JSONObject(inner);
                title = o.optString("title", t.title);
                text = BrowserLogic.cleanReaderText(o.optString("text", ""));
            } catch (Exception ignored) {}
            if (!BrowserLogic.isReaderCandidate(text)) {
                toast("Reader mode: not enough article text on this page");
                return;
            }
            showReader(title, BrowserLogic.hostOf(t.url), text);
        });
    }
    void showReader(String title, String host, String text) {
        Dialog dlg = new Dialog(this, android.R.style.Theme_Black_NoTitleBar);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(BG); // clean monochrome, no motif behind text
        col.setPadding(dp(20), dp(16), dp(20), dp(12));
        TextView head = tv(title == null || title.isEmpty() ? "Reader" : title, 20, INK);
        head.setTypeface(null, android.graphics.Typeface.BOLD);
        TextView meta = tv(host + " · " + BrowserLogic.readerWordCount(text)
            + " words · ~" + BrowserLogic.readerMinutes(text) + " min · Reader mode", 12, MUTED);
        meta.setPadding(0, dp(6), 0, dp(12));
        TextView body = tv(text, BrowserLogic.clampReaderFont(
            prefs.getInt("reader_font", 17)), INK);
        body.setLineSpacing(dp(4), 1.25f);
        body.setTextIsSelectable(true);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(body);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        Button smaller = btn("A−"), bigger = btn("A+"), exit = btn("Exit reader");
        smaller.setOnClickListener(v -> {
            int f = BrowserLogic.clampReaderFont(prefs.getInt("reader_font", 17) - 1);
            prefs.edit().putInt("reader_font", f).apply(); body.setTextSize(f);
        });
        bigger.setOnClickListener(v -> {
            int f = BrowserLogic.clampReaderFont(prefs.getInt("reader_font", 17) + 1);
            prefs.edit().putInt("reader_font", f).apply(); body.setTextSize(f);
        });
        exit.setOnClickListener(v -> dlg.dismiss());
        bar.addView(smaller); bar.addView(bigger); bar.addView(exit);
        col.addView(head); col.addView(meta); col.addView(scroll); col.addView(bar);
        dlg.setContentView(col);
        dlg.show();
    }
    // ---------- v0.4.5: lazy crypto layer (built only on demand) ----------
    void cryptoDialog() {
        cryptoModuleLoaded = true; // first tap pays the (tiny) build cost
        String[][] links = {
            {"Crypto Hub", "Research, DYOR, testnets, bounties, tracker",
                "venomeum://crypto"},
            {"Venomeum Wallet", "Signing lives there, never here",
                "https://github.com/venomeum/venomeum-wallet"},
            {"Venomeum home", "venomeum.github.io",
                "https://venomeum.github.io/"},
            {"Venomeum NFT mint", "Free mint page (testnet live)",
                "https://venomeum.github.io/mint.html"},
            {"Venomeum Browser source", "github.com/venomeum/venomeum-browser",
                "https://github.com/venomeum/venomeum-browser"}};
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(BG2); col.setPadding(dp(16), dp(16), dp(16), dp(16));
        col.addView(tv("Wallet / dApps (lazy module)", 16, INK));
        TextView note = tv(BrowserLogic.CRYPTO_BOUNDARY, 12, MUTED);
        note.setPadding(0, dp(8), 0, dp(8));
        col.addView(note);
        AlertDialog[] holder = new AlertDialog[1];
        for (String[] link : links) {
            TextView row = tv(link[0] + "\n" + link[1], 14, INK);
            row.setMinimumHeight(dp(52)); row.setGravity(Gravity.CENTER_VERTICAL);
            row.setClickable(true);
            row.setOnClickListener(v -> {
                if (holder[0] != null) holder[0].dismiss();
                if (link[2].equals("venomeum://crypto")) cryptoHubDialog();
                else loadIn(cur(), link[2]);
            });
            col.addView(row); col.addView(divider());
        }
        holder[0] = new AlertDialog.Builder(this).setView(col)
            .setNegativeButton("Close", null).create();
        holder[0].show();
    }
    private TextView hubRow(String text, int color, View.OnClickListener onClick) {
        TextView row = tv(text, 14, color);
        row.setMinimumHeight(dp(48)); row.setGravity(Gravity.CENTER_VERTICAL);
        if (onClick != null) { row.setClickable(true); row.setOnClickListener(onClick); }
        return row;
    }
    void cryptoHubDialog() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(BG2); col.setPadding(dp(16), dp(16), dp(16), dp(16));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(col);
        AlertDialog dlg = new AlertDialog.Builder(this).setTitle("Crypto Hub")
            .setView(scroll).setNegativeButton("Close", null).create();
        col.addView(tv(BrowserLogic.HUB_WARNING, 12, MUTED));
        EditText q = new EditText(this);
        q.setHint("Project name or contract address");
        q.setSingleLine(true); q.setTextColor(INK); q.setHintTextColor(MUTED);
        col.addView(q);
        col.addView(hubRow("\u2315  DYOR search", INK, v -> {
            String url = BrowserLogic.dyorSearchUrl(q.getText().toString());
            if (url == null) { toast("Type a name or address first"); return; }
            dlg.dismiss(); loadIn(cur(), url);
        }));
        col.addView(hubRow("\u2611  My airdrop / testnet / bounty tracker", INK, v -> {
            dlg.dismiss(); trackerDialog();
        }));
        col.addView(hubRow("\u26F2  Multichain testnet faucets", INK, v -> {
            dlg.dismiss(); faucetDialog();
        }));
        String category = "";
        for (String[] link : BrowserLogic.CRYPTO_HUB) {
            if (!link[0].equals(category)) {
                category = link[0];
                TextView head = tv(category, 13, MUTED);
                head.setPadding(0, dp(16), 0, dp(4));
                col.addView(head); col.addView(divider());
            }
            col.addView(hubRow(link[1], INK, v -> { dlg.dismiss(); loadIn(cur(), link[2]); }));
        }
        dlg.show();
    }
    void faucetDialog() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(BG2); col.setPadding(dp(16), dp(16), dp(16), dp(16));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(col);
        AlertDialog dlg = new AlertDialog.Builder(this).setTitle("Testnet faucets")
            .setView(scroll).setNegativeButton("Close", null).create();
        col.addView(tv("Test coins only, with no market value. Never enter a seed phrase "
            + "or private key, or pay to claim.", 12, MUTED));
        EditText q = new EditText(this);
        q.setHint("Filter: solana, base, sui\u2026");
        q.setSingleLine(true); q.setTextColor(INK); q.setHintTextColor(MUTED);
        col.addView(q);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        col.addView(list);
        Runnable render = () -> {
            list.removeAllViews();
            for (String[] f : BrowserLogic.FAUCETS) {
                if (!BrowserLogic.faucetMatches(f, q.getText().toString())) continue;
                list.addView(hubRow(f[0] + "\n" + f[1], INK,
                    v -> { dlg.dismiss(); loadIn(cur(), f[2]); }));
                list.addView(divider());
            }
            if (list.getChildCount() == 0)
                list.addView(tv("No faucet listed for that. Try Multichain.", 13, MUTED));
        };
        q.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { render.run(); }
            public void afterTextChanged(android.text.Editable e) { }
        });
        render.run();
        dlg.show();
    }
    /** Tracker: tap opens, the status line cycles, long-press removes. */
    void trackerDialog() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(BG2); col.setPadding(dp(16), dp(16), dp(16), dp(16));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(col);
        AlertDialog dlg = new AlertDialog.Builder(this).setTitle("Tracker")
            .setView(scroll).setNegativeButton("Close", null).create();
        JSONArray items = loadArray("crypto_tracker");
        col.addView(hubRow("+  Add current page", INK, v -> {
            Tab t = cur();
            if (t == null || t.home || t.wv.getUrl() == null) { toast("Open a page first"); return; }
            if (t.incognito) { toast("Private tabs are not saved"); return; }
            if (t.wv.getUrl().length() > 2000) { toast("Address too long to track"); return; }
            try {
                items.put(new JSONObject().put("title", String.valueOf(t.wv.getTitle()))
                    .put("url", t.wv.getUrl()).put("status", BrowserLogic.TRACK_STATUS[0]));
            } catch (org.json.JSONException e) { toast("Could not add"); return; }
            prefs.edit().putString("crypto_tracker", items.toString()).apply();
            dlg.dismiss(); trackerDialog();
        }));
        if (items.length() == 0)
            col.addView(tv("Nothing tracked yet. Open a project page, then add it here.", 13, MUTED));
        for (int i = 0; i < items.length(); i++) {
            final int index = i;
            JSONObject o = items.optJSONObject(i);
            if (o == null) continue;
            col.addView(divider());
            TextView title = hubRow(o.optString("title") + "\n" + o.optString("url"), INK,
                v -> { dlg.dismiss(); loadIn(cur(), o.optString("url")); });
            title.setMaxLines(3);
            title.setOnLongClickListener(v -> {
                items.remove(index);
                prefs.edit().putString("crypto_tracker", items.toString()).apply();
                dlg.dismiss(); trackerDialog(); return true;
            });
            col.addView(title);
            TextView status = hubRow("Status: " + o.optString("status") + " (tap to change)", MUTED, null);
            status.setOnClickListener(v -> {
                try { o.put("status", BrowserLogic.nextTrackStatus(o.optString("status"))); }
                catch (org.json.JSONException e) { return; }
                prefs.edit().putString("crypto_tracker", items.toString()).apply();
                status.setText("Status: " + o.optString("status") + " (tap to change)");
            });
            col.addView(status);
        }
        dlg.show();
    }
    String diagnosticsText() {
        long ms = coldStartMs >= 0 ? coldStartMs
            : prefs.getLong("last_cold_start_ms", -1);
        return "Cold start: " + BrowserLogic.coldStartLabel(ms)
            + "\nTLD list: " + (tldSet == null ? "loading (fallback active)"
                : tldSet.size() + " TLDs loaded")
            + "\nABP rules: " + abpRuleCount + " · built-in hosts: " + blocklist.size()
            + "\nCrypto module: " + (cryptoModuleLoaded
                ? "loaded on demand" : "not loaded (zero startup cost)")
            + "\nWebView: " + webViewHealth()
            + "\nTabs open: " + tabs.size() + " / " + MAX_TABS;
    }
    void exitFullscreen() {
        if (customView == null) return;
        ((FrameLayout) getWindow().getDecorView()).removeView(customView);
        customView = null;
        if (customViewCallback != null) customViewCallback.onCustomViewHidden();
        customViewCallback = null;
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
    }
    void translatePage() {
        Tab t = cur();
        if (t == null || t.home || BrowserLogic.isInternalUrl(t.url)) {
            toast("Open a web page first"); return;
        }
        String lang = prefs.getString("translate_lang", "en");
        new AlertDialog.Builder(this).setTitle("Translate page")
            .setMessage("Opens Google Translate (external service) for:\n" + t.url)
            .setPositiveButton("Translate", (d, w) ->
                newTab(t.incognito, BrowserLogic.translateUrl(t.url, lang)))
            .setNegativeButton("Cancel", null).show();
    }
    void applyNightFilter() {
        if (nightOverlay == null) return;
        Tab t = cur();
        boolean siteNight = t != null && !t.home && siteBool(t, "night",
            BrowserLogic.originOf(t.url), prefs.getInt("night_filter", 0) > 0);
        int pct = siteNight ? Math.max(25, prefs.getInt("night_filter", 0)) : 0;
        // Global slider still wins when no per-site override disables it.
        if (t == null || t.home) pct = prefs.getInt("night_filter", 0);
        nightOverlay.setAlpha(BrowserLogic.nightFilterAlpha(pct));
    }
    void nightFilterDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), dp(8));
        TextView label = tv("Warm overlay " + prefs.getInt("night_filter", 0) + "%", 14, INK);
        SeekBar bar = new SeekBar(this);
        bar.setMax(60); bar.setProgress(prefs.getInt("night_filter", 0));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar b, int v, boolean u) {
                prefs.edit().putInt("night_filter", v).apply();
                label.setText("Warm overlay " + v + "%"); applyNightFilter();
            }
            public void onStartTrackingTouch(SeekBar b) {}
            public void onStopTrackingTouch(SeekBar b) {}
        });
        form.addView(label); form.addView(bar);
        new AlertDialog.Builder(this).setTitle("Night filter")
            .setMessage("Separate from dark mode. 0% = off.")
            .setView(form).setPositiveButton("Done", null)
            .setNeutralButton("Off", (d, w) -> {
                prefs.edit().putInt("night_filter", 0).apply(); applyNightFilter();
            }).show();
    }
    void togglePref(String key) {
        prefs.edit().putBoolean(key, !prefs.getBoolean(key, false)).apply();
    }

    void addToList(String key) {
        Tab t = cur();
        if (t == null || t.home) { toast("Open a page first"); return; }
        if (t.incognito) { toast("Private tab: not saved"); return; }
        if (key.equals("bookmarks")) {
            EditText folder = new EditText(this);
            folder.setHint("Folder (optional, e.g. Crypto)");
            folder.setTextColor(INK); folder.setHintTextColor(MUTED);
            new AlertDialog.Builder(this).setTitle("Add bookmark")
                .setMessage(t.title + "\n" + t.url).setView(folder)
                .setPositiveButton("Save", (d, w) -> {
                    JSONArray a = loadArray(key);
                    try {
                        JSONObject o = new JSONObject();
                        o.put("title", t.title); o.put("url", t.url);
                        o.put("folder", folder.getText().toString().trim());
                        a.put(o);
                    } catch (Exception ignored) {}
                    saveArray(key, a); toast("Bookmark saved");
                }).setNegativeButton("Cancel", null).show();
            return;
        }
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

    // ---------- v0.4.3: toolbar customization / adaptive / gestures ----------
    void applyToolbarCustomization() {
        if (toolbar == null) return;
        toolbar.removeAllViews();
        for (String key : BrowserLogic.toolbarOrder(prefs.getString("toolbar_order", ""))) {
            View b = toolbarButtons.get(key);
            if (b == null) continue;
            if (!prefs.getBoolean("tb_show_" + key, true)) continue;
            toolbar.addView(b);
        }
        if (toolbar.getChildCount() == 0 && toolbarButtons.get("menu") != null)
            toolbar.addView(toolbarButtons.get("menu")); // never strand the user
    }
    void toolbarCustomizeDialog() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(BG2); col.setPadding(dp(16), dp(16), dp(16), dp(16));
        col.addView(tv("Toolbar buttons — tap to show/hide, ↑↓ to reorder", 15, INK));
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        col.addView(list);
        AlertDialog dlg = new AlertDialog.Builder(this).setView(col)
            .setPositiveButton("Done", null).create();
        Runnable[] render = new Runnable[1];
        render[0] = () -> {
            list.removeAllViews();
            java.util.List<String> order =
                BrowserLogic.toolbarOrder(prefs.getString("toolbar_order", ""));
            for (String key : order) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setMinimumHeight(dp(52));
                boolean shown = prefs.getBoolean("tb_show_" + key, true);
                TextView lab = tv((shown ? "✓ " : "○ ") + key, 15, shown ? INK : MUTED);
                lab.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                lab.setClickable(true);
                lab.setOnClickListener(v -> {
                    prefs.edit().putBoolean("tb_show_" + key, !shown).apply();
                    applyToolbarCustomization(); render[0].run();
                });
                TextView up = tv("↑", 18, INK); up.setClickable(true);
                up.setOnClickListener(v -> {
                    prefs.edit().putString("toolbar_order", BrowserLogic.toolbarOrderCsv(
                        BrowserLogic.moveToolbarButton(order, key, -1))).apply();
                    applyToolbarCustomization(); render[0].run();
                });
                TextView down = tv("↓", 18, INK); down.setClickable(true);
                down.setOnClickListener(v -> {
                    prefs.edit().putString("toolbar_order", BrowserLogic.toolbarOrderCsv(
                        BrowserLogic.moveToolbarButton(order, key, 1))).apply();
                    applyToolbarCustomization(); render[0].run();
                });
                row.addView(lab); row.addView(up); row.addView(down);
                list.addView(row); list.addView(divider());
            }
            TextView reset = tv("Reset toolbar", 14, MUTED);
            reset.setClickable(true);
            reset.setOnClickListener(v -> {
                SharedPreferences.Editor e = prefs.edit().remove("toolbar_order");
                for (String k : BrowserLogic.TOOLBAR_BUTTONS) e.remove("tb_show_" + k);
                e.apply(); applyToolbarCustomization(); render[0].run();
            });
            list.addView(reset);
        };
        render[0].run();
        dlg.show();
    }
    void applyAdaptiveColor(Tab tab) {
        int fallback = Color.parseColor("#E6121212");
        if (!prefs.getBoolean("adaptive_toolbar", false) || tab == null || tab.home) {
            if (toolbar != null) toolbar.setBackgroundColor(fallback);
            if (addressRow != null) addressRow.setBackgroundColor(fallback);
            return;
        }
        tab.wv.evaluateJavascript(
            "(function(){var m=document.querySelector('meta[name=\"theme-color\"]');"
            + "return m?m.content:'';})();", value -> {
            String css = value == null ? "" : value.replace("\"", "").trim();
            int c = BrowserLogic.parseThemeColor(css);
            int bg = c == -1 ? fallback
                : Color.argb(0xE6, Color.red(c), Color.green(c), Color.blue(c));
            if (toolbar != null) toolbar.setBackgroundColor(bg);
            if (addressRow != null) addressRow.setBackgroundColor(bg);
        });
    }
    void runGestureAction(String action) {
        String a = BrowserLogic.gestureActionOr(action, "none");
        Tab t = cur();
        switch (a) {
            case "back": if (t != null && t.wv.canGoBack()) t.wv.goBack(); break;
            case "forward": if (t != null && t.wv.canGoForward()) t.wv.goForward(); break;
            case "refresh": if (t != null && !t.home) { t.wv.reload(); toast("Refreshing"); } break;
            case "home": loadIn(t, "about:home"); break;
            case "tabs": tabsDialog(); break;
            case "menu": menuDialog(); break;
            case "top": if (t != null && !t.home) t.wv.pageUp(true); break;
            case "bottom": if (t != null && !t.home) t.wv.pageDown(true); break;
            default: break;
        }
    }
    void gestureMappingDialog() {
        String[][] slots = {
            {"gesture_edge_left", "Edge swipe (left)", "back"},
            {"gesture_edge_right", "Edge swipe (right)", "forward"},
            {"gesture_pull", "Pull down", "refresh"},
            {"gesture_volume_down", "Volume down", "none"},
            {"gesture_volume_up", "Volume up", "none"}};
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(BG2); col.setPadding(dp(16), dp(16), dp(16), dp(16));
        col.addView(tv("Gesture mapping — tap a gesture to change its action", 15, INK));
        for (String[] slot : slots) {
            TextView row = tv(slot[1] + ": "
                + prefs.getString(slot[0], slot[2]) + "  ›", 14, INK);
            row.setMinimumHeight(dp(52)); row.setGravity(Gravity.CENTER_VERTICAL);
            row.setClickable(true);
            row.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle(slot[1])
                .setItems(BrowserLogic.GESTURE_ACTIONS, (d, w) -> {
                    prefs.edit().putString(slot[0], BrowserLogic.GESTURE_ACTIONS[w]).apply();
                    if (slot[0].startsWith("gesture_volume"))
                        prefs.edit().putBoolean("volume_scroll",
                            !"none".equals(BrowserLogic.GESTURE_ACTIONS[w])).apply();
                    toast(slot[1] + " → " + BrowserLogic.GESTURE_ACTIONS[w]);
                    refreshSettings();
                }).setNegativeButton("Cancel", null).show());
            col.addView(row); col.addView(divider());
        }
        new AlertDialog.Builder(this).setView(col).setPositiveButton("Done", null).show();
    }
    // ---------- v0.4.3: WebView health + debugging ----------
    String webViewHealth() {
        try {
            android.content.pm.PackageInfo info = WebView.getCurrentWebViewPackage();
            if (info == null) return BrowserLogic.webViewHealthLabel("", "");
            return BrowserLogic.webViewHealthLabel(info.packageName, info.versionName);
        } catch (Exception e) { return BrowserLogic.webViewHealthLabel("", ""); }
    }
    void checkWebViewHealth() {
        String h = webViewHealth();
        if (h.contains("not found")) {
            new AlertDialog.Builder(this).setTitle("WebView provider missing")
                .setMessage(h + ".\n\nVenomeum Browser needs Android System WebView "
                    + "(or Chrome) to render pages. Update/enable it, then reopen the app. "
                    + "Your bookmarks and settings are safe.")
                .setPositiveButton("OK", null).show();
            return;
        }
        // v0.4.7: outdated WebView (use-after-free fixed in
        // 159.0.8154.58) — warn, never block browsing.
        String warn = webViewWarningText();
        if (warn != null && BrowserLogic.shouldShowWebViewWarning(
                webViewVersion(), webViewWarningDismissed,
                prefs.getLong("webview_warn_after", 0),
                System.currentTimeMillis()))
            new AlertDialog.Builder(this)
                .setTitle("Update Android System WebView")
                .setMessage(warn)
                .setPositiveButton("Update now", (d, w) -> openWebViewUpdate())
                .setNeutralButton("Remind later", (d, w) -> {
                    prefs.edit().putLong("webview_warn_after",
                        System.currentTimeMillis() + 24L * 3600 * 1000).apply();
                    rebuildHome(); showTab(current);
                })
                .setNegativeButton("Dismiss", (d, w) -> {
                    webViewWarningDismissed = true;
                    rebuildHome(); showTab(current);
                }).show();
    }
    String webViewPackage() {
        try {
            android.content.pm.PackageInfo info = WebView.getCurrentWebViewPackage();
            return info == null ? "" : info.packageName;
        } catch (Exception e) { return ""; }
    }
    String webViewVersion() {
        try {
            android.content.pm.PackageInfo info = WebView.getCurrentWebViewPackage();
            return info == null ? "" : info.versionName;
        } catch (Exception e) { return ""; }
    }
    String webViewWarningText() {
        return BrowserLogic.webViewWarningText(webViewPackage(), webViewVersion());
    }
    void openWebViewUpdate() {
        String pkg = webViewPackage();
        try {
            startActivity(new Intent(Intent.ACTION_VIEW,
                Uri.parse(BrowserLogic.webViewUpdateMarketUrl(pkg))));
        } catch (Exception e) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                    Uri.parse(BrowserLogic.webViewUpdateHttpsUrl(pkg))));
            } catch (Exception e2) {
                toast("Open Play Store and update Android System WebView to "
                    + BrowserLogic.WEBVIEW_FIXED_VERSION + " or newer");
            }
        }
    }
    /** v0.4.7 home banner; quiet when WebView is current/unknown. */
    void addWebViewWarningBanner(LinearLayout col) {
        String warn = webViewWarningText();
        if (warn == null || !BrowserLogic.shouldShowWebViewWarning(
                webViewVersion(), webViewWarningDismissed,
                prefs.getLong("webview_warn_after", 0),
                System.currentTimeMillis())) return;
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(box(SURFACE, BORDER, 12));
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.setMargins(0, 0, 0, dp(14));
        card.setLayoutParams(clp);
        TextView msg = tv(warn, 13, INK);
        card.addView(msg);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(10), 0, 0);
        Button update = btn("Update now");
        update.setOnClickListener(v -> openWebViewUpdate());
        Button later = btn("Remind later");
        later.setOnClickListener(v -> {
            prefs.edit().putLong("webview_warn_after",
                System.currentTimeMillis() + 24L * 3600 * 1000).apply();
            rebuildHome(); showTab(current);
        });
        Button dismiss = btn("Dismiss");
        dismiss.setOnClickListener(v -> {
            webViewWarningDismissed = true;
            rebuildHome(); showTab(current);
        });
        row.addView(update); row.addView(later); row.addView(dismiss);
        card.addView(row);
        col.addView(card);
    }
    void webViewDebuggingDialog() {
        boolean on = prefs.getBoolean("webview_debugging", false);
        new AlertDialog.Builder(this).setTitle("WebView debugging (chrome://inspect)")
            .setMessage(on ? "Currently ON. Turn it off when you finish debugging."
                : "Warning: anyone with USB access to this unlocked device could inspect "
                + "page content, cookies and scripts via chrome://inspect on a computer. "
                + "Only enable while debugging, then turn it off. Default is off.")
            .setPositiveButton(on ? "Turn off" : "Enable debugging", (d, w) -> {
                boolean v = !on;
                prefs.edit().putBoolean("webview_debugging", v).apply();
                try { WebView.setWebContentsDebuggingEnabled(v); } catch (Exception ignored) {}
                toast("WebView debugging " + (v ? "ON — chrome://inspect" : "OFF"));
                refreshSettings();
            }).setNegativeButton("Cancel", null).show();
    }
    // ---------- v0.4.3: search suggestions (opensug-style) ----------
    void attachSuggestions(EditText field) {
        field.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s2, int a, int b, int c) {}
            public void onTextChanged(CharSequence s2, int a, int b, int c) {
                if (applyingCompletion) return;
                scheduleSuggestions(field, s2 == null ? "" : s2.toString());
            }
            public void afterTextChanged(Editable s2) {}
        });
    }
    void hideSuggestions() {
        suggestionGen++;
        if (pendingSuggestion != null) uiHandler.removeCallbacks(pendingSuggestion);
        if (suggestionBox != null) suggestionBox.setVisibility(View.GONE);
    }
    java.util.List<String> offlineCandidates() {
        java.util.List<String> out = new ArrayList<>();
        for (String key : new String[]{"history", "bookmarks", "favorites"}) {
            JSONArray a = loadArray(key);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                String title = o.optString("title", "");
                String url = o.optString("url", "");
                if (!title.isEmpty()) out.add(title);
                if (!url.isEmpty()) out.add(url);
            }
        }
        return out;
    }
    void scheduleSuggestions(EditText field, String raw) {
        if (pendingSuggestion != null) uiHandler.removeCallbacks(pendingSuggestion);
        String q = raw == null ? "" : raw.trim();
        if (!field.hasFocus() || q.length() < 2
                || q.startsWith("http://") || q.startsWith("https://")) {
            hideSuggestions(); return;
        }
        int gen = ++suggestionGen;
        // v0.4.5 inline history autocomplete: completion shown selected,
        // typing/backspace overwrites it, Enter accepts the full text.
        if (!applyingCompletion && field.getSelectionStart() == q.length()) {
            String full = BrowserLogic.inlineCompletion(q, offlineCandidates());
            if (full != null && full.length() > q.length()) {
                applyingCompletion = true;
                field.setText(full);
                field.setSelection(q.length(), full.length());
                applyingCompletion = false;
            }
        }
        // Offline (history/bookmarks) first — instant, nothing leaves device.
        java.util.List<String> offline =
            BrowserLogic.offlineSuggestions(q, offlineCandidates(), 4);
        showSuggestions(offline, q);
        if (!prefs.getBoolean("search_suggestions", true)) return;
        pendingSuggestion = () -> {
            String eng = engine();
            new Thread(() -> {
                java.util.List<String> remote = new ArrayList<>();
                HttpURLConnection conn = null;
                try {
                    conn = (HttpURLConnection) new URL(
                        BrowserLogic.suggestionUrl(eng, q)).openConnection();
                    conn.setConnectTimeout(4000); conn.setReadTimeout(4000);
                    conn.setRequestProperty("User-Agent", "VenomeumBrowser/0.4.4");
                    try (InputStream is = conn.getInputStream()) {
                        String text = new String(readAll(is), StandardCharsets.UTF_8);
                        remote = BrowserLogic.parseSuggestions(text, 8);
                    }
                } catch (Exception ignored) {
                    // Offline fallback already shown; suggestions never block typing.
                } finally { if (conn != null) conn.disconnect(); }
                java.util.List<String> merged =
                    BrowserLogic.mergeSuggestions(offline, remote, 8);
                uiHandler.post(() -> {
                    if (gen == suggestionGen && field.hasFocus())
                        showSuggestions(merged, q);
                });
            }).start();
        };
        uiHandler.postDelayed(pendingSuggestion, 300); // debounce
    }
    void showSuggestions(java.util.List<String> items, String query) {
        if (suggestionBox == null) return;
        suggestionBox.removeAllViews();
        if (items == null || items.isEmpty()) {
            suggestionBox.setVisibility(View.GONE); return;
        }
        for (String item : items) {
            TextView row = new TextView(this);
            row.setText("⌕  " + item);
            row.setTextColor(INK); row.setTextSize(14);
            row.setSingleLine(true);
            row.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(46));
            row.setPadding(dp(12), 0, dp(12), 0);
            row.setClickable(true);
            row.setOnClickListener(v -> {
                hideSuggestions();
                loadIn(cur(), normalize(item));
            });
            suggestionBox.addView(row);
        }
        suggestionBox.setVisibility(View.VISIBLE);
        suggestionBox.bringToFront();
    }

    // Per-site control bottom sheet (v0.2.1: sheet_per_site_controls.xml spec).
    void perSiteSheet() {
        Tab t = cur();
        if (t == null) return;
        boolean internal = t.home || BrowserLogic.isInternalUrl(t.url);
        String origin = internal ? "" : BrowserLogic.originOf(t.url);
        String host = internal ? "Venomeum home" : BrowserLogic.hostOf(t.url);
        String[] kinds = BrowserLogic.SITE_KINDS;
        boolean[] defaults = {
            prefs.getBoolean("js_default", true),
            prefs.getBoolean("desktop_default", false),
            prefs.getBoolean("adblock_default", true),
            prefs.getBoolean("cookies", true),
            !prefs.getBoolean("block_third_cookies", true),
            !prefs.getBoolean("block_popups", true),
            !prefs.getBoolean("block_images", false),
            prefs.getBoolean("wifi_only_images", false),
            false,
            prefs.getBoolean("dark_web", false),
            prefs.getInt("night_filter", 0) > 0,
            false,
            false};
        boolean[] initial = new boolean[kinds.length];
        for (int i = 0; i < kinds.length; i++)
            initial[i] = siteBool(t, kinds[i], origin, defaults[i]);
        boolean[] state = initial.clone();
        boolean[] reloaded = {false};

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

        Switch[] switches = new Switch[kinds.length];
        switches[0] = col.findViewById(R.id.swJs);
        switches[1] = col.findViewById(R.id.swDesktopUa);
        switches[2] = col.findViewById(R.id.swAdblock);
        // v0.4.3 expanded per-site rows, generated into the sheet scroll area.
        String[][] extra = {
            {"Cookies", "Allow cookies for this site"},
            {"Third-party cookies", "Allow cookies from other domains here"},
            {"Pop-ups", "Allow pop-up windows here"},
            {"Images", "Load images on this site"},
            {"Wi-Fi-only images", "Images only on Wi-Fi / Ethernet"},
            {"Force zoom", "Allow pinch zoom even if the page blocks it"},
            {"Force dark", "Dark web content for this site"},
            {"Night filter", "Warm overlay for this site"},
            {"Location access", "Allow location without asking (off = ask/block)"},
            {"Auto-open external apps", "Skip handoff confirm (wallet links still ask)"}};
        LinearLayout extraBox = col.findViewById(R.id.siteExtraRows);
        for (int i = 3; i < kinds.length; i++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(54));
            row.setPadding(dp(16), dp(8), dp(16), dp(8));
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView lab = new TextView(this);
            lab.setText(extra[i - 3][0]); lab.setTextColor(INK); lab.setTextSize(14);
            TextView sub = new TextView(this);
            sub.setText(extra[i - 3][1]); sub.setTextColor(MUTED); sub.setTextSize(12);
            texts.addView(lab); texts.addView(sub);
            Switch sw = new Switch(this);
            switches[i] = sw;
            row.addView(texts); row.addView(sw);
            if (internal) row.setAlpha(0.4f);
            extraBox.addView(row);
        }
        TextView reloadBtn = col.findViewById(R.id.btnReloadSite);
        TextView resetBtn = col.findViewById(R.id.btnResetSite);
        Runnable refreshFooter = () -> {
            boolean dirty = !java.util.Arrays.equals(state, initial);
            reloadBtn.setVisibility(dirty && !internal ? View.VISIBLE : View.GONE);
            boolean custom = hasSiteOverride(t, origin);
            resetBtn.setEnabled(custom && !internal);
            resetBtn.setTextColor(custom && !internal ? INK : Color.parseColor("#4A4A4A"));
            status.setText(BrowserLogic.siteStatusLabel(t.url, custom));
        };
        int[] rowIds = {R.id.rowJs, R.id.rowUa, R.id.rowAdblock};
        for (int i = 0; i < kinds.length; i++) {
            final int idx = i;
            Switch sw = switches[i];
            sw.setChecked(state[i]);
            sw.setEnabled(!internal);
            if (internal && i < rowIds.length) col.findViewById(rowIds[i]).setAlpha(0.4f);
            sw.setOnCheckedChangeListener((v, checked) -> {
                state[idx] = checked;
                if (!internal) setSiteBool(t, kinds[idx], origin, checked);
                refreshFooter.run();
            });
        }
        resetBtn.setOnClickListener(v -> {
            if (internal) return;
            resetSite(t, origin);
            System.arraycopy(defaults, 0, state, 0, defaults.length);
            for (int i = 0; i < kinds.length; i++) switches[i].setChecked(state[i]);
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
            boolean dirty = !java.util.Arrays.equals(state, initial);
            if (dirty && !reloaded[0] && !t.home && !internal) {
                applySiteSettings(t, t.url); t.wv.reload(); // auto-reload on dismiss
            }
            showTab(current);
        });
        col.setClickable(true);
        dlg.show();
        styleSheetWindow(dlg, col, Gravity.BOTTOM);
    }

    // v0.3.1 flat searchable settings hierarchy: 6 categories, flat 56dp
    // rows with muted current-value sublabels. No feature removed.
    static class SettingRow {
        final String label, value; final Runnable action;
        final boolean nested;  // opens a sub-screen/dialog -> chevron shown
        final boolean closes;  // leaves settings entirely (page/external/picker)
        SettingRow(String l, String v, Runnable a) { this(l, v, a, false, false); }
        SettingRow(String l, String v, Runnable a, boolean n, boolean c) {
            label = l; value = v; action = a; nested = n; closes = c;
        }
    }
    static SettingRow nestedRow(String l, String v, Runnable a) {
        return new SettingRow(l, v, a, true, false);
    }
    static SettingRow closingRow(String l, String v, Runnable a) {
        return new SettingRow(l, v, a, false, true);
    }
    // v0.4.2 settings back-stack: one dialog, frames pushed/popped, row taps
    // never dismiss the sheet (the Privacy premature-close bug).
    static class SettingsFrame {
        final String title;
        final java.util.function.Supplier<List<SettingRow>> supplier;
        String query = ""; int scrollY;
        SettingsFrame(String t, java.util.function.Supplier<List<SettingRow>> sup) {
            title = t; supplier = sup;
        }
    }
    Dialog settingsDlg;
    final List<SettingsFrame> settingsStack = new ArrayList<>();
    TextView settingsHead; EditText settingsSearch;
    LinearLayout settingsList; ScrollView settingsScroll; Button settingsClose;
    boolean settingsSearchSync;

    void settingsDialog() {
        List<SettingRow> cats = new ArrayList<>();
        cats.add(nestedRow("General", engine() + " · toolbar "
            + (prefs.getBoolean("toolbar_top", false) ? "top" : "bottom"),
            () -> settingsPage("General", this::generalSettings)));
        cats.add(nestedRow("Customization", "text zoom "
            + prefs.getInt("text_zoom", 100) + "% · dark web "
            + (prefs.getBoolean("dark_web", false) ? "on" : "off"),
            () -> settingsPage("Customization", this::customizationSettings)));
        cats.add(nestedRow("Privacy", "cookies "
            + (prefs.getBoolean("cookies", true) ? "on" : "off") + " · ad shield "
            + (prefs.getBoolean("adblock_default", true) ? "on" : "off"),
            () -> settingsPage("Privacy", this::privacySettings)));
        cats.add(nestedRow("Advanced", "JavaScript "
            + (prefs.getBoolean("js_default", true) ? "on" : "off") + " · desktop "
            + (prefs.getBoolean("desktop_default", false) ? "on" : "off"),
            () -> settingsPage("Advanced", this::advancedSettings)));
        cats.add(nestedRow("Scripts", loadArray("extensions").length()
            + " extension-lite installed",
            () -> settingsPage("Scripts", this::scriptsSettings)));
        cats.add(nestedRow("About", "Venomeum Browser v0.4.7",
            () -> settingsPage("About", this::aboutSettings)));
        settingsStack.clear();
        settingsPage("Settings", () -> cats);
    }

    List<SettingRow> generalSettings() {
        List<SettingRow> r = new ArrayList<>();
        r.add(nestedRow("Search engine", engine(), this::engineDialog));
        r.add(nestedRow("Homepage", prefs.getString("homepage", "about:home"),
            this::homepageDialog));
        r.add(new SettingRow("Toolbar position",
            prefs.getBoolean("toolbar_top", false) ? "Top (restart applies)" : "Bottom (restart applies)",
            () -> { togglePref("toolbar_top"); toast("Restart app to move toolbar"); }));
        r.add(nestedRow("Text zoom", prefs.getInt("text_zoom", 100) + "%", this::zoomDialog));
        r.add(closingRow("Set as default browser", "System role / default apps",
            this::defaultBrowserSettings));
        r.add(nestedRow("Download location", prefs.getString("download_location", "public"),
            this::downloadLocationDialog));
        r.add(nestedRow("Downloads", loadArray("downloads").length() + " saved",
            this::downloadsDialog));
        r.add(new SettingRow("Search suggestions",
            prefs.getBoolean("search_suggestions", true)
                ? "On (query sent to " + engine() + ")" : "Off (offline only)",
            () -> togglePref("search_suggestions")));
        r.add(nestedRow("Toolbar buttons", "Order + show/hide",
            this::toolbarCustomizeDialog));
        r.add(nestedRow("Gesture mapping", "Edge / pull / volume actions",
            this::gestureMappingDialog));
        return r;
    }
    List<SettingRow> customizationSettings() {
        List<SettingRow> r = new ArrayList<>();
        r.add(nestedRow("Text zoom", prefs.getInt("text_zoom", 100) + "%", this::zoomDialog));
        r.add(new SettingRow("Dark web content",
            prefs.getBoolean("dark_web", false) ? "On (algorithmic + invert fallback)" : "Off",
            () -> { togglePref("dark_web"); Tab t = cur(); if (t != null && !t.home) t.wv.reload(); }));
        r.add(new SettingRow("Toolbar position",
            prefs.getBoolean("toolbar_top", false) ? "Top (restart applies)" : "Bottom (restart applies)",
            () -> { togglePref("toolbar_top"); toast("Restart app to move toolbar"); }));
        r.add(nestedRow("Homepage", prefs.getString("homepage", "about:home"),
            this::homepageDialog));
        r.add(nestedRow("Night filter",
            prefs.getInt("night_filter", 0) + "% warm overlay", this::nightFilterDialog));
        r.add(closingRow("Translate page", "External Google Translate",
            this::translatePage));
        r.add(nestedRow("Theme", "Monochrome halftone (home/About/empty only)", this::aboutDialog));
        r.add(new SettingRow("Auto-hide toolbar on scroll",
            prefs.getBoolean("auto_hide_toolbar", false) ? "On" : "Off",
            () -> { togglePref("auto_hide_toolbar"); if (chrome != null) chrome.setVisibility(View.VISIBLE); }));
        r.add(nestedRow("Custom CSS", prefs.getString("custom_css", "").isEmpty() ? "None" : "Set",
            this::customCssDialog));
        r.add(nestedRow("User-agent preset", prefs.getString("ua_preset", "mobile"),
            this::uaPresetDialog));
        r.add(nestedRow("Toolbar buttons", "Order + show/hide",
            this::toolbarCustomizeDialog));
        r.add(new SettingRow("Adaptive toolbar color",
            prefs.getBoolean("adaptive_toolbar", false) ? "On (page theme-color)" : "Off",
            () -> { togglePref("adaptive_toolbar"); applyAdaptiveColor(cur()); }));
        r.add(nestedRow("Gesture mapping", "Edge / pull / volume actions",
            this::gestureMappingDialog));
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
        r.add(nestedRow("Per-site controls", "JS / cookies / images / location + more per origin",
            this::perSiteSheet));
        r.add(nestedRow("History", loadArray("history").length() + " entries",
            () -> listDialog("History", "history")));
        r.add(new SettingRow("Block third-party cookies",
            prefs.getBoolean("block_third_cookies", true) ? "On" : "Off",
            () -> { boolean v = !prefs.getBoolean("block_third_cookies", true);
                prefs.edit().putBoolean("block_third_cookies", v).apply();
                for (Tab tb : tabs) CookieManager.getInstance().setAcceptThirdPartyCookies(tb.wv, !v); }));
        r.add(new SettingRow("Block popups",
            prefs.getBoolean("block_popups", true) ? "On" : "Off",
            () -> { togglePref("block_popups");
                for (Tab tb : tabs) tb.wv.getSettings().setJavaScriptCanOpenWindowsAutomatically(
                    !prefs.getBoolean("block_popups", true)); }));
        r.add(new SettingRow("Clear data on exit",
            prefs.getBoolean("clear_on_exit", false) ? "On" : "Off",
            () -> togglePref("clear_on_exit")));
        r.add(new SettingRow("Do Not Track (DNT + Sec-GPC)",
            prefs.getBoolean("do_not_track", false) ? "On" : "Off",
            () -> togglePref("do_not_track")));
        r.add(new SettingRow("Location permission prompt",
            prefs.getBoolean("location_prompt", true) ? "Ask" : "Block silently",
            () -> { boolean v = !prefs.getBoolean("location_prompt", true);
                prefs.edit().putBoolean("location_prompt", v).apply(); }));
        r.add(new SettingRow("Clipboard access prompt",
            prefs.getBoolean("clipboard_prompt", true) ? "On" : "Off",
            () -> togglePref("clipboard_prompt")));
        r.add(nestedRow("Ad filters (ABP)", abpRuleCount + " rules · blocked here "
            + (cur() == null ? 0 : cur().blocked), this::adFiltersDialog));
        r.add(new SettingRow("Clear browsing data", "History, cookies, cache, site data",
            this::clearData));
        r.add(new SettingRow("Search suggestions",
            prefs.getBoolean("search_suggestions", true)
                ? "On (query sent to search engine)" : "Off (history/bookmarks only)",
            () -> togglePref("search_suggestions")));
        r.add(new SettingRow("Wi-Fi-only images (default)",
            prefs.getBoolean("wifi_only_images", false) ? "On" : "Off",
            () -> { togglePref("wifi_only_images"); Tab tb = cur();
                if (tb != null && !tb.home) tb.wv.reload(); }));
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
        r.add(nestedRow("Downloads", loadArray("downloads").length() + " saved",
            this::downloadsDialog));
        r.add(closingRow("QR scan", "Installed scanner intent", this::qrScan));
        r.add(nestedRow("Page tools", "Resources · network · source · PDF · offline",
            this::pageToolsDialog));
        r.add(new SettingRow("Edge swipe back/forward",
            prefs.getBoolean("edge_swipe", true) ? "On" : "Off", () -> togglePref("edge_swipe")));
        r.add(new SettingRow("Pull to refresh",
            prefs.getBoolean("pull_refresh", true) ? "On" : "Off", () -> togglePref("pull_refresh")));
        r.add(new SettingRow("Volume-key scrolling",
            prefs.getBoolean("volume_scroll", false) ? "On" : "Off", () -> togglePref("volume_scroll")));
        r.add(new SettingRow("Block images",
            prefs.getBoolean("block_images", false) ? "On" : "Off",
            () -> { togglePref("block_images"); Tab tb = cur(); if (tb != null && !tb.home) tb.wv.reload(); }));
        r.add(new SettingRow("Data saver (block media/fonts)",
            prefs.getBoolean("data_saver", false) ? "On" : "Off",
            () -> { togglePref("data_saver"); Tab tb = cur(); if (tb != null && !tb.home) tb.wv.reload(); }));
        r.add(nestedRow("Bookmarks & folders", loadArray("bookmarks").length() + " saved",
            this::bookmarksDialog));
        r.add(nestedRow("Backup export/import", "Bookmarks, favorites, filters, settings",
            this::backupDialog));
        r.add(nestedRow("Gesture mapping", "Edge / pull / volume actions",
            this::gestureMappingDialog));
        r.add(new SettingRow("WebView debugging (chrome://inspect)",
            prefs.getBoolean("webview_debugging", false) ? "ON — turn off after debugging" : "Off",
            this::webViewDebuggingDialog));
        r.add(new SettingRow("WebView provider", webViewHealth(),
            () -> { if (webViewWarningText() != null) openWebViewUpdate();
                    else toast(webViewHealth()); }));
        return r;
    }
    List<SettingRow> scriptsSettings() {
        List<SettingRow> r = new ArrayList<>();
        r.add(nestedRow("Extensions (extension-lite)",
            loadArray("extensions").length() + " installed", this::extensionsDialog));
        r.add(closingRow("Install script, zip or crx", ".user.js / .zip / .crx",
            this::pickExtensionFile));
        r.add(closingRow("Install from Chrome Web Store", "Paste detail link or extension ID",
            this::webStoreInstallDialog));
        r.add(nestedRow("Extension-lite limits",
            "Content scripts only · no background/service worker",
            this::extensionLimitsDialog));
        return r;
    }
    List<SettingRow> aboutSettings() {
        List<SettingRow> r = new ArrayList<>();
        r.add(nestedRow("About Venomeum Browser", "v0.4.7 · clean-room WebView",
            this::aboutDialog));
        r.add(new SettingRow("WebView security", webViewHealth()
            + " · fixed " + BrowserLogic.WEBVIEW_FIXED_VERSION,
            () -> { if (webViewWarningText() != null) openWebViewUpdate();
                    else toast(webViewHealth()); }));
        r.add(nestedRow("Diagnostics", "Cold start · TLDs · memory",
            () -> new AlertDialog.Builder(this).setTitle("Diagnostics")
                .setMessage(diagnosticsText())
                .setPositiveButton("OK", null).show()));
        r.add(closingRow("Wallet / dApps", "Lazy module · no keys here",
            this::cryptoDialog));
        r.add(closingRow("Venomeum Wallet", "Signing lives there, never here",
            () -> loadIn(cur(), "https://github.com/venomeum/venomeum-wallet")));
        r.add(closingRow("Source code", "github.com/venomeum/venomeum-browser",
            () -> loadIn(cur(), "https://github.com/venomeum/venomeum-browser")));
        return r;
    }

    void settingsPage(String title,
            java.util.function.Supplier<List<SettingRow>> supplier) {
        settingsStack.add(new SettingsFrame(title, supplier));
        if (settingsDlg == null || !settingsDlg.isShowing()) buildSettingsDialog();
        renderSettings();
    }
    void buildSettingsDialog() {
        settingsDlg = new Dialog(this, android.R.style.Theme_Translucent_NoTitleBar);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(Color.parseColor("#141414")); // unified popup surface
        col.setClickable(true); // consume taps: sheet never dismisses from inside
        col.setPadding(dp(16), dp(16), dp(16), dp(16));
        // Close pinned above system nav / gesture inset.
        col.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(dp(16), dp(16), dp(16),
                dp(16) + insets.getSystemWindowInsetBottom());
            return insets;
        });
        settingsHead = tv("Settings", 18, INK);
        settingsHead.setPadding(0, 0, 0, dp(10));
        col.addView(settingsHead);
        settingsSearch = new EditText(this);
        settingsSearch.setHint("Search settings");
        settingsSearch.setHintTextColor(MUTED); settingsSearch.setTextColor(INK);
        settingsSearch.setBackground(box(POPUP_SURFACE, POPUP_BORDER, 24));
        settingsSearch.setSingleLine(true);
        settingsSearch.setPadding(dp(16), dp(8), dp(16), dp(8));
        settingsSearch.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(46)));
        col.addView(settingsSearch);
        settingsScroll = new ScrollView(this);
        settingsList = new LinearLayout(this);
        settingsList.setOrientation(LinearLayout.VERTICAL);
        settingsList.setClickable(true);
        settingsScroll.addView(settingsList);
        settingsScroll.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        col.addView(settingsScroll);
        settingsClose = btn("Close");
        settingsClose.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        settingsClose.setOnClickListener(v -> settingsBack());
        col.addView(settingsClose);
        settingsSearch.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s2, int a, int b, int c) {}
            public void onTextChanged(CharSequence s2, int a, int b, int c) {
                if (settingsSearchSync || settingsStack.isEmpty()) return;
                settingsStack.get(settingsStack.size() - 1).query = s2.toString();
                renderSettingsRows();
            }
            public void afterTextChanged(Editable s2) {}
        });
        settingsDlg.setContentView(col);
        settingsDlg.setCanceledOnTouchOutside(false); // explicit Close/back only
        settingsDlg.setOnKeyListener((d, code, ev) -> {
            if (code == KeyEvent.KEYCODE_BACK && ev.getAction() == KeyEvent.ACTION_UP) {
                settingsBack(); return true;
            }
            return false;
        });
        settingsDlg.setOnDismissListener(d -> {
            settingsDlg = null; settingsStack.clear();
        });
        Window w = settingsDlg.getWindow();
        if (w != null) {
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT);
            w.setDimAmount(POPUP_DIM);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        col.setAlpha(0f);
        col.animate().alpha(1f).setDuration(150).start();
        settingsDlg.show();
    }
    void settingsBack() {
        if (BrowserLogic.settingsBackPops(settingsStack.size())) {
            settingsStack.remove(settingsStack.size() - 1);
            renderSettings();
        } else if (settingsDlg != null) settingsDlg.dismiss();
    }
    void closeSettings() { if (settingsDlg != null) settingsDlg.dismiss(); }
    void refreshSettings() {
        if (settingsDlg != null && settingsDlg.isShowing()
                && !settingsStack.isEmpty()) renderSettingsRows();
    }
    void renderSettings() {
        if (settingsStack.isEmpty()) return;
        SettingsFrame f = settingsStack.get(settingsStack.size() - 1);
        settingsHead.setText(settingsStack.size() > 1 ? "‹  " + f.title : f.title);
        settingsClose.setText(settingsStack.size() > 1 ? "Back" : "Close");
        settingsSearchSync = true;
        settingsSearch.setText(f.query);
        settingsSearch.setSelection(f.query.length());
        settingsSearchSync = false;
        renderSettingsRows();
        settingsScroll.post(() -> settingsScroll.scrollTo(0, f.scrollY));
    }
    void renderSettingsRows() {
        if (settingsStack.isEmpty() || settingsList == null) return;
        SettingsFrame f = settingsStack.get(settingsStack.size() - 1);
        settingsList.removeAllViews();
        int shown = 0;
        List<SettingRow> rows;
        try { rows = f.supplier.get(); } catch (Exception e) { rows = new ArrayList<>(); }
        for (SettingRow row : rows) {
            if (!BrowserLogic.settingsMatches(f.query, row.label, row.value)) continue;
            shown++;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setMinimumHeight(dp(56));
            item.setPadding(dp(4), dp(8), dp(4), dp(8));
            item.setClickable(true);
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView lab = new TextView(this);
            lab.setText(row.label); lab.setTextColor(INK); lab.setTextSize(15);
            TextView val = new TextView(this);
            val.setText(row.value); val.setTextColor(MUTED); val.setTextSize(12);
            texts.addView(lab); texts.addView(val);
            item.addView(texts);
            if (row.nested) {
                TextView chev = new TextView(this);
                chev.setText("›"); chev.setTextColor(MUTED); chev.setTextSize(20);
                chev.setPadding(dp(8), 0, dp(4), 0);
                item.addView(chev);
            }
            item.setOnClickListener(v -> {
                f.scrollY = settingsScroll.getScrollY();
                int depthBefore = settingsStack.size();
                try { row.action.run(); } catch (Exception ignored) {}
                if (row.closes) { closeSettings(); return; }
                // Toggle/sub-dialog: sheet stays open, values refresh in place.
                // Nested page push already rendered via settingsPage().
                if (settingsStack.size() == depthBefore) renderSettingsRows();
            });
            settingsList.addView(item);
            settingsList.addView(divider());
        }
        if (shown == 0) {
            TextView empty = tv("No settings match.\n\n✌ VENOMEUM", 13, MUTED);
            empty.setGravity(Gravity.CENTER);
            settingsList.addView(empty);
        }
    }

    void engineDialog() {
        String[] names = {"DuckDuckGo", "Google", "Bing", "Brave"};
        String[] keys = {"duckduckgo", "google", "bing", "brave"};
        int selected = BrowserLogic.engineIndex(engine());
        LinearLayout card = popupCard();
        TextView title = new TextView(this);
        title.setText("Search engine");
        title.setTextColor(INK); title.setTextSize(16);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setPadding(0, 0, 0, dp(8));
        card.addView(title);
        Dialog[] holder = new Dialog[1];
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(50));
            row.setPadding(dp(12), 0, dp(12), 0);
            row.setClickable(true);
            if (i == selected) row.setBackground(box(SURFACE, POPUP_BORDER, 12));
            TextView radio = new TextView(this);
            radio.setText(i == selected ? "●" : "○");
            radio.setTextColor(i == selected ? INK : MUTED);
            radio.setTextSize(15);
            radio.setPadding(0, 0, dp(12), 0);
            TextView lab = new TextView(this);
            lab.setText(names[i] + (i == 0 ? " (default)" : ""));
            lab.setTextColor(i == selected ? INK : MUTED);
            lab.setTextSize(15);
            lab.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView check = new TextView(this);
            check.setText(i == selected ? "✓" : "");
            check.setTextColor(INK); check.setTextSize(16);
            row.addView(radio); row.addView(lab); row.addView(check);
            row.setOnClickListener(v -> {
                prefs.edit().putString("engine", keys[idx]).apply();
                if (holder[0] != null) holder[0].dismiss();
                refreshSettings();
            });
            card.addView(row);
        }
        holder[0] = showPopup(card, Gravity.CENTER);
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
        new AlertDialog.Builder(this).setTitle("Venomeum Browser v0.4.7")
            .setMessage("✌ VENOMEUM\n\nOriginal clean-room WebView browser.\n"
                + "UX model inspired by Via (lightweight, per-site config). "
                + "Extension model inspired by Kiwi Browser (extension-lite subset). "
                + "Not a Via fork, not Chromium; no Via/Kiwi code or assets copied.\n\n"
                + "Theme: Venomeum Wallet selective monochrome halftone.\n\n"
                + "Credits:\nmuse.ai — main builder\ngemini.google.com — UI/UX\ngrok.com — UI/UX\nclaude.ai — auditor\n\n"
                + "WebView security: " + webViewHealth() + "\n"
                + BrowserLogic.CONTENT_ACCESS_AUDIT + "\n\n"
                + "Wallet boundary: no keys are held in this browser and it never signs. Signing happens in Venomeum Wallet — check approvals there.\n\n"
                + diagnosticsText() + "\n"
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
        TextView cap = tv("Supports userscripts (.user.js), content-script .zip/.crx bundles, "
            + "and simple Chrome Web Store content-script extensions (Route A import). "
            + "Background pages/service workers and most chrome.* APIs are unsupported. "
            + "Never install wallet/password extensions here.", 12, MUTED);
        cap.setBackground(box(SURFACE, BORDER, 8));
        cap.setPadding(dp(10), dp(8), dp(10), dp(8));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.setMargins(0, 0, 0, dp(10)); cap.setLayoutParams(clp);
        col.addView(cap);
        AlertDialog[] holder = new AlertDialog[1];
        Button store = btn("⬇ Install from Chrome Web Store (paste link / ID)");
        store.setOnClickListener(v -> { if (holder[0] != null) holder[0].dismiss(); webStoreInstallDialog(); });
        col.addView(store);
        Button install = btn("＋ Install from file (.user.js, .zip or .crx)");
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
                + "• Extension .zip/.crx with manifest.json content_scripts (js/css + matches)\n"
                + "• Chrome Web Store import (Route A): open a chromewebstore.google.com/detail page "
                + "and tap Install to Venomeum, or paste a link/ID here\n"
                + "• Match patterns: *://*.domain/* style subset, <all_urls>\n"
                + "• Shims: GM_addStyle/GM_log, chrome.storage.local/sync (page-origin localStorage), "
                + "chrome.i18n.getMessage, chrome.runtime.id/getURL\n"
                + "• Injection at page start (best effort) and page finish, wrapped in an IIFE "
                + "with a local chrome shim (page cannot reach the bridge)\n\n"
                + "NOT supported (no fake claims):\n"
                + "• background pages, MV3 service workers, popup UI, most chrome.* APIs, "
                + "webRequest, native messaging — such extensions are rejected with reasons\n"
                + "• Full CRX3 signature-chain verification (ID/header match is verified)\n\n"
                + "⚠ " + BrowserLogic.WEB_STORE_TERMS_WARNING + "\n\n"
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
                loadIn(cur(), normalize(contents));
            return;
        }
        if ((req == REQ_IMPORT || req == REQ_BACKUP_IMPORT) && data.getData() != null) {
            try (InputStream is = getContentResolver().openInputStream(data.getData())) {
                String text = new String(readAll(is), StandardCharsets.UTF_8);
                if (req == REQ_BACKUP_IMPORT)
                    toast(importBackupJson(text) ? "Backup imported" : "Not a Venomeum backup file");
                else toast("Imported " + importBookmarksText(text) + " bookmarks");
            } catch (Exception e) { toast("Import failed: " + e.getMessage()); }
            return;
        }
        if ((req == REQ_EXPORT || req == REQ_BACKUP_EXPORT) && data.getData() != null) {
            writeToUri(data.getData(), req == REQ_EXPORT ? bookmarksExportHtml() : backupJson());
            return;
        }
        if (req == REQ_FILE && data.getData() != null) {
            try (InputStream is = getContentResolver().openInputStream(data.getData())) {
                byte[] bytes = readAll(is);
                if (bytes.length > 10_000_000) {
                    installError("File is larger than the 10 MB extension-lite limit.");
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
            .setMessage(reason + "\n\nExtension-lite runs content scripts only — "
                + "no background pages, service workers, or most chrome.* APIs.")
            .setPositiveButton("OK", null).show();
    }

    // ---------- v0.4.5 Route A: Web Store import ----------
    void maybeWebStoreBanner(Tab tab, String url) {
        String id = BrowserLogic.webStoreExtensionId(url);
        if (id == null || tab != cur() || url.equals(tab.storePromptUrl)) return;
        tab.storePromptUrl = url;
        new AlertDialog.Builder(this)
            .setTitle("Install to Venomeum?")
            .setMessage("Chrome Web Store extension " + id + "\n\n"
                + "Extension-lite can import simple content-script extensions only. "
                + "Anything needing a background page, service worker, or unsupported "
                + "chrome.* APIs will be rejected with reasons.\n\n⚠ "
                + BrowserLogic.WEB_STORE_TERMS_WARNING)
            .setPositiveButton("Install to Venomeum", (d, w) -> downloadCrx(id))
            .setNegativeButton("Not now", null).show();
    }
    void webStoreInstallDialog() {
        EditText input = new EditText(this);
        input.setHint("https://chromewebstore.google.com/detail/…  or extension ID");
        input.setTextColor(INK); input.setHintTextColor(MUTED);
        Tab t = cur();
        String curId = t == null ? null : BrowserLogic.webStoreExtensionId(t.url);
        if (curId != null) input.setText(curId);
        new AlertDialog.Builder(this).setTitle("Install from Chrome Web Store")
            .setMessage("⚠ " + BrowserLogic.WEB_STORE_TERMS_WARNING)
            .setView(input)
            .setPositiveButton("Download & install", (d, w) -> {
                String text = input.getText().toString().trim();
                String id = BrowserLogic.webStoreExtensionId(text);
                if (id == null && BrowserLogic.isExtensionId(text.toLowerCase()))
                    id = text.toLowerCase();
                if (id == null) { installError("That is not a Web Store detail link or a 32-character extension ID (a-p)."); return; }
                downloadCrx(id);
            }).setNegativeButton("Cancel", null).show();
    }
    void downloadCrx(String id) {
        toast("Downloading extension " + id + "…");
        new Thread(() -> {
            try {
                java.net.HttpURLConnection conn = (java.net.HttpURLConnection)
                    new java.net.URL(BrowserLogic.crxDownloadUrl(id)).openConnection();
                conn.setInstanceFollowRedirects(true);
                conn.setConnectTimeout(15000); conn.setReadTimeout(30000);
                conn.setRequestProperty("User-Agent", DESKTOP_UA);
                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) throw new Exception("HTTP " + code);
                byte[] bytes;
                try (InputStream is = conn.getInputStream()) { bytes = readAll(is); }
                if (bytes.length > 10_000_000) throw new Exception("CRX larger than 10 MB limit");
                uiHandler.post(() -> {
                    try { installExtension(bytes, id, "Chrome Web Store"); }
                    catch (Exception e) { installError(e.getMessage()); }
                });
            } catch (Exception e) {
                uiHandler.post(() -> installError("Download failed: " + e.getMessage()
                    + "\nThe update endpoint is not a supported public API and may refuse the request."));
            }
        }, "vmh-crx-download").start();
    }
    void installExtension(byte[] bytes) throws Exception {
        installExtension(bytes, null, "file");
    }
    void installExtension(byte[] bytes, String expectedId, String source) throws Exception {
        JSONObject ext = new JSONObject();
        boolean isCrx = bytes.length > 4 && bytes[0]=='C' && bytes[1]=='r'
            && bytes[2]=='2' && bytes[3]=='4';
        byte[] zipBytes = bytes;
        String crxId = expectedId;
        if (isCrx) {
            String err = BrowserLogic.verifyCrx(bytes, expectedId);
            if (err != null) { installError(err); return; }
            crxId = BrowserLogic.crxEmbeddedId(bytes);
            int off = BrowserLogic.crxZipOffset(bytes);
            zipBytes = java.util.Arrays.copyOfRange(bytes, off, bytes.length);
        }
        boolean isZip = zipBytes.length > 2 && zipBytes[0] == 'P' && zipBytes[1] == 'K';
        if (isZip) {
            Map<String, String> files = new HashMap<>();
            ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes));
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.isDirectory()) continue;
                byte[] content = readAll(zis);
                if (content.length <= 2_000_000)
                    files.put(entry.getName(), new String(content, StandardCharsets.UTF_8));
            }
            String manifestText = null; String prefix = "";
            for (Map.Entry<String, String> e : files.entrySet()) {
                if (e.getKey().equals("manifest.json") || e.getKey().endsWith("/manifest.json")) {
                    // prefer the shallowest manifest
                    if (manifestText == null || e.getKey().length() < prefix.length() + 13) {
                        manifestText = e.getValue();
                        prefix = e.getKey().substring(0, e.getKey().length() - "manifest.json".length());
                    }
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
            // i18n messages (default locale, else en)
            JSONObject messages = new JSONObject();
            String locale = manifest.optString("default_locale", "en");
            String msgText = files.get(prefix + "_locales/" + locale + "/messages.json");
            if (msgText == null) msgText = files.get(prefix + "_locales/en/messages.json");
            if (msgText != null) {
                try {
                    JSONObject raw = new JSONObject(msgText);
                    java.util.Iterator<String> keys = raw.keys();
                    while (keys.hasNext()) {
                        String k = keys.next();
                        JSONObject v = raw.optJSONObject(k);
                        if (v != null) messages.put(k, v.optString("message", ""));
                    }
                } catch (Exception ignored) {}
            }
            String rawName = manifest.optString("name", "Extension");
            String name = rawName;
            if (rawName.startsWith("__MSG_") && rawName.endsWith("__"))
                name = messages.optString(rawName.substring(6, rawName.length() - 2), rawName);
            // Reject unsupported extensions with a clear reason list.
            java.util.List<String> reasons = BrowserLogic.manifestRejectReasons(manifestText);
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
            for (int i = 0; i < jsAll.length(); i++)
                for (String api : BrowserLogic.unsupportedChromeApis(jsAll.optString(i)))
                    if (!reasons.contains(api + " used by content script"))
                        reasons.add(api + " used by content script");
            if (!reasons.isEmpty()) {
                installError("\"" + name + "\" cannot run in extension-lite:\n• "
                    + String.join("\n• ", reasons));
                return;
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
            ext.put("name", name);
            ext.put("type", isCrx ? "crx content-scripts" : "zip content-scripts");
            ext.put("matches", matches); ext.put("js", jsAll); ext.put("css", cssAll);
            ext.put("messages", messages);
            if (crxId != null) ext.put("id", crxId);
            ext.put("version", manifest.optString("version", ""));
            ext.put("source", source);
            if (BrowserLogic.isSensitiveExtension(name, manifestText)) {
                final JSONObject pending = ext;
                new AlertDialog.Builder(this)
                    .setTitle("⚠ Wallet/password extension warning")
                    .setMessage("\"" + name + "\" looks like a wallet or password extension. "
                        + "Extension-lite scripts run in page context — a malicious site could "
                        + "tamper with them. Do NOT use it for keys, seeds, or passwords. "
                        + "Signing belongs in Venomeum Wallet.")
                    .setPositiveButton("Install anyway", (d, w) -> finishInstall(pending))
                    .setNegativeButton("Cancel", null).show();
                return;
            }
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
        finishInstall(ext);
    }
    void finishInstall(JSONObject ext) {
        try {
            ext.put("enabled", true);
            JSONArray exts = loadArray("extensions");
            // Replace same-ID install instead of duplicating.
            String id = ext.optString("id", "");
            if (!id.isEmpty())
                for (int i = exts.length() - 1; i >= 0; i--) {
                    JSONObject o = exts.optJSONObject(i);
                    if (o != null && id.equals(o.optString("id", ""))) exts.remove(i);
                }
            exts.put(ext); saveArray("extensions", exts);
            toast("Installed: " + ext.optString("name"));
        } catch (Exception e) { installError(e.getMessage()); }
    }
    /** chrome.* shim (storage/i18n/runtime basics), local to the IIFE. */
    String chromeShimJs(JSONObject ext) {
        String id = ext.optString("id", "venomeum-extension-lite");
        JSONObject messages = ext.optJSONObject("messages");
        return "var chrome=(function(){"
            + "var ID=" + JSONObject.quote(id) + ";"
            + "var MSG=" + (messages == null ? "{}" : messages.toString()) + ";"
            + "function area(){var P='__vmh_ext_'+ID+'_';"
            + "function read(k){try{var v=localStorage.getItem(P+k);return v===null?undefined:JSON.parse(v);}catch(e){return undefined;}}"
            + "function done(cb,val){if(cb)try{cb(val);}catch(e){}return Promise.resolve(val);}"
            + "return{"
            + "get:function(keys,cb){var out={};"
            + "if(keys===null||keys===undefined){for(var i=0;i<localStorage.length;i++){var k=localStorage.key(i);"
            + "if(k&&k.indexOf(P)===0)out[k.slice(P.length)]=read(k.slice(P.length));}}"
            + "else if(typeof keys==='string'){var v=read(keys);if(v!==undefined)out[keys]=v;}"
            + "else if(Array.isArray(keys)){keys.forEach(function(k){var v=read(k);if(v!==undefined)out[k]=v;});}"
            + "else{Object.keys(keys).forEach(function(k){var v=read(k);out[k]=v===undefined?keys[k]:v;});}"
            + "return done(cb,out);},"
            + "set:function(items,cb){Object.keys(items||{}).forEach(function(k){"
            + "try{localStorage.setItem(P+k,JSON.stringify(items[k]));}catch(e){}});return done(cb);},"
            + "remove:function(keys,cb){(Array.isArray(keys)?keys:[keys]).forEach(function(k){"
            + "try{localStorage.removeItem(P+k);}catch(e){}});return done(cb);},"
            + "clear:function(cb){var ks=[];for(var i=0;i<localStorage.length;i++){var k=localStorage.key(i);"
            + "if(k&&k.indexOf(P)===0)ks.push(k);}ks.forEach(function(k){localStorage.removeItem(k);});return done(cb);}"
            + "};}"
            + "var store=area();"
            + "return{storage:{local:store,sync:store,onChanged:{addListener:function(){}}},"
            + "i18n:{getMessage:function(k,subs){var m=MSG[k]||'';"
            + "if(subs){(Array.isArray(subs)?subs:[subs]).forEach(function(v,i){"
            + "m=m.replace(new RegExp('\\\\$'+(i+1),'g'),String(v));});}return m;},"
            + "getUILanguage:function(){return navigator.language||'en';}},"
            + "runtime:{id:ID,getURL:function(p){return 'venomeum-extension://'+ID+'/'+String(p||'').replace(/^\\//,'');},"
            + "getManifest:function(){return{name:" + JSONObject.quote(ext.optString("name", ""))
            + ",version:" + JSONObject.quote(ext.optString("version", "")) + "};},"
            + "lastError:null}};"
            + "})();";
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
            // Isolation as far as WebView allows: everything runs inside an
            // IIFE; chrome/GM_* are locals, never hung on window, and no
            // native bridge is exposed to extension code (VMH_ prompt
            // bridge stays top-frame-checked and extension code gets no
            // handle to it beyond what any page script has).
            StringBuilder sb = new StringBuilder();
            sb.append("(function(){try{");
            sb.append(chromeShimJs(o));
            sb.append("var GM_addStyle=function(css){var s=document.createElement('style');")
              .append("s.textContent=css;(document.head||document.documentElement).appendChild(s);};");
            sb.append("var GM_log=function(m){console.log('[Venomeum ext]',m);};");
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

    // ---------- v0.4.1: ABP adblock engine ----------
    void parseAbpText(String text) {
        if (text == null) return;
        for (String line : text.split("\n")) {
            String[] r = BrowserLogic.parseAbpLine(line);
            if (r == null) continue;
            abpRuleCount++;
            if (r[0].equals("network")) abpHosts.add(r[1]);
            else if (r[0].equals("exception")) abpExceptions.add(r[1]);
            else cosmeticRules.add(r);
        }
    }
    void loadAbpRules() {
        abpHosts.clear(); abpExceptions.clear(); cosmeticRules.clear(); abpRuleCount = 0;
        parseAbpText(prefs.getString("custom_filters", ""));
        try {
            File f = new File(getFilesDir(), "abp-subscription.txt");
            if (f.exists()) parseAbpText(new String(
                readAll(new FileInputStream(f)), StandardCharsets.UTF_8));
        } catch (Exception ignored) {}
    }
    void addCustomFilter(String filter) {
        String curFilters = prefs.getString("custom_filters", "");
        if (!curFilters.contains(filter))
            prefs.edit().putString("custom_filters",
                curFilters.isEmpty() ? filter : curFilters + "\n" + filter).apply();
        loadAbpRules();
    }
    void adFiltersDialog() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(BG2); col.setPadding(dp(14), dp(14), dp(14), dp(14));
        TextView head = tv("Ad filters (ABP subset)", 16, INK); head.setPadding(0,0,0,dp(6));
        col.addView(head);
        TextView info = tv("Built-in hosts: " + blocklist.size()
            + " · ABP rules loaded: " + abpRuleCount
            + " (" + abpHosts.size() + " network, " + cosmeticRules.size() + " cosmetic, "
            + abpExceptions.size() + " exceptions)\nBlocked on this page: "
            + (cur() == null ? 0 : cur().blocked)
            + "\nSubscription: " + prefs.getString("abp_subscription_url", "(none)")
            + "\nUpdated: " + prefs.getString("abp_subscription_updated", "never"), 12, MUTED);
        col.addView(info);
        AlertDialog[] holder = new AlertDialog[1];
        Button add = btn("＋ Add custom filter (||host^ or domain##selector)");
        add.setOnClickListener(v -> { holder[0].dismiss(); addFilterDialog(); });
        col.addView(add);
        Button list = btn("Custom filters (" +
            prefs.getString("custom_filters", "").split("\n").length + ")");
        list.setOnClickListener(v -> { holder[0].dismiss(); customFiltersDialog(); });
        col.addView(list);
        Button sub = btn("List subscription URL / update now");
        sub.setOnClickListener(v -> { holder[0].dismiss(); subscriptionDialog(); });
        col.addView(sub);
        Button mark = btn("◎ Mark as ad (tap element on page)");
        mark.setOnClickListener(v -> { holder[0].dismiss(); markAsAd(); });
        col.addView(mark);
        ScrollView scroll = new ScrollView(this); scroll.addView(col);
        holder[0] = new AlertDialog.Builder(this).setView(scroll)
            .setNegativeButton("Close", null).create();
        holder[0].show();
    }
    void addFilterDialog() {
        EditText input = new EditText(this);
        input.setHint("||ads.example.com^  or  example.com##.banner");
        input.setTextColor(INK); input.setHintTextColor(MUTED);
        new AlertDialog.Builder(this).setTitle("Add custom filter").setView(input)
            .setPositiveButton("Add", (d, w) -> {
                String f = input.getText().toString().trim();
                String err = BrowserLogic.validateCustomFilter(f);
                if (err != null) { toast(err); return; }
                addCustomFilter(f); toast("Filter added");
                Tab t = cur(); if (t != null && !t.home) t.wv.reload();
            }).setNegativeButton("Cancel", null).show();
    }
    void customFiltersDialog() {
        String text = prefs.getString("custom_filters", "");
        String[] lines = text.isEmpty() ? new String[0] : text.split("\n");
        if (lines.length == 0) {
            new AlertDialog.Builder(this).setTitle("Custom filters")
                .setMessage("None yet. Add ||host^ or domain##selector rules, or use Mark as ad.")
                .setPositiveButton("OK", null).show(); return;
        }
        new AlertDialog.Builder(this).setTitle("Custom filters (tap to remove)")
            .setItems(lines, (d, w) -> {
                List<String> keep = new ArrayList<>();
                for (int i = 0; i < lines.length; i++) if (i != w) keep.add(lines[i]);
                prefs.edit().putString("custom_filters", String.join("\n", keep)).apply();
                loadAbpRules(); toast("Filter removed");
            }).setNegativeButton("Close", null).show();
    }
    void subscriptionDialog() {
        EditText input = new EditText(this);
        input.setText(prefs.getString("abp_subscription_url",
            "https://easylist.to/easylist/easylist.txt"));
        input.setTextColor(INK);
        new AlertDialog.Builder(this).setTitle("Filter list subscription")
            .setMessage("Paste an Adblock Plus format list URL. It is fetched as text, "
                + "cached on device, and parsed locally (||host^ + ##selector subset).")
            .setView(input)
            .setPositiveButton("Update now", (d, w) -> {
                String url = input.getText().toString().trim();
                prefs.edit().putString("abp_subscription_url", url).apply();
                updateSubscription(url);
            }).setNegativeButton("Cancel", null).show();
    }
    void updateSubscription(String url) {
        toast("Updating filter list…");
        new Thread(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                c.setConnectTimeout(15000); c.setReadTimeout(30000);
                c.setRequestProperty("User-Agent", "VenomeumBrowser/0.4.0");
                byte[] bytes = readAll(c.getInputStream());
                if (bytes.length > 8_000_000) throw new Exception("list too large (>8 MB)");
                File f = new File(getFilesDir(), "abp-subscription.txt");
                try (FileOutputStream out = new FileOutputStream(f)) { out.write(bytes); }
                runOnUiThread(() -> {
                    loadAbpRules();
                    prefs.edit().putString("abp_subscription_updated",
                        new java.util.Date().toString()).apply();
                    toast("Filter list updated: " + abpRuleCount + " ABP rules");
                });
            } catch (Exception e) {
                runOnUiThread(() -> toast("List update failed: " + e.getMessage()));
            }
        }).start();
    }
    void injectCosmeticAndCustomCss(Tab tab, String url) {
        if (url == null || !(url.startsWith("http://") || url.startsWith("https://"))) return;
        String origin = BrowserLogic.originOf(url);
        boolean adblock = siteBool(tab, "adblock", origin,
            prefs.getBoolean("adblock_default", true));
        String css = adblock ? BrowserLogic.cosmeticCss(
            BrowserLogic.cosmeticSelectorsFor(BrowserLogic.hostOf(url), new ArrayList<>(cosmeticRules))) : "";
        String custom = prefs.getString("custom_css", "");
        String all = (css + "\n" + custom).trim();
        if (all.isEmpty()) return;
        tab.wv.evaluateJavascript("(function(){var s=document.createElement('style');"
            + "s.textContent=" + JSONObject.quote(all) + ";"
            + "(document.head||document.documentElement).appendChild(s);})();", null);
    }
    void injectClipboardGuard(Tab tab) {
        tab.wv.evaluateJavascript("(function(){try{if(navigator.clipboard&&!window.__vmhClip){"
            + "window.__vmhClip=1;var r=navigator.clipboard.readText;"
            + "navigator.clipboard.readText=function(){prompt('VMH_CLIPBOARD');"
            + "return Promise.reject(new Error('blocked by Venomeum'));};}})();", null);
    }
    void markAsAd() {
        Tab t = cur();
        if (t == null || t.home) { toast("Open a page first"); return; }
        toast("Tap the element to hide");
        t.wv.evaluateJavascript("(function(){"
            + "function sel(el){if(el.id)return '#'+el.id;"
            + "var c=(el.className&&el.className.toString)?el.className.toString().trim().split(/\\s+/).filter(Boolean):[];"
            + "if(c.length)return el.tagName.toLowerCase()+'.'+c.join('.');"
            + "var p=el.parentNode;if(!p)return el.tagName.toLowerCase();"
            + "var i=Array.prototype.indexOf.call(p.children,el)+1;"
            + "return el.tagName.toLowerCase()+':nth-child('+i+')';}"
            + "document.addEventListener('click',function h(e){e.preventDefault();e.stopPropagation();"
            + "document.removeEventListener('click',h,true);"
            + "prompt('VMH_PICK:'+sel(e.target));},true);})();", null);
    }

    // ---------- v0.4.1: dark mode ----------
    void applyDarkMode(WebSettings s) {
        applyDarkMode(s, prefs.getBoolean("dark_web", false));
    }
    void applyDarkMode(WebSettings s, boolean dark) {
        // Framework algorithmic darkening (API 33+) via reflection so older
        // devices never link the method; CSS invert stays the fallback.
        try {
            java.lang.reflect.Method m = WebSettings.class
                .getMethod("setAlgorithmicDarkeningAllowed", boolean.class);
            m.invoke(s, dark);
        } catch (Exception ignored) {}
        try {
            java.lang.reflect.Method m = WebSettings.class
                .getMethod("setForceDark", int.class);
            m.invoke(s, dark ? 2 : 0); // FORCE_DARK_ON / OFF
        } catch (Exception ignored) {}
    }

    // ---------- v0.4.1: page tools ----------
    void pageToolsDialog() {
        Tab t = cur();
        if (t == null || t.home) { toast("Open a page first"); return; }
        String[] items = {"Resource sniffer", "Network log", "Page info & certificate",
            "View source", "Save as PDF", "Save offline page", "Mark as ad"};
        new AlertDialog.Builder(this).setTitle("Page tools").setItems(items, (d, w) -> {
            switch (w) {
                case 0: resourceSniffer(); break;
                case 1: networkLogDialog(); break;
                case 2: pageInfoDialog(); break;
                case 3: viewSource(); break;
                case 4: savePdf(); break;
                case 5: saveOffline(); break;
                case 6: markAsAd(); break;
            }
        }).show();
    }
    void textDialog(String title, String body) {
        TextView tv = tv(body, 12, INK);
        tv.setTextIsSelectable(true);
        ScrollView scroll = new ScrollView(this); scroll.addView(tv);
        new AlertDialog.Builder(this).setTitle(title).setView(scroll)
            .setPositiveButton("Copy", (d, w) -> {
                ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText(title, body));
                toast("Copied");
            }).setNegativeButton("Close", null).show();
    }
    void resourceSniffer() {
        Tab t = cur(); if (t == null) return;
        t.wv.evaluateJavascript(
            "(function(){var out=[];try{performance.getEntriesByType('resource')"
            + ".forEach(function(e){out.push(e.name)});}catch(e){}"
            + "document.querySelectorAll('img,script,link,video,audio,source')"
            + ".forEach(function(el){var u=el.src||el.href;if(u)out.push(u)});"
            + "return JSON.stringify(Array.from(new Set(out)).slice(0,400));})()",
            value -> {
                List<String> urls = new ArrayList<>();
                try {
                    String json = new org.json.JSONTokener(value).nextValue().toString();
                    JSONArray a = new JSONArray(json);
                    for (int i = 0; i < a.length(); i++) urls.add(a.optString(i));
                } catch (Exception ignored) {}
                synchronized (t.resources) {
                    for (String u : t.resources) if (!urls.contains(u)) urls.add(u);
                }
                if (urls.isEmpty()) { toast("No resources found"); return; }
                String[] items = new String[urls.size()];
                for (int i = 0; i < urls.size(); i++)
                    items[i] = BrowserLogic.classifyResource(urls.get(i)) + " · " + urls.get(i);
                new AlertDialog.Builder(this).setTitle("Resources (" + urls.size() + ")")
                    .setItems(items, (d, w) -> {
                        String u = urls.get(w);
                        new AlertDialog.Builder(this).setTitle(BrowserLogic.classifyResource(u))
                            .setMessage(u)
                            .setPositiveButton("Open", (dd, ww) -> loadIn(cur(), u))
                            .setNeutralButton("Download", (dd, ww) ->
                                startDownload(u, null, null, null))
                            .setNegativeButton("Copy", (dd, ww) -> {
                                ClipboardManager cm = (ClipboardManager)
                                    getSystemService(CLIPBOARD_SERVICE);
                                cm.setPrimaryClip(ClipData.newPlainText("url", u));
                                toast("Copied");
                            }).show();
                    }).setNegativeButton("Close", null).show();
            });
    }
    void networkLogDialog() {
        Tab t = cur(); if (t == null) return;
        StringBuilder sb = new StringBuilder();
        synchronized (t.netlog) {
            if (t.netlog.isEmpty()) sb.append("No requests logged yet on this tab.");
            for (String line : t.netlog) sb.append(line).append("\n");
        }
        textDialog("Network log (newest first)", sb.toString());
    }
    void pageInfoDialog() {
        Tab t = cur(); if (t == null || t.home) { toast("Open a page first"); return; }
        String cert = "No certificate (not HTTPS, or WebView has none cached).";
        try {
            SslCertificate c = t.wv.getCertificate();
            if (c != null) cert = BrowserLogic.certSummary(
                c.getIssuedTo() == null ? "" : c.getIssuedTo().getCName(),
                c.getIssuedBy() == null ? "" : c.getIssuedBy().getCName(),
                String.valueOf(c.getValidNotBeforeDate()),
                String.valueOf(c.getValidNotAfterDate()));
        } catch (Exception ignored) {}
        textDialog("Page info", "Title: " + t.title + "\nURL: " + t.url
            + "\nHost: " + BrowserLogic.hostOf(t.url)
            + "\nScheme: " + BrowserLogic.schemeOf(t.url)
            + "\nBlocked here: " + t.blocked
            + "\nResources seen: " + t.resources.size()
            + "\n\nCertificate\n" + cert);
    }
    void viewSource() {
        Tab t = cur(); if (t == null || t.home) { toast("Open a page first"); return; }
        t.wv.evaluateJavascript(
            "document.documentElement ? document.documentElement.outerHTML : ''",
            value -> {
                String html = value;
                try { html = new org.json.JSONTokener(value).nextValue().toString(); }
                catch (Exception ignored) {}
                if (html.length() > 200_000) html = html.substring(0, 200_000) + "\n… truncated";
                textDialog("View source", html);
            });
    }
    void savePdf() {
        Tab t = cur(); if (t == null || t.home) { toast("Open a page first"); return; }
        try {
            PrintManager pm = (PrintManager) getSystemService(PRINT_SERVICE);
            String name = (t.title == null || t.title.isEmpty() ? "Venomeum page" : t.title);
            pm.print(name, t.wv.createPrintDocumentAdapter(name), null);
        } catch (Exception e) { toast("PDF failed: " + e.getMessage()); }
    }
    void saveOffline() {
        Tab t = cur(); if (t == null || t.home) { toast("Open a page first"); return; }
        try {
            File dir = new File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "offline");
            if (!dir.exists()) dir.mkdirs();
            String name = BrowserLogic.shortcutId(t.url) + "-"
                + System.currentTimeMillis() + ".mht";
            File out = new File(dir, name);
            t.wv.saveWebArchive(out.getAbsolutePath(), false,
                value -> toast(value == null ? "Offline save failed" : "Saved offline: " + name));
        } catch (Exception e) { toast("Offline save failed: " + e.getMessage()); }
    }

    // ---------- v0.4.1: download manager ----------
    void downloadLocationDialog() {
        String[] names = {"Public Downloads folder", "Documents folder", "App folder (private)"};
        String[] keys = {"public", "documents", "app"};
        new AlertDialog.Builder(this).setTitle("Download location")
            .setItems(names, (d, w) -> {
                prefs.edit().putString("download_location", keys[w]).apply();
                toast("Downloads go to: " + names[w]);
            }).show();
    }
    void downloadsDialog() {
        JSONArray a = loadArray("downloads");
        if (a.length() == 0) {
            new AlertDialog.Builder(this).setTitle("Downloads")
                .setMessage("Nothing downloaded yet.\n\n✌ VENOMEUM")
                .setPositiveButton("OK", null).show(); return;
        }
        DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
        String[] items = new String[a.length()];
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            String name = o == null ? "" : o.optString("name", o.optString("url"));
            String detail = o == null ? "" : o.optString("url");
            long id = o == null ? -1 : o.optLong("id", -1);
            if (id >= 0) {
                try (Cursor cur = dm.query(new DownloadManager.Query().setFilterById(id))) {
                    if (cur != null && cur.moveToFirst()) {
                        int status = cur.getInt(cur.getColumnIndexOrThrow(
                            DownloadManager.COLUMN_STATUS));
                        long done = cur.getLong(cur.getColumnIndexOrThrow(
                            DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                        long total = cur.getLong(cur.getColumnIndexOrThrow(
                            DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                        int pct = BrowserLogic.downloadPercent(done, total);
                        detail = BrowserLogic.downloadStatusLabel(status)
                            + (pct >= 0 ? " " + pct + "%" : "")
                            + " · " + BrowserLogic.formatBytes(done)
                            + (total > 0 ? " / " + BrowserLogic.formatBytes(total) : "");
                    }
                } catch (Exception ignored) {}
            }
            items[i] = name + "\n" + detail;
        }
        new AlertDialog.Builder(this).setTitle("Downloads")
            .setItems(items, (d, w) -> downloadItemDialog(w))
            .setNeutralButton("Location", (d, w) -> downloadLocationDialog())
            .setNegativeButton("Close", null).show();
    }
    void downloadItemDialog(int idx) {
        JSONArray a = loadArray("downloads");
        JSONObject o = a.optJSONObject(idx);
        if (o == null) return;
        String[] actions = {"Open file", "Open source URL", "Copy URL",
            "Delete download", "Remove from list"};
        new AlertDialog.Builder(this).setTitle(o.optString("name", "Download"))
            .setMessage(o.optString("url")
                + "\n\nPause/resume: Android DownloadManager has no app pause API; "
                + "use Delete to cancel a running download.")
            .setItems(actions, (d, w) -> {
                DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                long id = o.optLong("id", -1);
                switch (w) {
                    case 0:
                        try {
                            Uri uri = id >= 0 ? dm.getUriForDownloadedFile(id) : null;
                            if (uri == null) { toast("File not ready yet"); break; }
                            Intent i = new Intent(Intent.ACTION_VIEW);
                            i.setDataAndType(uri, o.optString("mime", "*/*"));
                            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            startActivity(i);
                        } catch (Exception e) { toast("No app can open this file"); }
                        break;
                    case 1: loadIn(cur(), o.optString("url")); break;
                    case 2:
                        ClipboardManager cm = (ClipboardManager)
                            getSystemService(CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(ClipData.newPlainText("url", o.optString("url")));
                        toast("Copied"); break;
                    case 3:
                        if (id >= 0) dm.remove(id);
                        a.remove(idx); saveArray("downloads", a);
                        toast("Download deleted"); break;
                    case 4:
                        a.remove(idx); saveArray("downloads", a);
                        toast("Removed from list"); break;
                }
            }).show();
    }

    // ---------- v0.4.1: bookmarks / backup / shortcuts ----------
    void bookmarksDialog() {
        JSONArray a = loadArray("bookmarks");
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(BG2); col.setPadding(dp(14), dp(14), dp(14), dp(14));
        AlertDialog[] holder = new AlertDialog[1];
        Button imp = btn("Import bookmarks (HTML/JSON)");
        imp.setOnClickListener(v -> { holder[0].dismiss(); pickImportFile(REQ_IMPORT); });
        col.addView(imp);
        Button exp = btn("Export bookmarks (HTML)");
        exp.setOnClickListener(v -> { holder[0].dismiss(); createExportFile(REQ_EXPORT,
            "venomeum-bookmarks.html", "text/html"); });
        col.addView(exp);
        if (a.length() == 0) col.addView(tv("No bookmarks yet.\n\n✌ VENOMEUM", 13, MUTED));
        String lastFolder = null;
        // Sort copy by folder then title for display.
        List<JSONObject> sorted = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i) != null) sorted.add(a.optJSONObject(i));
        Collections.sort(sorted, (x, y) -> {
            int c = x.optString("folder").compareToIgnoreCase(y.optString("folder"));
            return c != 0 ? c : x.optString("title").compareToIgnoreCase(y.optString("title"));
        });
        for (JSONObject o : sorted) {
            String folder = o.optString("folder", "");
            if (!folder.equals(lastFolder)) {
                lastFolder = folder;
                TextView fh = tv(folder.isEmpty() ? "Bookmarks" : "▸ " + folder, 13, MUTED);
                fh.setPadding(0, dp(12), 0, dp(4)); col.addView(fh);
            }
            Button b = btn(o.optString("title", o.optString("url")) + "\n" + o.optString("url"));
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            b.setOnClickListener(v -> { holder[0].dismiss(); loadIn(cur(), o.optString("url")); });
            b.setOnLongClickListener(v -> {
                holder[0].dismiss();
                new AlertDialog.Builder(this).setTitle(o.optString("title"))
                    .setItems(new String[]{"Open", "Add to homepage", "Add launcher shortcut", "Delete"},
                    (d, w) -> {
                        if (w == 0) loadIn(cur(), o.optString("url"));
                        else if (w == 1) addFavorite(o.optString("title"), o.optString("url"));
                        else if (w == 2) pinShortcut(o.optString("title"), o.optString("url"));
                        else { removeBookmark(o.optString("url")); bookmarksDialog(); }
                    }).show();
                return true;
            });
            col.addView(b);
        }
        ScrollView scroll = new ScrollView(this); scroll.addView(col);
        holder[0] = new AlertDialog.Builder(this).setTitle("Bookmarks")
            .setView(scroll).setNegativeButton("Close", null).create();
        holder[0].show();
    }
    void removeBookmark(String url) {
        JSONArray a = loadArray("bookmarks"); JSONArray out = new JSONArray();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null && !o.optString("url").equals(url)) out.put(o);
        }
        saveArray("bookmarks", out); toast("Bookmark deleted");
    }
    void addFavorite(String title, String url) {
        JSONArray a = loadArray("favorites");
        try { JSONObject o = new JSONObject(); o.put("title", title); o.put("url", url); a.put(o); }
        catch (Exception ignored) {}
        saveArray("favorites", a); toast("Added to homepage");
        if (cur() != null && cur().home) showTab(current);
    }
    void pinShortcut(String title, String url) {
        if (url == null || url.isEmpty() || url.equals("about:home")) {
            toast("Open a page first"); return;
        }
        try {
            ShortcutManager sm = getSystemService(ShortcutManager.class);
            if (sm == null || !sm.isRequestPinShortcutSupported()) {
                toast("Launcher does not support pinned shortcuts"); return;
            }
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url), this, MainActivity.class);
            ShortcutInfo info = new ShortcutInfo.Builder(this, BrowserLogic.shortcutId(url))
                .setShortLabel(title == null || title.isEmpty() ? BrowserLogic.hostOf(url) : title)
                .setIcon(Icon.createWithResource(this, R.drawable.ic_launcher))
                .setIntent(i).build();
            sm.requestPinShortcut(info, null);
            toast("Shortcut requested — confirm on launcher");
        } catch (Exception e) { toast("Shortcut failed: " + e.getMessage()); }
    }
    void addShortcutDialog() {
        Tab t = cur();
        if (t == null || t.home) { toast("Open a page first"); return; }
        new AlertDialog.Builder(this).setTitle("Add shortcut")
            .setItems(new String[]{"Add to Venomeum homepage", "Add launcher shortcut"},
            (d, w) -> {
                if (w == 0) addFavorite(t.title, t.url);
                else pinShortcut(t.title, t.url);
            }).show();
    }
    void pickImportFile(int req) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("*/*");
        try { startActivityForResult(i, req); }
        catch (Exception e) { toast("No file picker available"); }
    }
    void createExportFile(int req, String name, String mime) {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE); i.setType(mime);
        i.putExtra(Intent.EXTRA_TITLE, name);
        try { startActivityForResult(i, req); }
        catch (Exception e) { toast("No file picker available"); }
    }
    String bookmarksExportHtml() {
        StringBuilder sb = new StringBuilder(
            "<!DOCTYPE NETSCAPE-Bookmark-file-1>\n<META HTTP-EQUIV=\"Content-Type\" "
            + "CONTENT=\"text/html; charset=UTF-8\">\n<TITLE>Venomeum Bookmarks</TITLE>\n"
            + "<H1>Venomeum Bookmarks</H1>\n<DL><p>\n");
        JSONArray a = loadArray("bookmarks");
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null) sb.append(BrowserLogic.bookmarkHtmlLine(
                o.optString("title"), o.optString("url"), o.optString("folder"))).append("\n");
        }
        return sb.append("</DL><p>\n").toString();
    }
    int importBookmarksText(String text) {
        JSONArray a = loadArray("bookmarks");
        int added = 0;
        try {
            if (text.trim().startsWith("[")) {
                JSONArray in = new JSONArray(text);
                for (int i = 0; i < in.length(); i++) {
                    JSONObject o = in.optJSONObject(i);
                    if (o != null && o.optString("url").startsWith("http")) { a.put(o); added++; }
                }
            } else {
                for (String line : text.split("\n")) {
                    String[] bm = BrowserLogic.parseBookmarkHtmlLine(line);
                    if (bm == null) continue;
                    JSONObject o = new JSONObject();
                    o.put("title", bm[0]); o.put("url", bm[1]); o.put("folder", bm[2]);
                    a.put(o); added++;
                }
            }
        } catch (Exception ignored) {}
        saveArray("bookmarks", a);
        return added;
    }
    void backupDialog() {
        new AlertDialog.Builder(this).setTitle("Data backup")
            .setMessage("Exports bookmarks, favorites, history, custom filters, "
                + "extension-lite list and settings as JSON. No passwords or keys "
                + "(this browser holds none).")
            .setItems(new String[]{"Export backup JSON", "Import backup JSON",
                "Export bookmarks HTML", "Import bookmarks HTML/JSON"},
            (d, w) -> {
                if (w == 0) createExportFile(REQ_BACKUP_EXPORT, "venomeum-backup.json", "application/json");
                else if (w == 1) pickImportFile(REQ_BACKUP_IMPORT);
                else if (w == 2) createExportFile(REQ_EXPORT, "venomeum-bookmarks.html", "text/html");
                else pickImportFile(REQ_IMPORT);
            }).show();
    }
    String backupJson() {
        try {
            JSONObject root = new JSONObject();
            root.put("venomeum_backup", 1);
            root.put("version", "0.4.0");
            root.put("bookmarks", loadArray("bookmarks"));
            root.put("favorites", loadArray("favorites"));
            root.put("crypto_tracker", loadArray("crypto_tracker"));
            root.put("history", loadArray("history"));
            root.put("extensions", loadArray("extensions"));
            root.put("custom_filters", prefs.getString("custom_filters", ""));
            JSONObject settings = new JSONObject();
            for (Map.Entry<String, ?> e : prefs.getAll().entrySet()) {
                String k = e.getKey();
                if (k.startsWith("site_") || k.equals("session")) continue;
                settings.put(k, String.valueOf(e.getValue()));
            }
            root.put("settings", settings);
            return root.toString(2);
        } catch (Exception e) { return "{}"; }
    }
    boolean importBackupJson(String text) {
        if (!BrowserLogic.looksLikeBackupJson(text)) return false;
        try {
            JSONObject root = new JSONObject(text);
            if (root.optJSONArray("bookmarks") != null) saveArray("bookmarks", root.optJSONArray("bookmarks"));
            if (root.optJSONArray("favorites") != null) saveArray("favorites", root.optJSONArray("favorites"));
            if (root.optJSONArray("crypto_tracker") != null) saveArray("crypto_tracker", root.optJSONArray("crypto_tracker"));
            if (root.optJSONArray("history") != null) saveArray("history", root.optJSONArray("history"));
            if (root.optJSONArray("extensions") != null) saveArray("extensions", root.optJSONArray("extensions"));
            prefs.edit().putString("custom_filters", root.optString("custom_filters", "")).apply();
            loadAbpRules();
            return true;
        } catch (Exception e) { return false; }
    }
    void writeToUri(Uri uri, String text) {
        try (java.io.OutputStream out = getContentResolver().openOutputStream(uri)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
            toast("Exported");
        } catch (Exception e) { toast("Export failed: " + e.getMessage()); }
    }

    // ---------- v0.4.1: misc settings ----------
    void defaultBrowserSettings() {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                android.app.role.RoleManager rm = getSystemService(android.app.role.RoleManager.class);
                if (rm != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_BROWSER)
                        && !rm.isRoleHeld(android.app.role.RoleManager.ROLE_BROWSER)) {
                    startActivityForResult(
                        rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_BROWSER), 47);
                    return;
                }
                if (rm != null && rm.isRoleHeld(android.app.role.RoleManager.ROLE_BROWSER)) {
                    toast("Venomeum is already the default browser"); return;
                }
            }
            startActivity(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS));
        } catch (Exception e) {
            try { startActivity(new Intent(Settings.ACTION_APPLICATION_SETTINGS)); }
            catch (Exception ignored) { toast("Open system Settings → Default apps → Browser"); }
        }
    }
    void uaPresetDialog() {
        String[] names = {"Mobile (default)", "Desktop", "iPhone", "iPad", "Android tablet"};
        String[] keys = {"mobile", "desktop", "iphone", "ipad", "tablet"};
        new AlertDialog.Builder(this).setTitle("User-agent preset")
            .setItems(names, (d, w) -> {
                prefs.edit().putString("ua_preset", keys[w]).apply();
                Tab t = cur();
                if (t != null && !t.home) { applySiteSettings(t, t.url); t.wv.reload(); }
                toast("User-agent: " + names[w]);
            }).show();
    }
    void customCssDialog() {
        EditText input = new EditText(this);
        input.setText(prefs.getString("custom_css", ""));
        input.setHint("body{font-size:18px}  /* applied to every page */");
        input.setTextColor(INK); input.setHintTextColor(MUTED);
        input.setMinLines(4);
        new AlertDialog.Builder(this).setTitle("Custom CSS").setView(input)
            .setPositiveButton("Save", (d, w) -> {
                prefs.edit().putString("custom_css", input.getText().toString()).apply();
                Tab t = cur(); if (t != null && !t.home) t.wv.reload();
                toast("Custom CSS saved");
            }).setNegativeButton("Cancel", null).show();
    }

    // ---------- v0.4.1: long-press menu ----------
    boolean longPressMenu(Tab tab) {
        WebView.HitTestResult hit = tab.wv.getHitTestResult();
        if (hit == null || hit.getExtra() == null) return false;
        final String extra = hit.getExtra();
        int type = hit.getType();
        boolean isImage = type == WebView.HitTestResult.IMAGE_TYPE
            || type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE;
        boolean isLink = type == WebView.HitTestResult.SRC_ANCHOR_TYPE
            || type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE;
        if (!isImage && !isLink && type != WebView.HitTestResult.EMAIL_TYPE
                && type != WebView.HitTestResult.PHONE_TYPE) return false;
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        if (isLink) {
            labels.add("Open link"); actions.add(() -> loadIn(cur(), extra));
            labels.add("Open in new tab"); actions.add(() -> newTab(tab.incognito, extra));
            labels.add("Open in background tab"); actions.add(() -> {
                int keep = current; newTab(tab.incognito, extra);
                if (tabs.size() > 1) showTab(keep);
            });
            labels.add("Copy link"); actions.add(() -> {
                ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("url", extra)); toast("Link copied");
            });
            labels.add("Copy link text / URL"); actions.add(() -> {
                ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("text", extra)); toast("Copied");
            });
            labels.add("Share link"); actions.add(() -> {
                Intent i = new Intent(Intent.ACTION_SEND); i.setType("text/plain");
                i.putExtra(Intent.EXTRA_TEXT, extra);
                startActivity(Intent.createChooser(i, "Share link"));
            });
        }
        if (isImage) {
            labels.add("View image"); actions.add(() -> loadIn(cur(), extra));
            labels.add("Save image"); actions.add(() ->
                startDownload(extra, null, null, "image/*"));
            labels.add("Copy image URL"); actions.add(() -> {
                ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("url", extra)); toast("Image URL copied");
            });
            labels.add("Search by image"); actions.add(() ->
                loadIn(cur(), BrowserLogic.searchByImageUrl(extra)));
        }
        if (labels.isEmpty()) return false;
        new AlertDialog.Builder(this)
            .setTitle(extra.length() > 80 ? extra.substring(0, 80) + "…" : extra)
            .setItems(labels.toArray(new String[0]), (d, w) -> actions.get(w).run())
            .show();
        return true;
    }
}
