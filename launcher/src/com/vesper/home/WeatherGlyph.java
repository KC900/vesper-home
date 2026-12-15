package com.vesper.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Colour weather symbols in the style of Apple's (sun, moon, clouds, rain, snow, fog, thunder), drawn in code on a 24x24 grid. */
final class WeatherGlyph extends View {
    private static final int SUN = 0xFFFFC933, SUN_RAY = 0xFFFFB81F, MOON = 0xFFF4EDCF, CLOUD = 0xFFF3F5F9, CLOUD_DARK = 0xFFB8C0CC,
            RAIN = 0xFF5CB8FF, SNOW = 0xFFFFFFFF, BOLT = 0xFFFFD43B, FOG = 0xFFD5DAE2;

    private int code;
    private boolean day = true;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path(), cut = new Path();
    private final RectF r = new RectF();

    WeatherGlyph(Context c) {
        super(c);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
    }

    /** WMO weather code (as Open-Meteo reports it) and whether it's daytime. */
    void set(int wmo, boolean isDay) { code = wmo; day = isDay; invalidate(); }

    static int displayTemp(int tempC, boolean fahrenheit) {
        return fahrenheit ? (int) Math.round(tempC * 9.0 / 5.0 + 32.0) : tempC;
    }

    static String formatTemp(int tempC, boolean fahrenheit) {
        return fahrenheit ? (displayTemp(tempC, true) + "\u00b0F") : (tempC + "\u00b0");
    }

    static String describe(int c) {
        if (c == 0) return Tr.s(R.string.wx_clear);
        if (c == 1) return Tr.s(R.string.wx_mostly_clear);
        if (c == 2) return Tr.s(R.string.wx_partly_cloudy);
        if (c == 3) return Tr.s(R.string.wx_cloudy);
        if (c == 45 || c == 48) return Tr.s(R.string.wx_fog);
        if (c >= 51 && c <= 55) return Tr.s(R.string.wx_drizzle);
        if (c == 56 || c == 57) return Tr.s(R.string.wx_freezing_drizzle);
        if (c >= 61 && c <= 65) return Tr.s(R.string.wx_rain);
        if (c == 66 || c == 67) return Tr.s(R.string.wx_freezing_rain);
        if (c >= 71 && c <= 77) return Tr.s(R.string.wx_snow);
        if (c >= 80 && c <= 82) return Tr.s(R.string.wx_showers);
        if (c == 85 || c == 86) return Tr.s(R.string.wx_snow_showers);
        if (c >= 95) return Tr.s(R.string.wx_thunderstorm);
        return "";
    }

    @Override protected void onDraw(Canvas c) {
        float sz = Math.min(getWidth(), getHeight());
        c.save();
        c.translate((getWidth() - sz) / 2f, (getHeight() - sz) / 2f);
        c.scale(sz / 24f, sz / 24f);
        boolean rain = (code >= 51 && code <= 67) || (code >= 80 && code <= 82);
        boolean snow = (code >= 71 && code <= 77) || code == 85 || code == 86;
        boolean storm = code >= 95;
        if (code <= 1) {
            if (day) sun(c, 12, 12, 1f); else moon(c, 12, 12, 1f);
        } else if (code == 2) {
            if (day) sun(c, 15.5f, 8.5f, 0.62f); else moon(c, 15.8f, 8.2f, 0.62f);
            cloud(c, 0, 1.5f, CLOUD);
        } else if (code == 45 || code == 48) {
            cloud(c, 0, -2.5f, CLOUD);
            line.setColor(FOG);
            line.setStrokeWidth(1.7f);
            c.drawLine(4, 18.5f, 20, 18.5f, line);
            c.drawLine(6.5f, 21.5f, 17.5f, 21.5f, line);
        } else if (rain || snow || storm) {
            cloud(c, 0, -3f, storm ? CLOUD_DARK : CLOUD);
            if (storm) {
                fill.setColor(BOLT);
                path.reset();
                path.moveTo(12.8f, 15.2f); path.lineTo(9.6f, 19.6f); path.lineTo(11.9f, 19.6f);
                path.lineTo(10.6f, 23.4f); path.lineTo(14.6f, 18.2f); path.lineTo(12.2f, 18.2f); path.close();
                c.drawPath(path, fill);
            } else if (rain) {
                line.setColor(RAIN);
                line.setStrokeWidth(1.8f);
                for (float x : new float[] {8.2f, 12.2f, 16.2f}) c.drawLine(x, 17.4f, x - 1.2f, 20.6f, line);
            } else {
                fill.setColor(SNOW);
                for (float x : new float[] {8f, 12f, 16f}) c.drawCircle(x, 19.2f, 1.25f, fill);
                c.drawCircle(10f, 22.2f, 1.1f, fill);
                c.drawCircle(14f, 22.2f, 1.1f, fill);
            }
        } else {
            cloud(c, 0, 0, CLOUD);
        }
        c.restore();
    }

    private void sun(Canvas c, float cx, float cy, float s) {
        fill.setColor(SUN);
        c.drawCircle(cx, cy, 4.3f * s, fill);
        line.setColor(SUN_RAY);
        line.setStrokeWidth(1.7f * s);
        for (int i = 0; i < 8; i++) {
            double a = Math.PI / 4 * i;
            float dx = (float) Math.cos(a), dy = (float) Math.sin(a);
            c.drawLine(cx + dx * 6.4f * s, cy + dy * 6.4f * s, cx + dx * 8.4f * s, cy + dy * 8.4f * s, line);
        }
    }

    private void moon(Canvas c, float cx, float cy, float s) {
        path.reset();
        path.addCircle(cx, cy, 7f * s, Path.Direction.CW);
        cut.reset();
        cut.addCircle(cx + 3.6f * s, cy - 2.8f * s, 5.8f * s, Path.Direction.CW);
        path.op(cut, Path.Op.DIFFERENCE);
        fill.setColor(MOON);
        c.drawPath(path, fill);
    }

    private void cloud(Canvas c, float dx, float dy, int color) {
        path.reset();
        r.set(3f + dx, 12.2f + dy, 21f + dx, 19f + dy);
        path.addRoundRect(r, 3.4f, 3.4f, Path.Direction.CW);
        cut.reset();
        cut.addCircle(8.6f + dx, 12.6f + dy, 4.1f, Path.Direction.CW);
        path.op(cut, Path.Op.UNION);
        cut.reset();
        cut.addCircle(14.2f + dx, 10.8f + dy, 5.4f, Path.Direction.CW);
        path.op(cut, Path.Op.UNION);
        fill.setColor(color);
        c.drawPath(path, fill);
    }
}
