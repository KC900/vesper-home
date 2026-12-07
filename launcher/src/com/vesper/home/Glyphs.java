package com.vesper.home;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.DynamicDrawableSpan;
import android.text.style.ImageSpan;
import android.view.View;

/** Small inline pictures for Settings values: a theme swatch, rating stars, a timer ring and so on. */
final class Glyphs {
    private Glyphs() {}

    /** The glyph, two spaces, then the text; the glyph is centred on the text line. */
    static CharSequence with(Drawable d, CharSequence text) {
        if (d == null) return text;
        SpannableStringBuilder sb = new SpannableStringBuilder("￼  ");
        sb.setSpan(new ImageSpan(d, DynamicDrawableSpan.ALIGN_CENTER), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.append(text);
        return sb;
    }

    static Drawable swatch(int a, int b, int size) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] {a, b});
        g.setShape(GradientDrawable.OVAL);
        g.setStroke(Math.max(1, size / 14), 0x40FFFFFF);
        g.setBounds(0, 0, size, size);
        return g;
    }

    /** Five stars, the first {@code filled} of them gold (halves allowed). */
    static Drawable stars(final float filled, final int size, final int on, final int off) {
        final int gap = Math.max(1, size / 5);
        Drawable d = new Base() {
            @Override public void draw(Canvas c) {
                for (int k = 0; k < 5; k++) {
                    float cx = k * (size + gap) + size / 2f, cy = size / 2f;
                    Path star = star(cx, cy, size / 2f);
                    p.setColor(off);
                    c.drawPath(star, p);
                    float f = Math.max(0f, Math.min(1f, filled - k));
                    if (f > 0) {
                        c.save();
                        c.clipRect(cx - size / 2f, 0, cx - size / 2f + size * f, size);
                        p.setColor(on);
                        c.drawPath(star, p);
                        c.restore();
                    }
                }
            }
        };
        d.setBounds(0, 0, 5 * size + 4 * gap, size);
        return d;
    }

    private static Path star(float cx, float cy, float r) {
        Path path = new Path();
        for (int k = 0; k < 10; k++) {
            double ang = -Math.PI / 2 + k * Math.PI / 5;
            float rad = k % 2 == 0 ? r : r * 0.45f;
            float x = cx + (float) Math.cos(ang) * rad, y = cy + (float) Math.sin(ang) * rad;
            if (k == 0) path.moveTo(x, y); else path.lineTo(x, y);
        }
        path.close();
        return path;
    }

    /** A thin ring with an accent arc for the share of a minute (spotlight timing). */
    static Drawable ring(final float fraction, final int size, final int track, final int on) {
        Drawable d = new Base() {
            @Override public void draw(Canvas c) {
                float sw = Math.max(1.5f, size / 8f);
                RectF r = new RectF(sw / 2, sw / 2, size - sw / 2, size - sw / 2);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(sw);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setColor(track);
                c.drawOval(r, p);
                p.setColor(on);
                c.drawArc(r, -90, Math.max(12f, 360f * Math.min(1f, fraction)), false, p);
                p.setStyle(Paint.Style.FILL);
            }
        };
        d.setBounds(0, 0, size, size);
        return d;
    }

    /** A tiny poster outline with a caption bar under the picture. */
    static Drawable poster(final int size, final int color) {
        final int w = Math.round(size * 0.74f);
        Drawable d = new Base() {
            @Override public void draw(Canvas c) {
                float sw = Math.max(1.2f, size / 11f);
                p.setColor(color);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(sw);
                c.drawRoundRect(new RectF(sw / 2, sw / 2, w - sw / 2, size - sw / 2), size * 0.16f, size * 0.16f, p);
                p.setStyle(Paint.Style.FILL);
                c.drawRect(w * 0.22f, size * 0.70f, w * 0.78f, size * 0.70f + sw * 1.2f, p);
            }
        };
        d.setBounds(0, 0, w, size);
        return d;
    }

    /** A four-point sparkle with a small companion, for For you. */
    static Drawable sparkle(final int size, final int color) {
        Drawable d = new Base() {
            @Override public void draw(Canvas c) {
                p.setColor(color);
                c.drawPath(spark(size * 0.42f, size * 0.58f, size * 0.42f), p);
                c.drawPath(spark(size * 0.84f, size * 0.18f, size * 0.16f), p);
            }
        };
        d.setBounds(0, 0, size, size);
        return d;
    }

    private static Path spark(float cx, float cy, float r) {
        Path s = new Path();
        s.moveTo(cx, cy - r);
        s.quadTo(cx, cy, cx + r, cy);
        s.quadTo(cx, cy, cx, cy + r);
        s.quadTo(cx, cy, cx - r, cy);
        s.quadTo(cx, cy, cx, cy - r);
        s.close();
        return s;
    }

    /** A bookmark ribbon outline, for the Watchlist. */
    static Drawable bookmark(final int size, final int color) {
        final int w = Math.round(size * 0.72f);
        Drawable d = new Base() {
            @Override public void draw(Canvas c) {
                float sw = Math.max(1.2f, size / 10f), h = sw / 2;
                Path b = new Path();
                b.moveTo(h, h);
                b.lineTo(w - h, h);
                b.lineTo(w - h, size - h);
                b.lineTo(w / 2f, size * 0.72f);
                b.lineTo(h, size - h);
                b.close();
                p.setColor(color);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(sw);
                p.setStrokeJoin(Paint.Join.ROUND);
                c.drawPath(b, p);
                p.setStyle(Paint.Style.FILL);
            }
        };
        d.setBounds(0, 0, w, size);
        return d;
    }

    static Drawable moon(final int size, final int color) {
        Drawable d = new Base() {
            @Override public void draw(Canvas c) {
                Path m = new Path();
                m.addCircle(size / 2f, size / 2f, size * 0.46f, Path.Direction.CW);
                Path cut = new Path();
                cut.addCircle(size * 0.80f, size * 0.30f, size * 0.42f, Path.Direction.CW);
                m.op(cut, Path.Op.DIFFERENCE);
                p.setColor(color);
                c.drawPath(m, p);
            }
        };
        d.setBounds(0, 0, size, size);
        return d;
    }

    /** The same weather picture as next to the clock on Home. */
    static Drawable weather(Context ctx, int code, boolean day, int size) {
        WeatherGlyph g = new WeatherGlyph(ctx);
        g.set(code, day);
        int spec = View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY);
        g.measure(spec, spec);
        g.layout(0, 0, size, size);
        Bitmap bm = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        g.draw(new Canvas(bm));
        BitmapDrawable d = new BitmapDrawable(ctx.getResources(), bm);
        d.setBounds(0, 0, size, size);
        return d;
    }

    static Drawable appIcon(Context ctx, String pkg, int size) {
        try {
            Drawable d = Apps.loadCustomIcon(ctx, pkg);
            if (d == null) d = ctx.getPackageManager().getApplicationIcon(pkg);
            d.setBounds(0, 0, size, size);
            return d;
        } catch (Throwable notInstalled) {
            return null;
        }
    }

    private abstract static class Base extends Drawable {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        @Override public void setAlpha(int alpha) { p.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { p.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
