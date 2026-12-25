package com.vesper.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;

/**
 * The soft dark fades behind Ambient's text, one towards each corner that has any (1.9.0: the two along the bottom;
 * 1.9.2: the top left too, where the film's name is every other picture): none on a dark picture,
 * as much as a light one needs there (Tone.ambient). Home's Ambient and the TV's screensaver both use it, over the pictures and their
 * 32% shade, under the text. Each picture is measured off the main thread; its fade comes with it.
 */
final class AmbientFade {
    static final float[] NONE = {0f, 0f, 0f};
    private final View left, right, top;
    /** The film's name is at the top left, so its fade is there and not at the bottom left. */
    private boolean nameOnTop;

    /** The fades, added to {@code into} at {@code index} (under what comes after them), hidden. */
    AmbientFade(Context c, FrameLayout into, int index, int screenW, int screenH) {
        left = corner(c, false);
        right = corner(c, true);
        int h = Math.round(screenH * Tone.FADE_BOX_H);
        into.addView(left, index, U.flp(screenW, h, Gravity.BOTTOM | Gravity.START));
        into.addView(right, index + 1, U.flp(screenW, h, Gravity.BOTTOM | Gravity.START));
        top = corner(c, false);
        top.setScaleY(-1f); // the bottom left's, upside down
        into.addView(top, index + 2, U.flp(screenW, h, Gravity.TOP | Gravity.START));
    }

    private static View corner(Context c, boolean right) {
        Bitmap px = Bitmap.createBitmap(Tone.fadePixels(Tone.FADE_PX_W, Tone.FADE_PX_H, right), Tone.FADE_PX_W, Tone.FADE_PX_H,
                Bitmap.Config.ARGB_8888);
        BitmapDrawable d = new BitmapDrawable(c.getResources(), px);
        d.setFilterBitmap(true); // stretched smooth, no steps
        View v = new View(c);
        v.setBackground(d);
        v.setAlpha(0f);
        v.setFocusable(false);
        return v;
    }

    /** On a picture worker, never the main thread: what each corner needs, from the picture as a {@code sw} x {@code sh} screen shows it. */
    static float[] measure(Bitmap bm, int sw, int sh) {
        if (bm == null) return NONE;
        try {
            int[] r = Tone.shown(bm.getWidth(), bm.getHeight(), sw, sh);
            int cw = r[2] - r[0], ch = r[3] - r[1];
            // the part the screen shows, made small in one step: no full-size copy of it first (1.9.0, Gemini)
            android.graphics.Matrix m = new android.graphics.Matrix();
            m.setScale(Tone.SAMPLE_W / (float) cw, Tone.SAMPLE_H / (float) ch);
            Bitmap small = Bitmap.createBitmap(bm, r[0], r[1], cw, ch, m, true);
            if (small.getWidth() != Tone.SAMPLE_W || small.getHeight() != Tone.SAMPLE_H) { // a pixel off, rounding
                Bitmap exact = Bitmap.createScaledBitmap(small, Tone.SAMPLE_W, Tone.SAMPLE_H, true);
                if (small != bm && small != exact) small.recycle();
                small = exact;
            }
            int[] px = new int[Tone.SAMPLE_W * Tone.SAMPLE_H];
            small.getPixels(px, 0, Tone.SAMPLE_W, 0, 0, Tone.SAMPLE_W, Tone.SAMPLE_H);
            if (small != bm) small.recycle();
            return Tone.ambient(px, Tone.SAMPLE_W, Tone.SAMPLE_H);
        } catch (Throwable t) {
            return NONE; // a picture let go meanwhile: no extra fade
        }
    }

    /** To {@code need} (from {@link #measure}) in {@code ms}, the picture's own fade; 0 at once. */
    void show(float[] need, int ms) {
        to(left, nameOnTop ? 0f : need[0] * Tone.AMBIENT_FADE_MAX, ms);
        to(right, need[1] * Tone.AMBIENT_FADE_MAX, ms);
        to(top, nameOnTop ? need[2] * Tone.AMBIENT_FADE_MAX : 0f, ms);
    }

    /** Where the name of the picture that comes next is ({@link AmbientTitle#show}): told before its {@link #show}. */
    void nameOnTop(boolean top) { nameOnTop = top; }

    void hide(int ms) { show(NONE, ms); }

    private static void to(View v, float alpha, int ms) {
        v.animate().cancel();
        if (ms <= 0) v.setAlpha(alpha);
        else v.animate().alpha(alpha).setDuration(ms).start();
    }
}
