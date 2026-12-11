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

/** Tiny image loader: memory cache + disk cache, background threads, no libraries. */
final class Img {
    interface Cb { void done(Bitmap b); }

    private static final String TAG = "VesperImg";
    private static final LruCache<String, Bitmap> mem = new LruCache<String, Bitmap>(
            (int) Math.min(48 * 1024, Runtime.getRuntime().maxMemory() / 1024 / 6)) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount() / 1024; }
    };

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
        if (kb > 0 && kb != mem.maxSize()) mem.resize(kb);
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
    }

    /** Hands back the cached pictures, the fitted service logos included. */
    static void clear() {
        mem.evictAll();
        LogoFit.clear();
    }

    static Bitmap cached(String uri, int reqW) {
        return uri == null ? null : mem.get(uri + "@" + reqW);
    }

    static void load(Context c, String uri, int reqW, Cb cb) {
        if (TextUtils.isEmpty(uri)) { cb.done(null); return; }
        Bitmap hit = cached(uri, reqW);
        if (hit != null) { cb.done(hit); return; }
        final Context app = c.getApplicationContext();
        U.IMG.execute(() -> {
            Bitmap b = loadSync(app, uri, reqW);
            U.MAIN.post(() -> cb.done(b));
        });
    }

    static Bitmap loadSync(Context c, String uri, int reqW) {
        if (TextUtils.isEmpty(uri)) return null;
        String key = uri + "@" + reqW;
        Bitmap hit = mem.get(key);
        if (hit != null) return hit;
        // A file of this app's own (your wallpapers) is read where it is: not copied into the cache, never deleted.
        final boolean own = uri.startsWith("file://");
        try {
            File f = own ? ownFile(c, uri) : file(c, uri);
            if (f == null) return null;
            if (!own && (!f.exists() || f.length() == 0)) fetch(c, uri, f);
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
            if (b != null && reqW >= 900) b.prepareToDraw();
            if (b != null) mem.put(key, b);
            else if (!own) f.delete();
            return b;
        } catch (Throwable t) {
            Log.w(TAG, "image load failed: " + t.getClass().getSimpleName()); // never the link: it can carry a login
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

    static void fetchTo(Context c, String uri, File out) throws Exception { fetch(c, uri, out); }

    private static final java.util.Set<String> activeParts = java.util.Collections.synchronizedSet(new java.util.HashSet<String>());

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
            if (in == null) return;
            try (OutputStream os = new FileOutputStream(tmp)) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
            }
            if (!tmp.renameTo(out)) tmp.delete();
        } catch (Throwable t) {
            tmp.delete();
            throw t;
        } finally {
            activeParts.remove(tmp.getName());
            if (in != null) try { in.close(); } catch (Exception ignored) {}
            if (con != null) con.disconnect();
        }
    }

    /** Remove disk-cached art older than two weeks and stale orphaned .part files (never active downloads). */
    static void trim(Context c) {
        U.IMG.execute(() -> {
            File dir = new File(c.getCacheDir(), "img");
            File[] fs = dir.listFiles();
            if (fs == null) return;
            long now = System.currentTimeMillis();
            long cutoff = now - 14L * 24 * 3600 * 1000;
            long partCutoff = now - 5L * 60 * 1000;
            for (File f : fs) {
                String name = f.getName();
                if (name.endsWith(".part")) {
                    if (!activeParts.contains(name) && f.lastModified() < partCutoff) f.delete();
                } else if (f.lastModified() < cutoff) {
                    f.delete();
                }
            }
        });
    }
}
