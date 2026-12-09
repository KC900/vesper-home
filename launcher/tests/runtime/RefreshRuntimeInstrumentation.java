package com.vesper.home.runtime.tests;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.util.LruCache;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Separate, removable instrumentation. All fixture changes are in memory; no provider/prefs writes. */
public final class RefreshRuntimeInstrumentation extends Instrumentation {
    private volatile Activity home;
    private Class<?> itemClass, resultClass, utilClass, imgClass;
    private Object originalNuvio, originalPick;
    private List<Object> originalTrend;
    private Object originalSig;
    private int originalIndex;
    private boolean captured;
    private ExecutorService io;
    private final CountDownLatch releaseIo = new CountDownLatch(1);
    private final List<String> cacheKeys = new ArrayList<>();
    private final List<File> files = new ArrayList<>();
    private final List<String> failures = new ArrayList<>();
    private int checks, groups;
    private Bitmap logoA, logoB;
    private String logoUriA, logoUriB;

    private interface Task { void run() throws Exception; }
    private interface Read<T> { T get() throws Exception; }

    @Override public void onCreate(Bundle arguments) { super.onCreate(arguments); start(); }

    @Override public void callActivityOnResume(Activity activity) {
        super.callActivityOnResume(activity);
        if ("com.vesper.home.HomeActivity".equals(activity.getClass().getName())) home = activity;
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            prepare();
            test("CW same item and scroll after progress refresh", this::sameCwRefresh);
            test("CW reorder and removed item fallback", this::reorderAndRemoveCw);
            test("CW restoration respects subsequent remote input", this::noFocusSteal);
            test("Empty CW moves focus to next visible shelf", this::emptyCw);
            test("Trending refresh and transition clicks match rendered title", this::trendingClicks);
            test("Late logo callback cannot replace new title logo", this::staleLogo);
            test("Rapid shelves and remote navigation finish visibly", this::rapidShelves);
            test("Settings opens and returns without stranded alpha", this::settingsRoundTrip);
        } catch (Throwable t) {
            failures.add("SETUP: " + describe(t));
            stream("FAIL SETUP: " + describe(t));
        } finally {
            try { cleanup(); } catch (Throwable t) { failures.add("CLEANUP: " + describe(t)); }
            releaseIo.countDown();
        }
        String summary = "Runtime groups=" + groups + ", assertions=" + checks + ", failures=" + failures.size();
        result.putString("stream", "\n" + summary + "\n" + String.join("\n", failures) + "\n");
        result.putInt("assertions", checks);
        result.putInt("failures", failures.size());
        finish(failures.isEmpty() ? Activity.RESULT_OK : Activity.RESULT_CANCELED, result);
    }

    private void prepare() throws Exception {
        stream("Starting native runtime checks; no history/provider/preference changes.");
        // Android may relaunch its singleTask HOME while instrumentation attaches. Observe that
        // resumed instance instead of waiting indefinitely for startActivitySync's exact intent.
        getTargetContext().startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .setClassName("com.vesper.home", "com.vesper.home.HomeActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        await("resumed Home activity", 12000, () -> home != null);
        ClassLoader loader = getTargetContext().getClassLoader();
        itemClass = Class.forName("com.vesper.home.Nuvio$Item", true, loader);
        resultClass = Class.forName("com.vesper.home.Nuvio$Result", true, loader);
        utilClass = Class.forName("com.vesper.home.U", true, loader);
        imgClass = Class.forName("com.vesper.home.Img", true, loader);
        await("Home rows", 12000, () -> read(() -> field(home, "dockRow") != null && ((ViewGroup) field(home, "dockRow")).getChildCount() > 0));
        SystemClock.sleep(1000);
        main(() -> pauseRefresh());
        io = (ExecutorService) field(utilClass, "IO");
        CountDownLatch arrived = new CountDownLatch(4);
        for (int i = 0; i < 4; i++) io.execute(() -> { arrived.countDown(); try { releaseIo.await(90, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } });
        if (!arrived.await(30, TimeUnit.SECONDS)) throw new AssertionError("Startup IO did not settle in 30 seconds");
        waitForIdleSync();
        main(() -> {
            pauseRefresh();
            require((Boolean) field(home, "cinemaDock"), "Cinema Dock is active");
            originalNuvio = field(home, "nuvio");
            originalPick = field(home, "becausePick");
            originalTrend = new ArrayList<>((List<?>) field(home, "trend"));
            originalSig = field(home, "nuvioSig");
            originalIndex = (Integer) field(home, "trendIdx");
            captured = true;
            set(home, "firstKeyDone", true);
            logoA = Bitmap.createBitmap(12, 8, Bitmap.Config.ARGB_8888); logoA.eraseColor(Color.RED);
            logoB = Bitmap.createBitmap(12, 8, Bitmap.Config.ARGB_8888); logoB.eraseColor(Color.BLUE);
            logoUriA = "vesper-runtime://logo-a"; logoUriB = "vesper-runtime://logo-b";
            for (int dp : new int[] {80, 340, 420, 440}) { cache(logoUriA, dp, logoA); cache(logoUriB, dp, logoB); }
        });
        stream("Startup settled; native fixtures isolated from background IO.");
    }

    private void pauseRefresh() throws Exception {
        call(home, "unregisterReceivers");
        Handler handler = (Handler) field(utilClass, "MAIN");
        for (String name : new String[] {"staggerNuvio", "staggerTrend", "staggerLiveWeather", "observedNuvio", "trendTick", "idleTick"}) handler.removeCallbacks((Runnable) field(home, name));
    }

    private void sameCwRefresh() throws Exception {
        List<Object> rows = cwFixture();
        installCw(rows);
        focusCw(2);
        View old = read(home::getCurrentFocus);
        int scroll = read(() -> cwScroll().getScrollX());
        require(scroll > 0, "third CW card exercises nonzero scroll");
        main(() -> applyCw(clones(rows)));
        await("rebuilt focused third card", 4000, () -> read(() -> home.getCurrentFocus() != old && key(rows.get(2)).equals(focusKey())));
        checkMain(() -> require(Math.abs(cwScroll().getScrollX() - scroll) <= 2, "unchanged CW order preserves horizontal offset"));
        checkMain(() -> require(visible(home.getCurrentFocus()), "preserved CW card remains visible"));
    }

    private void reorderAndRemoveCw() throws Exception {
        List<Object> rows = cwFixture(); installCw(rows); focusCw(2);
        Object kept = rows.remove(2); rows.add(7, kept);
        main(() -> applyCw(clones(rows)));
        await("same CW program at new position", 4000, () -> read(() -> key(kept).equals(focusKey()) && visible(home.getCurrentFocus())));
        require(true, "CW reorder retains program identity and reveals it");
        Object neighbor = rows.get(8); rows.remove(7);
        main(() -> applyCw(clones(rows)));
        await("nearest remaining CW neighbor", 4000, () -> read(() -> key(neighbor).equals(focusKey()) && visible(home.getCurrentFocus())));
        require(true, "removed program focuses the next card at its previous ordinal");
    }

    private void noFocusSteal() throws Exception {
        List<Object> rows = cwFixture(); installCw(rows); focusCw(2);
        main(() -> { applyCw(clones(rows)); keyEvent(home, KeyEvent.KEYCODE_DPAD_UP); view("searchBtn").requestFocus(); });
        SystemClock.sleep(650);
        checkMain(() -> require(home.getCurrentFocus() == view("searchBtn"), "new remote input cancels queued CW focus restoration"));
    }

    private void emptyCw() throws Exception {
        installCw(cwFixture()); focusCw(2);
        main(() -> applyCw(new ArrayList<>()));
        await("focus leaves vanished CW row", 4000, () -> read(() -> home.getCurrentFocus() != null && home.getCurrentFocus().getParent() != field(home, "cwRow") && visible(home.getCurrentFocus())));
        require(true, "empty CW leaves focus on a visible next shelf");
    }

    private void trendingClicks() throws Exception {
        Object a = title(0), b = title(1), c = title(2);
        main(() -> { call(home, "setShelvesOpen", false, false); set(home, "becausePick", null); set(home, "trendIdx", 0); view("spotBtn").requestFocus(); call(home, "applyTrending", list(a,b,c)); call(home, "showTrend", 0); });
        awaitDisplayed(a);
        main(() -> { call(home, "showTrend", 1); view("spotBtn").performClick(); });
        assertDetails(a, "pre-fade More info opens the title still rendered"); dismissDetails(); awaitDisplayed(b);
        main(() -> { call(home, "applyTrending", list(cloneItem(c), cloneItem(a), cloneItem(b))); view("spotBtn").performClick(); });
        assertDetails(b, "reordered refresh retains selected/visible Details title"); dismissDetails();
        checkMain(() -> require(trendKey(b).equals(trendKey(((List<?>) field(home, "trend")).get((Integer) field(home, "trendIdx")))), "selected index follows title identity through reorder"));
        main(() -> { call(home, "applyTrending", list(cloneItem(a), cloneItem(c))); view("spotBtn").performClick(); });
        assertDetails(b, "removed selected title remains clickable until its visible text changes"); dismissDetails(); awaitDisplayed(c);
        main(() -> view("spotBtn").performClick());
        assertDetails(c, "post-fade More info opens the replacement visible title"); dismissDetails();
    }

    private void staleLogo() throws Exception {
        Object a = title(0), b = title(1);
        main(() -> { call(home, "applyTrending", list(a,b)); call(home, "showTrend", 0); }); awaitDisplayed(a);
        ExecutorService images = (ExecutorService) field(utilClass, "IMG");
        CountDownLatch held = new CountDownLatch(3), releaseImages = new CountDownLatch(1);
        for (int i = 0; i < 3; i++) images.execute(() -> { held.countDown(); try { releaseImages.await(15, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } });
        try {
            if (!held.await(20, TimeUnit.SECONDS)) throw new AssertionError("Image workers did not settle");
            String staleUri = "vesper-runtime://delayed-stale-logo";
            File file = (File) staticCall(imgClass, "file", getTargetContext(), staleUri); files.add(file);
            try (FileOutputStream out = new FileOutputStream(file)) { logoA.compress(Bitmap.CompressFormat.PNG, 100, out); }
            main(() -> { call(home, "rememberTrendLogo", trendKey(a), staleUri); call(home, "showTrend", 1); });
            awaitDisplayed(b);
            releaseImages.countDown();
            CountDownLatch loaded = new CountDownLatch(1); images.execute(loaded::countDown); loaded.await(10, TimeUnit.SECONDS);
            SystemClock.sleep(500);
            checkMain(() -> { ImageView logo = (ImageView) field(home, "heroLogo"); require(logo.getDrawable() instanceof BitmapDrawable && ((BitmapDrawable) logo.getDrawable()).getBitmap() == logoB, "late previous-title logo cannot replace current rendered logo"); });
        } finally { releaseImages.countDown(); }
    }

    private void rapidShelves() throws Exception {
        installCw(cwFixture());
        main(() -> { call(home, "setShelvesOpen", false, false); ((ViewGroup) field(home, "dockRow")).getChildAt(0).requestFocus(); });
        for (int i = 0; i < 5; i++) {
            main(() -> keyEvent(home, KeyEvent.KEYCODE_DPAD_DOWN)); SystemClock.sleep(80);
            main(() -> keyEvent(home, KeyEvent.KEYCODE_DPAD_UP)); SystemClock.sleep(80);
        }
        main(() -> call(home, "setShelvesOpen", true, true));
        SystemClock.sleep(90);
        main(() -> call(home, "setShelvesOpen", false, true));
        SystemClock.sleep(1000);
        checkMain(() -> {
            require(!(Boolean) field(home, "shelvesOpen"), "rapid shelves finish closed");
            require(visible(view("dockArea")) && view("dockArea").getAlpha() > 0.98f && Math.abs(view("dockArea").getTranslationY()) < 1, "dock animation returns to visible rest state");
            require(view("shelvesBox").getVisibility() == View.GONE, "closed shelves are removed from layout");
            require(view("hero").getAlpha() > 0.98f && Math.abs(view("hero").getTranslationY()) < 1, "hero is not stranded transparent/translated");
        });
    }

    private void settingsRoundTrip() throws Exception {
        ActivityMonitor monitor = addMonitor("com.vesper.home.SettingsActivity", null, false);
        main(() -> {
            List<?> buttons = (List<?>) field(home, "topBarBtns");
            ((View) buttons.get(buttons.size() - 1)).performClick();
        });
        Activity settings = waitForMonitorWithTimeout(monitor, 5000); removeMonitor(monitor);
        require(settings != null, "settings opens from real top-bar button");
        SystemClock.sleep(500);
        try { main(() -> {
            require(visible(settings.getWindow().getDecorView()), "settings window is visible");
            View entryFocus = settings.getCurrentFocus();
            ViewGroup railList = (ViewGroup) field(settings, "railList");
            boolean inRail = false;
            for (View node = entryFocus; node != null; node = node.getParent() instanceof View ? (View) node.getParent() : null) {
                if (node == railList) { inRail = true; break; }
            }
            require(entryFocus != null && entryFocus.isFocusable() && visible(entryFocus) && inRail,
                    "settings opens with focus on a visible left-rail category before any navigation");
            for (int i = 0; i < 6; i++) keyEvent(settings, i % 2 == 0 ? KeyEvent.KEYCODE_DPAD_DOWN : KeyEvent.KEYCODE_DPAD_UP);
        });
            settingsPages(settings);
        } finally { main(() -> {
            if (!settings.isFinishing()) {
                settings.onBackPressed();
                if (!settings.isFinishing()) settings.onBackPressed();
            }
        }); }
        await("settings returns to Home", 5000, () -> read(() -> settings.isFinishing() && home.hasWindowFocus()));
        SystemClock.sleep(1000);
        checkMain(() -> { pauseRefresh(); require(view("ui").getAlpha() > 0.98f && visible(view("dockArea")), "Home UI and dock return visibly after settings"); require(home.getCurrentFocus() != null && visible(home.getCurrentFocus()), "Home retains visible focus after settings"); });
    }

    private void settingsPages(Activity settings) throws Exception {
        int helpTop = read(() -> ((View) field(settings, "helpText")).getTop());
        int firstHeight = read(() -> settings.getCurrentFocus().getHeight());
        main(() -> railSetting(settings, "Layout & weather").requestFocus());
        SystemClock.sleep(220);
        checkMain(() -> {
            require(settings.getCurrentFocus().getHeight() == firstHeight, "settings rail row height stays stable as help changes");
            require(((View) field(settings, "helpText")).getTop() == helpTop, "help stays in its fixed reading area");
        });
        for (String[] destination : new String[][] {
                {"Look & theme", "look"}, {"Spotlight & For you", "spotlight"}, {"Profiles", "profiles"},
                {"Layout & weather", "layout"}, {"Apps & sources", "sources"}, {"Live TV", "livetv"},
                {"Device & storage", "device"}, {"Backup & updates", "backup"}}) {
            main(() -> railSetting(settings, destination[0]).performClick());
            await("settings detail pane focus", 3500, () -> read(() -> destination[1].equals(field(settings, "page"))
                    && settings.getCurrentFocus() != null
                    && isDescendant(settings.getCurrentFocus(), (ViewGroup) field(settings, "list"))
                    && visible(settings.getCurrentFocus())));
            require(true, destination[0] + " enters detail pane with visible focus");
            main(settings::onBackPressed);
            await("settings Back restores rail category", 3500, () -> read(() -> destination[1].equals(field(settings, "page"))
                    && settings.getCurrentFocus() != null && destination[0].equals(settings.getCurrentFocus().getTag())
                    && visible(settings.getCurrentFocus())));
            require(true, destination[0] + " restores its focused left-rail category on Back");
        }
    }

    private View railSetting(Activity settings, String title) throws Exception {
        ViewGroup rows = (ViewGroup) field(settings, "railList");
        for (int i = 0; i < rows.getChildCount(); i++) {
            View row = rows.getChildAt(i);
            if (title.equals(row.getTag())) return row;
        }
        throw new AssertionError("Missing rail category: " + title);
    }

    private static boolean isDescendant(View v, ViewGroup parent) {
        for (View n = v; n != null; n = n.getParent() instanceof View ? (View) n.getParent() : null) {
            if (n == parent) return true;
        }
        return false;
    }

    private void installCw(List<Object> rows) throws Exception {
        main(() -> { applyCw(clones(rows)); call(home, "setShelvesOpen", true, false); });
        SystemClock.sleep(350);
    }
    private void focusCw(int index) throws Exception {
        main(() -> ((ViewGroup) field(home, "cwRow")).getChildAt(index).requestFocus());
        SystemClock.sleep(600);
        checkMain(() -> require(home.getCurrentFocus() == ((ViewGroup) field(home, "cwRow")).getChildAt(index), "requested CW card is focused"));
    }
    private void applyCw(List<Object> rows) throws Exception {
        Object result = construct(resultClass); ((List<Object>) field(result, "continueWatching")).addAll(rows);
        call(home, "applyNuvioResult", result, null, "runtime-fixture-" + SystemClock.uptimeMillis());
    }
    private List<Object> cwFixture() throws Exception {
        List<Object> list = new ArrayList<>();
        for (int i = 0; i < 12; i++) { Object item = construct(itemClass); set(item,"pkg","com.nuvio.tv.test"); set(item,"title","Runtime " + i + " focus refresh verification"); set(item,"type","movie"); set(item,"tmdbId",8800000L+i); set(item,"positionMs",600000L); set(item,"durationMs",7200000L); set(item,"logo",logoUriA); list.add(item); }
        return list;
    }
    private Object title(int i) throws Exception {
        Object item = construct(itemClass); set(item,"pkg","com.nuvio.tv.test"); set(item,"title","Runtime spotlight " + i); set(item,"type","movie"); set(item,"tmdbId",9900000L+i); set(item,"logo", i == 1 ? logoUriB : logoUriA); set(item,"desc","Temporary in-memory UI verification."); return item;
    }
    private Object cloneItem(Object original) throws Exception { Object copy = construct(itemClass); for (Field f : itemClass.getDeclaredFields()) { f.setAccessible(true); f.set(copy, f.get(original)); } return copy; }
    private List<Object> clones(List<Object> original) throws Exception { List<Object> out = new ArrayList<>(); for (Object item : original) out.add(cloneItem(item)); return out; }
    private List<Object> list(Object... values) { return new ArrayList<>(Arrays.asList(values)); }
    private String key(Object item) throws Exception { return (String) call(item,"key"); }
    private String trendKey(Object item) throws Exception { return (String) staticCall(home.getClass(),"trendKey",item); }
    private String focusKey() { View v=home.getCurrentFocus(); return v!=null && v.getTag() instanceof String ? (String)v.getTag() : ""; }
    private View view(String name) throws Exception { return (View) field(home,name); }
    private HorizontalScrollView cwScroll() throws Exception { return (HorizontalScrollView) view("cwRow").getParent(); }
    private boolean visible(View v) { Rect rect=new Rect(); return v!=null && v.isShown() && v.getAlpha()>0.01f && v.getGlobalVisibleRect(rect) && rect.width()>0 && rect.height()>0; }
    private void awaitDisplayed(Object expected) throws Exception { String key=trendKey(expected); await("rendered spotlight",4500,()->read(()->key.equals(field(home,"displayedHeroKey")))); SystemClock.sleep(500); }
    private void assertDetails(Object expected,String name) throws Exception { checkMain(()->{ Object details=field(home,"detailsSheet"); require((Boolean)field(details,"open"),name+" (sheet opens)"); require(trendKey(expected).equals(trendKey(field(field(details,"current"),"item"))),name); }); }
    private void dismissDetails() throws Exception { main(()->call(field(home,"detailsSheet"),"dismiss")); SystemClock.sleep(260); }
    private void keyEvent(Activity activity,int key) { activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,key)); activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,key)); }
    private void cache(String uri,int dp,Bitmap bitmap) throws Exception { Class<?> v=Class.forName("com.vesper.home.V",true,getTargetContext().getClassLoader()); int px=(Integer)staticCall(v,"dp",(float)dp); String key=uri+"@"+px; ((LruCache<String,Bitmap>)field(imgClass,"mem")).put(key,bitmap); cacheKeys.add(key); }

    private void cleanup() throws Exception {
        if (!captured || home==null) return;
        main(()->{
            call(field(home,"detailsSheet"),"dismiss"); pauseRefresh();
            Handler handler=(Handler)field(utilClass,"MAIN"); Object pending=field(home,"pendingHero"); if(pending instanceof Runnable)handler.removeCallbacks((Runnable)pending);
            set(home,"nuvio",originalNuvio); set(home,"becausePick",originalPick); set(home,"nuvioSig",originalSig); set(home,"trend",originalTrend); set(home,"trendIdx",originalIndex);
            call(home,"build"); call(home,"fillRows"); call(home,"registerReceivers"); call(home,"focusDefault");
            LruCache<String,Bitmap> mem=(LruCache<String,Bitmap>)field(imgClass,"mem"); for(String key:cacheKeys)mem.remove(key);
        });
        for(File file:files)if(file.exists())file.delete();
        stream("Original in-memory data restored; temporary image fixtures removed.");
    }
    private void test(String name,Task task) { groups++; stream("RUN "+name); try { task.run(); stream("PASS "+name); } catch(Throwable t) { failures.add(name+": "+describe(t)); stream("FAIL "+name+": "+describe(t)); try { dismissDetails(); } catch(Exception ignored) {} } }
    private void require(boolean condition,String message) { checks++; if(!condition)throw new AssertionError(message); }
    private void checkMain(Task task) throws Exception { main(task); }
    private void await(String name,long timeout,Read<Boolean> condition) throws Exception { long end=SystemClock.uptimeMillis()+timeout; while(SystemClock.uptimeMillis()<end){ if(condition.get())return; SystemClock.sleep(40); } throw new AssertionError("Timeout waiting for "+name); }
    private <T>T read(Read<T> task) throws Exception { AtomicReference<T> value=new AtomicReference<>(); main(()->value.set(task.get())); return value.get(); }
    private void main(Task task) throws Exception { AtomicReference<Throwable> error=new AtomicReference<>(); runOnMainSync(()->{try{task.run();}catch(Throwable t){error.set(t);}}); if(error.get()!=null){Throwable t=error.get();if(t instanceof Exception)throw(Exception)t;if(t instanceof Error)throw(Error)t;throw new RuntimeException(t);} }
    private void stream(String text) { Bundle b=new Bundle();b.putString("stream",text+"\n");sendStatus(0,b); }
    private static Object construct(Class<?> type) throws Exception { Constructor<?> c=type.getDeclaredConstructor();c.setAccessible(true);return c.newInstance(); }
    private static Object field(Object owner,String name) throws Exception { Class<?> type=owner instanceof Class?(Class<?>)owner:owner.getClass(); Field f=type.getDeclaredField(name);f.setAccessible(true);return f.get(owner instanceof Class?null:owner); }
    private static void set(Object owner,String name,Object value) throws Exception { Field f=owner.getClass().getDeclaredField(name);f.setAccessible(true);f.set(owner,value); }
    private static Object call(Object owner,String name,Object...args) throws Exception { return invoke(owner.getClass(),owner,name,args); }
    private static Object staticCall(Class<?> type,String name,Object...args) throws Exception { return invoke(type,null,name,args); }
    private static Object invoke(Class<?> type,Object owner,String name,Object[] args) throws Exception { for(Method m:type.getDeclaredMethods()){ if(!m.getName().equals(name)||m.getParameterTypes().length!=args.length)continue; Class<?>[] ps=m.getParameterTypes();boolean fit=true;for(int i=0;i<ps.length;i++){Class<?> p=ps[i];if(p==int.class)p=Integer.class;else if(p==float.class)p=Float.class;else if(p==boolean.class)p=Boolean.class;else if(p==long.class)p=Long.class;if(args[i]!=null&&!p.isInstance(args[i]))fit=false;}if(fit){m.setAccessible(true);try{return m.invoke(owner,args);}catch(java.lang.reflect.InvocationTargetException e){Throwable t=e.getCause();if(t instanceof Exception)throw(Exception)t;if(t instanceof Error)throw(Error)t;throw new RuntimeException(t);}}}throw new NoSuchMethodException(type.getName()+"."+name); }
    private static String describe(Throwable t) { return t.getClass().getSimpleName()+": "+String.valueOf(t.getMessage()); }
}
