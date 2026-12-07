package com.vesper.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Xml;

import org.xmlpull.v1.XmlPullParser;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

/**
 * "My playlist": your own M3U/M3U8 list (and optionally an XMLTV guide) as one more source in the Live TV
 * guide. Vesper ships no lists. Playlist links usually hold the provider's username and password, so they are
 * kept only in this app's private storage on the TV, never logged, and never shown again after saving.
 */
final class Playlist {
    private Playlist() {}

    /** Pseudo-country of the guide that holds the playlist (no real country code is this long). */
    static final String CC = "playlist";
    /** Source key in the guide's source filter. */
    static final String SRC = "my";
    static final String NAME = "My playlist";

    static final String P_URL = "pl_url", P_GUIDE = "pl_guide_url";
    private static final String P_COUNT = "pl_count", P_AT = "pl_at", P_FP = "pl_fp";
    private static final String P_GUIDE_AT = "pl_guide_at", P_GUIDE_FP = "pl_guide_fp";
    /** The guide's country before the playlist took its place, put back when the playlist is removed. */
    private static final String P_PREV_CC = "pl_prev_cc";

    static final long REFRESH_MS = 24 * 3600_000L;
    private static final long RETRY_MS = 30 * 60_000L;
    /** Guide window kept on disk: what's on now through the next 30 hours (refreshed daily). */
    private static final long GUIDE_AHEAD_S = 30 * 3600L;
    private static final String UA = "Mozilla/5.0 (Linux; Android 11) AppleWebKit/537.36 Chrome/120 Safari/537.36";

