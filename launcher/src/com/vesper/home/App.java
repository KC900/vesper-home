package com.vesper.home;

import android.app.Application;

/** Only here so the crash guard is in place before any screen starts (1.6.0-beta.5). Keep it this small. */
public class App extends Application {
    @Override public void onCreate() {
        super.onCreate();
        try {
            CrashGuard.install(this);
        } catch (Throwable ignored) {
            // the guard must never be the reason Vesper can't start
        }
        try {
            Tr.init(this); // text for the plain-Java helpers; the screens read their own
        } catch (Throwable ignored) {
            // never the reason Vesper can't start
        }
    }
}
