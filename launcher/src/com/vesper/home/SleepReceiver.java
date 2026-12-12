package com.vesper.home;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;
import android.widget.Toast;

/** Fires the sleep timer's one-minute notice and then puts the device (and with it the TV) to sleep. */
public final class SleepReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        final Context c = context.getApplicationContext();
        final String action = intent.getAction();
        long at = Sleep.at(c);
        if (at == 0) return; // timer was cancelled
        if (Sleep.WARN.equals(action)) {
            Toast.makeText(c, "Sleep timer: going to sleep in 1 minute", Toast.LENGTH_LONG).show();
            return;
        }
        if (!Sleep.NOW.equals(action)) return;
        Sleep.cancel(c);
        final PendingResult pr = goAsync();
        U.ADB.execute(() -> {
            try {
                String out = AdbLocal.exec(c, "input keyevent KEYCODE_SLEEP");
                if (out == null) {
                    Log.w("VesperSleep", "sleep: local debugging not reachable (" + AdbLocal.state + ")");
                    U.MAIN.post(() -> Toast.makeText(c, "Sleep timer needs Network debugging enabled in Developer options", Toast.LENGTH_LONG).show());
                }
            } finally {
                pr.finish();
            }
        });
    }
}
