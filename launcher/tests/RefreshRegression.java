package com.vesper.home;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Host-JVM regression checks against the actual compiled launcher classes. No device is needed.
 * After building, run from the repository root with JDK 17+ on PATH (adjust the SDK path):
 * <pre>
 * SDK_JAR="$HOME/Library/Android/sdk/platforms/android-30/android.jar"
 * javac -cp "launcher/build/classes:$SDK_JAR" -d launcher/build/test-classes launcher/tests/RefreshRegression.java
 * java -cp "launcher/build/test-classes:launcher/build/classes:$SDK_JAR" com.vesper.home.RefreshRegression
 * </pre>
 * Activity allocation bypasses the Android stub constructor only to exercise
 * list-state methods; native focus, rendering and animation still require device/emulator QA.
 */
public final class RefreshRegression {
    private static int checks;

    public static void main(String[] args) throws Exception {
        equal(2, HomeActivity.preservedIndex(Arrays.asList("b", "c", "a"), "a", 0), "reordered CW keeps program");
        equal(1, HomeActivity.preservedIndex(Arrays.asList("a", "c", "d"), "b", 1), "removed middle uses next neighbor");
        equal(1, HomeActivity.preservedIndex(Arrays.asList("a", "b"), "c", 2), "removed last uses previous neighbor");
        equal(-1, HomeActivity.preservedIndex(new ArrayList<>(), "a", 0), "empty row has no focus target");
        equal(0, HomeActivity.preservedIndex(Arrays.asList("a", "b"), null, -1), "missing initial selection starts first");

        Nuvio.Item film = item("movie", 42, "Film");
        Nuvio.Item series = item("series", 42, "Series");
        truth(!HomeActivity.trendKey(film).equals(HomeActivity.trendKey(series)), "movie and TV IDs are distinct");
        Nuvio.Item tvAlias = item("tv", 42, "Series");
        equal(HomeActivity.trendKey(series), HomeActivity.trendKey(tvAlias), "TV type aliases normalize");
        Nuvio.Item matchedSeries = item(null, 0, "Series");
        matchedSeries.matchId = 42;
        matchedSeries.matchType = "tv";
        truth(HomeActivity.sameContinueTitle(series, matchedSeries), "CW resolved TV match uses correct namespace");
        truth(!HomeActivity.sameContinueTitle(film, matchedSeries), "CW cannot substitute TV for same-numbered film");
        Nuvio.Item sameNameSeries = item("series", 42, "Film");
        truth(!HomeActivity.sameContinueTitle(film, sameNameSeries), "same title cannot override incompatible types");
        Nuvio.Item episodeOnly = item(null, 0, " Series ");
        episodeOnly.episode = "S1 E2";
        truth(HomeActivity.sameContinueTitle(series, episodeOnly), "CW series fallback recognizes episode identity");

        Nuvio.Item a = item("movie", 1, "A");
        Nuvio.Item b = item("movie", 2, "B");
        Nuvio.Item c = item("movie", 3, "C");
        Nuvio.Item pickB = pick("movie", 2, "B");
        Nuvio.Item pickD = pick("movie", 4, "D");
        List<Nuvio.Item> merged = HomeActivity.mergedTrendItems(Arrays.asList(a, b, c), pickB);
        equal(3, merged.size(), "personal pick deduplicates matching movie");
        equal(pickB, merged.get(0), "personal pick leads merged list");
        equal(a, merged.get(1), "other title remains after insertion");

        Nuvio.Item filmPick = pick("movie", 42, "Film");
        merged = HomeActivity.mergedTrendItems(Arrays.asList(film, series, a), filmPick);
        equal(3, merged.size(), "film pick keeps same-numbered TV title");
        equal(series, merged.get(1), "TV collision title remains browsable");

        HomeActivity home = state(Arrays.asList(a, b, c), 0, pickB, true);
        invoke(home, "mergePick");
        selected(home, a, "mergePick preserves first selected title through insertion/deduplication");
        home = state(Arrays.asList(a, b, c), 1, pickB, true);
        invoke(home, "mergePick");
        selected(home, pickB, "selected title follows replacement by same-identity personal pick");
        home = state(Arrays.asList(pickB, a, c), 1, null, true);
        invoke(home, "mergePick");
        selected(home, a, "selected title survives personal pick removal");
        home = state(Arrays.asList(c, a, b), 1, pickD, true);
        Method refreshMerge = HomeActivity.class.getDeclaredMethod("mergePick", Nuvio.Item.class, int.class);
        refreshMerge.setAccessible(true);
        refreshMerge.invoke(home, b, 1);
        selected(home, b, "refresh reorder and pick insertion preserve prior selected identity");
        equal(3, get(home, "trendIdx"), "preserved title follows its new index");
        home = state(Arrays.asList(a, b), 0, null, true);
        refreshMerge.invoke(home, c, 2);
        selected(home, b, "removed trending title selects nearest remaining title");
        home = state(Arrays.asList(a, b, c), 2, pickD, false);
        invoke(home, "mergePick");
        selected(home, pickD, "untouched initial screen may start on fresh personal pick");

        home = state(Arrays.asList(c, a, b), 0, null, true);
        Method find = HomeActivity.class.getDeclaredMethod("findTrendItem", Object.class);
        find.setAccessible(true);
        equal(b, find.invoke(home, HomeActivity.trendKey(b)), "hero lookup survives list reorder");
        set(home, "displayedTrendItem", film);
        equal(film, find.invoke(home, HomeActivity.trendKey(film)), "displayed title remains resolvable after list removal");
        equal(null, find.invoke(home, HomeActivity.trendKey(series)), "removed displayed film cannot match TV collision");

        // Spotlight wordmarks survive a list refresh (new item objects arrive without logos).
        Nuvio.Item withLogo = item("series", 7, "Logo Show");
        withLogo.logo = "https://image.tmdb.org/t/p/w500/logo.png";
        home = state(Arrays.asList(withLogo, b), 0, null, true);
        invoke(home, "mergePick");
        Nuvio.Item refreshed = item("series", 7, "Logo Show");
        set(home, "trend", new ArrayList<>(Arrays.asList(b, refreshed)));
        refreshMerge.invoke(home, withLogo, 0);
        equal(withLogo.logo, refreshed.logo, "refreshed spotlight item gets its remembered logo back");
        selected(home, refreshed, "refresh keeps the shown title selected");
        Nuvio.Item filmSameId = item("movie", 7, "Logo Show");
        set(home, "trend", new ArrayList<>(Arrays.asList(filmSameId)));
        refreshMerge.invoke(home, null, 0);
        equal(null, filmSameId.logo, "a film never takes the logo of a same-numbered series");
        java.util.Map<?, ?> logos = (java.util.Map<?, ?>) get(home, "trendLogos");
        String missKey = HomeActivity.trendKey(item("movie", 99, "No Logo"));
        @SuppressWarnings("unchecked") java.util.Map<String, String> rw = (java.util.Map<String, String>) logos;
        rw.put(missKey, null);
        Method store = HomeActivity.class.getDeclaredMethod("storeTrendLogo", Nuvio.Item.class, String.class, String.class);
        store.setAccessible(true);
        store.invoke(home, item("movie", 99, "No Logo"), missKey, null);
        truth(!logos.containsKey(missKey), "a logo miss is forgotten so the title is retried later");

        dockChecks();
        settingsChecks();
        v11Checks();
        v112Checks();
        v12Checks();
        v13Checks();
        playlistChecks();
        homeAfterUpdateChecks();
        logoFitChecks();
        nuvioDeepLinkChecks();
        v133Checks();
        installCheckChecks();
        regionChecks();
        profilesChecks();
        profileHardeningChecks();
        liveVideoChecks();
        v150Checks();
        v150ReviewChecks();
        v150CodexChecks();
        v150FollowUpChecks();
        v150WhatsNewChecks();
        v150CommunityFixChecks();
        v150ThirdReviewChecks();
        v150FourthReviewChecks();
        v150AwayChecks();
        v150QaFixChecks();
        v150WatchlistChecks();
        v150Beta6Checks();
        v150FinalChecks();
        v150AddonDataChecks();
        v150WideBackdropChecks();
        v150AddonListCountChecks();
        v150ShipChecks();
        v150FinalRoundChecks();
        v150GoogleTvHomeChecks();
        v150HomeRestoreChecks();
        v150HomeChoiceChecks();
        v151GoogleTvStubChecks();
        v151PatchChecks();
        System.out.println("PASS: " + checks + " refresh regression checks");
    }

    /**
     * 1.5.1: Google TV boxes carry Android TV's launcher and recommendations service as stubs. Read from the user's
     * Chromecast HD (Google TV, Android 14, 11 Dec 2026): com.google.android.tvlauncher is installed (TVLauncherStub,
     * no activities at all) next to Google TV's launcherx, and com.google.android.tvrecommendations is a stub the
     * system keeps switched off. 1.5.0 took the stub for Google's home screen, so "Uninstall Vesper" there never got
     * past "Turn on Network debugging" (Home opens launcherx, never the stub), and "Go back" would have pointed Home
     * at a screen that doesn't exist and switched the recommendations stub on. The package and HOME lists below are
     * the Chromecast's own; what Android does with the commands can only be seen on a TV.
     */
    private static void v151GoogleTvStubChecks() {
        String pkg = "com.vesper.home", cls = pkg + ".HomeButtonService", svc = pkg + "/" + cls;
        String tvl = "com.google.android.tvlauncher", gtv = SettingsActivity.LAUNCHERX;
        String rec = "com.google.android.tvrecommendations";
        String tvlHome = tvl + "/.MainActivity", gtvHome = gtv + "/.home.HomeActivity", vesper = pkg + "/.HomeActivity";
        String other = "com.example.reader/.Service";

        // the Chromecast HD: both Google launchers installed, HOME screens as Android lists them (switched-off ones too)
        java.util.Set<String> chromecast = setOf(tvl, gtv, rec, "com.google.android.apps.tv.dreamx", pkg);
        List<String> chromecastHomes = Arrays.asList(
                "com.android.managedprovisioning/com.android.managedprovisioning.preprovisioning.PostEncryptionActivity",
                "com.google.android.tungsten.setupwraith/com.google.android.tungsten.setupwraith.MainActivity",
                gtv + "/" + gtv + ".home.HomeActivity",
                gtv + "/" + gtv + ".home.VanillaModeHomeActivity",
                "com.google.android.tungsten.setupwraith/com.google.android.tungsten.setupwraith.RecoveryActivity",
                pkg + "/" + pkg + ".HomeActivity",
                "android/com.android.internal.app.SystemUserHomeActivity",
                "com.android.tv.settings/com.android.tv.settings.system.FallbackHome");
        String home = SettingsActivity.googleHome(chromecast, chromecastHomes);
        equal(gtvHome, home, "Chromecast HD: Google TV's launcher, not Android TV's stub (1.5.0 said " + tvlHome + ")");
        equal(gtvHome, SettingsActivity.googleHome(chromecast, Arrays.asList(vesper)),
                "Google TV's launcher switched off as well: still its usual screen, not the stub's");
        equal(gtvHome, SettingsActivity.googleHome(chromecast, null), "nothing listed: Google TV's when both are installed");
        equal(tvlHome, SettingsActivity.googleHome(setOf(tvl, rec, pkg), Arrays.asList(vesper)),
                "Android TV (Shield) with its launcher's screen off: Android TV's usual screen, as before");

        // recommendations go with Android TV's launcher only
        truth(SettingsActivity.withRecommendations(tvlHome, true), "Android TV with recommendations: switched back on with its launcher");
        truth(!SettingsActivity.withRecommendations(tvlHome, false), "Android TV without them: nothing to switch on");
        truth(!SettingsActivity.withRecommendations(home, true), "Chromecast HD: the stub stays as the system keeps it");
        truth(!SettingsActivity.withRecommendations(null, true), "no Google home: none");

        // "Make Vesper your home screen" keeps Google TV's own launcher switched on, not the stub
        String make = SettingsActivity.makeHomeCommand(pkg, SettingsActivity.pkgOf(home), true, svc);
        truth(make.startsWith("pm enable " + gtv + "; cmd package set-home-activity " + vesper + ";"), "Chromecast HD: launcherx kept on");
        truth(!make.contains(tvl) && !make.contains(rec), "Chromecast HD: the stubs aren't touched");

        // Uninstall on a stock Google TV: no Network debugging (only Wireless debugging), Vesper's Home button on.
        // Android opens launcherx for Home whatever holds the HOME role (its HOME filter has priority 2), so Google's
        // home screen is already the one Home falls back to once Vesper and its Home button are gone.
        RestoreTv stock = new RestoreTv(home, gtvHome, svc);
        stock.pkgsOn.addAll(Arrays.asList(gtv, tvl, pkg));
        stock.screensOn.addAll(Arrays.asList(gtvHome, vesper));
        stock.recs = true;
        stock.adb = false;
        equal(null, SettingsActivity.restoreGoogleHome(stock, pkg, cls),
                "Chromecast HD without local ADB: Google TV's home is already Home's, Android's uninstall screen may open");
        truth(stock.ran.isEmpty(), "nothing was run");
        RestoreTv old = new RestoreTv(tvlHome, gtvHome, svc); // what 1.5.0 saw on the same TV
        old.pkgsOn.addAll(Arrays.asList(gtv, tvl, pkg));
        old.screensOn.addAll(Arrays.asList(gtvHome, vesper));
        old.adb = false;
        equal(SettingsActivity.RESTORE_NEEDS_ADB, SettingsActivity.restoreGoogleHome(old, pkg, cls),
                "(1.5.0, the stub as Google's home: asked for Network debugging the Chromecast doesn't have)");

        // Go back / Uninstall with local ADB (adb tcpip 5555 from a computer) on a Google TV where Home opens Vesper
        RestoreTv adb = new RestoreTv(home, vesper, other + ":" + svc);
        adb.pkgsOn.addAll(Arrays.asList(gtv, tvl, pkg));
        adb.screensOn.addAll(Arrays.asList(gtvHome, vesper));
        adb.recs = true; // installed, as the stub
        equal(null, SettingsActivity.restoreGoogleHome(adb, pkg, cls), "Google TV with local ADB: its launcher is back");
        equal(Arrays.asList("pm enable " + gtv + "; cmd package set-home-activity " + gtvHome
                        + "; settings put secure enabled_accessibility_services '" + other + "'"), adb.ran,
                "one command: launcherx on and Home, other services kept; no stub switched on");
        truth(!adb.pkgsOn.contains(rec), "the recommendations stub stays off");
        equal(gtvHome, adb.defaultHome(), "Home opens Google TV's launcher");

        // "Network debugging needed": Google TV's own menu path, and what works there without Network debugging
        String atv = SettingsActivity.networkDebuggingHelp(false, 30), gtvHelp = SettingsActivity.networkDebuggingHelp(true, 34);
        truth(atv.contains("Device Preferences → About") && atv.contains("turn on Network debugging"),
                "Android TV: the steps as in 1.5.0");
        equal(atv, SettingsActivity.networkDebuggingHelp(false, 34), "Android TV's steps don't depend on the version");
        truth(gtvHelp.contains("Android 13 and later") && gtvHelp.contains("Wireless debugging"),
                "Google TV 13+ (the Chromecast HD's Android 14): only Wireless debugging, said for those versions");
        equal(gtvHelp, SettingsActivity.networkDebuggingHelp(true, 33), "from Android TV 13 on");
        String oldGtv = SettingsActivity.networkDebuggingHelp(true, 31);
        truth(!oldGtv.contains("Wireless debugging") && !oldGtv.contains("Device Preferences"),
                "older Google TV (Android 10/12): no Wireless debugging menu promised, nor Android TV's path");
        truth(oldGtv.contains("Settings → System → Developer options") && oldGtv.contains("Network debugging if it's listed, otherwise USB debugging"),
                "older Google TV: whichever debugging switch it has, under System");
        truth(oldGtv.contains("adb tcpip 5555") && oldGtv.contains("use-vesper-home") && oldGtv.contains("use-original-home"),
                "older Google TV: the computer and the scripts as the fallback");
        equal(oldGtv, SettingsActivity.networkDebuggingHelp(true, 29), "Android 10 too");
        truth(gtvHelp.contains("Settings → System → About") && gtvHelp.contains("Android TV OS build")
                && !gtvHelp.contains("Device Preferences"), "Google TV: its own menu path");
        truth(gtvHelp.contains("adb tcpip 5555") && gtvHelp.contains("use-vesper-home")
                && gtvHelp.contains("use-original-home"), "Google TV: a computer once (port 5555), or the scripts");

        // the release: 1.5.0 TVs are offered 1.5.1, it installs over 1.5.0, and a patch doesn't bring What's new back
        Updater.Meta.Release patch = Updater.Meta.parseRelease("{\"tag_name\":\"latest\",\"name\":\"Vesper Home v1.5.1\","
                + "\"assets\":[{\"name\":\"VesperHome.apk\",\"size\":635683,"
                + "\"browser_download_url\":\"https://github.com/KC900/vesper-home/releases/download/latest/VesperHome.apk\"}]}");
        equal("1.5.1", patch.version, "the latest release's title gives 1.5.1");
        truth(Updater.Meta.isNewerVersion("1.5.0", patch.version), "1.5.0 offers 1.5.1");
        truth(!Updater.Meta.isNewerVersion("1.5.1", "1.5.0"), "1.5.1 doesn't offer 1.5.0");
        truth(Updater.Meta.isNewerVersion("1.5.1", "1.6.0"), "1.5.1 can offer 1.6.0");
        Set<String> key = new HashSet<>(Arrays.asList("same-release-certificate"));
        equal(null, Updater.Meta.installVerdict("com.vesper.home", 105000, key, "com.vesper.home", 105010, key),
                "same-signed 105010 may replace 105000");
        equal("1.5.0", WhatsNew.RELEASE, "1.5.1 keeps 1.5.0's notes");
        equal(WhatsNew.NOTHING, WhatsNew.decide("1.5.0", WhatsNew.RELEASE, true), "1.5.0 → 1.5.1: no What's new card");
        equal(WhatsNew.SHOW, WhatsNew.decide(null, WhatsNew.RELEASE, true), "1.4 → 1.5.1: 1.5.0's card, once");
    }

    /**
     * 1.5.1, also: the HDMI button on a TV with more than one HDMI input (a Reddit report: it always opened HDMI 4),
     * "Continue watching access" when Android won't ask (it did nothing), and Polish / Poland (GitHub issue 2).
     */
    private static void v151PatchChecks() {
        // HDMI: Android's own order can start anywhere; the viewer picks, in number order
        List<String> ids = Arrays.asList("hw4", "hw1", "hw2", "hw3");
        List<String> none = Arrays.asList(null, null, null, null);
        equal(Arrays.asList(1, 2, 3, 0), HomeActivity.hdmiChoices(ids, none, Arrays.asList("HDMI 4", "HDMI 1", "HDMI 2", "HDMI 3")),
                "four HDMI inputs in Android's order 4, 1, 2, 3: offered as 1, 2, 3, 4");
        equal(Arrays.asList(0), HomeActivity.hdmiChoices(Arrays.asList("hw1"), Arrays.asList((String) null), Arrays.asList("HDMI 1")),
                "one HDMI input: no menu, it opens");
        equal(0, HomeActivity.hdmiChoices(new ArrayList<String>(), new ArrayList<String>(), new ArrayList<String>()).size(),
                "none: nothing to open (the button says it couldn't)");
        equal(0, HomeActivity.hdmiChoices(null, null, null).size(), "no list at all: nothing");
        equal(Arrays.asList(1, 0), HomeActivity.hdmiChoices(Arrays.asList("hw10", "hw2"), Arrays.asList(null, null),
                Arrays.asList("HDMI 10", "HDMI 2")), "HDMI 2 before HDMI 10");
        equal(Arrays.asList(0, 2), HomeActivity.hdmiChoices(Arrays.asList("hw1", "cec1", "hw2"), Arrays.asList(null, "hw1", null),
                Arrays.asList("HDMI 1", "Game console", "HDMI 2")), "a device behind HDMI 1 isn't listed next to HDMI 1 itself");
        equal(Arrays.asList(0), HomeActivity.hdmiChoices(Arrays.asList("cec1"), Arrays.asList("hw9"), Arrays.asList("Game console")),
                "a device whose port isn't listed is offered");
        equal(Arrays.asList(0, 1), HomeActivity.hdmiChoices(Arrays.asList("hw2", "hw1"), Arrays.asList(null, null), Arrays.asList(null, "")),
                "inputs without names keep Android's order (the menu calls them HDMI 1, 2)");
        equal(Arrays.asList(1, 0), HomeActivity.hdmiChoices(Arrays.asList("a", "b"), Arrays.asList((String) null), Arrays.asList("Console")),
                "a short parents or names list doesn't throw (a missing name sorts first)");
        truth(HomeActivity.naturalCompare("HDMI 2", "HDMI 10") < 0, "numbers compare as numbers");
        truth(HomeActivity.naturalCompare("hdmi 3", "HDMI 3") == 0, "case doesn't count");
        truth(HomeActivity.naturalCompare("HDMI 02", "HDMI 2") == 0, "nor leading zeros");
        truth(HomeActivity.naturalCompare("HDMI", "HDMI 1") < 0, "a shorter name first");
        truth(HomeActivity.naturalCompare("HDMI 99999999999999999999", "HDMI 2") > 0, "a long number doesn't overflow");

        // Continue watching access: before, a request Android turned down without asking left the row doing nothing
        equal(SettingsActivity.CW_ALLOWED, SettingsActivity.watchNextAnswer(true, false, false, true, false), "allowed: nothing more to do");
        equal(SettingsActivity.CW_ALLOWED, SettingsActivity.watchNextAnswer(true, false, true, false, false), "allowed counts on any TV");
        equal(SettingsActivity.CW_ASKS_AGAIN, SettingsActivity.watchNextAnswer(false, true, false, true, false),
                "you pressed Deny once: Android asks again next time, no extra dialog");
        equal(SettingsActivity.CW_APP_INFO, SettingsActivity.watchNextAnswer(false, false, false, true, false),
                "Android won't ask (a second Deny, or a TV that never asks): offer Vesper's App info");
        equal(SettingsActivity.CW_NOT_HERE, SettingsActivity.watchNextAnswer(false, false, true, true, false),
                "Fire TV: says there's nothing to share instead of sending you to App info");
        equal(SettingsActivity.CW_NOT_HERE, SettingsActivity.watchNextAnswer(false, true, false, false, false),
                "an Android where App info has no TV listings permission to allow: the same");
        equal(SettingsActivity.CW_POLICY, SettingsActivity.watchNextAnswer(false, false, false, true, true),
                "turned down by the TV's administrator: says so, no App info (you can't allow it there)");
        equal(SettingsActivity.CW_POLICY, SettingsActivity.watchNextAnswer(false, true, false, true, true),
                "also when Android would otherwise ask again");
        equal(SettingsActivity.CW_ALLOWED, SettingsActivity.watchNextAnswer(true, false, false, true, true),
                "allowed counts even on a managed TV");
        equal(SettingsActivity.CW_NOT_HERE, SettingsActivity.watchNextAnswer(false, false, true, true, true),
                "Fire TV stays Fire TV");
        truth(SettingsActivity.CW_POLICY_TEXT.contains("administrator") && !SettingsActivity.CW_POLICY_TEXT.contains("App info")
                && SettingsActivity.CW_POLICY_TEXT.length() < 140, "the policy text says who decides, short enough for a toast");
        truth(SettingsActivity.CW_APP_INFO_TEXT.contains("App info") && SettingsActivity.CW_APP_INFO_TEXT.contains("Permissions"),
                "the App info text says where to go");
        truth(SettingsActivity.CW_NOT_HERE_TEXT.length() < 140 && SettingsActivity.CW_APP_INFO_TEXT.length() < 180,
                "both texts are short enough for a toast and a dialog");

        // Polish and Poland (GitHub issue 2)
        String[] lv = Streaming.LocaleCfg.LANG_VALUES, ll = Streaming.LocaleCfg.LANG_LABELS;
        String[] rv = Streaming.LocaleCfg.REGION_VALUES, rl = Streaming.LocaleCfg.REGION_LABELS;
        equal(lv.length, ll.length, "every language still has a label");
        equal(rv.length, rl.length, "every region has a label");
        equal(rv.length, new HashSet<>(Arrays.asList(rv)).size(), "no region listed twice");
        truth(Arrays.asList(lv).contains("pl-PL"), "Content language offers Polish");
        equal("Polski", Streaming.LocaleCfg.languageDisplayName("pl-PL"), "in its own name");
        truth(Arrays.asList(rv).contains("PL"), "Content region offers Poland");
        equal("Poland", Streaming.LocaleCfg.countryName("PL"), "named Poland");
        equal("Poland", Streaming.LocaleCfg.countryPhrase("PL"), "titles \"from Poland\"");
        equal("pl-PL", Streaming.LocaleCfg.resolveLanguage("", "pl", "PL"), "a TV in Polish gets Polish on Auto");
        equal("pl-PL", Streaming.LocaleCfg.resolveLanguage("", "pl", "GB"), "Polish in another country: still pl-PL");
        equal("pl-PL", Streaming.LocaleCfg.resolveLanguage("pl-PL", "en", "US"), "a pick wins over the TV's language");
        truth(Streaming.LocaleCfg.madeHereLanguage("pl-PL", "PL") == null, "Polish in Poland keeps all of its titles");
        equal("pl,en,null", Streaming.LocaleCfg.logoLanguages("pl-PL"), "Polish logos first, English ones as a fallback");
        equal("PL", Streaming.LocaleCfg.resolveRegion("PL", "BE", "US"), "a region pick wins");
        truth(Streaming.LocaleCfg.wantsLocal("PL"), "Poland gets local picks");
        equal("Auto", ll[0], "Auto stays first");
        equal("", rv[0], "and Auto region too");
    }

