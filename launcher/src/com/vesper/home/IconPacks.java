package com.vesper.home;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import android.os.Looper;
import android.text.TextUtils;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Android icon packs (the ADW / Nova / GO format most packs ship): pick one in Settings › Apps &amp; sources and its
 * icons replace the apps' own on Home and in All apps. An icon you uploaded for an app with Phone setup still comes
 * first; an app the pack has no icon for keeps its own. A wide picture in a pack (some TV packs draw banners) is used
 * as the app's banner, a square one as its icon. TV-wide, like the apps.
 */
final class IconPacks {
    private IconPacks() {}

    /** The icon pack in use (its package name), or "" for none. */
    static final String P_PACK = "icon_pack";

    /** How launchers find icon packs: each pack answers one or more of these. */
    private static final String[] ACTIONS = {
            "org.adw.launcher.THEMES",
            "org.adw.launcher.icons.ACTION_PICK_ICON",
            "com.novalauncher.THEME",
            "com.teslacoilsw.launcher.THEME",
            "com.anddoes.launcher.THEME",
            "com.gau.go.launcherex.theme",
            "com.dlto.atom.launcher.THEME",
            "com.fede.launcher.THEME_ICONPACK",
    };
    /** Some packs only add a category to their main activity. */
    private static final String[] CATEGORIES = {"com.anddoes.launcher.THEME", "com.teslacoilsw.launcher.THEME"};

    /** Most entries read from a pack's appfilter (a big pack has some 10,000). */
    static final int MAX_ITEMS = 60_000;
    /** Most parser events read (tags, text, comments): a real appfilter has a few per item. */
    static final int MAX_EVENTS = MAX_ITEMS * 8;

    static final class Pack {
        final String pkg, label;

        Pack(String pkg, String label) {
            this.pkg = pkg;
            this.label = label;
        }
    }

    // ------------------------------------------------------------------ pure helpers (host-testable)

    /**
     * The package and activity of an appfilter entry: "ComponentInfo{com.app/com.app.Main}" (or a class starting
     * with "." for one in the app's package) gives {"com.app", "com.app.Main"}; anything else gives null.
     */
    static String[] componentOf(String raw) {
        if (raw == null) return null;
        String v = raw.trim();
        if (!v.startsWith("ComponentInfo{") || !v.endsWith("}")) return null;
        v = v.substring("ComponentInfo{".length(), v.length() - 1).trim();
        int slash = v.indexOf('/');
        if (slash <= 0 || slash == v.length() - 1) return null;
        String pkg = v.substring(0, slash).trim(), cls = v.substring(slash + 1).trim();
        // (U.isValidPackageName's rule, here so the host tests needn't load U)
        if (!pkg.matches("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+") || cls.isEmpty() || cls.indexOf('/') >= 0) return null;
        if (cls.startsWith(".")) cls = pkg + cls;
        return new String[] {pkg, cls};
    }

    /** The lookup keys of an app's activity: by activity first, then by package. */
    static String componentKey(String pkg, String cls) {
        return pkg + "/" + cls;
    }

    static String packageKey(String pkg) {
        return "p:" + pkg;
    }

    // ------------------------------------------------------------------ installed packs

    /** The icon packs installed on the TV, by name. */
    static List<Pack> installed(Context c) {
        PackageManager pm = c.getPackageManager();
        Map<String, Pack> by = new LinkedHashMap<>();
        List<ResolveInfo> found = new ArrayList<>();
        for (String a : ACTIONS) {
            try { found.addAll(pm.queryIntentActivities(new Intent(a), 0)); } catch (Throwable ignored) {}
        }
        for (String cat : CATEGORIES) {
            try { found.addAll(pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0)); } catch (Throwable ignored) {}
        }
        for (ResolveInfo ri : found) {
            if (ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            if (by.containsKey(pkg) || c.getPackageName().equals(pkg)) continue;
            String label;
            try {
                CharSequence l = ri.activityInfo.applicationInfo.loadLabel(pm);
                label = l == null ? pkg : l.toString();
            } catch (Throwable t) {
                label = pkg;
            }
            by.put(pkg, new Pack(pkg, label));
        }
        List<Pack> out = new ArrayList<>(by.values());
        Collections.sort(out, (x, y) -> x.label.compareToIgnoreCase(y.label));
        return out;
    }

    static String selected(Context c) {
        return U.prefs(c).getString(P_PACK, "");
    }

    /** Uses an icon pack ("" for none); Home and All apps load their icons again. */
    static void select(Context c, String pkg) {
        android.content.SharedPreferences p = U.prefs(c);
        p.edit().putString(P_PACK, pkg == null ? "" : pkg).putInt(U.P_ICON_REV, p.getInt(U.P_ICON_REV, 0) + 1).apply();
        forget(); // the old pack's list (thousands of entries) and its resources aren't needed any more
    }

    /** Lets go of the pack read last. */
    private static void forget() {
        synchronized (IconPacks.class) { loaded = null; }
    }

