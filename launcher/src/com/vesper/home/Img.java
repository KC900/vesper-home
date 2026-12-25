package com.vesper.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.text.TextUtils;
import android.util.Log;
import android.util.LruCache;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Tiny image loader: memory cache + disk cache, background threads, no libraries. Since 1.6.0 pictures from disk
 * are decoded on their own threads, never stuck behind downloads; requests for the same picture at the same size
 * share one job; the hero and cards on screen go first; work for a screen that closed is dropped; and full-screen
 * backdrops have their own share of memory, so they can't push the posters out.
 */
final class Img {
    interface Cb { void done(Bitmap b); }

    private static final String TAG = "VesperImg";
    private static final int START_KB = (int) Math.min(48 * 1024, Runtime.getRuntime().maxMemory() / 1024 / 6);
    private static final int START_BIG_KB = Split.kb(START_KB, Split.wallKb(1920));
    /** Posters, cards, logos and photos. */
    private static final LruCache<String, Bitmap> mem = new LruCache<String, Bitmap>(Math.max(1, START_KB - START_BIG_KB)) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount() / 1024; }
    };
    /** Backdrops and wallpapers (at least {@link Split#BIG_W} wide). */
    private static final LruCache<String, Bitmap> big = new LruCache<String, Bitmap>(Math.max(1, START_BIG_KB)) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount() / 1024; }
    };

    private static LruCache<String, Bitmap> cacheFor(int reqW) {
        return reqW >= Split.BIG_W ? big : mem;
    }

    private Img() {}

    /** TMDB serves several sizes; ask for one that suits the place it's shown. */
    static String sized(String uri, String size) {
        if (uri == null) return null;
        int i = uri.indexOf("image.tmdb.org/t/p/");
        if (i < 0) return uri;
        int start = i + "image.tmdb.org/t/p/".length();
        int end = uri.indexOf('/', start);
        if (end < 0) return uri;
        return uri.substring(0, start) + size + uri.substring(end);
    }

    /** Sizes the picture cache for the TV's memory (see {@link Budget}). */
    static void fitTo(boolean lowRam, boolean midRam) {
        int kb = Budget.kb(lowRam ? Budget.LOW : midRam ? Budget.MID : Budget.HIGH, Runtime.getRuntime().maxMemory() / 1024);
        if (kb <= 0) return;
        int bigKb = Split.kb(kb, Split.wallKb(HomeActivity.WALL_W));
        if (bigKb != big.maxSize()) big.resize(Math.max(1, bigKb));
        if (kb - bigKb != mem.maxSize()) mem.resize(Math.max(1, kb - bigKb));
    }

    /**
     * The backdrops' share of the picture budget: room for two full-screen pictures (the one shown and the next),
     * between 30 and 50% of it; posters and cards keep the rest. Plain Java, for the host checks.
     */
    static final class Split {
        /** Pictures at least this wide are backdrops. */
        static final int BIG_W = 900;

        private Split() {}

        static int kb(int totalKb, int wallKb) {
            int want = 2 * wallKb + 256;
            return Math.max(totalKb * 3 / 10, Math.min(totalKb / 2, want));
        }

        /** One 16:9 ARGB picture {@code w} wide, in KB. */
        static int wallKb(int w) {
            return (int) ((long) w * (w * 9 / 16) * 4 / 1024);
        }
    }

    /**
     * How much of the TV's memory pictures may take: at most 24 MB on a low-RAM TV, 32 MB on a 2 GB one (see
     * U.midRam), 48 MB on others, and never more than a share of the app's heap. Plain Java, for the host checks.
     */
    static final class Budget {
        static final int LOW = 0, MID = 1, HIGH = 2;

        private Budget() {}

        static int kb(int tier, long heapKb) {
            if (tier == LOW) return (int) Math.min(24 * 1024, heapKb / 8);
            if (tier == MID) return (int) Math.min(32 * 1024, heapKb / 7);
            return (int) Math.min(48 * 1024, heapKb / 6);
        }
    }

    /** Android is short of memory while Home is on screen: drop the older half of the cached pictures. */
    static void trimHalf() {
        mem.trimToSize(mem.maxSize() / 2);
        big.trimToSize(big.maxSize() / 2);
    }

    /** Hands back the cached pictures, the fitted service logos included. */
    static void clear() {
        mem.evictAll();
        big.evictAll();
        LogoFit.clear();
    }

    static Bitmap cached(String uri, int reqW) {
        return uri == null ? null : cacheFor(reqW).get(uri + "@" + reqW);
    }

    /** A picture for a place on screen; {@code cb} gets it (or null) on the main thread. */
    static void load(Context c, String uri, int reqW, Cb cb) {
        load(c, uri, reqW, Lane.SHOWN, null, null, cb);
    }

    /**
     * As above, with how urgent it is ({@link Lane#HERO}, SHOWN or AHEAD), who asked ({@code owner}: {@link #cancel}
     * drops what it still waits for) and where it goes ({@code target}, say the ImageView: a newer request for the
     * same target replaces this one, and only the newest is answered). An AHEAD request can be dropped unanswered
     * when too much is waiting: ask again once it's on screen.
     */
    static void load(Context c, String uri, int reqW, int prio, Object owner, Object target, Cb cb) {
        load(c, uri, reqW, prio, owner, target, true, cb);
    }

    /** As above; {@code download} false: only a picture already on the TV, else null (no network). */
    static void load(Context c, String uri, int reqW, int prio, Object owner, Object target, boolean download, Cb cb) {
        Lane.Waiter w = new Lane.Waiter(owner, target, cb, reqW);
        synchronized (CURRENT) {
            w.id = ++lastId;
            if (target != null) CURRENT.put(target, w.id); // a number, not the waiter: it holds the target
            int[] gen = owner == null ? null : OWNER_GEN.get(owner);
            w.gen = gen == null ? 0 : gen[0];
        }
        if (target != null) {
            DECODE.forget(target);
            FETCH.forget(target);
        }
        if (TextUtils.isEmpty(uri)) { cb.done(null); return; }
        Bitmap hit = cached(uri, reqW);
        if (hit != null) { cb.done(hit); return; }
        start(c);
        // dropped work isn't answered (see above): its waiters are simply let go
        DECODE.add(uri + "@" + reqW + (download ? "" : "#disk"), prio, w, new Want(c.getApplicationContext(), uri, reqW, download));
    }

    /** Only downloads a picture to the TV's storage, after everything else, and makes nothing ready in memory (1.9.2, low-RAM TVs). */
    static void toDisk(Context c, String uri) {
        if (TextUtils.isEmpty(uri) || !uri.startsWith("http")) return;
        start(c);
        FETCH.forward(uri, Lane.AHEAD, new ArrayList<>(), new Want(c.getApplicationContext(), uri, 0, true));
    }

    /**
     * Nothing is wanted for {@code target} any more (a card taken off its row): its requests are let go, and an
     * answer already on its way is dropped (1.6.0-beta.3).
     */
    static void forget(Object target) {
        if (target == null) return;
        synchronized (CURRENT) {
            CURRENT.remove(target);
        }
        DECODE.forget(target);
        FETCH.forget(target);
    }

    /** {@code owner} no longer wants what it asked for (its screen closed or shows something else). */
    static void cancel(Object owner) {
        if (owner == null) return;
        synchronized (CURRENT) {
            int[] gen = OWNER_GEN.get(owner);
            if (gen == null) OWNER_GEN.put(owner, gen = new int[1]);
            gen[0]++;
        }
        DECODE.cancel(owner);
        FETCH.cancel(owner);
    }

    /**
     * The newest request per target (its id), and each owner's generation (bumped by cancel): older answers are
     * dropped. Weak keys, and values that don't point back at them, so a view that's gone is let go.
     */
    private static final Map<Object, Long> CURRENT = new WeakHashMap<>();
    private static long lastId;
    private static final Map<Object, int[]> OWNER_GEN = new WeakHashMap<>();

    private static final class Want {
        final Context app;
        final String uri;
        final int reqW;
        /** False: only a picture already on the TV (see {@link #load(Context, String, int, int, Object, Object, boolean, Cb)}). */
        final boolean download;

        Want(Context app, String uri, int reqW, boolean download) {
            this.app = app;
            this.uri = uri;
            this.reqW = reqW;
            this.download = download;
        }
    }

    /** Decoding from disk: two threads, one on a low-RAM TV (pictures from the TV's storage come back fast). */
    private static final Lane DECODE = new Lane(64);
    /** Downloads: three threads; a finished download goes back to decoding. */
    private static final Lane FETCH = new Lane(32);
    private static boolean started;

    private static synchronized void start(Context c) {
        if (started) return;
        started = true;
        int decoders = U.lowRam(c) ? 1 : 2;
        for (int i = 0; i < decoders; i++) worker("VesperImgDecode" + i, Img::decodeLoop);
        for (int i = 0; i < 3; i++) worker("VesperImgFetch" + i, Img::fetchLoop);
    }

    private static void worker(String name, Runnable loop) {
        Thread t = new Thread(loop, name);
        t.setDaemon(true);
        t.start();
    }

    private static void decodeLoop() {
        while (true) {
            Lane.Job j;
            try {
                j = DECODE.take();
            } catch (InterruptedException e) {
                return;
            }
            Want w = (Want) j.data;
            Bitmap b = null;
            boolean download = false;
            try {
                b = cached(w.uri, w.reqW);
                if (b == null) {
                    if (needsDownload(w.app, w.uri)) download = w.download; // else: not on the TV, answered with null
                    else b = loadSync(w.app, w.uri, w.reqW, false);
                }
            } catch (Throwable t) {
                Log.w(TAG, "image decode failed: " + t.getClass().getSimpleName());
            }
            List<Lane.Waiter> ws = DECODE.finish(j);
            if (download) {
                ws = stillWanted(ws);
                if (!ws.isEmpty()) FETCH.forward(w.uri, j.prio, ws, new Want(w.app, w.uri, 0, true));
            } else {
                answer(ws, b);
            }
        }
    }

    private static void fetchLoop() {
        while (true) {
            Lane.Job j;
            try {
                j = FETCH.take();
            } catch (InterruptedException e) {
                return;
            }
            Want w = (Want) j.data;
            boolean ok = false;
            try {
                File f = file(w.app, w.uri);
                if (!f.exists() || f.length() == 0) fetch(w.app, w.uri, f);
                ok = f.exists() && f.length() > 0;
            } catch (Throwable t) {
                Log.w(TAG, "image download failed: " + t.getClass().getSimpleName()); // never the link
            }
            List<Lane.Waiter> ws = FETCH.finish(j);
            if (!ok) {
                answer(ws, null);
                continue;
            }
            ws = stillWanted(ws);
            // back to decoding: once per size asked for
            Map<Integer, List<Lane.Waiter>> bySize = new HashMap<>();
            for (Lane.Waiter x : ws) {
                List<Lane.Waiter> l = bySize.get(x.arg);
                if (l == null) bySize.put(x.arg, l = new ArrayList<>());
                l.add(x);
            }
            for (Map.Entry<Integer, List<Lane.Waiter>> e : bySize.entrySet()) {
                DECODE.forward(w.uri + "@" + e.getKey(), j.prio, e.getValue(), new Want(w.app, w.uri, e.getKey(), true));
            }
        }
    }

    /**
     * The waiters a newer request for their target, or their owner's cancel, hasn't replaced: only those move on to
     * the next lane (1.6.0-beta.3). Moving on never replaces anything: see {@link Lane#forward}.
     */
    private static List<Lane.Waiter> stillWanted(List<Lane.Waiter> ws) {
        List<Lane.Waiter> out = new ArrayList<>(ws.size());
        synchronized (CURRENT) {
            for (Lane.Waiter w : ws) if (wanted(w)) out.add(w);
        }
        return out;
    }

    /** Under the CURRENT lock: the newest request for its target, and its owner hasn't cancelled since. */
    private static boolean wanted(Lane.Waiter w) {
        Long cur = w.target == null ? null : CURRENT.get(w.target);
        if (w.target != null && (cur == null || cur != w.id)) return false;
        int[] gen = w.owner == null ? null : OWNER_GEN.get(w.owner);
        return gen == null || gen[0] == w.gen;
    }

    /** Hands {@code b} to everyone still waiting for it, on the main thread; replaced or cancelled ones are skipped. */
    private static void answer(final List<Lane.Waiter> ws, final Bitmap b) {
        if (ws.isEmpty()) return;
        U.MAIN.post(() -> {
            for (Lane.Waiter w : ws) {
                synchronized (CURRENT) {
                    if (!wanted(w)) continue;
                }
                ((Cb) w.cb).done(b);
            }
        });
    }

    /** Not on this TV's storage yet (a file of the app's own never needs downloading). */
    private static boolean needsDownload(Context c, String uri) throws Exception {
        if (uri.startsWith("file://")) return false;
        File f = file(c, uri);
        return !f.exists() || f.length() == 0;
    }

    static Bitmap loadSync(Context c, String uri, int reqW) {
        return loadSync(c, uri, reqW, true);
    }

    /** {@code download}: fetch it when it isn't on the TV yet (false: only what's on disk). */
    private static Bitmap loadSync(Context c, String uri, int reqW, boolean download) {
        if (TextUtils.isEmpty(uri)) return null;
        String key = uri + "@" + reqW;
        Bitmap hit = cacheFor(reqW).get(key);
        if (hit != null) return hit;
        // A file of this app's own (your wallpapers) is read where it is: not copied into the cache, never deleted.
        final boolean own = uri.startsWith("file://");
        try {
            File f = own ? ownFile(c, uri) : file(c, uri);
            if (f == null) return null;
            if (!own && (!f.exists() || f.length() == 0)) {
                if (!download) return null;
                fetch(c, uri, f);
            }
            if (!f.exists()) return null;
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            int sample = 1;
            while (o.outWidth / (sample * 2) >= reqW) sample *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            // Always decode in 32-bit ARGB_8888 so dark movie gradients stay free of 16-bit banding on 4K TVs.
            o.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            // Power-of-two sampling can leave a picture far bigger than needed (a 2000 px poster for a
            // 160 px card); scale it to the exact size so memory matches what's on screen.
            if (b != null && b.getWidth() > reqW * 1.2f) {
                int h = Math.max(1, Math.round(b.getHeight() * reqW / (float) b.getWidth()));
                Bitmap s = Bitmap.createScaledBitmap(b, reqW, h, true);
                if (s != b) b.recycle();
                b = s;
            }
            if (b != null && reqW >= Split.BIG_W) b.prepareToDraw();
            if (b != null) cacheFor(reqW).put(key, b);
            else if (!own) f.delete();
            return b;
        } catch (Throwable t) {
            Log.w(TAG, "image load failed: " + t.getClass().getSimpleName()); // never the link: it can carry a login
            return null;
        }
    }

    /** A picture as it was downloaded, for the phone's page (1.9.2): from the disk, or fetched now. Null: no such picture. */
    static byte[] bytes(Context c, String uri) {
        if (TextUtils.isEmpty(uri) || !uri.startsWith("https://")) return null;
        try {
            File f = file(c, uri);
            if (!f.exists() || f.length() == 0) fetch(c, uri, f);
            return java.nio.file.Files.readAllBytes(f.toPath());
        } catch (Throwable t) {
            return null;
        }
    }

    /** A file:// link to a file in this app's own storage, or null for anything else. */
    private static File ownFile(Context c, String uri) {
        try {
            File f = new File(Uri.parse(uri).getPath()).getCanonicalFile();
            String base = c.getFilesDir().getCanonicalPath() + File.separator;
            return f.getPath().startsWith(base) ? f : null;
        } catch (Exception e) {
            return null;
        }
    }

    static File file(Context c, String uri) throws Exception {
        File dir = new File(c.getCacheDir(), "img");
        if (!dir.exists()) dir.mkdirs();
        MessageDigest md = MessageDigest.getInstance("MD5");
        byte[] d = md.digest(uri.getBytes("UTF-8"));
        StringBuilder sb = new StringBuilder();
        for (byte x : d) sb.append(String.format("%02x", x));
        return new File(dir, sb.toString());
    }

    private static final java.util.Set<String> activeParts = java.util.Collections.synchronizedSet(new java.util.HashSet<String>());
    /** A finished file takes its place, or the trim deletes, one at a time (1.9.0). */
    private static final Object DISK_LOCK = new Object();
    private static final java.util.concurrent.atomic.AtomicBoolean trimQueued = new java.util.concurrent.atomic.AtomicBoolean();
    /** After a write, the store is trimmed again within this long, once however many writes come (1.9.0). */
    static final long TRIM_AFTER_MS = 60_000L;

    /** A finished .part file in its place; a file it replaces is never half-written. */
    private static void publish(File tmp, File out) {
        synchronized (DISK_LOCK) {
            if (!tmp.renameTo(out)) tmp.delete();
        }
    }

    /**
     * TMDB's answers (Streaming), into the same store as the pictures: written to a .part file first, then put in
     * place, so neither a reader nor the trim meets half an answer (1.9.0).
     */
    static void save(Context c, File out, byte[] data) throws Exception {
        File tmp = File.createTempFile("json_", ".part", out.getParentFile());
        activeParts.add(tmp.getName());
        try {
            try (OutputStream os = new FileOutputStream(tmp)) {
                os.write(data);
            }
            publish(tmp, out);
        } catch (Throwable t) {
            tmp.delete();
            throw t;
        } finally {
            activeParts.remove(tmp.getName());
        }
        trimSoon(c);
    }

    /** The store grew: trimmed again soon, so it keeps to {@link Disk#MAX} while Home or the screensaver runs (1.9.0). */
    static void trimSoon(Context c) {
        if (!trimQueued.compareAndSet(false, true)) return;
        final Context app = c.getApplicationContext();
        U.MAIN.postDelayed(() -> {
            trimQueued.set(false);
            trim(app);
        }, TRIM_AFTER_MS);
    }

    private static void fetch(Context c, String uri, File out) throws Exception {
        File tmp = File.createTempFile("img_", ".part", out.getParentFile());
        activeParts.add(tmp.getName());
        InputStream in = null;
        HttpURLConnection con = null;
        try {
            if (uri.startsWith("http://") || uri.startsWith("https://")) {
                URL url = new URL(uri);
                for (int hop = 0; hop < 4; hop++) {
                    con = (HttpURLConnection) url.openConnection();
                    con.setConnectTimeout(7000);
                    con.setReadTimeout(12000);
                    con.setInstanceFollowRedirects(true);
                    con.setRequestProperty("User-Agent", "VesperHome/1.0 (Android TV)");
                    int code = con.getResponseCode();
                    if (code >= 300 && code < 400 && con.getHeaderField("Location") != null) {
                        url = new URL(url, con.getHeaderField("Location"));
                        con.disconnect();
                        continue;
                    }
                    if (code != 200) throw new Exception("HTTP " + code);
                    break;
                }
                in = con.getInputStream();
            } else {
                in = c.getContentResolver().openInputStream(Uri.parse(uri));
            }
            if (in == null) { tmp.delete(); return; } // nothing came: no half file left behind
            try (OutputStream os = new FileOutputStream(tmp)) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
            }
            publish(tmp, out);
        } catch (Throwable t) {
            tmp.delete();
            throw t;
        } finally {
            activeParts.remove(tmp.getName());
            if (in != null) try { in.close(); } catch (Exception ignored) {}
            if (con != null) con.disconnect();
        }
        trimSoon(c);
    }

    /**
     * Keeps the disk cache tidy: files older than two weeks go, then the oldest until the rest fits in {@link Disk#MAX},
     * and stale orphaned .part files; never a download in progress. Home and the screensaver both call it, and
     * {@link #trimSoon} after writes. One at a time, and never while a finished file takes its place; a file that was
     * written again since it was looked at stays.
     */
    static void trim(Context c) {
        U.IMG.execute(() -> {
            synchronized (DISK_LOCK) {
                File dir = new File(c.getCacheDir(), "img");
                File[] fs = dir.listFiles();
                if (fs == null) return;
                int n = fs.length;
                String[] names = new String[n];
                long[] sizes = new long[n], modified = new long[n];
                boolean[] active = new boolean[n];
                for (int i = 0; i < n; i++) {
                    names[i] = fs[i].getName();
                    sizes[i] = fs[i].length();
                    modified[i] = fs[i].lastModified();
                    active[i] = activeParts.contains(names[i]);
                }
                boolean[] gone = Disk.plan(names, sizes, modified, active, System.currentTimeMillis(), Disk.MAX);
                for (int i = 0; i < n; i++) {
                    if (gone[i] && !activeParts.contains(names[i]) && fs[i].lastModified() == modified[i]) fs[i].delete();
                }
            }
        });
    }

    /** The picture cache on the TV's storage (1.9.0). Plain Java, for the host checks. */
    static final class Disk {
        /** Its room: past it, the oldest files go first. Pictures and TMDB's answers. */
        static final long MAX = 256L * 1024 * 1024;
        /** Files older than this go anyway; a half-done download nobody's writing, once it's this old. */
        static final long AGE_MS = 14L * 24 * 3600 * 1000, PART_AGE_MS = 5L * 60 * 1000;

        private Disk() {}

        /**
         * Which cached files go ({@link #trim}): finished ones older than two weeks, then the oldest finished ones until
         * what stays (downloads on their way included) fits in {@code max}; a .part file only when nobody's writing
         * it and it's five minutes old.
         */
        static boolean[] plan(String[] names, long[] sizes, long[] modified, boolean[] active, long now, long max) {
            int n = names.length;
            boolean[] gone = new boolean[n];
            long total = 0;
            List<Integer> finished = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                if (names[i].endsWith(".part")) {
                    gone[i] = !active[i] && modified[i] < now - PART_AGE_MS;
                } else {
                    gone[i] = modified[i] < now - AGE_MS;
                    if (!gone[i]) finished.add(i);
                }
                if (!gone[i]) total += sizes[i];
            }
            java.util.Collections.sort(finished, (x, y) -> Long.compare(modified[x], modified[y])); // the oldest first
            for (int k = 0; k < finished.size() && total > max; k++) {
                int i = finished.get(k);
                gone[i] = true;
                total -= sizes[i];
            }
            return gone;
        }
    }

    // ------------------------------------------------------------------ the lanes' queue (plain Java)

    /**
     * A queue of picture work: one job per key however many wait for it, the most urgent first (the oldest among
     * equals), at most {@code cap} waiting, of which only AHEAD work is dropped (the oldest first). A newer
     * request for the same target replaces the older one; an owner can let go of all it asked for. Work nobody waits
     * for any more is dropped before it starts; work that never had anyone waiting (Img.toDisk) stays. Plain Java, for the
     * host checks.
     */
    static final class Lane {
        static final int AHEAD = 0, SHOWN = 1, HERO = 2;
        /** Cards of a row not laid out yet: the first this many count as on screen. */
        static final int GUESS = 7;

        static final class Waiter {
            final Object owner, target, cb;
            /** The size asked for (pictures: its width). */
            final int arg;
            /** The owner's generation when asked (see Img.cancel), and this request's number. */
            int gen;
            long id;

            Waiter(Object owner, Object target, Object cb, int arg) {
                this.owner = owner;
                this.target = target;
                this.cb = cb;
                this.arg = arg;
            }
        }

        static final class Job {
            final String key;
            final Object data;
            int prio;
            long seq;
            boolean running;
            final List<Waiter> waiters = new ArrayList<>();

            Job(String key, Object data) {
                this.key = key;
                this.data = data;
            }
        }

        private final Map<String, Job> jobs = new HashMap<>();
        private final int cap;
        private long seq;
        private int queued;

        Lane(int cap) {
            this.cap = cap;
        }

        /** Adds {@code w} to the job for {@code key} (new: with {@code data}); returns any waiters dropped to keep in bounds. */
        synchronized List<Waiter> add(String key, int prio, Waiter w, Object data) {
            List<Waiter> one = new ArrayList<>(1);
            one.add(w);
            return addAll(key, prio, one, data, true);
        }

        /**
         * Waiters moving on from the other lane (a download done, back to decoding; or on to downloading). Unlike a
         * new request they replace nothing: a newer request for the same target, asked for while these were between
         * the lanes, must stay (before 1.6.0-beta.3 it was dropped and the card got no picture).
         */
        synchronized List<Waiter> forward(String key, int prio, List<Waiter> ws, Object data) {
            return addAll(key, prio, ws, data, false);
        }

        private List<Waiter> addAll(String key, int prio, List<Waiter> ws, Object data, boolean replace) {
            // a new request: the target's older requests go; its job for this same key stays (and keeps its place)
            if (replace) for (Waiter w : ws) if (w.target != null) forgetLocked(w.target, key);
            Job j = jobs.get(key);
            if (j == null) {
                j = new Job(key, data);
                j.prio = prio;
                j.seq = ++seq;
                jobs.put(key, j);
                queued++;
            } else if (prio > j.prio) {
                j.prio = prio; // someone needs it sooner now
            }
            j.waiters.addAll(ws);
            List<Waiter> dropped = new ArrayList<>();
            while (queued > cap) {
                Job old = null;
                for (Job x : jobs.values()) {
                    if (!x.running && x.prio == AHEAD && (old == null || x.seq < old.seq)) old = x;
                }
                if (old == null) break; // what's on screen is never dropped
                jobs.remove(old.key);
                queued--;
                dropped.addAll(old.waiters);
            }
            notifyAll();
            return dropped;
        }

        /** The next job (marked running): the most urgent, the oldest among equals; null when none waits. */
        synchronized Job poll() {
            Job best = null;
            for (Job j : jobs.values()) {
                if (j.running) continue;
                if (best == null || j.prio > best.prio || (j.prio == best.prio && j.seq < best.seq)) best = j;
            }
            if (best != null) {
                best.running = true;
                queued--;
            }
            return best;
        }

        synchronized Job take() throws InterruptedException {
            Job j;
            while ((j = poll()) == null) wait();
            return j;
        }

        /** The job is done: everyone who waited for it, also those who joined while it ran. */
        synchronized List<Waiter> finish(Job j) {
            if (jobs.get(j.key) == j) jobs.remove(j.key);
            return new ArrayList<>(j.waiters);
        }

        /** Nobody waits for {@code target} any more (it shows something else now). */
        synchronized int forget(Object target) {
            return forgetLocked(target, null);
        }

        /** {@code owner} no longer waits for anything; work only it wanted is dropped before it starts. */
        synchronized int cancel(Object owner) {
            int n = 0;
            for (Iterator<Job> it = jobs.values().iterator(); it.hasNext(); ) {
                Job j = it.next();
                final int had = j.waiters.size();
                for (Iterator<Waiter> wi = j.waiters.iterator(); wi.hasNext(); ) {
                    if (wi.next().owner == owner) {
                        wi.remove();
                        n++;
                    }
                }
                if (had > 0 && j.waiters.isEmpty() && !j.running) {
                    it.remove();
                    queued--;
                }
            }
            return n;
        }

        private int forgetLocked(Object target, String sparedKey) {
            int n = 0;
            for (Iterator<Job> it = jobs.values().iterator(); it.hasNext(); ) {
                Job j = it.next();
                final int had = j.waiters.size();
                for (Iterator<Waiter> wi = j.waiters.iterator(); wi.hasNext(); ) {
                    if (wi.next().target == target) {
                        wi.remove();
                        n++;
                    }
                }
                if (had > 0 && j.waiters.isEmpty() && !j.running && !j.key.equals(sparedKey)) {
                    it.remove();
                    queued--;
                }
            }
            return n;
        }

        synchronized int queued() {
            return queued;
        }

        synchronized Job job(String key) {
            return jobs.get(key);
        }

        /** Whether a card from {@code left} to {@code right} in its row shows in the row's window, give or take slack. */
        static boolean onScreen(int left, int right, int viewL, int viewR, int slack) {
            return right > viewL - slack && left < viewR + slack;
        }

        /** A card's priority: by where it is once laid out, before that by its place in its row. */
        static int cardPrio(boolean laidOut, boolean visible, int index) {
            if (laidOut) return visible ? SHOWN : AHEAD;
            return index >= GUESS ? AHEAD : SHOWN;
        }
    }
}