    /** Release gates: real pool rejection, live switch colour, and 1.4-compatible restore/update decisions. */
    private static void v150ShipChecks() throws Exception {
        String[][] oldSettings = {
                {"theme", "s"}, {"watchlist_v1", "s"}, {"profiles_v1", "s"},
                {"profile_active", "s"}, {"pl_url", "s"}, {"pl_guide_url", "s"},
                {"tmdb_key", "s"}, {"wx_city", "s"}, {"wx_manual", "b"},
                {"weather", "b"}, {"art_colours", "b"}, {"cinema_dock", "b"},
                {"ambient_min", "i"}, {"poster_labels", "i"}, {"edge", "i"},
                {"wx_lat", "l"}, {"wx_lon", "l"}, {"guide_fav", "ss"},
                {"hide_com.example.app", "b"}, {"pin_com.example.app", "b"},
                {"cat_com.example.app", "s"}, {"guide_cat_be", "s"}, {"guide_lang_be", "s"},
                {"svc_hide_example", "b"}, {"svc_pin_example", "b"}
        };
        truth(Backup.Policy.isValidHeader("vesper-home-backup", 1), "1.4 backup header is still accepted");
        for (String[] old : oldSettings) {
            truth(Backup.Policy.typeFits(old[0], old[1], null), "1.4 type accepted on a clean TV: " + old[0]);
            truth(!Backup.Policy.typeFits(old[0], "s".equals(old[1]) ? "i" : "s", null),
                    "wrong type rejected even when optional setting is absent: " + old[0]);
        }
        truth(!Backup.Policy.shouldExportSharedKey(Addons.P_LIST, false), "1.5 add-on credentials excluded by default");
        truth(Backup.Policy.shouldExportSharedKey(Addons.P_LIST, true), "1.5 add-on credentials require explicit opt-in");
        truth(!Backup.Policy.shouldExportSharedKey(Wallpapers.P_REV, true), "wallpaper revision is never exported");
        truth(Backup.Policy.typeFits("future_unknown_key", "l", null), "unrecognised future settings stay compatible");

        String digest = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
        String release = "{\"tag_name\":\"latest\",\"name\":\"Vesper Home v1.5.0\",\"assets\":[{"
                + "\"name\":\"VesperHome.apk\",\"size\":627491,\"digest\":\"sha256:" + digest + "\","
                + "\"browser_download_url\":\"https://github.com/KC900/vesper-home/releases/download/latest/VesperHome.apk\"}]}";
        Updater.Meta.Release next = Updater.Meta.parseRelease(release);
        equal("1.5.0", next.version, "retitling permanent latest release is enough for the 1.4 updater");
        truth(Updater.Meta.isNewerVersion("1.4.0", next.version), "1.4 offers 1.5");
        equal(digest, next.sha256, "replacement asset's digest is parsed");
        equal(627491L, next.size, "replacement asset's size is parsed");
        Set<String> signer = new HashSet<>(Arrays.asList("same-release-certificate"));
        equal(null, Updater.Meta.installVerdict("com.vesper.home", 104000, signer,
                "com.vesper.home", 105000, signer), "same-signed 105000 may replace 104000");
        truth(Updater.Meta.isNewerVersion("1.5.0", "1.6.0"), "1.5 can offer the next minor release");
        equal(WhatsNew.SHOW, WhatsNew.decide(null, "1.5.0", true), "existing 1.4 installation sees new notes");
        equal(WhatsNew.NOTHING, WhatsNew.decide("1.5.0", "1.5.0", true), "acknowledged notes stay dismissed");
        equal(null, Watchlist.storedImdb("tmdb:0", 0), "legacy id-less Watchlist entry stays available for lookup");

        int oldTheme = V.themeAccent;
        Integer oldArt = V.artAccent;
        try {
            SettingsActivity settings = (SettingsActivity) allocateForShipCheck(SettingsActivity.class);
            MapPrefs prefs = new MapPrefs();
            setForShipCheck(settings, "prefs", prefs);
            setForShipCheck(settings, "accent", 0xFFFF6B6B); // the old cached artwork colour
            Method fill = SettingsActivity.class.getDeclaredMethod("switchFill");
            fill.setAccessible(true);
            V.themeAccent = 0xFF8FD3FF;
            V.artAccent = 0xFFFF6B6B;
            prefs.edit().putBoolean("art_colours", true).commit();
            equal(0xFFFF6B6B, fill.invoke(settings), "switch uses the current artwork colour");
            prefs.edit().putBoolean("art_colours", false).commit();
            equal(V.vivid(0xFF8FD3FF), fill.invoke(settings), "turning artwork colours off uses the theme immediately (made clear)");
            V.artAccent = 0xFF5EF0C2;
            prefs.edit().putBoolean("art_colours", true).commit();
            equal(0xFF5EF0C2, fill.invoke(settings), "new artwork colour replaces Settings' cached accent");
            V.artAccent = null;
            V.themeAccent = 0xFFB9BEC7;
            equal(0xFFFFA45C, fill.invoke(settings), "Mono after a profile/theme change still has a coloured switch");
        } finally {
            V.themeAccent = oldTheme;
            V.artAccent = oldArt;
        }

        PhoneSetup owner = (PhoneSetup) allocateForShipCheck(PhoneSetup.class);
        Set<java.net.Socket> active = new HashSet<>();
        setForShipCheck(owner, "activeSockets", active);
        java.lang.reflect.Constructor<?> ctor = Class.forName("com.vesper.home.PhoneSetup$ConnTask")
                .getDeclaredConstructor(PhoneSetup.class, java.net.Socket.class);
        ctor.setAccessible(true);
        java.net.Socket rejected = new java.net.Socket();
        active.add(rejected); // acceptLoop registers it before the pool admits or rejects it
        Runnable task = (Runnable) ctor.newInstance(owner, rejected);
        java.util.concurrent.ThreadPoolExecutor pool = PhoneSetup.newConnPool("ship-rejection-check");
        pool.setCorePoolSize(1);
        pool.setMaximumPoolSize(1);
        java.util.concurrent.CountDownLatch started = new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.CountDownLatch releaseGate = new java.util.concurrent.CountDownLatch(1);
        try {
            pool.execute(() -> {
                started.countDown();
                try { releaseGate.await(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            });
            truth(started.await(5, java.util.concurrent.TimeUnit.SECONDS), "pool worker is held deterministically");
            for (int i = 0; i < 64; i++) pool.execute(() -> {});
            pool.execute(task);
            truth(rejected.isClosed(), "pool rejection closes the connection");
            truth(active.isEmpty(), "pool rejection also removes the connection from the active set");
        } finally {
            releaseGate.countDown();
            pool.shutdownNow();
            rejected.close();
            truth(pool.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS), "rejection check leaves no worker running");
        }
    }

    private static Object allocateForShipCheck(Class<?> type) throws Exception {
        Class<?> uc = Class.forName("sun.misc.Unsafe");
        Field singleton = uc.getDeclaredField("theUnsafe");
        singleton.setAccessible(true);
        return uc.getMethod("allocateInstance", Class.class).invoke(singleton.get(null), type);
    }

    private static void setForShipCheck(Object owner, String name, Object value) throws Exception {
        Field field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(owner, value);
    }

    private static void v150FinalRoundChecks() throws Exception {
        String input = "{\"name\":\"中😀\",\"videos\":[1]}";
        String expected = "{\"name\":\"中😀\",\"videos\":null}";
        int keptBytes = expected.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
        java.io.ByteArrayInputStream splitUtf8 = new java.io.ByteArrayInputStream(input.getBytes(java.nio.charset.StandardCharsets.UTF_8)) {
            @Override public synchronized int read(byte[] b, int off, int len) {
                return super.read(b, off, Math.min(len, 1));
            }
        };
        equal(expected, Stremio.Trim.read(splitUtf8, "videos", keptBytes, 1024),
                "catalog UTF-8 and surrogate pairs survive one-byte input buffers at the exact byte cap");
        try {
            Stremio.Trim.read(new java.io.StringReader(input), "videos", keptBytes - 1);
            throw new AssertionError("a non-Latin catalog must obey the retained byte cap, not a character cap");
        } catch (Stremio.Failure expectedFailure) {
            truth(!expectedFailure.temporary, "retained UTF-8 over the cap is a permanent size failure");
        }
        truth(!Backup.Policy.shouldExportSharedKey(SettingsActivity.P_LAST_PAGE, true), "last Settings page is not exported");
        truth(!Backup.Policy.shouldRestoreKey(SettingsActivity.P_LAST_PAGE), "last Settings page is ignored on restore too");
        truth(Backup.Policy.shouldRestoreKey("theme") && Backup.Policy.shouldRestoreKey("watchlist_v1"),
                "ignoring navigation history does not drop 1.4 personal settings");
        // Execute the real restore writer/validator with JSON object doubles; android.jar cannot parse JSON here.
        org.json.JSONObject stored = shipJson("settings_page", shipJson("t", "s", "v", "look"),
                "theme", shipJson("t", "s", "v", "ember"));
        MapPrefs restored = new MapPrefs();
        android.content.SharedPreferences.Editor editor = restored.edit();
        Method write = Backup.class.getDeclaredMethod("applyTypedObject", org.json.JSONObject.class,
                android.content.SharedPreferences.Editor.class);
        write.setAccessible(true);
        write.invoke(null, stored, editor);
        editor.commit();
        truth(!restored.contains(SettingsActivity.P_LAST_PAGE), "the actual restore writer skips Settings navigation history");
        equal("ember", restored.getString("theme", null), "the actual restore writer keeps a 1.4-style theme value");
        Method validate = Backup.class.getDeclaredMethod("checkStore", org.json.JSONObject.class, java.util.Map.class);
        validate.setAccessible(true);
        try {
            validate.invoke(null, shipJson("weather", shipJson("t", "i", "v", 1)), java.util.Collections.emptyMap());
            throw new AssertionError("the actual restore validator must reject a wrong type on a clean TV");
        } catch (java.lang.reflect.InvocationTargetException invalid) {
            truth(invalid.getCause() instanceof IllegalArgumentException, "restore validation refuses the store before writing it");
        }
        final List<String> events = new ArrayList<>();
        HomeActivity.BackdropSource<String> missing = new HomeActivity.BackdropSource<String>() {
            public boolean cached(String url) { return false; }
            public String load(String url) {
                events.add("load:" + url);
                if ("wide".equals(url)) return null;
                return "poster";
            }
            public void show(String picture) { events.add("show:" + picture); }
        };
        truth(!HomeActivity.backdropPictures("wide", "poster", true, missing), "a missing optional backdrop keeps the poster");
        equal(Arrays.asList("load:wide", "load:poster", "show:poster"), events, "the backdrop is tried first; the poster only when there is none (no blocky flash)");
        events.clear();
        truth(HomeActivity.backdropPictures("wide", "poster", true, new HomeActivity.BackdropSource<String>() {
            public boolean cached(String url) { return false; }
            public String load(String url) { events.add("load:" + url); return url; }
            public void show(String picture) { events.add("show:" + picture); }
        }), "a backdrop that loads is found");
        equal(Arrays.asList("load:wide", "show:wide"), events, "a backdrop fetched now replaces nothing: the poster is never shown first");
        HomeActivity.BackdropFailures failures = new HomeActivity.BackdropFailures();
        failures.record("wide", 100, false);
        events.clear();
        truth(!failures.retry("wide", 101), "a failed optional backdrop is not retried on every visit");
        HomeActivity.backdropPictures("wide", "poster", failures.retry("wide", 101), missing);
        equal(Arrays.asList("load:poster", "show:poster"), events, "negative cache skips the network and keeps the poster");
        truth(failures.retry("wide", 100 + HomeActivity.BackdropFailures.RETRY_MS), "the optional backdrop retries after five minutes");
        failures.record("wide", 200, true);
        truth(failures.retry("wide", 201), "a successful backdrop clears its failure");
        for (int i = 0; i < 80; i++) failures.record("wide" + i, 300, false);
        equal(48, failures.size(), "optional backdrop failures remain bounded");
        events.clear();
        HomeActivity.backdropPictures("wide", "poster", false, new HomeActivity.BackdropSource<String>() {
            public boolean cached(String url) { return true; }
            public String load(String url) { events.add("load:" + url); return "wide"; }
            public void show(String picture) { events.add("show:" + picture); }
        });
        equal(Arrays.asList("load:wide", "show:wide"), events, "an already cached backdrop does not flash the poster");
    }

    private static org.json.JSONObject shipJson(Object... entries) throws Exception {
        ShipJsonObject obj = (ShipJsonObject) allocateForShipCheck(ShipJsonObject.class);
        obj.values = new java.util.LinkedHashMap<>();
        for (int i = 0; i < entries.length; i += 2) obj.values.put((String) entries[i], entries[i + 1]);
        return obj;
    }

    /** A controlled object double, not a JSON parser; constructor bypass avoids android.jar's Stub! constructor. */
    private static final class ShipJsonObject extends org.json.JSONObject {
        java.util.Map<String, Object> values;
        @Override public java.util.Iterator<String> keys() { return values.keySet().iterator(); }
        @Override public Object opt(String key) { return values.get(key); }
        @Override public org.json.JSONObject optJSONObject(String key) {
            Object value = values.get(key);
            return value instanceof org.json.JSONObject ? (org.json.JSONObject) value : null;
        }
        @Override public String optString(String key, String fallback) {
            Object value = values.get(key);
            return value instanceof String ? (String) value : fallback;
        }
    }

    /**
     * 1.5.0: Device & storage's home screen actions on Google TV (launcherx, an onn. box) as well as Android TV.
     * Google TV has no com.google.android.tvlauncher, and Android 13+ keeps a sideloaded app's accessibility service
     * off as a "restricted setting" until local ADB allows it.
     */
    private static void v150GoogleTvHomeChecks() {
        String pkg = "com.vesper.home", tvl = "com.google.android.tvlauncher", gtv = SettingsActivity.LAUNCHERX;
        String rec = "com.google.android.tvrecommendations";
        String svc = pkg + "/" + pkg + ".HomeButtonService", other = "com.example.reader/.Service";

        // which Google home screen the TV has, as Android lists it (the Shield's list, read from the TV)
        List<String> shield = Arrays.asList(tvl + "/" + tvl + ".MainActivity", pkg + "/" + pkg + ".HomeActivity",
                "com.android.tv.settings/com.android.tv.settings.system.FallbackHome");
        equal(tvl + "/.MainActivity", SettingsActivity.googleHome(setOf(tvl, rec, pkg), shield),
                "Android TV (Shield): Android TV's launcher, as before");
        List<String> googleTv = Arrays.asList(pkg + "/" + pkg + ".HomeActivity", gtv + "/" + gtv + ".home.HomeActivity");
        equal(gtv + "/.home.HomeActivity", SettingsActivity.googleHome(setOf(gtv, pkg), googleTv),
                "Google TV: its own launcher, not Android TV's (which it doesn't have)");
        equal(gtv + "/.home.HomeActivity", SettingsActivity.googleHome(setOf(gtv, pkg), Arrays.asList(pkg + "/.HomeActivity")),
                "Google TV's launcher switched off (Android lists no screen for it): its usual screen");
        equal(gtv + "/.coreapp.MainActivity", SettingsActivity.googleHome(setOf(gtv),
                Arrays.asList(gtv + "/" + gtv + ".coreapp.MainActivity")), "the screen Android lists wins over the usual one");
        equal(tvl + "/.MainActivity", SettingsActivity.googleHome(setOf(gtv, tvl), Arrays.asList(gtv + "/.home.HomeActivity",
                tvl + "/.MainActivity")), "both listed (not seen on a real TV; the Chromecast HD lists only Google TV's): Android TV's, as before");
        equal(null, SettingsActivity.googleHome(setOf(pkg, "com.example.launcher"), Arrays.asList("com.example.launcher/.Main")),
                "neither Google home: none, so pm is never asked about a package the TV doesn't have");
        equal(null, SettingsActivity.googleHome(null, null), "nothing known: none");
        equal("a.b/.C", SettingsActivity.shortComponent("a.b/a.b.C"), "component in short form");
        equal("a.b/.C", SettingsActivity.shortComponent("a.b/.C"), "short form stays");
        equal("a.b/a.bc.D", SettingsActivity.shortComponent("a.b/a.bc.D"), "a class outside the package stays whole");
        equal("a.b/x.C", SettingsActivity.shortComponent("a.b/x.C"), "another package's class stays whole");
        equal("broken", SettingsActivity.shortComponent("broken"), "no slash: as it is");

        // "Make Vesper your home screen"
        String a11y = other + ":" + svc;
        equal("pm enable " + tvl + "; cmd package set-home-activity " + pkg + "/.HomeActivity"
                        + "; settings put secure enabled_accessibility_services '" + a11y + "'"
                        + "; settings put secure accessibility_enabled 1"
                        + "; am start -a android.intent.action.MAIN -c android.intent.category.HOME -p " + pkg,
                SettingsActivity.makeHomeCommand(pkg, tvl, false, a11y), "Android TV (Shield, Android 11): the same command as 1.4");
        String gtv14 = SettingsActivity.makeHomeCommand(pkg, gtv, true, a11y);
        truth(gtv14.startsWith("pm enable " + gtv + "; cmd package set-home-activity " + pkg + "/.HomeActivity"),
                "Google TV keeps its own launcher switched on, then makes Vesper the home screen");
        truth(!gtv14.contains(tvl) && !gtv14.contains(rec), "Google TV: no Android TV package for pm to call unknown");
        int allow = gtv14.indexOf("; appops set " + pkg + " ACCESS_RESTRICTED_SETTINGS allow;");
        int on = gtv14.indexOf("settings put secure enabled_accessibility_services '" + a11y + "'");
        truth(allow > 0 && on > allow, "Android 13+: the restricted setting is allowed before the Home button service is switched on");
        truth(gtv14.endsWith("; settings put secure accessibility_enabled 1"
                + "; am start -a android.intent.action.MAIN -c android.intent.category.HOME -p " + pkg), "then on, and Home opened");
        truth(!SettingsActivity.makeHomeCommand(pkg, gtv, false, a11y).contains("appops"),
                "Android 12 and older (no restricted settings, no such app op): not asked");
        truth(SettingsActivity.makeHomeCommand(pkg, null, false, svc).startsWith("cmd package set-home-activity " + pkg + "/.HomeActivity;"),
                "a TV without Google's home screens: nothing to switch on");
        String injected = "x'; reboot; '";
        truth(SettingsActivity.makeHomeCommand(pkg, gtv, true, injected).contains(
                "enabled_accessibility_services " + SettingsActivity.shellQuote(injected) + ";")
                && SettingsActivity.shellQuote(injected).equals("'x'\\''; reboot; '\\'''"),
                "the accessibility list stays one quoted argument");

        // "Go back to the Google TV home screen" and "Uninstall Vesper" (which adds its own Home press / uninstall)
        equal("pm enable " + tvl + "; pm enable " + rec + "; cmd package set-home-activity " + tvl + "/.MainActivity"
                        + "; settings put secure enabled_accessibility_services '" + other + "'",
                SettingsActivity.googleHomeCommand(tvl + "/.MainActivity", false, true, other), "Android TV (Shield): the same command as 1.4");
        equal("pm enable " + tvl + "; pm enable " + rec + "; cmd package set-home-activity " + tvl + "/.MainActivity"
                        + "; settings delete secure enabled_accessibility_services; settings put secure accessibility_enabled 0",
                SettingsActivity.googleHomeCommand(tvl + "/.MainActivity", false, true, ""), "Android TV, Vesper's the only service: as 1.4");
        equal("pm enable " + gtv + "; cmd package set-home-activity " + gtv + "/.home.HomeActivity"
                        + "; settings delete secure enabled_accessibility_services; settings put secure accessibility_enabled 0",
                SettingsActivity.googleHomeCommand(gtv + "/.home.HomeActivity", false, false, ""),
                "Google TV: back to its own launcher, no recommendations package, the last service gone");
    }

    /**
     * 1.5.0: "Uninstall Vesper" and "Go back to the Google TV home screen" only count Google's home screen as back
     * when Home really opens it. Runs the production restore (SettingsActivity.restoreGoogleHome) against a
     * controlled TV double; Android's own package manager and role handling can only be checked on a TV.
     */
    private static void v150HomeRestoreChecks() {
        String pkg = "com.vesper.home", cls = pkg + ".HomeButtonService", svc = pkg + "/" + cls;
        String tvl = "com.google.android.tvlauncher", gtv = SettingsActivity.LAUNCHERX;
        String tvlHome = tvl + "/.MainActivity", gtvHome = gtv + "/.home.HomeActivity", vesper = pkg + "/.HomeActivity";
        String other = "com.example.reader/.Service", chooser = "android/com.android.internal.app.ResolverActivity";

        // what counts as back
        truth(SettingsActivity.googleHomeRestored(gtvHome, gtvHome), "Home opens Google TV's home screen: back");
        truth(SettingsActivity.googleHomeRestored(gtv + "/.home.OtherHome", gtvHome), "another screen of the same Google home: back");
        truth(!SettingsActivity.googleHomeRestored(vesper, gtvHome), "Vesper still Home: not back");
        truth(!SettingsActivity.googleHomeRestored(chooser, gtvHome), "Android's chooser: not back");
        truth(!SettingsActivity.googleHomeRestored("com.android.tv.settings/.system.FallbackHome", tvlHome),
                "Settings' fallback screen: not back");
        truth(!SettingsActivity.googleHomeRestored(null, tvlHome), "no Home at all: not back");
        truth(!SettingsActivity.googleHomeRestored(tvlHome, null), "no Google home to compare with: not back");
        truth(!SettingsActivity.googleHomeRestored("com.example.launcher/.Main", tvlHome), "another launcher: not Google's");
        truth(SettingsActivity.homeListed(gtvHome, Arrays.asList(vesper, gtv + "/" + gtv + ".home.HomeActivity")),
                "a HOME screen Android lists in long form is found");
        truth(!SettingsActivity.homeListed(gtvHome, Arrays.asList(vesper)), "a switched-off screen isn't listed");
        equal(gtv, SettingsActivity.pkgOf(gtvHome), "package of a component");
        equal(null, SettingsActivity.pkgOf("broken"), "no package without a slash");

        // Android TV (the Shield): everything on; the 1.4 command, Google's home back, other services kept
        RestoreTv shield = new RestoreTv(tvlHome, vesper, other + ":" + svc);
        shield.pkgsOn.addAll(Arrays.asList(tvl, pkg));
        shield.screensOn.addAll(Arrays.asList(tvlHome, vesper));
        shield.recs = true;
        equal(null, SettingsActivity.restoreGoogleHome(shield, pkg, cls), "Android TV: Google's home screen is back, uninstall may go on");
        equal(Arrays.asList("pm enable " + tvl + "; pm enable com.google.android.tvrecommendations; cmd package set-home-activity "
                + tvlHome + "; settings put secure enabled_accessibility_services '" + other + "'"), shield.ran,
                "Android TV: one command, the same as 1.4 (its home screen is on, so nothing more)");
        equal(tvlHome, shield.defaultHome(), "Home opens Android TV's launcher");
        equal(other, shield.a11y, "the other accessibility service stays on");
        equal("1", shield.a11yOn, "accessibility stays on for it");

        // Google TV with its package on but its HOME screen switched off: the screen is switched on too
        RestoreTv off = new RestoreTv(gtvHome, vesper, svc);
        off.pkgsOn.addAll(Arrays.asList(gtv, pkg));
        off.screensOn.add(vesper);
        truth(off.pkgsOn.contains(gtv) && !off.homeOn(gtvHome), "set-up: package on, its HOME screen off");
        equal(null, SettingsActivity.restoreGoogleHome(off, pkg, cls), "screen switched back on: Google TV's home screen is back");
        truth(off.ran.size() == 1 && off.ran.get(0).startsWith("pm enable " + gtv + "; pm enable " + gtvHome + "; cmd package set-home-activity "),
                "the HOME screen is switched on before it's made the default");
        equal(gtvHome, off.defaultHome(), "Home opens Google TV's launcher");
        equal(null, off.a11y, "Vesper's service was the only one: the list is cleared");
        equal("0", off.a11yOn, "and accessibility is off again, as before Vesper");

        // the screen can't be switched back on: the package alone is on, and that must not let Vesper go
        RestoreTv stuck = new RestoreTv(gtvHome, vesper, other + ":" + svc);
        stuck.pkgsOn.addAll(Arrays.asList(gtv, pkg));
        stuck.screensOn.add(vesper);
        stuck.screenLocked = true;
        equal(SettingsActivity.RESTORE_FAILED, SettingsActivity.restoreGoogleHome(stuck, pkg, cls),
                "package on but its HOME screen still off: refused, Vesper stays installed");
        truth(stuck.pkgsOn.contains(gtv) && vesper.equals(stuck.defaultHome()),
                "(the package-only check 1.5's first fix used would have said yes here; Home still opens Vesper)");
        equal(1, stuck.settles, "looked again once after a moment before refusing");
        equal(other, stuck.a11y, "other services are kept even when the restore fails");

        // Android switches the default a moment after the command returns: the first look still sees Vesper, the
        // second (after the pause) sees Google's, and that's the one that counts
        RestoreTv late = new RestoreTv(tvlHome, vesper, other + ":" + svc);
        late.pkgsOn.addAll(Arrays.asList(tvl, pkg));
        late.screensOn.addAll(Arrays.asList(tvlHome, vesper));
        late.homeLate = true;
        equal(null, SettingsActivity.restoreGoogleHome(late, pkg, cls),
                "Google's home screen arrives after a moment: the second look sees it, uninstall may go on");
        equal(Arrays.asList(vesper, tvlHome), late.looks, "looked twice: Vesper right after the command, Google's after the pause");
        equal(1, late.settles, "paused once, between the two looks");
        equal(other, late.a11y, "the other accessibility service stays on");

        // the default can't be changed (Android refuses set-home-activity)
        RestoreTv refused = new RestoreTv(tvlHome, vesper, svc);
        refused.pkgsOn.addAll(Arrays.asList(tvl, pkg));
        refused.screensOn.addAll(Arrays.asList(tvlHome, vesper));
        refused.homeLocked = true;
        equal(SettingsActivity.RESTORE_FAILED, SettingsActivity.restoreGoogleHome(refused, pkg, cls),
                "everything on, but Home still opens Vesper: refused");

        // Home falls to Android's chooser (no default): not a working Home for an uninstall
        RestoreTv chooserTv = new RestoreTv(gtvHome, null, svc);
        chooserTv.pkgsOn.addAll(Arrays.asList(gtv, pkg));
        chooserTv.screensOn.addAll(Arrays.asList(gtvHome, vesper));
        chooserTv.homeLocked = true;
        equal(chooser, chooserTv.defaultHome(), "set-up: Home opens Android's chooser");
        equal(SettingsActivity.RESTORE_FAILED, SettingsActivity.restoreGoogleHome(chooserTv, pkg, cls), "the chooser doesn't count: refused");

        // neither Google home screen: nothing is run, nothing changes, and it says why
        RestoreTv neither = new RestoreTv(null, vesper, other + ":" + svc);
        neither.pkgsOn.add(pkg);
        neither.screensOn.add(vesper);
        equal(SettingsActivity.NO_GOOGLE_HOME, SettingsActivity.restoreGoogleHome(neither, pkg, cls), "no Google home screen: refused, with why");
        truth(neither.ran.isEmpty() && (other + ":" + svc).equals(neither.a11y), "and no command was sent");

        // local ADB off: refused unless Google's home screen is already the Home
        RestoreTv noAdb = new RestoreTv(tvlHome, vesper, svc);
        noAdb.pkgsOn.addAll(Arrays.asList(tvl, pkg));
        noAdb.screensOn.addAll(Arrays.asList(tvlHome, vesper));
        noAdb.adb = false;
        equal(SettingsActivity.RESTORE_NEEDS_ADB, SettingsActivity.restoreGoogleHome(noAdb, pkg, cls), "no local ADB: asks for Network debugging");
        equal(0, noAdb.settles, "nothing ran, so nothing to wait for");
        noAdb.role = tvlHome; // put back some other way (Android's own settings, a script)
        equal(null, SettingsActivity.restoreGoogleHome(noAdb, pkg, cls), "already back without local ADB: uninstall may go on");

        // the command on its own
        equal("pm enable " + gtv + "; pm enable " + gtvHome + "; cmd package set-home-activity " + gtvHome
                        + "; settings put secure enabled_accessibility_services '" + other + "'",
                SettingsActivity.googleHomeCommand(gtvHome, true, false, other), "Google TV, screen off: the screen too, other services kept");
    }

    /**
     * A TV for SettingsActivity.restoreGoogleHome: switched-on packages and HOME screens, the default Home and the
     * accessibility settings, changed by the shell commands it's sent the way Android would. A controlled double:
     * what Android does with them can only be seen on a TV.
     */
    private static final class RestoreTv implements SettingsActivity.HomeTv {
        final Set<String> pkgsOn = new HashSet<>(), screensOn = new HashSet<>();
        final List<String> ran = new ArrayList<>();
        final String google;
        final List<String> looks = new ArrayList<>(); // every defaultHome() answer, in order
        String role, a11y, a11yOn = "1", lateRole;
        boolean adb = true, recs, screenLocked, homeLocked, homeLate;
        int settles;

        RestoreTv(String google, String role, String a11y) {
            this.google = google;
            this.role = role;
            this.a11y = a11y;
        }

        @Override public String googleHome() { return google; }
        @Override public boolean homeOn(String c) { return pkgsOn.contains(SettingsActivity.pkgOf(c)) && screensOn.contains(c); }
        @Override public boolean recommendations() { return recs; }
        @Override public String a11yServices() { return a11y; }
        /** The pause: a default Android accepted late ({@code homeLate}) takes effect now. */
        @Override public void settle() {
            settles++;
            if (lateRole != null) {
                role = lateRole;
                lateRole = null;
            }
        }

        /** Home opens the default when Android can open it, else its chooser. */
        @Override public String defaultHome() {
            String home = role != null && homeOn(role) ? role : "android/com.android.internal.app.ResolverActivity";
            looks.add(home);
            return home;
        }

        @Override public String run(String command) {
            if (!adb) return null;
            ran.add(command);
            for (String part : command.split("; ")) {
                if (part.startsWith("pm enable ")) {
                    String what = part.substring("pm enable ".length());
                    if (what.indexOf('/') < 0) pkgsOn.add(what);
                    else if (!screenLocked) screensOn.add(what);
                } else if (part.startsWith("cmd package set-home-activity ")) {
                    String c = part.substring("cmd package set-home-activity ".length());
                    // Android won't make a switched-off screen the default; homeLate: it does, but after the pause
                    if (!homeLocked && homeOn(c)) {
                        if (homeLate) lateRole = c;
                        else role = c;
                    }
                } else if (part.startsWith("settings put secure enabled_accessibility_services ")) {
                    String v = part.substring("settings put secure enabled_accessibility_services ".length());
                    a11y = v.startsWith("'") && v.endsWith("'") ? v.substring(1, v.length() - 1) : v;
                } else if (part.equals("settings delete secure enabled_accessibility_services")) {
                    a11y = null;
                } else if (part.startsWith("settings put secure accessibility_enabled ")) {
                    a11yOn = part.substring("settings put secure accessibility_enabled ".length());
                }
            }
            return "";
        }
    }

    /**
     * 1.5.0: the Home screen row on a TV whose own launcher keeps priority for Home (the Shield, 11 Dec: Vesper held
     * the HOME role, yet Android resolved Home to Google's launcher and Vesper's Home button caught the press). The
     * decisions are run here; what Android reports for the role and for Home can only be seen on a TV.
     */
    private static void v150HomeChoiceChecks() {
        String tvlHome = "com.google.android.tvlauncher/.MainActivity", vesper = "com.vesper.home/.HomeActivity";

        // what the row says and offers
        equal("Vesper", SettingsActivity.homeScreenLabel(true, false), "Android opens Vesper for Home: Vesper");
        equal("Vesper (Home button)", SettingsActivity.homeScreenLabel(false, true), "the Shield: Vesper, through its Home button");
        equal("Google TV", SettingsActivity.homeScreenLabel(false, false), "neither: Google TV");
        equal("Vesper", SettingsActivity.homeScreenLabel(true, true), "both: Vesper (Android opens it; the Home button is only a backup)");
        truth(SettingsActivity.offersGoBack(false, true), "the Shield (Home button, Google's launcher still first): offers Go back");
        truth(SettingsActivity.offersGoBack(true, false), "Android opens Vesper for Home: offers Go back");
        truth(!SettingsActivity.offersGoBack(false, false), "Home brings up Google's: offers Make Vesper your home screen");
        for (boolean opens : new boolean[] {false, true}) for (boolean button : new boolean[] {false, true}) {
            truth(SettingsActivity.offersGoBack(opens, button) == !"Google TV".equals(SettingsActivity.homeScreenLabel(opens, button)),
                    "the row offers to change what its label shows (" + opens + ", " + button + ")");
        }

        // "Make Vesper your home screen"
        truth(SettingsActivity.madeVesperHome(true, true),
                "the Shield after Make: Vesper is the home app and its Home button is on, though Google's launcher still answers Home");
        truth(!SettingsActivity.madeVesperHome(false, true), "the home app didn't change: not done");
        truth(!SettingsActivity.madeVesperHome(true, false), "the Home button stayed off: not done");
        equal("Android didn't make Vesper the home app on this device", SettingsActivity.madeHomeFailure(false),
                "says the home app didn't change");
        equal("Vesper is the home app now, but Android kept its Home button (Accessibility) off", SettingsActivity.madeHomeFailure(true),
                "says the Home button is what didn't take");

        // "Go back to the Google TV home screen"
        truth(SettingsActivity.wentBackToGoogle(tvlHome, tvlHome, false, false),
                "Home opens Google's, Google's is the home app again and Vesper's service is gone: done");
        truth(!SettingsActivity.wentBackToGoogle(tvlHome, tvlHome, true, false),
                "the Shield with Vesper still the home app: not done, though Google's launcher answers Home there anyway");
        truth(!SettingsActivity.wentBackToGoogle(tvlHome, tvlHome, false, true), "Vesper's Home button still listed: not done");
        truth(!SettingsActivity.wentBackToGoogle(vesper, tvlHome, false, false), "Home still opens Vesper: not done");
        truth(!SettingsActivity.wentBackToGoogle("android/com.android.internal.app.ResolverActivity", tvlHome, false, false),
                "Android's chooser: not done");
    }

    /** 1.5.0: "What's new" once after an update, never after a first install, and notes that fit the card. */
    private static void v150WhatsNewChecks() {
        equal(WhatsNew.SHOW, WhatsNew.decide(null, "1.5.0", true), "updated from a version without notes: shown");
        equal(WhatsNew.MARK_SEEN, WhatsNew.decide(null, "1.5.0", false), "a first install: not shown, remembered as seen");
        equal(WhatsNew.NOTHING, WhatsNew.decide("1.5.0", "1.5.0", true), "seen already (a patch update with the same notes): not again");
        equal(WhatsNew.SHOW, WhatsNew.decide("1.5.0", "1.6.0", true), "the next release's notes: shown once more");
        equal(WhatsNew.NOTHING, WhatsNew.decide(null, "", true), "no notes: nothing");

        truth(WhatsNew.ITEMS.length > 0 && WhatsNew.ITEMS.length <= WhatsNew.MAX_ITEMS, "1 to " + WhatsNew.MAX_ITEMS + " highlights (fits a TV screen)");
        Set<Integer> icons = new HashSet<>();
        for (WhatsNew.Item it : WhatsNew.ITEMS) {
            truth(it.title != null && !it.title.isEmpty() && it.title.length() <= WhatsNew.MAX_TITLE, "a short title: " + it.title);
            truth(it.text != null && !it.text.isEmpty() && it.text.length() <= WhatsNew.MAX_TEXT, "two or three lines at most: " + it.title + " (" + (it.text == null ? 0 : it.text.length()) + ")");
            truth((it.color >>> 24) == 0xFF, "an opaque colour: " + it.title);
            truth(icons.add(it.icon), "each highlight its own icon: " + it.title);
        }
        for (WhatsNew.Item it : WhatsNew.ITEMS) {
            boolean palette = false;
            for (int c : Profiles.PALETTE) palette |= c == it.color;
            truth(palette, "badge in a profile colour: " + it.title);
        }
    }

    /** 1.5.0 community fixes: Classic hero fit, trailers, India's languages, an 8-app dock. */
    private static void v150CommunityFixChecks() {
        // Classic layout: the hero's content scales down only as far as it must to stay below the clock
        equal(1f, HomeActivity.HeroFit.scale(120, 154, 0), "fits its box: full size");
        equal(1f, HomeActivity.HeroFit.scale(170, 154, 40), "taller than its box but free space above: full size");
        equal(0.5f, HomeActivity.HeroFit.scale(140, 70, 0), "four rows: half the room, half the size");
        equal(0.75f, HomeActivity.HeroFit.scale(120, 60, 30), "room counts the box and the space over it");
        equal(0f, HomeActivity.HeroFit.scale(120, 0, 0), "no room at all: nothing reaches the clock");
        equal(1f, HomeActivity.HeroFit.scale(0, 0, 0), "nothing to show: no scale");
        equal(0.5f, HomeActivity.HeroFit.scale(140, 70, -20), "negative space above (can't happen) counts as none");

        // Watch Trailer: every installed player, each with both links, then any app; a bad key opens nothing
        String key = "dQw4w9WgXcQ";
        Set<String> none = new HashSet<>();
        List<Streaming.Trailer.Try> bare = Streaming.Trailer.tries(key, none);
        equal(2, bare.size(), "no player installed: the YouTube app link, then the web link, for any app");
        truth(bare.get(0).pkg == null && bare.get(0).uri.equals("vnd.youtube:" + key), "first the YouTube app link");
        truth(bare.get(1).pkg == null && bare.get(1).uri.equals("https://www.youtube.com/watch?v=" + key), "then the web link");
        Set<String> fire = setOf("com.amazon.firetv.youtube");
        List<Streaming.Trailer.Try> ft = Streaming.Trailer.tries(key, fire);
        equal(4, ft.size(), "Fire TV YouTube: two tries for it, two for any app");
        truth("com.amazon.firetv.youtube".equals(ft.get(0).pkg) && ft.get(0).uri.startsWith("https://")
                && "com.amazon.firetv.youtube".equals(ft.get(1).pkg) && ft.get(1).uri.startsWith("vnd.youtube:"),
                "YouTube for Fire TV gets the web link, then the app link");
        List<Streaming.Trailer.Try> mixed = Streaming.Trailer.tries(key,
                setOf("com.google.android.youtube.tv", "io.gh.reisxd.tizentube.cobalt", "org.smarttube.stable"));
        equal(Arrays.asList("org.smarttube.stable", "org.smarttube.stable", "io.gh.reisxd.tizentube.cobalt",
                "io.gh.reisxd.tizentube.cobalt", "com.google.android.youtube.tv", "com.google.android.youtube.tv", null, null),
                pkgsOf(mixed), "SmartTube first, then TizenTube Cobalt, then YouTube, then any app");
        truth(Streaming.Trailer.tries(key, setOf("com.example.notaplayer")).size() == 2, "other apps aren't asked");
        truth(Streaming.Trailer.tries("bad key&x=1", fire).isEmpty() && Streaming.Trailer.tries("", fire).isEmpty()
                && Streaming.Trailer.tries(null, fire).isEmpty(), "a key that isn't a YouTube id opens nothing");
        truth(Streaming.Trailer.validKey("a-B_9") && !Streaming.Trailer.validKey("a/b") && !Streaming.Trailer.validKey("a b"),
                "YouTube ids: letters, digits, - and _");
        Set<String> apps = new HashSet<>(Arrays.asList(Streaming.Trailer.APPS));
        equal(Streaming.Trailer.APPS.length, apps.size(), "no player listed twice");
        truth(apps.contains("com.amazon.firetv.youtube") && apps.contains("io.gh.reisxd.tizentube.cobalt")
                && apps.contains("org.smarttube.stable") && apps.contains("org.smarttube.beta")
                && apps.contains("com.teamsmart.videomanager.tv") && apps.contains("com.liskovsoft.smarttubetv.beta")
                && apps.contains("com.google.android.youtube.tv"), "Fire TV YouTube, TizenTube and SmartTube's names are known");
        truth(!Streaming.Trailer.NO_APP.isEmpty() && Streaming.Trailer.NO_APP.length() < 60, "a short message when no app can");

        // Content language: India's languages, and titles made in India in the picked one
        String[] vals = Streaming.LocaleCfg.LANG_VALUES, labs = Streaming.LocaleCfg.LANG_LABELS;
        equal(vals.length, labs.length, "every language has a label");
        List<String> v = Arrays.asList(vals);
        for (String l : new String[] {"hi-IN", "bn-IN", "ta-IN", "te-IN", "ml-IN", "kn-IN", "mr-IN"}) {
            truth(v.contains(l), "Content language offers " + l);
            String name = Streaming.LocaleCfg.languageDisplayName(l);
            truth(name.startsWith(Streaming.LocaleCfg.indiaLanguageName(l.substring(0, 2)) + " ("), "English name first: " + name);
        }
        equal(new HashSet<>(v).size(), vals.length, "no language listed twice");
        equal("hi-IN", Streaming.LocaleCfg.resolveLanguage("", "hi", "IN"), "a TV in Hindi gets Hindi on Auto");
        equal("ta-IN", Streaming.LocaleCfg.resolveLanguage("ta-IN", "en", "US"), "a pick wins over the TV's language");
        equal("ta", Streaming.LocaleCfg.madeHereLanguage("ta-IN", "IN"), "Tamil picked in India: Indian titles in Tamil");
        equal("mr", Streaming.LocaleCfg.madeHereLanguage(" mr-IN ", "IN"), "Marathi too");
        truth(Streaming.LocaleCfg.madeHereLanguage("", "IN") == null, "Auto keeps all of India's languages");
        truth(Streaming.LocaleCfg.madeHereLanguage("en-US", "IN") == null, "English keeps all of India's languages");
        truth(Streaming.LocaleCfg.madeHereLanguage("ta-IN", "GB") == null, "outside India nothing is filtered");
        truth(Streaming.LocaleCfg.madeHereLanguage("fr-FR", "IN") == null && Streaming.LocaleCfg.madeHereLanguage(null, "IN") == null
                && Streaming.LocaleCfg.madeHereLanguage("xx-IN", "IN") == null, "only India's languages filter");
        equal("Tamil series from India", Streaming.LocaleCfg.madeHereTitle("series", "IN", "ta"), "service row in Tamil");
        equal("Hindi movies from India", Streaming.LocaleCfg.madeHereTitle("movie", "IN", "hi"), "service row in Hindi");
        equal("Movies from India", Streaming.LocaleCfg.madeHereTitle("movie", "IN", null), "no language: as before");

        String api = "https://api.themoviedb.org/3/";
        String from = "2026-10-09", to = "2026-12-08", aired = "2025-12-08", localFrom = "2024-12-08";
        String[] plain = Streaming.Spot.urls(api, "KEY", "ta-IN", "IN", 0, from, to, aired, localFrom);
        String[] tamil = Streaming.Spot.urls(api, "KEY", "ta-IN", "IN", 0, from, to, aired, localFrom, "ta");
        equal(9, plain.length, "no language filter: the nine lists as before");
        equal(11, tamil.length, "with one: two more lists");
        for (int i = 0; i < 7; i++) equal(plain[i], tamil[i], "list " + i + " doesn't change");
        equal(plain[7] + "&with_original_language=ta", tamil[7], "films made in India, in Tamil");
        equal(plain[8] + "&with_original_language=ta", tamil[8], "series made in India, in Tamil");
        equal(plain[7], tamil[9], "and all of India's films, to fill in");
        equal(plain[8], tamil[10], "and all of India's series");
        String[] tamilFilms = Streaming.Spot.urls(api, "KEY", "ta-IN", "IN", 1, from, to, aired, localFrom, "ta");
        truth(tamilFilms[7] != null && tamilFilms[8] == null && tamilFilms[9] != null && tamilFilms[10] == null,
                "films only: no series lists, filtered or not");
        equal(Arrays.asList(Streaming.Spot.urls(api, "KEY", "en-US", "US", 0, from, to, aired, localFrom)),
                Arrays.asList(Streaming.Spot.urls(api, "KEY", "en-US", "US", 0, from, to, aired, localFrom, null)),
                "the US spotlight doesn't change");
        equal(9, Streaming.Spot.urls(api, "KEY", "ta-IN", "IN", 0, from, to, aired, localFrom, "t&a").length,
                "a bad language code adds nothing to a link");

        // Cinema Dock: room for 8 apps; a dock you never changed still starts with 6
        List<String> installed = Arrays.asList("a", "b", "c", "d", "e", "f", "g", "h", "i", "j");
        equal(8, Apps.DOCK_MAX, "the dock holds up to 8 apps");
        equal(Arrays.asList("a", "b", "c", "d", "e", "f", "g", "h"),
                Apps.dockPkgs("a,b,c,d,e,f,g,h,i,j", null, installed, null), "8 of your apps, in your order; the 9th waits");
        equal(Arrays.asList("j", "i", "h", "g", "f", "e"),
                Apps.dockPkgs(null, null, installed, Arrays.asList("j", "i", "h", "g", "f", "e", "d", "c")),
                "a never-changed dock starts with 6 most-used apps, as before");
        equal(8, Apps.dockPkgs(null, Arrays.asList("a", "b", "c", "d", "e", "f", "g", "h", "i"), installed, null).size(),
                "older pins fill the dock up to 8");
    }

    /** 1.5.0 review (round 3): fixes for the findings a third review traced in the code. */
    /** The fixes from the 1.5.0-beta.4 QA ride on the Shield. */
    private static void v150QaFixChecks() {
        // a player stuck on its way out holds the guide's video surface: a fresh surface is tried, once per link
        truth(LiveVideo.Surfaces.retry(1, false), "a player still letting go: try a fresh surface");
        truth(!LiveVideo.Surfaces.retry(0, false), "no player letting go: a real error, no swap");
        truth(!LiveVideo.Surfaces.retry(2, true), "a fresh surface was already tried for this link: no second swap");

        // a channel that never shows a picture moves on to its next link instead of "Tuning..." for ever
        truth(GuideActivity.tuneStuck(false, GuideActivity.COVER_TUNING), "no picture, still tuning: stuck");
        truth(GuideActivity.tuneStuck(false, GuideActivity.COVER_BUFFERING), "no picture, buffering: stuck");
        truth(!GuideActivity.tuneStuck(true, GuideActivity.COVER_BUFFERING), "a picture came, then buffering: not stuck");
        truth(!GuideActivity.tuneStuck(false, GuideActivity.COVER_AUDIO), "a radio station (sound, no picture): not stuck");
        truth(!GuideActivity.tuneStuck(false, GuideActivity.COVER_ERROR), "already showing an error: left alone");
        truth(GuideActivity.TUNE_LIMIT_MS >= 10_000 && GuideActivity.TUNE_LIMIT_MS <= 30_000,
                "a slow link gets 10-30 s before the next one is tried");

        // typing while Search's Voice button has focus goes into the field; Space still presses the button
        truth(SearchSheet.typed('a') && SearchSheet.typed('Z') && SearchSheet.typed('7') && SearchSheet.typed('\u00e9'),
                "letters, digits and accented letters are typed");
        truth(!SearchSheet.typed(' ') && !SearchSheet.typed('\n') && !SearchSheet.typed('\t') && !SearchSheet.typed(0),
                "Space, Enter, Tab and keys without a character aren't");

        // "Back to" a title with the same name as the one on screen says which (a remake under More like this)
        equal("\u2039 Back to Les Mis\u00e9rables (1998)", DetailsSheet.backTo("Les Mis\u00e9rables", "1998", "Les Mis\u00e9rables"),
                "same name: the year is added");
        equal("\u2039 Back to Heat", DetailsSheet.backTo("Heat", "1995", "Collateral"), "another name: no year");
        equal("\u2039 Back to Dune", DetailsSheet.backTo("Dune", null, "Dune"), "no year known: as before");
        equal("\u2039 Back to Tom Hanks", DetailsSheet.backTo("Tom Hanks", null, "Cast Away"), "a person page: as before");
        equal("\u2039 Back to The Lord of the R\u2026 (2001)",
                DetailsSheet.backTo("The Lord of the Rings: The Fellowship of the Ring", "2001", "the lord of the rings: the fellowship of the ring "),
                "a long name is cut before the year goes on; case and spaces don't matter");
        equal("\u2039 Back to ", DetailsSheet.backTo(null, "2000", null), "no name: no crash");
    }

    private static void v150AwayChecks() {
        // Android's memory levels (ComponentCallbacks2)
        final int moderate = 5, low = 10, critical = 15, hidden = 20, background = 40, complete = 80;
        // With the Home-button helper off, Android says UI_HIDDEN and BACKGROUND, as before
        truth(HomeActivity.Away.onTrim(hidden, false, 0, true) == HomeActivity.Away.ALL, "out of sight on a low-RAM TV: all of it");
        truth(HomeActivity.Away.onTrim(hidden, false, 0, false) == HomeActivity.Away.CACHE, "out of sight on a 2 GB+ TV: the cache");
        truth(HomeActivity.Away.onTrim(background, false, 0, false) == HomeActivity.Away.ALL, "short of memory in the background: all of it");
        truth(HomeActivity.Away.onTrim(complete, false, 0, false) == HomeActivity.Away.ALL, "and at the last level");
        // With it on, Android keeps Vesper in the foreground and says RUNNING_* instead
        truth(HomeActivity.Away.onTrim(low, false, 0, false) == HomeActivity.Away.ALL, "running low with no Vesper screen on the TV: all of it");
        truth(HomeActivity.Away.onTrim(critical, false, 0, false) == HomeActivity.Away.ALL, "running critical, too");
        truth(HomeActivity.Away.onTrim(low, false, 1, true) == HomeActivity.Away.TRIM_HALF, "Settings or the guide on the TV: only the older half");
        truth(HomeActivity.Away.onTrim(low, true, 1, true) == HomeActivity.Away.TRIM_HALF, "Home on the TV: only the older half");
        truth(HomeActivity.Away.onTrim(moderate, false, 0, true) == HomeActivity.Away.KEEP, "a moderate level keeps everything");
        truth(HomeActivity.Away.whenHidden(true) == HomeActivity.Away.ALL, "no Vesper screen for a moment on a low-RAM TV: all of it");
        truth(HomeActivity.Away.whenHidden(false) == HomeActivity.Away.CACHE, "on a 2 GB+ TV: the cache, as UI_HIDDEN did");
        truth(HomeActivity.Away.HIDDEN_MS >= 1000 && HomeActivity.Away.HIDDEN_MS <= 10_000, "a few seconds' wait");
        // Counting Vesper's screens
        Screens.Count n = new Screens.Count();
        n.started(); // Home
        n.started(); // Settings over it
        truth(!n.stopped(), "Home stopped behind Settings: a screen is still on the TV");
        truth(n.stopped() && n.shown() == 0, "Settings left for a film: none");
        truth(n.stopped() && n.shown() == 0, "a screen that started before the count can't take it below 0");
        n.started();
        truth(n.shown() == 1, "back on the TV");
    }

    private static void v150FourthReviewChecks() {
        // Request headers an add-on gives a stream link: plain names, printable ASCII values, nothing that ends a line
        truth(Stremio.headerOk("User-Agent", "Mozilla/5.0 (Linux; Android 11)"), "a normal user agent passes");
        truth(Stremio.headerOk("Referer", "https://a.example/"), "a referrer passes");
        truth(Stremio.headerOk("Origin", "https://a.example"), "an origin passes");
        truth(Stremio.headerOk("Cookie", "a=1; b=2"), "a cookie passes");
        truth(Stremio.headerOk("X-Custom_Header.v2", "x\ty"), "token characters in a name, a tab in a value");
        truth(!Stremio.headerOk("Referer", "https://a.example\r\nX-Injected: 1"), "a line break can't add a header");
        truth(!Stremio.headerOk("Referer", "https://a.example\nX: 1"), "nor a bare newline");
        truth(!Stremio.headerOk("Referer", "a\u0000b"), "nor a NUL");
        truth(!Stremio.headerOk("Referer", "caf\u00e9"), "non-ASCII, which Android's HTTP stack refuses");
        truth(!Stremio.headerOk("Referer", "a\u007fb"), "DEL");
        truth(!Stremio.headerOk("X-Bad:Name", "1"), "a colon in a name");
        truth(!Stremio.headerOk("X Bad", "1"), "a space in a name");
        truth(!Stremio.headerOk("", "1"), "an empty name");
        truth(!Stremio.headerOk("Referer", null) && !Stremio.headerOk(null, "1"), "missing name or value");
        StringBuilder longName = new StringBuilder(), longValue = new StringBuilder();
        for (int i = 0; i <= Stremio.MAX_HEADER_NAME; i++) longName.append('a');
        for (int i = 0; i <= Stremio.MAX_HEADER_VALUE; i++) longValue.append('a');
        truth(!Stremio.headerOk(longName.toString(), "1"), "an overlong name");
        truth(!Stremio.headerOk("X-A", longValue.toString()), "an overlong value");
        truth(Stremio.headerOk("X-A", longValue.substring(1)), "a value at the limit");
        truth(Stremio.MAX_HEADERS == 16, "at most 16 headers a link");
    }

    private static void v150ThirdReviewChecks() {
        // A save under way is still found once its ids are filled in (the card pressed, by Details' own load)
        Watchlist.Pending saves = new Watchlist.Pending();
        Watchlist.ProfileSnapshot p1 = new Watchlist.ProfileSnapshot(1, "p1");
        Nuvio.Item pressed = film("Dune", null);
        saves.begin(true, pressed, p1, null);
        pressed.tmdbId = 438631; // found on TMDB meanwhile...
        pressed.imdbId = "tt1160419";
        truth(saves.busy(true, film("Dune", null), p1), "the same title by name, pressed again, is still being saved");
        truth(saves.busy(true, pressed, p1), "and the card pressed first");
        truth(!saves.busy(true, film("Arrival", null), p1), "another title isn't");
        Watchlist.Pending byImdb = new Watchlist.Pending();
        byImdb.begin(true, film("Dune", "tt1160419"), p1, null);
        truth(byImdb.busy(true, film("Dune: Part One", "tt1160419"), p1), "an IMDb id finds it under another name");
        byImdb.end(byImdb.begin(true, film("Arrival", "tt2543164"), p1, null), Watchlist.Result.SAVED);
        truth(byImdb.busy(true, film("Dune: Part One", "tt1160419"), p1), "end() ends only its own change, not another's");

        // Ids from an add-on list: only real ones are kept
        equal("tt1160419", Addons.imdbOf("tt1160419"), "an IMDb id");
        equal("tt0903747", Addons.imdbOf("tt0903747:1:2"), "an episode opens its series");
        truth(Addons.imdbOf("tt123/foo") == null && Addons.imdbOf("tt") == null && Addons.imdbOf("ttabc") == null
                && Addons.imdbOf("tt1:2") == null && Addons.imdbOf(null) == null && Addons.imdbOf("xtt123") == null,
                "a broken IMDb id is none: the title is found by name");
        equal(438631L, Addons.tmdbOf("tmdb:438631"), "a TMDB id");
        equal(1396L, Addons.tmdbOf("tmdb:1396:2:3"), "an episode's series");
        equal(0L, Addons.tmdbOf("tmdb:0"), "tmdb:0 is no id");
        equal(0L, Addons.tmdbOf("tmdb:00"), "nor tmdb:00");
        truth(Addons.tmdbOf("tmdb:") == 0 && Addons.tmdbOf("tmdb:12x") == 0 && Addons.tmdbOf("tmdb:9999999999999") == 0
                && Addons.tmdbOf("kitsu:12") == 0 && Addons.tmdbOf(null) == 0, "anything else is no TMDB id");

        // A backup can't bring 1.5.0's shared settings back with the wrong type on a TV that never set them
        truth(!Backup.Policy.typeFits(Addons.P_LIST, "i", null) && Backup.Policy.typeFits(Addons.P_LIST, "s", null),
                "add-on list: text only");
        truth(!Backup.Policy.typeFits(IconPacks.P_PACK, "b", null) && Backup.Policy.typeFits(IconPacks.P_PACK, "s", null),
                "icon pack: text only");
        truth(!Backup.Policy.typeFits(U.P_LIVE_HOME, "s", null) && Backup.Policy.typeFits(U.P_LIVE_HOME, "b", null),
                "Live TV on Home: a switch only");

        // An icon pack's file is read for a bounded time, whatever its tags
        truth(IconPacks.MAX_EVENTS >= IconPacks.MAX_ITEMS * 3 && IconPacks.MAX_EVENTS <= IconPacks.MAX_ITEMS * 10,
                "room for each item's tags and text, and a limit for a file of anything else");
    }

    private static List<String> pkgsOf(List<Streaming.Trailer.Try> tries) {
        List<String> out = new ArrayList<>();
        for (Streaming.Trailer.Try t : tries) out.add(t.pkg);
        return out;
    }

    /** A Watchlist in memory for Watchlist.commitAdd, with what happened to it in order. */
    private static final class FakeStore implements Watchlist.Store {
        volatile int rev;
        volatile String id;
        volatile List<Nuvio.Item> list = new ArrayList<>();
        final List<String> log = java.util.Collections.synchronizedList(new ArrayList<String>());
        volatile Runnable onLoad;

        @Override public int profileRevision() { return rev; }
        @Override public String profileId() { return id; }
        @Override public List<Nuvio.Item> load() {
            log.add("load");
            if (onLoad != null) onLoad.run();
            return new ArrayList<>(list);
        }
        @Override public void save(List<Nuvio.Item> l) {
            log.add("save");
            list = new ArrayList<>(l);
        }
    }

    private static Nuvio.Item film(String title, String imdb) {
        Nuvio.Item it = new Nuvio.Item();
        it.title = title;
        it.imdbId = imdb;
        it.type = "movie";
        return it;
    }

    private static List<String> titles(List<Nuvio.Item> l) {
        List<String> out = new ArrayList<>();
        for (Nuvio.Item it : l) out.add(it.title);
        return out;
    }

    /** Waits (up to 5 s) until {@code t} is waiting for a lock another thread holds. */
    private static void waitBlocked(Thread t) {
        long end = System.currentTimeMillis() + 5000;
        while (t.getState() != Thread.State.BLOCKED) {
            if (System.currentTimeMillis() > end) throw new AssertionError("the thread never waited for the lock");
            try { Thread.sleep(1); } catch (InterruptedException e) { throw new AssertionError(e); }
        }
    }

    private static Set<String> setOf(String... v) {
        return new HashSet<>(Arrays.asList(v));
    }

    /** 1.5.0-beta.6: Continue watching from Nuvio, atmosphere pacing, the 2 GB picture budget, Live TV links, age ratings. */
    private static void v150Beta6Checks() {
        // ---- Progress known only as a share (Nuvio's 100,000 ms rows)
        Nuvio.Item pct = new Nuvio.Item();
        pct.title = "Synced Film";
        pct.durationMs = Nuvio.PERCENT_ONLY_MS;
        pct.positionMs = 40_000;
        pct.shareOnly = Nuvio.Resume.shareOnly(U.Forks.matches("com.nuvio.tv.test"), pct.durationMs); // as read() does
        truth(!pct.minutesKnown() && pct.leftMs() == 0, "only the share known: no minutes left to tell");
        equal("40% watched", pct.percentLine(), "says how much instead");
        truth(Math.abs(pct.progress() - 0.4f) < 1e-6, "the bar still shows it");
        pct.positionMs = Nuvio.PERCENT_ONLY_MS;
        equal("99% watched", pct.percentLine(), "never 100% while it's still on the row");
        pct.positionMs = 0;
        truth(pct.percentLine() == null, "nothing watched: no line");
        Nuvio.Item real = new Nuvio.Item();
        real.title = "Real Film";
        real.durationMs = 7_200_000;
        real.positionMs = 1_800_000;
        truth(real.minutesKnown() && real.leftMs() == 5_400_000 && real.percentLine() == null, "a real length: minutes left as before");

        // tidyContinue (the production filter): a film synced as a share stays; one really started for 2 minutes goes
        long now = System.currentTimeMillis();
        Nuvio.Item synced = new Nuvio.Item();
        synced.title = "Synced Film";
        synced.durationMs = Nuvio.PERCENT_ONLY_MS;
        synced.positionMs = 4_000; // 4%
        synced.shareOnly = Nuvio.Resume.shareOnly(U.Forks.matches("com.nuvio.tv.test"), synced.durationMs);
        synced.engaged = now;
        Nuvio.Item twoMin = new Nuvio.Item();
        twoMin.title = "Two Minutes";
        twoMin.durationMs = 7_200_000;
        twoMin.positionMs = 120_000;
        twoMin.engaged = now - 1000;
        List<Nuvio.Item> cw = new ArrayList<>(Arrays.asList(twoMin, synced));
        HomeActivity.tidyContinue(cw);
        equal(Arrays.asList("Synced Film"), titles(cw), "the synced film stays, the 2-minute start doesn't");
        v150ProgressChecks(now);

        // ---- Next episodes Nuvio marks CONTINUE
        int t = Nuvio.Resume.typeOf(Nuvio.Resume.CONTINUE, true, 0, 0);
        equal(Nuvio.Resume.NEXT, t, "an episode not started (no position, no length): up next");
        equal("Play next episode", Nuvio.Resume.label(t, 0, "Nuvio"), "and its button says so");
        equal("Next episode", Nuvio.Resume.heroLabel(t), "and the hero");
        equal(Nuvio.Resume.CONTINUE, Nuvio.Resume.typeOf(Nuvio.Resume.CONTINUE, true, 60_000, 2_400_000), "a started episode: continue");
        equal(Nuvio.Resume.CONTINUE, Nuvio.Resume.typeOf(Nuvio.Resume.CONTINUE, false, 0, 0), "a film isn't an episode up next");
        equal(Nuvio.Resume.NEW, Nuvio.Resume.typeOf(Nuvio.Resume.NEW, true, 0, 0), "other types as they are");
        equal("Continue watching", Nuvio.Resume.heroLabel(Nuvio.Resume.CONTINUE), "a title half watched");
        equal("New episode", Nuvio.Resume.heroLabel(Nuvio.Resume.NEW), "a new episode");

        // ---- The exact title a Nuvio row names
        Nuvio.Item a = new Nuvio.Item();
        Nuvio.Resume.exactIds(a, "tt1160419", "movie", -1);
        truth("tt1160419".equals(a.imdbId) && "movie".equals(a.type) && a.matchId == 0, "an IMDb id and its kind");
        Nuvio.Item b = new Nuvio.Item();
        Nuvio.Resume.exactIds(b, "tt0903747:1:2", "series", Nuvio.Resume.PROGRAM_EPISODE);
        truth("tt0903747".equals(b.imdbId) && "series".equals(b.type), "an episode's id names its series");
        Nuvio.Item c = new Nuvio.Item();
        Nuvio.Resume.exactIds(c, "tmdb:1396", "series", -1);
        truth(c.matchId == 1396 && "tv".equals(c.matchType) && "series".equals(c.type) && c.imdbId == null, "a TMDB id with its kind");
        Nuvio.Item d = new Nuvio.Item();
        Nuvio.Resume.exactIds(d, "tmdb:438631", null, Nuvio.Resume.PROGRAM_MOVIE);
        truth(d.matchId == 438631 && "movie".equals(d.matchType), "the kind from the row's program type");
        Nuvio.Item e = new Nuvio.Item();
        Nuvio.Resume.exactIds(e, "tmdb:5", null, -1);
        truth(e.matchId == 0 && e.type == null, "a TMDB id of no known kind: left out (films and series count apart)");
        Nuvio.Item f = new Nuvio.Item();
        Nuvio.Resume.exactIds(f, "kitsu:12", "series", -1);
        truth(f.imdbId == null && f.matchId == 0 && "series".equals(f.type), "another id: found by name, of the kind given");
        Nuvio.Item g = new Nuvio.Item();
        Nuvio.Resume.exactIds(g, "tt12/../x", "movie", -1);
        truth(g.imdbId == null, "a broken IMDb id is none");

        // ---- Atmosphere pacing (the production decision Pace.due, refresh by refresh)
        long p60 = 16_666_667L, p30 = 33_333_333L;
        equal(60, drawn(p60, 60, AtmosphereView.FULL, false), "every refresh at 60 Hz");
        equal(30, drawn(p60, 60, AtmosphereView.HALF, false), "about 30 a second on a low-memory TV or a 4K screen");
        equal(20, drawn(p60, 60, AtmosphereView.LEAN, false), "about 20 at the lightest");
        equal(15, drawn(p60, 60, AtmosphereView.FULL, true), "about 15 while Home moves");
        equal(30, drawn(p30, 30, AtmosphereView.HALF, false), "a 30 Hz TV (the 4K30 Shield) draws every refresh");
        equal(15, drawn(p30, 30, AtmosphereView.LEAN, false), "and half of them at the lightest");
        equal(15, drawn(p30, 30, AtmosphereView.HALF, true), "about 15 while Home moves");

        AtmosphereView.Pace pace = new AtmosphereView.Pace();
        pace.periodNs = p60;
        pace.reset(AtmosphereView.FULL);
        long ts = 1_000_000_000L;
        for (int i = 0; i < 130; i++) pace.frame(ts += p60); // 2 s and more, all on time
        equal(AtmosphereView.FULL, pace.level(), "keeping up: as it is");
        for (int i = 0; i < 130; i++) pace.frame(ts += (i % 3 == 0 ? 2 * p60 : p60)); // a third late
        equal(AtmosphereView.HALF, pace.level(), "a third of the frames late: one level lighter");
        for (int i = 0; i < 130; i++) pace.frame(ts += (i % 3 == 0 ? 2 * p60 : p60));
        equal(AtmosphereView.LEAN, pace.level(), "still late: lighter again");
        for (int i = 0; i < 130; i++) pace.frame(ts += (i % 3 == 0 ? 2 * p60 : p60));
        equal(AtmosphereView.LEAN, pace.level(), "never lighter than the lightest");
        pace.reset(AtmosphereView.HALF);
        equal(AtmosphereView.HALF, pace.level(), "back on screen: starts at its base again");
        for (int i = 0; i < 130; i++) pace.frame(ts += (i % 10 == 0 ? 20 * p60 : p60)); // stalls of 20 refreshes
        equal(AtmosphereView.HALF, pace.level(), "Home stalling while it builds a row isn't counted against the particles");

        // ---- The picture budget for the TV's memory
        long mb = 1024;
        equal(24 * 1024, Img.Budget.kb(Img.Budget.LOW, 256 * mb), "low-RAM: 24 MB");
        equal(32 * 1024, Img.Budget.kb(Img.Budget.MID, 256 * mb), "a 2 GB TV: 32 MB");
        equal(48 * 1024, Img.Budget.kb(Img.Budget.HIGH, 512 * mb), "others: 48 MB");
        equal((int) (128 * mb / 7), Img.Budget.kb(Img.Budget.MID, 128 * mb), "never more than a share of a small heap");

        // ---- Live TV: the link that worked first, the ones that failed last
        GuideActivity.LinkMemory links = new GuideActivity.LinkMemory();
        final long day = GuideActivity.LinkMemory.FAILED_MS;
        List<String> urls = Arrays.asList("https://a.example/one.m3u8?token=1", "https://a.example/two.m3u8?token=1",
                "https://a.example/three.m3u8?token=1");
        equal("[0, 1, 2]", Arrays.toString(links.order("cc:1", urls, now)), "nothing known: as given");
        links.failed("cc:1", urls.get(0), now);
        equal("[1, 2, 0]", Arrays.toString(links.order("cc:1", urls, now)), "a link that just failed goes last");
        equal("[1, 2, 0]", Arrays.toString(links.order("cc:1", urls, now + day - 1)), "for 3 hours");
        equal("[0, 1, 2]", Arrays.toString(links.order("cc:1", urls, now + day)), "then as given again");
        links.worked("cc:1", "https://a.example/three.m3u8?token=2");
        equal("[2, 1, 0]", Arrays.toString(links.order("cc:1", urls, now)), "the one that worked first (with a new token too), the failed one last");
        links.failed("cc:1", urls.get(1), now + 1000);
        equal("[2, 0, 1]", Arrays.toString(links.order("cc:1", urls, now + 2000)), "failed ones by when: longest ago first");
        links.failed("cc:1", urls.get(2), now + 1500);
        equal("[0, 1, 2]", Arrays.toString(links.order("cc:1", urls, now + 3000)), "the one that worked fails too: no longer first");
        links.worked("cc:1", urls.get(1));
        equal("[1, 0, 2]", Arrays.toString(links.order("cc:1", urls, now + 3000)), "working again: first, and no longer a failure");
        equal("[0, 1, 2]", Arrays.toString(links.order("cc:2", urls, now)), "another channel knows nothing of these");
        GuideActivity.LinkMemory cap = new GuideActivity.LinkMemory();
        List<String> lots = new ArrayList<>();
        for (int i = 0; i <= GuideActivity.LinkMemory.MAX_FAILED + 1; i++) lots.add("https://b.example/" + i + ".ts");
        for (int i = 0; i <= GuideActivity.LinkMemory.MAX_FAILED; i++) cap.failed("cc:9", lots.get(i), now + i);
        int[] capped = cap.order("cc:9", lots, now + 100);
        truth(capped[0] == 0 && capped[1] == GuideActivity.LinkMemory.MAX_FAILED + 1 && capped[2] == 1,
                "at most 12 failures a channel: the oldest is let go (" + Arrays.toString(capped) + ")");
        String key = GuideActivity.LinkMemory.linkKey("https://user:secret@host.example/live/user/pass/1.ts?token=abc");
        truth(!key.contains("secret") && !key.contains("host") && !key.contains("pass") && !key.contains("abc"), "no part of a link is kept");
        equal(GuideActivity.LinkMemory.linkKey("https://h.example/x.m3u8?t=1"), GuideActivity.LinkMemory.linkKey("https://h.example/x.m3u8?t=2#y"),
                "known without its query");
        GuideActivity.LinkMemory many = new GuideActivity.LinkMemory();
        for (int i = 0; i <= GuideActivity.LinkMemory.MAX_CHANNELS; i++) many.failed("cc:" + i, urls.get(0), now);
        equal("[0, 1, 2]", Arrays.toString(many.order("cc:0", urls, now)), "at most 300 channels: the oldest is let go");
        equal("[1, 2, 0]", Arrays.toString(many.order("cc:" + GuideActivity.LinkMemory.MAX_CHANNELS, urls, now)), "the newest kept");

        // ---- Age ratings
        List<String[]> film = Arrays.asList(new String[] {"US", "PG-13", "3"}, new String[] {"BE", "", "3"},
                new String[] {"BE", "12", "4"}, new String[] {"NL", "16", "1"}, new String[] {"NL", "12", "3"});
        equal("12", Streaming.Ratings.pick(film, "BE"), "the region's, from any release when the cinema one has none");
        equal("12", Streaming.Ratings.pick(film, "NL"), "the cinema release's first");
        equal("PG-13", Streaming.Ratings.pick(film, "FR"), "none for the region: the US one");
        truth(Streaming.Ratings.pick(java.util.Collections.singletonList(new String[] {"BE", "12", "3"}), "US") == null, "the US with none: none");
        truth(Streaming.Ratings.pick(java.util.Collections.singletonList(new String[] {"BE", "12", "3"}), "") == null, "no region and no US one: none");
        equal("TV-MA", Streaming.Ratings.pick(java.util.Collections.singletonList(new String[] {"US", "TV-MA", ""}), "us"), "a series' rating");
        equal("12+", Streaming.Ratings.shown("12"), "an age reads 12+");
        equal("PG-13", Streaming.Ratings.shown("PG-13"), "others as they are");
        truth(Streaming.Ratings.shown("") == null && Streaming.Ratings.shown(null) == null, "none: nothing shown");
    }

    /** 1.5.0: what a live run against 24 public add-ons turned up (episode lists in catalog pages, IMDb posters). */
    private static void v150AddonDataChecks() {
        // Catalog pages are read without their items' episode lists ("videos"): a page of 20 series can be 10 MB
        equal("{\"metas\":[{\"id\":\"tt1\",\"name\":\"A\",\"videos\":null,\"poster\":\"p\"}]}",
                trim("{\"metas\":[{\"id\":\"tt1\",\"name\":\"A\",\"videos\":[{\"id\":\"tt1:1:1\",\"title\":\"Ep \\\"1\\\" [x] {y}\",\"released\":\"2020\"}],\"poster\":\"p\"}]}"),
                "an episode list becomes null, the rest stays as sent");
        equal("{\"videos\" :null , \"a\":1}", trim("{\"videos\" : [1, 2] , \"a\":1}"), "spaces around it stay");
        equal("{\"videos\":null,\"c\":2}", trim("{\"videos\":{\"a\":[1,{\"b\":\"}]\"}]},\"c\":2}"), "brackets inside its texts don't end it early");
        equal("{\"videos\":null,\"x\":true}", trim("{\"videos\":123,\"x\":true}"), "a number");
        equal("{\"videos\":null,\"x\":1}", trim("{\"videos\":\"text with \\\" a quote, and ]\",\"x\":1}"), "a text");
        equal("{\"a\":{\"videos\":null}}", trim("{\"a\":{\"videos\":false}}"), "true or false, at any depth");
        equal("{\"videos\":null}", trim("{\"videos\":null}"), "null stays null");
        equal("{\"name\":\"videos\",\"b\":[\"videos\"]}", trim("{\"name\":\"videos\",\"b\":[\"videos\"]}"), "\"videos\" as a value is kept");
        equal("{\"videos2\":[1],\"myvideos\":[2],\"Videos\":[3]}", trim("{\"videos2\":[1],\"myvideos\":[2],\"Videos\":[3]}"), "other keys are kept");
        equal("{\"vid\\u0065os\":[1]}", trim("{\"vid\\u0065os\":[1]}"), "an escaped key isn't recognised, so it's kept");
        equal("{\"a\\\"\":\"videos\",\"videos\":null}", trim("{\"a\\\"\":\"videos\",\"videos\":[1]}"), "an escaped quote in an earlier key");
        equal("{\"name\":\"Amélie ✓ 中\",\"videos\":null}", trim("{\"name\":\"Amélie ✓ 中\",\"videos\":[]}"), "other alphabets stay");
        equal("{\"metas\":[{\"videos\":null", trim("{\"metas\":[{\"videos\":[1,2"), "a cut-off answer ends (the JSON reader then refuses it)");
        equal("", trim(""), "an empty answer");
        // 20 series with 600 episodes each: what's kept is the cards, small, and every one is there
        StringBuilder big = new StringBuilder("{\"metas\":[");
        for (int i = 0; i < 20; i++) {
            if (i > 0) big.append(',');
            big.append("{\"id\":\"tt").append(1000 + i).append("\",\"type\":\"series\",\"name\":\"Show ").append(i).append("\",\"videos\":[");
            for (int e = 0; e < 600; e++) {
                if (e > 0) big.append(',');
                big.append("{\"id\":\"tt").append(1000 + i).append(':').append(e / 20 + 1).append(':').append(e % 20 + 1)
                        .append("\",\"title\":\"Episode ").append(e).append("\",\"overview\":\"A long text about what happens, with \\\"quotes\\\" and [brackets].\"}");
            }
            big.append("],\"poster\":\"https://image.tmdb.org/t/p/w500/").append(i).append(".jpg\"}");
        }
        big.append("]}");
        String bigIn = big.toString();
        String kept;
        try {
            kept = Stremio.Trim.read(new java.io.StringReader(bigIn), "videos", 64 * 1024);
        } catch (Exception e) {
            throw new AssertionError("a 20-series page fits once its episodes are left out: " + e);
        }
        truth(bigIn.length() > 1_000_000 && kept.length() < 4_000, "the page shrinks from " + bigIn.length() + " to " + kept.length() + " characters");
        for (int i = 0; i < 20; i++) truth(kept.contains("\"name\":\"Show " + i + "\""), "series " + i + " is kept");
        // What's kept still has its cap, and so has what's read
        try {
            Stremio.Trim.read(new java.io.StringReader("{\"name\":\"" + new String(new char[200]).replace('\0', 'x') + "\"}"), "videos", 100);
            throw new AssertionError("more kept than allowed is refused");
        } catch (Stremio.Failure expected) {
            truth(expected.getMessage().contains("too large") && !expected.temporary, "too large, and not worth trying again");
        } catch (java.io.IOException e) {
            throw new AssertionError("too much kept is a Failure, not a read error: " + e);
        }
        try {
            Stremio.Trim.read(new java.io.ByteArrayInputStream(bigIn.getBytes(java.nio.charset.StandardCharsets.UTF_8)), "videos", 64 * 1024, 1_000_000);
            throw new AssertionError("more read than allowed is refused");
        } catch (Stremio.Trim.TooLarge expected) {
            // fetch turns it into "the add-on's answer is too large"
        } catch (Exception e) {
            throw new AssertionError("too much read stops reading: " + e);
        }
        try {
            String viaBytes = Stremio.Trim.read(new java.io.ByteArrayInputStream(
                    "{\"name\":\"Amélie ✓\",\"videos\":[1]}".getBytes(java.nio.charset.StandardCharsets.UTF_8)), "videos", 1000, 1000);
            equal("{\"name\":\"Amélie ✓\",\"videos\":null}", viaBytes, "read as UTF-8");
        } catch (Exception e) {
            throw new AssertionError("a small answer reads: " + e);
        }

        // Pictures a Watchlist save keeps: an '@' in the path is part of the name (all of IMDb's posters have one)
        truth(Addons.publicArt("https://m.media-amazon.com/images/M/MV5BMTk2NjQ1NDk2N15BMl5BanBnXkFtZTcwMzY5NDE5Mw@@._V1_SX300.jpg"),
                "an IMDb poster is kept");
        truth(!Addons.publicArt("https://user@m.media-amazon.com/images/x.jpg"), "a login before the host: not kept");
        truth(!Addons.publicArt("https://m.media-amazon.com@other.example/x.jpg"), "a public name as the login of another host: not kept");
        truth(!Addons.publicArt("https://m.media-amazon.com\\@other.example/x.jpg"), "a backslash trick: not kept");
        truth(!Addons.publicArt("https://image.tmdb.org:8443/t/p/w500/x.jpg"), "a port: not kept");
        truth(!Addons.publicArt("https://image.tmdb.org/t/p/w500/x.jpg#key"), "a fragment: not kept");
        truth(!Addons.publicArt("https://image.tmdb.org/t/p/w500/x.jpg?api_key=k"), "a query: not kept");
        truth(!Addons.publicArt("https://image.tmdb.org.other.example/x.jpg"), "a longer host: not kept");
        truth(!Addons.publicArt("https://other.example/image.tmdb.org/x.jpg"), "a public name in another host's path: not kept");
        truth(!Addons.publicArt("http://image.tmdb.org/t/p/w500/x.jpg"), "plain http: not kept");
        truth(Addons.publicArt("https://IMAGE.TMDB.ORG/t/p/w500/x.jpg"), "the host in capitals");
        for (String host : new String[] {"live.metahub.space", "images.justwatch.com", "resizing.flixster.com", "s4.anilist.co",
                "static.tvmaze.com", "upload.wikimedia.org"}) {
            truth(Addons.publicArt("https://" + host + "/poster/x.jpg"), "a public picture service add-ons use: " + host);
        }
        truth(!Addons.publicArt("https://some-addon.pages.dev/poster/x.jpg"), "an add-on's own site: not kept");
    }

    /** HSV saturation at least the switch's and brightness at least 85%. */
    private static boolean clearColour(int c) {
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        return (c >>> 24) == 0xFF && max >= 216 && (max - min) >= V.SWITCH_SATURATION * max - 1;
    }

    /** The same hue, within 4 degrees. */
    private static boolean sameHue(int a, int b) {
        float d = Math.abs(hue(a) - hue(b));
        return Math.min(d, 360 - d) <= 4;
    }

    private static float hue(int c) {
        float r = ((c >> 16) & 0xFF) / 255f, g = ((c >> 8) & 0xFF) / 255f, b = (c & 0xFF) / 255f;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), d = max - min;
        if (d == 0) return 0;
        float h = max == r ? ((g - b) / d) % 6 : max == g ? (b - r) / d + 2 : (r - g) / d + 4;
        h *= 60;
        return h < 0 ? h + 360 : h;
    }

