package com.vesper.home;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.widget.Toast;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * All apps, v4.0 Liquid Glass: floats over your live blurred cinema backdrop with translucent
 * glass cards, concentric outer white focus rings, and an inline Cinema Dock reorder strip.
 */
public class AllAppsActivity extends Activity {
    private LinearLayout list, dockOrderRow;

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (U.isNetflixButton(e)) return true;
        return super.dispatchKeyEvent(e);
    }

    /** A press you can see (1.9.1, as on Home): while OK is down a tile dips a little, and comes back up on release. */
    private void pressDip(View v, int code, KeyEvent ev) {
        if (code != KeyEvent.KEYCODE_DPAD_CENTER && code != KeyEvent.KEYCODE_ENTER && code != KeyEvent.KEYCODE_NUMPAD_ENTER) return;
        if (ev.getRepeatCount() > 0 || prefs.getBoolean(U.P_REDUCED_MOTION, false)) return;
        boolean down = ev.getAction() == KeyEvent.ACTION_DOWN;
        if (!down && ev.getAction() != KeyEvent.ACTION_UP) return;
        dipped = down ? v : null;
        dipTo(v, down);
    }

    /** The tile that dipped, to come back up also when its release goes to another window (Home pressed with OK held). */
    private View dipped;

    private void dipBack() {
        View v = dipped;
        dipped = null;
        if (v != null) dipTo(v, false);
    }

    private static void dipTo(View v, boolean down) {
        float to = Light.dip(v.isFocused() ? 1.06f : 1f, down, false);
        v.animate().scaleX(to).scaleY(to).setDuration(down ? Light.DIP_IN_MS : Light.DIP_OUT_MS)
                .setInterpolator(new DecelerateInterpolator()).start();
    }
    private ScrollView scroll;
    private TextView dockOrderHint;
    private GlassMenu glassMenu;
    private SharedPreferences prefs;
    private List<Apps.App> dockApps = new ArrayList<>();
    private String movingPkg;
    /** The tile being moved within its group (Change order, 1.8.0), and the line at the bottom that says how. */
    private View movingTile;
    private TextView moveHint;
    /** An app changed while one was being moved, in the dock or in its group: the list is read again once the move ends. */
    private boolean readAfterMove;
    /** A dock chip's tag: this before its app, so the focus can go back to the chip rather than the app's tile. */
    static final String DOCK_TAG = "dock:";
    /** The room around a tile's picture, in dp: its ring lies in it. */
    private static final float TILE_PAD = 3;
    /** Android's count of app changes when this list was read ({@link Apps#changeCount}), and which read is newest. */
    private int appsSeen = -1;
    private int loadGen;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        U.init(this);
        V.init(this);
        prefs = U.prefs(this);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(V.BG);

        // Live blurred cinema backdrop from HomeActivity shining gently behind the glass UI
        Bitmap blurred = Glass.latestBlurred();
        if (blurred != null && !blurred.isRecycled()) {
            ImageView bg = V.image(this, ImageView.ScaleType.CENTER_CROP);
            bg.setImageBitmap(blurred);
            bg.setAlpha(0.42f);
            root.addView(bg, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        }

        View veil = new View(this);
        veil.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0xB8080A10, 0xCC090B12, 0xDF07090F}));
        root.addView(veil, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        View glow = Ui.gradient(this, GradientDrawable.Orientation.BL_TR, U.alpha(V.accent(), 0.14f), 0x00000000, 0x00000000);
        root.addView(glow, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        ScrollView sv = new ScrollView(this);
        scroll = sv;
        sv.setVerticalScrollBarEnabled(false);
        sv.setVerticalFadingEdgeEnabled(true);
        sv.setFadingEdgeLength(V.dp(30));
        sv.setClipToPadding(false);
        sv.setClipChildren(false);
        list = U.col(this);
        int edge = V.edge(this);
        list.setPadding(V.px(edge), V.dp(30), V.px(edge), V.dp(42));
        list.setClipChildren(false);
        list.setClipToPadding(false);
        sv.addView(list, new FrameLayout.LayoutParams(U.MATCH, U.WRAP));
        root.addView(sv, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        moveHint = V.text(this, Tr.s(R.string.aa_order_hint) + "  \u00b7  " + Tr.s(R.string.aa_ok_drop), 10.5f, 600, V.TEXT);
        moveHint.setPadding(V.dp(14), V.dp(6), V.dp(14), V.dp(6));
        GradientDrawable mh = V.shape(0xF0141822, 14, 0);
        mh.setStroke(Math.max(1, V.dp(1)), V.accent());
        moveHint.setBackground(mh);
        moveHint.setVisibility(View.GONE);
        FrameLayout.LayoutParams mhp = new FrameLayout.LayoutParams(U.WRAP, U.WRAP, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        mhp.bottomMargin = V.dp(12);
        root.addView(moveHint, mhp);
        glassMenu = new GlassMenu(this, root);
        glassMenu.near = new GlassMenu.Near() { // next to what you hold (1.9.2)
            @Override public boolean now() { return true; }
            @Override public float corner(View item) { return V.dpf(15); }
            @Override public float ring() { return V.ring(); }
            @Override public int pad(View item) { return V.dp(TILE_PAD); }
        };
        setContentView(root);
        V.unclipAll(root);

        IntentFilter f = new IntentFilter(Intent.ACTION_PACKAGE_REMOVED);
        f.addDataScheme("package");
        registerReceiver(gone, f);
        load(null);
    }

    /**
     * Back from another app (the Play Store, say): an app installed or removed meanwhile shows here at once, so it
     * can be pinned without leaving (Codex's beta.6 review, F3). Not while an app is being moved.
     * On resume, not restart: Android TV's Settings and App info open as a see-through side panel, so All apps
     * stays visible behind them and is never stopped; an app uninstalled there would keep its tile (beta.7 on the
     * Shield). The check is one cheap call; right after onCreate it finds nothing new. While an app is being moved
     * (in the dock, or in its group), a change waits until the move ends (Codex's final review, F3).
     */
    @Override protected void onResume() {
        super.onResume();
        NightDim.apply(this, prefs.getBoolean(U.P_REDUCED_MOTION, false)); // Home's Night dim, on this window too (1.9.1)
        if (Apps.changedSince(this, appsSeen)) readAgain();
    }

    private void readAgain() {
        if (moving()) readAfterMove = true; // never rebuilt under a move
        else load(focusKey());
    }

    /** An app was uninstalled, here or elsewhere: Android can say so only after its question closed and this page was back (1.9.2). */
    private final BroadcastReceiver gone = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (!i.getBooleanExtra(Intent.EXTRA_REPLACING, false)) readAgain(); // an update takes it away for a moment only
        }
    };

    @Override protected void onDestroy() {
        super.onDestroy();
        try {
            unregisterReceiver(gone);
        } catch (IllegalArgumentException e) {
            // never registered: the page closed as it opened
        }
    }

    @Override protected void onPause() {
        super.onPause();
        dipBack();
    }

    @Override public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (!has) dipBack();
    }

    /** What has the focus: an app's tile (its package) or a dock chip ({@link #DOCK_TAG} and its package); else null. */
    private String focusKey() {
        View f = getCurrentFocus();
        return f != null && f.getTag() instanceof String ? (String) f.getTag() : null;
    }

    /** Whether an app is being moved, in the dock or in its group. */
    private boolean moving() {
        return movingPkg != null || movingTile != null;
    }

    /** A move ended (OK or Back), the focus on {@code key} ({@link #focusKey}): a change held back meanwhile is read now. */
    private void moveEnded(String key) {
        if (!readAfterMove) return;
        readAfterMove = false;
        load(key);
    }

    /**
     * Reads the apps and builds the screen; only the newest read is shown. The focus goes back to where it is when
     * the read comes in, or else to {@code refocusKey} ({@link #focusKey}) if that's still there.
     */
    private void load(final String refocusKey) {
        final int gen = ++loadGen;
        appsSeen = Apps.changeCount(this); // before reading: a change while it reads is seen again
        U.IO.execute(() -> {
            final List<Apps.App> apps = Apps.load(getApplicationContext());
            U.MAIN.post(() -> {
                if (gen != loadGen || isDestroyed()) return;
                // A move started while it read: not rebuilt under it; read again once it ends (counted already)
                if (moving()) { readAfterMove = true; return; }
                String now = focusKey();
                build(apps, now != null ? now : refocusKey);
            });
        });
    }

    @Override public void onBackPressed() {
        if (glassMenu != null && glassMenu.handleBack()) return;
        if (movingPkg != null) {
            String was = movingPkg;
            movingPkg = null;
            rebuildDockStrip(was); // the focus stays on the app just moved
            moveEnded(DOCK_TAG + was);
            return;
        }
        if (movingTile != null) {
            endTileMove();
            return;
        }
        super.onBackPressed();
    }

    private void build(List<Apps.App> apps, String refocusKey) {
        if (refocusKey != null) refocusKey = stillThere(apps, refocusKey);
        list.removeAllViews();
        final boolean onDock = refocusKey != null && refocusKey.startsWith(DOCK_TAG);
        final String refocusPkg = onDock ? refocusKey.substring(DOCK_TAG.length()) : refocusKey;
        boolean dockFocused = false;

        // Header
        LinearLayout hdr = U.row(this);
        hdr.setGravity(Gravity.BOTTOM);
        TextView title = V.text(this, Tr.s(R.string.hm_all_apps), 24, 800, V.TEXT);
        title.setShadowLayer(V.dpf(10), 0, V.dpf(2), 0xB3000000);
        hdr.addView(title);
        TextView sub = V.text(this, Tr.s(R.string.aa_ok_open) + "  \u00b7  " + Tr.s(R.string.aa_long_press), 10.5f, 500, U.alpha(V.TEXT, 0.58f));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(U.WRAP, U.WRAP);
        sp.leftMargin = V.dp(14);
        sp.bottomMargin = V.dp(3);
        hdr.addView(sub, sp);
        list.addView(hdr);

        // Cinema Dock Reorder Glass Strip
        dockApps = resolveDockApps(apps);
        if (!dockApps.isEmpty()) {
            LinearLayout strip = U.col(this);
            strip.setPadding(V.dp(14), V.dp(10), V.dp(14), V.dp(10));
            strip.setClipChildren(false);
            strip.setClipToPadding(false);
            GradientDrawable stripBg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[] {0x1AFFFFFF, 0x0EFFFFFF});
            stripBg.setCornerRadius(V.dpf(16));
            stripBg.setStroke(Math.max(1, V.dp(0.9f)), 0x38FFFFFF);
            strip.setBackground(Finish.panel(strip, V.dpf(16), stripBg));
            V.round(strip, 16); // its apps slide under the box's own edge, and one in focus still has room to grow

            LinearLayout sh = U.row(this);
            sh.setGravity(Gravity.CENTER_VERTICAL);
            sh.addView(V.caps(this, Tr.s(R.string.aa_dock_order), 8.5f, V.accent()));
            dockOrderHint = V.text(this, Tr.s(R.string.aa_move_hint), 9.5f, 500, U.alpha(V.TEXT, 0.62f));
            LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(U.WRAP, U.WRAP);
            hp.leftMargin = V.dp(12);
            sh.addView(dockOrderHint, hp);
            strip.addView(sh);

            HorizontalScrollView hs = new HorizontalScrollView(this) {
                @Override protected int computeScrollDeltaToGetChildRectOnScreen(android.graphics.Rect r) {
                    if (getChildCount() == 0) return 0;
                    int max = Math.max(0, getChildAt(0).getWidth() - getWidth());
                    int target = Math.max(0, Math.min(max, r.left - V.dp(12)));
                    return target - getScrollX();
                }
            };
            hs.setSmoothScrollingEnabled(true);
            hs.setHorizontalScrollBarEnabled(false);
            hs.setClipChildren(false);
            hs.setClipToPadding(false);
            dockOrderRow = U.row(this);
            dockOrderRow.setPadding(V.dp(2), V.dp(8), V.dp(16), V.dp(2));
            dockOrderRow.setClipChildren(false);
            hs.addView(dockOrderRow);
            strip.addView(hs, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));

            LinearLayout.LayoutParams stp = new LinearLayout.LayoutParams(U.MATCH, U.WRAP);
            stp.topMargin = V.dp(14);
            list.addView(strip, stp);
            dockFocused = rebuildDockStrip(onDock ? refocusPkg : null);
        }

        // Categorized Liquid Glass App Grid
        String[] cats = {Apps.WATCH, Apps.PLAY, Apps.LISTEN, Apps.TOOLS, Apps.OTHER};
        String[] names = {Tr.s(R.string.aa_watch), Tr.s(R.string.aa_play), Tr.s(R.string.aa_listen), Tr.s(R.string.aa_tools), Tr.s(R.string.aa_other)};
        List<View> tiles = new ArrayList<>();
        List<String> tilePkgs = new ArrayList<>();
        int pad = V.dp(TILE_PAD);
        int edge = V.edge(this);
        List<String> order = Apps.order(prefs);
        for (int c = 0; c < cats.length; c++) {
            List<Apps.App> in = Apps.inCategory(apps, cats[c], order);
            if (in.isEmpty()) continue;
            TextView h = V.caps(this, names[c], 9.5f, V.accent());
            LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(U.WRAP, U.WRAP);
            hp.setMargins(0, V.dp(20), 0, V.dp(8));
            list.addView(h, hp);
            int per = V.across(5), gap = V.dp(10);
            int cellW = (U.W - V.px(edge * 2) - gap * (per - 1)) / per;
            int w = cellW - pad * 2;
            int ht = Math.round(w * 9f / 16f);
            final Group group = new Group(this, per, w + pad * 2, ht + pad * 2, gap);
            LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(U.MATCH, U.WRAP);
            gp.bottomMargin = gap;
            list.addView(group, gp);
            for (int i = 0; i < in.size(); i++) {
                Apps.App appItem = in.get(i);
                View t = tile(appItem, w, ht, pad);
                t.setOnKeyListener((v, code, ev) -> {
                    int at = group.tiles.indexOf(v);
                    if (v == movingTile) return moveKey(group, at, code, ev);
                    pressDip(v, code, ev);
                    // Left/Right stop at the ends of a row instead of jumping to a tile in another section.
                    return (code == KeyEvent.KEYCODE_DPAD_LEFT && at % per == 0)
                            || (code == KeyEvent.KEYCODE_DPAD_RIGHT && (at % per == per - 1 || at == group.tiles.size() - 1));
                });
                group.add(t);
                tiles.add(t);
                tilePkgs.add(appItem.pkg);
            }
        }
        V.unclip(list);
        int at = dockFocused ? -1 : focusAt(tilePkgs, onDock ? null : refocusPkg);
        if (at >= 0) {
            final View target = tiles.get(at);
            target.post(target::requestFocus);
        }
    }

    /**
     * Where the focus goes once the page is built again with {@code apps}: {@code key} itself ({@link #focusKey}) while
     * its app is still there, else the tile or dock chip next to it (1.9.2, Uninstall). Read from the page as it is.
     */
    private String stillThere(List<Apps.App> apps, String key) {
        Set<String> there = new HashSet<>();
        for (Apps.App a : apps) there.add(a.pkg);
        boolean dock = key.startsWith(DOCK_TAG);
        String pkg = dock ? key.substring(DOCK_TAG.length()) : key;
        if (there.contains(pkg)) return key;
        List<String> row = new ArrayList<>();
        if (dock) for (Apps.App d : dockApps) row.add(d.pkg);
        else for (int i = 0; i < list.getChildCount() && !row.contains(pkg); i++) {
            if (!(list.getChildAt(i) instanceof Group)) continue;
            row.clear();
            for (View t : ((Group) list.getChildAt(i)).tiles) row.add((String) t.getTag());
        }
        String next = beside(row, pkg, there);
        return next == null ? null : dock ? DOCK_TAG + next : next;
    }

    /** {@code pkg} is gone from {@code row}: who takes its place there, the next one that's still {@code there}, else the one before; null: none. */
    static String beside(List<String> row, String pkg, Set<String> there) {
        int at = row.indexOf(pkg);
        if (at < 0) return null;
        for (int i = at + 1; i < row.size(); i++) if (there.contains(row.get(i))) return row.get(i);
        for (int i = at - 1; i >= 0; i--) if (there.contains(row.get(i))) return row.get(i);
        return null;
    }

    /**
     * Which tile gets the focus, in the order the tiles are laid out: {@code pkg}'s if it's there, else the first;
     * -1 with no tiles. After a new read the apps can be in another order, and the app may be gone.
     */
    static int focusAt(List<String> laidOut, String pkg) {
        if (laidOut.isEmpty()) return -1;
        int at = pkg == null ? -1 : laidOut.indexOf(pkg);
        return at >= 0 ? at : 0;
    }

    /**
     * One group's tiles (Watch, say), {@code per} across. They share one box, each placed by its margins, so a tile
     * can change places (Change order, 1.8.0) without being taken off the screen: the focus stays on it.
     */
    private static final class Group extends FrameLayout {
        final List<View> tiles = new ArrayList<>(); // in reading order
        final int per, tileW, tileH, gap;

        Group(Activity a, int per, int tileW, int tileH, int gap) {
            super(a);
            this.per = per;
            this.tileW = tileW;
            this.tileH = tileH;
            this.gap = gap;
            setClipChildren(false);
        }

        int x(int at) { return at % per * (tileW + gap); }
        int y(int at) { return at / per * (tileH + gap); }

        void add(View t) {
            int at = tiles.size();
            tiles.add(t);
            FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(tileW, tileH);
            p.leftMargin = x(at);
            p.topMargin = y(at);
            addView(t, p);
        }

        /** Puts a tile in another place; those in between make room, sliding there from where they're seen now. */
        void move(int from, int to, boolean slide) {
            tiles.add(to, tiles.remove(from));
            for (int at = Math.min(from, to); at <= Math.max(from, to); at++) {
                View t = tiles.get(at);
                FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) t.getLayoutParams();
                float dx = p.leftMargin + t.getTranslationX() - x(at), dy = p.topMargin + t.getTranslationY() - y(at);
                p.leftMargin = x(at);
                p.topMargin = y(at);
                t.setLayoutParams(p);
                if (!slide) continue;
                t.setTranslationX(dx);
                t.setTranslationY(dy);
                t.animate().translationX(0).translationY(0).setDuration(V.FOCUS_MS).setInterpolator(new DecelerateInterpolator()).start();
            }
        }
    }

    /**
     * Where an arrow takes the tile at {@code at} of {@code size}, {@code per} across: Left and Right go on over the
     * ends of a row, Up and Down keep the column (Down to a shorter last row: its last place). It stays in its group.
     */
    static int moveTo(int code, int at, int per, int size) {
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT: return Math.max(0, at - 1);
            case KeyEvent.KEYCODE_DPAD_RIGHT: return Math.min(size - 1, at + 1);
            case KeyEvent.KEYCODE_DPAD_UP: return at >= per ? at - per : at;
            case KeyEvent.KEYCODE_DPAD_DOWN: return at / per < (size - 1) / per ? Math.min(size - 1, at + per) : at;
            default: return at;
        }
    }

    /** Change order: from now on the arrows move this tile within its group, until OK or Back. */
    private void startTileMove(View t) {
        if (!t.isAttachedToWindow() || !t.requestFocus()) return; // the list was built again behind the menu
        movingTile = t;
        t.setActivated(true); // its ring in the accent colour
        moveHint.setVisibility(View.VISIBLE);
        Group group = (Group) t.getParent();
        follow(group, group.tiles.indexOf(t));
    }

    /** A key on the tile being moved: the arrows are its own, and each step is saved. */
    private boolean moveKey(Group group, int at, int code, KeyEvent ev) {
        if (code != KeyEvent.KEYCODE_DPAD_LEFT && code != KeyEvent.KEYCODE_DPAD_RIGHT
                && code != KeyEvent.KEYCODE_DPAD_UP && code != KeyEvent.KEYCODE_DPAD_DOWN) return false;
        int to = moveTo(code, at, group.per, group.tiles.size());
        if (ev.getAction() != KeyEvent.ACTION_DOWN || to == at) return true;
        group.move(at, to, !prefs.getBoolean(U.P_REDUCED_MOTION, false));
        List<String> pkgs = new ArrayList<>();
        for (View t : group.tiles) pkgs.add((String) t.getTag());
        prefs.edit().putString(U.P_APPS_ORDER, TextUtils.join(",", Apps.reordered(Apps.order(prefs), pkgs))).apply();
        follow(group, to);
        return true;
    }

    /** Keeps the tile being moved in the middle of the screen, as far as the page goes: the focus doesn't change, so nothing else does. */
    private void follow(Group group, int at) {
        int y = group.getTop() + group.y(at) - (scroll.getHeight() - group.tileH) / 2;
        if (prefs.getBoolean(U.P_REDUCED_MOTION, false)) scroll.scrollTo(0, y);
        else scroll.smoothScrollTo(0, y);
    }

    private void endTileMove() {
        View t = movingTile;
        movingTile = null;
        t.setActivated(false);
        moveHint.setVisibility(View.GONE);
        moveEnded((String) t.getTag());
    }

    private List<Apps.App> resolveDockApps(List<Apps.App> apps) {
        return Apps.dock(this, apps); // same rules as Home: exactly your apps, no stand-ins
    }

    private void saveDockOrder() {
        List<String> pkgs = new ArrayList<>();
        for (Apps.App d : dockApps) pkgs.add(d.pkg);
        Apps.saveDock(this, pkgs);
    }

    /** Builds the dock's chips, the focus on {@code refocusPkg}'s chip: whether it was there to take it. */
    private boolean rebuildDockStrip(final String refocusPkg) {
        if (dockOrderRow == null) return false;
        dockOrderRow.removeAllViews();
        if (dockOrderHint != null) {
            dockOrderHint.setText(movingPkg != null
                    ? "\u25c0  " + Tr.s(R.string.aa_reorder) + "  \u25b6  \u00b7  " + Tr.s(R.string.aa_ok_drop)
                    : Tr.s(R.string.aa_move_hint));
            dockOrderHint.setTextColor(movingPkg != null ? V.accent() : U.alpha(V.TEXT, 0.62f));
        }
        View toFocus = null;
        for (int i = 0; i < dockApps.size(); i++) {
            final int idx = i;
            final Apps.App a = dockApps.get(i);
            final boolean isMoving = a.pkg.equals(movingPkg);

            final LinearLayout chip = U.row(this);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setFocusable(true);
            chip.setFocusableInTouchMode(true);
            chip.setPadding(V.dp(8), V.dp(6), V.dp(11), V.dp(6));
            final GradientDrawable idleBg = V.shape(isMoving ? U.alpha(V.accent(), 0.28f) : 0x16FFFFFF, 11, 0);
            idleBg.setStroke(Math.max(1, V.dp(isMoving ? 1.8f : 0.8f)), isMoving ? V.accent() : 0x33FFFFFF);
            chip.setBackground(idleBg);

            ImageView ic = V.image(this, ImageView.ScaleType.CENTER_CROP);
            ic.setImageDrawable(a.icon);
            V.round(ic, 6);
            chip.addView(ic, new LinearLayout.LayoutParams(V.dp(22), V.dp(22)));

            TextView nm = V.text(this, (isMoving ? "\u25c0 " : "") + a.label + (isMoving ? " \u25b6" : ""),
                    10.5f, 600, V.TEXT);
            LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(U.WRAP, U.WRAP);
            np.leftMargin = V.dp(7);
            chip.addView(nm, np);

            chip.setOnFocusChangeListener((v, has) -> {
                if (has) {
                    GradientDrawable fg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                            new int[] {isMoving ? U.alpha(V.accent(), 0.36f) : 0x26FFFFFF, 0x6E0C1018});
                    fg.setCornerRadius(V.dpf(11));
                    fg.setStroke(V.ringPx(), isMoving ? V.accent() : V.FOCUS);
                    chip.setBackground(fg);
                } else {
                    chip.setBackground(idleBg);
                }
                chip.animate().scaleX(has ? 1.05f : 1f).scaleY(has ? 1.05f : 1f).setDuration(V.FOCUS_MS).start();
                // The strip sits under the page title: show both whole, not just the chip row.
                if (has && scroll != null) scroll.post(() -> scroll.smoothScrollTo(0, 0));
            });

            chip.setTag(DOCK_TAG + a.pkg); // keeps the focus on this chip when the list is read again
            chip.setOnClickListener(v -> {
                movingPkg = isMoving ? null : a.pkg;
                rebuildDockStrip(a.pkg);
                if (isMoving) moveEnded(DOCK_TAG + a.pkg);
            });

            chip.setOnKeyListener((v, code, ev) -> {
                if (ev.getAction() != KeyEvent.ACTION_DOWN || !a.pkg.equals(movingPkg)) return false;
                if (code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN) return true;
                if (code == KeyEvent.KEYCODE_DPAD_LEFT && idx > 0) {
                    dockApps.set(idx, dockApps.get(idx - 1));
                    dockApps.set(idx - 1, a);
                    saveDockOrder();
                    rebuildDockStrip(a.pkg);
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_RIGHT && idx < dockApps.size() - 1) {
                    dockApps.set(idx, dockApps.get(idx + 1));
                    dockApps.set(idx + 1, a);
                    saveDockOrder();
                    rebuildDockStrip(a.pkg);
                    return true;
                }
                return false;
            });

            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(U.WRAP, U.WRAP);
            if (i > 0) cp.leftMargin = V.dp(8);
            dockOrderRow.addView(chip, cp);
            if (a.pkg.equals(refocusPkg)) toFocus = chip;
        }
        if (toFocus != null) {
            final View f = toFocus;
            f.post(f::requestFocus);
        }
        return toFocus != null;
    }

    /** Concentric outer-ring translucent Liquid Glass app card. */
    private View tile(final Apps.App a, int w, int h, int pad) {
        final FrameLayout wrap = new FrameLayout(this);
        wrap.setFocusable(true);
        wrap.setFocusableInTouchMode(true);
        wrap.setClipChildren(false);
        wrap.setClipToPadding(false);

        final FrameLayout t = new FrameLayout(this);
        V.round(t, 12);
        if (a.banner != null) {
            t.setBackgroundColor(0x88141822);
            ImageView iv = V.image(this, ImageView.ScaleType.CENTER_CROP);
            iv.setImageDrawable(a.banner);
            t.addView(iv, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        } else {
            t.setBackground(a.tint());
            ImageView iv = V.image(this, ImageView.ScaleType.FIT_CENTER);
            iv.setImageDrawable(a.icon);
            int is = Math.round(h * 0.42f);
            t.addView(iv, U.flp(is, is, Gravity.CENTER_HORIZONTAL | Gravity.TOP, 0, h * 0.14f / U.k, 0, 0));
            TextView tv = V.text(this, a.label, 11.5f, 600, V.TEXT);
            tv.setGravity(Gravity.CENTER);
            V.ellipsize(tv);
            t.addView(tv, U.flp(U.MATCH, U.WRAP, Gravity.BOTTOM, 8, 0, 8, 8));
        }
        t.setAlpha(0.80f);
        wrap.addView(t, new FrameLayout.LayoutParams(w, h, Gravity.CENTER));

        // A thin light edge over each tile, no shine over the picture (1.9.2)
        final View rim = new View(this);
        rim.setBackground(Finish.tile(rim, 12, 0.8f, 0x33FFFFFF));
        wrap.addView(rim, new FrameLayout.LayoutParams(w, h, Gravity.CENTER));

        // Subtle accent dot in top-right corner when pinned in the Cinema Dock
        boolean inDock = false;
        for (Apps.App d : dockApps) if (d.pkg.equals(a.pkg)) { inDock = true; break; }
        if (inDock) {
            View pinDot = new View(this);
            GradientDrawable pd = V.shape(V.accent(), 4, 0);
            pd.setStroke(Math.max(1, V.dp(1)), 0xCC0A0D14);
            pinDot.setBackground(pd);
            FrameLayout.LayoutParams pdp = new FrameLayout.LayoutParams(V.dp(7), V.dp(7), Gravity.TOP | Gravity.END);
            pdp.topMargin = pad + V.dp(6);
            pdp.rightMargin = pad + V.dp(6);
            wrap.addView(pinDot, pdp);
        }

        // Concentric outer neutral focus ring (zero clipping)
        final View ring = new View(this);
        GradientDrawable mg = V.shape(0, 15, 0);
        mg.setStroke(V.dp(2.5f), V.accent()); // while it's being moved
        StateListDrawable rings = new StateListDrawable();
        rings.addState(new int[] {android.R.attr.state_activated}, mg);
        rings.addState(new int[0], new EdgeRing(V.dpf(15), pad));
        ring.setBackground(rings);
        ring.setAlpha(0f);
        wrap.addView(ring, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        wrap.setOnFocusChangeListener((v, has) -> {
            v.animate().scaleX(has ? 1.06f : 1f).scaleY(has ? 1.06f : 1f).translationZ(has ? V.dpf(12) : 0)
                    .setDuration(V.FOCUS_MS).setInterpolator(new DecelerateInterpolator()).start();
            t.animate().alpha(has ? 1f : 0.80f).setDuration(V.FOCUS_MS).start();
            ring.animate().alpha(has ? 1f : 0f).setDuration(V.FOCUS_MS).start();
            if (!has && v == movingTile) endTileMove();
        });
        wrap.setOnClickListener(v -> {
            if (v == movingTile) endTileMove();
            else Apps.launch(this, a, v, prefs.getBoolean(U.P_REDUCED_MOTION, false)); // out of its tile (1.9.1)
        });
        wrap.setOnLongClickListener(v -> {
            if (v == movingTile) { endTileMove(); return true; }
            final boolean pinnedNow = isInDock(a.pkg);
            // Menu labels and what each one does (0 dock, 1-4 move to a group, 5 hide, 6 app info, 7 change order, 8 uninstall).
            // "Move to" leaves out the group the app is already in.
            final List<String> labels = new ArrayList<>();
            final List<Integer> actions = new ArrayList<>();
            labels.add(pinnedNow ? Tr.s(R.string.hm_app_dock_remove) : Tr.s(R.string.hm_app_dock_add)); actions.add(0);
            if (((Group) wrap.getParent()).tiles.size() > 1) { labels.add(Tr.s(R.string.aa_change_order)); actions.add(7); }
            String[][] groups = {{Apps.WATCH, Tr.s(R.string.aa_watch)}, {Apps.PLAY, Tr.s(R.string.aa_play)}, {Apps.LISTEN, Tr.s(R.string.aa_listen)}, {Apps.TOOLS, Tr.s(R.string.aa_tools)}};
            for (int g = 0; g < groups.length; g++) {
                if (!groups[g][0].equals(a.category)) { labels.add(Tr.s(R.string.aa_move_to, groups[g][1])); actions.add(g + 1); }
            }
            labels.add(Tr.s(R.string.hm_app_hide)); actions.add(5);
            labels.add(Tr.s(R.string.hm_app_info)); actions.add(6);
            if (Apps.removable(this, a.pkg)) { labels.add(Tr.s(R.string.aa_uninstall)); actions.add(8); }
            glassMenu.show(a.label, labels.toArray(new String[0]), pick -> {
                final int which = actions.get(pick);
                SharedPreferences.Editor e = prefs.edit();
                String refocus = a.pkg;
                switch (which) {
                    case 0: {
                        List<String> order = new ArrayList<>();
                        for (Apps.App d : dockApps) if (!d.pkg.equals(a.pkg)) order.add(d.pkg);
                        if (!pinnedNow) {
                            if (order.size() >= Apps.DOCK_MAX) {
                                Say.show(this, Tr.s(R.string.hm_dock_full), Toast.LENGTH_SHORT);
                                return;
                            }
                            order.add(a.pkg); // at the end, as on Home; move it from there if you like
                        }
                        Apps.saveDock(this, order);
                        break;
                    }
                    case 1: e.putString("cat_" + a.pkg, Apps.WATCH); break;
                    case 2: e.putString("cat_" + a.pkg, Apps.PLAY); break;
                    case 3: e.putString("cat_" + a.pkg, Apps.LISTEN); break;
                    case 4: e.putString("cat_" + a.pkg, Apps.TOOLS); break;
                    case 5: {
                        e.putBoolean("hide_" + a.pkg, true);
                        refocus = null;
                        if (isInDock(a.pkg)) { // hidden apps leave the dock; nothing takes their place
                            List<String> order = new ArrayList<>();
                            for (Apps.App d : dockApps) if (!d.pkg.equals(a.pkg)) order.add(d.pkg);
                            Apps.saveDock(this, order);
                        }
                        break;
                    }
                    case 7: startTileMove(wrap); return;
                    case 8: Apps.uninstall(this, a.pkg); return; // its tile goes once Android says it's gone (gone)
                    case 6: Apps.start(this, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.pkg))); return;
                }
                if (which >= 1 && which <= 4) { // in its new group it has no place of its own yet
                    List<String> order = Apps.order(prefs);
                    if (order.remove(a.pkg)) e.putString(U.P_APPS_ORDER, TextUtils.join(",", order));
                }
                e.apply();
                load(refocus);
            });
            return true;
        });
        wrap.setContentDescription(a.label);
        wrap.setTag(a.pkg); // keeps the focus on this app when the list is read again
        return wrap;
    }

    private boolean isInDock(String pkg) {
        for (Apps.App d : dockApps) if (d.pkg.equals(pkg)) return true;
        return false;
    }
}
