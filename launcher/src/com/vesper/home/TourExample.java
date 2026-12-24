package com.vesper.home;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * The small example beside a step of the walkthrough ({@link Tour}): two states drawn here, one after the other, with
 * a label. Plain coloured shapes, an invented film and an invented list: no artwork, nothing of the TV's own, nothing
 * to press. Sizes are those of the approved drawing (walkthrough-proposal-1.9.1.html), 800 by 450 there.
 */
final class TourExample extends FrameLayout {
    /** Its size, in dp. */
    static final int W = 400, H = 225;
    private static final int FADE_MS = 600, DIM_MS = 900;
    /** How dark the small Home gets, as in the drawing. */
    private static final int DIM = 0x75000000;

    private static final int[] COLOURS = {0xFF7A3B46, 0xFF35506F, 0xFF7D6A35, 0xFF2E6A5E, 0xFF574078, 0xFF8A5133,
            0xFF3C6D8A, 0xFF6B3553, 0xFF4F6B3A, 0xFF8A743C, 0xFF344A86, 0xFF7A4A3A};

    private final int step;
    private final boolean still;
    private final View first, second;
    private final TextView tag;
    private final String[] labels;
    private boolean on;
    private final Runnable flip = new Runnable() {
        @Override public void run() {
            show(!on, !still);
            postDelayed(this, Tour.FLIP_MS);
        }
    };

