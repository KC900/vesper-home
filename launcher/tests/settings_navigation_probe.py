from pathlib import Path
import os
import shutil
import subprocess
import tempfile

root = Path(__file__).resolve().parents[2]
source = root / "launcher/src/com/vesper/home/SettingsActivity.java"
menu_source = (root / "launcher/src/com/vesper/home/GlassMenu.java").read_text()

def method(text, signature):
    a = text.index(signature)
    start = text.index("{", a)
    depth = 1
    i = start + 1
    while depth:
        if text[i] == "{":
            depth += 1
        elif text[i] == "}":
            depth -= 1
        i += 1
    return text[a:i]

menu_overloads = "\n".join(method(menu_source, s) for s in [
    "    void show(String title, String[] options, int initialFocus, final Pick pick)",
    "    void show(String title, String message, String[] options, int danger, final Pick pick)"
])

stub = r'''
import java.util.*;
public class NavProbe {
    static class View {
        java.util.function.Consumer<View> click;
        void setOnClickListener(java.util.function.Consumer<View> r) { click = r; }
        void click() { click.accept(this); }
        boolean hasFocus() { return true; }
    }
    static class LinearLayout extends View {
        static class LayoutParams { LayoutParams(int a,int b) {} }
        void addView(Object a,Object b) {}
    }
    static class TextView extends View {
        void setSingleLine(boolean b) {}
        void setEllipsize(Object b) {}
        void setGravity(int n) {}
        void setPadding(int a,int b,int c,int d) {}
        void setMaxWidth(int n) {}
        void setText(Object o) {}
        void setBackground(Object o) {}
        void setTextColor(int n) {}
    }
    static class U {
        static final int WRAP=-2; static final Object MED=null;
        static int s(int n) { return n; }
        static Object llp(int a,int b,int c,int d,int e,int f) { return null; }
    }
    static class TextUtils { static class TruncateAt { static final Object END=null; } }
    static class Gravity { static final int END=5; }
    static class Streaming { static void dropOpening() {} } // a menu calls off a film on its way (moved_on_probe.py plays that)
    static class SpannableStringBuilder {
        StringBuilder s=new StringBuilder();
        SpannableStringBuilder append(CharSequence t) { s.append(t); return this; }
    }
    interface Label { CharSequence of(int n,String label); }
    interface Num { int get(); }
    static class GlassMenu { interface Pick extends Menu.Pick { } }
    static class Prefs {
        int value=117;
        int getInt(String key,int fallback) { return value; }
        Prefs edit() { return this; }
        Prefs putInt(String k,int n) { value=n; return this; }
        void apply() {}
    }
    static class AppSize { String pkg,label; long total; AppSize(String p) {pkg=p;label=p;total=42;} }
    static class Formatter { static String formatShortFileSize(Object c,long n) { return ""+n; } }
    static class Intent { Intent(String a,Uri u) { uri=u; } Uri uri; }
    static class Uri { String value; static Uri parse(String s) { Uri u=new Uri();u.value=s;return u;} }
    static class Settings { static final String ACTION_APPLICATION_DETAILS_SETTINGS="app-info"; }
    static class Apps { static String opened; static boolean start(Object c,Intent i) {opened=i.uri.value;return true;} }
    static class SettingsIndex {
        static final Definition BIGGEST=new Definition();
        static class Definition { String title() {return "Biggest apps";} String help() {return "Sizes";} }
    }
    static class Menu {
        interface Pick { void onPick(int n); }
        int initialFocus, danger; Pick pick;
        void showInternal(String t,String message,String[] options,int f,int d,Pick p) {
            initialFocus=f;danger=d;pick=p;
        }
        //OVERLOADS
    }
    final Prefs prefs=new Prefs();
    final Menu glassMenu=new Menu();
    final List<Runnable> refreshers=new ArrayList<>();
    final Map<String,Label> labelFns=new HashMap<>();
    List<AppSize> bigApps=new ArrayList<>();
    boolean remeasureOnResume;
    LinearLayout rowBase(String title,String subtitle,boolean personal) {return new LinearLayout();}
    TextView settingsText(Object ctx,String t,float size,int colour,Object font) {return new TextView();}
    void focusStyle(View row,TextView value) {}
    void refreshAll() {}
    static String dot(String... parts) {return String.join(" ",parts);}
    //METHODS
    public static void main(String[] args) {
        NavProbe p=new NavProbe();
        LinearLayout row=p.choice("Size","Choose size","ui_size",100,new int[]{87,100,117},new String[]{"Compact","Normal","Large"},false);
        row.click();
        System.out.println("picker initialFocus="+p.glassMenu.initialFocus+" danger="+p.glassMenu.danger);
        if(p.glassMenu.initialFocus!=2 || p.glassMenu.danger!=-1)throw new AssertionError("current selection must have focus without warning colour");
        p.glassMenu.pick.onPick(p.glassMenu.initialFocus);
        System.out.println("OK without moving leaves size="+p.prefs.value);
        p.prefs.value=99; row.click(); // saved by a layout that offers other sizes
        if(p.glassMenu.initialFocus!=1)throw new AssertionError("a saved value the row doesn't offer opens on the default");
        p.prefs.value=117;
        p.bigApps.add(new AppSize("displayed-app"));
        p.openBiggestAppsMenu();
        p.bigApps=new ArrayList<>(Arrays.asList(new AppSize("replacement-app")));
        p.glassMenu.pick.onPick(0);
        System.out.println("App info for displayed option="+Apps.opened);
        if(args[0].equals("improved") && (p.prefs.value!=117 || p.glassMenu.danger!=-1 || !"package:displayed-app".equals(Apps.opened)))
            throw new AssertionError("Navigation regression");
        p.bigApps=new ArrayList<>(Arrays.asList(new AppSize("first"),new AppSize("second")));
        p.openBiggestAppsMenu();
        p.bigApps.clear();
        p.glassMenu.pick.onPick(1);
        if(!"package:second".equals(Apps.opened))throw new AssertionError("Shrinking measurement changed the selected app");
        System.out.println("PASS: Settings picker selection and storage callbacks");
    }
}
'''

