package com.vesper.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * 24 crisp Canvas-drawn profile avatars, circular avatar View, and local phone photo storage
 * (zero external image assets, zero licensing issues, stays crisp at 4K TV scale).
 */
final class AvatarArt {
    static final String[] KEYS = {
            "fox", "cat", "owl", "bear", "wolf", "panda", "penguin", "bunny",
            "robot", "alien", "ghost", "rocket", "planet", "moon", "sun", "star",
            "cactus", "mushroom", "leaf", "coffee", "popcorn", "clapper", "headphones", "crown"
    };
    static final int[] LABELS = {
            R.string.av_fox, R.string.av_cat, R.string.av_owl, R.string.av_bear, R.string.av_wolf, R.string.av_panda, R.string.av_penguin, R.string.av_bunny,
            R.string.av_robot, R.string.av_alien, R.string.av_ghost, R.string.av_rocket, R.string.av_planet, R.string.av_moon, R.string.av_sun, R.string.av_star,
            R.string.av_cactus, R.string.av_mushroom, R.string.av_leaf, R.string.av_coffee, R.string.av_popcorn, R.string.av_clapper, R.string.av_headphones, R.string.av_crown
    };
    /**
     * The order the avatar chooser shows them in: a varied first row, then animals, then the rest. Only the
     * presentation changes; profiles store the key, so KEYS and LABELS keep their order.
     */
    static final String[] PICKER_ORDER = {
            "fox", "owl", "robot", "planet", "clapper", "headphones",
            "cat", "bear", "wolf", "panda", "penguin", "bunny",
            "alien", "ghost", "rocket", "moon", "sun", "star",
            "cactus", "mushroom", "leaf", "coffee", "popcorn", "crown"
    };

    private static final Map<String, Bitmap> photoMem = new HashMap<>();

    private AvatarArt() {}

