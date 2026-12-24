package com.vesper.home;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

/**
 * The highlight's ring on Home and the All apps page (1.9.1; Kristof, 23 Dec, after beta 3 on the Shield: no space
 * between the ring and the icon). Around a picture it lies on the picture's own edge, with a hair-thin dark line just
 * inside that edge, so it also shows on a white one (YouTube). A button's ring is its own edge, without that line.
 */
final class EdgeRing extends Drawable {
    /** The dark line on the picture's edge. */
    static final int DARK = 0x990E0B10;
    static final float DARK_DP = 0.75f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final float corner;
    private final int pad;

    /** {@code cornerPx}: the corners of the view it fills; {@code pad}: how far inside it the picture is, 0 for none. */
    EdgeRing(float cornerPx, int pad) {
        corner = cornerPx;
        this.pad = pad;
        paint.setStyle(Paint.Style.STROKE);
    }

    @Override public void draw(Canvas c) {
        float in = V.ringIn(pad);
        box.set(getBounds());
        box.inset(in, in);
        draw(c, box, corner - in, V.ring(), pad > 0, V.FOCUS, paint);
    }

    /** {@code box}: the middle of the ring's line, {@code r} its corners there; the shelves' ring is drawn here too. */
    static void draw(Canvas c, RectF box, float r, float ring, boolean dark, int color, Paint p) {
        if (dark) {
            float line = V.dpf(DARK_DP), in = ring / 2f - V.dpf(V.RING_OVER_DP) + line / 2f;
            p.setStrokeWidth(line);
            p.setColor(DARK);
            c.drawRoundRect(box.left + in, box.top + in, box.right - in, box.bottom - in, r - in, r - in, p);
        }
        p.setStrokeWidth(ring);
        p.setColor(color);
        c.drawRoundRect(box, r, r, p);
    }

    @Override public void setAlpha(int a) {}
    @Override public void setColorFilter(ColorFilter f) {}
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
