package com.vesper.home;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.HashMap;
import java.util.Map;

/**
 * Design tokens and building blocks based on Veil (github.com/trbrnt/Veil, Copyright trbrnt, GPL-3.0), by way of
 * Horizon Home Kit: calm dark base,
 * artwork-led accent, Manrope type, glass pills that turn solid white when focused.
 * Sizes are in Veil's dp: the UI is drawn for 1920x1080 at 2 px per dp.
 */
final class V {
    private V() {}

    static int BG = 0xFF15171C;
    static final int TEXT = 0xFFF4F5F7;
    static final int INK = 0xFF111318;
    static final int GLASS = 0x14FFFFFF;
    static final int GLASS_STRONG = 0x1FFFFFFF;
    static final int LINE = 0x29FFFFFF;
    /** Hairline edges, faintest to brightest: glass tiles, then {@link #LINE} (cards, buttons), then badges/chips. */
    static final int HAIRLINE = 0x1AFFFFFF;
    static final int EDGE_LIGHT = 0x3DFFFFFF;
    static final int FOCUS = 0xE6F7F8FA;
    static final int FOCUS_MS = 160;
    /**
     * The highlight ring's thickness on Home and on the All apps page, for all of them (1.9.1). Kristof, 23 Dec: 1 was
     * too thin on the TV; 24 Dec: a tenth thicker than 1.25. 1.375 is 2.75 pixels on a 1920 screen.
     */
    static final float RING_DP = 1.375f;
    /** How far the ring lies over the edge of the picture it's around, so nothing shows between the two (1.9.1). */
    static final float RING_OVER_DP = 0.25f;

    static float ring() { return Math.max(1f, dpf(RING_DP)); }

    /** The same in whole pixels, for an edge that Android's own shape draws. */
    static int ringPx() { return Math.round(ring()); }

    /**
     * From a tile's own edge to the middle of its ring's line (1.9.1): with its picture {@code pad} px inside it, the ring
     * lies around that picture, on its edge; with none (a button, a pill) just inside the tile's own edge.
     */
    static float ringIn(int pad) { return pad <= 0 ? ring() / 2f : pad - ring() / 2f + dpf(RING_OVER_DP); }
    /** One focus zoom for every card, tile and button on Home (it used to range from 3% to 7%). */
    static final float FOCUS_ZOOM = 1.06f;
    /** Pictures that arrive after their card is on screen fade in over this long (cached ones show at once). */
    static final int FADE_MS = 250;

    /** Themes: id, name, background, accent. "ember" is the Mars-orange house theme. */
    static final String[][] THEMES = {
            {"ember", "Ember", "#1B1411", "#FFA45C"},
            {"veil", "Veil", "#15171C", "#D9FF6B"},
            {"aurora", "Aurora", "#0E1621", "#5EF0C2"},
            {"haze", "Haze", "#17131F", "#C9B8FF"},
            {"glacier", "Glacier", "#0F1820", "#8FD3FF"},
            {"bloom", "Bloom", "#1D1217", "#FF8FB1"},
            {"mono", "Mono", "#121212", "#B9BEC7"}, // a dimmer white: the text and focus ring are already white
            {"gilded", "Gilded", "#0F1116", "#F2C94C"},
    };

    static int themeAccent = 0xFFFFA45C;
    /** Accent picked from the current artwork (null = theme accent). */
    static Integer artAccent;

    static int accent() { return artAccent != null ? artAccent : themeAccent; }

    /**
     * The fill of a switch that's on: a colour that is clearly a colour. The accent from pale artwork comes out as a
     * pale tint or near white (see ArtColor.asAccent), and a pale switch reads as white on a TV, not as on. So: the
     * accent's colour made {@link #vivid}; for a white or grey accent the theme's; and when that's grey too (Mono)
     * Vesper's orange.
     */
    static int switchOn(int accent, int theme) {
        if (colourful(accent)) return vivid(accent);
        if (colourful(theme)) return vivid(theme);
        return 0xFFFFA45C; // Ember's
    }

    /** Most a switch's colour is short of full strength: HSV saturation at least this, and brightness at least 85%. */
    static final float SWITCH_SATURATION = 0.45f, SWITCH_BRIGHTNESS = 0.85f;