    /** WCAG contrast ratio of two opaque colours. */
    private static double contrast(int a, int b) {
        double la = luminance(a), lb = luminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    private static double luminance(int c) {
        double[] v = {((c >> 16) & 0xFF) / 255.0, ((c >> 8) & 0xFF) / 255.0, (c & 0xFF) / 255.0};
        for (int i = 0; i < 3; i++) v[i] = v[i] <= 0.03928 ? v[i] / 12.92 : Math.pow((v[i] + 0.055) / 1.055, 2.4);
        return 0.2126 * v[0] + 0.7152 * v[1] + 0.0722 * v[2];
    }

    /** 1.5.0: a backdrop for add-on titles that only have a portrait poster (seen on the Shield: a blocky 182 px poster). */
    /** 1.5.0: an add-on's lists for the Watchlist shelf, counted as the shelf picker offers them. */
    private static void v150AddonListCountChecks() {
        equal(0, Addons.homeCount(null), "no manifest has no lists");
        Stremio.Manifest m = new Stremio.Manifest();
        equal(0, Addons.homeCount(m), "no catalogs, no lists");
        m.catalogs.add(cat("movie", false, false));
        m.catalogs.add(cat("series", false, false));
        m.catalogs.add(cat("tv", false, false));          // a channel list: Live TV, not the shelf
        m.catalogs.add(cat("movie", true, false));        // needs a genre picked
        m.catalogs.add(cat("series", false, true));       // needs a search text
        m.catalogs.add(cat("anime", false, false));       // a type the shelf doesn't show
        equal(2, Addons.homeCount(m), "films and series lists the shelf can show");
        Stremio.Manifest tvOnly = new Stremio.Manifest();
        tvOnly.catalogs.add(cat("tv", false, false));
        equal(0, Addons.homeCount(tvOnly), "a TV add-on has no lists to pick (no Pick its lists option)");
        // the remove confirmation names only what the add-on has
        String both = "Removes its link from this TV: its channels leave Live TV and its lists leave the Watchlist shelf.";
        equal(both, Addons.removeText(m), "channels and lists: both leave");
        equal("Removes its link from this TV: its channels leave Live TV.", Addons.removeText(tvOnly), "a TV add-on: only channels");
        Stremio.Manifest listsOnly = new Stremio.Manifest();
        listsOnly.catalogs.add(cat("movie", false, false));
        listsOnly.catalogs.add(cat("tv", false, true)); // a channel search it can't use: no channels in Live TV
        equal("Removes its link from this TV: its lists leave the Watchlist shelf.", Addons.removeText(listsOnly), "a list add-on: no channels mentioned");
        Stremio.Manifest neither = new Stremio.Manifest();
        neither.catalogs.add(cat("anime", false, false));
        equal("Removes its link from this TV.", Addons.removeText(neither), "nothing Vesper shows: just the link");
        equal(both, Addons.removeText(null), "not read yet: everything it might have");
    }

    private static Stremio.Catalog cat(String type, boolean genreRequired, boolean otherRequired) {
        Stremio.Catalog c = new Stremio.Catalog();
        c.type = type;
        c.id = type + (genreRequired ? "-g" : "") + (otherRequired ? "-o" : "");
        c.name = c.id;
        c.genreRequired = genreRequired;
        c.otherRequired = otherRequired;
        return c;
    }

    private static void v150WideBackdropChecks() {
        String tall = "https://m.media-amazon.com/images/M/MV5BYjk@._V1_UX182_CR0,0,182,268_AL_.jpg";
        Nuvio.Item it = new Nuvio.Item();
        it.imdbId = "tt16995302";
        it.poster = tall;
        it.posterTall = tall; // what Addons.shelfItem gives without a background, and what a Watchlist save keeps
        String wide = Addons.wideBackdrop(it);
        equal("https://images.metahub.space/background/medium/tt16995302/img", wide, "a poster-only title gets Stremio's public backdrop");
        truth(Addons.publicArt(wide), "that link holds only the IMDb id, on a public picture host");
        it.imdbId = "tt16995302:1:2";
        equal("https://images.metahub.space/background/medium/tt16995302/img", Addons.wideBackdrop(it), "an episode's id: its series' backdrop");
        it.imdbId = "tt16995302";
        it.poster = null;
        truth(Addons.wideBackdrop(it) != null, "only a tall poster: the backdrop too");
        it.posterTall = null;
        truth(Addons.wideBackdrop(it) != null, "no picture at all: the backdrop too");
        Nuvio.Item withBg = new Nuvio.Item();
        withBg.imdbId = "tt16995302";
        withBg.posterTall = tall;
        withBg.poster = "https://images.metahub.space/background/medium/tt0133093/img";
        truth(Addons.wideBackdrop(withBg) == null, "a title with a wide picture keeps its own");
        withBg.poster = null;
        withBg.thumb = "https://image.tmdb.org/t/p/w780/still.jpg";
        truth(Addons.wideBackdrop(withBg) == null, "a title with a wide still keeps its own");
        Nuvio.Item noTall = new Nuvio.Item();
        noTall.imdbId = "tt16995302";
        noTall.poster = "https://image.tmdb.org/t/p/w1280/backdrop.jpg";
        truth(Addons.wideBackdrop(noTall) == null, "a wide picture without a tall poster is kept too");
        Nuvio.Item byName = new Nuvio.Item();
        byName.poster = tall;
        byName.posterTall = tall;
        truth(Addons.wideBackdrop(byName) == null, "no IMDb id: nothing to ask for");
        byName.imdbId = "tmdb:123";
        truth(Addons.wideBackdrop(byName) == null, "a TMDB id: nothing to ask for");
        byName.imdbId = "tt12ab";
        truth(Addons.wideBackdrop(byName) == null, "a broken IMDb id: nothing to ask for");
        byName.imdbId = "tt1/../../x";
        truth(Addons.wideBackdrop(byName) == null, "nothing but the id goes into the link");
        truth(Addons.wideBackdrop(null) == null, "no title: nothing");
    }

    private static String trim(String json) {
        try {
            return Stremio.Trim.read(new java.io.StringReader(json), "videos", 1 << 20);
        } catch (Exception e) {
            throw new AssertionError("trim failed on a small answer: " + e);
        }
    }

    /** 1.5.0 final check: a TMDB id keeps its kind, other apps' pictures, 1.4's "tmdb:0", atmosphere pacing while Home moves. */
    private static void v150FinalChecks() {
        // A TMDB id and its kind stay together (Streaming.classify and Resume.exactIds set them through Item.matched)
        Nuvio.Item tvFilm = new Nuvio.Item();
        tvFilm.title = "A TV Film";
        Nuvio.Resume.exactIds(tvFilm, "tt0000001", "series", -1); // the row calls it a series
        equal("series", tvFilm.type, "the row's kind first");
        tvFilm.matched(4242, false); // TMDB has that IMDb id only as a film
        truth(tvFilm.matchId == 4242 && "movie".equals(tvFilm.matchType) && "movie".equals(tvFilm.type),
                "found as a film: its kind follows the id, so Details and a save look up /movie/4242, not /tv/4242");
        Nuvio.Item saved = Watchlist.forSave(tvFilm);
        truth("movie".equals(Watchlist.Ident.kindOf(saved)) && saved.matchId == 4242, "and a Watchlist save keeps them together");
        Nuvio.Item byTmdb = new Nuvio.Item();
        Nuvio.Resume.exactIds(byTmdb, "tmdb:1399", "series", -1);
        truth(byTmdb.matchId == 1399 && "tv".equals(byTmdb.matchType) && "series".equals(byTmdb.type), "a TMDB id from the row: as said");

        // Pictures on another app's row: only public picture hosts go into the Watchlist (and so into a backup)
        Nuvio.Item row = new Nuvio.Item();
        row.title = "From A Row";
        row.addonArt = true; // as Nuvio.read marks every row from the TV provider
        row.poster = "https://image.tmdb.org/t/p/w780/abc.jpg";
        row.thumb = "https://posters.example.org/KEYVALUE/poster-default/tt1.jpg";
        row.posterTall = "https://image.tmdb.org/t/p/w500/abc.jpg?v=horizontal_fix";
        row.logo = "http://192.168.1.20:8096/Items/1/Images/Logo?api_key=KEYVALUE";
        Nuvio.Item kept = Watchlist.forSave(row);
        equal("https://image.tmdb.org/t/p/w780/abc.jpg", kept.poster, "a public picture stays");
        truth(kept.thumb == null && kept.posterTall == null && kept.logo == null,
                "a link that can hold a key, one with a query, or a media server's: not saved (TMDB's are looked up instead)");

        // 1.4 saved "tmdb:0" for a title known only by name: none to open it by
        equal("tt0111161", Watchlist.storedImdb("tt0111161", 278), "an IMDb id as saved");
        equal("tmdb:278", Watchlist.storedImdb(null, 278), "none saved: its TMDB id");
        equal("tmdb:278", Watchlist.storedImdb("tmdb:278", 278), "a TMDB id saved as one");
        truth(Watchlist.storedImdb("tmdb:0", 0) == null, "1.4's tmdb:0: nothing (asked after a lookup instead)");
        truth(Watchlist.storedImdb(null, 0) == null && Watchlist.storedImdb("", 0) == null, "no ids at all: nothing");

        // Late frames while Home moves are Home's work, not the particles': they don't make it lighter
        long p60 = 16_666_667L, ts = 5_000_000_000L;
        AtmosphereView.Pace moving = new AtmosphereView.Pace();
        moving.periodNs = p60;
        moving.reset(AtmosphereView.FULL);
        for (int i = 0; i < 400; i++) moving.frame(ts += (i % 2 == 0 ? 2 * p60 : p60), true); // half late, all while moving
        equal(AtmosphereView.FULL, moving.level(), "late while Home moves: as it was");
        for (int i = 0; i < 130; i++) moving.frame(ts += (i % 3 == 0 ? 2 * p60 : p60), false);
        equal(AtmosphereView.HALF, moving.level(), "late while Home is still: lighter, as before");
        AtmosphereView.Pace back = new AtmosphereView.Pace();
        back.periodNs = p60;
        back.reset(AtmosphereView.FULL);
        back.frame(ts, true);
        for (int i = 0; i < 130; i++) back.frame(ts += p60, false); // the first gap after moving is one refresh, not the whole move
        equal(AtmosphereView.FULL, back.level(), "on time after moving: as it was");

        // A switch that's on is filled with a clear colour (SettingsActivity.switchRow), never a pale or near-white one
        for (String[] th : V.THEMES) {
            int theme = (int) (0xFF000000L | Long.parseLong(th[3].substring(1), 16));
            int on = V.switchOn(0xFFFFFFFF, theme); // grey or pale artwork: its accent comes out white
            truth(clearColour(on), th[1] + ": on is a clear colour with pale artwork (" + Integer.toHexString(on) + ")");
            if (!"mono".equals(th[0])) truth(sameHue(theme, on), th[1] + ": its own colour, made clear (" + Integer.toHexString(on) + ")");
            truth(contrast(on, V.INK) >= 4.5, th[1] + ": the dark knob stands out on it (" + contrast(on, V.INK) + ")");
        }
        equal(0xFFFFA45C, V.switchOn(0xFFFFA45C, 0xFF8FD3FF), "a clear colour stays as it is (Ember's)");
        equal(0xFFFF6B6B, V.switchOn(0xFFFF6B6B, 0xFFB9BEC7), "a clear colour from the artwork: that one");
        equal(0xFFFFA45C, V.switchOn(0xFFF2F2F2, 0xFFB9BEC7), "Mono with grey artwork: Vesper's orange, not white");
        equal(V.vivid(0xFF8FD3FF), V.switchOn(0xFFEDEFF5, 0xFF8FD3FF), "a barely tinted white from the artwork: the theme's");
        int pale = V.switchOn(0xFFCBF0FF, 0xFFD9FF6B); // seen on the Shield: a pale blue artwork colour read as white
        truth(clearColour(pale) && sameHue(0xFFCBF0FF, pale), "a pale blue from the artwork becomes a clear blue (" + Integer.toHexString(pale) + ")");
        truth(contrast(pale, V.INK) >= 4.5, "the dark knob stands out on it");
        equal(0xFFFF6B6B, V.switchOn(0x00FF6B6B, 0xFF8FD3FF), "always opaque");
        truth(clearColour(V.switchOn(0xFF202A40, 0xFF8FD3FF)), "a dark artwork colour is brightened");
        truth(!V.colourful(0xFFFFFFFF) && !V.colourful(0xFF808080) && !V.colourful(0xFFB9BEC7) && !V.colourful(0xFFEDEFF5)
                && !V.colourful(0xFF000000) && V.colourful(0xFFC9B8FF) && V.colourful(0xFFCBF0FF),
                "white, grey, black and Mono's accent aren't colours; Haze's lavender and a pale blue are");
    }

    /**
     * Progress as Continue watching reads and shows it (1.5.0): exactly 100,000 ms means "only the share known" only
     * on a row a Nuvio TV build published. Rows are made as Nuvio.read makes them: the owner's package decides
     * (U.Forks.matches, the pure part of U.isNuvioPkg), then Item, tidyContinue and queuedMinutes run as on the TV.
     */
    private static void v150ProgressChecks(long now) {
        final String arc = "com.nuvio.tv.test", nuvio = "com.nuvio.tv", other = "com.example.player";
        // who published it decides, not the length alone
        truth(Nuvio.Resume.shareOnly(U.Forks.matches(arc), Nuvio.PERCENT_ONLY_MS), "Arc's 100,000 ms: only the share known");
        truth(Nuvio.Resume.shareOnly(U.Forks.matches(nuvio), Nuvio.PERCENT_ONLY_MS), "upstream Nuvio's too (it wrote it first)");
        truth(!Nuvio.Resume.shareOnly(U.Forks.matches(other), Nuvio.PERCENT_ONLY_MS), "another app's 100 seconds are 100 seconds");
        truth(!Nuvio.Resume.shareOnly(U.Forks.matches(arc), 99_999) && !Nuvio.Resume.shareOnly(U.Forks.matches(arc), 100_001),
                "only exactly that length");
        truth(!Nuvio.Resume.shareOnly(U.Forks.matches(arc), 0), "no length: not a share either");
        truth(!Nuvio.Resume.shareOnly(U.Forks.matches(null), Nuvio.PERCENT_ONLY_MS), "no owner named: a real length");

        // an ambiguous Arc row: the bar and the share, no minutes, and it still opens and resumes as before
        Nuvio.Item share = progressRow(arc, "Share Film", null, Nuvio.PERCENT_ONLY_MS, 40_000, now);
        truth(share.shareOnly && !share.minutesKnown() && share.leftMs() == 0, "Arc share: no minutes left to tell");
        equal("40% watched", share.percentLine(), "Arc share: says how much");
        truth(Math.abs(share.progress() - 0.4f) < 1e-6, "Arc share: the bar as it was");
        equal(40_000L, share.positionMs, "Arc share: its position is kept as published (only ever read for the share)");
        equal("Continue watching", Nuvio.Resume.label(Nuvio.Resume.CONTINUE, share.positionMs, "Nuvio Arc"), "Arc share: Continue watching");
        truth(Nuvio.Resume.useOwnLink(true, share.positionMs, "intent:#Intent;end"), "Arc share: opened by its own resume link");

        // the same length from another app: a real 100-second video, half watched
        Nuvio.Item clip = progressRow(other, "Short Clip", null, Nuvio.PERCENT_ONLY_MS, 50_000, now);
        truth(!clip.shareOnly && clip.minutesKnown() && clip.leftMs() == 50_000, "another app's 100 s: 50 s left");
        truth(clip.percentLine() == null, "another app's 100 s: no share line");
        equal("Under 1m left", clip.leftLine(), "under a minute left, not \"0m left\"");

        // real lengths, from any app
        Nuvio.Item film = progressRow(nuvio, "Long Film", null, 7_200_000, 1_800_000, now);
        truth(film.minutesKnown() && film.percentLine() == null, "a real length from Nuvio: minutes");
        equal("1h 30m left", film.leftLine(), "1h 30m left");
        Nuvio.Item ep = progressRow(other, "Some Show", "S1 E2", 2_700_000, 900_000, now);
        equal("30m left", ep.leftLine(), "another app's episode: 30m left");

        // unknown or no length
        Nuvio.Item none = progressRow(arc, "No Length", null, 0, 0, now);
        truth(!none.minutesKnown() && none.leftMs() == 0 && none.percentLine() == null && none.progress() == 0f,
                "no length, no position: nothing to tell");
        Nuvio.Item noLen = progressRow(other, "Position Only", null, 0, 600_000, now);
        truth(!noLen.minutesKnown() && noLen.leftMs() == 0 && noLen.progress() == 0f && noLen.percentLine() == null,
                "a position but no length: no bar, no minutes");

        // an episode up next from Arc: no progress at all
        Nuvio.Item next = progressRow(arc, "Next Show", "S2 E1", 0, 0, now);
        equal(Nuvio.Resume.NEXT, Nuvio.Resume.typeOf(Nuvio.Resume.CONTINUE, true, next.positionMs, next.durationMs), "up next");
        truth(!next.shareOnly && next.leftMs() == 0 && next.percentLine() == null, "up next: no share, no minutes");
        equal("Play next episode", Nuvio.Resume.label(Nuvio.Resume.NEXT, next.positionMs, "Nuvio Arc"), "up next: its button");

        // "about … to catch up" (the production sum): only what's known in minutes
        equal(120, HomeActivity.queuedMinutes(Arrays.asList(film, share, clip, none, noLen, next, ep)),
                "90 + 30 minutes; the share, the 50 s and the unknown ones add nothing");

        // tidyContinue: just started is dropped, short videos and shares aren't
        Nuvio.Item[] rows = {
                progressRow(arc, "Arc Share 4%", null, Nuvio.PERCENT_ONLY_MS, 4_000, now),
                progressRow(other, "Two Hours At 2m", null, 7_200_000, 120_000, now - 1),
                progressRow(other, "Clip At Half", null, Nuvio.PERCENT_ONLY_MS, 50_000, now - 2),
                progressRow(arc, "Arc 90s At Half", null, 90_000, 45_000, now - 3),
                progressRow(nuvio, "Ten Minutes At 2m", null, 600_000, 120_000, now - 4),
                progressRow(other, "Short Film At 2m", null, 1_500_000, 120_000, now - 5),
                progressRow(other, "No Length At 2m", null, 0, 120_000, now - 6),
                progressRow(other, "Show At 1m", "S1 E1", 2_400_000, 60_000, now - 7),
                progressRow(other, "Two Hours At 4m", null, 7_200_000, 240_000, now - 8),
        };
        List<Nuvio.Item> tidy = new ArrayList<>(Arrays.asList(rows));
        HomeActivity.tidyContinue(tidy);
        equal(Arrays.asList("Arc Share 4%", "Clip At Half", "Arc 90s At Half", "Ten Minutes At 2m", "Show At 1m", "Two Hours At 4m"),
                titles(tidy), "kept: shares, short videos part watched, episodes, past 3 minutes; dropped: 2 min into a long film or one of no length");
        truth(HomeActivity.barelyStarted(rows[1]) && HomeActivity.barelyStarted(rows[5]) && HomeActivity.barelyStarted(rows[6]),
                "2 minutes into 2 hours, into 25 minutes (8%), or into an unknown length: barely started");
        truth(!HomeActivity.barelyStarted(rows[0]) && !HomeActivity.barelyStarted(rows[2]) && !HomeActivity.barelyStarted(rows[3])
                && !HomeActivity.barelyStarted(rows[4]), "a share, or a short video a tenth or more in: not");
    }

    /** A home-screen row as Nuvio.read makes it: {@code pkg} is the app the TV provider names as its owner. */
    private static Nuvio.Item progressRow(String pkg, String title, String episode, long durationMs, long positionMs, long engaged) {
        Nuvio.Item it = new Nuvio.Item();
        it.pkg = pkg;
        it.title = title;
        it.episode = episode;
        it.watchNext = true;
        it.durationMs = durationMs;
        it.positionMs = positionMs;
        it.shareOnly = Nuvio.Resume.shareOnly(U.Forks.matches(pkg), durationMs);
        it.engaged = engaged;
        return it;
    }

    /** How many of {@code refreshes} the atmosphere draws (AtmosphereView.Pace.due, as its frame callback asks it). */
    private static int drawn(long periodNs, int refreshes, int level, boolean resting) {
        long last = 0;
        int n = 0;
        for (int i = 1; i <= refreshes; i++) {
            long t = i * periodNs;
            if (AtmosphereView.Pace.due(t, last, level, resting)) {
                n++;
                last = t;
            }
        }
        return n;
    }

    /**
     * A run of the TV's own Watchlist changes (Watchlist.Changes: the code Details and Home call) on threads of its
     * own: a main thread that asks and is told, the writer, and lookups. Only the prefs are a Watchlist in memory
     * (FakeStore: no lock of its own). Waits are latches; each wait gives up after 5 s and fails the check.
     */
    private static final class Rig {
        final Object lock = new Object();
        final FakeStore store = new FakeStore();
        final java.util.concurrent.ExecutorService io = java.util.concurrent.Executors.newCachedThreadPool(daemon("test-io"));
        final java.util.concurrent.ExecutorService writer = java.util.concurrent.Executors.newSingleThreadExecutor(daemon("test-writer"));
        final java.util.concurrent.ExecutorService main = java.util.concurrent.Executors.newSingleThreadExecutor(daemon("test-main"));
        /** Each lookup takes the next gate, if there is one, and waits for it. */
        final java.util.concurrent.ConcurrentLinkedQueue<java.util.concurrent.CountDownLatch> gates = new java.util.concurrent.ConcurrentLinkedQueue<>();
        final List<String> looked = java.util.Collections.synchronizedList(new ArrayList<String>());
        /** A permit each time a lookup has taken its gate (or found none). */
        final java.util.concurrent.Semaphore started = new java.util.concurrent.Semaphore(0);
        volatile java.util.function.Consumer<Nuvio.Item> fill;
        final java.util.concurrent.BlockingQueue<String> told = new java.util.concurrent.LinkedBlockingQueue<>();
        final Watchlist.Changes ch;

        Rig(int rev, String id) {
            store.rev = rev;
            store.id = id;
            ch = new Watchlist.Changes(io, writer, main, lock, store, copy -> {
                looked.add(copy.title);
                java.util.concurrent.CountDownLatch g = gates.poll();
                started.release();
                if (g != null) await(g);
                java.util.function.Consumer<Nuvio.Item> f = fill;
                if (f != null) f.accept(copy);
            });
        }

        /** Waits until the next lookup has taken its gate: the lookups run side by side, so each takes its own in turn. */
        void lookupStarted() {
            try {
                if (!started.tryAcquire(5, java.util.concurrent.TimeUnit.SECONDS)) throw new AssertionError("no lookup started");
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
        }

        /** A gate the next lookup waits for. */
        java.util.concurrent.CountDownLatch gate() {
            java.util.concurrent.CountDownLatch g = new java.util.concurrent.CountDownLatch(1);
            gates.add(g);
            return g;
        }

        Watchlist.ProfileSnapshot on() {
            return new Watchlist.ProfileSnapshot(store.rev, store.id);
        }

        Watchlist.Done tell(String who) {
            return x -> told.add(who + " " + x);
        }

        /** Saves on the main thread: the call itself comes back at once (within 5 s), whatever the change waits for. */
        void add(final Nuvio.Item it, final Watchlist.ProfileSnapshot p, final String who) {
            ask(() -> ch.add(it, p, tell(who)));
        }

        void remove(final Nuvio.Item it, final Watchlist.ProfileSnapshot p, final String who) {
            ask(() -> ch.remove(it, p, tell(who)));
        }

        void ask(Runnable r) {
            read(() -> {
                r.run();
                return null;
            });
        }

        <T> T read(java.util.concurrent.Callable<T> c) {
            try {
                return main.submit(c).get(5, java.util.concurrent.TimeUnit.SECONDS);
            } catch (java.util.concurrent.TimeoutException e) {
                throw new AssertionError("the main thread waited");
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        }

        /** The next {@code n} ends told, in the order told. */
        List<String> ends(int n) {
            List<String> out = new ArrayList<>();
            try {
                for (int i = 0; i < n; i++) {
                    String s = told.poll(5, java.util.concurrent.TimeUnit.SECONDS);
                    if (s == null) throw new AssertionError("only told " + out);
                    out.add(s);
                }
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
            return out;
        }

        /** A profile switch or a restore, as Profiles and Backup make them: under the lock, with a new revision. */
        void profile(int rev, String id, Nuvio.Item... list) {
            synchronized (lock) {
                store.rev = rev;
                store.id = id;
                store.list = new ArrayList<>(Arrays.asList(list));
            }
        }

        int pending() {
            return read(() -> ch.pending.size());
        }

        void close() {
            io.shutdownNow();
            writer.shutdownNow();
            main.shutdownNow();
        }
    }

    private static java.util.concurrent.ThreadFactory daemon(final String name) {
        return r -> {
            Thread t = new Thread(r, name);
            t.setDaemon(true);
            return t;
        };
    }

    private static void await(java.util.concurrent.CountDownLatch l) {
        try {
            if (!l.await(5, java.util.concurrent.TimeUnit.SECONDS)) throw new AssertionError("a latch never opened");
        } catch (InterruptedException e) {
            throw new AssertionError(e);
        }
    }

    private static Nuvio.Item addonFilm(String title, String imdb, String year) {
        Nuvio.Item it = film(title, imdb);
        it.year = year;
        it.addonArt = true;
        return it;
    }

    private static List<String> sorted(List<String> l) {
        List<String> out = new ArrayList<>(l);
        java.util.Collections.sort(out);
        return out;
    }

    /** Runs {@code r} once, the first time the store is read (on the writer, holding the lock). */
    private static Runnable once(final Runnable r) {
        final java.util.concurrent.atomic.AtomicBoolean done = new java.util.concurrent.atomic.AtomicBoolean();
        return () -> {
            if (done.compareAndSet(false, true)) r.run();
        };
    }

    /** 1.5.0, Codex's beta.5 review: Watchlist changes made one at a time, per profile, and titles told apart by id. */
    private static void v150WatchlistChecks() throws Exception {
        // ---- Which titles are the same (pure helper checks: Watchlist.Ident, which every match goes through)
        Nuvio.Item qa84 = film("QA Film", "tt1000001"), qa21 = film("QA Film", "tt1000002");
        qa84.year = "1984";
        qa21.year = "2021";
        truth(!Watchlist.same(qa84, qa21), "same name, two IMDb ids: two films");
        truth(Watchlist.same(film("Dune", "tt1160419"), film("Dune: Part One", "tt1160419")), "one IMDb id under two names: one film");
        Nuvio.Item t1 = film("QA", null), t2 = film("QA", null);
        t1.tmdbId = 1;
        t2.tmdbId = 2;
        truth(!Watchlist.same(t1, t2), "same name, two TMDB ids: two titles");
        Nuvio.Item s1 = film("QA", null);
        s1.type = "series";
        s1.tmdbId = 1;
        truth(!Watchlist.same(t1, s1), "TMDB film 1 and TMDB series 1 aren't one title");
        Nuvio.Item filmQa = film("QA", null), seriesQa = film("QA", null);
        seriesQa.type = "series";
        truth(!Watchlist.same(filmQa, seriesQa), "by name: a film isn't the series of the same name");
        Nuvio.Item aliasQa = film("QA", null), matchedQa = film("QA", null);
        aliasQa.type = "tv";
        matchedQa.type = null;
        matchedQa.matchType = "tv";
        truth(Watchlist.same(seriesQa, aliasQa) && Watchlist.same(seriesQa, matchedQa), "\"tv\", and a TMDB tv match, are series");
        Nuvio.Item n84 = film("QA Film", null), n21 = film("QA Film", null), nNone = film(" qa film ", null);
        n84.year = "1984";
        n21.year = "2021-03-04";
        truth(!Watchlist.same(n84, n21), "by name: two years are two films");
        truth(Watchlist.same(n84, nNone), "by name: a year on one side only doesn't tell them apart");
        Nuvio.Item imdbOnly = film("Dune", "tt0087182"), tmdbOnly = film("Dune", null);
        imdbOnly.year = "1984";
        tmdbOnly.tmdbId = 438631;
        tmdbOnly.year = "2021";
        truth(!Watchlist.same(imdbOnly, tmdbOnly), "an IMDb id on one, a TMDB id on the other: by name and year");
        tmdbOnly.year = "1984";
        truth(Watchlist.same(imdbOnly, tmdbOnly), "and the same name and year match");
        Nuvio.Item both = film("Dune", "tt1160419");
        both.tmdbId = 438631;
        Nuvio.Item tmdbDune = film("Dune (2021)", null);
        tmdbDune.tmdbId = 438631;
        truth(Watchlist.same(both, tmdbDune), "the TMDB id decides when only that is on both");
        equal("2021", Watchlist.Ident.yearOf("2021–2023"), "a series' years start with its first");
        truth(Watchlist.Ident.yearOf("abcd") == null && Watchlist.Ident.yearOf("21") == null && Watchlist.Ident.yearOf(null) == null,
                "no year");

        // ---- The steps that write (production code with a Watchlist in memory): matching as above
        final Object lock = new Object();
        FakeStore one = new FakeStore();
        one.rev = 1;
        one.id = "p1";
        one.list.add(qa84);
        equal(Watchlist.Result.SAVED, Watchlist.commitAdd(lock, one, qa21, 1, "p1"), "the 2021 film isn't saved already because the 1984 one is");
        equal(Arrays.asList("tt1000002", "tt1000001"), imdbs(one.list), "both kept");
        equal(Watchlist.Result.REMOVED, Watchlist.commitRemove(lock, one, Watchlist.Ident.of(qa84), 1, "p1"), "removed");
        equal(Arrays.asList("tt1000002"), imdbs(one.list), "only the 1984 film goes");
        equal(Watchlist.Result.NOT_SAVED, Watchlist.commitRemove(lock, one, Watchlist.Ident.of(qa84), 1, "p1"), "gone already: nothing changes");
        equal(Watchlist.Result.PROFILE_CHANGED, Watchlist.commitRemove(lock, one, Watchlist.Ident.of(qa21), 0, "p1"), "asked on another revision: nothing changes");
        equal(Arrays.asList("tt1000002"), imdbs(one.list), "still there");

        // ---- Finding 1: changes at the same time (the TV's change path; main, writer and lookup threads)
        // 1. Codex's case: an add-on save has read [Seed] when Save is pressed for another title. The press comes back
        // at once, its write waits for the add-on save's, and neither is lost.
        {
            final Rig r = new Rig(1, "p1");
            try {
                r.store.list.add(film("Seed", "tt10"));
                final java.util.concurrent.CountDownLatch read = new java.util.concurrent.CountDownLatch(1), goOn = new java.util.concurrent.CountDownLatch(1);
                r.store.onLoad = once(() -> {
                    read.countDown();
                    await(goOn);
                });
                r.add(addonFilm("Addon", "tt11", null), r.on(), "Addon");
                await(read); // it has read [Seed] and holds the lock
                r.add(film("Manual", "tt12"), r.on(), "Manual");
                truth(r.read(() -> r.ch.pending.busy(true, film("Manual", "tt12"), r.on())) && r.told.isEmpty()
                        && titles(r.store.list).equals(Arrays.asList("Seed")), "the press came back; its write waits for the save under way");
                goOn.countDown();
                equal(Arrays.asList("Addon SAVED", "Manual SAVED"), r.ends(2), "both saved, in the order they came");
                equal(Arrays.asList("Manual", "Addon", "Seed"), titles(r.store.list), "neither lost");
                equal(0, r.pending(), "nothing under way");
            } finally {
                r.close();
            }
        }

        // 2. A removal while an add-on save holds its read: the removed title doesn't come back.
        {
            final Rig r = new Rig(1, "p1");
            try {
                r.store.list.add(film("X", "tt20"));
                r.store.list.add(film("Y", "tt21"));
                final java.util.concurrent.CountDownLatch read = new java.util.concurrent.CountDownLatch(1), goOn = new java.util.concurrent.CountDownLatch(1);
                r.store.onLoad = once(() -> {
                    read.countDown();
                    await(goOn);
                });
                r.add(addonFilm("Addon", "tt22", null), r.on(), "Addon");
                await(read);
                r.remove(film("X", "tt20"), r.on(), "X");
                truth(r.read(() -> r.ch.pending.state(film("X", "tt20"), r.on(), null)) == Watchlist.State.REMOVING,
                        "Removing… until it's written");
                goOn.countDown();
                equal(Arrays.asList("Addon SAVED", "X REMOVED"), r.ends(2), "saved, then removed");
                equal(Arrays.asList("Addon", "Y"), titles(r.store.list), "X stays gone, nothing else lost");
            } finally {
                r.close();
            }
        }

        // 3. A restore holds the lock when a save and a removal are asked: the main thread doesn't wait for it, and
        // neither lands in the restored Watchlist.
        {
            final Rig r = new Rig(5, "p1");
            final Rig rr = r;
            final java.util.concurrent.CountDownLatch held = new java.util.concurrent.CountDownLatch(1), restored = new java.util.concurrent.CountDownLatch(1);
            Thread restore = new Thread(() -> {
                synchronized (rr.lock) {
                    held.countDown();
                    await(restored);
                    rr.store.rev = 6; // same profile id, new revision, its own Watchlist
                    rr.store.list = new ArrayList<>(Arrays.asList(film("Restored", "tt9")));
                }
            });
            try {
                r.store.list.add(film("Old", "tt1"));
                restore.start();
                await(held);
                Watchlist.ProfileSnapshot asked = r.on();
                r.add(film("New", "tt2"), asked, "New");
                r.remove(film("Old", "tt1"), asked, "Old");
                equal(2, r.pending(), "both asked while the restore holds the lock, and the main thread went on");
                restored.countDown();
                equal(Arrays.asList("New PROFILE_CHANGED", "Old PROFILE_CHANGED"), r.ends(2), "after the restore: neither made");
                equal(Arrays.asList("Restored"), titles(r.store.list), "the restored Watchlist is left as it is");
                truth(!r.store.log.contains("save"), "nothing written");
            } finally {
                restored.countDown();
                restore.join(5000);
                r.close();
            }
        }

        // 4. A restore that comes between a change's read and its write waits for the write (then replaces it).
        {
            final Rig r = new Rig(5, "p1");
            try {
                r.store.list.add(film("Old", "tt1"));
                final Rig r4 = r;
                final Thread[] late = new Thread[1];
                r.store.onLoad = once(() -> {
                    late[0] = new Thread(() -> {
                        synchronized (r4.lock) {
                            r4.store.log.add("restore");
                            r4.store.rev = 6;
                            r4.store.list = new ArrayList<>(Arrays.asList(film("Restored", "tt9")));
                        }
                    });
                    late[0].start();
                    waitBlocked(late[0]); // the restore waits while the change holds the lock
                });
                r.add(film("New", "tt2"), r.on(), "New");
                equal(Arrays.asList("New SAVED"), r.ends(1), "saved before the restore");
                late[0].join(5000);
                equal(Arrays.asList("load", "save", "restore"), new ArrayList<>(r.store.log), "the restore came after the write, not between");
                equal(Arrays.asList("Restored"), titles(r.store.list), "and its Watchlist is the one kept");
            } finally {
                r.close();
            }
        }

        // ---- Finding 2: a save under way belongs to the profile it was asked on, as that was then
        // A -> B: B's own press of the same title isn't A's; A's end (cancelled) leaves B's alone.
        {
            final Rig r = new Rig(1, "a");
            try {
                final Nuvio.Item qa = addonFilm("QA", "tt30", null);
                java.util.concurrent.CountDownLatch gA = r.gate(), gB = r.gate();
                r.add(qa, r.on(), "A");
                r.lookupStarted();
                r.profile(2, "b"); // switch to B
                truth(!r.read(() -> r.ch.pending.busy(true, qa, r.on())), "on B, A's save isn't shown as B's");
                r.add(qa, r.on(), "B");
                r.lookupStarted();
                equal(2, r.pending(), "B's press started its own save");
                gA.countDown();
                equal(Arrays.asList("A PROFILE_CHANGED"), r.ends(1), "A's: not saved anywhere");
                truth(r.read(() -> r.ch.pending.state(qa, r.on(), null)) == Watchlist.State.SAVING, "B's is still under way: Saving…");
                gB.countDown();
                equal(Arrays.asList("B SAVED"), r.ends(1), "B's is saved");
                equal(Arrays.asList("QA"), titles(r.store.list), "in B's Watchlist");
                equal(0, r.pending(), "nothing under way");
            } finally {
                r.close();
            }
        }

        // A -> B -> A: back on A (a new revision), a press doesn't join A's old save; it's saved, the old one isn't.
        {
            final Rig r = new Rig(1, "a");
            try {
                final Nuvio.Item qa = addonFilm("QA", "tt30", null);
                java.util.concurrent.CountDownLatch gOld = r.gate();
                r.add(qa, r.on(), "A1");
                r.lookupStarted();
                r.profile(2, "b");
                r.profile(3, "a");
                r.add(qa, r.on(), "A3");
                equal(Arrays.asList("A3 SAVED"), r.ends(1), "the new press is saved while the old one still looks it up");
                gOld.countDown();
                equal(Arrays.asList("A1 PROFILE_CHANGED"), r.ends(1), "the old one isn't");
                equal(Arrays.asList("QA"), titles(r.store.list), "saved once");
                equal(2, r.looked.size(), "each looked up on its own");
            } finally {
                r.close();
            }
        }

        // A restore with the same profile id and a new revision: the same.
        {
            final Rig r = new Rig(1, "a");
            try {
                final Nuvio.Item qa = addonFilm("QA", "tt30", null);
                java.util.concurrent.CountDownLatch gOld = r.gate();
                r.add(qa, r.on(), "before");
                r.lookupStarted();
                r.profile(2, "a", film("Restored", "tt9"));
                truth(!r.read(() -> r.ch.pending.busy(true, qa, r.on())), "after the restore, the save from before isn't shown");
                r.add(qa, r.on(), "after");
                equal(Arrays.asList("after SAVED"), r.ends(1), "the press after the restore is saved");
                gOld.countDown();
                equal(Arrays.asList("before PROFILE_CHANGED"), r.ends(1), "the one from before isn't");
                equal(Arrays.asList("QA", "Restored"), titles(r.store.list), "once, in the restored Watchlist");
            } finally {
                r.close();
            }
        }

        // The same profile generation: a second press still joins the first (one lookup, both told)
        {
            final Rig r = new Rig(1, "a");
            try {
                final Nuvio.Item qa = addonFilm("QA", "tt30", null);
                java.util.concurrent.CountDownLatch g = r.gate();
                r.add(qa, r.on(), "first");
                r.lookupStarted();
                r.add(addonFilm("QA", "tt30", null), r.on(), "second");
                equal(1, r.pending(), "the second press joined");
                g.countDown();
                equal(Arrays.asList("first SAVED", "second SAVED"), r.ends(2), "both told");
                equal(1, r.looked.size(), "looked up once");
            } finally {
                r.close();
            }
        }

        // ---- Finding 3: saves under way told apart as titles are (the change path)
        // Same name, different IMDb ids and years: two saves.
        {
            final Rig r = new Rig(1, "a");
            try {
                java.util.concurrent.CountDownLatch g = r.gate(), g2 = r.gate();
                r.add(addonFilm("QA Film", "tt1000001", "1984"), r.on(), "1984");
                r.lookupStarted();
                r.add(addonFilm("QA Film", "tt1000002", "2021"), r.on(), "2021");
                r.lookupStarted();
                equal(2, r.pending(), "the 2021 film doesn't join the 1984 one's save");
                g.countDown();
                g2.countDown();
                equal(Arrays.asList("1984 SAVED", "2021 SAVED"), sorted(r.ends(2)), "both saved");
                equal(Arrays.asList("tt1000001", "tt1000002"), sorted(imdbs(r.store.list)), "both in the Watchlist");
            } finally {
                r.close();
            }
        }

        // Same IMDb id under another name: one save.
        {
            final Rig r = new Rig(1, "a");
            try {
                java.util.concurrent.CountDownLatch g = r.gate();
                r.add(addonFilm("Dune", "tt1160419", null), r.on(), "Dune");
                r.lookupStarted();
                r.add(addonFilm("Dune: Part One", "tt1160419", null), r.on(), "Part One");
                equal(1, r.pending(), "one save");
                g.countDown();
                equal(Arrays.asList("Dune SAVED", "Part One SAVED"), r.ends(2), "both told");
                equal(1, r.store.list.size(), "saved once");
            } finally {
                r.close();
            }
        }

        // Different TMDB ids under one name: two saves.
        {
            final Rig r = new Rig(1, "a");
            try {
                java.util.concurrent.CountDownLatch g = r.gate(), g2 = r.gate();
                Nuvio.Item a1 = addonFilm("QA", null, null), a2 = addonFilm("QA", null, null);
                a1.tmdbId = 101;
                a2.tmdbId = 102;
                r.add(a1, r.on(), "101");
                r.lookupStarted();
                r.add(a2, r.on(), "102");
                r.lookupStarted();
                equal(2, r.pending(), "two saves");
                g.countDown();
                g2.countDown();
                equal(Arrays.asList("101 SAVED", "102 SAVED"), sorted(r.ends(2)), "both saved");
                equal(2, r.store.list.size(), "both in the Watchlist");
            } finally {
                r.close();
            }
        }

        // A film and the series of the same name, without ids: two saves.
        {
            final Rig r = new Rig(1, "a");
            try {
                java.util.concurrent.CountDownLatch g = r.gate(), g2 = r.gate();
                Nuvio.Item f = addonFilm("QA", null, null), sr = addonFilm("QA", null, null);
                sr.type = "series";
                r.add(f, r.on(), "film");
                r.lookupStarted();
                r.add(sr, r.on(), "series");
                r.lookupStarted();
                equal(2, r.pending(), "two saves");
                g.countDown();
                g2.countDown();
                equal(Arrays.asList("film SAVED", "series SAVED"), sorted(r.ends(2)), "both saved");
                equal(2, r.store.list.size(), "both in the Watchlist");
            } finally {
                r.close();
            }
        }

        // The lookup fills in the copy's ids after the first press (and Details' load the card's): presses of the
        // same title still join, by name or by the card itself.
        {
            final Rig r = new Rig(1, "a");
            try {
                java.util.concurrent.CountDownLatch g = r.gate();
                r.fill = copy -> {
                    copy.tmdbId = 438631;
                    copy.imdbId = "tt1160419";
                };
                final Nuvio.Item card = addonFilm("Dune", null, null);
                r.add(card, r.on(), "first");
                r.lookupStarted();
                r.ask(() -> {
                    card.tmdbId = 438631; // Details' own load, on the main thread
                    card.imdbId = "tt1160419";
                });
                r.add(card, r.on(), "same card");
                r.add(addonFilm("Dune", null, null), r.on(), "by name");
                equal(1, r.pending(), "both joined the first");
                g.countDown();
                equal(Arrays.asList("first SAVED", "same card SAVED", "by name SAVED"), r.ends(3), "all told");
                equal(1, r.looked.size(), "looked up once");
                equal(Arrays.asList("tt1160419"), imdbs(r.store.list), "saved once, with the ids found");
            } finally {
                r.close();
            }
        }
    }

    private static List<String> imdbs(List<Nuvio.Item> l) {
        List<String> out = new ArrayList<>();
        for (Nuvio.Item it : l) out.add(it.imdbId);
        return out;
    }

    /** 1.5.0, Codex's second review: Watchlist save vs restore, the Save label, shelf picks, shelf load order. */
    private static void v150FollowUpChecks() throws Exception {
        final Object lock = new Object();

        // 1a. A restore holds the profile lock when the save's last step comes: the save waits, then sees the new
        // profile revision and writes nothing (the old profile's title doesn't land in the restored Watchlist).
        final FakeStore st = new FakeStore();
        st.rev = 5;
        st.id = "p1";
        st.list.add(film("Old", "tt1"));
        final Watchlist.Result[] got = new Watchlist.Result[1];
        Thread commit = new Thread(() -> got[0] = Watchlist.commitAdd(lock, st, film("New", "tt2"), 5, "p1"));
        synchronized (lock) {
            commit.start();
            waitBlocked(commit); // the save waits for the restore
            st.rev = 6; // the restore: same profile id, new revision, its own Watchlist
            st.list = new ArrayList<>(Arrays.asList(film("Restored", "tt9")));
        }
        commit.join(5000);
        equal(Watchlist.Result.PROFILE_CHANGED, got[0], "a restore before the save's last step: not saved");
        equal(Arrays.asList("Restored"), titles(st.list), "the restored Watchlist is left as it is");
        truth(!st.log.contains("save"), "nothing written");

        // 1b. The save's check, read and write are one step: a restore that comes in between waits for the write,
        // so the save can't write back an old Watchlist over the restored one.
        final FakeStore st2 = new FakeStore();
        st2.rev = 5;
        st2.id = "p1";
        st2.list.add(film("Old", "tt1"));
        final Thread[] restore = new Thread[1];
        st2.onLoad = () -> {
            restore[0] = new Thread(() -> {
                synchronized (lock) {
                    st2.log.add("restore");
                    st2.rev = 6;
                    st2.list = new ArrayList<>(Arrays.asList(film("Restored", "tt9")));
                }
            });
            restore[0].start();
            waitBlocked(restore[0]); // the restore waits while the save holds the lock
        };
        Watchlist.Result r = Watchlist.commitAdd(lock, st2, film("New", "tt2"), 5, "p1");
        restore[0].join(5000);
        equal(Watchlist.Result.SAVED, r, "saved before the restore");
        equal(Arrays.asList("load", "save", "restore"), new ArrayList<>(st2.log), "the restore came after the write, not between");
        equal(Arrays.asList("Restored"), titles(st2.list), "and its Watchlist is the one kept");

        // 1c. Other ends: saved meanwhile, another profile, the newest first, at most 40
        FakeStore st3 = new FakeStore();
        st3.rev = 2;
        st3.id = "p1";
        st3.list.add(film("Film", "tt5"));
        equal(Watchlist.Result.ALREADY_SAVED, Watchlist.commitAdd(lock, st3, film("Film (2024)", "tt5"), 2, "p1"), "saved meanwhile (same IMDb id)");
        truth(!st3.log.contains("save"), "then nothing is written");
        st3.id = "p2";
        st3.rev = 3;
        equal(Watchlist.Result.PROFILE_CHANGED, Watchlist.commitAdd(lock, st3, film("Other", "tt6"), 2, "p1"), "another profile is on");
        FakeStore full = new FakeStore();
        full.rev = 1;
        full.id = "p1";
        for (int i = 0; i < Watchlist.MAX; i++) full.list.add(film("T" + i, "tt" + (100 + i)));
        equal(Watchlist.Result.SAVED, Watchlist.commitAdd(lock, full, film("Newest", "tt7"), 1, "p1"), "saved");
        equal(Watchlist.MAX, full.list.size(), "at most " + Watchlist.MAX);
        equal("Newest", full.list.get(0).title, "the newest first");

        // 1d. The profile asked on, read as one: a switch while it's read is read again (never rev 7 with p2)
        final int[] rev = {7};
        final String[] id = {"p1"};
        final int[] idReads = {0};
        Watchlist.ProfileSnapshot snap = Watchlist.ProfileSnapshot.read(() -> rev[0], () -> {
            String v = id[0];
            if (idReads[0]++ == 0) { rev[0] = 8; id[0] = "p2"; } // the switch, right after the id was read
            return v;
        });
        truth(snap.rev == 8 && "p2".equals(snap.id), "a switch while reading: read again (" + snap.rev + "/" + snap.id + ")");
        final int[] moving = {0};
        snap = Watchlist.ProfileSnapshot.read(() -> moving[0]++, () -> "p" + moving[0]);
        truth(snap.rev == 6 && "p7".equals(snap.id) && moving[0] == 8,
                "changes one after another: 4 tries, then the revision from before the last id (" + snap.rev + "/" + snap.id + ")");
        truth(!ForYou.sameProfile(snap.rev, snap.id, 7, "p7"), "older than the one on by then: a change asked with it is refused");

        // 5. The Save label and the save's end, in either order (a controlled run of Watchlist.Pending, the same
        // bookkeeping Details and Home use; the label is Watchlist.saveLabel, as Details shows it)
        final Watchlist.Pending saves = new Watchlist.Pending();
        final Watchlist.ProfileSnapshot on = new Watchlist.ProfileSnapshot(3, "p1");
        final Nuvio.Item shown = film("Film", "tt5");
        final boolean[] inList = {false};
        final java.util.function.Supplier<String> label = () -> {
            Watchlist.State busy = saves.state(shown, on, null);
            return Watchlist.saveLabel(busy != null ? busy : inList[0] ? Watchlist.State.SAVED : Watchlist.State.NOT_SAVED);
        };
        final List<String> told = new ArrayList<>();
        Watchlist.Pending.Op op = saves.begin(true, shown, on, null);
        equal(Watchlist.saveLabel(Watchlist.State.SAVING), label.get(), "pressed: Saving…, not Saved");
        truth(saves.join(true, shown, on, x -> told.add(label.get())), "Details waits for the save under way");
        equal(Watchlist.saveLabel(Watchlist.State.SAVING), label.get(), "Details' own load ends first: still Saving… (not + Watchlist)");
        truth(saves.join(true, film("Film", "tt5"), on, x -> told.add("second " + x)), "a second press (another row, same title) starts nothing");
        inList[0] = true;
        saves.end(op, Watchlist.Result.SAVED);
        equal(Arrays.asList(Watchlist.saveLabel(Watchlist.State.SAVED), "second SAVED"), told, "the end: Saved, and both are told");
        truth(!saves.busy(true, shown, on), "no longer under way");
        equal(Watchlist.saveLabel(Watchlist.State.SAVED), label.get(), "Details' load ending after the save: Saved");
        told.clear();
        inList[0] = false;
        op = saves.begin(true, shown, on, x -> told.add(x + " " + label.get()));
        saves.end(op, Watchlist.Result.PROFILE_CHANGED);
        equal(Arrays.asList("PROFILE_CHANGED " + Watchlist.saveLabel(Watchlist.State.NOT_SAVED)), told, "another profile meanwhile: + Watchlist again");
        truth(!saves.join(true, film("Else", "tt8"), on, null), "nothing under way for another title");
        equal("\u2713 Saved", Watchlist.saveLabel(Watchlist.State.SAVED), "Saved only when written");
        equal("Saving\u2026", Watchlist.saveLabel(Watchlist.State.SAVING), "while saving: Saving…");

        // 2. Shelf picks: only a list known to be gone loses its place (Codex's case: B not read yet)
        List<String> picked = Arrays.asList("A|movie|top", "B|series|new");
        equal(picked, Addons.keepPicked(picked, setOf("A", "B"), setOf("A"), setOf("A|movie|top")), "B not read yet: its pick stays");
        equal(picked, Addons.keepPicked(picked, setOf("A", "B"), setOf("A", "B"), setOf("A|movie|top", "B|series|new")), "both read: both stay");
        equal(Arrays.asList("A|movie|top"), Addons.keepPicked(picked, setOf("A", "B"), setOf("A", "B"), setOf("A|movie|top")), "B read without that list: it goes");
        equal(Arrays.asList("A|movie|top"), Addons.keepPicked(picked, setOf("A"), setOf("A"), setOf("A|movie|top")), "B removed: it goes");
        equal(new ArrayList<String>(), Addons.keepPicked(Arrays.asList("junk"), setOf("A"), setOf("A"), setOf()), "a key of no add-on goes");

        // 4. Shelf load order (HomeActivity.ShelfLoads, as Home uses it): Codex's slow add-on on a profile switch
        HomeActivity.ShelfLoads loads = new HomeActivity.ShelfLoads();
        int a = loads.begin();
        truth(loads.startNet(), "profile A's load asks the add-ons (a slow one)");
        truth(loads.savedWanted(a), "A's saved copies go up");
        int b = loads.begin(); // switch to profile B
        truth(!loads.startNet(), "B's load waits for A's turn with the add-ons");
        truth(loads.savedWanted(b), "but B's saved copies go up at once");
        truth(!loads.savedWanted(a), "A's saved copies, if late, don't");
        truth(loads.netDone(), "A's add-ons answer: B asks next");
        truth(!loads.netWanted(a), "A's answer isn't shown");
        truth(loads.startNet(), "B's turn");
        truth(loads.netWanted(b), "B's answer is shown");
        loads.netShown(b);
        truth(!loads.savedWanted(b), "B's saved copies after its fresh answer don't replace it");
        truth(!loads.netDone(), "nothing waits after B");
    }

    /** A TV list served from memory for the paging checks: genre -> its pages, in order (ids only). */
    private static Addons.Pager.Source pages(final java.util.Map<String, List<List<String>>> byGenre, final List<String> asked) {
        return (genre, skip) -> {
            asked.add(genre + "@" + skip);
            List<List<String>> l = byGenre.get(genre);
            int at = 0, page = 0;
            while (l != null && page < l.size() && at < skip) at += l.get(page++).size();
            return l == null || page >= l.size() ? new ArrayList<String>() : l.get(page);
        };
    }

    /** 1.5.0, Codex review: genre paging, manifest lists, restore counter, TMDB pictures for known ids. */
    private static void v150CodexChecks() throws Exception {
        // Codex's case: Sports lists A; English lists A, then B on its second page. B must not go missing.
        java.util.Map<String, List<List<String>>> byGenre = new java.util.HashMap<>();
        byGenre.put("Sports", Arrays.asList(Arrays.asList("A")));
        byGenre.put("English", Arrays.asList(Arrays.asList("A"), Arrays.asList("B")));
        List<String> asked = new ArrayList<>();
        Addons.Pager got = Addons.Pager.collect(Arrays.asList("Sports", "English"), true, 3000, pages(byGenre, asked), () -> false);
        equal(Arrays.asList("A", "B"), new ArrayList<>(got.genresById.keySet()), "a channel on a later page of a later genre is read");
        equal(Arrays.asList("Sports", "English"), new ArrayList<>(got.genresById.get("A")), "a channel listed under two genres keeps both");
        equal(Arrays.asList("English"), new ArrayList<>(got.genresById.get("B")), "and the other its own");
        truth(got.complete, "the whole list was read");
        equal(Arrays.asList("Sports@0", "Sports@1", "English@0", "English@1", "English@2"), asked, "each genre is paged to its end");

        // a list that ignores "skip" gives the same page again: one extra request, then it stops
        java.util.Map<String, List<List<String>>> same = new java.util.HashMap<>();
        List<String> pg = Arrays.asList("X", "Y");
        same.put(null, Arrays.asList(pg, pg, pg, pg, pg));
        asked.clear();
        got = Addons.Pager.collect(Arrays.asList((String) null), true, 3000, pages(same, asked), () -> false);
        equal(2, asked.size(), "a list that ignores skip is asked twice, not thirty times");
        equal(Arrays.asList("X", "Y"), new ArrayList<>(got.genresById.keySet()), "its channels once");
        truth(got.genresById.get("X").isEmpty(), "a list without genres gives none");

        // no paging: one request per genre
        asked.clear();
        got = Addons.Pager.collect(Arrays.asList("Sports", "English"), false, 3000, pages(byGenre, asked), () -> false);
        equal(Arrays.asList("Sports@0", "English@0"), asked, "a list without skip: the first page of each genre");

        // the channel cap
        java.util.Map<String, List<List<String>>> big = new java.util.HashMap<>();
        big.put("G1", Arrays.asList(Arrays.asList("a", "b", "c")));
        big.put("G2", Arrays.asList(Arrays.asList("a", "d", "e")));
        got = Addons.Pager.collect(Arrays.asList("G1", "G2"), false, 4, pages(big, new ArrayList<>()), () -> false);
        equal(Arrays.asList("a", "b", "c", "d"), new ArrayList<>(got.genresById.keySet()), "at most the cap of channels");
        equal(Arrays.asList("G1", "G2"), new ArrayList<>(got.genresById.get("a")), "a known channel still gets its genre at the cap");

        // stopping: cancelled, a server that never answers, one that falters twice
        final int[] calls = {0};
        got = Addons.Pager.collect(Arrays.asList("Sports", "English"), true, 3000, pages(byGenre, new ArrayList<>()), () -> ++calls[0] > 1);
        truth(!got.complete && got.genresById.containsKey("A"), "cancelled: what came so far, not complete");
        Addons.Pager.Source down = (g, skip) -> { throw new Stremio.Failure("down", true); };
        boolean threw = false;
        try { Addons.Pager.collect(Arrays.asList("a", "b", "c"), true, 3000, down, () -> false); } catch (Stremio.Failure f) { threw = true; }
        truth(threw, "a server that doesn't answer at all is a failure at once");
        final List<String> tries = new ArrayList<>();
        Addons.Pager.Source falters = (g, skip) -> {
            tries.add(g);
            if (!"g1".equals(g)) throw new Stremio.Failure("busy", true);
            return skip == 0 ? Arrays.asList("k") : new ArrayList<String>();
        };
        got = Addons.Pager.collect(Arrays.asList("g1", "g2", "g3", "g4", "g5"), true, 3000, falters, () -> false);
        truth(!got.complete && got.genresById.containsKey("k"), "a faltering server: what came, not complete (the saved list is kept)");
        equal(Arrays.asList("g1", "g1", "g2", "g3"), tries, "and it isn't asked for every other genre");

        // manifest lists: each text once, in order, bounded, in one pass
        equal(Arrays.asList("tv", "movie"), Stremio.distinct(Arrays.asList("tv", "", "movie", "tv", 7, null), 10), "texts once, in order");
        List<Object> many = new ArrayList<>();
        for (int i = 0; i < 80_000; i++) many.add("genre " + i);
        long t0 = System.nanoTime();
        List<String> kept = Stremio.distinct(many, Stremio.MAX_LIST);
        List<Object> repeats = new ArrayList<>();
        for (int i = 0; i < 80_000; i++) repeats.add(i % 2 == 0 ? "Sport" : "News");
        List<String> two = Stremio.distinct(repeats, Stremio.MAX_LIST);
        long ms = (System.nanoTime() - t0) / 1_000_000;
        equal(Stremio.MAX_LIST, kept.size(), "80,000 genres: the first thousand are kept");
        equal(Arrays.asList("Sport", "News"), two, "80,000 repeats: two genres");
        truth(ms < 2000, "80,000 values are sorted out in a moment, not seconds (" + ms + " ms)");

        // a restore always moves the add-on counter on, so the guide lets go of removed add-ons
        equal(1, Backup.Policy.nextRevision(null), "no counter before: 1");
        equal(6, Backup.Policy.nextRevision(5), "one more than before");
        equal(1, Backup.Policy.nextRevision("5"), "not a number: 1");

        // TMDB pictures for a title whose id is known, when its own couldn't be saved
        Nuvio.Item bare = new Nuvio.Item();
        truth(Streaming.Art.missing(bare), "no pictures");
        truth(Streaming.Art.fill(bare, "/back.jpg", "/post.jpg"), "TMDB's pictures go in");
        equal(Streaming.Art.BACKDROP + "/back.jpg", bare.poster, "the backdrop");
        equal(Streaming.Art.POSTER + "/post.jpg", bare.posterTall, "the poster");
        truth(!Streaming.Art.missing(bare), "nothing missing then");
        Nuvio.Item own = new Nuvio.Item();
        own.poster = "https://images.metahub.space/background/medium/tt1/img";
        truth(Streaming.Art.fill(own, "/back.jpg", "/post.jpg") && own.poster.contains("metahub")
                && own.posterTall.equals(Streaming.Art.POSTER + "/post.jpg"), "a picture it has stays; only the missing one is added");
        Nuvio.Item none = new Nuvio.Item();
        truth(!Streaming.Art.fill(none, "null", "") && none.poster == null && none.posterTall == null, "TMDB without pictures adds nothing");
    }

    /** 1.5.0 review: add-on redirects, and what a refreshed add-on list keeps of its channels. */
    private static void v150ReviewChecks() throws Exception {
        // redirects: http -> https and same scheme, relative ones too; never to http from https, nor anywhere else
        equal("https://new.example.com/m/manifest.json",
                Stremio.redirectTarget("http://old.example.com/m/manifest.json", "https://new.example.com/m/manifest.json"), "http to https is followed");
        equal("https://h.example.com/v2/manifest.json",
                Stremio.redirectTarget("https://h.example.com/m/manifest.json", "/v2/manifest.json"), "a relative redirect stays on its host");
        equal("http://192.168.0.10:7000/x.json", Stremio.redirectTarget("http://192.168.0.10:7000/a.json", "x.json"), "http to http on a home server");
        truth(Stremio.redirectTarget("https://h.example.com/a.json", "http://h.example.com/a.json") == null, "never from https back to http");
        truth(Stremio.redirectTarget("https://h.example.com/a.json", "stremio://h.example.com/a.json") == null
                && Stremio.redirectTarget("http://h.example.com/a.json", "file:///data/data/x") == null
                && Stremio.redirectTarget("http://h.example.com/a.json", "javascript:alert(1)") == null, "only web links");
        truth(Stremio.redirectTarget("https://h.example.com/a.json", "https://user:pw@evil.example.com/") == null, "no user:password");
        truth(Stremio.redirectTarget("https://h.example.com/a.json", "  ") == null && Stremio.redirectTarget("https://h.example.com/a.json", null) == null,
                "a redirect without a place");
        truth(Stremio.isRedirect(301) && Stremio.isRedirect(302) && Stremio.isRedirect(303) && Stremio.isRedirect(307) && Stremio.isRedirect(308)
                && !Stremio.isRedirect(200) && !Stremio.isRedirect(304) && !Stremio.isRedirect(404), "redirect codes");
        truth(Stremio.MAX_REDIRECTS == 3, "at most 3 redirects");

        // a refreshed add-on list keeps fresh schedules and links, and drops stale ones
        long now = 10_000_000L;
        Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
        Field singleton = unsafeClass.getDeclaredField("theUnsafe");
        singleton.setAccessible(true);
        Object unsafe = singleton.get(null);
        org.json.JSONArray links = (org.json.JSONArray) unsafeClass.getMethod("allocateInstance", Class.class).invoke(unsafe, org.json.JSONArray.class);
        GuideActivity.Ch fresh = ch("ao.1", "a"), stale = ch("ao.1", "b"), gone = ch("ao.1", "c"), busy = ch("ao.1", "d");
        fresh.full = true; fresh.fullAt = now - 60_000L; fresh.guide = true; fresh.progs.add(new GuideActivity.Prog());
        fresh.streams = links; fresh.streamsAt = now - 9 * 60_000L;
        stale.full = true; stale.fullAt = now - 16 * 60_000L; stale.guide = true; stale.progs.add(new GuideActivity.Prog());
        stale.streams = links; stale.streamsAt = now - 11 * 60_000L;
        busy.aoFailAt = now - 30_000L;
        GuideActivity.Ch nFresh = ch("ao.1", "a"), nStale = ch("ao.1", "b"), nNew = ch("ao.1", "e"), nBusy = ch("ao.1", "d");
        GuideActivity.carryOver(Arrays.asList(nFresh, nStale, nNew, nBusy), Arrays.asList(fresh, stale, gone, busy), now);
        truth(nFresh.full && nFresh.guide && nFresh.progs == fresh.progs && nFresh.fullAt == fresh.fullAt, "a schedule loaded a minute ago stays");
        truth(nFresh.streams == links && nFresh.streamsAt == fresh.streamsAt, "links fetched 9 minutes ago stay (Try another link)");
        truth(!nStale.full && !nStale.guide && nStale.progs.isEmpty(), "a schedule older than 15 minutes is fetched again");
        truth(nStale.streams == null, "links older than 10 minutes are fetched again");
        truth(!nNew.full && nNew.streams == null, "a new channel starts empty");
        equal(busy.aoFailAt, nBusy.aoFailAt, "a busy add-on keeps its minute");
        GuideActivity.Ch other = ch("ao.2", "a");
        GuideActivity.carryOver(Arrays.asList(other), Arrays.asList(fresh), now);
        truth(!other.full && other.streams == null, "only the same channel of the same list");
    }

    private static GuideActivity.Ch ch(String cc, String id) {
        GuideActivity.Ch c = new GuideActivity.Ch();
        c.cc = cc;
        c.id = id;
        return c;
    }

    /** 1.5.0: Stremio add-ons (links, resource URLs, schedules), Live TV on Home, wallpapers and icon packs. */
    private static void v150Checks() {
        // add-on links: whatever people paste becomes the add-on's base link
        equal("https://addon.example.com", Stremio.baseUrl("https://addon.example.com/manifest.json"), "a manifest link gives its base");
        equal("https://abc.example.com/cfg", Stremio.baseUrl("stremio://abc.example.com/cfg/manifest.json"), "a stremio:// install link is read over https");
        equal("https://abc.example.com/x", Stremio.baseUrl("  abc.example.com/x/manifest.json?y=1#z "), "no scheme, a query and a fragment are tidied");
        equal("https://host.example.com", Stremio.baseUrl("https://host.example.com/configure"), "a bare configure page gives its add-on");
        equal("https://host.example.com/a", Stremio.baseUrl("https://host.example.com/a///"), "trailing slashes go");
        equal("https://localhost:7000", Stremio.baseUrl("https://localhost:7000/manifest.json"), "localhost with a port is a link");
        equal("http://192.168.0.10:11470", Stremio.baseUrl("http://192.168.0.10:11470/manifest.json"), "a local add-on over http is kept");
        truth(Stremio.baseUrl("https://user:pw@host.example.com/manifest.json") == null, "no user:password in front of the host");
        truth(Stremio.baseUrl("notalink") == null, "one word isn't a link");
        truth(Stremio.baseUrl("ftp://x.example.com/manifest.json") == null, "only web links");
        truth(Stremio.baseUrl("https://exa mple.com/manifest.json") == null, "no spaces");
        truth(Stremio.baseUrl("https://") == null && Stremio.baseUrl("") == null && Stremio.baseUrl(null) == null, "empty links are refused");
        truth(Stremio.isConfigurePage("https://addon.example.com/configure?cfg=cfg-it"), "a settings page with choices isn't saved as the add-on");
        truth(Stremio.isConfigurePage("https://h.example.com/configure/?a=b"), "with a slash too");
        truth(!Stremio.isConfigurePage("https://h.example.com/configure"), "a bare configure page is fine");
        truth(!Stremio.isConfigurePage("https://h.example.com/manifest.json?x=1"), "a manifest link with a query isn't a settings page");

        // resource links, encoded like Stremio's own client
        equal("a%20b%7Cc%3Ad", Stremio.enc("a b|c:d"), "ids are encoded like encodeURIComponent");
        equal("it's%20(x)!~", Stremio.enc("it's (x)!~"), "encodeURIComponent leaves ' ( ) ! ~ alone");
        equal("https://h.example.com/catalog/tv/live_it/genre=Sport%20%26%20News&skip=100.json",
                Stremio.resourceUrl("https://h.example.com", "catalog", "tv", "live_it", "genre", "Sport & News", "skip", "100"),
                "catalog link with genre and skip");
        equal("https://h.example.com/catalog/movie/top.json", Stremio.resourceUrl("https://h.example.com", "catalog", "movie", "top", "skip", ""),
                "an empty extra is left out");
        equal("https://h.example.com/meta/tv/ch_NEWS%2520ONE%7Cgroup%3Ait.json",
                Stremio.resourceUrl("https://h.example.com", "meta", "tv", "ch_NEWS%20ONE|group:it"),
                "a channel id that is already percent-encoded is encoded once more, as Stremio does");

        // schedule times and runtimes
        long five = java.time.Instant.parse("2026-12-10T05:00:00Z").getEpochSecond();
        equal(five, Stremio.epochSeconds("2026-12-10T05:00:00.000Z"), "ISO time with milliseconds");
        equal(five, Stremio.epochSeconds("2026-12-10T06:00:00+01:00"), "ISO time with an offset");
        equal(five, Stremio.epochSeconds("2026-12-10T05:00:00"), "a time without a zone is read as UTC");
        equal(five, Stremio.epochSeconds(Long.toString(five)), "seconds");
        equal(five, Stremio.epochSeconds(Long.toString(five * 1000)), "milliseconds");
        equal(-1L, Stremio.epochSeconds("tonight"), "an unreadable time");
        equal(-1L, Stremio.epochSeconds(null), "no time");
        equal(55, Stremio.runtimeMinutes("55 min"), "runtime in minutes");
        equal(90, Stremio.runtimeMinutes("1h 30m"), "runtime in hours and minutes");
        equal(120, Stremio.runtimeMinutes("2 hours"), "runtime in hours");
        equal(90, Stremio.runtimeMinutes("90"), "a bare number is minutes");
        equal(0, Stremio.runtimeMinutes(""), "no runtime");
        equal(24 * 60, Stremio.runtimeMinutes("5000"), "a runtime is at most a day");
        equal(24 * 60, Stremio.runtimeMinutes("1702222200000"), "a timestamp sent as a runtime is no crash");
        equal(24 * 60, Stremio.runtimeMinutes("99999999999999999999 min"), "nor are digits past any number");
        equal(24 * 60, Stremio.runtimeMinutes("1h 99999999999m"), "nor hours with huge minutes");

        // the guide's pseudo-countries for add-on channel lists
        String cc = Addons.tvCc("0123456789abcdef", "tv", "live_it");
        truth(cc.startsWith(Addons.CC_PREFIX) && cc.length() == Addons.CC_PREFIX.length() + 8, "an add-on list is 'ao.' and 8 hex digits");
        truth(cc.indexOf(':') < 0, "no ':' (it separates a channel's key)");
        equal(cc, Addons.tvCc("0123456789abcdef", "tv", "live_it"), "the same list keeps its place");
        truth(!cc.equals(Addons.tvCc("0123456789abcdef", "tv", "live_de")), "another list gets another place");
        truth(Addons.isTvCc(cc) && !Addons.isTvCc("it") && !Addons.isTvCc(null) && !Addons.isTvCc(Playlist.CC), "add-on lists are told apart from countries");
        equal("fp|movie|top", Addons.homeKey("fp", "movie", "top"), "shelf list key");
        equal(Arrays.asList("a", "b", "c"), Addons.parseShelf("a\n\n b \na\nc\nd"), "picked lists: no blanks or repeats, at most three");
        equal(new ArrayList<String>(), Addons.parseShelf(null), "nothing picked");
        truth(Addons.homeType("movie") && Addons.homeType("series") && !Addons.homeType("tv") && !Addons.homeType(null), "films and series go on Home");

        // pictures an add-on title may take into the Watchlist (and so into backups)
        truth(Addons.publicArt("https://image.tmdb.org/t/p/w342/abc.jpg"), "TMDB pictures can be saved");
        truth(Addons.publicArt("https://images.metahub.space/poster/medium/tt0111161/img"), "Stremio's own pictures can be saved");
        truth(!Addons.publicArt("https://api.ratingposterdb.com/t1-KEY123/imdb/poster-default/tt0111161.jpg"), "rating posters carry a key: not saved");
        truth(!Addons.publicArt("https://lists.example.com/cfg-SECRET/poster/tt0111161.jpg"), "an add-on's own picture links aren't saved");
        truth(!Addons.publicArt("https://image.tmdb.org.evil.example/t/p/x.jpg"), "a look-alike host isn't TMDB");
        truth(!Addons.publicArt("https://image.tmdb.org@evil.example/x.jpg") && !Addons.publicArt("https://image.tmdb.org/x.jpg?key=1"),
                "no user part or query");
        truth(!Addons.publicArt("http://image.tmdb.org/t/p/x.jpg") && !Addons.publicArt(null), "https only");
        truth(Addons.publicArt("https://IMAGE.TMDB.ORG/t/p/x.jpg"), "host names in any case");

        // a 2 GB TV (which reports a little under 2 GB) isn't a low-RAM one; 1.5 GB is
        truth((1900L << 20) >= U.LOW_RAM_BYTES && (1450L << 20) < U.LOW_RAM_BYTES, "low-RAM cut between 1.5 and 2 GB TVs");

        // backups: add-on links are secrets, counters stay out, the new choices go along
        truth(!Backup.Policy.shouldExportSharedKey(Addons.P_LIST, false), "add-on links left out of a backup by default");
        truth(Backup.Policy.shouldExportSharedKey(Addons.P_LIST, true), "add-on links in the backup when asked");
        truth(!Backup.Policy.shouldExportSharedKey(Addons.P_REV, true), "the add-on counter never goes in a backup");
        truth(!Backup.Policy.shouldExportSharedKey(Wallpapers.P_REV, true), "the wallpaper counter never goes in a backup");
        truth(Backup.Policy.shouldExportSharedKey(U.P_LIVE_HOME, false), "Live TV on Home goes in a backup");
        truth(Backup.Policy.shouldExportSharedKey(IconPacks.P_PACK, false), "the icon pack goes in a backup");
        equal("s", Backup.Policy.expectedType(Addons.P_SHELF), "picked shelf lists are per profile text");
        equal("s", Backup.Policy.expectedType(Addons.P_SHELF_SIDE), "the shelf side is per profile text");
        equal("s", Backup.Policy.expectedType(Wallpapers.P_MODE), "the backdrop choice is per profile text");

        // wallpapers: cropped to fill the screen, decoded at a sane size
        equal(Arrays.toString(new int[] {0, 375, 4000, 2625}), Arrays.toString(Wallpapers.coverCrop(4000, 3000, 1920, 1080)), "a 4:3 photo loses top and bottom");
        equal(Arrays.toString(new int[] {960, 0, 2880, 1080}), Arrays.toString(Wallpapers.coverCrop(3840, 1080, 1920, 1080)), "a very wide picture loses its sides");
        equal(Arrays.toString(new int[] {0, 0, 1920, 1080}), Arrays.toString(Wallpapers.coverCrop(1920, 1080, 1920, 1080)), "a 16:9 picture is kept whole");
        int[] portrait = Wallpapers.coverCrop(1080, 1920, 1920, 1080);
        equal(1080, portrait[2] - portrait[0], "a portrait photo keeps its width");
        equal(608, portrait[3] - portrait[1], "and a 16:9 band from its middle");
        truth(Wallpapers.coverCrop(0, 100, 1920, 1080) == null, "an empty picture has no crop");
        equal(2, Wallpapers.sampleFor(4000, 3000, 1920, 1080), "a 12 MP photo is read at half size");
        equal(1, Wallpapers.sampleFor(1920, 1080, 1920, 1080), "a screen-sized picture is read whole");
        equal(16, Wallpapers.sampleFor(30000, 30000, 1920, 1080), "a huge picture is read small enough for memory");
        truth(Wallpapers.isValidId("wp_0123456789ab"), "a wallpaper id");
        truth(!Wallpapers.isValidId("wp_../../shared") && !Wallpapers.isValidId("wp_0123456789AB") && !Wallpapers.isValidId(null), "no other file names");
        java.util.Random rnd = new java.util.Random(7);
        equal("b", Wallpapers.next(Arrays.asList("a", "b"), "a", rnd), "the next wallpaper is another one");
        equal("a", Wallpapers.next(Arrays.asList("a"), "a", rnd), "one wallpaper stays");
        truth(Wallpapers.next(new ArrayList<String>(), null, rnd) == null, "no wallpapers");

        // icon packs: appfilter entries
        equal(Arrays.toString(new String[] {"com.netflix.ninja", "com.netflix.ninja.MainActivity"}),
                Arrays.toString(IconPacks.componentOf("ComponentInfo{com.netflix.ninja/com.netflix.ninja.MainActivity}")), "an appfilter entry");
        equal(Arrays.toString(new String[] {"com.app", "com.app.Main"}),
                Arrays.toString(IconPacks.componentOf(" ComponentInfo{ com.app / .Main } ")), "a short class name and spaces");
        truth(IconPacks.componentOf("ComponentInfo{:LAUNCHER_ACTION_APP_DRAWER}") == null, "launcher actions aren't apps");
        truth(IconPacks.componentOf("com.app/com.app.Main") == null && IconPacks.componentOf("ComponentInfo{com.app/}") == null
                && IconPacks.componentOf(null) == null, "broken entries are skipped");
        truth(!IconPacks.componentKey("com.app", "com.app.Main").equals(IconPacks.packageKey("com.app")), "by activity and by package don't mix");
    }

    /** v1.4.1: the live TV picture sizes like VideoView did, and a stuck player is released off the main thread. */
    private static void liveVideoChecks() throws Exception {
        final int exactly = android.view.View.MeasureSpec.EXACTLY, atMost = android.view.View.MeasureSpec.AT_MOST;
        final int unspecified = android.view.View.MeasureSpec.UNSPECIFIED;
        equal("1920x1080", size(LiveVideo.fit(exactly, 1920, exactly, 1080, 1280, 720)), "16:9 fills a 16:9 box");
        equal("1440x1080", size(LiveVideo.fit(exactly, 1920, exactly, 1080, 640, 480)), "4:3 is pillarboxed, not stretched");
        equal("1000x562", size(LiveVideo.fit(exactly, 1000, exactly, 1000, 1920, 1080)), "wide picture is letterboxed");
        equal("800x300", size(LiveVideo.fit(exactly, 800, atMost, 300, 1920, 1080)), "height capped by an at-most box");
        equal("533x300", size(LiveVideo.fit(atMost, 1920, atMost, 300, 1920, 1080)), "both at-most keeps the aspect");
        equal("1280x720", size(LiveVideo.fit(unspecified, 0, unspecified, 0, 1280, 720)), "unbounded uses the picture size");

        // A reset that waits on the network (here 1.5 s) must not hold up the caller, i.e. Android's main thread.
        final java.util.concurrent.CountDownLatch done = new java.util.concurrent.CountDownLatch(1);
        final String[] ranOn = new String[1];
        long t0 = System.nanoTime();
        LiveVideo.releaseOffMain(() -> {
            try { Thread.sleep(1500); } catch (InterruptedException ignored) {}
            ranOn[0] = Thread.currentThread().getName();
            done.countDown();
        });
        long waitedMs = (System.nanoTime() - t0) / 1_000_000L;
        truth(waitedMs < 250, "handing a player over for release returns at once (" + waitedMs + " ms)");
        // A second release isn't queued behind the stuck one.
        final java.util.concurrent.CountDownLatch second = new java.util.concurrent.CountDownLatch(1);
        LiveVideo.releaseOffMain(second::countDown);
        truth(second.await(500, java.util.concurrent.TimeUnit.MILLISECONDS), "a second release doesn't wait for a stuck one");
        truth(done.await(5, java.util.concurrent.TimeUnit.SECONDS), "the slow release still finishes");
        equal("vesper-player-release", ranOn[0], "players are released on their own thread");
    }

    private static String size(int[] s) {
        return s[0] + "x" + s[1];
    }

    /** v1.4.0: profiles model, migration, 24 avatars, and per-profile Continue watching ownership. */
    private static void profilesChecks() {
        // Default migration preserves legacy name or falls back to "Me"
        List<Profiles.Profile> def = Profiles.Model.parse("", "Alex");
        equal(1, def.size(), "empty profiles_v1 starts with 1 default profile");
        equal("p1", def.get(0).id, "default profile id is p1");
        equal("Alex", def.get(0).name, "default profile inherits legacy name");
        equal("Me", Profiles.Model.parse("", "").get(0).name, "blank legacy name defaults to Me");

        // Serialization round-trip with pipes, backslashes, icons
        List<Profiles.Profile> list = new ArrayList<>();
        list.add(new Profiles.Profile("p1", "Alex | Home", Profiles.PALETTE[0], "photo"));
        list.add(new Profiles.Profile("p2", "Sam\\TV", Profiles.PALETTE[1], "icon:robot"));
        list.add(new Profiles.Profile("p3", "Mila", Profiles.PALETTE[2], "icon:fox"));
        String raw = Profiles.Model.format(list);
        List<Profiles.Profile> parsed = Profiles.Model.parse(raw, "");
        equal(3, parsed.size(), "all 3 profiles survive round-trip");
        equal("Alex | Home", parsed.get(0).name, "pipe character survives escaping");
        equal("Sam\\TV", parsed.get(1).name, "backslash survives escaping");
        equal("robot", parsed.get(1).iconKey(), "icon key extracted cleanly");
        truth(parsed.get(0).hasPhoto(), "photo avatar flag preserved");
        equal("fox", parsed.get(2).iconKey(), "third profile keeps its avatar");
        equal(-1, raw.indexOf("|0|"), "no Kids fields are saved any more");

        // The avatar chooser's order is only a presentation: every saved key is still offered, exactly once.
        equal(24, AvatarArt.KEYS.length, "24 built-in avatars");
        equal(AvatarArt.KEYS.length, AvatarArt.LABELS.length, "each avatar key has a label");
        equal(AvatarArt.KEYS.length, AvatarArt.PICKER_ORDER.length, "the chooser shows every avatar");
        equal(java.util.Arrays.asList(AvatarArt.KEYS), new ArrayList<>(new java.util.LinkedHashSet<>(java.util.Arrays.asList(AvatarArt.KEYS))), "avatar keys are unique");
        java.util.Set<String> shown = new java.util.HashSet<>(java.util.Arrays.asList(AvatarArt.PICKER_ORDER));
        equal(AvatarArt.KEYS.length, shown.size(), "the chooser shows no avatar twice");
        truth(shown.containsAll(java.util.Arrays.asList(AvatarArt.KEYS)), "the chooser shows every saved key");
        equal("[fox, owl, robot, planet, clapper, headphones]",
                java.util.Arrays.toString(java.util.Arrays.copyOf(AvatarArt.PICKER_ORDER, 6)), "the chooser's varied first row");
        equal("Headphones", AvatarArt.labelFor("headphones"), "a label still follows its key");
        equal("robot", Profiles.Model.parse("p1|Sam|FF3B82F6|icon:robot", "").get(0).iconKey(), "a saved avatar key loads unchanged");
        // Beta test builds (up to 1.4.0-beta.8) saved Kids fields after the avatar: they still load, as regular profiles.
        List<Profiles.Profile> beta = Profiles.Model.parse("p1|Alex|FF3B82F6|icon:robot\np2|Mila|FFF59E0B|icon:fox|1|0|com.disney.disneyplus", "");
        equal(2, beta.size(), "profiles saved by a beta with Kids fields still load");
        equal("Mila", beta.get(1).name, "a former Kids profile keeps its name");
        equal("fox", beta.get(1).iconKey(), "a former Kids profile keeps its avatar");
        equal("p1|Alex|FF3B82F6|icon:robot\np2|Mila|FFF59E0B|icon:fox", Profiles.Model.format(beta), "saving again drops the Kids fields");
        equal("p4", Profiles.Model.nextId(parsed), "nextId skips p1..p3");
        equal("p1", Profiles.Model.resolveActiveId(parsed, "deleted_id"), "unknown active id falls back to first profile");
        equal("p2", Profiles.Model.resolveActiveId(parsed, "p2"), "valid active id preserved");
        equal("A", Profiles.Model.initial("alex"), "initial uppercases first letter");
        equal(24, AvatarArt.KEYS.length, "24 built-in Canvas avatars");
        equal(AvatarArt.KEYS.length, AvatarArt.LABELS.length, "every avatar has a label");

        // Per-profile Continue watching ownership
        String k1 = Profiles.CwOwners.titleKey("com.nuvio.tv.test", "Severance");
        String k2 = Profiles.CwOwners.titleKey("com.nuvio.tv.test", "  severance  ");
        equal(k1, k2, "titleKey normalizes case and whitespace");
        java.util.Map<String, Profiles.CwOwners.Entry> owners = new java.util.LinkedHashMap<>();
        java.util.Set<String> seen = new java.util.HashSet<>();

        // Initial seed leaves pre-existing items unclaimed (visible to everyone)
        truth(!Profiles.CwOwners.autoAssignNew(owners, seen, Arrays.asList(k1), "p1", true, 1000L),
                "first snapshot seeds seen set without claiming existing items");
        truth(Profiles.CwOwners.isVisibleFor(owners, k1, "p1") && Profiles.CwOwners.isVisibleFor(owners, k1, "p2"),
                "unclaimed item is visible to all profiles");

        // Brand-new item appearing while Sam (p2) is active auto-assigns to p2
        String kNew = Profiles.CwOwners.titleKey("com.nuvio.tv.test", "Andor");
        truth(Profiles.CwOwners.autoAssignNew(owners, seen, Arrays.asList(k1, kNew), "p2", true, 2000L),
                "new title auto-assigned to active profile");
        truth(Profiles.CwOwners.isVisibleFor(owners, kNew, "p2"), "new title visible to active profile p2");
        truth(!Profiles.CwOwners.isVisibleFor(owners, kNew, "p1"), "new title hidden from inactive profile p1");

        // Alex (p1) also opens Andor -> shared ownership between p1 and p2
        Profiles.CwOwners.claim(owners, kNew, "p1", 3000L);
        truth(Profiles.CwOwners.isVisibleFor(owners, kNew, "p1") && Profiles.CwOwners.isVisibleFor(owners, kNew, "p2"),
                "claiming a title lets two profiles watch the same series");

        // A guest (p3) opening a title nobody claimed doesn't take it away from the others (beta.11 QA)
        Profiles.CwOwners.claim(owners, k1, "p3", 3500L);
        truth(!owners.containsKey(k1), "opening an unclaimed title leaves it unclaimed");
        truth(Profiles.CwOwners.isVisibleFor(owners, k1, "p1") && Profiles.CwOwners.isVisibleFor(owners, k1, "p2"),
                "opening an unclaimed title on one profile keeps it visible to the others");

        // Sam marks Severance "Not mine" -> hidden for p2, still visible for p1
        Profiles.CwOwners.markNotMine(owners, k1, "p2", 4000L);
        truth(!Profiles.CwOwners.isVisibleFor(owners, k1, "p2"), "Not mine hides title for p2");
        truth(Profiles.CwOwners.isVisibleFor(owners, k1, "p1"), "Not mine leaves title visible for p1");
        Profiles.CwOwners.claim(owners, k1, "p3", 4500L);
        truth(Profiles.CwOwners.isVisibleFor(owners, k1, "p1"), "opening a title with no owners keeps it visible to p1");
        truth(!Profiles.CwOwners.isVisibleFor(owners, k1, "p2"), "opening it elsewhere doesn't undo p2's Not mine");

        // Move Severance to p2 ("It's Sam's") -> exclusively p2's
        Profiles.CwOwners.assignTo(owners, k1, "p2", 5000L);
        truth(Profiles.CwOwners.isVisibleFor(owners, k1, "p2"), "assignTo restores title for p2");
        truth(!Profiles.CwOwners.isVisibleFor(owners, k1, "p1"), "assignTo hides title from p1");

        // Show for everyone -> visible to all again
        Profiles.CwOwners.shareForAll(owners, k1, 6000L);
        truth(Profiles.CwOwners.isVisibleFor(owners, k1, "p1") && Profiles.CwOwners.isVisibleFor(owners, k1, "p2"),
                "shareForAll makes title visible for everyone");

        // Round-trip serialization + profile deletion cleanup
        java.util.Map<String, Profiles.CwOwners.Entry> round = Profiles.CwOwners.parse(Profiles.CwOwners.format(owners));
        equal(2, round.size(), "ownership table survives format/parse round-trip");
        String kOnlyP3 = Profiles.CwOwners.titleKey("com.nuvio.tv.test", "Bluey");
        Profiles.CwOwners.assignTo(round, kOnlyP3, "p3", 7000L);
        truth(round.containsKey(kOnlyP3), "assignTo creates an entry for an unclaimed title");
        Profiles.CwOwners.onProfileDeleted(round, "p3");
        truth(!round.containsKey(kOnlyP3), "deleting sole owner removes orphaned entry");
        truth(Profiles.CwOwners.isVisibleFor(round, kNew, "p1"), "deleting p3 preserves p1/p2 entries");

        // "Ask who's watching on wake": only a TV start or a recent wake asks
        truth(Profiles.Wake.isBootStart(45_000L), "cold start 45 s after boot is the TV starting");
        truth(!Profiles.Wake.isBootStart(Profiles.Wake.BOOT_WINDOW_MS), "cold start 5 min after boot is not a TV start");
        truth(!Profiles.Wake.isBootStart(6 * 3_600_000L), "Android restarting Vesper hours after boot doesn't ask");
        long woke = 10 * 3_600_000L;
        truth(!Profiles.Wake.isFresh(0L, woke), "no pending wake never asks");
        truth(Profiles.Wake.isFresh(woke, woke), "Home resumed as the TV wakes asks");
        truth(Profiles.Wake.isFresh(woke, woke + 90_000L), "first visit Home 90 s after waking asks");
        truth(!Profiles.Wake.isFresh(woke, woke + Profiles.Wake.WAKE_WINDOW_MS + 1), "first visit Home > 2 min after waking doesn't ask");
        truth(!Profiles.Wake.isFresh(woke, woke - 1), "a wake time in the future (clock reset) doesn't ask");
        String vh = "com.vesper.home";
        truth(Profiles.Wake.takeOverOnWake(vh, vh, vh), "woke on Vesper: ask right away");
        truth(Profiles.Wake.takeOverOnWake("com.netflix.ninja", "com.netflix.ninja", vh), "woke back into the app you slept in: ask right away");
        truth(Profiles.Wake.takeOverOnWake("com.netflix.ninja", null, vh), "nothing in front yet: ask right away");
        truth(!Profiles.Wake.takeOverOnWake(vh, "com.google.android.youtube.tv", vh), "a cast opened YouTube with the wake: don't cover it");
        long off = 20 * 3_600_000L;
        truth(Profiles.Wake.tvOnCountsAsWake(off, off + 30_000L, 0L), "TV off 30 s with its own remote, box awake: ask");
        truth(Profiles.Wake.tvOnCountsAsWake(off, off + 2_000L, 0L), "TV off and straight on again (2 s): ask");
        truth(!Profiles.Wake.tvOnCountsAsWake(off, off + 400L, 0L), "HDMI re-sync for 0.4 s: not a wake");
        truth(!Profiles.Wake.tvOnCountsAsWake(0L, off, 0L), "HDMI on without an off first: not a wake");
        truth(!Profiles.Wake.tvOnCountsAsWake(off, off + 3_000L, off - 20_000L), "TV re-sends HDMI 20 s after we asked on wake: don't ask twice");
        truth(Profiles.Wake.tvOnCountsAsWake(off, off + 3_000L, off - 3_600_000L), "asked an hour ago: ask again");

        // Mix For you into Spotlight weaves without duplicating existing spotlight items
        List<Nuvio.Item> spotBase = new ArrayList<>();
        for (int i = 1; i <= 10; i++) {
            Nuvio.Item it = item("movie", i, "Spot " + i);
            it.poster = "https://img/p" + i + ".jpg";
            spotBase.add(it);
        }
        List<Nuvio.Item> fyList = new ArrayList<>();
        Nuvio.Item fyDup = item("movie", 3, "Spot 3"); fyDup.poster = "https://img/p3.jpg"; fyDup.channel = "Because you liked X";
        Nuvio.Item fyNew = item("movie", 99, "Fresh Pick"); fyNew.poster = "https://img/p99.jpg"; fyNew.channel = "Because you watched Y";
        fyList.add(fyDup); fyList.add(fyNew);
        List<Nuvio.Item> woven = HomeActivity.mixForYouIntoTrend(spotBase, fyList);
        equal(11, woven.size(), "mixForYouIntoTrend weaves unique For you picks without duplicating Spot 3");
        equal(99L, woven.get(4).tmdbId, "first woven For you pick appears at slot 4");

        // Backup policy: secrets excluded by default, transient keys always skipped
        truth(!Backup.Policy.shouldExportSharedKey("tmdb_key", false), "TMDB key excluded by default");
        truth(Backup.Policy.shouldExportSharedKey("tmdb_key", true), "TMDB key exported when opted in");
        truth(!Backup.Policy.shouldExportSharedKey(Playlist.P_URL, false), "My playlist URL excluded by default");
        truth(!Backup.Policy.shouldExportSharedKey("wx_temp", true), "transient weather cache never exported");
        truth(Backup.Policy.shouldExportSharedKey("wx_lat", false, true), "a hand-picked city keeps its coordinates in a backup");
        truth(Backup.Policy.shouldExportSharedKey("wx_lon", false, true), "a hand-picked city keeps its longitude in a backup");
        truth(Backup.Policy.shouldExportSharedKey(Weather.P_CC, false, true), "a hand-picked city keeps its country in a backup");
        truth(!Backup.Policy.shouldExportSharedKey("wx_lat", false, false), "an automatic (IP) location stays out of a backup");
        truth(!Backup.Policy.shouldExportSharedKey(Weather.P_CC, false, false), "an automatic location's country stays out of a backup");
        truth(!Backup.Policy.shouldExportSharedKey("wx_temp", false, true), "a manual city doesn't pull the weather cache into a backup");
        truth(!Backup.Policy.shouldExportSharedKey("tmdb_key", false, true), "a manual city doesn't pull secrets into a backup");
        // A restore checks every value's type before it clears anything (1.4.0-beta.16).
        equal("s", Backup.Policy.expectedType("theme"), "theme must be restored as text");
        equal("i", Backup.Policy.expectedType(U.P_ATMOSPHERE), "atmosphere must be restored as a number");
        equal("b", Backup.Policy.expectedType(U.P_FY_ON), "For you on/off must be restored as a switch");
        equal("ss", Backup.Policy.expectedType(GuideActivity.P_FAV), "Live TV favourites must be restored as a set");
        equal("s", Backup.Policy.expectedType(U.P_PROFILES), "the profile list must be restored as text");
        equal("s", Backup.Policy.expectedType("wx_city"), "a manual weather city must be restored as text (typed since 1.5.0)");
        truth(Backup.Policy.expectedType("a_key_no_version_wrote") == null, "other keys go by the TV's own value");
        truth(!Backup.Policy.typeFits("theme", "i", null), "a theme stored as a number is refused");
        truth(Backup.Policy.typeFits("theme", "s", null), "a theme stored as text is accepted");
        truth(!Backup.Policy.typeFits("a_key_no_version_wrote", "i", "Brussels"), "a key the TV holds as text can't come back as a number");
        truth(Backup.Policy.typeFits("a_key_no_version_wrote", "s", "Brussels"), "a key the TV holds as text comes back as text");
        truth(Backup.Policy.typeFits("new_key", "l", null), "a key the TV doesn't know yet is accepted");
        equal("f", Backup.Policy.typeOf(1.5f), "float values are tagged f");
        equal("l", Backup.Policy.typeOf(5L), "long values are tagged l");
        truth(Backup.Policy.valueFits("i", 5), "a whole number fits an int");
        truth(!Backup.Policy.valueFits("i", 5.5), "a fraction doesn't fit an int");
        truth(!Backup.Policy.valueFits("i", 3_000_000_000L), "an int out of range is refused");
        truth(Backup.Policy.valueFits("l", 3_000_000_000L), "a long keeps large values");
        truth(Backup.Policy.valueFits("f", 1), "a float may be written as a whole number");
        truth(!Backup.Policy.valueFits("s", 5), "a number doesn't fit text");
        truth(!Backup.Policy.valueFits("b", "true"), "text doesn't fit a switch");
        truth(!Backup.Policy.valueFits("s", null), "a missing value is refused");
        truth(!Backup.Policy.valueFits("x", "a"), "an unknown type tag is refused");
        truth(Backup.Policy.shouldExportSharedKey(U.P_PROFILES, false), "profiles list exported");
        truth(Backup.Policy.isValidHeader(Backup.FORMAT, Backup.VERSION), "valid backup header accepted");
        truth(!Backup.Policy.isValidHeader("other", 1), "foreign JSON rejected");
    }

    /** 1.4.0-beta.6: profile ids from the phone page, the Continue watching "seen" cap, photo decode size. */
    /** 1.4.0-beta.10: a restore loads the active profile like a switch; beta.10 still gets the 1.4.0 release. */
    private static void restoreChecks() {
        MapPrefs store = new MapPrefs();   // the restored active profile's own store
        store.edit().putString("theme", "aurora").putBoolean(U.P_SPOT_MIX_FY, false).commit();
        MapPrefs home = new MapPrefs();    // "home" after the shared keys of the backup were written
        home.edit().putString("theme", "ember").putString(Watchlist.PREF_KEY, "stale list")
                .putString("tmdb_key", "shared").commit();
        android.content.SharedPreferences.Editor ed = home.edit();
        Profiles.writePersonal(store, ed);
        ed.commit();
        equal("aurora", home.getString("theme", null), "restore: the active profile's theme wins");
        truth(!home.getBoolean(U.P_SPOT_MIX_FY, true), "restore: the active profile's Mix setting wins");
        truth(!home.contains(Watchlist.PREF_KEY), "restore: a personal key the profile doesn't have goes back to its default");
        equal("shared", home.getString("tmdb_key", null), "restore: shared keys are left alone");

        java.util.List<String> personalInts = Arrays.asList(Profiles.PERSONAL_INTS);
        truth(personalInts.contains(U.P_HERO_SECS) && personalInts.contains(U.P_SPOT_REFRESH),
                "beta.11: Change title every / New titles every follow the profile, like the rest of Spotlight & For you");
        truth(Updater.Meta.isNewerVersion("1.4.0-beta.10", "1.4.0"), "a TV on beta.10 is offered the 1.4.0 release");
        equal(null, Updater.Meta.installVerdict("com.vesper.home", 103999L, new java.util.HashSet<>(Arrays.asList("k")),
                "com.vesper.home", 104000L, new java.util.HashSet<>(Arrays.asList("k"))), "1.4.0 (104000) installs over beta.10 (103999)");
    }

    /** Just enough SharedPreferences for host checks (no listeners, no disk). */
    static final class MapPrefs implements android.content.SharedPreferences {
        final java.util.Map<String, Object> m = new java.util.HashMap<>();
        @Override public java.util.Map<String, ?> getAll() { return new java.util.HashMap<>(m); }
        @Override public String getString(String k, String d) { Object v = m.get(k); return v instanceof String ? (String) v : d; }
        @SuppressWarnings("unchecked")
        @Override public java.util.Set<String> getStringSet(String k, java.util.Set<String> d) { Object v = m.get(k); return v instanceof java.util.Set ? (java.util.Set<String>) v : d; }
        @Override public int getInt(String k, int d) { Object v = m.get(k); return v instanceof Integer ? (Integer) v : d; }
        @Override public long getLong(String k, long d) { Object v = m.get(k); return v instanceof Long ? (Long) v : d; }
        @Override public float getFloat(String k, float d) { Object v = m.get(k); return v instanceof Float ? (Float) v : d; }
        @Override public boolean getBoolean(String k, boolean d) { Object v = m.get(k); return v instanceof Boolean ? (Boolean) v : d; }
        @Override public boolean contains(String k) { return m.containsKey(k); }
        @Override public Editor edit() { return new Ed(); }
        @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {}
        @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {}
        final class Ed implements Editor {
            final java.util.Map<String, Object> put = new java.util.HashMap<>();
            final java.util.Set<String> del = new java.util.HashSet<>();
            boolean clear;
            private Editor set(String k, Object v) { put.put(k, v); del.remove(k); return this; }
            @Override public Editor putString(String k, String v) { return set(k, v); }
            @Override public Editor putStringSet(String k, java.util.Set<String> v) { return set(k, v); }
            @Override public Editor putInt(String k, int v) { return set(k, v); }
            @Override public Editor putLong(String k, long v) { return set(k, v); }
            @Override public Editor putFloat(String k, float v) { return set(k, v); }
            @Override public Editor putBoolean(String k, boolean v) { return set(k, v); }
            @Override public Editor remove(String k) { put.remove(k); del.add(k); return this; }
            @Override public Editor clear() { clear = true; return this; }
            @Override public boolean commit() { if (clear) m.clear(); for (String k : del) m.remove(k); m.putAll(put); return true; }
            @Override public void apply() { commit(); }
        }
    }

    private static void profileHardeningChecks() {
        restoreChecks();
        truth(Profiles.Model.isValidId("p1"), "p1 is a profile id");
        truth(Profiles.Model.isValidId("p_2-x"), "letters, digits, _ and - are fine");
        truth(!Profiles.Model.isValidId(null), "no id is not a profile id");
        truth(!Profiles.Model.isValidId(""), "an empty id is not a profile id");
        truth(!Profiles.Model.isValidId("../home"), "a path is not a profile id");
        truth(!Profiles.Model.isValidId("p1.png"), "a file name is not a profile id");
        truth(!Profiles.Model.isValidId("p1234567890123456789012345"), "longer than 24 is not a profile id");

        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < Profiles.CwOwners.MAX_SEEN; i++) seen.add("|old " + i);
        java.util.List<String> now = java.util.Arrays.asList("|old 1", "|new");
        truth(!Profiles.CwOwners.capSeen(seen, now), "seen at the cap is kept as it is");
        equal(Profiles.CwOwners.MAX_SEEN, seen.size(), "nothing dropped at the cap");
        seen.add("|new");
        truth(Profiles.CwOwners.capSeen(seen, now), "seen past the cap is trimmed");
        equal(new java.util.HashSet<>(now), seen, "past the cap only what Continue watching shows now stays");
        truth(!Profiles.CwOwners.capSeen(null, now), "no seen set: nothing to trim");

        long cap = AvatarArt.Decode.MAX_PIXELS;
        equal(1, AvatarArt.Decode.sampleSize(512, 512, 512, cap), "a 512 px square decodes as it is");
        equal(4, AvatarArt.Decode.sampleSize(4000, 3000, 512, cap), "a 12 MP phone photo decodes at 1000 x 750");
        equal(1, AvatarArt.Decode.sampleSize(900, 600, 512, cap), "a small photo keeps every pixel");
        int strip = AvatarArt.Decode.sampleSize(100_000, 300, 512, cap);
        truth((long) (100_000 / strip) * (300 / strip) <= cap, "a 100000 x 300 strip decodes within the pixel cap");
        int huge = AvatarArt.Decode.sampleSize(20_000, 20_000, 512, cap);
        truth((20_000 / huge) >= 512 && (long) (20_000 / huge) * (20_000 / huge) <= cap, "a 400 MP square still gives a sharp 512 px photo");
        equal(1, AvatarArt.Decode.sampleSize(0, 300, 512, cap), "no size: sample 1");

        // Checkpoint 2 merge: backups carry every 512 px photo, and only Restore may upload more than 5 MB
        truth(Backup.MAX_PHOTO_BYTES >= AvatarArt.PHOTO_PX * AvatarArt.PHOTO_PX * 4, "a backup keeps any 512 px photo, even uncompressed");
        truth(PhoneSetup.isRestore("/tok123/restore"), "the Restore upload gets the larger limit");
        truth(PhoneSetup.isRestore("/tok123/restore?x=1"), "Restore with a query gets the larger limit");
        truth(!PhoneSetup.isRestore("/tok123/profile-photo?id=p1"), "a photo upload keeps the 5 MB limit");
        truth(!PhoneSetup.isRestore("/tok123/restore/more"), "only Restore itself gets the larger limit");
        truth(!PhoneSetup.isRestore(null), "no target: normal limit");

        // Checkpoint 2 review: NextDNS key in backups, re-weaving the spotlight
        truth(!Backup.Policy.shouldExportSharedKey("nextdns_key", false), "NextDNS API key left out of a backup by default");
        truth(Backup.Policy.shouldExportSharedKey("nextdns_key", true), "NextDNS API key in the backup when asked");
        java.util.List<Nuvio.Item> sb = new java.util.ArrayList<>();
        for (int i = 1; i <= 10; i++) { Nuvio.Item it = item("movie", i, "Spot " + i); it.poster = "https://img/p" + i + ".jpg"; sb.add(it); }
        Nuvio.Item pickA = item("movie", 201, "Pick A"); pickA.poster = "https://img/a.jpg";
        Nuvio.Item pickB = item("movie", 202, "Pick B"); pickB.poster = "https://img/b.jpg";
        java.util.List<Nuvio.Item> once = HomeActivity.mixForYouIntoTrend(sb, java.util.Arrays.asList(pickA));
        java.util.List<Nuvio.Item> twice = HomeActivity.mixForYouIntoTrend(once, java.util.Arrays.asList(pickB));
        equal(11, twice.size(), "re-weaving after For you changes doesn't pile up old picks");
        boolean hasA = false, hasB = false;
        for (Nuvio.Item it : twice) { if (it.tmdbId == 201) hasA = true; if (it.tmdbId == 202) hasB = true; }
        truth(!hasA && hasB, "re-weaving shows today's pick, not yesterday's");
        equal(10, HomeActivity.mixForYouIntoTrend(once, new java.util.ArrayList<Nuvio.Item>()).size(), "Mix with no For you picks left removes the woven ones");
    }

    /** v1.3.4: the content region changes the spotlight and service pages; the US keeps its lists. */
    private static void regionChecks() {
        String api = "https://api.themoviedb.org/3/";
        String from = "2026-10-09", to = "2026-12-08", aired = "2025-12-08", localFrom = "2024-12-08";
        String lp = "&language=en-US", skip = "&without_genres=10763,10764,10766,10767";
        String[] us = Streaming.Spot.urls(api, "KEY", "en-US", "US", 0, from, to, aired, localFrom);
        String[] legacy = {
                api + "trending/all/week?api_key=KEY" + lp,
                api + "trending/all/week?api_key=KEY&page=2" + lp,
                api + "trending/all/day?api_key=KEY" + lp,
                api + "discover/movie?api_key=KEY" + lp + "&region=US&primary_release_date.gte=" + from
                        + "&primary_release_date.lte=" + to + "&sort_by=popularity.desc&vote_count.gte=25&without_genres=99",
                api + "discover/tv?api_key=KEY" + lp + "&first_air_date.gte=" + from
                        + "&first_air_date.lte=" + to + "&sort_by=popularity.desc&vote_count.gte=25" + skip,
                api + "movie/popular?api_key=KEY" + lp + "&region=US",
                api + "discover/tv?api_key=KEY" + lp + "&air_date.gte=" + aired
                        + "&sort_by=popularity.desc&vote_count.gte=200" + skip,
                null, null};
        equal(Arrays.asList(legacy), Arrays.asList(us), "US spotlight keeps the 1.3.3 TMDB lists");

        String[] in = Streaming.Spot.urls(api, "KEY", "en-US", "IN", 0, from, to, aired, localFrom);
        equal(us[0], in[0], "trending stays worldwide: TMDB has no per-country trending");
        equal(us[2], in[2], "trending today stays worldwide");
        truth(in[3].contains("&region=IN&release_date.gte=" + from) && in[3].contains("&release_date.lte=" + to)
                && in[3].contains("&with_release_type=2%7C3%7C4") && !in[3].contains("primary_release_date"),
                "new films use India's own release dates (cinemas or online)");
        truth(in[4].startsWith(api + "discover/tv?") && in[4].contains("&watch_region=IN&with_watch_monetization_types=flatrate%7Cfree%7Cads")
                && in[4].contains("&first_air_date.gte=" + from), "new series are ones that stream in India");
        truth(in[5].startsWith(api + "discover/movie?") && in[5].contains("&watch_region=IN") && !in[5].contains("movie/popular"),
                "popular films are ones that stream in India");
        truth(in[6].contains("&watch_region=IN") && in[6].contains("&air_date.gte=" + aired) && in[6].contains(skip),
                "popular series stream in India and aired in the last year");
        truth(in[7].startsWith(api + "discover/movie?") && in[7].contains("&with_origin_country=IN")
                && in[7].contains("&primary_release_date.gte=" + localFrom)
                && in[7].contains("&primary_release_date.lte=" + to), "films made in India, already released in last two years");
        truth(in[8].startsWith(api + "discover/tv?") && in[8].contains("&with_origin_country=IN")
                && in[8].contains("&air_date.lte=" + to) && in[8].contains(skip),
                "series made in India, already aired, without talk shows or soaps");
        for (String u : in) truth(u == null || !u.contains("|"), "no raw pipe in a TMDB URL: " + u);
        String[] inFilms = Streaming.Spot.urls(api, "KEY", "en-US", "IN", 1, from, to, aired, localFrom);
        truth(inFilms[0].contains("trending/movie/week") && inFilms[3] != null && inFilms[4] == null && inFilms[5] != null
                && inFilms[6] == null && inFilms[7] != null && inFilms[8] == null, "films-only spotlight skips the series lists");
        String[] inSeries = Streaming.Spot.urls(api, "KEY", "en-US", "IN", 2, from, to, aired, localFrom);
        truth(inSeries[0].contains("trending/tv/week") && inSeries[3] == null && inSeries[4] != null && inSeries[5] == null
                && inSeries[6] != null && inSeries[7] == null && inSeries[8] != null, "series-only spotlight skips the film lists");

        truth(!Streaming.LocaleCfg.wantsLocal("US"), "US has no extra local lists");
        truth(Streaming.LocaleCfg.wantsLocal("IN") && Streaming.LocaleCfg.wantsLocal("BE"), "other regions get local lists");
        truth(!Streaming.LocaleCfg.wantsLocal("") && !Streaming.LocaleCfg.wantsLocal(null) && !Streaming.LocaleCfg.wantsLocal("419"),
                "no local lists without a valid region");
        equal("India", Streaming.LocaleCfg.countryName("IN"), "country name from the region list");
        equal("South Africa", Streaming.LocaleCfg.countryName("ZA"), "country name for an Auto region outside the list");
        equal("From India", Streaming.LocaleCfg.fromLabel("IN"), "spotlight label for titles made in India");
        equal("From the Netherlands", Streaming.LocaleCfg.fromLabel("NL"), "the Netherlands reads with 'the'");
        equal("the Philippines", Streaming.LocaleCfg.countryPhrase("PH"), "the Philippines reads with 'the'");
        equal("Series from the United Kingdom", Streaming.LocaleCfg.madeHereTitle("series", "GB"), "service row title for UK series");
        equal("Movies from Belgium", Streaming.LocaleCfg.madeHereTitle("movie", "BE"), "service row title for Belgian films");

        // Spot.mix with the US cycle must pick exactly what the 1.3.3 loop picked.
        java.util.Random rnd = new java.util.Random(7);
        for (int run = 0; run < 200; run++) {
            List<Nuvio.Item> t = randomItems(rnd), f = randomItems(rnd), p = randomItems(rnd);
            List<List<Nuvio.Item>> lists = Arrays.asList(t, f, p, new ArrayList<Nuvio.Item>());
            equal(Streaming.Spot.joinKeys(legacyMix(t, f, p), 99),
                    Streaming.Spot.joinKeys(Streaming.Spot.mix(lists, Streaming.Spot.CYCLE, 24), 99),
                    "US spotlight order unchanged (run " + run + ")");
        }
        List<Nuvio.Item> tr = Arrays.asList(item("movie", 1, "T1"), item("movie", 2, "T2"), item("movie", 3, "T3"));
        List<Nuvio.Item> fr = Arrays.asList(item("movie", 11, "F1"), item("movie", 12, "F2"));
        List<Nuvio.Item> po = Arrays.asList(item("movie", 21, "P1"), item("movie", 22, "P2"));
        List<Nuvio.Item> lo = Arrays.asList(item("movie", 31, "L1"), item("series", 1, "L2"), item("movie", 2, "same as T2"));
        List<Nuvio.Item> mixed = Streaming.Spot.mix(Arrays.asList(tr, fr, po, lo), Streaming.Spot.CYCLE_LOCAL, 24);
        equal("movie:1,movie:31,movie:11,movie:2,series:1,movie:21", Streaming.Spot.joinKeys(mixed, 6),
                "with local titles: trending, local, new, trending, local, popular");
        equal(9, mixed.size(), "every title once: the local copy of T2 is skipped");
        List<Nuvio.Item> empty = new ArrayList<>();
        mixed = Streaming.Spot.mix(Arrays.asList(empty, Arrays.asList(item("movie", 11, "F1")), Arrays.asList(item("movie", 21, "P1")),
                Arrays.asList(item("movie", 31, "L1"), item("movie", 32, "L2"))), Streaming.Spot.CYCLE_LOCAL, 24);
        equal("movie:11,movie:31,movie:21,movie:32", Streaming.Spot.joinKeys(mixed, 9), "an empty list's turn goes to the next one");
        equal(2, Streaming.Spot.mix(Arrays.asList(tr, fr, po, lo), Streaming.Spot.CYCLE_LOCAL, 2).size(), "mix stops at max");
    }

    private static List<Nuvio.Item> randomItems(java.util.Random rnd) {
        List<Nuvio.Item> out = new ArrayList<>();
        int n = rnd.nextInt(12);
        for (int i = 0; i < n; i++) out.add(item(rnd.nextBoolean() ? "movie" : "series", rnd.nextInt(15), "x"));
        return out;
    }

    /** The 1.3.3 spotlight loop, copied, so Spot.mix can be checked against it. */
    private static List<Nuvio.Item> legacyMix(List<Nuvio.Item> trend, List<Nuvio.Item> fresh, List<Nuvio.Item> popular) {
        List<Nuvio.Item> out = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        int t = 0, n = 0, q = 0;
        for (int slot = 0; out.size() < 24 && (t < trend.size() || n < fresh.size() || q < popular.size()); slot++) {
            int want = slot % 2 == 0 ? 0 : (slot % 4 == 1 ? 1 : 2);
            Nuvio.Item pick = null;
            for (int tries = 0; tries < 3 && pick == null; tries++, want = (want + 1) % 3) {
                List<Nuvio.Item> src = want == 0 ? trend : want == 1 ? fresh : popular;
                while (pick == null && (want == 0 ? t : want == 1 ? n : q) < src.size()) {
                    Nuvio.Item it = src.get(want == 0 ? t++ : want == 1 ? n++ : q++);
                    if (seen.add(Streaming.Spot.itemKey(it))) pick = it;
                }
            }
            if (pick != null) out.add(pick);
        }
        return out;
    }

    /** v1.3.3 stability fixes + in-app updater metadata & security checks. */
    private static void v133Checks() {
        // PhoneSetup HTML escaping (single-quoted attributes)
        equal("O&#39;Fallon", PhoneSetup.escHtml("O'Fallon"), "escHtml escapes apostrophes for single-quoted HTML attributes");
        equal("St. John&#39;s &amp; &quot;Test&quot;", PhoneSetup.escHtml("St. John's & \"Test\""), "escHtml escapes all special HTML chars");

        // PhoneSetup Live TV URL normalization strips /manifest.json like ConfigReceiver
        equal("https://my-worker.workers.dev/abc123", PhoneSetup.normalizeLiveTvUrl("https://my-worker.workers.dev/abc123/manifest.json"),
                "normalizeLiveTvUrl strips trailing /manifest.json");
        equal("https://my-worker.workers.dev/abc123", PhoneSetup.normalizeLiveTvUrl("my-worker.workers.dev/abc123/manifest.json/"),
                "normalizeLiveTvUrl strips trailing slash and /manifest.json on bare host");

        // Updater.Meta parsing, version comparison, and download URL allowlist
        String sampleRelease = "{\"tag_name\":\"latest\",\"name\":\"Vesper Home v1.3.3\",\"assets\":[{\"name\":\"VesperHome.apk\","
                + "\"size\":415000,\"digest\":\"sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef\","
                + "\"browser_download_url\":\"https://github.com/KC900/vesper-home/releases/download/latest/VesperHome.apk\"}]}";
        Updater.Meta.Release rel = Updater.Meta.parseRelease(sampleRelease);
        truth(rel != null, "parseRelease parses valid GitHub release JSON");
        equal("1.3.3", rel.version, "parseRelease extracts dotted version");
        equal("https://github.com/KC900/vesper-home/releases/download/latest/VesperHome.apk", rel.apkUrl, "parseRelease extracts APK URL");
        equal("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef", rel.sha256, "parseRelease extracts sha256 digest");
        equal(415000L, rel.size, "parseRelease extracts asset size");
        truth(Updater.Meta.isNewerVersion("1.3.2", "1.3.3"), "1.3.3 is newer than 1.3.2");
        truth(!Updater.Meta.isNewerVersion("1.3.3", "1.3.3"), "same version is not newer");
        truth(!Updater.Meta.isNewerVersion("1.3.3", "1.3.2"), "older version is not newer");
        truth(Updater.Meta.isNewerVersion("1.4.0-beta.2", "1.4.0"), "a release is newer than its test build");
        truth(!Updater.Meta.isNewerVersion("1.4.0", "1.4.0-beta.2"), "a test build is not newer than its release");
        truth(!Updater.Meta.isNewerVersion("1.4.0-beta.2", "1.3.3"), "a 1.4.0 test build is not offered 1.3.3");
        truth(Updater.Meta.isNewerVersion("1.4.0-beta.2", "1.4.1"), "a 1.4.0 test build is offered 1.4.1");
        truth(!Updater.Meta.isNewerVersion("1.4.0-beta.10", "1.4.0-beta.2"), "two test builds of a version don't offer each other");
        truth(Updater.Meta.isAllowedDownloadUrl("https://github.com/KC900/vesper-home/releases/download/latest/VesperHome.apk"), "official release URL allowed");
        truth(Updater.Meta.isAllowedDownloadUrl("https://objects.githubusercontent.com/github-production-release-asset/123"), "GitHub CDN redirect allowed");
        truth(!Updater.Meta.isAllowedDownloadUrl("http://github.com/KC900/vesper-home/releases/download/latest/VesperHome.apk"), "plain HTTP download blocked");
        truth(!Updater.Meta.isAllowedDownloadUrl("https://github.com/other/repo/releases/download/latest/VesperHome.apk"), "other GitHub repo blocked");
        truth(!Updater.Meta.isAllowedDownloadUrl("https://evil.example.com/VesperHome.apk"), "arbitrary host blocked");
        truth(Updater.Meta.isZipMagic(new byte[] {'P', 'K', 3, 4}), "valid APK ZIP magic accepted");
        truth(!Updater.Meta.isZipMagic(new byte[] {'<', 'h', 't', 'm'}), "HTML error page rejected as APK");

        // Preceding checksums.txt asset + nested uploader object must never hijack VesperHome.apk selection or version
        String multiAssetRelease = "{\"author\":{\"name\":\"release-bot 9.9.9\"},\"tag_name\":\"latest\",\"name\":\"Vesper Home v1.3.3\","
                + "\"assets\":["
                + "{\"name\":\"checksums.txt\",\"size\":128,\"uploader\":{\"name\":\"VesperHome.apk\"},"
                + "\"digest\":\"sha256:aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\","
                + "\"browser_download_url\":\"https://github.com/KC900/vesper-home/releases/download/latest/checksums.txt\"},"
                + "{\"uploader\":{\"name\":\"KC900\",\"id\":1},\"name\":\"VesperHome.apk\",\"size\":432100,"
                + "\"digest\":\"sha256:bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb\","
                + "\"browser_download_url\":\"https:\\/\\/github.com\\/KC900\\/vesper-home\\/releases\\/download\\/latest\\/VesperHome.apk\"}"
                + "]}";
        Updater.Meta.Release multi = Updater.Meta.parseRelease(multiAssetRelease);
        truth(multi != null, "multi-asset release parses");
        equal("1.3.3", multi.version, "parseVersion reads top-level release name, ignoring nested author.name");
        equal("https://github.com/KC900/vesper-home/releases/download/latest/VesperHome.apk", multi.apkUrl,
                "parseRelease skips preceding checksums.txt and selects VesperHome.apk URL");
        equal("bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb", multi.sha256,
                "parseRelease selects VesperHome.apk sha256 digest, not checksums.txt digest");
        equal(432100L, multi.size, "parseRelease selects VesperHome.apk size, not checksums.txt size");
    }

    /** 1-click update: only Vesper, signed with the installed app's key, at a higher version code, is handed to Android. */
    private static void installCheckChecks() {
        java.util.Set<String> mine = new java.util.HashSet<>(Arrays.asList("aa11"));
        java.util.Set<String> same = new java.util.HashSet<>(Arrays.asList("aa11"));
        java.util.Set<String> other = new java.util.HashSet<>(Arrays.asList("bb22"));
        java.util.Set<String> rotated = new java.util.HashSet<>(Arrays.asList("aa11", "cc33"));
        java.util.Set<String> none = new java.util.HashSet<>();
        String pkg = "com.vesper.home";
        equal(null, Updater.Meta.installVerdict(pkg, 10303, mine, pkg, 10304, same), "same key, higher version code: install");
        truth(Updater.Meta.installVerdict(pkg, 10303, mine, pkg, 10304, other) != null, "different signing key: never installed");
        equal(null, Updater.Meta.installVerdict(pkg, 10303, mine, pkg, 10304, rotated), "rotated key whose history has ours: install");
        truth(Updater.Meta.installVerdict(pkg, 10303, mine, pkg, 10303, same) != null, "same version code (title newer than APK): not reinstalled");
        truth(Updater.Meta.installVerdict(pkg, 10303, mine, pkg, 10302, same) != null, "older version code: no downgrade");
        truth(Updater.Meta.installVerdict(pkg, 10303, mine, "com.example.other", 10304, same) != null, "another app's APK: never installed");
        truth(Updater.Meta.installVerdict(pkg, 10303, mine, null, 10304, same) != null, "unreadable APK: never installed");
        truth(Updater.Meta.installVerdict(pkg, 10303, mine, pkg, 10304, none) != null, "APK signers unreadable: fails closed");
        truth(Updater.Meta.installVerdict(pkg, 10303, none, pkg, 10304, same) != null, "installed signers unreadable: fails closed");
        truth(Updater.Meta.isAllowedDownloadUrl("https://release-assets.githubusercontent.com/github-production-release-asset/1/x"),
                "GitHub's current release-asset host is allowed (where the latest/VesperHome.apk link redirects)");
    }

    /** Nuvio registers stremio:// for addon installs; it must never be misclassified as Stremio. */
    private static void nuvioDeepLinkChecks() {
        java.util.Set<String> nuvios = new java.util.HashSet<>(Arrays.asList("com.nuvio.tv.test", "com.nuvio.app", "org.example.customnuvio"));
        truth(!U.Forks.acceptStremioHandler("com.nuvio.tv.test", nuvios), "Nuvio Arc is never classified as Stremio");
        truth(!U.Forks.acceptStremioHandler("com.nuvio.app", nuvios), "Official Nuvio (com.nuvio.app) is never classified as Stremio");
        truth(!U.Forks.acceptStremioHandler("com.nuvio.tv", nuvios), "com.nuvio.tv is never classified as Stremio");
        truth(!U.Forks.acceptStremioHandler("org.example.customnuvio", nuvios), "custom nuvio:// fork is never classified as Stremio");
        truth(!U.Forks.acceptStremioHandler("com.vesper.home", nuvios), "Vesper itself is excluded");
        truth(U.Forks.acceptStremioHandler("com.stremio.one", nuvios), "Stremio is still accepted as Stremio");
        truth(U.Forks.acceptStremioHandler("org.example.stremiofork", nuvios), "non-Nuvio stremio:// fork is still accepted");
    }

    /** Updating Vesper while Home is on screen used to leave the TV on the stock Android TV home. */
    /** Service logos: trimmed to their ink, flat covers keep their colour, pictures are left alone. */
    private static void logoFitChecks() {
        int w = 40, h = 20;
        int[] clear = new int[w * h];
        paint(clear, w, 10, 6, 8, 4, 0xFFFFFFFF);
        LogoFit.Fit f = LogoFit.measure(clear, w, h);
        truth(!f.picture, "transparent logo canvas is trimmed");
        equal(9, f.x, "ink box starts one pixel before the ink");
        equal(5, f.y, "ink box top has one pixel of room");
        equal(10, f.w, "ink box width covers the ink plus a pixel each side");
        equal(6, f.h, "ink box height covers the ink plus a pixel each side");
        equal(0, f.bg, "transparent canvas keeps the glass tile");

        int[] faint = new int[w * h];
        paint(faint, w, 2, 2, 3, 3, 0x10FFFFFF); // below MIN_ALPHA: a shadow, not ink
        paint(faint, w, 20, 10, 4, 2, 0xFF000000);
        f = LogoFit.measure(faint, w, h);
        equal(19, f.x, "faint pixels are not ink");

        int[] cover = new int[w * h];
        paint(cover, w, 0, 0, w, h, 0xFF04071D);
        paint(cover, w, 15, 8, 10, 3, 0xFF26B5FF);
        f = LogoFit.measure(cover, w, h);
        truth(!f.picture, "flat cover with a wordmark is trimmed");
        equal(0xFF04071D, f.bg, "flat cover keeps its background colour");
        equal(12, f.w, "cover ink box is the wordmark");

        int[] noisy = new int[w * h];
        paint(noisy, w, 0, 0, w, h, 0xFF04071D);
        paint(noisy, w, 15, 8, 10, 3, 0xFF0A0F25); // within MIN_DIFF of the background
        truth(LogoFit.measure(noisy, w, h).picture, "a cover with nothing standing out is left alone");

        int[] photo = new int[w * h];
        paint(photo, w, 0, 0, w, h, 0xFF203040);
        paint(photo, w, w - 5, h - 5, 5, 5, 0xFFE0C080);
        truth(LogoFit.measure(photo, w, h).picture, "corners that disagree mean a picture");

        int[] busy = new int[w * h];
        paint(busy, w, 0, 0, w, h, 0xFF101010);
        paint(busy, w, 1, 1, w - 2, h - 2, 0xFFF0F0F0);
        truth(LogoFit.measure(busy, w, h).picture, "ink over most of a flat picture means a picture");

        int[] clearRgb = new int[w * h];
        clearRgb[w - 1] = 0x00FF0000; // transparent corners may carry any colour
        paint(clearRgb, w, 10, 6, 8, 4, 0xFFFFFFFF);
        truth(!LogoFit.measure(clearRgb, w, h).picture, "transparent corners with different RGB still trim");

        truth(LogoFit.measure(new int[w * h], w, h).picture, "an empty canvas is left as it is");
        truth(LogoFit.measure(new int[3], w, h).picture, "a short pixel array is left as it is");

        int boxW = 152, boxH = 74;
        int[] wide = LogoFit.size(400, 50, boxW, boxH), tall = LogoFit.size(60, 60, boxW, boxH);
        truth(wide[0] <= boxW && wide[1] <= boxH, "a wide wordmark stays inside the box");
        truth(tall[0] <= boxW && tall[1] <= boxH, "a square mark stays inside the box");
        double target = LogoFit.AREA_SHARE * boxW * boxH;
        equal(boxH, tall[1], "a square mark is as tall as the short box allows");
        int[] compact = LogoFit.size(120, 60, boxW, boxH);
        truth(Math.abs(compact[0] * compact[1] - target) / target < 0.03, "a compact mark gets the shared area");
        int[] medium = LogoFit.size(200, 60, boxW, boxH);
        truth(Math.abs(medium[0] * medium[1] - target) / target < 0.03, "a medium wordmark gets the same area");
        truth(Math.abs(medium[0] / (double) medium[1] - 200 / 60.0) < 0.05, "sizing keeps the logo's shape");
        equal(Math.round(wide[0] / (float) wide[1]), 8, "a too-wide wordmark shrinks without stretching");
        truth(wide[0] == boxW, "a too-wide wordmark fills the box width");

        equal(0xFF04071D, LogoFit.lighten(0xFF04071D, 0f), "lighten 0 keeps the colour");
        equal(0xFFFFFFFF, LogoFit.lighten(0xFF04071D, 1f), "lighten 1 is white");
        equal(0xFF808080, LogoFit.lighten(0x00000000, 128 / 255f), "lighten makes the colour opaque");
    }

    private static void paint(int[] px, int w, int x, int y, int pw, int ph, int color) {
        for (int yy = y; yy < y + ph; yy++) for (int xx = x; xx < x + pw; xx++) px[yy * w + xx] = color;
    }

    private static void homeAfterUpdateChecks() {
        final long now = 1_000_000_000L;
        truth(HomeButtonService.reopenAfterUpdate(true, now - 2_000, now), "updated 2 s ago while Home was on screen: back to Home");
        truth(!HomeButtonService.reopenAfterUpdate(false, now - 2_000, now), "updated while another app was in front: leave it there");
        truth(!HomeButtonService.reopenAfterUpdate(true, now - HomeButtonService.REOPEN_WINDOW_MS, now), "service back only after the window: not the update");
        truth(!HomeButtonService.reopenAfterUpdate(true, now - 3_600_000, now), "an old update (e.g. service restarted later) never pulls Home forward");
        truth(!HomeButtonService.reopenAfterUpdate(true, now + 5_000, now), "update time in the future (clock change) is ignored");
        truth(HomeButtonService.reopenAfterUpdate(false, now - 60_000, now - 2_000, now), "Install now from Settings a minute before the update: back to Home");
        truth(!HomeButtonService.reopenAfterUpdate(false, 0L, now - 2_000, now), "update from Downloader while another app was in front: leave it there");
        truth(!HomeButtonService.reopenAfterUpdate(false, now - 2_000 - HomeButtonService.SELF_UPDATE_WINDOW_MS, now - 2_000, now),
                "an old, cancelled Install now doesn't count for a later update");
        truth(!HomeButtonService.reopenAfterUpdate(false, now - 1_000, now - 2_000, now), "Install now after the update happened doesn't count");
        truth(!HomeButtonService.reopenAfterUpdate(false, now - 60_000, now - HomeButtonService.REOPEN_WINDOW_MS, now),
                "service back only after the window: not the update, even after Install now");
    }

    private static Nuvio.Item item(String type, long id, String title) {
        Nuvio.Item item = new Nuvio.Item();
        item.type = type;
        item.tmdbId = id;
        item.title = title;
        return item;
    }

    private static Nuvio.Item pick(String type, long id, String title) {
        Nuvio.Item item = item(type, id, title);
        item.channel = "Because you watched Test";
        return item;
    }

    private static HomeActivity state(List<Nuvio.Item> items, int index, Nuvio.Item pick, boolean used) throws Exception {
        Class<?> unsafeClass = Class.forName("sun.misc.Unsafe");
        Field singleton = unsafeClass.getDeclaredField("theUnsafe");
        singleton.setAccessible(true);
        Object unsafe = singleton.get(null);
        HomeActivity home = (HomeActivity) unsafeClass.getMethod("allocateInstance", Class.class).invoke(unsafe, HomeActivity.class);
        set(home, "trend", new ArrayList<>(items));
        set(home, "trendIdx", index);
        set(home, "becausePick", pick);
        set(home, "firstKeyDone", used);
        set(home, "trendLogos", new java.util.HashMap<String, String>()); // field initialisers don't run here
        return home;
    }

    /** Cinema Dock membership: your apps only, in your order; removing or hiding one never pulls another app in. */
    private static void dockChecks() {
        List<String> installed = Arrays.asList("nuvio", "smarttube", "tidal", "nordvpn", "netflix", "youtube", "kodi", "plex");
        List<String> seed = Arrays.asList("youtube", "netflix", "nuvio", "plex", "kodi", "tidal", "smarttube");
        equal(Arrays.asList("nuvio", "smarttube", "tidal", "nordvpn"),
                Apps.dockPkgs("nuvio,smarttube,tidal,nordvpn", null, installed, seed), "dock keeps your order");
        equal(Arrays.asList("nuvio", "tidal", "nordvpn"),
                Apps.dockPkgs("nuvio,tidal,nordvpn", null, installed, seed), "removing an app leaves a gap-free dock, no stand-in");
        equal(Arrays.asList("nuvio", "tidal"),
                Apps.dockPkgs("nuvio,smarttube,tidal", null, Arrays.asList("nuvio", "tidal", "netflix"), seed),
                "hidden or uninstalled app is not replaced by another app");
        equal(new ArrayList<String>(), Apps.dockPkgs("", null, installed, seed), "an emptied dock stays empty");
        equal(Arrays.asList("youtube", "netflix", "nuvio", "plex", "kodi", "tidal"),
                Apps.dockPkgs(null, null, installed, seed), "a never-changed dock is seeded with most-used apps, at most 6");
        equal(Arrays.asList("tidal"), Apps.dockPkgs(null, Arrays.asList("tidal"), installed, seed),
                "older pins alone are not topped up");
        equal(Arrays.asList("smarttube", "nuvio", "tidal"),
                Apps.dockPkgs("smarttube,nuvio,smarttube", Arrays.asList("tidal", "nuvio"), installed, seed),
                "duplicates dropped, pins after the order");
        equal(7, Apps.dockPkgs("nuvio,smarttube,tidal,nordvpn,netflix,youtube,kodi", null, installed, seed).size(),
                "1.5.0: seven of your apps all stay (the dock holds up to 8)");
    }

    /** Accessibility-list preservation and local-ADB command verification in Settings. */
    private static void settingsChecks() {
        String pkg = "com.vesper.home";
        String cls = "com.vesper.home.HomeButtonService";
        String full = pkg + "/" + cls;
        String other = "flar2.homebutton/flar2.homebutton.a.i";
        String third = "dev.vodik7.tvquickactions/.MainService";

        equal(full, SettingsActivity.addAccessibilityService(null, pkg, cls), "add a11y onto null");
        equal(full, SettingsActivity.addAccessibilityService("null", pkg, cls), "add a11y onto literal null");
        equal(other + ":" + full, SettingsActivity.addAccessibilityService(other, pkg, cls), "add a11y preserves other services");
        equal(other + ":" + third + ":" + full,
                SettingsActivity.addAccessibilityService(other + ":" + pkg + "/.HomeButtonService:" + third, pkg, cls),
                "add a11y deduplicates short form while keeping others");
        equal(other + ":" + third,
                SettingsActivity.removeAccessibilityService(other + ":" + full + ":" + third, pkg, cls),
                "remove a11y strips only Vesper");
        equal(other,
                SettingsActivity.removeAccessibilityService(pkg + "/.HomeButtonService:" + other, pkg, cls),
                "remove a11y strips short form and keeps other");
        equal("", SettingsActivity.removeAccessibilityService(full, pkg, cls), "remove sole a11y returns empty");
        truth(SettingsActivity.hasAccessibilityService(other + ":" + pkg + "/.HomeButtonService", pkg, cls),
                "hasAccessibilityService matches short form");
        truth(!SettingsActivity.hasAccessibilityService(other, pkg, cls),
                "hasAccessibilityService ignores unrelated services");

        truth(!SettingsActivity.commandSucceeded(null, null), "null adb output fails");
        truth(!SettingsActivity.commandSucceeded("SecurityException: Permission denial", null), "error text without marker fails");
        truth(!SettingsActivity.commandSucceeded("Error: unknown package\n__VESPER_OK__", null), "error text even with marker fails");
        truth(SettingsActivity.commandSucceeded("__VESPER_OK__\n", null), "clean marker succeeds when no state check");
        truth(!SettingsActivity.commandSucceeded("__VESPER_OK__\n", Boolean.FALSE), "failed state check overrides marker");
        truth(SettingsActivity.commandSucceeded("Warning: benign\n", Boolean.TRUE), "verified state check confirms success");
    }

    /** v1.1.0 checks: Fahrenheit weather, Nuvio fork recognition, PhoneSetup helpers, and QR code matrix structure. */
    private static void v11Checks() {
        equal(32, WeatherGlyph.displayTemp(0, true), "0C converts to 32F");
        equal(68, WeatherGlyph.displayTemp(20, true), "20C converts to 68F");
        equal(14, WeatherGlyph.displayTemp(-10, true), "-10C converts to 14F");
        equal("8\u00b0", WeatherGlyph.formatTemp(8, false), "Celsius formatting");
        equal("46\u00b0F", WeatherGlyph.formatTemp(8, true), "Fahrenheit formatting");

        truth(U.Forks.matches("com.nuvio.tv"), "standard Nuvio recognized");
        truth(U.Forks.matches("com.nuvio.tv.test"), "Nuvio Arc recognized");
        truth(U.Forks.matches("com.nuvio.tv.ke"), "Nuvio KE recognized");
        truth(U.Forks.matches("com.nuvio.enhanced"), "Nuvio Enhanced recognized");
        truth(U.Forks.matches("com.nuvio.one"), "arbitrary com.nuvio.* fork recognized");
        truth(!U.Forks.matches("com.netflix.ninja"), "non-Nuvio package ignored");
        equal("Nuvio KE", U.Forks.fallbackLabel("com.nuvio.tv.ke"), "Nuvio KE fallback label");
        equal("Nuvio Enhanced", U.Forks.fallbackLabel("com.nuvio.enhanced"), "Nuvio Enhanced fallback label");

        equal("Saved (\u2026cdef)", PhoneSetup.maskSecret("1234567890abcdef"), "maskSecret hides prefix");
        equal("", PhoneSetup.maskSecret("   "), "maskSecret handles blank");
        equal("com.nuvio.tv.ke", PhoneSetup.queryParam("pkg=com.nuvio.tv.ke&t=99", "pkg"), "queryParam extracts pkg");

        boolean[][] qr = QrCode.encode("http://192.168.1.50:8765/a1b2c3d4");
        equal(29, qr.length, "33-byte URL fits in QR Version 3 (29x29)");
        equal(29, qr[0].length, "QR matrix is square");
        truth(qr[0][0] && qr[3][3] && !qr[1][1], "top-left finder pattern valid");
        truth(qr[0][28] && qr[3][25] && !qr[1][27], "top-right finder pattern valid");
        truth(qr[28][0] && qr[25][3] && !qr[27][1], "bottom-left finder pattern valid");
        truth(qr[21][8], "fixed dark module present");

        // v1.1.1 checks: dual TMDB key/token support, VPN interface filtering, update version comparison
        equal(null, PhoneSetup.validateTmdbKeyFormat("a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6"), "valid 32-char TMDB v3 key accepted");
        String jwt = "eyJhbGciOiJIUzI1NiJ9.eyJhdWQiOiIxMjM0NTY3ODkwMTIzNDU2Nzg5MCJ9.sig_abc123456";
        equal(null, PhoneSetup.validateTmdbKeyFormat(jwt), "valid TMDB v4 JWT Read Access Token accepted");
        truth(PhoneSetup.validateTmdbKeyFormat("short") != null, "too-short key rejected");
        truth(PhoneSetup.validateTmdbKeyFormat("bad key with spaces 123456") != null, "key with spaces rejected");

        String[] v3Req = Http.prepareTmdbRequest("https://api.themoviedb.org/3/trending/all/week?api_key=abc123def456&language=en-US");
        equal(null, v3Req[1], "v3 key keeps query param without Bearer header");
        String[] v4Req = Http.prepareTmdbRequest("https://api.themoviedb.org/3/trending/all/week?api_key=" + jwt + "&language=en-US");
        equal("https://api.themoviedb.org/3/trending/all/week?language=en-US", v4Req[0], "v4 token stripped cleanly from query");
        equal(jwt, v4Req[1], "v4 token moved to Bearer header");
        String[] v4Only = Http.prepareTmdbRequest("https://api.themoviedb.org/3/configuration?api_key=" + jwt);
        equal("https://api.themoviedb.org/3/configuration", v4Only[0], "sole v4 api_key strips trailing question mark");

        truth(PhoneSetup.isVpnInterface("tun0"), "tun0 detected as VPN");
        truth(PhoneSetup.isVpnInterface("wg0"), "wg0 detected as VPN");
        truth(PhoneSetup.isVpnInterface("nordlynx"), "nordlynx detected as VPN");
        truth(!PhoneSetup.isVpnInterface("wlan0"), "wlan0 allowed for LAN QR");
        truth(!PhoneSetup.isVpnInterface("eth0"), "eth0 allowed for LAN QR");

        equal("1.2.0", SettingsActivity.parseReleaseVersion("{\"name\":\"Vesper Home 1.2.0\",\"tag_name\":\"latest\"}"), "parseReleaseVersion extracts version from name");
        truth(SettingsActivity.isNewerVersion("1.1.1", "1.2.0"), "1.2.0 is newer than 1.1.1");
        truth(SettingsActivity.isNewerVersion("1.1.1", "1.1.2"), "1.1.2 is newer than 1.1.1");
        truth(!SettingsActivity.isNewerVersion("1.1.1", "1.1.1"), "same version is not newer");
        truth(!SettingsActivity.isNewerVersion("1.2.0", "1.1.9"), "older version is not newer");

        // Two-panel Settings category model (v1.4.0-beta.13)
        List<SettingsActivity.Cat> catsDone = SettingsActivity.categories(false);
        List<SettingsActivity.Cat> catsSetup = SettingsActivity.categories(true);
        equal(8, catsDone.size(), "completed setup shows 8 left-rail categories");
        equal(9, catsSetup.size(), "incomplete setup prepends Setup checklist category");
        equal("setup", catsSetup.get(0).id, "Setup checklist leads rail when setup incomplete");
        equal("look", catsDone.get(0).id, "Look & theme leads rail once setup is complete");
        equal("backup", catsDone.get(catsDone.size() - 1).id, "Backup & updates sits at bottom of rail");
        truth(catsDone.get(0).personal && catsDone.get(1).personal, "Look & Spotlight are personal categories");
        for (int i = 2; i < catsDone.size(); i++) truth(!catsDone.get(i).personal, "remaining categories are TV-wide: " + catsDone.get(i).id);
        equal("setup", SettingsActivity.initialCategory(true, null, 4, null), "explicit checklist extra opens setup");
        equal("setup", SettingsActivity.initialCategory(false, null, 2, null), "incomplete setup opens setup");
        equal("profiles", SettingsActivity.initialCategory(false, "profiles", 4, null), "profiles extra opens profiles");
        equal("profiles", SettingsActivity.initialCategory(false, "add_profile", 4, null), "add_profile extra opens profiles");
        equal("setup", SettingsActivity.initialCategory(false, null, 0, null), "a brand-new TV opens the checklist");
        // 1.5.0: Settings opens where it was left; the first time on Layout & weather, not the theme picker
        equal("layout", SettingsActivity.initialCategory(false, null, 4, null), "the first time Settings opens on Layout & weather");
        equal("layout", SettingsActivity.initialCategory(false, null, 3, null), "one setup step left doesn't open the checklist every time");
        boolean firstIsCategory = false;
        for (SettingsActivity.Cat c : catsDone) if (c.id.equals(SettingsActivity.FIRST_PAGE)) firstIsCategory = true;
        truth(firstIsCategory && !SettingsActivity.isPeekCategory(SettingsActivity.FIRST_PAGE), "the first page is a rail category, not the theme peek");
        for (SettingsActivity.Cat c : catsDone) {
            equal(c.id, SettingsActivity.initialCategory(false, null, 4, c.id), "Settings opens again where it was left: " + c.id);
        }
        equal("look", SettingsActivity.initialCategory(false, null, 4, "look"), "left on Look & theme opens there again");
        equal("setup", SettingsActivity.initialCategory(false, null, 3, "setup"), "left on an unfinished checklist opens it again");
        equal("layout", SettingsActivity.initialCategory(false, null, 4, "setup"), "a finished checklist (gone from the rail) isn't opened again");
        equal("layout", SettingsActivity.initialCategory(false, null, 4, "kids"), "a category that's gone opens the first page");
        equal("layout", SettingsActivity.initialCategory(false, null, 4, ""), "an empty saved page opens the first page");
        equal("setup", SettingsActivity.initialCategory(true, null, 4, "sources"), "the checklist extra wins over where it was left");
        equal("profiles", SettingsActivity.initialCategory(false, "add_profile", 4, "sources"), "adding a profile wins over where it was left");
        equal("setup", SettingsActivity.initialCategory(false, null, 1, "sources"), "an unfinished new TV still opens the checklist");
        truth(Backup.Policy.isTransientKey(SettingsActivity.P_LAST_PAGE), "where Settings was left isn't in a backup");
        truth(SettingsActivity.isPeekCategory("look"), "Look & theme enables Live Theme Peek");
        truth(!SettingsActivity.isPeekCategory("device"), "non-Look categories keep centered glass sheet");
        equal("Personal to Sam", SettingsActivity.scopeBadgeText("look", true, "Sam"), "personal category badge names active profile");
        equal("Personal to Sam", SettingsActivity.scopeBadgeText("spotlight", true, "Sam"), "spotlight badge names active profile");
        equal("Shared on this TV", SettingsActivity.scopeBadgeText("layout", true, "Sam"), "shared category badge marks TV-wide");
        equal("", SettingsActivity.scopeBadgeText("profiles", true, "Sam"), "Profiles category hides scope badge");
        equal("", SettingsActivity.scopeBadgeText("look", false, "Sam"), "solo TV hides scope badges");
        truth(SettingsActivity.detailSubtitleText("look", true, "Sam").contains("Sam"), "personal subtitle mentions active profile");
        truth(SettingsActivity.detailSubtitleText("device", true, "Sam").startsWith("Applies to every profile"), "shared subtitle explains TV-wide scope");
    }

    private static void v112Checks() throws Exception {
        // 1. PhoneSetup head parsing & non-blocking pool
        PhoneSetup.Head getHead = PhoneSetup.readHead(new java.io.ByteArrayInputStream(
                "GET /abcd1234/apps HTTP/1.1\r\nHost: 10.0.0.11:8765\r\nBadHeaderNoColon\r\n\r\n".getBytes("UTF-8")));
        truth(getHead != null, "valid GET head parsed");
        equal("GET", getHead.method, "GET method parsed");
        equal("/abcd1234/apps", getHead.target, "GET target parsed");
        equal(0, getHead.contentLen, "GET has zero content length");
        truth(!getHead.tooLarge, "GET not marked tooLarge");

        PhoneSetup.Head postHead = PhoneSetup.readHead(new java.io.ByteArrayInputStream(
                "POST /abcd1234/config HTTP/1.1\r\nContent-Length: 42\r\n\r\n".getBytes("UTF-8")));
        truth(postHead != null && "POST".equals(postHead.method) && postHead.contentLen == 42 && !postHead.tooLarge,
                "POST Content-Length parsed cleanly");

        PhoneSetup.Head bigHead = PhoneSetup.readHead(new java.io.ByteArrayInputStream(
                "POST /abcd1234/icon HTTP/1.1\r\nContent-Length: 6000000\r\n\r\n".getBytes("UTF-8")));
        truth(bigHead != null && bigHead.tooLarge, "oversize Content-Length flagged as 413");

        equal(null, PhoneSetup.readHead(new java.io.ByteArrayInputStream(new byte[0])), "empty stream returns null head");
        equal(null, PhoneSetup.readHead(new java.io.ByteArrayInputStream(new byte[] {0x16, 0x03, 0x01, 0x00, 0x05})),
                "TLS ClientHello fails fast");

        // Pool concurrency test: 6 idle sockets must not block a 7th real GET
        java.util.concurrent.ThreadPoolExecutor pool = PhoneSetup.newConnPool("test-phone-conn");
        java.net.ServerSocket ss = new java.net.ServerSocket(0, 16, java.net.InetAddress.getLoopbackAddress());
        final java.util.concurrent.atomic.AtomicInteger timedOut = new java.util.concurrent.atomic.AtomicInteger();
        Thread acceptThread = new Thread(() -> {
            while (!ss.isClosed()) {
                try {
                    final java.net.Socket s = ss.accept();
                    pool.execute(() -> {
                        try (java.net.Socket sock = s) {
                            sock.setSoTimeout(350);
                            PhoneSetup.Head h = PhoneSetup.readHead(sock.getInputStream());
                            if (h != null && "GET".equals(h.method)) {
                                sock.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nOK".getBytes("US-ASCII"));
                                sock.getOutputStream().flush();
                            }
                        } catch (java.net.SocketTimeoutException ste) {
                            timedOut.incrementAndGet();
                        } catch (Throwable ignored) {}
                    });
                } catch (Throwable closed) {
                    break;
                }
            }
        });
        acceptThread.setDaemon(true);
        acceptThread.start();
        List<java.net.Socket> idles = new ArrayList<>();
        try {
            int port = ss.getLocalPort();
            for (int i = 0; i < 6; i++) idles.add(new java.net.Socket("127.0.0.1", port));
            long t0 = System.currentTimeMillis();
            try (java.net.Socket real = new java.net.Socket("127.0.0.1", port)) {
                real.setSoTimeout(1000);
                real.getOutputStream().write("GET /ping HTTP/1.1\r\n\r\n".getBytes("US-ASCII"));
                real.getOutputStream().flush();
                byte[] buf = new byte[64];
                int n = real.getInputStream().read(buf);
                String resp = new String(buf, 0, Math.max(0, n), "US-ASCII");
                truth(resp.contains("200 OK"), "real GET succeeds immediately despite 6 idle sockets");
            }
            truth(System.currentTimeMillis() - t0 < 1000L, "real GET completed under 1s");
            Thread.sleep(500);
            equal(6, timedOut.get(), "all 6 idle sockets closed by read timeout");
        } finally {
            for (java.net.Socket s : idles) try { s.close(); } catch (Throwable ignored) {}
            try { ss.close(); } catch (Throwable ignored) {}
            pool.shutdownNow();
        }

        // 2. Weather parsing, validation, retries, provider order
        Weather.Location ipapi = Weather.parseIpLocation("https://ipapi.co/json/",
                "{\"city\":\"Ghent\",\"latitude\":51.0543,\"longitude\":3.7174}");
        truth(ipapi != null && "Ghent".equals(ipapi.city) && Math.abs(ipapi.lat - 51.0543) < 1e-4, "ipapi.co parsed");

        Weather.Location geojs = Weather.parseIpLocation("https://get.geojs.io/v1/ip/geo.json",
                "{\"city\":\"Austin\",\"latitude\":\"30.2672\",\"longitude\":\"-97.7431\"}");
        truth(geojs != null && "Austin".equals(geojs.city) && Math.abs(geojs.lon + 97.7431) < 1e-4, "geojs string coords parsed");

        Weather.Location ipwhoOk = Weather.parseIpLocation("https://ipwho.is/",
                "{\"success\":true,\"city\":\"London\",\"latitude\":51.5072,\"longitude\":-0.1276}");
        truth(ipwhoOk != null && "London".equals(ipwhoOk.city), "ipwho.is success:true parsed");
        equal("", ipwhoOk.cc, "no country in the reply: empty country code");
        equal("BE", Weather.parseIpLocation("https://ipwho.is/", "{\"success\":true,\"city\":\"Bekkevoort\",\"country\":\"Belgium\","
                + "\"country_code\":\"BE\",\"latitude\":50.94,\"longitude\":5.12}").cc, "ipwho.is country_code read");
        equal("BE", Weather.parseIpLocation("https://ipapi.co/json/", "{\"city\":\"Ghent\",\"country\":\"BE\","
                + "\"country_name\":\"Belgium\",\"latitude\":51.05,\"longitude\":3.72}").cc, "ipapi.co two-letter country read");
        equal("NL", Weather.parseIpLocation("https://get.geojs.io/v1/ip/geo.json", "{\"city\":\"Utrecht\",\"country\":\"Netherlands\","
                + "\"country_code\":\"nl\",\"latitude\":\"52.09\",\"longitude\":\"5.12\"}").cc, "geojs country_code uppercased");
        equal("", Weather.parseIpLocation("https://get.geojs.io/v1/ip/geo.json", "{\"city\":\"X\",\"country\":\"Netherlands\","
                + "\"latitude\":\"52.09\",\"longitude\":\"5.12\"}").cc, "a country name alone isn't taken as a code");
        equal("BE", Weather.parseGeocoding("{\"results\":[{\"name\":\"Leuven\",\"country\":\"Belgium\",\"country_code\":\"BE\","
                + "\"latitude\":50.88,\"longitude\":4.70}]}").get(0).cc, "city search keeps the country code");
        equal(null, Weather.parseIpLocation("https://ipwho.is/",
                "{\"success\":false,\"message\":\"limit\",\"latitude\":51.5,\"longitude\":-0.1}"), "ipwho.is success:false rejected");

        truth(!Weather.validCoords(Double.NaN, 3.7), "NaN lat rejected");
        truth(!Weather.validCoords(0.0, 0.0), "(0,0) rejected");
        truth(!Weather.validCoords(91.0, 0.0), "lat > 90 rejected");
        truth(!Weather.validCoords(50.0, -181.0), "lon < -180 rejected");
        truth(Weather.validCoords(51.05, 3.72), "valid coords accepted");

        List<Weather.GeoMatch> geos = Weather.parseGeocoding(
                "{\"results\":[{\"name\":\"Paris\",\"admin1\":\"\\u00cele-de-France\",\"country\":\"France\",\"latitude\":48.8566,\"longitude\":2.3522},"
                        + "{\"name\":\"Singapore\",\"country\":\"Singapore\",\"latitude\":1.3521,\"longitude\":103.8198}]}");
        equal(2, geos.size(), "geocoding parses multiple results");
        equal("Paris, \u00cele-de-France, France", geos.get(0).label(), "geocoding label decodes unicode admin1");
        equal("Singapore, Singapore", geos.get(1).label(), "geocoding label omits missing admin1");

        equal(2 * 60_000L, Weather.retryDelayMs(1), "1st failure retries in 2 min");
        equal(5 * 60_000L, Weather.retryDelayMs(2), "2nd failure retries in 5 min");
        equal(20 * 60_000L, Weather.retryDelayMs(3), "3rd+ failure retries in 20 min");
        equal(0, Weather.providerPlan(true).size(), "manual city skips all IP providers");
        equal(3, Weather.providerPlan(false).size(), "auto mode plans 3 IP providers");

        // 3. Spotlight batching, dedupe, seeded shuffle, previous-batch deprioritization
        int utcPlus2 = 2 * 3600_000;
        long beforeMidnight = 1_700_000_000_000L - ((1_700_000_000_000L + utcPlus2) % 86_400_000L) - 60_000L;
        long afterMidnight = beforeMidnight + 120_000L;
        truth(Streaming.Spot.batch(beforeMidnight, utcPlus2, 1440) + 1 == Streaming.Spot.batch(afterMidnight, utcPlus2, 1440),
                "Daily batch flips at local midnight");
        long before06 = beforeMidnight + 60_000L + 6 * 3600_000L - 60_000L;
        long after06 = before06 + 120_000L;
        truth(Streaming.Spot.batch(before06, utcPlus2, 360) + 1 == Streaming.Spot.batch(after06, utcPlus2, 360),
                "6-hour batch flips at local 06:00");
        truth(Streaming.Spot.batch(afterMidnight, 0, 1440) != Streaming.Spot.batch(afterMidnight, utcPlus2, 1440),
                "timezone offset affects batch boundary");

        List<Nuvio.Item> poolItems = new ArrayList<>();
        for (int i = 1; i <= 30; i++) poolItems.add(item("movie", i, "Movie " + i));
        List<Nuvio.Item> dupes = new ArrayList<>(poolItems.subList(0, 5));
        dupes.add(item("movie", 1, "Movie 1 dup"));
        dupes.add(item("series", 1, "Series 1"));
        equal(6, Streaming.Spot.dedupe(dupes).size(), "dedupeSpotItems removes same-type dup but keeps different-type ID");

        java.util.Set<String> noPrev = new java.util.HashSet<>();
        List<Nuvio.Item> b1a = Streaming.Spot.shuffle(poolItems, 100L * 1_000_003L, noPrev);
        List<Nuvio.Item> b1b = Streaming.Spot.shuffle(poolItems, 100L * 1_000_003L, noPrev);
        equal(Streaming.Spot.joinKeys(b1a, 12), Streaming.Spot.joinKeys(b1b, 12), "same batch seed gives identical order");

        java.util.Set<String> prev12 = Streaming.Spot.parseKeys(Streaming.Spot.joinKeys(b1a, 12));
        List<Nuvio.Item> b2 = Streaming.Spot.shuffle(poolItems, 101L * 1_000_003L, prev12);
        truth(!Streaming.Spot.itemKey(b1a.get(0)).equals(Streaming.Spot.itemKey(b2.get(0))), "next batch opens with a different title");
        for (int i = 0; i < 18; i++) {
            truth(!prev12.contains(Streaming.Spot.itemKey(b2.get(i))), "fresh title precedes previous-batch titles at index " + i);
        }
        for (int i = 18; i < 30; i++) {
            truth(prev12.contains(Streaming.Spot.itemKey(b2.get(i))), "previous-batch title moved to back at index " + i);
        }

        // 4. v1.1.3 PhoneSetup input normalization
        equal("a1b2c3d4e5f6a7b8c9d0e1f2a3b4c5d6",
                PhoneSetup.cleanTmdbKey("  a1b2c3d4 e5f6a7b8\nc9d0e1f2\ta3b4c5d6 "), "cleanTmdbKey strips accidental whitespace");
        equal(null, PhoneSetup.validateTmdbKeyFormat(PhoneSetup.cleanTmdbKey("a1b2c3d4 e5f6a7b8 c9d0e1f2 a3b4c5d6")),
                "cleaned key with spaces passes format validation");
        equal("", PhoneSetup.normalizeLiveTvUrl("   "), "blank Live TV URL stays blank");
        equal("https://tv.example.workers.dev", PhoneSetup.normalizeLiveTvUrl("tv.example.workers.dev/"),
                "Live TV URL without scheme gets https:// and trailing slash trimmed");
        equal("https://tv.example.workers.dev", PhoneSetup.normalizeLiveTvUrl("https://tv.example.workers.dev///"),
                "Live TV https URL trims trailing slashes");
        equal(null, PhoneSetup.normalizeLiveTvUrl("http://tv.example.workers.dev"), "plain http:// rejected");
        equal(null, PhoneSetup.normalizeLiveTvUrl("not a url"), "non-URL with spaces rejected");
        equal("Cleared Live TV URL", PhoneSetup.formatChangeSummary(new ArrayList<>(), Arrays.asList("Live TV URL")),
                "cleared-only summary avoids awkward Saved ... cleared");
        equal("Saved TMDB key; cleared NextDNS ID",
                PhoneSetup.formatChangeSummary(Arrays.asList("TMDB key"), Arrays.asList("NextDNS ID")),
                "mixed save+clear summary reads cleanly");
    }

    private static void v12Checks() {
        // 1. TMDB Content language & Region resolution
        equal("fr-FR", Streaming.LocaleCfg.resolveLanguage("fr-FR", "en", "US"), "explicit content language wins");
        equal("pt-BR", Streaming.LocaleCfg.resolveLanguage("", "pt", "BR"), "auto Portuguese Brazil keeps pt-BR");
        equal("pt-PT", Streaming.LocaleCfg.resolveLanguage("", "pt", "PT"), "auto Portuguese Portugal keeps pt-PT");
        equal("nl-NL", Streaming.LocaleCfg.resolveLanguage("", "nl", "BE"), "auto Dutch Belgium maps to canonical nl-NL");
        equal("de-DE", Streaming.LocaleCfg.resolveLanguage("", "de", "AT"), "auto German Austria maps to canonical de-DE");
        equal("fr-FR", Streaming.LocaleCfg.resolveLanguage("", "fr", "BE"), "auto French Belgium maps to canonical fr-FR");
        equal("es-MX", Streaming.LocaleCfg.resolveLanguage("", "es", "AR"), "auto Spanish LATAM maps to es-MX");
        equal("es-ES", Streaming.LocaleCfg.resolveLanguage("", "es", "ES"), "auto Spanish Spain maps to es-ES");
        equal("en-US", Streaming.LocaleCfg.resolveLanguage("", "en", "GB"), "auto English maps to canonical en-US");
        equal("en-US", Streaming.LocaleCfg.resolveLanguage("", "", ""), "empty locale falls back to en-US");
        equal("English", Streaming.LocaleCfg.languageDisplayName("en-US"), "languageDisplayName prints human label");
        equal("Nederlands", Streaming.LocaleCfg.languageDisplayName("nl-NL"), "languageDisplayName prints Dutch label");
        equal("BE", Streaming.LocaleCfg.resolveRegion("be", "US"), "explicit region uppercases cleanly");
        equal("NL", Streaming.LocaleCfg.resolveRegion("", "nl"), "auto region uses device country");
        equal("US", Streaming.LocaleCfg.resolveRegion("", ""), "empty region falls back to US");
        equal("BE", Streaming.LocaleCfg.resolveRegion("", "BE", "US"), "auto region prefers the TV's location over its language (beta.11 QA)");
        equal("FR", Streaming.LocaleCfg.resolveRegion("fr", "BE", "US"), "a picked region beats the location");
        equal("US", Streaming.LocaleCfg.resolveRegion("", "", "US"), "no location yet: the TV's language country");
        equal("DE", Streaming.LocaleCfg.resolveRegion("", "xx1", "de"), "a bad location code is ignored");
        equal("fr,en,null", Streaming.LocaleCfg.logoLanguages("fr-FR"), "non-English logo languages include English fallback");
        equal("en,null", Streaming.LocaleCfg.logoLanguages("en-US"), "English logo languages stay compact");
        truth(Streaming.LocaleCfg.isEnglish("en-GB"), "en-GB treated as English");
        truth(!Streaming.LocaleCfg.isEnglish("pt-BR"), "pt-BR triggers English synopsis fallback when needed");

        // 2. Stremio player detection & deep-link URI builder
        truth(U.Forks.isStremio("com.stremio.one"), "com.stremio.one detected as Stremio");
        truth(!U.Forks.isStremio("com.nuvio.tv"), "Nuvio is not Stremio");
        equal("Stremio", U.Forks.fallbackLabel("com.stremio.one"), "Stremio fallback label");
        equal("stremio:///detail/movie/tt0133093", Streaming.LocaleCfg.stremioUri("movie", "tt0133093"), "Stremio movie deep link");
        equal("stremio:///detail/series/tt0944947", Streaming.LocaleCfg.stremioUri("series", "tt0944947"), "Stremio series deep link");
        equal(null, Streaming.LocaleCfg.stremioUri("movie", "tmdb:603"), "non-IMDb id returns null Stremio URI");

        // 3. Cross-language Continue Watching title matching (origTitle fallback)
        Nuvio.Item localized = item("series", 136315, "L'Ours");
        localized.origTitle = "The Bear";
        Nuvio.Item englishCw = item("series", 0, "The Bear");
        truth(HomeActivity.sameContinueTitle(localized, englishCw), "localized TMDB item matches English CW via origTitle");
        Nuvio.Item wrongType = item("movie", 0, "The Bear");
        truth(!HomeActivity.sameContinueTitle(localized, wrongType), "origTitle match still respects movie/series namespace");

        // 4. Hide from Continue watching (with auto-reappear on newer engagement)
        Nuvio.Item bear = item("series", 0, "The Bear");
        bear.matchId = 136315;
        bear.engaged = 1_000_000L;
        Nuvio.Item dune = item("movie", 693134, "Dune: Part Two");
        dune.engaged = 1_000_000L;
        java.util.Map<String, Long> hidden = new java.util.LinkedHashMap<>();
        hidden.put(HomeActivity.cwHideKey(bear), 1_000_000L);
        String serialized = HomeActivity.formatHiddenCw(hidden);
        java.util.Map<String, Long> reloaded = HomeActivity.parseHiddenCw(serialized);
        truth(HomeActivity.isCwHidden(bear, reloaded), "hidden CW item stays hidden at same engagement");
        truth(!HomeActivity.isCwHidden(dune, reloaded), "unhidden CW item remains visible");
        List<Nuvio.Item> cwList = new ArrayList<>(Arrays.asList(bear, dune));
        HomeActivity.filterHiddenCw(cwList, reloaded);
        equal(1, cwList.size(), "filterHiddenCw removes hidden item");
        equal(dune, cwList.get(0), "remaining CW item preserved");
        bear.engaged = 2_000_000L;
        truth(!HomeActivity.isCwHidden(bear, reloaded), "re-watching hidden item later makes it reappear automatically");
    }

    private static void v13Checks() {
        // Part A: Nuvio.Resume labels & routing rules
        equal("Continue watching", Nuvio.Resume.label(Nuvio.Resume.CONTINUE, 0, "Wholphin"), "CONTINUE type label");
        equal("Play next episode", Nuvio.Resume.label(Nuvio.Resume.NEXT, 0, "Wholphin"), "NEXT type with position 0");
        equal("Watch new episode", Nuvio.Resume.label(Nuvio.Resume.NEW, 0, "Wholphin"), "NEW type label");
        equal("Open in Wholphin", Nuvio.Resume.label(Nuvio.Resume.WATCHLIST, 0, "Wholphin"), "WATCHLIST uses app name");
        equal("Continue watching", Nuvio.Resume.label(-1, 60_000L, "Wholphin"), "unknown type with progress says Continue watching");

        truth(Nuvio.Resume.useOwnLink(true, 0, "wholphin://play/123"), "watchNext with link uses own link even at pos 0");
        truth(Nuvio.Resume.useOwnLink(false, 120_000L, "nuvio://play/1"), "positive progress with link uses own link");
        truth(!Nuvio.Resume.useOwnLink(true, 120_000L, ""), "empty intentUri cannot use own link");
        truth(!Nuvio.Resume.useOwnLink(false, 0, "https://example.com"), "plain TMDB item does not use own link");

        truth(Nuvio.Resume.mayUsePlayerLink(null, false, false), "null pkg may use player link");
        truth(Nuvio.Resume.mayUsePlayerLink("com.nuvio.tv.test", true, false), "Nuvio pkg may use player link");
        truth(Nuvio.Resume.mayUsePlayerLink("com.stremio.one", false, true), "Stremio pkg may use player link");
        truth(!Nuvio.Resume.mayUsePlayerLink("org.jellyfin.androidtv", false, false), "Jellyfin pkg never hijacked to Nuvio");
        truth(!Nuvio.Resume.mayUsePlayerLink("com.github.damontecres.wholphin", false, false), "Wholphin pkg never hijacked to Nuvio");
        truth(!Nuvio.Resume.mayUsePlayerLink("com.google.android.youtube.tv", false, false), "YouTube pkg never hijacked to Nuvio");

        // Part B: ForYou.Rank scoring, filtering, diversity, hidden storage, signature
        List<ForYou.Seed> seeds = Arrays.asList(
                new ForYou.Seed("series", 95396, "Severance", true, false),
                new ForYou.Seed("series", 136315, "The Bear", false, false));

        // 2 seeds at rank 5 outrank 1 seed at rank 0 (equal votes)
        ForYou.Cand agreed = fyCand("series", 1, "Agreed Show", "Agreed Show", 7.8, 300, "2023-05-01", new int[] {18});
        agreed.seedIdx.add(0); agreed.seedRank.add(5);
        agreed.seedIdx.add(1); agreed.seedRank.add(5);
        ForYou.Cand singleTop = fyCand("series", 2, "Single Top", "Single Top", 7.8, 300, "2023-05-01", new int[] {18});
        singleTop.seedIdx.add(0); singleTop.seedRank.add(0);

        // Liked seed outweighs watched seed at same rank
        ForYou.Cand fromLiked = fyCand("series", 3, "From Liked", "From Liked", 7.5, 200, "2022-01-01", new int[] {18});
        fromLiked.seedIdx.add(0); fromLiked.seedRank.add(2);
        ForYou.Cand fromWatched = fyCand("series", 4, "From Watched", "From Watched", 7.5, 200, "2022-01-01", new int[] {18});
        fromWatched.seedIdx.add(1); fromWatched.seedRank.add(2);

        // Filtered-out candidates
        ForYou.Cand lowVotes = fyCand("movie", 10, "Low Votes", "Low Votes", 8.5, 20, "2024-01-01", new int[] {18});
        lowVotes.seedIdx.add(0); lowVotes.seedRank.add(0);
        ForYou.Cand lowScore = fyCand("movie", 11, "Low Score", "Low Score", 5.5, 500, "2024-01-01", new int[] {18});
        lowScore.seedIdx.add(0); lowScore.seedRank.add(0);
        ForYou.Cand future = fyCand("movie", 12, "Future Film", "Future Film", 8.0, 500, "2027-06-01", new int[] {18});
        future.seedIdx.add(0); future.seedRank.add(0);
        ForYou.Cand noArt = fyCand("movie", 13, "No Art", "No Art", 8.0, 500, "2024-01-01", new int[] {18});
        noArt.poster = ""; noArt.seedIdx.add(0); noArt.seedRank.add(0);
        ForYou.Cand kidsCand = fyCand("movie", 14, "Kids Movie", "Kids Movie", 8.0, 500, "2024-01-01", new int[] {16, 10751});
        kidsCand.seedIdx.add(0); kidsCand.seedRank.add(0);
        ForYou.Cand localizedDup = fyCand("series", 15, "L'Ours", "The Bear", 8.2, 500, "2024-01-01", new int[] {18});
        localizedDup.seedIdx.add(0); localizedDup.seedRank.add(0);
        ForYou.Cand hiddenCand = fyCand("movie", 16, "Hidden Film", "Hidden Film", 8.2, 500, "2024-01-01", new int[] {18});
        hiddenCand.seedIdx.add(0); hiddenCand.seedRank.add(0);

        java.util.Set<String> exKeys = new java.util.HashSet<>(Arrays.asList("movie:16"));
        java.util.Set<String> exTitles = new java.util.HashSet<>(Arrays.asList("the bear"));
        List<ForYou.Cand> ranked = ForYou.Rank.select(seeds,
                Arrays.asList(singleTop, agreed, fromWatched, fromLiked, lowVotes, lowScore, future, noArt, kidsCand, localizedDup, hiddenCand),
                exKeys, exTitles, 20000L, "2026-12-07", 2026);

        equal(4, ranked.size(), "filters drop low votes, low score, future, no art, kids, origTitle dup, hidden");
        equal("series:1", ranked.get(0).key, "2-seed consensus outranks single rank-0 candidate");
        truth(ranked.indexOf(fromLiked) < ranked.indexOf(fromWatched), "liked seed outranks watched seed at equal rank");
        equal("Because you liked Severance", fromLiked.reason, "liked seed reason uses 'Because you liked'");
        equal("Because you watched The Bear", fromWatched.reason, "watched seed reason uses 'Because you watched'");

        // Kids filter allowed when >= half of seeds are kids
        List<ForYou.Seed> kidsSeeds = Arrays.asList(
                new ForYou.Seed("movie", 100, "Toy Story", true, true),
                new ForYou.Seed("movie", 101, "Inside Out", true, true),
                new ForYou.Seed("movie", 102, "Dune", true, false));
        List<ForYou.Cand> kidsOk = ForYou.Rank.select(kidsSeeds, Arrays.asList(kidsCand),
                new java.util.HashSet<>(), new java.util.HashSet<>(), 20000L, "2026-12-07", 2026);
        equal(1, kidsOk.size(), "kids candidate allowed when majority of seeds are kids");

        // Diversity cap: max 3 per seed before overflow
        List<ForYou.Cand> divCands = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            ForYou.Cand c = fyCand("movie", 200 + i, "S0-" + i, "S0-" + i, 8.5 - i * 0.1, 400, "2024-01-01", new int[] {18});
            c.seedIdx.add(0); c.seedRank.add(i);
            divCands.add(c);
        }
        ForYou.Cand s1 = fyCand("movie", 300, "S1-0", "S1-0", 7.0, 200, "2020-01-01", new int[] {18});
        s1.seedIdx.add(1); s1.seedRank.add(8);
        divCands.add(s1);
        List<ForYou.Cand> divRanked = ForYou.Rank.select(seeds, divCands,
                new java.util.HashSet<>(), new java.util.HashSet<>(), 20000L, "2026-12-07", 2026);
        equal("movie:300", divRanked.get(3).key, "diversity caps 3 per seed before 4th from same seed");

        // Jitter deterministic within day, changes across days, bounded [0, 0.08)
        double j1 = ForYou.Rank.dailyJitter("movie:603", 20000L);
        double j2 = ForYou.Rank.dailyJitter("movie:603", 20000L);
        double j3 = ForYou.Rank.dailyJitter("movie:603", 20001L);
        truth(j1 == j2 && j1 >= 0.0 && j1 < 0.08, "daily jitter stable within day and < 0.08");
        truth(j1 != j3, "daily jitter shifts on next day");

        // Signature sensitivity
        String sig1 = ForYou.Rank.signature(seeds, "en-US", "", 20000L);
        truth(!sig1.equals(ForYou.Rank.signature(seeds, "fr-FR", "", 20000L)), "signature changes with language");
        truth(!sig1.equals(ForYou.Rank.signature(seeds, "en-US", "movie:16=100|Hidden", 20000L)), "signature changes with hidden list");
        truth(!sig1.equals(ForYou.Rank.signature(seeds, "en-US", "", 20001L)), "signature changes with dayIndex");

        // Hidden storage round-trip preserves title for future Gemini negative examples
        java.util.Map<String, ForYou.HiddenEntry> hm = new java.util.LinkedHashMap<>();
        hm.put("series:99", new ForYou.HiddenEntry("series:99", 55555L, "Emily in Paris"));
        java.util.Map<String, ForYou.HiddenEntry> hm2 = ForYou.Rank.parseHidden(ForYou.Rank.formatHidden(hm));
        truth(hm2.containsKey("series:99") && "Emily in Paris".equals(hm2.get("series:99").title) && hm2.get("series:99").at == 55555L,
                "ForYou hidden entry round-trips timestamp and title");

        // Profile-identity guard prevents queued profile-A recommendations from writing into profile-B
        truth(ForYou.sameProfile(3, "p1", 3, "p1"), "matching profile rev and id passes");
        truth(!ForYou.sameProfile(3, "p1", 4, "p2"), "profile switch rev + id mismatch rejected");
        truth(!ForYou.sameProfile(3, "p1", 4, "p1"), "same id after backup restore rev bump rejected");
        truth(!ForYou.sameProfile(3, "p1", 3, "p2"), "different profile id at same rev rejected");
        truth(ForYou.sameProfile(0, "", 0, "p1"), "empty expected id still checks rev");
        truth(!ForYou.sameProfile(0, "", 1, "p1"), "empty expected id rejects rev mismatch");
    }

    /** "My playlist": M3U parsing, the compact cache, XMLTV matching/windowing and the guide cache (no device). */
    private static void playlistChecks() throws Exception {
        String m3u = "﻿#EXTM3U x-tvg-url=\"https://guide.example/epg.xml.gz,https://other.example/e.xml\"\r\n"
                + "#EXTINF:-1 tvg-id=\"One.be@SD\" tvg-name=\"One\" tvg-logo=\"https://logo.example/one.png\" group-title=\"News, Weather\",One (1080p)\r\n"
                + "#EXTVLCOPT:http-user-agent=TestAgent/1.0\r\n"
                + "#EXTVLCOPT:http-referrer=https://ref.example/\r\n"
                + "https://cdn.example/one/master.m3u8\r\n"
                + "#EXTINF:-1 tvg-id=\"One.be@SD\" tvg-name=\"One\" group-title=\"News, Weather\",One (1080p)\r\n"
                + "https://backup.example/one.m3u8\r\n"
                + "\r\n"
                + "#EXTINF:0,Second Channel\r\n"
                + "#EXTGRP:Sports\r\n"
                + "http://iptv.example:8080/live/u/p/2.ts|User-Agent=Pipe%20Agent&Referer=https%3A%2F%2Fp.example%2F&Origin=https%3A%2F%2Fo.example\r\n"
                + "#EXTINF:-1 tvg-id=\"\" group-title='Kids' tvg-logo=\"\" http-user-agent=\"AttrAgent\",Cartoons\r\n"
                + "https://cdn.example/kids.m3u8\r\n"
                + "#EXTINF:-1 group-title=\"Films\",Some Film (2020)\r\n"
                + "http://iptv.example:8080/movie/u/p/99.mkv\r\n"
                + "#EXTINF:-1 group-title=\"Series\",Some Show S01E01\r\n"
                + "http://iptv.example:8080/series/u/p/100.mkv\r\n"
                + "#EXTINF:-1 tvg-id=\"Other.uk\",One (1080p)\r\n"
                + "https://cdn.example/other-one.m3u8\r\n"
                + "#EXTINF:-1,Multicast\r\n"
                + "udp://239.0.0.1:1234\r\n"
                + "https://cdn.example/bare.m3u8\r\n";
        PlaylistParser.Result r = PlaylistParser.parseM3u(reader(m3u));
        equal("https://guide.example/epg.xml.gz", r.tvgUrl, "x-tvg-url header gives the first guide link");
        equal(5, r.channels.size(), "live channels kept, duplicates merged");
        equal(2, r.skippedVod, "films and series left out");
        equal(1, r.skippedOther, "unplayable scheme left out");
        truth(!r.notPlaylist && !r.hlsStream && !r.truncated, "a normal list isn't flagged");
        PlaylistParser.Entry one = r.channels.get(0);
        equal("One (1080p)", one.id, "first channel id is its name");
        equal("One.be@SD", one.tvgId, "tvg-id read");
        equal("One", one.tvgName, "tvg-name read");
        equal("https://logo.example/one.png", one.logo, "tvg-logo read");
        equal("News, Weather", one.group, "quoted comma stays inside group-title");
        equal(2, one.streams.size(), "same channel twice becomes two links");
        equal("TestAgent/1.0", one.streams.get(0).ua, "#EXTVLCOPT user agent");
        equal("https://ref.example/", one.streams.get(0).ref, "#EXTVLCOPT referrer");
        equal(null, one.streams.get(1).ua, "options don't leak into the next entry");
        PlaylistParser.Entry second = r.channels.get(1);
        equal("Sports", second.group, "#EXTGRP is the group when group-title is missing");
        equal("http://iptv.example:8080/live/u/p/2.ts", second.streams.get(0).url, "pipe headers are cut off the link");
        equal("Pipe Agent", second.streams.get(0).ua, "pipe User-Agent decoded");
        equal("https://p.example/", second.streams.get(0).ref, "pipe Referer decoded");
        equal("https://o.example", second.streams.get(0).extra.get("Origin"), "other pipe headers kept");
        PlaylistParser.Entry kids = r.channels.get(2);
        equal("Kids", kids.group, "single-quoted attribute");
        equal(null, kids.logo, "empty logo is no logo");
        equal("AttrAgent", kids.streams.get(0).ua, "http-user-agent attribute");
        equal("One (1080p) #2", r.channels.get(3).id, "same name, different tvg-id stays a separate channel");
        equal("Channel 5", r.channels.get(4).name, "a bare link gets a name");
        equal(Arrays.asList("g:General", "g:Music"), Arrays.asList(GuideActivity.groupCats("General;Music; ;Music")), "iptv-org style groups split into categories");
        equal(Arrays.asList(GuideActivity.OTHER), Arrays.asList(GuideActivity.groupCats("")), "no group counts as Other");
        equal(Arrays.asList(GuideActivity.OTHER, "g:News"), Arrays.asList(GuideActivity.groupCats("Undefined;News;other")), "Undefined and Other are one Other group");
        equal("OB", GuideActivity.monogram("Omroep Brabant"), "monogram from two words");
        equal("CA", GuideActivity.monogram("Cartoons"), "monogram from one word");
        equal("N3", GuideActivity.monogram("NPO 3 HD"), "monogram keeps digits");
        equal("L1 TV", GuideActivity.clean("L1 TV (720p) [Not 24/7]"), "playlist names lose iptv-org tags whatever their case");
        equal("NPO 1 HD", GuideActivity.clean("NPO 1 HD (720p) [Geo-blocked]"), "geo-blocked tag is dropped");

        // compact cache round trip
        java.io.StringWriter sw = new java.io.StringWriter();
        PlaylistParser.writeM3u(r, sw);
        PlaylistParser.Result back = PlaylistParser.parseM3u(reader(sw.toString()));
        equal(r.tvgUrl, back.tvgUrl, "cache keeps the guide link");
        equal(r.channels.size(), back.channels.size(), "cache keeps every channel");
        for (int i = 0; i < r.channels.size(); i++) {
            PlaylistParser.Entry a = r.channels.get(i), b = back.channels.get(i);
            equal(a.id, b.id, "cache keeps channel id " + i);
            equal(a.group, b.group, "cache keeps group " + i);
            equal(a.logo, b.logo, "cache keeps logo " + i);
            equal(PlaylistParser.guideKey(a), PlaylistParser.guideKey(b), "cache keeps guide key " + i);
            equal(a.streams.size(), b.streams.size(), "cache keeps links " + i);
            for (int k = 0; k < a.streams.size(); k++) {
                equal(a.streams.get(k).url, b.streams.get(k).url, "cache keeps link " + i + "/" + k);
                equal(a.streams.get(k).ua, b.streams.get(k).ua, "cache keeps user agent " + i + "/" + k);
                equal(a.streams.get(k).ref, b.streams.get(k).ref, "cache keeps referrer " + i + "/" + k);
                equal(a.streams.get(k).extra, b.streams.get(k).extra, "cache keeps headers " + i + "/" + k);
            }
        }

        // not a channel list
        truth(PlaylistParser.parseM3u(reader("<!DOCTYPE html><html><body>Login</body></html>")).notPlaylist, "an HTML page isn't a playlist");
        truth(PlaylistParser.parseM3u(reader("{\"user_info\":{}}")).notPlaylist, "JSON isn't a playlist");
        truth(PlaylistParser.parseM3u(reader("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\nlow.m3u8\n")).hlsStream, "an HLS master is a single stream");
        truth(PlaylistParser.parseM3u(reader("#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXTINF:6.0,\nseg1.ts\n")).hlsStream, "an HLS media playlist is a single stream");
        equal(0, PlaylistParser.parseM3u(reader("#EXTM3U\n")).channels.size(), "an empty list has no channels");
        java.util.Map<String, String> at = new java.util.HashMap<>();
        equal("Name, with comma", PlaylistParser.parseExtinf("#EXTINF:-1 tvg-name=\"A, B\",Name, with comma", at), "name keeps its own commas");
        equal("A, B", at.get("tvg-name"), "quoted value keeps its comma");
        truth(PlaylistParser.isVod("http://h:8080/series/u/p/1.mp4") && PlaylistParser.isVod("http://h:8080/movie/u/p/2.ts")
                && PlaylistParser.isVod("https://h/x/film.mkv?token=1"), "VOD links recognised");
        truth(!PlaylistParser.isVod("http://h:8080/live/u/p/1.ts") && !PlaylistParser.isVod("http://h:8080/u/p/123"), "live links aren't VOD");
        truth(!PlaylistParser.isVod("https://cdn.example/play/live_a.flv") && !PlaylistParser.isVod("https://h.example:4433/c7827.mp4"),
                "live HTTP-FLV and live MP4 channels aren't VOD");

        // stream probing: free lists always, your playlist only for HLS manifests (one-connection / one-time-token providers)
        truth(PlaylistParser.looksHls("https://cdn.example/one/master.m3u8?token=abc") && PlaylistParser.looksHls("http://h:8080/live/u/p/1.M3U8"),
                "HLS manifest links recognised");
        truth(!PlaylistParser.looksHls("http://h:8080/live/u/p/1.ts") && !PlaylistParser.looksHls("http://h:8080/u/p/123")
                && !PlaylistParser.looksHls("https://h/x.mp4?f=.m3u8") && !PlaylistParser.looksHls(null), "raw video and Xtream links aren't HLS");
        truth(GuideActivity.shouldProbe("nl", "http://h/x.ts"), "free-list links are still checked for variants");
        truth(!GuideActivity.shouldProbe(Playlist.CC, "http://h:8080/live/u/p/1.ts"), "playlist .ts links go straight to the player");
        truth(!GuideActivity.shouldProbe(Playlist.CC, "http://h:8080/u/p/123"), "playlist Xtream links go straight to the player");
        truth(GuideActivity.shouldProbe(Playlist.CC, "https://cdn.example/one/master.m3u8"), "playlist HLS links still get the sharpest variant");

        // gzip and size cap
        java.io.ByteArrayOutputStream gz = new java.io.ByteArrayOutputStream();
        try (java.util.zip.GZIPOutputStream z = new java.util.zip.GZIPOutputStream(gz)) { z.write(m3u.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
        java.io.InputStream un = PlaylistParser.maybeGunzip(new java.io.ByteArrayInputStream(gz.toByteArray()));
        equal(5, PlaylistParser.parseM3u(new java.io.BufferedReader(new java.io.InputStreamReader(un, java.nio.charset.StandardCharsets.UTF_8))).channels.size(), "gzipped playlist unwrapped");
        java.io.InputStream plain = PlaylistParser.maybeGunzip(new java.io.ByteArrayInputStream("#EXTM3U\n".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        equal('#', (char) plain.read(), "plain text passes through");
        boolean capped = false;
        try (java.io.InputStream cs = new PlaylistParser.Capped(new java.io.ByteArrayInputStream(new byte[100]), 10)) {
            byte[] buf = new byte[64];
            while (cs.read(buf, 0, buf.length) > 0) { /* drain */ }
        } catch (java.io.IOException e) { capped = "too large".equals(e.getMessage()); }
        truth(capped, "endless or huge downloads stop at the cap");

        // links
        equal("", PlaylistParser.normalizeUrl("  "), "blank link stays blank");
        equal("https://example.com/list.m3u", PlaylistParser.normalizeUrl("example.com/list.m3u"), "bare host gets https");
        equal("http://h.example:8080/get.php?u=a&p=b&type=m3u_plus", PlaylistParser.normalizeUrl(" http://h.example:8080/get.php?u=a&p=b&type=m3u_plus "), "http kept for IPTV providers");
        equal(null, PlaylistParser.normalizeUrl("ftp://h.example/x.m3u"), "other schemes refused");
        equal(null, PlaylistParser.normalizeUrl("javascript:alert(1)"), "script links refused");
        equal(null, PlaylistParser.normalizeUrl("http://h.example/a b.m3u"), "spaces refused");
        equal(null, PlaylistParser.normalizeUrl("http://h.example/a\r\nb.m3u"), "line breaks inside a link refused");
        equal(null, PlaylistParser.normalizeUrl("http://h.example/a\u00A0b.m3u"), "no-break space inside a link refused");
        equal("http://h.example/x.m3u", PlaylistParser.normalizeUrl("\u00A0http://h.example/x.m3u\u200B\r\n"), "pasted no-break and zero-width spaces trimmed");
        equal("http://192.168.1.10:34400/playlist.m3u", PlaylistParser.normalizeUrl("192.168.1.10:34400/playlist.m3u"), "a bare home-network address gets http");
        equal("http://10.0.0.5/x.m3u", PlaylistParser.normalizeUrl("10.0.0.5/x.m3u"), "10.x is a home network");
        equal("http://172.20.1.1/x.m3u", PlaylistParser.normalizeUrl("172.20.1.1/x.m3u"), "172.16-31.x is a home network");
        equal("https://172.40.1.1/x.m3u", PlaylistParser.normalizeUrl("172.40.1.1/x.m3u"), "172.40.x is not");
        equal("http://nas:8080/playlist.m3u", PlaylistParser.normalizeUrl("nas:8080/playlist.m3u"), "a one-word host with a port gets http");
        equal("http://tvheadend.local:9981/playlist", PlaylistParser.normalizeUrl("tvheadend.local:9981/playlist"), ".local gets http");
        equal("http://localhost/x.m3u", PlaylistParser.normalizeUrl("localhost/x.m3u"), "localhost gets http");
        equal(null, PlaylistParser.normalizeUrl("playlist"), "a single word isn't a link");
        equal(16, PlaylistParser.fingerprint("http://h/x?p=secret").length(), "fingerprint is short");
        truth(!PlaylistParser.fingerprint("http://h/x?p=secret").contains("secret"), "fingerprint doesn't contain the link");
        truth(!PlaylistParser.fingerprint("a").equals(PlaylistParser.fingerprint("b")), "fingerprints differ per link");

        // XMLTV times
        equal(java.time.OffsetDateTime.of(2026, 12, 7, 18, 30, 0, 0, java.time.ZoneOffset.ofHours(1)).toEpochSecond(),
                PlaylistParser.xmltvTime("20261207183000 +0100"), "XMLTV time with offset");
        equal(java.time.OffsetDateTime.of(2026, 12, 7, 18, 30, 0, 0, java.time.ZoneOffset.ofHours(-5)).toEpochSecond(),
                PlaylistParser.xmltvTime("202612071830 -05:00"), "XMLTV time without seconds, colon offset");
        equal(java.time.OffsetDateTime.of(2026, 2, 28, 23, 59, 59, 0, java.time.ZoneOffset.UTC).toEpochSecond(),
                PlaylistParser.xmltvTime("20260228235959"), "XMLTV time without zone is UTC");
        equal(-1L, PlaylistParser.xmltvTime("20261307000000 +0000"), "bad month refused");
        equal(-1L, PlaylistParser.xmltvTime("soon"), "garbage refused");
        equal("vrt1", PlaylistParser.normName("BE: VRT 1 HD (1080p)"), "name match ignores prefix, quality and tags");
        equal("een", PlaylistParser.normName("Één"), "name match ignores accents");

        // XMLTV streaming: id match (with @feed), name match, window, filled stop, other channels dropped
        long from = java.time.OffsetDateTime.of(2026, 12, 7, 18, 0, 0, 0, java.time.ZoneOffset.UTC).toEpochSecond();
        long to = from + 30 * 3600;
        StringBuilder longDesc = new StringBuilder();
        for (int i = 0; i < 50; i++) longDesc.append("long words ");
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<!DOCTYPE tv SYSTEM \"xmltv.dtd\">\n<tv>"
                + "<channel id=\"One.be\"><display-name>One</display-name></channel>"
                + "<channel id=\"one.dup\"><display-name>One</display-name></channel>"
                + "<channel id=\"cartoons.xx\"><display-name lang=\"en\">Cartoons HD</display-name></channel>"
                + "<channel id=\"unrelated\"><display-name>Nope</display-name></channel>"
                + "<programme start=\"20261207160000 +0000\" stop=\"20261207170000 +0000\" channel=\"One.be\"><title>Old</title></programme>"
                + "<programme start=\"20261207183000 +0100\" stop=\"20261207193000 +0100\" channel=\"One.be\"><title lang=\"en\">News at Six &amp; More</title>"
                + "<title lang=\"fr\">Infos</title><sub-title>Part 1</sub-title><desc><![CDATA[Today's <b>news</b>.]]></desc><category>News</category>"
                + "<icon src=\"https://img.example/n.jpg\"/></programme>"
                + "<programme start=\"20261207183000 +0000\" stop=\"20261207190000 +0000\" channel=\"One.be\"><title>Next</title><desc>" + longDesc + "</desc></programme>"
                + "<programme start=\"20261207183000 +0000\" stop=\"20261207184500 +0000\" channel=\"one.dup\"><title>Dup</title></programme>"
                + "<programme start=\"20261209010000 +0000\" stop=\"20261209020000 +0000\" channel=\"One.be\"><title>Too far</title></programme>"
                + "<programme start=\"20261207170000 +0000\" channel=\"cartoons.xx\"><title>Toons A</title></programme>"
                + "<programme start=\"20261207181500 +0000\" stop=\"20261207190000 +0000\" channel=\"cartoons.xx\"><title>Toons B</title></programme>"
                + "<programme start=\"20261207180000 +0000\" stop=\"20261207190000 +0000\" channel=\"unrelated\"><title>Nope</title></programme>"
                + "</tv>";
        java.util.Map<String, List<PlaylistParser.Prog>> g = PlaylistParser.parseXmltv(stax(xml), PlaylistParser.want(r.channels), from, to);
        List<PlaylistParser.Prog> ones = g.get(PlaylistParser.guideKey(one));
        truth(ones != null, "tvg-id with @feed matches the guide's plain id");
        equal(2, ones.size(), "ended, too-far and duplicate-feed programmes dropped");
        equal("News at Six & More", ones.get(0).t, "entities decoded, first title kept");
        equal(from - 1800, ones.get(0).s, "start converted from +0100");
        equal("Part 1", ones.get(0).sub, "sub-title kept");
        equal("Today's <b>news</b>.", ones.get(0).desc, "CDATA description kept");
        equal("News", ones.get(0).cat, "category kept");
        equal("https://img.example/n.jpg", ones.get(0).icon, "icon kept");
        equal("Next", ones.get(1).t, "next programme kept");
        equal(PlaylistParser.MAX_DESC, ones.get(1).desc.length(), "long description shortened");
        List<PlaylistParser.Prog> toons = g.get(PlaylistParser.guideKey(kids));
        truth(toons != null && toons.size() == 2, "channel without tvg-id matches on display name");
        equal(toons.get(1).s, toons.get(0).e, "missing stop time filled from the next programme");
        equal(2, g.size(), "channels outside the playlist are dropped");
        equal(null, g.get(PlaylistParser.guideKey(r.channels.get(3))), "a different tvg-id doesn't borrow a name match");

        // options before #EXTINF, unique ids, a space-separated guide list
        PlaylistParser.Result opt = PlaylistParser.parseM3u(reader("#EXTM3U url-tvg=\"https://a.example/1.xml https://b.example/2.xml\"\n"
                + "#EXTVLCOPT:http-user-agent=Before/1\n#EXTGRP:Early\n#EXTINF:-1,Opt First\nhttp://x.example/1.ts\n"
                + "#EXTINF:-1,Plain\nhttp://x.example/2.ts\n"
                + "#EXTINF:-1,A #2\nhttp://x.example/a2.ts\n#EXTINF:-1 tvg-id=\"a1\",A\nhttp://x.example/a.ts\n#EXTINF:-1 tvg-id=\"a2\",A\nhttp://x.example/b.ts\n"));
        equal("https://a.example/1.xml", opt.tvgUrl, "space-separated url-tvg gives the first guide link");
        equal("Before/1", opt.channels.get(0).streams.get(0).ua, "#EXTVLCOPT before #EXTINF still applies");
        equal("Early", opt.channels.get(0).group, "#EXTGRP before #EXTINF still applies");
        equal(null, opt.channels.get(1).streams.get(0).ua, "early options don't leak into the next entry");
        equal("", opt.channels.get(1).group, "early group doesn't leak into the next entry");
        java.util.Set<String> optIds = new java.util.HashSet<>();
        for (PlaylistParser.Entry e : opt.channels) optIds.add(e.id.toLowerCase(java.util.Locale.ROOT));
        equal(opt.channels.size(), optIds.size(), "channel ids stay unique next to a channel called \"A #2\"");
        equal("A #3", opt.channels.get(4).id, "the second A skips the taken \"A #2\"");

        // one guide id fills both feeds; a missing stop ends at the next later start; a cut-off guide is flagged
        PlaylistParser.Result feeds = PlaylistParser.parseM3u(reader("#EXTM3U\n#EXTINF:-1 tvg-id=\"One.be@HD\",One HD\nhttp://x.example/hd.ts\n"
                + "#EXTINF:-1 tvg-id=\"One.be@SD\",One SD\nhttp://x.example/sd.ts\n"));
        String fx = "<tv><channel id=\"One.be\"><display-name>One</display-name></channel>"
                + "<programme start=\"20261207180000 +0000\" channel=\"One.be\"><title>A</title></programme>"
                + "<programme start=\"20261207180000 +0000\" stop=\"20261207190000 +0000\" channel=\"One.be\"><title>A again</title></programme>"
                + "<programme start=\"20261207183000 +0000\" stop=\"20261207190000 +0000\" channel=\"One.be\"><title>B</title></programme>"
                + "</tv>";
        String[] cut = {null};
        java.util.Map<String, List<PlaylistParser.Prog>> fg = PlaylistParser.parseXmltv(stax(fx), PlaylistParser.want(feeds.channels), from, to, cut);
        List<PlaylistParser.Prog> hd = fg.get(PlaylistParser.guideKey(feeds.channels.get(0))), sd = fg.get(PlaylistParser.guideKey(feeds.channels.get(1)));
        truth(hd != null && sd != null, "a guide's plain id fills both @HD and @SD channels");
        equal(2, hd.size(), "same-start duplicate dropped, the later programme kept");
        equal(from + 1800, hd.get(0).e, "missing stop ends at the next programme that starts later");
        equal("B", hd.get(1).t, "the overlap rule keeps the real next programme");
        truth(cut[0] == null, "a complete guide isn't flagged as cut off");
        String broken = fx.substring(0, fx.indexOf("<programme start=\"20261207183000"));
        broken += "<programme start=\"20261207183000 +0000\" stop=\"20261207190000 +0000\" channel=\"One.be\"><title>B</ti";
        java.util.Map<String, List<PlaylistParser.Prog>> bg = PlaylistParser.parseXmltv(stax(broken), PlaylistParser.want(feeds.channels), from, to, cut);
        equal("cut", cut[0], "a guide that breaks off is flagged");
        truth(bg.get(PlaylistParser.guideKey(feeds.channels.get(0))) != null, "what was read before the break is kept");
        equal(40000, PlaylistParser.MAX_PROGS, "programme cap sized for the TV's memory");

        // TLS errors: a dropped connection may pass, a certificate or plain-HTTP server won't
        truth(Playlist.dropped(new javax.net.ssl.SSLException("Read error: ssl=0x7: I/O error during system call, Connection reset by peer")),
                "a reset mid-download is temporary");
        truth(Playlist.dropped(new javax.net.ssl.SSLHandshakeException("Connection closed by peer")), "a hang-up in the handshake is temporary");
        truth(!Playlist.dropped(new javax.net.ssl.SSLHandshakeException("SSL handshake aborted: ssl=0x7: Failure in SSL library, usually a protocol error\n"
                + "error:100000f7:SSL routines:OPENSSL_internal:WRONG_VERSION_NUMBER")), "https to a plain-HTTP server is permanent");
        javax.net.ssl.SSLHandshakeException certBad = new javax.net.ssl.SSLHandshakeException("Trust anchor for certification path not found.");
        certBad.initCause(new java.security.cert.CertificateException("untrusted"));
        truth(!Playlist.dropped(certBad), "a certificate problem is permanent");

        // guide cache round trip, now-only reading and expiry
        java.io.StringWriter gw = new java.io.StringWriter();
        PlaylistParser.writeGuide(g, gw);
        java.util.Map<String, List<PlaylistParser.Prog>> gb = PlaylistParser.readGuide(reader(gw.toString()), from, false);
        equal(2, gb.size(), "guide cache keeps channels");
        equal(ones.get(0).t, gb.get(PlaylistParser.guideKey(one)).get(0).t, "guide cache keeps titles");
        equal(ones.get(0).desc, gb.get(PlaylistParser.guideKey(one)).get(0).desc, "guide cache keeps descriptions");
        equal(ones.get(1).e, gb.get(PlaylistParser.guideKey(one)).get(1).e, "guide cache keeps times");
        equal(1, PlaylistParser.readGuide(reader(gw.toString()), ones.get(0).e, false).get(PlaylistParser.guideKey(one)).size(), "ended programmes drop out of the cache");
        PlaylistParser.Prog tab = new PlaylistParser.Prog();
        tab.s = 1; tab.e = to; tab.t = "A\tB\nC";
        java.util.Map<String, List<PlaylistParser.Prog>> tg = new java.util.HashMap<>();
        tg.put("i:x", new ArrayList<>(Arrays.asList(tab, tab, tab)));
        java.io.StringWriter tw = new java.io.StringWriter();
        PlaylistParser.writeGuide(tg, tw);
        java.util.Map<String, List<PlaylistParser.Prog>> tb = PlaylistParser.readGuide(reader(tw.toString()), 0, true);
        equal("A B C", tb.get("i:x").get(0).t, "tabs and newlines can't break the cache");
        equal(2, tb.get("i:x").size(), "home screen reads only now and next");
        equal(0, PlaylistParser.readGuide(reader("not a guide\n"), 0, false).size(), "foreign file ignored");
    }

    private static java.io.BufferedReader reader(String s) {
        return new java.io.BufferedReader(new java.io.StringReader(s));
    }

    /** The JDK's StAX parser behind the XmlPullParser interface, standing in for Android's parser on the host. */
    private static org.xmlpull.v1.XmlPullParser stax(String xml) throws Exception {
        javax.xml.stream.XMLInputFactory f = javax.xml.stream.XMLInputFactory.newInstance();
        f.setProperty(javax.xml.stream.XMLInputFactory.SUPPORT_DTD, false);
        f.setProperty(javax.xml.stream.XMLInputFactory.IS_COALESCING, true);
        final javax.xml.stream.XMLStreamReader x = f.createXMLStreamReader(new java.io.StringReader(xml));
        final int[] ev = {org.xmlpull.v1.XmlPullParser.START_DOCUMENT};
        return (org.xmlpull.v1.XmlPullParser) java.lang.reflect.Proxy.newProxyInstance(RefreshRegression.class.getClassLoader(),
                new Class<?>[] {org.xmlpull.v1.XmlPullParser.class}, (proxy, m, args) -> {
                    switch (m.getName()) {
                        case "getEventType": return ev[0];
                        case "getName": return x.getLocalName();
                        case "getText": return x.getText();
                        case "getAttributeValue": return x.getAttributeValue(null, (String) args[1]);
                        case "next":
                            while (true) {
                                if (!x.hasNext()) return ev[0] = org.xmlpull.v1.XmlPullParser.END_DOCUMENT;
                                switch (x.next()) {
                                    case javax.xml.stream.XMLStreamConstants.START_ELEMENT: return ev[0] = org.xmlpull.v1.XmlPullParser.START_TAG;
                                    case javax.xml.stream.XMLStreamConstants.END_ELEMENT: return ev[0] = org.xmlpull.v1.XmlPullParser.END_TAG;
                                    case javax.xml.stream.XMLStreamConstants.CHARACTERS:
                                    case javax.xml.stream.XMLStreamConstants.CDATA:
                                    case javax.xml.stream.XMLStreamConstants.SPACE: return ev[0] = org.xmlpull.v1.XmlPullParser.TEXT;
                                    case javax.xml.stream.XMLStreamConstants.END_DOCUMENT: return ev[0] = org.xmlpull.v1.XmlPullParser.END_DOCUMENT;
                                    default: break;
                                }
                            }
                        default: throw new UnsupportedOperationException(m.getName());
                    }
                });
    }

    private static ForYou.Cand fyCand(String type, long id, String title, String orig, double vote, int votes, String date, int[] genres) {
        ForYou.Cand c = new ForYou.Cand(type, id);
        c.title = title;
        c.origTitle = orig;
        c.poster = "https://image.tmdb.org/t/p/original/test.jpg";
        c.thumb = "https://image.tmdb.org/t/p/w780/test.jpg";
        c.vote = vote;
        c.voteCount = votes;
        c.date = date;
        c.year = date.substring(0, 4);
        c.genres = genres;
        return c;
    }

    private static void selected(HomeActivity home, Nuvio.Item expected, String message) throws Exception {
        List<?> items = (List<?>) get(home, "trend");
        Nuvio.Item actual = (Nuvio.Item) items.get((Integer) get(home, "trendIdx"));
        equal(HomeActivity.trendKey(expected), HomeActivity.trendKey(actual), message);
    }

    private static Object get(HomeActivity home, String name) throws Exception {
        Field field = HomeActivity.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(home);
    }

    private static void set(HomeActivity home, String name, Object value) throws Exception {
        Field field = HomeActivity.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(home, value);
    }

    private static void invoke(HomeActivity home, String name) throws Exception {
        Method method = HomeActivity.class.getDeclaredMethod(name);
        method.setAccessible(true);
        method.invoke(home);
    }

    private static void truth(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }

    private static void equal(Object expected, Object actual, String message) {
        checks++;
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(message + ": expected " + expected + ", got " + actual);
        }
    }
}
