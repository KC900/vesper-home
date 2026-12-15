package com.vesper.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

/**
 * On-device "For you" recommendations shelf built from TMDB recommendations for the user's
 * Watchlist ("liked") and Continue watching ("watched") titles. Pure ranking lives in {@link Rank}
 * so it can be unit-tested on the host JVM without Android or org.json stubs.
 */
final class ForYou {
    static final long CACHE_TTL_MS = 24L * 3600_000L;
    static final int MAX_ITEMS = 16;
    static final int MIN_ITEMS = 4;

    static final class Seed {
        final String type; // "movie" or "series"
        final long id;
        final String title;
        final boolean liked;
        final boolean kids;

        Seed(String type, long id, String title, boolean liked, boolean kids) {
            this.type = "series".equals(type) || "tv".equals(type) ? "series" : "movie";
            this.id = id;
            this.title = title == null ? "" : title.trim();
            this.liked = liked;
            this.kids = kids;
        }

        String key() { return type + ":" + id; }
        String apiType() { return "series".equals(type) ? "tv" : "movie"; }
    }

    static final class Cand {
        final String key;
        final long id;
        final String type; // "movie" or "series"
        String title, origTitle, poster, thumb, posterTall, overview, date, year, rating, genre;
        double vote;
        int voteCount;
        int[] genres;
        final List<Integer> seedIdx = new ArrayList<>();
        final List<Integer> seedRank = new ArrayList<>();
        String reason;
        double score;
        int bestSeedIdx = -1;

        Cand(String type, long id) {
            this.type = "series".equals(type) || "tv".equals(type) ? "series" : "movie";
            this.id = id;
            this.key = this.type + ":" + id;
        }
    }

    static final class HiddenEntry {
        final String key;
        final long at;
        final String title;

        HiddenEntry(String key, long at, String title) {
            this.key = key;
            this.at = at;
            this.title = title == null ? "" : title.trim();
        }
    }

    static final class Result {
        final List<Nuvio.Item> items = new ArrayList<>();
        String sig = "";
        long dayIndex;
    }

    /** Pure ranking, filtering, and hidden-list helpers (zero Android / org.json dependencies). */
    static final class Rank {
        private Rank() {}

        static boolean isKidsCandidate(int[] genres) {
            if (genres == null || genres.length == 0) return false;
            boolean hasKids = false, hasAnim = false, hasFamily = false;
            for (int g : genres) {
                if (g == 10762) hasKids = true;
                else if (g == 16) hasAnim = true;
                else if (g == 10751) hasFamily = true;
            }
            return hasKids || (hasAnim && hasFamily);
        }

        static double dailyJitter(String key, long dayIndex) {
            String s = (key == null ? "" : key) + "|" + dayIndex;
            long h = 1125899906842597L;
            for (int i = 0; i < s.length(); i++) h = 31L * h + s.charAt(i);
            long mod = Math.floorMod(h, 1000L);
            return (mod / 1000.0) * 0.08;
        }

        static String signature(List<Seed> seeds, String lang, String hiddenRaw, long dayIndex) {
            List<String> keys = new ArrayList<>();
            if (seeds != null) {
                for (Seed s : seeds) keys.add(s.key() + (s.liked ? ":L" : ":W"));
            }
            Collections.sort(keys);
            StringBuilder sb = new StringBuilder();
            for (String k : keys) sb.append(k).append(',');
            sb.append('|').append(lang == null ? "" : lang)
              .append('|').append(dayIndex)
              .append('|').append(hiddenRaw == null ? "" : hiddenRaw);
            long h = 1469598103934665603L;
            for (int i = 0; i < sb.length(); i++) {
                h ^= sb.charAt(i);
                h *= 1099511628211L;
            }
            return Long.toHexString(h) + ":" + dayIndex;
        }

