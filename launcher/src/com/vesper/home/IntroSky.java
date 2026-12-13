package com.vesper.home;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

import java.util.Random;

/**
 * The welcome when the TV starts with Vesper as its home screen (1.6.0): a night sky in Vesper's colours with the
 * evening star, its two rings and the coloured stars of the Vesper brain, then "vesper" and "HOME". It builds up in
 * about three seconds, holds a moment (a shooting star goes by) and then fades into Home by itself: about five
 * seconds in all, with nothing to press (1.6.0 RC5; before, it waited for a button). A button skips it at once, and
 * that press goes no further than the welcome. The profile picker, What's new and an update notice come after it.
 *
 * It has its own window over Home, so while it's up the TV draws only the sky. {@link Scene} says where everything
 * is at a given moment and {@link Frame} holds the answer (plain Java: the host checks run it, and so can a preview
 * renderer); {@link Sky} paints a frame.
 */
final class IntroSky {
    private IntroSky() {}

    // ------------------------------------------------------------------ colours (branding/README.md, the brain's icon)

    /** The coloured stars: the eight colours round the star on the Vesper brain's icon. */
    static final int[] HUES = {0xFFE8B47B, 0xFF6FC3FF, 0xFF9BE29B, 0xFFF2A7C3, 0xFFC7A6FF, 0xFFFFD86F, 0xFF7FE0D4, 0xFFF59A7A};
    static final int WARM_WHITE = 0xFFF8EDDC, COOL_WHITE = 0xFFDDE6FF, AMBER = 0xFFE8B47B, HORIZON = 0xFFD5AB77, GLOW = 0xFFB77A42;
    static final int SKY_TOP = 0xFF141C36, SKY_MID = 0xFF090C15, SKY_EDGE = 0xFF05070D, GROUND_TOP = 0xFF17130F, GROUND = 0xFF080A11;

    // ------------------------------------------------------------------ timing (ms from the start)

    static final int SKY_IN_MS = 700, DUST_IN_MS = 1100, DUST_FADE_MS = 600;
    static final int COLOURS_AT = 300, COLOUR_STEP_MS = 45, POP_MS = 550;
    static final int LINES_AT = 950, LINE_STEP_MS = 70, LINE_MS = 520;
    static final int MARK_AT = 850, MARK_MS = 1000;
    static final int RINGS_AT = 1150, RINGS_MS = 900, DOTS_AT = 1500, DOT_STEP_MS = 70, DOT_MS = 500;
    static final int WORD_AT = 1750, WORD_MS = 800, HOME_AT = 2150, HOME_MS = 700;
    /** Everything has arrived by then; after it the sky only twinkles and turns while it holds. */
    static final int BUILT_MS = 2900;
    /** The first shooting star goes by while it holds; the scene would have one every SHOOT_EVERY ms after it. */
    static final int SHOOT_FROM = 3050, SHOOT_EVERY = 6500, SHOOT_MS = 950;
    /** One turn of the coloured dots on the outer ring; the evening star's glow breathes in and out. */
    static final int ORBIT_MS = 80_000, BREATH_MS = 4200;
    /** With no button it holds the built sky this long, then lifts off by itself over LIFT_MS: Home is there after about five seconds. */
    static final int HOLD_MS = 1500, LIFT_AT = BUILT_MS + HOLD_MS, LIFT_MS = 1000;
    /** A button skips it: it fades off from where it is, quicker than lifting by itself. */
    static final int SKIP_MS = 600;
    /** Reduced motion: everything fades in together, holds and fades out again; nothing moves, scales or twinkles. */
    static final int FADE_REDUCED_MS = 400, LIFT_REDUCED_AT = 2400, LIFT_REDUCED_MS = 400, SKIP_REDUCED_MS = 300;
    /**
     * The slow part (twinkling, turning) asks for its next frame this long after a frame, on the screen's beat: the
     * second beat after it on a 60 Hz screen (30 frames a second), on 50 Hz 25. A plain 33 ms wait landed on the
     * third beat, 20 frames a second (measured on a Fire TV Stick 4K, 12 Dec).
     */
    static final long HOLD_BEAT_MS = 24;

    /** Home has to be in front within this of the TV starting: later (back from an app the TV woke into) it isn't the start any more. */
    static final long START_WINDOW_MS = 10_000;
    /** Once shown, not again for this long: Android can report one start twice (the screen, then the HDMI picture). */
    static final long AGAIN_AFTER_MS = 2 * 60_000L;
    /**
     * Vesper starting this soon after the box itself started is the TV starting, and gets the welcome. Later, a first
     * Home is Android starting Vesper again (or the box booted into an app): no welcome. Shorter than who's watching's
     * window ({@link Profiles.Wake#BOOT_WINDOW_MS}): an app the box started into can't get it when you go Home.
     */
    static final long BOOT_START_MS = 2 * 60_000L;
    /** The least room between two coloured stars, as a share of the screen height: none sits on another. */
    static final float STAR_GAP = 0.04f;

    /** The one sky every TV shows (the stars' places come from it): the one in the approved preview. */
    static final long SKY_SEED = 7;
    /** The light right round the evening star (the brain icon's star glows the same way): strength, and reach in star sizes. */
    static final float MARK_GLOW = 0.36f, MARK_GLOW_R = 1.7f;

