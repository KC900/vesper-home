package com.vesper.home;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * "Liquid glass" panels for Android 11, which has no live blur. A few times a second we take a
 * tiny copy of the background (video frame or artwork), blur it, and every glass panel paints the
 * part of it that sits behind the panel, then adds tint, sheen and a bright rim.
 */
final class Glass {
    interface Source {
        boolean capture(Bitmap dst, Canvas canvas);
    }

    static final int BW = 192, BH = 108;

    private static Source source;
    private static Bitmap work, blurred, spare;
    /** Crystal only: the same copy, only softened (its panels show the picture behind them). */
    private static Bitmap soft, softSpare;
    private static Canvas workCanvas;
    private static int[] px, tmp;
    private static boolean running;
    private static boolean enabled = true;
    private static boolean inFlight;
    private static boolean dirty = true;
    private static final List<WeakReference<View>> hosts = new ArrayList<>();
    private static int periodMs = 250;

    private static final Runnable loop = new Runnable() {
        @Override public void run() {
            if (!running) return;
            if (Finish.readShading()) invalidateAll();
            update();
            U.MAIN.postDelayed(this, periodMs);
        }
    };

    static void setSource(Source s) { source = s; dirty = true; }

    static void markDirty() { dirty = true; }

    static Bitmap latestBlurred() { return blurred; }

    /** The softened copy (Crystal); the blurred one until there is one. */
    static Bitmap soft() { return soft != null ? soft : blurred; }

    /** The backdrop the copies come from, when it's artwork. */
    static HeroWall wall() { return source instanceof HeroWall ? (HeroWall) source : null; }

    static void setEnabled(boolean e) {
        enabled = e;
        if (e) dirty = true;
        invalidateAll();
    }

    static void start() {
        if (running) return;
        running = true;
        dirty = true;
        U.MAIN.post(loop);
    }

    static void stop() {
        running = false;
        U.MAIN.removeCallbacks(loop);
    }

    /** Slow down while nothing glassy is on screen (ambient mode). */
    static void setPeriod(int ms) { periodMs = ms; }

    static void update() {
        if (source == null || !enabled || inFlight || (!dirty && blurred != null)) return;
        if (work == null) {
            work = Bitmap.createBitmap(BW, BH, Bitmap.Config.ARGB_8888);
            workCanvas = new Canvas(work);
            px = new int[BW * BH];
            tmp = new int[BW * BH];
        }
        boolean ok;
        try {
            ok = source.capture(work, workCanvas);
        } catch (Throwable t) {
            ok = false;
        }
        if (!ok) return;
        dirty = false;
        inFlight = true;
        work.getPixels(px, 0, BW, 0, 0, BW, BH);
        final int[] p = px, t = tmp;
        final int[] clear = Finish.kind == Finish.CRYSTAL ? px.clone() : null;
        U.BLUR.execute(() -> {
            if (clear != null) {
                boxBlur(clear, t, BW, BH, 1);
                boxBlur(clear, t, BW, BH, 1);
            }
            boxBlur(p, t, BW, BH, 7);
            boxBlur(p, t, BW, BH, 7);
            boxBlur(p, t, BW, BH, 6);
            U.MAIN.post(() -> {
                inFlight = false;
                if (!enabled) return;
                Bitmap out = spare;
                if (out == null) out = Bitmap.createBitmap(BW, BH, Bitmap.Config.ARGB_8888);
                out.setPixels(p, 0, BW, 0, 0, BW, BH);
                spare = blurred;
                blurred = out;
                if (clear != null) {
                    Bitmap s = softSpare != null ? softSpare : Bitmap.createBitmap(BW, BH, Bitmap.Config.ARGB_8888);
                    s.setPixels(clear, 0, BW, 0, 0, BW, BH);
                    softSpare = soft;
                    soft = s;
                }
                Finish.newCopy();
                invalidateAll();
            });
        });
    }

    static void register(View v) {
        hosts.add(new WeakReference<>(v));
    }

    /** As {@link #register}, for a view that may get a new surface with every focus. */
    static void registerOnce(View v) {
        for (WeakReference<View> w : hosts) if (w.get() == v) return;
        register(v);
    }

    static void invalidateAll() {
        Iterator<WeakReference<View>> it = hosts.iterator();
        while (it.hasNext()) {
            View v = it.next().get();
            if (v == null) { it.remove(); continue; }
            if (v.isShown() && v.getAlpha() > 0.01f) v.invalidate();
        }
    }

