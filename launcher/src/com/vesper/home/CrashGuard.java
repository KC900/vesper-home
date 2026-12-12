package com.vesper.home;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.LongSupplier;

/**
 * A safety net for the Home screen (1.6.0-beta.5). Vesper is the TV's home screen, so a version whose Home stops
 * every time it starts would leave the TV with nothing to come back to. When Home stops {@link #LIMIT} times within
 * {@link #WINDOW_MS}, the next start shows {@link SafeActivity} instead: a plain screen with the TV's apps,
 * Android's settings, Vesper's settings and "Try Vesper again". "Try Vesper again" is one try: one more stop within
 * the window brings the plain screen back. Another build of Vesper (an update) starts Home normally by itself.
 *
 * Only the times of those stops (counted from the TV's start, so a clock that's set or reset doesn't change them,
 * with Android's count of the TV's starts; on a TV without that count, stops are never added up, so the plain screen
 * only comes from a hold over ADB there), the version, and where the last one happened (the kind of fault and the place in
 * Vesper's code, never its message) are kept, in one small file on the TV. Nothing is sent anywhere: the plain
 * screen shows that last line so it can go into a bug report by hand.
 * Not seen from here: a freeze (ANR) and a crash in native code, neither of which reaches this handler.
 */
final class CrashGuard {
    private CrashGuard() {}

    /** Android's count of the TV's starts couldn't be read: stops from different processes are never added up. */
    static final long UNKNOWN_BOOT = -1;

    /** This many stops of Home... */
    static final int LIMIT = 3;
    /** ...this close together, and Home is held back. A stop a day never adds up. */
    static final long WINDOW_MS = 5 * 60_000L;

    private static final String FILE = "crash_guard";
    private static final String OURS = "com.vesper.home.";
    private static final String HOME = OURS + "HomeActivity", SAFE = OURS + "SafeActivity";
    /** The longest "where it happened" line that's kept. */
    static final int NOTE_MAX = 120;

    /**
     * The Home that's starting or in front (null: none): an uncaught error on any thread counts as Home's. Kept per
     * copy of Home, so an old copy closing after a new one came up doesn't clear it (1.6.0-beta.8: found on the
     * Shield, where the old copy's onStop ran after the new copy's onResume).
     */
    private static final java.util.concurrent.atomic.AtomicReference<Object> homeUp = new java.util.concurrent.atomic.AtomicReference<>();
    /**
     * The plain screen that's starting or in front (null: none): an uncaught error on any thread is the plain
     * screen's, even one that only Android's own drawing code shows in its trace (1.6.0-beta.7). Cleared when it's
     * paused, so a fault in Vesper settings opened from it isn't. Per copy, like {@link #homeUp}.
     */
    private static final java.util.concurrent.atomic.AtomicReference<Object> safeUp = new java.util.concurrent.atomic.AtomicReference<>();
    private static boolean installed;

    /**
     * What's kept between starts: when Home last stopped (oldest first, at most {@link #LIMIT}), in milliseconds since
     * the TV started ({@code SystemClock.elapsedRealtime}) together with which start that was ({@link #boot}), the
     * version Home is held back for (0: not held) and where the last stop happened ("" when unknown). Plain Java,
     * for the host checks.
     */
    static final class Tally {
        static final Tally EMPTY = new Tally(new long[0], 0, 0, "");
        final long[] times;
        final int heldVersion;
        /** Which start of the TV {@link #times} were counted in: times from another start are never compared. */
        final long boot;
        final String note;

        Tally(long[] times, int heldVersion, long boot, String note) {
            this.times = times;
            this.heldVersion = heldVersion;
            this.boot = boot;
            this.note = tidy(note);
        }

        /**
         * "2 heldVersion boot time time time", then optionally a second line with the note; anything else (the
         * wall-clock "1" files of 1.6.0-beta.5 and beta.6, or a damaged file) is an empty tally.
         */
        static Tally parse(String text) {
            if (text == null) return EMPTY;
            String first = text.trim(), note = "";
            int nl = first.indexOf('\n');
            if (nl >= 0) {
                note = first.substring(nl + 1);
                first = first.substring(0, nl);
            }
            String[] p = first.trim().split("\\s+");
            if (p.length < 3 || !"2".equals(p[0])) return EMPTY;
            try {
                int held = Integer.parseInt(p[1]);
                long boot = Long.parseLong(p[2]);
                int n = Math.min(LIMIT, p.length - 3);
                long[] t = new long[n];
                for (int i = 0; i < n; i++) {
                    t[i] = Long.parseLong(p[p.length - n + i]); // the newest ones
                    if (t[i] < 0) return EMPTY;
                }
                return held < 0 || boot < UNKNOWN_BOOT ? EMPTY : new Tally(t, held, boot, note);
            } catch (NumberFormatException e) {
                return EMPTY;
            }
        }