    /** The profile's photo file, or null for an id that isn't a profile id (it comes from the phone page's URL). */
    static File photoFile(Context c, String profileId) {
        if (c == null || !Profiles.Model.isValidId(profileId)) return null;
        File dir = new File(c.getFilesDir(), "avatars");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, profileId + ".png");
    }

    static Bitmap loadPhoto(Context c, String profileId) {
        if (c == null || profileId == null || profileId.isEmpty()) return null;
        synchronized (photoMem) {
            if (photoMem.containsKey(profileId)) return photoMem.get(profileId);
        }
        File f = photoFile(c, profileId);
        if (f == null || !f.exists()) return null;
        Bitmap bm = null;
        try { bm = BitmapFactory.decodeFile(f.getAbsolutePath()); } catch (Throwable ignored) {}
        if (bm != null) bm.setHasMipMap(true); // drawn much smaller than stored: mipmaps keep it smooth
        synchronized (photoMem) { photoMem.put(profileId, bm); }
        return bm;
    }

    static byte[] photoBytes(Context c, String profileId) {
        File f = photoFile(c, profileId);
        if (f == null || !f.exists()) return null;
        try (FileInputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) bo.write(b, 0, n);
            return bo.toByteArray();
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Pure decode maths for savePhoto, host-tested. */
    static final class Decode {
        /** Most pixels decoded at once (16 MB as ARGB): a 100000 x 300 strip must not decode at full size. */
        static final long MAX_PIXELS = 2048L * 2048L;

        private Decode() {}

        /**
         * Power-of-two sample size: as small as possible while the short side stays at least {@code target}
         * after sampling, then larger until the decoded image is at most {@code maxPixels}.
         */
        static int sampleSize(int w, int h, int target, long maxPixels) {
            if (w <= 0 || h <= 0) return 1;
            int sample = 1;
            int minSide = Math.min(w, h);
            while (minSide / (sample * 2) >= target) sample *= 2;
            while ((long) (w / sample) * (h / sample) > maxPixels && sample < (1 << 16)) sample *= 2;
            return sample;
        }
    }

    /** Stored photo size: sharp on "Who's watching?" (about 100 dp across), still small on disk. */
    static final int PHOTO_PX = 512;

    /** Decodes an uploaded PNG/JPG/WebP, center-crops square, scales to PHOTO_PX, and stores locally. */
    static boolean savePhoto(Context c, String profileId, byte[] raw) {
        if (c == null || !Profiles.Model.isValidId(profileId) || raw == null || raw.length < 32) {
            return false;
        }
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(raw, 0, raw.length, o);
            if (o.outWidth <= 0 || o.outHeight <= 0) return false;
            o.inJustDecodeBounds = false;
            o.inSampleSize = Decode.sampleSize(o.outWidth, o.outHeight, PHOTO_PX, Decode.MAX_PIXELS);
            Bitmap src = BitmapFactory.decodeByteArray(raw, 0, raw.length, o);
            if (src == null) return false;
            int side = Math.min(src.getWidth(), src.getHeight());
            int sx = (src.getWidth() - side) / 2;
            int sy = (src.getHeight() - side) / 2;
            Bitmap cropped = Bitmap.createBitmap(src, sx, sy, side, side);
            if (cropped != src) src.recycle();
            Bitmap out = side == PHOTO_PX ? cropped : Bitmap.createScaledBitmap(cropped, PHOTO_PX, PHOTO_PX, true);
            if (out != cropped) cropped.recycle();
            File f = photoFile(c, profileId);
            if (f == null) return false;
            try (FileOutputStream fos = new FileOutputStream(f)) {
                out.compress(Bitmap.CompressFormat.PNG, 95, fos);
            }
            out.setHasMipMap(true);
            synchronized (photoMem) { photoMem.put(profileId, out); }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    static void clearPhoto(Context c, String profileId) {
        if (c == null || profileId == null || profileId.isEmpty()) return;
        synchronized (photoMem) { photoMem.remove(profileId); }
        try {
            File f = photoFile(c, profileId);
            if (f != null) f.delete();
        } catch (Throwable ignored) {}
    }

    static String labelFor(String key) {
        if (key == null) return "";
        for (int i = 0; i < KEYS.length; i++) if (KEYS[i].equals(key)) return Tr.t(LABELS[i]);
        return key;
    }

    /**
     * Crisp circular avatar View: renders custom photo, 1 of 24 built-in vector icons, or bold initial,
     * lit from above like glass. With setGlass(true) it's drawn for the profile chip in the top bar: clear
     * glass (the button's own) with the initial or icon in white like the Search and Settings glyphs, a faint
     * hint of the profile colour, and a photo inset so the glass rim shows around it.
     */
    static final class AvatarView extends View {
        private int bgColor = Profiles.PALETTE[0];
        private String initial = "M";
        private String iconKey;
        private Bitmap photo;
        private boolean drawRing, glass;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private final Matrix mat = new Matrix();

        AvatarView(Context c) {
            super(c);
            tp.setColor(0xFFFFFFFF);
            tp.setTextAlign(Paint.Align.CENTER);
            tp.setTypeface(V.font(c, 800));
        }

        void bind(Context c, Profiles.Profile prof) {
            if (prof == null) {
                bindRaw(Profiles.PALETTE[0], "M", null, null);
                return;
            }
            Bitmap ph = prof.hasPhoto() ? loadPhoto(c, prof.id) : null;
            bindRaw(prof.color, prof.initial(), prof.iconKey(), ph);
        }

        void bindRaw(int color, String init, String icon, Bitmap ph) {
            this.bgColor = color == 0 ? Profiles.PALETTE[0] : color;
            this.initial = init == null || init.isEmpty() ? "?" : init;
            this.iconKey = icon;
            this.photo = ph;
            invalidate();
        }

        void setRing(boolean on) {
            if (drawRing != on) { drawRing = on; invalidate(); }
        }

        void setGlass(boolean on) {
            if (glass == on) return;
            glass = on;
            // A lighter weight in the top bar, to sit with the line icons of Search and Settings
            tp.setTypeface(V.font(getContext(), on ? 600 : 800));
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            if (glass) { drawGlass(canvas, w, h); return; }
            float cx = w / 2f, cy = h / 2f;
            float r = Math.min(w, h) / 2f - (drawRing ? Math.max(1.5f, w * 0.04f) : 0f);

            if (hasPhoto()) {
                drawPhoto(canvas, cx, cy, r);
            } else {
                // The profile's colour, lighter at the top
                int top = U.mix(bgColor, 0xFFFFFFFF, 0.16f);
                int bot = U.mix(bgColor, 0xFF0A0D14, 0.28f);
                p.reset();
                p.setAntiAlias(true);
                p.setShader(new LinearGradient(cx, cy - r, cx, cy + r, top, bot, Shader.TileMode.CLAMP));
                canvas.drawCircle(cx, cy, r, p);
                p.setShader(null);
                tp.clearShadowLayer();
                drawGlyph(canvas, cx, cy, r, 0.62f, 0.96f);
            }

            // A soft sheen over the top half and a thin light rim, like glass.
            p.reset();
            p.setAntiAlias(true);
            p.setShader(new LinearGradient(cx, cy - r, cx, cy + r * 0.15f,
                    hasPhoto() ? 0x2EFFFFFF : 0x3DFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, r, p);
            p.setShader(null);
            float rim = Math.max(1f, Math.min(w, h) * 0.025f);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(rim);
            p.setColor(0x2EFFFFFF);
            canvas.drawCircle(cx, cy, r - rim / 2f, p);

            if (drawRing) {
                p.reset();
                p.setAntiAlias(true);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(1.5f, w * 0.04f));
                p.setColor(0x55FFFFFF);
                canvas.drawCircle(cx, cy, r, p);
            }
        }

        /** The chip: the glass button shows through; only a whisper of colour, and a white glyph like its neighbours. */
        private void drawGlass(Canvas canvas, int w, int h) {
            float cx = w / 2f, cy = h / 2f;
            float r = Math.min(w, h) / 2f;
            if (hasPhoto()) {
                float inset = Math.max(1.5f, r * 0.12f); // leaves a ring of the button's glass around the photo
                drawPhoto(canvas, cx, cy, r - inset);
                p.reset();
                p.setAntiAlias(true);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(Math.max(1f, r * 0.06f));
                p.setColor(0x4DFFFFFF);
                canvas.drawCircle(cx, cy, r - inset, p);
                return;
            }
            // Profile colour as a faint glow from the top, fading out, so the glass stays clear
            p.reset();
            p.setAntiAlias(true);
            p.setShader(new android.graphics.RadialGradient(cx, cy - r * 0.35f, r * 1.25f,
                    U.alpha(bgColor, 0.30f), U.alpha(bgColor, 0f), Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, r, p);
            p.setShader(null);
            // Same white and shadow as the Search and Settings glyphs
            tp.setShadowLayer(V.dpf(3), 0, V.dpf(1), 0x80000000);
            drawGlyph(canvas, cx, cy, r, 0.50f, 0.92f);
        }

        private boolean hasPhoto() {
            return photo != null && !photo.isRecycled();
        }

        private void drawPhoto(Canvas canvas, float cx, float cy, float r) {
            BitmapShader sh = new BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            float scale = (r * 2f) / Math.min(photo.getWidth(), photo.getHeight());
            mat.reset();
            mat.setScale(scale, scale);
            mat.postTranslate(cx - photo.getWidth() * scale / 2f, cy - photo.getHeight() * scale / 2f);
            sh.setLocalMatrix(mat);
            p.reset();
            p.setAntiAlias(true);
            p.setFilterBitmap(true); // without it the photo is sampled pixel by pixel and turns blocky
            p.setShader(sh);
            canvas.drawCircle(cx, cy, r, p);
            p.setShader(null);
        }

        /** The icon (scaled to iconK of r) or the initial (text size textK of r), centred. */
        private void drawGlyph(Canvas canvas, float cx, float cy, float r, float iconK, float textK) {
            if (iconKey != null && !iconKey.isEmpty()) {
                canvas.save();
                canvas.translate(cx, cy);
                drawVectorIcon(canvas, iconKey, r * iconK, p, rf);
                canvas.restore();
            } else {
                tp.setTextSize(r * textK);
                Paint.FontMetrics fm = tp.getFontMetrics();
                float ty = cy - (fm.ascent + fm.descent) / 2f;
                canvas.drawText(initial, cx, ty, tp);
            }
        }
    }

    /** Renders 24 crisp geometric/cute vector avatars centered at (0, 0) within radius {@code s}. */
    static void drawVectorIcon(Canvas c, String key, float s, Paint p, RectF rf) {
        p.reset();
        p.setAntiAlias(true);
        p.setStyle(Paint.Style.FILL);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        // Warm-white silhouettes, small dark details and a little amber, on any profile colour
        int white = 0xFFF4F0E8;
        int soft = 0xFFC9D0DC;
        int muted = 0xFFB3B0AC;
        int dark = 0xFF242831;
        int warm = 0xFFE8BD80;
        s *= opticalScale(key);
        Path path = new Path();

        switch (key) {
            case "fox": {
                // One silhouette: ears, cheeks and a pointed chin
                p.setColor(white);
                path.moveTo(-s * 0.76f, -s * 0.15f); path.lineTo(-s * 0.65f, -s * 0.91f); path.lineTo(-s * 0.16f, -s * 0.51f);
                path.lineTo(s * 0.16f, -s * 0.51f); path.lineTo(s * 0.65f, -s * 0.91f); path.lineTo(s * 0.76f, -s * 0.15f);
                path.lineTo(s * 0.59f, s * 0.43f); path.lineTo(0, s * 0.91f); path.lineTo(-s * 0.59f, s * 0.43f);
                path.close();
                c.drawPath(path, p);
                p.setColor(dark);
                c.drawCircle(-s * 0.26f, s * 0.03f, s * 0.095f, p);
                c.drawCircle(s * 0.26f, s * 0.03f, s * 0.095f, p);
                path.reset();
                path.moveTo(-s * 0.13f, s * 0.53f); path.lineTo(s * 0.13f, s * 0.53f); path.lineTo(0, s * 0.69f); path.close();
                c.drawPath(path, p);
                break;
            }
            case "cat": {
                p.setColor(white);
                path.moveTo(-s * 0.68f, -s * 0.15f);
                path.lineTo(-s * 0.62f, -s * 0.92f);
                path.lineTo(-s * 0.12f, -s * 0.55f);
                path.close();
                path.moveTo(s * 0.68f, -s * 0.15f);
                path.lineTo(s * 0.62f, -s * 0.92f);
                path.lineTo(s * 0.12f, -s * 0.55f);
                path.close();
                c.drawPath(path, p);
                rf.set(-s * 0.74f, -s * 0.52f, s * 0.74f, s * 0.78f);
                c.drawOval(rf, p);
                p.setColor(dark);
                c.drawCircle(-s * 0.28f, s * 0.04f, s * 0.11f, p);
                c.drawCircle(s * 0.28f, s * 0.04f, s * 0.11f, p);
                path.reset();
                path.moveTo(-s * 0.12f, s * 0.28f);
                path.lineTo(s * 0.12f, s * 0.28f);
                path.lineTo(0, s * 0.42f);
                path.close();
                c.drawPath(path, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.07f);
                c.drawLine(-s * 0.55f, s * 0.26f, -s * 0.92f, s * 0.20f, p);
                c.drawLine(-s * 0.55f, s * 0.42f, -s * 0.92f, s * 0.48f, p);
                c.drawLine(s * 0.55f, s * 0.26f, s * 0.92f, s * 0.20f, p);
                c.drawLine(s * 0.55f, s * 0.42f, s * 0.92f, s * 0.48f, p);
                break;
            }
            case "owl": {
                p.setColor(white);
                path.moveTo(-s * 0.70f, -s * 0.31f); path.lineTo(-s * 0.73f, -s * 0.84f); path.lineTo(-s * 0.25f, -s * 0.60f);
                path.lineTo(s * 0.25f, -s * 0.60f); path.lineTo(s * 0.73f, -s * 0.84f); path.lineTo(s * 0.70f, -s * 0.31f);
                path.close();
                c.drawPath(path, p);
                rf.set(-s * 0.70f, -s * 0.68f, s * 0.70f, s * 0.88f);
                c.drawOval(rf, p);
                // Big ringed eyes with a small pupil looking in, and an amber beak
                p.setColor(dark);
                c.drawCircle(-s * 0.28f, -s * 0.02f, s * 0.24f, p);
                c.drawCircle(s * 0.28f, -s * 0.02f, s * 0.24f, p);
                p.setColor(white);
                c.drawCircle(-s * 0.28f, -s * 0.02f, s * 0.115f, p);
                c.drawCircle(s * 0.28f, -s * 0.02f, s * 0.115f, p);
                p.setColor(dark);
                c.drawCircle(-s * 0.25f, -s * 0.02f, s * 0.055f, p);
                c.drawCircle(s * 0.25f, -s * 0.02f, s * 0.055f, p);
                p.setColor(warm);
                path.reset();
                path.moveTo(-s * 0.13f, s * 0.30f); path.lineTo(s * 0.13f, s * 0.30f); path.lineTo(0, s * 0.48f); path.close();
                c.drawPath(path, p);
                break;
            }
            case "bear": {
                p.setColor(white);
                c.drawCircle(-s * 0.56f, -s * 0.56f, s * 0.28f, p);
                c.drawCircle(s * 0.56f, -s * 0.56f, s * 0.28f, p);
                c.drawCircle(0, s * 0.06f, s * 0.74f, p);
                p.setColor(dark);
                c.drawCircle(-s * 0.56f, -s * 0.56f, s * 0.12f, p);
                c.drawCircle(s * 0.56f, -s * 0.56f, s * 0.12f, p);
                c.drawCircle(-s * 0.26f, -s * 0.08f, s * 0.10f, p);
                c.drawCircle(s * 0.26f, -s * 0.08f, s * 0.10f, p);
                rf.set(-s * 0.24f, s * 0.12f, s * 0.24f, s * 0.44f);
                c.drawOval(rf, p);
                break;
            }
            case "wolf": {
                p.setColor(white);
                path.moveTo(-s * 0.65f, -s * 0.20f); path.lineTo(-s * 0.52f, -s * 0.96f); path.lineTo(-s * 0.10f, -s * 0.45f);
                path.lineTo(s * 0.10f, -s * 0.45f); path.lineTo(s * 0.52f, -s * 0.96f); path.lineTo(s * 0.65f, -s * 0.20f);
                path.lineTo(s * 0.76f, s * 0.18f); path.lineTo(0, s * 0.90f); path.lineTo(-s * 0.76f, s * 0.18f);
                path.close();
                c.drawPath(path, p);
                p.setColor(dark);
                path.reset();
                path.moveTo(-s * 0.44f, -s * 0.05f); path.lineTo(-s * 0.14f, s * 0.06f); path.lineTo(-s * 0.36f, s * 0.14f); path.close();
                path.moveTo(s * 0.44f, -s * 0.05f); path.lineTo(s * 0.14f, s * 0.06f); path.lineTo(s * 0.36f, s * 0.14f); path.close();
                c.drawPath(path, p);
                c.drawCircle(0, s * 0.62f, s * 0.13f, p);
                break;
            }
            case "panda": {
                p.setColor(dark);
                c.drawCircle(-s * 0.56f, -s * 0.56f, s * 0.27f, p);
                c.drawCircle(s * 0.56f, -s * 0.56f, s * 0.27f, p);
                p.setColor(white);
                c.drawCircle(0, s * 0.08f, s * 0.74f, p);
                p.setColor(dark);
                rf.set(-s * 0.48f, -s * 0.22f, -s * 0.10f, s * 0.22f);
                c.drawOval(rf, p);
                rf.set(s * 0.10f, -s * 0.22f, s * 0.48f, s * 0.22f);
                c.drawOval(rf, p);
                p.setColor(white);
                c.drawCircle(-s * 0.27f, -s * 0.02f, s * 0.07f, p);
                c.drawCircle(s * 0.27f, -s * 0.02f, s * 0.07f, p);
                p.setColor(dark);
                rf.set(-s * 0.15f, s * 0.28f, s * 0.15f, s * 0.48f);
                c.drawOval(rf, p);
                break;
            }
            case "penguin": {
                p.setColor(dark);
                rf.set(-s * 0.70f, -s * 0.78f, s * 0.70f, s * 0.84f);
                c.drawOval(rf, p);
                p.setColor(white);
                c.drawCircle(-s * 0.24f, -s * 0.12f, s * 0.28f, p);
                c.drawCircle(s * 0.24f, -s * 0.12f, s * 0.28f, p);
                rf.set(-s * 0.46f, -s * 0.04f, s * 0.46f, s * 0.80f);
                c.drawOval(rf, p);
                p.setColor(dark);
                c.drawCircle(-s * 0.24f, -s * 0.16f, s * 0.10f, p);
                c.drawCircle(s * 0.24f, -s * 0.16f, s * 0.10f, p);
                p.setColor(warm);
                path.moveTo(-s * 0.18f, s * 0.06f); path.lineTo(s * 0.18f, s * 0.06f); path.lineTo(0, s * 0.34f); path.close();
                c.drawPath(path, p);
                break;
            }
            case "bunny": {
                p.setColor(white);
                rf.set(-s * 0.46f, -s * 0.98f, -s * 0.10f, -s * 0.06f);
                c.drawOval(rf, p);
                rf.set(s * 0.10f, -s * 0.98f, s * 0.46f, -s * 0.06f);
                c.drawOval(rf, p);
                c.drawCircle(0, s * 0.24f, s * 0.62f, p);
                p.setColor(dark);
                c.drawCircle(-s * 0.24f, s * 0.14f, s * 0.09f, p);
                c.drawCircle(s * 0.24f, s * 0.14f, s * 0.09f, p);
                c.drawCircle(0, s * 0.34f, s * 0.09f, p);
                break;
            }
            case "robot": {
                p.setColor(white);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.09f);
                c.drawLine(0, -s * 0.55f, 0, -s * 0.86f, p);
                p.setStyle(Paint.Style.FILL);
                rf.set(-s * 0.75f, -s * 0.53f, s * 0.75f, s * 0.75f);
                c.drawRoundRect(rf, s * 0.24f, s * 0.24f, p);
                p.setColor(warm);
                c.drawCircle(0, -s * 0.90f, s * 0.12f, p);
                p.setColor(dark);
                rf.set(-s * 0.55f, -s * 0.24f, s * 0.55f, s * 0.24f);
                c.drawRoundRect(rf, s * 0.13f, s * 0.13f, p);
                p.setColor(warm);
                c.drawCircle(-s * 0.25f, 0, s * 0.105f, p);
                c.drawCircle(s * 0.25f, 0, s * 0.105f, p);
                p.setColor(dark);
                rf.set(-s * 0.23f, s * 0.43f, s * 0.23f, s * 0.515f);
                c.drawRoundRect(rf, s * 0.04f, s * 0.04f, p);
                break;
            }
            case "alien": {
                p.setColor(white);
                path.moveTo(0, -s * 0.84f);
                path.cubicTo(s * 0.88f, -s * 0.84f, s * 0.82f, s * 0.18f, 0, s * 0.88f);
                path.cubicTo(-s * 0.82f, s * 0.18f, -s * 0.88f, -s * 0.84f, 0, -s * 0.84f);
                path.close();
                c.drawPath(path, p);
                p.setColor(dark);
                c.save(); c.rotate(-22, -s * 0.30f, -s * 0.02f);
                rf.set(-s * 0.52f, -s * 0.20f, -s * 0.08f, s * 0.16f); c.drawOval(rf, p); c.restore();
                c.save(); c.rotate(22, s * 0.30f, -s * 0.02f);
                rf.set(s * 0.08f, -s * 0.20f, s * 0.52f, s * 0.16f); c.drawOval(rf, p); c.restore();
                break;
            }
            case "ghost": {
                p.setColor(white);
                path.moveTo(-s * 0.64f, s * 0.72f);
                path.lineTo(-s * 0.64f, -s * 0.12f);
                rf.set(-s * 0.64f, -s * 0.80f, s * 0.64f, s * 0.48f);
                path.arcTo(rf, 180, 180, false);
                path.lineTo(s * 0.64f, s * 0.72f);
                path.quadTo(s * 0.42f, s * 0.48f, s * 0.22f, s * 0.74f);
                path.quadTo(0, s * 0.48f, -s * 0.22f, s * 0.74f);
                path.quadTo(-s * 0.42f, s * 0.48f, -s * 0.64f, s * 0.72f);
                path.close();
                c.drawPath(path, p);
                p.setColor(dark);
                c.drawCircle(-s * 0.24f, -s * 0.12f, s * 0.13f, p);
                c.drawCircle(s * 0.24f, -s * 0.12f, s * 0.13f, p);
                break;
            }
            case "rocket": {
                c.save(); c.rotate(40);
                p.setColor(white);
                path.moveTo(0, -s * 0.92f);
                path.quadTo(s * 0.46f, -s * 0.30f, s * 0.34f, s * 0.50f);
                path.lineTo(-s * 0.34f, s * 0.50f);
                path.quadTo(-s * 0.46f, -s * 0.30f, 0, -s * 0.92f);
                path.close();
                c.drawPath(path, p);
                // Fins
                path.reset();
                path.moveTo(-s * 0.34f, s * 0.12f); path.lineTo(-s * 0.68f, s * 0.62f); path.lineTo(-s * 0.26f, s * 0.50f); path.close();
                path.moveTo(s * 0.34f, s * 0.12f); path.lineTo(s * 0.68f, s * 0.62f); path.lineTo(s * 0.26f, s * 0.50f); path.close();
                c.drawPath(path, p);
                p.setColor(dark);
                c.drawCircle(0, -s * 0.12f, s * 0.17f, p);
                p.setColor(warm);
                path.reset();
                path.moveTo(-s * 0.18f, s * 0.54f); path.lineTo(s * 0.18f, s * 0.54f); path.lineTo(0, s * 0.94f); path.close();
                c.drawPath(path, p);
                c.restore();
                break;
            }
            case "planet": {
                // Tilted ring: its far half goes behind the planet, its near half in front
                c.save(); c.rotate(-24);
                rf.set(-s * 1.0f, -s * 0.29f, s * 1.0f, s * 0.29f);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.13f);
                p.setColor(soft);
                c.drawArc(rf, 180, 180, false, p);
                p.setStyle(Paint.Style.FILL);
                p.setColor(white);
                c.drawCircle(0, 0, s * 0.56f, p);
                p.setStyle(Paint.Style.STROKE);
                p.setColor(dark);
                p.setStrokeWidth(s * 0.21f);
                c.drawArc(rf, 32, 116, false, p); // a dark gap where the near ring crosses the planet
                p.setColor(soft);
                p.setStrokeWidth(s * 0.13f);
                c.drawArc(rf, 0, 180, false, p);
                c.restore();
                break;
            }
            case "moon": {
                p.setColor(white);
                path.addCircle(0, 0, s * 0.72f, Path.Direction.CW);
                Path cut = new Path();
                cut.addCircle(s * 0.32f, -s * 0.18f, s * 0.58f, Path.Direction.CW);
                path.op(cut, Path.Op.DIFFERENCE);
                c.drawPath(path, p);
                c.drawCircle(s * 0.44f, -s * 0.46f, s * 0.10f, p);
                c.drawCircle(s * 0.62f, -s * 0.14f, s * 0.07f, p);
                break;
            }
            case "sun": {
                p.setColor(white);
                c.drawCircle(0, 0, s * 0.44f, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.12f);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4.0;
                    c.drawLine((float) Math.cos(a) * s * 0.62f, (float) Math.sin(a) * s * 0.62f,
                            (float) Math.cos(a) * s * 0.86f, (float) Math.sin(a) * s * 0.86f, p);
                }
                break;
            }
            case "star": {
                p.setColor(white);
                for (int i = 0; i < 10; i++) {
                    double a = -Math.PI / 2.0 + i * Math.PI / 5.0;
                    float rad = (i % 2 == 0) ? s * 0.86f : s * 0.38f;
                    float x = (float) Math.cos(a) * rad, y = (float) Math.sin(a) * rad;
                    if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
                }
                path.close();
                c.drawPath(path, p);
                break;
            }
            case "cactus": {
                p.setColor(white);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.30f);
                c.drawLine(0, -s * 0.70f, 0, s * 0.74f, p);
                p.setStrokeWidth(s * 0.22f);
                c.drawLine(0, s * 0.08f, -s * 0.50f, s * 0.08f, p);
                c.drawLine(-s * 0.50f, s * 0.08f, -s * 0.50f, -s * 0.32f, p);
                c.drawLine(0, -s * 0.14f, s * 0.50f, -s * 0.14f, p);
                c.drawLine(s * 0.50f, -s * 0.14f, s * 0.50f, -s * 0.48f, p);
                break;
            }
            case "mushroom": {
                p.setColor(white);
                rf.set(-s * 0.82f, -s * 0.74f, s * 0.82f, s * 0.58f);
                c.drawArc(rf, 180, 180, true, p);
                rf.set(-s * 0.28f, s * 0.02f, s * 0.28f, s * 0.76f);
                c.drawRoundRect(rf, s * 0.16f, s * 0.16f, p);
                p.setColor(dark);
                c.drawCircle(-s * 0.32f, -s * 0.30f, s * 0.13f, p);
                c.drawCircle(s * 0.24f, -s * 0.42f, s * 0.11f, p);
                c.drawCircle(s * 0.34f, -s * 0.12f, s * 0.09f, p);
                break;
            }
            case "leaf": {
                p.setColor(white);
                path.moveTo(-s * 0.62f, s * 0.62f);
                path.cubicTo(-s * 0.78f, -s * 0.26f, -s * 0.04f, -s * 0.84f, s * 0.76f, -s * 0.72f);
                path.cubicTo(s * 0.78f, s * 0.14f, s * 0.16f, s * 0.78f, -s * 0.62f, s * 0.62f);
                path.close();
                c.drawPath(path, p);
                p.setColor(dark);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.09f);
                c.drawLine(-s * 0.68f, s * 0.68f, s * 0.36f, -s * 0.36f, p);
                break;
            }
            case "coffee": {
                p.setColor(white);
                rf.set(-s * 0.62f, -s * 0.18f, s * 0.42f, s * 0.72f);
                c.drawRoundRect(rf, s * 0.20f, s * 0.20f, p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.14f);
                rf.set(s * 0.22f, -s * 0.04f, s * 0.76f, s * 0.48f);
                c.drawArc(rf, -90, 180, false, p);
                p.setStrokeWidth(s * 0.10f);
                c.drawLine(-s * 0.28f, -s * 0.40f, -s * 0.22f, -s * 0.74f, p);
                c.drawLine(s * 0.06f, -s * 0.40f, s * 0.12f, -s * 0.74f, p);
                break;
            }
            case "popcorn": {
                p.setColor(white);
                c.drawCircle(-s * 0.34f, -s * 0.42f, s * 0.24f, p);
                c.drawCircle(0, -s * 0.56f, s * 0.26f, p);
                c.drawCircle(s * 0.34f, -s * 0.42f, s * 0.24f, p);
                path.moveTo(-s * 0.58f, -s * 0.22f); path.lineTo(s * 0.58f, -s * 0.22f);
                path.lineTo(s * 0.42f, s * 0.78f); path.lineTo(-s * 0.42f, s * 0.78f); path.close();
                c.drawPath(path, p);
                p.setColor(dark);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.10f);
                c.drawLine(-s * 0.18f, -s * 0.14f, -s * 0.12f, s * 0.70f, p);
                c.drawLine(s * 0.18f, -s * 0.14f, s * 0.12f, s * 0.70f, p);
                break;
            }
            case "clapper": {
                p.setColor(white);
                rf.set(-s * 0.75f, -s * 0.10f, s * 0.75f, s * 0.77f);
                c.drawRoundRect(rf, s * 0.10f, s * 0.10f, p);
                c.save();
                c.translate(-s * 0.75f, -s * 0.21f);
                c.rotate(-11);
                rf.set(0, -s * 0.40f, s * 1.50f, -s * 0.05f);
                c.drawRoundRect(rf, s * 0.055f, s * 0.055f, p);
                p.setColor(dark);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.12f);
                c.drawLine(s * 0.36f, -s * 0.36f, s * 0.52f, -s * 0.08f, p);
                c.drawLine(s * 0.87f, -s * 0.36f, s * 1.03f, -s * 0.08f, p);
                c.restore();
                p.setColor(muted);
                p.setStrokeWidth(s * 0.075f);
                c.drawLine(-s * 0.46f, s * 0.32f, s * 0.28f, s * 0.32f, p);
                break;
            }
            case "headphones": {
                p.setColor(white);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.17f);
                rf.set(-s * 0.70f, -s * 0.70f, s * 0.70f, s * 0.70f);
                c.drawArc(rf, 180, 180, false, p);
                p.setStyle(Paint.Style.FILL);
                rf.set(-s * 0.83f, -s * 0.06f, -s * 0.47f, s * 0.77f);
                c.drawRoundRect(rf, s * 0.15f, s * 0.15f, p);
                rf.set(s * 0.47f, -s * 0.06f, s * 0.83f, s * 0.77f);
                c.drawRoundRect(rf, s * 0.15f, s * 0.15f, p);
                break;
            }
            case "crown":
            default: {
                p.setColor(white);
                path.moveTo(-s * 0.76f, s * 0.56f);
                path.lineTo(-s * 0.84f, -s * 0.32f);
                path.lineTo(-s * 0.34f, s * 0.08f);
                path.lineTo(0, -s * 0.58f);
                path.lineTo(s * 0.34f, s * 0.08f);
                path.lineTo(s * 0.84f, -s * 0.32f);
                path.lineTo(s * 0.76f, s * 0.56f);
                path.close();
                c.drawPath(path, p);
                c.drawCircle(-s * 0.84f, -s * 0.42f, s * 0.11f, p);
                c.drawCircle(0, -s * 0.68f, s * 0.12f, p);
                c.drawCircle(s * 0.84f, -s * 0.42f, s * 0.11f, p);
                break;
            }
        }
    }

    /**
     * Evens out how big the avatars look: solid animal faces fill much of their box, thin objects (a cactus,
     * headphones, a moon) very little, so at one size the faces look heavy and the objects small. Measured as the
     * share of the glyph's circle each one inks, then eased (fourth root) and kept within 0.90-1.12.
     */
    static float opticalScale(String key) {
        if (key == null) return 1f;
        switch (key) {
            case "bear": case "panda": return 0.93f;
            case "cat": case "owl": case "robot": return 0.95f;
            case "fox": case "penguin": case "clapper": return 0.96f;
            case "wolf": case "ghost": return 0.99f;
            case "planet": case "leaf": return 1.04f;
            case "crown": return 1.05f;
            case "mushroom": return 1.06f;
            case "coffee": return 1.09f;
            case "rocket": case "moon": case "sun": case "star": case "cactus": case "headphones": return 1.12f;
            default: return 1f; // bunny, alien, popcorn: already in the middle
        }
    }
}
