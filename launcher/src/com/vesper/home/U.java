package com.vesper.home;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Small helpers shared by the whole launcher. Sizes are written in "design units" on a 1280x720 board. */
final class U {
    static float k = 1.5f;
    static int W = 1920, H = 1080;

    static final Handler MAIN = new Handler(Looper.getMainLooper());
    /** Separate pools so slow ADB timeouts or GIF decoding never starve API calls or posters. */
    static final ExecutorService IO = Executors.newFixedThreadPool(4);
    static final ExecutorService IMG = Executors.newFixedThreadPool(3);
    static final ExecutorService ADB = Executors.newSingleThreadExecutor();
    static final ExecutorService BLUR = Executors.newSingleThreadExecutor();

    static final Typeface THIN = Typeface.create("sans-serif-thin", Typeface.NORMAL);
    static final Typeface LIGHT = Typeface.create("sans-serif-light", Typeface.NORMAL);
    static final Typeface REG = Typeface.create("sans-serif", Typeface.NORMAL);
    static final Typeface MED = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    static final Typeface BOLD = Typeface.create("sans-serif", Typeface.BOLD);
    static final Typeface COND = Typeface.create("sans-serif-condensed", Typeface.BOLD);

    // Preference keys
    static final String P_AMBIENT_MIN = "ambient_min";
    static final String P_HERO_SECS = "hero_secs";
    static final String P_HERO_FILL = "hero_fill";
    static final String P_NAME = "name";
    static final String P_GREET = "greet";
    static final String P_APPS_FIRST = "apps_first";
    static final String P_CINEMA_DOCK = "cinema_dock";
    static final String P_BRIGHT_SVC = "bright_svc";
    static final String P_AMBIENT_ART = "ambient_art";
    static final String P_AMBIENT_CLOCK = "ambient_clock";
    static final String P_QUIET_NETFLIX = "quiet_netflix";
    static final String P_NUVIO_PKG = "nuvio_pkg";
    static final String P_SPOT_TYPE = "spot_type";
    static final String P_SPOT_MIN_RATING = "spot_min_rating";
    static final String P_CLOCK_24H = "clock_24h";
    static final String P_DOCK_ORDER = "dock_order";
    static final String P_ATMOSPHERE = "atmosphere";
    static final String P_POSTER_LABELS = "poster_labels";

    static final String NUVIO_ARC = "com.nuvio.tv.test";
    static final String NUVIO_STD = "com.nuvio.tv";
    /** The same Nuvio TV code published under another package name; it shares home rows too. */
    static final String NUVIO_APP = "com.nuvio.app";
    static final String NUVIO = NUVIO_ARC;

    private static volatile String resolvedNuvio;

    private U() {}

    static boolean isXgimi() {
        return Build.MANUFACTURER != null && Build.MANUFACTURER.toLowerCase(Locale.ROOT).contains("xgimi");
    }

    static boolean isShield() {
        return Build.MANUFACTURER != null && Build.MANUFACTURER.toLowerCase(Locale.ROOT).contains("nvidia");
    }

    static String deviceLabel() {
        if (isXgimi()) return "XGIMI";
        if (isShield()) return "NVIDIA Shield";
        return "Android TV";
    }

    /** Active Nuvio package: respects user override, else prefers Nuvio Arc if installed, else Nuvio. */
    static String nuvioPkg(Context c) {
        String pref = prefs(c).getString(P_NUVIO_PKG, "");
        if (!TextUtils.isEmpty(pref) && isValidPackageName(pref)) return pref;
        String cached = resolvedNuvio;
        if (cached != null) return cached;
        PackageManager pm = c.getPackageManager();
        String chosen = isInstalled(pm, NUVIO_ARC) ? NUVIO_ARC
                : isInstalled(pm, NUVIO_STD) ? NUVIO_STD : NUVIO_ARC;
        resolvedNuvio = chosen;
        return chosen;
    }

    static void clearNuvioCache() { resolvedNuvio = null; }

    static boolean isInstalled(PackageManager pm, String pkg) {
        try {
            pm.getPackageInfo(pkg, 0);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static boolean isNuvioPkg(String pkg) {
        return NUVIO_ARC.equals(pkg) || NUVIO_STD.equals(pkg) || NUVIO_APP.equals(pkg);
    }

    static boolean isValidNextDnsId(String id) {
        return id != null && id.matches("[a-zA-Z0-9_-]{4,16}");
    }

    /**
     * The Netflix button on the SHIELD remote. NVIDIA's system handles it (see HomeButtonService), and
     * Vesper has no use for it. Every Vesper screen swallows it: a key no screen takes is turned by
     * Android into an OK press, which would open or start whatever has focus.
     */
    static boolean isNetflixButton(KeyEvent e) {
        return e.getKeyCode() == KeyEvent.KEYCODE_BUTTON_12;
    }

    static boolean isValidPackageName(String pkg) {
        return pkg != null && pkg.matches("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+");
    }

    static void init(Activity a) {
        DisplayMetrics dm = new DisplayMetrics();
        a.getWindowManager().getDefaultDisplay().getRealMetrics(dm);
        W = Math.max(dm.widthPixels, dm.heightPixels);
        H = Math.min(dm.widthPixels, dm.heightPixels);
        k = W / 1280f;
    }

    static int s(float v) { return Math.round(v * k); }
    static float f(float v) { return v * k; }

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("home", Context.MODE_PRIVATE);
    }

    static TextView text(Context c, String s, float size, int color, Typeface tf) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, f(size));
        t.setTextColor(color);
        int w = tf == THIN || tf == LIGHT ? 300 : tf == MED ? 600 : tf == BOLD ? 800 : tf == COND ? 700 : 450;
        t.setTypeface(V.font(c, w));
        t.setIncludeFontPadding(false);
        return t;
    }

    static int alpha(int color, float a) {
        return Color.argb(Math.round(Math.max(0, Math.min(1, a)) * 255), Color.red(color), Color.green(color), Color.blue(color));
    }

    static int mix(int a, int b, float t) {
        return Color.argb(
                Math.round(Color.alpha(a) + (Color.alpha(b) - Color.alpha(a)) * t),
                Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    static GradientDrawable round(int color, float radiusUnits) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(f(radiusUnits));
        return g;
    }

    static GradientDrawable ring(int fill, int stroke, float strokeUnits, float radiusUnits) {
        GradientDrawable g = round(fill, radiusUnits);
        g.setStroke(Math.max(1, s(strokeUnits)), stroke);
        return g;
    }

    static FrameLayout.LayoutParams flp(int w, int h, int gravity) {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(w, h);
        p.gravity = gravity;
        return p;
    }

    static FrameLayout.LayoutParams flp(int w, int h, int gravity, float l, float t, float r, float b) {
        FrameLayout.LayoutParams p = flp(w, h, gravity);
        p.setMargins(s(l), s(t), s(r), s(b));
        return p;
    }

    static LinearLayout.LayoutParams llp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    static LinearLayout.LayoutParams llp(int w, int h, float l, float t, float r, float b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(s(l), s(t), s(r), s(b));
        return p;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static final int WRAP = FrameLayout.LayoutParams.WRAP_CONTENT;
    static final int MATCH = FrameLayout.LayoutParams.MATCH_PARENT;

    static void gone(View v, boolean gone) { if (v != null) v.setVisibility(gone ? View.GONE : View.VISIBLE); }

    static String greeting(int hour) {
        if (hour < 5) return "Good night";
        if (hour < 12) return "Good morning";
        if (hour < 17) return "Good afternoon";
        return "Good evening";
    }
}
