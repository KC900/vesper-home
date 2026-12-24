package com.vesper.home;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * One streaming service (e.g. Netflix, Apple TV+, Disney+) as it appears in Nuvio — upgraded to
 * v4.0 full-bleed cinema backdrops, Shade vignette, official TMDB logos, concentric outer focus
 * rings, and the native Liquid Glass Details Sheet on click.
 *
 * <p>See all (1.9.1, GitHub #10): given an add-on list ({@link #EXTRA_LIST}) instead of a service, the whole list as
 * a grid of posters, six across, page by page (the paging is {@link SeeAll}).
 */
public class ServiceActivity extends Activity {
    private static final float EDGE = 48, TOP_H = 264;
    /** The gap between the title block and the rows: rows going up fade out in it, and are gone under the title (1.9.1). */
    private static final float FADE = 10;
    /** See all: the add-on list's key (Addons.HomeList.key), its name and its add-on's name, from Home. */
    static final String EXTRA_LIST = "list", EXTRA_NAME = "list_name", EXTRA_FROM = "list_from";

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (U.isNetflixButton(e)) return true;
        return super.dispatchKeyEvent(e);
    }

    private Streaming.Service svc;
    private FrameLayout root;
    private HeroWall wall;
    private Shade shade;
    private LinearLayout info, grid;
    private ImageView titleLogo;
    private TextView kicker, titleText, meta, status;
    private ScrollView scroll;
    private DetailsSheet details;
    private GlassMenu glassMenu;
    private View lastFocusedCard;
    private List<Nuvio.Item> items = new ArrayList<>();
    private List<Streaming.Row> rows = new ArrayList<>();
    private int shown = -1, pending = -1;
    private final Runnable showPending = () -> { if (pending >= 0) show(pending); };

    // See all (1.9.1): the add-on list, once read; its paging; the grid's posters, their pictures, its last row
    private String listKey, listName, listFrom;
    private Addons.HomeList list;
    private SeeAll pager;
    private final List<View> gridCards = new ArrayList<>();
    private final List<Poster> posters = new ArrayList<>();
    private LinearLayout gridRow;
    private TextView gridEnd;
    private int focusAt = -1, openedProfileRev, openedRestoreGen;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        U.init(this);
        V.init(this);
        svc = Streaming.find(getIntent().getStringExtra("service"));
        listKey = getIntent().getStringExtra(EXTRA_LIST);
        if (listKey != null) { // See all: an add-on list, not a service
            svc = null;
            listName = getIntent().getStringExtra(EXTRA_NAME);
            listFrom = getIntent().getStringExtra(EXTRA_FROM);
            if (listName == null) listName = "";
            if (listFrom == null) listFrom = "";
            // another profile, or a restore, while it's open: it closes (Home shows the new one)
            openedProfileRev = Profiles.revision(this);
            openedRestoreGen = Backup.restoreGeneration();
            U.prefs(this).registerOnSharedPreferenceChangeListener(profileWatch);
        }
        if (svc == null && listKey == null) { // neither a service nor a list: nothing to show
            finish();
            return;
        }

        root = new FrameLayout(this);
        root.setBackgroundColor(V.BG);
        getWindow().setBackgroundDrawable(null);

        // Full-bleed cinema backdrop + lockstep ambient Shade vignette (matches HomeActivity)
        wall = new HeroWall(this);
        wall.setDriftMs(26000);
        wall.setTone(V.eveningNow(this) ? 1f : 0f);
        root.addView(wall, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        shade = new Shade(this);
        root.addView(shade, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        shade.set(V.BG, null);

        // Soft bottom shelf scrim so poster rows always pop cleanly over bright artwork
        View shelfScrim = new View(this);
        shelfScrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[] {0xF206080E, 0xCC06080E, 0x5506080E, 0x0006080E}));
        root.addView(shelfScrim, U.flp(U.MATCH, V.dp(280), Gravity.BOTTOM));

        // Top-left: compact ultra-clear Liquid Glass service pill
        LinearLayout badge = U.row(this);
        badge.setGravity(Gravity.CENTER_VERTICAL);
        badge.setPadding(V.dp(8), V.dp(4), V.dp(12), V.dp(4));
        GradientDrawable badgeBg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0x1CFFFFFF, 0x0CFFFFFF});
        badgeBg.setCornerRadius(V.dpf(15));
        badgeBg.setStroke(Math.max(1, V.dp(0.9f)), 0x3AFFFFFF);
        badge.setBackground(Finish.onPicture(badge, V.dpf(15), false, badgeBg));

        final ImageView cover = new ImageView(this);
        if (svc != null) {
            cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
            cover.setBackground(V.shape(svc.color, 6, 0));
            cover.setClipToOutline(true);
            badge.addView(cover, new LinearLayout.LayoutParams(V.dp(34), V.dp(20)));
            Img.load(this, svc.cover, V.dp(46), bm -> { if (bm != null) cover.setImageBitmap(bm); });
        } else { // See all: the grid glyph of Home's card, in its own size (a glyph has none)
            android.graphics.drawable.Drawable g = Glyphs.grid(V.dp(14), V.accent());
            cover.setImageDrawable(g);
            badge.addView(cover, lpm(g.getBounds().width(), V.dp(14), 4, 0, 0, 0));
        }

        TextView svcName = V.text(this, svc != null ? svc.name : listName, 11.5f, 700, V.TEXT);
        svcName.setShadowLayer(V.dpf(4), 0, V.dpf(1), 0x80000000);
        badge.addView(svcName, lpm(U.WRAP, U.WRAP, 9, 0, 0, 0));

        View sep = new View(this);
        sep.setBackgroundColor(0x3DFFFFFF);
        badge.addView(sep, lpm(Math.max(1, V.dp(1)), V.dp(11), 9, 0, 9, 0));

        final TextView badgeSub = V.caps(this, svc != null ? Tr.s(R.string.sv_on, U.playerLabel(this, U.playerPkg(this)))
                : Tr.s(R.string.hm_from_addon, listFrom), 8, U.alpha(V.TEXT, 0.72f));
        badge.addView(badgeSub);

        FrameLayout.LayoutParams bp = U.flp(U.WRAP, V.dp(28), Gravity.TOP | Gravity.START);
        bp.leftMargin = V.px(EDGE);
        bp.topMargin = V.px(26);
        root.addView(badge, bp);
        root.setClipChildren(false); // the badge's shadow (Crystal, Basalt)

        // Pure Cinema Hero block (official TMDB logo / 2-line title + meta — full synopsis in Details)
        info = U.col(this);
        kicker = V.caps(this, "", 9, V.accent());
        kicker.setShadowLayer(V.dpf(8), 0, V.dpf(1.5f), 0xB3000000);
        info.addView(kicker);

        titleLogo = V.image(this, ImageView.ScaleType.FIT_START);
        titleLogo.setAdjustViewBounds(true);
        titleLogo.setMaxHeight(V.dp(V.still(80)));
        titleLogo.setMaxWidth(V.dp(V.still(400)));
        titleLogo.setVisibility(View.GONE);
        info.addView(titleLogo, lpm(U.WRAP, U.WRAP, 0, 7, 0, 0));

        titleText = V.text(this, "", V.still(38), 800, V.TEXT);
        titleText.setLetterSpacing(-0.025f);
        titleText.setMaxLines(2);
        titleText.setEllipsize(TextUtils.TruncateAt.END);
        titleText.setLineSpacing(0, 0.94f);
        titleText.setMaxWidth(V.dp(V.still(500)));
        titleText.setShadowLayer(V.dpf(12), 0, V.dpf(2.5f), 0xBF000000);
        info.addView(titleText, lpm(U.WRAP, U.WRAP, 0, 6, 0, 0));

        meta = V.text(this, "", 12.5f, 500, U.alpha(V.TEXT, 0.86f));
        meta.setShadowLayer(V.dpf(8), 0, V.dpf(1.5f), 0xB3000000);
        info.addView(meta, lpm(U.WRAP, U.WRAP, 0, 8, 0, 0));

        FrameLayout.LayoutParams ip = U.flp(U.WRAP, V.dp(V.still(TOP_H - 72)), Gravity.TOP | Gravity.START);
        ip.leftMargin = V.px(EDGE);
        ip.topMargin = V.dp(V.still(62));
        info.setGravity(Gravity.BOTTOM);
        root.addView(info, ip);

        // Rows: their own fixed area below the spotlight
        // (it starts in the gap above them, the first row stays where it was)
        final int fade = V.dp(V.still(FADE));
        // room for a service row's title above its posters; See all has none: each row rests where the first one does
        scroll = new AnchoredScroll(this, V.dp(svc != null ? 30 : 20));
        scroll.setFocusable(false); // only its posters: a menu over it blocks those, and Down went to the list itself
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setVerticalFadingEdgeEnabled(true);
        scroll.setFadingEdgeLength(fade);
        scroll.setOutlineProvider(ViewOutlineProvider.BOUNDS); // nothing of it above its top edge: root lets it draw outside
        scroll.setClipToOutline(true);
        grid = U.col(this);
        grid.setPadding(0, fade + V.dp(6), 0, V.dp(190)); // the last row comes up as far as the others, at Compact too
        scroll.addView(grid, new FrameLayout.LayoutParams(U.MATCH, U.WRAP));
        FrameLayout.LayoutParams sp = U.flp(U.MATCH, U.MATCH, Gravity.TOP);
        sp.topMargin = V.dp(V.still(TOP_H)) - fade; // at Large the rows get the room, with their captions
        root.addView(scroll, sp);

        status = V.dim(V.text(this, Tr.s(R.string.sv_loading, svc != null ? svc.name : listName), 11, 500, V.TEXT), 0.7f);
        FrameLayout.LayoutParams stp = U.flp(U.WRAP, U.WRAP, Gravity.TOP | Gravity.START);
        stp.leftMargin = V.px(EDGE);
        stp.topMargin = V.dp(V.still(TOP_H + 20));
        root.addView(status, stp);

        details = new DetailsSheet(this, root, false, () -> {
            if (lastFocusedCard != null) lastFocusedCard.post(lastFocusedCard::requestFocus);
        });
        glassMenu = new GlassMenu(this, root);

        setContentView(root);
        V.unclipAll(grid);

        if (svc == null) { // See all: the list's name, then its saved titles at once, then the add-on's pages
            kicker.setText(Tr.s(R.string.hm_from_addon, listFrom));
            titleText.setText(listName);
            loadList();
            return;
        }
        // Start on the service's own backdrop and logo
        kicker.setText(Tr.s(R.string.sv_streaming_on, U.playerLabel(this, U.playerPkg(this))));
        titleText.setText(svc.name);
        Img.load(this, svc.hero, HomeActivity.WALL_W, bm -> { if (bm != null && shown < 0) showBack(bm); });
        if (svc.logo != null) Img.load(this, svc.logo, V.dp(340), bm -> {
            if (bm != null && shown < 0) { titleLogo.setImageBitmap(bm); titleLogo.setVisibility(View.VISIBLE); titleText.setVisibility(View.GONE); }
        });
        Streaming.load(this, svc.key, rs -> {
            List<Nuvio.Item> list = new ArrayList<>();
            for (Streaming.Row r : rs) list.addAll(r.items);
            items = list;
            rows = rs;
            if (list.isEmpty()) {
                status.setText(Tr.s(R.string.sv_load_failed, svc.name));
                return;
            }
            status.setVisibility(View.GONE);
            String fb = Streaming.fallbackRegion(svc.key);
            String noKey = Streaming.regionNeedsKey(this);
            if (!TextUtils.isEmpty(fb)) badgeSub.setText(Tr.s(R.string.sv_catalog, fb));
            else if (noKey != null) badgeSub.setText(Tr.s(R.string.sv_key_needed, noKey));
            buildGrid();
        });
    }

    @Override public void onBackPressed() {
        if (glassMenu != null && glassMenu.handleBack()) return;
        if (details != null && details.handleBack()) return;
        super.onBackPressed();
    }

    @Override protected void onStop() {
        super.onStop();
        if (wall != null) wall.pause();
    }

    @Override protected void onStart() {
        super.onStart();
        if (wall != null) {
            wall.setTone(V.eveningNow(this) ? 1f : 0f);
            wall.resume();
        }
        closeOnProfileChange(); // back from a film: switched meanwhile
    }

    @Override protected void onResume() {
        super.onResume();
        NightDim.apply(this, U.prefs(this).getBoolean(U.P_REDUCED_MOTION, false)); // Home's Night dim, on this window too (1.9.1)
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        if (listKey != null) U.prefs(this).unregisterOnSharedPreferenceChangeListener(profileWatch);
    }

    /** See all: any change to Home's settings may be another profile or a restore; only those close it. */
    private final SharedPreferences.OnSharedPreferenceChangeListener profileWatch = (p, key) -> closeOnProfileChange();

    private void closeOnProfileChange() {
        if (listKey == null || isFinishing()) return;
        if (Profiles.revision(this) != openedProfileRev || Backup.restoreGeneration() != openedRestoreGen) finish();
    }

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level >= TRIM_MEMORY_UI_HIDDEN) Img.clear();
    }

    private LinearLayout.LayoutParams lpm(int w, int h, float l, float t, float r, float b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(V.dp(l), V.dp(t), V.dp(r), V.dp(b));
        return p;
    }

    // ------------------------------------------------------------------ rows

    private void buildGrid() {
        grid.removeAllViews();
        View f = null;
        int base = 0;
        for (Streaming.Row r : rows) {
            List<Integer> idx = new ArrayList<>();
            for (int k = 0; k < r.items.size(); k++) idx.add(base + k);
            base += r.items.size();
            View first = section(r.title, idx);
            if (f == null) f = first;
        }
        V.unclip(grid);
        if (f != null) { final View ff = f; ff.post(ff::requestFocus); }
    }

    private View section(String title, List<Integer> idx) {
        if (idx.isEmpty()) return null;
        TextView h = V.text(this, title, 12, 700, V.TEXT);
        h.setShadowLayer(V.dpf(8), 0, V.dpf(1.5f), 0xB3000000);
        LinearLayout.LayoutParams hp = lpm(U.WRAP, U.WRAP, 0, grid.getChildCount() == 0 ? 0 : 12, 0, 0);
        hp.leftMargin = V.px(EDGE);
        grid.addView(h, hp);

        LinearLayout row = newRow();
        View first = null, last = null;
        for (int k = 0; k < idx.size(); k++) {
            View card = addPoster(row, idx.get(k), k == idx.size() - 1);
            if (first == null) first = card;
            last = card;
        }
        if (first != null) {
            first.setId(View.generateViewId());
            first.setNextFocusLeftId(first.getId());
        }
        if (last != null) {
            if (last != first) last.setId(View.generateViewId());
            last.setNextFocusRightId(last.getId());
        }
        return first;
    }

    /** A row of posters at the bottom of the page: a service's titled one, or a row of the See all grid. */
    private LinearLayout newRow() {
        HorizontalScrollView hs = new HomeActivity.AnchoredRow(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setHorizontalFadingEdgeEnabled(true);
        hs.setFadingEdgeLength(V.dp(24));
        hs.setFocusable(false);
        hs.setClipToPadding(false);
        LinearLayout row = U.row(this);
        row.setGravity(Gravity.TOP); // posters in one line, also where a caption has no year
        row.setPadding(V.px(EDGE), V.dp(14), V.px(EDGE), V.dp(14));
        row.setClipChildren(false);
        row.setClipToPadding(false);
        hs.addView(row);
        grid.addView(hs, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
        return row;
    }

    /** Title {@code i} as a poster at the end of {@code row} (with its caption); the poster, which takes focus. */
    private View addPoster(LinearLayout row, final int i, boolean lastInRow) {
        final int lblMode = U.prefs(this).getInt(U.P_POSTER_LABELS, 1);
        int ph = V.dp(130), pw = Math.round(ph * 2f / 3f), pad = V.dp(3);
        final Nuvio.Item it = items.get(i);
        final LinearLayout captionBox = lblMode == 0 ? null : buildPosterCaption(it, pw + pad * 2, lblMode);
        final View card = posterCard(it, pw, ph, captionBox, lblMode, () -> {
            pending = i;
            U.MAIN.removeCallbacks(showPending);
            U.MAIN.postDelayed(showPending, 180);
            if (pager != null) gridFocus(i); // See all: its posters' pictures, and the next page near the end
        });
        card.setOnClickListener(v -> {
            lastFocusedCard = card;
            details.show(it);
        });
        card.setOnLongClickListener(v -> {
            lastFocusedCard = card;
            final boolean saved = Watchlist.contains(this, it);
            final List<String> players = U.installedPlayerPkgs(this);
            final String openLbl = Tr.s(R.string.open_in, U.playerLabel(this, U.playerPkg(this)));
            final boolean multi = players.size() > 1;
            String[] opts = multi
                    ? new String[] {Tr.s(R.string.details), openLbl, Tr.s(R.string.open_with), saved ? Tr.s(R.string.wl_remove) : Tr.s(R.string.wl_add)}
                    : new String[] {Tr.s(R.string.details), openLbl, saved ? Tr.s(R.string.wl_remove) : Tr.s(R.string.wl_add)};
            glassMenu.show(it.title, opts, which -> {
                if (which == 0) details.show(it);
                else if (which == 1) Streaming.open(this, it);
                else if (multi && which == 2) {
                    String[] pLabels = new String[players.size()];
                    for (int pi = 0; pi < players.size(); pi++) pLabels[pi] = U.playerLabel(this, players.get(pi));
                    glassMenu.show(Tr.s(R.string.open_with), pLabels, pi -> Streaming.openIn(this, it, players.get(pi)));
                } else if (saved) {
                    Watchlist.remove(this, it, null); // as the menu said
                } else {
                    Watchlist.add(this, it, null);
                }
            });
            return true;
        });
        if (captionBox == null) {
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(pw + pad * 2, ph + pad * 2);
            cp.rightMargin = lastInRow ? 0 : V.dp(7);
            row.addView(card, cp);
        } else {
            LinearLayout col = U.col(this);
            col.setClipChildren(false);
            col.setClipToPadding(false);
            col.addView(card, new LinearLayout.LayoutParams(pw + pad * 2, ph + pad * 2));
            col.addView(captionBox, lpm(pw + pad * 2, U.WRAP, 0, 4, 0, 0));
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(U.WRAP, U.WRAP);
            cp.rightMargin = lastInRow ? 0 : V.dp(7);
            row.addView(col, cp);
        }
        return card;
    }

    private LinearLayout buildPosterCaption(Nuvio.Item it, int widthPx, int lblMode) {
        LinearLayout cap = U.col(this);
        cap.setPadding(V.dp(3), 0, V.dp(3), 0);
        cap.setAlpha(lblMode == 2 ? 0.88f : 0f);
        TextView title = V.text(this, it.title == null ? "" : it.title, 10, 600, V.TEXT);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setShadowLayer(V.dpf(6), 0, V.dpf(1), 0xCC000000);
        cap.addView(title, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
        if (!TextUtils.isEmpty(it.year)) {
            TextView yr = V.text(this, it.year, 8.5f, 400, U.alpha(V.TEXT, 0.65f));
            yr.setSingleLine(true);
            yr.setShadowLayer(V.dpf(5), 0, V.dpf(1), 0xCC000000);
            cap.addView(yr, lpm(U.MATCH, U.WRAP, 0, 1, 0, 0));
        }
        return cap;
    }

    /** Tall poster card with concentric outer white focus ring (zero clipping). */
    private View posterCard(Nuvio.Item it, int w, int h, final View captionBox, final int lblMode, Runnable onFocus) {
        final FrameLayout wrap = new FrameLayout(this);
        wrap.setFocusable(true);
        wrap.setFocusableInTouchMode(true);
        wrap.setClipChildren(false);
        wrap.setClipToPadding(false);

        final FrameLayout card = new FrameLayout(this);
        card.setBackground(V.shape(0xFF161922, 10, 0));
        V.round(card, 10);
        final ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        card.addView(iv, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        final TextView t = V.text(this, it.title, 10, 600, U.alpha(V.TEXT, 0.85f));
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(3);
        card.addView(t, U.flp(U.MATCH, U.WRAP, Gravity.CENTER, 6, 0, 6, 0));
        String art = it.posterTall != null ? it.posterTall : it.cardArt();
        if (pager != null) posters.add(new Poster(iv, t, art, w)); // See all: its picture once its row comes into view
        else Img.load(this, art, w, b -> { if (b != null) { iv.setImageBitmap(b); t.setVisibility(View.GONE); } });
        wrap.addView(card, new FrameLayout.LayoutParams(w, h, Gravity.CENTER));

        final View ring = new View(this);
        GradientDrawable rg = V.shape(0, 13, 0);
        rg.setStroke(V.dp(1.5f), V.FOCUS);
        ring.setBackground(rg);
        ring.setAlpha(0f);
        wrap.addView(ring, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        wrap.setContentDescription(it.title);
        wrap.setOnFocusChangeListener((v, has) -> {
            v.animate().scaleX(has ? 1.07f : 1f).scaleY(has ? 1.07f : 1f).setDuration(V.FOCUS_MS)
                    .setInterpolator(new DecelerateInterpolator()).start();
            ring.animate().alpha(has ? 1f : 0f).setDuration(V.FOCUS_MS).start();
            if (captionBox != null) {
                float targetAlpha = has ? 1f : (lblMode == 2 ? 0.84f : 0f);
                captionBox.animate().alpha(targetAlpha).setDuration(150).start();
            }
            if (has) onFocus.run();
        });
        return wrap;
    }

    // ------------------------------------------------------------------ See all (1.9.1): an add-on list as a grid

    /** A poster of the grid, and whether its picture is wanted now. */
    private static final class Poster {
        final ImageView iv;
        final TextView name;
        final String art;
        final int w;
        boolean on;

        Poster(ImageView iv, TextView name, String art, int w) {
            this.iv = iv;
            this.name = name;
            this.art = art;
            this.w = w;
        }
    }

    /** The list's saved titles at once (read off the main thread), then the add-on's pages as the highlight nears the end. */
    private void loadList() {
        final Context app = getApplicationContext();
        U.IO.execute(() -> {
            final Addons.HomeList h = Addons.homeList(app, listKey);
            final JSONArray saved = h == null ? new JSONArray() : Addons.savedMetas(app, h);
            final List<Nuvio.Item> its = new ArrayList<>();
            final List<String> keys = new ArrayList<>();
            titles(saved, h, its, keys);
            U.MAIN.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (h == null) { // its add-on is gone (removed meanwhile): nothing to show or ask
                    status.setText(Tr.s(R.string.sv_load_failed, listName));
                    return;
                }
                list = h;
                pager = new SeeAll(h.catalog.skip);
                for (int k : pager.start(keys, saved.length())) items.add(its.get(k));
                gridAppend(0);
                more(); // at once when the saved titles fill less than the rows it looks ahead (or none at all)
            });
        });
    }

    /** What an add-on sent as the grid's titles: those it can show, and their keys (null for one it can't). */
    private static void titles(JSONArray a, Addons.HomeList h, List<Nuvio.Item> its, List<String> keys) {
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            Nuvio.Item it = h == null ? null : Addons.shelfItem(o, h);
            its.add(it);
            // the add-on's own id from what it sent: the title itself keeps only an IMDb or TMDB one
            keys.add(it == null ? null : SeeAll.key(it.imdbId, o.optString("type", h.catalog.type), o.optString("id", ""), it.title));
        }
    }

    /** Puts the titles from {@code from} on in the grid, six to a row: a short last row is filled up first. */
    private void gridAppend(int from) {
        for (int i = from; i < items.size(); i++) {
            boolean fresh = gridRow == null || gridRow.getChildCount() >= SeeAll.ACROSS;
            if (fresh) gridRow = newRow();
            View card = addPoster(gridRow, i, false); // no row scrolls: a margin after the sixth changes nothing
            card.setId(View.generateViewId());
            // a row's ends keep the highlight, as on a service's rows: Left on its first, Right on its last
            if (fresh) card.setNextFocusLeftId(card.getId());
            else gridCards.get(i - 1).setNextFocusRightId(View.NO_ID);
            card.setNextFocusRightId(card.getId());
            gridCards.add(card);
        }
        V.unclip(grid);
        if (from == 0 && !gridCards.isEmpty()) {
            status.setVisibility(View.GONE);
            final View first = gridCards.get(0);
            first.post(first::requestFocus);
        }
    }

    /** The highlight is on title {@code i}: the pictures of the rows around it, and the next page near the end. */
    private void gridFocus(int i) {
        focusAt = i;
        gridPictures(SeeAll.row(i));
        more();
    }

    /** Pictures for the rows on screen and just below; those far away are let go (memory) and come back on the way back. */
    private void gridPictures(int focusRow) {
        for (int i = 0; i < posters.size(); i++) {
            final Poster p = posters.get(i);
            int row = SeeAll.row(i);
            if (!p.on && SeeAll.load(row, focusRow)) {
                p.on = true;
                Img.load(this, p.art, p.w, Img.Lane.SHOWN, this, p.iv, b -> {
                    if (b == null || !p.on) return;
                    p.iv.setImageBitmap(b);
                    p.name.setVisibility(View.GONE);
                });
            } else if (p.on && SeeAll.drop(row, focusRow)) {
                p.on = false;
                Img.forget(p.iv);
                p.iv.setImageDrawable(null);
                p.name.setVisibility(View.VISIBLE);
            }
        }
    }

    /** Asks the add-on for the next page when it's time ({@link SeeAll#due}): one at a time, off the main thread. */
    private void more() {
        if (pager == null || list == null || !pager.due(focusAt)) return;
        final int skip = pager.ask();
        final Addons.HomeList h = list;
        U.IO.execute(() -> {
            JSONArray a = null;
            try {
                a = Stremio.catalogPage(h.base, h.catalog, null, skip);
            } catch (Throwable ignored) {} // no internet, the add-on down or its answer unreadable: said at the end
            final JSONArray page = a;
            final List<Nuvio.Item> its = new ArrayList<>();
            final List<String> keys = new ArrayList<>();
            if (page != null) titles(page, h, its, keys);
            U.MAIN.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (page == null) {
                    pager.failed();
                } else {
                    int from = items.size();
                    for (int k : pager.got(keys, page.length())) items.add(its.get(k));
                    gridAppend(from);
                    gridPictures(SeeAll.row(focusAt));
                }
                // an error, or the end with nothing at all to show (no saved copy, an empty answer): never "Loading" for good
                if (pager.failedToLoad() || (pager.done() && items.isEmpty())) sayFailed();
                more(); // a short page may leave the highlight near the end still
            });
        });
    }

    /** Stopped on an error: what's shown stays, with a quiet line at the end; with nothing at all, the line at the top. */
    private void sayFailed() {
        if (items.isEmpty()) {
            status.setText(Tr.s(R.string.sv_load_failed, listName));
            status.setVisibility(View.VISIBLE);
            return;
        }
        if (gridEnd != null) return;
        gridEnd = V.dim(V.text(this, Tr.s(R.string.sa_more_failed, listFrom), 11, 500, V.TEXT), 0.7f);
        LinearLayout.LayoutParams p = lpm(U.WRAP, U.WRAP, 0, 4, 0, 0);
        p.leftMargin = V.px(EDGE);
        grid.addView(gridEnd, p);
    }

    // ------------------------------------------------------------------ spotlight

    private void show(final int i) {
        if (i < 0 || i >= items.size() || i == shown) return;
        shown = i;
        final Nuvio.Item it = items.get(i);
        kicker.setText("series".equals(it.type) ? Tr.s(R.string.one_series) : Tr.s(R.string.film));
        int tLen = it.title == null ? 0 : it.title.length();
        titleText.setTextSize(TypedValue.COMPLEX_UNIT_PX, V.dpf(V.still(tLen > 28 ? 30f : 38f)));
        titleText.setText(it.title);
        titleText.setVisibility(View.VISIBLE);
        titleLogo.setVisibility(View.GONE);
        titleLogo.setImageDrawable(null);

        final Img.Cb logoCb = bm -> {
            if (shown != i || bm == null) return;
            titleLogo.setImageBitmap(bm);
            titleLogo.setVisibility(View.VISIBLE);
            titleText.setVisibility(View.GONE);
        };
        if (!TextUtils.isEmpty(it.logo)) {
            Img.load(this, it.logo, V.dp(380), logoCb);
        } else if (it.tmdbId > 0) {
            final Context app = getApplicationContext();
            U.IO.execute(() -> {
                String l = Streaming.tmdbLogo(app, it);
                if (l != null) U.MAIN.post(() -> { it.logo = l; Img.load(this, l, V.dp(380), logoCb); });
            });
        }
        // Prefetch next item's logo
        if (i + 1 < items.size()) {
            final Nuvio.Item nx = items.get(i + 1);
            if (TextUtils.isEmpty(nx.logo) && nx.tmdbId > 0) {
                final Context app = getApplicationContext();
                U.IO.execute(() -> {
                    String l = Streaming.tmdbLogo(app, nx);
                    if (l != null) nx.logo = l;
                });
            }
        }

        String m = it.meta();
        meta.setText(TextUtils.isEmpty(m) ? "" : m);
        U.gone(meta, TextUtils.isEmpty(m));
        info.setAlpha(0.35f);
        info.animate().alpha(1f).setDuration(240).setInterpolator(new DecelerateInterpolator()).withLayer().start();
        final String art = Img.sized(it.art(), HomeActivity.tmdbWallSize());
        final Img.Cb own = bm -> {
            if (shown != i) return;
            if (bm != null) { showBack(bm); return; }
            // no picture for this title (or it didn't load): the service's own, never the last title's (See all: none)
            Img.load(this, svc != null ? svc.hero : null, HomeActivity.WALL_W, hb -> {
                if (shown != i) return;
                if (hb != null) showBack(hb);
                else { // the plain backdrop, and no colour: an older title's, still on its way, never lands on it (Codex)
                    if (wall != null) wall.release();
                    showColour(null, ++colourTurn);
                }
            });
        };
        // a wide picture where the title only has its portrait poster, as on Home (HomeActivity.heroArt); else its own
        final String wide = Img.sized(Addons.wideBackdrop(it), HomeActivity.tmdbWallSize());
        if (wide == null || wide.equals(art)) {
            Img.load(this, art, HomeActivity.WALL_W, own);
            return;
        }
        final long now = SystemClock.elapsedRealtime();
        final boolean ask = wideFailures.retry(wide, now); // one that wasn't there isn't asked for again right away
        Img.load(this, wide, HomeActivity.WALL_W, Img.Lane.SHOWN, null, null, ask, bm -> {
            if (ask || bm != null) wideFailures.record(wide, now, bm != null);
            if (shown != i) return;
            if (bm != null) showBack(bm);
            else Img.load(this, art, HomeActivity.WALL_W, own);
        });
    }

    private final HomeActivity.BackdropFailures wideFailures = new HomeActivity.BackdropFailures();

    private void showBack(final Bitmap bm) {
        if (wall != null) {
            wall.show(bm);
            if (root.getBackground() != null) root.setBackground(null);
        }
        final int turn = ++colourTurn; // an older title's colour, worked out later, never wins
        // Colours from artwork off: the page stays neutral, as Home does
        if (!U.prefs(this).getBoolean("art_colours", true)) { showColour(null, turn); return; }
        final Bitmap sample = bm;
        U.ART.execute(() -> {
            final Integer c = ArtColor.extract(sample);
            U.MAIN.post(() -> showColour(c, turn));
        });
    }

    private int colourTurn;

    private void showColour(Integer c, int turn) {
        if (turn != colourTurn || isDestroyed()) return;
        if (shade != null) shade.set(V.BG, c != null ? ArtColor.asGlow(c) : null);
        if (kicker != null) kicker.setTextColor(c != null ? ArtColor.asAccent(c) : V.accent());
    }

    /** Vertical scroller that keeps the focused row's title at the top of the rows area. */
    static final class AnchoredScroll extends ScrollView {
        private final int above;
        AnchoredScroll(Context c, int above) { super(c); this.above = above; }
        @Override public boolean arrowScroll(int direction) {
            if ((direction == FOCUS_DOWN || direction == FOCUS_UP)
                    && android.view.FocusFinder.getInstance().findNextFocus(this, findFocus(), direction) == null) {
                return false;
            }
            return super.arrowScroll(direction);
        }
        @Override protected int computeScrollDeltaToGetChildRectOnScreen(Rect r) {
            if (getChildCount() == 0) return 0;
            int max = Math.max(0, getChildAt(0).getHeight() - getHeight());
            int target = Math.max(0, Math.min(max, r.top - getVerticalFadingEdgeLength() - above));
            return target - getScrollY();
        }
        /** Only the top fades: the rows run off the bottom of the screen as they are. */
        @Override protected float getBottomFadingEdgeStrength() { return 0f; }
    }
}
