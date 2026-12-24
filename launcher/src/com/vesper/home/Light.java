package com.vesper.home;

/**
 * The highlight's small movements on Home (1.9.1, part 4 of the build brief): the light that runs once around the
 * ring when the highlight lands, the soft ring that shows where you are when Home comes back, the dip while OK is
 * down, the flash inside a dock tile, and the star of the All apps tile. Kristof, 22 December: "a tiny bit animated",
 * "without the glow". Every movement starts with a button press, is over within a second, and is off with Reduced
 * motion. Plain Java, for the host checks.
 */
final class Light {
    private Light() {}

    /** One whole round of the light, slowing down. It's there within RISE_MS and fades over the last FADE_MS. */
    static final int ROUND_MS = 680, RISE_MS = 90, FADE_MS = 230;
    /** The light's white head and the tail in the artwork's colour behind it, as parts of the outline. */
    static final float HEAD = 1f / 11f, TAIL = 0.504f;
    /** How much wider than the ring the light is; how strong its head and its tail are at most. */
    static final float WIDE = 1.2f, HEAD_ALPHA = 0.95f, TAIL_ALPHA = 0.90f;
    /**
     * The tail is one line whose colour flows along it, given at this many places (beta 4 drew it in 16 loose pieces for
     * every picture, too much work for a Chromecast). With the two for "nothing" before it that's 9: more than 9, and
     * the TV makes a small image of the colours first.
     */
    static final int TAIL_STOPS = 7, SWEEP = TAIL_STOPS + 2;

    /** The soft ring of "here you are": it grows by about a third and fades. */
    static final int HERE_MS = 640;
    static final float HERE_GROW = 0.34f, HERE_ALPHA = 0.85f;
    /** Home was stopped and is in front again: the soft ring waits this long, until Home's first frames are up. */
    static final int HERE_DELAY_MS = 260;

    /** While OK is down: the thing with the highlight dips to this, in and back on release. */
    static final float DIP = 0.94f;
    static final int DIP_IN_MS = 80, DIP_OUT_MS = 120;
    /** A dock tile's sheen comes back to full for this long when it's pressed. */
    static final int FLASH_MS = 180;

    /** The star of the All apps and Live TV tiles: its half turn; All apps' grows with it, and how far the eight dots move out (grid units). */
    static final int STAR_MS = 550;
    static final float STAR_TURN = 180f, STAR_PEAK = 1.5f, STAR_REST = 1.3f, DOTS_OUT = 1.4f;

    /** The top bar's icons that move once: the gear's turn (degrees) and how far Search and HDMI shift (dp). */
    static final float GEAR_TURN = 30f, ICON_SHIFT = 1f;
    static final int ICON_MS = 260;

    /** The little TV of the Live TV tile: how far its aerials move apart as it switches on (grid units). */
    static final float AERIALS = 1.3f;
    /** Its lit screen: the artwork's colour, this much darker, and darker still until its white star reads on it. */
    static final float SCREEN_DARK = 0.16f, SCREEN_CONTRAST = 2.5f;

    /** Fast start, gentle landing. */
    static float ease(float t) {
        if (t <= 0f) return 0f;
        if (t >= 1f) return 1f;
        return (float) (1 - Math.pow(1 - t, 2.2));
    }

    /** Slow start, slow landing. */
    static float slow(float t) {
        if (t <= 0f) return 0f;
        if (t >= 1f) return 1f;
        return t * t * (3 - 2 * t);
    }

    /** Where the light's head is, {@code ms} after the highlight landed: 0 to 1, the whole outline. */
    static float along(long ms) {
        return ease(ms / (float) ROUND_MS);
    }

    /**
     * How strong the light is: up quickly, whole until it's nearly round, then it fades out; 0 when over. A held button
     * lands every 50 ms: until then it's no stronger than in beta 3, so the dock doesn't flicker.
     */
    static float strength(long ms, boolean reduced) {
        if (reduced || ms <= 0 || ms >= ROUND_MS) return 0f;
        float up = Math.min(1f, ms / (float) RISE_MS);
        return up * up * (1f - slow((ms - ROUND_MS + FADE_MS) / (float) FADE_MS));
    }