methods = "\n".join(method(source.read_text(), s) for s in [
    "    private LinearLayout choice(final String title, final String subtitle, final String key, final int def,\n",
    "    private LinearLayout choice(final String title, final String subtitle, final String key, final int def, final Num now,",
    "    static int indexOf(int[] a, int v, int def)",
    "    private static int indexOf(int[] a, int v)",
    "    private void openBiggestAppsMenu()"
])
code = stub.replace("//OVERLOADS", menu_overloads).replace("//METHODS",methods)
code = code.replace("android.net.Uri.parse","Uri.parse")
java_home = os.environ.get("JAVA_HOME")
javac = str(Path(java_home)/"bin/javac") if java_home else shutil.which("javac")
java = str(Path(java_home)/"bin/java") if java_home else shutil.which("java")
if not javac or not java:
    raise SystemExit("Settings navigation probe needs a JDK on PATH or JAVA_HOME")
with tempfile.TemporaryDirectory(prefix="vesper-settings-probe-") as work:
    folder=Path(work)
    (folder/"NavProbe.java").write_text(code, encoding="utf-8")
    subprocess.run([javac,"-encoding","UTF-8","NavProbe.java"],cwd=folder,check=True)
    subprocess.run([java,"NavProbe","improved"],cwd=folder,check=True)


# ---- 1.9.1: rows that hide, the two folds, your place on a page and Search, on the real pages' own code
import re
from html import unescape

settings_source = source.read_text(encoding="utf-8")


