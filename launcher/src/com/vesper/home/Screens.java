package com.vesper.home;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

/**
 * How many of Vesper's own screens are on the TV right now, for the whole app: Home, Settings, the TV guide, All
 * apps and the service pages. Home lets go of its pictures once none is (see HomeActivity.Away). Android's own
 * signal for that, onTrimMemory(UI_HIDDEN), never comes while the Home-button helper is on: Android keeps the app
 * in the foreground for the helper. Main thread only.
 */
final class Screens implements Application.ActivityLifecycleCallbacks {
    private static boolean watching;
    private static final Count COUNT = new Count();
    private static Runnable onNoneShown;

    private Screens() {}

    /** From every screen's onCreate (U.init): the first one starts the count, before its own start is told. */
    static void watch(Application app) {
        if (watching || app == null) return;
        watching = true;
        app.registerActivityLifecycleCallbacks(new Screens());
    }

    /** Vesper's screens on the TV now. */
    static int shown() {
        return COUNT.shown();
    }

    /** {@code r} runs each time the last of them leaves the TV (Home's check). */
    static void setOnNoneShown(Runnable r) {
        onNoneShown = r;
    }

    /** Drops {@code r} if it's the one set, so a Home that's closing can't drop a newer Home's. */
    static void clearOnNoneShown(Runnable r) {
        if (onNoneShown == r) onNoneShown = null;
    }

    /** The scale and finish each screen was built with. */
    private final java.util.Map<Activity, String> builtAt = new java.util.WeakHashMap<>();

    @Override public void onActivityStarted(Activity a) {
        COUNT.started();
    }

    @Override public void onActivityStopped(Activity a) {
        if (COUNT.stopped() && onNoneShown != null) onNoneShown.run();
    }

    @Override public void onActivityCreated(Activity a, Bundle b) {}

    /**
     * Settings can open over All apps, the TV guide or a service's page (a remote button): back there after a new
     * interface size or finish, that screen is built again (1.8.0). On resume, not on start: Settings is see-through,
     * so the screen under it was only paused. Home and Settings do it themselves.
     */
    @Override public void onActivityResumed(Activity a) {
        if (a instanceof HomeActivity || a instanceof SettingsActivity) return;
        String now = V.scale + "/" + Finish.kind, was = builtAt.put(a, now);
        if (was != null && !was.equals(now)) a.recreate();
    }

    @Override public void onActivityPaused(Activity a) {}
    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
    @Override public void onActivityDestroyed(Activity a) {}

    /** The count itself, plain Java so the host checks can run it. */
    static final class Count {
        private int shown;

        void started() {
            shown++;
        }

        /**
         * One left the TV; true when none is on it now. A screen that started before the count did isn't counted,
         * so its stop can't take the count below 0.
         */
        boolean stopped() {
            shown = Math.max(0, shown - 1);
            return shown == 0;
        }

        int shown() {
            return shown;
        }
    }
}