        String format() {
            StringBuilder b = new StringBuilder("2 ").append(heldVersion).append(' ').append(boot);
            for (long t : times) b.append(' ').append(t);
            if (!note.isEmpty()) b.append('\n').append(note);
            return b.toString();
        }

        /** A stop in the same start of the TV as the ones kept (the host checks' shorthand). */
        Tally afterCrash(long now, int version) {
            return afterCrash(now, boot, version, "");
        }

        Tally afterCrash(long now, int version, String where) {
            return afterCrash(now, boot, version, where);
        }

        /**
         * Home stopped at {@code now} (since the TV started) in start {@code bootNow} and {@code version}. Earlier
         * stops count only while they're from this same, known start and within the window; one "after" now
         * doesn't. So neither a clock that's set nor a restart of the TV makes old stops look recent (1.6.0-beta.7:
         * Codex's review of beta.6). When the start isn't known ({@link #UNKNOWN_BOOT}), nothing is added up: every
         * stop is a first one (1.6.0-beta.9: guessing the start from the clock could take two starts for one).
         * {@link #LIMIT} of them hold this version back; a hold, once there, stays across restarts. A hold for
         * another version is dropped. {@code where} is this stop's note.
         */
        Tally afterCrash(long now, long bootNow, int version, String where) {
            long[] recent = new long[times.length + 1];
            int n = 0;
            if (bootNow != UNKNOWN_BOOT && bootNow == boot) for (long t : times) if (now - t >= 0 && now - t <= WINDOW_MS) recent[n++] = t;
            recent[n++] = now;
            int from = Math.max(0, n - LIMIT);
            long[] kept = java.util.Arrays.copyOfRange(recent, from, n);
            boolean held = kept.length >= LIMIT || holds(version);
            return new Tally(kept, held ? version : 0, bootNow, where);
        }

        /**
         * "Try Vesper again" at {@code now} in start {@code boot}: the hold is dropped, and Home is one stop within
         * the window away from being held again (so a Home that still stops shows the plain screen after one stop,
         * not {@link #LIMIT}).
         */
        static Tally onProbation(long now, long boot) {
            long[] t = new long[LIMIT - 1];
            java.util.Arrays.fill(t, now);
            return new Tally(t, 0, boot, "");
        }

        static Tally onProbation(long now) {
            return onProbation(now, 0);
        }

        /** Held from {@code now} on in {@code version}, as after {@link #LIMIT} stops. */
        static Tally held(long now, long boot, int version) {
            long[] t = new long[LIMIT];
            java.util.Arrays.fill(t, now);
            return new Tally(t, version, boot, "test over ADB");
        }

        static Tally held(long now, int version) {
            return held(now, 0, version);
        }

        /** Whether Home is held back in {@code version}. A different version (an update) always gets its own try. */
        boolean holds(int version) {
            return heldVersion != 0 && heldVersion == version;
        }
    }

    /** Whether an uncaught error is Home's: Home was starting or in front, or the error came out of Home's own code. */
    static boolean counts(boolean homeUp, Throwable error) {
        return homeUp || fromHome(error);
    }

    /** What an uncaught error means for the tally: nothing, a stop of Home, or a fault of the plain screen. */
    static final int NOBODYS = 0, HOMES = 1, PLAIN_SCREENS = 2;

    /**
     * The plain screen's when it was starting or in front, or the error came out of its own code: that screen must
     * never be the trap, so this comes first. Otherwise Home's as in {@link #counts}.
     */
    static int whose(boolean homeUp, boolean safeUp, Throwable error) {
        if (safeUp || passedThrough(error, SAFE)) return PLAIN_SCREENS;
        return counts(homeUp, error) ? HOMES : NOBODYS;
    }

    /** Whether {@code error} (or what caused it) passed through HomeActivity, such as while it was being created. */
    static boolean fromHome(Throwable error) {
        return passedThrough(error, HOME);
    }

    /** Whether {@code error} (or what caused it) passed through the class {@code cls} or one of its inner classes. */
    static boolean passedThrough(Throwable error, String cls) {
        Throwable e = error;
        for (int depth = 0; e != null && depth < 8; depth++, e = e.getCause()) {
            StackTraceElement[] st = e.getStackTrace();
            if (st == null) continue;
            for (StackTraceElement f : st) {
                String c = f.getClassName();
                if (c != null && (c.equals(cls) || c.startsWith(cls + "$"))) return true;
            }
        }
        return false;
    }

