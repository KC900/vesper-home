package com.vesper.home;

import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.media.tv.TvContract;
import android.net.Uri;
import android.text.TextUtils;
import android.util.Log;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Reads the rows Nuvio publishes for the Android TV home screen (its channels and its Continue
 * Watching list) through the system TV provider, and turns them into hero-wall items.
 */
final class Nuvio {
    private static final String TAG = "VesperNuvio";

    /**
     * The duration Nuvio TV (since August 2026, so its forks too, Arc among them) writes on a home-screen row when
     * only the share watched is known, as with progress synced from a tracking service: the position is then that
     * share of 100,000 ms. Nothing on the row says so, and a video that really is 100 seconds long reads the same,
     * so from those apps this exact length is taken as "only the share known" (see {@link Resume#shareOnly}): the
     * bar and "40% watched", no minutes. From any other app it's a real 100 seconds.
     */
    static final long PERCENT_ONLY_MS = 100_000L;

    static final class Item {
        String pkg, title, origTitle, episode, desc, longDesc, poster, thumb, logo, intentUri, channel;
        String genre, rating, year, contentRating;
        String type, imdbId, posterTall, runtime;
        long tmdbId;
        long durationMs, positionMs, engaged;
        float vote;
        String spot;           // spotlight label: the TMDB list this title came from
        boolean watchedPick;   // Streaming.becauseYouWatched's pick, which Home's spotlight shows first
        boolean watchNext;
        int watchNextType = -1; // TvContract.WatchNextPrograms.COLUMN_WATCH_NEXT_TYPE
        boolean kids;          // set by Streaming.classify
        boolean numbered;      // a season and episode number came with it (its episode line starts with them, in any language)
        boolean directed;      // set by Streaming.tmdbPerson for directing/creator credits
        boolean mixedIn;       // a For you pick woven into the spotlight (HomeActivity.mixForYouIntoTrend)
        long matchId;          // TMDB id found by title
        String matchType;      // "movie" or "tv"
        boolean guessed;       // matchId was found by name only, so it may be a namesake's (set by Streaming.classify and resolveTmdb)
        boolean addonArt;      // its pictures came from an add-on or another app, so their links may hold a key: see Watchlist.save
        boolean shareOnly;     // only the share watched is known, not minutes: see Resume.shareOnly (set by read)
        String wide;           // TMDB's large backdrop, for a title its app named exactly: full screen before the app's own picture (set by Streaming.classify)

        String art() { return filled(poster) ? poster : filled(thumb) ? thumb : wide; }

        String cardArt() { return filled(thumb) ? thumb : filled(poster) ? poster : wide; }

        /** The picture a poster tile in Details shows: the tall poster, else the card's (plain Java, for host checks). */
        String tileArt() { return filled(posterTall) ? posterTall : filled(thumb) ? thumb : poster; }

        private static boolean filled(String s) { return s != null && !s.isEmpty(); }

        String key() { return pkg + "|" + title + "|" + episode; }

        String meta() {
            List<String> parts = new ArrayList<>();
            if (!TextUtils.isEmpty(year)) parts.add(year);
            if (!TextUtils.isEmpty(genre)) parts.add(genre);
            if (minutesKnown() && durationMs > 60000) parts.add(duration(durationMs));
            else if (!TextUtils.isEmpty(runtime)) parts.add(runtime);
            if (!TextUtils.isEmpty(contentRating)) parts.add(contentRating);
            if (!TextUtils.isEmpty(rating)) parts.add(rating);
            return TextUtils.join("  ·  ", parts);
        }

        /** The title as TMDB names it ("tv/42"); null without an id, or with one that's only a guess by name: no namesake's logo. */
        String tmdbPath() {
            if (guess()) return null;
            if (tmdbId != 0) return ("series".equals(type) ? "tv/" : "movie/") + tmdbId;
            if (matchId == 0 || matchType == null) return null;
            return ("tv".equals(matchType) ? "tv/" : "movie/") + matchId;
        }

        /** Its TMDB id was only found by name, also when {@link Streaming#resolveTmdb} made it the one Details uses. */
        boolean guess() { return guessed && (tmdbId == 0 || tmdbId == matchId); }

