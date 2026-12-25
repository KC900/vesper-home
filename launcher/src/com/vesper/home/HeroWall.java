package com.vesper.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;

/** Full-screen artwork that slowly drifts (Ken Burns) and cross-fades cleanly without flashes. */
class HeroWall extends FrameLayout implements Glass.Source {
    private final ImageView[] iv = new ImageView[2];
    private int front = -1;
    private int showGen;
    private Bitmap currentBitmap;
    private final View fallback;
    private long driftMs = 14000;

    HeroWall(Context c) {
        super(c);
        setBackgroundColor(Color.BLACK);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[] {0xFF06070C, 0xFF151A3A, 0xFF3A1D3F, 0xFF8A4A2A});
        fallback = new View(c);
        fallback.setBackground(g);
        addView(fallback, new LayoutParams(U.MATCH, U.MATCH));
        for (int i = 0; i < 2; i++) {
            iv[i] = new ImageView(c);
            iv[i].setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv[i].setAlpha(0f);
            iv[i].setPivotX(U.W / 2f);
            iv[i].setPivotY(U.H / 2f);
            addView(iv[i], new LayoutParams(U.MATCH, U.MATCH));
        }
    }

    void setDriftMs(long ms) { driftMs = ms; }

    /** Reduced motion (1.6.0): the picture stays still, no slow pan and zoom. */
    private boolean driftOff;

    void setDriftOff(boolean off) {
        if (off == driftOff) return;
        driftOff = off;
        removeCallbacks(driftTick);
        if (off && driftView != null) {
            driftView.setScaleX(1f);
            driftView.setScaleY(1f);
            driftView.setTranslationX(0f);
            driftView.setTranslationY(0f);
            Glass.markDirty();
        } else if (!off && driftView != null && !paused) {
            post(driftTick);
        }
    }

    private float tone;

    /** Evening tone, 0 = as shot, 1 = about 15% dimmer and warmer (red kept most, blue least). */
    void setTone(float t) {
        t = Math.max(0f, Math.min(1f, t));
        if (Math.abs(t - tone) < 0.002f && (t > 0f || tone == 0f)) return;
        tone = t;
        ColorMatrixColorFilter cf = t <= 0f ? null : new ColorMatrixColorFilter(new ColorMatrix(new float[] {
                1f - 0.12f * t, 0, 0, 0, 0,
                0, 1f - 0.16f * t, 0, 0, 0,
                0, 0, 1f - 0.26f * t, 0, 0,
                0, 0, 0, 1, 0}));
        for (ImageView v : iv) v.setColorFilter(cf);
        Glass.markDirty();
    }

    float tone() { return tone; }

    /** The picture up now (or on its way in), null when none: Ambient measures it (1.9.0). */
    Bitmap current() { return currentBitmap; }

    boolean hasImage() { return front >= 0; }

    void show(Bitmap b) { show(b, 0); }

    /** fadeMs 0 = the usual smooth cross-fade; ambient mode uses a slow one. */
    void show(Bitmap b, int fadeMs) {
        if (b == null || b == currentBitmap) return;
        currentBitmap = b;
        final int old = front;
        final int next = old < 0 ? 0 : 1 - old;
        final int fade = fadeMs > 0 ? fadeMs : old < 0 ? 500 : 700;
        final int gen = ++showGen;

        // Guarantee the outgoing layer stays 100% opaque underneath so rapid navigation never flashes
        // through to the background or fallback gradient.
        if (old >= 0) {
            final ImageView o = iv[old];
            o.animate().cancel();
            o.setAlpha(1f);
            if (fallback.getVisibility() != View.GONE) fallback.setVisibility(View.GONE);
        }

        final ImageView n = iv[next];
        n.animate().cancel();
        // Set alpha 0 BEFORE swapping bitmap and bringing to front so zero 1-frame flash can occur.
        n.setAlpha(0f);
        n.setScaleX(1f);
        n.setScaleY(1f);
        n.setTranslationX(0);
        n.setTranslationY(0);
        n.setImageBitmap(b);
        n.bringToFront();
        n.animate().alpha(1f).setDuration(fade).setInterpolator(new LinearInterpolator())
                .setUpdateListener(a -> Glass.markDirty()).start();
        Glass.markDirty();

        driftView = n;
        way = nextWay(way, (int) (Math.random() * 3));
        driftStart = System.currentTimeMillis() + 3000; // rest on the picture a moment first
        removeCallbacks(driftTick);
        postDelayed(driftTick, 3000);
        front = next;

        if (old >= 0) {
            final ImageView o = iv[old];
            postDelayed(() -> {
                if (gen == showGen && front != old) {
                    o.setAlpha(0f);
                    o.setImageDrawable(null); // let the old picture's memory go
                }
            }, fade + 60);
        } else {
            postDelayed(() -> {
                if (gen == showGen) fallback.setVisibility(View.GONE);
            }, fade + 60);
        }
    }

    /**
     * Lets go of the pictures (Home is out of sight on a low-RAM TV): the plain gradient shows until the next
     * {@link #show}, which fades in as on a first start.
     */
    void release() {
        removeCallbacks(driftTick);
        showGen++; // a cross-fade still running mustn't touch the layers afterwards
        for (ImageView v : iv) {
            v.animate().cancel();
            v.setAlpha(0f);
            v.setImageDrawable(null);
        }
        fallback.setVisibility(View.VISIBLE);
        front = -1;
        currentBitmap = null;
        driftView = null;
        Glass.markDirty();
    }

    /**
     * Which way each picture drifts (1.9.2): left or right, up or down, as signs of today's left-and-up. Every next
     * picture takes another one, so Home doesn't pull the same way all evening.
     */
    static final int[][] WAYS = {{1, 1}, {-1, -1}, {-1, 1}, {1, -1}};
    private int way = -1;

    /** The next picture's way: one of the three others, by {@code roll} (0 to 2); the first of all goes left and up. */
    static int nextWay(int last, int roll) {
        return last < 0 ? 0 : (last + 1 + Math.floorMod(roll, WAYS.length - 1)) % WAYS.length;
    }

    /**
     * Where the drift has the picture at {@code d} (0 at rest, 1 at its end) going {@code way}: {larger by, to the
     * side, up or down}, the last two as parts of the screen. Growing always outruns moving, so no edge comes into view.
     */
    static float[] drift(float d, int way) {
        int[] w = WAYS[Math.max(0, way)];
        return new float[] {1f + 0.08f * d, -0.035f * d * w[0], -0.012f * d * w[1]};
    }

    private ImageView driftView;
    private long driftStart;
    private boolean paused;

    /** Slow pan-and-zoom, stepped every other screen refresh: each step is a fraction of a pixel, so 30 fps is plenty. */
    private final Runnable driftTick = new Runnable() {
        @Override public void run() {
            if (paused || driftView == null || driftOff) return;
            long elapsed = System.currentTimeMillis() - driftStart;
            if (elapsed <= 0) {
                postDelayed(this, Math.min(250, -elapsed + 16));
                return;
            }
            long cycle = Math.max(4000, driftMs * 2);
            float t = (elapsed % cycle) / (float) cycle;
            float d = t < 0.5f ? t * 2f : 2f - t * 2f;            // 0 -> 1 -> 0
            d = d * d * (3f - 2f * d);                              // ease in/out
            float[] at = drift(d, way);
            driftView.setScaleX(at[0]);
            driftView.setScaleY(at[0]);
            driftView.setTranslationX(getWidth() * at[1]);
            driftView.setTranslationY(getHeight() * at[2]);
            Glass.markDirty();
            postDelayed(this, 33);
        }
    };

    /**
     * The pictures on screen now, back to front, while one fades into the next: each with its place on the screen, its
     * strength and its evening tone. Crystal draws them in its bent edges. Returns how many.
     */
    int pictures(Bitmap[] b, Matrix[] place, float[] strength, ColorFilter[] tone) {
        int n = 0;
        for (int i = 0; i < getChildCount() && n < b.length; i++) {
            View v = getChildAt(i);
            float a = v.getAlpha() * getAlpha(); // the whole backdrop steps aside for a live channel
            if (!(v instanceof ImageView) || a < 0.01f) continue;
            Drawable d = ((ImageView) v).getDrawable();
            Bitmap bm = d instanceof BitmapDrawable ? ((BitmapDrawable) d).getBitmap() : null;
            if (bm == null || bm.isRecycled()) continue;
            b[n] = bm;
            place[n].set(((ImageView) v).getImageMatrix());
            place[n].preScale(d.getIntrinsicWidth() / (float) bm.getWidth(), d.getIntrinsicHeight() / (float) bm.getHeight());
            place[n].postConcat(v.getMatrix());
            strength[n] = Math.min(1f, a);
            tone[n++] = ((ImageView) v).getColorFilter();
        }
        return n;
    }

    private long pausedAt;

    void pause() {
        if (!paused) pausedAt = System.currentTimeMillis();
        paused = true;
        removeCallbacks(driftTick);
    }

    void resume() {
        if (paused && pausedAt > 0) driftStart += System.currentTimeMillis() - pausedAt;
        pausedAt = 0;
        paused = false;
        removeCallbacks(driftTick);
        if (driftView != null) post(driftTick);
    }

    @Override
    public boolean capture(Bitmap dst, Canvas canvas) {
        if (getWidth() == 0) return false;
        canvas.drawColor(Color.BLACK);
        canvas.save();
        canvas.scale(dst.getWidth() / (float) getWidth(), dst.getHeight() / (float) getHeight());
        try {
            draw(canvas);
        } catch (Throwable t) {
            canvas.restore();
            return false;
        }
        canvas.restore();
        return true;
    }
}