    /** Has a colour to speak of, not a white or a grey: HSV saturation at least 0.1. */
    static boolean colourful(int c) {
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        return max > 0 && (max - min) >= 0.1f * max;
    }

    /**
     * The same colour (the same hue), at least {@link #SWITCH_SATURATION} saturated and {@link #SWITCH_BRIGHTNESS}
     * bright, opaque: a pale tint becomes a clear one; a colour that is clear already stays as it is.
     */
    static int vivid(int c) {
        float r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        float max = Math.max(r, Math.max(g, b));
        if (max <= 0f) return 0xFFFFA45C;
        float bright = 255f * SWITCH_BRIGHTNESS;
        if (max < bright) {
            float f = bright / max;
            r *= f; g *= f; b *= f;
            max = bright;
        }
        float min = Math.min(r, Math.min(g, b));
        if (max - min < SWITCH_SATURATION * max && max > min) {
            float k = SWITCH_SATURATION * max / (max - min); // each channel's distance below the strongest, stretched
            r = max - (max - r) * k;
            g = max - (max - g) * k;
            b = max - (max - b) * k;
        }
        return 0xFF000000 | (channel(r) << 16) | (channel(g) << 8) | channel(b);
    }

    private static int channel(float v) {
        return Math.max(0, Math.min(255, Math.round(v)));
    }
    static int cinemaAccent() { return accent(); }

    static GradientDrawable cinemaSurface(boolean focused, float radiusDp) {
        GradientDrawable g = shape(focused ? 0x26FFFFFF : GLASS, radiusDp, 0);
        g.setStroke(Math.max(1, dp(focused ? 1.4f : .8f)), focused ? FOCUS : LINE);
        return g;
    }

