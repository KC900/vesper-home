package com.vesper.home;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

/**
 * Fires the sleep timer's one-minute notice and then puts the device (and with it the TV) to sleep; an hour before
 * Bedtime, sets its timer. Also hears when the TV's clock or time zone changes, so Bedtime follows it.
 */
public final class SleepReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        final Context c = context.getApplicationContext();
        final String action = intent.getAction();
        if (Sleep.BEDTIME.equals(action)) {
            Sleep.arm(c);
            return;
        }
        if (Intent.ACTION_TIMEZONE_CHANGED.equals(action) || Intent.ACTION_TIME_CHANGED.equals(action)) {
            Sleep.clockChanged(c, Intent.ACTION_TIMEZONE_CHANGED.equals(action));
            return;
        }
        long at = Sleep.at(c), now = System.currentTimeMillis();
        if (at == 0) return; // timer was cancelled
        if (Sleep.WARN.equals(action)) {
            if (Sleep.early(at - 60_000L, now) || now >= at) return; // late, with the time itself already past: no "one minute"
            Toast.makeText(c, Tr.s(R.string.sl_one_minute), Toast.LENGTH_LONG).show();
            return;
        }
        if (!Sleep.NOW.equals(action) || Sleep.early(at, now)) return; // the timer that runs now has its own signal
        boolean due = Sleep.due(at, now, Sleep.screenOn(c));
        Sleep.done(c, at);
        if (!due) return;
        final PendingResult pr = goAsync();
        Sleep.now(c, pr::finish);
    }
}
