package com.vesper.home;

import android.content.Context;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Lightweight personal Watchlist persisted in Vesper preferences (triggers live Home shelf refresh). */
final class Watchlist {
    static final String PREF_KEY = "watchlist_v1";

    private Watchlist() {}

    static List<Nuvio.Item> load(Context c) {
        List<Nuvio.Item> out = new ArrayList<>();
        try {
            String raw = U.prefs(c).getString(PREF_KEY, "");
            if (TextUtils.isEmpty(raw)) return out;
            JSONArray a = new JSONArray(raw);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                Nuvio.Item it = new Nuvio.Item();
                it.pkg = U.NUVIO;
                it.tmdbId = o.optLong("id");
                it.type = o.optString("type", "movie");
                it.imdbId = o.optString("imdb", "tmdb:" + it.tmdbId);
                it.title = o.optString("title", "");
                it.year = o.optString("year", null);
                it.rating = o.optString("rating", null);
                it.genre = o.optString("genre", null);
                it.desc = o.optString("desc", null);
                it.poster = o.optString("poster", null);
                it.thumb = o.optString("thumb", null);
                it.posterTall = o.optString("tall", null);
                it.logo = o.optString("logo", null);
                if (!TextUtils.isEmpty(it.title)) out.add(it);
            }
        } catch (Throwable ignored) {}
        return out;
    }

    static boolean contains(Context c, Nuvio.Item it) {
        if (it == null) return false;
        String k = itemId(it);
        for (Nuvio.Item x : load(c)) if (k.equals(itemId(x))) return true;
        return false;
    }

    /** Adds or removes an item from the Watchlist; returns true if it is now saved. */
    static boolean toggle(Context c, Nuvio.Item it) {
        if (it == null || TextUtils.isEmpty(it.title)) return false;
        List<Nuvio.Item> list = load(c);
        String k = itemId(it);
        boolean removed = false;
        for (int i = list.size() - 1; i >= 0; i--) {
            if (k.equals(itemId(list.get(i)))) {
                list.remove(i);
                removed = true;
            }
        }
        if (!removed) {
            list.add(0, it);
            while (list.size() > 40) list.remove(list.size() - 1);
        }
        save(c, list);
        return !removed;
    }

    static void remove(Context c, Nuvio.Item it) {
        if (it == null) return;
        List<Nuvio.Item> list = load(c);
        String k = itemId(it);
        boolean changed = false;
        for (int i = list.size() - 1; i >= 0; i--) {
            if (k.equals(itemId(list.get(i)))) { list.remove(i); changed = true; }
        }
        if (changed) save(c, list);
    }

    private static void save(Context c, List<Nuvio.Item> list) {
        try {
            JSONArray a = new JSONArray();
            for (Nuvio.Item it : list) {
                JSONObject o = new JSONObject();
                o.put("id", it.tmdbId > 0 ? it.tmdbId : it.matchId);
                o.put("type", !TextUtils.isEmpty(it.type) ? it.type : ("tv".equals(it.matchType) ? "series" : "movie"));
                if (!TextUtils.isEmpty(it.imdbId)) o.put("imdb", it.imdbId);
                o.put("title", it.title);
                if (!TextUtils.isEmpty(it.year)) o.put("year", it.year);
                if (!TextUtils.isEmpty(it.rating)) o.put("rating", it.rating);
                if (!TextUtils.isEmpty(it.genre)) o.put("genre", it.genre);
                if (!TextUtils.isEmpty(it.desc)) o.put("desc", it.desc);
                if (!TextUtils.isEmpty(it.poster)) o.put("poster", it.poster);
                if (!TextUtils.isEmpty(it.thumb)) o.put("thumb", it.thumb);
                if (!TextUtils.isEmpty(it.posterTall)) o.put("tall", it.posterTall);
                if (!TextUtils.isEmpty(it.logo)) o.put("logo", it.logo);
                a.put(o);
            }
            U.prefs(c).edit().putString(PREF_KEY, a.toString()).apply();
        } catch (Throwable ignored) {}
    }

    private static String itemId(Nuvio.Item it) {
        long tid = it.tmdbId > 0 ? it.tmdbId : it.matchId;
        if (tid > 0) {
            String t = !TextUtils.isEmpty(it.type) ? it.type : ("tv".equals(it.matchType) ? "series" : "movie");
            return t + ":" + tid;
        }
        return "t:" + (it.title == null ? "" : it.title.trim().toLowerCase(java.util.Locale.ROOT));
    }
}
