package com.vesper.home;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.NumberFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Fully navigable Liquid Glass Cinema Explorer Overlay:
 * - Title View: logo/title, clickable Director/Creator pill, runtime/seasons, full synopsis, TMDB score,
 *   Play in Nuvio, Watch Trailer, clickable Top Cast avatars, and clickable More Like This posters.
 * - Person View: Actor/Director headshot, biography, and clickable Known-For Movies & Series filmography.
 * - Full Back history stack walks cleanly back step-by-step through everything you explored.
 */
final class DetailsSheet {
    private static final class NavNode {
        final Nuvio.Item item;       // non-null for title view
        final long personId;         // >0 for person view
        final String personName, personPhoto, personRole;

        NavNode(Nuvio.Item it) {
            this.item = it;
            this.personId = 0;
            this.personName = it == null ? "" : it.title;
            this.personPhoto = null;
            this.personRole = null;
        }

        NavNode(long id, String name, String photo, String role) {
            this.item = null;
            this.personId = id;
            this.personName = name == null ? "" : name;
            this.personPhoto = photo;
            this.personRole = role;
        }

        /** Tag of the poster or cast member that led onwards from this page; Back focuses it again. */
        String returnTag;
        /** Active filmography filter tab on a person page, preserved across Back navigation. */
        String savedFilter;

        boolean isPerson() { return item == null && personId > 0; }
        String label() { return item != null ? (item.title == null ? "" : item.title) : personName; }
    }

    private final Activity act;
    private final FrameLayout host;
    private final boolean useHomeBlur;
    private final Runnable onDismiss;
    private final FrameLayout overlay;
    private final FrameLayout card;
    private final ImageView cardArt;
    private final GlassMenu playerMenu;

    // Expandable full-text reader layer inside card (for long synopses & actor bios)
    private final LinearLayout textOverlay;
    private final TextView textOverlayTitle, textOverlayBody;
    private final LinearLayout textOverlayClose;
    private View textReturnFocus;
    private String fullSynopsis = "", fullBio = "";

    // Focus-trapping state for siblings behind modal
    private final List<ViewGroup> blockedSiblings = new ArrayList<>();
    private final List<Integer> savedFocusability = new ArrayList<>();

    // Title view widgets
    private final LinearLayout titlePage;
    private final TextView eyebrow, titleText, metaText, synopsis, scoreVal, scoreSub, closeBtnText, saveBtnText, playBtnText;
    private final LinearLayout creditPill, scoreBox, actionsRow, castRow, simRow, castCol, simCol;
    /** "More from <collection>": its own group at the start of the More Like This strip, with its own heading. */
    private final LinearLayout franchiseCol, franchiseRow, simGroup;
    private final TextView simCaps, simCapsInner, franchiseCaps;
    private final HorizontalScrollView simScroll;
    /** A poster in the strip (and on a person's page) grows this much with focus. */
    static final float POSTER_ZOOM = 1.07f;
    /**
     * How far the strip may draw past its own sides (dp): room for a focused poster's {@link #POSTER_ZOOM}, and less
     * than the gap to Top Cast, so nothing scrolled off the strip's edge shows over the cast. Above and below: more.
     */
    static final int STRIP_SIDE_DP = 4, STRIP_LIFT_DP = 12;
    private final TextView creditPillText;
    private final ImageView logoView;
    private final LinearLayout playBtn, trailerBtn, saveBtn, closeBtn;

    // Person view widgets
    private final LinearLayout personPage;
    private final ImageView personPhoto;
    private final TextView personInit, personEyebrow, personName, personBio, personBackText;
    private final LinearLayout personBackBtn, personFilterRow, personCreditsRow;
    private final HorizontalScrollView personCreditsScroll;
    private final List<Nuvio.Item> personAllCredits = new ArrayList<>();
    private String personFilter = "all";

    private final Deque<NavNode> history = new ArrayDeque<>();
    private NavNode current;
    private String currentTrailer;
    private long currentCreditId;
    private String currentCreditName;
    private int loadToken;
    private boolean open;

    DetailsSheet(Activity a, FrameLayout host, Runnable onDismiss) {
        this(a, host, true, onDismiss);
    }

    DetailsSheet(Activity a, FrameLayout host, boolean useHomeBlur, Runnable onDismiss) {
        this.act = a;
        this.host = host;
        this.useHomeBlur = useHomeBlur;
        this.onDismiss = onDismiss;

        overlay = new FrameLayout(a);
        overlay.setBackgroundColor(0xC205070C);
        overlay.setClickable(true);
        overlay.setFocusable(false);
        overlay.setAlpha(0f);
        playerMenu = new GlassMenu(a, overlay);

        // Centered floating Liquid Glass card (408dp tall, balanced margins all around)
        card = new FrameLayout(a);
        card.setClipChildren(true);
        card.setClipToOutline(true);
        V.round(card, 22);
        GradientDrawable cardBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[] {0xE6141926, 0xE60B0E16});
        cardBg.setCornerRadius(V.dpf(22));
        card.setBackground(Finish.panel(card, V.dpf(22), cardBg));

