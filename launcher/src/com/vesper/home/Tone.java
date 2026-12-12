package com.vesper.home;

/**
 * How bright a backdrop is where Home puts its text, and how much extra shade that text needs (1.6.0). The shade
 * Home always draws is enough for most art; only bright parts (a white sky behind the title, snow behind the clock)
 * get a soft scrim on top, and only as much as they need. Dark art looks exactly as before. Plain Java, for the
 * host checks; Home hands it the pixels of a small copy of the picture.
 */
final class Tone {
    private Tone() {}

    /** Where the hero's title, overview and buttons sit: left, top, right, bottom as parts of the picture. */
    static final float[] HERO = {0f, 0.40f, 0.66f, 0.94f};
    /** The top bar: clock, weather and buttons. */
    static final float[] TOP = {0f, 0f, 1f, 0.14f};
    /** The size of the copy Home samples (16:9). */
    static final int SAMPLE_W = 48, SAMPLE_H = 27;

    /**
     * How bright the brighter part of a region is, 0 (black) to 1 (white): the luma (Rec. 709) that 80% of its
     * pixels stay under, so a few bright pixels don't count but a bright patch does.
     */
    static float luma(int[] argb, int w, int h, float[] region) {
        if (argb == null || w <= 0 || h <= 0 || argb.length < w * h) return 0f;
        int x0 = clamp(Math.round(region[0] * w), 0, w - 1), x1 = clamp(Math.round(region[2] * w), x0 + 1, w);
        int y0 = clamp(Math.round(region[1] * h), 0, h - 1), y1 = clamp(Math.round(region[3] * h), y0 + 1, h);
        int[] bins = new int[64];
        int n = 0;
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                int p = argb[y * w + x];
                int r = (p >> 16) & 0xFF, g = (p >> 8) & 0xFF, b = p & 0xFF;
                float l = (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f;
                bins[Math.min(63, (int) (l * 64f))]++;
                n++;
            }
        }
        int want = (int) Math.ceil(n * 0.8), seen = 0;
        for (int i = 0; i < 64; i++) {
            seen += bins[i];
            if (seen >= want) return (i + 0.5f) / 64f;
        }
        return 1f;
    }

    /** 0 below {@code lo}, 1 above {@code hi}, smooth in between. */
    static float ramp(float lo, float hi, float x) {
        if (x <= lo) return 0f;
        if (x >= hi) return 1f;
        float t = (x - lo) / (hi - lo);
        return t * t * (3f - 2f * t);
    }

    /** The extra scrims: behind the hero's text and behind the top bar, each 0 (none) to 1 (full). */
    static final class Levels {
        final float hero, top;

        Levels(float hero, float top) {
            this.hero = hero;
            this.top = top;
        }

        @Override public String toString() {
            return Math.round(hero * 100) + "/" + Math.round(top * 100);
        }
    }

    static final Levels NONE = new Levels(0f, 0f);

    /** The scrims for a backdrop whose hero area is {@code hero} bright and whose top band is {@code top} bright. */
    static Levels levels(float hero, float top) {
        return new Levels(ramp(0.45f, 0.75f, hero), ramp(0.50f, 0.85f, top));
    }

    /** From the pixels of the sampled copy. */
    static Levels of(int[] argb, int w, int h) {
        return levels(luma(argb, w, h, HERO), luma(argb, w, h, TOP));
    }

    /*
     * The scrim behind the hero's text. Until 1.6.0-beta.1 it was a 660 x 340 dp box with a corner-to-corner
     * gradient (alpha 0xB8, 0x55, 0 from bottom-left to top-right). Along its top it was still about half dark at the
     * left, and along its right side about a seventh at the bottom: straight lines across bright art, which 1.6.0's
     * extra shade turned on far more often. Now it is baked once into a small picture: the same darkness where the
     * text sits, then a smooth fade to nothing at the top (over a taller box) and at the right.
     */
    static final int SCRIM_W_DP = 660, SCRIM_H_DP = 440, SCRIM_OLD_H_DP = 340;
    /** The baked picture: small, since it's soft enough to stretch over the box. */
    static final int SCRIM_PX_W = 132, SCRIM_PX_H = 88;

    /** The old gradient's alpha at {@code u} (0 left, 1 right) and {@code vOld} (0 bottom, 1 top of the old box). */
    static float oldScrim(float u, float vOld) {
        float w2 = (float) SCRIM_W_DP * SCRIM_W_DP, h2 = (float) SCRIM_OLD_H_DP * SCRIM_OLD_H_DP;
        float t = (u * w2 + vOld * h2) / (w2 + h2); // along the corner-to-corner line, as a linear gradient runs
        if (t <= 0f) return 184f;
        if (t <= 0.5f) return 184f - 99f * (t / 0.5f);
        if (t >= 1f) return 0f;
        return 85f * (1f - (t - 0.5f) / 0.5f);
    }

    /** Alpha (0 to 255) at {@code u} (0 left, 1 right) and {@code v} (0 bottom, 1 top of the box). */
    static int scrim(float u, float v) {
        float tall = SCRIM_H_DP / (float) SCRIM_OLD_H_DP;
        float vOld = v * tall;
        float fadeTop = 1f - ramp(0.85f, tall, vOld);
        float fadeRight = 1f - ramp(0.70f, 1f, u);
        return Math.round(oldScrim(u, vOld) * fadeTop * fadeRight);
    }

    /** The baked scrim, top row first, in colour {@code rgb} with the alpha of {@link #scrim}. */
    static int[] scrimPixels(int w, int h, int rgb) {
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) {
            float v = 1f - (y + 0.5f) / h;
            for (int x = 0; x < w; x++) px[y * w + x] = (scrim((x + 0.5f) / w, v) << 24) | (rgb & 0xFFFFFF);
        }
        return px;
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
