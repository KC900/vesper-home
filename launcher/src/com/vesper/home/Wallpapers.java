package com.vesper.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Your own wallpapers, uploaded from a phone (Phone setup). Home shows them as its backdrop instead of the films and
 * series in focus when a profile picks {@link #MODE_PHOTOS} (Look &amp; theme), and Ambient mode's Art-Frame turns
 * through them. The pictures are shared by every profile on the TV and stay in this app's private storage. Each one
 * is decoded and saved again as a 1920x1080 JPEG, so a phone photo's metadata (where it was taken) isn't kept.
 * They aren't part of a settings backup.
 */
final class Wallpapers {
    private Wallpapers() {}

    /** What the backdrop shows, per profile: {@link #MODE_TITLES} (default) or {@link #MODE_PHOTOS}. */
    static final String P_MODE = "wall_mode";
    static final String MODE_TITLES = "titles", MODE_PHOTOS = "photos";
    /** Goes up when a wallpaper is added or removed, so Home picks the change up. TV-wide, not backed up. */
    static final String P_REV = "wp_rev";

    static final int MAX = 20;
    static final int W = 1920, H = 1080;
    /** A new wallpaper after this long on Home. */
    static final long ROTATE_MS = 30 * 60_000L;

    private static final Object LOCK = new Object();
    private static final SecureRandom RNG = new SecureRandom();

    // ------------------------------------------------------------------ pure helpers (host-testable)

    /** A wallpaper's id: "wp_" and 12 hex digits (also its file name, with ".jpg"). */
    static boolean isValidId(String id) {
        return id != null && id.matches("wp_[0-9a-f]{12}");
    }

    /**
     * The part of a {@code w}x{@code h} picture that fills a {@code tw}x{@code th} screen, centred: {left, top,
     * right, bottom}. Null for an empty picture.
     */
    static int[] coverCrop(int w, int h, int tw, int th) {
        if (w <= 0 || h <= 0 || tw <= 0 || th <= 0) return null;
        // compare w/h with tw/th without rounding: w*th vs h*tw
        long a = (long) w * th, b = (long) h * tw;
        if (a > b) { // wider than the screen: cut the sides
            int cw = (int) Math.max(1, Math.round(h * (double) tw / th));
            int x = (w - cw) / 2;
            return new int[] {x, 0, x + cw, h};
        } else if (a < b) { // taller: cut top and bottom
            int ch = (int) Math.max(1, Math.round(w * (double) th / tw));
            int y = (h - ch) / 2;
            return new int[] {0, y, w, y + ch};
        }
        return new int[] {0, 0, w, h};
    }

    /** Most pixels decoded from an upload (a huge picture is read at a lower size first). */
    static final long MAX_DECODE_PIXELS = 8_000_000L;

    /**
     * Power-of-two sample size that keeps the decoded picture at least {@code tw}x{@code th}, but no larger than
     * {@link #MAX_DECODE_PIXELS}.
     */
    static int sampleFor(int w, int h, int tw, int th) {
        if (w <= 0 || h <= 0) return 1;
        int s = 1;
        while (w / (s * 2) >= tw && h / (s * 2) >= th) s *= 2;
        while ((long) (w / s) * (h / s) > MAX_DECODE_PIXELS && s < (1 << 16)) s *= 2;
        return s;
    }

    // ------------------------------------------------------------------ files

    private static File dir(Context c) {
        File d = new File(c.getFilesDir(), "wallpapers");
        //noinspection ResultOfMethodCallIgnored
        d.mkdirs();
        return d;
    }

    static File file(Context c, String id) {
        return isValidId(id) ? new File(dir(c), id + ".jpg") : null;
    }

    /** The wallpapers on the TV, oldest first. */
    static List<String> ids(Context c) {
        File[] fs = dir(c).listFiles();
        List<String> out = new ArrayList<>();
        if (fs == null) return out;
        Arrays.sort(fs, (a, b) -> {
            int t = Long.compare(a.lastModified(), b.lastModified());
            return t != 0 ? t : a.getName().compareTo(b.getName());
        });
        for (File f : fs) {
            String n = f.getName();
            if (!n.endsWith(".jpg")) continue;
            String id = n.substring(0, n.length() - 4);
            if (isValidId(id) && f.length() > 0) out.add(id);
        }
        return out;
    }

    static int count(Context c) {
        return ids(c).size();
    }

    /** For {@link Img}: read straight from the file, never copied into the picture cache. */
    static String uri(Context c, String id) {
        File f = file(c, id);
        return f == null ? null : "file://" + f.getAbsolutePath();
    }

    /**
     * Saves an uploaded picture as a new wallpaper: cropped to fill the screen and saved as a 1920x1080 JPEG.
     * Returns its id, or throws with a reason to show on the phone.
     */
    static String save(Context c, byte[] raw) throws Exception {
        if (raw == null || raw.length < 32) throw new Exception("That file is empty");
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(raw, 0, raw.length, bounds);
        int w = bounds.outWidth, h = bounds.outHeight;
        if (w <= 0 || h <= 0) throw new Exception("Could not read that picture (use JPG, PNG or WebP)");
        if (w < 640 || h < 360) throw new Exception("That picture is too small for a TV (at least 640x360)");
        synchronized (LOCK) {
            if (count(c) >= MAX) throw new Exception("There are already " + MAX + " wallpapers on this TV: remove one first");
        }
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = sampleFor(w, h, W, H);
        o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap src = BitmapFactory.decodeByteArray(raw, 0, raw.length, o);
        if (src == null) throw new Exception("Could not read that picture (use JPG, PNG or WebP)");
        Bitmap out;
        try {
            int[] r = coverCrop(src.getWidth(), src.getHeight(), W, H);
            out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(out);
            Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
            cv.drawBitmap(src, new Rect(r[0], r[1], r[2], r[3]), new Rect(0, 0, W, H), p);
        } finally {
            src.recycle();
        }
        String id;
        synchronized (LOCK) {
            if (count(c) >= MAX) {
                out.recycle();
                throw new Exception("There are already " + MAX + " wallpapers on this TV: remove one first");
            }
            byte[] b = new byte[6];
            RNG.nextBytes(b);
            StringBuilder sb = new StringBuilder("wp_");
            for (byte x : b) sb.append(String.format(Locale.ROOT, "%02x", x));
            id = sb.toString();
            File f = file(c, id);
            File tmp = new File(f.getPath() + ".tmp");
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                if (!out.compress(Bitmap.CompressFormat.JPEG, 90, fos)) throw new Exception("Could not save the wallpaper");
            } catch (Exception e) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
                throw new Exception("Could not save the wallpaper on the TV");
            } finally {
                out.recycle();
            }
            if (!tmp.renameTo(f)) {
                //noinspection ResultOfMethodCallIgnored
                tmp.delete();
                throw new Exception("Could not save the wallpaper on the TV");
            }
        }
        bump(c);
        return id;
    }

    /** A small JPEG of a wallpaper for the phone page, or null. */
    static byte[] thumb(Context c, String id) {
        File f = file(c, id);
        if (f == null || !f.exists()) return null;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 4; // 480x270
            Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath(), o);
            if (b == null) return null;
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            b.compress(Bitmap.CompressFormat.JPEG, 80, bos);
            b.recycle();
            return bos.toByteArray();
        } catch (Throwable t) {
            return null;
        }
    }

    static boolean remove(Context c, String id) {
        File f = file(c, id);
        if (f == null || !f.exists()) return false;
        boolean ok;
        synchronized (LOCK) { ok = f.delete(); }
        if (ok) bump(c);
        return ok;
    }

    static void removeAll(Context c) {
        synchronized (LOCK) {
            File[] fs = dir(c).listFiles();
            if (fs != null) for (File f : fs) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        }
        bump(c);
    }

    private static void bump(Context c) {
        android.content.SharedPreferences p = U.prefs(c);
        p.edit().putInt(P_REV, p.getInt(P_REV, 0) + 1).apply();
    }

    /** The next wallpaper to show: a random one other than {@code current} (when there are two or more). */
    static String next(List<String> ids, String current, java.util.Random rnd) {
        if (ids == null || ids.isEmpty()) return null;
        if (ids.size() == 1) return ids.get(0);
        List<String> pick = new ArrayList<>(ids);
        pick.remove(current);
        Collections.shuffle(pick, rnd);
        return pick.get(0);
    }
}
