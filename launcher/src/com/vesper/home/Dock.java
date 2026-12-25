package com.vesper.home;

/**
 * The shape of the apps in the Cinema Dock (1.9.2, asked for on Reddit): Settings › Home & ambient › Dock shape. Wide and
 * Pill show an app's own wide picture, the one All apps has. Live TV and All apps are signs without a name: never wide.
 * Only sums here; Home draws the tiles (HomeActivity.dockIconWrap).
 */
final class Dock {
    private Dock() {}

    static final int SQUARE = 0, ROUND = 1, WIDE = 2, PILL = 3;

    /** A tile's height, and its width when wide, in dp: a TV picture's own 16 by 9. */
    static final int TALL = 38, BROAD = 68;
    /** Around a tile, for the ring; between two apps; and at the ends of the dock. In dp. */
    static final int RING = 3, GAP = 4, END = 11;

    /** What's saved, or Square for a number this version doesn't know (a backup from a later one). */
    static int shape(int saved) { return saved >= SQUARE && saved <= PILL ? saved : SQUARE; }

    static boolean wide(int shape) { return shape == WIDE || shape == PILL; }

    /**
     * A tile's corners in dp, at {@code tall} px high: half of it for Round and Pill, 10 as before for the other two. A
     * smaller tile has smaller ones, but never under 9: from there Crystal and Basalt know a tile's ground as theirs
     * (Finish.isFilm).
     */
    static float corner(int shape, int tall) {
        return shape == ROUND || shape == PILL ? tall / 2f / V.scale : Math.max(9f, 10f * tall / V.dp(TALL));
    }

    /**
     * The corners in dp of an icon {@code small} px high that stands on a wide tile: the tile's own, in proportion. No
     * least size here: only the tile's ground needs that one, and it made a small icon a circle (Gemini's second review).
     */
    static float iconCorner(int shape, int small) { return shape == PILL ? small / 2f / V.scale : 10f * small / V.dp(TALL); }

    /** An app's width in px, at {@code tall} px high. */
    static int broad(int shape, int tall) { return wide(shape) ? tall * BROAD / TALL : tall; }

    /**
     * How high the tiles are, in px: {@link #TALL}, or less when {@code apps} wide ones don't fit in {@code room} px next
     * to All apps and, with {@code live}, Live TV. All tiles get smaller together, so the dock stays one row of one height.
     */
    static int tall(int shape, int apps, boolean live, int room) {
        int full = V.dp(TALL);
        if (!wide(shape) || apps == 0) return full;
        int signs = live ? 2 : 1;
        int around = 2 * V.dp(END) + (apps + signs) * 2 * V.dp(RING) + (apps - 1 + signs - 1) * V.dp(GAP) + divider() + 2 * V.dp(7);
        // each app is BROAD / TALL of the height, each sign once
        return Math.max(1, Math.min(full, (room - around) * TALL / (apps * BROAD + signs * TALL)));
    }

    /** The line between the apps and Live TV, in px. */
    static int divider() { return Math.max(1, V.dp(1)); }
}
