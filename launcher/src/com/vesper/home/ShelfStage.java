package com.vesper.home;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One shelf at a time over the Cinema Dock (1.8.0): which shelf is on screen, where Up and Down go, and the card you
 * were on in each shelf until you're back on the dock. Plain Java, so the host tests run it; Home has the rows.
 *
 * With each list on its own shelf (1.9.2) the Watchlist shelf is several, one below the other: {@link #lists}. Home still
 * has one row for them, filled again with the list that's next. Your Nuvio collections (1.9.2) come after them the same way.
 */
final class ShelfStage {
    /** The shelves from top to bottom. DOCK: none of them, the dock is on screen. */
    static final int DOCK = -1, CONTINUE = 0, WATCHLIST = 1, SERVICES = 2;

    private int open = DOCK;
    private final Map<String, String> tags = new HashMap<>();
    private final Map<String, Integer> places = new HashMap<>(); // none: not been there yet
    private int turn;
    private List<String> lists = new ArrayList<>(); // none: one Watchlist shelf, with the list switch
    private String list; // the one of them on screen, while the Watchlist shelf is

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

    /**
     * All the shelves at once (1.8.2): how many are on screen. With your collections (1.9.2) there can be more than three,
     * and at Large two: a third with a heading would leave the film's title too small to read.
     */
    static int fits(boolean collections, boolean large) { return collections && large ? 2 : 3; }

    /**
     * All the shelves at once: the first one on screen of {@code rows}, {@code fits} at a time. It was {@code was}; it
     * moves only as far as the row {@code at} needs (-1: none does), and never leaves room under the last one.
     */
    static int top(int rows, int fits, int was, int at) {
        int top = Math.max(0, Math.min(was, rows - fits));
        if (at < 0) return top;
        return Math.max(at - fits + 1, Math.min(top, at));
    }

    /** Down from the dock: the first shelf with something in it, at its start. DOCK: there's nothing to open. */
    int start(boolean[] filled) {
        close();
        return go(next(filled, DOCK, true));
    }

    /** The Watchlist shelf's own lists, top to bottom. The one on screen went: the next one, else the one before it. */
    void lists(List<String> now) {
        if (open == WATCHLIST && !now.contains(list)) {
            String to = null;
            int at = lists.indexOf(list);
            for (int i = at + 1; i < lists.size() && to == null; i++) if (now.contains(lists.get(i))) to = lists.get(i);
            for (int i = at - 1; i >= 0 && to == null; i--) if (now.contains(lists.get(i))) to = lists.get(i);
            list = to != null || now.isEmpty() ? to : now.get(0);
            turn++;
        }
        lists = new ArrayList<>(now);
    }

    /**
     * The list the row holds: the one on screen, or, waiting out of sight, the one you'd come to: the last from below,
     * else the first. Null: the lists have no shelves of their own.
     */
    String list() {
        if (open == WATCHLIST) return list;
        return lists.isEmpty() ? null : lists.get(open > WATCHLIST ? lists.size() - 1 : 0);
    }

    /** The first list, for the dock's line; null as above. */
    String firstList() { return lists.isEmpty() ? null : lists.get(0); }

    /** The list Down shows next; null when it's another shelf's turn. */
    String listBelow() { return open == WATCHLIST ? beside(true) : open < WATCHLIST ? firstList() : null; }

    private String beside(boolean down) {
        int i = lists.indexOf(list) + (down ? 1 : -1);
        return i >= 0 && i < lists.size() ? lists.get(i) : null;
    }

    /** Up or Down on a shelf: the one to show now. Down stays on the last one; Up from the first one is the DOCK. */
    int move(boolean[] filled, boolean down) {
        String beside = open == WATCHLIST ? beside(down) : null;
        if (beside != null) { // another list of the same shelf
            list = beside;
            turn++;
            return open;
        }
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
        if (to == WATCHLIST) list = list();
        turn++;
        return open = to;
    }

    /** Leaving the shelf on screen: the card you were on (its tag) and its place in the row. */
    void keep(String tag, int place) {
        if (open == DOCK) return;
        tags.put(shelf(), tag);
        places.put(shelf(), place);
    }

    /** The shelf on screen, for its card: the lists have one each. */
    private String shelf() { return open == WATCHLIST && list != null ? open + ":" + list : "" + open; }

    /**
     * The card of the shelf on screen that gets focus, by its place among {@code cards} (their tags): the one you were
     * on, or the one nearest to where it was. The first time, the first card, but not the list switch before it.
     */
    int card(List<String> cards, String listSwitch) {
        if (open == DOCK || cards.isEmpty()) return -1;
        if (places.containsKey(shelf())) return HomeActivity.preservedIndex(cards, tags.get(shelf()), places.get(shelf()));
        return cards.size() > 1 && listSwitch.equals(cards.get(0)) ? 1 : 0;
    }

    /** Back on the dock, or Home was built again (another profile, size or theme): nothing is remembered. */
    void close() {
        go(DOCK);
        places.clear();
    }
}