        /**
         * Its app or add-on said exactly which title this is (an IMDb id), but the TMDB id next to it is a guess by name.
         * That guess is good enough to show Details with, never to open, save or illustrate the title by (1.8.0).
         */
        boolean doubtful() { return guess() && imdbId != null && imdbId.startsWith("tt"); }

        /** The TMDB id to open the title by; 0 when there's none, or only a {@link #doubtful} one. */
        long linkId() { return doubtful() ? 0 : tmdbId; }

        float progress() {
            if (durationMs <= 0 || positionMs <= 0) return 0f;
            return Math.min(1f, positionMs / (float) durationMs);
        }

        /** Whether its length is known in minutes: not when it's unknown, or only the share watched is ({@link #shareOnly}). */
        boolean minutesKnown() {
            return durationMs > 0 && !shareOnly;
        }

        /** What's left of it, when that's known in minutes; else 0 (so it adds nothing to a total). */
        long leftMs() {
            return minutesKnown() ? Math.max(0, durationMs - positionMs) : 0;
        }

        /** "1h 25m left", or "Under 1m left" near the end of a short video; only when minutes are known. */
        String leftLine() {
            long left = leftMs();
            return left < 60_000 ? Tr.s(R.string.nv_under_min) : Tr.s(R.string.nv_left, duration(left));
        }

        /**
         * How long watching it takes from now, for "done by" on Details (1.9.2): what's left of it when it's half
         * watched, as Home says, else the whole film's {@code minutes}. 0: not known, so nothing is said; also when only
         * the share watched is known, because Home says nothing then either.
         */
        long toWatchMs(int minutes) {
            if (shareOnly && progress() > 0f) return 0;
            if (positionMs > 0 && minutesKnown()) return leftMs();
            return Math.max(0, minutes) * 60_000L;
        }

        /**
         * Found on TMDB as {@code id}, a series or a film. Its kind goes with that id, also when its row called it the
         * other kind (a TV film a row calls a series, say): Details, a Watchlist save and For you look it up by both.
         */
        void matched(long id, boolean series) {
            matchId = id;
            matchType = series ? "tv" : "movie";
            type = series ? "series" : "movie";
        }

        /** "40% watched" when only the share watched is known ({@link #shareOnly}); else null. */
        String percentLine() {
            if (!shareOnly) return null;
            int pct = Math.round(progress() * 100);
            return pct > 0 ? Tr.s(R.string.nv_pct_watched, Math.min(pct, 99)) : null;
        }
    }

    static final class Result {
        final List<Item> picks = new ArrayList<>();
        final List<Item> continueWatching = new ArrayList<>();
        int nuvioPicks, nuvioContinue;
        String error;
        /** The TV's own Continue watching list was really read, or this TV can't share one: an empty one is empty then (1.9.2). */
        boolean looked;
        final Set<String> channels = new HashSet<>();
    }

    /** Pure Watch Next resume routing & button-label helpers (host-JVM testable). */
    static final class Resume {
        static final int CONTINUE = 0, NEXT = 1, NEW = 2, WATCHLIST = 3;

        private Resume() {}

        /**
         * The row's type as it's meant: Nuvio marks an episode that's up next (not started: no position and no
         * length) CONTINUE, as it does one half watched.
         */
        static int typeOf(int type, boolean episode, long positionMs, long durationMs) {
            return type == CONTINUE && episode && positionMs <= 0 && durationMs <= 0 ? NEXT : type;
        }

        /**
         * Whether a row knows only the share watched (see {@link #PERCENT_ONLY_MS}): it says exactly 100,000 ms and
         * was published by a Nuvio TV build ({@code fromNuvio}: the app the TV provider names as the row's owner, not
         * the player picked in Settings). Its position is then that share, not a time to resume at; the title still
         * opens through its own link as it would.
         */
        static boolean shareOnly(boolean fromNuvio, long durationMs) {
            return fromNuvio && durationMs == PERCENT_ONLY_MS;
        }

        /** What the Home hero says above a Continue watching title. */
        static String heroLabel(int type) {
            if (type == NEXT) return Tr.s(R.string.nv_hero_next);
            if (type == NEW) return Tr.s(R.string.nv_hero_new);
            return Tr.s(R.string.hm_cw);
        }

