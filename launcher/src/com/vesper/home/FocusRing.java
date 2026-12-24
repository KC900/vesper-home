package com.vesper.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewTreeObserver;

/**
 * The one focus ring of Home's content shelves (1.6.0). It sits over the shelves, draws nothing but its outline,
 * and follows the focused card where it is on screen each frame: while a row scrolls, while the card zooms, and
 * while it glides over from the card before (see {@link Glide}). Focus never waits for it.
 */
final class FocusRing extends View implements ViewTreeObserver.OnPreDrawListener {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float radius, stroke;
    /** How far inside the card its picture is, px (0: the card is its own edge); the ring lies on that picture's edge. */
    private int pad;
    private final RectF rect = new RectF(), from = new RectF(), live = new RectF();
    private final int[] me = new int[2], at = new int[2];
    private View target;
    private long start;
    private int dur;
    private boolean shown;

    FocusRing(Context c) {
        super(c);
        setFocusable(false);
        setClickable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setWillNotDraw(false);
        stroke = V.ring();
        radius = V.dpf(14f);
        paint.setStyle(Paint.Style.STROKE);
        setAlpha(0f);
    }

    View target() {
        return shown ? target : null;
    }

    /** On screen at a card, or just left one whose row is being refilled (see {@link #lose}). */
    boolean isShowing() {
        return shown && !rect.isEmpty();
    }

    /** Waits for the next card a moment, so a row refilled under the ring doesn't make it blink. */
    static final int LOSE_MS = 90;
    private int loseFadeMs;
    private final Runnable lost = () -> hide(loseFadeMs);

    /** Focus left the card: the ring stays put for {@link #LOSE_MS}, then fades unless another card took focus. */
    void lose(int fadeMs) {
        if (!shown) return;
        loseFadeMs = fadeMs;
        removeCallbacks(lost);
        postDelayed(lost, LOSE_MS);
    }

    /**
     * To {@code card}, with its picture {@code inside} px within it: over {@code ms} from where the ring is now (0: there
     * at once); it fades in if it was hidden.
     */
    void glideTo(View card, int inside, int ms, boolean reduced) {
        removeCallbacks(lost);
        boolean was = isShowing();
        if (was) from.set(rect);
        target = card;
        pad = inside;
        start = SystemClock.uptimeMillis();
        dur = was ? ms : 0;
        shown = true;
        animate().cancel();
        if (!was) {
            if (reduced) setAlpha(1f);
            else animate().alpha(1f).setDuration(V.FOCUS_MS).start();
        } else {
            setAlpha(1f);
        }
        invalidate();
    }

    /** What {@link #hide} does: nothing, clear at once, or fade out. */
    static final int HIDE_NONE = 0, HIDE_NOW = 1, HIDE_FADE = 2;

    /**
     * At once ({@code ms} 0) clears the ring whatever it was doing, a fade already on its way included: that fade
     * started with {@code shown} false, so going by {@code shown} alone left it running (1.6.0-beta.11: Codex's
     * beta.10 review). A fade only starts on a ring that's up.
     */
    static int hideStep(boolean shown, int ms) {
        return ms <= 0 ? HIDE_NOW : shown ? HIDE_FADE : HIDE_NONE;
    }

    /** Focus left the shelves: the ring fades out ({@code ms} 0: at once). */
    void hide(int ms) {
        removeCallbacks(lost);
        int step = hideStep(shown, ms);
        if (step == HIDE_NONE) return;
        shown = false;
        target = null;
        animate().cancel();
        if (step == HIDE_NOW) setAlpha(0f);
        else animate().alpha(0f).setDuration(ms).start();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getViewTreeObserver().addOnPreDrawListener(this);
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(lost);
        getViewTreeObserver().removeOnPreDrawListener(this);
        super.onDetachedFromWindow();
    }

    /**
     * The card is gone, refilled or hidden. Not while Home itself is out of sight (an app, a service's page, the
     * screensaver): Android still asks for a frame then and no card counts as shown, so the ring let go, and as focus
     * never moved, nothing brought it back (1.6.0 to 1.7.0). Pure.
     */
    static boolean lost(boolean homeShown, boolean attached, boolean cardShown) {
        return homeShown && (!attached || !cardShown);
    }

    /** Each frame: redraw only when the card moved or the glide is still on its way. */
    @Override public boolean onPreDraw() {
        if (!shown || target == null) return true;
        if (lost(isShown(), target.isAttachedToWindow(), target.isShown())) {
            target = null; // its row was refilled or hidden: wait a moment for the card that takes its place
            lose(0);
            return true;
        }
        if (!measure(target, live)) return true;
        float t = dur <= 0 ? 1f : (SystemClock.uptimeMillis() - start) / (float) dur;
        float e = Glide.ease(t);
        float l = from.left + (live.left - from.left) * e, tp = from.top + (live.top - from.top) * e;
        float r = from.right + (live.right - from.right) * e, b = from.bottom + (live.bottom - from.bottom) * e;
        if (t >= 1f) {
            l = live.left;
            tp = live.top;
            r = live.right;
            b = live.bottom;
        }
        if (l != rect.left || tp != rect.top || r != rect.right || b != rect.bottom) {
            rect.set(l, tp, r, b);
            invalidate();
        }
        if (t < 1f) postInvalidateOnAnimation(); // keep the frames coming until it lands
        return true;
    }

    /** The card's outline as drawn (its zoom included), in this view's coordinates; inset to where its ring lies. */
    private boolean measure(View card, RectF out) {
        if (!(card.getParent() instanceof View)) return false;
        View parent = (View) card.getParent();
        parent.getLocationInWindow(at);
        getLocationInWindow(me);
        float sx = card.getScaleX(), sy = card.getScaleY();
        float l = at[0] - me[0] + card.getLeft() + card.getTranslationX();
        float t = at[1] - me[1] + card.getTop() + card.getTranslationY();
        float px = l + card.getPivotX(), py = t + card.getPivotY();
        out.set(px - (px - l) * sx, py - (py - t) * sy,
                px + (l + card.getWidth() - px) * sx, py + (t + card.getHeight() - py) * sy);
        out.inset(V.ringIn(pad) * sx, V.ringIn(pad) * sy);
        return true;
    }

    @Override protected void onDraw(Canvas c) {
        if (rect.isEmpty()) return; // also drawn while it fades out
        if (target != null) zoom = target.getScaleX();
        EdgeRing.draw(c, rect, (radius - V.ringIn(pad)) * zoom, stroke, pad > 0, V.FOCUS, paint);
    }

    private float zoom = 1f;
}
