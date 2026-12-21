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
