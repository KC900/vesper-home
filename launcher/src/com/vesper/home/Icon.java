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
            VESPER_STAR = 33, NOTE = 38, STAR_GRID = 39, LIVE_SET = 40, PHONE = 41;

    private final int type;
    private int color = 0xFFFFFFFF;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF r = new RectF();
    private float shadowR, shadowDy;
    private int shadowColor;
    /** STAR_GRID and LIVE_SET: the star's colour (the artwork's), how lit it is (0 to 1), and where the way back starts. */
    private int accent = 0xFFFFFFFF;
    private float lit, fromLit = 1f, fromScale = Light.STAR_REST, fromTurn = Light.STAR_TURN, fromOut = Light.DOTS_OUT, fromOn = 1f;
    /** LIVE_SET: its screen while it's on. */
    private int screen = 0xFF121018;
    private boolean rising = true;
    /** STAR_GRID: when the welcome's star lands here (uptime ms), 0: it isn't on its way; and how far it has settled. */
    private long landsAt;
    private float landed = 1f;

    Icon(Context c, int type) {
        super(c);
        this.type = type;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        fill.setStyle(Paint.Style.FILL);
    }

    void setColor(int c) { color = c; invalidate(); }

    int type() { return type; }

    /** STAR_GRID, LIVE_SET: the star's colour; the rest keeps {@link #setColor}'s. */
    void setAccentColor(int c) { accent = c; screen = Light.screen(c); invalidate(); }

    /** STAR_GRID, LIVE_SET: how lit the tile is, 0 (at rest) to 1 (with the highlight); see {@link Light}. */
    float lit() { return lit; }

    void setLit(float v) { lit = Math.max(0f, Math.min(1f, v)); invalidate(); }

    /**
     * STAR_GRID: the welcome's star is in the air and lands here at {@code at} (uptime ms; 0: it isn't after all). The
     * tile waits empty until then, and shows its star again by the clock alone ({@link IntroSky#landed}): nothing
     * that goes wrong with the welcome can leave All apps blank.
     */
    void landAt(long at) { landsAt = at; landed = 1f; invalidate(); }

    /** The highlight came: from here on {@link #setLit} goes the way in (grow, turn, the dots out). */
    void rise() { rising = true; }

    /** The highlight left: from here on each part goes back in a straight line from where it is now. */
    void fall() {
        fromScale = starScale();
        fromTurn = starTurn();
        fromOut = dotsOut();
        fromOn = on();
        fromLit = lit;
        rising = false;
    }

    private float starScale() { return (rising ? Light.starScale(lit) : Light.back(fromScale, 1f, lit, fromLit)) * (1f + 0.42f * settle()); }

    private float starTurn() { return (rising ? type == LIVE_SET ? Light.screenTurn(lit) : Light.starTurn(lit) : Light.back(fromTurn, 0f, lit, fromLit)) + (settle() > 0f ? 180f * IntroSky.outCubic(landed) : 0f); }

    private float dotsOut() { return (rising ? Light.dotsOut(lit) : Light.back(fromOut, 0f, lit, fromLit)) + 1.2f * settle(); }

    /** LIVE_SET: how far the set is switched on, 0 to 1. */
    private float on() { return rising ? Light.ease(lit) : Light.back(fromOn, 0f, lit, fromLit); }

    /** Soft drop shadow behind the glyph (pixels), so a white icon stays readable on bright art. */
    void setShadow(float radiusPx, float dyPx, int c) { shadowR = radiusPx; shadowDy = dyPx; shadowColor = c; invalidate(); }

    /** The welcome's star has just landed: a small settle, unless the highlight is on the tile (that has its own movement). */
    private float settle() { return lit > 0f ? 0f : IntroSky.settle(landed); }

    /** False while the welcome's star is on its way to this tile. Asks for the next drawing itself. */
    private boolean starHere() {
        if (landsAt == 0) return true;
        long left = landsAt - android.os.SystemClock.uptimeMillis();
        landed = IntroSky.landed(left);
        if (landed < 0f) postInvalidateDelayed(left - IntroSky.UNDER_MS);
        else if (landed < 1f) postInvalidateOnAnimation();
        else landsAt = 0;
        return landed >= 0f;
    }

    @Override protected void onDraw(Canvas c) {
        if (!starHere()) return; // All apps, waiting for the welcome's star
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
            case PHONE:
                r.set(7, 2.8f, 17, 21.2f);
                c.drawRoundRect(r, 2.6f, 2.6f, p);
                c.drawLine(11, 18, 13, 18, p);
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
                star(path);
                c.drawPath(path, fill);
                break;
            case STAR_GRID: { // All apps since 1.9.1: eight dots around Vesper's star, in the artwork's colour (Kristof, 22 Dec)
                float out = dotsOut();
                for (int gy = 0; gy < 3; gy++) for (int gx = 0; gx < 3; gx++) {
                    if (gx == 1 && gy == 1) continue; // the star's place
                    c.drawCircle(4.4f + gx * 7.6f + (gx - 1) * out, 4.4f + gy * 7.6f + (gy - 1) * out, 1.4f, fill);
                }
                float s = 0.5f * starScale(); // half the brand mark's size at rest
                c.save();
                c.translate(12, 12);
                c.rotate(starTurn());
                c.scale(s, s);
                c.translate(-12, -12);
                star(path);
                fill.setColor(accent);
                // lit, a faint light of its own colour close around it (about 2 dp; Android 9 and later draw it)
                if (lit > 0f) fill.setShadowLayer(V.dpf(2) / (u * s) * lit, 0, 0, U.alpha(accent, 0.6f * lit));
                c.drawPath(path, fill);
                c.restore();
                break;
            }
            case LIVE_SET: { // Live TV since 1.9.1: a small TV with Vesper's star, which switches on (Kristof, 22 Dec)
                float on = on(), wide = Light.AERIALS * on;
                p.setStrokeWidth(1.9f);
                c.drawLine(12, 7.2f, 8 - wide, 2.4f + wide / 4, p);
                c.drawLine(12, 7.2f, 16 + wide, 2.4f + wide / 4, p);
                c.save();
                if (on > 0f) { // the screen opens from a line in the middle, and the star shows as far as it's open
                    float half = 6.1f * on, round = Math.min(3.4f, half);
                    r.set(3, 14.15f - half, 21, 14.15f + half);
                    fill.setColor(screen);
                    c.drawRoundRect(r, round, round, fill);
                    c.clipRect(r);
                }
                float s = on > 0f ? 0.62f : 0.56f;
                c.translate(12, 14.15f);
                c.rotate(starTurn()); // half a turn, as All apps' (Kristof, 23 Dec)
                c.scale(s, s);
                c.translate(-12, -12);
                star(path);
                fill.setColor(on > 0f ? 0xFFFFFFFF : accent);
                c.drawPath(path, fill);
                c.restore();
                r.set(2.2f, 7.2f, 21.8f, 21.1f);
                c.drawRoundRect(r, 4.2f, 4.2f, p);
                break;
            }
        }
        c.restore();
    }

    /** Vesper's star on the 24 grid, around 12, 12. */
    private static void star(Path path) {
        path.reset();
        path.moveTo(12, 3);
        path.quadTo(13.26f, 10.74f, 18.84f, 12);
        path.quadTo(13.26f, 13.26f, 12, 21);
        path.quadTo(10.74f, 13.26f, 5.16f, 12);
        path.quadTo(10.74f, 10.74f, 12, 3);
        path.close();
    }
}
