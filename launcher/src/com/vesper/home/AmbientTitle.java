package com.vesper.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

/**
 * The film's name in Ambient (1.9.2): its own logo, or its name in small capitals when it has none, when the logo is
 * dark, or when it isn't there in time. The picture never waits for it. At the bottom left and the top left in turns,
 * and moved a little each minute like the clock, so it never stays in one place on the screen. Home's Ambient and the
 * TV's screensaver both use it. Your own wallpapers have no name.
 */
final class AmbientTitle {
    /** The logo fits in this box (dp). */
    static final int MAX_W = 240, MAX_H = 64;
    /** How long a logo may take, from the picture's start: after that this picture keeps the name in text. */
    static final int WAIT_MS = 1200;
    private static final int OUT_MS = 300;
    private static final float TEXT_ALPHA = 0.72f, LOGO_ALPHA = 0.80f;

    private final Context app;
    private final Object owner;
    private final FrameLayout box;
    private final TextView name;
    private final ImageView logo;
    /** Which name is the newest: what an older one still waited for is dropped. */
    private int gen;
    /** How many names came by: the next one's place. */
    private int count;
    private boolean top;
    /** Where the name stands now (the one before it, until the new one is up), and the minute's step (1: not moved yet). */
    private boolean stands;
    private int step = 1;
    private Runnable put;

    /** {@code owner}: whose pictures these are ({@link Img#cancel}); {@code edge}: the edge margin in px. */
    AmbientTitle(Context c, FrameLayout into, float edge, Object owner) {
        app = c.getApplicationContext();
        this.owner = owner;
        box = new FrameLayout(c);
        name = V.caps(c, "", 9.5f, U.alpha(V.TEXT, 0.72f));
        name.setShadowLayer(V.dpf(10), 0, V.dpf(1.5f), 0xB3000000);
        box.addView(name, new FrameLayout.LayoutParams(U.WRAP, U.WRAP));
        logo = V.image(c, ImageView.ScaleType.FIT_CENTER);
        logo.setVisibility(View.GONE);
        box.addView(logo, new FrameLayout.LayoutParams(U.WRAP, U.WRAP));
        box.setAlpha(0f);
        box.setVisibility(View.GONE);
        FrameLayout.LayoutParams p = U.flp(U.WRAP, U.WRAP, Gravity.BOTTOM | Gravity.START);
        p.leftMargin = V.px(edge);
        p.topMargin = p.bottomMargin = V.dp(40);
        into.addView(box, p);
    }

    /** "Heat  ·  1995"; empty for no title. */
    static String line(Nuvio.Item it) {
        if (it == null || it.title == null || it.title.isEmpty()) return "";
        return it.year == null || it.year.isEmpty() ? it.title : it.title + "  \u00b7  " + it.year;
    }

    /** Whether the {@code n}th name (from 0) is at the top left; the others are at the bottom left. */
    static boolean onTop(int n) { return n % 2 != 0; }

