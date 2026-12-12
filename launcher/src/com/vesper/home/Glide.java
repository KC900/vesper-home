package com.vesper.home;

/**
 * The rules behind Home's focus on its content shelves (1.6.0): one ring that glides from card to card, a subtler
 * zoom, Up and Down landing on the card under the one you're on, and focus that stays with the same title when a
 * row is refilled. Focus itself always moves at once; only the ring's picture follows. Plain Java, for the host
 * checks.
 */
final class Glide {
    private Glide() {}

    /** The zoom of a focused card on a content shelf (other focusable things keep V.FOCUS_ZOOM). */
    static final float ZOOM = 1.04f;
    /** The ring's glide to the next card; a few cards further takes a little longer, never more than the max. */
    static final int GLIDE_MS = 140, GLIDE_STEP_MS = 20, GLIDE_MAX_MS = 200;
    /** Key presses closer together than this are a run (or a held key): the ring keeps up instead of gliding. */
    static final int QUICK_MS = 180;

    /**
     * How long the ring takes to reach the new card: 0 (it jumps) with Reduced motion, when it wasn't showing yet,
     * or while keys come quickly; else {@link #GLIDE_MS}, a bit more per extra card it crosses.
     */
    static int glideMs(boolean reduced, boolean ringShown, boolean repeating, float distance, float cardW) {
        if (reduced || !ringShown || repeating) return 0;
        int cards = cardW <= 0 ? 1 : Math.max(1, Math.round(Math.abs(distance) / cardW));
        return Math.min(GLIDE_MAX_MS, GLIDE_MS + GLIDE_STEP_MS * (cards - 1));
    }

    /** A held key ({@code repeatCount} above 0), or a press soon after the last one. */
    static boolean repeating(int repeatCount, long sinceLastMs) {
        return repeatCount > 0 || (sinceLastMs >= 0 && sinceLastMs < QUICK_MS);
    }

    /** The ring's progress, eased (fast start, gentle landing). */
    static float ease(float t) {
        if (t <= 0f) return 0f;
        if (t >= 1f) return 1f;
        float u = 1f - t;
        return 1f - u * u;
    }

    /**
     * The card for Up or Down: the one whose span (on screen) holds {@code centreX}, else the nearest; between two
     * equally near, the left one. -1 when there are none.
     */
    static int column(int[] lefts, int[] rights, int centreX) {
        int best = -1;
        long bestGap = Long.MAX_VALUE;
        for (int i = 0; i < lefts.length; i++) {
            if (centreX >= lefts[i] && centreX < rights[i]) return i;
            long gap = centreX < lefts[i] ? lefts[i] - (long) centreX : (long) centreX - rights[i];
            if (gap < bestGap || (gap == bestGap && best >= 0 && lefts[i] < lefts[best])) {
                best = i;
                bestGap = gap;
            }
        }
        return best;
    }

    /**
     * The row above ({@code down} false) or below the one at {@code current}, by where each row's top is on screen:
     * the nearest one that way; -1 when there's none.
     */
    static int nextRow(int[] tops, int current, boolean down) {
        int best = -1;
        for (int i = 0; i < tops.length; i++) {
            if (i == current) continue;
            boolean that = down ? tops[i] > tops[current] : tops[i] < tops[current];
            if (!that) continue;
            if (best < 0 || (down ? tops[i] < tops[best] : tops[i] > tops[best])) best = i;
        }
        return best;
    }
}