        static Map<String, HiddenEntry> parseHidden(String raw) {
            Map<String, HiddenEntry> out = new LinkedHashMap<>();
            if (raw == null || raw.isEmpty()) return out;
            for (String line : raw.split("\n")) {
                int eq = line.indexOf('=');
                if (eq <= 0) continue;
                String k = line.substring(0, eq).trim();
                if (k.isEmpty()) continue;
                String val = line.substring(eq + 1);
                int bar = val.indexOf('|');
                String tsStr = bar >= 0 ? val.substring(0, bar).trim() : val.trim();
                String title = bar >= 0 ? val.substring(bar + 1).trim() : "";
                try {
                    long at = Long.parseLong(tsStr);
                    out.put(k, new HiddenEntry(k, at, title));
                } catch (Throwable ignored) {}
            }
            return out;
        }

        static String formatHidden(Map<String, HiddenEntry> map) {
            if (map == null || map.isEmpty()) return "";
            List<HiddenEntry> list = new ArrayList<>(map.values());
            Collections.sort(list, (a, b) -> Long.compare(b.at, a.at));
            StringBuilder sb = new StringBuilder();
            int n = Math.min(200, list.size());
            for (int i = 0; i < n; i++) {
                HiddenEntry e = list.get(i);
                if (i > 0) sb.append('\n');
                String cleanTitle = e.title.replace('\n', ' ').replace('\r', ' ');
                sb.append(e.key).append('=').append(e.at);
                if (!cleanTitle.isEmpty()) sb.append('|').append(cleanTitle);
            }
            return sb.toString();
        }

        static List<Cand> select(List<Seed> seeds, List<Cand> candidates,
                                 Set<String> excludeKeys, Set<String> excludeTitles,
                                 long dayIndex, String todayIso, int currentYear) {
            List<Cand> out = new ArrayList<>();
            if (seeds == null || seeds.isEmpty() || candidates == null || candidates.isEmpty()) return out;

            int kidsSeeds = 0;
            for (Seed s : seeds) if (s.kids) kidsSeeds++;
            boolean allowKids = kidsSeeds * 2 >= seeds.size();

            List<Cand> eligible = new ArrayList<>();
            for (Cand c : candidates) {
                if (c == null || c.id <= 0) continue;
                if (excludeKeys != null && excludeKeys.contains(c.key)) continue;
                if (excludeTitles != null) {
                    if (c.title != null && excludeTitles.contains(c.title.trim().toLowerCase(Locale.ROOT))) continue;
                    if (c.origTitle != null && !c.origTitle.trim().isEmpty()
                            && excludeTitles.contains(c.origTitle.trim().toLowerCase(Locale.ROOT))) continue;
                }
                if (c.poster == null || c.poster.isEmpty()) continue;
                if (c.voteCount < 50 || c.vote < 6.0) continue;
                if (todayIso != null && c.date != null && c.date.length() >= 10 && c.date.compareTo(todayIso) > 0) continue;
                if (!allowKids && isKidsCandidate(c.genres)) continue;

                double base = 0.0;
                double bestContrib = -1.0;
                int bestSeed = -1;
                for (int i = 0; i < c.seedIdx.size(); i++) {
                    int sIdx = c.seedIdx.get(i);
                    if (sIdx < 0 || sIdx >= seeds.size()) continue;
                    Seed s = seeds.get(sIdx);
                    int rank = i < c.seedRank.size() ? c.seedRank.get(i) : 19;
                    double w = s.liked ? 1.0 : 0.8;
                    double pos = Math.max(0.05, 1.0 - (Math.max(0, rank) / 20.0));
                    double contrib = w * pos;
                    base += contrib;
                    if (contrib > bestContrib) {
                        bestContrib = contrib;
                        bestSeed = sIdx;
                    }
                }
                if (bestSeed < 0) continue;
                double quality = 0.15 * Math.max(0.0, c.vote - 6.0);
                double recency = 0.0;
                if (c.year != null && c.year.length() >= 4) {
                    try {
                        int y = Integer.parseInt(c.year.substring(0, 4));
                        if (y >= currentYear - 1 && y <= currentYear) recency = 0.10;
                    } catch (Throwable ignored) {}
                }
                c.score = base + quality + recency + dailyJitter(c.key, dayIndex);
                c.bestSeedIdx = bestSeed;
                Seed win = seeds.get(bestSeed);
                c.reason = win.liked ? Tr.s(R.string.fy_because_liked, win.title) : Tr.s(R.string.st_because_watched, win.title);
                eligible.add(c);
            }

            Collections.sort(eligible, (a, b) -> Double.compare(b.score, a.score));

            // Diversity: at most 3 titles per strongest seed in primary order; overflow follows in score order.
            Map<Integer, Integer> perSeed = new HashMap<>();
            List<Cand> primary = new ArrayList<>();
            List<Cand> overflow = new ArrayList<>();
            for (Cand c : eligible) {
                int used = perSeed.containsKey(c.bestSeedIdx) ? perSeed.get(c.bestSeedIdx) : 0;
                if (used < 3) {
                    perSeed.put(c.bestSeedIdx, used + 1);
                    primary.add(c);
                } else {
                    overflow.add(c);
                }
            }
            for (Cand c : primary) {
                if (out.size() >= MAX_ITEMS) break;
                out.add(c);
            }
            for (Cand c : overflow) {
                if (out.size() >= MAX_ITEMS) break;
                out.add(c);
            }
            return out;
        }
    }

