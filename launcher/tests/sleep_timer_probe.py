"""Runs the sleep timer and Bedtime as they are in the app (Sleep.java and SleepReceiver.java) on a pretend clock.

Android's alarms, settings and messages are small stand-ins that keep to Android's rules: an alarm goes off at its time,
a signal that's already on its way isn't taken back by a new timer, and Android 12 and later refuse exact alarms without
Alarms & reminders. Vesper's manifest asks for that on Android 12 and 13, which give it unless you switch it off; switched
off, those also refuse the on-time listener that 14 lets through (GitHub #8, 1.8.0 crashed there).
What it can't tell: how late a real TV is, and whether its screen goes off.
"""
from pathlib import Path
import os
import re
import shutil
import subprocess
import sys
import tempfile

root = Path(__file__).resolve().parents[2]
src = root / "launcher/src/com/vesper/home"

FAKES = {
"android/app/AlarmManager.java": """package android.app;
import java.util.*;
public class AlarmManager {
    public static final int RTC_WAKEUP = 0, RTC = 1, ELAPSED_REALTIME_WAKEUP = 2;
    public interface OnAlarmListener { void onAlarm(); }
    /** The Android version it acts as: 11 refuses nothing, 12 and 13 every exact alarm without Alarms & reminders, 14 all but a listener. */
    public static int android = 11;
    /** The newest Android Vesper's manifest asks for Alarms & reminders on (0: none). */
    public static final int ASKS_UP_TO = @@ASKS@@;
    /** Alarms & reminders: Android 12 and 13 give it when Vesper asks, unless you switch it off; 14 keeps it off. */
    public static boolean alarmsAndReminders;
    /** How long after the start of its window an alarm within a window comes (Android may take up to its whole length). */
    public static long windowDelay;
    public static class One {
        long at; boolean uptime; public PendingIntent pi; public OnAlarmListener l;
        /** Its time on the TV's clock as it is now: one that counts uptime moves along when that clock is put right. */
        public long at() { return uptime ? at + com.vesper.home.Now.ms - com.vesper.home.Now.up() : at; }
    }
    public final List<One> all = new ArrayList<>();
    private void add(int t, long at, PendingIntent pi, OnAlarmListener l) { One o = new One(); o.uptime = t == ELAPSED_REALTIME_WAKEUP; o.at = at; o.pi = pi; o.l = l; all.add(o); }
    public void setExactAndAllowWhileIdle(int t, long at, PendingIntent pi) {
        if (android >= 12 && !alarmsAndReminders) throw new SecurityException("no exact alarms");
        cancel(pi); add(t, at, pi, null);
    }
    public void setWindow(int t, long at, long len, PendingIntent pi) { cancel(pi); add(t, at + Math.min(windowDelay, len), pi, null); }
    public void setExact(int t, long at, String tag, OnAlarmListener l, android.os.Handler h) {
        if ((android == 12 || android == 13) && !alarmsAndReminders) throw new SecurityException("no exact alarms, a listener's neither");
        cancel(l); add(t, at, null, l);
    }
    public void cancel(PendingIntent pi) { all.removeIf(o -> o.pi != null && o.pi.action.equals(pi.action)); }
    public void cancel(OnAlarmListener l) { all.removeIf(o -> o.l == l); }
}""",
"android/app/PendingIntent.java": """package android.app;
public class PendingIntent {
    public static final int FLAG_UPDATE_CURRENT = 1, FLAG_IMMUTABLE = 2;
    public String action;
    public static PendingIntent getBroadcast(android.content.Context c, int code, android.content.Intent i, int flags) { PendingIntent p = new PendingIntent(); p.action = i.getAction(); return p; }
}""",
"android/content/BroadcastReceiver.java": """package android.content;
public abstract class BroadcastReceiver {
    public static class PendingResult { public void finish() {} }
    public abstract void onReceive(Context c, Intent i);
    public final PendingResult goAsync() { return new PendingResult(); }
}""",
"android/content/Intent.java": """package android.content;
public class Intent {
    public static final String ACTION_TIME_CHANGED = "android.intent.action.TIME_SET", ACTION_TIMEZONE_CHANGED = "android.intent.action.TIMEZONE_CHANGED";
    private String action;
    public Intent(String a) { action = a; }
    public Intent(Context c, Class<?> k) {}
    public Intent setAction(String a) { action = a; return this; }
    public String getAction() { return action; }
}""",
"android/content/SharedPreferences.java": """package android.content;
import java.util.*;
public class SharedPreferences {
    public final Map<String, Object> m = new HashMap<>();
    public long getLong(String k, long d) { return m.containsKey(k) ? (Long) m.get(k) : d; }
    public int getInt(String k, int d) { return m.containsKey(k) ? (Integer) m.get(k) : d; }
    public String getString(String k, String d) { return m.containsKey(k) ? (String) m.get(k) : d; }
    public boolean getBoolean(String k, boolean d) { return m.containsKey(k) ? (Boolean) m.get(k) : d; }
    public Editor edit() { return new Editor(); }
    public class Editor {
        public Editor putLong(String k, long v) { m.put(k, v); return this; }
        public Editor putInt(String k, int v) { m.put(k, v); return this; }
        public Editor putString(String k, String v) { m.put(k, v); return this; }
        public Editor remove(String k) { m.remove(k); return this; }
        public void apply() {}
    }
}""",
"android/content/Context.java": """package android.content;
public class Context {
    public static final String ALARM_SERVICE = "alarm", POWER_SERVICE = "power";
    public final android.app.AlarmManager alarms = new android.app.AlarmManager();
    public final SharedPreferences prefs = new SharedPreferences();
    public final java.util.ArrayDeque<String> sent = new java.util.ArrayDeque<>();
    public Context getApplicationContext() { return this; }
    public Object getSystemService(String n) { return n.equals(ALARM_SERVICE) ? alarms : new android.os.PowerManager(); }
    public void sendBroadcast(Intent i) { sent.add(i.getAction()); }
    public Object getContentResolver() { return null; }
    public android.content.pm.PackageManager getPackageManager() { return new android.content.pm.PackageManager(); }
}""",
"android/content/pm/PackageManager.java": "package android.content.pm; public class PackageManager { public boolean hasSystemFeature(String s) { return false; } }",
"android/os/Build.java": "package android.os; public class Build { public static final String MANUFACTURER = \"x\"; }",
"android/os/Handler.java": "package android.os; public class Handler { public boolean post(Runnable r) { r.run(); return true; } }",
"android/os/PowerManager.java": "package android.os; public class PowerManager { public static boolean on = true; public boolean isInteractive() { return on; } }",
"android/os/SystemClock.java": "package android.os; public class SystemClock { public static long elapsedRealtime() { return com.vesper.home.Now.up(); } }",
"android/provider/Settings.java": """package android.provider;
public class Settings { public static class Global {
    public static final String BOOT_COUNT = "boot_count", ADB_ENABLED = "adb_enabled";
    public static int getInt(Object r, String k, int d) { return 1; }
} }""",
"android/text/format/DateFormat.java": """package android.text.format;
public class DateFormat {
    public static CharSequence format(String f, java.util.Date d) { return new java.text.SimpleDateFormat(f).format(d); }
    public static java.text.DateFormat getTimeFormat(android.content.Context c) { return new java.text.SimpleDateFormat("h:mm a"); }
}""",
"android/util/Log.java": "package android.util; public class Log { public static int i(String a, String b) { return 0; } }",
"android/widget/Toast.java": """package android.widget;
public class Toast { public static final int LENGTH_LONG = 1; public static int shown;
    public static Toast makeText(android.content.Context c, CharSequence s, int l) { return new Toast(); }
    public void show() { shown++; }
}""",
"com/vesper/home/Now.java": """package com.vesper.home;
/** The TV's clock, and the time since it started: putting the clock right changes only the first. */
public class Now {
    public static long ms, started;
    static long get() { return ms; }
    public static long up() { return ms - started; }
    static void putRight(long to) { started += to - ms; ms = to; }
}""",
"com/vesper/home/U.java": """package com.vesper.home;
class U { static final String P_CLOCK_24H = "c24"; static final android.os.Handler MAIN = new android.os.Handler();
    static final java.util.concurrent.Executor ADB = Runnable::run;
    static android.content.SharedPreferences prefs(android.content.Context c) { return c.prefs; } }""",
"com/vesper/home/Tr.java": "package com.vesper.home; class Tr { static String s(int id, Object... a) { return id + java.util.Arrays.toString(a); } }",
"com/vesper/home/HomeButtonService.java": "package com.vesper.home; class HomeButtonService { static boolean canTurnOff() { return true; } static boolean turnOff() { Probe.off(); return true; } }",
"com/vesper/home/AdbLocal.java": "package com.vesper.home; class AdbLocal { static String state = \"\"; static String exec(android.content.Context c, String s, boolean ask) { return null; } }",
"com/vesper/home/SettingsActivity.java": "package com.vesper.home; class SettingsActivity { static String dot(String a, String b) { return a + \" · \" + b; } static boolean isFireTv(String m, boolean f) { return false; } }",
"com/vesper/home/Probe.java": """package com.vesper.home;
import android.app.AlarmManager;
import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;
import java.util.*;

public class Probe {
    static final long MIN = 60_000L, HOUR = 60 * MIN, DAY = 24 * HOUR;
    static Context c;
    static List<String> offs;
    static int checks;

    static void off() { offs.add(clock(Now.ms)); PowerManager.on = false; }
    static String clock(long ms) { return new java.text.SimpleDateFormat("d HH:mm").format(new Date(ms)); }
    static long at(int d, int h, int m) { Calendar k = Calendar.getInstance(); k.clear(); k.set(2026, 11, d, h, m); return k.getTimeInMillis(); }
    static void zone(String id) { TimeZone.setDefault(TimeZone.getTimeZone(id)); }
    static void is(Object want, Object got, String what) {
        checks++;
        if (!want.equals(got)) throw new AssertionError(what + " (Android " + AlarmManager.android + (shipped ? "" : ", Alarms & reminders switched off") + ")" + ": expected " + want + ", got " + got);
    }

    /** An evening from here on: a new TV in Brussels, awake. */
    static void evening(int d, int h, int m) {
        zone("Europe/Brussels");
        if (c != null) Sleep.cancel(c); // nothing left of the last one
        c = new Context();
        offs = new ArrayList<>();
        PowerManager.on = true;
        android.widget.Toast.shown = 0;
        AlarmManager.windowDelay = 0;
        Now.ms = at(d, h, m);
        Now.started = Now.ms - 5 * HOUR;
    }
    /** Someone, or the network, puts the TV's clock right. */
    static void putRight(long to) { Now.putRight(to); broadcast(Intent.ACTION_TIME_CHANGED); }
    /** The messages on their way arrive. */
    static void arrive() { while (!c.sent.isEmpty()) new SleepReceiver().onReceive(c, new Intent(c.sent.poll())); }
    static List<AlarmManager.OnAlarmListener> held = new ArrayList<>();
    /** Lets the clock run; each alarm goes off at its time and, unless {@code hold}, its signal arrives at once. */
    static void run(long until, boolean hold) {
        for (;;) {
            AlarmManager.One first = null;
            for (AlarmManager.One o : c.alarms.all) if (o.at() <= until && (first == null || o.at() < first.at())) first = o;
            if (first == null) break;
            Now.ms = Math.max(Now.ms, first.at());
            c.alarms.all.remove(first);
            if (first.l == null) c.sent.add(first.pi.action);
            else if (hold) held.add(first.l);
            else first.l.onAlarm();
            if (!hold) arrive();
        }
        Now.ms = until;
    }
    static void run(long until) { run(until, false); }
    static void broadcast(String action) { c.sent.add(action); arrive(); }
    /** Android stops Vesper (behind another app, short of memory): its listeners go with it, its other alarms stay. */
    static void vesperStops() { c.alarms.all.removeIf(o -> o.l != null); }

    /** As Vesper comes, or with Alarms & reminders switched off in the TV's settings. */
    static boolean shipped;
    static void android(int v, boolean asShipped) {
        AlarmManager.android = v;
        shipped = asShipped;
        AlarmManager.alarmsAndReminders = asShipped && (v == 12 || v == 13) && v <= AlarmManager.ASKS_UP_TO;
    }

    public static void main(String[] args) {
        for (int v : new int[] {11, 14, 12, 13}) { android(v, true); all(); }
        for (int v : new int[] {12, 13}) { android(v, false); all(); }
        System.out.println("PASS: sleep timer and Bedtime on a pretend clock (" + checks + " checks)");
    }

    static void all() {
        evening(16, 20, 0);
        Sleep.start(c, 30);
        run(at(16, 20, 29) + 30_000L); // Android 12 and 13: the alarm comes at the start of its window, ten seconds on
        is(1, android.widget.Toast.shown, "a notice one minute before");
        is("[]", offs.toString(), "not off before its time");
        run(at(16, 23, 0));
        is("[16 20:30]", offs.toString(), "30 minutes: off once, on time");

        // the old timer's signal is on its way when you set a new one
        evening(16, 20, 0);
        Sleep.start(c, 30);
        run(at(16, 20, 30), true);
        Sleep.start(c, 60);
        for (AlarmManager.OnAlarmListener l : held) l.onAlarm();
        held.clear();
        arrive();
        is("[]", offs.toString(), "an older timer's signal doesn't turn the TV off");
        is(at(16, 21, 30), Sleep.at(c), "and the new timer stays");
        is(0, android.widget.Toast.shown, "nor says one minute");
        run(at(16, 23, 0));
        is("[16 21:30]", offs.toString(), "the new timer still goes off, at its own time");

        // Bedtime, two evenings
        evening(16, 20, 0);
        Sleep.setBedtime(c, 23 * 60 + 30);
        is(false, Sleep.active(c), "nothing to see yet at eight");
        run(at(16, 22, 45));
        is(Sleep.MODE_BEDTIME, Sleep.mode(c), "an hour before: its timer");
        run(at(17, 7, 0));
        PowerManager.on = true;
        run(at(18, 7, 0));
        is("[16 23:30, 17 23:30]", offs.toString(), "every evening");

        // another time zone, before and during the last hour
        for (int h : new int[] {20, 23}) {
            evening(16, 20, 0);
            Sleep.setBedtime(c, 23 * 60 + 30);
            run(at(16, h, 0));
            zone("Europe/London");
            broadcast(Intent.ACTION_TIMEZONE_CHANGED);
            run(at(16, 23, 59));
            is("[16 23:30]", offs.toString(), "to London at " + h + ":00: half past eleven on the TV's new clock");
            evening(16, 20, 0);
            Sleep.setBedtime(c, 23 * 60 + 30);
            run(at(16, h, 0) - 15 * MIN);
            zone("Europe/Helsinki");
            broadcast(Intent.ACTION_TIMEZONE_CHANGED);
            run(at(17, 23, 45));
            is(h == 20 ? "[16 23:30]" : "[17 23:30]", offs.toString(), "to Helsinki an hour on: past half past eleven there, so the next evening");
        }

        // a timer of your own keeps its length in another zone
        evening(16, 20, 0);
        Sleep.start(c, 90);
        long end = Sleep.at(c);
        zone("Europe/London");
        broadcast(Intent.ACTION_TIMEZONE_CHANGED);
        is(end, Sleep.at(c), "ninety minutes stay ninety minutes");

        // the clock is put right
        evening(16, 22, 40);
        Sleep.setBedtime(c, 23 * 60 + 30);
        Sleep.set(c, Sleep.MODE_BEDTIME, Sleep.at(c) + 30 * MIN, "added");
        putRight(Now.ms + 3_000L);
        is(at(17, 0, 0), Sleep.at(c), "a few seconds' correction leaves the time you added alone");
        evening(19, 23, 0);
        Sleep.setBedtime(c, 23 * 60 + 30);
        putRight(at(16, 20, 0));
        run(at(17, 7, 0));
        is("[16 23:30]", offs.toString(), "three days back: tonight, not in three days");
        evening(16, 23, 0);
        Sleep.setBedtime(c, 23 * 60 + 30);
        putRight(at(16, 18, 0));
        is(false, Sleep.active(c), "five hours back: its timer isn't there hours before its time");
        run(at(16, 22, 45));
        is(Sleep.MODE_BEDTIME, Sleep.mode(c), "but comes an hour before");
        run(at(17, 7, 0));
        is("[16 23:30]", offs.toString(), "and turns the TV off at the right time");
        evening(16, 22, 45);
        Sleep.setBedtime(c, 23 * 60 + 30);
        putRight(at(16, 23, 10));
        run(at(17, 7, 0));
        is("[16 23:30]", offs.toString(), "forward: half past eleven on the new clock");

        // a timer for a length keeps it when the clock is put right; one for a time of the day follows the clock
        for (int min : new int[] {30, -30, 24 * 60, -24 * 60}) {
            evening(16, 20, 0);
            Sleep.start(c, 90);
            run(at(16, 20, 10));
            long stop = Now.up() + 80 * MIN;
            putRight(Now.ms + min * MIN);
            is(80 * MIN, Sleep.at(c) - Now.ms, "the clock moves " + min + " minutes: eighty minutes left all the same");
            is(Sleep.clock(c, Now.ms + 80 * MIN), Sleep.label(c).substring(Sleep.label(c).length() - 5), "and the end it shows is right");
            run(Now.ms + 79 * MIN + 30_000L);
            is(1, android.widget.Toast.shown, "the notice comes a minute before the real end");
            is("[]", offs.toString(), "not off early");
            run(Now.ms + 10 * MIN);
            is("[" + clock(stop + Now.started) + "]", offs.toString(), "off after ninety minutes in all");
        }
        evening(16, 20, 0);
        Sleep.start(c, 30);
        putRight(at(16, 21, 0));
        Sleep.set(c, Sleep.mode(c), Sleep.at(c) + 15 * MIN, "added");
        putRight(at(16, 20, 0));
        is(45 * MIN, Sleep.at(c) - Now.ms, "time you add counts the same way");
        evening(16, 20, 0);
        Sleep.set(c, -1, Now.ms + 50 * MIN, "film \u00b7 " + Sleep.END);
        putRight(at(16, 20, 45));
        is(50 * MIN, Sleep.at(c) - Now.ms, "after the film: the film isn't shorter");
        evening(16, 20, 0);
        Sleep.startAt(c, at(16, 22, 0));
        putRight(at(16, 21, 0));
        is(at(16, 22, 0), Sleep.at(c), "at ten is at ten");
        run(at(16, 23, 0));
        is("[16 22:00]", offs.toString(), "on the new clock");

        // set by an older version of Vesper, which didn't note the uptime
        evening(16, 20, 0);
        Sleep.start(c, 30);
        c.prefs.edit().remove(Sleep.P_END).putString(Sleep.P_LABEL, "30 min \u00b7 20:30").apply();
        is(at(16, 20, 30), Sleep.at(c), "an older timer still counts");
        is("30 min \u00b7 20:30", Sleep.label(c), "with the label it had");

        // cancelled tonight, and tomorrow again
        evening(16, 22, 45);
        Sleep.setBedtime(c, 23 * 60 + 30);
        Sleep.stop(c);
        putRight(Now.ms + 1_000L);
        run(at(18, 7, 0));
        is("[17 23:30]", offs.toString(), "cancelled for tonight only");

        // off already: nothing happens, and the next evening is ready
        evening(16, 22, 45);
        Sleep.setBedtime(c, 23 * 60 + 30);
        PowerManager.on = false;
        run(at(17, 18, 0));
        PowerManager.on = true;
        run(at(18, 7, 0));
        is("[17 23:30]", offs.toString(), "a TV that's off stays as it is");

        if (AlarmManager.android == 12 || AlarmManager.android == 13) {
            if (shipped) onTime();
            else late();
        }
    }

    /**
     * Android 12 and 13 as Vesper comes (GitHub #8, 1.8.2): with Alarms & reminders the TV goes off on the minute, also
     * where Android brings an alarm within ten minutes at their end (the Hisense TV in #8 was ten minutes late each time).
     */
    static void onTime() {
        evening(16, 19, 0);
        AlarmManager.windowDelay = 10 * MIN;
        Sleep.setBedtime(c, 20 * 60 + 30);
        run(at(16, 23, 0));
        is("[16 20:30]", offs.toString(), "Bedtime turns the TV off at the time you set");

        evening(16, 19, 0);
        AlarmManager.windowDelay = 10 * MIN;
        Sleep.setBedtime(c, 20 * 60 + 30);
        run(at(16, 20, 0)); // the timer is set
        vesperStops();
        run(at(16, 23, 0));
        is("[16 20:30]", offs.toString(), "also when Android has stopped Vesper before then");

        evening(16, 20, 0);
        AlarmManager.windowDelay = 10 * MIN;
        Sleep.start(c, 30);
        run(at(16, 20, 29) + 30_000L);
        is(1, android.widget.Toast.shown, "the one-minute notice comes on time");
        run(at(16, 23, 0));
        is("[16 20:30]", offs.toString(), "a 30-minute timer turns the TV off after 30 minutes");
    }

    /**
     * Android 12 and 13 with Alarms & reminders switched off (as with 1.8.1; Codex's 1.8.1 review): the timer has only
     * the alarm within ten minutes, so it can come after its time. Until it does, the timer still runs: what you do in those minutes counts.
     */
    static void late() {
        for (long late : new long[] {0, 5 * MIN}) {
            String how = " (the alarm " + (late == 0 ? "at the start of its window" : "five minutes into it") + ")";
            long after = at(16, 20, 30) + (late == 0 ? 5_000L : MIN); // just after the time, before the alarm comes

            evening(16, 19, 0);
            AlarmManager.windowDelay = late;
            Sleep.setBedtime(c, 20 * 60 + 30);
            run(after);
            is(true, Sleep.active(c), "Bedtime's timer still runs just after its time" + how);
            Sleep.setBedtime(c, -1);
            run(at(16, 23, 0));
            is("[]", offs.toString(), "Bedtime turned off then: the TV stays on" + how);

            evening(16, 20, 0);
            AlarmManager.windowDelay = late;
            Sleep.setBedtime(c, 21 * 60);
            Sleep.startAt(c, at(16, 20, 30));
            run(after);
            Sleep.arm(c); // Home comes up
            is(1, Sleep.mode(c), "Home coming up doesn't put Bedtime's timer in the place of yours" + how);
            run(at(16, 23, 0));
            is(late == 0 ? "[16 20:30]" : "[16 20:35]", offs.toString(), "yours still turns the TV off, when its alarm comes" + how);
        }

        evening(16, 20, 0);
        AlarmManager.windowDelay = 5 * MIN;
        Sleep.start(c, 30);
        run(at(16, 21, 0));
        is(0, android.widget.Toast.shown, "a one-minute notice that comes after the time says nothing");
        is("[16 20:35]", offs.toString(), "and the TV goes off when the alarm comes");

        evening(16, 20, 0);
        Sleep.start(c, 30);
        c.alarms.all.clear(); // an alarm that never comes (Vesper was stopped)
        Now.ms = at(16, 20, 44);
        is(true, Sleep.active(c), "a timer whose alarm is gone shows for the quarter of an hour it could still come");
        Now.ms = at(16, 20, 46);
        is(false, Sleep.active(c), "and then it's over, as a signal that late would do nothing");
    }
}""",
}


