package com.vesper.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;

/**
 * The light that runs once around the highlight's ring when it lands (1.9.1, part 4 of the build brief; Kristof,
 * 22 Dec: "without the glow", 23 Dec: a whole circle, its tail in the artwork's colour), and the soft ring that shows
 * where you are when Home comes back. It lies over Home beside {@link FocusRing} and draws nothing else: every place
 * draws its own ring ({@link EdgeRing}). The tail is one rounded line in a sweep of colour and the head one short line:
 * loose lines are extra work for a slow TV. It's only as big as what it runs around, with room for the zoom and the soft
 * ring, and goes along with it: Android draws everything under a view again when it changes, and as big as Home that was
 * the whole screen for every picture (1.9.1-beta.5). It measures the view as drawn each frame (its zoom and lift
 * included), and asks for frames only while something is on its way. Timing in {@link Light}.
 */
final class FocusLight extends View implements ViewTreeObserver.OnPreDrawListener {
    private final Paint head = new Paint(Paint.ANTI_ALIAS_FLAG), tail = new Paint(Paint.ANTI_ALIAS_FLAG),
            soft = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path outline = new Path(), piece = new Path();
    private final PathMeasure measure = new PathMeasure();
    private final RectF rect = new RectF(), bend = new RectF();
    private final int[] me = new int[2], at = new int[2];
    private final float[] place = new float[Light.SWEEP], strong = new float[Light.SWEEP];
    private final int[] colours = new int[Light.SWEEP];
    private final Matrix turn = new Matrix();
    private View target;
    /** The target's corners in px at its own size; below 0: half its height (round buttons, the chip, More info). */
    private float corner;
    /** The tail's colour, as it was when the highlight landed. */
    private int colour;
    private long start;
    private boolean here;

