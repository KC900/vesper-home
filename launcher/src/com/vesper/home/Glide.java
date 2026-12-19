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

    /** A row whose cards aren't laid out yet (just refilled): any card still 0 wide. Its places mean nothing yet. */
    /** Frames an Up/Down from a shelf card waits at most for its rows' layout; then it goes with what's there. */
    static final int LAYOUT_WAITS = 3;

    /**
     * Whether an Up/Down from a shelf card waits for a layout first (Codex's beta.3 and beta.4 reviews): either row is
     * still to be laid out, or the card it's on ({@code fromWidth}) or one it could land on is 0 wide (just made, so
     * it sits at its row's start and would count as the first column).
     */
    static boolean awaitLayout(boolean layoutPending, int fromWidth, int[] toWidths) {
        return layoutPending || fromWidth <= 0 || unplaced(toWidths.length, toWidths);
    }

    static boolean unplaced(int count, int[] widths) {
        for (int i = 0; i < count && i < widths.length; i++) if (widths[i] <= 0) return true;
        return false;
    }

    /** Where a card's middle is on screen: its left plus half its width as drawn (with its focus zoom). */
    static int centreOf(int left, int width, float scale) {
        return Math.round(left + width * scale / 2f);
    }

    /**
     * Up or Down: the first card (from the left) that lies wholly under the card you're on ({@code fromLeft} to
     * {@code fromRight}, without its zoom; an eighth of its own width may stick out); -1 when none does, and then the
     * card under the middle goes ({@link #column}). From a wide Continue watching card that's the poster under its
     * start: at Compact its middle is past the first poster below it, and Down skipped that poster (GitHub #14,
     * 1.8.0). Between cards of one width it's always the card under the middle anyway.
     */
    static int firstUnder(int[] lefts, int[] rights, int fromLeft, int fromRight) {
        for (int i = 0; i < lefts.length && i < rights.length; i++) {
            int width = rights[i] - lefts[i], slack = width / 8;
            if (width > 0 && lefts[i] >= fromLeft - slack && rights[i] <= fromRight + slack) return i;
        }
        return -1;
    }

    /**
     * Whether a key is a repeat of the held press an Up/Down is already waiting for (the same key, pressed once): it
     * moves once, when the rows are laid out, instead of each repeat starting the wait over and the move never coming
     * while a row keeps asking for layout (Codex's beta.6 review, F2).
     */
    static boolean sameHeldPress(int repeatCount, int code, long downTime, int waitCode, long waitDownTime) {
        return repeatCount > 0 && code == waitCode && downTime == waitDownTime;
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