def resources():
    """R and Tr made from strings.xml, so SettingsIndex runs as it is, with its English texts."""
    xml = (root / "launcher/res/values/strings.xml").read_text(encoding="utf-8")
    xml = re.sub(r"<!--.*?-->", "", xml, flags=re.S)
    texts = [(n, unescape(t).replace("\\'", "'").replace('\\"', '"')) for n, t in re.findall(r'<string name="(\w+)"[^>]*>(.*?)</string>', xml, re.S)]
    plurals = re.findall(r'<plurals name="(\w+)"', xml)
    quote = lambda t: '"' + t.replace("\\", "\\\\").replace('"', '\\"').replace("\n", "\\n") + '"'
    r = "final class R {\n static final class string {\n" + "".join("  static final int %s = %d;\n" % (n, i) for i, (n, _) in enumerate(texts, 1)) + " }\n"
    r += " static final class plurals {\n" + "".join("  static final int %s = %d;\n" % (n, i) for i, n in enumerate(plurals, 9001)) + " }\n}\n"
    halves = [texts[i:i + 400] for i in range(0, len(texts), 400)] # one method can't hold them all
    tr = "final class Tr {\n static final java.util.List<String> T = new java.util.ArrayList<>(java.util.Arrays.asList(\"\"));\n"
    tr += "".join(" private static void t%d() {%s}\n" % (i, "".join("T.add(%s);" % quote(t) for _, t in h)) for i, h in enumerate(halves))
    tr += " static { %s }\n" % " ".join("t%d();" % i for i in range(len(halves)))
    tr += " static String t(int id) { return T.get(id); }\n static String en(int id) { return T.get(id); }\n"
    tr += ' static String s(int id, Object... a) { return a.length == 0 ? T.get(id) : String.format(T.get(id), a); }\n static String n(int id, int n) { return n + "x"; }\n}\n'
    return r + tr


