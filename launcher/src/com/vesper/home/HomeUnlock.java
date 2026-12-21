package com.vesper.home;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Build;
import android.provider.Settings;
import android.util.Log;

import java.net.NetworkInterface;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * The Home button without a computer (1.8.0). From Android 13 on, Android blocks the accessibility service of an app
 * installed outside a store, and Google TV's App info can't allow it. Someone switches on Wireless debugging on the TV
 * and types the six digits it shows on the phone page; Vesper pairs with its own TV ({@link AdbPair}), lifts the block,
 * switches its service on and switches Wireless debugging off again. Its key is made for this one time and never saved.
 * The TV's own home app stays the default one, so switching the service off is all it takes to go back (Android TV's
 * settings have no page to choose another). Google TV opens its own for Home anyway, whatever the default.
 */
final class HomeUnlock {
    private HomeUnlock() {}

    /** NOT_PAIRED: the TV answered, but the pairing didn't finish. NO_SCREEN: no pairing to be found. FAILED: after the pairing. */
    static final int DONE = 0, NOT_PAIRED = 1, NO_SCREEN = 2, FAILED = 3;
    static final String PAIRING = "_adb-tls-pairing._tcp", CONNECT = "_adb-tls-connect._tcp";

    /** Where the phone page offers this: not on a Fire TV (Amazon keeps the Home button), nor where nothing is blocked. */
    static boolean offered(int sdk, boolean fireTv, boolean serviceOn) { return sdk >= 33 && !fireTv && !serviceOn; }

    /** The six digits out of what was typed ("123 456"), else null. */
    static String digits(String typed) {
        String d = typed == null ? "" : typed.replaceAll("[^0-9]", "");
        return d.length() == 6 ? d : null;
    }

    /** What the TV answers, so the order of things can be checked without one. */
    interface Tv {
        List<Integer> ports(String type) throws Exception;
        /** An {@link AdbPair} answer. */
        int pair(int port) throws Exception;
        /** Runs the command; whether Vesper's service is on after it. */
        boolean unlock(int port) throws Exception;
        /** Only switches Wireless debugging off. */
        void debuggingOff(int port) throws Exception;
        /** Whether Wireless debugging is on. */
        boolean debugging();
    }

    /**
     * A TV can still name a port nobody listens on any more next to the real one ("name" and "name (2)", seen on a
     * Chromecast), so every port counts. Never with a quick test connection first: Android drops the connection that
     * follows a quickly closed one. However it ends once paired, Wireless debugging goes off if Vesper can still reach it.
     */
    static int run(Tv tv) throws Exception {
        int paired = AdbPair.UNREACHABLE;
        for (int port : tv.ports(PAIRING)) {
            int r = tv.pair(port);
            if (r != AdbPair.UNREACHABLE) paired = r;
            if (r == AdbPair.OK) break;
        }
        if (paired != AdbPair.OK) return paired == AdbPair.UNREACHABLE ? NO_SCREEN : NOT_PAIRED;
        try {
            for (int round = 0; round < 3 && (round == 0 || tv.debugging()); round++) {
                for (int port : tv.ports(CONNECT)) if (tv.unlock(port)) return DONE;
            }
            return FAILED;
        } finally {
            try {
                if (tv.debugging()) for (int port : tv.ports(CONNECT)) if (tv.debugging()) tv.debuggingOff(port);
            } catch (Exception outOfReach) {} // the phone page and the TV say it's still on
        }
    }

    private static final String DEBUGGING = "adb_wifi_enabled", DEBUGGING_OFF = "settings put global " + DEBUGGING + " 0";

    /** {@code services}: the accessibility services that are on now; they stay on. */
    static String command(String pkg, String services) {
        return SettingsActivity.homeButtonCommand(pkg, true, SettingsActivity.addAccessibilityService(services, pkg, pkg + ".HomeButtonService"))
                // the very last thing, as it ends this connection too: how the command went shows in the settings
                + "; " + DEBUGGING_OFF;
    }

    /** Whether Wireless debugging is on; also when Android doesn't say, as then it may be. */
    static boolean debugging(Context c) {
        try {
            return Settings.Global.getInt(c.getContentResolver(), DEBUGGING, 0) != 0;
        } catch (Throwable hidden) {
            return true;
        }
    }

    /** What to tell when Wireless debugging is still on, in the TV's own word for it; "" when it's off. */
    static String leftOn(Context c) {
        return debugging(c) ? Tr.s(R.string.ps_home_left_on, wirelessDebugging(c)) : "";
    }

    private static String wirelessDebugging(Context c) { return menuName(c, "adb_wireless_settings", Tr.s(R.string.tv_wireless_debugging)); }

    /** Blocks for some seconds. */
    static synchronized int run(final Context c, final String code) {
        try {
            KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
            g.initialize(2048);
            final KeyPair keys = g.generateKeyPair();
            final String name = AdbLocal.pubKey((RSAPublicKey) keys.getPublic()) + " Vesper-Home";
            int r = run(new Tv() {
                @Override public List<Integer> ports(String type) throws Exception { return announced(c, type); }
                @Override public int pair(int port) { return AdbPair.pair(port, code, keys, name); }
                @Override public boolean unlock(int port) {
                    AdbLocal.exec(c, port, keys, command(c.getPackageName(), services(c)), false);
                    return serviceOn(c);
                }
                @Override public void debuggingOff(int port) { AdbLocal.exec(c, port, keys, DEBUGGING_OFF, false); }
                @Override public boolean debugging() { return HomeUnlock.debugging(c); }
            });
            Log.i("VesperHome", "home button from the phone: " + r);
            return r;
        } catch (Throwable t) {
            Log.w("VesperHome", "home button from the phone: " + t);
            return FAILED;
        }
    }