    /** How strong the tail is at {@code t} of its length (0: at the head's tip): evenly to nothing at its end. */
    static float tail(float t) {
        return TAIL_ALPHA * Math.max(0f, 1f - t);
    }

    /** The outline's length around a box of {@code w} by {@code h} with round corners {@code r}. */
    static float outline(float w, float h, float r) {
        return (float) (2 * (w + h - 4 * r) + 2 * Math.PI * r);
    }

    /**
     * The direction from the box's middle to the outline at {@code s} along it, in degrees, clockwise from the right as
     * Android counts. The outline starts where the top left corner ends and runs clockwise: from there this only grows,
     * by 360 in all.
     */
    static float angle(float w, float h, float r, float s) {
        float a = w / 2f - r, b = h / 2f - r, bend = (float) (Math.PI / 2 * r), half = outline(w, h, r) / 2f;
        boolean second = s >= half; // the way back is the way out, turned half around
        if (second) s -= half;
        double x, y;
        if (s <= 2 * a) { // along the top
            x = s - a;
            y = -h / 2f;
        } else if ((s -= 2 * a) < bend) { // the top right corner
            x = a + r * Math.sin(s / r);
            y = -b - r * Math.cos(s / r);
        } else if ((s -= bend) <= 2 * b || r <= 0f) { // down the right side
            x = w / 2f;
            y = s - b;
        } else { // the bottom right corner
            s -= 2 * b;
            x = a + r * Math.cos(s / r);
            y = b + r * Math.sin(s / r);
        }
        return (float) Math.toDegrees(Math.atan2(y, x)) + (second ? 180f : 0f);
    }

    /** Which way the outline faces at {@code s} along it, in the same degrees (on the way back: half a turn less). */
    private static float facing(float w, float h, float r, float s) {
        float bend = (float) (Math.PI / 2 * r), half = outline(w, h, r) / 2f;
        if (s >= half) s -= half;
        s -= w - 2 * r;
        if (s <= 0f) return -90f; // the top
        if (s < bend) return (float) Math.toDegrees(s / r) - 90f;
        s -= bend + h - 2 * r;
        return s <= 0f || r <= 0f ? 0f : (float) Math.toDegrees(s / r); // the right side, then its lower corner
    }

    /**
     * The tail as a sweep of colour once around the box's middle: where its colours are ({@code place}, 0 to 1 from the
     * direction this returns) and how strong ({@code strong}). A sweep ends in a slant on a line of {@code wide}, far from
     * the middle of a long box above all, so it stops that much short of the head's tip, under the head; nothing of it from
     * before the light's start. NaN: no tail yet.
     */
    static float sweep(float w, float h, float r, float along, float wide, float[] place, float[] strong) {
        float len = outline(w, h, r), tip = along * len;
        float slant = (float) Math.abs(Math.tan(Math.toRadians(angle(w, h, r, tip) - facing(w, h, r, tip))));
        float front = tip - wide / 2f * slant, back = Math.max(0f, tip - TAIL * len);
        if (front <= back) return Float.NaN;
        float from = angle(w, h, r, front);
        for (int n = 0; n < TAIL_STOPS; n++) {
            float s = back + (front - back) * n / (TAIL_STOPS - 1);
            place[2 + n] = 1f - (from - angle(w, h, r, s)) / 360f;
            strong[2 + n] = tail((tip - s) / (TAIL * len));
        }
        place[0] = strong[0] = strong[1] = 0f;
        place[SWEEP - 1] = 1f; // to the letter: a hair less and the TV adds a place of its own
        // a pixel before its end: a clean edge there while the light hasn't left the start yet
        place[1] = Math.max(0f, place[2] - (angle(w, h, r, back + 1f) - angle(w, h, r, back)) / 360f);
        return from;
    }

    /** How far the soft ring has grown (1 is the ring's own size). */
    static float hereScale(long ms) {
        if (ms <= 0) return 1f;
        if (ms >= HERE_MS) return 1f + HERE_GROW;
        return 1f + HERE_GROW * ease(ms / (float) HERE_MS);
    }

