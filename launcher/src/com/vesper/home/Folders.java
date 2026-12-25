package com.vesper.home;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Your Nuvio collections on Home (1.9.2, GitHub #21): the file Nuvio exports, read on the phone page. Every collection
 * is a shelf of its own, every folder a tile on it, and a tile opens a page with a row for each of the folder's lists.
 * Off until a file is added; the same for every profile on the TV, like the add-ons the lists come from.
 *
 * <p>Kept is only what Vesper shows, in a short form of its own. A picture's link can hold the maker's key, so like the
 * add-on links it's never logged and stays out of a backup made without secrets ({@link Backup}); without its add-ons a
 * folder has nothing to show anyway.
 */
final class Folders {
    private Folders() {}

    /** The collections as kept: {"x": folders left out, "s": [shelves]}. A secret (see {@link Backup}). */
    static final String P_FILE = "collections_v1";

    static final int MAX_SHELVES = 20, MAX_FOLDERS = 60, MAX_LISTS = 20;
    /** Longest title kept, link of a picture, and id of an add-on or list; a longer link or id is left out. */
    static final int MAX_TITLE = 60, MAX_LINK = 600, MAX_ID = 300;
    /** About the most characters kept in all: it's in memory while Home runs. */
    static final int MAX_KEPT = 200_000;
    /** The most commas and opening brackets in a file ({@link #tooMuch}); a real one with 210 folders has 18,500. */
    static final int MAX_MARKS = 100_000;
    /** The longest text kept is read back from, and taken from a backup: what {@link #write} makes stays well under it. */
    static final int MAX_RAW = 2_000_000;

    /** One list of a folder, as Nuvio names it: the add-on's own id, the list's type and id, and a genre (null: all). */
    static final class Source {
        final String addon, type, id, genre;

        Source(String addon, String type, String id, String genre) {
            this.addon = addon;
            this.type = type;
            this.id = id;
            this.genre = genre;
        }
    }

    static final class Folder {
        /** Its place: "shelf/folder", as {@link #folder} finds it again. */
        String key;
        String title;
        /** Its picture, and a wide one for behind the title; null: none. */
        String cover, back;
        final List<Source> lists = new ArrayList<>();
    }

    static final class Shelf {
        String title;
        final List<Folder> folders = new ArrayList<>();
    }

    /** What a file holds: the shelves to show, and how many folders can't be shown (yet). */
    static final class Kept {
        final List<Shelf> shelves = new ArrayList<>();
        int left;

        int folders() {
            int n = 0;
            for (Shelf s : shelves) n += s.folders.size();
            return n;
        }
    }

    /** The file isn't a Nuvio collections file, or holds nothing Vesper can show. The message is for the phone page. */
    static final class Bad extends Exception {
        Bad(String message) { super(message); }
    }

    // ------------------------------------------------------------------ reading Nuvio's file

    /**
     * Nuvio's own file: an array of collections, each with folders, each with "sources" (or, in an older file,
     * "catalogSources"). Lists from add-ons can be shown; those from anywhere else (TMDB) can't yet. A folder with none that
     * can is left out and counted, and so is one past the most Vesper keeps.
     */
    static Kept read(String file) throws Bad {
        if (tooMuch(file, MAX_MARKS)) throw new Bad(Tr.s(R.string.ps_col_bad));
        try {
            return shelves(new JSONArray(file));
        } catch (Bad b) {
            throw b;
        } catch (Throwable e) { // no array, one nested too deep, or too big for this TV's memory
            throw new Bad(Tr.s(R.string.ps_col_bad));
        }
    }

    /**
     * Far more in a text than any collections: each comma (Android reads a semicolon as one) and opening bracket can
     * become an object in memory, so a file of a few MB could fill it before anything is counted. Also counts those
     * inside texts: nothing written in a file can hide the others.
     */
    static boolean tooMuch(String s, int most) {
        int marks = 0;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if ((ch == ',' || ch == ';' || ch == '{' || ch == '[') && ++marks > most) return true;
        }
        return false;
    }

    private static Kept shelves(JSONArray all) throws Bad {
        // the same collection twice: the last one counts, in the first one's place, as in Nuvio
        Map<String, JSONObject> byId = new LinkedHashMap<>();
        for (int i = 0; i < all.length(); i++) {
            JSONObject c = all.optJSONObject(i);
            if (c == null || c.optJSONArray("folders") == null) continue;
            String id = text(c, "id");
            byId.put(id == null ? "#" + i : id, c);
        }
        if (byId.isEmpty()) throw new Bad(Tr.s(R.string.ps_col_bad));
        Kept out = new Kept();
        int kept = 0;
        for (JSONObject c : byId.values()) {
            JSONArray fs = c.optJSONArray("folders");
            Shelf s = new Shelf();
            s.title = title(c, null);
            String back = link(c, "backdropImageUrl");
            Set<String> seen = new HashSet<>();
            for (int i = 0; i < fs.length(); i++) {
                JSONObject o = fs.optJSONObject(i);
                if (o == null) continue;
                String id = text(o, "id");
                if (id != null && !seen.add(id)) continue; // the same folder again
                Folder f = new Folder();
                f.title = title(o, s.title);
                f.cover = link(o, "coverImageUrl");
                f.back = link(o, "heroBackdropUrl");
                if (f.back == null) f.back = back;
                sources(o, f.lists);
                int size = size(f);
                if (f.lists.isEmpty() || out.shelves.size() >= MAX_SHELVES || s.folders.size() >= MAX_FOLDERS || kept + size > MAX_KEPT) {
                    out.left++;
                    continue;
                }
                kept += size;
                s.folders.add(f);
            }
            if (!s.folders.isEmpty()) out.shelves.add(s);
        }
        if (out.shelves.isEmpty()) throw new Bad(Tr.s(R.string.ps_col_none));
        return out;
    }

    /** A folder's lists that Vesper can show, each once. */
    private static void sources(JSONObject folder, List<Source> out) {
        JSONArray a = folder.optJSONArray("sources");
        if (a == null || a.length() == 0) a = folder.optJSONArray("catalogSources"); // an older file: add-on lists only
        if (a == null) return;
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < a.length() && out.size() < MAX_LISTS; i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            String from = text(o, "provider");
            if (from != null && !"addon".equalsIgnoreCase(from)) continue; // TMDB, or a site that keeps lists
            Source s = new Source(id(o, "addonId"), id(o, "type"), id(o, "catalogId"), genre(text(o, "genre")));
            if (s.addon == null || s.id == null || !shows(s.type)) continue;
            if (seen.add(s.addon + "\n" + s.type + "\n" + s.id + "\n" + s.genre)) out.add(s);
        }
    }

    /** Films, series and an add-on's own kinds of them; channels are for the TV guide. */
    static boolean shows(String type) {
        return type != null && !"tv".equals(type) && !"channel".equals(type) && !"events".equals(type);
    }

    /** Nuvio writes "None" for a list that isn't narrowed to a genre. */
    static String genre(String g) {
        return g == null || g.length() > MAX_ID || "none".equalsIgnoreCase(g) ? null : g;
    }

    private static String title(JSONObject o, String instead) {
        String t = text(o, "title");
        if (t == null) return instead == null ? Tr.s(R.string.ps_col_title) : instead;
        t = t.replaceAll("\\s+", " ");
        return t.length() <= MAX_TITLE ? t : t.substring(0, t.offsetByCodePoints(0, t.codePointCount(0, MAX_TITLE - 1))).trim() + "\u2026";
    }

    /** A text that's there and isn't empty, else null. Only a real text: Android's own reader makes "null" of none. */
    private static String text(JSONObject o, String k) {
        Object v = o.opt(k);
        String s = v instanceof String ? ((String) v).trim() : "";
        return s.isEmpty() ? null : s;
    }

    private static String id(JSONObject o, String k) {
        String s = text(o, k);
        return s == null || s.length() > MAX_ID ? null : s;
    }

    /** A picture on the web; nothing else is ever opened from the file. */
    private static String link(JSONObject o, String k) {
        String s = text(o, k);
        if (s == null || s.length() > MAX_LINK) return null;
        String low = s.toLowerCase(java.util.Locale.ROOT);
        return low.startsWith("https://") || low.startsWith("http://") ? s : null;
    }

    private static int size(Folder f) {
        int n = 40 + f.title.length() + (f.cover == null ? 0 : f.cover.length()) + (f.back == null ? 0 : f.back.length());
        for (Source s : f.lists) n += 40 + s.addon.length() + s.type.length() + s.id.length() + (s.genre == null ? 0 : s.genre.length());
        return n;
    }

    // ------------------------------------------------------------------ keeping it

    /** Reads the file and puts it in place of the one before; nothing changes when it's no good. */
    static Kept save(Context c, String file) throws Bad {
        Kept s = read(file);
        U.prefs(c).edit().putString(P_FILE, write(s)).apply();
        return s;
    }

    static void remove(Context c) {
        U.prefs(c).edit().remove(P_FILE).apply();
    }

    static String write(Kept set) {
        try {
            JSONArray shelves = new JSONArray();
            for (Shelf s : set.shelves) {
                JSONArray folders = new JSONArray();
                for (Folder f : s.folders) {
                    JSONArray lists = new JSONArray();
                    for (Source l : f.lists) {
                        lists.put(new JSONObject().put("a", l.addon).put("t", l.type).put("i", l.id).put("g", l.genre)); // null: left out
                    }
                    folders.put(new JSONObject().put("t", f.title).put("c", f.cover).put("b", f.back).put("l", lists));
                }
                shelves.put(new JSONObject().put("t", s.title).put("f", folders));
            }
            return new JSONObject().put("x", set.left).put("s", shelves).toString();
        } catch (org.json.JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /** What's kept, read back: with the same limits, as a restored backup may have been changed by hand. Never null. */
    static Kept parse(String kept) {
        Kept out = new Kept();
        if (kept == null || kept.isEmpty() || kept.length() > MAX_RAW || tooMuch(kept, 2 * MAX_MARKS)) return out;
        try {
            int all = 0;
            JSONObject root = new JSONObject(kept);
            out.left = Math.max(0, root.optInt("x", 0));
            JSONArray shelves = root.optJSONArray("s");
            for (int i = 0; shelves != null && i < shelves.length() && out.shelves.size() < MAX_SHELVES; i++) {
                JSONObject so = shelves.optJSONObject(i);
                JSONArray fs = so == null ? null : so.optJSONArray("f");
                if (fs == null) continue;
                Shelf s = new Shelf();
                s.title = keptTitle(so);
                for (int k = 0; k < fs.length() && s.folders.size() < MAX_FOLDERS; k++) {
                    JSONObject fo = fs.optJSONObject(k);
                    JSONArray ls = fo == null ? null : fo.optJSONArray("l");
                    Folder f = new Folder();
                    for (int n = 0; ls != null && n < ls.length() && f.lists.size() < MAX_LISTS; n++) {
                        JSONObject l = ls.optJSONObject(n);
                        if (l == null) continue;
                        Source src = new Source(id(l, "a"), id(l, "t"), id(l, "i"), genre(text(l, "g")));
                        if (src.addon != null && src.id != null && shows(src.type)) f.lists.add(src);
                    }
                    if (f.lists.isEmpty()) continue;
                    f.title = keptTitle(fo);
                    f.cover = link(fo, "c");
                    f.back = link(fo, "b");
                    int size = size(f);
                    if (all + size > MAX_KEPT) {
                        out.left++;
                        continue;
                    }
                    all += size;
                    f.key = out.shelves.size() + "/" + s.folders.size();
                    s.folders.add(f);
                }
                if (!s.folders.isEmpty()) out.shelves.add(s);
            }
        } catch (Throwable e) { // damaged: no collections, rather than half of them
            return new Kept();
        }
        return out;
    }

    private static String keptTitle(JSONObject o) {
        String t = text(o, "t");
        return t == null ? "" : t.length() <= MAX_TITLE ? t : t.substring(0, MAX_TITLE);
    }

    private static final Object LOCK = new Object();
    private static String lastRaw;
    private static Kept last;

    static boolean any(Context c) {
        return !U.prefs(c).getString(P_FILE, "").isEmpty();
    }

    /** The collections on this TV; read once, then in memory. Never null. */
    static Kept load(Context c) {
        SharedPreferences p = U.prefs(c);
        String raw = p.getString(P_FILE, "");
        synchronized (LOCK) {
            if (last == null || !raw.equals(lastRaw)) {
                last = parse(raw);
                lastRaw = raw;
            }
            return last;
        }
    }

    /** The folder at {@code key} ({@link Folder#key}) and its shelf's title, or null when it's gone. */
    static Folder folder(Context c, String key) {
        for (Shelf s : load(c).shelves) for (Folder f : s.folders) if (f.key.equals(key)) return f;
        return null;
    }

    static String shelfOf(Context c, Folder of) {
        for (Shelf s : load(c).shelves) if (s.folders.contains(of)) return s.title;
        return "";
    }

    /** "5 collections, 55 folders. 3 folders can't be shown yet: …" for the phone page; "" without any. */
    static String state(Kept s) {
        if (s.shelves.isEmpty()) return "";
        String t = Tr.s(R.string.ps_col_state, Tr.n(R.plurals.ps_col_shelves, s.shelves.size()), Tr.n(R.plurals.ps_col_folders, s.folders()));
        return s.left == 0 ? t : t + " " + Tr.n(R.plurals.ps_col_left, s.left);
    }

    // ------------------------------------------------------------------ which add-on has a folder's list

    /**
     * Which of the add-ons here a list comes from: {@code all} their manifests in order (null: not read yet). The one
     * the file names, when it has the list. When that one is here without it: another one that has it, or else the named
     * one anyway (an add-on can leave a list out of what it offers for Home and still answer for it). -1: the one the
     * file names isn't here; then it's said, as Nuvio does. Another's list of the same name can hold other films.
     */
    static int from(List<Stremio.Manifest> all, Source s) {
        int named = -1, other = -1;
        for (int i = 0; i < all.size(); i++) {
            Stremio.Manifest m = all.get(i);
            if (m == null) continue;
            boolean has = catalog(m, s) != null;
            if (m.id.equals(s.addon)) {
                if (has) return i;
                if (named < 0) named = i;
            } else if (has && other < 0) other = i;
        }
        return named < 0 ? -1 : other >= 0 ? other : named;
    }

    /** The add-ons not read on this TV yet (after a restore): a folder's list may be one of theirs. Not on the main thread. */
    static List<Addons.Addon> unread(Context c) {
        List<Addons.Addon> out = new ArrayList<>();
        for (Addons.Addon a : Addons.list(c)) if (Addons.manifest(c, a) == null) out.add(a);
        return out;
    }

    /**
     * Whether the add-on the file names is here with this list, and none before it is still to be read: that one may be
     * the same add-on, set up another way, and {@link #from} takes the first. Until then, what {@link #from} picks is
     * only second best (Codex's seventh, eighth and ninth review of 1.9.2).
     */
    static boolean sure(Context c, Source s) {
        for (Addons.Addon a : Addons.list(c)) {
            Stremio.Manifest m = Addons.manifest(c, a);
            if (m == null) return false;
            if (m.id.equals(s.addon) && catalog(m, s) != null) return true;
        }
        return false;
    }

    static Stremio.Catalog catalog(Stremio.Manifest m, Source s) {
        for (Stremio.Catalog c : m.catalogs) if (c.type.equals(s.type) && c.id.equals(s.id)) return c;
        return null;
    }

    /** A folder's list with the add-on that has it, ready to ask; null when that add-on isn't here. Not on the main thread. */
    static Addons.HomeList list(Context c, Source s) {
        List<Addons.Addon> addons = Addons.list(c);
        List<Stremio.Manifest> all = new ArrayList<>();
        for (Addons.Addon a : addons) all.add(Addons.manifest(c, a));
        int at = from(all, s);
        if (at < 0) return null;
        Stremio.Catalog cat = catalog(all.get(at), s);
        if (cat == null) { // not among the lists it offers: asked for by name, one page
            cat = new Stremio.Catalog();
            cat.type = s.type;
            cat.id = s.id;
        }
        return Addons.folderList(addons.get(at), cat, s.genre);
    }

    /** The folder's list with this {@link Addons.HomeList#key}: See all of its row. Null: gone. Not on the main thread. */
    static Addons.HomeList list(Context c, String folderKey, String listKey) {
        Folder f = folder(c, folderKey);
        if (f != null) for (Source s : f.lists) {
            Addons.HomeList h = list(c, s);
            if (h != null && h.key.equals(listKey)) return h;
        }
        return null;
    }
}