STUBS = r'''
class View {
    static final int VISIBLE = 0, GONE = 8;
    static View focused; // the highlight; null once its row is gone, when Android picks a place of its own
    int visibility; boolean focusable; Object tag; ViewGroup parent; LinearLayout.LayoutParams params; Click click; float turned;
    interface Click { void on(View v); }
    boolean shown() { for (View v = this; v != null; v = v.parent) if (v.visibility != VISIBLE) return false; return true; }
    boolean requestFocus() {
        if (!focusable || !shown()) return false;
        focused = this;
        if (FoldsProbe.moved != null) FoldsProbe.moved.on(null, this);
        return true;
    }
    boolean hasFocus() { return focused == this; }
    boolean isAttachedToWindow() { return parent != null; }
    boolean isSelected() { return false; }
    boolean isFocusable() { return focusable; }
    int getVisibility() { return visibility; }
    void setVisibility(int v) { visibility = v; if (focused != null && !focused.shown()) focused = null; }
    Object getTag() { return tag; }
    LinearLayout.LayoutParams getLayoutParams() { return params; }
    void setLayoutParams(LinearLayout.LayoutParams p) { params = p; }
    void setOnClickListener(Click c) { click = c; }
    void setRotation(float r) { turned = r; }
    ViewGroup getParent() { return parent; }
}
class ViewGroup extends View {
    final List<View> kids = new ArrayList<>();
    void addView(View v, LinearLayout.LayoutParams p) { v.parent = this; v.params = p; kids.add(v); }
    int getChildCount() { return kids.size(); }
    View getChildAt(int i) { return kids.get(i); }
}
class LinearLayout extends ViewGroup { static class LayoutParams { int leftMargin; } }
class TextView extends View {
    CharSequence text; void setText(CharSequence t) { text = t; } void setSingleLine(boolean b) {} void setEllipsize(Object o) {}
    void setGravity(int g) {} void setPadding(int a, int b, int c, int d) {} void setMaxWidth(int w) {}
}
class TextUtils { static class TruncateAt { static final Object END = null; } }
class Gravity { static final int END = 0; }
class Toast { static final int LENGTH_LONG = 1; }
class Formatter { static String formatShortFileSize(Object c, long n) { return n + " GB"; } }
class V { static int dp(int n) { return n; } static final String P_SIZE = "ui_size"; }
class Intent { Intent(String a) {} Intent(Object a, Class<?> b) {} }
class GuideActivity {}
class Settings {
    static final String ACTION_SETTINGS = "", ACTION_WIFI_SETTINGS = "";
    static class Global { static String getString(Object r, String k) { return null; } }
}
class U {
    static final Object MED = null; static final int WRAP = -2;
    static final String P_SPOT_TYPE = "a", P_SPOT_MIN_RATING = "b", P_HERO_SECS = "c", P_SPOT_REFRESH = "d", P_SPOT_MIX_FY = "e", P_FY_ON = "f",
            P_HERO_FILL = "g", P_OPENED = "op", P_LIVE_HOME = "h";
    static int s(float n) { return (int) n; }
    static LinearLayout.LayoutParams llp(int w, int h, int l, int t, int r, int b) { return new LinearLayout.LayoutParams(); }
    static boolean isXgimi() { return FoldsProbe.xgimi; }
    static Prefs prefs(Object c) { return FoldsProbe.prefs; }
    static boolean isValidNextDnsId(String s) { return true; }
    static String playerPkg(Object c) { return ""; }
}
class Prefs {
    final Map<String, Object> m = new HashMap<>();
    int getInt(String k, int d) { return m.containsKey(k) ? (Integer) m.get(k) : d; }
    boolean getBoolean(String k, boolean d) { return m.containsKey(k) ? (Boolean) m.get(k) : d; }
    String getString(String k, String d) { return m.containsKey(k) ? (String) m.get(k) : d; }
}
class Glyphs { static Object appIcon(Object c, String p, int s) { return null; } static CharSequence with(Object i, CharSequence t) { return t; } }
class SpotSource { static boolean own; static boolean own(Object c) { return own; } static String name(Object c) { return ""; } }
class Playlist { static boolean set; static boolean configured(Object c) { return set; } }
class Apps { static String guide; static String liveTvApp(Object c) { return guide; } static boolean start(Object c, Intent i) { return true; } }
class Finish { static final String[] NAMES = {"Frost"}; static final String P_KIND = "finish"; static final int FROST = 0; static int of(int n) { return n; } }

public class FoldsProbe {
    interface Text { CharSequence get(); }
    interface On { boolean get(); }
    interface Moved { void on(View was, View now); }
    static class Tree { void addOnGlobalFocusChangeListener(Moved m) { moved = m; } }
    static class Root { Tree getViewTreeObserver() { return new Tree(); } }
    static Moved moved; static boolean xgimi, recs = true; static final Prefs prefs = new Prefs();
    static final String TVREC = "rec";
    final Root root = new Root();
    final LinearLayout list = new LinearLayout();
    final List<Runnable> refreshers = new ArrayList<>();
    final Map<View, String> rowHelp = new HashMap<>();
    final TextView helpText = new TextView(), railSystemBtn = new TextView(), railSleepBtn = new TextView();
    final Map<String, String> places = new HashMap<>(); final Set<String> openFolds = new HashSet<>();
    final Map<View, String> foldOf = new HashMap<>(); final Map<View, Boolean> applies = new HashMap<>();
    static final String FOLD_SPOT = "spotlight", FOLD_TV = "tv";
    boolean rebuilding; String page = "", said;
    FoldsProbe() { //LISTENER
    }
    void selectCategory(String cat, boolean f) {
        page = cat; list.kids.clear(); refreshers.clear(); foldOf.clear(); applies.clear();
        if (View.focused != null) View.focused = null;
        if ("spotlight".equals(cat)) buildSpotlight(); else if ("sources".equals(cat)) buildSources(); else if ("device".equals(cat)) buildDevice(); else buildLook();
        refreshAll();
    }
    void buildLook() {
        action(SettingsIndex.BACKDROP, null, null);
        final View wallpapersRow = action(SettingsIndex.WALLPAPERS, null, null);
        //WALLPAPERS
    }
    boolean photos; boolean photosBackdrop() { return photos; }
    void refreshAll() { for (Runnable r : refreshers) r.run(); }
    void section(String t) { TextView v = new TextView(); v.tag = "# " + t; list.addView(v, new LinearLayout.LayoutParams()); }
    LinearLayout rowBase(String title, String help) { LinearLayout r = new LinearLayout(); r.focusable = true; r.tag = title; list.addView(r, new LinearLayout.LayoutParams()); return r; }
    LinearLayout action(SettingsIndex.Def d, Text t, Runnable r) { return rowBase(d.title(), ""); }
    LinearLayout action(String title, String help, Text t, Runnable r) { return rowBase(title, help); }
    LinearLayout choice(SettingsIndex.Def d, String key, int def, int[] v, String[] l) { return rowBase(d.title(), ""); }
    View toggle(SettingsIndex.Def d, String key, boolean def) { return rowBase(d.title(), ""); }
    TextView settingsText(Object c, String t, float s, int col, Object f) { return new TextView(); }
    void focusStyle(View row, TextView v) {}
    void cancelPendingFocus() {} void postFocus(View host, Runnable r) { r.run(); } void say(String s, int n) { said = s; }
    String device() { return ""; }
    static String dot(String... p) { return String.join(" · ", p); }
    static boolean isDescendantOf(View v, View p) { for (; v != null; v = v.parent) if (v == p) return true; return false; }
    View findByTagPrefix(ViewGroup r, String p) { return null; }
    // what the rows do and say, not looked at here
    void pickSpotSource() {} void pickContentLang() {} void pickContentRegion() {} void pickSecondRegion() {} void addonsMenu() {} void pickShelfLists() {}
    String contentLangLabel() { return ""; } String contentRegionLabel() { return ""; } String secondRegionLabel() { return ""; } String addonsLabel() { return ""; } String shelfListsLabel() { return ""; }
    CharSequence playerChoiceLabel() { return ""; } void pickPlayerChoice() {} String fillAppsLabel() { return ""; } void pickFillApps() {} void buildNuvioStatus() { action(SettingsIndex.CW_ACCESS, null, null); }
    String liveOpensLabel() { return ""; } void pickLiveOpens() {} void startActivity(Intent i) {} String playlistHelp() { return ""; } CharSequence playlistValue() { return ""; } void playlistMenu() {}
    void installLiveTv() {} String hiddenItemsLabel() { return ""; } void openHiddenItemsMenu() {}
    boolean fireTv() { return false; } String rowHelp(SettingsIndex.Def d) { return ""; } boolean vesperIsHome() { return true; } boolean vesperA11yOn() { return true; }
    String homeScreenLabel(boolean a, boolean b, boolean c) { return ""; } void homeScreenMenu() {} CharSequence remoteButtonsValue() { return ""; } void remoteButtons() {}
    CharSequence bedtimeValue() { return ""; } void pickBedtime() {} void uninstallOnFireTv() {} void uninstallVesperSafely() {} long freeBytes() { return 4; } long totalBytes() { return 12; }
    void buildStorageRows() { rowBase(SettingsIndex.CACHES.tag(), ""); action(SettingsIndex.BIGGEST, null, null); measureIfSeen(); }
    Object bigApps; int measureTicket, measuringTicket = -1, measured; boolean allowed = true; boolean usageAccess() { return allowed; }
    void measureStorage() { measuringTicket = ++measureTicket; measured++; }
    boolean dnsOn() { return false; } Object getContentResolver() { return null; } static String otherDns(String a, String b) { return null; }
    void confirmRun(String a, String b, java.util.function.Supplier<String> c, On d, Runnable e) {}
    boolean fullOff() { return false; } boolean fastAnim() { return false; } boolean googleHomeHere() { return false; } boolean installed(String p) { return true; } boolean enabled(String p) { return true; }
    static boolean withRecommendations(boolean g, boolean i) { return recs; }
    //METHODS

    static int count;
    static void is(Object want, Object got, String what) { count++; if (!Objects.equals(want, got)) throw new AssertionError(what + ": expected " + want + ", got " + got); }
    static String at() { return View.focused == null ? "nowhere" : String.valueOf(View.focused.tag); }
    View row(SettingsIndex.Def d) { for (View v : list.kids) if (d.tag().equals(v.tag)) return v; throw new AssertionError("no row at all for " + d.id); }
    boolean on(SettingsIndex.Def d) { return row(d).shown(); }
    View fold(int title) { for (View v : list.kids) if (Tr.s(title).equals(v.tag)) return v; throw new AssertionError("no fold"); }
    void ok(View v) { if (!v.requestFocus()) throw new AssertionError("can't reach " + v.tag); v.click.on(v); }

    public static void main(String[] args) {
        FoldsProbe p = new FoldsProbe();
        SettingsIndex.Def[] picks = {SettingsIndex.SPOT_TYPE, SettingsIndex.SPOT_RATING, SettingsIndex.SPOT_REFRESH, SettingsIndex.MIX_FY};
        SettingsIndex.Def[] tv = {SettingsIndex.CACHES, SettingsIndex.BIGGEST, SettingsIndex.DNS, SettingsIndex.ANIMATION, SettingsIndex.TV_RECS, SettingsIndex.NETWORK};

        // the Spotlight's fold: closed, opened, closed; the page refreshing in between
        p.selectCategory("spotlight", false);
        View f = p.fold(R.string.fold_spotlight);
        for (int i = 0; i < 2; i++) { for (SettingsIndex.Def d : picks) is(false, p.on(d), d.id + " waits in its fold"); is(false, p.on(SettingsIndex.SPOT_SPEED), "the speed too"); p.refreshAll(); }
        is("Films & series · 6.5+ ★ · 12 s", String.valueOf(((TextView) ((ViewGroup) f).kids.get(0)).text), "the fold says what's set in it");
        p.ok(f);
        for (SettingsIndex.Def d : picks) is(true, p.on(d), d.id + " after OK");
        is(true, p.on(SettingsIndex.SPOT_SPEED), "the speed after OK"); is(10, p.row(SettingsIndex.SPOT_SPEED).params.leftMargin, "a little in");
        is(f.tag, at(), "the highlight stays on the fold");
        p.ok(f); p.refreshAll();
        for (SettingsIndex.Def d : picks) is(false, p.on(d), d.id + " after a second OK");
        is(f.tag, at(), "still there");
        // a list of your own: only the speed is left, without a fold
        SpotSource.own = true; p.refreshAll();
        is(false, f.shown(), "no fold for one row"); is(true, p.on(SettingsIndex.SPOT_SPEED), "the speed in the page"); is(0, p.row(SettingsIndex.SPOT_SPEED).params.leftMargin, "in line with the rest");
        for (SettingsIndex.Def d : picks) is(false, p.on(d), d.id + " says nothing about your own list");
        p.said = null; p.jumpTo(SettingsIndex.SPOT_RATING);
        is(SettingsIndex.SPOT_SOURCE.title(), at(), "Search: to the setting that brings it back"); is(SettingsIndex.SPOT_RATING.needs(), p.said, "and it says so");
        p.said = null; p.jumpTo(SettingsIndex.SPOT_SPEED); is(SettingsIndex.SPOT_SPEED.title(), at(), "Search: the speed"); is(null, p.said, "nothing to say");
        SpotSource.own = false; p.refreshAll();
        is(true, f.shown(), "the fold is back"); is(false, p.on(SettingsIndex.SPOT_SPEED), "with the speed in it");

        // Search opens the fold for every row in one
        for (SettingsIndex.Def d : new SettingsIndex.Def[] {SettingsIndex.SPOT_TYPE, SettingsIndex.SPOT_RATING, SettingsIndex.SPOT_SPEED, SettingsIndex.SPOT_REFRESH, SettingsIndex.MIX_FY,
                SettingsIndex.CACHES, SettingsIndex.BIGGEST, SettingsIndex.DNS, SettingsIndex.ANIMATION, SettingsIndex.TV_RECS, SettingsIndex.NETWORK, SettingsIndex.POWER}) {
            FoldsProbe q = new FoldsProbe(); xgimi = d == SettingsIndex.POWER;
            q.jumpTo(d); is(d.tag(), at(), "Search lands on " + d.id); is(null, q.said, "and there's nothing to explain: " + d.id);
        }
        xgimi = false; new FoldsProbe();

        // the TV's fold; Bedtime and Uninstall stay out of it
        p = new FoldsProbe(); p.selectCategory("device", false);
        for (SettingsIndex.Def d : tv) is(false, p.on(d), d.id + " waits in its fold");
        is(true, p.on(SettingsIndex.BEDTIME) && p.on(SettingsIndex.UNINSTALL) && p.on(SettingsIndex.HOME_SCREEN) && p.on(SettingsIndex.REMOTE), "what people come for");
        is("4 GB free of 12 GB", String.valueOf(((TextView) ((ViewGroup) p.fold(R.string.fold_tv)).kids.get(0)).text), "the free space, without opening it");
        is(0, p.measured, "closed: the apps' sizes aren't read"); p.allowed = false; p.ok(p.fold(R.string.fold_tv)); is(0, p.measured, "nor without the permission");
        p.ok(p.fold(R.string.fold_tv)); p.allowed = true; is(0, p.measured, "closing it reads nothing");
        p.ok(p.fold(R.string.fold_tv)); is(1, p.measured, "opened: once");
        p.ok(p.fold(R.string.fold_tv)); p.ok(p.fold(R.string.fold_tv)); is(1, p.measured, "opened again while it reads: still once");
        for (SettingsIndex.Def d : tv) is(true, p.on(d), d.id + " after OK");
        List<View> all = new ArrayList<>(); p.collectFocusables(p.list, all);
        is(p.fold(R.string.fold_tv).tag + " > " + SettingsIndex.CACHES.tag(), all.get(3).tag + " > " + all.get(4).tag, "Down from the fold goes into it");

        // your place: Right goes back to the row you left, on every page; a new visit starts at the top
        p.row(SettingsIndex.DNS).requestFocus(); p.selectCategory("spotlight", false);
        p.enterPage(); is(SettingsIndex.SPOT_SOURCE.title(), at(), "a page not seen yet: its first row");
        p.row(SettingsIndex.REGION).requestFocus(); p.selectCategory("device", false);
        p.enterPage(); is(SettingsIndex.DNS.title(), at(), "back to the row you left, in the fold you opened");
        p.selectCategory("spotlight", false); p.enterPage(); is(SettingsIndex.REGION.title(), at(), "each page its own");
        p.rebuilding = true; p.row(SettingsIndex.ADDONS).requestFocus(); p.rebuilding = false;
        is(SettingsIndex.REGION.title(), p.places.get("spotlight"), "where Android puts the highlight while a page is built again isn't your place");
        p = new FoldsProbe(); p.selectCategory("device", false); p.enterPage(); is(SettingsIndex.HOME_SCREEN.title(), at(), "a new visit: the first row");
        is(false, p.on(SettingsIndex.DNS), "and closed folds");

        // Live TV: what's only for Vesper's own guide hides while another app opens it
        Playlist.set = false; Apps.guide = null; p.selectCategory("sources", false);
        is(true, p.on(SettingsIndex.PLAYLIST) && p.on(SettingsIndex.NUVIO_LIVE) && p.on(SettingsIndex.GUIDE), "Vesper's guide: all there");
        Apps.guide = "app"; p.refreshAll();
        is(true, !p.on(SettingsIndex.PLAYLIST) && !p.on(SettingsIndex.NUVIO_LIVE) && p.on(SettingsIndex.GUIDE), "another app's: only Open TV guide");
        p.said = null; p.jumpTo(SettingsIndex.NUVIO_LIVE); is(SettingsIndex.LIVE_OPENS.title(), at(), "Search: to Live TV opens"); is(SettingsIndex.NUVIO_LIVE.needs(), p.said, "and why");
        prefs.m.put(U.P_LIVE_HOME, false); p.refreshAll();
        p.said = null; p.jumpTo(SettingsIndex.PLAYLIST); is(SettingsIndex.LIVE_HOME.title(), at(), "Live TV opens is hidden too: to Live TV on Home"); is(SettingsIndex.LIVE_OPENS.needs(), p.said, "and what to turn on");
        prefs.m.clear(); Playlist.set = true; p.refreshAll();
        is(true, p.on(SettingsIndex.PLAYLIST) && !p.on(SettingsIndex.NUVIO_LIVE), "a playlist that's set up can still be changed or removed");
        p.row(SettingsIndex.PLAYLIST).requestFocus(); Playlist.set = false; p.refreshAll();
        is(SettingsIndex.GUIDE.title(), at(), "removed: the highlight goes to the row above, not out of the page");
        p.selectCategory("spotlight", false); p.places.put("sources", SettingsIndex.PLAYLIST.title()); p.selectCategory("sources", false);
        p.enterPage(); is(SettingsIndex.PLAYER.title(), at(), "the row you left is hidden now: the first one");
        Apps.guide = null; p.refreshAll(); is(true, p.on(SettingsIndex.PLAYLIST) && p.on(SettingsIndex.NUVIO_LIVE), "and back again");
        prefs.m.put(U.P_HERO_FILL, false); p.refreshAll(); is(false, p.on(SettingsIndex.FILL_APPS), "which apps to fill in from: only while that's on"); prefs.m.clear();

        // Your wallpapers: only while they're the backdrop
        p.selectCategory("look", false); is(false, p.on(SettingsIndex.WALLPAPERS), "films and series: no wallpapers row");
        p.said = null; p.jumpTo(SettingsIndex.WALLPAPERS); is(SettingsIndex.BACKDROP.title(), at(), "Search: to Backdrop"); is(SettingsIndex.WALLPAPERS.needs(), p.said, "and why");
        p.photos = true; p.refreshAll(); is(true, p.on(SettingsIndex.WALLPAPERS), "your wallpapers: there it is");
        System.out.println("PASS: " + count + " checks of hidden rows, folds, your place and Search in Settings");
    }
}
'''