        static String label(int type, long positionMs, String appLabel) {
            if (positionMs > 0 || type == CONTINUE) return Tr.s(R.string.hm_continue_action);
            if (type == NEXT) return Tr.s(R.string.nv_play_next);
            if (type == NEW) return Tr.s(R.string.nv_watch_new);
            if (appLabel == null || appLabel.trim().isEmpty()) return Tr.s(R.string.nv_open_in_app);
            return Tr.s(R.string.open_in, appLabel.trim());
        }

        /**
         * On the app's own watch list, not started: VesperTV shares up to ten of these next to what you're watching.
         * They aren't Continue watching, and pushed what you are watching off the end of the row (1.8.0).
         */
        static boolean onlySaved(int type, long positionMs) {
            return type == WATCHLIST && positionMs <= 0;
        }

        /**
         * "series" when the row itself says it's an episode, a season or a series; else null. Without a season and an
         * episode number (VesperTV's playlist episodes) it was looked up as a film, and Details opened a film's page.
         */
        static String kindOf(int programType) {
            return programType == PROGRAM_SERIES || programType == PROGRAM_SEASON || programType == PROGRAM_EPISODE ? "series" : null;
        }

        static boolean useOwnLink(boolean watchNext, long positionMs, String intentUri) {
            return intentUri != null && !intentUri.isEmpty() && (watchNext || positionMs > 0);
        }

        static boolean mayUsePlayerLink(String pkg, boolean pkgIsNuvio, boolean pkgIsStremio) {
            return pkg == null || pkg.isEmpty() || pkgIsNuvio || pkgIsStremio;
        }

        /**
         * The exact title a Nuvio row names in its link (the contentId and contentType it opens Nuvio's page with),
         * so it isn't searched for by name on TMDB, which can pick a namesake: an IMDb id (an episode's is its
         * series'), or a TMDB id with its kind. The kind comes from contentType, else the row's program type. A
         * TMDB id whose kind isn't known is left out (a film's and a series' ids are counted apart). Plain Java.
         */
        static void exactIds(Item it, String contentId, String contentType, int programType) {
            String kind = "movie".equals(contentType) ? "movie"
                    : "series".equals(contentType) || "tv".equals(contentType) ? "series"
                    : programType == PROGRAM_MOVIE ? "movie"
                    : kindOf(programType);
            if (kind != null) it.type = kind;
            if (contentId == null) return;
            String id = contentId.trim();
            String imdb = Addons.imdbOf(id);
            if (imdb != null) {
                it.imdbId = imdb;
            } else if (id.startsWith("tmdb:") && kind != null) {
                long tmdb = Addons.tmdbOf(id);
                if (tmdb > 0) it.matched(tmdb, "series".equals(kind));
            }
        }

        /** TvContract's program types (WatchNextPrograms.TYPE_*), as plain numbers for the host checks. */
        static final int PROGRAM_MOVIE = 0, PROGRAM_SERIES = 1, PROGRAM_SEASON = 2, PROGRAM_EPISODE = 3;
    }

    private Nuvio() {}

    static Result load(Context c, boolean fillFromOthers) {
        return load(c, U.nuvioPkg(c), fillFromOthers);
    }