    /** {@code still}: Reduced motion, the two states change at once instead of fading. */
    TourExample(Context c, int step, boolean still) {
        super(c);
        this.step = step;
        this.still = still;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS); // the step's line says it
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        setBackground(V.shape(0xFF0A0D18, 13, 0));
        V.round(this, 13);
        FrameLayout a = new FrameLayout(c), b = new FrameLayout(c);
        switch (step) {
            case Tour.SEE_ALL:
                row(a);
                page(b);
                break;
            case Tour.TOP_LEFT:
                pill(a, false);
                pill(b, true);
                break;
            case Tour.HOLD_OK:
                apps(a);
                menu(b);
                break;
            default: // Night dim: one small Home, and the dark over it
                home(a);
                b.setBackgroundColor(DIM);
        }
        labels = labels(step);
        first = a;
        second = b;
        addView(a, new LayoutParams(U.MATCH, U.MATCH));
        addView(b, new LayoutParams(U.MATCH, U.MATCH));
        tag = V.text(c, "", 11, 600, V.TEXT);
        tag.setSingleLine(true);
        tag.setPadding(V.dp(9), V.dp(4), V.dp(9), V.dp(4));
        tag.setBackground(solid(0xCC0A0C12, 11, 0x4DFFFFFF));
        LayoutParams tp = new LayoutParams(U.WRAP, U.WRAP, Gravity.TOP | Gravity.END);
        tp.topMargin = V.dp(9);
        tp.rightMargin = V.dp(9);
        addView(tag, tp);
        // the rim, over everything
        View rim = new View(c);
        rim.setBackground(solid(0, 13, 0x3DFFFFFF));
        addView(rim, new LayoutParams(U.MATCH, U.MATCH));
        show(false, false);
    }

    /** What the label says in each state. */
    static String[] labels(int step) {
        String off = Tr.s(R.string.off), on = Tr.s(R.string.on);
        switch (step) {
            case Tour.SEE_ALL: return new String[] {Tr.s(R.string.wn_on_home), Tr.s(R.string.hm_see_all)};
            case Tour.TOP_LEFT: {
                String date = Tr.s(R.string.set_layout_clock_date);
                return new String[] {SettingsActivity.dot(date, off), SettingsActivity.dot(date, on)};
            }
            case Tour.HOLD_OK: return new String[] {"OK", Tr.s(R.string.wn_hold_ok)};
            default: {
                String dim = Tr.s(R.string.hm_quick_night_dim);
                return new String[] {SettingsActivity.dot(dim, off), SettingsActivity.dot(dim, on)};
            }
        }
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        removeCallbacks(flip);
        postDelayed(flip, Tour.FLIP_MS);
    }

    @Override protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
    }

    /** No more changes: the step went, or something took over. */
    void stop() {
        removeCallbacks(flip);
        first.animate().cancel();
        second.animate().cancel();
    }

    private void show(boolean second, boolean fade) {
        on = second;
        tag.setText(labels[second ? 1 : 0]);
        boolean dims = step == Tour.NIGHT_DIM; // its first state stays under the dark
        to(first, second && !dims ? 0f : 1f, fade, FADE_MS);
        to(this.second, second ? 1f : 0f, fade, dims ? DIM_MS : FADE_MS);
    }

    private static void to(View v, float alpha, boolean fade, int ms) {
        v.animate().cancel();
        if (!fade) v.setAlpha(alpha);
        else if (v.getAlpha() != alpha) v.animate().alpha(alpha).setDuration(ms).withLayer().start();
    }

    // ------------------------------------------------------------------ See all

    private void row(FrameLayout in) {
        label(in, Tr.s(R.string.hm_watchlist), 54);
        for (int i = 0; i < 4; i++) poster(in, i, 20 + i * 74, 83, 63, 95);
        TextView all = V.text(getContext(), Tr.s(R.string.hm_see_all), 11, 700, V.TEXT);
        all.setGravity(Gravity.CENTER);
        all.setPadding(V.dp(3), 0, V.dp(3), 0);
        all.setBackground(solid(0x14FFFFFF, 6, 0x4DFFFFFF));
        put(in, all, 316, 83, 63, 95);
        ring(in, 316, 83, 63, 95, 6);
    }

    private void page(FrameLayout in) {
        label(in, Tr.s(R.string.wn_sample_list), 15);
        for (int r = 0; r < 2; r++) {
            for (int i = 0; i < SeeAll.ACROSS; i++) poster(in, r * SeeAll.ACROSS + i, 20 + i * 61, 49 + r * 88, 52, 78);
        }
        ring(in, 20, 49, 52, 78, 6);
    }

    private void label(FrameLayout in, String s, float top) {
        TextView t = V.text(getContext(), s, 12, 700, V.TEXT);
        t.setSingleLine(true);
        put(in, t, 20, top, -1, -1);
    }

    private void poster(FrameLayout in, int n, float x, float y, float w, float h) {
        View v = new View(getContext());
        int c = COLOURS[n % COLOURS.length];
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {c, U.mix(c, 0xFF12141D, 0.77f)});
        g.setCornerRadius(V.dpf(6));
        v.setBackground(g);
        put(in, v, x, y, w, h);
    }

    // ------------------------------------------------------------------ the top left

    /** The clock and the weather, with the highlight; {@code date}: the date in front, as {@link HomeActivity} writes it. */
    private void pill(FrameLayout in, boolean date) {
        LinearLayout p = clock(date, 22);
        p.setPadding(V.dp(21), 0, V.dp(21), 0);
        GradientDrawable bg = solid(0xB314161E, 24.5f, 0);
        bg.setStroke(V.dp(2), V.FOCUS);
        p.setBackground(bg);
        LayoutParams lp = new LayoutParams(U.WRAP, V.dp(49));
        lp.leftMargin = V.dp(22);
        lp.topMargin = V.dp(85);
        in.addView(p, lp);
        // a language with a long date: the whole pill a little smaller, never past the example's edge
        p.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), MeasureSpec.makeMeasureSpec(V.dp(49), MeasureSpec.EXACTLY));
        float room = V.dp(W - 44), wide = p.getMeasuredWidth();
        if (wide > room) {
            lp.width = Math.round(wide);
            p.setPivotX(0f);
            p.setPivotY(V.dp(49) / 2f);
            p.setScaleX(room / wide);
            p.setScaleY(room / wide);
        }
    }

    private LinearLayout clock(boolean date, float size) {
        Context c = getContext();
        LinearLayout p = U.row(c);
        p.setGravity(Gravity.CENTER_VERTICAL);
        Calendar when = Calendar.getInstance();
        when.set(2026, Calendar.DECEMBER, 22, 21, 14, 0);
        Date at = when.getTime();
        if (date) {
            TextView d = V.text(c, DateFormat.format(Tr.datePattern(Locale.getDefault(), "EEE d MMM", "EEEdMMM"), at).toString(),
                    size, 500, U.alpha(V.TEXT, 0.75f));
            d.setSingleLine(true);
            p.addView(d, gap(U.WRAP, U.WRAP, 0, size * 0.55f));
        }
        TextView t = V.text(c, U.prefs(c).getBoolean(U.P_CLOCK_24H, true) ? DateFormat.format("HH:mm", at).toString()
                : DateFormat.getTimeFormat(c).format(at), size, 600, V.TEXT);
        t.setSingleLine(true);
        p.addView(t);
        View line = new View(c);
        line.setBackgroundColor(0x4DFFFFFF);
        p.addView(line, gap(V.dp(1), V.dp(size * 0.95f), size * 0.6f, size * 0.6f));
        WeatherGlyph cloud = new WeatherGlyph(c);
        cloud.set(3, false);
        p.addView(cloud, gap(V.dp(size * 1.2f), V.dp(size * 1.2f), 0, size * 0.35f));
        TextView w = V.text(c, "3\u00b0", size, 600, V.TEXT);
        w.setSingleLine(true);
        p.addView(w);
        return p;
    }

    // ------------------------------------------------------------------ holding OK

    private void apps(FrameLayout in) {
        for (int i = 0; i < COLOURS.length; i++) {
            View v = new View(getContext());
            v.setBackground(solid(COLOURS[i], 10, 0));
            put(in, v, 70 + (i % 6) * 44.8f, 39 + (i / 6) * 44, 35.8f, 35);
        }
        allApps(in);
    }

    private void menu(FrameLayout in) {
        Context c = getContext();
        LinearLayout m = U.col(c);
        m.setPadding(V.dp(12), V.dp(12), V.dp(12), V.dp(12));
        m.setBackground(solid(0xF510131E, 15, 0x59FFFFFF));
        TextView t = V.text(c, Tr.s(R.string.hm_all_apps), 12.5f, 700, V.TEXT);
        t.setSingleLine(true);
        m.addView(t, gap(U.WRAP, U.WRAP, 3, 0));
        TextView r = V.text(c, SettingsActivity.dot(Tr.s(R.string.hm_last_opened), Tr.s(R.string.wn_sample_app)), 11.5f, 600, V.TEXT);
        r.setSingleLine(true);
        r.setEllipsize(TextUtils.TruncateAt.END);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(V.dp(11), 0, V.dp(11), 0);
        GradientDrawable bg = solid(0x1FFFFFFF, 10, 0);
        bg.setStroke(V.ringPx(), V.FOCUS);
        r.setBackground(bg);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(U.MATCH, V.dp(32));
        rp.topMargin = V.dp(8);
        m.addView(r, rp);
        put(in, m, 85, 40, 230, -1); // clear of the label, also a long one (Polish)
        allApps(in);
    }

    /** All apps as on the dock: the star among the dots, with the highlight. */
    private void allApps(FrameLayout in) {
        FrameLayout tile = new FrameLayout(getContext());
        GradientDrawable bg = solid(0xE62C303C, 18, 0);
        bg.setStroke(V.dp(2), V.FOCUS);
        tile.setBackground(bg);
        tile.addView(star(), new LayoutParams(V.dp(46), V.dp(46), Gravity.CENTER));
        put(in, tile, 167, 139, 66, 66);
    }

    private Icon star() {
        Icon star = new Icon(getContext(), Icon.STAR_GRID);
        star.setColor(V.TEXT);
        star.setAccentColor(V.cinemaAccent());
        return star;
    }

    // ------------------------------------------------------------------ Night dim

    /** A small Home of its own: a sunset, an invented film, a dock. */
    private void home(FrameLayout in) {
        Context c = getContext();
        GradientDrawable sky = new GradientDrawable();
        sky.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        sky.setColors(new int[] {0xFFE8A45F, 0xFFA3513D, 0xFF4A2B45, 0xFF1E2036, 0xFF121A30, 0xFF080B16});
        sky.setGradientCenter(0.72f, 0.30f);
        sky.setGradientRadius(V.dpf(300));
        in.setBackground(new LayerDrawable(new Drawable[] {sky,
                new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[] {0xFF060912, 0x66060912, 0x00060912}),
                new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[] {0xCC060912, 0x33060912, 0x00060912})}));
        LinearLayout p = clock(false, 6);
        p.setPadding(V.dp(6), 0, V.dp(6), 0);
        p.setBackground(solid(0x7314161E, 6, 0x40FFFFFF));
        put(in, p, 27, 14, -1, 12);
        TextView k = V.caps(c, Tr.s(R.string.st_spot_trending), 4.2f, U.mix(V.accent(), 0xFFFFFFFF, 0.2f));
        k.setMaxLines(1);
        put(in, k, 27, 113, -1, -1);
        TextView t = V.text(c, "Tidewatch", 19, 800, V.TEXT);
        t.setLetterSpacing(-0.02f);
        t.setSingleLine(true);
        put(in, t, 26.5f, 119, -1, -1);
        TextView m = V.text(c, SettingsActivity.dot("2023", Tr.s(R.string.st_runtime_hm, 1, 52)), 5.5f, 500, U.alpha(V.TEXT, 0.85f));
        m.setSingleLine(true);
        put(in, m, 27, 146, -1, -1);
        LinearLayout dock = U.row(c);
        dock.setGravity(Gravity.CENTER_VERTICAL);
        dock.setPadding(V.dp(5), 0, V.dp(2), 0);
        dock.setBackground(solid(0x8C14161E, 9, 0x33FFFFFF));
        for (int i : new int[] {1, 3, 4, 5}) {
            View v = new View(c);
            v.setBackground(solid(COLOURS[i], 4.5f, 0x2EFFFFFF));
            dock.addView(v, gap(V.dp(16), V.dp(16), 0, 4));
        }
        FrameLayout all = new FrameLayout(c);
        all.setBackground(solid(0xE62C303C, 4.5f, 0x2EFFFFFF));
        all.addView(star(), new LayoutParams(V.dp(12), V.dp(12), Gravity.CENTER));
        dock.addView(all, gap(V.dp(16), V.dp(16), 0, 3));
        LayoutParams dp = new LayoutParams(U.WRAP, V.dp(24), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        dp.topMargin = V.dp(180);
        in.addView(dock, dp);
    }

    // ------------------------------------------------------------------ pieces

    /** A plain shape, the same in every finish: the example is a drawing, not a panel. */
    private static GradientDrawable solid(int fill, float radius, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(V.dpf(radius));
        if (stroke != 0) g.setStroke(Math.max(1, V.dp(0.75f)), stroke);
        return g;
    }

    /** The highlight around a card, a little outside it. */
    private void ring(FrameLayout in, float x, float y, float w, float h, float radius) {
        View v = new View(getContext());
        GradientDrawable g = solid(0, radius + 3.5f, 0);
        g.setStroke(Math.max(1, V.dp(1.75f)), V.FOCUS);
        v.setBackground(g);
        put(in, v, x - 3.5f, y - 3.5f, w + 7, h + 7);
    }

    /** {@code v} at a place in the example, in dp; a size of -1 is as large as it needs. */
    private static void put(FrameLayout in, View v, float x, float y, float w, float h) {
        LayoutParams lp = new LayoutParams(w < 0 ? U.WRAP : V.dp(w), h < 0 ? U.WRAP : V.dp(h), Gravity.TOP | Gravity.LEFT);
        lp.leftMargin = V.dp(x);
        lp.topMargin = V.dp(y);
        in.addView(v, lp);
    }

    /** Sizes in pixels, the room before and after it in dp. */
    private static LinearLayout.LayoutParams gap(int w, int h, float before, float after) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, h);
        lp.leftMargin = V.dp(before);
        lp.rightMargin = V.dp(after);
        return lp;
    }
}
