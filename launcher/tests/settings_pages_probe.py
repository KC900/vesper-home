"""Runs Apps.start and Apps.mayOpen on three made-up TVs: an ordinary one, a Fire TV and one without settings.

On a Fire TV, Back from the TV's settings ended on Amazon's home screen, and Sound opened the wrong page (seen on Fire OS
8). The methods are the app's own, Android is a small stand-in. What it can't tell: where Back goes on a real TV.
"""
from pathlib import Path
import os
import shutil
import subprocess
import sys
import tempfile

root = Path(__file__).resolve().parents[2]
apps = (root / "launcher/src/com/vesper/home/Apps.java").read_text(encoding="utf-8")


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

        fire.pm.page(WIFI, null); fire.pm.page(SOUND, "amazon.only");
        eq(true, Apps.mayOpen(fire, WIFI), "a page for everyone is offered");
        eq(false, Apps.mayOpen(fire, SOUND), "a page Vesper may not open is left out");
        fire.mine.add("amazon.only");
        eq(true, Apps.mayOpen(fire, SOUND), "with the permission it's offered");
        eq(false, Apps.mayOpen(bare, WIFI), "a page that isn't there is left out");
        System.out.println("PASS: " + n + " checks on opening the TV's settings pages");
    }
}
""".replace("@ACCESSORY@", apps.split('ADD_ACCESSORY = "')[1].split('"')[0]).replace("@APPS@", "\n".join(
    block(apps, s) for s in ("static boolean start(Context c, Intent i) {", "static boolean ownPage(", "static boolean mayOpen(")))

java = os.environ.get("JAVA_HOME")
tool = lambda name: os.path.join(java, "bin", name) if java else shutil.which(name)
with tempfile.TemporaryDirectory() as d:
    (Path(d) / "Probe.java").write_text(PROBE, encoding="utf-8")
    subprocess.run([tool("javac"), "-nowarn", "-encoding", "UTF-8", "-d", d, str(Path(d) / "Probe.java")], check=True)
    sys.exit(subprocess.run([tool("java"), "-cp", d, "com.vesper.home.Probe"]).returncode)