    /** The name of the pack in use, or null when none is picked or it was uninstalled. */
    static String selectedLabel(Context c) {
        String pkg = selected(c);
        if (pkg.isEmpty()) return null;
        try {
            PackageManager pm = c.getPackageManager();
            CharSequence l = pm.getApplicationInfo(pkg, 0).loadLabel(pm);
            return l == null ? pkg : l.toString();
        } catch (Throwable t) {
            return null;
        }
    }

    // ------------------------------------------------------------------ icons

    /** The pack read last: its package, when it was installed or updated, its resources and appfilter. */
    private static final class Loaded {
        String pkg;
        long updated;
        Resources res;
        Map<String, String> map;
    }

    private static Loaded loaded;
    private static boolean warming;

    /**
     * The pack's icon for an app's activity, or null (no pack, no icon for it, or the pack isn't read yet on the
     * main thread: it's read in the background then, for the next time).
     */
    static Drawable icon(Context c, ComponentName cn) {
        if (cn == null) return null;
        Loaded p = current(c);
        if (p == null) return null;
        String name = p.map.get(componentKey(cn.getPackageName(), cn.getClassName()));
        if (name == null) name = p.map.get(packageKey(cn.getPackageName()));
        if (TextUtils.isEmpty(name)) return null;
        try {
            int id = p.res.getIdentifier(name, "drawable", p.pkg);
            if (id == 0) id = p.res.getIdentifier(name, "mipmap", p.pkg);
            if (id == 0) return null;
            return p.res.getDrawableForDensity(id, c.getResources().getDisplayMetrics().densityDpi, null);
        } catch (Throwable t) {
            return null;
        }
    }

    /** The pack in use, read once (again after it's updated); null when there's none. */
    private static Loaded current(Context c) {
        final String pkg = selected(c);
        if (pkg.isEmpty()) {
            forget();
            return null;
        }
        final Context app = c.getApplicationContext();
        long updated;
        try {
            PackageInfo pi = app.getPackageManager().getPackageInfo(pkg, 0);
            updated = pi.lastUpdateTime;
        } catch (Throwable t) {
            forget();
            return null; // uninstalled: the apps' own icons
        }
        synchronized (IconPacks.class) {
            if (loaded != null && pkg.equals(loaded.pkg) && loaded.updated == updated) return loaded;
            if (Looper.myLooper() == Looper.getMainLooper()) {
                // a big appfilter takes a moment to read: never on the main thread
                if (!warming) {
                    warming = true;
                    U.IO.execute(() -> {
                        try { current(app); } finally { synchronized (IconPacks.class) { warming = false; } }
                    });
                }
                return null;
            }
        }
        // read without holding the lock, so the main thread never waits for it (two readers at once just both read)
        Loaded l = read(app, pkg);
        if (l == null) {
            // a pack whose list can't be read: remembered as empty (apps keep their own icons), not read again per app
            l = new Loaded();
            l.pkg = pkg;
            l.map = new HashMap<>();
        }
        l.updated = updated;
        synchronized (IconPacks.class) {
            // switched off or swapped while it was read: neither kept nor used (the apps load again for the new one)
            if (!pkg.equals(selected(app))) return null;
            loaded = l;
        }
        return l;
    }

    private static Loaded read(Context c, String pkg) {
        InputStream in = null;
        android.content.res.XmlResourceParser xml = null;
        try {
            Resources res = c.getPackageManager().getResourcesForApplication(pkg);
            XmlPullParser xp;
            int id = res.getIdentifier("appfilter", "xml", pkg);
            if (id != 0) {
                xp = xml = res.getXml(id);
            } else {
                in = res.getAssets().open("appfilter.xml");
                xp = XmlPullParserFactory.newInstance().newPullParser();
                xp.setInput(in, null);
            }
            Map<String, String> map = new HashMap<>();
            int items = 0, events = 0;
            // both counted: a file of other tags (or text between them) mustn't keep a worker busy either
            for (int ev = xp.getEventType(); ev != XmlPullParser.END_DOCUMENT && items < MAX_ITEMS && events < MAX_EVENTS;
                    ev = xp.next(), events++) {
                if (ev != XmlPullParser.START_TAG || !"item".equals(xp.getName())) continue;
                items++;
                String[] pc = componentOf(xp.getAttributeValue(null, "component"));
                String drawable = xp.getAttributeValue(null, "drawable");
                if (pc == null || TextUtils.isEmpty(drawable)) continue;
                String ck = componentKey(pc[0], pc[1]);
                if (!map.containsKey(ck)) map.put(ck, drawable);
                String pk = packageKey(pc[0]);
                if (!map.containsKey(pk)) map.put(pk, drawable);
            }
            Loaded l = new Loaded();
            l.pkg = pkg;
            l.res = res;
            l.map = map;
            return l;
        } catch (Throwable t) {
            return null;
        } finally {
            if (in != null) try { in.close(); } catch (Throwable ignored) {}
            if (xml != null) try { xml.close(); } catch (Throwable ignored) {}
        }
    }
}