    /**
     * How far the soft ring is outside a ring of this size: as far on every side, by its shorter side. A square tile's
     * grows by about a third; a wide button's (More info, the pill at the top left) doesn't shoot out sideways.
     */
    static float hereOut(float width, float height, long ms) {
        return Math.min(width, height) / 2f * (hereScale(ms) - 1f);
    }

    /** One side of the light's layer: {@code size} zoomed in, and at both ends room for the soft ring at its widest. */
    static int room(int size, int across, float ring) {
        float grown = hereOut(size * V.FOCUS_ZOOM, across * V.FOCUS_ZOOM, HERE_MS);
        return (int) Math.ceil(size * V.FOCUS_ZOOM + 2 * (grown + 2 * ring));
    }

    /** How strong the soft ring is: it starts strong and fades to nothing. */
    static float hereAlpha(long ms, boolean reduced) {
        if (reduced || ms < 0 || ms >= HERE_MS) return 0f;
        return HERE_ALPHA * (1f - ease(ms / (float) HERE_MS));
    }

    /** Whether there's still something to draw: frames are asked for only while this holds. */
    static boolean running(long ms, boolean here, boolean reduced) {
        return !reduced && ms >= 0 && ms < (here ? Math.max(ROUND_MS, HERE_MS) : ROUND_MS);
    }

    /**
     * "Here you are": Home was stopped (an app, All apps, the TV asleep) and is in front again, with the highlight on
     * a place that has the light (the dock, More info, the top bar). Not on the first start (no stop before it), not
     * while the welcome, the wake picker, a sheet or Ambient is up, and not with Reduced motion.
     */
    static boolean hereYouAre(boolean stoppedBefore, boolean welcome, boolean wakePicker, boolean sheet, boolean ambient,
                              boolean reduced, boolean lightPlace) {
        return stoppedBefore && !welcome && !wakePicker && !sheet && !ambient && !reduced && lightPlace;
    }

    /** The size of the thing with the highlight while OK is down ({@code zoom}: its size with the highlight). */
    static float dip(float zoom, boolean held, boolean reduced) {
        return held && !reduced ? zoom * DIP : zoom;
    }

    /** The star's size on the way in ({@code t} 0 to 1): up to about STAR_PEAK, settling at STAR_REST. */
    static float starScale(float t) {
        if (t <= 0f) return 1f;
        if (t >= 1f) return STAR_REST;
        return 1f + (STAR_REST - 1f) * t + 0.35f * (float) Math.sin(Math.PI * t);
    }

    /** The star's turn on the way in, degrees. */
    static float starTurn(float t) {
        return STAR_TURN * ease(t);
    }

    /** The little TV's star on the way in, degrees: it only shows as far as the screen is open, so it sets off slowly. */
    static float screenTurn(float t) {
        return STAR_TURN * slow(t);
    }

    /** How far the eight dots have moved out on the way in, grid units. */
    static float dotsOut(float t) {
        return DOTS_OUT * ease(t);
    }

    /** The colour of the little TV's lit screen, for this artwork's colour: white on it always has SCREEN_CONTRAST to 1. */
    static int screen(int accent) {
        for (float dark = SCREEN_DARK; dark < 1f; dark += 0.04f) {
            int c = IntroSky.blend(0xFF000000 | accent, 0xFF121018, dark);
            if (whiteOn(c) >= SCREEN_CONTRAST) return c;
        }
        return 0xFF121018;
    }

    /** The contrast of white on {@code c}, as the web's guidelines count it: 1 (white) to 21 (black). */
    static float whiteOn(int c) {
        return (float) (1.05 / (0.2126 * linear(c >> 16) + 0.7152 * linear(c >> 8) + 0.0722 * linear(c) + 0.05));
    }

    private static double linear(int channel) {
        double v = (channel & 255) / 255.0;
        return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }

    /** On the way back, each of them goes back in a straight line from where it was when the highlight left. */
    static float back(float from, float rest, float t, float tLeft) {
        if (tLeft <= 0f) return rest;
        return rest + (from - rest) * Math.max(0f, Math.min(1f, t / tLeft));
    }
}