    FocusLight(Context c) {
        super(c);
        setFocusable(false);
        setClickable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setWillNotDraw(false);
        for (Paint p : new Paint[] {head, tail, soft}) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
        }
    }

    /**
     * Where the light lies, over the whole of Home. It always keeps its child within the child's own edges: Home switches
     * that off everywhere, so rings can stick out ({@link V#unclip}), and then Android counts the whole screen as changed.
     */
    static final class Frame extends FrameLayout {
        Frame(Context c, FocusLight light) {
            super(c);
            addView(light, new LayoutParams(0, 0)); // as big as what it runs around: follow
        }

        @Override public void setClipChildren(boolean clip) {
            super.setClipChildren(true);
        }
    }

    /** The highlight landed on {@code v}: one round of the light, afresh; the one before is dropped. */
    void light(View v, float cornerPx, int tailColour, boolean reduced) {
        play(v, cornerPx, tailColour, false, reduced);
    }

    /** Home is back with the highlight on {@code v}: the light runs once and the soft ring grows out of it. */
    void here(View v, float cornerPx, int tailColour, boolean reduced) {
        play(v, cornerPx, tailColour, true, reduced);
    }

    /** Nothing more to draw (the highlight went elsewhere, or Home is leaving). */
    void stop() {
        if (target == null) return;
        target = null;
        invalidate();
    }

    View target() {
        return target;
    }

    private void play(View v, float cornerPx, int tailColour, boolean h, boolean reduced) {
        if (v == null || reduced) {
            stop();
            return;
        }
        target = v;
        corner = cornerPx;
        colour = tailColour;
        here = h;
        start = SystemClock.uptimeMillis();
        follow(v);
        invalidate();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getViewTreeObserver().addOnPreDrawListener(this);
    }

    @Override protected void onDetachedFromWindow() {
        target = null;
        getViewTreeObserver().removeOnPreDrawListener(this);
        super.onDetachedFromWindow();
    }

    /** Each frame, while the light runs: along with what it runs around. */
    @Override public boolean onPreDraw() {
        if (target != null) follow(target);
        return true;
    }

    /** Lies the layer over {@code v}'s middle, in whole pixels. */
    private void follow(View v) {
        if (v.getWidth() <= 0 || !measure(v)) return; // not laid out yet: the next frame
        int w = Light.room(v.getWidth(), v.getHeight(), V.ring()), h = Light.room(v.getHeight(), v.getWidth(), V.ring());
        ViewGroup.LayoutParams lp = getLayoutParams();
        if (lp.width != w || lp.height != h) { // never between icons of one size
            lp.width = w;
            lp.height = h;
            setLayoutParams(lp);
        }
        setTranslationX(Math.round(getTranslationX() + rect.centerX() - w / 2f));
        setTranslationY(Math.round(getTranslationY() + rect.centerY() - h / 2f));
    }

    @Override protected void onDraw(Canvas c) {
        View v = target;
        if (v == null) return;
        long ms = SystemClock.uptimeMillis() - start;
        if (!Light.running(ms, here, false) || !v.isAttachedToWindow() || !v.isShown() || !measure(v)) {
            target = null; // over: this frame draws nothing, and no more are asked for
            return;
        }
        float zoom = v.getScaleX(), ring = V.ring() * zoom;
        float r = ((corner < 0 ? v.getHeight() / 2f : corner) - ringIn()) * zoom;
        r = Math.max(0f, Math.min(r, Math.min(rect.width(), rect.height()) / 2f));
        if (here) {
            float a = Light.hereAlpha(ms, false);
            if (a > 0f) {
                float s = Light.hereScale(ms), out = Light.hereOut(rect.width(), rect.height(), ms);
                soft.setStrokeWidth(ring);
                soft.setColor(U.alpha(0xFFFFFFFF, a * 0.9f));
                c.drawRoundRect(rect.left - out, rect.top - out, rect.right + out, rect.bottom + out, r * s, r * s, soft);
            }
        }
        float strength = Light.strength(ms, false);
        if (strength > 0f) {
            float wide = ring * Light.WIDE, along = Light.along(ms);
            float from = Light.sweep(rect.width(), rect.height(), r, along, wide, place, strong);
            if (!Float.isNaN(from)) {
                for (int n = 0; n < Light.SWEEP; n++) colours[n] = U.alpha(colour, strength * strong[n]);
                SweepGradient sweep = new SweepGradient(rect.centerX(), rect.centerY(), colours, place);
                turn.setRotate(from, rect.centerX(), rect.centerY());
                sweep.setLocalMatrix(turn);
                tail.setShader(sweep);
                tail.setStrokeWidth(wide);
                c.drawRoundRect(rect, r, r, tail);
            }
            outline(r);
            measure.setPath(outline, true);
            float len = measure.getLength();
            piece.reset();
            measure.getSegment(Math.max(0f, (along - Light.HEAD) * len), along * len, piece, true);
            head.setStrokeWidth(wide);
            head.setColor(U.alpha(0xFFFFFFFF, strength * Light.HEAD_ALPHA));
            c.drawPath(piece, head);
        }
        postInvalidateOnAnimation(); // the next frame; the one after the end draws nothing and asks for no more
    }

    /** The ring's outline from its top left corner, clockwise: where the light sets off. */
    private void outline(float r) {
        float l = rect.left, t = rect.top, rt = rect.right, b = rect.bottom, d = 2 * r;
        outline.reset();
        outline.moveTo(l + r, t);
        bend(rt - d, t, d, 270f);
        bend(rt - d, b - d, d, 0f);
        bend(l, b - d, d, 90f);
        bend(l, t, d, 180f);
        outline.close();
    }

    /** On to the next corner and around it. */
    private void bend(float left, float top, float d, float from) {
        bend.set(left, top, left + d, top + d);
        outline.arcTo(bend, from, 90f);
    }

    /** How far the ring lies inside the target's edge: a dock tile's is around its icon, a button's is its own edge. */
    private float ringIn() {
        return V.ringIn(corner < 0 ? 0 : V.dp(HomeActivity.CARD_PAD));
    }

    /** The view's outline as drawn (its zoom and lift included), in this view's coordinates; inset so it sits on the ring. */
    private boolean measure(View v) {
        if (!(v.getParent() instanceof View)) return false;
        View parent = (View) v.getParent();
        parent.getLocationInWindow(at);
        getLocationInWindow(me);
        float sx = v.getScaleX(), sy = v.getScaleY();
        float l = at[0] - me[0] + v.getLeft() + v.getTranslationX();
        float t = at[1] - me[1] + v.getTop() + v.getTranslationY();
        float px = l + v.getPivotX(), py = t + v.getPivotY();
        rect.set(px - (px - l) * sx, py - (py - t) * sy,
                px + (l + v.getWidth() - px) * sx, py + (t + v.getHeight() - py) * sy);
        rect.inset(ringIn() * sx, ringIn() * sy);
        return rect.width() > 0 && rect.height() > 0;
    }
}
