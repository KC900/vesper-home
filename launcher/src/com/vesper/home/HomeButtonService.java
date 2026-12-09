package com.vesper.home;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityEvent;

/**
 * The remote's buttons, as far as Vesper needs them. Android TV sends the Home key to the system's own
 * home screen; an accessibility service that filters key events is the one supported way to get it first.
 * This service asks for key events and for "a different window is now in front", nothing more: it can't read
 * what's on the screen (canRetrieveWindowContent is off in res/xml/home_button_service.xml).
 *
 * Home button: opens Vesper. Two quick presses open recent apps and holding it opens All apps, as on the
 * stock home screen (Android only does that itself when it gets the key, and here it never does). If the
 * stock home screen still comes up some other way (a system dialog), Vesper is put back in front. An update
 * of Vesper itself is caught when this service starts again (see onServiceConnected).
 *
 * "Ask who's watching on wake": when the screen turns on, or the TV is switched back on while this box stayed
 * awake (its HDMI comes back), Home comes to the front with the profile picker, unless a different app came up
 * with the wake (a cast from a phone). See Profiles.Wake.
 *
 * Netflix button: NVIDIA's system handles it before any app sees it. It starts Netflix, or, when Netflix
 * is switched off (Settings > Device & storage > Disable Netflix button, or mac/netflix-off.command), opens
 * Netflix's Play Store page. In that second case this sends you straight back to the app you were in.
 */
public class HomeButtonService extends AccessibilityService {
    private static final String TAG = "VesperHomeKey";
    private static final String PLAY_STORE = "com.android.vending";
    /** Stock home screens to replace: package, and how the class name of its main screen ends. */
    private static final String[][] STOCK_HOME_SCREENS = {
            {"com.google.android.tvlauncher", "MainActivity"},        // Android TV
            {"com.google.android.apps.tv.launcherx", "HomeActivity"}, // Google TV
    };

    /** A second Home press starting this soon after the first one ended opens recent apps. */
    private static final long DOUBLE_PRESS_MS = 280;

    private long netflixKeyAt;          // when the Netflix button was last pressed (uptime ms)
    private int bounces;                // how often we've sent you back since that press
    private String lastApp, appAtPress; // the app in front now / when the Netflix button was pressed

