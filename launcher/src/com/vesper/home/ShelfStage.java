package com.vesper.home;

import java.util.List;

/**
 * One shelf at a time over the Cinema Dock (1.8.0): which shelf is on screen, where Up and Down go, and the card you
 * were on in each shelf until you're back on the dock. Plain Java, so the host tests run it; Home has the rows.
 */
final class ShelfStage {
    /** The shelves from top to bottom. DOCK: none of them, the dock is on screen. */
    static final int DOCK = -1, CONTINUE = 0, WATCHLIST = 1, SERVICES = 2, COUNT = 3;

    private int open = DOCK;
    private final String[] tags = new String[COUNT];
    private final int[] places = {-1, -1, -1}; // -1: not been there yet
    private int turn;

    /** The shelf on screen, or DOCK. */
    int open() { return open; }

    /** Another number after every change of shelf, for who wasn't looking (a menu was open over it). */
    int turn() { return turn; }

    /** The nearest shelf with something in it, that way from {@code from}; DOCK when there's none. */
    static int next(boolean[] filled, int from, boolean down) {
        int step = down ? 1 : -1;
        for (int i = from + step; i >= 0 && i < filled.length; i += step) if (filled[i]) return i;
        return DOCK;
    }

    /** Down from the dock: the first shelf with something in it, at its start. DOCK: there's nothing to open. */
    int start(boolean[] filled) {
        close();
        return open = next(filled, DOCK, true);
    }

    /** Up or Down on a shelf: the one to show now. Down stays on the last one; Up from the first one is the DOCK. */
    int move(boolean[] filled, boolean down) {
        int to = next(filled, open, down);
        return to == DOCK && down ? open : go(to);
    }

    /** The rows changed by themselves: the same shelf while it has something, else the next, the one before, the DOCK. */
    int settle(boolean[] filled) {
        if (open == DOCK || filled[open]) return open;
        int to = next(filled, open, true);
        return go(to == DOCK ? next(filled, open, false) : to);
    }

    private int go(int to) {
        turn++;
        return open = to;
    }

    /** Leaving the shelf on screen: the card you were on (its tag) and its place in the row. */
    void keep(String tag, int place) {
        if (open == DOCK) return;
        tags[open] = tag;
        places[open] = place;
    }

    /**
     * The card of the shelf on screen that gets focus, by its place among {@code cards} (their tags): the one you were
     * on, or the one nearest to where it was. The first time, the first card, but not the list switch before it.
     */
    int card(List<String> cards, String listSwitch) {
        if (open == DOCK || cards.isEmpty()) return -1;
        if (places[open] >= 0) return HomeActivity.preservedIndex(cards, tags[open], places[open]);
        return cards.size() > 1 && listSwitch.equals(cards.get(0)) ? 1 : 0;
    }

    /** Back on the dock, or Home was built again (another profile, size or theme): nothing is remembered. */
    void close() {
        go(DOCK);
        for (int i = 0; i < COUNT; i++) places[i] = -1;
    }
}