one = lambda s: settings_source[settings_source.index(s):settings_source.index("\n", settings_source.index(s))]
listener = settings_source[settings_source.index("        root.getViewTreeObserver().addOnGlobalFocusChangeListener("):]
listener = listener[:listener.index("        });\n") + len("        });\n")]
fold_methods = "\n".join(method(settings_source, s) for s in [
    "    private void show(View row, boolean applies)", "    static boolean shown(boolean applies, boolean folded, boolean open)",
    "    private View fold(final String id,", "    private void setFold(String id, boolean open)", "    private void measureIfSeen()", "    private void unfold(String tag)",
    "    private void enterPage()", "    private void focusRow(String title)", "    private View findFocusable(ViewGroup root, String title)",
    "    private void collectFocusables(ViewGroup root, List<View> out)", "    private void jumpTo(SettingsIndex.Def d)", "    private View findRow(SettingsIndex.Def d)",
    "    private void buildSpotlight()", "    private void buildSources()", "    private void buildDevice()", "    private void buildTweaks()",
    "    static int indexOf(int[] a, int v, int def)", "    private static int indexOf(int[] a, int v)"])
folds = STUBS.replace("//LISTENER", listener).replace("//WALLPAPERS", one("refreshers.add(() -> show(wallpapersRow,")).replace("//METHODS", fold_methods)
with tempfile.TemporaryDirectory(prefix="vesper-folds-probe-") as work:
    folder = Path(work)
    (folder / "FoldsProbe.java").write_text("package com.vesper.home;\nimport java.util.*;\n" + folds + resources(), encoding="utf-8")
    shutil.copy(root / "launcher/src/com/vesper/home/SettingsIndex.java", folder / "SettingsIndex.java")
    subprocess.run([javac, "-nowarn", "-encoding", "UTF-8", "-d", ".", "FoldsProbe.java", "SettingsIndex.java"], cwd=folder, check=True)
    subprocess.run([java, "-Dfile.encoding=UTF-8", "com.vesper.home.FoldsProbe"], cwd=folder, check=True)