    private ForYou() {}

    static long currentDayIndex() {
        long now = System.currentTimeMillis();
        return Streaming.Spot.batch(now, TimeZone.getDefault().getOffset(now), 1440);
    }

    static String itemKey(Nuvio.Item it) {
        if (it == null) return "";
        long id = it.tmdbId > 0 ? it.tmdbId : it.matchId;
        if (id <= 0) return "";
        return HomeActivity.mediaType(it) + ":" + id;
    }

    static void hide(Context c, Nuvio.Item it) {
        if (c == null || it == null) return;
        String k = itemKey(it);
        if (k.isEmpty()) return;
        SharedPreferences p = U.prefs(c);
        Map<String, HiddenEntry> map = Rank.parseHidden(p.getString(U.P_FY_HIDDEN, ""));
        map.put(k, new HiddenEntry(k, System.currentTimeMillis(), it.title));
        p.edit().putString(U.P_FY_HIDDEN, Rank.formatHidden(map)).apply();
    }

    static int hiddenCount(Context c) {
        return Rank.parseHidden(U.prefs(c).getString(U.P_FY_HIDDEN, "")).size();
    }

    static void clearHidden(Context c) {
        U.prefs(c).edit().remove(U.P_FY_HIDDEN).apply();
    }

    /** Loads the last cached "For you" list synchronously so Home can draw immediately on startup. */
    static Result loadCached(Context c) {
        Result r = new Result();
        SharedPreferences p = U.prefs(c);
        if (!p.getBoolean(U.P_FY_ON, true)) return r;
        String raw = p.getString(U.P_FY_CACHE, "");
        if (TextUtils.isEmpty(raw)) return r;
        try {
            JSONObject root = new JSONObject(raw);
            r.sig = root.optString("sig", "");
            r.dayIndex = root.optLong("day", 0L);
            JSONArray arr = root.optJSONArray("items");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    Nuvio.Item it = new Nuvio.Item();
                    it.pkg = U.NUVIO;
                    it.tmdbId = o.optLong("id");
                    it.type = o.optString("type", "movie");
                    it.imdbId = "tmdb:" + it.tmdbId;
                    it.title = o.optString("title", "");
                    it.origTitle = o.optString("orig", null);
                    it.year = o.optString("year", null);
                    it.poster = o.optString("poster", null);
                    it.thumb = o.optString("thumb", null);
                    it.posterTall = o.optString("tall", null);
                    it.rating = o.optString("rating", null);
                    it.genre = o.optString("genre", null);
                    it.vote = (float) o.optDouble("vote", 0);
                    it.channel = o.optString("channel", "For you");
                    if (it.tmdbId > 0 && !TextUtils.isEmpty(it.title)) r.items.add(it);
                }
            }
        } catch (Throwable ignored) {}
        return r;
    }

    private static void saveCached(Context c, Result r) {
        try {
            JSONArray arr = new JSONArray();
            for (Nuvio.Item it : r.items) {
                JSONObject o = new JSONObject();
                o.put("id", it.tmdbId);
                o.put("type", it.type);
                o.put("title", it.title);
                if (!TextUtils.isEmpty(it.origTitle)) o.put("orig", it.origTitle);
                if (!TextUtils.isEmpty(it.year)) o.put("year", it.year);
                if (!TextUtils.isEmpty(it.poster)) o.put("poster", it.poster);
                if (!TextUtils.isEmpty(it.thumb)) o.put("thumb", it.thumb);
                if (!TextUtils.isEmpty(it.posterTall)) o.put("tall", it.posterTall);
                if (!TextUtils.isEmpty(it.rating)) o.put("rating", it.rating);
                if (!TextUtils.isEmpty(it.genre)) o.put("genre", it.genre);
                if (it.vote > 0) o.put("vote", it.vote);
                if (!TextUtils.isEmpty(it.channel)) o.put("channel", it.channel);
                arr.put(o);
            }
            JSONObject root = new JSONObject();
            root.put("sig", r.sig);
            root.put("day", r.dayIndex);
            root.put("at", System.currentTimeMillis());
            root.put("items", arr);
            U.prefs(c).edit().putString(U.P_FY_CACHE, root.toString()).apply();
        } catch (Throwable ignored) {}
    }

    /** True only when the active profile identity still matches the one captured before queuing work. */
    static boolean sameProfile(int expectedRev, String expectedId, int currentRev, String currentId) {
        if (expectedRev != currentRev) return false;
        if (expectedId == null || expectedId.isEmpty()) return true;
        return expectedId.equals(currentId);
    }

    /** Background-thread builder for the "For you" row. */
    static Result build(Context c, List<Nuvio.Item> cw, List<Nuvio.Item> watchlist) {
        int rev;
        String id;
        synchronized (Profiles.class) {
            rev = Profiles.revision(c);
            id = Profiles.activeId(c);
        }
        return build(c, cw, watchlist, rev, id);
    }

    /** Background-thread builder validated against the profile identity captured before the job was queued. */
    static Result build(Context c, List<Nuvio.Item> cw, List<Nuvio.Item> watchlist,
                        int expectedProfileRev, String expectedProfileId) {
        Result empty = new Result();
        SharedPreferences p = U.prefs(c);
        final boolean fyOn;
        final String lang;
        final String hiddenRaw;
        final String cachedRaw;
        synchronized (Profiles.class) {
            if (!sameProfile(expectedProfileRev, expectedProfileId, Profiles.revision(c), Profiles.activeId(c))) {
                return empty;
            }
            fyOn = p.getBoolean(U.P_FY_ON, true);
            lang = Streaming.contentLanguage(c);
            hiddenRaw = p.getString(U.P_FY_HIDDEN, "");
            cachedRaw = p.getString(U.P_FY_CACHE, "");
        }
        if (!fyOn) return empty;
        String k = Streaming.tmdbKey(c);
        if (TextUtils.isEmpty(k)) return empty;

        List<Seed> seeds = new ArrayList<>();
        Set<String> seedKeys = new HashSet<>();
        Set<String> excludeKeys = new HashSet<>();
        Set<String> excludeTitles = new HashSet<>();

        if (watchlist != null) {
            int wlCount = 0;
            for (Nuvio.Item it : watchlist) {
                String ik = itemKey(it);
                if (!ik.isEmpty()) excludeKeys.add(ik);
                if (!TextUtils.isEmpty(it.title)) excludeTitles.add(it.title.trim().toLowerCase(Locale.ROOT));
                if (!TextUtils.isEmpty(it.origTitle)) excludeTitles.add(it.origTitle.trim().toLowerCase(Locale.ROOT));
                if (wlCount < 6 && it.tmdbId > 0 && seeds.size() < 8 && seedKeys.add(ik)) {
                    seeds.add(new Seed(HomeActivity.mediaType(it), it.tmdbId, it.title, true, it.kids));
                    wlCount++;
                }
            }
        }
        if (cw != null) {
            int cwCount = 0;
            for (Nuvio.Item it : cw) {
                String ik = itemKey(it);
                if (!ik.isEmpty()) excludeKeys.add(ik);
                if (!TextUtils.isEmpty(it.title)) excludeTitles.add(it.title.trim().toLowerCase(Locale.ROOT));
                if (!TextUtils.isEmpty(it.origTitle)) excludeTitles.add(it.origTitle.trim().toLowerCase(Locale.ROOT));
                long id = it.tmdbId > 0 ? it.tmdbId : it.matchId;
                if (cwCount < 4 && id > 0 && !it.kids && seeds.size() < 8 && seedKeys.add(ik)) {
                    seeds.add(new Seed(HomeActivity.mediaType(it), id, it.title, false, false));
                    cwCount++;
                }
            }
        }
        if (seeds.isEmpty()) {
            synchronized (Profiles.class) {
                if (sameProfile(expectedProfileRev, expectedProfileId, Profiles.revision(c), Profiles.activeId(c))) {
                    p.edit().remove(U.P_FY_CACHE).apply();
                }
            }
            return empty;
        }

        long dayIndex = currentDayIndex();
        String sig = Rank.signature(seeds, lang, hiddenRaw, dayIndex);

        // Return saved result immediately if signature matches and cache is under 24h old.
        if (!TextUtils.isEmpty(cachedRaw)) {
            try {
                JSONObject cr = new JSONObject(cachedRaw);
                if (sig.equals(cr.optString("sig", ""))
                        && System.currentTimeMillis() - cr.optLong("at", 0L) < CACHE_TTL_MS) {
                    synchronized (Profiles.class) {
                        if (!sameProfile(expectedProfileRev, expectedProfileId, Profiles.revision(c), Profiles.activeId(c))) {
                            return empty;
                        }
                        return loadCached(c);
                    }
                }
            } catch (Throwable ignored) {}
        }

        Map<String, HiddenEntry> hiddenMap = Rank.parseHidden(hiddenRaw);
        excludeKeys.addAll(hiddenMap.keySet());

        String[] recUrls = new String[seeds.size()];
        for (int i = 0; i < seeds.size(); i++) {
            Seed s = seeds.get(i);
            recUrls[i] = "https://api.themoviedb.org/3/" + s.apiType() + "/" + s.id
                    + "/recommendations?api_key=" + k + "&language=" + lang + "&page=1";
        }
        JSONArray[] recRes = Streaming.cachedGetAll(c, recUrls, "results", CACHE_TTL_MS);

        // Thin-seed fallback: if recommendations returned <5 items, also fetch /similar.
        String[] simUrls = new String[seeds.size()];
        boolean needSim = false;
        for (int i = 0; i < seeds.size(); i++) {
            if (recRes[i] == null || recRes[i].length() < 5) {
                Seed s = seeds.get(i);
                simUrls[i] = "https://api.themoviedb.org/3/" + s.apiType() + "/" + s.id
                        + "/similar?api_key=" + k + "&language=" + lang + "&page=1";
                needSim = true;
            }
        }
        JSONArray[] simRes = needSim ? Streaming.cachedGetAll(c, simUrls, "results", CACHE_TTL_MS) : null;

        Map<String, Cand> byKey = new LinkedHashMap<>();
        for (int i = 0; i < seeds.size(); i++) {
            String fallbackType = seeds.get(i).type;
            ingestArray(byKey, recRes[i], fallbackType, i, 0);
            if (simRes != null && simRes[i] != null) {
                int baseRank = recRes[i] == null ? 0 : recRes[i].length();
                ingestArray(byKey, simRes[i], fallbackType, i, baseRank);
            }
        }

        SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
        Date now = new Date();
        String todayIso = iso.format(now);
        int currentYear = Integer.parseInt(todayIso.substring(0, 4));

        List<Cand> winners = Rank.select(seeds, new ArrayList<>(byKey.values()),
                excludeKeys, excludeTitles, dayIndex, todayIso, currentYear);

        Result out = new Result();
        out.sig = sig;
        out.dayIndex = dayIndex;
        if (winners.size() >= MIN_ITEMS) {
            for (Cand w : winners) {
                Nuvio.Item it = new Nuvio.Item();
                it.pkg = U.NUVIO;
                it.type = w.type;
                it.tmdbId = w.id;
                it.imdbId = "tmdb:" + w.id;
                it.title = w.title;
                it.origTitle = w.origTitle;
                it.desc = w.overview;
                it.poster = w.poster;
                it.thumb = w.thumb;
                it.posterTall = w.posterTall;
                it.year = w.year;
                it.vote = (float) w.vote;
                it.rating = w.rating;
                it.genre = w.genre;
                it.channel = w.reason;
                out.items.add(it);
            }
        }
        // Only into the profile this was built for. A switch (or restore) while queued or while TMDB answered would
        // otherwise put these picks into the next profile's cache; switches and restores hold the Profiles lock.
        synchronized (Profiles.class) {
            if (sameProfile(expectedProfileRev, expectedProfileId, Profiles.revision(c), Profiles.activeId(c))) {
                if (out.items.isEmpty()) p.edit().remove(U.P_FY_CACHE).apply();
                else saveCached(c, out);
            } else {
                return empty;
            }
        }
        return out;
    }

    private static void ingestArray(Map<String, Cand> byKey, JSONArray arr, String fallbackType, int seedIdx, int rankOffset) {
        if (arr == null) return;
        int limit = Math.min(20, arr.length());
        for (int r = 0; r < limit; r++) {
            JSONObject o = arr.optJSONObject(r);
            if (o == null) continue;
            String mt = o.optString("media_type", "");
            if ("person".equals(mt)) continue;
            String type = "tv".equals(mt) ? "series" : "movie".equals(mt) ? "movie" : fallbackType;
            long id = o.optLong("id", 0);
            if (id <= 0) continue;
            String title = o.optString("movie".equals(type) ? "title" : "name", o.optString("title", o.optString("name")));
            if (TextUtils.isEmpty(title)) continue;
            String key = type + ":" + id;
            Cand cand = byKey.get(key);
            if (cand == null) {
                cand = new Cand(type, id);
                cand.title = title;
                cand.origTitle = o.optString("movie".equals(type) ? "original_title" : "original_name", null);
                cand.overview = o.optString("overview", null);
                String bd = o.optString("backdrop_path", null), ps = o.optString("poster_path", null);
                if (bd != null && !"null".equals(bd)) {
                    cand.poster = "https://image.tmdb.org/t/p/original" + bd;
                    cand.thumb = "https://image.tmdb.org/t/p/w780" + bd;
                }
                if (ps != null && !"null".equals(ps)) cand.posterTall = "https://image.tmdb.org/t/p/w342" + ps;
                String dt = o.optString("movie".equals(type) ? "release_date" : "first_air_date", "");
                cand.date = dt;
                if (dt.length() >= 4) cand.year = dt.substring(0, 4);
                cand.vote = o.optDouble("vote_average", 0);
                cand.voteCount = o.optInt("vote_count", 0);
                if (cand.vote > 0 && cand.voteCount >= 25) {
                    cand.rating = "\u2605 " + String.format(Locale.ROOT, "%.1f", cand.vote);
                }
                JSONArray gi = o.optJSONArray("genre_ids");
                if (gi != null) {
                    cand.genres = new int[gi.length()];
                    List<String> gs = new ArrayList<>();
                    for (int g = 0; g < gi.length(); g++) {
                        int gid = gi.optInt(g);
                        cand.genres[g] = gid;
                        if (gs.size() < 2) {
                            String gn = Streaming.genreName(gid);
                            if (gn != null) gs.add(gn);
                        }
                    }
                    if (!gs.isEmpty()) cand.genre = TextUtils.join(", ", gs);
                }
                byKey.put(key, cand);
            }
            if (!cand.seedIdx.contains(seedIdx)) {
                cand.seedIdx.add(seedIdx);
                cand.seedRank.add(r + rankOffset);
            }
        }
    }
}
