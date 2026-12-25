package com.vesper.home;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The small example beside a step of the walkthrough ({@link Tour}): two states drawn here, one after the other, with
 * a label. Plain coloured shapes and an invented film: no artwork, no real app, nothing of the TV's own, nothing to
 * press. The code to scan is only a pattern: a phone reads nothing in it.
 */
final class TourExample extends FrameLayout {
    /** Its size, in dp. */
    static final int W = 400, H = 225;
    private static final int FADE_MS = 600;
    /** The invented film, and what's typed to find it. */
    private static final String FILM = "Tidewatch", TYPED = "Tide";

    private static final int[] COLOURS = {0xFF7A3B46, 0xFF35506F, 0xFF7D6A35, 0xFF2E6A5E, 0xFF574078, 0xFF8A5133,
            0xFF3C6D8A, 0xFF6B3553, 0xFF4F6B3A, 0xFF8A743C, 0xFF344A86, 0xFF7A4A3A};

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
        this.still = still;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS); // the step's line says it
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        setBackground(V.shape(0xFF0A0D18, 13, 0));
        V.round(this, 13);
        FrameLayout a = new FrameLayout(c), b = new FrameLayout(c);
        switch (step) {
            case Tour.DOCK_SHAPE:
                dock(a, Dock.SQUARE);
                dock(b, Dock.PILL);
                break;
            case Tour.LISTS:
                shelf(a, true);
                shelf(b, false);
                break;
            case Tour.COLLECTIONS:
                folders(a);
                folder(b);
                break;
            case Tour.SEE_ALL:
                longRow(a);
                wholeList(b);
                break;
            case Tour.PHONE:
                search(a);
                typing(b);
                break;
            default: // films straight to their streams
                details(a);
                streams(b);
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
        switch (step) {
            case Tour.DOCK_SHAPE: return new String[] {Tr.s(R.string.dock_square), Tr.s(R.string.dock_pill)};
            case Tour.LISTS: return new String[] {Tr.s(R.string.off), Tr.s(R.string.on)};
            case Tour.COLLECTIONS: return new String[] {"\u2193", "OK"};
            case Tour.SEE_ALL: return new String[] {"\u2192", "OK"};
            case Tour.PHONE: return new String[] {Tr.s(R.string.search), Tr.s(R.string.wn_on_phone)};
            default: return new String[] {"OK", Tr.s(R.string.wn_in_player)};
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
        to(first, second ? 0f : 1f, fade);
        to(this.second, second ? 1f : 0f, fade);
    }

    private static void to(View v, float alpha, boolean fade) {
        v.animate().cancel();
        if (!fade) v.setAlpha(alpha);
        else if (v.getAlpha() != alpha) v.animate().alpha(alpha).setDuration(FADE_MS).withLayer().start();
    }

    // ------------------------------------------------------------------ the dock's shape

    /** A small Home with its dock large; the second app has the highlight. */
    private void dock(FrameLayout in, int shape) {
        film(in, 62);
        LinearLayout d = U.row(getContext());
        d.setGravity(Gravity.CENTER);
        d.setBackground(solid(0x8C14161E, shape == Dock.PILL ? 29 : 18, 0x33FFFFFF));
        for (int i = 0; i < 4; i++) d.addView(app(COLOURS[i + 1], shape, i == 1), gap(V.dp(Dock.wide(shape) ? 68 : 38), V.dp(38), 4, 4));
        FrameLayout all = new FrameLayout(getContext());
        all.setBackground(solid(0xE62C303C, shape == Dock.PILL ? 19 : 10, 0x2EFFFFFF));
        Icon star = new Icon(getContext(), Icon.STAR_GRID);
        star.setColor(V.TEXT);
        star.setAccentColor(V.cinemaAccent());
        all.addView(star, new LayoutParams(V.dp(28), V.dp(28), Gravity.CENTER));
        d.addView(all, gap(V.dp(38), V.dp(38), 4, 4));
        LayoutParams lp = new LayoutParams(V.dp(Dock.wide(shape) ? 366 : 246), V.dp(58), Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        lp.topMargin = V.dp(146);
        in.addView(d, lp);
    }

    /** An invented app: its mark, and a line for its name on a wide tile. */
    private FrameLayout app(int colour, int shape, boolean here) {
        FrameLayout t = new FrameLayout(getContext());
        GradientDrawable g = solid(colour, shape == Dock.PILL ? 19 : 10, 0);
        g.setStroke(here ? V.dp(2) : Math.max(1, V.dp(0.75f)), here ? V.FOCUS : 0x2EFFFFFF);
        t.setBackground(g);
        if (Dock.wide(shape)) {
            put(t, bar(0xD9FFFFFF, 7), 13, 12, 14, 14);
            put(t, bar(0xD9FFFFFF, 2.5f), 32, 16.5f, 23, 5);
        } else put(t, bar(0xD9FFFFFF, 8), 11, 11, 16, 16);
        return t;
    }

    // ------------------------------------------------------------------ each list on its own shelf

    /** The Watchlist shelf: with the switch to For you in front, or without it and For you waiting below. */
    private void shelf(FrameLayout in, boolean shared) {
        label(in, Tr.s(R.string.hm_watchlist), 12, 20, 52);
        int from = 0;
        if (shared) {
            LinearLayout sw = U.col(getContext());
            sw.setGravity(Gravity.CENTER);
            sw.setPadding(V.dp(4), 0, V.dp(4), 0);
            sw.setBackground(solid(0x24FFFFFF, 6, 0x4DFFFFFF));
            sw.addView(middle(Tr.s(R.string.hm_for_you), 11, 700, V.TEXT));
            sw.addView(middle(Tr.s(R.string.hm_ok_switch), 7.5f, 600, U.alpha(V.TEXT, 0.70f)));
            put(in, sw, 20, 81, 63, 95);
            ring(in, 20, 81, 63, 95, 6);
            from = 1;
        } else ring(in, 20, 81, 63, 95, 6);
        for (int i = from; i < 5; i++) poster(in, i - from, 20 + i * 74, 81, 63, 95);
        if (shared) return;
        TextView next = middle("\u2193  " + Tr.s(R.string.hm_for_you), 10, 500, U.alpha(V.TEXT, 0.78f));
        put(in, next, 0, 193, W, -1);
    }

    private TextView middle(String s, float size, int weight, int colour) {
        TextView t = V.text(getContext(), s, size, weight, colour);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    // ------------------------------------------------------------------ your collections

    /** A collection as a shelf: a tile for each folder, the first with the highlight. */
    private void folders(FrameLayout in) {
        put(in, bar(0xD9FFFFFF, 3), 20, 66, 96, 7);
        for (int i = 0; i < 4; i++) {
            float x = 20 + i * 112;
            poster(in, i + 3, x, 92, 101, 57);
            put(in, bar(0xD9FFFFFF, 3), x + 24, 117, 53, 7);
        }
        ring(in, 20, 92, 101, 57, 6);
        put(in, bar(0x80FFFFFF, 2), 164, 184, 72, 5);
    }

    /** What's in a folder: a row for each of its lists. */
    private void folder(FrameLayout in) {
        for (int row = 0; row < 2; row++) {
            float y = 40 + row * 104;
            put(in, bar(0xB3FFFFFF, 2.5f), 20, y, row == 0 ? 84 : 62, 5);
            for (int i = 0; i < 7; i++) poster(in, i + row * 5, 20 + i * 61, y + 14, 52, 78);
        }
        ring(in, 20, 54, 52, 78, 6);
    }

    // ------------------------------------------------------------------ See all

    /** The end of a long row: its last posters, and the See all card with the highlight. */
    private void longRow(FrameLayout in) {
        put(in, bar(0xD9FFFFFF, 3), 20, 66, 96, 7);
        for (int i = 0; i < 5; i++) poster(in, i + 2, i * 74 - 54, 88, 63, 95);
        TextView all = middle(Tr.s(R.string.hm_see_all), 11, 700, V.TEXT);
        all.setPadding(V.dp(3), 0, V.dp(3), 0);
        all.setBackground(solid(0x14FFFFFF, 6, 0x4DFFFFFF));
        put(in, all, 316, 88, 63, 95);
        ring(in, 316, 88, 63, 95, 6);
    }

    /** The whole list, as many posters as fit. */
    private void wholeList(FrameLayout in) {
        put(in, bar(0xD9FFFFFF, 3), 20, 24, 96, 7);
        for (int i = 0; i < 18; i++) poster(in, i, 20 + i % 6 * 61, 46 + i / 6 * 88, 52, 78);
        ring(in, 20, 46, 52, 78, 6);
    }

    // ------------------------------------------------------------------ typing on your phone

    /** Search on the TV: the highlight on Phone, next to its field, and the code. */
    private void search(FrameLayout in) {
        panel(in, 20, 42, 360, 170, 12);
        TextView t = middle(Tr.s(R.string.sr_phone_btn), 11, 700, V.TEXT);
        t.setSingleLine(true);
        t.setBackground(solid(0x1FFFFFFF, 13, 0x40FFFFFF));
        put(in, t, 34, 55, 96, 26);
        ring(in, 34, 55, 96, 26, 13);
        field(in, 140, 55, 226, "");
        put(in, new Code(getContext()), 150, 96, 100, 100);
    }

    /** The phone with what's typed, and the TV behind it with the same. */
    private void typing(FrameLayout in) {
        panel(in, 20, 42, 246, 164, 12);
        field(in, 34, 55, 218, TYPED);
        for (int i = 0; i < 3; i++) poster(in, i, 34 + i * 72, 96, 62, 93);
        View phone = new View(getContext());
        phone.setBackground(solid(0xFF10131E, 14, 0x80FFFFFF));
        put(in, phone, 282, 36, 98, 176);
        field(in, 290, 52, 82, TYPED);
        for (int i = 0; i < 3; i++) {
            poster(in, i, 290, 88 + i * 38, 22, 32);
            put(in, bar(0xB3FFFFFF, 2), 319, 96 + i * 38, i == 1 ? 34 : 46, 4);
            put(in, bar(0x59FFFFFF, 2), 319, 106 + i * 38, 28, 4);
        }
    }

    private void panel(FrameLayout in, float x, float y, float w, float h, float radius) {
        View v = new View(getContext());
        v.setBackground(solid(0xF510131E, radius, 0x40FFFFFF));
        put(in, v, x, y, w, h);
    }

    /** A field to type in, with what's in it. */
    private void field(FrameLayout in, float x, float y, float w, String typed) {
        TextView t = V.text(getContext(), typed, 12, 600, V.TEXT);
        t.setSingleLine(true);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(V.dp(11), 0, V.dp(6), 0);
        t.setBackground(solid(0x1FFFFFFF, 13, 0x40FFFFFF));
        put(in, t, x, y, w, 26);
        if (typed.isEmpty()) put(in, bar(0x59FFFFFF, 2), x + 12, y + 11, 92, 4);
    }

    /** What looks like a code to scan: three corners and a pattern that says nothing. */
    private static final class Code extends View {
        private static final int CELLS = 17;
        private final Paint paint = new Paint();

        Code(Context c) {
            super(c);
            setBackground(solid(0xFFFFFFFF, 7, 0));
        }

        @Override protected void onDraw(Canvas c) {
            float side = getWidth() * 0.82f, cell = side / CELLS, from = (getWidth() - side) / 2f;
            paint.setColor(0xFF10131E);
            for (int y = 0; y < CELLS; y++) for (int x = 0; x < CELLS; x++) {
                int far = Math.min(Math.min(corner(x, y), corner(CELLS - 1 - x, y)), corner(x, CELLS - 1 - y));
                boolean dark = far < 9 ? far == 0 || far == 1 || far == 3 : ((x * 7 + y * 13 + x * y * 5) % 11) < 5;
                if (dark) c.drawRect(from + x * cell, from + y * cell, from + (x + 1) * cell + 0.5f, from + (y + 1) * cell + 0.5f, paint);
            }
        }

        /** How far (x, y) is from the middle of the corner at 2, 2: 0 to 3 in it, more outside. */
        private static int corner(int x, int y) {
            int d = Math.max(Math.abs(x - 2), Math.abs(y - 2));
            return d > 3 ? 9 : d == 3 ? 4 : d == 2 ? 3 : d == 1 ? 1 : 0;
        }
    }

    // ------------------------------------------------------------------ a film straight to its streams

    /** The film's page, with the highlight on Open. */
    private void details(FrameLayout in) {
        film(in, 84);
        TextView open = V.text(getContext(), Tr.s(R.string.ds_open), 12, 700, V.TEXT);
        open.setSingleLine(true);
        open.setGravity(Gravity.CENTER);
        open.setPadding(V.dp(20), 0, V.dp(20), 0);
        GradientDrawable g = solid(0x33FFFFFF, 16, 0);
        g.setStroke(V.dp(2), V.FOCUS);
        open.setBackground(g);
        LinearLayout row = U.row(getContext());
        row.addView(open, gap(U.WRAP, V.dp(32), 0, 8));
        for (int i = 0; i < 2; i++) {
            View v = new View(getContext());
            v.setBackground(solid(0x1FFFFFFF, 16, 0x33FFFFFF));
            row.addView(v, gap(V.dp(i == 0 ? 74 : 58), V.dp(32), 0, 8));
        }
        put(in, row, 27, 152, -1, 32);
    }

    /** The player's list for that film: which one it is stays yours to pick. */
    private void streams(FrameLayout in) {
        poster(in, 0, 27, 45, 90, 135);
        label(in, FILM, 14, 138, 43);
        for (int i = 0; i < 4; i++) {
            float y = 72 + i * 33;
            View v = new View(getContext());
            GradientDrawable g = solid(i == 0 ? 0x33FFFFFF : 0x14FFFFFF, 8, 0);
            if (i == 0) g.setStroke(V.dp(2), V.FOCUS);
            v.setBackground(g);
            put(in, v, 138, y, 235, 27);
            put(in, bar(i == 0 ? 0xD9FFFFFF : 0x80FFFFFF, 2.5f), 149, y + 11, 96 - i % 3 * 18, 5);
            put(in, bar(0x40FFFFFF, 2.5f), 330 + i % 2 * 8, y + 11, 32 - i % 2 * 8, 5);
        }
    }

    // ------------------------------------------------------------------ pieces

    /** A sunset behind the invented film, its title at {@code top}. */
    private void film(FrameLayout in, float top) {
        GradientDrawable sky = new GradientDrawable();
        sky.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        sky.setColors(new int[] {0xFFE8A45F, 0xFFA3513D, 0xFF4A2B45, 0xFF1E2036, 0xFF121A30, 0xFF080B16});
        sky.setGradientCenter(0.72f, 0.30f);
        sky.setGradientRadius(V.dpf(300));
        in.setBackground(new LayerDrawable(new Drawable[] {sky,
                new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[] {0xFF060912, 0x66060912, 0x00060912}),
                new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[] {0xCC060912, 0x33060912, 0x00060912})}));
        TextView t = V.text(getContext(), FILM, 27, 800, V.TEXT);
        t.setLetterSpacing(-0.02f);
        t.setSingleLine(true);
        put(in, t, 26.5f, top, -1, -1);
        put(in, bar(0x8CFFFFFF, 2), 27.5f, top + 41, 88, 4);
    }

    private void label(FrameLayout in, String s, float size, float x, float y) {
        TextView t = V.text(getContext(), s, size, 700, V.TEXT);
        t.setSingleLine(true);
        put(in, t, x, y, -1, -1);
    }

    private void poster(FrameLayout in, int n, float x, float y, float w, float h) {
        View v = new View(getContext());
        int c = COLOURS[n % COLOURS.length];
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {c, U.mix(c, 0xFF12141D, 0.77f)});
        g.setCornerRadius(V.dpf(Math.min(6, w / 8)));
        v.setBackground(g);
        put(in, v, x, y, w, h);
    }

    /** A line or a spot that stands for words or a sign. */
    private View bar(int colour, float radius) {
        View v = new View(getContext());
        v.setBackground(solid(colour, radius, 0));
        return v;
    }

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
