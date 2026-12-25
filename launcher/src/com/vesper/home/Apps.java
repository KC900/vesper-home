package com.vesper.home;

import android.app.ActivityOptions;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Installed apps, sorted into Watch / Play / Listen / Tools automatically. */
final class Apps {
    static final String WATCH = "watch", PLAY = "play", LISTEN = "listen", TOOLS = "tools", OTHER = "other";

    static final class App {
        String pkg;
        ComponentName component;
        /** The activity's class name ({@link #component}'s), and where the installed app lives: it changes with each update. */
        String cls, stamp;
        String label;
        Drawable banner;
        Drawable icon;
        String category;
        int color = 0xFF2A2F3A;

        /** A tile in its own colour, under the icon of an app without a wide picture: in All apps and the dock's wide shapes. */
        GradientDrawable tint() {
            return new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[] {U.alpha(U.mix(color, 0xFFFFFFFF, 0.14f), 0.72f), U.alpha(U.mix(color, 0xFF000000, 0.55f), 0.78f)});
        }
    }

    private static final Map<String, String> KNOWN = new HashMap<>();
    static final Set<String> HIDDEN = new HashSet<>(); // never listed (Vesper itself, system helpers)
    /** Default order before the launcher has learned what you use. */
    static final String[] SEED = {
            "com.nuvio.tv.test", "com.nuvio.tv", "com.nuvio.tv.ke", "com.nuvio.enhanced", "com.netflix.ninja", "com.amazon.amazonvideo.livingroom",
            "com.disney.disneyplus", "com.apple.atve.androidtv.appletv", "com.google.android.youtube.tv",
            "com.stremio.one", "com.spotify.tv.android", "com.plexapp.android", "org.jellyfin.androidtv",
            "in.startv.hotstar", "com.crunchyroll.crunchyroid", "com.apple.android.music", "com.aspiro.tidal",
            "com.fancode.tv", "com.google.android.youtube.tvmusic", "com.nvidia.geforcenow",
            "com.redphx.betterxc", "net.gtvbox.videoplayer", "com.google.android.videos"};

    static {
        String[] watch = {"com.nuvio.tv.test", "com.nuvio.tv", "com.nuvio.tv.ke", "com.nuvio.enhanced",
                "com.google.android.youtube.tv", "com.amazon.amazonvideo.livingroom",
                "in.startv.hotstar", "com.crunchyroll.crunchyroid", "com.fancode.tv", "com.stremio.one",
                "com.google.android.videos", "com.ted.android.tv", "net.gtvbox.videoplayer", "com.netflix.ninja",
                "com.graymatrix.did", "com.sonyliv", "com.jio.jioplay.tv", "com.disney.disneyplus",
                "com.plexapp.android", "org.xbmc.kodi", "org.videolan.vlc", "com.mxtech.videoplayer.ad",
                "com.liskovsoft.smarttubetv.beta", "com.teamsmart.videomanager.tv", "org.jellyfin.androidtv",
                "com.apple.atve.androidtv.appletv", "com.xgimi.gimiplayer", "com.zee5.tv", "com.sonyliv.tv",
                "org.smarttube.stable", "org.smarttube.beta", // SmartTube's current package names
                "be.vrt.vrtnu", "be.vmma.vtm.zenderapp", "be.goplay.app"}; // VRT MAX, VTM GO, GoPlay (Belgium)
        String[] play = {"com.nvidia.geforcenow", "com.redphx.betterxc", "com.google.android.play.games",
                "com.microsoft.xcloud", "com.valvesoftware.steamlink", "com.retroarch", "com.moonlight_stream.moonlight"};
        String[] listen = {"com.google.android.youtube.tvmusic", "com.soundcloud.android", "com.xgimi.doubanfm",
                "com.spotify.tv.android", "com.jio.media.jiobeats", "com.gaana", "com.amazon.music.tv",
                "com.apple.android.music", "com.audible.application"};
        String[] tools = {"com.esaba.downloader", "net.gtvbox.installer", "com.xgimi.filemanager",
                "com.android.vending", "com.android.tv.settings", "com.termux", "com.xgimi.atmosphere",
                "com.xgimi.upgrade", "com.google.android.tvlauncher", "com.cxinventor.file.explorer",
                "com.estrongs.android.pop", "com.xgimi.uiconfiguration", "com.analiti.fastest.android",
                "com.android.documentsui", "com.nvidia.ota", "com.nuvio.app",
                "com.nvidia.inputviewer"}; // 1.7.0: "inpu-tv-iewer" read as a TV app
        for (String s : watch) KNOWN.put(s, WATCH);
        for (String s : play) KNOWN.put(s, PLAY);
        for (String s : listen) KNOWN.put(s, LISTEN);
        for (String s : tools) KNOWN.put(s, TOOLS);
        Collections.addAll(HIDDEN, "com.vesper.home", "com.android.camera2", "com.xgimi.bugreportsender",
                "com.mediatek.wwtv.webview", "com.thorium.webview", "com.android.tv.settings.system",
                "com.xgimi.uiconfiguration");
    }

    private Apps() {}

    /**
     * Android's record of app changes ({@code PackageManager.getChangedPackages}): {@code since(n)} is its count of
     * changes (added, removed, updated) since the box started when anything changed after count {@code n}, else null.
     */
    interface ChangeLog {
        Integer since(int n) throws Exception;
    }

    /** This box's change record: the one place Android is asked (everything else goes through {@link ChangeLog}). */
    static ChangeLog changeLog(Context c) {
        final PackageManager pm = c.getPackageManager();
        return n -> {
            android.content.pm.ChangedPackages ch = pm.getChangedPackages(n);
            return ch == null ? null : ch.getSequenceNumber();
        };
    }

    /**
     * Android's count of app changes since the box started, -1 when it can't be read. Home notes it when it reads its
     * apps; {@link #changedSince} then tells whether anything changed while it was away (1.6.1: an app installed from
     * another app, Nuvio from the Play Store say, never reached the dock). Nothing since the start is 0.
     */
    static int changeCount(Context c) {
        return changeCount(changeLog(c));
    }

    static int changeCount(ChangeLog log) {
        try {
            Integer n = log.since(0);
            if (n == null) return 0; // nothing changed since the box started
            return n >= 0 ? n : -1;
        } catch (Throwable t) {
            return -1;
        }
    }

    /** Whether an app was added, removed or updated since the count {@code seen}: true when it can't be told (look again). */
    static boolean changedSince(Context c, int seen) {
        return changedSince(seen, changeLog(c));
    }

    static boolean changedSince(int seen, ChangeLog log) {
        if (seen < 0) return true;
        try {
            return log.since(seen) != null;
        } catch (Throwable t) {
            return true;
        }
    }

    /**
     * Whether the saved dock order names an installed app that isn't in {@code known} (Home's list): pinned from All
     * apps right after an install Home hasn't heard of, on a box whose change record never says so (Codex's beta.6
     * review, F4). An app that's gone since it was pinned, or hidden, doesn't count ({@code installed} says), so it
     * can't cause a reload each time.
     */
    static boolean namesUnknown(String order, java.util.Collection<String> known, java.util.function.Predicate<String> installed) {
        if (order == null || order.isEmpty()) return false;
        for (String s : order.split(",")) {
            String pkg = s.trim();
            if (!pkg.isEmpty() && !known.contains(pkg) && installed.test(pkg)) return true; // read as dockPkgs reads it
        }
        return false;
    }

    static List<App> load(Context c) {
        PackageManager pm = c.getPackageManager();
        SharedPreferences prefs = U.prefs(c);
        Map<String, App> map = new LinkedHashMap<>();
        Intent tv = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        for (ResolveInfo ri : pm.queryIntentActivities(tv, 0)) add(c, pm, prefs, map, ri);
        Intent phone = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo ri : pm.queryIntentActivities(phone, 0)) add(c, pm, prefs, map, ri);
        List<App> out = new ArrayList<>(map.values());
        Collections.sort(out, (a, b) -> a.label.compareToIgnoreCase(b.label));
        return out;
    }

    private static void add(Context c, PackageManager pm, SharedPreferences prefs, Map<String, App> map, ResolveInfo ri) {
        if (ri.activityInfo == null) return;
        String pkg = ri.activityInfo.packageName;
        if (map.containsKey(pkg) || HIDDEN.contains(pkg) || prefs.getBoolean("hide_" + pkg, false)) return;
        App a = new App();
        a.pkg = pkg;
        a.component = new ComponentName(pkg, ri.activityInfo.name);
        a.cls = ri.activityInfo.name;
        ApplicationInfo ai = ri.activityInfo.applicationInfo;
        a.stamp = ai == null ? "" : ai.sourceDir + (ai.enabled ? "" : ":off");
        CharSequence l = ri.loadLabel(pm);
        a.label = l == null ? pkg : l.toString();
        if ("com.xgimi.atmosphere".equals(pkg)) a.label = "XGIMI Wall";
        if ("com.android.tv.settings".equals(pkg)) a.label = Tr.s(R.string.ap_tv_settings);
        Bitmap custom = loadCustomIconBitmap(c, pkg);
        Drawable packed = custom == null ? IconPacks.icon(c, a.component) : null;
        if (custom != null) {
            BitmapDrawable cd = new BitmapDrawable(c.getResources(), custom);
            a.icon = cd;
            a.banner = custom.getWidth() > custom.getHeight() * 1.45f ? cd : null;
        } else if (packed != null) {
            // the icon pack's picture: a wide one (a TV pack's banner) fills the tile, a square one is the icon
            a.icon = packed;
            int w = packed.getIntrinsicWidth(), h = packed.getIntrinsicHeight();
            a.banner = w > 0 && h > 0 && w > h * 1.45f ? packed : null;
        } else {
            try { a.banner = ri.activityInfo.loadBanner(pm); } catch (Throwable ignored) {}
            if (a.banner == null) {
                try { a.banner = pm.getApplicationBanner(pkg); } catch (Throwable ignored) {}
            }
            if (plainBanner(a.banner)) a.banner = null; // its name and icon instead of a blank tile
            try { a.icon = ri.loadIcon(pm); } catch (Throwable ignored) {}
        }
        a.category = prefs.getString("cat_" + pkg, null);
        if (a.category == null) a.category = guess(ri.activityInfo.applicationInfo, pkg);
        a.color = dominant(a.icon);
        map.put(pkg, a);
    }

    /**
     * What Home shows of these apps, as one string; the same string means nothing to redraw (1.6.1). Icon packs
     * and your own icons come through Settings, which always redraws.
     */
    static String signature(List<App> apps) {
        StringBuilder sb = new StringBuilder();
        for (App a : apps) {
            sb.append(a.pkg).append('/').append(a.cls).append('|').append(a.label).append('|').append(a.category)
                    .append('|').append(a.banner != null ? 'b' : '-').append('|').append(a.stamp).append('\n');
        }
        return sb.toString();
    }

    static String guess(ApplicationInfo ai, String pkg) {
        if (pkg != null && pkg.startsWith("com.nuvio.")) return WATCH;
        String k = KNOWN.get(pkg);
        if (k != null) return k;
        if (ai != null) {
            if ((ai.flags & ApplicationInfo.FLAG_IS_GAME) != 0) return PLAY;
            switch (ai.category) {
                case ApplicationInfo.CATEGORY_GAME: return PLAY;
                case ApplicationInfo.CATEGORY_AUDIO: return LISTEN;
                case ApplicationInfo.CATEGORY_VIDEO: case ApplicationInfo.CATEGORY_IMAGE: return WATCH;
                case ApplicationInfo.CATEGORY_PRODUCTIVITY: case ApplicationInfo.CATEGORY_NEWS:
                case ApplicationInfo.CATEGORY_MAPS: case ApplicationInfo.CATEGORY_SOCIAL: return TOOLS;
                default: break;
            }
        }
        String p = pkg.toLowerCase(Locale.ROOT);
        if (p.matches(".*(music|radio|audio|podcast|\\.fm|saavn|gaana|spotify).*")) return LISTEN;
        if (p.matches(".*(game|games|xcloud|steam|emulat|arcade).*")) return PLAY;
        if (p.matches(".*(video|movie|stream|player|tv|ott|anime|cinema|film|iptv|live).*")) return WATCH;
        if (p.matches(".*(file|install|download|manager|setting|clean|vpn|browser|remote).*")) return TOOLS;
        return OTHER;
    }

    /**
     * Most apps the Cinema Dock holds (Live TV and All apps come on top of these). Ten (1.7.0, asked for on Reddit;
     * 8 before) leave the centred glass pill at about 610 of the screen's 960 dp, still clear of the edges; in the
     * Classic layout the apps row scrolls.
     */
    static final int DOCK_MAX = 10;
    /** How many most-used apps a dock you never changed starts with (as before 1.5.0). */
    static final int DOCK_SEED = 6;

    /**
     * Which packages the dock shows, in order. Pure list logic, so it can be tested off the device.
     * {@code order} is the saved dock order: null means you never changed the dock, and only then is it seeded with
     * {@code seed} (your most-used apps). Once it is saved, even empty, the dock holds exactly your apps: removing or
     * hiding one never pulls another app in. {@code pins} are older "Pin to Home" choices, kept after the order.
     */
    static List<String> dockPkgs(String order, java.util.Collection<String> pins, java.util.Collection<String> available,
                                 List<String> seed) {
        List<String> out = new ArrayList<>();
        if (order != null) {
            for (String raw : order.split(",")) {
                String p = raw.trim();
                if (!p.isEmpty() && available.contains(p) && !out.contains(p) && out.size() < DOCK_MAX) out.add(p);
            }
        }
        if (pins != null) {
            for (String p : pins) if (available.contains(p) && !out.contains(p) && out.size() < DOCK_MAX) out.add(p);
        }
        if (order == null && out.isEmpty() && seed != null) {
            for (String p : seed) if (available.contains(p) && !out.contains(p) && out.size() < DOCK_SEED) out.add(p);
        }
        return out;
    }

    /** The Cinema Dock apps, in order (see {@link #dockPkgs}). Hidden and uninstalled apps are simply left out. */
    static List<App> dock(Context c, List<App> all) {
        SharedPreferences p = U.prefs(c);
        Map<String, App> byPkg = new LinkedHashMap<>();
        for (App a : all) byPkg.put(a.pkg, a);
        List<String> pins = new ArrayList<>();
        for (App a : all) if (p.getBoolean("pin_" + a.pkg, false)) pins.add(a.pkg);
        String order = p.getString(U.P_DOCK_ORDER, null);
        List<String> seed = null;
        if (order == null && pins.isEmpty()) {
            seed = new ArrayList<>();
            for (App a : favourites(c, all, DOCK_SEED)) seed.add(a.pkg);
        }
        List<App> out = new ArrayList<>();
        for (String pkg : dockPkgs(order, pins, byPkg.keySet(), seed)) out.add(byPkg.get(pkg));
        return out;
    }

    /** Package names of the dock as it is now. */
    static List<String> dockPkgs(Context c, List<App> all) {
        List<String> out = new ArrayList<>();
        for (App a : dock(c, all)) out.add(a.pkg);
        return out;
    }

    /** Saves the dock exactly as given (order and membership); pin_ flags follow it for older versions. */
    static void saveDock(Context c, List<String> pkgs) {
        SharedPreferences p = U.prefs(c);
        SharedPreferences.Editor e = p.edit();
        for (String k : p.getAll().keySet()) if (k.startsWith("pin_")) e.remove(k);
        List<String> clean = new ArrayList<>();
        for (String s : pkgs) {
            String pkg = s == null ? "" : s.trim();
            if (!U.isValidPackageName(pkg) || clean.contains(pkg) || clean.size() >= DOCK_MAX) continue;
            clean.add(pkg);
            e.putBoolean("pin_" + pkg, true);
        }
        StringBuilder sb = new StringBuilder();
        for (String pkg : clean) { if (sb.length() > 0) sb.append(','); sb.append(pkg); }
        e.putString(U.P_DOCK_ORDER, sb.toString()).apply();
    }

    /** Apps by how you use them: your Nuvio app first, then the most opened, the most recent, the seed order, A-Z. */
    static List<App> favourites(Context c, List<App> all, int max) {
        SharedPreferences p = U.prefs(c);
        List<App> out = new ArrayList<>(all);
        final Map<String, Integer> seed = new HashMap<>();
        for (int i = 0; i < SEED.length; i++) seed.put(SEED[i], i);
        final String nuvio = U.nuvioPkg(c);
        Collections.sort(out, (a, b) -> {
            boolean an = nuvio.equals(a.pkg), bn = nuvio.equals(b.pkg);
            if (an != bn) return an ? -1 : 1;
            long la = p.getLong("last_" + a.pkg, 0), lb = p.getLong("last_" + b.pkg, 0);
            int ca = p.getInt("count_" + a.pkg, 0), cb = p.getInt("count_" + b.pkg, 0);
            if (ca != cb) return cb - ca;
            if (la != lb) return lb > la ? 1 : -1;
            Integer sa = seed.get(a.pkg), sb = seed.get(b.pkg);
            if (sa != null || sb != null) {
                if (sa == null) return 1;
                if (sb == null) return -1;
                return sa - sb;
            }
            int wa = WATCH.equals(a.category) ? 0 : 1, wb = WATCH.equals(b.category) ? 0 : 1;
            if (wa != wb) return wa - wb;
            return a.label.compareToIgnoreCase(b.label);
        });
        return out.subList(0, Math.min(max, out.size()));
    }

    /** Apps that open their group, in this order, ahead of the alphabetical rest (Analiti sits beside the Play Store). */
    private static final String[] LEAD = {"com.android.vending", "com.analiti.fastest.android"};

    /** A group's apps: first those in your own {@code order}, then {@link #LEAD}, then the rest as in {@code all} (A-Z). */
    static List<App> inCategory(List<App> all, String cat, List<String> order) {
        List<App> out = new ArrayList<>();
        for (String pkg : order) for (App a : all) if (a.pkg.equals(pkg) && cat.equals(a.category)) out.add(a);
        for (String pkg : LEAD) for (App a : all) if (a.pkg.equals(pkg) && cat.equals(a.category) && !out.contains(a)) out.add(a);
        for (App a : all) if (cat.equals(a.category) && !out.contains(a)) out.add(a);
        return out;
    }

    /** Your own order in All apps, each package once; empty until you change one. */
    static List<String> order(SharedPreferences p) {
        List<String> out = new ArrayList<>();
        for (String raw : p.getString(U.P_APPS_ORDER, "").split(",")) {
            String pkg = raw.trim();
            if (!pkg.isEmpty() && !out.contains(pkg)) out.add(pkg);
        }
        return out;
    }

    /**
     * {@code order} once the apps of one group are in the order {@code group}. They share out the places they had, and
     * those that had none come last; every other app keeps its place (other groups, and apps that are hidden or
     * uninstalled now, so they're back where they were when they return).
     */
    static List<String> reordered(List<String> order, List<String> group) {
        List<String> out = new ArrayList<>();
        int next = 0;
        for (String pkg : order) out.add(group.contains(pkg) ? group.get(next++) : pkg);
        while (next < group.size()) out.add(group.get(next++));
        return out;
    }

    static void noteLaunch(Context c, String pkg) {
        FireHome.opening(pkg, SystemClock.uptimeMillis());
        SharedPreferences p = U.prefs(c);
        p.edit().putLong("last_" + pkg, System.currentTimeMillis())
                .putInt("count_" + pkg, p.getInt("count_" + pkg, 0) + 1).apply();
    }

    static boolean launch(Context c, App a) {
        return launch(c, a, null, true);
    }

    /**
     * Opens an app out of the tile that was pressed (1.9.1): the app grows out of it, where the TV shows that. Not
     * with Reduced motion, and on any error the plain call, so no app opens slower or fails because of it.
     */
    static boolean launch(Context c, App a, View tile, boolean reduced) {
        Bundle grow = grow(tile, reduced);
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.setComponent(a.component);
        i.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            start(c, i, grow);
            noteLaunch(c, a.pkg);
            return true;
        } catch (Throwable t) {
            Intent li = c.getPackageManager().getLeanbackLaunchIntentForPackage(a.pkg);
            if (li == null) li = c.getPackageManager().getLaunchIntentForPackage(a.pkg);
            if (li != null) {
                try {
                    li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    start(c, li, grow);
                    noteLaunch(c, a.pkg);
                    return true;
                } catch (Throwable ignored) {}
            }
            Say.show(c, Tr.s(R.string.ap_open_failed, a.label), Toast.LENGTH_SHORT);
            return false;
        }
    }

    /** What makes a screen grow out of its tile (1.9.1), or null: no tile, Reduced motion, or the TV can't. */
    static Bundle grow(View tile, boolean reduced) {
        if (tile == null || reduced || tile.getWidth() <= 0 || tile.getHeight() <= 0) return null;
        try {
            return ActivityOptions.makeClipRevealAnimation(tile, 0, 0, tile.getWidth(), tile.getHeight()).toBundle();
        } catch (Throwable t) {
            return null;
        }
    }

    /** Starts with {@code grow} when there is one; if the TV refuses that, plainly. An app that isn't there still fails. */
    static void start(Context c, Intent i, Bundle grow) {
        if (grow != null) {
            try {
                c.startActivity(i, grow);
                return;
            } catch (ActivityNotFoundException e) {
                throw e;
            } catch (Throwable t) {
                // the growing, not the app: plainly below
            }
        }
        c.startActivity(i);
    }

    /**
     * The app Live TV opens (1.7.0), or null for Vesper's own TV guide: the one chosen, when it's a real package name,
     * not Vesper itself, and still on the TV. One that was uninstalled (or a backup's, from another TV) falls back to
     * the guide, so Live TV never goes nowhere. Pure: {@code installed} says what's on the TV.
     */
    static String liveTvApp(String chosen, String self, java.util.function.Predicate<String> installed) {
        String pkg = chosen == null ? "" : chosen.trim();
        if (!packageName(pkg) || pkg.equals(self)) return null;
        return installed != null && installed.test(pkg) ? pkg : null;
    }

    /** {@link U#isValidPackageName}'s rule, without loading U (whose main-thread handler a host check can't make). */
    static boolean packageName(String pkg) {
        return pkg != null && PACKAGE.matcher(pkg).matches();
    }

    private static final java.util.regex.Pattern PACKAGE = java.util.regex.Pattern.compile("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+");

    /** {@link #liveTvApp(String, String, java.util.function.Predicate)} for this TV, as Settings left it. */
    static String liveTvApp(Context c) {
        return liveTvApp(U.prefs(c).getString(U.P_LIVE_OPENS, ""), c.getPackageName(), p -> opens(c, p));
    }

    /** An app's name as Android shows it; the package name when it can't be read. */
    static String labelOf(Context c, String pkg) {
        try {
            PackageManager pm = c.getPackageManager();
            CharSequence l = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0));
            if (l != null && l.toString().trim().length() > 0) return l.toString().trim();
        } catch (Throwable ignored) {}
        return pkg;
    }

    /** Whether the package has a screen to open (TV or phone launcher). */
    static boolean opens(Context c, String pkg) {
        try {
            PackageManager pm = c.getPackageManager();
            return pm.getLeanbackLaunchIntentForPackage(pkg) != null || pm.getLaunchIntentForPackage(pkg) != null;
        } catch (Throwable t) {
            return false;
        }
    }

    /** The apps turned off under "Fill in from other apps" (1.7.0), from the saved text (one package per line). */
    static java.util.Set<String> fillOff(String saved) {
        java.util.Set<String> out = new java.util.LinkedHashSet<>();
        if (saved == null) return out;
        for (String line : saved.split("\n")) {
            String pkg = line.trim();
            if (packageName(pkg)) out.add(pkg);
        }
        return out;
    }

    /** The saved text for {@link #fillOff(String)}: one package per line, in the order given, no repeats. */
    static String fillOffText(java.util.Collection<String> pkgs) {
        StringBuilder sb = new StringBuilder();
        for (String p : fillOff(pkgs == null ? "" : String.join("\n", pkgs))) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(p);
        }
        return sb.toString();
    }

    static boolean launchPackage(Context c, String pkg) {
        Intent li = c.getPackageManager().getLeanbackLaunchIntentForPackage(pkg);
        if (li == null) li = c.getPackageManager().getLaunchIntentForPackage(pkg);
        if (li == null) return false;
        li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            c.startActivity(li);
            noteLaunch(c, pkg);
            return true;
        } catch (ActivityNotFoundException e) {
            return false;
        }
    }

    /**
     * Whether the hold-OK menu offers to uninstall it: not what came with the TV (Android can't remove that, only take
     * back its updates), and not Vesper itself ({@code own}), which gives the Home button back first, in Settings (1.9.2).
     */
    static boolean removable(int flags, String pkg, String own) {
        return (flags & ApplicationInfo.FLAG_SYSTEM) == 0 && !own.equals(pkg);
    }

    static boolean removable(Context c, String pkg) {
        try {
            return removable(c.getPackageManager().getApplicationInfo(pkg, 0).flags, pkg, c.getPackageName());
        } catch (Exception e) {
            return false; // gone already
        }
    }

    /** Android's own question whether to uninstall it, or its App info when that doesn't open. Vesper removes nothing itself. */
    static void uninstall(Context c, String pkg) {
        Uri app = Uri.parse("package:" + pkg);
        if (!start(c, new Intent(Intent.ACTION_DELETE, app))) start(c, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, app));
    }

    static boolean start(Context c, Intent i) {
        FireHome.opening(i.getAction(), SystemClock.uptimeMillis());
        // Fire OS (seen on 8) opens its settings through Amazon's home screen, and Back ended there. Asked for by name, Back
        // is Vesper again. Other TVs don't have this page and go on with the ordinary request.
        if (Settings.ACTION_SETTINGS.equals(i.getAction()) && start(c, new Intent().setClassName("com.amazon.tv.launcher",
                "com.amazon.tv.launcher.ui.MainSettingsActivity").addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK))) return true;
        try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | (ownPage(i.getAction()) ? Intent.FLAG_ACTIVITY_CLEAR_TASK : 0));
            c.startActivity(i);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** A page of Android's own settings: it starts fresh, or Back would go to the page left open there, not to Vesper. */
    static boolean ownPage(String action) {
        return action != null && (action.startsWith("android.settings.") || ADD_ACCESSORY.equals(action));
    }

    /** Google's page to add a remote or headphones: what a Shield has instead of Android's Bluetooth page. */
    private static final String ADD_ACCESSORY = "com.google.android.intent.action.CONNECT_INPUT";

    /** Where Bluetooth is, tried in this order: Android's own page, a Fire TV's (Controllers and Bluetooth), a Shield's. */
    static final String[] BLUETOOTH = {Settings.ACTION_BLUETOOTH_SETTINGS, "android.settings.CONTROLLERS_SETTINGS", ADD_ACCESSORY};

    /** The first of these pages this TV has and Vesper may open; null: none. */
    static String firstToOpen(Context c, String... actions) {
        for (String a : actions) if (mayOpen(c, a)) return a;
        return null;
    }

    /** Whether this TV has a page for {@code action} that Vesper may open: a Fire TV keeps its sound page for Amazon's own apps. */
    static boolean mayOpen(Context c, String action) {
        ResolveInfo r = c.getPackageManager().resolveActivity(new Intent(action), PackageManager.MATCH_DEFAULT_ONLY);
        if (r == null || r.activityInfo == null) return false;
        String needs = r.activityInfo.permission;
        return needs == null || c.checkSelfPermission(needs) == PackageManager.PERMISSION_GRANTED;
    }

    static final String ICON_LIVETV = "vesper.tile.livetv";
    static final String ICON_ALLAPPS = "vesper.tile.allapps";
    static final String ICON_SETTINGS = "vesper.tile.settings";

    static File customIconFile(Context c, String pkg) {
        if (c == null || !U.isValidPackageName(pkg)) return null;
        return new File(new File(c.getFilesDir(), "icons"), pkg + ".png");
    }

    static boolean hasCustomIcon(Context c, String pkg) {
        File f = customIconFile(c, pkg);
        return f != null && f.isFile() && f.length() > 0;
    }

    static Bitmap loadCustomIconBitmap(Context c, String pkg) {
        File f = customIconFile(c, pkg);
        if (f == null || !f.isFile()) return null;
        try { return BitmapFactory.decodeFile(f.getPath()); } catch (Throwable ignored) { return null; }
    }

    static Drawable loadCustomIcon(Context c, String pkg) {
        Bitmap b = loadCustomIconBitmap(c, pkg);
        return b == null ? null : new BitmapDrawable(c.getResources(), b);
    }

    /** Scales and saves a user-uploaded PNG/JPG/WebP into private app storage (icons/<pkg>.png), then refreshes UI. */
    static boolean saveCustomIcon(Context c, String pkg, byte[] raw) {
        if (c == null || !U.isValidPackageName(pkg) || raw == null || raw.length == 0 || raw.length > 5 * 1024 * 1024) {
            return false;
        }
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(raw, 0, raw.length, bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false;
            int sample = 1;
            int maxDim = Math.max(bounds.outWidth, bounds.outHeight);
            while (maxDim / sample > 512) sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap decoded = BitmapFactory.decodeByteArray(raw, 0, raw.length, opts);
            if (decoded == null) return false;
            Bitmap outBm = decoded;
            int w = decoded.getWidth(), h = decoded.getHeight();
            if (Math.max(w, h) > 256) {
                float scale = 256f / Math.max(w, h);
                int nw = Math.max(1, Math.round(w * scale));
                int nh = Math.max(1, Math.round(h * scale));
                outBm = Bitmap.createScaledBitmap(decoded, nw, nh, true);
                if (outBm != decoded) decoded.recycle();
            }
            File target = customIconFile(c, pkg);
            File dir = target.getParentFile();
            if (dir != null && !dir.exists() && !dir.mkdirs()) return false;
            File tmp = new File(dir, pkg + ".tmp");
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                if (!outBm.compress(Bitmap.CompressFormat.PNG, 100, fos)) {
                    tmp.delete();
                    return false;
                }
            } finally {
                outBm.recycle();
            }
            if (!tmp.renameTo(target)) {
                tmp.delete();
                return false;
            }
            bumpIconRev(c);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    static void clearCustomIcon(Context c, String pkg) {
        File f = customIconFile(c, pkg);
        if (f != null && f.exists()) f.delete();
        bumpIconRev(c);
    }

    private static void bumpIconRev(Context c) {
        SharedPreferences p = U.prefs(c);
        p.edit().putInt(U.P_ICON_REV, p.getInt(U.P_ICON_REV, 0) + 1).apply();
    }

    /** Encodes the app's (or built-in Vesper tile's) current icon as a small PNG for the Phone Setup page. */
    static byte[] iconPngBytes(Context c, String pkg) {
        if (c == null || !U.isValidPackageName(pkg)) return null;
        try {
            Drawable d = loadCustomIcon(c, pkg);
            int sz = 96;
            if (d == null && (ICON_LIVETV.equals(pkg) || ICON_ALLAPPS.equals(pkg) || ICON_SETTINGS.equals(pkg))) {
                return defaultTilePng(c, pkg, sz);
            }
            if (d == null) {
                // the icon pack's, as Home shows it
                PackageManager pm = c.getPackageManager();
                Intent li = pm.getLeanbackLaunchIntentForPackage(pkg);
                if (li == null) li = pm.getLaunchIntentForPackage(pkg);
                if (li != null) d = IconPacks.icon(c, li.getComponent());
            }
            if (d == null) d = c.getPackageManager().getApplicationIcon(pkg);
            if (d == null) return null;
            Bitmap bm = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(bm);
            int iw = d.getIntrinsicWidth(), ih = d.getIntrinsicHeight();
            if (iw > 0 && ih > 0 && iw != ih) {
                float sc = Math.min((float) sz / iw, (float) sz / ih);
                int dw = Math.max(1, Math.round(iw * sc)), dh = Math.max(1, Math.round(ih * sc));
                int dx = (sz - dw) / 2, dy = (sz - dh) / 2;
                d.setBounds(dx, dy, dx + dw, dy + dh);
            } else {
                d.setBounds(0, 0, sz, sz);
            }
            d.draw(cv);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            bm.compress(Bitmap.CompressFormat.PNG, 90, out);
            bm.recycle();
            return out.toByteArray();
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Without an icon of your own: Home's own drawing for Live TV and All apps (1.9.1), a gear for Settings. */
    private static byte[] defaultTilePng(Context c, String pkg, int sz) {
        Bitmap bm = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bm);
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        android.graphics.RectF r = new android.graphics.RectF(2, 2, sz - 2, sz - 2);
        if (ICON_LIVETV.equals(pkg) || ICON_ALLAPPS.equals(pkg)) {
            p.setColor(0xFF232A38);
            cv.drawRoundRect(r, 20, 20, p);
            Icon icon = new Icon(c, ICON_LIVETV.equals(pkg) ? Icon.LIVE_SET : Icon.STAR_GRID);
            icon.setColor(V.TEXT);
            icon.setAccentColor(V.themeAccent); // the same whatever is on the TV just then
            int in = sz / 8; // as on the dock: 30 of the tile's 40 dp
            icon.layout(0, 0, sz - 2 * in, sz - 2 * in);
            cv.translate(in, in);
            icon.draw(cv);
        } else {
            p.setColor(0xFF232A38);
            cv.drawCircle(sz / 2f, sz / 2f, sz / 2f - 2, p);
            p.setColor(0xFFFFFFFF);
            p.setStyle(android.graphics.Paint.Style.STROKE);
            p.setStrokeWidth(6f);
            cv.drawCircle(sz / 2f, sz / 2f, 16f, p);
            for (int i = 0; i < 8; i++) {
                double a = i * Math.PI / 4.0;
                cv.drawLine((float) (sz / 2f + Math.cos(a) * 18), (float) (sz / 2f + Math.sin(a) * 18),
                        (float) (sz / 2f + Math.cos(a) * 26), (float) (sz / 2f + Math.sin(a) * 26), p);
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bm.compress(Bitmap.CompressFormat.PNG, 90, out);
        bm.recycle();
        return out.toByteArray();
    }

    /**
     * A banner that's only a colour or a gradient has no name or picture in it, so its tile would be blank. Seen on a
     * Fire TV: Amazon's troubleshooting stub ships a {@code <shape><gradient>} as its banner (12 Dec).
     */
    static boolean plainBanner(Drawable d) {
        return d instanceof ColorDrawable || d instanceof GradientDrawable;
    }

    static int dominant(Drawable d) {
        if (d == null) return 0xFF2A2F3A;
        try {
            Bitmap b = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(b);
            d.setBounds(0, 0, 16, 16);
            d.draw(cv);
            long r = 0, g = 0, bl = 0, n = 0;
            for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                int px = b.getPixel(x, y);
                if (Color.alpha(px) < 200) continue;
                float[] hsv = new float[3];
                Color.colorToHSV(px, hsv);
                int w = hsv[1] > 0.25f ? 3 : 1;
                r += Color.red(px) * w; g += Color.green(px) * w; bl += Color.blue(px) * w; n += w;
            }
            if (n == 0) return 0xFF2A2F3A;
            int col = Color.rgb((int) (r / n), (int) (g / n), (int) (bl / n));
            float[] hsv = new float[3];
            Color.colorToHSV(col, hsv);
            hsv[2] = Math.min(hsv[2], 0.55f);
            hsv[1] = Math.min(1f, hsv[1] * 1.1f);
            return Color.HSVToColor(hsv);
        } catch (Throwable t) {
            return 0xFF2A2F3A;
        }
    }
}
