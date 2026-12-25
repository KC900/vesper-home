package com.vesper.home;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.SparseIntArray;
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
 * a grid of posters, as many across as fit, page by page (the paging is {@link SeeAll}). Since 1.9.2 a service's own rows end in
 * See all too, and open here the same way ({@link #EXTRA_ROW}).
 *
 * <p>A folder of your Nuvio collections (1.9.2, GitHub #21; {@link #EXTRA_FOLDER}): the same page, with a row for each
 * of the folder's lists, from your own add-ons ({@link Folders}).
 */
public class ServiceActivity extends Activity {
    private static final float TOP_H = 264;
    /** Your Screen edge margin, as on Home (1.9.2; it was 48 here whatever you chose). */
    private float EDGE = 64;
    /** The gap between the title block and the rows: rows going up fade out in it, and are gone under the title (1.9.1). */
    private static final float FADE = 10;
    /** See all: the add-on list's key (Addons.HomeList.key), its name and its add-on's name, from Home. */
    static final String EXTRA_LIST = "list", EXTRA_NAME = "list_name", EXTRA_FROM = "list_from";
    /** See all of one row of a service (1.9.2): Streaming.Row.id, next to the service and the row's name. */
    static final String EXTRA_ROW = "row";
    /** A folder of your collections (1.9.2): its Folders.Folder.key. With {@link #EXTRA_LIST}: See all of that list of it. */
    static final String EXTRA_FOLDER = "folder";
    /** A folder's lists have lanes of their own: twenty from a slow add-on in U.IO would keep Home and Details waiting. */
    private static final java.util.concurrent.ThreadPoolExecutor ASK = new java.util.concurrent.ThreadPoolExecutor(4, 4,
            30, java.util.concurrent.TimeUnit.SECONDS, new java.util.concurrent.LinkedBlockingQueue<>());
    static { ASK.allowCoreThreadTimeOut(true); }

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
    private AnchoredScroll scroll;
    private DetailsSheet details;
    private GlassMenu glassMenu;
    private View lastFocusedCard;
    private List<Nuvio.Item> items = new ArrayList<>();
    private List<Streaming.Row> rows = new ArrayList<>();
    private int shown = -1, pending = -1;
    private final Runnable showPending = () -> { if (pending >= 0) show(pending); };

    // See all (1.9.1): the add-on list, once read; its paging; the grid's posters, their pictures, its last row
    private String listKey, listName, listFrom, rowId;
    private Addons.HomeList list;
    private Streaming.Row row;
    private SeeAll pager;
    private Folders.Folder folder;
    private final List<View> gridCards = new ArrayList<>();
    private final List<Poster> posters = new ArrayList<>();
    private LinearLayout gridRow;
    private TextView gridEnd;
    private int focusAt = -1, openedProfileRev, openedRestoreGen;
    /** The column Up and Down stay in, also back up from a short last row: that of the last title you chose otherwise. */
    private int gridCol;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        U.init(this);
        V.init(this);
        EDGE = V.edge(this);
        svc = Streaming.find(getIntent().getStringExtra("service"));
        listKey = getIntent().getStringExtra(EXTRA_LIST);
        if (listKey != null) { // See all: an add-on list, not a service
            svc = null;
            listName = getIntent().getStringExtra(EXTRA_NAME);
            listFrom = getIntent().getStringExtra(EXTRA_FROM);
            if (listName == null) listName = "";
            if (listFrom == null) listFrom = "";
        } else if (svc != null) { // or a row of this service (1.9.2)
            rowId = getIntent().getStringExtra(EXTRA_ROW);
            listName = getIntent().getStringExtra(EXTRA_NAME);
            listFrom = svc.name;
            if (listName == null) listName = "";
        }
        final boolean seeAll = listKey != null || rowId != null;
        folder = Folders.folder(this, getIntent().getStringExtra(EXTRA_FOLDER));
        if (folder != null && !seeAll) {
            svc = null;
            listName = folder.title;
            listFrom = Folders.shelfOf(this, folder);
        }
        if (svc == null && listKey == null && folder == null) { // none of these: nothing to show
            finish();
            return;
        }
        if (seeAll) { // another profile, or a restore, while it's open: it closes (Home shows the new one)
            openedProfileRev = Profiles.revision(this);
            openedRestoreGen = Backup.restoreGeneration();
            U.prefs(this).registerOnSharedPreferenceChangeListener(profileWatch);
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

        final String pageName = svc == null || seeAll ? listName : svc.name;
        TextView svcName = V.text(this, pageName, 11.5f, 700, V.TEXT);
        svcName.setShadowLayer(V.dpf(4), 0, V.dpf(1), 0x80000000);
        badge.addView(svcName, lpm(U.WRAP, U.WRAP, 9, 0, 0, 0));

        View sep = new View(this);
        sep.setBackgroundColor(0x3DFFFFFF);
        badge.addView(sep, lpm(Math.max(1, V.dp(1)), V.dp(11), 9, 0, 9, 0));

        final TextView badgeSub = V.caps(this, rowId != null || folder != null ? listFrom : svc != null ? Tr.s(R.string.sv_on, U.playerLabel(this, U.playerPkg(this)))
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
        scroll = new AnchoredScroll(this, V.dp(seeAll ? 20 : 30));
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

        status = V.dim(V.text(this, Tr.s(R.string.sv_loading, pageName), 11, 500, V.TEXT), 0.7f);
        FrameLayout.LayoutParams stp = U.flp(U.WRAP, U.WRAP, Gravity.TOP | Gravity.START);
        stp.leftMargin = V.px(EDGE);
        stp.topMargin = V.dp(V.still(TOP_H + 20));
        root.addView(status, stp);

        details = new DetailsSheet(this, root, false, () -> {
            if (lastFocusedCard != null) lastFocusedCard.post(lastFocusedCard::requestFocus);
        });
        glassMenu = new GlassMenu(this, root);
        glassMenu.near = new GlassMenu.Near() { // next to what you hold (1.9.2)
            @Override public boolean now() { return true; }
            @Override public float corner(View item) { return V.dpf(13); }
            @Override public float ring() { return V.dpf(1.5f); }
            @Override public int pad(View item) { return 0; }
        };

        setContentView(root);
        V.unclipAll(grid);

        if (folder != null && !seeAll) { // its own picture and name, then its lists one below the other
            kicker.setText(listFrom);
            titleText.setText(listName);
            if (folder.back != null) Img.load(this, folder.back, HomeActivity.WALL_W, bm -> { if (bm != null && shown < 0) showBack(bm); });
            loadFolder();
            return;
        }
        if (svc == null) { // See all: the list's name, then its saved titles at once, then the add-on's pages
            kicker.setText(folder != null ? listFrom : Tr.s(R.string.hm_from_addon, listFrom));
            titleText.setText(listName);
            loadList();
            return;
        }
        // Start on the service's own backdrop and logo
        Img.load(this, svc.hero, HomeActivity.WALL_W, bm -> { if (bm != null && shown < 0) showBack(bm); });
        if (rowId != null) { // See all of one row: its name and the service's, then the titles
            kicker.setText(svc.name);
            titleText.setText(listName);
            loadRow();
            return;
        }
        kicker.setText(Tr.s(R.string.sv_streaming_on, U.playerLabel(this, U.playerPkg(this))));
        titleText.setText(svc.name);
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
        Streaming.dropOpening(); // Back while a film is looked up: it stays here (1.9.2)
        if (glassMenu != null && glassMenu.handleBack()) return;
        if (details != null && details.handleBack()) return;
        super.onBackPressed();
    }

    @Override protected void onPause() {
        super.onPause();
        Streaming.dropOpening();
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
        if (listKey != null || rowId != null) U.prefs(this).unregisterOnSharedPreferenceChangeListener(profileWatch);
        U.MAIN.removeCallbacks(showPending);
        Img.cancel(this); // See all's posters still on their way
        shown = Integer.MAX_VALUE; // a backdrop or logo still on its way finds no title to go with
        if (wall != null) wall.release();
    }

    /** See all: any change to Home's settings may be another profile or a restore; only those close it. */
    private final SharedPreferences.OnSharedPreferenceChangeListener profileWatch = (p, key) -> closeOnProfileChange();

    private void closeOnProfileChange() {
        if (listKey == null && rowId == null || isFinishing()) return;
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
            View first = section(r, idx);
            if (f == null) f = first;
        }
        V.unclip(grid);
        if (f != null) { final View ff = f; ff.post(ff::requestFocus); }
    }

    private View section(Streaming.Row r, List<Integer> idx) {
        if (idx.isEmpty()) return null;
        TextView h = V.text(this, r.title, 12, 700, V.TEXT);
        h.setShadowLayer(V.dpf(8), 0, V.dpf(1.5f), 0xB3000000);
        LinearLayout.LayoutParams hp = lpm(U.WRAP, U.WRAP, 0, grid.getChildCount() == 0 ? 0 : 12, 0, 0);
        hp.leftMargin = V.px(EDGE);
        grid.addView(h, hp);

        LinearLayout row = newRow();
        View first = null, last = null;
        for (int k = 0; k < idx.size(); k++) {
            View card = addPoster(row, idx.get(k), r.id == null && k == idx.size() - 1);
            if (first == null) first = card;
            last = card;
        }
        if (r.id != null) last = addSeeAll(row, r);
        if (first != null) {
            first.setId(View.generateViewId());
            first.setNextFocusLeftId(first.getId());
        }
        if (folder != null) folderRows++;
        if (last != null) {
            if (last != first) last.setId(View.generateViewId());
            last.setNextFocusRightId(last.getId());
        }
        return first;
    }

    /**
     * See all, at the end of a row TMDB has more of (1.9.2, GitHub #10): a poster's size, Home's drawing and words. OK
     * opens the row as a page of posters; Back comes back here. The Intent says which row, never its address (the key).
     */
    private View addSeeAll(LinearLayout row, final Streaming.Row r) {
        int ph = V.dp(130), pw = Math.round(ph * 2f / 3f), pad = V.dp(3);
        final int at = folderRows, end = r.items.size();
        View card = framed(HomeActivity.seeAllFace(this, 10), pw, ph, Tr.s(R.string.hm_see_all) + ", " + r.title, null, 0, () -> {
            if (folder != null) folderFocus(at, end);
        });
        card.setOnClickListener(v -> startActivity(folder != null
                ? new Intent(this, ServiceActivity.class).putExtra(EXTRA_FOLDER, folder.key).putExtra(EXTRA_LIST, r.id)
                        .putExtra(EXTRA_NAME, r.title).putExtra(EXTRA_FROM, folder.title)
                : new Intent(this, ServiceActivity.class).putExtra("service", svc.key)
                        .putExtra(EXTRA_ROW, r.id).putExtra(EXTRA_NAME, r.title)));
        row.addView(card, new LinearLayout.LayoutParams(pw + pad * 2, ph + pad * 2));
        return card;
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
        final View card = posterCard(it, row.getChildCount(), pw, ph, captionBox, lblMode, () -> {
            pending = i;
            U.MAIN.removeCallbacks(showPending);
            U.MAIN.postDelayed(showPending, 180);
            if (pager != null) gridFocus(i); // See all: its posters' pictures, and the next page near the end
            else if (folder != null) folderFocus(posters.get(i).row, posters.get(i).col);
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
    private View posterCard(Nuvio.Item it, int col, int w, int h, final View captionBox, final int lblMode, Runnable onFocus) {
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
        // See all, or a folder with many lists: its picture once its row comes into view
        if (pager != null || folder != null) posters.add(new Poster(iv, t, art, w, pager != null ? pager.row(posters.size()) : folderRows, col));
        else Img.load(this, art, w, b -> { if (b != null) { iv.setImageBitmap(b); t.setVisibility(View.GONE); } });
        return framed(card, w, h, it.title, captionBox, lblMode, onFocus);
    }

    /** {@code card} with its ring, its zoom and its caption while it's highlighted: a poster, or See all. */
    private View framed(View card, int w, int h, String says, final View captionBox, final int lblMode, Runnable onFocus) {
        final FrameLayout wrap = new FrameLayout(this);
        wrap.setFocusable(true);
        wrap.setFocusableInTouchMode(true);
        wrap.setClipChildren(false);
        wrap.setClipToPadding(false);
        wrap.addView(card, new FrameLayout.LayoutParams(w, h, Gravity.CENTER));

        final View ring = new View(this);
        GradientDrawable rg = V.shape(0, 13, 0);
        rg.setStroke(V.dp(1.5f), V.FOCUS);
        ring.setBackground(rg);
        ring.setAlpha(0f);
        wrap.addView(ring, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        wrap.setContentDescription(says);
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

    // ------------------------------------------------------------------ See all (1.9.1): an add-on list, or a service's row, as a grid

    /** A poster of the grid, and whether its picture is wanted now. */
    private static final class Poster {
        final ImageView iv;
        final TextView name;
        final String art;
        final int w, row, col;
        /** Its picture is asked for, and the answer is in. */
        boolean on, in;

        Poster(ImageView iv, TextView name, String art, int w, int row, int col) {
            this.iv = iv;
            this.name = name;
            this.art = art;
            this.w = w;
            this.row = row;
            this.col = col;
        }
    }

    /** The rows of the folder on screen so far, and what each of its lists came to (null: still on its way). */
    private int folderRows, folderLeft;
    /** Its row with the highlight. Not the title at the top: that one follows a moment later. */
    private int folderAt;
    /** Where the highlight is, or last was, on each of its rows. */
    private final SparseIntArray folderCol = new SparseIntArray();
    private Streaming.Row[] folderGot;
    private static final Streaming.Row DRAWN = new Streaming.Row("", new ArrayList<>());
    /** So long the lists wait for a slow one before them; from then on it comes in below. */
    private static final int FOLDER_WAIT_MS = 3000;
    private boolean folderLate;
    private boolean folderFailed;
    /** The add-ons its lists need that aren't in Vesper, as the file calls them. */
    private final java.util.Set<String> folderMissing = new java.util.LinkedHashSet<>();

    /**
     * A folder of your collections (1.9.2): all its lists are asked for at the same time, each from its saved copy when
     * that's fresh (Addons.shelfItems), and come up in the folder's order, so a row never pushes down the one you're on.
     * An add-on that's slow or gone holds the others up for {@link #FOLDER_WAIT_MS} at most. One that hasn't been read
     * on this TV yet (after a restore) is read alongside. Only the lists that may be its own wait for that, until it has
     * answered or can't be read: the next best before then would show other films, and See all wouldn't find them back.
     */
    private void loadFolder() {
        final Context app = getApplicationContext();
        folderGot = new Streaming.Row[folder.lists.size()];
        folderLeft = folderGot.length;
        final List<Integer> wait = new ArrayList<>(); // the lists not asked for yet
        for (int i = 0; i < folderGot.length; i++) wait.add(i);
        U.MAIN.postDelayed(() -> {
            folderLate = true;
            if (isFinishing() || isDestroyed()) return;
            folderCame();
        }, FOLDER_WAIT_MS);
        ASK.execute(() -> {
            final List<Addons.Addon> unread = Folders.unread(app);
            folderAsk(app, wait, unread.isEmpty());
            synchronized (wait) { if (wait.isEmpty()) return; }
            final int[] toRead = {unread.size()};
            for (final Addons.Addon a : unread) ASK.execute(() -> {
                try {
                    if (!isFinishing() && !isDestroyed()) Addons.refreshStale(app, a);
                } catch (Throwable ignored) {}
                final boolean last;
                synchronized (toRead) { last = --toRead[0] == 0; }
                folderAsk(app, wait, last);
            });
        });
    }

    /** Asks for the lists of {@code wait} whose add-on is certain; {@code all}: nothing better comes any more. */
    private void folderAsk(final Context app, final List<Integer> wait, boolean all) {
        synchronized (wait) {
            for (java.util.Iterator<Integer> it = wait.iterator(); it.hasNext(); ) {
                int i = it.next();
                if (!all && !Folders.sure(app, folder.lists.get(i))) continue;
                it.remove();
                loadFolderList(app, folder.lists.get(i), i);
            }
        }
    }

    /** One of the folder's lists, for place {@code at} on its page. */
    private void loadFolderList(final Context app, final Folders.Source list, final int at) {
        ASK.execute(() -> {
            if (isFinishing() || isDestroyed()) return; // you left the folder: the rest isn't asked for any more
            Streaming.Row r = new Streaming.Row("", new ArrayList<>()); // nothing to show, whatever goes wrong
            boolean here = true, came = false;
            try {
                Addons.HomeList h = Folders.list(app, list);
                here = h != null || !Folders.unread(app).isEmpty(); // one that can't be read may be the one: nobody knows
                if (h != null) {
                    List<Nuvio.Item> its = Addons.shelfItems(app, h, true);
                    r = new Streaming.Row(h.name, its, HomeActivity.seeAllOn(h) ? h.key : null, null);
                    came = !its.isEmpty() || h.answered;
                }
            } catch (Throwable ignored) {}
            final Streaming.Row row = r;
            final boolean known = here, failed = here && !came;
            U.MAIN.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (!known) folderMissing.add(list.addon.length() > 40 ? list.addon.substring(0, 39) + "\u2026" : list.addon);
                folderFailed |= failed;
                folderGot[at] = row;
                folderCame();
            });
        });
    }

    private void folderFocus(int row, int col) {
        folderAt = row;
        folderCol.put(row, col);
        gridPictures(row);
    }

    /** The lists that are in, up to the first one still on its way (once it's late: all of them); after the last, what's missing. */
    private void folderCame() {
        for (int i = 0; i < folderGot.length; i++) {
            final Streaming.Row r = folderGot[i];
            if (r == null && !folderLate) return;
            if (r == null || r == DRAWN) continue;
            folderGot[i] = DRAWN;
            folderLeft--;
            List<Integer> idx = new ArrayList<>();
            for (Nuvio.Item it : r.items) {
                idx.add(items.size());
                items.add(it);
            }
            final View first = section(r, idx);
            if (first == null) continue;
            V.unclip(grid);
            if (folderRows == 1) {
                status.setVisibility(View.GONE);
                first.post(first::requestFocus);
            }
            gridPictures(folderAt);
        }
        if (folderLeft > 0) return;
        if (!folderMissing.isEmpty()) sayAtEnd(Tr.n(R.plurals.sv_needs_addons, folderMissing.size(), TextUtils.join(", ", folderMissing),
                PhoneSetup.path(R.string.search_rail_page, R.string.page_backup, R.string.set_backup_phone)));
        else if (items.isEmpty()) sayAtEnd(folderFailed ? Tr.s(R.string.sv_load_failed, listName) : Tr.s(R.string.sv_folder_empty, listName));
    }

    /** The list's saved titles at once (read off the main thread), then the add-on's pages as the highlight nears the end. */
    private void loadList() {
        final Context app = getApplicationContext();
        U.IO.execute(() -> {
            final Addons.HomeList h = folder != null ? Folders.list(app, folder.key, listKey) : Addons.homeList(app, listKey);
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
                pager = new SeeAll(h.catalog.skip, across());
                for (int k : pager.start(keys, saved.length())) items.add(its.get(k));
                gridAppend(0);
                more(); // at once when the saved titles fill less than the rows it looks ahead (or none at all)
            });
        });
    }

    /** A service's row (1.9.2): the titles its page shows, from memory or made again; then TMDB's next pages. */
    private void loadRow() {
        Streaming.load(this, svc.key, rs -> {
            if (isFinishing() || isDestroyed()) return;
            for (Streaming.Row r : rs) if (rowId.equals(r.id)) row = r;
            if (row == null) { // no internet, or the region was changed meanwhile
                sayFailed();
                return;
            }
            pager = new SeeAll(true, across());
            for (int k : pager.start(keys(row.items), SeeAll.TMDB_PAGE)) items.add(row.items.get(k));
            gridAppend(0);
            more();
        });
    }

    private static List<String> keys(List<Nuvio.Item> its) {
        List<String> out = new ArrayList<>();
        for (Nuvio.Item it : its) out.add(SeeAll.key(it.imdbId, it.type, null, it.title));
        return out;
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

    /** As many posters as fit between this TV's margins, at its interface size ({@link #addPoster} has their size). */
    private int across() {
        return SeeAll.across(U.W, V.px(EDGE), Math.round(V.dp(130) * 2f / 3f) + V.dp(3) * 2, V.dp(7));
    }

    /** Puts the titles from {@code from} on in the grid: a short last row is filled up first. */
    private void gridAppend(int from) {
        for (int i = from; i < items.size(); i++) {
            boolean fresh = gridRow == null || gridRow.getChildCount() >= pager.across;
            if (fresh) gridRow = newRow();
            View card = addPoster(gridRow, i, gridRow.getChildCount() == pager.across - 1); // no margin after the last: no row scrolls
            card.setId(View.generateViewId());
            // a row's ends keep the highlight, as on a service's rows: Left on its first, Right on its last
            if (fresh) card.setNextFocusLeftId(card.getId());
            else gridCards.get(i - 1).setNextFocusRightId(View.NO_ID);
            card.setNextFocusRightId(card.getId());
            gridCards.add(card);
            final int at = i;
            card.setOnKeyListener((v, code, e) -> gridKey(at, code, e));
        }
        V.unclip(grid);
        if (from == 0 && !gridCards.isEmpty()) {
            status.setVisibility(View.GONE);
            final View first = gridCards.get(0);
            first.post(first::requestFocus);
        }
    }

    /**
     * Up and Down in the grid stay in their column. Left to Android, the highlight drifted when it caught up with the
     * end of the list: to the last title of a short row and on from there, or to one just added, not in its place yet.
     */
    private boolean gridKey(int i, int code, KeyEvent e) {
        int by = code == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : code == KeyEvent.KEYCODE_DPAD_UP ? -1 : 0;
        if (by == 0) return false;
        int col = gridCol, to = pager.step(i, by, col);
        if (e.getAction() == KeyEvent.ACTION_DOWN && to != i) {
            scroll.go(gridCards.get(to));
            gridCol = col;
        }
        return true;
    }

    /** The highlight is on title {@code i}: the pictures of the rows around it, and the next page near the end. */
    private void gridFocus(int i) {
        focusAt = i;
        gridCol = pager.column(i);
        gridPictures(pager.row(i));
        more();
    }

    /**
     * Pictures for the rows on screen and just below (of a folder's long rows: what's on screen of them, and a little
     * further); those far away are let go (memory) and come back on the way back. One still on its way that you've
     * passed is let go at once: with a slow picture server it would keep what you're looking at waiting.
     */
    private void gridPictures(int focusRow) {
        for (int i = 0; i < posters.size(); i++) {
            final Poster p = posters.get(i);
            final boolean near = SeeAll.load(p.row, focusRow) && (pager != null || SeeAll.along(p.col, folderCol.get(p.row)));
            if (!p.on && near) {
                p.on = true;
                Img.load(this, p.art, p.w, Img.Lane.SHOWN, this, p.iv, b -> {
                    if (!p.on) return;
                    p.in = true;
                    if (b == null) return;
                    p.iv.setImageBitmap(b);
                    p.name.setVisibility(View.GONE);
                });
            } else if (p.on && (!p.in && !near || SeeAll.drop(p.row, focusRow, pager != null ? SeeAll.KEEP_ROWS : SeeAll.KEEP_LISTS))) {
                p.on = p.in = false;
                Img.forget(p.iv);
                p.iv.setImageDrawable(null);
                p.name.setVisibility(View.VISIBLE);
            }
        }
    }

    /** Asks the add-on (or TMDB) for the next page when it's time ({@link SeeAll#due}): one at a time, off the main thread. */
    private void more() {
        if (pager == null || list == null && row == null || !pager.due(focusAt)) return;
        final int skip = pager.ask();
        final Addons.HomeList h = list;
        final Streaming.Row r = row;
        final Context app = getApplicationContext();
        U.IO.execute(() -> {
            JSONArray a = null;
            try {
                a = r != null ? Streaming.nextPage(app, r, skip) : Stremio.catalogPage(h.base, h.catalog, h.genre, skip);
            } catch (Throwable ignored) {} // no internet, the add-on down or its answer unreadable: said at the end
            final JSONArray page = a;
            final List<Nuvio.Item> its = new ArrayList<>();
            final List<String> keys = new ArrayList<>();
            if (page != null && r == null) titles(page, h, its, keys);
            if (page != null && r != null) {
                its.addAll(Streaming.titles(page, r, svc));
                keys.addAll(keys(its));
            }
            U.MAIN.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (page == null) {
                    pager.failed();
                } else {
                    int from = items.size();
                    for (int k : pager.got(keys, r != null ? SeeAll.sent(page.length()) : page.length())) items.add(its.get(k));
                    gridAppend(from);
                    gridPictures(pager.row(focusAt));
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
        sayAtEnd(Tr.s(R.string.sa_more_failed, listFrom));
    }

    /** A quiet line under the last row; with no row at all, at the top. */
    private void sayAtEnd(String line) {
        if (items.isEmpty()) {
            status.setText(line);
            status.setMaxWidth(V.dp(620));
            return;
        }
        if (gridEnd != null) return;
        gridEnd = V.dim(V.text(this, line, 11, 500, V.TEXT), 0.7f);
        LinearLayout.LayoutParams p = lpm(U.WRAP, U.WRAP, 0, 4, 0, 0);
        p.leftMargin = p.rightMargin = V.px(EDGE);
        gridEnd.setMaxWidth(V.dp(620)); // two lines rather than one to the edge of the screen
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
            if (shown != i || bm == null || GuideActivity.darkLogo(bm)) return; // black on dark: the name stays (1.9.2)
            titleLogo.setImageBitmap(bm);
            titleLogo.setVisibility(View.VISIBLE);
            titleText.setVisibility(View.GONE);
        };
        if (!TextUtils.isEmpty(it.logo)) {
            Img.load(this, it.logo, V.dp(380), Img.Lane.HERO, this, logoSlot, logoCb);
        } else if (it.tmdbId > 0) {
            final Context app = getApplicationContext();
            U.IO.execute(() -> {
                String l = Streaming.tmdbLogo(app, it);
                if (l != null) U.MAIN.post(() -> {
                    it.logo = l;
                    if (shown == i) Img.load(this, l, V.dp(380), Img.Lane.HERO, this, logoSlot, logoCb); // else it'd push out the next title's
                });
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
            // no picture for this title (or it didn't load): the page's own, never the last title's (an add-on list: none)
            Img.load(this, svc != null ? svc.hero : folder != null ? folder.back : null, HomeActivity.WALL_W, Img.Lane.HERO, this, backSlot, hb -> {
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
            Img.load(this, art, HomeActivity.WALL_W, Img.Lane.HERO, this, backSlot, own);
            return;
        }
        final long now = SystemClock.elapsedRealtime();
        final boolean ask = wideFailures.retry(wide, now); // one that wasn't there isn't asked for again right away
        Img.load(this, wide, HomeActivity.WALL_W, Img.Lane.HERO, this, backSlot, ask, bm -> {
            if (ask || bm != null) wideFailures.record(wide, now, bm != null);
            if (shown != i) return;
            if (bm != null) showBack(bm);
            else Img.load(this, art, HomeActivity.WALL_W, Img.Lane.HERO, this, backSlot, own);
        });
    }

    private final HomeActivity.BackdropFailures wideFailures = new HomeActivity.BackdropFailures();
    /** The highlighted title's big picture and logo come before the posters, as on Home; the next title's replace them. */
    private final Object backSlot = new Object(), logoSlot = new Object();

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
        /** The highlight to {@code next}, gliding along as for Android's own Up and Down. One not in its place yet is scrolled to once it is. */
        void go(View next) {
            if (next.isLaidOut()) {
                Rect r = new Rect();
                next.getDrawingRect(r);
                offsetDescendantRectToMyCoords(next, r);
                smoothScrollBy(0, computeScrollDeltaToGetChildRectOnScreen(r));
            }
            next.requestFocus();
        }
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
