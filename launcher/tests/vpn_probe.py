"""Runs the VPN mark's question (Vpn.java, as it is in the app) against a pretend Android (1.9.2, GitHub #20).

Android's list of networks and its news about them are small stand-ins: a VPN that comes and goes, one that changes
servers, and one that is only for other apps, which Android tells Vesper nothing about. The clock moves by hand.
What it can't tell: how a real TV's VPN app behaves.
"""
from pathlib import Path
import os
import shutil
import subprocess
import sys
import tempfile

root = Path(__file__).resolve().parents[2]
src = root / "launcher/src/com/vesper/home"

FAKES = {
"android/util/Log.java": """package android.util;
public class Log { public static int w(String t, String m, Throwable e) { return 0; } }""",
"android/os/Handler.java": """package android.os;
import java.util.*;
public class Handler {
    public long now;
    final List<Object[]> due = new ArrayList<>();
    public boolean postDelayed(Runnable r, long ms) { due.add(new Object[] {r, now + ms}); return true; }
    public void removeCallbacks(Runnable r) { due.removeIf(d -> d[0] == r); }
    public int waiting() { return due.size(); }
    public void run(long ms) {
        for (long end = now + ms; now < end; ) {
            now++;
            for (Object[] d : new ArrayList<>(due)) if ((Long) d[1] <= now && due.remove(d)) ((Runnable) d[0]).run();
        }
    }
}""",
"android/content/Context.java": """package android.content;
public class Context {
    public static final String CONNECTIVITY_SERVICE = "connectivity";
    public android.net.ConnectivityManager cm;
    public Context getApplicationContext() { return this; }
    public Object getSystemService(String n) { return CONNECTIVITY_SERVICE.equals(n) ? cm : null; }
}""",
"android/net/Network.java": """package android.net;
public class Network { }""",
"android/net/NetworkCapabilities.java": """package android.net;
public class NetworkCapabilities {
    public static final int TRANSPORT_WIFI = 1, TRANSPORT_ETHERNET = 3, TRANSPORT_VPN = 4, NET_CAPABILITY_NOT_VPN = 15;
    public final java.util.Set<Integer> transports = new java.util.HashSet<>();
    public boolean hasTransport(int t) { return transports.contains(t); }
}""",
"android/net/NetworkRequest.java": """package android.net;
public class NetworkRequest {
    public Integer transport;
    public boolean notVpn = true; // asked for by default, as in Android
    public static class Builder {
        final NetworkRequest r = new NetworkRequest();
        public Builder addTransportType(int t) { r.transport = t; return this; }
        public Builder removeCapability(int c) { if (c == NetworkCapabilities.NET_CAPABILITY_NOT_VPN) r.notVpn = false; return this; }
        public NetworkRequest build() { return r; }
    }
}""",
"android/net/ConnectivityManager.java": """package android.net;
import java.util.*;
public class ConnectivityManager {
    public static class NetworkCallback { public void onAvailable(Network n) {} public void onLost(Network n) {} }
    public final Map<Network, NetworkCapabilities> networks = new LinkedHashMap<>();
    public final Set<Network> otherApps = new HashSet<>();
    public final Map<NetworkCallback, NetworkRequest> watching = new LinkedHashMap<>();
    public boolean full, broken;
    public Network[] getAllNetworks() { if (broken) throw new SecurityException("no"); return networks.keySet().toArray(new Network[0]); }
    public NetworkCapabilities getNetworkCapabilities(Network n) { return networks.get(n); }
    boolean fits(Network n, NetworkRequest r) {
        NetworkCapabilities c = networks.get(n);
        boolean vpn = c != null && c.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
        return c != null && !otherApps.contains(n) && (r.transport == null || c.hasTransport(r.transport)) && !(vpn && r.notVpn);
    }
    public void registerNetworkCallback(NetworkRequest r, NetworkCallback cb) {
        if (full) throw new RuntimeException("too many requests");
        watching.put(cb, r);
        for (Network n : networks.keySet()) if (fits(n, r)) cb.onAvailable(n);
    }
    public void unregisterNetworkCallback(NetworkCallback cb) { if (watching.remove(cb) == null) throw new IllegalArgumentException("not registered"); }
    public Network up(boolean others, int... transports) {
        Network n = new Network();
        NetworkCapabilities c = new NetworkCapabilities();
        for (int t : transports) c.transports.add(t);
        networks.put(n, c);
        if (others) otherApps.add(n);
        for (Map.Entry<NetworkCallback, NetworkRequest> e : new ArrayList<>(watching.entrySet())) if (fits(n, e.getValue())) e.getKey().onAvailable(n);
        return n;
    }
    /** Android sends the news first and takes the network off its list a moment later: {@link #gone}. */
    public void lost(Network n) {
        for (Map.Entry<NetworkCallback, NetworkRequest> e : new ArrayList<>(watching.entrySet())) if (fits(n, e.getValue())) e.getKey().onLost(n);
    }
    public void gone(Network n) { networks.remove(n); }
}""",
"com/vesper/home/U.java": """package com.vesper.home;
class U { static final android.os.Handler MAIN = new android.os.Handler(); }""",
"com/vesper/home/Probe.java": """package com.vesper.home;
import android.net.*;
public class Probe {
    static int checks;
    static final StringBuilder told = new StringBuilder();
    static void truth(boolean ok, String what) { checks++; if (!ok) throw new AssertionError("FAIL: " + what + " (told: " + told + ")"); }
    /** What the mark was told since the last time, a repeat of the same left out: "-" no, "V" yes, "" nothing. */
    static void said(String want, String what) { truth(told.toString().replaceAll("(.)\\1+", "$1").equals(want), what + ": expected " + want); told.setLength(0); }
    static void hear(boolean on) { told.append(on ? "V" : "-"); }

    public static void main(String[] a) {
        final int WIFI = NetworkCapabilities.TRANSPORT_WIFI, VPN = NetworkCapabilities.TRANSPORT_VPN;
        android.content.Context c = new android.content.Context();
        ConnectivityManager cm = c.cm = new ConnectivityManager();
        cm.up(false, WIFI);
        Vpn v = new Vpn(c, Probe::hear);
        v.start();
        U.MAIN.run(2000);
        said("-", "Wi-Fi alone is no VPN");
        v.start();
        truth(cm.watching.size() == 1, "asked for once, however often Home starts");
        told.setLength(0);

        Network n = cm.up(false, VPN, WIFI);
        said("", "not in the same moment");
        U.MAIN.run(1000);
        said("V", "a VPN comes while Home is up: the mark");
        // another server: gone and back at once
        cm.lost(n); cm.gone(n);
        U.MAIN.run(300);
        n = cm.up(false, VPN, WIFI);
        U.MAIN.run(1000);
        said("V", "another server: the mark never goes out");
        // off: Android says so before its list has changed
        cm.lost(n);
        U.MAIN.run(100);
        cm.gone(n);
        U.MAIN.run(1000);
        said("-", "the VPN goes: no mark");

        // a VPN for other apps only: no news from Android, but the clock asks
        n = cm.up(true, VPN);
        U.MAIN.run(5000);
        said("", "Android says nothing about it");
        v.look();
        said("V", "the clock's next minute finds it");
        cm.lost(n); cm.gone(n);
        v.look();
        said("-", "and that it's gone");

        // away and back
        n = cm.up(false, VPN);
        v.stop(); // with the news still waiting
        truth(cm.watching.isEmpty() && U.MAIN.waiting() == 0, "Home away: nothing asked, nothing waiting");
        U.MAIN.run(5000);
        said("", "and nothing said");
        v.start();
        said("V", "back: the mark is right at once");
        U.MAIN.run(1000);
        v.stop();
        v.stop();
        cm.lost(n); cm.gone(n);
        told.setLength(0);
        v.start();
        said("-", "gone while Home was away: no mark, at once");
        v.stop();

        // Android refuses, or a network goes while it's asked about
        told.setLength(0);
        cm.full = true;
        n = cm.up(false, VPN);
        v.start();
        said("V", "no news to be had: the answer is still there");
        cm.gone(n);
        v.look();
        said("-", "and the clock keeps it right");
        v.stop();
        cm.full = false;
        cm.networks.put(new Network(), null);
        v.start();
        U.MAIN.run(1000);
        said("-", "a network without an answer: no mark, no crash");
        n = cm.up(false, VPN);
        U.MAIN.run(1000);
        said("V", "and it doesn't hide a VPN that comes after it in the list");
        cm.lost(n); cm.gone(n);
        U.MAIN.run(1000);
        told.setLength(0);
        cm.broken = true;
        v.look();
        said("-", "no answer at all: no mark");
        System.out.println("PASS: a VPN's mark, " + checks + " checks on a pretend Android");
    }
}""",
}


def run():
    home = os.environ.get("JAVA_HOME")
    tool = lambda n: str(Path(home) / "bin" / n) if home else n
    work = Path(tempfile.mkdtemp(prefix="vesper-vpn-"))
    try:
        for name, text in FAKES.items():
            f = work / "src" / name
            f.parent.mkdir(parents=True, exist_ok=True)
            f.write_text(text, encoding="utf-8")
        (work / "src/com/vesper/home/Vpn.java").write_text((src / "Vpn.java").read_text(encoding="utf-8"), encoding="utf-8")
        files = [str(p) for p in (work / "src").rglob("*.java")]
        subprocess.run([tool("javac"), "-nowarn", "-encoding", "UTF-8", "-d", str(work / "out"), *files], check=True)
        done = subprocess.run([tool("java"), "-cp", str(work / "out"), "com.vesper.home.Probe"])
        sys.exit(done.returncode)
    finally:
        shutil.rmtree(work, ignore_errors=True)


run()