    private final Handler main = new Handler(Looper.getMainLooper());
    private String appAtSleep;          // the app in front when the screen (or the TV) went off
    private long tvOffAt, lastAskAt;    // elapsedRealtime: HDMI went away / we last asked who's watching
    private boolean screenRxOn, hdmiRxOn;
    /** Context.RECEIVER_NOT_EXPORTED (API 33); Vesper compiles against an older SDK. */
    private static final int RECEIVER_NOT_EXPORTED_FLAG = 0x4;
    /** Android's (hidden) HDMI hotplug broadcast, sticky, extra "state": the TV on the other end on or off. */
    private static final String ACTION_HDMI_PLUGGED = "android.intent.action.HDMI_PLUGGED";
    private final BroadcastReceiver screenRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            if (Intent.ACTION_SCREEN_OFF.equals(a)) {
                main.removeCallbacks(wakeAsk);
                appAtSleep = lastApp;
            } else if (Intent.ACTION_SCREEN_ON.equals(a)) {
                main.removeCallbacks(wakeAsk);
                if (askOnWake()) main.postDelayed(wakeAsk, Profiles.Wake.WAKE_SETTLE_MS);
            } else if (ACTION_HDMI_PLUGGED.equals(a) && !isInitialStickyBroadcast()) {
                long now = SystemClock.elapsedRealtime();
                if (!i.getBooleanExtra("state", true)) {
                    // The TV went off (or to another input). If this box stays awake, it's back when HDMI is.
                    if (screenOn()) appAtSleep = lastApp;
                    tvOffAt = now;
                    main.removeCallbacks(wakeAsk);
                } else {
                    boolean wake = screenOn() && askOnWake() && Profiles.Wake.tvOnCountsAsWake(tvOffAt, now, lastAskAt);
                    tvOffAt = 0;
                    if (wake) {
                        android.util.Log.i(TAG, "TV back on while awake");
                        main.removeCallbacks(wakeAsk);
                        main.postDelayed(wakeAsk, Profiles.Wake.WAKE_SETTLE_MS);
                    }
                }
            }
        }
    };
    /** Shortly after the screen comes on: Home + "Who's watching?", unless something new came up meanwhile. */
    private final Runnable wakeAsk = () -> {
        if (!askOnWake()) return;
        if (!Profiles.Wake.takeOverOnWake(appAtSleep, lastApp, getPackageName())) {
            android.util.Log.i(TAG, "woke into another app: who's watching waits for Home");
            return;
        }
        android.util.Log.i(TAG, "woke: who's watching");
        lastAskAt = SystemClock.elapsedRealtime();
        openVesper(false, true);
    };
    private boolean homeWaitingSecond;  // waiting briefly after a single Home press for a second press
    private boolean homeIsSecond;       // the Home press going on is the second of two quick presses
    private boolean homeHeld;           // ... and has been held long enough to open All apps
    private final Runnable pendingHome = () -> {
        homeWaitingSecond = false;
        openVesper(false);
    };
    private final Runnable onHomeHeld = () -> {
        homeHeld = true;
        homeWaitingSecond = false;
        main.removeCallbacks(pendingHome);
        openVesper(true);
    };

    /** Where Home notes whether it is on screen (its own small file, so Home's settings listener never sees it). */
    private static final String STATE = "home_state", K_IN_FRONT = "home_in_front";
    /** How soon after an update this service must be back for it to count as "the update just stopped Home". */
    static final long REOPEN_WINDOW_MS = 30_000;

    /** Called by Home from onResume (true) and onPause (false). An update stops Vesper without an onPause. */
    static void noteHomeInFront(Context c, boolean inFront) {
        c.getSharedPreferences(STATE, Context.MODE_PRIVATE).edit().putBoolean(K_IN_FRONT, inFront).apply();
    }

    /** When Settings handed an update to Android's installer (1-click update), so Home comes back after it. */
    private static final String K_SELF_UPDATE_AT = "self_update_at";
    /** How long after "Install now" the update may land and still count as that one (time to confirm Android's dialog). */
    static final long SELF_UPDATE_WINDOW_MS = 15 * 60_000L;

    static void noteSelfUpdate(Context c) {
        c.getSharedPreferences(STATE, Context.MODE_PRIVATE).edit().putLong(K_SELF_UPDATE_AT, System.currentTimeMillis()).apply();
    }

    /** Home was on screen when Vesper was updated, and that update was just now. */
    static boolean reopenAfterUpdate(boolean homeWasInFront, long updatedAtMs, long nowMs) {
        return reopenAfterUpdate(homeWasInFront, 0L, updatedAtMs, nowMs);
    }

    /**
     * The update was just now, and either Home was on screen or the update is the one Vesper's own
     * "Install now" started (from Settings, so Home wasn't on screen, but that's where you want to land).
     */
    static boolean reopenAfterUpdate(boolean homeWasInFront, long selfUpdateAtMs, long updatedAtMs, long nowMs) {
        long since = nowMs - updatedAtMs;
        if (since < 0 || since >= REOPEN_WINDOW_MS) return false;
        if (homeWasInFront) return true;
        long asked = updatedAtMs - selfUpdateAtMs;
        return selfUpdateAtMs > 0 && asked >= 0 && asked < SELF_UPDATE_WINDOW_MS;
    }

    @Override protected void onServiceConnected() {
        android.util.Log.i(TAG, "connected");
        if (!screenRxOn) {
            try {
                IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_ON);
                f.addAction(Intent.ACTION_SCREEN_OFF);
                registerReceiver(screenRx, f);
                screenRxOn = true;
            } catch (Throwable ignored) {}
        }
        if (!hdmiRxOn) {
            // On its own: HDMI_PLUGGED is a hidden action. Where a ROM doesn't list it as a system-only broadcast,
            // Android 14+ refuses an unflagged registration, and that must not cost the screen on/off one above.
            // Not exported: only Android itself (and Vesper) can send it to us.
            try {
                IntentFilter f = new IntentFilter(ACTION_HDMI_PLUGGED);
                if (Build.VERSION.SDK_INT >= 33) registerReceiver(screenRx, f, RECEIVER_NOT_EXPORTED_FLAG);
                else registerReceiver(screenRx, f);
                hdmiRxOn = true;
            } catch (Throwable t) {
                android.util.Log.w(TAG, "no HDMI events: " + t.getClass().getSimpleName());
            }
        }
        // An update stops Vesper, and Android puts its own home screen in front about a second before this
        // service is running again, so the "stock home came up" event below is missed and the TV stays there.
        // If Home was on screen when the update came, or Vesper's own "Install now" started it, put Home back.
        try {
            android.content.SharedPreferences st = getSharedPreferences(STATE, MODE_PRIVATE);
            boolean wasInFront = st.getBoolean(K_IN_FRONT, false);
            long selfUpdateAt = st.getLong(K_SELF_UPDATE_AT, 0L);
            if (selfUpdateAt != 0L) st.edit().remove(K_SELF_UPDATE_AT).apply(); // counts for one update only
            long updatedAt = getPackageManager().getPackageInfo(getPackageName(), 0).lastUpdateTime;
            if (reopenAfterUpdate(wasInFront, selfUpdateAt, updatedAt, System.currentTimeMillis())) {
                android.util.Log.i(TAG, wasInFront ? "updated while Home was on screen: back to Home"
                        : "updated from Vesper's Install now: back to Home");
                openVesper();
            }
        } catch (Throwable ignored) {
            // Never take the service down over this; the next Home press still brings Vesper.
        }
    }

    @Override public void onDestroy() {
        main.removeCallbacks(onHomeHeld);
        main.removeCallbacks(pendingHome);
        main.removeCallbacks(wakeAsk);
        if (screenRxOn || hdmiRxOn) {
            // One receiver for both registrations: unregistering it removes both.
            screenRxOn = false;
            hdmiRxOn = false;
            try { unregisterReceiver(screenRx); } catch (Throwable ignored) {}
        }
        super.onDestroy();
    }

    @Override public boolean onKeyEvent(KeyEvent e) {
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_HOME:
                onHomeKey(e);
                return true; // the system never sees Home, so its own home screen can't start
            case KeyEvent.KEYCODE_BUTTON_12: // the Netflix button on the SHIELD remote
                if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0 && quietNetflix()) {
                    netflixKeyAt = SystemClock.uptimeMillis();
                    bounces = 0;
                    appAtPress = lastApp;
                }
                return false; // NVIDIA's system acts on it regardless; we only watch what it opens
            default:
                return false;
        }
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        if (e.getPackageName() == null || e.getClassName() == null) return;
        String pkg = e.getPackageName().toString(), cls = e.getClassName().toString();

        if (pkg.equals(PLAY_STORE) && openedByNetflixButton()) {
            bounces++;
            bounceBack(appAtPress);
            return;
        }
        if (isActivity(pkg, cls)) lastApp = pkg;
        if (isStockHomeScreen(pkg, cls)) openVesper();
    }

    @Override public void onInterrupt() {}

    /**
     * One press: Vesper. Two quick presses: recent apps (without flashing Vesper first). Hold: All apps.
     */
    private void onHomeKey(KeyEvent e) {
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            if (e.getRepeatCount() != 0) return;
            main.removeCallbacks(pendingHome);
            main.removeCallbacks(onHomeHeld);
            homeHeld = false;
            if (homeWaitingSecond) {
                homeWaitingSecond = false;
                homeIsSecond = true;
            } else {
                homeIsSecond = false;
                main.postDelayed(onHomeHeld, ViewConfiguration.getLongPressTimeout());
            }
            return;
        }
        if (e.getAction() != KeyEvent.ACTION_UP) return;
        main.removeCallbacks(onHomeHeld);
        if (e.isCanceled() || homeHeld) {
            homeWaitingSecond = false;
            homeIsSecond = false;
        } else if (homeIsSecond) {
            homeIsSecond = false;
            homeWaitingSecond = false; // a third quick press starts over
            if (!performGlobalAction(GLOBAL_ACTION_RECENTS)) openVesper(false);
        } else {
            homeWaitingSecond = true;
            main.postDelayed(pendingHome, DOUBLE_PRESS_MS);
        }
    }

    private boolean screenOn() {
        try {
            android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
            return pm == null || pm.isInteractive();
        } catch (Throwable t) {
            return true;
        }
    }

    private boolean askOnWake() {
        try {
            return U.prefs(this).getBoolean(U.P_PROFILE_WAKE, false) && Profiles.isMultiProfile(this);
        } catch (Throwable t) {
            return false;
        }
    }

    private boolean quietNetflix() {
        return U.prefs(this).getBoolean(U.P_QUIET_NETFLIX, true);
    }

    /** The Play Store came up within 4 s of a Netflix-button press (at most 3 times per press). */
    private boolean openedByNetflixButton() {
        return netflixKeyAt != 0 && bounces < 3 && SystemClock.uptimeMillis() - netflixKeyAt < 4000 && quietNetflix();
    }

    /** Only the stock home screen itself, not its other screens such as its app list. */
    private static boolean isStockHomeScreen(String pkg, String cls) {
        for (String[] home : STOCK_HOME_SCREENS) {
            if (pkg.equals(home[0]) && cls.endsWith(home[1])) return true;
        }
        return false;
    }

    private boolean isActivity(String pkg, String cls) {
        try {
            getPackageManager().getActivityInfo(new ComponentName(pkg, cls), 0);
            return true;
        } catch (Throwable notAnActivity) { // dialogs, keyboards and other windows
            return false;
        }
    }

    /** Brings back the app that was in front, as it was (like picking it on a launcher). */
    private void bounceBack(String pkg) {
        android.util.Log.i(TAG, "netflix button: back to " + pkg);
        if (pkg == null || pkg.equals(PLAY_STORE) || pkg.equals(getPackageName())) { openVesper(); return; }
        try {
            PackageManager pm = getPackageManager();
            Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
            if (i == null) i = pm.getLaunchIntentForPackage(pkg);
            if (i == null) { performGlobalAction(GLOBAL_ACTION_BACK); return; }
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
        } catch (Throwable t) {
            openVesper();
        }
    }

    private void openVesper() {
        openVesper(false);
    }

    private void openVesper(boolean allApps) {
        openVesper(allApps, false);
    }

    /** Brings Home to the front; with allApps, opens All apps on top of it; with wakePicker, asks who's watching. */
    private void openVesper(boolean allApps, boolean wakePicker) {
        try {
            // The HOME intent with our package, not an explicit class: only then does Android reuse the real
            // home-screen task. An explicit start opens a second, ordinary copy of Home next to it.
            Intent i = HomeActivity.homeIntent(this).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            if (allApps) i.putExtra(HomeActivity.EXTRA_ALL_APPS, true);
            if (wakePicker) i.putExtra(HomeActivity.EXTRA_WAKE_PICKER, true);
            startActivity(i);
        } catch (Throwable ignored) {
            // If this fails the stock home screen simply stays; never take the service down with it.
        }
    }
}
