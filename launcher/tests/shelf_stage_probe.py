"""One shelf at a time over the Cinema Dock (1.8.0): Home's own navigation code, taken from HomeActivity.java as it is,
run against a small stand-in for Android's views and focus. Fixed walks first, then random keys, refreshes, menus and
profile switches in any order, with the next key coming before posted work and animations as often as after them.

1.8.2: the same for One shelf at a time switched off, all the shelves together over the dock. Between rows Home uses
Classic's columns (moveByColumn), which need real sizes: here a stand-in goes to the row below or above, on the card
at the same place. Which card that is on a TV is for the emulator and RefreshRegression (Glide).

1.9.0: the Spotlight's films also change while the highlight rests on one of your own apps in the closed dock. Home's
own rule (spotTurn, spotArm, trendTick, restoreSpotlightIfNeeded) runs here on a pretend clock, and every film change,
in the walks and the random runs, must come where and when it may. All of it at Compact, Normal and Large (the cards
grow, the screen doesn't); in Classic the rule leaves only More info.

1.9.1: See all (GitHub #10), the last card of an add-on list's row on the Watchlist shelf, found by its tag. Right from
the last title goes to it, Right on it stays, a refresh keeps the highlight on it, and coming back from its grid finds
it where it was, the row as it was: both shelf modes and Classic, at every size, and in the random runs. Where the card
sits in the row is HomeActivity.fillWatchlist's, checked by RefreshRegression; here the stand-in puts it there.

1.9.1: What's new (openWhatsNew, returnTarget, backFromWhatsNew): opened over a card in a lower, scrolled row, a tile
of the dock, More info, the top bar and the pill, ended by you or by something taking over, with the rows filled again
behind it or not: the highlight and the row are where they were, or on what took the card's place.

1.9.2: each list on its own shelf (ShelfStage.lists, bringList): Up and Down go through the Watchlist, For you and the
add-on lists one by one, every list with its own card, in one row that's filled again. Lists come, go and wait while
you're in them. Which list HomeActivity.fillWatchlist puts in the row is RefreshRegression's; here the stand-in does it.

1.9.2: your Nuvio collections (listShelves, rowShelf): each a shelf after your lists, with the lists together on one
shelf (its switch still in place) or on their own, and no lists at all; a file added, replaced or taken away while
you're on any shelf; not in Classic. With all the shelves at once each has a row of its own (placeStack, bringRow):
three rows on screen, two at Large, the others above and below, one more with every Down or Up, never one skipped, the
line under them naming the next; a row out of sight holds no folders, and is where you left it when it's back."""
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
    "    private boolean[] filledShelves()", "    private boolean stackKey(int code, View f)", "    private boolean heroCompact()", "    private void startRowsOver()", "    private List<LinearLayout> visibleShelves()", "    private List<LinearLayout> stackRows()", "    private List<LinearLayout> shelfRows()", "    private static View blockOf(", "    private void bringRow(LinearLayout to, boolean down)", "    private void placeStack(LinearLayout to)", "    private String rowName(LinearLayout row)", "    private void stackCollections(",
    "    private LinearLayout shelfRow(int shelf)", "    private LinearLayout shelfBlock(int shelf)",
    "    private View firstShelfItem()", "    private boolean shelfKey(int code, View f)",
    "    private void moveShelf(boolean down)", "    private boolean bringList()", "    private String rowShelf()", "    private static boolean isCollection(", "    static List<String> listShelves(", "    private void showShelf(boolean down, boolean focus)",
    "    private void placeShelves()", "    private void shelvesChanged()", "    private void focusNow(View target)",
    "    private void focusSoon(final View target)", "    private void menuChanged()", "    private static void pillLetGo(View cap)", "    private View dockStart()", "    private boolean focusInPlace()",
    "    private void setShelvesOpen(boolean open, boolean animate)", "    private float shelfRise()",
    "    static int preservedIndex(List<String> keys, String selectedKey, int previousIndex)",
    "    private static List<View> focusableCards(LinearLayout row, List<String> tags)",
    "    private static final class HeldFocus", "    private HeldFocus holdFocus(LinearLayout... rows)",
    "    private void releaseFocus(HeldFocus h)", "    private boolean takeFocus(View t)",
    "    private void refillKeepingFocus(LinearLayout row, Runnable fill)", "    private boolean isShelfCard(View f)",
    "    private static View rowEnd(ViewGroup row, boolean start)", "    private View dockEnd(boolean start)",
    "    private static boolean isDpad(int k)", "    private View startingPoint()", "    private void focusDefault()",
    # 1.9.0: when the Spotlight's films change
    "    private void restoreSpotlightIfNeeded()", "    static boolean callOffComing(", "    private static boolean isTrendKey(Object key)", "    static int spotPlace(", "    static boolean dockAppTag(Object tag)",
    "    static int spotTurn(", "    private int spotPlaceNow()", "    private boolean spotCovered()", "    private void spotArm(boolean restart)",
    # 1.9.1: What's new and the way back from it
    "    private void openWhatsNew()", "    private void backFromWhatsNew(View t)", "    private View returnTarget(", "    private void takePill()",
    "    private void armTrend(long delayMs)", "    private void disarmTrend()", "    static long trendLeft(", "    static final class Countdown",
])
methods += "\n\n" + method("    private final Runnable trendTick = new Runnable() {") + ";"


def line(start):
    """The one line of HomeActivity.java that starts so."""
    found = [l for l in home.splitlines() if l.startswith(start)]
    assert len(found) == 1, "HomeActivity.java no longer has exactly one line: " + start
    return found[0]