        cardArt = new ImageView(a);
        cardArt.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cardArt.setAlpha(Finish.art(0.24f));
        card.addView(cardArt, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        View veil = new View(a);
        veil.setBackground(Finish.veil(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0x700A0D14, 0xB80A0D14, 0xE0080A10}));
        card.addView(veil, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        View rim = new View(a);
        GradientDrawable rimBg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0x1AFFFFFF, 0x00FFFFFF, 0x08FFFFFF});
        rimBg.setCornerRadius(V.dpf(22));
        rimBg.setStroke(Math.max(1, V.dp(1)), 0x45FFFFFF);
        rim.setBackground(Finish.rim(rim, V.dpf(22), rimBg));
        card.addView(rim, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        // ------------------------------------------------------------ TITLE VIEW
        titlePage = U.col(a);
        titlePage.setPadding(V.dp(28), V.dp(22), V.dp(28), V.dp(20));
        titlePage.setClipChildren(false);
        titlePage.setClipToPadding(false);

        LinearLayout top = U.row(a);
        top.setGravity(Gravity.TOP);
        top.setClipChildren(false);

        LinearLayout info = U.col(a);
        info.setClipChildren(false);

        // Eyebrow row: FILM / SERIES + clickable Director / Creator pill
        LinearLayout eyeRow = U.row(a);
        eyeRow.setGravity(Gravity.CENTER_VERTICAL);
        eyeRow.setClipChildren(false);
        eyebrow = V.caps(a, "", 9.5f, V.accent());
        eyebrow.setShadowLayer(V.dpf(6), 0, V.dpf(1), 0xB3000000);
        eyeRow.addView(eyebrow);

        creditPill = U.row(a);
        creditPill.setGravity(Gravity.CENTER_VERTICAL);
        creditPill.setPadding(V.dp(9), V.dp(3), V.dp(9), V.dp(3));
        creditPill.setFocusable(true);
        creditPill.setFocusableInTouchMode(true);
        final GradientDrawable cpIdle = V.shape(0x18FFFFFF, 11, 0);
        cpIdle.setStroke(Math.max(1, V.dp(0.8f)), 0x3CFFFFFF);
        creditPill.setBackground(cpIdle);
        creditPillText = V.caps(a, "", 8.5f, V.accent());
        creditPill.addView(creditPillText);
        creditPill.setOnFocusChangeListener((v, has) -> {
            if (has) {
                GradientDrawable foc = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[] {0x26FFFFFF, 0x6E0C1018});
                foc.setCornerRadius(V.dpf(11));
                foc.setStroke(Math.max(1, V.dp(1.5f)), V.FOCUS);
                creditPill.setBackground(foc);
                creditPillText.setTextColor(V.TEXT);
            } else {
                creditPill.setBackground(cpIdle);
                creditPillText.setTextColor(V.accent());
            }
            creditPill.animate().scaleX(has ? 1.05f : 1f).scaleY(has ? 1.05f : 1f).setDuration(V.FOCUS_MS).start();
        });
        creditPill.setTag(RET + "credit");
        creditPill.setOnClickListener(v -> {
            if (currentCreditId > 0) navigateTo(new NavNode(currentCreditId, currentCreditName, null, Tr.s(R.string.ds_creator_director)));
        });
        creditPill.setVisibility(View.GONE);
        eyeRow.addView(creditPill, lp(U.WRAP, U.WRAP, 8, 0, 0, 0));
        info.addView(eyeRow);

        logoView = V.image(a, ImageView.ScaleType.FIT_START);
        logoView.setAdjustViewBounds(true);
        logoView.setMaxHeight(V.dp(50));
        logoView.setMaxWidth(V.dp(340));
        logoView.setVisibility(View.GONE);
        info.addView(logoView, lp(U.WRAP, U.WRAP, 0, 6, 0, 0));

        titleText = V.text(a, "", 28, 800, V.TEXT);
        titleText.setLetterSpacing(-0.02f);
        titleText.setMaxLines(2);
        titleText.setEllipsize(TextUtils.TruncateAt.END);
        titleText.setLineSpacing(0, 0.96f);
        titleText.setShadowLayer(V.dpf(10), 0, V.dpf(2), 0xB3000000);
        info.addView(titleText, lp(U.WRAP, U.WRAP, 0, 5, 0, 0));

        metaText = V.text(a, "", 12, 500, U.alpha(V.TEXT, 0.86f));
        metaText.setSingleLine(true);
        metaText.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(metaText, lp(U.WRAP, U.WRAP, 0, 6, 0, 0));

        synopsis = V.text(a, "", 11.5f, 400, U.alpha(V.TEXT, 0.78f));
        synopsis.setMaxLines(3);
        synopsis.setEllipsize(TextUtils.TruncateAt.END);
        synopsis.setLineSpacing(V.dpf(2), 1f);
        synopsis.setFocusable(false);
        synopsis.setFocusableInTouchMode(false);
        synopsis.setPadding(V.dp(6), V.dp(3), V.dp(6), V.dp(3));
        synopsis.setOnFocusChangeListener((v, has) -> styleTextFocus(synopsis, has));
        synopsis.setOnClickListener(v -> {
            if (!TextUtils.isEmpty(fullSynopsis)) {
                openFullText(current != null ? current.label() : Tr.s(R.string.ds_synopsis), fullSynopsis, synopsis);
            }
        });
        info.addView(synopsis, lp(U.MATCH, U.WRAP, -6, 4, 0, 0));

        top.addView(info, new LinearLayout.LayoutParams(0, U.WRAP, 1f));

        // TMDB Score Glass Badge
        scoreBox = U.col(a);
        scoreBox.setGravity(Gravity.START); // all three start on one line, also where the votes are the widest (1.9.2)
        scoreBox.setPadding(V.dp(14), V.dp(9), V.dp(14), V.dp(9));
        GradientDrawable sb = V.shape(0x16FFFFFF, 14, 0);
        sb.setStroke(Math.max(1, V.dp(0.8f)), 0x33FFFFFF);
        scoreBox.setBackground(sb);
        scoreBox.addView(V.caps(a, "TMDB", 8, U.alpha(V.TEXT, 0.6f)));
        scoreVal = V.text(a, "", 18, 800, V.accent());
        scoreBox.addView(scoreVal, lp(U.WRAP, U.WRAP, 0, 2, 0, 0));
        scoreSub = V.text(a, "", 8.5f, 500, U.alpha(V.TEXT, 0.55f));
        scoreBox.addView(scoreSub, lp(U.WRAP, U.WRAP, 0, 1, 0, 0));
        scoreBox.setVisibility(View.GONE);
        top.addView(scoreBox, lp(U.WRAP, U.WRAP, 18, 0, 0, 0));

        titlePage.addView(top, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));

        // Action Pills Row
        actionsRow = U.row(a);
        actionsRow.setGravity(Gravity.CENTER_VERTICAL);
        actionsRow.setClipChildren(false);
        final TextView[] playRef = new TextView[1];
        playBtn = pill(true, Icon.PLAY, Tr.s(R.string.ds_open), playRef, v -> {
            if (current != null && current.item != null) {
                Nuvio.Item ci = current.item;
                if (Nuvio.Resume.useOwnLink(ci.watchNext, ci.positionMs, ci.intentUri)) Nuvio.open(act, ci);
                else Streaming.open(act, ci);
            }
        });
        playBtn.setContentDescription(Tr.s(R.string.ds_open_hold));
        playBtn.setOnLongClickListener(v -> {
            if (current != null && current.item != null) {
                showPlayerChooser(current.item);
                return true;
            }
            return false;
        });
        playBtnText = playRef[0];
        actionsRow.addView(playBtn, new LinearLayout.LayoutParams(U.WRAP, V.dp(34)));

        trailerBtn = pill(false, Icon.PLAY, Tr.s(R.string.ds_trailer), null, v -> {
            if (!TextUtils.isEmpty(currentTrailer)) Streaming.openTrailer(act, currentTrailer);
        });
        trailerBtn.setVisibility(View.GONE);
        actionsRow.addView(trailerBtn, lp(U.WRAP, V.dp(34), 10, 0, 0, 0));

        final TextView[] saveRef = new TextView[1];
        saveBtn = pill(false, -1, Watchlist.saveLabel(Watchlist.State.NOT_SAVED), saveRef, v -> {
            if (current == null || current.item == null) return;
            final Nuvio.Item it = current.item;
            Watchlist.State s = Watchlist.state(act, it, null);
            if (s == Watchlist.State.SAVING || s == Watchlist.State.REMOVING) return; // the label says so until it's done
            // saved (a title from an add-on list is looked up on TMDB first, for its id and pictures) or removed off
            // the main thread: "Saving…" or "Removing…" until it's written; whatever comes of it (or nothing: another
            // profile is on), the label then shows what the Watchlist holds, for the title on screen by then
            // (showSaveState waits for the end).
            if (s == Watchlist.State.SAVED) Watchlist.remove(act, it, null);
            else Watchlist.add(act, it, null);
            showSaveState(it);
        });
        saveBtnText = saveRef[0];
        // keeps the width of its longest label, so Close beside it doesn't move when "+ Watchlist" turns into the
        // shorter "✓ Saved" (1.7.0)
        float widest = 0;
        for (String l : Watchlist.saveLabels()) widest = Math.max(widest, saveBtnText.getPaint().measureText(l));
        saveBtnText.setMinWidth((int) Math.ceil(widest));
        saveBtnText.setGravity(Gravity.CENTER);
        actionsRow.addView(saveBtn, lp(U.WRAP, V.dp(34), 10, 0, 0, 0));

        final TextView[] closeRef = new TextView[1];
        closeBtn = pill(false, -1, Tr.s(R.string.close), closeRef, v -> handleBack());
        closeBtnText = closeRef[0];
        actionsRow.addView(closeBtn, lp(U.WRAP, V.dp(34), 10, 0, 0, 0));
        titlePage.addView(actionsRow, lp(U.MATCH, U.WRAP, 0, 13, 0, 0));

        // The card keeps one height (it doesn't jump when cast and similar titles arrive); room a short title
        // doesn't use goes here, so Top Cast and More Like This sit at the bottom instead of over an empty band.
        titlePage.addView(new View(a), new LinearLayout.LayoutParams(U.MATCH, 0, 1f));
        View div = new View(a);
        div.setBackgroundColor(0x22FFFFFF);
        titlePage.addView(div, lp(U.MATCH, Math.max(1, V.dp(1)), 0, 14, 0, 12));

        // Bottom: Clickable Top Cast (left) + Clickable More Like This (right)
        LinearLayout bottom = U.row(a);
        bottom.setGravity(Gravity.TOP);
        bottom.setClipChildren(false);

        castCol = U.col(a);
        castCol.setClipChildren(false);
        castCol.addView(V.caps(a, Tr.s(R.string.ds_top_cast), 8.5f, U.alpha(V.TEXT, 0.6f)));
        castRow = U.row(a);
        castRow.setGravity(Gravity.TOP);
        castRow.setClipChildren(false);
        castCol.addView(castRow, lp(U.MATCH, U.WRAP, -2, 8, 0, 0));
        bottom.addView(castCol, new LinearLayout.LayoutParams(0, U.WRAP, 1.04f));

        simCol = U.col(a);
        simCol.setClipChildren(false);
        simCaps = V.caps(a, Tr.s(R.string.ds_more_like_this), 8.5f, U.alpha(V.TEXT, 0.6f));
        simCol.addView(simCaps);
        simScroll = new HorizontalScrollView(a);
        simScroll.setHorizontalScrollBarEnabled(false);
        simScroll.setHorizontalFadingEdgeEnabled(false);
        simScroll.setClipChildren(false);
        simScroll.setClipToPadding(false);
        // No parent clips the strip, so it clips its own sides: with More from in front it scrolls, and films scrolled
        // off its left edge drew over Top Cast (1.6.0 RC on the Chromecast). Room on every side for the focus zoom.
        simScroll.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) ->
                v.setClipBounds(new android.graphics.Rect(-V.dp(STRIP_SIDE_DP), -V.dp(STRIP_LIFT_DP),
                        (r - l) + V.dp(STRIP_SIDE_DP), (b - t) + V.dp(STRIP_LIFT_DP))));
        // One strip, so Left and Right walk from the collection's films straight on to the similar ones.
        LinearLayout strip = U.row(a);
        strip.setGravity(Gravity.TOP);
        strip.setClipChildren(false);
        franchiseCol = U.col(a);
        franchiseCol.setClipChildren(false);
        franchiseCol.setVisibility(View.GONE);
        franchiseCaps = V.caps(a, "", 8.5f, U.alpha(V.TEXT, 0.6f));
        franchiseCaps.setSingleLine(true);
        franchiseCaps.setAllCaps(true); // after setSingleLine, which swaps out the capitals of V.caps
        franchiseCol.addView(franchiseCaps, lp(U.WRAP, U.WRAP, 3, 0, 0, 5));
        franchiseRow = U.row(a);
        franchiseRow.setPadding(V.dp(3), V.dp(4), V.dp(4), V.dp(4));
        franchiseRow.setClipChildren(false);
        // WRAP, not the default MATCH_PARENT: a vertical group sized to its heading would squeeze the posters (1.6.0-beta.1)
        franchiseCol.addView(franchiseRow, new LinearLayout.LayoutParams(U.WRAP, U.WRAP));
        strip.addView(franchiseCol);
        simGroup = U.col(a);
        simGroup.setClipChildren(false);
        simCapsInner = V.caps(a, Tr.s(R.string.ds_more_like_this), 8.5f, U.alpha(V.TEXT, 0.6f));
        simCapsInner.setVisibility(View.GONE);
        simGroup.addView(simCapsInner, lp(U.WRAP, U.WRAP, 3, 0, 0, 5));
        simRow = U.row(a);
        simRow.setPadding(V.dp(3), V.dp(4), V.dp(4), V.dp(4));
        simRow.setClipChildren(false);
        simGroup.addView(simRow, new LinearLayout.LayoutParams(U.WRAP, U.WRAP));
        strip.addView(simGroup);
        simScroll.addView(strip);
        simCol.addView(simScroll, lp(U.MATCH, U.WRAP, -3, 5, 0, 0));
        bottom.addView(simCol, lp(0, U.WRAP, 14, 0, 0, 0));
        ((LinearLayout.LayoutParams) simCol.getLayoutParams()).weight = 0.96f;

        titlePage.addView(bottom, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
        card.addView(titlePage, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        // ------------------------------------------------------------ PERSON VIEW (Actor / Director)
        personPage = U.col(a);
        personPage.setPadding(V.dp(28), V.dp(24), V.dp(28), V.dp(20));
        personPage.setClipChildren(false);
        personPage.setClipToPadding(false);
        personPage.setVisibility(View.GONE);

        LinearLayout pTop = U.row(a);
        pTop.setGravity(Gravity.TOP);
        pTop.setClipChildren(false);

        FrameLayout pAv = new FrameLayout(a);
        pAv.setBackground(V.shape(0x1EFFFFFF, 44, 0));
        V.circle(pAv);
        personInit = V.text(a, "", 22, 800, U.alpha(V.TEXT, 0.85f));
        personInit.setGravity(Gravity.CENTER);
        pAv.addView(personInit, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        personPhoto = V.image(a, ImageView.ScaleType.CENTER_CROP);
        pAv.addView(personPhoto, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        View pRing = new View(a);
        GradientDrawable prg = V.shape(0, 44, 0);
        prg.setStroke(V.dp(1.5f), 0x55FFFFFF);
        pRing.setBackground(prg);
        pAv.addView(pRing, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        pTop.addView(pAv, new LinearLayout.LayoutParams(V.dp(86), V.dp(86)));

        LinearLayout pInfo = U.col(a);
        pInfo.setClipChildren(false);
        LinearLayout pHeader = U.row(a);
        pHeader.setGravity(Gravity.CENTER_VERTICAL);
        personEyebrow = V.caps(a, "", 9, V.accent());
        pHeader.addView(personEyebrow, new LinearLayout.LayoutParams(0, U.WRAP, 1f));
        final TextView[] pBackRef = new TextView[1];
        personBackBtn = pill(false, -1, Tr.s(R.string.ds_back), pBackRef, v -> handleBack());
        personBackText = pBackRef[0];
        pHeader.addView(personBackBtn, lp(U.WRAP, V.dp(28), 10, 0, 0, 0));
        pInfo.addView(pHeader, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));

        personName = V.text(a, "", 26, 800, V.TEXT);
        personName.setLetterSpacing(-0.02f);
        personName.setShadowLayer(V.dpf(10), 0, V.dpf(2), 0xB3000000);
        pInfo.addView(personName, lp(U.WRAP, U.WRAP, 0, 3, 0, 0));

        personBio = V.text(a, "", 11.5f, 400, U.alpha(V.TEXT, 0.78f));
        personBio.setMaxLines(3);
        personBio.setEllipsize(TextUtils.TruncateAt.END);
        personBio.setLineSpacing(V.dpf(2), 1f);
        personBio.setFocusable(false);
        personBio.setFocusableInTouchMode(false);
        personBio.setPadding(V.dp(6), V.dp(3), V.dp(6), V.dp(3));
        personBio.setOnFocusChangeListener((v, has) -> styleTextFocus(personBio, has));
        personBio.setOnClickListener(v -> {
            if (!TextUtils.isEmpty(fullBio)) {
                openFullText(personName.getText().toString(), fullBio, personBio);
            }
        });
        pInfo.addView(personBio, lp(U.MATCH, U.WRAP, -6, 4, 0, 0));

        pTop.addView(pInfo, lp(0, U.WRAP, 18, 0, 0, 0));
        ((LinearLayout.LayoutParams) pInfo.getLayoutParams()).weight = 1f;
        personPage.addView(pTop, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));

        personPage.addView(new View(a), new LinearLayout.LayoutParams(U.MATCH, 0, 1f)); // as on a title: rows at the bottom
        View pDiv = new View(a);
        pDiv.setBackgroundColor(0x22FFFFFF);
        personPage.addView(pDiv, lp(U.MATCH, Math.max(1, V.dp(1)), 0, 12, 0, 10));

        LinearLayout filterHeader = U.row(a);
        filterHeader.setGravity(Gravity.CENTER_VERTICAL);
        filterHeader.setClipChildren(false);
        filterHeader.addView(V.caps(a, Tr.s(R.string.ds_known_for), 8.5f, U.alpha(V.TEXT, 0.62f)));
        personFilterRow = U.row(a);
        personFilterRow.setGravity(Gravity.CENTER_VERTICAL);
        personFilterRow.setClipChildren(false);
        filterHeader.addView(personFilterRow, lp(U.WRAP, U.WRAP, 12, 0, 0, 0));
        personPage.addView(filterHeader, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));

        personCreditsScroll = new HorizontalScrollView(a) {
            @Override protected int computeScrollDeltaToGetChildRectOnScreen(android.graphics.Rect r) {
                if (getChildCount() == 0) return 0;
                int max = Math.max(0, getChildAt(0).getWidth() - getWidth());
                int target = Math.max(0, Math.min(max, r.left - V.dp(12)));
                return target - getScrollX();
            }
        };
        personCreditsScroll.setSmoothScrollingEnabled(true);
        personCreditsScroll.setHorizontalScrollBarEnabled(false);
        personCreditsScroll.setHorizontalFadingEdgeEnabled(false); // it ended before the panel does: a hard strip after the fade
        personCreditsScroll.setClipChildren(false);
        personCreditsScroll.setClipToPadding(false);
        personCreditsRow = U.row(a);
        personCreditsRow.setPadding(V.dp(4), V.dp(8), V.dp(24), V.dp(6));
        personCreditsRow.setClipChildren(false);
        personCreditsScroll.addView(personCreditsRow);
        personPage.addView(personCreditsScroll, lp(U.MATCH, U.WRAP, -4, 2, 0, 0));

        card.addView(personPage, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        // ------------------------------------------------------------ FULL-TEXT READER OVERLAY
        textOverlay = U.col(a);
        textOverlay.setPadding(V.dp(28), V.dp(24), V.dp(28), V.dp(22));
        textOverlay.setBackgroundColor(0xEB0B0E16);
        textOverlay.setVisibility(View.GONE);
        LinearLayout th = U.row(a);
        th.setGravity(Gravity.CENTER_VERTICAL);
        textOverlayTitle = V.text(a, "", 18, 800, V.TEXT);
        th.addView(textOverlayTitle, new LinearLayout.LayoutParams(0, U.WRAP, 1f));
        textOverlayClose = pill(false, -1, Tr.s(R.string.ds_back), null, v -> closeFullText());
        th.addView(textOverlayClose, lp(U.WRAP, V.dp(30), 12, 0, 0, 0));
        textOverlay.addView(th, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
        final ScrollView tsv = new ScrollView(a);
        tsv.setVerticalScrollBarEnabled(true);
        tsv.setFocusable(true);
        tsv.setPadding(V.dp(14), V.dp(12), V.dp(14), V.dp(12));
        final GradientDrawable tsvIdle = V.shape(0x10FFFFFF, 12, 0);
        tsvIdle.setStroke(Math.max(1, V.dp(0.8f)), 0x22FFFFFF);
        tsv.setBackground(tsvIdle);
        tsv.setOnFocusChangeListener((v, has) -> {
            if (has) {
                GradientDrawable tf = V.shape(0x16FFFFFF, 12, 0);
                tf.setStroke(Math.max(1, V.dp(1.5f)), V.FOCUS);
                tsv.setBackground(tf);
            } else {
                tsv.setBackground(tsvIdle);
            }
        });
        textOverlayBody = V.text(a, "", 13, 400, U.alpha(V.TEXT, 0.88f));
        textOverlayBody.setLineSpacing(V.dpf(3.5f), 1f);
        tsv.addView(textOverlayBody, new FrameLayout.LayoutParams(U.MATCH, U.WRAP));
        textOverlay.addView(tsv, lp(U.MATCH, 0, 0, 14, 0, 0));
        ((LinearLayout.LayoutParams) tsv.getLayoutParams()).weight = 1f;
        card.addView(textOverlay, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(V.panel(960 * 0.82f), V.panelTall(438), Gravity.CENTER);
        overlay.addView(card, cp);
        V.unclip(titlePage);
        V.unclip(personPage);
    }

    private void styleTextFocus(TextView tv, boolean has) {
        if (has) {
            GradientDrawable bg = V.shape(0x18FFFFFF, 10, 0);
            bg.setStroke(Math.max(1, V.dp(1.5f)), V.FOCUS);
            tv.setBackground(bg);
            tv.setTextColor(V.TEXT);
        } else {
            tv.setBackground(null);
            tv.setTextColor(U.alpha(V.TEXT, 0.78f));
        }
    }

    /** Makes a synopsis/biography focusable ONLY when it actually overflows its line limit. */
    private void updateExpandableFocus(final TextView tv, final String raw) {
        tv.setFocusable(false);
        tv.setFocusableInTouchMode(false);
        if (TextUtils.isEmpty(raw)) return;
        tv.post(() -> {
            android.text.Layout lay = tv.getLayout();
            boolean truncated = false;
            if (lay != null && lay.getLineCount() > 0) {
                truncated = lay.getEllipsisCount(lay.getLineCount() - 1) > 0;
            } else {
                truncated = raw.length() > 210;
            }
            tv.setFocusable(truncated);
            tv.setFocusableInTouchMode(truncated);
            if (!truncated && tv.hasFocus()) {
                styleTextFocus(tv, false);
            }
        });
    }

    private void openFullText(String heading, String body, View returnTo) {
        textReturnFocus = returnTo;
        textOverlayTitle.setText(heading == null ? "" : heading);
        textOverlayBody.setText(body == null ? "" : body);
        titlePage.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        personPage.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        textOverlay.setVisibility(View.VISIBLE);
        textOverlay.bringToFront();
        textOverlay.setAlpha(0f);
        textOverlay.animate().alpha(1f).setDuration(170).start();
        textOverlayClose.post(textOverlayClose::requestFocus);
    }

    private void closeFullText() {
        if (textOverlay.getVisibility() != View.VISIBLE) return;
        textOverlay.setVisibility(View.GONE);
        titlePage.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        personPage.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        if (textReturnFocus != null) {
            final View rf = textReturnFocus;
            textReturnFocus = null;
            rf.post(rf::requestFocus);
        }
    }

    boolean isOpen() { return open; }

    void show(Nuvio.Item item) {
        if (item == null) return;
        openWith(new NavNode(item));
    }

    void showPerson(long personId, String name, String photoUrl, String role) {
        if (personId <= 0) return;
        openWith(new NavNode(personId, name, photoUrl, role));
    }

    /** True when the last close was Back (remote or the Back pill), not playing a title or pressing Home. */
    private boolean closedByBack;
    boolean closedByBack() { return closedByBack; }

    private void openWith(NavNode node) {
        history.clear();
        closedByBack = false;
        playerMenu.dismissImmediate(false); // "Open with…" of the film before: another one was tapped on your phone (1.9.2)
        textReturnFocus = null;
        closeFullText();
        if (!open) {
            open = true;
            // Trap D-pad focus inside modal by blocking focus on all sibling views behind overlay
            blockedSiblings.clear();
            savedFocusability.clear();
            for (int i = 0; i < host.getChildCount(); i++) {
                View ch = host.getChildAt(i);
                if (ch != overlay && ch instanceof ViewGroup) {
                    ViewGroup vg = (ViewGroup) ch;
                    blockedSiblings.add(vg);
                    savedFocusability.add(vg.getDescendantFocusability());
                    vg.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
                }
            }
            if (overlay.getParent() == null) host.addView(overlay, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
            overlay.bringToFront();
            overlay.setVisibility(View.VISIBLE);
            overlay.animate().cancel();
            card.animate().cancel();
            overlay.setAlpha(0f);
            card.setScaleX(0.95f);
            card.setScaleY(0.95f);
            overlay.animate().alpha(1f).setDuration(220).start();
            card.animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(new DecelerateInterpolator(1.6f)).start();
        }
        bindNode(node);
    }

    /**
     * The Save button as the Watchlist is: "Saving…" or "Removing…" while that's under way on this profile (it says
     * "Saved" only once it's written), then saved or not. A change under way when the title is shown tells the label
     * its end.
     */
    private void showSaveState(Nuvio.Item it) {
        if (saveBtnText == null || it == null) return;
        saveBtnText.setText(Watchlist.saveLabel(Watchlist.state(act, it, r -> showSavedState())));
    }

    /** The label for the title on screen now (a save ended; the sheet may show another title by then, or be shut). */
    private void showSavedState() {
        if (open && current != null && !current.isPerson() && current.item != null) showSaveState(current.item);
    }

    private void navigateTo(NavNode next) {
        if (current != null) {
            View f = act.getCurrentFocus();
            current.returnTag = f != null && f.getTag() instanceof String && ((String) f.getTag()).startsWith(RET)
                    ? (String) f.getTag() : null;
            if (current.isPerson()) current.savedFilter = personFilter;
            history.push(current);
        }
        bindNode(next);
    }

    private static final String RET = "ret:";

    /** The bottom rows are the last thing on the page: Down stays put instead of jumping sideways to the other row. */
    private static final View.OnKeyListener STAY_ON_DOWN = (v, code, ev) -> code == android.view.KeyEvent.KEYCODE_DPAD_DOWN;

    /** Back from a title or person opened here: focus the poster or portrait that was picked, once it is drawn. */
    private boolean restoreReturnFocus(ViewGroup... rows) {
        if (current == null || current.returnTag == null) return false;
        for (ViewGroup row : rows) {
            final View v = row.findViewWithTag(current.returnTag);
            if (v != null && v.isFocusable()) {
                current.returnTag = null;
                v.post(v::requestFocus);
                return true;
            }
        }
        return false;
    }

    boolean handleBack() {
        if (!open) return false;
        if (playerMenu != null && playerMenu.handleBack()) return true;
        if (textOverlay.getVisibility() == View.VISIBLE) {
            closeFullText();
            return true;
        }
        if (!history.isEmpty()) {
            bindNode(history.pop());
            return true;
        }
        closedByBack = true;
        dismiss();
        return true;
    }

    void dismiss() {
        if (!open) return;
        open = false;
        loadToken++;
        Streaming.dropOpening();
        U.MAIN.removeCallbacks(showFacts);
        Img.cancel(this); // pictures still on their way for this title
        if (playerMenu != null) playerMenu.dismiss(false);
        closeFullText();
        for (int i = 0; i < blockedSiblings.size(); i++) {
            blockedSiblings.get(i).setDescendantFocusability(savedFocusability.get(i));
        }
        blockedSiblings.clear();
        savedFocusability.clear();
        overlay.animate().cancel();
        card.animate().cancel();
        overlay.animate().alpha(0f).setDuration(180).withEndAction(() -> {
            if (!open) {
                host.removeView(overlay);
                if (onDismiss != null) onDismiss.run();
            }
        }).start();
        card.animate().scaleX(0.96f).scaleY(0.96f).setDuration(180).start();
    }

    private String backLabel() {
        if (history.isEmpty()) return Tr.s(R.string.close);
        NavNode prev = history.peek();
        return backTo(prev.label(), prev.item != null ? prev.item.year : null, current != null ? current.label() : null);
    }

    /**
     * "‹ Back to <previous>", cut to 18 characters. A previous title with the same name as the one on screen (a
     * remake under More like this) gets its year, so the button doesn't read "Back to" the page you're on.
     */
    static String backTo(String prev, String prevYear, String now) {
        if (prev == null) prev = "";
        boolean same = now != null && prev.trim().equalsIgnoreCase(now.trim());
        if (prev.length() > 18) prev = prev.substring(0, 17) + "\u2026";
        if (same && prevYear != null && !prevYear.isEmpty()) prev += " (" + prevYear + ")";
        return Tr.s(R.string.ds_back_to, prev);
    }

    private void bindNode(NavNode node) {
        Streaming.dropOpening(); // the one before, if it was still being looked up (1.9.2)
        current = node;
        facts = null; // the line's clock stops with the title it was about
        if (node.isPerson()) {
            titlePage.setVisibility(View.GONE);
            personPage.setVisibility(View.VISIBLE);
            bindPerson(node);
        } else {
            personPage.setVisibility(View.GONE);
            titlePage.setVisibility(View.VISIBLE);
            bindTitle(node.item);
        }
    }

    /** The film's logo in place of its name. A black one can't be read on this dark panel: then the name stays, as in Ambient (1.9.2). */
    private void loadLogo(String url, final int token) {
        Img.load(act, url, V.dp(340), Img.Lane.HERO, this, null, bm -> {
            if (token != loadToken || bm == null || GuideActivity.darkLogo(bm)) return;
            logoView.setImageBitmap(bm);
            logoView.setVisibility(View.VISIBLE);
            titleText.setVisibility(View.GONE);
        });
    }

    // ---------------------------------------------------------------- TITLE VIEW

    private void bindTitle(final Nuvio.Item it) {
        currentTrailer = null;
        currentCreditId = 0;
        currentCreditName = null;
        final int token = ++loadToken;
        Img.cancel(this); // the previous title's pictures that hadn't come yet

        eyebrow.setTextColor(V.accent());
        eyebrow.setText("series".equals(it.type) ? Tr.s(R.string.one_series) : Tr.s(R.string.film));
        creditPill.setVisibility(View.GONE);
        if (closeBtnText != null) closeBtnText.setText(backLabel());

        int tLen = it.title == null ? 0 : it.title.length();
        titleText.setTextSize(TypedValue.COMPLEX_UNIT_PX, V.dpf(tLen > 28 ? 23f : 28f));
        titleText.setText(it.title == null ? "" : it.title);
        titleText.setVisibility(View.VISIBLE);
        logoView.setVisibility(View.GONE);
        logoView.setImageDrawable(null);

        List<String> m = new ArrayList<>();
        if (!TextUtils.isEmpty(it.year)) m.add(it.year);
        if (!TextUtils.isEmpty(it.rating)) m.add(it.rating);
        if (!TextUtils.isEmpty(it.genre)) m.add(it.genre);
        metaText.setText(TextUtils.join("  \u00b7  ", m));
        fullSynopsis = it.desc == null ? "" : it.desc;
        synopsis.setText(TextUtils.isEmpty(it.desc) ? Tr.s(R.string.ds_loading) : it.desc);
        updateExpandableFocus(synopsis, fullSynopsis);

        trailerBtn.setVisibility(View.GONE);
        scoreBox.setVisibility(View.GONE);
        castRow.removeAllViews();
        simRow.removeAllViews();
        showFranchise(null, token);
        castCol.setVisibility(View.INVISIBLE);
        simCol.setVisibility(View.INVISIBLE);

        if (useHomeBlur) {
            Bitmap blurred = Glass.latestBlurred();
            if (blurred != null) { cardArt.setImageBitmap(blurred); cardArt.setAlpha(Finish.art(0.24f)); }
        } else {
            cardArt.setImageDrawable(null);
            cardArt.setAlpha(0f);
        }
        String art = it.art();
        if (!TextUtils.isEmpty(art)) {
            Img.load(act, Img.sized(art, "w780"), V.dp(720), Img.Lane.HERO, this, null, bm -> {
                if (token == loadToken && bm != null) {
                    cardArt.setImageBitmap(bm);
                    cardArt.animate().alpha(Finish.art(0.24f)).setDuration(240).start();
                }
            });
        }

        if (!TextUtils.isEmpty(it.logo)) loadLogo(it.logo, token);

        playBtnText.setText(Nuvio.Resume.useOwnLink(it.watchNext, it.positionMs, it.intentUri)
                ? Nuvio.Resume.label(it.watchNextType, it.positionMs, U.nuvioLabel(act, it.pkg))
                : Tr.s(R.string.ds_open));
        showSaveState(it);
        playBtn.post(playBtn::requestFocus);

        final Context app = act.getApplicationContext();
        U.IO.execute(() -> {
            if (it.tmdbId <= 0) Streaming.resolveTmdb(app, it);
            if (it.tmdbId <= 0) {
                U.MAIN.post(() -> {
                    if (token == loadToken && open && TextUtils.isEmpty(fullSynopsis)) {
                        synopsis.setText(Tr.s(R.string.ds_no_synopsis));
                    }
                });
                return;
            }
            if (TextUtils.isEmpty(it.logo)) {
                final String l = Streaming.tmdbLogo(app, it);
                if (l != null) {
                    it.logo = l;
                    U.MAIN.post(() -> {
                        if (token == loadToken && open) loadLogo(l, token);
                    });
                }
            }
            final Streaming.Details d = Streaming.tmdbDetails(app, it);
            // A film in a collection ("More from …"): the copy already on the TV comes with the details, which never
            // wait for the network for it (1.6.0-beta.3); a new or changed one is put in when it arrives.
            final boolean inCollection = d != null && d.collectionId > 0;
            final Streaming.Collection saved = inCollection && token == loadToken
                    ? Streaming.tmdbCollection(app, d.collectionId, d.collectionName, it.tmdbId, true) : null;
            U.MAIN.post(() -> {
                if (token != loadToken || !open) return;
                if (d == null) {
                    if (TextUtils.isEmpty(fullSynopsis)) synopsis.setText(Tr.s(R.string.ds_no_synopsis));
                    return;
                }
                showSaveState(it);
                applyDetails(it, d, saved, token);
            });
            if (!inCollection || token != loadToken) return;
            // The network copy on its own thread (1.6.0-beta.5): a slow or stuck request can't hold one of the
            // shared workers the next title's details (and everything else) need; a newer title skips the waiting.
            // Let in from the main thread, where a newer title changes loadToken, so a late worker for an older
            // title can't push out the refresh of the one on screen (1.6.0-beta.9: Codex's review of beta.8).
            admit(U.MAIN::post, () -> token == loadToken && open, MORE, () -> {
                if (token != loadToken || !open) return;
                final Streaming.Collection col = Streaming.tmdbCollection(app, d.collectionId, d.collectionName, it.tmdbId);
                if (col == null || Streaming.Franchise.same(saved, col)) return; // nothing new (or no answer: keep the saved one)
                U.MAIN.post(() -> {
                    if (token != loadToken || !open) return;
                    refillStrip(d, col, token);
                });
            });
        });
    }

    /** "More from" refreshes: one at a time, apart from {@link U#IO}; a request for a title no longer shown is skipped. */
    static final java.util.concurrent.ExecutorService MORE = newestOnly();

    /**
     * Puts {@code job} in {@code queue} from {@code main} (the main thread, where the title on screen changes), and
     * only if it's still {@code current} there. So the newest job let in is always the newest title's: with
     * {@link #newestOnly}, a job for an older title that's late can't take the place of the current one's.
     */
    static void admit(java.util.concurrent.Executor main, java.util.function.BooleanSupplier current,
            java.util.concurrent.Executor queue, Runnable job) {
        main.execute(() -> {
            if (current.getAsBoolean()) queue.execute(job);
        });
    }

    /**
     * One thread with room for one waiting job: a newer one takes the place of the one waiting, so browsing quickly
     * never builds a queue of refreshes for titles that are long gone (1.6.0-beta.7: Codex's review of beta.6). The
     * one running finishes; its result is skipped by the title check if it's stale.
     */
    static java.util.concurrent.ThreadPoolExecutor newestOnly() {
        return new java.util.concurrent.ThreadPoolExecutor(1, 1, 0L, java.util.concurrent.TimeUnit.MILLISECONDS,
                new java.util.concurrent.ArrayBlockingQueue<Runnable>(1), new java.util.concurrent.ThreadPoolExecutor.DiscardOldestPolicy());
    }

    /**
     * The collection came after the details: the strip again with it. Focus on a poster stays on the same film (it
     * may have moved into the collection's group); a poster picked before Back is found now if it's in the
     * collection, unless you've moved on from Open meanwhile.
     */
    private void refillStrip(Streaming.Details d, Streaming.Collection col, int token) {
        View f = act.getCurrentFocus();
        boolean inStrip = f != null && (isInside(f, franchiseRow) || isInside(f, simRow));
        String was = inStrip && f.getTag() instanceof String ? (String) f.getTag() : null;
        if (current != null && current.returnTag != null && f != null && f != playBtn && !inStrip) current.returnTag = null;
        fillStrip(d, col, token);
        if (!inStrip) return;
        View again = was == null ? null : franchiseRow.findViewWithTag(was);
        if (again == null && was != null) again = simRow.findViewWithTag(was);
        if (again == null) again = franchiseRow.getChildCount() > 0 ? franchiseRow : simRow;
        final View target = again;
        target.post(target::requestFocus);
    }

    private static boolean isInside(View v, View group) {
        for (android.view.ViewParent p = v.getParent(); p != null; p = p.getParent()) if (p == group) return true;
        return v == group;
    }

    /** The last "Open with" asked: two long presses in a row show the menu once (Codex's fifth recheck). */
    private int chooserAsk;

    private void showPlayerChooser(final Nuvio.Item it) {
        final int token = loadToken, ask = ++chooserAsk;
        Streaming.dropOpening(); // you want another player: Open's own film doesn't come up over the list (1.9.2, Codex)
        final Context app = act.getApplicationContext();
        U.IO.execute(() -> { // every installed app's name and icon is read: never on the main thread
            final List<String> pkgs = new ArrayList<>();
            final List<String> labels = new ArrayList<>();
            final java.util.Set<String> seen = new java.util.HashSet<>();
            // Direct-link players (Nuvio forks, Stremio, VesperTV) first, then other installed Watch / media apps only.
            for (String pkg : U.installedPlayerPkgs(app)) {
                if (seen.add(pkg)) {
                    pkgs.add(pkg);
                    labels.add(U.playerLabel(app, pkg));
                }
            }
            for (Apps.App a : Apps.load(app)) {
                if (Apps.WATCH.equals(a.category) && seen.add(a.pkg)) {
                    pkgs.add(a.pkg);
                    labels.add(a.label);
                }
            }
            U.MAIN.post(() -> {
                if (token != loadToken || !open || ask != chooserAsk) return; // another title, More info closed, or asked again
                if (pkgs.isEmpty()) { Streaming.open(act, it); return; }
                playerMenu.show(Tr.s(R.string.open_with), labels.toArray(new String[0]), which -> Streaming.openIn(act, it, pkgs.get(which)));
            });
        });
    }

    /** What the line under the title says, and about which title; null until TMDB answered. */
    private Streaming.Details facts;
    private Nuvio.Item factsOf;

    /** Writes that line; again as each minute begins while it says "done by" (1.9.2). */
    private final Runnable showFacts = new Runnable() {
        @Override public void run() {
            U.MAIN.removeCallbacks(this);
            if (!open || facts == null || factsOf == null) return;
            long takes = facts.minutes > 0 ? factsOf.toWatchMs(facts.minutes) : 0;
            String line = factLine(facts, takes > 0 ? Sleep.doneBy(act, takes) : null);
            if (!line.isEmpty() && !line.contentEquals(metaText.getText())) metaText.setText(line);
            if (takes > 0) U.MAIN.postDelayed(this, 60_000 - System.currentTimeMillis() % 60_000 + 20);
        }
    };

    /** The line under the title: year, date note, age, how long, {@code doneBy} (null: not said) and genres. */
    static String factLine(Streaming.Details d, String doneBy) {
        StringBuilder line = new StringBuilder();
        // dateNote: "At home since 14 Oct", "New episode …" (see Dates); the age rating is the content region's, else the US one
        for (String part : new String[] {d.year, d.dateNote, d.ageRating, d.runtimeText, d.minutes > 0 ? doneBy : null, d.genres}) {
            if (part == null || part.isEmpty()) continue;
            if (line.length() > 0) line.append("  \u00b7  ");
            line.append(part);
        }
        return line.toString();
    }

    private void applyDetails(Nuvio.Item it, Streaming.Details d, Streaming.Collection col, final int token) {
        String baseType = "series".equals(it.type) ? Tr.s(R.string.one_series) : Tr.s(R.string.film);
        eyebrow.setText(baseType);
        if (!TextUtils.isEmpty(d.credit)) {
            currentCreditId = d.creditId;
            currentCreditName = d.credit;
            if (d.creditId > 0) {
                creditPillText.setText(d.credit + "  \u203a");
                creditPillText.setTextColor(V.accent());
                creditPill.setVisibility(View.VISIBLE);
            } else {
                eyebrow.setText(baseType + "  \u00b7  " + d.credit);
            }
        }

        facts = d;
        factsOf = it;
        showFacts.run();

        if (!TextUtils.isEmpty(d.overview)) {
            fullSynopsis = d.overview;
            synopsis.setText(d.overview);
            updateExpandableFocus(synopsis, fullSynopsis);
        } else if (TextUtils.isEmpty(fullSynopsis)) {
            synopsis.setText(Tr.s(R.string.ds_no_synopsis));
            updateExpandableFocus(synopsis, "");
        }

        if (!TextUtils.isEmpty(d.voteText)) {
            scoreVal.setText(d.voteText);
            scoreVal.setTextColor(V.accent());
            scoreSub.setText(d.voteCount > 0 ? Tr.n(R.plurals.ds_votes, (int) Math.min(d.voteCount, Integer.MAX_VALUE), NumberFormat.getIntegerInstance().format(d.voteCount)) : "");
            scoreBox.setVisibility(View.VISIBLE);
        }

        if (!TextUtils.isEmpty(d.trailerKey)) {
            currentTrailer = d.trailerKey;
            trailerBtn.setVisibility(View.VISIBLE);
        }

        // Clickable Top Cast portraits
        castRow.removeAllViews();
        if (!d.cast.isEmpty()) {
            castCol.setVisibility(View.VISIBLE);
            for (int i = 0; i < d.cast.size(); i++) {
                final Streaming.CastMember cm = d.cast.get(i);
                final LinearLayout c = U.col(act);
                c.setGravity(Gravity.CENTER_HORIZONTAL);
                c.setFocusable(cm.id > 0);
                c.setFocusableInTouchMode(cm.id > 0);
                c.setPadding(V.dp(2), V.dp(3), V.dp(2), V.dp(3));
                c.setClipChildren(false);
                c.setContentDescription(TextUtils.isEmpty(cm.role) ? cm.name : Tr.s(R.string.ds_cast_as, cm.name, cm.role));

                FrameLayout avWrap = new FrameLayout(act);
                avWrap.setClipChildren(false);
                FrameLayout av = new FrameLayout(act);
                av.setBackground(V.shape(0x1EFFFFFF, 20, 0));
                V.circle(av);
                TextView init = V.text(act, V.initials(cm.name), 11, 700, U.alpha(V.TEXT, 0.85f));
                init.setGravity(Gravity.CENTER);
                av.addView(init, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
                if (!TextUtils.isEmpty(cm.photoUrl)) {
                    final ImageView photo = V.image(act, ImageView.ScaleType.CENTER_CROP);
                    av.addView(photo, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
                    Img.load(act, cm.photoUrl, V.dp(44), Img.Lane.SHOWN, this, null, bm -> {
                        if (token == loadToken && bm != null) {
                            photo.setImageBitmap(bm);
                            init.setVisibility(View.GONE);
                        }
                    });
                }
                avWrap.addView(av, new FrameLayout.LayoutParams(V.dp(40), V.dp(40), Gravity.CENTER));

                final View ring = new View(act);
                GradientDrawable rg = V.shape(0, 23, 0);
                rg.setStroke(V.dp(1.5f), V.FOCUS);
                ring.setBackground(rg);
                ring.setAlpha(0f);
                avWrap.addView(ring, new FrameLayout.LayoutParams(V.dp(46), V.dp(46), Gravity.CENTER));

                c.addView(avWrap, new LinearLayout.LayoutParams(V.dp(46), V.dp(46)));

                final TextView nm = V.text(act, cm.name, 9, 600, U.alpha(V.TEXT, 0.90f));
                nm.setGravity(Gravity.CENTER);
                nm.setMaxLines(2); // first name and last name: one line cut most of them (1.9.2)
                nm.setEllipsize(TextUtils.TruncateAt.END);
                V.fitWords(nm, V.dp(64));
                c.addView(nm, lp(V.dp(64), U.WRAP, 0, 3, 0, 0));

                if (!TextUtils.isEmpty(cm.role)) {
                    TextView rl = V.text(act, cm.role, 8, 400, U.alpha(V.TEXT, 0.55f));
                    rl.setGravity(Gravity.CENTER);
                    rl.setSingleLine(true);
                    rl.setEllipsize(TextUtils.TruncateAt.END);
                    c.addView(rl, lp(V.dp(64), U.WRAP, 0, 1, 0, 0));
                }

                c.setOnFocusChangeListener((v, has) -> {
                    c.animate().scaleX(has ? 1.09f : 1f).scaleY(has ? 1.09f : 1f).setDuration(150).start();
                    ring.animate().alpha(has ? 1f : 0f).setDuration(140).start();
                    nm.setTextColor(has ? V.accent() : U.alpha(V.TEXT, 0.90f));
                });
                if (cm.id > 0) {
                    c.setTag(RET + "p:" + cm.id);
                    c.setOnClickListener(v -> navigateTo(new NavNode(cm.id, cm.name, cm.photoUrl, cm.role)));
                }
                c.setOnKeyListener(STAY_ON_DOWN);
                castRow.addView(c, lp(U.WRAP, U.WRAP, i == 0 ? 0 : 4, 0, 0, 0));
            }
        }

        fillStrip(d, col, token);
    }

    /**
     * Clickable More Like This posters (respects Poster Labels setting: 0=Off, 1=Focused only, 2=Always), and
     * before them the other films of the film's collection. A film in both shows once, in the collection.
     */
    private void fillStrip(Streaming.Details d, Streaming.Collection col, int token) {
        simRow.removeAllViews();
        showFranchise(col, token);
        List<Nuvio.Item> similar = new ArrayList<>();
        java.util.Set<Long> inCollection = new java.util.HashSet<>();
        if (col != null) for (Nuvio.Item f : col.films) inCollection.add(f.tmdbId);
        for (Nuvio.Item rec : d.similar) if (!inCollection.contains(rec.tmdbId)) similar.add(rec);
        addPosters(simRow, similar, null, token);
        if (!similar.isEmpty() || col != null) simCol.setVisibility(View.VISIBLE);
        simGroup.setVisibility(similar.isEmpty() ? View.GONE : View.VISIBLE);
        restoreReturnFocus(castRow, franchiseRow, simRow, creditPill);
    }

    /**
     * "More from <collection>" at the start of the strip (null: none). With it, each group has its own heading in the
     * strip; without it, More Like This keeps its fixed heading above the strip, as before 1.6.0.
     */
    private void showFranchise(Streaming.Collection col, int token) {
        franchiseRow.removeAllViews();
        boolean on = col != null && !col.films.isEmpty();
        franchiseCol.setVisibility(on ? View.VISIBLE : View.GONE);
        simCaps.setVisibility(on ? View.GONE : View.VISIBLE);
        simCapsInner.setVisibility(on ? View.VISIBLE : View.GONE);
        ((LinearLayout.LayoutParams) simScroll.getLayoutParams()).topMargin = on ? 0 : V.dp(5);
        ((LinearLayout.LayoutParams) simGroup.getLayoutParams()).leftMargin = on ? V.dp(14) : 0;
        simScroll.requestLayout();
        simScroll.scrollTo(0, 0);
        if (!on) return;
        franchiseCaps.setText(col.heading);
        addPosters(franchiseRow, col.films, col.notes, token);
    }

    /** Poster tiles into a row; {@code notes} (or null) replace a film's caption, e.g. its year when it isn't out yet. */
    private void addPosters(LinearLayout row, List<Nuvio.Item> items, List<String> notes, int token) {
        final int lblMode = U.prefs(act).getInt(U.P_POSTER_LABELS, 1);
        int pw = V.dp(56), ph = V.dp(lblMode == 0 ? 82 : 74), pad = V.dp(3);
        for (int i = 0; i < items.size(); i++) {
            final Nuvio.Item rec = items.get(i);
            if (lblMode == 0) {
                row.addView(posterTile(rec, pw, ph, pad, null, false, token), lp(pw + pad * 2, ph + pad * 2, i == 0 ? 0 : 6, 0, 0, 0));
            } else {
                LinearLayout col = U.col(act);
                col.setClipChildren(false);
                col.setGravity(Gravity.CENTER_HORIZONTAL);
                String note = notes == null || i >= notes.size() ? null : notes.get(i);
                final TextView cap = V.text(act, note != null ? note : rec.title, 8.2f, 600, U.alpha(V.TEXT, 0.90f));
                cap.setSingleLine(true);
                cap.setEllipsize(TextUtils.TruncateAt.END);
                cap.setGravity(Gravity.CENTER);
                cap.setAlpha(lblMode == 2 || note != null ? 0.85f : 0f);
                FrameLayout tile = posterTile(rec, pw, ph, pad, cap, lblMode == 1 && note == null, token);
                col.addView(tile, new LinearLayout.LayoutParams(pw + pad * 2, ph + pad * 2));
                col.addView(cap, lp(pw + pad * 2, U.WRAP, 0, 2, 0, 0));
                row.addView(col, lp(U.WRAP, U.WRAP, i == 0 ? 0 : 6, 0, 0, 0));
            }
        }
    }

    // ---------------------------------------------------------------- PERSON VIEW (Actor / Director)

    private void bindPerson(final NavNode node) {
        final int token = ++loadToken;
        if (personBackText != null) personBackText.setText(backLabel());
        personEyebrow.setTextColor(V.accent());
        personEyebrow.setText(TextUtils.isEmpty(node.personRole) ? Tr.s(R.string.ds_person) : node.personRole);
        personName.setText(node.personName);
        personBio.setText(Tr.s(R.string.ds_loading_bio));
        personInit.setText(V.initials(node.personName));
        fullBio = ""; // the person before's whole bio never opens under this name while this one's loads
        updateExpandableFocus(personBio, "");
        personInit.setVisibility(View.VISIBLE);
        personPhoto.setImageDrawable(null);
        personAllCredits.clear();
        personFilter = "all";
        personFilterRow.removeAllViews();
        personCreditsRow.removeAllViews();

        if (!TextUtils.isEmpty(node.personPhoto)) {
            Img.load(act, node.personPhoto, V.dp(120), bm -> {
                if (token == loadToken && bm != null) {
                    personPhoto.setImageBitmap(bm);
                    personInit.setVisibility(View.GONE);
                }
            });
        }

        personBackBtn.post(personBackBtn::requestFocus);

        final Context app = act.getApplicationContext();
        U.IO.execute(() -> {
            final Streaming.PersonDetails pd = Streaming.tmdbPerson(app, node.personId);
            U.MAIN.post(() -> {
                if (token != loadToken || !open) return;
                if (pd == null) {
                    personBio.setText(Tr.s(R.string.ds_no_bio_now));
                    return;
                }
                applyPerson(pd, token);
            });
        });
    }

    private void applyPerson(Streaming.PersonDetails pd, final int token) {
        if (!TextUtils.isEmpty(pd.name)) personName.setText(pd.name);
        List<String> eye = new ArrayList<>();
        if (!TextUtils.isEmpty(pd.department)) eye.add(pd.department);
        if (!TextUtils.isEmpty(pd.bornLine)) eye.add(pd.bornLine);
        personEyebrow.setText(eye.isEmpty() ? Tr.s(R.string.ds_cast_crew) : TextUtils.join("  \u00b7  ", eye));

        String bio = TextUtils.isEmpty(pd.biography) ? Tr.s(R.string.ds_no_bio_tmdb) : pd.biography.replace('\n', ' ').trim();
        fullBio = TextUtils.isEmpty(pd.biography) ? "" : pd.biography.trim();
        personBio.setText(bio);
        updateExpandableFocus(personBio, fullBio);

        if (!TextUtils.isEmpty(pd.photoUrl)) {
            Img.load(act, pd.photoUrl, V.dp(140), bm -> {
                if (token == loadToken && bm != null) {
                    personPhoto.setImageBitmap(bm);
                    personInit.setVisibility(View.GONE);
                }
            });
        }

        personAllCredits.clear();
        personAllCredits.addAll(pd.credits);
        personFilter = current != null && !TextUtils.isEmpty(current.savedFilter) ? current.savedFilter : "all";
        buildPersonFilters(token);
        renderPersonCredits(token, true);
    }

    private void buildPersonFilters(final int token) {
        personFilterRow.removeAllViews();
        int total = personAllCredits.size();
        if (total == 0) return;
        int movies = 0, series = 0, directed = 0;
        for (Nuvio.Item it : personAllCredits) {
            if ("series".equals(it.type)) series++;
            else movies++;
            if (it.directed) directed++;
        }
        List<String[]> tabs = new ArrayList<>();
        tabs.add(new String[] {"all", Tr.s(R.string.ds_filter_all, total)});
        if (movies > 0 && movies < total) tabs.add(new String[] {"movie", Tr.s(R.string.ds_filter_movies, movies)});
        if (series > 0 && series < total) tabs.add(new String[] {"series", Tr.s(R.string.ds_filter_series, series)});
        if (directed > 0 && directed < total) tabs.add(new String[] {"directing", Tr.s(R.string.ds_filter_directing, directed)});
        if (tabs.size() <= 1) return; // only one type — keep header minimal

        for (int i = 0; i < tabs.size(); i++) {
            final String fKey = tabs.get(i)[0];
            final String label = tabs.get(i)[1];
            final TextView chip = V.text(act, label, 9.5f, 600, V.TEXT);
            chip.setTag(fKey);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(V.dp(10), 0, V.dp(10), 0);
            chip.setFocusable(true);
            chip.setFocusableInTouchMode(true);
            styleFilterChip(chip, fKey.equals(personFilter), false);
            chip.setOnFocusChangeListener((v, has) -> {
                styleFilterChip(chip, fKey.equals(personFilter), has);
                chip.animate().scaleX(has ? 1.05f : 1f).scaleY(has ? 1.05f : 1f).setDuration(130).start();
            });
            chip.setOnClickListener(v -> {
                if (fKey.equals(personFilter)) return;
                personFilter = fKey;
                for (int k = 0; k < personFilterRow.getChildCount(); k++) {
                    View ch = personFilterRow.getChildAt(k);
                    if (ch instanceof TextView) {
                        String tk = String.valueOf(ch.getTag());
                        styleFilterChip((TextView) ch, tk.equals(personFilter), ch.hasFocus());
                    }
                }
                renderPersonCredits(token, false);
            });
            personFilterRow.addView(chip, lp(U.WRAP, V.dp(22), i == 0 ? 0 : 6, 0, 0, 0));
        }
    }

    private void styleFilterChip(TextView chip, boolean active, boolean focused) {
        if (focused) {
            GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[] {0x26FFFFFF, 0x6E0C1018});
            bg.setCornerRadius(V.dpf(11));
            bg.setStroke(Math.max(1, V.dp(1.5f)), V.FOCUS);
            chip.setBackground(bg);
            chip.setTextColor(V.TEXT);
        } else if (active) {
            GradientDrawable bg = V.shape(0x28FFFFFF, 11, 0);
            bg.setStroke(Math.max(1, V.dp(1.1f)), U.alpha(V.accent(), 0.72f));
            chip.setBackground(bg);
            chip.setTextColor(V.TEXT);
        } else {
            GradientDrawable bg = V.shape(0x14FFFFFF, 11, 0);
            bg.setStroke(Math.max(1, V.dp(0.8f)), 0x2EFFFFFF);
            chip.setBackground(bg);
            chip.setTextColor(U.alpha(V.TEXT, 0.72f));
        }
    }

    private void renderPersonCredits(final int token, boolean focusFirst) {
        personCreditsRow.removeAllViews();
        personCreditsScroll.scrollTo(0, 0);
        int pw = V.dp(72), ph = V.dp(104), pad = V.dp(3);
        View firstPoster = null;
        int shown = 0;
        for (int i = 0; i < personAllCredits.size(); i++) {
            final Nuvio.Item cr = personAllCredits.get(i);
            if ("movie".equals(personFilter) && "series".equals(cr.type)) continue;
            if ("series".equals(personFilter) && !"series".equals(cr.type)) continue;
            if ("directing".equals(personFilter) && !cr.directed) continue;
            String sub = !TextUtils.isEmpty(cr.year) ? cr.year + (!TextUtils.isEmpty(cr.rating) ? " \u00b7 " + cr.rating : "")
                    : (!TextUtils.isEmpty(cr.rating) ? cr.rating : cr.channel);
            LinearLayout col = U.col(act);
            col.setClipChildren(false);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView t = V.text(act, cr.title, 9.5f, 600, V.TEXT);
            View cardView = posterTile(cr, pw, ph, pad, t, false, token);
            col.addView(cardView, new LinearLayout.LayoutParams(pw + pad * 2, ph + pad * 2));
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setGravity(Gravity.CENTER);
            col.addView(t, lp(pw + pad * 2, U.WRAP, 0, 3, 0, 0));
            if (!TextUtils.isEmpty(sub)) {
                TextView s = V.text(act, sub, 8, 400, U.alpha(V.TEXT, 0.58f));
                s.setSingleLine(true);
                s.setEllipsize(TextUtils.TruncateAt.END);
                s.setGravity(Gravity.CENTER);
                col.addView(s, lp(pw + pad * 2, U.WRAP, 0, 1, 0, 0));
            }
            personCreditsRow.addView(col, lp(U.WRAP, U.WRAP, shown == 0 ? 0 : 8, 0, 0, 0));
            if (firstPoster == null) firstPoster = cardView;
            shown++;
        }
        if (focusFirst && !restoreReturnFocus(personCreditsRow) && firstPoster != null) {
            final View fp = firstPoster;
            fp.post(fp::requestFocus);
        }
    }

    // ---------------------------------------------------------------- shared pieces

    /** A poster; its {@code caption} (or null) passes by when it's cut off and you're on it, and only shows then if it {@code fades}. */
    private FrameLayout posterTile(final Nuvio.Item rec, int pw, int ph, int pad, final TextView caption, final boolean fades, final int token) {
        final FrameLayout wrap = new FrameLayout(act);
        wrap.setFocusable(true);
        wrap.setFocusableInTouchMode(true);
        wrap.setClipChildren(false);
        wrap.setContentDescription(rec.title);

        FrameLayout inner = new FrameLayout(act);
        inner.setBackground(V.shape(0x1EFFFFFF, 9, 0));
        V.round(inner, 9);
        final ImageView iv = V.image(act, ImageView.ScaleType.CENTER_CROP);
        inner.addView(iv, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        final TextView fb = V.text(act, rec.title, 8.5f, 600, U.alpha(V.TEXT, 0.85f));
        fb.setGravity(Gravity.CENTER);
        fb.setMaxLines(3);
        fb.setPadding(V.dp(4), 0, V.dp(4), 0);
        inner.addView(fb, new FrameLayout.LayoutParams(U.MATCH, U.WRAP, Gravity.CENTER));
        String artUrl = rec.tileArt();
        if (!TextUtils.isEmpty(artUrl)) {
            Img.load(act, artUrl, pw, Img.Lane.SHOWN, this, iv, bm -> {
                if (token == loadToken && bm != null) { iv.setImageBitmap(bm); fb.setVisibility(View.GONE); }
            });
        }
        wrap.addView(inner, new FrameLayout.LayoutParams(pw, ph, Gravity.CENTER));

        final View ring = new View(act);
        GradientDrawable rg = V.shape(0, 12, 0);
        rg.setStroke(V.dp(1.5f), V.FOCUS);
        ring.setBackground(rg);
        ring.setAlpha(0f);
        wrap.addView(ring, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        wrap.setOnFocusChangeListener((v, has) -> {
            wrap.animate().scaleX(has ? POSTER_ZOOM : 1f).scaleY(has ? POSTER_ZOOM : 1f).setDuration(150).start();
            ring.animate().alpha(has ? 1f : 0f).setDuration(140).start();
            if (fades) caption.animate().alpha(has ? 1f : 0f).setDuration(140).start();
            if (caption != null) V.marquee(caption, has);
        });
        wrap.setTag(RET + "t:" + rec.type + ":" + (rec.tmdbId > 0 ? Long.toString(rec.tmdbId) : rec.title));
        wrap.setOnClickListener(v -> navigateTo(new NavNode(rec)));
        wrap.setOnKeyListener(STAY_ON_DOWN);
        return wrap;
    }

    private LinearLayout pill(final boolean primary, int iconType, String label, TextView[] labelOut, View.OnClickListener onClick) {
        final LinearLayout p = U.row(act);
        p.setGravity(Gravity.CENTER_VERTICAL);
        p.setPadding(V.dp(14), 0, V.dp(15), 0);
        p.setFocusable(true);
        p.setFocusableInTouchMode(true);
        final GradientDrawable idleBg = V.shape(primary ? 0x26FFFFFF : 0x16FFFFFF, 17, 0);
        idleBg.setStroke(Math.max(1, V.dp(0.9f)), 0x44FFFFFF);
        p.setBackground(idleBg);
        if (iconType >= 0) {
            Icon ic = new Icon(act, iconType);
            p.addView(ic, new LinearLayout.LayoutParams(V.dp(11), V.dp(11)));
        }
        TextView tv = V.text(act, label, 11, 700, V.TEXT);
        if (labelOut != null && labelOut.length > 0) labelOut[0] = tv;
        p.addView(tv, lp(U.WRAP, U.WRAP, iconType >= 0 ? 7 : 0, 0, 0, 0));
        V.tint(p, V.TEXT);
        p.setOnFocusChangeListener((v, has) -> {
            if (has) {
                GradientDrawable foc = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[] {0x26FFFFFF, 0x6E0C1018});
                foc.setCornerRadius(V.dpf(17));
                foc.setStroke(Math.max(1, V.dp(1.5f)), V.FOCUS);
                p.setBackground(foc);
                V.tint(p, V.TEXT);
            } else {
                p.setBackground(idleBg);
                V.tint(p, U.alpha(V.TEXT, 0.80f));
            }
            p.animate().scaleX(has ? 1.04f : 1f).scaleY(has ? 1.04f : 1f).setDuration(V.FOCUS_MS).start();
        });
        p.setOnClickListener(onClick);
        return p;
    }

    private static LinearLayout.LayoutParams lp(int w, int h, float l, float t, float r, float b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(V.dp(l), V.dp(t), V.dp(r), V.dp(b));
        return p;
    }
}