    /** Reads the rows as Nuvio app {@code active} published them: Home passes the app it noted for this read. */
    static Result load(Context c, final String active, boolean fillFromOthers) {
        Result r = new Result();
        // Only the Nuvio app in use counts. Other Nuvio builds on the device (a backup install signed in
        // to the same account publishes the same list) are left out entirely, also from "other apps".
        Map<Long, String> channelNames = new HashMap<>();
        Cursor ch = null;
        try {
            ch = c.getContentResolver().query(TvContract.Channels.CONTENT_URI,
                    new String[] {TvContract.Channels._ID, TvContract.Channels.COLUMN_DISPLAY_NAME}, null, null, null);
            if (ch != null) while (ch.moveToNext()) channelNames.put(ch.getLong(0), ch.getString(1));
        } catch (Throwable t) {
            Log.w(TAG, "channels", t);
        } finally {
            if (ch != null) ch.close();
        }

        List<Item> nuvio = new ArrayList<>(), others = new ArrayList<>();
        // the apps turned off under "Fill in from other apps" (1.7.0): their rows count nowhere, picks included
        final Set<String> fillOff = Apps.fillOff(U.prefs(c).getString(U.P_FILL_OFF, ""));
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(TvContract.PreviewPrograms.CONTENT_URI, null, null, null, null);
            if (cur != null) {
                while (cur.moveToNext()) {
                    Item it = read(cur, false);
                    if (it == null || TextUtils.isEmpty(it.art())) continue;
                    final boolean mine = active.equals(it.pkg);
                    if (!mine && U.isNuvioPkg(it.pkg)) continue;
                    if (!mine && !mayFill(it.pkg, fillOff)) continue;
                    long cid = getLong(cur, "channel_id");
                    it.channel = channelNames.get(cid);
                    if (it.channel != null) r.channels.add(it.channel);
                    if (mine) nuvio.add(it); else others.add(it);
                }
            }
        } catch (SecurityException se) {
            r.error = "permission";
            Log.w(TAG, "preview programs: no permission", se);
        } catch (Throwable t) {
            r.error = t.getClass().getSimpleName();
            Log.w(TAG, "preview programs", t);
        } finally {
            if (cur != null) cur.close();
        }

        List<Item> nuvioNext = new ArrayList<>(), otherNext = new ArrayList<>();
        boolean failed = false;
        final Set<String> sharing = new HashSet<>(); // also the apps left out below: Recently opened never comes for one of these (1.9.2)
        try {
            cur = c.getContentResolver().query(TvContract.WatchNextPrograms.CONTENT_URI, null, null, null, null);
            if (cur != null) {
                while (cur.moveToNext()) {
                    Item it = read(cur, true);
                    if (it == null) continue;
                    if (it.pkg != null) sharing.add(it.pkg);
                    final boolean mine = active.equals(it.pkg);
                    if (!mine && U.isNuvioPkg(it.pkg)) continue;
                    if (!mine && !mayFill(it.pkg, fillOff)) continue;
                    it.engaged = getLong(cur, "last_engagement_time_utc_millis");
                    if (mine) nuvioNext.add(it); else otherNext.add(it);
                }
            }
        } catch (SecurityException se) {
            failed = true;
            if (r.error == null) r.error = "permission";
        } catch (Throwable t) {
            failed = true;
            Log.w(TAG, "watch next", t);
        } finally {
            if (cur != null) cur.close();
        }
        r.looked = Opened.looked(Opened.listHere(c), Opened.allowed(c), failed);
        Opened.noteSharing(c, sharing);
        Collections.sort(nuvioNext, (a, b) -> Long.compare(b.engaged, a.engaged));
        Collections.sort(otherNext, (a, b) -> Long.compare(b.engaged, a.engaged));

