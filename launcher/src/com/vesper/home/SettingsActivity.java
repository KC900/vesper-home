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
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Home settings: artwork, layout, Live TV, and device tweaks. */
public class SettingsActivity extends Activity {
    static final String EXTRA_PHONE_SETUP = "open_phone_setup";
    static final String EXTRA_SETUP_CHECKLIST = "open_setup_checklist";
    private SharedPreferences prefs;

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (U.isNetflixButton(e)) return true;
        return super.dispatchKeyEvent(e);
    }
    private FrameLayout rootView, phoneOverlay;
    private View phoneReturnFocus;
    private PhoneSetup phoneSetup;
    private LinearLayout list;
    private GlassMenu glassMenu;
    private final List<Runnable> refreshers = new ArrayList<>();
    private final List<TextView> sectionHeaders = new ArrayList<>();
    private int accent = 0xFFFFB36B;
    private String page = "main", returnTitle;
    private ScrollView scroll;
    private TextView drawerTitle, helpText, connectionLabel, statusValue;
    private View backButton, closeButton, statusRow;
    private Glass.Panel drawerGlass;
    private final Map<View, String> rowHelp = new HashMap<>();
    private boolean connectionReady, connectionLoading;
    private int connectionTotalCount, connectionNuvioCount;
    private String connectionDetail = "Checking Continue watching access\u2026";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        U.init(this);
        V.init(this);
        prefs = U.prefs(this);
        accent = V.cinemaAccent();
        registerValueGlyphs();

        FrameLayout root = new FrameLayout(this);
        rootView = root;
        View dim = Ui.gradient(this, GradientDrawable.Orientation.RIGHT_LEFT, 0x3304060B, 0x1604060B, 0x0004060B);
        root.addView(dim, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        FrameLayout panel = new FrameLayout(this);
        // More opaque without getting darker: the blurred artwork layer covers the Home text and dock behind
        // the drawer (235 instead of 175), while the dark tint stays at the original 66%.
        drawerGlass = new Glass.Panel(panel, 22f, U.alpha(U.mix(0xFF0B0F18, accent, 0.08f), 0.66f), 235);
        panel.setBackground(drawerGlass);
        panel.setElevation(U.f(16));
        root.addView(panel, U.flp(V.dp(442), U.MATCH, Gravity.END, 0, 24, 24, 24));

        LinearLayout heading = U.row(this);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        backButton = drawerButton(Icon.PREV, "Back", this::onBackPressed);
        heading.addView(backButton, new LinearLayout.LayoutParams(V.dp(24), V.dp(24)));
        drawerTitle = V.caps(this, "SETTINGS", 10, 0xB8F4F5F7);
        heading.addView(drawerTitle, new LinearLayout.LayoutParams(0, U.WRAP, 1));
        closeButton = drawerButton(Icon.CLOSE, "Close settings", this::finish);
        heading.addView(closeButton, new LinearLayout.LayoutParams(V.dp(24), V.dp(24)));
        panel.addView(heading, U.flp(U.MATCH, V.dp(28), Gravity.TOP, 32, 24, 26, 0));

        ScrollView sv = new ScrollView(this);
        sv.setFocusable(false);
        sv.setVerticalScrollBarEnabled(false);
        sv.setVerticalFadingEdgeEnabled(true);
        sv.setFadingEdgeLength(U.s(40));
        sv.setClipToPadding(false);
        list = U.col(this);
        list.setPadding(V.dp(4), 0, V.dp(4), V.dp(8));
        list.setClipChildren(false);
        list.setClipToPadding(false);
        sv.addView(list, new FrameLayout.LayoutParams(U.MATCH, U.WRAP));
        scroll = sv;
        // The panel lets children draw past their edges so focus rings are never cut; for the list that
        // would let scrolled rows slide up over the title, so it is clipped top and bottom (not sideways).
        sv.addOnLayoutChangeListener((v, left, top, right, bottom, ol, ot, or, ob) ->
                v.setClipBounds(new Rect(-V.dp(24), 0, (right - left) + V.dp(24), bottom - top)));
        panel.addView(sv, U.flp(U.MATCH, U.MATCH, Gravity.TOP, 24, 76, 24, 130));
        helpText = V.text(this, "", 9, 400, U.alpha(V.TEXT, .70f));
        helpText.setMaxLines(4);
        helpText.setEllipsize(TextUtils.TruncateAt.END);
        panel.addView(helpText, U.flp(U.MATCH, V.dp(54), Gravity.BOTTOM, 34, 0, 34, 46));
        connectionLabel = V.text(this, "Checking Nuvio…", 8, 400, U.alpha(V.TEXT, .56f));
        connectionLabel.setSingleLine(true);
        connectionLabel.setEllipsize(TextUtils.TruncateAt.END);
        panel.addView(connectionLabel, U.flp(U.MATCH, V.dp(14), Gravity.BOTTOM, 34, 0, 34, 24));
        glassMenu = new GlassMenu(this, root);
        setContentView(root);
        if (getIntent() != null && getIntent().getBooleanExtra(EXTRA_SETUP_CHECKLIST, false)) {
            page = "setup";
            returnTitle = "Setup checklist";
        }
        build();
        V.unclip(panel);
        if (getIntent() != null && getIntent().getBooleanExtra(EXTRA_PHONE_SETUP, false)) {
            root.post(this::showPhoneSetup);
        }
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

    @Override public void onBackPressed() {
        if (phoneOverlay != null) { closePhoneSetup(); return; }
        if (glassMenu != null && glassMenu.handleBack()) return;
        if (!"main".equals(page)) {
            page = "main";
            build();
            list.post(() -> focusRow(returnTitle));
            return;
        }
        super.onBackPressed();
    }

    @Override protected void onDestroy() {
        closePhoneSetup();
        super.onDestroy();
    }

    @Override protected void onResume() {
        super.onResume();
        if (remeasureOnResume) {
            remeasureOnResume = false;
            if ("storage".equals(page)) remeasure();
        }
        if (pendingInstallAfterPerm) {
            pendingInstallAfterPerm = false;
            if (android.os.Build.VERSION.SDK_INT < 26 || getPackageManager().canRequestPackageInstalls()) {
                if (!Updater.launchInstaller(this)) {
                    Toast.makeText(this, "Couldn't open Android's installer — use Downloader code 4975548", Toast.LENGTH_LONG).show();
                }
            }
        }
        for (Runnable r : refreshers) r.run();
        updateConnectionStatus();
        checkForUpdates(false);
    }

    private void build() { build(true); }

    private void build(boolean resetFocus) {
        list.removeAllViews();
        refreshers.clear();
        sectionHeaders.clear();
        rowHelp.clear();
        helpText.setText("");
        statusValue = null;
        statusRow = null;
        drawerTitle.setText("main".equals(page) ? "SETTINGS" : "appearance".equals(page) ? "APPEARANCE"
                : "sources".equals(page) ? "APPS & SOURCES" : "setup".equals(page) ? "SETUP CHECKLIST"
                : "storage".equals(page) ? "STORAGE" : "DEVICE & LIVE TV");
        backButton.setVisibility("main".equals(page) ? View.GONE : View.VISIBLE);
        if ("main".equals(page)) {
            if (setupDoneCount() < 4) {
                section("GET STARTED");
                action("Setup checklist", "Finish TMDB key, default home, Home button and Nuvio setup in one place",
                        () -> setupDoneCount() + " / 4 done", () -> openPage("setup", "Setup checklist"));
            }
            section("LOOK");
            action("Theme", () -> Glyphs.with(Glyphs.swatch(accent, U.mix(accent, 0xFF6A3CDC, 0.55f), U.s(12)), themeName()), this::nextTheme);
            atmosphereChoice();
            choice("Poster labels", "Show title and year when a poster has focus", U.P_POSTER_LABELS, 1,
                    new int[] {0, 1, 2}, new String[] {"Off", "Focused", "Always"});
            action("More appearance options", () -> "\u203a", () -> openPage("appearance", "More appearance options"));
            section("HOME & DISCOVERY");
            choice("Spotlight shows", "Choose films, series or both for Home", U.P_SPOT_TYPE, 0,
                    new int[] {0, 1, 2}, new String[] {"Films & series", "Films", "Series"});
            choice("Minimum rating", "Keep lower-rated titles out of the spotlight", U.P_SPOT_MIN_RATING, 65,
                    new int[] {0, 60, 65, 70, 75}, new String[] {"Any", "6.0+ \u2605", "6.5+ \u2605", "7.0+ \u2605", "7.5+ \u2605"});
            choice("Change title every", U.P_HERO_SECS, 12,
                    new int[] {8, 12, 20, 30, 60}, new String[] {"8 s", "12 s", "20 s", "30 s", "1 min"});
            choice("New titles every", "How often the spotlight picks a fresh batch of titles", U.P_SPOT_REFRESH, 360,
                    new int[] {60, 180, 360, 720, 1440}, new String[] {"1 hour", "3 hours", "6 hours", "12 hours", "Daily"});
            action("Content language", "Language for TMDB titles, descriptions, logos and search (falls back to English if unavailable)",
                    this::contentLangLabel, this::pickContentLang);
            action("Content region", "Local releases, titles made there and what streams there, in the spotlight and service pages (needs a TMDB key)",
                    this::contentRegionLabel, this::pickContentRegion);
            toggle("For you picks", "Show personalized TMDB recommendations alongside your Watchlist (built on your TV)", U.P_FY_ON, true);
            action("Apps & sources", () -> Glyphs.with(Glyphs.appIcon(this, U.playerPkg(this), U.s(15)),
                    U.playerLabel(this, U.playerPkg(this))), () -> openPage("sources", "Apps & sources"));
            action("Phone setup (QR)", "Scan a QR code on your phone to set up TMDB, weather city, or custom app icons",
                    () -> TextUtils.isEmpty(prefs.getString("tmdb_key", "")) ? "Set up TMDB" : "QR \u203a", this::showPhoneSetup);
            action("Device & Live TV", () -> hasUpdate() ? "Update v" + latestRelease() + " \u203a" : "\u203a", () -> openPage("device", "Device & Live TV"));
            action("Storage", "Free up space: clear app caches and see which apps take the most room",
                    () -> Formatter.formatShortFileSize(this, freeBytes()) + " free", () -> {
                        bigApps = null; // measure afresh each time the page opens
                        cacheBytes = -1;
                        openPage("storage", "Storage");
                    });
            action("Sleep timer", this::sleepValue, this::nextSleep);
        } else if ("setup".equals(page)) {
            buildSetupChecklist();
        } else if ("appearance".equals(page)) {
            buildAppearance();
        } else if ("sources".equals(page)) {
            section("SETUP & ICONS");
            action("Setup checklist", "Check TMDB key, default home, Home button and Nuvio in one place",
                    () -> setupDoneCount() + " / 4 done", () -> openPage("setup", "Setup checklist"));
            action("Phone setup (QR)", "Set up TMDB, weather city, custom app icons, your Live TV playlist or add-on, or NextDNS over Wi-Fi",
                    () -> "QR \u203a", this::showPhoneSetup);
            action("TMDB API key", "Paste either TMDB's short 32-char API Key or long Read Access Token",
                    () -> {
                        String m = PhoneSetup.maskSecret(prefs.getString("tmdb_key", ""));
                        return m.isEmpty() ? "Not set" : m;
                    }, this::editTmdbOnTv);
            section("PLAYERS & WATCH NEXT");
            action("Player app", "Default app for opening titles (Auto, any installed Nuvio fork, or Stremio)",
                    this::playerChoiceLabel, this::pickPlayerChoice);
            toggle("Fill in from other apps", "Add available titles from YouTube, Prime Video and other apps", U.P_HERO_FILL, true);
            action("Show hidden Continue watching", "Restore titles you hid from Continue watching",
                    () -> hiddenCwCount() + " hidden", this::unhideAllContinue);
            action("Show hidden For you titles", "Restore titles you marked Not interested",
                    () -> ForYou.hiddenCount(this) + " hidden", this::unhideAllForYou);
            buildNuvioStatus();
            section("APPS & SERVICES");
            action("Show hidden apps again", () -> hiddenCount() + " hidden", this::unhideAll);
            action("Show hidden services again", () -> hiddenServicesCount() + " hidden", this::unhideAllServices);
        } else if ("storage".equals(page)) {
            buildStorage();
        } else {
            buildDevice();
        }
        for (Runnable r : refreshers) r.run();
        V.unclip(list);
        if (resetFocus) {
            scroll.scrollTo(0, 0);
            list.post(() -> focusRow(null));
        }
    }

    private void atmosphereChoice() {
        final LinearLayout row = choice("Atmosphere", "Optional weather and seasonal effects behind your artwork",
                U.P_ATMOSPHERE, AtmosphereView.MODE_OFF,
                new int[] {AtmosphereView.MODE_OFF, AtmosphereView.MODE_LIVE_WEATHER, AtmosphereView.MODE_SPECIAL_DAYS,
                        AtmosphereView.MODE_CHRISTMAS, AtmosphereView.MODE_STORM, AtmosphereView.MODE_COSY,
                        AtmosphereView.MODE_CINEMA, AtmosphereView.MODE_AUTUMN},
                new String[] {"Off", "Live Weather", "Special Days", "Christmas", "Storm", "Cosy", "Cinema Night", "Autumn"});
        refreshers.add(() -> {
            String text = prefs.getInt(U.P_ATMOSPHERE, AtmosphereView.MODE_OFF) == AtmosphereView.MODE_LIVE_WEATHER
                    && !prefs.getBoolean("weather", true) ? "Turn on Weather in appearance options to follow your local forecast"
                    : "Optional weather and seasonal effects behind your artwork";
            rowHelp.put(row, text);
            if (row.hasFocus()) helpText.setText(text);
        });
    }

    private void buildAppearance() {
        section("LAYOUT");
        choice("Screen edge margin", "edge", 64, new int[] {48, 64, 80, 96},
                new String[] {"Small", "Medium", "Large", "Extra large"});
        toggle("Cinema Dock layout", "Floating glass dock; press Down for Continue watching and services", U.P_CINEMA_DOCK, true);
        final View appsFirst = toggle("Apps row first", "In Classic layout, put apps above streaming services", U.P_APPS_FIRST, true);
        toggle("24-hour clock", "Show 13:00 instead of 1:00 PM", U.P_CLOCK_24H, true);
        section("ARTWORK");
        toggle("Colours from artwork", "Subtle artwork colour across the glass and section labels", "art_colours", true);
        toggle("Brighter service backdrops", "Show service poster walls with a lighter shade", U.P_BRIGHT_SVC, false);
        toggle("Weather", "Temperature next to the clock", "weather", true);
        final View tempUnit = boolChoice("Temperature", "Choose Celsius (\u00b0C) or Fahrenheit (\u00b0F) for weather", U.P_TEMP_F, false, "\u00b0C", "\u00b0F");
        final View weatherLoc = action("Weather location", "Set your city manually if automatic IP location isn't working, or use Automatic",
                () -> Weather.locationValue(prefs), this::chooseWeatherLocation);
        toggle("Evening mode", "After sunset the artwork dims and warms and the spotlight slows down", "evening", true);
        final View ambientArt = toggle("Art-Frame backdrop rotation", "In Ambient mode, crossfade cinema stills every 60 seconds", U.P_AMBIENT_ART, true);
        final View ambientClock = toggle("Clock in ambient mode", "A dimmed, gently shifting clock and weather while idle", U.P_AMBIENT_CLOCK, true);
        refreshers.add(() -> {
            appsFirst.setVisibility(prefs.getBoolean(U.P_CINEMA_DOCK, true) ? View.GONE : View.VISIBLE);
            boolean wxOn = prefs.getBoolean("weather", true);
            tempUnit.setVisibility(wxOn ? View.VISIBLE : View.GONE);
            weatherLoc.setVisibility(wxOn ? View.VISIBLE : View.GONE);
            boolean ambient = prefs.getInt(U.P_AMBIENT_MIN, 0) > 0;
            ambientArt.setVisibility(ambient ? View.VISIBLE : View.GONE);
            ambientClock.setVisibility(ambient ? View.VISIBLE : View.GONE);
        });
    }

    private void buildDevice() {
        section(U.isXgimi() ? "PROJECTOR CHANGES" : "DEVICE CHANGES");
        action("Ad & tracker blocking", () -> dnsOn() ? "On \u00b7 NextDNS" : "Off", () -> {
            final boolean on = dnsOn();
            final String prof = NextDnsStats.profile(this);
            if (!on && !U.isValidNextDnsId(prof)) {
                Toast.makeText(this, "Set a valid NextDNS profile ID first", Toast.LENGTH_LONG).show();
                return;
            }
            final String host = prof + ".dns.nextdns.io";
            confirmRun(on ? "Turn off ad & tracker blocking?" : "Turn ad & tracker blocking back on?",
                    on ? "This device goes back to its normal DNS. Ads and trackers will load again."
                       : "Lookups are encrypted and filtered by your NextDNS profile again.",
                    () -> on ? "settings delete global private_dns_mode; settings delete global private_dns_specifier"
                             : "settings put global private_dns_specifier " + host + "; settings put global private_dns_mode hostname",
                    () -> on ? !dnsOn() : (dnsOn() && host.equals(Settings.Global.getString(getContentResolver(), "private_dns_specifier"))),
                    null);
        });
        if (U.isXgimi()) {
            action("Power button", () -> fullOff() ? "Full shutdown \u00b7 logo on every start" : "Quick standby", () -> {
                final boolean full = fullOff();
                confirmRun(full ? "Switch Power Off to quick standby?" : "Make Power Off a full shutdown?",
                        full ? "Turning on takes about 2 seconds. The XGIMI logo only plays after a full start (XGIMI does one on every 15th power-off)."
                             : "Every Power Off uses XGIMI's own shutdown (cover closes). The XGIMI logo plays each time, but starting takes about 30\u201340 seconds.",
                        () -> full ? "settings delete system power_key_definition" : "settings put system power_key_definition 1",
                        () -> full ? !fullOff() : fullOff(),
                        null);
            });
        }
        if (U.isShield()) {
            switchRow("Disable Netflix button", "The remote's Netflix button keeps you where you are instead of opening Netflix",
                    this::netflixButtonOff, this::toggleNetflixButton);
        }
        action("Animation speed", () -> fastAnim() ? "Fast (0.5\u00d7)" : "Normal", () -> {
            final boolean fast = fastAnim();
            confirmRun(fast ? "Back to normal animation speed?" : "Use fast animations?",
                    "Changes how quickly menus and screens animate in every app.",
                    () -> fast ? "settings put global window_animation_scale 1.0; settings put global transition_animation_scale 1.0; settings delete global animator_duration_scale"
                               : "settings put global window_animation_scale 0.5; settings put global transition_animation_scale 0.5; settings put global animator_duration_scale 0.5",
                    () -> fast ? !fastAnim() : fastAnim(),
                    null);
        });
        action("Google TV recommendations", () -> enabled(TVREC) ? "On" : "Off", () -> {
            final boolean on = enabled(TVREC);
            confirmRun(on ? "Turn off Google TV recommendations?" : "Turn Google TV recommendations back on?",
                    "A background service only Google's home screen uses. Off saves memory.",
                    () -> (on ? "pm disable-user --user 0 " : "pm enable ") + TVREC,
                    () -> on ? !enabled(TVREC) : enabled(TVREC),
                    null);
        });
        action("Home screen", () -> {
            if (vesperIsHome()) return "Vesper";
            String pkg = getPackageName();
            return hasAccessibilityService(currentA11y(), pkg, pkg + ".HomeButtonService") && a11yEnabled()
                    ? "Vesper (Home button)" : "Google TV";
        }, () -> {
            final String pkg = getPackageName();
            final String cls = pkg + ".HomeButtonService";
            if (vesperIsHome()) {
                confirmRun("Go back to the Google TV home screen?",
                        "Turns Google's home and its recommendations back on and makes it the home screen. "
                                + "Vesper stays installed: open it from your apps any time to switch back.",
                        () -> {
                            String remaining = removeAccessibilityService(currentA11y(), pkg, cls);
                            String a11yCmd = remaining.isEmpty()
                                    ? "settings delete secure enabled_accessibility_services; settings put secure accessibility_enabled 0"
                                    : "settings put secure enabled_accessibility_services " + shellQuote(remaining);
                            return "pm enable " + TVLAUNCHER + "; pm enable " + TVREC
                                    + "; cmd package set-home-activity " + TVLAUNCHER + "/.MainActivity; " + a11yCmd
                                    + "; am start -a android.intent.action.MAIN -c android.intent.category.HOME";
                        },
                        () -> !vesperIsHome() && !hasAccessibilityService(currentA11y(), pkg, cls),
                        null);
            } else {
                confirmRun("Make Vesper your home screen?",
                        "Sets Vesper as your default home and enables the Home-button service. "
                                + "Google's launcher stays enabled in the background so uninstalling Vesper is always safe.",
                        () -> {
                            String updated = addAccessibilityService(currentA11y(), pkg, cls);
                            return "pm enable " + TVLAUNCHER
                                    + "; cmd package set-home-activity " + pkg + "/.HomeActivity"
                                    + "; settings put secure enabled_accessibility_services " + shellQuote(updated)
                                    + "; settings put secure accessibility_enabled 1"
                                    + "; am start -a android.intent.action.MAIN -c android.intent.category.HOME -p " + pkg;
                        },
                        () -> vesperIsHome() && hasAccessibilityService(currentA11y(), pkg, cls) && a11yEnabled(),
                        null);
            }
        });
        action("Uninstall Vesper", "Safely restores Google's home screen and accessibility first, then opens Android's uninstall screen",
                () -> "\u203a", this::uninstallVesperSafely);

        section("LIVE TV");
        action("Open TV guide", "Channels and listings from your playlist or Live TV addon", () -> "\u203a", () -> startActivity(new Intent(this, GuideActivity.class)));
        // never shows the link itself: playlist links usually contain a login
        final LinearLayout plRow = action("My playlist", playlistHelp(), this::playlistValue, this::playlistMenu);
        refreshers.add(() -> {
            String h = playlistHelp();
            rowHelp.put(plRow, h);
            if (plRow.hasFocus()) helpText.setText(h);
        });
        action("Install Live TV in Nuvio", "Adds the addon with the TV GUIDE link to the Nuvio profile in use", () -> "\u203a", this::installLiveTv);

        section("GENERAL");
        action("Default home app (no PC)", "Use Android's built-in chooser so your TV boots into Vesper without Network debugging",
                () -> vesperIsHome() ? "Vesper" : "Set \u203a", this::requestDefaultHomeRole);
        action("Home button (Accessibility)", "Turn on Vesper Home button under Accessibility so the remote Home button opens Vesper (no PC needed)",
                () -> vesperA11yOn() ? "On" : "Open \u203a", this::openGuidedAccessibility);
        choice("Ambient mode after", "Set to Never to let your Shield launch Aerial Views directly", U.P_AMBIENT_MIN, 0,
                new int[] {0, 5, 10, 20, 30}, new String[] {"Never", "5 min", "10 min", "20 min", "30 min"});
        action("Network", "Wi-Fi and Ethernet settings", () -> "\u203a", () -> {
            if (!Apps.start(this, new Intent(Settings.ACTION_WIFI_SETTINGS))) Apps.start(this, new Intent(Settings.ACTION_SETTINGS));
        });
        action(U.isXgimi() ? "Projector settings" : U.isShield() ? "Shield settings" : "System settings",
                U.isXgimi() ? "Picture, keystone, 3D, sound" : "Display, sound, network and apps",
                () -> "\u203a",
                () -> Apps.start(this, new Intent(Settings.ACTION_SETTINGS)));
        toggle("Check for updates", "Quietly check GitHub once a day for new Vesper versions", U.P_AUTO_UPD_CHECK, true);
        // TMDB's API terms ask every app that uses it to show this notice.
        final LinearLayout aboutRow = action("About", aboutSubtitle(), this::aboutValue, this::onAboutClick);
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
        if (vesperIsHome()) n++;
        if (vesperA11yOn()) n++;
        if (connectionReady) n++;
        return n;
    }

    private void buildSetupChecklist() {
        section("FOUR QUICK STEPS");
        action("1. TMDB API key", "Scan a QR code on your phone to paste either your TMDB API Key or Read Access Token",
                () -> !TextUtils.isEmpty(prefs.getString("tmdb_key", "")) ? "\u2713 Saved" : "Scan QR \u203a", this::showPhoneSetup);
        action("2. Default home app", "Let Android boot straight into Vesper (no computer or debugging needed)",
                () -> vesperIsHome() ? "\u2713 Vesper" : "Set default \u203a", this::requestDefaultHomeRole);
        action("3. Home button (Accessibility)", "Makes the remote's Home button always open Vesper while keeping double-press and hold",
                () -> vesperA11yOn() ? "\u2713 On" : "Turn on \u203a", this::openGuidedAccessibility);
        action("4. Continue watching access", "Lets Vesper show what you're watching in Nuvio, Stremio, Jellyfin apps and other TV apps",
                this::watchNextChecklistLabel, this::requestWatchNextAccess);
        section("CUSTOMIZE");
        action("Phone setup (QR)", "Upload custom icons for apps, Live TV, All apps & Settings or set your weather city",
                () -> "QR \u203a", this::showPhoneSetup);
    }

    private void openGuidedAccessibility() {
        glassMenu.confirm("Enable the Home button",
                "In the next screen, find \"Vesper Home button\" and switch it on. Android shows a standard warning about full control \u2014 Vesper only watches for the Home key and never reads your screen.",
                "Open Accessibility", () -> {
                    if (!Apps.start(this, new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))) {
                        Apps.start(this, new Intent(Settings.ACTION_SETTINGS));
                    }
                });
    }

    private void requestDefaultHomeRole() {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                RoleManager rm = (RoleManager) getSystemService(ROLE_SERVICE);
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
                    if (rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                        Toast.makeText(this, "Vesper is already the default home app", Toast.LENGTH_SHORT).show();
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
        glassMenu.confirm("Uninstall Vesper safely?",
                "Re-enables Google's home screen and removes Vesper's Home-button service first (so your TV always keeps a working launcher), then opens Android's uninstall dialog.",
                "Restore & uninstall", () -> {
                    Toast.makeText(this, "Restoring Google TV home\u2026", Toast.LENGTH_SHORT).show();
                    U.ADB.execute(() -> {
                        String remaining = removeAccessibilityService(currentA11y(), pkg, cls);
                        String a11yCmd = remaining.isEmpty()
                                ? "settings delete secure enabled_accessibility_services; settings put secure accessibility_enabled 0"
                                : "settings put secure enabled_accessibility_services " + shellQuote(remaining);
                        String cmd = "pm enable " + TVLAUNCHER + "; pm enable " + TVREC
                                + "; cmd package set-home-activity " + TVLAUNCHER + "/.MainActivity; " + a11yCmd;
                        AdbLocal.exec(getApplicationContext(), cmd);
                        U.MAIN.post(() -> {
                            if (!enabled(TVLAUNCHER)) {
                                Toast.makeText(getApplicationContext(),
                                        "Turn on Network debugging (or run uninstall-vesper script) first so Google's launcher can be re-enabled before uninstalling.",
                                        Toast.LENGTH_LONG).show();
                                return;
                            }
                            Intent del = new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + pkg));
                            if (!Apps.start(SettingsActivity.this, del)) {
                                Apps.start(SettingsActivity.this, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg)));
                            }
                        });
                    });
                });
    }

    private boolean hasTvListingsPerm() {
        return checkSelfPermission("com.android.providers.tv.permission.READ_EPG_DATA") == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission("android.permission.READ_TV_LISTINGS") == PackageManager.PERMISSION_GRANTED;
    }

    private String watchNextChecklistLabel() {
        if (!hasTvListingsPerm()) return "Allow \u203a";
        return connectionTotalCount > 0 ? "\u2713 Allowed \u00b7 " + connectionTotalCount + " titles" : "\u2713 Allowed";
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
            Toast.makeText(this, "Continue watching access is on", Toast.LENGTH_SHORT).show();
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
        return hasUpdate() ? "Update v" + latestRelease() : "v" + version();
    }

    private String aboutSubtitle() {
        if (updateDownloadStatus != null) return updateDownloadStatus + " (your settings stay intact)";
        if (hasUpdate()) {
            return "Update v" + latestRelease() + " is ready! Press OK to download and install it here. Android asks you to confirm the install; your settings stay (or enter 4975548 in Downloader).";
        }
        return "Ad-free home for " + U.deviceLabel() + ". Open source (MIT). Click to check for updates. "
                + "Film and series data and images come from TMDB: this product uses the TMDB API but is not endorsed or certified by TMDB.";
    }

    private void onAboutClick() {
        if (Updater.isDownloading()) {
            Toast.makeText(this, "Update is already downloading\u2026", Toast.LENGTH_SHORT).show();
            return;
        }
        if (hasUpdate()) {
            final String ver = latestRelease();
            glassMenu.show("Vesper Home v" + ver, "Download and install v" + ver + " on this TV? Android will ask you to confirm the install. Your settings stay intact.",
                    new String[] {"Install v" + ver + " now", "Check again"}, -1, which -> {
                        if (which == 0) startInAppUpdate();
                        else checkForUpdates(true);
                    });
        } else {
            checkForUpdates(true);
        }
    }

    private void startInAppUpdate() {
        updateDownloadStatus = "Downloading\u2026";
        for (Runnable r : refreshers) r.run();
        Updater.downloadAndInstall(this, new Updater.DownloadCb() {
            @Override public void onProgress(int pct) {
                if (isFinishing() || isDestroyed()) return;
                updateDownloadStatus = "Downloading\u2026 " + pct + "%";
                for (Runnable r : refreshers) r.run();
            }

            @Override public void onReady() {
                updateDownloadStatus = null;
                if (!isFinishing() && !isDestroyed()) for (Runnable r : refreshers) r.run();
            }

            @Override public void onNeedPermission() {
                updateDownloadStatus = null;
                if (isFinishing() || isDestroyed()) return;
                for (Runnable r : refreshers) r.run();
                glassMenu.confirm("Allow installing updates",
                        "Android needs permission for Vesper Home to install updates. Allow \"Install unknown apps\" for Vesper Home, then press Back to install.",
                        "Open permission", () -> {
                            pendingInstallAfterPerm = true;
                            Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()));
                            if (!Apps.start(SettingsActivity.this, i)) {
                                pendingInstallAfterPerm = false;
                                Toast.makeText(SettingsActivity.this, "Couldn't open that setting — use Downloader code 4975548", Toast.LENGTH_LONG).show();
                            }
                        });
            }

            @Override public void onError(String message) {
                updateDownloadStatus = null;
                Toast.makeText(getApplicationContext(), message, Toast.LENGTH_LONG).show();
                if (!isFinishing() && !isDestroyed()) for (Runnable r : refreshers) r.run();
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
                for (Runnable r : refreshers) r.run();
            }
            if (manual) {
                if (!ok) {
                    Toast.makeText(getApplicationContext(), "Couldn't check GitHub right now", Toast.LENGTH_SHORT).show();
                } else if (hasNew) {
                    if (!isFinishing() && !isDestroyed()) {
                        glassMenu.confirm("Update v" + ver + " available",
                                "Download and install Vesper Home v" + ver + " right here? Android will ask you to confirm the install. Your settings stay intact.",
                                "Install now", this::startInAppUpdate);
                    } else {
                        Toast.makeText(getApplicationContext(), "Update v" + ver + " available", Toast.LENGTH_LONG).show();
                    }
                } else {
                    Toast.makeText(getApplicationContext(), "You're on the latest version (v" + version() + ")", Toast.LENGTH_SHORT).show();
                }
            }
        });
        if (!started) {
            updateChecking = false;
            if (manual && Updater.isChecking()) {
                Toast.makeText(this, "Already checking for updates\u2026", Toast.LENGTH_SHORT).show();
            }
        } else if (manual) {
            Toast.makeText(this, "Checking for updates\u2026", Toast.LENGTH_SHORT).show();
        }
    }

    /** Extracts a dotted version like "1.1.1" from GitHub's release JSON ("name" or "tag_name"). */
    static String parseReleaseVersion(String json) { return Updater.Meta.parseVersion(json); }

    /** True when {@code latest} is strictly higher than {@code current} (major.minor.patch). */
    static boolean isNewerVersion(String current, String latest) { return Updater.Meta.isNewerVersion(current, latest); }

    private void openPage(String next, String fromTitle) {
        page = next;
        returnTitle = fromTitle;
        build();
    }

    private void focusRow(String title) {
        View first = null;
        for (int i = 0; i < list.getChildCount(); i++) {
            View row = list.getChildAt(i);
            if (!row.isFocusable() || !row.isShown()) continue;
            if (first == null) first = row;
            if (title != null && title.equals(row.getTag())) { row.requestFocus(); return; }
        }
        if (first != null) first.requestFocus();
    }

    /** "Reload now" is running on the playlist thread. */
    private boolean plReloading;
    /** What the last "Reload now" on this screen came to, shown under the row until you leave Settings. */
    private String plNote;

    /** The playlist row's value: its size, "Reloading…", or a reload that failed (never any part of the link). */
    private CharSequence playlistValue() {
        if (!Playlist.configured(this)) return "Add \u203a";
        if (plReloading) return "Reloading\u2026";
        if (!Playlist.lastError(this).isEmpty()) {
            android.text.SpannableString sp = new android.text.SpannableString("Couldn't reload  \u203a");
            sp.setSpan(new android.text.style.ForegroundColorSpan(0xFFFFB25C), 0, sp.length(), 0);
            return sp;
        }
        String sum = Playlist.summary(this);
        return (sum.isEmpty() ? "Not loaded yet" : sum) + "  \u203a";
    }

    /** The help line under the playlist row: when it was updated, or why the last reload didn't work. */
    private String playlistHelp() {
        if (!Playlist.configured(this)) return "Your own M3U list as a source in the TV guide. Add it with Phone setup (QR)";
        if (plReloading) return "Reloading your playlist and its guide\u2026";
        String err = Playlist.lastError(this), gErr = Playlist.lastGuideError(this);
        StringBuilder sb = new StringBuilder();
        if (plNote != null) sb.append(plNote).append(". ");
        if (!err.isEmpty()) sb.append("Couldn't reload: ").append(err).append(". The saved channels keep working. ");
        else if (plNote == null) {
            long at = Playlist.updatedAt(this);
            sb.append(at > 0 ? "Updated " + when(at) + ". " : "Loads when you open Live TV. ");
        }
        if (!gErr.isEmpty() && plNote == null) sb.append("Guide: ").append(gErr).append(". ");
        sb.append("Change the link with Phone setup (QR).");
        return sb.toString();
    }

    /** "today 14:02" or "6 Dec 14:02", in the clock style you picked. */
    private String when(long ms) {
        boolean h24 = prefs.getBoolean(U.P_CLOCK_24H, true);
        java.text.SimpleDateFormat t = new java.text.SimpleDateFormat(h24 ? "HH:mm" : "h:mm a", java.util.Locale.getDefault());
        java.util.Calendar a = java.util.Calendar.getInstance(), b = java.util.Calendar.getInstance();
        a.setTimeInMillis(ms);
        boolean today = a.get(java.util.Calendar.YEAR) == b.get(java.util.Calendar.YEAR) && a.get(java.util.Calendar.DAY_OF_YEAR) == b.get(java.util.Calendar.DAY_OF_YEAR);
        return (today ? "today " : new java.text.SimpleDateFormat("d MMM ", java.util.Locale.getDefault()).format(ms)) + t.format(ms);
    }

    private void playlistMenu() {
        if (!Playlist.configured(this)) { showPhoneSetup(); return; }
        final boolean ownGuide = !Playlist.guideUrl(this).isEmpty();
        final List<String> opts = new ArrayList<>();
        opts.add("Reload now");
        opts.add("Change link on your phone");
        if (ownGuide) opts.add("Use the playlist's own guide");
        opts.add("Remove from this TV");
        String sum = Playlist.summary(this);
        long at = Playlist.updatedAt(this);
        String sub = Playlist.lastError(this).isEmpty()
                ? (sum.isEmpty() ? "Not loaded yet" : sum) + (at > 0 ? "  \u00b7  updated " + when(at) : "")
                : "Couldn't reload: " + Playlist.lastError(this);
        glassMenu.show(Playlist.NAME, sub, opts.toArray(new String[0]), opts.size() - 1, which -> {
            String o = opts.get(which);
            final android.content.Context app = getApplicationContext();
            if (o.equals("Reload now")) reloadPlaylist();
            else if (o.equals("Change link on your phone")) showPhoneSetup();
            else if (o.startsWith("Use the playlist")) {
                // drops just the separate guide link; the guide named inside the playlist loads in the background
                Playlist.setGuideUrl(app, "");
                Playlist.refreshLater(app);
                plNote = "Now using the guide named in your playlist";
                for (Runnable r : refreshers) r.run();
            } else glassMenu.confirmDanger("Remove your playlist?",
                    "Removes the playlist link, its guide link, the saved channels and your favourites from it on this TV. The free channels stay.",
                    "Remove", () -> {
                        Playlist.clear(app);
                        plNote = null;
                        Toast.makeText(this, "Your playlist was removed", Toast.LENGTH_SHORT).show();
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
                msg = "Reloaded just now: " + Playlist.reload(app);
            } catch (Playlist.Failure f) {
                msg = Playlist.lastError(app).isEmpty() ? "Couldn't reload: " + f.getMessage() : null; // never contains the link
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
            android.widget.Toast.makeText(this, "Set your Live TV addon link first (see the setup guide)", android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        String m = GuideActivity.src(this) + "/manifest.json";
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(m.replaceFirst("^https", "stremio")));
            i.setPackage(U.nuvioPkg(this));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            android.widget.Toast.makeText(this, "Nuvio isn't installed", android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    private String playerChoiceLabel() {
        String p = prefs.getString(U.P_PLAYER_PKG, "");
        if (TextUtils.isEmpty(p)) p = prefs.getString(U.P_NUVIO_PKG, "");
        if (!TextUtils.isEmpty(p)) return U.playerLabel(this, p);
        return "Auto (" + U.playerLabel(this, U.playerPkg(this)) + ")";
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
        }
        String autoPkg = installed.isEmpty() ? U.NUVIO_ARC : installed.get(0);
        String cur = prefs.getString(U.P_PLAYER_PKG, "");
        if (TextUtils.isEmpty(cur)) cur = prefs.getString(U.P_NUVIO_PKG, "");
        int curIdx = Math.max(0, choices.indexOf(cur));
        String[] labels = new String[choices.size()];
        for (int i = 0; i < choices.size(); i++) {
            String c = choices.get(i);
            String lab = c.isEmpty() ? "Auto (" + U.playerLabel(this, autoPkg) + ")" : U.playerLabel(this, c);
            labels[i] = (i == curIdx ? "\u2713  " : "") + lab;
        }
        glassMenu.show("Player app", labels, curIdx, which -> {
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
                new String[] {"Add a TMDB key", "Choose anyway"}, -1, which -> {
                    if (which == 0) showPhoneSetup();
                    else chooseAnyway.run();
                });
        return true;
    }

    private String contentLangLabel() {
        if (!hasTmdbKey()) return "Needs TMDB key";
        String pref = prefs.getString(U.P_TMDB_LANG, "");
        if (TextUtils.isEmpty(pref)) {
            return "Auto (" + Streaming.LocaleCfg.languageDisplayName(Streaming.contentLanguage(this)) + ")";
        }
        return Streaming.LocaleCfg.languageDisplayName(pref);
    }

    private void pickContentLang() {
        if (!explainTmdbNeeded("Content language",
                "Titles and descriptions in your language come from TMDB, so this needs a free TMDB key.", this::showContentLangPicker)) showContentLangPicker();
    }

    private void showContentLangPicker() {
        final String[] vals = Streaming.LocaleCfg.LANG_VALUES;
        final String[] rawLabels = Streaming.LocaleCfg.LANG_LABELS;
        String cur = prefs.getString(U.P_TMDB_LANG, "");
        int curIdx = 0;
        for (int i = 0; i < vals.length; i++) if (vals[i].equals(cur)) { curIdx = i; break; }
        String autoName = Streaming.LocaleCfg.languageDisplayName(Streaming.LocaleCfg.resolveLanguage(
                "", java.util.Locale.getDefault().getLanguage(), java.util.Locale.getDefault().getCountry()));
        String[] labels = new String[vals.length];
        for (int i = 0; i < vals.length; i++) {
            String lab = i == 0 ? "Auto (" + autoName + ")" : rawLabels[i];
            labels[i] = (i == curIdx ? "\u2713  " : "") + lab;
        }
        glassMenu.show("Content language", labels, curIdx, which -> {
            prefs.edit().putString(U.P_TMDB_LANG, vals[which]).apply();
            Streaming.clearMemCache();
            for (Runnable r : refreshers) r.run();
        });
    }

    private String contentRegionLabel() {
        if (!hasTmdbKey()) return "Needs TMDB key";
        String pref = prefs.getString(U.P_TMDB_REGION, "");
        if (TextUtils.isEmpty(pref)) return "Auto (" + Streaming.contentRegion(this) + ")";
        String[] vals = Streaming.LocaleCfg.REGION_VALUES;
        String[] labs = Streaming.LocaleCfg.REGION_LABELS;
        for (int i = 0; i < vals.length; i++) if (vals[i].equals(pref)) return labs[i] + " (" + pref + ")";
        return pref;
    }

    private void pickContentRegion() {
        if (!explainTmdbNeeded("Content region",
                "Local releases and titles made in your country come from TMDB, so this needs a free TMDB key.", this::showContentRegionPicker)) showContentRegionPicker();
    }

    private void showContentRegionPicker() {
        final String[] vals = Streaming.LocaleCfg.REGION_VALUES;
        final String[] rawLabels = Streaming.LocaleCfg.REGION_LABELS;
        String cur = prefs.getString(U.P_TMDB_REGION, "");
        int curIdx = 0;
        for (int i = 0; i < vals.length; i++) if (vals[i].equals(cur)) { curIdx = i; break; }
        String autoReg = Streaming.LocaleCfg.resolveRegion("", java.util.Locale.getDefault().getCountry());
        String[] labels = new String[vals.length];
        for (int i = 0; i < vals.length; i++) {
            String lab = i == 0 ? "Auto (" + autoReg + ")" : rawLabels[i] + " (" + vals[i] + ")";
            labels[i] = (i == curIdx ? "\u2713  " : "") + lab;
        }
        glassMenu.show("Content region", labels, curIdx, which -> {
            prefs.edit().putString(U.P_TMDB_REGION, vals[which]).apply();
            Streaming.clearMemCache();
            for (Runnable r : refreshers) r.run();
        });
    }

    // ------------------------------------------------------------------ phone QR setup & on-TV TMDB entry

    private void showPhoneSetup() {
        closePhoneSetup();
        phoneHadConnect = false;
        phoneHadSave = false;
        phoneSetup = new PhoneSetup(this, new PhoneSetup.Listener() {
            @Override public void onEvent(String msg) {
                phoneHadConnect = true;
                phoneHadSave = true;
                if (phoneHintTick != null) { U.MAIN.removeCallbacks(phoneHintTick); phoneHintTick = null; }
                Toast.makeText(getApplicationContext(), msg, Toast.LENGTH_SHORT).show();
                if (!isFinishing() && !isDestroyed()) {
                    if (phoneStatusText != null) phoneStatusText.setText("\u2713  " + msg);
                    for (Runnable r : refreshers) r.run();
                }
            }

            @Override public void onStatus(String status) {
                phoneHadConnect = true;
                if (phoneHintTick != null) { U.MAIN.removeCallbacks(phoneHintTick); phoneHintTick = null; }
                if (!isFinishing() && !isDestroyed() && !phoneHadSave && phoneStatusText != null) {
                    phoneStatusText.setText("\u2713  Phone connected \u2014 fill in the page on your phone");
                }
            }
        });
        String url = phoneSetup.start();
        if (url == null) {
            Toast.makeText(this, "Connect this TV to Wi-Fi or Ethernet first", Toast.LENGTH_LONG).show();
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
        card.setBackground(cardBg);

        TextView title = V.text(this, "Phone setup (QR)", 15f, 700, V.TEXT);
        card.addView(title, U.llp(U.WRAP, U.WRAP, 0, 0, 0, 4));
        TextView sub = V.text(this, "Scan with your phone camera (same Wi-Fi) to paste your TMDB key, set weather city, or upload custom app icons",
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

        phoneStatusText = V.text(this, "Waiting for your phone\u2026 Press Done when you're finished.",
                9.5f, 400, U.alpha(V.TEXT, 0.68f));
        phoneStatusText.setGravity(Gravity.CENTER);
        card.addView(phoneStatusText, U.llp(U.MATCH, U.WRAP, 0, 0, 0, 14));

        LinearLayout btns = U.row(this);
        btns.setGravity(Gravity.CENTER);
        TextView doneBtn = modalButton("Done", this::closePhoneSetup);
        TextView tvBtn = modalButton("Type TMDB key on TV", () -> { closePhoneSetup(); editTmdbOnTv(); });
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
                phoneStatusText.setText("No phone yet? Use the same Wi-Fi (not guest), turn off mobile data & VPN. "
                        + "On iPhone Chrome, allow Local Network \u2014 or press Type TMDB key on TV.");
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
        if (phoneHintTick != null) { U.MAIN.removeCallbacks(phoneHintTick); phoneHintTick = null; }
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
        input.setHint("Paste TMDB API Key or Read Access Token");
        input.setText(prefs.getString("tmdb_key", ""));
        input.setSelection(input.getText().length());
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("TMDB API key")
                .setMessage("Accepts either TMDB's short API Key or long Read Access Token. Tip: Phone setup (QR) is much faster.")
                .setView(input)
                .setPositiveButton("Save", (d, w) -> {
                    final String key = PhoneSetup.cleanTmdbKey(input.getText().toString());
                    if (key.isEmpty()) {
                        prefs.edit().putString("tmdb_key", "").apply();
                        Toast.makeText(this, "TMDB key cleared", Toast.LENGTH_SHORT).show();
                        for (Runnable r : refreshers) r.run();
                        return;
                    }
                    String fmtErr = PhoneSetup.validateTmdbKeyFormat(key);
                    if (fmtErr != null) {
                        Toast.makeText(this, fmtErr, Toast.LENGTH_LONG).show();
                        return;
                    }
                    Toast.makeText(this, "Checking TMDB key\u2026", Toast.LENGTH_SHORT).show();
                    U.IO.execute(() -> {
                        int code = PhoneSetup.verifyTmdbKeyOnline(key);
                        U.MAIN.post(() -> {
                            if (code == 401 || code == 403) {
                                Toast.makeText(getApplicationContext(),
                                        "TMDB rejected that key — double-check you copied it cleanly", Toast.LENGTH_LONG).show();
                                return;
                            }
                            prefs.edit().putString("tmdb_key", key).apply();
                            Toast.makeText(getApplicationContext(),
                                    code == 200 ? "TMDB key verified and saved" : "TMDB key saved (offline, not verified)",
                                    Toast.LENGTH_SHORT).show();
                            if (!isFinishing() && !isDestroyed()) {
                                for (Runnable r : refreshers) r.run();
                            }
                        });
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void chooseWeatherLocation() {
        String[] opts = {"Detect automatically", "Type a city\u2026"};
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Weather location")
                .setItems(opts, (d, which) -> {
                    if (which == 0) {
                        Weather.clearManualCity(prefs);
                        Toast.makeText(this, "Weather set to Automatic", Toast.LENGTH_SHORT).show();
                        for (Runnable r : refreshers) r.run();
                    } else {
                        editWeatherCityOnTv();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void editWeatherCityOnTv() {
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setHint("e.g. Ghent, Belgium or Austin, TX");
        if (prefs.getBoolean("wx_manual", false)) {
            input.setText(prefs.getString("wx_city", ""));
            input.setSelection(input.getText().length());
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Weather city")
                .setMessage("Enter a city name (optional: add state or country). You can also set this from Phone setup (QR).")
                .setView(input)
                .setPositiveButton("Search", (d, w) -> {
                    final String q = input.getText().toString().trim();
                    if (q.isEmpty()) return;
                    Toast.makeText(this, "Searching\u2026", Toast.LENGTH_SHORT).show();
                    U.IO.execute(() -> {
                        List<Weather.GeoMatch> found = null;
                        String err = null;
                        try {
                            found = Weather.searchCity(q);
                        } catch (Throwable t) {
                            err = "Couldn't reach Open-Meteo right now";
                        }
                        final List<Weather.GeoMatch> matches = found;
                        final String fail = err;
                        U.MAIN.post(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            if (fail != null) {
                                Toast.makeText(this, fail, Toast.LENGTH_LONG).show();
                                return;
                            }
                            if (matches == null || matches.isEmpty()) {
                                Toast.makeText(this, "No matching city found", Toast.LENGTH_LONG).show();
                                return;
                            }
                            if (matches.size() == 1) {
                                Weather.GeoMatch m = matches.get(0);
                                Weather.saveManualCity(prefs, m);
                                Toast.makeText(this, "Weather set to " + m.label(), Toast.LENGTH_SHORT).show();
                                for (Runnable r : refreshers) r.run();
                                return;
                            }
                            String[] labels = new String[matches.size()];
                            for (int i = 0; i < matches.size(); i++) labels[i] = matches.get(i).label();
                            new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                                    .setTitle("Pick your city")
                                    .setItems(labels, (d2, idx) -> {
                                        Weather.GeoMatch m = matches.get(idx);
                                        Weather.saveManualCity(prefs, m);
                                        Toast.makeText(this, "Weather set to " + m.label(), Toast.LENGTH_SHORT).show();
                                        for (Runnable r : refreshers) r.run();
                                    })
                                    .setNegativeButton("Cancel", null)
                                    .show();
                        });
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ------------------------------------------------------------------ pieces

    private void section(String title) {
        TextView t = V.caps(this, title, 8.5f, accent);
        t.setLetterSpacing(0.14f);
        sectionHeaders.add(t);
        list.addView(t, U.llp(U.WRAP, U.WRAP, 10, list.getChildCount() == 0 ? 0 : 14, 0, 8));
    }

    private LinearLayout rowBase(String title, String subtitle) {
        final LinearLayout row = U.row(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(V.dp(8), 0, V.dp(8), 0);
        row.setFocusable(true);
        row.setFocusableInTouchMode(true);
        row.setTag(title);
        row.setBackground(V.shape(0, 10, 0));
        LinearLayout texts = U.col(this);
        TextView tt = V.text(this, title, 11.5f, 500, V.TEXT);
        V.ellipsize(tt);
        texts.addView(tt);
        String help = subtitle;
        if (TextUtils.isEmpty(help)) {
            if ("Theme".equals(title)) help = "Colours your accents and the subtle tint of the glass";
            else if ("Change title every".equals(title)) help = "Spotlight advances while More info has focus";
            else if ("Apps & sources".equals(title)) help = "Choose your Nuvio app and restore hidden apps or services";
            else if ("Device & Live TV".equals(title)) help = "TV guide, network, screensaver and advanced device settings";
            else if ("More appearance options".equals(title)) help = "Layout, clock, screen margins and artwork";
            else if ("Sleep timer".equals(title)) help = "The Shield and TV go to sleep: OK for 30, 60 or 90 minutes or after your film";
        }
        rowHelp.put(row, help == null ? "" : help);
        row.addView(texts, new LinearLayout.LayoutParams(0, U.WRAP, 1f));
        list.addView(row, new LinearLayout.LayoutParams(U.MATCH, V.dp(32)));
        return row;
    }

    private void focusStyle(final View row, final TextView value) {
        row.setOnFocusChangeListener((v, has) -> {
            v.setBackground(has ? V.cinemaSurface(true, 10) : V.shape(0, 10, 0));
            if (value != null) value.setTextColor(has ? 0xFFFFFFFF : 0xB3FFFFFF);
            if (has) helpText.setText(rowHelp.get(row));
        });
    }

    private LinearLayout choice(String title, final String key, final int def, final int[] values, final String[] labels) {
        return choice(title, null, key, def, values, labels);
    }

    private LinearLayout choice(String title, String subtitle, final String key, final int def, final int[] values, final String[] labels) {
        final LinearLayout row = rowBase(title, subtitle);
        final TextView val = settingsText(this, "", 13.5f, 0xCCFFFFFF, U.MED);
        val.setSingleLine(true);
        val.setEllipsize(TextUtils.TruncateAt.END);
        val.setGravity(Gravity.CENTER);
        val.setPadding(U.s(6), 0, 0, 0);
        val.setMaxWidth(U.s(220));
        row.addView(val, U.llp(U.WRAP, U.WRAP, 14, 0, 0, 0));
        final Runnable refresh = () -> {
            int v = prefs.getInt(key, def);
            int idx = indexOf(values, v);
            boolean focused = row.hasFocus();
            Label fn = labelFns.get(key);
            SpannableStringBuilder sb = new SpannableStringBuilder();
            if (focused) sb.append("\u2039  ");
            sb.append(fn != null ? fn.of(v, labels[idx]) : labels[idx]);
            if (focused) sb.append("  \u203a");
            val.setText(sb);
            val.setBackground(null);
            val.setTextColor(focused ? 0xFFFFFFFF : 0xCCFFFFFF);
        };
        refreshers.add(refresh);
        focusStyle(row, val);
        View.OnFocusChangeListener base = row.getOnFocusChangeListener();
        row.setOnFocusChangeListener((v, has) -> { base.onFocusChange(v, has); refresh.run(); });
        row.setOnKeyListener((v, code, e) -> {
            if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
            int dir = 0;
            if (code == KeyEvent.KEYCODE_DPAD_RIGHT) dir = 1;
            else if (code == KeyEvent.KEYCODE_DPAD_LEFT) dir = -1;
            else if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) dir = 1;
            if (dir == 0) return false;
            int idx = indexOf(values, prefs.getInt(key, def));
            int n = (idx + dir + values.length) % values.length;
            prefs.edit().putInt(key, values[n]).apply();
            for (Runnable r : refreshers) r.run();
            return true;
        });
        refresh.run();
        return row;
    }

    private View boolChoice(String title, String subtitle, final String key, final boolean def, final String offLabel, final String onLabel) {
        final LinearLayout row = rowBase(title, subtitle);
        final TextView val = settingsText(this, "", 13.5f, 0xCCFFFFFF, U.MED);
        val.setSingleLine(true);
        val.setGravity(Gravity.CENTER);
        val.setPadding(U.s(6), 0, 0, 0);
        row.addView(val, U.llp(U.WRAP, U.WRAP, 14, 0, 0, 0));
        final Runnable refresh = () -> {
            boolean on = prefs.getBoolean(key, def);
            boolean focused = row.hasFocus();
            String lab = on ? onLabel : offLabel;
            val.setText(focused ? "\u2039  " + lab + "  \u203a" : lab);
            val.setTextColor(focused ? 0xFFFFFFFF : 0xCCFFFFFF);
        };
        refreshers.add(refresh);
        focusStyle(row, val);
        View.OnFocusChangeListener base = row.getOnFocusChangeListener();
        row.setOnFocusChangeListener((v, has) -> { base.onFocusChange(v, has); refresh.run(); });
        row.setOnKeyListener((v, code, e) -> {
            if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (code != KeyEvent.KEYCODE_DPAD_RIGHT && code != KeyEvent.KEYCODE_DPAD_LEFT
                    && code != KeyEvent.KEYCODE_DPAD_CENTER && code != KeyEvent.KEYCODE_ENTER) return false;
            prefs.edit().putBoolean(key, !prefs.getBoolean(key, def)).apply();
            for (Runnable r : refreshers) r.run();
            return true;
        });
        refresh.run();
        return row;
    }

    private View toggle(String title, String subtitle, final String key, final boolean def) {
        return switchRow(title, subtitle, () -> prefs.getBoolean(key, def), () -> {
            prefs.edit().putBoolean(key, !prefs.getBoolean(key, def)).apply();
            for (Runnable r : refreshers) r.run();
        });
    }

    interface On { boolean get(); }

    /** A row with an on/off switch. The switch shows isOn; pressing OK runs onClick, which changes it. */
    private View switchRow(String title, String subtitle, final On isOn, final Runnable onClick) {
        final LinearLayout row = rowBase(title, subtitle);
        final View sw = new View(this);
        final View knob = new View(this);
        FrameLayout track = new FrameLayout(this);
        track.addView(sw, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        track.addView(knob, U.flp(U.s(18), U.s(18), Gravity.CENTER_VERTICAL | Gravity.START, 3, 0, 3, 0));
        row.addView(track, U.llp(U.s(44), U.s(24), 16, 0, 0, 0));
        final Runnable refresh = () -> {
            boolean on = isOn.get();
            sw.setBackground(U.round(on ? accent : 0x38FFFFFF, 12));
            knob.setBackground(U.round(0xFFFFFFFF, 9));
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

    private boolean dnsOn() {
        return "hostname".equals(Settings.Global.getString(getContentResolver(), "private_dns_mode"));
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

    private boolean vesperIsHome() {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        android.content.pm.ResolveInfo r = getPackageManager().resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
        return r != null && r.activityInfo != null && getPackageName().equals(r.activityInfo.packageName);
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
        glassMenu.confirm(title, message, "Yes, apply", () -> {
            Toast.makeText(this, "Working\u2026", Toast.LENGTH_SHORT).show();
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
                        if ("waiting".equals(AdbLocal.state)) {
                            Toast.makeText(ctx, "Allow the network debugging prompt on screen (tick Always allow), then try again", Toast.LENGTH_LONG).show();
                        } else if (!isFinishing() && !isDestroyed()) {
                            glassMenu.confirm("Network debugging needed",
                                    "This tweak uses on-device Network debugging:\n"
                                            + "1. System settings \u2192 Device Preferences \u2192 About \u2192 press Build 7 times\n"
                                            + "2. Back \u2192 Developer options \u2192 turn on Network debugging\n"
                                            + "3. Try again and pick \"Always allow\" on the prompt\n\n"
                                            + "(Google TV boxes that only offer Wireless debugging don't support this tweak.)",
                                    "Open System settings",
                                    () -> Apps.start(SettingsActivity.this, new Intent(Settings.ACTION_SETTINGS)));
                        }
                    } else if (!succeeded) {
                        Toast.makeText(ctx, "Couldn't apply that change on this device", Toast.LENGTH_LONG).show();
                    } else {
                        if (onDone != null) onDone.run(); // gives its own feedback
                        else Toast.makeText(ctx, "Done", Toast.LENGTH_SHORT).show();
                    }
                    if (!isFinishing() && !isDestroyed()) {
                        for (Runnable r : refreshers) r.run();
                    }
                });
            });
        });
    }

    private LinearLayout action(String title, final Text value, final Runnable onClick) {
        return action(title, null, value, onClick);
    }

    private LinearLayout action(String title, String subtitle, final Text value, final Runnable onClick) {
        final LinearLayout row = rowBase(title, subtitle);
        final TextView val = settingsText(this, "", 13, 0xB3FFFFFF, U.REG);
        val.setSingleLine(true);
        val.setEllipsize(TextUtils.TruncateAt.END);
        val.setMaxWidth(U.s(220));
        val.setGravity(Gravity.END);
        row.addView(val, U.llp(U.WRAP, U.WRAP, 12, 0, 0, 0));
        final Runnable refresh = () -> val.setText(value == null ? "" : value.get());
        refreshers.add(refresh);
        focusStyle(row, val);
        if (onClick != null) row.setOnClickListener(v -> { onClick.run(); refresh.run(); });
        refresh.run();
        return row;
    }

    private void buildNuvioStatus() {
        final LinearLayout row = rowBase("Continue watching access", connectionDetail);
        final TextView value = V.text(this, connectionReady ? "Allowed" : "Allow \u203a", 10, 400, 0xB3FFFFFF);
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
                if (it.durationMs > 60_000L && it.positionMs > 0 && it.durationMs > it.positionMs) {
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

                if (!permOk) {
                    connectionDetail = "Select to allow reading Continue watching from TV apps";
                    connectionLabel.setText("Continue watching  \u00b7  Permission needed");
                } else if (total == 0) {
                    connectionDetail = "Allowed \u2014 nothing shared yet. Start something in Nuvio, Jellyfin, or another TV app";
                    connectionLabel.setText("\u25cf  Continue watching allowed  \u00b7  No active titles");
                } else if (nuvioCount > 0 && otherCw > 0) {
                    connectionDetail = nuvioCount + " from " + app + " \u00b7 " + otherCw + " from other apps";
                    connectionLabel.setText("\u25cf  " + app + " (" + nuvioCount + ") + " + otherCw + " other titles");
                } else if (nuvioCount > 0) {
                    connectionDetail = nuvioCount + " titles (" + result.nuvioContinue + " in Continue watching) from " + app;
                    connectionLabel.setText("\u25cf  " + app + " connected  \u00b7  " + nuvioCount + " titles");
                } else {
                    connectionDetail = otherCw + " in Continue watching from other TV apps";
                    connectionLabel.setText("\u25cf  Continue watching  \u00b7  " + otherCw + " titles");
                }
                if (statusRow != null) {
                    rowHelp.put(statusRow, connectionDetail);
                    statusValue.setText(connectionReady ? (total > 0 ? "Allowed \u00b7 " + total : "Allowed") : "Allow \u203a");
                    if (statusRow.hasFocus()) helpText.setText(connectionDetail);
                }
                for (Runnable r : refreshers) r.run();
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
    }

    private void registerValueGlyphs() {
        final int g = U.s(13);
        labelFns.put(U.P_ATMOSPHERE, (v, lab) -> {
            if (v != AtmosphereView.MODE_LIVE_WEATHER || !prefs.contains("wx_temp")) return lab;
            return Glyphs.with(Glyphs.weather(this, prefs.getInt("wx_code", 0), prefs.getBoolean("wx_day", true), U.s(15)),
                    "Live  \u00b7  " + U.formatTemp(this, prefs.getInt("wx_temp", 0)));
        });
        labelFns.put(U.P_POSTER_LABELS, (v, lab) -> Glyphs.with(Glyphs.poster(g, 0xCCFFFFFF), lab));
        labelFns.put(U.P_SPOT_MIN_RATING, (v, lab) -> v <= 0 ? "Any"
                : Glyphs.with(Glyphs.stars(v / 20f, U.s(10), 0xFFF2C06A, 0x38FFFFFF), String.format(java.util.Locale.ROOT, "%.1f", v / 10f)));
        labelFns.put(U.P_HERO_SECS, (v, lab) -> Glyphs.with(Glyphs.ring(v / 60f, g, 0x38FFFFFF, accent), lab));
    }

    private CharSequence sleepValue() {
        if (!Sleep.active(this)) return "Off";
        return Glyphs.with(Glyphs.moon(U.s(12), 0xE6FFFFFF), Sleep.label(this));
    }

    /** OK steps Off, 30, 60, 90 minutes, after the film in Continue watching, then Off again. */
    private void nextSleep() {
        int[] order = {0, 30, 60, 90, -1};
        int mode = Sleep.mode(this), idx = 0;
        for (int i = 0; i < order.length; i++) if (order[i] == mode) idx = i;
        int next = order[(idx + 1) % order.length];
        if (next == -1 && afterTitle == null) next = 0;
        long now = System.currentTimeMillis();
        if (next == 0) {
            Sleep.cancel(this);
        } else if (next > 0) {
            long at = now + next * 60_000L;
            Sleep.set(this, next, at, next + " min  \u00b7  " + Sleep.clock(this, at));
        } else {
            long at = now + afterRemaining + 3 * 60_000L; // a few minutes for the credits
            String t = afterTitle.length() > 22 ? afterTitle.substring(0, 21).trim() + "\u2026" : afterTitle;
            Sleep.set(this, -1, at, "After " + t + "  \u00b7  " + Sleep.clock(this, at));
        }
    }

    private String themeName() {
        String id = prefs.getString("theme", "ember");
        for (String[] t : V.THEMES) if (t[0].equals(id)) return t[1];
        return "Ember";
    }

    private void nextTheme() {
        String id = prefs.getString("theme", "ember");
        int i = 0;
        for (int k = 0; k < V.THEMES.length; k++) if (V.THEMES[k][0].equals(id)) i = k;
        prefs.edit().putString("theme", V.THEMES[(i + 1) % V.THEMES.length][0]).apply();
        V.loadTheme(this);
        V.artAccent = null;
        accent = V.cinemaAccent();
        drawerGlass.setGlassTint(U.alpha(U.mix(0xFF0B0F18, accent, .08f), .66f));
        for (TextView sh : sectionHeaders) sh.setTextColor(accent);
        for (Runnable r : refreshers) r.run();
        View f = getCurrentFocus();
        if (f != null) f.setBackground(V.cinemaSurface(true, 10));
    }

    // ------------------------------------------------------------------ Storage
    // The 16 GB Shield fills up: apps grow their caches until Android warns that space is low. This page shows
    // what's left, clears every app's cache in one go ("pm trim-caches", through local ADB like the other
    // device changes) and lists the biggest apps, each opening its App info.

    private static final class AppSize { String pkg, label; long app, data, total; }
    private List<AppSize> bigApps;  // biggest apps first; null = not measured yet
    private long cacheBytes = -1;   // all apps' caches together; -1 = not measured yet
    private int measureTicket;      // newest scan; older in-flight results are dropped
    private boolean remeasureOnResume;

    private void buildStorage() {
        section("SPACE");
        action("Free space", "Room left for apps, their data and updates",
                () -> Formatter.formatShortFileSize(this, freeBytes()) + " of " + Formatter.formatShortFileSize(this, totalBytes()), null);
        action("Clear app caches", "Deletes the temporary files apps keep. Sign-ins, downloads and settings stay",
                () -> cacheBytes > 0 ? Formatter.formatShortFileSize(this, cacheBytes) : "Clear", this::clearCaches);
        section("BIGGEST APPS");
        if (!usageAccess()) {
            action("Show app sizes", "Lets Vesper read how much space each app takes (Usage access)", () -> "Allow",
                    () -> confirmRun("Let Vesper see app sizes?",
                            "Turns on Usage access for Vesper, so it can list the apps that take the most space.",
                            () -> "appops set " + getPackageName() + " GET_USAGE_STATS allow",
                            this::usageAccess, this::remeasure));
            return;
        }
        if (bigApps == null) {
            action("Measuring…", null, () -> "", null);
            measureStorage();
            return;
        }
        for (final AppSize a : bigApps) {
            String sub = a.app > 0
                    ? "App " + Formatter.formatShortFileSize(this, a.app) + "  ·  data "
                            + Formatter.formatShortFileSize(this, a.data) + "  ·  OK for App info"
                    : "Data " + Formatter.formatShortFileSize(this, a.data) + "  ·  OK for App info";
            action(a.label, sub, () -> Formatter.formatShortFileSize(this, a.total), () -> {
                remeasureOnResume = true;
                Apps.start(this, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:" + a.pkg)));
            });
        }
    }

    private static long freeBytes() {
        try { return new StatFs(Environment.getDataDirectory().getPath()).getAvailableBytes(); } catch (Throwable t) { return 0; }
    }

    private static long totalBytes() {
        try { return new StatFs(Environment.getDataDirectory().getPath()).getTotalBytes(); } catch (Throwable t) { return 0; }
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

    /** Sizes every installed app in the background, then redraws the page if it's still open. */
    private void measureStorage() {
        final int ticket = ++measureTicket;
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
        bigApps = null;
        cacheBytes = -1;
        measureTicket++;
        redrawStorage();
    }

    /** Rebuilds the Storage page without jumping scroll or stealing header focus; waits while a dialog is open. */
    private void redrawStorage() {
        if (isFinishing() || isDestroyed() || !"storage".equals(page)) return;
        if (glassMenu != null && glassMenu.isOpen()) { U.MAIN.postDelayed(this::redrawStorage, 400); return; }
        final View f = getCurrentFocus();
        final boolean onHeader = f == backButton || f == closeButton;
        final Object tag = f == null ? null : f.getTag();
        final int sy = scroll.getScrollY();
        build(false);
        scroll.post(() -> {
            scroll.scrollTo(0, sy);
            if (!onHeader) focusRow(tag instanceof String ? (String) tag : null);
        });
    }

    private void clearCaches() {
        final long before = freeBytes();
        confirmRun("Clear all app caches?",
                "Deletes the temporary files apps keep to start faster. Your sign-ins, downloads and settings stay. "
                        + "Apps may take a moment longer the first time you open them again.",
                () -> "pm trim-caches 1000G", null, () -> {
                    long freed = freeBytes() - before;
                    Toast.makeText(this, freed > 1_000_000 ? "Freed " + Formatter.formatShortFileSize(this, freed)
                            : "Done: there was nothing left to clear", Toast.LENGTH_LONG).show();
                    remeasure();
                });
    }

    private void done() {
        Toast.makeText(this, "Done", Toast.LENGTH_SHORT).show();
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
                confirmRun("Turn the Netflix button back on?",
                        "Netflix is switched back on and the button opens it again.",
                        () -> "pm enable " + NETFLIX, () -> netflixState() == 1,
                        () -> { setQuietNetflix(false); done(); });
            } else {
                setQuietNetflix(false); // no Netflix: the button opens its Play Store page again
            }
        } else {
            if (state == 1) {
                confirmRun("Disable the Netflix button?",
                        "This switches off the Netflix app (your sign-in and data are kept), so the button can't start it. "
                                + "Netflix leaves All apps until you turn this off again.",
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
        Toast.makeText(this, "Hidden Continue watching titles restored", Toast.LENGTH_SHORT).show();
    }

    private void unhideAllForYou() {
        ForYou.clearHidden(this);
        Toast.makeText(this, "Hidden For you titles restored", Toast.LENGTH_SHORT).show();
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
        Toast.makeText(this, "All apps are back on Home", Toast.LENGTH_SHORT).show();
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
        Toast.makeText(this, "All streaming services are back on Home", Toast.LENGTH_SHORT).show();
    }

    private String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Throwable t) {
            return "1.0";
        }
    }

    private static int indexOf(int[] a, int v) {
        for (int i = 0; i < a.length; i++) if (a[i] == v) return i;
        return 0;
    }
}