    /**
     * Home rebuilt its views: forget those (and any already gone), but not another screen's. Settings stays open over
     * Home through a theme, layout or profile change, and its blurred backdrop and glass panel must keep redrawing
     * with each new copy (Gemini's final 1.7.0 review, P2-1).
     */
    static void clearHosts(android.content.Context owner) {
        Iterator<WeakReference<View>> it = hosts.iterator();
        while (it.hasNext()) {
            View v = it.next().get();
            if (!keepOnRebuild(v == null, v != null && ownedBy(v.getContext(), owner))) it.remove();
        }
    }

    /** A host stays through Home's rebuild unless it's gone or one of the rebuilding screen's own views. */
    static boolean keepOnRebuild(boolean gone, boolean owned) {
        return !gone && !owned;
    }

    private static boolean ownedBy(android.content.Context c, android.content.Context owner) {
        for (int i = 0; c != null && i < 8; i++) { // a view's context may be a wrapper (a theme) around the screen
            if (c == owner) return true;
            if (!(c instanceof android.content.ContextWrapper)) return false;
            c = ((android.content.ContextWrapper) c).getBaseContext();
        }
        return false;
    }

    /** Separable box blur on ARGB pixels, in place. */
    private static void boxBlur(int[] p, int[] t, int w, int h, int r) {
        int div = r * 2 + 1;
        for (int y = 0; y < h; y++) {
            int off = y * w;
            int ra = 0, rr = 0, rg = 0, rb = 0;
            for (int i = -r; i <= r; i++) {
                int c = p[off + Math.min(w - 1, Math.max(0, i))];
                ra += c >>> 24; rr += (c >> 16) & 255; rg += (c >> 8) & 255; rb += c & 255;
            }
            for (int x = 0; x < w; x++) {
                t[off + x] = ((ra / div) << 24) | ((rr / div) << 16) | ((rg / div) << 8) | (rb / div);
                int in = p[off + Math.min(w - 1, x + r + 1)];
                int outc = p[off + Math.max(0, x - r)];
                ra += (in >>> 24) - (outc >>> 24);
                rr += ((in >> 16) & 255) - ((outc >> 16) & 255);
                rg += ((in >> 8) & 255) - ((outc >> 8) & 255);
                rb += (in & 255) - (outc & 255);
            }
        }
        for (int x = 0; x < w; x++) {
            int ra = 0, rr = 0, rg = 0, rb = 0;
            for (int i = -r; i <= r; i++) {
                int c = t[Math.min(h - 1, Math.max(0, i)) * w + x];
                ra += c >>> 24; rr += (c >> 16) & 255; rg += (c >> 8) & 255; rb += c & 255;
            }
            for (int y = 0; y < h; y++) {
                p[y * w + x] = ((ra / div) << 24) | ((rr / div) << 16) | ((rg / div) << 8) | (rb / div);
                int in = t[Math.min(h - 1, y + r + 1) * w + x];
                int outc = t[Math.max(0, y - r) * w + x];
                ra += (in >>> 24) - (outc >>> 24);
                rr += ((in >> 16) & 255) - ((outc >> 16) & 255);
                rg += ((in >> 8) & 255) - ((outc >> 8) & 255);
                rb += (in & 255) - (outc & 255);
            }
        }
    }

    /** Background drawable for a glass panel. */
    static final class Panel extends Drawable {
        private final View host;
        private final float radius;
        private int tint;
        private float rimStrength = 1f;
        private final float sheenScale;
        private final Paint glassPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint tintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint edgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int edge;
        private final RectF rect = new RectF();
        private final Matrix m = new Matrix();
        private final int[] loc = new int[2];
        private Bitmap shaderBitmap;
        private BitmapShader shader;
        private int lastW = -1, lastH = -1;

        Panel(View host, float radiusUnits, int tint) {
            this(host, radiusUnits, tint, 165);
        }

        Panel(View host, float radiusUnits, int tint, int blurAlpha) {
            this(host, radiusUnits, tint, blurAlpha, 1f);
        }

