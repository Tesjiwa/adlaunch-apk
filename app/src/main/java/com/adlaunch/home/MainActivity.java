package com.adlaunch.home;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity {

    private static final int REQ_DEFAULT_HOME = 1001;
    private static final String PREFS = "adlaunch_prefs";

    private FrameLayout root;
    private ImageView ambBg;
    private View scrimView;
    private FrameLayout contentHost;
    private FrameLayout splashOverlay;
    private TextView toastBanner;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;

    private int curTab = 0;      // 0=Cinema, 1=Console, 2=Gallery, 3=Settings
    private int curLayout = 0;   // 0,1,2
    private int curCatIdx = 0;
    private int curCard = 0;
    private int curSet = 0;
    private boolean splashEnabled = true;
    private boolean splashActive = false;
    private boolean autoSlide = true;
    private boolean defaultHomePromptShown = false;

    private final String[] CATS = {"Trending", "Film", "Drama", "Olahraga"};
    private List<AppItem> installedApps = new ArrayList<>();
    private final Map<String, Bitmap> posterCache = new LinkedHashMap<>();

    static class FeedItem {
        String title, src, rating, year, desc, style;
        int hue;
        FeedItem(String t, String s, String r, String y, String d, String st, int h) {
            title = t; src = s; rating = r; year = y; desc = d; style = st; hue = h;
        }
    }

    static class AppItem {
        String pkg, name, cat;
        Drawable icon;
        int colorA, colorB;
        boolean isAll;
        AppItem(String p, String n, String c, Drawable i, int ca, int cb, boolean all) {
            pkg = p; name = n; cat = c; icon = i; colorA = ca; colorB = cb; isAll = all;
        }
    }

    static class SmoonItem {
        String label, pkg, cls, note;
        boolean ok;
        SmoonItem(String l, String p, String c, boolean o, String n) {
            label = l; pkg = p; cls = c; ok = o; note = n;
        }
    }

    private final Map<String, FeedItem[]> FEEDS = new LinkedHashMap<>();
    private final SmoonItem[] SMOON_MENUS = {
        new SmoonItem("HDMI / Live TV", "com.softwinner.awlivetv", "com.softwinner.awlivetv.MainActivity", true, "Terverifikasi am start"),
        new SmoonItem("Bersihkan RAM", "com.htc.clearmemory", "com.htc.clearmemory.MainActivity", true, "Terverifikasi am start"),
        new SmoonItem("Pengaturan SmoonOS", "com.htc.smoonos", "com.htc.smoonos.activity.MainSettingActivity", true, "exported=true"),
        new SmoonItem("Wi-Fi", "com.htc.smoonos", "com.htc.smoonos.activity.WifiActivity", true, "exported=true"),
        new SmoonItem("Jaringan", "com.htc.smoonos", "com.htc.smoonos.activity.NetworkActivity", true, "exported=true"),
        new SmoonItem("Kabel LAN", "com.htc.smoonos", "com.htc.smoonos.activity.WiredActivity", true, "exported=true"),
        new SmoonItem("Bluetooth", "com.htc.smoonos", "com.htc.smoonos.activity.BluetoothActivity", true, "exported=true"),
        new SmoonItem("Daya / Timer", "com.htc.smoonos", "com.htc.smoonos.activity.PowerActivity", true, "exported=true"),
        new SmoonItem("File Manager", "com.hisilicon.explorer", "com.hisilicon.explorer.activity.MainExplorerActivity", true, "MAIN + LAUNCHER"),
        new SmoonItem("Update Firmware", "com.htc.htcotaupdate", "com.activity.MainActivity", true, "MAIN + LAUNCHER"),
        new SmoonItem("Keystone", "com.htc.smoonos", "com.htc.smoonos.activity.MainSettingActivity", false, "Terkunci -> Pengaturan"),
        new SmoonItem("Mode Proyeksi", "com.htc.smoonos", "com.htc.smoonos.activity.MainSettingActivity", false, "Terkunci -> Pengaturan"),
        new SmoonItem("Mode Gambar", "com.htc.smoonos", "com.htc.smoonos.activity.MainSettingActivity", false, "Terkunci -> Pengaturan"),
        new SmoonItem("Mode Suara", "com.htc.smoonos", "com.htc.smoonos.activity.MainSettingActivity", false, "Terkunci -> Pengaturan")
    };

    private TextView activeClock, activeDate;
    private final Runnable clockTick = new Runnable() {
        @Override public void run() { updateClock(); handler.postDelayed(this, 10000); }
    };
    private final Runnable slideTick = new Runnable() {
        @Override public void run() {
            if (autoSlide && !splashActive && curTab == 0) {
                curCard = (curCard + 1) % FEEDS.get(CATS[curCatIdx]).length;
                renderCurrentTab();
            }
            handler.postDelayed(this, 6000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);

        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        curLayout = prefs.getInt("layout", 0);
        curTab = curLayout;
        splashEnabled = prefs.getBoolean("splash", true);
        autoSlide = prefs.getBoolean("autoslide", true);

        initFeeds();
        loadInstalledApps();

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#060812"));

        ambBg = new ImageView(this);
        ambBg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(ambBg, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        scrimView = new View(this);
        root.addView(scrimView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        contentHost = new FrameLayout(this);
        root.addView(contentHost, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        toastBanner = new TextView(this);
        toastBanner.setTextColor(Color.WHITE);
        toastBanner.setTextSize(13f);
        toastBanner.setTypeface(null, Typeface.BOLD);
        toastBanner.setPadding(dp(20), dp(9), dp(20), dp(9));
        GradientDrawable tbg = new GradientDrawable();
        tbg.setColor(Color.parseColor("#F0090C16"));
        tbg.setCornerRadius(dp(999));
        tbg.setStroke(dp(1), Color.parseColor("#40FFFFFF"));
        toastBanner.setBackground(tbg);
        toastBanner.setVisibility(View.GONE);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        tlp.bottomMargin = dp(20);
        root.addView(toastBanner, tlp);

        splashOverlay = new FrameLayout(this);
        splashOverlay.setVisibility(View.GONE);
        root.addView(splashOverlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(root);
        applyImmersive();
        renderCurrentTab();

        if (splashEnabled) playSplash();
    }

    private void initFeeds() {
        FEEDS.put("Trending", new FeedItem[]{
            new FeedItem("Orbit Terakhir", "TMDB Populer", "8.9", "2026", "Ekspedisi pulang dari stasiun luar angkasa terpencil ketika sinyal bumi tiba-tiba padam.", "cosmic", 236),
            new FeedItem("Garam Muda - Eps 11", "Viu", "8.6", "2026", "Persahabatan dan ambisi di kota pesisir berubah saat rahasia lama kembali terbuka.", "sunset", 28),
            new FeedItem("Neon District 9", "MovieBox", "8.4", "2025", "Detektif malam menelusuri sindikat memori digital di balik gedung pencakar langit.", "neon", 318),
            new FeedItem("Final Champions Night", "RBTV+", "9.1", "Live", "Sorotan pertandingan besar, analisis cepat, dan cuplikan gol terbaik pekan ini.", "stadium", 196),
            new FeedItem("Lembah Kabut", "YouTube", "8.2", "2026", "Dokumenter sinematik menyusuri pegunungan vulkanik saat fajar dalam kualitas HD.", "action", 158)
        });
        FEEDS.put("Film", new FeedItem[]{
            new FeedItem("Sinyal Hilang", "MovieBox", "8.5", "2026", "Seorang operator radio menangkap pesan misterius yang mengarah ke kota mati di utara.", "neon", 265),
            new FeedItem("Batas Langit", "TMDB Populer", "8.8", "2026", "Pilot penguji muda mempertaruhkan segalanya dalam misi lintas atmosfer pertama.", "cosmic", 204),
            new FeedItem("Dapur Nenek", "Viu", "8.7", "2025", "Kisah hangat keluarga yang kembali berkumpul menyelamatkan kedai legendaris.", "sunset", 34),
            new FeedItem("Pelarian Tengah Malam", "MovieBox", "8.1", "2025", "Kurir kota terjebak kejar-kejaran semalaman karena paket tanpa nama pengirim.", "action", 12),
            new FeedItem("Komet Merah", "TMDB Populer", "8.3", "2026", "Dua astronom amatir berlomba memetakan lintasan komet sebelum langit kota tertutup.", "cosmic", 342)
        });
        FEEDS.put("Drama", new FeedItem[]{
            new FeedItem("Bloody Flower - Eps 1", "Viu", "8.8", "2026", "Misteri kematian beruntun di kota pelabuhan membuka kisah dua bersaudara yang terpisah.", "neon", 290),
            new FeedItem("Go Back Couple", "Viu", "8.6", "2025", "Pasangan yang lelah dengan rutinitas tiba-tiba terbangun kembali di masa kuliah.", "sunset", 350),
            new FeedItem("Hujan Bulan Juni", "MovieBox", "8.4", "2026", "Surat lama yang terselip di perpustakaan tua mempertemukan dua kisah dari era berbeda.", "action", 212),
            new FeedItem("Jendela Timur", "YouTube", "8.0", "2026", "Mini seri indie berlatar gang sempit dan kafe kecil yang buka hingga dini hari.", "neon", 178),
            new FeedItem("Senja di Pelabuhan", "Viu", "8.3", "2025", "Kisah sederhana para pekerja malam menghadapi perubahan kota yang begitu cepat.", "sunset", 22)
        });
        FEEDS.put("Olahraga", new FeedItem[]{
            new FeedItem("Big Match 20.00 WIB", "RBTV+", "9.2", "Live", "Laga puncak pekan ini lengkap dengan statistik langsung dan ulangan momen penting.", "stadium", 132),
            new FeedItem("Top 10 Gol Pekan Ini", "YouTube", "8.9", "HD", "Kompilasi tendangan jarak jauh dan serangan balik tercepat dari liga dunia.", "stadium", 42),
            new FeedItem("Balap Malam Sirkuit", "RBTV+", "8.5", "HD", "Aksi adu kecepatan di bawah lampu sorot sirkuit jalan raya yang menantang.", "action", 6),
            new FeedItem("Highlight Final Basket", "YouTube", "8.7", "HD", "Kuarter penentuan penuh ketegangan dengan tembakan tiga angka di detik terakhir.", "neon", 218),
            new FeedItem("Dokumenter Sang Juara", "TMDB Populer", "8.8", "2026", "Perjalanan latihan keras dan strategi tim hingga mengangkat trofi musim ini.", "cosmic", 168)
        });
    }

    private int accentColor() {
        if (curLayout == 1) return Color.parseColor("#38BDF8");
        if (curLayout == 2) return Color.parseColor("#FDE68A");
        return Color.parseColor("#FBBF24");
    }

    private void applyThemeScrim() {
        GradientDrawable g;
        if (curLayout == 1) {
            g = new GradientDrawable(GradientDrawable.Orientation.BL_TR,
                new int[]{Color.parseColor("#E6050914"), Color.parseColor("#C20C1630"), Color.parseColor("#CC141B38")});
            ambBg.setAlpha(0.28f);
        } else if (curLayout == 2) {
            g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#E6120A18"), Color.parseColor("#B8221024"), Color.parseColor("#D6140B18")});
            ambBg.setAlpha(0.32f);
        } else {
            g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{Color.parseColor("#EB04060E"), Color.parseColor("#7A04060E"), Color.parseColor("#2E04060E")});
            ambBg.setAlpha(0.85f);
        }
        scrimView.setBackground(g);
    }

    private void renderCurrentTab() {
        applyThemeScrim();
        FeedItem[] list = FEEDS.get(CATS[curCatIdx]);
        FeedItem active = list[curCard % list.length];
        ambBg.setImageBitmap(getPoster(active.style, active.hue));

        contentHost.removeAllViews();
        if (curTab == 0) contentHost.addView(buildCinema(list, active));
        else if (curTab == 1) contentHost.addView(buildConsole(list, active));
        else if (curTab == 2) contentHost.addView(buildGallery(list, active));
        else contentHost.addView(buildSettings());

        updateClock();
    }

    /* ============ 1. CINEMA ============ */
    private View buildCinema(final FeedItem[] list, final FeedItem active) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(26), dp(16), dp(26), dp(14));

        // Top Bar
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout pills = new LinearLayout(this);
        pills.setOrientation(LinearLayout.HORIZONTAL);
        pills.setPadding(dp(4), dp(4), dp(4), dp(4));
        pills.setBackground(glassBg(999, "#B30D1222", "#38FFFFFF"));
        for (int i = 0; i < CATS.length; i++) {
            final int idx = i;
            boolean sel = i == curCatIdx;
            TextView tv = pillBtn(CATS[i], sel ? Color.WHITE : Color.TRANSPARENT, sel ? Color.parseColor("#0A0E19") : Color.parseColor("#CCFFFFFF"));
            tv.setOnClickListener(v -> { curCatIdx = idx; curCard = 0; renderCurrentTab(); });
            pills.addView(tv);
        }
        top.addView(pills);

        View spacer = new View(this);
        top.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        LinearLayout clockBox = new LinearLayout(this);
        clockBox.setOrientation(LinearLayout.VERTICAL);
        clockBox.setGravity(Gravity.END);
        clockBox.setPadding(0, 0, dp(10), 0);
        activeClock = mkText("", 22, Color.WHITE, true);
        activeDate = mkText("", 10, Color.parseColor("#C2FFFFFF"), false);
        clockBox.addView(activeClock);
        clockBox.addView(activeDate);
        top.addView(clockBox);

        top.addView(circleTool("⌕", () -> showSearchDialog()));
        top.addView(circleTool("TV", () -> openSmoon("HDMI / Live TV")));
        top.addView(circleTool("⚡", () -> openSmoon("Bersihkan RAM")));
        top.addView(circleTool("⚙", () -> { curTab = 3; renderCurrentTab(); }));
        wrap.addView(top);

        // Hero
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.BOTTOM);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        hlp.bottomMargin = dp(8);
        hero.setLayoutParams(hlp);

        LinearLayout meta = new LinearLayout(this);
        meta.setOrientation(LinearLayout.HORIZONTAL);
        meta.setGravity(Gravity.CENTER_VERTICAL);
        meta.addView(badge(active.src, accentColor(), Color.parseColor("#171000")));
        meta.addView(space(dp(6)));
        meta.addView(badge("★ " + active.rating, Color.parseColor("#9E000000"), Color.parseColor("#FDE047")));
        meta.addView(space(dp(6)));
        meta.addView(badge(active.year, Color.parseColor("#24FFFFFF"), Color.WHITE));
        hero.addView(meta);

        TextView title = mkText(active.title, 34, Color.WHITE, true);
        title.setMaxLines(1);
        title.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams ttlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ttlp.topMargin = dp(6);
        hero.addView(title, ttlp);

        TextView desc = mkText(active.desc, 12.5f, Color.parseColor("#DBFFFFFF"), false);
        desc.setMaxLines(1);
        desc.setEllipsize(TextUtils.TruncateAt.END);
        hero.addView(desc);

        LinearLayout acts = new LinearLayout(this);
        acts.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = dp(10);
        acts.setLayoutParams(alp);
        acts.addView(actionBtn("▶  Putar", true, () -> openSearch(active.title)));
        acts.addView(space(dp(10)));
        acts.addView(actionBtn("ⓘ  Info", false, () -> showInfoDialog(active)));
        hero.addView(acts);
        wrap.addView(hero);

        // 5 Cards Deck
        LinearLayout deck = new LinearLayout(this);
        deck.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(112));
        dlp.bottomMargin = dp(10);
        deck.setLayoutParams(dlp);
        for (int i = 0; i < list.length; i++) {
            final int idx = i;
            final FeedItem item = list[i];
            boolean sel = i == curCard;
            FrameLayout card = new FrameLayout(this);
            card.setFocusable(true);
            card.setBackground(focusStrokeBg(14, Color.TRANSPARENT, sel ? accentColor() : Color.parseColor("#44FFFFFF")));
            card.setClipToOutline(true);
            ImageView img = new ImageView(this);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            img.setImageBitmap(getPoster(item.style, item.hue));
            card.addView(img, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            View ov = new View(this);
            ov.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{Color.parseColor("#E6000000"), Color.parseColor("#26000000")}));
            card.addView(ov, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            LinearLayout inner = new LinearLayout(this);
            inner.setOrientation(LinearLayout.VERTICAL);
            inner.setPadding(dp(8), dp(7), dp(8), dp(8));
            TextView topRow = mkText("★ " + item.rating + "   " + item.year, 9.5f, Color.parseColor("#FDE047"), true);
            inner.addView(topRow);
            inner.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));
            TextView ct = mkText(item.title, 11.5f, Color.WHITE, true);
            ct.setMaxLines(1);
            ct.setEllipsize(TextUtils.TruncateAt.END);
            TextView cs = mkText(item.src, 9.5f, Color.parseColor("#CCFFFFFF"), false);
            cs.setMaxLines(1);
            inner.addView(ct);
            inner.addView(cs);
            card.addView(inner, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            if (sel) {
                View bar = new View(this);
                bar.setBackgroundColor(accentColor());
                FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3), Gravity.BOTTOM);
                card.addView(bar, blp);
            }

            attachZoom(card, 1.05f);
            card.setOnClickListener(v -> { curCard = idx; renderCurrentTab(); showToast("Dipilih: " + item.title); });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, sel ? 1.65f : 1f);
            if (i < list.length - 1) clp.rightMargin = dp(8);
            deck.addView(card, clp);
        }
        wrap.addView(deck);

        // Dock 8 Aplikasi
        LinearLayout dock = new LinearLayout(this);
        dock.setOrientation(LinearLayout.HORIZONTAL);
        dock.setGravity(Gravity.CENTER);
        dock.setPadding(dp(8), dp(6), dp(8), dp(6));
        dock.setBackground(glassBg(20, "#B30D1222", "#38FFFFFF"));
        List<AppItem> dApps = getDockApps();
        for (final AppItem a : dApps) {
            LinearLayout tile = new LinearLayout(this);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER);
            tile.setFocusable(true);
            tile.setBackground(focusStrokeBg(14, Color.TRANSPARENT, Color.TRANSPARENT));
            tile.setPadding(dp(4), dp(4), dp(4), dp(4));

            FrameLayout icBox = new FrameLayout(this);
            icBox.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{a.colorA, a.colorB}));
            icBox.setClipToOutline(true);
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(a.icon);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            int pad = a.isAll ? dp(9) : dp(2);
            iv.setPadding(pad, pad, pad, pad);
            icBox.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            tile.addView(icBox, new LinearLayout.LayoutParams(dp(40), dp(40)));

            TextView nm = mkText(a.name, 10.5f, Color.WHITE, true);
            nm.setGravity(Gravity.CENTER);
            nm.setMaxLines(1);
            nm.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nlp.topMargin = dp(3);
            tile.addView(nm, nlp);

            attachZoom(tile, 1.08f);
            tile.setOnClickListener(v -> {
                if (a.isAll) showAllAppsDialog();
                else openApp(a.pkg);
            });
            dock.addView(tile, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        }
        wrap.addView(dock, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(76)));
        return wrap;
    }

    /* ============ 2. CONSOLE ============ */
    private View buildConsole(final FeedItem[] list, final FeedItem active) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(22), dp(16), dp(22), dp(16));

        // Sidebar kiri
        LinearLayout rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setGravity(Gravity.CENTER_HORIZONTAL);
        rail.setPadding(dp(6), dp(14), dp(6), dp(14));
        rail.setBackground(glassBg(20, "#B30C1326", "#387DD3FC"));
        TextView mark = mkText("A", 18, Color.parseColor("#031521"), true);
        mark.setGravity(Gravity.CENTER);
        mark.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{Color.parseColor("#38BDF8"), Color.parseColor("#818CF8")}));
        rail.addView(mark, new LinearLayout.LayoutParams(dp(40), dp(40)));
        rail.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));
        rail.addView(circleTool("⌂", () -> { curTab = 0; curLayout = 0; renderCurrentTab(); }));
        rail.addView(space(dp(6)));
        rail.addView(circleTool("⌕", () -> showSearchDialog()));
        rail.addView(space(dp(6)));
        rail.addView(circleTool("⚡", () -> openSmoon("Bersihkan RAM")));
        rail.addView(space(dp(6)));
        rail.addView(circleTool("⚙", () -> { curTab = 3; renderCurrentTab(); }));
        rail.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));
        row.addView(rail, new LinearLayout.LayoutParams(dp(58), ViewGroup.LayoutParams.MATCH_PARENT));
        row.addView(space(dp(12)));

        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.VERTICAL);

        // Top Grid
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        FrameLayout spot = new FrameLayout(this);
        spot.setFocusable(true);
        spot.setBackground(focusStrokeBg(18, Color.parseColor("#0C1326"), Color.parseColor("#387DD3FC")));
        ImageView simg = new ImageView(this);
        simg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        simg.setImageBitmap(getPoster(active.style, active.hue));
        spot.addView(simg, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        View sov = new View(this);
        sov.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{Color.parseColor("#EE040712"), Color.parseColor("#33040712")}));
        spot.addView(sov, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout sb = new LinearLayout(this);
        sb.setOrientation(LinearLayout.VERTICAL);
        sb.setGravity(Gravity.BOTTOM);
        sb.setPadding(dp(14), dp(12), dp(14), dp(12));
        sb.addView(badge(active.src + "  ★ " + active.rating, Color.parseColor("#38BDF8"), Color.parseColor("#031521")));
        sb.addView(mkText(active.title, 20, Color.WHITE, true));
        TextView sd = mkText(active.desc, 11, Color.parseColor("#CCFFFFFF"), false);
        sd.setMaxLines(1);
        sd.setEllipsize(TextUtils.TruncateAt.END);
        sb.addView(sd);
        spot.addView(sb, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        spot.setOnClickListener(v -> openSearch(active.title));
        attachZoom(spot, 1.03f);
        top.addView(spot, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.6f));
        top.addView(space(dp(10)));

        LinearLayout clockCard = new LinearLayout(this);
        clockCard.setOrientation(LinearLayout.VERTICAL);
        clockCard.setPadding(dp(14), dp(14), dp(14), dp(14));
        clockCard.setBackground(glassBg(18, "#B30C1326", "#387DD3FC"));
        activeClock = mkText("", 34, Color.WHITE, true);
        activeDate = mkText("", 11, Color.parseColor("#CCFFFFFF"), false);
        clockCard.addView(activeClock);
        clockCard.addView(activeDate);
        clockCard.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));
        clockCard.addView(badge("● ADT-3 Siap", Color.parseColor("#24FFFFFF"), Color.parseColor("#6EE7B7")));
        top.addView(clockCard, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        top.addView(space(dp(10)));

        LinearLayout quick = new LinearLayout(this);
        quick.setOrientation(LinearLayout.VERTICAL);
        LinearLayout qr1 = new LinearLayout(this); qr1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout qr2 = new LinearLayout(this); qr2.setOrientation(LinearLayout.HORIZONTAL);
        qr1.addView(quickTile("HDMI", "Buka langsung", () -> openSmoon("HDMI / Live TV")), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        qr1.addView(space(dp(6)));
        qr1.addView(quickTile("SmoonOS", "Keystone & Fokus", () -> openSmoon("Pengaturan SmoonOS")), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        qr2.addView(quickTile("Wi-Fi", "Jaringan", () -> openSmoon("Wi-Fi")), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        qr2.addView(space(dp(6)));
        qr2.addView(quickTile("Bluetooth", "Audio", () -> openSmoon("Bluetooth")), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        quick.addView(qr1, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        quick.addView(space(dp(6)));
        quick.addView(qr2, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        top.addView(quick, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.25f));
        main.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 0.95f));
        main.addView(space(dp(12)));

        // Bottom Grid: 4x2 Apps + Recommendations
        LinearLayout bot = new LinearLayout(this);
        bot.setOrientation(LinearLayout.HORIZONTAL);

        LinearLayout appsCol = new LinearLayout(this);
        appsCol.setOrientation(LinearLayout.VERTICAL);
        appsCol.addView(mkText("APLIKASI PROYEKTOR", 10.5f, Color.parseColor("#B8FFFFFF"), true));
        appsCol.addView(space(dp(6)));
        List<AppItem> dApps = getDockApps();
        for (int r = 0; r < 2; r++) {
            LinearLayout ar = new LinearLayout(this);
            ar.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < 4; c++) {
                final AppItem a = dApps.get(r * 4 + c);
                LinearLayout tile = new LinearLayout(this);
                tile.setOrientation(LinearLayout.VERTICAL);
                tile.setGravity(Gravity.CENTER);
                tile.setFocusable(true);
                tile.setBackground(glassBg(14, "#B30C1326", "#387DD3FC"));
                ImageView iv = new ImageView(this);
                iv.setImageDrawable(a.icon);
                tile.addView(iv, new LinearLayout.LayoutParams(dp(36), dp(36)));
                TextView tv = mkText(a.name, 10.5f, Color.WHITE, true);
                tv.setMaxLines(1);
                tv.setEllipsize(TextUtils.TruncateAt.END);
                tile.addView(tv);
                attachZoom(tile, 1.06f);
                tile.setOnClickListener(v -> { if (a.isAll) showAllAppsDialog(); else openApp(a.pkg); });
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                if (c < 3) tlp.rightMargin = dp(8);
                ar.addView(tile, tlp);
            }
            LinearLayout.LayoutParams arlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
            if (r == 0) arlp.bottomMargin = dp(8);
            appsCol.addView(ar, arlp);
        }
        bot.addView(appsCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.4f));
        bot.addView(space(dp(12)));

        LinearLayout feedCol = new LinearLayout(this);
        feedCol.setOrientation(LinearLayout.VERTICAL);
        feedCol.addView(mkText("REKOMENDASI " + CATS[curCatIdx].toUpperCase(), 10.5f, Color.parseColor("#B8FFFFFF"), true));
        feedCol.addView(space(dp(6)));
        for (int i = 0; i < Math.min(3, list.length); i++) {
            final int idx = i;
            final FeedItem item = list[i];
            LinearLayout fr = new LinearLayout(this);
            fr.setOrientation(LinearLayout.HORIZONTAL);
            fr.setGravity(Gravity.CENTER_VERTICAL);
            fr.setPadding(dp(8), dp(6), dp(8), dp(6));
            fr.setFocusable(true);
            fr.setBackground(glassBg(14, i == curCard ? "#CC162240" : "#B30C1326", i == curCard ? "#FF38BDF8" : "#387DD3FC"));
            ImageView th = new ImageView(this);
            th.setScaleType(ImageView.ScaleType.CENTER_CROP);
            th.setImageBitmap(getPoster(item.style, item.hue));
            fr.addView(th, new LinearLayout.LayoutParams(dp(88), ViewGroup.LayoutParams.MATCH_PARENT));
            fr.addView(space(dp(8)));
            LinearLayout fm = new LinearLayout(this);
            fm.setOrientation(LinearLayout.VERTICAL);
            fm.addView(mkText(item.src + " · ★ " + item.rating, 9.5f, Color.parseColor("#7DD3FC"), true));
            TextView ft = mkText(item.title, 12, Color.WHITE, true);
            ft.setMaxLines(1);
            ft.setEllipsize(TextUtils.TruncateAt.END);
            fm.addView(ft);
            fr.addView(fm, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            fr.setOnClickListener(v -> { curCard = idx; renderCurrentTab(); });
            attachZoom(fr, 1.03f);
            LinearLayout.LayoutParams frlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
            if (i < 2) frlp.bottomMargin = dp(8);
            feedCol.addView(fr, frlp);
        }
        bot.addView(feedCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        main.addView(bot, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1.1f));

        row.addView(main, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        return row;
    }

    /* ============ 3. GALLERY ============ */
    private View buildGallery(final FeedItem[] list, final FeedItem active) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(24), dp(14), dp(24), dp(14));

        // Top Ribbon Apps
        LinearLayout ribbon = new LinearLayout(this);
        ribbon.setOrientation(LinearLayout.HORIZONTAL);
        ribbon.setGravity(Gravity.CENTER_VERTICAL);
        ribbon.setPadding(dp(6), dp(6), dp(6), dp(6));
        ribbon.setBackground(glassBg(999, "#B3221022", "#38FDE68A"));
        for (final AppItem a : getDockApps()) {
            LinearLayout pill = new LinearLayout(this);
            pill.setOrientation(LinearLayout.HORIZONTAL);
            pill.setGravity(Gravity.CENTER);
            pill.setFocusable(true);
            pill.setPadding(dp(6), dp(4), dp(6), dp(4));
            pill.setBackground(focusStrokeBg(999, Color.parseColor("#14FFFFFF"), Color.TRANSPARENT));
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(a.icon);
            pill.addView(iv, new LinearLayout.LayoutParams(dp(22), dp(22)));
            pill.addView(space(dp(5)));
            TextView tv = mkText(a.name, 10, Color.WHITE, true);
            tv.setMaxLines(1);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            pill.addView(tv);
            pill.setOnClickListener(v -> { if (a.isAll) showAllAppsDialog(); else openApp(a.pkg); });
            ribbon.addView(pill, new LinearLayout.LayoutParams(0, dp(34), 1f));
        }
        wrap.addView(ribbon);
        wrap.addView(space(dp(12)));

        LinearLayout split = new LinearLayout(this);
        split.setOrientation(LinearLayout.HORIZONTAL);

        // Left column
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(mkText("ADLAUNCH · GALLERY     " + CATS[curCatIdx], 10, Color.parseColor("#E0FDE68A"), true));
        activeClock = mkText("", 46, Color.WHITE, false);
        activeDate = mkText("", 11.5f, Color.parseColor("#CCFFFFFF"), false);
        left.addView(activeClock);
        left.addView(activeDate);
        left.addView(space(dp(8)));

        for (int i = 0; i < list.length; i++) {
            final int idx = i;
            final FeedItem item = list[i];
            boolean sel = i == curCard;
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setFocusable(true);
            r.setPadding(dp(8), dp(5), dp(8), dp(5));
            r.setBackground(glassBg(12, sel ? "#26FDE68A" : "#0DFFFFFF", sel ? "#88FDE68A" : "#18FFFFFF"));
            r.addView(mkText("0" + (i + 1), 11, Color.parseColor("#FDE68A"), true));
            r.addView(space(dp(8)));
            TextView tv = mkText(item.title, 11.5f, Color.WHITE, true);
            tv.setMaxLines(1);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            r.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            r.setOnClickListener(v -> { curCard = idx; renderCurrentTab(); });
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(36));
            rlp.bottomMargin = dp(5);
            left.addView(r, rlp);
        }

        LinearLayout utils = new LinearLayout(this);
        utils.setOrientation(LinearLayout.HORIZONTAL);
        utils.addView(actionBtn("HDMI", false, () -> openSmoon("HDMI / Live TV")), new LinearLayout.LayoutParams(0, dp(34), 1f));
        utils.addView(space(dp(4)));
        utils.addView(actionBtn("Wi-Fi", false, () -> openSmoon("Wi-Fi")), new LinearLayout.LayoutParams(0, dp(34), 1f));
        utils.addView(space(dp(4)));
        utils.addView(actionBtn("Set", false, () -> { curTab = 3; renderCurrentTab(); }), new LinearLayout.LayoutParams(0, dp(34), 1f));
        left.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1f));
        left.addView(utils);

        split.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        split.addView(space(dp(16)));

        // Right Poster
        FrameLayout poster = new FrameLayout(this);
        poster.setBackground(focusStrokeBg(20, Color.parseColor("#120A18"), Color.parseColor("#4DFDE68A")));
        ImageView pimg = new ImageView(this);
        pimg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        pimg.setImageBitmap(getPoster(active.style, active.hue));
        poster.addView(pimg, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        View pov = new View(this);
        pov.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{Color.parseColor("#F00C0612"), Color.parseColor("#330C0612")}));
        poster.addView(pov, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout pb = new LinearLayout(this);
        pb.setOrientation(LinearLayout.VERTICAL);
        pb.setGravity(Gravity.BOTTOM);
        pb.setPadding(dp(20), dp(16), dp(20), dp(18));
        pb.addView(badge(active.src + "  ★ " + active.rating + "  ·  " + active.year, Color.parseColor("#FDE68A"), Color.parseColor("#241400")));
        pb.addView(mkText(active.title, 30, Color.WHITE, true));
        pb.addView(mkText(active.desc, 12, Color.parseColor("#E0FFFFFF"), false));
        pb.addView(space(dp(10)));
        LinearLayout pa = new LinearLayout(this);
        pa.setOrientation(LinearLayout.HORIZONTAL);
        pa.addView(actionBtn("▶  Putar", true, () -> openSearch(active.title)));
        pa.addView(space(dp(8)));
        pa.addView(actionBtn("ⓘ  Info", false, () -> showInfoDialog(active)));
        pb.addView(pa);
        poster.addView(pb, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        split.addView(poster, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.8f));
        wrap.addView(split, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return wrap;
    }

    /* ============ 4. PENGATURAN SMOONOS ============ */
    private View buildSettings() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.HORIZONTAL);
        wrap.setPadding(dp(24), dp(18), dp(24), dp(18));

        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.VERTICAL);
        nav.setPadding(dp(14), dp(16), dp(14), dp(16));
        nav.setBackground(glassBg(20, "#E00F1426", "#38FFFFFF"));
        nav.addView(mkText("Pengaturan", 18, Color.WHITE, true));
        nav.addView(space(dp(10)));

        String[] navs = {"Menu SmoonOS", "Layout Beranda", "Splash & Performa", "← Kembali"};
        for (int i = 0; i < navs.length; i++) {
            final int idx = i;
            boolean act = (i < 3 && curSet == i);
            TextView b = pillBtn(navs[i], act ? Color.parseColor("#2AFFFFFF") : Color.parseColor("#12FFFFFF"), Color.WHITE);
            b.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            b.setOnClickListener(v -> {
                if (idx == 3) { curTab = curLayout; renderCurrentTab(); }
                else { curSet = idx; renderCurrentTab(); }
            });
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(42));
            blp.bottomMargin = dp(8);
            nav.addView(b, blp);
        }
        wrap.addView(nav, new LinearLayout.LayoutParams(dp(220), ViewGroup.LayoutParams.MATCH_PARENT));
        wrap.addView(space(dp(14)));

        ScrollView sv = new ScrollView(this);
        sv.setBackground(glassBg(20, "#E00F1426", "#38FFFFFF"));
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18), dp(18), dp(18), dp(18));

        if (curSet == 0) {
            panel.addView(mkText("Pemetaan SmoonOS (ADT-3)", 18, Color.WHITE, true));
            panel.addView(space(dp(8)));
            for (final SmoonItem m : SMOON_MENUS) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(12), dp(10), dp(12), dp(10));
                row.setFocusable(true);
                row.setBackground(glassBg(12, "#14FFFFFF", "#2AFFFFFF"));
                LinearLayout txt = new LinearLayout(this);
                txt.setOrientation(LinearLayout.VERTICAL);
                txt.addView(mkText(m.label, 13, Color.WHITE, true));
                txt.addView(mkText(m.pkg + " · " + m.note, 10, Color.parseColor("#99FFFFFF"), false));
                row.addView(txt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                row.addView(badge(m.ok ? "Langsung" : "Via Pengaturan",
                    m.ok ? Color.parseColor("#3810B981") : Color.parseColor("#38F59E0B"),
                    m.ok ? Color.parseColor("#6EE7B7") : Color.parseColor("#FCD34D")));
                row.setOnClickListener(v -> openSmoon(m.label));
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = dp(6);
                panel.addView(row, rlp);
            }
        } else if (curSet == 1) {
            panel.addView(mkText("Pilih Layout Utama", 18, Color.WHITE, true));
            panel.addView(space(dp(10)));
            String[] ls = {
                "1 · CINEMA — Dock Bawah + 5 Kartu Horizontal",
                "2 · CONSOLE — Sidebar Kiri + Grid Aplikasi 4×2",
                "3 · GALLERY — Pita Atas + Indeks & Poster Raksasa"
            };
            for (int i = 0; i < 3; i++) {
                final int idx = i;
                boolean act = curLayout == i;
                TextView btn = pillBtn(ls[i] + (act ? "  [AKTIF]" : ""), act ? accentColor() : Color.parseColor("#1AFFFFFF"), act ? Color.BLACK : Color.WHITE);
                btn.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
                btn.setOnClickListener(v -> {
                    curLayout = idx;
                    prefs.edit().putInt("layout", idx).apply();
                    renderCurrentTab();
                    showToast("Layout utama diperbarui");
                });
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
                blp.bottomMargin = dp(8);
                panel.addView(btn, blp);
            }
        } else {
            panel.addView(mkText("Splash & Performa", 18, Color.WHITE, true));
            panel.addView(space(dp(10)));
            TextView b1 = pillBtn("Intro Splash Saat Pertama Buka: " + (splashEnabled ? "AKTIF" : "MATI"), Color.parseColor("#1AFFFFFF"), Color.WHITE);
            b1.setOnClickListener(v -> {
                splashEnabled = !splashEnabled;
                prefs.edit().putBoolean("splash", splashEnabled).apply();
                renderCurrentTab();
            });
            TextView b2 = pillBtn("Putar Ulang Intro Splash", Color.parseColor("#2A38BDF8"), Color.WHITE);
            b2.setOnClickListener(v -> playSplash());
            TextView b3 = pillBtn("Auto-Slide Kartu Cinema: " + (autoSlide ? "AKTIF" : "MATI"), Color.parseColor("#1AFFFFFF"), Color.WHITE);
            b3.setOnClickListener(v -> {
                autoSlide = !autoSlide;
                prefs.edit().putBoolean("autoslide", autoSlide).apply();
                renderCurrentTab();
            });
            TextView b4 = pillBtn("Jadikan AdLaunch Sebagai Launcher Default", accentColor(), Color.BLACK);
            b4.setOnClickListener(v -> requestSetDefaultHome());
            for (TextView b : new TextView[]{b1, b2, b3, b4}) {
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
                blp.bottomMargin = dp(8);
                panel.addView(b, blp);
            }
        }
        sv.addView(panel);
        wrap.addView(sv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        return wrap;
    }

    /* ============ SPLASH SCREEN ============ */
    private void playSplash() {
        splashActive = true;
        splashOverlay.removeAllViews();
        splashOverlay.setVisibility(View.VISIBLE);
        splashOverlay.setAlpha(1f);
        splashOverlay.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{Color.parseColor("#FF101833"), Color.parseColor("#FF050712")}));

        LinearLayout center = new LinearLayout(this);
        center.setOrientation(LinearLayout.VERTICAL);
        center.setGravity(Gravity.CENTER);

        TextView word = mkText("AdLaunch", 46, Color.WHITE, true);
        TextView tag = mkText("SMART PROJECTOR LAUNCHER", 11, Color.parseColor("#CCBAE6FD"), true);
        tag.setLetterSpacing(0.25f);
        final TextView status = mkText("Menyiapkan antarmuka...", 12, Color.parseColor("#AAFFFFFF"), false);

        center.addView(word);
        center.addView(tag);
        center.addView(space(dp(24)));

        FrameLayout track = new FrameLayout(this);
        track.setBackground(glassBg(999, "#24FFFFFF", "#00FFFFFF"));
        final View fill = new View(this);
        fill.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{Color.parseColor("#38BDF8"), Color.parseColor("#818CF8"), Color.parseColor("#FBBF24")}));
        track.addView(fill, new FrameLayout.LayoutParams(dp(1), dp(4)));
        center.addView(track, new LinearLayout.LayoutParams(dp(260), dp(4)));

        center.addView(space(dp(10)));
        center.addView(status);

        splashOverlay.addView(center, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        TextView skip = mkText("Tekan OK untuk lewati", 11, Color.parseColor("#88FFFFFF"), false);
        skip.setPadding(dp(12), dp(6), dp(12), dp(6));
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.END);
        slp.rightMargin = dp(24);
        slp.bottomMargin = dp(20);
        splashOverlay.addView(skip, slp);
        splashOverlay.setOnClickListener(v -> finishSplash());

        ValueAnimator anim = ValueAnimator.ofInt(1, dp(260));
        anim.setDuration(2200);
        anim.addUpdateListener(a -> {
            ViewGroup.LayoutParams lp = fill.getLayoutParams();
            lp.width = (int) a.getAnimatedValue();
            fill.setLayoutParams(lp);
        });
        anim.start();

        handler.postDelayed(() -> status.setText("Menyambungkan layanan SmoonOS..."), 750);
        handler.postDelayed(() -> status.setText("Memuat aplikasi & rekomendasi..."), 1500);
        handler.postDelayed(this::finishSplash, 2400);
    }

    private void finishSplash() {
        if (!splashActive) return;
        splashActive = false;
        splashOverlay.animate().alpha(0f).setDuration(320).withEndAction(() -> splashOverlay.setVisibility(View.GONE)).start();
        checkAndPromptDefaultHome();
    }

    /* ============ POSTER GENERATOR (SESUAI SVG DEMO HTML) ============ */
    private Bitmap getPoster(String style, int hue) {
        String key = style + "_" + hue;
        Bitmap cached = posterCache.get(key);
        if (cached != null) return cached;

        int w = 480, h = 270;
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        int cDark = Color.HSVToColor(new float[]{(hue - 24 + 360) % 360, 0.78f, 0.14f});
        int cMid = Color.HSVToColor(new float[]{hue % 360, 0.75f, 0.34f});
        int cHi = Color.HSVToColor(new float[]{(hue + 38) % 360, 0.78f, 0.72f});

        p.setShader(new LinearGradient(0, 0, w, h, new int[]{cDark, cMid, cHi}, null, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);

        if ("cosmic".equals(style)) {
            p.setColor(cHi);
            p.setAlpha(190);
            c.drawCircle(w * 0.72f, h * 0.40f, 64, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(5);
            p.setColor(Color.WHITE);
            p.setAlpha(140);
            c.drawOval(new RectF(w * 0.48f, h * 0.32f, w * 0.96f, h * 0.50f), p);
            p.setStyle(Paint.Style.FILL);
        } else if ("neon".equals(style)) {
            p.setColor(cHi); p.setAlpha(95);
            c.drawCircle(w * 0.75f, h * 0.34f, 80, p);
            p.setColor(cDark); p.setAlpha(240);
            int[] xs = {0, 36, 72, 128, 178, 224, 290, 340, 410};
            int[] hs = {110, 145, 92, 165, 118, 152, 98, 175, 130};
            for (int i = 0; i < xs.length; i++) c.drawRect(xs[i], h - hs[i], xs[i] + 58, h, p);
        } else if ("stadium".equals(style)) {
            p.setShader(new RadialGradient(w * 0.76f, h * 0.14f, 220, Color.parseColor("#B3FFFFFF"), Color.TRANSPARENT, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            p.setShader(null);
            p.setColor(Color.WHITE); p.setAlpha(210);
            c.drawCircle(w * 0.76f, h * 0.14f, 9, p);
            c.drawCircle(w * 0.22f, h * 0.18f, 6, p);
        } else {
            p.setColor(cHi); p.setAlpha(190);
            c.drawCircle(w * 0.70f, h * 0.38f, 70, p);
            Path m = new Path();
            m.moveTo(0, h); m.lineTo(0, h * 0.70f); m.lineTo(w * 0.25f, h * 0.48f);
            m.lineTo(w * 0.52f, h * 0.68f); m.lineTo(w * 0.78f, h * 0.44f);
            m.lineTo(w, h * 0.65f); m.lineTo(w, h); m.close();
            p.setColor(cDark); p.setAlpha(215);
            c.drawPath(m, p);
        }

        posterCache.put(key, bmp);
        return bmp;
    }

    /* ============ APPS + DEFAULT HOME ============ */
    private void loadInstalledApps() {
        installedApps.clear();
        PackageManager pm = getPackageManager();
        String myPkg = getPackageName();
        Map<String, AppItem> map = new LinkedHashMap<>();
        String[] cats = {Intent.CATEGORY_LAUNCHER, Intent.CATEGORY_LEANBACK_LAUNCHER};
        int[][] grads = {
            {0xFFF43F5E, 0xFFBE123C}, {0xFF14B8A6, 0xFF0F766E}, {0xFFF59E0B, 0xFFB45309},
            {0xFF10B981, 0xFF047857}, {0xFF38BDF8, 0xFF2563EB}, {0xFF6366F1, 0xFF3730A3},
            {0xFFA855F7, 0xFF6D28D9}
        };
        int g = 0;
        for (String cat : cats) {
            Intent main = new Intent(Intent.ACTION_MAIN, null);
            main.addCategory(cat);
            for (ResolveInfo ri : pm.queryIntentActivities(main, 0)) {
                if (ri.activityInfo == null) continue;
                String pkg = ri.activityInfo.packageName;
                if (pkg.equals(myPkg) || map.containsKey(pkg)) continue;
                CharSequence cs = ri.loadLabel(pm);
                String name = cs != null ? cs.toString().trim() : pkg;
                int[] col = grads[g++ % grads.length];
                map.put(pkg, new AppItem(pkg, name.isEmpty() ? pkg : name, "App", ri.loadIcon(pm), col[0], col[1], false));
            }
        }
        installedApps.addAll(map.values());
        Collections.sort(installedApps, Comparator.comparing(a -> a.name.toLowerCase(Locale.ROOT)));
    }

    private List<AppItem> getDockApps() {
        List<AppItem> out = new ArrayList<>();
        for (int i = 0; i < Math.min(7, installedApps.size()); i++) out.add(installedApps.get(i));
        while (out.size() < 7) {
            out.add(new AppItem("", "App " + (out.size() + 1), "App", getDrawable(android.R.drawable.sym_def_app_icon), 0xFF475569, 0xFF1E293B, true));
        }
        out.add(new AppItem("", "Semua", "Apps", getDrawable(android.R.drawable.ic_menu_view), 0xFF475569, 0xFF1E293B, true));
        return out;
    }

    private boolean isDefaultLauncher() {
        Intent intent = new Intent(Intent.ACTION_MAIN);
        intent.addCategory(Intent.CATEGORY_HOME);
        ResolveInfo res = getPackageManager().resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY);
        return res != null && res.activityInfo != null && getPackageName().equals(res.activityInfo.packageName);
    }

    private void checkAndPromptDefaultHome() {
        if (defaultHomePromptShown || isDefaultLauncher()) return;
        defaultHomePromptShown = true;
        new AlertDialog.Builder(this)
            .setTitle("Jadikan Layar Utama Default")
            .setMessage("AdLaunch belum menjadi launcher default. Jadikan sekarang agar tombol Home langsung membuka AdLaunch?")
            .setPositiveButton("Jadikan Default", (d, w) -> requestSetDefaultHome())
            .setNegativeButton("Nanti", null)
            .show();
    }

    private void requestSetDefaultHome() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                RoleManager rm = (RoleManager) getSystemService(ROLE_SERVICE);
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                    startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), REQ_DEFAULT_HOME);
                    return;
                }
            }
        } catch (Exception ignored) {}
        try { startActivity(new Intent(Settings.ACTION_HOME_SETTINGS)); }
        catch (Exception e) {
            try { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
            catch (Exception ex) { showToast("Buka Pengaturan > Aplikasi Default > Layar Utama"); }
        }
    }

    /* ============ ACTIONS & HELPERS ============ */
    private void openApp(String pkg) {
        if (pkg == null || pkg.isEmpty()) { showAllAppsDialog(); return; }
        try {
            PackageManager pm = getPackageManager();
            Intent i = pm.getLaunchIntentForPackage(pkg);
            if (i == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) i = pm.getLeanbackLaunchIntentForPackage(pkg);
            if (i != null) { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(i); }
            else showToast("Aplikasi tidak ditemukan");
        } catch (Exception e) { showToast("Gagal membuka aplikasi"); }
    }

    private void openSmoon(String name) {
        SmoonItem item = SMOON_MENUS[0];
        for (SmoonItem m : SMOON_MENUS) if (m.label.equals(name)) { item = m; break; }
        try {
            Intent i = new Intent(Intent.ACTION_MAIN);
            i.setComponent(new ComponentName(item.pkg, item.cls));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            try {
                Intent fb = new Intent(Intent.ACTION_MAIN);
                fb.setComponent(new ComponentName("com.htc.smoonos", "com.htc.smoonos.activity.MainSettingActivity"));
                fb.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(fb);
            } catch (Exception ex) {
                try { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
                catch (Exception ignored) {}
            }
        }
    }

    private void openSearch(String query) {
        String q = query == null ? "" : query.trim();
        try {
            Intent yt = new Intent(Intent.ACTION_SEARCH);
            yt.setPackage("com.google.android.youtube.tv");
            yt.putExtra("query", q);
            yt.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(yt);
        } catch (Exception e1) {
            try {
                Intent web = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(q)));
                web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(web);
            } catch (Exception e2) { showToast("Pencarian gagal dibuka"); }
        }
    }

    private void showSearchDialog() {
        final EditText input = new EditText(this);
        input.setHint("Cari film / video...");
        new AlertDialog.Builder(this).setTitle("Pencarian").setView(input)
            .setPositiveButton("Cari", (d, w) -> openSearch(input.getText().toString()))
            .setNegativeButton("Batal", null).show();
    }

    private void showInfoDialog(FeedItem item) {
        new AlertDialog.Builder(this).setTitle(item.title)
            .setMessage(item.src + "  ·  ★ " + item.rating + "  ·  " + item.year + "\n\n" + item.desc)
            .setPositiveButton("Putar", (d, w) -> openSearch(item.title))
            .setNegativeButton("Tutup", null).show();
    }

    private void showAllAppsDialog() {
        loadInstalledApps();
        ScrollView sv = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(12), dp(12), dp(12), dp(12));
        for (final AppItem a : installedApps) {
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setFocusable(true);
            r.setPadding(dp(10), dp(8), dp(10), dp(8));
            r.setBackground(glassBg(12, "#1AFFFFFF", "#33FFFFFF"));
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(a.icon);
            r.addView(iv, new LinearLayout.LayoutParams(dp(34), dp(34)));
            r.addView(space(dp(12)));
            r.addView(mkText(a.name, 14, Color.WHITE, false));
            r.setOnClickListener(v -> openApp(a.pkg));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(6);
            list.addView(r, rlp);
        }
        sv.addView(list);
        new AlertDialog.Builder(this).setTitle("Semua Aplikasi (" + installedApps.size() + ")").setView(sv)
            .setNegativeButton("Tutup", null).show();
    }

    private void showToast(String msg) {
        toastBanner.setText(msg);
        toastBanner.setVisibility(View.VISIBLE);
        handler.removeCallbacks(hideToast);
        handler.postDelayed(hideToast, 2100);
    }
    private final Runnable hideToast = () -> toastBanner.setVisibility(View.GONE);

    private void updateClock() {
        Date d = new Date();
        if (activeClock != null) activeClock.setText(new SimpleDateFormat("HH.mm", Locale.getDefault()).format(d));
        if (activeDate != null) activeDate.setText(new SimpleDateFormat("EEEE, d MMMM", new Locale("id", "ID")).format(d));
    }

    private int dp(int v) { return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()); }
    private View space(int w) { return new View(this) {{ setLayoutParams(new LinearLayout.LayoutParams(w, w)); }}; }
    private TextView mkText(String t, float sp, int col, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(t); tv.setTextSize(sp); tv.setTextColor(col);
        if (bold) tv.setTypeface(null, Typeface.BOLD);
        return tv;
    }
    private TextView badge(String t, int bg, int fg) {
        TextView tv = mkText(t, 10.5f, fg, true);
        tv.setPadding(dp(9), dp(3), dp(9), dp(3));
        GradientDrawable g = new GradientDrawable();
        g.setColor(bg); g.setCornerRadius(dp(999));
        tv.setBackground(g);
        return tv;
    }
    private Drawable glassBg(int radiusDp, String fillHex, String strokeHex) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.parseColor(fillHex));
        g.setCornerRadius(dp(radiusDp));
        g.setStroke(dp(1), Color.parseColor(strokeHex));
        return g;
    }
    private StateListDrawable focusStrokeBg(int radiusDp, int normalFill, int normalStroke) {
        GradientDrawable f = new GradientDrawable();
        f.setColor(Color.parseColor("#2AFFFFFF"));
        f.setCornerRadius(dp(radiusDp));
        f.setStroke(dp(3), accentColor());
        GradientDrawable n = new GradientDrawable();
        n.setColor(normalFill);
        n.setCornerRadius(dp(radiusDp));
        n.setStroke(dp(1), normalStroke);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, f);
        s.addState(new int[]{}, n);
        return s;
    }
    private TextView pillBtn(String t, int bg, int fg) {
        TextView tv = mkText(t, 11.5f, fg, true);
        tv.setFocusable(true);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(14), dp(6), dp(14), dp(6));
        tv.setBackground(focusStrokeBg(999, bg, Color.TRANSPARENT));
        attachZoom(tv, 1.05f);
        return tv;
    }
    private TextView circleTool(String sym, Runnable click) {
        TextView tv = mkText(sym, 14, Color.WHITE, true);
        tv.setFocusable(true);
        tv.setGravity(Gravity.CENTER);
        tv.setBackground(focusStrokeBg(999, Color.parseColor("#B30D1222"), Color.parseColor("#38FFFFFF")));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(34), dp(34));
        lp.leftMargin = dp(6);
        tv.setLayoutParams(lp);
        attachZoom(tv, 1.08f);
        tv.setOnClickListener(v -> click.run());
        return tv;
    }
    private TextView actionBtn(String t, boolean primary, Runnable click) {
        TextView tv = mkText(t, 12.5f, primary ? Color.parseColor("#0B0E18") : Color.WHITE, true);
        tv.setFocusable(true);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(dp(18), dp(8), dp(18), dp(8));
        tv.setBackground(focusStrokeBg(999, primary ? Color.WHITE : Color.parseColor("#2AFFFFFF"), Color.parseColor("#44FFFFFF")));
        attachZoom(tv, 1.06f);
        tv.setOnClickListener(v -> click.run());
        return tv;
    }
    private View quickTile(String title, String sub, Runnable click) {
        LinearLayout q = new LinearLayout(this);
        q.setOrientation(LinearLayout.VERTICAL);
        q.setGravity(Gravity.CENTER_VERTICAL);
        q.setPadding(dp(10), dp(6), dp(10), dp(6));
        q.setFocusable(true);
        q.setBackground(focusStrokeBg(14, Color.parseColor("#B30C1326"), Color.parseColor("#387DD3FC")));
        q.addView(mkText(title, 11.5f, Color.WHITE, true));
        q.addView(mkText(sub, 9.5f, Color.parseColor("#A8FFFFFF"), false));
        attachZoom(q, 1.05f);
        q.setOnClickListener(v -> click.run());
        return q;
    }
    private void attachZoom(View v, float scale) {
        v.setOnFocusChangeListener((view, hasFocus) -> {
            float sc = hasFocus ? scale : 1f;
            view.animate().scaleX(sc).scaleY(sc).setDuration(110).start();
        });
    }

    private void applyImmersive() {
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION |
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
            View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        );
    }

    @Override protected void onResume() {
        super.onResume(); applyImmersive();
        handler.removeCallbacks(clockTick); handler.post(clockTick);
        handler.removeCallbacks(slideTick); handler.postDelayed(slideTick, 6000);
        if (!splashActive) checkAndPromptDefaultHome();
    }
    @Override protected void onPause() {
        super.onPause(); handler.removeCallbacks(clockTick); handler.removeCallbacks(slideTick);
    }
    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus); if (hasFocus) applyImmersive();
    }
    @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (splashActive && (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_BACK)) {
            finishSplash(); return true;
        }
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (curTab == 3) { curTab = curLayout; renderCurrentTab(); return true; }
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }
}