    /** A {@code w} x {@code h} logo as large as fits in {@code maxW} x {@code maxH}, in its own shape: {width, height}. */
    static int[] fit(int w, int h, int maxW, int maxH) {
        if (w <= 0 || h <= 0) return new int[] {0, 0};
        float k = Math.min(maxW / (float) w, maxH / (float) h);
        return new int[] {Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k))};
    }

    /**
     * When a name goes up, in ms after its picture: {@code out} is when the one before it is gone, {@code answered}
     * when its logo came or turned out not to be there (below 0: not yet).
     */
    static long at(long out, long answered) {
        return Math.max(out, answered < 0 ? WAIT_MS : Math.min(answered, WAIT_MS));
    }

    /** The picture of {@code it} goes up (null, or one without a name: nothing shows). Returns whether its name is at the top left. */
    boolean show(final Nuvio.Item it, final int fadeMs) {
        final String text = line(it);
        if (text.isEmpty()) {
            hide(fadeMs);
            return false;
        }
        final int g = ++gen;
        drop();
        top = onTop(count++);
        final boolean here = top;
        final long start = SystemClock.uptimeMillis();
        final long out = box.getVisibility() == View.VISIBLE && box.getAlpha() > 0.02f ? OUT_MS : 0;
        box.animate().cancel();
        if (out > 0) box.animate().alpha(0f).setDuration(out).withEndAction(null).start();
        plan(g, text, null, here, fadeMs, start + at(out, -1));
        askLogo(it, g, bm -> {
            if (g != gen || put == null) return; // another picture came, or its name is up in text already
            Bitmap use = bm == null || GuideActivity.darkLogo(bm) ? null : bm;
            plan(g, text, use, here, fadeMs, start + at(out, SystemClock.uptimeMillis() - start));
        });
        return top;
    }

    private void plan(int g, String text, Bitmap bm, boolean here, int fadeMs, long when) {
        drop();
        put = () -> {
            put = null;
            if (g == gen) up(text, bm, here, fadeMs);
        };
        U.MAIN.postAtTime(put, Math.max(when, SystemClock.uptimeMillis()));
    }

    private void drop() {
        if (put != null) U.MAIN.removeCallbacks(put);
        put = null;
    }

    private void askLogo(final Nuvio.Item it, final int g, final Img.Cb done) {
        if (!TextUtils.isEmpty(it.logo)) {
            load(it.logo, done);
            return;
        }
        U.IO.execute(() -> {
            String found = null;
            try {
                found = Streaming.tmdbLogo(app, it);
            } catch (Throwable t) {
                // no logo: the name in text
            }
            final String url = found;
            U.MAIN.post(() -> {
                if (g != gen) return;
                if (url == null) done.done(null); else load(url, done);
            });
        });
    }

    private void load(String url, Img.Cb done) {
        Img.load(app, url, V.dp(MAX_W), Img.Lane.SHOWN, owner, box, done);
    }

    private void up(String text, Bitmap bm, boolean here, int fadeMs) {
        name.setText(text);
        name.setVisibility(bm == null ? View.VISIBLE : View.GONE);
        logo.setVisibility(bm == null ? View.GONE : View.VISIBLE);
        logo.setImageBitmap(bm);
        if (bm != null) {
            int[] size = fit(bm.getWidth(), bm.getHeight(), V.dp(MAX_W), V.dp(MAX_H));
            logo.setLayoutParams(new FrameLayout.LayoutParams(size[0], size[1]));
        }
        FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) box.getLayoutParams();
        p.gravity = (here ? Gravity.TOP : Gravity.BOTTOM) | Gravity.START;
        box.setLayoutParams(p);
        box.setVisibility(View.VISIBLE);
        box.animate().cancel();
        stands = here;
        box.setTranslationX(V.dpf(moved()[0])); // this corner's own place (1.9.2)
        box.setTranslationY(V.dpf(moved()[1]));
        box.setAlpha(0f);
        box.animate().alpha(bm == null ? TEXT_ALPHA : LOGO_ALPHA).setDuration(fadeMs).withEndAction(null).start();
    }

    /** Each minute, with the clock: a little to the side, and towards the middle of the screen. */
    void nudge(int step) {
        this.step = step;
        box.animate().translationX(V.dpf(moved()[0])).translationY(V.dpf(moved()[1])).setDuration(1800).start();
    }

    private float[] moved() { return place(step, stands); }

    /** dp from its corner in minute {@code step}. */
    static float[] place(int step, boolean top) {
        float[] n = Ambient.nudge(step);
        return new float[] {n[0], top ? -n[1] : n[1]};
    }

    void hide(int ms) {
        final int g = ++gen;
        drop();
        box.animate().cancel();
        if (ms <= 0) {
            gone(g);
            return;
        }
        box.animate().alpha(0f).setDuration(ms).withEndAction(() -> gone(g)).start();
    }

    private void gone(int g) {
        if (g != gen) return; // a new name came meanwhile
        box.setAlpha(0f);
        box.setVisibility(View.GONE);
        logo.setImageBitmap(null); // its memory with it
    }
}