        dedupe(nuvio);
        r.picks.addAll(nuvio);
        r.nuvioPicks = nuvio.size();
        r.nuvioContinue = nuvioNext.size();
        r.continueWatching.addAll(nuvioNext);
        if (fillFromOthers) {
            if (r.picks.size() < 6) {
                dedupe(others);
                for (Item it : others) {
                    if (r.picks.size() >= 24) break;
                    r.picks.add(it);
                }
            }
            r.continueWatching.addAll(otherNext);
        }
        return r;
    }

    /** Whether another app's rows may fill in (1.7.0): every app may, except those turned off. Pure. */
    static boolean mayFill(String pkg, Set<String> off) {
        return pkg != null && (off == null || !off.contains(pkg));
    }

    /**
     * The other apps that add titles to Continue watching now, Nuvio builds and Vesper left out: the ones "Apps that
     * fill in" lists. Only Android's Continue watching list (Watch Next) counts, and only rows Home would show: an app
     * with home-screen rows alone, or only titles Home leaves out, adds nothing (Shield, 14 Dec: such apps were
     * listed). Empty when the TV's list can't be read. Off the main thread.
     */
    static Set<String> otherApps(Context c) {
        List<Item> rows = new ArrayList<>();
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(TvContract.WatchNextPrograms.CONTENT_URI, null, null, null, null);
            if (cur != null) while (cur.moveToNext()) {
                Item it = read(cur, true);
                if (it == null || !U.isValidPackageName(it.pkg) || U.isNuvioPkg(it.pkg) || it.pkg.equals(c.getPackageName())) continue;
                it.engaged = getLong(cur, "last_engagement_time_utc_millis");
                rows.add(it);
            }
        } catch (Throwable t) {
            Log.w(TAG, "other apps", t);
        } finally {
            if (cur != null) cur.close();
        }
        return adding(rows);
    }

    /** The apps among Continue watching rows with at least one title Home keeps (HomeActivity.tidyContinue, per app). Pure. */
    static Set<String> adding(List<Item> rows) {
        Map<String, List<Item>> byApp = new java.util.TreeMap<>();
        for (Item it : rows) {
            if (it == null || it.pkg == null || it.title == null) continue;
            List<Item> mine = byApp.get(it.pkg);
            if (mine == null) byApp.put(it.pkg, mine = new ArrayList<>());
            mine.add(it);
        }
        Set<String> out = new java.util.TreeSet<>();
        for (Map.Entry<String, List<Item>> e : byApp.entrySet()) {
            HomeActivity.tidyContinue(e.getValue());
            if (!e.getValue().isEmpty()) out.add(e.getKey());
        }
        return out;
    }

    private static void dedupe(List<Item> list) {
        Set<String> seen = new HashSet<>();
        List<Item> out = new ArrayList<>();
        for (Item it : list) if (seen.add(it.key())) out.add(it);
        list.clear();
        list.addAll(out);
    }

    private static Item read(Cursor c, boolean watchNext) {
        Item it = new Item();
        it.watchNext = watchNext;
        if (watchNext) it.watchNextType = getInt(c, "watch_next_type", -1);
        it.pkg = get(c, "package_name");
        it.title = get(c, "title");
        if (TextUtils.isEmpty(it.title)) return null;
        String ep = get(c, "episode_title");
        String sn = get(c, "season_display_number"), en = get(c, "episode_display_number");
        if (!TextUtils.isEmpty(sn) && !TextUtils.isEmpty(en)) {
            it.episode = Tr.s(R.string.episode_code, sn, en) + (TextUtils.isEmpty(ep) ? "" : "  " + ep);
            it.numbered = true;
        } else {
            it.episode = ep;
        }
        it.desc = get(c, "short_description");
        it.longDesc = get(c, "long_description");
        it.poster = get(c, "poster_art_uri");
        it.thumb = get(c, "thumbnail_uri");
        it.logo = get(c, "logo_uri");
        it.intentUri = get(c, "intent_uri");
        // Another app's pictures: their links can hold a key (a rating poster's, a media server's), so a Watchlist
        // save keeps only public picture hosts and takes TMDB's pictures for the rest (see Watchlist.save)
        it.addonArt = true;
        it.durationMs = getLong(c, "duration_millis");
        it.positionMs = getLong(c, "last_playback_position_millis");
        if (watchNext && Resume.onlySaved(it.watchNextType, it.positionMs)) return null; // for Home, Settings and the screensaver alike
        // package_name is filled in by the TV provider with the app that published the row (apps can't set it)
        it.shareOnly = Resume.shareOnly(U.isNuvioPkg(it.pkg), it.durationMs);
        int programType = getInt(c, "type", -1);
        if (watchNext) {
            it.type = Resume.kindOf(programType);
            boolean episode = (!TextUtils.isEmpty(sn) && !TextUtils.isEmpty(en)) || programType == Resume.PROGRAM_EPISODE;
            it.watchNextType = Resume.typeOf(it.watchNextType, episode, it.positionMs, it.durationMs);
        }
        if (U.isNuvioPkg(it.pkg) && it.intentUri != null && it.intentUri.startsWith("intent:")) {
            try {
                Intent i = Intent.parseUri(it.intentUri, Intent.URI_INTENT_SCHEME);
                Resume.exactIds(it, i.getStringExtra("contentId"), i.getStringExtra("contentType"), programType);
            } catch (Throwable ignored) {
                // no ids: found by name, as other apps' titles are
            }
        }
        String rd = get(c, "release_date");
        if (rd != null && rd.length() >= 4) it.year = rd.substring(0, 4);
        String g = get(c, "canonical_genre");
        if (!TextUtils.isEmpty(g)) {
            try {
                String[] gs = TvContract.Programs.Genres.decode(g);
                List<String> nice = new ArrayList<>();
                for (String s : gs) {
                    if (nice.size() >= 2) break;
                    String t = s.replace('_', ' ').toLowerCase(Locale.ROOT);
                    if (t.isEmpty()) continue;
                    nice.add(Character.toUpperCase(t.charAt(0)) + t.substring(1));
                }
                it.genre = TextUtils.join(", ", nice);
            } catch (Throwable ignored) {}
        }
        String cr = get(c, "content_rating");
        if (!TextUtils.isEmpty(cr)) {
            String last = cr.substring(cr.lastIndexOf('/') + 1);
            int us = last.lastIndexOf('_');
            it.contentRating = us >= 0 ? last.substring(us + 1) : last;
            if (it.contentRating.contains(",")) it.contentRating = null;
        }
        String rv = get(c, "review_rating");
        if (!TextUtils.isEmpty(rv)) {
            long style = getLong(c, "review_rating_style");
            // 0 = stars, 1 = thumbs, 2 = percentage
            if (style == 2) it.rating = rv + "%";
            else if (style == 0) it.rating = "★ " + rv;
        }
        return it;
    }

    private static String get(Cursor c, String col) {
        int i = c.getColumnIndex(col);
        if (i < 0) return null;
        try { return c.getString(i); } catch (Throwable t) { return null; }
    }

    private static int getInt(Cursor c, String col, int def) {
        int i = c.getColumnIndex(col);
        if (i < 0) return def;
        try { return c.isNull(i) ? def : c.getInt(i); } catch (Throwable t) { return def; }
    }

    private static long getLong(Cursor c, String col) {
        int i = c.getColumnIndex(col);
        if (i < 0) return 0;
        try { return c.isNull(i) ? 0 : c.getLong(i); } catch (Throwable t) { return 0; }
    }

    static String duration(long ms) {
        long m = ms / 60000;
        if (m < 60) return Tr.s(R.string.st_runtime_m, (int) m);
        return Tr.s(R.string.st_runtime_hm, (int) (m / 60), (int) (m % 60));
    }

    /** Opens a title via its publishing app's own resume link first, never hijacking other apps into Nuvio/Stremio. */
    static boolean open(Context c, Item it) {
        if (it == null) return false;
        // Claimed for the profile once per open: here, or in Streaming.openIn when the player link is used.
        if (!TextUtils.isEmpty(it.intentUri) && openOwnLink(c, it)) {
            Streaming.dropOpening(); // not the one before it too (1.9.2)
            Profiles.claimCwOnOpen(c, it);
            return true;
        }
        if (it.imdbId != null && Resume.mayUsePlayerLink(it.pkg, U.isNuvioPkg(it.pkg), U.isStremioPkg(it.pkg))) {
            return Streaming.open(c, it);
        }
        Profiles.claimCwOnOpen(c, it);
        return Streaming.openApp(c, !TextUtils.isEmpty(it.pkg) ? it.pkg : U.playerPkg(c), it.title);
    }

    private static boolean openOwnLink(Context c, Item it) {
        try {
            Intent i = Intent.parseUri(it.intentUri, Intent.URI_INTENT_SCHEME);
            if (i.getPackage() == null && i.getComponent() == null && it.pkg != null) {
                // Keep plain links inside the app that published them.
                Intent probe = new Intent(i).setPackage(it.pkg);
                if (!c.getPackageManager().queryIntentActivities(probe, 0).isEmpty()) i = probe;
            }
            if (Apps.start(c, i)) {
                Apps.noteLaunch(c, it.pkg);
                return true;
            }
        } catch (Throwable t) {
            Log.w(TAG, "open", t);
        }
        try {
            Intent v = new Intent(Intent.ACTION_VIEW, Uri.parse(it.intentUri));
            if (it.pkg != null) v.setPackage(it.pkg);
            if (Apps.start(c, v)) {
                Apps.noteLaunch(c, it.pkg);
                return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }
}
