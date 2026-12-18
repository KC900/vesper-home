"""One shelf at a time over the Cinema Dock (1.8.0): Home's own navigation code, taken from HomeActivity.java as it is,
run against a small stand-in for Android's views and focus. Fixed walks first, then random keys, refreshes, menus and
profile switches in any order, with the next key coming before posted work and animations as often as after them."""
from pathlib import Path
import os
import shutil
import subprocess
import tempfile

root = Path(__file__).resolve().parents[2]
src = root / "launcher/src/com/vesper/home"
home = (src / "HomeActivity.java").read_text(encoding="utf-8")


def method(signature):
    assert home.count(signature) == 1, "HomeActivity.java no longer has exactly one: " + signature
    a = home.index(signature)
    i = home.index("{", a)
    depth = 1
    while depth:
        i += 1
        depth += {"{": 1, "}": -1}.get(home[i], 0)
    return home[a:i + 1]


def part(a, b):
    """The code from {a} up to {b}, the first time they follow each other."""
    at = home.index(a)
    return home[at:home.index(b, at)]


methods = "\n\n".join(method(s) for s in [
    "    private boolean[] filledShelves()", "    private List<LinearLayout> visibleShelves()",
    "    private LinearLayout shelfRow(int shelf)", "    private LinearLayout shelfBlock(int shelf)",
    "    private View firstShelfItem()", "    private boolean shelfKey(int code, View f)",
    "    private void moveShelf(boolean down)", "    private void showShelf(boolean down, boolean focus)",
    "    private void placeShelves()", "    private void shelvesChanged()", "    private void focusNow(View target)",
    "    private void focusSoon(final View target)", "    private void menuChanged()", "    private View dockStart()", "    private boolean focusInPlace()",
    "    private void setShelvesOpen(boolean open, boolean animate)", "    private float shelfRise()",
    "    static int preservedIndex(List<String> keys, String selectedKey, int previousIndex)",
    "    private static List<View> focusableCards(LinearLayout row, List<String> tags)",
    "    private static final class HeldFocus", "    private HeldFocus holdFocus(LinearLayout... rows)",
    "    private void releaseFocus(HeldFocus h)", "    private boolean takeFocus(View t)",
    "    private void refillKeepingFocus(LinearLayout row, Runnable fill)", "    private boolean isShelfCard(View f)",
    "    private static View rowEnd(ViewGroup row, boolean start)", "    private View dockEnd(boolean start)",
    "    private static boolean isDpad(int k)", "    private View startingPoint()", "    private void focusDefault()",
])
# From the focused view to where Classic's columns start: every key on the dock, the shelves and the top bar
keys = part("            View f = getCurrentFocus();\n            if (f != null && f == focusPark",
            "            if ((code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN) && isShelfCard(f)) {")
back = part("        if (cinemaDock && shelvesOpen) { setShelvesOpen(false, true); return; }", "\n        View f = getCurrentFocus();")