methods += "\n" + "\n".join(line(s) for s in [
    "    static final int SPOT_STILL = ", "    static final int TURN_STOP = ", "    static final long OK_HOLD_MS = ",
    "    private static final String DOCK_TAG = ", "    private final Countdown trendClock = ",
    "    static final String SEE_ALL = ", # 1.9.1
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
    static long clock;         // ms: each frame is 16
    static final List<HorizontalScrollView> scrollers = new ArrayList<>();
    static int CARD = 200; // px: a card at Normal; Compact and Large make it smaller and larger (1.9.0)
    static final int WIDE = 600; // px: a row on screen

    static class View {
        static final int VISIBLE = 0, INVISIBLE = 4, GONE = 8, NO_ID = -1;
        ViewGroup parent; int vis = VISIBLE, id = NO_ID, scrollX; boolean focusable = true; Object tag; float alpha = 1f, ty; String name = "";
        Anim anim;
        ViewGroup getParent() { return parent; }
        int minHeight; void setMinimumHeight(int h) { minHeight = h; }
        Object getTag() { return tag; }
        int getId() { return id; }
        int getScrollX() { return scrollX; }
        void scrollTo(int x, int y) { scrollX = x; }
        boolean isFocusable() { return focusable; }
        void setFocusableInTouchMode(boolean f) { if (f) focusable = true; }
        void setFocusable(boolean f) { focusable = f; if (!f && focused == this) fallback(); }
        int getVisibility() { return vis; }
        void setVisibility(int v) { vis = v; if (v != VISIBLE && focused != null && focused.within(this)) fallback(); }
        boolean within(View v) { for (View p = this; p != null; p = p.parent) if (p == v) return true; return false; }
        boolean isAttachedToWindow() { return within(window); }
        boolean isShown() { for (View p = this; p != null; p = p.parent) { if (p.vis != VISIBLE) return false; if (p == window) return true; } return false; }
        boolean isFocused() { return focused == this; }
        boolean hasFocus() { return focused != null && focused.within(this); }
        // Android asks only the view itself whether it's visible, not what it sits in: a card out of sight can take focus
        boolean requestFocus() {
            if ((sheet && this != menu) || !focusable || vis != VISIBLE || !isAttachedToWindow()) return false;
            if (refuse > 0 && tag != null && !String.valueOf(tag).startsWith("dock:")) { refuse--; return false; }
            View was = focused;
            focused = this;
            if (was != this && current != null) current.focusMoved(was, this);
            // Android's requestChildFocus: the row brings the card on screen at once (scrollBy, which leaves its scroller alone)
            if (parent != null && parent.parent instanceof HorizontalScrollView) ((HorizontalScrollView) parent.parent).toChild(this);
            if (was == park && was != this) was.focusable = false; // the park's own listener
            return true;
        }
        void post(Runnable r) { posted.add(r); }
        void setAlpha(float a) { alpha = a; }
        void setTranslationY(float y) { ty = y; }
        Anim animate() { if (anim == null) anim = new Anim(this); return anim; }
    }
    /** What had focus went out of sight or away: Android gives it to the first thing on screen, the Search button. */
    static void fallback() { View was = focused; focused = null; if (was != null && current != null) current.focusMoved(was, null); search.requestFocus(); }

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
        View findViewWithTag(Object t) { for (View k : kids) if (t.equals(k.tag)) return k; return null; }
        void removeView(View v) { boolean had = focused != null && focused.within(v); if (kids.remove(v)) v.parent = null; if (had) fallback(); }
        void removeAllViews() {
            boolean had = focused != null && focused != this && focused.within(this);
            for (View k : kids) k.parent = null;
            kids.clear();
            if (had) fallback();
        }
    }
    static class LinearLayout extends ViewGroup {}
    /**
     * Android 14's HorizontalScrollView, as far as scrolling goes: smoothScrollBy starts a 250 ms slide (or, within
     * 250 ms of the last one, ends any slide and jumps); scrollTo and scrollBy move the row and leave a slide running;
     * each frame the row is drawn, a running slide puts it where the slide has got to (computeScroll).
     */
    static class HorizontalScrollView extends ViewGroup {
        boolean smooth = true, finished = true; long lastScroll = -100000, t0; int fromX, toX;
        boolean isSmoothScrollingEnabled() { return smooth; }
        void setSmoothScrollingEnabled(boolean b) { smooth = b; }
        int max() { View c = getChildAt(0); return c instanceof ViewGroup ? Math.max(0, ((ViewGroup) c).getChildCount() * CARD - WIDE) : 0; }
        int clamp(int x) { return Math.max(0, Math.min(max(), x)); }
        void scrollBy(int dx, int dy) { scrollTo(clamp(scrollX + dx), 0); }
        final void smoothScrollBy(int dx, int dy) {
            if (getChildCount() == 0) return;
            if (clock - lastScroll > 250) { fromX = scrollX; toX = clamp(scrollX + dx); t0 = clock; finished = false; }
            else { finished = true; scrollBy(dx, dy); }
            lastScroll = clock;
        }
        void smoothScrollTo(int x, int y) { smoothScrollBy(x - scrollX, y); }
        void computeScroll() {
            if (finished) return;
            long t = clock - t0;
            if (t < 250) scrollX = fromX + (int) ((toX - fromX) * t / 250f); else { scrollX = toX; finished = true; }
        }
        /** AnchoredRow: the card on the left margin; the Watchlist / For you switch stays whole while the first title has focus. */
        int target(View card) {
            ViewGroup cards = (ViewGroup) getChildAt(0);
            int i = cards.indexOfChild(card);
            if (cards.getChildCount() > 1 && WL_SWITCH.equals(cards.getChildAt(0).getTag()) && i <= 1) i = 0;
            return clamp(i * CARD);
        }
        void toChild(View card) { int d = target(card) - scrollX; if (d != 0) scrollBy(d, 0); }
        /** Android's arrowScroll: slide to the next card (doScrollX), then focus it. */
        void arrow(View to) { int d = target(to) - scrollX; if (d != 0) { if (smooth) smoothScrollBy(d, 0); else scrollBy(d, 0); } }
        /** Whether a card is wholly on screen. */
        boolean shows(View card) { int left = ((ViewGroup) getChildAt(0)).indexOfChild(card) * CARD - scrollX; return left >= 0 && left + CARD <= WIDE; }
    }
    static class AnchoredRow extends HorizontalScrollView {
        AnchoredRow() { focusable = false; scrollers.add(this); }
        void restoreFocusAfterRefresh(View t, int x, BooleanSupplier ok) { posted.add(() -> { if (t.isAttachedToWindow() && ok.getAsBoolean()) t.requestFocus(); }); }
    }
    static class TextView extends View { CharSequence text = ""; void setText(CharSequence s) { text = s; } }
    static class KeyEvent { static final int KEYCODE_DPAD_UP = 19, KEYCODE_DPAD_DOWN = 20, KEYCODE_DPAD_LEFT = 21, KEYCODE_DPAD_RIGHT = 22, KEYCODE_DPAD_CENTER = 23, KEYCODE_ENTER = 66; }
    static class V { static final int LARGE = 117; static int size(Object c) { return CARD == SIZES[2] ? LARGE : 100; } static float dpf(float f) { return f; } static void unclip(Object row) {} }
    static class Folders { static class Folder { String key; } static class Shelf { String title; List<Folder> folders = new ArrayList<>(); } }
    static class R { static class string { static final int hm_services = 1; } }
    static class Tr { static String s(int id) { return "Streaming services"; } }
    /** The main thread's queue: posts for the next frame, and delays on the pretend clock (the Spotlight's countdown). */
    static class Main {
        void post(Runnable r) { posted.add(r); }
        void postDelayed(Runnable r, long ms) { timed.add(new Timed(r, clock + ms)); }
        void removeCallbacks(Runnable r) { timed.removeIf(t -> t.r == r); }
    }
    static final class Timed { final Runnable r; final long at; Timed(Runnable r, long at) { this.r = r; this.at = at; } }
    static final List<Timed> timed = new ArrayList<>();
    static class SystemClock { static long uptimeMillis() { return clock; } }
    static class U { static final Main MAIN = new Main(); static final String P_APPS_FIRST = "apps_first", P_SERVICES = "services_shelf"; }
    static class Prefs { boolean getBoolean(String k, boolean d) { return d; } }
    static class Menu { boolean isOpen() { return sheet; } }
    static class Ring { View on; void hide(int ms) { on = null; } } // on: the card it was asked to go round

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
    boolean cinemaDock = true, shelvesOpen, cwHas, wlHas, ambient, reducedMotion, allShelves, classicFull;
    int heroSyncs; // syncDockHero needs real sizes: here it only counts
    int defaultFocusId, inputVersion, menuTurn, focusAsk;
    String wlSide = "wl", mixSide = "wl", movingPkg;
//SIDES
    Object displayedHeroKey, pendingHeroKey, heroKey;

    View getCurrentFocus() { return focused; }
    View findViewById(int id) { return id == 1 ? spotBtn : null; }
    boolean sheetOpen() { return sheet; }
    boolean spotReady() { return true; }
    String sideName(String side) { return ownShelves || side.equals(SIDE_MIX) || isCollection(side) ? "list " + side : "wl".equals(side) ? "Watchlist" : "For you"; }
    // each list on its own shelf (1.9.2): every list's titles, in order; what waits while you're in the row
    boolean ownShelves;
    final Map<String, List<String>> own = new LinkedHashMap<>();
    Runnable waiting;
    int fills;
    void takeWaitingLists() { Runnable w = waiting; waiting = null; if (w != null) w.run(); }
    List<String> sides() { List<String> l = new ArrayList<>(); for (Map.Entry<String, List<String>> e : own.entrySet()) if (!e.getValue().isEmpty()) l.add(e.getKey()); return l; }
    // your collections (1.9.2): "co:0" and so on, each with its folders; what the row stands for, from Home's own listShelves
    final Map<String, List<String>> col = new LinkedHashMap<>();
    List<String> shelves() { if (allShelves) return new ArrayList<>(); return listShelves(ownShelves ? sides() : wl.isEmpty() ? new ArrayList<>() : Arrays.asList("wl"), ownShelves, cinemaDock && !allShelves ? col.size() : 0); }
    boolean many() { return !shelves().isEmpty(); }
    List<String> rows() { return many() || !wlFull() ? shelves() : Arrays.asList(SIDE_MIX); } // the lists' one shelf by itself too
    List<String> held(String shelf) {
        if (shelf.startsWith("co:")) return col.get(shelf);
        if (ownShelves) return own.get(shelf);
        List<String> l = new ArrayList<>(wl); if (twoLists) l.add(0, WL_SWITCH); return l;
    }
    // with all the shelves at once: a row each, from the same file
    final List<LinearLayout> coRows = new ArrayList<>();
    LinearLayout stackTop;
    int stackAt, stackHigh = 100, made; // made: how often a folder's tile was
    boolean lastDpadRun;
    View cwHead = new View();
    List<Folders.Shelf> collections = new ArrayList<>();
    List<Folders.Shelf> file() {
        List<Folders.Shelf> out = new ArrayList<>();
        for (Map.Entry<String, List<String>> e : col.entrySet()) {
            Folders.Shelf s = new Folders.Shelf(); s.title = "file " + e.getKey();
            for (String k : e.getValue()) { Folders.Folder f = new Folders.Folder(); f.key = k; s.folders.add(f); }
            out.add(s);
        }
        return out;
    }
    /** As Home's own, which RefreshRegression looks at: a block with its row for each, after your lists. */
    void buildCollections() {
        for (int i = 0; i < collections.size(); i++) {
            LinearLayout block = new LinearLayout(); block.focusable = false; block.vis = View.GONE; block.parent = shelvesBox;
            shelvesBox.kids.add(shelvesBox.kids.indexOf(svcBlock), block);
            LinearLayout row = rowIn(block); coRows.add(row);
            ((HorizontalScrollView) row.parent).setSmoothScrollingEnabled(!reducedMotion);
        }
    }
    View makeFolderTile(Folders.Shelf s, Folders.Folder f) { made++; View v = new View(); v.tag = f.key; return v; }
    void addToRow(LinearLayout r, View v) { r.add(v); }
    void refreshDockCaption() {}
    boolean wlFull() { return many() || !ownShelves && !wl.isEmpty(); }
    boolean dockMoveKey(int code, View f) { return false; }
    // the pill at the top left (1.9.1): only in pillWalks (it's focusable only once Left reaches it); its rule is
    // TopPill's, checked in RefreshRegression
    View songCap, sleepChip;
    View barFirst() { return search; }
    boolean sleepShown() { return false; }
    void pillKey(int to) { throw new AssertionError("the pill's keys ran without a pill"); }
    void nudge(View v, boolean right) {}
    void updateAtmospherePause() {}
    void syncHeroEyebrow(Object key) {}
    void syncDockHero() { heroSyncs++; }
    boolean liveHeroUp() { return false; } // no Live TV picture in these walks
    void showGreeting() {}
    boolean wallpaperMode() { return false; }
    void setAccent(Integer raw) {}
    static final class Wall { void release() {} }
    Wall wall;

    // ------------------------------------------------------------------ What's new (1.9.1): the card, as far as focus goes
    static class FrameLayout extends ViewGroup {}
    FrameLayout ui;
    static class WhatsNew {
        interface Host { void answered(); void closed(boolean taken); default FrameLayout lineOn() { return null; } }
        static int marked;
        static void markSeen(HomeActivity h) { marked++; }
        static class Card {
            final Host told;
            Card(HomeActivity h, ViewGroup host, boolean onHome, Host told) { this.told = told; }
            boolean isOpen() { return sheet; }
            void show() { sheet = true; menu.vis = View.VISIBLE; menu.requestFocus(); }
            /** As the real one: Home can take focus again, it's told, and only then the card goes. */
            void end(boolean taken) {
                sheet = false;
                told.closed(taken);
                final View gone = menu;
                if (taken) gone.setVisibility(View.GONE); else posted.add(() -> gone.setVisibility(View.GONE));
            }
        }
    }
    ViewGroup root;
    WhatsNew.Card whatsNew;
    boolean whatsNewChecked;
    int inputs, offers;
    void noteInput() { inputs++; }
    void offerUpdateSoon(long ms) { offers++; }

    // ------------------------------------------------------------------ the Spotlight (1.9.0), as far as its countdown goes
    static HomeActivity current;
    static final long TREND = 480; // ms: a short countdown, so the walks see many
    long trendMs() { return TREND; }
    List<Object> trend = new ArrayList<>(Arrays.asList("t0", "t1", "t2", "t3"));
    int trendIdx, flips;
    boolean started = true, resumed = true, windowFocus = true, settingsOver, okHeld;
    long movedAt, backAt; // when the highlight last moved, when Home last came back
    boolean hasWindowFocus() { return windowFocus; }
    void showTrend(int i) { // as showTrend(i, true): the title, then the countdown as Home's rule says
        if (i != trendIdx) turned();
        trendIdx = i;
        heroKey = "trend:" + i;
        spotArm(true);
    }
    /** The listeners Home hangs on More info (buildSpot), the dock's tiles (dockIconWrap) and the top bar's buttons (topBarFocus), as they are. */
    void focusMoved(View was, View now) {
        movedAt = clock;
        if (was != null && was == spotBtn) disarmTrend(); // More info losing the highlight
        if (now == null) return;
        if (isShelfCard(now)) focusRing.on = now; // glideFocus
        if (now == spotBtn) { disarmTrend(); if (callOffComing(heroKey, pendingHeroKey)) heroKey = null; showTrend(trendIdx); } // gaining it: a fresh countdown
        else if (dockRow != null && now.parent == dockRow) {
            if ("dock:live".equals(now.tag)) heroKey = "svc:live"; // Live TV's tile shows Live TV
            else restoreSpotlightIfNeeded(); // an app's tile, and All apps'
        }
        else if (topBarBtns.contains(now)) spotArm(true); // a button of the top bar (asked on Reddit, 20 Dec)
    }
    /** A film changes: only on More info, one of your apps or All apps on the closed dock or its top bar, nothing over Home, never under your thumb. */
    void turned() {
        flips++;
        View f = focused;
        boolean info = f != null && f == spotBtn;
        boolean app = f != null && dockRow != null && f.parent == dockRow && (String.valueOf(f.tag).startsWith("dock:app.") || "dock:all".equals(f.tag)); // All apps too (1.9.1), never Live TV
        boolean bar = f != null && topBarBtns.contains(f);
        is(info || (cinemaDock && (app || bar) && !shelvesOpen && movingPkg == null), "the films change only on More info, or one of your apps, All apps or the top bar on the closed dock: " + where());
        is(!sheet && !ambient && !settingsOver && started && resumed && windowFocus, "and only with nothing over Home");
        is(!okHeld, "never while OK is down");
        is(clock - movedAt >= TREND, "never under your thumb: " + (clock - movedAt) + " ms after the highlight moved");
        is(clock - backAt >= TREND, "nor that soon after Home came back: " + (clock - backAt) + " ms");
    }
    static final String[] TILES = {"dock:app.one", "dock:app.two", "dock:live", "dock:all"};
    void dockTiles() { for (String t : TILES) dockRow.add(new View()).tag = t; }
    /** As fillDock: the tiles made again (an app moved), the highlight back on the same app's tile. */
    void refillDock() {
        Object tag = focused != null && focused.parent == dockRow ? focused.tag : null;
        dockRow.removeAllViews();
        dockTiles();
        for (View t : new ArrayList<>(dockRow.kids)) if (t.tag.equals(tag)) t.requestFocus();
    }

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
        if ((code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN) && isShelfCard(f) && column(f, code == KeyEvent.KEYCODE_DPAD_DOWN)) return;
        int step = code == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 0;
        if (step != 0 && f != null && f.parent instanceof LinearLayout) {
            View to = f.parent.getChildAt(f.parent.indexOfChild(f) + step);
            if (to != null && f.parent.parent instanceof HorizontalScrollView) ((HorizontalScrollView) f.parent.parent).arrow(to);
            if (to != null) to.requestFocus();
        }
    }

    /** Stand-in for moveByColumn: the row on screen below or above, the card at the same place (or the row's last). */
    boolean column(View f, boolean down) {
        List<LinearLayout> rows = new ArrayList<>();
        for (LinearLayout r : shelfRows()) if (r.getChildCount() > 0 && r.isShown()) rows.add(r);
        int at = rows.indexOf(f.parent), to = at + (down ? 1 : -1);
        if (at < 0 || to < 0 || to >= rows.size()) return false;
        LinearLayout row = rows.get(to);
        return row.getChildAt(Math.min(f.parent.indexOfChild(f), row.getChildCount() - 1)).requestFocus();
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
    boolean seeAll; // the side on screen is an add-on list with more to see: its row ends in See all (1.9.1)

    static LinearLayout box(ViewGroup in) { LinearLayout l = in.add(new LinearLayout()); l.focusable = false; return l; }
    static LinearLayout rowIn(LinearLayout block) { AnchoredRow a = block.add(new AnchoredRow()); LinearLayout r = a.add(new LinearLayout()); r.focusable = false; return r; }

    /** Home is built: at the start, for another profile, after a change of size or layout (build() clears the stage). */
    void build() {
//CLOSE
        window = new ViewGroup();
        posted.clear(); ends.clear(); scrollers.clear(); focused = null;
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
        current = this;
        dockTiles(); // your two apps, Live TV, All apps
        shelvesBox = box(window);
        cwBlock = box(shelvesBox); cwRow = rowIn(cwBlock);
        wlBlock = box(shelvesBox); wlRow = rowIn(wlBlock);
        svcBlock = box(shelvesBox); svcRow = rowIn(svcBlock);
        for (HorizontalScrollView s : scrollers) s.setSmoothScrollingEnabled(!reducedMotion); // as row() does
        collections = file();
        if (allShelves) buildCollections();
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
        if (!allShelves && (ownShelves || !col.isEmpty() || isCollection(wlSide))) { fillOwn(); return; }
        stage.lists(shelves());
        View cur = focused;
        boolean had = cur != null && cur.parent == wlRow;
        Object tag = had ? cur.tag : null; int at = had ? wlRow.indexOfChild(cur) : -1;
        HeldFocus held = had ? holdFocus(wlRow) : null;
        wlRow.removeAllViews();
        wlHas = !wl.isEmpty();
        shelvesChanged();
        if (wlHas) cards(wlRow, twoLists ? WL_SWITCH : null, wl);
        if (wlHas && seeAll) wlRow.add(new View()).tag = SEE_ALL; // the row's last card, as fillWatchlist adds it
        if (had) releaseFocus(held);
    }
    void fillOwn() {
        fills++;
        String was = rowShelf();
        HeldFocus held = holdFocus(wlRow);
        wlRow.removeAllViews();
        List<String> now = shelves();
        stage.lists(now);
        wlHas = wlFull();
        String shelf = stage.list();
        wlSide = now.isEmpty() || shelf == null || SIDE_MIX.equals(shelf) ? mixSide : shelf;
        shelvesChanged();
        if (wlHas) cards(wlRow, null, held(rowShelf()));
        View to = held != null && wlHas && !rowShelf().equals(was) ? firstShelfItem() : null;
        if (to != null) to.requestFocus();
        releaseFocus(held);
    }
    void fillRows() {
        HeldFocus held = holdFocus(cwRow, svcRow);
        try { fillContinue(); fillWatchlist(); fillServices(); } finally { releaseFocus(held); }
    }

    /** The Home button, as onNewIntent does it: at once, without the animation. */
    void homeButton() { if (cinemaDock && shelvesOpen) setShelvesOpen(false, false); focusDefault(); }

    static void frame() {
        clock += 16;
        for (HorizontalScrollView s : new ArrayList<>(scrollers)) if (s.isShown()) s.computeScroll(); // only rows that are drawn
        List<Runnable> now = new ArrayList<>(posted); posted.clear(); for (Runnable r : now) r.run();
        List<Timed> due = new ArrayList<>(); for (Timed t : timed) if (t.at <= clock) due.add(t);
        timed.removeAll(due); for (Timed t : due) t.r.run();
    }
    /** Time passes, frame by frame: a pause between key presses. */
    static void pause(int ms) { for (long end = clock + ms; clock < end; ) { frame(); animations(); } }
    static void animations() { List<Runnable> now = new ArrayList<>(ends); for (Runnable r : now) if (ends.remove(r)) r.run(); }
    static void rest() { for (int i = 0; i < 5; i++) { frame(); animations(); } refuse = 0; }

    // ------------------------------------------------------------------ checks
    static int checks;
    static String trail = "";
    static void is(boolean ok, String what) { checks++; if (!ok) throw new AssertionError(what + "   after: " + trail); }
    String where() {
        String row = focused == null ? "nothing" : focused.parent == cwRow ? "CW" : focused.parent == wlRow ? "WL" : focused.parent == svcRow ? "SVC"
                : coRows.contains(focused.parent) ? "CO" + coRows.indexOf(focused.parent) : focused.parent == dockRow ? "DOCK" : focused == spotBtn ? "INFO" : topBarBtns.contains(focused) ? "BAR" : "elsewhere";
        return row + (focused != null && focused.tag != null && focused.parent != dockRow ? " " + focused.tag : "");
    }
    void at(String want, String what) { is(want.equals(where()), what + ": on " + where() + ", not " + want); }

    /** What must hold whenever Home has come to rest, and for the open shelf at any moment. */
    void sane(boolean rested) {
        int shown = 0;
        LinearLayout[] blocks = {cwBlock, wlBlock, svcBlock}, rows = {cwRow, wlRow, svcRow};
        boolean[] has = {!cw.isEmpty(), wlFull(), !svc.isEmpty()};
        is(heroCompact() == (allShelves && shelvesOpen), "the title is compact exactly while all the shelves are on screen");
        if (shelvesOpen && allShelves) {
            List<LinearLayout> full = full();
            for (LinearLayout b : blocks) if (!full.contains(rowOf(b))) is(b.vis == View.GONE, "an empty one takes no room");
            is(!full.isEmpty() && stage.open() != ShelfStage.DOCK, "never open with nothing on any shelf");
            int fits = !coRows.isEmpty() && CARD == SIZES[2] ? 2 : 3, first = -1, last = -1, on = 0;
            for (int i = 0; i < full.size(); i++) if (blockOf(full.get(i)).vis == View.VISIBLE) { on++; last = i; if (first < 0) first = i; }
            is(on == Math.min(fits, full.size()) && last - first + 1 == on, "as many as fit on screen, in a row: " + first + " to " + last + " of " + full.size());
            is(shelfCue.vis == (full.size() <= fits ? View.GONE : last < full.size() - 1 ? View.VISIBLE : View.INVISIBLE), "the line under them only when they don't all fit, and names one only while there is one");
            if (shelfCue.vis == View.VISIBLE) is(shelfCue.text.equals("\u2193  " + title(full.get(last + 1))), "the one that Down brings after these: " + shelfCue.text);
            is((cwHead.vis == View.VISIBLE) == (full.size() > fits), "Continue watching has its heading when there's room for it");
            for (LinearLayout r : shelfRows()) is(blockOf(r).minHeight == (full.size() > fits ? stackHigh : 0), "all as high as each other then: the title over them never moves");
            for (int i = 0; i < coRows.size(); i++) {
                List<String> tags = new ArrayList<>(); for (View v : coRows.get(i).kids) tags.add((String) v.tag);
                is(tags.equals(blockOf(coRows.get(i)).vis == View.VISIBLE ? new ArrayList<>(col.values()).get(i) : new ArrayList<String>()), "a collection has its folders while it's on screen, and only then: " + tags);
                is(shelvesBox.kids.indexOf(blockOf(coRows.get(i))) == 2 + i, "in the file's order, between your lists and the services");
            }
            is(shelvesBox.kids.size() == 4 + col.size(), "and no row of an older file");
        } else if (shelvesOpen) {
            for (int i = 0; i < 3; i++) {
                if (blocks[i].vis == View.VISIBLE) { shown++; is(i == stage.open(), "the shelf on screen is the open one"); }
                is((blocks[i].vis == View.GONE) == !has[i], "an empty shelf takes no room, a full one keeps its own");
            }
            is(shown == 1, "one shelf on screen, not " + shown);
            is(has[stage.open()], "the open shelf has something in it");
            String list = null; // the list below, when each has its own shelf
            if (many()) {
                List<String> l = shelves();
                if (stage.open() == 1) {
                    String row = rowShelf();
                    is(row.equals(stage.list()) && l.contains(row), "the row holds the list that's open: " + row + ", " + stage.list());
                    list = l.indexOf(row) + 1 < l.size() ? l.get(l.indexOf(row) + 1) : null;
                    List<String> tags = new ArrayList<>(); for (View v : wlRow.kids) tags.add((String) v.tag);
                    is(tags.equals(held(row)), "its own titles, a switch only on the shelf the lists share: " + tags);
                } else if (stage.open() == 0 && !l.isEmpty()) list = l.get(0);
            }
            boolean cue = list != null;
            if (cue) is(shelfCue.text.equals("\u2193  " + sideName(list)), "the line names the next list: " + shelfCue.text);
            else for (int i = stage.open() + 1; i < 3; i++) if (has[i]) { cue = true; is(shelfCue.text.equals("↓  " + (i == 1 ? sideName(wlSide) : "Streaming services")), "the line names the next shelf: " + shelfCue.text); break; }
            is(cue == (shelfCue.vis == View.VISIBLE), "a line only when there's a next shelf");
        } else is(stage.open() == ShelfStage.DOCK, "closed: no shelf is open");
        if (!rested) return;
        is((shelvesBox.vis == View.VISIBLE) == shelvesOpen && (dockArea.vis == View.VISIBLE) != shelvesOpen, "the shelves or the dock, never both or neither");
        View top = shelvesOpen ? shelvesBox : dockArea;
        is(top.alpha == 1f && top.ty == 0f, "and fully there, in their place");
        if (shelvesOpen && !allShelves) is(blocks[stage.open()].alpha == 1f && blocks[stage.open()].ty == 0f, "the open shelf too");
        if (shelvesOpen && allShelves) for (LinearLayout r : shelfRows()) for (View b = blockOf(r); b != null; b = null) is(b.alpha == 1f && b.ty == 0f, "every shelf, in its place");
        if (sheet) return;
        is(focused != null && focused.isShown(), "focus is on something you can see: " + where());
        is(focused != park, "and not parked");
        if (shelvesOpen && isShelfCard(focused)) is(focusRing.on == focused, "with the ring round it (1.9.2)");
        if (shelvesOpen && allShelves) is(visibleShelves().contains(focused.parent) || topBarBtns.contains(focused), "on a shelf (or the bar): " + where());
        else if (shelvesOpen) is(focused.parent == rows[stage.open()] || topBarBtns.contains(focused), "on the open shelf (or the bar): " + where());
    }

    /** All the shelves at once: every row with something in it, top to bottom, worked out on its own. */
    List<LinearLayout> full() {
        List<LinearLayout> l = new ArrayList<>();
        if (!cw.isEmpty()) l.add(cwRow);
        if (!wl.isEmpty()) l.add(wlRow);
        l.addAll(coRows);
        if (!svc.isEmpty()) l.add(svcRow);
        return l;
    }
    static LinearLayout rowOf(LinearLayout block) { return (LinearLayout) ((ViewGroup) block.kids.get(0)).kids.get(0); }
    String title(LinearLayout row) { return row == wlRow ? sideName(wlSide) : row == svcRow ? "Streaming services" : "file co:" + coRows.indexOf(row); }

    static List<String> list(String p, int... n) { List<String> l = new ArrayList<>(); for (int i : n) l.add(p + i); return l; }
    static final int UP = 19, DOWN = 20, LEFT = 21, RIGHT = 22, OK = 23;
    void press(int... codes) { for (int c : codes) { key(c); trail += " " + c; sane(false); rest(); sane(true); } }
    void quick(int... codes) { for (int c : codes) { key(c); trail += " " + c; sane(false); } }

    static HomeActivity home() { return home(false); }

    static HomeActivity home(boolean all) { return home(all, false); }

    static HomeActivity home(boolean all, boolean still) {
        HomeActivity h = new HomeActivity();
        h.allShelves = all;
        h.reducedMotion = still;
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

    String row() { String w = where(); return w.contains(" ") ? w.substring(0, w.indexOf(' ')) : w; }
    void onRow(String want, String what) { is(want.equals(row()), what + ": on " + where() + ", not " + want); }

    /** One shelf at a time off (1.8.2): all of them together, Up and Down from row to row. */
    static void stackWalks() {
        HomeActivity h = home(true);
        h.press(DOWN); h.at("CW c1", "Down from the dock: the top row's first card");
        h.press(UP); h.at("DOCK", "Up from the top row: the dock"); is(h.heroSyncs >= 2, "the title follows, open and closed");
        h.press(DOWN, RIGHT, DOWN); h.onRow("WL", "Down: the row below, not the next shelf alone");
        h.press(DOWN); h.onRow("SVC", "and the one below that");
        String last = h.where(); h.press(DOWN); h.at(last, "Down on the bottom row stays");
        h.press(UP); h.onRow("WL", "Up: the row above"); h.press(UP); h.onRow("CW", "and the top row"); h.press(UP); h.at("DOCK", "then the dock");
        h.press(DOWN, RIGHT); h.back(); rest(); h.sane(true); h.at("DOCK", "Back"); h.press(UP); h.at("INFO", "More info over the dock");
        h.press(DOWN, DOWN); h.homeButton(); rest(); h.sane(true); h.at("INFO", "the Home button");
        h.press(DOWN); for (LinearLayout r : new LinearLayout[] {h.cwRow, h.wlRow, h.svcRow}) r.parent.scrollX = 480; // rows left scrolled
        h.press(DOWN); h.at("CW c1", "open again: the top row's first card");
        for (LinearLayout r : new LinearLayout[] {h.cwRow, h.wlRow, h.svcRow}) is(r.parent.scrollX == 0, "and every row from its start, as with one shelf");

        h = home(true); h.quick(DOWN, DOWN, DOWN, DOWN, DOWN, DOWN); rest(); h.sane(true); h.onRow("SVC", "Down held: to the bottom row, no further");
        h.quick(UP, UP, UP, DOWN); rest(); h.sane(true); h.at("CW c1", "quickly up to the dock and down again");
        h.quick(DOWN); h.back(); h.quick(DOWN, RIGHT, DOWN, UP); rest(); h.sane(true); h.onRow("CW", "Back in between");
        h.quick(UP); animations(); h.quick(DOWN); animations(); rest(); h.sane(true); h.at("CW c1", "the old ending doesn't hide the shelves");

        h = home(true); h.cw = new ArrayList<>(); h.fillRows(); rest();
        h.press(DOWN); h.at("WL w1", "no Continue watching: the Watchlist's first title, not the list switch");
        h.press(UP); h.at("DOCK", "and Up from there is the dock");
        h.wl = new ArrayList<>(); h.fillRows(); rest(); h.press(DOWN); h.at("SVC s1", "only services"); h.press(UP); h.at("DOCK", "Up: the dock");
        h.svc = new ArrayList<>(); h.fillRows(); rest(); h.sane(true); h.at("DOCK", "none at all: the dock");
        h.press(DOWN); h.at("DOCK", "nothing to open"); h.press(RIGHT, UP, DOWN); h.at("DOCK", "the dock still works");

        h = home(true); h.press(DOWN, DOWN, RIGHT, RIGHT); // refreshes while on the middle row
        String on = h.where();
        h.cw = list("c", 9, 3); h.refreshCw(); h.at(on, "another row refills: you stay");
        h.wl = list("w", 3, 1, 2, 9); h.fillWatchlist(); rest(); h.sane(true); h.at(on, "your row reorders: the same card");
        h.wl = new ArrayList<>(); h.fillWatchlist(); rest(); h.sane(true); h.onRow("CW", "your row empties: the top row");
        h.wl = list("w", 1, 2); h.fillWatchlist(); rest(); h.sane(true); h.onRow("CW", "it comes back under you: you stay");
        is(h.wlBlock.vis == View.VISIBLE, "and it's on screen at once");
        h.cw = new ArrayList<>(); h.refreshCw(); h.at("WL w1", "the top row empties: the next one's first title");
        h.wl = new ArrayList<>(); h.svc = new ArrayList<>(); h.fillRows(); rest(); h.sane(true); h.at("DOCK", "all of them empty: the dock");

        h = home(true); h.press(DOWN, DOWN, RIGHT); // a menu over a card
        h.openMenu(); h.closeMenu(); rest(); h.sane(true); h.onRow("WL", "closed: the same row");
        h.openMenu(); h.wl = new ArrayList<>(); h.fillWatchlist(); rest(); h.sane(true); h.closeMenu(); rest(); h.sane(true); h.onRow("CW", "its row is gone: the top row");
        h.openMenu(); h.cw = new ArrayList<>(); h.svc = new ArrayList<>(); h.fillRows(); rest(); h.sane(true); h.closeMenu(); rest(); h.sane(true); h.at("DOCK", "every row gone: the dock");

        h = home(true); h.press(DOWN, DOWN, RIGHT); h.focusPark.setFocusable(true); h.focusPark.requestFocus(); // a refill's hold, not let go yet
        h.quick(RIGHT); rest(); h.sane(true); h.at("CW c1", "a key while focus waits on the park: back on the rows");
        h.focusPark.setFocusable(true); h.focusPark.requestFocus(); h.quick(DOWN); rest(); h.sane(true); h.onRow("CW", "Down too");

        h = home(true); h.press(DOWN, DOWN); h.topBarBtns.get(1).requestFocus(); h.press(DOWN); h.at("CW c1", "Down from the bar: the top row");
        h.build(); rest(); h.sane(true); h.at("DOCK", "built again (a profile, a size): the dock");
        h.allShelves = false; h.build(); rest(); h.sane(true); h.press(DOWN, DOWN); h.at("WL w1", "switched to one shelf at a time while Home runs");
        is(h.cwBlock.vis == View.INVISIBLE && h.shelfCue.vis == View.VISIBLE, "one shelf, with its line");
        h.allShelves = true; h.build(); rest(); h.sane(true); h.press(DOWN, DOWN); h.onRow("WL", "and back to all of them");
        is(h.cwBlock.vis == View.VISIBLE && h.svcBlock.vis == View.VISIBLE, "all three on screen");
    }

    /**
     * 1.8.2 (Codex's review): a row still sliding when the shelves close (Right just before Back) mustn't carry it off
     * once they open again, from where focus starts over. One shelf at a time and all at once, every row, Reduced
     * motion off and on, Down at once or after a while with the shelves out of sight (the slide is due but never
     * drawn). Then sliding as usual still slides.
     */
    static void scrollWalks() {
        String[] names = {"CW", "WL", "SVC"}, first = {"CW c1", "WL w1", "SVC s1"};
        for (boolean all : new boolean[] {true, false}) for (boolean still : new boolean[] {false, true}) for (int row = 0; row < 3; row++) for (boolean later : new boolean[] {false, true}) {
            String what = (all ? "all shelves, " : "one shelf, ") + names[row] + (still ? ", Reduced motion" : "") + (later ? ", Down a while later" : ", Down at once");
            HomeActivity h = home(all, still);
            h.press(DOWN); for (int i = 0; i < row; i++) h.press(DOWN);
            if (row == 1 && all) h.press(RIGHT); // off the list switch: the first title, the switch still whole (one shelf starts there)
            h.at(first[row], what + ": on the first title");
            pause(400);
            HorizontalScrollView hs = (HorizontalScrollView) focused.parent.parent;
            h.quick(RIGHT);
            is(still ? hs.finished && hs.scrollX > 0 : !hs.finished, what + ": Right slides (Reduced motion: jumps)");
            frame(); // a frame of it is drawn
            h.back();
            if (later) { animations(); pause(400); is(!h.shelvesOpen && h.shelvesBox.vis == View.GONE, what + ": closed, out of sight"); }
            h.quick(DOWN);
            if (!all) for (int i = 0; i < row; i++) { frame(); animations(); h.quick(DOWN); } // one shelf: on to that shelf again
            for (int f = 0; f < 30; f++) {
                frame(); animations();
                for (LinearLayout r : new LinearLayout[] {h.cwRow, h.wlRow, h.svcRow}) is(r.parent.scrollX == 0, what + ": every row stays at its start, frame " + f + ": " + r.parent.scrollX);
                is(((HorizontalScrollView) focused.parent.parent).shows(focused), what + ": the card with focus stays on screen");
            }
            h.sane(true); h.at(all ? "CW c1" : first[row], what + ": open again on the first card");
        }
        for (boolean all : new boolean[] {true, false}) for (boolean still : new boolean[] {false, true}) { // sliding as usual: a Right after the shelves have opened
            HomeActivity h = home(all, still);
            h.press(DOWN); pause(400);
            HorizontalScrollView hs = (HorizontalScrollView) focused.parent.parent;
            h.quick(RIGHT); frame(); frame();
            if (still) is(hs.scrollX == CARD, "Reduced motion: the row jumps to the next card");
            else is(hs.scrollX > 0 && hs.scrollX < CARD, "the row slides to the next card: " + hs.scrollX);
            pause(400); is(hs.scrollX == CARD && hs.shows(focused), "and ends with it on the left margin");
            h.press(RIGHT, RIGHT); pause(400); h.at("CW c4", "on along the row"); is(hs.shows(focused), "still on screen");
            h.cw = list("c", 9, 4, 1, 2, 3); h.refreshCw(); pause(400); h.at("CW c4", "a refresh keeps the card"); is(hs.shows(focused), "and on screen");
        }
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

    static void random(long seed) { random(seed, false); }

    static void random(long seed, boolean all) {
        Random r = new Random(seed), still = new Random(seed * 31 + 7); // its own, so the keys come as in 1.8.2
        Random more = new Random(seed * 17 + 3); // See all's own (1.9.1), for the same reason
        CARD = SIZES[(int) (seed % SIZES.length)];
        HomeActivity h = home(all);
        trail = "seed " + seed + ":";
        for (int n = 0; n < 120; n++) {
            int what = r.nextInt(100), was = h.stage.open();
            boolean onDock = focused != null && focused.parent == h.dockRow, onBar = h.topBarBtns.contains(focused), onShelf = h.shelvesOpen && focused != null && focused.parent == h.shelfRow(was);
            int rowAt = h.shelvesOpen && focused != null ? h.visibleShelves().indexOf(focused.parent) : -1; // all at once: which row
            if (all) onShelf = rowAt >= 0;
            LinearLayout myRow = onShelf ? (LinearLayout) focused.parent : null;
            String tag = onShelf ? (String) focused.tag : null;
            refuse = what < 70 && r.nextInt(12) == 0 ? 1 : 0; // a key's own move; a card that was just added always takes it
            if (what < 70) {
                int code = what < 25 ? DOWN : what < 42 ? UP : what < 60 ? RIGHT : what < 67 ? LEFT : OK;
                int want = h.expected(code);
                trail += " " + code;
                boolean opened = h.shelvesOpen, any = !h.cw.isEmpty() || !h.wl.isEmpty() || !h.svc.isEmpty();
                h.key(code);
                if (all) {
                    if (sheet) { /* the menu has the keys */ }
                    else if (onDock && code == DOWN) is(h.shelvesOpen == any, "Down from the dock opens them when one has something");
                    else if (rowAt >= 0 && code == UP) is(h.shelvesOpen == (rowAt > 0), "Up leaves only from the top row");
                    else if (opened && !onBar) is(h.shelvesOpen, "nothing else leaves them");
                } else if ((code == UP || code == DOWN) && !sheet && (h.shelvesOpen || was >= 0 ? !onBar : onDock && code == DOWN)) is(h.stage.open() == want, "to " + want + " from " + was + ", not " + h.stage.open());
                else if (code != UP && code != DOWN) is(h.stage.open() == was, "Left, Right and OK never change the shelf");
            } else if (what < 75 && !sheet) { trail += " back"; h.back(); is(!h.shelvesOpen, "Back leaves the shelves");
            } else if (what < 92) {
                int which = r.nextInt(4);
                trail += " fill" + which;
                boolean wasFull = was == 0 ? !h.cw.isEmpty() : was == 1 ? !h.wl.isEmpty() : was != 2 || !h.svc.isEmpty();
                if (which == 0 || which == 3) h.cw = some(r, "c", 8);
                if (which == 1 || which == 3) { h.wl = some(r, "w", 8); h.twoLists = r.nextBoolean(); h.seeAll = more.nextBoolean(); }
                if (which == 2 || which == 3) h.svc = some(r, "s", 6);
                if (which == 0) { HeldFocus held = h.holdFocus(h.cwRow); h.fillContinue(); h.releaseFocus(held); }
                if (which == 1) h.fillWatchlist();
                if (which == 2) h.refillKeepingFocus(h.svcRow, h::fillServices);
                if (which == 3) h.fillRows();
                List<String> now = was == 0 ? h.cw : was == 1 ? h.wl : h.svc;
                if (all) {
                    boolean any = !h.cw.isEmpty() || !h.wl.isEmpty() || !h.svc.isEmpty();
                    if (!any) is(!h.shelvesOpen, "every row empty: the dock");
                    List<String> mine = myRow == h.cwRow ? h.cw : myRow == h.wlRow ? h.wl : h.svc;
                    // (rows that only fill again after every one was empty for a moment may leave you on the dock, as with one shelf)
                    if (onShelf && !mine.isEmpty()) is(h.shelvesOpen, "a refresh never closes them while your row has something");
                    if (onShelf && !sheet && refuse == 0 && (mine.contains(tag) || h.keepsSeeAll(tag, myRow))) { rest(); is(tag.equals(focused.tag), "nor moves you off your card: " + tag + " became " + h.where()); }
                } else if (was >= 0 && !now.isEmpty()) {
                    is(h.stage.open() == was, "a refresh never changes a shelf that still has something");
                    if (onShelf && !sheet && refuse == 0 && (now.contains(tag) || h.keepsSeeAll(tag, myRow))) { rest(); is(tag.equals(focused.tag), "nor the card you're on: " + tag + " became " + h.where()); }
                }
            } else if (what < 93 && !sheet) { trail += " home"; h.homeButton(); is(!h.shelvesOpen, "the Home button leaves the shelves");
            } else if (what < 94) { trail += " build"; if (sheet) sheet = false; h.build(); is(!h.shelvesOpen, "built again: the dock");
            } else if (sheet) { trail += " close"; h.closeMenu(); rest();
            } else { trail += " menu"; h.openMenu(); }
            h.sane(false);
            int wait = r.nextInt(4);
            if (wait == 0) frame(); else if (wait == 1) animations(); else if (wait == 2) { rest(); h.sane(true); }
            if (still.nextInt(8) == 0) { trail += " rest"; pause((int) (TREND / 2 + still.nextInt((int) TREND * 2))); h.sane(true); } // the countdown is due
            if (still.nextInt(20) == 0) { h.okHeld = !h.okHeld; trail += h.okHeld ? " okdown" : " okup"; }
        }
        refuse = 0;
        h.okHeld = false;
        if (sheet) h.closeMenu();
        rest(); h.sane(true);
        CARD = 200;
    }

    /** The highlight was on See all and the row still ends in it. */
    boolean keepsSeeAll(String tag, LinearLayout row) { return SEE_ALL.equals(tag) && row == wlRow && seeAll && !wl.isEmpty(); }

    // ------------------------------------------------------------------ each list on its own shelf (1.9.2)
    static HomeActivity lists() {
        HomeActivity h = new HomeActivity();
        h.ownShelves = true;
        h.cw = list("c", 1, 2, 3); h.svc = list("s", 1, 2, 3, 4);
        h.own.put("wl", list("w", 1, 2, 3, 4)); h.own.put("fy", list("f", 1, 2, 3, 4, 5, 6)); h.own.put("ao:a", list("a", 1, 2, 3, 4, 5, 6, 7, 8));
        h.build(); rest(); trail = "lists"; h.sane(true);
        return h;
    }
    /** One list changes while Home runs. */
    void change(String side, int... n) { own.put(side, list(side.substring(side.indexOf(':') + 1, side.indexOf(':') + 2), n)); fillWatchlist(); }

    static void listWalks() {
        HomeActivity h = lists();
        int f = h.fills;
        h.press(DOWN); h.at("CW c1", "Continue watching first");
        h.press(DOWN); h.at("WL w1", "then the Watchlist"); is(h.fills == f, "which was waiting in the row");
        h.press(RIGHT, DOWN); h.at("WL f1", "then For you, at its first title"); is(h.fills == f + 1, "the row filled again, once");
        h.press(RIGHT, RIGHT, DOWN); h.at("WL a1", "then the add-on list"); h.press(RIGHT, RIGHT, RIGHT);
        f = h.fills;
        h.press(DOWN); h.at("SVC s1", "then the services"); h.press(DOWN); h.at("SVC s1", "the last shelf");
        h.press(UP); h.at("WL a4", "Up: the last list, on the title you left"); is(h.fills == f, "still in the row");
        h.press(UP); h.at("WL f3", "every list has its own"); h.press(UP); h.at("WL w2", "the Watchlist too");
        h.press(UP); h.at("CW c1", "Continue watching"); h.press(UP); h.at("DOCK", "and the dock");
        h.press(DOWN, DOWN, DOWN); h.at("WL f1", "from the dock everything starts over");
        h.press(DOWN); h.back(); rest(); h.sane(true); h.at("DOCK", "Back from the last list");
        h.press(DOWN, DOWN); h.at("WL w1", "the first list again, not the one you left the row with");
        h.press(DOWN, DOWN, DOWN); h.homeButton(); rest(); h.press(DOWN, DOWN, DOWN); h.at("WL w1", "after the Home button too");

        h = lists(); h.quick(DOWN, DOWN, DOWN, DOWN, DOWN, DOWN, DOWN); rest(); h.sane(true); h.at("SVC s1", "Down held: through all of them");
        h.quick(UP, UP, UP, UP, UP); rest(); h.sane(true); h.at("DOCK", "and Up again");

        h = lists(); h.cw = list("c"); h.build(); rest(); h.sane(true);
        h.press(DOWN); h.at("WL w1", "nothing to continue: Down opens the first list");
        h.press(DOWN, DOWN); h.back(); rest(); h.press(DOWN); h.at("WL w1", "also with another one still in the row");

        h = lists(); h.press(DOWN, DOWN, DOWN, RIGHT); h.change("fy"); rest(); h.sane(true); h.at("WL a1", "your list went: the next one, at its start");
        h.change("ao:a"); rest(); h.sane(true); h.at("WL w1", "or the one before it"); h.change("wl"); rest(); h.sane(true); h.at("SVC s1", "or the next shelf");
        h.change("fy", 1, 2); rest(); h.sane(true); h.at("SVC s1", "a list that comes back doesn't pull you away"); h.press(UP); h.at("WL f1", "it's above again");

        h = lists(); h.press(DOWN, DOWN, DOWN, RIGHT, RIGHT); h.change("fy", 3, 9, 1); rest(); h.sane(true); h.at("WL f3", "the same list, newer: your title keeps the highlight");
        h.change("wl", 7); rest(); h.at("WL f3", "another list changes: nothing you see does"); h.press(UP); h.at("WL w7", "there it is");
        final HomeActivity g = h;
        h.press(DOWN); h.waiting = () -> g.own.put("ao:a", list("a", 8, 9)); h.press(DOWN); h.at("WL a8", "newer titles that waited come in with the next list");
        h.press(UP); h.waiting = () -> { g.own.put("ao:a", list("a")); g.own.put("ao:b", list("b", 1, 2)); }; h.press(DOWN); h.at("WL f3", "the list you were going to went: the one before it");
        h.press(DOWN); h.at("WL b1", "and the new one is next");
        h.press(UP); h.waiting = () -> g.own.clear(); h.press(DOWN); h.at("SVC s1", "or none at all");
        final HomeActivity e = lists(); e.cw = list("c"); e.svc = list("s"); e.build(); rest(); e.press(DOWN); e.at("WL w1", "only lists");
        e.waiting = () -> e.own.clear(); e.press(DOWN); e.at("DOCK", "and what waited took them all away: the dock");

        h = lists(); h.press(DOWN, DOWN, DOWN); h.openMenu(); rest(); h.change("fy"); rest(); h.closeMenu(); rest(); h.sane(true); h.at("WL a1", "a menu was open over the list that went");
        h = lists(); h.press(DOWN, DOWN, DOWN, RIGHT); h.openMenu(); rest(); h.change("wl", 5); rest(); h.closeMenu(); rest(); h.sane(true); h.at("WL f1", "over one that stayed: on that list still, as the one shelf does it");
        h = lists(); h.press(DOWN); h.cw = list("c"); h.refreshCw(); rest(); h.sane(true); h.at("WL w1", "nothing left to continue: the first list");
        h = lists(); h.press(DOWN, DOWN, DOWN, DOWN, DOWN); h.svc = list("s"); h.refillKeepingFocus(h.svcRow, h::fillServices); rest(); h.sane(true); h.at("WL a1", "no services: the last list");
        h.build(); rest(); h.press(DOWN, DOWN); h.at("WL w1", "built again: from the start");

        // the switch off again on the same Home, and on (Codex, 23 Dec: Down stopped at every list that had been there)
        h = lists(); h.wl = list("w", 1, 2, 3, 4);
        for (int round = 0; round < 3; round++) {
            h.press(DOWN, DOWN, DOWN); h.ownShelves = false; h.build(); rest(); h.fillRows(); rest(); h.sane(true); trail = "off";
            h.press(DOWN); h.at("CW c1", "one shelf for the lists again"); h.press(DOWN); h.at("WL w1", "the one there is");
            is(h.stage.firstList() == null && h.stage.listBelow() == null, "no list has a shelf of its own");
            h.press(DOWN); h.at("SVC s1", "and one Down is the services"); h.press(UP, UP); h.at("CW c1", "Up too, without a stop in between");
            h.ownShelves = true; h.build(); rest(); h.press(DOWN, DOWN, DOWN); h.at("WL f1", "on: each its own again");
        }
    }

    // ------------------------------------------------------------------ your Nuvio collections (1.9.2)
    /** {@code own}: each list on its own shelf too. */
    static HomeActivity collected(boolean own, int files) {
        HomeActivity h = lists();
        h.ownShelves = own; h.wl = list("w", 1, 2, 3, 4); h.twoLists = !own;
        for (int i = 0; i < files; i++) h.col.put("co:" + i, list("k" + i + "-", 1, 2, 3, 4, 5));
        h.build(); rest(); trail = "collections"; h.sane(true);
        return h;
    }
    /** Another file, or none (0): every folder of it new. */
    void file(int files, String of) { col.clear(); for (int i = 0; i < files; i++) col.put("co:" + i, list(of + i + "-", 1, 2, 3)); fillWatchlist(); }

    static void collectionWalks() {
        HomeActivity h = collected(false, 2);
        h.press(DOWN); h.at("CW c1", "Continue watching first");
        h.press(DOWN); h.at("WL w1", "then your lists on their one shelf, past the switch"); is(WL_SWITCH.equals(h.wlRow.kids.get(0).tag), "which is still there");
        int f = h.fills;
        h.press(RIGHT, DOWN); h.at("WL k0-1", "then the first collection"); is(h.fills == f + 1, "the row filled again, once");
        h.press(RIGHT, RIGHT, DOWN); h.at("WL k1-1", "then the second"); h.press(RIGHT, DOWN); h.at("SVC s1", "and the services last");
        h.press(UP); h.at("WL k1-2", "Up: the last collection, where you were"); h.press(UP); h.at("WL k0-3", "the first one");
        h.press(UP); h.at("WL w2", "your lists, on your title"); h.press(LEFT, LEFT); h.at("WL " + WL_SWITCH, "with the switch at the start"); h.press(UP, UP); h.at("DOCK", "and the dock");
        h.press(DOWN, DOWN); h.at("WL w1", "from the dock everything starts over");
        h.press(DOWN, DOWN); h.back(); rest(); h.sane(true); h.at("DOCK", "Back from a collection"); h.press(DOWN, DOWN); h.at("WL w1", "your lists first again");

        h = collected(true, 2); h.press(DOWN, DOWN, DOWN, DOWN); h.at("WL a1", "each list on its own shelf"); h.press(DOWN); h.at("WL k0-1", "the collections after the last of them");
        h.press(DOWN, DOWN); h.at("SVC s1", "then the services"); h.press(UP, UP, UP); h.at("WL a1", "and back up");

        // nothing on your lists, or nothing but collections
        h = collected(false, 2); h.wl = list("w"); h.build(); rest(); h.sane(true); h.press(DOWN, DOWN); h.at("WL k0-1", "no lists: right to the first collection");
        h.cw = list("c"); h.svc = list("s"); h.build(); rest(); h.sane(true); h.press(DOWN); h.at("WL k0-1", "only collections"); h.press(DOWN, DOWN, DOWN); h.at("WL k1-1", "Down stops at the last");

        // the file changes while you're there
        for (boolean own : new boolean[] {false, true}) {
            h = collected(own, 2); int down = own ? 5 : 3; for (int i = 0; i < down; i++) h.press(DOWN); h.press(RIGHT); h.at("WL k0-2", "on a folder");
            h.file(2, "n"); rest(); h.sane(true); h.at("WL n0-2", "another file: the same shelf and place");
            h.press(DOWN); h.at("WL n1-1", "its next one"); h.file(1, "n"); rest(); h.sane(true); h.at("WL n0-2", "that collection went: the one before it, on the folder you left");
            h.file(0, ""); rest(); h.sane(true); h.at(own ? "WL a1" : "WL w1", "Remove: your own list above it"); h.press(DOWN); h.at("SVC s1", "then the services, as before");
            h.press(UP); h.file(2, "k"); rest(); h.sane(true); h.at(own ? "WL a1" : "WL w1", "a file comes: you stay on your list"); h.press(DOWN); h.at("WL k0-2", "it's one Down away, at the place you left until you're back on the dock");
            h.openMenu(); h.file(0, ""); rest(); h.closeMenu(); rest(); h.sane(true); h.at(own ? "WL a1" : "WL w1", "also with a menu open");
        }
        h = collected(false, 1); h.wl = list("w"); h.cw = list("c"); h.svc = list("s"); h.build(); rest(); h.press(DOWN); h.file(0, ""); rest(); h.sane(true); h.at("DOCK", "nothing left at all: the dock");
        h = collected(false, 2); h.press(DOWN, DOWN, DOWN); h.wl = list("w"); h.fillWatchlist(); rest(); h.sane(true); h.at("WL k0-1", "your lists empty: you stay on the collection");
        h = collected(false, 2); h.press(DOWN, DOWN); h.wl = list("w"); h.fillWatchlist(); rest(); h.sane(true); h.at("WL k0-1", "the shelf you're on empties: the next one");

        // the layouts they're not in
        h = collected(false, 2); h.twoLists = false; h.allShelves = true; h.build(); rest(); h.sane(true); h.press(DOWN, DOWN); h.at("WL w1", "all shelves at once"); h.press(DOWN); h.at("CO0 k0-1", "a row for each collection");
        is(h.stage.firstList() == null, "and none in the stage");
        h.allShelves = false; h.build(); rest(); h.press(DOWN, DOWN, DOWN); h.at("WL k0-1", "one at a time again: there they are");
        h.cinemaDock = false; h.build(); rest(); h.fillRows(); rest(); is(h.wlRow.kids.get(0).tag.equals("w1") && h.wlRow.kids.size() == 4, "Classic: your list, after a collection was in the row"); is(h.stage.firstList() == null, "none in Classic");
    }

    static HomeActivity stacked(int files) {
        HomeActivity h = collected(false, files);
        h.twoLists = false; h.allShelves = true; h.build(); rest(); trail = "all, " + files + " collections"; h.sane(true);
        return h;
    }
    /** Another file while all the shelves are at once, as showCollections does it. */
    void stackFile(int files, String of) { col.clear(); for (int i = 0; i < files; i++) col.put("co:" + i, list(of + i + "-", 1, 2, 3)); stackCollections(file()); }

    /** All the shelves at once, with your collections: more of them than fit (Kristof, 25 December). */
    static void stackCollectionWalks() {
        HomeActivity h = stacked(4);
        String[] way = {"CW c1", "WL w1", "CO0 k0-1", "CO1 k1-1", "CO2 k2-1", "CO3 k3-1", "SVC s1"};
        int fits = CARD == SIZES[2] ? 2 : 3;
        for (int i = 0; i < way.length; i++) {
            h.press(DOWN); h.at(way[i], "every shelf has its turn");
            is(h.visibleShelves().indexOf(focused.parent) == Math.min(i, fits - 1), "the rows move up only once you pass the last one on screen");
        }
        h.press(DOWN); h.at("SVC s1", "Down on the last row stays");
        for (int i = way.length - 2; i >= 0; i--) {
            h.press(UP); h.at(way[i], "and back up");
            is(h.visibleShelves().indexOf(focused.parent) == Math.max(0, i - way.length + fits), "the rows move down only once you pass the first one");
        }
        h.press(UP); h.at("DOCK", "Up from the very first: the dock");
        h.press(DOWN, DOWN, DOWN, DOWN, DOWN); h.back(); rest(); h.sane(true); h.at("DOCK", "Back from the middle"); h.press(DOWN); h.at("CW c1", "from the top again"); h.sane(true);
        h.press(DOWN, DOWN, DOWN, DOWN); h.homeButton(); rest(); h.sane(true); h.press(DOWN, DOWN); h.at("CW c1", "after the Home button too (it starts above the dock)");

        // the slide: the row that comes in, from where it comes
        h = stacked(4); for (int i = 0; i < fits; i++) h.press(DOWN);
        h.quick(DOWN); is(blockOf(h.full().get(fits)).ty == h.stackHigh && blockOf(h.full().get(fits)).alpha == 0f && blockOf(h.full().get(fits - 1)).ty == h.stackHigh && blockOf(h.full().get(fits - 1)).alpha == 1f, "from below, the others with it");
        rest(); h.sane(true); for (int i = 1; i < fits; i++) h.press(UP); h.quick(UP); is(blockOf(h.full().get(0)).ty == -h.stackHigh && blockOf(h.full().get(0)).alpha == 0f, "from above"); rest(); h.sane(true);
        h.reducedMotion = true; for (int i = 1; i < fits; i++) h.press(DOWN); h.quick(DOWN); is(blockOf(h.full().get(fits)).ty == 0f, "Reduced motion: no slide"); rest(); h.sane(true);

        // quick keys, before anything is laid out or has ended its slide
        h = stacked(20); for (int i = 0; i < 30; i++) h.quick(DOWN); rest(); h.sane(true); h.at("SVC s1", "Down held through twenty collections");
        int most = 0; for (LinearLayout r : h.coRows) most += r.kids.size(); is(most <= 3 * 5, "folders on screen only: " + most);
        for (int i = 0; i < 23; i++) h.quick(UP); rest(); h.sane(true); h.at("DOCK", "and Up again, twenty-three rows");
        h.quick(DOWN, DOWN, DOWN, DOWN, DOWN, UP, UP, UP, UP, DOWN); rest(); h.sane(true); h.at("WL w1", "back and forth");

        // a row that went out of sight is where you left it
        h = stacked(4); h.press(DOWN, DOWN, DOWN, RIGHT, RIGHT, RIGHT); h.at("CO0 k0-4", "along a collection"); pause(400);
        int x = ((HorizontalScrollView) focused.parent.parent).scrollX; is(x > 0, "scrolled");
        h.press(DOWN, DOWN, DOWN, UP, UP, UP); h.onRow("CO0", "away and back"); is(((HorizontalScrollView) h.coRows.get(0).parent).scrollX >= x, "still along it");
        h.back(); rest(); h.press(DOWN); is(((HorizontalScrollView) h.coRows.get(0).parent).scrollX == 0, "from the dock at its start");

        // rows that come and go while you're there
        h = stacked(4); h.press(DOWN, DOWN, DOWN, DOWN, RIGHT); String on = h.where(); h.onRow("CO1", "on the second");
        h.cw = list("c"); h.refreshCw(); h.at(on, "nothing left to continue: you stay"); h.cw = list("c", 1); h.refreshCw(); h.at(on, "and it comes back");
        h.wl = list("w"); h.fillWatchlist(); rest(); h.sane(true); h.at(on, "your lists empty"); h.svc = list("s"); h.refillKeepingFocus(h.svcRow, h::fillServices); rest(); h.sane(true); h.at(on, "no services");
        h.fillRows(); rest(); h.sane(true); h.at(on, "all of them filled again");
        h.cw = list("c"); h.fillRows(); rest(); h.sane(true); h.at(on, "only collections"); h.press(UP, UP); h.at("DOCK", "and up to the dock"); h.press(DOWN); h.onRow("CO0", "right to the first");
        h = stacked(4); h.cw = list("c"); h.fillRows(); rest(); h.press(DOWN); h.at("WL w1", "at the very top"); h.cw = list("c", 1, 2); h.refreshCw(); h.at("WL w1", "Continue watching comes in above you");
        is(h.cwBlock.vis == View.VISIBLE, "and it's on screen, not waiting out of sight above"); h.sane(true);

        // the row you're on goes, with others above and below
        h = stacked(4); h.press(DOWN, DOWN); h.wl = list("w"); h.fillWatchlist(); rest(); h.sane(true); h.at("CW c1", "your lists empty under you: the top row");
        h = stacked(1); for (int i = 0; i < 4; i++) h.press(DOWN); h.at("SVC s1", "on the services"); h.svc = list("s"); h.refillKeepingFocus(h.svcRow, h::fillServices); rest(); h.sane(true); is(h.visibleShelves().contains(focused.parent), "they go: a row on screen, " + h.where());

        // the file
        h = stacked(3); h.press(DOWN, DOWN, DOWN, DOWN, RIGHT); h.at("CO1 k1-2", "on a folder");
        h.stackFile(3, "n"); rest(); h.sane(true); h.at("CO1 n1-2", "another file: the same row and place");
        h.stackFile(1, "n"); rest(); h.sane(true); h.at("CO0 n0-2", "fewer: the last one there is");
        h.stackFile(0, ""); rest(); h.sane(true); h.at("CW c1", "none: the top row"); is(h.shelfCue.vis == View.GONE && h.cwHead.vis == View.GONE, "three shelves, as before");
        h.press(DOWN); h.stackFile(5, "k"); rest(); h.sane(true); h.at("WL w1", "a file comes: you stay"); h.press(DOWN); h.at("CO0 k0-1", "and it's one Down away");
        h.openMenu(); h.stackFile(0, ""); rest(); h.closeMenu(); rest(); h.sane(true); h.at("CW c1", "with a menu open over it");
        h.back(); rest(); h.stackFile(2, "k"); rest(); h.sane(true); h.at("DOCK", "on the dock nothing moves");
        h = stacked(1); h.cw = list("c"); h.wl = list("w"); h.svc = list("s"); h.build(); rest(); h.sane(true); h.press(DOWN); h.at("CO0 k0-1", "nothing but a collection"); h.press(DOWN); h.at("CO0 k0-1", "Down stays");
        h.stackFile(0, ""); rest(); h.sane(true); h.at("DOCK", "it goes: the dock"); h.press(DOWN); h.at("DOCK", "nothing to open");

        h = stacked(4); for (int i = 0; i < 5; i++) h.press(DOWN); h.topBarBtns.get(1).requestFocus(); View first = h.visibleShelves().get(0).kids.get(0); h.press(DOWN); is(focused == first, "Down from the bar: the first row on screen, " + h.where());
        h.allShelves = false; h.build(); rest(); h.sane(true); h.press(DOWN, DOWN, DOWN); h.at("WL k0-1", "one shelf at a time again"); is(h.coRows.isEmpty(), "and no rows of their own");
        h.allShelves = true; h.build(); rest(); h.sane(true); h.press(DOWN, DOWN, DOWN); h.at("CO0 k0-1", "and all of them");
        h.cinemaDock = false; h.allShelves = false; h.build(); rest(); is(h.coRows.isEmpty(), "none in Classic");
    }

    /** Any keys, refreshes, files and menus, with all the shelves at once and up to seven collections. */
    static void randomStack(long seed) {
        Random r = new Random(seed);
        CARD = SIZES[(int) (seed % SIZES.length)];
        HomeActivity h = stacked((int) (seed % 8));
        trail = "stack, seed " + seed + ":";
        for (int n = 0; n < 120; n++) {
            int what = r.nextInt(100);
            List<LinearLayout> full = h.full();
            int at = h.shelvesOpen && focused != null ? full.indexOf(focused.parent) : -1;
            String tag = at >= 0 ? (String) focused.tag : null;
            boolean dock = focused != null && focused.parent == h.dockRow;
            if (what < 72) {
                int code = what < 30 ? DOWN : what < 52 ? UP : what < 65 ? RIGHT : LEFT;
                trail += " " + code;
                h.key(code);
                if (sheet) { /* the menu has the keys */ }
                else if (at >= 0 && (code == UP || code == DOWN)) {
                    int to = Math.min(full.size() - 1, code == DOWN ? at + 1 : at - 1);
                    if (to < 0) is(!h.shelvesOpen, "Up from the very first row: the dock");
                    else is(h.shelvesOpen && focused.parent == full.get(to), "to row " + to + " of " + full.size() + ", not " + h.where());
                } else if (at >= 0) is(focused.parent == full.get(at), "Left and Right stay on the row");
                else if (dock && code == DOWN) is(h.shelvesOpen == !full.isEmpty() && (full.isEmpty() || focused.parent == full.get(0)), "Down from the dock: the first row");
            } else if (what < 75 && !sheet) { trail += " back"; h.back(); is(!h.shelvesOpen, "Back leaves the shelves");
            } else if (what < 92) {
                int which = r.nextInt(5);
                trail += " fill" + which;
                LinearLayout mine = at < 0 ? null : full.get(at);
                int file = mine == null ? -1 : h.coRows.indexOf(mine);
                if (which == 0 || which == 3) h.cw = some(r, "c", 8);
                if (which == 1 || which == 3) h.wl = some(r, "w", 8);
                if (which == 2 || which == 3) h.svc = some(r, "s", 6);
                if (which == 0) { HeldFocus held = h.holdFocus(h.cwRow); h.fillContinue(); h.releaseFocus(held); }
                if (which == 1) h.fillWatchlist();
                if (which == 2) h.refillKeepingFocus(h.svcRow, h::fillServices);
                if (which == 3) h.fillRows();
                if (which == 4) h.stackFile(r.nextInt(8), r.nextBoolean() ? "k" : "n");
                is(h.shelvesOpen ? !h.full().isEmpty() : true, "every row empty: the dock");
                if (mine != null && !sheet) {
                    rest();
                    if (which == 4 && file >= 0 && !h.coRows.isEmpty()) is(focused.parent == h.coRows.get(Math.min(file, h.coRows.size() - 1)), "another file: the same place, " + h.where());
                    else if (h.full().contains(mine)) {
                        is(focused.parent == mine, "a refresh leaves you on your row: " + tag + " became " + h.where());
                        if (mine.findViewWithTag(tag) != null) is(tag.equals(focused.tag), "and on your card: " + tag + " became " + h.where());
                    }
                }
            } else if (what < 93 && !sheet) { trail += " home"; h.homeButton(); is(!h.shelvesOpen, "the Home button leaves the shelves");
            } else if (what < 94) { trail += " build"; sheet = false; h.build();
            } else if (sheet) { trail += " close"; h.closeMenu(); rest();
            } else { trail += " menu"; h.openMenu(); }
            h.sane(false);
            int wait = r.nextInt(4);
            if (wait == 0) frame(); else if (wait == 1) animations(); else if (wait == 2) { rest(); h.sane(true); }
        }
        if (sheet) h.closeMenu();
        rest(); h.sane(true);
        CARD = 200;
    }

    /** Every shelf there is, top to bottom, the lists by name. */
    List<String> stops() {
        List<String> l = new ArrayList<>();
        if (!cw.isEmpty()) l.add("CW");
        for (String s : rows()) l.add("WL " + s);
        if (!svc.isEmpty()) l.add("SVC");
        return l;
    }
    String stop() { return !shelvesOpen ? "DOCK" : stage.open() == 0 ? "CW" : stage.open() == 1 ? "WL " + rowShelf() : "SVC"; }
    List<String> titles(String stop) { return stop.equals("CW") ? cw : stop.equals("SVC") ? svc : held(stop.substring(3)); }

    /** {@code files}: with collections too (1.9.2), the lists on one shelf or each on its own. */
    static void randomLists(long seed, boolean files) {
        Random r = new Random(seed);
        CARD = SIZES[(int) (seed % SIZES.length)];
        HomeActivity h = files ? collected(seed % 2 == 0, (int) (seed % 4)) : lists();
        h.twoLists = false; h.fillWatchlist(); rest();
        trail = (files ? "collections" : "lists") + ", seed " + seed + ":";
        final String[] all = h.ownShelves ? new String[] {"wl", "fy", "ao:a", "ao:b", "ao:c"} : new String[] {"wl"};
        Map<String, String> left = new HashMap<>(); // the card you left on each shelf since the dock
        boolean many = h.many(), open = false;
        for (int n = 0; n < 120; n++) {
            int what = r.nextInt(100);
            String was = h.stop(), tag = focused != null && h.shelvesOpen && focused.parent == h.shelfRow(h.stage.open()) ? (String) focused.tag : null;
            boolean dock = focused != null && focused.parent == h.dockRow, onBar = h.topBarBtns.contains(focused);
            List<String> stops = h.stops();
            if (many != h.many()) { many = !many; open = true; } // collections joined the lists' one shelf, or went: its card is either one
            if (!h.shelvesOpen) open = false;
            refuse = 0; // only a key's own move can be refused; a card that was just added always takes it
            if (what < 70) {
                int code = what < 30 ? DOWN : what < 50 ? UP : what < 64 ? RIGHT : LEFT;
                if (r.nextInt(12) == 0) refuse = 1;
                boolean waits = h.waiting != null, sure = !sheet && !onBar && (h.shelvesOpen || dock && code == DOWN);
                trail += " " + code;
                h.key(code);
                if (tag != null && !h.stop().equals(was)) left.put(was, tag);
                if (code != UP && code != DOWN) is(h.stop().equals(was), "Left and Right stay on the shelf");
                else if (sure && !waits) {
                    int at = stops.indexOf(was), to = at + (code == DOWN ? 1 : -1);
                    String want = to < 0 ? "DOCK" : stops.isEmpty() ? "DOCK" : stops.get(Math.min(to, stops.size() - 1));
                    is(h.stop().equals(want), "from " + was + " to " + want + " of " + stops + ", not " + h.stop());
                    if (h.shelvesOpen && !want.equals(was) && !(open && want.equals("WL mix"))) {
                        String card = left.get(want);
                        List<String> titles = h.titles(want);
                        rest();
                        if (card == null) is(titles.get(0).equals(focused.tag), "a shelf you haven't been on: its first card, not " + h.where());
                        else if (titles.contains(card)) is(card.equals(focused.tag), "back on " + card + ", not " + h.where());
                    }
                }
                if (!h.shelvesOpen) left.clear();
            } else if (what < 75 && !sheet) { trail += " back"; h.back(); left.clear();
            } else if (what < 90) {
                int which = r.nextInt(files ? 6 : 5);
                String side = all[r.nextInt(all.length)];
                trail += " fill" + which + (which < 2 ? side : "");
                List<String> before = h.rows();
                if (which < 2 || which == 5) {
                    List<String> l = some(r, side.substring(side.length() - 1), 8);
                    final int n2 = r.nextInt(4), of = r.nextInt(2);
                    final Runnable change = which == 5 ? () -> { h.col.clear(); for (int i = 0; i < n2; i++) h.col.put("co:" + i, list("kn".charAt(of) + "" + i + "-", 1, 2, 3)); }
                            : h.ownShelves ? () -> h.own.put(side, l) : () -> h.wl = l;
                    if (h.stage.open() == 1 && r.nextInt(3) == 0) { h.waiting = change; trail += "later"; }
                    else {
                        change.run(); h.fillWatchlist();
                        if (h.stage.open() == 1 || was.startsWith("WL")) {
                            String mine = was.substring(3), want = null;
                            List<String> now = h.rows();
                            for (int i = before.indexOf(mine); i < before.size() && want == null; i++) if (now.contains(before.get(i))) want = before.get(i);
                            for (int i = before.indexOf(mine); i >= 0 && want == null; i--) if (now.contains(before.get(i))) want = before.get(i);
                            if (want == null && !now.isEmpty()) want = now.get(0);
                            String to = want != null ? "WL " + want : !h.svc.isEmpty() ? "SVC" : !h.cw.isEmpty() ? "CW" : "DOCK";
                            is(h.stop().equals(to), "after a refresh on " + was + ": " + to + ", not " + h.stop());
                            if (tag != null && !sheet && to.equals(was) && h.titles(was).contains(tag)) { rest(); is(tag.equals(focused.tag), "your title keeps the highlight: " + tag + ", not " + h.where()); }
                        } else is(h.stop().equals(was), "a list that changes elsewhere moves nothing");
                    }
                } else if (which == 2) { h.cw = some(r, "c", 5); HeldFocus held = h.holdFocus(h.cwRow); h.fillContinue(); h.releaseFocus(held); if (!was.equals("CW") || !h.cw.isEmpty()) is(h.stop().equals(was), "Continue watching"); }
                else if (which == 3) { h.svc = some(r, "s", 5); h.refillKeepingFocus(h.svcRow, h::fillServices); if (!was.equals("SVC") || !h.svc.isEmpty()) is(h.stop().equals(was), "services"); }
                else h.fillRows();
                if (!h.shelvesOpen) left.clear();
            } else if (what < 92 && !sheet) { trail += " home"; h.homeButton(); left.clear();
            } else if (what < 93) { trail += " build"; sheet = false; h.build(); left.clear();
            } else if (sheet) { trail += " close"; h.closeMenu(); rest();
            } else { trail += " menu"; h.openMenu(); }
            h.sane(false);
            int wait = r.nextInt(4);
            if (wait == 0) frame(); else if (wait == 1) animations(); else if (wait == 2) { rest(); h.sane(true); }
        }
        refuse = 0;
        if (sheet) h.closeMenu();
        rest(); h.sane(true);
        CARD = 200;
    }

    /** On the Watchlist shelf's row, Right until its last title (the add-on list's titles are w1..wN). */
    void toTitle(String tag) {
        for (int i = 0; i < 20 && !(focused.parent == wlRow && tag.equals(focused.tag)); i++) press(focused.parent == wlRow && wl.indexOf(String.valueOf(focused.tag)) > wl.indexOf(tag) ? LEFT : RIGHT);
        at("WL " + tag, "on the list's last title");
    }

    /** 1.9.1: See all at the end of an add-on list's row. */
    static void seeAllWalks() {
        for (int size = 0; size < SIZES.length; size++) for (boolean all : new boolean[] {false, true}) {
            CARD = SIZES[size];
            String m = SIZE_NAMES[size] + (all ? ", all shelves: " : ", one shelf: ");
            HomeActivity h = home(all);
            h.seeAll = true; h.fillWatchlist(); rest(); h.sane(true);
            is(SEE_ALL.equals(h.wlRow.getChildAt(h.wlRow.getChildCount() - 1).tag), m + "the row ends in See all");
            h.press(DOWN, DOWN); h.onRow("WL", m + "the Watchlist shelf");
            h.toTitle("w8");
            h.press(RIGHT); h.at("WL " + SEE_ALL, m + "Right from the last title: See all");
            HorizontalScrollView hs = (HorizontalScrollView) h.wlRow.parent;
            pause(400); is(hs.shows(focused), m + "on screen whole");
            h.press(RIGHT); h.at("WL " + SEE_ALL, m + "Right on See all stays");
            h.press(RIGHT, RIGHT); h.at("WL " + SEE_ALL, m + "however often");
            int x = hs.scrollX;
            h.wl = list("w", 3, 1, 2, 9, 4, 5, 6, 7, 8); h.fillWatchlist(); rest(); h.sane(true); pause(400);
            h.at("WL " + SEE_ALL, m + "a refresh keeps the highlight on See all");
            h.cw = list("c", 9, 3); h.refreshCw(); h.at("WL " + SEE_ALL, m + "another shelf refreshes: you stay");
            h.fillRows(); rest(); h.sane(true); h.at("WL " + SEE_ALL, m + "every shelf refreshes: you stay");
            is(hs.shows(focused), m + "and it's on screen");
            h.press(LEFT); h.at("WL w8", m + "Left: the last title");
            h.press(RIGHT); h.at("WL " + SEE_ALL, m + "Right: See all again");
            x = hs.scrollX;
            // OK: the grid opens over Home (an activity of its own); Home is stopped, its shelves may refresh meanwhile
            h.started = false; h.disarmTrend();
            h.cw = list("c", 1, 2, 3); h.refreshCw(); h.fillWatchlist(); rest(); h.fillRows(); rest();
            h.started = true; h.backAt = clock; h.spotArm(true); rest(); h.sane(true); // Back: Home again (onStart)
            h.at("WL " + SEE_ALL, m + "back from the grid: the highlight on See all");
            is(hs.scrollX == x, m + "the row where it was: " + hs.scrollX + ", not " + x);
            h.still((int) TREND * 2, m + "no film changes on See all");
            // the list stops offering it (its first page shrank): the nearest title; then it comes back: you stay
            h.seeAll = false; h.fillWatchlist(); rest(); h.sane(true); h.at("WL w8", m + "See all gone: the title before it");
            h.seeAll = true; h.fillWatchlist(); rest(); h.sane(true); h.at("WL w8", m + "it comes back: you stay");
            h.press(RIGHT); h.openMenu(); h.closeMenu(); rest(); h.sane(true); h.at("WL " + SEE_ALL, m + "a menu over it: back on it");
            h.press(UP); h.press(DOWN);
            if (!all) h.at("WL " + SEE_ALL, m + "Up and Down: back on See all, the card you left, as on any shelf");
            else h.onRow("WL", m + "Up and Down: the same row");
            h.back(); rest(); h.sane(true); h.at("DOCK", m + "Back: the dock");
            sheet = false;
        }
        for (int size = 0; size < 2; size++) { // Classic (no Large): every shelf on screen, under the top row; the same keys in a row
            CARD = SIZES[size];
            String m = SIZE_NAMES[size] + ", Classic: ";
            HomeActivity h = home();
            h.cinemaDock = false; h.seeAll = true; h.fillWatchlist(); rest();
            h.shelvesBox.vis = View.VISIBLE; h.cwBlock.vis = h.wlBlock.vis = h.svcBlock.vis = View.VISIBLE; h.dockArea.vis = View.GONE;
            h.wlRow.getChildAt(h.wlRow.getChildCount() - 2).requestFocus(); rest(); h.at("WL w8", m + "the list's last title");
            h.quick(RIGHT); rest(); h.at("WL " + SEE_ALL, m + "Right from the last title: See all");
            h.quick(RIGHT); rest(); h.at("WL " + SEE_ALL, m + "Right on See all stays");
            HorizontalScrollView hs = (HorizontalScrollView) h.wlRow.parent;
            int x = hs.scrollX;
            h.wl = list("w", 2, 1, 3, 4, 5, 6, 7, 8); h.fillWatchlist(); rest(); h.at("WL " + SEE_ALL, m + "a refresh keeps the highlight on See all");
            h.started = false; h.fillWatchlist(); rest(); h.started = true; rest();
            h.at("WL " + SEE_ALL, m + "back from the grid: on See all"); is(hs.scrollX == x, m + "the row where it was");
            h.quick(LEFT); rest(); h.at("WL w8", m + "Left: the last title");
        }
        CARD = 200;
    }

    /** 1.9.1, Gemini's review: whichever menu comes up over the pill at the top left, once it's gone the pill lets go. */
    static void pillWalks() {
        for (boolean dock : new boolean[] {true, false}) {
            String m = dock ? "the pill, dock: " : "the pill, Classic: ";
            HomeActivity h = home();
            h.cinemaDock = dock;
            h.songCap = ((ViewGroup) search.parent).add(new View()); h.songCap.name = "PILL";
            h.songCap.requestFocus(); rest(); is(focused == h.songCap, m + "on it");
            h.openMenu(); rest(); is(h.songCap.focusable, m + "a menu over it: it can take the highlight back");
            h.closeMenu(); rest(); is(focused == h.songCap && h.songCap.focusable, m + "Back: on it again");
            h.openMenu(); rest(); // the update notice, say; then Home is pressed: it goes without giving the highlight back
            sheet = false; h.menuChanged(); h.focusDefault(); rest();
            is(focused != h.songCap && !h.songCap.focusable, m + "Home pressed with a menu over it: it lets go, " + h.where());
            h.songCap = null; sheet = false;
        }
    }

    /** Opens What's new over {@code from}, lets {@code behind} happen, ends it, and says where the highlight must be. */
    void tour(boolean taken, Runnable behind, String want, String what) {
        HorizontalScrollView hs = focused.parent.parent instanceof HorizontalScrollView ? (HorizontalScrollView) focused.parent.parent : null;
        int x = hs == null ? 0 : hs.scrollX;
        boolean open = shelvesOpen;
        whatsNewChecked = false; WhatsNew.marked = 0;
        openWhatsNew(); rest();
        is(focused == menu && sheet, what + ": the card has the highlight");
        is(!whatsNewChecked && WhatsNew.marked == 0, what + ": only shown, it may come back");
        if (!taken) { whatsNew.told.answered(); is(whatsNewChecked && WhatsNew.marked == 1, what + ": answered, no more offers"); }
        still((int) TREND * 2, what + ": no film changes behind it");
        behind.run(); rest();
        is(focused == menu, what + ": what happens behind it leaves the highlight on the card");
        int in = inputs, off = offers;
        whatsNew.end(taken);
        backAt = clock;
        is(focused != search || want.equals("BAR"), what + ": never on Search on the way");
        rest(); sane(true); pause(300);
        at(want, what);
        is(whatsNewChecked != taken && WhatsNew.marked == (taken ? 0 : 1), what + ": " + (taken ? "nobody answered, it may come back" : "answered, it stays away"));
        is(shelvesOpen == open, what + ": the shelves as they were");
        if (hs != null) is(hs.scrollX == x, what + ": the row where it was: " + hs.scrollX + ", not " + x);
        is(inputs == in + 1 && offers == off + 1, what + ": Ambient counts from now, and the update notice gets its turn");
    }

    /** 1.9.1: What's new gives the highlight back where it was, however it ends. */
    static void tourWalks() {
        for (int size = 0; size < SIZES.length; size++) for (boolean all : new boolean[] {false, true}) for (boolean taken : new boolean[] {false, true}) {
            CARD = SIZES[size];
            String m = "What's new, " + SIZE_NAMES[size] + (all ? ", all shelves" : ", one shelf") + (taken ? ", taken over: " : ": ");
            HomeActivity h = home(all);
            Runnable nothing = () -> {};
            h.tour(taken, nothing, "DOCK", m + "from the dock");
            View tile = h.dockRow.getChildAt(1); tile.requestFocus(); rest();
            h.tour(taken, nothing, "DOCK", m + "from your second app"); is(focused == tile, m + "that very tile");
            h.tour(taken, h::refillDockQuietly, "DOCK", m + "the dock filled again"); is("dock:app.two".equals(focused.tag), m + "the same app");
            h.press(UP); h.at("INFO", m + "More info"); h.tour(taken, nothing, "INFO", m + "from More info");
            h.press(UP); h.at("BAR", m + "the top bar"); h.tour(taken, nothing, "BAR", m + "from the top bar");
            h.dockRow.getChildAt(0).requestFocus(); rest();
            // a lower row, some way along it
            h.press(DOWN, DOWN); h.onRow("WL", m + "the Watchlist shelf"); h.toTitle("w5"); pause(400);
            is(((HorizontalScrollView) h.wlRow.parent).scrollX > 0, m + "a scrolled row");
            h.tour(taken, nothing, "WL w5", m + "from a card in a lower, scrolled row");
            h.tour(taken, () -> h.fillRows(), "WL w5", m + "every shelf filled again");
            h.tour(taken, () -> { h.wl = list("w", 2, 1, 3, 4, 5, 6, 7, 8); h.fillWatchlist(); }, "WL w5", m + "its row in another order");
            h.tour(taken, () -> { h.wl = list("w", 2, 1, 3, 4, 6, 7, 8, 9); h.fillWatchlist(); }, "WL w6", m + "its title gone: the one in its place");
            sheet = false;
        }
        for (boolean taken : new boolean[] {false, true}) { // the pill can take the highlight only once it's asked
            HomeActivity h = home();
            h.songCap = ((ViewGroup) search.parent).add(new View()); pillLetGo(h.songCap); h.takePill(); rest();
            is(focused == h.songCap, "What's new: on the pill");
            h.openWhatsNew(); pillLetGo(h.songCap); rest(); h.whatsNew.end(taken); rest();
            is(focused == h.songCap, "What's new from the pill: back on it, " + h.where());
            h.songCap = null; sheet = false;
        }
        CARD = 200;
    }

    /** The dock's tiles made again while a card has the highlight. */
    void refillDockQuietly() { dockRow.removeAllViews(); dockTiles(); }

    static final int[] SIZES = {174, 200, 234}; // a card at Compact (87%), Normal and Large (117%)
    static final String[] SIZE_NAMES = {"Compact", "Normal", "Large"};

    /** Waits until {@code at} on the pretend clock. */
    static void until(long at) { if (at > clock) pause((int) (at - clock)); }
    /** No film change for {@code ms}, then the next one within a frame or two of a whole countdown from {@code from}. */
    void still(int ms, String what) { int f = flips; pause(ms); is(flips == f, what + ": the films stay still (" + (flips - f) + " changes)"); }
    void turnsAfter(long from, String what) {
        int f = flips;
        until(from + TREND - 32); is(flips == f, what + ": not before a whole countdown");
        pause(64); is(flips == f + 1, what + ": then the next film (" + (flips - f) + ")");
    }

    /** 1.9.0, part 4: the Spotlight on the dock, in both shelf modes, at every size; and Classic. */
    static void spotWalks() {
        for (int size = 0; size < SIZES.length; size++) for (boolean all : new boolean[] {false, true}) {
            CARD = SIZES[size];
            String m = SIZE_NAMES[size] + (all ? ", all shelves: " : ", one shelf: ");
            HomeActivity h = home(all);
            h.at("DOCK", m + "Home starts on your first app");
            h.turnsAfter(h.movedAt, m + "resting on one of your apps");
            int f = h.flips; pause((int) TREND * 3); is(h.flips >= f + 2, m + "and on, every countdown: " + (h.flips - f));
            h.press(RIGHT); is("dock:app.two".equals(focused.tag), m + "the next app"); h.turnsAfter(h.movedAt, m + "moved: a fresh countdown");
            h.press(RIGHT); is("dock:live".equals(focused.tag), m + "Live TV"); h.still((int) TREND * 3, m + "on Live TV");
            h.press(RIGHT); is("dock:all".equals(focused.tag), m + "All apps"); h.turnsAfter(h.movedAt, m + "All apps too (1.9.1): a fresh countdown");
            h.press(LEFT); h.still((int) TREND * 2, m + "Live TV again");
            h.press(LEFT); h.turnsAfter(h.movedAt, m + "back on an app");
            h.press(UP); h.at("INFO", m + "More info"); h.turnsAfter(h.movedAt, m + "More info, as before");
            h.topBarBtns.get(1).requestFocus(); h.turnsAfter(h.movedAt, m + "on the top bar (asked on Reddit, 20 Dec)");
            h.topBarBtns.get(0).requestFocus(); h.turnsAfter(h.movedAt, m + "along the bar: a fresh countdown");
            h.dockRow.getChildAt(1).requestFocus(); rest(); h.turnsAfter(h.movedAt, m + "from the bar to an app");
            h.press(DOWN); is(h.shelvesOpen, m + "Down opens the shelves"); h.still((int) TREND * 3, m + "shelves open");
            h.press(RIGHT, DOWN); h.still((int) TREND * 2, m + "further into them");
            h.back(); rest(); h.sane(true); h.at("DOCK", m + "Back"); h.turnsAfter(h.movedAt, m + "shelves closed, back on an app");
            h.press(DOWN); h.cw = list("c", 3, 1); h.refreshCw(); h.still((int) TREND * 2, m + "a refresh under the open shelves");
            h.topBarBtns.get(1).requestFocus(); h.still((int) TREND * 2, m + "the top bar with the shelves open");
            h.homeButton(); rest(); h.sane(true); h.at("INFO", m + "the Home button"); h.turnsAfter(h.movedAt, m + "after the Home button");
            h.dockRow.getChildAt(0).requestFocus(); rest();
            h.cw = list("c", 1, 2, 3, 4, 5); h.refreshCw(); h.fillRows(); rest(); h.turnsAfter(h.movedAt, m + "refreshes on the dock don't stop it");
            h.openMenu(); h.still((int) TREND * 3, m + "a menu over an app"); h.closeMenu(); rest(); h.at("DOCK", m + "menu closed: on its app");
            h.turnsAfter(h.movedAt, m + "menu closed: a fresh countdown");
            h.okHeld = true; h.still((int) TREND * 3, m + "OK held down"); h.okHeld = false;
            f = h.flips; pause((int) OK_HOLD_MS + 48); is(h.flips == f + 1, m + "OK let go: the held change comes now, once (" + (h.flips - f) + ")");
            h.movingPkg = "app.one"; h.dockRow.getChildAt(0).requestFocus(); h.refillDock(); h.still((int) TREND * 3, m + "an app being moved");
            h.movingPkg = null; h.refillDock(); h.turnsAfter(h.movedAt, m + "moving done");
            h.started = false; h.disarmTrend(); h.still((int) TREND * 3, m + "Home stopped (an app opened)"); // onStop
            h.started = true; h.backAt = clock; h.spotArm(true); h.turnsAfter(h.backAt, m + "back from the app"); // onStart
            h.settingsOver = true; h.resumed = false; h.windowFocus = false; h.still((int) TREND * 3, m + "Settings over Home");
            h.settingsOver = false; h.resumed = true; h.backAt = clock; h.spotArm(true); pause(48); h.windowFocus = true; h.spotArm(true); // onResume, the window's focus
            h.turnsAfter(clock, m + "Settings closed");
            h.windowFocus = false; h.still((int) TREND * 3, m + "a panel of the TV's own over Home"); h.windowFocus = true; h.backAt = clock; h.spotArm(true);
            h.turnsAfter(h.backAt, m + "the panel gone");
            h.ambient = true; h.still((int) TREND * 3, m + "Ambient"); h.ambient = false; h.backAt = clock; h.spotArm(true); h.turnsAfter(h.backAt, m + "woken from Ambient");
            sheet = false;
        }
        for (int size = 0; size < 2; size++) { // Classic has no Large; its four rows aren't in this stand-in: the rule only
            CARD = SIZES[size];
            String m = SIZE_NAMES[size] + ", Classic: ";
            HomeActivity h = home();
            h.cinemaDock = false;
            h.spotBtn.requestFocus(); h.turnsAfter(h.movedAt, m + "More info turns as before");
            for (int i = 0; i < TILES.length; i++) { h.dockRow.getChildAt(i).requestFocus(); h.still((int) TREND * 2, m + "only More info: " + TILES[i]); }
            h.topBarBtns.get(0).requestFocus(); h.still((int) TREND * 2, m + "the top bar");
            h.spotBtn.requestFocus(); h.turnsAfter(h.movedAt, m + "More info again");
        }
        CARD = 200;
    }

    public static void main(String[] args) {
        for (int size : SIZES) { CARD = size; walks(); sheet = false; refuse = 0; }
        CARD = 200;
        int runs = Integer.parseInt(args[0]);
        for (int i = 0; i < runs; i++) { random(i); sheet = false; refuse = 0; }
        int one = checks;
        for (int size : SIZES) { CARD = size; stackWalks(); scrollWalks(); sheet = false; refuse = 0; }
        CARD = 200;
        for (int i = 0; i < runs; i++) { random(100000 + i, true); sheet = false; refuse = 0; }
        int both = checks;
        spotWalks();
        int spot = checks;
        seeAllWalks();
        int see = checks;
        pillWalks();
        int pill = checks;
        tourWalks();
        int tour = checks;
        for (int size : SIZES) { CARD = size; listWalks(); sheet = false; refuse = 0; }
        CARD = 200;
        for (int i = 0; i < runs; i++) { randomLists(i, false); sheet = false; refuse = 0; }
        System.out.println("PASS: one shelf at a time, " + one + " checks; all shelves at once, " + (both - one)
                + " (walks at Compact, Normal and Large, and " + runs + " random runs of 120 steps each)");
        System.out.println("PASS: the Spotlight on the dock, " + (spot - both) + " checks (both shelf modes at every size, Classic at Compact and Normal)");
        System.out.println("PASS: See all, " + (see - spot) + " checks (both shelf modes at every size, Classic at Compact and Normal)");
        System.out.println("PASS: the pill at the top left lets go, " + (pill - see) + " checks (dock and Classic)");
        System.out.println("PASS: What's new gives the highlight back, " + (tour - pill) + " checks (both shelf modes at every size)");
        System.out.println("PASS: each list on its own shelf, " + (checks - tour) + " checks (walks at every size, and " + runs + " random runs)");
        int own = checks;
        for (int size : SIZES) { CARD = size; collectionWalks(); sheet = false; refuse = 0; }
        CARD = 200;
        for (int i = 0; i < runs; i++) { randomLists(i, true); sheet = false; refuse = 0; }
        System.out.println("PASS: your collections as shelves, " + (checks - own) + " checks (walks at every size, and " + runs + " random runs)");
        int rows = checks;
        for (int size : SIZES) { CARD = size; stackCollectionWalks(); sheet = false; refuse = 0; }
        CARD = 200;
        for (int i = 0; i < runs; i++) { randomStack(i); sheet = false; refuse = 0; }
        System.out.println("PASS: your collections as rows, all shelves at once, " + (checks - rows) + " checks (walks at every size, and " + runs + " random runs)");
    }
}
'''

# build()'s own words on what the shelves forget (1.9.2)
closing = part("        shelvesOpen = false;\n        stage.close();\n", "        // the old Home's icons go with it")
sides = home[home.index("    private static final String SIDE_CO = "):]
code = stub.replace("//SIDES", sides[:sides.index("\n")]).replace("//METHODS", methods).replace("//KEYS", keys).replace("//BACK", back).replace("//CLOSE\n", closing)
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
    shutil.copy(src / "TopPill.java", folder)
    subprocess.run([javac, "-nowarn", "-encoding", "UTF-8", "-d", ".", "HomeActivity.java", "ShelfStage.java", "TopPill.java"], cwd=folder, check=True)
    subprocess.run([java, "-cp", ".", "com.vesper.home.HomeActivity", "3000"], cwd=folder, check=True)