    /**
     * Whether this TV start gets the welcome: switched on, Home in front soon enough after the start ({@code wakeAt},
     * elapsedRealtime, 0 = none), and not shown in the last {@link #AGAIN_AFTER_MS} ({@code lastShownAt}, 0 = never).
     */
    static boolean due(boolean on, long wakeAt, long now, long lastShownAt) {
        if (!on || wakeAt <= 0 || now < wakeAt || now - wakeAt > START_WINDOW_MS) return false;
        return lastShownAt <= 0 || now < lastShownAt || now - lastShownAt > AGAIN_AFTER_MS;
    }

    /** Whether Vesper's first Home, {@code elapsed} ms after the box started, is the TV starting (see {@link #BOOT_START_MS}). */
    static boolean bootStart(long elapsed) {
        return elapsed >= 0 && elapsed <= BOOT_START_MS;
    }

    /**
     * When the welcome last showed, as this TV notes it ("boot elapsed", in a file of its own: not in a backup, and
     * kept when Android restarts Vesper). A note from an earlier start of the box doesn't count (0): its clock has
     * started again. {@code boot} is the box's start count ({@link CrashGuard#bootId}), -1 when it can't be read.
     * <p>
     * Unknown on both sides counts as the same start, on purpose (RC5-RC6 review, P3-4; kept for 1.6.1). Android has
     * the count from 7.0 and Vesper needs 8.0, so it's unknown only where the firmware hides it. There, a welcome from
     * the start before can make this start skip its welcome (when it showed earlier in that start's clock and less
     * than {@link #AGAIN_AFTER_MS} before now). Telling starts apart there would take the wall clock, which jumps
     * when a box without a clock battery sets its time, and then one start can get two welcomes: worse than a
     * missed one.
     */
    static long lastShown(String note, long boot, long now) {
        if (note == null) return 0;
        String[] p = note.trim().split(" ");
        if (p.length != 2) return 0;
        try {
            long b = Long.parseLong(p[0]), at = Long.parseLong(p[1]);
            return b == boot && at > 0 && at <= now ? at : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    static String shownNote(long boot, long at) {
        return boot + " " + at;
    }

    static int liftAt(boolean reduced) { return reduced ? LIFT_REDUCED_AT : LIFT_AT; }
    static int liftMs(boolean reduced) { return reduced ? LIFT_REDUCED_MS : LIFT_MS; }
    static int skipMs(boolean reduced) { return reduced ? SKIP_REDUCED_MS : SKIP_MS; }

    /**
     * How far it has lifted off Home, from 0 (not yet) to 1 (gone), {@code t} ms after it started and {@code skipT}
     * ms after a button skipped it (less than 0: none). Lifting by itself and a skip both count: whichever is further.
     */
    static float lifted(boolean reduced, float t, float skipT) {
        float self = (t - liftAt(reduced)) / liftMs(reduced);
        float skip = skipT < 0 ? 0f : skipT / skipMs(reduced);
        return clamp01(Math.max(self, skip));
    }

    /** When it has lifted off completely (uptime ms): started at {@code startAt}, skipped at {@code skipAt} (less than 0: not). */
    static long goneAt(boolean reduced, long startAt, long skipAt) {
        long self = startAt + liftAt(reduced) + liftMs(reduced);
        return skipAt < 0 ? self : Math.min(self, skipAt + skipMs(reduced));
    }

    /**
     * The buttons pressed during the welcome, while they're held (Codex, RC4 and RC5): the welcome takes their presses,
     * but when it has gone before a button is let go, its repeats and its release would reach Home and move the focus.
     * The welcome notes each press with {@link #took}; Home drops what {@link #swallow} says is one of them. Each one
     * ends only with its own release, so a second button, a second remote or a new press on Home doesn't let an older
     * held one through; a new press itself (a new down time) always goes through.
     */
    static final class KeyGate {
        /** Presses kept at once; past that the oldest goes (four buttons held together is already more than a remote does). */
        static final int MAX = 4;
        private final int[] codes = new int[MAX], devices = new int[MAX];
        private final long[] downs = new long[MAX], order = new long[MAX];
        private long count;

        KeyGate() { clear(); }

        void took(int code, int device, long downTime) {
            if (find(code, device, downTime) >= 0) return; // its repeats: already noted
            int slot = 0;
            for (int i = 0; i < MAX; i++) {
                if (downs[i] < 0) { slot = i; break; }
                if (order[i] < order[slot]) slot = i; // all taken: the oldest makes room
            }
            codes[slot] = code;
            devices[slot] = device;
            downs[slot] = downTime;
            order[slot] = ++count;
        }

        void clear() { java.util.Arrays.fill(downs, -1L); }

        /**
         * A key while the welcome is up, wherever it arrived: its own window, or Home's before the welcome's window
         * had the focus (the RC5-RC6 review). Volume and mute aren't the welcome's (false). Anything else is (true):
         * a press is noted (it skips the welcome), and a noted press's repeats and release are taken with it.
         */
        boolean take(int action, int code, int device, long downTime) {
            if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN || code == KeyEvent.KEYCODE_VOLUME_MUTE) return false;
            if (action == KeyEvent.ACTION_DOWN) took(code, device, downTime);
            else swallow(action, code, device, downTime); // let go while it's still up
            return true;
        }

        boolean holding() {
            for (long d : downs) if (d >= 0) return true;
            return false;
        }

        /** True for a noted press's repeats and its release (which ends it); false for anything else. */
        boolean swallow(int action, int code, int device, long downTime) {
            int i = find(code, device, downTime);
            if (i < 0) return false;
            if (action == KeyEvent.ACTION_UP) downs[i] = -1; // its release (a cancelled press ends with one too)
            return true;
        }

        private int find(int code, int device, long downTime) {
            if (downTime < 0) return -1;
            for (int i = 0; i < MAX; i++) {
                if (downs[i] == downTime && codes[i] == code && devices[i] == device) return i;
            }
            return -1;
        }
    }

    // ------------------------------------------------------------------ easing

    static float clamp01(float v) { return v < 0f ? 0f : v > 1f ? 1f : v; }
    static float outCubic(float p) { p = clamp01(p); float q = 1f - p; return 1f - q * q * q; }
    static float inCubic(float p) { p = clamp01(p); return p * p * p; }
    static float inOut(float p) { p = clamp01(p); return p * p * (3f - 2f * p); }
    /** Ends at 1 after going a little past it (a star popping into place). */
    static float outBack(float p) {
        p = clamp01(p);
        float c = 1.7f, q = p - 1f;
        return 1f + (c + 1f) * q * q * q + c * q * q;
    }
    /** 0 before {@code at}, 1 from {@code at + ms}, eased in between. */
    static float in(float t, float at, float ms) { return outCubic((t - at) / ms); }

    // ------------------------------------------------------------------ the scene (plain Java)

    /** The brain's star shapes: filled, filled with a ring, half filled, an open circle, a diamond. */
    static final int DOT = 0, RINGED = 1, HALF = 2, OPEN = 3, DIAMOND = 4;

    /** Where a constellation sits (a fraction of the width and of the height), clear of the mark and the words. */
    static final float[][] GROUPS = {{0.15f, 0.22f}, {0.10f, 0.58f}, {0.36f, 0.10f}, {0.85f, 0.20f}, {0.90f, 0.56f}, {0.70f, 0.76f}};

    static final class Scene {
        final float w, h, cx, cy;
        final boolean reduced, low;
        // the dust: small white stars all over
        final int nd;
        final float[] dx, dy, dr, dBase, dPhase, dPeriod, dIn;
        final int[] dColor;
        // the coloured stars: constellations and a few loose ones
        final int nc;
        final float[] sx, sy, sr, sAt, sPhase;
        final int[] sHue, sStyle;
        // the lines between a constellation's stars
        final int nl;
        final int[] la, lb;
        final float[] lAt;
        // the mark, its rings and the words
        final float markHalf, halo, ring1, ring2, ringW, dotR, wordSize, wordY, homeSize, homeY;
        /** The horizon: a curve from the bottom corners up to {@code horizonTop} in the middle (control point horizonCtl). */
        final float horizonTop, horizonCtl, horizonW;
        final long seed;

        Scene(float w, float h, boolean reduced, boolean low, long seed) {
            this.w = w;
            this.h = h;
            this.reduced = reduced;
            this.low = low;
            this.seed = seed;
            cx = w / 2f;
            cy = h * 0.38f;
            markHalf = h * 0.085f;
            halo = h * 0.30f;
            ring1 = h * 0.165f;
            ring2 = h * 0.215f;
            ringW = Math.max(1f, h * 0.0022f);
            dotR = h * 0.0075f;
            wordSize = h * 0.105f;
            wordY = h * 0.715f;
            homeSize = h * 0.026f;
            homeY = h * 0.775f;
            horizonTop = h * 0.905f;
            horizonCtl = h * 0.81f; // a quadratic curve peaks halfway between its ends and its control point
            horizonW = Math.max(1f, h * 0.0022f);

            Random r = new Random(seed);
            nd = low ? 90 : 160;
            dx = new float[nd]; dy = new float[nd]; dr = new float[nd]; dBase = new float[nd];
            dPhase = new float[nd]; dPeriod = new float[nd]; dIn = new float[nd]; dColor = new int[nd];
            for (int i = 0; i < nd; i++) {
                float x = r.nextFloat() * w, y = r.nextFloat() * h * 0.88f;
                float base = 0.25f + r.nextFloat() * 0.6f;
                if (insideWords(x, y)) {
                    if (r.nextFloat() < 0.85f) { i--; continue; } // mostly clear of the mark and the words
                    base *= 0.4f;
                }
                float s = r.nextFloat();
                dx[i] = x;
                dy[i] = y;
                dr[i] = h * (0.0007f + s * s * 0.0017f);
                dBase[i] = base;
                dPhase[i] = r.nextFloat();
                dPeriod[i] = 2400f + r.nextFloat() * 4200f;
                dIn[i] = r.nextFloat() * DUST_IN_MS;
                dColor[i] = r.nextFloat() < 0.7f ? WARM_WHITE : COOL_WHITE;
            }

            // constellations: 3 to 5 stars of one colour joined by thin lines, then loose stars of every colour
            int loose = low ? 6 : 10;
            int maxC = GROUPS.length * 5 + loose, maxL = GROUPS.length * 4;
            float[] tx = new float[maxC], ty = new float[maxC], tr = new float[maxC], tat = new float[maxC], tph = new float[maxC];
            int[] th = new int[maxC], ts = new int[maxC], ta = new int[maxL], tb = new int[maxL];
            float[] tlat = new float[maxL];
            int c = 0, l = 0, order = 0;
            for (int g = 0; g < GROUPS.length; g++) {
                int hue = (g * 3 + 1) % HUES.length; // six different colours
                int n = 3 + r.nextInt(3);
                float ax = GROUPS[g][0] * w, ay = GROUPS[g][1] * h;
                int first = c;
                // a loose chain: each star a step on from the last, in a direction that wanders a little
                double ang = r.nextDouble() * Math.PI * 2;
                float px = ax, py = ay;
                for (int k = 0; k < n; k++) {
                    if (k > 0) {
                        ang += (r.nextDouble() - 0.5) * 1.6;
                        float step = h * (0.06f + r.nextFloat() * 0.05f);
                        // a step into the words, off the screen or down to the horizon turns, 45 degrees at a time
                        // either way; with nowhere to go the constellation ends here
                        boolean placed = false;
                        for (int turn = 0; turn < 8 && !placed; turn++) {
                            double a2 = ang + (turn % 2 == 1 ? 1 : -1) * ((turn + 1) / 2) * (Math.PI / 4);
                            float nx = px + (float) Math.cos(a2) * step, ny = py + (float) Math.sin(a2) * step;
                            if (!fitsSky(nx, ny) || crowded(nx, ny, tx, ty, c)) continue;
                            px = nx;
                            py = ny;
                            ang = a2;
                            placed = true;
                        }
                        if (!placed) break;
                    }
                    tx[c] = px;
                    ty[c] = py;
                    tr[c] = h * (0.0048f + r.nextFloat() * 0.0022f);
                    th[c] = hue;
                    ts[c] = k == 0 ? RINGED : pickStyle(r);
                    tat[c] = COLOURS_AT + order++ * COLOUR_STEP_MS;
                    tph[c] = r.nextFloat();
                    if (k > 0) {
                        ta[l] = c - 1; // the star before it: the chain
                        tb[l] = c;
                        tlat[l] = LINES_AT + l * LINE_STEP_MS;
                        l++;
                    }
                    c++;
                }
                if (c - first < 2) ts[first] = DOT; // a constellation of one is a loose star
            }
            for (int k = 0; k < loose; k++) {
                float x, y;
                int tries = 0;
                do {
                    x = w * (0.03f + r.nextFloat() * 0.94f);
                    y = h * (0.04f + r.nextFloat() * 0.78f);
                } while ((insideWords(x, y) || crowded(x, y, tx, ty, c)) && ++tries < 50);
                if (insideWords(x, y) || crowded(x, y, tx, ty, c)) continue;
                tx[c] = x;
                ty[c] = y;
                tr[c] = h * (0.0032f + r.nextFloat() * 0.0016f);
                th[c] = r.nextInt(HUES.length);
                ts[c] = r.nextFloat() < 0.7f ? DOT : DIAMOND;
                tat[c] = COLOURS_AT + order++ * COLOUR_STEP_MS;
                tph[c] = r.nextFloat();
                c++;
            }
            nc = c;
            sx = java.util.Arrays.copyOf(tx, c); sy = java.util.Arrays.copyOf(ty, c); sr = java.util.Arrays.copyOf(tr, c);
            sAt = java.util.Arrays.copyOf(tat, c); sPhase = java.util.Arrays.copyOf(tph, c);
            sHue = java.util.Arrays.copyOf(th, c); sStyle = java.util.Arrays.copyOf(ts, c);
            nl = l;
            la = java.util.Arrays.copyOf(ta, l); lb = java.util.Arrays.copyOf(tb, l); lAt = java.util.Arrays.copyOf(tlat, l);
        }

        /** Whether (x, y) is closer than {@link #STAR_GAP} (of the height) to one of the first {@code n} stars. */
        boolean crowded(float x, float y, float[] xs, float[] ys, int n) {
            float gap = h * STAR_GAP;
            for (int i = 0; i < n; i++) {
                float ddx = xs[i] - x, ddy = ys[i] - y;
                if (ddx * ddx + ddy * ddy < gap * gap) return true;
            }
            return false;
        }

        /** Where a constellation's star may go: on the sky, clear of the words, above the horizon. */
        boolean fitsSky(float x, float y) {
            return !insideWords(x, y) && x >= w * 0.03f && x <= w * 0.97f && y >= h * 0.04f && y <= h * 0.80f;
        }

        private static int pickStyle(Random r) {
            float v = r.nextFloat();
            return v < 0.45f ? DOT : v < 0.65f ? HALF : v < 0.85f ? OPEN : DIAMOND;
        }

        /** The mark, its rings and the words, with some room round them: an ellipse kept mostly free of stars. */
        boolean insideWords(float x, float y) {
            float ex = (x - cx) / (w * 0.21f), ey = (y - h * 0.50f) / (h * 0.40f);
            return ex * ex + ey * ey < 1f;
        }

        /** The angle of ring dot {@code i} with no time gone by: where the brain's icon has them. */
        static double dotAngle(int i) {
            return -Math.PI / 2 + 0.4 + i * (Math.PI * 2 / HUES.length);
        }

        /** How long lifting off Home takes. */

        Frame newFrame() { return new Frame(nd, nc, nl); }

        /**
         * Fills {@code f} for {@code t} ms after the start; {@code skipT} is how long ago a button skipped it (or
         * less than 0: none). Allocates nothing: the painter calls it every frame.
         */
        void fill(Frame f, float t, float skipT) {
            float rp = lifted(reduced, t, skipT);
            if (reduced) {
                float a = in(t, 0, FADE_REDUCED_MS);
                f.all = 1f - rp;
                f.scale = 1f;
                f.sky = a;
                f.horizon = a;
                for (int i = 0; i < nd; i++) f.dA[i] = dBase[i] * a;
                for (int i = 0; i < nc; i++) { f.sA[i] = a; f.sS[i] = 1f; }
                for (int i = 0; i < nl; i++) f.lP[i] = a;
                f.mark = a; f.markScale = 1f; f.markRot = 0f; f.haloA = a;
                f.rings = a; f.ringScale = 1f;
                for (int i = 0; i < HUES.length; i++) {
                    double ang = dotAngle(i);
                    f.dotX[i] = cx + (float) Math.cos(ang) * ring2;
                    f.dotY[i] = cy + (float) Math.sin(ang) * ring2;
                    f.dotA[i] = a;
                }
                f.word = a; f.wordDy = 0f; f.home = a;
                f.shootA = 0f;
                return;
            }
            // lifting off: the sky fades while it comes a little closer, as if Home were behind the evening star
            f.all = 1f - inOut(rp);
            f.scale = 1f + 0.08f * outCubic(rp);
            f.sky = in(t, 0, SKY_IN_MS);
            f.horizon = in(t, 200, 900);
            for (int i = 0; i < nd; i++) {
                float tw = 0.55f + 0.45f * (float) Math.sin(2 * Math.PI * (t / dPeriod[i] + dPhase[i]));
                f.dA[i] = dBase[i] * in(t, dIn[i], DUST_FADE_MS) * tw;
            }
            for (int i = 0; i < nc; i++) {
                float p = (t - sAt[i]) / POP_MS;
                float shimmer = 0.86f + 0.14f * (float) Math.sin(2 * Math.PI * (t / 3800f + sPhase[i]));
                f.sA[i] = clamp01(p / 0.6f) * shimmer;
                f.sS[i] = p <= 0 ? 0f : outBack(p);
            }
            for (int i = 0; i < nl; i++) f.lP[i] = inOut((t - lAt[i]) / LINE_MS);
            float mp = (t - MARK_AT) / MARK_MS;
            f.mark = clamp01(mp * 2.5f);
            f.markScale = mp <= 0 ? 0f : outBack(mp);
            f.markRot = (1f - outCubic(mp)) * -35f;
            float breath = 0.9f + 0.1f * (float) Math.sin(2 * Math.PI * t / BREATH_MS);
            f.haloA = outCubic(mp) * breath * (1f + 0.6f * (float) Math.sin(Math.PI * rp));
            float rgp = outCubic((t - RINGS_AT) / RINGS_MS);
            f.rings = rgp;
            f.ringScale = 0.55f + 0.45f * rgp;
            double turn = 2 * Math.PI * t / ORBIT_MS;
            for (int i = 0; i < HUES.length; i++) {
                double ang = dotAngle(i) + turn;
                float rr = ring2 * f.ringScale;
                f.dotX[i] = cx + (float) Math.cos(ang) * rr;
                f.dotY[i] = cy + (float) Math.sin(ang) * rr;
                f.dotA[i] = in(t, DOTS_AT + i * DOT_STEP_MS, DOT_MS);
            }
            float wp = outCubic((t - WORD_AT) / WORD_MS);
            f.word = wp;
            f.wordDy = (1f - wp) * h * 0.025f;
            f.home = in(t, HOME_AT, HOME_MS);
            shoot(f, t);
        }

        /** A shooting star every {@link #SHOOT_EVERY} ms once the sky is built, high up, away from the mark. */
        void shoot(Frame f, float t) {
            f.shootA = 0f;
            if (t < SHOOT_FROM) return;
            int k = (int) ((t - SHOOT_FROM) / SHOOT_EVERY);
            float local = (t - SHOOT_FROM) - k * (float) SHOOT_EVERY;
            if (local >= SHOOT_MS) return;
            boolean leftSide = rnd(seed, k, 0) < 0.5f;
            float x0 = w * (leftSide ? 0.06f + rnd(seed, k, 1) * 0.22f : 0.72f + rnd(seed, k, 1) * 0.22f);
            float y0 = h * (0.05f + rnd(seed, k, 2) * 0.18f);
            double ang = Math.toRadians(18 + rnd(seed, k, 3) * 12);
            float dirX = (float) Math.cos(ang) * (leftSide ? -1f : 1f), dirY = (float) Math.sin(ang);
            float len = w * 0.16f, p = local / SHOOT_MS;
            float head = len * outCubic(p);
            f.sx2 = x0 + dirX * head;
            f.sy2 = y0 + dirY * head;
            float tail = Math.min(head, len * 0.45f);
            f.sx1 = f.sx2 - dirX * tail;
            f.sy1 = f.sy2 - dirY * tail;
            f.shootA = (float) Math.sin(Math.PI * p);
        }
    }

    /** A number in [0, 1) that depends only on its arguments (no Random to make every frame). */
    static float rnd(long seed, int k, int n) {
        long x = seed * 0x9E3779B97F4A7C15L + k * 0xBF58476D1CE4E5B9L + (n + 1) * 0x94D049BB133111EBL;
        x ^= x >>> 30;
        x *= 0xBF58476D1CE4E5B9L;
        x ^= x >>> 27;
        x *= 0x94D049BB133111EBL;
        x ^= x >>> 31;
        return (x >>> 40) / (float) (1L << 24);
    }

    /** One moment of the scene: alphas 0..1, scales, positions in pixels. */
    static final class Frame {
        /** The whole welcome (lifting off Home: down to 0) and its scale about the mark. */
        float all, scale;
        float sky, horizon;
        final float[] dA, sA, sS, lP;
        float mark, markScale, markRot, haloA;
        float rings, ringScale;
        final float[] dotX = new float[HUES.length], dotY = new float[HUES.length], dotA = new float[HUES.length];
        float word, wordDy, home;
        float shootA, sx1, sy1, sx2, sy2;

        Frame(int nd, int nc, int nl) {
            dA = new float[nd];
            sA = new float[nc];
            sS = new float[nc];
            lP = new float[nl];
        }
    }

    static int alpha(int color, float a) {
        int v = Math.round(((color >>> 24) & 0xFF) * clamp01(a));
        return (v << 24) | (color & 0x00FFFFFF);
    }

    // ------------------------------------------------------------------ painting (Android)

    /** Paints the scene; drives its own frames while it's on screen. */
    static final class Sky extends View {
        private final boolean reduced, low;
        private final long seed;
        private Scene scene;
        private Frame frame;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint word = new Paint(Paint.ANTI_ALIAS_FLAG), home = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint skyPaint = new Paint(), glowPaint = new Paint(), groundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint haloPaint = new Paint(Paint.ANTI_ALIAS_FLAG), markGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dotGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
        /** The shooting star's trail: one gradient along x from 0 to 1, laid on the trail each frame by a matrix. */
        private final Shader trail = new LinearGradient(0, 0, 1, 0, alpha(WARM_WHITE, 0f), WARM_WHITE, Shader.TileMode.CLAMP);
        private final Matrix trailAt = new Matrix();
        private final Shader[] hueGlow = new Shader[HUES.length];
        private final Path star = new Path(), ground = new Path(), horizon = new Path(), diamond = new Path();
        /** Uptime when it started, and when a button skipped it (-1: none). */
        long startAt, skipAt = -1;
        /** The next frame of the slow part, on the screen's own beat (see {@link #HOLD_BEAT_MS}). */
        private final Runnable nextFrame = this::invalidate;

        Sky(Context c, boolean reduced, boolean low, long seed) {
            super(c);
            this.reduced = reduced;
            this.low = low;
            this.seed = seed;
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeCap(Paint.Cap.ROUND);
            word.setTypeface(V.font(c, 500));
            word.setTextAlign(Paint.Align.CENTER);
            word.setLetterSpacing(-0.01f);
            home.setTypeface(V.font(c, 600));
            home.setTextAlign(Paint.Align.CENTER);
            home.setLetterSpacing(0.55f);
            // the brand mark: branding/vesper-mark.svg, -100..100
            star.moveTo(0, -100);
            star.quadTo(14, -14, 76, 0);
            star.quadTo(14, 14, 0, 100);
            star.quadTo(-14, 14, -76, 0);
            star.quadTo(-14, -14, 0, -100);
            star.close();
            diamond.moveTo(0, -1);
            diamond.lineTo(1, 0);
            diamond.lineTo(0, 1);
            diamond.lineTo(-1, 0);
            diamond.close();
            for (int i = 0; i < HUES.length; i++) {
                hueGlow[i] = new RadialGradient(0, 0, 1f, new int[] {alpha(HUES[i], 0.5f), alpha(HUES[i], 0.14f), alpha(HUES[i], 0f)},
                        new float[] {0f, 0.4f, 1f}, Shader.TileMode.CLAMP);
            }
            haloPaint.setShader(new RadialGradient(0, 0, 1f, new int[] {alpha(AMBER, 0.42f), alpha(AMBER, 0.12f), alpha(AMBER, 0f)},
                    new float[] {0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
            markGlow.setShader(new RadialGradient(0, 0, 1f, new int[] {alpha(WARM_WHITE, MARK_GLOW), alpha(WARM_WHITE, MARK_GLOW * 0.3f),
                    alpha(WARM_WHITE, 0f)}, new float[] {0f, 0.4f, 1f}, Shader.TileMode.CLAMP));
        }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            if (w <= 0 || h <= 0) return;
            scene = new Scene(w, h, reduced, low, seed);
            frame = scene.newFrame();
            skyPaint.setShader(new RadialGradient(scene.cx, h * 0.36f, Math.max(w, h) * 0.85f,
                    new int[] {SKY_TOP, SKY_MID, SKY_EDGE}, new float[] {0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
            glowPaint.setShader(new RadialGradient(scene.cx, h * 1.18f, h * 0.7f,
                    new int[] {alpha(GLOW, 0.5f), alpha(GLOW, 0.16f), alpha(GLOW, 0f)}, new float[] {0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            groundPaint.setShader(new LinearGradient(0, scene.horizonTop, 0, h, GROUND_TOP, GROUND, Shader.TileMode.CLAMP));
            horizon.reset();
            horizon.moveTo(-w * 0.02f, h);
            horizon.quadTo(scene.cx, scene.horizonCtl, w * 1.02f, h);
            ground.reset();
            ground.addPath(horizon);
            ground.lineTo(w * 1.02f, h + 2);
            ground.lineTo(-w * 0.02f, h + 2);
            ground.close();
            word.setTextSize(scene.wordSize);
            home.setTextSize(scene.homeSize);
        }

        @Override protected void onDraw(Canvas c) {
            if (scene == null) return;
            long now = SystemClock.uptimeMillis();
            float t = now - startAt, st = skipAt < 0 ? -1f : now - skipAt;
            scene.fill(frame, t, st);
            paint(c, scene, frame);
            // Drawing only shows it: lifting off and ending are timed by the window (Intro), not by frames
            if (getWindowToken() == null || frame.all <= 0f) return;
            int lift = liftAt(reduced);
            boolean busy = reduced ? st >= 0 || t < FADE_REDUCED_MS + 50 || t >= lift - 20
                    : st >= 0 || t < BUILT_MS + 200 || t >= lift - 20 || frame.shootA > 0f
                    || (t >= SHOOT_FROM && (t - SHOOT_FROM) % SHOOT_EVERY > SHOOT_EVERY - 120);
            if (busy) postInvalidateOnAnimation();
            else if (reduced) postInvalidateDelayed(Math.max(16, (long) (lift - 20 - t))); // still until it lifts off
            else postOnAnimationDelayed(nextFrame, HOLD_BEAT_MS); // twinkling and turning: 30 frames a second is plenty
        }

        @Override protected void onDetachedFromWindow() {
            removeCallbacks(nextFrame);
            super.onDetachedFromWindow();
        }

        private void paint(Canvas c, Scene s, Frame f) {
            float all = f.all;
            if (all <= 0f) return;
            c.drawColor(alpha(0xFF000000, all));
            c.save();
            c.scale(f.scale, f.scale, s.cx, s.cy);
            skyPaint.setAlpha(Math.round(255 * f.sky * all));
            c.drawRect(-s.w * 0.1f, -s.h * 0.1f, s.w * 1.1f, s.h * 1.1f, skyPaint);
            glowPaint.setAlpha(Math.round(255 * f.horizon * all));
            c.drawRect(-s.w * 0.1f, s.h * 0.3f, s.w * 1.1f, s.h * 1.1f, glowPaint);

            fill.setStyle(Paint.Style.FILL);
            for (int i = 0; i < s.nd; i++) {
                float a = f.dA[i] * all;
                if (a <= 0.01f) continue;
                fill.setColor(alpha(s.dColor[i], a));
                c.drawCircle(s.dx[i], s.dy[i], s.dr[i], fill);
            }
            if (f.shootA > 0f) {
                float tx = f.sx2 - f.sx1, ty = f.sy2 - f.sy1;
                trailAt.setScale(Math.max(1f, (float) Math.hypot(tx, ty)), 1f);
                trailAt.postRotate((float) Math.toDegrees(Math.atan2(ty, tx)));
                trailAt.postTranslate(f.sx1, f.sy1);
                trail.setLocalMatrix(trailAt);
                line.setShader(trail);
                line.setColor(WARM_WHITE);
                line.setAlpha(Math.round(255 * clamp01(0.95f * f.shootA * all)));
                line.setStrokeWidth(s.h * 0.003f);
                c.drawLine(f.sx1, f.sy1, f.sx2, f.sy2, line);
                line.setShader(null);
                fill.setColor(alpha(WARM_WHITE, f.shootA * all));
                c.drawCircle(f.sx2, f.sy2, s.h * 0.0026f, fill);
            }
            line.setStrokeWidth(Math.max(1f, s.h * 0.0012f));
            for (int i = 0; i < s.nl; i++) {
                float p = f.lP[i];
                if (p <= 0f) continue;
                int a = s.la[i], b = s.lb[i];
                line.setColor(alpha(HUES[s.sHue[a]], 0.24f * p * all));
                c.drawLine(s.sx[a], s.sy[a], s.sx[a] + (s.sx[b] - s.sx[a]) * p, s.sy[a] + (s.sy[b] - s.sy[a]) * p, line);
            }
            for (int i = 0; i < s.nc; i++) {
                float a = f.sA[i] * all, k = f.sS[i];
                if (a <= 0.01f || k <= 0f) continue;
                drawColourStar(c, s.sx[i], s.sy[i], s.sr[i] * k, s.sHue[i], s.sStyle[i], a);
            }

            // the evening star's glow, its rings and the coloured dots going round
            float ha = f.haloA * all;
            if (ha > 0f) {
                haloPaint.setAlpha(Math.round(255 * clamp01(ha)));
                c.save();
                c.translate(s.cx, s.cy);
                c.scale(s.halo, s.halo);
                c.drawCircle(0, 0, 1f, haloPaint);
                c.restore();
            }
            if (f.rings > 0f) {
                line.setColor(alpha(0xFFFFFFFF, 0.08f * f.rings * all));
                line.setStrokeWidth(s.ringW);
                c.drawCircle(s.cx, s.cy, s.ring1 * f.ringScale, line);
                c.drawCircle(s.cx, s.cy, s.ring2 * f.ringScale, line);
            }
            for (int i = 0; i < HUES.length; i++) {
                float a = f.dotA[i] * all;
                if (a <= 0.01f) continue;
                drawColourStar(c, f.dotX[i], f.dotY[i], s.dotR, i, DOT, a * 0.92f);
            }
            if (f.mark > 0f && f.markScale > 0f) {
                markGlow.setAlpha(Math.round(255 * clamp01(f.haloA * all)));
                c.save();
                c.translate(s.cx, s.cy);
                float g = s.markHalf * MARK_GLOW_R * f.markScale;
                c.scale(g, g);
                c.drawCircle(0, 0, 1f, markGlow);
                c.restore();
                c.save();
                c.translate(s.cx, s.cy);
                c.rotate(f.markRot);
                float k = s.markHalf / 100f * f.markScale;
                c.scale(k, k);
                fill.setColor(alpha(WARM_WHITE, f.mark * all));
                c.drawPath(star, fill);
                c.restore();
            }

            // "vesper" and "HOME"
            if (f.word > 0f) {
                word.setColor(alpha(WARM_WHITE, f.word * all));
                c.drawText("vesper", s.cx, s.wordY + f.wordDy, word);
            }
            if (f.home > 0f) {
                home.setColor(alpha(AMBER, 0.85f * f.home * all));
                c.drawText("HOME", s.cx, s.homeY, home);
            }

            // the ground and the horizon line
            groundPaint.setAlpha(Math.round(255 * 0.92f * f.horizon * all));
            c.drawPath(ground, groundPaint);
            line.setColor(alpha(HORIZON, 0.12f * f.horizon * all));
            line.setStrokeWidth(s.horizonW * 5f);
            c.drawPath(horizon, line);
            line.setColor(alpha(HORIZON, 0.7f * f.horizon * all));
            line.setStrokeWidth(s.horizonW);
            c.drawPath(horizon, line);
            c.restore();
        }

        private void drawColourStar(Canvas c, float x, float y, float r, int hue, int style, float a) {
            int col = HUES[hue];
            dotGlow.setShader(hueGlow[hue]);
            dotGlow.setAlpha(Math.round(255 * clamp01(a)));
            c.save();
            c.translate(x, y);
            c.scale(r * 4.5f, r * 4.5f);
            c.drawCircle(0, 0, 1f, dotGlow);
            c.restore();
            fill.setStyle(Paint.Style.FILL);
            line.setStrokeWidth(Math.max(1f, r * 0.34f));
            switch (style) {
                case RINGED:
                    line.setColor(alpha(col, 0.7f * a));
                    c.drawCircle(x, y, r * 1.7f, line);
                    fill.setColor(alpha(col, a));
                    c.drawCircle(x, y, r, fill);
                    break;
                case HALF:
                    fill.setColor(alpha(col, 0.45f * a));
                    c.drawCircle(x, y, r, fill);
                    line.setColor(alpha(col, a));
                    c.drawCircle(x, y, r, line);
                    break;
                case OPEN:
                    fill.setColor(alpha(SKY_MID, a));
                    c.drawCircle(x, y, r, fill);
                    line.setColor(alpha(col, a));
                    c.drawCircle(x, y, r, line);
                    break;
                case DIAMOND:
                    fill.setColor(alpha(col, 0.8f * a));
                    c.save();
                    c.translate(x, y);
                    c.scale(r * 1.05f, r * 1.05f);
                    c.drawPath(diamond, fill);
                    c.restore();
                    break;
                default:
                    fill.setColor(alpha(col, a));
                    c.drawCircle(x, y, r, fill);
            }
        }
    }

    // ------------------------------------------------------------------ the window over Home

    /**
     * The welcome's window: full screen, see-through where the sky has faded, no animation of its own. It lifts off
     * by itself ({@link #goneAt}); a button skips it (volume keys still work), and so does the remote's Home, through
     * {@link #skip()}. Its end is timed by the main thread, not by frames: a TV that stops drawing it still gets Home.
     */
    static final class Intro {
        private final Activity act;
        private final Runnable onGone;
        private final Sky sky;
        private final boolean reduced;
        private final KeyGate keys;
        private final Runnable finish = this::finish;
        private Dialog dialog;
        private boolean done;

        /**
         * {@code onGone} runs once it has lifted off Home (not when it's taken away with {@link #dismissNow()}).
         * {@code keys} hears of the button that skips it, for Home to drop that button's repeats and release.
         */
        Intro(Activity act, boolean reduced, boolean low, KeyGate keys, Runnable onGone) {
            this.act = act;
            this.onGone = onGone;
            this.reduced = reduced;
            this.keys = keys;
            sky = new Sky(act, reduced, low, SKY_SEED);
        }

        boolean show() {
            try {
                dialog = new Dialog(act, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen) {
                    @Override public boolean dispatchKeyEvent(KeyEvent e) {
                        if (!keys.take(e.getAction(), e.getKeyCode(), e.getDeviceId(), e.getDownTime())) {
                            return super.dispatchKeyEvent(e); // volume and mute
                        }
                        if (e.getAction() == KeyEvent.ACTION_DOWN) skip();
                        return true; // the press only skips the welcome: it doesn't go on to Home
                    }
                };
                dialog.setCancelable(false);
                Window win = dialog.getWindow();
                if (win != null) {
                    win.setWindowAnimations(0);
                    win.setBackgroundDrawable(new ColorDrawable(0));
                    win.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                    win.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
                }
                sky.startAt = SystemClock.uptimeMillis();
                dialog.setContentView(sky);
                dialog.show();
                U.MAIN.postAtTime(finish, goneAt(reduced, sky.startAt, -1));
                return true;
            } catch (Throwable e) {
                done = true;
                close();
                return false;
            }
        }

        boolean isShowing() { return dialog != null && !done; }

        /** A button, or the remote's Home: it fades off from where it is, quicker than lifting by itself. */
        void skip() {
            if (done || sky.skipAt >= 0) return;
            sky.skipAt = SystemClock.uptimeMillis();
            U.MAIN.removeCallbacks(finish);
            U.MAIN.postAtTime(finish, goneAt(reduced, sky.startAt, sky.skipAt));
            sky.invalidate();
        }

        /** It has lifted off: gone, then what comes after it (once, and never after {@link #dismissNow()}). */
        private void finish() {
            if (done) return;
            done = true;
            close();
            if (onGone != null) onGone.run();
        }

        /** Takes it away at once, without onGone: Home is going away (the TV sleeps, Home is rebuilt). */
        void dismissNow() {
            done = true;
            U.MAIN.removeCallbacks(finish);
            close();
        }

        private void close() {
            try {
                if (dialog != null) dialog.dismiss();
            } catch (Throwable ignored) {}
            dialog = null;
        }
    }
}