stub = r'''
package com.vesper.home;

import java.util.*;
import java.util.function.BooleanSupplier;

public class HomeActivity {
    // ------------------------------------------------------------------ Android, as far as this needs it
    static final List<Runnable> posted = new ArrayList<>(), ends = new ArrayList<>();
    static View focused;
    static ViewGroup window;
    static boolean sheet;      // a menu or Details is open: nothing behind it can take focus
    static int refuse;         // the next so many requests for focus fail, as for a card that isn't laid out yet

    static class View {
        static final int VISIBLE = 0, INVISIBLE = 4, GONE = 8, NO_ID = -1;
        ViewGroup parent; int vis = VISIBLE, id = NO_ID, scrollX; boolean focusable = true; Object tag; float alpha = 1f, ty; String name = "";
        Anim anim;
        Object getParent() { return parent; }
        Object getTag() { return tag; }
        int getId() { return id; }
        int getScrollX() { return scrollX; }
        boolean isFocusable() { return focusable; }
        void setFocusable(boolean f) { focusable = f; if (!f && focused == this) fallback(); }
        int getVisibility() { return vis; }
        void setVisibility(int v) { vis = v; if (v != VISIBLE && focused != null && focused.within(this)) fallback(); }
        boolean within(View v) { for (View p = this; p != null; p = p.parent) if (p == v) return true; return false; }
        boolean isAttachedToWindow() { return within(window); }
        boolean isShown() { for (View p = this; p != null; p = p.parent) { if (p.vis != VISIBLE) return false; if (p == window) return true; } return false; }
        boolean isFocused() { return focused == this; }
        // Android asks only the view itself whether it's visible, not what it sits in: a card out of sight can take focus
        boolean requestFocus() {
            if ((sheet && this != menu) || !focusable || vis != VISIBLE || !isAttachedToWindow()) return false;
            if (refuse > 0 && tag != null) { refuse--; return false; }
            View was = focused;
            focused = this;
            if (was == park && was != this) was.focusable = false; // the park's own listener
            return true;
        }
        void post(Runnable r) { posted.add(r); }
        void setAlpha(float a) { alpha = a; }
        void setTranslationY(float y) { ty = y; }
        Anim animate() { if (anim == null) anim = new Anim(this); return anim; }
    }
    /** What had focus went out of sight or away: Android gives it to the first thing on screen, the Search button. */
    static void fallback() { focused = null; search.requestFocus(); }

    static class Anim {
        final View v; Runnable end, waiting; float to = -1, y = Float.NaN; Anim(View v) { this.v = v; }
        void cancel() { ends.remove(waiting); waiting = null; end = null; to = -1; y = Float.NaN; }
        Anim alpha(float a) { to = a; return this; } Anim translationY(float t) { y = t; return this; }
        Anim setDuration(int ms) { return this; } Anim setInterpolator(Object o) { return this; }
        Anim withEndAction(Runnable r) { end = r; return this; }
        void start() {
            ends.remove(waiting);
            final float a = to, t = y; final Runnable r = end; end = null;
            waiting = () -> { if (a >= 0) v.alpha = a; if (!Float.isNaN(t)) v.ty = t; if (r != null) r.run(); };
            ends.add(waiting);
        }
    }
    static class DecelerateInterpolator { DecelerateInterpolator(float f) {} }

    static class ViewGroup extends View {
        final List<View> kids = new ArrayList<>();
        int getChildCount() { return kids.size(); }
        View getChildAt(int i) { return i < 0 || i >= kids.size() ? null : kids.get(i); }
        int indexOfChild(View v) { return kids.indexOf(v); }
        <T extends View> T add(T v) { kids.add(v); v.parent = this; return v; }
        void removeAllViews() {
            boolean had = focused != null && focused != this && focused.within(this);
            for (View k : kids) k.parent = null;
            kids.clear();
            if (had) fallback();
        }
    }
    static class LinearLayout extends ViewGroup {}
    static class HorizontalScrollView extends ViewGroup { void smoothScrollTo(int x, int y) {} }
    static class AnchoredRow extends HorizontalScrollView {
        AnchoredRow() { focusable = false; }
        void restoreFocusAfterRefresh(View t, int x, BooleanSupplier ok) { posted.add(() -> { if (t.isAttachedToWindow() && ok.getAsBoolean()) t.requestFocus(); }); }
    }
    static class TextView extends View { CharSequence text = ""; void setText(CharSequence s) { text = s; } }
    static class KeyEvent { static final int KEYCODE_DPAD_UP = 19, KEYCODE_DPAD_DOWN = 20, KEYCODE_DPAD_LEFT = 21, KEYCODE_DPAD_RIGHT = 22, KEYCODE_DPAD_CENTER = 23, KEYCODE_ENTER = 66; }
    static class V { static float dpf(float f) { return f; } }
    static class R { static class string { static final int hm_services = 1; } }
    static class Tr { static String s(int id) { return "Streaming services"; } }
    static class Main { void post(Runnable r) { posted.add(r); } }
    static class U { static final Main MAIN = new Main(); static final String P_APPS_FIRST = "apps_first"; }
    static class Prefs { boolean getBoolean(String k, boolean d) { return d; } }
    static class Menu { boolean isOpen() { return sheet; } }
    static class Ring { void hide(int ms) {} }

    // ------------------------------------------------------------------ the parts of Home it uses
    static final String WL_SWITCH = "wl:switch";
    static View park, search, menu, returnTo;
    final Prefs prefs = new Prefs();
    final List<View> topBarBtns = new ArrayList<>();
    final ShelfStage stage = new ShelfStage();
    final Ring focusRing = new Ring();
    final Menu glassMenu = new Menu();
    LinearLayout cwBlock, cwRow, wlBlock, wlRow, svcBlock, svcRow, appsRow, dockRow, dockArea, shelvesBox, spotRow;
    View focusPark, searchBtn, spotBtn, shelvesScrim;
    TextView shelfCue;
    boolean cinemaDock = true, shelvesOpen, cwHas, wlHas, ambient, reducedMotion;
    int defaultFocusId, inputVersion, menuTurn, focusAsk;
    String wlSide = "wl", movingPkg;
    Object displayedHeroKey, pendingHeroKey, heroKey;

    View getCurrentFocus() { return focused; }
    View findViewById(int id) { return id == 1 ? spotBtn : null; }
    boolean sheetOpen() { return sheet; }
    boolean spotReady() { return true; }
    String sideName(String side) { return "wl".equals(side) ? "Watchlist" : "For you"; }
    boolean dockMoveKey(int code, View f) { return false; }
    void nudge(View v, boolean right) {}
    void updateAtmospherePause() {}
    void syncHeroEyebrow(Object key) {}
    void restoreSpotlightIfNeeded() {}

//METHODS

    /** The middle of dispatchKeyEvent; what it leaves alone goes to Android's own search (Left and Right in a row). */
    boolean ownKey(int code) {
//KEYS
        return false;
    }

    void key(int code) {
        inputVersion++;
        if (sheet || ownKey(code)) return;
        View f = focused;
        int step = code == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 0;
        if (step != 0 && f != null && f.parent instanceof LinearLayout) {
            View to = f.parent.getChildAt(f.parent.indexOfChild(f) + step);
            if (to != null) to.requestFocus();
        }
    }

    /** A menu over what has focus, as GlassMenu does it. */
    void openMenu() { returnTo = focused; sheet = true; menu.vis = View.VISIBLE; menu.requestFocus(); menuChanged(); }
    /** It closes: the card it was opened from is asked to take focus back, whether it's still there or not; the menu itself fades out. */
    void closeMenu() {
        sheet = false;
        final View back = returnTo;
        if (back.isAttachedToWindow()) posted.add(back::requestFocus); // posted on a card that has left the window, it never runs
        menuChanged();
        final View gone = menu;
        ends.add(() -> { if (!sheet) gone.setVisibility(View.GONE); });
    }

    void back() {
        inputVersion++;
//BACK
        focusDefault();
    }

    // ------------------------------------------------------------------ a Home to run it in
    List<String> cw = new ArrayList<>(), wl = new ArrayList<>(), svc = new ArrayList<>();
    boolean twoLists = true;

    static LinearLayout box(ViewGroup in) { LinearLayout l = in.add(new LinearLayout()); l.focusable = false; return l; }
    static LinearLayout rowIn(LinearLayout block) { AnchoredRow a = block.add(new AnchoredRow()); LinearLayout r = a.add(new LinearLayout()); r.focusable = false; return r; }

    /** Home is built: at the start, for another profile, after a change of size or layout (build() clears the stage). */
    void build() {
        shelvesOpen = false;
        stage.close();
        cwHas = false; wlHas = false;
        window = new ViewGroup();
        posted.clear(); ends.clear(); focused = null;
        LinearLayout bar = box(window);
        topBarBtns.clear();
        searchBtn = search = bar.add(new View());
        topBarBtns.add(search); topBarBtns.add(bar.add(new View()));
        spotRow = box(window);
        spotBtn = spotRow.add(new View());
        spotBtn.id = defaultFocusId = 1;
        shelvesScrim = new View();
        dockArea = box(window);
        dockRow = box(dockArea);
        for (int i = 0; i < 4; i++) dockRow.add(new View());
        shelvesBox = box(window);
        cwBlock = box(shelvesBox); cwRow = rowIn(cwBlock);
        wlBlock = box(shelvesBox); wlRow = rowIn(wlBlock);
        svcBlock = box(shelvesBox); svcRow = rowIn(svcBlock);
        shelfCue = shelvesBox.add(new TextView()); shelfCue.focusable = false;
        shelvesBox.setVisibility(View.GONE);
        focusPark = park = window.add(new View()); park.focusable = false;
        menu = window.add(new View()); menu.vis = View.GONE;
        appsRow = null;
        fillRows();
        dockRow.getChildAt(0).requestFocus();
    }

    static void cards(LinearLayout row, String first, List<String> tags) {
        if (first != null) row.add(new View()).tag = first;
        for (String t : tags) row.add(new View()).tag = t;
    }
    // Home's own fills tell the same two flags, then ask for the shelves to be put right, then add the cards (RefreshRegression)
    void fillContinue() { cwRow.removeAllViews(); cwHas = !cw.isEmpty(); shelvesChanged(); cards(cwRow, null, cw); }
    void fillServices() { svcRow.removeAllViews(); cards(svcRow, null, svc); shelvesChanged(); }
    void fillWatchlist() {
        View cur = focused;
        boolean had = cur != null && cur.parent == wlRow;
        Object tag = had ? cur.tag : null; int at = had ? wlRow.indexOfChild(cur) : -1;
        HeldFocus held = had ? holdFocus(wlRow) : null;
        wlRow.removeAllViews();
        wlHas = !wl.isEmpty();
        shelvesChanged();
        if (wlHas) cards(wlRow, twoLists ? WL_SWITCH : null, wl);
        if (had) releaseFocus(held);
    }
    void fillRows() {
        HeldFocus held = holdFocus(cwRow, svcRow);
        try { fillContinue(); fillWatchlist(); fillServices(); } finally { releaseFocus(held); }
    }

    /** The Home button, as onNewIntent does it: at once, without the animation. */
    void homeButton() { if (cinemaDock && shelvesOpen) setShelvesOpen(false, false); focusDefault(); }

    static void frame() { List<Runnable> now = new ArrayList<>(posted); posted.clear(); for (Runnable r : now) r.run(); }
    static void animations() { List<Runnable> now = new ArrayList<>(ends); for (Runnable r : now) if (ends.remove(r)) r.run(); }
    static void rest() { for (int i = 0; i < 5; i++) { frame(); animations(); } refuse = 0; }

    // ------------------------------------------------------------------ checks
    static int checks;
    static String trail = "";
    static void is(boolean ok, String what) { checks++; if (!ok) throw new AssertionError(what + "   after: " + trail); }
    String where() {
        String row = focused == null ? "nothing" : focused.parent == cwRow ? "CW" : focused.parent == wlRow ? "WL" : focused.parent == svcRow ? "SVC"
                : focused.parent == dockRow ? "DOCK" : focused == spotBtn ? "INFO" : topBarBtns.contains(focused) ? "BAR" : "elsewhere";
        return row + (focused != null && focused.tag != null ? " " + focused.tag : "");
    }
    void at(String want, String what) { is(want.equals(where()), what + ": on " + where() + ", not " + want); }

    /** What must hold whenever Home has come to rest, and for the open shelf at any moment. */
    void sane(boolean rested) {
        int shown = 0;
        LinearLayout[] blocks = {cwBlock, wlBlock, svcBlock}, rows = {cwRow, wlRow, svcRow};
        boolean[] has = {!cw.isEmpty(), !wl.isEmpty(), !svc.isEmpty()};
        if (shelvesOpen) {
            for (int i = 0; i < 3; i++) {
                if (blocks[i].vis == View.VISIBLE) { shown++; is(i == stage.open(), "the shelf on screen is the open one"); }
                is((blocks[i].vis == View.GONE) == !has[i], "an empty shelf takes no room, a full one keeps its own");
            }
            is(shown == 1, "one shelf on screen, not " + shown);
            is(has[stage.open()], "the open shelf has something in it");
            boolean cue = false;
            for (int i = stage.open() + 1; i < 3; i++) if (has[i]) { cue = true; is(shelfCue.text.equals("↓  " + (i == 1 ? sideName(wlSide) : "Streaming services")), "the line names the next shelf: " + shelfCue.text); break; }
            is(cue == (shelfCue.vis == View.VISIBLE), "a line only when there's a next shelf");
        } else is(stage.open() == ShelfStage.DOCK, "closed: no shelf is open");
        if (!rested) return;
        is((shelvesBox.vis == View.VISIBLE) == shelvesOpen && (dockArea.vis == View.VISIBLE) != shelvesOpen, "the shelves or the dock, never both or neither");
        View top = shelvesOpen ? shelvesBox : dockArea;
        is(top.alpha == 1f && top.ty == 0f, "and fully there, in their place");
        if (shelvesOpen) is(blocks[stage.open()].alpha == 1f && blocks[stage.open()].ty == 0f, "the open shelf too");
        if (sheet) return;
        is(focused != null && focused.isShown(), "focus is on something you can see: " + where());
        is(focused != park, "and not parked");
        if (shelvesOpen) is(focused.parent == rows[stage.open()] || topBarBtns.contains(focused), "on the open shelf (or the bar): " + where());
    }

    static List<String> list(String p, int... n) { List<String> l = new ArrayList<>(); for (int i : n) l.add(p + i); return l; }
    static final int UP = 19, DOWN = 20, LEFT = 21, RIGHT = 22, OK = 23;
    void press(int... codes) { for (int c : codes) { key(c); trail += " " + c; sane(false); rest(); sane(true); } }
    void quick(int... codes) { for (int c : codes) { key(c); trail += " " + c; sane(false); } }

    static HomeActivity home() {
        HomeActivity h = new HomeActivity();
        h.cw = list("c", 1, 2, 3, 4, 5, 6); h.wl = list("w", 1, 2, 3, 4, 5, 6, 7, 8); h.svc = list("s", 1, 2, 3, 4);
        h.build(); rest(); trail = "start"; h.sane(true);
        return h;
    }

    static void walks() {
        HomeActivity h = home();
        h.press(DOWN); h.at("CW c1", "Down from the dock");
        h.press(RIGHT, RIGHT, DOWN); h.at("WL w1", "the first title, not the list switch");
        h.press(RIGHT, RIGHT, RIGHT, DOWN, RIGHT); h.at("SVC s2", "services");
        h.press(DOWN); h.at("SVC s2", "Down on the last shelf stays");
        h.press(UP); h.at("WL w4", "back on the title you left"); h.press(UP); h.at("CW c3", "and the card you left");
        h.press(DOWN); h.at("WL w4", "again"); h.press(LEFT, LEFT, LEFT, LEFT, LEFT); h.at("WL wl:switch", "the switch ends the row");
        h.press(DOWN, UP); h.at("WL wl:switch", "left on the switch, back on the switch");
        h.press(UP, UP); h.at("DOCK", "Up from the first shelf"); h.press(DOWN, DOWN); h.at("WL w1", "from the dock everything starts over");
        h.press(RIGHT); h.back(); rest(); h.sane(true); h.at("DOCK", "Back"); h.press(UP); h.at("INFO", "More info over the dock");

        h = home(); // keys before any posted work or animation
        h.quick(DOWN, DOWN, DOWN, DOWN); rest(); h.sane(true); h.at("SVC s1", "four quick Downs");
        h.quick(UP, UP, UP, DOWN); rest(); h.sane(true); h.at("CW c1", "quickly up to the dock and down again");
        h.quick(DOWN); h.back(); h.quick(DOWN, RIGHT, DOWN, UP); rest(); h.sane(true); h.at("CW c2", "Back in between");
        h.quick(UP); animations(); h.quick(DOWN); animations(); rest(); h.sane(true); h.at("CW c1", "the old ending doesn't hide the new shelf");

        h.homeButton(); rest(); h.sane(true); h.at("INFO", "the Home button");
        h.press(DOWN); h.quick(DOWN); h.homeButton(); animations(); rest(); h.sane(true); h.at("INFO", "in the middle of opening: the old ending doesn't hide the dock");
        h.press(DOWN, DOWN); h.quick(UP); h.homeButton(); h.press(DOWN); h.at("CW c1", "nor a shelf opened after it");

        h = home(); h.press(DOWN, RIGHT, RIGHT); // refreshes
        h.cw = list("c", 9, 3, 1); h.refreshCw(); h.at("CW c3", "moved in the row: the same card");
        h.cw = list("c", 9, 1, 7); h.refreshCw(); h.at("CW c1", "gone: the one that took its place");
        h.press(DOWN, RIGHT, RIGHT, RIGHT, RIGHT); h.cw = new ArrayList<>(); h.refreshCw(); h.at("WL w5", "another shelf empties: you stay");
        h.wl = list("w", 1, 2); h.fillWatchlist(); rest(); h.sane(true); h.at("WL w2", "shorter: the nearest left");
        h.cw = list("c", 5); h.refreshCw(); h.at("WL w2", "another shelf comes back: you stay");
        h.wl = new ArrayList<>(); h.fillWatchlist(); rest(); h.sane(true); h.at("SVC s1", "the open shelf empties: the next one");
        h.press(RIGHT); h.svc = new ArrayList<>(); h.refillKeepingFocus(h.svcRow, h::fillServices); rest(); h.sane(true); h.at("CW c5", "no next: the one before");
        h.cw = new ArrayList<>(); h.refreshCw(); h.at("DOCK", "none at all: the dock");
        h.press(DOWN); h.at("DOCK", "nothing to open"); h.press(RIGHT, UP, DOWN); h.at("DOCK", "the dock still works");
        h.svc = list("s", 1); h.fillRows(); rest(); h.press(DOWN); h.at("SVC s1", "only services");

        h = home(); h.press(DOWN, DOWN, RIGHT, RIGHT); // the same shelf in another profile
        h.wl = list("p", 1, 2, 3, 4); h.build(); rest(); h.sane(true); h.at("DOCK", "another profile: the dock");
        h.press(DOWN, DOWN); h.at("WL p1", "and nothing remembered from the one before");

        h = home(); h.press(DOWN, DOWN, RIGHT); // a menu over a card
        h.openMenu(); h.closeMenu(); rest(); h.sane(true); h.at("WL w2", "closed: the same card");
        h.openMenu(); h.wl = list("w", 1, 5, 6); h.fillWatchlist(); rest(); h.closeMenu(); rest(); h.sane(true); is(focused.parent == h.wlRow, "its card is gone: another on the shelf, " + h.where());
        h.openMenu(); h.wl = new ArrayList<>(); h.fillWatchlist(); rest(); h.sane(true); h.closeMenu(); rest(); h.sane(true); h.at("SVC s1", "the whole shelf is gone: the one that took its place");
        h.press(RIGHT); h.openMenu(); h.cw = new ArrayList<>(); h.fillRows(); rest(); h.closeMenu(); rest(); h.sane(true); is(focused.parent == h.svcRow, "the rows were filled under it: still that shelf");
        h.openMenu(); h.svc = new ArrayList<>(); h.fillRows(); rest(); h.sane(true); h.closeMenu(); rest(); h.sane(true); h.at("DOCK", "and the last one gone: the dock");
        h.press(RIGHT); View tile = focused; h.openMenu(); rest(); h.closeMenu(); rest(); is(focused == tile, "a menu of the dock: back on its tile");

        h = home(); h.press(DOWN, DOWN); h.topBarBtns.get(1).requestFocus(); h.openMenu(); rest(); h.closeMenu(); rest(); h.sane(true); h.at("BAR", "a menu of the top bar, with a shelf open");
        h.press(DOWN); h.at("WL w1", "Down from the bar: the open shelf");
        refuse = 1; h.quick(UP); h.quick(DOWN); refuse = 0; // the first press's card couldn't take focus yet
        rest(); h.sane(true);
    }

    void refreshCw() { // as applyNuvioResult: hold, fill, and the Watchlist's progress lines with it
        HeldFocus held = holdFocus(cwRow);
        try { fillContinue(); if (wlHas && (focused == null || focused.parent != wlRow)) fillWatchlist(); } finally { releaseFocus(held); }
        rest(); sane(true);
    }

    static List<String> some(Random r, String p, int max) {
        List<String> l = new ArrayList<>();
        if (r.nextInt(4) == 0) return l;
        for (int i = 1; i <= max; i++) if (r.nextBoolean()) l.add(p + i);
        if (r.nextInt(3) == 0) Collections.shuffle(l, r);
        return l;
    }

    /** The shelf a press should lead to, worked out on its own: the filled shelves as a list, the dock before them. */
    int expected(int code) {
        List<Integer> full = new ArrayList<>(); full.add(ShelfStage.DOCK);
        if (!cw.isEmpty()) full.add(0); if (!wl.isEmpty()) full.add(1); if (!svc.isEmpty()) full.add(2);
        int i = full.indexOf(stage.open());
        return full.get(Math.max(0, Math.min(full.size() - 1, code == DOWN ? i + 1 : i - 1)));
    }

    static void random(long seed) {
        Random r = new Random(seed);
        HomeActivity h = home();
        trail = "seed " + seed + ":";
        for (int n = 0; n < 120; n++) {
            int what = r.nextInt(100), was = h.stage.open();
            boolean onDock = focused != null && focused.parent == h.dockRow, onBar = h.topBarBtns.contains(focused), onShelf = h.shelvesOpen && focused != null && focused.parent == h.shelfRow(was);
            String tag = onShelf ? (String) focused.tag : null;
            refuse = what < 70 && r.nextInt(12) == 0 ? 1 : 0; // a key's own move; a card that was just added always takes it
            if (what < 70) {
                int code = what < 25 ? DOWN : what < 42 ? UP : what < 60 ? RIGHT : what < 67 ? LEFT : OK;
                int want = h.expected(code);
                trail += " " + code;
                h.key(code);
                if ((code == UP || code == DOWN) && !sheet && (h.shelvesOpen || was >= 0 ? !onBar : onDock && code == DOWN)) is(h.stage.open() == want, "to " + want + " from " + was + ", not " + h.stage.open());
                else if (code != UP && code != DOWN) is(h.stage.open() == was, "Left, Right and OK never change the shelf");
            } else if (what < 75 && !sheet) { trail += " back"; h.back(); is(!h.shelvesOpen, "Back leaves the shelves");
            } else if (what < 92) {
                int which = r.nextInt(4);
                trail += " fill" + which;
                boolean wasFull = was == 0 ? !h.cw.isEmpty() : was == 1 ? !h.wl.isEmpty() : was != 2 || !h.svc.isEmpty();
                if (which == 0 || which == 3) h.cw = some(r, "c", 8);
                if (which == 1 || which == 3) { h.wl = some(r, "w", 8); h.twoLists = r.nextBoolean(); }
                if (which == 2 || which == 3) h.svc = some(r, "s", 6);
                if (which == 0) { HeldFocus held = h.holdFocus(h.cwRow); h.fillContinue(); h.releaseFocus(held); }
                if (which == 1) h.fillWatchlist();
                if (which == 2) h.refillKeepingFocus(h.svcRow, h::fillServices);
                if (which == 3) h.fillRows();
                List<String> now = was == 0 ? h.cw : was == 1 ? h.wl : h.svc;
                if (was >= 0 && !now.isEmpty()) {
                    is(h.stage.open() == was, "a refresh never changes a shelf that still has something");
                    if (onShelf && !sheet && refuse == 0 && now.contains(tag)) { rest(); is(tag.equals(focused.tag), "nor the card you're on: " + tag + " became " + h.where()); }
                }
            } else if (what < 93 && !sheet) { trail += " home"; h.homeButton(); is(!h.shelvesOpen, "the Home button leaves the shelves");
            } else if (what < 94) { trail += " build"; if (sheet) sheet = false; h.build(); is(!h.shelvesOpen, "built again: the dock");
            } else if (sheet) { trail += " close"; h.closeMenu(); rest();
            } else { trail += " menu"; h.openMenu(); }
            h.sane(false);
            int wait = r.nextInt(4);
            if (wait == 0) frame(); else if (wait == 1) animations(); else if (wait == 2) { rest(); h.sane(true); }
        }
        refuse = 0;
        if (sheet) h.closeMenu();
        rest(); h.sane(true);
    }

    public static void main(String[] args) {
        walks();
        sheet = false; refuse = 0;
        int runs = Integer.parseInt(args[0]);
        for (int i = 0; i < runs; i++) { random(i); sheet = false; refuse = 0; }
        System.out.println("PASS: one shelf at a time, " + checks + " checks (walks, and " + runs + " random runs of 120 steps)");
    }
}
'''

code = stub.replace("//METHODS", methods).replace("//KEYS", keys).replace("//BACK", back)
code = code.replace("android.util.Log", "Log")
java_home = os.environ.get("JAVA_HOME")
javac = str(Path(java_home) / "bin/javac") if java_home else shutil.which("javac")
java = str(Path(java_home) / "bin/java") if java_home else shutil.which("java")
if not javac or not java:
    raise SystemExit("The shelf probe needs a JDK on PATH or JAVA_HOME")
with tempfile.TemporaryDirectory(prefix="vesper-shelf-probe-") as work:
    folder = Path(work)
    (folder / "HomeActivity.java").write_text(code, encoding="utf-8")
    shutil.copy(src / "ShelfStage.java", folder)
    subprocess.run([javac, "-nowarn", "-encoding", "UTF-8", "-d", ".", "HomeActivity.java", "ShelfStage.java"], cwd=folder, check=True)
    subprocess.run([java, "-cp", ".", "com.vesper.home.HomeActivity", "3000"], cwd=folder, check=True)
