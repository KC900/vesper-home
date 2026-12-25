package com.vesper.home;

/**
 * Holding Volume up or down where Android loses the key's repeats (1.9.0, GitHub #19 and #5).
 *
 * <p>The Vesper Home button service asks Android for every key (it has to, for the Home key and the button jobs).
 * On some TVs (a Xiaomi on Android 11, Hisense on Android 12) the repeats of a held key are lost on that path: the
 * volume moves one step and stops, however long the key is held. Android can't tell us in advance which TVs do this,
 * so the service watches the volume and steps it itself only when the TV has shown it: the press moved the volume
 * one step, and well after Android's repeats should have started, it hasn't moved again while the key is still held.
 *
 * <p>It never starts where Android repeats the key (a repeat seen here, or the volume moving on by itself). Once
 * stepping, each of its steps must move the volume exactly as far as the TV's own step did, from where its last one
 * left it; anything else (the TV moving it too, a step that did nothing, a volume that became fixed) stops it. It also
 * stops at the end of the scale, on the key's release, on any other key, with the screen off, before it would move the
 * volume further than {@link #mostMove} on its own, and after {@link #LONGEST_MS} (Codex, 21 Dec: a release that never
 * reaches the service must not run the volume to the top; its second look: counted in volume, not in steps, so a TV
 * whose steps are 2 can't go twice as far). It never takes a key: every event still goes on to Android as before.
 *
 * <p>It can only help where the service gets the volume keys. On Android 14's own TV build it doesn't (tried on a pretend
 * TV, 23 Dec 2026): while any service asks for the keys, Android itself gives a volume key to the sound, once, without
 * repeats, and never tells the service. Holding then moves one step, nothing here runs, and the log has no line.
 *
 * <p>Plain Java, no Android classes, so the tests drive it with a pretend volume and clock.
 */
final class VolumeHold {
    /** The TV's music volume (what the volume keys change on a TV). */
    interface Audio {
        int volume();
        int max();
        /** True where the app can't change it (a TV that sends the volume to the amplifier over HDMI, say). */
        boolean fixed();
        /** One step up (+1) or down (-1), with the TV's volume bar. */
        void step(int dir);
        /** Once for every press of a volume key: why Vesper stepped no further, or never began (1.9.2, the TV's log). */
        void ended(String line);
    }

    interface Clock {
        long now();
        void after(Runnable r, long ms);
        void cancel(Runnable r);
    }

    static final int VOLUME_UP = 24, VOLUME_DOWN = 25; // KeyEvent.KEYCODE_VOLUME_UP and _DOWN
    /** Never further than this from the press: a release that never reached the service stops here. */
    static final long LONGEST_MS = 3000;
    /** After Android's repeats would have started: the TV has had time to show it repeats (at least a few steps). */
    static final long REPEATS_SHOWN_MS = 400;

    /** The most one hold may move the volume on its own: a fifth of the scale, at least 3 (20 of 0-100, 3 of 0-15). */
    static int mostMove(int max) {
        return Math.max(3, max / 5);
    }

    private final Audio audio;
    private final Clock clock;
    private final long timeout, delay;

    /** +1 or -1 while a volume key is held (its release not seen yet), else 0. */
    private int dir;
    private long downAt;
    /** The volume before the press, after the TV's own first step, and where our own last step left it. */
    private int before, first, left;
    /** For the line in the log: the volume as last read, and how many steps of its own landed. */
    private int seen, steps;
    /** How far the TV's own step moved it. */
    private int size;
    private boolean stepping;
    private java.util.function.BooleanSupplier awake = () -> true;

    /** {@code repeatTimeout} and {@code repeatDelay}: Android's own key repeat times on this TV. */
    VolumeHold(Audio audio, Clock clock, long repeatTimeout, long repeatDelay) {
        this.audio = audio;
        this.clock = clock;
        this.timeout = Math.max(100, repeatTimeout);
        this.delay = Math.max(20, repeatDelay);
    }

    /** Whether it's stepping the volume itself now (for the log and the tests). */
    boolean stepping() { return stepping; }

