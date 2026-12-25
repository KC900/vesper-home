package com.vesper.home;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.format.DateFormat;
import android.util.Log;
import android.widget.Toast;

import java.util.Calendar;
import java.util.Date;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Sleep timer: at the chosen time the Shield goes to sleep (and the TV turns off with it over
 * HDMI-CEC). A minute before, a short notice appears over whatever is playing. Turn off in Home's quick menu
 * does the same at once.
 *
 * Bedtime (1.8.0, GitHub #8) is the same every night: an hour before, the timer is set by itself, so Home shows it and
 * adding time or cancelling for tonight work as for any timer. A timer you set yourself goes first.
 *
 * A timer for a length (30 minutes, after this film) counts the time that passes, so a TV whose clock is put right
 * keeps its length. One for a time of the day, and Bedtime, follow the clock.
 */
final class Sleep {
    static final String P_AT = "sleep_at", P_MODE = "sleep_mode", P_LABEL = "sleep_label", P_BOOT = "sleep_boot";
    /** The boot the timer was set in (Android's boot counter) and the uptime then: a reboot drops alarms. */
    static final String P_BOOTS = "sleep_boots", P_UP = "sleep_up";
    /** When the timer ends in uptime, as it was when it was set. */
    static final String P_END = "sleep_end";
    /** Where the timer's end goes in its label: it's written when it's read, as the clock can change in between. */
    static final String END = "{end}";
    static final String WARN = "com.vesper.home.SLEEP_WARN", NOW = "com.vesper.home.SLEEP_NOW", BEDTIME = "com.vesper.home.SLEEP_BEDTIME";
    /** Bedtime in minutes of the day, for this TV (off without one); until when tonight's is off (cancelled, or been). */
    static final String P_BEDTIME = "bedtime", P_SKIP = "sleep_skip";
    /** The timer's mode when Bedtime set it. */
    static final int MODE_BEDTIME = -2;
    /** How long before Bedtime its timer is set, and shows on Home. */
    static final long LEAD_MS = 60 * 60_000L;
    /** A timer that gets its turn later than this does nothing: the TV slept through it, or its clock was wrong. */
    static final long LATE_MS = 15 * 60_000L;

    private Sleep() {}

    private static long bootEpochMs() { return System.currentTimeMillis() - SystemClock.elapsedRealtime(); }

    /** When the timer ends, on the TV's clock as it is now; 0 without one. */
    static long at(Context c) {
        android.content.SharedPreferences p = U.prefs(c);
        long at = p.getLong(P_AT, 0);
        if (at <= 0) return 0;
        // Android drops AlarmManager alarms on reboot: clear stale state instead of showing a phantom chip.
        if (rebootedSinceSet(c)) {
            cancel(c);
            return 0;
        }
        long end = p.getLong(P_END, 0); // none on a timer an older version set
        if (end <= 0 || !lasts(p.getInt(P_MODE, 0))) return at;
        long now = System.currentTimeMillis() + end - SystemClock.elapsedRealtime();
        return Math.abs(now - at) < 2_000L ? at : now; // the same moment, read from two clocks
    }

    /** A timer for a length of time, by its mode: minutes, or after the film. */
    private static boolean lasts(int mode) { return mode > 1 || mode == -1; }

    private static int bootCount(Context c) {
        try {
            return Settings.Global.getInt(c.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
        } catch (Throwable t) {
            return -1;
        }
    }

    /** A reboot happened since the timer was set. Uses the boot counter and uptime, never the wall clock: a clock
     *  that is corrected after boot (network time) must not cancel a running timer. */
    private static boolean rebootedSinceSet(Context c) {
        android.content.SharedPreferences p = U.prefs(c);
        int boots = p.getInt(P_BOOTS, -1), now = bootCount(c);
        if (boots >= 0 && now >= 0) return boots != now;
        long up = p.getLong(P_UP, -1);
        if (up >= 0) return SystemClock.elapsedRealtime() < up;
        long boot = p.getLong(P_BOOT, 0); // a timer set by an older version
        return boot > 0 && Math.abs(bootEpochMs() - boot) > 10 * 60_000L;
    }

    /**
     * Whether a timer runs: until its signal came (that clears it), so also in the minutes after its time while the
     * signal can still be on its way, up to where it would do nothing ({@link #due}). Android 12 and 13 with Alarms &
     * reminders switched off have only the alarm within ten minutes (GitHub #8): turning Bedtime off just after its
     * time then still cancels it, Home coming up doesn't put Bedtime's timer in its place, and the moon stays until
     * it's done (Codex's 1.8.1 review).
     */
    static boolean active(Context c) { return pending(at(c), System.currentTimeMillis()); }

    /** A timer for {@code at} that's still to come at {@code now}: before its time, or late but not too late. */
    static boolean pending(long at, long now) { return at > 0 && now - at < LATE_MS; }

    /** 0 = off, 30/60/90 = minutes, -1 = after the film in Continue watching, -2 = Bedtime's, 1 = at a set time. */
    static int mode(Context c) { return active(c) ? U.prefs(c).getInt(P_MODE, 0) : 0; }

    static String label(Context c) { return U.prefs(c).getString(P_LABEL, "").replace(END, clock(c, at(c))); }

    /** "done by 23:10", for a film that takes {@code ms} from now, on the clock you chose (Home and Details say it). */
    static String doneBy(Context c, long ms) {
        return Tr.s(R.string.hm_done_by, clock(c, System.currentTimeMillis() + ms));
    }

    static String clock(Context c, long ms) {
        Date d = new Date(ms);
        return U.prefs(c).getBoolean(U.P_CLOCK_24H, true) ? DateFormat.format("HH:mm", d).toString()
                : DateFormat.getTimeFormat(c).format(d);
    }

    /** A timer for {@code minutes} from now, with its length and end as the label. */
    static void start(Context c, int minutes) {
        set(c, minutes, System.currentTimeMillis() + minutes * 60_000L, SettingsActivity.dot(Tr.s(R.string.unit_minutes, minutes), END));
    }

    /** A timer for a time of the day, once. */
    static void startAt(Context c, long at) { set(c, 1, at, Tr.s(R.string.hm_sleep_until, END)); }

    /** The {@code n} half hours after {@code now} on this TV's clock; not one that's only minutes away. */
    static long[] halfHours(long now, int n, TimeZone tz) {
        Calendar k = Calendar.getInstance(tz);
        k.setTimeInMillis(now);
        k.set(Calendar.MINUTE, 0);
        k.set(Calendar.SECOND, 0);
        k.set(Calendar.MILLISECOND, 0);
        while (k.getTimeInMillis() < now + 5 * 60_000L) k.add(Calendar.MINUTE, 30);
        long[] at = new long[n];
        for (int i = 0; i < n; i++, k.add(Calendar.MINUTE, 30)) at[i] = k.getTimeInMillis();
        return at;
    }

    /** The next time it's {@code minute} o'clock (minutes of the day) after {@code now}, and after {@code skip}. */
    static long next(long now, int minute, long skip, TimeZone tz) {
        Calendar k = Calendar.getInstance(tz);
        k.setTimeInMillis(now);
        if (skip > now + 24 * 60 * 60_000L) skip = 0; // noted while the clock was wrong
        for (int day = 0; ; day++) {
            if (day > 0) k.add(Calendar.DAY_OF_MONTH, 1);
            k.set(Calendar.HOUR_OF_DAY, minute / 60); // each day again: the night the clock changes can move it
            k.set(Calendar.MINUTE, minute % 60);
            k.set(Calendar.SECOND, 0);
            k.set(Calendar.MILLISECOND, 0);
            if (k.getTimeInMillis() > Math.max(now, skip)) return k.getTimeInMillis();
        }
    }

    /** Bedtime in minutes of the day; -1 when it's off. */
    static int bedtime(Context c) {
        int m = U.prefs(c).getInt(P_BEDTIME, -1);
        return m >= 0 && m < 24 * 60 ? m : -1;
    }

    /** Sets Bedtime, or turns it off (-1). Tonight's timer follows; one you set yourself stays. */
    static void setBedtime(Context c, int minute) {
        boolean its = mode(c) == MODE_BEDTIME;
        U.prefs(c).edit().putInt(P_BEDTIME, minute).remove(P_SKIP).apply();
        if (its) cancel(c);
        arm(c);
    }

    /**
     * Gets Bedtime ready: within the hour before it, the timer itself; earlier, a look again then. Called whenever
     * Vesper comes up (a restart drops alarms, and Home is there right after one) and when a timer is over. The look
     * wakes nothing and may be minutes late.
     */
    static void arm(Context c) {
        int minute = bedtime(c);
        if (minute < 0 || active(c)) return; // a timer that runs goes first; this comes again when it's over
        long now = System.currentTimeMillis();
        long at = next(now, minute, U.prefs(c).getLong(P_SKIP, 0), TimeZone.getDefault());
        if (at - now <= LEAD_MS) {
            set(c, MODE_BEDTIME, at, SettingsActivity.dot(Tr.s(R.string.set_device_bedtime), END));
            return;
        }
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.setWindow(AlarmManager.RTC, at - LEAD_MS, 10 * 60_000L, pending(c, BEDTIME));
    }

    /** You cancelled the timer: Bedtime doesn't put one back within the hour. */
    static void stop(Context c) { done(c, skipUntil(System.currentTimeMillis(), at(c), mode(c))); }

    /** Until when Bedtime is off after a timer for {@code at} was cancelled: the coming hour, and its own timer with the time you added. */
    static long skipUntil(long now, long at, int mode) {
        return mode == MODE_BEDTIME ? Math.max(at, now + LEAD_MS) : now + LEAD_MS;
    }

    /** The timer is over: gone, with Bedtime up to {@code until}, and the next night's ready. */
    static void done(Context c, long until) {
        U.prefs(c).edit().putLong(P_SKIP, until).apply();
        cancel(c);
        arm(c);
    }

    /** Whether a signal comes before its time: it's an older timer's, sent just before you changed or replaced it. */
    static boolean early(long at, long now) { return at - now > 5_000L; }

    /**
     * The TV's clock or time zone changed. Bedtime's own timer is set again when it stood for another zone's time, or
     * when it's now more than its hour away because the clock went back; the next look too. A timer for a length of
     * time keeps that length by itself.
     */
    static void clockChanged(Context c, boolean zone) {
        if (mode(c) == MODE_BEDTIME) {
            long left = at(c) - System.currentTimeMillis(), was = U.prefs(c).getLong(P_END, 0) - SystemClock.elapsedRealtime();
            if (zone || left > LEAD_MS && left > was + 60_000L) cancel(c); // not for time you added, nor a few seconds
        }
        arm(c);
    }

    /** Whether a timer for {@code at} still turns off now: not long after, and not a TV that's off already. */
    static boolean due(long at, long now, boolean screenOn) { return screenOn && now - at < LATE_MS; }

    static boolean screenOn(Context c) {
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        return pm == null || pm.isInteractive();
    }

    /** Whether this TV can be put to sleep from Vesper; the quick menu leaves out what can't work. */
    static boolean possible(Context c) {
        return possible(HomeButtonService.canTurnOff(), Settings.Global.getInt(c.getContentResolver(), Settings.Global.ADB_ENABLED, 0) == 1,
                SettingsActivity.isFireTv(Build.MANUFACTURER, c.getPackageManager().hasSystemFeature("amazon.hardware.fire_tv")));
    }

    /** By the Home button service, or by debugging; a Fire TV's debugging answers a computer, never the TV itself. */
    static boolean possible(boolean service, boolean debugging, boolean fireTv) {
        return service || debugging && !fireTv;
    }

    /**
     * Puts the device, and the TV with it, to sleep: through local debugging, as the timer always did, or else through
     * the Home button service (1.8.0). Where the service can do it, debugging that isn't allowed yet isn't asked for.
     * A line on screen when neither works. {@code done} runs last.
     */
    static void now(Context context, final Runnable done) {
        final Context c = context.getApplicationContext();
        U.ADB.execute(() -> {
            try {
                if (AdbLocal.exec(c, "input keyevent KEYCODE_SLEEP", !HomeButtonService.canTurnOff()) != null) return;
                Log.i("VesperSleep", "no local debugging (" + AdbLocal.state + ")");
                if (HomeButtonService.turnOff()) return;
                U.MAIN.post(() -> Toast.makeText(c, Tr.s(R.string.sl_cant), Toast.LENGTH_LONG).show());
            } finally {
                if (done != null) done.run();
            }
        });
    }

    static void set(Context c, int mode, long atMs, String label) {
        U.prefs(c).edit().putLong(P_AT, atMs).putInt(P_MODE, mode).putString(P_LABEL, label)
                .putInt(P_BOOTS, bootCount(c)).putLong(P_UP, SystemClock.elapsedRealtime())
                .putLong(P_END, SystemClock.elapsedRealtime() + atMs - System.currentTimeMillis()).remove(P_BOOT).apply();
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        boolean lasts = lasts(mode);
        int clock = lasts ? AlarmManager.ELAPSED_REALTIME_WAKEUP : AlarmManager.RTC_WAKEUP;
        long end = lasts ? U.prefs(c).getLong(P_END, 0) : atMs;
        exact(c, am, clock, end, NOW);
        if (atMs - 60_000L > System.currentTimeMillis() + 5_000L) exact(c, am, clock, end - 60_000L, WARN);
        else drop(c, am, WARN);
    }

    static void cancel(Context c) {
        U.prefs(c).edit().remove(P_AT).remove(P_MODE).remove(P_LABEL).remove(P_BOOT).remove(P_BOOTS).remove(P_UP).remove(P_END).apply();
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        drop(c, am, NOW);
        drop(c, am, WARN);
    }

    /** The exact alarms of Android 12 and later, by action; see {@link #exact}. */
    private static final Map<String, AlarmManager.OnAlarmListener> ON_TIME = new ConcurrentHashMap<>();

    /**
     * An alarm at {@code at}, on time. Android 12 and later give an app that only with Alarms & reminders; without, a
     * timer could go off late by three quarters of its length (42 s became 74 in the emulator, 16 Dec; 30 minutes could
     * become 52). Android 12 and 13 give it when asked, and Vesper asks there (1.8.2, GitHub #8), unless you switch it
     * off. Android 14 and later keep it off unless you allow it by hand; a listener is still on time there, as long as
     * Vesper runs, and behind it, for when it doesn't, an alarm asked for within ten minutes, which Android can still
     * put off. Android 12 and 13 without Alarms & reminders refuse the listener too (1.8.0 crashed there): then that
     * alarm alone, about ten minutes late, or more while the TV saves power. {@code clock}: what {@code at} counts, the
     * TV's clock or the time that passes.
     */
    private static void exact(Context context, final AlarmManager am, int clock, long at, final String action) {
        final Context c = context.getApplicationContext();
        drop(c, am, action);
        try {
            am.setExactAndAllowWhileIdle(clock, at, pending(c, action));
            return;
        } catch (SecurityException noExactAlarms) {
            am.setWindow(clock, at + 10_000L, 10 * 60_000L, pending(c, action)); // not together with the listener
        }
        AlarmManager.OnAlarmListener onTime = new AlarmManager.OnAlarmListener() {
            @Override public void onAlarm() {
                if (ON_TIME.get(action) != this) return; // an older timer's, on its way when you changed it: the new alarms stay
                drop(c, am, action); // the late one isn't needed any more
                c.sendBroadcast(new Intent(c, SleepReceiver.class).setAction(action));
            }
        };
        ON_TIME.put(action, onTime);
        try {
            am.setExact(clock, at, action, onTime, U.MAIN);
        } catch (SecurityException noListenerEither) {
            ON_TIME.remove(action, onTime); // 12 and 13, Alarms & reminders off: only the alarm within ten minutes
        }
    }

    private static void drop(Context c, AlarmManager am, String action) {
        am.cancel(pending(c, action));
        AlarmManager.OnAlarmListener onTime = ON_TIME.remove(action);
        if (onTime != null) am.cancel(onTime);
    }

    private static PendingIntent pending(Context c, String action) {
        Intent i = new Intent(c, SleepReceiver.class).setAction(action);
        return PendingIntent.getBroadcast(c, action.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