    /** Guide downloads can take a minute on a big list, so they get their own thread instead of the shared pool. */
    static final java.util.concurrent.ExecutorService BG = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "vesper-playlist");
        t.setDaemon(true);
        return t;
    });

    private static final Object CH_LOCK = new Object();
    private static final ReentrantLock GUIDE_LOCK = new ReentrantLock();
    private static volatile long chFailAt, guideFailAt;
    private static volatile PlaylistParser.Result memo;
    private static volatile String memoTag;

    /** A failure whose message is safe to show (it never contains the link). */
    static final class Failure extends Exception {
        /** Temporary (offline, timeout, server error): worth keeping the link and trying again later. */
        final boolean temporary;
        Failure(String msg, boolean temporary) { super(msg); this.temporary = temporary; }
    }

    static boolean configured(Context c) { return !url(c).isEmpty(); }
    static String url(Context c) { return U.prefs(c).getString(P_URL, ""); }
    static String guideUrl(Context c) { return U.prefs(c).getString(P_GUIDE, ""); }
    static int count(Context c) { return U.prefs(c).getInt(P_COUNT, 0); }

    private static File chFile(Context c) { return new File(c.getCacheDir(), "playlist_channels.m3u"); }
    private static File guideFile(Context c) { return new File(c.getCacheDir(), "playlist_guide.tsv"); }

    /** For Settings and the phone page: how many channels, never any part of the link. */
    static String label(Context c) {
        if (!configured(c)) return "";
        int n = count(c);
        return n > 0 ? String.format(Locale.getDefault(), "%,d channels", n) : "Saved";
    }

    // ------------------------------------------------------------------ saving

    /**
     * Checks a new playlist link (download + parse) and saves it with its channels when it works. Throws with a
     * showable reason otherwise; a {@link Failure#temporary} one means the link may still be fine (background thread).
     */
    static int save(Context c, String url) throws Failure {
        PlaylistParser.Result r = download(url);
        synchronized (CH_LOCK) {
            rememberCountry(c).putString(P_URL, url).putString(GuideActivity.P_CC, CC).remove(GuideActivity.P_CAT + "_" + CC)
                    .remove(GuideActivity.P_LANG + "_" + CC).putLong(P_GUIDE_AT, 0).putString(P_GUIDE_FP, "").commit();
            guideFile(c).delete();
            chFailAt = 0;
            guideFailAt = 0;
            writeChannels(c, url, r);
        }
        return r.channels.size();
    }

    /** Keeps a link that couldn't be checked right now (offline); its channels load the next time the guide opens. */
    static void saveUnchecked(Context c, String url) {
        chFailAt = 0;
        rememberCountry(c).putString(P_URL, url).putString(GuideActivity.P_CC, CC).putInt(P_COUNT, 0).putLong(P_AT, 0)
                .putString(P_FP, "").putLong(P_GUIDE_AT, 0).apply();
        chFile(c).delete();
        guideFile(c).delete();
    }

    private static SharedPreferences.Editor rememberCountry(Context c) {
        SharedPreferences p = U.prefs(c);
        SharedPreferences.Editor ed = p.edit();
        String cc = p.getString(GuideActivity.P_CC, null);
        if (cc != null && !CC.equals(cc)) ed.putString(P_PREV_CC, cc);
        return ed;
    }

    static void setGuideUrl(Context c, String url) {
        guideFailAt = 0;
        U.prefs(c).edit().putString(P_GUIDE, url == null ? "" : url).putLong(P_GUIDE_AT, 0).putString(P_GUIDE_FP, "").apply();
        guideFile(c).delete();
    }

    /** Forgets the playlist: both links, the cached channels and guide, and the guide's place in it. */
    static void clear(Context c) {
        SharedPreferences p = U.prefs(c);
        SharedPreferences.Editor ed = p.edit().remove(P_URL).remove(P_GUIDE).remove(P_COUNT).remove(P_AT).remove(P_FP)
                .remove(P_GUIDE_AT).remove(P_GUIDE_FP).remove(GuideActivity.P_CAT + "_" + CC).remove(GuideActivity.P_LANG + "_" + CC);
        if (CC.equals(p.getString(GuideActivity.P_CC, null))) {
            String prev = p.getString(P_PREV_CC, null);
            if (prev != null) ed.putString(GuideActivity.P_CC, prev);
            else ed.remove(GuideActivity.P_CC);
        }
        ed.remove(P_PREV_CC);
        String last = p.getString(GuideActivity.P_LAST, "");
        if (last.startsWith(CC + ":")) ed.remove(GuideActivity.P_LAST);
        ed.apply();
        memo = null;
        memoTag = null;
        chFile(c).delete();
        guideFile(c).delete();
        new File(c.getCacheDir(), "playlist_channels.tmp").delete();
        new File(c.getCacheDir(), "playlist_guide.tmp").delete();
    }

    /**
     * "Reload now" in Settings: fetches the channels and the guide again, ignoring the daily schedule, and says
     * "412 channels · 380 with guide" (playlist thread).
     */
    static String reload(Context c) throws Failure {
        chFailAt = 0;
        guideFailAt = 0;
        U.prefs(c).edit().putLong(P_AT, 0).putLong(P_GUIDE_AT, 0).commit();
        PlaylistParser.Result r = channels(c, true);
        Map<String, List<PlaylistParser.Prog>> g = guide(c, r, true, true, true);
        int n = 0;
        for (PlaylistParser.Entry e : r.channels) if (g.containsKey(PlaylistParser.guideKey(e))) n++;
        return label(c) + (g.isEmpty() ? "  \u00b7  no guide" : String.format(Locale.getDefault(), "  \u00b7  %,d with guide", n));
    }

    // ------------------------------------------------------------------ channels

    /**
     * The playlist's channels from the disk cache, downloaded again when a day old or when the link changed.
     * Falls back to the last good copy when the download fails; throws only when there is nothing to show.
     */
    static PlaylistParser.Result channels(Context c, boolean allowFetch) throws Failure {
        String url = url(c);
        if (url.isEmpty()) throw new Failure("No playlist is set", false);
        String fp = PlaylistParser.fingerprint(url);
        synchronized (CH_LOCK) {
            SharedPreferences p = U.prefs(c);
            File f = chFile(c);
            boolean same = fp.equals(p.getString(P_FP, "")) && f.exists();
            long now = System.currentTimeMillis();
            Failure failed = null;
            if ((!same || now - p.getLong(P_AT, 0) > REFRESH_MS) && allowFetch && now - chFailAt > RETRY_MS) {
                try {
                    PlaylistParser.Result r = download(url);
                    if (writeChannels(c, url, r)) return r;
                } catch (Failure e) {
                    chFailAt = now;
                    failed = e;
                }
                same = fp.equals(p.getString(P_FP, "")) && f.exists();
            }
            if (!same) throw failed != null ? failed : new Failure("The playlist hasn't loaded yet", true);
            String tag = fp + "@" + p.getLong(P_AT, 0);
            PlaylistParser.Result m = memo;
            if (m != null && tag.equals(memoTag)) return m;
            try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8), 65536)) {
                m = PlaylistParser.parseM3u(br);
            } catch (IOException e) {
                throw new Failure("Couldn't read the saved playlist", true);
            }
            memo = m;
            memoTag = tag;
            return m;
        }
    }

    /**
     * Stores a downloaded list as the compact cache, unless the link was changed or removed meanwhile (checked
     * before and after writing, since Remove doesn't wait for a download that is still running).
     */
    private static boolean writeChannels(Context c, String url, PlaylistParser.Result r) {
        SharedPreferences p = U.prefs(c);
        if (!url.equals(url(c))) return false;
        File tmp = new File(c.getCacheDir(), "playlist_channels.tmp");
        try (BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8), 65536)) {
            PlaylistParser.writeM3u(r, w);
        } catch (IOException e) {
            tmp.delete();
            return false;
        }
        if (!tmp.renameTo(chFile(c))) { tmp.delete(); return false; }
        if (!url.equals(url(c))) { chFile(c).delete(); return false; }
        long at = System.currentTimeMillis();
        p.edit().putString(P_FP, PlaylistParser.fingerprint(url)).putLong(P_AT, at).putInt(P_COUNT, r.channels.size()).apply();
        memo = r;
        memoTag = PlaylistParser.fingerprint(url) + "@" + at;
        return true;
    }

    private static PlaylistParser.Result download(String url) throws Failure {
        HttpURLConnection con = null;
        try {
            con = open(url, 30000);
            InputStream in = PlaylistParser.maybeGunzip(new PlaylistParser.Capped(con.getInputStream(), 200L << 20));
            PlaylistParser.Result r = PlaylistParser.parseM3u(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8), 65536));
            if (r.notPlaylist) throw new Failure("That link isn't an M3U playlist", false);
            if (r.hlsStream) throw new Failure("That link is a single video stream, not a list of channels", false);
            if (r.channels.isEmpty()) throw new Failure(r.skippedVod > 0 ? "It only has films and series, no live channels" : "No live channels found in it", false);
            return r;
        } catch (Failure f) {
            throw f;
        } catch (IOException e) {
            if ("too large".equals(e.getMessage())) throw new Failure("That link is too large to be a playlist", false);
            throw new Failure("Couldn't reach it right now", true);
        } catch (Exception e) {
            throw new Failure("Couldn't read it", true);
        } finally {
            if (con != null) con.disconnect();
        }
    }

    /** Opens a link, following redirects between http and https too (HttpURLConnection won't by itself). */
    private static HttpURLConnection open(String url, int readMs) throws IOException, Failure {
        String u = url;
        for (int hop = 0; hop < 6; hop++) {
            URL target = new URL(u);
            String proto = target.getProtocol();
            if (!"http".equals(proto) && !"https".equals(proto)) throw new Failure("That link isn't a web address", false);
            HttpURLConnection con = (HttpURLConnection) target.openConnection();
            con.setInstanceFollowRedirects(false);
            con.setConnectTimeout(12000);
            con.setReadTimeout(readMs);
            con.setRequestProperty("User-Agent", UA);
            int code = con.getResponseCode();
            if (code >= 300 && code < 400 && code != 304) {
                String loc = con.getHeaderField("Location");
                con.disconnect();
                if (loc == null) throw new Failure("The server sent an empty redirect", false);
                u = new URL(target, loc).toString();
                continue;
            }
            if (code != 200) {
                con.disconnect();
                throw new Failure("The server answered HTTP " + code + (code == 401 || code == 403 ? " (check your login or subscription)" : ""), code >= 500);
            }
            return con;
        }
        throw new Failure("Too many redirects", false);
    }

    // ------------------------------------------------------------------ guide

    /**
     * Programmes for the playlist's channels, keyed by {@link PlaylistParser#guideKey}: from the guide link set in
     * phone setup, else the one named inside the playlist. Downloaded when a day old; streamed, so a guide of tens
     * of MB (gzipped or not) only keeps the matching channels for now..+30 h. {@code nowOnly} keeps what's on and
     * what's next. With {@code wait} false, a download already running elsewhere isn't waited for.
     */
    static Map<String, List<PlaylistParser.Prog>> guide(Context c, PlaylistParser.Result r, boolean allowFetch, boolean wait, boolean nowOnly) {
        String gUrl = guideLink(c, r);
        if (gUrl == null) return Collections.emptyMap();
        if (allowFetch) ensureGuide(c, r, gUrl, wait);
        String fp = PlaylistParser.fingerprint(gUrl + "\n" + url(c));
        File f = guideFile(c);
        if (!fp.equals(U.prefs(c).getString(P_GUIDE_FP, "")) || !f.exists()) return Collections.emptyMap();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8), 65536)) {
            return PlaylistParser.readGuide(br, System.currentTimeMillis() / 1000, nowOnly);
        } catch (IOException e) {
            return Collections.emptyMap();
        }
    }

    /** For the home screen: refreshes a missing or day-old guide on the playlist thread, without waiting for it. */
    static void refreshGuideLater(Context c, PlaylistParser.Result r) {
        final Context app = c.getApplicationContext();
        final String gUrl = guideLink(app, r);
        if (gUrl != null) BG.execute(() -> ensureGuide(app, r, gUrl, false));
    }

    /** The guide link set in phone setup, else the one named inside the playlist, else null. */
    private static String guideLink(Context c, PlaylistParser.Result r) {
        String g = guideUrl(c);
        if (g.isEmpty() && r != null && r.tvgUrl != null) g = r.tvgUrl;
        return g.isEmpty() || r == null ? null : g;
    }

    private static void ensureGuide(Context c, PlaylistParser.Result r, String gUrl, boolean wait) {
        String fp = PlaylistParser.fingerprint(gUrl + "\n" + url(c));
        if (guideFresh(c, fp) || System.currentTimeMillis() - guideFailAt < RETRY_MS) return;
        if (!(wait ? lock() : GUIDE_LOCK.tryLock())) return;
        try {
            if (guideFresh(c, fp) || System.currentTimeMillis() - guideFailAt < RETRY_MS) return;
            downloadGuide(c, gUrl, fp, r);
        } catch (Exception e) {
            guideFailAt = System.currentTimeMillis(); // nothing logged: the message could name the link
        } finally {
            GUIDE_LOCK.unlock();
        }
    }

    private static boolean guideFresh(Context c, String fp) {
        SharedPreferences p = U.prefs(c);
        return fp.equals(p.getString(P_GUIDE_FP, "")) && guideFile(c).exists()
                && System.currentTimeMillis() - p.getLong(P_GUIDE_AT, 0) < REFRESH_MS;
    }

    private static boolean lock() {
        try { GUIDE_LOCK.lockInterruptibly(); return true; } catch (InterruptedException e) { return false; }
    }

    private static void downloadGuide(Context c, String gUrl, String fp, PlaylistParser.Result r) throws Exception {
        PlaylistParser.Want want = PlaylistParser.want(r.channels);
        Map<String, List<PlaylistParser.Prog>> g;
        HttpURLConnection con = open(gUrl, 60000);
        try (InputStream raw = con.getInputStream()) {
            InputStream in = new PlaylistParser.Capped(PlaylistParser.maybeGunzip(new PlaylistParser.Capped(raw, 200L << 20)), 1L << 30);
            XmlPullParser xp = Xml.newPullParser();
            try { xp.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false); } catch (Exception ignored) {}
            // tolerate stray HTML entities (&nbsp; ...) that some guides contain
            try { xp.setFeature("http://xmlpull.org/v1/doc/features.html#relaxed", true); } catch (Exception ignored) {}
            xp.setInput(in, null);
            long now = System.currentTimeMillis() / 1000;
            g = PlaylistParser.parseXmltv(xp, want, now, now + GUIDE_AHEAD_S);
        } finally {
            con.disconnect();
        }
        if (!fp.equals(PlaylistParser.fingerprint(gUrl + "\n" + url(c)))) return; // link changed meanwhile
        File tmp = new File(c.getCacheDir(), "playlist_guide.tmp");
        try (BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8), 65536)) {
            PlaylistParser.writeGuide(g, w);
        }
        if (!tmp.renameTo(guideFile(c))) { tmp.delete(); throw new IOException("rename"); }
        if (!fp.equals(PlaylistParser.fingerprint(gUrl + "\n" + url(c)))) { guideFile(c).delete(); return; } // removed meanwhile
        U.prefs(c).edit().putString(P_GUIDE_FP, fp).putLong(P_GUIDE_AT, System.currentTimeMillis()).apply();
    }
}
