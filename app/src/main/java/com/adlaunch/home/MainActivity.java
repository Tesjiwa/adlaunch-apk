package com.adlaunch.home;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Base64;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class MainActivity extends Activity {

    private static final int REQ_PICK_WALLPAPER = 401;
    private static final String WALLPAPER_FILE = "wallpaper.jpg";
    private static final String SMOON_PKG = "com.htc.smoonos";
    private static final String SMOON_MAIN_SETTINGS = "com.htc.smoonos.activity.MainSettingActivity";

    private static boolean coldStartPending = true;

    private WebView webView;
    private final Map<String, String> iconCache = new HashMap<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(
                WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN
        );
        getWindow().getDecorView().setBackgroundColor(Color.parseColor("#04050a"));

        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#04050a"));
        webView.setFocusable(true);
        webView.setFocusableInTouchMode(true);
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        webView.setVerticalScrollBarEnabled(false);
        webView.setHorizontalScrollBarEnabled(false);
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null);

        if ((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            WebView.setWebContentsDebuggingEnabled(true);
        }

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        s.setTextZoom(100);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        }

        webView.addJavascriptInterface(new AndroidBridge(), "AndroidBridge");
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (uri != null && "file".equals(uri.getScheme())) {
                    return false;
                }
                openExternalUrl(uri);
                return true;
            }

            @Override
            @SuppressWarnings("deprecation")
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                if (url != null && url.startsWith("file://")) {
                    return false;
                }
                openExternalUrl(url == null ? null : Uri.parse(url));
                return true;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                hideSystemBars();
                webView.requestFocus();
            }
        });

        setContentView(webView);
        if (Build.VERSION.SDK_INT >= 23
                && checkSelfPermission("android.permission.READ_TV_LISTINGS") != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.READ_TV_LISTINGS"}, 402);
        }
        hideSystemBars();
        webView.loadUrl("file:///android_asset/index.html");
    }

    private void openExternalUrl(Uri uri) {
        if (uri == null) return;
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, uri);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            showShortToast("Tidak ada aplikasi untuk membuka tautan");
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        hideSystemBars();
        if (webView != null) {
            webView.onResume();
            webView.requestFocus();
            evalJs("if(window.onLauncherResume) window.onLauncherResume();");
        }
    }

    @Override
    protected void onPause() {
        if (webView != null) {
            webView.onPause();
        }
        super.onPause();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        hideSystemBars();
        if (webView != null) {
            webView.requestFocus();
            evalJs("if(window.onHomePressed) window.onHomePressed();");
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            hideSystemBars();
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (webView != null) {
            evalJs("if(window.handleAndroidBack) window.handleAndroidBack();");
        }
    }

    private void evalJs(final String script) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (webView != null) {
                    webView.evaluateJavascript(script, null);
                }
            }
        });
    }

    private void showShortToast(final String msg) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show();
            }
        });
    }

    @SuppressWarnings("deprecation")
    private void hideSystemBars() {
        View decor = getWindow().getDecorView();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                c.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                );
            }
        } else {
            decor.setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            );
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_WALLPAPER && resultCode == RESULT_OK && data != null && data.getData() != null) {
            final Uri uri = data.getData();
            new Thread(new Runnable() {
                @Override
                public void run() {
                    boolean ok = saveWallpaperFromUri(uri);
                    evalJs(ok
                            ? "if(window.onWallpaperUpdated) window.onWallpaperUpdated(true);"
                            : "if(window.onWallpaperUpdated) window.onWallpaperUpdated(false);");
                }
            }).start();
        }
    }

    private boolean saveWallpaperFromUri(Uri uri) {
        InputStream in = null;
        FileOutputStream out = null;
        try {
            in = getContentResolver().openInputStream(uri);
            if (in == null) return false;
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeStream(in, null, bounds);
            in.close();

            int sample = 1;
            int maxDim = Math.max(bounds.outWidth, bounds.outHeight);
            while (maxDim / sample > 1280) {
                sample *= 2;
            }

            in = getContentResolver().openInputStream(uri);
            if (in == null) return false;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            Bitmap raw = BitmapFactory.decodeStream(in, null, opts);
            in.close();
            if (raw == null) return false;

            Bitmap scaled = raw;
            if (raw.getWidth() > 1280 || raw.getHeight() > 720) {
                float ratio = Math.min(1280f / raw.getWidth(), 720f / raw.getHeight());
                int nw = Math.max(1, Math.round(raw.getWidth() * ratio));
                int nh = Math.max(1, Math.round(raw.getHeight() * ratio));
                scaled = Bitmap.createScaledBitmap(raw, nw, nh, true);
                if (scaled != raw) raw.recycle();
            }

            File target = new File(getFilesDir(), WALLPAPER_FILE);
            out = new FileOutputStream(target);
            scaled.compress(Bitmap.CompressFormat.JPEG, 82, out);
            out.flush();
            scaled.recycle();
            return true;
        } catch (Exception e) {
            return false;
        } finally {
            try { if (in != null) in.close(); } catch (Exception ignored) {}
            try { if (out != null) out.close(); } catch (Exception ignored) {}
        }
    }

    private String readSavedWallpaperDataUri() {
        File f = new File(getFilesDir(), WALLPAPER_FILE);
        if (!f.exists() || f.length() == 0) return "";
        FileInputStream fis = null;
        try {
            fis = new FileInputStream(f);
            byte[] buf = new byte[(int) f.length()];
            int off = 0;
            int n;
            while (off < buf.length && (n = fis.read(buf, off, buf.length - off)) != -1) {
                off += n;
            }
            return "data:image/jpeg;base64," + Base64.encodeToString(buf, 0, off, Base64.NO_WRAP);
        } catch (Exception e) {
            return "";
        } finally {
            try { if (fis != null) fis.close(); } catch (Exception ignored) {}
        }
    }

    private String drawableToBase64(Drawable drawable) {
        if (drawable == null) return "";
        try {
            Bitmap bmp;
            boolean created = false;
            if (drawable instanceof BitmapDrawable && ((BitmapDrawable) drawable).getBitmap() != null) {
                Bitmap src = ((BitmapDrawable) drawable).getBitmap();
                bmp = Bitmap.createScaledBitmap(src, 64, 64, true);
                created = (bmp != src);
            } else {
                bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(bmp);
                drawable.setBounds(0, 0, canvas.getWidth(), canvas.getHeight());
                drawable.draw(canvas);
                created = true;
            }
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            bmp.compress(Bitmap.CompressFormat.PNG, 90, baos);
            if (created) bmp.recycle();
            byte[] bytes = baos.toByteArray();
            return "data:image/png;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP);
        } catch (Exception e) {
            return "";
        }
    }

    @SuppressWarnings("deprecation")
    private boolean isConnected() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            NetworkInfo info = cm.getActiveNetworkInfo();
            return info != null && info.isConnected();
        } catch (Exception e) {
            return false;
        }
    }

    public class AndroidBridge {
        @JavascriptInterface
        public boolean isDefaultHome() {
            try {
                Intent i = new Intent(Intent.ACTION_MAIN);
                i.addCategory(Intent.CATEGORY_HOME);
                ResolveInfo ri = getPackageManager().resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
                return ri != null && ri.activityInfo != null && getPackageName().equals(ri.activityInfo.packageName);
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface
        public void requestDefaultHome() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        if (Build.VERSION.SDK_INT >= 29) {
                            android.app.role.RoleManager rm = (android.app.role.RoleManager) getSystemService(Context.ROLE_SERVICE);
                            if (rm != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME) && !rm.isRoleHeld(android.app.role.RoleManager.ROLE_HOME)) {
                                startActivityForResult(rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME), 405);
                                return;
                            }
                        }
                        Intent i = new Intent(Settings.ACTION_HOME_SETTINGS);
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(i);
                    } catch (Exception e) {
                        try {
                            Intent fb = new Intent(Intent.ACTION_MAIN);
                            fb.addCategory(Intent.CATEGORY_HOME);
                            fb.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            startActivity(fb);
                        } catch (Exception ignored) {
                            showShortToast("Buka Pengaturan -> Aplikasi Default -> Layar Utama");
                        }
                    }
                }
            });
        }


        @JavascriptInterface
        public String getAppPrograms() {
            org.json.JSONArray out = new org.json.JSONArray();
            String[] tables = {"watch_next_program", "preview_program"};
            for (String table : tables) {
                android.database.Cursor c = null;
                try {
                    c = getContentResolver().query(Uri.parse("content://android.media.tv/" + table), null, null, null, null);
                    int count = 0;
                    while (c != null && c.moveToNext() && count < 60) {
                        String title = column(c, "title");
                        String poster = column(c, "poster_art_uri");
                        if (title.length() == 0 || poster.length() == 0) continue;
                        String pkg = column(c, "package_name");
                        String label = pkg;
                        try {
                            label = getPackageManager().getApplicationLabel(
                                    getPackageManager().getApplicationInfo(pkg, 0)).toString();
                        } catch (Exception ignored) { }
                        org.json.JSONObject o = new org.json.JSONObject();
                        o.put("title", title);
                        o.put("desc", column(c, "short_description"));
                        o.put("img", poster);
                        o.put("intent", column(c, "intent_uri"));
                        o.put("pkg", pkg);
                        o.put("app", label);
                        out.put(o);
                        count++;
                    }
                } catch (Exception ignored) {
                } finally {
                    if (c != null) c.close();
                }
            }
            return out.toString();
        }

        private String column(android.database.Cursor c, String name) {
            int i = c.getColumnIndex(name);
            String v = i < 0 ? null : c.getString(i);
            return v == null ? "" : v;
        }

        @JavascriptInterface
        public void openProgram(String uri, String pkg) {
            try {
                Intent i = Intent.parseUri(uri, Intent.URI_INTENT_SCHEME);
                i.setSelector(null);
                i.setComponent(null);
                i.setPackage(pkg);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } catch (Exception e) {
                Intent app = getPackageManager().getLeanbackLaunchIntentForPackage(pkg);
                if (app == null) app = getPackageManager().getLaunchIntentForPackage(pkg);
                if (app != null) startActivity(app);
                else showShortToast("Tidak bisa membuka konten ini");
            }
        }

        @JavascriptInterface
        public boolean shouldShowSplash() {
            boolean show = coldStartPending;
            coldStartPending = false;
            return show;
        }

        @JavascriptInterface
        public boolean openComponent(String pkg, String cls) {
            if (pkg == null || cls == null) return false;
            try {
                Intent i = new Intent(Intent.ACTION_MAIN);
                i.setComponent(new ComponentName(pkg, cls));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                return true;
            } catch (Exception primaryErr) {
                try {
                    Intent fb = new Intent(Intent.ACTION_MAIN);
                    fb.setComponent(new ComponentName(SMOON_PKG, SMOON_MAIN_SETTINGS));
                    fb.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(fb);
                    showShortToast("Menu terkunci, dialihkan ke Pengaturan SmoonOS");
                    return true;
                } catch (Exception secondErr) {
                    try {
                        Intent sys = new Intent(Settings.ACTION_SETTINGS);
                        sys.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(sys);
                        return true;
                    } catch (Exception thirdErr) {
                        showShortToast("Tidak dapat membuka menu");
                        return false;
                    }
                }
            }
        }

        @JavascriptInterface
        public boolean openApp(String pkg) {
            if (pkg == null || pkg.isEmpty()) return false;
            PackageManager pm = getPackageManager();
            try {
                Intent intent = pm.getLaunchIntentForPackage(pkg);
                if (intent == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    intent = pm.getLeanbackLaunchIntentForPackage(pkg);
                }
                if (intent != null) {
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(intent);
                    return true;
                }
                showShortToast("Aplikasi tidak ditemukan: " + pkg);
                return false;
            } catch (Exception e) {
                showShortToast("Gagal membuka aplikasi");
                return false;
            }
        }

        @JavascriptInterface
        public boolean openSearch(String query) {
            String q = query == null ? "" : query.trim();
            try {
                Intent yt = new Intent(Intent.ACTION_SEARCH);
                yt.setPackage("com.google.android.youtube.tv");
                yt.putExtra("query", q);
                yt.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(yt);
                return true;
            } catch (Exception e1) {
                try {
                    Intent web = new Intent(Intent.ACTION_VIEW,
                            Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(q)));
                    web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(web);
                    return true;
                } catch (Exception e2) {
                    showShortToast("Pencarian gagal dibuka");
                    return false;
                }
            }
        }

        @JavascriptInterface
        public String getInstalledApps() {
            PackageManager pm = getPackageManager();
            String myPkg = getPackageName();
            Map<String, String> found = new LinkedHashMap<>();

            String[] categories = {
                    Intent.CATEGORY_LAUNCHER,
                    Intent.CATEGORY_LEANBACK_LAUNCHER
            };

            for (String cat : categories) {
                Intent main = new Intent(Intent.ACTION_MAIN, null);
                main.addCategory(cat);
                List<ResolveInfo> list = pm.queryIntentActivities(main, 0);
                for (ResolveInfo ri : list) {
                    if (ri.activityInfo == null) continue;
                    String pkg = ri.activityInfo.packageName;
                    if (pkg.equals(myPkg) || found.containsKey(pkg)) continue;
                    CharSequence cs = ri.loadLabel(pm);
                    String label = cs != null ? cs.toString().trim() : pkg;
                    found.put(pkg, label.isEmpty() ? pkg : label);
                }
            }

            List<Map.Entry<String, String>> entries = new ArrayList<>(found.entrySet());
            Collections.sort(entries, new Comparator<Map.Entry<String, String>>() {
                @Override
                public int compare(Map.Entry<String, String> a, Map.Entry<String, String> b) {
                    return a.getValue().compareToIgnoreCase(b.getValue());
                }
            });

            JSONArray arr = new JSONArray();
            for (Map.Entry<String, String> e : entries) {
                try {
                    JSONObject o = new JSONObject();
                    o.put("pkg", e.getKey());
                    o.put("name", e.getValue());
                    o.put("icon", getAppIcon(e.getKey()));
                    arr.put(o);
                } catch (Exception ignored) {}
            }
            return arr.toString();
        }

        @JavascriptInterface
        public String getAppIcon(String pkg) {
            if (pkg == null || pkg.isEmpty()) return "";
            synchronized (iconCache) {
                if (iconCache.containsKey(pkg)) {
                    return iconCache.get(pkg);
                }
            }
            try {
                Drawable d = getPackageManager().getApplicationIcon(pkg);
                String data = drawableToBase64(d);
                synchronized (iconCache) {
                    iconCache.put(pkg, data);
                }
                return data;
            } catch (Exception e) {
                return "";
            }
        }

        @JavascriptInterface
        public String getDeviceInfo() {
            try {
                JSONObject o = new JSONObject();
                o.put("model", Build.MODEL);
                o.put("brand", Build.BRAND);
                o.put("android", Build.VERSION.RELEASE);
                o.put("connected", isConnected());
                return o.toString();
            } catch (Exception e) {
                return "{}";
            }
        }

        @JavascriptInterface
        public void pickWallpaper() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                        intent.addCategory(Intent.CATEGORY_OPENABLE);
                        intent.setType("image/*");
                        startActivityForResult(intent, REQ_PICK_WALLPAPER);
                    } catch (Exception e) {
                        try {
                            Intent fb = new Intent(Intent.ACTION_GET_CONTENT);
                            fb.setType("image/*");
                            startActivityForResult(Intent.createChooser(fb, "Pilih Wallpaper"), REQ_PICK_WALLPAPER);
                        } catch (Exception e2) {
                            showShortToast("File manager gambar tidak tersedia");
                        }
                    }
                }
            });
        }

        @JavascriptInterface
        public String getSavedWallpaper() {
            return readSavedWallpaperDataUri();
        }

        @JavascriptInterface
        public boolean clearSavedWallpaper() {
            File f = new File(getFilesDir(), WALLPAPER_FILE);
            return !f.exists() || f.delete();
        }

        @JavascriptInterface
        public void openAndroidSettings() {
            try {
                Intent i = new Intent(Settings.ACTION_SETTINGS);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } catch (Exception e) {
                showShortToast("Gagal membuka pengaturan Android");
            }
        }
    }
}
