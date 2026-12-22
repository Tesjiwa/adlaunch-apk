package com.adlaunch.home;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.URL;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    static class Item { String title = "", desc = "", img = "", app = "", intent = "", pkg = ""; }

    private static boolean coldStart = true;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newFixedThreadPool(3);
    private final List<Item> appItems = new ArrayList<>(), webItems = new ArrayList<>(), shown = new ArrayList<>();
    private float u;
    private int current = 0;
    private ImageView backdrop;
    private TextView badge, title, desc;
    private LinearLayout cards, apps;
    private View play;

    private final Runnable rotate = new Runnable() {
        @Override public void run() {
            if (!shown.isEmpty()) {
                if (current + 1 >= shown.size()) refill();
                else select(current + 1);
            }
            ui.postDelayed(this, 6000);
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        // Semua ukuran dihitung dari layar asli, dengan acuan 960x540
        Point p = new Point();
        getWindowManager().getDefaultDisplay().getRealSize(p);
        u = Math.min(p.x / 960f, p.y / 540f);
        buildUi();
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission("android.permission.READ_TV_LISTINGS")
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.READ_TV_LISTINGS"}, 1);
        }
        loadWeb();
    }

    private int d(int n) { return Math.round(n * u); }

    private TextView text(String s, int size, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(Color.WHITE);
        t.setTextSize(0, d(size));
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private GradientDrawable box(int color, boolean focused) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(d(12));
        if (focused) g.setStroke(d(4), 0xFFFFD21F);
        return g;
    }

    private void focusable(View v, final int color) {
        v.setFocusable(true);
        v.setClickable(true);
        v.setBackground(box(color, false));
        v.setPadding(d(5), d(5), d(5), d(5));
        v.setOnFocusChangeListener((x, f) -> x.setBackground(box(color, f)));
    }

    private TextView button(String label, View.OnClickListener l) {
        TextView t = text(label, 15, true);
        focusable(t, 0x55FFFFFF);
        t.setPadding(d(18), d(8), d(18), d(8));
        t.setOnClickListener(l);
        return t;
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF04050A);
        backdrop = new ImageView(this);
        backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(backdrop, -1, -1);
        View shade = new View(this);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xF204050A, 0xAA04050A, 0x6604050A}));
        root.addView(shade, -1, -1);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(d(30), d(18), d(30), d(14));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(text("AdLaunch", 20, true), new LinearLayout.LayoutParams(0, -2, 1));
        TextClock clock = new TextClock(this);
        clock.setFormat24Hour("HH:mm");
        clock.setFormat12Hour("HH:mm");
        clock.setTextColor(Color.WHITE);
        clock.setTextSize(0, d(22));
        clock.setPadding(0, 0, d(16), 0);
        top.addView(clock);
        top.addView(button("Pengaturan", v -> start(new Intent(Settings.ACTION_SETTINGS))));
        page.addView(top, -1, -2);

        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.BOTTOM);
        badge = text("", 13, true);
        badge.setTextColor(0xFFFFD21F);
        title = text("Memuat...", 34, true);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        desc = text("", 14, false);
        desc.setMaxLines(2);
        desc.setEllipsize(TextUtils.TruncateAt.END);
        play = button("\u25B6  Putar", v -> { if (!shown.isEmpty()) open(shown.get(current)); });
        hero.addView(badge);
        hero.addView(title);
        hero.addView(desc, d(560), -2);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(0, d(8), 0, d(10));
        hero.addView(play, lp);
        page.addView(hero, new LinearLayout.LayoutParams(-1, 0, 1));

        cards = new LinearLayout(this);
        page.addView(cards, -1, d(140));

        apps = new LinearLayout(this);
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.addView(apps);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, d(96));
        sp.topMargin = d(10);
        page.addView(scroll, sp);
        root.addView(page, -1, -1);
        setContentView(root);
        play.requestFocus();

        if (coldStart) {
            coldStart = false;
            final TextView splash = text("AdLaunch", 52, true);
            splash.setGravity(Gravity.CENTER);
            splash.setBackgroundColor(0xFF04050A);
            splash.setFocusable(true);
            root.addView(splash, -1, -1);
            splash.requestFocus();
            ui.postDelayed(() -> { root.removeView(splash); play.requestFocus(); }, 2500);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        loadApps();
        loadPrograms();
        ui.removeCallbacks(rotate);
        ui.postDelayed(rotate, 6000);
    }

    @Override protected void onPause() {
        ui.removeCallbacks(rotate);
        super.onPause();
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        loadPrograms();
    }

    @Override public void onBackPressed() { }

    private void loadApps() {
        PackageManager pm = getPackageManager();
        Map<String, ResolveInfo> found = new LinkedHashMap<>();
        for (String cat : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            Intent q = new Intent(Intent.ACTION_MAIN).addCategory(cat);
            for (ResolveInfo r : pm.queryIntentActivities(q, 0)) {
                String pkg = r.activityInfo.packageName;
                if (!pkg.equals(getPackageName()) && !found.containsKey(pkg)) found.put(pkg, r);
            }
        }
        if (apps.getChildCount() == found.size()) return;
        apps.removeAllViews();
        for (ResolveInfo r : found.values()) {
            LinearLayout tile = new LinearLayout(this);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER);
            focusable(tile, 0x22FFFFFF);
            ImageView icon = new ImageView(this);
            icon.setImageDrawable(r.loadIcon(pm));
            tile.addView(icon, d(52), d(52));
            TextView name = text(r.loadLabel(pm).toString(), 12, false);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            name.setGravity(Gravity.CENTER);
            tile.addView(name, -1, -2);
            final Intent launch = new Intent(Intent.ACTION_MAIN)
                    .setClassName(r.activityInfo.packageName, r.activityInfo.name);
            tile.setOnClickListener(v -> start(launch));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(d(100), d(92));
            lp.rightMargin = d(10);
            apps.addView(tile, lp);
        }
    }

    private static String col(Cursor c, String name) {
        int i = c.getColumnIndex(name);
        String v = i < 0 ? null : c.getString(i);
        return v == null ? "" : v;
    }

    // Rekomendasi & daftar tonton yang dibagikan aplikasi terpasang
    private void loadPrograms() {
        io.execute(() -> {
            final List<Item> out = new ArrayList<>();
            for (String table : new String[]{"watch_next_program", "preview_program"}) {
                try (Cursor c = getContentResolver().query(
                        Uri.parse("content://android.media.tv/" + table), null, null, null, null)) {
                    while (c != null && c.moveToNext() && out.size() < 60) {
                        Item it = new Item();
                        it.title = col(c, "title");
                        it.desc = col(c, "short_description");
                        it.img = col(c, "poster_art_uri");
                        it.intent = col(c, "intent_uri");
                        it.pkg = col(c, "package_name");
                        it.app = it.pkg;
                        try {
                            it.app = getPackageManager().getApplicationLabel(
                                    getPackageManager().getApplicationInfo(it.pkg, 0)).toString();
                        } catch (Exception ignored) { }
                        if (!it.title.isEmpty() && !it.img.isEmpty()) out.add(it);
                    }
                } catch (Exception ignored) { }
            }
            ui.post(() -> {
                boolean changed = out.size() != appItems.size();
                appItems.clear();
                appItems.addAll(out);
                if (changed) refill();
            });
        });
    }

    private void loadWeb() {
        io.execute(() -> {
            try (InputStream in = new URL("https://api.tvmaze.com/shows?page=0").openStream()) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                for (int n; (n = in.read(buf)) > 0; ) bytes.write(buf, 0, n);
                JSONArray a = new JSONArray(bytes.toString("UTF-8"));
                final List<Item> out = new ArrayList<>();
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.getJSONObject(i);
                    JSONObject image = o.optJSONObject("image");
                    JSONObject rating = o.optJSONObject("rating");
                    if (image == null || rating == null || rating.optDouble("average", 0) < 7.5) continue;
                    Item it = new Item();
                    it.title = o.optString("name");
                    it.desc = o.optString("summary").replaceAll("<[^>]*>", "");
                    it.img = image.optString("original");
                    it.app = "Katalog online";
                    out.add(it);
                }
                ui.post(() -> {
                    webItems.addAll(out);
                    if (appItems.isEmpty()) refill();
                });
            } catch (Exception e) {
                ui.post(() -> { if (shown.isEmpty()) title.setText("AdLaunch"); });
            }
        });
    }

    private void refill() {
        List<Item> pool = new ArrayList<>(appItems.isEmpty() ? webItems : appItems);
        if (pool.isEmpty()) return;
        Collections.shuffle(pool);
        int focused = cards.indexOfChild(cards.getFocusedChild());
        shown.clear();
        shown.addAll(pool.subList(0, Math.min(5, pool.size())));
        cards.removeAllViews();
        for (int i = 0; i < shown.size(); i++) {
            final int index = i;
            FrameLayout card = new FrameLayout(this);
            focusable(card, 0x33FFFFFF);
            ImageView img = new ImageView(this);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            card.addView(img, -1, -1);
            TextView name = text(shown.get(i).title, 13, true);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            name.setBackgroundColor(0xAA000000);
            name.setPadding(d(6), d(3), d(6), d(3));
            card.addView(name, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
            image(img, shown.get(i).img);
            card.setOnFocusChangeListener((v, f) -> {
                v.setBackground(box(0x33FFFFFF, f));
                if (f) select(index);
            });
            card.setOnClickListener(v -> open(shown.get(index)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
            lp.rightMargin = d(10);
            cards.addView(card, lp);
        }
        select(0);
        if (focused >= 0 && focused < cards.getChildCount()) cards.getChildAt(focused).requestFocus();
    }

    private void select(int i) {
        if (i >= shown.size()) return;
        current = i;
        Item it = shown.get(i);
        badge.setText(it.app);
        title.setText(it.title);
        desc.setText(it.desc);
        image(backdrop, it.img);
    }

    private InputStream stream(String src) throws IOException {
        if (src.startsWith("http")) return new URL(src).openStream();
        return getContentResolver().openInputStream(Uri.parse(src));
    }

    private void image(final ImageView view, final String src) {
        view.setTag(src);
        view.setImageDrawable(null);
        io.execute(() -> {
            try {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                try (InputStream in = stream(src)) { BitmapFactory.decodeStream(in, null, o); }
                o.inSampleSize = Math.max(1, o.outWidth / 640);
                o.inJustDecodeBounds = false;
                o.inPreferredConfig = Bitmap.Config.RGB_565;
                try (InputStream in = stream(src)) {
                    final Bitmap bmp = BitmapFactory.decodeStream(in, null, o);
                    ui.post(() -> { if (src.equals(view.getTag())) view.setImageBitmap(bmp); });
                }
            } catch (Exception ignored) { }
        });
    }

    private void open(Item it) {
        if (it.pkg.isEmpty()) {
            start(new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(it.title + " trailer"))));
            return;
        }
        try {
            Intent i = Intent.parseUri(it.intent, Intent.URI_INTENT_SCHEME);
            i.setSelector(null);
            i.setComponent(null);
            i.setPackage(it.pkg);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            Intent app = getPackageManager().getLaunchIntentForPackage(it.pkg);
            if (app == null) app = getPackageManager().getLeanbackLaunchIntentForPackage(it.pkg);
            start(app);
        }
    }

    private void start(Intent i) {
        try {
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            Toast.makeText(this, "Tidak bisa dibuka", Toast.LENGTH_SHORT).show();
        }
    }
}
