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
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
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
    private static final String P_GUIDE_AT = "pl_guide_at", P_GUIDE_FP = "pl_guide_fp", P_GUIDE_N = "pl_guide_n";
    /** The last problem loading the list or its guide (showable, never the link), cleared by the next good load. */
    private static final String P_ERR = "pl_err", P_GUIDE_ERR = "pl_guide_err";
    /** When a guide download started and hasn't finished: if the app died meanwhile, don't try again right away. */
    private static final String P_GUIDE_TRY = "pl_guide_try";
    /** The guide's country before the playlist took its place, put back when the playlist is removed. */
    private static final String P_PREV_CC = "pl_prev_cc";

    static final long REFRESH_MS = 24 * 3600_000L;
    private static final long RETRY_MS = 30 * 60_000L;
    /** A guide that broke off, or a download the app didn't survive, is tried again after this long. */
    private static final long CUT_RETRY_MS = 3 * 3600_000L;
    /** Guide window kept on disk: what's on now through the next 30 hours (refreshed daily). */
    private static final long GUIDE_AHEAD_S = 30 * 3600L;
    /** Download caps: the list, the guide as sent (gzipped or not) and the guide's XML once unpacked. */
    private static final long MAX_LIST = 200L << 20, MAX_GUIDE_RAW = 1L << 30, MAX_GUIDE_XML = 1L << 30;
    private static final String UA = "Mozilla/5.0 (Linux; Android 11) AppleWebKit/537.36 Chrome/120 Safari/537.36";

    /** Guide downloads can take a minute on a big list, so they get their own thread instead of the shared pool. */
    static final java.util.concurrent.ExecutorService BG = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "vesper-playlist");
        t.setDaemon(true);
        return t;
    });

    /** Guards the saved files and their prefs; held only for short reads and the final rename, never for a download. */
    private static final Object CH_LOCK = new Object();
    /** One channel-list download at a time (others wait, then find it fresh). */
    private static final Object FETCH_LOCK = new Object();
    private static final ReentrantLock GUIDE_LOCK = new ReentrantLock();
    /**
     * Bumped when the playlist is saved, replaced or removed ({@code LIST_GEN}), or when its guide link changes
     * ({@code GUIDE_GEN}, also bumped with the list): downloads still running for the old one stop at their next read.
     */
    private static final AtomicInteger LIST_GEN = new AtomicInteger(), GUIDE_GEN = new AtomicInteger();
    private static final AtomicBoolean REFRESH_QUEUED = new AtomicBoolean();
    /** When this process started using the playlist: a guide attempt marked before this one didn't finish. */
    private static final long STARTED = System.currentTimeMillis();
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
    /** Channels with a guide in the last guide that was read (0 when none). */
    static int guideCount(Context c) { return U.prefs(c).getInt(P_GUIDE_N, 0); }
    /** When the channel list was last downloaded (ms), 0 if never. */
    static long updatedAt(Context c) { return U.prefs(c).getLong(P_AT, 0); }
    /** Why the last reload of the list failed, or "" (the saved channels keep working meanwhile). */
    static String lastError(Context c) { return U.prefs(c).getString(P_ERR, ""); }
    /** Why the last guide download failed or came up short, or "". */
    static String lastGuideError(Context c) { return U.prefs(c).getString(P_GUIDE_ERR, ""); }
    /** Which playlist is set: a one-way fingerprint of its link, or "" when none. Changes when it's replaced. */
    static String id(Context c) { String u = url(c); return u.isEmpty() ? "" : PlaylistParser.fingerprint(u); }

    private static File chFile(Context c) { return new File(c.getCacheDir(), "playlist_channels.m3u"); }
    private static File guideFile(Context c) { return new File(c.getCacheDir(), "playlist_guide.tsv"); }
    private static File guideTmp(Context c) { return new File(c.getCacheDir(), "playlist_guide.tmp"); }
    private static final String CH_TMP = "playlist_channels-";
    private static final String STORE_FAILED = "Couldn't store the channels on this TV: its storage may be full";

    /** For Settings and the phone page: how many channels, never any part of the link. */
    static String label(Context c) {
        if (!configured(c)) return "";
        int n = count(c);
        return n > 0 ? String.format(Locale.getDefault(), "%,d channels", n) : "";
    }

    /** "155 channels · 20 with guide" (or just the channels), "" before the first load. */
    static String summary(Context c) {
        String l = label(c);
        if (l.isEmpty()) return "";
        int g = guideCount(c);
        return g > 0 ? l + String.format(Locale.getDefault(), "  ·  %,d with guide", g) : l;
    }

    // ------------------------------------------------------------------ saving

    /**
     * Checks a new playlist link (download + parse) and saves it with its channels when it works. Throws with a
     * showable reason otherwise; a {@link Failure#temporary} one means the link may still be fine (background thread).
     * A different link drops the guide link that went with the old one.
     */
    static int save(Context c, String url) throws Failure {
        PlaylistParser.Result r = download(c, url, LIST_GEN, LIST_GEN.get());
        synchronized (CH_LOCK) {
            boolean other = !url.equals(url(c));
            SharedPreferences.Editor ed = rememberCountry(c).putString(P_URL, url).putString(GuideActivity.P_CC, CC)
                    .remove(GuideActivity.P_CAT + "_" + CC).remove(GuideActivity.P_LANG + "_" + CC)
                    .putLong(P_GUIDE_AT, 0).putString(P_GUIDE_FP, "").remove(P_GUIDE_N).remove(P_ERR).remove(P_GUIDE_ERR).remove(P_GUIDE_TRY);
            if (other) ed.remove(P_GUIDE).putInt(P_COUNT, 0).putLong(P_AT, 0).putString(P_FP, "");
            ed.commit();
            LIST_GEN.incrementAndGet();
            GUIDE_GEN.incrementAndGet();
            guideFile(c).delete();
            chFailAt = 0;
            guideFailAt = 0;
            if (other) {
                memo = null;
                memoTag = null;
                chFile(c).delete();
            }
        }
        // written outside the lock; writeChannels checks again that this link is still the one set
        if (!writeChannels(c, url, r) && url.equals(url(c))) throw new Failure(STORE_FAILED, true);
        return r.channels.size();
    }

    /**
     * Keeps a link that couldn't be checked right now (offline); its channels load the next time the guide opens.
     * The same link again keeps what's saved.
     */
    static void saveUnchecked(Context c, String url) {
        synchronized (CH_LOCK) {
            chFailAt = 0;
            if (url.equals(url(c))) return;
            rememberCountry(c).putString(P_URL, url).putString(GuideActivity.P_CC, CC)
                    .remove(GuideActivity.P_CAT + "_" + CC).remove(GuideActivity.P_LANG + "_" + CC)
                    .putInt(P_COUNT, 0).putLong(P_AT, 0).putString(P_FP, "").remove(P_GUIDE)
                    .putLong(P_GUIDE_AT, 0).putString(P_GUIDE_FP, "").remove(P_GUIDE_N).remove(P_ERR).remove(P_GUIDE_ERR).remove(P_GUIDE_TRY)
                    .commit();
            LIST_GEN.incrementAndGet();
            GUIDE_GEN.incrementAndGet();
            guideFailAt = 0;
            memo = null;
            memoTag = null;
            chFile(c).delete();
            guideFile(c).delete();
        }
    }

    private static SharedPreferences.Editor rememberCountry(Context c) {
        SharedPreferences p = U.prefs(c);
        SharedPreferences.Editor ed = p.edit();
        String cc = p.getString(GuideActivity.P_CC, null);
        if (cc != null && !CC.equals(cc)) ed.putString(P_PREV_CC, cc);
        return ed;
    }

    /** Sets the guide link, or with "" goes back to the guide named inside the playlist. */
    static void setGuideUrl(Context c, String url) {
        synchronized (CH_LOCK) {
            U.prefs(c).edit().putString(P_GUIDE, url == null ? "" : url).putLong(P_GUIDE_AT, 0).putString(P_GUIDE_FP, "")
                    .remove(P_GUIDE_N).remove(P_GUIDE_ERR).remove(P_GUIDE_TRY).commit();
            GUIDE_GEN.incrementAndGet();
            guideFailAt = 0;
            guideFile(c).delete();
        }
    }

    /**
     * Forgets the playlist: both links, the cached channels and guide, its favourites, the guide's place in it and
     * any download still running for it.
     */
    static void clear(Context c) {
        synchronized (CH_LOCK) {
            LIST_GEN.incrementAndGet();
            GUIDE_GEN.incrementAndGet();
            SharedPreferences p = U.prefs(c);
            SharedPreferences.Editor ed = p.edit().remove(P_URL).remove(P_GUIDE).remove(P_COUNT).remove(P_AT).remove(P_FP)
                    .remove(P_GUIDE_AT).remove(P_GUIDE_FP).remove(P_GUIDE_N).remove(P_ERR).remove(P_GUIDE_ERR).remove(P_GUIDE_TRY)
                    .remove(GuideActivity.P_CAT + "_" + CC).remove(GuideActivity.P_LANG + "_" + CC);
            if (CC.equals(p.getString(GuideActivity.P_CC, null))) {
                String prev = p.getString(P_PREV_CC, null);
                if (prev != null) ed.putString(GuideActivity.P_CC, prev);
                else ed.remove(GuideActivity.P_CC);
            }
            ed.remove(P_PREV_CC);
            String last = p.getString(GuideActivity.P_LAST, "");
            if (last.startsWith(CC + ":")) ed.remove(GuideActivity.P_LAST);
            Set<String> favs = p.getStringSet(GuideActivity.P_FAV, Collections.<String>emptySet());
            Set<String> keep = new HashSet<>();
            for (String f : favs) if (!f.startsWith(CC + ":")) keep.add(f);
            if (keep.size() != favs.size()) ed.putStringSet(GuideActivity.P_FAV, keep);
            if (SRC.equals(p.getString(GuideActivity.P_SRC_F, null))) ed.remove(GuideActivity.P_SRC_F);
            ed.commit();
            Profiles.prunePlaylistFavs(c, Collections.<String>emptySet());
            chFailAt = 0;
            guideFailAt = 0;
            memo = null;
            memoTag = null;
            chFile(c).delete();
            guideFile(c).delete();
            guideTmp(c).delete();
            File[] tmps = c.getCacheDir().listFiles();
            if (tmps != null) for (File f : tmps) if (f.getName().startsWith(CH_TMP)) f.delete();
        }
    }

    /**
     * "Reload now" in Settings: fetches the channels and the guide again, ignoring the daily schedule, and says
     * "412 channels · 380 with guide" (playlist thread). Throws when the list can't be downloaded (the saved
     * channels keep working); a guide that fails is named in the result.
     */
    static String reload(Context c) throws Failure {
        String url = url(c);
        if (url.isEmpty()) throw new Failure("No playlist is set", false);
        PlaylistParser.Result r;
        synchronized (FETCH_LOCK) {
            int mine = LIST_GEN.get();
            try {
                r = download(c, url, LIST_GEN, mine);
            } catch (Failure f) {
                if (mine == LIST_GEN.get()) { // not one stopped by a new link or Remove
                    chFailAt = System.currentTimeMillis();
                    note(c, url, P_ERR, f.getMessage());
                }
                throw f;
            }
            if (!writeChannels(c, url, r)) {
                if (!url.equals(url(c))) throw new Failure("The playlist was changed or removed meanwhile", false);
                note(c, url, P_ERR, STORE_FAILED);
                throw new Failure(STORE_FAILED, true);
            }
            chFailAt = 0;
        }
        String gUrl = guideLink(c, r);
        if (gUrl == null) return label(c) + "  ·  no guide";
        guideFailAt = 0;
        String gErr = ensureGuide(c, r, gUrl, true, true);
        Map<String, List<PlaylistParser.Prog>> g = guide(c, r, false, false, true);
        int n = 0;
        for (PlaylistParser.Entry e : r.channels) if (g.containsKey(PlaylistParser.guideKey(e))) n++;
        String s = label(c) + String.format(Locale.getDefault(), "  ·  %,d with guide", n);
        return gErr == null ? s : s + "  ·  guide: " + lower(gErr);
    }

    private static String lower(String s) {
        return s.length() > 1 && Character.isUpperCase(s.charAt(0)) && !Character.isUpperCase(s.charAt(1))
                ? Character.toLowerCase(s.charAt(0)) + s.substring(1) : s;
    }

    /** Records a problem for Settings, unless the playlist was replaced or removed meanwhile. */
    private static void note(Context c, String url, String key, String msg) {
        synchronized (CH_LOCK) {
            if (!url.isEmpty() && url.equals(url(c))) U.prefs(c).edit().putString(key, msg == null ? "" : msg).apply();
        }
    }

    // ------------------------------------------------------------------ channels

    /**
     * The playlist's channels from the disk cache, downloaded again when a day old or when the link changed.
     * Falls back to the last good copy when the download fails (Settings shows why); throws only when there is
     * nothing to show. With {@code allowFetch} it may download, so call it on {@link #BG} or another worker.
     */
    static PlaylistParser.Result channels(Context c, boolean allowFetch) throws Failure {
        String url = url(c);
        if (url.isEmpty()) throw new Failure("No playlist is set", false);
        Failure failed = null;
        if (allowFetch && stale(c, url)) {
            synchronized (FETCH_LOCK) {
                long now = System.currentTimeMillis();
                int mine = LIST_GEN.get();
                if (stale(c, url) && url.equals(url(c)) && now - chFailAt > RETRY_MS) {
                    try {
                        PlaylistParser.Result r = download(c, url, LIST_GEN, mine);
                        if (writeChannels(c, url, r)) { chFailAt = 0; return r; }
                        if (!url.equals(url(c))) throw new Failure("The playlist was changed or removed meanwhile", false);
                        chFailAt = now; // a full disk: don't download again right away, but show what came in
                        return r;
                    } catch (Failure e) {
                        // a download stopped by a new link or Remove says nothing about the new one
                        if (mine == LIST_GEN.get()) {
                            chFailAt = now;
                            note(c, url, P_ERR, e.getMessage());
                        }
                        failed = e;
                    }
                }
            }
        }
        PlaylistParser.Result m = cached(c, url);
        if (m != null) return m;
        throw failed != null ? failed : new Failure("The playlist hasn't loaded yet", true);
    }

    /** The saved copy of the current list without downloading anything, or null when there is none yet. */
    static PlaylistParser.Result cached(Context c) {
        String url = url(c);
        if (url.isEmpty()) return null;
        try { return cached(c, url); } catch (Failure f) { return null; }
    }

    private static boolean stale(Context c, String url) {
        return !hasCopy(c, url) || System.currentTimeMillis() - U.prefs(c).getLong(P_AT, 0) > REFRESH_MS;
    }

    private static boolean hasCopy(Context c, String url) {
        return PlaylistParser.fingerprint(url).equals(U.prefs(c).getString(P_FP, "")) && chFile(c).exists();
    }

    private static PlaylistParser.Result cached(Context c, String url) throws Failure {
        String fp = PlaylistParser.fingerprint(url);
        String tag;
        synchronized (CH_LOCK) {
            if (!hasCopy(c, url)) return null;
            tag = fp + "@" + U.prefs(c).getLong(P_AT, 0);
            PlaylistParser.Result m = memo;
            if (m != null && tag.equals(memoTag)) return m;
        }
        // read without the lock (a big list takes a moment); a file replaced meanwhile is still read whole
        PlaylistParser.Result m;
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(chFile(c)), StandardCharsets.UTF_8), 65536)) {
            m = PlaylistParser.parseM3u(br);
        } catch (IOException e) {
            if (!url.equals(url(c))) return null; // removed or replaced meanwhile
            throw new Failure("Couldn't read the saved playlist", true);
        } catch (OutOfMemoryError e) {
            throw new Failure("The playlist is too big for this TV's memory", false);
        }
        m.srcFp = fp;
        synchronized (CH_LOCK) {
            if (!hasCopy(c, url)) return null;
            String now = fp + "@" + U.prefs(c).getLong(P_AT, 0);
            if (!now.equals(tag)) { // a newer copy was written meanwhile
                PlaylistParser.Result n = memo;
                return n != null && now.equals(memoTag) ? n : m;
            }
            memo = m;
            memoTag = tag;
            return m;
        }
    }

    /**
     * Refreshes a day-old list and guide on the playlist thread, without waiting (Home). Queued once at a time.
     */
    static void refreshLater(Context c) {
        final Context app = c.getApplicationContext();
        if (!configured(app) || !REFRESH_QUEUED.compareAndSet(false, true)) return;
        BG.execute(() -> {
            REFRESH_QUEUED.set(false);
            try {
                PlaylistParser.Result r = channels(app, true);
                String g = guideLink(app, r);
                if (g != null) ensureGuide(app, r, g, false, false);
            } catch (Failure ignored) {
                // shown in Settings; nothing to do here
            }
        });
    }

    /**
     * Stores a downloaded list as the compact cache, unless the link was changed or removed meanwhile (checked
     * again under the lock that Remove takes, so a late download can't bring anything back).
     */
    private static boolean writeChannels(Context c, String url, PlaylistParser.Result r) {
        if (!url.equals(url(c))) return false;
        String fp = PlaylistParser.fingerprint(url);
        r.srcFp = fp;
        File tmp = null;
        try {
            tmp = File.createTempFile(CH_TMP, ".tmp", c.getCacheDir());
            try (BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8), 65536)) {
                PlaylistParser.writeM3u(r, w);
            }
        } catch (IOException e) {
            if (tmp != null) tmp.delete();
            return false;
        }
        synchronized (CH_LOCK) {
            if (!url.equals(url(c)) || !tmp.renameTo(chFile(c))) { tmp.delete(); return false; }
            long at = System.currentTimeMillis();
            SharedPreferences.Editor ed = U.prefs(c).edit().putString(P_FP, fp).putLong(P_AT, at).putInt(P_COUNT, r.channels.size()).remove(P_ERR);
            if (guideLink(c, r) == null) ed.remove(P_GUIDE_N).remove(P_GUIDE_ERR); // the provider dropped its guide
            ed.commit();
            memo = r;
            memoTag = fp + "@" + at;
            return true;
        }
    }

    private static PlaylistParser.Result download(Context c, String url, AtomicInteger gen, int mine) throws Failure {
        HttpURLConnection con = null;
        try {
            con = open(url, 30000);
            PlaylistParser.Result r;
            // closed, not only disconnected: a gzipped list holds an Inflater that only close() lets go of
            try (InputStream in = PlaylistParser.maybeGunzip(new PlaylistParser.Capped(guard(con.getInputStream(), gen, mine), MAX_LIST))) {
                r = PlaylistParser.parseM3u(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8), 65536));
            }
            if (r.notPlaylist) throw new Failure("That link isn't an M3U playlist", false);
            if (r.hlsStream) throw new Failure("That link is a single video stream, not a list of channels", false);
            if (r.channels.isEmpty()) throw new Failure(r.skippedVod > 0 ? "It only has films and series, no live channels" : "No live channels found in it", false);
            r.srcFp = PlaylistParser.fingerprint(url);
            return r;
        } catch (Failure f) {
            throw f;
        } catch (IOException e) {
            throw failure(c, e);
        } catch (OutOfMemoryError e) {
            throw new Failure("The playlist is too big for this TV's memory", false);
        } catch (Exception e) {
            throw new Failure("Couldn't read it", true);
        } finally {
            if (con != null) con.disconnect();
        }
    }

    /**
     * A showable reason for a failed download. Only what may pass on its own (offline, timeouts, a dropped
     * connection) is temporary; a typo in the address or a certificate problem won't fix itself.
     */
    private static Failure failure(Context c, IOException e) {
        String m = e.getMessage();
        if ("too large".equals(m)) return new Failure("That link is too large to be a playlist", false);
        if ("aborted".equals(m)) return new Failure("The playlist was changed or removed meanwhile", false);
        if (e instanceof MalformedURLException) return new Failure("That isn't a valid web address", false);
        if (e instanceof UnknownHostException) {
            return online(c) ? new Failure("Couldn't find that server (check the address)", false)
                    : new Failure("The TV is offline right now", true);
        }
        if (e instanceof javax.net.ssl.SSLException && !dropped(e)) {
            return new Failure("The secure connection failed (if your provider only works over plain HTTP, use http://)", false);
        }
        return new Failure("Couldn't reach it right now", true);
    }

    /**
     * Whether a TLS error is really a dropped connection (Wi-Fi gone, the server hung up), which may pass, unlike a
     * certificate problem or a server that doesn't speak https at all. Android reports a reset mid-download as a
     * plain SSLException ("Read error ... Connection reset by peer").
     */
    static boolean dropped(Throwable e) {
        boolean plain = e.getClass() == javax.net.ssl.SSLException.class;
        Throwable t = e;
        for (int i = 0; t != null && i < 8; t = t.getCause(), i++) {
            String m = t.getMessage() == null ? "" : t.getMessage().toLowerCase(Locale.ROOT);
            if (t instanceof java.security.cert.CertificateException || m.contains("wrong_version_number")
                    || m.contains("plaintext") || m.contains("unrecognized ssl message")) return false;
            if (t instanceof java.net.SocketException || t instanceof java.io.EOFException
                    || t instanceof java.io.InterruptedIOException) return true;
            if (m.contains("reset by peer") || m.contains("closed by peer") || m.contains("broken pipe")
                    || m.contains("connection closed")) return true;
        }
        return plain;
    }

    /** Whether the TV has a working internet connection (so a name that doesn't resolve is a typo, not a hiccup). */
    private static boolean online(Context c) {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            android.net.Network n = cm.getActiveNetwork();
            android.net.NetworkCapabilities nc = n == null ? null : cm.getNetworkCapabilities(n);
            return nc != null && nc.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (Exception e) {
            return true;
        }
    }

    /** Stops a download at its next read once the playlist or guide link it was for has changed. */
    private static InputStream guard(InputStream in, final AtomicInteger gen, final int mine) {
        return new FilterInputStream(in) {
            @Override public int read() throws IOException {
                if (gen.get() != mine) throw new IOException("aborted");
                return super.read();
            }
            @Override public int read(byte[] b, int off, int len) throws IOException {
                if (gen.get() != mine) throw new IOException("aborted");
                return super.read(b, off, len);
            }
        };
    }

    /** Opens a link, following redirects between http and https too (HttpURLConnection won't by itself). */
    private static HttpURLConnection open(String url, int readMs) throws IOException, Failure {
        String u = url;
        for (int hop = 0; hop < 6; hop++) {
            URL target;
            try {
                target = new URL(u);
            } catch (MalformedURLException e) {
                throw new Failure(hop == 0 ? "That isn't a valid web address" : "The server sent a broken redirect", false);
            }
            String proto = target.getProtocol();
            if (!"http".equals(proto) && !"https".equals(proto)) throw new Failure("That link isn't a web address", false);
            HttpURLConnection con;
            int code;
            try {
                con = (HttpURLConnection) target.openConnection();
            } catch (IllegalArgumentException e) {
                throw new Failure("That isn't a valid web address", false);
            }
            try {
                con.setInstanceFollowRedirects(false);
                con.setConnectTimeout(12000);
                con.setReadTimeout(readMs);
                con.setRequestProperty("User-Agent", UA);
                code = con.getResponseCode();
            } catch (IOException | RuntimeException e) {
                con.disconnect();
                if (e instanceof IOException) throw (IOException) e;
                throw new Failure("That isn't a valid web address", false);
            }
            if (code >= 300 && code < 400 && code != 304) {
                String loc = con.getHeaderField("Location");
                con.disconnect();
                if (loc == null) throw new Failure("The server sent an empty redirect", false);
                try {
                    u = new URL(target, loc).toString();
                } catch (MalformedURLException e) {
                    throw new Failure("The server sent a broken redirect", false);
                }
                continue;
            }
            if (code != 200) {
                con.disconnect();
                boolean again = code >= 500 || code == 408 || code == 429;
                throw new Failure("The server answered HTTP " + code + (code == 401 || code == 403 ? " (check your login or subscription)"
                        : code == 404 ? " (not found: check the link)" : ""), again);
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
        if (!current(c, r)) return Collections.emptyMap();
        String gUrl = guideLink(c, r);
        if (gUrl == null) return Collections.emptyMap();
        if (allowFetch) ensureGuide(c, r, gUrl, wait, false);
        String fp = PlaylistParser.fingerprint(gUrl + "\n" + url(c));
        File f = guideFile(c);
        if (!fp.equals(U.prefs(c).getString(P_GUIDE_FP, "")) || !f.exists()) return Collections.emptyMap();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8), 65536)) {
            return PlaylistParser.readGuide(br, System.currentTimeMillis() / 1000, nowOnly);
        } catch (IOException | OutOfMemoryError e) {
            return Collections.emptyMap();
        }
    }

    /** Whether a list still belongs to the playlist that is set (not one removed or replaced meanwhile). */
    private static boolean current(Context c, PlaylistParser.Result r) {
        String u = url(c);
        return r != null && !u.isEmpty() && PlaylistParser.fingerprint(u).equals(r.srcFp);
    }

    /** The guide link set in phone setup, else the one named inside the playlist, else null. */
    private static String guideLink(Context c, PlaylistParser.Result r) {
        String g = guideUrl(c);
        if (g.isEmpty() && r != null && r.tvgUrl != null) g = r.tvgUrl;
        return g.isEmpty() || r == null ? null : g;
    }

    /**
     * Downloads the guide when it is missing or a day old ({@code force}: always). Returns a showable reason when
     * that failed, else null. Work queued for a playlist that was removed or replaced meanwhile does nothing.
     */
    private static String ensureGuide(Context c, PlaylistParser.Result r, String gUrl, boolean wait, boolean force) {
        int gen = GUIDE_GEN.get();
        if (!current(c, r)) return null;
        String fp = PlaylistParser.fingerprint(gUrl + "\n" + url(c));
        if (!force && skipGuide(c, fp)) return null;
        if (!(wait ? lock() : GUIDE_LOCK.tryLock())) return null;
        try {
            if (gen != GUIDE_GEN.get() || !current(c, r)) return null;
            if (!force && skipGuide(c, fp)) return null;
            U.prefs(c).edit().putLong(P_GUIDE_TRY, System.currentTimeMillis()).commit();
            String why;
            try {
                why = downloadGuide(c, gUrl, fp, r, gen);
                if (why == null) guideFailAt = 0;
                return why;
            } catch (Failure f) {
                why = f.getMessage();
            } catch (OutOfMemoryError e) {
                why = "The guide is too big for this TV's memory";
            } catch (IOException e) {
                why = failure(c, e).getMessage();
            } catch (Exception e) {
                why = "Couldn't read the guide"; // nothing logged: the message could name the link
            }
            if (gen == GUIDE_GEN.get()) { // not one stopped by a new link or Remove
                guideFailAt = System.currentTimeMillis();
                if (current(c, r)) note(c, url(c), P_GUIDE_ERR, why);
            }
            return why;
        } finally {
            U.prefs(c).edit().remove(P_GUIDE_TRY).apply();
            GUIDE_LOCK.unlock();
        }
    }

    private static boolean skipGuide(Context c, String fp) {
        SharedPreferences p = U.prefs(c);
        long now = System.currentTimeMillis();
        if (now - guideFailAt < RETRY_MS) return true;
        // the app didn't survive the last attempt (out of memory, say): don't crash-loop on it
        long tried = p.getLong(P_GUIDE_TRY, 0);
        if (tried > 0 && tried < STARTED && now - tried < CUT_RETRY_MS) return true;
        return fp.equals(p.getString(P_GUIDE_FP, "")) && guideFile(c).exists() && now - p.getLong(P_GUIDE_AT, 0) < REFRESH_MS;
    }

    private static boolean lock() {
        try { GUIDE_LOCK.lockInterruptibly(); return true; } catch (InterruptedException e) { return false; }
    }

    private static final String GUIDE_CUT = "It broke off before the end, so some channels may be missing; it tries again in a few hours";
    private static final String GUIDE_CUT_AGAIN = "It broke off before the end again, so some channels may be missing; it tries again tomorrow";
    private static final String GUIDE_BIG = "It's too big to read in full, so some channels may be missing";

    /** Returns null when the whole guide was read, or why it came up short (what was read is still kept). */
    private static String downloadGuide(Context c, String gUrl, String fp, PlaylistParser.Result r, int gen) throws Exception {
        PlaylistParser.Want want = PlaylistParser.want(r.channels);
        Map<String, List<PlaylistParser.Prog>> g;
        String[] cut = {null};
        HttpURLConnection con = open(gUrl, 60000);
        // caps on what is sent and on the unpacked XML: a plain (not gzipped) guide may be several hundred MB.
        // Both closed: the gzip layer holds an Inflater that only its own close() lets go of.
        try (InputStream raw = guard(con.getInputStream(), GUIDE_GEN, gen);
             InputStream in = new PlaylistParser.Capped(PlaylistParser.maybeGunzip(new PlaylistParser.Capped(raw, MAX_GUIDE_RAW)), MAX_GUIDE_XML)) {
            XmlPullParser xp = Xml.newPullParser();
            try { xp.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false); } catch (Exception ignored) {}
            // tolerate stray HTML entities (&nbsp; ...) that some guides contain
            try { xp.setFeature("http://xmlpull.org/v1/doc/features.html#relaxed", true); } catch (Exception ignored) {}
            xp.setInput(in, null);
            long now = System.currentTimeMillis() / 1000;
            g = PlaylistParser.parseXmltv(xp, want, now, now + GUIDE_AHEAD_S, cut);
        } finally {
            con.disconnect();
        }
        if (gen != GUIDE_GEN.get()) return null; // link changed or playlist removed meanwhile
        int matched = 0;
        for (PlaylistParser.Entry e : r.channels) if (g.containsKey(PlaylistParser.guideKey(e))) matched++;
        File tmp = guideTmp(c);
        try {
            try (BufferedWriter w = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8), 65536)) {
                PlaylistParser.writeGuide(g, w);
            }
            synchronized (CH_LOCK) {
                if (gen != GUIDE_GEN.get() || !current(c, r) || !fp.equals(PlaylistParser.fingerprint(gUrl + "\n" + url(c)))) return null;
                if (!tmp.renameTo(guideFile(c))) throw new IOException("rename");
                // a guide that broke off is kept and tried again in a few hours, once; one over the size cap
                // or that broke off twice in a row waits the usual day (or Reload now)
                SharedPreferences p = U.prefs(c);
                String before = fp.equals(p.getString(P_GUIDE_FP, "")) ? p.getString(P_GUIDE_ERR, "") : "";
                String why;
                boolean soon = false;
                if (cut[0] == null) why = null;
                else if ("big".equals(cut[0])) why = GUIDE_BIG;
                else if (GUIDE_CUT.equals(before) || GUIDE_CUT_AGAIN.equals(before)) why = GUIDE_CUT_AGAIN;
                else { why = GUIDE_CUT; soon = true; }
                long at = System.currentTimeMillis() - (soon ? REFRESH_MS - CUT_RETRY_MS : 0);
                SharedPreferences.Editor ed = U.prefs(c).edit().putString(P_GUIDE_FP, fp).putLong(P_GUIDE_AT, at).putInt(P_GUIDE_N, matched);
                if (why == null) ed.remove(P_GUIDE_ERR); else ed.putString(P_GUIDE_ERR, why);
                ed.commit();
                return why;
            }
        } finally {
            tmp.delete();
        }
    }
}
