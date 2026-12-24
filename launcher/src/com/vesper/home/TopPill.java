package com.vesper.home;

/**
 * The pill at the top left (1.9.1, part 5 of the build brief; Kristof, 22 Dec: "selectable, long press and other
 * things show up"). The clock, the weather and the song become one stop for the highlight at the far left of the top
 * bar, reached with Left or with Up from More info; OK on it opens a short menu of what it shows. Plain Java, for the host checks.
 */
final class TopPill {
    private TopPill() {}

    /**
     * Where a key goes at the bar's left end: as in 1.9.0, to the pill, nowhere (it stays), to the sleep chip, or to
     * the first button that shows (the profile button, else Search).
     */
    static final int AS_BEFORE = 0, TO_PILL = 1, STAY = 2, TO_SLEEP = 3, TO_FIRST = 4;

    /**
     * Left, Right or Up ({@code left}, {@code right}, {@code up}) with the highlight on the pill, the sleep chip or the
     * first button. Along the bar the pill is reached with Left: from the sleep chip while it shows, else from the first
     * button (Up from More info goes to it too: Home's own rule).
     * On the pill, Left and Up stay, Right goes back. Every other key, and every other place, goes as before.
     */
    static int key(boolean left, boolean right, boolean up, boolean onPill, boolean onSleep, boolean onFirst, boolean sleepShown) {
        if (onPill) {
            if (left || up) return STAY;
            if (right) return sleepShown ? TO_SLEEP : TO_FIRST;
            return AS_BEFORE; // Down: as from any top-bar button
        }
        if (!left) return AS_BEFORE;
        if (onSleep && sleepShown) return TO_PILL;
        if (onFirst && !sleepShown) return TO_PILL;
        return AS_BEFORE;
    }

    /** The menu's rows, in order: Date, Weather, Song at the top, 24-hour clock, and Clock & weather in Settings. */
    static final int DATE = 0, WEATHER = 1, SONG = 2, CLOCK_24H = 3, SETTINGS = 4, ROWS = 5;

    /** Song at the top's four choices in the order each OK takes them (Settings' order): Off, the words, with the cover, the cover only. */
    static final int[] SONG_ORDER = {0, 1, 2, 3};

    /** The choice after {@code shown} (what the row shows now). */
    static int nextSong(int shown) {
        for (int i = 0; i < SONG_ORDER.length; i++) if (SONG_ORDER[i] == shown) return SONG_ORDER[(i + 1) % SONG_ORDER.length];
        return SONG_ORDER[0];
    }

    /** What the song's row shows: the stored choice, but Off while Android's notification access is missing (as Settings). */
    static int songShown(int stored, boolean allowed) {
        return stored != SONG_ORDER[0] && allowed ? stored : SONG_ORDER[0];
    }

    /**
     * OK on the song's row: true when the next choice needs notification access that isn't there. Then Settings opens
     * on that row, where the asking is (and where a Fire TV is told it can't); Home asks for nothing itself.
     */
    static boolean songNeedsSettings(int next, boolean allowed) {
        return next != SONG_ORDER[0] && !allowed;
    }

    /**
     * Whether the date fits in the pill: the bar's room ({@code barInner}) against the pill's side without the date and
     * the song ({@code leftWithout}), the date ({@code dateW}, its gap included), the buttons' side and the clear gap
     * the song keeps too. The song gives way first, by its own rule; the date gives way before the pill reaches the
     * buttons.
     */
    static boolean dateFits(int barInner, int leftWithout, int dateW, int right, int gap) {
        return dateW > 0 && leftWithout + dateW + right + gap <= barInner;
    }
}
