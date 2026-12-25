package com.vesper.home;

/**
 * The film or series on its way to a player (1.9.2). Some are looked up first, which can take seconds. Meanwhile only
 * the last Open counts, and Back, Home, another title or leaving the screen calls it off ({@link #drop}): a player
 * never comes up over what you went on to. Used on the main thread only. Plain Java, so the tests drive it with a
 * pretend clock.
 */
final class Opening {
    interface Time {
        /** On the main thread, after {@code ms}. */
        void later(Runnable r, long ms);
        /** Off the main thread. */
        void aside(Runnable r);
    }

    interface Lookup { String find() throws Throwable; }

    interface Open { void with(String found); }

    private final Time time;
    private int asks;
    private String waiting;

    Opening(Time time) { this.time = time; }

    /** Something else opens, or nothing at all: a lookup still under way opens nothing any more. */
    void drop() {
        asks++;
        waiting = null;
    }

    /** {@code what} is being looked up already: a second OK on it doesn't start over. */
    boolean waitsFor(String what) { return what.equals(waiting); }

    /**
     * Looks {@code what} up, then opens it once: with what was found, or with null when that failed or took longer than
     * {@code mostMs} (0: however long it takes). {@code say} runs after {@code sayMs}, if it's still under way then.
     */
    void after(String what, Lookup lookup, Runnable say, long sayMs, long mostMs, Open open) {
        drop();
        waiting = what;
        final int ask = asks;
        time.later(() -> { if (ask == asks) say.run(); }, sayMs);
        if (mostMs > 0) time.later(() -> open(ask, null, open), mostMs);
        time.aside(() -> {
            String found = null;
            try {
                found = lookup.find();
            } catch (Throwable ignored) {
                // opened with what's known
            }
            final String f = found;
            time.later(() -> open(ask, f, open), 0);
        });
    }

    private void open(int ask, String found, Open open) {
        if (ask != asks) return; // called off, overtaken, or open already
        drop();
        open.with(found);
    }
}
