"""Runs Apps.start and Apps.mayOpen on three made-up TVs: an ordinary one, a Fire TV and one without settings.

On a Fire TV, Back from the TV's settings ended on Amazon's home screen, and Sound opened the wrong page (seen on Fire OS
8). Since 1.9.2 Vesper goes over Amazon's home when that comes up, but not when one of these pages brought it: FireHome is
the app's own, too. Then the Home button service's own handler, window by window: after a crash, and on a Fire TV that
takes its time to bring Vesper up. Android is a small stand-in. What it can't tell: where Back goes on a real TV, and
which windows a real one reports.
"""
from pathlib import Path
import os
import shutil
import subprocess
import sys
import tempfile

root = Path(__file__).resolve().parents[2]
apps = (root / "launcher/src/com/vesper/home/Apps.java").read_text(encoding="utf-8")
service = (root / "launcher/src/com/vesper/home/HomeButtonService.java").read_text(encoding="utf-8")


def block(text, start):
    """A whole member, from its first line to the brace that closes it."""
    i = text.index(start)
    depth, j = 0, text.index("{", i)
    while True:
        depth += {"{": 1, "}": -1}.get(text[j], 0)
        j += 1
        if depth == 0:
            return text[i:j]


PROBE = """package com.vesper.home;
import java.util.*;

class Settings { static final String ACTION_SETTINGS = "android.settings.SETTINGS"; }
class Intent {
    static final int FLAG_ACTIVITY_NEW_TASK = 1, FLAG_ACTIVITY_CLEAR_TASK = 2;
    final String action; String name; int flags;
    Intent() { this(null); }
    Intent(String a) { action = a; }
    String getAction() { return action; }
    Intent setClassName(String pkg, String cls) { name = cls; return this; }
    Intent addFlags(int f) { flags |= f; return this; }
}
class SystemClock { static long now; static long uptimeMillis() { return now; } }
class ActivityInfo { String permission; }
class ResolveInfo { ActivityInfo activityInfo; }
class PackageManager {
    static final int MATCH_DEFAULT_ONLY = 65536, PERMISSION_GRANTED = 0;
    final Map<String, ResolveInfo> pages = new HashMap<>();
    void page(String action, String permission) { ResolveInfo r = new ResolveInfo(); r.activityInfo = new ActivityInfo(); r.activityInfo.permission = permission; pages.put(action, r); }
    ResolveInfo resolveActivity(Intent i, int flags) { return flags == MATCH_DEFAULT_ONLY ? pages.get(i.action) : null; }
}
class Context {
    final PackageManager pm = new PackageManager(); final Set<String> has = new HashSet<>(), mine = new HashSet<>();
    final List<Intent> tried = new ArrayList<>(); Intent opened;
    PackageManager getPackageManager() { return pm; }
    int checkSelfPermission(String p) { return mine.contains(p) ? 0 : -1; }
    static final int MODE_PRIVATE = 0;
    Context getSharedPreferences(String n, int m) { return this; } Context edit() { return this; } Context putBoolean(String k, boolean b) { return this; } void apply() {}
    void startActivity(Intent i) {
        tried.add(i);
        if (!has.contains(i.name != null ? i.name : i.action)) throw new RuntimeException("no such page, or not for Vesper");
        opened = i;
    }
}
class Apps {
    static final String ADD_ACCESSORY = "@ACCESSORY@";
@APPS@
}
class AccessibilityEvent {
    static final int TYPE_WINDOW_STATE_CHANGED = 32;
    final String pkg, cls;
    AccessibilityEvent(String p, String c) { pkg = p; cls = c; }
    int getEventType() { return TYPE_WINDOW_STATE_CHANGED; }
    CharSequence getPackageName() { return pkg; } CharSequence getClassName() { return cls; }
}
class KeyEvent { static final int KEYCODE_BUTTON_12 = 199; }
class Log { static void i(String tag, String line) {} }
class SafeActivity {}
class Remap { // the Netflix button of a Shield: never pressed here
    static final int AFTER_JOB = 1, AFTER_BACK = 2; static final String NOTHING = "";
    static int afterNetflixButton(String p, long ms, String job, boolean done, int bounces, boolean quiet) { throw new AssertionError("no Netflix button here"); }
}
/** The Home button service, with its own handler and the real FireHome; {@code brought}: how often it put Vesper in front. */
class Service extends Context {
    static final String TAG = "", STATE = "", K_IN_FRONT = "";
    static boolean homeUp;
    final FireHome fireHome = new FireHome();
    String lastApp, lastCls, appAtPress, clsAtPress, netflixJob; long netflixKeyAt; boolean netflixJobDone; int bounces, brought;
    void openVesper() { brought++; }
    String getPackageName() { return VESPER; }
    void bounceBack(String p, String c) {} void doJob(int key, String job) {} boolean quietNetflix() { return false; }
    boolean isActivity(String pkg, String cls) { return cls.contains("Activity"); }
@SERVICE@

    static final String FILM = "com.netflix.ninja", VESPER = "com.vesper.home";
    void window(String pkg, String cls) { onAccessibilityEvent(new AccessibilityEvent(pkg, cls)); }
    void film() { SystemClock.now += 60000; noteHomeInFront(this, false); window(FILM, FILM + ".MainActivity"); }
    void amazon(long after) { SystemClock.now += after; window(FireHome.LAUNCHER, FireHome.LAUNCHER + ".ui.HomeActivity_vNext"); }
    void vesper(long after) { SystemClock.now += after; noteHomeInFront(this, true); window(VESPER, VESPER + ".HomeActivity"); }
    void away() { noteHomeInFront(this, false); }
}
public class Probe {
    static int n;
    static void eq(Object want, Object got, String what) { n++; if (!Objects.equals(want, got)) { System.out.println("FAIL " + what + ": wanted " + want + ", got " + got); System.exit(1); } }
    static final String AMAZON = "com.amazon.tv.launcher.ui.MainSettingsActivity", WIFI = "android.settings.WIFI_SETTINGS", SOUND = "android.settings.SOUND_SETTINGS";
    static final int FRESH = Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK;
    public static void main(String[] x) {
        Context fire = new Context(), tv = new Context(), bare = new Context();
        fire.has.addAll(Arrays.asList(AMAZON, Settings.ACTION_SETTINGS, WIFI)); tv.has.addAll(Arrays.asList(Settings.ACTION_SETTINGS, WIFI, SOUND));

        eq(true, Apps.start(fire, new Intent(Settings.ACTION_SETTINGS)), "Fire TV: settings open");
        eq(AMAZON, fire.opened.name, "Fire TV: by name, not through Amazon's home");
        eq(FRESH, fire.opened.flags, "Fire TV: a fresh page");
        eq(1, fire.tried.size(), "Fire TV: opened once");
        eq(true, Apps.start(fire, new Intent(WIFI)), "Fire TV: Wi-Fi opens");
        eq(WIFI, fire.opened.action, "Fire TV: Wi-Fi is still its own page");
        eq(2, fire.tried.size(), "Fire TV: Wi-Fi in one go");

        eq(true, Apps.start(tv, new Intent(Settings.ACTION_SETTINGS)), "other TVs: settings open");
        eq(Settings.ACTION_SETTINGS, tv.opened.action, "other TVs: the ordinary request");
        eq(FRESH, tv.opened.flags, "other TVs: a fresh page");
        eq(false, Apps.start(bare, new Intent(Settings.ACTION_SETTINGS)), "no settings at all: says so");
        eq(2, bare.tried.size(), "no settings at all: two tries, then it stops");

        tv.has.add(Apps.ADD_ACCESSORY);
        eq(true, Apps.start(tv, new Intent(Apps.ADD_ACCESSORY)), "a Shield: its page to add a remote or headphones opens");
        eq(FRESH, tv.opened.flags, "and fresh, so Back is Vesper again");

        // 1.9.2: what these pages bring up isn't Home
        FireHome home = new FireHome();
        for (String page : new String[] {Settings.ACTION_SETTINGS, WIFI}) {
            SystemClock.now += 60000;
            Apps.start(fire, new Intent(page));
            eq("other", home.leave(false, "com.vesper.home", SystemClock.now + 800), "Fire TV: Amazon's home, on its way to " + page + ", stays");
            eq(null, home.leave(false, "com.amazon.tv.settings.v2", SystemClock.now + 30000), "Fire TV: Home from there is Vesper");
        }
        SystemClock.now += 60000;
        Apps.start(fire, new Intent("android.intent.action.VIEW"));
        eq(null, home.leave(false, "com.vesper.home", SystemClock.now + 800), "Fire TV: a film opened just before says nothing about Home");

        fire.pm.page(WIFI, null); fire.pm.page(SOUND, "amazon.only");
        eq(true, Apps.mayOpen(fire, WIFI), "a page for everyone is offered");
        eq(false, Apps.mayOpen(fire, SOUND), "a page Vesper may not open is left out");
        fire.mine.add("amazon.only");
        eq(true, Apps.mayOpen(fire, SOUND), "with the permission it's offered");
        eq(false, Apps.mayOpen(bare, WIFI), "a page that isn't there is left out");
        afterACrash();
        homeTwice();
        System.out.println("PASS: " + n + " checks on opening the TV's settings pages");
    }

    /** The plain screen after a crash: Home leaves you on Amazon's home, however often that speaks up. */
    static void afterACrash() {
        for (int again : new int[] {100, 1000, 2900, 3100, 20000}) {
            Service s = new Service();
            s.film();
            s.window(Service.VESPER, SafeActivity.class.getName());
            s.amazon(5000);
            eq(0, s.brought, "after a crash: Home leaves you on Amazon's home");
            s.amazon(again);
            eq(0, s.brought, "and its second word " + again + " ms later doesn't bring Vesper back over it");
            s.amazon(1000);
            eq(0, s.brought, "nor a third");
            s.film(); s.amazon(60000);
            eq(1, s.brought, "an app from there, then Home: Vesper again");
            s = new Service();
            s.window(Service.VESPER, SafeActivity.class.getName());
            s.amazon(5000); s.vesper(9000); s.away(); s.amazon(60000);
            eq(1, s.brought, "Vesper opened from there: Home is Vesper's again too");
        }
    }

    /** Home, and Home again as soon as Vesper is there, is the way to Amazon's home, also when Vesper takes long. */
    static void homeTwice() {
        for (int start : new int[] {200, 1200, 2900, 3500, 5000, 9000}) {
            Service s = new Service();
            s.film(); s.amazon(60000);
            eq(1, s.brought, "Home in an app: Vesper");
            if (start > 1000) { s.amazon(1000); eq(1, s.brought, "a second word while Vesper is still on its way: once is enough"); }
            s.vesper(start > 1000 ? start - 1000 : start);
            s.amazon(100);
            eq(1, s.brought, "a late word, Vesper in front: nothing");
            s.away(); s.amazon(1400);
            eq(1, s.brought, "Home again 1.5 s after Vesper came up, which took " + start + " ms: Amazon's home stays");
            s.amazon(1000);
            eq(1, s.brought, "and stays, its second word there too");
            s.film(); s.amazon(60000); s.vesper(start); s.away(); s.amazon(FireHome.SOON_MS);
            eq(3, s.brought, "not so quick: Home as always, " + start);
        }
        Service s = new Service(); // the last one above never got on screen
        s.film(); s.vesper(60000); s.away(); s.amazon(1000);
        eq(1, s.brought, "Vesper came up by itself (Back from a film): the first Home is just Home, also after one that never arrived");
        s.vesper(500); s.away(); s.film(); s.vesper(60000); s.away(); s.amazon(1000);
        eq(2, s.brought, "and one that did arrive counts once");
        s = new Service(); // Home, Vesper's Settings at once, Back from it within half a minute
        s.film(); s.amazon(60000); s.vesper(500); s.away(); SystemClock.now += 2000; s.window(Service.VESPER, Service.VESPER + ".SettingsActivity");
        s.vesper(8000); s.away(); s.amazon(1000);
        eq(2, s.brought, "back in Vesper a second time by itself: the next Home is just Home");
        s = new Service(); // sent for, but another app came up first; then back in Vesper by yourself (Codex's fifth look)
        s.film(); s.amazon(60000); SystemClock.now += 1000; s.window(Service.FILM, Service.FILM + ".MainActivity");
        s.vesper(7000); s.away(); s.amazon(1000);
        eq(2, s.brought, "one that was overtaken doesn't count: the next Home is just Home");
        s = new Service(); // a keyboard or a dialog, or another of Amazon's own screens, isn't another app
        s.film(); s.amazon(60000); SystemClock.now += 500; s.window("com.android.systemui", "android.app.Dialog"); s.window(FireHome.LAUNCHER, FireHome.LAUNCHER + ".ui.SplashActivity");
        s.vesper(5000); s.away(); s.amazon(1400);
        eq(1, s.brought, "still on its way then: Home again leaves you on Amazon's home");
        s = new Service(); // an older copy of Home says late that it's gone, while the new one is still on its way
        s.film(); s.amazon(60000); SystemClock.now += 100; s.away();
        s.vesper(5000); s.away(); s.amazon(1400);
        eq(1, s.brought, "leaving isn't arriving: Home again counts from when Vesper is there");
    }
}
""".replace("@ACCESSORY@", apps.split('ADD_ACCESSORY = "')[1].split('"')[0]).replace("@APPS@", "\n".join(
    block(apps, s) for s in ("static boolean start(Context c, Intent i) {", "static boolean ownPage(", "static boolean mayOpen("))).replace("@SERVICE@", "\n".join(block(service, s) for s in (
    "private static final String[][] STOCK_HOME_SCREENS = {", "static boolean isStockHomeScreen(", "static void noteHomeInFront(",
    "public void onAccessibilityEvent(")).replace("}\nstatic boolean", "};\nstatic boolean").replace("android.util.Log", "Log"))

java = os.environ.get("JAVA_HOME")
tool = lambda name: os.path.join(java, "bin", name) if java else shutil.which(name)
with tempfile.TemporaryDirectory() as d:
    (Path(d) / "Probe.java").write_text(PROBE, encoding="utf-8")
    subprocess.run([tool("javac"), "-nowarn", "-encoding", "UTF-8", "-d", d, str(Path(d) / "Probe.java"),
                    str(root / "launcher/src/com/vesper/home/FireHome.java")], check=True)
    sys.exit(subprocess.run([tool("java"), "-cp", d, "com.vesper.home.Probe"]).returncode)
