package com.vesper.home;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;

/**
 * Whether a VPN is on, for the small mark at the top of Home (1.9.2, GitHub #20). Android tells every app that may
 * look at the network, so there's nothing to set up, and Vesper learns nothing about the VPN itself. A VPN on the
 * router is invisible here.
 *
 * <p>There is one answer, {@link #on}, asked again whenever Android says a VPN came or went, and with Home's clock every
 * minute: a VPN set up for other apps only never tells Vesper that it came or went.
 */
final class Vpn {
    interface Told { void vpn(boolean on); }

    /** After Android's word: a VPN that changes servers is off and on again within this, and the mark stays still. */
    static final long SETTLE_MS = 500;

    private final Context app;
    private final Told told;
    private volatile ConnectivityManager.NetworkCallback watch;
    private final Runnable settled = () -> { if (watch != null) look(); };

    Vpn(Context c, Told told) {
        app = c.getApplicationContext();
        this.told = told;
    }

    /** Home is up: the answer now, and again with every change. */
    void start() {
        look();
        if (watch != null) return;
        ConnectivityManager.NetworkCallback cb = new ConnectivityManager.NetworkCallback() {
            @Override public void onAvailable(Network n) { changed(); }
            @Override public void onLost(Network n) { changed(); }
        };
        try {
            manager(app).registerNetworkCallback(new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_VPN)
                    .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build(), cb); // asked for by default
            watch = cb;
        } catch (Throwable t) {
            android.util.Log.w("VesperVpn", "not told of changes, the clock asks", t);
        }
    }

    /** Home went away. */
    void stop() {
        ConnectivityManager.NetworkCallback cb = watch;
        watch = null;
        U.MAIN.removeCallbacks(settled);
        if (cb == null) return;
        try {
            manager(app).unregisterNetworkCallback(cb);
        } catch (Throwable ignored) {}
    }

    void look() { told.vpn(on(app)); }

    /** From Android's own thread. */
    private void changed() {
        U.MAIN.removeCallbacks(settled);
        U.MAIN.postDelayed(settled, SETTLE_MS);
    }

    private static boolean on(Context c) {
        try {
            ConnectivityManager cm = manager(c);
            for (Network n : cm.getAllNetworks()) {
                NetworkCapabilities nc = cm.getNetworkCapabilities(n);
                if (nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return true;
            }
        } catch (Throwable unknown) {} // no mark rather than a wrong one
        return false;
    }

    private static ConnectivityManager manager(Context c) {
        return (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
    }
}
