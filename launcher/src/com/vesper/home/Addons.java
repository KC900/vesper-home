package com.vesper.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Your Stremio add-ons (up to {@link #MAX}), shared by every profile on the TV. Each one is used for what it offers:
 * its TV channel lists show up in the Live TV guide next to "My playlist", and its film and series lists can be
 * picked as extra sides of the Watchlist shelf on Home ({@link #P_SHELF}, per profile).
 *
 * Add-on links often hold a personal config (an API key, a proxy password), so like a playlist link they stay in
 * this app's private storage, are never logged or shown again after saving, and stay out of backups unless secrets
 * are included. Only the add-on's name is shown.
 */
final class Addons {
    private Addons() {}

    /** The saved add-ons: a JSON array of {"u": base link, "n": name}. A secret (see {@link Backup}). */
    static final String P_LIST = "addons_v1";
    /** Goes up whenever an add-on is added, removed or reloaded, so Home and the guide reload what they show. */
    static final String P_REV = "addons_rev";
    /** Add-on lists shown as sides of the Watchlist shelf, in order: {@link HomeList#key}s joined by "\n". Per profile. */
    static final String P_SHELF = "addon_shelf_v1";
    /** The side of the Watchlist shelf on screen when it's an add-on list ({@link HomeList#key}), else "". Per profile. */
    static final String P_SHELF_SIDE = "addon_shelf_side";

    static final int MAX = 6, MAX_SHELF = 3;
    /** A manifest is read again after a day (new catalogs, a new name). */
    static final long MANIFEST_TTL_MS = 24 * 3600_000L;
    /** Pseudo-country of a TV list in the guide: "ao." and 8 hex digits (no ":", which separates a channel's key). */
    static final String CC_PREFIX = "ao.";
    /** Source key of add-on channels in the guide. */
    static final String SRC = "addon";

    static final class Addon {
        final String url, fp;
        String name;

        Addon(String url, String name) {
            this.url = url;
            this.name = TextUtils.isEmpty(name) ? Tr.s(R.string.ad_default_name) : name;
            this.fp = PlaylistParser.fingerprint(url);
        }
    }

    /** One TV channel list of an add-on, shown in the guide as a "country". */
    static final class TvList {
        String cc, label, addonName, base;
        Stremio.Catalog catalog;
        boolean meta, stream;
    }

    /** One film or series list of an add-on, which can be a side of the Watchlist shelf. */
    static final class HomeList {
        String key, name, addonName, base;
        Stremio.Catalog catalog;
        /** Only this genre of it (a folder of your collections, 1.9.2); null: all of it. */
        String genre;
        /**
         * How many titles the add-on's first page of this list held when its copy was saved (the shelf keeps
         * {@link #SHELF_ITEMS}): See all (1.9.1). -1 when not known, as for a copy saved before 1.9.1. Set when the
         * saved copy is read.
         */
        int firstPage = -1;
        /**
         * What {@link #shelfItems} came back with last is what the add-on said itself, now or a short while ago, also
         * when it said there's nothing. False: it couldn't be reached, and an old copy at best (1.9.2).
         */
        volatile boolean answered;
    }

    private static final Object LOCK = new Object();
    /** Parsed manifests by add-on fingerprint, with the time they were read: {Manifest, Long}. */
    private static final Map<String, Object[]> MANIFESTS = new HashMap<>();

    // ------------------------------------------------------------------ pure helpers (host-testable)

    /** The guide's pseudo-country for an add-on's TV list. */
    static String tvCc(String addonFp, String type, String catalogId) {
        return CC_PREFIX + PlaylistParser.fingerprint(addonFp + "\n" + type + "\n" + catalogId).substring(0, 8);
    }

    static boolean isTvCc(String cc) {
        return cc != null && cc.startsWith(CC_PREFIX);
    }

    /** The key of an add-on's film or series list on the Watchlist shelf. */
    static String homeKey(String addonFp, String type, String catalogId) {
        return addonFp + "|" + type + "|" + catalogId;
    }

    /** The picked shelf lists from {@link #P_SHELF}'s value, in order, without blanks or repeats, at most {@link #MAX_SHELF}. */
    static List<String> parseShelf(String raw) {
        List<String> out = new ArrayList<>();
        if (raw == null) return out;
        for (String k : raw.split("\n")) {
            String v = k.trim();
            if (!v.isEmpty() && !out.contains(v) && out.size() < MAX_SHELF) out.add(v);
        }
        return out;
    }

    /** A Stremio catalog type Vesper shows on Home ("movie" and "series"). */
    static boolean homeType(String type) {
        return "movie".equals(type) || "series".equals(type);
    }

    // ------------------------------------------------------------------ saved add-ons

    static List<Addon> list(Context c) {
        List<Addon> out = new ArrayList<>();
        String raw = U.prefs(c).getString(P_LIST, "");
        if (raw.isEmpty()) return out;
        try {
            JSONArray a = new JSONArray(raw);
            Set<String> seen = new HashSet<>();
            for (int i = 0; i < a.length() && out.size() < MAX; i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                String u = Stremio.baseUrl(o.optString("u", ""));
                if (u == null || !seen.add(u)) continue;
                out.add(new Addon(u, o.optString("n", "")));
            }
        } catch (Exception ignored) {}
        return out;
    }

    static boolean any(Context c) {
        return !list(c).isEmpty();
    }

    private static void saveList(Context c, List<Addon> list) {
        JSONArray a = new JSONArray();
        for (Addon x : list) {
            try {
                JSONObject o = new JSONObject();
                o.put("u", x.url);
                o.put("n", x.name);
                a.put(o);
            } catch (Exception ignored) {}
        }
        SharedPreferences p = U.prefs(c);
        p.edit().putString(P_LIST, a.toString()).putInt(P_REV, p.getInt(P_REV, 0) + 1).apply();
    }

    static int revision(Context c) {
        return U.prefs(c).getInt(P_REV, 0);
    }

    private static File manifestFile(Context c, String fp) {
        File dir = new File(c.getFilesDir(), "addons");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        return new File(dir, fp + ".json");
    }

    /**
     * The add-on's manifest as saved on the TV, or null when there's no copy (yet). Read from disk once, and never
     * on the main thread: there it's what's in memory, and the rest is read in the background (see {@link #whenWarm}).
     */
    static Stremio.Manifest manifest(Context c, Addon a) {
        synchronized (LOCK) {
            Object[] m = MANIFESTS.get(a.fp);
            if (m != null) return (Stremio.Manifest) m[0];
        }
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            whenWarm(c, null);
            return null;
        }
        File f = manifestFile(c, a.fp);
        Stremio.Manifest m = null;
        long at = 0; // no copy, or a broken one: remembered as such (a reload or refreshStale brings a new one)
        try {
            if (f.exists()) {
                m = Stremio.parseManifest(new JSONObject(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)));
                at = f.lastModified();
            }
        } catch (Throwable e) {
            m = null;
        }
        synchronized (LOCK) {
            // a download that finished meanwhile is newer than what was on disk
            if (!MANIFESTS.containsKey(a.fp)) MANIFESTS.put(a.fp, new Object[] {m, at});
            return (Stremio.Manifest) MANIFESTS.get(a.fp)[0];
        }
    }

    /** Reads every saved manifest once (off the main thread), so the guide and Settings find them in memory. */
    static void warm(Context c) {
        for (Addon a : list(c)) manifest(c, a);
    }

    /** Whether every saved add-on's manifest (or the fact there's none) is in memory. */
    static boolean warmed(Context c) {
        List<Addon> l = list(c);
        synchronized (LOCK) {
            for (Addon a : l) if (!MANIFESTS.containsKey(a.fp)) return false;
        }
        return true;
    }

    private static final List<Runnable> WAITING = new ArrayList<>();
    private static boolean warming;
    /** Its own thread: a screen waiting for its add-ons doesn't wait behind the shared pool's network work. */
    private static final java.util.concurrent.ExecutorService WARM = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "vesper-addon-warm");
        t.setDaemon(true);
        return t;
    });

    /**
     * Runs {@code then} on the main thread once every saved manifest is in memory: at once (before returning) when
     * they are, else after they've been read in the background. Called on the main thread; {@code then} may be null.
     */
    static void warmThen(Context c, Runnable then) {
        if (warmed(c)) {
            if (then != null) then.run();
            return;
        }
        whenWarm(c, then);
    }

    /** Reads the saved manifests in the background, then runs {@code then} (if any) on the main thread. */
    private static void whenWarm(Context c, Runnable then) {
        final Context app = c.getApplicationContext();
        synchronized (WAITING) {
            if (then != null) WAITING.add(then);
            if (warming) return;
            warming = true;
        }
        WARM.execute(() -> {
            try {
                warm(app);
            } catch (Throwable ignored) {
                // the screens go on with what's in memory
            } finally {
                final List<Runnable> run;
                synchronized (WAITING) {
                    run = new ArrayList<>(WAITING);
                    WAITING.clear();
                    warming = false;
                }
                if (!run.isEmpty()) U.MAIN.post(() -> { for (Runnable r : run) r.run(); });
            }
        });
    }

    // ------------------------------------------------------------------ health (1.6.0)

    /**
     * How an add-on has been doing, from the requests Vesper makes anyway (manifest reloads, the guide's lists,
     * Watchlist-shelf lists, schedules and channel links): nothing is ever fetched just to check, and nothing about it
     * shows on Home. Kept per add-on fingerprint, never its link; the error is a Stremio.Failure message, which never
     * contains the link either. Plain Java, for the host checks.
     */
    static final class Health {
        /** When a request to the add-on last worked, and last failed (0 = not since Vesper started). */
        long okAt, failAt;
        /** What the last failure was, as Stremio.Failure says it; null after a success. */
        String error;
        /** The last failure was covered by lists saved earlier: what's on screen is older, not missing. */
        boolean cached;

        /** A request worked. An empty list counts: an add-on may have nothing in a genre today. */
        void ok(long now) {
            okAt = Math.max(okAt, now);
            if (okAt >= failAt) {
                error = null;
                cached = false;
            }
        }

        /** A request failed; {@code servedCached}: saved lists were shown instead (they're never deleted for this). */
        void failed(String message, boolean servedCached, long now) {
            if (now < okAt) return; // an older request finishing late doesn't undo a newer success
            failAt = now;
            error = safe(message);
            cached = servedCached;
        }

        boolean failing() {
            return failAt > 0 && failAt >= okAt && error != null;
        }

        Health copy() {
            Health h = new Health();
            h.okAt = okAt;
            h.failAt = failAt;
            h.error = error;
            h.cached = cached;
            return h;
        }

        /** Settings' line for one add-on: "Working · 5 min ago", or what went wrong and whether saved lists stand in. */
        static String describe(Health h, long now) {
            if (h == null || (h.okAt == 0 && h.failAt == 0)) return Tr.s(R.string.ad_unused);
            if (h.failing()) {
                String s = Tr.s(R.string.ad_problem, ago(h.failAt, now), h.error);
                if (h.cached) s += " \u00b7 " + Tr.s(R.string.ad_showing_saved);
                else if (h.okAt > 0) s += " \u00b7 " + Tr.s(R.string.ad_last_worked, ago(h.okAt, now));
                return s;
            }
            return Tr.s(R.string.ad_working) + " \u00b7 " + ago(h.okAt, now);
        }

        /** After a row's add-on names: how many had a problem the last time they were asked ("" when none). */
        static String problems(List<Health> all) {
            int bad = 0;
            if (all != null) for (Health h : all) if (h != null && h.failing()) bad++;
            if (bad == 0) return "";
            return bad == 1 && all.size() == 1 ? Tr.s(R.string.ad_a_problem) : Tr.n(R.plurals.ad_with_problem, bad);
        }

        /** "just now", "5 min ago", "3 h ago", "yesterday", "4 days ago". */
        static String ago(long at, long now) {
            long s = Math.max(0, (now - at) / 1000);
            if (s < 60) return Tr.s(R.string.ad_just_now);
            if (s < 3600) return Tr.n(R.plurals.ad_min_ago, (int) (s / 60));
            if (s < 86_400) return Tr.n(R.plurals.ad_h_ago, (int) (s / 3600));
            long d = s / 86_400;
            return d == 1 ? Tr.s(R.string.ad_yesterday) : Tr.n(R.plurals.ad_days_ago, (int) Math.min(d, Integer.MAX_VALUE));
        }

        /** A failure message as shown: one line, short, and never anything that looks like a link. */
        static String safe(String m) {
            if (m == null || m.trim().isEmpty()) return Tr.s(R.string.ad_no_answer);
            String s = m.replaceAll("\\s+", " ").trim();
            s = s.replaceAll("(?i)\\b(?:https?|stremio)://\\S+", java.util.regex.Matcher.quoteReplacement(Tr.s(R.string.ad_link_hidden)));
            return s.length() > 90 ? s.substring(0, 89).trim() + "\u2026" : s;
        }
    }

    private static final Map<String, Health> HEALTH = new HashMap<>();

    /** A request to the add-on at {@code base} worked; an empty list is a normal answer, not a failure. */
    static void noteOk(String base) {
        if (base == null) return;
        String fp = PlaylistParser.fingerprint(base);
        long now = System.currentTimeMillis();
        synchronized (HEALTH) {
            Health h = HEALTH.get(fp);
            if (h == null) HEALTH.put(fp, h = new Health());
            h.ok(now);
        }
    }

    /** A request to the add-on at {@code base} failed; {@code cached}: lists saved earlier are shown instead. */
    static void noteFailed(String base, String why, boolean cached) {
        if (base == null) return;
        String fp = PlaylistParser.fingerprint(base);
        long now = System.currentTimeMillis();
        synchronized (HEALTH) {
            Health h = HEALTH.get(fp);
            if (h == null) HEALTH.put(fp, h = new Health());
            h.failed(why, cached, now);
        }
    }

    /** The guide showed channels saved earlier after the add-on failed: its last failure is covered. */
    static void noteCached(String base) {
        if (base == null) return;
        String fp = PlaylistParser.fingerprint(base);
        synchronized (HEALTH) {
            Health h = HEALTH.get(fp);
            if (h != null && h.failing()) h.cached = true;
        }
    }

    /** How the add-on has been doing since Vesper started (a copy; nothing known yet reads as such). */
    static Health health(Addon a) {
        return healthOf(a.fp);
    }

    /** As above, for the add-on at {@code base} (a TV or shelf list's add-on). */
    static Health health(String base) {
        return healthOf(base == null ? "" : PlaylistParser.fingerprint(base));
    }

    private static Health healthOf(String fp) {
        synchronized (HEALTH) {
            Health h = HEALTH.get(fp);
            return h == null ? new Health() : h.copy();
        }
    }

    /** A manifest just downloaded: read, checked, and written to a temporary file next to its place. */
    private static final class Fetched {
        Stremio.Manifest m;
        File tmp;
    }

    /**
     * Fetches and checks an add-on's manifest; the caller is on a background thread. It isn't saved yet: the caller
     * does that with {@link #keep} (or {@link #drop}), under {@link #LOCK}, once it knows the add-on stays on the TV.
     */
    private static Fetched download(Context c, String base) throws Stremio.Failure {
        try {
            Fetched got = downloadOnce(c, base);
            noteOk(base);
            return got;
        } catch (Stremio.Failure f) {
            // the manifest saved last time stays in use (refreshStale and Reload keep it)
            noteFailed(base, f.getMessage(), manifestFile(c, PlaylistParser.fingerprint(base)).exists());
            throw f;
        }
    }

    private static Fetched downloadOnce(Context c, String base) throws Stremio.Failure {
        String body = Stremio.fetch(Stremio.manifestUrl(base), Stremio.MAX_MANIFEST);
        Stremio.Manifest m;
        try {
            m = Stremio.parseManifest(new JSONObject(body));
        } catch (Throwable e) {
            throw new Stremio.Failure(Tr.s(R.string.ad_not_addon), false);
        }
        if (m.id.isEmpty() || m.name.isEmpty()) throw new Stremio.Failure(Tr.s(R.string.ad_not_addon), false);
        if (m.configurationRequired) {
            throw new Stremio.Failure(Tr.s(R.string.ad_needs_setup), false);
        }
        File f = manifestFile(c, PlaylistParser.fingerprint(base));
        // its own temporary file: Home, the guide and the phone page can each read an add-on again at the same time
        Fetched got = new Fetched();
        got.m = m;
        got.tmp = new File(f.getPath() + "." + Thread.currentThread().getId() + "." + System.nanoTime() + ".tmp");
        try (FileOutputStream o = new FileOutputStream(got.tmp)) {
            o.write(body.getBytes(StandardCharsets.UTF_8));
        } catch (Throwable e) {
            //noinspection ResultOfMethodCallIgnored
            got.tmp.delete();
            throw new Stremio.Failure(Tr.s(R.string.ad_save_failed), true);
        }
        return got;
    }

    /** Puts a downloaded manifest in its place; with {@link #LOCK} held. */
    private static void keep(Context c, String fp, Fetched got) {
        File f = manifestFile(c, fp);
        //noinspection ResultOfMethodCallIgnored
        if (!got.tmp.renameTo(f)) { f.delete(); got.tmp.renameTo(f); }
        //noinspection ResultOfMethodCallIgnored
        got.tmp.delete(); // still there only when both renames failed
        MANIFESTS.put(fp, new Object[] {got.m, System.currentTimeMillis()});
    }

    /** Throws a downloaded manifest away (the add-on was turned away, or removed meanwhile). */
    private static void drop(Fetched got) {
        //noinspection ResultOfMethodCallIgnored
        got.tmp.delete();
    }

    /** How many of an add-on's lists can be picked for the Watchlist shelf (as {@link #homeLists} offers them). */
    static int homeCount(Stremio.Manifest m) {
        int n = 0;
        if (m != null) for (Stremio.Catalog cat : m.catalogs) if (homeType(cat.type) && !cat.otherRequired && !cat.genreRequired) n++;
        return n;
    }

    /** What removing an add-on takes away, for its confirmation: only what it has (all of it while it isn't read). */
    static String removeText(Stremio.Manifest m) {
        int tv = 0;
        if (m != null) for (Stremio.Catalog cat : m.catalogs) if ("tv".equals(cat.type) && !cat.otherRequired) tv++;
        int home = homeCount(m);
        if (m == null || (tv > 0 && home > 0)) return Tr.s(R.string.ad_remove_all);
        if (tv > 0) return Tr.s(R.string.ad_remove_tv);
        if (home > 0) return Tr.s(R.string.ad_remove_lists);
        return Tr.s(R.string.ad_remove_link);
    }

    /** The key of an add-on's first list the Watchlist shelf picker offers, to open the picker there; null if none. */
    static String firstHomeKey(Context c, Addon a) {
        if (a == null) return null;
        for (HomeList h : homeLists(c)) if (h.key.startsWith(a.fp + "|")) return h.key;
        return null;
    }

    /** What an add-on is used for: "12 channel lists in Live TV · 3 lists for Home" (or why it's of no use). */
    static String uses(Stremio.Manifest m) {
        int tv = 0, home = 0;
        for (Stremio.Catalog cat : m.catalogs) {
            if (cat.otherRequired) continue;
            if ("tv".equals(cat.type)) tv++;
            else if (homeType(cat.type) && !cat.genreRequired) home++;
        }
        List<String> parts = new ArrayList<>();
        if (tv > 0) parts.add(Tr.n(R.plurals.ad_uses_tv, tv));
        if (home > 0) parts.add(Tr.n(R.plurals.ad_uses_lists, home));
        return String.join("  \u00b7  ", parts); // plain Java, so the checks can run it
    }

    /**
     * Adds (or reloads) an add-on from a pasted link; on a background thread. Returns the saved add-on, or throws a
     * {@link Stremio.Failure} saying why (never with the link in it).
     */
    static Addon add(Context c, String raw) throws Stremio.Failure {
        if (Stremio.isConfigurePage(raw)) {
            throw new Stremio.Failure(Tr.s(R.string.ad_settings_page, "Install", "Copy link"), false);
        }
        String base = Stremio.baseUrl(raw);
        if (base == null) throw new Stremio.Failure(Tr.s(R.string.ad_not_web, "manifest.json"), false);
        List<Addon> now = list(c);
        boolean known = false;
        for (Addon a : now) if (a.url.equals(base)) known = true;
        if (!known && now.size() >= MAX) throw new Stremio.Failure(Tr.n(R.plurals.ad_full, MAX), false);
        Fetched got = download(c, base);
        if (uses(got.m).isEmpty()) {
            drop(got);
            throw new Stremio.Failure(Tr.s(R.string.ad_nothing_to_show), false);
        }
        synchronized (LOCK) {
            List<Addon> list = list(c); // again: another one may have been saved while this one downloaded
            Addon added = new Addon(base, got.m.name);
            boolean replaced = false;
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).url.equals(base)) { list.set(i, added); replaced = true; }
            }
            if (!replaced && list.size() >= MAX) {
                drop(got);
                throw new Stremio.Failure(Tr.n(R.plurals.ad_full, MAX), false);
            }
            if (!replaced) list.add(added);
            keep(c, added.fp, got);
            RELOADS.reloaded(added.fp); // added again: an answer still on its way was asked of the old one
            saveList(c, list);
            return added;
        }
    }

    /** Reads an add-on's manifest again (Settings › Reload); on a background thread. */
    static Stremio.Manifest reload(Context c, Addon a) throws Stremio.Failure {
        Fetched got = download(c, a.url);
        synchronized (LOCK) {
            List<Addon> list = list(c);
            Addon still = null;
            for (Addon x : list) if (x.fp.equals(a.fp)) still = x;
            if (still == null) { // removed while it downloaded: don't bring its manifest back
                drop(got);
                throw new Stremio.Failure(Tr.s(R.string.ad_gone), false);
            }
            still.name = got.m.name;
            keep(c, a.fp, got);
            RELOADS.reloaded(a.fp); // before saveList: Home hears of it and reads the titles again
            saveList(c, list);
        }
        return got.m;
    }

    /**
     * Removes an add-on: its link, its saved manifest and lists, and the guide's place on one of its channel lists.
     * Live TV favourites from it stay in each profile's list but no longer match anything.
     */
    static void remove(Context c, String fp) {
        Set<String> gone = new HashSet<>();
        RELOADS.reloaded(fp); // before its lists are deleted below: an answer still on its way can't bring one back
        synchronized (LOCK) {
            List<Addon> list = list(c), keep = new ArrayList<>();
            for (Addon a : list) {
                if (a.fp.equals(fp)) {
                    Stremio.Manifest m = manifest(c, a);
                    if (m != null) for (Stremio.Catalog cat : m.catalogs) gone.add(tvCc(a.fp, cat.type, cat.id));
                } else {
                    keep.add(a);
                }
            }
            MANIFESTS.remove(fp);
            //noinspection ResultOfMethodCallIgnored
            manifestFile(c, fp).delete();
            saveList(c, keep);
        }
        SharedPreferences p = U.prefs(c);
        SharedPreferences.Editor ed = p.edit();
        if (gone.contains(p.getString(GuideActivity.P_CC, ""))) ed.remove(GuideActivity.P_CC);
        for (String cc : gone) ed.remove(GuideActivity.P_CAT + "_" + cc).remove(GuideActivity.P_LANG + "_" + cc);
        ed.apply();
        File[] cached = c.getCacheDir().listFiles();
        if (cached != null) for (File f : cached) {
            String n = f.getName();
            for (String cc : gone) if (n.equals("guide_" + cc + ".json")) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
            if (n.startsWith("addon_shelf_" + fp)) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        }
    }

    /** When reading an add-on's manifest again last failed: {@link #refreshStale} waits a while before trying again. */
    private static final Map<String, Long> FAILED_AT = new HashMap<>();
    private static final long RETRY_MS = 30 * 60_000L;

    /**
     * Reads manifests that are a day old (or missing, after a restore) again; on a background thread. Failures keep
     * the copy there is, and that add-on isn't asked again for half an hour.
     */
    static void refreshStale(Context c) {
        for (Addon a : list(c)) refreshStale(c, a);
    }

    /** One of them. */
    static void refreshStale(Context c, Addon a) {
        long now = System.currentTimeMillis();
        synchronized (FAILED_AT) {
            Long failed = FAILED_AT.get(a.fp);
            if (failed != null && now - failed < RETRY_MS) return;
        }
        Long at = null;
        synchronized (LOCK) {
            Object[] m = MANIFESTS.get(a.fp);
            if (m != null) at = (Long) m[1];
        }
        if (at == null) {
            File f = manifestFile(c, a.fp);
            if (f.exists()) at = f.lastModified();
        }
        if (at != null && now - at < MANIFEST_TTL_MS) return;
        try {
            reload(c, a);
            synchronized (FAILED_AT) { FAILED_AT.remove(a.fp); }
        } catch (Stremio.Failure f) {
            synchronized (FAILED_AT) { FAILED_AT.put(a.fp, now); }
        }
    }

    // ------------------------------------------------------------------ Live TV

    /** The TV channel lists of all saved add-ons (whose manifest is on the TV), in add-on and catalog order. */
    static List<TvList> tvLists(Context c) {
        List<TvList> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Addon a : list(c)) {
            Stremio.Manifest m = manifest(c, a);
            if (m == null) continue;
            int count = 0;
            for (Stremio.Catalog cat : m.catalogs) if ("tv".equals(cat.type) && !cat.otherRequired) count++;
            for (Stremio.Catalog cat : m.catalogs) {
                if (!"tv".equals(cat.type) || cat.otherRequired) continue;
                TvList t = new TvList();
                t.cc = tvCc(a.fp, cat.type, cat.id);
                if (!seen.add(t.cc)) continue;
                t.catalog = cat;
                t.addonName = a.name;
                t.base = a.url;
                // one list: the add-on's name says it; several: the list's own name (it usually names the add-on too)
                t.label = count == 1 ? a.name : cat.name;
                t.meta = m.supportsType("meta", "tv");
                t.stream = m.supportsType("stream", "tv");
                out.add(t);
            }
        }
        return out;
    }

    static TvList find(List<TvList> lists, String cc) {
        if (lists == null || cc == null) return null;
        for (TvList t : lists) if (t.cc.equals(cc)) return t;
        return null;
    }

    /** Channel counts of the TV lists seen since the app started, for the guide's list of sources. */
    private static final Map<String, Integer> COUNTS = new HashMap<>();

    static void noteCount(String cc, int n) {
        synchronized (COUNTS) { COUNTS.put(cc, n); }
    }

    static int knownCount(String cc) {
        synchronized (COUNTS) {
            Integer n = COUNTS.get(cc);
            return n == null ? -1 : n;
        }
    }

    /** Most channels read from one TV list (pages of a list that ignores "skip" would repeat forever). */
    static final int MAX_CHANNELS = 3000;
    private static final int MAX_PAGES = 30, MAX_GENRES = 40;

    /** A TV list's channels as the add-on sent them; not complete when part of it couldn't be read. */
    static final class Channels {
        final JSONArray metas;
        final boolean complete;

        Channels(JSONArray metas, boolean complete) {
            this.metas = metas;
            this.complete = complete;
        }
    }

    /**
     * All channels of a TV list: page by page when the add-on pages its lists, genre by genre when it only answers
     * per genre. Returns the add-on's metas in order, each once; one listed under several genres has them all in an
     * extra "_genres" array. On a background thread; stops early (not complete) once {@code cancelled} says so.
     * The rules for pages, genres and failures are {@link Pager#collect}.
     */
    static Channels channels(final TvList t, java.util.function.BooleanSupplier cancelled) throws Stremio.Failure {
        final Map<String, JSONObject> metas = new HashMap<>();
        List<String> genres = t.catalog.genreRequired ? t.catalog.genres : Arrays.asList((String) null);
        Pager got = Pager.collect(genres, t.catalog.skip, MAX_CHANNELS, (genre, skip) -> {
            JSONArray a;
            try {
                a = Stremio.catalogPage(t.base, t.catalog, genre, skip);
                noteOk(t.base); // an empty page too: a genre may have nothing today
            } catch (Stremio.Failure f) {
                noteFailed(t.base, f.getMessage(), false); // the guide says if it shows saved channels (noteCached)
                throw f;
            }
            List<String> ids = new ArrayList<>(a.length());
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                String id = o == null ? "" : o.optString("id", "");
                ids.add(id);
                if (!id.isEmpty() && !metas.containsKey(id) && metas.size() < MAX_CHANNELS) metas.put(id, o);
            }
            return ids;
        }, cancelled);
        JSONArray out = new JSONArray();
        for (Map.Entry<String, java.util.LinkedHashSet<String>> e : got.genresById.entrySet()) {
            JSONObject o = metas.get(e.getKey());
            if (o == null) continue;
            if (!e.getValue().isEmpty()) {
                try { o.put("_genres", new JSONArray(e.getValue())); } catch (Exception ignored) {}
            }
            out.put(o);
        }
        return new Channels(out, got.complete);
    }

    /**
     * How a TV list is read, apart from the network and JSON (so it can be checked on its own): genre by genre, each
     * page by page. A channel counts once, in the order first seen, and collects every genre it's listed under.
     */
    static final class Pager {
        /** The ids of one page's channels, in order (an empty id for an entry without one). */
        interface Source {
            List<String> page(String genre, int skip) throws Stremio.Failure;
        }

        /** Channel id -> the genres it was listed under (none for a list without genres), in the order first seen. */
        final java.util.LinkedHashMap<String, java.util.LinkedHashSet<String>> genresById = new java.util.LinkedHashMap<>();
        boolean complete = true;

        static Pager collect(List<String> genres, boolean paged, int maxChannels, Source src,
                             java.util.function.BooleanSupplier cancelled) throws Stremio.Failure {
            Pager r = new Pager();
            Stremio.Failure first = null;
            int got = 0, failedInRow = 0;
            genres:
            for (int g = 0; g < genres.size() && g < MAX_GENRES; g++) {
                String genre = genres.get(g);
                // what this genre's pages gave so far: a page with nothing new for this genre is a list that
                // ignores "skip" (or its end), whatever other genres already listed
                Set<String> inGenre = new HashSet<>();
                int skip = 0;
                try {
                    for (int page = 0; page < MAX_PAGES; page++) {
                        if (cancelled.getAsBoolean()) { r.complete = false; break genres; }
                        List<String> ids = src.page(genre, skip);
                        failedInRow = 0;
                        got++;
                        int fresh = 0;
                        boolean full = false;
                        for (String id : ids) {
                            if (id == null || id.isEmpty() || !inGenre.add(id)) continue;
                            fresh++;
                            java.util.LinkedHashSet<String> in = r.genresById.get(id);
                            if (in == null) {
                                if (r.genresById.size() >= maxChannels) { full = true; continue; }
                                in = new java.util.LinkedHashSet<>();
                                r.genresById.put(id, in);
                            }
                            if (genre != null) in.add(genre);
                        }
                        skip += ids.size();
                        if (full) break genres; // as many channels as a list keeps
                        // done: no "skip", an empty page, or nothing new on it
                        if (!paged || ids.isEmpty() || fresh == 0) break;
                    }
                } catch (Stremio.Failure f) {
                    if (first == null) first = f;
                    r.complete = false;
                    // a broken list, or a server that doesn't answer: say so at once
                    if (got == 0 && (g == 0 || f.temporary)) throw f;
                    if (f.temporary && ++failedInRow >= 2) break; // struggling: keep what came, try again later
                }
            }
            if (r.genresById.isEmpty() && first != null) throw first;
            return r;
        }
    }

    // ------------------------------------------------------------------ Home (Watchlist shelf)

    /** Film and series lists of all saved add-ons that can be a side of the Watchlist shelf. */
    static List<HomeList> homeLists(Context c) {
        List<HomeList> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Addon a : list(c)) {
            Stremio.Manifest m = manifest(c, a);
            if (m == null) continue;
            for (Stremio.Catalog cat : m.catalogs) {
                if (!homeType(cat.type) || cat.otherRequired || cat.genreRequired) continue;
                HomeList h = new HomeList();
                h.key = homeKey(a.fp, cat.type, cat.id);
                if (!seen.add(h.key)) continue;
                h.catalog = cat;
                h.addonName = a.name;
                h.base = a.url;
                h.name = listName(cat);
                out.add(h);
            }
        }
        return out;
    }

    /** "Popular" alone says little next to another add-on's "Popular": with films/series when it's missing. */
    static String listName(Stremio.Catalog cat) {
        String kind = "series".equals(cat.type) ? Tr.s(R.string.series) : Tr.s(R.string.films);
        if (cat.name.isEmpty()) return kind; // a folder's list its add-on doesn't offer by name (Folders.list)
        String low = cat.name.toLowerCase(Locale.ROOT);
        boolean says = low.contains("movie") || low.contains("film") || low.contains("series") || low.contains("show");
        return says || !homeType(cat.type) ? cat.name : cat.name + " · " + kind;
    }

    /** A list of a folder of your collections (1.9.2): read, kept and shown like a list of the Watchlist shelf. */
    static HomeList folderList(Addon a, Stremio.Catalog cat, String genre) {
        HomeList h = new HomeList();
        h.key = homeKey(a.fp, cat.type, cat.id) + (genre == null ? "" : "|" + genre);
        h.catalog = cat;
        h.genre = genre;
        h.addonName = a.name;
        h.base = a.url;
        h.name = genre == null ? listName(cat) : listName(cat) + " · " + genre;
        return h;
    }

    /** The add-on list with this key, when its add-on has been read and (still) has it; else null. */
    static HomeList homeList(Context c, String key) {
        if (key == null || key.isEmpty()) return null;
        for (HomeList h : homeLists(c)) if (h.key.equals(key)) return h;
        return null;
    }

    /** The lists picked for the Watchlist shelf that still exist, in the order picked. */
    static List<HomeList> shelfLists(Context c) {
        List<String> keys = parseShelf(U.prefs(c).getString(P_SHELF, ""));
        List<HomeList> out = new ArrayList<>();
        if (keys.isEmpty()) return out; // no manifests to read
        List<HomeList> all = homeLists(c);
        for (String k : keys) for (HomeList h : all) if (h.key.equals(k)) { out.add(h); break; }
        return out;
    }

    /**
     * The picked shelf lists that keep their place, in order: a list goes only once it's known to be gone. That is,
     * its add-on was removed ({@code addonFps}: the saved add-ons), or its add-on's manifest has been read
     * ({@code readFps}) and has no such film or series list ({@code listKeys}: those of {@link #homeLists}). One
     * whose add-on couldn't be read (yet) keeps its place.
     */
    static List<String> keepPicked(List<String> picked, Set<String> addonFps, Set<String> readFps, Set<String> listKeys) {
        List<String> out = new ArrayList<>();
        for (String k : picked) {
            int bar = k.indexOf('|');
            String fp = bar > 0 ? k.substring(0, bar) : k;
            if (!addonFps.contains(fp)) continue;                     // its add-on was removed
            if (readFps.contains(fp) && !listKeys.contains(k)) continue; // its add-on no longer has it
            out.add(k);
        }
        return out;
    }

    /**
     * {@link #keepPicked} for the add-ons on this TV; {@code null} while their manifests aren't all in memory (a cold
     * start): nothing can be said to be gone then.
     */
    static List<String> keepPicked(Context c, List<String> picked) {
        if (!warmed(c)) return null;
        Set<String> fps = new HashSet<>(), read = new HashSet<>(), keys = new HashSet<>();
        for (Addon a : list(c)) {
            fps.add(a.fp);
            if (manifest(c, a) != null) read.add(a.fp);
        }
        for (HomeList h : homeLists(c)) keys.add(h.key);
        return keepPicked(picked, fps, read, keys);
    }

    static void saveShelf(Context c, List<String> keys) {
        StringBuilder sb = new StringBuilder();
        for (String k : keys) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(k);
        }
        U.prefs(c).edit().putString(P_SHELF, sb.toString()).apply();
    }

    /** Titles shown from one list (its first page). */
    static final int SHELF_ITEMS = 30;
    /** Home asks an add-on for a list's titles again after this long (3 hours until 1.7.1; GitHub #12). */
    static final long SHELF_TTL_MS = 30 * 60_000L;
    /** How often Home looks whether a list's saved titles are that old, also when an add-on didn't answer. */
    static final long SHELF_CHECK_MS = 5 * 60_000L;
    /**
     * Counts each add-on's reloads (removing it or adding it again counts as one), and remembers under which one a
     * list's saved titles were asked for: asked before the last reload, they are read again, however late that answer
     * came in (the clock can't tell). Kept while Vesper runs. Plain Java.
     */
    static final class Reloads {
        private final Map<String, Integer> done = new HashMap<>(), asked = new HashMap<>();

        synchronized void reloaded(String addon) {
            done.put(addon, count(addon) + 1);
        }

        /** Read this before asking the add-on; {@link #save} wants it with the answer. */
        synchronized int count(String addon) {
            Integer n = done.get(addon);
            return n == null ? 0 : n;
        }

        /**
         * Keeps an answer as the list's saved titles, unless the add-on was reloaded since it was asked: these may be
         * the old titles then, and Home asks again already. One step, so no reload and no other answer comes in between
         * (Codex's recheck of 1.7.1-beta.5).
         */
        synchronized boolean save(File answer, File list, String addon, int count) {
            if (count != count(addon) || !answer.renameTo(list)) {
                //noinspection ResultOfMethodCallIgnored
                answer.delete();
                return false;
            }
            asked.put(list.getName(), count);
            return true;
        }

        /** The list's saved titles were asked for after its add-on's last reload (or there was none yet). */
        synchronized boolean current(String list, String addon) {
            Integer n = asked.get(list);
            return (n == null ? 0 : n) == count(addon);
        }
    }

    private static final Reloads RELOADS = new Reloads();

    /**
     * Whether a list's saved titles are new enough: under {@link #SHELF_TTL_MS} old. Not when saved "later than now":
     * the TV's clock was wrong. Pure.
     */
    static boolean shelfFresh(long savedAt, long now) {
        return savedAt <= now && now - savedAt < SHELF_TTL_MS;
    }

    /** Whether Home looks at its lists again; both on the clock that never jumps. Pure. */
    static boolean shelfDue(long askedAt, long now) {
        return now - askedAt >= SHELF_CHECK_MS;
    }

    /**
     * The first titles of a shelf list as Home cards; a saved copy when it's fresh ({@link #shelfFresh}) and not from
     * before a reload ({@link Reloads}), the last one when the add-on can't be reached. Empty when there's nothing at
     * all. With {@code network} false only the saved copy is read, however old (Home's first draw). On a background
     * thread when {@code network} is true.
     */
    static List<Nuvio.Item> shelfItems(Context c, HomeList h, boolean network) {
        String addonFp = h.key.substring(0, h.key.indexOf('|'));
        File f = shelfFile(c, h);
        String body = null;
        final int reload = RELOADS.count(addonFp); // before asking: see Reloads
        h.answered = f.exists() && fresh(f, addonFp);
        try {
            if (h.answered || !network && f.exists()) {
                body = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            }
        } catch (Throwable ignored) {}
        if (body == null && network) {
            h.answered = false;
            try {
                JSONArray a;
                try {
                    a = Stremio.catalogPage(h.base, h.catalog, h.genre, 0);
                    noteOk(h.base);
                } catch (Stremio.Failure fail) {
                    noteFailed(h.base, fail.getMessage(), f.exists()); // the copy saved last time stays on the shelf
                    throw fail;
                }
                JSONArray keep = new JSONArray();
                int first = 0; // all the titles on the first page: See all is offered when it held more than the shelf keeps (1.9.1)
                for (int i = 0; i < a.length(); i++) {
                    JSONObject o = a.optJSONObject(i);
                    if (o == null) continue;
                    first++;
                    if (keep.length() < SHELF_ITEMS) keep.put(o);
                }
                body = new JSONObject().put(SAVED_FIRST, first).put(SAVED_METAS, keep).toString();
                h.answered = true; // whether it can be saved or not (Codex's eighth review of 1.9.2)
                File tmp = new File(f.getPath() + "." + Thread.currentThread().getId() + ".tmp");
                try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(body.getBytes(StandardCharsets.UTF_8)); }
                RELOADS.save(tmp, f, addonFp, reload);
            } catch (Throwable e) {
                try { // an answer that couldn't be saved (no room) is shown all the same
                    if (body == null && f.exists()) body = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
                } catch (Throwable ignored) {}
            }
        }
        List<Nuvio.Item> out = new ArrayList<>();
        if (body == null) return out;
        try {
            JSONArray a = savedMetas(body, h);
            for (int i = 0; i < a.length() && out.size() < SHELF_ITEMS; i++) {
                Nuvio.Item it = shelfItem(a.optJSONObject(i), h);
                if (it != null) out.add(it);
            }
        } catch (Throwable ignored) {}
        return out;
    }

    /** Whether a list's saved copy can be shown without asking the add-on again. */
    private static boolean fresh(File f, String addonFp) {
        return RELOADS.current(f.getName(), addonFp) && shelfFresh(f.lastModified(), System.currentTimeMillis());
    }

    /** A list's saved copy: its titles ("metas") and, from 1.9.1 on, how many its first page held ("first"). */
    private static final String SAVED_METAS = "metas", SAVED_FIRST = "first";

    /** A list's saved copy. Starts with the add-on's fingerprint, so removing the add-on deletes it too (see remove). */
    private static File shelfFile(Context c, HomeList h) {
        String addonFp = h.key.substring(0, h.key.indexOf('|'));
        return new File(c.getCacheDir(), "addon_shelf_" + addonFp + "_" + PlaylistParser.fingerprint(h.key).substring(0, 12) + ".json");
    }

    /**
     * The titles in a saved copy, as the add-on sent them; notes in {@code h} how many its first page held
     * ({@link HomeList#firstPage}). A copy saved before 1.9.1 is the titles alone: that number isn't known then.
     */
    private static JSONArray savedMetas(String body, HomeList h) throws org.json.JSONException {
        if (!body.startsWith("{")) {
            h.firstPage = -1;
            return new JSONArray(body);
        }
        JSONObject o = new JSONObject(body);
        h.firstPage = o.optInt(SAVED_FIRST, -1);
        JSONArray a = o.optJSONArray(SAVED_METAS);
        return a == null ? new JSONArray() : a;
    }

    /**
     * See all's first paint (1.9.1): the list's saved copy as the add-on sent it, however old, without asking the
     * add-on; empty when there's none. Notes {@link HomeList#firstPage} too. Not on the main thread.
     */
    static JSONArray savedMetas(Context c, HomeList h) {
        try {
            File f = shelfFile(c, h);
            if (f.exists()) return savedMetas(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8), h);
        } catch (Throwable ignored) {}
        return new JSONArray();
    }

    private static final java.util.regex.Pattern IMDB_ID = java.util.regex.Pattern.compile("(tt\\d{1,12})(?::\\d{1,5}:\\d{1,5})?");
    private static final java.util.regex.Pattern TMDB_ID = java.util.regex.Pattern.compile("tmdb:(\\d{1,12})(?::\\d{1,5}:\\d{1,5})?");

    /** The IMDb id in an add-on's id: "tt123", or its series for an episode ("tt123:1:2"); else null. */
    static String imdbOf(String id) {
        if (id == null) return null;
        java.util.regex.Matcher m = IMDB_ID.matcher(id.trim());
        return m.matches() ? m.group(1) : null;
    }

    /**
     * A better full-screen picture than the title's own; null when there's none. TMDB's, for a Continue watching title
     * its app named exactly ({@link Nuvio.Item#wide}).
     * Else a wide backdrop for a title whose only picture is its portrait poster: list add-ons that give no background
     * (IMDb's are 182 pixels wide, blocky as a full-screen backdrop), and Watchlist titles saved from them.
     * Stremio's public backdrop for its IMDb id, a link that holds nothing but that id. Null when the title has a
     * wide picture already, or no IMDb id. Where metahub has none, Home shows the poster as before
     * (HomeActivity.showBackdrop).
     */
    static String wideBackdrop(Nuvio.Item it) {
        if (it == null) return null;
        if (it.wide != null) return it.wide;
        if (it.thumb != null && !it.thumb.isEmpty()) return null;
        if (it.poster != null && !it.poster.isEmpty() && !it.poster.equals(it.posterTall)) return null;
        String imdb = imdbOf(it.imdbId);
        return imdb == null ? null : "https://images.metahub.space/background/medium/" + imdb + "/img";
    }

    /** The TMDB id in an add-on's id: "tmdb:123", or its series for an episode ("tmdb:123:1:2"); else 0 (also for "tmdb:0"). */
    static long tmdbOf(String id) {
        if (id == null) return 0;
        java.util.regex.Matcher m = TMDB_ID.matcher(id.trim());
        if (!m.matches()) return 0;
        try {
            long n = Long.parseLong(m.group(1));
            return n > 0 ? n : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** One title of an add-on list as a Home card: opened by its IMDb id (or TMDB id) in Nuvio or Stremio. */
    static Nuvio.Item shelfItem(JSONObject o, HomeList h) {
        if (o == null) return null;
        String id = o.optString("imdb_id", "");
        if (imdbOf(id) == null) id = o.optString("id", "");
        String name = o.optString("name", "").trim();
        if (id.isEmpty() || name.isEmpty()) return null;
        Nuvio.Item it = new Nuvio.Item();
        it.pkg = U.NUVIO;
        String type = o.optString("type", h.catalog.type);
        it.type = "series".equals(type) || "tv".equals(type) ? "series" : "movie";
        // tt123 (IMDb) opens directly; tmdb:123 is a TMDB id; any other id (or a broken one) is the add-on's own,
        // so Details and the player app find the title by name instead
        String imdb = imdbOf(id);
        long tmdb = imdb == null ? tmdbOf(id) : 0;
        if (imdb != null) {
            it.imdbId = imdb;
        } else if (tmdb > 0) {
            it.tmdbId = tmdb;
            it.imdbId = "tmdb:" + tmdb;
        }
        it.title = name;
        it.desc = text(o, "description");
        String poster = url(o, "poster"), background = url(o, "background");
        it.posterTall = poster;
        it.poster = background != null ? background : poster;
        it.thumb = background;
        it.logo = url(o, "logo");
        String year = text(o, "releaseInfo");
        if (year != null && year.length() > 9) year = year.substring(0, 9);
        it.year = year;
        String r = text(o, "imdbRating");
        if (r != null) it.rating = "IMDb " + r;
        JSONArray g = o.optJSONArray("genres");
        if (g != null && g.length() > 0) {
            StringBuilder sb = new StringBuilder();
            for (int x = 0; x < Math.min(2, g.length()); x++) {
                String v = g.optString(x, "");
                if (v.isEmpty()) continue;
                if (sb.length() > 0) sb.append(", ");
                sb.append(v);
            }
            if (sb.length() > 0) it.genre = sb.toString();
        }
        it.channel = h.name;
        it.addonArt = true; // its picture links may hold the add-on user's key: see Watchlist.save
        return it;
    }

    private static String text(JSONObject o, String k) {
        Object v = o.opt(k);
        if (v == null || v == JSONObject.NULL) return null;
        String s = String.valueOf(v).trim();
        return s.isEmpty() || "null".equals(s) ? null : s;
    }

    private static String url(JSONObject o, String k) {
        String s = text(o, k);
        return s != null && (s.startsWith("https://") || s.startsWith("http://")) ? s : null;
    }

    /**
     * Picture hosts whose links hold nothing personal: Stremio's own (metahub) and the public picture services its
     * add-ons use (seen across the public add-ons in 2026-12). An add-on's own site isn't one: its links can hold
     * the add-on user's settings.
     */
    private static final String[] PUBLIC_ART = {
            "image.tmdb.org", "images.metahub.space", "episodes.metahub.space", "live.metahub.space", "m.media-amazon.com",
            "artworks.thetvdb.com", "assets.fanart.tv", "walter.trakt.tv", "media.kitsu.io", "images.justwatch.com",
            "resizing.flixster.com", "s4.anilist.co", "static.tvmaze.com", "upload.wikimedia.org"};

    /**
     * Whether a picture link from an add-on can be kept with a saved title. Others can carry the add-on user's
     * own key (rating posters: https://api.ratingposterdb.com/KEY/...), and the Watchlist goes along in backups.
     */
    static boolean publicArt(String url) {
        if (url == null || !url.startsWith("https://") || url.indexOf('?') >= 0 || url.indexOf('#') >= 0) return false;
        int end = url.indexOf('/', 8);
        // the host exactly: a login ("user@host"), a port or a backslash makes it another text. An '@' in the path is
        // part of the picture's name (IMDb's posters all have one)
        String host = (end < 0 ? url.substring(8) : url.substring(8, end)).toLowerCase(Locale.ROOT);
        for (String h : PUBLIC_ART) if (host.equals(h)) return true;
        return false;
    }
}
