package com.vesper.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Line icons drawn in code on a 24x24 grid, so the APK needs no icon assets. */
final class Icon extends View {
    static final int HDMI = 4, GEAR = 5, SLIDERS = 6, WALL = 7, SEARCH = 8, PLAY = 9, INFO = 10, NEXT = 12, APPS = 14,
            CHECK = 15, SUN = 17, MOON = 18, MIC = 26, CLOSE = 27, GRID9 = 28, USER = 29, STORAGE = 31, BACKUP = 32,
            VESPER_STAR = 33, NOTE = 38;

    private final int type;
    private int color = 0xFFFFFFFF;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF r = new RectF();
    private float shadowR, shadowDy;
    private int shadowColor;

    Icon(Context c, int type) {
        super(c);
        this.type = type;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        fill.setStyle(Paint.Style.FILL);
    }

    void setColor(int c) { color = c; invalidate(); }

    /** Soft drop shadow behind the glyph (pixels), so a white icon stays readable on bright art. */
    void setShadow(float radiusPx, float dyPx, int c) { shadowR = radiusPx; shadowDy = dyPx; shadowColor = c; invalidate(); }

    @Override protected void onDraw(Canvas c) {
        // Padding leaves room around the glyph (for its shadow) without changing the glyph's size.
        int pl = getPaddingLeft(), pt = getPaddingTop();
        int cw = getWidth() - pl - getPaddingRight(), ch = getHeight() - pt - getPaddingBottom();
        float sz = Math.min(cw, ch);
        float u = sz / 24f;
        c.save();
        c.translate(pl + (cw - sz) / 2f, pt + (ch - sz) / 2f);
        c.scale(u, u);
        p.setStrokeWidth(1.8f);
        p.setColor(color);
        fill.setColor(color);
        if (shadowColor != 0) {
            // The canvas is scaled to a 24-unit grid, so convert the pixel shadow into grid units.
            p.setShadowLayer(shadowR / u, 0, shadowDy / u, shadowColor);
            fill.setShadowLayer(shadowR / u, 0, shadowDy / u, shadowColor);
        } else {
            p.clearShadowLayer();
            fill.clearShadowLayer();
        }
        switch (type) {
            case CLOSE:
                c.drawLine(6, 6, 18, 18, p); c.drawLine(18, 6, 6, 18, p);
                break;
            case HDMI:
                path.reset();
                path.moveTo(3, 8); path.lineTo(21, 8); path.lineTo(21, 13); path.lineTo(18, 16);
                path.lineTo(6, 16); path.lineTo(3, 13); path.close();
                c.drawPath(path, p);
                c.drawLine(7, 11.5f, 17, 11.5f, p);
                break;
            case GEAR: {
                c.drawCircle(12, 12, 3.2f, p);
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI * 2 * i / 8;
                    float x1 = 12 + (float) Math.cos(a) * 6.4f, y1 = 12 + (float) Math.sin(a) * 6.4f;
                    float x2 = 12 + (float) Math.cos(a) * 9f, y2 = 12 + (float) Math.sin(a) * 9f;
                    c.drawLine(x1, y1, x2, y2, p);
                }
                c.drawCircle(12, 12, 6.4f, p);
                break;
            }
            case SLIDERS:
                c.drawLine(4, 7, 20, 7, p); c.drawLine(4, 12, 20, 12, p); c.drawLine(4, 17, 20, 17, p);
                fill.setColor(color);
                c.drawCircle(15, 7, 2.3f, fill); c.drawCircle(8, 12, 2.3f, fill); c.drawCircle(13, 17, 2.3f, fill);
                break;
            case WALL:
                r.set(3, 5, 21, 19);
                c.drawRoundRect(r, 2.5f, 2.5f, p);
                path.reset();
                path.moveTo(5, 17); path.lineTo(10, 11); path.lineTo(13.5f, 14.5f); path.lineTo(15.5f, 12.5f); path.lineTo(19, 17);
                c.drawPath(path, p);
                c.drawCircle(16, 9, 1.4f, fill);
                break;
            case SEARCH:
                c.drawCircle(10.5f, 10.5f, 6, p);
                c.drawLine(15, 15, 20, 20, p);
                break;
            case PLAY:
                path.reset();
                path.moveTo(7, 4.5f); path.lineTo(19.5f, 12); path.lineTo(7, 19.5f); path.close();
                c.drawPath(path, fill);
                break;
            case INFO:
                c.drawCircle(12, 12, 9, p);
                c.drawLine(12, 11, 12, 16.5f, p);
                c.drawCircle(12, 7.6f, 1.1f, fill);
                break;
            case NEXT:
                path.reset(); path.moveTo(9.5f, 6); path.lineTo(15.5f, 12); path.lineTo(9.5f, 18);
                c.drawPath(path, p);
                break;
            case APPS:
                for (int y = 0; y < 3; y++) for (int x = 0; x < 3; x++) c.drawCircle(6 + x * 6, 6 + y * 6, 1.7f, fill);
                break;
            case GRID9: // All apps: a 3x3 grid reads as "apps"; 2x2 looked like "::" (the 1.9.0 sweep dropped it by mistake)
                for (int gy = 0; gy < 3; gy++) for (int gx = 0; gx < 3; gx++) c.drawCircle(5 + gx * 7, 5 + gy * 7, 1.9f, fill);
                break;
            case CHECK:
                path.reset(); path.moveTo(5, 12.5f); path.lineTo(10, 17.5f); path.lineTo(19, 7);
                c.drawPath(path, p);
                break;
            case SUN:
                c.drawCircle(12, 12, 4, p);
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI * 2 * i / 8;
                    c.drawLine(12 + (float) Math.cos(a) * 7, 12 + (float) Math.sin(a) * 7, 12 + (float) Math.cos(a) * 9.5f, 12 + (float) Math.sin(a) * 9.5f, p);
                }
                break;
            case MOON:
                path.reset();
                path.moveTo(20.5f, 13.5f);
                path.cubicTo(19.5f, 18f, 15f, 21f, 10.5f, 20.5f);
                path.cubicTo(5f, 19.8f, 2f, 14f, 3.8f, 9f);
                path.cubicTo(5f, 5.6f, 8f, 3.4f, 11.2f, 3f);
                path.cubicTo(8.5f, 6.5f, 9.5f, 12f, 13.5f, 14.5f);
                path.cubicTo(15.8f, 15.8f, 18.5f, 15.6f, 20.5f, 13.5f);
                c.drawPath(path, p);
                break;
            case MIC:
                r.set(9, 3.5f, 15, 13.5f);
                c.drawRoundRect(r, 3, 3, p);
                r.set(6, 7.5f, 18, 17);
                c.drawArc(r, 0, 180, false, p);
                c.drawLine(12, 17, 12, 20.5f, p);
                c.drawLine(9, 20.5f, 15, 20.5f, p);
                break;
            case USER:
                c.drawCircle(12, 8.2f, 3.6f, p);
                r.set(5, 14.5f, 19, 24.5f);
                c.drawArc(r, 180, 180, false, p);
                break;
            case STORAGE: // a drive: sloped top, a flat base with two status lights
                path.reset();
                path.moveTo(3.8f, 12.6f); path.lineTo(6.4f, 6.3f); path.quadTo(6.9f, 5, 8.2f, 5);
                path.lineTo(15.8f, 5); path.quadTo(17.1f, 5, 17.6f, 6.3f); path.lineTo(20.2f, 12.6f);
                c.drawPath(path, p);
                r.set(3.5f, 12, 20.5f, 19.5f);
                c.drawRoundRect(r, 2.2f, 2.2f, p);
                c.drawCircle(7.3f, 15.75f, 1.05f, fill);
                c.drawCircle(10.6f, 15.75f, 1.05f, fill);
                break;
            case BACKUP: // an archive box with an arrow coming back out of it
                r.set(3, 4, 21, 8.5f);
                c.drawRoundRect(r, 1.6f, 1.6f, p);
                path.reset();
                path.moveTo(5, 8.5f); path.lineTo(5, 18); path.quadTo(5, 20, 7, 20);
                path.lineTo(17, 20); path.quadTo(19, 20, 19, 18); path.lineTo(19, 8.5f);
                c.drawPath(path, p);
                c.drawLine(12, 17.2f, 12, 11.6f, p);
                path.reset();
                path.moveTo(9.5f, 14); path.lineTo(12, 11.5f); path.lineTo(14.5f, 14);
                c.drawPath(path, p);
                break;
            case NOTE: // a music note: a round head, its stem, a flag (1.9.0, the song at the top)
                c.drawCircle(8.6f, 17.2f, 2.9f, fill);
                c.drawLine(11.3f, 17.2f, 11.3f, 4.5f, p);
                path.reset();
                path.moveTo(11.3f, 4.5f);
                path.cubicTo(13.6f, 6.4f, 17.6f, 6.6f, 17.2f, 11.4f);
                c.drawPath(path, p);
                break;
            case VESPER_STAR: // the brand mark, filled (same curve as branding/vesper-mark.svg)
                path.reset();
                path.moveTo(12, 3);
                path.quadTo(13.26f, 10.74f, 18.84f, 12);
                path.quadTo(13.26f, 13.26f, 12, 21);
                path.quadTo(10.74f, 13.26f, 5.16f, 12);
                path.quadTo(10.74f, 10.74f, 12, 3);
                path.close();
                c.drawPath(path, fill);
                break;
        }
        c.restore();
    }
}