    /**
     * One line for a bug report: the kind of fault and the place in Vesper's code where it surfaced (else where it
     * started), such as "NullPointerException at HomeActivity.buildUi:1234". Never the fault's message: that can
     * hold an address, a title or a name.
     */
    static String where(Throwable error) {
        if (error == null) return "";
        Throwable root = error;
        for (int depth = 0; depth < 8 && root.getCause() != null; depth++) root = root.getCause();
        String kind = root.getClass().getSimpleName();
        if (kind.isEmpty()) kind = root.getClass().getName();
        StackTraceElement[] st = root.getStackTrace();
        if (st == null || st.length == 0) return tidy(kind);
        StackTraceElement at = st[0];
        for (StackTraceElement f : st) {
            if (f.getClassName() != null && f.getClassName().startsWith(OURS)) { at = f; break; }
        }
        String cls = String.valueOf(at.getClassName());
        if (cls.startsWith(OURS)) cls = cls.substring(OURS.length());
        return tidy(kind + " at " + cls + "." + at.getMethodName() + (at.getLineNumber() > 0 ? ":" + at.getLineNumber() : ""));
    }

    /** Plain letters, digits and a few signs on one line, at most {@link #NOTE_MAX} long: safe to keep and to show. */
    static String tidy(String note) {
        if (note == null) return "";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < note.length() && b.length() < NOTE_MAX; i++) {
            char c = note.charAt(i);
            boolean plain = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                    || c == ' ' || c == '.' || c == ':' || c == '$' || c == '_' || c == '<' || c == '>' || c == '-';
            b.append(plain ? c : '?');
        }
        return b.toString().trim();
    }

    /**
     * The handler: notes a stop of Home in {@code file}, then always hands on to {@code next} (Android's own, which
     * shows its message and ends the process). Whatever goes wrong while noting it never gets in the way of that.
     * A fault in the plain screen itself forgets everything instead: that screen must never be the trap, so Home
     * gets its tries back.
     */
    static Thread.UncaughtExceptionHandler handler(final File file, final int version, final long boot,
            final LongSupplier clock, final Thread.UncaughtExceptionHandler next) {
        // One handler per process (install), and a process stops once: when two threads fail together, only the first
        // is noted, and never two at the same time (1.6.0-beta.7: Codex's review of beta.6 saw two stops lost to one).
        final java.util.concurrent.atomic.AtomicBoolean noted = new java.util.concurrent.atomic.AtomicBoolean();
        return (thread, error) -> {
            try {
                if (noted.compareAndSet(false, true)) {
                    int w = whose(homeUp.get() != null, safeUp.get() != null, error);
                    if (w == PLAIN_SCREENS) file.delete();
                    else if (w == HOMES) write(file, read(file).afterCrash(clock.getAsLong(), boot, version, where(error)));
                }
            } catch (Throwable ignored) {
                // never in the way of the crash itself
            }
            if (next != null) next.uncaughtException(thread, error);
        };
    }

    /** Puts the handler in place, once per process (App does, before any screen starts). */
    static synchronized void install(Context c) {
        if (installed) return;
        installed = true;
        Context app = c.getApplicationContext() != null ? c.getApplicationContext() : c;
        Thread.setDefaultUncaughtExceptionHandler(handler(file(app), version(app), bootId(app),
                android.os.SystemClock::elapsedRealtime, Thread.getDefaultUncaughtExceptionHandler()));
    }

    /** A copy of Home says when it's starting or in front (true) and when it's left (false). */
    static void homeUp(Object home, boolean up) {
        mark(homeUp, home, up);
    }

    /** A copy of the plain screen says when it's starting or in front (true) and when it's paused (false). */
    static void safeUp(Object screen, boolean up) {
        mark(safeUp, screen, up);
    }

    /** Up: this copy is the one. Left: only if it still is, so a newer copy that came up meanwhile stays up. */
    static void mark(java.util.concurrent.atomic.AtomicReference<Object> up, Object who, boolean isUp) {
        if (isUp) up.set(who);
        else up.compareAndSet(who, null);
    }

    /** Whether Home is held back in the version that's installed now. Never throws; no file means no. */
    static boolean holds(Context c) {
        try {
            File f = file(c);
            if (!f.isFile()) return false;
            Tally t = read(f);
            if (t.holds(version(c))) return true;
            if (t.heldVersion != 0) f.delete(); // held for another version: this one starts with a clean tally
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    /** "Try Vesper again": one try (see {@link Tally#onProbation}); if that can't be saved, a clean tally. */
    static void release(Context c) {
        try {
            write(file(c), Tally.onProbation(android.os.SystemClock.elapsedRealtime(), bootId(c)));
        } catch (Throwable t) {
            try {
                file(c).delete();
            } catch (Throwable ignored) {}
        }
    }

    /**
     * For testing over ADB (ConfigReceiver: only senders holding android.permission.DUMP, such as the shell): "hold" shows the plain screen from Home's next start,
     * "release" ends that, and "stop" makes Vesper stop once, the way a real fault does (it counts when Home is in
     * front, like any other).
     */
    static void fromAdb(Context c, String what) {
        try {
            if ("hold".equals(what)) {
                write(file(c), Tally.held(android.os.SystemClock.elapsedRealtime(), bootId(c), version(c)));
            } else if ("release".equals(what)) {
                file(c).delete();
            } else if ("stop".equals(what)) {
                new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                    throw new IllegalStateException("crash guard test (adb)");
                });
            }
        } catch (java.io.IOException ignored) {}
    }

    /** Where Home's last stop happened, for the plain screen ("" when unknown). */
    static String lastNote(Context c) {
        try {
            return read(file(c)).note;
        } catch (Throwable t) {
            return "";
        }
    }

    static Tally read(File f) {
        if (f == null || !f.isFile()) return Tally.EMPTY;
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] buf = new byte[512]; // a tally with its note is under 200 bytes
            int n = 0, r;
            while (n < buf.length && (r = in.read(buf, n, buf.length - n)) > 0) n += r;
            return Tally.parse(new String(buf, 0, n, StandardCharsets.US_ASCII));
        } catch (Throwable t) {
            return Tally.EMPTY;
        }
    }

    /**
     * Written whole to a file beside it, then put in its place: a stop part-way through writing leaves the old tally
     * or the new one, never half of one (1.6.0-beta.7). Where that can't be done, written in place as before.
     */
    static void write(File f, Tally t) throws java.io.IOException {
        byte[] bytes = t.format().getBytes(StandardCharsets.US_ASCII);
        File next = new File(f.getPath() + ".new");
        try {
            try (FileOutputStream out = new FileOutputStream(next)) {
                out.write(bytes);
            }
            if (next.renameTo(f)) return;
        } catch (java.io.IOException e) {
            // no room beside it: in place below
        } finally {
            next.delete();
        }
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(bytes);
        }
    }

    private static File file(Context c) {
        return new File(c.getFilesDir(), FILE);
    }

    /** This process's start of the TV, read once: the handler, Try again and the ADB hold all use the same one. */
    private static volatile long processBoot = Long.MIN_VALUE;

    /**
     * Which start of the TV this is: Android's count of starts (API 24+), read once per process. No guess from the
     * clock where it's missing (1.6.0-beta.9: Codex's review of beta.8): a TV that starts at the same wrong time each
     * time would take two starts for one and add up their stops. {@link #UNKNOWN_BOOT} then, and nothing adds up.
     */
    static long bootId(Context c) {
        long b = processBoot;
        if (b == Long.MIN_VALUE) {
            b = bootCount(() -> android.provider.Settings.Global.getInt(c.getContentResolver(), android.provider.Settings.Global.BOOT_COUNT, -1));
            processBoot = b;
        }
        return b;
    }

    /** What {@code lookup} says is the count of starts, or {@link #UNKNOWN_BOOT} when it's missing, negative or fails. */
    static long bootCount(java.util.concurrent.Callable<Integer> lookup) {
        try {
            Integer n = lookup.call();
            return n != null && n >= 0 ? n : UNKNOWN_BOOT;
        } catch (Throwable t) {
            return UNKNOWN_BOOT;
        }
    }

    @SuppressWarnings("deprecation") // versionCode: the long one needs API 28, and Vesper's fits an int
    private static int version(Context c) {
        return versionOf(() -> {
            android.content.pm.PackageInfo p = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return buildKey(p.versionCode, p.versionName);
        });
    }

    /**
     * This build: its number and its name together (1.6.0-beta.11). Test builds past beta.9 share one number (see
     * build.sh), and an update from one to the next must still end a hold (Codex's beta.10 review). Never negative,
     * so the hold file reads it back; a 0 becomes 1 in {@link #versionOf}.
     */
    static int buildKey(int code, String name) {
        return (31 * code + (name == null ? 0 : name.hashCode())) & Integer.MAX_VALUE;
    }

    /** The installed version {@code lookup} reads, or 1 when it's 0 or can't be read (never 0: 0 means "not held"). */
    static int versionOf(java.util.concurrent.Callable<Integer> lookup) {
        try {
            Integer v = lookup.call();
            return v != null && v != 0 ? v : 1;
        } catch (Throwable t) {
            return 1;
        }
    }
}