def asks_up_to():
    """The newest Android the manifest asks Alarms & reminders on: only 12 and 13, so 14 and newer stay as they were."""
    manifest = (root / "launcher/AndroidManifest.xml").read_text(encoding="utf-8")
    asks = re.findall(r'<uses-permission android:name="android\.permission\.SCHEDULE_EXACT_ALARM"( android:maxSdkVersion="(\d+)")? />', manifest)
    if not asks:
        return 0
    if asks[0][1] != "33":
        sys.exit("FAIL: Vesper asks for Alarms & reminders up to Android 13 only (maxSdkVersion 33), not " + (asks[0][1] or "on every version"))
    return 13


def run():
    home = os.environ.get("JAVA_HOME")
    tool = lambda n: str(Path(home) / "bin" / n) if home else n
    work = Path(tempfile.mkdtemp(prefix="vesper-sleep-"))
    try:
        for name, text in FAKES.items():
            f = work / "src" / name
            f.parent.mkdir(parents=True, exist_ok=True)
            f.write_text(text.replace("@@ASKS@@", str(asks_up_to())), encoding="utf-8")
        pkg = work / "src/com/vesper/home"
        ids = set()
        for name in ("Sleep.java", "SleepReceiver.java"):
            text = (src / name).read_text(encoding="utf-8")
            ids |= set(re.findall(r"R\.string\.(\w+)", text))
            (pkg / name).write_text(text.replace("System.currentTimeMillis()", "Now.get()"), encoding="utf-8")
        (pkg / "R.java").write_text("package com.vesper.home; class R { static class string { static final int "
                                    + ", ".join(f"{n} = {i}" for i, n in enumerate(sorted(ids))) + "; } }", encoding="utf-8")
        files = [str(p) for p in (work / "src").rglob("*.java")]
        subprocess.run([tool("javac"), "-nowarn", "-encoding", "UTF-8", "-d", str(work / "out"), *files], check=True)
        done = subprocess.run([tool("java"), "-cp", str(work / "out"), "com.vesper.home.Probe"])
        sys.exit(done.returncode)
    finally:
        shutil.rmtree(work, ignore_errors=True)


run()