    private static boolean serviceOn(Context c) {
        return SettingsActivity.hasAccessibilityService(services(c), c.getPackageName(), c.getPackageName() + ".HomeButtonService");
    }

    private static String services(Context c) {
        return Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
    }

    /** Every port this TV names for {@code type}; other TVs in the house can be pairing too. Eight seconds at most, or one after the first. */
    private static List<Integer> announced(Context c, String type) throws Exception {
        final NsdManager nsd = (NsdManager) c.getSystemService(Context.NSD_SERVICE);
        final List<Integer> ports = new ArrayList<>();
        final ArrayDeque<NsdServiceInfo> found = new ArrayDeque<>();
        final boolean[] asking = new boolean[1];
        NsdManager.DiscoveryListener l = new NsdManager.DiscoveryListener() {
            @Override public void onDiscoveryStarted(String t) {}
            @Override public void onDiscoveryStopped(String t) {}
            @Override public void onStartDiscoveryFailed(String t, int e) {}
            @Override public void onStopDiscoveryFailed(String t, int e) {}
            @Override public void onServiceLost(NsdServiceInfo s) {}
            @Override public void onServiceFound(NsdServiceInfo s) {
                synchronized (ports) { found.add(s); }
                next();
            }

            /** One at a time: Android refuses a second question while the first is open. */
            private void next() {
                NsdServiceInfo s;
                synchronized (ports) {
                    if (asking[0] || found.isEmpty()) return;
                    asking[0] = true;
                    s = found.poll();
                }
                nsd.resolveService(s, new NsdManager.ResolveListener() {
                    @Override public void onResolveFailed(NsdServiceInfo x, int e) { answered(0); }
                    @Override public void onServiceResolved(NsdServiceInfo x) {
                        boolean own = false;
                        try { own = NetworkInterface.getByInetAddress(x.getHost()) != null; } catch (Exception ignored) {}
                        answered(own ? x.getPort() : 0);
                    }
                });
            }

            private void answered(int port) {
                synchronized (ports) {
                    asking[0] = false;
                    if (port > 0 && !ports.contains(port)) ports.add(port);
                }
                next();
            }
        };
        nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, l);
        try {
            long end = System.currentTimeMillis() + 8000;
            boolean any = false;
            while (System.currentTimeMillis() < end) {
                Thread.sleep(100);
                synchronized (ports) {
                    if (!any && !ports.isEmpty()) {
                        any = true;
                        end = Math.min(end, System.currentTimeMillis() + 1000);
                    }
                }
            }
        } finally {
            // a search that never started (Android said so) isn't registered: stopping it throws
            try { nsd.stopServiceDiscovery(l); } catch (IllegalArgumentException ignored) {}
        }
        synchronized (ports) { return new ArrayList<>(ports); }
    }

    // ------------------------------------------------------------------ what the phone page says

    /** Always from the top, as the steps say: not an old screen with digits that a try before this one left there. */
    static Intent developerOptions() {
        return new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
    }

    /** {@link #offered(int, boolean, boolean)}, on this TV now. */
    static boolean offered(Context c) {
        return offered(Build.VERSION.SDK_INT, SettingsActivity.isFireTv(Build.MANUFACTURER,
                c.getPackageManager().hasSystemFeature("amazon.hardware.fire_tv")), serviceOn(c));
    }

    /** The phone page's card for this TV, or "" where it isn't offered. */
    static String card(Context c) {
        if (!offered(c)) return "";
        boolean developer = Settings.Global.getInt(c.getContentResolver(), Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1;
        return PhoneSetup.homeCard(wirelessDebugging(c),
                menuName(c, "enabled", Tr.s(R.string.tv_enabled)), menuName(c, "adb_pair_method_code_title", Tr.s(R.string.tv_pair_code)),
                developer ? null : menuName(c, "development_settings_enable", Tr.s(R.string.tv_developer_enable)), onWifi(c));
    }

    /**
     * A row of the TV's own settings as this TV writes it: Vesper can be in another language than the TV, and a TV's
     * maker can word it differently. Android's usual name for it where the TV's settings app doesn't tell.
     */
    private static String menuName(Context c, String name, String usual) {
        try {
            PackageManager pm = c.getPackageManager();
            ResolveInfo r = pm.resolveActivity(developerOptions(), 0);
            Resources res = pm.getResourcesForApplication(r.activityInfo.packageName);
            String s = res.getString(res.getIdentifier(name, "string", r.activityInfo.packageName)).trim();
            if (!s.isEmpty()) return s;
        } catch (Throwable notThere) {}
        return usual;
    }

    /** Wireless debugging needs Wi-Fi, also on a TV with a network cable. */
    private static boolean onWifi(Context c) {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            for (Network n : cm.getAllNetworks()) {
                NetworkCapabilities nc = cm.getNetworkCapabilities(n);
                if (nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return true;
            }
            return false;
        } catch (Throwable unknown) {
            return true;
        }
    }
}
