package com.vesper.home;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.format.DateFormat;

import java.util.Date;

/**
 * Sleep timer: at the chosen time the Shield goes to sleep (and the TV turns off with it over
 * HDMI-CEC). A minute before, a short notice appears over whatever is playing.
 */
final class Sleep {
    static final String P_AT = "sleep_at", P_MODE = "sleep_mode", P_LABEL = "sleep_label", P_BOOT = "sleep_boot";
    /** The boot the timer was set in (Android's boot counter) and the uptime then: a reboot drops alarms. */
    static final String P_BOOTS = "sleep_boots", P_UP = "sleep_up";
    static final String WARN = "com.vesper.home.SLEEP_WARN", NOW = "com.vesper.home.SLEEP_NOW";

    private Sleep() {}

    private static long bootEpochMs() { return System.currentTimeMillis() - SystemClock.elapsedRealtime(); }

    static long at(Context c) {
        long at = U.prefs(c).getLong(P_AT, 0);
        if (at <= 0) return 0;
        // Android drops AlarmManager alarms on reboot: clear stale state instead of showing a phantom chip.
        if (rebootedSinceSet(c)) {
            cancel(c);
            return 0;
        }
        return at;
    }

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

    static boolean active(Context c) { return at(c) > System.currentTimeMillis(); }

    /** 0 = off, 30/60/90 = minutes, -1 = after the film in Continue watching. */
    static int mode(Context c) { return active(c) ? U.prefs(c).getInt(P_MODE, 0) : 0; }

    static String label(Context c) { return U.prefs(c).getString(P_LABEL, ""); }

    static String clock(Context c, long ms) {
        Date d = new Date(ms);
        return U.prefs(c).getBoolean(U.P_CLOCK_24H, true) ? DateFormat.format("HH:mm", d).toString()
                : DateFormat.getTimeFormat(c).format(d);
    }

    static void set(Context c, int mode, long atMs, String label) {
        U.prefs(c).edit().putLong(P_AT, atMs).putInt(P_MODE, mode).putString(P_LABEL, label)
                .putInt(P_BOOTS, bootCount(c)).putLong(P_UP, SystemClock.elapsedRealtime()).remove(P_BOOT).apply();
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        exact(am, atMs, pending(c, NOW));
        if (atMs - 60_000L > System.currentTimeMillis() + 5_000L) exact(am, atMs - 60_000L, pending(c, WARN));
        else am.cancel(pending(c, WARN));
    }

    static void cancel(Context c) {
        U.prefs(c).edit().remove(P_AT).remove(P_MODE).remove(P_LABEL).remove(P_BOOT).remove(P_BOOTS).remove(P_UP).apply();
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        am.cancel(pending(c, NOW));
        am.cancel(pending(c, WARN));
    }

    private static void exact(AlarmManager am, long at, PendingIntent pi) {
        try {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        } catch (SecurityException noExactAlarms) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        }
    }

    private static PendingIntent pending(Context c, String action) {
        Intent i = new Intent(c, SleepReceiver.class).setAction(action);
        return PendingIntent.getBroadcast(c, action.hashCode(), i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