        Panel(View host, float radiusUnits, int tint, int blurAlpha, float finishStrength) {
            this.host = host;
            this.radius = U.f(radiusUnits);
            this.tint = tint;
            int ba = Math.max(0, Math.min(255, blurAlpha));
            this.sheenScale = (ba < 30 ? 0.35f : (ba < 90 ? 0.58f : 1f)) * finishStrength;
            // Subtle, genuinely see-through Liquid Glass: keep natural backdrop tones (avoid neon
            // oversaturation on vivid red/blue art) and let the real shaded background show through.
            ColorMatrix cm = new ColorMatrix();
            cm.setSaturation(1.12f);
            ColorMatrix tone = new ColorMatrix(new float[] {
                    0.78f, 0, 0, 0, 4,
                    0, 0.78f, 0, 0, 4,
                    0, 0, 0.80f, 0, 6,
                    0, 0, 0, 1, 0});
            cm.postConcat(tone);
            glassPaint.setColorFilter(new ColorMatrixColorFilter(cm));
            glassPaint.setAlpha(ba);
            rimPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setStrokeWidth(Math.max(1f, U.f(0.95f)));
            register(host);
        }

        void setGlassTint(int t) { tint = t; invalidateSelf(); }
        void setRim(float s) { rimStrength = s; lastH = -1; invalidateSelf(); }
        /** Faint dark hairline around the outside of the light rim: invisible on dark art, it keeps
         *  small glass shapes from dissolving into bright skies without tinting the glass darker. */
        void setEdge(int color) { edge = color; invalidateSelf(); }

        @Override public void draw(Canvas c) {
            Rect b = getBounds();
            rect.set(b);
            if (rect.width() <= 0 || rect.height() <= 0) return;
            Bitmap bl = blurred;
            if (enabled && bl != null) {
                if (shaderBitmap != bl) {
                    shaderBitmap = bl;
                    shader = new BitmapShader(bl, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                    glassPaint.setShader(shader);
                }
                host.getLocationInWindow(loc);
                float hs = host.getScaleX() == 0 ? 1 : host.getScaleX();
                float vs = host.getScaleY() == 0 ? 1 : host.getScaleY();
                m.setScale(U.W / (float) BW, U.H / (float) BH);
                m.postTranslate(-loc[0], -loc[1]);
                m.postScale(1f / hs, 1f / vs);
                shader.setLocalMatrix(m);
                c.drawRoundRect(rect, radius, radius, glassPaint);
            }
            tintPaint.setColor(enabled && bl != null ? tint : U.mix(tint, 0xE0101216, 0.6f));
            c.drawRoundRect(rect, radius, radius, tintPaint);
            if (lastW != b.width() || lastH != b.height()) {
                lastW = b.width();
                lastH = b.height();
                // Delicate top specular sheen + subtle bottom bounce light
                sheenPaint.setShader(new LinearGradient(0, b.top, 0, b.bottom,
                        new int[] {
                                U.alpha(0xFFFFFFFF, 0.17f * sheenScale),
                                U.alpha(0xFFFFFFFF, 0.04f * sheenScale),
                                0x00FFFFFF,
                                U.alpha(0xFFFFFFFF, 0.02f * sheenScale),
                                U.alpha(0xFFFFFFFF, 0.07f * sheenScale)},
                        new float[] {0f, 0.22f, 0.48f, 0.84f, 1f}, Shader.TileMode.CLAMP));
                // Refined diagonal refractive hairline rim
                float rimTop = sheenScale < 0.45f ? 0.36f : (sheenScale < 1f ? 0.46f : 0.58f);
                float rimMid = sheenScale < 0.45f ? 0.10f : 0.12f;
                float rimBot = sheenScale < 0.45f ? 0.18f : (sheenScale < 1f ? 0.22f : 0.28f);
                rimPaint.setShader(new LinearGradient(b.left, b.top, b.right * 0.65f, b.bottom,
                        new int[] {
                                U.alpha(0xFFFFFFFF, rimTop * rimStrength),
                                U.alpha(0xFFFFFFFF, rimMid * rimStrength),
                                U.alpha(0xFFFFFFFF, rimBot * rimStrength)},
                        new float[] {0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
            }
            c.drawRoundRect(rect, radius, radius, sheenPaint);
            if (edge != 0) {
                edgePaint.setStyle(Paint.Style.STROKE);
                edgePaint.setStrokeWidth(rimPaint.getStrokeWidth());
                edgePaint.setColor(edge);
                float ei = edgePaint.getStrokeWidth() / 2f;
                rect.inset(ei, ei);
                c.drawRoundRect(rect, radius - ei, radius - ei, edgePaint);
                rect.inset(ei, ei);
            }
            float inset = rimPaint.getStrokeWidth() / 2f;
            rect.inset(inset, inset);
            c.drawRoundRect(rect, radius - inset, radius - inset, rimPaint);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
