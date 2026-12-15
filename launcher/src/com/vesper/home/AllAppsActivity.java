package com.vesper.home;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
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
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
    private ScrollView scroll;
    private TextView dockOrderHint;
    private GlassMenu glassMenu;
    private SharedPreferences prefs;
    private List<Apps.App> allApps = new ArrayList<>();
    private List<Apps.App> dockApps = new ArrayList<>();
    private String movingPkg;
    /** An app changed while one was being moved in the dock: the list is read again once the move ends. */
    private boolean readAfterMove;
    /** A dock chip's tag: this before its app, so the focus can go back to the chip rather than the app's tile. */
    static final String DOCK_TAG = "dock:";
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
        list.setPadding(V.dp(edge), V.dp(30), V.dp(edge), V.dp(42));
        list.setClipChildren(false);
        list.setClipToPadding(false);
        sv.addView(list, new FrameLayout.LayoutParams(U.MATCH, U.WRAP));
        root.addView(sv, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        glassMenu = new GlassMenu(this, root);
        setContentView(root);
        V.unclipAll(root);

        load(null);
    }

    /**
     * Back from another app (the Play Store, say): an app installed or removed meanwhile shows here at once, so it
     * can be pinned without leaving (Codex's beta.6 review, F3). Not while an app is being moved in the dock.
     * On resume, not restart: Android TV's Settings and App info open as a see-through side panel, so All apps
     * stays visible behind them and is never stopped; an app uninstalled there would keep its tile (beta.7 on the
     * Shield). The check is one cheap call; right after onCreate it finds nothing new. While an app is being moved
     * in the dock, a change waits until the move ends (Codex's final review, F3).
     */
    @Override protected void onResume() {
        super.onResume();
        if (!Apps.changedSince(this, appsSeen)) return;
        if (movingPkg != null) readAfterMove = true; // never rebuilt under a move
        else load(focusKey());
    }

    /** What has the focus: an app's tile (its package) or a dock chip ({@link #DOCK_TAG} and its package); else null. */
    private String focusKey() {
        View f = getCurrentFocus();
        return f != null && f.getTag() instanceof String ? (String) f.getTag() : null;
    }

    /** A move in the dock ended (OK or Back), focus on {@code pkg}'s chip: a change held back meanwhile is read now. */
    private void moveEnded(String pkg) {
        if (!readAfterMove) return;
        readAfterMove = false;
        load(DOCK_TAG + pkg);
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
                if (movingPkg != null) { readAfterMove = true; return; }
                allApps = apps;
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
            moveEnded(was);
            return;
        }
        super.onBackPressed();
    }

    private void build(List<Apps.App> apps, String refocusKey) {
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
            strip.setBackground(stripBg);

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
        int pad = V.dp(3);
        int edge = V.edge(this);
        for (int c = 0; c < cats.length; c++) {
            List<Apps.App> in = Apps.inCategory(apps, cats[c]);
            if (in.isEmpty()) continue;
            TextView h = V.caps(this, names[c], 9.5f, V.accent());
            LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(U.WRAP, U.WRAP);
            hp.setMargins(0, V.dp(20), 0, V.dp(8));
            list.addView(h, hp);
            int per = 5, gap = V.dp(10);
            int cellW = (U.W - V.dp(edge * 2) - gap * (per - 1)) / per;
            int w = cellW - pad * 2;
            int ht = Math.round(w * 9f / 16f);
            LinearLayout row = null;
            for (int i = 0; i < in.size(); i++) {
                if (i % per == 0) {
                    row = U.row(this);
                    row.setClipChildren(false);
                    LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(U.MATCH, U.WRAP);
                    rp.bottomMargin = gap;
                    list.addView(row, rp);
                }
                Apps.App appItem = in.get(i);
                View t = tile(appItem, w, ht, pad);
                // Left/Right stop at the ends of a row instead of jumping to a tile in another section.
                final boolean rowStart = i % per == 0, rowEnd = i % per == per - 1 || i == in.size() - 1;
                t.setOnKeyListener((v, code, ev) -> (rowStart && code == KeyEvent.KEYCODE_DPAD_LEFT)
                        || (rowEnd && code == KeyEvent.KEYCODE_DPAD_RIGHT));
                LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(w + pad * 2, ht + pad * 2);
                tp.rightMargin = i % per == per - 1 ? 0 : gap;
                row.addView(t, tp);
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
     * Which tile gets the focus, in the order the tiles are laid out: {@code pkg}'s if it's there, else the first;
     * -1 with no tiles. After a new read the apps can be in another order, and the app may be gone.
     */
    static int focusAt(List<String> laidOut, String pkg) {
        if (laidOut.isEmpty()) return -1;
        int at = pkg == null ? -1 : laidOut.indexOf(pkg);
        return at >= 0 ? at : 0;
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
                    fg.setStroke(Math.max(1, V.dp(1.5f)), isMoving ? V.accent() : V.FOCUS);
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
                if (isMoving) moveEnded(a.pkg);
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
            t.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[] {U.alpha(U.mix(a.color, 0xFFFFFFFF, 0.14f), 0.72f), U.alpha(U.mix(a.color, 0xFF000000, 0.55f), 0.78f)}));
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

        // Subtle Liquid Glass sheen + fine edge rim over each tile
        final View sheen = new View(this);
        GradientDrawable sg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0x22FFFFFF, 0x04FFFFFF, 0x00FFFFFF, 0x0DFFFFFF});
        sg.setCornerRadius(V.dpf(12));
        sg.setStroke(Math.max(1, V.dp(0.8f)), 0x33FFFFFF);
        sheen.setBackground(sg);
        wrap.addView(sheen, new FrameLayout.LayoutParams(w, h, Gravity.CENTER));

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
        GradientDrawable rg = V.shape(0, 15, 0);
        rg.setStroke(V.dp(1.5f), V.FOCUS);
        ring.setBackground(rg);
        ring.setAlpha(0f);
        wrap.addView(ring, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        wrap.setOnFocusChangeListener((v, has) -> {
            v.animate().scaleX(has ? 1.06f : 1f).scaleY(has ? 1.06f : 1f).translationZ(has ? V.dpf(12) : 0)
                    .setDuration(V.FOCUS_MS).setInterpolator(new DecelerateInterpolator()).start();
            t.animate().alpha(has ? 1f : 0.80f).setDuration(V.FOCUS_MS).start();
            ring.animate().alpha(has ? 1f : 0f).setDuration(V.FOCUS_MS).start();
        });
        wrap.setOnClickListener(v -> Apps.launch(this, a));
        wrap.setOnLongClickListener(v -> {
            final boolean pinnedNow = isInDock(a.pkg);
            // Menu labels and what each one does (0 dock, 1-4 move to a group, 5 hide, 6 app info).
            // "Move to" leaves out the group the app is already in.
            final List<String> labels = new ArrayList<>();
            final List<Integer> actions = new ArrayList<>();
            labels.add(pinnedNow ? Tr.s(R.string.aa_unpin) : Tr.s(R.string.aa_pin)); actions.add(0);
            String[][] groups = {{Apps.WATCH, Tr.s(R.string.aa_watch)}, {Apps.PLAY, Tr.s(R.string.aa_play)}, {Apps.LISTEN, Tr.s(R.string.aa_listen)}, {Apps.TOOLS, Tr.s(R.string.aa_tools)}};
            for (int g = 0; g < groups.length; g++) {
                if (!groups[g][0].equals(a.category)) { labels.add(Tr.s(R.string.aa_move_to, groups[g][1])); actions.add(g + 1); }
            }
            labels.add(Tr.s(R.string.aa_hide)); actions.add(5);
            labels.add(Tr.s(R.string.hm_app_info)); actions.add(6);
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
                                Toast.makeText(this, Tr.s(R.string.aa_dock_full), Toast.LENGTH_SHORT).show();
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
                    case 6: Apps.start(this, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.pkg))); return;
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
