package com.vesper.home;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.AppOpsManager;
import android.app.role.RoleManager;
import android.app.usage.StorageStats;
import android.app.usage.StorageStatsManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.provider.Settings;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.TextUtils;
import android.text.format.Formatter;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Two-panel Home settings: floating Liquid Glass category rail + live detail pane. */
public class SettingsActivity extends Activity {
    static final String EXTRA_PHONE_SETUP = "open_phone_setup";
    static final String EXTRA_SETUP_CHECKLIST = "open_setup_checklist";
    static final String EXTRA_PAGE = "open_page";
    /** With EXTRA_PAGE "layout" (1.9.1, Home's pill at the top left): the highlight on this row (its title). */
    static final String EXTRA_ROW = "open_row";
    /** From Home's update notice (1.6.0): open on About &amp; updates and start the one-click update. */
    static final String EXTRA_INSTALL_UPDATE = "install_update";
    private SharedPreferences prefs;

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (U.isNetflixButton(e)) return true;
        if (e.getKeyCode() == KeyEvent.KEYCODE_SEARCH) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
                if (searchOpen()) startVoice();
                else if (!overlayOpen()) openSearch(true);
            }
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    /** Category entry for the left navigation rail (pure data, host-testable). */
    static final class Cat {
        final String id, label, subtitle;
        final int labelId, subtitleId, icon;
        Cat(String id, int label, int icon, int subtitle) {
            this.id = id;
            this.labelId = label;
            this.subtitleId = subtitle;
            this.label = Tr.t(label);
            this.icon = icon;
            this.subtitle = Tr.t(subtitle);
        }
    }

    static List<Cat> categories(boolean includeSetup) {
        List<Cat> out = new ArrayList<>();
        if (includeSetup) {
            out.add(new Cat("setup", R.string.page_setup, Icon.CHECK, R.string.page_setup_about));
        }
        out.add(new Cat("look", R.string.page_look, Icon.WALL, R.string.page_look_about));
        out.add(new Cat("layout", R.string.page_layout, Icon.SLIDERS, R.string.page_layout_about));
        out.add(new Cat("spotlight", R.string.page_spotlight, Icon.SUN, R.string.page_spotlight_about));
        out.add(new Cat("sources", R.string.page_sources, Icon.APPS, R.string.page_sources_about));
        out.add(new Cat("device", R.string.page_device, Icon.STORAGE, R.string.page_device_about));
        out.add(new Cat("backup", R.string.page_backup, Icon.BACKUP, R.string.page_backup_about));
        return out;
    }

    /** Profiles lives on the clickable card at the top of the rail, not as a second rail row (1.8.0). */
    static Cat profilesCategory() {
        return new Cat("profiles", R.string.page_profiles, Icon.USER, R.string.page_profiles_about);
    }

    static Cat findCategory(String id) {
        if ("profiles".equals(id)) return profilesCategory();
        for (Cat c : categories(true)) if (c.id.equals(id)) return c;
        return categories(false).get(0);
    }

    /** The category Settings showed last (this TV), so it opens there again. */
    static final String P_LAST_PAGE = "settings_page";
    /** Where Settings opens the first time: Home & ambient, not the theme and atmosphere picker. */
    static final String FIRST_PAGE = "layout";

    /**
     * This TV hides the setup checklist (GitHub #5, 1.6.1): it leaves the rail and Settings never opens on it by
     * itself, however many steps are done. Backup & updates → Setup checklist, Search settings and Home's own setup
     * request still open it. Only the switch at the bottom of the checklist sets it. This TV's, like
     * {@link #P_LAST_PAGE}: shared by every profile, never in a backup, and a restore leaves it as it is.
     */
    static final String P_HIDE_SETUP = "setup_hidden";

    /**
     * The checklist's Home button step: done once the service is on, and settled on a Fire TV, where it can't be
     * (Amazon keeps Home; its Accessibility page doesn't list Vesper). Otherwise a Fire TV opened Settings on the
     * checklist every time, for a step nobody can finish there. Pure.
     */
    static boolean homeButtonStepDone(boolean serviceOn, boolean fireTv) {
        return serviceOn || fireTv;
    }

    static String initialCategory(boolean setupChecklistExtra, String extraPage, int setupDoneCount, String lastPage) {
        return initialCategory(setupChecklistExtra, extraPage, setupDoneCount, lastPage, false);
    }

    static String initialCategory(boolean setupChecklistExtra, String extraPage, int setupDoneCount, String lastPage,
                                  boolean setupHidden) {
        if (setupChecklistExtra) return "setup";
        if ("profiles".equals(extraPage) || "add_profile".equals(extraPage)) return "profiles";
        if ("layout".equals(extraPage)) return "layout"; // from the pill at the top left (1.9.1)
        if (!setupHidden) {
            // A new TV opens on the checklist; with one step left (often Default home on a TV that uses the Home
            // button) Settings opens where you left off and the checklist waits in the rail with its 3/4.
            if (setupDoneCount < 3) return "setup";
            if ("setup".equals(lastPage)) return setupDoneCount < 4 ? "setup" : FIRST_PAGE; // a finished checklist leaves the rail
        }
        // 1.8.0: Live TV merged into Apps & Live TV ("sources"); Profiles stays reachable via the top card
        if ("livetv".equals(lastPage)) return "sources";
        if ("profiles".equals(lastPage)) return "profiles";
        // categories(false) has no checklist: hidden, a checklist left open last time opens the first page
        if (lastPage != null) for (Cat c : categories(false)) if (c.id.equals(lastPage)) return lastPage;
        return FIRST_PAGE; // the first time, or a category that's gone
    }

    /** Whether the rail shows the checklist when Settings opens. */
    static boolean setupInRail(boolean setupChecklistExtra, int setupDoneCount, boolean setupHidden) {
        return setupChecklistExtra || (!setupHidden && setupDoneCount < 4);
    }

    static boolean isPeekCategory(String catId) {
        return "look".equals(catId);
    }

    /** True when this setting is stored per profile (shown with the profile's name pill on multi-profile TVs). Pure. */
    static boolean isPersonalRow(String defId) {
        return "look.theme".equals(defId) || "look.finish".equals(defId) || "look.atmosphere".equals(defId)
                || "look.backdrop".equals(defId) || "look.reduced_motion".equals(defId)
                || "spotlight.source".equals(defId)
                || "spotlight.type".equals(defId) || "spotlight.rating".equals(defId)
                || "spotlight.speed".equals(defId) || "spotlight.refresh".equals(defId)
                || "spotlight.mix_fy".equals(defId) || "spotlight.for_you".equals(defId)
                || "spotlight.language".equals(defId) || "spotlight.shelf_lists".equals(defId);
    }

    /** Total hidden items across Continue watching, For you, apps and streaming services. Pure. */
    static int totalHidden(int cw, int fy, int apps, int services) {
        return Math.max(0, cw) + Math.max(0, fy) + Math.max(0, apps) + Math.max(0, services);
    }

    /** Right-hand summary on the Remote buttons row, including Shield's Netflix toggle when quieted. Pure. */
    static String remoteSummary(int count, boolean shield, boolean netflixOff) {
        String base = count <= 0 ? Tr.s(R.string.remote_none) : Tr.n(R.plurals.remote_count, count);
        return shield && netflixOff ? dot(base, Tr.s(R.string.remote_netflix_off)) : base;
    }

    private FrameLayout rootView, phoneOverlay, avatarOverlay, railProfileHost;
    private LinearLayout sheet, railCol, railList, detailCol, list;
    private ScrollView railScroll, scroll;
    private View phoneReturnFocus, avatarReturnFocus, statusRow, railSleepBtn, railSystemBtn;
    // Settings views behind the avatar picker, focus-blocked while it's open so the D-pad can't leave it.
    private final List<ViewGroup> avatarBlocked = new ArrayList<>();
    private final List<Integer> avatarSavedFocus = new ArrayList<>();
    private PhoneSetup phoneSetup;
    private GlassMenu glassMenu;
    private final List<Runnable> refreshers = new ArrayList<>();
    private final List<Runnable> railRefreshers = new ArrayList<>();
    private final List<TextView> sectionHeaders = new ArrayList<>();
    private final Map<String, View> railCatViews = new HashMap<>();
    private final Map<String, Icon> railCatIcons = new HashMap<>();
    private final Map<String, TextView> railCatLabels = new HashMap<>();
    private final List<View> railFocusOrder = new ArrayList<>();
    private int accent = 0xFFFFB36B;
    private Icon brandMark;
    private String page = "look";
    private boolean showSetupCat;
    private boolean peekActive;
    // True while the rail or the detail pane is being rebuilt: focus that lands on a rail row then is only parked.
    private boolean rebuilding;
    private TextView drawerTitle, detailSubtitle, peekBadge, helpText, paneHint, connectionLabel, statusValue, railSleepVal;
    private View closeButton;
    private Glass.Panel drawerGlass;
    private final Map<View, String> rowHelp = new HashMap<>();
    private boolean connectionReady, connectionLoading;
    private int connectionTotalCount, connectionNuvioCount;
    private String connectionDetail = Tr.s(R.string.cw_checking);

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        U.init(this);
        V.init(this);
        prefs = U.prefs(this);
        builtSize = V.size(this);
        builtFinish = Finish.kind;
        accent = V.cinemaAccent();
        registerValueGlyphs();

        FrameLayout root = new FrameLayout(this);
        rootView = root;
        behind = new BehindHome(this);
        root.addView(behind, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        Glass.register(behind); // a new blurred copy redraws it

        // Floating two-panel Liquid Glass sheet: leaves live Home artwork & dock softly breathing around the edges.
        sheet = U.row(this);
        drawerGlass = new Glass.Panel(sheet, 22f, glassTint(false), 235);
        sheet.setBackground(Finish.panel(sheet, U.f(22f), drawerGlass));
        sheet.setElevation(U.f(16));
        sheet.setClipChildren(false);
        sheet.setClipToPadding(false);
        root.addView(sheet, U.flp(V.panel(824), U.MATCH, Gravity.CENTER, 0, 28, 0, 28));

        // -------- Left Navigation Rail --------
        railCol = U.col(this);
        GradientDrawable railBg = new GradientDrawable();
        railBg.setColor(0x4606090F);
        float rPx = V.dpf(22f);
        railBg.setCornerRadii(new float[] {rPx, rPx, 0, 0, 0, 0, rPx, rPx});
        railCol.setBackground(railBg);
        railCol.setClipChildren(false);
        railCol.setClipToPadding(false);

        LinearLayout railHeader = U.col(this);
        // Keep the rail's vertical spacing at Normal so the checklist and six pages fit at Large too.
        // Text and horizontal dimensions still follow the chosen interface size.
        railHeader.setPadding(V.dp(16), V.dp(V.still(16)), V.dp(14), V.dp(V.still(12)));
        railHeader.setClipChildren(false);
        railHeader.setClipToPadding(false);

        LinearLayout brandRow = U.row(this);
        brandRow.setGravity(Gravity.CENTER_VERTICAL);
        brandMark = new Icon(this, Icon.VESPER_STAR); // the brand's evening star, in the current accent (buildRail keeps it in step)
        brandMark.setColor(accent);
        brandMark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        brandRow.addView(brandMark, U.llp(V.dp(12), V.dp(12), 0, 0, 6, 0));
        TextView brand = V.caps(this, Tr.s(R.string.rail_brand), 8.5f, 0x99F4F5F7);
        brand.setLetterSpacing(0.08f); // German, the longest, still fits one line beside "v1.9.2"
        brandRow.addView(brand, new LinearLayout.LayoutParams(0, U.WRAP, 1));
        TextView verPill = V.text(this, "v" + version(), 8f, 600, 0xB8F4F5F7);
        verPill.setPadding(V.dp(6), V.dp(2), V.dp(6), V.dp(2));
        verPill.setBackground(V.shape(0x16FFFFFF, 6, 0x1EFFFFFF));
        brandRow.addView(verPill, U.llp(U.WRAP, U.WRAP, 8, 0, 0, 0));
        railHeader.addView(brandRow, U.llp(U.MATCH, U.WRAP, 0, 0, 0, 10));

        railProfileHost = new FrameLayout(this);
        railProfileHost.setClipChildren(false);
        railProfileHost.setClipToPadding(false);
        railHeader.addView(railProfileHost, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
        railCol.addView(railHeader, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
        railCol.addView(hairline(0x16FFFFFF), new LinearLayout.LayoutParams(U.MATCH, 1));

        railScroll = new ScrollView(this);
        railScroll.setFocusable(false);
        railScroll.setVerticalScrollBarEnabled(false);
        railScroll.setVerticalFadingEdgeEnabled(true);
        railScroll.setFadingEdgeLength(U.s(26));
        railScroll.setClipToPadding(false);
        railList = U.col(this);
        railList.setPadding(V.dp(10), V.dp(V.still(8)), V.dp(10), V.dp(V.still(10)));
        railList.setClipChildren(false);
        railList.setClipToPadding(false);
        railScroll.addView(railList, new FrameLayout.LayoutParams(U.MATCH, U.WRAP));
        railScroll.addOnLayoutChangeListener((v, left, top, right, bottom, ol, ot, or, ob) ->
                v.setClipBounds(new Rect(-V.dp(16), 0, (right - left) + V.dp(16), bottom - top)));
        railCol.addView(railScroll, new LinearLayout.LayoutParams(U.MATCH, 0, 1));

        railCol.addView(hairline(0x16FFFFFF), new LinearLayout.LayoutParams(U.MATCH, 1));

        // Pinned quick footer: Sleep timer + Watch Next connection status
        LinearLayout railFooter = U.col(this);
        railFooter.setPadding(V.dp(10), V.dp(V.still(8)), V.dp(10), V.dp(V.still(11)));
        railFooter.setClipChildren(false);
        railFooter.setClipToPadding(false);
        railSystemBtn = buildRailSystemButton(); // 1.7.0: the TV's own settings, one press from anywhere in Settings
        railFooter.addView(railSystemBtn, U.llp(U.MATCH, V.dp(V.still(30)), 0, 0, 0, 2));
        railSleepBtn = buildRailSleepButton();
        railFooter.addView(railSleepBtn, U.llp(U.MATCH, V.dp(V.still(30)), 0, 0, 0, 6));
        connectionLabel = V.text(this, "", 8f, 400, U.alpha(V.TEXT, 0.56f));
        connectionLabel.setSingleLine(true);
        connectionLabel.setEllipsize(TextUtils.TruncateAt.END);
        connectionLabel.setPadding(V.dp(8), 0, V.dp(4), 0);
        connectionLabel.setVisibility(View.GONE); // only when something is wrong (1.9.2); the row Continue watching access tells the rest
        railFooter.addView(connectionLabel, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
        railCol.addView(railFooter, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));

        sheet.addView(railCol, new LinearLayout.LayoutParams(V.dp(258), U.MATCH));
        sheet.addView(hairline(0x1CFFFFFF), new LinearLayout.LayoutParams(1, U.MATCH));

        // -------- Right Detail Pane --------
        detailCol = U.col(this);
        detailCol.setClipChildren(false);
        detailCol.setClipToPadding(false);

        LinearLayout detailHeader = U.row(this);
        detailHeader.setGravity(Gravity.CENTER_VERTICAL);
        detailHeader.setPadding(V.dp(24), V.dp(16), V.dp(18), V.dp(12));
        LinearLayout titleStack = U.col(this);
        LinearLayout titleLine = U.row(this);
        titleLine.setGravity(Gravity.CENTER_VERTICAL);
        drawerTitle = V.text(this, Tr.s(R.string.page_look), 15.5f, 700, V.TEXT);
        drawerTitle.setSingleLine(true);
        drawerTitle.setEllipsize(TextUtils.TruncateAt.END);
        titleLine.addView(drawerTitle);
        titleStack.addView(titleLine);

        detailSubtitle = V.text(this, "", 9.2f, 400, U.alpha(V.TEXT, 0.60f));
        detailSubtitle.setSingleLine(true);
        detailSubtitle.setEllipsize(TextUtils.TruncateAt.END);
        titleStack.addView(detailSubtitle, U.llp(U.MATCH, U.WRAP, 0, 2, 0, 0));
        detailHeader.addView(titleStack, new LinearLayout.LayoutParams(0, U.WRAP, 1));

        peekBadge = V.text(this, Tr.s(R.string.peek_badge), 8.5f, 500, U.alpha(V.TEXT, 0.80f));
        peekBadge.setPadding(V.dp(8), V.dp(3), V.dp(8), V.dp(3));
        peekBadge.setBackground(V.shape(0x16FFFFFF, 99, 0x24FFFFFF));
        peekBadge.setVisibility(View.GONE);
        detailHeader.addView(peekBadge, U.llp(U.WRAP, U.WRAP, 8, 0, 8, 0));

        closeButton = drawerButton(Icon.CLOSE, Tr.s(R.string.close_settings), this::finish);
        closeButton.setFocusable(false);
        closeButton.setFocusableInTouchMode(false);
        detailHeader.addView(closeButton, new LinearLayout.LayoutParams(V.dp(24), V.dp(24)));
        detailCol.addView(detailHeader, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
        detailCol.addView(hairline(0x14FFFFFF), new LinearLayout.LayoutParams(U.MATCH, 1));

        ScrollView sv = new ScrollView(this);
        sv.setFocusable(false);
        sv.setVerticalScrollBarEnabled(true);
        sv.setScrollbarFadingEnabled(false);
        sv.setVerticalFadingEdgeEnabled(true);
        sv.setFadingEdgeLength(U.s(32));
        sv.setClipToPadding(false);
        list = U.col(this);
        list.setPadding(V.dp(22), V.dp(12), V.dp(22), V.dp(14));
        list.setClipChildren(false);
        list.setClipToPadding(false);
        sv.addView(list, new FrameLayout.LayoutParams(U.MATCH, U.WRAP));
        scroll = sv;
        sv.addOnLayoutChangeListener((v, left, top, right, bottom, ol, ot, or, ob) ->
                v.setClipBounds(new Rect(-V.dp(20), 0, (right - left) + V.dp(20), bottom - top)));
        detailCol.addView(sv, new LinearLayout.LayoutParams(U.MATCH, 0, 1));

        detailCol.addView(hairline(0x14FFFFFF), new LinearLayout.LayoutParams(U.MATCH, 1));

        LinearLayout helpBar = U.row(this);
        helpBar.setGravity(Gravity.CENTER_VERTICAL);
        helpBar.setPadding(V.dp(24), V.dp(6), V.dp(18), V.dp(6));
        GradientDrawable helpBg = new GradientDrawable();
        helpBg.setColor(0x28000000);
        helpBg.setCornerRadii(new float[] {0, 0, 0, 0, rPx, rPx, 0, 0});
        helpBar.setBackground(helpBg);
        helpText = V.text(this, "", 9.2f, 400, U.alpha(V.TEXT, 0.74f));
        helpText.setMaxLines(3);
        helpText.setEllipsize(TextUtils.TruncateAt.END);
        // Messages ("You're on the latest version") take the help text's place for a moment.
        FrameLayout helpFrame = new FrameLayout(this);
        helpFrame.addView(helpText, new FrameLayout.LayoutParams(U.MATCH, U.WRAP, Gravity.CENTER_VERTICAL));
        sayPill = new Say.Pill(this);
        helpFrame.addView(sayPill, new FrameLayout.LayoutParams(U.WRAP, U.WRAP, Gravity.CENTER_VERTICAL | Gravity.START));
        helpBar.addView(helpFrame, new LinearLayout.LayoutParams(0, U.MATCH, 1));
        paneHint = V.text(this, Tr.s(R.string.hint_edit), 8.2f, 500, U.alpha(V.TEXT, 0.62f));
        paneHint.setSingleLine(true);
        paneHint.setPadding(V.dp(8), V.dp(3), V.dp(8), V.dp(3));
        paneHint.setBackground(V.shape(0x14FFFFFF, 6, 0x1EFFFFFF));
        helpBar.addView(paneHint, U.llp(U.WRAP, U.WRAP, 12, 0, 0, 0));
        detailCol.addView(helpBar, new LinearLayout.LayoutParams(U.MATCH, V.dp(58)));

        sheet.addView(detailCol, new LinearLayout.LayoutParams(0, U.MATCH, 1));

        glassMenu = new GlassMenu(this, root);
        setContentView(root);

        boolean openSetupExtra = getIntent() != null && getIntent().getBooleanExtra(EXTRA_SETUP_CHECKLIST, false);
        String ep = getIntent() != null ? getIntent().getStringExtra(EXTRA_PAGE) : null;
        boolean autoAddProfile = "add_profile".equals(ep);
        boolean focusDetailOnEntry = openSetupExtra || "profiles".equals(ep) || autoAddProfile;
        final String row = "layout".equals(ep) && getIntent() != null ? getIntent().getStringExtra(EXTRA_ROW) : null;
        boolean setupHidden = prefs.getBoolean(P_HIDE_SETUP, false);
        showSetupCat = setupInRail(openSetupExtra, setupDoneCount(), setupHidden);
        final String back = reopenOn;
        reopenOn = null;
        if (reopenPlaces != null) places.putAll(reopenPlaces);
        if (reopenFolds != null) openFolds.addAll(reopenFolds);
        reopenPlaces = null;
        reopenFolds = null;
        root.getViewTreeObserver().addOnGlobalFocusChangeListener((was, now) -> {
            if (!rebuilding && now != null && now.getTag() instanceof String && isDescendantOf(now, list)) places.put(page, (String) now.getTag());
        });
        page = initialCategory(openSetupExtra, ep, setupDoneCount(), prefs.getString(P_LAST_PAGE, null), setupHidden);
        if (back != null) page = prefs.getString(P_LAST_PAGE, FIRST_PAGE); // built again at another size: the same page

        buildRail();
        selectCategory(page, false);
        V.unclip(sheet);
        // Now, not only in the next frame: Android gives a new screen's first focus to its topmost button. That's the
        // Profiles card, so Settings opened on Profiles every time and forgot the page you left (1.8.0).
        focusRailCategory(page);
        if (back != null) {
            postFocus(list, () -> focusRow(back));
        } else if (row != null && "layout".equals(page)) {
            postFocus(list, () -> focusRow(row)); // the row Home's pill asked for (1.9.1)
        } else if (focusDetailOnEntry) {
            postFocus(list, () -> focusRow(null));
        } else {
            postFocus(railList, () -> focusRailCategory(page));
        }
        if (getIntent() != null && getIntent().getBooleanExtra(EXTRA_PHONE_SETUP, false)) {
            root.post(this::showPhoneSetup);
        } else if (autoAddProfile) {
            root.post(this::startAddProfile);
        } else if (getIntent() != null && getIntent().hasExtra(EXTRA_INSTALL_UPDATE)) {
            long ticket = getIntent().getLongExtra(EXTRA_INSTALL_UPDATE, 0L);
            getIntent().removeExtra(EXTRA_INSTALL_UPDATE); // once: not again when Settings is rebuilt
            // Only Home's Install now: other apps can open Settings, but they can't start a download (Codex, RC4)
            if (Updater.takeInstallTicket(ticket)) root.post(this::installFromHome);
        }
        // Stremio add-on rows show what's in memory; on a cold start the saved manifests are read in the
        // background, and the rows are refreshed once they're in.
        if (!Addons.warmed(this)) {
            Addons.warmThen(this, () -> { if (!isFinishing() && !isDestroyed()) refreshAll(); });
        }
    }

    private View hairline(int color) {
        View v = new View(this);
        v.setBackgroundColor(color);
        return v;
    }

    private int glassTint(boolean peek) {
        return U.alpha(U.mix(0xFF0B0F18, accent, 0.08f), peek ? 0.56f : 0.72f);
    }

    private View drawerButton(int type, String label, Runnable action) {
        FrameLayout button = new FrameLayout(this);
        button.setFocusable(true);
        button.setFocusableInTouchMode(true);
        button.setContentDescription(label);
        Icon icon = new Icon(this, type);
        button.addView(icon, U.flp(V.dp(12), V.dp(12), Gravity.CENTER));
        button.setOnFocusChangeListener((view, focused) -> button.setBackground(focused ? V.cinemaSurface(true, 9) : null));
        button.setOnClickListener(view -> action.run());
        return button;
    }

    // Settings' messages show in the help bar under the detail pane, so they never cover a row of settings.
    private Say.Pill sayPill;

    /** Parts of one line, separated the way Settings does it; the separator stays out of the translations. */
    static String dot(String... parts) {
        return String.join("  \u00b7  ", parts);
    }

    /** Shows a short message in the help bar; at the bottom of the screen while something covers that. */
    private void say(CharSequence msg, int duration) {
        if (TextUtils.isEmpty(msg)) return;
        boolean covered = phoneOverlay != null || avatarOverlay != null || (glassMenu != null && glassMenu.isOpen())
                || (whatsNew != null && whatsNew.isOpen());
        if (sayPill == null || covered || isFinishing() || isDestroyed() || !hasWindowFocus()) {
            Say.show(this, msg, duration);
            return;
        }
        sayPill.say(msg, duration, helpText);
    }

    private boolean isDescendantOf(View v, ViewGroup parent) {
        if (v == null || parent == null) return false;
        for (View cur = v; cur != null; cur = cur.getParent() instanceof View ? (View) cur.getParent() : null) {
            if (cur == parent) return true;
        }
        return false;
    }

    private boolean isInRail(View v) { return isDescendantOf(v, railCol); }
    private boolean isInDetail(View v) { return isDescendantOf(v, detailCol); }

    /** What's new on demand (Home offers it once after an update); it leaves what Home has seen alone. */
    private WhatsNew.Card whatsNew;

    private void showWhatsNew() {
        if (whatsNew != null && whatsNew.isOpen()) return;
        final View back = getCurrentFocus();
        whatsNew = new WhatsNew.Card(this, rootView, false, new WhatsNew.Host() {
            @Override public void answered() {}
            @Override public void closed(boolean taken) {
                // now, before the card goes; the row is there unless the page was drawn again behind it
                if (back == null || !back.isAttachedToWindow() || !back.requestFocus()) focusRailCategory(page);
            }
        });
        whatsNew.show();
    }

    @Override public void onBackPressed() {
        cancelPendingFocus(); // Back wins over focus still on its way (say a search jump's)
        if (whatsNew != null && whatsNew.handleBack()) return;
        if (avatarOverlay != null) { closeAvatarOverlay(); return; }
        if (phoneOverlay != null) { closePhoneSetup(); return; }
        if (glassMenu != null && glassMenu.handleBack()) return;
        if (isInDetail(getCurrentFocus())) {
            focusRailCategory(page);
            return;
        }
        super.onBackPressed();
    }

    @Override protected void onDestroy() {
        cancelPendingFocus();
        stopAskingForButton();
        closeAvatarOverlay();
        closePhoneSetup();
        super.onDestroy();
    }

    @Override protected void onStart() {
        super.onStart();
        if (phoneSetup != null) phoneSetup.onTv = true;
    }

    @Override protected void onStop() {
        super.onStop();
        if (phoneSetup != null) phoneSetup.onTv = false;
        if (whatsNew != null) whatsNew.takenOver(); // the TV went to sleep, or another app came up
    }

    @Override protected void onResume() {
        super.onResume();
        HomeActivity.underSettings();
        if (behind != null) behind.invalidate(); // Home may have come back behind it (back from the TV's settings)
        songTopBack(); // back from Android's Notification access page (1.9.0)
        if (remeasureOnResume) {
            remeasureOnResume = false;
            if ("device".equals(page)) remeasure();
        }
        if (pendingInstallAfterPerm) {
            pendingInstallAfterPerm = false;
            if (getPackageManager().canRequestPackageInstalls()) { // Android 8 or later, always
                if (!Updater.launchInstaller(this)) {
                    say(Tr.s(R.string.upd_installer_failed), Toast.LENGTH_LONG);
                }
            }
        }
        // Listening first: an answer that lands while the dot is read still redraws it (Codex's beta.4 recheck)
        prefs.registerOnSharedPreferenceChangeListener(updaterKeys);
        refreshAll();
        updateConnectionStatus();
        checkForUpdates(false);
    }

    /**
     * "Press the button" only counts while Settings is in front. Anything that covers it, even a see-through window
     * that leaves it on screen, ends the question: the next press belongs to what's in front now (1.7.0). The
     * updater's redraws stop too (1.6.1).
     */
    @Override protected void onPause() {
        stopAskingForButton();
        super.onPause();
        prefs.unregisterOnSharedPreferenceChangeListener(updaterKeys);
        U.MAIN.removeCallbacks(updaterRefresh);
    }

    /**
     * While Settings is in front, whatever the updater learns redraws the dot and About & updates: also an answer to
     * an Install now or a check that an earlier Settings screen started, whose own callback no longer redraws
     * anything (1.6.1, Codex's beta.3 review). One redraw for the few keys a check writes at once. Kept in a field:
     * Android holds these listeners weakly.
     */
    private final Runnable updaterRefresh = () -> { if (!isFinishing() && !isDestroyed()) refreshAll(); };
    private final SharedPreferences.OnSharedPreferenceChangeListener updaterKeys = (p, key) -> {
        if (key == null || !key.startsWith("upd_")) return;
        U.MAIN.removeCallbacks(updaterRefresh);
        U.MAIN.post(updaterRefresh);
    };

    /** The interface size and finish this screen was built with (1.8.0), and the row to come back to once it's built again. */
    private int builtSize, builtFinish;
    private static String reopenOn;
    /**
     * The row you were last on, per page, for as long as Settings is open (1.9.1): Right from the page list goes back
     * to it. And the folds you opened. Built again at another size, Settings hands both on; a fresh visit starts anew.
     */
    private final Map<String, String> places = new HashMap<>();
    private final Set<String> openFolds = new HashSet<>();
    private static Map<String, String> reopenPlaces;
    private static Set<String> reopenFolds;

    /** Builds Settings again when it's no longer at the chosen size or finish; true when it does. Not under the phone setup card. */
    private boolean rebuilt() {
        if ((builtSize == V.size(this) && builtFinish == Finish.of(this)) || phoneOverlay != null || isFinishing() || isDestroyed()) return false;
        builtSize = V.size(this);
        builtFinish = Finish.of(this);
        View f = getCurrentFocus();
        if (isInDetail(f) && f.getTag() instanceof String) reopenOn = (String) f.getTag();
        reopenPlaces = new HashMap<>(places);
        reopenFolds = new HashSet<>(openFolds);
        Intent i = getIntent();
        if (i != null) { // asked for once, when Settings first opened
            i.removeExtra(EXTRA_PAGE);
            i.removeExtra(EXTRA_ROW);
            i.removeExtra(EXTRA_SETUP_CHECKLIST);
            i.removeExtra(EXTRA_PHONE_SETUP);
        }
        // what was just said ("Switched to…") would go with this screen: say it over the new one
        if (sayPill != null && sayPill.getVisibility() == View.VISIBLE) Toast.makeText(getApplicationContext(), sayPill.text.getText(), Toast.LENGTH_SHORT).show();
        recreate();
        return true;
    }

    private void refreshAll() {
        if (rebuilt()) return;
        for (Runnable r : railRefreshers) r.run();
        for (Runnable r : refreshers) r.run();
    }

    private void build() { build(true); }

    /** Rebuilds rail and current detail category; preserves focus pane unless resetFocus is requested. */
    private void build(boolean resetFocus) {
        final View cur = getCurrentFocus();
        final boolean wasRail = isInRail(cur);
        final Object tag = cur == null ? null : cur.getTag();
        buildRail();
        selectCategory(page, false);
        if (resetFocus) {
            scroll.scrollTo(0, 0);
            postFocus(railList, () -> focusRailCategory(page));
        } else if (wasRail) {
            postFocus(railList, () -> focusRailCategory(page));
        } else {
            postFocus(list, () -> focusRow(tag instanceof String ? (String) tag : null));
        }
    }

    // ------------------------------------------------------------------ Left Navigation Rail

    private View buildRailSleepButton() {
        final LinearLayout row = U.row(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(V.dp(8), 0, V.dp(8), 0);
        row.setFocusable(true);
        row.setFocusableInTouchMode(true);
        row.setTag(SettingsIndex.SLEEP.title());
        row.setBackground(V.shape(0, 10, 0));

        final Icon moon = new Icon(this, Icon.MOON);
        moon.setColor(U.alpha(V.TEXT, 0.72f));
        row.addView(moon, U.llp(V.dp(13), V.dp(13), 0, 0, 8, 0));

        TextView lab = V.text(this, SettingsIndex.SLEEP.title(), 10.5f, 500, U.alpha(V.TEXT, 0.90f));
        V.ellipsize(lab);
        row.addView(lab, new LinearLayout.LayoutParams(0, U.WRAP, 1));

        railSleepVal = V.text(this, Tr.s(R.string.off), 9.5f, 500, U.alpha(V.TEXT, 0.65f));
        railSleepVal.setSingleLine(true);
        railSleepVal.setEllipsize(TextUtils.TruncateAt.END);
        railSleepVal.setMaxWidth(V.dp(116));
        row.addView(railSleepVal, U.llp(U.WRAP, U.WRAP, 6, 0, 0, 0));

        row.setOnFocusChangeListener((v, has) -> {
            v.setBackground(has ? V.cinemaSurface(true, 10) : V.shape(0, 10, 0));
            if (has) {
                helpText.setText(SettingsIndex.SLEEP.help());
                paneHint.setText(Tr.s(R.string.hint_ok_cycle));
            }
        });
        row.setOnClickListener(v -> {
            nextSleep();
            refreshRailSleep();
        });
        row.setOnKeyListener((v, code, e) -> {
            if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_DOWN) return true;
            if (code == KeyEvent.KEYCODE_DPAD_RIGHT) { enterPage(); return true; }
            if (code == KeyEvent.KEYCODE_DPAD_UP) return stepRailFocus(row, -1);
            return false;
        });
        return row;
    }

    /** The TV's own settings at the foot of the rail, named as this TV names them (Shield, projector, others). */
    private View buildRailSystemButton() {
        final LinearLayout row = U.row(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(V.dp(8), 0, V.dp(8), 0);
        row.setFocusable(true);
        row.setFocusableInTouchMode(true);
        final String name = systemSettingsName();
        row.setTag(name);
        row.setBackground(V.shape(0, 10, 0));
        final Icon ic = new Icon(this, Icon.SLIDERS);
        ic.setColor(U.alpha(V.TEXT, 0.72f));
        row.addView(ic, U.llp(V.dp(13), V.dp(13), 0, 0, 8, 0));
        TextView lab = V.text(this, name, 10.5f, 500, U.alpha(V.TEXT, 0.90f));
        V.ellipsize(lab);
        row.addView(lab, new LinearLayout.LayoutParams(0, U.WRAP, 1));
        row.addView(V.text(this, "\u203a", 11f, 500, U.alpha(V.TEXT, 0.55f)), U.llp(U.WRAP, U.WRAP, 6, 0, 0, 0));
        row.setOnFocusChangeListener((v, has) -> {
            v.setBackground(has ? V.cinemaSurface(true, 10) : V.shape(0, 10, 0));
            ic.setColor(has ? accent : U.alpha(V.TEXT, 0.72f));
            if (has) {
                helpText.setText(Tr.s(R.string.rail_system_help, systemSettingsHelp()));
                paneHint.setText(Tr.s(R.string.hint_ok_open));
            }
        });
        row.setOnClickListener(v -> Apps.start(this, new Intent(Settings.ACTION_SETTINGS)));
        row.setOnKeyListener((v, code, e) -> {
            if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (code == KeyEvent.KEYCODE_DPAD_LEFT) return true;
            if (code == KeyEvent.KEYCODE_DPAD_RIGHT) { enterPage(); return true; }
            if (code == KeyEvent.KEYCODE_DPAD_UP) return stepRailFocus(row, -1);
            if (code == KeyEvent.KEYCODE_DPAD_DOWN) return stepRailFocus(row, 1);
            return false;
        });
        return row;
    }

    /** The TV's own settings as this TV calls them: Shield settings, Projector settings, or System settings. */
    private String systemSettingsName() {
        return SettingsIndex.shownTitle(SettingsIndex.SYSTEM, device());
    }

    private String systemSettingsHelp() {
        return U.isXgimi() ? Tr.s(R.string.system_projector_help) : SettingsIndex.SYSTEM.help();
    }

    private void refreshRailSleep() {
        if (railSleepVal == null) return;
        boolean on = Sleep.active(this);
        railSleepVal.setText(on ? Sleep.label(this) : Tr.s(R.string.off));
        railSleepVal.setTextColor(on ? accent : U.alpha(V.TEXT, 0.62f));
    }

    private void buildRail() {
        boolean was = rebuilding;
        rebuilding = true;
        try {
            // A profile switch, delete or theme change recomputes the accent: the header star follows it
            if (brandMark != null) brandMark.setColor(accent);
            buildRailRows();
        } finally {
            rebuilding = was;
        }
    }

    private void buildRailRows() {
        railList.removeAllViews();
        railProfileHost.removeAllViews();
        railRefreshers.clear();
        railCatViews.clear();
        railCatIcons.clear();
        railCatLabels.clear();
        railFocusOrder.clear();

        final List<Profiles.Profile> people = Profiles.list(this);
        final Profiles.Profile me = Profiles.active(this);
        final boolean several = people.size() > 1 && me != null;

        if (several) {
            final LinearLayout card = U.row(this);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(V.dp(8), V.dp(6), V.dp(8), V.dp(6));
            card.setFocusable(true);
            card.setFocusableInTouchMode(true);
            card.setTag(Tr.s(R.string.rail_active_profile));
            card.setBackground(V.shape(0x14FFFFFF, 11, 0x22FFFFFF));

            AvatarArt.AvatarView av = new AvatarArt.AvatarView(this);
            av.bind(this, me);
            av.setRing(true);
            card.addView(av, U.llp(V.dp(28), V.dp(28), 0, 0, 9, 0));

            LinearLayout meta = U.col(this);
            TextView name = V.text(this, me.name, 11.5f, 700, V.TEXT);
            V.ellipsize(name);
            meta.addView(name);
            final TextView sub = V.text(this, Tr.s(R.string.rail_active_theme, themeName()), 8.5f, 400, U.alpha(V.TEXT, 0.62f));
            V.ellipsize(sub);
            meta.addView(sub);
            card.addView(meta, new LinearLayout.LayoutParams(0, U.WRAP, 1));

            final TextView pill = V.text(this, Tr.s(R.string.page_profiles), 8.5f, 600, accent);
            pill.setPadding(V.dp(7), V.dp(3), V.dp(7), V.dp(3));
            pill.setBackground(V.shape(0x1AFFFFFF, 99, 0));
            card.addView(pill, U.llp(U.WRAP, U.WRAP, 6, 0, 0, 0));

            railRefreshers.add(() -> {
                sub.setText(Tr.s(R.string.rail_active_theme, themeName()));
                pill.setTextColor(accent);
            });
            wireRailCategory(card, profilesCategory());
            railProfileHost.addView(card, new FrameLayout.LayoutParams(U.MATCH, U.WRAP));
        } else {
            final LinearLayout solo = U.row(this);
            solo.setGravity(Gravity.CENTER_VERTICAL);
            solo.setPadding(V.dp(9), V.dp(6), V.dp(9), V.dp(6));
            solo.setFocusable(true);
            solo.setFocusableInTouchMode(true);
            solo.setTag(Tr.s(R.string.page_profiles));
            solo.setBackground(V.shape(0x0DFFFFFF, 10, 0x1AFFFFFF));

            final Icon ic = new Icon(this, Icon.USER);
            ic.setColor(U.alpha(V.TEXT, 0.62f));
            solo.addView(ic, U.llp(V.dp(14), V.dp(14), 0, 0, 9, 0));

            final TextView t = V.text(this, Tr.s(R.string.page_profiles), 11f, 500, U.alpha(V.TEXT, 0.85f));
            V.ellipsize(t);
            solo.addView(t, new LinearLayout.LayoutParams(0, U.WRAP, 1));

            final TextView hint = V.text(this, Tr.s(R.string.rail_badge_add) + " \u203a", 8.5f, 600, accent);
            railRefreshers.add(() -> hint.setTextColor(accent));
            solo.addView(hint, U.llp(U.WRAP, U.WRAP, 6, 0, 0, 0));

            wireRailCategory(solo, profilesCategory());
            railProfileHost.addView(solo, new FrameLayout.LayoutParams(U.MATCH, U.WRAP));
            railCatIcons.put("profiles", ic);
            railCatLabels.put("profiles", t);
        }

        addRailSearchRow();

        // 1.8.0: six clear pages with no rail section headers so the whole rail fits without scrolling
        for (final Cat c : categories(showSetupCat)) {
            addRailCategoryRow(c);
        }

        if (railSystemBtn != null) railFocusOrder.add(railSystemBtn);
        railFocusOrder.add(railSleepBtn);
        railRefreshers.add(this::refreshRailSleep);
        refreshRailSleep();
        updateRailSelectionStyle();
    }

    /** "Search settings" at the top of the rail (1.6.0): OK opens the search card. */
    private void addRailSearchRow() {
        final LinearLayout row = U.row(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(V.dp(9), 0, V.dp(9), 0);
        row.setFocusable(true);
        row.setFocusableInTouchMode(true);
        row.setTag(Tr.s(R.string.search_settings));
        row.setBackground(V.shape(0x0DFFFFFF, 10, 0x1AFFFFFF));
        final Icon ic = new Icon(this, Icon.SEARCH);
        ic.setColor(U.alpha(V.TEXT, 0.62f));
        row.addView(ic, U.llp(V.dp(14), V.dp(14), 0, 0, 9, 0));
        final TextView lab = V.text(this, Tr.s(R.string.search_settings), 11f, 500, U.alpha(V.TEXT, 0.72f));
        V.ellipsize(lab);
        row.addView(lab, new LinearLayout.LayoutParams(0, U.WRAP, 1));
        row.setOnFocusChangeListener((v, has) -> {
            v.setBackground(has ? V.cinemaSurface(true, 10) : V.shape(0x0DFFFFFF, 10, 0x1AFFFFFF));
            ic.setColor(has ? accent : U.alpha(V.TEXT, 0.62f));
            lab.setTextColor(has ? 0xFFFFFFFF : U.alpha(V.TEXT, 0.72f));
            if (has) {
                helpText.setText(Tr.s(R.string.search_help));
                paneHint.setText(Tr.s(R.string.hint_ok_search));
            }
        });
        row.setOnClickListener(v -> openSearch(false));
        row.setOnKeyListener((v, code, e) -> {
            if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (code == KeyEvent.KEYCODE_DPAD_LEFT) return true;
            if (code == KeyEvent.KEYCODE_DPAD_RIGHT) { enterPage(); return true; }
            if (code == KeyEvent.KEYCODE_DPAD_UP) return stepRailFocus(row, -1);
            if (code == KeyEvent.KEYCODE_DPAD_DOWN) return stepRailFocus(row, 1);
            return false;
        });
        railFocusOrder.add(row);
        railList.addView(row, U.llp(U.MATCH, V.dp(V.still(30)), 0, 0, 0, 2));
    }

    // ------------------------------------------------------------------ Search settings (1.6.0)

    private static final int REQ_VOICE = 42;
    /** The results on screen in the search card, in order. */
    private List<SettingsIndex.Def> searchHits = new ArrayList<>();

    private boolean searchOpen() {
        return glassMenu != null && glassMenu.isSearching();
    }

    private boolean overlayOpen() {
        return (glassMenu != null && glassMenu.isOpen()) || phoneOverlay != null || avatarOverlay != null
                || (whatsNew != null && whatsNew.isOpen());
    }

    /** Everything Search settings looks through: the settings, then the pages of the rail (plus Profiles). */
    private List<SettingsIndex.Def> searchable() {
        List<SettingsIndex.Def> all = new ArrayList<>(SettingsIndex.defs());
        if (!withRecommendations(googleHomeHere(), installed(TVREC))) all.remove(SettingsIndex.TV_RECS); // no row for it on this TV (Google TV)
        for (Cat c : categories(showSetupCat)) all.add(SettingsIndex.page(c.id, c.labelId, c.subtitleId));
        Cat prof = profilesCategory();
        all.add(SettingsIndex.page(prof.id, prof.labelId, prof.subtitleId));
        return all;
    }

    /** What this TV is and has, for search: "shield", "xgimi", and "hdmi" when it has HDMI inputs. */
    private String device() {
        String kind = U.isShield() ? "shield" : U.isXgimi() ? "xgimi" : "";
        return HomeActivity.hasHdmiInput(this) ? (kind + " hdmi").trim() : kind;
    }

    private void openSearch(boolean voice) {
        if (glassMenu == null) return;
        final List<SettingsIndex.Def> all = searchable();
        final String device = device();
        searchHits = new ArrayList<>();
        glassMenu.search(Tr.s(R.string.search_settings), Tr.s(R.string.search_hint),
                Tr.s(R.string.search_explain), voice,
                q -> {
                    searchHits = SettingsIndex.find(all, q, device, 6);
                    List<CharSequence> rows = new ArrayList<>();
                    for (SettingsIndex.Def d : searchHits) rows.add(resultText(d));
                    return rows;
                },
                idx -> {
                    if (idx >= 0 && idx < searchHits.size()) jumpTo(searchHits.get(idx));
                });
        if (voice) startVoice();
    }

    /** A result: its title, and under it (smaller) its page and help line. */
    private CharSequence resultText(SettingsIndex.Def d) {
        String detail;
        if (d.id.startsWith("page.")) detail = dot(Tr.s(R.string.search_page), d.help());
        else if (d == SettingsIndex.SYSTEM) detail = dot(Tr.s(R.string.search_rail_page), systemSettingsHelp()); // pinned in rail footer
        else if (deviceHelp(d) != null) detail = dot(findCategory(d.cat).label, deviceHelp(d)); // a Fire TV's own, as on screen
        else detail = d.detail("rail".equals(d.cat) ? Tr.s(R.string.search_rail_page) : findCategory(d.cat).label);
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(SettingsIndex.shownTitle(d, device()));
        int from = sb.length();
        sb.append('\n').append(detail);
        sb.setSpan(new android.text.style.RelativeSizeSpan(0.78f), from, sb.length(), 0);
        sb.setSpan(new android.text.style.ForegroundColorSpan(U.alpha(V.TEXT, 0.6f)), from, sb.length(), 0);
        return sb;
    }

    private void startVoice() {
        try {
            Intent vi = new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            vi.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            vi.putExtra(android.speech.RecognizerIntent.EXTRA_CALLING_PACKAGE, getPackageName());
            vi.putExtra(android.speech.RecognizerIntent.EXTRA_MAX_RESULTS, 1);
            vi.putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, Tr.s(R.string.voice_prompt_settings));
            startActivityForResult(vi, REQ_VOICE);
        } catch (Throwable t) { // no voice input on this TV: type instead
            if (searchOpen()) glassMenu.searchKeyboard();
        }
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_VOICE || !searchOpen()) return;
        java.util.ArrayList<String> said = res == RESULT_OK && data != null
                ? data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS) : null;
        if (said != null && !said.isEmpty()) glassMenu.searchFor(said.get(0));
        else glassMenu.searchKeyboard(); // cancelled or not heard: type it
    }

    /**
     * Opens the setting's page and puts focus on it. A row that only shows once another one is on (Temperature
     * after Weather) takes you to that one and says so; one that isn't on this TV right now opens its page.
     * Any focus still waiting to land from before is cancelled first, so it can't pull focus away again.
     */
    private void jumpTo(SettingsIndex.Def d) {
        cancelPendingFocus();
        if ("rail".equals(d.cat)) {
            View target = d == SettingsIndex.SYSTEM ? railSystemBtn : railSleepBtn;
            if (target != null) target.requestFocus();
            return;
        }
        if (!d.cat.equals(page)) selectCategory(d.cat, false); // builds the page now: its rows can be looked up
        View row = findRow(d);
        String note = null;
        // hidden until another setting is on: to that one, or to what that one waits for in turn
        for (SettingsIndex.Def of = d, p; row == null && of.parent != null && (p = SettingsIndex.byId(of.parent)) != null; of = p) {
            if (!p.cat.equals(page)) selectCategory(p.cat, false);
            row = findRow(p);
            if (row != null) note = of.needs();
        }
        if (row == null) note = Tr.s(R.string.search_not_here, SettingsIndex.shownTitle(d, device()));
        final View target = row;
        final String say = note;
        postFocus(list, () -> {
            if (target != null && target.isAttachedToWindow()) target.requestFocus();
            else focusRow(null);
            if (say != null) say(say, Toast.LENGTH_LONG);
        });
    }

    /** The row for {@code d} on the page on screen; a definition without a tag is the page's first row. */
    private View findRow(SettingsIndex.Def d) {
        List<String> tags = SettingsIndex.tags(d);
        if (tags.isEmpty()) {
            // Theme (and the Look page itself): the tile of the theme you have
            View v = SettingsIndex.THEME.cat.equals(page) ? findFocusable(list, "Theme:" + prefs.getString("theme", "ember")) : null;
            return v != null ? v : findFocusable(list, null);
        }
        for (String t : tags) {
            unfold(t);
            View v = t.endsWith(":") ? findByTagPrefix(list, t) : findFocusable(list, t);
            if (v != null) return v;
        }
        return null;
    }

    /** The selected focusable view whose tag starts with {@code prefix} ("Atmosphere:"), else the first. */
    private View findByTagPrefix(ViewGroup root, String prefix) {
        List<View> all = new ArrayList<>();
        collectFocusables(root, all);
        View first = null;
        for (View v : all) {
            if (!(v.getTag() instanceof String) || !((String) v.getTag()).startsWith(prefix)) continue;
            if (v.isSelected()) return v;
            if (first == null) first = v;
        }
        return first;
    }

    /**
     * Focus that waits for the next frame: one at a time, so a newer one (a search jump) cancels an older one, and
     * so do Back, another page and Settings closing (1.6.0-beta.3).
     */
    private final SettingsIndex.FocusLater focusLater = new SettingsIndex.FocusLater();
    private View pendingFocusHost;

    private void postFocus(View host, final Runnable r) {
        cancelPendingFocus();
        pendingFocusHost = host;
        host.post(focusLater.arm(r));
    }

    private void cancelPendingFocus() {
        Runnable waiting = focusLater.cancel();
        if (waiting != null && pendingFocusHost != null) pendingFocusHost.removeCallbacks(waiting);
        pendingFocusHost = null;
    }


    private void addRailCategoryRow(final Cat c) {
        final LinearLayout row = U.row(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(V.dp(9), 0, V.dp(9), 0);
        row.setFocusable(true);
        row.setFocusableInTouchMode(true);
        row.setTag(c.label);
        row.setBackground(V.shape(0, 10, 0));

        final Icon ic = new Icon(this, c.icon);
        ic.setColor(U.alpha(V.TEXT, 0.62f));
        row.addView(ic, U.llp(V.dp(14), V.dp(14), 0, 0, 9, 0));

        final TextView lab = V.text(this, c.label, 11f, 500, U.alpha(V.TEXT, 0.80f));
        V.ellipsize(lab);
        row.addView(lab, new LinearLayout.LayoutParams(0, U.WRAP, 1));

        final TextView badge = V.text(this, "", 8.5f, 600, U.alpha(V.TEXT, 0.58f));
        badge.setSingleLine(true);
        row.addView(badge, U.llp(U.WRAP, U.WRAP, 6, 0, 0, 0));

        railRefreshers.add(() -> {
            if ("setup".equals(c.id)) {
                badge.setText(setupDoneCount() + "/4");
                badge.setTextColor(setupDoneCount() >= 4 ? accent : U.alpha(V.TEXT, 0.62f));
            } else if ("backup".equals(c.id)) {
                badge.setText(hasUpdate() ? "\u25cf" : "");
                badge.setTextColor(accent);
            } else {
                badge.setText("");
            }
        });

        wireRailCategory(row, c);
        railCatIcons.put(c.id, ic);
        railCatLabels.put(c.id, lab);
        railList.addView(row, U.llp(U.MATCH, V.dp(V.still(32)), 0, 1, 0, 1));
    }

    /** A page's button in the rail (its row, or the Profiles card on top): focus shows the page, OK or Right goes into it. */
    private void wireRailCategory(final View row, final Cat c) {
        row.setOnFocusChangeListener((v, has) -> {
            if (has && rebuilding) { // only parked here while the panes are rebuilt: don't switch category
                updateRailSelectionStyle();
                return;
            }
            if (has) {
                if (!c.id.equals(page)) {
                    selectCategory(c.id, false);
                } else {
                    updateRailSelectionStyle();
                }
                helpText.setText(""); // the page's own line says it, under its title
                paneHint.setText(Tr.s(R.string.hint_edit));
            } else {
                updateRailSelectionStyle();
            }
        });
        row.setOnClickListener(v -> {
            if (!c.id.equals(page)) selectCategory(c.id, false);
            enterPage();
        });
        row.setOnKeyListener((v, code, e) -> {
            if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (code == KeyEvent.KEYCODE_DPAD_LEFT) return true;
            if (code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                if (!c.id.equals(page)) selectCategory(c.id, false);
                enterPage();
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_UP) return stepRailFocus(row, -1);
            if (code == KeyEvent.KEYCODE_DPAD_DOWN) return stepRailFocus(row, 1);
            return false;
        });
        railCatViews.put(c.id, row);
        railFocusOrder.add(row);
    }

    private boolean stepRailFocus(View current, int delta) {
        int idx = railFocusOrder.indexOf(current);
        if (idx < 0) return false;
        int next = idx + delta;
        if (next < 0 || next >= railFocusOrder.size()) return true; // stay cleanly inside the rail
        railFocusOrder.get(next).requestFocus();
        return true;
    }

    private void updateRailSelectionStyle() {
        for (Map.Entry<String, View> e : railCatViews.entrySet()) {
            String id = e.getKey();
            View v = e.getValue();
            boolean selected = id.equals(page);
            boolean focused = v.hasFocus();
            boolean isProfileCard = "profiles".equals(id);
            if (focused) v.setBackground(V.cinemaSurface(true, isProfileCard ? 11 : 10));
            else if (selected) v.setBackground(V.shape(0x18FFFFFF, isProfileCard ? 11 : 10, 0x26FFFFFF));
            else v.setBackground(isProfileCard ? V.shape(0x14FFFFFF, 11, 0x22FFFFFF) : V.shape(0, 10, 0));

            Icon ic = railCatIcons.get(id);
            if (ic != null) ic.setColor(selected || focused ? accent : U.alpha(V.TEXT, 0.58f));
            TextView lab = railCatLabels.get(id);
            if (lab != null) lab.setTextColor(selected || focused ? 0xFFFFFFFF : U.alpha(V.TEXT, 0.76f));
        }
    }

    private void focusRailCategory(String catId) {
        View target = railCatViews.get(catId);
        if (target == null && !railFocusOrder.isEmpty()) target = railFocusOrder.get(0);
        if (target != null) target.requestFocus();
    }


    // ------------------------------------------------------------------ Right Detail Pane

    private void selectCategory(String catId, boolean focusDetail) {
        cancelPendingFocus(); // focus waiting for the page shown until now mustn't land on this one
        if (!catId.equals(prefs.getString(P_LAST_PAGE, null))) prefs.edit().putString(P_LAST_PAGE, catId).apply();
        page = catId;
        if ("setup".equals(catId) && !showSetupCat) {
            showSetupCat = true;
            buildRail();
        }
        updateRailSelectionStyle();
        updatePeekMode();

        Cat cat = findCategory(catId);
        drawerTitle.setText(cat.label);
        detailSubtitle.setText(cat.subtitle);

        buildDetail();
        if (focusDetail) {
            postFocus(list, () -> focusRow(null));
        }
    }

    private void updatePeekMode() {
        boolean wantPeek = isPeekCategory(page);
        peekActive = wantPeek;
        peekBadge.setVisibility(wantPeek ? View.VISIBLE : View.GONE);
        // Only the glass gets lighter: moving the whole sheet made it jump sideways every time the rail passed Look.
        drawerGlass.setGlassTint(glassTint(wantPeek));
        // and the blurred Home behind steps aside, or "Live preview" would show nothing live (1.7.0)
        if (behind != null) behind.preview(wantPeek, prefs.getBoolean(U.P_REDUCED_MOTION, false));
    }

    /**
     * Rebuilds the detail pane. Removing the focused row makes Android hand focus to the first focusable view on
     * screen, which on a one-profile TV is a rail category, and its focus listener would switch category halfway
     * through this rebuild. So focus is parked on this category's rail row first; callers put it back on the row
     * they want afterwards (build(false), redrawStorage and the profile actions all do).
     */
    private void buildDetail() {
        boolean was = rebuilding;
        rebuilding = true;
        try {
            View park = railCatViews.get(page);
            if (park != null && isInDetail(getCurrentFocus())) park.requestFocus();
            buildDetailRows();
        } finally {
            rebuilding = was;
        }
    }

    private void buildDetailRows() {
        list.removeAllViews();
        refreshers.clear();
        sectionHeaders.clear();
        rowHelp.clear();
        foldOf.clear();
        applies.clear();
        statusValue = null;
        statusRow = null;

        if ("setup".equals(page)) {
            buildSetupChecklist();
        } else if ("look".equals(page)) {
            buildLook();
        } else if ("spotlight".equals(page)) {
            buildSpotlight();
        } else if ("profiles".equals(page)) {
            buildProfiles();
        } else if ("layout".equals(page)) {
            buildLayoutWeather();
        } else if ("sources".equals(page)) {
            buildSources();
        } else if ("device".equals(page)) {
            buildDevice();
        } else {
            buildBackupUpdates();
        }
        refreshAll();
        V.unclip(list);
        scroll.scrollTo(0, 0);
    }

    /** Look & feel: visual 4x2 Theme swatch grid + visual 4x2 Atmosphere pill grid (100% per-profile). */
    private void buildLook() {
        Profiles.Profile me = Profiles.active(this);
        final boolean several = Profiles.list(this).size() > 1 && me != null;
        final String who = several ? me.name : Tr.s(R.string.look_who_tv);

        final View[] themeTiles = new View[V.THEMES.length];
        final View[] atmoTiles = new View[8];
        final int[] gridCol = {0}; // the theme column Up last left for Finish; Down from that pill goes back to it
        final int[] atmoDownFrom = {-1}; // the bottom-row tile Down last left for Backdrop; Up goes back to it
        final int cols = 4;
        for (int i = 0; i < V.THEMES.length; i++) if (V.THEMES[i][0].equals(prefs.getString("theme", "ember"))) gridCol[0] = i % cols;

        // What the glass is made of (1.8.0): first on the page, a heading and three pills like the themes and
        // atmospheres below. As one plain row between the two grids it was easy to miss
        final int[] finVals = {Finish.FROST, Finish.CRYSTAL, Finish.BASALT};
        final View[] finPills = new View[finVals.length];
        final int[] finUp = {0, 1, 1, 2}; // the pill above each theme column
        final int[] finDown = {0, 1, 3};  // the theme column below each pill
        final TextView finVal = sectionWithValue(several ? dot(SettingsIndex.FINISH.title(), me.name) : SettingsIndex.FINISH.title(), "");
        LinearLayout finRow = U.row(this);
        finRow.setClipChildren(false);
        finRow.setClipToPadding(false);
        for (int i = 0; i < finVals.length; i++) {
            final int kind = finVals[i], at = i;
            final TextView pill = V.text(this, Finish.NAMES[kind], 10f, 600, V.TEXT);
            pill.setGravity(Gravity.CENTER);
            pill.setSingleLine(true);
            pill.setEllipsize(TextUtils.TruncateAt.END);
            pill.setPadding(V.dp(6), 0, V.dp(6), 0);
            pill.setFocusable(true);
            pill.setFocusableInTouchMode(true);
            pill.setTag(SettingsIndex.FINISH.tag() + Finish.NAMES[kind]); // "Finish:Crystal"
            final Runnable stylePill = () -> paintPill(pill, Finish.of(prefs.getInt(Finish.P_KIND, Finish.FROST)) == kind);
            refreshers.add(stylePill);
            pill.setOnFocusChangeListener((v, has) -> {
                stylePill.run();
                if (has) {
                    helpText.setText(SettingsIndex.FINISH.help());
                    paneHint.setText(dot(Tr.s(R.string.hint_ok_select),
                            at == 0 ? Tr.s(R.string.hint_left_categories) : Tr.s(R.string.hint_back_categories)));
                }
            });
            pill.setOnClickListener(v -> {
                prefs.edit().putInt(Finish.P_KIND, kind).apply();
                refreshAll(); // another finish builds Settings again, back on this pill
            });
            pill.setOnKeyListener((v, code, e) -> {
                if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                if (code == KeyEvent.KEYCODE_DPAD_LEFT) {
                    if (at == 0) focusRailCategory(page);
                    else finPills[at - 1].requestFocus();
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    if (at < finPills.length - 1) finPills[at + 1].requestFocus();
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
                    themeTiles[finUp[gridCol[0]] == at ? gridCol[0] : finDown[at]].requestFocus();
                    return true;
                }
                return code == KeyEvent.KEYCODE_DPAD_UP; // the top of the page
            });
            finPills[i] = pill;
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, V.dp(32), 1);
            if (i > 0) tp.leftMargin = V.dp(7);
            finRow.addView(pill, tp);
        }
        list.addView(finRow, U.llp(U.MATCH, U.WRAP, 0, 0, 0, 6));
        refreshers.add(() -> {
            finVal.setText(Finish.NAMES[Finish.of(prefs.getInt(Finish.P_KIND, Finish.FROST))]);
            finVal.setTextColor(accent);
        });

        // Section header with live current theme label
        final TextView themeVal = sectionWithValue(several ? dot(Tr.s(R.string.sec_theme), me.name) : Tr.s(R.string.sec_theme), themeName());

        LinearLayout themeGrid = U.col(this);
        themeGrid.setClipChildren(false);
        themeGrid.setClipToPadding(false);
        for (int r = 0; r < 2; r++) {
            LinearLayout row = U.row(this);
            row.setClipChildren(false);
            row.setClipToPadding(false);
            for (int c = 0; c < cols; c++) {
                final int idx = r * cols + c;
                final String[] th = V.THEMES[idx];
                final int col = c, rowIdx = r;
                final LinearLayout tile = U.row(this);
                tile.setGravity(Gravity.CENTER_VERTICAL);
                tile.setPadding(V.dp(9), V.dp(7), V.dp(8), V.dp(7));
                tile.setFocusable(true);
                tile.setFocusableInTouchMode(true);
                tile.setTag("Theme:" + th[0]);

                View dot = new View(this);
                int thAccent = android.graphics.Color.parseColor(th[3]);
                int thBg = android.graphics.Color.parseColor(th[2]);
                GradientDrawable dotBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] {thAccent, thBg});
                dotBg.setShape(GradientDrawable.OVAL);
                dotBg.setStroke(Math.max(1, V.dp(0.8f)), 0x55FFFFFF);
                dot.setBackground(dotBg);
                tile.addView(dot, U.llp(V.dp(15), V.dp(15), 0, 0, 8, 0));

                final TextView name = V.text(this, th[1], 10.5f, 500, V.TEXT);
                V.ellipsize(name);
                tile.addView(name, new LinearLayout.LayoutParams(0, U.WRAP, 1));

                final Runnable styleTile = () -> {
                    boolean sel = th[0].equals(prefs.getString("theme", "ember"));
                    boolean foc = tile.hasFocus();
                    if (foc) tile.setBackground(V.cinemaSurface(true, 10));
                    else if (sel) {
                        GradientDrawable g = V.shape(0x22FFFFFF, 10, thAccent);
                        g.setStroke(Math.max(2, V.dp(1.3f)), thAccent);
                        tile.setBackground(g);
                    } else tile.setBackground(V.shape(0x0EFFFFFF, 10, 0x1AFFFFFF));
                    name.setTextColor(sel || foc ? 0xFFFFFFFF : U.alpha(V.TEXT, 0.78f));
                };
                refreshers.add(styleTile);

                tile.setOnFocusChangeListener((v, has) -> {
                    styleTile.run();
                    if (has) {
                        helpText.setText(Tr.s(R.string.look_theme_help, th[1], who));
                        paneHint.setText(dot(Tr.s(R.string.hint_ok_apply),
                                col == 0 ? Tr.s(R.string.hint_left_categories) : Tr.s(R.string.hint_back_categories)));
                    }
                });
                tile.setOnClickListener(v -> {
                    applyTheme(th[0]);
                    themeVal.setText(themeName());
                });
                tile.setOnKeyListener((v, code, e) -> {
                    if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                    if (code == KeyEvent.KEYCODE_DPAD_LEFT) {
                        if (col == 0) focusRailCategory(page);
                        else themeTiles[idx - 1].requestFocus();
                        return true;
                    }
                    if (code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                        if (col < cols - 1) themeTiles[idx + 1].requestFocus();
                        return true;
                    }
                    if (code == KeyEvent.KEYCODE_DPAD_UP) {
                        if (rowIdx == 1) themeTiles[idx - cols].requestFocus();
                        else { gridCol[0] = col; finPills[finUp[col]].requestFocus(); }
                        return true;
                    }
                    if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
                        if (rowIdx == 0) themeTiles[idx + cols].requestFocus();
                        else atmoTiles[col].requestFocus();
                        return true;
                    }
                    return false;
                });

                themeTiles[idx] = tile;
                LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, V.dp(34), 1);
                if (c > 0) tp.leftMargin = V.dp(7);
                row.addView(tile, tp);
            }
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(U.MATCH, U.WRAP);
            if (r > 0) rp.topMargin = V.dp(7);
            themeGrid.addView(row, rp);
        }
        list.addView(themeGrid, U.llp(U.MATCH, U.WRAP, 0, 0, 0, 6));
        refreshers.add(() -> { themeVal.setText(themeName()); themeVal.setTextColor(accent); });

        // Atmosphere 4x2 pill grid
        final int[] atmoVals = {AtmosphereView.MODE_OFF, AtmosphereView.MODE_LIVE_WEATHER, AtmosphereView.MODE_SPECIAL_DAYS,
                AtmosphereView.MODE_CHRISTMAS, AtmosphereView.MODE_STORM, AtmosphereView.MODE_COSY,
                AtmosphereView.MODE_CINEMA, AtmosphereView.MODE_AUTUMN};
        final String[] atmoLabels = {Tr.s(R.string.off), Tr.s(R.string.atmo_live_weather), Tr.s(R.string.atmo_special_days), Tr.s(R.string.atmo_christmas),
                Tr.s(R.string.atmo_storm), Tr.s(R.string.atmo_cosy), Tr.s(R.string.atmo_cinema), Tr.s(R.string.atmo_autumn)};
        final TextView atmoVal = sectionWithValue(several ? dot(Tr.s(R.string.sec_atmosphere), me.name) : Tr.s(R.string.sec_atmosphere), "");

        LinearLayout atmoGrid = U.col(this);
        atmoGrid.setClipChildren(false);
        atmoGrid.setClipToPadding(false);
        for (int r = 0; r < 2; r++) {
            LinearLayout row = U.row(this);
            row.setClipChildren(false);
            row.setClipToPadding(false);
            for (int c = 0; c < cols; c++) {
                final int idx = r * cols + c;
                final int mode = atmoVals[idx];
                final String lab = atmoLabels[idx];
                final int col = c, rowIdx = r;

                final TextView pill = V.text(this, lab, 10f, 600, V.TEXT);
                pill.setGravity(Gravity.CENTER);
                pill.setSingleLine(true);
                pill.setEllipsize(TextUtils.TruncateAt.END);
                pill.setPadding(V.dp(6), 0, V.dp(6), 0);
                pill.setFocusable(true);
                pill.setFocusableInTouchMode(true);
                pill.setTag(SettingsIndex.ATMOSPHERE.tag() + lab); // "Atmosphere:Storm"

                final Runnable stylePill = () -> paintPill(pill, prefs.getInt(U.P_ATMOSPHERE, AtmosphereView.MODE_OFF) == mode);
                refreshers.add(stylePill);

                pill.setOnFocusChangeListener((v, has) -> {
                    stylePill.run();
                    if (has) {
                        String h = mode == AtmosphereView.MODE_LIVE_WEATHER && !prefs.getBoolean("weather", true)
                                ? Tr.s(R.string.atmo_needs_weather)
                                : Tr.s(R.string.atmo_help);
                        helpText.setText(h);
                        paneHint.setText(dot(Tr.s(R.string.hint_ok_select),
                                col == 0 ? Tr.s(R.string.hint_left_categories) : Tr.s(R.string.hint_back_categories)));
                    }
                });
                pill.setOnClickListener(v -> {
                    prefs.edit().putInt(U.P_ATMOSPHERE, mode).apply();
                    refreshAll();
                });
                pill.setOnKeyListener((v, code, e) -> {
                    if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
                    if (code == KeyEvent.KEYCODE_DPAD_LEFT) {
                        if (col == 0) focusRailCategory(page);
                        else atmoTiles[idx - 1].requestFocus();
                        return true;
                    }
                    if (code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                        if (col < cols - 1) atmoTiles[idx + 1].requestFocus();
                        return true;
                    }
                    if (code == KeyEvent.KEYCODE_DPAD_UP) {
                        if (rowIdx == 0) themeTiles[cols + col].requestFocus();
                        else atmoTiles[idx - cols].requestFocus();
                        return true;
                    }
                    if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
                        if (rowIdx == 0) {
                            atmoTiles[idx + cols].requestFocus();
                        } else {
                            // the page goes on below the grid (Backdrop, Your wallpapers): the next row down, if any
                            View below = android.view.FocusFinder.getInstance().findNextFocus(list, v, View.FOCUS_DOWN);
                            if (below != null && below.requestFocus()) atmoDownFrom[0] = col;
                        }
                        return true;
                    }
                    return false;
                });

                atmoTiles[idx] = pill;
                LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, V.dp(32), 1);
                if (c > 0) tp.leftMargin = V.dp(7);
                row.addView(pill, tp);
            }
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(U.MATCH, U.WRAP);
            if (r > 0) rp.topMargin = V.dp(7);
            atmoGrid.addView(row, rp);
        }
        list.addView(atmoGrid, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
        refreshers.add(() -> {
            int cur = prefs.getInt(U.P_ATMOSPHERE, AtmosphereView.MODE_OFF);
            int idx = indexOf(atmoVals, cur);
            Label fn = labelFns.get(U.P_ATMOSPHERE);
            atmoVal.setText(fn != null ? fn.of(cur, atmoLabels[idx]) : atmoLabels[idx]);
            atmoVal.setTextColor(accent);
        });

        section(Tr.s(R.string.sec_backdrop_mood));
        LinearLayout backdropRow = action(SettingsIndex.BACKDROP.title(), Tr.s(R.string.look_backdrop_help_for, who),
                this::backdropLabel, this::pickBackdrop, true);
        // Up goes back to the tile you came down from (left to Android, it picked the row's far end); before any,
        // to the one under the atmosphere in use. Left still returns cleanly to the rail.
        backdropRow.setOnKeyListener((v, code, e) -> {
            if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (code == KeyEvent.KEYCODE_DPAD_UP) {
                int col = atmoDownFrom[0] >= 0 ? atmoDownFrom[0]
                        : indexOf(atmoVals, prefs.getInt(U.P_ATMOSPHERE, AtmosphereView.MODE_OFF)) % cols;
                View tile = atmoTiles[atmoTiles.length - cols + col];
                return tile != null && tile.requestFocus();
            }
            if (code == KeyEvent.KEYCODE_DPAD_LEFT) { focusRailCategory(page); return true; }
            if (code == KeyEvent.KEYCODE_DPAD_RIGHT) return true;
            if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
                List<View> all = new ArrayList<>();
                collectFocusables(list, all);
                int idx = all.indexOf(backdropRow);
                if (idx >= 0 && idx + 1 < all.size()) { all.get(idx + 1).requestFocus(); return true; }
            }
            return false;
        });
        final View wallpapersRow = action(SettingsIndex.WALLPAPERS.title(), Tr.s(R.string.wall_help, Wallpapers.MAX),
                this::wallpapersLabel, this::wallpapersMenu);
        refreshers.add(() -> show(wallpapersRow, photosBackdrop())); // they do nothing behind films and series (1.9.1)
        toggle(SettingsIndex.ART_COLOURS, "art_colours", true);
        toggle(SettingsIndex.EVENING, "evening", true);
        toggle(SettingsIndex.BRIGHT, U.P_BRIGHT_SVC, false);
        section(Tr.s(R.string.sec_icons_motion));
        action(SettingsIndex.ICON_PACK, this::iconPackLabel, this::pickIconPack);
        toggle(SettingsIndex.REDUCED_MOTION, U.P_REDUCED_MOTION, false);
        toggle(SettingsIndex.INTRO, U.P_INTRO, true);
    }

    // ------------------------------------------------------------------ backdrop & wallpapers

    private boolean photosBackdrop() {
        return Wallpapers.MODE_PHOTOS.equals(prefs.getString(Wallpapers.P_MODE, Wallpapers.MODE_TITLES));
    }

    private String backdropLabel() {
        if (!photosBackdrop()) return Tr.s(R.string.films_series);
        return Wallpapers.count(this) > 0 ? SettingsIndex.WALLPAPERS.title() : Tr.s(R.string.backdrop_photos_none);
    }

    private String wallpapersLabel() {
        int n = Wallpapers.count(this);
        return n == 0 ? Tr.s(R.string.none) : Tr.n(R.plurals.on_this_tv, n);
    }

    private void pickBackdrop() {
        final boolean photos = photosBackdrop();
        String[] opts = {(photos ? "" : "\u2713  ") + Tr.s(R.string.films_series), (photos ? "\u2713  " : "") + SettingsIndex.WALLPAPERS.title()};
        glassMenu.show(SettingsIndex.BACKDROP.title(), opts, photos ? 1 : 0, which -> {
            prefs.edit().putString(Wallpapers.P_MODE, which == 1 ? Wallpapers.MODE_PHOTOS : Wallpapers.MODE_TITLES).apply();
            for (Runnable r : refreshers) r.run();
            if (which == 1 && Wallpapers.count(this) == 0) {
                say(Tr.s(R.string.wall_add_with_phone), Toast.LENGTH_LONG);
                showPhoneSetup();
            }
        });
    }

    private void wallpapersMenu() {
        final int n = Wallpapers.count(this);
        if (n == 0) { showPhoneSetup(); return; }
        glassMenu.show(SettingsIndex.WALLPAPERS.title(), Tr.s(R.string.count_of_max_tv, n, Wallpapers.MAX),
                new String[] {Tr.s(R.string.wall_add_remove), Tr.s(R.string.wall_remove_all)}, 1, which -> {
                    if (which == 0) {
                        showPhoneSetup();
                        return;
                    }
                    glassMenu.confirmDanger(Tr.n(R.plurals.wall_remove_all_q, n),
                            Tr.s(R.string.wall_remove_text), Tr.s(R.string.wall_remove_all_yes), () -> {
                                final android.content.Context app = getApplicationContext();
                                U.IO.execute(() -> {
                                    Wallpapers.removeAll(app);
                                    U.MAIN.post(() -> {
                                        say(Tr.s(R.string.wall_removed), Toast.LENGTH_SHORT);
                                        if (!isFinishing() && !isDestroyed()) for (Runnable r : refreshers) r.run();
                                    });
                                });
                            });
                });
    }

    /** A pill on Look & feel (Finish, Atmosphere): filled with the accent when it's the one in use, lit while focused. */
    private void paintPill(TextView pill, boolean sel) {
        boolean foc = pill.hasFocus();
        pill.setSelected(sel); // Search settings jumps to the one in use
        if (sel && foc) {
            GradientDrawable g = V.shape(accent, 10, 0xFFFFFFFF);
            g.setStroke(Math.max(2, V.dp(1.8f)), 0xFFFFFFFF);
            pill.setBackground(g);
            pill.setTextColor(V.INK);
        } else if (sel) {
            pill.setBackground(V.shape(accent, 10, accent));
            pill.setTextColor(V.INK);
        } else if (foc) {
            pill.setBackground(V.cinemaSurface(true, 10));
            pill.setTextColor(0xFFFFFFFF);
        } else {
            pill.setBackground(V.shape(0x0EFFFFFF, 10, 0x1AFFFFFF));
            pill.setTextColor(U.alpha(V.TEXT, 0.80f));
        }
    }

    private TextView sectionWithValue(String title, String initialValue) {
        LinearLayout row = U.row(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = V.caps(this, title, 8.5f, accent);
        t.setLetterSpacing(0.14f);
        sectionHeaders.add(t);
        row.addView(t, new LinearLayout.LayoutParams(0, U.WRAP, 1));
        TextView val = V.text(this, initialValue, 9.5f, 600, accent);
        val.setSingleLine(true);
        row.addView(val);
        list.addView(row, U.llp(U.MATCH, U.WRAP, 2, list.getChildCount() == 0 ? 0 : 14, 2, 8));
        return val;
    }

    /** The folds, by name (never shown). */
    private static final String FOLD_SPOT = "spotlight", FOLD_TV = "tv";

    /** Spotlight & feeds: Spotlight, For you, language & region side by side, and add-ons (1.8.0). */
    private void buildSpotlight() {
        section(Tr.s(R.string.sec_spotlight_fy));
        action(SettingsIndex.SPOT_SOURCE, () -> SpotSource.name(this), this::pickSpotSource);
        final int[] types = {0, 1, 2}, ratings = {0, 60, 65, 70, 75}, speeds = {8, 12, 20, 30, 60};
        final String[] typeNames = {Tr.s(R.string.films_series), Tr.s(R.string.films), Tr.s(R.string.series)};
        final String[] ratingNames = {Tr.s(R.string.rating_any), "6.0+ \u2605", "6.5+ \u2605", "7.0+ \u2605", "7.5+ \u2605"};
        final String[] speedNames = {Tr.s(R.string.unit_seconds, 8), Tr.s(R.string.unit_seconds, 12),
                Tr.s(R.string.unit_seconds, 20), Tr.s(R.string.unit_seconds, 30), Tr.s(R.string.unit_minutes, 1)};
        final View[] picks = new View[4], speed = new View[1];
        final View filters = fold(FOLD_SPOT, Tr.s(R.string.fold_spotlight), Tr.s(R.string.fold_spotlight_help),
                () -> dot(dot(typeNames[indexOf(types, prefs.getInt(U.P_SPOT_TYPE, 0), 0)],
                        ratingNames[indexOf(ratings, prefs.getInt(U.P_SPOT_MIN_RATING, 65), 65)]),
                        speedNames[indexOf(speeds, prefs.getInt(U.P_HERO_SECS, 12), 12)]), () -> {
            picks[0] = choice(SettingsIndex.SPOT_TYPE, U.P_SPOT_TYPE, 0, types, typeNames);
            picks[1] = choice(SettingsIndex.SPOT_RATING, U.P_SPOT_MIN_RATING, 65, ratings, ratingNames);
            speed[0] = choice(SettingsIndex.SPOT_SPEED, U.P_HERO_SECS, 12, speeds, speedNames);
            picks[2] = choice(SettingsIndex.SPOT_REFRESH, U.P_SPOT_REFRESH, 360,
                    new int[] {60, 180, 360, 720, 1440}, new String[] {Tr.n(R.plurals.hours, 1), Tr.n(R.plurals.hours, 3), Tr.n(R.plurals.hours, 6),
                            Tr.n(R.plurals.hours, 12), Tr.n(R.plurals.hours, 24)});
            picks[3] = toggle(SettingsIndex.MIX_FY, U.P_SPOT_MIX_FY, true);
        });
        refreshers.add(() -> { // these shape Vesper's picks; a list of your own shows as it is
            boolean own = SpotSource.own(this);
            for (View v : picks) show(v, !own);
            show(filters, !own);
            // with a list of your own only its speed is left to choose: no fold for one row
            if (own) foldOf.remove(speed[0]); else foldOf.put(speed[0], FOLD_SPOT);
            show(speed[0], true);
        });
        toggle(SettingsIndex.FOR_YOU, U.P_FY_ON, true);
        section(Tr.s(R.string.sec_lang_region));
        action(SettingsIndex.LANGUAGE, this::contentLangLabel, this::pickContentLang);
        action(SettingsIndex.REGION, this::contentRegionLabel, this::pickContentRegion);
        action(SettingsIndex.REGION2, this::secondRegionLabel, this::pickSecondRegion);
        section(Tr.s(R.string.sec_addons_shelf));
        // the same links Stremio and Nuvio use, read by Vesper itself: no Stremio app needed, so they aren't called
        // "Stremio add-ons" on screen
        action(SettingsIndex.ADDONS, this::addonsLabel, this::addonsMenu);
        action(SettingsIndex.SHELF_LISTS, this::shelfListsLabel, this::pickShelfLists);
    }

    /** Home & ambient: dock layout and its shelves, size, clock, weather and all four Ambient & screensaver settings (1.8.0). */
    private void buildLayoutWeather() {
        section(Tr.s(R.string.sec_layout));
        final boolean dock = prefs.getBoolean(U.P_CINEMA_DOCK, true);
        toggle(SettingsIndex.DOCK, U.P_CINEMA_DOCK, true);
        final View oneShelf = toggle(SettingsIndex.ONE_SHELF, U.P_ONE_SHELF, true); // 1.8.2: only with the dock, kept while it's off
        final View listShelves = toggle(SettingsIndex.LIST_SHELVES, U.P_LIST_SHELVES, false); // 1.9.2: only with one shelf at a time
        toggle(SettingsIndex.SERVICES, U.P_SERVICES, true); // 1.9.2: the whole shelf, GitHub #21
        final View dockShape = choice(SettingsIndex.DOCK_SHAPE, U.P_DOCK_SHAPE, Dock.SQUARE, new int[] {Dock.SQUARE, Dock.ROUND, Dock.WIDE, Dock.PILL},
                new String[] {Tr.s(R.string.dock_square), Tr.s(R.string.dock_round), Tr.s(R.string.dock_wide), Tr.s(R.string.dock_pill)}); // 1.9.2
        final View appsFirst = toggle(SettingsIndex.APPS_FIRST, U.P_APPS_FIRST, true);
        choice(SettingsIndex.UI_SIZE, V.P_SIZE, V.NORMAL, V.sizes(dock), dock
                ? new String[] {Tr.s(R.string.size_compact), Tr.s(R.string.size_normal), Tr.s(R.string.size_large)}
                : new String[] {Tr.s(R.string.size_compact), Tr.s(R.string.size_normal)});
        choice(SettingsIndex.POSTER_LABELS, U.P_POSTER_LABELS, 1,
                new int[] {0, 1, 2}, new String[] {Tr.s(R.string.off), Tr.s(R.string.labels_focused), Tr.s(R.string.labels_always)});
        choice(SettingsIndex.EDGE, "edge", 64, new int[] {48, 64, 80, 96},
                new String[] {Tr.s(R.string.size_small), Tr.s(R.string.size_medium), Tr.s(R.string.size_large), Tr.s(R.string.size_extra_large)});
        if (HomeActivity.hasHdmiInput(this)) toggle(SettingsIndex.HDMI, U.P_HDMI_BUTTON, true); // 1.7.0
        section(Tr.s(R.string.sec_clock_weather));
        toggle(SettingsIndex.CLOCK_24H, U.P_CLOCK_24H, true);
        toggle(SettingsIndex.CLOCK_DATE, U.P_CLOCK_DATE, false); // 1.9.1
        toggle(SettingsIndex.WEATHER, "weather", true);
        final View tempUnit = boolChoice(SettingsIndex.TEMP_UNIT, U.P_TEMP_F, false, "\u00b0C", "\u00b0F");
        final View weatherLoc = action(SettingsIndex.WEATHER_PLACE, () -> Weather.locationValue(prefs), this::chooseWeatherLocation);
        songTopRow(SettingsIndex.NOW_PLAYING); // 1.9.0
        section(Tr.s(R.string.sec_ambient_saver));
        choice(SettingsIndex.AMBIENT, U.P_AMBIENT_MIN, 0,
                new int[] {0, 5, 10, 20, 30}, new String[] {Tr.s(R.string.never), Tr.s(R.string.unit_minutes, 5), Tr.s(R.string.unit_minutes, 10),
                        Tr.s(R.string.unit_minutes, 20), Tr.s(R.string.unit_minutes, 30)});
        // 1.7.0: a Fire TV's own answers (seen 13 Dec): Amazon's screensaver always shows, and Amazon's home always stays
        action(SettingsIndex.SCREENSAVER.title(), rowHelp(SettingsIndex.SCREENSAVER), this::screensaverValue, this::tvScreensaver);
        final View ambientArt = toggle(SettingsIndex.AMBIENT_ART, U.P_AMBIENT_ART, true);
        final View ambientClock = toggle(SettingsIndex.AMBIENT_CLOCK, U.P_AMBIENT_CLOCK, true);
        refreshers.add(() -> {
            boolean dockNow = prefs.getBoolean(U.P_CINEMA_DOCK, true);
            appsFirst.setVisibility(dockNow ? View.GONE : View.VISIBLE);
            oneShelf.setVisibility(dockNow ? View.VISIBLE : View.GONE);
            dockShape.setVisibility(dockNow ? View.VISIBLE : View.GONE);
            listShelves.setVisibility(dockNow && prefs.getBoolean(U.P_ONE_SHELF, true) ? View.VISIBLE : View.GONE);
            if (dockNow != dock) U.MAIN.post(() -> { // Large comes or goes
                // another size first, while the switch still has the focus to come back to
                if (page.equals("layout") && !isFinishing() && !isDestroyed() && !rebuilt()) build(false);
            });
            // the TV's screensaver follows these two as well, also with Ambient mode after at Never
            boolean ambient = prefs.getInt(U.P_AMBIENT_MIN, 0) > 0 || ambientIsScreensaver();
            ambientArt.setVisibility(ambient ? View.VISIBLE : View.GONE);
            ambientClock.setVisibility(ambient ? View.VISIBLE : View.GONE);
            boolean wxOn = prefs.getBoolean("weather", true);
            tempUnit.setVisibility(wxOn ? View.VISIBLE : View.GONE);
            weatherLoc.setVisibility(wxOn ? View.VISIBLE : View.GONE);
        });
    }

    /** Apps & Live TV: player, Continue watching, Live TV and one collapsed Hidden items row (1.8.0). */
    private void buildSources() {
        section(Tr.s(R.string.sec_players));
        action(SettingsIndex.PLAYER, () -> Glyphs.with(Glyphs.appIcon(this, U.playerPkg(this), U.s(15)), playerChoiceLabel()), this::pickPlayerChoice);
        toggle(SettingsIndex.FILL, U.P_HERO_FILL, true);
        final View fillApps = action(SettingsIndex.FILL_APPS, this::fillAppsLabel, this::pickFillApps); // 1.7.0
        toggle(SettingsIndex.OPENED, U.P_OPENED, true); // 1.9.2
        buildNuvioStatus();
        section(Tr.s(R.string.sec_livetv));
        toggle(SettingsIndex.LIVE_HOME, U.P_LIVE_HOME, true);
        final View liveOpens = action(SettingsIndex.LIVE_OPENS, this::liveOpensLabel, this::pickLiveOpens); // 1.7.0
        action(SettingsIndex.GUIDE, null, () -> startActivity(new Intent(this, GuideActivity.class)));
        // never shows the link itself: playlist links usually contain a login
        final LinearLayout plRow = action(SettingsIndex.PLAYLIST.title(), playlistHelp(), this::playlistValue, this::playlistMenu);
        final View nuvioLive = action(SettingsIndex.NUVIO_LIVE, null, this::installLiveTv);
        section(Tr.s(R.string.sec_hidden));
        action(SettingsIndex.HIDDEN_ITEMS, this::hiddenItemsLabel, this::openHiddenItemsMenu);
        refreshers.add(() -> {
            show(fillApps, prefs.getBoolean(U.P_HERO_FILL, true));
            show(liveOpens, prefs.getBoolean(U.P_LIVE_HOME, true));
            // both are for Vesper's own guide (1.9.1); a playlist that's set up keeps its row, the only place to take it off
            boolean ownGuide = Apps.liveTvApp(this) == null;
            show(plRow, ownGuide || Playlist.configured(this));
            show(nuvioLive, ownGuide);
            String h = playlistHelp();
            rowHelp.put(plRow, h);
            if (plRow.hasFocus()) helpText.setText(h);
        });
    }

    private CharSequence hiddenItemsLabel() {
        int n = totalHidden(hiddenCwCount(), ForYou.hiddenCount(this), hiddenCount(), hiddenServicesCount());
        return n == 0 ? Tr.s(R.string.none) : Tr.n(R.plurals.hidden_count, n);
    }

    private void openHiddenItemsMenu() {
        final int cw = hiddenCwCount();
        final int fy = ForYou.hiddenCount(this);
        final int apps = hiddenCount();
        final int svcs = hiddenServicesCount();
        String[] opts = {
                dot(Tr.s(R.string.hidden_cw_item), Tr.n(R.plurals.hidden_count, cw)),
                dot(Tr.s(R.string.hidden_fy_item), Tr.n(R.plurals.hidden_count, fy)),
                dot(Tr.s(R.string.hidden_apps_item), Tr.n(R.plurals.hidden_count, apps)),
                dot(Tr.s(R.string.hidden_services_item), Tr.n(R.plurals.hidden_count, svcs)),
        };
        glassMenu.show(SettingsIndex.HIDDEN_ITEMS.title(), SettingsIndex.HIDDEN_ITEMS.help(), opts, -1, which -> {
            if (which == 0) {
                if (cw == 0) say(Tr.s(R.string.hidden_none_here), Toast.LENGTH_SHORT);
                else unhideAllContinue();
            } else if (which == 1) {
                if (fy == 0) say(Tr.s(R.string.hidden_none_here), Toast.LENGTH_SHORT);
                else unhideAllForYou();
            } else if (which == 2) {
                if (apps == 0) say(Tr.s(R.string.hidden_none_here), Toast.LENGTH_SHORT);
                else unhideAll();
            } else if (which == 3) {
                if (svcs == 0) say(Tr.s(R.string.hidden_none_here), Toast.LENGTH_SHORT);
                else unhideAllServices();
            }
            for (Runnable r : refreshers) r.run();
        });
    }

    // ------------------------------------------------------------------ icon packs

    private String iconPackLabel() {
        if (IconPacks.selected(this).isEmpty()) return Tr.s(R.string.none);
        String l = IconPacks.selectedLabel(this);
        return l == null ? Tr.s(R.string.value_not_installed) : l;
    }

    private void pickIconPack() {
        final List<IconPacks.Pack> packs = IconPacks.installed(this);
        final String cur = IconPacks.selected(this);
        if (packs.isEmpty() && cur.isEmpty()) {
            say(Tr.s(R.string.icons_none_installed), Toast.LENGTH_LONG);
            return;
        }
        String[] opts = new String[packs.size() + 1];
        int focus = 0;
        opts[0] = (cur.isEmpty() ? "\u2713  " : "") + Tr.s(R.string.icons_none_own);
        for (int i = 0; i < packs.size(); i++) {
            boolean on = packs.get(i).pkg.equals(cur);
            if (on) focus = i + 1;
            opts[i + 1] = (on ? "\u2713  " : "") + packs.get(i).label;
        }
        glassMenu.show(SettingsIndex.ICON_PACK.title(), opts, focus, which -> {
            String pkg = which == 0 ? "" : packs.get(which - 1).pkg;
            if (pkg.equals(cur)) return;
            IconPacks.select(this, pkg);
            say(which == 0 ? Tr.s(R.string.icons_back_own) : Tr.s(R.string.icons_updating, packs.get(which - 1).label),
                    Toast.LENGTH_SHORT);
            for (Runnable r : refreshers) r.run();
        });
    }

    // ------------------------------------------------------------------ Stremio add-ons

    private String addonsLabel() {
        List<Addons.Addon> l = Addons.list(this);
        if (l.isEmpty()) return Tr.s(R.string.none);
        List<String> names = new ArrayList<>();
        List<Addons.Health> health = new ArrayList<>();
        for (Addons.Addon a : l) {
            names.add(a.name);
            health.add(Addons.health(a));
        }
        return withProblems(TextUtils.join(", ", names), health);
    }

    /** "A, B  ·  1 with a problem" (1.6.0): from requests Vesper made anyway; details in the add-on's own menu. */
    private static String withProblems(String names, List<Addons.Health> health) {
        String p = Addons.Health.problems(health);
        return p.isEmpty() ? names : names + "  \u00b7  " + p;
    }

    private String shelfListsLabel() {
        int n = Addons.shelfLists(this).size();
        if (n > 0) return Tr.s(R.string.count_of_max, n, Addons.MAX_SHELF);
        return Addons.homeLists(this).isEmpty() ? Tr.s(R.string.none) : Tr.s(R.string.value_pick);
    }

    /** Your add-ons: pick one to reload or remove it, or add one with your phone. */
    private void addonsMenu() {
        final List<Addons.Addon> list = Addons.list(this);
        if (list.isEmpty()) { showPhoneSetup(); return; }
        final List<String> opts = new ArrayList<>();
        for (Addons.Addon a : list) opts.add(Addons.health(a).failing() ? dot(a.name, Tr.s(R.string.addon_problem)) : a.name);
        if (list.size() < Addons.MAX) opts.add(Tr.s(R.string.addon_add_phone));
        glassMenu.show(SettingsIndex.ADDONS.title(), dot(Tr.s(R.string.count_of_max_tv, list.size(), Addons.MAX), Tr.s(R.string.addons_links_private)),
                opts.toArray(new String[0]), -1, which -> {
                    if (which >= list.size()) showPhoneSetup();
                    else addonMenu(list.get(which));
                });
    }

    private void addonMenu(final Addons.Addon a) {
        Stremio.Manifest m = Addons.manifest(this, a);
        // not in memory yet (a cold start reads it in the background) is something else than not on the TV
        String use = m != null ? Addons.uses(m) : Addons.warmed(this) ? Tr.s(R.string.addon_not_loaded) : Tr.s(R.string.addon_reading);
        // 1.6.0: how it has been doing, from the requests Vesper made anyway (never a check of its own)
        use = Addons.Health.describe(Addons.health(a), System.currentTimeMillis()) + (use.isEmpty() ? "" : "\n" + use);
        // its film and series lists are picked for the Watchlist shelf right here, not only under Lists from add-ons
        final boolean lists = m != null && Addons.homeCount(m) > 0;
        String[] opts = lists ? new String[] {Tr.s(R.string.addon_pick_lists), Tr.s(R.string.reload_now), Tr.s(R.string.remove_from_tv)}
                : new String[] {Tr.s(R.string.reload_now), Tr.s(R.string.remove_from_tv)};
        final int first = lists ? 1 : 0; // where Reload now is
        glassMenu.show(a.name, use, opts, first + 1, which -> {
            if (lists && which == 0) {
                pickShelfLists(Addons.firstHomeKey(this, a));
                return;
            }
            if (which == first) {
                reloadAddon(a);
                return;
            }
            glassMenu.confirmDanger(Tr.s(R.string.remove_name_q, a.name), Addons.removeText(m),
                    Tr.s(R.string.remove), () -> {
                        final android.content.Context app = getApplicationContext();
                        U.IO.execute(() -> {
                            Addons.remove(app, a.fp); // also clears its saved lists, a few files
                            U.MAIN.post(() -> {
                                say(Tr.s(R.string.addon_removed, a.name), Toast.LENGTH_SHORT);
                                if (!isFinishing() && !isDestroyed()) for (Runnable r : refreshers) r.run();
                            });
                        });
                    });
        });
    }

    private boolean addonReloading;

    private void reloadAddon(final Addons.Addon a) {
        if (addonReloading) return;
        addonReloading = true;
        say(Tr.s(R.string.addon_reloading, a.name), Toast.LENGTH_SHORT);
        final android.content.Context app = getApplicationContext();
        U.IO.execute(() -> {
            String msg;
            try {
                Stremio.Manifest m = Addons.reload(app, a);
                String use = Addons.uses(m);
                msg = use.isEmpty() ? Tr.s(R.string.addon_reloaded, m.name) : Tr.s(R.string.addon_reloaded_use, m.name, use);
            } catch (Stremio.Failure f) {
                msg = Tr.s(R.string.addon_reload_failed, a.name, f.getMessage()); // never contains the link
            }
            final String text = msg;
            U.MAIN.post(() -> {
                addonReloading = false;
                say(text, Toast.LENGTH_LONG);
                if (!isFinishing() && !isDestroyed()) for (Runnable r : refreshers) r.run();
            });
        });
    }

    /** Where the spotlight's titles come from: Vesper's picks, or one list of your own (this profile; 1.8.0). */
    private void pickSpotSource() {
        if (afterAddonsRead(this::pickSpotSource)) return;
        final List<String> keys = new ArrayList<>(Arrays.asList(SpotSource.PICKS, SpotSource.CW, SpotSource.WL));
        final List<String> names = new ArrayList<>(Arrays.asList(Tr.s(R.string.spot_source_picks), Tr.s(R.string.hm_cw), Tr.s(R.string.hm_watchlist)));
        for (Addons.HomeList h : Addons.homeLists(this)) {
            keys.add(h.key);
            names.add(h.name + "  \u00b7  " + h.addonName);
        }
        // a list whose add-on isn't read can't be shown here, so nothing is ticked; one that's gone means Vesper's picks
        final int now = SpotSource.own(this) ? keys.indexOf(SpotSource.of(prefs)) : 0;
        if (now >= 0) names.set(now, "\u2713  " + names.get(now));
        glassMenu.show(SettingsIndex.SPOT_SOURCE.title(), names.toArray(new String[0]), Math.max(0, now), which -> {
            prefs.edit().putString(U.P_SPOT_SOURCE, keys.get(which)).apply();
            refreshAll();
        });
    }

    /** Film and series lists of your add-ons: tick up to three as sides of the Watchlist shelf (this profile). */
    /** A picker waits for the add-ons to be read (a cold start); one press opens it once. */
    private boolean pickerWaiting;

    /** True when the add-ons aren't all read yet: {@code open} runs once they are. */
    private boolean afterAddonsRead(final Runnable open) {
        if (Addons.warmed(this)) return false;
        if (pickerWaiting) return true;
        pickerWaiting = true;
        Addons.warmThen(this, () -> {
            pickerWaiting = false;
            if (!isFinishing() && !isDestroyed()) open.run();
        });
        return true;
    }

    private void pickShelfLists() {
        pickShelfLists(null);
    }

    /** Opens the picker on every add-on's lists (never on part of them), focused on {@code focusKey} if it's there. */
    private void pickShelfLists(final String focusKey) {
        if (afterAddonsRead(() -> pickShelfLists(focusKey))) return;
        final List<Addons.HomeList> all = Addons.homeLists(this);
        if (all.isEmpty()) {
            if (!Addons.any(this)) showPhoneSetup();
            else say(Tr.s(R.string.shelf_no_lists), Toast.LENGTH_LONG);
            return;
        }
        int focus = 0;
        for (int i = 0; i < all.size(); i++) if (all.get(i).key.equals(focusKey)) focus = i;
        showShelfPicker(all, focus);
    }

    private void showShelfPicker(final List<Addons.HomeList> all, int focus) {
        // what the picker shows is every add-on's lists as of now (pickShelfLists waits for them all to be read)
        final int shownRev = Addons.revision(this);
        final List<String> picked = Addons.parseShelf(prefs.getString(Addons.P_SHELF, ""));
        // numbered among the picks still there: one of a removed add-on stays saved (it's dropped at the next pick)
        // but holds no number, so a single tick doesn't read "2"
        List<String> live = Addons.keepPicked(this, picked);
        final List<String> numbered = live != null ? live : picked;
        String[] opts = new String[all.size() + 1];
        for (int i = 0; i < all.size(); i++) {
            Addons.HomeList h = all.get(i);
            int at = numbered.indexOf(h.key);
            opts[i] = (at >= 0 ? "\u2713 " + (at + 1) + "   " : "") + h.name + "  \u00b7  " + h.addonName;
        }
        opts[all.size()] = Tr.s(R.string.done);
        glassMenu.show(SettingsIndex.SHELF_LISTS.title(), opts, Math.max(0, Math.min(focus, opts.length - 1)), which -> {
            if (which >= all.size()) return;
            String k = all.get(which).key;
            List<String> now = Addons.parseShelf(prefs.getString(Addons.P_SHELF, ""));
            // a list of a removed add-on doesn't hold a place; one of an add-on not read (yet) does
            List<String> kept = Addons.revision(this) == shownRev ? Addons.keepPicked(this, now) : null;
            if (kept == null) {
                // the add-ons changed while the picker was open (added, reloaded, removed, restored), or aren't all
                // read: nothing is ticked or dropped; the picker opens again on the lists as they are now
                say(Tr.s(R.string.shelf_changed), Toast.LENGTH_SHORT);
                pickShelfLists(k);
                return;
            }
            now = kept;
            if (now.contains(k)) {
                now.remove(k);
            } else if (now.size() >= Addons.MAX_SHELF) {
                say(Tr.s(R.string.shelf_full, Addons.MAX_SHELF), Toast.LENGTH_SHORT);
            } else {
                now.add(k);
            }
            Addons.saveShelf(this, now);
            for (Runnable r : refreshers) r.run();
            showShelfPicker(all, which); // stays open for the next tick
        });
    }

    /** Device & remote: Home screen & button, Remote buttons, Storage, and TV tweaks (1.8.0). */
    private void buildDevice() {
        final boolean fireTv = fireTv();
        section(Tr.s(R.string.sec_home_remote));
        action(SettingsIndex.HOME_SCREEN.title(), rowHelp(SettingsIndex.HOME_SCREEN),
                () -> homeScreenLabel(vesperIsHome(), vesperA11yOn(), fireTv), this::homeScreenMenu);
        action(SettingsIndex.REMOTE.title(), rowHelp(SettingsIndex.REMOTE), this::remoteButtonsValue, this::remoteButtons);

        section(U.isXgimi() ? Tr.s(R.string.sec_projector_changes) : Tr.s(R.string.sec_tv_tweaks));
        action(SettingsIndex.BEDTIME, this::bedtimeValue, this::pickBedtime);
        fold(FOLD_TV, Tr.s(R.string.fold_tv), Tr.s(R.string.fold_tv_help), () -> Tr.s(R.string.storage_free_of,
                Formatter.formatShortFileSize(this, freeBytes()), Formatter.formatShortFileSize(this, Math.max(1L, totalBytes()))), this::buildTweaks);
        action(SettingsIndex.UNINSTALL.title(), rowHelp(SettingsIndex.UNINSTALL),
                null, fireTv ? this::uninstallOnFireTv : this::uninstallVesperSafely);
    }

    /** In the fold: storage, and what Vesper can change on the TV itself. */
    private void buildTweaks() {
        buildStorageRows();
        action(SettingsIndex.DNS, () -> dnsOn() ? Tr.s(R.string.dns_on) : Tr.s(R.string.off), () -> {
            final boolean on = dnsOn();
            final String prof = U.prefs(this).getString("nextdns_id", "");
            if (!on && !U.isValidNextDnsId(prof)) {
                say(Tr.s(R.string.dns_needs_profile), Toast.LENGTH_LONG);
                return;
            }
            final String host = prof + ".dns.nextdns.io";
            // another private DNS on the TV (AdGuard, Cloudflare…): turning this on replaces it, and the question says so (Codex)
            final String other = on ? null : otherDns(Settings.Global.getString(getContentResolver(), "private_dns_mode"),
                    Settings.Global.getString(getContentResolver(), "private_dns_specifier"));
            confirmRun(on ? Tr.s(R.string.dns_off_title) : Tr.s(R.string.dns_on_title),
                    on ? Tr.s(R.string.dns_off_text)
                       : other != null ? Tr.s(R.string.dns_replace_text, other) : Tr.s(R.string.dns_on_text),
                    () -> on ? "settings delete global private_dns_mode; settings delete global private_dns_specifier"
                             : "settings put global private_dns_specifier " + host + "; settings put global private_dns_mode hostname",
                    () -> on ? !dnsOn() : (dnsOn() && host.equals(Settings.Global.getString(getContentResolver(), "private_dns_specifier"))),
                    null);
        });
        if (U.isXgimi()) {
            action(SettingsIndex.POWER, () -> fullOff() ? Tr.s(R.string.power_full) : Tr.s(R.string.power_quick), () -> {
                final boolean full = fullOff();
                confirmRun(full ? Tr.s(R.string.power_quick_title) : Tr.s(R.string.power_full_title),
                        full ? Tr.s(R.string.power_quick_text)
                             : Tr.s(R.string.power_full_text),
                        () -> full ? "settings delete system power_key_definition" : "settings put system power_key_definition 1",
                        () -> full ? !fullOff() : fullOff(),
                        null);
            });
        }
        action(SettingsIndex.ANIMATION, () -> fastAnim() ? Tr.s(R.string.anim_fast) : Tr.s(R.string.anim_normal), () -> {
            final boolean fast = fastAnim();
            confirmRun(fast ? Tr.s(R.string.anim_normal_title) : Tr.s(R.string.anim_fast_title),
                    Tr.s(R.string.anim_text),
                    () -> fast ? "settings put global window_animation_scale 1.0; settings put global transition_animation_scale 1.0; settings delete global animator_duration_scale"
                               : "settings put global window_animation_scale 0.5; settings put global transition_animation_scale 0.5; settings put global animator_duration_scale 0.5",
                    () -> fast ? !fastAnim() : fastAnim(),
                    null);
        });
        // Android TV's, for its launcher; Google TV has none or a stub the system keeps off, so the switch would do nothing there
        if (withRecommendations(googleHomeHere(), installed(TVREC))) {
            action(SettingsIndex.TV_RECS, () -> enabled(TVREC) ? Tr.s(R.string.on) : Tr.s(R.string.off), () -> {
                final boolean on = enabled(TVREC);
                confirmRun(on ? Tr.s(R.string.recs_off_title) : Tr.s(R.string.recs_on_title),
                        Tr.s(R.string.recs_text),
                        () -> (on ? "pm disable-user --user 0 " : "pm enable ") + TVREC,
                        () -> on ? !enabled(TVREC) : enabled(TVREC),
                        null);
            });
        }
        action(SettingsIndex.NETWORK, null, () -> {
            if (!Apps.start(this, new Intent(Settings.ACTION_WIFI_SETTINGS))) Apps.start(this, new Intent(Settings.ACTION_SETTINGS));
        });
    }

    /** Combines Default home app, Home button (Accessibility) and ADB Home screen into one clean menu (1.8.0). */
    private void homeScreenMenu() {
        final boolean fireTv = fireTv();
        final boolean goBack = offersGoBack(vesperIsHome(), vesperA11yOn());
        String defVal = vesperChosenHome() ? "Vesper" : Tr.s(R.string.value_set);
        String btnVal = amazonKeepsHome() ? getString(R.string.homebtn_firetv_value) : (vesperA11yOn() ? Tr.s(R.string.on) : Tr.s(R.string.value_open));
        String adbLabel = goBack ? Tr.s(R.string.home_menu_adb_back) : Tr.s(R.string.home_menu_adb_make);
        List<String> opts = new ArrayList<>(Arrays.asList(
                dot(Tr.s(R.string.set_device_default_home), defVal),
                dot(Tr.s(R.string.set_device_home_button), btnVal)));
        final boolean adbRow = !(fireTv && goBack); // a Fire TV has no Google TV home screen to go back to
        if (adbRow) opts.add(adbLabel);
        // 1.9.2: only here, and only on a TV where Home still ends in Vesper with it (or where it's on already)
        if (volumeFixOffered(vesperA11yOn(), fireTv, HomeActivity.hasHdmiInput(this), U.isShield(), defaultHomeHere(), getPackageName(), volumeFixOn()))
            opts.add(dot(Tr.s(R.string.volume_fix), volumeFixOn() ? Tr.s(R.string.on) : Tr.s(R.string.off)));
        glassMenu.show(SettingsIndex.HOME_SCREEN.title(), rowHelp(SettingsIndex.HOME_SCREEN), opts.toArray(new String[0]), -1, which -> {
            if (which == 0) {
                requestDefaultHomeRole();
            } else if (which == 1) {
                if (fireTv) fireTvHomeButton();
                else openGuidedAccessibility();
            } else if (which == 2 && adbRow) {
                toggleAdbHomeScreen();
            } else {
                if (volumeFixOn()) setVolumeFix(false);
                else glassMenu.confirm(Tr.s(R.string.volume_fix), fireTv ? Tr.s(R.string.volume_fix_firetv_text) : Tr.s(R.string.volume_fix_text), Tr.s(R.string.check_turn_on), () -> setVolumeFix(true));
            }
        });
    }

    // ---- "Fix for holding Volume" (1.9.2, GitHub #5 and #19): the Home button service leaves every button to the TV

    private boolean volumeFixOn() { return prefs.getBoolean(U.P_NO_KEYS, false); }

    /**
     * Whether the Home screen menu has it. Without the buttons, the service brings Vesper back when it sees Google's
     * home screen open, so Home must open that one, or Vesper itself: on a TV with a maker's own home screen you'd
     * stay there. On a Fire TV Home is always Amazon's, and Vesper goes over it without the buttons too ({@link FireHome});
     * only not on one with {@code inputs} of its own: its Input button opens Amazon's home as well, and without seeing that
     * button Vesper would go over the inputs. Not on a Shield (its Netflix button needs the service to see it, and
     * nobody has reported the volume there). Once on, always there, so it can be switched off. Pure.
     */
    static boolean volumeFixOffered(boolean serviceOn, boolean fireTv, boolean inputs, boolean shield, String defaultHome, String pkg, boolean on) {
        if (on) return true;
        if (fireTv) return serviceOn && !inputs;
        String home = pkgOf(defaultHome);
        return serviceOn && !shield && home != null
                && (home.equals(pkg) || HomeButtonService.isStockHomeScreen(home, defaultHome));
    }

    /** The service follows the setting by itself. */
    private void setVolumeFix(boolean on) {
        prefs.edit().putBoolean(U.P_NO_KEYS, on).apply();
        refreshAll();
        say(dot(Tr.s(R.string.volume_fix), on ? Tr.s(R.string.on) : Tr.s(R.string.off)), Toast.LENGTH_SHORT);
    }

    private void toggleAdbHomeScreen() {
        final String pkg = getPackageName();
        final String cls = pkg + ".HomeButtonService";
        if (offersGoBack(vesperIsHome(), vesperA11yOn())) {
            final String home = googleHomeHere();
            if (home == null) {
                say(fireTv() ? getString(vesperA11yOn() ? R.string.homebtn_firetv_on : R.string.homebtn_firetv_text)
                        : Tr.s(R.string.home_no_google),
                        Toast.LENGTH_LONG);
                return;
            }
            final boolean recs = withRecommendations(home, installed(TVREC));
            confirmRun(Tr.s(R.string.home_go_back_title),
                    recs ? Tr.s(R.string.home_go_back_recs) : Tr.s(R.string.home_go_back_text),
                    () -> googleHomeCommand(home, !homeTv.homeOn(home), recs,
                            removeAccessibilityService(currentA11y(), pkg, cls))
                            + "; am start -a android.intent.action.MAIN -c android.intent.category.HOME",
                    // Home really opens Google's screen now (not Vesper, Android's chooser or a fallback screen),
                    // and Google's is the home app again
                    () -> wentBackToGoogle(defaultHomeHere(), home, vesperChosenHome(),
                            hasAccessibilityService(currentA11y(), pkg, cls)),
                    // Android 13+: debugging can need a computer there, and without Vesper's service Home opens the TV's own
                    // home screen anyway (seen on a Chromecast and on Android TV 14)
                    null, null, fireTv() || Build.VERSION.SDK_INT < 33 ? null : () -> glassMenu.confirm(Tr.s(R.string.home_go_back_title),
                            Tr.s(R.string.home_go_back_a11y), Tr.s(R.string.a11y_open), this::accessibilityPage));
        } else {
            confirmRun(Tr.s(R.string.home_make_title),
                    Tr.s(R.string.home_make_text),
                    () -> {
                        String home = googleHomeHere();
                        return makeHomeCommand(pkg, pkgOf(home), Build.VERSION.SDK_INT >= 33,
                                addAccessibilityService(currentA11y(), pkg, cls));
                    },
                    () -> madeVesperHome(vesperChosenHome(), vesperA11yOn()),
                    null,
                    // which half didn't take, so a report from a TV we don't have says where to look
                    () -> madeHomeFailure(vesperChosenHome()),
                    HomeUnlock.offered(Build.VERSION.SDK_INT, fireTv(), vesperA11yOn()) ? this::openGuidedAccessibility : null);
        }
    }

    private void buildBackupUpdates() {
        section(Tr.s(R.string.sec_phone_backup));
        // Highlighted QR setup & backup card
        final LinearLayout card = U.row(this);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(V.dp(14), V.dp(12), V.dp(14), V.dp(12));
        card.setFocusable(true);
        card.setFocusableInTouchMode(true);
        card.setTag(SettingsIndex.BACKUP_CARD.tag());
        card.setBackground(V.shape(0x14FFFFFF, 14, 0x22FFFFFF));

        FrameLayout icBox = new FrameLayout(this);
        icBox.setBackground(V.shape(0x18FFFFFF, 10, 0x26FFFFFF));
        Icon ic = new Icon(this, Icon.BACKUP);
        ic.setColor(accent);
        icBox.addView(ic, U.flp(V.dp(18), V.dp(18), Gravity.CENTER));
        card.addView(icBox, U.llp(V.dp(36), V.dp(36), 0, 0, 12, 0));

        LinearLayout copy = U.col(this);
        TextView title = V.text(this, Tr.s(R.string.backup_card_title), 12f, 600, V.TEXT);
        copy.addView(title);
        TextView desc = V.text(this, Tr.s(R.string.backup_card_desc), 9.2f, 400, U.alpha(V.TEXT, 0.68f));
        desc.setMaxLines(2);
        desc.setEllipsize(TextUtils.TruncateAt.END);
        copy.addView(desc, U.llp(U.MATCH, U.WRAP, 0, 2, 0, 0));
        card.addView(copy, new LinearLayout.LayoutParams(0, U.WRAP, 1));

        final TextView qrLab = V.text(this, TextUtils.isEmpty(prefs.getString("tmdb_key", "")) ? Tr.s(R.string.value_set_up) + "  \u203a" : Tr.s(R.string.value_qr) + "  \u203a",
                10.5f, 600, accent);
        card.addView(qrLab, U.llp(U.WRAP, U.WRAP, 10, 0, 0, 0));
        refreshers.add(() -> {
            ic.setColor(accent);
            qrLab.setTextColor(accent);
            qrLab.setText(TextUtils.isEmpty(prefs.getString("tmdb_key", "")) ? Tr.s(R.string.value_set_up) + "  \u203a" : Tr.s(R.string.value_qr) + "  \u203a");
        });
        rowHelp.put(card, SettingsIndex.BACKUP_CARD.help());
        card.setOnFocusChangeListener((v, has) -> {
            v.setBackground(has ? V.cinemaSurface(true, 14) : V.shape(0x14FFFFFF, 14, 0x22FFFFFF));
            if (has) {
                helpText.setText(rowHelp.get(card));
                paneHint.setText(dot(Tr.s(R.string.hint_ok_open_qr), Tr.s(R.string.hint_left_categories)));
            }
        });
        card.setOnClickListener(v -> showPhoneSetup());
        wireDetailRowKeys(card, false);
        list.addView(card, U.llp(U.MATCH, U.WRAP, 0, 0, 0, 6));
        action(SettingsIndex.TMDB_KEY, () -> {
                    String m = PhoneSetup.maskSecret(prefs.getString("tmdb_key", ""));
                    return m.isEmpty() ? Tr.s(R.string.value_not_set) : m;
                }, this::editTmdbOnTv);
        action(SettingsIndex.CHECKLIST, () -> Tr.s(R.string.check_done, setupDoneCount(), 4), () -> selectCategory("setup", true));

        section(Tr.s(R.string.sec_updates_about));
        toggle(SettingsIndex.AUTO_UPDATE, U.P_AUTO_UPD_CHECK, true);
        action(SettingsIndex.WHATS_NEW.title(), Tr.s(R.string.whats_new_help, WhatsNew.RELEASE),
                () -> "v" + WhatsNew.RELEASE, this::showWhatsNew);
        // TMDB's API terms ask every app that uses it to show this notice (in the row's help).
        final LinearLayout aboutRow = action(SettingsIndex.ABOUT.title(), aboutSubtitle(), this::aboutValue, this::onAboutClick, false, false); // no arrow: it looks for an update at once
        refreshers.add(() -> {
            String h = aboutSubtitle();
            rowHelp.put(aboutRow, h);
            if (aboutRow.hasFocus()) helpText.setText(h);
        });
    }

    private boolean vesperA11yOn() {
        return hasAccessibilityService(currentA11y(), getPackageName(), getPackageName() + ".HomeButtonService") && a11yEnabled();
    }

    private int setupDoneCount() {
        int n = 0;
        if (!TextUtils.isEmpty(prefs.getString("tmdb_key", ""))) n++;
        if (vesperChosenHome()) n++;
        if (homeButtonStepDone(vesperA11yOn(), fireTv())) n++;
        // The permission itself, like the checklist row: the connection check runs in the background, so counting
        // connectionReady made Settings open on the checklist (and show it in the rail) before the check came back.
        if (hasTvListingsPerm()) n++;
        return n;
    }

    private void buildSetupChecklist() {
        section(Tr.s(R.string.sec_four_steps));
        action(Tr.s(R.string.check_1), Tr.s(R.string.check_1_help),
                () -> !TextUtils.isEmpty(prefs.getString("tmdb_key", "")) ? Tr.s(R.string.check_saved) : Tr.s(R.string.check_scan_qr), this::showPhoneSetup);
        action(Tr.s(R.string.check_2), Tr.s(R.string.check_2_help),
                () -> vesperChosenHome() ? "\u2713 Vesper" : Tr.s(R.string.check_set_default), this::requestDefaultHomeRole);
        action(Tr.s(R.string.check_3), amazonKeepsHome() ? getString(R.string.homebtn_firetv_help) : Tr.s(R.string.check_3_help),
                () -> amazonKeepsHome() ? getString(R.string.homebtn_firetv_value) : vesperA11yOn() ? Tr.s(R.string.check_on) : Tr.s(R.string.check_turn_on),
                this::openGuidedAccessibility);
        action(Tr.s(R.string.check_4), Tr.s(R.string.check_4_help),
                this::watchNextChecklistLabel, this::requestWatchNextAccess);
        // 1.7.1: Ambient is off until someone finds it, so a new TV is asked here what it shows when nobody's using
        // it. Not one of the four steps: nothing needs it. Not on a Fire TV: that takes a computer.
        if (!fireTv()) {
            section(Tr.s(R.string.sec_customize));
            action(SettingsIndex.SCREENSAVER.title(), Tr.s(R.string.check_saver_help), this::screensaverValue, this::tvScreensaver);
        }
        // GitHub #5 (1.6.1): done with it, or don't need every step? Off by default; the rail entry stays while you're
        // here, and the steps keep their real count.
        section(Tr.s(R.string.sec_when_done));
        toggle(Tr.s(R.string.check_hide),
                Tr.s(R.string.check_hide_help),
                P_HIDE_SETUP, false);
    }

    private void openGuidedAccessibility() {
        // A Fire TV's Accessibility page doesn't list Vesper's service: say how Home works there, from every
        // path that leads here (the checklist, the Home button row; Codex's last 1.7.0 review, F1)
        if (fireTv()) {
            fireTvHomeButton();
            return;
        }
        // Android 13+: installed outside the Play Store, the switch is a "restricted setting" (greyed out, or it
        // turns straight back off), and Google TV's App info has no way to allow it. The phone page can (HomeUnlock).
        if (HomeUnlock.offered(Build.VERSION.SDK_INT, false, vesperA11yOn())) {
            glassMenu.show(Tr.s(R.string.a11y_title), Tr.s(R.string.a11y_restricted),
                    new String[] {Tr.s(R.string.a11y_phone), Tr.s(R.string.a11y_open)}, -1, which -> {
                        if (which == 0) showPhoneSetup(Tr.s(R.string.phone_sub_home));
                        else if (which == 1) openAccessibility();
                    });
        } else {
            openAccessibility();
        }
    }

    private void openAccessibility() {
        glassMenu.confirm(Tr.s(R.string.a11y_title), Tr.s(R.string.a11y_text), Tr.s(R.string.a11y_open), this::accessibilityPage);
    }

    private void accessibilityPage() {
        if (!Apps.start(this, new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))) {
            Apps.start(this, new Intent(Settings.ACTION_SETTINGS));
        }
    }

    // ------------------------------------------------------------------ Remote buttons (1.7.0)

    private Map<Integer, String> remoteJobs() {
        return Remap.parse(prefs.getString(Remap.P_MAP, ""), U.isShield());
    }

    private CharSequence remoteButtonsValue() {
        if (volumeFixOn() && vesperA11yOn()) return Tr.s(R.string.off);
        return remoteSummary(remoteJobs().size(), U.isShield(), U.isShield() && netflixButtonOff());
    }

    private String buttonName(int keyCode) {
        return Remap.buttonName(keyCode, KeyEvent.keyCodeToString(keyCode), U.isShield());
    }

    private String jobName(String job) {
        String pkg = Remap.appOf(job), app = null;
        if (pkg != null) {
            try {
                PackageManager pm = getPackageManager();
                android.content.pm.ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                if (ai.enabled) app = String.valueOf(pm.getApplicationLabel(ai)); // a turned-off app can't be opened either
            } catch (Throwable notInstalled) {}
        }
        return Remap.actionLabel(job, app);
    }

    /**
     * Remote buttons on a Fire TV with the Home button service off: it can't be switched on from the TV, as its
     * Accessibility page doesn't list it, so the row says so instead of sending you there. Pure.
     */
    static boolean remoteHelp(boolean fireTv, boolean serviceOn) {
        return fireTv && !serviceOn;
    }

    /**
     * A row's help line where this TV answers differently (a Fire TV's Home button, Remote buttons, screensaver and
     * Uninstall), else null. The row and its Search result both use it, so they always agree (Codex, F1).
     */
    private String deviceHelp(SettingsIndex.Def d) {
        boolean fire = fireTv();
        if (d == SettingsIndex.HOME_SCREEN && fire) return amazonKeepsHome() ? getString(R.string.homebtn_firetv_help) : Tr.s(R.string.check_3_help);
        if (d == SettingsIndex.REMOTE && remoteHelp(fire, vesperA11yOn())) return getString(R.string.remote_firetv_help);
        if ((d == SettingsIndex.SCREENSAVER || d == SettingsIndex.AMBIENT) && amazonAmbientHere()) return getString(R.string.screensaver_firetv_help);
        if (d == SettingsIndex.UNINSTALL && fire) return getString(R.string.uninstall_firetv_help);
        return null;
    }

    /** The help line a row shows on this TV. */
    private String rowHelp(SettingsIndex.Def d) {
        String own = deviceHelp(d);
        return own != null ? own : d.help();
    }

    /**
     * On a Fire TV, Home stays Amazon's until Vesper's Home button service is on, and that takes a computer. With it on,
     * Vesper opens over Amazon's home screen (1.9.2, {@link FireHome}).
     */
    private boolean amazonKeepsHome() { return fireTv() && !vesperA11yOn(); }

    /** A Fire TV's Home button row: the TV has no switch to go to, so it says how Home works. */
    private void fireTvHomeButton() {
        boolean kept = amazonKeepsHome();
        glassMenu.show(getString(kept ? R.string.homebtn_firetv_title : R.string.set_device_home_button),
                getString(kept ? R.string.homebtn_firetv_text : R.string.homebtn_firetv_on),
                new String[] {getString(R.string.ok)}, -1, pick -> { });
    }

    /** Giving a button a job needs Vesper's Home button service: says so, and offers to turn it on. */
    private void remoteNeedsService() {
        glassMenu.confirm(getString(R.string.remote_needs_service_title),
                getString(R.string.remote_needs_service_text),
                getString(R.string.remote_needs_service_action), this::openGuidedAccessibility);
    }

    /** The list: on Shield the Netflix toggle sits right at the top, followed by mapped buttons and "Add a button". */
    private void remoteButtons() {
        if (remoteHelp(fireTv(), vesperA11yOn())) {
            glassMenu.show(getString(R.string.remote_firetv_title), getString(R.string.remote_firetv_text),
                    new String[] {getString(R.string.ok)}, -1, pick -> { });
            return;
        }
        final boolean shield = U.isShield();
        final boolean a11yOn = vesperA11yOn();
        if (a11yOn && volumeFixOn()) { // the service sees no button then (1.9.2); the list is kept
            glassMenu.confirm(Tr.s(R.string.volume_fix_remote_title), Tr.s(R.string.volume_fix_remote_text),
                    Tr.s(R.string.volume_fix_remote_off), () -> setVolumeFix(false));
            return;
        }
        if (!shield && !a11yOn) {
            remoteNeedsService();
            return;
        }
        final Map<Integer, String> jobs = a11yOn ? remoteJobs() : Collections.emptyMap();
        final List<Integer> keys = new ArrayList<>(jobs.keySet());
        final List<String> rows = new ArrayList<>();
        if (shield) {
            rows.add(dot(Tr.s(R.string.set_device_netflix), netflixButtonOff() ? Tr.s(R.string.on) : Tr.s(R.string.off)));
        }
        for (int key : keys) rows.add(buttonName(key) + "  \u2192  " + jobName(jobs.get(key)));
        rows.add(getString(R.string.remote_add));
        glassMenu.show(getString(R.string.remote_title),
                getString(R.string.remote_help),
                rows.toArray(new String[0]), -1, pick -> {
                    int idx = pick;
                    if (shield) {
                        if (idx == 0) { toggleNetflixButton(); return; }
                        idx--;
                    }
                    if (idx == keys.size()) {
                        if (a11yOn) askForButton();
                        else remoteNeedsService(); // a Shield gets here for its Netflix switch, without the service
                    } else if (idx >= 0 && idx < keys.size()) {
                        editButton(keys.get(idx));
                    }
                });
    }

    private void editButton(final int keyCode) {
        glassMenu.show(buttonName(keyCode), jobName(remoteJobs().get(keyCode)),
                new String[] {getString(R.string.remote_change), getString(R.string.remote_give_back)}, 1, pick -> {
                    if (pick == 0) {
                        pickJob(keyCode);
                    } else {
                        saveRemoteJobs(Remap.without(remoteJobs(), keyCode));
                        say(Tr.s(R.string.remote_given_back, buttonName(keyCode)), Toast.LENGTH_SHORT);
                    }
                });
    }

    /** The open "Press the button" question, if any. Settings' own record: it doesn't depend on the service's. */
    private final Remap.Asking asking = new Remap.Asking();

    private final Runnable askTimeout = () -> {
        if (stopAskingForButton()) say(getString(R.string.remote_no_press), Toast.LENGTH_SHORT);
    };

    /**
     * Ends the open question: the service stops taking presses, an answer already on its way no longer counts, and
     * the question's dialog goes. True when a question was open.
     */
    private boolean stopAskingForButton() {
        HomeButtonService.ask = null;
        U.MAIN.removeCallbacks(askTimeout);
        if (!asking.close()) return false;
        // while a question is open, the dialog on screen is the question's (only an answer opens another)
        if (glassMenu != null && glassMenu.isOpen()) glassMenu.dismissImmediate(true);
        return true;
    }

    /** "Press the button": the service takes the next press, whatever it is, and no app sees it. */
    private void askForButton() {
        stopAskingForButton();
        glassMenu.show(getString(R.string.remote_press_title), getString(R.string.remote_press_text),
                new String[] {getString(R.string.common_cancel)}, -1, pick -> stopAskingForButton());
        // its dialog gone any other way (Back, a click beside it, another dialog in its place) ends the question too
        glassMenu.onClose(this::stopAskingForButton);
        final int question = asking.open();
        HomeButtonService.ask = keyCode -> U.MAIN.post(() -> gotButton(question, keyCode)); // after the service is done with the key
        U.MAIN.postDelayed(askTimeout, 15000);
    }

    private void gotButton(int question, int keyCode) {
        // an answer to a question that has ended (Settings covered or closing, Cancel, the timeout): the press is gone
        if (!asking.answer(question) || isFinishing() || isDestroyed()) return;
        U.MAIN.removeCallbacks(askTimeout);
        if (glassMenu.isOpen()) glassMenu.dismissImmediate(true);
        if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ESCAPE) return;
        // OK is a press on the dialog's one button, Cancel (the service took the press before the dialog saw it)
        if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER) return;
        if (!Remap.allowed(keyCode, U.isShield())) {
            say(getString(R.string.remote_needed_button), Toast.LENGTH_LONG);
            return;
        }
        pickJob(keyCode);
    }

    private void pickJob(final int keyCode) {
        final String[] jobs = {null, Remap.ALL_APPS, Remap.GUIDE, Remap.SETTINGS, Remap.HOME, Remap.NOTHING};
        // The Shield's Netflix button (1.7.0): NVIDIA may still open Netflix for a moment; the app stays on
        boolean netflix = U.isShield() && keyCode == KeyEvent.KEYCODE_BUTTON_12;
        glassMenu.show(buttonName(keyCode), getString(netflix ? R.string.remote_pick_job_netflix : R.string.remote_pick_job), new String[] {
                getString(R.string.remote_job_open_app_menu), getString(R.string.remote_job_all_apps), getString(R.string.remote_job_live_tv),
                getString(R.string.remote_job_settings), "Vesper Home", getString(R.string.remote_job_nothing_menu)}, -1, pick -> {
            if (pick == 0) pickAppFor(keyCode);
            else if (pick > 0 && pick < jobs.length) setRemoteJob(keyCode, jobs[pick]);
        });
    }

    private void pickAppFor(final int keyCode) {
        pickApp(pkg -> setRemoteJob(keyCode, Remap.APP + pkg));
    }

    /**
     * "Open which app?": the TV's apps by name, Vesper left out; {@code chosen} gets the package picked. Read off the
     * main thread, their names take a moment on a slow TV. Remote buttons and Live TV opens (1.7.0) share it.
     */
    private void pickApp(final java.util.function.Consumer<String> chosen) {
        U.IO.execute(() -> {
            final List<String[]> apps = new ArrayList<>(); // {name, package}
            try {
                PackageManager pm = getPackageManager();
                java.util.Set<String> seen = new java.util.HashSet<>();
                seen.add(getPackageName());
                for (String category : new String[] {Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
                    for (android.content.pm.ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(category), 0)) {
                        if (r.activityInfo == null || !seen.add(r.activityInfo.packageName)) continue;
                        if (!U.isValidPackageName(r.activityInfo.packageName)) continue;
                        CharSequence name = r.loadLabel(pm);
                        apps.add(new String[] {TextUtils.isEmpty(name) ? r.activityInfo.packageName : name.toString(), r.activityInfo.packageName});
                    }
                }
                Collections.sort(apps, (x, y) -> x[0].compareToIgnoreCase(y[0]));
            } catch (Throwable ignored) {}
            U.MAIN.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (apps.isEmpty()) {
                    say(getString(R.string.remote_no_apps), Toast.LENGTH_SHORT);
                    return;
                }
                String[] names = new String[apps.size()];
                for (int i = 0; i < names.length; i++) names[i] = apps.get(i)[0];
                glassMenu.show(getString(R.string.remote_pick_app), names, pick -> {
                    if (pick >= 0 && pick < apps.size()) chosen.accept(apps.get(pick)[1]);
                });
            });
        });
    }

    private void setRemoteJob(int keyCode, String job) {
        Map<Integer, String> next = Remap.with(remoteJobs(), keyCode, job, U.isShield());
        if (next == null) {
            say(Tr.s(R.string.remote_full, Remap.MAX), Toast.LENGTH_LONG);
            return;
        }
        saveRemoteJobs(next);
        say(Tr.s(R.string.remote_set_to, buttonName(keyCode), jobName(job)), Toast.LENGTH_SHORT);
    }

    private void saveRemoteJobs(Map<Integer, String> jobs) {
        prefs.edit().putString(Remap.P_MAP, Remap.format(jobs)).apply();
        Remap.current = Collections.unmodifiableMap(jobs); // at once; the service also reloads when the setting changes
        for (Runnable r : refreshers) r.run();
    }

    // ------------------------------------------------------------------ Behind the panel (1.7.0)

    private BehindHome behind;

    /**
     * What's behind the glass panel. Over Home it's Home's picture, softly blurred and veiled: the panel floats over
     * one calm backdrop instead of a second, sharp Home around and through it (14 Dec: "it looks like two
     * screens on top of each other"). The blur is the small copy Home's glass already keeps ({@link Glass}), drawn
     * full size: no extra blur work, and it stays in step as the picture drifts. Over another app (a remote button
     * opened Settings), the plain screen, or before Home's first copy, a light dim as before, so that app shows.
     * On Look & feel, the page that says "Live preview", the blur steps aside after a short pause so the real Home
     * shows through as you change it (Gemini's final 1.7.0 review, P3-6); passing over that page on the way to
     * another one doesn't flash it.
     */
    static final class BehindHome extends View {
        /** The veil over the blurred picture: dark enough that the panel reads as the one thing in front. */
        static final int VEIL = 0x8C04060B;
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);
        private final Rect dst = new Rect();
        private final GradientDrawable light = new GradientDrawable(GradientDrawable.Orientation.RIGHT_LEFT,
                new int[] {0x4204060B, 0x2604060B, 0x1604060B});

        /** How long Look & feel stays chosen before the blur steps aside, and how long that takes. */
        static final long PEEK_WAIT_MS = 350, FADE_MS = 220;
        /** 1: blurred and veiled; 0: Home shows through with the light dim (the live preview). */
        private float level = 1f;
        private boolean placed;
        private android.animation.ValueAnimator fade;
        private final Runnable toPreview = () -> fadeTo(0f);

        BehindHome(android.content.Context c) {
            super(c);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        /** Blurred Home only when Home is the screen behind and a blurred copy exists. Pure. */
        static boolean blurs(boolean homeOnScreen, boolean haveCopy) {
            return homeOnScreen && haveCopy;
        }

        /** Where the blur goes for a page: away on the live-preview page, there on every other. Pure. */
        static float levelFor(boolean previewPage) {
            return previewPage ? 0f : 1f;
        }

        /** The veil at a blur level: all of it when blurred, none once Home shows through. Pure. */
        static int veilAt(float level) {
            float l = Math.max(0f, Math.min(1f, level));
            return (Math.round((VEIL >>> 24) * l) << 24) | (VEIL & 0xFFFFFF);
        }

        /**
         * The page changed. The first time (Settings opening) it's simply set; after that the blur comes back at
         * once when you leave the preview page, and steps aside only once you've stayed on it for a moment.
         */
        void preview(boolean previewPage, boolean reducedMotion) {
            this.reducedMotion = reducedMotion;
            removeCallbacks(toPreview);
            float to = levelFor(previewPage);
            if (!placed) {
                placed = true;
                stopFade();
                level = to;
                invalidate();
            } else if (to < level) {
                postDelayed(toPreview, PEEK_WAIT_MS);
            } else {
                fadeTo(to);
            }
        }

        private boolean reducedMotion;

        private void fadeTo(float to) {
            stopFade();
            if (reducedMotion || level == to) {
                level = to;
                invalidate();
                return;
            }
            fade = android.animation.ValueAnimator.ofFloat(level, to);
            fade.setDuration(Math.max(1L, Math.round(FADE_MS * Math.abs(to - level))));
            fade.addUpdateListener(a -> {
                level = (Float) a.getAnimatedValue();
                invalidate();
            });
            fade.start();
        }

        private void stopFade() {
            if (fade != null) {
                fade.cancel();
                fade = null;
            }
        }

        @Override protected void onDetachedFromWindow() {
            removeCallbacks(toPreview);
            stopFade();
            super.onDetachedFromWindow();
        }

        @Override protected void onDraw(android.graphics.Canvas c) {
            Bitmap bl = Glass.latestBlurred();
            boolean blur = blurs(HomeActivity.onScreen(), bl != null && !bl.isRecycled());
            float l = blur ? level : 0f;
            if (l > 0f) {
                dst.set(0, 0, getWidth(), getHeight());
                paint.setAlpha(Math.round(255 * l));
                c.drawBitmap(bl, null, dst, paint);
                c.drawColor(veilAt(l));
            }
            if (l < 1f) {
                light.setBounds(0, 0, getWidth(), getHeight());
                light.setAlpha(Math.round(255 * (1f - l)));
                light.draw(c);
            }
        }
    }

    // ------------------------------------------------------------------ Apps that fill in (1.7.0)

    /** All apps, or how many are turned off (they stay off while Fill in from other apps is off, too). */
    private CharSequence fillAppsLabel() {
        int off = Apps.fillOff(prefs.getString(U.P_FILL_OFF, "")).size();
        return off == 0 ? Tr.s(R.string.set_sources_fill_apps_all) : Tr.n(R.plurals.hidden_count, off);
    }

    private boolean fillAppsLoading;

    /** The apps that add Continue watching titles now (Nuvio.otherApps), and any turned off before: ticked ones may fill in. */
    private void pickFillApps() {
        if (fillAppsLoading) return;
        fillAppsLoading = true;
        final android.content.Context app = getApplicationContext();
        U.IO.execute(() -> {
            final java.util.Set<String> pkgs = new java.util.LinkedHashSet<>(Nuvio.otherApps(app));
            pkgs.addAll(Apps.fillOff(prefs.getString(U.P_FILL_OFF, ""))); // turned off, so maybe sharing nothing now
            final List<String[]> apps = new ArrayList<>(); // {name, package}
            for (String p : pkgs) apps.add(new String[] {Apps.labelOf(app, p), p});
            Collections.sort(apps, (x, y) -> x[0].compareToIgnoreCase(y[0]));
            U.MAIN.post(() -> {
                fillAppsLoading = false;
                if (isFinishing() || isDestroyed()) return;
                if (apps.isEmpty()) {
                    say(Tr.s(R.string.set_sources_fill_apps_none), Toast.LENGTH_LONG);
                    return;
                }
                showFillApps(apps, 0);
            });
        });
    }

    private void showFillApps(final List<String[]> apps, int focus) {
        final java.util.Set<String> off = Apps.fillOff(prefs.getString(U.P_FILL_OFF, ""));
        String[] opts = new String[apps.size() + 1];
        for (int i = 0; i < apps.size(); i++) opts[i] = (off.contains(apps.get(i)[1]) ? "" : "\u2713  ") + apps.get(i)[0];
        opts[apps.size()] = Tr.s(R.string.done);
        glassMenu.show(SettingsIndex.FILL_APPS.title(), opts, Math.max(0, Math.min(focus, opts.length - 1)), which -> {
            if (which < 0 || which >= apps.size()) return;
            java.util.Set<String> now = Apps.fillOff(prefs.getString(U.P_FILL_OFF, ""));
            String pkg = apps.get(which)[1];
            if (!now.remove(pkg)) now.add(pkg);
            prefs.edit().putString(U.P_FILL_OFF, Apps.fillOffText(now)).apply(); // Home reads Continue watching again
            for (Runnable r : refreshers) r.run();
            showFillApps(apps, which); // stays open for the next tick
        });
    }

    // ------------------------------------------------------------------ Live TV opens (1.7.0)

    /** The Live TV opens row: the app's icon and name, or Vesper's TV guide (also when the app chosen is gone). */
    private CharSequence liveOpensLabel() {
        String app = Apps.liveTvApp(this);
        if (app == null) return Tr.s(R.string.set_livetv_opens_vesper);
        return Glyphs.with(Glyphs.appIcon(this, app, U.s(15)), Apps.labelOf(this, app));
    }

    /** Vesper's TV guide, the app chosen now (ticked), or another app from the TV's apps. */
    private void pickLiveOpens() {
        final String app = Apps.liveTvApp(this);
        final List<String> opts = new ArrayList<>();
        opts.add((app == null ? "\u2713  " : "") + Tr.s(R.string.set_livetv_opens_vesper));
        if (app != null) opts.add("\u2713  " + Apps.labelOf(this, app));
        opts.add(Tr.s(R.string.set_livetv_opens_other));
        glassMenu.show(SettingsIndex.LIVE_OPENS.title(), opts.toArray(new String[0]), app == null ? 0 : 1, which -> {
            if (which == 0) setLiveOpens("");
            else if (which == opts.size() - 1) pickApp(this::setLiveOpens);
            // the ticked app again: nothing changes
        });
    }

    private void setLiveOpens(String pkg) {
        prefs.edit().putString(U.P_LIVE_OPENS, pkg).apply(); // Home follows through its settings listener
        for (Runnable r : refreshers) r.run();
    }

    // ------------------------------------------------------------------ Ambient as the TV's screensaver (1.7.0)

    /** The TV's screensaver before Vesper's, to put back. For this TV only: not a profile's and not in a backup. */
    static final String P_DREAM_BEFORE = "dream_before";
    /** True when the TV had its screensaver switched off before Vesper's: giving back switches it off again. Same rules. */
    static final String P_DREAM_WAS_OFF = "dream_was_off";

    /** Android's screensaver setting, or null where it can't be read. */
    private String screensaverSetting() {
        return secure(Ambient.SETTING);
    }

    /** One of the TV's secure settings; null where it isn't set or can't be read. */
    private String secure(String key) {
        try {
            return Settings.Secure.getString(getContentResolver(), key);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Whether Android's screensaver is switched off; false where that can't be read (then it's left as it is). */
    private boolean screensaverOff() {
        return Ambient.wasOff(secure(Ambient.SETTING_ON));
    }

    private boolean ambientIsScreensaver() {
        return Ambient.isOurs(screensaverSetting(), getPackageName());
    }

    /** Amazon's Ambient Experience: on a Fire TV that has it, it's the screensaver whatever Android's setting says... */
    static final String FTV_AMBIENT = "com.amazon.tv.ftvambient";
    /** ...until someone puts this at 0 from a computer (1.9.2, tried on our Fire TV Stick 4K Max on 25 December). */
    static final String FTV_AMBIENT_ON = "amazon_ambient_enabled";

    private boolean amazonAmbientHere() {
        return fireTv() && enabled(FTV_AMBIENT) && !Ambient.wasOff(secure(FTV_AMBIENT_ON));
    }

    /** What the TV screensaver row shows (1.7.0). */
    static final int SAVER_SET = 0, SAVER_OURS = 1, SAVER_FIRE_TV = 2;

    /**
     * Seen on a Fire TV Stick 4K Max (Fire OS 8, 13 Dec): with Amazon's Ambient Experience there, Android's screensaver
     * setting is ignored, Vesper's included, so the row says it's Fire TV's own rather than offer what can't work.
     */
    static int screensaverRow(boolean ours, boolean amazonAmbient) {
        return amazonAmbient ? SAVER_FIRE_TV : ours ? SAVER_OURS : SAVER_SET;
    }

    private String screensaverValue() {
        switch (screensaverRow(ambientIsScreensaver(), amazonAmbientHere())) {
            case SAVER_FIRE_TV: return getString(R.string.screensaver_firetv_value);
            case SAVER_OURS: return "Vesper";
            default: return getString(R.string.screensaver_set);
        }
    }

    /**
     * Hands the TV's screensaver to Vesper's Ambient, or back. The TV's own screensaver page can do it where it
     * lists other screensavers (Android TV does); where it doesn't (Google TV), local ADB changes Android's setting
     * itself, like the Home screen tweaks. A Fire TV answers no app on the TV itself: there a computer does it, both
     * ways, and this only says what it shows and where the steps are.
     */
    private void tvScreensaver() {
        final boolean ours = ambientIsScreensaver();
        if (fireTv()) {
            final int row = screensaverRow(ours, amazonAmbientHere());
            final String now = row == SAVER_OURS ? getString(R.string.screensaver_is_ours) : row == SAVER_FIRE_TV ? getString(R.string.screensaver_firetv_text) : null;
            final String how = row == SAVER_OURS ? Tr.s(R.string.screensaver_firetv_back) : Tr.s(R.string.screensaver_firetv_how);
            glassMenu.show(getString(R.string.screensaver_title), now == null ? how : now + "\n\n" + how,
                    new String[] {getString(R.string.ok)}, -1, pick -> { });
            return;
        }
        final String pkg = getPackageName();
        String what = ours
                ? getString(R.string.screensaver_is_ours)
                : getString(R.string.screensaver_explain);
        glassMenu.show(getString(R.string.screensaver_title), what, new String[] {
                getString(ours ? R.string.screensaver_give_back : R.string.screensaver_use), getString(R.string.screensaver_open_tv)}, -1, pick -> {
            if (pick == 1) {
                if (!Apps.start(this, new Intent(Settings.ACTION_DREAM_SETTINGS))) {
                    say(getString(R.string.screensaver_no_page), Toast.LENGTH_LONG);
                }
            } else if (ours) {
                confirmRun(getString(R.string.screensaver_give_back_title), getString(R.string.screensaver_give_back_text),
                        () -> Ambient.giveBackCommand(prefs.getString(P_DREAM_BEFORE, ""), prefs.getBoolean(P_DREAM_WAS_OFF, false), pkg),
                        () -> !ambientIsScreensaver(), () -> {
                            prefs.edit().remove(P_DREAM_BEFORE).remove(P_DREAM_WAS_OFF).apply();
                            say(getString(R.string.screensaver_given_back), Toast.LENGTH_SHORT);
                        });
            } else {
                confirmRun(getString(R.string.screensaver_use_title),
                        getString(R.string.screensaver_use_text),
                        () -> {
                            // remembered before it changes, so "give it back" has something to put back
                            prefs.edit().putString(P_DREAM_BEFORE, Ambient.toRemember(screensaverSetting(), pkg))
                                    .putBoolean(P_DREAM_WAS_OFF, screensaverOff()).apply();
                            return Ambient.useCommand(pkg);
                        },
                        this::ambientIsScreensaver,
                        () -> say(getString(R.string.screensaver_now_ours), Toast.LENGTH_SHORT));
            }
        });
    }

    private void requestDefaultHomeRole() {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                RoleManager rm = (RoleManager) getSystemService(ROLE_SERVICE);
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
                    if (rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                        say(Tr.s(R.string.home_already), Toast.LENGTH_SHORT);
                        return;
                    }
                    startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), 41);
                    return;
                }
            } catch (Throwable ignored) {}
        }
        if (!Apps.start(this, new Intent(Settings.ACTION_HOME_SETTINGS))) {
            Apps.start(this, new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private void uninstallVesperSafely() {
        final String pkg = getPackageName();
        final String cls = pkg + ".HomeButtonService";
        glassMenu.confirm(Tr.s(R.string.uninst_title),
                Tr.s(R.string.uninst_text),
                Tr.s(R.string.uninst_yes), () -> {
                    say(Tr.s(R.string.uninst_restoring), Toast.LENGTH_SHORT);
                    U.ADB.execute(() -> {
                        // uninstall only once Home opens Google's home screen: removing Vesper must leave a working one
                        final String why = restoreGoogleHome(homeTv, pkg, cls);
                        U.MAIN.post(() -> {
                            if (why != null) {
                                say(why, Toast.LENGTH_LONG);
                                return;
                            }
                            openUninstall();
                        });
                    });
                });
    }

    /** Amazon's home screen on a Fire TV. */
    static final String AMAZON_HOME = "com.amazon.tv.launcher";

    /**
     * A Fire TV keeps Amazon's home screen whatever Vesper does (Vesper is Home there only through its Home button
     * service), so there's no Google home screen to put back and none is needed: straight to Android's uninstall
     * screen. Unless Amazon's home was switched off from a computer: then the TV would be left without one. The same
     * goes for its screensaver, but that's no reason to stop you: it's only said.
     */
    private void uninstallOnFireTv() {
        if (!enabled(AMAZON_HOME)) {
            glassMenu.show(getString(R.string.uninstall_firetv_title), getString(R.string.uninstall_firetv_no_home),
                    new String[] {getString(R.string.ok)}, -1, pick -> { });
            return;
        }
        glassMenu.confirm(getString(R.string.uninstall_firetv_title),
                screensaverRow(ambientIsScreensaver(), amazonAmbientHere()) == SAVER_OURS ? Tr.s(R.string.uninstall_firetv_saver)
                        : getString(R.string.uninstall_firetv_text),
                getString(R.string.uninstall_firetv_yes), this::openUninstall);
    }

    /** Android's uninstall screen for Vesper, or its App info when that doesn't open. */
    private void openUninstall() {
        Apps.uninstall(this, getPackageName());
    }

    private boolean hasTvListingsPerm() {
        return Opened.allowed(this);
    }

    private String watchNextChecklistLabel() {
        if (!hasTvListingsPerm()) return Tr.s(R.string.value_allow_plain);
        return connectionTotalCount > 0 ? Tr.n(R.plurals.check_allowed_titles, connectionTotalCount) : Tr.s(R.string.check_allowed);
    }

    private void requestWatchNextAccess() {
        if (!hasTvListingsPerm()) {
            try {
                requestPermissions(new String[] {"com.android.providers.tv.permission.READ_EPG_DATA",
                        "android.permission.READ_TV_LISTINGS", Manifest.permission.READ_EXTERNAL_STORAGE}, 3);
            } catch (Throwable ignored) {}
            return;
        }
        List<String> nuvios = U.installedNuvioPkgs(this);
        if (!nuvios.isEmpty() && connectionNuvioCount == 0) {
            Apps.launchPackage(this, U.nuvioPkg(this));
        } else {
            say(Tr.s(R.string.cw_on), Toast.LENGTH_SHORT);
        }
    }

    // ------------------------------------------------------------------ update check & 1-click install (GitHub latest release)

    private boolean updateChecking;
    private String updateDownloadStatus;
    private boolean pendingInstallAfterPerm;

    private String latestRelease() { return Updater.latestRelease(this); }
    private boolean hasUpdate() { return Updater.hasUpdate(this); }

    private String aboutValue() {
        if (updateDownloadStatus != null) return updateDownloadStatus;
        return hasUpdate() ? Tr.s(R.string.upd_value, latestRelease()) : "v" + version();
    }

    private String aboutSubtitle() {
        if (updateDownloadStatus != null) return Tr.s(R.string.upd_status_intact, updateDownloadStatus);
        if (hasUpdate()) {
            return Tr.s(R.string.upd_ready, latestRelease());
        }
        return Tr.s(R.string.about_text, U.deviceLabel());
    }

    private void onAboutClick() {
        if (Updater.isDownloading()) {
            say(Tr.s(R.string.upd_already), Toast.LENGTH_SHORT);
            return;
        }
        if (hasUpdate()) {
            final String ver = latestRelease();
            glassMenu.show("Vesper Home v" + ver, Tr.s(R.string.upd_install_q, ver),
                    new String[] {Tr.s(R.string.upd_install_now, ver), Tr.s(R.string.upd_check_again)}, -1, which -> {
                        if (which == 0) startInAppUpdate();
                        else checkForUpdates(true);
                    });
        } else {
            checkForUpdates(true);
        }
    }

    /** Home's update notice, Install now: About &amp; updates with the focus, and the same update its OK starts. */
    private void installFromHome() {
        if (isFinishing() || isDestroyed()) return;
        jumpTo(SettingsIndex.ABOUT);
        if (Updater.isDownloading()) return;
        if (hasUpdate()) startInAppUpdate();
        else checkForUpdates(true); // the release changed since Home saw it: ask GitHub again
    }

    private void startInAppUpdate() {
        updateDownloadStatus = Tr.s(R.string.upd_downloading);
        for (Runnable r : refreshers) r.run();
        Updater.downloadAndInstall(this, new Updater.DownloadCb() {
            @Override public void onProgress(int pct) {
                if (isFinishing() || isDestroyed()) return;
                updateDownloadStatus = Tr.s(R.string.upd_downloading_pct, pct);
                for (Runnable r : refreshers) r.run();
            }

            // Where a download stops, both panes show what the updater knows now: Install now checks GitHub again
            // first, and when that finds nothing newer the menu's dot on Backup & updates goes too, not only the
            // page's own row (1.6.1; seen on the Chromecast). A failed check leaves a real update, and its dot.
            // Progress stays cheap: the page's rows only.
            @Override public void onReady() {
                updateDownloadStatus = null;
                if (!isFinishing() && !isDestroyed()) refreshAll();
            }

            @Override public void onNeedPermission() {
                updateDownloadStatus = null;
                if (isFinishing() || isDestroyed()) return;
                refreshAll();
                glassMenu.confirm(Tr.s(R.string.upd_perm_title),
                        Tr.s(R.string.upd_perm_text),
                        Tr.s(R.string.upd_perm_open), () -> {
                            pendingInstallAfterPerm = true;
                            Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()));
                            if (!Apps.start(SettingsActivity.this, i)) {
                                pendingInstallAfterPerm = false;
                                say(Tr.s(R.string.upd_setting_failed), Toast.LENGTH_LONG);
                            }
                        });
            }

            @Override public void onError(String message) {
                updateDownloadStatus = null;
                say(message, Toast.LENGTH_LONG);
                if (!isFinishing() && !isDestroyed()) refreshAll();
            }
        });
    }

    private void checkForUpdates(final boolean manual) {
        if (updateChecking) return;
        if (!manual && !prefs.getBoolean(U.P_AUTO_UPD_CHECK, true)) return;
        updateChecking = true;
        boolean started = Updater.check(this, manual, (ok, hasNew, ver) -> {
            updateChecking = false;
            if (!isFinishing() && !isDestroyed()) {
                refreshAll();
            }
            if (manual) {
                if (!ok) {
                    say(Tr.s(R.string.upd_check_failed), Toast.LENGTH_SHORT);
                } else if (hasNew) {
                    if (!isFinishing() && !isDestroyed()) {
                        glassMenu.confirm(Tr.s(R.string.upd_available, ver),
                                Tr.s(R.string.upd_install_here, ver),
                                Tr.s(R.string.upd_install_now_button), this::startInAppUpdate);
                    } else {
                        say(Tr.s(R.string.upd_available, ver), Toast.LENGTH_LONG);
                    }
                } else {
                    say(Updater.Meta.upToDate(Updater.currentVersion(this)), Toast.LENGTH_SHORT); // or that it can't be read
                }
            }
        });
        if (!started) {
            updateChecking = false;
            if (manual && Updater.isChecking()) {
                say(Tr.s(R.string.upd_already_checking), Toast.LENGTH_SHORT);
            }
        } else if (manual) {
            say(Tr.s(R.string.upd_checking), Toast.LENGTH_SHORT);
        }
    }

    /** Extracts a dotted version like "1.1.1" from GitHub's release JSON ("name" or "tag_name"). */
    static String parseReleaseVersion(String json) { return Updater.Meta.parseVersion(json); }

    /** True when {@code latest} is strictly higher than {@code current} (major.minor.patch). */
    static boolean isNewerVersion(String current, String latest) { return Updater.Meta.isNewerVersion(current, latest); }

    /** From the page list into the page: the row you left there on this visit to Settings, else its first (1.9.1). */
    private void enterPage() { focusRow(places.get(page)); }

    private void focusRow(String title) {
        if (title != null) unfold(title);
        // Look & feel opens on its first row, the finish in use (1.8.0; before, on the theme in use further down)
        if (title == null && "look".equals(page)) title = SettingsIndex.FINISH.tag() + Finish.NAMES[Finish.of(prefs.getInt(Finish.P_KIND, Finish.FROST))];
        View target = findFocusable(list, title);
        if (target == null) target = findFocusable(list, null);
        if (target != null) target.requestFocus();
    }

    private View findFocusable(ViewGroup root, String title) {
        if (root == null) return null;
        for (int i = 0; i < root.getChildCount(); i++) {
            View ch = root.getChildAt(i);
            if (ch.getVisibility() != View.VISIBLE) continue;
            if (ch.isFocusable()) {
                if (title == null || title.equals(ch.getTag())) return ch;
            }
            if (ch instanceof ViewGroup) {
                View nested = findFocusable((ViewGroup) ch, title);
                if (nested != null) return nested;
            }
        }
        return null;
    }

    private void collectFocusables(ViewGroup root, List<View> out) {
        if (root == null) return;
        for (int i = 0; i < root.getChildCount(); i++) {
            View ch = root.getChildAt(i);
            if (ch.getVisibility() != View.VISIBLE) continue;
            if (ch.isFocusable()) out.add(ch);
            else if (ch instanceof ViewGroup) collectFocusables((ViewGroup) ch, out);
        }
    }

    /** Keeps D-pad vertical navigation inside the detail pane and lets Left return cleanly to the left rail. */
    private void wireDetailRowKeys(final View row, final boolean consumesLeftRight) {
        row.setOnKeyListener((v, code, e) -> {
            if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (!consumesLeftRight) {
                if (code == KeyEvent.KEYCODE_DPAD_LEFT) {
                    focusRailCategory(page);
                    return true;
                }
                if (code == KeyEvent.KEYCODE_DPAD_RIGHT) return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN) {
                List<View> all = new ArrayList<>();
                collectFocusables(list, all);
                int idx = all.indexOf(row);
                if (idx >= 0) {
                    int next = idx + (code == KeyEvent.KEYCODE_DPAD_DOWN ? 1 : -1);
                    if (next < 0 || next >= all.size()) return true; // stay inside detail pane
                    all.get(next).requestFocus();
                    return true;
                }
            }
            return false;
        });
    }

    /** "Reload now" is running on the playlist thread. */
    private boolean plReloading;
    /** What the last "Reload now" on this screen came to, shown under the row until you leave Settings. */
    private String plNote;

    /** The playlist row's value: its size, "Reloading…", or a reload that failed (never any part of the link). */
    private CharSequence playlistValue() {
        if (!Playlist.configured(this)) return Tr.s(R.string.value_add);
        if (plReloading) return Tr.s(R.string.pl_reloading);
        if (!Playlist.lastError(this).isEmpty()) {
            android.text.SpannableString sp = new android.text.SpannableString(Tr.s(R.string.pl_reload_failed_short));
            sp.setSpan(new android.text.style.ForegroundColorSpan(0xFFFFB25C), 0, sp.length(), 0);
            return sp;
        }
        String sum = Playlist.summary(this);
        return sum.isEmpty() ? Tr.s(R.string.pl_not_loaded) : sum;
    }

    /** The help line under the playlist row: when it was updated, or why the last reload didn't work. */
    private String playlistHelp() {
        if (!Playlist.configured(this)) return SettingsIndex.PLAYLIST.help();
        if (plReloading) return Tr.s(R.string.pl_reloading_help);
        String err = Playlist.lastError(this), gErr = Playlist.lastGuideError(this);
        List<String> parts = new ArrayList<>();
        if (plNote != null) parts.add(Tr.s(R.string.pl_note, plNote));
        if (!err.isEmpty()) parts.add(Tr.s(R.string.pl_reload_failed_keep, err));
        else if (plNote == null) {
            long at = Playlist.updatedAt(this);
            parts.add(at > 0 ? Tr.s(R.string.pl_updated, when(at)) : Tr.s(R.string.pl_loads_on_open));
        }
        if (!gErr.isEmpty() && plNote == null) parts.add(Tr.s(R.string.pl_guide_error, gErr));
        parts.add(Tr.s(R.string.pl_change_link));
        return TextUtils.join(" ", parts);
    }

    /** "today 14:02" or "6 Dec 14:02", in the clock style you picked. */
    private String when(long ms) {
        boolean h24 = prefs.getBoolean(U.P_CLOCK_24H, true);
        java.text.SimpleDateFormat t = new java.text.SimpleDateFormat(h24 ? "HH:mm" : "h:mm a", java.util.Locale.getDefault());
        java.util.Calendar a = java.util.Calendar.getInstance(), b = java.util.Calendar.getInstance();
        a.setTimeInMillis(ms);
        boolean today = a.get(java.util.Calendar.YEAR) == b.get(java.util.Calendar.YEAR) && a.get(java.util.Calendar.DAY_OF_YEAR) == b.get(java.util.Calendar.DAY_OF_YEAR);
        if (today) return Tr.s(R.string.today_at, t.format(ms));
        String day = Tr.datePattern(java.util.Locale.getDefault(), "d MMM", "dMMM");
        return new java.text.SimpleDateFormat(day, java.util.Locale.getDefault()).format(ms) + " " + t.format(ms);
    }

    private void playlistMenu() {
        if (!Playlist.configured(this)) { showPhoneSetup(); return; }
        final boolean ownGuide = !Playlist.guideUrl(this).isEmpty();
        final List<String> opts = new ArrayList<>();
        opts.add(Tr.s(R.string.reload_now));
        opts.add(Tr.s(R.string.pl_change_link_phone));
        if (ownGuide) opts.add(Tr.s(R.string.pl_own_guide));
        opts.add(Tr.s(R.string.remove_from_tv));
        String sum = Playlist.summary(this);
        long at = Playlist.updatedAt(this);
        String sub = Playlist.lastError(this).isEmpty()
                ? (at > 0 ? dot(sum.isEmpty() ? Tr.s(R.string.pl_not_loaded) : sum, Tr.s(R.string.pl_updated_when, when(at)))
                        : sum.isEmpty() ? Tr.s(R.string.pl_not_loaded) : sum)
                : Tr.s(R.string.pl_reload_failed, Playlist.lastError(this));
        glassMenu.show(Tr.t(Playlist.NAME), sub, opts.toArray(new String[0]), opts.size() - 1, which -> {
            String o = opts.get(which);
            final android.content.Context app = getApplicationContext();
            if (o.equals(Tr.s(R.string.reload_now))) reloadPlaylist();
            else if (o.equals(Tr.s(R.string.pl_change_link_phone))) showPhoneSetup();
            else if (o.equals(Tr.s(R.string.pl_own_guide))) {
                // drops just the separate guide link; the guide named inside the playlist loads in the background
                Playlist.setGuideUrl(app, "");
                Playlist.refreshLater(app);
                plNote = Tr.s(R.string.pl_using_own_guide);
                for (Runnable r : refreshers) r.run();
            } else glassMenu.confirmDanger(Tr.s(R.string.pl_remove_title),
                    Tr.s(R.string.pl_remove_text),
                    Tr.s(R.string.remove), () -> {
                        Playlist.clear(app);
                        plNote = null;
                        say(Tr.s(R.string.pl_removed), Toast.LENGTH_SHORT);
                        for (Runnable r : refreshers) r.run();
                    });
        });
    }

    /** Reloads on the playlist thread; the row says "Reloading…" and then what came of it. */
    private void reloadPlaylist() {
        if (plReloading) return;
        plReloading = true;
        plNote = null;
        for (Runnable r : refreshers) r.run();
        final android.content.Context app = getApplicationContext();
        Playlist.BG.execute(() -> {
            String msg;
            try {
                msg = Tr.s(R.string.pl_reloaded_now, Playlist.reload(app));
            } catch (Playlist.Failure f) {
                msg = Playlist.lastError(app).isEmpty() ? Tr.s(R.string.pl_reload_failed, f.getMessage()) : null; // never contains the link
            }
            final String m = msg;
            U.MAIN.post(() -> {
                plReloading = false;
                plNote = m;
                if (!isFinishing() && !isDestroyed()) for (Runnable r : refreshers) r.run();
            });
        });
    }

    private void installLiveTv() {
        if (GuideActivity.src(this).isEmpty()) {
            say(Tr.s(R.string.livetv_set_link), Toast.LENGTH_LONG);
            return;
        }
        String m = GuideActivity.src(this) + "/manifest.json";
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(m.replaceFirst("^https", "stremio")));
            i.setPackage(U.nuvioPkg(this));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            say(Tr.s(R.string.nuvio_missing), Toast.LENGTH_SHORT);
        }
    }

    private String playerChoiceLabel() {
        String p = prefs.getString(U.P_PLAYER_PKG, "");
        if (TextUtils.isEmpty(p)) p = prefs.getString(U.P_NUVIO_PKG, "");
        if (!TextUtils.isEmpty(p)) return U.playerLabel(this, p);
        return Tr.s(R.string.auto_value, U.playerLabel(this, U.playerPkg(this)));
    }

    private void pickPlayerChoice() {
        final List<String> installed = U.installedPlayerPkgs(this);
        final List<String> choices = new ArrayList<>();
        choices.add(""); // Auto
        for (String pkg : installed) {
            if (!choices.contains(pkg)) choices.add(pkg);
        }
        if (choices.size() == 1) { // nothing installed yet: keep standard presets browsable
            choices.add(U.NUVIO_ARC);
            choices.add(U.NUVIO_STD);
            choices.add(U.STREMIO);
            choices.add(U.VESPERTV);
        }
        String autoPkg = installed.isEmpty() ? U.NUVIO_ARC : installed.get(0);
        String cur = prefs.getString(U.P_PLAYER_PKG, "");
        if (TextUtils.isEmpty(cur)) cur = prefs.getString(U.P_NUVIO_PKG, "");
        int curIdx = Math.max(0, choices.indexOf(cur));
        String[] labels = new String[choices.size()];
        for (int i = 0; i < choices.size(); i++) {
            String c = choices.get(i);
            String lab = c.isEmpty() ? Tr.s(R.string.auto_value, U.playerLabel(this, autoPkg)) : U.playerLabel(this, c);
            labels[i] = (i == curIdx ? "\u2713  " : "") + lab;
        }
        glassMenu.show(SettingsIndex.PLAYER.title(), labels, curIdx, which -> {
            String chosen = choices.get(which);
            SharedPreferences.Editor ed = prefs.edit().putString(U.P_PLAYER_PKG, chosen);
            // Only update the Continue Watching source when the user explicitly picks Auto or a Nuvio fork.
            if (chosen.isEmpty() || U.isNuvioPkg(chosen)) ed.putString(U.P_NUVIO_PKG, chosen);
            ed.apply();
            U.clearNuvioCache();
            for (Runnable r : refreshers) r.run();
            updateConnectionStatus();
        });
    }

    private boolean hasTmdbKey() {
        return !TextUtils.isEmpty(prefs.getString("tmdb_key", ""));
    }

    /** Content language and region only change TMDB answers: without a key, say so and offer to add one. */
    private boolean explainTmdbNeeded(String title, String message, final Runnable chooseAnyway) {
        if (hasTmdbKey()) return false;
        glassMenu.show(title, message,
                new String[] {Tr.s(R.string.tmdb_add), Tr.s(R.string.tmdb_choose_anyway)}, -1, which -> {
                    if (which == 0) showPhoneSetup();
                    else chooseAnyway.run();
                });
        return true;
    }

    private String contentLangLabel() {
        if (!hasTmdbKey()) return Tr.s(R.string.tmdb_needed);
        String pref = prefs.getString(U.P_TMDB_LANG, "");
        if (TextUtils.isEmpty(pref)) {
            return Tr.s(R.string.auto_value, Streaming.LocaleCfg.languageDisplayName(Streaming.contentLanguage(this)));
        }
        return Streaming.LocaleCfg.languageDisplayName(pref);
    }

    private void pickContentLang() {
        if (!explainTmdbNeeded(SettingsIndex.LANGUAGE.title(),
                Tr.s(R.string.lang_needs_tmdb), this::showContentLangPicker)) showContentLangPicker();
    }

    private void showContentLangPicker() {
        final String[] vals = Streaming.LocaleCfg.LANG_VALUES;
        String cur = prefs.getString(U.P_TMDB_LANG, "");
        int curIdx = 0;
        for (int i = 0; i < vals.length; i++) if (vals[i].equals(cur)) { curIdx = i; break; }
        String autoName = Streaming.LocaleCfg.languageDisplayName(Streaming.LocaleCfg.resolveLanguage(
                "", java.util.Locale.getDefault().getLanguage(), java.util.Locale.getDefault().getCountry()));
        String[] labels = new String[vals.length];
        for (int i = 0; i < vals.length; i++) {
            String lab = i == 0 ? Tr.s(R.string.auto_value, autoName) : Streaming.LocaleCfg.languageLabel(i);
            labels[i] = (i == curIdx ? "\u2713  " : "") + lab;
        }
        glassMenu.show(SettingsIndex.LANGUAGE.title(), labels, curIdx, which -> {
            prefs.edit().putString(U.P_TMDB_LANG, vals[which]).apply();
            Streaming.clearMemCache();
            for (Runnable r : refreshers) r.run();
        });
    }

    private String contentRegionLabel() {
        if (!hasTmdbKey()) return Tr.s(R.string.tmdb_needed);
        String pref = prefs.getString(U.P_TMDB_REGION, "");
        if (TextUtils.isEmpty(pref)) return Tr.s(R.string.auto_value, Streaming.contentRegion(this));
        String[] vals = Streaming.LocaleCfg.REGION_VALUES;
        for (int i = 1; i < vals.length; i++) {
            if (vals[i].equals(pref)) return Streaming.LocaleCfg.regionLabel(pref) + " (" + pref + ")";
        }
        return pref;
    }

    /** The second country (1.9.0, GitHub #17): Off, or a country whose titles join the content region's. */
    private String secondRegionLabel() {
        if (!hasTmdbKey()) return Tr.s(R.string.tmdb_needed);
        String second = Streaming.secondRegion(this); // the content region itself counts as Off
        return second == null ? Tr.s(R.string.off) : Streaming.LocaleCfg.regionLabel(second) + " (" + second + ")";
    }

    private void pickSecondRegion() {
        if (!explainTmdbNeeded(SettingsIndex.REGION2.title(),
                Tr.s(R.string.region_needs_tmdb), this::showSecondRegionPicker)) showSecondRegionPicker();
    }

    private void showSecondRegionPicker() {
        // "" first: Off here; never the content region itself (picked, it would wait to come on if that region changes)
        final String[] vals = Streaming.LocaleCfg.secondChoices(Streaming.contentRegion(this));
        final int curIdx = Streaming.LocaleCfg.choiceIndex(vals, Streaming.secondRegion(this));
        String[] labels = new String[vals.length];
        for (int i = 0; i < vals.length; i++) {
            String lab = i == 0 ? Tr.s(R.string.off) : Streaming.LocaleCfg.regionLabel(vals[i]) + " (" + vals[i] + ")";
            labels[i] = (i == curIdx ? "\u2713  " : "") + lab;
        }
        glassMenu.show(SettingsIndex.REGION2.title(), labels, curIdx, which -> {
            prefs.edit().putString(U.P_TMDB_REGION2, vals[which]).apply();
            Streaming.clearMemCache();
            for (Runnable r : refreshers) r.run();
        });
    }

    private void pickContentRegion() {
        if (!explainTmdbNeeded(SettingsIndex.REGION.title(),
                Tr.s(R.string.region_needs_tmdb), this::showContentRegionPicker)) showContentRegionPicker();
    }

    private void showContentRegionPicker() {
        final String[] vals = Streaming.LocaleCfg.REGION_VALUES;
        String cur = prefs.getString(U.P_TMDB_REGION, "");
        int curIdx = 0;
        for (int i = 0; i < vals.length; i++) if (vals[i].equals(cur)) { curIdx = i; break; }
        String autoReg = Streaming.autoRegion(this);
        String[] labels = new String[vals.length];
        for (int i = 0; i < vals.length; i++) {
            String lab = i == 0 ? Tr.s(R.string.auto_value, autoReg) : Streaming.LocaleCfg.regionLabel(vals[i]) + " (" + vals[i] + ")";
            labels[i] = (i == curIdx ? "\u2713  " : "") + lab;
        }
        glassMenu.show(SettingsIndex.REGION.title(), labels, curIdx, which -> {
            prefs.edit().putString(U.P_TMDB_REGION, vals[which]).apply();
            Streaming.clearMemCache();
            for (Runnable r : refreshers) r.run();
        });
    }

    // ------------------------------------------------------------------ phone QR setup & on-TV TMDB entry

    private void showPhoneSetup() { showPhoneSetup(Tr.s(R.string.phone_sub)); }

    /** {@code what}: what to do on the phone. */
    private void showPhoneSetup(String what) {
        closePhoneSetup();
        phoneHadConnect = false;
        phoneHadSave = false;
        phoneSetup = new PhoneSetup(this, new PhoneSetup.Listener() {
            @Override public void onEvent(String msg) {
                phoneHadConnect = true;
                phoneHadSave = true;
                if (phoneHintTick != null) { U.MAIN.removeCallbacks(phoneHintTick); phoneHintTick = null; }
                say(msg, Toast.LENGTH_SHORT);
                if (!isFinishing() && !isDestroyed()) {
                    if (phoneStatusText != null) phoneStatusText.setText("\u2713  " + msg);
                    for (Runnable r : refreshers) r.run();
                }
            }

            @Override public void onStatus(String status) {
                phoneHadConnect = true;
                if (phoneHintTick != null) { U.MAIN.removeCallbacks(phoneHintTick); phoneHintTick = null; }
                if (!isFinishing() && !isDestroyed() && !phoneHadSave && phoneStatusText != null) {
                    phoneStatusText.setText("\u2713  " + Tr.s(R.string.phone_connected));
                }
            }
        });
        String url = phoneSetup.start();
        if (url == null) {
            say(Tr.s(R.string.phone_needs_network), Toast.LENGTH_LONG);
            editTmdbOnTv();
            return;
        }
        Bitmap qr;
        try {
            qr = QrCode.toBitmap(url, V.dp(176));
        } catch (Throwable e) {
            closePhoneSetup();
            editTmdbOnTv();
            return;
        }

        phoneReturnFocus = getCurrentFocus();
        for (int i = 0; i < rootView.getChildCount(); i++) {
            View ch = rootView.getChildAt(i);
            if (ch instanceof ViewGroup) ((ViewGroup) ch).setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        }
        final FrameLayout ov = new FrameLayout(this);
        ov.setBackgroundColor(0xB805070C);
        ov.setClickable(true);
        ov.setOnClickListener(v -> closePhoneSetup());

        LinearLayout card = U.col(this);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setPadding(V.dp(24), V.dp(20), V.dp(24), V.dp(20));
        GradientDrawable cardBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[] {0xF2161B28, 0xF20C0F18});
        cardBg.setCornerRadius(V.dpf(22));
        cardBg.setStroke(Math.max(1, V.dp(1)), 0x45FFFFFF);
        card.setBackground(Finish.panel(card, V.dpf(22), cardBg));

        TextView title = V.text(this, SettingsIndex.BACKUP_CARD.title(), 15f, 700, V.TEXT);
        card.addView(title, U.llp(U.WRAP, U.WRAP, 0, 0, 0, 4));
        TextView sub = V.text(this, what,
                10.5f, 400, U.alpha(V.TEXT, 0.75f));
        sub.setGravity(Gravity.CENTER);
        card.addView(sub, U.llp(U.MATCH, U.WRAP, 0, 0, 0, 14));

        FrameLayout qrWrap = new FrameLayout(this);
        qrWrap.setPadding(V.dp(10), V.dp(10), V.dp(10), V.dp(10));
        qrWrap.setBackground(V.shape(0xFFFFFFFF, 14, 0));
        ImageView qrImg = new ImageView(this);
        qrImg.setImageBitmap(qr);
        qrImg.setScaleType(ImageView.ScaleType.FIT_CENTER);
        qrWrap.addView(qrImg, new FrameLayout.LayoutParams(V.dp(168), V.dp(168)));
        card.addView(qrWrap, U.llp(U.WRAP, U.WRAP, 0, 0, 0, 10));

        TextView urlView = V.text(this, url, 10.5f, 600, accent);
        urlView.setSingleLine(true);
        card.addView(urlView, U.llp(U.WRAP, U.WRAP, 0, 0, 0, 6));

        phoneStatusText = V.text(this, Tr.s(R.string.phone_waiting),
                9.5f, 400, U.alpha(V.TEXT, 0.68f));
        phoneStatusText.setGravity(Gravity.CENTER);
        card.addView(phoneStatusText, U.llp(U.MATCH, U.WRAP, 0, 0, 0, 14));

        LinearLayout btns = U.row(this);
        btns.setGravity(Gravity.CENTER);
        TextView doneBtn = modalButton(Tr.s(R.string.done), this::closePhoneSetup);
        TextView tvBtn = modalButton(Tr.s(R.string.phone_type_key), () -> { closePhoneSetup(); editTmdbOnTv(); });
        btns.addView(doneBtn, U.llp(U.WRAP, U.WRAP, 0, 0, 10, 0));
        btns.addView(tvBtn, U.llp(U.WRAP, U.WRAP, 0, 0, 0, 0));
        card.addView(btns, U.llp(U.WRAP, U.WRAP, 0, 0, 0, 0));

        ov.addView(card, new FrameLayout.LayoutParams(V.dp(460), U.WRAP, Gravity.CENTER));
        float top = 0f;
        for (int i = 0; i < rootView.getChildCount(); i++) top = Math.max(top, rootView.getChildAt(i).getZ());
        ov.setOutlineProvider(null);
        ov.setTranslationZ(top + 2f);
        rootView.addView(ov, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        ov.bringToFront();
        phoneOverlay = ov;
        phoneHintTick = () -> {
            if (!isFinishing() && !isDestroyed() && phoneStatusText != null && !phoneHadConnect) {
                phoneStatusText.setText(Tr.s(R.string.phone_no_phone));
            }
        };
        U.MAIN.postDelayed(phoneHintTick, 45_000L);
        doneBtn.post(doneBtn::requestFocus);
    }

    private TextView phoneStatusText;
    private boolean phoneHadConnect, phoneHadSave;
    private Runnable phoneHintTick;

    private TextView modalButton(String label, final Runnable onClick) {
        final TextView b = V.text(this, label, 11.5f, 600, U.alpha(V.TEXT, 0.88f));
        b.setPadding(V.dp(16), V.dp(9), V.dp(16), V.dp(9));
        b.setFocusable(true);
        b.setFocusableInTouchMode(true);
        final GradientDrawable idle = V.shape(0x18FFFFFF, 12, 0);
        idle.setStroke(Math.max(1, V.dp(0.8f)), 0x28FFFFFF);
        b.setBackground(idle);
        b.setOnFocusChangeListener((v, has) -> {
            if (has) {
                GradientDrawable foc = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[] {0x2AFFFFFF, 0x700C1018});
                foc.setCornerRadius(V.dpf(12));
                foc.setStroke(Math.max(1, V.dp(1.5f)), V.FOCUS);
                b.setBackground(foc);
                b.setTextColor(V.TEXT);
            } else {
                b.setBackground(idle);
                b.setTextColor(U.alpha(V.TEXT, 0.88f));
            }
        });
        b.setOnClickListener(v -> onClick.run());
        return b;
    }

    private void closePhoneSetup() {
        final boolean savedSomething = phoneHadSave;
        if (phoneHintTick != null) { U.MAIN.removeCallbacks(phoneHintTick); phoneHintTick = null; }
        final String leftOn = phoneSetup == null ? "" : phoneSetup.leftOn();
        if (phoneSetup != null) { phoneSetup.stop(); phoneSetup = null; }
        phoneStatusText = null;
        phoneHadConnect = false;
        phoneHadSave = false;
        if (phoneOverlay != null) {
            if (phoneOverlay.getParent() == rootView) rootView.removeView(phoneOverlay);
            phoneOverlay = null;
            for (int i = 0; i < rootView.getChildCount(); i++) {
                View ch = rootView.getChildAt(i);
                if (ch instanceof ViewGroup) ((ViewGroup) ch).setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
            }
        }
        say(leftOn, Toast.LENGTH_LONG); // after the window, so it can use the help bar; nothing when it's empty
        if (savedSomething && rebuilt()) return; // a restored backup can bring another interface size or finish
        if (savedSomething && !isFinishing() && !isDestroyed()) {
            V.loadTheme(this);
            V.artAccent = null;
            accent = V.cinemaAccent();
            drawerGlass.setGlassTint(glassTint(peekActive));
            final View rf = phoneReturnFocus;
            final boolean wasRail = isInRail(rf);
            final Object tag = rf == null ? null : rf.getTag();
            phoneReturnFocus = null;
            buildRail();
            selectCategory(page, false);
            if (wasRail) postFocus(railList, () -> focusRailCategory(page));
            else postFocus(list, () -> focusRow(tag instanceof String ? (String) tag : null));
            return;
        }
        if (phoneReturnFocus != null && phoneReturnFocus.isAttachedToWindow()) {
            final View rf = phoneReturnFocus;
            phoneReturnFocus = null;
            rf.post(rf::requestFocus);
        } else {
            phoneReturnFocus = null;
        }
    }

    private void editTmdbOnTv() {
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        input.setHint(Tr.s(R.string.tmdb_hint));
        input.setText(prefs.getString("tmdb_key", ""));
        input.setSelection(input.getText().length());
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(SettingsIndex.TMDB_KEY.title())
                .setMessage(Tr.s(R.string.tmdb_message))
                .setView(input)
                .setPositiveButton(Tr.s(R.string.save), (d, w) -> {
                    final String key = PhoneSetup.cleanTmdbKey(input.getText().toString());
                    if (key.isEmpty()) {
                        prefs.edit().putString("tmdb_key", "").apply();
                        say(Tr.s(R.string.tmdb_cleared), Toast.LENGTH_SHORT);
                        for (Runnable r : refreshers) r.run();
                        return;
                    }
                    String fmtErr = PhoneSetup.validateTmdbKeyFormat(key);
                    if (fmtErr != null) {
                        say(fmtErr, Toast.LENGTH_LONG);
                        return;
                    }
                    say(Tr.s(R.string.tmdb_checking), Toast.LENGTH_SHORT);
                    U.IO.execute(() -> {
                        int code = PhoneSetup.verifyTmdbKeyOnline(key);
                        U.MAIN.post(() -> {
                            if (code == 401 || code == 403) {
                                say(Tr.s(R.string.tmdb_rejected), Toast.LENGTH_LONG);
                                return;
                            }
                            prefs.edit().putString("tmdb_key", key).apply();
                            say(code == 200 ? Tr.s(R.string.tmdb_verified) : Tr.s(R.string.tmdb_saved_offline), Toast.LENGTH_SHORT);
                            if (!isFinishing() && !isDestroyed()) {
                                for (Runnable r : refreshers) r.run();
                            }
                        });
                    });
                })
                .setNegativeButton(Tr.s(R.string.cancel), null)
                .show();
    }

    private void chooseWeatherLocation() {
        String[] opts = {Tr.s(R.string.wx_detect), Tr.s(R.string.wx_type_city)};
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(SettingsIndex.WEATHER_PLACE.title())
                .setItems(opts, (d, which) -> {
                    if (which == 0) {
                        Weather.clearManualCity(prefs);
                        say(Tr.s(R.string.wx_set_auto), Toast.LENGTH_SHORT);
                        for (Runnable r : refreshers) r.run();
                    } else {
                        editWeatherCityOnTv();
                    }
                })
                .setNegativeButton(Tr.s(R.string.cancel), null)
                .show();
    }

    private void editWeatherCityOnTv() {
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setHint(Tr.s(R.string.wx_hint));
        if (prefs.getBoolean("wx_manual", false)) {
            input.setText(prefs.getString("wx_city", ""));
            input.setSelection(input.getText().length());
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(Tr.s(R.string.wx_city_title))
                .setMessage(Tr.s(R.string.wx_city_message))
                .setView(input)
                .setPositiveButton(Tr.s(R.string.search), (d, w) -> {
                    final String q = input.getText().toString().trim();
                    if (q.isEmpty()) return;
                    say(Tr.s(R.string.searching), Toast.LENGTH_SHORT);
                    U.IO.execute(() -> {
                        List<Weather.GeoMatch> found = null;
                        String err = null;
                        try {
                            found = Weather.searchCity(q);
                        } catch (Throwable t) {
                            err = Tr.s(R.string.wx_unreachable);
                        }
                        final List<Weather.GeoMatch> matches = found;
                        final String fail = err;
                        U.MAIN.post(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            if (fail != null) {
                                say(fail, Toast.LENGTH_LONG);
                                return;
                            }
                            if (matches == null || matches.isEmpty()) {
                                say(Tr.s(R.string.wx_no_match), Toast.LENGTH_LONG);
                                return;
                            }
                            if (matches.size() == 1) {
                                Weather.GeoMatch m = matches.get(0);
                                Weather.saveManualCity(prefs, m);
                                say(Tr.s(R.string.wx_set_to, m.label()), Toast.LENGTH_SHORT);
                                for (Runnable r : refreshers) r.run();
                                return;
                            }
                            String[] labels = new String[matches.size()];
                            for (int i = 0; i < matches.size(); i++) labels[i] = matches.get(i).label();
                            new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                                    .setTitle(Tr.s(R.string.wx_pick_city))
                                    .setItems(labels, (d2, idx) -> {
                                        Weather.GeoMatch m = matches.get(idx);
                                        Weather.saveManualCity(prefs, m);
                                        say(Tr.s(R.string.wx_set_to, m.label()), Toast.LENGTH_SHORT);
                                        for (Runnable r : refreshers) r.run();
                                    })
                                    .setNegativeButton(Tr.s(R.string.cancel), null)
                                    .show();
                        });
                    });
                })
                .setNegativeButton(Tr.s(R.string.cancel), null)
                .show();
    }

    // ------------------------------------------------------------------ pieces

    private void section(String title) {
        TextView t = V.caps(this, title, 8.5f, accent);
        t.setLetterSpacing(0.14f);
        sectionHeaders.add(t);
        list.addView(t, U.llp(U.WRAP, U.WRAP, 10, list.getChildCount() == 0 ? 0 : 14, 0, 8));
    }

    /** The fold a row is in (1.9.1), and whether the row applies by itself; of the page on screen. */
    private final Map<View, String> foldOf = new HashMap<>();
    private final Map<View, Boolean> applies = new HashMap<>();

    /**
     * The one place that shows or hides a row: it has to apply (its own condition), and the fold it's in, if any, has to
     * be open. So a page that refreshes can't bring a row back into a closed fold.
     */
    private void show(View row, boolean applies) {
        this.applies.put(row, applies);
        String fold = foldOf.get(row);
        boolean on = shown(applies, fold != null, openFolds.contains(fold));
        if (!on && row.hasFocus()) { // say your playlist, just removed: to the row above, or Android picks one in the page list
            List<View> all = new ArrayList<>();
            collectFocusables(list, all);
            int at = all.indexOf(row);
            if (at >= 0 && all.size() > 1) all.get(at > 0 ? at - 1 : 1).requestFocus();
        }
        row.setVisibility(on ? View.VISIBLE : View.GONE);
        LinearLayout.LayoutParams p = (LinearLayout.LayoutParams) row.getLayoutParams();
        int left = fold == null ? 0 : V.dp(10); // a little in, under its fold
        if (p.leftMargin != left) {
            p.leftMargin = left;
            row.setLayoutParams(p);
        }
    }

    static boolean shown(boolean applies, boolean folded, boolean open) { return applies && (!folded || open); }

    /**
     * Rows people rarely change, folded under one row (1.9.1): its name, in short what's set in there, and an arrow. OK
     * opens or closes it and the highlight stays. Closed on every visit; Search opens it for a row inside.
     */
    private View fold(final String id, String title, String help, final Text sum, Runnable rows) {
        final LinearLayout head = rowBase(title, help);
        final TextView val = settingsText(this, "", 13.5f, 0xCCFFFFFF, U.MED);
        val.setSingleLine(true);
        val.setEllipsize(TextUtils.TruncateAt.END);
        val.setGravity(Gravity.END);
        val.setPadding(U.s(6), 0, 0, 0);
        val.setMaxWidth(U.s(300));
        head.addView(val, U.llp(U.WRAP, U.WRAP, 14, 0, 0, 0));
        final TextView arrow = settingsText(this, "\u203a", 13.5f, 0xCCFFFFFF, U.MED);
        head.addView(arrow, U.llp(U.WRAP, U.WRAP, 8, 0, 2, 0));
        focusStyle(head, val);
        head.setOnClickListener(v -> setFold(id, !openFolds.contains(id)));
        refreshers.add(() -> {
            val.setText(sum.get());
            arrow.setRotation(openFolds.contains(id) ? -90f : 90f); // up: it closes; down: there's more
        });
        int from = list.getChildCount();
        rows.run();
        for (int i = from; i < list.getChildCount(); i++) {
            View row = list.getChildAt(i);
            foldOf.put(row, id);
            show(row, true);
        }
        return head;
    }

    private void setFold(String id, boolean open) {
        if (open) openFolds.add(id); else openFolds.remove(id);
        for (Map.Entry<View, String> e : new ArrayList<>(foldOf.entrySet())) {
            if (id.equals(e.getValue())) show(e.getKey(), !Boolean.FALSE.equals(applies.get(e.getKey())));
        }
        for (Runnable r : refreshers) r.run();
        if (open && FOLD_TV.equals(id)) measureIfSeen();
    }

    /** The row with this tag is in a closed fold and applies: opens the fold (Search, the row to come back to). */
    private void unfold(String tag) {
        for (Map.Entry<View, String> e : foldOf.entrySet()) {
            if (!tag.equals(e.getKey().getTag()) || openFolds.contains(e.getValue()) || Boolean.FALSE.equals(applies.get(e.getKey()))) continue;
            setFold(e.getValue(), true);
            return;
        }
    }

    private LinearLayout rowBase(String title, String subtitle) {
        return rowBase(title, subtitle, false);
    }

    private LinearLayout rowBase(String title, String subtitle, boolean personal) {
        final LinearLayout row = U.row(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(V.dp(10), 0, V.dp(10), 0);
        row.setFocusable(true);
        row.setFocusableInTouchMode(true);
        row.setTag(title);
        row.setBackground(V.shape(0, 10, 0));
        LinearLayout texts = U.row(this);
        texts.setGravity(Gravity.CENTER_VERTICAL);
        TextView tt = V.text(this, title, 11.5f, 500, V.TEXT);
        V.ellipsize(tt);
        texts.addView(tt, new LinearLayout.LayoutParams(0, U.WRAP, 1));
        if (personal) {
            Profiles.Profile me = Profiles.active(this);
            if (Profiles.list(this).size() > 1 && me != null && !me.name.isEmpty()) {
                final TextView pill = V.text(this, me.name, 7.8f, 600, accent);
                V.ellipsize(pill);
                pill.setMaxWidth(V.dp(90));
                pill.setPadding(V.dp(6), V.dp(1), V.dp(6), V.dp(1));
                pill.setBackground(V.shape(U.alpha(accent, 0.14f), 99, U.alpha(accent, 0.36f)));
                refreshers.add(() -> {
                    pill.setTextColor(accent);
                    pill.setBackground(V.shape(U.alpha(accent, 0.14f), 99, U.alpha(accent, 0.36f)));
                });
                texts.addView(pill, U.llp(U.WRAP, U.WRAP, 7, 0, 0, 0));
            }
        }
        rowHelp.put(row, subtitle == null ? "" : subtitle);
        row.addView(texts, new LinearLayout.LayoutParams(0, U.WRAP, 1f));
        wireDetailRowKeys(row, false);
        list.addView(row, U.llp(U.MATCH, V.dp(33), 0, 1, 0, 1));
        return row;
    }

    /** The arrow at the end of a row that opens something. */
    private TextView arrow() {
        TextView a = settingsText(this, "\u203a", 13, 0xB3FFFFFF, U.REG);
        a.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return a;
    }

    private void focusStyle(final View row, final TextView value) {
        focusStyle(row, value, null);
    }

    private void focusStyle(final View row, final TextView value, final TextView arrow) {
        row.setOnFocusChangeListener((v, has) -> {
            v.setBackground(has ? V.cinemaSurface(true, 10) : V.shape(0, 10, 0));
            if (value != null) value.setTextColor(has ? 0xFFFFFFFF : 0xB3FFFFFF);
            if (arrow != null) arrow.setTextColor(has ? 0xFFFFFFFF : 0xB3FFFFFF);
            if (has) {
                helpText.setText(rowHelp.get(row));
                paneHint.setText(dot(Tr.s(R.string.hint_ok_select), Tr.s(R.string.hint_left_categories)));
            }
        });
    }

    // Rows that Search settings can find: title and help come from their SettingsIndex definition.
    private LinearLayout choice(SettingsIndex.Def d, String key, int def, int[] values, String[] labels) {
        return choice(d.title(), rowHelp(d), key, def, values, labels, isPersonalRow(d.id));
    }

    private View boolChoice(SettingsIndex.Def d, String key, boolean def, String offLabel, String onLabel) {
        return boolChoice(d.title(), d.help(), key, def, offLabel, onLabel, isPersonalRow(d.id));
    }

    private View toggle(SettingsIndex.Def d, String key, boolean def) {
        return toggle(d.title(), d.help(), key, def, isPersonalRow(d.id));
    }

    private LinearLayout action(SettingsIndex.Def d, Text value, Runnable onClick) {
        return action(d.title(), d.help(), value, onClick, isPersonalRow(d.id));
    }

    /** Multi-option row: OK opens a Liquid Glass picker; Left always returns to the left rail (1.8.0). */
    private LinearLayout choice(final String title, final String subtitle, final String key, final int def,
                                final int[] values, final String[] labels, boolean personal) {
        return choice(title, subtitle, key, def, () -> prefs.getInt(key, def), values, labels, personal, which -> {
            prefs.edit().putInt(key, values[which]).apply();
            refreshAll();
        });
    }

    interface Num { int get(); }

    /**
     * The same row, for a setting that needs more than storing (1.9.0, Song at the top): {@code now} is the value it
     * shows, {@code pick} gets the index of the choice made (and stores it itself).
     */
    private LinearLayout choice(final String title, final String subtitle, final String key, final int def, final Num now,
                                final int[] values, final String[] labels, boolean personal, final GlassMenu.Pick pick) {
        final LinearLayout row = rowBase(title, subtitle, personal);
        final TextView val = settingsText(this, "", 13.5f, 0xCCFFFFFF, U.MED);
        val.setSingleLine(true);
        val.setEllipsize(TextUtils.TruncateAt.END);
        val.setGravity(Gravity.END);
        val.setPadding(U.s(6), 0, 0, 0);
        val.setMaxWidth(U.s(220));
        row.addView(val, U.llp(U.WRAP, U.WRAP, 14, 0, 0, 0));
        final Runnable refresh = () -> {
            int v = now.get();
            int idx = indexOf(values, v, def);
            boolean focused = row.hasFocus();
            Label fn = labelFns.get(key);
            SpannableStringBuilder sb = new SpannableStringBuilder();
            sb.append(fn != null ? fn.of(v, labels[idx]) : labels[idx]);
            sb.append("  \u203a");
            val.setText(sb);
            val.setBackground(null);
            val.setTextColor(focused ? 0xFFFFFFFF : 0xCCFFFFFF);
        };
        refreshers.add(refresh);
        focusStyle(row, val);
        row.setOnClickListener(v -> {
            int curIdx = indexOf(values, now.get(), def);
            String[] opts = new String[labels.length];
            for (int i = 0; i < labels.length; i++) opts[i] = (i == curIdx ? "\u2713  " : "") + labels[i];
            glassMenu.show(title, opts, curIdx, pick);
        });
        refresh.run();
        return row;
    }

    /** Two-option row (e.g. °C / °F): OK flips the value; Left always returns to the left rail (1.8.0). */
    private View boolChoice(String title, String subtitle, final String key, final boolean def,
                            final String offLabel, final String onLabel, boolean personal) {
        final LinearLayout row = rowBase(title, subtitle, personal);
        final TextView val = settingsText(this, "", 13.5f, 0xCCFFFFFF, U.MED);
        val.setSingleLine(true);
        val.setGravity(Gravity.END);
        val.setPadding(U.s(6), 0, 0, 0);
        row.addView(val, U.llp(U.WRAP, U.WRAP, 14, 0, 0, 0));
        final Runnable refresh = () -> {
            boolean on = prefs.getBoolean(key, def);
            boolean focused = row.hasFocus();
            val.setText(on ? onLabel : offLabel); // no arrow: OK changes it at once
            val.setTextColor(focused ? 0xFFFFFFFF : 0xCCFFFFFF);
        };
        refreshers.add(refresh);
        focusStyle(row, val);
        row.setOnClickListener(v -> {
            prefs.edit().putBoolean(key, !prefs.getBoolean(key, def)).apply();
            refreshAll();
        });
        refresh.run();
        return row;
    }

    private View toggle(String title, String subtitle, final String key, final boolean def) {
        return toggle(title, subtitle, key, def, false);
    }

    private View toggle(String title, String subtitle, final String key, final boolean def, boolean personal) {
        return switchRow(title, subtitle, () -> prefs.getBoolean(key, def), () -> {
            prefs.edit().putBoolean(key, !prefs.getBoolean(key, def)).apply();
            if ("art_colours".equals(key)) takeAccent();
            else for (Runnable r : refreshers) r.run();
        }, personal);
    }

    interface On { boolean get(); }

    /** The colour the rest of Settings has. Home's can change behind it: {@link #takeAccent} is for all of it at once. */
    private int switchFill() { return V.switchOn(accent, V.themeAccent); }

    /** A row with an on/off switch. The switch shows isOn; pressing OK runs onClick, which changes it. */
    private View switchRow(String title, String subtitle, final On isOn, final Runnable onClick, boolean personal) {
        final LinearLayout row = rowBase(title, subtitle, personal);
        final View sw = new View(this);
        final View knob = new View(this);
        FrameLayout track = new FrameLayout(this);
        track.addView(sw, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        track.addView(knob, U.flp(U.s(18), U.s(18), Gravity.CENTER_VERTICAL | Gravity.START, 3, 0, 3, 0));
        row.addView(track, U.llp(U.s(44), U.s(24), 16, 0, 0, 0));
        final Runnable refresh = () -> {
            boolean on = isOn.get();
            // On: filled with a clear colour (see V.switchOn), a dark knob on the right. Off: an empty outline and a
            // dim knob on the left. So it reads from across the room by colour, fill and knob alike.
            android.graphics.drawable.GradientDrawable t = U.round(on ? switchFill() : 0x14FFFFFF, 12);
            if (!on) t.setStroke(Math.max(1, U.s(1.5f)), 0x73FFFFFF);
            sw.setBackground(t);
            knob.setBackground(U.round(on ? V.INK : 0xA6FFFFFF, 9));
            knob.animate().translationX(on ? U.f(20) : 0).setDuration(150).start();
        };
        refreshers.add(refresh);
        focusStyle(row, null);
        row.setOnClickListener(v -> onClick.run());
        refresh.run();
        return row;
    }

    interface Text { CharSequence get(); }

    /** Optional per-setting value text, e.g. stars for the rating or the weather glyph for Live Weather. */
    interface Label { CharSequence of(int value, String label); }
    private final Map<String, Label> labelFns = new HashMap<>();

    /** The film in Continue watching, for "sleep after this film". */
    private volatile String afterTitle;
    private volatile long afterRemaining;

    private static final String TVLAUNCHER = "com.google.android.tvlauncher", TVREC = "com.google.android.tvrecommendations";
    /** Google TV's own home screen (Chromecast with Google TV, onn., Google TV Streamer...); Android TV's is TVLAUNCHER. */
    static final String LAUNCHERX = "com.google.android.apps.tv.launcherx";
    /** Google's home screens, Android TV's first, each with the screen it opens for Home when Android lists none. */
    private static final String[][] GOOGLE_HOMES = {
            {TVLAUNCHER, TVLAUNCHER + "/.MainActivity"},
            {LAUNCHERX, LAUNCHERX + "/.home.HomeActivity"},
    };

    /**
     * Google's own home screen on this TV as "package/.Activity" for set-home-activity: Android TV's or Google
     * TV's, the one Android lists a HOME screen for. Google TV boxes (the Chromecast HD, Android 14) carry Android
     * TV's launcher too, but only as an empty stub with no screens, so being installed isn't enough. When Android
     * lists neither (switched off), the usual screen of the one installed, Google TV's when both are. Null when the
     * TV has neither: "pm enable" of a package a TV doesn't have fails with "Unknown package".
     * {@code installed}: packages on this TV; {@code homes}: its HOME screens as "package/activity".
     */
    static String googleHome(java.util.Collection<String> installed, List<String> homes) {
        String usual = null;
        for (String[] g : GOOGLE_HOMES) {
            if (installed == null || !installed.contains(g[0])) continue;
            if (homes != null) {
                for (String h : homes) {
                    if (h != null && h.startsWith(g[0] + "/")) return shortComponent(h);
                }
            }
            if (usual == null || LAUNCHERX.equals(g[0])) usual = g[1];
        }
        return usual;
    }

    /**
     * Android TV's recommendations service belongs with Google's home screen ({@code googleHome}): only Android
     * TV's launcher uses it. Google TV boxes carry it as a stub the system keeps switched off, so there it's neither
     * switched back on nor offered as a switch.
     */
    static boolean withRecommendations(String googleHome, boolean recommendationsInstalled) {
        return recommendationsInstalled && TVLAUNCHER.equals(pkgOf(googleHome));
    }

    /** "pkg/pkg.Cls" as "pkg/.Cls", the form the rest of these commands use; anything else as it is. */
    static String shortComponent(String component) {
        int slash = component.indexOf('/');
        if (slash <= 0) return component;
        String pkg = component.substring(0, slash), cls = component.substring(slash + 1);
        return cls.startsWith(pkg + ".") ? pkg + "/" + cls.substring(pkg.length()) : component;
    }

    /**
     * "Make Vesper your home screen" over local ADB. {@code googleHomePkg}: the TV's own home screen, kept switched
     * on so uninstalling Vesper is always safe (null: it has none). {@code restrictedSettings}: Android 13+, where
     * the accessibility service of an app installed outside the Play Store is a "restricted setting" that Android
     * keeps off, and Google TV's Settings have no way to allow it: the app op allows it.
     */
    static String makeHomeCommand(String pkg, String googleHomePkg, boolean restrictedSettings, String a11yServices) {
        StringBuilder c = new StringBuilder();
        if (googleHomePkg != null) c.append("pm enable ").append(googleHomePkg).append("; ");
        c.append("cmd package set-home-activity ").append(pkg).append("/.HomeActivity; ");
        return c.append(homeButtonCommand(pkg, restrictedSettings, a11yServices)).toString();
    }

    /** The Home button's half of it: Vesper's service on ({@code a11yServices}: all that stay on), and Vesper on screen. */
    static String homeButtonCommand(String pkg, boolean restrictedSettings, String a11yServices) {
        StringBuilder c = new StringBuilder();
        if (restrictedSettings) c.append("appops set ").append(pkg).append(" ACCESS_RESTRICTED_SETTINGS allow; ");
        c.append("settings put secure enabled_accessibility_services ").append(shellQuote(a11yServices));
        c.append("; settings put secure accessibility_enabled 1");
        c.append("; am start -a android.intent.action.MAIN -c android.intent.category.HOME -p ").append(pkg);
        return c.toString();
    }

    /**
     * Back to Google's home screen ({@code googleHome}, "package/.Activity"): switched on, with its recommendations
     * where the TV has them, made the home screen, and Vesper's Home-button service taken out of
     * {@code a11yRemaining} (the other accessibility services, kept). {@code enableHome}: its HOME screen itself is
     * switched off, which switching the package on doesn't undo.
     */
    static String googleHomeCommand(String googleHome, boolean enableHome, boolean recommendations, String a11yRemaining) {
        String homePkg = pkgOf(googleHome);
        return "pm enable " + homePkg + (enableHome ? "; pm enable " + googleHome : "")
                + (recommendations ? "; pm enable " + TVREC : "")
                + "; cmd package set-home-activity " + googleHome + "; "
                + (a11yRemaining.isEmpty()
                        ? "settings delete secure enabled_accessibility_services; settings put secure accessibility_enabled 0"
                        : "settings put secure enabled_accessibility_services " + shellQuote(a11yRemaining));
    }

    /** Package of a "package/activity" component; null for null or no package. */
    static String pkgOf(String component) {
        int slash = component == null ? -1 : component.indexOf('/');
        return slash > 0 ? component.substring(0, slash) : null;
    }

    /** {@code component} ("package/.Activity") is among {@code homes} (HOME screens as "package/activity"). */
    static boolean homeListed(String component, List<String> homes) {
        if (component == null || homes == null) return false;
        for (String h : homes) if (h != null && component.equals(shortComponent(h))) return true;
        return false;
    }

    /**
     * Google's home screen is the TV's working Home again: the screen Android opens for Home ({@code defaultHome})
     * belongs to it. Vesper still being Home, Android's chooser ("android/...ResolverActivity"), a Settings fallback
     * screen or none don't count, and neither does its package merely being switched on: its HOME screen can still
     * be off, and then Android can't make it the default.
     */
    static boolean googleHomeRestored(String defaultHome, String googleHome) {
        String google = pkgOf(googleHome);
        return google != null && google.equals(pkgOf(defaultHome));
    }

    /** What putting Google's home screen back needs from the TV: this activity on a TV, a double in host checks. */
    interface HomeTv {
        /** {@link #googleHome} for this TV ("package/.Activity"), or null when it has neither. */
        String googleHome();
        /** Android offers this HOME screen now: its package and the screen itself are switched on. */
        boolean homeOn(String component);
        /** Android TV's recommendations service is installed. */
        boolean recommendations();
        /** The enabled accessibility services, as Android keeps them. */
        String a11yServices();
        /** Runs a shell command over local ADB; null when that isn't possible (Network debugging off). */
        String run(String command);
        /** The screen Android opens for Home now, as "package/activity" (null: none). */
        String defaultHome();
        /** A moment for Android to settle before looking again (called on a worker thread). */
        void settle();
    }

    /**
     * Puts Google's home screen back (its package, its HOME screen when that's switched off, made the default) and
     * takes Vesper's Home-button service out, keeping the other accessibility services. Then looks at what Home
     * opens: null when it's Google's home screen ({@link #googleHomeRestored}), else what to tell the viewer, and
     * Vesper must not be uninstalled. On a worker thread.
     */
    static String restoreGoogleHome(HomeTv tv, String pkg, String cls) {
        String home = tv.googleHome();
        if (home == null) return Tr.s(R.string.restore_no_google); // nothing to put back: no command, nothing changed
        String out = tv.run(googleHomeCommand(home, !tv.homeOn(home), withRecommendations(home, tv.recommendations()),
                removeAccessibilityService(tv.a11yServices(), pkg, cls)));
        boolean back = googleHomeRestored(tv.defaultHome(), home);
        if (!back && out != null) {
            tv.settle();
            back = googleHomeRestored(tv.defaultHome(), home);
        }
        if (back) return null; // also when it was already back and local ADB is off
        return out == null ? Tr.s(R.string.restore_needs_adb) : Tr.s(R.string.restore_failed);
    }

    /** This TV, for {@link #restoreGoogleHome}. */
    private final HomeTv homeTv = new HomeTv() {
        @Override public String googleHome() { return googleHomeHere(); }
        @Override public boolean homeOn(String component) { return homeListed(component, homeScreens(0)); }
        @Override public boolean recommendations() { return installed(TVREC); }
        @Override public String a11yServices() { return currentA11y(); }
        @Override public String run(String command) { return AdbLocal.exec(getApplicationContext(), command); }
        @Override public String defaultHome() { return defaultHomeHere(); }
        @Override public void settle() {
            try {
                Thread.sleep(150);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    };

    /** Installed on this TV, switched on or not. */
    private boolean installed(String pkg) {
        try {
            getPackageManager().getApplicationEnabledSetting(pkg);
            return true;
        } catch (Throwable notInstalled) {
            return false;
        }
    }

    /** {@link #googleHome} for this TV. */
    private String googleHomeHere() {
        List<String> have = new ArrayList<>();
        for (String[] g : GOOGLE_HOMES) if (installed(g[0])) have.add(g[0]);
        // switched-off screens too: the one to put back may be off (googleHome falls back to the usual one)
        return googleHome(have, homeScreens(PackageManager.MATCH_DISABLED_COMPONENTS));
    }

    /** This TV's HOME screens as "package/activity"; {@code flags} 0: only those Android can open now. */
    private List<String> homeScreens(int flags) {
        List<String> homes = new ArrayList<>();
        try {
            Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            for (android.content.pm.ResolveInfo r : getPackageManager().queryIntentActivities(home, flags)) {
                if (r.activityInfo != null) homes.add(r.activityInfo.packageName + "/" + r.activityInfo.name);
            }
        } catch (Throwable ignored) {
            // none known
        }
        return homes;
    }

    /** The screen Android opens for Home now, as "package/.Activity" (its chooser when there's no default). */
    private String defaultHomeHere() {
        try {
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            android.content.pm.ResolveInfo r = getPackageManager().resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
            return r == null || r.activityInfo == null ? null
                    : shortComponent(r.activityInfo.packageName + "/" + r.activityInfo.name);
        } catch (Throwable t) {
            return null;
        }
    }

    private boolean dnsOn() {
        return nextDnsOn(Settings.Global.getString(getContentResolver(), "private_dns_mode"),
                Settings.Global.getString(getContentResolver(), "private_dns_specifier"));
    }

    /**
     * Vesper's NextDNS blocking is on: private DNS by host name, and the host is a NextDNS one. Another private DNS
     * (AdGuard, Cloudflare, your own) is not Vesper's: shown as Off, and never switched off from here.
     */
    static boolean nextDnsOn(String mode, String host) {
        return "hostname".equals(mode) && nextDnsHost(host);
    }

    /** A NextDNS profile's private DNS host: {@code <profile>.dns.nextdns.io}, or its .dns1 and .dns2 forms (Codex's fifth recheck). */
    static boolean nextDnsHost(String host) {
        return host != null && host.trim().toLowerCase(java.util.Locale.ROOT).matches(".+\\.dns[12]?\\.nextdns\\.io");
    }

    /** The private DNS host the TV uses now when it isn't NextDNS (turning NextDNS on would replace it), else null. */
    static String otherDns(String mode, String host) {
        return "hostname".equals(mode) && host != null && !host.trim().isEmpty() && !nextDnsHost(host) ? host.trim() : null;
    }

    private boolean fullOff() {
        return Settings.System.getInt(getContentResolver(), "power_key_definition", 0) == 1;
    }

    private boolean fastAnim() {
        return Settings.Global.getFloat(getContentResolver(), "window_animation_scale", 1f) < 0.9f;
    }

    private boolean enabled(String pkg) {
        try {
            int st = getPackageManager().getApplicationEnabledSetting(pkg);
            return st == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT || st == PackageManager.COMPONENT_ENABLED_STATE_ENABLED;
        } catch (Throwable notInstalled) {
            return false;
        }
    }

    /** Android opens Vesper for Home itself. See {@link #vesperChosenHome}: not the same on every TV. */
    private boolean vesperIsHome() {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        android.content.pm.ResolveInfo r = getPackageManager().resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
        return r != null && r.activityInfo != null && getPackageName().equals(r.activityInfo.packageName);
    }

    /**
     * Android has Vesper down as the home app: it opens Vesper for Home, or Vesper holds the HOME role (Android 10+) or
     * is the preferred home (8 and 9). Where the TV's own launcher declares a higher priority for Home (the Shield's
     * does), Android keeps opening that one whatever is chosen, so {@link #vesperIsHome} stays false there and
     * Vesper's Home button (Accessibility) catches the press instead.
     */
    private boolean vesperChosenHome() {
        if (vesperIsHome()) return true;
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                RoleManager rm = (RoleManager) getSystemService(ROLE_SERVICE);
                return rm != null && rm.isRoleHeld(RoleManager.ROLE_HOME);
            }
            List<android.content.IntentFilter> filters = new ArrayList<>();
            getPackageManager().getPreferredActivities(filters, new ArrayList<>(), getPackageName());
            for (android.content.IntentFilter f : filters) if (f.hasCategory(Intent.CATEGORY_HOME)) return true;
        } catch (Throwable ignored) {
            // not known: only what Android opens for Home, as before
        }
        return false;
    }

    /** The Home screen row: where the remote's Home button goes. */
    static String homeScreenLabel(boolean opensVesper, boolean homeButton) {
        return homeScreenLabel(opensVesper, homeButton, false);
    }

    /**
     * On a Fire TV too, since 1.9.2: Amazon opens its home before any app gets the key (Fire TV test, 14 Dec), but with
     * the Home button service on, Vesper goes over it.
     */
    static String homeScreenLabel(boolean opensVesper, boolean homeButton, boolean fireTv) {
        return opensVesper ? "Vesper" : homeButton ? Tr.s(R.string.home_label_button) : fireTv ? "Fire TV" : "Google TV";
    }

    /**
     * The Home screen row offers "Go back to the Google TV home screen" whenever Home brings up Vesper, as its label
     * says, else "Make Vesper your home screen". Not only when Android itself opens Vesper for Home: on a TV whose
     * launcher has a higher priority (the Shield) that never happens, and the row only ever offered "Make".
     */
    static boolean offersGoBack(boolean opensVesper, boolean homeButton) {
        return opensVesper || homeButton;
    }

    /** "Make Vesper your home screen" took: Android has Vesper down as the home app and its Home button is on. */
    static boolean madeVesperHome(boolean chosenHome, boolean homeButton) {
        return chosenHome && homeButton;
    }

    /** Which half of "Make Vesper your home screen" didn't take, so a report from a TV we don't have says where to look. */
    static String madeHomeFailure(boolean chosenHome) {
        return !chosenHome ? Tr.s(R.string.home_fail_choose) : Tr.s(R.string.home_fail_a11y);
    }

    /**
     * "Go back to the Google TV home screen" took: Home opens Google's ({@link #googleHomeRestored}), Vesper isn't the
     * home app any more, and its Home button service is out of the list.
     */
    static boolean wentBackToGoogle(String defaultHome, String googleHome, boolean chosenHome, boolean serviceListed) {
        return googleHomeRestored(defaultHome, googleHome) && !chosenHome && !serviceListed;
    }

    private String currentA11y() {
        return Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
    }

    private boolean a11yEnabled() {
        return Settings.Secure.getInt(getContentResolver(), Settings.Secure.ACCESSIBILITY_ENABLED, 0) == 1;
    }

    private static final String OK_MARKER = "__VESPER_OK__";

    interface Cmd { String get(); }

    /** True when the colon-separated enabled_accessibility_services list contains pkg/cls (full or short form). */
    static boolean hasAccessibilityService(String current, String pkg, String cls) {
        if (current == null || current.isEmpty() || "null".equals(current)) return false;
        String full = pkg + "/" + cls;
        String shortForm = cls.startsWith(pkg + ".") ? pkg + "/" + cls.substring(pkg.length()) : full;
        for (String raw : current.split(":")) {
            String part = raw.trim();
            if (part.equals(full) || part.equals(shortForm)) return true;
        }
        return false;
    }

    /** Adds pkg/cls to a colon-separated accessibility-service list while preserving all other entries without duplicates. */
    static String addAccessibilityService(String current, String pkg, String cls) {
        String full = pkg + "/" + cls;
        String remaining = removeAccessibilityService(current, pkg, cls);
        return remaining.isEmpty() ? full : remaining + ":" + full;
    }

    /** Removes pkg/cls (full or short form) from a colon-separated accessibility-service list, preserving all other entries. */
    static String removeAccessibilityService(String current, String pkg, String cls) {
        if (current == null || current.isEmpty() || "null".equals(current)) return "";
        String full = pkg + "/" + cls;
        String shortForm = cls.startsWith(pkg + ".") ? pkg + "/" + cls.substring(pkg.length()) : full;
        StringBuilder sb = new StringBuilder();
        for (String raw : current.split(":")) {
            String part = raw.trim();
            if (part.isEmpty() || "null".equals(part) || part.equals(full) || part.equals(shortForm)) continue;
            if (sb.length() > 0) sb.append(':');
            sb.append(part);
        }
        return sb.toString();
    }

    static String shellQuote(String value) {
        return "'" + value.replace("'", "'\\''") + "'";
    }

    /** Evaluates whether a local-ADB device tweak actually succeeded instead of treating any output as success. */
    static boolean commandSucceeded(String output, Boolean stateOk) {
        if (output == null) return false;
        if (stateOk != null) return stateOk;
        if (!output.contains(OK_MARKER)) return false;
        String body = output.replace(OK_MARKER, "").trim().toLowerCase(java.util.Locale.ROOT);
        if (body.isEmpty()) return true;
        return !(body.contains("exception") || body.contains("error:") || body.contains("failure")
                || body.contains("permission denied") || body.contains("inaccessible or not found")
                || body.contains("unknown package"));
    }

    /** Asks first via Liquid Glass modal, runs the command through local ADB, and verifies the resulting state before reporting success. */
    private void confirmRun(String title, String message, final Cmd cmdSupplier, final On verified, final Runnable onDone) {
        confirmRun(title, message, cmdSupplier, verified, onDone, null, null);
    }

    private void confirmRun(String title, String message, final Cmd cmdSupplier, final On verified, final Runnable onDone,
                            final Text whyFailed, final Runnable instead) {
        confirmRun(title, message, cmdSupplier, verified, onDone, whyFailed, instead, false);
    }

    /**
     * {@code whyFailed}: what to say when the change didn't take (null: that it couldn't be applied).
     * {@code instead}: another way, where nothing answers (null: explains how to switch debugging on).
     * {@code insteadAlways}: the other way also when Android's debugging prompt wasn't allowed or the change didn't
     * take (1.9.0, the song's Notification access: Android's own page is a way that needs no prompt).
     */
    private void confirmRun(String title, String message, final Cmd cmdSupplier, final On verified, final Runnable onDone,
                            final Text whyFailed, final Runnable instead, final boolean insteadAlways) {
        glassMenu.confirm(title, message, Tr.s(R.string.yes_apply), () -> {
            say(Tr.s(R.string.working), Toast.LENGTH_SHORT);
            U.ADB.execute(() -> {
                final String cmd = cmdSupplier.get();
                final String out = AdbLocal.exec(getApplicationContext(), "( " + cmd + " ) && echo " + OK_MARKER);
                Boolean stateOk = null;
                if (out != null && verified != null) {
                    boolean ok = verified.get();
                    if (!ok) {
                        try { Thread.sleep(150); } catch (InterruptedException ignored) {}
                        ok = verified.get();
                    }
                    stateOk = ok;
                }
                final boolean succeeded = commandSucceeded(out, stateOk);
                U.MAIN.post(() -> {
                    android.content.Context ctx = getApplicationContext();
                    if (out == null) {
                        final boolean fireTv = fireTv();
                        final int why = adbFailure(AdbLocal.state, fireTv, adbOn());
                        if (why == ADB_ALLOW && !(insteadAlways && instead != null)) {
                            say(Tr.s(R.string.adb_allow_prompt), Toast.LENGTH_LONG);
                        } else if (isFinishing() || isDestroyed()) {
                            // nothing to show it on
                        } else if (why == ADB_FIRE_TV) {
                            glassMenu.show(getString(R.string.firetv_no_tweaks_title), getString(R.string.firetv_no_tweaks_text),
                                    new String[] {getString(R.string.ok)}, -1, pick -> { });
                        } else if (instead != null) {
                            instead.run();
                        } else {
                            glassMenu.confirm(Tr.s(R.string.adb_needed_title),
                                    fireTv ? getString(R.string.firetv_debugging_steps)
                                            : networkDebuggingHelp(LAUNCHERX.equals(pkgOf(googleHomeHere())), Build.VERSION.SDK_INT),
                                    Tr.s(R.string.open_system_settings),
                                    () -> Apps.start(SettingsActivity.this, new Intent(Settings.ACTION_SETTINGS)));
                        }
                    } else if (!succeeded && insteadAlways && instead != null) {
                        if (!isFinishing() && !isDestroyed()) instead.run(); // didn't take: Android's own page may still
                    } else if (!succeeded) {
                        CharSequence why = whyFailed == null ? null : whyFailed.get();
                        say(why != null ? why.toString() : Tr.s(R.string.apply_failed), Toast.LENGTH_LONG);
                    } else {
                        if (onDone != null) onDone.run(); // gives its own feedback
                        else say(Tr.s(R.string.done), Toast.LENGTH_SHORT);
                    }
                    if (!isFinishing() && !isDestroyed()) {
                        for (Runnable r : refreshers) r.run();
                    }
                });
            });
        });
    }

    /** Amazon's Fire TV: its maker, or the feature Fire TVs declare. */
    static boolean isFireTv(String manufacturer, boolean fireTvFeature) {
        return "Amazon".equalsIgnoreCase(manufacturer) || fireTvFeature;
    }

    private boolean fireTv() {
        return isFireTv(Build.MANUFACTURER, getPackageManager().hasSystemFeature("amazon.hardware.fire_tv"));
    }

    /** Android's own ADB debugging switch (on a Fire TV: Developer options, ADB debugging). */
    private boolean adbOn() {
        return Settings.Global.getInt(getContentResolver(), Settings.Global.ADB_ENABLED, 0) == 1;
    }

    /** What a local ADB run that got no answer says (1.7.0). */
    static final int ADB_ALLOW = 0, ADB_HOW_TO = 1, ADB_FIRE_TV = 2;

    /**
     * {@code state}: {@link AdbLocal#state} after the run. "waiting": Android's prompt is on screen, so allow it.
     * A Fire TV whose ADB debugging is on and still doesn't answer (Fire OS 8, 13 Dec: it answers a computer, never
     * the TV itself): say that Vesper can't do it there, not how to switch on what's already on. Otherwise the steps.
     */
    static int adbFailure(String state, boolean fireTv, boolean debuggingOn) {
        if ("waiting".equals(state)) return ADB_ALLOW;
        return fireTv && debuggingOn && "off".equals(state) ? ADB_FIRE_TV : ADB_HOW_TO;
    }

    /**
     * "Network debugging needed": how to switch on what Vesper's local ADB uses (port 5555). Google TV
     * ({@code googleTv}: Google TV's launcher is this TV's Google home) keeps Developer options under System. From
     * Android TV 13 ({@code sdk} 33, as on the Chromecast HD with Google TV on Android 14) it has only Wireless
     * debugging, which pairs over TLS and can't be used from the TV itself, so there it takes a computer once, or the
     * computer runs the script. Older Google TV isn't promised a menu it may not have: whichever of Network or USB
     * debugging it lists, with the computer as the fallback.
     */
    static String networkDebuggingHelp(boolean googleTv, int sdk) {
        if (googleTv && sdk >= 33) {
            return Tr.s(R.string.adb_help_gtv13);
        }
        if (googleTv) {
            return Tr.s(R.string.adb_help_gtv);
        }
        return Tr.s(R.string.adb_help_atv);
    }

    private LinearLayout action(String title, String subtitle, final Text value, final Runnable onClick) {
        return action(title, subtitle, value, onClick, false);
    }

    private LinearLayout action(String title, String subtitle, final Text value, final Runnable onClick, boolean personal) {
        return action(title, subtitle, value, onClick, personal, onClick != null);
    }

    /**
     * {@code opens}: OK opens something (a menu, a question, a page, an app), so the row ends in an arrow. Its own
     * view (1.9.2): a long value is cut short before it, and no value has to bring its own.
     */
    private LinearLayout action(String title, String subtitle, final Text value, final Runnable onClick, boolean personal, boolean opens) {
        final LinearLayout row = rowBase(title, subtitle, personal);
        final TextView val = settingsText(this, "", 13, 0xB3FFFFFF, U.REG);
        val.setSingleLine(true);
        val.setEllipsize(TextUtils.TruncateAt.END);
        val.setMaxWidth(U.s(220));
        val.setGravity(Gravity.END);
        row.addView(val, U.llp(U.WRAP, U.WRAP, 12, 0, 0, 0));
        final TextView arrow = opens ? arrow() : null;
        if (arrow != null) row.addView(arrow, U.llp(U.WRAP, U.WRAP, 6, 0, 0, 0));
        final Runnable refresh = () -> val.setText(value == null ? "" : value.get());
        refreshers.add(refresh);
        focusStyle(row, val, arrow);
        if (onClick != null) row.setOnClickListener(v -> { onClick.run(); refresh.run(); });
        refresh.run();
        return row;
    }

    private void buildNuvioStatus() {
        final LinearLayout row = rowBase(SettingsIndex.CW_ACCESS.title(), connectionDetail);
        final TextView value = V.text(this, connectionReady ? Tr.s(R.string.cw_allowed) : Tr.s(R.string.value_allow_plain) + "  \u203a", 10, 400, 0xB3FFFFFF);
        row.addView(value, U.llp(U.WRAP, U.WRAP, 12, 0, 0, 0));
        statusRow = row;
        statusValue = value;
        focusStyle(row, value);
        row.setOnClickListener(view -> requestWatchNextAccess());
    }

    private void updateConnectionStatus() {
        if (connectionLoading) return;
        connectionLoading = true;
        final String pkg = U.nuvioPkg(this);
        final boolean fillOthers = prefs.getBoolean(U.P_HERO_FILL, true);
        U.IO.execute(() -> {
            final Nuvio.Result result = Nuvio.load(getApplicationContext(), fillOthers);
            for (Nuvio.Item it : result.continueWatching) {
                if (it.minutesKnown() && it.durationMs > 60_000L && it.positionMs > 0 && it.durationMs > it.positionMs) {
                    afterRemaining = it.durationMs - it.positionMs;
                    afterTitle = it.title;
                    break;
                }
            }
            U.MAIN.post(() -> {
                connectionLoading = false;
                if (isFinishing() || isDestroyed()) return;
                if (!pkg.equals(U.nuvioPkg(this))) { updateConnectionStatus(); return; }
                String app = U.nuvioLabel(this, pkg);
                boolean permOk = hasTvListingsPerm() && result.error == null;
                int nuvioCount = Math.max(result.nuvioPicks, result.nuvioContinue);
                int otherCw = Math.max(0, result.continueWatching.size() - result.nuvioContinue);
                int total = nuvioCount + otherCw;
                connectionNuvioCount = nuvioCount;
                connectionTotalCount = total;
                connectionReady = permOk;

                connectionLabel.setVisibility(permOk ? View.GONE : View.VISIBLE);
                if (!permOk) {
                    connectionDetail = Tr.s(R.string.cw_select_allow);
                    connectionLabel.setText(dot(Tr.s(R.string.cw_continue_watching), Tr.s(R.string.cw_permission_needed)));
                } else if (total == 0) {
                    connectionDetail = Tr.s(R.string.cw_allowed_nothing);
                } else if (nuvioCount > 0 && otherCw > 0) {
                    connectionDetail = Tr.s(R.string.cw_detail_both, nuvioCount, app, otherCw);
                } else if (nuvioCount > 0) {
                    connectionDetail = Tr.n(R.plurals.cw_detail_app, nuvioCount, result.nuvioContinue, app);
                } else {
                    connectionDetail = Tr.n(R.plurals.cw_detail_other, otherCw);
                }
                if (statusRow != null) {
                    rowHelp.put(statusRow, connectionDetail);
                    statusValue.setText(connectionReady ? (total > 0 ? Tr.s(R.string.cw_allowed_count, total) : Tr.s(R.string.cw_allowed))
                            : Tr.s(R.string.value_allow_plain) + "  \u203a");
                    if (statusRow.hasFocus()) helpText.setText(connectionDetail);
                }
                refreshAll();
            });
        });
    }

    private TextView settingsText(android.content.Context context, String text, float units, int colour, Typeface face) {
        int weight = face == U.BOLD ? 700 : face == U.MED ? 500 : 400;
        return V.text(context, text, units * .75f, weight, colour);
    }

    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) {
        super.onRequestPermissionsResult(c, p, r);
        for (Runnable x : refreshers) x.run();
        updateConnectionStatus();
        if (c == 3 && r != null && r.length > 0) afterWatchNextRequest(); // empty: the request was interrupted
    }

    /** What "Continue watching access" does once Android has answered its request. */
    static final int CW_ALLOWED = 0, CW_NOT_HERE = 1, CW_APP_INFO = 2, CW_ASKS_AGAIN = 3, CW_POLICY = 4;

    /**
     * {@code allowed}: Android gave Vesper the TV listings permission; {@code asksAgain}: Android would show its
     * question again (you pressed Deny once). Otherwise the row used to do nothing at all: after a second "Deny", or
     * on a TV that never asks, the request is turned down without a word, and Vesper's App info is where to allow it.
     * Unless there's nothing App info could allow ({@code fireTv}: Fire TV; {@code grantable}: Android's TV provider
     * is there and its TV listings permission is one you can allow, as on Android TV 11 and Google TV 14), or the
     * TV's administrator has turned it down ({@code byPolicy}: a managed TV), which App info can't change either.
     */
    static int watchNextAnswer(boolean allowed, boolean asksAgain, boolean fireTv, boolean grantable, boolean byPolicy) {
        if (allowed) return CW_ALLOWED;
        if (fireTv || !grantable) return CW_NOT_HERE;
        if (byPolicy) return CW_POLICY;
        return asksAgain ? CW_ASKS_AGAIN : CW_APP_INFO;
    }

    private void afterWatchNextRequest() {
        if (isFinishing() || isDestroyed()) return;
        boolean fireTv = fireTv();
        boolean grantable = Opened.grantable(getPackageManager());
        boolean asksAgain;
        try {
            asksAgain = shouldShowRequestPermissionRationale("android.permission.READ_TV_LISTINGS");
        } catch (Throwable t) {
            asksAgain = false;
        }
        boolean byPolicy;
        try {
            byPolicy = getPackageManager().isPermissionRevokedByPolicy("android.permission.READ_TV_LISTINGS", getPackageName());
        } catch (Throwable t) {
            byPolicy = false;
        }
        int answer = watchNextAnswer(hasTvListingsPerm(), asksAgain, fireTv, grantable, byPolicy);
        if (answer == CW_NOT_HERE) {
            say(Tr.s(R.string.cw_not_here), Toast.LENGTH_LONG);
        } else if (answer == CW_POLICY) {
            say(Tr.s(R.string.cw_policy), Toast.LENGTH_LONG);
        } else if (answer == CW_APP_INFO) {
            glassMenu.confirm(Tr.s(R.string.cw_allow_title), Tr.s(R.string.cw_app_info), Tr.s(R.string.open_app_info), () -> {
                if (!Apps.start(this, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName())))) {
                    Apps.start(this, new Intent(Settings.ACTION_SETTINGS));
                }
            });
        }
    }

    private void registerValueGlyphs() {
        final int g = U.s(13);
        labelFns.put(U.P_ATMOSPHERE, (v, lab) -> {
            if (v != AtmosphereView.MODE_LIVE_WEATHER || !prefs.contains("wx_temp")) return lab;
            return Glyphs.with(Glyphs.weather(this, prefs.getInt("wx_code", 0), prefs.getBoolean("wx_day", true), U.s(15)),
                    dot(Tr.s(R.string.atmo_live), U.formatTemp(this, prefs.getInt("wx_temp", 0))));
        });
        labelFns.put(U.P_POSTER_LABELS, (v, lab) -> Glyphs.with(Glyphs.poster(g, 0xCCFFFFFF), lab));
        labelFns.put(U.P_SPOT_MIN_RATING, (v, lab) -> v <= 0 ? Tr.s(R.string.rating_any)
                : Glyphs.with(Glyphs.stars(v / 20f, U.s(10), 0xFFF2C06A, 0x38FFFFFF), String.format(java.util.Locale.ROOT, "%.1f", v / 10f)));
        labelFns.put(U.P_HERO_SECS, (v, lab) -> Glyphs.with(Glyphs.ring(v / 60f, g, 0x38FFFFFF, accent), lab));
    }

    /** The sleep timer's steps in Settings: Off, 30, 60, 90 minutes, after the film in Continue watching, then Off again; from Bedtime or a set time to Off. */
    static int nextSleep(int mode, boolean film) {
        int[] order = {0, 30, 60, 90, -1};
        int idx = order.length - 1;
        for (int i = 0; i < order.length; i++) if (order[i] == mode) idx = i;
        int next = order[(idx + 1) % order.length];
        return next == -1 && !film ? 0 : next;
    }

    private void nextSleep() {
        int next = nextSleep(Sleep.mode(this), afterTitle != null);
        long now = System.currentTimeMillis();
        if (next == 0) {
            Sleep.stop(this);
        } else if (next > 0) {
            Sleep.start(this, next);
            if (next == 30 && !Sleep.possible(this)) say(Tr.s(R.string.sl_cant), Toast.LENGTH_LONG); // now, not when the time is up
        } else {
            long at = now + afterRemaining + 3 * 60_000L; // a few minutes for the credits
            String t = afterTitle.length() > 22 ? afterTitle.substring(0, 21).trim() + "\u2026" : afterTitle;
            Sleep.set(this, -1, at, dot(Tr.s(R.string.sleep_after, t), Sleep.END));
        }
    }

    private String bedtimeValue() {
        int at = Sleep.bedtime(this);
        return at < 0 ? Tr.s(R.string.off) : timeOfDay(at);
    }

    private String timeOfDay(int minute) {
        return Sleep.clock(this, Sleep.next(System.currentTimeMillis(), minute, 0, java.util.TimeZone.getDefault()));
    }

    /** Off, then every half hour of the day, from six in the evening on (GitHub #8). */
    private void pickBedtime() {
        final int[] at = new int[49];
        final String[] opts = new String[at.length];
        int now = Sleep.bedtime(this), cur = 0;
        for (int i = 0; i < at.length; i++) {
            at[i] = i == 0 ? -1 : (18 * 60 + (i - 1) * 30) % (24 * 60);
            if (at[i] == now) cur = i;
            opts[i] = (at[i] == now ? "\u2713  " : "") + (i == 0 ? Tr.s(R.string.off) : timeOfDay(at[i]));
        }
        glassMenu.show(SettingsIndex.BEDTIME.title(), opts, cur, which -> {
            Sleep.setBedtime(this, at[which]);
            if (at[which] >= 0 && !Sleep.possible(this)) say(Tr.s(R.string.sl_cant), Toast.LENGTH_LONG);
            refreshAll();
            refreshRailSleep(); // within the hour before, tonight's timer is set at once
        });
    }

    private String themeName() {
        String id = prefs.getString("theme", "ember");
        for (String[] t : V.THEMES) if (t[0].equals(id)) return t[1];
        return V.THEMES[0][1];
    }

    private void applyTheme(String id) {
        prefs.edit().putString("theme", id).apply();
        V.loadTheme(this);
        V.artAccent = null;
        takeAccent();
    }

    /** Gives all of Settings the colour of now: the artwork's, or the theme's. */
    private void takeAccent() {
        if (!prefs.getBoolean("art_colours", true)) V.artAccent = null; // Home does this too, unless Android has closed it
        accent = V.cinemaAccent();
        drawerGlass.setGlassTint(glassTint(peekActive));
        for (TextView sh : sectionHeaders) sh.setTextColor(accent);
        if (brandMark != null) brandMark.setColor(accent);
        updateRailSelectionStyle();
        refreshAll();
    }

    // ------------------------------------------------------------------ Storage
    // The 16 GB Shield fills up: apps grow their caches until Android warns that space is low. This section shows
    // a visual storage bar, clears every app's cache in one go ("pm trim-caches", through local ADB) and lists
    // the biggest apps, each opening its App info.

    private static final class AppSize { String pkg, label; long app, data, total; }
    private List<AppSize> bigApps;  // biggest apps first; null = not measured yet
    private long cacheBytes = -1;   // all apps' caches together; -1 = not measured yet
    private int measureTicket;      // newest scan; older in-flight results are dropped
    private int measuringTicket = -1; // the scan running (or done) for it: a redraw while it runs doesn't start another
    private boolean remeasureOnResume;

    private void buildStorageRows() {
        long free = freeBytes();
        long total = Math.max(1L, totalBytes());
        long used = Math.max(0L, total - free);
        float usedFrac = Math.max(0.04f, Math.min(1f, used / (float) total));

        // Visual storage summary card: pressing OK clears all app caches.
        final LinearLayout card = U.col(this);
        card.setPadding(V.dp(14), V.dp(12), V.dp(14), V.dp(12));
        card.setFocusable(true);
        card.setFocusableInTouchMode(true);
        card.setTag(SettingsIndex.CACHES.tag());
        card.setBackground(V.shape(0x14FFFFFF, 14, 0x22FFFFFF));

        LinearLayout top = U.row(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = V.text(this, Tr.s(R.string.storage_internal), 11.5f, 600, V.TEXT);
        top.addView(title, new LinearLayout.LayoutParams(0, U.WRAP, 1));
        final TextView freeTxt = V.text(this,
                Tr.s(R.string.storage_free_of, Formatter.formatShortFileSize(this, free), Formatter.formatShortFileSize(this, total)),
                10f, 600, accent);
        top.addView(freeTxt);
        card.addView(top, U.llp(U.MATCH, U.WRAP, 0, 0, 0, 8));

        // Progress bar (track + weighted accent fill)
        LinearLayout bar = U.row(this);
        bar.setBackground(V.shape(0x22FFFFFF, 99, 0));
        final View fill = new View(this);
        fill.setBackground(V.shape(accent, 99, 0));
        bar.addView(fill, new LinearLayout.LayoutParams(0, U.MATCH, usedFrac));
        View rem = new View(this);
        bar.addView(rem, new LinearLayout.LayoutParams(0, U.MATCH, Math.max(0.01f, 1f - usedFrac)));
        card.addView(bar, U.llp(U.MATCH, V.dp(6), 0, 0, 0, 10));

        LinearLayout bot = U.row(this);
        bot.setGravity(Gravity.CENTER_VERTICAL);
        final TextView cacheTxt = V.text(this,
                cacheBytes > 0 ? Tr.s(R.string.storage_caches, Formatter.formatShortFileSize(this, cacheBytes)) : Tr.s(R.string.storage_clear_help),
                9.5f, 400, U.alpha(V.TEXT, 0.70f));
        V.ellipsize(cacheTxt);
        bot.addView(cacheTxt, new LinearLayout.LayoutParams(0, U.WRAP, 1));

        final TextView clearPill = V.text(this, Tr.s(R.string.storage_clear_pill), 9.5f, 600, V.INK);
        clearPill.setPadding(V.dp(10), V.dp(4), V.dp(10), V.dp(4));
        clearPill.setBackground(V.shape(accent, 99, 0));
        bot.addView(clearPill, U.llp(U.WRAP, U.WRAP, 10, 0, 0, 0));
        card.addView(bot, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));

        refreshers.add(() -> {
            long f = freeBytes(), tot = Math.max(1L, totalBytes());
            freeTxt.setText(Tr.s(R.string.storage_free_of, Formatter.formatShortFileSize(this, f), Formatter.formatShortFileSize(this, tot)));
            freeTxt.setTextColor(accent);
            fill.setBackground(V.shape(accent, 99, 0));
            clearPill.setBackground(V.shape(accent, 99, 0));
            cacheTxt.setText(cacheBytes > 0 ? Tr.s(R.string.storage_caches, Formatter.formatShortFileSize(this, cacheBytes))
                    : Tr.s(R.string.storage_clear_help));
        });
        rowHelp.put(card, Tr.s(R.string.storage_card_help));
        card.setOnFocusChangeListener((v, has) -> {
            v.setBackground(has ? V.cinemaSurface(true, 14) : V.shape(0x14FFFFFF, 14, 0x22FFFFFF));
            if (has) {
                helpText.setText(rowHelp.get(card));
                paneHint.setText(dot(Tr.s(R.string.hint_ok_clear_caches), Tr.s(R.string.hint_left_categories)));
            }
        });
        card.setOnClickListener(v -> clearCaches());
        wireDetailRowKeys(card, false);
        list.addView(card, U.llp(U.MATCH, U.WRAP, 0, 5, 0, 8));

        if (!usageAccess()) {
            action(SettingsIndex.BIGGEST.title(), Tr.s(R.string.biggest_help), () -> Tr.s(R.string.value_allow_plain),
                    () -> confirmRun(Tr.s(R.string.biggest_title),
                            Tr.s(R.string.biggest_text),
                            () -> "appops set " + getPackageName() + " GET_USAGE_STATS allow",
                            this::usageAccess, this::remeasure));
            return;
        }
        if (bigApps == null) {
            action(SettingsIndex.BIGGEST.title(), Tr.s(R.string.biggest_measuring_help), () -> Tr.s(R.string.biggest_measuring), null);
            measureIfSeen();
            return;
        }
        // 1.8.0: one compact row opens a Liquid Glass list instead of pushing six inline app rows down Device & remote
        action(SettingsIndex.BIGGEST, this::biggestAppsSummary, this::openBiggestAppsMenu);
    }

    /** Reads every app's size: once (also when the page is redrawn while it reads), and only for an open fold (1.9.1). */
    private void measureIfSeen() {
        if (openFolds.contains(FOLD_TV) && bigApps == null && measuringTicket != measureTicket && usageAccess()) measureStorage();
    }

    private CharSequence biggestAppsSummary() {
        if (bigApps == null || bigApps.isEmpty()) return Tr.s(R.string.none);
        int shown = Math.min(6, bigApps.size());
        long sum = 0L;
        for (int i = 0; i < shown; i++) sum += bigApps.get(i).total;
        return Formatter.formatShortFileSize(this, sum);
    }

    private void openBiggestAppsMenu() {
        if (bigApps == null || bigApps.isEmpty()) return;
        // A measurement may finish while this menu is open. Its labels and actions must keep the same apps.
        final List<AppSize> shownApps = new ArrayList<>(bigApps.subList(0, Math.min(6, bigApps.size())));
        final int shown = shownApps.size();
        String[] opts = new String[shown];
        for (int i = 0; i < shown; i++) {
            AppSize a = shownApps.get(i);
            opts[i] = dot(a.label, Formatter.formatShortFileSize(this, a.total));
        }
        glassMenu.show(SettingsIndex.BIGGEST.title(), SettingsIndex.BIGGEST.help(), opts, -1, which -> {
            if (which < 0 || which >= shown) return;
            remeasureOnResume = true;
            Apps.start(this, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:" + shownApps.get(which).pkg)));
        });
    }

    private static long freeBytes() {
        try { return new StatFs(Environment.getDataDirectory().getPath()).getAvailableBytes(); } catch (Throwable t) { return 0; }
    }

    private static long totalBytes() {
        try { return new StatFs(Environment.getDataDirectory().getPath()).getTotalBytes(); } catch (Throwable t) { return 0; }
    }

    /** The four choices, in the setting's order (NowPlaying.OFF, WORDS, COVER, COVER_ONLY). */
    static String[] songTopLabels() { // also Home's pill at the top left (1.9.1): both places say the same
        return new String[] {Tr.s(R.string.off), Tr.s(R.string.song_top_words), Tr.s(R.string.song_top_cover),
                Tr.s(R.string.song_top_cover_only)};
    }

    /** The choice, with Android's notification access (taken back in Android's Settings: Off here too). */
    private int songTop() {
        int c = NowPlaying.choice(prefs.getInt(U.P_SONG_TOP, NowPlaying.OFF));
        return c != NowPlaying.OFF && NowPlaying.allowed(this) ? c : NowPlaying.OFF;
    }

    /** Song at the top (1.9.0): a choice of four (Kristof, 20 Dec), the usual choice row. Anything but Off needs notification access first. */
    private View songTopRow(final SettingsIndex.Def d) {
        return choice(d.title(), d.help(), U.P_SONG_TOP, NowPlaying.OFF, this::songTop,
                new int[] {NowPlaying.OFF, NowPlaying.WORDS, NowPlaying.COVER, NowPlaying.COVER_ONLY}, songTopLabels(),
                isPersonalRow(d.id), this::songTopPick);
    }

    /**
     * Counts the picks of Song at the top, across every Settings screen (main thread only): an earlier pick's access,
     * still on its way, never overrules a later one (Off too), not even one made on a Settings screen opened since.
     */
    private static int songAsk;
    /** A choice waiting on Android's Notification access page (0: none), made when Settings is back if the access is on. */
    private int songAfterPage, songAfterPageAsk;

    /**
     * Off, or a choice once notification access is allowed. Without it: a Fire TV says at once that it can't; elsewhere
     * Vesper asks, switches it on over the TV's own debugging, and where that doesn't answer opens Android's own
     * Notification access page. The choice is stored only once the access is really on, and only if it's still the
     * newest pick.
     */
    private void songTopPick(int which) {
        final int choice = NowPlaying.choice(which);
        final int ask = ++songAsk;
        songAfterPage = NowPlaying.OFF;
        if (choice == NowPlaying.OFF || NowPlaying.allowed(this)) {
            songTopSave(choice);
            return;
        }
        if (fireTv()) {
            glassMenu.show(Tr.s(R.string.firetv_no_tweaks_title), Tr.s(R.string.now_playing_fire_tv),
                    new String[] {Tr.s(R.string.ok)}, -1, pick -> { });
            return;
        }
        confirmRun(Tr.s(R.string.now_playing_allow_title), Tr.s(R.string.now_playing_allow),
                () -> NowPlaying.allowCommand(getPackageName()),
                () -> NowPlaying.allowed(this),
                () -> {
                    // chosen again meanwhile (Off, say, here or on another Settings screen), or this screen is closed
                    if (!songAskCurrent(ask) || !NowPlaying.allowed(this)) return;
                    songTopSave(choice);
                    say(Tr.s(R.string.done), Toast.LENGTH_SHORT);
                }, null, () -> songTopPage(ask, choice), true);
    }

    /** This pick is still the newest, and its Settings screen still open: only then may its access store it. */
    private boolean songAskCurrent(int ask) {
        return ask == songAsk && !isFinishing() && !isDestroyed();
    }

    private void songTopSave(int choice) {
        prefs.edit().putInt(U.P_SONG_TOP, choice).apply();
        refreshAll();
        HomeActivity.songAccessChanged(); // the same choice as stored before: no setting changes to tell Home
    }

    /**
     * Where the TV's own debugging doesn't answer (Google TV from Android 13, or debugging off), its prompt wasn't
     * allowed, or Android didn't take the change: Android's own Notification access page, where the TV has one. Without
     * it: allow the prompt, say it didn't take, or how to switch debugging on, as for the other changes.
     */
    private void songTopPage(final int ask, final int choice) {
        if (!songAskCurrent(ask)) return;
        final Intent page = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
        if (page.resolveActivity(getPackageManager()) == null) {
            String state = AdbLocal.state;
            if ("waiting".equals(state)) say(Tr.s(R.string.adb_allow_prompt), Toast.LENGTH_LONG);
            else if ("ok".equals(state)) say(Tr.s(R.string.apply_failed), Toast.LENGTH_LONG); // answered, didn't take
            else glassMenu.confirm(Tr.s(R.string.adb_needed_title),
                    networkDebuggingHelp(LAUNCHERX.equals(pkgOf(googleHomeHere())), Build.VERSION.SDK_INT),
                    Tr.s(R.string.open_system_settings), () -> Apps.start(SettingsActivity.this, new Intent(Settings.ACTION_SETTINGS)));
            return;
        }
        glassMenu.confirm(Tr.s(R.string.now_playing_page_title), Tr.s(R.string.now_playing_page), Tr.s(R.string.now_playing_page_open), () -> {
            if (!songAskCurrent(ask)) return;
            songAfterPage = choice;
            songAfterPageAsk = ask;
            if (!Apps.start(SettingsActivity.this, page)) {
                songAfterPage = NowPlaying.OFF;
                say(Tr.s(R.string.apply_failed), Toast.LENGTH_LONG);
            }
        });
    }

    /** Back from Android's Notification access page: the choice, if the access is on now and nothing was picked since. */
    private void songTopBack() {
        int choice = songAfterPage;
        songAfterPage = NowPlaying.OFF;
        if (choice == NowPlaying.OFF || !songAskCurrent(songAfterPageAsk)) return;
        if (NowPlaying.allowed(this)) {
            songTopSave(choice);
            say(Tr.s(R.string.done), Toast.LENGTH_SHORT);
        }
    }

    private boolean usageAccess() {
        try {
            AppOpsManager ops = (AppOpsManager) getSystemService(APP_OPS_SERVICE);
            int mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), getPackageName());
            return mode == AppOpsManager.MODE_ALLOWED || (mode == AppOpsManager.MODE_DEFAULT
                    && checkSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED);
        } catch (Throwable t) {
            return false;
        }
    }

    /** Sizes every installed app in the background, then redraws Device & remote if it's still open. */
    private void measureStorage() {
        final int ticket = ++measureTicket;
        measuringTicket = ticket;
        final android.content.Context app = getApplicationContext();
        U.IO.execute(() -> {
            List<AppSize> all = new ArrayList<>();
            long cache = 0;
            try {
                StorageStatsManager ssm = (StorageStatsManager) app.getSystemService(STORAGE_STATS_SERVICE);
                PackageManager pm = app.getPackageManager();
                for (ApplicationInfo ai : pm.getInstalledApplications(0)) {
                    try {
                        StorageStats st = ssm.queryStatsForPackage(ai.storageUuid, ai.packageName, android.os.Process.myUserHandle());
                        // Unmodified preinstalled apps live on read-only /system, so only their /data usage counts against free space.
                        boolean romOnly = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                                && (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0;
                        AppSize a = new AppSize();
                        a.pkg = ai.packageName;
                        a.label = String.valueOf(pm.getApplicationLabel(ai));
                        a.app = romOnly ? 0 : st.getAppBytes();
                        a.data = st.getDataBytes(); // includes the cache
                        a.total = a.app + a.data;
                        cache += st.getCacheBytes();
                        if (a.total > 0) all.add(a);
                    } catch (Throwable skip) {
                        // an app being installed or removed right now
                    }
                }
            } catch (Throwable ignored) {}
            Collections.sort(all, (x, y) -> Long.compare(y.total, x.total));
            final List<AppSize> top = new ArrayList<>(all.subList(0, Math.min(8, all.size())));
            final long caches = cache;
            U.MAIN.post(() -> {
                if (ticket != measureTicket) return;
                bigApps = top;
                cacheBytes = caches;
                redrawStorage();
            });
        });
    }

    private void remeasure() {
        if (bigApps == null) {
            cacheBytes = -1;
            measureTicket++;
            redrawStorage();
            return;
        }
        // Keep the list on screen while the sizes are read again, so focus stays on the app you just opened.
        measureStorage();
    }

    /** Rebuilds the Device & remote pane without jumping scroll or stealing rail focus; waits while a dialog is open. */
    private void redrawStorage() {
        if (isFinishing() || isDestroyed() || !"device".equals(page)) return;
        if (overlayOpen()) { U.MAIN.postDelayed(this::redrawStorage, 400); return; } // the phone's card too: it has the highlight
        final View f = getCurrentFocus();
        final boolean wasRail = isInRail(f);
        final Object tag = f == null ? null : f.getTag();
        final int sy = scroll.getScrollY();
        buildDetail();
        postFocus(scroll, () -> {
            scroll.scrollTo(0, sy);
            if (!wasRail) focusRow(tag instanceof String ? (String) tag : null);
        });
    }

    private void clearCaches() {
        final long before = freeBytes();
        confirmRun(Tr.s(R.string.caches_title),
                Tr.s(R.string.caches_text),
                () -> "pm trim-caches 1000G", null, () -> {
                    long freed = freeBytes() - before;
                    say(freed > 1_000_000 ? Tr.s(R.string.caches_freed, Formatter.formatShortFileSize(this, freed)) : Tr.s(R.string.caches_nothing),
                        Toast.LENGTH_LONG);
                    remeasure();
                });
    }

    private void done() {
        say(Tr.s(R.string.done), Toast.LENGTH_SHORT);
    }

    // ------------------------------------------------------------------ Netflix button (SHIELD remote)
    // NVIDIA's system starts Netflix straight from the button, before any app sees the key, so the only way
    // to stop it is to switch the Netflix app off (its data and sign-in are kept). The button then opens
    // Netflix's Play Store page instead, and HomeButtonService sends you straight back from there.

    private static final String NETFLIX = "com.netflix.ninja";

    /** 1 = Netflix is installed and on, 0 = installed but switched off, -1 = not installed. */
    private int netflixState() {
        try {
            int s = getPackageManager().getApplicationEnabledSetting(NETFLIX);
            return s == PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                    || s == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER
                    || s == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED ? 0 : 1;
        } catch (IllegalArgumentException notInstalled) {
            return -1;
        }
    }

    /** The button is "disabled" when it can't start Netflix and Vesper sends you back from the Play Store. */
    private boolean netflixButtonOff() {
        return netflixState() != 1 && prefs.getBoolean(U.P_QUIET_NETFLIX, true);
    }

    private void setQuietNetflix(boolean quiet) {
        prefs.edit().putBoolean(U.P_QUIET_NETFLIX, quiet).apply();
        for (Runnable r : refreshers) r.run();
    }

    private void toggleNetflixButton() {
        final int state = netflixState();
        if (netflixButtonOff()) { // give the button back to Netflix
            if (state == 0) {
                confirmRun(Tr.s(R.string.nflx_on_title),
                        Tr.s(R.string.nflx_on_text),
                        () -> "pm enable " + NETFLIX, () -> netflixState() == 1,
                        () -> { setQuietNetflix(false); done(); });
            } else {
                setQuietNetflix(false); // no Netflix: the button opens its Play Store page again
            }
        } else {
            if (state == 1) {
                confirmRun(Tr.s(R.string.nflx_off_title),
                        Tr.s(R.string.nflx_off_text),
                        () -> "pm disable-user --user 0 " + NETFLIX, () -> netflixState() == 0,
                        () -> { setQuietNetflix(true); done(); });
            } else {
                setQuietNetflix(true);
            }
        }
    }

    private int hiddenCwCount() {
        return HomeActivity.parseHiddenCw(prefs.getString(U.P_CW_HIDDEN, "")).size();
    }

    private void unhideAllContinue() {
        prefs.edit().remove(U.P_CW_HIDDEN).apply();
        say(Tr.s(R.string.unhide_cw), Toast.LENGTH_SHORT);
    }

    private void unhideAllForYou() {
        ForYou.clearHidden(this);
        say(Tr.s(R.string.unhide_fy), Toast.LENGTH_SHORT);
    }

    private int hiddenCount() {
        int n = 0;
        for (Map.Entry<String, ?> e : prefs.getAll().entrySet()) if (e.getKey().startsWith("hide_")) n++;
        return n;
    }

    private void unhideAll() {
        SharedPreferences.Editor e = prefs.edit();
        for (String k : new ArrayList<>(prefs.getAll().keySet())) if (k.startsWith("hide_")) e.remove(k);
        e.apply();
        say(Tr.s(R.string.unhide_apps), Toast.LENGTH_SHORT);
    }

    private int hiddenServicesCount() {
        int n = 0;
        for (Map.Entry<String, ?> e : prefs.getAll().entrySet()) {
            if (e.getKey().startsWith("svc_hide_") && Boolean.TRUE.equals(e.getValue())) n++;
        }
        return n;
    }

    private void unhideAllServices() {
        SharedPreferences.Editor e = prefs.edit();
        for (String k : new ArrayList<>(prefs.getAll().keySet())) if (k.startsWith("svc_hide_")) e.remove(k);
        e.apply();
        say(Tr.s(R.string.unhide_services), Toast.LENGTH_SHORT);
    }

    /** This Vesper's version for display; "?" when Android can't say (never a made-up "1.0", Codex RC5). */
    private String version() {
        String v = Updater.currentVersion(this);
        return v.isEmpty() ? "?" : v;
    }

    /** Where {@code v} is in {@code a}; for a saved value the row doesn't offer, where {@code def} is. */
    static int indexOf(int[] a, int v, int def) {
        for (int i = 0; i < a.length; i++) if (a[i] == v) return i;
        return indexOf(a, def);
    }

    private static int indexOf(int[] a, int v) {
        for (int i = 0; i < a.length; i++) if (a[i] == v) return i;
        return 0;
    }

    // ------------------------------------------------------------------ Profiles & visual Avatar Picker

    private void buildProfiles() {
        List<Profiles.Profile> all = Profiles.list(this);
        String activeId = Profiles.activeId(this);
        section(Tr.s(R.string.sec_people));
        final boolean profilesOn = Profiles.hasProfiles(this);
        if (!profilesOn) {
            // A new TV, or profiles turned off: no stand-in "Me" row, just what profiles do.
            TextView intro = V.text(this, Tr.s(R.string.prof_off_intro),
                    10f, 400, U.alpha(V.TEXT, 0.7f));
            intro.setLineSpacing(V.dpf(2f), 1f);
            list.addView(intro, U.llp(U.MATCH, U.WRAP, 10, 0, 10, 8));
        }
        for (final Profiles.Profile p : profilesOn ? all : new ArrayList<Profiles.Profile>()) {
            final boolean isActive = p.id.equals(activeId);
            String help = isActive
                    ? (all.size() == 1 ? Tr.s(R.string.prof_help_only) : Tr.s(R.string.prof_help_active))
                            : Tr.s(R.string.prof_help_other, p.name);
            final LinearLayout row = rowBase(p.name, help);
            AvatarArt.AvatarView av = new AvatarArt.AvatarView(this);
            av.bind(this, p);
            av.setRing(true);
            row.addView(av, 0, U.llp(V.dp(28), V.dp(28), 0, 0, 12, 0));
            final TextView val = settingsText(this, isActive ? Tr.s(R.string.prof_active) : "", 13, isActive ? accent : 0xB3FFFFFF, U.REG);
            val.setSingleLine(true);
            row.addView(val, U.llp(U.WRAP, U.WRAP, 12, 0, 0, 0));
            final TextView arrow = arrow();
            row.addView(arrow, U.llp(U.WRAP, U.WRAP, 6, 0, 0, 0));
            focusStyle(row, val, arrow);
            row.setOnClickListener(v -> openProfileActions(p));
        }
        if (all.size() < Profiles.MAX_PROFILES) {
            action(SettingsIndex.ADD_PROFILE.tag(), SettingsIndex.ADD_PROFILE.help(), null, this::startAddProfile);
        }
        if (all.size() > 1) {
            section(Tr.s(R.string.sec_switching));
            toggle(SettingsIndex.PROFILE_WAKE, U.P_PROFILE_WAKE, false);
        }
    }

    private void openProfileActions(final Profiles.Profile p) {
        final List<Profiles.Profile> all = Profiles.list(this);
        final boolean isActive = p.id.equals(Profiles.activeId(this));
        final List<String> opts = new ArrayList<>();
        final List<Runnable> acts = new ArrayList<>();
        if (!isActive) {
            opts.add(Tr.s(R.string.prof_switch_to, p.name));
            acts.add(() -> {
                if (Profiles.switchTo(this, p.id)) {
                    V.loadTheme(this);
                    V.artAccent = null;
                    accent = V.cinemaAccent();
                    drawerGlass.setGlassTint(glassTint(peekActive));
                    say(Tr.s(R.string.prof_switched, p.name), Toast.LENGTH_SHORT);
                    if (rebuilt()) return; // this profile has another finish
                    build(false);
                    postFocus(list, () -> focusRow(p.name));
                }
            });
        }
        opts.add(Tr.s(R.string.prof_choose_avatar));
        acts.add(() -> showAvatarPicker(p));
        opts.add(Tr.s(R.string.prof_change_colour));
        acts.add(() -> pickProfileColor(p));
        opts.add(Tr.s(R.string.prof_rename));
        acts.add(() -> promptProfileName(Tr.s(R.string.prof_rename_title), p.name, name -> {
            Profiles.update(this, p.id, name, null, null);
            build(false);
            postFocus(list, () -> focusRow(Profiles.Model.sanitizeName(name)));
        }));
        opts.add(Tr.s(R.string.prof_upload_photo));
        acts.add(this::showPhoneSetup);
        if (all.size() == 1 && Profiles.hasProfiles(this)) {
            opts.add(Tr.s(R.string.prof_turn_off));
            acts.add(() -> glassMenu.confirm(Tr.s(R.string.prof_turn_off_title),
                    Tr.s(R.string.prof_turn_off_text, p.name),
                            Tr.s(R.string.prof_turn_off_yes), () -> {
                        if (!Profiles.turnOff(this)) return;
                        say(Tr.s(R.string.prof_off), Toast.LENGTH_SHORT);
                        build(false);
                        postFocus(list, () -> focusRow(SettingsIndex.ADD_PROFILE.tag()));
                    }));
        }
        if (all.size() > 1) {
            opts.add(Tr.s(R.string.prof_delete));
            acts.add(() -> glassMenu.confirmDanger(Tr.s(R.string.prof_delete_title, p.name),
                    Tr.s(R.string.prof_delete_text, p.name),
                    Tr.s(R.string.prof_delete_yes), () -> {
                        Profiles.delete(this, p.id);
                        V.loadTheme(this);
                        V.artAccent = null;
                        accent = V.cinemaAccent();
                        drawerGlass.setGlassTint(glassTint(peekActive));
                        say(Tr.s(R.string.prof_deleted, p.name), Toast.LENGTH_SHORT);
                        if (rebuilt()) return; // the profile that's left has another finish
                        build(false);
                        postFocus(list, () -> focusRow(null));
                    }));
        }
        glassMenu.show(p.name, opts.toArray(new String[0]), which -> acts.get(which).run());
    }

    private void startAddProfile() {
        promptProfileName(Tr.s(R.string.prof_new_name), "", name -> {
            Profiles.Profile created = Profiles.add(this, name, 0, "");
            if (created == null) {
                say(Tr.s(R.string.prof_max, Profiles.MAX_PROFILES), Toast.LENGTH_SHORT);
                return;
            }
            say(Tr.s(R.string.prof_added, created.name), Toast.LENGTH_SHORT);
            build(false);
            postFocus(list, () -> {
                focusRow(created.name);
                showAvatarPicker(created);
            });
        });
    }

    private interface NameCb { void onName(String name); }

    private void promptProfileName(String title, String initial, final NameCb cb) {
        glassMenu.prompt(title, Tr.s(R.string.prof_name_hint), initial, Tr.s(R.string.save), cb::onName);
    }

    private void pickProfileColor(final Profiles.Profile p) {
        int cur = 0;
        for (int i = 0; i < Profiles.PALETTE.length; i++) if (Profiles.PALETTE[i] == p.color) { cur = i; break; }
        String[] labels = new String[Profiles.PALETTE_NAMES.length];
        int[] dots = new int[labels.length];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = Tr.t(Profiles.PALETTE_NAMES[i]) + (i == cur ? "  \u2713" : "");
            dots[i] = Profiles.PALETTE[i];
        }
        glassMenu.showSwatches(Tr.s(R.string.prof_colour_for, p.name), labels, dots, cur, which -> {
            Profiles.update(this, p.id, null, Profiles.PALETTE[which], null);
            build(false);
            postFocus(list, () -> focusRow(p.name));
        });
    }

    private void showAvatarPicker(final Profiles.Profile p) {
        closeAvatarOverlay();
        final Profiles.Profile fresh = Profiles.Model.find(Profiles.list(this), p.id);
        final Profiles.Profile prof = fresh != null ? fresh : p;

        final FrameLayout scrim = new FrameLayout(this);
        scrim.setBackgroundColor(0xD905070C);
        scrim.setClickable(true);

        LinearLayout card = U.col(this);
        card.setPadding(V.dp(26), V.dp(22), V.dp(26), V.dp(22));
        Glass.Panel cardBg = new Glass.Panel(card, 20f, 0xCC111622, 235);
        card.setBackground(Finish.panel(card, U.f(20f), cardBg));
        card.setClipChildren(false);
        card.setClipToPadding(false);

        // Header: live preview + profile name + quick actions (Initial / Colour / Photo from phone)
        LinearLayout top = U.row(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        final AvatarArt.AvatarView preview = new AvatarArt.AvatarView(this);
        preview.bind(this, prof);
        preview.setRing(true);
        top.addView(preview, U.llp(V.dp(54), V.dp(54), 0, 0, 14, 0));

        LinearLayout metaCol = U.col(this);
        TextView title = V.text(this, Tr.s(R.string.prof_avatar_for, prof.name), 16, 700, V.TEXT);
        metaCol.addView(title);
        final TextView sub = V.text(this, prof.iconKey() != null ? AvatarArt.labelFor(prof.iconKey())
                : (prof.hasPhoto() ? Tr.s(R.string.prof_custom_photo) : Tr.s(R.string.prof_initial)), 10.5f, 500, U.alpha(V.TEXT, 0.65f));
        metaCol.addView(sub, U.llp(U.WRAP, U.WRAP, 0, 2, 0, 0));
        top.addView(metaCol, new LinearLayout.LayoutParams(0, U.WRAP, 1));

        TextView initBtn = modalButton(Tr.s(R.string.prof_initial), () -> {
            Profiles.update(this, prof.id, null, null, "");
            closeAvatarOverlay();
            build(false);
            postFocus(list, () -> focusRow(prof.name));
        });
        top.addView(initBtn, U.llp(U.WRAP, U.WRAP, 8, 0, 0, 0));

        TextView colorBtn = modalButton(Tr.s(R.string.prof_colour), () -> {
            closeAvatarOverlay();
            pickProfileColor(prof);
        });
        top.addView(colorBtn, U.llp(U.WRAP, U.WRAP, 8, 0, 0, 0));

        TextView photoBtn = modalButton(Tr.s(R.string.prof_phone_photo), () -> {
            closeAvatarOverlay();
            showPhoneSetup();
        });
        top.addView(photoBtn, U.llp(U.WRAP, U.WRAP, 8, 0, 0, 0));
        card.addView(top, U.llp(U.MATCH, U.WRAP, 0, 0, 0, 16));

        // 4 rows x 6 columns of all 24 built-in Canvas avatars, in the chooser's order (a varied first row)
        View focusMe = null;
        int cols = 6;
        int cell = V.dp(56);
        int gap = V.dp(10);
        final String[] order = AvatarArt.PICKER_ORDER;
        for (int r = 0; r < order.length; r += cols) {
            LinearLayout row = U.row(this);
            row.setGravity(Gravity.CENTER_HORIZONTAL);
            row.setClipChildren(false);
            row.setClipToPadding(false);
            for (int c = 0; c < cols && r + c < order.length; c++) {
                final String key = order[r + c];
                final String lab = AvatarArt.labelFor(key);
                final boolean selected = key.equals(prof.iconKey());
                final FrameLayout tile = new FrameLayout(this);
                tile.setFocusable(true);
                tile.setFocusableInTouchMode(true);
                tile.setContentDescription(lab);
                tile.setPadding(V.dp(4), V.dp(4), V.dp(4), V.dp(4));
                final GradientDrawable idleBg = V.shape(selected ? 0x26FFFFFF : 0x00000000, 99, selected ? 0xCCFFFFFF : 0x22FFFFFF);
                final GradientDrawable focBg = V.shape(0x28FFFFFF, 99, 0xFFFFFFFF);
                focBg.setStroke(V.dp(2f), 0xFFFFFFFF);
                tile.setBackground(idleBg);

                AvatarArt.AvatarView av = new AvatarArt.AvatarView(this);
                av.bindRaw(prof.color, prof.initial(), key, null);
                tile.addView(av, new FrameLayout.LayoutParams(cell, cell));
                tile.setOnFocusChangeListener((v, has) -> {
                    tile.setBackground(has ? focBg : idleBg);
                    tile.animate().scaleX(has ? 1.12f : 1f).scaleY(has ? 1.12f : 1f).setDuration(V.FOCUS_MS).start();
                    if (has) {
                        preview.bindRaw(prof.color, prof.initial(), key, null);
                        sub.setText(lab);
                    }
                });
                tile.setOnClickListener(v -> {
                    Profiles.update(this, prof.id, null, null, "icon:" + key);
                    closeAvatarOverlay();
                    build(false);
                    postFocus(list, () -> focusRow(prof.name));
                });
                LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(cell + V.dp(8), cell + V.dp(8));
                if (c > 0) tp.leftMargin = gap;
                row.addView(tile, tp);
                if (selected || focusMe == null) focusMe = tile;
            }
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(U.WRAP, U.WRAP);
            if (r > 0) rp.topMargin = gap;
            card.addView(row, rp);
        }

        scrim.addView(card, U.flp(V.dp(500), U.WRAP, Gravity.CENTER));
        V.unclipAll(card);
        avatarOverlay = scrim;
        avatarReturnFocus = getCurrentFocus();
        for (int i = 0; i < rootView.getChildCount(); i++) {
            View ch = rootView.getChildAt(i);
            if (ch instanceof ViewGroup) {
                ViewGroup vg = (ViewGroup) ch;
                avatarBlocked.add(vg);
                avatarSavedFocus.add(vg.getDescendantFocusability());
                vg.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            }
        }
        // The Settings panel is raised (elevation), so a plain child added after it still draws under it:
        // lift the picker above everything, as the phone-setup overlay does.
        float topZ = 0f;
        for (int i = 0; i < rootView.getChildCount(); i++) topZ = Math.max(topZ, rootView.getChildAt(i).getZ());
        scrim.setOutlineProvider(null);
        scrim.setTranslationZ(topZ + 2f);
        rootView.addView(scrim, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        scrim.bringToFront();
        final View target = focusMe != null ? focusMe : initBtn;
        target.post(target::requestFocus);
    }

    private void closeAvatarOverlay() {
        if (avatarOverlay != null) {
            for (int i = 0; i < avatarBlocked.size(); i++) {
                avatarBlocked.get(i).setDescendantFocusability(avatarSavedFocus.get(i));
            }
            avatarBlocked.clear();
            avatarSavedFocus.clear();
            rootView.removeView(avatarOverlay);
            avatarOverlay = null;
            // Back on the row the picker was opened from (callers that rebuild the list move focus after this).
            View rf = avatarReturnFocus;
            avatarReturnFocus = null;
            if (rf != null && rf.isAttachedToWindow()) rf.requestFocus();
        }
    }
}