    /** True from half an hour after local sunset until sunrise when Evening mode is enabled. */
    static boolean eveningNow(Context c) {
        android.content.SharedPreferences p = U.prefs(c);
        if (!p.getBoolean("evening", true)) return false;
        java.util.Calendar cal = java.util.Calendar.getInstance();
        int m = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE);
        int rise = p.getInt("sun_rise_min", 7 * 60 + 30), set = p.getInt("sun_set_min", 17 * 60 + 30);
        return m >= set + 30 || m < rise;
    }

    static void loadTheme(Context c) {
        Finish.load(c);
        String id = U.prefs(c).getString("theme", "ember");
        for (String[] t : THEMES) if (t[0].equals(id)) { BG = Color.parseColor(t[2]); themeAccent = Color.parseColor(t[3]); return; }
    }

    /** Px per dp: at the interface size chosen in Settings, and at Normal. */
    static float scale = 1f, base = 1f;

    static void init(Context c) {
        int w = Math.max(c.getResources().getDisplayMetrics().widthPixels, c.getResources().getDisplayMetrics().heightPixels);
        base = w / 960f; // 960 dp across the screen, like Veil
        scale = base * size(c) / 100f;
        loadTheme(c);
    }

    // ------------------------------------------------------------------ interface size (1.8.0)

    /** Settings › Home & ambient › Interface size, in percent. Each step is one card more or less on a shelf (8, 7, 6). */
    static final String P_SIZE = "ui_size";
    static final int COMPACT = 87, NORMAL = 100, LARGE = 117;

    static int size(Context c) {
        android.content.SharedPreferences p = U.prefs(c);
        return size(p.getInt(P_SIZE, NORMAL), p.getBoolean(U.P_CINEMA_DOCK, true));
    }

    /** The size in use. Large needs the Cinema Dock: Classic's four rows would leave no room for the film's title. */
    static int size(int saved, boolean dock) {
        return saved == COMPACT || (saved == LARGE && dock) ? saved : NORMAL;
    }

    /** The sizes on offer, small to large, as the picker lists them. */
    static int[] sizes(boolean dock) {
        return dock ? new int[] {COMPACT, NORMAL, LARGE} : new int[] {COMPACT, NORMAL};
    }

    /** Whole cards or tiles across: {@code normal} of them at Normal, one fewer at Large, one more at Compact. */
    static int across(int normal) {
        return scale > base ? normal - 1 : scale < base ? normal + 1 : normal;
    }

    /** The same on screen at every size: the margins along the screen's edges. */
    static int px(float v) { return Math.round(v * base); }
    static float pxf(float v) { return v * base; }

    /** Width of a panel over Home (Settings, Details, Search), with a strip of Home left beside it at every size. */
    static int panel(float dp) { return panel(dp, U.W); }
    static int panel(float dp, int screenW) { return Math.min(dp(dp), screenW - px(72)); }

    /** And its height: at Large it stays as far from the top and bottom as Settings does (a TV can cut off the very edge). */
    static int panelTall(float dp) { return panelTall(dp, U.H); }
    static int panelTall(float dp, int screenH) { return Math.min(dp(dp), screenH - px(48)); }

    /** A dp size that's big enough at Normal (a film's title or logo): it shrinks at Compact but doesn't grow at Large. */
    static float still(float v) { return scale > base ? v * base / scale : v; }

    static int dp(float v) { return Math.round(v * scale); }
    static float dpf(float v) { return v * scale; }

    // ------------------------------------------------------------------ Manrope

    private static final Map<Integer, Typeface> fonts = new HashMap<>();

    static Typeface font(Context c, int weight) {
        Typeface t = fonts.get(weight);
        if (t != null) return t;
        try {
            t = new Typeface.Builder(c.getAssets(), "manrope.ttf")
                    .setFontVariationSettings("'wght' " + weight)
                    .setWeight(weight)
                    .build();
        } catch (Throwable e) {
            t = Typeface.create("sans-serif", weight >= 600 ? Typeface.BOLD : Typeface.NORMAL);
        }
        fonts.put(weight, t);
        return t;
    }

    /** The smallest anyone has to read, at Normal (1.9.2): text, and headings in small capitals, which look larger. */
    static final float SMALL = 10.5f, SMALL_CAPS = 9.5f;

    /** A label. Never under {@link #SMALL}, whatever size it asks for; {@link #drawn} is for the tiny drawings. */
    static TextView text(Context c, String s, float sp, int weight, int color) {
        return drawn(c, s, Math.max(SMALL, sp), weight, color);
    }

    /** Text at exactly this size: only inside a small drawing of the screen, where it's part of the picture. */
    static TextView drawn(Context c, String s, float sp, int weight, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, dpf(sp));
        t.setTypeface(font(c, weight));
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        return t;
    }

    /** A name in a box this wide: its longest word a touch narrower when it doesn't fit, or it breaks in the middle ("Barth / olomew"). */
    static void fitWords(TextView t, int width) {
        float w = 0f;
        for (String p : t.getText().toString().split(" ")) w = Math.max(w, t.getPaint().measureText(p));
        t.setTextScaleX(narrower(w, width));
    }

    /** 1 when it fits; never under 0.88, where letters start to look squeezed. */
    static float narrower(float word, int width) { return word < width ? 1f : Math.max(0.88f, (width - 1) / word); }

    static TextView caps(Context c, String s, float sp, int color) {
        TextView t = drawn(c, s, Math.max(SMALL_CAPS, sp), 700, color);
        t.setLetterSpacing(0.14f);
        t.setAllCaps(true);
        return t;
    }

    static GradientDrawable shape(int fill, float radiusDp, int stroke) {
        GradientDrawable g;
        if (Finish.kind != Finish.FROST && Finish.isFilm(fill, radiusDp)) {
            g = new Finish.Film(fill); // a row, chip or button on a panel
        } else {
            g = new GradientDrawable();
            g.setColor(fill);
        }
        g.setCornerRadius(dpf(radiusDp));
        if (stroke != 0) g.setStroke(Math.max(1, dp(1)), stroke);
        return g;
    }

    static void round(View v, final float radiusDp) {
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline o) {
                float r = radiusDp < 0 ? view.getHeight() / 2f : dpf(radiusDp);
                o.setRoundRect(0, 0, view.getWidth(), view.getHeight(), r);
            }
        });
        v.setClipToOutline(true);
    }

    static void circle(View v) {
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline o) { o.setOval(0, 0, view.getWidth(), view.getHeight()); }
        });
        v.setClipToOutline(true);
    }

    // ------------------------------------------------------------------ pills

    /** A pill: a glass capsule with a hairline rim that turns solid white, with dark text, on focus. */
    static LinearLayout pill(Context c, float heightDp, float padStart, float padEnd) {
        final LinearLayout p = new LinearLayout(c);
        p.setOrientation(LinearLayout.HORIZONTAL);
        p.setGravity(Gravity.CENTER_VERTICAL);
        p.setPadding(dp(padStart), 0, dp(padEnd), 0);
        p.setFocusable(true);
        p.setFocusableInTouchMode(true);
        p.setBackground(shape(GLASS, heightDp / 2f, LINE));
        p.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(heightDp)));
        final float r = heightDp / 2f;
        p.setOnFocusChangeListener((v, has) -> stylePill(p, has, r, null));
        return p;
    }

    static void stylePill(ViewGroup p, boolean focused, float radiusDp, Runnable extra) {
        p.setBackground(focused ? shape(TEXT, radiusDp, 0) : shape(GLASS, radiusDp, LINE));
        tint(p, focused ? INK : TEXT);
        p.animate().scaleX(focused ? 1.03f : 1f).scaleY(focused ? 1.03f : 1f)
                .setDuration(160).setInterpolator(new DecelerateInterpolator()).start();
        if (extra != null) extra.run();
    }

    /** Recolour text and icons inside a pill (dim lines keep their dimness). */
    static void tint(View v, int color) {
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            Object dim = t.getTag(R_DIM);
            t.setTextColor(dim != null ? U.alpha(color, (Float) dim) : color);
        } else if (v instanceof Icon) {
            ((Icon) v).setColor(color);
        } else if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) tint(g.getChildAt(i), color);
        }
    }

    static final int R_DIM = 0x7f0f0101;

    static TextView dim(TextView t, float alpha) {
        t.setTag(R_DIM, alpha);
        t.setTextColor(U.alpha(TEXT, alpha));
        return t;
    }

    static void ellipsize(TextView t) {
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
    }

    /**
     * Scrolls a cut-off line (set up with {@link #ellipsize}) while {@code on}, Android TV's marquee; back to "…"
     * when off. For text inside a focusable card: call it from the card's focus listener. Text that fits doesn't move.
     */
    static void marquee(TextView t, boolean on) {
        if (on) {
            t.setMarqueeRepeatLimit(-1);
            t.setEllipsize(TextUtils.TruncateAt.MARQUEE);
            t.setSelected(true); // starts it (only while the ellipsize is MARQUEE)
        } else {
            t.setSelected(false); // stops it first, or it keeps ticking behind the "…"
            t.setEllipsize(TextUtils.TruncateAt.END);
        }
    }

    /**
     * Focused items grow a little and their outline sits on their edge, so no container may cut them off:
     * every container stops clipping at its padding, and non-scrolling containers stop clipping children.
     * Call once after building or refilling a subtree (no persistent GlobalLayoutListener overhead).
     */
    static void unclipAll(final View root) {
        unclip(root);
    }

    static void unclip(View v) {
        if (!(v instanceof android.view.ViewGroup)) return;
        android.view.ViewGroup g = (android.view.ViewGroup) v;
        g.setClipToPadding(false);
        boolean scrolls = g instanceof android.widget.ScrollView || g instanceof android.widget.HorizontalScrollView
                || g instanceof android.widget.AbsListView;
        if (!scrolls) g.setClipChildren(false);
        for (int i = 0; i < g.getChildCount(); i++) unclip(g.getChildAt(i));
    }

    static int edge(Context c) { return U.prefs(c).getInt("edge", 64); }

    static ImageView image(Context c, ImageView.ScaleType st) {
        ImageView iv = new ImageView(c);
        iv.setScaleType(st);
        return iv;
    }

    /** A person's initials for a missing photo: first and last name, or a single name's first two letters. */
    static String initials(String name) {
        if (TextUtils.isEmpty(name) || name.trim().isEmpty()) return "?";
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase(java.util.Locale.ROOT);
        return ("" + parts[0].charAt(0) + parts[parts.length - 1].charAt(0)).toUpperCase(java.util.Locale.ROOT);
    }
}
