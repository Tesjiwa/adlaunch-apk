package com.adlaunch.home;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.GridView;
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

    private static final String SMOON_PKG = "com.htc.smoonos";
    private static final String SMOON_MAIN_SETTINGS = "com.htc.smoonos.settings.MainSettingActivity";

    private static class AppItem {
        String pkg;
        String name;
        Drawable icon;
        AppItem(String pkg, String name, Drawable icon) {
            this.pkg = pkg;
            this.name = name;
            this.icon = icon;
        }
    }

    private static class HeroItem {
        String tab;
        String title;
        String meta;
        String desc;
        HeroItem(String tab, String title, String meta, String desc) {
            this.tab = tab;
            this.title = title;
            this.meta = meta;
            this.desc = desc;
        }
    }

    private final Handler clockHandler = new Handler(Looper.getMainLooper());
    private TextView clockText, heroMeta, heroTitle, heroDesc;
    private LinearLayout tabContainer, cardsRow, dockContainer;
    private List<AppItem> installedApps = new ArrayList<>();
    private final String[] tabs = {"Trending", "Film", "Drama", "Olahraga"};
    private int currentTabIndex = 0;
    private HeroItem selectedHero;

    private final HeroItem[] heroItems = {
            new HeroItem("Trending", "Fargo", "Drama  •  ★ 8.6  •  2014", "Anthology crime drama dengan nuansa komedi gelap dan cerita yang kuat."),
            new HeroItem("Trending", "Person of Interest", "Action  •  ★ 8.8  •  2011", "Mantan agen dan miliarder misterius mencegah kejahatan sebelum terjadi."),
            new HeroItem("Film", "Death Note", "Anime  •  ★ 8.8  •  2006", "Pertarungan strategi antara siswa jenius dan detektif legendaris."),
            new HeroItem("Drama", "Vikings", "Drama  •  ★ 8.6  •  2013", "Kisah epik penjelajah legendaris dari daratan Nordik."),
            new HeroItem("Olahraga", "Orphan Black", "Sci-Fi  •  ★ 8.6  •  2013", "Misteri konspirasi besar terungkap dari satu pertemuan tak terduga.")
    };

    private final Runnable clockTick = new Runnable() {
        @Override
        public void run() {
            if (clockText != null) {
                clockText.setText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()));
            }
            clockHandler.postDelayed(this, 10000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        setContentView(R.layout.activity_main);
        applyImmersive();

        clockText = findViewById(R.id.clockText);
        heroMeta = findViewById(R.id.heroMeta);
        heroTitle = findViewById(R.id.heroTitle);
        heroDesc = findViewById(R.id.heroDesc);
        tabContainer = findViewById(R.id.tabContainer);
        cardsRow = findViewById(R.id.cardsRow);
        dockContainer = findViewById(R.id.dockContainer);

        selectedHero = heroItems[0];
        updateHero(selectedHero);

        buildTabs();
        buildCards();
        loadInstalledApps();
        buildDock();

        View btnSearch = findViewById(R.id.btnSearch);
        View btnSettings = findViewById(R.id.btnSettings);
        View btnPlay = findViewById(R.id.btnPlay);
        View btnInfo = findViewById(R.id.btnInfo);

        attachFocusZoom(btnSearch);
        attachFocusZoom(btnSettings);
        attachFocusZoom(btnPlay);
        attachFocusZoom(btnInfo);

        btnSearch.setOnClickListener(v -> showSearchDialog());
        btnSettings.setOnClickListener(v -> openSettings());
        btnPlay.setOnClickListener(v -> openSearch(selectedHero != null ? selectedHero.title : "trending"));
        btnInfo.setOnClickListener(v -> showInfoDialog(selectedHero));

        btnPlay.requestFocus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyImmersive();
        clockHandler.removeCallbacks(clockTick);
        clockHandler.post(clockTick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        clockHandler.removeCallbacks(clockTick);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applyImmersive();
    }

    @Override
    public void onBackPressed() {
        // Launcher utama tidak keluar saat tombol Back ditekan
    }

    private void applyImmersive() {
        View decor = getWindow().getDecorView();
        decor.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        );
    }

    private int dp(int val) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, val, getResources().getDisplayMetrics());
    }

    private void attachFocusZoom(final View v) {
        v.setOnFocusChangeListener((view, hasFocus) -> {
            float scale = hasFocus ? 1.07f : 1.0f;
            view.animate().scaleX(scale).scaleY(scale).setDuration(120).start();
            if (view instanceof TextView) {
                ((TextView) view).setTextColor(hasFocus ? Color.BLACK : Color.WHITE);
            }
        });
    }

    private void buildTabs() {
        tabContainer.removeAllViews();
        for (int i = 0; i < tabs.length; i++) {
            final int idx = i;
            TextView tv = new TextView(this);
            tv.setText(tabs[i]);
            tv.setTextSize(13f);
            tv.setTypeface(null, android.graphics.Typeface.BOLD);
            tv.setTextColor(i == currentTabIndex ? Color.parseColor("#FBBF24") : Color.WHITE);
            tv.setBackgroundResource(R.drawable.bg_focus_pill);
            tv.setSelected(i == currentTabIndex);
            tv.setFocusable(true);
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(dp(16), 0, dp(16), 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(36));
            lp.setMarginEnd(dp(8));
            tv.setLayoutParams(lp);
            attachFocusZoom(tv);
            tv.setOnClickListener(v -> {
                currentTabIndex = idx;
                for (HeroItem h : heroItems) {
                    if (h.tab.equalsIgnoreCase(tabs[idx])) {
                        selectedHero = h;
                        updateHero(h);
                        break;
                    }
                }
                buildTabs();
            });
            tabContainer.addView(tv);
        }
    }

    private void updateHero(HeroItem h) {
        if (h == null) return;
        heroMeta.setText(h.meta);
        heroTitle.setText(h.title);
        heroDesc.setText(h.desc);
    }

    private void buildCards() {
        cardsRow.removeAllViews();
        for (final HeroItem item : heroItems) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setGravity(Gravity.BOTTOM);
            card.setPadding(dp(12), dp(10), dp(12), dp(10));
            card.setBackgroundResource(R.drawable.bg_focus_card);
            card.setFocusable(true);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(190), dp(92));
            lp.setMarginEnd(dp(12));
            card.setLayoutParams(lp);

            TextView title = new TextView(this);
            title.setText(item.title);
            title.setTextColor(Color.WHITE);
            title.setTextSize(14f);
            title.setTypeface(null, android.graphics.Typeface.BOLD);
            title.setMaxLines(1);
            title.setEllipsize(TextUtils.TruncateAt.END);

            TextView sub = new TextView(this);
            sub.setText(item.meta);
            sub.setTextColor(Color.parseColor("#CBD5E1"));
            sub.setTextSize(11f);
            sub.setMaxLines(1);
            sub.setEllipsize(TextUtils.TruncateAt.END);

            card.addView(title);
            card.addView(sub);

            card.setOnFocusChangeListener((v, hasFocus) -> {
                float s = hasFocus ? 1.06f : 1.0f;
                v.animate().scaleX(s).scaleY(s).setDuration(120).start();
                if (hasFocus) {
                    selectedHero = item;
                    updateHero(item);
                }
            });
            card.setOnClickListener(v -> {
                selectedHero = item;
                updateHero(item);
                openSearch(item.title);
            });
            cardsRow.addView(card);
        }
    }

    private void loadInstalledApps() {
        installedApps.clear();
        PackageManager pm = getPackageManager();
        String myPkg = getPackageName();
        Map<String, AppItem> map = new LinkedHashMap<>();
        String[] cats = {Intent.CATEGORY_LAUNCHER, Intent.CATEGORY_LEANBACK_LAUNCHER};
        for (String cat : cats) {
            Intent main = new Intent(Intent.ACTION_MAIN, null);
            main.addCategory(cat);
            List<ResolveInfo> list = pm.queryIntentActivities(main, 0);
            for (ResolveInfo ri : list) {
                if (ri.activityInfo == null) continue;
                String pkg = ri.activityInfo.packageName;
                if (pkg.equals(myPkg) || map.containsKey(pkg)) continue;
                CharSequence labelCs = ri.loadLabel(pm);
                String name = labelCs != null ? labelCs.toString().trim() : pkg;
                Drawable icon = ri.loadIcon(pm);
                map.put(pkg, new AppItem(pkg, name.isEmpty() ? pkg : name, icon));
            }
        }
        installedApps.addAll(map.values());
        Collections.sort(installedApps, Comparator.comparing(a -> a.name.toLowerCase(Locale.ROOT)));
    }

    private void buildDock() {
        dockContainer.removeAllViews();
        int maxDock = Math.min(7, installedApps.size());
        for (int i = 0; i < maxDock; i++) {
            final AppItem app = installedApps.get(i);
            dockContainer.addView(createAppTile(app.name, app.icon, () -> openApp(app.pkg)));
        }
        dockContainer.addView(createAppTile("Semua", getDrawable(android.R.drawable.ic_menu_view), this::showAllAppsDialog));
    }

    private View createAppTile(String label, Drawable icon, Runnable onClick) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setBackgroundResource(R.drawable.bg_focus_card);
        tile.setFocusable(true);
        tile.setPadding(dp(6), dp(6), dp(6), dp(6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        lp.setMargins(dp(4), dp(8), dp(4), dp(8));
        tile.setLayoutParams(lp);

        ImageView iv = new ImageView(this);
        iv.setImageDrawable(icon);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(42), dp(42));
        iv.setLayoutParams(ilp);

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(11.5f);
        tv.setGravity(Gravity.CENTER);
        tv.setMaxLines(1);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(4);
        tv.setLayoutParams(tlp);

        tile.addView(iv);
        tile.addView(tv);

        tile.setOnFocusChangeListener((v, hasFocus) -> {
            float s = hasFocus ? 1.08f : 1.0f;
            v.animate().scaleX(s).scaleY(s).setDuration(120).start();
        });
        tile.setOnClickListener(v -> onClick.run());
        return tile;
    }

    private void openApp(String pkg) {
        PackageManager pm = getPackageManager();
        try {
            Intent intent = pm.getLaunchIntentForPackage(pkg);
            if (intent == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                intent = pm.getLeanbackLaunchIntentForPackage(pkg);
            }
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
            } else {
                Toast.makeText(this, "Aplikasi tidak ditemukan", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Toast.makeText(this, "Gagal membuka aplikasi", Toast.LENGTH_SHORT).show();
        }
    }

    private void openSettings() {
        try {
            Intent fb = new Intent(Intent.ACTION_MAIN);
            fb.setComponent(new ComponentName(SMOON_PKG, SMOON_MAIN_SETTINGS));
            fb.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(fb);
        } catch (Exception e) {
            try {
                Intent sys = new Intent(Settings.ACTION_SETTINGS);
                sys.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(sys);
            } catch (Exception ex) {
                Toast.makeText(this, "Tidak dapat membuka Pengaturan", Toast.LENGTH_SHORT).show();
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
                Intent web = new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(q)));
                web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(web);
            } catch (Exception e2) {
                Toast.makeText(this, "Pencarian gagal dibuka", Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void showSearchDialog() {
        final EditText input = new EditText(this);
        input.setHint("Cari film / video...");
        new AlertDialog.Builder(this)
                .setTitle("Pencarian")
                .setView(input)
                .setPositiveButton("Cari", (d, w) -> openSearch(input.getText().toString()))
                .setNegativeButton("Batal", null)
                .show();
    }

    private void showInfoDialog(HeroItem h) {
        if (h == null) return;
        new AlertDialog.Builder(this)
                .setTitle(h.title)
                .setMessage(h.meta + "\n\n" + h.desc)
                .setPositiveButton("Putar", (d, w) -> openSearch(h.title))
                .setNegativeButton("Tutup", null)
                .show();
    }

    private void showAllAppsDialog() {
        loadInstalledApps();
        ScrollView sv = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(12), dp(12), dp(12), dp(12));
        for (final AppItem app : installedApps) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(8), dp(10), dp(8));
            row.setBackgroundResource(R.drawable.bg_focus_card);
            row.setFocusable(true);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(6);
            row.setLayoutParams(rlp);

            ImageView iv = new ImageView(this);
            iv.setImageDrawable(app.icon);
            iv.setLayoutParams(new LinearLayout.LayoutParams(dp(36), dp(36)));

            TextView tv = new TextView(this);
            tv.setText(app.name);
            tv.setTextColor(Color.WHITE);
            tv.setTextSize(14f);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            tlp.leftMargin = dp(12);
            tv.setLayoutParams(tlp);

            row.addView(iv);
            row.addView(tv);
            row.setOnClickListener(v -> openApp(app.pkg));
            list.addView(row);
        }
        sv.addView(list);
        new AlertDialog.Builder(this)
                .setTitle("Semua Aplikasi (" + installedApps.size() + ")")
                .setView(sv)
                .setNegativeButton("Tutup", null)
                .show();
    }
}