    /**
     * Every key event the service sees, before it goes on to Android ({@code awake}: whether the screen is on, asked
     * only when a hold starts and at each step). Reads the volume at a press, before the TV's own step.
     */
    void key(int keyCode, boolean down, int repeat, java.util.function.BooleanSupplier awake) {
        int d = keyCode == VOLUME_UP ? 1 : keyCode == VOLUME_DOWN ? -1 : 0;
        if (d == 0) {
            if (down) stop("another button, " + keyCode); // the hold is over
            return;
        }
        if (!down) {
            if (d == dir) stop("released");
            return;
        }
        if (repeat > 0 || d == dir) { // Android repeats the key here (or the remote does): nothing to do
            stop(repeat > 0 ? "Android repeats the key here, repeat " + repeat : "pressed again without a release");
            return;
        }
        stop("the other volume button"); // a new press: whatever came before is over
        downAt = clock.now();
        before = first = seen = -1;
        steps = 0;
        boolean fixed = audio.fixed();
        if (fixed || !awake.getAsBoolean()) {
            tell(d, fixed ? "an app can't change the volume here" : "the screen is off");
            return;
        }
        this.awake = awake;
        before = seen = audio.volume();
        dir = d;
        clock.after(firstLook, Math.max(50, timeout * 6 / 10)); // the TV's own step is in; its repeats aren't yet
    }

    /** Stops stepping and forgets the hold: the service's own call, with the screen going off or the service going. */
    void stop() {
        stop("the screen went off, or the service stopped");
    }

    /** The same, and if a key was held, {@code why} goes in the TV's log. */
    private void stop(String why) {
        int held = dir;
        dir = 0;
        stepping = false;
        clock.cancel(firstLook);
        clock.cancel(secondLook);
        clock.cancel(stepAgain);
        if (held != 0) tell(held, why);
    }

    /**
     * One line for each press of a volume key (1.9.2; on the TVs of #5 and #19 a held key still moves one step, and
     * nothing said why): the reason, how long after the press, the volume before it, at the first look and as last
     * read ("?" where it wasn't read), and Vesper's own steps. Only the log, and never at the cost of the key.
     */
    private void tell(int d, String why) {
        try {
            audio.ended("held volume " + (d > 0 ? "up" : "down") + ": " + why + " (" + (clock.now() - downAt) + " ms, volume "
                    + (before < 0 ? "?" : before) + " > " + (first < 0 ? "?" : first) + " > " + (seen < 0 ? "?" : seen)
                    + " of " + audio.max() + ", own steps " + steps + ")");
        } catch (Throwable ignored) {}
    }

    private final Runnable firstLook = () -> safely(this::lookFirst);
    private final Runnable secondLook = () -> safely(this::lookAgain);
    private final Runnable stepAgain = () -> safely(this::stepOnce);

    /** A volume that can't be read or changed (a TV mid-restart, say) ends the hold, never the app. */
    private void safely(Runnable r) {
        try {
            r.run();
        } catch (Throwable t) {
            stop("the volume couldn't be read or changed, " + t.getClass().getSimpleName());
        }
    }

    private void lookFirst() {
        if (dir == 0) return;
        first = audio.volume();
        seen = first;
        if ((first - before) * dir <= 0) { // no step this way: the keys move another volume here, or it's at the end
            stop(first != before ? "the volume went the other way" : atEnd(first) ? "at the end" : "the TV's own step isn't in yet");
            return;
        }
        size = Math.abs(first - before);
        clock.after(secondLook, timeout + REPEATS_SHOWN_MS - timeout * 6 / 10);
    }

    private void lookAgain() {
        if (dir == 0) return;
        int now = audio.volume();
        seen = now;
        if (now != first || atEnd(now)) { // Android repeats here (it moved on), someone else moved it, or nowhere to go
            stop(now != first ? "the volume moved on by itself" : "at the end");
            return;
        }
        stepping = true;
        left = now;
        stepOnce();
    }

    private void stepOnce() {
        if (dir == 0 || !stepping) return;
        if (clock.now() - downAt > LONGEST_MS || audio.fixed() || !awake.getAsBoolean()) {
            stop(clock.now() - downAt > LONGEST_MS ? "held as long as Vesper steps" : audio.fixed() ? "an app can't change the volume any more"
                    : "the screen is off");
            return;
        }
        int now = audio.volume();
        seen = now;
        if (now != left || atEnd(now)) { // moved by something else (Android after all, another app), or at the end
            stop(now != left ? "something else moved the volume" : "at the end");
            return;
        }
        if (Math.abs(now - first) + size > mostMove(audio.max())) { // one more step would go past a fifth of the scale
            stop("as far as Vesper steps");
            return;
        }
        audio.step(dir);
        left = audio.volume();
        seen = left;
        if (left - now != dir * size) { // did nothing, or more than the TV's own step (it moved too): stop
            stop(left == now ? "its own step did nothing" : "its own step moved it " + Math.abs(left - now) + ", not " + size);
            return;
        }
        steps++;
        clock.after(stepAgain, delay);
    }

    private boolean atEnd(int v) {
        return dir > 0 ? v >= audio.max() : v <= 0;
    }
}
