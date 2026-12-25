package com.vesper.home;

import android.Manifest;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.animation.ValueAnimator;
import android.graphics.Bitmap;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.Locale;

/**
 * Vesper Home, Veil-style: artwork (or a living XGIMI scene) fills the wall, a calm hero tells you
 * what's next, a dock holds your apps, and the shelves below hold Continue watching, your lists and the services.
 */
public class HomeActivity extends Activity implements SharedPreferences.OnSharedPreferenceChangeListener, Say.Lines {
    static float EDGE = 64;
    /** 1920 px on devices with >= 2 GB RAM (crisp on 4K TVs); 1280 px on low-RAM projectors. */
    static int WALL_W = 1920;

    static String tmdbWallSize() { return WALL_W >= 1920 ? "original" : "w1280"; }

    private SharedPreferences prefs;
    private FrameLayout root, ui;
    private HeroWall wall;
    private Shade shade;
    private float shadeLevel = 1f;
    private boolean showHdmi;
    private Bitmap liveWallBitmap;
    /** Card pictures (link and width by view), so they can be let go while a film plays and loaded again after. */
    private final Map<ImageView, Object[]> cardArt = new WeakHashMap<>();
    /** The backdrop and card pictures were let go while Home was out of sight; onStart brings them back. */
    private boolean picturesReleased;
    /** The spotlight's title logo on screen (link and width), loaded again after {@link #releasePictures}. */
    private String heroLogoUrl;
    private int heroLogoW;
    /** Goes up each time Home lets go of its pictures: a picture asked for before then isn't put up after. */
    private int pictureGen;
    /** Goes up with each load of the apps; see {@link #loadApps}. */
    private int appsGen;
    /** What the screen shows of the apps ({@link Apps#signature}), and whether a load that must redraw is still due. */
    private String appsSig;
    private boolean appsForce;
    /** How long Android's app changes must be quiet before Home loads the apps again (a burst is one load). */
    static final long APPS_SETTLE_MS = 700;
    private final Runnable quietAppsLoad = () -> { if (!isDestroyed()) loadApps(true); };
    /**
     * Android's count of app changes when Home last read its apps ({@link Apps#changeCount}). Home hears of app
     * changes only while it's started, so one made while it was away is caught when it's back (1.6.1: an app
     * installed from another app, Nuvio on a Chromecast, was left out of the dock; one removed stayed in it).
     */
    private int appsSeen = -1;
    /**
     * The same count when Home last forgot the player Auto picked ({@link #forgetPlayer}). Kept apart from
     * {@link #appsSeen}: a quiet load that runs while Home is away moves that one on, and the pick must still be made
     * again when Home is back (Codex's beta.6 review, F1).
     */
    private int playersSeen = -1;
    /** The Nuvio app Continue watching was last read from: another one after an app change reads it again. */
    private String cwFrom;
    /** Your wallpapers on the TV (ids), the one shown last and since when, and whether the backdrop shows one now. */
    private List<String> wallpapers = new ArrayList<>();
    private String wpShownId;
    private long wpShownAt;
    private boolean wpActive;
    /**
     * A wallpaper is asked for and not up yet. Leaving wallpapers then must bring the film back too: the film in focus
     * wasn't asked for while wallpapers were on (1.6.0-beta.7: Codex's review of beta.6).
     */
    private boolean wpAsked;
    private int wpToken;
    private final java.util.Random wpRandom = new java.util.Random();

    // top bar
    private TextView clock, weatherText;
    /** The date in the pill at the top left, in front of the time (1.9.1, off until chosen). */
    private TextView clockDate;
    /** The top bar and its two sides, for fitting the date again when its setting changes. */
    private FrameLayout barView;
    private View barLeft, barRight;
    private WeatherGlyph weatherIcon;
    private View weatherDivider;
    private long weatherAt;

    // hero
    private LinearLayout hero;
    private View heroScrim, shelvesScrim;
    /** 1.6.0: the one focus ring of the content shelves (see Glide), and Reduced motion for this profile. */
    private FocusRing focusRing;
    /** Over Home beside the ring: the light that runs once around the highlight's ring when it lands (1.9.1). */
    private FocusLight focusLight;
    /** The places with the light (the dock's tiles, More info, the top bar), each with its corners in px (-1: round). */
    private final java.util.WeakHashMap<View, Float> lightPlaces = new java.util.WeakHashMap<>();
    /**
     * Holds focus for the moment a shelf is refilled under the focused card (see {@link #holdFocus}). Without it,
     * Android hands focus to the first button on screen, Search, as soon as the card goes (1.6.1: reported on a
     * Fire TV, where Home's refreshes and Fire OS's bursts of app changes kept it on Search for seconds).
     * Invisible, and focusable only while it holds focus, so the D-pad never lands on it.
     */
    private View focusPark;
    private boolean reducedMotion;
    /** When the last D-pad key went down, and its repeat count: a run of presses doesn't glide. */
    private long lastDpadAt;
    /** 1.6.0: a soft scrim behind the top bar, only over a bright top band (see Tone). */
    private View topScrim;
    /** How much extra shade the backdrop on screen needs behind the hero's text and the top bar. */
    private Tone.Levels tone = Tone.NONE;
    private TextView heroLabel, heroTitle, heroLine, heroRemaining;
    private ImageView heroLogo;
    private LinearLayout heroProgRow;
    private View heroProgFill;
    private Object heroKey, pendingHeroKey, displayedHeroKey;
    private Nuvio.Item displayedTrendItem;
    private int heroToken;
    private GuideActivity.LiveNow liveNow;
    private long liveNowAt;
    // Live preview: the channel on now plays muted behind Live TV once it has had focus for a moment.
    private LiveVideo liveVideo;
    private boolean livePlaying;
    private int liveToken;
    private View liveFocusView;
    private final Runnable liveStart = this::startLivePreview;
    private List<String[]> liveChips;
    private LinearLayout heroLineRow, heroChips;
    // Evening cinema mode and the sleep timer's moon chip.
    private boolean evening;
    private ValueAnimator toneAnim;
    private LinearLayout sleepChip;
    private TextView sleepChipText;

    // ambient screensaver clock overlay (burn-in safe)
    private LinearLayout ambientOverlay;
    private TextView ambientClock, ambientDate, ambientWeatherText;
    /** Ambient's corner: the name or logo of the film whose picture is up. */
    private AmbientTitle ambientCredit;
    /** Ambient's soft fades behind its text on a light picture (1.9.0), and which picture's measure may still land. */
    private AmbientFade ambientFade;
    /** Read on the picture worker too: a measure no longer needed is skipped there. */
    private volatile int ambientFadeSeq;
    /**
     * Ambient's picture turns (1.9.0, Codex): each new turn counts, even before its picture has come, so an older
     * one still being measured never goes up after it.
     */
    private volatile int ambientTurn;
    private WeatherGlyph ambientWeatherIcon;
    private int ambientShiftStep;
    private static final int REQ_VOICE = 7401;
    private static final int REQ_MIC_PERM = 7402;
    private DetailsSheet detailsSheet;
    private SearchSheet searchSheet;
    private GlassMenu glassMenu;
    private View searchBtn, lastDetailsFocus, heroGap;
    /**
     * Classic layout with Continue watching and the Watchlist row both up: four rows under the hero
     * ({@link #syncClassicStack}). {@link #classicMidGap}, {@link #cwTail} and {@link #wlTail} are the gaps it tightens.
     */
    private boolean classicFull;
    private View classicMidGap, cwTail, wlTail;
    private final List<View> topBarBtns = new ArrayList<>();

    // rows & Cinema Dock
    private LinearLayout cwBlock, cwRow, wlBlock, wlRow, svcBlock, svcRow, appsRow;
    /** Whether Continue watching and the Watchlist row have titles. Not the same as being on screen (ShelfStage). */
    private boolean cwHas, wlHas;
    private TextView svcSub; // "on Nuvio" beside Streaming services
    /**
     * The Watchlist shelf's heading, and its side on screen: {@link #SIDE_WL}, {@link #SIDE_FY}, or {@link #SIDE_AO}
     * and the key of an add-on list (the switch tile goes round them).
     */
    private TextView wlTitle, wlExtra;
    private String wlSide = SIDE_WL;
    /** The side the shared shelf with the switch shows, also while the row holds one of your collections (1.9.2). */
    private String mixSide = SIDE_WL;
    /** Your Nuvio collections (1.9.2, {@link Folders}): each a shelf after your lists, in the same row. Mostly empty. */
    private List<Folders.Shelf> collections = new ArrayList<>();
    private int collectionLoads;
    /**
     * With all the dock's shelves at once: a row for each collection (1.9.2), its folders in it only while it's on screen.
     * None with one shelf at a time, where they come by in the Watchlist's row, and none in Classic.
     */
    private final List<LinearLayout> coRows = new ArrayList<>();
    /** The first of the rows on screen then, and its place among them; null: the very first. */
    private LinearLayout stackTop;
    private int stackAt;
    /** How high each of those rows is, once there are more than fit: the title over them never moves then. */
    private int stackHigh;
    private String fyKeys;
    private LinearLayout dockArea, dockRow, shelvesBox;
    private TextView dockCaption;
    private boolean cinemaDock, shelvesOpen;
    /** Over the Cinema Dock one shelf is on screen at a time (1.8.0), with the name of the next one under it. */
    private final ShelfStage stage = new ShelfStage();
    /**
     * One shelf at a time switched off (1.8.2): Down from the dock shows every shelf with titles, one above the other,
     * as in 1.7.2, and Up and Down go from row to row as in Classic. The stage then only says open or not.
     */
    private boolean allShelves;
    /** Each list on its own shelf (1.9.2): only with one shelf at a time over the Cinema Dock. */
    private boolean ownShelves;
    private TextView shelfCue;
    private TextView cwCount;
    /** Continue watching's heading (with cwCount): left out over the dock's stacked rows, as in 1.7.2. */
    private View cwHead;
    private TextView cwName;
    private int defaultFocusId = View.NO_ID;
    private boolean firstFocusDone;
    /** No button pressed yet since Home started: late-loading rows may still move the focus to the spotlight. */
    private boolean firstKeyDone;
    /** A D-pad move on Home itself: not a wake, the welcome's skip or a key inside a sheet. After one, Home's own
     *  start-up work (apps, spotlight) no longer moves focus (1.6.1, Codex's beta.3 review). */
    private boolean navigated;
    private int inputVersion;

    // data
    private List<Apps.App> apps = new ArrayList<>();
    private Nuvio.Result nuvio;
    private long nuvioAt;
    private final List<Nuvio.Item> cwItems = new ArrayList<>();
    /** Recently opened (1.9.2), when it's in Continue watching's place; never in cwItems: opened isn't watched. */
    private final List<Nuvio.Item> openedItems = new ArrayList<>();
    private final List<Nuvio.Item> fyItems = new ArrayList<>();
    private List<Nuvio.Item> fyPending;
    private boolean fyInFlight, fyReloadQueued;
    private long fyDayIndex = -1;
    /** Stremio add-on lists picked for the Watchlist shelf (this profile), and their titles by list key. */
    private List<Addons.HomeList> aoLists = new ArrayList<>();
    private final Map<String, List<Nuvio.Item>> aoItems = new HashMap<>();
    /** Newer add-on lists wait while the viewer is in the shelf, like {@link #fyPending}. */
    private List<Addons.HomeList> aoListsPending;
    private Map<String, List<Nuvio.Item>> aoItemsPending;
    private String aoSig = "";
    private final ShelfLoads aoLoads = new ShelfLoads();

    /**
     * The order of the add-on shelf's loads, apart from the screen (the host checks run it). Each load has a number,
     * and only the newest one's lists go on screen. The TV's saved copies are read for every load at once; the
     * add-ons are asked by one load at a time, and a load asked for meanwhile is asked next.
     */
    static final class ShelfLoads {
        private int gen, netShownGen = -1;
        private boolean netInFlight, netQueued;

        /** A new load: its number. */
        int begin() {
            return ++gen;
        }

        /** The add-ons may be asked now, for load {@link #newest}; false: busy, the newest load is asked next. */
        boolean startNet() {
            if (netInFlight) {
                netQueued = true;
                return false;
            }
            netInFlight = true;
            netQueued = false;
            return true;
        }

        /** The add-ons answered (the load that asked held the turn): whether the next load asks them now. */
        boolean netDone() {
            netInFlight = false;
            return netQueued;
        }

        int newest() {
            return gen;
        }

        /** Load {@code g}'s saved copies go on screen: the newest load, whose add-ons' answer isn't up yet. */
        boolean savedWanted(int g) {
            return g == gen && netShownGen != g;
        }

        /** Load {@code g}'s answer from the add-ons goes on screen: the newest load. */
        boolean netWanted(int g) {
            return g == gen;
        }

        void netShown(int g) {
            netShownGen = g;
        }
    }
    private long aoAskedAt;

    // state
    private boolean ambient, started, swallowUp, receiversOn, hasStartedOnce;
    /** The last button (or Home coming to the front), on the clock that never jumps: the update notice waits on it. */
    private long lastKeyAt = SystemClock.elapsedRealtime();
    private long trendBatch = -1, trendFailAt;
    private int trendRefreshMin = -1;
    private boolean trendInFlight, trendReloadQueued;
    /** The spotlight is up to a list of your own ({@link SpotSource}) that has titles, and what of it ({@link SpotSource#sig}). */
    private boolean spotOwn;
    /** The titles in {@link #trend} are from such a list: nothing of Vesper's goes in between. */
    private boolean trendOwn;
    private String spotOwnSig;
    /** Continue watching has been read for this profile. */
    private boolean cwRead;
    /** The add-on list picked for the spotlight; null while it's still being read. */
    private List<Nuvio.Item> spotList;
    private long weatherOkAt;
    private int weatherFails;
    private boolean weatherInFlight, weatherReloadQueued;
    private int lastWeatherCode = -1;
    private boolean lastWeatherDay = true;
    private AtmosphereView atmosphere;
    private View atmoGreetingDiv, dockPillView;
    private android.graphics.drawable.Drawable dockSnow;
    private TextView atmoGreeting;
    private android.database.ContentObserver tvObserver;
    private volatile String nuvioSig;
    private boolean nuvioQuiet;

    private final Runnable staggerNuvio = () -> { if (started) loadNuvio(); };
    /** A home row changed in the TV provider while Home is showing: reload, and redraw only if it differs. */
    private final Runnable observedNuvio = () -> { if (started) { nuvioQuiet = true; loadNuvio(); } };
    private final Runnable staggerTrend = () -> {
        if (started && needsTrendBatch()) loadTrending();
    };
    private final Runnable staggerLiveWeather = () -> {
        if (started) { loadLiveNow(false); loadWeather(); }
    };

    private boolean needsTrendBatch() {
        if (trendInFlight || spotOwn || prefs == null) return false;
        int mins = Math.max(60, prefs.getInt(U.P_SPOT_REFRESH, 360));
        long batch = Streaming.Spot.currentBatch(mins);
        if (!trend.isEmpty() && batch == trendBatch && mins == trendRefreshMin) return false;
        if (trendFailAt > 0 && System.currentTimeMillis() - trendFailAt < 5 * 60_000L) return false;
        return true;
    }

    private boolean weatherDue() {
        if (weatherInFlight || prefs == null || !prefs.getBoolean("weather", true)) return false;
        long now = System.currentTimeMillis();
        if (weatherOkAt > 0 && now - weatherOkAt < Weather.REFRESH_OK_MS) return false;
        if (weatherAt > 0 && now - weatherAt < Weather.retryDelayMs(weatherFails)) return false;
        return true;
    }

    /** A sheet or card is over Home: profiles, What's new, a menu, Details or search. They sit outside {@code ui}. */
    private boolean sheetOpen() {
        return introUp()
                || (profileOverlay != null && profileOverlay.isOpen())
                || (whatsNew != null && whatsNew.isOpen())
                || (glassMenu != null && glassMenu.isOpen())
                || (detailsSheet != null && detailsSheet.isOpen())
                || (searchSheet != null && searchSheet.isOpen());
    }

    /**
     * Whether the art frame starts now: switched on, idle long enough, and only while Home itself is in front. Behind
     * Settings (a glass panel, so Home is still started) it would come up around the panel, and Settings' keys don't
     * count as input here (1.6.0-beta.5). Nor while a sheet is open ({@code reading}, 1.6.0-beta.7).
     */
    static boolean ambientDue(boolean ambient, boolean reading, boolean resumed, boolean settingsOver, int mins, long idleMs) {
        return !ambient && !reading && resumed && !settingsOver && mins > 0 && idleMs > mins * 60000L;
    }

    private final Runnable idleTick = new Runnable() {
        @Override public void run() {
            if (!started) return;
            int mins = prefs.getInt(U.P_AMBIENT_MIN, 0);
            // a sheet over Home waits for you: the art frame would come up around it (1.6.0-beta.7: Codex's review
            // of beta.6), and What's new waits for you
            boolean reading = sheetOpen();
            // idle on the clock that never jumps: a TV that sets its clock late doesn't start Ambient while you browse
            if (ambientDue(ambient, reading, resumed, settingsOver, mins, SystemClock.elapsedRealtime() - lastKeyAt)) enterAmbient();
            if (weatherDue()) loadWeather();
            if (!ambient && needsTrendBatch()) loadTrending();
            if (!ambient && prefs.getBoolean(U.P_FY_ON, true) && fyDayIndex >= 0 && ForYou.currentDayIndex() != fyDayIndex) loadForYou();
            if (!ambient && (!aoLists.isEmpty() || SpotSource.isAddonList(SpotSource.of(prefs)))
                    && Addons.shelfDue(aoAskedAt, SystemClock.elapsedRealtime())) loadAddonShelf();
            if (!ambient && wallpaperMode() && wallpapers.size() > 1 && !(whatsNew != null && whatsNew.isOpen()) // Home stays still behind What's new (1.9.1)
                    && System.currentTimeMillis() - wpShownAt > Wallpapers.ROTATE_MS) showWallpaper(true);
            U.MAIN.postDelayed(this, 10000);
        }
    };

    private final Runnable resumeWall = () -> {
        if (started && !ambient && !introUp()) {
            if (wall != null) wall.resume();
            updateAtmospherePause();
        }
    };

    private final BroadcastReceiver timeRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            updateClock();
            updateEvening(true);
            updateSleepChip();
            NightDim.apply(HomeActivity.this, reducedMotion, true); // it ends in the morning, also with Home in front (1.9.1)
            if (vpn != null) vpn.look(); // 1.9.2
        }
    };
    private final BroadcastReceiver pkgRx = new BroadcastReceiver() {
        // Fire OS sends these in bursts for its own parts: one quiet load once a burst settles, and only a change
        // you'd see redraws Home (1.6.1)
        @Override public void onReceive(Context c, Intent i) {
            forgetPlayer();
            U.MAIN.removeCallbacks(quietAppsLoad);
            U.MAIN.postDelayed(quietAppsLoad, APPS_SETTLE_MS);
        }
    };

    // ================================================================== lifecycle

    /** Extra for {@link #homeIntent}: open All apps on top of Home (holding the Home button). */
    static final String EXTRA_ALL_APPS = "open_all_apps";
    /** Sent by the Home button service when the TV wakes: show "Who's watching?" (if that's switched on). */
    static final String EXTRA_WAKE_PICKER = "wake_picker";

    /** Opens Home the way the system does, so Android reuses the one home-screen task. */
    static Intent homeIntent(Context c) {
        return new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(c.getPackageName());
    }

    /** Started by class name (old install scripts, adb "am start -n")? Then this is a second, ordinary copy of
     *  Home next to the real one: hand over to the home screen and close, so only one Home ever runs. */
    private boolean strayCopy() {
        Intent i = getIntent();
        if (i == null || i.hasCategory(Intent.CATEGORY_HOME) || i.hasCategory(Intent.CATEGORY_LAUNCHER)
                || i.hasCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)) return false;
        try {
            Intent home = homeIntent(this).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (i.getExtras() != null) home.putExtras(i.getExtras());
            startActivity(home);
        } catch (Throwable ignored) {
            return false; // never leave the screen empty
        }
        finish();
        return true;
    }

    /** Set when this copy stepped aside for the plain screen in onCreate: nothing of Home was set up. */
    private boolean heldBack;

    /**
     * Home stopped again and again in this version ({@link CrashGuard}): show the plain screen instead and close,
     * before anything of Home is set up. The plain screen that's already there is reused, so pressing Home again
     * doesn't stack them.
     */
    private boolean heldBack() {
        if (!CrashGuard.holds(this)) return false;
        try {
            startActivity(new Intent(this, SafeActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NO_ANIMATION));
        } catch (Throwable t) {
            return false; // no plain screen: a Home that may stop is still better than an empty screen
        }
        heldBack = true;
        finish();
        return true;
    }

    /**
     * The language Home was built in. Home keeps running through a configuration change (the manifest lists locale),
     * so a new TV language, or Vesper's own on Android 13+, would leave what's on screen in the old one, half and half
     * with the new texts: build Home again instead (1.7.0). Only a real change of language does it.
     */
    private String builtIn;

    @Override public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        String now = c.getLocales().get(0).toLanguageTag();
        if (builtIn != null && !builtIn.equals(now) && !isFinishing()) recreate();
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        builtIn = getResources().getConfiguration().getLocales().get(0).toLanguageTag();
        if (strayCopy()) return;
        if (heldBack()) return;
        CrashGuard.homeUp(this, true);
        U.init(this);
        Screens.setOnNoneShown(noneShown);
        V.init(this);
        initWallWidth();
        Img.fitTo(U.lowRam(this), U.midRam(this));
        prefs = U.prefs(this);
        if (!prefs.getBoolean("v4_ambient_off", false)) {
            prefs.edit().putInt(U.P_AMBIENT_MIN, 0).putBoolean("v4_ambient_off", true).apply();
        }
        if (!prefs.getBoolean("v41_artframe", false)) {
            prefs.edit().putBoolean(U.P_AMBIENT_ART, true).putBoolean("v41_artframe", true).apply();
        }
        applyIntentExtras(getIntent());
        shownProfileId = Profiles.activeId(this);
        shownProfileRev = Profiles.revision(this);
        shownRestoreGen = Backup.restoreGeneration();
        if (!coldStartWakeHandled) {
            coldStartWakeHandled = true;
            // Only a start right after boot is the TV starting; a later cold start is Android restarting Vesper
            // (killed in the background, an update, an adb install) and shouldn't ask who's watching.
            long now = SystemClock.elapsedRealtime();
            if (Profiles.Wake.isBootStart(now)) wakeAt = Math.max(1L, now);
            if (IntroSky.bootStart(now)) introAt = Math.max(1L, now); // the welcome: only right after the box started
        }
        try {
            registerReceiver(screenOnRx, new IntentFilter(Intent.ACTION_SCREEN_ON));
            screenOnReg = true;
        } catch (Throwable ignored) {}
        prefs.registerOnSharedPreferenceChangeListener(this);
        ForYou.Result cachedFy = ForYou.loadCached(this);
        fyItems.addAll(cachedFy.items);
        fyKeys = keysOf(fyItems);
        if (cachedFy.dayIndex > 0) fyDayIndex = cachedFy.dayIndex;
        // add-on lists on the Watchlist shelf come from loadAddonShelf (below), read off the main thread
        wallpapers = Wallpapers.ids(this);
        root = new FrameLayout(this);
        root.setBackgroundColor(V.BG);
        setContentView(root);
        getWindow().setBackgroundDrawable(null); // root paints the background; skip one full-screen fill per frame
        V.unclipAll(root);
        askPermissions();
        build();
        watchInputs(); // the HDMI button: inputs the TV registers after Home has started (1.9.0, GitHub #18)
        loadApps();
        loadAddonShelf();
        loadCollections();
        Img.trim(this);
    }

    /** The copy of Home started last: Settings asks it whether Home is the screen behind its panel (1.7.0). */
    private static java.lang.ref.WeakReference<HomeActivity> startedCopy;

    /** Home is on screen (perhaps under Settings' see-through window), not stopped behind another app. */
    static boolean onScreen() {
        HomeActivity h = startedCopy == null ? null : startedCopy.get();
        return h != null && h.started && !h.isFinishing();
    }

    /**
     * Settings is in front, whichever way it was opened. Home's own things step aside for it in {@link #openSettings},
     * but a remote button or another app opens it too, and on a slow start they had come back by then (1.9.2). They
     * return in onResume.
     */
    static void underSettings() {
        HomeActivity h = startedCopy == null ? null : startedCopy.get();
        if (h == null || !h.started || h.resumed || h.settingsOver || h.isFinishing()) return;
        h.settingsOver = true;
        if (!h.ambient) h.fadeUi(false);
    }

    @Override protected void onStart() {
        super.onStart();
        started = true;
        songWatch(); // the song at the top, with the setting on (1.9.0)
        if (vpn == null) vpn = new Vpn(this, on -> { vpnOn = on; showVpn(); });
        vpn.start(); // 1.9.2
        startedCopy = new java.lang.ref.WeakReference<>(this);
        U.MAIN.removeCallbacks(awayCheck);
        noteInput();
        U.MAIN.removeCallbacks(staggerNuvio);
        U.MAIN.removeCallbacks(staggerTrend);
        U.MAIN.removeCallbacks(staggerLiveWeather);
        registerReceivers();
        if (Apps.changedSince(this, playersSeen)) { // before Continue watching is read below: Auto may pick another player now
            forgetPlayer();
            showPlayerName();
        }
        if (Apps.changedSince(this, appsSeen)) { // an app added, removed or updated while Home was away
            U.MAIN.removeCallbacks(quietAppsLoad);
            U.MAIN.postDelayed(quietAppsLoad, APPS_SETTLE_MS);
        }
        updateClock();
        updateEvening(false);
        Sleep.arm(this);
        updateSleepChip();
        if (wall != null) { wall.resume(); Glass.setSource(wall); Glass.start(); }
        restorePictures();
        updateAtmosphere();
        if (!hasStartedOnce) {
            hasStartedOnce = true;
            loadWeather();
            loadNuvio();
            loadTrending();
            loadLiveNow(false);
        } else {
            // Returning from a film or app: let the cached Home frame paint immediately, then stagger refreshes.
            U.MAIN.postDelayed(staggerNuvio, 240);
            U.MAIN.postDelayed(staggerTrend, 560);
            U.MAIN.postDelayed(staggerLiveWeather, 880);
        }
        spotArm(true); // back from a film or an app: a fresh countdown where the films change (1.9.0: the dock's apps too)
        U.MAIN.removeCallbacks(idleTick);
        U.MAIN.postDelayed(idleTick, 10000);
    }

    @Override protected void onResume() {
        super.onResume();
        CrashGuard.homeUp(this, true);
        HomeButtonService.noteHomeInFront(this, true);
        noteInput();
        updateAtmospherePause();
        songWatch(); // back in front (from Settings, or Android's Notification access page): the access as it is now (1.9.0)
        if (hasStartedOnce && nuvioAt > 0 && System.currentTimeMillis() - nuvioAt > 45000) {
            U.MAIN.removeCallbacks(staggerNuvio);
            U.MAIN.postDelayed(staggerNuvio, 240);
        }
        if (liveNowGone()) {
            // the playlist it came from was removed or replaced (Settings): don't show or play that channel
            liveNow = null;
            stopLivePreview();
            if ("svc:live".equals(heroKey)) { heroKey = null; showLiveHero(); } // also loads what's on now
            else loadLiveNow(true);
        } else if (hasStartedOnce && liveNowAt > 0 && (System.currentTimeMillis() - liveNowAt > 5 * 60_000L || (liveNow != null && !liveNow.isCurrent()))) {
            U.MAIN.removeCallbacks(staggerLiveWeather);
            U.MAIN.postDelayed(staggerLiveWeather, 600);
        }
        refreshUpdateBadge();
        Updater.check(this, false, (ok, hasNew, ver) -> {
            if (isDestroyed()) return;
            refreshUpdateBadge();
            if (hasNew) offerUpdateSoon(1500);
        });
        U.MAIN.removeCallbacks(whatsNewCheck);
        U.MAIN.postDelayed(whatsNewCheck, 1200); // after the first frames (and a profile picker that asks on a start)
        offerUpdateSoon(2500); // a version found earlier, not offered yet: after What's new had its turn
        if (shownProfileRev != Profiles.revision(this) || shownRestoreGen != Backup.restoreGeneration()) {
            // Switched in Settings (or restored from the phone) while Home was away: Settings already said so.
            handleProfileChange(false);
        } else {
            refreshProfileChip();
        }
        resumed = true;
        inFront = true;
        U.MAIN.post(ambientPick);
        spotArm(true); // in front again (Settings closed, say): a fresh countdown, not the one that waited behind it (1.9.0)
        hereDue = stoppedSinceFront; // back from an app, All apps or the TV's sleep; not from Settings, which doesn't stop Home
        stoppedSinceFront = false;
        hereInput = inputVersion;
        U.MAIN.removeCallbacks(hereYouAre);
        if (hereDue) U.MAIN.postDelayed(hereYouAre, Light.HERE_DELAY_MS); // "here you are" (1.9.1)
        NightDim.apply(this, reducedMotion); // still on after a film, a restart of Home or the TV, until the morning (1.9.1)
        if (settingsOver) { // back from Settings: Home's own things return
            settingsOver = false;
            U.MAIN.removeCallbacks(settingsDidntOpen);
            if (ambient) exitAmbient(true); // came up anyway (it can't any more): coming back is input
            else fadeUi(true);
        }
        if (wakeAt != 0) U.MAIN.post(wakePicker);
    }

    /** Home was stopped since it was last in front: the next onResume shows where you are (1.9.1). */
    private boolean stoppedSinceFront, hereDue;
    /** {@link #inputVersion} when Home came back: a button pressed since means you know where you are. */
    private int hereInput;

    /** "Here you are" (1.9.1): the light runs once on what has the highlight, and one soft ring grows out of it. */
    private final Runnable hereYouAre = this::showHere;

    private void showHere() {
        boolean due = hereDue;
        hereDue = false;
        if (!resumed || focusLight == null || inputVersion != hereInput) return;
        View f = getCurrentFocus();
        Float corner = f == null ? null : lightPlaces.get(f);
        if (Light.hereYouAre(due, introUp(), wakeAt != 0, sheetOpen(), ambient, reducedMotion, corner != null)) {
            focusLight.here(f, corner, lightColour(), reducedMotion);
        }
    }

    /**
     * The highlight came to (or left) a place with the light (1.9.1): it runs once around the ring, afresh; leaving
     * drops it. Also notes the place, for "here you are" and the dip.
     */
    private void lightFocus(View v, boolean has, float cornerPx) {
        lightPlaces.put(v, cornerPx);
        if (focusLight == null) return;
        if (has && movingPkg == null) focusLight.light(v, cornerPx, lightColour(), reducedMotion); // an app being moved has a ring of its own
        else if (focusLight.target() == v) focusLight.stop();
    }

    /** The place that dipped while OK was down, to come back up when it's let go. */
    private View dipped;

    /**
     * A press you can see (1.9.1): while OK is down, the place with the highlight (the dock, More info, the top bar)
     * dips a little, and comes back up when it's let go, or when Home loses the key. A dock tile's sheen flashes.
     * Nothing with Reduced motion.
     */
    private void pressDip(boolean down) {
        View v = down ? getCurrentFocus() : dipped;
        if (!down) dipped = null;
        if (v == null || !lightPlaces.containsKey(v)) return;
        if (down) {
            if (reducedMotion) return;
            dipped = v;
        }
        float to = Light.dip(cardZoom(v, v.isFocused()), down, reducedMotion);
        v.animate().scaleX(to).scaleY(to).setDuration(down ? Light.DIP_IN_MS : Light.DIP_OUT_MS)
                .setInterpolator(new DecelerateInterpolator()).start();
        View sheen = down ? v.findViewWithTag(CAP_TAG) : null;
        if (sheen != null) { // only a dock tile has one: back to full for a moment, inside the tile
            sheen.animate().cancel();
            sheen.setAlpha(1f);
            sheen.animate().alpha(0.40f).setDuration(Light.FLASH_MS).start();
        }
    }

    /**
     * The top bar's icons move a little, once, when their button gets the highlight, and back when it leaves (1.9.1,
     * from Gemini's drawing): the gear turns, Search and HDMI shift up. The profile picture, the sleep chip and an
     * uploaded Settings icon stay still.
     */
    private void iconMove(Icon icon, boolean has) {
        float turn = 0f, dx = 0f, dy = 0f, shift = V.dpf(Light.ICON_SHIFT);
        switch (icon.type()) {
            case Icon.GEAR: turn = has ? Light.GEAR_TURN : 0f; break;
            case Icon.SEARCH: dx = has ? -shift : 0f; dy = dx; break;
            case Icon.HDMI: dy = has ? -shift : 0f; break;
            default: return;
        }
        icon.animate().rotation(turn).translationX(dx).translationY(dy).setDuration(reducedMotion ? 0 : Light.ICON_MS)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    /**
     * Settings floats over Home as a glass panel. While it's open, Home's own clock, buttons, spotlight text and
     * shelves step back, so only the backdrop and atmosphere show around the panel, not a second, sharper copy of Home
     * peeking out at its edges (1.6.0-beta.4). They come back when Home is in front again.
     */
    private boolean settingsOver;
    /** Settings didn't open after all (Home was never left): Home's things come back. */
    private final Runnable settingsDidntOpen = this::settingsDidntOpen;

    private void settingsDidntOpen() {
        if (!resumed || !settingsOver) return;
        settingsOver = false;
        if (!ambient) fadeUi(true);
    }

    private void openSettings(Intent i) {
        settingsOver = true;
        fadeUi(false);
        U.MAIN.removeCallbacks(settingsDidntOpen);
        try {
            startActivity(i);
        } catch (Throwable t) {
            settingsOver = false;
            fadeUi(true);
            return;
        }
        U.MAIN.postDelayed(settingsDidntOpen, 1500);
    }

    /** Home's own layer (clock, buttons, spotlight text, dock, shelves) in or out; the backdrop stays. */
    private void fadeUi(boolean in) {
        if (ui == null) return;
        if (!in) Say.hush(this);
        ui.animate().cancel();
        if (reducedMotion) { ui.setAlpha(in ? 1f : 0f); return; }
        ui.animate().alpha(in ? 1f : 0f).setDuration(in ? 260 : 180).withLayer().start();
    }

    @Override protected void onPause() {
        super.onPause();
        CrashGuard.homeUp(this, false); // from here on only a fault in Home's own code counts as Home's
        resumed = false;
        inFront = false;
        leftFrontAt = SystemClock.uptimeMillis();
        okHeld = false; // its release goes to whatever is in front now (1.9.0)
        pressDip(false);
        U.MAIN.removeCallbacks(hereYouAre);
        U.MAIN.removeCallbacks(wakePicker);
        U.MAIN.removeCallbacks(updateOffer);
        HomeButtonService.noteHomeInFront(this, false);
        stopLivePreview();
        stopDockMove(); // leaving Home ends moving an app
        Streaming.dropOpening(); // a film still being looked up doesn't open over what's in front now (1.9.2)
        if (searchSheet != null) {
            searchSheet.stopVoiceListening();
            searchSheet.phoneStop(); // the page on your phone only answers while Search is in front: Settings doesn't stop Home (1.9.2)
        }
    }

    @Override protected void onStop() {
        super.onStop();
        CrashGuard.homeUp(this, false); // a newer copy of Home already up stays up
        started = false;
        stoppedSinceFront = true; // "here you are" when Home is in front again (1.9.1)
        if (focusLight != null) focusLight.stop();
        songWatch(); // lets go of the music while Home is away (1.9.0)
        if (vpn != null) vpn.stop();
        if (wall != null) wall.pause();
        if (atmosphere != null) atmosphere.setPaused(true, false);
        stopLivePreview();
        U.MAIN.removeCallbacks(idleTick);
        U.MAIN.removeCallbacks(resumeWall);
        disarmTrend();
        dropColumnWait();
        U.MAIN.removeCallbacks(ambientShiftTick);
        U.MAIN.removeCallbacks(staggerNuvio);
        U.MAIN.removeCallbacks(staggerTrend);
        U.MAIN.removeCallbacks(staggerLiveWeather);
        Glass.stop();
        unregisterReceivers();
        if (ambient) exitAmbient(false);
        dropIntro(); // the TV went to sleep (or another app came up) with the welcome still up
        if (whatsNew != null) whatsNew.takenOver(); // the same (1.9.1)
    }

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        letGo(Away.onTrim(level, started, Screens.shown(), U.lowRam(this)));
    }

    /** A moment after the last of Vesper's screens left the TV (a film is playing, or the screensaver is on). */
    private final Runnable awayCheck = () -> {
        if (started || isDestroyed() || Screens.shown() > 0) return;
        letGo(Away.whenHidden(U.lowRam(this)));
    };

    /** Told by Screens when the last of Vesper's screens leaves: a quick trip to an app and back keeps everything. */
    private final Runnable noneShown = () -> {
        U.MAIN.removeCallbacks(awayCheck);
        U.MAIN.postDelayed(awayCheck, Away.HIDDEN_MS);
    };

    /** Hands back pictures as {@link Away} says; Home loads them again when it's back (from the TV's storage). */
    private void letGo(int what) {
        if (what == Away.TRIM_HALF) Img.trimHalf();
        if (what == Away.CACHE || what == Away.ALL) Img.clear();
        if (what == Away.ALL && !started) releasePictures();
    }

    private void releasePictures() {
        if (picturesReleased) return;
        picturesReleased = true;
        pictureGen++;
        if (wall != null) wall.release();
        wallTitle = null;
        Finish.release(); // Crystal draws with the same picture
        wpActive = false;
        wpAsked = false;
        artComing = false; // asked for again when Home is back
        wpToken++; // a wallpaper still loading isn't put up behind the film
        liveWallBitmap = null; // drawn again when Live TV has focus
        for (ImageView iv : cardArt.keySet()) iv.setImageDrawable(null);
        if (heroLogo != null) heroLogo.setImageDrawable(null); // the title's logo: heroLogoUrl brings it back
        Img.cancel(this); // pictures still on their way: restorePictures asks again
        Img.clear();
        android.util.Log.i("VesperHome", "Out of sight: pictures handed back");
        // Their memory goes back at the next garbage collection, which a Home sitting idle behind a film may not
        // have for a long time: ask for one now, off the main thread.
        U.IO.execute(() -> Runtime.getRuntime().gc());
    }

    /** True while Home is out of sight with its pictures let go: nothing is loaded for the screen until it's back. */
    private boolean picturesAway() {
        return picturesReleased && !started;
    }

    /** Puts the spotlight title's logo up in place of its name, and remembers it for {@link #restorePictures}. */
    private void showHeroLogo(String url, int w, Bitmap bm) {
        if (GuideActivity.darkLogo(bm)) return; // a black one can't be read on Home: the name stays (1.9.2)
        heroLogoUrl = url;
        heroLogoW = w;
        if (picturesAway()) return; // restorePictures puts it up when Home is back
        heroLogo.setImageBitmap(bm);
        heroLogo.setVisibility(View.VISIBLE);
        heroTitle.setVisibility(View.GONE);
    }

    private void restorePictures() {
        if (!picturesReleased) return;
        picturesReleased = false;
        android.util.Log.i("VesperHome", "Back on the TV: pictures loaded again");
        for (Map.Entry<ImageView, Object[]> e : new ArrayList<>(cardArt.entrySet())) {
            ImageView iv = e.getKey();
            // cards dropped from their row since then are gone; refilled ones already loaded their own
            if (iv == null || !iv.isAttachedToWindow() || iv.getDrawable() != null) continue;
            loadArt(iv, (String) e.getValue()[0], (Integer) e.getValue()[1], (String) e.getValue()[2]);
        }
        if (heroLogo != null && heroLogo.getDrawable() == null && heroLogoUrl != null) {
            // the title's logo (also one that arrived while Home was away)
            final int token = heroToken, w = heroLogoW;
            final String url = heroLogoUrl;
            Img.load(this, url, w, Img.Lane.HERO, this, null, bm -> {
                if (token != heroToken || !url.equals(heroLogoUrl) || heroLogo.getDrawable() != null || picturesAway()) return;
                if (bm != null) {
                    showHeroLogo(url, w, bm);
                } else { // gone from the cache and no network: the title's name instead
                    heroLogo.setVisibility(View.GONE);
                    heroTitle.setVisibility(View.VISIBLE);
                }
            });
        }
        if (wall == null || wall.hasImage()) return;
        if (wallpaperMode()) {
            showWallpaper(false);
        } else if ("svc:live".equals(heroKey)) {
            showLiveBackdrop();
        } else if (lastArt != null) {
            final int token = heroToken;
            final Nuvio.Item title = lastArtTitle;
            artComing = true;
            Img.load(this, lastArt, WALL_W, Img.Lane.HERO, this, backdropSlot, bm -> { // a newer one replaces it, as everywhere
                if (token == heroToken) artComing = false; // here, or not to be had
                if (token == heroToken && bm != null && wall != null && !wall.hasImage() && !picturesAway()) showOnWall(bm, 0, title);
            });
        }
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        CrashGuard.homeUp(this, false); // a copy that's gone is never left marked (the guard keeps no closed Home)
        unwatchInputs();
        if (heldBack) return; // nothing was set up, and nothing of Home may run while it's held back
        Screens.clearOnNoneShown(noneShown);
        Img.cancel(this);
        U.MAIN.removeCallbacks(awayCheck);
        U.MAIN.removeCallbacks(wakePicker);
        dropIntro();
        if (screenOnReg) {
            screenOnReg = false;
            try { unregisterReceiver(screenOnRx); } catch (Throwable ignored) {}
        }
        if (searchSheet != null) {
            searchSheet.destroyVoice();
            searchSheet.phoneStop();
        }
        if (Glass.wall() == wall) Glass.setSource(null); // the glass keeps no Home that's gone (and its pictures)
        U.MAIN.removeCallbacks(restoreReload);
        U.MAIN.removeCallbacks(quietAppsLoad);
        U.MAIN.removeCallbacks(nextBackdrop);
        if (prefs != null) prefs.unregisterOnSharedPreferenceChangeListener(this); // null for a stray copy
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        boolean wakeAsk = intent != null && intent.getBooleanExtra(EXTRA_WAKE_PICKER, false);
        // Home pressed on the welcome lifts it (the remote's Home never reaches its window). Not the helper's wake
        // intent: that's the same TV start, and the welcome asks who's watching when it lifts.
        if (!wakeAsk && introUp()) intro.skip();
        applyIntentExtras(intent);
        // Home pressed while "Who's watching?" is open closes it (keeps the profile), like the other sheets.
        // Not on the wake intent itself: that's the one asking.
        if (!wakeAsk && profileOverlay != null && profileOverlay.isOpen()) profileOverlay.dismiss();
        if (!wakeAsk && whatsNew != null) whatsNew.homeButton(); // an answer; the helper's wake intent isn't one
        if (whatsNew != null) whatsNew.takenOver();
        if (glassMenu != null && glassMenu.isOpen()) glassMenu.dismiss(false);
        Streaming.dropOpening();
        // before Details has faded out: a film tapped on your phone just then would open it again, over Home (1.9.2)
        if (searchSheet != null) searchSheet.phoneStop();
        searchUnderDetails = false;
        if (searchSheet != null && searchSheet.isOpen()) searchSheet.dismiss();
        if (detailsSheet != null && detailsSheet.isOpen()) detailsSheet.dismiss();
        if (ambient) exitAmbient(true);
        if (cinemaDock && shelvesOpen) setShelvesOpen(false, false);
        focusDefault();
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_VOICE && res == RESULT_OK && data != null) {
            java.util.ArrayList<String> matches = data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
            if (matches != null && !matches.isEmpty() && searchSheet != null) {
                searchSheet.setVoiceQuery(matches.get(0));
            }
        }
    }

    @Override public void onBackPressed() {
        Streaming.dropOpening(); // Back while a film is looked up: it stays here (1.9.2)
        if (whatsNew != null && whatsNew.handleBack()) return;
        if (profileOverlay != null && profileOverlay.handleBack()) return;
        if (glassMenu != null && glassMenu.handleBack()) return;
        // Details opens on top of Search (a result, a person), so it closes first and Search stays with its results.
        if (detailsSheet != null && detailsSheet.handleBack()) return;
        if (searchSheet != null && searchSheet.handleBack()) return;
        if (ambient) { exitAmbient(true); return; }
        if (cinemaDock && shelvesOpen) { setShelvesOpen(false, true); return; }
        View f = getCurrentFocus();
        if (f != null && f != startingPoint()) focusDefault();
        else if (prefs.getInt(U.P_AMBIENT_MIN, 0) > 0) enterAmbient();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        noteInput();
        // The button that skipped the welcome, still held after it has gone: its repeats and release aren't Home's
        if (introKeys.swallow(e.getAction(), e.getKeyCode(), e.getDeviceId(), e.getDownTime())) return true;
        // A key before the welcome's own window has the focus reaches Home: it's the welcome's all the same (it skips
        // it, and moves or opens nothing behind it; RC5-RC6 review). Volume and mute go on.
        if (introUp() && introKeys.take(e.getAction(), e.getKeyCode(), e.getDeviceId(), e.getDownTime())) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) intro.skip();
            return true;
        }
        boolean wasHeld = okHeld;
        okHeld = okHeldAfter(okHeld, e.getAction(), e.getKeyCode()); // past the welcome's own: the Spotlight holds a change while OK is down (1.9.0)
        // a press you can see (1.9.1); not behind Ambient, nor when OK puts down an app being moved
        if (okHeld != wasHeld) pressDip(okHeld && !ambient && movingPkg == null);
        // A repeat of the Up/Down that's waiting for its rows' layout: that press moves once, when they're laid out
        // (Codex's beta.6 review, F2: each repeat started the wait over, so a held key could stall). Its release, a
        // new press, focus moving and Home stopping still end the wait as before.
        if (columnWait != null && e.getAction() == KeyEvent.ACTION_DOWN
                && Glide.sameHeldPress(e.getRepeatCount(), e.getKeyCode(), e.getDownTime(), columnWaitCode, columnWaitDownTime)) return true;
        if (e.getAction() == KeyEvent.ACTION_DOWN) { firstKeyDone = true; inputVersion++; dropColumnWait(); }
        if (atmosphere != null && e.getAction() == KeyEvent.ACTION_DOWN) {
            int k = e.getKeyCode();
            if (k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN
                    || k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT) atmosphere.rest(); // rows scroll
        }
        if (ambient) {
            int press = Ambient.press(e.getAction(), e.getKeyCode(), e.getRepeatCount());
            // Volume, and the music buttons (1.9.0): on to Android, which hands them to the music app; Ambient stays
            if (press == Ambient.GOES_ON) return super.dispatchKeyEvent(e);
            if (press != Ambient.EATEN) {
                // OK opens the title on screen (1.7.1); any other button only brings Home back
                final Nuvio.Item open = press == Ambient.OPENS ? wallTitle : null;
                exitAmbient(true);
                swallowUp = true;
                if (open != null) openFromAmbient(open);
            }
            return true;
        }
        // The button that ended Ambient, still held: its repeats aren't Home's, nor the page's it opened
        if (swallowUp && e.getAction() == KeyEvent.ACTION_DOWN) {
            if (e.getRepeatCount() > 0) return true;
            swallowUp = false; // a new press: that button's release never came here
        }
        if (U.isNetflixButton(e)) return true; // see U.isNetflixButton
        if (e.getAction() == KeyEvent.ACTION_DOWN && isDpad(e.getKeyCode())) {
            long now = android.os.SystemClock.uptimeMillis();
            lastDpadRun = Glide.repeating(e.getRepeatCount(), lastDpadAt == 0 ? -1 : now - lastDpadAt);
            lastDpadAt = now;
        }
        if (swallowUp && e.getAction() == KeyEvent.ACTION_UP) { swallowUp = false; return true; }
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            if (wall != null) wall.pause();
            U.MAIN.removeCallbacks(resumeWall);
            U.MAIN.postDelayed(resumeWall, 1500);
        }
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            if (sheetOpen()) return super.dispatchKeyEvent(e);
            int code = e.getKeyCode();
            if (isDpad(code)) navigated = true;
            View f = getCurrentFocus();
            if (f != null && f == focusPark && !shelvesOpen) {
                // Only between a shelf's refill and the card taking focus back, so practically never: Home's starting
                // point rather than whatever lies nearest the screen's corner
                View d = startingPoint();
                if (d == null || !takeFocus(d)) focusPark.setFocusable(false);
                return true;
            }
            if (movingPkg != null && dockMoveKey(code, f)) return true;
            // The pill at the top left (1.9.1): Left at the bar's left end reaches it; Left and Up stay on it
            if (songCap != null && f != null && (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT
                    || code == KeyEvent.KEYCODE_DPAD_UP)) {
                int to = TopPill.key(code == KeyEvent.KEYCODE_DPAD_LEFT, code == KeyEvent.KEYCODE_DPAD_RIGHT,
                        code == KeyEvent.KEYCODE_DPAD_UP, f == songCap, f == sleepChip, f == barFirst(), sleepShown());
                if (to != TopPill.AS_BEFORE) {
                    pillKey(to);
                    return true;
                }
            }
            // A shelf ends at its first and last card. Left/Right there used to leak out of the row (Right on the
            // last For you card landed on the Settings gear); now focus stays and the card nudges.
            if ((code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) && isShelfCard(f)) {
                boolean right = code == KeyEvent.KEYCODE_DPAD_RIGHT;
                if (f == rowEnd((ViewGroup) f.getParent(), !right)) {
                    nudge(f, right);
                    return true;
                }
            }
            // Deterministic Top-Bar <-> Spotlight / Shelves D-pad routing
            if (code == KeyEvent.KEYCODE_DPAD_DOWN && f != null && topBarBtns.contains(f)) {
                if (cinemaDock && shelvesOpen) {
                    View target = firstShelfItem();
                    if (target != null) { target.requestFocus(); return true; }
                } else if (spotReady()) {
                    spotRow.setVisibility(View.VISIBLE);
                    spotBtn.requestFocus();
                    return true;
                }
            }
            // Up from More info: the clock right above it (24 Dec; it was Search, now to the right of the clock)
            if (code == KeyEvent.KEYCODE_DPAD_UP && f == spotBtn && searchBtn != null) {
                takePill();
                if (songCap == null || !songCap.hasFocus()) searchBtn.requestFocus();
                return true;
            }
            if (cinemaDock) {
                if (!shelvesOpen) {
                    if (code == KeyEvent.KEYCODE_DPAD_DOWN && f == spotBtn && dockRow != null && dockRow.getChildCount() > 0) {
                        dockRow.getChildAt(0).requestFocus();
                        return true;
                    }
                    if (f != null && f.getParent() == dockRow) {
                        // The dock ends at its first and last tile: Left/Right there would leak up to More info or Search.
                        if ((code == KeyEvent.KEYCODE_DPAD_LEFT && f == dockEnd(true))
                                || (code == KeyEvent.KEYCODE_DPAD_RIGHT && f == dockEnd(false))) {
                            nudge(f, code == KeyEvent.KEYCODE_DPAD_RIGHT);
                            return true;
                        }
                        if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
                            setShelvesOpen(true, true);
                            return true;
                        }
                        if (code == KeyEvent.KEYCODE_DPAD_UP && spotReady()) {
                            spotRow.setVisibility(View.VISIBLE);
                            spotBtn.requestFocus();
                            return true;
                        }
                    }
                } else if (allShelves ? stackKey(code, f) : shelfKey(code, f)) {
                    return true;
                }
            } else if (code == KeyEvent.KEYCODE_DPAD_UP && spotReady()) {
                List<LinearLayout> shelves = visibleShelves();
                LinearLayout topRow = prefs.getBoolean(U.P_APPS_FIRST, true) ? appsRow : svcRow;
                LinearLayout first = !shelves.isEmpty() && shelves.get(0) != svcRow ? shelves.get(0) : topRow;
                if (f != null && f.getParent() == first) {
                    spotRow.setVisibility(View.VISIBLE);
                    spotBtn.requestFocus();
                    return true;
                }
            }
            if ((code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN) && isShelfCard(f)) {
                columnWaitCode = code; // the press a wait for the layout belongs to
                columnWaitDownTime = e.getDownTime();
                if (moveByColumn(f, code == KeyEvent.KEYCODE_DPAD_DOWN, 0)) return true;
            }
        }
        return super.dispatchKeyEvent(e);
    }

    private static boolean isDpad(int k) {
        return k == KeyEvent.KEYCODE_DPAD_UP || k == KeyEvent.KEYCODE_DPAD_DOWN
                || k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT;
    }

    /**
     * Up or Down from a shelf card: to the row above or below on screen, onto the card under this one (by where its
     * middle is), not wherever Android's search lands after a row has scrolled. False when there's no such row
     * (the usual routes, to the spotlight or the dock, take over). {@code waited}: frames this move has already
     * waited for a layout ({@link #waitForColumn}); a key starts at 0.
     */
    private boolean moveByColumn(final View f, final boolean down, int waited) {
        List<LinearLayout> rows = new ArrayList<>();
        for (LinearLayout r : cardRows()) if (r.getChildCount() > 0 && r.isShown()) rows.add(r);
        int current = rows.indexOf((LinearLayout) f.getParent());
        if (current < 0) return false;
        int[] tops = new int[rows.size()];
        for (int i = 0; i < rows.size(); i++) {
            rows.get(i).getLocationInWindow(locA);
            tops[i] = locA[1];
        }
        // all the dock's shelves at once: in their own order, as a row that's just coming on screen has no place yet (1.9.2)
        int next = !allShelves ? Glide.nextRow(tops, current, down) : down ? current + 1 : current - 1;
        if (next < 0 || next >= rows.size()) return false;
        LinearLayout row = rows.get(next);
        List<View> cards = new ArrayList<>();
        for (int i = 0; i < row.getChildCount(); i++) {
            View c = row.getChildAt(i);
            if (c.isFocusable() && c.getVisibility() == View.VISIBLE) cards.add(c);
        }
        if (cards.isEmpty()) return false;
        LinearLayout from = rows.get(current);
        if (waited < Glide.LAYOUT_WAITS
                && Glide.awaitLayout(from.isLayoutRequested() || row.isLayoutRequested(), f.getWidth(), widthsOf(cards))) {
            // A row was just refilled and isn't laid out yet: its new cards sit 0 wide at the row's start, so the card
            // you're on (Codex's beta.4 review) or the ones under it (beta.3) would count as the first column.
            waitForColumn(f, down, waited + 1);
            return true;
        }
        int[] lefts = new int[cards.size()], rights = new int[cards.size()];
        for (int i = 0; i < cards.size(); i++) {
            View c = cards.get(i);
            c.getLocationInWindow(locA);
            // where the card sits, without its own zoom
            lefts[i] = Math.round(locA[0] + (c.getScaleX() - 1f) * c.getPivotX());
            rights[i] = lefts[i] + c.getWidth();
        }
        f.getLocationInWindow(locB);
        int centre = Glide.centreOf(locB[0], f.getWidth(), f.getScaleX());
        int pick = Glide.column(lefts, rights, centre);
        int fromLeft = Math.round(locB[0] + (f.getScaleX() - 1f) * f.getPivotX()); // without its zoom, as the cards above
        int under = Glide.firstUnder(lefts, rights, fromLeft, fromLeft + f.getWidth()); // GitHub #14
        if (under >= 0) pick = under;
        return pick >= 0 && cards.get(pick).requestFocus();
    }

    /** An Up/Down waiting for its rows' layout ({@link #waitForColumn}): one at a time. */
    private ViewTreeObserver.OnPreDrawListener columnWait;
    private ViewTreeObserver columnWaitTree;
    /** The key and press (its down time) the waiting move came from: its repeats wait with it ({@link Glide#sameHeldPress}). */
    private int columnWaitCode;
    private long columnWaitDownTime;

    /**
     * Makes the move just before the next frame is drawn: by then the layout has run and the row's scroll is back
     * (a posted retry could still run before the layout, Codex's beta.4 review). It goes only if no other key came
     * first and the card still has the focus on a Home in front; a newer key or Home stopping drops it.
     */
    private void waitForColumn(final View f, final boolean down, final int waited) {
        dropColumnWait();
        final int at = inputVersion;
        final ViewTreeObserver tree = f.getViewTreeObserver();
        if (!tree.isAlive()) return;
        columnWait = new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                dropColumnWait();
                if (inputVersion == at && started && f.isAttachedToWindow() && f.isFocused()) moveByColumn(f, down, waited);
                return true;
            }
        };
        columnWaitTree = tree;
        tree.addOnPreDrawListener(columnWait);
        f.invalidate(); // a frame to wait for, even if nothing else asked for one
    }

    private void dropColumnWait() {
        if (columnWait != null && columnWaitTree != null && columnWaitTree.isAlive()) columnWaitTree.removeOnPreDrawListener(columnWait);
        columnWait = null;
        columnWaitTree = null;
    }

    private static int[] widthsOf(List<View> cards) {
        int[] w = new int[cards.size()];
        for (int i = 0; i < w.length; i++) w[i] = cards.get(i).getWidth();
        return w;
    }

    @Override public void onSharedPreferenceChanged(SharedPreferences p, String key) {
        if (Profiles.isSwapping()) return;
        // A restore from the phone changes nearly every key at once, and Android hands them to Home one by one
        // afterwards. The first one queues a single full reload; the rest wait for it instead of each rebuilding
        // a part of Home.
        if (restoreReloadQueued) return;
        if (shownRestoreGen != Backup.restoreGeneration()) {
            restoreReloadQueued = true;
            U.MAIN.post(restoreReload);
            return;
        }
        // pin_ flags only mirror the saved dock order (U.P_DOCK_ORDER redraws the dock once).
        if (key == null || key.startsWith("last_") || key.startsWith("count_") || key.startsWith("pin_")) return;
        if (U.P_PROFILE_REV.equals(key)) {
            handleProfileChange(true);
            return;
        }
        if (U.P_CW_OWNERS.equals(key)) {
            nuvioSig = null;
            loadNuvio();
            return;
        }
        if ("edge".equals(key) || V.P_SIZE.equals(key) || Finish.P_KIND.equals(key) || "theme".equals(key) || "art_colours".equals(key)
                || U.P_ONE_SHELF.equals(key) || U.P_LIST_SHELVES.equals(key)
                || U.P_APPS_FIRST.equals(key) || U.P_CINEMA_DOCK.equals(key) || U.P_HDMI_BUTTON.equals(key)) {
            V.loadTheme(this);
            build(true);
            if (started) startBackground();
            fillRows();
        } else if (U.P_DOCK_SHAPE.equals(key)) {
            fillDock(); // chosen in Settings, over Home (1.9.2)
        } else if (U.P_SONG_TOP.equals(key)) {
            songWatch(); // chosen in Settings, over Home (1.9.0)
        } else if (U.P_BRIGHT_SVC.equals(key)) {
            setShadeLevel(1f);
        } else if ("weather".equals(key) || U.P_WX_REV.equals(key)) {
            weatherAt = 0;
            weatherOkAt = 0;
            weatherFails = 0;
            if (weatherInFlight) weatherReloadQueued = true;
            else loadWeather();
        } else if (U.P_TEMP_F.equals(key)) {
            if (prefs.getBoolean("weather", true) && prefs.contains("wx_temp")) {
                showWeather(prefs.getInt("wx_code", 0), prefs.getBoolean("wx_day", true), prefs.getInt("wx_temp", 0));
            }
        } else if (U.P_ATMOSPHERE.equals(key)) {
            updateAtmosphere();
        } else if (U.P_POSTER_LABELS.equals(key)) {
            fillWatchlist();
            if (wlRow != null) V.unclip(wlRow);
        } else if (U.P_HERO_SECS.equals(key)) {
            spotArm(true); // a new speed starts a new countdown
        } else if ("evening".equals(key)) {
            updateEvening(true);
        } else if (Sleep.P_AT.equals(key)) {
            updateSleepChip();
        } else if (U.P_CLOCK_24H.equals(key)) {
            updateClock();
            updateSleepChip();
        } else if (U.P_CLOCK_DATE.equals(key)) {
            updateClock(); // the date in the pill, or not (1.9.1)
        } else if (U.P_TMDB_LANG.equals(key) || U.P_TMDB_REGION.equals(key) || U.P_TMDB_REGION2.equals(key)
                || (Weather.P_CC.equals(key) && prefs.getString(U.P_TMDB_REGION, "").isEmpty())) {
            // The weather location's country changes what "Auto" region means.
            Streaming.clearMemCache();
            trendLogos.clear();
            trendIdx = 0;
            trendBatch = -1;
            trendFailAt = 0;
            if (trendInFlight) trendReloadQueued = true;
            else loadTrending();
            if (U.P_TMDB_LANG.equals(key)) loadForYou();
            fillRows();
        } else if (U.P_FY_ON.equals(key)) {
            if (!prefs.getBoolean(U.P_FY_ON, true)) {
                fyItems.clear();
                fyPending = null;
                fyKeys = null;
                fillWatchlist();
                if (wlRow != null) V.unclip(wlRow);
            } else {
                loadForYou();
            }
        } else if (U.P_FY_HIDDEN.equals(key)) {
            loadForYou();
        } else if (U.P_PLAYER_PKG.equals(key)) {
            U.clearNuvioCache();
            showPlayerName();
            openedChanged();
        } else if (Opened.PREF_KEY.equals(key) || U.P_OPENED.equals(key)) {
            openedChanged();
        } else if (U.P_CW_HIDDEN.equals(key)) {
            nuvioSig = null;
            loadNuvio();
        } else if (U.P_SPOT_REFRESH.equals(key)) {
            trendFailAt = 0;
            U.MAIN.removeCallbacks(staggerTrend);
            U.MAIN.postDelayed(staggerTrend, 800);
        } else if (U.P_SPOT_TYPE.equals(key) || U.P_SPOT_MIN_RATING.equals(key) || U.P_SPOT_MIX_FY.equals(key)) {
            trendIdx = 0;
            trendBatch = -1;
            trendFailAt = 0;
            if (trendInFlight) trendReloadQueued = true;
            else loadTrending();
        } else if (U.P_SPOT_SOURCE.equals(key)) {
            trendIdx = 0;
            trendBatch = -1;
            trendFailAt = 0;
            spotOwn = false;
            spotList = null;
            if (SpotSource.isAddonList(SpotSource.of(prefs))) loadAddonShelf(); // the titles up now stay until it's read
            else loadTrending();
        } else if (U.P_FILL_OFF.equals(key)) {
            loadNuvio(); // apps turned on or off under Apps that fill in (1.7.0): Continue watching follows
        } else if (U.P_HERO_FILL.equals(key) || "tmdb_key".equals(key) || U.P_NUVIO_PKG.equals(key)) {
            if (U.P_NUVIO_PKG.equals(key)) { U.clearNuvioCache(); showPlayerName(); }
            trendBatch = -1;
            trendFailAt = 0;
            loadNuvio();
            if (trendInFlight) trendReloadQueued = true;
            else loadTrending();
            if ("tmdb_key".equals(key)) {
                Streaming.clearMemCache(); // a service page asked without a key (or with the old one) is asked again
                loadForYou();
            }
            fillRows();
        } else if (Watchlist.PREF_KEY.equals(key)) {
            fillWatchlist();
            if (wlRow != null) V.unclip(wlRow);
            loadForYou();
            ownListChanged();
        } else if (U.P_DOCK_ORDER.equals(key)) {
            if (cinemaDock) fillApps(); // the dock keeps its own focus
            else refillKeepingFocus(appsRow, this::fillApps);
            // Pinned from an app Home hasn't read yet (All apps knew it): read the apps again, on boxes whose change
            // record never says an app came (Codex's beta.6 review, F4). Only for an app that's really installed.
            if (Apps.namesUnknown(prefs.getString(U.P_DOCK_ORDER, null), appPkgs(), this::installed)) {
                forgetPlayer();
                U.MAIN.removeCallbacks(quietAppsLoad);
                U.MAIN.postDelayed(quietAppsLoad, APPS_SETTLE_MS);
            }
        } else if (Wallpapers.P_MODE.equals(key) || Wallpapers.P_REV.equals(key)) {
            wallpapersChanged();
        } else if (Addons.P_SHELF.equals(key) || Addons.P_REV.equals(key)) {
            loadAddonShelf(); // lists picked or dropped in Settings, or an add-on added, reloaded or removed
        } else if (Folders.P_FILE.equals(key)) {
            loadCollections(); // a file added or taken away on the phone page (1.9.2)
        } else if (U.P_LIVE_HOME.equals(key)) {
            liveHomeChanged();
        } else if (U.P_LIVE_OPENS.equals(key)) {
            liveOpensChanged();
        } else if (U.P_ICON_REV.equals(key)) {
            loadApps();
            refreshSettingsButtonIcon();
        } else if (key.startsWith("cat_") || key.startsWith("hide_")) {
            loadApps();
        } else if (key.startsWith("svc_hide_") || key.startsWith("svc_pin_") || U.P_SERVICES.equals(key)) {
            refillKeepingFocus(svcRow, () -> {
                fillServices();
                V.unclip(svcRow);
            });
        } else if (U.P_REDUCED_MOTION.equals(key)) {
            applyReducedMotion();
        }
    }

    private void applyIntentExtras(Intent i) {
        if (i == null) return;
        // Secrets and setup values are handled only by the DUMP-protected ConfigReceiver.
        if (i.getBooleanExtra(EXTRA_ALL_APPS, false)) {
            i.removeExtra(EXTRA_ALL_APPS); // once: not again when Home is recreated with this intent
            startActivity(new Intent(this, AllAppsActivity.class));
        }
        if (i.getBooleanExtra(EXTRA_WAKE_PICKER, false)) {
            i.removeExtra(EXTRA_WAKE_PICKER);
            wakeAt = introAt = Math.max(1L, SystemClock.elapsedRealtime()); // shown from onResume, which follows
        }
    }

    private void askPermissions() {
        List<String> need = new ArrayList<>();
        for (String p : new String[] {Manifest.permission.READ_EXTERNAL_STORAGE,
                "com.android.providers.tv.permission.READ_EPG_DATA", "android.permission.READ_TV_LISTINGS"}) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) need.add(p);
        }
        if (!need.isEmpty()) try { requestPermissions(need.toArray(new String[0]), 7); } catch (Throwable ignored) {}
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code == REQ_MIC_PERM) {
            if (results != null && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
                startVoiceSearch();
            } else {
                Say.show(this, Tr.s(R.string.hm_mic_needed), Toast.LENGTH_LONG);
            }
            return;
        }
        loadNuvio();
    }

    // ================================================================== build

    private void build() { build(false); }

    /**
     * Builds Home. restyle: a theme or layout setting changed. Then the backdrop (artwork, shade and weather
     * layer) stays as it is and the hero keeps its title, so the change shows no empty frame and no greeting.
     */
    private void build(boolean restyle) {
        U.initScreen(this); // the interface size may have changed
        V.init(this);
        EDGE = V.edge(this);
        stopLivePreview();
        final boolean keep = restyle && !ambient && wall != null && wall.hasImage()
                && shade != null && heroScrim != null && topScrim != null && atmosphere != null;
        final HeroState replay = keep ? lastHero : null;
        // A rebuild (another profile, a restore, a setting changed from the phone) ends What's new (1.9.1), first of
        // all: the highlight goes back to where it was, so the new Home finds it there. Not answered yet: offered again.
        if (whatsNew != null) whatsNew.takenOver();
        whatsNew = null;
        if (!whatsNewChecked) {
            U.MAIN.removeCallbacks(whatsNewCheck);
            U.MAIN.postDelayed(whatsNewCheck, 1200);
        }
        // Settings is opened from the gear: after a restyle, focus goes back to the same top-bar button
        // (not to More info, which would start the spotlight turning behind the Settings panel).
        final int barFocus = restyle ? topBarBtns.indexOf(getCurrentFocus()) : -1;
        if (keep) {
            for (int i = root.getChildCount() - 1; i >= 0; i--) {
                View c = root.getChildAt(i);
                if (c != wall && c != shade && c != heroScrim && c != topScrim && c != atmosphere) root.removeViewAt(i);
            }
        } else {
            root.removeAllViews();
            root.setBackgroundColor(V.BG);
            wall = null;
            liveSetRaw = null; // no picture yet: the theme's colour, as everywhere on Home
            wallTitle = null;
            shadeLevel = 1f;
            tone = Tone.NONE;
        }
        heroKey = null;
        displayedHeroKey = null;
        displayedTrendItem = null;
        ambient = false;
        ambientArtToken++;
        ambientPictures.stop(); // a rebuild ends Ambient: a film's picture on its way, or standing in for a late one, too (1.9.0)
        ambientArtShown = false;
        U.MAIN.removeCallbacks(ambientArtTick);
        U.MAIN.removeCallbacks(ambientShiftTick);
        V.artAccent = null;

        if (!keep) {
            wall = new HeroWall(this);
            wall.setDriftMs(24000);
            root.addView(wall, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        }
        Glass.setSource(wall);
        if (!keep) wpActive = false;
        // a new backdrop, or a profile switch to one who picked their wallpapers
        if (wallpaperMode() && !wpActive) showWallpaper(false);
        liveVideo = null;
        livePlaying = false;
        evening = eveningNow();
        wall.setTone(evening ? 1f : 0f);
        reducedMotion = prefs.getBoolean(U.P_REDUCED_MOTION, false);
        wall.setDriftOff(reducedMotion);

        if (!keep) {
            shade = new Shade(this);
            root.addView(shade, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
            shade.set(V.BG, null);

            // Localized soft scrim behind hero text when brighter service backdrops are active
            // (baked with soft top and right edges: a plain gradient box drew straight lines across bright art)
            ImageView scrim = new ImageView(this);
            scrim.setScaleType(ImageView.ScaleType.FIT_XY);
            scrim.setImageBitmap(Bitmap.createBitmap(Tone.scrimPixels(Tone.SCRIM_PX_W, Tone.SCRIM_PX_H, 0x0A0C10),
                    Tone.SCRIM_PX_W, Tone.SCRIM_PX_H, Bitmap.Config.ARGB_8888));
            heroScrim = scrim;
            heroScrim.setAlpha(0f);
            root.addView(heroScrim, U.flp(V.dp(Tone.SCRIM_W_DP), V.dp(Tone.SCRIM_H_DP), Gravity.BOTTOM | Gravity.START));
            // ... and behind the clock and buttons when the top of the picture is bright (snow, a white sky)
            topScrim = new View(this);
            topScrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[] {0x8C0A0C10, 0x400A0C10, 0x000A0C10}));
            topScrim.setAlpha(0f);
            root.addView(topScrim, U.flp(U.MATCH, V.dp(130), Gravity.TOP));

            // 30fps Canvas ambient weather & seasonal Atmosphere layer (behind UI pills & text)
            atmosphere = new AtmosphereView(this);
            atmosphere.setLowRam(U.lowRam(this));
            root.addView(atmosphere, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        }

        if (keep) { // kept from before: they follow a new interface size too
            heroScrim.setLayoutParams(U.flp(V.dp(Tone.SCRIM_W_DP), V.dp(Tone.SCRIM_H_DP), Gravity.BOTTOM | Gravity.START));
            topScrim.setLayoutParams(U.flp(U.MATCH, V.dp(130), Gravity.TOP));
        }

        ui = new FrameLayout(this);
        if (settingsOver) ui.setAlpha(0f); // rebuilt behind Settings (a theme or layout change): stays out of its way
        root.addView(ui, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        // Clear over the top half, then darkening under the hero and shelves so their text stays readable.
        shelvesScrim = new View(this);
        // From the title's height down: a long title ends past the left shade, and reads on a white picture too (3:1)
        shelvesScrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0x0006080C, 0x0006080C, 0x0006080C, 0x6E06080C, 0x8006080C, 0x9406080C}));
        shelvesScrim.setAlpha(0f);
        ui.addView(shelvesScrim, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        Finish.under(shade, heroScrim, topScrim, shelvesScrim);
        Glass.clearHosts(this); // Home's old views only: Settings over Home keeps its own
        buildTopBar();

        buildAmbientOverlay();
        showSong(); // a rebuilt Home keeps the song that's playing (1.9.0)

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setClipChildren(false);
        col.setClipToPadding(false);
        ui.addView(col, U.flp(U.MATCH, U.WRAP, Gravity.BOTTOM, 0, 0, 0, 0));
        // over the shelves: one ring that follows focus from card to card (1.6.0)
        focusRing = new FocusRing(this);
        ui.addView(focusRing, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        focusLight = new FocusLight(this);
        ui.addView(new FocusLight.Frame(this, focusLight), new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        // 1 x 1 and empty: Android 9+ won't focus a view with no size, and nothing about it is ever drawn
        focusPark = new View(this);
        focusPark.setFocusable(false);
        focusPark.setOnFocusChangeListener((v, has) -> { if (!has) v.setFocusable(false); });
        ui.addView(focusPark, U.flp(1, 1, Gravity.TOP | Gravity.START));
        col.setPadding(0, 0, 0, V.px(22 + (EDGE - 48) / 2));
        cinemaDock = prefs.getBoolean(U.P_CINEMA_DOCK, true);
        allShelves = cinemaDock && !prefs.getBoolean(U.P_ONE_SHELF, true);
        ownShelves = cinemaDock && !allShelves && prefs.getBoolean(U.P_LIST_SHELVES, false);
        // Classic: the column stops below the clock, and the hero gets what the rows leave (FitHero)
        if (!cinemaDock) ((FrameLayout.LayoutParams) col.getLayoutParams()).topMargin = classicTop();
        classicFull = false;
        classicMidGap = null; cwTail = null; wlTail = null;
        buildHero(col);
        shelvesOpen = false;
        stage.close();
        if (!ownShelves) stage.lists(new ArrayList<>()); // the ones of before the switch went off: Down stopped at each (1.9.2)
        cwHas = false; wlHas = false;
        coRows.clear();
        stackTop = null;
        // the old Home's icons go with it: fillDock and Classic's row set the new ones
        if (starAnim != null) starAnim.cancel();
        if (liveAnim != null) liveAnim.cancel();
        starAnim = liveAnim = null;
        allStar = liveSet = classicStar = null;
        classicAll = liveFocusView = null;
        dockArea = null; dockRow = null; shelvesBox = null; shelfCue = null; dockCaption = null; dockPillView = null; dockSnow = null; heroGap = null;
        if (cinemaDock) {
            heroGap = space(18);
            col.addView(heroGap);
            buildCinemaDock(col);
        } else {
            heroGap = space(18);
            col.addView(heroGap);
            buildContinue(col);
            buildWatchlist(col);
            classicMidGap = space(14);
            if (prefs.getBoolean(U.P_APPS_FIRST, true)) {
                buildApps(col);
                col.addView(classicMidGap);
                buildServices(col);
            } else {
                buildServices(col);
                col.addView(classicMidGap);
                buildApps(col);
            }
        }
        V.unclip(root);
        detailsSheet = new DetailsSheet(this, root, true, () -> {
            // Opened from Search and closed with Back: return to the search results, not to Home.
            boolean backToSearch = searchUnderDetails && searchSheet != null && detailsSheet != null && detailsSheet.closedByBack();
            searchUnderDetails = false;
            if (backToSearch) {
                lastDetailsFocus = null;
                lastDetailsRow = null;
                searchSheet.reopen();
                updateAtmospherePause();
                return;
            }
            if (searchSheet != null) searchSheet.phoneStop(); // Search under it has closed with it
            updateAtmospherePause();
            View target = detailsReturnTarget();
            lastDetailsFocus = null;
            lastDetailsRow = null;
            if (target != null) target.post(target::requestFocus);
        });
        if (searchSheet != null) { // the one replaced lets go of its speech recognizer, and of the phone
            searchSheet.destroyVoice();
            searchSheet.phoneStop();
        }
        searchUnderDetails = false; // nor is it under the new Details (1.9.2)
        searchSheet = new SearchSheet(this, root, new SearchSheet.Callbacks() {
            @Override public List<Apps.App> installedApps() { return apps; }
            @Override public void onVoiceRequest() { startVoiceSearch(); }
            @Override public void onOpenTitle(Nuvio.Item item) {
                if (detailsSheet.isOpen()) detailsSheet.show(item); // the next one from your phone (1.9.2): the way back stays
                else openDetails(item);
                searchUnderDetails = true;
            }
            @Override public void onPhone() {
                noteInput();
                if (ambient) exitAmbient(true);
            }
            @Override public void onOpenPerson(long id, String name, String photoUrl, String role) {
                View f = getCurrentFocus();
                lastDetailsFocus = f != null && f.isAttachedToWindow() ? f : searchBtn != null ? searchBtn : spotBtn;
                if (detailsSheet != null) detailsSheet.showPerson(id, name, photoUrl, role);
                searchUnderDetails = true;
                updateAtmospherePause();
            }
            @Override public void onDismiss() {
                updateAtmospherePause();
                View target = searchBtn != null ? searchBtn : spotBtn;
                if (target != null) target.post(target::requestFocus);
            }
        });
        glassMenu = new GlassMenu(this, root, this::menuChanged);
        glassMenu.near = new GlassMenu.Near() { // next to what you hold (1.9.2)
            @Override public boolean now() { return !livePlaying; }
            @Override public float corner(View item) {
                Float own = lightPlaces.get(item);
                return own == null ? V.dpf(14) : own; // the shelves' gliding ring has 14
            }
            @Override public float ring() { return V.ring(); }
            @Override public int pad(View item) {
                Float own = lightPlaces.get(item);
                return own != null && own < 0 || item.getParent() == cwRow ? 0 : V.dp(CARD_PAD); // a button is its own edge
            }
        };
        profileOverlay = new ProfileOverlay(this, root, new ProfileOverlay.Listener() {
            @Override public void onSelected(Profiles.Profile profile, boolean changed) {
                updateAtmospherePause();
                U.MAIN.postDelayed(whatsNewCheck, 600); // "What's new" waited for the picker
                offerUpdateSoon(1400); // and so did an update notice
                if (changed) handleProfileChange(true);
                // A new profile's Home starts on the spotlight too. After a switch, build() gave focus back to the
                // top-bar button Android picked when the picker closed, so the first Down only reached More info.
                focusDefault();
            }
            @Override public void onManage() {
                updateAtmospherePause();
                Intent i = new Intent(HomeActivity.this, SettingsActivity.class);
                i.putExtra(SettingsActivity.EXTRA_PAGE, "profiles");
                openSettings(i);
            }
            @Override public void onAdd() {
                updateAtmospherePause();
                Intent i = new Intent(HomeActivity.this, SettingsActivity.class);
                i.putExtra(SettingsActivity.EXTRA_PAGE, "add_profile");
                openSettings(i);
            }
            @Override public void onClosed() {
                updateAtmospherePause();
                U.MAIN.postDelayed(whatsNewCheck, 600);
                offerUpdateSoon(1400);
                if (profileBtn != null && profileBtn.getVisibility() == View.VISIBLE) profileBtn.post(profileBtn::requestFocus);
                else focusDefault();
            }
        });
        if (keep) {
            // The kept shade moves to the new theme's colour; the glow and accent stay with the artwork.
            setAccent(prefs.getBoolean("art_colours", true) ? lastArtRaw : null);
        }
        if (replay == null) showGreeting();
        else if ("greet".equals(replay.key)) showGreeting(true);
        else setHeroNow(replay.key, replay.label, replay.title, replay.logoUrl, replay.line,
                replay.progress, replay.remaining, replay.art, true);
        updateClock();
        updateSleepChip();
        updateAtmosphere();
        loadWeather();
        if (barFocus >= 0 && barFocus < topBarBtns.size()) focusBar(topBarBtns.get(barFocus));
    }

    /** Where focus goes when Details closes: the tile it was opened from. If Continue watching or the Watchlist was
     *  redrawn meanwhile (Nuvio refreshed), the same title in that row, else the tile in its place. */
    private View detailsReturnTarget() {
        return returnTarget(lastDetailsFocus, lastDetailsRow, lastDetailsTag, lastDetailsIndex);
    }

    /** {@code t}, or what stands in its place in {@code row} by now: the one with its tag, else the one at its place. */
    private View returnTarget(View t, ViewGroup row, Object tag, int index) {
        if (t != null && t.isAttachedToWindow() && t.isShown()) return t;
        if (row != null && row.isAttachedToWindow() && row.isShown() && row.getChildCount() > 0) {
            View same = tag == null ? null : row.findViewWithTag(tag);
            if (same != null && same.getParent() == row) return same;
            if (index >= 0) return row.getChildAt(Math.min(index, row.getChildCount() - 1));
        }
        if (cinemaDock && shelvesOpen) { View s = firstShelfItem(); if (s != null) return s; }
        return spotBtn;
    }

    /** The open details sheet was opened from Search (which waits, hidden, to come back on Back). */
    private boolean searchUnderDetails;

    /** The row a Details sheet was opened from, with the tile's tag and place, to find it again after a redraw. */
    private ViewGroup lastDetailsRow;
    private Object lastDetailsTag;
    private int lastDetailsIndex;

    private void openDetails(Nuvio.Item item) {
        if (item == null || detailsSheet == null) return;
        searchUnderDetails = false;
        View f = getCurrentFocus();
        lastDetailsFocus = (f != null && f.isAttachedToWindow()) ? f : spotBtn;
        lastDetailsRow = f != null && f.getParent() instanceof ViewGroup ? (ViewGroup) f.getParent() : null;
        lastDetailsTag = f == null ? null : f.getTag();
        lastDetailsIndex = lastDetailsRow == null ? -1 : lastDetailsRow.indexOfChild(f);
        detailsSheet.show(item);
        updateAtmospherePause();
    }

    /** Updates live Atmosphere particles, top-bar holiday greeting, and Cinema Dock snow rim. */
    private void updateAtmosphere() {
        int mode = prefs.getInt(U.P_ATMOSPHERE, AtmosphereView.MODE_OFF);
        int eff = AtmosphereView.resolveEffect(mode, lastWeatherCode, lastWeatherCode >= 0, lastWeatherDay);
        if (atmosphere != null) atmosphere.setEffect(eff);
        String greet = AtmosphereView.specialGreeting(mode);
        boolean showGreet = !TextUtils.isEmpty(greet);
        if (atmoGreetingDiv != null) atmoGreetingDiv.setVisibility(showGreet ? View.VISIBLE : View.GONE);
        if (atmoGreeting != null) {
            atmoGreeting.setText(showGreet ? greet : "");
            atmoGreeting.setVisibility(showGreet ? View.VISIBLE : View.GONE);
        }
        if (dockSnow != null) {
            dockSnow.setAlpha(AtmosphereView.hasSnowRim(eff) ? 255 : 0);
            if (dockPillView != null) dockPillView.invalidate();
        }
        updateAtmospherePause();
    }

    private void updateAtmospherePause() {
        if (atmosphere == null) return;
        boolean pause = !started || ambient || introUp()
                || (profileOverlay != null && profileOverlay.isOpen())
                || (whatsNew != null && whatsNew.isOpen())
                || (detailsSheet != null && detailsSheet.isOpen())
                || (searchSheet != null && searchSheet.isOpen());
        atmosphere.setPaused(pause, started);
    }

    private View space(float dp) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, V.dp(dp)));
        return v;
    }

    // ------------------------------------------------------------------ top bar

    /** Dark hairline that keeps the top bar's clear glass visible over bright artwork. */
    private static final int TOP_BAR_EDGE = 0x2E000000;
    /** Dark tint shared by the clock capsule, the sleep chip and the round top-bar buttons: enough that white text
     *  and icons stay readable over a bright sky or poster (the old 2% glass all but vanished there). */
    private static final int TOP_GLASS = 0x9E0E131D;

    /** Focused glass button (sleep chip, round top-bar buttons, the spotlight's More info): lighter glass + ring. */
    private static Drawable focusGlass(View host, float radiusPx) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {0x28FFFFFF, 0x760C1018});
        g.setCornerRadius(radiusPx);
        return new android.graphics.drawable.LayerDrawable(new Drawable[] {Finish.onPicture(host, radiusPx, true, g), new EdgeRing(radiusPx, 0)});
    }

    private void buildTopBar() {
        final float barH = 28;
        FrameLayout bar = new FrameLayout(this);
        bar.setClipChildren(false);
        ui.addView(bar, U.flp(U.MATCH, V.dp(barH), Gravity.TOP, 0, 0, 0, 0));
        ((FrameLayout.LayoutParams) bar.getLayoutParams()).topMargin = V.px(26 + (EDGE - 48) / 2);
        bar.setPadding(V.px(EDGE), 0, V.px(EDGE), 0);

        // Left: compact Apple-style liquid-glass capsule (clock + weather)
        LinearLayout cap = U.row(this);
        cap.setGravity(Gravity.CENTER_VERTICAL);
        cap.setPadding(V.dp(13), 0, V.dp(CAP_END), 0);
        Glass.Panel capGlass = new Glass.Panel(cap, V.dp(barH / 2f) / U.k, TOP_GLASS, 14);
        capGlass.setEdge(TOP_BAR_EDGE);
        final Drawable capIdle = Finish.onPicture(cap, V.dpf(barH / 2f), false, capGlass);
        cap.setBackground(capIdle);
        cap.setElevation(0f);
        // the date in front of the time, a little dimmer and lighter (1.9.1): shown in fitDate, where it fits
        clockDate = V.text(this, "", 13.5f, 500, U.alpha(V.TEXT, 0.72f));
        clockDate.setSingleLine(true);
        clockDate.setShadowLayer(V.dpf(3), 0, V.dpf(1), 0x80000000);
        clockDate.setVisibility(View.GONE);
        cap.addView(clockDate, lp(U.WRAP, U.WRAP, 0, 0, DATE_GAP, 0));
        clock = V.text(this, "", 13.5f, 600, V.TEXT);
        clock.setLetterSpacing(0.01f);
        clock.setShadowLayer(V.dpf(3), 0, V.dpf(1), 0x80000000);
        cap.addView(clock);
        weatherDivider = new View(this);
        weatherDivider.setBackgroundColor(0x3DFFFFFF);
        weatherDivider.setVisibility(View.GONE);
        cap.addView(weatherDivider, lp(V.dp(1), V.dp(12), 10, 0, 9, 0));
        weatherIcon = new WeatherGlyph(this);
        weatherIcon.setVisibility(View.GONE);
        cap.addView(weatherIcon, lp(V.dp(16), V.dp(16), 0, 0, 5, 0));
        weatherText = V.text(this, "", 13, 600, V.TEXT);
        weatherText.setShadowLayer(V.dpf(3), 0, V.dpf(1), 0x80000000);
        cap.addView(weatherText);
        atmoGreetingDiv = new View(this);
        atmoGreetingDiv.setBackgroundColor(0x3DFFFFFF);
        atmoGreetingDiv.setVisibility(View.GONE);
        cap.addView(atmoGreetingDiv, lp(V.dp(1), V.dp(12), 10, 0, 9, 0));
        atmoGreeting = V.text(this, "", 10.5f, 600, 0xF2FFE6B8);
        atmoGreeting.setSingleLine(true);
        atmoGreeting.setShadowLayer(V.dpf(3), 0, V.dpf(1), 0x80000000);
        atmoGreeting.setVisibility(View.GONE);
        cap.addView(atmoGreeting);
        // A VPN is on (1.9.2, GitHub #20): three small letters, only then, and never a stop for the highlight. The date
        // and the song measure what's left beside them, so they give way first.
        vpnMark = U.row(this);
        vpnMark.setGravity(Gravity.CENTER_VERTICAL);
        View vpnDivider = new View(this);
        vpnDivider.setBackgroundColor(0x3DFFFFFF);
        vpnMark.addView(vpnDivider, lp(V.dp(1), V.dp(12), 10, 0, 9, 0));
        TextView vpnWord = V.text(this, "VPN", 10.5f, 700, U.alpha(V.TEXT, 0.82f)); // the same letters in every language
        vpnWord.setLetterSpacing(0.06f);
        vpnWord.setShadowLayer(V.dpf(3), 0, V.dpf(1), 0x80000000);
        vpnMark.addView(vpnWord);
        cap.addView(vpnMark);
        // The song that's playing (1.9.0, asked on Reddit), in this capsule after a hairline like the weather's
        // (Kristof, 21 Dec: Option A of song-pill-mockups.html): never focused, only while music plays, only where it fits
        songPart = U.row(this);
        songPart.setGravity(Gravity.CENTER_VERTICAL);
        songPart.setFocusable(false);
        View songDivider = new View(this);
        songDivider.setBackgroundColor(0x3DFFFFFF);
        songPart.addView(songDivider, lp(V.dp(1), V.dp(12), 10, 0, 9, 0));
        songCover = new ImageView(this); // the cover, when chosen (Kristof, 20 Dec): a small rounded square
        songCover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        V.round(songCover, SONG_COVER_R);
        songCover.setVisibility(View.GONE);
        songPart.addView(songCover, new LinearLayout.LayoutParams(V.dp(SONG_COVER), V.dp(SONG_COVER)));
        songText = V.text(this, "", 12.5f, 600, V.TEXT);
        songText.setSingleLine(true);
        songText.setEllipsize(TextUtils.TruncateAt.END);
        songText.setShadowLayer(V.dpf(3), 0, V.dpf(1), 0x80000000);
        songPart.addView(songText);
        songPart.setVisibility(View.GONE);
        cap.addView(songPart);
        songCap = cap;
        // 1.9.1: the pill takes the highlight, one stop at the far left, reached with Left (TopPill) or Up from More info. It's
        // focusable only while it has the highlight (or its menu is up), so Android never hands it one by itself.
        cap.setId(View.generateViewId());
        cap.setContentDescription(Tr.s(R.string.hm_pill_title));
        showVpn(); // and says so in the name, when there's one (1.9.2)
        cap.setPivotX(0f); // a press's dip stays clear of the screen's edge
        cap.setPivotY(V.dp(barH) / 2f); // its middle: with only the other set, Android takes the top edge
        cap.setOnFocusChangeListener((v, has) -> {
            cap.setBackground(has ? focusGlass(cap, V.dpf(barH / 2f)) : capIdle);
            lightFocus(cap, has, -1f);
            topBarFocus(has);
            if (!has) cap.post(() -> {
                if (!cap.hasFocus() && (glassMenu == null || !glassMenu.isOpen())) pillLetGo(cap);
            });
        });
        cap.setOnClickListener(v -> openPillMenu(TopPill.DATE)); // OK and a held OK: the same menu
        cap.setOnLongClickListener(v -> { openPillMenu(TopPill.DATE); return true; });
        pillLetGo(cap); // a click listener makes a view focusable by itself on Android 8 and later
        LinearLayout left = U.row(this);
        left.setGravity(Gravity.CENTER_VERTICAL);
        left.setClipChildren(false);
        left.addView(cap, new LinearLayout.LayoutParams(U.WRAP, V.dp(barH)));
        // Sleep timer: interactive moon capsule with the target time (only while a timer is set).
        sleepChip = U.row(this);
        sleepChip.setId(View.generateViewId());
        sleepChip.setFocusable(true);
        sleepChip.setFocusableInTouchMode(true);
        sleepChip.setContentDescription(Tr.s(R.string.hm_sleep_timer));
        sleepChip.setGravity(Gravity.CENTER_VERTICAL);
        sleepChip.setPadding(V.dp(11), 0, V.dp(12), 0);
        final Glass.Panel sleepGlass = new Glass.Panel(sleepChip, V.dp(barH / 2f) / U.k, TOP_GLASS, 14);
        sleepGlass.setEdge(TOP_BAR_EDGE);
        final Drawable sleepBg = Finish.onPicture(sleepChip, V.dpf(barH / 2f), false, sleepGlass);
        sleepChip.setBackground(sleepBg);
        sleepChip.setOnFocusChangeListener((v, has) -> {
            sleepChip.setBackground(has ? focusGlass(sleepChip, V.dpf(barH / 2f)) : sleepBg);
            sleepChip.animate().scaleX(cardZoom(sleepChip, has)).scaleY(cardZoom(sleepChip, has)).setDuration(focusMs()).start();
            lightFocus(sleepChip, has, -1f);
            topBarFocus(has);
        });
        sleepChip.setOnClickListener(v -> openSleepMenu());
        Icon moonIcon = new Icon(this, Icon.MOON);
        moonIcon.setColor(V.TEXT);
        moonIcon.setShadow(V.dpf(3), V.dpf(1), 0x80000000);
        sleepChip.addView(moonIcon, lp(V.dp(13), V.dp(13), 0, 0, 6, 0));
        sleepChipText = V.text(this, "", 13.5f, 600, V.TEXT);
        sleepChipText.setShadowLayer(V.dpf(3), 0, V.dpf(1), 0x80000000);
        sleepChip.addView(sleepChipText);
        sleepChip.setVisibility(View.GONE);
        left.addView(sleepChip, lp(U.WRAP, V.dp(barH), 8, 0, 0, 0));
        bar.addView(left, U.flp(U.WRAP, V.dp(barH), Gravity.START | Gravity.CENTER_VERTICAL));

        // Right: ultra-clear Liquid Glass circular icon buttons aligned with the left capsule
        LinearLayout right = U.row(this);
        right.setGravity(Gravity.CENTER_VERTICAL);
        right.setClipChildren(false);
        topBarBtns.clear();
        topBarBtns.add(songCap); // the pill (1.9.1): in front of the sleep chip
        topBarBtns.add(sleepChip);
        showHdmi = prefs.getBoolean(U.P_HDMI_BUTTON, true) && hasHdmiInput(this); // 1.7.0: it can be hidden
        profileAvatarView = new AvatarArt.AvatarView(this);
        profileBtn = glassProfileButton(profileAvatarView, barH, v -> {
            if (profileOverlay != null) { profileOverlay.show(false); updateAtmospherePause(); }
        });
        profileBtn.setId(View.generateViewId());
        profileBtn.setOnLongClickListener(v -> { switchProfileHeld(); return true; }); // 1.9.1: a hold switches
        topBarBtns.add(profileBtn);
        right.addView(profileBtn, lp(V.dp(barH), V.dp(barH), 0, 0, 8, 0));

        searchBtn = glassIconButton(new Icon(this, Icon.SEARCH), Tr.s(R.string.search), barH, v -> {
            if (searchSheet != null) { searchSheet.show(); updateAtmospherePause(); }
        });
        searchBtn.setOnLongClickListener(v -> { startVoiceSearch(); return true; }); // 1.9.1: a hold listens
        topBarBtns.add(searchBtn);
        searchBtn.setId(View.generateViewId());
        sleepChip.setNextFocusLeftId(sleepChip.getId());
        right.addView(searchBtn, new LinearLayout.LayoutParams(V.dp(barH), V.dp(barH)));
        refreshProfileChip();
        // Always made, shown only where it belongs (1.9.0, GitHub #18): an HDMI input the TV registers later shows it
        // without building Home again, and the top bar's buttons keep their places for the highlight
        hdmiBtn = glassIconButton(new Icon(this, Icon.HDMI), "HDMI", barH, v -> openHdmi());
        hdmiBtn.setVisibility(showHdmi ? View.VISIBLE : View.GONE);
        hdmiBtn.setOnLongClickListener(v -> { openHdmi(true); return true; }); // 1.9.1: the input picked last
        topBarBtns.add(hdmiBtn);
        right.addView(hdmiBtn, lp(V.dp(barH), V.dp(barH), 8, 0, 0, 0));
        settingsGearIcon = new Icon(this, Icon.GEAR);
        View settingsBtn = glassIconButton(settingsGearIcon, Tr.s(R.string.hm_settings), barH, v -> openSettings(new Intent(this, SettingsActivity.class)));
        settingsBtnView = (FrameLayout) settingsBtn;
        settingsCustomIcon = V.image(this, ImageView.ScaleType.CENTER_CROP);
        settingsCustomIcon.setVisibility(View.GONE);
        settingsBtnView.addView(settingsCustomIcon, U.flp(V.dp(20), V.dp(20), Gravity.CENTER));
        settingsUpdateDot = new View(this);
        settingsUpdateDot.setBackground(V.shape(V.cinemaAccent(), 3.5f, 0xCC0A0D14));
        settingsUpdateDot.setVisibility(View.GONE);
        settingsBtnView.addView(settingsUpdateDot, U.flp(V.dp(6.5f), V.dp(6.5f), Gravity.TOP | Gravity.END, 0, 5, 5, 0));
        refreshSettingsButtonIcon();
        refreshUpdateBadge();
        topBarBtns.add(settingsBtn);
        settingsBtn.setId(View.generateViewId());
        settingsBtn.setNextFocusRightId(settingsBtn.getId());
        settingsBtn.setOnLongClickListener(v -> {
            openQuickMenu();
            return true;
        });
        right.addView(settingsBtn, lp(V.dp(barH), V.dp(barH), 8, 0, 0, 0));
        bar.addView(right, U.flp(U.WRAP, V.dp(barH), Gravity.END | Gravity.CENTER_VERTICAL));

        // the song in the clock's capsule: fitted again whenever either side or the bar gets a new width
        songRoom = -1;
        final FrameLayout songBar = bar;
        final View songLeft = left, songRight = right;
        barView = bar;
        barLeft = left;
        barRight = right;
        View.OnLayoutChangeListener fit = (v, l, t, r, b, ol, ot, or, ob) -> {
            fitDate(songBar, songLeft, songRight); // the date gives way too (1.9.1)
            fitSong(songBar, songLeft, songRight);
        };
        bar.addOnLayoutChangeListener(fit);
        left.addOnLayoutChangeListener(fit);
        right.addOnLayoutChangeListener(fit);
    }

    // ------------------------------------------------------------------ the pill at the top left (1.9.1)

    /** The mark for a VPN in the pill, and whether one is on ({@link Vpn}). */
    private LinearLayout vpnMark;
    private Vpn vpn;
    private boolean vpnOn;

    private void showVpn() {
        if (vpnMark == null || songCap == null) return;
        vpnMark.setVisibility(vpnOn ? View.VISIBLE : View.GONE);
        songCap.setContentDescription(Tr.s(R.string.hm_pill_title) + (vpnOn ? ", VPN" : "")); // it speaks for all that's in it
    }

    /** dp: the gap between the date and the time. */
    static final float DATE_GAP = 7;

    /** The first of the top bar's buttons that shows: the profile button, else Search. */
    private View barFirst() {
        return profileBtn != null && profileBtn.getVisibility() == View.VISIBLE ? profileBtn : searchBtn;
    }

    private boolean sleepShown() {
        return sleepChip != null && sleepChip.getVisibility() == View.VISIBLE;
    }

    /** Where {@link TopPill#key} sends the highlight. */
    private void pillKey(int to) {
        if (to == TopPill.TO_PILL) takePill();
        else if (to == TopPill.TO_SLEEP && sleepShown()) sleepChip.requestFocus();
        else if (to == TopPill.TO_FIRST && barFirst() != null) barFirst().requestFocus();
        // STAY: it stays
    }

    /** The highlight to the pill: focusable for as long as it has it (and while its menu is up). */
    private void takePill() {
        if (songCap == null) return;
        songCap.setFocusable(true);
        songCap.setFocusableInTouchMode(true);
        if (!songCap.requestFocus()) pillLetGo(songCap);
    }

    private static void pillLetGo(View cap) {
        cap.setFocusableInTouchMode(false);
        cap.setFocusable(false);
    }

    /** A restyle puts the highlight back on the top bar by its place: the pill the way it's reached. */
    private void focusBar(View v) {
        if (v == songCap) takePill();
        else v.requestFocus();
    }

    /**
     * OK on the pill, short or held: a short menu of what it shows (1.9.1, Kristof: "selectable, long press and other
     * things show up"). Every row is a shortcut to a setting Settings has, through the same stored value, and Home
     * follows through its listener. The titles and names are Settings' own.
     */
    private void openPillMenu(int focusRow) {
        if (glassMenu == null) return;
        glassMenu.showStaying(Tr.s(R.string.hm_pill_title), pillRows(), focusRow, this::pillPick,
                // the rows that leave it: the song without Android's access, and Settings itself (the first row under Clock & weather)
                pick -> openSettingsAt((pick == TopPill.SONG ? SettingsIndex.NOW_PLAYING : SettingsIndex.CLOCK_24H).title()));
    }

    /** What the rows say now. */
    private String[] pillRows() {
        final int song = TopPill.songShown(songChoice, NowPlaying.allowed(this)); // Home's own copy of the setting, kept by songWatch
        String on = Tr.s(R.string.on), off = Tr.s(R.string.off);
        String[] rows = new String[TopPill.ROWS];
        rows[TopPill.DATE] = SettingsActivity.dot(SettingsIndex.CLOCK_DATE.title(), prefs.getBoolean(U.P_CLOCK_DATE, false) ? on : off);
        rows[TopPill.WEATHER] = SettingsActivity.dot(SettingsIndex.WEATHER.title(), prefs.getBoolean("weather", true) ? on : off);
        rows[TopPill.SONG] = SettingsActivity.dot(SettingsIndex.NOW_PLAYING.title(), SettingsActivity.songTopLabels()[song]);
        rows[TopPill.CLOCK_24H] = SettingsActivity.dot(SettingsIndex.CLOCK_24H.title(), prefs.getBoolean(U.P_CLOCK_24H, true) ? on : off);
        rows[TopPill.SETTINGS] = Tr.s(R.string.hm_pill_settings);
        return rows;
    }

    /** OK on a row: its setting changes and the menu stays, with what the rows say now; null for a row that leaves it. */
    private String[] pillPick(int pick) {
        switch (pick) {
            case TopPill.DATE:
                prefs.edit().putBoolean(U.P_CLOCK_DATE, !prefs.getBoolean(U.P_CLOCK_DATE, false)).apply();
                break;
            case TopPill.WEATHER:
                prefs.edit().putBoolean("weather", !prefs.getBoolean("weather", true)).apply();
                break;
            case TopPill.SONG: {
                final boolean allowed = NowPlaying.allowed(this);
                int next = TopPill.nextSong(TopPill.songShown(songChoice, allowed));
                if (TopPill.songNeedsSettings(next, allowed)) return null; // the asking lives in Settings (a Fire TV says there it can't)
                prefs.edit().putInt(U.P_SONG_TOP, next).apply();
                break;
            }
            case TopPill.CLOCK_24H:
                prefs.edit().putBoolean(U.P_CLOCK_24H, !prefs.getBoolean(U.P_CLOCK_24H, true)).apply();
                break;
            default:
                return null;
        }
        return pillRows();
    }

    /** Settings on the page with Clock & weather, the highlight on {@code row} (a row's title). */
    private void openSettingsAt(String row) {
        openSettings(new Intent(this, SettingsActivity.class).putExtra(SettingsActivity.EXTRA_PAGE, "layout")
                .putExtra(SettingsActivity.EXTRA_ROW, row));
    }

    /** The date's width in the pill, its gap included (measured also while it's hidden). */
    private int dateWidth() {
        if (clockDate == null) return 0;
        return Math.round(clockDate.getPaint().measureText(clockDate.getText().toString())) + V.dp(DATE_GAP);
    }

    private void refitDate() {
        if (barView != null && barLeft != null && barRight != null) fitDate(barView, barLeft, barRight);
    }

    /**
     * The date shows while its setting is on and it fits: the song gives way first (by its own rule), the date before
     * the pill reaches the buttons on the right (a long weekday in another language at Large, say).
     */
    private void fitDate(FrameLayout bar, View left, View right) {
        if (clockDate == null || bar.getWidth() == 0) return;
        int song = songPart == null || songPart.getVisibility() == View.GONE ? 0
                : songPart.getWidth() + songCap.getPaddingRight() - V.dp(CAP_END);
        int dateNow = clockDate.getVisibility() == View.GONE ? 0 : clockDate.getWidth() + V.dp(DATE_GAP);
        boolean show = prefs.getBoolean(U.P_CLOCK_DATE, false) && TopPill.dateFits(bar.getWidth() - bar.getPaddingLeft()
                - bar.getPaddingRight(), left.getWidth() - song - dateNow, dateWidth(), right.getWidth(), V.dp(SONG_GAP));
        if (show == (clockDate.getVisibility() == View.VISIBLE)) return;
        U.MAIN.post(() -> U.gone(clockDate, !show)); // not from inside a layout pass
    }

    // ------------------------------------------------------------------ the song that's playing (1.9.0)

    /**
     * dp: the clock capsule's end (its padding on the right), the hairline with its space on both sides, the clear gap
     * the capsule keeps to the buttons, the least room the words show in, the words' widest in the capsule (with the
     * cover, Option A: 260 to 280), and Ambient's line's widest.
     */
    static final float CAP_END = 14, SONG_DIVIDER = 1 + 10 + 9, SONG_GAP = 48, SONG_MIN = 120, SONG_WORDS = 280, SONG_MAX = 420;
    /**
     * dp: the cover's square fills the bar's height (28) but for a rim, its rounded corners clear of the capsule's round
     * end (the cover alone: the capsule's end tightens to this rim, around it); the gap to the words.
     */
    static final float SONG_INSET = 4, SONG_COVER = 20, SONG_COVER_R = 5, SONG_COVER_GAP = 8;
    /** The song's part of the clock capsule: the hairline, the cover, the words. */
    private LinearLayout songPart, songCap;
    private ImageView songCover;
    private TextView songText, ambientSong;
    /** The room the song's part has between the clock's side (without it) and the buttons (px); -1 before the bar is laid out. */
    private int songRoom = -1;
    private String songTitle, songArtist;
    private Bitmap songArt;
    /** Settings → Song at the top: NowPlaying.OFF, WORDS, COVER or COVER_ONLY. */
    private int songChoice = NowPlaying.OFF;
    private NowPlaying nowPlaying;

    /**
     * The widest the song's part may be: the bar less the clock's side without it (the clock, the weather, the
     * greeting, the sleep timer's chip), the buttons' side and a clear gap to them.
     */
    static int songRoom(int barInner, int leftWithout, int right, int gap) {
        return barInner - leftWithout - right - gap;
    }

    /**
     * px: the widest the words may be (the gap to the cover is part of them): the room less the hairline, at most
     * {@code max}; beside the cover, the cover comes off both, so the capsule grows no wider with it.
     */
    static int songWordsMax(int room, int max, int divider, int cover, boolean withCover) {
        return Math.max(0, withCover ? Math.min(room - divider - cover, max - cover) : Math.min(room - divider, max));
    }

    /** Whether the song shows at all: the hairline and the words (at least {@code min}), or the cover alone. */
    static boolean songFits(int room, int divider, int min, int cover, boolean words) {
        return room - divider >= (words ? min : cover);
    }

    private void fitSong(FrameLayout bar, View left, View right) {
        // the clock's side as without the song (its part, and the capsule's end as usual), so the room never depends on it
        int song = songPart == null || songPart.getVisibility() == View.GONE ? 0
                : songPart.getWidth() + songCap.getPaddingRight() - V.dp(CAP_END);
        int room = songRoom(bar.getWidth() - bar.getPaddingLeft() - bar.getPaddingRight(), left.getWidth() - song, right.getWidth(), V.dp(SONG_GAP));
        if (room == songRoom) return;
        songRoom = room;
        U.MAIN.post(this::showSong); // not from inside a layout pass
    }

    /**
     * Settings switched the access on (1.9.0): the copy of Home that's up looks again. The choice may be the one stored
     * already (chosen before, the access taken back since), and then no setting changes to tell it.
     */
    static void songAccessChanged() {
        HomeActivity h = startedCopy == null ? null : startedCopy.get();
        if (h != null && h.started && !h.isFinishing()) h.songWatch();
    }

    /** Watches the music while Home is up and the setting is on; otherwise lets go of it (and the song goes). */
    private void songWatch() {
        if (nowPlaying == null) nowPlaying = new NowPlaying(this, (title, artist, cover) -> {
            songTitle = title;
            songArtist = artist;
            songArt = cover;
            showSong();
        });
        songChoice = NowPlaying.choice(prefs.getInt(U.P_SONG_TOP, NowPlaying.OFF));
        nowPlaying.covers(NowPlaying.wantsCover(songChoice) ? V.dp(SONG_COVER) : 0); // the words alone: no cover read
        if (started && songChoice != NowPlaying.OFF) nowPlaying.start();
        else nowPlaying.stop();
        showSong(); // another choice, same song (Settings opens over Home, which keeps watching): the new look at once
    }

    /** The song in Home's clock capsule (the words, the cover with them, or the cover alone), the line over Ambient's clock: both show the song, or nothing. */
    private void showSong() {
        boolean has = songTitle != null;
        int look = has ? NowPlaying.look(songChoice, songArt != null) : NowPlaying.OFF;
        if (songText != null && songPart != null && songCover != null && songCap != null) {
            boolean cover = look == NowPlaying.COVER || look == NowPlaying.COVER_ONLY, words = look != NowPlaying.COVER_ONLY;
            // the capsule stays small: a long title ends in …
            int wordsMax = songWordsMax(songRoom, V.dp(SONG_WORDS), V.dp(SONG_DIVIDER), V.dp(SONG_COVER), cover);
            android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder();
            if (has) {
                String rest = NowPlaying.line(songTitle, songArtist).substring(songTitle.length());
                // and gives way first, so the artist still shows, as over Ambient's clock (the gap to the cover isn't room)
                String fitted = NowPlaying.fit(songTitle, songArtist, wordsMax - (cover ? V.dp(SONG_COVER_GAP) : 0) - V.dp(2), songText.getPaint()::measureText);
                sb.append(fitted, 0, fitted.length() - rest.length());
                if (!rest.isEmpty()) {
                    int at = sb.length();
                    sb.append(rest);
                    sb.setSpan(new android.text.style.ForegroundColorSpan(U.alpha(V.TEXT, 0.68f)), at, sb.length(),
                            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
            songText.setText(sb);
            songCover.setImageBitmap(cover ? songArt : null);
            songCover.setVisibility(cover ? View.VISIBLE : View.GONE);
            songText.setVisibility(words ? View.VISIBLE : View.GONE);
            songText.setPadding(cover ? V.dp(SONG_COVER_GAP) : 0, 0, 0, 0);
            songText.setMaxWidth(wordsMax);
            boolean show = look != NowPlaying.OFF && songFits(songRoom, V.dp(SONG_DIVIDER), V.dp(SONG_MIN), V.dp(SONG_COVER), words);
            // the cover alone: the capsule's end tightens to the rim, so the cover sits in its round end
            songCap.setPadding(songCap.getPaddingLeft(), 0, show && !words ? V.dp(SONG_INSET) : V.dp(CAP_END), 0);
            if (show && songPart.getVisibility() != View.VISIBLE) {
                songPart.setAlpha(reducedMotion ? 1f : 0f);
                songPart.setVisibility(View.VISIBLE);
                if (!reducedMotion) songPart.animate().alpha(1f).setDuration(300).start();
            } else if (!show) {
                songPart.setVisibility(View.GONE);
            }
        }
        if (ambientSong != null) {
            // a long title gives way, so the artist still shows: "Instant Crush (feat. Jul…  ·  Daft Punk, …"
            ambientSong.setText(has ? NowPlaying.fit(songTitle, songArtist, ambientSong.getMaxWidth() - V.dp(2), ambientSong.getPaint()::measureText) : "");
            ambientSong.setVisibility(has ? View.VISIBLE : View.GONE);
        }
    }

    private FrameLayout settingsBtnView;
    private Icon settingsGearIcon;
    private ImageView settingsCustomIcon;
    private View settingsUpdateDot;
    private ProfileOverlay profileOverlay;
    /** What's new after an update (WhatsNew), offered once per release, when nothing else is open. */
    private WhatsNew.Card whatsNew;
    /** Nothing more to offer: it was answered, or there was nothing to say. Until then every return looks again. */
    private boolean whatsNewChecked;
    private final Runnable whatsNewCheck = this::maybeOfferWhatsNew;

    /** Home is in front, settled, and nothing else is open or about to ask. */
    private boolean whatsNewFits() {
        return resumed && hasWindowFocus() && !isFinishing() && !isDestroyed() && root != null && !ambient && !settingsOver
                && wakeAt == 0 && movingPkg == null && !sheetOpen();
    }

    /**
     * Offers What's new once after Vesper was updated (1.9.1; a card with everything on it before): when Home is in
     * front with nothing else open (the profile picker first, if it asks on a start). Not now: when Home is next in
     * front, or once the picker closes.
     */
    private void maybeOfferWhatsNew() {
        if (whatsNewChecked || !whatsNewFits()) return;
        if (!WhatsNew.due(this)) {
            whatsNewChecked = true;
            return;
        }
        openWhatsNew();
    }

    private void openWhatsNew() {
        // where the highlight is now, also if its row is filled again behind the card
        final View at = getCurrentFocus();
        final ViewGroup row = at != null && at.getParent() instanceof ViewGroup ? (ViewGroup) at.getParent() : null;
        final Object tag = at == null ? null : at.getTag();
        final int index = row == null ? -1 : row.indexOfChild(at);
        whatsNew = new WhatsNew.Card(this, root, true, new WhatsNew.Host() {
            @Override public void answered() {
                whatsNewChecked = true;
                WhatsNew.markSeen(HomeActivity.this);
            }
            @Override public void closed(boolean taken) {
                noteInput(); // Ambient counts from now
                updateAtmospherePause();
                backFromWhatsNew(at == null ? null : returnTarget(at, row, tag, index));
                offerUpdateSoon(800);
            }
            @Override public FrameLayout lineOn() { return ui; } // it fades with it, for Ambient and Settings
        });
        whatsNew.show();
        updateAtmospherePause();
    }

    /** The highlight back where it was; if that's gone, Home's starting point. The shelves and their scroll weren't touched. */
    private void backFromWhatsNew(View t) {
        if (t != null && t == songCap) takePill();
        else if (t != null) takeFocus(t);
        View now = getCurrentFocus();
        if (t == null || now != t) focusDefault();
    }
    private FrameLayout profileBtn;
    private AvatarArt.AvatarView profileAvatarView;
    private String shownProfileId = Profiles.DEFAULT_ID;
    private int shownProfileRev;
    private int shownRestoreGen;
    private boolean restoreReloadQueued;
    private final Runnable restoreReload = () -> handleProfileChange(false);
    private static boolean coldStartWakeHandled;
    /** When the TV woke (elapsedRealtime), 0 = no pending "who's watching?" ask. */
    private long wakeAt;
    private boolean resumed;
    private boolean screenOnReg;
    private final BroadcastReceiver screenOnRx = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (!Intent.ACTION_SCREEN_ON.equals(i.getAction())) return;
            wakeAt = introAt = Math.max(1L, SystemClock.elapsedRealtime());
            // Home may already be resumed when the broadcast lands (it can come after onResume): ask now.
            if (resumed) {
                U.MAIN.removeCallbacks(wakePicker);
                U.MAIN.post(wakePicker);
            }
        }
    };
    /** The welcome when the TV starts (IntroSky), while it's up. */
    private IntroSky.Intro intro;
    /**
     * When the TV started in a way that gets the welcome (elapsedRealtime, 0 = none): the screen came on, the
     * helper's wake intent, or Vesper's first Home right after the box started ({@link IntroSky#bootStart}).
     */
    private long introAt;
    /** The start the welcome is up for: who's watching is asked for it when Home is back, if it lifted while Home was away. */
    private long introWake;
    /** The button that skipped the welcome, while it's held: Home drops its repeats and its release. */
    private final IntroSky.KeyGate introKeys = new IntroSky.KeyGate();
    /** The welcome's note of when it last showed ({@link IntroSky#lastShown}): this TV's own file, kept when Android restarts Vesper. */
    static final String INTRO_PREFS = "intro", K_INTRO_SHOWN = "shown";

    /**
     * Once per TV start/wake, only while Home is in front and the wake is recent: the welcome (1.6.0) if it's due,
     * then "Who's watching?" once it has lifted (or at once without it).
     */
    private final Runnable wakePicker = () -> {
        if (wakeAt == 0 || !resumed || isFinishing() || isDestroyed()) return; // not in front: next onResume
        long now = SystemClock.elapsedRealtime(), at = wakeAt, introStart = introAt;
        boolean fresh = Profiles.Wake.isFresh(at, now);
        wakeAt = 0;
        introAt = 0;
        if (introUp()) return; // the same start told twice (the screen, then the helper): the welcome asks when it lifts
        if (!fresh) return;
        if (IntroSky.due(prefs.getBoolean(U.P_INTRO, true), introStart, now, introLastShown(now)) && showIntro(at)) return;
        askWhosWatching();
    };

    /** "Who's watching?" after a TV start, if this TV asks; false when it doesn't. */
    private boolean askWhosWatching() {
        if (!Profiles.isMultiProfile(this) || !prefs.getBoolean(U.P_PROFILE_WAKE, false)) return false;
        if (profileOverlay == null || profileOverlay.isOpen()) return false;
        profileOverlay.show(true);
        updateAtmospherePause();
        return true;
    }

    private boolean introUp() {
        return intro != null && intro.isShowing();
    }

    /** The welcome over Home, in its own window, for the start at {@code wake}; false when it couldn't open (Home goes on without it). */
    private boolean showIntro(long wake) {
        IntroSky.Intro in = new IntroSky.Intro(this, reducedMotion, U.lowRam(this), introKeys, underIntro);
        if (!in.show()) return false;
        intro = in;
        introWake = wake;
        getSharedPreferences(INTRO_PREFS, MODE_PRIVATE).edit()
                .putString(K_INTRO_SHOWN, IntroSky.shownNote(CrashGuard.bootId(this), SystemClock.elapsedRealtime())).apply();
        restUnderIntro(true);
        updateAtmospherePause();
        return true;
    }

    /** When the welcome's star lands on the All apps tile (uptime ms), 0: it isn't on its way. A tile built meanwhile hears it too. */
    private long starLandsAt;

    /** What the welcome asks of Home for its ending (1.9.1): the star lands on the All apps tile, over Home with its film. */
    private final IntroSky.Under underIntro = new IntroSky.Under() {
        @Override public boolean filmComing() { return HomeActivity.this.filmComing(); }

        @Override public float[] landing() { return starSpot(); }

        @Override public void starLands(long at) {
            starLandsAt = at;
            if (allStar != null) allStar.landAt(at);
        }

        @Override public void gone() { introGone(); }
    };

    /** Home has no picture up yet, and one is on its way: a film's, the spotlight's list it comes from, or a wallpaper. */
    private boolean filmComing() {
        if (wall == null || wall.hasImage() || picturesAway()) return false;
        if (wallpaperMode()) return artComing;
        return !liveHeroUp() && (artComing || trendInFlight);
    }

    /**
     * Where the All apps tile's star is on the screen, for the welcome's star to land on: its middle, the size of one
     * step of Icon's grid and how strongly it shows. Null without that star (your own icon, Classic), while it isn't
     * all there to see (the shelves are open, say), and with the highlight on it, which makes its star bigger than the
     * one that lands: then the welcome only fades.
     */
    private float[] starSpot() {
        final Icon star = allStar;
        if (!cinemaDock || star == null || !star.isShown() || star.getWidth() <= 0 || star.lit() > 0f) return null;
        android.graphics.Rect seen = new android.graphics.Rect();
        if (!star.getGlobalVisibleRect(seen) || seen.width() < star.getWidth() - 1 || seen.height() < star.getHeight() - 1) return null;
        float shows = 1f;
        for (View v = star; v != null; v = v.getParent() instanceof View ? (View) v.getParent() : null) shows *= v.getAlpha();
        if (shows < 0.5f) return null;
        return new float[] {seen.exactCenterX(), seen.exactCenterY(), Math.min(seen.width(), seen.height()) / 24f, shows};
    }

    /**
     * While the welcome covers Home, Home's own motion rests: the backdrop's drift and the glass blur. On a Fire TV
     * Stick they kept the graphics busy behind the sky (RC3 on the Fire TV, 12 Dec). They pick up again when it lifts.
     */
    private void restUnderIntro(boolean rest) {
        if (rest) {
            if (wall != null) wall.pause();
            Glass.stop();
        } else if (started && !ambient && wall != null) {
            wall.resume();
            Glass.start();
        }
    }

    /** When the welcome last showed this start of the box (elapsedRealtime, 0 = not since it started). */
    private long introLastShown(long now) {
        return IntroSky.lastShown(getSharedPreferences(INTRO_PREFS, MODE_PRIVATE).getString(K_INTRO_SHOWN, null),
                CrashGuard.bootId(this), now);
    }

    /** The welcome has lifted: "Who's watching?" if this TV asks, else What's new (and an update notice) may come. */
    private void introGone() {
        intro = null;
        restUnderIntro(false);
        noteInput(); // it was just in front: no art frame straight away, and the update notice waits a moment
        updateAtmospherePause();
        if (!resumed || isFinishing() || isDestroyed()) {
            keepWakeForLater(); // Home is away: who's watching is asked when it's back
            return;
        }
        introWake = 0;
        if (!askWhosWatching()) {
            U.MAIN.removeCallbacks(whatsNewCheck);
            U.MAIN.postDelayed(whatsNewCheck, 500);
            offerUpdateSoon(1300);
        }
    }

    private final Runnable updateOffer = this::maybeOfferUpdate;

    private void offerUpdateSoon(long delayMs) {
        U.MAIN.removeCallbacks(updateOffer);
        U.MAIN.postDelayed(updateOffer, delayMs);
    }

    /**
     * A newer Vesper is out (1.6.0): Home offers it once per version, when Home is in front with nothing else open
     * (the welcome, the picker and What's new go first). Later keeps the dot on the Settings button and the row in
     * Settings › Backup &amp; updates; Install now opens that row and starts the one-click update there.
     */
    private void maybeOfferUpdate() {
        if (!resumed || isFinishing() || isDestroyed() || ambient || settingsOver || wakeAt != 0 || sheetOpen() || glassMenu == null) return;
        final String latest = Updater.latestRelease(this);
        if (!Updater.Meta.offerDue(prefs.getBoolean(U.P_AUTO_UPD_CHECK, true), Updater.currentVersion(this), latest,
                Updater.offered(this))) return;
        long wait = Updater.Meta.offerWait(SystemClock.elapsedRealtime() - lastKeyAt, OFFER_QUIET_MS);
        if (wait > 0) { // someone is pressing buttons: an OK meant for a card mustn't land on Install now
            offerUpdateSoon(wait);
            return;
        }
        if (!hasWindowFocus()) { // something of Android's is over Home (or Home is still coming to the front)
            offerUpdateSoon(2000);
            return;
        }
        if (!whatsNewChecked && WhatsNew.due(this)) { // What's new goes first (1.9.1)
            maybeOfferWhatsNew();
            offerUpdateSoon(2000);
            return;
        }
        // Later has the focus, and a press that began before the notice could be seen picks nothing (Codex, RC4)
        // Offered once it's there to see (also when Home is left while it's open): not when it goes before it has faded in
        glassMenu.offer(Tr.s(R.string.hm_update_title, latest), Tr.s(R.string.hm_update_text),
                new String[] {Tr.s(R.string.upd_install_now_button), Tr.s(R.string.later)}, 1,
                () -> Updater.markOffered(this, latest), which -> {
                    if (which == 0) {
                        Intent i = new Intent(this, SettingsActivity.class);
                        i.putExtra(SettingsActivity.EXTRA_INSTALL_UPDATE, Updater.issueInstallTicket()); // only Home's Install now starts it
                        openSettings(i);
                    }
                });
    }

    /** The update notice waits until the remote has been still this long. */
    static final long OFFER_QUIET_MS = 4000;


    /**
     * Home is going away (the TV sleeps, another app comes up, Home is rebuilt): the welcome goes at once, without
     * what follows it. Who's watching is still asked when Home is back in front soon enough after that start.
     */
    private void dropIntro() {
        if (intro == null) return;
        intro.dismissNow();
        intro = null;
        introKeys.clear();
        keepWakeForLater();
    }

    /**
     * The welcome went while Home wasn't in front, so who's watching wasn't asked (Codex, RC4): the start it was up
     * for waits for Home's next onResume, which asks if that start is still recent ({@link Profiles.Wake#isFresh}).
     * A newer start (the screen on again) comes first. The welcome isn't shown twice: it has no start of its own now.
     */
    private void keepWakeForLater() {
        if (wakeAt == 0) wakeAt = introWake;
        introWake = 0;
    }

    /** A button, or Home coming to the front. */
    private void noteInput() {
        lastKeyAt = SystemClock.elapsedRealtime();
    }

    private FrameLayout glassProfileButton(AvatarArt.AvatarView av, float barH, View.OnClickListener click) {
        final FrameLayout b = new FrameLayout(this);
        b.setFocusable(true);
        b.setFocusableInTouchMode(true);
        b.setContentDescription(Tr.s(R.string.hm_switch_profile));
        final Glass.Panel gp = new Glass.Panel(b, V.dp(barH / 2f) / U.k, TOP_GLASS, 14);
        gp.setEdge(TOP_BAR_EDGE);
        final Drawable idle = Finish.onPicture(b, V.dpf(barH / 2f), false, gp);
        b.setBackground(idle);
        // The avatar fills the glass button (inset just enough for the focus rim) in see-through glass colours,
        // so it reads as one more glass button next to Search and Settings rather than a solid disc inside one.
        av.setGlass(true);
        float avDp = barH - 3f;
        b.addView(av, U.flp(V.dp(avDp), V.dp(avDp), Gravity.CENTER));
        b.setOnFocusChangeListener((v, has) -> {
            b.setBackground(has ? focusGlass(b, V.dpf(barH / 2f)) : idle);
            b.animate().scaleX(cardZoom(b, has)).scaleY(cardZoom(b, has)).setDuration(focusMs()).start();
            lightFocus(b, has, -1f);
            topBarFocus(has);
        });
        b.setOnClickListener(click);
        return b;
    }

    private void refreshProfileChip() {
        if (profileBtn == null || profileAvatarView == null) return;
        boolean multi = Profiles.isMultiProfile(this);
        profileBtn.setVisibility(multi ? View.VISIBLE : View.GONE);
        if (multi) {
            Profiles.Profile active = Profiles.active(this);
            profileAvatarView.bind(this, active);
            profileBtn.setContentDescription(Tr.s(R.string.hm_profile_desc, active == null ? "" : active.name));
            profileBtn.setNextFocusLeftId(sleepChip != null && sleepChip.getVisibility() == View.VISIBLE ? sleepChip.getId() : profileBtn.getId());
            if (searchBtn != null) {
                profileBtn.setNextFocusRightId(searchBtn.getId());
                searchBtn.setNextFocusLeftId(profileBtn.getId());
            }
            if (sleepChip != null) sleepChip.setNextFocusRightId(profileBtn.getId());
        } else {
            if (searchBtn != null) {
                searchBtn.setNextFocusLeftId(sleepChip != null && sleepChip.getVisibility() == View.VISIBLE ? sleepChip.getId() : searchBtn.getId());
                if (sleepChip != null) sleepChip.setNextFocusRightId(searchBtn.getId());
            }
        }
    }

    private void handleProfileChange(boolean toastIfSwitched) {
        U.MAIN.removeCallbacks(restoreReload);
        restoreReloadQueued = false;
        int rev = Profiles.revision(this);
        String nextId = Profiles.activeId(this);
        int restoreGen = Backup.restoreGeneration();
        boolean switched = !nextId.equals(shownProfileId);
        // A restore replaces Watchlist, theme, For you and the rest even when the active profile stays the same.
        boolean restored = restoreGen != shownRestoreGen;
        shownProfileRev = rev;
        shownProfileId = nextId;
        shownRestoreGen = restoreGen;
        refreshProfileChip();
        if (!switched && !restored) {
            // Avatar/name/count changed: re-filter Continue watching in case we went 1 -> 2 profiles
            nuvioSig = null;
            loadNuvio();
            return;
        }
        Streaming.dropOpening(); // it was the profile before's (1.9.2)
        Profiles.Profile active = Profiles.active(this);
        V.loadTheme(this);
        Streaming.clearMemCache();
        if (restored) U.clearNuvioCache(); // the player app may have changed too
        fyItems.clear();
        fyPending = null;
        fyKeys = null;
        fyDayIndex = -1;
        ForYou.Result cachedFy = ForYou.loadCached(this);
        fyItems.addAll(cachedFy.items);
        fyKeys = keysOf(fyItems);
        if (cachedFy.dayIndex > 0) fyDayIndex = cachedFy.dayIndex;
        setAddonShelf(null, null); // each profile picks its own lists: loadAddonShelf (below) brings them
        if (trendOwn) trend = new ArrayList<>(); // the last profile's own titles don't wait on screen for this one's
        trendOwn = false;
        spotOwn = false;
        spotList = null;
        cwRead = false;
        trendLogos.clear();
        trendIdx = 0;
        trendBatch = -1;
        trendFailAt = 0;
        nuvioSig = null;
        Img.cancel(this); // the last profile's pictures still on their way (cards, backdrop): the new one asks for its own
        artComing = false;
        liveSetRaw = null; // and the little TV doesn't keep the last profile's film colour
        build(true);
        if (started) startBackground();
        fillRows();
        // the new profile picked films and series while the last one had wallpapers: don't leave its picture up
        if (leavingWallpapers(wallpaperMode(), wpActive, wpAsked)) leaveWallpapers();
        loadNuvio();
        if (trendInFlight) trendReloadQueued = true;
        else loadTrending();
        loadForYou();
        loadAddonShelf();
        loadCollections(); // a restore can bring them, or none
        // Atmosphere follows the profile; build(true) keeps the same layer, so set the new profile's effect here.
        updateAtmosphere();
        if (restored) {
            // A restore also brings back TV-wide settings that a profile switch never touches.
            loadApps();
            refreshSettingsButtonIcon();
            updateClock();
            updateSleepChip();
            updateEvening(true);
            weatherAt = 0;
            weatherOkAt = 0;
            weatherFails = 0;
            if (weatherInFlight) weatherReloadQueued = true;
            else loadWeather();
        }
        // Only between profiles: turning profiles off also changes the active id, but nobody switched.
        if (switched && !restored && toastIfSwitched && active != null && Profiles.isMultiProfile(this)) {
            Say.show(this, Tr.s(R.string.hm_switched_to, active.name), Toast.LENGTH_SHORT);
        }
    }

    /**
     * A held OK on the profile button (1.9.1): with two profiles, the other one; with more, a menu of the names on
     * the one in use. The same switch and notice as the picker's.
     */
    private void switchProfileHeld() {
        List<Profiles.Profile> all = Profiles.list(this);
        final List<String> ids = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (Profiles.Profile p : all) {
            ids.add(p.id);
            names.add(p.name);
        }
        String active = Profiles.activeId(this);
        String other = Holds.otherProfile(ids, active);
        if (other != null) {
            switchProfileTo(other);
        } else if (ids.size() > 2 && glassMenu != null) {
            glassMenu.show(Tr.s(R.string.po_title), names.toArray(new String[0]), Holds.profileMenuStart(ids, active),
                    which -> switchProfileTo(ids.get(which)));
        } else if (profileOverlay != null) { // one profile: what OK does
            profileOverlay.show(false);
            updateAtmospherePause();
        }
    }

    /** The picker's switch, after which the highlight stays on the profile button: a second hold switches back. */
    private void switchProfileTo(String id) {
        if (Profiles.switchTo(this, id)) handleProfileChange(true);
        U.MAIN.post(() -> {
            if (profileBtn != null && profileBtn.getVisibility() == View.VISIBLE) profileBtn.requestFocus();
        });
    }

    private void refreshUpdateBadge() {
        if (settingsUpdateDot == null) return;
        boolean show = prefs != null && prefs.getBoolean(U.P_AUTO_UPD_CHECK, true) && Updater.hasUpdate(this);
        settingsUpdateDot.setBackground(V.shape(V.cinemaAccent(), 3.5f, 0xCC0A0D14));
        settingsUpdateDot.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private void refreshSettingsButtonIcon() {
        if (settingsGearIcon == null || settingsCustomIcon == null) return;
        Drawable custom = Apps.loadCustomIcon(this, Apps.ICON_SETTINGS);
        if (custom != null) {
            settingsCustomIcon.setImageDrawable(custom);
            settingsCustomIcon.setVisibility(View.VISIBLE);
            settingsGearIcon.setVisibility(View.GONE);
        } else {
            settingsCustomIcon.setImageDrawable(null);
            settingsCustomIcon.setVisibility(View.GONE);
            settingsGearIcon.setVisibility(View.VISIBLE);
        }
    }

    private void startVoiceSearch() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            try {
                requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO}, REQ_MIC_PERM);
            } catch (Throwable t) {
                Say.show(this, Tr.s(R.string.hm_mic_app_info), Toast.LENGTH_LONG);
            }
            return;
        }
        if (searchSheet != null && android.speech.SpeechRecognizer.isRecognitionAvailable(this)) {
            searchSheet.toggleVoiceListening();
            updateAtmospherePause(); // a held Search opens the sheet here (1.9.1)
            return;
        }
        try {
            Intent vi = new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            vi.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            vi.putExtra(android.speech.RecognizerIntent.EXTRA_CALLING_PACKAGE, getPackageName());
            vi.putExtra(android.speech.RecognizerIntent.EXTRA_MAX_RESULTS, 5);
            vi.putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, Tr.s(R.string.voice_prompt_home));
            startActivityForResult(vi, REQ_VOICE);
        } catch (Throwable t) {
            Say.show(this, Tr.s(R.string.hm_voice_missing), Toast.LENGTH_SHORT);
        }
    }

    private void initWallWidth() {
        try {
            android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE);
            android.app.ActivityManager.MemoryInfo mi = new android.app.ActivityManager.MemoryInfo();
            am.getMemoryInfo(mi);
            WALL_W = mi.totalMem >= (2L << 30) ? 1920 : 1280;
        } catch (Throwable ignored) {
            WALL_W = 1280;
        }
    }

    // ------------------------------------------------------------------ the HDMI button after a restart (1.9.0)
    // GitHub #18 (a Xiaomi Google TV, Android 11): at boot Vesper can start before the TV has registered its HDMI
    // inputs, and the top bar was built without the button until something built Home again. Android says when an
    // input comes or goes: the button shows or hides then, without building Home again (Codex, 21 Dec: a rebuild would
    // close Search or Details and could move the highlight).

    private TvInputManager.TvInputCallback inputsChanged;
    /** The top bar's HDMI button: always made, shown only while {@link #showHdmi}. */
    private View hdmiBtn;

    private void watchInputs() {
        try {
            TvInputManager tim = (TvInputManager) getSystemService(TV_INPUT_SERVICE);
            if (tim != null) {
                TvInputManager.TvInputCallback cb = new TvInputManager.TvInputCallback() {
                    @Override public void onInputAdded(String id) { hdmiCheck(); }
                    @Override public void onInputRemoved(String id) { hdmiCheck(); }
                    @Override public void onInputUpdated(String id) { hdmiCheck(); }
                };
                tim.registerCallback(cb, U.MAIN);
                inputsChanged = cb;
            }
        } catch (Throwable ignored) { // no TV inputs on this box: nothing to listen to
        }
        U.MAIN.post(this::hdmiCheck); // an input that came between building the bar and listening
    }

    private void unwatchInputs() {
        if (inputsChanged == null) return;
        try {
            TvInputManager tim = (TvInputManager) getSystemService(TV_INPUT_SERVICE);
            if (tim != null) tim.unregisterCallback(inputsChanged);
        } catch (Throwable ignored) {
        }
        inputsChanged = null;
    }

    /** Shows or hides the HDMI button when an input coming or going changed whether it belongs there. */
    private void hdmiCheck() {
        if (isFinishing() || isDestroyed() || prefs == null || hdmiBtn == null) return;
        boolean show = prefs.getBoolean(U.P_HDMI_BUTTON, true) && hasHdmiInput(this);
        if (show == showHdmi) return;
        showHdmi = show;
        if (!show && hdmiBtn.hasFocus() && settingsBtnView != null) settingsBtnView.requestFocus(); // its neighbour
        hdmiBtn.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    /** This TV has HDMI inputs (an XGIMI projector always): Home can show its HDMI button, Settings its switch. */
    static boolean hasHdmiInput(Context c) {
        if (U.isXgimi()) return true;
        try {
            TvInputManager tim = (TvInputManager) c.getSystemService(TV_INPUT_SERVICE);
            if (tim != null) for (TvInputInfo info : tim.getTvInputList()) {
                if (info.isPassthroughInput() && info.getType() == TvInputInfo.TYPE_HDMI) return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    /** Original clear navigation glass with Cinema Glass's neutral focus edge. */
    private View glassIconButton(final Icon icon, String label, final float sizeDp, View.OnClickListener onClick) {
        final FrameLayout b = new FrameLayout(this);
        b.setFocusable(true);
        b.setFocusableInTouchMode(true);
        b.setContentDescription(label);
        final float r = sizeDp / 2f;
        final Glass.Panel glassBg = new Glass.Panel(b, V.dp(r) / U.k, TOP_GLASS, 14);
        glassBg.setEdge(TOP_BAR_EDGE);
        final Drawable idle = Finish.onPicture(b, V.dpf(r), false, glassBg);
        b.setBackground(idle);
        b.setElevation(0f);
        // Same 12dp glyph as before; the padding gives its shadow room so it is not cut off.
        icon.setPadding(V.dp(3), V.dp(3), V.dp(3), V.dp(3));
        b.addView(icon, U.flp(V.dp(18), V.dp(18), Gravity.CENTER));
        icon.setColor(V.TEXT);
        icon.setShadow(V.dpf(3), V.dpf(1), 0x80000000); // same shadow as the clock text
        b.setOnFocusChangeListener((v, has) -> {
            b.setBackground(has ? focusGlass(b, V.dpf(r)) : idle);
            b.animate().scaleX(cardZoom(b, has)).scaleY(cardZoom(b, has)).setDuration(focusMs()).start();
            lightFocus(b, has, -1f);
            iconMove(icon, has);
            topBarFocus(has);
        });
        b.setOnClickListener(onClick);
        return b;
    }

    private LinearLayout.LayoutParams lp(int w, int h, float l, float t, float r, float b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(V.dp(l), V.dp(t), V.dp(r), V.dp(b));
        return p;
    }

    // ------------------------------------------------------------------ hero

    /** Top of the Classic layout's column, in px: under the clock capsule, with a 10 dp gap. */
    private static int classicTop() { return V.px(26 + (EDGE - 48) / 2) + V.dp(28 + 10); }

    private void buildHero(LinearLayout col) {
        FitHero fitHero = new FitHero(this);
        fitHero.topLimit = classicTop();
        hero = fitHero;
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(V.px(EDGE), 0, V.px(EDGE), 0);
        heroLabel = V.caps(this, "", 10, V.cinemaAccent());
        heroLabel.setShadowLayer(V.dpf(8), 0, V.dpf(1.5f), 0xB3000000);
        hero.addView(heroLabel);
        heroLogo = V.image(this, ImageView.ScaleType.FIT_START);
        heroLogo.setAdjustViewBounds(true);
        heroLogo.setMaxHeight(V.dp(V.still(92)));
        heroLogo.setMaxWidth(V.dp(V.still(440)));
        heroLogo.setVisibility(View.GONE);
        hero.addView(heroLogo, lp(U.WRAP, U.WRAP, 0, 8, 0, 0));
        heroTitle = V.text(this, "", V.still(42), 800, V.TEXT);
        heroTitle.setLetterSpacing(-0.03f);
        heroTitle.setMaxLines(2);
        heroTitle.setEllipsize(TextUtils.TruncateAt.END);
        heroTitle.setLineSpacing(0, 0.94f);
        heroTitle.setMaxWidth(V.dp(V.still(560)));
        heroTitle.setShadowLayer(V.dpf(12), 0, V.dpf(2.5f), 0xBF000000);
        hero.addView(heroTitle, lp(U.WRAP, U.WRAP, 0, 6, 0, 0));
        heroLine = V.text(this, "", 13.5f, 400, U.alpha(V.TEXT, 0.85f));
        V.ellipsize(heroLine);
        heroLine.setMaxWidth(V.dp(560));
        heroLine.setShadowLayer(V.dpf(8), 0, V.dpf(1.5f), 0xB3000000);
        heroLineRow = U.row(this);
        heroLineRow.setGravity(Gravity.CENTER_VERTICAL);
        heroLineRow.addView(heroLine);
        heroChips = U.row(this);
        heroChips.setGravity(Gravity.CENTER_VERTICAL);
        heroChips.setVisibility(View.GONE);
        heroLineRow.addView(heroChips, lp(U.WRAP, U.WRAP, 10, 0, 0, 0));
        hero.addView(heroLineRow, lp(U.WRAP, U.WRAP, 0, 7, 0, 0));
        heroProgRow = U.row(this);
        FrameLayout track = new FrameLayout(this);
        track.setBackground(V.shape(0x40FFFFFF, 2, 0));
        heroProgFill = new View(this);
        heroProgFill.setBackground(V.shape(V.cinemaAccent(), 2, 0));
        heroProgFill.setPivotX(0);
        track.addView(heroProgFill, new FrameLayout.LayoutParams(V.dp(120), U.MATCH));
        heroProgRow.addView(track, new LinearLayout.LayoutParams(V.dp(120), V.dp(2.5f)));
        heroRemaining = V.text(this, "", 11, 400, U.alpha(V.TEXT, 0.8f));
        heroRemaining.setShadowLayer(V.dpf(8), 0, V.dpf(1.5f), 0xB3000000);
        heroProgRow.addView(heroRemaining, lp(U.WRAP, U.WRAP, 9, 0, 0, 0));
        hero.addView(heroProgRow, lp(U.WRAP, U.WRAP, 0, 9, 0, 0));
        buildSpotlight();
        // Classic: 154 dp at most, less when the rows below need it (weight shrinks it in a wrap-height column)
        col.addView(hero, cinemaDock ? new LinearLayout.LayoutParams(U.MATCH, V.dp(180))
                : new LinearLayout.LayoutParams(U.MATCH, V.dp(154), 1f));
        hero.setGravity(Gravity.BOTTOM);
    }

    /** Hero text glides in: old fades out quickly, new fades in and rises 12 dp. */
    private Runnable pendingHero;

    private void setHero(final Object key, final String label, final String title, final String logoUrl, final String line,
                         final float progress, final String remaining, final String art) {
        if (key != null && key.equals(heroKey)) {
            if (pendingHero != null) U.MAIN.removeCallbacks(pendingHero);
            pendingHeroKey = null;
            syncHeroEyebrow(key);
            return;
        }
        if (pendingHero != null) U.MAIN.removeCallbacks(pendingHero);
        pendingHeroKey = key;
        pendingHero = () -> setHeroNow(key, label, title, logoUrl, line, progress, remaining, art, false);
        U.MAIN.postDelayed(pendingHero, heroKey == null && "greet".equals(key) ? 0 : 140);
    }

    /** The hero as last shown, to put back as it was when a theme change rebuilds Home. */
    private static final class HeroState {
        final Object key;
        final String label, title, logoUrl, line, remaining, art;
        final float progress;

        HeroState(Object key, String label, String title, String logoUrl, String line, float progress,
                  String remaining, String art) {
            this.key = key; this.label = label; this.title = title; this.logoUrl = logoUrl; this.line = line;
            this.progress = progress; this.remaining = remaining; this.art = art;
        }
    }
    private HeroState lastHero;
    /** Colour taken from the artwork now shown (null = none, or artwork colours are off). */
    private Integer lastArtRaw;

    /** instant: show the text at once, without the fade out and glide in (a restyle putting back the same title). */
    private void setHeroNow(Object key, String label, String title, String logoUrl, String line,
                            float progress, String remaining, String art, boolean instant) {
        if (key != null && key.equals(heroKey)) return;
        heroKey = key;
        lastHero = new HeroState(key, label, title, logoUrl, line, progress, remaining, art);
        if (key != null && key.equals(pendingHeroKey)) pendingHeroKey = null;
        final int token = ++heroToken;
        final Nuvio.Item renderTrendItem = findTrendItem(key);
        hero.animate().cancel();
        final Runnable apply = () -> {
            if (token != heroToken) return;
            displayedHeroKey = key;
            displayedTrendItem = renderTrendItem;
            heroLabel.setText(label);
            syncHeroEyebrow(key);
            heroLabel.setTextColor(V.cinemaAccent());
            sizeHeroTitle(title);
            heroTitle.setText(title);
            heroTitle.setVisibility(View.VISIBLE);
            heroLogo.setVisibility(View.GONE);
            heroLogo.setImageDrawable(null);
            heroLogoUrl = null;
            heroLine.setText(line == null ? "" : line);
            U.gone(heroLine, TextUtils.isEmpty(line));
            fillHeroChips("svc:live".equals(key) ? liveChips : null);
            U.gone(heroLineRow, TextUtils.isEmpty(line) && heroChips.getVisibility() != View.VISIBLE);
            heroProgRow.setVisibility(progress > 0 || !TextUtils.isEmpty(remaining) ? View.VISIBLE : View.GONE);
            heroProgFill.setScaleX(Math.max(0.01f, progress));
            heroProgFill.setVisibility(progress > 0 ? View.VISIBLE : View.INVISIBLE);
            ((View) heroProgFill.getParent()).setVisibility(progress > 0 ? View.VISIBLE : View.GONE);
            heroRemaining.setText(remaining == null ? "" : remaining);
            boolean isTrend = key instanceof String && ((String) key).startsWith("trend:");
            heroLogo.setMaxHeight(V.dp(V.still(heroLogoMax(isTrend))));
            if (spotRow != null) {
                spotRow.setVisibility(isTrend || ("greet".equals(key) && needsSetup()) || (spotBtn != null && spotBtn.hasFocus()) ? View.VISIBLE : View.GONE);
            }
            if (instant) {
                hero.setTranslationY(0);
                hero.setAlpha(ambient ? 0f : 1f);
            } else {
                hero.setTranslationY(V.dpf(12));
                hero.animate().alpha(ambient ? 0f : 1f).translationY(0).setStartDelay(60).setDuration(420)
                        .setInterpolator(new DecelerateInterpolator(1.6f)).withLayer().start();
            }
            String effectiveLogo = logoUrl;
            if (TextUtils.isEmpty(effectiveLogo) && isTrend) effectiveLogo = trendLogo(key);
            if (!TextUtils.isEmpty(effectiveLogo)) {
                final String logoAt = effectiveLogo;
                Img.load(this, logoAt, V.dp(V.still(440)), Img.Lane.HERO, this, null, bm -> {
                    if (token != heroToken || bm == null) return;
                    showHeroLogo(logoAt, V.dp(V.still(440)), bm);
                });
            }
        };
        if (instant) apply.run();
        else hero.animate().alpha(0f).setDuration(140).withLayer().withEndAction(apply).start();
        // With your wallpapers as the backdrop, the title in focus changes only the text.
        if (wallpaperMode()) return;
        if (!TextUtils.isEmpty(art)) showBackdrop(key, art, token);
        else artComing = false; // the one before it isn't wanted any more
    }

    // ------------------------------------------------------------------ your wallpapers

    /** This profile shows its own wallpapers as the backdrop (Look & feel), and there are some on the TV. */
    private boolean wallpaperMode() {
        return prefs != null && !wallpapers.isEmpty()
                && Wallpapers.MODE_PHOTOS.equals(prefs.getString(Wallpapers.P_MODE, Wallpapers.MODE_TITLES));
    }

    /** Shows the wallpaper on screen again (next: another one) as the backdrop, with its colours. */
    private void showWallpaper(boolean next) {
        String id = !next && wpShownId != null && wallpapers.contains(wpShownId) ? wpShownId
                : Wallpapers.next(wallpapers, wpShownId, wpRandom);
        showWallpaperId(id);
    }

    private void showWallpaperId(final String id) {
        if (wall == null || id == null) return;
        if (picturesAway()) { // shown by restorePictures when Home is back
            wpShownId = id;
            return;
        }
        final String uri = Wallpapers.uri(this, id);
        if (uri == null) return;
        final int token = ++wpToken;
        wpAsked = artComing = true;
        wpShownId = id;
        wpShownAt = System.currentTimeMillis();
        final boolean useArtColours = prefs.getBoolean("art_colours", true);
        // through the picture lanes like the films' backdrops: first in line, and a newer one replaces it
        Img.load(this, uri, WALL_W, Img.Lane.HERO, this, backdropSlot, bm -> {
            if (token != wpToken) return;
            if (bm == null) { // can't be read: wpAsked stays, so the films come back when wallpapers go off
                artComing = false;
                return;
            }
            U.ART.execute(() -> {
                final Integer rawColor = useArtColours ? ArtColor.extract(bm) : null;
                final Bitmap glowBm = rawColor == null ? null : Shade.bakeGlow(Shade.GLOW_W, Shade.GLOW_H, ArtColor.asGlow(rawColor));
                final Tone.Levels t = sampleTone(bm);
                U.MAIN.post(() -> {
                    if (token != wpToken || wall == null || !wallpaperMode() || isDestroyed() || picturesAway()) return;
                    if (ambient && ambientArtShown) return; // the Art-Frame has the backdrop
                    showOnWall(bm, 0, null);
                    wpActive = true;
                    wpAsked = artComing = false;
                    if (root.getBackground() != null) root.setBackground(null);
                    setShadeLevel(1f);
                    setTextShade(t);
                    if (useArtColours) setAccent(rawColor, glowBm);
                    else lastArtRaw = null;
                });
            });
        });
    }

    /** Wallpapers added or removed on the phone, or this profile turned them on or off (Look & feel). */
    private void wallpapersChanged() {
        List<String> before = wallpapers;
        wallpapers = Wallpapers.ids(this);
        if (wallpaperMode()) {
            String added = null;
            for (String id : wallpapers) if (!before.contains(id)) added = id; // the newest upload
            if (picturesAway()) {
                // uploads while Home is away with its pictures let go: restorePictures shows the newest on return
                if (added != null) wpShownId = added;
                return;
            }
            if (added != null) showWallpaperId(added); // see it at once
            else if (!wpActive || !wallpapers.contains(wpShownId)) showWallpaper(false);
        } else if (leavingWallpapers(false, wpActive, wpAsked)) {
            leaveWallpapers();
        }
    }

    /** Wallpapers are off now and one is up or still on its way: back to the film (or Live TV) in focus. */
    static boolean leavingWallpapers(boolean wallpaperMode, boolean shown, boolean asked) {
        return !wallpaperMode && (shown || asked);
    }

    /** Back to the films and series after wallpapers: the backdrop of the title (or Live TV) in focus. */
    private void leaveWallpapers() {
        wpToken++;
        wpActive = false;
        wpAsked = false;
        artComing = false; // the wallpaper's; a film asked for now says so itself
        if ("svc:live".equals(heroKey)) showLiveBackdrop();
        else if (lastHero != null && !TextUtils.isEmpty(lastHero.art)) showBackdrop(lastHero.key, lastHero.art, heroToken);
    }

    /** The backdrop of the title (or service) in focus, once focus has rested on it. */
    private void showBackdrop(final Object key, final String art, final int token) {
        final Nuvio.Item title = titleOf(key);
        lastArt = art;
        lastArtTitle = title;
        artComing = true;
        U.MAIN.removeCallbacks(nextBackdrop); // the next one first waits for this one
        // Full-screen fades are the heaviest thing this GPU draws, so the backdrop only changes once
        // focus has rested; flicking along a row moves just the text. The colour glow follows after
        // the backdrop has finished fading, never at the same time.
        final boolean first = wall == null || !wall.hasImage();
        final boolean useArtColours = prefs.getBoolean("art_colours", true);
        final boolean brightSvc = prefs.getBoolean(U.P_BRIGHT_SVC, false)
                && key instanceof String && ((String) key).startsWith("svc:");
        U.MAIN.postDelayed(() -> {
            // Wallpapers turned on while this waited (a profile switch, Look & feel): asking now would take the
            // wallpaper's place in the shared slot and leave the old picture up (1.6.0-beta.5). Live TV's own picture
            // is up (the highlight moved there): a film's or service's never takes its place.
            if (token != heroToken || wallpaperMode() || liveHeroUp()) return;
            // Through the picture lanes (1.6.0-beta.3): first in line, from disk without waiting behind downloads,
            // a newer backdrop or wallpaper replaces this request, and a profile switch or Home closing drops it.
            final String instead = backdropFallback.get(art);
            final long now = android.os.SystemClock.elapsedRealtime();
            final boolean retry = instead == null || backdropFailures.retry(art, now);
            backdropPictures(art, instead, retry, new BackdropSource<Bitmap>() {
                @Override public void load(String url, boolean download, java.util.function.Consumer<Bitmap> done) {
                    Img.load(HomeActivity.this, url, WALL_W, Img.Lane.HERO, HomeActivity.this, backdropSlot, download, bm -> {
                        if (token == heroToken) done.accept(bm);
                    });
                }
                @Override public void show(Bitmap bm) {
                    U.ART.execute(() -> postBackdrop(bm, title, token, useArtColours, brightSvc));
                }
                @Override public void none() {
                    if (token == heroToken) artComing = false;
                }
            }, found -> {
                if (instead != null && (retry || found)) backdropFailures.record(art, now, found);
            });
        }, first ? 0 : 420);
    }

    /**
     * The Spotlight's next picture comes while the one before it is up (1.9.2), so it's there when the film changes:
     * exactly what {@link #showBackdrop} will ask for, after everything a screen waits for ({@link Img.Lane#AHEAD}).
     * It takes the second place the backdrops' cache has ({@link Img.Split}). On a low-RAM TV it's only downloaded, not
     * made ready in memory.
     */
    private void loadNextBackdrop() {
        if (!backdropAhead(isTrendKey(heroKey), trend.size(), wallpaperMode(), picturesAway() || !started, ambient)) return;
        final String art = heroArt(trend.get((trendIdx + 1) % trend.size()));
        if (TextUtils.isEmpty(art)) return;
        final String instead = backdropFallback.get(art);
        final long now = android.os.SystemClock.elapsedRealtime();
        final boolean retry = instead == null || backdropFailures.retry(art, now);
        if (U.lowRam(this)) {
            Img.toDisk(this, retry ? art : instead);
            return;
        }
        backdropPictures(art, instead, retry, new BackdropSource<Bitmap>() {
            @Override public void load(String url, boolean download, java.util.function.Consumer<Bitmap> done) {
                Img.load(HomeActivity.this, url, WALL_W, Img.Lane.AHEAD, HomeActivity.this, null, download, done::accept);
            }
            @Override public void show(Bitmap bm) {} // it waits in the cache
        }, found -> {
            if (instead != null && (retry || found)) backdropFailures.record(art, now, found);
        });
    }

    private final Runnable nextBackdrop = this::loadNextBackdrop;
    /** After the picture's own fade, and the colour glow that follows it. */
    private static final int NEXT_BACKDROP_MS = 1500;

    /** Whether the next film's picture is fetched ahead: only while the Spotlight is what you see and changes the backdrop. */
    static boolean backdropAhead(boolean spotlightUp, int films, boolean wallpapers, boolean away, boolean ambient) {
        return spotlightUp && films > 1 && !wallpapers && !away && !ambient;
    }

    /** The one full-screen picture on its way (a backdrop or a wallpaper): a newer request replaces it in the lanes. */
    private final Object backdropSlot = new Object();

    interface BackdropSource<T> {
        /** {@code url}'s picture, or null; {@code download} false: only one already on the TV. */
        void load(String url, boolean download, java.util.function.Consumer<T> done);
        void show(T picture);
        /** Neither the backdrop nor the poster is to be had: nothing is on its way any more. */
        default void none() {}
    }

    /**
     * The backdrop (from disk, or the network unless it failed in the last five minutes); the poster only when there
     * is none. Not the poster first: a 182 px poster shown full screen and then replaced is the blocky flash this
     * backdrop is meant to avoid, and HeroWall.show snaps a half-faded layer to full before the next fade.
     * {@code found} hears whether the backdrop itself came.
     */
    static <T> void backdropPictures(String primary, final String fallback, boolean retry, final BackdropSource<T> source,
                                     final java.util.function.Consumer<Boolean> found) {
        source.load(primary, retry, picture -> {
            if (picture != null) {
                source.show(picture);
                found.accept(true);
                return;
            }
            if (fallback == null) source.none();
            else source.load(fallback, true, poster -> { if (poster != null) source.show(poster); else source.none(); });
            found.accept(false);
        });
    }

    /** Bounded, memory-only retry suppression for optional public backdrops. */
    static final class BackdropFailures {
        static final long RETRY_MS = 5 * 60_000L;
        private final LinkedHashMap<String, Long> until = new LinkedHashMap<String, Long>(16, .75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<String, Long> e) { return size() > 48; }
        };
        synchronized boolean retry(String url, long now) {
            Long at = until.get(url);
            return at == null || now >= at;
        }
        synchronized void record(String url, long now, boolean found) {
            if (found) until.remove(url); else until.put(url, now + RETRY_MS);
        }
        synchronized int size() { return until.size(); }
    }

    private final BackdropFailures backdropFailures = new BackdropFailures();

    /** On U.ART; every UI publication retains the hero and lifecycle guards. */
    private void postBackdrop(final Bitmap bm, final Nuvio.Item title, final int token, boolean useArtColours, boolean brightSvc) {
        final Integer rawColor = useArtColours ? ArtColor.extract(bm) : null;
        final Bitmap glowBm = rawColor == null ? null : Shade.bakeGlow(Shade.GLOW_W, Shade.GLOW_H, ArtColor.asGlow(rawColor));
        final Tone.Levels t = sampleTone(bm);
        U.MAIN.post(() -> {
            if (token != heroToken || wallpaperMode() || picturesAway() || liveHeroUp()) return;
            artComing = false;
            if (wall != null) {
                showOnWall(bm, 0, title);
                wpActive = false;
                wpAsked = false;
                if (root.getBackground() != null) root.setBackground(null);
                setShadeLevel(brightSvc ? 0.55f : 1f);
                setTextShade(t);
                U.MAIN.removeCallbacks(nextBackdrop);
                U.MAIN.postDelayed(nextBackdrop, NEXT_BACKDROP_MS);
            }
            if (useArtColours) setAccent(rawColor, glowBm);
            else lastArtRaw = null;
        });
    }

    private void setShadeLevel(float level) {
        if (level == shadeLevel) return;
        shadeLevel = level;
        if (ambient || shade == null) return;
        shade.animate().cancel();
        shade.animate().alpha(level).setDuration(700).start();
        if (heroScrim != null) {
            heroScrim.animate().cancel();
            heroScrim.animate().alpha(heroScrimAlpha()).setDuration(700).start();
        }
    }

    /** The hero's scrim: full behind a brighter service wall, else as much as the backdrop's brightness asks. */
    private float heroScrimAlpha() {
        return Math.max(shadeLevel < 0.9f ? 1f : 0f, tone.hero);
    }

    /** The backdrop on screen changed: give the hero's text and the top bar the extra shade it needs (often none). */
    private void setTextShade(Tone.Levels t) {
        tone = t == null ? Tone.NONE : t;
        if (ambient) return;
        if (heroScrim != null) {
            heroScrim.animate().cancel();
            heroScrim.animate().alpha(heroScrimAlpha()).setDuration(700).start();
        }
        if (topScrim != null) {
            topScrim.animate().cancel();
            topScrim.animate().alpha(tone.top).setDuration(700).start();
        }
    }

    /** On the picture worker: how bright the picture is where Home's text goes, from a 48 x 27 copy. */
    private static Tone.Levels sampleTone(Bitmap bm) {
        try {
            Bitmap small = Bitmap.createScaledBitmap(bm, Tone.SAMPLE_W, Tone.SAMPLE_H, true);
            int[] px = new int[Tone.SAMPLE_W * Tone.SAMPLE_H];
            small.getPixels(px, 0, Tone.SAMPLE_W, 0, 0, Tone.SAMPLE_W, Tone.SAMPLE_H);
            if (small != bm) small.recycle();
            return Tone.of(px, Tone.SAMPLE_W, Tone.SAMPLE_H);
        } catch (Throwable t) {
            return Tone.NONE;
        }
    }

    /** Live TV's own red: all of Home takes it there, except the little TV on its tile and All apps' star (Kristof, 23 Dec). */
    static final int LIVE_RED = 0xFFFF5A5A;
    /** The last colour a film or wallpaper gave, null when it had none: the little TV's and the star's, also while Home is red (Kristof, 22 Dec). */
    private Integer liveSetRaw;

    /** The little TV's colour after Home got {@code raw}: that one, unless it's Live TV's red. */
    static Integer withoutLiveRed(Integer before, Integer raw) {
        return raw != null && raw == LIVE_RED ? before : raw;
    }

    /** What the little TV and All apps' star are drawn in. */
    private int liveSetColour() {
        boolean art = liveSetRaw != null && prefs.getBoolean("art_colours", true); // switched off: the theme's at once
        return art ? ArtColor.asAccent(liveSetRaw) : V.themeAccent;
    }

    /** The light's tail: the artwork's colour like the little TV's, so never Live TV's red; white when there is none. */
    private int lightColour() {
        return liveSetRaw == null || !prefs.getBoolean("art_colours", true) ? 0xFFFFFFFF : liveSetColour();
    }

    private void setAccent(Integer raw) { setAccent(raw, null); }

    private void setAccent(Integer raw, Bitmap prebakedGlow) {
        lastArtRaw = raw;
        V.artAccent = raw == null ? null : ArtColor.asAccent(raw);
        shade.set(V.BG, raw == null ? null : ArtColor.asGlow(raw), prebakedGlow, 700);
        heroLabel.setTextColor(V.cinemaAccent());
        heroProgFill.setBackground(V.shape(V.cinemaAccent(), 2, 0));
        liveSetRaw = withoutLiveRed(liveSetRaw, raw);
        if (allStar != null) allStar.setAccentColor(liveSetColour()); // the star follows the artwork (1.9.1)
        if (liveSet != null) liveSet.setAccentColor(liveSetColour());
        if (classicStar != null) classicStar.setAccentColor(classicStarColour(classicAll != null && classicAll.isFocused()));
        updateSpotDots();
        if (spotBtn != null) styleSpotBtn(spotBtn.hasFocus());
    }

    private boolean needsSetup() {
        return prefs != null && TextUtils.isEmpty(prefs.getString("tmdb_key", ""));
    }

    private void showGreeting() { showGreeting(false); }

    /** instant: put the greeting back at once (a restyle while it was showing), with the time of day brought up to date. */
    private void showGreeting(boolean instant) {
        String label, hi, line;
        if (needsSetup()) {
            label = Tr.s(R.string.hm_welcome);
            hi = Tr.s(R.string.hm_setup_title);
            line = Tr.s(R.string.hm_setup_line);
            if (spotBtnLabel != null) spotBtnLabel.setText(Tr.s(R.string.hm_setup_button));
            if (spotDots != null) spotDots.setVisibility(View.GONE);
        } else {
            Calendar cal = Calendar.getInstance();
            String name = prefs.getString(U.P_NAME, "");
            String greet = greeting(cal.get(Calendar.HOUR_OF_DAY));
            hi = TextUtils.isEmpty(name) ? greet : Tr.s(R.string.hm_greeting_name, greet, name);
            label = "Vesper";
            line = DateFormat.format(Tr.datePattern(Locale.getDefault(), "EEEE, d MMMM", "EEEEdMMMM"), new Date()).toString();
            if (spotBtnLabel != null) spotBtnLabel.setText(Tr.s(R.string.more_info));
            if (spotDots != null) spotDots.setVisibility(View.VISIBLE);
        }
        heroKey = null;
        if (instant) setHeroNow("greet", label, hi, null, line, 0, null, null, true);
        else setHero("greet", label, hi, null, line, 0, null, null);
        if (needsSetup() && spotBtn != null && !firstKeyDone) {
            defaultFocusId = spotBtn.getId();
            spotBtn.post(spotBtn::requestFocus);
        }
    }

    // ------------------------------------------------------------------ rows

    /** The grey text after a row heading ("on Nuvio", "because you liked …", "2 of 6"): big and light enough
     *  to read over bright backdrops. */
    private static final float EXTRA_SP = V.SMALL, EXTRA_ALPHA = 0.78f;

    private TextView header(LinearLayout block, String title) {
        LinearLayout h = U.row(this);
        h.setGravity(Gravity.BOTTOM);
        h.setPadding(V.px(EDGE), 0, V.px(EDGE), 0);
        h.addView(V.caps(this, title, 9.5f, U.alpha(V.TEXT, 0.85f)));
        TextView extra = V.text(this, "", EXTRA_SP, 500, U.alpha(V.TEXT, EXTRA_ALPHA));
        h.addView(extra, lp(U.WRAP, U.WRAP, 9, 0, 0, 0));
        block.addView(h);
        return extra;
    }

    // ------------------------------------------------------------------ shelf grid

    /**
     * Every shelf uses one grid: whole cards from the left margin to the right one, {@link #SHELF_GAP} apart,
     * then the same peek of the next card in the right margin. {@link #CARD_PAD} is the frame around poster and
     * service art that holds the focus ring; rows of such cards start that much earlier so the art itself lines
     * up with the row headings.
     */
    static final float SHELF_GAP = 12, CARD_PAD = 3;

    /** Width between the two side margins, in px. */
    static int shelfW() { return V.px(960) - 2 * V.px(EDGE); }

    /** Poster and service art width in px: as many whole ~112 dp cards as fit between the margins (7 on most TVs). */
    static int tileW() {
        int w = shelfW(), gap = V.dp(SHELF_GAP);
        int n = Math.max(1, Math.round((w + gap) / (float) (V.dp(112) + gap)));
        return (w - (n - 1) * gap) / n;
    }

    private static int tileH() { return Math.round(tileW() * 9f / 16f); }

    /** Continue watching card width in px: four whole cards between the margins, three at Large (their titles need the room). */
    static int cwW() {
        int n = Math.min(4, V.across(4));
        return (shelfW() - (n - 1) * V.dp(SHELF_GAP)) / n;
    }

    /**
     * Loads {@code uri} into {@code iv}. A picture already in memory shows at once (no flicker when a shelf is
     * rebuilt); one that has to come from disk or the network fades in instead of popping in.
     */
    private void loadArt(final ImageView iv, final String uri, final int reqW) {
        loadArt(iv, uri, reqW, null);
    }

    /** {@code instead}: the picture for when there is none at {@code uri} (null: the card stays as it is). */
    private void loadArt(final ImageView iv, String uri, final int reqW, String instead) {
        if (instead != null && !backdropFailures.retry(uri, android.os.SystemClock.elapsedRealtime())) { // not there a moment ago
            uri = instead;
            instead = null;
        }
        if (!cardArt.containsKey(iv)) iv.addOnAttachStateChangeListener(artInRow);
        cardArt.put(iv, new Object[] {uri, reqW, instead});
        artFailed.remove(iv);
        if (picturesAway()) return; // a card filled while Home is away gets its picture in restorePictures
        if (!iv.isAttachedToWindow()) {
            // A new card, not in its row yet. In memory, it shows at once; else it asks once it's in its row
            // (artInRow), so cards further along wait their turn and can be dropped. Before 1.6.0-beta.3 every new
            // card asked as if it were on screen.
            Bitmap hit = Img.cached(uri, reqW);
            if (hit != null) {
                Img.forget(iv);
                iv.setImageBitmap(hit);
            }
            return;
        }
        askArt(iv, uri, reqW);
    }

    /**
     * A card's way into and out of its row: in it, it asks for its picture if it has none (its place in the row says
     * how soon); taken off (refilled, another side, another profile), it lets go of what it asked for.
     */
    private final View.OnAttachStateChangeListener artInRow = new View.OnAttachStateChangeListener() {
        @Override public void onViewAttachedToWindow(View v) {
            Object[] want = cardArt.get(v);
            if (want == null || !(v instanceof ImageView) || ((ImageView) v).getDrawable() != null || artFailed.containsKey(v)) return;
            askArt((ImageView) v, (String) want[0], (Integer) want[1]);
        }

        @Override public void onViewDetachedFromWindow(View v) {
            Img.forget(v);
        }
    };

    private void askArt(final ImageView iv, String uri, int reqW) {
        if (picturesAway()) return;
        final int gen = pictureGen;
        final boolean[] later = {false};
        // cards on screen first; ones further along their row wait, and may be dropped until their row scrolls there
        Img.load(this, uri, reqW, cardPrio(iv), this, iv, b -> {
            Object[] want = cardArt.get(iv);
            if (b == null && want != null && want[2] != null && uri.equals(want[0])) { // no wide picture: the poster
                backdropFailures.record(uri, android.os.SystemClock.elapsedRealtime(), false);
                loadArt(iv, (String) want[2], reqW);
                return;
            }
            if (b == null) artFailed.put(iv, Boolean.TRUE); // a broken link: not asked for again on every scroll
            // asked for before Home let go of its pictures: restorePictures asks again when it's back
            if (b == null || gen != pictureGen || picturesAway()) return;
            iv.setImageBitmap(b);
            if (later[0]) fadeIn(iv);
        });
        later[0] = true;
    }

    /** Cards whose picture couldn't be had (no answer from its link). */
    private final Map<ImageView, Boolean> artFailed = new WeakHashMap<>();

    /** How soon a card's picture is wanted: on screen, or further along its row (see Img.Lane#cardPrio). */
    private static int cardPrio(View iv) {
        View child = iv;
        android.view.ViewParent parent = iv.getParent();
        while (parent instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) parent;
            if (g.getParent() instanceof AnchoredRow) {
                AnchoredRow hs = (AnchoredRow) g.getParent();
                boolean laidOut = hs.getWidth() > 0 && child.getWidth() > 0;
                int sx = hs.getScrollX();
                boolean visible = laidOut && Img.Lane.onScreen(child.getLeft(), child.getRight(), sx, sx + hs.getWidth(), hs.getWidth() / 3);
                return Img.Lane.cardPrio(laidOut, visible, g.indexOfChild(child));
            }
            child = g;
            parent = g.getParent();
        }
        return Img.Lane.SHOWN;
    }

    /** A row came to rest: cards now on screen that still have no picture ask for it (again), on screen first. */
    private void refillRow(AnchoredRow hs) {
        if (picturesAway() || !hs.isAttachedToWindow()) return;
        for (Map.Entry<ImageView, Object[]> e : new ArrayList<>(cardArt.entrySet())) {
            ImageView iv = e.getKey();
            if (iv == null || iv.getDrawable() != null || artFailed.containsKey(iv) || !iv.isAttachedToWindow()) continue;
            if (!isInside(iv, hs) || cardPrio(iv) != Img.Lane.SHOWN) continue;
            loadArt(iv, (String) e.getValue()[0], (Integer) e.getValue()[1], (String) e.getValue()[2]);
        }
    }

    private static boolean isInside(View v, View ancestor) {
        for (android.view.ViewParent p = v.getParent(); p instanceof View; p = p.getParent()) if (p == ancestor) return true;
        return false;
    }

    private static void fadeIn(View v) {
        v.setAlpha(0f);
        v.animate().alpha(1f).setDuration(V.FADE_MS).start();
    }

    /**
     * A shelf row. {@code gapDp} is the visible gap between cards; {@code insetDp} the frame around each card
     * (see {@link #CARD_PAD}). The right padding leaves room for the last card's margin, so a row scrolled to its
     * end stops with the last card on the right margin.
     */
    private LinearLayout row(LinearLayout block, float gapDp, float insetDp) {
        final AnchoredRow hs = new AnchoredRow(this);
        hs.onSettled = () -> refillRow(hs);
        hs.setSmoothScrollingEnabled(!reducedMotion);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setHorizontalFadingEdgeEnabled(true);
        // The fade covers just the peek in the margin, so whole cards are never dimmed.
        hs.setFadingEdgeLength(Math.max(V.dp(8), V.px(EDGE) - V.dp(SHELF_GAP)));
        hs.setFocusable(false);
        hs.setClipToPadding(false);
        LinearLayout r = U.row(this);
        int inset = V.dp(insetDp), margin = V.dp(gapDp) - 2 * inset;
        r.setPadding(V.px(EDGE) - inset, V.dp(6), Math.max(0, V.px(EDGE) - inset - margin), V.dp(8));
        r.setClipChildren(false);
        r.setTag(margin);
        hs.addView(r, new FrameLayout.LayoutParams(U.WRAP, U.WRAP));
        block.addView(hs, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
        return r;
    }

    private void buildContinue(ViewGroup col) {
        cwBlock = U.col(this);
        LinearLayout h = U.row(this);
        h.setGravity(Gravity.BOTTOM);
        h.setPadding(V.px(EDGE), 0, V.px(EDGE), 0);
        cwName = V.caps(this, continueName(), 9.5f, U.alpha(V.TEXT, 0.85f));
        h.addView(cwName);
        cwCount = V.text(this, "", EXTRA_SP, 500, U.alpha(V.TEXT, EXTRA_ALPHA));
        h.addView(cwCount, lp(U.WRAP, U.WRAP, 9, 0, 0, 0));
        cwBlock.addView(h);
        cwHead = h;
        cwRow = row(cwBlock, SHELF_GAP, 0);
        cwTail = space(8);
        cwBlock.addView(cwTail);
        col.addView(cwBlock, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
        cwBlock.setVisibility(View.GONE);
    }

    /** One shelf for the Watchlist and For you; a switch tile at its start flips between them. */
    private void buildWatchlist(ViewGroup col) {
        wlBlock = U.col(this);
        wlExtra = header(wlBlock, Tr.s(R.string.hm_watchlist));
        wlExtra.setText(Tr.s(R.string.hm_saved));
        // One line, so a long "because you liked …" can't make the shelf jump.
        wlExtra.setSingleLine(true);
        wlExtra.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout h = (LinearLayout) wlBlock.getChildAt(wlBlock.getChildCount() - 1);
        wlTitle = (TextView) h.getChildAt(0);
        oneLine(wlTitle);
        wlRow = row(wlBlock, SHELF_GAP, CARD_PAD);
        wlTail = space(6);
        wlBlock.addView(wlTail);
        col.addView(wlBlock, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
        wlBlock.setVisibility(View.GONE);
    }

    /**
     * A shelf's title of someone's own choosing, an add-on list's or a collection's, can be long: one line, so the shelf
     * keeps its height. setSingleLine swaps out the all-caps the other shelf titles have, so that's put back after it.
     */
    private static void oneLine(TextView title) {
        title.setSingleLine(true);
        title.setAllCaps(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setMaxWidth(V.dp(380));
    }

    private void buildServices(ViewGroup col) {
        svcBlock = U.col(this);
        svcSub = header(svcBlock, Tr.s(R.string.hm_services));
        showPlayerName();
        svcRow = row(svcBlock, SHELF_GAP, CARD_PAD);
        col.addView(svcBlock, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
    }

    private void buildApps(LinearLayout col) {
        LinearLayout block = U.col(this);
        appsRow = row(block, 10, 0);
        col.addView(block, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
    }

    /** Cinema Dock: centered Apple Liquid Glass dock at rest; press Down to slide up Continue Watching & Streaming Services. */
    private void buildCinemaDock(LinearLayout col) {
        FrameLayout area = new FrameLayout(this);
        area.setClipChildren(false);
        area.setClipToPadding(false);

        dockArea = U.col(this);
        dockArea.setGravity(Gravity.CENTER_HORIZONTAL);
        dockArea.setClipChildren(false);
        dockArea.setClipToPadding(false);

        FrameLayout dockWrap = new FrameLayout(this);
        dockWrap.setClipChildren(false);
        dockWrap.setClipToPadding(false);

        LinearLayout dockPill = U.row(this);
        dockPill.setGravity(Gravity.CENTER_VERTICAL);
        dockPill.setPadding(V.dp(Dock.END), V.dp(7), V.dp(Dock.END), V.dp(7));
        dockPill.setBackground(Finish.dock(dockPill, V.dpf(20), new Glass.Panel(dockPill, V.dp(20) / U.k, 0x0A0C121A, 34)));
        dockPill.setElevation(0f);
        dockPill.setClipChildren(false);
        dockPill.setClipToPadding(false);

        dockRow = U.row(this);
        dockRow.setGravity(Gravity.CENTER_VERTICAL);
        dockRow.setClipChildren(false);
        dockRow.setClipToPadding(false);
        dockPill.addView(dockRow, new LinearLayout.LayoutParams(U.WRAP, U.WRAP));
        dockWrap.addView(dockPill, new FrameLayout.LayoutParams(U.WRAP, U.WRAP));

        // Soft frosted ice-white top glow drawn over the dock's full rounded geometry (inset inside the hairline rim)
        // so the top-left and top-right curves match Glass.Panel's exact 20dp radius pixel-for-pixel.
        final float dockR = V.dp(20);
        final float frostH = V.dpf(18);
        final float rimInset = Math.max(1f, U.f(0.95f));
        final android.graphics.drawable.Drawable snow = new android.graphics.drawable.Drawable() {
            private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            private final android.graphics.RectF rf = new android.graphics.RectF();
            private int alpha = 0;
            private int lastH = -1;
            @Override public void draw(android.graphics.Canvas c) {
                if (alpha <= 0) return;
                android.graphics.Rect b = getBounds();
                if (b.width() <= 0 || b.height() <= 0) return;
                if (lastH != b.height()) {
                    lastH = b.height();
                    p.setShader(new android.graphics.LinearGradient(0, b.top, 0, b.top + frostH,
                            new int[] {0x40EEF6FF, 0x1ADCEEFF, 0x05DCEEFF, 0x00DCEEFF},
                            new float[] {0f, 0.36f, 0.72f, 1f}, android.graphics.Shader.TileMode.CLAMP));
                }
                p.setAlpha(alpha);
                rf.set(b.left + rimInset, b.top + rimInset, b.right - rimInset, b.bottom - rimInset);
                float r = Math.max(0f, dockR - rimInset);
                c.drawRoundRect(rf, r, r, p);
            }
            @Override public void setAlpha(int a) { alpha = a; invalidateSelf(); }
            @Override public void setColorFilter(android.graphics.ColorFilter cf) { p.setColorFilter(cf); }
            @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
        };
        dockPill.getOverlay().add(snow);
        dockPill.addOnLayoutChangeListener((v, left, top, right, bottom, ol, ot, or, ob) ->
                snow.setBounds(0, 0, Math.max(0, right - left), Math.max(0, bottom - top)));
        dockSnow = snow;
        dockPillView = dockPill;

        dockArea.addView(dockWrap, new LinearLayout.LayoutParams(U.WRAP, U.WRAP));

        dockCaption = V.text(this, "\u2193  " + Tr.s(R.string.hm_cw) + " \u00b7 " + Tr.s(R.string.hm_services), 9.5f, 500, U.alpha(V.TEXT, 0.78f));
        dockCaption.setGravity(Gravity.CENTER);
        dockCaption.setShadowLayer(V.dpf(8), 0, V.dpf(1.5f), 0xB3000000);
        dockArea.addView(dockCaption, lp(U.WRAP, U.WRAP, 0, 8, 0, 0));

        area.addView(dockArea, U.flp(U.MATCH, U.WRAP, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));

        shelvesBox = U.col(this);
        shelvesBox.setClipChildren(false);
        shelvesBox.setClipToPadding(false);
        if (allShelves) {
            // One above the other, as in 1.7.2: an empty one takes no room. The line for a next shelf is only there
            // when they don't all fit (1.9.2, your collections).
            buildContinue(shelvesBox);
            buildWatchlist(shelvesBox);
            buildServices(shelvesBox);
            // Also as in 1.7.2: no heading over Continue watching (its cards say what they are, and the title above
            // them is the one you're on), and Classic's tighter gaps. That room keeps the title full size at Large.
            cwHead.setVisibility(View.GONE);
            setSpace(cwTail, 4);
            setSpace(wlTail, 3);
            cwBlock.setGravity(Gravity.BOTTOM); // made as high as the others, its cards stay on the row under it (placeStack)
            buildCollections();
            buildShelfCue();
        } else {
            buildOneShelfPlace();
        }
        shelvesBox.setVisibility(View.GONE);
        shelvesBox.setAlpha(0f);
        area.addView(shelvesBox, U.flp(U.MATCH, U.WRAP, Gravity.BOTTOM));

        col.addView(area, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
    }

    /** One shelf at a time (1.8.0): the three share one place, with the line naming the next one under them. */
    private void buildOneShelfPlace() {
        // The shelves share one place: as high as the highest, so the film above and the line below never shift.
        FrameLayout place = new FrameLayout(this);
        buildContinue(place);
        buildWatchlist(place);
        buildServices(place);
        for (int i = 0; i < place.getChildCount(); i++) { // their cards stand on one line, however high they are
            ((FrameLayout.LayoutParams) place.getChildAt(i).getLayoutParams()).gravity = Gravity.BOTTOM;
        }
        setSpace(cwTail, 0); // room for the shelf under them, in Classic
        setSpace(wlTail, 0);
        shelvesBox.addView(place, new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
        buildShelfCue();
    }

    /** The line under the shelves, naming the next one. */
    private void buildShelfCue() {
        shelfCue = V.text(this, "", 9.5f, 500, U.alpha(V.TEXT, 0.78f));
        shelfCue.setGravity(Gravity.CENTER);
        V.ellipsize(shelfCue); // an add-on list's name can be long
        shelfCue.setShadowLayer(V.dpf(8), 0, V.dpf(1.5f), 0xB3000000);
        shelvesBox.addView(shelfCue, lp(U.MATCH, U.WRAP, 120, 6, 120, 0));
    }

    /** All the dock's shelves at once: a row for each of your collections (1.9.2), after your lists and before the services. */
    private void buildCollections() {
        for (Folders.Shelf s : collections) {
            LinearLayout block = U.col(this);
            header(block, s.title);
            oneLine((TextView) ((ViewGroup) block.getChildAt(0)).getChildAt(0));
            coRows.add(row(block, SHELF_GAP, CARD_PAD));
            block.addView(space(3)); // as under the Watchlist here
            block.measure(0, 0);
            stackHigh = block.getMeasuredHeight() + tileH() + 2 * V.dp(CARD_PAD); // with its cards
            block.setVisibility(View.GONE);
            shelvesBox.addView(block, shelvesBox.indexOfChild(svcBlock), new LinearLayout.LayoutParams(U.MATCH, U.WRAP));
        }
    }

    /** Which shelves have something in them, top to bottom (ShelfStage's order); your collections go with your lists. */
    private boolean[] filledShelves() {
        return new boolean[] {cwHas, wlHas || !coRows.isEmpty(), svcRow != null && svcRow.getChildCount() > 0};
    }

    /** Every row with something in it, top to bottom, on screen or waiting its turn (1.9.2). */
    private List<LinearLayout> stackRows() {
        List<LinearLayout> out = new ArrayList<>();
        if (cwHas) out.add(cwRow);
        if (wlHas) out.add(wlRow);
        out.addAll(coRows);
        if (svcRow != null && svcRow.getChildCount() > 0) out.add(svcRow);
        return out;
    }

    /** Classic, and all the dock's shelves at once: the rows on screen with something in them, top to bottom. */
    private List<LinearLayout> visibleShelves() {
        List<LinearLayout> out = new ArrayList<>();
        for (LinearLayout r : stackRows()) if (r.getChildCount() > 0 && (!allShelves || blockOf(r).getVisibility() == View.VISIBLE)) out.add(r);
        return out;
    }

    /** The content shelves' rows there are now, on screen or not, empty or not. */
    private List<LinearLayout> shelfRows() {
        List<LinearLayout> out = new ArrayList<>();
        if (cwRow != null) out.add(cwRow);
        if (wlRow != null) out.add(wlRow);
        out.addAll(coRows);
        if (svcRow != null) out.add(svcRow);
        return out;
    }

    /** Those, and Classic's apps. */
    private List<LinearLayout> cardRows() {
        List<LinearLayout> out = shelfRows();
        if (appsRow != null) out.add(appsRow);
        return out;
    }

    /** What a row of cards sits in, its heading included. */
    private static View blockOf(LinearLayout row) { return (View) row.getParent().getParent(); }

    private LinearLayout shelfRow(int shelf) {
        return shelf == ShelfStage.CONTINUE ? cwRow : shelf == ShelfStage.WATCHLIST ? wlRow : shelf == ShelfStage.SERVICES ? svcRow : null;
    }

    private LinearLayout shelfBlock(int shelf) {
        return shelf == ShelfStage.CONTINUE ? cwBlock : shelf == ShelfStage.WATCHLIST ? wlBlock : shelf == ShelfStage.SERVICES ? svcBlock : null;
    }

    /**
     * Where focus belongs on the shelves: over the Cinema Dock the open shelf's card (none on the dock), in Classic and
     * with all the dock's shelves at once the top row's.
     */
    private View firstShelfItem() {
        if (cinemaDock && !allShelves) {
            LinearLayout row = shelfRow(stage.open());
            if (row == null) return null;
            List<String> tags = new ArrayList<>();
            List<View> cards = focusableCards(row, tags);
            int i = stage.card(tags, WL_SWITCH);
            return i < 0 ? null : cards.get(i);
        }
        List<LinearLayout> shelves = visibleShelves();
        if (shelves.isEmpty()) return null;
        LinearLayout top = shelves.get(0);
        if (top == wlRow && top.getChildCount() > 1 && WL_SWITCH.equals(top.getChildAt(0).getTag())) {
            return top.getChildAt(1);
        }
        return top.getChildAt(0);
    }

    /**
     * A key while a shelf is on screen over the Cinema Dock; true when it's done. Up and Down go by the shelf that's
     * open, wherever focus is: the other shelves are out of sight, so Android's own search can't find them, and a
     * quick second press comes before the first one's card has focus. Left, Right and OK from anywhere else only bring
     * focus back to the shelf. The top bar (Search closes onto it) keeps its own way down.
     */
    private boolean shelfKey(int code, View f) {
        if (topBarBtns.contains(f)) return false;
        if (code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN) {
            moveShelf(code == KeyEvent.KEYCODE_DPAD_DOWN);
            return true;
        }
        if (f != null && f.getParent() == shelfRow(stage.open())) return false;
        if (!isDpad(code) && code != KeyEvent.KEYCODE_DPAD_CENTER && code != KeyEvent.KEYCODE_ENTER) return false;
        View card = firstShelfItem();
        if (card != null) card.requestFocus();
        return true;
    }

    /**
     * A key while all the shelves are on screen over the Cinema Dock (1.8.2); true when it's done. Up from the top row
     * goes back to the dock, Down on the bottom row stays; between rows Classic's columns take over (moveByColumn, with
     * 1.8.1's Down at Compact). A key from anywhere else (focus parked during a refill) brings focus back to the rows.
     */
    private boolean stackKey(int code, View f) {
        if (topBarBtns.contains(f)) return false;
        List<LinearLayout> rows = stackRows();
        int at = f == null ? -1 : rows.indexOf(f.getParent());
        if (at < 0) {
            if (!isDpad(code) && code != KeyEvent.KEYCODE_DPAD_CENTER && code != KeyEvent.KEYCODE_ENTER) return false;
            View card = firstShelfItem();
            if (card != null) card.requestFocus();
            return true;
        }
        if (code == KeyEvent.KEYCODE_DPAD_UP && at == 0) {
            setShelvesOpen(false, true);
            return true;
        }
        if (code == KeyEvent.KEYCODE_DPAD_DOWN && at == rows.size() - 1) return true;
        if (code == KeyEvent.KEYCODE_DPAD_UP) bringRow(rows.get(at - 1), false);
        else if (code == KeyEvent.KEYCODE_DPAD_DOWN) bringRow(rows.get(at + 1), true);
        return false;
    }

    /** The row you're going to comes on screen, if it was waiting (1.9.2): the rows move up a place, or down, and it slides in with them. */
    private void bringRow(LinearLayout to, boolean down) {
        if (blockOf(to).getVisibility() == View.VISIBLE) return;
        placeStack(to);
        for (LinearLayout row : visibleShelves()) {
            View block = blockOf(row);
            block.animate().cancel();
            block.setTranslationY((down ? stackHigh : -stackHigh) * shelfRise());
            if (row == to) block.setAlpha(0f);
            block.animate().alpha(1f).translationY(0f).setDuration(lastDpadRun ? 110 : 200).setInterpolator(new DecelerateInterpolator(1.5f)).start();
        }
    }

    /**
     * All the dock's shelves at once: as many rows on screen as fit ({@link ShelfStage#fits}). With your collections there
     * can be more (1.9.2): the others wait above and below, and come by as you go Up or Down, the line under the rows
     * naming the next one. {@code to}: the row you're going to; null: you stay where you are. A collection's folders are
     * made as its row comes on screen and go with it: twenty rows of pictures at once are too much for a small TV.
     */
    private void placeStack(LinearLayout to) {
        List<LinearLayout> rows = stackRows();
        View f = getCurrentFocus();
        int at = to != null ? rows.indexOf(to) : f == null ? -1 : rows.indexOf(f.getParent());
        int was = stackTop == null ? 0 : rows.contains(stackTop) ? rows.indexOf(stackTop) : stackAt;
        int fits = ShelfStage.fits(!coRows.isEmpty(), V.size(this) == V.LARGE);
        int top = ShelfStage.top(rows.size(), fits, was, at), next = top + fits;
        boolean more = rows.size() > fits;
        stackAt = top;
        stackTop = top == 0 ? null : rows.get(top);
        for (LinearLayout row : shelfRows()) {
            int i = rows.indexOf(row), c = coRows.indexOf(row);
            boolean on = i >= top && i < next;
            View block = blockOf(row);
            if (c >= 0 && !on) row.removeAllViews();
            if (c >= 0 && on && row.getChildCount() == 0) {
                for (Folders.Folder folder : collections.get(c).folders) addToRow(row, makeFolderTile(collections.get(c), folder));
                V.unclip(row);
            }
            if (!on) { // not halfway its slide when it's back
                block.animate().cancel();
                block.setAlpha(1f);
                block.setTranslationY(0f);
            }
            int want = on ? View.VISIBLE : View.GONE;
            if (block.getVisibility() != want) block.setVisibility(want);
        }
        for (LinearLayout row : shelfRows()) blockOf(row).setMinimumHeight(more ? stackHigh : 0);
        cwHead.setVisibility(more ? View.VISIBLE : View.GONE); // there's room for it then
        shelfCue.setVisibility(!more ? View.GONE : next < rows.size() ? View.VISIBLE : View.INVISIBLE);
        if (next < rows.size()) shelfCue.setText("\u2193  " + rowName(rows.get(next)));
    }

    /** What a row under another is called: a collection, your lists' shelf or the services. */
    private String rowName(LinearLayout row) {
        int c = coRows.indexOf(row);
        return c >= 0 ? collections.get(c).title : row == wlRow ? sideName(wlSide) : Tr.s(R.string.hm_services);
    }

    /** Up or Down on the open shelf: straight to the next one that has something, or back to the dock. */
    private void moveShelf(boolean down) {
        LinearLayout row = shelfRow(stage.open());
        View f = getCurrentFocus();
        if (f != null && f.getParent() == row) {
            stage.keep(f.getTag() instanceof String ? (String) f.getTag() : null, focusableCards(row, null).indexOf(f));
        }
        int turn = stage.turn(), to = stage.move(filledShelves(), down);
        if (to == ShelfStage.DOCK) setShelvesOpen(false, true);
        else if (stage.turn() != turn) showShelf(down, true); // another shelf, or another list on its own shelf
    }

    /**
     * Each list on its own shelf (1.9.2): the row is filled with the list that's to be on screen, if it holds another
     * one; true when it was. Only between two lists, and once more after you left from the last one: next to another
     * shelf the row already holds the list you come to.
     */
    private boolean bringList() {
        if (stage.open() != ShelfStage.WATCHLIST || stage.list() == null || stage.list().equals(rowShelf())) return false;
        HeldFocus held = holdFocus(cwRow, svcRow); // the shelf you come from goes out of sight in the refill
        try {
            takeWaitingLists();
            fillWatchlist();
            V.unclip(wlRow);
        } finally {
            releaseFocus(held);
        }
        return true;
    }

    /** Puts the stage's shelf on screen in place of the one before; {@code focus}: on the card you were on there. */
    private void showShelf(boolean down, boolean focus) {
        if (focusRing != null) focusRing.hide(0); // it comes up with its new card, not gliding there from a shelf that's gone
        if (bringList() && stage.open() == ShelfStage.DOCK) return; // what was waiting took the last list away
        View block = shelfBlock(stage.open());
        block.setVisibility(View.VISIBLE);
        View card = focus ? firstShelfItem() : null;
        // First the focus, then the other shelf goes: hidden with the focus in it, Android would put that on Search.
        if (card != null) focusNow(card);
        placeShelves();
        block.animate().cancel();
        block.setAlpha(0f);
        block.setTranslationY(V.dpf(down ? 12 : -12) * shelfRise());
        block.animate().alpha(1f).translationY(0f).setDuration(200).setInterpolator(new DecelerateInterpolator(1.5f)).start();
    }

    /**
     * On screen: in Classic every row with titles; over the Cinema Dock only the open shelf. The others wait behind
     * it, laid out but out of sight (going there is instant, and the place keeps its height); an empty one takes no
     * room. All the dock's shelves at once (1.8.2) have their own way ({@link #placeStack}). On the dock nothing
     * changes: opening the shelves comes here again.
     */
    private void placeShelves() {
        if (cinemaDock && !shelvesOpen) return;
        if (allShelves) {
            placeStack(null);
            return;
        }
        boolean[] filled = filledShelves();
        for (int i = 0; i < filled.length; i++) {
            View block = shelfBlock(i);
            // Classic's services row is always there, unless you switched it off (1.9.2)
            boolean has = filled[i] || (!cinemaDock && i == ShelfStage.SERVICES && prefs.getBoolean(U.P_SERVICES, true));
            int want = !has ? View.GONE : !cinemaDock || i == stage.open() ? View.VISIBLE : View.INVISIBLE;
            if (block.getVisibility() != want) block.setVisibility(want);
        }
        if (shelfCue != null) {
            String list = stage.listBelow(); // the next one with a shelf of its own (1.9.2)
            int next = list != null ? ShelfStage.WATCHLIST : ShelfStage.next(filled, stage.open(), true);
            shelfCue.setVisibility(next == ShelfStage.DOCK ? View.INVISIBLE : View.VISIBLE);
            if (next != ShelfStage.DOCK) { // never Continue watching: nothing comes before it
                shelfCue.setText("\u2193  " + (next == ShelfStage.WATCHLIST ? sideName(list != null ? list : wlSide) : Tr.s(R.string.hm_services)));
            }
        }
    }

    /**
     * A row was filled again. It never brings another shelf on screen, unless the open one has nothing left: then the
     * next one, the one before, or the dock. Focus is left to whoever held it for the refill.
     */
    private void shelvesChanged() {
        if (cinemaDock && shelvesOpen && allShelves) {
            // all of them at once: the dock only when none has anything left; focus stays with the refill's own hold
            if (ShelfStage.next(filledShelves(), ShelfStage.DOCK, true) == ShelfStage.DOCK) {
                setShelvesOpen(false, true);
                return;
            }
        } else if (cinemaDock && shelvesOpen) {
            int was = stage.open(), now = stage.settle(filledShelves());
            if (now == ShelfStage.DOCK) {
                setShelvesOpen(false, true);
                return;
            }
            if (now != was) {
                showShelf(now > was, false);
                return;
            }
        }
        placeShelves();
    }

    /** Focus to {@code target} at once, so the next key already starts there; if it can't have it yet, after the next layout. */
    private void focusNow(View target) {
        focusAsk++;
        if (!target.requestFocus()) focusSoon(target);
    }

    /** Counts requests for focus: only the newest one that's still waiting goes ahead. */
    private int focusAsk;

    /**
     * Focus to {@code target} after the next layout, unless a newer request or a sheet came first, or a key that
     * brought it back already. Never to a card that's out of sight by then: if its row was filled again, to the
     * card that took its place.
     */
    private void focusSoon(final View target) {
        final int ask = ++focusAsk;
        target.post(() -> {
            if (ask != focusAsk || sheetOpen() || focusInPlace()) return;
            View t = target.isShown() ? target : shelvesOpen ? firstShelfItem() : null;
            if (t != null) t.requestFocus();
        });
    }

    /** Focus is where the remote is at work: on the open shelf (any of them, with all at once), or on the dock. */
    private boolean focusInPlace() {
        View f = getCurrentFocus();
        if (f == null) return false;
        if (shelvesOpen && allShelves) return visibleShelves().contains(f.getParent());
        return f.getParent() == (shelvesOpen ? shelfRow(stage.open()) : dockRow);
    }

    /** The stage's turn when the menu on screen came up: another one by the time it closes means the shelf changed under it. */
    private int menuTurn;

    /**
     * A menu came up or closed. It gives focus back to the card it was opened from, but that can be gone by then
     * (removed, or its row was filled again): the open shelf's card instead, or the dock when the last shelf went.
     */
    private void menuChanged() {
        updateAtmospherePause();
        if (glassMenu.isOpen()) {
            menuTurn = stage.turn();
            return;
        }
        // whichever menu it was (its own, or the update notice that came up over it), and however it went: the pill at
        // the top left lets go, unless the highlight came back to it or a menu opened again
        U.MAIN.post(() -> {
            if (songCap != null && !songCap.hasFocus() && !glassMenu.isOpen()) pillLetGo(songCap);
        });
        if (!cinemaDock) return;
        U.MAIN.post(() -> {
            if (ambient || sheetOpen() || focusInPlace()) return;
            // the shelf is the same, and the menu was one of the dock, More info or the top bar: focus is fine there
            if (menuTurn == stage.turn() && (!shelvesOpen || topBarBtns.contains(getCurrentFocus()))) return;
            View t = shelvesOpen ? firstShelfItem() : dockStart();
            if (t != null) t.requestFocus();
        });
    }

    /** Where focus goes on the dock when the shelves close. */
    private View dockStart() {
        return dockRow != null && dockRow.getChildCount() > 0 ? dockRow.getChildAt(0) : spotBtn;
    }

    /**
     * Live TV (or a service) still on its way while a film's title is up ({@code shown}): the highlight came back to the
     * films first, along the dock or up to More info. The one coming is called off and the film comes back whole, its
     * picture over the one Live TV may have put up already (1.9.0, Codex's recheck and second recheck).
     */
    static boolean callOffComing(Object shown, Object pending) {
        return isTrendKey(shown) && pending != null && !isTrendKey(pending);
    }

    /**
     * Back on the title still up ({@code shown}) before Live TV's title came, Live TV having put its picture up at
     * once: the title is shown again whole, its picture over Live TV's (Classic's shelves; Codex's fifth recheck).
     */
    static boolean backBeforeLive(Object shown, Object pending, Object coming) {
        return coming != null && coming.equals(shown) && "svc:live".equals(pending);
    }

    /** Restores Spotlight hero & backdrop whenever returning from Live TV or Shelves to the Cinema Dock. */
    private void restoreSpotlightIfNeeded() {
        // no films (no key, offline): Live TV's picture and its red go when you leave it for the dock, as Home looks
        // without films; your wallpaper stays (sweep, 21 Dec; Codex's fifth recheck)
        if (trend.isEmpty()) {
            if (liveHeroUp()) {
                showGreeting();
                if (!wallpaperMode()) {
                    if (wall != null) wall.release();
                    setAccent(null);
                }
            }
            return;
        }
        if (callOffComing(heroKey, pendingHeroKey)) heroKey = null; // the film comes back whole
        boolean onTrend = heroKey instanceof String && ((String) heroKey).startsWith("trend:");
        if (!onTrend) {
            showTrend(trendIdx); // with a fresh countdown (1.9.0), on All apps too (1.9.1)
            if (spotRow != null) spotRow.setVisibility(View.VISIBLE);
        } else {
            spotArm(true); // the highlight moved along the dock: a fresh countdown, so a film never flips under your thumb
        }
    }

    /**
     * The title is compact over the Classic layout's four rows, and over all the Cinema Dock's shelves at once (1.8.2,
     * as in 1.7.2). One shelf over the Cinema Dock leaves room enough for it at full size.
     */
    private boolean heroCompact() { return classicFull || (allShelves && shelvesOpen); }

    /** The title's logo: smaller when the title is compact. */
    private int heroLogoMax(boolean trend) { return heroCompact() ? 50 : (trend ? 86 : 92); }

    private void sizeHeroTitle(CharSequence title) {
        boolean compact = heroCompact();
        int tLen = title == null ? 0 : title.length();
        float tSp = compact ? (tLen > 24 ? 22f : 28f) : (tLen > 30 ? 32f : (tLen > 22 ? 36f : 42f));
        heroTitle.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, V.dpf(V.still(tSp)));
        heroTitle.setMaxLines(compact ? 1 : 2);
    }

    /**
     * Classic layout: with Continue watching and the Watchlist row both up there are four rows under the hero, and
     * a full-size hero would reach the clock (Reddit report). Then the gaps tighten and the hero turns compact;
     * FitHero shrinks whatever still doesn't fit.
     */
    private void syncClassicStack() {
        if (cinemaDock || hero == null || cwBlock == null || wlBlock == null) return;
        boolean full = cwBlock.getVisibility() == View.VISIBLE && wlBlock.getVisibility() == View.VISIBLE;
        if (full == classicFull) return;
        classicFull = full;
        setSpace(heroGap, full ? 6 : 18);
        setSpace(classicMidGap, full ? 8 : 14);
        setSpace(cwTail, full ? 4 : 8);
        setSpace(wlTail, full ? 3 : 6);
        boolean trend = displayedHeroKey instanceof String && ((String) displayedHeroKey).startsWith("trend:");
        if (heroLogo != null) heroLogo.setMaxHeight(V.dp(V.still(heroLogoMax(trend))));
        if (heroTitle != null) sizeHeroTitle(heroTitle.getText());
    }

    /**
     * All the dock's shelves at once (1.8.2): the title's box and the gap under it shrink while they're open, as in
     * 1.7.2, and the logo and title go compact; FitHero shrinks whatever still doesn't fit under the clock.
     */
    private void syncDockHero() {
        if (!allShelves || hero == null) return;
        boolean compact = heroCompact();
        setSpace(hero, compact ? 112 : 180);
        setSpace(heroGap, compact ? 6 : 18);
        boolean trend = displayedHeroKey instanceof String && ((String) displayedHeroKey).startsWith("trend:");
        if (heroLogo != null) heroLogo.setMaxHeight(V.dp(V.still(heroLogoMax(trend))));
        if (heroTitle != null) sizeHeroTitle(heroTitle.getText());
    }

    private static void setSpace(View v, float dp) {
        if (v == null || v.getLayoutParams() == null) return;
        v.getLayoutParams().height = V.dp(dp);
        v.requestLayout();
    }

    /**
     * With the shelves open the row a card sits in already says what it is, so the hero drops its eyebrow
     * line. Live TV keeps it: "On now" isn't shown anywhere else.
     */
    private void syncHeroEyebrow(Object key) {
        if (heroLabel == null) return;
        boolean hide = cinemaDock && shelvesOpen && !"svc:live".equals(key);
        heroLabel.setVisibility(hide ? View.GONE : View.VISIBLE);
    }

    private void setShelvesOpen(boolean open, boolean animate) {
        if (!cinemaDock || shelvesBox == null || dockArea == null || shelvesOpen == open) return;
        if (open && stage.start(filledShelves()) == ShelfStage.DOCK) return; // nothing on any shelf: the dock stays
        if (open && bringList() && stage.settle(filledShelves()) == ShelfStage.DOCK) return; // nor in the lists that were waiting
        if (!open) stage.close();
        shelvesOpen = open;
        syncDockHero();
        if (open) {
            stackTop = null; // from the top again
            placeShelves();
            // Opening hides the eyebrow at once; closing leaves it to the spotlight that fades in next,
            // so the old card's label doesn't flash above it.
            syncHeroEyebrow(displayedHeroKey);
            startRowsOver();
        }
        final float rise = shelfRise(); // Reduced motion: the shelves and dock fade in place, no slide
        if (shelvesScrim != null) {
            shelvesScrim.animate().cancel();
            shelvesScrim.animate().alpha(open ? 1f : 0f).setDuration(open ? 260 : 180).start();
        }
        if (open) {
            dockArea.animate().cancel();
            shelvesBox.animate().cancel();
            if (animate) {
                dockArea.animate().alpha(0f).translationY(V.dpf(22) * rise).setDuration(180).withEndAction(() -> {
                    if (shelvesOpen) dockArea.setVisibility(View.GONE);
                }).start();
                shelvesBox.setVisibility(View.VISIBLE);
                shelvesBox.setAlpha(0f);
                shelvesBox.setTranslationY(V.dpf(24) * rise);
                shelvesBox.animate().alpha(1f).translationY(0f).setDuration(260)
                        .setInterpolator(new DecelerateInterpolator(1.5f)).start();
            } else {
                dockArea.setAlpha(0f);
                dockArea.setVisibility(View.GONE);
                shelvesBox.setVisibility(View.VISIBLE);
                shelvesBox.setAlpha(1f);
                shelvesBox.setTranslationY(0f);
            }
            final View target = firstShelfItem();
            if (target != null) focusNow(target);
        } else {
            // The shared ring goes with them at once (1.6.0-beta.10): waiting for another card and then fading, it
            // stayed behind as an empty frame over the spotlight for a moment after the shelves had gone.
            if (focusRing != null) focusRing.hide(0);
            dockArea.animate().cancel();
            shelvesBox.animate().cancel();
            if (animate) {
                shelvesBox.animate().alpha(0f).translationY(V.dpf(22) * rise).setDuration(180).withEndAction(() -> {
                    if (!shelvesOpen) shelvesBox.setVisibility(View.GONE);
                }).start();
                dockArea.setVisibility(View.VISIBLE);
                dockArea.setAlpha(0f);
                dockArea.setTranslationY(V.dpf(18) * rise);
                dockArea.animate().alpha(1f).translationY(0f).setDuration(240)
                        .setInterpolator(new DecelerateInterpolator(1.5f)).start();
            } else {
                shelvesBox.setAlpha(0f);
                shelvesBox.setVisibility(View.GONE);
                dockArea.setVisibility(View.VISIBLE);
                dockArea.setAlpha(1f);
                dockArea.setTranslationY(0f);
            }
            restoreSpotlightIfNeeded();
            // No hero change on the way (already on the spotlight, or none to show): bring the eyebrow back now.
            if (pendingHeroKey == null && java.util.Objects.equals(heroKey, displayedHeroKey)) {
                syncHeroEyebrow(displayedHeroKey);
            }
            final View target = dockStart();
            if (target != null) focusNow(target);
        }
    }

    /**
     * The shelves open (1.8.2): every row starts at its first card again, where focus starts too (opening forgets each
     * shelf's card), with one shelf at a time or all at once. They're out of sight until now, so nothing is seen to
     * move. A slide still under way (Right just before Back) is stopped too: scrollTo leaves it running, and its next
     * frame would carry the row off again.
     */
    private void startRowsOver() {
        for (LinearLayout row : shelfRows()) {
            if (!(row.getParent() instanceof HorizontalScrollView)) continue;
            HorizontalScrollView hs = (HorizontalScrollView) row.getParent();
            hs.scrollTo(0, 0);
            hs.smoothScrollBy(0, 0); // as after a refresh: ends the slide where the row is now
        }
    }

    /** How far the shelves and dock slide as they swap: all the way, or not at all with Reduced motion (1.6.0-beta.2). */
    private float shelfRise() {
        return reducedMotion ? 0f : 1f;
    }

    private void updateDockCaption(String focusedName) {
        if (dockCaption == null) return;
        if (movingPkg != null && !TextUtils.isEmpty(focusedName)) {
            dockCaption.setTextColor(V.accent());
            dockCaption.setText("\u25c0  \u25b6  " + Tr.s(R.string.hm_move_app, focusedName) + "  \u00b7  " + Tr.s(R.string.hm_ok_done));
            return;
        }
        if (livePlaying && Tr.s(R.string.hm_live_guide).equals(focusedName)) focusedName = Tr.s(R.string.hm_ok_watch);
        boolean has = !TextUtils.isEmpty(focusedName);
        List<String> names = new ArrayList<>();
        boolean[] filled = filledShelves();
        if (filled[ShelfStage.CONTINUE]) names.add(continueName());
        if (filled[ShelfStage.WATCHLIST]) names.add(!wlHas ? collections.get(0).title : sideName(stage.firstList() != null ? stage.firstList() : wlSide));
        if (filled[ShelfStage.SERVICES]) names.add(Tr.s(R.string.hm_services_short));
        dockCaption.setTextColor(U.alpha(V.TEXT, has ? 0.90f : 0.78f));
        if (names.isEmpty()) dockCaption.setText(has ? focusedName : ""); // nothing below the dock
        else dockCaption.setText(has
                ? focusedName + "  \u00b7  \u2193 " + names.get(0)
                : "\u2193  " + TextUtils.join(" \u00b7 ", names));
    }

    /** A message comes in place of the line under the dock or the open shelf (1.9.2). */
    @Override public View[] sayLines() {
        return new View[] {dockCaption, shelfCue};
    }

    private void refreshDockCaption() {
        View focus = getCurrentFocus();
        CharSequence label = focus != null && focus.getParent() == dockRow ? focus.getContentDescription() : null;
        updateDockCaption(label == null ? null : label.toString());
    }

    private void addToRow(LinearLayout r, View v) {
        int sp = (Integer) r.getTag();
        if (v.getId() == View.NO_ID) v.setId(View.generateViewId());
        LinearLayout.LayoutParams p = v.getLayoutParams() instanceof LinearLayout.LayoutParams
                ? (LinearLayout.LayoutParams) v.getLayoutParams()
                : new LinearLayout.LayoutParams(U.WRAP, U.WRAP);
        p.rightMargin = sp;
        r.addView(v, p);
    }

    private void fillRows() {
        if (cwRow == null) return;
        boolean hadFocus = getCurrentFocus() != null && ui.hasFocus();
        // Continue watching, the services and the classic apps row don't keep focus themselves while refilled (the
        // Watchlist and the dock do): hold it, so it isn't dropped on Search (1.6.1)
        HeldFocus held = holdFocus(cwRow, svcRow, cinemaDock ? null : appsRow);
        try {
            fillContinue();
            fillWatchlist();
            fillServices();
            fillApps();
            V.unclip(root);
            if (cinemaDock) {
                defaultFocusId = spotReady() ? spotBtn.getId()
                        : (dockRow != null && dockRow.getChildCount() > 0 ? dockRow.getChildAt(0).getId() : View.NO_ID);
            } else {
                View topShelf = firstShelfItem();
                defaultFocusId = spotReady() ? spotBtn.getId()
                        : (topShelf != null ? topShelf.getId()
                        : (appsRow.getChildCount() > 0 ? appsRow.getChildAt(0).getId() : View.NO_ID));
            }
        } finally {
            releaseFocus(held);
        }
        // The first app list puts focus on Home's starting point, over Android's own first pick (a top-bar button).
        // Not when you already went on to a card or More info while the apps loaded (1.6.1: a Fire TV often starts
        // Home afresh when you come back from an app, and an early Down was pulled back).
        View now = getCurrentFocus();
        boolean youMoved = navigated && now != null && now != focusPark && ui.hasFocus(); // the top bar too, if you went there
        if (!hadFocus || (!firstFocusDone && !apps.isEmpty() && !youMoved)) focusDefault();
        if (!apps.isEmpty()) firstFocusDone = true;
    }

    /**
     * Where Home starts. A row that was drawn again has new cards with new ids: then it's whatever is first now
     * (until 1.8.0 nothing was, so Back did nothing and the top bar got the highlight; Classic layout without a TMDB key).
     */
    private View startingPoint() {
        if (defaultFocusId == View.NO_ID) return null;
        View v = findViewById(defaultFocusId);
        if (v != null) return v;
        if (spotReady()) v = spotBtn;
        else if (cinemaDock) v = dockRow == null ? null : dockRow.getChildAt(0);
        else v = firstShelfItem();
        if (v == null && !cinemaDock && appsRow != null) v = appsRow.getChildAt(0);
        if (v != null) defaultFocusId = v.getId();
        return v;
    }

    private void focusDefault() {
        final View v = startingPoint();
        final int at = inputVersion;
        if (v != null) v.post(() -> {
            // a key pressed since decides where focus goes; a Home rebuilt meanwhile has its own starting point
            if (inputVersion != at || !v.isAttachedToWindow() || v.getId() != defaultFocusId) return;
            if (!takeFocus(v)) return; // More info shows only as it takes focus
            ViewGroup p = (ViewGroup) v.getParent();
            if (p != null && p.getParent() instanceof HorizontalScrollView) ((HorizontalScrollView) p.getParent()).smoothScrollTo(0, 0);
        });
    }

    // --- continue watching (from Nuvio's own Continue Watching list)

    private void fillContinue() {
        cwRow.removeAllViews();
        cwItems.clear();
        if (nuvio != null) for (Nuvio.Item it : nuvio.continueWatching) { if (cwItems.size() < 12) cwItems.add(it); }
        openedItems.clear();
        openedItems.addAll(Opened.shelf(this, nuvio != null && nuvio.looked, cwItems.isEmpty()));
        final boolean opened = !openedItems.isEmpty();
        final List<Nuvio.Item> cards = opened ? openedItems : cwItems;
        cwName.setText(continueName());
        cwHas = !cards.isEmpty();
        shelvesChanged();
        syncClassicStack();
        final int cardWidth = cwW();
        for (int i = 0; i < cards.size(); i++) {
            final Nuvio.Item it = cards.get(i);
            final int idx = i;
            LinearLayout p = V.pill(this, 54, 6, 12);
            p.setLayoutParams(new LinearLayout.LayoutParams(cardWidth, V.dp(54)));
            p.setTag(it.key());
            styleCw(p, false);
            FrameLayout thumb = new FrameLayout(this);
            thumb.setBackground(V.shape(0x1AFFFFFF, 10, 0));
            V.round(thumb, 10);
            ImageView iv = V.image(this, ImageView.ScaleType.CENTER_CROP);
            thumb.addView(iv, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
            loadArt(iv, Img.sized(it.cardArt(), "w500"), V.dp(80));
            if (it.progress() > 0) {
                View shadeV = Ui.gradient(this, GradientDrawable.Orientation.TOP_BOTTOM, 0x00000000, 0x8C000000);
                thumb.addView(shadeV, U.flp(U.MATCH, V.dp(14), Gravity.BOTTOM));
                FrameLayout bar = new FrameLayout(this);
                bar.setBackground(V.shape(0x40FFFFFF, 0, 0));
                View fill = new View(this);
                fill.setBackground(V.shape(V.cinemaAccent(), 0, 0));
                fill.setPivotX(0);
                fill.setScaleX(it.progress());
                bar.addView(fill, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
                thumb.addView(bar, U.flp(U.MATCH, V.dp(2.5f), Gravity.BOTTOM));
            }
            p.addView(thumb, new LinearLayout.LayoutParams(V.dp(66), V.dp(42)));
            LinearLayout tx = U.col(this);
            TextView t = V.text(this, it.title, 12, 700, V.TEXT);
            t.setShadowLayer(V.dpf(4), 0, V.dpf(1), 0xB3000000);
            V.ellipsize(t);
            String sub = !TextUtils.isEmpty(it.episode) ? it.episode : remainingLine(it);
            if (opened) {
                sub = "series".equals(it.type) ? Tr.s(R.string.one_series) : Tr.s(R.string.film);
                if (!TextUtils.isEmpty(it.year)) sub += " \u00b7 " + it.year;
            }
            TextView s = V.dim(V.text(this, sub == null ? Tr.s(R.string.hm_movie) : sub, 9.5f, 500, V.TEXT), 0.85f);
            s.setShadowLayer(V.dpf(4), 0, V.dpf(1), 0xB3000000);
            V.ellipsize(s);
            // Equal-width cards keep the shelf calm: a cut-off title ends in "…" and scrolls while focused.
            int tw = cardWidth - V.dp(6 + 66 + 10 + 12); // padding, thumbnail, gap, padding
            tx.addView(t, new LinearLayout.LayoutParams(tw, U.WRAP));
            tx.addView(s, lp(tw, U.WRAP, 0, 3, 0, 0));
            p.addView(tx, lp(U.WRAP, U.WRAP, 10, 0, 0, 0));
            p.setOnFocusChangeListener((v, has) -> {
                styleCw(p, has);
                glideFocus(p, has);
                V.marquee(t, has);
                V.marquee(s, has);
                if (has) {
                    cwCount.setText(cards.size() > 1 ? Tr.s(R.string.hm_cw_position, idx + 1, cards.size()) : "");
                    showItem(it, opened ? continueName() : Nuvio.Resume.heroLabel(it.watchNextType));
                }
            });
            p.setOnClickListener(v -> {
                if (opened) Streaming.open(this, it);
                else Nuvio.open(this, it);
            });
            p.setOnLongClickListener(v -> {
                if (opened) showOpenedMenu(it);
                else showContinueMenu(it);
                return true;
            });
            addToRow(cwRow, p);
        }
        refreshDockCaption();
    }

    /** What the first shelf is called now. */
    private String continueName() {
        return openedItems.isEmpty() ? Tr.s(R.string.hm_cw) : Tr.s(R.string.hm_opened);
    }

    /** Something Recently opened goes by has changed: looked at again, but only while Continue watching has nothing to show. */
    private void openedChanged() {
        if (!cwItems.isEmpty()) return;
        nuvioSig = null;
        loadNuvio();
    }

    /** Dark grey-blue glass behind Continue watching cards: keeps the text readable over bright artwork. */
    private static final int CW_GLASS = 0xB81A1F2B, CW_GLASS_FOCUS = 0xD12E3444;

    /** Dark glass fill with Cinema Glass's equal widths and neutral focus edge. */
    private void styleCw(LinearLayout p, boolean focused) {
        GradientDrawable surface = V.shape(focused ? CW_GLASS_FOCUS : CW_GLASS, 14, 0);
        // on its shelf the gliding ring is the focus edge
        boolean ownEdge = focused && (focusRing == null || !glideRow(p));
        surface.setStroke(ownEdge ? V.ringPx() : Math.max(1, V.dp(1f)), ownEdge ? V.FOCUS : V.LINE);
        p.setBackground(Finish.card(p, V.dpf(14), ownEdge, surface));
        p.animate().scaleX(cardZoom(p, focused)).scaleY(cardZoom(p, focused))
                .setDuration(focusMs()).setInterpolator(new DecelerateInterpolator()).start();
    }

    /** The content shelves, whose cards share the gliding ring (the dock and the apps row keep their own). */
    private boolean glideRow(View card) {
        Object p = card.getParent();
        return p != null && (p == cwRow || p == wlRow || p == svcRow || coRows.contains(p));
    }

    /**
     * A focused card's zoom: subtler on the content shelves, where the ring shows focus (none there with Reduced
     * motion); the top bar, dock and apps keep theirs, as it is their focus mark. The pill at the top left has none.
     */
    private float cardZoom(View v, boolean has) {
        if (!has || v == songCap) return 1f;
        if (!glideRow(v)) return V.FOCUS_ZOOM;
        return reducedMotion ? 1f : Glide.ZOOM;
    }

    /** Focus fades and zooms: at once with Reduced motion. */
    private int focusMs() {
        return reducedMotion ? 0 : V.FOCUS_MS;
    }

    /**
     * Focus came to (or left) a card. On a content shelf the shared ring glides to it, or fades once focus has
     * left the shelves; false for other cards, which show their own ring. Focus itself has already moved.
     */
    private boolean glideFocus(View card, boolean has) {
        if (focusRing == null || !glideRow(card)) return false;
        if (has) {
            View from = focusRing.target();
            focusRing.glideTo(card, card.getParent() == cwRow ? 0 : V.dp(CARD_PAD), Glide.glideMs(reducedMotion, focusRing.isShowing(), lastDpadRun,
                    centreDistance(from, card), card.getWidth()), reducedMotion);
        } else if (focusRing.target() == card) {
            focusRing.lose(focusMs()); // the next card on a shelf cancels this; elsewhere the ring fades
        }
        return true;
    }

    /** True when the key that moved focus came within a run of presses (see dispatchKeyEvent). */
    private boolean lastDpadRun;

    /** Reduced motion changed (Settings, or a profile switch): the backdrop, the rows' scrolling and the ring. */
    private void applyReducedMotion() {
        boolean on = prefs.getBoolean(U.P_REDUCED_MOTION, false);
        if (on == reducedMotion) return;
        reducedMotion = on;
        if (wall != null) wall.setDriftOff(on);
        for (LinearLayout r : cardRows()) {
            if (r.getParent() instanceof HorizontalScrollView) {
                ((HorizontalScrollView) r.getParent()).setSmoothScrollingEnabled(!on);
            }
        }
        View f = getCurrentFocus();
        if (f != null && f.isFocused()) {
            f.setScaleX(cardZoom(f, true));
            f.setScaleY(cardZoom(f, true));
        }
    }

    private final int[] locA = new int[2], locB = new int[2];

    /** How far apart two cards' centres are on screen (0 if one is missing). */
    private float centreDistance(View a, View b) {
        if (a == null || b == null) return 0f;
        a.getLocationInWindow(locA);
        b.getLocationInWindow(locB);
        float dx = (locA[0] + a.getWidth() / 2f) - (locB[0] + b.getWidth() / 2f);
        float dy = (locA[1] + a.getHeight() / 2f) - (locB[1] + b.getHeight() / 2f);
        return (float) Math.hypot(dx, dy);
    }

    /** Shared 16:9 landscape poster card (one grid column, see tileW) used by Watchlist and For you shelves. */
    private FrameLayout makeTitleCard(final Nuvio.Item it, final String heroLabel, float progress,
                                      final Runnable onLongPress, final Runnable onBlur) {
        int tw = tileW(), th = tileH(), pad = V.dp(CARD_PAD);
        final FrameLayout wrap = new FrameLayout(this);
        wrap.setFocusable(true);
        wrap.setFocusableInTouchMode(true);
        wrap.setClipChildren(false);
        wrap.setClipToPadding(false);
        wrap.setLayoutParams(new LinearLayout.LayoutParams(tw + pad * 2, th + pad * 2));

        final FrameLayout t = new FrameLayout(this);
        V.round(t, 11);
        t.setBackground(V.shape(0xFF151822, 11, 0));
        final ImageView iv = V.image(this, ImageView.ScaleType.CENTER_CROP);
        t.addView(iv, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        final int lblMode = prefs.getInt(U.P_POSTER_LABELS, 1);
        final View scrim = new View(this);
        scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[] {0xCC06080E, 0x0006080E}));
        t.addView(scrim, U.flp(U.MATCH, V.dp(30), Gravity.BOTTOM));
        String cap = !TextUtils.isEmpty(it.year) ? it.title + " \u00b7 " + it.year : it.title;
        final TextView name = V.text(this, cap, 9.5f, 700, V.TEXT);
        if (name.getPaint().measureText(cap) > tw - V.dp(14)) name.setText(it.title); // no half a year ("Dune: Part Two · 20…")
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setShadowLayer(V.dpf(4), 0, V.dpf(1), 0xB3000000);
        t.addView(name, U.flp(U.MATCH, U.WRAP, Gravity.BOTTOM, 7, 0, 7, progress > 0 ? 8 : 5));
        if (lblMode == 0) {
            scrim.setVisibility(View.GONE);
            name.setVisibility(View.GONE);
        } else if (lblMode == 1) {
            scrim.setAlpha(0f);
            name.setAlpha(0f);
        }
        if (progress > 0) {
            FrameLayout bar = new FrameLayout(this);
            bar.setBackground(V.shape(0x59FFFFFF, 1.5f, 0));
            View fill = new View(this);
            fill.setBackground(V.shape(V.accent(), 1.5f, 0));
            fill.setPivotX(0);
            fill.setScaleX(progress);
            bar.addView(fill, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
            t.addView(bar, U.flp(U.MATCH, V.dp(2.5f), Gravity.BOTTOM, 7, 0, 7, 3));
        }
        final String[] art = cardPictures(it);
        if (!TextUtils.isEmpty(art[0])) loadArt(iv, art[0].equals(it.thumb) ? art[0] : Img.sized(art[0], "w300"), tw, Img.sized(art[1], "w300"));
        wrap.addView(t, new FrameLayout.LayoutParams(tw, th, Gravity.CENTER));

        final View ring = new View(this);
        ring.setBackground(new EdgeRing(V.dpf(14), pad));
        ring.setAlpha(0f);
        wrap.addView(ring, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        wrap.setContentDescription(it.title);
        wrap.setOnFocusChangeListener((v, has) -> {
            wrap.animate().scaleX(cardZoom(wrap, has)).scaleY(cardZoom(wrap, has))
                    .setDuration(focusMs()).setInterpolator(new DecelerateInterpolator()).start();
            if (!glideFocus(wrap, has)) ring.animate().alpha(has ? 1f : 0f).setDuration(focusMs()).start();
            if (lblMode == 1) {
                scrim.animate().alpha(has ? 1f : 0f).setDuration(focusMs()).start();
                name.animate().alpha(has ? 1f : 0f).setDuration(focusMs()).start();
            }
            if (has) {
                showItem(it, heroLabel);
            } else if (onBlur != null) {
                onBlur.run();
            }
        });
        wrap.setOnClickListener(v -> openDetails(it));
        wrap.setOnLongClickListener(v -> {
            if (onLongPress != null) onLongPress.run();
            return true;
        });
        return wrap;
    }

    /**
     * A list card's picture, and what to show when that one isn't to be had (null: nothing else). A title with only its
     * portrait poster gets the wide picture Home puts behind it (1.9.2): the card showed the poster's middle, half a
     * face and no name. The poster stays its stand-in.
     */
    static String[] cardPictures(Nuvio.Item it) {
        boolean thumb = it.thumb != null && !it.thumb.isEmpty(), poster = it.poster != null && !it.poster.isEmpty();
        String own = thumb ? it.thumb : poster ? it.poster : it.posterTall;
        if (thumb || (poster && !it.poster.equals(it.posterTall))) return new String[] {own, null};
        String wide = Addons.wideBackdrop(it);
        if (wide == null || wide.equals(own)) return new String[] {own, null};
        return new String[] {wide, own == null || own.isEmpty() ? null : own};
    }

    private static final String WL_SWITCH = "wl:switch";
    /** The See all card's tag (1.9.1): no title's tag starts so ("wl:", "fy:", "ao:"). */
    static final String SEE_ALL = "see:all";

    /** Home's greeting for this hour. From 20:00 a text of its own: Spanish says "buenas tardes" until about 20:00. */
    static String greeting(int hour) {
        if (hour < 5) return Tr.s(R.string.hm_good_night);
        if (hour < 12) return Tr.s(R.string.hm_good_morning);
        if (hour < 17) return Tr.s(R.string.hm_good_afternoon);
        if (hour < 20) return Tr.s(R.string.hm_good_evening);
        return Tr.s(R.string.hm_good_late_evening);
    }

    /**
     * "Because you liked Dune" reads as "because you liked Dune" after the FOR YOU heading, in any language
     * (Tr.lowerFirst: German keeps its capital); null = no reason.
     */
    static String fyReasonPhrase(String channel) {
        if (channel == null || channel.isEmpty() || "For you".equals(channel)) return null; // not TextUtils: the host checks run this
        return Tr.lowerFirst(channel);
    }

    /** Puts the focused pick's reason next to the For you heading, or the usual line when none is focused. */
    private void showFyReason(String why) {
        if (wlExtra == null || !SIDE_FY.equals(wlSide)) return;
        boolean has = !TextUtils.isEmpty(why);
        wlExtra.setText(has ? why : Tr.s(R.string.hm_fy_extra));
    }

    /** Sides of the Watchlist shelf: the Watchlist, For you, and "ao:" with the key of an add-on list. */
    private static final String SIDE_WL = "wl", SIDE_FY = "fy", SIDE_AO = "ao:";

    /** One of your collections (1.9.2): "co:" and its place. And the shared shelf with the switch, as one of the stage's lists. */
    private static final String SIDE_CO = "co:", SIDE_MIX = "mix";

    private static boolean isCollection(String side) { return side != null && side.startsWith(SIDE_CO); }

    private Folders.Shelf collectionOf(String side) {
        for (int i = 0; i < collections.size(); i++) if ((SIDE_CO + i).equals(side)) return collections.get(i);
        return null;
    }

    /** Which of the stage's lists the row holds now ({@link ShelfStage#lists}). */
    private String rowShelf() {
        return ownShelves || isCollection(wlSide) ? wlSide : SIDE_MIX;
    }

    /**
     * The shelves the Watchlist row stands for, top to bottom: your lists ({@code sides}), each its own or shared by the
     * switch, then your collections. Those only with one shelf at a time over the Cinema Dock: with all of them at once
     * they have rows of their own ({@link #buildCollections}). None: one shared shelf, as before 1.9.2.
     */
    static List<String> listShelves(List<String> sides, boolean own, int collections) {
        List<String> out = new ArrayList<>();
        if (own) out.addAll(sides);
        else if (collections > 0 && !sides.isEmpty()) out.add(SIDE_MIX);
        for (int i = 0; i < collections; i++) out.add(SIDE_CO + i);
        return out;
    }

    /** Your collections as kept on this TV, off the main thread; without a file there's nothing to read. */
    private void loadCollections() {
        final int load = ++collectionLoads;
        if (!Folders.any(this)) {
            showCollections(new ArrayList<>());
            return;
        }
        final Context app = getApplicationContext();
        U.IO.execute(() -> {
            final List<Folders.Shelf> now = Folders.load(app).shelves;
            U.MAIN.post(() -> { if (load == collectionLoads && !isDestroyed()) showCollections(now); });
        });
    }

    private void showCollections(List<Folders.Shelf> now) {
        if (now == collections || now.isEmpty() && collections.isEmpty()) return; // Folders.load gives the same ones again
        if (allShelves) {
            stackCollections(now);
            return;
        }
        collections = now;
        fillWatchlist();
        if (wlRow != null) V.unclip(wlRow);
    }

    /** Another file, or none, with all the dock's shelves at once: their rows are made again; on a folder you stay at that place. */
    private void stackCollections(List<Folders.Shelf> now) {
        View f = getCurrentFocus();
        int at = f == null ? -1 : coRows.indexOf(f.getParent());
        HeldFocus held = at < 0 ? null : holdFocus(coRows.get(at));
        try {
            for (LinearLayout row : coRows) shelvesBox.removeView(blockOf(row));
            coRows.clear();
            collections = now;
            buildCollections();
            if (held != null && !coRows.isEmpty()) held = new HeldFocus(coRows.get(Math.min(at, coRows.size() - 1)), held.tag, held.at, held.scrollX);
            shelvesChanged();
            refreshDockCaption();
        } finally {
            releaseFocus(held);
        }
    }

    /** The add-on list of a side, or null for the Watchlist and For you (or a list that's gone). */
    private Addons.HomeList aoListOf(String side) {
        if (side == null || !side.startsWith(SIDE_AO)) return null;
        String key = side.substring(SIDE_AO.length());
        for (Addons.HomeList h : aoLists) if (h.key.equals(key)) return h;
        return null;
    }

    /** A pick's own reason, or For you (also for a pick an older Vesper kept with the English "For you"). */
    static String fyLabel(String channel) {
        return channel == null || channel.isEmpty() || "For you".equals(channel) ? Tr.s(R.string.hm_for_you) : channel;
    }

    private String sideName(String side) {
        if (SIDE_MIX.equals(side)) side = mixSide;
        if (SIDE_FY.equals(side)) return Tr.s(R.string.hm_for_you);
        if (side != null && side.startsWith(SIDE_CO)) {
            Folders.Shelf s = collectionOf(side);
            return s == null ? "" : s.title;
        }
        Addons.HomeList h = aoListOf(side);
        return h != null ? h.name : Tr.s(R.string.hm_watchlist);
    }

    /** The side the viewer last picked (this profile). */
    private String savedSide() {
        String ao = prefs.getString(Addons.P_SHELF_SIDE, "");
        if (!ao.isEmpty()) return SIDE_AO + ao;
        return prefs.getBoolean(U.P_WL_FY, false) ? SIDE_FY : SIDE_WL;
    }

    private void saveSide(String side) {
        SharedPreferences.Editor ed = prefs.edit();
        if (side.startsWith(SIDE_AO)) ed.putString(Addons.P_SHELF_SIDE, side.substring(SIDE_AO.length()));
        else ed.putString(Addons.P_SHELF_SIDE, "").putBoolean(U.P_WL_FY, SIDE_FY.equals(side));
        ed.apply();
    }

    /**
     * Fills the shared Watchlist / For you shelf, which can also show up to three Stremio add-on lists. When it has
     * more than one side, a switch tile leads the row and goes round them. A refill while the row has focus keeps
     * it on the same side and title (or the nearest one, or the switch).
     */
    private void fillWatchlist() {
        if (wlRow == null || wlBlock == null) return;
        View cur = getCurrentFocus();
        final boolean hadFocus = cur != null && cur.getParent() == wlRow;
        final Object focusTag = hadFocus ? cur.getTag() : null;
        final int focusIdx = hadFocus ? wlRow.indexOfChild(cur) : -1;
        final AnchoredRow scroll = wlRow.getParent() instanceof AnchoredRow ? (AnchoredRow) wlRow.getParent() : null;
        final int scrollX = scroll != null ? scroll.getScrollX() : 0;
        final String wasSide = wlSide, wasShelf = rowShelf();
        // 1.6.1: its own hand-back below waited for the next layout, and Android put focus on Search meanwhile: a
        // Down pressed in between (held, say) went on from Search. Held now, like the other shelves (holdFocus).
        final HeldFocus held = hadFocus ? holdFocus(wlRow) : null;
        try {
            wlRow.removeAllViews();
            List<Nuvio.Item> saved = Watchlist.load(this);
            boolean hasFy = prefs.getBoolean(U.P_FY_ON, true) && !fyItems.isEmpty();
            final List<String> sides = new ArrayList<>();
            if (!saved.isEmpty()) sides.add(SIDE_WL);
            if (hasFy) sides.add(SIDE_FY);
            for (Addons.HomeList h : aoLists) {
                List<Nuvio.Item> l = aoItems.get(h.key);
                if (l != null && !l.isEmpty()) sides.add(SIDE_AO + h.key);
            }
            final List<String> shelves = listShelves(sides, ownShelves, cinemaDock && !allShelves ? collections.size() : 0);
            stage.lists(shelves);
            if (sides.isEmpty() && shelves.isEmpty()) {
                wlSide = mixSide = SIDE_WL;
                wlHas = false;
                shelvesChanged();
                syncClassicStack();
                refreshDockCaption();
                if (hadFocus) {
                    View next = firstShelfItem();
                    if (next != null && held != null) next.requestFocus();
                    else if (next != null) focusSoon(next);
                }
                return;
            }
            // Keep the side the viewer is on while they are in the row (e.g. adding a For you title to the Watchlist).
            // Each list on its own shelf: the one that's open, or the one you'd come to; your saved side stays as it is.
            final String shelf = stage.list();
            if (!ownShelves && !sides.isEmpty()) {
                final boolean stay = hadFocus && !isCollection(wasSide);
                String want = stay ? wasSide : savedSide();
                // a list that's gone (or not loaded yet) falls back to the Watchlist / For you choice
                if (!sides.contains(want) && !stay) want = prefs.getBoolean(U.P_WL_FY, false) ? SIDE_FY : SIDE_WL;
                mixSide = sides.contains(want) ? want : sides.get(0);
            }
            wlSide = shelf == null || SIDE_MIX.equals(shelf) ? mixSide : shelf;
            final Addons.HomeList aoList = aoListOf(wlSide);
            final Folders.Shelf collection = collectionOf(wlSide); // 1.9.2: null on your lists
            wlHas = true;
            shelvesChanged();
            syncClassicStack();
            if (wlTitle != null) wlTitle.setText(sideName(wlSide));
            if (wlExtra != null) {
                wlExtra.setText(collection != null ? "" : SIDE_FY.equals(wlSide) ? Tr.s(R.string.hm_fy_extra)
                        : aoList != null ? Tr.s(R.string.hm_from_addon, aoList.addonName) : Tr.s(R.string.hm_saved));
            }
            if (sides.size() > 1 && !ownShelves && collection == null) {
                String next = sides.get((sides.indexOf(wlSide) + 1) % sides.size());
                addToRow(wlRow, makeShelfSwitch(next));
            }
            if (collection != null) {
                for (Folders.Folder f : collection.folders) addToRow(wlRow, makeFolderTile(collection, f));
            } else if (SIDE_FY.equals(wlSide)) {
                for (final Nuvio.Item it : fyItems) {
                    final String reason = fyLabel(it.channel);
                    FrameLayout wrap = makeTitleCard(it, reason, 0f, () -> showForYouMenu(it), this::applyFyPendingOnLeave);
                    wrap.setTag("fy:" + ForYou.itemKey(it));
                    if (cinemaDock) {
                        // The hero drops its eyebrow while the shelves are open, so the heading carries the reason.
                        final View.OnFocusChangeListener base = wrap.getOnFocusChangeListener();
                        final String why = fyReasonPhrase(it.channel);
                        wrap.setOnFocusChangeListener((v, has) -> {
                            base.onFocusChange(v, has);
                            showFyReason(has ? why : null);
                        });
                    }
                    addToRow(wlRow, wrap);
                }
            } else if (aoList != null) {
                for (final Nuvio.Item it : aoItems.get(aoList.key)) {
                    FrameLayout wrap = makeTitleCard(it, aoList.name, 0f, () -> showAddonItemMenu(it), this::applyFyPendingOnLeave);
                    wrap.setTag("ao:" + aoItemKey(it));
                    addToRow(wlRow, wrap);
                }
                if (seeAllOn(aoList)) addToRow(wlRow, makeSeeAll(aoList)); // the row's last card (1.9.1)
            } else {
                for (final Nuvio.Item it : saved) {
                    final Nuvio.Item cwInit = findInContinue(it);
                    final float cwProg = cwInit != null ? cwInit.progress() : 0f;
                    FrameLayout wrap = makeTitleCard(it, Tr.s(R.string.hm_watchlist), cwProg, () -> showWatchlistMenu(it), this::applyFyPendingOnLeave);
                    wrap.setTag("wl:" + ForYou.itemKey(it));
                    addToRow(wlRow, wrap);
                }
            }
            refreshDockCaption();
            if (hadFocus) {
                // another list on this shelf now (1.9.2): the card you were on there, at the left as ever
                final boolean other = !rowShelf().equals(wasShelf);
                View target = other ? firstShelfItem() : null;
                if (focusTag != null && !other) {
                    for (int i = 0; i < wlRow.getChildCount() && target == null; i++) {
                        if (focusTag.equals(wlRow.getChildAt(i).getTag())) target = wlRow.getChildAt(i);
                    }
                }
                if (target == null && wlRow.getChildCount() > 0) {
                    target = wlRow.getChildAt(Math.max(0, Math.min(focusIdx, wlRow.getChildCount() - 1)));
                }
                if (target != null && held != null && target.requestFocus()) {
                    // back at once; the row's scroll follows once the new cards are laid out
                    if (scroll != null) scroll.restoreFocusAfterRefresh(target, other ? AnchoredRow.AT_CARD : WL_SWITCH.equals(focusTag) ? 0 : scrollX, target::isFocused);
                } else if (target != null && scroll != null) {
                    final int restoreInput = inputVersion;
                    scroll.restoreFocusAfterRefresh(target, other ? AnchoredRow.AT_CARD : WL_SWITCH.equals(focusTag) ? 0 : scrollX,
                            () -> inputVersion == restoreInput && started && (!cinemaDock || shelvesOpen));
                } else if (target != null) {
                    target.post(target::requestFocus);
                }
            }
        } finally {
            releaseFocus(held); // only acts if nothing above took focus
        }
    }

    /**
     * A folder of your collections (1.9.2): a tile like the streaming services', with the picture you gave it in Nuvio, or
     * its name. OK opens its lists. A picture that isn't wide is shown whole.
     */
    private FrameLayout makeFolderTile(final Folders.Shelf shelf, final Folders.Folder f) {
        final int tw = tileW(), th = tileH(), pad = V.dp(CARD_PAD);
        final FrameLayout wrap = new FrameLayout(this);
        wrap.setFocusable(true);
        wrap.setFocusableInTouchMode(true);
        wrap.setClipChildren(false);
        wrap.setClipToPadding(false);
        wrap.setTag("cf:" + f.key);
        wrap.setLayoutParams(new LinearLayout.LayoutParams(tw + pad * 2, th + pad * 2));

        final FrameLayout t = new FrameLayout(this);
        V.round(t, 11);
        final GradientDrawable bg = V.shape(SVC_FILL, 11, V.HAIRLINE);
        t.setBackground(bg);
        final TextView name = V.text(this, f.title, 12, 800, V.TEXT);
        name.setGravity(Gravity.CENTER);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);
        t.addView(name, U.flp(U.MATCH, U.WRAP, Gravity.CENTER, 6, 0, 6, 0));
        final ImageView cover = new ImageView(this) {
            @Override public void setImageDrawable(android.graphics.drawable.Drawable d) {
                super.setImageDrawable(d);
                boolean wide = d != null && d.getIntrinsicWidth() >= d.getIntrinsicHeight() * 1.3f;
                setScaleType(wide ? ScaleType.CENTER_CROP : ScaleType.FIT_CENTER);
                name.setVisibility(d == null ? View.VISIBLE : View.INVISIBLE); // back while Home let its pictures go
            }
        };
        t.addView(cover, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
        if (f.cover != null) loadArt(cover, f.cover, tw);
        wrap.addView(t, new FrameLayout.LayoutParams(tw, th, Gravity.CENTER));

        final View ring = new View(this);
        ring.setBackground(new EdgeRing(V.dpf(14), pad));
        ring.setAlpha(0f);
        wrap.addView(ring, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        wrap.setContentDescription(f.title);
        wrap.setOnFocusChangeListener((v, has) -> {
            wrap.animate().scaleX(cardZoom(wrap, has)).scaleY(cardZoom(wrap, has))
                    .setDuration(focusMs()).setInterpolator(new DecelerateInterpolator()).start();
            if (!glideFocus(wrap, has)) ring.animate().alpha(has ? 1f : 0f).setDuration(focusMs()).start();
            bg.setColor(has ? SVC_FILL_FOCUS : SVC_FILL);
            if (has) setHero("co:" + f.key, shelf.title, f.title, null, "", 0, null, f.back); // no wide picture: what's there stays, never a small cover blown up
            else applyFyPendingOnLeave(); // newer lists waiting for the row: once the highlight leaves it
        });
        wrap.setOnClickListener(v -> startActivity(new Intent(this, ServiceActivity.class).putExtra(ServiceActivity.EXTRA_FOLDER, f.key)));
        return wrap;
    }

    /** An add-on title's card tag: its IMDb (or TMDB) id, else its name. */
    private static String aoItemKey(Nuvio.Item it) {
        return !TextUtils.isEmpty(it.imdbId) ? it.imdbId : "t:" + (it.title == null ? "" : it.title.toLowerCase(Locale.ROOT));
    }

    /**
     * Switch tile at the start of the Watchlist shelf: shows which side OK goes to. It takes a whole grid column,
     * so the titles after it line up with the streaming services below.
     */
    private FrameLayout makeShelfSwitch(final String toSide) {
        int tw = tileW(), th = tileH(), pad = V.dp(CARD_PAD);
        final FrameLayout wrap = new FrameLayout(this);
        wrap.setFocusable(true);
        wrap.setFocusableInTouchMode(true);
        wrap.setClipChildren(false);
        wrap.setClipToPadding(false);
        wrap.setTag(WL_SWITCH);
        wrap.setLayoutParams(new LinearLayout.LayoutParams(tw + pad * 2, th + pad * 2));

        LinearLayout t = U.col(this);
        t.setGravity(Gravity.CENTER);
        t.setPadding(V.dp(6), 0, V.dp(6), 0);
        t.setBackground(V.shape(0x24FFFFFF, 11, V.LINE));
        int ic = V.dp(17);
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(SIDE_FY.equals(toSide) ? Glyphs.sparkle(ic, V.accent())
                : SIDE_WL.equals(toSide) ? Glyphs.bookmark(ic, V.accent()) : Glyphs.poster(ic, V.accent()));
        t.addView(icon, new LinearLayout.LayoutParams(U.WRAP, ic));
        final String name = sideName(toSide);
        TextView label = V.text(this, name, 10.5f, 700, V.TEXT);
        label.setGravity(Gravity.CENTER);
        // an add-on list's name can be long: two lines, then "…"
        label.setMaxLines(2);
        label.setEllipsize(TextUtils.TruncateAt.END);
        t.addView(label, lp(U.WRAP, U.WRAP, 0, 5, 0, 0));
        if (label.getPaint().measureText(name) > tw - V.dp(12)) icon.setVisibility(View.GONE); // two lines and the hint fill the card (1.9.2)
        TextView hint = V.text(this, Tr.s(R.string.hm_ok_switch), 8.5f, 600, U.alpha(V.TEXT, EXTRA_ALPHA));
        V.ellipsize(hint);
        hint.setTextScaleX(V.narrower(hint.getPaint().measureText(hint.getText().toString()), tw - V.dp(12))); // a longer language (1.9.2)
        t.addView(hint, lp(U.WRAP, U.WRAP, 0, 2, 0, 0));
        wrap.addView(t, new FrameLayout.LayoutParams(tw, th, Gravity.CENTER));

        final View ring = new View(this);
        ring.setBackground(new EdgeRing(V.dpf(14), pad));
        ring.setAlpha(0f);
        wrap.addView(ring, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        wrap.setContentDescription(Tr.s(R.string.hm_show_side, name));
        wrap.setOnFocusChangeListener((v, has) -> {
            wrap.animate().scaleX(cardZoom(wrap, has)).scaleY(cardZoom(wrap, has))
                    .setDuration(focusMs()).setInterpolator(new DecelerateInterpolator()).start();
            if (!glideFocus(wrap, has)) ring.animate().alpha(has ? 1f : 0f).setDuration(focusMs()).start();
            if (!has) applyFyPendingOnLeave();
        });
        wrap.setOnClickListener(v -> {
            saveSide(toSide);
            wlSide = toSide;
            takeWaitingLists();
            fillWatchlist();
            V.unclip(wlRow);
            wlRow.setAlpha(0.35f);
            wlRow.animate().alpha(1f).setDuration(200).start();
        });
        return wrap;
    }

    /**
     * Whether an add-on list's row ends in a See all card (1.9.1, GitHub #10): only where there is more to see than the
     * shelf shows (SeeAll.offered). Never on the Watchlist or For you sides: they have no add-on list.
     */
    static boolean seeAllOn(Addons.HomeList h) {
        return h != null && h.catalog != null && SeeAll.offered(h.catalog.skip, h.firstPage, Addons.SHELF_ITEMS);
    }

    /**
     * See all, at the end of an add-on list's row: the size of a title card, a grid of posters and the words. OK opens
     * the whole list as a poster grid (the service page, given the list instead of a service). Its tag keeps the
     * highlight on it through a refill of the row; Right on it stays put, as at any row's end.
     */
    private FrameLayout makeSeeAll(final Addons.HomeList h) {
        int tw = tileW(), th = tileH(), pad = V.dp(CARD_PAD);
        final FrameLayout wrap = new FrameLayout(this);
        wrap.setFocusable(true);
        wrap.setFocusableInTouchMode(true);
        wrap.setClipChildren(false);
        wrap.setClipToPadding(false);
        wrap.setTag(SEE_ALL);
        wrap.setLayoutParams(new LinearLayout.LayoutParams(tw + pad * 2, th + pad * 2));

        wrap.addView(seeAllFace(this, 11), new FrameLayout.LayoutParams(tw, th, Gravity.CENTER));

        final View ring = new View(this);
        ring.setBackground(new EdgeRing(V.dpf(14), pad));
        ring.setAlpha(0f);
        wrap.addView(ring, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        wrap.setContentDescription(Tr.s(R.string.hm_see_all));
        wrap.setOnFocusChangeListener((v, has) -> {
            wrap.animate().scaleX(cardZoom(wrap, has)).scaleY(cardZoom(wrap, has))
                    .setDuration(focusMs()).setInterpolator(new DecelerateInterpolator()).start();
            if (!glideFocus(wrap, has)) ring.animate().alpha(has ? 1f : 0f).setDuration(focusMs()).start();
            if (!has) applyFyPendingOnLeave(); // newer lists waiting for the row: once the highlight leaves it
        });
        wrap.setOnClickListener(v -> openSeeAll(h));
        return wrap;
    }

    /** What a See all card shows: a grid of posters and the words. Also at the end of a streaming page's rows (1.9.2). */
    static View seeAllFace(Context c, float corner) {
        LinearLayout t = U.col(c);
        t.setGravity(Gravity.CENTER);
        t.setPadding(V.dp(6), 0, V.dp(6), 0);
        t.setBackground(V.shape(0x24FFFFFF, corner, V.LINE));
        int ic = V.dp(17);
        ImageView icon = new ImageView(c);
        android.graphics.drawable.Drawable grid = Glyphs.grid(ic, V.accent());
        icon.setImageDrawable(grid);
        // its own width: a glyph has no size of its own, and an ImageView that wraps one is a pixel wide
        t.addView(icon, new LinearLayout.LayoutParams(grid.getBounds().width(), ic));
        TextView label = V.text(c, Tr.s(R.string.hm_see_all), 10.5f, 700, V.TEXT);
        label.setGravity(Gravity.CENTER);
        label.setMaxLines(2); // "Zobacz wszystkie" is wider than a poster
        label.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(U.WRAP, U.WRAP);
        p.topMargin = V.dp(5);
        t.addView(label, p);
        return t;
    }

    /** The whole of an add-on list as a poster grid; Back comes back to See all, the row where it was. */
    private void openSeeAll(Addons.HomeList h) {
        startActivity(new Intent(this, ServiceActivity.class).putExtra(ServiceActivity.EXTRA_LIST, h.key)
                .putExtra(ServiceActivity.EXTRA_NAME, h.name).putExtra(ServiceActivity.EXTRA_FROM, h.addonName));
    }

    private void showWatchlistMenu(final Nuvio.Item it) {
        if (it == null || glassMenu == null) return;
        final Nuvio.Item cwMatch = findInContinue(it);
        final List<String> players = U.installedPlayerPkgs(this);
        final boolean multi = players.size() > 1;
        final String openLbl = cwMatch != null
                ? Nuvio.Resume.label(cwMatch.watchNextType, cwMatch.positionMs, U.nuvioLabel(this, cwMatch.pkg))
                : Tr.s(R.string.open_in, U.playerLabel(this, U.playerPkg(this)));
        String[] opts = multi
                ? new String[] {Tr.s(R.string.details), openLbl, Tr.s(R.string.open_with), Tr.s(R.string.wl_remove)}
                : new String[] {Tr.s(R.string.details), openLbl, Tr.s(R.string.wl_remove)};
        glassMenu.show(it.title, opts, which -> {
            if (which == 0) {
                openDetails(cwMatch != null ? cwMatch : it);
            } else if (which == 1) {
                if (cwMatch != null) Nuvio.open(this, cwMatch);
                else Streaming.open(this, it);
            } else if (multi && which == 2) {
                showOpenWithMenu(cwMatch != null ? cwMatch : it, players);
            } else {
                Watchlist.remove(this, it, null);
            }
        });
    }

    /** Newer picks and lists that waited while you were in the row: another list comes up in it, so now's the time. */
    private void takeWaitingLists() {
        if (fyPending != null) {
            fyItems.clear();
            fyItems.addAll(fyPending);
            fyKeys = keysOf(fyPending);
            fyPending = null;
        }
        if (aoItemsPending != null) setAddonShelf(aoListsPending, aoItemsPending);
    }

    /** New For you picks and add-on lists wait while the viewer is in the shelf, then land once focus leaves it. */
    private void applyFyPendingOnLeave() {
        if (fyPending == null && aoItemsPending == null) return;
        U.MAIN.post(() -> {
            View cur = getCurrentFocus();
            if ((fyPending != null || aoItemsPending != null) && wlRow != null && (cur == null || cur.getParent() != wlRow)) {
                if (fyPending != null) {
                    List<Nuvio.Item> next = fyPending;
                    fyPending = null;
                    fyItems.clear();
                    fyItems.addAll(next);
                    fyKeys = keysOf(next);
                }
                if (aoItemsPending != null) setAddonShelf(aoListsPending, aoItemsPending);
                fillWatchlist();
                V.unclip(wlRow);
            }
        });
    }

    /** What the For you cards show (not just which titles), so a language change or new reason still redraws. */
    private static String keysOf(List<Nuvio.Item> items) {
        StringBuilder sb = new StringBuilder();
        for (Nuvio.Item it : items) {
            sb.append(ForYou.itemKey(it)).append('|').append(it.title).append('|')
                    .append(it.channel).append('|').append(it.thumb).append(';');
        }
        return sb.toString();
    }

    private void showForYouMenu(final Nuvio.Item it) {
        if (it == null || glassMenu == null) return;
        final List<String> players = U.installedPlayerPkgs(this);
        final boolean multi = players.size() > 1;
        final String openLbl = Tr.s(R.string.open_in, U.playerLabel(this, U.playerPkg(this)));
        final boolean saved = Watchlist.contains(this, it);
        final String wlLbl = saved ? Tr.s(R.string.wl_remove) : Tr.s(R.string.wl_add);
        String[] opts = multi
                ? new String[] {Tr.s(R.string.details), openLbl, Tr.s(R.string.open_with), wlLbl, Tr.s(R.string.not_interested)}
                : new String[] {Tr.s(R.string.details), openLbl, wlLbl, Tr.s(R.string.not_interested)};
        glassMenu.show(it.title, opts, which -> {
            if (which == 0) {
                openDetails(it);
            } else if (which == 1) {
                Streaming.open(this, it);
            } else if (multi && which == 2) {
                showOpenWithMenu(it, players);
            } else if ((!multi && which == 2) || (multi && which == 3)) {
                if (saved) Watchlist.remove(this, it, null); // as the menu said
                else Watchlist.add(this, it, null);
            } else {
                ForYou.hide(this, it);
                String rk = ForYou.itemKey(it);
                for (int i = fyItems.size() - 1; i >= 0; i--) {
                    if (rk.equals(ForYou.itemKey(fyItems.get(i)))) fyItems.remove(i);
                }
                fyKeys = keysOf(fyItems);
                fyPending = null;
                fillWatchlist();
                if (wlRow != null) V.unclip(wlRow);
                Say.show(this, Tr.s(R.string.hm_fy_fewer), Toast.LENGTH_SHORT);
            }
        });
    }

    private void showAddonItemMenu(final Nuvio.Item it) {
        if (it == null || glassMenu == null) return;
        final List<String> players = U.installedPlayerPkgs(this);
        final boolean multi = players.size() > 1;
        final String openLbl = Tr.s(R.string.open_in, U.playerLabel(this, U.playerPkg(this)));
        final boolean saved = Watchlist.contains(this, it);
        final String wlLbl = saved ? Tr.s(R.string.wl_remove) : Tr.s(R.string.wl_add);
        String[] opts = multi
                ? new String[] {Tr.s(R.string.details), openLbl, Tr.s(R.string.open_with), wlLbl}
                : new String[] {Tr.s(R.string.details), openLbl, wlLbl};
        glassMenu.show(it.title, opts, which -> {
            if (which == 0) {
                openDetails(it);
            } else if (which == 1) {
                Streaming.open(this, it);
            } else if (multi && which == 2) {
                showOpenWithMenu(it, players);
            } else if (saved) {
                Watchlist.remove(this, it, null);
            } else {
                saveAddonItem(it);
            }
        });
    }

    /**
     * Saves a title from an add-on list once it's found on TMDB: with its TMDB id (For you can use it then) and
     * TMDB's pictures in place of add-on ones that can't be saved (see Watchlist.save).
     */
    private void saveAddonItem(final Nuvio.Item it) {
        // the Watchlist shelf shows it once it's written (the Watchlist pref changes); a profile switch meanwhile
        // drops it (Watchlist.Result.PROFILE_CHANGED): nothing more for Home to do either way
        Watchlist.add(this, it, null);
    }

    // ------------------------------------------------------------------ Stremio add-on lists on the Watchlist shelf

    private void setAddonShelf(List<Addons.HomeList> lists, Map<String, List<Nuvio.Item>> items) {
        aoListsPending = null;
        aoItemsPending = null;
        aoLists = lists == null ? new ArrayList<>() : lists;
        aoItems.clear();
        if (items != null) aoItems.putAll(items);
        aoSig = addonShelfSig(aoLists, aoItems);
    }

    /** Puts loaded add-on lists on the shelf, or keeps them for when the shelf loses focus. */
    private void showAddonShelf(List<Addons.HomeList> lists, Map<String, List<Nuvio.Item>> items) {
        if (addonShelfSig(lists, items).equals(aoSig)) {
            aoListsPending = null; // what's on screen is the newest; drop an older queued one
            aoItemsPending = null;
            return;
        }
        View cur = getCurrentFocus();
        if (wlRow != null && cur != null && cur.getParent() == wlRow) {
            aoListsPending = lists;
            aoItemsPending = items;
            return;
        }
        setAddonShelf(lists, items);
        fillWatchlist();
        if (wlRow != null) V.unclip(wlRow);
    }

    /** What the add-on sides show, so an unchanged reload doesn't redraw the shelf. */
    private static String addonShelfSig(List<Addons.HomeList> lists, Map<String, List<Nuvio.Item>> items) {
        StringBuilder sb = new StringBuilder();
        for (Addons.HomeList h : lists) {
            sb.append(h.key).append('|').append(h.name).append('|').append(h.addonName).append('|').append(seeAllOn(h)).append('{');
            List<Nuvio.Item> l = items.get(h.key);
            if (l != null) for (Nuvio.Item it : l) sb.append(aoItemKey(it)).append('|').append(it.title).append('|').append(it.thumb).append(';');
            sb.append('}');
        }
        return sb.toString();
    }

    /** Reads the picked add-on lists again (each from the add-on when its saved copy isn't fresh: Addons.shelfFresh). */
    private void loadAddonShelf() {
        if (prefs == null) return;
        aoAskedAt = SystemClock.elapsedRealtime(); // from the asking: a slow add-on isn't asked again while it answers
        final int gen = aoLoads.begin();
        final Context app = getApplicationContext();
        final int expectedRev = Profiles.revision(app);
        final String expectedId = Profiles.activeId(app);
        // The TV's saved copies (no network), at once for every load: after a profile switch the new profile's lists
        // don't wait for the add-ons still answering for the one before.
        U.IO.execute(() -> {
            Addons.warm(app); // every manifest read once here, so the guide and Settings find them in memory
            final List<Addons.HomeList> lists = Addons.shelfLists(app);
            final Map<String, List<Nuvio.Item>> saved = new HashMap<>();
            for (Addons.HomeList h : lists) saved.put(h.key, Addons.shelfItems(app, h, false));
            final String src = SpotSource.of(U.prefs(app));
            final List<Nuvio.Item> spot = readSpotList(app, src, saved, false);
            U.MAIN.post(() -> {
                // a newer load is under way, or this one's answer from the add-ons is up already
                if (isDestroyed() || !aoLoads.savedWanted(gen)) return;
                if (!ForYou.sameProfile(expectedRev, expectedId, Profiles.revision(app), Profiles.activeId(app))) return;
                showAddonShelf(lists, saved);
                if (!spot.isEmpty()) spotListRead(src, spot); // nothing saved says nothing yet: the add-on's answer follows
            });
        });
        loadAddonShelfFromAddons();
    }

    /** The add-on shelf from the add-ons (for lists whose saved copy isn't fresh), one load at a time. */
    private void loadAddonShelfFromAddons() {
        if (!aoLoads.startNet()) return; // asked next, for the newest load
        final int gen = aoLoads.newest();
        final Context app = getApplicationContext();
        final int expectedRev = Profiles.revision(app);
        final String expectedId = Profiles.activeId(app);
        U.IO.execute(() -> {
            Addons.warm(app);
            final List<Addons.HomeList> lists = Addons.shelfLists(app);
            final Map<String, List<Nuvio.Item>> items = new HashMap<>();
            for (Addons.HomeList h : lists) items.put(h.key, Addons.shelfItems(app, h, true));
            final String src = SpotSource.of(U.prefs(app));
            final List<Nuvio.Item> spot = readSpotList(app, src, items, true);
            U.MAIN.post(() -> {
                boolean next = aoLoads.netDone(); // this one held the turn
                if (isDestroyed()) return;
                if (next) loadAddonShelfFromAddons(); // for the newest load
                // an older load's answer (another profile, other lists): the newest one's follows
                if (!aoLoads.netWanted(gen)) return;
                if (!ForYou.sameProfile(expectedRev, expectedId, Profiles.revision(app), Profiles.activeId(app))) return;
                aoLoads.netShown(gen);
                showAddonShelf(lists, items);
                spotListRead(src, spot);
            });
            // A day-old manifest (or one a restore left out) is read again: new lists, a new name. Each one read
            // comes back as Addons.P_REV, which loads the shelf again.
            Addons.refreshStale(app);
        });
    }

    /** The titles of the add-on list picked for the spotlight; {@code read}: the shelf's lists, read just now. Empty when there's none. */
    private static List<Nuvio.Item> readSpotList(Context app, String src, Map<String, List<Nuvio.Item>> read, boolean network) {
        if (read.containsKey(src)) return read.get(src);
        Addons.HomeList h = SpotSource.isAddonList(src) ? Addons.homeList(app, src) : null;
        return h == null ? new ArrayList<>() : Addons.shelfItems(app, h, network);
    }

    private void spotListRead(String src, List<Nuvio.Item> items) {
        if (!SpotSource.isAddonList(src) || !src.equals(SpotSource.of(prefs))) return; // another source since
        spotList = items;
        ownListChanged();
    }

    private void loadForYou() {
        if (prefs == null || !prefs.getBoolean(U.P_FY_ON, true)) return;
        if (fyInFlight) { fyReloadQueued = true; return; }
        fyInFlight = true;
        fyReloadQueued = false;
        final Context app = getApplicationContext();
        final List<Nuvio.Item> cwSnap = new ArrayList<>(cwItems);
        final int expectedRev;
        final String expectedId;
        final List<Nuvio.Item> wlSnap;
        synchronized (Profiles.class) {
            expectedRev = Profiles.revision(app);
            expectedId = Profiles.activeId(app);
            wlSnap = Watchlist.load(app);
        }
        U.IO.execute(() -> {
            final ForYou.Result res = ForYou.build(app, cwSnap, wlSnap, expectedRev, expectedId);
            U.MAIN.post(() -> {
                fyInFlight = false;
                if (isDestroyed()) return;
                if (fyReloadQueued) {
                    fyReloadQueued = false;
                    loadForYou();
                    return;
                }
                if (!ForYou.sameProfile(expectedRev, expectedId, Profiles.revision(app), Profiles.activeId(app))) {
                    return;
                }
                if (!prefs.getBoolean(U.P_FY_ON, true)) return;
                fyDayIndex = res.dayIndex > 0 ? res.dayIndex : ForYou.currentDayIndex();
                String nextKeys = keysOf(res.items);
                if (nextKeys.equals(fyKeys)) {
                    fyPending = null; // the newest picks are already on screen; drop any older queued list
                    return;
                }
                View cur = getCurrentFocus();
                if (wlRow != null && cur != null && cur.getParent() == wlRow) {
                    fyPending = new ArrayList<>(res.items);
                    return;
                }
                fyPending = null;
                fyItems.clear();
                fyItems.addAll(res.items);
                fyKeys = nextKeys;
                if (prefs.getBoolean(U.P_SPOT_MIX_FY, true)) mergePick();
                fillWatchlist();
                if (wlRow != null) V.unclip(wlRow);
            });
        });
    }

    private void showOpenWithMenu(final Nuvio.Item it, final List<String> players) {
        if (it == null || glassMenu == null || players == null || players.isEmpty()) return;
        String[] labels = new String[players.size()];
        for (int i = 0; i < players.size(); i++) labels[i] = U.playerLabel(this, players.get(i));
        glassMenu.show(Tr.s(R.string.open_with), labels, pi -> Streaming.openIn(this, it, players.get(pi)));
    }

    private void showContinueMenu(final Nuvio.Item it) {
        if (it == null || glassMenu == null) return;
        final List<String> players = U.installedPlayerPkgs(this);
        final boolean multiPlayer = players.size() > 1;
        final String openLbl = Nuvio.Resume.label(it.watchNextType, it.positionMs, U.nuvioLabel(this, it.pkg));
        final List<String> opts = new ArrayList<>();
        final List<Runnable> acts = new ArrayList<>();
        opts.add(Tr.s(R.string.details));
        acts.add(() -> openDetails(it));
        opts.add(openLbl);
        acts.add(() -> Nuvio.open(this, it));
        if (multiPlayer) {
            opts.add(Tr.s(R.string.open_with));
            acts.add(() -> showOpenWithMenu(it, players));
        }
        if (Profiles.isMultiProfile(this)) {
            opts.add(Tr.s(R.string.hm_cw_whose));
            acts.add(() -> showWhoseMenu(it));
        }
        opts.add(Tr.s(R.string.hm_cw_hide));
        acts.add(() -> hideContinueItem(it));
        glassMenu.show(it.title, opts.toArray(new String[0]), which -> acts.get(which).run());
    }

    /** Hold OK on a card of Recently opened (1.9.2). */
    private void showOpenedMenu(final Nuvio.Item it) {
        if (glassMenu == null) return;
        final List<String> players = U.installedPlayerPkgs(this);
        final List<String> opts = new ArrayList<>();
        final List<Runnable> acts = new ArrayList<>();
        opts.add(Tr.s(R.string.details));
        acts.add(() -> openDetails(it));
        if (players.size() > 1) {
            opts.add(Tr.s(R.string.open_with));
            acts.add(() -> showOpenWithMenu(it, players));
        }
        if (!Watchlist.contains(this, it)) {
            opts.add(Tr.s(R.string.wl_add));
            acts.add(() -> Watchlist.add(this, it, null));
        }
        opts.add(Tr.s(R.string.hm_opened_remove));
        acts.add(() -> Opened.remove(this, it));
        opts.add(Tr.s(R.string.hm_opened_clear));
        acts.add(() -> Opened.clear(this));
        glassMenu.show(it.title, opts.toArray(new String[0]), which -> acts.get(which).run());
    }

    /** "Whose is this?" (1.9.2, one row instead of three): each other profile by name, Everyone, Not mine. */
    private void showWhoseMenu(final Nuvio.Item it) {
        final String activeId = Profiles.activeId(this);
        final List<String> opts = new ArrayList<>();
        final List<Runnable> acts = new ArrayList<>();
        for (final Profiles.Profile p : Profiles.list(this)) {
            if (p.id.equals(activeId)) continue;
            opts.add(p.name);
            acts.add(() -> {
                Profiles.assignCwTo(this, it, p.id);
                Say.show(this, Tr.s(R.string.hm_cw_moved, p.name), Toast.LENGTH_SHORT);
            });
        }
        opts.add(Tr.s(R.string.hm_cw_everyone));
        acts.add(() -> {
            Profiles.shareCwForAll(this, it);
            Say.show(this, Tr.s(R.string.hm_cw_shared), Toast.LENGTH_SHORT);
        });
        opts.add(Tr.s(R.string.hm_cw_not_mine));
        acts.add(() -> {
            Profiles.markCwNotMine(this, it);
            Say.show(this, Tr.s(R.string.hm_cw_removed), Toast.LENGTH_SHORT);
        });
        glassMenu.show(Tr.s(R.string.hm_cw_whose), opts.toArray(new String[0]), which -> acts.get(which).run());
    }

    private void hideContinueItem(final Nuvio.Item it) {
        if (it == null || prefs == null) return;
        String key = cwHideKey(it);
        if (key.isEmpty()) return;
        java.util.Map<String, Long> map = parseHiddenCw(prefs.getString(U.P_CW_HIDDEN, ""));
        long stamp = Math.max(it.engaged, System.currentTimeMillis());
        map.put(key, stamp);
        prefs.edit().putString(U.P_CW_HIDDEN, formatHiddenCw(map)).apply();
        Say.show(this, Tr.s(R.string.hm_cw_hidden), Toast.LENGTH_SHORT);
    }

    /** Clean Liquid Glass long-press menu: Details, Continue watching / Open in <player>, optional Open with…. */
    private void showTitleMenu(final Nuvio.Item it, boolean isWatching, final Runnable onLaunch) {
        if (it == null || glassMenu == null) return;
        final List<String> players = U.installedPlayerPkgs(this);
        final boolean multi = players.size() > 1;
        final String openLbl = isWatching ? Tr.s(R.string.hm_continue_action) : Tr.s(R.string.open_in, U.playerLabel(this, U.playerPkg(this)));
        String[] opts = multi
                ? new String[] {Tr.s(R.string.details), openLbl, Tr.s(R.string.open_with)}
                : new String[] {Tr.s(R.string.details), openLbl};
        glassMenu.show(it.title, opts, which -> {
            if (which == 0) openDetails(it);
            else if (which == 1) onLaunch.run();
            else if (multi && which == 2) showOpenWithMenu(it, players);
        });
    }

    private Nuvio.Item findInContinue(Nuvio.Item it) {
        if (it == null) return null;
        for (Nuvio.Item c : cwItems) {
            if (sameContinueTitle(it, c)) return c;
        }
        return null;
    }

    static boolean sameContinueTitle(Nuvio.Item title, Nuvio.Item candidate) {
        if (!mediaType(title).equals(mediaType(candidate))) return false;
        if (title.tmdbId > 0 && (candidate.tmdbId == title.tmdbId || candidate.matchId == title.tmdbId)) return true;
        String ct = candidate.title == null ? "" : candidate.title.trim();
        if (ct.isEmpty()) return false;
        if (title.title != null && ct.equalsIgnoreCase(title.title.trim())) return true;
        return title.origTitle != null && !title.origTitle.trim().isEmpty()
                && ct.equalsIgnoreCase(title.origTitle.trim());
    }

    static String cwHideKey(Nuvio.Item it) {
        if (it == null) return "";
        long id = it.tmdbId > 0 ? it.tmdbId : it.matchId;
        if (id > 0) return mediaType(it) + ":id:" + id;
        String t = it.title == null ? "" : it.title.trim().toLowerCase(java.util.Locale.ROOT);
        t = t.replace('|', ' ').replace('=', ' ').replace('\n', ' ');
        return t.isEmpty() ? "" : mediaType(it) + ":t:" + t;
    }

    static java.util.Map<String, Long> parseHiddenCw(String raw) {
        java.util.Map<String, Long> out = new java.util.LinkedHashMap<>();
        if (raw == null || raw.isEmpty()) return out;
        for (String line : raw.split("\n")) {
            int eq = line.lastIndexOf('=');
            if (eq <= 0) continue;
            String k = line.substring(0, eq).trim();
            if (k.isEmpty()) continue;
            try { out.put(k, Long.parseLong(line.substring(eq + 1).trim())); } catch (Throwable ignored) {}
        }
        return out;
    }

    static String formatHiddenCw(java.util.Map<String, Long> map) {
        if (map == null || map.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        int count = 0;
        for (java.util.Map.Entry<String, Long> e : map.entrySet()) {
            if (count++ >= 120) break;
            if (sb.length() > 0) sb.append('\n');
            sb.append(e.getKey()).append('=').append(e.getValue());
        }
        return sb.toString();
    }

    /** True when the user hid this item and hasn't re-watched it since. */
    static boolean isCwHidden(Nuvio.Item it, java.util.Map<String, Long> hidden) {
        if (it == null || hidden == null || hidden.isEmpty()) return false;
        Long at = hidden.get(cwHideKey(it));
        if (at == null && it.title != null && !it.title.trim().isEmpty()) {
            String titleKey = mediaType(it) + ":t:" + it.title.trim().toLowerCase(java.util.Locale.ROOT)
                    .replace('|', ' ').replace('=', ' ').replace('\n', ' ');
            at = hidden.get(titleKey);
        }
        if (at == null) return false;
        return it.engaged <= 0 || it.engaged <= at;
    }

    static void filterHiddenCw(List<Nuvio.Item> list, java.util.Map<String, Long> hidden) {
        if (list == null || list.isEmpty() || hidden == null || hidden.isEmpty()) return;
        for (int i = list.size() - 1; i >= 0; i--) {
            if (isCwHidden(list.get(i), hidden)) list.remove(i);
        }
    }

    private String remainingLine(Nuvio.Item it) {
        if (!it.minutesKnown()) {
            String pct = it.percentLine(); // only the share watched is known
            return pct != null ? pct : it.meta();
        }
        return it.leftLine();
    }

    private void showItem(Nuvio.Item it, String label) {
        String line = !TextUtils.isEmpty(it.episode) ? it.episode : it.meta();
        String remaining = it.percentLine(); // only the share watched known: no minutes, no "done by"
        if (it.minutesKnown()) {
            remaining = it.leftLine() + " \u00b7 " + Sleep.doneBy(this, it.leftMs());
        }
        String logo = it.logo;
        final String k = it.key();
        String art = heroArt(it);
        cardItem = it;
        cardKey = k;
        if (backBeforeLive(heroKey, pendingHeroKey, k)) heroKey = null; // Live TV's picture may be up: the title comes back whole
        setHero(k, label, it.title, logo, line, it.progress(), remaining, art);
        if (TextUtils.isEmpty(logo) && it.tmdbId > 0) {
            U.IO.execute(() -> {
                String l = Streaming.tmdbLogo(getApplicationContext(), it);
                if (l != null) U.MAIN.post(() -> {
                    it.logo = l;
                    if (k.equals(heroKey)) Img.load(this, l, V.dp(V.still(420)), Img.Lane.HERO, this, null, bm -> {
                        if (bm != null && k.equals(heroKey)) showHeroLogo(l, V.dp(V.still(420)), bm);
                    });
                });
            });
        }
    }

    // --- streaming services (Nuvio Personalized folders)

    /** The services heading: "on" the player Auto picks now, or the one chosen. */
    private void showPlayerName() {
        if (svcSub != null) svcSub.setText(Tr.s(R.string.hm_on_player, U.playerLabel(this, U.playerPkg(this))));
    }

    /**
     * Forgets the player Auto picked, so the next look picks from the apps installed now (Codex's beta.6 review, F1:
     * Nuvio installed while Home was away reached the dock, but Open and Continue watching still used the old pick).
     * The count is read first, so a change after it is seen on the next return. A chosen player stays chosen.
     */
    private void forgetPlayer() {
        playersSeen = Apps.changeCount(this);
        U.clearNuvioCache();
    }

    private void fillServices() {
        showPlayerName(); // the app list changed: Auto's player may have too
        svcRow.removeAllViews();
        int tw = tileW(), th = tileH();
        // With the Cinema Dock, Live TV already has its own dock icon on the first page.
        if (!cinemaDock && liveOnHome()) addLiveTile(tw, th);
        final boolean shown = prefs.getBoolean(U.P_SERVICES, true); // 1.9.2: the whole row off, GitHub #21
        ((TextView) ((ViewGroup) svcSub.getParent()).getChildAt(0)).setText(shown ? Tr.s(R.string.hm_services) : Tr.s(R.string.hm_live_tv)); // all that's left there, in Classic
        svcSub.setVisibility(shown ? View.VISIBLE : View.GONE);
        List<Streaming.Service> ordered = new ArrayList<>();
        for (Streaming.Service sv : Streaming.ALL) {
            if (!prefs.getBoolean("svc_hide_" + sv.key, false) && prefs.getBoolean("svc_pin_" + sv.key, false)) ordered.add(sv);
        }
        for (Streaming.Service sv : Streaming.ALL) {
            if (!prefs.getBoolean("svc_hide_" + sv.key, false) && !prefs.getBoolean("svc_pin_" + sv.key, false)) ordered.add(sv);
        }
        if (!shown) ordered.clear();
        for (final Streaming.Service sv : ordered) {
            final int pad = V.dp(3);
            final FrameLayout wrap = new FrameLayout(this);
            wrap.setFocusable(true);
            wrap.setFocusableInTouchMode(true);
            wrap.setClipChildren(false);
            wrap.setClipToPadding(false);
            wrap.setLayoutParams(new LinearLayout.LayoutParams(tw + pad * 2, th + pad * 2));

            final FrameLayout t = new FrameLayout(this);
            V.round(t, 11);
            // Clear glass (or the flat colour of the service's own cover) and the brand logo, with a neutral rim.
            final int[] tileFill = {SVC_FILL, SVC_FILL_FOCUS};
            final GradientDrawable tileBg = V.shape(tileFill[0], 11, V.HAIRLINE);
            t.setBackground(tileBg);
            final TextView name = V.text(this, sv.name, 12, 800, V.TEXT);
            name.setGravity(Gravity.CENTER);
            name.setMaxLines(2);
            t.addView(name, U.flp(U.MATCH, U.WRAP, Gravity.CENTER, 4, 0, 4, 0));
            final boolean hasLogo = !TextUtils.isEmpty(sv.logo);
            final ImageView cover = V.image(this, hasLogo ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_CROP);
            if (hasLogo) {
                // Until it is measured (and if it turns out to be a picture), a logo fits the tile's logo box.
                int px = Math.round(tw * (1 - LogoFit.BOX_W) / 2), py = Math.round(th * (1 - LogoFit.BOX_H) / 2);
                cover.setPadding(px, py, px, py);
            }
            t.addView(cover, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));
            final String art = hasLogo ? sv.logo : sv.cover;
            final LogoFit.Art ready = LogoFit.cached(art, tw, th);
            if (ready != null) {
                showLogo(wrap, tileBg, tileFill, name, cover, ready, false);
            } else if (!TextUtils.isEmpty(art)) {
                final Context app = getApplicationContext();
                U.IMG.execute(() -> {
                    final LogoFit.Art a = LogoFit.load(app, art, tw, th);
                    if (a != null) U.MAIN.post(() -> showLogo(wrap, tileBg, tileFill, name, cover, a, true));
                });
            }
            FrameLayout.LayoutParams innerLp = new FrameLayout.LayoutParams(tw, th, Gravity.CENTER);
            wrap.addView(t, innerLp);

            final View ring = new View(this);
            ring.setBackground(new EdgeRing(V.dpf(14), pad));
            ring.setAlpha(0f);
            wrap.addView(ring, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

            wrap.setContentDescription(sv.name);
            // Focus keeps the logo as it is (no brand animation): a lighter tile and the ring, like the other cards.
            wrap.setOnFocusChangeListener((v, has) -> {
                wrap.animate().scaleX(cardZoom(wrap, has)).scaleY(cardZoom(wrap, has))
                        .setDuration(focusMs()).setInterpolator(new DecelerateInterpolator()).start();
                if (!glideFocus(wrap, has)) ring.animate().alpha(has ? 1f : 0f).setDuration(focusMs()).start();
                tileBg.setColor(tileFill[has ? 1 : 0]);
                if (has) {
                    setHero("svc:" + sv.key, Tr.s(R.string.sv_streaming_on, U.playerLabel(this, U.playerPkg(this))), sv.name, sv.logo,
                            Tr.s(R.string.hm_svc_line), 0, null, sv.hero);
                }
            });
            wrap.setTag("svc:" + sv.key); // focus and Details' return find the same service after a refill
            wrap.setOnClickListener(v -> openService(sv.key));
            wrap.setOnLongClickListener(v -> { serviceMenu(sv); return true; });
            addToRow(svcRow, wrap);
        }
        shelvesChanged();
        refreshDockCaption();
    }

    /** Service tile glass, unfocused and focused. */
    private static final int SVC_FILL = 0x12FFFFFF, SVC_FILL_FOCUS = 0x24FFFFFF;

    /**
     * Puts a fitted logo on its service tile: a trimmed logo at its exact size in the middle (on its cover's flat
     * colour, if it came from one); a picture as before. Fades in unless it was ready in memory.
     */
    private static void showLogo(View wrap, GradientDrawable tileBg, int[] tileFill, TextView name, ImageView cover,
                                 LogoFit.Art a, boolean fade) {
        cover.setImageBitmap(a.bitmap);
        if (a.trimmed) {
            cover.setScaleType(ImageView.ScaleType.FIT_XY);
            cover.setPadding(0, 0, 0, 0);
            cover.setLayoutParams(new FrameLayout.LayoutParams(a.bitmap.getWidth(), a.bitmap.getHeight(), Gravity.CENTER));
            if (a.bg != 0) {
                tileFill[0] = a.bg;
                tileFill[1] = LogoFit.lighten(a.bg, 0.14f);
                tileBg.setColor(tileFill[wrap.hasFocus() ? 1 : 0]);
            }
        }
        name.setVisibility(View.GONE);
        if (fade) fadeIn(cover);
    }

    private void serviceMenu(final Streaming.Service sv) {
        final boolean pinned = prefs.getBoolean("svc_pin_" + sv.key, false);
        int hiddenCount = 0;
        for (Streaming.Service s : Streaming.ALL) if (prefs.getBoolean("svc_hide_" + s.key, false)) hiddenCount++;
        final String pin = pinned ? Tr.s(R.string.hm_svc_unpin) : Tr.s(R.string.hm_svc_pin);
        final String[] items = hiddenCount > 0
                ? new String[] {pin, Tr.s(R.string.hide_from_home), Tr.s(R.string.hm_svc_show_hidden, hiddenCount)}
                : new String[] {pin, Tr.s(R.string.hide_from_home)};
        glassMenu.show(sv.name, items, which -> {
            if (which == 0) prefs.edit().putBoolean("svc_pin_" + sv.key, !pinned).apply();
            else if (which == 1) prefs.edit().putBoolean("svc_hide_" + sv.key, true).apply();
            else {
                SharedPreferences.Editor e = prefs.edit();
                for (Streaming.Service s : Streaming.ALL) e.remove("svc_hide_" + s.key);
                e.apply();
            }
        });
    }

    private void addLiveTile(int tw, int th) {
        final int pad = V.dp(3);
        final FrameLayout wrap = new FrameLayout(this);
        wrap.setFocusable(true);
        wrap.setFocusableInTouchMode(true);
        wrap.setClipChildren(false);
        wrap.setClipToPadding(false);
        wrap.setLayoutParams(new LinearLayout.LayoutParams(tw + pad * 2, th + pad * 2));

        final FrameLayout t = new FrameLayout(this);
        V.round(t, 11);
        t.setBackground(V.shape(0x1FFF5A5A, 11, V.HAIRLINE));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        col.setPadding(V.dp(14), 0, V.dp(10), 0);
        TextView dot = V.caps(this, "\u25cf " + Tr.s(R.string.hm_live), 8.5f, 0xFFFF6B6B);
        dot.setSingleLine(true);
        col.addView(dot, new LinearLayout.LayoutParams(-2, -2));
        TextView name = V.text(this, Tr.s(R.string.hm_tv_guide), 13, 800, V.TEXT);
        name.setSingleLine(true);
        name.setTextScaleX(V.narrower(name.getPaint().measureText(name.getText().toString()), tw - V.dp(24))); // German fills the tile (1.9.2)
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-2, -2);
        np.topMargin = V.dp(2);
        col.addView(name, np);
        t.addView(col, new FrameLayout.LayoutParams(tw, th, Gravity.CENTER));
        wrap.addView(t, new FrameLayout.LayoutParams(tw, th, Gravity.CENTER));

        final View ring = new View(this);
        ring.setBackground(new EdgeRing(V.dpf(14), pad));
        ring.setAlpha(0f);
        wrap.addView(ring, new FrameLayout.LayoutParams(-1, -1));

        wrap.setContentDescription(Tr.s(R.string.hm_live_guide_desc));
        wrap.setOnFocusChangeListener((v, has) -> {
            wrap.animate().scaleX(cardZoom(wrap, has)).scaleY(cardZoom(wrap, has))
                    .setDuration(focusMs()).setInterpolator(new DecelerateInterpolator()).start();
            if (!glideFocus(wrap, has)) ring.animate().alpha(has ? 1f : 0f).setDuration(focusMs()).start();
            if (has) {
                showLiveHero();
                showLiveBackdrop();
                liveFocusView = wrap;
                queueLivePreview();
            } else {
                stopLivePreview();
            }
        });
        wrap.setTag("svc:live");
        wrap.setOnClickListener(v -> openLiveGuide());
        wrap.setOnLongClickListener(v -> { liveTileMenu(); return true; });
        addToRow(svcRow, wrap);
    }

    /** Shows currently airing Live TV program in the hero when the Live TV tile is focused. */
    private void showLiveHero() {
        String app = Apps.liveTvApp(this);
        if (app != null) {
            // Live TV opens another app (1.7.0): its name, no "on now" from Vesper's guide
            liveChips = null;
            setHero("svc:live", Tr.s(R.string.hm_live_tv), Apps.labelOf(this, app), null,
                    Tr.s(R.string.hm_live_app_line), 0, null, null);
            return;
        }
        GuideActivity.LiveNow ln = liveNow;
        if (ln != null && ln.isCurrent()) {
            liveChips = ln.others.isEmpty() ? null : ln.others;
            setHero("svc:live", "\u25cf " + Tr.s(R.string.hm_live_tv) + "  \u00b7  " + Tr.s(R.string.hm_on_now), ln.titleLine(), null,
                    ln.subtitleShort(), ln.progress(), ln.remainingLine(), null);
        } else {
            liveChips = null; // not the channels of a playlist that was removed meanwhile
            setHero("svc:live", Tr.s(R.string.hm_live_tv), Tr.s(R.string.hm_tv_guide), null,
                    Tr.s(R.string.hm_live_line), 0, null, null);
        }
        if (ln == null || !ln.isCurrent() || System.currentTimeMillis() - liveNowAt > 5 * 60_000L) {
            loadLiveNow(false);
        }
    }

    private void loadLiveNow(boolean force) {
        if (!liveOnHome()) return; // nothing on Home shows what's on now
        if (Apps.liveTvApp(this) != null) return; // Live TV opens another app: Vesper's guide isn't read (1.7.0)
        if (!force && liveNow != null && liveNow.isCurrent() && System.currentTimeMillis() - liveNowAt < 5 * 60_000L) return;
        liveNowAt = System.currentTimeMillis();
        final Context app = getApplicationContext();
        U.IO.execute(() -> {
            final GuideActivity.LiveNow ln = GuideActivity.loadOnNow(app);
            U.MAIN.post(() -> {
                if (ln == null && liveNow == null) return;
                liveNow = ln; // nothing on now any more (or its playlist is gone): the plain Live TV tile
                if (liveHeroUp()) { // not when the highlight is leaving Live TV (1.9.0, Codex)
                    heroKey = null;
                    showLiveHero();
                }
            });
        });
    }

    /** Dedicated dark atmospheric crimson/indigo broadcast backdrop when the TV Guide tile is focused. */
    private void showLiveBackdrop() {
        if (wallpaperMode()) return; // your wallpaper stays
        if (picturesAway()) return; // restorePictures draws it when Home is back
        if (liveWallBitmap != null && !liveWallBitmap.isRecycled()) {
            if (wall != null) {
                showOnWall(liveWallBitmap, 0, null);
                wpActive = false;
                if (root.getBackground() != null) root.setBackground(null);
                setTextShade(Tone.NONE); // Vesper's own dark picture
            }
            if (prefs.getBoolean("art_colours", true)) setAccent(LIVE_RED);
            return;
        }
        U.IO.execute(() -> {
            final Bitmap bm = bakeLiveBackdrop(1280, 720); // sharper than the old 960x540 when stretched to 4K
            U.MAIN.post(() -> {
                if (picturesAway()) return; // Home let go of its pictures meanwhile: drawn again when it's back
                liveWallBitmap = bm; // kept for next time either way
                if (!liveHeroUp() || wallpaperMode()) return; // the highlight left Live TV meanwhile (1.9.0)
                if (wall != null) {
                    showOnWall(bm, 0, null);
                    wpActive = false;
                    if (root.getBackground() != null) root.setBackground(null);
                    setTextShade(Tone.NONE);
                }
                if (prefs.getBoolean("art_colours", true)) setAccent(LIVE_RED);
            });
        });
    }

    // ------------------------------------------------------------------ live preview behind Live TV

    /** After Live TV has had focus for a moment, the channel on now starts playing muted behind it. */
    private void queueLivePreview() {
        U.MAIN.removeCallbacks(liveStart);
        U.MAIN.postDelayed(liveStart, 1500);
    }

    /** The "on now" channel is from a playlist that has been removed or replaced since. */
    private boolean liveNowGone() {
        GuideActivity.LiveNow ln = liveNow;
        return ln != null && ln.plId != null && !ln.plId.equals(Playlist.id(this));
    }

    private void startLivePreview() {
        final GuideActivity.LiveNow ln = liveNow;
        if (!started || ambient || ln == null || !ln.isCurrent() || ln.streams == null || ln.streams.length() == 0) return;
        if (Apps.liveTvApp(this) != null) return; // Live TV opens another app: no preview of Vesper's channels (1.7.0)
        if (liveNowGone()) return;
        if (liveFocusView == null || !liveFocusView.hasFocus()) return;
        JSONObject st = ln.streams.optJSONObject(0);
        if (st == null) return;
        final String url = st.optString("u");
        if (TextUtils.isEmpty(url)) return;
        final java.util.Map<String, String> h = GuideActivity.headers(st);
        final int token = ++liveToken;
        U.IO.execute(() -> {
            // A 720p variant is plenty behind the Home text and keeps the Shield light. Links from your own playlist
            // are only looked into when they're HLS (one-connection and one-time-token providers).
            String cc = ln.chKey != null && ln.chKey.indexOf(':') > 0 ? ln.chKey.substring(0, ln.chKey.indexOf(':')) : "";
            final String[] best = GuideActivity.shouldProbe(cc, url) ? GuideActivity.bestVariant(url, h, 720, Playlist.CC.equals(cc)) : new String[] {url, null};
            U.MAIN.post(() -> {
                if (token != liveToken || !started || liveFocusView == null || !liveFocusView.hasFocus()) return;
                ensureLiveVideo();
                try {
                    liveVideo.setVisibility(View.VISIBLE);
                    liveVideo.setVideoURI(Uri.parse(best[0]), h);
                    liveVideo.start();
                } catch (Throwable t) {
                    stopLivePreview();
                }
            });
        });
    }

    private void ensureLiveVideo() {
        if (liveVideo != null) return;
        liveVideo = new LiveVideo(this);
        // Never take focus or sound from Home: the remote stays on Live TV and other audio keeps playing.
        liveVideo.setFocusable(false);
        liveVideo.setFocusableInTouchMode(false);
        liveVideo.setAudioFocusRequest(AudioManager.AUDIOFOCUS_NONE);
        liveVideo.setOnPreparedListener(mp -> { mp.setVolume(0f, 0f); mp.setLooping(false); });
        liveVideo.setOnInfoListener((mp, what, extra) -> {
            if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) revealLive();
            return false;
        });
        liveVideo.setOnErrorListener((mp, what, extra) -> { stopLivePreview(); return true; });
        liveVideo.setOnCompletionListener(mp -> stopLivePreview());
        liveVideo.setVisibility(View.GONE);
        // Behind the backdrop: the backdrop fading out is what reveals the picture.
        int at = wall == null ? 0 : Math.max(0, root.indexOfChild(wall));
        root.addView(liveVideo, at, new FrameLayout.LayoutParams(U.MATCH, U.MATCH, Gravity.CENTER));
    }

    private void revealLive() {
        if (livePlaying || liveVideo == null || liveVideo.getVisibility() != View.VISIBLE) return;
        livePlaying = true;
        if (wall != null) wall.animate().alpha(0f).setDuration(900).setInterpolator(new DecelerateInterpolator()).start();
        refreshDockCaption();
    }

    private void stopLivePreview() {
        U.MAIN.removeCallbacks(liveStart);
        liveToken++;
        boolean was = livePlaying;
        livePlaying = false;
        if (liveVideo != null) {
            try { liveVideo.stopPlayback(); } catch (Throwable ignored) {}
            liveVideo.setVisibility(View.GONE);
        }
        if (wall != null && wall.getAlpha() < 1f) wall.animate().alpha(1f).setDuration(was ? 350 : 0).start();
        if (was) refreshDockCaption();
    }

    /**
     * OK on Live TV: the app chosen under Settings › Live TV › Live TV opens (1.7.0); otherwise full screen on the
     * channel already playing, or the TV guide. An app that won't open falls back to the guide.
     */
    private void openLiveGuide() {
        String app = Apps.liveTvApp(this);
        if (app != null) {
            stopLivePreview();
            if (Apps.launchPackage(this, app)) return;
        }
        Intent i = new Intent(this, GuideActivity.class);
        GuideActivity.LiveNow ln = liveNow;
        if (livePlaying && ln != null && ln.chKey != null && ln.chKey.indexOf(':') > 0 && !liveNowGone()) {
            String[] k = ln.chKey.split(":", 2);
            i.setData(Uri.parse("vesper://guide?cc=" + Uri.encode(k[0]) + "&ch=" + Uri.encode(k[1]) + "&play=1"));
        }
        stopLivePreview();
        startActivity(i);
    }

    /** "Also live" channels as small glass chips; logos on a clear background become white silhouettes. */
    private void fillHeroChips(List<String[]> chans) {
        if (heroChips == null) return;
        heroChips.removeAllViews();
        if (chans == null || chans.isEmpty()) { heroChips.setVisibility(View.GONE); return; }
        for (int k = 0; k < chans.size() && k < 3; k++) {
            final String[] ch = chans.get(k);
            final FrameLayout chip = new FrameLayout(this);
            chip.setBackground(V.shape(0x1CFFFFFF, 11, V.EDGE_LIGHT));
            chip.setPadding(V.dp(9), 0, V.dp(9), 0);
            chip.setContentDescription(ch[0]);
            TextView name = V.text(this, ch[0], 10.5f, 600, U.alpha(V.TEXT, 0.92f));
            name.setSingleLine(true);
            chip.addView(name, new FrameLayout.LayoutParams(U.WRAP, U.WRAP, Gravity.CENTER));
            heroChips.addView(chip, lp(U.WRAP, V.dp(22), k == 0 ? 0 : 6, 0, 0, 0));
            if (!TextUtils.isEmpty(ch[1])) {
                Img.load(this, ch[1], V.dp(96), bm -> {
                    if (bm == null || !clearLogo(bm) || chip.getParent() != heroChips) return;
                    ImageView iv = new ImageView(this);
                    iv.setAdjustViewBounds(true);
                    iv.setMaxWidth(V.dp(58));
                    iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    iv.setImageBitmap(bm);
                    iv.setColorFilter(0xEBFFFFFF, PorterDuff.Mode.SRC_IN);
                    chip.removeAllViews();
                    chip.addView(iv, new FrameLayout.LayoutParams(U.WRAP, V.dp(12), Gravity.CENTER));
                });
            }
        }
        heroChips.setVisibility(View.VISIBLE);
    }

    private static boolean clearLogo(Bitmap b) {
        if (!b.hasAlpha() || b.getWidth() < 4 || b.getHeight() < 4) return false;
        int w = b.getWidth() - 1, h = b.getHeight() - 1;
        int[] corners = {b.getPixel(0, 0), b.getPixel(w, 0), b.getPixel(0, h), b.getPixel(w, h)};
        for (int p : corners) if ((p >>> 24) > 24) return false;
        // A wordmark is mostly see-through; a badge (solid block with rounded corners) is not,
        // and would turn into a plain white tile once tinted, so it keeps its name instead.
        int clear = 0, n = 0;
        for (int y = 0; y < 12; y++)
            for (int x = 0; x < 24; x++, n++)
                if ((b.getPixel(x * w / 23, y * h / 11) >>> 24) <= 24) clear++;
        return clear >= n * 0.3f;
    }

    // ------------------------------------------------------------------ evening, sleep chip

    /** From half an hour after sunset until sunrise (local times from the weather service). */
    private boolean eveningNow() { return V.eveningNow(this); }

    private void updateEvening(boolean animate) {
        boolean e = eveningNow();
        if (wall == null) { evening = e; return; }
        float target = e ? 1f : 0f;
        if (e == evening && Math.abs(wall.tone() - target) < 0.01f) return;
        evening = e;
        if (toneAnim != null) toneAnim.cancel();
        if (!animate) { wall.setTone(target); return; }
        toneAnim = ValueAnimator.ofFloat(wall.tone(), target);
        toneAnim.setDuration(4000);
        toneAnim.addUpdateListener(a -> { if (wall != null) wall.setTone((Float) a.getAnimatedValue()); });
        toneAnim.start();
    }

    private static int minuteOfDay(org.json.JSONArray a) {
        if (a == null) return -1;
        String t = a.optString(0, "");
        int i = t.indexOf('T');
        if (i < 0 || t.length() < i + 6) return -1;
        try {
            return Integer.parseInt(t.substring(i + 1, i + 3)) * 60 + Integer.parseInt(t.substring(i + 4, i + 6));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private void updateSleepChip() {
        if (sleepChip == null) return;
        long at = Sleep.at(this);
        boolean on = Sleep.active(this); // also just after its time, while the alarm is on its way (Android 12 and 13)
        if (on) sleepChipText.setText(Sleep.clock(this, at));
        boolean wasFocused = sleepChip.hasFocus();
        U.gone(sleepChip, !on);
        refreshProfileChip();
        if (!on && wasFocused) {
            View next = profileBtn != null && profileBtn.getVisibility() == View.VISIBLE ? profileBtn
                    : (searchBtn != null ? searchBtn : spotBtn);
            if (next != null) next.post(next::requestFocus);
        }
    }

    /**
     * 1.8.0 (a Reddit ask): hold OK on the gear for the few things you otherwise look for all over the TV. Only what
     * works on this TV is listed. Wi-Fi and Sound are the TV's own pages (an app can't switch them), and the TV's
     * settings, which this hold opened in 1.7.0, come last.
     */
    private void openQuickMenu() {
        if (glassMenu == null) return;
        final List<String> opts = new ArrayList<>();
        final List<Runnable> acts = new ArrayList<>();
        if (Sleep.possible(this)) {
            opts.add(Tr.s(R.string.hm_quick_off));
            acts.add(() -> Sleep.now(this, null));
            opts.add(Sleep.active(this) ? SettingsActivity.dot(Tr.s(R.string.hm_sleep_timer), Sleep.clock(this, Sleep.at(this)))
                    : Tr.s(R.string.hm_sleep_timer));
            acts.add(this::openSleepTimer);
        }
        if (Apps.mayOpen(this, Settings.ACTION_WIFI_SETTINGS)) {
            opts.add(Tr.s(R.string.hm_quick_wifi));
            acts.add(() -> openSetting(Settings.ACTION_WIFI_SETTINGS));
        }
        // Not on a Shield: its settings (Android 11) list a sound page that isn't in them, and stop when it's opened
        if (Apps.mayOpen(this, Settings.ACTION_SOUND_SETTINGS) && !U.isShield()) {
            opts.add(Tr.s(R.string.hm_quick_sound));
            acts.add(() -> openSetting(Settings.ACTION_SOUND_SETTINGS));
        }
        final String bluetooth = Apps.firstToOpen(this, Apps.BLUETOOTH); // 1.9.1, with the same guard as Wi-Fi's
        if (bluetooth != null) {
            opts.add(Tr.s(R.string.hm_quick_bluetooth));
            acts.add(() -> openSetting(bluetooth));
        }
        // 1.9.1: a dark layer over the whole screen until the morning, on every TV
        opts.add(SettingsActivity.dot(Tr.s(R.string.hm_quick_night_dim), NightDim.on(prefs) ? Tr.s(R.string.on) : Tr.s(R.string.off)));
        acts.add(() -> {
            NightDim.toggle(prefs);
            NightDim.apply(this, reducedMotion, true);
        });
        if (HomeButtonService.hasRecents(this)) {
            opts.add(Tr.s(R.string.hm_quick_recents));
            acts.add(HomeButtonService::recents);
        }
        opts.add(SettingsIndex.shownTitle(SettingsIndex.SYSTEM, U.isShield() ? "shield" : U.isXgimi() ? "xgimi" : ""));
        acts.add(() -> openSetting(Settings.ACTION_SETTINGS));
        glassMenu.show(null, opts.toArray(new String[0]), which -> acts.get(which).run());
    }

    /** Sets a timer, or changes the one that's running. */
    private void openSleepTimer() {
        if (Sleep.active(this)) {
            openSleepMenu();
            return;
        }
        final int[] minutes = {30, 60, 90};
        String[] opts = new String[minutes.length + 1];
        for (int i = 0; i < minutes.length; i++) opts[i] = Tr.s(R.string.unit_minutes, minutes[i]);
        opts[minutes.length] = Tr.s(R.string.hm_sleep_at);
        glassMenu.show(Tr.s(R.string.hm_sleep_timer), opts, which -> {
            if (which == minutes.length) {
                pickSleepTime();
                return;
            }
            Sleep.start(this, minutes[which]);
            updateSleepChip();
        });
    }

    /** GitHub #8: a time of the day, the coming twelve hours in half hours (the timer's own menu adds fifteen minutes). */
    private void pickSleepTime() {
        final long[] at = Sleep.halfHours(System.currentTimeMillis(), 24, java.util.TimeZone.getDefault());
        String[] opts = new String[at.length];
        for (int i = 0; i < opts.length; i++) opts[i] = Sleep.clock(this, at[i]);
        glassMenu.show(Tr.s(R.string.hm_sleep_timer), opts, which -> {
            Sleep.startAt(this, at[which]);
            updateSleepChip();
        });
    }

    private void openSleepMenu() {
        if (glassMenu == null || !Sleep.active(this)) return;
        String label = Sleep.label(this);
        String heading = TextUtils.isEmpty(label) ? Tr.s(R.string.hm_sleep_timer) : Tr.s(R.string.hm_sleep_timer) + "  \u00b7  " + label;
        glassMenu.show(heading, new String[] {Tr.s(R.string.hm_sleep_15), Tr.s(R.string.hm_sleep_30), Tr.s(R.string.hm_sleep_cancel)}, which -> {
            if (which == 0 || which == 1) {
                int add = which == 0 ? 15 : 30;
                long nextAt = Math.max(System.currentTimeMillis(), Sleep.at(this)) + add * 60_000L;
                int mode = Sleep.mode(this);
                Sleep.set(this, mode != 0 ? mode : add, nextAt, Tr.s(R.string.hm_sleep_until, Sleep.END));
            } else if (which == 2) {
                Sleep.stop(this);
            }
            updateSleepChip();
        });
    }

    private static Bitmap bakeLiveBackdrop(int w, int h) {
        int[] px = new int[w * h];
        java.util.Random rnd = new java.util.Random(77);
        // Aurora ribbons: three soft bands of crimson, magenta and violet light sweeping from the lower
        // left to the upper right on a slow wave, each with a long faint "curtain" above it. They fade
        // out towards the left so the title stays on calm, dark ground. Distances are in screen-width
        // units so the shapes keep their form; the wall's slow pan makes them drift a little.
        final float inv = 1f / w, ar = h * inv;
        final float[][] col = {{235, 45, 70}, {200, 50, 150}, {110, 60, 220}};
        final float[] amp = {0.62f, 0.42f, 0.36f};
        for (int y = 0; y < h; y++) {
            float v = y / (float) h, vy = v * ar;
            for (int x = 0; x < w; x++) {
                float u = x / (float) w;
                float r = 7f + 3f * v, g = 8f + 2f * v, b = 14f + 4f * v;
                float fade = liveSmooth(0.08f, 0.55f, u) * (0.55f + 0.45f * liveSmooth(0.2f, 0.9f, u));
                for (int k = 0; k < 3; k++) {
                    float cy = (0.62f - 0.50f * u + 0.07f * k) * ar
                            + 0.040f * (float) Math.sin(6.2f * u + 1.7f * k)
                            + 0.018f * (float) Math.sin(13.0f * u + 0.6f + k);
                    float th = 0.030f + 0.020f * (float) Math.sin(4.0f * u + k * 2.1f + 1f);
                    float d = (vy - cy) / th;
                    float band = (float) Math.exp(-d * d);
                    float curtain = d < 0 ? (float) Math.exp(d * 0.22f) * 0.42f : (float) Math.exp(-d * 1.4f) * 0.42f;
                    float e = (band * 0.65f + curtain * 0.35f) * amp[k] * fade;
                    r += col[k][0] * e;
                    g += col[k][1] * e;
                    b += col[k][2] * e;
                }
                float n = (rnd.nextFloat() - 0.5f) * 2.2f;             // grain keeps gradients free of banding
                px[y * w + x] = livePack(r + n, g + n, b + n);
            }
        }
        Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        bm.setPixels(px, 0, w, 0, 0, w, h);
        return bm;
    }

    private static float liveSmooth(float e0, float e1, float x) {
        float t = Math.max(0f, Math.min(1f, (x - e0) / (e1 - e0)));
        return t * t * (3f - 2f * t);
    }

    private static int livePack(float r, float g, float b) {
        int R = Math.max(0, Math.min(255, Math.round(r)));
        int G = Math.max(0, Math.min(255, Math.round(g)));
        int B = Math.max(0, Math.min(255, Math.round(b)));
        return 0xFF000000 | (R << 16) | (G << 8) | B;
    }

    private void openService(String key) {
        Streaming.Service s = Streaming.find(key);
        if (!Streaming.canBrowse(this, s)) {
            if (!Apps.launchPackage(this, U.nuvioPkg(this))) {
                // what's missing is the key for this service's titles, not Nuvio: the viewer may use another player
                Say.show(this, (s == null ? "" : s.name + " \u00b7 ") + Tr.s(R.string.tmdb_needed), Toast.LENGTH_SHORT);
            }
            return;
        }
        startActivity(new Intent(this, ServiceActivity.class).putExtra("service", key));
    }

    // --- apps (pinned) + All apps (or Cinema Dock icons)

    private void fillApps() {
        if (cinemaDock) { fillDock(); return; }
        if (appsRow == null) return;
        appsRow.removeAllViews();
        for (final Apps.App a : pinned()) {
            LinearLayout p = V.pill(this, 42, 6, 16);
            ImageView ic = V.image(this, ImageView.ScaleType.CENTER_CROP);
            ic.setImageDrawable(a.icon);
            ic.setBackground(V.shape(V.GLASS_STRONG, 15, 0));
            V.circle(ic);
            p.addView(ic, new LinearLayout.LayoutParams(V.dp(30), V.dp(30)));
            p.addView(V.text(this, a.label, 11.5f, 600, V.TEXT), lp(U.WRAP, U.WRAP, 10, 0, 0, 0));
            p.setContentDescription(a.label);
            p.setTag("app:" + a.pkg);
            p.setOnClickListener(v -> Apps.launch(this, a, v, reducedMotion));
            p.setOnLongClickListener(v -> { appMenu(a); return true; });
            addToRow(appsRow, p);
        }
        final LinearLayout all = V.pill(this, 42, 6, 18);
        FrameLayout dot = new FrameLayout(this);
        dot.setBackground(V.shape(0x24FFFFFF, 15, 0));
        // the dock's star among the dots (1.9.1), as large as the circle allows, standing still
        Icon g = new Icon(this, Icon.STAR_GRID);
        g.setAccentColor(classicStarColour(false));
        classicStar = g;
        classicAll = all;
        dot.addView(g, U.flp(V.dp(26), V.dp(26), Gravity.CENTER));
        all.addView(dot, new LinearLayout.LayoutParams(V.dp(30), V.dp(30)));
        all.addView(V.text(this, Tr.s(R.string.hm_all_apps), 11.5f, 600, V.TEXT), lp(U.WRAP, U.WRAP, 10, 0, 0, 0));
        V.tint(all, V.TEXT);
        all.setOnFocusChangeListener((v, has) -> V.stylePill(all, has, 21, () -> g.setAccentColor(classicStarColour(has)))); // V.pill's own, and the star
        all.setTag("app:*all");
        all.setOnClickListener(v -> startFrom(v, new Intent(this, AllAppsActivity.class)));
        all.setOnLongClickListener(v -> allAppsHeld(v, false)); // 1.9.1: the app opened last (Classic shows no uploaded icon)
        addToRow(appsRow, all);
    }

    private static final String DOCK_TAG = "dock:";
    private static final String RING_TAG = "dock-ring";
    /** A dock tile's sheen, which comes back to full for a moment when the tile is pressed (1.9.1). */
    private static final String CAP_TAG = "dock-cap";

    private void fillDock() {
        if (dockRow == null) return;
        // A redraw (an app reordered, installed or updated) must not throw focus out of the dock.
        View had = getCurrentFocus();
        boolean keepFocus = had != null && had.getParent() == dockRow;
        Object keepTag = keepFocus ? had.getTag() : null;
        int keepIndex = keepFocus ? dockRow.indexOfChild(had) : -1;
        dockRow.removeAllViews();
        int count = 0;
        boolean movingFound = false;
        final List<Apps.App> apps = pinned();
        dockShape = Dock.shape(prefs.getInt(U.P_DOCK_SHAPE, Dock.SQUARE)); // 1.9.2
        dockTall = Dock.tall(dockShape, Math.min(apps.size(), Apps.DOCK_MAX), liveOnHome(), U.W - 2 * V.px(EDGE));
        for (final Apps.App a : apps) {
            if (count >= Apps.DOCK_MAX) break;
            count++;
            FrameLayout item = dockIconWrap(dockPicture(a), Dock.broad(dockShape, dockTall), a.label, this::restoreSpotlightIfNeeded, null);
            item.setTag(DOCK_TAG + a.pkg);
            if (a.pkg.equals(movingPkg)) { markMoving(item); movingFound = true; }
            item.setOnClickListener(v -> Apps.launch(this, a, v, reducedMotion));
            item.setOnLongClickListener(v -> { appMenu(a); return true; });
            dockRow.addView(item, lp(item.getLayoutParams().width, item.getLayoutParams().height, count == 1 ? 0 : Dock.GAP, 0, 0, 0));
        }
        if (!movingFound) movingPkg = null;
        if (count > 0) {
            // A thin divider sets Live TV and All apps apart from your apps; the gaps on both sides match the
            // gaps between apps (10 dp from art to art).
            View div = new View(this);
            div.setBackground(V.shape(0x33FFFFFF, 0.5f, 0));
            div.setFocusable(false);
            dockRow.addView(div, lp(Dock.divider(), V.dp(22), 7, 0, 7, 0));
        }

        liveFocusView = null;
        if (liveAnim != null) liveAnim.cancel();
        liveSet = null;
        if (liveOnHome()) addLiveDockTile();

        // All Apps dock icon (custom icon if uploaded, else Vesper's star among eight dots on glass, 1.9.1)
        View allInner;
        if (starAnim != null) starAnim.cancel();
        allStar = null;
        Drawable customAll = Apps.loadCustomIcon(this, Apps.ICON_ALLAPPS);
        if (customAll != null) {
            ImageView aic = V.image(this, ImageView.ScaleType.CENTER_CROP);
            aic.setImageDrawable(customAll);
            aic.setBackground(dockGround(0x22FFFFFF));
            allInner = aic;
        } else {
            FrameLayout defAll = new FrameLayout(this);
            defAll.setBackground(dockGround(0x1DFFFFFF));
            Icon gridIcon = new Icon(this, Icon.STAR_GRID);
            gridIcon.setColor(V.TEXT);
            gridIcon.setAccentColor(liveSetColour()); // the artwork's colour, or the theme's with art colours off
            defAll.addView(gridIcon, U.flp(dockSign(), dockSign(), Gravity.CENTER));
            gridIcon.landAt(starLandsAt); // the welcome's star may be on its way here
            allStar = gridIcon;
            allInner = defAll;
        }
        FrameLayout allItem = dockIconWrap(allInner, Tr.s(R.string.hm_all_apps), () -> {
            restoreSpotlightIfNeeded();
            starLit(true);
        }, () -> starLit(false));
        allItem.setOnClickListener(v -> startFrom(v, new Intent(this, AllAppsActivity.class)));
        allItem.setOnLongClickListener(v -> allAppsHeld(v, true)); // 1.9.1: the app opened last, and Reset icon
        dockRow.addView(allItem);
        allItem.setTag(DOCK_TAG + "all");

        if (keepFocus && dockRow.getChildCount() > 0) {
            View t = keepTag == null ? null : dockRow.findViewWithTag(keepTag);
            if (t == null) t = dockTileAt(keepIndex);
            if (t != null) t.requestFocus();
        }
    }

    /** How the dock's tiles are now (1.9.2): the shape chosen, and their height in px. */
    private int dockShape = Dock.SQUARE, dockTall;

    /** An app's picture for the dock: its icon, or in a wide tile its own wide picture. Without one: its icon in the tile's shape, on its colour. */
    private View dockPicture(Apps.App a) {
        boolean wide = Dock.wide(dockShape);
        ImageView ic = V.image(this, ImageView.ScaleType.CENTER_CROP);
        ic.setImageDrawable(wide && a.banner != null ? a.banner : a.icon);
        if (!wide || a.banner != null) {
            ic.setBackground(dockGround(wide ? 0x88141822 : 0x22FFFFFF)); // under a picture that's see-through
            return ic;
        }
        int small = dockTall * 5 / 7;
        V.round(ic, Dock.iconCorner(dockShape, small));
        FrameLayout t = new FrameLayout(this);
        t.setBackground(a.tint());
        t.addView(ic, new FrameLayout.LayoutParams(small, small, Gravity.CENTER));
        return t;
    }

    /** Live TV dock icon (custom icon if uploaded, else a small TV with Vesper's star on glass, 1.9.1). */
    private void addLiveDockTile() {
        View liveInner;
        Drawable customLive = Apps.loadCustomIcon(this, Apps.ICON_LIVETV);
        if (customLive != null) {
            ImageView lic = V.image(this, ImageView.ScaleType.CENTER_CROP);
            lic.setImageDrawable(customLive);
            lic.setBackground(dockGround(0x22FFFFFF));
            liveInner = lic;
        } else {
            FrameLayout defLive = new FrameLayout(this);
            defLive.setBackground(dockGround(0x1DFFFFFF));
            Icon set = new Icon(this, Icon.LIVE_SET);
            set.setColor(V.TEXT);
            set.setAccentColor(liveSetColour());
            defLive.addView(set, U.flp(dockSign(), dockSign(), Gravity.CENTER));
            liveSet = set;
            liveInner = defLive;
        }
        final FrameLayout[] liveRef = new FrameLayout[1];
        final FrameLayout liveItem = dockIconWrap(liveInner, Tr.s(R.string.hm_live_guide), () -> {
            liveFocusView = liveRef[0];
            showLiveHero();
            showLiveBackdrop();
            queueLivePreview();
            liveLit(true);
        }, () -> {
            stopLivePreview();
            liveLit(false);
        });
        liveRef[0] = liveItem;
        liveFocusView = liveItem;
        liveItem.setOnClickListener(v -> openLiveGuide());
        liveItem.setOnLongClickListener(v -> { liveTileMenu(); return true; });
        liveItem.setTag(DOCK_TAG + "live");
        dockRow.addView(liveItem, lp(liveItem.getLayoutParams().width, liveItem.getLayoutParams().height, 0, 0, Dock.GAP, 0));
    }

    /** Whether Live TV has a tile on Home (Settings › Live TV, or long-press Live TV › Hide from Home). */
    private boolean liveOnHome() {
        return prefs == null || prefs.getBoolean(U.P_LIVE_HOME, true);
    }

    /** Long-press on Live TV: hide it from Home, or reset its custom icon. */
    private void liveTileMenu() {
        final boolean custom = Apps.hasCustomIcon(this, Apps.ICON_LIVETV);
        final String[] items = custom ? new String[] {Tr.s(R.string.hide_from_home), Tr.s(R.string.reset_icon)} : new String[] {Tr.s(R.string.hide_from_home)};
        glassMenu.show(Tr.s(R.string.hm_live_tv), items, which -> {
            if (which == 0) {
                stopLivePreview();
                prefs.edit().putBoolean(U.P_LIVE_HOME, false).apply(); // the change listener redraws the dock or row
                Say.show(this, Tr.s(R.string.hm_live_hidden), Toast.LENGTH_LONG);
            } else {
                Apps.clearCustomIcon(this, Apps.ICON_LIVETV);
                Say.show(this, Tr.s(R.string.icon_restored, Tr.s(R.string.hm_live_tv)), Toast.LENGTH_SHORT);
            }
        });
    }

    /**
     * Live TV now opens another app, or Vesper's guide again (1.7.0): the preview and "on now" of Vesper's channels
     * go (or come back when the tile next has focus), and the spotlight text follows at once if it's on Live TV.
     */
    private void liveOpensChanged() {
        stopLivePreview();
        liveNow = null;
        liveNowAt = 0;
        liveChips = null;
        if ("svc:live".equals(heroKey)) {
            heroKey = null;
            showLiveHero(); // also reads what's on now again when it's the guide
        }
    }

    /** Live TV was hidden or shown again: redraw where its tile lives, keeping focus in that row. */
    private void liveHomeChanged() {
        if (!liveOnHome()) {
            stopLivePreview();
            liveFocusView = null;
        }
        if (cinemaDock) {
            fillDock(); // keeps focus in the dock: a hidden Live TV hands it to the tile that takes its place
            return;
        }
        if (svcRow == null) return;
        refillKeepingFocus(svcRow, () -> {
            fillServices();
            V.unclip(svcRow);
        });
    }

    /** Where focus was on a shelf about to be refilled: the row, the card's tag and place, and the row's scroll. */
    private static final class HeldFocus {
        final LinearLayout row;
        final String tag;
        final int at, scrollX;

        HeldFocus(LinearLayout row, String tag, int at, int scrollX) {
            this.row = row;
            this.tag = tag;
            this.at = at;
            this.scrollX = scrollX;
        }
    }

    /**
     * Call right before refilling any of {@code rows}. If the focused card is in one of them, focus moves to
     * {@link #focusPark} until {@link #releaseFocus} gives it back; null when focus is elsewhere or can't be held
     * (the refill then goes on as before 1.6.1). Every hold must be released, in a finally.
     */
    private HeldFocus holdFocus(LinearLayout... rows) {
        View f = getCurrentFocus();
        if (f == null || focusPark == null || !focusPark.isAttachedToWindow()) return null;
        for (LinearLayout row : rows) {
            if (row == null || f.getParent() != row) continue;
            String tag = f.getTag() instanceof String ? (String) f.getTag() : null;
            int at = focusableCards(row, null).indexOf(f);
            int scrollX = row.getParent() instanceof View ? ((View) row.getParent()).getScrollX() : 0;
            focusPark.setFocusable(true);
            if (focusPark.requestFocus()) return new HeldFocus(row, tag, at, scrollX);
            focusPark.setFocusable(false);
            return null;
        }
        return null;
    }

    /**
     * After the refill, in the same frame: the same card takes focus back (by its tag) wherever it is now, or the
     * card that took its place; a row that is now empty or hidden hands it to the top shelf, then to Home's
     * starting point. Search never gets it, and the ring (which waits {@link FocusRing#LOSE_MS} for the next card)
     * stays put. A fill that already put focus somewhere itself is left alone.
     */
    private void releaseFocus(HeldFocus h) {
        if (h == null || focusPark == null || !focusPark.isFocused()) return;
        if (allShelves && shelvesOpen) placeStack(h.row); // empty for a moment, it may have lost its place on screen (1.9.2)
        List<View> tries = new ArrayList<>();
        if (h.row.isShown()) {
            List<String> keys = new ArrayList<>();
            List<View> cards = focusableCards(h.row, keys);
            int i = preservedIndex(keys, h.tag, h.at);
            if (i >= 0) tries.add(cards.get(i));
        }
        View top = firstShelfItem();
        if (top != null) tries.add(top);
        View start = startingPoint();
        if (start != null) tries.add(start);
        for (View t : tries) {
            if (!takeFocus(t)) continue;
            if (t.getParent() == h.row && h.row.getParent() instanceof AnchoredRow) {
                // the row's scroll as it was, once the new cards are laid out (as Continue watching did already)
                ((AnchoredRow) h.row.getParent()).restoreFocusAfterRefresh(t, h.scrollX, t::isFocused);
            }
            return; // the park lost focus, and with it its focusability (its listener)
        }
        focusPark.setFocusable(false); // nothing could take it: Android picks, as before 1.6.1
    }

    /**
     * Focus to {@code t}. More info (with its dots) is shown only when it's the one that takes focus: shown while
     * just looking for a fallback, it stayed up over a service that kept focus (Codex's beta.3 review).
     */
    private boolean takeFocus(View t) {
        int was = spotRow != null ? spotRow.getVisibility() : View.VISIBLE;
        boolean reveal = t == spotBtn && spotReady() && was != View.VISIBLE;
        if (reveal) spotRow.setVisibility(View.VISIBLE);
        if (t.requestFocus()) return true;
        if (reveal) spotRow.setVisibility(was);
        return false;
    }

    /**
     * Refills {@code row}; if a card in it had focus, focus stays with the same one (by its tag) wherever it
     * is now, or goes to the card that took its place.
     */
    private void refillKeepingFocus(LinearLayout row, Runnable fill) {
        View f = getCurrentFocus();
        boolean had = row != null && f != null && f.getParent() == row;
        String tag = had && f.getTag() instanceof String ? (String) f.getTag() : null;
        int at = had ? focusableCards(row, null).indexOf(f) : -1;
        fill.run();
        if (!had) return;
        List<String> keys = new ArrayList<>();
        List<View> cards = focusableCards(row, keys);
        int i = preservedIndex(keys, tag, at);
        View t = i >= 0 ? cards.get(i) : cinemaDock ? firstShelfItem() : null; // none left: the shelf that took its place
        if (t != null) focusSoon(t);
    }

    /** A row's focusable cards in order, and their tags ("" for none) into {@code tags} when given. */
    private static List<View> focusableCards(LinearLayout row, List<String> tags) {
        List<View> out = new ArrayList<>();
        for (int i = 0; i < row.getChildCount(); i++) {
            View c = row.getChildAt(i);
            if (!c.isFocusable() || c.getVisibility() != View.VISIBLE) continue;
            out.add(c);
            if (tags != null) tags.add(c.getTag() instanceof String ? (String) c.getTag() : "");
        }
        return out;
    }

    /**
     * After an app leaves the dock, focus whatever now fills its place (the next app, or Live TV after the
     * last one). The menu that removed it has already closed, and Android would otherwise hand focus to the
     * first button on screen, up in the top bar.
     */
    private void focusDockSlot(final int slot) {
        if (!cinemaDock || dockRow == null || slot < 0) return;
        dockRow.post(() -> {
            View t = dockTileAt(slot);
            if (t == null) return;
            t.requestFocus();
            refreshDockCaption();
        });
    }

    /** The All apps tile's star (dock, Classic), null with an uploaded icon; its movement when the highlight comes. */
    private Icon allStar, classicStar;
    /** Classic's All apps pill, which {@link #classicStar} is in. */
    private View classicAll;

    /** Classic's star: the artwork's colour; dark like the dots while its pill is selected, which makes the pill white. */
    private int classicStarColour(boolean selected) {
        return selected ? V.INK : liveSetColour();
    }

    /** The dock's Live TV tile, the little TV; null with an uploaded icon or without the tile. */
    private Icon liveSet;
    private android.animation.ValueAnimator starAnim, liveAnim;

    /**
     * The highlight came to the All apps tile (or left it): the eight dots move out and the star makes half a turn
     * while it grows, and stays so; back when the highlight leaves (1.9.1). Reduced motion: no movement, the end at once.
     */
    private void starLit(boolean on) { starAnim = tileLit(allStar, starAnim, on); }

    /** The same for Live TV: the little TV switches on (its screen opens in the artwork's colour), and off again. */
    private void liveLit(boolean on) { liveAnim = tileLit(liveSet, liveAnim, on); }

    /** {@code was}: this tile's movement still going on, if any. The new one, or null when there's none. */
    private android.animation.ValueAnimator tileLit(final Icon tile, android.animation.ValueAnimator was, boolean on) {
        if (was != null) was.cancel();
        if (tile == null) return null;
        if (on) tile.rise(); else tile.fall();
        if (reducedMotion) { tile.setLit(on ? 1f : 0f); return null; }
        android.animation.ValueAnimator move = android.animation.ValueAnimator.ofFloat(tile.lit(), on ? 1f : 0f);
        move.setDuration(on ? Light.STAR_MS : V.FOCUS_MS);
        move.setInterpolator(on ? new android.view.animation.LinearInterpolator() : new DecelerateInterpolator());
        move.addUpdateListener(a -> tile.setLit((Float) a.getAnimatedValue()));
        move.start();
        return move;
    }

    /** Opens one of Vesper's own screens out of the tile that was pressed (1.9.1), or plainly. */
    private void startFrom(View tile, Intent i) {
        android.os.Bundle grow = Apps.grow(tile, reducedMotion);
        if (grow != null) {
            try {
                startActivity(i, grow);
                return;
            } catch (Throwable t) {
                // the growing, not the screen: plainly below
            }
        }
        startActivity(i);
    }

    /** The app being moved: an accent ring, lifted, so it reads as "picked up". */
    private void markMoving(FrameLayout item) {
        View ring = item.findViewWithTag(RING_TAG);
        if (ring == null) return;
        GradientDrawable rg = V.shape(0, Dock.corner(dockShape, dockTall) + Dock.RING, 0);
        rg.setStroke(V.dp(2), V.accent());
        ring.setBackground(rg);
        ring.setAlpha(1f);
    }

    /** What's under a tile's picture or drawing, with the tile's own corners. */
    private GradientDrawable dockGround(int fill) { return V.shape(fill, Dock.corner(dockShape, dockTall), 0); }

    /** The drawing on Live TV's and All apps' own tiles, in px: 30 dp in a tile of 38. */
    private int dockSign() { return dockTall * 30 / Dock.TALL; }

    /** Live TV and All apps: as wide as they are high, in every shape. */
    private FrameLayout dockIconWrap(final View inner, final String label, final Runnable extraOnFocus, final Runnable onBlur) {
        return dockIconWrap(inner, dockTall, label, extraOnFocus, onBlur);
    }

    /** Concentric outer-ring translucent Liquid Glass icon for the Cinema Dock (38 dp art inside a 3 dp focus frame; its shape since 1.9.2). */
    private FrameLayout dockIconWrap(final View inner, final int broad, final String label, final Runnable extraOnFocus, final Runnable onBlur) {
        final int sz = dockTall, pad = V.dp(Dock.RING);
        final float corner = Dock.corner(dockShape, dockTall);
        final FrameLayout wrap = new FrameLayout(this);
        wrap.setId(View.generateViewId());
        wrap.setFocusable(true);
        wrap.setFocusableInTouchMode(true);
        wrap.setClipChildren(false);
        wrap.setClipToPadding(false);
        wrap.setContentDescription(label);
        wrap.setLayoutParams(new LinearLayout.LayoutParams(broad + pad * 2, sz + pad * 2));

        V.round(inner, corner);
        inner.setAlpha(0.82f);
        wrap.addView(inner, new FrameLayout.LayoutParams(broad, sz, Gravity.CENTER));

        // A thin light edge on each tile, no shine over the picture (1.9.2)
        final View glassCap = new View(this);
        glassCap.setBackground(Finish.tile(glassCap, corner, 0.75f, V.EDGE_LIGHT));
        glassCap.setTag(CAP_TAG);
        wrap.addView(glassCap, new FrameLayout.LayoutParams(broad, sz, Gravity.CENTER));

        final View ring = new View(this);
        ring.setTag(RING_TAG);
        ring.setBackground(new EdgeRing(V.dpf(corner + Dock.RING), pad));
        ring.setAlpha(0f);
        wrap.addView(ring, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));

        wrap.setOnFocusChangeListener((v, has) -> {
            wrap.animate().scaleX(cardZoom(wrap, has)).scaleY(cardZoom(wrap, has))
                    .translationY(has ? -V.dpf(2) : 0f)
                    .setDuration(focusMs()).setInterpolator(new DecelerateInterpolator()).start();
            inner.animate().alpha(has ? 1f : 0.82f).setDuration(focusMs()).start();
            glassCap.animate().alpha(has ? 0.40f : 1f).setDuration(focusMs()).start();
            if (!glideFocus(wrap, has)) ring.animate().alpha(has ? 1f : 0f).setDuration(focusMs()).start();
            lightFocus(wrap, has, V.dpf(corner + Dock.RING));
            if (has) {
                updateDockCaption(label);
                if (extraOnFocus != null) extraOnFocus.run();
            } else {
                if (onBlur != null) onBlur.run();
                // Focus left this tile: if it went somewhere other than the dock, drop the app name from the caption.
                wrap.post(this::refreshDockCaption);
            }
        });
        return wrap;
    }

    /** A card in one of the shelf rows (Continue watching, Watchlist / For you, services, apps). */
    private boolean isShelfCard(View f) {
        if (f == null) return false;
        Object p = f.getParent();
        return p != null && (p == cwRow || p == wlRow || p == svcRow || p == appsRow || coRows.contains(p));
    }

    /** The first (start=true) or last focusable card of a row. */
    private static View rowEnd(ViewGroup row, boolean start) {
        int n = row.getChildCount();
        for (int k = 0; k < n; k++) {
            View c = row.getChildAt(start ? k : n - 1 - k);
            if (c.isFocusable() && c.getVisibility() == View.VISIBLE) return c;
        }
        return null;
    }

    /** A short sideways bump on the focused card when its row has nothing further that way. */
    private void nudge(final View v, boolean right) {
        if (reducedMotion) return;
        v.animate().translationX(V.dpf(right ? 3 : -3)).setDuration(70).setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> v.animate().translationX(0f).setDuration(140)
                        .setInterpolator(new DecelerateInterpolator()).start())
                .start();
    }

    /** The dock tile at {@code index}, or the next one after it (the divider before Live TV is not a tile). */
    private View dockTileAt(int index) {
        if (dockRow == null || dockRow.getChildCount() == 0) return null;
        int n = dockRow.getChildCount();
        for (int k = Math.max(0, Math.min(index, n - 1)); k < n; k++) {
            if (dockRow.getChildAt(k).isFocusable()) return dockRow.getChildAt(k);
        }
        return dockEnd(false);
    }

    /** The first (start=true) or last focusable tile in the Cinema dock. */
    private View dockEnd(boolean start) {
        return dockRow == null ? null : rowEnd(dockRow, start);
    }

    /** Pinned apps: your custom Cinema Dock order first, then other pins, then most-used apps. */
    private List<Apps.App> pinned() {
        return Apps.dock(this, apps);
    }

    /**
     * A held OK on All apps (1.9.1): "Last opened" and the app's name first, then Reset icon where an icon was
     * uploaded ({@code icon}: the dock's tile, which shows it). With neither, no menu, as before.
     */
    private boolean allAppsHeld(final View tile, boolean icon) {
        final Apps.App last = lastOpenedApp();
        if (last == null) return icon && tileIconMenu(Apps.ICON_ALLAPPS, Tr.s(R.string.hm_all_apps));
        final boolean reset = icon && Apps.hasCustomIcon(this, Apps.ICON_ALLAPPS);
        String[] rows = reset ? new String[] {SettingsActivity.dot(Tr.s(R.string.hm_last_opened), last.label), Tr.s(R.string.reset_icon)}
                : new String[] {SettingsActivity.dot(Tr.s(R.string.hm_last_opened), last.label)};
        glassMenu.show(Tr.s(R.string.hm_all_apps), rows, which -> {
            if (which == 0) {
                Apps.launch(this, last, tile, reducedMotion);
            } else {
                Apps.clearCustomIcon(this, Apps.ICON_ALLAPPS);
                Say.show(this, Tr.s(R.string.icon_restored, Tr.s(R.string.hm_all_apps)), Toast.LENGTH_SHORT);
            }
        });
        return true;
    }

    /** The app opened last through Vesper that isn't on the dock, is installed and isn't hidden; null for none. */
    private Apps.App lastOpenedApp() {
        List<String> pkgs = new ArrayList<>();
        Map<String, Long> last = new HashMap<>();
        Set<String> hidden = new HashSet<>();
        for (Apps.App a : apps) {
            pkgs.add(a.pkg);
            long at = prefs.getLong("last_" + a.pkg, 0);
            if (at > 0) last.put(a.pkg, at);
            if (prefs.getBoolean("hide_" + a.pkg, false)) hidden.add(a.pkg);
        }
        String pkg = Holds.lastOpened(pkgs, last, new HashSet<>(Apps.dockPkgs(this, apps)), hidden);
        if (pkg != null) for (Apps.App a : apps) if (a.pkg.equals(pkg)) return a;
        return null;
    }

    private boolean tileIconMenu(final String tileId, final String label) {
        if (!Apps.hasCustomIcon(this, tileId)) return false;
        glassMenu.show(label, new String[] {Tr.s(R.string.reset_icon)}, which -> {
            Apps.clearCustomIcon(this, tileId);
            Say.show(this, Tr.s(R.string.icon_restored, label), Toast.LENGTH_SHORT);
        });
        return true;
    }

    /** Long-press menu of an app on Home. In the Cinema Dock it also offers to move the app left or right. */
    private void appMenu(final Apps.App a) {
        final List<String> dock = Apps.dockPkgs(this, apps);
        final boolean inDock = dock.contains(a.pkg);
        final boolean canMove = cinemaDock && inDock && dock.size() > 1;
        final List<String> items = new ArrayList<>();
        final List<Integer> ids = new ArrayList<>(); // what each item does, by its text: the label is in the TV's language
        if (canMove) ids.add(R.string.hm_app_move);
        ids.add(inDock ? (cinemaDock ? R.string.hm_app_dock_remove : R.string.hm_app_unpin)
                : (cinemaDock ? R.string.hm_app_dock_add : R.string.hm_app_pin));
        if (Apps.hasCustomIcon(this, a.pkg)) ids.add(R.string.reset_icon);
        ids.add(R.string.hm_app_hide);
        ids.add(R.string.hm_app_info);
        for (int id : ids) items.add(Tr.t(id));
        glassMenu.show(a.label, items.toArray(new String[0]), which -> {
            final int pick = ids.get(which);
            if (pick == R.string.hm_app_move) {
                startDockMove(a.pkg);
            } else if (pick == R.string.hm_app_dock_remove || pick == R.string.hm_app_unpin) {
                int at = dock.indexOf(a.pkg);
                dock.remove(a.pkg);
                Apps.saveDock(this, dock);
                focusDockSlot(at);
            } else if (pick == R.string.hm_app_dock_add || pick == R.string.hm_app_pin) {
                if (dock.size() >= Apps.DOCK_MAX) {
                    Say.show(this, Tr.s(R.string.hm_dock_full), Toast.LENGTH_SHORT);
                    return;
                }
                dock.add(a.pkg);
                Apps.saveDock(this, dock);
            } else if (pick == R.string.reset_icon) {
                Apps.clearCustomIcon(this, a.pkg);
                Say.show(this, Tr.s(R.string.icon_restored, a.label), Toast.LENGTH_SHORT);
            } else if (pick == R.string.hm_app_hide) {
                // Hidden apps leave the dock too, and nothing takes their place.
                int at = dock.indexOf(a.pkg);
                if (dock.remove(a.pkg)) Apps.saveDock(this, dock);
                prefs.edit().putBoolean("hide_" + a.pkg, true).apply();
                if (at >= 0) focusDockSlot(at);
            } else {
                Apps.start(this, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.pkg)));
            }
        });
    }

    // --- moving a dock app with Left/Right (long-press an app → "Move left or right")

    /** Package of the dock app being moved, or null. */
    private String movingPkg;

    private void startDockMove(String pkg) {
        movingPkg = pkg;
        fillDock();
        View t = dockRow == null ? null : dockRow.findViewWithTag(DOCK_TAG + pkg);
        if (t != null) t.post(t::requestFocus);
        refreshDockCaption();
    }

    private void stopDockMove() {
        if (movingPkg == null) return;
        movingPkg = null;
        fillDock();
        refreshDockCaption();
    }

    /** Handles a key while an app is being moved. Returns true when the key was used. */
    private boolean dockMoveKey(int code, View f) {
        if (movingPkg == null) return false;
        if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN
                || code == KeyEvent.KEYCODE_VOLUME_MUTE) return false;
        if (f == null || f.getParent() != dockRow || !(DOCK_TAG + movingPkg).equals(f.getTag())) {
            movingPkg = null; // focus went elsewhere (a menu, an app): moving ends
            return false;
        }
        if (code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) {
            List<String> dock = Apps.dockPkgs(this, apps);
            int i = dock.indexOf(movingPkg), j = code == KeyEvent.KEYCODE_DPAD_LEFT ? i - 1 : i + 1;
            if (i >= 0 && j >= 0 && j < dock.size()) {
                dock.set(i, dock.get(j));
                dock.set(j, movingPkg);
                Apps.saveDock(this, dock); // the change listener redraws the dock; fillDock keeps focus on this app
            }
            return true;
        }
        if (code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN) return true;
        if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER
                || code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE) {
            stopDockMove();
            swallowUp = true; // the key's release must not also open the app or leave Home
            return true;
        }
        return true;
    }

    // ================================================================== data

    private void loadApps() { loadApps(false); }

    /**
     * {@code onlyIfChanged}: from Android's app changes. Home is redrawn only when something it shows changed (an
     * app added, removed, updated, renamed or hidden); a redraw a forced load still owes is never skipped.
     */
    private void loadApps(boolean onlyIfChanged) {
        // Loads can overlap (an icon pack picked, then None): only the newest one's apps go on screen, so a slower
        // older load can't bring back icons that were just switched off.
        final int gen = ++appsGen;
        if (!onlyIfChanged) appsForce = true; // a newer quiet load replaces this one: it must still redraw
        appsSeen = Apps.changeCount(this); // before reading: a change while it reads is seen again
        U.IO.execute(() -> {
            final List<Apps.App> list = Apps.load(getApplicationContext());
            final String sig = Apps.signature(list);
            U.MAIN.post(() -> {
                if (gen != appsGen) return;
                followPlayer(); // before the check below: a Nuvio app you've hidden changes the pick, not what Home shows
                if (!appsRedraw(appsForce, sig, appsSig)) return;
                appsForce = false;
                appsSig = sig;
                apps = list;
                fillRows();
                if (searchSheet != null) searchSheet.appsChanged(); // a search on screen follows the new list (F3)
            });
        });
    }

    private java.util.Set<String> appPkgs() {
        java.util.Set<String> out = new java.util.HashSet<>();
        for (Apps.App a : apps) out.add(a.pkg);
        return out;
    }

    /** An app Home's list would have: installed, and hidden neither by you nor by Vesper. */
    private boolean installed(String pkg) {
        return !Apps.HIDDEN.contains(pkg) && !prefs.getBoolean("hide_" + pkg, false) && U.isInstalled(getPackageManager(), pkg);
    }

    /**
     * After an app change: the services heading names Auto's pick as it is now, and Continue watching is read again
     * when it was read from another Nuvio app (Codex's beta.6 review, F1). Also when Home's list stays the same: a
     * Nuvio app you've hidden from Home, installed or removed, still changes the pick (Codex's final review).
     */
    private void followPlayer() {
        showPlayerName();
        if (started && cwFrom != null && !cwFrom.equals(U.nuvioPkg(this))) {
            nuvioSig = null;
            loadNuvio();
        }
    }

    /** A finished Continue watching read: shown, dropped, or read again from the Nuvio app Auto picks now. */
    static final int CW_SHOW = 0, CW_DROP = 1, CW_READ_AGAIN = 2;

    /**
     * What a finished Continue watching read does. Reads can finish out of order, so a slow read from an app that
     * was just removed could land after the new app's and put its row back (Codex's final review, F1). A read is
     * shown only when it's from the app the newest read is from, and Auto still picks that app; when Auto picks
     * another one since, and no newer read is on its way, it's read again from that one.
     */
    static int cwResult(String readFrom, String newestFrom, String pickedNow) {
        if (!java.util.Objects.equals(readFrom, newestFrom)) return CW_DROP; // a newer read, from another app, is on its way
        return java.util.Objects.equals(readFrom, pickedNow) ? CW_SHOW : CW_READ_AGAIN;
    }

    /** Whether a load of the apps redraws Home: when forced, the first time, or when what it shows changed. */
    static boolean appsRedraw(boolean force, String sig, String shownSig) {
        return force || shownSig == null || !shownSig.equals(sig);
    }

    /** Continue watching as Home shows it, for the active profile: read, looked up, tidied, and without hidden titles. */
    static Nuvio.Result readContinue(Context app, String from, boolean fill) {
        Nuvio.Result r = Nuvio.load(app, from, fill);
        Streaming.classify(app, r.continueWatching);
        tidyContinue(r.continueWatching);
        filterHiddenCw(r.continueWatching, parseHiddenCw(U.prefs(app).getString(U.P_CW_HIDDEN, "")));
        Profiles.filterCwForActive(app, r.continueWatching);
        return r;
    }

    private void loadNuvio() {
        nuvioAt = System.currentTimeMillis();
        // The Nuvio app this read is from, noted once: the read below uses the same one (Codex's final review)
        final String from = U.nuvioPkg(this);
        cwFrom = from;
        // Continue watching is filtered for the profile on screen now; a switch or restore before this comes back
        // starts its own load (handleProfileChange), so this one's result is then dropped.
        final String forProfile = shownProfileId;
        final int forRestore = shownRestoreGen;
        final boolean quiet = nuvioQuiet;
        nuvioQuiet = false;
        final boolean fill = prefs.getBoolean(U.P_HERO_FILL, true);
        U.IO.execute(() -> {
            final Nuvio.Result r = readContinue(getApplicationContext(), from, fill);
            final StringBuilder sb = new StringBuilder();
            for (Nuvio.Item it : r.continueWatching) sb.append(it.key()).append('@').append(it.positionMs).append(';');
            final String sig = sb.append(r.picks.size()).append(r.looked).toString(); // access given: Recently opened may come
            // Apps rewrite their rows on a timer even when nothing changed; don't rebuild (and move focus) for that.
            final boolean same = sig.equals(nuvioSig);
            if (quiet && same) return;
            final Nuvio.Item pick = Streaming.becauseYouWatched(getApplicationContext(), r.continueWatching);
            U.MAIN.post(() -> {
                if (isDestroyed() || !TextUtils.equals(forProfile, shownProfileId) || forRestore != shownRestoreGen) return;
                int next = cwResult(from, cwFrom, U.nuvioPkg(this));
                if (next == CW_SHOW) applyNuvioResult(r, pick, sig);
                else if (next == CW_READ_AGAIN) followPlayer(); // Auto picks another app now: read from that one
            });
        });
    }

    private void applyNuvioResult(Nuvio.Result r, Nuvio.Item pick, String sig) {
        nuvioSig = sig;
        nuvio = r;
        cwRead = true;
        becausePick = pick;
        mergePick();
        View f = getCurrentFocus();
        boolean onCw = f != null && f.getParent() == cwRow;
        String focusedKey = onCw && f.getTag() instanceof String ? (String) f.getTag() : null;
        int focusedIndex = 0;
        final List<Nuvio.Item> cards = openedItems.isEmpty() ? cwItems : openedItems;
        for (int i = 0; i < cards.size(); i++) {
            if (cards.get(i).key().equals(focusedKey)) { focusedIndex = i; break; }
        }
        AnchoredRow cwScroll = (AnchoredRow) cwRow.getParent();
        int scrollX = cwScroll.getScrollX();
        int restoreInput = inputVersion;
        // Held from here: until 1.6.1 focus sat on Search from the refill until the next layout, and stayed there
        // when a key came in between (or Home wasn't started)
        HeldFocus held = onCw ? holdFocus(cwRow) : null;
        try {
            fillContinue();
            ownListChanged();
            if (wlHas && (f == null || f.getParent() != wlRow)) {
                fillWatchlist();
                if (wlRow != null) V.unclip(wlRow);
            }
            loadForYou();
            if (cinemaDock) {
                defaultFocusId = spotReady() ? spotBtn.getId()
                        : (dockRow != null && dockRow.getChildCount() > 0 ? dockRow.getChildAt(0).getId() : defaultFocusId);
            } else {
                defaultFocusId = spotReady() ? spotBtn.getId() : cwRow.getChildCount() > 0 ? cwRow.getChildAt(0).getId()
                        : svcRow.getChildCount() > 0 ? svcRow.getChildAt(0).getId() : defaultFocusId;
            }
            if (onCw && (!cinemaDock || shelvesOpen)) {
                View target = continueFocusTarget(focusedKey, focusedIndex);
                if (target != null) {
                    if (held != null) target.requestFocus(); // at once; the layout pass below only puts the scroll back
                    cwScroll.restoreFocusAfterRefresh(target, scrollX,
                            () -> inputVersion == restoreInput && started && (!cinemaDock || shelvesOpen));
                } else {
                    View nextShelf = firstShelfItem();
                    if (nextShelf != null && held != null) nextShelf.requestFocus();
                    else if (nextShelf != null) nextShelf.post(() -> {
                        if (inputVersion == restoreInput && started) nextShelf.requestFocus();
                    });
                    else if (!cinemaDock) focusDefault(); // no shelf left at all: the dock has it already
                }
            } else if (getCurrentFocus() == null || !firstKeyDone) focusDefault();
        } finally {
            releaseFocus(held); // only acts if nothing above took focus
        }
        syncTrendHero();
        if (!firstKeyDone && !trendOwn && becausePick != null && spotBtn != null && spotBtn.hasFocus()) showTrend(0, trendIdx != 0);
    }

    /** Restore by program, with the nearest remaining card when that program disappeared. */
    private View continueFocusTarget(String key, int previousIndex) {
        List<View> cards = new ArrayList<>();
        List<String> keys = new ArrayList<>();
        for (int i = 0; i < cwRow.getChildCount(); i++) {
            View card = cwRow.getChildAt(i);
            if (card.isFocusable() && card.getTag() instanceof String) {
                cards.add(card);
                keys.add((String) card.getTag());
            }
        }
        int index = preservedIndex(keys, key, previousIndex);
        return index < 0 ? null : cards.get(index);
    }

    static int preservedIndex(List<String> keys, String selectedKey, int previousIndex) {
        if (keys.isEmpty()) return -1;
        if (selectedKey != null && previousIndex >= 0 && previousIndex < keys.size() && selectedKey.equals(keys.get(previousIndex))) return previousIndex; // two with one name
        int match = selectedKey == null ? -1 : keys.indexOf(selectedKey);
        return match >= 0 ? match : Math.max(0, Math.min(keys.size() - 1, previousIndex));
    }

    private void loadWeather() {
        if (!prefs.getBoolean("weather", true)) {
            weatherAt = 0;
            weatherOkAt = 0;
            weatherFails = 0;
            weatherIcon.setVisibility(View.GONE); weatherDivider.setVisibility(View.GONE); weatherText.setText("");
            if (ambientWeatherIcon != null) { ambientWeatherIcon.setVisibility(View.GONE); ambientWeatherText.setText(""); }
            return;
        }
        // A redraw of the top bar (theme, layout or other look settings) creates an empty weather capsule: show the
        // last known weather at once, so the icon never goes missing while the next fetch is not due yet.
        if (prefs.contains("wx_temp")) showWeather(prefs.getInt("wx_code", 0), prefs.getBoolean("wx_day", true), prefs.getInt("wx_temp", 0));
        if (!weatherDue()) return;
        weatherInFlight = true;
        weatherReloadQueued = false;
        weatherAt = System.currentTimeMillis();
        final int startRev = prefs.getInt(U.P_WX_REV, 0);
        U.IO.execute(() -> {
            Weather.Location loc = Weather.resolveLocation(prefs);
            if (loc == null) {
                if (prefs.getInt(U.P_WX_REV, 0) == startRev) {
                    prefs.edit().putString("wx_fail", "location").apply();
                }
                U.MAIN.post(() -> {
                    weatherInFlight = false;
                    if (weatherReloadQueued || prefs.getInt(U.P_WX_REV, 0) != startRev) {
                        weatherReloadQueued = false;
                        if (!isDestroyed()) loadWeather();
                        return;
                    }
                    weatherFails++;
                });
                return;
            }
            try {
                JSONObject all = new JSONObject(Http.get("https://api.open-meteo.com/v1/forecast?latitude=" + loc.lat + "&longitude=" + loc.lon
                        + "&current=temperature_2m,weather_code,is_day&daily=temperature_2m_max,temperature_2m_min,sunrise,sunset&timezone=auto&forecast_days=1",
                        5000, 5000));
                JSONObject w = all.getJSONObject("current");
                final int temp = (int) Math.round(w.getDouble("temperature_2m"));
                final int code = w.optInt("weather_code");
                final boolean day = w.optInt("is_day", 1) == 1;
                JSONObject dl = all.optJSONObject("daily");
                if (prefs.getInt(U.P_WX_REV, 0) == startRev) {
                    SharedPreferences.Editor wx = prefs.edit()
                            .putInt("wx_code", code).putBoolean("wx_day", day).putInt("wx_temp", temp)
                            .remove("wx_fail").remove("wx_fail_at");
                    int rise = dl == null ? -1 : minuteOfDay(dl.optJSONArray("sunrise")), set = dl == null ? -1 : minuteOfDay(dl.optJSONArray("sunset"));
                    if (rise >= 0 && set > rise) wx.putInt("sun_rise_min", rise).putInt("sun_set_min", set);
                    wx.apply();
                }
                U.MAIN.post(() -> {
                    weatherInFlight = false;
                    if (weatherReloadQueued || prefs.getInt(U.P_WX_REV, 0) != startRev) {
                        weatherReloadQueued = false;
                        if (!isDestroyed()) loadWeather();
                        return;
                    }
                    weatherOkAt = System.currentTimeMillis();
                    weatherFails = 0;
                    if (isDestroyed() || !prefs.getBoolean("weather", true)) return;
                    showWeather(code, day, temp);
                    updateAtmosphere();
                });
            } catch (Throwable ignored) {
                if (prefs.getInt(U.P_WX_REV, 0) == startRev) {
                    prefs.edit().putString("wx_fail", "forecast").apply();
                }
                U.MAIN.post(() -> {
                    weatherInFlight = false;
                    if (weatherReloadQueued || prefs.getInt(U.P_WX_REV, 0) != startRev) {
                        weatherReloadQueued = false;
                        if (!isDestroyed()) loadWeather();
                        return;
                    }
                    weatherFails++;
                });
            }
        });
    }

    private void showWeather(int code, boolean day, int temp) {
        lastWeatherCode = code;
        lastWeatherDay = day;
        if (weatherIcon != null) {
            weatherIcon.set(code, day);
            weatherIcon.setVisibility(View.VISIBLE);
        }
        String tempStr = U.formatTemp(this, temp);
        if (weatherDivider != null) weatherDivider.setVisibility(View.VISIBLE);
        if (weatherText != null) weatherText.setText(tempStr);
        if (ambientWeatherIcon != null) {
            ambientWeatherIcon.set(code, day);
            ambientWeatherIcon.setVisibility(View.VISIBLE);
            ambientWeatherText.setText(tempStr + "  ·  " + WeatherGlyph.describe(code));
        }
    }

    // ================================================================== background

    private void startBackground() {
        if (wall != null && !introUp()) wall.resume(); // the welcome keeps it resting until it lifts
        loadNuvio();
    }

    // ================================================================== trending spotlight
    // The hero opens on TMDB's trending films and series this week, or on a list of your own (SpotSource):
    // a new title every few seconds (hero_secs) while More info, a dock app or the top bar has the highlight;
    // left/right to flip, OK opens it.

    private long trendMs() {
        return spotlightMs(prefs.contains(U.P_HERO_SECS), prefs.getInt(U.P_HERO_SECS, 12), evening);
    }

    /**
     * How long a spotlight title stays. Evening mode slows an untouched spotlight to 20 s after sunset; a speed
     * picked in Settings (Change title every) is kept as it is, 12 s included (1.6.1: 8 s and 12 s looked broken
     * at night). Whether it was picked is whether the profile has the key: profile swaps and backups keep a missing
     * key missing.
     */
    static long spotlightMs(boolean picked, int secs, boolean evening) {
        int s = Math.max(5, secs);
        return (evening && !picked ? Math.max(20, s) : s) * 1000L; // calmer after sunset, unless you chose
    }
    private List<Nuvio.Item> trend = new ArrayList<>();
    /** Title wordmarks by spotlight key, kept across list refreshes (a refresh brings new items without logos).
     *  A key present with a null value means a lookup is under way. */
    private final java.util.Map<String, String> trendLogos = new java.util.HashMap<>();
    private int trendIdx;
    private LinearLayout spotRow, spotDots;
    private View spotBtn;
    private TextView spotBtnLabel;

    private final Runnable trendTick = new Runnable() {
        @Override public void run() {
            trendClock.stop(); // this countdown is over; whatever comes next starts its own
            int turn = spotTurn(started, spotPlaceNow(), spotCovered(), trend.isEmpty(), okHeld);
            if (turn == TURN_STOP) return; // the highlight is where the films stay still: its next move starts one again
            if (turn == TURN_WAIT) { armTrend(trendMs()); return; } // something is over Home: no new picture behind it
            if (turn == TURN_HOLD) { armTrend(OK_HOLD_MS); return; } // OK is down: what it opens is what's on screen
            showTrend(trendIdx + 1);
        }
    };

    private boolean spotReady() { return spotBtn != null && !trend.isEmpty(); }

    private Nuvio.Item becausePick;

    private static boolean isPick(Nuvio.Item it) { return it.watchedPick; }

    /** TMDB film and series IDs occupy separate namespaces; row position is never an identity. */
    static String trendKey(Nuvio.Item it) {
        return "trend:" + mediaType(it) + ":" + (it.tmdbId > 0 ? Long.toString(it.tmdbId) : it.title + "|" + it.year);
    }

    static String mediaType(Nuvio.Item it) {
        String type = it.type != null ? it.type : it.matchType;
        if ("series".equals(type) || "tv".equals(type)) return "series";
        if ("movie".equals(type)) return "movie";
        return it.episode != null && !it.episode.isEmpty() ? "series" : "movie";
    }

    private static boolean isTrendKey(Object key) {
        return key instanceof String && ((String) key).startsWith("trend:");
    }

    private Nuvio.Item selectedTrendItem() {
        return trendIdx >= 0 && trendIdx < trend.size() ? trend.get(trendIdx) : null;
    }

    private Nuvio.Item findTrendItem(Object key) {
        if (!isTrendKey(key)) return null;
        for (Nuvio.Item item : trend) if (trendKey(item).equals(key)) return item;
        return displayedTrendItem != null && trendKey(displayedTrendItem).equals(key) ? displayedTrendItem : null;
    }

    static List<Nuvio.Item> mergedTrendItems(List<Nuvio.Item> source, Nuvio.Item pick) {
        List<Nuvio.Item> list = new ArrayList<>();
        if (pick != null) list.add(pick);
        for (Nuvio.Item item : source) {
            if (isPick(item) || (pick != null && trendKey(item).equals(trendKey(pick)))) continue;
            list.add(item);
        }
        return list;
    }

    /** Optionally weaves up to 5 personalized For you picks into the spotlight every 4th slot (no duplicates). */
    static List<Nuvio.Item> mixForYouIntoTrend(List<Nuvio.Item> base, List<Nuvio.Item> forYou) {
        if (base == null || base.isEmpty()) return base;
        // Picks woven in earlier come out first: the spotlight is re-woven whenever For you changes, and old
        // picks would otherwise pile up and push trending titles off the end.
        List<Nuvio.Item> clean = new ArrayList<>(base.size());
        for (Nuvio.Item it : base) if (it != null && !it.mixedIn) clean.add(it);
        base = clean;
        if (base.isEmpty() || forYou == null || forYou.isEmpty()) return base;
        List<Nuvio.Item> extras = new ArrayList<>();
        java.util.Set<String> existing = new java.util.HashSet<>();
        for (Nuvio.Item it : base) existing.add(trendKey(it));
        for (Nuvio.Item fy : forYou) {
            if (extras.size() >= 5) break;
            if (fy == null) continue;
            boolean hasArt = (fy.poster != null && !fy.poster.isEmpty()) || (fy.thumb != null && !fy.thumb.isEmpty());
            if (!hasArt) continue;
            String k = trendKey(fy);
            if (!existing.add(k)) continue;
            Nuvio.Item copy = new Nuvio.Item();
            copy.pkg = fy.pkg; copy.type = fy.type; copy.tmdbId = fy.tmdbId; copy.imdbId = fy.imdbId;
            copy.title = fy.title; copy.origTitle = fy.origTitle; copy.desc = fy.desc;
            copy.poster = fy.poster; copy.thumb = fy.thumb; copy.posterTall = fy.posterTall;
            copy.year = fy.year; copy.vote = fy.vote; copy.rating = fy.rating; copy.genre = fy.genre;
            copy.logo = fy.logo;
            copy.channel = fy.channel;
            copy.spot = fyLabel(fy.channel);
            copy.mixedIn = true;
            extras.add(copy);
        }
        if (extras.isEmpty()) return base;
        List<Nuvio.Item> out = new ArrayList<>(base.size() + extras.size());
        int fi = 0;
        for (int i = 0; i < base.size() && out.size() < 26; i++) {
            out.add(base.get(i));
            if (i >= 2 && (i + 1) % 4 == 0 && fi < extras.size() && out.size() < 26) {
                out.add(extras.get(fi++));
            }
        }
        return out;
    }

    /** Puts the "Because you watched" title in front of the trending ones (once), keeping the shown title in place. */
    private void mergePick() {
        mergePick(selectedTrendItem(), trendIdx);
    }

    private void mergePick(Nuvio.Item selected, int previousIndex) {
        if (trend.isEmpty()) return;
        if (trendOwn) { // your own list, as it is
            restoreTrendLogos();
            trendIdx = Math.max(0, keptIndex(selected, previousIndex));
            return;
        }
        boolean wasPick = isPick(trend.get(0));
        List<Nuvio.Item> merged = mergedTrendItems(trend, becausePick);
        // Always through the weave: with Mix off (or no For you picks) it takes earlier woven picks back out.
        boolean mix = prefs != null && prefs.getBoolean(U.P_SPOT_MIX_FY, true);
        merged = mixForYouIntoTrend(merged, mix ? fyItems : null);
        trend = merged;
        restoreTrendLogos();
        if (becausePick != null && !wasPick && !firstKeyDone) selected = becausePick;
        trendIdx = Math.max(0, keptIndex(selected, previousIndex));
    }

    /** Where {@code selected} is in the spotlight now, or what to show in its place. */
    private int keptIndex(Nuvio.Item selected, int previousIndex) {
        List<String> keys = new ArrayList<>();
        for (Nuvio.Item item : trend) keys.add(trendKey(item));
        return preservedIndex(keys, selected == null ? null : trendKey(selected), previousIndex);
    }

    /** Your own list for the spotlight, as Home has it now; null while it's still being read. */
    private List<Nuvio.Item> ownTitles(String src) {
        List<Nuvio.Item> from = SpotSource.CW.equals(src) ? (cwRead ? cwItems : null)
                : SpotSource.WL.equals(src) ? Watchlist.load(this) : spotList;
        return from == null ? null : SpotSource.titles(src, from);
    }

    /**
     * Puts the list picked under Titles from in the spotlight. True while the spotlight is that list's, also while
     * it's still being read; false leaves the spotlight to Vesper's picks: no list picked, or nothing in it.
     */
    private boolean ownSpotlight() {
        String src = SpotSource.of(prefs);
        List<Nuvio.Item> own = SpotSource.PICKS.equals(src) ? new ArrayList<>() : ownTitles(src);
        if (own == null) return true;
        if (own.isEmpty()) {
            spotOwn = false;
            return false;
        }
        String sig = SpotSource.sig(own);
        if (spotOwn && sig.equals(spotOwnSig)) return true;
        spotOwn = true;
        spotOwnSig = sig;
        trendBatch = -1; // Vesper's picks are loaded again when the list runs empty
        final Nuvio.Item before = displayedTrendItem;
        trendOwn = true;
        applyTrending(own);
        // The same title can be at another episode, or further on: its line and its bar follow
        Nuvio.Item now = selectedTrendItem();
        if (pendingHeroKey == null && before != null && now != null && trendKey(now).equals(heroKey) && trendKey(before).equals(heroKey)
                && !SpotSource.sig(java.util.Collections.singletonList(before)).equals(SpotSource.sig(java.util.Collections.singletonList(now)))) {
            heroKey = null;
            showTrendNow(trendIdx);
        }
        return true;
    }

    /** One of the lists the spotlight can show was read again or changed. */
    private void ownListChanged() {
        if (SpotSource.PICKS.equals(SpotSource.of(prefs))) return;
        if (!ownSpotlight() && (trendOwn || needsTrendBatch())) loadTrending(); // trendOwn: its last title is gone, don't leave it up
    }

    /** Gives refreshed spotlight items the wordmarks already found for them, and remembers new ones. */
    private void restoreTrendLogos() {
        for (Nuvio.Item item : trend) {
            String key = trendKey(item);
            if (item.logo != null) trendLogos.put(key, item.logo);
            else if (trendLogos.get(key) != null) item.logo = trendLogos.get(key);
        }
    }

    /** Stores a looked-up wordmark; a miss is forgotten so the title is tried again next time it shows. */
    private void storeTrendLogo(Nuvio.Item it, String key, String logo) {
        if (logo == null) { trendLogos.remove(key); return; }
        it.logo = logo;
        trendLogos.put(key, logo);
        rememberTrendLogo(key, logo);
    }

    /** A data refresh must not replace a pending service/shelf hero, or leave a stale spotlight. */
    private void syncTrendHero() {
        Object requested = pendingHeroKey != null ? pendingHeroKey : heroKey;
        if (trend.isEmpty() || !isTrendKey(requested)) return;
        int n = trend.size();
        String now = trendKey(trend.get(((trendIdx % n) + n) % n));
        showTrend(trendIdx, !now.equals(requested)); // the same title stays up: its countdown goes on
    }

    /** Continue watching without clutter: most recent first, each title once (both Nuvio apps report them), films just
     *  started (see {@link #barelyStarted}) and anything untouched for 90 days left out. The order is the order watched,
     *  Kids or not (GitHub #7: TMDB's genres mark much anime and animation as Kids, which sent the newest to the end). */
    static void tidyContinue(List<Nuvio.Item> list) {
        long now = System.currentTimeMillis();
        List<Nuvio.Item> sorted = new ArrayList<>(list);
        java.util.Collections.sort(sorted, (a, b) -> Long.compare(b.engaged, a.engaged));
        java.util.Set<String> seen = new java.util.HashSet<>();
        List<Nuvio.Item> kept = new ArrayList<>();
        for (Nuvio.Item it : sorted) {
            boolean film = it.episode == null || it.episode.isEmpty(); // not TextUtils: the host checks run this
            if (film && barelyStarted(it)) continue;
            if (it.engaged > 0 && now - it.engaged > 90L * 86400000L) continue;
            if (!seen.add(it.title.trim().toLowerCase(java.util.Locale.ROOT))) continue;
            kept.add(it);
        }
        list.clear();
        list.addAll(kept);
    }

    /**
     * Started for under 3 minutes (opened by mistake, say). When its length is known, also under a tenth of it: a
     * short video watched halfway isn't "barely started". Never when only the share watched is known: its position
     * is that share, not minutes (see Nuvio.Resume.shareOnly).
     */
    static boolean barelyStarted(Nuvio.Item it) {
        if (it.shareOnly || it.positionMs <= 0 || it.positionMs >= 180000) return false;
        return it.durationMs <= 0 || it.positionMs * 10 < it.durationMs;
    }

    private void buildSpotlight() {
        spotRow = U.row(this);
        spotRow.setGravity(Gravity.CENTER_VERTICAL);
        spotRow.setClipChildren(false);
        final LinearLayout btn = U.row(this);
        btn.setId(View.generateViewId());
        btn.setGravity(Gravity.CENTER_VERTICAL);
        btn.setPadding(V.dp(11), 0, V.dp(13), 0);
        btn.setFocusable(true);
        btn.setFocusableInTouchMode(true);
        btn.setElevation(0f);
        btn.addView(new Icon(this, Icon.INFO), new LinearLayout.LayoutParams(V.dp(11), V.dp(11)));
        TextView btnTxt = V.text(this, Tr.s(R.string.more_info), 10.5f, 600, V.TEXT);
        btnTxt.setShadowLayer(V.dpf(4), 0, V.dpf(1), 0xB3000000);
        spotBtnLabel = btnTxt;
        btn.addView(btnTxt, lp(U.WRAP, U.WRAP, 6, 0, 0, 0));
        btn.setContentDescription(Tr.s(R.string.hm_more_info_desc));
        btn.setOnClickListener(v -> {
            if (trend.isEmpty() && needsSetup()) {
                openSettings(new Intent(this, SettingsActivity.class).putExtra(SettingsActivity.EXTRA_SETUP_CHECKLIST, true));
                return;
            }
            // The selection can advance before its fade completes. Act on the title still visible.
            if (!isTrendKey(displayedHeroKey) || displayedTrendItem == null) return;
            Nuvio.Item cur = displayedTrendItem;
            Nuvio.Item cwMatch = findInContinue(cur);
            openDetails(cwMatch != null ? cwMatch : cur);
        });
        btn.setOnLongClickListener(v -> {
            if (!isTrendKey(displayedHeroKey) || displayedTrendItem == null) return false;
            final Nuvio.Item cur = displayedTrendItem;
            final Nuvio.Item cwMatch = findInContinue(cur);
            showTitleMenu(cwMatch != null ? cwMatch : cur, cwMatch != null && cwMatch.positionMs > 0, () -> {
                if (cwMatch != null) Nuvio.open(this, cwMatch);
                else Streaming.open(this, cur);
            });
            return true;
        });
        btn.setOnKeyListener((v, code, ev) -> {
            if (ev.getAction() != KeyEvent.ACTION_DOWN || trend.isEmpty()) return false;
            if (code == KeyEvent.KEYCODE_DPAD_RIGHT) { showTrend(trendIdx + 1); return true; }
            if (code == KeyEvent.KEYCODE_DPAD_LEFT) { showTrend(trendIdx - 1); return true; }
            return false;
        });
        btn.setOnFocusChangeListener((v, has) -> {
            styleSpotBtn(has);
            btn.animate().scaleX(cardZoom(btn, has)).scaleY(cardZoom(btn, has))
                    .setDuration(focusMs()).setInterpolator(new DecelerateInterpolator()).start();
            lightFocus(btn, has, -1f);
            disarmTrend();
            if (has) { // focus gained: a fresh countdown
                updateDockCaption(null);
                if (callOffComing(heroKey, pendingHeroKey)) heroKey = null; // up from Live TV before its title came
                showTrend(trendIdx);
            }
        });
        spotBtn = btn;
        styleSpotBtn(false);
        spotRow.addView(btn, new LinearLayout.LayoutParams(U.WRAP, V.dp(26)));

        spotDots = U.row(this);
        spotDots.setGravity(Gravity.CENTER_VERTICAL);
        spotRow.addView(spotDots, lp(U.WRAP, U.WRAP, 14, 0, 0, 0));

        spotRow.setVisibility(View.GONE);
        hero.addView(spotRow, lp(U.WRAP, U.WRAP, 0, 12, 0, 0));
    }

    /** Original hero-action fill with Cinema Glass's neutral focus edge. */
    private void styleSpotBtn(boolean focused) {
        if (spotBtn == null) return;
        Drawable surface;
        if (focused) {
            surface = focusGlass(spotBtn, V.dpf(13));
        } else {
            GradientDrawable g = V.shape(0x280A0E16, 13, 0);
            g.setStroke(Math.max(1, V.dp(0.85f)), V.LINE);
            surface = Finish.onPicture(spotBtn, V.dpf(13), false, g);
        }
        spotBtn.setBackground(surface);
        V.tint(spotBtn, focused ? V.TEXT : U.alpha(V.TEXT, 0.70f));
    }

    private void updateSpotDots() {
        if (spotDots == null || trend.isEmpty()) return;
        spotDots.removeAllViews();
        int n = trend.size();
        int count = Math.min(7, n);
        int active = n <= count ? trendIdx : Math.round(trendIdx * (count - 1f) / Math.max(1, n - 1));
        for (int i = 0; i < count; i++) {
            boolean on = i == active;
            View d = new View(this);
            d.setBackground(V.shape(on ? V.cinemaAccent() : 0x73FFFFFF, 2.5f, 0));
            LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(V.dp(on ? 16 : 5), V.dp(5));
            if (i > 0) dp.leftMargin = V.dp(6);
            spotDots.addView(d, dp);
        }
    }

    private void loadTrending() {
        if (spotBtn == null || ownSpotlight()) return;
        if (trendInFlight) { trendReloadQueued = true; return; }
        trendInFlight = true;
        trendReloadQueued = false;
        final Context app = getApplicationContext();
        final int expectedRev;
        final String expectedId;
        final int mins;
        final long batch;
        synchronized (Profiles.class) {
            expectedRev = Profiles.revision(app);
            expectedId = Profiles.activeId(app);
            mins = Math.max(60, prefs.getInt(U.P_SPOT_REFRESH, 360));
            batch = Streaming.Spot.currentBatch(mins);
        }
        U.IO.execute(() -> {
            final List<Nuvio.Item> list = Streaming.trending(app, expectedRev, expectedId);
            U.MAIN.post(() -> {
                trendInFlight = false;
                if (isDestroyed()) return;
                if (trendReloadQueued) {
                    trendReloadQueued = false;
                    loadTrending();
                    return;
                }
                if (!ForYou.sameProfile(expectedRev, expectedId, Profiles.revision(app), Profiles.activeId(app))) {
                    return;
                }
                if (ownSpotlight()) return; // a list of your own was picked, or got titles, meanwhile
                if (list.isEmpty()) {
                    trendFailAt = System.currentTimeMillis();
                    if (trendOwn) dropOwnTitles();
                    return;
                }
                trendOwn = false;
                trendFailAt = 0;
                trendBatch = batch;
                trendRefreshMin = mins;
                applyTrending(list);
            });
        });
    }

    /** Your list is empty or no longer picked, and Vesper has no picks to show (no TMDB key, say): back to the greeting. */
    private void dropOwnTitles() {
        trendOwn = false;
        trend = new ArrayList<>();
        trendIdx = 0;
        disarmTrend();
        if (isTrendKey(pendingHeroKey != null ? pendingHeroKey : heroKey)) showGreeting();
    }

    private void applyTrending(List<Nuvio.Item> list) {
        if (list.isEmpty() || spotBtn == null) return;
        if (spotBtnLabel != null) spotBtnLabel.setText(Tr.s(R.string.more_info));
        if (spotDots != null) spotDots.setVisibility(View.VISIBLE);
        boolean had = !trend.isEmpty();
        Nuvio.Item selected = selectedTrendItem();
        int previousIndex = trendIdx;
        trend = list;
        mergePick(selected, previousIndex);
        if (!had) trendIdx = 0;
        updateSpotDots();
        prefetchTrendLogo(trendIdx);
        if (trend.size() > 1) prefetchTrendLogo((trendIdx + 1) % trend.size());
        int oldDefault = defaultFocusId;
        defaultFocusId = spotBtn.getId();
        View f = getCurrentFocus();
        if (!had && (!firstKeyDone || f == null || (!navigated && f.getId() == oldDefault))) focusDefault();
        syncTrendHero();
    }

    /**
     * The spotlight's countdown to its next title. A refresh that leaves the same
     * title up keeps it (1.6.1, Codex's beta.3 review: a Continue watching result every 7 s kept an 8 s or 12 s
     * spotlight from ever moving on; possibly the "starts only after one manual change" report). Focus arriving on
     * More info, a new speed and every new title start a fresh one.
     */
    private final Countdown trendClock = new Countdown();

    /**
     * The spotlight's countdown on a clock it's handed (uptime ms): when the next change is due, 0 while none runs.
     * A class of its own so the checks can drive it with a made-up clock (Codex's beta.4 recheck).
     */
    static final class Countdown {
        private long dueAt;

        /** A countdown of {@code ms} from {@code now}; returns the wait to post. */
        long arm(long now, long ms) {
            dueAt = now + ms;
            return ms;
        }

        void stop() { dueAt = 0; }

        /** The wait for the one that goes on: what's left of it, at most {@code fullMs}; a full one when none runs. */
        long left(long now, long fullMs) { return trendLeft(dueAt, now, fullMs); }
    }

    // ------------------------------------------------------------------ when the films change (1.9.0)
    // Asked on r/NuvioForks: the films also change while the highlight rests on one of your own apps in the closed
    // Cinema Dock, not only on More info; and (asked again, 20 Dec) on the buttons of the top bar. One rule arms the
    // countdown, starts it again and fires it.

    /** Where the highlight rests, for the Spotlight: More info, one of your own apps on the closed dock, a button of the top bar, or where the films stay still. */
    static final int SPOT_STILL = 0, SPOT_MORE_INFO = 1, SPOT_DOCK_APP = 2, SPOT_TOP_BAR = 3;
    /** What a countdown that's due does: nothing more, a full one again, a short wait for OK's release, the next film. */
    static final int TURN_STOP = 0, TURN_WAIT = 1, TURN_HOLD = 2, TURN_NEXT = 3;
    /** How soon a change held back while OK is down looks again. */
    static final long OK_HOLD_MS = 300;
    /** OK is down (its release hasn't come): a change waits, so OK opens what's on screen. */
    private boolean okHeld;

    /**
     * Where the films change: More info, in both layouts as before; one of your own apps or All apps (1.9.1) on the
     * Cinema Dock, or a button of its top bar (the clock, profiles, Search, HDMI, Settings), while its shelves are
     * closed and no app is being moved. Not Live TV (1.9.0): Home shows the channel there.
     */
    static int spotPlace(boolean onMoreInfo, Object dockTag, boolean onTopBar, boolean cinemaDock, boolean shelvesOpen, boolean moving) {
        if (onMoreInfo) return SPOT_MORE_INFO;
        if (!cinemaDock || shelvesOpen || moving) return SPOT_STILL;
        return dockAppTag(dockTag) ? SPOT_DOCK_APP : onTopBar ? SPOT_TOP_BAR : SPOT_STILL;
    }

    /** A button of the top bar got the highlight: a fresh countdown where the films change (1.9.0), none elsewhere. */
    private void topBarFocus(boolean has) {
        if (has) spotArm(true);
    }

    /** A tile on the dock where the films change: your own apps' and All apps' (Kristof, 23 Dec), not Live TV's. */
    static boolean dockAppTag(Object tag) {
        if (!(tag instanceof String)) return false;
        String t = (String) tag;
        return t.startsWith(DOCK_TAG) && t.length() > DOCK_TAG.length() && !t.equals(DOCK_TAG + "live");
    }

    /**
     * The one rule. Elsewhere: no countdown. Home not in front, or something over it: wait a full countdown and look
     * again. OK down: look again shortly. Otherwise the next film.
     */
    static int spotTurn(boolean started, int place, boolean covered, boolean noTitles, boolean okHeld) {
        if (!started || place == SPOT_STILL) return TURN_STOP;
        if (covered || noTitles) return TURN_WAIT;
        return okHeld ? TURN_HOLD : TURN_NEXT;
    }

    /** OK (or Enter) down and up, wherever it goes: whether it's held now. */
    static boolean okHeldAfter(boolean held, int action, int keyCode) {
        if (keyCode != KeyEvent.KEYCODE_DPAD_CENTER && keyCode != KeyEvent.KEYCODE_ENTER && keyCode != KeyEvent.KEYCODE_NUMPAD_ENTER) return held;
        if (action == KeyEvent.ACTION_DOWN) return true;
        return action == KeyEvent.ACTION_UP ? false : held;
    }

    /** Where the highlight is now: the dock's tiles are its own children, tagged with their app. */
    private int spotPlaceNow() {
        View f = getCurrentFocus();
        Object tag = f != null && dockRow != null && f.getParent() == dockRow ? f.getTag() : null;
        return spotPlace(spotBtn != null && spotBtn.hasFocus(), tag, f != null && topBarBtns.contains(f), cinemaDock, shelvesOpen, movingPkg != null);
    }

    /**
     * Something over Home, or Home not in front with the window's focus: sheets and cards (sheetOpen, which has the
     * update notice too, a glass menu), Settings, Ambient.
     */
    private boolean spotCovered() {
        return ambient || sheetOpen() || settingsOver || !resumed || !hasWindowFocus();
    }

    /** A countdown where the films change ({@code restart}: a fresh one, else the running one goes on), none elsewhere. */
    private void spotArm(boolean restart) {
        if (spotTurn(started, spotPlaceNow(), false, false, false) == TURN_STOP) disarmTrend();
        else armTrend(restart ? trendMs() : trendClock.left(SystemClock.uptimeMillis(), trendMs()));
    }

    private void armTrend(long delayMs) {
        U.MAIN.removeCallbacks(trendTick);
        U.MAIN.postDelayed(trendTick, trendClock.arm(SystemClock.uptimeMillis(), delayMs));
    }

    private void disarmTrend() {
        U.MAIN.removeCallbacks(trendTick);
        trendClock.stop();
    }

    /** The wait for a countdown that goes on: what's left of it, at most a full one; a full one when none ran. */
    static long trendLeft(long dueAt, long now, long fullMs) {
        if (dueAt <= 0) return fullMs;
        return Math.max(0, Math.min(fullMs, dueAt - now));
    }

    private void showTrend(int i) { showTrend(i, true); }

    /** {@code restart}: a fresh countdown; otherwise one already running goes on (the same title, refreshed). */
    private void showTrend(int i, boolean restart) {
        if (trend.isEmpty()) return;
        int n = trend.size();
        trendIdx = ((i % n) + n) % n;
        final int idx = trendIdx;
        final Nuvio.Item it = trend.get(idx);
        final String key = trendKey(it);
        spotArm(restart);
        updateSpotDots();
        // Update hero immediately instead of waiting on a TMDB logo HTTP round-trip
        showTrendNow(idx);
        if (n > 1) prefetchTrendLogo((idx + 1) % n);
        if (it.logo != null || trendLogos.containsKey(key)) return;
        trendLogos.put(key, null);
        final Context app = getApplicationContext();
        U.IO.execute(() -> {
            final String logo = Streaming.tmdbLogo(app, it);
            U.MAIN.post(() -> storeTrendLogo(it, key, logo));
        });
    }

    /** Prefetches TMDB wordmark logo & warms bitmap cache for the upcoming spotlight item. */
    private void prefetchTrendLogo(int idx) {
        if (idx < 0 || idx >= trend.size()) return;
        final Nuvio.Item it = trend.get(idx);
        if (it.logo != null) {
            Img.load(this, it.logo, V.dp(V.still(440)), Img.Lane.AHEAD, this, null, bm -> {}); // the next title's logo, ahead
            return;
        }
        final String key = trendKey(it);
        if (it.tmdbPath() == null || trendLogos.containsKey(key)) return;
        trendLogos.put(key, null);
        final Context app = getApplicationContext();
        U.IO.execute(() -> {
            final String logo = Streaming.tmdbLogo(app, it);
            U.MAIN.post(() -> storeTrendLogo(it, key, logo));
        });
    }

    private void showTrendNow(int idx) {
        if (idx >= trend.size()) return;
        Nuvio.Item it = trend.get(idx);
        List<String> parts = new ArrayList<>();
        if (!TextUtils.isEmpty(it.episode)) {
            parts.add(it.episode); // a series you're watching (Titles from › Continue watching)
        } else {
            parts.add("series".equals(mediaType(it)) ? Tr.s(R.string.one_series) : Tr.s(R.string.film));
            if (!TextUtils.isEmpty(it.year)) parts.add(it.year);
            if (!TextUtils.isEmpty(it.rating)) parts.add(it.rating);
            if (!TextUtils.isEmpty(it.genre)) parts.add(it.genre);
        }
        // Classic with its four rows has no room for the bar, and Continue watching right below shows it
        setHero(trendKey(it), isPick(it) ? it.channel : !TextUtils.isEmpty(it.spot) ? it.spot : Tr.t(Streaming.SPOT_TRENDING),
                it.title, it.logo, TextUtils.join("  ·  ", parts), classicFull ? 0 : it.progress(),
                classicFull ? null : it.minutesKnown() ? it.leftLine() : it.percentLine(), heroArt(it));
    }

    /** A title's backdrop for Home: the better one there may be ({@link Addons#wideBackdrop}), its own when that doesn't load. */
    private String heroArt(Nuvio.Item it) {
        String art = Img.sized(it.art(), tmdbWallSize());
        String wide = Img.sized(Addons.wideBackdrop(it), tmdbWallSize());
        if (wide == null || wide.equals(art)) return art;
        if (!TextUtils.isEmpty(art)) backdropFallback.put(wide, art);
        return wide;
    }

    private String trendLogo(Object key) {
        Nuvio.Item item = findTrendItem(key);
        return item == null ? null : item.logo;
    }

    private void rememberTrendLogo(String key, String logo) {
        if (logo == null) return;
        for (Nuvio.Item item : trend) if (trendKey(item).equals(key)) item.logo = logo;
        if (displayedTrendItem != null && trendKey(displayedTrendItem).equals(key)) displayedTrendItem.logo = logo;
        if (!key.equals(displayedHeroKey) || !key.equals(heroKey)) return;
        final int token = heroToken;
        Img.load(this, logo, V.dp(V.still(440)), Img.Lane.HERO, this, null, bm -> {
            if (bm != null && token == heroToken && key.equals(displayedHeroKey) && key.equals(heroKey)) {
                showHeroLogo(logo, V.dp(V.still(440)), bm);
            }
        });
    }

    // ================================================================== ambient

    private void buildAmbientOverlay() {
        ambientOverlay = U.col(this);
        ambientOverlay.setGravity(Gravity.END);
        // The song that's playing, over the clock (1.9.0): it moves with the clock, so it never stays in one place
        ambientSong = V.text(this, "", 13, 500, U.alpha(V.TEXT, 0.85f));
        ambientSong.setSingleLine(true);
        ambientSong.setEllipsize(TextUtils.TruncateAt.END);
        // at most the corner the light-picture fade measures (Tone.AMBIENT_SONG_W): a long title ends in … there
        ambientSong.setMaxWidth(Math.min(V.dp(SONG_MAX), Math.round(U.W * Tone.AMBIENT_SONG_W)));
        ambientSong.setShadowLayer(V.dpf(10), 0, V.dpf(1.5f), 0xB3000000);
        ambientSong.setVisibility(View.GONE);
        ambientOverlay.addView(ambientSong, lp(U.WRAP, U.WRAP, 0, 0, 0, 2));
        ambientClock = V.text(this, "", 38, 300, V.TEXT);
        ambientClock.setLetterSpacing(0.01f);
        ambientClock.setShadowLayer(V.dpf(14), 0, V.dpf(2), 0xB3000000);
        // Its own width (1.9.0): added bare, the clock was as wide as the date (and weather) below it, and a time wider
        // than those wrapped its last digit onto a second line that was cut off: "09:4" at 09:40 beside "Friday, 18 December".
        ambientOverlay.addView(ambientClock, U.llp(U.WRAP, U.WRAP));

        LinearLayout aw = U.row(this);
        aw.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        ambientWeatherIcon = new WeatherGlyph(this);
        ambientWeatherIcon.setVisibility(View.GONE);
        aw.addView(ambientWeatherIcon, lp(V.dp(18), V.dp(18), 0, 0, 6, 0));
        ambientWeatherText = V.text(this, "", 13, 500, U.alpha(V.TEXT, 0.85f));
        ambientWeatherText.setShadowLayer(V.dpf(10), 0, V.dpf(1.5f), 0xB3000000);
        aw.addView(ambientWeatherText);
        ambientOverlay.addView(aw, lp(U.WRAP, U.WRAP, 0, 4, 0, 0));

        ambientDate = V.text(this, "", 11, 500, U.alpha(V.TEXT, 0.65f));
        ambientDate.setShadowLayer(V.dpf(10), 0, V.dpf(1.5f), 0xB3000000);
        ambientOverlay.addView(ambientDate, lp(U.WRAP, U.WRAP, 0, 4, 0, 0));

        // Under the clock and the film's name, over the picture and its shade: dark only where a light picture needs it (1.9.0)
        ambientFade = new AmbientFade(this, root, root.getChildCount(), U.W, U.H);

        FrameLayout.LayoutParams alp = U.flp(U.WRAP, U.WRAP, Gravity.BOTTOM | Gravity.END);
        alp.rightMargin = V.px(EDGE);
        alp.bottomMargin = V.dp(38);
        ambientOverlay.setAlpha(0f);
        ambientOverlay.setVisibility(View.GONE);
        root.addView(ambientOverlay, alp);

        ambientCredit = new AmbientTitle(this, root, EDGE, this);
    }

    private final Runnable ambientShiftTick = new Runnable() {
        @Override public void run() {
            if (!ambient || ambientOverlay == null) return;
            ambientShiftStep = (ambientShiftStep + 1) % 6;
            float dx = (ambientShiftStep % 3 - 1) * V.dpf(14);
            float dy = (ambientShiftStep / 3 == 0 ? 0 : -1) * V.dpf(12);
            ambientOverlay.animate().translationX(dx).translationY(dy).setDuration(1800).start();
            if (ambientCredit != null) ambientCredit.nudge(ambientShiftStep);
            updateClock();
            U.MAIN.postDelayed(this, 60000);
        }
    };

    private void enterAmbient() {
        if (ambient) return;
        stopLivePreview();
        ambient = true;
        Glass.stop();
        updateAtmospherePause();
        Say.hush(this);
        ui.animate().cancel();
        ui.animate().alpha(0f).setDuration(900).withLayer().start();
        shade.animate().alpha(0.32f).setDuration(900).start();
        if (heroScrim != null) { heroScrim.animate().cancel(); heroScrim.animate().alpha(0f).setDuration(900).start(); }
        if (topScrim != null) { topScrim.animate().cancel(); topScrim.animate().alpha(0f).setDuration(900).start(); }
        fadeFor(wall != null ? wall.current() : null, 900); // the picture already up gets its fade too, as Ambient comes in
        if (ambientOverlay != null && prefs.getBoolean(U.P_AMBIENT_CLOCK, true)) {
            updateClock();
            ambientOverlay.setVisibility(View.VISIBLE);
            ambientOverlay.animate().cancel();
            ambientOverlay.animate().alpha(0.80f).setDuration(900).start();
        }
        U.MAIN.removeCallbacks(ambientShiftTick);
        U.MAIN.postDelayed(ambientShiftTick, 60000); // also without the clock: the film's name moves too (1.9.2)
        showCredit(900);
        if (wall != null && prefs.getBoolean(U.P_AMBIENT_ART, true)) {
            ambientArtToken++;
            U.MAIN.removeCallbacks(ambientArtTick);
            U.MAIN.postDelayed(ambientArtTick, AMBIENT_ART_MS);
        }
    }

    /**
     * The title whose picture is up now; null for your own wallpapers, a service or Live TV. Only {@link #showOnWall}
     * sets it, with the picture: one that doesn't load leaves the picture before it up, and that one's title.
     * In Ambient its name is in the corner and OK opens it.
     */
    private Nuvio.Item wallTitle;
    /** The shelf card last shown in the hero, and its key there. */
    private Nuvio.Item cardItem;
    private String cardKey;
    /** Home is the screen in front, or when it stopped being that (uptime): for the screensaver's OK. */
    static volatile boolean inFront;
    static volatile long leftFrontAt;

    /** The title a hero is about: the spotlight's or a shelf card's. Null for a service, Live TV and the greeting. */
    Nuvio.Item titleOf(Object key) {
        if (isTrendKey(key)) return findTrendItem(key);
        return key != null && key.equals(cardKey) ? cardItem : null;
    }

    /**
     * Puts a picture up, with the title it belongs to (null: none). Every picture behind Home goes through here. In
     * Ambient it's measured first, then the picture and its corners' fade start together (1.9.0); a newer picture, or
     * Ambient ending, drops it.
     */
    void showOnWall(Bitmap picture, int fadeMs, Nuvio.Item title) {
        showOnWall(picture, fadeMs, title, null, 0);
    }

    /**
     * {@code up}: run once the picture is really up (a film's turn in Ambient counts only then). {@code turn}: the
     * Ambient turn it belongs to (0: none); once a newer turn began it's dropped, measured or not.
     */
    private void showOnWall(final Bitmap picture, final int fadeMs, final Nuvio.Item title, final Runnable up, final int turn) {
        if (!ambient || ambientFade == null || picture == null) {
            putOnWall(picture, fadeMs, title, null);
            if (up != null) up.run();
            return;
        }
        final int seq = ++ambientFadeSeq;
        U.ART.execute(() -> {
            if (seq != ambientFadeSeq || (turn != 0 && turn != ambientTurn)) return; // a newer one came: not measured
            final float[] need = AmbientFade.measure(picture, U.W, U.H);
            U.MAIN.post(() -> {
                if (!ambient || seq != ambientFadeSeq || (turn != 0 && turn != ambientTurn) || wall == null) return;
                putOnWall(picture, fadeMs, title, need);
                if (up != null) up.run();
            });
        });
    }

    /** {@code need}: Ambient's corners' fade for it (null outside Ambient), with the picture's own fade (HeroWall's 700 ms when none is asked). */
    private void putOnWall(Bitmap picture, int fadeMs, Nuvio.Item title, float[] need) {
        wall.show(picture, fadeMs);
        wallTitle = title;
        if (ambient) {
            showCredit(600);
            if (ambientFade != null) ambientFade.show(need != null ? need : AmbientFade.NONE, fadeMs > 0 ? fadeMs : 700);
        }
    }

    /**
     * Ambient's corners get the fade this picture needs (1.9.0), measured on the picture worker, then with the picture's
     * own fade. Dropped if another picture took over meanwhile, or Ambient ended.
     */
    private void fadeFor(final Bitmap picture, final int ms) {
        if (ambientFade == null) return;
        final int seq = ++ambientFadeSeq;
        if (picture == null) { ambientFade.hide(ms); return; }
        U.ART.execute(() -> {
            if (seq != ambientFadeSeq) return; // a newer picture came: not measured
            final float[] need = AmbientFade.measure(picture, U.W, U.H);
            U.MAIN.post(() -> {
                if (ambient && seq == ambientFadeSeq && wall != null && wall.current() == picture && ambientFade != null) ambientFade.show(need, ms);
            });
        });
    }

    /** Ambient's corner: the name of the title whose picture is up, if it has one. */
    private void showCredit(int fadeMs) {
        if (ambientCredit == null) return;
        boolean top = ambientCredit.show(wallTitle, fadeMs);
        if (ambientFade != null) ambientFade.nameOnTop(top);
    }

    private void openFromAmbient(Nuvio.Item it) {
        Nuvio.Item cwMatch = findInContinue(it);
        openDetails(cwMatch != null ? cwMatch : it);
    }

    /** OK in the TV's screensaver (Vesper's Ambient) over Home: the title it showed opens here, once Home is back. */
    private final Runnable ambientPick = () -> {
        if (!resumed || !hasWindowFocus() || isFinishing() || isDestroyed()) return; // not back yet: the focus tells
        Nuvio.Item it = AmbientDream.PICK.take(SystemClock.uptimeMillis());
        if (it == null || wakeAt != 0 || settingsOver || sheetOpen()) return; // something of yours is open: it stays
        if (ambient) exitAmbient(true);
        openFromAmbient(it);
    };

    @Override public void onWindowFocusChanged(boolean has) {
        super.onWindowFocusChanged(has);
        if (has) U.MAIN.post(ambientPick);
        if (has && !whatsNewChecked) { // it waits for Home to have the keys (1.9.1)
            U.MAIN.removeCallbacks(whatsNewCheck);
            U.MAIN.postDelayed(whatsNewCheck, 1200);
        }
        if (has) spotArm(true); // back from a panel over Home (Settings, the TV's own): a fresh countdown (1.9.0)
        else okHeld = false;
        if (!has) pressDip(false); // the dip comes back up with it (1.9.1)
    }

    // Art-Frame Ambient Mode: rotates high-res cinema backdrops smoothly every 60 seconds
    // (never blank streaming service banners). Restores the focused item's backdrop on wake.
    private static final long AMBIENT_ART_MS = 60000;
    private static final int AMBIENT_FADE_MS = 2500;
    /** The backdrop last asked for, and its title: put back when Home returns or Ambient ends. */
    private String lastArt;
    /** A backdrop or wallpaper was asked for and hasn't come or turned out missing yet (the welcome waits a moment for it). */
    private boolean artComing;
    private Nuvio.Item lastArtTitle;
    /** A backdrop that may not exist (Addons.wideBackdrop), and the picture to show instead: read on picture threads. */
    private final Map<String, String> backdropFallback = java.util.Collections.synchronizedMap(
            new LinkedHashMap<String, String>(16, 0.75f, true) {
                @Override protected boolean removeEldestEntry(Map.Entry<String, String> e) { return size() > 48; }
            });
    private boolean ambientArtShown;
    private int ambientArtToken;
    private final List<Nuvio.Item> ambientArt = new ArrayList<>();
    /** Each film's pictures in Ambient: the normal one, then its alternate (1.9.0); one target, so only the newest lands. */
    private final FilmPictures ambientPictures = new FilmPictures();
    private final Object ambientSlot = new Object();

    private final Runnable ambientArtTick = new Runnable() {
        @Override public void run() {
            if (!ambient || wall == null) return;
            final int turn = ++ambientTurn; // the one before, still being measured, is dropped now
            if (wallpaperMode()) {
                // Art-Frame with your own pictures: the next wallpaper, no film credit
                if (wallpapers.size() > 1) {
                    final String id = Wallpapers.next(wallpapers, wpShownId, wpRandom);
                    final int token = ambientArtToken;
                    Img.load(HomeActivity.this, Wallpapers.uri(HomeActivity.this, id), WALL_W, Img.Lane.HERO, HomeActivity.this, null, bm -> {
                        if (!ambient || token != ambientArtToken || turn != ambientTurn || bm == null || wall == null || !wallpaperMode()) return;
                        showOnWall(bm, AMBIENT_FADE_MS, null, () -> {
                            wpShownId = id;
                            wpShownAt = System.currentTimeMillis();
                            wpActive = true;
                            ambientArtShown = true;
                        }, turn);
                    });
                }
                U.MAIN.postDelayed(this, AMBIENT_ART_MS);
                return;
            }
            ambientArt.retainAll(trend); // only titles Home has now: a profile switch or a new batch drops the rest
            if (ambientArt.isEmpty()) {
                for (Nuvio.Item it : trend) if (SpotSource.picture(it) != null) ambientArt.add(it);
                java.util.Collections.shuffle(ambientArt);
            }
            if (ambientArt.isEmpty()) return;
            final Nuvio.Item next = ambientArt.remove(0);
            final int token = ambientArtToken;
            // its normal picture; when it comes around again, its clean alternate if it has one (1.9.0)
            ambientPictures.load(HomeActivity.this, next, SpotSource.picture(next), tmdbWallSize(), WALL_W, HomeActivity.this, ambientSlot, bm -> {
                if (!ambient || token != ambientArtToken || turn != ambientTurn || bm == null || wall == null) return;
                showOnWall(bm, AMBIENT_FADE_MS, next, () -> {
                    ambientPictures.shown(next);
                    ambientArtShown = true;
                }, turn);
            });
            U.MAIN.postDelayed(this, AMBIENT_ART_MS);
        }
    };

    private void stopAmbientArt() {
        ambientArtToken++; // a picture of Ambient's still on its way is dropped
        ambientTurn++; // and one still being measured
        ambientPictures.stop(); // and a normal picture waiting to stand in for a late alternate
        U.MAIN.removeCallbacks(ambientArtTick);
        int back = afterAmbient(ambientArtShown, wallpaperMode(), liveHeroUp(), lastArt != null && wall != null);
        ambientArtShown = false;
        if (back == BACK_WALLPAPER) {
            showWallpaper(false); // the one the Art-Frame ended on (it's on screen already) sets the colours
        } else if (back == BACK_LIVE) {
            showLiveBackdrop(); // Live TV's own picture, not the last film's (1.9.0)
        } else if (back == BACK_FILM) {
            final int token = heroToken;
            final Nuvio.Item title = lastArtTitle;
            Img.load(this, lastArt, WALL_W, Img.Lane.HERO, this, null, bm -> { if (!ambient && token == heroToken && bm != null && wall != null && !picturesAway()) showOnWall(bm, 0, title); });
        }
    }

    /** What goes back behind Home when Ambient ends. */
    static final int BACK_NOTHING = 0, BACK_WALLPAPER = 1, BACK_LIVE = 2, BACK_FILM = 3;

    /**
     * What goes back behind Home when Ambient ends, if Ambient changed the picture ({@code changed}): your wallpaper,
     * Live TV's own picture while the title says Live TV (1.9.0: it used to be the last film's), else the film's.
     */
    static int afterAmbient(boolean changed, boolean wallpapers, boolean live, boolean film) {
        if (!changed) return BACK_NOTHING;
        if (wallpapers) return BACK_WALLPAPER;
        if (live) return BACK_LIVE;
        return film ? BACK_FILM : BACK_NOTHING;
    }

    /** The title says Live TV, or is about to: its tile on the dock or the services row has the highlight. */
    private boolean liveHeroUp() {
        return liveHero(heroKey, pendingHeroKey);
    }

    /**
     * Whether the title is Live TV's: the one coming, while one is on its way ({@code pending}; the highlight moved
     * there), else the one shown. A Live TV title that's about to go doesn't count (1.9.0, Codex: a late picture).
     */
    static boolean liveHero(Object shown, Object pending) {
        return "svc:live".equals(pending != null ? pending : shown);
    }

    private void exitAmbient(boolean animate) {
        ambient = false;
        stopAmbientArt();
        // Ambient stopped the small live channel behind Live TV (enterAmbient): it comes back while Live TV still has the
        // highlight (1.9.0). startLivePreview checks the rest: Home in front, Vesper's own guide, something on now.
        if (liveFocusView != null && liveFocusView.hasFocus() && liveHeroUp()) queueLivePreview();
        spotArm(true); // Home is back: a fresh countdown, so the film doesn't change the moment you wake it (1.9.0)
        ambientFadeSeq++; // a measure still on its way is dropped
        if (ambientFade != null) ambientFade.hide(animate ? 300 : 0);
        updateAtmospherePause();
        U.MAIN.removeCallbacks(ambientShiftTick);
        if (ambientOverlay != null) {
            ambientOverlay.animate().cancel();
            if (animate) ambientOverlay.animate().alpha(0f).setDuration(300).withEndAction(() -> {
                if (!ambient) ambientOverlay.setVisibility(View.GONE);
            }).start();
            else { ambientOverlay.setAlpha(0f); ambientOverlay.setVisibility(View.GONE); }
        }
        if (ambientCredit != null) ambientCredit.hide(animate ? 300 : 0);
        if (started && wall != null) Glass.start();
        int d = animate ? 420 : 0;
        ui.animate().cancel();
        ui.animate().alpha(settingsOver ? 0f : 1f).setDuration(d).withLayer().start(); // still out of Settings' way
        hero.setAlpha(1f);
        shade.animate().alpha(shadeLevel).setDuration(d).start();
        if (heroScrim != null) heroScrim.animate().alpha(heroScrimAlpha()).setDuration(d).start();
        if (topScrim != null) topScrim.animate().alpha(tone.top).setDuration(d).start();
        if (getCurrentFocus() == null) focusDefault();
    }

    // ================================================================== top bar data

    private void updateClock() {
        if (clock == null) return;
        Date now = new Date();
        String tm = prefs.getBoolean(U.P_CLOCK_24H, true)
                ? DateFormat.format("HH:mm", now).toString()
                : DateFormat.getTimeFormat(this).format(now);
        clock.setText(tm);
        if (clockDate != null) { // "Tue 22 Dec"; other languages get Android's own form of the same (1.9.1)
            clockDate.setText(DateFormat.format(Tr.datePattern(Locale.getDefault(), "EEE d MMM", "EEEdMMM"), now));
            refitDate();
        }
        if (ambientClock != null) {
            ambientClock.setText(tm);
            ambientDate.setText(DateFormat.format(Tr.datePattern(Locale.getDefault(), "EEEE, d MMMM", "EEEEdMMMM"), now));
        }
    }

    private void registerReceivers() {
        if (receiversOn) return;
        receiversOn = true;
        IntentFilter tf = new IntentFilter();
        tf.addAction(Intent.ACTION_TIME_TICK);
        tf.addAction(Intent.ACTION_TIME_CHANGED);
        tf.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        registerReceiver(timeRx, tf);
        IntentFilter pf = new IntentFilter();
        pf.addAction(Intent.ACTION_PACKAGE_ADDED);
        pf.addAction(Intent.ACTION_PACKAGE_REMOVED);
        pf.addAction(Intent.ACTION_PACKAGE_CHANGED);
        pf.addDataScheme("package");
        registerReceiver(pkgRx, pf);
        // Nuvio writes its rows a few seconds after you press Home; without this they'd only show on the next visit.
        try {
            tvObserver = new android.database.ContentObserver(U.MAIN) {
                @Override public void onChange(boolean selfChange) {
                    U.MAIN.removeCallbacks(observedNuvio);
                    U.MAIN.postDelayed(observedNuvio, 1500);
                }
            };
            getContentResolver().registerContentObserver(TvContract.WatchNextPrograms.CONTENT_URI, true, tvObserver);
            getContentResolver().registerContentObserver(TvContract.PreviewPrograms.CONTENT_URI, true, tvObserver);
        } catch (Throwable t) {
            tvObserver = null;
        }
    }

    private void unregisterReceivers() {
        if (!receiversOn) return;
        receiversOn = false;
        try { unregisterReceiver(timeRx); } catch (Throwable ignored) {}
        try { unregisterReceiver(pkgRx); } catch (Throwable ignored) {}
        U.MAIN.removeCallbacks(observedNuvio);
        try { if (tvObserver != null) getContentResolver().unregisterContentObserver(tvObserver); } catch (Throwable ignored) {}
        tvObserver = null;
    }

    // ================================================================== actions

    private void openSetting(String action) {
        if (!Apps.start(this, new Intent(action))) Apps.start(this, new Intent(Settings.ACTION_SETTINGS));
    }

    private void openHdmi() {
        openHdmi(false);
    }

    /** {@code held}: a held OK (1.9.1), which opens the input last picked in the menu below while it's still offered. */
    private void openHdmi(boolean held) {
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.setComponent(new ComponentName("com.xgimi.xhplayer", "com.xgimi.xhplayer.InputActivity"));
        if (Apps.start(this, i)) return;
        final List<String> ids = new ArrayList<>(), parents = new ArrayList<>(), names = new ArrayList<>();
        try {
            TvInputManager tim = (TvInputManager) getSystemService(TV_INPUT_SERVICE);
            if (tim != null) for (TvInputInfo info : tim.getTvInputList()) {
                if (!info.isPassthroughInput() || info.getType() != TvInputInfo.TYPE_HDMI || info.isHidden(this)) continue;
                CharSequence custom = info.loadCustomLabel(this), label = info.loadLabel(this);
                ids.add(info.getId());
                parents.add(info.getParentId());
                names.add(!TextUtils.isEmpty(custom) ? custom.toString() : label == null ? "" : label.toString());
            }
        } catch (Throwable ignored) {}
        final List<Integer> pick = hdmiChoices(ids, parents, names);
        int last = held ? Holds.heldInput(ids, pick, prefs.getString(U.P_HDMI_LAST, null)) : -1;
        if (last >= 0) {
            openHdmiInput(ids.get(last));
            return;
        }
        if (pick.size() == 1) {
            openHdmiInput(ids.get(pick.get(0)));
        } else if (pick.size() > 1) {
            // a TV with more than one: Android's own order can start anywhere (HDMI 4), so the viewer picks
            String[] opts = new String[pick.size()];
            for (int n = 0; n < opts.length; n++) {
                String name = names.get(pick.get(n));
                opts[n] = TextUtils.isEmpty(name) ? Tr.s(R.string.hm_hdmi_n, n + 1) : name;
            }
            glassMenu.show(Tr.s(R.string.hm_hdmi_title), opts, which -> {
                String id = ids.get(pick.get(which));
                prefs.edit().putString(U.P_HDMI_LAST, id).apply(); // for a held OK next time (1.9.1): this TV's, not a setting
                openHdmiInput(id);
            });
        } else {
            Say.show(this, Tr.s(R.string.hm_hdmi_failed), Toast.LENGTH_SHORT);
        }
    }

    private void openHdmiInput(String id) {
        if (!Apps.start(this, new Intent(Intent.ACTION_VIEW, TvContract.buildChannelUriForPassthroughInput(id)))) {
            Say.show(this, Tr.s(R.string.hm_hdmi_failed), Toast.LENGTH_SHORT);
        }
    }

    /**
     * Which of the TV's HDMI inputs the HDMI button offers, as indexes into {@code ids} (with {@code parents}: each
     * input's parent id or null, and {@code names}: what it's called), in number order: "HDMI 2" before "HDMI 10",
     * as Android's own order can start anywhere. A device behind a port (its HDMI-CEC input, whose parent is that
     * port) isn't offered next to the port itself.
     */
    static List<Integer> hdmiChoices(List<String> ids, List<String> parents, List<String> names) {
        List<Integer> out = new ArrayList<>();
        if (ids == null) return out;
        for (int n = 0; n < ids.size(); n++) {
            String parent = parents == null || n >= parents.size() ? null : parents.get(n);
            if (ids.get(n) == null || (parent != null && ids.contains(parent))) continue;
            out.add(n);
        }
        java.util.Collections.sort(out, (a, b) -> {
            int c = naturalCompare(nameAt(names, a), nameAt(names, b));
            return c != 0 ? c : Integer.compare(a, b);
        });
        return out;
    }

    private static String nameAt(List<String> names, int n) {
        String s = names == null || n >= names.size() ? null : names.get(n);
        return s == null ? "" : s;
    }

    /** Compares names with their numbers as numbers ("HDMI 2" before "HDMI 10"), case left out. */
    static int naturalCompare(String a, String b) {
        int i = 0, j = 0;
        while (i < a.length() && j < b.length()) {
            char x = a.charAt(i), y = b.charAt(j);
            if (Character.isDigit(x) && Character.isDigit(y)) {
                int si = i, sj = j;
                while (i < a.length() && Character.isDigit(a.charAt(i))) i++;
                while (j < b.length() && Character.isDigit(b.charAt(j))) j++;
                String na = a.substring(si, i).replaceFirst("^0+(?=\\d)", ""), nb = b.substring(sj, j).replaceFirst("^0+(?=\\d)", "");
                if (na.length() != nb.length()) return na.length() - nb.length();
                int c = na.compareTo(nb);
                if (c != 0) return c;
            } else {
                int c = Character.compare(Character.toLowerCase(x), Character.toLowerCase(y));
                if (c != 0) return c;
                i++;
                j++;
            }
        }
        return (a.length() - i) - (b.length() - j);
    }

    /**
     * The hero over the rows or the dock. Its box gets what those leave; its content keeps its own height and grows
     * upwards (a logo, an episode, a progress bar and More info), and when that is more than the box plus the free space above it,
     * the content is scaled down from its bottom-left corner so its top stays below the clock. A transform, so it
     * can't start another layout pass.
     */
    static final class FitHero extends LinearLayout {
        /** Highest the content may reach, in px from the top of the column's parent (just below the clock). */
        int topLimit;
        private int natural;

        FitHero(Context c) { super(c); }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            if (MeasureSpec.getMode(heightSpec) != MeasureSpec.EXACTLY) {
                super.onMeasure(widthSpec, heightSpec);
                natural = getMeasuredHeight();
                return;
            }
            // Children at their own height: an exact box would squeeze the last ones (More info, the dots).
            super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            natural = getMeasuredHeight();
            setMeasuredDimension(getMeasuredWidthAndState(), MeasureSpec.getSize(heightSpec));
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            super.onLayout(changed, l, t, r, b);
            float s = 1f;
            if (natural > 0 && getParent() instanceof View) {
                int above = ((View) getParent()).getTop() + t - topLimit; // space between the clock and the box (below 0: over it)
                s = HeroFit.scale(natural, b - t, above);
            }
            setPivotX(getPaddingLeft()); // the content's left edge stays on the rows' margin
            setPivotY(b - t);
            if (getScaleX() != s || getScaleY() != s) {
                setScaleX(s);
                setScaleY(s);
            }
        }
    }

    /**
     * What Home hands back while it's out of sight, apart so the host tests can run it. Android says a Home is out
     * of sight with onTrimMemory(UI_HIDDEN), and that it's short of memory with BACKGROUND, only while the
     * Home-button helper is off. With the helper on, Android keeps Vesper in the foreground: it never says
     * UI_HIDDEN or BACKGROUND, and says RUNNING_LOW or RUNNING_CRITICAL instead, so Home also counts its own
     * screens (see Screens).
     */
    static final class Away {
        private Away() {}

        /** Nothing, half the picture cache, all of the cache, or the cache plus the backdrop and card pictures. */
        static final int KEEP = 0, TRIM_HALF = 1, CACHE = 2, ALL = 3;

        /** How long none of Vesper's screens is on the TV before Home hands pictures back. */
        static final long HIDDEN_MS = 3000;

        /** None of Vesper's screens on the TV for HIDDEN_MS: the cache goes; a low-RAM TV also lets go of the rest. */
        static int whenHidden(boolean lowRam) {
            return lowRam ? ALL : CACHE;
        }

        /**
         * Android's memory signal {@code level}. {@code homeShown}: Home is on the TV. {@code screens}: how many of
         * Vesper's screens are on the TV (Home included).
         */
        static int onTrim(int level, boolean homeShown, int screens, boolean lowRam) {
            if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
                return !homeShown && (lowRam || level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND)
                        ? ALL : CACHE;
            }
            if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
                // Out of sight with memory running low: all of it, on any TV. On the TV: the older pictures only.
                return !homeShown && screens == 0 ? ALL : TRIM_HALF;
            }
            return KEEP;
        }
    }

    /** FitHero's sum, apart so the host tests can run it. */
    static final class HeroFit {
        private HeroFit() {}

        /**
         * Scale for content {@code natural} px tall, bottom-aligned in a {@code box} px tall with {@code above} px
         * free over it: 1 when it fits, else just small enough that its top meets the limit. {@code above} is below 0
         * when the box itself passes the limit: the dock's open shelves at Large with the widest margins (1.8.0).
         */
        static float scale(int natural, int box, int above) {
            if (natural <= 0) return 1f;
            int room = Math.max(0, Math.max(0, box) + above);
            return natural <= room ? 1f : room / (float) natural;
        }
    }

    /**
     * Rows scroll so the focused card always sits at the left margin (like Google TV / Apple TV),
     * so nothing is ever pushed against the screen edge where the focus ring and scale get clipped.
     */
    static final class AnchoredRow extends HorizontalScrollView {
        /** For {@link #restoreFocusAfterRefresh}: not a place of its own, but the card on the left margin. */
        static final int AT_CARD = -1;
        private View restoreTarget;
        private int restoreScrollX;
        private java.util.function.BooleanSupplier restoreAllowed;
        private boolean restoringFocus;
        AnchoredRow(Context c) { super(c); setSmoothScrollingEnabled(true); }

        /** Run once the row stops scrolling (cards that came on screen get their pictures). */
        Runnable onSettled;
        private final Runnable settle = () -> { if (onSettled != null) onSettled.run(); };

        @Override protected void onScrollChanged(int l, int t, int oldl, int oldt) {
            super.onScrollChanged(l, t, oldl, oldt);
            if (onSettled == null) return;
            removeCallbacks(settle);
            postDelayed(settle, 90);
        }

        void restoreFocusAfterRefresh(View target, int scrollX, java.util.function.BooleanSupplier allowed) {
            restoreTarget = target;
            restoreScrollX = scrollX;
            restoreAllowed = allowed;
            requestLayout();
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            View target = restoreTarget;
            boolean restore = target != null && restoreAllowed != null && restoreAllowed.getAsBoolean();
            restoreTarget = null;
            restoreAllowed = null;
            restoringFocus = restore;
            try {
                super.onLayout(changed, l, t, r, b);
                if (restore && target.isAttachedToWindow()) {
                    int max = getChildCount() == 0 ? 0 : Math.max(0, getChildAt(0).getWidth() - getWidth());
                    int x = restoreScrollX == AT_CARD ? target.getLeft() - getChildAt(0).getPaddingLeft() : restoreScrollX;
                    scrollTo(Math.max(0, Math.min(max, x)), 0);
                    boolean smooth = isSmoothScrollingEnabled();
                    setSmoothScrollingEnabled(false);
                    target.requestFocus();
                    target.requestRectangleOnScreen(new android.graphics.Rect(0, 0, target.getWidth(), target.getHeight()), true);
                    smoothScrollBy(0, 0); // Stop a pre-refresh scroll animation at the restored position.
                    setSmoothScrollingEnabled(smooth);
                }
            } finally {
                restoringFocus = false;
            }
        }

        @Override protected int computeScrollDeltaToGetChildRectOnScreen(android.graphics.Rect r) {
            if (restoringFocus) return super.computeScrollDeltaToGetChildRectOnScreen(r);
            if (getChildCount() == 0) return 0;
            int max = Math.max(0, getChildAt(0).getWidth() - getWidth());
            // The row's left padding puts the card's art on the left margin (see row()).
            int target = Math.max(0, Math.min(max, r.left - getChildAt(0).getPaddingLeft()));
            // Keep the Watchlist / For you switch whole on screen while the first title has focus.
            if (getChildAt(0) instanceof ViewGroup) {
                ViewGroup cards = (ViewGroup) getChildAt(0);
                if (cards.getChildCount() > 1 && WL_SWITCH.equals(cards.getChildAt(0).getTag())
                        && r.left <= cards.getChildAt(1).getLeft()) {
                    target = 0;
                }
            }
            return target - getScrollX();
        }
    }
}
