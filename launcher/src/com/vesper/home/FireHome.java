package com.vesper.home;

/**
 * Home on a Fire TV (1.9.2): whether Vesper goes over Amazon's home screen when that comes up.
 *
 * <p>Fire OS shows the Home button to no app at all (seen on our Fire TV Stick, 13 Dec 2026): it opens Amazon's home
 * screen, and that is the only sign of the press. So Amazon's home coming up counts as Home, unless something else
 * brought it. What else does was read in other people's reports about Home on Fire, an app that does the same
 * (github.com/toolicious/home-on-fire, issues 11, 12 and 13):
 * <ul>
 * <li>Fire OS opens many of its settings pages, and its app shop, by way of Amazon's home;</li>
 * <li>so do the Apps button on the remote, and the Input button of a TV with Fire TV built in;</li>
 * <li>Amazon's home speaks up a second time about a second later, when Vesper is long in front.</li>
 * </ul>
 * On our own Fire TV Stick 4K Max (Fire OS 8.1, 25 December) Home from apps and films, Home twice, the settings pages
 * opened from Vesper, the remote's own buttons and a restart all ended where they should. An Input button wasn't there to try.
 *
 * <p>The way to Amazon's home: Home, and Home again as soon as Vesper is there, however long that took. Once you're on
 * it, it stays while you go through its own screens. Another app's screen in between, and Home is Vesper's again.
 *
 * <p>Plain Java, no Android classes, so the tests drive it with a pretend clock. All times are uptime, in ms.
 */
final class FireHome {
    static final String LAUNCHER = "com.amazon.tv.launcher";
    /** Amazon's app shop. The remote's Apps button opens it first, and it hands over to Amazon's home. */
    static final String SHOP = "com.amazon.venezia";
    /** Amazon's own screens, as opposed to its apps (Prime Video, Music): its home, settings, inputs, quick panel. */
    private static final String AMAZON_SCREENS = "com.amazon.tv.";

    /** Amazon's home this soon after something else that opens it, or after the last time it came up, isn't a new press. */
    static final long SOON_MS = 3000;
    /** And this soon after OK or Back on one of Amazon's own screens, that button brought it. */
    static final long MOVE_MS = 2000;
    /** How long Vesper may take to get on screen, on the slowest TV, and still be the one that was put over Amazon's home. */
    static final long WAY_MS = 30_000;

    private static final long NEVER = Long.MIN_VALUE / 2; // not 0: the clock starts there when the TV does
    private static final int BACK = 4, OK = 23, ENTER = 66, TV_INPUT = 178; // KeyEvent's codes

    private static volatile long otherAt = NEVER; // something else than Home was about to open Amazon's home
    private static volatile long sentAt = NEVER;  // Vesper was put over Amazon's home, and isn't on screen yet
    private static volatile long thereAt = NEVER; // when it got there
    private long movedAt = NEVER;                 // OK or Back
    private long cameAt = NEVER;                  // when Amazon's home last came up

    /** Vesper itself opens {@code what}: an app, or a page of the TV's settings by its action. */
    static void opening(String what, long now) {
        if (SHOP.equals(what) || Apps.ownPage(what)) otherAt = now;
    }

    /** A button that isn't Home: this service sees all of those, or none with the fix for holding Volume. */
    void button(int code, long now) {
        if (code == TV_INPUT) otherAt = now;
        else if (code == OK || code == ENTER || code == BACK) movedAt = now;
    }

    /** Any window of any app came up: the shop's may be the Apps button, on its way to Amazon's home. */
    void window(String pkg, long now) {
        if (SHOP.equals(pkg)) otherAt = now;
    }

    /** Vesper's Home is on screen: when it's the one that went over Amazon's home, the time for Home again starts here. */
    static void vesperUp(long now) {
        if (now - sentAt < WAY_MS) thereAt = now;
        sentAt = NEVER;
    }

    /** It isn't on its way any more: it couldn't start, or another app came up first. Its next time on screen is its own. */
    static void offItsWay() {
        sentAt = NEVER;
    }

    /**
     * Amazon's home came up. Null: Vesper goes over it. Else why not, in a word for the TV's own log: "late" (Vesper is in
     * front already), "other" (something else opened it), "again" (Home a second time), "inside" (from Amazon's own screens).
     *
     * @param vesperUp whether Vesper's Home is in front all the same
     * @param before   the app that was in front until now
     */
    String leave(boolean vesperUp, String before, long now) {
        if (vesperUp) return "late";
        String why = now - otherAt < SOON_MS ? "other"
                : now - Math.max(cameAt, thereAt) < SOON_MS ? "again"
                : now - movedAt < MOVE_MS && itsOwn(before) ? "inside" : null;
        cameAt = now;
        if (why == null) sentAt = now;
        return why;
    }

    /** A screen of Amazon's own from which OK or Back can lead to its home; its shop too. */
    private static boolean itsOwn(String app) {
        return app != null && (app.startsWith(AMAZON_SCREENS) || app.equals(SHOP));
    }
}
