package com.vesper.home;

import android.view.KeyEvent;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashSet;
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
        Tr.use(HostText.read("launcher/res/values/strings.xml")); // the English the TV would show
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
        v160Checks();
        v161Checks();
        v170Checks();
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
        equal(Tr.s(R.string.restore_needs_adb), SettingsActivity.restoreGoogleHome(old, pkg, cls),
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
        // 1.5.1 kept 1.5.0's notes (its WhatsNew.RELEASE was "1.5.0"); 1.6.0 has its own, which 1.5.x TVs see once
        equal(WhatsNew.NOTHING, WhatsNew.decide("1.5.0", "1.5.0", true), "1.5.0 → 1.5.1: no What's new card");
        equal(WhatsNew.SHOW, WhatsNew.decide(null, "1.5.0", true), "1.4 → 1.5.1: 1.5.0's card, once");
        // 1.8.1 kept 1.8.0's; 1.8.2 has its own, once, so people learn the shelves can be all together again (Kristof)
        equal("1.8.2", WhatsNew.RELEASE, "1.8.2 has its own notes (1.8.0's were the release before)");
        equal(WhatsNew.SHOW, WhatsNew.decide("1.8.0", WhatsNew.RELEASE, true), "1.8.0 or 1.8.1 → 1.8.2: 1.8.2's card, once");
        equal(WhatsNew.SHOW, WhatsNew.decide("1.7.0", WhatsNew.RELEASE, true), "1.7.x → 1.8.2: 1.8.2's card, once");
        equal(WhatsNew.NOTHING, WhatsNew.decide("1.8.2", WhatsNew.RELEASE, true), "seen once: not again");
        equal(WhatsNew.MARK_SEEN, WhatsNew.decide(null, WhatsNew.RELEASE, false), "a first install of 1.8.2: no card");
        equal(1, WhatsNew.ITEMS.length, "1.8.2: one highlight");
        equal("Prefer every shelf at once, as before? Turn off One shelf at a time in Settings \u203a Home & ambient.",
                Tr.en(WhatsNew.ITEMS[0].text), "it says where the switch is");
        truth(Tr.en(WhatsNew.ITEMS[0].text).contains(Tr.en(R.string.set_layout_one_shelf)), "the switch by the name Settings gives it");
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
        truth(Tr.s(R.string.cw_policy).contains("administrator") && !Tr.s(R.string.cw_policy).contains("App info")
                && Tr.s(R.string.cw_policy).length() < 140, "the policy text says who decides, short enough for a toast");
        truth(Tr.s(R.string.cw_app_info).contains("App info") && Tr.s(R.string.cw_app_info).contains("Permissions"),
                "the App info text says where to go");
        truth(Tr.s(R.string.cw_not_here).length() < 140 && Tr.s(R.string.cw_app_info).length() < 180,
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
                {"ambient_min", "i"}, {"poster_labels", "i"}, {"edge", "i"}, {"ui_size", "i"}, {"finish", "i"}, {"apps_order", "s"},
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
            setForShipCheck(settings, "accent", 0xFFFF6B6B); // the artwork's colour when Settings took it
            Method fill = SettingsActivity.class.getDeclaredMethod("switchFill");
            fill.setAccessible(true);
            V.themeAccent = 0xFF8FD3FF;
            V.artAccent = 0xFFFF6B6B;
            prefs.edit().putBoolean("art_colours", true).commit();
            equal(0xFFFF6B6B, fill.invoke(settings), "switch uses the artwork's colour");
            V.artAccent = 0xFF5EF0C2;
            equal(0xFFFF6B6B, fill.invoke(settings), "Home's next picture doesn't recolour the switches alone (Shield, 1.8.0-beta.8)");
            setForShipCheck(settings, "accent", 0xFF5EF0C2);
            equal(0xFF5EF0C2, fill.invoke(settings), "switches follow once all of Settings does");
            V.artAccent = null;
            setForShipCheck(settings, "accent", 0xFF8FD3FF);
            equal(V.vivid(0xFF8FD3FF), fill.invoke(settings), "with the theme's colour the switches have it too (made clear)");
            String look = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("launcher/src/com/vesper/home/SettingsActivity.java")), "UTF-8");
            truth(look.contains("if (\"art_colours\".equals(key)) takeAccent();"), "Colours from artwork recolours all of Settings at once");
            truth(look.contains("V.artAccent = null;\n        takeAccent();"), "so does another theme");
            truth(ordered(cut(look, "private void takeAccent() {", "\n    }\n"), "if (!prefs.getBoolean(\"art_colours\", true)) V.artAccent = null;", "accent = V.cinemaAccent();",
                    "sh.setTextColor(accent)", "brandMark.setColor(accent)", "updateRailSelectionStyle();", "refreshAll();"), "switched off, the film's colour is gone even without Home; then everything follows");
            V.themeAccent = 0xFFB9BEC7;
            setForShipCheck(settings, "accent", 0xFFB9BEC7);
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
        final List<Boolean> found = new ArrayList<>();
        HomeActivity.BackdropSource<String> missing = new HomeActivity.BackdropSource<String>() {
            public void load(String url, boolean download, java.util.function.Consumer<String> done) {
                events.add("load:" + url + (download ? "" : ":disk"));
                done.accept("wide".equals(url) ? null : "poster");
            }
            public void show(String picture) { events.add("show:" + picture); }
        };
        HomeActivity.backdropPictures("wide", "poster", true, missing, found::add);
        equal(Arrays.asList(false), found, "a missing optional backdrop keeps the poster");
        equal(Arrays.asList("load:wide", "load:poster", "show:poster"), events, "the backdrop is tried first; the poster only when there is none (no blocky flash)");
        events.clear();
        found.clear();
        HomeActivity.backdropPictures("wide", "poster", true, new HomeActivity.BackdropSource<String>() {
            public void load(String url, boolean download, java.util.function.Consumer<String> done) { events.add("load:" + url); done.accept(url); }
            public void show(String picture) { events.add("show:" + picture); }
        }, found::add);
        equal(Arrays.asList(true), found, "a backdrop that loads is found");
        equal(Arrays.asList("load:wide", "show:wide"), events, "a backdrop fetched now replaces nothing: the poster is never shown first");
        HomeActivity.BackdropFailures failures = new HomeActivity.BackdropFailures();
        failures.record("wide", 100, false);
        events.clear();
        truth(!failures.retry("wide", 101), "a failed optional backdrop is not retried on every visit");
        HomeActivity.backdropPictures("wide", "poster", failures.retry("wide", 101), missing, ok -> {});
        equal(Arrays.asList("load:wide:disk", "load:poster", "show:poster"), events,
                "negative cache keeps the backdrop off the network (only a copy already on the TV) and keeps the poster");
        truth(failures.retry("wide", 100 + HomeActivity.BackdropFailures.RETRY_MS), "the optional backdrop retries after five minutes");
        failures.record("wide", 200, true);
        truth(failures.retry("wide", 201), "a successful backdrop clears its failure");
        for (int i = 0; i < 80; i++) failures.record("wide" + i, 300, false);
        equal(48, failures.size(), "optional backdrop failures remain bounded");
        events.clear();
        HomeActivity.backdropPictures("wide", "poster", false, new HomeActivity.BackdropSource<String>() {
            public void load(String url, boolean download, java.util.function.Consumer<String> done) {
                events.add("load:" + url + (download ? "" : ":disk"));
                done.accept("wide");
            }
            public void show(String picture) { events.add("show:" + picture); }
        }, ok -> {});
        equal(Arrays.asList("load:wide:disk", "show:wide"), events, "an already cached backdrop does not flash the poster");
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
        equal(Tr.s(R.string.restore_failed), SettingsActivity.restoreGoogleHome(stuck, pkg, cls),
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
        equal(Tr.s(R.string.restore_failed), SettingsActivity.restoreGoogleHome(refused, pkg, cls),
                "everything on, but Home still opens Vesper: refused");

        // Home falls to Android's chooser (no default): not a working Home for an uninstall
        RestoreTv chooserTv = new RestoreTv(gtvHome, null, svc);
        chooserTv.pkgsOn.addAll(Arrays.asList(gtv, pkg));
        chooserTv.screensOn.addAll(Arrays.asList(gtvHome, vesper));
        chooserTv.homeLocked = true;
        equal(chooser, chooserTv.defaultHome(), "set-up: Home opens Android's chooser");
        equal(Tr.s(R.string.restore_failed), SettingsActivity.restoreGoogleHome(chooserTv, pkg, cls), "the chooser doesn't count: refused");

        // neither Google home screen: nothing is run, nothing changes, and it says why
        RestoreTv neither = new RestoreTv(null, vesper, other + ":" + svc);
        neither.pkgsOn.add(pkg);
        neither.screensOn.add(vesper);
        equal(Tr.s(R.string.restore_no_google), SettingsActivity.restoreGoogleHome(neither, pkg, cls), "no Google home screen: refused, with why");
        truth(neither.ran.isEmpty() && (other + ":" + svc).equals(neither.a11y), "and no command was sent");

        // local ADB off: refused unless Google's home screen is already the Home
        RestoreTv noAdb = new RestoreTv(tvlHome, vesper, svc);
        noAdb.pkgsOn.addAll(Arrays.asList(tvl, pkg));
        noAdb.screensOn.addAll(Arrays.asList(tvlHome, vesper));
        noAdb.adb = false;
        equal(Tr.s(R.string.restore_needs_adb), SettingsActivity.restoreGoogleHome(noAdb, pkg, cls), "no local ADB: asks for Network debugging");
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
            String title = Tr.en(it.title), text = Tr.en(it.text);
            truth(!title.isEmpty() && title.length() <= WhatsNew.MAX_TITLE, "a short title: " + title);
            truth(!text.isEmpty() && text.length() <= WhatsNew.MAX_TEXT, "two or three lines at most: " + title + " (" + text.length() + ")");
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
        equal(0.75f, HomeActivity.HeroFit.scale(160, 160, -40), "the box itself passes the clock (the dock's shelves at Large): smaller by as much");
        equal(0f, HomeActivity.HeroFit.scale(40, 40, -60), "and never below nothing");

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
        String noApp = Tr.s(R.string.st_no_trailer_app);
        truth(!noApp.isEmpty() && noApp.length() < 60, "a short message when no app can");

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

        // Cinema Dock: room for 10 apps (1.7.0; 8 before); a dock you never changed still starts with 6
        List<String> installed = Arrays.asList("a", "b", "c", "d", "e", "f", "g", "h", "i", "j", "k", "l");
        equal(10, Apps.DOCK_MAX, "the dock holds up to 10 apps");
        equal(Arrays.asList("a", "b", "c", "d", "e", "f", "g", "h", "i", "j"),
                Apps.dockPkgs("a,b,c,d,e,f,g,h,i,j,k,l", null, installed, null), "10 of your apps, in your order; the 11th waits");
        equal(Arrays.asList("j", "i", "h", "g", "f", "e"),
                Apps.dockPkgs(null, null, installed, Arrays.asList("j", "i", "h", "g", "f", "e", "d", "c")),
                "a never-changed dock starts with 6 most-used apps, as before");
        equal(10, Apps.dockPkgs(null, Arrays.asList("a", "b", "c", "d", "e", "f", "g", "h", "i", "j", "k"), installed, null).size(),
                "older pins fill the dock up to 10");
        equal(Arrays.asList("a", "b", "c", "d", "e", "f", "g", "h"),
                Apps.dockPkgs("a,b,c,d,e,f,g,h", null, installed, null), "an 8-app dock from 1.6 stays as it was");
    }

    /** 1.5.0 review (round 3): fixes for the findings a third review traced in the code. */
    /** The fixes from the 1.5.0-beta.4 QA ride on the Shield. */
    private static void v150QaFixChecks() {
        // a player stuck on its way out holds the guide's video surface: the link gets a second try, once
        // (1.7.0: after waiting for that player, see v170FreeTestFixChecks)
        truth(LiveVideo.Surfaces.retry(1, false), "a player still letting go: try the link again");
        truth(!LiveVideo.Surfaces.retry(0, false), "no player letting go: a real error, no second try");
        truth(!LiveVideo.Surfaces.retry(2, true), "this link already had its second try: no third");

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
        String both = "Removes its link from this TV: its channels leave Live TV and its lists leave Home.";
        equal(both, Addons.removeText(m), "channels and lists: both leave");
        equal("Removes its link from this TV: its channels leave Live TV.", Addons.removeText(tvOnly), "a TV add-on: only channels");
        Stremio.Manifest listsOnly = new Stremio.Manifest();
        listsOnly.catalogs.add(cat("movie", false, false));
        listsOnly.catalogs.add(cat("tv", false, true)); // a channel search it can't use: no channels in Live TV
        equal("Removes its link from this TV: its lists leave Home.", Addons.removeText(listsOnly), "a list add-on: no channels mentioned");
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
                api + "discover/movie?api_key=KEY" + lp + "&region=US&with_release_type=4&release_date.gte=2026-10-24"
                        + "&release_date.lte=" + to + "&sort_by=popularity.desc&vote_count.gte=25&without_genres=99",
                api + "discover/tv?api_key=KEY" + lp + "&first_air_date.gte=" + from
                        + "&first_air_date.lte=" + to + "&sort_by=popularity.desc&vote_count.gte=25" + skip,
                api + "movie/popular?api_key=KEY" + lp + "&region=US",
                api + "discover/tv?api_key=KEY" + lp + "&air_date.gte=" + aired
                        + "&sort_by=popularity.desc&vote_count.gte=200" + skip,
                null, null};
        equal(Arrays.asList(legacy), Arrays.asList(us), "US spotlight keeps the 1.3.3 TMDB lists, new films now New at home (1.6.0)");
        equal(api + "discover/movie?api_key=KEY" + lp + "&region=US&primary_release_date.gte=" + from
                        + "&primary_release_date.lte=" + to + "&sort_by=popularity.desc&vote_count.gte=25&without_genres=99",
                Streaming.Spot.newFallback(api, "KEY", "en-US", "US", from, to), "US fallback is the 1.3.3 new-films list");

        String[] in = Streaming.Spot.urls(api, "KEY", "en-US", "IN", 0, from, to, aired, localFrom);
        equal(us[0], in[0], "trending stays worldwide: TMDB has no per-country trending");
        equal(us[2], in[2], "trending today stays worldwide");
        truth(in[3].contains("&region=IN&with_release_type=4&release_date.gte=2026-10-24") && in[3].contains("&release_date.lte=" + to)
                && in[3].contains("&vote_count.gte=10") && !in[3].contains("primary_release_date"),
                "new films are India's digital releases of the last 45 days (1.6.0 New at home)");
        String inFallback = Streaming.Spot.newFallback(api, "KEY", "en-US", "IN", from, to);
        truth(inFallback.contains("&region=IN&release_date.gte=" + from) && inFallback.contains("&release_date.lte=" + to)
                && inFallback.contains("&with_release_type=2%7C3%7C4") && !inFallback.contains("primary_release_date"),
                "the fallback keeps India's own release dates (cinemas or online)");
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
    private static void v133Checks() throws Exception {
        // PhoneSetup HTML escaping (single-quoted attributes)
        equal("O&#39;Fallon", PhoneSetup.escHtml("O'Fallon"), "escHtml escapes apostrophes for single-quoted HTML attributes");
        equal("St. John&#39;s &amp; &quot;Test&quot;", PhoneSetup.escHtml("St. John's & \"Test\""), "escHtml escapes all special HTML chars");

        // PhoneSetup Live TV URL normalization strips /manifest.json like ConfigReceiver
        equal("https://my-worker.workers.dev/abc123", PhoneSetup.normalizeLiveTvUrl("https://my-worker.workers.dev/abc123/manifest.json"),
                "normalizeLiveTvUrl strips trailing /manifest.json");
        equal("https://my-worker.workers.dev/abc123", PhoneSetup.normalizeLiveTvUrl("my-worker.workers.dev/abc123/manifest.json/"),
                "normalizeLiveTvUrl strips trailing slash and /manifest.json on bare host");

        // 1.7.2 (GitHub #9): from Android 13 on an APK file locks the Home button service at every update, a session doesn't
        for (int sdk = 26; sdk <= 40; sdk++) {
            equal(sdk >= 33, Updater.Meta.useSession(sdk, true), "Home button on: an install session from Android 13 on: " + sdk);
            equal(false, Updater.Meta.useSession(sdk, false), "Home button off: nothing to lose, the old way with its Open button: " + sdk);
        }
        equal(Updater.Meta.ASK, Updater.Meta.sessionAnswer(-1), "Android's own question comes up");
        equal(Updater.Meta.NOTHING, Updater.Meta.sessionAnswer(0), "installed: nothing to say");
        equal(Updater.Meta.NOTHING, Updater.Meta.sessionAnswer(3), "Cancel: nothing to say");
        for (int st : new int[] {1, 2, 4, 5, 6, 7, 8, 99, -2}) {
            equal(Updater.Meta.SAY_FAILED, Updater.Meta.sessionAnswer(st), "a failed update is never silent: " + st);
        }
        String upd = readSource("Updater.java");
        String viaSession = cut(upd, "private static void installSession(", "private static BroadcastReceiver sessionReceiver(");
        truth(viaSession.contains("U.MAIN.post(() -> { if (!openApk(act)) sayFailed(app); });"), "no session: the old way, or a message");
        truth(ordered(viaSession, "app.registerReceiver(rx,", "s.commit("), "listening before Android can answer");
        truth(ordered(viaSession, "pi.getMySessions()", "pi.createSession("), "an unanswered update makes way for this one");
        truth(cut(upd, "private static BroadcastReceiver sessionReceiver(", "private static void abandon(").contains("ask.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)"),
                "each try gets its own question, not the one left open by the try before");
        truth(upd.contains("U.IO.execute(() -> oneAtATime(() -> installSession(act, f)));"), "updates started close together take turns");
        equal(2, upd.split("installSession\\(").length - 1, "and nothing starts a session around that");
        // The first is still writing its session when the second one starts (Codex, 1.7.2)
        List<String> turns = java.util.Collections.synchronizedList(new ArrayList<>());
        java.util.concurrent.CountDownLatch writing = new java.util.concurrent.CountDownLatch(1), written = new java.util.concurrent.CountDownLatch(1);
        Thread one = new Thread(() -> Updater.oneAtATime(() -> {
            turns.add("1 starts"); writing.countDown(); await(written); turns.add("1 done"); }), "update-1");
        Thread two = new Thread(() -> Updater.oneAtATime(() -> turns.add("2 starts")), "update-2");
        one.start(); await(writing);
        two.start(); two.join(200);
        equal("[1 starts]", turns.toString(), "the second update waits while the first is being written");
        long[] ticket = {0};
        Thread screen = new Thread(() -> ticket[0] = Updater.issueInstallTicket(), "screen");
        screen.start(); screen.join(2000);
        truth(ticket[0] != 0, "and the screen never waits for that");
        written.countDown(); one.join(2000); two.join(2000);
        equal("[1 starts, 1 done, 2 starts]", turns.toString(), "then the second one takes over");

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
        item.watchedPick = true;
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
                "1.5.0: seven of your apps all stay (the dock holds up to 10)");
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

        // Two-panel Settings category model (updated in 1.8.0 to 6 rail pages + top Profiles card)
        List<SettingsActivity.Cat> catsDone = SettingsActivity.categories(false);
        List<SettingsActivity.Cat> catsSetup = SettingsActivity.categories(true);
        equal(6, catsDone.size(), "completed setup shows 6 left-rail categories");
        equal(7, catsSetup.size(), "incomplete setup prepends Setup checklist category");
        equal("setup", catsSetup.get(0).id, "Setup checklist leads rail when setup incomplete");
        equal("look", catsDone.get(0).id, "Look & feel leads rail once setup is complete");
        equal("backup", catsDone.get(catsDone.size() - 1).id, "Backup & updates sits at bottom of rail");
        equal("profiles", SettingsActivity.findCategory("profiles").id, "Profiles stays a category via the rail's top card");
        equal("setup", SettingsActivity.initialCategory(true, null, 4, null), "explicit checklist extra opens setup");
        equal("setup", SettingsActivity.initialCategory(false, null, 2, null), "incomplete setup opens setup");
        equal("profiles", SettingsActivity.initialCategory(false, "profiles", 4, null), "profiles extra opens profiles");
        equal("profiles", SettingsActivity.initialCategory(false, "add_profile", 4, null), "add_profile extra opens profiles");
        equal("setup", SettingsActivity.initialCategory(false, null, 0, null), "a brand-new TV opens the checklist");
        // 1.5.0: Settings opens where it was left; the first time on Home & ambient, not the theme picker
        equal("layout", SettingsActivity.initialCategory(false, null, 4, null), "the first time Settings opens on Home & ambient");
        equal("layout", SettingsActivity.initialCategory(false, null, 3, null), "one setup step left doesn't open the checklist every time");
        boolean firstIsCategory = false;
        for (SettingsActivity.Cat c : catsDone) if (c.id.equals(SettingsActivity.FIRST_PAGE)) firstIsCategory = true;
        truth(firstIsCategory && !SettingsActivity.isPeekCategory(SettingsActivity.FIRST_PAGE), "the first page is a rail category, not the theme peek");
        for (SettingsActivity.Cat c : catsDone) {
            equal(c.id, SettingsActivity.initialCategory(false, null, 4, c.id), "Settings opens again where it was left: " + c.id);
        }
        equal("profiles", SettingsActivity.initialCategory(false, null, 4, "profiles"), "left on Profiles opens there again");
        equal("sources", SettingsActivity.initialCategory(false, null, 4, "livetv"), "old Live TV saved page maps to Apps & Live TV");
        equal("look", SettingsActivity.initialCategory(false, null, 4, "look"), "left on Look & feel opens there again");
        equal("setup", SettingsActivity.initialCategory(false, null, 3, "setup"), "left on an unfinished checklist opens it again");
        equal("layout", SettingsActivity.initialCategory(false, null, 4, "setup"), "a finished checklist (gone from the rail) isn't opened again");
        equal("layout", SettingsActivity.initialCategory(false, null, 4, "kids"), "a category that's gone opens the first page");
        equal("layout", SettingsActivity.initialCategory(false, null, 4, ""), "an empty saved page opens the first page");
        equal("setup", SettingsActivity.initialCategory(true, null, 4, "sources"), "the checklist extra wins over where it was left");
        equal("profiles", SettingsActivity.initialCategory(false, "add_profile", 4, "sources"), "adding a profile wins over where it was left");
        equal("setup", SettingsActivity.initialCategory(false, null, 1, "sources"), "an unfinished new TV still opens the checklist");
        truth(Backup.Policy.isTransientKey(SettingsActivity.P_LAST_PAGE), "where Settings was left isn't in a backup");
        truth(SettingsActivity.isPeekCategory("look"), "Look & feel enables Live Theme Peek");
        truth(!SettingsActivity.isPeekCategory("device"), "non-Look categories keep centered glass sheet");
        // 1.8.0 pure helpers for per-row scope, hidden count and Remote buttons summary
        truth(SettingsActivity.isPersonalRow("look.backdrop") && SettingsActivity.isPersonalRow("spotlight.language")
                && SettingsActivity.isPersonalRow("spotlight.shelf_lists"), "personal rows carry the profile pill");
        truth(!SettingsActivity.isPersonalRow("look.wallpapers") && !SettingsActivity.isPersonalRow("layout.region")
                && !SettingsActivity.isPersonalRow("sources.addons"), "shared rows never carry the personal pill");
        equal(0, SettingsActivity.totalHidden(0, 0, 0, 0), "no hidden items");
        equal(6, SettingsActivity.totalHidden(1, 2, 3, 0), "hidden items summed across all four groups");
        equal(2, SettingsActivity.totalHidden(-1, 2, 0, 0), "negative counts clamped at zero");
        equal("None \u203a", SettingsActivity.remoteSummary(0, false, false), "remote summary with no mapped buttons");
        truth(SettingsActivity.remoteSummary(0, true, true).contains("Netflix off"), "Shield shows Netflix off when quieted");
        truth(!SettingsActivity.remoteSummary(1, false, true).contains("Netflix off"), "non-Shield omits Netflix off");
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

    // ------------------------------------------------------------------ 1.6.0

    // ================================================================== 1.7.0

    private static void v170Checks() throws Exception {
        v170AmbientChecks();
        v170RemapChecks();
        v170LangChecks();
        v170FireTvChecks();
    }

    // ------------------------------------------------------------------ 1.7.0: what a Fire TV can't do, said plainly

    /**
     * Seen on a Fire TV Stick 4K (Fire OS 8, 13 Dec): its ADB debugging answers a computer but never the TV itself, so
     * every local ADB tweak ended in "Network debugging needed" with Android TV's steps, for a switch that was already
     * on; and with Amazon's Ambient Experience there, Android's screensaver setting is ignored, Vesper's included.
     */
    private static void v170FireTvChecks() throws Exception {
        truth(SettingsActivity.isFireTv("Amazon", false) && SettingsActivity.isFireTv("AMAZON", false), "a Fire TV: Amazon as the maker, any case");
        truth(SettingsActivity.isFireTv("unknown", true), "or the feature Fire TVs declare");
        truth(!SettingsActivity.isFireTv("NVIDIA", false) && !SettingsActivity.isFireTv("Google", false) && !SettingsActivity.isFireTv(null, false),
                "the Shield, a Chromecast, no maker: not a Fire TV");

        // what a local ADB run that got no answer says
        for (boolean fire : new boolean[] {false, true}) {
            for (boolean on : new boolean[] {false, true}) {
                equal(SettingsActivity.ADB_ALLOW, SettingsActivity.adbFailure("waiting", fire, on), "Android's prompt is on screen: allow it, on any TV");
            }
        }
        equal(SettingsActivity.ADB_FIRE_TV, SettingsActivity.adbFailure("off", true, true),
                "a Fire TV with ADB debugging on and still no answer: Vesper can't do it there, said plainly");
        equal(SettingsActivity.ADB_HOW_TO, SettingsActivity.adbFailure("off", true, false), "a Fire TV with it off: how to switch it on");
        equal(SettingsActivity.ADB_HOW_TO, SettingsActivity.adbFailure("off", false, true), "any other TV: the steps, as before");
        equal(SettingsActivity.ADB_HOW_TO, SettingsActivity.adbFailure("denied", true, true), "a Fire TV that said no to Vesper's key: the steps (Always allow)");
        equal(SettingsActivity.ADB_HOW_TO, SettingsActivity.adbFailure("idle", true, true), "never tried: the steps");
        equal(SettingsActivity.ADB_HOW_TO, SettingsActivity.adbFailure(null, true, true), "no state: the steps");
        equal(3, new HashSet<>(Arrays.asList(SettingsActivity.ADB_ALLOW, SettingsActivity.ADB_HOW_TO, SettingsActivity.ADB_FIRE_TV)).size(), "three different answers");

        // the TV screensaver row
        equal(SettingsActivity.SAVER_SET, SettingsActivity.screensaverRow(false, false), "the TV's own screensaver: Set");
        equal(SettingsActivity.SAVER_OURS, SettingsActivity.screensaverRow(true, false), "Vesper's: Vesper");
        equal(SettingsActivity.SAVER_FIRE_TV, SettingsActivity.screensaverRow(false, true), "Amazon's Ambient Experience: Fire TV's own");
        equal(SettingsActivity.SAVER_FIRE_TV, SettingsActivity.screensaverRow(true, true), "even with Vesper's set from a computer: Amazon's still shows");
        equal(3, new HashSet<>(Arrays.asList(SettingsActivity.SAVER_SET, SettingsActivity.SAVER_OURS, SettingsActivity.SAVER_FIRE_TV)).size(), "three different rows");
        equal("com.amazon.tv.ftvambient", SettingsActivity.FTV_AMBIENT, "Ambient Experience's package, as seen on the Fire TV");

        // the Home screen row
        equal("Fire TV", SettingsActivity.homeScreenLabel(false, false, true), "a Fire TV's Home goes to Amazon's home screen: Fire TV, not Google TV");
        // Fire TV test, 14 Dec: Amazon opens its home before Vesper's Home button service ever sees the key
        equal("Fire TV", SettingsActivity.homeScreenLabel(false, true, true), "Vesper's Home button service on (from a computer): still Fire TV, Amazon keeps Home");
        equal("Vesper", SettingsActivity.homeScreenLabel(true, false, true), "Android opens Vesper: Vesper");
        equal("Vesper", SettingsActivity.homeScreenLabel(true, true, true), "Android opens Vesper, service on too: Vesper");
        for (boolean opens : new boolean[] {false, true}) {
            for (boolean button : new boolean[] {false, true}) {
                equal(SettingsActivity.homeScreenLabel(opens, button), SettingsActivity.homeScreenLabel(opens, button, false), "other TVs read as before");
                equal(opens ? "Vesper" : "Fire TV", SettingsActivity.homeScreenLabel(opens, button, true), "on a Fire TV only Android opening Vesper counts");
            }
        }
        // Remote buttons on a Fire TV: its Accessibility page doesn't list the service, so the row says so
        truth(SettingsActivity.remoteHelp(true, false), "Fire TV, service off: Not on Fire TV yet");
        truth(!SettingsActivity.remoteHelp(true, true), "Fire TV, service switched on from a computer: the list, as elsewhere");
        truth(!SettingsActivity.remoteHelp(false, false) && !SettingsActivity.remoteHelp(false, true), "other TVs as before");

        // where the app uses them
        String settings = readSource("SettingsActivity.java");
        int runAt = settings.indexOf("private void confirmRun(String title, String message, final Cmd cmdSupplier, final On verified, final Runnable onDone,\n");
        String run = settings.substring(runAt, settings.indexOf("static boolean isFireTv(", runAt));
        truth(run.contains("final int why = adbFailure(AdbLocal.state, fireTv, adbOn());") && !run.contains("\"waiting\".equals(AdbLocal.state)"),
                "a run that got no answer asks adbFailure, with Android's own ADB switch");
        truth(run.contains("if (why == ADB_ALLOW) {\n                            say(Tr.s(R.string.adb_allow_prompt), Toast.LENGTH_LONG);"),
                "Android's prompt on screen: the toast that says to allow it, as before");
        truth(run.contains("} else if (why == ADB_FIRE_TV) {\n                            glassMenu.show(getString(R.string.firetv_no_tweaks_title), getString(R.string.firetv_no_tweaks_text),\n"
                        + "                                    new String[] {getString(R.string.ok)}, -1, pick -> { });\n                        } else if (instead != null) {"),
                "a Fire TV that can't says so, with only an OK that does nothing (no button that pretends to help)");
        truth(run.contains("fireTv ? getString(R.string.firetv_debugging_steps)\n                                            : networkDebuggingHelp("),
                "a Fire TV with debugging off gets Fire TV's own steps, not Android TV's");
        equal(1, count(settings, "\"Amazon\".equalsIgnoreCase("), "one Fire TV test (isFireTv)");
        truth(settings.contains("        boolean fireTv = fireTv();\n        boolean grantable;"), "Continue watching asks the same test");
        truth(settings.contains("homeScreenLabel(vesperIsHome(), vesperA11yOn(), fireTv)"), "the Home screen row knows a Fire TV");
        truth(settings.contains("say(fireTv() ? getString(R.string.homebtn_firetv_text)"), "and Go back there says Amazon keeps Home");
        String dev = cut(settings, "private void buildDevice() {", "\n    }\n");
        String hsMenu = cut(settings, "private void homeScreenMenu() {", "\n    }\n");
        truth(ordered(hsMenu, "final boolean fireTv = fireTv();", "getString(R.string.homebtn_firetv_value)",
                "if (fireTv) fireTvHomeButton();", "else openGuidedAccessibility();"),
                "a Fire TV's Home button option says Amazon keeps it; never into an Accessibility page that doesn't list Vesper");
        truth(dev.contains("action(SettingsIndex.REMOTE.title(), rowHelp(SettingsIndex.REMOTE), this::remoteButtonsValue, this::remoteButtons);"),
                "Remote buttons' help line on a Fire TV says it's not there yet");
        truth(cut(settings, "private void fireTvHomeButton() {", "\n    }").contains(
                "glassMenu.show(getString(R.string.homebtn_firetv_title), getString(R.string.homebtn_firetv_text),\n                new String[] {getString(R.string.ok)}, -1, pick -> { });"),
                "pressed, it explains, with only an OK");
        truth(ordered(cut(settings, "private void remoteButtons() {", "final Map<Integer, String> jobs ="),
                "if (remoteHelp(fireTv(), vesperA11yOn())) {", "glassMenu.show(getString(R.string.remote_firetv_title), getString(R.string.remote_firetv_text),",
                "return;", "if (!shield && !a11yOn) {", "remoteNeedsService();"),
                "Remote buttons on a Fire TV explains first; elsewhere it offers to turn the service on (and keeps Shield's Netflix toggle reachable)");
        HostText en17 = HostText.read("launcher/res/values/strings.xml");
        truth(!en17.strings.containsKey("firetv_home_back"), "the line that said Home goes back to Amazon once the service is off is gone (it never had Home)");
        for (String k : new String[] {"homebtn_firetv_help", "remote_firetv_help", "homebtn_firetv_title", "remote_firetv_title"})
            truth(!en17.strings.get(k).trim().endsWith("."), k + ": no full stop on titles and help lines");
        truth(settings.contains("return fireTv() && enabled(FTV_AMBIENT);")
                && settings.contains("static final String FTV_AMBIENT = \"com.amazon.tv.ftvambient\";"), "Ambient Experience counts only when it's there and on");
        truth(settings.contains("action(SettingsIndex.SCREENSAVER.title(), rowHelp(SettingsIndex.SCREENSAVER), this::screensaverValue, this::tvScreensaver);")
                && settings.contains("case SAVER_FIRE_TV: return getString(R.string.screensaver_firetv_value);"), "the row says Fire TV's own there");
        String saver = settings.substring(settings.indexOf("private void tvScreensaver() {"), settings.indexOf("private void requestDefaultHomeRole() {"));
        truth(saver.indexOf("if (screensaverRow(ours, amazonAmbientHere()) == SAVER_FIRE_TV) {") > 0
                && saver.indexOf("getString(R.string.screensaver_firetv_text)") < saver.indexOf("return;")
                && saver.indexOf("return;") < saver.indexOf("String what = ours"),
                "there the menu only says why, before any option that can't work");
        truth(saver.contains("getString(R.string.screensaver_firetv_text),\n                    new String[] {getString(R.string.ok)}, -1, pick -> { });\n            return;\n        }"),
                "with only an OK that does nothing");

        // the texts
        HostText en = HostText.read("launcher/res/values/strings.xml");
        truth(en.strings.get("firetv_no_tweaks_text").contains("ADB debugging is on") && en.strings.get("firetv_no_tweaks_text").contains("never an app on the TV itself"),
                "it says what's on and why that isn't enough");
        truth(en.strings.get("firetv_debugging_steps").contains("My Fire TV → Developer options") && !en.strings.get("firetv_debugging_steps").contains("Device Preferences"),
                "Fire TV's menu path, not Android TV's");
        truth(en.strings.get("screensaver_firetv_text").contains("Ambient Experience") && en.strings.get("screensaver_firetv_text").contains("Ambient mode after"),
                "what shows instead, and what still works on Vesper's Home");
        truth(!en.strings.get("screensaver_is_ours").contains("screensaver settings"), "no promise of a screensaver page the TV may not have (Chromecast, 13 Dec)");

        // the two help lines that still spoke of what a Fire TV doesn't have, and Uninstall Vesper there
        truth(en.strings.get("screensaver_firetv_help").contains("Amazon's Ambient Experience") && !en.strings.get("screensaver_firetv_help").contains("Use Vesper"),
                "the screensaver row's help line says what shows there");
        truth(en.strings.get("uninstall_firetv_help").contains("Amazon's home screen stays") && !en.strings.get("uninstall_firetv_help").contains("Google"),
                "Uninstall's help line: Amazon's home stays, nothing about Google's");
        truth(SettingsIndex.UNINSTALL.help().contains("Google's home screen") && SettingsIndex.SCREENSAVER.help().startsWith("Use Vesper's Ambient"),
                "other TVs keep their help lines");
        String devRows = cut(settings, "private void buildDevice() {", "\n    }\n");
        equal(1, count(devRows, "final boolean fireTv = fireTv();"), "one look at the TV for all its rows");
        truth(ordered(devRows, "final boolean fireTv = fireTv();", "action(SettingsIndex.HOME_SCREEN.title(), rowHelp(SettingsIndex.HOME_SCREEN),",
                "action(SettingsIndex.REMOTE.title(), rowHelp(SettingsIndex.REMOTE),",
                "action(SettingsIndex.UNINSTALL.title(), rowHelp(SettingsIndex.UNINSTALL),"), "taken before the Home screen, Remote buttons and Uninstall rows");
        truth(settings.contains("action(SettingsIndex.UNINSTALL.title(), rowHelp(SettingsIndex.UNINSTALL),\n"
                + "                () -> \"\\u203a\", fireTv ? this::uninstallOnFireTv : this::uninstallVesperSafely);"),
                "a Fire TV's Uninstall row: its own help line and its own way");
        String fireUninstall = settings.substring(settings.indexOf("private void uninstallOnFireTv() {"), settings.indexOf("private void openUninstall() {"));
        truth(fireUninstall.indexOf("if (!enabled(AMAZON_HOME)) {") > 0
                && fireUninstall.indexOf("getString(R.string.uninstall_firetv_no_home),\n                    new String[] {getString(R.string.ok)}, -1, pick -> { });\n            return;\n        }")
                        > fireUninstall.indexOf("if (!enabled(AMAZON_HOME)) {"),
                "with Amazon's home switched off it says so, with only an OK, and stops");
        truth(fireUninstall.contains("glassMenu.confirm(getString(R.string.uninstall_firetv_title), getString(R.string.uninstall_firetv_text),\n"
                + "                getString(R.string.uninstall_firetv_yes), this::openUninstall);")
                && !fireUninstall.contains("restoreGoogleHome") && !fireUninstall.contains("AdbLocal"),
                "otherwise one question, then Android's uninstall screen: no Google home to put back, no debugging needed");
        truth(settings.contains("static final String AMAZON_HOME = \"com.amazon.tv.launcher\";")
                && en.strings.get("uninstall_firetv_no_home").endsWith("adb shell pm enable com.amazon.tv.launcher"),
                "Amazon's home screen, as seen on the Fire TV, and the command that switches it back on");
        equal(1, count(settings, "new Intent(Intent.ACTION_DELETE"), "one place opens Android's uninstall screen");
        truth(settings.contains("        if (!Apps.start(SettingsActivity.this, del)) {\n            Apps.start(SettingsActivity.this, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse(\"package:\" + pkg)));\n        }"),
                "and Vesper's App info when it doesn't open, as before");
        String safely = settings.substring(settings.indexOf("private void uninstallVesperSafely() {"), settings.indexOf("static final String AMAZON_HOME"));
        truth(safely.indexOf("openUninstall();") > safely.indexOf("if (why != null) {\n                                say(why, Toast.LENGTH_LONG);\n                                return;\n                            }"),
                "elsewhere uninstalling still waits until Google's home screen is back");

        // the CHANGELOG says it, and lists both as fixed
        String log = new String(java.nio.file.Files.readAllBytes(new java.io.File("CHANGELOG.md").toPath()), java.nio.charset.StandardCharsets.UTF_8);
        String v170 = log.substring(log.indexOf("## v1.7.0"), log.indexOf("## v1.6.1"));
        truth(v170.contains("Where they don't (Google TV), **Use Vesper's Ambient**") && !v170.contains("(Google TV, Fire TV)"),
                "Use Vesper's Ambient isn't promised for a Fire TV");
        truth(v170.contains("- **Fire TV:** with Amazon's Ambient Experience, a Fire TV shows Amazon's screensaver whatever is set, so the row reads **Fire TV's own** and says why."),
                "what a Fire TV shows instead");
        int fixedAt = v170.indexOf("\n### Fixed in 1.7.0\n");
        truth(fixedAt > v170.indexOf("\n### Remote\n") && fixedAt > 0, "a Fixed list after the features");
        truth(v170.contains("- **A Settings change that can't work on a Fire TV now says so plainly,** instead of asking to turn on network debugging that's already on (Fire TV).")
                && v170.contains("- **The Home screen row reads Fire TV,** not Google TV (Fire TV).")
                && v170.contains("- **Uninstall Vesper opens Android's uninstall screen,** instead of stopping at a Google home screen the TV doesn't have (Fire TV)."),
                "the three Fire TV fixes, with the device");
    }

    // ------------------------------------------------------------------ 1.7.0: Vesper in another language

    /**
     * The English text as the TV reads it, for the host checks: res/values/strings.xml by resource id (R.string,
     * R.plurals), with Android's escapes undone. Plurals: "one" for 1, "other" for the rest, as in English.
     */
    static final class HostText implements Tr.Source {
        final java.util.Map<String, String> strings = new java.util.LinkedHashMap<>();
        final java.util.Map<String, java.util.Map<String, String>> plurals = new java.util.LinkedHashMap<>();
        final Set<String> unformatted = new HashSet<>();
        private final java.util.Map<Integer, String> names = new java.util.HashMap<>();

        static HostText read(String path) throws Exception {
            HostText t = new HostText();
            org.w3c.dom.Element root = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder()
                    .parse(new java.io.File(path)).getDocumentElement();
            for (org.w3c.dom.Node n = root.getFirstChild(); n != null; n = n.getNextSibling()) {
                if (!(n instanceof org.w3c.dom.Element)) continue;
                org.w3c.dom.Element e = (org.w3c.dom.Element) n;
                String name = e.getAttribute("name");
                if ("false".equals(e.getAttribute("formatted"))) t.unformatted.add(name);
                if (e.getTagName().equals("string")) {
                    t.strings.put(name, android(e.getTextContent()));
                } else {
                    java.util.Map<String, String> items = new java.util.LinkedHashMap<>();
                    for (org.w3c.dom.Node i = e.getFirstChild(); i != null; i = i.getNextSibling()) {
                        if (i instanceof org.w3c.dom.Element) items.put(((org.w3c.dom.Element) i).getAttribute("quantity"), android(i.getTextContent()));
                    }
                    t.plurals.put(name, items);
                }
            }
            for (String kind : new String[] {"string", "plurals"}) {
                for (Field f : Class.forName("com.vesper.home.R$" + kind).getFields()) t.names.put(f.getInt(null), f.getName());
            }
            return t;
        }

        /** Android's escapes, as strings_check.py allows them: \n \' \" \\. */
        static String android(String raw) {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < raw.length(); i++) {
                char c = raw.charAt(i);
                if (c != '\\') {
                    b.append(c);
                    continue;
                }
                char next = raw.charAt(++i);
                b.append(next == 'n' ? '\n' : next);
                if ("n'\"\\".indexOf(next) < 0) throw new IllegalArgumentException("escape \\" + next + " in " + raw);
            }
            return b.toString();
        }

        @Override public String text(int id, boolean english) {
            String s = strings.get(names.get(id));
            if (s == null) throw new IllegalArgumentException("no text with id " + id);
            return s;
        }

        @Override public String plural(int id, int count, boolean english) {
            java.util.Map<String, String> items = plurals.get(names.get(id));
            if (items == null) throw new IllegalArgumentException("no plural with id " + id);
            return count == 1 && items.containsKey("one") ? items.get("one") : items.get("other");
        }

        @Override public java.util.Locale locale() {
            return java.util.Locale.ENGLISH;
        }
    }

    private static Tr.Source fakeText(final java.util.Locale locale, final String[] texts, final String[] english) {
        return new Tr.Source() {
            @Override public String text(int id, boolean en) { return (en ? english : texts)[id]; }
            @Override public String plural(int id, int count, boolean en) { return (en ? english : texts)[id + (count == 1 ? 0 : 1)]; }
            @Override public java.util.Locale locale() { return locale; }
        };
    }

    /** Runs a command from the repository's top folder: {exit code, what it printed}. */
    private static String[] command(String... cmd) throws Exception {
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        java.io.InputStream in = p.getInputStream();
        for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
        return new String[] {String.valueOf(p.waitFor()), new String(out.toByteArray(), java.nio.charset.StandardCharsets.UTF_8)};
    }

    private static String file(String path) throws Exception {
        return new String(java.nio.file.Files.readAllBytes(new java.io.File(path).toPath()), java.nio.charset.StandardCharsets.UTF_8);
    }

    private static void v170LangChecks() throws Exception {
        HostText en = HostText.read("launcher/res/values/strings.xml");
        try {
            v170LangRules();
            v170LangFiles(en);
            v170SettingsPilotChecks(en);
            v170SettingsMoveChecks(en);
            v170HomeMoveChecks(en);
            v170GuideMoveChecks(en);
            v170TextLanguageChecks(en);
            v170StreamingMoveChecks(en);
            v170PhoneSetupMoveChecks(en);
            v170PlaylistMoveChecks(en);
            v170AddonsMoveChecks(en);
            v170DetailsMoveChecks(en);
            v170DatesSearchMoveChecks(en);
            v170AvatarsAddonsUpdatesMoveChecks(en);
            v170WhatsNewAppsServiceMoveChecks(en);
            v170HomeBitsMoveChecks(en);
            v170LastMoveChecks(en);
            v170HdmiTvSettingsChecks();
            v170FreeTestFixChecks();
            openWithoutPlayerChecks();
        vesperTvChecks();
        androidSettingsChecks();
        dockOrderBoxChecks();
            v171AmbientChecks();
            v171RingChecks();
            v171RefreshChecks();
            v170RedditAskChecks();
            v170TranslationReviewChecks();
            v170BehindSettingsChecks();
            v170CodexLastChecks();
            v170ReleaseDocsChecks();
        } finally {
            Tr.use(en); // whatever happens, the checks after this one read English
        }
    }

    /**
     * A language's draft as the TV would read it, English beside it: a text the draft lacks (or leaves empty) is
     * English, as Android gives the default when a translation has no such text.
     */
    private static Tr.Source draftText(final String lang, final HostText en) throws Exception {
        final HostText local = HostText.read("launcher/translations/values-" + lang + "/strings.xml");
        return new Tr.Source() {
            @Override public String text(int id, boolean english) {
                if (english) return en.text(id, true);
                try {
                    String t = local.text(id, false);
                    return t.isEmpty() ? en.text(id, true) : t;
                } catch (RuntimeException missing) {
                    return en.text(id, true);
                }
            }

            @Override public String plural(int id, int count, boolean english) {
                if (english) return en.plural(id, count, true);
                try {
                    String t = local.plural(id, count, false); // one or other only: enough for these checks, not for Polish
                    return t == null || t.isEmpty() ? en.plural(id, count, true) : t;
                } catch (RuntimeException missing) {
                    return en.plural(id, count, true);
                }
            }

            @Override public java.util.Locale locale() {
                return java.util.Locale.forLanguageTag(lang);
            }
        };
    }

    /**
     * 1.7.0, the Settings pilot (Codex): one row end to end through strings.xml. Remote buttons: its title, help
     * line and search words by id, in the TV's language; Search matches the TV's language and English; the row is
     * found on screen by the same text it shows; a language change shows at once; every language's draft keeps the
     * definitions sound (no title twice on a page, no link); ł and ß don't vanish from a search.
     */
    /**
     * Settings itself through strings.xml (1.7.0): a pseudo-language that wraps every text in «» shows that the page
     * names and the helpers the checks call read the TV's language, and source checks keep the file that way.
     */
    private static void v170SettingsMoveChecks(final HostText en) throws Exception {
        final Tr.Source pseudo = new Tr.Source() {
            @Override public String text(int id, boolean english) { return english ? en.text(id, true) : "\u00ab" + en.text(id, true) + "\u00bb"; }
            @Override public String plural(int id, int count, boolean english) {
                return english ? en.plural(id, count, true) : "\u00ab" + en.plural(id, count, true) + "\u00bb";
            }
            @Override public java.util.Locale locale() { return java.util.Locale.ENGLISH; }
        };
        Tr.use(pseudo);
        List<String> english = new ArrayList<>();
        for (SettingsActivity.Cat c : SettingsActivity.categories(true)) {
            if (!c.label.startsWith("\u00ab") || !c.subtitle.startsWith("\u00ab")) english.add(c.id);
        }
        equal("[]", english.toString(), "every page's name and line follow the TV's language, each time the rail is built");
        truth(SettingsActivity.findCategory("device").subtitle.startsWith("\u00abHome screen & button"),
                "a page's subtitle follows the TV's language");
        truth(SettingsActivity.profilesCategory().label.startsWith("\u00ab")
                && SettingsActivity.profilesCategory().subtitle.startsWith("\u00ab"), "Profiles follows the TV's language too");
        equal("\u00abVesper (Home button)\u00bb", SettingsActivity.homeScreenLabel(false, true, false), "the Home screen row's value");
        equal("Vesper", SettingsActivity.homeScreenLabel(true, true, false), "Vesper stays a name");
        truth(SettingsActivity.madeHomeFailure(false).startsWith("\u00ab") && SettingsActivity.madeHomeFailure(true).startsWith("\u00ab"),
                "what didn't take, in the TV's language");
        truth(SettingsActivity.networkDebuggingHelp(true, 34).startsWith("\u00abGoogle TV on Android 13")
                && SettingsActivity.networkDebuggingHelp(true, 30).startsWith("\u00abThis tweak uses debugging over the network")
                && SettingsActivity.networkDebuggingHelp(false, 30).startsWith("\u00abThis tweak uses on-device"), "the three debugging guides");
        Tr.use(en);
        equal("a  \u00b7  b  \u00b7  c", SettingsActivity.dot("a", "b", "c"), "Settings' separator stays in the code");
        equal("1 hidden", Tr.n(R.plurals.hidden_count, 1), "a count: one");
        equal("Remove the wallpaper?", Tr.n(R.plurals.wall_remove_all_q, 1), "one wallpaper");
        equal("Remove all 4 wallpapers?", Tr.n(R.plurals.wall_remove_all_q, 4), "several");
        equal("Tom (2) + 3 other titles", Tr.n(R.plurals.cw_label_both, 3, "Tom", 2), "the count first, then the app and its own count");

        String settings = readSource("SettingsActivity.java");
        List<String> left = new ArrayList<>();
        for (String line : file("launcher/tests/texts-to-move.tsv").split("\n")) {
            if (line.startsWith("move\tSettingsActivity.")) left.add(line);
        }
        equal("[]", left.toString(), "nothing on Settings' screens is still English in the code (only commands, keys and names are left)");
        for (String call : new String[] {"section(\"", "railSection(\"", "sectionWithValue(\"", "V.caps(this, \"", "toggle(\"", "action(\"",
                "modalButton(\"", "glassMenu.show(\"", "glassMenu.confirm(\"", "confirmRun(\"", "say(\"", ".setTitle(\"", "Button(\""}) {
            truth(!settings.replace("glassMenu.show(\"Vesper Home v\" + ver,", "").contains(call),
                    "no heading, row, button or message written in English (the update menu's title is Vesper's name): " + call);
        }
        for (String[] opt : new String[][] {{"reload_now", "reloadPlaylist();"}, {"pl_change_link_phone", "showPhoneSetup();"}, {"pl_own_guide", "{"}}) {
            truth(settings.contains("opts.add(Tr.s(R.string." + opt[0] + "));") && settings.contains("o.equals(Tr.s(R.string." + opt[0] + "))) " + opt[1]),
                    "the playlist menu matches what it picked by the same text it showed: " + opt[0]);
        }
        HostText texts = HostText.read("launcher/res/values/strings.xml");
        String xml = file("launcher/res/values/strings.xml");
        java.util.regex.Matcher hint = java.util.regex.Pattern.compile("<string name=\"(hint_[a-z_]+)\">([^<]*)</string>").matcher(xml);
        int hints = 0;
        while (hint.find()) {
            hints++;
            truth(!hint.group(2).contains("\u00b7"), "a hint is one key and what it does; Settings puts two side by side: " + hint.group(1));
        }
        truth(hints >= 10, "the hints are found (" + hints + ")");
        truth(texts != null && settings.contains("String.join(\"  \\u00b7  \", parts)"), "the separator, written once");
    }

    /** Home through strings.xml (1.7.0): the same pseudo-language, the date pattern, and Home's source kept that way. */
    private static void v170HomeMoveChecks(final HostText en) throws Exception {
        Tr.use(new Tr.Source() {
            @Override public String text(int id, boolean english) { return english ? en.text(id, true) : "\u00ab" + en.text(id, true) + "\u00bb"; }
            @Override public String plural(int id, int count, boolean english) { return en.plural(id, count, english); }
            @Override public java.util.Locale locale() { return java.util.Locale.ENGLISH; }
        });
        equal("\u00abFor you\u00bb", HomeActivity.fyLabel(null), "a pick with no reason of its own");
        equal("\u00abFor you\u00bb", HomeActivity.fyLabel("For you"), "a pick an older Vesper kept with the English For you");
        equal("Because you liked Dune", HomeActivity.fyLabel("Because you liked Dune"), "a pick's own reason stays");
        equal("\u00abMoved to Sam\u2019s Continue watching\u00bb", Tr.s(R.string.hm_cw_moved, "Sam"), "a profile's name inside the sentence");
        Tr.use(en);
        equal("EEEE, d MMMM", Tr.datePattern(java.util.Locale.ENGLISH, "EEEE, d MMMM", "EEEEdMMMM"), "English keeps Vesper's own day and month");
        equal("d MMM", Tr.datePattern(java.util.Locale.UK, "d MMM", "dMMM"), "and its short one");
        equal("EEEE, d MMMM", Tr.datePattern(null, "EEEE, d MMMM", "EEEEdMMMM"), "no language: English");
        equal("2 of 5", Tr.s(R.string.hm_cw_position, 2, 5), "where a card is in Continue watching");
        equal("HDMI 3", Tr.s(R.string.hm_hdmi_n, 3), "an input with no name of its own");

        String home = readSource("HomeActivity.java");
        String settings = readSource("SettingsActivity.java");
        List<String> left = new ArrayList<>();
        for (String line : file("launcher/tests/texts-to-move.tsv").split("\n")) {
            if (line.startsWith("move\tHomeActivity.") || line.startsWith("move\tU.greeting")) left.add(line);
        }
        equal("[]", left.toString(), "nothing on Home's screens is still English in the code (only patterns, a web address and names)");
        for (String call : new String[] {"Toast.makeText(this, \"", "setContentDescription(\"", "glassMenu.show(\"", "glassMenu.offer(\"",
                "opts.add(\"", "items.add(\"", "names.add(\"", "V.caps(this, \"", "header(block, \"", "header(wlBlock, \"",
                "spotBtnLabel.setText(\""}) {
            truth(!java.util.regex.Pattern.compile(java.util.regex.Pattern.quote(call) + "[A-Za-z+]").matcher(home).find(),
                    "no menu, message, heading or label written in English on Home: " + call);
        }
        for (String gone : new String[] {"\"Open in \" +", "UPDATE_OFFER_TEXT", "FY_EXTRA", "LIVE_LABEL"}) {
            truth(!home.contains(gone), "Home's English labels and constants are gone: " + gone);
        }
        String greeting = cut(readSource("HomeActivity.java"), "static String greeting(int hour) {", "\n    }\n");
        truth(ordered(greeting, "return Tr.s(R.string.hm_good_night);", "return Tr.s(R.string.hm_good_morning);",
                "return Tr.s(R.string.hm_good_afternoon);", "return Tr.s(R.string.hm_good_evening);",
                "return Tr.s(R.string.hm_good_late_evening);") && !greeting.contains("\"Good"),
                "the greeting follows the TV's language (it lives on Home now, where the host checks can run it)");
        truth(home.contains("hi = TextUtils.isEmpty(name) ? greet : Tr.s(R.string.hm_greeting_name, greet, name);"), "a name goes where the language puts it");
        String apps = cut(home, "private void appMenu(final Apps.App a) {", "// --- moving a dock app");
        truth(!apps.contains("startsWith(") && apps.contains("final int pick = ids.get(which);"),
                "an app's menu acts on what was picked by its text's id, not its English");
        java.util.Set<String> offered = new java.util.TreeSet<>(), handled = new java.util.TreeSet<>();
        java.util.regex.Matcher id = java.util.regex.Pattern.compile("R\\.string\\.([a-z_]+)")
                .matcher(cut(apps, "final List<Integer> ids = new ArrayList<>();", "for (int id : ids) items.add(Tr.t(id));"));
        while (id.find()) offered.add(id.group(1));
        id = java.util.regex.Pattern.compile("pick == R\\.string\\.([a-z_]+)").matcher(apps);
        while (id.find()) handled.add(id.group(1));
        handled.add("hm_app_info"); // the last else: App info
        equal(offered.toString(), handled.toString(), "every item of an app's menu does what it says, and nothing else is handled");
        equal(8, offered.size(), "the eight items");
        equal(2, count(home, "Tr.s(R.string.hm_live_guide)"), "Live TV's dock name and the check that it's focused read the same text");
        String guide = readSource("GuideActivity.java");
        truth(settings.contains("Tr.datePattern(java.util.Locale.getDefault(), \"d MMM\", \"dMMM\")")
                && count(home, "Tr.datePattern(Locale.getDefault(), \"EEEE, d MMMM\", \"EEEEdMMMM\")") == 2
                && guide.contains("new SimpleDateFormat(Tr.datePattern(Locale.getDefault(), \"EEE d MMM\", \"EEEdMMM\"), Locale.getDefault())"),
                "dates on Home, in Settings and in the guide ask Tr for their pattern");
        for (String f : new String[] {"HomeActivity.java", "SettingsActivity.java", "GuideActivity.java", "AmbientDream.java"}) {
            String src = readSource(f);
            truth(!src.contains("getBestDateTimePattern") && !java.util.regex.Pattern.compile("DateFormat\\.format\\(\"[^\"]*[dM]").matcher(src).find(),
                    "no day or month pattern of its own in " + f + " (times like HH:mm may be)");
        }
    }

    /** The TV guide through strings.xml (1.7.0): counts, names Java already has in every language, and its source. */
    private static void v170GuideMoveChecks(final HostText en) throws Exception {
        Tr.use(en);
        equal("1 channel", Tr.n(R.plurals.gd_channels, 1), "one channel (it said \"1 channels\")");
        equal("5 channels", Tr.n(R.plurals.gd_channels, 5), "several");
        equal("None of its 3 links answered.", Tr.n(R.plurals.gd_links_failed, 3), "every link failed");
        equal("12 min left", Tr.n(R.plurals.gd_min_left, 12), "minutes left");
        equal("Timed out.", Tr.s(R.string.sentence, "Timed out"), "a reason from elsewhere, ended as a sentence");
        equal("Open in Nuvio", Tr.s(R.string.open_in, "Nuvio"), "the menu's Nuvio item, shared with Home");

        java.util.Locale nl = new java.util.Locale("nl"), de = java.util.Locale.GERMAN, fr = java.util.Locale.FRENCH;
        equal("Dutch", Tr.languageName("nl", "Dutch", java.util.Locale.ENGLISH), "English keeps the guide's own names");
        equal("Dutch", Tr.languageName("nl", "Dutch", null), "no language: English");
        equal("Niederl\u00e4ndisch", Tr.languageName("nl", "Dutch", de), "German names it itself");
        equal("Fran\u00e7ais", Tr.languageName("fr", "French", fr), "with a capital, as at the start of a menu item");
        equal("Xyz", Tr.languageName("xyz", "Xyz", nl), "a code nobody knows: the English");
        equal("Duitsland", Tr.countryName("de", "Germany", nl), "a country in Dutch");
        equal("India", Tr.countryName("in", "India", java.util.Locale.ENGLISH), "in English the list's own name");
        equal("International", Tr.countryName("int", "International", nl), "not a country code: the list's own name");
        List<String> unnamed = new ArrayList<>();
        for (String lang : new String[] {"nl", "fr", "de", "it", "es", "pt", "pl"}) {
            java.util.Locale in = new java.util.Locale(lang);
            for (java.util.Map.Entry<String, String> e : GuideActivity.LANGS.entrySet()) {
                String iso = GuideActivity.LANG_ISO.get(e.getKey());
                String name = Tr.languageName(iso, e.getValue(), in);
                if (iso == null || iso.isEmpty() || name.isEmpty() || !Character.isUpperCase(name.charAt(0)) || name.equalsIgnoreCase(iso)) {
                    unnamed.add(lang + ":" + e.getKey());
                }
            }
        }
        equal("[]", unnamed.toString(), "every language in the guide has a code and a name in each of the seven languages");
        equal(new java.util.TreeSet<>(GuideActivity.LANGS.keySet()).toString(), new java.util.TreeSet<>(GuideActivity.LANG_ISO.keySet()).toString(),
                "the same languages in both");

        String guide = readSource("GuideActivity.java");
        List<String> left = new ArrayList<>();
        for (String line : file("launcher/tests/texts-to-move.tsv").split("\n")) {
            if (line.startsWith("move\tGuideActivity")) left.add(line);
        }
        equal("[]", left.toString(), "nothing on the guide's screens is still English in the code (only names, patterns and web headers)");
        for (String call : new String[] {"iTitle.setText(\"", "iMeta.setText(\"", "iNext.setText(\"", "Toast.makeText(this, \"", "V.caps(this, \"",
                "V.text(this, \"", "COVER_ERROR, \"", "COVER_TUNING, \"", "COVER_AUDIO, playing.name, \""}) {
            truth(!java.util.regex.Pattern.compile(java.util.regex.Pattern.quote(call) + "[A-Za-z]").matcher(guide).find(),
                    "nothing written in English on the guide: " + call);
        }
        String names = cut(guide, "private String srcName(String k) {", "private TextView openChip;");
        truth(!java.util.regex.Pattern.compile("return \"[A-Za-z]").matcher(names).find(), "the chips' names come from strings.xml or Java");
        int items = count(guide, "menuItem(\"");
        java.util.regex.Matcher item = java.util.regex.Pattern.compile("menuItem\\(\"\\\\u[0-9a-f]{4}  \" \\+ Tr\\.s\\(R\\.string\\.").matcher(guide);
        int symbolThenText = 0;
        while (item.find()) symbolThenText++;
        truth(items >= 5 && items == symbolThenText,
                "every channel menu item is its symbol and then a text from strings.xml (" + symbolThenText + " of " + items + ")");
        truth(guide.contains("!\"Other\".equals(cat1) && !Tr.s(R.string.gd_other).equals(cat1)"),
                "a channel's line leaves out Other, the list's English and the TV's language");
        truth(guide.contains("if (\"validated\".equals(k)) return Tr.s(R.string.gd_src_validated);")
                && guide.contains("\"validated\",\"\",\"online\",\"\""), "the two described sources are named in the TV's language");
        truth(guide.contains("Tr.countryName(k, c.optString(\"name\"), Tr.locale())"), "countries are named in the texts' language");
    }

    /** Streaming through strings.xml (1.7.0): its sentences, names in the texts' language, and the pick known by a flag. */
    private static void v170StreamingMoveChecks(final HostText en) throws Exception {
        java.time.LocalDate today = java.time.LocalDate.of(2026, 12, 14);
        Tr.use(new Tr.Source() { // every text in «»: a sentence written in the code would show without them
            @Override public String text(int id, boolean english) { return english ? en.text(id, true) : "«" + en.text(id, true) + "»"; }
            @Override public String plural(int id, int count, boolean english) {
                return english ? en.plural(id, count, true) : "«" + en.plural(id, count, true) + "»";
            }
            @Override public java.util.Locale locale() { return java.util.Locale.ENGLISH; }
        });
        try {
            equal("«From India»", Streaming.LocaleCfg.fromLabel("IN"), "Spotlight's label for titles made in India");
            equal("«Series from the United Kingdom»", Streaming.LocaleCfg.madeHereTitle("series", "GB"), "a service page's series row");
            equal("«Movies from Belgium»", Streaming.LocaleCfg.madeHereTitle("movie", "BE"), "and its films");
            equal("«Tamil series from India»", Streaming.LocaleCfg.madeHereTitle("series", "IN", "ta"), "in one of India's languages");
            equal("«Hindi movies from India»", Streaming.LocaleCfg.madeHereTitle("movie", "IN", "hi"), "films too");
            equal("«More from Dune»", Streaming.Franchise.heading("Dune Collection"), "a film series on Details");
            equal("«More in this series»", Streaming.Franchise.heading(null), "one without a name");
            equal("«Announced»", Streaming.Franchise.upcoming("", today), "a film coming without a date");
            equal("«New at home»", Tr.t(Streaming.SPOT_HOME), "Spotlight's labels");
            equal("«Trending this week»", Tr.t(Streaming.SPOT_TRENDING), "the label a title without one gets");
        } finally {
            Tr.use(en);
        }
        equal("1 Season", Tr.n(R.plurals.st_seasons, 1), "one season");
        equal("4 Seasons", Tr.n(R.plurals.st_seasons, 4), "more");
        equal("1 Ep", Tr.n(R.plurals.st_episodes, 1), "one episode, short");
        equal("36 Ep", Tr.n(R.plurals.st_episodes, 36), "more, short");
        equal("2h 5m", Tr.s(R.string.st_runtime_hm, 2, 5), "a long film");
        equal("48m", Tr.s(R.string.st_runtime_m, 48), "a short one");
        equal("Opening in Nuvio…", Tr.s(R.string.st_opening_in, "Nuvio"), "while the app starts");
        equal("Because you watched Dune", Tr.s(R.string.st_because_watched, "Dune"), "the pick's line");
        equal("Born 1970", Tr.s(R.string.st_born, "1970"), "a person's year");

        // Names in the texts' language: Dutch texts on a Dutch TV, then a Swedish TV that gets the English texts.
        final String[] mark = {"nl"};
        final java.util.Locale[] tv = {new java.util.Locale("nl", "BE")};
        Tr.use(new Tr.Source() {
            @Override public String text(int id, boolean english) {
                return id == R.string.tr_language && !english ? mark[0] : en.text(id, english);
            }
            @Override public String plural(int id, int count, boolean english) { return en.plural(id, count, english); }
            @Override public java.util.Locale locale() { return tv[0]; }
        });
        try {
            equal("Nederland", Streaming.LocaleCfg.countryPhrase("NL"), "Dutch texts: the country's Dutch name, no English article");
            equal("België", Streaming.LocaleCfg.regionLabel("BE"), "Content region's list in Dutch");
            equal("From het Verenigd Koninkrijk", Streaming.LocaleCfg.fromLabel("GB"), "the name inside the sentence, with its Dutch article (English stands in for Dutch here)");
            equal("Verenigd Koninkrijk", Streaming.LocaleCfg.countryPhrase("GB"), "rows such as Films · Verenigd Koninkrijk keep the bare name");
            equal("Bengaals (বাংলা)", Streaming.LocaleCfg.languageDisplayName("bn-IN"),
                    "India's languages lead with the Dutch name, then their own");
            equal("Bengaals series from India", Streaming.LocaleCfg.madeHereTitle("series", "IN", "bn"), "and so does their row");
            equal("Français", Streaming.LocaleCfg.languageDisplayName("fr-FR"), "the others keep their own name");
            mark[0] = "en";
            tv[0] = new java.util.Locale("sv", "SE");
            equal("the Netherlands", Streaming.LocaleCfg.countryPhrase("NL"), "a Swedish TV reads English: the English article");
            equal("Belgium", Streaming.LocaleCfg.regionLabel("BE"), "and English names");
            equal("Bengali (বাংলা)", Streaming.LocaleCfg.languageDisplayName("bn-IN"), "India's too");
        } finally {
            Tr.use(en);
        }
        equal("Belgium", Streaming.LocaleCfg.regionLabel("be"), "English texts: Vesper's own names");
        equal("Tamil (தமிழ்)", Streaming.LocaleCfg.languageDisplayName("ta-IN"), "India's languages in English");
        for (int i = 1; i < Streaming.LocaleCfg.LANG_VALUES.length; i++) {
            equal(Streaming.LocaleCfg.LANG_LABELS[i], Streaming.LocaleCfg.languageLabel(i), "English keeps every Content language as it was");
        }

        // Because you watched: the pick is known by its flag, not by its English.
        Nuvio.Item oldPick = pick("movie", 7, "Old");
        oldPick.channel = "Omdat je Test keek";
        Nuvio.Item a = item("movie", 1, "A"), b = item("movie", 2, "B"), newPick = pick("movie", 8, "New");
        equal(Arrays.asList(newPick, a, b), HomeActivity.mergedTrendItems(Arrays.asList(oldPick, a, b), newPick),
                "an earlier pick goes, whatever language its line is in");
        Nuvio.Item fy = item("movie", 9, "FY");
        fy.channel = "Because you watched Y";
        equal(Arrays.asList(newPick, fy), HomeActivity.mergedTrendItems(Arrays.asList(fy), newPick),
                "a For you title with the same words isn't the pick");

        String streaming = readSource("Streaming.java"), home = readSource("HomeActivity.java"), settings = readSource("SettingsActivity.java");
        truth(streaming.contains("pick.channel = Tr.s(R.string.st_because_watched, src.title);\n            pick.watchedPick = true;"),
                "the pick is marked where it is made");
        truth(home.contains("private static boolean isPick(Nuvio.Item it) { return it.watchedPick; }")
                && !home.contains("startsWith(\"Because you watched"), "Home knows the pick by its mark");
        int a0 = streaming.indexOf("GENRE_IDS = {"), a1 = streaming.indexOf("};", a0);
        int t0 = streaming.indexOf("GENRE_TEXTS = {"), t1 = streaming.indexOf("};", t0);
        truth(a0 > 0 && t0 > 0, "the genre lists are found");
        int ids = streaming.substring(a0, a1).split(",").length;
        java.util.Set<String> genres = new java.util.HashSet<>();
        java.util.regex.Matcher g = java.util.regex.Pattern.compile("R\\.string\\.(st_genre_\\w+)").matcher(streaming.substring(t0, t1));
        int named = 0;
        while (g.find()) {
            named++;
            genres.add(g.group(1));
        }
        truth(ids == 26 && named == ids && genres.size() == ids, "every genre has its own text, in the ids' order (" + named + " of " + ids + ")");
        java.util.regex.Pattern english = java.util.regex.Pattern.compile(
                "(add\\(rows, |Toast\\.makeText\\([^,]+, |return |\\.spot = |born\\.add\\()\"[A-Z][a-z]");
        truth(!english.matcher(streaming).find(),
                "no row, message, label or line of Streaming's written in English");
        truth(!settings.contains("LocaleCfg.LANG_LABELS") && !settings.contains("LocaleCfg.REGION_LABELS")
                && count(settings, "Streaming.LocaleCfg.regionLabel(") == 2 && settings.contains("Streaming.LocaleCfg.languageLabel(i)"),
                "Settings' Content language and region lists take their names from LocaleCfg");
        List<String> left = new ArrayList<>();
        for (String line : file("launcher/tests/texts-to-move.tsv").split("\n")) {
            if (line.startsWith("move\tStreaming.")) left.add(line);
        }
        equal(new ArrayList<String>(), left, "nothing of Streaming's is still to move");
    }

    /**
     * Phone setup through strings.xml (1.7.0): the page on the phone, its script's messages and what the TV answers
     * come from the texts. A translation can't break the page: every text is made safe for HTML or for the script, and
     * links and bold names go in where the text has a stand-in for them. A «» language shows nothing is left in English.
     */
    private static void v170PhoneSetupMoveChecks(final HostText en) throws Exception {
        // html: the text made safe, then the markup put in where its stand-ins are
        equal("Tap <a href='x'>Get</a> &amp; go &lt;b&gt;", PhoneSetup.html("Tap " + PhoneSetup.MARK1 + " & go <b>", "<a href='x'>Get</a>"),
                "a text is escaped, the link given for it is not");
        equal("&#39;B&#39; then &quot;A&quot;", PhoneSetup.html(PhoneSetup.MARK2 + " then " + PhoneSetup.MARK1, "&quot;A&quot;", "&#39;B&#39;"),
                "a translation may put the stand-ins in another order");
        equal("no stand-in here", PhoneSetup.html("no stand-in here", "<b>lost</b>"), "markup without a stand-in is left out");
        equal("x &lt;i&gt;", PhoneSetup.html("x " + PhoneSetup.MARK1, "&lt;i&gt;"), "markup goes in as given (the caller escapes it)");
        equal("<b>Look &amp; theme</b>", PhoneSetup.bold("Look & theme"), "a bold name is escaped inside");
        equal("<a href='https://a.b/?x=1&amp;y=&#39;' target=_blank>&lt;x&gt;</a>", PhoneSetup.link("https://a.b/?x=1&y='", "<x>"),
                "a link: its address and words escaped");
        // js: a text as a script string
        equal("\"a\\\"b\\\\c\\u000a\\u003c/script\\u003e\\u2028\\u0026\"", PhoneSetup.js("a\"b\\c\n</script>\u2028&"),
                "a script text: quotes, backslash, line ends and anything that could end the script escaped");
        equal("\"Ça va \u2192 «oui» ’\"", PhoneSetup.js("Ça va \u2192 «oui» ’"), "letters and marks stay as they are");
        // English: the page reads as it did
        equal("Settings \u2192 Look & feel \u2192 Backdrop",
                PhoneSetup.path(R.string.search_rail_page, R.string.page_look, R.string.set_look_backdrop), "a place on the TV, as Settings names it");
        String page = PhoneSetup.page("t0k", "", "", "", "", false, false, "", "", "");
        truth(page.contains("<li>Tap <a href='https://www.themoviedb.org/settings/api' target=_blank>Get free key</a> above, create a free TMDB"),
                "English: the first step, its link in place");
        truth(page.contains("pick them on your TV in <b>Settings \u2192 Spotlight &amp; feeds \u2192 Lists from add-ons</b>."),
                "English: the Watchlist shelf's place");
        truth(page.contains("up to 20. They\u2019re cropped") && page.contains("<b>Settings \u2192 Look &amp; feel \u2192 Backdrop</b> (each profile"),
                "English: the wallpapers' line, with how many and where");
        truth(page.contains("placeholder='Paste your TMDB API Key'") && page.contains("placeholder='Add a playlist first' disabled"),
                "English: an empty TV's placeholders");
        truth(!page.contains(PhoneSetup.MARK1) && !page.contains(PhoneSetup.MARK2) && !page.contains(PhoneSetup.MARK3),
                "no stand-in is left on the page");
        String filled = PhoneSetup.page("t0k", PhoneSetup.maskSecret("0123456789abcdef0123456789abcdef"), "", "", "", true, true, "Mine", "", "");
        truth(filled.contains("placeholder='Saved (\u2026cdef) \u2014 paste new to replace'") && filled.contains("\u2713 Saved \u00b7 Mine</span>")
                && filled.contains("placeholder='Paste a new link to replace'"), "English: a set-up TV's placeholders and marks");
        // the script: two parts, every T.x it uses is there, and wpAdded counts up to the most wallpapers
        int s0 = page.indexOf("<script>"), s1 = page.indexOf("</script><script>"), s2 = page.lastIndexOf("</script>");
        truth(s0 > 0 && s1 > s0 && s2 > s1 && count(page, "<script>") == 2, "the script comes in two parts");
        String texts = page.substring(s0, s1), script = page.substring(s1, s2);
        truth(script.startsWith("</script><script>function f(t)"), "the part that never changes starts with the filler");
        java.util.Set<String> keys = new java.util.TreeSet<>(), used = new java.util.TreeSet<>();
        java.util.regex.Matcher k = java.util.regex.Pattern.compile("[{,](\\w+):").matcher(PhoneSetup.scriptTexts());
        while (k.find()) keys.add(k.group(1));
        java.util.regex.Matcher u = java.util.regex.Pattern.compile("\\bT\\.(\\w+)").matcher(script);
        while (u.find()) used.add(u.group(1));
        java.util.Set<String> missing = new java.util.TreeSet<>(used), unused = new java.util.TreeSet<>(keys);
        missing.removeAll(keys);
        unused.removeAll(used);
        equal("[] []", missing + " " + unused, "the script uses each of its texts, and has each it uses");
        truth(texts.contains("wpAdded:[\"1 wallpaper added.\",\"2 wallpapers added.\"") && count(texts, "wallpapers added.") == Wallpapers.MAX - 1,
                "one line for each number of wallpapers that can be added at once");
        truth(texts.contains("adding:\"Adding %1$s of %2$s\u2026\""), "the script fills in its own numbers");
        equal("Saved TMDB key, Guide link; cleared NextDNS ID",
                PhoneSetup.formatChangeSummary(Arrays.asList("TMDB key", "Guide link"), Arrays.asList("NextDNS ID")), "what a save changed");
        equal("", PhoneSetup.formatChangeSummary(new ArrayList<String>(), null), "nothing changed: nothing said");

        // «»: nothing on the page or in its script stays in English
        Tr.use(new Tr.Source() {
            @Override public String text(int id, boolean english) { return english ? en.text(id, true) : "\u00ab" + en.text(id, true) + "\u00bb"; }
            @Override public String plural(int id, int count, boolean english) {
                return english ? en.plural(id, count, true) : "\u00ab" + en.plural(id, count, true) + "\u00bb";
            }
            @Override public java.util.Locale locale() { return java.util.Locale.ENGLISH; }
        });
        try {
            List<String> english = new ArrayList<>();
            for (String p : new String[] {PhoneSetup.page("t0k", "", "", "", "", false, false, "", "", PhoneSetup.homeCard("x", "y", "z", "x", false)),
                    PhoneSetup.page("t0k", PhoneSetup.maskSecret("0123456789abcdef0123456789abcdef"), "x", "y", "z", true, true, "", "", ""),
                    PhoneSetup.expiredPage()}) {
                String shown = p.replaceAll("(?s)<style>.*?</style>", "").replaceAll("(?s)<script>.*?</script>", "")
                        .replaceAll("(?s)<script>.*$", "").replaceAll("</?b>|<a [^>]*>|</a>", ""); // a sentence is read whole
                java.util.regex.Matcher m = java.util.regex.Pattern.compile(">([^<]+)<|placeholder='([^']*)'").matcher(shown);
                while (m.find()) {
                    String t = (m.group(1) != null ? m.group(1) : m.group(2)).trim();
                    if (t.isEmpty() || t.startsWith("\u00ab") || t.startsWith("\u2713 \u00ab") || t.equals("\u00b7")) continue;
                    if (Arrays.asList("Vesper Home", "API Key", "manifest.json", "Copy link", "my.nextdns.io",
                            "Settings \u2192 API \u2192 Create \u2192 Developer", "your-worker.workers.dev", "https://\u2026/manifest.json", "123456",
                            "x", "y", "z").contains(t)) continue;
                    english.add(t);
                }
            }
            equal("[]", english.toString(), "every text on the page and the expired page follows the TV's language");
            String t = PhoneSetup.scriptTexts();
            java.util.regex.Matcher v = java.util.regex.Pattern.compile("[:\\[,]\"([^\"]*)\"").matcher(t);
            List<String> plain = new ArrayList<>();
            int n = 0;
            while (v.find()) {
                n++;
                if (!v.group(1).startsWith("\u00ab")) plain.add(v.group(1));
            }
            truth(n > 60 && plain.isEmpty(), "every message of the script follows the TV's language " + plain);
            truth(t.contains("profilesOff:\"\u00abProfiles are off on this TV. Add one on the TV under \u00abSettings\u00bb \u2192 \u00abProfiles\u00bb,"),
                    "a place on the TV is named in the TV's language too");
            equal("\u00abSaved \u00abTMDB key\u00bb; cleared \u00abGuide link\u00bb\u00bb",
                    PhoneSetup.formatChangeSummary(Arrays.asList(Tr.s(R.string.ps_f_tmdb)), Arrays.asList(Tr.s(R.string.ps_f_guide))),
                    "what a save changed, in the TV's language");
            equal("\u00abSaved (\u2026cdef)\u00bb", PhoneSetup.maskSecret("0123456789abcdef0123456789abcdef"), "a saved key's mark");
            truth(PhoneSetup.validateTmdbKeyFormat("short").startsWith("\u00ab"), "a key's format message");
        } finally {
            Tr.use(en);
        }

        // a careless (or hostile) translation: markup, quotes and a closing script tag stay text
        Tr.use(new Tr.Source() {
            @Override public String text(int id, boolean english) {
                return english || id == R.string.tr_language ? en.text(id, true) : "<img src=x onerror=alert(1)>'\"</script>" + en.text(id, true);
            }
            @Override public String plural(int id, int count, boolean english) {
                return english ? en.plural(id, count, true) : "</script>'" + en.plural(id, count, true);
            }
            @Override public java.util.Locale locale() { return java.util.Locale.ENGLISH; }
        });
        try {
            String bad = PhoneSetup.page("t0k", "", "", "", "", false, false, "", "", PhoneSetup.homeCard("x", "y", "z", "x", false)) + PhoneSetup.expiredPage();
            truth(!bad.contains("<img") && count(bad, "</script>") == 2 && bad.contains("placeholder='&lt;img src=x onerror=alert(1)&gt;&#39;&quot;"),
                    "a translation's markup and quotes are shown as text, never run, and can't end an attribute or the script");
            truth(PhoneSetup.scriptTexts().contains("\\u003cimg src=x onerror=alert(1)\\u003e'\\\"\\u003c/script\\u003e"), "nor a script text");
        } finally {
            Tr.use(en);
        }

        String src = readSource("PhoneSetup.java");
        int p0 = src.indexOf("\"</script><script>\""), p1 = src.indexOf("static final String MARK1", p0);
        truth(p0 > 0 && p1 > p0, "the page's script is found");
        java.util.regex.Matcher js = java.util.regex.Pattern.compile("'[A-Z][a-z]+[ !.,\u2026][^']*'").matcher(src.substring(p0, p1));
        truth(!js.find(), "the page's script writes no message in English (T has them all)");
        truth(!java.util.regex.Pattern.compile("(emit|emitStatus|errors\\.add|notes\\.add|updated\\.add|cleared\\.add)\\(\"[A-Za-z]").matcher(src).find()
                && !src.contains("{\\\"error\\\":\\\""), "what the TV says and answers comes from the texts");
        List<String> left = new ArrayList<>();
        for (String line : file("launcher/tests/texts-to-move.tsv").split("\n")) {
            if (line.startsWith("move\tPhoneSetup.")) left.add(line);
        }
        equal(new ArrayList<String>(), left, "nothing of Phone setup's is still to move");
    }

    /**
     * My playlist through strings.xml (1.7.0): why a playlist or its guide can't load and its channel counts come
     * from the texts; a guide that broke off before is still known when its note was saved in another language or by
     * 1.6; a reason put inside a sentence starts small, except in German; the name of a nameless channel stays
     * "Channel N", as a channel's id is made from it (a language change mustn't lose its favourites).
     */
    private static void v170PlaylistMoveChecks(final HostText en) throws Exception {
        equal("1 channel", Tr.n(R.plurals.pl_channels, 1), "one channel");
        equal("155 channels", Tr.n(R.plurals.pl_channels, 155), "155 channels");
        equal("20 with guide", Tr.n(R.plurals.pl_with_guide, 20), "how many have a guide");
        equal("The server answered HTTP 403 (check your login or subscription)", Tr.s(R.string.pl_http_login, 403), "a login problem");
        String cut = "It broke off before the end, so some channels may be missing; it tries again in a few hours";
        truth(Playlist.said(cut, R.string.pl_guide_cut) && !Playlist.said(cut, R.string.pl_guide_cut_again)
                && !Playlist.said("", R.string.pl_guide_cut) && !Playlist.said(null, R.string.pl_guide_cut), "a saved note is known by its text");
        equal("the TV is offline right now", Tr.lowerFirst("The TV is offline right now"), "a reason inside a sentence starts small");
        equal("TV off", Tr.lowerFirst("TV off"), "a word like TV keeps its capitals");
        truth(Tr.lowerFirst(null) == null && "A".equals(Tr.lowerFirst("A")), "nothing, or one letter, as it is");
        truth(looksShown("The secure connection failed (if your provider only works over plain HTTP, use http://)", null)
                && !looksShown("https://example.com/list.m3u?user=a", null), "a sentence with an address in it is still a sentence");

        final String[] lang = {"nl"};
        Tr.use(new Tr.Source() {
            @Override public String text(int id, boolean english) {
                if (english) return en.text(id, true);
                if (id == R.string.tr_language) return lang[0];
                return "«" + en.text(id, true) + "»";
            }
            @Override public String plural(int id, int count, boolean english) {
                return english ? en.plural(id, count, true) : "«" + en.plural(id, count, true) + "»";
            }
            @Override public java.util.Locale locale() { return new java.util.Locale(lang[0]); }
        });
        try {
            truth(Playlist.said("«" + cut + "»", R.string.pl_guide_cut), "a note saved in the TV's language is known");
            truth(Playlist.said(cut, R.string.pl_guide_cut), "and one 1.6 saved in English");
            truth(!Playlist.said("«It's too big to read in full, so some channels may be missing»", R.string.pl_guide_cut),
                    "another note isn't taken for it");
            equal("«3 channels»", Tr.n(R.plurals.pl_channels, 3), "the count in the TV's language");
            equal("de tv staat uit", Tr.lowerFirst("De tv staat uit"), "Dutch: small inside a sentence");
            lang[0] = "de";
            equal("Der Fernseher ist offline", Tr.lowerFirst("Der Fernseher ist offline"), "German keeps its capital");
        } finally {
            Tr.use(en);
        }

        String pl = readSource("Playlist.java"), guide = readSource("GuideActivity.java"), settings = readSource("SettingsActivity.java");
        java.util.regex.Pattern english = java.util.regex.Pattern.compile("new Failure\\(\"|why = \"|d channels\"|(with guide|no guide|guide: )\"");
        truth(!english.matcher(pl.replaceAll("(?s)/\\*.*?\\*/", "")).find(),
                "no reason or count of Playlist's written in English (its comments may quote them)");
        truth(pl.contains("static final int NAME = R.string.set_livetv_playlist;") && count(guide, "Tr.t(Playlist.NAME)") == 2
                && count(settings, "Tr.t(Playlist.NAME)") == 1 && !guide.contains("Playlist.SRC, Playlist.NAME"),
                "the playlist is named by Settings' text, wherever it's named");
        truth(!pl.contains("private static String lower(") && !readSource("PhoneSetup.java").contains("private static String lowerFirst("),
                "one way to put a reason inside a sentence: Tr.lowerFirst");
        truth(readSource("PlaylistParser.java").contains(": \"Channel \" + (res.channels.size() + 1);"), "a nameless channel's name stays as its id");
        List<String> left = new ArrayList<>();
        for (String line : file("launcher/tests/texts-to-move.tsv").split("\n")) {
            if (line.startsWith("move\tPlaylist")) left.add(line);
        }
        equal(new ArrayList<String>(), left, "nothing of Playlist's is still to move");
    }

    /**
     * Add-ons through strings.xml (1.7.0): what one is used for, how it is doing and why one can't be added come from
     * the texts. A translated "(link hidden)" can't break the link filter, whatever it holds ($ and \ included).
     */
    /** 1.7.0 (a Reddit ask, 14 Dec): hide Home's HDMI button; the TV's own settings one press away. */
    private static void v170HdmiTvSettingsChecks() throws Exception {
        // The switch only where there are HDMI inputs, also in search; a device can be several things at once
        equal("layout.hdmi", firstHit("hdmi button", "hdmi"), "a TV with HDMI inputs finds the switch");
        equal("layout.hdmi", firstHit("hdmi button", "xgimi hdmi"), "a projector too");
        truth(!"layout.hdmi".equals(firstHit("hdmi button", "")) && !"layout.hdmi".equals(firstHit("hdmi button", "shield")),
                "a box without inputs doesn't (a Shield, a Chromecast)");
        equal("device.power", firstHit("power button", "xgimi hdmi"), "a projector-only row still shows on a projector that has more traits");
        equal("device.remote", firstHit("netflix", "shield hdmi"), "netflix finds Remote buttons on a Shield with HDMI traits too");
        truth(SettingsIndex.check(searchAll(), new java.util.HashSet<>(java.util.Arrays.asList("look", "spotlight", "layout", "livetv",
                "sources", "device", "backup", "profiles", "setup", "rail"))).stream().noneMatch(b -> b.endsWith(": only")),
                "hdmi is a kind of device the index knows");
        equal("b", Backup.Policy.expectedType(U.P_HDMI_BUTTON), "the switch is in backups, as a yes or no");
        truth(!java.util.Arrays.asList(Profiles.PERSONAL_BOOLEANS).contains(U.P_HDMI_BUTTON), "and the same for every profile: it's about this TV");
        String home = readSource("HomeActivity.java"), settings = readSource("SettingsActivity.java");
        truth(home.contains("showHdmi = prefs.getBoolean(U.P_HDMI_BUTTON, true) && hasHdmiInput(this);")
                && home.contains("|| U.P_APPS_FIRST.equals(key) || U.P_CINEMA_DOCK.equals(key) || U.P_HDMI_BUTTON.equals(key)) {"),
                "Home shows the button unless it's switched off, and rebuilds its top bar when the switch changes");
        truth(settings.contains("if (HomeActivity.hasHdmiInput(this)) toggle(SettingsIndex.HDMI, U.P_HDMI_BUTTON, true);")
                && settings.contains("return HomeActivity.hasHdmiInput(this) ? (kind + \" hdmi\").trim() : kind;"),
                "Settings shows the switch, and search finds it, where Home could show the button");
        // The TV's own settings: at the foot of Settings' rail, above Sleep, and a hold on Home's gear
        truth(ordered(settings, "railSystemBtn = buildRailSystemButton();", "railFooter.addView(railSystemBtn,",
                "railSleepBtn = buildRailSleepButton();", "railFooter.addView(railSleepBtn,"), "the rail's foot: the TV's settings, then Sleep");
        truth(ordered(settings, "if (railSystemBtn != null) railFocusOrder.add(railSystemBtn);", "railFocusOrder.add(railSleepBtn);"),
                "Up from Sleep reaches it, Down from it reaches Sleep");
        String sys = cut(settings, "private View buildRailSystemButton() {", "\n    }\n");
        truth(sys.contains("row.setOnClickListener(v -> Apps.start(this, new Intent(Settings.ACTION_SETTINGS)));")
                && sys.contains("final String name = systemSettingsName();") && sys.contains("Tr.s(R.string.rail_system_help, systemSettingsHelp())"),
                "it opens Android's settings, named as this TV names them, from the rail footer");
        truth(!cut(settings, "private void buildDevice() {", "\n    }\n").contains("action(systemSettingsName(),"),
                "1.8.0: no duplicate System settings row on Device & remote (it lives in the rail footer)");
        truth(home.contains("settingsBtn.setOnLongClickListener(v -> {\n            openQuickMenu();\n            return true;"),
                "holding OK on Home's gear opens the quick menu, whose last row is the TV's settings (1.8.0)");
        // 1.8.0, seen in the emulator: Android gives a new screen's first focus to its topmost button, the Profiles
        // card, so Settings opened on Profiles each time and forgot the page you left
        String opening = cut(settings, "@Override protected void onCreate(", "\n    }\n");
        truth(ordered(opening, "buildRail();", "selectCategory(page, false);", "\n        focusRailCategory(page);\n", "if (back != null) {"),
                "opening Settings puts focus on its page's own row before the screen shows");
        equal(1, count(settings, "wireRailCategory(card, profilesCategory());") , "the card with a face");
        equal(1, count(settings, "wireRailCategory(solo, profilesCategory());"), "and the one without profiles");
        equal(1, count(settings, "wireRailCategory(row, c);"), "work like every page's row in the rail");
        equal("Display, sound, network and apps. Also: hold OK on the gear on Home",
                Tr.s(R.string.rail_system_help, Tr.s(R.string.set_device_system_help)), "the rail row's help");
    }

    /** 1.7.0: what the free test on the Shield (14 Dec, beta.2) found. */
    /** 1.7.0: three small asks from Reddit (a fuller dock, Live TV opening an app, which apps fill in). */
    /** The two translation reviews (Gemini, Codex) reconciled: the shared decisions and the English fixes they asked for. */
    /** 1.7.0: over Home, Settings' panel floats over Home's picture blurred and veiled, not over a second sharp Home. */
    private static void v170BehindSettingsChecks() throws Exception {
        truth(SettingsActivity.BehindHome.blurs(true, true), "Home behind, a blurred copy: blurred Home");
        truth(!SettingsActivity.BehindHome.blurs(false, true), "another app behind (a remote button opened Settings): that app shows, lightly dimmed");
        truth(!SettingsActivity.BehindHome.blurs(true, false), "no blurred copy yet: the light dim");
        truth(!SettingsActivity.BehindHome.blurs(false, false), "neither: the light dim");
        int veil = SettingsActivity.BehindHome.VEIL >>> 24;
        truth(veil >= 0x66 && veil <= 0xB3, "the veil calms the picture but keeps it there: alpha " + veil);

        String settings = readSource("SettingsActivity.java"), home = readSource("HomeActivity.java");
        String create = cut(settings, "@Override protected void onCreate(Bundle b) {", "// -------- Left Navigation Rail --------");
        truth(ordered(create, "behind = new BehindHome(this);", "root.addView(behind, new FrameLayout.LayoutParams(U.MATCH, U.MATCH));",
                "Glass.register(behind);", "sheet = U.row(this);"), "it's the first thing in Settings, under the panel, and redraws with each new blurred copy");
        truth(!create.contains("Ui.gradient(this, GradientDrawable.Orientation.RIGHT_LEFT, 0x4204060B"), "the old light dim is only the fallback now");
        String draw = cut(settings, "@Override protected void onDraw(android.graphics.Canvas c) {", "\n        }\n    }");
        truth(ordered(draw, "Bitmap bl = Glass.latestBlurred();", "boolean blur = blurs(HomeActivity.onScreen(), bl != null && !bl.isRecycled());",
                "float l = blur ? level : 0f;", "if (l > 0f) {", "paint.setAlpha(Math.round(255 * l));", "c.drawBitmap(bl, null, dst, paint);",
                "c.drawColor(veilAt(l));", "if (l < 1f) {", "light.setAlpha(Math.round(255 * (1f - l)));", "light.draw(c);"),
                "the blurred copy drawn full size, then the veil, as far as the blur level goes; the light dim for the rest");

        // Gemini's final 1.7.0 review, P3-6: on Look & theme ("Live preview") the blur steps aside so Home shows through
        truth(SettingsActivity.BehindHome.levelFor(true) == 0f && SettingsActivity.BehindHome.levelFor(false) == 1f,
                "the live-preview page shows Home through; every other page keeps the blur");
        truth(SettingsActivity.BehindHome.veilAt(1f) == SettingsActivity.BehindHome.VEIL, "blurred: the whole veil");
        truth(SettingsActivity.BehindHome.veilAt(0f) == (SettingsActivity.BehindHome.VEIL & 0xFFFFFF), "Home showing through: no veil, same colour");
        int half = SettingsActivity.BehindHome.veilAt(0.5f) >>> 24;
        truth(Math.abs(half - veil / 2) <= 1 && (SettingsActivity.BehindHome.veilAt(0.5f) & 0xFFFFFF) == (SettingsActivity.BehindHome.VEIL & 0xFFFFFF),
                "halfway: half the veil (" + half + ")");
        truth(SettingsActivity.BehindHome.veilAt(3f) == SettingsActivity.BehindHome.VEIL && SettingsActivity.BehindHome.veilAt(-1f) == (SettingsActivity.BehindHome.VEIL & 0xFFFFFF),
                "a level out of range is held to 0..1");
        truth(SettingsActivity.BehindHome.PEEK_WAIT_MS >= 200 && SettingsActivity.BehindHome.PEEK_WAIT_MS <= 800,
                "the rail passing Look & theme doesn't flash Home: it waits " + SettingsActivity.BehindHome.PEEK_WAIT_MS + " ms");
        truth(SettingsActivity.BehindHome.FADE_MS > 0 && SettingsActivity.BehindHome.FADE_MS <= 400, "and then steps aside quickly");
        String prev = cut(settings, "void preview(boolean previewPage, boolean reducedMotion) {", "\n        }\n");
        truth(ordered(prev, "this.reducedMotion = reducedMotion;", "removeCallbacks(toPreview);", "float to = levelFor(previewPage);",
                "if (!placed) {", "level = to;", "} else if (to < level) {", "postDelayed(toPreview, PEEK_WAIT_MS);", "} else {", "fadeTo(to);"),
                "opening Settings sets it; stepping aside waits; the blur comes back at once");
        truth(ordered(cut(settings, "private void fadeTo(float to) {", "\n        }\n"), "stopFade();", "if (reducedMotion || level == to) {", "level = to;"),
                "Reduced motion: no fade, it simply changes");
        truth(ordered(cut(settings, "@Override protected void onDetachedFromWindow() {", "\n        }"), "removeCallbacks(toPreview);", "stopFade();"),
                "nothing keeps running once Settings is gone");
        truth(ordered(cut(settings, "private void updatePeekMode() {", "\n    }"), "peekBadge.setVisibility(wantPeek ? View.VISIBLE : View.GONE);",
                "if (behind != null) behind.preview(wantPeek, prefs.getBoolean(U.P_REDUCED_MOTION, false));"),
                "every page change tells the backdrop whether it's the live-preview page");

        // Gemini's final 1.7.0 review, P2-1: Home rebuilding behind Settings forgets only its own glass, not Settings'
        truth(Glass.keepOnRebuild(false, false), "another screen's view (Settings' backdrop and panel) stays");
        truth(!Glass.keepOnRebuild(false, true), "Home's own old view goes");
        truth(!Glass.keepOnRebuild(true, false) && !Glass.keepOnRebuild(true, true), "a view that's gone goes");
        String glass = readSource("Glass.java");
        truth(ordered(cut(glass, "static void clearHosts(android.content.Context owner) {", "\n    }"),
                "View v = it.next().get();", "if (!keepOnRebuild(v == null, v != null && ownedBy(v.getContext(), owner))) it.remove();"),
                "Glass drops only the rebuilding screen's views");
        truth(!glass.contains("hosts.clear()"), "nothing empties the whole list any more");
        truth(home.contains("Glass.clearHosts(this);") && !home.contains("Glass.clearHosts();"), "Home passes itself");
        truth(ordered(cut(glass, "private static boolean ownedBy(", "\n    }"), "if (c == owner) return true;",
                "if (!(c instanceof android.content.ContextWrapper)) return false;", "c = ((android.content.ContextWrapper) c).getBaseContext();"),
                "a view made with a themed wrapper around Home still counts as Home's");
        truth(settings.contains("new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)"), "scaled up smoothly, so it reads as a blur");
        truth(ordered(cut(settings, "@Override protected void onResume() {", "\n    }"), "super.onResume();", "if (behind != null) behind.invalidate();"),
                "back in front, it looks again at what's behind");
        truth(ordered(cut(home, "@Override protected void onStart() {", "\n    }"), "started = true;", "startedCopy = new java.lang.ref.WeakReference<>(this);"),
                "Home notes the copy that's on screen");
        truth(cut(home, "static boolean onScreen() {", "\n    }").contains("return h != null && h.started && !h.isFinishing();"),
                "on screen means started: a Home stopped behind another app doesn't count");

        // Gemini's final 1.7.0 review, P2-2: a Netflix button pressed while the Shield sleeps only wakes it
        truth(Remap.NOTHING.equals(Remap.netflixJobAtPress(true, true, "app:com.example.tv")), "Settings asking: Netflix coming up is undone");
        truth(Remap.NOTHING.equals(Remap.netflixJobAtPress(true, false, null)), "Settings asking, whatever else");
        truth("app:com.example.tv".equals(Remap.netflixJobAtPress(false, true, "app:com.example.tv")), "awake: the button's job, over Netflix if it comes up");
        truth(Remap.netflixJobAtPress(false, false, "app:com.example.tv") == null, "asleep: nothing of ours, the button does what it always did");
        truth(Remap.netflixJobAtPress(false, true, null) == null, "awake, no job: nothing of ours either");
        truth(Remap.afterNetflixButton(Remap.NETFLIX_APP, 1500, Remap.netflixJobAtPress(false, false, "app:com.example.tv"), false, 0, false) == Remap.AFTER_NONE,
                "the Shield wakes into Netflix after a sleeping press: Vesper leaves it alone");
        truth(Remap.afterNetflixButton(Remap.NETFLIX_APP, 1500, Remap.netflixJobAtPress(false, true, "app:com.example.tv"), false, 0, false) == Remap.AFTER_JOB,
                "awake, Netflix comes up anyway: the job, over it");
        truth(readSource("HomeButtonService.java").contains(
                "netflixJob = Remap.netflixJobAtPress(ask != null, screenOn(), Remap.current.get(KeyEvent.KEYCODE_BUTTON_12));"),
                "the service asks whether the TV is awake at the press");

        // Gemini's final 1.7.0 review, P3-5: a link refused at once also waits for an older player to let go first
        truth(ordered(cut(readSource("LiveVideo.java"), "} catch (Exception e) {", "\n        }\n    }"),
                "if (Surfaces.retry(releasing, freshTried)) {", "waitForRelease();", "return;", "state = ERROR;",
                "if (onError != null) onError.onError(mp, MediaPlayer.MEDIA_ERROR_UNKNOWN, 0);"),
                "an open that fails at once waits like an error that comes later, then reports");
    }

    /** Codex's last review of 1.7.0 (beta.8, 2ebd0cd): F1, F2, F4, F5, F6, F7, and F3 as 1.6.1 did it. */
    private static void v170CodexLastChecks() throws Exception {
        String settings = readSource("SettingsActivity.java");
        // F1: every path to the Accessibility guide stops on a Fire TV and explains instead
        truth(ordered(cut(settings, "private void openGuidedAccessibility() {", "\n    }"), "if (fireTv()) {", "fireTvHomeButton();", "return;",
                "glassMenu.show(Tr.s(R.string.a11y_title),", "openAccessibility();"), "the shared guide says what a Fire TV can't do before it would open Accessibility");
        String checklist = cut(settings, "private void buildSetupChecklist() {", "\n    }");
        truth(ordered(checklist, "final boolean fireTv = fireTv();",
                "action(Tr.s(R.string.check_3), fireTv ? getString(R.string.homebtn_firetv_help) : Tr.s(R.string.check_3_help),",
                "() -> fireTv ? getString(R.string.homebtn_firetv_value) : vesperA11yOn() ? Tr.s(R.string.check_on) : Tr.s(R.string.check_turn_on),",
                "this::openGuidedAccessibility);"), "the checklist's Home button step reads as on Device & storage on a Fire TV");
        truth(SettingsActivity.homeButtonStepDone(true, false) && SettingsActivity.homeButtonStepDone(false, true) && SettingsActivity.homeButtonStepDone(true, true),
                "the step is done with the service on, and settled on a Fire TV");
        truth(!SettingsActivity.homeButtonStepDone(false, false), "elsewhere it waits for the service");
        truth(cut(settings, "private int setupDoneCount() {", "\n    }").contains("if (homeButtonStepDone(vesperA11yOn(), fireTv())) n++;"),
                "the count uses it, so a Fire TV doesn't open Settings on the checklist for a step it can't take");
        equal("setup", SettingsActivity.initialCategory(false, null, 2, "look"), "two steps left: the checklist, as before");
        equal("look", SettingsActivity.initialCategory(false, null, 3, "look"), "a Fire TV with its key and Continue watching: where it left off");
        String devHelp = cut(settings, "private String deviceHelp(SettingsIndex.Def d) {", "\n    }");
        truth(ordered(devHelp, "boolean fire = fireTv();",
                "if (d == SettingsIndex.HOME_SCREEN && fire) return getString(R.string.homebtn_firetv_help);",
                "if (d == SettingsIndex.REMOTE && remoteHelp(fire, vesperA11yOn())) return getString(R.string.remote_firetv_help);",
                "if (d == SettingsIndex.SCREENSAVER && amazonAmbientHere()) return getString(R.string.screensaver_firetv_help);",
                "if (d == SettingsIndex.UNINSTALL && fire) return getString(R.string.uninstall_firetv_help);", "return null;"),
                "one place knows a Fire TV's help lines");
        truth(cut(settings, "private String rowHelp(SettingsIndex.Def d) {", "\n    }").contains(
                "String own = deviceHelp(d);\n        return own != null ? own : d.help();"), "a row asks deviceHelp first, as Search does");
        for (String row : new String[] {"HOME_SCREEN", "REMOTE", "SCREENSAVER", "UNINSTALL"})
            truth(settings.contains("action(SettingsIndex." + row + ".title(), rowHelp(SettingsIndex." + row + "),"), "the " + row + " row shows it");
        truth(cut(settings, "private CharSequence resultText(SettingsIndex.Def d) {", "\n    }").contains(
                "else if (deviceHelp(d) != null) detail = dot(findCategory(d.cat).label, deviceHelp(d));"), "and Search shows the same line");
        // F2: a cached service page in another language is made again
        long now = 50_000_000L;
        truth(Streaming.Mem.fresh(now - 1000, "en", "en", now), "same language, an hour old: shown again");
        truth(!Streaming.Mem.fresh(now - 1000, "en", "nl", now), "the TV's language changed: made again, so the headings follow");
        truth(!Streaming.Mem.fresh(now - 1000, null, "en", now), "no language noted: made again");
        truth(!Streaming.Mem.fresh(now - 6 * 3600_000L, "en", "en", now) && Streaming.Mem.fresh(now - 6 * 3600_000L + 1, "en", "en", now), "six hours, as before");
        truth(!Streaming.Mem.fresh(null, "en", "en", now), "nothing stored");
        String st = readSource("Streaming.java");
        truth(ordered(cut(st, "static void load(Context c, final String key, final Cb cb) {", "\n    }"),
                "hit = mem.get(key);", "at = memAt.get(key);", "madeIn = memLang.get(key);"), "load reads the language the page was made in, not today's");
        truth(cut(st, "static void load(Context c, final String key, final Cb cb) {", "\n    }").contains(
                "if (hit != null && Mem.fresh(at, madeIn, textLanguage(), System.currentTimeMillis())) { cb.done(hit); return; }"), "load asks fresh()");
        String sync = cut(st, "static List<Row> loadSync(Context c, String key) {", "\n    }");
        truth(ordered(sync, "final String langAtStart = textLanguage();", "final String langNow = textLanguage();",
                "if (!rows.isEmpty() && langNow.equals(langAtStart)) {", "memLang.put(key, langNow);"),
                "a page made while the language changed is shown once, never kept");
        truth(cut(st, "static void clearMemCache() {", "\n    }").contains("memLang.clear();"), "a cache clear forgets the languages too");
        truth(cut(st, "private static String textLanguage() {", "\n    }").contains("return Tr.locale().toLanguageTag();"),
                "the language the texts are in (English on a TV Vesper doesn't speak)");
        // F3: as in 1.6.1, a Netflix press that wakes a Shield with Netflix off and quiet mode on bounces the store page
        truth(Remap.afterNetflixButton(Remap.PLAY_STORE, 1500, Remap.netflixJobAtPress(false, false, "app:com.example.tv"), false, 0, true) == Remap.AFTER_BACK,
                "asleep, quiet mode: the store page goes back, as 1.6.1 did (the button does what it always did)");
        truth(Remap.afterNetflixButton(Remap.PLAY_STORE, 1500, Remap.netflixJobAtPress(false, false, null), false, 0, false) == Remap.AFTER_NONE,
                "asleep, quiet mode off: left alone");
        // F4: What's new promises a Fire TV only what it can do
        equal(WhatsNew.ITEMS.length, WhatsNew.items(false).length, "other TVs: every highlight");
        WhatsNew.Item[] fire = WhatsNew.items(true);
        equal(WhatsNew.ITEMS.length, fire.length, "a Fire TV: the same (1.8.2's highlight promises nothing about turning the TV off)");
        for (WhatsNew.Item it : fire) truth(it.icon != Icon.MOON,
                "nothing about turning the TV off on a Fire TV: " + Tr.t(it.title));
        truth(fire.length > 0 && fire[0].title == R.string.wn_shelves_title, "the shelves lead there too");
        truth(readSource("WhatsNew.java").contains("final Item[] shown = items(SettingsActivity.isFireTv(android.os.Build.MANUFACTURER,")
                && !cut(readSource("WhatsNew.java"), "final Item[] shown = items(", "scroll.addView(grid,").contains("ITEMS["), "the card draws what items() picked");
        // F5: the changelog doesn't promise the screensaver never asks the network
        String log = file("CHANGELOG.md");
        truth(!log.contains("**No new requests:**") && log.contains("reusing what Home saved when it can (no new service or address)"),
                "the screensaver's sources, said as they are");
        // F6: French keeps its non-breaking space before a colon
        String fr = file("launcher/translations/values-fr/strings.xml");
        truth(!fr.contains(" :") && fr.contains("Fire TV\u00a0: elle"), "French colons never start a line on their own");
        // F7: the glossary ends cleanly
        truth(!file("launcher/translations/GLOSSARY.md").endsWith("\n\n"), "no blank line at the glossary's end");
    }

    /** What the 1.7.0 release says in the README, its guide pages and the changelog matches the app. */
    private static void v170ReleaseDocsChecks() throws Exception {
        String manifest = file("launcher/AndroidManifest.xml");
        String readme = file("README.md"), features = file("docs/features.md"), help = file("docs/help-and-privacy.md"), log = file("CHANGELOG.md");
        java.util.regex.Matcher vn = java.util.regex.Pattern.compile("android:versionName=\"([^\"]+)\"").matcher(manifest);
        truth(vn.find(), "the manifest has a version");
        String version = vn.group(1);
        boolean release = !version.contains("-");
        final String core = version.replaceFirst("-.*", ""), anchor = "#v" + core.replace(".", "");
        // a small update keeps the notes of the release before it (1.7.1 keeps 1.7.0's, as 1.6.1 kept 1.6.0's)
        equal(WhatsNew.RELEASE.replaceFirst("\\.\\d+$", ""), core.replaceFirst("\\.\\d+$", ""), "What's new is this line's: " + version);
        // the changelog says released only in a release build, and in progress only in a test build
        String section = cut(log, "## v" + core + "\n", "\n---\n");
        truth(log.contains("| [v" + core + "](" + anchor + ") |"), "the changelog's table has this version");
        truth(release ? !section.contains("In progress") && !log.contains("| [v" + core + "](" + anchor + ") | In progress")
                : section.contains("*In progress (" + version + "), not released yet*"), "the changelog's state matches " + version);
        for (String g : new String[] {features, help})
            truth(g.contains("Vesper Home " + core), "each guide page names this version");
        // the Fire TV command for advanced users names Vesper's real service
        truth(manifest.contains("android:name=\".HomeButtonService\"") && manifest.contains("package=\"com.vesper.home\""), "the service it names exists");
        // Copying a block must never switch off someone's screen reader (Codex's release review, R2): reading and writing
        // are two blocks, and what to do with a service that's already on comes before the block that writes
        String fire = cut(readme, "**Fire TV, for advanced users:**", "</details>");
        java.util.regex.Matcher fence = java.util.regex.Pattern.compile("(?s)```bash\n(.*?)\n```").matcher(fire);
        List<String> blocks = new ArrayList<>();
        while (fence.find()) blocks.add(fence.group(1));
        equal(Arrays.asList("adb shell settings get secure enabled_accessibility_services\nadb shell settings get secure accessibility_enabled",
                "adb shell settings put secure enabled_accessibility_services com.vesper.home/com.vesper.home.HomeButtonService\nadb shell settings put secure accessibility_enabled 1").toString(),
                blocks.toString(), "one block that only reads both settings, then one that writes them, naming Vesper's service");
        truth(ordered(fire, "write both answers down", blocks.get(0), "**Does the first answer name a service,**", "Skip the next block: it would switch that service off.",
                "FIRST_ANSWER:com.vesper.home/com.vesper.home.HomeButtonService`", "**Only if the first answer is `null` or empty:**", blocks.get(1),
                "**To undo,** put both answers back", "adb shell settings delete secure"), "the README keeps a service that's already on, and undoes both settings");
        truth(readme.contains("<a id=\"what-works-on-each-tv\"></a>") && features.contains("../README.md#what-works-on-each-tv")
                && help.contains("../README.md#what-works-on-each-tv"), "the guide pages point at the README's per-TV table");
        String table = cut(readme, "| | Android TV and Shield | Google TV | Fire TV |", "\n\n");
        String[][] fireTvCells = {{"Home, Search, Live TV, profiles, Settings", "Yes, opened as an app"}, {"Vesper’s menus in your language", "Yes"},
                {"The Home button opens Vesper", "No: Amazon keeps the Home button"}, {"Remote buttons with a job", "Not from the TV’s settings (see below)"},
                {"Turn off, sleep timer and Bedtime", "Not from the TV’s settings (see below)"},
                {"Ambient as the TV’s own screensaver", "No: Amazon’s Ambient Experience shows its own. Ambient still comes on over Vesper’s Home"}};
        List<String> said = new ArrayList<>(), meant = new ArrayList<>();
        for (String row : table.split("\n")) if (row.startsWith("| ") && !row.startsWith("| |")) {
            String[] cell = row.split(" \\| |^\\| | \\|$");
            said.add(cell[1] + " = " + cell[4]);
        }
        for (String[] c : fireTvCells) meant.add(c[0] + " = " + c[1]);
        equal(meant.toString(), said.toString(), "every row says plainly what a Fire TV can and can't do");
        // the dock's size, in words and in figures
        equal(10, Apps.DOCK_MAX, "the dock holds ten");
        truth(readme.contains("The dock holds up to ten apps.") && features.contains("up to 10 of your apps") && !readme.contains("eight apps"), "and the docs say so");
        // the languages the docs name are the ones the APK offers
        StringBuilder codes = new StringBuilder();
        for (String line : file("launcher/translations/OFFERED").split("\n"))
            if (!line.trim().isEmpty() && !line.trim().startsWith("#")) codes.append(line.trim()).append(' ');
        String offered = codes.toString().trim();
        for (String lang : new String[] {"Dutch", "French", "German", "Italian", "Spanish", "Portuguese", "Polish"})
            truth(readme.contains(lang) && features.contains(lang), "the docs name " + lang);
        equal("nl fr de it es pt pl", offered, "the seven the docs name are the seven offered");
        truth(!readme.contains("stay in English"), "the README no longer says the menus are English only");
    }

    private static void v170TranslationReviewChecks() throws Exception {
        // Help lines end without a full stop, in English and in every language (the glossary's voice rule)
        HostText en = HostText.read("launcher/res/values/strings.xml");
        List<String> helps = new ArrayList<>();
        for (String k : en.strings.keySet()) if (k.startsWith("set_") && k.endsWith("_help")) helps.add(k);
        helps.addAll(Arrays.asList("look_theme_help", "storage_card_help"));
        truth(helps.size() > 60, "the Settings help lines are found (" + helps.size() + ")");
        int seen = 0;
        for (String lang : new String[] {"", "nl", "fr", "de", "it", "es", "pt", "pl"}) {
            HostText t = lang.isEmpty() ? en : HostText.read("launcher/translations/values-" + lang + "/strings.xml");
            for (String k : helps) {
                String v = t.strings.get(k);
                if (v == null || v.isEmpty()) continue;
                seen++;
                boolean clock = v.trim().endsWith(" a. m.") || v.trim().endsWith(" p. m.");  // Spanish 1:00 p. m. is a time, not a full stop
                truth(clock || !v.trim().endsWith("."), (lang.isEmpty() ? "en" : lang) + " " + k + " ends without a full stop: " + v);
            }
        }
        truth(seen > 7 * 60, "help lines checked in every language (" + seen + ")");

        // The refresh row says 24 hours, not "every Daily"; the service page names the user's own player
        String settings = readSource("SettingsActivity.java");
        truth(cut(settings, "private void buildSpotlight() {", "\n    }").contains("Tr.n(R.plurals.hours, 12), Tr.n(R.plurals.hours, 24)});")
                && !settings.contains("R.string.daily"), "New titles every 24 hours");
        truth(!en.strings.containsKey("daily"), "the Daily text is gone");
        String service = readSource("ServiceActivity.java");
        truth(service.contains("kicker.setText(Tr.s(R.string.sv_streaming_on, U.playerLabel(this, U.playerPkg(this))));")
                && !service.contains("sv_streaming_on, \"Nuvio\""), "Streaming on <your player>, not always Nuvio");

        // A new language rebuilds Home (it keeps running through locale changes, so nothing else would redraw it)
        String home = readSource("HomeActivity.java");
        truth(ordered(home, "@Override public void onConfigurationChanged(android.content.res.Configuration c) {",
                "String now = c.getLocales().get(0).toLanguageTag();",
                "if (builtIn != null && !builtIn.equals(now) && !isFinishing()) recreate();"), "a language change builds Home again");
        // Every screen that keeps running through a language change (locale in its configChanges) rebuilds itself,
        // from the language it noted on its first line: the plain screen too, not only Home (Gemini prompt, 14 Dec).
        String mf = file("launcher/AndroidManifest.xml");
        java.util.regex.Matcher act = java.util.regex.Pattern.compile("<activity\\b[^>]*?android:name=\"\\.(\\w+)\"[^>]*>", java.util.regex.Pattern.DOTALL).matcher(mf);
        java.util.List<String> keepsRunning = new java.util.ArrayList<>();
        while (act.find()) {
            java.util.regex.Matcher cc = java.util.regex.Pattern.compile("android:configChanges=\"([^\"]*)\"").matcher(act.group());
            if (cc.find() && java.util.Arrays.asList(cc.group(1).split("\\|")).contains("locale")) keepsRunning.add(act.group(1));
        }
        truth(keepsRunning.contains("HomeActivity") && keepsRunning.contains("SafeActivity"),
                "Home and the plain screen keep running through a language change: " + keepsRunning);
        for (String a : keepsRunning) {
            String src = readSource(a + ".java");
            truth(ordered(src, "@Override public void onConfigurationChanged(android.content.res.Configuration c) {",
                    "String now = c.getLocales().get(0).toLanguageTag();",
                    "if (builtIn != null && !builtIn.equals(now) && !isFinishing()) recreate();"), a + " rebuilds when the language changes");
            truth(ordered(src, "super.onCreate(b);\n        builtIn = getResources().getConfiguration().getLocales().get(0).toLanguageTag();"),
                    a + " notes the language it's built in, right after super.onCreate");
        }
        truth(ordered(home, "super.onCreate(b);\n        builtIn = getResources().getConfiguration().getLocales().get(0).toLanguageTag();",
                "if (strayCopy()) return;"), "Home knows the language it was built in, from its first line");
        truth(file("launcher/AndroidManifest.xml").contains("fontScale|locale|layoutDirection"), "Home still keeps running for other changes");

        // One title is "Serie", the choice of what to show "Serien": English says Series for both, two texts
        String kinds = readSource("HomeActivity.java") + readSource("DetailsSheet.java") + readSource("ServiceActivity.java");
        int one = kinds.split("\\? Tr\\.s\\(R\\.string\\.one_series\\) : Tr\\.s\\(R\\.string\\.film\\)", -1).length - 1;
        equal(4, one, "one title's kind is the singular, beside Film");
        truth(!kinds.contains("R.string.series)"), "no single title says the plural");
        truth(readSource("SettingsActivity.java").contains("Tr.s(R.string.films), Tr.s(R.string.series)}")
                && readSource("Addons.java").contains("Tr.s(R.string.series) : Tr.s(R.string.films)"), "lists of titles keep the plural");
        equal("Serie", HostText.read("launcher/translations/values-de/strings.xml").strings.get("one_series"), "de: Serie · 2014");

        // The Settings header has two short lines beside the version: one long word ("VESPER-EINSTELLUNGEN") broke
        // mid-word on the TV, so every word must fit a line (13 capitals do, 16 don't)
        for (String lang : new String[] {"", "nl", "fr", "de", "it", "es", "pt", "pl"}) {
            String brand = lang.isEmpty() ? HostText.read("launcher/res/values/strings.xml").strings.get("rail_brand")
                    : HostText.read("launcher/translations/values-" + lang + "/strings.xml").strings.get("rail_brand");
            int longest = 0;
            for (String w : brand.split(" ")) longest = Math.max(longest, w.length());
            truth(longest <= 14, "Settings header words fit a line in " + (lang.isEmpty() ? "en" : lang) + ": " + brand);
        }
        equal("fim às %s", HostText.read("launcher/translations/values-pt/strings.xml").strings.get("hm_done_by"),
                "pt: Termina em 21min · fim às 16:15, not ends twice");

        // Decisions both reviews agreed on
        equal("OK", HostText.read("launcher/translations/values-es/strings.xml").strings.get("ok"), "es: the button says OK, like the remote");
        equal("Feliz Dia de São Valentim", HostText.read("launcher/translations/values-pt/strings.xml").strings.get("at_valentine"),
                "pt: 14 February isn't Brazil's Dia dos Namorados (12 June)");
        HostText nl = HostText.read("launcher/translations/values-nl/strings.xml");
        // "Uit België", not "Herkomst: België" (15 Dec), with the article where Dutch needs one
        equal("Uit %s", nl.strings.get("st_from_country"), "nl: Uit België");
        final HostText dutch = nl, english = HostText.read("launcher/res/values/strings.xml");
        Tr.use(new Tr.Source() {
            @Override public String text(int id, boolean en) { return id == R.string.st_from_country && !en ? dutch.strings.get("st_from_country") : id == R.string.tr_language && !en ? "nl" : english.text(id, en); }
            @Override public String plural(int id, int count, boolean en) { return english.plural(id, count, en); }
            @Override public java.util.Locale locale() { return new java.util.Locale("nl", "BE"); }
        });
        try {
            String[][] from = {{"BE", "Uit België"}, {"NL", "Uit Nederland"}, {"FR", "Uit Frankrijk"}, {"DE", "Uit Duitsland"}, {"IN", "Uit India"}, {"be", "Uit België"},
                    {"GB", "Uit het Verenigd Koninkrijk"}, {"PH", "Uit de Filipijnen"}, {"AE", "Uit de Verenigde Arabische Emiraten"}, {"DO", "Uit de Dominicaanse Republiek"}};
            for (String[] f : from) equal(f[1], Streaming.LocaleCfg.fromLabel(f[0]), "nl: " + f[1]);
            for (String v : Streaming.LocaleCfg.REGION_VALUES) equal("GB".equals(v) ? "het " : "US".equals(v) ? "de " : "", Streaming.LocaleCfg.dutchArticle(v), "the article of every region in the list: " + v);
            for (String r : java.util.Locale.getISOCountries()) {
                String name = new java.util.Locale("", r).getDisplayCountry(new java.util.Locale("nl"));
                if (name.startsWith("Verenigde ") || name.endsWith("Republiek") || (name.endsWith("eilanden") && !name.contains(" en ")))
                    equal("de ", Streaming.LocaleCfg.dutchArticle(r), "de " + name);
            }
            equal("", Streaming.LocaleCfg.dutchArticle(null), "no region, no article");
            // the article is Dutch's alone: every other language keeps its own sentence round the bare name
            for (String lang : new String[] {"en", "fr", "de", "it", "es", "pt", "pl"}) {
                final HostText own = "en".equals(lang) ? english : HostText.read("launcher/translations/values-" + lang + "/strings.xml");
                final String tag = lang;
                Tr.use(new Tr.Source() {
                    @Override public String text(int id, boolean en) { return id == R.string.st_from_country && !en ? own.strings.get("st_from_country") : id == R.string.tr_language && !en ? tag : english.text(id, en); }
                    @Override public String plural(int id, int count, boolean en) { return english.plural(id, count, en); }
                    @Override public java.util.Locale locale() { return new java.util.Locale(tag); }
                });
                for (String r : new String[] {"GB", "US", "PH", "BE"}) {
                    equal(own.strings.get("st_from_country").replace("%s", Streaming.LocaleCfg.countryPhrase(r)), Streaming.LocaleCfg.fromLabel(r), lang + ": no Dutch article before " + r);
                }
            }
        } finally {
            Tr.use(english);
        }
        equal("Paese: %s", HostText.read("launcher/translations/values-it/strings.xml").strings.get("st_from_country"), "it: no 'Da Stati Uniti'");
        equal("Téléphone et sauvegarde", HostText.read("launcher/translations/values-fr/strings.xml").strings.get("sec_phone_backup"),
                "fr: the phone stays in the heading");
    }

    private static void v170RedditAskChecks() throws Exception {
        // Live TV opens: Vesper's guide, or a chosen app that's still on the TV
        java.util.Set<String> onTv = new java.util.HashSet<>(Arrays.asList("com.iptv.player", "com.vesper.home"));
        java.util.function.Predicate<String> has = onTv::contains;
        equal(null, Apps.liveTvApp("", "com.vesper.home", has), "nothing chosen: Vesper's guide");
        equal(null, Apps.liveTvApp(null, "com.vesper.home", has), "never set: Vesper's guide");
        equal("com.iptv.player", Apps.liveTvApp("com.iptv.player", "com.vesper.home", has), "a chosen app on the TV opens");
        equal("com.iptv.player", Apps.liveTvApp(" com.iptv.player ", "com.vesper.home", has), "spaces around it don't matter");
        equal(null, Apps.liveTvApp("com.gone.app", "com.vesper.home", has), "an uninstalled app falls back to the guide");
        equal(null, Apps.liveTvApp("com.vesper.home", "com.vesper.home", has), "Vesper itself is never the app");
        equal(null, Apps.liveTvApp("not a package", "com.vesper.home", s -> true), "a broken value (a hand-made backup) too");
        for (String pkg : new String[] {"com.a", "com.vesper.home", "a_b.c9"}) truth(Apps.packageName(pkg), "a package name: " + pkg);
        for (String pkg : new String[] {"x", "1com.a", "com..a", "com.a.", "", " com.a", null}) truth(!Apps.packageName(pkg), "not one: " + pkg);
        String rule = "[a-zA-Z][a-zA-Z0-9_]*(\\\\.[a-zA-Z0-9_]+)+\"";
        truth(readSource("U.java").contains(rule) && readSource("Apps.java").contains(rule), "Apps' package rule is U's");
        equal(null, Apps.liveTvApp("com.iptv.player", "com.vesper.home", null), "nothing known about the TV: the guide");
        String home = readSource("HomeActivity.java");
        String openLive = cut(home, "private void openLiveGuide() {", "\n    }");
        truth(ordered(openLive, "String app = Apps.liveTvApp(this);", "if (Apps.launchPackage(this, app)) return;",
                "Intent i = new Intent(this, GuideActivity.class);"), "OK on Live TV opens the app first, the guide if it won't open");
        String liveHero = cut(home, "private void showLiveHero() {", "\n    }");
        truth(ordered(liveHero, "String app = Apps.liveTvApp(this);", "Apps.labelOf(this, app)", "return;",
                "GuideActivity.LiveNow ln = liveNow;"), "the spotlight names the app, without Vesper's on now");
        truth(cut(home, "private void loadLiveNow(boolean force) {", "\n    }").contains("if (Apps.liveTvApp(this) != null) return;"),
                "Vesper's guide isn't read for an app");
        truth(cut(home, "private void startLivePreview() {", "final int token = ++liveToken;").contains("if (Apps.liveTvApp(this) != null) return;"),
                "no muted preview of Vesper's channels for an app");
        truth(ordered(home, "} else if (U.P_LIVE_OPENS.equals(key)) {", "liveOpensChanged();"), "Home follows the choice at once");
        String opensChanged = cut(home, "private void liveOpensChanged() {", "\n    }");
        truth(opensChanged.contains("stopLivePreview();") && opensChanged.contains("liveNow = null;")
                && opensChanged.contains("showLiveHero();"), "a change stops the preview, forgets on now and redraws the spotlight");
        String service = readSource("HomeButtonService.java");
        truth(ordered(cut(service, "} else if (Remap.GUIDE.equals(job)) {", "} else if (Remap.SETTINGS.equals(job)) {"),
                "String app = Apps.liveTvApp(this);", "if (app == null || !Apps.launchPackage(this, app)) Apps.start(this, new Intent(this, GuideActivity.class));"),
                "a remote button set to Live TV opens the same");
        String settings = readSource("SettingsActivity.java");
        truth(ordered(cut(settings, "private void buildSources() {", "\n    }"), "toggle(SettingsIndex.LIVE_HOME, U.P_LIVE_HOME, true);",
                "action(SettingsIndex.LIVE_OPENS, this::liveOpensLabel, this::pickLiveOpens);"), "the row sits under Live TV on Home");
        truth(cut(settings, "private void pickAppFor(final int keyCode) {", "\n    }").contains("pickApp(pkg -> setRemoteJob(keyCode, Remap.APP + pkg));"),
                "Remote buttons and Live TV share one app picker");
        String pickLive = cut(settings, "private void pickLiveOpens() {", "\n    }");
        truth(pickLive.contains("if (which == 0) setLiveOpens(\"\");") && pickLive.contains("pickApp(this::setLiveOpens);"),
                "the guide clears the choice; another app goes through the picker");
        truth(cut(settings, "private void setLiveOpens(String pkg) {", "\n    }").contains("putString(U.P_LIVE_OPENS, pkg)"), "the choice is saved");
        equal("livetv.opens", firstHit("iptv", ""), "\"iptv\" finds Live TV opens");
        equal("livetv.opens", firstHit("live tv opens", ""), "and its name does");

        // Apps that fill in: every app may, except those turned off
        equal(new java.util.LinkedHashSet<>(Arrays.asList("com.a.b", "com.c.d")), Apps.fillOff("com.a.b\n\n com.c.d \nbad\ncom.a.b"),
                "one package a line; blanks, broken names and repeats dropped");
        truth(Apps.fillOff(null).isEmpty() && Apps.fillOff("").isEmpty(), "never set: every app fills in");
        equal("com.c.d\ncom.a.b", Apps.fillOffText(Arrays.asList("com.c.d", "x", "com.a.b", "com.c.d")), "saved in order, cleaned");
        equal("", Apps.fillOffText(null), "nothing to save");
        equal(Apps.fillOff("com.a.b\ncom.c.d"), Apps.fillOff(Apps.fillOffText(Apps.fillOff("com.a.b\ncom.c.d"))), "it reads back the same");
        java.util.Set<String> off = Apps.fillOff("com.google.android.youtube.tv");
        truth(!Nuvio.mayFill("com.google.android.youtube.tv", off), "an app turned off adds nothing");
        truth(Nuvio.mayFill("com.amazon.amazonvideo.livingroom", off), "the others still fill in");
        truth(Nuvio.mayFill("com.any.app", null) && !Nuvio.mayFill(null, off), "nothing off: all; no package: nothing");
        String nuvio = readSource("Nuvio.java");
        String load = cut(nuvio, "static Result load(Context c, final String active, boolean fillFromOthers) {", "\n    }");
        truth(load.contains("Apps.fillOff(U.prefs(c).getString(U.P_FILL_OFF, \"\"))"), "the reader knows the apps turned off");
        truth(load.split("if \\(!mine && !mayFill\\(it.pkg, fillOff\\)\\) continue;", -1).length == 3,
                "they're left out of both the home-screen rows and Continue watching, never the Nuvio in use");
        truth(ordered(home, "} else if (U.P_FILL_OFF.equals(key)) {", "loadNuvio();"), "Home reads Continue watching again on a change");
        truth(ordered(cut(settings, "private void buildSources() {", "\n    }"), "toggle(SettingsIndex.FILL, U.P_HERO_FILL, true);",
                "action(SettingsIndex.FILL_APPS, this::fillAppsLabel, this::pickFillApps);"), "the row sits under Fill in from other apps");
        String showFill = cut(settings, "private void showFillApps(final List<String[]> apps, int focus) {", "\n    }");
        truth(showFill.contains("if (!now.remove(pkg)) now.add(pkg);") && showFill.contains("putString(U.P_FILL_OFF, Apps.fillOffText(now))")
                && showFill.contains("showFillApps(apps, which);"), "OK turns one app on or off and the list stays open");
        truth(cut(settings, "private void pickFillApps() {", "\n    }").contains("pkgs.addAll(Apps.fillOff("),
                "an app turned off is listed even when it shares nothing now, so it can come back");
        // Only apps that add Continue watching titles are listed (Shield, 14 Dec: apps with home-screen rows alone
        // were), judged by Home's own rules, one app at a time
        long t = System.currentTimeMillis();
        List<Nuvio.Item> rows = new ArrayList<>(Arrays.asList(
                progressRow("com.a.player", "A Film", null, 7_200_000, 3_000_000, t - 3_600_000),
                progressRow("com.b.started", "Opened By Mistake", null, 7_200_000, 60_000, t - 3_600_000),
                progressRow("com.c.old", "Long Ago", "S1 E2", 2_400_000, 600_000, t - 100L * 86_400_000L),
                progressRow("com.d.series", "A Series", "S2 E5", 2_400_000, 60_000, t - 86_400_000L),
                progressRow("com.d.series", "A Series", "S2 E6", 2_400_000, 0, t - 2 * 86_400_000L),
                progressRow("com.e.same", "A Film", null, 7_200_000, 3_000_000, t - 7_200_000)));
        equal(new java.util.TreeSet<>(Arrays.asList("com.a.player", "com.d.series", "com.e.same")), Nuvio.adding(rows),
                "listed: apps with a title Home shows; not one only just started, nor one untouched for 90 days");
        truth(Nuvio.adding(new ArrayList<Nuvio.Item>()).isEmpty(), "nothing shared: nobody listed");
        String others = cut(nuvio, "static Set<String> otherApps(Context c) {", "\n    }");
        truth(others.contains("TvContract.WatchNextPrograms.CONTENT_URI") && !others.contains("PreviewPrograms"),
                "only Android's Continue watching list counts, not home-screen rows (Home never shows those)");
        truth(others.contains("Item it = read(cur, true);") && others.contains("it.engaged = getLong(cur, \"last_engagement_time_utc_millis\");")
                && others.contains("return adding(rows);"), "rows read as Continue watching reads them, then Home's rules");
        truth(others.contains("U.isNuvioPkg(it.pkg)") && others.contains("it.pkg.equals(c.getPackageName())"), "Nuvio builds and Vesper left out");
        truth(cut(settings, "private void pickFillApps() {", "\n    }").contains("new java.util.LinkedHashSet<>(Nuvio.otherApps(app));"),
                "the list starts from those apps");
        List<String> youtube = new ArrayList<>();
        for (SettingsIndex.Def d : SettingsIndex.find(searchAll(), "youtube", "", 6)) youtube.add(d.id);
        truth(youtube.contains("sources.fill_apps"), "\"youtube\" finds Apps that fill in: " + youtube);

        // both choices are the TV's, and go in a backup as text
        for (String k : new String[] {U.P_LIVE_OPENS, U.P_FILL_OFF}) {
            equal("s", Backup.Policy.expectedType(k), k + " is text in a backup");
            truth(Backup.Policy.shouldExportSharedKey(k, false), k + " goes in a backup");
            truth(Backup.Policy.typeFits(k, "s", null) && !Backup.Policy.typeFits(k, "b", null), k + ": only text restores");
        }
    }

    /** 1.8.0 (GitHub #9): VesperTV as a player, by the link its maker added for it. */
    private static void vesperTvChecks() throws Exception {
        equal("vespertv://title?type=movie&imdb=tt0133093&tmdb=603", Streaming.LocaleCfg.vesperTvUri("movie", "tt0133093", 603), "a film with both ids: both go along");
        equal("vespertv://title?type=series&imdb=tt0944947&tmdb=1399", Streaming.LocaleCfg.vesperTvUri("series", "tt0944947", 1399), "a series");
        equal("vespertv://title?type=movie&imdb=tt0133093", Streaming.LocaleCfg.vesperTvUri("movie", "tt0133093", 0), "an add-on title: its IMDb id alone");
        equal("vespertv://title?type=series&imdb=tt0944947", Streaming.LocaleCfg.vesperTvUri("series", "tt0944947:2:4", 0), "an episode's id: the series' own");
        equal("vespertv://title?type=movie&tmdb=603", Streaming.LocaleCfg.vesperTvUri("movie", "tmdb:603", 603), "Vesper's tmdb: id never goes out as an IMDb id");
        equal("vespertv://title?type=movie&tmdb=603", Streaming.LocaleCfg.vesperTvUri("movie", "tmdb:603", 0), "and counts as the TMDB id when that's all there is");
        equal("vespertv://title?type=movie&tmdb=603", Streaming.LocaleCfg.vesperTvUri(null, null, 603), "no type: a film, as for Stremio");
        for (String bad : new String[] {null, "", "tt", "kitsu:12", "tt1&season=9", "null"}) {
            equal(null, Streaming.LocaleCfg.vesperTvUri("movie", bad, 0), "no link without a real id: " + bad);
        }
        equal("VesperTV", U.Forks.fallbackLabel("com.nox.nox_iptv"), "its name when it's gone from the TV, not Nuvio");
        truth(!U.Forks.matches("com.nox.nox_iptv") && !U.Forks.isStremio("com.nox.nox_iptv"), "neither a Nuvio app nor Stremio");

        String u = file("launcher/src/com/vesper/home/U.java"), st = file("launcher/src/com/vesper/home/Streaming.java");
        truth(u.contains("        all.addAll(installedNuvioPkgs(c));\n        all.addAll(installedStremioPkgs(c));\n        if (vesperTvTakesTitles(c)) all.add(VESPERTV);"),
                "Auto stays Nuvio, then Stremio; VesperTV comes last, and only when it takes the link");
        truth(u.contains("Uri.parse(\"vespertv://title?type=movie&tmdb=1\")).setPackage(VESPERTV);"), "asked of VesperTV itself, with the link it gets");
        int in = st.indexOf("static boolean openIn("), other = st.indexOf("if (!U.isNuvioPkg(target) && !U.VESPERTV.equals(target)) {", in),
                byName = st.indexOf("if (vesperTv ? LocaleCfg.missesAnId(it.imdbId, it.linkId()) : it.tmdbId <= 0 && TextUtils.isEmpty(it.imdbId)) {", in);
        truth(in > 0 && other > in && byName > other, "a title without an id is looked up by name first, as for Nuvio");
        // VesperTV's add-ons know a title by its IMDb id only, its playlists by the TMDB id only
        truth(Streaming.LocaleCfg.missesAnId("tmdb:603", 603) && Streaming.LocaleCfg.missesAnId(null, 603), "a title from a service's page: its IMDb id is looked up");
        truth(Streaming.LocaleCfg.missesAnId("tt0133093", 0) && Streaming.LocaleCfg.missesAnId(null, 0), "an add-on title: its TMDB id is looked up");
        truth(!Streaming.LocaleCfg.missesAnId("tt0133093", 603) && !Streaming.LocaleCfg.missesAnId("tt0944947:2:4", 1399), "both known: straight on");
        String look = st.substring(byName, st.indexOf("return launchTitle(c, it, target, null);", byName));
        int own = look.indexOf("if (vesperTv && it.tmdbId <= 0) it.tmdbId = Addons.tmdbOf(it.imdbId);"), find = look.indexOf("resolveTmdb(app, it);"),
                imdb = look.indexOf("if (vesperTv) imdb = resolveImdbId(app, it);");
        truth(own > 0 && find > own && imdb > find, "its own tmdb: id before a search by name, then the IMDb id");
        truth(look.contains("if (vesperTv || it.tmdbId > 0) launchTitle(app, it, target, found);"), "a lookup that finds nothing still sends the id there was");
        int lt = st.indexOf("private static boolean launchTitle(");
        String launch = st.substring(lt, st.indexOf("\n    }\n", lt));
        truth(launch.contains("if (U.VESPERTV.equals(target)) {\n            String link = LocaleCfg.vesperTvUri(it.type, imdb != null ? imdb : it.imdbId, it.linkId());")
                && launch.contains(".setPackage(target)") && launch.contains("return openApp(c, target, it.title);"),
                "its link goes to VesperTV only, and the app opens when the link doesn't");
        truth(file("launcher/src/com/vesper/home/ServiceActivity.java").contains("scroll = new AnchoredScroll(this);\n        scroll.setFocusable(false);"),
                "on a service's page Down stays in the hold menu, so Open with… can be reached");
        truth(file("launcher/src/com/vesper/home/SettingsActivity.java").contains("if (chosen.isEmpty() || U.isNuvioPkg(chosen)) ed.putString(U.P_NUVIO_PKG, chosen);"),
                "picking VesperTV leaves Continue watching's Nuvio app alone");

        // What VesperTV shares with the TV's Continue watching (its LauncherChannels, 1.0.77-dev.1333): what you're
        // watching, and up to ten titles of its own watch list (type 3), each with the time it was saved. Seen in the
        // emulator, 17 Dec: those ten pushed three shows out of the row, and Home said "Because you watched" of one.
        long now = System.currentTimeMillis();
        List<Nuvio.Item> shared = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            Nuvio.Item saved = progressRow("com.nox.nox_iptv", "Saved " + i, null, 0, 0, now - i * 60_000L);
            saved.watchNextType = Nuvio.Resume.WATCHLIST;
            shared.add(saved);
        }
        Nuvio.Item begun = progressRow("com.nox.nox_iptv", "Saved And Begun", null, 7_200_000, 3_000_000, now - 3_600_000L);
        begun.watchNextType = Nuvio.Resume.WATCHLIST;
        Nuvio.Item film = progressRow("com.nox.nox_iptv", "A Film", null, 7_200_000, 3_000_000, now - 7_200_000L);
        film.watchNextType = Nuvio.Resume.CONTINUE;
        Nuvio.Item next = progressRow("com.nox.nox_iptv", "A Series", "S2 E4", 0, 0, now - 10_800_000L);
        next.watchNextType = Nuvio.Resume.NEXT;
        Nuvio.Item fresh = progressRow("com.nox.nox_iptv", "Another Series", "S3 E1", 0, 0, now - 14_400_000L);
        fresh.watchNextType = Nuvio.Resume.NEW;
        Nuvio.Item untyped = progressRow("com.other.app", "No Type", null, 0, 0, now - 18_000_000L);
        shared.addAll(Arrays.asList(begun, film, next, fresh, untyped));
        for (java.util.Iterator<Nuvio.Item> i = shared.iterator(); i.hasNext(); ) {
            Nuvio.Item row = i.next();
            if (Nuvio.Resume.onlySaved(row.watchNextType, row.positionMs)) i.remove();
        }
        HomeActivity.tidyContinue(shared);
        equal(Arrays.asList("Saved And Begun", "A Film", "A Series", "Another Series", "No Type"), titles(shared),
                "a watch list isn't Continue watching, unless you started the title; the rest stays");

        // its playlist episodes come without a season and an episode number: the row's own kind says series
        for (int series : new int[] {Nuvio.Resume.PROGRAM_SERIES, Nuvio.Resume.PROGRAM_SEASON, Nuvio.Resume.PROGRAM_EPISODE}) {
            equal("series", Nuvio.Resume.kindOf(series), "a series, a season or an episode: " + series);
        }
        for (int other1 : new int[] {Nuvio.Resume.PROGRAM_MOVIE, -1, 4, 5}) {
            equal(null, Nuvio.Resume.kindOf(other1), "a film, a channel or nothing said: as before " + other1);
        }
        String read = cut(file("launcher/src/com/vesper/home/Nuvio.java"), "private static Item read(Cursor c, boolean watchNext) {", "\n    }");
        int skip = read.indexOf("if (watchNext && Resume.onlySaved(it.watchNextType, it.positionMs)) return null;");
        truth(skip > read.indexOf("it.watchNextType = getInt(c, \"watch_next_type\", -1);") && skip > read.indexOf("it.positionMs = getLong("),
                "left out where every row is read, so Home, Settings, Apps that fill in and the screensaver agree");
        int kind = read.indexOf("it.type = Resume.kindOf(programType);");
        truth(kind > 0 && read.indexOf("Resume.exactIds(") > kind, "read from every app's row, and Nuvio's own link still has the last word");
        truth(file("launcher/src/com/vesper/home/SettingsActivity.java").contains("choices.add(U.STREMIO);\n            choices.add(U.VESPERTV);"),
                "no player on the TV yet: VesperTV can be picked too");
        String help = file("launcher/res/values/strings.xml");
        truth(help.contains("Stremio or VesperTV 1.0.77 or newer)</string>") && help.contains("in Nuvio, VesperTV, Jellyfin apps"),
                "Settings and the setup checklist name VesperTV, with the version that takes titles");
    }

    /** Found on the Chromecast, 16 Dec 2026: Back from Wi-Fi went to a settings page left open earlier, not to Vesper. */
    private static void androidSettingsChecks() throws Exception {
        for (String a : new String[] {"android.settings.SETTINGS", "android.settings.WIFI_SETTINGS", "android.settings.SOUND_SETTINGS",
                "android.settings.APPLICATION_DETAILS_SETTINGS", "android.settings.ACCESSIBILITY_SETTINGS"}) {
            truth(Apps.ownPage(a), "starts fresh: " + a);
        }
        for (String a : new String[] {null, "", "android.intent.action.VIEW", "android.intent.action.MAIN", "android.intent.action.DELETE"}) {
            truth(!Apps.ownPage(a), "an app or a title comes back where it was: " + a);
        }
        truth(file("launcher/src/com/vesper/home/Apps.java").contains("i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | (ownPage(i.getAction()) ? Intent.FLAG_ACTIVITY_CLEAR_TASK : 0));"),
                "every page Vesper opens goes through this");
    }

    /** With many apps in the dock, the Cinema Dock order box in All apps drew them past both its edges (#13). */
    private static void dockOrderBoxChecks() throws Exception {
        String src = file("launcher/src/com/vesper/home/AllAppsActivity.java");
        int from = src.indexOf("LinearLayout strip = U.col(this);"), to = src.indexOf("list.addView(strip, stp);");
        truth(from > 0 && to > from, "the dock order box is where this looks");
        String box = src.substring(from, to);
        truth(box.contains("stripBg.setCornerRadius(V.dpf(16));") && box.contains("V.round(strip, 16);"),
                "the dock order box cuts its apps off at its own rounded edge");
        truth(!box.contains("setClipToOutline(false)"), "and nothing switches that off again");
    }

    /** After 1.7.0: Open on a TV without Nuvio or Stremio did nothing and said nothing (asked on Reddit, 15 Dec 2026). */
    private static void openWithoutPlayerChecks() throws Exception {
        equal(null, Streaming.NotOpened.name(true, false, "Nuvio Arc", "Heat"), "no player on the TV: say which to install");
        equal(null, Streaming.NotOpened.name(true, false, null, "Heat"), "the same when the player's name isn't known");
        equal("Nuvio Arc", Streaming.NotOpened.name(true, true, " Nuvio Arc ", "Heat"), "the picked player is gone, another is there: name it");
        equal("Plex", Streaming.NotOpened.name(false, false, "Plex", "Heat"), "another app that didn't open: never 'install Nuvio'");
        equal("Heat", Streaming.NotOpened.name(false, true, null, " Heat "), "an app without a known name: the title");
        equal("Heat", Streaming.NotOpened.name(false, false, "  ", "Heat"), "a blank name counts as none");
        equal("", Streaming.NotOpened.name(false, true, null, null), "nothing known: no crash");

        String say = Tr.s(R.string.st_no_player);
        truth(say.contains("Nuvio") && say.contains("Stremio") && say.contains("VesperTV (1.0.77") && say.length() <= 80, "a short message that names the players");
        for (String lang : new String[] {"nl", "fr", "de", "it", "es", "pt", "pl"}) {
            String xml = file("launcher/translations/values-" + lang + "/strings.xml");
            int at = xml.indexOf("<string name=\"st_no_player\">");
            truth(at > 0, lang + " has the message");
            String text = xml.substring(at, xml.indexOf("</string>", at));
            truth(text.contains("Nuvio") && text.contains("Stremio") && text.contains("VesperTV (") && text.contains("1.0.77") && !text.contains(say), lang + " names the players in its own words");
        }

        // Every way a title opens ends in openApp, which says so when nothing opened
        String st = file("launcher/src/com/vesper/home/Streaming.java"), nu = file("launcher/src/com/vesper/home/Nuvio.java");
        equal(2, st.split("Apps\\.launchPackage\\(", -1).length, "Streaming starts an app in one place only");
        truth(st.contains("if (Apps.launchPackage(c, pkg)) return true;\n        sayNotOpened(c, pkg, title);\n        return false;"),
                "and that place says so when it didn't open");
        truth(!nu.contains("Apps.launchPackage("), "Continue watching goes through it too");
        int in = st.indexOf("static boolean openIn("), none = st.indexOf("U.installedPlayerPkgs(c).isEmpty()) {", in);
        truth(in > 0 && none > in && none < st.indexOf("Profiles.claimCwOnOpen(c, it);", in)
                && none < st.indexOf("R.string.st_opening_in", in), "no player: said first, before 'Opening in…' and before the title is claimed");
        String home = file("launcher/src/com/vesper/home/HomeActivity.java");
        int tile = home.indexOf("if (!Apps.launchPackage(this, U.nuvioPkg(this))) {");
        truth(tile > 0 && home.indexOf("Tr.s(R.string.tmdb_needed), Toast", tile) < home.indexOf("return;", tile) && !home.contains("R.string.nuvio_missing"),
                "a service tile without its titles names what's missing: the TMDB key, never Nuvio to someone with another player");
        truth(home.contains("setHero(\"svc:\" + sv.key, Tr.s(R.string.sv_streaming_on, U.playerLabel(this, U.playerPkg(this))), sv.name"),
                "Home names the player in use above a service, as its page does");
        for (String l : new String[] {"", "de", "es", "fr", "it", "nl", "pl", "pt"}) {
            String all = file(l.isEmpty() ? "launcher/res/values/strings.xml" : "launcher/translations/values-" + l + "/strings.xml");
            for (String key : new String[] {"hm_setup_line", "set_sources_checklist_help"}) {
                int at = all.indexOf("<string name=\"" + key + "\">");
                truth(at > 0 && !all.substring(at, all.indexOf("</string>", at)).contains("Nuvio"),
                        "the setup steps name Continue watching, whichever player you use: " + key + " " + l);
            }
        }
    }

    /** 1.7.1 (GitHub #12): add-on lists read again in time and on Reload, and a Spotlight batch without the last one's titles. */
    private static void v171RefreshChecks() throws Exception {
        final long min = 60_000L, now = 1_800_000_000_000L;
        truth(Addons.shelfFresh(now - 29 * min, now) && Addons.shelfFresh(now, now), "titles saved under half an hour ago will do");
        truth(!Addons.shelfFresh(now - 30 * min, now) && !Addons.shelfFresh(now - 170 * min, now), "older ones are read again (3 hours before 1.7.1)");
        truth(!Addons.shelfFresh(now + min, now), "saved later than now: the TV's clock was wrong, so read again");
        truth(!Addons.shelfFresh(0, now), "no date: read again");
        // Reload now: only an answer asked for after it counts, whatever the clock or the file's date says
        Addons.Reloads r = new Addons.Reloads();
        truth(r.current("a1", "a") && r.current("b1", "b"), "nothing reloaded yet: the titles saved last time will do");
        int before = r.count("a"); // Home asks; the add-on is slow
        r.reloaded("a");
        truth(!r.current("a1", "a") && !r.current("a2", "a"), "Reload: all of its lists are read again");
        truth(r.current("b1", "b"), "another add-on's aren't");
        truth(before != r.count("a"), "the slow answer from before Reload comes in: Vesper knows it's late");
        java.io.File dir = java.nio.file.Files.createTempDirectory("vesper-reloads").toFile();
        java.io.File a1 = new java.io.File(dir, "a1");
        truth(r.save(answer(dir, "new"), a1, "a", r.count("a")) && "new".equals(text(a1)), "the answer asked for after it is kept");
        truth(r.current("a1", "a") && !r.current("a2", "a"), "and is the new one, for its own list only");
        truth(!r.save(answer(dir, "old"), a1, "a", before), "the slow one comes in last: not kept");
        truth("new".equals(text(a1)) && r.current("a1", "a"), "the new titles stay, and still count as the new ones");
        equal(1, dir.list().length, "and its file is gone");
        // Codex's recheck of beta.5: a reload right while an answer is put in place waits until it is, and then counts
        final Addons.Reloads mid = r;
        final boolean[] between = {false};
        final Thread[] press = {null};
        java.io.File slow = new java.io.File(answer(dir, "mid").getPath()) {
            @Override public boolean renameTo(java.io.File to) {
                press[0] = new Thread(() -> mid.reloaded("a"));
                press[0].start();
                try { press[0].join(150); } catch (InterruptedException e) { throw new RuntimeException(e); }
                between[0] = !press[0].isAlive();
                return super.renameTo(to);
            }
        };
        truth(r.save(slow, a1, "a", r.count("a")), "an answer is put in place");
        press[0].join(5000);
        truth(!between[0], "no reload gets in between the check, the file and the note of what it was asked for");
        truth(!r.current("a1", "a"), "Reload again: read again");
        truth(!r.save(new java.io.File(dir, "none"), a1, "a", r.count("a")) && !r.current("a1", "a"), "a file that can't be put in place doesn't count");
        for (java.io.File left : dir.listFiles()) truth(left.delete(), "cleaned up");
        truth(dir.delete(), "cleaned up too");
        truth(!Addons.shelfDue(7 * min, 12 * min - 1) && Addons.shelfDue(7 * min, 12 * min), "Home looks every 5 minutes");
        truth(Addons.SHELF_CHECK_MS + Addons.SHELF_TTL_MS <= 35 * min, "so a list is never much over half an hour behind, also after a restart");

        String addons = readSource("Addons.java");
        String reload = addons.substring(addons.indexOf("static Stremio.Manifest reload(Context c, Addon a)"), addons.indexOf("static void remove(Context c, String fp)"));
        int marked = reload.indexOf("RELOADS.reloaded(a.fp);");
        truth(marked > reload.indexOf("keep(c, a.fp, got);") && marked < reload.indexOf("saveList(c, list);") && marked > 0,
                "Reload marks the saved titles as old once the add-on answered, before Home hears of it");
        String items = cut(addons, "static List<Nuvio.Item> shelfItems(Context c, HomeList h, boolean network) {", "\n    }\n");
        truth(ordered(items, "final int reload = RELOADS.count(addonFp);", "if (f.exists() && (!network || (RELOADS.current(f.getName(), addonFp) && shelfFresh(f.lastModified(), System.currentTimeMillis())))) {",
                "a = Stremio.catalogPage(h.base, h.catalog, null, 0);", "RELOADS.save(tmp, f, addonFp, reload);"),
                "counted before asking, checked after the answer; saved titles still show first, and when the add-on can't be reached");
        truth(!items.contains("renameTo") && count(addons, "RELOADS.save(") == 1, "a list's file is put in place by that one step only");
        String gone = addons.substring(addons.indexOf("static void remove(Context c, String fp)"), addons.indexOf("static void refreshStale(Context c)"));
        truth(ordered(gone, "RELOADS.reloaded(fp);", "n.startsWith(\"addon_shelf_\" + fp)"), "removing an add-on: an answer still on its way can't bring its list back");
        truth(addons.contains("RELOADS.reloaded(added.fp); // added again: an answer still on its way was asked of the old one\n            saveList(c, list);"),
                "adding one again: the same, before Home hears of it");
        String home = readSource("HomeActivity.java");
        String load = home.substring(home.indexOf("private void loadAddonShelf() {"), home.indexOf("private void loadForYou() {"));
        truth(load.indexOf("aoAskedAt = SystemClock.elapsedRealtime();") > 0 && load.indexOf("aoAskedAt = ") < load.indexOf("aoLoads.begin()"),
                "the wait counts from the asking: a slow add-on isn't asked over and over, its answer never shown");
        equal(1, count(home, "aoAskedAt = "), "and from nothing else");
        truth(home.contains("if (!ambient && (!aoLists.isEmpty() || SpotSource.isAddonList(SpotSource.of(prefs)))\n                    && Addons.shelfDue(aoAskedAt, SystemClock.elapsedRealtime())) loadAddonShelf();"), "Home's own check, also for a list only the spotlight shows (1.8.0)");

        // a batch never repeats the one before it while there are enough others, also when one list is short: on the
        // Shield (1.7.1-beta.4) three of the few Belgian titles came straight back while other lists had new ones
        for (int[] sizes : new int[][] {{45, 30, 30, 0}, {45, 30, 30, 24}, {45, 30, 30, 13}, {45, 30, 30, 3}, {60, 3, 0, 0}, {48, 0, 0, 1}, {12, 12, 12, 12}}) {
            List<List<Nuvio.Item>> base = spotLists(sizes);
            java.util.Set<String> last = new java.util.HashSet<>();
            for (long batch = 80_000; batch < 80_200; batch++) {
                List<List<Nuvio.Item>> lists = new ArrayList<>();
                for (int l = 0; l < 4; l++) lists.add(Streaming.Spot.shuffle(base.get(l), batch * 1_000_003L + l, last));
                List<Nuvio.Item> out = Streaming.Spot.batch(lists, last, Streaming.Spot.SIZE);
                equal(Streaming.Spot.SIZE, out.size(), "a full batch");
                java.util.Set<String> now24 = Streaming.Spot.parseKeys(Streaming.Spot.joinKeys(out, Streaming.Spot.SIZE));
                equal(Streaming.Spot.SIZE, now24.size(), "no title twice");
                for (Nuvio.Item it : out) truth(!last.contains(Streaming.Spot.itemKey(it)), Arrays.toString(sizes) + " batch " + batch + " repeats " + it.title);
                last = now24;
            }
        }
        // not enough others: the new ones first, the last batch's fill the rest, none twice
        List<List<Nuvio.Item>> few = spotLists(20, 8, 2, 0);
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (Nuvio.Item it : few.get(0)) seen.add(Streaming.Spot.itemKey(it));
        List<Nuvio.Item> tight = Streaming.Spot.batch(few, seen, Streaming.Spot.SIZE);
        equal(Streaming.Spot.SIZE, tight.size(), "a short supply still fills the batch");
        for (int i = 0; i < tight.size(); i++) truth(seen.contains(Streaming.Spot.itemKey(tight.get(i))) == (i >= 10), "the 10 new ones come first: place " + i);
        equal(Streaming.Spot.SIZE, Streaming.Spot.parseKeys(Streaming.Spot.joinKeys(tight, 99)).size(), "none twice then either");
        equal(5, Streaming.Spot.batch(spotLists(4, 1, 0, 0), seen, Streaming.Spot.SIZE).size(), "fewer titles than places: all of them");
        // without a last batch nothing changes: the same order as before
        for (int local : new int[] {0, 13}) {
            List<List<Nuvio.Item>> lists = spotLists(45, 30, 30, local);
            equal(Streaming.Spot.joinKeys(Streaming.Spot.mix(lists, local == 0 ? Streaming.Spot.CYCLE : Streaming.Spot.CYCLE_LOCAL, Streaming.Spot.SIZE), 99),
                    Streaming.Spot.joinKeys(Streaming.Spot.batch(lists, new java.util.HashSet<>(), Streaming.Spot.SIZE), 99), "a first batch is mixed as before, local titles " + local);
        }
        String streaming = readSource("Streaming.java");
        truth(streaming.contains("out.addAll(Spot.batch(lists, prevKeys, Spot.SIZE));") && streaming.contains("\"spot_cur_keys\", Spot.joinKeys(out, Spot.SIZE))"), "every title of a batch is remembered");

        // the setting says when: the times it names are when a batch changes
        for (int h : new int[] {0, 6, 12, 18}) {
            long at = 20_000L * 86_400_000L + h * 3_600_000L;
            truth(Streaming.Spot.batch(at - 1, 0, 360) + 1 == Streaming.Spot.batch(at, 0, 360), "every 6 hours: a new batch at " + h + ":00");
        }
        for (String lang : new String[] {"", "nl", "de", "fr", "it", "es", "pt", "pl"}) {
            String xml = file(lang.isEmpty() ? "launcher/res/values/strings.xml" : "launcher/translations/values-" + lang + "/strings.xml");
            int at = xml.indexOf("name=\"set_spotlight_refresh_help\">");
            String help = xml.substring(at, xml.indexOf("</string>", at));
            truth(help.contains("6") && help.contains("0:00, 6:00, 12:00 ") && help.contains(" 18:00"), "New titles every says when, in " + (lang.isEmpty() ? "en" : lang));
        }
    }

    /** The spotlight's four lists with this many films each (trending, new, popular, made in the region). */
    private static List<List<Nuvio.Item>> spotLists(int... sizes) {
        List<List<Nuvio.Item>> base = new ArrayList<>();
        for (int l = 0; l < 4; l++) {
            List<Nuvio.Item> one = new ArrayList<>();
            for (int i = 0; i < sizes[l]; i++) one.add(item("movie", 1000 * (l + 1) + i, "t" + l + "-" + i));
            base.add(one);
        }
        return base;
    }

    private static java.io.File answer(java.io.File dir, String titles) throws Exception {
        java.io.File f = new java.io.File(dir, titles + ".tmp");
        java.nio.file.Files.write(f.toPath(), titles.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return f;
    }

    private static String text(java.io.File f) throws Exception {
        return new String(java.nio.file.Files.readAllBytes(f.toPath()), java.nio.charset.StandardCharsets.UTF_8);
    }

    /** The shelves' ring is still there when Home comes back (seen gone on the Shield, 1.7.1-beta.1; since 1.6.0). */
    private static void v171RingChecks() throws Exception {
        for (boolean attached : new boolean[] {true, false}) for (boolean card : new boolean[] {true, false})
            truth(!FocusRing.lost(false, attached, card), "Home out of sight: the ring keeps its card, attached " + attached + ", shown " + card);
        truth(!FocusRing.lost(true, true, true), "Home in sight, the card too: it stays");
        truth(FocusRing.lost(true, false, true) && FocusRing.lost(true, true, false) && FocusRing.lost(true, false, false),
                "Home in sight and the card refilled or hidden: the ring lets go, as before");
        String ring = readSource("FocusRing.java").replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\n]*", "");
        String frame = ring.substring(ring.indexOf("public boolean onPreDraw() {"));
        frame = frame.substring(0, frame.indexOf("\n    }\n"));
        truth(frame.contains("if (lost(isShown(), target.isAttachedToWindow(), target.isShown())) {"), "each frame asks about Home first: the ring's own isShown()");
        equal(1, count(frame, "target = null;"), "and lets go of the card nowhere else");
        String home = readSource("HomeActivity.java");
        truth(home.contains("ui.addView(focusRing, "), "the ring sits in Home's own layer, so it's out of sight exactly when Home is");
        truth(!ring.contains("setVisibility("), "and never hides itself that way");
    }

    /** Home's big picture with Android's side replaced: the last one put up. */
    static class WallDouble extends HeroWall {
        android.graphics.Bitmap up;
        WallDouble() { super(null); }
        @Override void show(android.graphics.Bitmap b, int fadeMs) { up = b; }
    }

    private static Object get(Object of, String name) throws Exception {
        Field f = HomeActivity.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(of);
    }

    /** A card (or the spotlight) gets focus and Home asks for its backdrop, as showItem and showBackdrop do; only {@code loads} arrive. */
    private static void picture(HomeActivity at, java.util.Set<String> loads, String key, Nuvio.Item card, String art, String instead) throws Exception {
        if (card != null) { set(at, "cardItem", card); set(at, "cardKey", key); }
        final Nuvio.Item title = at.titleOf(key);
        HomeActivity.backdropPictures(art, instead, true, new HomeActivity.BackdropSource<android.graphics.Bitmap>() {
            @Override public void load(String url, boolean download, java.util.function.Consumer<android.graphics.Bitmap> done) {
                try {
                    done.accept(loads.contains(url) ? bare(android.graphics.Bitmap.class) : null);
                } catch (Exception e) { throw new RuntimeException(e); }
            }
            @Override public void show(android.graphics.Bitmap bm) { at.showOnWall(bm, 0, title); }
        }, found -> {});
    }

    /** 1.7.1: OK in Ambient opens the title on screen, over Home and in the TV's screensaver; the checklist offers it. */
    private static void v171AmbientChecks() throws Exception {
        final int down = android.view.KeyEvent.ACTION_DOWN, up = android.view.KeyEvent.ACTION_UP;
        for (int ok : new int[] {android.view.KeyEvent.KEYCODE_DPAD_CENTER, android.view.KeyEvent.KEYCODE_ENTER, android.view.KeyEvent.KEYCODE_NUMPAD_ENTER}) {
            truth(Ambient.opens(down, ok, 0), "OK opens the title on screen: key " + ok);
            truth(!Ambient.opens(down, ok, 1) && !Ambient.opens(up, ok, 0), "not while it's held, nor when it's let go: key " + ok);
        }
        for (int other : new int[] {android.view.KeyEvent.KEYCODE_DPAD_LEFT, android.view.KeyEvent.KEYCODE_DPAD_RIGHT, android.view.KeyEvent.KEYCODE_DPAD_UP,
                android.view.KeyEvent.KEYCODE_DPAD_DOWN, android.view.KeyEvent.KEYCODE_BACK, android.view.KeyEvent.KEYCODE_MENU,
                android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, android.view.KeyEvent.KEYCODE_VOLUME_UP, android.view.KeyEvent.KEYCODE_WAKEUP})
            truth(!Ambient.opens(down, other, 0), "any other button only brings Home back: key " + other);

        // the screensaver: only when it started over Vesper's Home
        truth(Ambient.overHome(true, 0, 100_000), "Home still counts as in front behind it");
        truth(Ambient.overHome(false, 100_000, 100_300) && Ambient.overHome(false, 100_300, 100_000), "Home paused as it started, just before or just after");
        truth(!Ambient.overHome(false, 100_000, 100_000 + Ambient.LEFT_MS + 1), "another app was in front: OK only wakes the TV");
        truth(!Ambient.overHome(false, 0, 1_000), "Home was never in front (just after a start): the same");

        // handed over once, and only for a moment
        Ambient.Pick<String> pick = new Ambient.Pick<>();
        equal(null, pick.take(0), "nothing asked: nothing opens");
        pick.offer("Heat", 1_000);
        equal("Heat", pick.take(1_900), "Home is back: it opens");
        equal(null, pick.take(1_950), "once");
        pick.offer("Heat", 1_000);
        equal(null, pick.take(1_000 + Ambient.Pick.KEEP_MS + 1), "Home came back much later: it doesn't open by surprise");
        equal(null, pick.take(1_001), "and it's gone then");
        pick.offer("Heat", 1_000);
        pick.offer("Dune", 1_500);
        equal("Dune", pick.take(2_000), "the last one asked for");

        // wired in (source: Android's own classes)
        String home = readSource("HomeActivity.java"), dream = readSource("AmbientDream.java"), settings = readSource("SettingsActivity.java");
        String keys = cut(home, "@Override public boolean dispatchKeyEvent(KeyEvent e) {", "if (U.isNetflixButton(e)) return true;");
        truth(ordered(keys, "KEYCODE_VOLUME_MUTE) return super.dispatchKeyEvent(e);", "Ambient.opens(e.getAction(), k, e.getRepeatCount()) ? wallTitle : null;",
                "exitAmbient(true);", "swallowUp = true;", "if (open != null) openFromAmbient(open);", "return true;"),
                "the title is kept before Ambient ends, then opens; volume stays volume");
        truth(ordered(keys, "if (swallowUp && e.getAction() == KeyEvent.ACTION_DOWN) {", "if (e.getRepeatCount() > 0) return true;", "swallowUp = false;"),
                "the button still held does nothing more; a new press counts");
        // the name in the corner and the title OK opens are the picture's, also when the next picture doesn't load
        Nuvio.Item spot = item("movie", 1, "Spotlight"), a = item("movie", 2, "Film A"), b = item("movie", 3, "Film B");
        a.poster = "a.jpg"; b.poster = "b.jpg"; spot.poster = "s.jpg";
        HomeActivity at = state(Arrays.asList(spot), 0, null, true);
        WallDouble wall = bare(WallDouble.class);
        set(at, "wall", wall);
        java.util.Set<String> loads = new java.util.HashSet<>(Arrays.asList("a.jpg", "s.jpg", "b-poster.jpg"));
        String spotKey = HomeActivity.trendKey(spot);
        equal(spot, at.titleOf(spotKey), "the spotlight's key names the spotlight's title");
        for (Object none : new Object[] {null, "greet", "svc:live", "svc:netflix", "trend:gone"}) equal(null, at.titleOf(none), "no title's picture: " + none);
        picture(at, loads, spotKey, null, "s.jpg", null);
        equal(spot, get(at, "wallTitle"), "the spotlight's picture is up: its title");
        picture(at, loads, "card:a", a, "a.jpg", null);
        equal(a, get(at, "wallTitle"), "a card's picture is up: the card's title");
        android.graphics.Bitmap ofA = wall.up;
        picture(at, loads, "card:b", b, "b.jpg", null);
        truth(wall.up == ofA, "B's picture doesn't load: A's stays up");
        equal(a, get(at, "wallTitle"), "and OK and the name stay A's (1.7.1-beta.4 named and opened B)");
        picture(at, loads, "card:b", b, "b.jpg", "b-poster.jpg");
        truth(wall.up != ofA, "B's poster is shown instead");
        equal(b, get(at, "wallTitle"), "then it's B");
        picture(at, loads, "svc:netflix", null, "s.jpg", null);
        equal(null, get(at, "wallTitle"), "a service's own picture has no title");
        at.showOnWall(bare(android.graphics.Bitmap.class), 2500, spot);
        equal(spot, get(at, "wallTitle"), "Ambient's next picture: its own title");
        // and on Home itself every picture takes that road
        equal(1, count(home, "wall.show("), "one place puts a picture behind Home");
        equal(1, count(home, "wallTitle = title;"), "and names its title there");
        equal(2, count(home, "wallTitle = null;"), "forgotten only with the picture: let go, or Home drawn anew");
        equal(3, count(home, "wallTitle = "), "and nowhere else");
        truth(cut(home, "private void releasePictures() {", "\n    }").contains("wall.release();\n        wallTitle = null;"), "pictures let go: no title either");
        String back = cut(home, "private void showBackdrop(final Object key, final String art, final int token) {", "\n    }");
        truth(ordered(back, "final Nuvio.Item title = titleOf(key);", "lastArtTitle = title;", "postBackdrop(bm, title, token,"), "a backdrop travels with the title it was asked for");
        truth(cut(home, "private void postBackdrop(", "\n    }").contains("showOnWall(bm, 0, title);"), "until it's up");
        equal(2, count(home, "final Nuvio.Item title = lastArtTitle;"), "put back after Ambient or after a film: with its title too");
        equal(3, count(home, "showOnWall(bm, 0, title)"), "all three of them show it with that title");
        truth(cut(home, "private void showWallpaperId(final String id) {", "\n    }\n").contains("showOnWall(bm, 0, null);"), "your own wallpapers have none");
        equal(2, count(cut(home, "private void showLiveBackdrop() {", "\n    }\n"), ", 0, null);"), "nor has Live TV");
        String enter = cut(home, "private void enterAmbient() {", "\n    }");
        truth(enter.contains("showCredit(900);") && cut(home, "private void showCredit(int fadeMs) {", "\n    }").contains("formatCredit(wallTitle)"), "Ambient starts with the name of the picture that's up");
        truth(cut(home, "void showOnWall(", "\n    }").contains("if (ambient) showCredit(600);"), "and follows every next one");
        String art = cut(home, "private final Runnable ambientArtTick", "private void stopAmbientArt() {");
        truth(ordered(art, "showOnWall(bm, AMBIENT_FADE_MS, null);", "showOnWall(bm, AMBIENT_FADE_MS, next);"), "your own wallpapers without, the spotlight's with theirs");
        truth(ordered(cut(home, "private void showItem(Nuvio.Item it, String label) {", "setHero("), "cardItem = it;", "cardKey = k;"), "the card in focus and its key");
        // the screensaver's OK
        String dk = cut(dream, "@Override public boolean dispatchKeyEvent(KeyEvent e) {", "\n    }");
        truth(dk.trim().endsWith("return super.dispatchKeyEvent(e);") && count(dk, "return ") == 1, "Android still ends the screensaver on every button");
        truth(ordered(dk, "guarded(", "shown != null", "Ambient.opens(", "Ambient.overHome(HomeActivity.inFront, HomeActivity.leftFrontAt, startedAt)", "PICK.offer(shown,"),
                "OK leaves word of the title on screen, only over Vesper's Home");
        truth(cut(dream, "private void start() {", "\n    }").contains("shown = null;") && cut(dream, "private void showArt(Bitmap bm, Nuvio.Item item) {", "\n    }").contains("shown = item;"),
                "what's on screen starts empty and follows the pictures");
        truth(cut(home, "@Override protected void onPause() {", "\n    }").contains("inFront = false;\n        leftFrontAt = SystemClock.uptimeMillis();")
                && cut(home, "@Override protected void onResume() {", "\n    }\n").contains("inFront = true;\n        U.MAIN.post(ambientPick);"), "Home notes when it's in front");
        truth(ordered(cut(home, "private final Runnable ambientPick = () -> {", "\n    };"), "if (!resumed || !hasWindowFocus()", "return;", "AmbientDream.PICK.take(",
                "it == null || wakeAt != 0 || settingsOver || sheetOpen()) return;", "if (ambient) exitAmbient(true);", "openFromAmbient(it);"),
                "it opens once Home is really back, and never over something of yours that's open");
        truth(cut(home, "@Override public void onWindowFocusChanged(boolean has) {", "\n    }").contains("if (has) U.MAIN.post(ambientPick);"), "the focus coming back is the other sign");

        // the setup checklist
        String list = cut(settings, "private void buildSetupChecklist() {", "private void openGuidedAccessibility() {");
        truth(ordered(list, "R.string.check_4", "if (screensaverRow(ambientIsScreensaver(), amazonAmbientHere()) != SAVER_FIRE_TV) {",
                "R.string.sec_customize",
                "action(SettingsIndex.SCREENSAVER.title(), Tr.s(R.string.check_saver_help), this::screensaverValue, this::tvScreensaver);", "R.string.check_hide"),
                "the screensaver comes under Customize after the four steps, and not where Amazon's always shows");
        equal("Film artwork and the time when nobody\u2019s using the TV", Tr.s(R.string.check_saver_help), "it says what you'd see");
        equal(4, count(cut(settings, "private int setupDoneCount() {", "private void buildSetupChecklist() {"), "n++;"), "still four steps to finish");
        truth(SettingsIndex.AMBIENT.help().contains("OK opens the title"), "Ambient mode after says what OK does");
    }

    private static void v170FreeTestFixChecks() throws Exception {
        // F7: a channel whose first link hangs used to burn through its other links in milliseconds, each failing
        // with "surface already connected" while the hung player let go; now a link waits for that, then tries again
        truth(LiveVideo.Surfaces.reopen(0, true), "the last older player is released: the waiting link opens");
        truth(!LiveVideo.Surfaces.reopen(1, true), "another older player still holds the surface: keep waiting");
        truth(!LiveVideo.Surfaces.reopen(0, false), "nothing waiting: a release opens nothing");
        truth(LiveVideo.Surfaces.WAIT_MS >= 5_000 && LiveVideo.Surfaces.WAIT_MS <= 20_000,
                "a link waits 5-20 s for the surface before trying anyway");
        equal(1_000L, LiveVideo.Surfaces.tuneLeft(true, 40_000, 10_000, 15_000), "still waiting for the surface: not timed yet");
        equal(5_000L, LiveVideo.Surfaces.tuneLeft(false, 20_000, 10_000, 15_000), "opened 10 s ago: 5 s left");
        equal(0L, LiveVideo.Surfaces.tuneLeft(false, 25_000, 10_000, 15_000), "15 s since it opened: time's up");
        equal(0L, LiveVideo.Surfaces.tuneLeft(false, 90_000, 10_000, 15_000), "long past: time's up, never negative");
        String live = readSource("LiveVideo.java");
        String onError = cut(live, "mp.setOnErrorListener((p, what, extra) -> {", "\n            });");
        truth(onError.contains("Surfaces.retry(releasing, freshTried)") && onError.contains("waitForRelease();")
                && !onError.contains("swapSurface()"), "a surface failure waits for the older player, not just a swap");
        String waitFor = cut(live, "private void waitForRelease() {", "\n    }");
        truth(waitFor.contains("freshTried = true;") && waitFor.contains("release(false);")
                && waitFor.contains("postDelayed(stopWaiting, Surfaces.WAIT_MS)"),
                "the wait marks the second try, lets go of the failed player and has an end");
        truth(cut(live, "releaseOffMain(() -> {", "});\n").contains("Surfaces.reopen(releasing, waitingForRelease)) open();"),
                "each finished release may open the waiting link");
        String open = cut(live, "private void open() {", "requestAudioFocus();");
        truth(open.contains("waitingForRelease = false;") && open.contains("openedAt = SystemClock.elapsedRealtime();"),
                "opening ends any wait and starts the link's clock");
        truth(cut(live, "void stopPlayback() {", "\n    }").contains("removeCallbacks(stopWaiting)"),
                "stopping the channel ends a wait too");
        String guide = readSource("GuideActivity.java");
        truth(guide.contains("checkTuning(token, TUNE_LIMIT_MS);") && !guide.contains("}, TUNE_LIMIT_MS);"),
                "the guide's tuning limit goes through checkTuning");
        truth(cut(guide, "private void checkTuning(final int token, long delay) {", "\n    }")
                .contains("LiveVideo.Surfaces.tuneLeft(video.waiting(), android.os.SystemClock.elapsedRealtime(), video.openedAt(), TUNE_LIMIT_MS)"),
                "it counts from the real open and skips a wait");
        truth(cut(guide, "private void checkTuning(final int token, long delay) {", "\n    }").contains("if (left > 0) checkTuning(token, left);"),
                "time left: it looks again then, instead of moving on");

        // F1: Search settings names the TV's settings row as the screen does, and finds it by that name
        equal(0, SettingsIndex.systemTag("shield"), "a Shield shows the Shield's name");
        equal(0, SettingsIndex.systemTag("shield hdmi"), "with inputs too");
        equal(1, SettingsIndex.systemTag("xgimi hdmi"), "a projector shows the projector's name");
        equal(2, SettingsIndex.systemTag(""), "anything else the plain one");
        equal(2, SettingsIndex.systemTag("hdmi"), "a TV with inputs the plain one");
        equal("Shield settings", SettingsIndex.shownTitle(SettingsIndex.SYSTEM, "shield"), "on a Shield");
        equal("System settings", SettingsIndex.shownTitle(SettingsIndex.SYSTEM, ""), "elsewhere");
        equal(SettingsIndex.REMOTE.title(), SettingsIndex.shownTitle(SettingsIndex.REMOTE, "shield"), "other rows: their title");
        equal("device.system", firstHit("shield settings", "shield"), "\"shield settings\" finds it on a Shield");
        equal("device.system", firstHit("shield", "shield"), "\"shield\" too");
        equal("device.system", firstHit("tv settings", "shield"), "\"tv settings\" too (a search-only name)");
        equal("device.system", firstHit("android settings", "shield"), "\"android settings\" too");
        equal("device.system", firstHit("tv settings", ""), "and elsewhere");
        equal("device.system", firstHit("system settings", "shield"), "the plain name still works on a Shield");
        truth(!"device.system".equals(firstHit("shield", "")), "a box that isn't a Shield isn't found by \"shield\"");
        String settings = readSource("SettingsActivity.java");
        truth(cut(settings, "private CharSequence resultText(SettingsIndex.Def d) {", "\n    }")
                .contains("SettingsIndex.shownTitle(d, device())"), "the result shows the device's name");
        truth(cut(settings, "private String systemSettingsName() {", "\n    }")
                .contains("SettingsIndex.shownTitle(SettingsIndex.SYSTEM, device())"), "the rail row and the result agree");

        // F2: "netflix" finds Remote buttons (which also holds Shield's Netflix button toggle in 1.8.0)
        List<String> netflix = new ArrayList<>();
        for (SettingsIndex.Def d : SettingsIndex.find(searchAll(), "netflix", "shield", 6)) netflix.add(d.id);
        truth(netflix.contains("device.remote"), "\"netflix\" finds Remote buttons: " + netflix);

        // F9: NVIDIA's Input Viewer is a tool ("inpu-tv-iewer" read as a TV app)
        equal(Apps.TOOLS, Apps.guess(null, "com.nvidia.inputviewer"), "Input Viewer goes under Tools");

        // F3: the row says Ambient mode like the rows around it
        equal("Clock in Ambient mode", SettingsIndex.AMBIENT_CLOCK.title(), "Ambient with a capital, as elsewhere");

        // F4: the Watchlist pill keeps the width of its longest label, so Close doesn't move
        equal(Watchlist.State.values().length, Watchlist.saveLabels().size(), "every label the pill can show");
        truth(Watchlist.saveLabels().contains(Watchlist.saveLabel(Watchlist.State.SAVED))
                && Watchlist.saveLabels().contains(Watchlist.saveLabel(Watchlist.State.NOT_SAVED)), "saved and not saved among them");
        String sheet = readSource("DetailsSheet.java");
        truth(cut(sheet, "saveBtnText = saveRef[0];", "actionsRow.addView(saveBtn")
                .contains("saveBtnText.setMinWidth((int) Math.ceil(widest));"), "the pill is as wide as its longest label");
    }

    /** 1.7.0: the last texts (profile picker, sleep timer, weather, greetings, menus, memory sizes), from strings.xml. */
    private static void v170LastMoveChecks(final HostText en) throws Exception {
        equal("because you liked Dune", HomeActivity.fyReasonPhrase("Because you liked Dune"), "a pick's reason after the heading");
        equal("because you watched The Bear", HomeActivity.fyReasonPhrase(Tr.s(R.string.st_because_watched, "The Bear")), "and the other reason");
        equal(null, HomeActivity.fyReasonPhrase("For you"), "an older pick without a reason");
        equal("2.5 GB", MemStats.mb(2_621_440L), "a size in GB, one decimal");
        equal("500 MB", MemStats.mb(512_000L), "a size in MB");
        equal("Back to continue as Mila", Tr.s(R.string.po_back_continue, "Mila"), "Back keeps the profile that was on");
        equal("Nothing found for \u201cxyz\u201d", Tr.s(R.string.gm_nothing_found, "xyz"), "nothing found, with what was typed");
        String home = readSource("HomeActivity.java");
        truth(!home.contains("channel.startsWith(\"Because \")"), "the reason isn't known by its English");
        // No English word written straight into a view: one word in small letters slips past the texts finder.
        java.util.regex.Pattern literal = java.util.regex.Pattern.compile("\\.setText\\(\"[^\"]*[A-Za-z][^\"]*\"\\)");
        for (java.io.File f : new java.io.File("launcher/src/com/vesper/home").listFiles()) {
            if (!f.getName().endsWith(".java")) continue;
            java.util.regex.Matcher m = literal.matcher(readSource(f.getName()));
            truth(!m.find(), f.getName() + ": a view gets its words from strings.xml" + (m.hitEnd() ? "" : " (" + m.group() + ")"));
        }
        Tr.use(new Tr.Source() {
            @Override public String text(int id, boolean english) {
                if (id == R.string.tr_language) return english ? "en" : "de"; // texts "in German", so numbers are too
                if (english) return en.text(id, true);
                return "\u00ab" + en.text(id, true) + "\u00bb";
            }
            @Override public String plural(int id, int count, boolean english) {
                return english ? en.plural(id, count, true) : "\u00ab" + en.plural(id, count, true) + "\u00bb";
            }
            @Override public java.util.Locale locale() { return java.util.Locale.GERMAN; }
        });
        try {
            equal("\u00ab45m\u00bb", Nuvio.duration(45 * 60_000L), "a short runtime, in the TV's language");
            equal("\u00ab1h 25m\u00bb", Nuvio.duration(85 * 60_000L), "a long one");
            equal("\u00ab2,5 GB\u00bb", MemStats.mb(2_621_440L), "a size with the language's own decimal sign");
            equal("\u00ab500 MB\u00bb", MemStats.mb(512_000L), "a size in MB, in the TV's language");
            equal("\u00abAutomatic\u00bb", Weather.locationValue(new MapPrefs()), "the weather place, in the TV's language");
            equal("\u00abGood evening\u00bb", HomeActivity.greeting(19), "the evening, in the TV's language");
        } finally {
            Tr.use(en);
        }
        // From 20:00 the greeting is a text of its own, so Spanish can say "buenas noches" there.
        Tr.use(new Tr.Source() {
            @Override public String text(int id, boolean english) {
                if (!english && id == R.string.hm_good_late_evening) return "Buenas noches";
                if (!english && id == R.string.hm_good_evening) return "Buenas tardes";
                return en.text(id, true);
            }
            @Override public String plural(int id, int count, boolean english) { return en.plural(id, count, true); }
            @Override public java.util.Locale locale() { return java.util.Locale.ENGLISH; }
        });
        try {
            equal("Buenas tardes", HomeActivity.greeting(17), "17:00 is the evening");
            equal("Buenas tardes", HomeActivity.greeting(19), "until 20:00");
            equal("Buenas noches", HomeActivity.greeting(20), "from 20:00 the late evening");
            equal("Buenas noches", HomeActivity.greeting(23), "until midnight");
        } finally {
            Tr.use(en);
        }
        for (String f : new String[] {"GlassMenu.java", "ProfileOverlay.java", "Weather.java", "SleepReceiver.java", "AtmosphereView.java"}) {
            String code = readSource(f).replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\n]*", "");
            truth(!code.contains("\"Cancel\"") && !code.contains("\"Add profile\"") && !code.contains("\"Automatic") && !code.contains("\"Merry")
                    && !code.contains("\"Sleep timer"), f + ": its texts come from strings.xml");
        }
    }

    /** 1.7.0: Continue watching's lines, the weather, profiles, wallpapers, backups and the plain screen, from strings.xml. */
    private static void v170HomeBitsMoveChecks(final HostText en) throws Exception {
        equal("1h 25m", Nuvio.duration(5_100_000L), "a duration, as the runtime is written");
        equal("25m", Nuvio.duration(1_500_000L), "minutes only");
        equal("Open in app", Nuvio.Resume.label(-1, 0, " "), "no app name: a whole sentence");
        equal("Open in Nuvio", Nuvio.Resume.label(-1, 0, "Nuvio"), "the app's name");
        equal("S2 E5", Tr.s(R.string.episode_code, "2", "5"), "a season and episode as the TV provider gives them");
        String nuvio = readSource("Nuvio.java"), streaming = readSource("Streaming.java");
        truth(nuvio.contains("it.episode = Tr.s(R.string.episode_code, sn, en) + (TextUtils.isEmpty(ep) ? \"\" : \"  \" + ep);\n            it.numbered = true;"),
                "the episode line in the TV's language, and a flag that says it has numbers");
        equal(2, count(streaming, "it.numbered || (!TextUtils.isEmpty(it.episode) && it.episode.matches("),
                "a series is known by the flag, not by English letters (the pattern stays for older items)");
        truth(readSource("Watchlist.java").contains("x.numbered = it.numbered;"), "a Watchlist copy keeps the flag");
        equal("Rain", WeatherGlyph.describe(61), "the weather in words");
        equal("Profile", Profiles.Model.sanitizeName("  "), "a profile without a name");
        equal("Me", Profiles.Model.defaultList(null).get(0).name, "the first profile");
        equal(Profiles.PALETTE.length, Profiles.PALETTE_NAMES.length, "each colour has a name");
        equal("Coral", Tr.t(Profiles.PALETTE_NAMES[0]), "a colour's name");
        equal("There are already 20 wallpapers on this TV: remove one first", Tr.n(R.plurals.wp_full, 20), "a full TV");
        equal("That picture is too small for a TV (at least 640x360)", Tr.s(R.string.wp_too_small, 640, 360), "the smallest size");
        equal("Restored settings and 3 profiles", Tr.n(R.plurals.bk_restored_profiles, 3), "a restore with profiles");
        equal("Pick a passphrase of 8 to 256 characters.", Tr.s(R.string.bk_passphrase_length, 8, 256), "the passphrase's length");

        Tr.use(new Tr.Source() {
            @Override public String text(int id, boolean english) {
                if (english || id == R.string.tr_language) return en.text(id, english);
                return "\u00ab" + en.text(id, true) + "\u00bb";
            }
            @Override public String plural(int id, int count, boolean english) {
                return english ? en.plural(id, count, true) : "\u00ab" + en.plural(id, count, true) + "\u00bb";
            }
            @Override public java.util.Locale locale() { return java.util.Locale.ENGLISH; }
        });
        try {
            equal("\u00abNext episode\u00bb", Nuvio.Resume.heroLabel(Nuvio.Resume.NEXT), "the hero, in the TV's language");
            equal("\u00ab\u00ab1h 25m\u00bb left\u00bb", Tr.s(R.string.nv_left, Nuvio.duration(5_100_000L)), "time left, in the TV's language");
            equal("\u00abFog\u00bb", WeatherGlyph.describe(45), "the weather, in the TV's language");
            equal("\u00abMe\u00bb", Profiles.Model.defaultList("").get(0).name, "the first profile, in the TV's language");
            truth(new Backup.Seal.WrongPassphrase().getMessage().startsWith("\u00abWrong passphrase"), "a wrong passphrase, in the TV's language");
            boolean said = false;
            try {
                Backup.Seal.seal("{}", "short".toCharArray(), new java.security.SecureRandom(), 1000);
            } catch (IllegalArgumentException e) {
                said = e.getMessage().startsWith("\u00abPick a passphrase of 8 to 256");
            }
            truth(said, "a short passphrase, in the TV's language");
        } finally {
            Tr.use(en);
        }
    }

    /** What's new (1.8.0's own highlights), All apps and a service's page, from strings.xml. */
    private static void v170WhatsNewAppsServiceMoveChecks(final HostText en) throws Exception {
        equal("Find this again under Settings \u203a Backup & updates",
                Tr.s(R.string.wn_find_again, Tr.s(R.string.search_rail_page) + " \u203a " + Tr.s(R.string.page_backup)), "where the card is again, as before");
        equal("All shelves together", Tr.t(WhatsNew.ITEMS[0].title), "1.8.2's highlight");
        String wn = readSource("WhatsNew.java");
        truth(ordered(cut(wn, "void dismiss() {", "\n        }\n"), "restoreSiblings();", "if (onClosed != null) onClosed.run();", "final FrameLayout gone = scrim;", "host.post(() -> {", "host.removeView(gone);"),
                "the focus is back on Home before the card goes: Search doesn't flash (seen on a Shield)");
        truth(!wn.contains("new Item(Icon.SEARCH, Profiles.PALETTE[0], \"") && wn.contains("Tr.t(it.title)") && wn.contains("Tr.t(it.text)"),
                "the highlights are texts, drawn in the TV's language");
        equal("Move to Watch", Tr.s(R.string.aa_move_to, Tr.s(R.string.aa_watch)), "an app's menu: move it to a group");
        String apps = readSource("AllAppsActivity.java");
        truth(apps.contains("Tr.s(R.string.aa_ok_open) + \"  \\u00b7  \" + Tr.s(R.string.aa_long_press)"), "the two hints side by side, as before");
        equal("US catalog", Tr.s(R.string.sv_catalog, "US"), "a service's catalog from another country");
        equal("TMDB key needed for the Netherlands", Tr.s(R.string.sv_key_needed, "the Netherlands"), "a key needed for a country");
        equal("Streaming on Nuvio", Tr.s(R.string.sv_streaming_on, "Nuvio"), "the kicker");

        Tr.use(new Tr.Source() {
            @Override public String text(int id, boolean english) {
                if (english || id == R.string.tr_language) return en.text(id, english);
                return "\u00ab" + en.text(id, true) + "\u00bb";
            }
            @Override public String plural(int id, int count, boolean english) {
                return english ? en.plural(id, count, true) : "\u00ab" + en.plural(id, count, true) + "\u00bb";
            }
            @Override public java.util.Locale locale() { return java.util.Locale.ENGLISH; }
        });
        try {
            for (WhatsNew.Item it : WhatsNew.ITEMS) {
                truth(Tr.t(it.title).startsWith("\u00ab") && Tr.t(it.text).startsWith("\u00ab"), "a highlight in the TV's language: " + Tr.en(it.title));
            }
        } finally {
            Tr.use(en);
        }
    }

    /** 1.7.0: the avatars' names, why an add-on can't be reached, and why an update can't be installed, from strings.xml. */
    private static void v170AvatarsAddonsUpdatesMoveChecks(final HostText en) throws Exception {
        equal("Fox", AvatarArt.labelFor("fox"), "an avatar's name");
        equal("Clapper", AvatarArt.labelFor("clapper"), "the clapperboard");
        equal("the add-on refused (HTTP 401); check its settings", Tr.s(R.string.sm_http_refused, 401), "an add-on refusing, with the code");
        equal("GitHub answered HTTP 502", Tr.s(R.string.upd_http, 502), "GitHub's answer code");
        String stremio = readSource("Stremio.java"), updater = readSource("Updater.java");
        equal(0, count(stremio, "new Failure(\""), "every add-on failure comes from strings.xml");
        equal(0, count(updater, "new IOException(\""), "every update failure comes from strings.xml");
        truth(stremio.contains("static final String UA = \"VesperHome (Android TV; Stremio add-on client)\";"),
                "the add-on client's name for servers stays as it is (it's no text on screen)");

        Tr.use(new Tr.Source() {
            @Override public String text(int id, boolean english) {
                if (english || id == R.string.tr_language) return en.text(id, english);
                return "\u00ab" + en.text(id, true) + "\u00bb";
            }
            @Override public String plural(int id, int count, boolean english) {
                return english ? en.plural(id, count, true) : "\u00ab" + en.plural(id, count, true) + "\u00bb";
            }
            @Override public java.util.Locale locale() { return java.util.Locale.ENGLISH; }
        });
        try {
            equal("\u00abOwl\u00bb", AvatarArt.labelFor("owl"), "an avatar's name in the TV's language");
            equal("headphones", AvatarArt.labelFor("headphones").replace("\u00ab", "").replace("\u00bb", "").toLowerCase(java.util.Locale.ROOT),
                    "a name still follows its key");
            equal("\u00abYou're on the latest version (v1.6.0)\u00bb", Updater.Meta.upToDate("1.6.0"), "up to date, in the TV's language");
            truth(Updater.Meta.installVerdict("com.vesper.home", 10303, new HashSet<>(Arrays.asList("k")), "com.vesper.home", 10303,
                    new HashSet<>(Arrays.asList("k"))).startsWith("\u00abThis TV already has"), "an install refused, in the TV's language");
        } finally {
            Tr.use(en);
        }
    }

    /** 1.7.0: Details' date note and Search's texts from strings.xml; day and month names follow the texts' language. */
    private static void v170DatesSearchMoveChecks(final HostText en) throws Exception {
        java.time.LocalDate today = java.time.LocalDate.of(2026, 12, 10);
        equal("Starts tomorrow", Dates.series("Planned", "2026-12-11", null, 0, 0, null, 0, 0, today), "a start tomorrow, a sentence of its own");
        equal("New episode Sat 12 Dec \u00b7 S2 E5",
                Dates.series("Returning Series", "2024-01-01", "2026-12-12", 2, 5, "2026-12-05", 2, 4, today), "a date in the sentence");
        equal("S2 E5", Tr.s(R.string.episode_code, 2, 5), "a season and episode, short");
        String dates = readSource("Dates.java");
        truth(!dates.contains("\"Mon\"") && !dates.contains("\"Jan\"") && !dates.contains("\"today\"") && !dates.contains("\"tomorrow\""),
                "no English day or month names, and no today or tomorrow joined into sentences");
        truth(dates.contains("DateTimeFormatter.ofPattern(Tr.datePattern(l, english, fields), l)") && dates.contains("java.util.Locale l = Tr.locale();"),
                "dates in the language of the texts, in its own order");
        equal("Press Voice or type to search movies, series, actors, directors, and apps.",
                Tr.s(R.string.sr_press_voice, Tr.s(R.string.sr_voice)), "the hint names the Voice button");
        equal("Searching TMDB for \"Dune\"\u2026", Tr.s(R.string.sr_searching_for, "Dune"), "searching, with the words searched for");
        equal("No matches found for \"x y\".", Tr.s(R.string.sr_no_matches, "x y"), "nothing found");
        String search = readSource("SearchSheet.java");
        truth(!search.contains("press Voice") && !search.contains("Press Voice") && !search.contains("\"Voice\""), "Search names the Voice button with its text");
        for (String line : search.split("\n")) {
            if (line.contains("emptyHint.setText(") || line.contains("voiceLabel.setText(") || line.contains("msg = ")) {
                truth(!line.contains(" + "), "a Search message is one whole text, nothing joined to it in code: " + line.trim());
            }
        }

        Tr.use(new Tr.Source() {
            @Override public String text(int id, boolean english) {
                if (english || id == R.string.tr_language) return en.text(id, english);
                return "\u00ab" + en.text(id, true) + "\u00bb";
            }
            @Override public String plural(int id, int count, boolean english) {
                return english ? en.plural(id, count, true) : "\u00ab" + en.plural(id, count, true) + "\u00bb";
            }
            @Override public java.util.Locale locale() { return java.util.Locale.ENGLISH; }
        });
        try {
            equal("\u00abNew episode tomorrow\u00bb \u00b7 \u00abS2 E5\u00bb",
                    Dates.series("Returning Series", "2024-01-01", "2026-12-11", 2, 5, null, 0, 0, today), "the date note in the TV's language");
            equal("\u00abAt home since 14 Oct\u00bb", Dates.film(java.util.Collections.singletonList(new String[] {"BE", "4", "2026-10-14"}), "BE", today),
                    "at home since, in the TV's language");
            equal("\u00abEnded\u00bb", Dates.series("Ended", null, null, 0, 0, null, 0, 0, today), "ended, in the TV's language");
            equal("\u00abPress \u00abVoice\u00bb or type to search movies, series, actors, directors, and apps.\u00bb",
                    Tr.s(R.string.sr_press_voice, Tr.s(R.string.sr_voice)), "the Voice button's own name in the hint");
        } finally {
            Tr.use(en);
        }
    }

    /** 1.7.0: the Details sheet's texts and the Watchlist button's come from strings.xml; the vote count keeps its separators. */
    private static void v170DetailsMoveChecks(final HostText en) throws Exception {
        equal("1 vote", Tr.n(R.plurals.ds_votes, 1, "1"), "one vote");
        equal("31,482 votes", Tr.n(R.plurals.ds_votes, 31482, "31,482"), "votes, the number as the TV writes it");
        equal("All (12)", Tr.s(R.string.ds_filter_all, 12), "a person's filter, with its count");
        equal("Directing (3)", Tr.s(R.string.ds_filter_directing, 3), "directing");
        equal("Tom Hanks as Chuck Noland", Tr.s(R.string.ds_cast_as, "Tom Hanks", "Chuck Noland"), "a cast photo, read out");
        equal("+ Watchlist", Watchlist.saveLabel(Watchlist.State.NOT_SAVED), "not saved: + Watchlist");
        equal("Removing\u2026", Watchlist.saveLabel(Watchlist.State.REMOVING), "while removing");
        String sheet = readSource("DetailsSheet.java");
        truth(sheet.contains("pill(false, -1, Watchlist.saveLabel(Watchlist.State.NOT_SAVED), saveRef"),
                "Details' Save button starts with Watchlist's own label (one text, not two)");
        truth(sheet.contains("Tr.n(R.plurals.ds_votes, (int) Math.min(d.voteCount, Integer.MAX_VALUE), NumberFormat.getIntegerInstance().format(d.voteCount))"),
                "the vote count picks the form and keeps the TV's separators");
        truth(!sheet.contains("\" votes\"") && !sheet.contains("\" as \""), "no English joined into the vote count or a cast name");

        Tr.use(new Tr.Source() {
            @Override public String text(int id, boolean english) {
                if (english || id == R.string.tr_language) return en.text(id, english);
                return "\u00ab" + en.text(id, true) + "\u00bb";
            }
            @Override public String plural(int id, int count, boolean english) {
                return english ? en.plural(id, count, true) : "\u00ab" + en.plural(id, count, true) + "\u00bb";
            }
            @Override public java.util.Locale locale() { return java.util.Locale.ENGLISH; }
        });
        try {
            equal("\u00ab\u2039 Back to Heat\u00bb", DetailsSheet.backTo("Heat", "1995", "Collateral"), "Back to, in the TV's language");
            equal("\u00ab\u2713 Saved\u00bb", Watchlist.saveLabel(Watchlist.State.SAVED), "Saved, in the TV's language");
            equal("\u00ab2,001 votes\u00bb", Tr.n(R.plurals.ds_votes, 2001, "2,001"), "votes, in the TV's language");
        } finally {
            Tr.use(en);
        }
    }

    private static void v170AddonsMoveChecks(final HostText en) throws Exception {
        long now = 1_000_000_000L;
        equal("1 min ago", Addons.Health.ago(now - 60_000, now), "a minute");
        equal("3 h ago", Addons.Health.ago(now - 3 * 3_600_000L, now), "hours");
        equal("4 days ago", Addons.Health.ago(now - 4 * 86_400_000L, now), "days");
        equal("2 with a problem", Addons.Health.problems(Arrays.asList(failing(now), failing(now), null)), "two with a problem");
        Stremio.Manifest m = new Stremio.Manifest();
        m.catalogs.add(cat("tv", false, false));
        equal("1 channel list in Live TV", Addons.uses(m), "one channel list");
        m.catalogs.add(cat("tv", false, false));
        m.catalogs.add(cat("movie", false, false));
        equal("2 channel lists in Live TV  ·  1 list for the Watchlist shelf", Addons.uses(m), "what an add-on is used for");
        m.catalogs.add(cat("series", false, false));
        truth(Addons.uses(m).endsWith("2 lists for the Watchlist shelf"), "two lists");
        equal("there are already 12 add-ons on this TV; remove one first", Tr.n(R.plurals.ad_full, 12), "a full TV");

        final String[] hidden = {"«(link hidden)»"};
        Tr.use(new Tr.Source() {
            @Override public String text(int id, boolean english) {
                if (english || id == R.string.tr_language) return en.text(id, english);
                return id == R.string.ad_link_hidden ? hidden[0] : "«" + en.text(id, true) + "»";
            }
            @Override public String plural(int id, int count, boolean english) {
                return english ? en.plural(id, count, true) : "«" + en.plural(id, count, true) + "»";
            }
            @Override public java.util.Locale locale() { return java.util.Locale.ENGLISH; }
        });
        try {
            Addons.Health h = new Addons.Health();
            equal("«Not used since the TV started»", Addons.Health.describe(h, now), "an unused add-on, in the TV's language");
            h.ok(now - 5 * 60_000);
            equal("«Working» · «5 min ago»", Addons.Health.describe(h, now), "working, and when");
            h.failed("no answer", true, now - 60_000);
            equal("«Problem «1 min ago»: no answer» · «showing saved lists»", Addons.Health.describe(h, now),
                    "a problem, when, and that saved lists stand in");
            equal("«yesterday»", Addons.Health.ago(now - 86_400_000L - 5, now), "yesterday");
            equal("«a problem»", Addons.Health.problems(Arrays.asList(failing(now))), "one add-on with a problem");
            equal("«it didn't answer»", Addons.Health.safe(""), "no message");
            truth(Addons.removeText(null).startsWith("«Removes its link") && Addons.uses(m).startsWith("«2 channel lists"),
                    "removing one, and what it's used for");
            hidden[0] = "(lien $1 \\ caché)";
            equal("see (lien $1 \\ caché) now", Addons.Health.safe("see https://x.example/a/manifest.json now"),
                    "a translation with $ and \\ replaces the link as written");
        } finally {
            Tr.use(en);
        }
        String src = readSource("Addons.java");
        truth(!src.contains("new Stremio.Failure(\"") && !src.contains("return \"Working") && !src.contains("\" min ago\"")
                && src.contains("? Tr.s(R.string.series) : Tr.s(R.string.films);"), "no reason, line or label of the add-ons' in English");
        List<String> left = new ArrayList<>();
        for (String line : file("launcher/tests/texts-to-move.tsv").split("\n")) {
            if (line.startsWith("move\tAddons.")) left.add(line);
        }
        equal(new ArrayList<String>(), left, "nothing of the add-ons' is still to move");
    }

    private static Addons.Health failing(long now) {
        Addons.Health h = new Addons.Health();
        h.failed("x", false, now - 1000);
        return h;
    }

    /**
     * Names follow the texts (1.7.0): languages and countries are named in the language Vesper's texts are in, which
     * is the TV's only when Vesper has it; a TV in a language Vesper doesn't have yet gets English texts and names.
     */
    private static void v170TextLanguageChecks(final HostText en) throws Exception {
        equal(java.util.Locale.ENGLISH, Tr.locale(), "the English texts: English names");
        equal("German", Tr.languageName("de", "German", Tr.locale()), "so a language keeps Vesper's English name");
        equal("en", Tr.s(R.string.tr_language), "the English says it is English");
        final String[] mark = {"nl"};
        final java.util.Locale[] tv = {new java.util.Locale("nl", "BE")};
        Tr.use(new Tr.Source() {
            @Override public String text(int id, boolean english) {
                if (id != R.string.tr_language || english) return en.text(id, english);
                if (mark[0] == null) throw new IllegalArgumentException("no text with id " + id);
                return mark[0];
            }
            @Override public String plural(int id, int count, boolean english) { return en.plural(id, count, english); }
            @Override public java.util.Locale locale() { return tv[0]; }
        });
        try {
            equal(new java.util.Locale("nl", "BE"), Tr.locale(), "a Dutch TV with Dutch texts: the TV's own");
            equal("Duits", Tr.languageName("de", "German", Tr.locale()), "German named in Dutch");
            equal("Duitsland", Tr.countryName("DE", "Germany", Tr.locale()), "and Germany");
            mark[0] = "en"; // Vesper has no Swedish: Android falls back to the English strings.xml
            tv[0] = new java.util.Locale("sv", "SE");
            equal(java.util.Locale.ENGLISH, Tr.locale(), "a Swedish TV gets the English texts, so English names");
            equal("German", Tr.languageName("de", "German", Tr.locale()), "German, not the Swedish name");
            equal("Germany", Tr.countryName("DE", "Germany", Tr.locale()), "Germany, too");
            mark[0] = "nl";
            tv[0] = null;
            equal(java.util.Locale.ENGLISH, Tr.locale(), "the TV's language unknown: English");
            mark[0] = null;
            tv[0] = new java.util.Locale("nl");
            equal(java.util.Locale.ENGLISH, Tr.locale(), "no mark to read: English");
            Tr.use(null);
            equal(java.util.Locale.ENGLISH, Tr.locale(), "before Tr is set up: English");
        } finally {
            Tr.use(en);
        }
        // Every call of the name helpers asks Tr which language, never the TV's own setting.
        int calls = 0, asked = 0;
        java.io.File[] files = new java.io.File("launcher/src/com/vesper/home").listFiles();
        truth(files != null && files.length > 20, "the sources are found");
        for (java.io.File f : files) {
            if (!f.getName().endsWith(".java")) continue;
            String src = readSource(f.getName());
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("Tr\\.(languageName|countryName)\\(").matcher(src);
            while (m.find()) {
                calls++;
                int end = src.indexOf(';', m.end());
                if (end > 0 && src.substring(m.end(), end).contains("Tr.locale())")) asked++;
            }
        }
        truth(calls >= 2 && asked == calls, "every language or country name is asked in the texts' language (" + asked + " of " + calls + ")");
    }

    private static void v170SettingsPilotChecks(HostText en) throws Exception {
        String[] langs = {"nl", "fr", "de", "it", "es", "pt", "pl"};
        Tr.use(en);
        SettingsIndex.Def remote = SettingsIndex.REMOTE;
        truth(remote.moved() && remote.titleId == R.string.remote_title && remote.helpId == R.string.set_device_remote_help
                && remote.wordsId == R.string.set_device_remote_words, "Remote buttons takes its texts from strings.xml");
        equal("Remote buttons", remote.title(), "the English title");
        equal("Give a spare button on the remote a job: an app, All apps, Live TV or Vesper's settings", remote.help(), "and help line");
        equal("[Remote buttons]", remote.tags().toString(), "found on screen by the title it shows");
        equal("device.remote", firstHit("remote buttons", ""), "Search finds it in English");
        equal("device.remote", firstHit("remap", ""), "and by its other words");

        HostText nl = HostText.read("launcher/translations/values-nl/strings.xml");
        Tr.use(draftText("nl", en));
        equal(nl.strings.get("remote_title"), remote.title(), "a TV in Dutch: the Dutch title, at once (nothing kept from English)");
        equal(nl.strings.get("set_device_remote_help"), remote.help(), "and help line");
        equal("[" + nl.strings.get("remote_title") + "]", remote.tags().toString(), "the row is found by the Dutch title it shows");
        equal("Device & storage  \u00b7  " + nl.strings.get("set_device_remote_help"), remote.detail("Device & storage"), "a result's second line in Dutch");
        equal("device.remote", firstHit("afstandsbediening", ""), "Search finds it by a Dutch word of its title");
        equal("device.remote", firstHit("hoe wijzig ik de knoppen", ""), "Dutch small words are left out of a question");
        equal("device.remote", firstHit("sneltoets", ""), "and by a Dutch search word");
        equal("device.remote", firstHit("remote buttons", ""), "the English still finds it on a Dutch TV");
        equal("layout.weather", firstHit("weather", ""), "a row that hasn't moved yet: as before");
        String value = Tr.n(R.plurals.remote_count, 3);
        equal("3 ingesteld", value, "its value, filled in, from the Dutch plural");

        Tr.use(en);
        equal("Remote buttons", remote.title(), "and back to English when the TV is");
        equal("", firstHit("afstandsbediening", ""), "a Dutch word finds nothing on an English TV");

        Set<String> cats = new HashSet<>();
        for (SettingsActivity.Cat c : SettingsActivity.categories(true)) cats.add(c.id);
        for (String lang : langs) {
            Tr.use(draftText(lang, en));
            equal("[]", SettingsIndex.check(searchAll(), cats).toString(), lang + ": the definitions stay sound (no title twice on a page, no link)");
            equal("device.remote", firstHit(remote.title(), ""), lang + ": the title it shows finds it");
            truth(!remote.title().isEmpty() && !remote.help().isEmpty(), lang + ": a title and a help line");
        }
        Tr.use(en);

        // a translation that gives two settings on one page the same title: a search jump couldn't tell them apart
        final Tr.Source clash = new Tr.Source() {
            @Override public String text(int id, boolean english) { return !english && id == R.string.remote_title ? "Network" : en.text(id, true); }
            @Override public String plural(int id, int count, boolean english) { return en.plural(id, count, true); }
            @Override public java.util.Locale locale() { return java.util.Locale.ENGLISH; }
        };
        Tr.use(clash);
        String clashes = SettingsIndex.check(searchAll(), cats).toString();
        truth(clashes.contains("device.network: title twice on its page") || clashes.contains("device.remote: title twice on its page"),
                "a translated title that repeats another on its page is found");
        Tr.use(en);

        equal("wylacz", SettingsIndex.norm("wy\u0142\u0105cz"), "Polish \u0142 becomes l, not a gap");
        equal("grosse", SettingsIndex.norm("Gr\u00f6\u00dfe"), "German \u00df becomes ss");
        equal("oeuvre ae o d", SettingsIndex.norm("\u0153uvre \u00e6 \u00f8 \u0111"), "and the other letters NFD keeps whole");

        // the row: built from its definition, tagged with the title it shows, which is what a search jump looks for
        String settings = readSource("SettingsActivity.java");
        truth(settings.contains("action(SettingsIndex.REMOTE.title(), rowHelp(SettingsIndex.REMOTE), this::remoteButtonsValue, this::remoteButtons);"), "Settings builds the row from SettingsIndex.REMOTE (its title; on a Fire TV its own help line)");
        truth(settings.contains("private LinearLayout action(SettingsIndex.Def d, Text value, Runnable onClick) {\n        return action(d.title(), d.help(), value, onClick, isPersonalRow(d.id));"),
                "with its title and help in the TV's language");
        truth(settings.contains("        row.setTag(title);\n"), "and a row is tagged with the title it shows");
        truth(settings.contains("List<String> tags = SettingsIndex.tags(d);"), "a search jump looks for the definition's tags");
        String tr = readSource("Tr.java");
        truth(tr.contains("static String t(int id) {\n        return get(source, id, 0, false, null);"), "Tr.t falls back to English like Tr.s");

        // the whole index after the pilot: every setting from strings.xml; what a row is found by is what it shows
        List<String> notMoved = new ArrayList<>();
        for (SettingsIndex.Def d : SettingsIndex.defs()) if (!d.moved()) notMoved.add(d.id);
        equal("[]", notMoved.toString(), "every setting takes its title, help, search words and tags from strings.xml");
        List<String> comparedInEnglish = new ArrayList<>();
        for (SettingsIndex.Def d : SettingsIndex.defs()) {
            Set<String> shown = new LinkedHashSet<>(d.tags());
            shown.add(d.title());
            for (String t : shown) {
                String q = "\"" + t.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
                if (settings.contains(q + ".equals(") || settings.contains(".equals(" + q + ")") || settings.contains("focusRow(" + q + ")"))
                    comparedInEnglish.add(d.id + ": " + t);
            }
        }
        equal("[]", comparedInEnglish.toString(), "Settings never matches a row by a setting's English title or tag (it asks the index)");
        List<String> prompts = new ArrayList<>();
        for (java.io.File f : new java.io.File("launcher/src/com/vesper/home").listFiles()) {
            if (f.getName().endsWith(".java") && file("launcher/src/com/vesper/home/" + f.getName()).contains("EXTRA_PROMPT, \"")) prompts.add(f.getName());
        }
        equal("[]", prompts.toString(), "voice search's prompt comes from strings.xml (the text scan skips putExtra)");
        truth(file("launcher/res/values/strings.xml").contains("<string name=\"set_look_atmosphere_tag\" translatable=\"false\">Atmosphere:</string>")
                && settings.contains("pill.setTag(SettingsIndex.ATMOSPHERE.tag() + lab);"),
                "the Atmosphere pills' tag is a key, the same in every language, and ends in the colon a prefix search needs");
        truth(settings.contains("row.setTag(SettingsIndex.SLEEP.title());") && settings.contains("V.text(this, SettingsIndex.SLEEP.title(), 10.5f"),
                "the rail's Sleep timer shows, and is found by, the index's title");
        truth(settings.contains("focusRow(SettingsIndex.ADD_PROFILE.tag())")
                && settings.contains("action(SettingsIndex.ADD_PROFILE.tag(), SettingsIndex.ADD_PROFILE.help(),"),
                "+ Add profile is shown, and found, by the same text");
        truth(settings.contains("return SettingsIndex.shownTitle(SettingsIndex.SYSTEM, device());")
                && settings.contains("final String name = systemSettingsName();"),
                "System settings: its name on each device comes from the index's tags (on the rail footer)");
        for (String lang : langs) {
            Tr.use(draftText(lang, en));
            List<String> sys = SettingsIndex.tags(SettingsIndex.SYSTEM);
            truth(sys.size() == 3 && sys.get(2).equals(SettingsIndex.SYSTEM.title()), lang + ": System settings' third name is its title");
            truth(SettingsIndex.ATMOSPHERE.tag().equals("Atmosphere:"), lang + ": the Atmosphere key stays as it is");
        }
        Tr.use(en);
    }

    private static void v170LangRules() throws Exception {
        // 1. Before the app has started there's no text yet, and no crash either
        Tr.use(null);
        equal("", Tr.s(0), "no source: empty, never a crash");
        equal("", Tr.s(0, "x"), "also with something to fill in");
        equal("", Tr.n(0, 2), "and a plural");

        // 2. Filling in, as Android's own getString does
        String[] en = {"Open %s", "%d button", "%d buttons", "%1$s: %2$d", "100% sure", "Button %d", "%1$d of %2$s"};
        Tr.use(fakeText(java.util.Locale.ENGLISH, en, en));
        equal("Open Player", Tr.s(0, "Player"), "something filled in");
        equal("100% sure", Tr.s(4), "a text asked for without anything to fill in is never run through the formatter");
        equal("Open %s", Tr.s(0), "as it's written");
        equal("Open %s", Tr.s(0, (Object[]) null), "nor with nothing at all");
        equal("Red: 2", Tr.s(3, "Red", 2), "numbered placeholders");
        equal("1 button", Tr.n(1, 1), "one");
        equal("2 buttons", Tr.n(1, 2), "many");
        equal("0 buttons", Tr.n(1, 0), "none is many in English");
        Tr.use(fakeText(java.util.Locale.ENGLISH, new String[] {"%1$d of %2$s", "%1$d of %2$s"}, en));
        equal("3 of Movies", Tr.n(0, 3, "Movies"), "a plural: the count is the first thing filled in, the rest follow");
        equal("1 of Movies", Tr.n(0, 1, "Movies"), "also for one");

        // 3. The TV's language writes the numbers, as Android's own getString does
        Tr.use(fakeText(java.util.Locale.forLanguageTag("ar-EG"), en, en));
        equal("Button ٧", Tr.s(5, 7), "in the TV's own digits");

        // 4. A broken translation never takes a screen down: the English instead, in English
        String[] nl = {"%d openen", "%d knop", "%d knoppen %s", "%2$s: %1$d", "100% zeker", "Knop %d %s", "x"};
        Tr.use(fakeText(java.util.Locale.forLanguageTag("ar-EG"), nl, en));
        equal("Open Player", Tr.s(0, "Player"), "%d given a name: the English");
        equal("١ knop", Tr.n(1, 1), "a sound translation stays");
        equal("2 buttons", Tr.n(1, 2), "a placeholder with nothing to fill it: the English");
        equal("Red: 2", Tr.s(3, "Red", 2), "swapped types: the English");
        equal("Button 7", Tr.s(5, 7), "the English is filled in the English way");
        equal("100% zeker", Tr.s(4), "nothing to fill in: never broken");

        // 5. Broken English as well: the English as it's written, still no crash
        String[] bad = {"Open %d", "%d button", "%q buttons", "%1$s: %2$d", "", "Button %d", ""};
        Tr.use(fakeText(java.util.Locale.ENGLISH, bad, bad));
        equal("Open %d", Tr.s(0, "Player"), "a broken English text shows as it's written");
        equal("%q buttons", Tr.n(1, 2), "a broken plural too");
        Tr.use(fakeText(java.util.Locale.ENGLISH, nl, bad));
        equal("Open %d", Tr.s(0, "Player"), "both broken: the English as it's written, not the translation");
        Tr.use(fakeText(java.util.Locale.ENGLISH, nl, new String[] {null, null, null, null, null, null, null}));
        equal("%d openen", Tr.s(0, "Player"), "and with no English at all, the text as it's written");

        // 6. A text that can't be found, or comes back empty-handed: the English; found nowhere: ""
        Tr.use(new Tr.Source() {
            @Override public String text(int id, boolean english) {
                if (!english) throw new IllegalStateException("not found");
                return id == 0 ? "Open %s" : null;
            }
            @Override public String plural(int id, int count, boolean english) { return english ? "%d buttons" : null; }
            @Override public java.util.Locale locale() { return java.util.Locale.ENGLISH; }
        });
        equal("Open Player", Tr.s(0, "Player"), "a text that can't be found: the English");
        equal("Open %s", Tr.s(0), "also with nothing to fill in");
        equal("2 buttons", Tr.n(1, 2), "a plural that comes back empty-handed: the English");
        equal("", Tr.s(1), "found nowhere: empty, never a crash");
        equal("-2 buttons", Tr.n(1, -2), "a count is filled in as it is");

        // 7. On the TV: the TV's language, with the English made once beside it (Tr.Pair runs here; only init is Android's)
        final String[] tv = {"nl"};
        final int[] made = {0};
        Tr.Res local = new Tr.Res() {
            @Override public String string(int id) { return tv[0] + id; }
            @Override public String plural(int id, int count) { return tv[0] + id + "x" + count; }
            @Override public java.util.Locale locale() { return java.util.Locale.forLanguageTag(tv[0]); }
        };
        Tr.Pair pair = new Tr.Pair(local, () -> {
            made[0]++;
            return new Tr.Res() {
                @Override public String string(int id) { return "en" + id; }
                @Override public String plural(int id, int count) { return "en" + id + "x" + count; }
                @Override public java.util.Locale locale() { return java.util.Locale.ENGLISH; }
            };
        });
        equal("nl7|nl7x2|nl", pair.text(7, false) + "|" + pair.plural(7, 2, false) + "|" + pair.locale().getLanguage(), "the TV's language");
        equal(0, made[0], "the English isn't made until it's needed");
        equal("en7|en7x2", pair.text(7, true) + "|" + pair.plural(7, 2, true), "the English when it's asked for");
        pair.text(8, true);
        equal(1, made[0], "made once, then kept");
        tv[0] = "fr";
        equal("fr7|fr7x2|fr", pair.text(7, false) + "|" + pair.plural(7, 2, false) + "|" + pair.locale().getLanguage(),
                "the TV's own is asked afresh each time, so it follows a change of the TV's language");
        equal("fr7x1|fr7x7|en7x1|en7x7", pair.plural(7, 1, false) + "|" + pair.plural(7, 7, false) + "|" + pair.plural(7, 1, true) + "|" + pair.plural(7, 7, true),
                "the count goes to the resources as it is, so they pick one or many (Codex's recheck: a fixed count gave \"1 items\")");
        final int[] tries = {0};
        Tr.Pair flaky = new Tr.Pair(local, () -> {
            if (tries[0]++ == 0) throw new IllegalStateException("not yet");
            return new Tr.Res() {
                @Override public String string(int id) { return "en" + id; }
                @Override public String plural(int id, int count) { return "en" + id + "x" + count; }
                @Override public java.util.Locale locale() { return java.util.Locale.ENGLISH; }
            };
        });
        boolean threw = false;
        try {
            flaky.text(3, true);
        } catch (IllegalStateException e) {
            threw = true;
        }
        equal("true|en3|fr3|2", threw + "|" + flaky.text(3, true) + "|" + flaky.text(3, false) + "|" + tries[0],
                "English that can't be made yet is tried again next time, never replaced by the TV's own");
        Tr.use(new Tr.Pair(new Tr.Res() {
            @Override public String string(int id) { return "%d openen"; }
            @Override public String plural(int id, int count) { return "%d knoppen %s"; }
            @Override public java.util.Locale locale() { return java.util.Locale.ENGLISH; }
        }, () -> { throw new IllegalStateException("no English"); }));
        equal("%d openen|%d knoppen %s", Tr.s(0, "Player") + "|" + Tr.n(0, 2), "no English to fall back on: the text as written, no crash");
        String tr = readSource("Tr.java");
        equal("    /** On the TV: the app's resources (never a screen's, which closes), with the English beside them. */\n"
                + "    static void init(android.content.Context c) {\n"
                + "        final android.content.Context app = c.getApplicationContext() != null ? c.getApplicationContext() : c;\n"
                + "        use(new Pair(res(app), () -> {\n"
                + "            android.content.res.Configuration english = new android.content.res.Configuration();\n"
                + "            english.setLocale(Locale.ENGLISH); // only the language; everything else stays the TV's\n"
                + "            return res(app.createConfigurationContext(english));\n"
                + "        }));\n"
                + "    }\n\n"
                + "    /** A context's resources, asked afresh each time. */\n"
                + "    private static Res res(final android.content.Context c) {\n"
                + "        return new Res() {\n"
                + "            @Override public String string(int id) { return c.getResources().getString(id); }\n"
                + "            @Override public String plural(int id, int count) { return c.getResources().getQuantityString(id, count); }\n"
                + "            @Override public Locale locale() { return c.getResources().getConfiguration().getLocales().get(0); }\n"
                + "        };\n"
                + "    }\n"
                + "}\n", tr.substring(Math.max(0, tr.indexOf("    /** On the TV: the app's resources"))),
                "the only part of Tr the checks can't run is this, word for word: the app's resources as Tr's own, "
                + "English resources (only the language changed) as the fallback, asked afresh each time");
        String app = readSource("App.java");
        truth(app.contains("try {\n            Tr.init(this); // text for the plain-Java helpers; the screens read their own\n        } catch (Throwable ignored) {"),
                "Tr gets its text when the app starts, and that can never stop the app");
        truth(app.indexOf("CrashGuard.install(this);") < app.indexOf("Tr.init(this);"), "after the crash guard is in place");
        truth(!app.contains("onConfigurationChanged"), "nothing to redo when the TV's language changes: Android's resources follow it");
    }

    /** What the app's code asks of its text, as javac sees it: real calls, real types, no comments. */
    static final class TextUse {
        final List<String> faults = new ArrayList<>();
        final Set<String> used = new HashSet<>();
        final Set<String> members = new HashSet<>();
        final java.util.Map<String, List<String>> literals = new java.util.TreeMap<>();
        /** {member, text}: string literals outside Tr and outside the moved members that look like on-screen English. */
        final List<String[]> shown = new ArrayList<>();
        int calls;
    }

    /** Calls whose string arguments are keys, links, log lines or comparisons, never on-screen text. */
    private static final Set<String> NOT_SHOWN_CALLS = new HashSet<>(Arrays.asList(("d i w e v wtf getString putString getBoolean putBoolean"
            + " getInt putInt getLong putLong getFloat putFloat remove contains optString optInt optLong optBoolean optDouble optJSONArray"
            + " optJSONObject getJSONArray getJSONObject getDouble has put putExtra getStringExtra getBooleanExtra getIntExtra hasExtra"
            + " getLongExtra setAction setPackage setClassName equals equalsIgnoreCase startsWith endsWith indexOf lastIndexOf split replace"
            + " replaceAll matches compile setRequestProperty getHeaderField exec parse forLanguageTag getIdentifier loadClass getMethod"
            + " forName getSystemService getSharedPreferences openFileOutput openFileInput appendQueryParameter getQueryParameter encode"
            + " decode getPackageInfo getLaunchIntentForPackage setComponent").split(" ")));

    /**
     * Whether a string literal looks like on-screen English: words, not a key, link, id, pattern, constant or
     * language tag, and not an argument of a call in NOT_SHOWN_CALLS. A rough sieve on purpose: what it lets through
     * is listed in launcher/tests/texts-to-move.tsv, with a reason when it stays.
     */
    static boolean looksShown(String t, String call) {
        if (!t.matches("(?s).*[A-Za-z]{2}.*")) return false;
        // a bare address is data; a sentence that mentions one ("…use http://") is still a sentence
        if (t.contains("://") && !t.contains(" ")) return false;
        if (t.startsWith("/") || t.startsWith("com.") || t.startsWith("android.") || t.startsWith("org.")) return false;
        if (t.matches("[a-z0-9_.:\\-/@#?=&|%$*+]+") || t.matches("[A-Z0-9_]+")) return false;
        if (java.util.regex.Pattern.compile("\\\\[dswbS.]|\\(\\?|\\[\\^|\\^\\[|\\$\\)").matcher(t).find()) return false;
        if (call != null && NOT_SHOWN_CALLS.contains(call)) return false;
        if (t.matches("[a-z]+(?:[A-Z][a-z0-9]*)+") || t.matches("[a-z]{2}(-[A-Z]{2})?")) return false;
        return !t.startsWith("<") && !t.startsWith("{");
    }

    /** A text as one line of texts-to-move.tsv: backslash, line breaks and tab written out. */
    static String tsvText(String s) {
        return s.replace("\\", "\\\\").replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t");
    }

    /** The English text {@code name} has something to fill in. */
    private static boolean fillsIn(HostText en, String name) {
        return en.strings.containsKey(name) && !en.unformatted.contains(name) && !placeholdersOf(en.strings.get(name)).isEmpty();
    }

    /** {index: "s" or "d"} of an English text (strings_check.py has made sure it's sound). */
    private static java.util.Map<Integer, String> placeholdersOf(String text) {
        java.util.Map<Integer, String> found = new java.util.TreeMap<>();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("%(?:([0-9]+)\\$)?([sd])").matcher(text.replace("%%", ""));
        for (int plain = 0; m.find(); ) found.put(m.group(1) == null ? ++plain : Integer.parseInt(m.group(1)), m.group(2));
        return found;
    }

    private static javax.tools.JavaFileObject javaSource(String name, final String code) {
        return new javax.tools.SimpleJavaFileObject(java.net.URI.create("string:///" + name + ".java"), javax.tools.JavaFileObject.Kind.SOURCE) {
            @Override public CharSequence getCharContent(boolean ignoreErrors) { return code; }
        };
    }

    /**
     * Every Tr.s and Tr.n call: an R.string/R.plurals written out, as many values as its English has placeholders, a
     * whole number for each %d, nothing filled into a formatted="false" text, no array or null where the values go.
     * A text with placeholders, and every plural, is named only as the first argument of a Tr call: not in a
     * variable, not for String.format, not for getString. javac says which field a name is, however it's written,
     * and an import of R's text types is a fault of its own. No Android call that fills in a text or picks a plural's
     * form (getString(id, args), getQuantityString, getQuantityText, on any android.* class), nor a method reference to
     * one or to Tr, outside Tr. No looking a text up by name: getIdentifier only for artwork, in LOOKUPS; no
     * reflection on R. Which texts are used, and the string literals in {@code inventory} members
     * ("Class.member(Types)"), with the local and anonymous classes and lambdas written inside them.
     */
    static TextUse textUse(Iterable<? extends javax.tools.JavaFileObject> units, final HostText en, final Set<String> inventory) throws Exception {
        javax.tools.JavaCompiler javac = javax.tools.ToolProvider.getSystemJavaCompiler();
        javax.tools.DiagnosticCollector<javax.tools.JavaFileObject> diags = new javax.tools.DiagnosticCollector<>();
        final com.sun.source.util.JavacTask task = (com.sun.source.util.JavacTask) javac.getTask(null, null, diags,
                Arrays.asList("-proc:none", "-implicit:none", "-nowarn", "-encoding", "UTF-8", "-classpath", System.getProperty("java.class.path")), null, units);
        Iterable<? extends com.sun.source.tree.CompilationUnitTree> parsed = task.parse();
        task.analyze();
        final TextUse use = new TextUse();
        for (javax.tools.Diagnostic<? extends javax.tools.JavaFileObject> d : diags.getDiagnostics()) {
            if (d.getKind() == javax.tools.Diagnostic.Kind.ERROR) use.faults.add("javac: " + d.getSource().getName() + ":" + d.getLineNumber() + ": " + d.getMessage(null));
        }
        final com.sun.source.util.Trees trees = com.sun.source.util.Trees.instance(task);
        for (final com.sun.source.tree.CompilationUnitTree unit : parsed) {
            new com.sun.source.util.TreePathScanner<Void, Void>() {
                String owner = "", member = "";

                String where(com.sun.source.tree.Tree t) {
                    String file = unit.getSourceFile().getName();
                    return file.substring(file.lastIndexOf('/') + 1) + ":" + unit.getLineMap().getLineNumber(trees.getSourcePositions().getStartPosition(unit, t));
                }

                String qualified(javax.lang.model.element.Element e) {
                    return e instanceof javax.lang.model.element.TypeElement ? ((javax.lang.model.element.TypeElement) e).getQualifiedName().toString() : "";
                }

                boolean inTr() {
                    return owner.equals("Tr") || owner.startsWith("Tr.");
                }

                /** The method a literal is an argument of, however deep in its expression ("new X" for a constructor). */
                String callName() {
                    for (com.sun.source.util.TreePath p = getCurrentPath().getParentPath(); p != null; p = p.getParentPath()) {
                        com.sun.source.tree.Tree x = p.getLeaf();
                        if (x instanceof com.sun.source.tree.MethodInvocationTree) {
                            com.sun.source.tree.ExpressionTree sel = ((com.sun.source.tree.MethodInvocationTree) x).getMethodSelect();
                            return sel instanceof com.sun.source.tree.MemberSelectTree ? ((com.sun.source.tree.MemberSelectTree) sel).getIdentifier().toString() : sel.toString();
                        }
                        if (x instanceof com.sun.source.tree.NewClassTree) return "new " + ((com.sun.source.tree.NewClassTree) x).getIdentifier();
                        if (x instanceof com.sun.source.tree.MethodTree || x instanceof com.sun.source.tree.ClassTree) return null;
                    }
                    return null;
                }

                /** A class of its own (top level, or a member of one) is a new owner; a local or anonymous class belongs to the member it's written in. */
                @Override public Void visitClass(com.sun.source.tree.ClassTree t, Void v) {
                    String o = owner, m = member;
                    if (member.isEmpty() && t.getSimpleName().length() > 0) owner = (owner.isEmpty() ? "" : owner + ".") + t.getSimpleName();
                    super.visitClass(t, v);
                    owner = o;
                    member = m;
                    return null;
                }

                @Override public Void visitMethod(com.sun.source.tree.MethodTree t, Void v) {
                    String m = member;
                    if (member.isEmpty()) {
                        StringBuilder b = new StringBuilder(owner).append('.').append(t.getName()).append('(');
                        javax.lang.model.element.Element el = trees.getElement(getCurrentPath());
                        String sep = "";
                        for (javax.lang.model.element.VariableElement p : el instanceof javax.lang.model.element.ExecutableElement
                                ? ((javax.lang.model.element.ExecutableElement) el).getParameters() : new ArrayList<javax.lang.model.element.VariableElement>()) {
                            String type = task.getTypes().erasure(p.asType()).toString();
                            b.append(sep).append(type.substring(type.lastIndexOf('.') + 1));
                            sep = ",";
                        }
                        member = b.append(')').toString();
                        use.members.add(member);
                    }
                    super.visitMethod(t, v);
                    member = m;
                    return null;
                }

                @Override public Void visitVariable(com.sun.source.tree.VariableTree t, Void v) {
                    String m = member;
                    if (member.isEmpty() && getCurrentPath().getParentPath().getLeaf() instanceof com.sun.source.tree.ClassTree) {
                        member = owner + "." + t.getName();
                        use.members.add(member);
                    }
                    super.visitVariable(t, v);
                    member = m;
                    return null;
                }

                /** An import isn't a use; an import of R's text types or their names hides which text a name is. */
                @Override public Void visitImport(com.sun.source.tree.ImportTree t, Void v) {
                    String q = t.getQualifiedIdentifier().toString();
                    if (q.matches("com\\.vesper\\.home\\.R\\.(\\*|(string|plurals)(\\..*)?)")) {
                        use.faults.add(where(t) + ": import " + q + ": write R.string.<name> or R.plurals.<name> out in full");
                    }
                    return null;
                }

                /** "string/x" or "plurals/x" when the tree at this path is one of the app's own R.string or R.plurals fields. */
                String textField(com.sun.source.util.TreePath p) {
                    javax.lang.model.element.Element el = trees.getElement(p);
                    if (el == null || el.getKind() != javax.lang.model.element.ElementKind.FIELD) return null;
                    String type = qualified(el.getEnclosingElement());
                    return type.equals("com.vesper.home.R.string") ? "string/" + el.getSimpleName()
                            : type.equals("com.vesper.home.R.plurals") ? "plurals/" + el.getSimpleName() : null;
                }

                @Override public Void visitIdentifier(com.sun.source.tree.IdentifierTree t, Void v) {
                    String field = textField(getCurrentPath());
                    if (field != null) textUsed(t, field);
                    return super.visitIdentifier(t, v);
                }

                @Override public Void visitMemberSelect(com.sun.source.tree.MemberSelectTree t, Void v) {
                    String field = textField(getCurrentPath());
                    if (field != null) textUsed(t, field);
                    if (t.getIdentifier().contentEquals("class")
                            && qualified(trees.getElement(new com.sun.source.util.TreePath(getCurrentPath(), t.getExpression()))).matches("com\\.vesper\\.home\\.R(\\.(string|plurals))?")) {
                        use.faults.add(where(t) + ": no reflection on R's texts: name each text written out");
                    }
                    return super.visitMemberSelect(t, v);
                }

                void textUsed(com.sun.source.tree.Tree t, String field) {
                    use.used.add(field);
                    String name = field.substring(field.indexOf('/') + 1);
                    boolean plural = field.startsWith("plurals/");
                    if ((plural || fillsIn(en, name)) && !firstOfTr(t, plural ? "n" : "s")) {
                        use.faults.add(where(t) + ": " + name + (plural ? " is a plural" : " has placeholders")
                                + ": name it only as the first argument of Tr." + (plural ? "n" : "s") + ", which fills it in safely");
                    }
                }

                boolean isTr(javax.lang.model.element.Element el, String name) {
                    return el instanceof javax.lang.model.element.ExecutableElement && qualified(el.getEnclosingElement()).equals("com.vesper.home.Tr")
                            && el.getSimpleName().contentEquals(name);
                }

                /** {@code t} (the tree at the current path) is the first argument of a Tr.s or Tr.n call. */
                boolean firstOfTr(com.sun.source.tree.Tree t, String name) {
                    com.sun.source.util.TreePath up = getCurrentPath().getParentPath();
                    if (!(up.getLeaf() instanceof com.sun.source.tree.MethodInvocationTree)) return false;
                    com.sun.source.tree.MethodInvocationTree call = (com.sun.source.tree.MethodInvocationTree) up.getLeaf();
                    if (call.getArguments().isEmpty() || call.getArguments().get(0) != t) return false;
                    return isTr(trees.getElement(new com.sun.source.util.TreePath(up, call.getMethodSelect())), name);
                }

                /** An Android call that fills in a text or picks a plural's form: those throw on a translation Java can't fill in. */
                boolean androidFills(javax.lang.model.element.Element el) {
                    if (!(el instanceof javax.lang.model.element.ExecutableElement) || !qualified(el.getEnclosingElement()).startsWith("android.")) return false;
                    String n = el.getSimpleName().toString();
                    List<? extends javax.lang.model.element.VariableElement> ps = ((javax.lang.model.element.ExecutableElement) el).getParameters();
                    return n.equals("getQuantityString") || n.equals("getQuantityText")
                            || n.equals("getString") && ps.size() > 1 && ps.get(0).asType().getKind() == javax.lang.model.type.TypeKind.INT;
                }

                @Override public Void visitMemberReference(com.sun.source.tree.MemberReferenceTree t, Void v) {
                    javax.lang.model.element.Element el = trees.getElement(getCurrentPath());
                    if (isTr(el, "s") || isTr(el, "n") || androidFills(el) && !inTr()) {
                        use.faults.add(where(t) + ": call " + el.getSimpleName() + " itself, not through ::, so the check sees its text and values");
                    }
                    return super.visitMemberReference(t, v);
                }

                @Override public Void visitLiteral(com.sun.source.tree.LiteralTree t, Void v) {
                    if (t.getKind() == com.sun.source.tree.Tree.Kind.STRING_LITERAL) {
                        String s = (String) t.getValue();
                        if (inventory.contains(member)) use.literals.computeIfAbsent(member, k -> new ArrayList<>()).add(s);
                        else if (!inTr() && looksShown(s, callName())) use.shown.add(new String[] {member.isEmpty() ? owner : member, s});
                        if (s.matches("(?s)(.*\\.)?R\\$.*")) use.faults.add(where(t) + ": no reflection on R's texts: name each text written out");
                    }
                    return super.visitLiteral(t, v);
                }

                @Override public Void visitMethodInvocation(com.sun.source.tree.MethodInvocationTree t, Void v) {
                    javax.lang.model.element.Element el = trees.getElement(new com.sun.source.util.TreePath(getCurrentPath(), t.getMethodSelect()));
                    if (isTr(el, "s") || isTr(el, "n")) {
                        trCall(t, el.getSimpleName().toString());
                    } else if (androidFills(el) && !inTr()) {
                        use.faults.add(where(t) + (el.getSimpleName().contentEquals("getString")
                                ? ": fill in through Tr.s, so a translation Java can't fill in doesn't take the screen down"
                                : ": a plural goes through Tr.n, so a translation Java can't fill in doesn't take the screen down"));
                    } else if (el instanceof javax.lang.model.element.ExecutableElement && el.getSimpleName().contentEquals("getIdentifier")
                            && qualified(el.getEnclosingElement()).equals("android.content.res.Resources")) {
                        com.sun.source.tree.ExpressionTree type = t.getArguments().size() > 1 ? t.getArguments().get(1) : null;
                        Object kind = type instanceof com.sun.source.tree.LiteralTree ? ((com.sun.source.tree.LiteralTree) type).getValue() : null;
                        boolean tvMenu = TV_MENU.equals(member) && "string".equals(kind); // the TV's own words, never Vesper's
                        if (!tvMenu && (!LOOKUPS.contains(member) || !Arrays.asList("drawable", "mipmap", "xml").contains(kind))) {
                            use.faults.add(where(t) + ": getIdentifier looks up artwork only (drawable, mipmap, xml, written out), in a member listed in LOOKUPS; a text is named written out");
                        }
                    }
                    return super.visitMethodInvocation(t, v);
                }

                void trCall(com.sun.source.tree.MethodInvocationTree t, String name) {
                    List<? extends com.sun.source.tree.ExpressionTree> args = t.getArguments();
                    String kind = name.equals("s") ? "string" : "plurals";
                    com.sun.source.tree.ExpressionTree first = args.get(0);
                    String field = textField(new com.sun.source.util.TreePath(getCurrentPath(), first));
                    if (field == null || !field.startsWith(kind + "/") || !first.toString().matches("(com\\.vesper\\.home\\.)?R\\." + kind + "\\.\\w+")) {
                        use.faults.add(where(t) + ": Tr." + name + " takes R." + kind + ".<name>, written out");
                        return;
                    }
                    String res = field.substring(kind.length() + 1);
                    String english = name.equals("s") ? en.strings.get(res) : en.plurals.containsKey(res) ? en.plurals.get(res).get("other") : null;
                    if (english == null) {
                        use.faults.add(where(t) + ": no English " + kind + " " + res);
                        return;
                    }
                    use.calls++;
                    boolean plain = en.unformatted.contains(res);
                    List<? extends com.sun.source.tree.ExpressionTree> values = args.subList(1, args.size()); // for Tr.n the count is the first
                    if (plain && (name.equals("n") || !values.isEmpty())) {
                        use.faults.add(where(t) + ": " + res + " is formatted=\"false\": nothing may be filled in");
                        return;
                    }
                    int at = name.equals("s") ? 1 : 2; // where the Object... values start
                    if (args.size() == at + 1) {
                        javax.lang.model.type.TypeKind k = trees.getTypeMirror(new com.sun.source.util.TreePath(getCurrentPath(), args.get(at))).getKind();
                        if (k == javax.lang.model.type.TypeKind.ARRAY || k == javax.lang.model.type.TypeKind.NULL) {
                            use.faults.add(where(t) + ": " + res + ": pass the values themselves, not an array or null");
                            return;
                        }
                    }
                    java.util.Map<Integer, String> wanted = plain ? new java.util.TreeMap<>() : placeholdersOf(english);
                    int need = wanted.isEmpty() ? 0 : java.util.Collections.max(wanted.keySet());
                    if (values.size() != need) {
                        use.faults.add(where(t) + ": " + res + " fills in " + need + (need == 1 ? " value" : " values") + ", the call gives " + values.size());
                        return;
                    }
                    for (java.util.Map.Entry<Integer, String> w : wanted.entrySet()) {
                        if (!w.getValue().equals("d")) continue;
                        javax.lang.model.type.TypeMirror type = trees.getTypeMirror(new com.sun.source.util.TreePath(getCurrentPath(), values.get(w.getKey() - 1)));
                        String k = type.getKind().isPrimitive() ? type.getKind().toString() : type.toString();
                        if (!k.matches("INT|LONG|SHORT|BYTE|java\\.lang\\.(Integer|Long|Short|Byte)")) {
                            use.faults.add(where(t) + ": " + res + " has %" + w.getKey() + "$d, the call gives " + type + " (Android would throw)");
                        }
                    }
                }
            }.scan(unit, null);
        }
        return use;
    }

    /** The members that may look up another app's artwork by name (icon packs): nothing else may use getIdentifier. */
    private static final Set<String> LOOKUPS = new HashSet<>(Arrays.asList("IconPacks.icon(Context,ComponentName)", "IconPacks.read(Context,String)"));

    /** The one member that asks the TV's settings app what its own rows are called (1.8.0, {@link HomeUnlock}). */
    private static final String TV_MENU = "HomeUnlock.menuName(Context,String,String)";

    /**
     * What the members whose text has moved may still hold, member by member, in order: names (Vesper Home), signs
     * (the arrow between a button and its job, the chevron after a value), Android's key-code prefix, a digits
     * pattern, an empty default. A new literal there fails until it's moved into strings.xml or added here on purpose.
     */
    private static java.util.Map<String, List<String>> literalsAllowed() {
        java.util.Map<String, List<String>> m = new java.util.TreeMap<>();
        m.put("Remap.actionLabel(String,String)", Arrays.asList("Vesper Home"));
        m.put("Remap.keyLabel(int,String)", Arrays.asList("", "KEYCODE_", "KEYCODE_", "\\d+"));
        m.put("SettingsActivity.pickJob(int)", Arrays.asList("Vesper Home"));
        m.put("SettingsActivity.remoteButtons()", Arrays.asList("  →  "));
        m.put("SettingsActivity.tvScreensaver()", Arrays.asList(""));
        m.put("SettingsActivity.screensaverValue()", Arrays.asList("Vesper", " \u203a"));
        return m;
    }

    /** What a line of texts-to-move.tsv may say about its text: still to move, or why it stays English. */
    static final List<String> TEXT_STATUSES = Arrays.asList("move", "name", "data");

    /**
     * Every on-screen-looking English text still written in the code (looksShown, outside Tr and the moved members)
     * is listed in launcher/tests/texts-to-move.tsv as "status, member, text": "move" until it's in strings.xml, or
     * why it stays ("name": a name that stays a name, like a service or Vesper; "data": matched against or sent out,
     * never shown as is). A text that isn't listed fails, so no new English slips in while the rest moves; a listed
     * line the code no longer has fails too, so the list only shrinks. On a mismatch the build writes what it found
     * to launcher/build/texts-found.tsv, with the statuses it could keep.
     */
    private static void textsToMove(TextUse app) throws Exception {
        java.util.Map<String, Integer> found = new java.util.TreeMap<>(), listed = new java.util.TreeMap<>();
        for (String[] x : app.shown) found.merge(x[0] + "\t" + tsvText(x[1]), 1, Integer::sum);
        java.util.Map<String, String> status = new java.util.HashMap<>();
        int moves = 0, lineNo = 0;
        List<String> malformed = new ArrayList<>();
        for (String line : file("launcher/tests/texts-to-move.tsv").split("\n")) {
            lineNo++;
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] f = line.split("\t", 3);
            if (f.length < 3 || !TEXT_STATUSES.contains(f[0])) {
                malformed.add(lineNo + ": " + line);
                continue;
            }
            if (f[0].equals("move")) moves++;
            listed.merge(f[1] + "\t" + f[2], 1, Integer::sum);
            status.put(f[1] + "\t" + f[2], f[0]);
        }
        equal("[]", malformed.toString(), "every line of texts-to-move.tsv is status, member, text, with status one of " + TEXT_STATUSES);
        List<String> news = new ArrayList<>(), gone = new ArrayList<>();
        for (java.util.Map.Entry<String, Integer> e : found.entrySet()) {
            for (int i = listed.getOrDefault(e.getKey(), 0); i < e.getValue(); i++) news.add(e.getKey());
        }
        for (java.util.Map.Entry<String, Integer> e : listed.entrySet()) {
            for (int i = found.getOrDefault(e.getKey(), 0); i < e.getValue(); i++) gone.add(e.getKey());
        }
        if (!news.isEmpty() || !gone.isEmpty()) {
            StringBuilder b = new StringBuilder("# status\tmember\ttext (written by RefreshRegression from the code as it is)\n");
            for (java.util.Map.Entry<String, Integer> e : found.entrySet()) {
                for (int i = 0; i < e.getValue(); i++) b.append(status.getOrDefault(e.getKey(), "move")).append('\t').append(e.getKey()).append('\n');
            }
            java.nio.file.Files.write(java.nio.file.Paths.get("launcher/build/texts-found.tsv"), b.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        equal("[]", news.toString(), "on-screen English that isn't in launcher/tests/texts-to-move.tsv: put it in strings.xml"
                + " (or list it with a reason; launcher/build/texts-found.tsv has the list as the code is now)");
        equal("[]", gone.toString(), "lines in launcher/tests/texts-to-move.tsv the code no longer has: take them out"
                + " (launcher/build/texts-found.tsv has the list as the code is now)");
        System.out.println("texts still to move into strings.xml: " + moves);
    }

    /** The lines of a probe's faults, in order as text ("[10, 4]"); anything else in full. */
    private static String faultLines(TextUse use, String probe) {
        Set<String> lines = new java.util.TreeSet<>();
        for (String f : use.faults) lines.add(f.startsWith(probe + ".java:") ? f.substring(probe.length() + 6, f.indexOf(": ")) : f);
        return lines.toString();
    }

    private static void v170LangFiles(HostText en) throws Exception {
        Tr.use(en);
        // 8. javac's own view of the calls: first on planted faults, then on the app
        String probe = "package com.vesper.home;\n"
                + "class TextProbe extends android.app.Activity {\n"
                + "    void a(android.content.SharedPreferences p, String name, int n, long big, Integer boxed) {\n"
                + "        Tr.s(R.string.remote_full, name);\n"
                + "        Tr.s(R.string.remote_full, n);\n"
                + "        Tr.s(R.string.remote_full, big);\n"
                + "        Tr.s(R.string.remote_full, boxed);\n"
                + "        Tr.s(R.string.remote_set_to, name);\n"
                + "        Tr.s(R.string.remote_set_to, name, n);\n"
                + "        Tr.s(R.string.remote_full);\n"
                + "        Tr.s(R.string.remote_title, name);\n"
                + "        Tr.s(R.string.remote_title);\n"
                + "        Tr.s(R.string.remote_given_back, (Object[]) null);\n"
                + "        Tr.n(R.plurals.remote_count, n);\n"
                + "        Tr.n(R.plurals.remote_count, n, name);\n"
                + "        Tr.s(5);\n"
                + "        getString(R.string.remote_full, n);\n"
                + "        getString(R.string.remote_title);\n"
                + "        getResources().getString(R.string.remote_full, n);\n"
                + "        getResources().getQuantityString(R.plurals.remote_count, n, n);\n"
                + "        p.getString(\"key\", \"\");\n"
                + "        String.format(getString(R.string.remote_full), n);\n"
                + "        int id = R.string.remote_set_to;\n"
                + "        java.util.function.IntFunction<String> f = Tr::s;\n"
                + "        java.util.function.BiFunction<Integer, Object[], String> g = this::getString;\n"
                + "        java.util.function.IntFunction<String> h = this::getString;\n"
                + "        String both = getString(n > 1 ? R.string.remote_title : R.string.remote_add);\n"
                + "        // R.string.screensaver_title\n"
                + "    }\n"
                + "    String shown() { return \"Remote\" + \" \" + \"buttons\"; }\n"
                + "}\n";
        TextUse planted = textUse(Arrays.asList(javaSource("TextProbe", probe)), en, new HashSet<>(Arrays.asList("TextProbe.shown()")));
        equal("[10, 11, 13, 15, 16, 17, 19, 20, 22, 23, 24, 25, 4, 8]", faultLines(planted, "TextProbe"),
                "each planted fault is found, on its line, and nothing else: " + planted.faults);
        truth(planted.faults.contains("TextProbe.java:22: remote_full has placeholders: name it only as the first argument of Tr.s, which fills it in safely"),
                "a screen that fills in a text itself with String.format is found (" + planted.faults + ")");
        truth(planted.faults.contains("TextProbe.java:24: call s itself, not through ::, so the check sees its text and values"),
                "and Tr through a method reference");
        truth(planted.faults.contains("TextProbe.java:4: remote_full has %1$d, the call gives java.lang.String (Android would throw)"),
                "the English says %d, the call gives a name: found from the call itself, not from the text (" + planted.faults + ")");
        equal(java.util.Collections.singletonMap("TextProbe.shown()", Arrays.asList("Remote buttons")), planted.literals, "a text glued from literal pieces is found whole (javac joins them)");
        truth(!planted.used.contains("string/screensaver_title") && planted.used.contains("string/remote_full"), "a name in a comment isn't a use");

        // javac says which field a name is, however it's written: an imported type, a static import, a Fragment, a lookup by name
        String spelled = "package com.vesper.home;\n"
                + "import com.vesper.home.R.string;\n"
                + "import static com.vesper.home.R.plurals.*;\n"
                + "import static com.vesper.home.R.string.screensaver_title;\n"
                + "class SpelledProbe extends android.app.Activity {\n"
                + "    String a(int n, String name, android.app.Fragment fragment, android.content.res.Resources res) throws Exception {\n"
                + "        String x = Tr.s(R.string.remote_given_back, String.format(getString(string.remote_full), name));\n"
                + "        int c = remote_count;\n"
                + "        fragment.getString(R.string.remote_title, n);\n"
                + "        java.util.function.BiFunction<Integer, Object[], String> g = fragment::getString;\n"
                + "        int id = res.getIdentifier(\"remote_full\", \"string\", \"com.vesper.home\");\n"
                + "        Object f = R.string.class.getField(\"remote_full\").get(null);\n"
                + "        Class.forName(\"com.vesper.home.R$plurals\");\n"
                + "        Tr.s(R.string.remote_given_back, null);\n"
                + "        Tr.s(string.remote_given_back, name);\n"
                + "        Tr.s(R.string.remote_title);\n"
                + "        fragment.getString(R.string.remote_title);\n"
                + "        res.getIdentifier(\"icon\", \"drawable\", \"com.example\");\n"
                + "        return x + Tr.s(R.string.remote_given_back, name);\n"
                + "    }\n"
                + "}\n";
        TextUse spelling = textUse(Arrays.asList(javaSource("SpelledProbe", spelled)), en, new HashSet<String>());
        equal("[10, 11, 12, 13, 14, 15, 18, 2, 3, 4, 7, 8, 9]", faultLines(spelling, "SpelledProbe"),
                "each way past the check is found, on its line (an artwork lookup outside LOOKUPS too), and nothing else: " + spelling.faults);
        truth(spelling.faults.contains("SpelledProbe.java:7: remote_full has placeholders: name it only as the first argument of Tr.s, which fills it in safely"),
                "Codex's recheck R1: an imported R.string, filled in with String.format, inside a sound Tr call (" + spelling.faults + ")");
        truth(spelling.faults.contains("SpelledProbe.java:14: remote_given_back: pass the values themselves, not an array or null"),
                "R4: a bare null where the values go");
        truth(!spelling.used.contains("string/screensaver_title"), "an import isn't a use");

        // a plural with more to fill in than its count: the values after the count are checked the same way
        HostText more = HostText.read("launcher/res/values/strings.xml");
        java.util.Map<String, String> forms = new java.util.LinkedHashMap<>();
        forms.put("one", "%1$d set on %2$s");
        forms.put("other", "%1$d set on %2$s");
        more.plurals.put("remote_count", forms);
        TextUse plural = textUse(Arrays.asList(javaSource("PluralProbe", "package com.vesper.home;\nclass PluralProbe {\n    void a(int n, String name, Object[] all) {\n"
                + "        Tr.n(R.plurals.remote_count, n, name);\n"
                + "        Tr.n(R.plurals.remote_count, n, all);\n"
                + "        Tr.n(R.plurals.remote_count, n, null);\n"
                + "        Tr.n(R.plurals.remote_count, n);\n"
                + "        Tr.n(R.plurals.remote_count, n, n);\n"
                + "    }\n}\n")), more, new HashSet<String>());
        equal("[PluralProbe.java:5: remote_count: pass the values themselves, not an array or null, "
                + "PluralProbe.java:6: remote_count: pass the values themselves, not an array or null, "
                + "PluralProbe.java:7: remote_count fills in 2 values, the call gives 1]", plural.faults.toString(), "Tr.n's values after the count: no array, no null, as many as the text has");

        // the first argument is the app's own field of the right kind, not just spelt like one
        TextUse shadow = textUse(Arrays.asList(javaSource("ShadowProbe", "package com.vesper.home;\nclass ShadowProbe {\n"
                + "    static class R { static class string { static final int remote_title = 1; } }\n"
                + "    void a(int n) {\n"
                + "        Tr.s(R.string.remote_title);\n"
                + "        Tr.s(com.vesper.home.R.plurals.remote_count);\n"
                + "        Tr.n(com.vesper.home.R.string.remote_title, n);\n"
                + "        Tr.s(com.vesper.home.R.string.remote_title);\n"
                + "    }\n}\n")), en, new HashSet<String>());
        equal("[5, 6, 7]", faultLines(shadow, "ShadowProbe"), "a look-alike R, and a text of the wrong kind, are found; the full name is fine: " + shadow.faults);
        truth(shadow.faults.contains("ShadowProbe.java:7: Tr.n takes R.plurals.<name>, written out"), "Tr.n with a string: " + shadow.faults);

        // R7: a member's literals, also in the local and anonymous classes and lambdas written inside it; an overload
        // and a member class are members of their own
        TextUse scoped = textUse(Arrays.asList(javaSource("LocalProbe", "package com.vesper.home;\nclass LocalProbe {\n"
                + "    String label(int k) {\n"
                + "        class Name { String show() { return \"English only\"; } }\n"
                + "        if (k == 305) return new Name().show();\n"
                + "        Runnable r = new Runnable() { public void run() { String s = \"anonymous\"; } };\n"
                + "        java.util.function.Supplier<String> l = () -> \"lambda\";\n"
                + "        return \"x\";\n"
                + "    }\n"
                + "    String label(String k) { return \"another overload\"; }\n"
                + "    static class Inner { String label(int k) { return \"a member class\"; } }\n"
                + "    String twice() { return \"a\" + k() + \"a\"; }\n"
                + "    String k() { return \"\"; }\n"
                + "}\n")), en, new HashSet<>(Arrays.asList("LocalProbe.label(int)", "LocalProbe.twice()")));
        java.util.Map<String, List<String>> found = new java.util.TreeMap<>();
        found.put("LocalProbe.label(int)", Arrays.asList("English only", "anonymous", "lambda", "x"));
        found.put("LocalProbe.twice()", Arrays.asList("a", "a"));
        equal(found, scoped.literals, "a member's literals, in order and as many as there are, wherever inside it they're written");
        truth(scoped.members.containsAll(Arrays.asList("LocalProbe.label(String)", "LocalProbe.Inner.label(int)", "LocalProbe.k()")) && !scoped.members.contains("LocalProbe.Name.show()"),
                "members by owner and parameter types; a local class isn't one: " + scoped.members);
        HostText marked = HostText.read("launcher/res/values/strings.xml");
        marked.unformatted.add("remote_full");
        marked.unformatted.add("remote_count");
        TextUse unformatted = textUse(Arrays.asList(javaSource("TextProbe", "package com.vesper.home;\nclass TextProbe {\n    void a(int n) {\n"
                + "        Tr.s(R.string.remote_full, n);\n        Tr.s(R.string.remote_full);\n        Tr.n(R.plurals.remote_count, n);\n    }\n}\n")), marked, new HashSet<>());
        equal("[TextProbe.java:4: remote_full is formatted=\"false\": nothing may be filled in, TextProbe.java:6: remote_count is formatted=\"false\": nothing may be filled in]",
                unformatted.faults.toString(), "formatted=\"false\" doesn't stop Android's formatter: nothing may be filled into such a text");

        List<java.io.File> sources = new ArrayList<>();
        List<java.io.File> todo = new ArrayList<>(Arrays.asList(new java.io.File("launcher/src")));
        while (!todo.isEmpty()) {
            java.io.File f = todo.remove(todo.size() - 1);
            java.io.File[] in = f.listFiles();
            if (in != null) todo.addAll(Arrays.asList(in));
            else if (f.getName().endsWith(".java")) sources.add(f);
        }
        // The members whose text has moved into strings.xml. A member that's renamed or moved fails here, so the list
        // can't quietly shrink; the literals they may still hold are literalsAllowed().
        Set<String> inventory = new java.util.TreeSet<>(Arrays.asList("SettingsActivity.remoteButtonsValue()", "SettingsActivity.buttonName(int)",
                "SettingsActivity.jobName(String)", "SettingsActivity.remoteButtons()", "SettingsActivity.editButton(int)", "SettingsActivity.askTimeout",
                "SettingsActivity.stopAskingForButton()", "SettingsActivity.askForButton()", "SettingsActivity.gotButton(int,int)", "SettingsActivity.pickJob(int)",
                "SettingsActivity.pickAppFor(int)", "SettingsActivity.setRemoteJob(int,String)", "SettingsActivity.saveRemoteJobs(Map)",
                "SettingsActivity.tvScreensaver()", "SettingsActivity.screensaverValue()", "SettingsActivity.uninstallOnFireTv()", "Remap.keyLabel(int,String)", "Remap.actionLabel(String,String)"));
        TextUse app = textUse(javax.tools.ToolProvider.getSystemJavaCompiler().getStandardFileManager(null, null, java.nio.charset.StandardCharsets.UTF_8)
                .getJavaFileObjectsFromFiles(sources), en, inventory);
        equal("[]", app.faults.toString(), "every Tr call in the app fits its text, and nothing fills in a text past Tr");
        truth(app.calls >= 12, "the Tr calls are found (" + app.calls + ")");
        for (String m : inventory) truth(app.members.contains(m), "a member whose text has moved is still there: " + m);
        truth(app.members.contains(TV_MENU), "the member that names the TV's own rows is still there");
        for (String m : LOOKUPS) truth(app.members.contains(m), "a member that may look up artwork by name is still there: " + m);
        equal(literalsAllowed(), app.literals, "the members whose text has moved hold no English of their own; only these names, signs and keys");
        textsToMove(app);

        // 9. The English: every text is used (by javac's count, or by Android's own XML, as strings_check.py reads it), and reads as it should
        String[] xml = command("python3", "launcher/strings_check.py", "--xml-uses");
        equal("0", xml[0], "strings_check.py --xml-uses: " + xml[1]);
        Set<String> xmlUses = new HashSet<>(Arrays.asList(xml[1].trim().split("\n")));
        truth(xmlUses.contains("string/a11y_label") && xmlUses.contains("string/a11y_desc"), "the manifest's and res/xml's texts are read: " + xmlUses);
        truth(en.strings.size() + en.plurals.size() >= 47, "the English is read (" + (en.strings.size() + en.plurals.size()) + " texts)");
        for (String name : en.strings.keySet()) {
            truth(app.used.contains("string/" + name) || xmlUses.contains("string/" + name), "a text that's used: " + name);
            truth(!fillsIn(en, name) || !xmlUses.contains("string/" + name), "Android's XML can't fill in a text: " + name);
        }
        for (String name : en.plurals.keySet()) {
            truth(app.used.contains("plurals/" + name) && !xmlUses.contains("plurals/" + name), "a plural that's used, from Java only: " + name);
        }
        String remap = readSource("Remap.java");
        truth(remap.contains("return Tr.s(R.string.remote_button_number, keyCode);") && remap.contains("case HOME: return \"Vesper Home\"; // a name"),
                "Remap's names come from the resources too; Vesper Home is a name");
        equal("Button 305 | Open Player | Nothing | All apps", Remap.keyLabel(305, null) + " | " + Remap.actionLabel("app:com.example.player", "Player")
                + " | " + Remap.actionLabel(null, null) + " | " + Remap.actionLabel(Remap.ALL_APPS, null), "Remap reads the English resources");
        Tr.use(new Tr.Source() { // a Dutch TV, for this one text
            @Override public String text(int id, boolean english) { return id == R.string.remote_button_number && !english ? "Knop %d" : en.text(id, english); }
            @Override public String plural(int id, int count, boolean english) { return en.plural(id, count, english); }
            @Override public java.util.Locale locale() { return java.util.Locale.forLanguageTag("nl"); }
        });
        equal("Knop 305 | Open Player", Remap.keyLabel(305, null) + " | " + Remap.actionLabel("app:com.example.player", "Player"),
                "and reads a translation the same way, next to the English");
        Tr.use(en);
        equal("2 set", Tr.n(R.plurals.remote_count, 2), "a real plural, by its id");
        equal("That's as many buttons as Vesper keeps (24). Give one back first.", Tr.s(R.string.remote_full, 24), "Android's \\' is a plain apostrophe");
        truth(Tr.s(R.string.screensaver_explain).contains("with the clock.\n\nIf the TV's own"), "and \\n a line break");

        // 10. Java fills in every translation with the English's arguments (strings_check.py says the same; this is Java's own word)
        java.util.regex.Pattern token = java.util.regex.Pattern.compile("%(?:(\\d+)\\$)?([sd])");
        int filled = 0;
        for (String lang : new String[] {"nl", "fr", "pl", "es", "de", "it", "pt"}) {
            HostText t = HostText.read("launcher/translations/values-" + lang + "/strings.xml");
            truth(t.strings.size() + t.plurals.size() > 0, lang + " is read");
            List<String[]> texts = new ArrayList<>();
            for (java.util.Map.Entry<String, String> e : t.strings.entrySet()) texts.add(new String[] {e.getKey(), e.getValue(), en.strings.get(e.getKey())});
            for (java.util.Map.Entry<String, java.util.Map<String, String>> e : t.plurals.entrySet()) {
                for (String item : e.getValue().values()) texts.add(new String[] {e.getKey(), item, en.plurals.get(e.getKey()).get("other")});
            }
            for (String[] x : texts) {
                if (x[1].isEmpty() || en.unformatted.contains(x[0])) continue;
                java.util.regex.Matcher m = token.matcher(x[2]);
                List<Object> args = new ArrayList<>();
                for (int plain = 0; m.find(); ) {
                    int i = m.group(1) == null ? ++plain : Integer.parseInt(m.group(1));
                    while (args.size() < i) args.add(null);
                    args.set(i - 1, m.group(2).equals("d") ? (Object) 7 : "Ab");
                }
                try {
                    String.format(java.util.Locale.forLanguageTag(lang), x[1], args.toArray());
                    filled++;
                } catch (RuntimeException e) {
                    truth(false, lang + " " + x[0] + ": Java can't fill in \"" + x[1] + "\": " + e);
                }
            }
        }
        truth(filled >= 4 * 46, "every translation filled in (" + filled + ")");

        // 11. The checker: the build runs it first, and each of its rules catches what it's for, in every language
        String build = file("launcher/build.sh");
        truth(build.contains("\nset -e\n"), "build.sh stops at the first failure");
        truth(build.indexOf("\npython3 strings_check.py\n") > 0 && build.indexOf("\npython3 strings_check.py\n") < build.indexOf("aapt2\" compile --dir res"),
                "build.sh checks the text before it compiles anything");
        truth(build.contains("OFFERED_LANGS=$(python3 strings_check.py --offered)\nfor L in $OFFERED_LANGS; do\n  \"$BT/aapt2\" compile \"translations/values-$L/strings.xml\" -o build/res/"),
                "only the offered languages are compiled, from translations/, and a failing list stops the build");
        truth(build.contains("build/res/res.zip ${LANG_FLATS[@]+\"${LANG_FLATS[@]}\"} \\"), "and linked into the app");
        int link = build.indexOf("\"$BT/aapt2\" link "), apkAt = build.indexOf("\"$BT/aapt2\" dump badging build/base.apk > build/res/badging.txt\n"
                + "\"$BT/aapt2\" dump resources build/base.apk > build/res/resources.txt\n"
                + "python3 strings_check.py --apk build/res/badging.txt build/res/resources.txt\n");
        truth(link > 0 && apkAt > link && apkAt < build.indexOf("javac "),
                "the built app's languages and texts are checked against the offered ones, before anything else is built");
        String oneCommand = file("launcher/check.sh"), ci = file(".github/workflows/build-apk.yml");
        truth(oneCommand.contains("\nset -euo pipefail\n") && oneCommand.indexOf("\n./build.sh\n") > 0
                && oneCommand.indexOf("\n./build.sh\n") < oneCommand.indexOf("javac -nowarn -encoding UTF-8 ")
                && oneCommand.contains("java -Dfile.encoding=UTF-8 -cp \"launcher/build/test-classes:launcher/build/classes:$JAR\" com.vesper.home.RefreshRegression\n"),
                "one command builds (text checks first) and then runs these checks, in UTF-8, stopping at the first failure");
        truth(ci.contains("run: BUILD_TOOLS=34.0.0 launcher/check.sh\n") && ci.contains("actions/setup-python@v5\n        with: { python-version: \"3.12\" }")
                && !ci.contains("RefreshRegression"), "CI runs that same command, on a Python it names");
        String[] selftest = command("python3", "launcher/strings_check.py", "--selftest");
        equal("0", selftest[0], "strings_check.py --selftest: " + selftest[1]);
        truth(selftest[1].contains("selftest: all rules catch what they are for, in every language"), "the self test ran");
        // 12. The gate: a language is in the app only once it's offered. Since 14 Dec 2026 all seven are: both AI
        // reviews reconciled (e0fef99), each complete, their screens checked on a TV (fd63659). Asked first, so a
        // language that drops out or comes in ends here with what to do, not with a check further on.
        String[] offered = command("python3", "launcher/strings_check.py", "--offered");
        equal("0|nl fr de it es pt pl", offered[0] + "|" + offered[1].trim().replaceAll("\\s+", " "),
                "translations/OFFERED lists the seven languages 1.7.0 ships: Dutch, French, German, Italian, Spanish,"
                + " Portuguese (Brazil) and Polish. A new one is added only after two independent reviews are reconciled"
                + " and its screens were checked on a TV; then change this check. Offered now");
        String[] check = command("python3", "launcher/strings_check.py");
        equal("0", check[0], "strings_check.py finds nothing wrong: " + check[1]);
        for (String lang : new String[] {"de", "es", "fr", "it", "nl", "pl", "pt"})
            truth(check[1].contains("strings: " + lang + ": offered, 0 untranslated, 0 outdated"), "it read " + lang + ", complete: " + check[1]);

        String[] built = command("python3", "launcher/strings_check.py", "--apk", "launcher/build/res/badging.txt", "launcher/build/res/resources.txt");
        equal("0", built[0], "the app this build made holds exactly the offered languages, each with every text: " + built[1]);
        truth(file("launcher/build/res/badging.txt").contains("\nlocales: '--_--' 'de' 'es' 'fr' 'it' 'nl' 'pl' 'pt'\n"),
                "aapt2 says so itself: English and the seven");
        truth(!new java.io.File("launcher/assets/lang").exists() && !new java.io.File("launcher/lang_sync.py").exists(), "the small-file route is gone");
    }

    /** 1.7.0: remote buttons with a job of their own. */
    private static void v170RemapChecks() throws Exception {
        final int RED = 183, GUIDE_KEY = 172, PLAY = 126, NETFLIX = 199;

        // 1. The buttons the TV needs never get a job
        int[] needed = {0, -1, 3, 4, 111, 19, 20, 21, 22, 23, 268, 269, 270, 271, 66, 160, 96, 97, 110, 24, 25, 164, 91, 26, 177, 223, 276, 224};
        for (int k : needed) {
            truth(!Remap.allowed(k, false) && !Remap.allowed(k, true), "the TV needs key " + k + " itself");
            equal(null, Remap.with(new java.util.LinkedHashMap<Integer, String>(), k, Remap.ALL_APPS, false), "no job for key " + k);
            truth(Remap.parse(k + "=apps", false).isEmpty(), "and none from a saved list either, key " + k);
        }
        truth(Remap.allowed(RED, false) && Remap.allowed(GUIDE_KEY, true) && Remap.allowed(PLAY, false) && Remap.allowed(82, false),
                "colour, guide, media and menu buttons can get one");
        truth(Remap.allowed(NETFLIX, false) && Remap.allowed(NETFLIX, true), "the Netflix button too, also on a Shield (1.7.0)");
        equal(Remap.NOTHING, Remap.parse(NETFLIX + "=none", true).get(NETFLIX), "and a Shield keeps its job in the saved list");
        truth(Remap.allowed(18, false) && Remap.allowed(27, false) && Remap.allowed(267, false) && Remap.allowed(272, false)
                && Remap.allowed(92, false) && Remap.allowed(109, false) && Remap.allowed(275, false) && Remap.allowed(277, false),
                "the keys right next to the needed ones are free");
        truth(Remap.allowed(176, false) && Remap.allowed(178, false) && Remap.allowed(82, true),
                "Settings, Input and Menu are spare buttons on many remotes: none of them can lock anyone out");

        // 2. Jobs
        for (String ok : new String[] {"apps", "guide", "settings", "home", "none", "app:com.example.player", "app:a.b_c.D9"}) {
            truth(Remap.validAction(ok), "a real job: " + ok);
        }
        for (String bad : new String[] {null, "", "search", "APPS", "app:", "app:player", "app:com.example;reboot", "app:com.example player",
                "app:.com.example", "app:9com.example", "apps ", "app:com.example/.Main", "intent:#Intent;end"}) {
            truth(!Remap.validAction(bad), "not a job: " + bad);
        }
        StringBuilder longPkg = new StringBuilder("app:a");
        while (longPkg.length() < 210) longPkg.append(".b");
        truth(!Remap.validAction(longPkg.toString()), "an endless package name isn't one");
        equal("com.example.player", Remap.appOf("app:com.example.player"), "the app of an app job");
        equal(null, Remap.appOf("apps"), "no app in a fixed job");
        equal(null, Remap.appOf("app:not a package"), "nor in a broken one");
        equal(null, Remap.appOf(null), "nor in none");

        // 3. The saved list, read with suspicion
        java.util.Map<Integer, String> m = Remap.parse("183=app:com.example.player;172=guide;126=none", false);
        equal("[183, 172, 126]", m.keySet().toString(), "in the order it was saved");
        equal("app:com.example.player", m.get(RED), "the job comes back");
        equal("183=app:com.example.player;172=guide;126=none", Remap.format(m), "written the way it's read");
        equal("", Remap.format(new java.util.LinkedHashMap<Integer, String>()), "an empty list");
        equal("", Remap.format(null), "no list");
        truth(Remap.parse(null, false).isEmpty() && Remap.parse("", false).isEmpty() && Remap.parse(";;=;x=apps;183;183=", false).isEmpty(),
                "nothing usable: an empty list");
        equal("{183=apps}", Remap.parse(" 183 = apps ;183=guide;4=apps;184=bogus;abc=apps", false).toString(),
                "spaces are fine; a second job for a button, a needed button, a made-up job and a non-number are dropped");
        equal("{199=apps, 172=guide}", Remap.parse("199=apps;172=guide", true).toString(), "on a Shield the Netflix button keeps its job from a restored list (1.7.0)");
        equal(2, Remap.parse("199=apps;172=guide", false).size(), "elsewhere it stays");
        StringBuilder many = new StringBuilder();
        for (int k = 300; k < 330; k++) many.append(k).append("=none;");
        equal(Remap.MAX, Remap.parse(many.toString(), false).size(), "never more than the limit");
        StringBuilder giant = new StringBuilder();
        while (giant.length() <= 8000) giant.append("183=apps;");
        truth(Remap.parse(giant.toString(), false).isEmpty(), "an absurdly long value isn't read at all");

        // 4. Changing the list
        java.util.Map<Integer, String> one = Remap.with(new java.util.LinkedHashMap<Integer, String>(), RED, "apps", false);
        java.util.Map<Integer, String> two = Remap.with(one, GUIDE_KEY, "guide", false);
        equal("{183=apps}", one.toString(), "a change makes a new list; the old one is as it was");
        equal("{183=home, 172=guide}", Remap.with(two, RED, "home", false).toString(), "a new job for a button keeps its place");
        equal(null, Remap.with(two, RED, "bogus", false), "a made-up job is refused");
        equal("{183=apps, 172=guide, 199=none}", Remap.with(two, NETFLIX, "none", true).toString(), "the Netflix button on a Shield can have a job (1.7.0)");
        equal(null, Remap.with(two, 4, "apps", true), "Back still can't");
        equal("{172=guide}", Remap.without(two, RED).toString(), "giving a button back");
        equal("{183=apps, 172=guide}", two.toString(), "again without touching the list it came from");
        equal("{183=apps, 172=guide}", Remap.without(two, 999).toString(), "a button that had no job: nothing changes");
        java.util.Map<Integer, String> full = Remap.parse(many.toString(), false);
        equal(null, Remap.with(full, RED, "apps", false), "a full list takes no more buttons");
        truth(Remap.with(full, 300, "apps", false) != null, "but a button already in it can change its job");

        // 5. What the service does with a key event
        equal(Remap.PASS, Remap.decide(java.util.Collections.<Integer, String>emptyMap(), RED, true, 0), "no jobs at all: every key passes");
        equal(Remap.PASS, Remap.decide(null, RED, true, 0), "no list: every key passes");
        equal(Remap.PASS, Remap.decide(two, PLAY, true, 0), "a button without a job passes, down");
        equal(Remap.PASS, Remap.decide(two, PLAY, true, 7), "and held: its repeats still reach the app");
        equal(Remap.PASS, Remap.decide(two, PLAY, false, 0), "and up");
        equal(Remap.FIRE, Remap.decide(two, RED, true, 0), "a button with a job fires when it goes down");
        equal(Remap.SWALLOW, Remap.decide(two, RED, true, 1), "held: no second firing, and the app sees none of it");
        equal(Remap.SWALLOW, Remap.decide(two, RED, false, 0), "its release is swallowed too");
        equal(Remap.FIRE, Remap.decide(Remap.parse("126=none", false), PLAY, true, 0), "'Nothing' is a job: the press is taken");

        // 5b. Press after press (Remap.Gate): Settings' question, a lost release, the TV asleep (Gemini's review, F3 and F12)
        final boolean[] awake = {true};
        final int[] asked = {0};
        java.util.function.BooleanSupplier isAwake = () -> { asked[0]++; return awake[0]; };
        Remap.Gate g = new Remap.Gate();
        equal(Remap.PASS, g.key(two, PLAY, true, 0, false, isAwake), "no job: passes");
        equal(0, asked[0], "and costs nothing: asleep is only asked for a button with a job");
        equal(Remap.FIRE, g.key(two, RED, true, 0, false, isAwake), "awake: a job fires");
        equal(Remap.SWALLOW, g.key(two, RED, true, 1, false, isAwake), "once");
        equal(Remap.SWALLOW, g.key(two, RED, false, 0, false, isAwake), "its release too");
        equal(Remap.ANSWER, g.key(two, PLAY, true, 0, true, isAwake), "Settings asks: the next press is its answer, job or not");
        equal(Remap.SWALLOW, g.key(two, PLAY, true, 3, false, isAwake), "held, after the question ended: still Settings'");
        equal(Remap.SWALLOW, g.key(two, PLAY, false, 0, false, isAwake), "its release too: no app sees half a press");
        equal(Remap.PASS, g.key(two, PLAY, true, 0, false, isAwake), "and then the button is its own again");
        equal(Remap.PASS, g.key(two, PLAY, false, 0, false, isAwake), "release");
        equal(Remap.ANSWER, g.key(two, RED, true, 0, true, isAwake), "a button with a job answers the question too, and fires nothing");
        equal(Remap.FIRE, g.key(two, RED, true, 0, false, isAwake), "its release got lost (out of range): the next fresh press counts again");
        equal(Remap.SWALLOW, g.key(two, RED, false, 0, false, isAwake), "release");
        awake[0] = false;
        asked[0] = 0;
        equal(Remap.PASS, g.key(two, RED, true, 0, false, isAwake), "asleep: Android gets the press (it may wake the TV) and no job starts");
        truth(asked[0] > 0, "asleep was asked");
        awake[0] = true;
        equal(Remap.PASS, g.key(two, RED, true, 2, false, isAwake), "the TV woke while it was held: its repeats still go along");
        equal(Remap.PASS, g.key(two, RED, false, 0, false, isAwake), "and its release, so Android never sees half a press");
        equal(Remap.FIRE, g.key(two, RED, true, 0, false, isAwake), "awake again: the next press fires");
        equal(Remap.SWALLOW, g.key(two, RED, false, 0, false, isAwake), "release");
        awake[0] = false;
        equal(Remap.PASS, g.key(two, RED, true, 0, false, isAwake), "asleep again");
        awake[0] = true;
        equal(Remap.FIRE, g.key(two, RED, true, 0, false, isAwake), "its release never came, and a fresh press comes awake: that one fires");
        equal(Remap.PASS, g.key(Remap.parse("", false), RED, false, 0, false, isAwake), "the jobs were cleared meanwhile: the release passes");

        // 6. Names
        equal("Media play pause", Remap.keyLabel(85, "KEYCODE_MEDIA_PLAY_PAUSE"), "Android's name, readable");
        equal("Prog red", Remap.keyLabel(RED, "KEYCODE_PROG_RED"), "a colour button");
        equal("Button 12", Remap.keyLabel(NETFLIX, "KEYCODE_BUTTON_12"), "a numbered button");
        equal("Button 12", Remap.buttonName(NETFLIX, "KEYCODE_BUTTON_12", false), "elsewhere it's button 12");
        equal("Netflix button", Remap.buttonName(NETFLIX, "KEYCODE_BUTTON_12", true), "on a Shield it's the Netflix button");
        equal("Prog red", Remap.buttonName(RED, "KEYCODE_PROG_RED", true), "other buttons keep Android's name on a Shield");
        // After the Shield's Netflix button (1.7.0): what NVIDIA opens is answered, once, within 4 s
        String N = Remap.NETFLIX_APP, STORE = Remap.PLAY_STORE;
        equal(Remap.AFTER_JOB, Remap.afterNetflixButton(N, 800, Remap.ALL_APPS, false, 0, true), "Netflix came up: the job, over it");
        equal(Remap.AFTER_JOB, Remap.afterNetflixButton(N, 800, Remap.NOTHING, false, 0, false), "Nothing: back where you were");
        equal(Remap.AFTER_NONE, Remap.afterNetflixButton(N, 800, Remap.ALL_APPS, true, 0, true), "once per press");
        equal(Remap.AFTER_NONE, Remap.afterNetflixButton(N, 4000, Remap.ALL_APPS, false, 0, true), "not after 4 s: Netflix opened from Home stays");
        equal(Remap.AFTER_NONE, Remap.afterNetflixButton(N, -1, Remap.ALL_APPS, false, 0, true), "nor before the press");
        equal(Remap.AFTER_NONE, Remap.afterNetflixButton(N, 800, null, false, 0, true), "no job: Netflix opens as always");
        equal(Remap.AFTER_JOB, Remap.afterNetflixButton(STORE, 500, "app:org.example.player", false, 0, true), "Netflix switched off: the job over its store page");
        equal(Remap.AFTER_BACK, Remap.afterNetflixButton(STORE, 500, null, false, 2, true), "no job: Disable Netflix button's answer, as before");
        equal(Remap.AFTER_NONE, Remap.afterNetflixButton(STORE, 500, null, false, 3, true), "at most three times");
        equal(Remap.AFTER_NONE, Remap.afterNetflixButton(STORE, 500, null, false, 0, false), "and only with Disable Netflix button on");
        equal(Remap.AFTER_NONE, Remap.afterNetflixButton("org.example.player", 300, Remap.ALL_APPS, false, 0, true), "another app is left alone");
        equal(Remap.AFTER_NONE, Remap.afterNetflixButton(null, 300, Remap.ALL_APPS, false, 0, true), "a window without a package too");
        equal("Button 305", Remap.keyLabel(305, "305"), "a code Android has no name for");
        equal("Button 305", Remap.keyLabel(305, null), "or no name at all");
        equal("Button 305", Remap.keyLabel(305, "KEYCODE_"), "or an empty one");
        equal("Open Player", Remap.actionLabel("app:com.example.player", "Player"), "an app job by the app's name");
        equal("An app that can't be opened", Remap.actionLabel("app:com.example.player", null), "an app that's gone or turned off");
        equal("All apps", Remap.actionLabel("apps", null), "All apps");
        equal("Live TV", Remap.actionLabel("guide", null), "Live TV");
        equal("Vesper settings", Remap.actionLabel("settings", null), "Vesper settings");
        equal("Vesper Home", Remap.actionLabel("home", null), "Vesper Home");
        equal("Nothing", Remap.actionLabel("none", null), "Nothing");
        equal("Nothing", Remap.actionLabel(null, null), "no job");

        // 7. Wired in (source: Android's key events)
        String svc = readSource("HomeButtonService.java");
        String onKey = svc.substring(svc.indexOf("@Override public boolean onKeyEvent(KeyEvent e) {"), svc.indexOf("// ------------------------------------------------------------------ remote buttons"));
        truth(onKey.indexOf("case KeyEvent.KEYCODE_HOME:") < onKey.indexOf("default:\n                return otherKey(e);"),
                "Home keeps its own handling; the rest can have a job");
        String netflix = onKey.substring(onKey.indexOf("case KeyEvent.KEYCODE_BUTTON_12:"), onKey.indexOf("default:"));
        truth(netflix.indexOf("if (!U.isShield()) return otherKey(e);") > 0
                && netflix.indexOf("if (!U.isShield()) return otherKey(e);") < netflix.indexOf("netflixKeyAt = SystemClock.uptimeMillis();"),
                "button 12 is the Netflix button only on a Shield; elsewhere it's a button like any other (Gemini's review, F4)");
        truth(netflix.contains("netflixJob = Remap.netflixJobAtPress(ask != null, screenOn(), Remap.current.get(KeyEvent.KEYCODE_BUTTON_12));")
                && netflix.contains("appAtPress = lastApp;\n                    clsAtPress = lastCls;")
                && netflix.trim().endsWith("return otherKey(e);"),
                "on a Shield each press is remembered with its job (Settings asking: Netflix is undone; asleep: none), then goes through the gate like any button");
        String watch = svc.substring(svc.indexOf("@Override public void onAccessibilityEvent(AccessibilityEvent e) {"), svc.indexOf("@Override public void onInterrupt()"));
        truth(watch.indexOf("Remap.afterNetflixButton(pkg, SystemClock.uptimeMillis() - netflixKeyAt, netflixJob, netflixJobDone,") > 0
                && watch.indexOf("Remap.afterNetflixButton(") < watch.indexOf("lastApp = pkg;")
                && watch.contains("netflixJobDone = true;\n                if (Remap.NOTHING.equals(netflixJob)) bounceBack(appAtPress, clsAtPress);\n                else doJob(KeyEvent.KEYCODE_BUTTON_12, netflixJob);"),
                "what NVIDIA opens after the press is answered before it counts as the app in front: the job once, or back where you were");
        truth(svc.contains("SettingsActivity.class.getName().equals(cls)") && svc.contains("Intent.FLAG_ACTIVITY_REORDER_TO_FRONT"),
                "back to Vesper's Settings as it was, not to Home, when the press came from there");
        String other = svc.substring(svc.indexOf("private boolean otherKey(KeyEvent e) {"), svc.indexOf("private void doJob(int code, String job) {"));
        truth(other.contains("gate.key(map, code, down, e.getRepeatCount(), a != null, this::screenOn)"),
                "every key event goes through the gate, with Settings' question and whether the TV is awake");
        truth(other.indexOf("if (verdict == Remap.ANSWER) {\n            ask = null;") > 0 && other.contains("a.pressed(code);")
                && other.contains("doJob(code, map.get(code));") && other.contains("return verdict != Remap.PASS;"),
                "an answer goes to Settings once, a job fires, and a key that passes is never consumed");
        truth(!svc.contains("takenKey"), "what's taken is the gate's to remember, nowhere else");
        String job = svc.substring(svc.indexOf("private void doJob(int code, String job) {"));
        job = job.substring(0, job.indexOf("\n    }\n"));
        truth(job.contains("Apps.launchPackage(this, pkg)") && job.contains("openVesper(true);") && job.contains("GuideActivity.class")
                && job.contains("SettingsActivity.class") && job.contains("} catch (Throwable ignored) {"), "each job, and none can take the service down");
        truth(job.contains("if (!Apps.launchPackage(this, pkg)) {") && job.contains("Tr.s(R.string.remote_app_cant_open,")
                && job.contains("Toast.LENGTH_LONG).show();"), "an app that's gone or turned off says so, so the button doesn't just seem broken");
        truth(job.contains("new Intent(this, SettingsActivity.class)\n                        .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP)"),
                "'Vesper settings' pressed again brings back the open Settings, never a second one (F8)");
        truth(svc.contains("loadRemap();\n        try {\n            U.prefs(this).registerOnSharedPreferenceChangeListener(remapChanged);")
                && svc.contains("if (key == null || Remap.P_MAP.equals(key) || U.P_PROFILE_REV.equals(key)) loadRemap();"),
                "the list is read when the service starts, when it changes, and after any restore: with or without a list in it (F1)");
        String restore = readSource("Backup.java");
        restore = restore.substring(restore.indexOf("private static int restoreLocked("));
        restore = restore.substring(0, restore.indexOf("\n    }\n"));
        final String bump = "\n        hed.putInt(U.P_PROFILE_REV, ";
        truth(restore.indexOf("hed.clear();") > 0 && restore.indexOf(bump) > restore.indexOf("hed.clear();")
                && restore.indexOf("\n        hed.commit();") > restore.indexOf(bump),
                "and a restore always moves the profile counter on, in the same write that clears the old settings");
        truth(svc.contains("Remap.parse(U.prefs(this).getString(Remap.P_MAP, \"\"), U.isShield())"), "always through the suspicious reader");

        String settings = readSource("SettingsActivity.java");
        truth(settings.contains("action(SettingsIndex.REMOTE.title(), rowHelp(SettingsIndex.REMOTE), this::remoteButtonsValue, this::remoteButtons);"), "the row is on Device & remote");
        truth(cut(settings, "private void remoteNeedsService() {", "\n    }").contains("getString(R.string.remote_needs_service_action), this::openGuidedAccessibility);")
                && settings.contains("if (!shield && !a11yOn) {\n            remoteNeedsService();"),
                "without the Home button service it says so instead of pretending (and keeps Shield's Netflix toggle reachable)");
        // 1.8.0, seen as a Shield in the emulator: "Turn it on" under "Disable Netflix button" read as turning Netflix on
        truth(ordered(settings, "rows.add(getString(R.string.remote_add));", "if (a11yOn) askForButton();", "else remoteNeedsService();")
                && count(settings, "R.string.remote_needs_service_action") == 1, "a Shield without the service gets Add a button, which says what it needs");
        truth(settings.contains("@Override protected void onDestroy() {\n        cancelPendingFocus();\n        stopAskingForButton();"),
                "a closed Settings never keeps taking a press");
        truth(settings.contains("U.MAIN.postDelayed(askTimeout, 15000);") && settings.contains("HomeButtonService.ask = null;\n        U.MAIN.removeCallbacks(askTimeout);"),
                "'Press the button' gives up by itself");
        truth(settings.contains("if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ESCAPE) return;")
                && settings.contains("if (!Remap.allowed(keyCode, U.isShield())) {"), "Back cancels; a needed button is refused with a reason");
        truth(settings.contains("if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER || keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER) return;"),
                "OK on the dialog's Cancel button cancels, without a lecture about needed buttons");
        truth(settings.contains("@Override protected void onPause() {\n        stopAskingForButton();\n        super.onPause();")
                && !cut(settings, "protected void onStop() {", "\n    }\n").contains("stopAskingForButton"),
                "Settings covered, even by a see-through window, stops asking: the next press belongs to what's in front");
        equal(1, count(settings, "protected void onPause()"),
                "one onPause: 1.6.1's updater listener and this question share it (a rebase once merged in a second; Gemini, F10)");
        String stopAsk = settings.substring(settings.indexOf("private boolean stopAskingForButton() {"), settings.indexOf("private void askForButton() {"));
        truth(stopAsk.indexOf("if (!asking.close()) return false;") > 0 && stopAsk.indexOf("HomeButtonService.ask = null;") < stopAsk.indexOf("if (!asking.close())")
                && stopAsk.indexOf("glassMenu.dismissImmediate(true);") > stopAsk.indexOf("if (!asking.close())"),
                "ending a question goes by Settings' own record, not by whether the service still holds it, and takes its dialog along");
        String ask = settings.substring(settings.indexOf("private void askForButton() {"), settings.indexOf("private void gotButton(int question, int keyCode) {"));
        truth(ask.indexOf("final int question = asking.open();") > ask.indexOf("glassMenu.show(") && ask.contains("gotButton(question, keyCode)"),
                "each question has its number (opened after its dialog, so showing it can't end it) and its answer carries it");
        truth(ask.indexOf("glassMenu.onClose(this::stopAskingForButton);") > ask.indexOf("glassMenu.show(")
                && ask.indexOf("glassMenu.onClose(this::stopAskingForButton);") < ask.indexOf("final int question = asking.open();"),
                "its dialog gone any way at all (Back, a click beside it, another dialog) ends the question (F5)");
        String menu = readSource("GlassMenu.java");
        truth(count(menu, "overlay = null;") == 2 && count(menu, "        closed();\n        if (onStateChange != null) onStateChange.run();") == 2
                && menu.contains("closeHook = overlay == null ? null : r;") && menu.contains("Runnable h = closeHook;\n        closeHook = null;\n        if (h != null) h.run();")
                && count(menu, "closeHook = ") == 2,
                "both ways a dialog goes run its close hook, once; a new dialog first closes the old one (showInternal)");
        truth(menu.contains("                              final int[] swatches, final Pick pick) {\n        dismissImmediate(false);"),
                "showing a dialog closes the one before it");
        truth(settings.contains("android.content.pm.ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);\n                if (ai.enabled) app ="),
                "a turned-off app is listed as one that can't be opened (F14)");
        String got = settings.substring(settings.indexOf("private void gotButton(int question, int keyCode) {"));
        truth(got.indexOf("if (!asking.answer(question) || isFinishing() || isDestroyed()) return;") > 0
                && got.indexOf("if (!asking.answer(question)") < got.indexOf("glassMenu.dismissImmediate(true);"),
                "an answer to a question that has ended touches nothing on screen");

        // the order of events, on the host (F4 in Codex's language review)
        Remap.Asking q = new Remap.Asking();
        truth(!q.isOpen() && !q.close() && !q.answer(0) && !q.answer(1), "no question: nothing to end or answer");
        int first = q.open();
        truth(q.isOpen() && first != 0, "a question is open");
        truth(q.answer(first) && !q.isOpen(), "its answer counts");
        truth(!q.answer(first), "once");
        int second = q.open();
        truth(second != first, "a new question gets a new number");
        truth(q.close() && !q.answer(second), "the service took a press, then Settings was covered before the answer ran: it doesn't count");
        int third = q.open();
        int fourth = q.open();
        truth(!q.answer(third) && q.isOpen(), "an answer to an older question neither counts nor ends the open one");
        truth(q.answer(fourth), "the open one still takes its answer");
        truth(!q.answer(0), "number 0 is never a question");
        String strings = new String(java.nio.file.Files.readAllBytes(new java.io.File("launcher/res/values/strings.xml").toPath()),
                java.nio.charset.StandardCharsets.UTF_8);
        truth(strings.contains("buttons you gave a job") && strings.contains("it never reads the screen"),
                "Android's Accessibility screen says what the service acts on");
        String a11y = new String(java.nio.file.Files.readAllBytes(new java.io.File("launcher/res/xml/home_button_service.xml").toPath()),
                java.nio.charset.StandardCharsets.UTF_8);
        truth(a11y.contains("android:canRetrieveWindowContent=\"false\""), "and it still can't read the screen");

        // 8. In search and in backups
        equal("device.remote", firstHit("remote buttons", ""), "by its title");
        equal("device.remote", firstHit("remap", ""), "by the usual word for it");
        truth(!Backup.Policy.isTransientKey(Remap.P_MAP) && Backup.Policy.shouldExportSharedKey(Remap.P_MAP, false), "the list travels in a backup");
        equal("s", Backup.Policy.expectedType(Remap.P_MAP), "as text, so a backup with another type is refused");
    }

    /** 1.7.0: Ambient as the TV's own screensaver. */
    private static void v170AmbientChecks() throws Exception {
        final String pkg = "com.vesper.home";

        // 1. Android's screensaver setting: is it Vesper's, and the commands that hand it over and back
        equal("com.vesper.home/.AmbientDream", Ambient.component(pkg), "Vesper's screensaver as Android writes it");
        truth(Ambient.isOurs("com.vesper.home/.AmbientDream", pkg), "written short");
        truth(Ambient.isOurs("com.vesper.home/com.vesper.home.AmbientDream", pkg), "written in full");
        truth(Ambient.isOurs(" com.vesper.home/.AmbientDream ,com.other/.Dream", pkg), "the first of a list is the one in use");
        truth(!Ambient.isOurs("com.other/.Dream,com.vesper.home/.AmbientDream", pkg), "second in a list isn't in use");
        truth(!Ambient.isOurs(null, pkg) && !Ambient.isOurs("", pkg) && !Ambient.isOurs(",", pkg), "unset: not Vesper's");
        truth(!Ambient.isOurs("com.vesper.home/.AmbientDreamer", pkg) && !Ambient.isOurs("com.vesper.homex/.AmbientDream", pkg)
                && !Ambient.isOurs("com.vesper.home/.HomeButtonService", pkg), "a look-alike isn't Vesper's");
        equal(null, Ambient.first("  "), "nothing in the setting");
        equal("a.b/.C", Ambient.first("a.b/.C,d.e/.F"), "the first component");

        truth(Ambient.validSetting("com.amazon.bueller.photos/.daydream.ScreenSaverService"), "a plain component");
        truth(Ambient.validSetting("a.b/.C,d.e/f.g.H$I"), "a list of them");
        for (String bad : new String[] {null, "", "a.b", "a.b/.C; reboot", "a.b/.C && rm -rf /", "a.b/.C d.e/.F", "a.b/.C,",
                "$(reboot)/.C", "a.b/.C\nreboot", "a.b/`id`", "a.b/.C|x", "a b/.C"}) {
            truth(!Ambient.validSetting(bad), "not a list of components, never near the shell: " + bad);
        }
        StringBuilder huge = new StringBuilder("a.b/.C");
        while (huge.length() <= 400) huge.append(",a.b/.C");
        truth(!Ambient.validSetting(huge.toString()), "an endless list is refused");

        equal("com.google.dream/.Aerial", Ambient.toRemember("com.google.dream/.Aerial", pkg), "the TV's own choice is remembered");
        equal("", Ambient.toRemember("com.vesper.home/.AmbientDream", pkg), "Vesper's own isn't something to put back");
        equal("", Ambient.toRemember(null, pkg), "unset: nothing to remember");
        equal("", Ambient.toRemember("a.b/.C; reboot", pkg), "anything odd isn't kept");

        equal("settings put secure screensaver_components 'com.vesper.home/.AmbientDream' && settings put secure screensaver_enabled 1",
                Ambient.useCommand(pkg), "taking over: Vesper's, then (only if that worked) a screensaver switched on at all");
        equal("settings put secure screensaver_components 'com.google.dream/.Aerial'", Ambient.giveBackCommand("com.google.dream/.Aerial", false, pkg),
                "giving back: what the TV had");
        equal("settings put secure screensaver_components 'com.example/.Outer$Inner'", Ambient.giveBackCommand("com.example/.Outer$Inner", false, pkg),
                "in quotes: a $ (an inner class) reaches Android as it is, not as a shell variable (Gemini's review, F2)");
        equal("settings put secure screensaver_components 'a.b/.C,d.e/.F' && settings put secure screensaver_enabled 0",
                Ambient.giveBackCommand("a.b/.C,d.e/.F", true, pkg), "the TV had its screensaver off: off again (F9)");
        equal("settings delete secure screensaver_components && settings put secure screensaver_enabled 0", Ambient.giveBackCommand("", true, pkg),
                "off before, nothing remembered: the TV's default, and off");
        equal("settings delete secure screensaver_components", Ambient.giveBackCommand("", false, pkg), "nothing remembered: the TV's default");
        equal("settings delete secure screensaver_components", Ambient.giveBackCommand(null, false, pkg), "nothing remembered (null)");
        equal("settings delete secure screensaver_components", Ambient.giveBackCommand("com.vesper.home/.AmbientDream", false, pkg),
                "never 'back' to Vesper's own");
        equal("settings delete secure screensaver_components", Ambient.giveBackCommand("a.b/.C; reboot", false, pkg),
                "an odd remembered value never reaches the shell");
        for (String q : new String[] {"a.b/.C'", "a.b/.C' ; reboot '", "'a.b/.C'"}) {
            truth(!Ambient.validSetting(q), "no quote ever gets in, so nothing can end the quotes early: " + q);
        }
        truth(Ambient.wasOff("0") && Ambient.wasOff(" 0\n") && !Ambient.wasOff("1") && !Ambient.wasOff(null) && !Ambient.wasOff("")
                && !Ambient.wasOff("off"), "off is the setting's 0; unset or unreadable is not off, and then it's left as it is");

        // 2. What's behind the clock
        equal(Ambient.NONE, Ambient.source(false, true, 5, true), "rotation off: the clock alone, whatever there is");
        equal(Ambient.PHOTOS, Ambient.source(true, true, 5, true), "Home shows your wallpapers: so does the screensaver");
        equal(Ambient.TITLES, Ambient.source(true, false, 5, true), "Home shows titles: the spotlight's");
        equal(Ambient.TITLES, Ambient.source(true, true, 0, true), "wallpaper mode with none saved: titles");
        equal(Ambient.PHOTOS, Ambient.source(true, false, 3, false), "no TMDB key, wallpapers saved: those");
        equal(Ambient.NONE, Ambient.source(true, false, 0, false), "no key and no wallpapers: the clock alone");
        equal(Ambient.NONE, Ambient.source(true, true, 0, false), "the same in wallpaper mode");
        equal(Ambient.PHOTOS, Ambient.withoutTitles(2), "the spotlight gave nothing: wallpapers");
        equal(Ambient.NONE, Ambient.withoutTitles(0), "and with none of those: the clock alone");

        equal(1920, Ambient.wallWidth(2L << 30), "2 GB: full-HD pictures");
        equal(1280, Ambient.wallWidth((2L << 30) - 1), "under 2 GB: smaller ones");
        equal(1280, Ambient.wallWidth(0), "memory unknown: the smaller ones");
        equal("original", Ambient.tmdbSize(1920), "TMDB's size for full HD");
        equal("w1280", Ambient.tmdbSize(1280), "and for the smaller");
        String home = readSource("HomeActivity.java");
        truth(home.contains("WALL_W = mi.totalMem >= (2L << 30) ? 1920 : 1280;")
                && home.contains("static String tmdbWallSize() { return WALL_W >= 1920 ? \"original\" : \"w1280\"; }"),
                "these are Home's own two rules, unchanged");

        // 3. The run through the pictures
        Ambient.Deck<String> deck = new Ambient.Deck<>(new java.util.Random(7));
        equal(null, deck.next(), "an empty deck gives nothing");
        deck.set(java.util.Arrays.asList("a", "b", "c", null));
        equal(3, deck.size(), "a missing entry is left out");
        String prev = null;
        java.util.Map<String, Integer> seen = new java.util.HashMap<>();
        for (int i = 0; i < 60; i++) {
            String n = deck.next();
            truth(n != null && !n.equals(prev), "never the same picture twice in a row (draw " + i + ")");
            seen.merge(n, 1, Integer::sum);
            prev = n;
            if (i % 3 == 2) truth(seen.get("a").equals(seen.get("b")) && seen.get("b").equals(seen.get("c")),
                    "every third draw each picture has had as many turns");
        }
        Ambient.Deck<String> two = new Ambient.Deck<>(new java.util.Random(1));
        two.set(java.util.Arrays.asList("x", "y"));
        String p2 = two.next();
        for (int i = 0; i < 20; i++) {
            String n = two.next();
            truth(!n.equals(p2), "two pictures simply take turns");
            p2 = n;
        }
        Ambient.Deck<String> one = new Ambient.Deck<>(new java.util.Random(1));
        one.set(java.util.Collections.singletonList("only"));
        truth("only".equals(one.next()) && "only".equals(one.next()), "one picture: that one, again");
        deck.set(java.util.Arrays.asList("d", "e"));
        for (int i = 0; i < 6; i++) {
            String after = deck.next();
            truth("d".equals(after) || "e".equals(after), "a new set replaces the old: only the new ones come");
        }
        deck.set(null);
        equal(null, deck.next(), "nothing set: nothing comes");
        truth(Ambient.ART_MS == 60_000L && Ambient.RETRY_MS < Ambient.ART_MS && Ambient.RETRIES > 0 && Ambient.RETRIES * Ambient.RETRY_MS < Ambient.ART_MS,
                "a picture a minute; a missing first one is retried within that minute");

        // 4. Where the clock sits
        for (int s = -6; s < 12; s++) {
            float[] n = Ambient.nudge(s);
            int m = Math.floorMod(s, 6);
            truth(n[0] == (m % 3 - 1) * 14f && n[1] == (m / 3 == 0 ? 0f : -12f), "the nudge is Home's Ambient pattern, step " + s);
            truth(Math.abs(n[0]) <= 14f && n[1] <= 0f && n[1] >= -12f, "a nudge stays small and never goes below its corner");
            float[] at = Ambient.roam(s), next = Ambient.roam(s + 1);
            truth(at[0] >= 0f && at[0] <= 1f && at[1] >= 0f && at[1] <= 1f, "a place on the screen");
            truth(Math.abs(at[0] - next[0]) >= 0.5f, "the next place is at least half a screen across");
            truth(at[1] != next[1], "and on the other half, top or bottom");
        }
        Set<String> places = new HashSet<>();
        for (int s = 0; s < 6; s++) places.add(Ambient.roam(s)[0] + "/" + Ambient.roam(s)[1]);
        equal(6, places.size(), "six different places before the round starts again");
        Ambient.roam(0)[0] = 9f;
        equal(0f, Ambient.roam(0)[0], "a caller can't move the places");
        truth(home.contains("float dx = (ambientShiftStep % 3 - 1) * V.dpf(14);")
                && home.contains("float dy = (ambientShiftStep / 3 == 0 ? 0 : -1) * V.dpf(12);"), "Home's own pattern, unchanged");

        // 5. Wired in (source: Android's own classes)
        String manifest = new String(java.nio.file.Files.readAllBytes(new java.io.File("launcher/AndroidManifest.xml").toPath()),
                java.nio.charset.StandardCharsets.UTF_8);
        String entry = manifest.substring(manifest.indexOf("android:name=\".AmbientDream\""));
        entry = entry.substring(0, entry.indexOf("</service>"));
        truth(entry.contains("android:permission=\"android.permission.BIND_DREAM_SERVICE\""), "only Android can start the screensaver");
        truth(entry.contains("<action android:name=\"android.service.dreams.DreamService\" />"), "Android lists it as a screensaver");
        truth(entry.contains("android:name=\"android.service.dream\"") && entry.contains("@xml/ambient_dream"), "with its settings link");
        String dreamXml = new String(java.nio.file.Files.readAllBytes(new java.io.File("launcher/res/xml/ambient_dream.xml").toPath()),
                java.nio.charset.StandardCharsets.UTF_8);
        truth(dreamXml.contains("android:settingsActivity=\"com.vesper.home/.SettingsActivity\""), "the link opens Vesper's settings");

        String dream = readSource("AmbientDream.java");
        truth(dream.contains("setInteractive(false);"), "any button ends the screensaver");
        truth(dream.contains("@Override public void onDreamingStarted() {\n        super.onDreamingStarted();\n        guarded(this::start);")
                && dream.contains("@Override public void onDreamingStopped() {\n        guarded(this::stop);")
                && dream.contains("guarded(() -> {\n            stop();\n            if (wall != null) wall.release();"),
                "start, stop and teardown can't stop Vesper");
        String build = dream.substring(dream.indexOf("@Override public void onAttachedToWindow() {"), dream.indexOf("private void build() {"));
        truth(build.contains("try {") && build.contains("build();") && build.contains("} catch (Throwable t) {") && build.contains("Color.BLACK"),
                "a screensaver that can't be built is a black screen");
        equal(count(dream, "Img.load("), count(dream, "bm -> guarded("), "every picture answer is guarded");
        truth(dream.contains("guarded(() -> {\n                if (!dreaming) return;\n                step++;"), "so is the minute's tick");
        String stop = dream.substring(dream.indexOf("private void stop() {"), dream.indexOf("private void guarded("));
        truth(stop.contains("Img.cancel(owner);") && stop.contains("U.MAIN.removeCallbacks(minute);") && stop.contains("unregisterReceiver(timeRx);")
                && stop.contains("wall.pause();"), "ending it drops what it waited for");
        truth(stop.contains("clockBox.animate().cancel();") && stop.contains("art.animate().cancel();") && stop.contains("credit.animate().cancel();"),
                "and every fade that's still running (Gemini's review, F13)");
        truth(dream.contains("withEndAction(() -> {\n                if (!dreaming) return;\n                clockBox.setTranslationX(x);"),
                "a clock move that ends after the screensaver did changes nothing");
        truth(dream.contains("Img.load(getApplicationContext(), uri, wallW, Img.Lane.HERO, owner, slot,"), "one picture slot, asked for as a backdrop");
        truth(dream.contains("prefs.getBoolean(U.P_AMBIENT_ART, true)") && dream.contains("prefs.getBoolean(U.P_AMBIENT_CLOCK, true)")
                && dream.contains("prefs.getBoolean(U.P_REDUCED_MOTION, false)") && dream.contains("prefs.getBoolean(U.P_CLOCK_24H, true)"),
                "it follows Ambient's two switches, Reduced motion and the 24-hour clock");
        truth(dream.contains("SpotSource.forScreensaver(app)") && !dream.contains("http"), "titles come from the spotlight's own source, no address of its own");
        truth(dream.contains("art.setAlpha(0f);") && dream.contains("wall.show(bm, 1);"), "black until a first picture, not the gradient");

        String settings = readSource("SettingsActivity.java");
        truth(settings.contains("action(SettingsIndex.SCREENSAVER.title(), rowHelp(SettingsIndex.SCREENSAVER), this::screensaverValue, this::tvScreensaver);")
                && settings.contains("case SAVER_OURS: return \"Vesper\";") && settings.contains("default: return getString(R.string.screensaver_set) + \" \\u203a\";"),
                "the row is on Device & remote");
        String row = settings.substring(settings.indexOf("private void tvScreensaver() {"), settings.indexOf("private void requestDefaultHomeRole() {"));
        truth(row.contains("Ambient.useCommand(pkg)") && row.contains("this::ambientIsScreensaver,"), "taking over is verified from the setting itself");
        truth(row.indexOf("putString(P_DREAM_BEFORE, Ambient.toRemember(screensaverSetting(), pkg))") > 0
                && row.indexOf("putString(P_DREAM_BEFORE, Ambient.toRemember(screensaverSetting(), pkg))") < row.indexOf("return Ambient.useCommand(pkg);"),
                "what the TV had is remembered before it changes");
        truth(row.contains("Ambient.giveBackCommand(prefs.getString(P_DREAM_BEFORE, \"\"), prefs.getBoolean(P_DREAM_WAS_OFF, false), pkg)")
                && row.contains("() -> !ambientIsScreensaver()"), "giving back is verified too");
        truth(row.indexOf(".putBoolean(P_DREAM_WAS_OFF, screensaverOff())") > 0
                && row.indexOf(".putBoolean(P_DREAM_WAS_OFF, screensaverOff())") < row.indexOf("return Ambient.useCommand(pkg);")
                && row.contains("prefs.edit().remove(P_DREAM_BEFORE).remove(P_DREAM_WAS_OFF).apply();"),
                "whether the TV's screensaver was off is remembered before taking over, and forgotten once given back");
        truth(settings.contains("boolean ambient = prefs.getInt(U.P_AMBIENT_MIN, 0) > 0 || ambientIsScreensaver();"),
                "Ambient's two switches show while Vesper's Ambient is the TV's screensaver, also with Ambient mode after at Never (F7)");
        truth(SettingsIndex.AMBIENT_ART.needs().contains("TV screensaver") && SettingsIndex.AMBIENT_CLOCK.needs().contains("TV screensaver"),
                "and search says either one brings them");
        truth(row.contains("new Intent(Settings.ACTION_DREAM_SETTINGS)"), "the TV's own screensaver page is offered");

        // 6. In search, and out of backups
        equal("device.screensaver", firstHit("daydream", ""), "Android's old name for it");
        equal("device.screensaver", firstHit("tv screensaver", ""), "by its title");
        boolean ambientListed = false;
        for (SettingsIndex.Def d : SettingsIndex.find(searchAll(), "screensaver", "", 6)) ambientListed |= "device.ambient".equals(d.id);
        truth(ambientListed, "'screensaver' still finds Ambient mode after");
        truth(Backup.Policy.isTransientKey(SettingsActivity.P_DREAM_BEFORE) && !Backup.Policy.shouldExportSharedKey(SettingsActivity.P_DREAM_BEFORE, true),
                "the screensaver this TV had stays out of a backup");
        truth(!Backup.Policy.shouldRestoreKey(SettingsActivity.P_DREAM_BEFORE), "and a backup can't bring one in");
        truth(Backup.Policy.isTransientKey(SettingsActivity.P_DREAM_WAS_OFF) && !Backup.Policy.shouldExportSharedKey(SettingsActivity.P_DREAM_WAS_OFF, true)
                && !Backup.Policy.shouldRestoreKey(SettingsActivity.P_DREAM_WAS_OFF), "nor whether it was off");
        equal("[setup_hidden, dream_before, dream_was_off]", java.util.Arrays.toString(Backup.Policy.KEPT_ON_RESTORE),
                "a restore keeps both for this TV, so giving back still can after one (Gemini's review, F6), and 1.6.1's checklist switch");
        String restoring = readSource("Backup.java");
        restoring = restoring.substring(restoring.indexOf("private static int restoreLocked("));
        truth(restoring.indexOf("for (String k : Policy.KEPT_ON_RESTORE) {") > restoring.indexOf("hed.clear();")
                && restoring.indexOf("for (String k : Policy.KEPT_ON_RESTORE) {") < restoring.indexOf("applyTypedObject(shared, hed);")
                && restoring.contains("if (v instanceof Boolean) hed.putBoolean(k, (Boolean) v);\n            else if (v instanceof String) hed.putString(k, (String) v);"),
                "put back after the clear, before the backup's own: text and switches alike");
    }

    private static void v160Checks() throws Exception {
        v160DatesChecks();
        v160FranchiseChecks();
        v160SealChecks();
        v160HealthChecks();
        v160SearchChecks();
        v160LaneChecks();
        v160ToneChecks();
        v160GlideChecks();
        v160Beta2Checks();
        v160Beta3Checks();
        v160Beta4Checks();
        v160Beta5Checks();
        v160CrashGuardChecks();
        v160Beta6Checks();
        v160Beta7Checks();
        v160Beta8Checks();
        v160Beta9Checks();
        v160Beta10Checks();
        v160Beta11Checks();
        v160Rc2Checks();
        v160Rc3Checks();
        v160Rc5Checks();
    }

    // ------------------------------------------------------------------ 1.6.1

    /** The part of {@code src} from {@code from} up to {@code to}; both must be there. */
    private static String cut(String src, String from, String to) {
        int a = src.indexOf(from);
        truth(a >= 0, "source still has: " + from);
        int b = a < 0 ? -1 : src.indexOf(to, a + from.length());
        truth(b >= 0, "source still has, after it: " + to);
        return a < 0 || b < 0 ? "" : src.substring(a, b);
    }

    private static Apps.App app(String pkg, String cls, String label, String cat, String stamp) {
        Apps.App a = new Apps.App();
        a.pkg = pkg;
        a.cls = cls;
        a.label = label;
        a.category = cat;
        a.stamp = stamp;
        return a;
    }

    /**
     * 1.6.1, from a Fire TV report: a shelf refilled under the focused card dropped focus on Search (Android's
     * first focusable view), and Fire OS's bursts of app changes redrew Home again and again.
     */
    private static void v161Checks() throws Exception {
        // Only an app change Home shows redraws it
        String a1 = "/data/app/~~x1/com.a-1/base.apk", b1 = "/data/app/~~y1/com.b-1/base.apk";
        String sig = Apps.signature(Arrays.asList(app("com.a", "com.a.Main", "Alpha", "watch", a1),
                app("com.b", "com.b.Tv", "Beta", "tools", b1)));
        equal(sig, Apps.signature(Arrays.asList(app("com.a", "com.a.Main", "Alpha", "watch", a1),
                app("com.b", "com.b.Tv", "Beta", "tools", b1))), "the same apps: the same signature");
        truth(!sig.equals(Apps.signature(Arrays.asList(app("com.a", "com.a.Main", "Alpha 2", "watch", a1),
                app("com.b", "com.b.Tv", "Beta", "tools", b1)))), "a renamed app redraws");
        truth(!sig.equals(Apps.signature(Arrays.asList(app("com.a", "com.a.Main", "Alpha", "watch", "/data/app/~~x2/com.a-2/base.apk"),
                app("com.b", "com.b.Tv", "Beta", "tools", b1)))), "an updated app (a new install folder) redraws");
        truth(!sig.equals(Apps.signature(Arrays.asList(app("com.a", "com.a.Main", "Alpha", "watch", a1 + ":off"),
                app("com.b", "com.b.Tv", "Beta", "tools", b1)))), "a switched-off app redraws");
        truth(!sig.equals(Apps.signature(Arrays.asList(app("com.a", "com.a.Main", "Alpha", "listen", a1),
                app("com.b", "com.b.Tv", "Beta", "tools", b1)))), "a new category redraws");
        truth(!sig.equals(Apps.signature(Arrays.asList(app("com.a", "com.a.Other", "Alpha", "watch", a1),
                app("com.b", "com.b.Tv", "Beta", "tools", b1)))), "another start screen redraws");
        truth(!sig.equals(Apps.signature(Arrays.asList(app("com.a", "com.a.Main", "Alpha", "watch", a1)))), "a removed app redraws");
        truth(!sig.equals(Apps.signature(Arrays.asList(app("com.a", "com.a.Main", "Alpha", "watch", a1),
                app("com.b", "com.b.Tv", "Beta", "tools", b1), app("com.c", "com.c.Main", "Gamma", "play", "/c")))), "an added app redraws");
        truth(!HomeActivity.appsRedraw(false, sig, sig), "an app change Home doesn't show: nothing is redrawn");
        truth(HomeActivity.appsRedraw(true, sig, sig), "a load from Settings (icon packs, hiding) always redraws");
        truth(HomeActivity.appsRedraw(false, sig, null), "the first load always draws");
        truth(HomeActivity.appsRedraw(false, sig, sig + "x"), "a change Home shows redraws");

        String home = readSource("HomeActivity.java"), apps = readSource("Apps.java");
        String sigSrc = cut(apps, "static String signature(List<App> apps) {", "static String guess(");
        for (String part : new String[] {"a.pkg", "a.cls", "a.label", "a.category", "a.banner != null", "a.stamp"}) {
            truth(sigSrc.contains(part), "the signature covers " + part);
        }
        truth(apps.contains("a.cls = ri.activityInfo.name;")
                && apps.contains("a.stamp = ai == null ? \"\" : ai.sourceDir + (ai.enabled ? \"\" : \":off\");"),
                "each app carries its start screen and install folder");
        String rx = cut(home, "private final BroadcastReceiver pkgRx", "    };");
        truth(rx.indexOf("U.MAIN.removeCallbacks(quietAppsLoad);") >= 0
                && rx.indexOf("U.MAIN.postDelayed(quietAppsLoad, APPS_SETTLE_MS);") > rx.indexOf("U.MAIN.removeCallbacks(quietAppsLoad);"),
                "a burst of app changes is one load, once it settles");
        truth(!rx.contains("loadApps("), "Android's app changes never load the apps straight away");
        truth(home.contains("private final Runnable quietAppsLoad = () -> { if (!isDestroyed()) loadApps(true); };"),
                "Android's app changes redraw Home only when something it shows changed");
        equal(1, count(home, "loadApps(true)"), "only Android's app changes load quietly");
        truth(HomeActivity.APPS_SETTLE_MS >= 300 && HomeActivity.APPS_SETTLE_MS <= 1500, "an app you install shows within about a second");
        truth(cut(home, "@Override protected void onDestroy() {", "@Override protected void onNewIntent(").contains("U.MAIN.removeCallbacks(quietAppsLoad);"),
                "a closed Home leaves no load behind");
        String load = cut(home, "private void loadApps(boolean onlyIfChanged) {", "static boolean appsRedraw(");
        truth(load.contains("if (!onlyIfChanged) appsForce = true;"), "a forced load's redraw survives a newer quiet load");
        int skip = load.indexOf("if (!appsRedraw(appsForce, sig, appsSig)) return;");
        truth(ordered(load, "if (gen != appsGen) return;", "if (!appsRedraw(appsForce, sig, appsSig)) return;"), "only the newest load decides");
        truth(skip >= 0 && load.indexOf("appsForce = false;") > skip && load.indexOf("appsSig = sig;") > skip
                && load.indexOf("fillRows();") > load.indexOf("appsSig = sig;"), "the owed redraw is cleared only when Home is drawn");

        // The park: invisible, focusable only while it holds focus
        String park = cut(home, "focusPark = new View(this);", "cinemaDock = prefs.getBoolean(U.P_CINEMA_DOCK");
        truth(park.contains("focusPark.setFocusable(false);"), "the park isn't focusable: the D-pad never lands on it");
        truth(park.contains("if (!has) v.setFocusable(false);"), "losing focus makes the park unfocusable again");
        truth(park.contains("U.flp(1, 1,"), "1 x 1: Android 9 and later won't focus a view with no size");
        String hold = cut(home, "private HeldFocus holdFocus(LinearLayout... rows) {", "private void releaseFocus(");
        truth(hold.contains("focusPark.setFocusable(true);") && hold.contains("if (focusPark.requestFocus()) return new HeldFocus("),
                "focus moves to the park before the row is emptied");
        truth(hold.contains("focusPark.setFocusable(false);\n            return null;"), "a park that can't take focus is put back at once");
        truth(hold.contains("f.getParent() != row"), "only a card in one of the rows being refilled is held");

        // Release: the same card, else the top shelf, else Home's starting point; never left on the park
        String rel = cut(home, "private void releaseFocus(HeldFocus h) {", "private void refillKeepingFocus(");
        truth(rel.contains("!focusPark.isFocused()) return;"), "a fill that put focus somewhere itself is left alone");
        int same = rel.indexOf("preservedIndex(keys, h.tag, h.at)"), top = rel.indexOf("firstShelfItem()"),
                start = rel.indexOf("startingPoint()");
        truth(same >= 0 && top > same && start > top, "the same card first, then the top shelf, then Home's starting point");
        truth(rel.contains("if (!takeFocus(t)) continue;"), "a view that can't take focus is skipped");
        truth(rel.contains("restoreFocusAfterRefresh(t, h.scrollX, t::isFocused)"), "the row's scroll comes back with the card");
        truth(ordered(rel, "for (View t : tries)", "focusPark.setFocusable(false); // nothing could take it"),
                "when nothing takes focus the park lets go: never stuck on it");

        // fillRows and Continue watching's refresh hold focus, and always release it
        String fill = cut(home, "private void fillRows() {", "private void focusDefault() {");
        truth(fill.contains("HeldFocus held = holdFocus(cwRow, svcRow, cinemaDock ? null : appsRow);"),
                "a refill of every row holds focus on Continue watching, the services and the classic apps row");
        truth(ordered(fill, "holdFocus(", "fillContinue();"), "held before the first row is emptied");
        truth(fill.contains("} finally {\n            releaseFocus(held);\n        }"), "always released");
        truth(ordered(fill, "defaultFocusId = spotReady()", "releaseFocus(held)"),
                "released once Home's starting point is known");
        String apply = cut(home, "private void applyNuvioResult(", "private View continueFocusTarget(");
        truth(apply.contains("HeldFocus held = onCw ? holdFocus(cwRow) : null;")
                && ordered(apply, "holdFocus(cwRow)", "fillContinue();"), "Continue watching's refresh holds focus first");
        truth(apply.contains("if (held != null) target.requestFocus();"), "the card takes focus back at once, not at the next layout");
        truth(apply.contains("if (nextShelf != null && held != null) nextShelf.requestFocus();"),
                "a card that's gone hands focus to the next shelf at once");
        truth(apply.contains("} finally {\n            releaseFocus(held);"), "Continue watching's hold is always released");
        equal(count(home, "holdFocus(") - 1, count(home, "releaseFocus(held)"), "every hold has its release");

        // A key in the moment focus is held
        String key = cut(home, "if (f != null && f == focusPark && !shelvesOpen) {", "if (movingPkg != null");
        truth(key.contains("if (d == null || !takeFocus(d)) focusPark.setFocusable(false);") && key.contains("return true;"),
                "a key while focus is held goes to Home's starting point, and never leaves Home stuck");

        v161SpotlightChecks(home);
        v161Beta3Checks(home);
        v161Beta4Checks(home);
        v161Beta5Checks(home);
        v161Beta6Checks(home);
        v161Beta7Checks(home);
        v161FinalChecks(home);
        v180SizeChecks(home);
        v180FinishChecks(home);
        v180OrderChecks();
        v180QuickMenuChecks(home);
        v180GuidePathChecks();
        v180SpotSourceChecks();
        v180SharpPictureChecks();
        v180BedtimeChecks();
        v180HomeUnlockChecks();
        v180OneShelfChecks(home);
        v182AllShelvesChecks(home);
        v170ContinueOrderChecks(home);
    }

    /** Android's record of app changes as a test stands it in: its count goes up by one per app added, removed or updated. */
    private static final class FakeChanges implements Apps.ChangeLog {
        int seq;
        @Override public Integer since(int n) { return seq > n ? seq : null; }
    }

    /** The lifecycle method ({@code onResume}, ...) whose body holds {@code needle}; "" if none. */
    static String lifecycleAround(String src, String needle) {
        int at = src.indexOf(needle);
        if (at < 0) return "";
        int m = src.lastIndexOf("@Override protected void on", at);
        if (m < 0) return "";
        int name = src.indexOf("void ", m) + 5;
        return src.substring(name, src.indexOf('(', name));
    }

    /** 1.6.1-beta.7: Codex's beta.6 review (F1-F4) and its five surviving faults. */
    private static void v161Beta7Checks(String home) throws Exception {
        String apps = readSource("Apps.java"), search = readSource("SearchSheet.java"), all = readSource("AllAppsActivity.java"),
                u = readSource("U.java"), log = readSource("../../../../../CHANGELOG.md");

        // Surviving faults 4 and 5: the change record through the one adapter, with Android's real meaning of null
        FakeChanges box = new FakeChanges();
        box.seq = 7;
        int seen = Apps.changeCount(box);
        equal(7, seen, "the count as Android gives it (Codex's surviving fault: one added to it)");
        truth(!Apps.changedSince(seen, box), "nothing since: no reload (surviving fault: the test turned round)");
        box.seq++; // exactly one app installed after the count was read
        truth(Apps.changedSince(seen, box), "exactly one install after the count is read: seen");
        equal(8, Apps.changeCount(box), "and counted");
        FakeChanges fresh = new FakeChanges();
        equal(0, Apps.changeCount(fresh), "nothing since the box started: 0, not unknown");
        truth(!Apps.changedSince(0, fresh), "and still nothing: no reload");
        fresh.seq = 1;
        truth(Apps.changedSince(0, fresh), "the first change since the start: seen");
        truth(apps.contains("return n -> {\n            android.content.pm.ChangedPackages ch = pm.getChangedPackages(n);\n"
                + "            return ch == null ? null : ch.getSequenceNumber();\n        };"), "the adapter passes Android's answer on as it is");
        truth(apps.contains("static int changeCount(Context c) {\n        return changeCount(changeLog(c));\n    }")
                && apps.contains("static boolean changedSince(Context c, int seen) {\n        return changedSince(seen, changeLog(c));\n    }"),
                "Home and All apps ask Android only through it, so the checks above are what the TV does");

        // F1: Auto's player is picked again after an app change made while Home was away, also when a quiet load ran
        // meanwhile (it moves appsSeen on, not playersSeen)
        FakeChanges tv = new FakeChanges();
        tv.seq = 5;
        int playersSeen = Apps.changeCount(tv), appsSeen = Apps.changeCount(tv); // Home in front: the pick and the list
        tv.seq++;                                  // Home away: Nuvio installed
        appsSeen = Apps.changeCount(tv);           // a quiet load queued before Home went runs while it's away
        truth(!Apps.changedSince(appsSeen, tv), "back on Home: the list is already new, no second read");
        truth(Apps.changedSince(playersSeen, tv), "but the player pick is made again (Codex's F1 probe)");
        playersSeen = Apps.changeCount(tv);
        tv.seq += 2;                               // Nuvio replaced by Nuvio Arc: removed, then added
        truth(Apps.changedSince(playersSeen, tv) && Apps.changedSince(appsSeen, tv), "a replacement: both again");
        String start = cut(home, "@Override protected void onStart() {", "@Override protected void onResume() {");
        truth(ordered(start, "registerReceivers();", "if (Apps.changedSince(this, playersSeen)) {", "forgetPlayer();", "showPlayerName();",
                "if (Apps.changedSince(this, appsSeen)) {", "loadNuvio();", "U.MAIN.postDelayed(staggerNuvio, 240);"),
                "forgotten before Continue watching is read again, on a first start and on a return");
        String forget = cut(home, "private void forgetPlayer() {", "private void fillServices() {");
        truth(ordered(forget, "playersSeen = Apps.changeCount(this);", "U.clearNuvioCache();"), "the count first: a change after it is seen next time");
        equal(2, count(home, "playersSeen = "), "set where it's declared and where the pick is forgotten, nowhere else");
        truth(!cut(home, "private void loadApps(boolean onlyIfChanged) {", "static boolean appsRedraw(").contains("playersSeen"),
                "reading the apps doesn't count as forgetting the pick");
        truth(u.contains("static void clearNuvioCache() { resolvedNuvio = null; resolvedPlayer = null; }"), "both picks: the Nuvio app and the player");
        truth(u.contains("String pref = prefs(c).getString(P_PLAYER_PKG, \"\");\n        if (!TextUtils.isEmpty(pref) && isValidPackageName(pref)) return pref;"),
                "a chosen player stays chosen");
        String rx = cut(home, "private final BroadcastReceiver pkgRx = new BroadcastReceiver() {", "// ================================================================== lifecycle");
        truth(ordered(rx, "forgetPlayer();", "U.MAIN.postDelayed(quietAppsLoad, APPS_SETTLE_MS);"), "an app change while Home is in front: the same");
        String load = cut(home, "private void loadApps(boolean onlyIfChanged) {", "static boolean appsRedraw(");
        truth(ordered(load, "if (gen != appsGen) return;", "followPlayer();", "if (!appsRedraw(appsForce, sig, appsSig)) return;",
                "apps = list;", "fillRows();", "if (searchSheet != null) searchSheet.appsChanged();"),
                "after a read: the player first, also when Home's list stays the same (final review); a search on screen follows a new list (F3)");
        truth(ordered(cut(home, "private void followPlayer() {", "static final int CW_SHOW"), "showPlayerName();",
                "if (started && cwFrom != null && !cwFrom.equals(U.nuvioPkg(this))) {", "nuvioSig = null;", "loadNuvio();"),
                "Continue watching read again from the Nuvio app picked now");
        String noted = cut(home, "private void loadNuvio() {", "final String forProfile");
        truth(ordered(noted, "final String from = U.nuvioPkg(this);", "cwFrom = from;"), "noted where Continue watching is read from");
        truth(cut(home, "private void fillServices() {", "svcRow.removeAllViews();").contains("showPlayerName();")
                && home.contains("svcSub = header(svcBlock, Tr.s(R.string.hm_services));\n        showPlayerName();"),
                "the services heading names the player picked now");
        truth(home.contains("if (svcSub != null) svcSub.setText(Tr.s(R.string.hm_on_player, U.playerLabel(this, U.playerPkg(this))));"),
                "from the same pick as Open");

        // F2: a held Up/Down while a row keeps asking for layout. A frame model with the real helper and wait limit:
        // layout pending every frame, the press at frame 0, a repeat every second frame.
        int code = KeyEvent.KEYCODE_DPAD_DOWN;
        long down = 1_000;
        truth(Glide.sameHeldPress(1, code, down, code, down), "a repeat of the waiting press: it waits with it");
        truth(!Glide.sameHeldPress(0, code, down, code, down), "a first press is never a repeat");
        truth(!Glide.sameHeldPress(1, KeyEvent.KEYCODE_DPAD_UP, down, code, down), "another key: its own move");
        truth(!Glide.sameHeldPress(1, code, down + 300, code, down), "a new press of the same key: its own move");
        for (boolean coalesce : new boolean[] {true, false}) {
            int waited = -1, moves = 0, firstMove = -1;
            for (int frame = 0; frame < 20; frame++) {
                if (frame % 2 == 0) { // a key event this frame
                    int rep = frame / 2;
                    boolean held = waited >= 0 && coalesce && Glide.sameHeldPress(rep, code, down, code, down);
                    if (!held) waited = 1; // a new input drops the wait; the move finds the layout pending and waits a frame
                }
                if (waited >= 0) { // just before the frame
                    if (waited < Glide.LAYOUT_WAITS) waited++;
                    else { waited = -1; moves++; if (firstMove < 0) firstMove = frame; }
                }
            }
            if (coalesce) {
                truth(firstMove >= 0 && firstMove <= Glide.LAYOUT_WAITS, "held: the first move comes within the wait limit (frame " + firstMove + ")");
                truth(moves >= 4, "and the hold keeps moving, row after row (" + moves + " moves in 20 frames)");
            } else {
                equal(0, moves, "the model shows beta.6's stall: each repeat started the wait over");
            }
        }
        String dk = cut(home, "@Override public boolean dispatchKeyEvent(KeyEvent e) {", "private static boolean isDpad(int k) {");
        truth(ordered(dk, "introKeys.take(", "if (columnWait != null && e.getAction() == KeyEvent.ACTION_DOWN",
                "&& Glide.sameHeldPress(e.getRepeatCount(), e.getKeyCode(), e.getDownTime(), columnWaitCode, columnWaitDownTime)) return true;",
                "{ firstKeyDone = true; inputVersion++; dropColumnWait(); }"),
                "a repeat of the waiting press is kept from ending the wait; the welcome's keys still come first");
        truth(ordered(dk, "columnWaitCode = code;", "columnWaitDownTime = e.getDownTime();", "if (moveByColumn(f, code == KeyEvent.KEYCODE_DPAD_DOWN, 0)) return true;"),
                "the press is noted before its move can start a wait");

        // Surviving fault 1: no two-argument entry point left to reverse the direction in
        truth(!home.contains("moveByColumn(View f, boolean down)"), "one entry point: the key's own direction goes straight in");
        equal(3, count(home, "moveByColumn("), "defined once, called by the key and by the wait");
        // Surviving fault 2: the centre comes from the card you're on, measured
        int[] lefts = {0, 200, 400, 600}, rights = {200, 400, 600, 800};
        equal(510, Glide.centreOf(400, 200, 1.1f), "the third card, zoomed by focus: its middle");
        equal(2, Glide.column(lefts, rights, Glide.centreOf(400, 200, 1.1f)), "so the move lands under the third card");
        equal(0, Glide.column(lefts, rights, Glide.centreOf(0, 200, 1.1f)), "and from the first, under the first");
        truth(home.contains("int centre = Glide.centreOf(locB[0], f.getWidth(), f.getScaleX());\n        int pick = Glide.column(lefts, rights, centre);"),
                "from where the focused card is (surviving fault: centre forced to 0)");
        // Surviving fault 3: a dropped wait leaves no listener behind
        String drop = cut(home, "private void dropColumnWait() {", "private static int[] widthsOf(");
        truth(ordered(drop, "columnWaitTree.removeOnPreDrawListener(columnWait);", "columnWait = null;", "columnWaitTree = null;"),
                "unhooked before it's forgotten (surviving fault: removal left out)");
        equal(1, count(home, "addOnPreDrawListener(columnWait)"), "hooked in one place");
        equal(1, count(home, "removeOnPreDrawListener(columnWait)"), "unhooked in one place, which every end goes through");

        // F3: a search on screen and a retained All apps follow a new list
        truth(ordered(search, "void appsChanged() {", "if (!open || shownQuery == null) return;", "Object pkg = inApps ? cur.getTag() : null;",
                "emptyRow(appsRow);", "boolean any = fillAppMatches(shownQuery);", "if (pkg != null && pkg.equals(appsRow.getChildAt(i).getTag())) to = appsRow.getChildAt(i);",
                "to.requestFocus();"), "only the app matches, for the query on screen; focus stays on the same app");
        truth(ordered(cut(search, "private void performSearch() {", "private boolean fillAppMatches("), "shownQuery = null;", "if (q.length() < 2) {",
                "shownQuery = q;", "boolean anyApps = fillAppMatches(q);", "renderTmdbResults(q, res, appsRow.getChildCount() > 0, token);"),
                "the query is noted once it's searched; TMDB's answer sees the app matches as they are by then");
        truth(search.contains("chip.setTag(a.pkg);"), "each app chip knows its app");
        truth(ordered(all, "@Override protected void onResume() {", "if (!Apps.changedSince(this, appsSeen)) return;",
                "if (moving()) readAfterMove = true;", "else load(focusKey());"),
                "All apps back from the store: read again if an app changed; while one is being moved, once the move ends");
        // beta.8: Android TV's Settings and App info are see-through side panels; All apps only pauses behind them
        String hook = lifecycleAround(all, "Apps.changedSince(this, appsSeen)");
        List<String> sidePanel = Arrays.asList("onPause", "onResume");
        List<String> fullScreen = Arrays.asList("onPause", "onStop", "onRestart", "onStart", "onResume");
        truth(sidePanel.contains(hook), "back from App info's side panel (only paused): the check runs (in " + hook + ")");
        truth(fullScreen.contains(hook), "back from the Play Store (stopped): the check runs (in " + hook + ")");
        equal(1, count(all, "Apps.changedSince("), "one return check");
        truth(!all.contains("void onRestart()") && !all.contains("void onStart()"), "no second return path that a side panel would skip");
        truth(ordered(cut(all, "private void load(final String refocusKey) {", "@Override public void onBackPressed()"),
                "final int gen = ++loadGen;", "appsSeen = Apps.changeCount(this);", "U.IO.execute(", "if (gen != loadGen || isDestroyed()) return;",
                "build(apps, now != null ? now : refocusKey);"),
                "counted before reading; only the newest read is shown");
        equal(1, count(all, "Apps.load("), "every read goes through it");
        truth(all.contains("wrap.setTag(a.pkg);"), "focus stays on the app it was on");

        // F4: on a box whose change record never says so, pinning an app Home hasn't read makes it read again
        Set<String> known = new HashSet<>(Arrays.asList("a.one", "b.two"));
        truth(Apps.namesUnknown("a.one,nuvio.tv", known, p -> true), "pinned from All apps, not in Home's list: read again");
        truth(!Apps.namesUnknown("a.one,b.two", known, p -> true), "all known: nothing");
        truth(!Apps.namesUnknown("a.one,gone.app", known, p -> false), "gone since it was pinned (or hidden): no reload each time");
        truth(!Apps.namesUnknown(null, known, p -> true) && !Apps.namesUnknown("", known, p -> true) && !Apps.namesUnknown(" , ", known, p -> true),
                "no order, or nothing in it: nothing");
        Apps.ChangeLog mute = n -> null; // never says
        equal(0, Apps.changeCount(mute), "such a box looks like nothing ever changed");
        truth(!Apps.changedSince(0, mute), "so a return doesn't read again; only the pin above does");
        String dock = cut(home, "} else if (U.P_DOCK_ORDER.equals(key)) {", "} else if (Wallpapers.P_MODE.equals(key)");
        truth(ordered(dock, "fillApps", "if (Apps.namesUnknown(prefs.getString(U.P_DOCK_ORDER, null), appPkgs(), this::installed)) {",
                "forgetPlayer();", "U.MAIN.removeCallbacks(quietAppsLoad);", "U.MAIN.postDelayed(quietAppsLoad, APPS_SETTLE_MS);"),
                "one quiet read, which redraws only on a change");
        truth(home.contains("return !Apps.HIDDEN.contains(pkg) && !prefs.getBoolean(\"hide_\" + pkg, false) && U.isInstalled(getPackageManager(), pkg);"),
                "an app Home would list: installed and not hidden");

        // Changelog (Codex's wording)
        truth(log.contains("After a refresh, Up and Down wait briefly for the cards to settle.")
                && !log.contains("then lands on the card above or below, not on the first one"), "no promise of a column");
        truth(log.contains("an app installed while Home was away can now be pinned without restarting Vesper.")
                && !log.contains("Nuvio from the Play Store"), "plain, without a store named");
        truth(log.contains("All apps and a search that's open follow along too, also when you uninstall an app from its App info."),
                "beta.8: App info's side panel named once, plainly");
        truth(log.contains("With **Player app** on Auto, Vesper picks its player again when you're back. If a different Nuvio app takes priority, Open and Continue watching follow it.")
                && !log.contains("can take over Open and Continue watching at once") && !log.contains("a Nuvio app installed this way is the one titles open in"),
                "Auto picks again on return; another Nuvio app is followed only when Auto ranks it first (Arc stayed on the Shield), and not 'at once' (final review)");
        truth(log.contains("Volume and mute still work while it plays."), "the welcome line says volume still works");
    }

    /** GitHub #7 (1.7.0): Continue watching keeps the order you watched in. TMDB's genres mark much anime and animation
     *  as Kids; that used to send the newest title to the end of the row (13th of 13, past the 12 cards Home shows). */
    private static void v170ContinueOrderChecks(String home) throws Exception {
        long now = System.currentTimeMillis();
        // One older title: the newest, flagged Kids, stays first
        List<Nuvio.Item> two = new ArrayList<>(Arrays.asList(cwRow("Older Show", "S2 E3", now - 60_000, false),
                cwRow("Frieren", "S1 E5", now, true)));
        HomeActivity.tidyContinue(two);
        equal(Arrays.asList("Frieren", "Older Show"), titles(two), "#7: the newest title stays first, Kids or not");

        // Twelve older titles, handed over out of order: all thirteen stay, newest first
        List<Nuvio.Item> many = new ArrayList<>();
        List<String> expected = new ArrayList<>();
        expected.add("Frieren");
        for (int i = 1; i <= 12; i++) expected.add("Older " + i);
        for (int i = 12; i >= 1; i -= 2) many.add(cwRow("Older " + i, "S1 E" + i, now - i * 60_000L, false));
        many.add(cwRow("Frieren", "S1 E5", now, true));
        for (int i = 11; i >= 1; i -= 2) many.add(cwRow("Older " + i, "S1 E" + i, now - i * 60_000L, false));
        List<Nuvio.Item> flagged = new ArrayList<>(many);
        HomeActivity.tidyContinue(flagged);
        equal(expected, titles(flagged), "#7: 13 titles, newest first, the Kids one not moved to the end");

        // The flag changes nothing about the order
        List<Nuvio.Item> unflagged = new ArrayList<>();
        for (Nuvio.Item it : many) unflagged.add(cwRow(it.title, it.episode, it.engaged, false));
        HomeActivity.tidyContinue(unflagged);
        equal(titles(unflagged), titles(flagged), "#7: the same order with and without the Kids flag");
        List<Nuvio.Item> allKids = new ArrayList<>();
        for (Nuvio.Item it : many) allKids.add(cwRow(it.title, it.episode, it.engaged, true));
        HomeActivity.tidyContinue(allKids);
        equal(expected, titles(allKids), "#7: and when every title is flagged");

        // Both apps report the same title: the newest copy wins, flagged or not
        Nuvio.Item newCopy = cwRow("Frieren", "S1 E6", now, true), oldCopy = cwRow("Frieren", "S1 E5", now - 300_000, false);
        List<Nuvio.Item> dup = new ArrayList<>(Arrays.asList(oldCopy, cwRow("Other", "S1 E1", now - 120_000, false), newCopy));
        HomeActivity.tidyContinue(dup);
        equal(Arrays.asList("Frieren", "Other"), titles(dup), "#7: one Frieren, still first");
        truth(dup.get(0) == newCopy, "#7: and it's the newest copy (S1 E6)");

        // The rules that stay: 90 days, just started, each title once
        Nuvio.Item stale = cwRow("Stale Kids Show", "S1 E1", now - 91L * 86_400_000L, true);
        Nuvio.Item started = cwRow("Just Started Film", null, now - 1_000, true);
        started.durationMs = 7_200_000; started.positionMs = 60_000;
        List<Nuvio.Item> rules = new ArrayList<>(Arrays.asList(stale, started, cwRow("Kept", "S1 E2", now - 2_000, true)));
        HomeActivity.tidyContinue(rules);
        equal(Arrays.asList("Kept"), titles(rules), "#7: 90 days and just started still leave the row");

        // Source: no Kids partition, no Kids badge; the flag still feeds recommendations
        String tidy = cut(home, "static void tidyContinue(List<Nuvio.Item> list) {", "static boolean barelyStarted(");
        truth(!tidy.contains("kids"), "#7: tidyContinue doesn't look at the Kids flag");
        String fill = cut(home, "cwRow.removeAllViews();", "p.addView(thumb, new LinearLayout.LayoutParams(V.dp(66), V.dp(42)));");
        truth(!fill.contains("kids") && !fill.contains("Kids") && !fill.contains("markKids"), "#7: no Kids badge on Continue watching");
        equal(0, count(home, "markKids"), "#7: the badge's mixed-row check is gone");
        truth(readSource("Streaming.java").contains("it.kids = !grown && (gs.contains(10762) || gs.contains(16) || familyFirst);"),
                "#7: Streaming still marks Kids titles (For you and Because you watched use it)");
        truth(readSource("ForYou.java").contains("!it.kids"), "#7: For you still leaves Kids titles out of its grown-up seeds");
    }

    private static Nuvio.Item cwRow(String title, String episode, long engaged, boolean kids) {
        Nuvio.Item it = new Nuvio.Item();
        it.title = title;
        it.episode = episode;
        it.durationMs = 2_400_000;
        it.positionMs = 600_000; // ten minutes in
        it.engaged = engaged;
        it.kids = kids;
        return it;
    }


    /** 1.6.1 release: Codex's final review (F1-F3) and its surviving fault. */
    private static Apps.App app180(String pkg, String cat) {
        Apps.App a = new Apps.App();
        a.pkg = pkg;
        a.category = cat;
        return a;
    }

    private static String group180(List<Apps.App> all, String cat, String order) {
        StringBuilder sb = new StringBuilder();
        for (Apps.App a : Apps.inCategory(all, cat, order.isEmpty() ? new ArrayList<>() : Arrays.asList(order.split(",")))) sb.append(a.pkg).append(' ');
        return sb.toString().trim();
    }

    /** 1.8.0, Change order in All apps: where the arrows take an app, what's saved, and how the groups follow it. */
    /** 1.8.0: hold OK on Home's gear for a short menu (Turn off, Sleep timer, Wi-Fi, Sound, Recent apps, the TV's settings). */
    /** 1.8.0: the guides only send people to pages Settings has (the old names were still all over them after the move to six). */
    /** 1.8.0: full screen, a Continue watching title its app named exactly has TMDB's large backdrop, not a still or a portrait poster. */
    /**
     * One shelf at a time over the Cinema Dock: the rules (ShelfStage) in every mix of full and empty shelves, and how
     * Home's rows and keys hang on them. tests/shelf_stage_probe.py runs Home's own navigation code.
     */
    private static void v180OneShelfChecks(String home) throws Exception {
        final int dock = ShelfStage.DOCK;
        for (int mix = 0; mix < 8; mix++) {
            boolean[] full = {(mix & 1) != 0, (mix & 2) != 0, (mix & 4) != 0};
            List<Integer> order = new ArrayList<>(Arrays.asList(dock)); // the dock, then the shelves with something in them
            for (int i = 0; i < 3; i++) if (full[i]) order.add(i);
            String in = " with " + order;
            ShelfStage s = new ShelfStage();
            equal(dock, s.open(), "no shelf to begin with");
            equal(order.size() > 1 ? order.get(1) : dock, s.start(full), "Down from the dock: the first shelf" + in);
            for (int k = 2; k < order.size(); k++) equal(order.get(k), s.move(full, true), "Down: the next one" + in);
            if (order.size() > 1) {
                int last = order.get(order.size() - 1), turn = s.turn();
                equal(last, s.move(full, true), "Down on the last one stays" + in);
                equal(turn, s.turn(), "and isn't a change of shelf");
                for (int k = order.size() - 2; k >= 0; k--) equal(order.get(k), s.move(full, false), "Up: the one before, the dock at the end" + in);
            }
            for (int on = 0; on < 3; on++) { // the rows change by themselves while one is open
                ShelfStage t = new ShelfStage();
                boolean[] all = {true, true, true};
                t.start(all);
                while (t.open() != on) t.move(all, true);
                int turn = t.turn(), want = on;
                if (!full[on]) {
                    want = dock;
                    for (int i = 0; i < on; i++) if (full[i]) want = i;
                    for (int i = 2; i > on; i--) if (full[i]) want = i;
                }
                equal(want, t.settle(full), "from " + on + in + ": the same, else the next, the one before, the dock");
                equal(want == on, t.turn() == turn, "and nothing has moved when it stays");
            }
            ShelfStage closed = new ShelfStage();
            equal(dock, closed.settle(full), "on the dock, rows that fill never open a shelf");
        }

        // The card you were on, per shelf, until you're back on the dock
        boolean[] all = {true, true, true};
        List<String> cw = Arrays.asList("a", "b", "c", "d"), wl = Arrays.asList("switch", "x", "y", "z");
        ShelfStage s = new ShelfStage();
        equal(-1, s.card(cw, "switch"), "no card on the dock");
        s.start(all);
        equal(0, s.card(cw, "switch"), "the first time: the first card");
        equal(-1, s.card(new ArrayList<>(), "switch"), "none on an empty row");
        s.keep("c", 2);
        s.move(all, true);
        equal(1, s.card(wl, "switch"), "the first title, not the list switch");
        equal(0, s.card(Arrays.asList("switch"), "switch"), "unless that's all there is");
        s.keep("y", 2);
        s.move(all, false);
        equal(2, s.card(cw, "switch"), "back on the card you left");
        equal(0, s.card(Arrays.asList("c", "a", "b"), "switch"), "wherever it is now");
        equal(2, s.card(Arrays.asList("a", "b", "d", "e"), "switch"), "gone: the one that took its place");
        equal(1, s.card(Arrays.asList("a", "b"), "switch"), "or the last one");
        s.move(all, true);
        equal(2, s.card(wl, "switch"), "each shelf has its own");
        s.keep("switch", 0);
        s.move(all, true);
        s.move(all, false);
        equal(0, s.card(wl, "switch"), "left on the switch: back on the switch");
        s.keep(null, 3);
        equal(3, s.card(wl, "switch"), "a card without a tag: by its place");
        s.close();
        s.keep("z", 3); // nothing is open: nothing to remember
        s.start(all);
        equal(0, s.card(cw, "switch"), "from the dock, or with another profile, it starts over");
        s.move(all, true);
        equal(1, s.card(wl, "switch"), "on every shelf");

        // Home's rows tell what they have, and only ShelfStage's shelf is put on screen
        String shelves = home.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\n]*", "");
        String cwFill = cut(shelves, "private void fillContinue() {", "for (int i = 0; i < cwItems.size(); i++)");
        truth(ordered(cwFill, "cwRow.removeAllViews();", "cwHas = !cwItems.isEmpty();", "shelvesChanged();", "syncClassicStack();"), "Continue watching");
        String wlFill = cut(shelves, "private void fillWatchlist() {", "addToRow(wlRow, makeShelfSwitch(next));");
        truth(ordered(wlFill, "wlRow.removeAllViews();", "if (sides.isEmpty()) {", "wlHas = false;", "shelvesChanged();", "return;", "wlSide = sides.contains(want)", "wlHas = true;", "shelvesChanged();"),
                "the Watchlist row, empty or not, once it knows which list it shows (the line below another shelf names it)");
        String svcFill = cut(shelves, "private void fillServices() {", "private static final int SVC_FILL");
        truth(ordered(svcFill, "svcRow.removeAllViews();", "addToRow(svcRow, wrap);", "shelvesChanged();", "refreshDockCaption();"), "the services, once their tiles are in");
        equal(4, count(shelves, "shelvesChanged();"), "nothing else does");
        equal(2, count(shelves, "Block.setVisibility("), "no row puts itself on screen: only building the first two sets them, to empty");
        equal(2, count(shelves, "Block.setVisibility(View.GONE);\n    }"), "at the end of their build");
        truth(ordered(cut(shelves, "shelvesOpen = false;\n        stage.close();", "buildCinemaDock("), "cwHas = false; wlHas = false;"),
                "Home built again (another profile, size, theme or layout) remembers nothing");
        String place = cut(shelves, "FrameLayout place = new FrameLayout(this);", "private boolean[] filledShelves()");
        truth(ordered(place, "buildContinue(place);", "buildWatchlist(place);", "buildServices(place);", "gravity = Gravity.BOTTOM;", "shelvesBox.addView(place,", "V.ellipsize(shelfCue);", "shelvesBox.addView(shelfCue,"),
                "the shelves share one place, with the line under it");
        truth(!place.contains("shelfCue.setFocusable("), "the line can't have focus");
        truth(ordered(cut(shelves, "@Override public void onBackPressed() {", "private "), "glassMenu.handleBack()", "detailsSheet.handleBack()", "searchSheet.handleBack()", "exitAmbient(true)", "setShelvesOpen(false, true)"),
                "Back: a menu, Details, Search and Ambient before the shelves");
        truth(ordered(cut(shelves, "private void showShelf(boolean down, boolean focus) {", "private void placeShelves() {"),
                "block.setVisibility(View.VISIBLE);", "if (focusRing != null) focusRing.hide(0);", "focusNow(card);", "placeShelves();", ".start();"),
                "the new shelf, the ring let go, focus on its card, then the other shelf away");
        truth(ordered(cut(home, "@Override protected void onNewIntent(", "@Override protected void onActivityResult("),
                "detailsSheet.dismiss();", "if (cinemaDock && shelvesOpen) setShelvesOpen(false, false);", "focusDefault();"),
                "the Home button: back to the dock at once, whatever was open");
        truth(shelves.contains("glassMenu = new GlassMenu(this, root, this::menuChanged);"), "a menu that closes puts focus back on the open shelf");
        truth(cut(shelves, "private int heroLogoMax(boolean trend)", "}").contains("return heroCompact() ? 50")
                && cut(shelves, "private void sizeHeroTitle(", "int tLen").contains("boolean compact = heroCompact();")
                && cut(shelves, "private boolean heroCompact()", "\n").contains("{ return classicFull || (allShelves && shelvesOpen); }"),
                "the title is only small over Classic's four rows, and over all the dock's shelves at once (1.8.2)");
        truth(!shelves.contains("updateHeroCompact") && cut(shelves, "private void syncDockHero() {", "boolean compact").contains("if (!allShelves || hero == null) return;"),
                "one shelf at a time never shrinks it");
        truth(readSource("ShelfStage.java").indexOf("import android") < 0, "ShelfStage is plain Java");
    }

    /**
     * 1.8.2: One shelf at a time can be switched off (Reddit, after 1.8.0): Down from the Cinema Dock then shows every
     * shelf with titles together, as 1.7.2 did. On for everyone, upgrades and old backups included. The walks are in
     * shelf_stage_probe.py; these hold the setting, the layout and the keys to it.
     */
    private static void v182AllShelvesChecks(String home) throws Exception {
        equal("one_shelf", U.P_ONE_SHELF, "the setting's key");
        String code = home.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\n]*", "");
        equal(1, count(code, "U.P_ONE_SHELF, true)"), "Home reads it once, on by default: upgrades and backups without it keep one shelf");
        truth(code.contains("allShelves = cinemaDock && !prefs.getBoolean(U.P_ONE_SHELF, true);"), "and only over the Cinema Dock: Classic is as it was");
        truth(ordered(cut(code, "cinemaDock = prefs.getBoolean(U.P_CINEMA_DOCK, true);", "buildHero(col);"), "allShelves = "), "read with the layout, before Home is built");
        truth(cut(code, "@Override public void onSharedPreferenceChanged(", "} else if (U.P_BRIGHT_SVC.equals(key))").contains("|| U.P_ONE_SHELF.equals(key)"),
                "switched while Home runs: built again, on the dock");
        equal("b", Backup.Policy.expectedType("one_shelf"), "a backup holds it as a switch");
        truth(Backup.Policy.shouldExportSharedKey("one_shelf", false), "and takes it along");
        for (String[] list : new String[][] {Profiles.PERSONAL_BOOLEANS, Profiles.PERSONAL_STRINGS}) {
            truth(!Arrays.asList(list).contains(U.P_ONE_SHELF), "the TV's, like Cinema Dock layout: the same for every profile");
        }
        truth(!SettingsActivity.isPersonalRow("layout.one_shelf"), "and Settings doesn't mark it as a profile's");

        // Settings › Home & ambient: right under Cinema Dock layout, only while that's on, its choice kept while it's off
        SettingsIndex.Def one = SettingsIndex.ONE_SHELF;
        equal("layout", one.cat, "on the Home & ambient page");
        equal("layout.dock", one.parent, "under Cinema Dock layout");
        equal("Turn on Cinema Dock layout first", one.needs(), "Search says what it needs");
        equal("One shelf at a time", one.title(), "its name");
        List<SettingsIndex.Def> defs = SettingsIndex.defs();
        equal(SettingsIndex.ONE_SHELF, defs.get(defs.indexOf(SettingsIndex.DOCK) + 1), "Search lists it right after Cinema Dock layout");
        String settings = readSource("SettingsActivity.java");
        String page = cut(settings, "private void buildLayoutWeather() {", "private void buildSources() {");
        truth(ordered(page, "toggle(SettingsIndex.DOCK, U.P_CINEMA_DOCK, true);", "final View oneShelf = toggle(SettingsIndex.ONE_SHELF, U.P_ONE_SHELF, true);",
                "final View appsFirst = toggle(SettingsIndex.APPS_FIRST"), "the row right under Cinema Dock layout, on by default");
        truth(page.contains("oneShelf.setVisibility(dockNow ? View.VISIBLE : View.GONE);"), "shown with the dock, hidden in Classic (its choice stays)");
        equal(1, count(settings, "U.P_ONE_SHELF"), "Settings only ever shows it: switching the layout leaves it as it is");

        // Home: the shelves one above the other, no line for a next shelf, Up and Down from row to row
        String dock = cut(code, "private void buildCinemaDock(", "private void buildOneShelfPlace() {");
        truth(ordered(dock, "if (allShelves) {", "buildContinue(shelvesBox);", "buildWatchlist(shelvesBox);", "buildServices(shelvesBox);",
                "cwHead.setVisibility(View.GONE);", "setSpace(cwTail, 4);", "setSpace(wlTail, 3);", "} else {", "buildOneShelfPlace();", "}"),
                "all at once: in 1.7.2's order, straight in the column, without Continue watching's heading (room for the title at Large); one at a time: the shared place");
        equal(1, count(code, "cwHead.setVisibility("), "the heading stays everywhere else: one shelf at a time and Classic");
        truth(!cut(dock, "if (allShelves) {", "} else {").contains("shelfCue"), "and no line under them");
        truth(code.contains("} else if (allShelves ? stackKey(code, f) : shelfKey(code, f)) {"), "the keys: rows or one shelf");
        String stack = cut(code, "private boolean stackKey(int code, View f) {", "private void moveShelf(boolean down) {");
        truth(ordered(stack, "if (topBarBtns.contains(f)) return false;", "List<LinearLayout> rows = visibleShelves();",
                "if (code == KeyEvent.KEYCODE_DPAD_UP && at == 0) {", "setShelvesOpen(false, true);", "return code == KeyEvent.KEYCODE_DPAD_DOWN && at == rows.size() - 1;"),
                "Up from the top row: the dock; Down on the bottom row stays; the rest goes on to Classic's columns");
        String keys = cut(code, "} else if (allShelves ? stackKey(code, f) : shelfKey(code, f)) {", "private static boolean isDpad(int k)");
        truth(ordered(keys, "if ((code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN) && isShelfCard(f)) {", "moveByColumn(f, code == KeyEvent.KEYCODE_DPAD_DOWN, 0)"),
                "between rows: moveByColumn, with 1.8.1's Down at Compact (GitHub #14)");
        truth(cut(code, "private View firstShelfItem() {", "List<LinearLayout> shelves").contains("if (cinemaDock && !allShelves) {"),
                "focus starts on the top row's first card, not a remembered shelf");
        truth(cut(code, "private void placeShelves() {", "if (shelfCue != null)").contains("!cinemaDock || allShelves || i == stage.open() ? View.VISIBLE : View.INVISIBLE"),
                "every shelf with titles on screen, an empty one gone (no gap)");
        truth(ordered(cut(code, "private void shelvesChanged() {", "placeShelves();\n    }"), "if (cinemaDock && shelvesOpen && allShelves) {",
                "ShelfStage.next(filledShelves(), ShelfStage.DOCK, true) == ShelfStage.DOCK", "setShelvesOpen(false, true);"),
                "a refresh never moves you to another shelf; the dock only when none has anything");
        truth(ordered(cut(code, "private void setShelvesOpen(boolean open, boolean animate) {", "final float rise"),
                "if (open && stage.start(filledShelves()) == ShelfStage.DOCK) return;", "shelvesOpen = open;", "syncDockHero();"),
                "nothing on any shelf: the dock stays; else the title makes room");
        truth(ordered(cut(code, "private void syncDockHero() {", "private static void setSpace("), "setSpace(hero, compact ? 112 : 180);", "setSpace(heroGap, compact ? 6 : 18);",
                "heroLogo.setMaxHeight(V.dp(V.still(heroLogoMax(trend))));", "sizeHeroTitle(heroTitle.getText());"), "1.7.2's room for the title over three rows");
        truth(ordered(cut(code, "private void setShelvesOpen(boolean open, boolean animate) {", "final float rise"), "if (open) {", "placeShelves();", "syncHeroEyebrow(displayedHeroKey);\n            startRowsOver();")
                && ordered(cut(code, "private void startRowsOver() {", "\n    }"), "HorizontalScrollView hs = (HorizontalScrollView) row.getParent();", "hs.scrollTo(0, 0);", "hs.smoothScrollBy(0, 0);"),
                "opened again, every row starts at its first card, one shelf or all, and a slide still under way is stopped (shelf_stage_probe: scrollWalks)");
        truth(cut(code, "private boolean focusInPlace() {", "\n    }").contains("if (shelvesOpen && allShelves) return visibleShelves().contains(f.getParent());"),
                "a menu that closes over any of the rows leaves focus there");

        // Classic: none of it
        truth(cut(code, "private boolean heroCompact()", "\n").contains("classicFull ||"), "Classic's four rows still make the title small");
        truth(!cut(code, "private void syncClassicStack() {", "private void syncDockHero() {").contains("allShelves"), "and Classic's own sizes don't depend on it");
    }

    private static void v180SharpPictureChecks() throws Exception {
        String big = Streaming.Art.BACKDROP + "/big.jpg", still = "https://example.org/still-w300.jpg";
        equal(big, Streaming.Art.backdrop("/big.jpg"), "TMDB's backdrop, at full size");
        for (String no : new String[] {null, "null", "", "/"}) equal(null, Streaming.Art.backdrop(no), "TMDB has none: " + no);

        Nuvio.Item it = item("series", 0, "Harbour Lights");
        it.addonArt = true;
        it.poster = still;
        equal(null, Addons.wideBackdrop(it), "nothing better known: the app's own picture, as before");
        equal(still, SpotSource.picture(it), "in the spotlight and Ambient too");
        it.wide = big;
        equal(big, Addons.wideBackdrop(it), "TMDB's large one");
        equal(big, SpotSource.picture(it), "in the spotlight and Ambient too");
        equal(still, it.cardArt(), "the card keeps the app's picture");
        equal(still, it.art(), "so does everything else that asks for the title's own");
        Nuvio.Item saved = Watchlist.forSave(it);
        equal(big, saved.poster, "saved to the Watchlist, it keeps the large one");
        truth(Addons.publicArt(big), "a link that may be saved: TMDB's, and nobody's key in it");
        it.wide = null;
        equal(null, Watchlist.forSave(it).poster, "without one, a link that may hold a key still isn't saved");

        String hero = cut(readSource("HomeActivity.java"), "private String heroArt(Nuvio.Item it) {", "\n    }");
        truth(ordered(hero, "String art = Img.sized(it.art(), tmdbWallSize());", "String wide = Img.sized(Addons.wideBackdrop(it), tmdbWallSize());",
                "if (wide == null || wide.equals(art)) return art;", "backdropFallback.put(wide, art);", "return wide;"),
                "in the size this TV needs; the app's own when it doesn't load, unless that's the same picture");

        it.poster = null;
        it.wide = big;
        equal(big, it.cardArt(), "a title without any picture (from a tracking service) gets one on its card too");
        equal(big, it.art(), "and on its page");
        equal(1, SpotSource.titles(SpotSource.CW, Arrays.asList(it)).size(), "so the spotlight can show it");

        // only for a title found by the id its app gave: a search by name can find a namesake
        String classify = cut(readSource("Streaming.java"), "static void classify(Context c, List<Nuvio.Item> list) {", "/** A recommendation from TMDB based on");
        equal(2, count(classify, "it.wide = "), "two ways to be sure of the title");
        truth(ordered(classify, "if (it.matchId > 0 && (", "cachedObj(c, \"https://api.themoviedb.org/3/\" + it.matchType + \"/\" + it.matchId",
                "it.wide = Art.backdrop(d.optString(\"backdrop_path\", null));", "/3/find/\" + it.imdbId", "if (o != null && o.optLong(\"id\", 0) <= 0) o = null;",
                "if (o != null) it.wide = Art.backdrop(o.optString(\"backdrop_path\", null));", "&query=\" + Uri.encode(it.title)"),
                "its TMDB id, or its IMDb id; from the answer Home already has, and never after a search by name");
        equal(4, count(classify, "cachedGet(c, ") + count(classify, "cachedObj(c, "), "no extra question to TMDB");
    }

    /** 1.8.0, GitHub #4: the spotlight can show Continue watching, the Watchlist or an add-on list instead of Vesper's picks. */
    private static void v180SpotSourceChecks() throws Exception {
        // the rule itself: a list's own order, each title once, none without a picture, and what the line above says
        Nuvio.Item going = item("series", 0, "Harbour Lights");
        going.matchId = 11; going.episode = "S2 E3"; going.poster = "https://image.tmdb.org/t/p/original/a.jpg";
        going.positionMs = 600_000; going.durationMs = 3_000_000; going.watchNextType = 0;
        Nuvio.Item next = item("series", 0, "Nine Rooms");
        next.episode = "S1 E1"; next.thumb = "https://image.tmdb.org/t/p/original/b.jpg"; next.watchNextType = 1;
        Nuvio.Item bare = item("movie", 5, "No picture");
        Nuvio.Item again = item("series", 0, "Harbour Lights");
        again.poster = "https://image.tmdb.org/t/p/original/c.jpg";
        List<Nuvio.Item> cw = SpotSource.titles(SpotSource.CW, Arrays.asList(next, going, bare, again, null));
        equal(Arrays.asList(next, going), cw, "the list as it is: in its order, each title once, only with a picture");
        equal("Continue watching", going.spot, "a title you're in the middle of");
        equal(Nuvio.Resume.heroLabel(1), next.spot, "and one with a next episode, as on the shelf");
        Nuvio.Item saved = item("movie", 6, "Saved");
        saved.poster = "https://image.tmdb.org/t/p/original/d.jpg";
        SpotSource.titles(SpotSource.WL, Arrays.asList(saved));
        equal("Watchlist", saved.spot, "a saved title says Watchlist");
        saved.channel = "Popular \u00b7 Films";
        SpotSource.titles("0123|movie|top", Arrays.asList(saved));
        equal("Popular \u00b7 Films", saved.spot, "an add-on's title says its list");
        truth(SpotSource.titles(SpotSource.WL, new ArrayList<>()).isEmpty(), "an empty list has none: Vesper's picks show");
        truth(!SpotSource.isAddonList("") && !SpotSource.isAddonList("cw") && !SpotSource.isAddonList("wl") && SpotSource.isAddonList("0123|movie|top"), "which lists come from an add-on");

        Nuvio.Item tall = item("movie", 0, "Tall");
        tall.poster = tall.posterTall = "https://example.org/tall.jpg";
        equal("https://example.org/tall.jpg", SpotSource.picture(tall), "a poster when that's all there is");
        tall.imdbId = "tt0111161";
        equal(Addons.wideBackdrop(tall), SpotSource.picture(tall), "a real backdrop before a portrait poster");
        equal(next.thumb, SpotSource.picture(next), "or the wide picture of its card");
        equal(null, SpotSource.picture(bare), "or nothing");

        String was = SpotSource.sig(cw);
        equal(was, SpotSource.sig(SpotSource.titles(SpotSource.CW, Arrays.asList(next, going))), "read again and the same: the spotlight is left alone");
        going.positionMs = 1_200_000;
        truth(!was.equals(SpotSource.sig(cw)), "watched further: it follows");
        going.positionMs = 600_000; going.episode = "S2 E4";
        truth(!was.equals(SpotSource.sig(cw)), "the next episode: it follows");

        // in the spotlight a list of your own gets nothing of Vesper's in between
        Nuvio.Item a = item("movie", 1, "A"), b = item("movie", 2, "B"), c = item("movie", 3, "C"), because = pick("movie", 4, "D");
        HomeActivity home = state(Arrays.asList(a, b, c), 1, because, false);
        set(home, "trendOwn", true);
        invoke(home, "mergePick");
        equal(Arrays.asList(a, b, c), get(home, "trend"), "no Because you watched title in your own list");
        selected(home, b, "and the title on screen stays, also before the first button press");
        set(home, "trendOwn", false);
        invoke(home, "mergePick");
        selected(home, because, "with Vesper's picks it leads, as before");

        Method ownTitles = HomeActivity.class.getDeclaredMethod("ownTitles", String.class);
        ownTitles.setAccessible(true);
        home = state(new ArrayList<>(), 0, null, false);
        set(home, "cwItems", new ArrayList<Nuvio.Item>()); // field initialisers don't run here
        equal(null, ownTitles.invoke(home, SpotSource.CW), "Continue watching isn't read yet: wait, don't show other titles first");
        set(home, "cwRead", true);
        equal(new ArrayList<>(), ownTitles.invoke(home, SpotSource.CW), "read, and empty: Vesper's picks");
        equal(null, ownTitles.invoke(home, "0123|movie|top"), "an add-on list that's still being read: wait");
        set(home, "spotList", new ArrayList<>(Arrays.asList(saved)));
        equal(Arrays.asList(saved), ownTitles.invoke(home, "0123|movie|top"), "and its titles once it's read");

        String src = readSource("HomeActivity.java");
        String load = cut(src, "private void loadTrending() {", "/** Your list is empty or no longer picked");
        truth(ordered(load, "if (spotBtn == null || ownSpotlight()) return;", "trendInFlight = true;", "Streaming.trending(app, expectedRev, expectedId);",
                "if (ownSpotlight()) return;", "if (trendOwn) dropOwnTitles();", "trendOwn = false;", "applyTrending(list);"),
                "TMDB's picks aren't asked for, or put up, while your own list has the spotlight; without any picks your old list still goes");
        truth(cut(src, "private boolean needsTrendBatch() {", "\n    }").contains("if (trendInFlight || spotOwn || prefs == null) return false;"), "nor every ten seconds");
        truth(cut(src, "private void ownListChanged() {", "\n    }").contains("if (!ownSpotlight() && (trendOwn || needsTrendBatch())) loadTrending();"),
                "the last title of your list is off screen at once, also just after TMDB couldn't be reached");
        Nuvio.Item found = item(null, 0, "Found by name");
        equal(null, found.tmdbPath(), "no id, no logo");
        found.matchId = 42; found.matchType = "tv";
        equal("tv/42", found.tmdbPath(), "a series Nuvio didn't say the kind of never gets the logo of the film with its number");
        found.type = "series"; found.matchType = "movie";
        equal("movie/42", found.tmdbPath(), "the number it was found by goes with the kind it was found as");
        found.guessed = true;
        equal(null, found.tmdbPath(), "a number found by name only may be a namesake's: no logo");
        found.tmdbId = 7; found.type = "series";
        equal("tv/7", found.tmdbPath(), "its own number does");
        found.tmdbId = 42;
        equal(null, found.tmdbPath(), "the guess stays a guess once Details has used it");
        truth(!found.doubtful() && found.linkId() == 42, "known by name only: the guess is all there is to open it by");
        found.imdbId = "tmdb:42";
        equal(42L, found.linkId(), "also with Vesper's own note of that number");
        found.imdbId = "tt0000001";
        truth(found.doubtful() && found.linkId() == 0, "next to its own IMDb id the guess goes nowhere: they could be two titles");
        truth(Watchlist.forSave(found).doubtful(), "and a Watchlist copy knows it too");
        truth(readSource("Watchlist.java").contains("o.put(\"id\", it.doubtful() ? 0 : it.tmdbId > 0 ? it.tmdbId : it.matchId);"), "which saves it without that number");
        truth(ordered(cut(readSource("Streaming.java"), "static void classify(Context c, List<Nuvio.Item> list) {", "/** A recommendation from TMDB"),
                "external_source=imdb_id", "final boolean byName = o == null;", "if (byName) {", "cachedGet(c, base +", "it.matched(o.optLong(\"id\"), series);", "it.guessed = byName;"),
                "Continue watching: found by IMDb id is sure, found by name is a guess");
        truth(cut(src, "private void prefetchTrendLogo(int idx) {", "\n    }\n").contains("if (it.tmdbPath() == null || trendLogos.containsKey(key)) return;"), "the next title's logo isn't asked for either");
        equal("movie/5", bare.tmdbPath(), "a title with its own id, as before");
        String swap = cut(src, "private void handleProfileChange(boolean toastIfSwitched) {", "build(true);");
        truth(swap.contains("if (trendOwn) trend = new ArrayList<>();") && swap.contains("cwRead = false;") && swap.contains("spotList = null;") && swap.contains("spotOwn = false;"),
                "a profile switch never shows the last profile's own titles");
        truth(src.contains("if (!spot.isEmpty()) spotListRead(src, spot);") && count(src, "spotListRead(src, spot);") == 2,
                "the copy on the TV shows at once; an empty one waits for the add-on's answer");
        truth(src.contains("if (!SpotSource.isAddonList(src) || !src.equals(SpotSource.of(prefs))) return;"), "an answer for a list picked before isn't shown");
        String cwApply = cut(src, "private void applyNuvioResult(", "private View continueFocusTarget(");
        truth(ordered(cwApply, "cwRead = true;", "fillContinue();", "ownListChanged();", "syncTrendHero();"), "Continue watching's new titles reach the spotlight");
        truth(cut(src, "} else if (Watchlist.PREF_KEY.equals(key)) {", "} else if (U.P_DOCK_ORDER").contains("ownListChanged();"), "so do the Watchlist's");
        String shown = cut(src, "private void showTrendNow(int idx) {", "\n    }");
        truth(shown.contains("classicFull ? 0 : it.progress(),") && shown.contains("classicFull ? null : it.minutesKnown() ? it.leftLine() : it.percentLine()"),
                "a title you're watching shows how far you are, except over Classic's four rows");
        String fit = cut(src, "static final class FitHero extends LinearLayout {", "static final class Away {");
        truth(ordered(fit, "if (MeasureSpec.getMode(heightSpec) != MeasureSpec.EXACTLY) {", "super.onMeasure(widthSpec, MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));",
                "if (natural > 0 && getParent() instanceof View) {") && !src.contains("fitHero.fit"),
                "at every size and in both layouts: with a progress bar the text grows upwards, More info isn't squeezed and stays in its place");

        // Settings: one row, and the four that only shape Vesper's picks leave while your own list is up
        for (SettingsIndex.Def d : new SettingsIndex.Def[] {SettingsIndex.SPOT_TYPE, SettingsIndex.SPOT_RATING, SettingsIndex.SPOT_REFRESH, SettingsIndex.MIX_FY}) {
            equal(SettingsIndex.SPOT_SOURCE.id, d.parent, "Search settings takes you to Titles from while it's hidden: " + d.id);
            truth(d.needs().contains(SettingsIndex.SPOT_SOURCE.title()) && d.needs().contains(Tr.s(R.string.spot_source_picks)), "and says what to pick");
        }
        equal(null, SettingsIndex.SPOT_SPEED.parent, "Change title every works for every list");
        String settings = readSource("SettingsActivity.java");
        truth(settings.contains("int vis = SpotSource.own(this) ? View.GONE : View.VISIBLE;\n            for (View v : new View[] {type, rating, refresh, mix}) v.setVisibility(vis);"), "those four, no others");
        truth(SettingsActivity.isPersonalRow("spotlight.source") && Arrays.asList(Profiles.PERSONAL_STRINGS).contains(U.P_SPOT_SOURCE), "each profile has its own");
        equal("s", Backup.Policy.expectedType(U.P_SPOT_SOURCE), "and it goes along in a backup as text");
    }

    private static void v180GuidePathChecks() throws Exception {
        List<String> pages = new ArrayList<>();
        for (SettingsActivity.Cat c : SettingsActivity.categories(false)) pages.add(c.label);
        pages.add(SettingsActivity.profilesCategory().label);
        int seen = 0;
        for (String doc : new String[] {"README.md", "SETUP-WITH-CLAUDE.md", "docs/features.md", "docs/help-and-privacy.md"}) {
            String text = file(doc).replaceAll("(?m)^.*[Oo]n v1\\.3\\.3:.*$", ""); // how to update from 1.3.3: its own menu
            for (String old : new String[] {"Look & theme", "Layout & weather", "Apps & sources", "Device & storage"})
                truth(!text.contains(old), doc + " still names the old page " + old);
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\*\\*Settings \u2192 ([^\u2192*]+?)(?: \u2192|\\*\\*)").matcher(text);
            while (m.find()) {
                seen++;
                truth(pages.contains(m.group(1)), doc + " names a page Settings has: " + m.group(1));
            }
        }
        truth(seen > 30, "the paths are found (" + seen + ")");
    }

    private static void v180QuickMenuChecks(String home) throws Exception {
        String sleep = readSource("Sleep.java"), service = readSource("HomeButtonService.java"), rx = readSource("SleepReceiver.java"),
                settings = readSource("SettingsActivity.java");
        truth(Sleep.possible(true, false, false) && Sleep.possible(true, false, true), "the Home button service can turn any TV off");
        truth(Sleep.possible(false, true, false), "so can debugging");
        truth(!Sleep.possible(false, true, true), "but not on a Fire TV: its debugging doesn't answer the TV itself");
        truth(!Sleep.possible(false, false, false), "neither: no Turn off and no Sleep timer in the menu");

        String menu = cut(home, "private void openQuickMenu() {", "\n    }\n");
        truth(ordered(menu, "if (Sleep.possible(this)) {", "R.string.hm_quick_off", "acts.add(() -> Sleep.now(this, null));", "R.string.hm_sleep_timer",
                "acts.add(this::openSleepTimer);", "if (Apps.mayOpen(this, Settings.ACTION_WIFI_SETTINGS)) {", "R.string.hm_quick_wifi",
                "acts.add(() -> openSetting(Settings.ACTION_WIFI_SETTINGS));", "if (Apps.mayOpen(this, Settings.ACTION_SOUND_SETTINGS) && !U.isShield()) {", "R.string.hm_quick_sound",
                "acts.add(() -> openSetting(Settings.ACTION_SOUND_SETTINGS));", "if (HomeButtonService.hasRecents(this)) {", "R.string.hm_quick_recents",
                "acts.add(HomeButtonService::recents);", "SettingsIndex.shownTitle(SettingsIndex.SYSTEM,", "acts.add(() -> openSetting(Settings.ACTION_SETTINGS));"),
                "each row only where it works, the TV's own settings always and last");
        equal(count(menu, "opts.add("), count(menu, "acts.add("), "a job for every row");
        equal(1, count(home, "openQuickMenu();"), "only the gear opens it");

        truth(ordered(sleep, "if (AdbLocal.exec(c, \"input keyevent KEYCODE_SLEEP\", !HomeButtonService.canTurnOff()) != null) return;",
                "if (HomeButtonService.turnOff()) return;", "R.string.sl_cant", "if (done != null) done.run();"),
                "debugging first, as the timer always did; then the service; then a line that says what's needed");
        String exact = cut(sleep, "private static void exact(Context context,", "\n    }\n"), drop = cut(sleep, "private static void drop(Context c,", "\n    }\n");
        truth(ordered(exact, "drop(c, am, action);", "am.setExactAndAllowWhileIdle(clock, at, pending(c, action));", "} catch (SecurityException noExactAlarms) {",
                "am.setWindow(clock, at + 10_000L, 10 * 60_000L, pending(c, action));", "drop(c, am, action);",
                "c.sendBroadcast(new Intent(c, SleepReceiver.class).setAction(action));", "ON_TIME.put(action, onTime);", "am.setExact(clock, at, action, onTime, U.MAIN);"),
                "Android 12 and later: on time through a listener, an alarm asked for within ten minutes behind it (it was up to three quarters of the timer late)");
        truth(ordered(drop, "am.cancel(pending(c, action));", "ON_TIME.remove(action);", "if (onTime != null) am.cancel(onTime);")
                && cut(sleep, "static void cancel(Context c) {", "\n    }\n").contains("drop(c, am, NOW);\n        drop(c, am, WARN);"),
                "a timer that's changed or cancelled leaves no alarm of either kind behind");
        String adb = readSource("AdbLocal.java");
        truth(adb.contains("static String exec(Context c, String cmd) { return exec(c, cmd, true); }")
                && ordered(adb, "sentSig = true;", "} else if (!sentKey && ask) {\n                    state = \"waiting\";", "} else {\n                    state = \"denied\";\n                    return null;"),
                "Turn off asks for debugging on screen only where the service can't do it (seen in the emulator: the question came up instead)");
        truth(ordered(rx, "if (!Sleep.NOW.equals(action) || Sleep.early(at, now)) return;", "Sleep.done(c, at);", "final PendingResult pr = goAsync();", "Sleep.now(c, pr::finish);"),
                "the timer turns off the same way, and tells Android when it's done");
        truth(service.contains("return s != null && Build.VERSION.SDK_INT >= 28 && s.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);")
                && service.contains("static boolean canTurnOff() { return live != null && Build.VERSION.SDK_INT >= 28; }"), "Android 8's service can't: not offered, not tried");
        String recents = cut(service, "static boolean hasRecents(Context c) {", "\n    }\n");
        truth(ordered(recents, "if (live == null) return false;", "com.android.systemui.recents.tv.RecentsTvActivity", "return true;", "NameNotFoundException none", "return false;"),
                "Recent apps only where its screen is installed: Android TV 14's emulator has none, and the row did nothing");
        truth(service.contains("live = this;") && cut(service, "@Override public void onDestroy() {", "super.onDestroy();").contains("if (live == this) live = null;"),
                "switched off in Accessibility: the menu leaves its rows out");
        truth(settings.contains("Sleep.start(this, next);") && home.contains("Sleep.start(this, minutes[which]);")
                && home.contains("final int[] minutes = {30, 60, 90};") && settings.contains("int[] order = {0, 30, 60, 90, -1};"),
                "Settings and Home set the same timers");
        truth(Tr.en(R.string.a11y_desc).endsWith("it never reads the screen. It also opens recent apps or puts the TV to sleep when you choose it or set a timer in Vesper."),
                "Accessibility says what the service does, this too");
    }

    /** 1.8.0, GitHub #8: the TV off at a set time, once from the quick menu or every day with Bedtime. */
    /** A TV as a test stands it in for {@link HomeUnlock}: the ports it names, and what each answers. */
    private static final class PairTv implements HomeUnlock.Tv {
        final java.util.Map<Integer, Integer> pairing = new java.util.LinkedHashMap<>();
        final java.util.Map<Integer, Integer> opensAt = new java.util.LinkedHashMap<>(); // port: the try that works (0: never)
        final List<String> did = new ArrayList<>();
        int tries;
        @Override public List<Integer> ports(String type) {
            return new ArrayList<>((type.equals(HomeUnlock.PAIRING) ? pairing : opensAt).keySet());
        }
        @Override public int pair(int port) { did.add("pair " + port); return pairing.get(port); }
        @Override public boolean unlock(int port) {
            did.add("unlock " + port);
            if (++tries == opensAt.get(port)) { on = stuck; return true; }
            if (halfway) on = false;
            if (breaks) throw new IllegalStateException("interrupted");
            return false;
        }
        @Override public void debuggingOff(int port) { did.add("off " + port); on = stuck || !reachable; }
        @Override public boolean debugging() { return on; }
        /** Wireless debugging; {@code stuck}: won't go off; {@code reachable}: a last try gets through; {@code halfway}: the command ran, but the service isn't on. */
        boolean on = true, stuck, reachable, halfway, breaks;
        PairTv pairs(int port, int answer) { pairing.put(port, answer); return this; }
        PairTv connects(int port, int atTry) { opensAt.put(port, atTry); return this; }
    }

    private static byte[] hexBytes(String s) {
        byte[] b = new byte[s.length() / 2];
        for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
        return b;
    }

    private static String hexText(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(String.format("%02x", x));
        return s.toString();
    }

    /** 1.8.0: the Home button without a computer, with the six digits of the TV's Wireless debugging typed on the phone page. */
    private static void v180HomeUnlockChecks() throws Exception {
        truth(HomeUnlock.offered(33, false, false) && HomeUnlock.offered(36, false, false), "offered from Android 13 on, where Android blocks the switch");
        truth(!HomeUnlock.offered(32, false, false) && !HomeUnlock.offered(34, true, false) && !HomeUnlock.offered(34, false, true),
                "not where nothing is blocked, not on a Fire TV, not once the Home button works");
        equal("123456", HomeUnlock.digits(" 123 456"), "digits with a space");
        truth(HomeUnlock.digits("12345") == null && HomeUnlock.digits("1234567") == null && HomeUnlock.digits(null) == null
                && HomeUnlock.digits("12345a") == null, "only six digits count");

        // the order of things, with a port the TV still names but nobody listens on ("name" next to "name (2)")
        PairTv tv = new PairTv().pairs(1, AdbPair.UNREACHABLE).pairs(2, AdbPair.OK).connects(3, 0).connects(4, 2);
        equal(HomeUnlock.DONE, HomeUnlock.run(tv), "a leftover port in the way of both");
        equal("[pair 1, pair 2, unlock 3, unlock 4]", tv.did.toString(), "every port is tried, the pairing stops at the one that took the digits");
        tv = new PairTv().pairs(1, AdbPair.OK).connects(3, 3);
        equal(HomeUnlock.DONE, HomeUnlock.run(tv), "Android can drop a connection: again, three times at most");
        equal("[pair 1, unlock 3, unlock 3, unlock 3]", tv.did.toString(), "the third time");
        truth(!tv.on, "Wireless debugging is off again");
        tv = new PairTv().pairs(1, AdbPair.FAILED).pairs(2, AdbPair.OK).connects(3, 1);
        equal(HomeUnlock.DONE, HomeUnlock.run(tv), "another port that answers but doesn't pair isn't the end");
        equal("[pair 1, pair 2, unlock 3]", tv.did.toString(), "the real one gets its turn");
        tv = new PairTv().pairs(1, AdbPair.FAILED).connects(3, 1);
        equal(HomeUnlock.NOT_PAIRED, HomeUnlock.run(tv), "other digits, or a connection that broke: not paired, whatever the reason");
        truth(tv.on && tv.did.toString().equals("[pair 1]"), "you try again, so debugging stays on");
        equal(HomeUnlock.NO_SCREEN, HomeUnlock.run(new PairTv().connects(3, 1)), "no pairing to be found");
        equal(HomeUnlock.NO_SCREEN, HomeUnlock.run(new PairTv().pairs(1, AdbPair.UNREACHABLE)), "only a leftover port: not either");

        // paired, but it doesn't finish (Codex's second 1.8.0 review, F1): debugging goes off where Vesper can still reach it
        tv = new PairTv().pairs(1, AdbPair.OK).connects(3, 0);
        equal(HomeUnlock.FAILED, HomeUnlock.run(tv), "never reached: said so");
        equal("[pair 1, unlock 3, unlock 3, unlock 3, off 3]", tv.did.toString(), "no endless trying, and one last try to switch it off");
        truth(tv.on, "out of reach: it's still on, and Vesper sees that");
        tv = new PairTv().pairs(1, AdbPair.OK).connects(3, 0);
        tv.reachable = true;
        equal(HomeUnlock.FAILED, HomeUnlock.run(tv), "the command never came through");
        truth(!tv.on, "but debugging went off");
        tv = new PairTv().pairs(1, AdbPair.OK).connects(3, 0);
        tv.halfway = true;
        equal(HomeUnlock.FAILED, HomeUnlock.run(tv), "the command ran and the service still isn't on");
        equal("[pair 1, unlock 3]", tv.did.toString(), "debugging is off by then, so there's nothing left to ask");
        tv = new PairTv().pairs(1, AdbPair.OK).connects(3, 1);
        tv.stuck = true;
        equal(HomeUnlock.DONE, HomeUnlock.run(tv), "the Home button works");
        truth(tv.on && tv.did.toString().endsWith("off 3]"), "and debugging that won't go off is noticed");
        tv = new PairTv().pairs(1, AdbPair.OK).connects(3, 0);
        tv.breaks = tv.reachable = true;
        try {
            HomeUnlock.run(tv);
            truth(false, "cut off in the middle");
        } catch (IllegalStateException cut) {
            truth(!tv.on, "cut off in the middle (the page closed, say): debugging still goes off");
        }

        truth(ordered(cut(readSource("PhoneSetup.java"), "\"/developer-options\".equals(sub)", "\"/home-button\".equals(sub)"), "!HomeUnlock.offered(app)", "!onTv", "R.string.ps_home_away",
                "Apps.start("), "Android quietly refuses it from behind another app: the phone says so instead of 'Look at your TV' (Chromecast, 17 Dec)");
        truth(ordered(cut(readSource("PhoneSetup.java"), "private void handleHomeButton(", "\n    }\n"), "activeSockets.remove(sock);", "HomeUnlock.run(app, code);", "sendJson("),
                "Home coming up closes the page, but not the answer it still owes the phone");
        truth(cut(readSource("SettingsActivity.java"), "protected void onStart() {", "\n    }\n").contains("phoneSetup.onTv = true;")
                && cut(readSource("SettingsActivity.java"), "protected void onStop() {", "\n    }\n").contains("phoneSetup.onTv = false;"), "and knows it from Settings");

        String svc = "com.vesper.home/com.vesper.home.HomeButtonService";
        String cmd = HomeUnlock.command("com.vesper.home", "a.b/.C");
        truth(cmd.contains("appops set com.vesper.home ACCESS_RESTRICTED_SETTINGS allow; settings put secure enabled_accessibility_services 'a.b/.C:" + svc + "'"),
                "the block lifted first, then the switch on, the other services kept");
        truth(HomeUnlock.command("com.vesper.home", null).contains("enabled_accessibility_services '" + svc + "'"), "none on yet: only Vesper's");
        truth(cmd.startsWith("appops set ") && !cmd.contains("set-home-activity"),
                "the TV's default home app stays as it is: switching the service off is all it takes to go back (Codex, F2)");
        truth(cmd.endsWith("; settings put global adb_wifi_enabled 0"), "Wireless debugging off again, as the last thing: it ends this connection");
        truth(!cmd.contains("pm grant") && !cmd.contains("pm disable") && !cmd.contains("pm enable"), "and nothing the steps don't say");

        // SPAKE2: the same digits agree, others never. The fixed values: the code that paired with a Chromecast (2026-12-16),
        // and the same sums written separately in Python
        for (int i = 0; i < 12; i++) {
            byte[] right = ("12345" + i).getBytes("US-ASCII"), wrong = ("12346" + i).getBytes("US-ASCII");
            AdbPair.Spake2 c = new AdbPair.Spake2(true, right), t = new AdbPair.Spake2(false, right), x = new AdbPair.Spake2(false, wrong);
            truth(Arrays.equals(c.finish(t.message), t.finish(c.message)), "both ends get the same key with the same digits");
            truth(!Arrays.equals(c.finish(x.message), x.finish(c.message)), "and another one with other digits");
            truth(!Arrays.equals(c.message, new AdbPair.Spake2(true, right).message), "every exchange has its own secret");
        }
        byte[] r1 = new byte[64], r2 = new byte[64];
        for (int i = 0; i < 64; i++) { r1[i] = (byte) (i + 1); r2[i] = (byte) (200 - i); }
        AdbPair.Spake2 c = new AdbPair.Spake2(true, "123456".getBytes("US-ASCII"), r1), t = new AdbPair.Spake2(false, "123456".getBytes("US-ASCII"), r2);
        equal("950ec4a2329addab36f0254719a24be86919b1cf68df68d910a3ea590ff599d4", hexText(c.message), "what Vesper sends, with fixed randomness");
        equal("dc5bebcca60c23803087b11990c6fd6ab195d740a473924f318f62a2a88e6349", hexText(t.message), "what a TV sends, with fixed randomness");
        equal("bdf3a5f01ed341470736f480e4177f44275a3f7ee7b90b1adc4a42a013f26238c9ffcd873db2895698fbcc5930d77db28ce1db725531031adf2d61c9fb40a13c", hexText(c.finish(t.message)), "the key they get");
        boolean refused = false;
        try { c.finish(hexBytes("0200000000000000000000000000000000000000000000000000000000000000")); } catch (Exception notAPoint) { refused = true; }
        truth(refused, "32 bytes that aren't on the curve are refused");

        java.security.KeyPairGenerator g = java.security.KeyPairGenerator.getInstance("RSA");
        g.initialize(2048);
        java.security.KeyPair k = g.generateKeyPair();
        java.security.cert.X509Certificate cert = AdbPair.certificate(k);
        cert.verify(k.getPublic());
        cert.checkValidity();
        equal("CN=Adb,O=Android,C=US", cert.getSubjectX500Principal().getName(), "adb's own name in the certificate");

        // the phone page
        String card = PhoneSetup.homeCard("Debugging <WLAN>", "Aktiviert", "Koppeln & mehr", "Entwickleroptionen", false);
        truth(card.contains("<b>Debugging &lt;WLAN&gt;</b>") && card.contains("<b>Aktiviert</b>") && card.contains("<b>Koppeln &amp; mehr</b>"),
                "the TV's own names for its rows, made safe");
        truth(card.contains("First turn on the setting <b>Entwickleroptionen</b>, if it&#39;s off.") && card.contains("isn&#39;t on Wi-Fi"),
                "developer options off, or no Wi-Fi: said");
        String plain = PhoneSetup.homeCard("Wireless debugging", "Enabled", "Pair device with pairing code", null, true);
        truth(!plain.contains("First turn on") && !plain.contains("on Wi-Fi"), "and not where there's no need");
        equal(4, count(plain, "<li>"), "four steps, so step 3 is the one with the digits");
        truth(plain.indexOf("<b>Pair device with pairing code</b>") > plain.indexOf("<b>Wireless debugging</b>")
                && plain.contains("Right below that, choose <b>Pair device with pairing code</b>"), "the row right below, said so");
        String fresh = PhoneSetup.page("t0k", "", "", "", "", false, false, "", "", plain);
        String set = PhoneSetup.page("t0k", "x", "", "", "", false, false, "", "", plain);
        truth(fresh.indexOf("id=homecard") > fresh.indexOf("id=savebtn") && set.indexOf("id=homecard") < set.indexOf("id=tmdb"),
                "a new TV gets the TMDB key first, one that has it the Home button");
        equal("1 1", count(fresh, "id=homecard") + " " + count(set, "id=homecard"), "once");
        truth(!PhoneSetup.page("t0k", "x", "", "", "", false, false, "", "", "").contains("id=homecard"), "no card where it isn't offered");
        String setup = file("launcher/src/com/vesper/home/PhoneSetup.java"), unlock = file("launcher/src/com/vesper/home/HomeUnlock.java"),
                settings = file("launcher/src/com/vesper/home/SettingsActivity.java");
        truth(setup.contains("\"POST\".equals(method) && \"/home-button\".equals(sub)") && setup.contains("\"POST\".equals(method) && \"/developer-options\".equals(sub)"),
                "both change something on the TV, so never with a plain link");
        equal(2, count(setup, "!HomeUnlock.offered(app)"), "and only where the card is offered");
        truth(ordered(cut(setup, "private void handleHomeButton(", "private void handleConfig("),
                "code == null ? Tr.s(R.string.ps_home_digits)", "r == HomeUnlock.DONE", "HomeUnlock.leftOn(app)", "r == HomeUnlock.FAILED", "R.string.ps_home_failed", "HomeUnlock.leftOn(app)",
                "r == HomeUnlock.NO_SCREEN ? Tr.s(R.string.ps_home_none) : Tr.s(R.string.ps_home_wrong)"),
                "the phone says which part didn't finish, and that Wireless debugging is still on when it is");
        truth(setup.contains("homeSay('\\u2713 '+T.homeDone+(d.note?' '+d.note:''))"), "also when the rest worked");
        truth(ordered(cut(settings, "private void closePhoneSetup() {", "savedSomething && !isFinishing()"), "phoneSetup.leftOn();", "phoneSetup.stop();", "say(leftOn, Toast.LENGTH_LONG);"),
                "and the TV says so when the page closes halfway");
        truth(unlock.contains("command(c.getPackageName(), services(c)), false);\n                    return serviceOn(c);"), "done only when Android has the service on");
        truth(!unlock.contains("openFileOutput") && !unlock.contains("new File("), "its key is never saved");
        String guided = cut(settings, "private void openGuidedAccessibility() {", "private void openAccessibility() {");
        equal(2, count(settings, "openAccessibility();"), "Android's own page only from that guide, so never on a Fire TV");
        truth(unlock.contains("Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK"), "step 1 opens developer options from the top, not an old digits screen");
        truth(ordered(cut(settings, "private void confirmRun(String title, String message, final Cmd cmdSupplier, final On verified, final Runnable onDone,\n", "static boolean isFireTv("),
                "if (why == ADB_ALLOW) {", "} else if (why == ADB_FIRE_TV) {", "} else if (instead != null) {", "instead.run();", "} else {", "networkDebuggingHelp("),
                "no debugging: the other way where there is one, after Android's own question and a Fire TV's answer");
        String toggle = cut(settings, "private void toggleAdbHomeScreen() {", "private void buildBackupUpdates() {");
        truth(toggle.contains("HomeUnlock.offered(Build.VERSION.SDK_INT, fireTv(), vesperA11yOn()) ? this::openGuidedAccessibility : null);")
                && toggle.contains("fireTv() || Build.VERSION.SDK_INT < 33 ? null : () -> glassMenu.confirm(Tr.s(R.string.home_go_back_title),"),
                "Android 13+: making Vesper Home leads to the phone, going back to Accessibility, neither to a computer");
        truth(guided.contains("HomeUnlock.offered(Build.VERSION.SDK_INT, false, vesperA11yOn())") && guided.contains("showPhoneSetup(Tr.s(R.string.phone_sub_home))"),
                "the TV's Home button step leads to the phone");
    }

    private static void v180BedtimeChecks() throws Exception {
        java.util.TimeZone bru = java.util.TimeZone.getTimeZone("Europe/Brussels"), utc = java.util.TimeZone.getTimeZone("UTC");
        long min = 60_000L, hour = 60 * min, day = 24 * hour;
        long eve = when(bru, 2026, 12, 16, 20, 0);

        // once: half hours on the TV's clock
        long[] at = Sleep.halfHours(eve + 7 * min, 24, bru);
        equal(24, at.length, "twelve hours ahead");
        equal(eve + 30 * min, at[0], "20:07: first 20:30");
        equal(eve + 12 * hour, at[23], "to 8:00 the next morning");
        equal(eve + hour, Sleep.halfHours(eve + 26 * min, 1, bru)[0], "20:26: 20:30 is only minutes away, so 21:00");
        equal(eve + 30 * min, Sleep.halfHours(eve + 25 * min, 1, bru)[0], "20:25: 20:30 still can");
        equal(eve + 30 * min, Sleep.halfHours(eve, 1, bru)[0], "20:00 on the dot: 20:30");
        java.util.TimeZone nepal = java.util.TimeZone.getTimeZone("Asia/Kathmandu");
        equal(when(nepal, 2026, 12, 16, 20, 30), Sleep.halfHours(when(nepal, 2026, 12, 16, 20, 10), 1, nepal)[0], "a clock 45 minutes off the others: its own half hours");

        // every day
        int half11 = 23 * 60 + 30;
        long bed = when(bru, 2026, 12, 16, 23, 30);
        equal(bed, Sleep.next(eve, half11, 0, bru), "tonight");
        equal(when(bru, 2026, 12, 17, 23, 30), Sleep.next(bed, half11, 0, bru), "at 23:30 itself: tomorrow, never twice");
        equal(when(bru, 2026, 12, 17, 23, 30), Sleep.next(eve, half11, bed, bru), "tonight's is cancelled, or been: tomorrow");
        equal(when(bru, 2026, 12, 17, 23, 30), Sleep.next(eve, half11, bed + 15 * min, bru), "also with time added");
        equal(when(bru, 2026, 12, 17, 0, 30), Sleep.next(eve, 30, 0, bru), "half past midnight comes after tonight's midnight");
        equal(bed, Sleep.next(eve, half11, eve + 400 * day, bru), "a note from when the clock was wrong doesn't keep it off for a year");
        equal(when(bru, 2026, 10, 25, 23, 30), Sleep.next(when(bru, 2026, 10, 24, 23, 30), half11, 0, bru), "25 hours later when the clock goes back");
        equal(25 * hour, when(bru, 2026, 10, 25, 23, 30) - when(bru, 2026, 10, 24, 23, 30), "(that night is an hour longer)");
        int half2 = 2 * 60 + 30;
        long noHalf2 = Sleep.next(when(bru, 2027, 3, 27, 20, 0), half2, 0, bru);
        equal(when(bru, 2027, 3, 28, 3, 30), noHalf2, "no 2:30 the night the clock goes forward: 3:30");
        equal(when(bru, 2027, 3, 29, 2, 30), Sleep.next(when(bru, 2027, 3, 27, 20, 0), half2, noHalf2, bru), "and 2:30 again the night after");
        for (int m = 0; m < 24 * 60; m += 30) for (long now = eve; now < eve + 2 * day; now += 97 * min) {
            long n = Sleep.next(now, m, 0, utc);
            truth(n > now && n <= now + day && n / min % (24 * 60) == m, "the first " + m + " after " + now);
        }

        // cancelling: the coming hour is free, and so is tonight when it was Bedtime's own timer
        equal(bed + 75 * min, Sleep.skipUntil(bed - 10 * min, bed + 75 * min, Sleep.MODE_BEDTIME), "Bedtime with time added, cancelled: not again before that");
        equal(bed + 30 * min, Sleep.skipUntil(bed - 30 * min, bed, Sleep.MODE_BEDTIME), "Bedtime cancelled: the hour from now");
        equal(eve + hour, Sleep.skipUntil(eve, eve + 11 * hour, 1), "a timer for tomorrow morning, cancelled: Bedtime tonight still comes");
        equal(bed, Sleep.next(eve, half11, Sleep.skipUntil(eve, eve + 11 * hour, 1), bru), "tonight then");

        // when a timer gets its turn
        truth(Sleep.due(bed, bed, true) && Sleep.due(bed, bed + 12 * min, true), "on time, or as late as Android 12 can be: off");
        truth(!Sleep.due(bed, bed + 8 * hour, true), "hours late (the TV slept through it, or its clock was wrong): not off in your face");
        truth(!Sleep.due(bed, bed, false), "off already: nothing to do, and no line about debugging");
        // 1.8.1 (Codex's review): a timer runs until its alarm came, also just after its time (Android 12 and 13)
        truth(Sleep.pending(bed, bed - hour) && Sleep.pending(bed, bed) && Sleep.pending(bed, bed + 12 * min), "before its time, at it, and while its alarm can still come");
        truth(!Sleep.pending(bed, bed + Sleep.LATE_MS) && !Sleep.pending(0, bed), "not once it would do nothing, nor without a timer");
        for (long late = 0; late < 2 * Sleep.LATE_MS; late += 61_000L) {
            equal(Sleep.due(bed, bed + late, true), Sleep.pending(bed, bed + late), "runs exactly as long as it would still turn off, " + late / 1000 + " s late");
        }

        // a signal before its time is an older timer's (sleep_timer_probe.py runs whole evenings)
        truth(Sleep.early(bed, bed - 30 * min) && Sleep.early(bed, bed - 6_000), "the timer it belonged to was changed");
        truth(!Sleep.early(bed, bed) && !Sleep.early(bed, bed - 1_000) && !Sleep.early(bed, bed + min), "on time, or late");
        String mf = file("launcher/AndroidManifest.xml");
        String rxTag = cut(mf, "android:name=\".SleepReceiver\"", "</receiver>");
        truth(rxTag.contains("android:exported=\"false\"") && rxTag.contains("android.intent.action.TIME_SET") && rxTag.contains("android.intent.action.TIMEZONE_CHANGED"),
                "Bedtime hears the clock change, also behind another app; no other app can call it");
        truth(ordered(cut(readSource("Backup.java"), "private static int restoreLocked(", "private static void putTypedValue("), "hed.commit();", "aed.commit();", "Sleep.arm(c);", "return"),
                "a Bedtime from a backup counts at once, when all is written");

        // OK on the timer at the bottom of Settings
        int step = 0;
        StringBuilder steps = new StringBuilder();
        for (int i = 0; i < 5; i++) steps.append(step = SettingsActivity.nextSleep(step, true)).append(' ');
        equal("30 60 90 -1 0 ", steps.toString(), "with a film in Continue watching");
        equal(0, SettingsActivity.nextSleep(90, false), "without one: Off after 90 minutes");
        equal(0, SettingsActivity.nextSleep(Sleep.MODE_BEDTIME, true), "Bedtime's timer: Off, not 30 minutes");
        equal(0, SettingsActivity.nextSleep(1, true), "a set time: Off too");
        truth(ordered(cut(readSource("SettingsActivity.java"), "private View buildRailSleepButton() {", "\n    }\n"), "V.text(this, SettingsIndex.SLEEP.title()", "V.ellipsize(lab);", "row.addView(lab"),
                "a long name stays on one line beside the time");

        String sleep = readSource("Sleep.java"), rx = readSource("SleepReceiver.java"), home = readSource("HomeActivity.java"),
                settings = readSource("SettingsActivity.java"), service = readSource("HomeButtonService.java");
        String arm = cut(sleep, "static void arm(Context c) {", "\n    }\n");
        truth(ordered(arm, "if (minute < 0 || active(c)) return;", "next(now, minute, U.prefs(c).getLong(P_SKIP, 0), TimeZone.getDefault());", "if (at - now <= LEAD_MS) {",
                "set(c, MODE_BEDTIME, at,", "return;", "am.setWindow(AlarmManager.RTC, at - LEAD_MS, 10 * 60_000L, pending(c, BEDTIME));"),
                "a timer of your own first; the hour before, the timer; earlier, a look then that wakes nothing");
        truth(ordered(rx, "if (Sleep.BEDTIME.equals(action)) {", "Sleep.arm(c);", "return;", "if (!Sleep.NOW.equals(action) || Sleep.early(at, now)) return;",
                "boolean due = Sleep.due(at, now, Sleep.screenOn(c));", "Sleep.done(c, at);", "if (!due) return;", "goAsync();"),
                "over, with the next night ready, before it turns off");
        truth(ordered(cut(sleep, "static void done(Context c, long until) {", "\n    }\n"), "putLong(P_SKIP, until)", "cancel(c);", "arm(c);"), "noted first, then tomorrow's");
        truth(sleep.contains("static boolean active(Context c) { return pending(at(c), System.currentTimeMillis()); }")
                && cut(home, "private void updateSleepChip() {", "\n    }\n").contains("boolean on = Sleep.active(this);"),
                "the menus, Bedtime and the moon all go by the one rule: running until its alarm came (1.8.1)");
        truth(rx.contains("if (Sleep.early(at - 60_000L, now) || now >= at) return;"), "no \"one minute\" after the time itself (1.8.1)");
        truth(ordered(cut(sleep, "static void setBedtime(Context c, int minute) {", "\n    }\n"), "mode(c) == MODE_BEDTIME", "putInt(P_BEDTIME, minute).remove(P_SKIP)",
                "if (its) cancel(c);", "arm(c);"), "another time, or off: tonight's timer follows, your own stays");
        truth(cut(home, "@Override protected void onStart() {", "\n    }\n").contains("Sleep.arm(this);")
                && cut(service, "@Override protected void onServiceConnected() {", "\n    }\n").contains("Sleep.arm(this);"),
                "after a restart: Home, or the Home button service where Vesper isn't the home app");
        equal(0, count(home, "Sleep.cancel(") + count(settings, "Sleep.cancel("), "cancelled by hand, Bedtime knows");
        equal(1, count(home, "Sleep.stop(this);"), "in Home's timer menu");
        equal(1, count(settings, "Sleep.stop(this);"), "and at the bottom of Settings");
        truth(ordered(cut(home, "private void openSleepTimer() {", "\n    }\n"), "R.string.hm_sleep_at", "if (which == minutes.length) {", "pickSleepTime();", "return;",
                "Sleep.start(this, minutes[which]);"), "the last row asks for a time");
        truth(ordered(cut(settings, "private void pickBedtime() {", "\n    }\n"), "i == 0 ? -1 : (18 * 60 + (i - 1) * 30) % (24 * 60)", "Sleep.setBedtime(this, at[which]);",
                "!Sleep.possible(this)) say(Tr.s(R.string.sl_cant)"), "Off, then from six in the evening; it says so when this TV can't be turned off yet");
        truth(ordered(cut(settings, "private void nextSleep() {", "\n    }\n"), "Sleep.start(this, next);", "if (next == 30 && !Sleep.possible(this)) say(Tr.s(R.string.sl_cant)"),
                "the timer in Settings says so too, at its first step");

        // this TV's own setting: in a backup; tonight's note isn't
        truth(Backup.Policy.shouldExportSharedKey(Sleep.P_BEDTIME, false) && Backup.Policy.shouldRestoreKey(Sleep.P_BEDTIME), "Bedtime goes along in a backup");
        equal("i", Backup.Policy.expectedType(Sleep.P_BEDTIME), "as a number only");
        truth(!Backup.Policy.shouldExportSharedKey(Sleep.P_SKIP, true), "tonight's note doesn't");
        equal("l", Backup.Policy.expectedType(Sleep.P_SKIP), "and has its type");
        truth(!SettingsActivity.isPersonalRow(SettingsIndex.BEDTIME.id), "one for the whole TV, not for each profile");
    }

    private static long when(java.util.TimeZone tz, int y, int mo, int d, int h, int mi) {
        java.util.Calendar k = java.util.Calendar.getInstance(tz);
        k.clear();
        k.set(y, mo - 1, d, h, mi, 0);
        return k.getTimeInMillis();
    }

    private static void v180OrderChecks() throws Exception {
        final int l = android.view.KeyEvent.KEYCODE_DPAD_LEFT, r = android.view.KeyEvent.KEYCODE_DPAD_RIGHT,
                u = android.view.KeyEvent.KEYCODE_DPAD_UP, d = android.view.KeyEvent.KEYCODE_DPAD_DOWN;
        // twelve apps, five across: 0-4, 5-9, 10-11
        equal(0, AllAppsActivity.moveTo(l, 0, 5, 12), "Left on the first place: stays");
        equal(4, AllAppsActivity.moveTo(l, 5, 5, 12), "Left at the start of a row: the end of the row above");
        equal(5, AllAppsActivity.moveTo(r, 4, 5, 12), "Right at the end of a row: the start of the next");
        equal(11, AllAppsActivity.moveTo(r, 11, 5, 12), "Right on the last place: stays");
        equal(3, AllAppsActivity.moveTo(u, 3, 5, 12), "Up in the top row: stays in its group");
        equal(3, AllAppsActivity.moveTo(u, 8, 5, 12), "Up keeps the column");
        equal(6, AllAppsActivity.moveTo(d, 1, 5, 12), "Down keeps the column");
        equal(11, AllAppsActivity.moveTo(d, 8, 5, 12), "Down to a shorter last row: its last place");
        equal(10, AllAppsActivity.moveTo(d, 10, 5, 12), "Down in the last row: stays in its group");
        equal(9, AllAppsActivity.moveTo(d, 9, 5, 10), "a full last row is the last one");
        equal(1, AllAppsActivity.moveTo(d, 1, 5, 2), "a single row: nowhere to go down");
        equal(7, AllAppsActivity.moveTo(android.view.KeyEvent.KEYCODE_DPAD_CENTER, 7, 5, 12), "any other key moves nothing");
        for (int per = 4; per <= 6; per++) for (int size = 1; size <= 14; size++) for (int at = 0; at < size; at++) for (int k : new int[] {l, r, u, d}) {
            int to = AllAppsActivity.moveTo(k, at, per, size);
            if (to < 0 || to >= size) truth(false, "always a place in the group: " + at + " of " + size);
        }

        String w = Apps.WATCH, t = Apps.TOOLS;
        List<Apps.App> all = Arrays.asList(app180("a", w), app180("com.analiti.fastest.android", t), app180("b", w), app180("c", w), app180("files", t),
                app180("com.android.vending", t), app180("z", w));
        equal("a b c z", group180(all, w, ""), "never changed: A-Z, as before");
        equal("com.android.vending com.analiti.fastest.android files", group180(all, t, ""), "Tools as before: the Play Store and Analiti first");
        equal("c a b z", group180(all, w, "c,a,b"), "your order, and an app installed later comes last");
        equal("com.android.vending com.analiti.fastest.android files", group180(all, t, "c,a,b"), "a group you didn't change stays as it was");
        equal("files com.android.vending com.analiti.fastest.android", group180(all, t, "files,com.android.vending,com.analiti.fastest.android"), "in Tools your order goes first");
        equal("b a c z", group180(all, w, "gone,b"), "an app that's gone leaves no hole");

        equal(Arrays.asList("b", "a"), Apps.reordered(new ArrayList<>(), Arrays.asList("b", "a")), "the first change: the whole group is noted");
        equal(Arrays.asList("b", "t1", "a", "t2"), Apps.reordered(Arrays.asList("a", "t1", "b", "t2"), Arrays.asList("b", "a")), "another group's apps keep their places");
        equal(Arrays.asList("b", "hidden", "a", "new"), Apps.reordered(Arrays.asList("a", "hidden", "b"), Arrays.asList("b", "a", "new")),
                "a hidden app is back where it was once shown again; a new one is added");
        List<String> o = Arrays.asList("x", "a", "y", "b", "c");
        for (List<String> g : Arrays.asList(Arrays.asList("c", "b", "a"), Arrays.asList("b", "n", "c", "a"), Arrays.asList("a", "b", "c"))) {
            List<String> kept = new ArrayList<>(Apps.reordered(o, g));
            truth(kept.contains("x") && kept.contains("y"), "nothing is lost");
            kept.retainAll(g);
            equal(g, kept, "and the group reads back as it was put");
        }
        equal(Arrays.asList("b", "a"), savedOrder180(" b,,a ,b"), "read tolerantly, each app once");
        equal(new ArrayList<String>(), savedOrder180(null), "nothing saved: no order");

        String all180 = readSource("AllAppsActivity.java");
        truth(ordered(cut(all180, "private boolean moveKey(", "private void follow("), "int to = moveTo(code, at, group.per, group.tiles.size());",
                "if (ev.getAction() != KeyEvent.ACTION_DOWN || to == at) return true;", "group.move(at, to, !prefs.getBoolean(U.P_REDUCED_MOTION, false));",
                "prefs.edit().putString(U.P_APPS_ORDER, TextUtils.join(\",\", Apps.reordered(Apps.order(prefs), pkgs))).apply();", "follow(group, to);"),
                "each step is shown, saved and followed; the arrows never leave the tile, at the ends either; no sliding with Reduced motion");
        truth(ordered(cut(all180, "@Override public void onBackPressed() {", "private void build("), "if (movingTile != null) {", "endTileMove();", "return;", "super.onBackPressed();"),
                "Back drops the app and stays in All apps");
        truth(all180.contains("if (v == movingTile) endTileMove();\n            else Apps.launch(this, a);"), "OK drops it, and doesn't open it");
        truth(all180.contains("if (!has && v == movingTile) endTileMove();"), "a move never outlives the focus");
        truth(ordered(all180, "if (which >= 1 && which <= 4) {", "if (order.remove(a.pkg)) e.putString(U.P_APPS_ORDER,", "e.apply();"), "moved to another group: last there, or A-Z");
        truth(all180.contains("return movingPkg != null || movingTile != null;"), "an app change waits for either kind of move");
    }

    /** {@link Apps#order} of a saved value ({@code null}: never saved). */
    private static List<String> savedOrder180(final String saved) {
        return Apps.order((android.content.SharedPreferences) java.lang.reflect.Proxy.newProxyInstance(RefreshRegression.class.getClassLoader(),
                new Class<?>[] {android.content.SharedPreferences.class}, (p, m, a) -> {
                    if (!"getString".equals(m.getName()) || !U.P_APPS_ORDER.equals(a[0])) throw new AssertionError("reads only its own setting: " + m);
                    return saved == null ? a[1] : saved;
                }));
    }

    /** 1.8.0, Finish: Frost is what it was, Crystal's edges fit the shape, and white text stays readable on all three. */
    private static void v180FinishChecks(String home) throws Exception {
        String finish = readSource("Finish.java"), v = readSource("V.java"), glass = readSource("Glass.java"), settings = readSource("SettingsActivity.java");
        equal(Finish.FROST, Finish.kind, "Frost until someone chooses");
        for (int k : new int[] {0, 1, 2}) equal(k, Finish.of(k), "a finish on offer");
        for (int odd : new int[] {-1, 3, 99, Integer.MAX_VALUE, Integer.MIN_VALUE}) equal(Finish.FROST, Finish.of(odd), "one this version doesn't know is Frost: " + odd);
        equal("[Frost, Crystal, Basalt]", java.util.Arrays.toString(Finish.NAMES), "in the order of their numbers");

        // Frost: every surface comes back as it was handed in, and V.shape makes what it always made
        String helpers = cut(finish, "/** Right on Home's picture", "/** How strongly a card's own picture shows");
        equal(6, count(helpers, "static Drawable "), "the kinds of surface");
        equal(6, count(helpers, "kind == FROST ? frost : ") + count(helpers, "if (kind == FROST) return frost;"), "each hands Frost's own drawing back");
        equal(7, count(helpers, "return "), "and nothing else on the way");
        truth(ordered(v, "if (Finish.kind != Finish.FROST && Finish.isFilm(fill, radiusDp)) {", "} else {", "g = new GradientDrawable();", "g.setColor(fill);"), "shapes too");
        equal(0.24f, Finish.art(0.24f), "a card's picture as strong as before");
        truth(finish.contains("int[] c = frost;") && finish.contains("return new GradientDrawable(o, c);"), "under the same veil");
        for (int c : new int[] {0x14FFFFFF, 0x66FFFFFF, 0xFFFFFFFF, 0xFFE8634A, 0}) equal(c, Finish.edge(Finish.FROST, c), "and every line as drawn");

        // Which shapes take part: pale see-through fills on rows, chips and cards; never a strong colour, a dark fill or a small corner
        for (int c : new int[] {0x0DFFFFFF, 0x14FFFFFF, 0x1CFFFFFF, 0x28FFFFFF}) truth(Finish.isFilm(c, 14) && Finish.isFilm(c, 99), "a row or a chip");
        for (int c : new int[] {0, 0x00FFFFFF, 0x08FFFFFF, 0x40FFFFFF, 0xCCFFFFFF, 0xFFFFFFFF, 0x1C0A0E16, 0x28E8634A}) truth(!Finish.isFilm(c, 14), "not " + Integer.toHexString(c));
        truth(!Finish.isFilm(0x14FFFFFF, 6), "nor a small label");
        for (int k : new int[] {Finish.CRYSTAL, Finish.BASALT}) for (int c : new int[] {0xFFFFFFFF, 0xCCFFFFFF, 0xFFE8634A, 0x66E8634A, 0}) {
            equal(c, Finish.edge(k, c), "the focus ring and coloured lines stay in every finish: " + Integer.toHexString(c));
        }
        for (int a = 1; a <= 0x66; a++) {
            int c = a << 24 | 0xFFFFFF;
            truth(Finish.edge(Finish.CRYSTAL, c) >>> 24 >= a && Finish.edge(Finish.CRYSTAL, c) >>> 24 <= 0x8C, "Crystal's hairlines shine, and never as bright as the focus ring");
            truth(Finish.edge(Finish.BASALT, c) >>> 24 <= a, "Basalt's are quieter");
        }

        // White text on each: at least 4.5 to 1
        for (int a = 0x0D; a <= 0x29; a++) for (int c : Finish.basaltFilm(a << 24 | 0xFFFFFF)) {
            equal(255, c >>> 24, "nothing shines through stone");
            truth((c & 255) <= 64 && Math.abs((c & 255) - (c >> 16 & 255)) <= 4, "dark, and nearly grey");
        }
        float before = 0;
        for (int i = 0; i <= 100; i++) {
            float light = i / 100f, t = Finish.tint(light);
            truth(t >= before && t >= 0.05f && t <= 0.85f, "Crystal darkens more the brighter the picture is: " + light);
            before = t;
            double shown = light * (1 - t) + 0.055 * t + 0.07, lin = Math.pow((shown + 0.055) / 1.055, 2.4);
            truth(1.05 / (lin + 0.05) >= 4.5, "white text on Crystal over light " + light + ": " + 1.05 / (lin + 0.05));
        }

        // The bent edge and the shadow: rings that keep the same distance all the way round, whatever the shape
        float[] xy = new float[Finish.N * 2];
        for (float[] s : new float[][] {{56, 56, 28}, {234, 56, 28}, {178, 52, 26}, {1210, 116, 40}, {1648, 996, 44}, {410, 110, 28}, {60, 60, 4}, {20, 14, 7}}) {
            float most = Math.min(s[0], s[1]) / 2f;
            for (float in : new float[] {-18, -4, -1, 0, 0.5f, 3, 9, 13, 26, 40}) {
                if (in > most) continue;
                Finish.ring(s[0], s[1], s[2], in, xy, 0);
                for (int i = 0; i < Finish.N; i++) {
                    float d = Finish.distance(xy[2 * i], xy[2 * i + 1], s[0], s[1], s[2]);
                    truth(Math.abs(d + in) < 0.02f, s[0] + " x " + s[1] + ": a point " + in + " inside the edge, not " + -d);
                }
            }
        }
        for (int rings : new int[] {2, 6, 8}) {
            short[] t = Finish.triangles(rings);
            equal((rings - 1) * Finish.N * 6, t.length, "two triangles between every four points");
            for (short p : t) truth(p >= 0 && p < rings * Finish.N, "of points that exist");
        }

        // Home's shading, as Crystal's edges and its darkening see it
        float[] one = new float[4];
        Finish.shadeAt(null, 10, 10, 1920, 1080, one);
        equal("[0.0, 0.0, 0.0, 0.0]", java.util.Arrays.toString(one), "none yet: the bare picture");
        int[] shade = new int[Finish.SW * Finish.SH];
        java.util.Arrays.fill(shade, 0x80204060);
        for (float[] p : new float[][] {{0, 0}, {1919, 1079}, {960, 540}, {-50, 2000}, {5000, -9}}) {
            Finish.shadeAt(shade, p[0], p[1], 1920, 1080, one);
            truth(Math.abs(one[0] - 128 / 255f) < 0.001 && Math.abs(one[1] - 16) < 0.2 && Math.abs(one[2] - 32) < 0.3 && Math.abs(one[3] - 48) < 0.4,
                    "an even haze is the same everywhere, and just past the edge of the screen: " + java.util.Arrays.toString(one));
        }
        for (int i = 0; i < shade.length; i++) shade[i] = i % Finish.SW < Finish.SW / 2 ? 0 : 0xFF000000;
        Finish.shadeAt(shade, 100, 500, 1920, 1080, one);
        equal(0f, one[0], "clear on the left");
        Finish.shadeAt(shade, 1800, 500, 1920, 1080, one);
        equal(1f, one[0], "dark on the right");
        Finish.shadeAt(shade, 960, 500, 1920, 1080, one);
        truth(one[0] > 0.4f && one[0] < 0.6f, "and half in between");
        equal(0, Finish.glow(0, 0, 0), "no haze adds nothing");
        for (float[] c : new float[][] {{10, 200, 90}, {255, 255, 255}, {3, 1, 2}}) {
            int g = Finish.glow(c[0], c[1], c[2]);
            for (int i = 0; i < 3; i++) truth(Math.abs((g >> (16 - 8 * i) & 255) * (g >>> 24) / 255f - c[i]) <= 1.1f, "the haze adds its own colour, no more");
        }

        // Basalt's grain: faint, as much lighter as darker, and no seam where the tile repeats
        int[] grain = Finish.grainPixels();
        double sum = 0, seam = 0, inside = 0;
        int n = Finish.GRAIN;
        for (int i = 0; i < grain.length; i++) {
            sum += grainLight(grain[i]);
            truth(Math.abs(grainLight(grain[i])) <= 8, "faint");
        }
        truth(Math.abs(sum / grain.length) < 1, "the stone keeps its own shade: " + sum / grain.length);
        for (int y = 0; y < n; y++) {
            seam += Math.abs(grainLight(grain[y * n]) - grainLight(grain[y * n + n - 1]));
            inside += Math.abs(grainLight(grain[y * n + 100]) - grainLight(grain[y * n + 99]));
        }
        truth(seam < inside * 1.4, "no seam: " + seam + " against " + inside);

        // The setting: per profile, in the backup, seen by every screen at once
        truth(java.util.Arrays.asList(Profiles.PERSONAL_INTS).contains(Finish.P_KIND), "each profile has its own");
        truth(SettingsActivity.isPersonalRow(SettingsIndex.FINISH.id), "and the row says whose it is");
        equal("look", SettingsIndex.FINISH.cat, "on Look & feel");
        String look = cut(settings, "private void buildLook() {", "// Atmosphere 4x2 pill grid");
        truth(ordered(look, "sectionWithValue(several ? dot(SettingsIndex.FINISH.title(), me.name)", "LinearLayout finRow = U.row(this);",
                        "paintPill(pill, Finish.of(prefs.getInt(Finish.P_KIND, Finish.FROST)) == kind)", "Tr.s(R.string.sec_theme)", "themeTiles[idx] = tile;"),
                "Finish first on Look & feel: a heading and three pills like the themes' (as one plain row between the grids it was hard to find)");
        truth(look.contains("themeTiles[finUp[gridCol[0]] == at ? gridCol[0] : finDown[at]].requestFocus();")
                && look.contains("else { gridCol[0] = col; finPills[finUp[col]].requestFocus(); }")
                && look.contains("final int[] finUp = {0, 1, 1, 2};") && look.contains("final int[] finDown = {0, 1, 3};"),
                "Down from a Finish pill to the theme below it, Up from the top row back to the pill above");
        truth(cut(settings, "private void focusRow(String title) {", "\n    }\n")
                .contains("title = SettingsIndex.FINISH.tag() + Finish.NAMES[Finish.of(prefs.getInt(Finish.P_KIND, Finish.FROST))];"),
                "Right from Look & feel lands on Finish, the page's first row");
        equal("Finish:", SettingsIndex.FINISH.tag(), "Search settings finds the finish in use by its pills");
        truth(file("launcher/res/values/strings.xml").contains("<string name=\"set_look_finish_tag\" translatable=\"false\">Finish:</string>"),
                "the same key in every language");
        truth(cut(settings, "private void paintPill(TextView pill, boolean sel) {", "\n    }\n").contains("pill.setSelected(sel);")
                && settings.contains("final Runnable stylePill = () -> paintPill(pill, prefs.getInt(U.P_ATMOSPHERE, AtmosphereView.MODE_OFF) == mode);"),
                "Finish and Atmosphere pills look the same");
        truth(home.contains("|| Finish.P_KIND.equals(key)"), "Home is built again when it changes");
        truth(ordered(cut(v, "static void loadTheme(Context c) {", "\n    }\n"), "Finish.load(c);"), "and a switch of profile or a restored backup brings it along");
        truth(settings.contains("builtFinish == Finish.of(this)") && settings.contains("builtFinish = Finish.kind;"), "Settings too");
        for (String said : new String[] {"R.string.prof_switched, p.name", "R.string.prof_deleted, p.name"}) {
            truth(ordered(cut(settings, said, "postFocus("), "if (rebuilt()) return;", "build(false);"), "and when another profile brings another finish: " + said);
        }
        truth(readSource("Screens.java").contains("V.scale + \"/\" + Finish.kind"), "and a screen under Settings");
        truth(ordered(cut(settings, "private boolean rebuilt() {", "\n    }\n"), "sayPill.getVisibility() == View.VISIBLE) Toast.makeText(", "recreate();"),
                "what was just said isn't lost with the old screen");
        // beta.11 on the Shield: a streaming tile lost its stone for good once the focus had passed
        for (int fill : new int[] {0x12FFFFFF, 0x24FFFFFF}) {
            equal(Arrays.toString(Finish.basaltFilm(fill)), Arrays.toString(Finish.Film.colours(Finish.BASALT, fill)), "Basalt: a tile stays stone with and without the focus");
            equal(Arrays.toString(Finish.crystalFilm(fill)), Arrays.toString(Finish.Film.colours(Finish.CRYSTAL, fill)), "Crystal: and glass");
            for (int c : Finish.Film.colours(Finish.BASALT, fill)) equal(255, c >>> 24, "nothing shines through stone");
        }
        for (int kind : new int[] {Finish.FROST, Finish.CRYSTAL, Finish.BASALT}) {
            equal(Arrays.toString(new int[] {0xFF0B1A4A, 0xFF0B1A4A}), Arrays.toString(Finish.Film.colours(kind, 0xFF0B1A4A)), "a service's own colour stays that colour");
        }
        truth(finish.contains("@Override public void setColor(int fill) { setColors(colours(kind, fill)); }"), "and a new fill goes through that");
        truth(ordered(cut(home, "private void releasePictures() {", "\n    }\n"), "wall.release();", "Finish.release();"), "Home's pictures let go: Crystal's copy too");
        truth(ordered(cut(finish, "private float lightBehind() {", "\n        }\n"), "if (!homeBehind(host.getContext())) return ELSEWHERE;", "Glass.latestBlurred()"),
                "a service's page isn't measured by Home's picture");
        truth(ordered(glass, "if (Finish.readShading()) invalidateAll();", "update();"), "the shading is read with Glass, also with Reduced motion");
        truth(finish.contains("private static final boolean MESH = Build.VERSION.SDK_INT >= 29;") && count(finish, "isHardwareAccelerated()") >= 2,
                "meshes only where the graphics chip draws them");
    }

    /** What a pixel of the grain does to dark stone (27 of 255): lighter or darker by this much. */
    private static float grainLight(int p) {
        float a = (p >>> 24) / 255f;
        return a * ((p & 255) - 27);
    }

    /** 1.8.0, Interface size: what grows, what stays, and Normal exactly as it was. */
    private static void v180SizeChecks(String home) throws Exception {
        // The size in use: only the sizes on offer, and Large only with the Cinema Dock
        equal(100, V.size(100, true), "Normal");
        equal(87, V.size(87, true), "Compact");
        equal(117, V.size(117, true), "Large with the Cinema Dock");
        equal(87, V.size(87, false), "Compact in the Classic layout too");
        equal(100, V.size(117, false), "Large in the Classic layout: Normal, its four rows leave no room");
        for (int odd : new int[] {0, -1, 1, 64, 99, 101, 141, 1000, Integer.MAX_VALUE, Integer.MIN_VALUE}) {
            equal(100, V.size(odd, true), "a size that isn't on offer is Normal: " + odd);
        }
        for (boolean dock : new boolean[] {true, false}) {
            int[] on = V.sizes(dock);
            equal(dock ? "[87, 100, 117]" : "[87, 100]", java.util.Arrays.toString(on), "small to large; three sizes with the dock, two without");
            equal(1, SettingsActivity.indexOf(on, 99, V.NORMAL), "the row shows Normal for a saved size it doesn't offer");
            equal(dock ? 2 : 1, SettingsActivity.indexOf(on, V.LARGE, V.NORMAL), "also for Large once the dock is off");
            for (int v : on) equal(v, V.size(v, dock), "every size on offer is one that works: " + v + (dock ? " dock" : " Classic"));
        }

        float scale0 = V.scale, base0 = V.base, edge0 = HomeActivity.EDGE;
        try {
            for (int w : new int[] {1280, 1366, 1920, 2560, 3840}) {
                for (int e : new int[] {48, 64, 80, 96}) {
                    HomeActivity.EDGE = e;
                    String at = w + " wide, edge " + e;
                    // Normal: the sums 1.7.1 used, to the pixel
                    V.base = V.scale = w / 960f;
                    int oldW = V.dp(960) - 2 * V.dp(e), gap = V.dp(12);
                    int n = Math.max(1, Math.round((oldW + gap) / (float) (V.dp(112) + gap)));
                    equal(oldW, HomeActivity.shelfW(), "Normal, as it was: the shelf, " + at);
                    equal((oldW - (n - 1) * gap) / n, HomeActivity.tileW(), "Normal, as it was: a card, " + at);
                    equal((oldW - 3 * gap) / 4, HomeActivity.cwW(), "Normal, as it was: Continue watching, " + at);
                    equal(5, V.across(5), "Normal, as it was: All apps");
                    equal(V.dp(42), V.dp(V.still(42)), "Normal, as it was: the film's title");
                    equal(V.dp(e), V.px(e), "Normal, as it was: the margins");
                    for (int size : new int[] {87, 117}) {
                        V.scale = V.base * size / 100f;
                        String s = size + "% " + at;
                        equal(oldW, HomeActivity.shelfW(), "the margins and the shelf stay where they are, " + s);
                        int t = HomeActivity.tileW(), g = V.dp(12), across = (oldW + g) / (t + g);
                        int used = across * t + (across - 1) * g;
                        truth(used <= oldW && oldW - used < across, "whole cards from margin to margin, " + s + ": " + used + " of " + oldW);
                        if (e == 64) equal(size == 87 ? 8 : 6, across, "cards on a shelf, " + s);
                        int c = HomeActivity.cwW(), cards = (oldW + g) / (c + g);
                        equal(size == 87 ? 4 : 3, cards, "Continue watching cards, " + s);
                        // the picture (66), the gaps around it and at least 80 dp of title
                        truth(c - V.dp(6 + 66 + 10 + 12) >= V.dp(80), "room for a title on a Continue watching card, " + s);
                        equal(size == 87 ? 6 : 4, V.across(5), "All apps, " + s);
                    }
                }
                // Large: nothing is wider or higher than the screen
                int h = w * 9 / 16;
                V.base = w / 960f;
                V.scale = V.base * 1.17f;
                equal(Math.round(42 * V.base), V.dp(V.still(42)), "Large: the film's title doesn't grow, " + w);
                for (float p : new float[] {438, 426}) {
                    equal(h - V.px(48), V.panelTall(p, h), "Large: Details and Search keep off the top and bottom edge, " + w);
                    truth(V.panelTall(p, h) >= 0.94f * V.dp(p), "Large: and lose only the empty strip above the cast, " + w);
                    V.scale = V.base;
                    equal(V.dp(p), V.panelTall(p, h), "Normal, as it was: the panel's height, " + w);
                    V.scale = V.base * 1.17f;
                }
                for (float p : new float[] {824, 960 * 0.82f}) {
                    equal(w - V.px(72), V.panel(p, w), "Large: a strip of Home stays beside Settings, Details and Search, " + w);
                    truth(V.panel(p, w) >= 0.92f * V.dp(p), "Large: and the text wraps about as at Normal, " + w);
                    V.scale = V.base;
                    equal(p == 824 ? V.dp(824) : Math.round(w * 0.82f), V.panel(p, w), "Normal, as it was: the panel's width, " + w);
                    V.scale = V.base * 1.17f;
                }
                int six = 6 * (V.dp(V.still(116)) + 2 * V.dp(8)) + 5 * V.dp(V.still(18));
                truth(six <= w, "Large: six profiles with long names fit side by side, " + w + ": " + six);
                truth(6 * (V.dp(84) + 2 * V.dp(4) + 2 * V.dp(8)) + 5 * V.dp(V.still(18)) <= w, "Large: and their pictures, " + w);
                // Live TV: the bar with the filters, the preview, then three channels
                float bar = V.dpf(18 + 12 + 28), left = h - bar - V.px(261) - V.dpf(4) - V.dpf(28);
                truth(left >= 3 * V.dpf(44), "Large: three channels under the Live TV preview, " + w + ": " + left / V.dpf(44));
                V.scale = V.base * .87f;
                equal(V.dp(42), V.dp(V.still(42)), "Compact: the title shrinks with the rest");
            }
        } finally {
            V.scale = scale0;
            V.base = base0;
            HomeActivity.EDGE = edge0;
        }

        // Each screen: the margins don't take part, and a size change reaches it
        truth(readSource("SearchSheet.java").contains("input.setPadding(input.getPaddingLeft(), 0, input.getPaddingRight(), 0);"), "what you type in Search isn't cut off at Compact");
        // Turning the Cinema Dock off at Large: the page was rebuilt before the size was looked at, and the focus went to the rail
        truth(readSource("SettingsActivity.java").contains("&& !rebuilt()) build(false);"), "the Cinema Dock switch keeps the focus when Large goes");
        // Seen in the emulator, 15 December: the title on a service page grew with every film, and posters came back after their fade
        truth(readSource("ServiceActivity.java").contains("V.dpf(V.still(tLen > 28 ? 30f : 38f))"), "a service page's film title doesn't grow at Large either");
        for (String f : new String[] {"DetailsSheet.java", "SearchSheet.java"}) {
            truth(!readSource(f).contains("setHorizontalFadingEdgeEnabled(true)"), "no half fade inside a panel: " + f);
            truth(readSource(f).contains("V.panelTall("), "a panel's height goes through V.panelTall: " + f);
        }
        for (String f : new String[] {"HomeActivity.java", "ServiceActivity.java", "AllAppsActivity.java", "AmbientDream.java", "GuideActivity.java"}) {
            String src = readSource(f);
            truth(!src.contains("V.dp(EDGE)") && !src.contains("V.dp(edge") && !src.contains("V.dpf(V.edge("), f + ": no margin that grows with the interface");
        }
        String v = readSource("V.java"), u = readSource("U.java"), settings = readSource("SettingsActivity.java"), screens = readSource("Screens.java");
        truth(v.contains("scale = base * size(c) / 100f;") && u.contains("k = W / 1280f * V.size(c) / 100f;"), "both of Vesper's scales follow the setting");
        truth(ordered(cut(home, "private void build(boolean restyle) {", "stopLivePreview();"), "U.initScreen(this);", "V.init(this);", "EDGE = V.edge(this);"),
                "Home reads the size before it builds (a restore and a profile switch build it too)");
        truth(home.contains("if (\"edge\".equals(key) || V.P_SIZE.equals(key)"), "Home builds again when the size changes");
        truth(cut(home, "if (keep) { // kept from before", "ui = new FrameLayout(this);").contains("topScrim.setLayoutParams("), "the dark behind the text follows too");
        truth(settings.contains("private void refreshAll() {\n        if (rebuilt()) return;"), "Settings builds again, whichever row changed the size");
        String re = cut(settings, "private boolean rebuilt() {", "private void refreshAll() {");
        truth(re.contains("phoneOverlay != null"), "never under the phone setup card: the phone is still talking to it");
        for (String x : new String[] {"EXTRA_PAGE", "EXTRA_SETUP_CHECKLIST", "EXTRA_PHONE_SETUP"}) {
            truth(re.contains("i.removeExtra(" + x + ");"), "what Settings was opened for doesn't open again: " + x);
        }
        truth(settings.contains("if (back != null) page = prefs.getString(P_LAST_PAGE, FIRST_PAGE);"), "Settings comes back on the same page, checklist or not");
        String back = cut(screens, "@Override public void onActivityResumed(Activity a) {", "\n    }\n");
        truth(ordered(back, "if (a instanceof HomeActivity || a instanceof SettingsActivity) return;", "builtAt.put(a, now);", "if (was != null && !was.equals(now)) a.recreate();"),
                "a screen left open under Settings is built again");
        truth(!cut(screens, "@Override public void onActivityStarted(Activity a) {", "\n    }\n").contains("recreate"),
                "on resume, not on start: Settings is see-through, so what's under it was never stopped (found on the Shield, beta.11)");
    }

    private static void v161FinalChecks(String home) throws Exception {
        String search = readSource("SearchSheet.java"), all = readSource("AllAppsActivity.java"), nuvio = readSource("Nuvio.java");

        // F1: two Continue watching reads finish in reverse order (Codex's probe, same profile and restore).
        String arc = "com.nuvio.tv.test", std = "com.nuvio.tv";
        String newest, row = null;
        String readA = arc; newest = readA;   // Home reads from Arc; the read is slow
        String picked = std;                  // Arc removed: Auto picks Nuvio now
        String readB = picked; newest = readB; // and Home reads from Nuvio
        int b = HomeActivity.cwResult(readB, newest, picked), a = HomeActivity.cwResult(readA, newest, picked);
        if (b == HomeActivity.CW_SHOW) row = readB;  // Nuvio's read comes in first
        if (a == HomeActivity.CW_SHOW) row = readA;  // then Arc's
        equal(std, row, "Arc's late read doesn't put its row back over Nuvio's");
        equal(HomeActivity.CW_DROP, a, "it's dropped, as a newer read is from another app");
        equal(std, newest, "and Home still knows the row is Nuvio's, as it is");
        equal(HomeActivity.CW_DROP, HomeActivity.cwResult(arc, std, std), "in the usual order too: Arc's read dropped");
        equal(HomeActivity.CW_SHOW, HomeActivity.cwResult(std, std, std), "and Nuvio's shown");
        equal(HomeActivity.CW_READ_AGAIN, HomeActivity.cwResult(arc, arc, std), "the pick moved on with no newer read: read again, from Nuvio");
        equal(HomeActivity.CW_SHOW, HomeActivity.cwResult(arc, arc, arc), "nothing changed: shown");
        String nl = cut(home, "private void loadNuvio() {", "private void applyNuvioResult(");
        truth(ordered(nl, "final String from = U.nuvioPkg(this);", "cwFrom = from;", "readContinue(getApplicationContext(), from, fill);",
                "if (isDestroyed() || !TextUtils.equals(forProfile, shownProfileId) || forRestore != shownRestoreGen) return;",
                "int next = cwResult(from, cwFrom, U.nuvioPkg(this));", "if (next == CW_SHOW) applyNuvioResult(r, pick, sig);",
                "else if (next == CW_READ_AGAIN) followPlayer();"),
                "one app per read: noted, read from, and checked when it comes in, after the profile and restore checks");
        equal(1, count(home, "applyNuvioResult(r, pick, sig)"), "a read is shown only through that check");
        truth(nuvio.contains("static Result load(Context c, boolean fillFromOthers) {\n        return load(c, U.nuvioPkg(c), fillFromOthers);\n    }"),
                "Settings' reader picks the app itself");
        equal(1, count(nuvio, "U.nuvioPkg("), "Home's reader uses the app Home noted, not a second lookup");
        truth(nuvio.contains("static Result load(Context c, final String active, boolean fillFromOthers) {"), "which can't be changed on the way");

        // F2: TMDB's answer comes in after you went to an app chip
        truth(SearchSheet.resultsTakeFocus(true, true, false, false), "nothing else has the focus: the first film takes it");
        truth(!SearchSheet.resultsTakeFocus(true, true, false, true), "on an app chip: it stays there (Codex's F2)");
        truth(!SearchSheet.resultsTakeFocus(true, true, true, false), "typing: it stays in the field");
        truth(!SearchSheet.resultsTakeFocus(true, false, false, false), "an older search's answer: never");
        truth(!SearchSheet.resultsTakeFocus(false, true, false, false), "a closed search: never");
        String rt = cut(search, "private void renderTmdbResults(", "static boolean resultsTakeFocus(");
        equal(2, count(rt, "resultsTakeFocus(open, token == searchToken, input.hasFocus(), appsRow.hasFocus())"),
                "checked before the post and again when it runs");
        truth(ordered(rt, "ff.post(() -> {", "resultsTakeFocus(", "ff.requestFocus();"), "the second check is the one the post runs");
        truth(!rt.contains("ff.post(ff::requestFocus)"), "no unchecked focus request left");

        // F3 and the surviving fault: which tile keeps the focus after a read
        equal(1, AllAppsActivity.focusAt(Arrays.asList("a", "b", "c"), "b"), "the app in the middle keeps it (surviving fault: the test turned round)");
        equal(2, AllAppsActivity.focusAt(Arrays.asList("c", "a", "b"), "b"), "read again in another order: still that app");
        equal(1, AllAppsActivity.focusAt(Arrays.asList("x", "b", "y", "z"), "b"), "with apps after it");
        equal(0, AllAppsActivity.focusAt(Arrays.asList("a", "c"), "b"), "removed: the first tile");
        equal(0, AllAppsActivity.focusAt(Arrays.asList("a", "c"), null), "nothing to keep: the first tile");
        equal(-1, AllAppsActivity.focusAt(new ArrayList<>(), "b"), "no tiles: nothing to focus");
        String bd = cut(all, "private void build(List<Apps.App> apps, String refocusKey) {", "static int focusAt(");
        truth(ordered(bd, "final boolean onDock = refocusKey != null && refocusKey.startsWith(DOCK_TAG);",
                "final String refocusPkg = onDock ? refocusKey.substring(DOCK_TAG.length()) : refocusKey;",
                "dockFocused = rebuildDockStrip(onDock ? refocusPkg : null);", "tiles.add(t);", "tilePkgs.add(appItem.pkg);",
                "int at = dockFocused ? -1 : focusAt(tilePkgs, onDock ? null : refocusPkg);", "final View target = tiles.get(at);",
                "target.post(target::requestFocus);"), "a dock chip keeps the focus on the dock; a tile by the helper, in the order laid out");
        equal(1, count(bd, "tiles.add("), "every tile counted once");
        truth(all.contains("chip.setTag(DOCK_TAG + a.pkg);") && all.contains("wrap.setTag(a.pkg);"), "chips and tiles know their app, told apart");
        truth(cut(all, "private boolean rebuildDockStrip(", "/** Concentric").contains("return toFocus != null;"), "the dock says whether it took the focus");
        // ... and a change while an app is being moved waits for the move to end
        truth(ordered(cut(all, "private void load(final String refocusKey) {", "@Override public void onBackPressed()"),
                "if (gen != loadGen || isDestroyed()) return;", "if (moving()) { readAfterMove = true; return; }", "String now = focusKey();",
                "build(apps, now != null ? now : refocusKey);"), "a read that comes in during a move isn't built under it; the focus as it is now wins");
        equal(2, count(all, "readAfterMove = true"), "held back on return and when a read comes in");
        truth(ordered(cut(all, "private void moveEnded(String key) {", "private void load("), "if (!readAfterMove) return;",
                "readAfterMove = false;", "load(key);"), "read once the move ends, the focus on the chip or tile just moved");
        truth(ordered(cut(all, "@Override public void onBackPressed() {", "private void build("), "String was = movingPkg;", "movingPkg = null;",
                "rebuildDockStrip(was);", "moveEnded(DOCK_TAG + was);"), "Back ends a move");
        truth(ordered(all, "chip.setOnClickListener(v -> {", "movingPkg = isMoving ? null : a.pkg;", "rebuildDockStrip(a.pkg);",
                "if (isMoving) moveEnded(DOCK_TAG + a.pkg);"), "OK ends a move");
        equal(4, count(all, "moveEnded("), "defined once, called by both ends in the dock and by the one end of a tile's move");
    }

    /** 1.6.1-beta.6: an app added or removed while Home was away (Nuvio left out of a Chromecast's dock, 12 Dec). */
    private static void v161Beta6Checks(String home) throws Exception {
        equal(42, Apps.changeCount(n -> 42), "Android's count of app changes");
        equal(0, Apps.changeCount(n -> null), "nothing since the box started: 0 (Android says null; beta.7 reads it the same in tests and on the TV)");
        equal(-1, Apps.changeCount(n -> -3), "nonsense: unknown");
        equal(-1, Apps.changeCount(n -> { throw new SecurityException("no"); }), "can't be read: unknown");
        truth(Apps.changedSince(-1, n -> null), "unknown: look again");
        truth(!Apps.changedSince(42, n -> null), "nothing since: no load");
        truth(Apps.changedSince(42, n -> n == 42 ? 43 : null), "a change since: one quiet load");
        truth(Apps.changedSince(42, n -> { throw new SecurityException("no"); }), "can't be told: look again");
        String start = cut(home, "@Override protected void onStart() {", "@Override protected void onResume() {");
        truth(ordered(start, "registerReceivers();", "if (Apps.changedSince(this, appsSeen)) {", "U.MAIN.removeCallbacks(quietAppsLoad);",
                "U.MAIN.postDelayed(quietAppsLoad, APPS_SETTLE_MS);"), "back on Home after a change made while it was away: one quiet load");
        String load = cut(home, "private void loadApps(boolean onlyIfChanged) {", "static boolean appsRedraw(");
        truth(ordered(load, "\n        appsSeen = Apps.changeCount(this);", "U.IO.execute(() -> {", "Apps.load(getApplicationContext())"),
                "the count is noted before the apps are read: a change during the read is seen again");
        truth(home.contains("private final Runnable quietAppsLoad = () -> { if (!isDestroyed()) loadApps(true); };"), "and that load redraws only on a change");
        // Why it showed: the dock holds only apps in Home's list, so a pick Home's old list didn't have stayed out of it
        equal("[a]", Apps.dockPkgs("a,b", null, Arrays.asList("a"), null).toString(), "an old list: the new app is left out");
        equal("[a, b]", Apps.dockPkgs("a,b", null, Arrays.asList("a", "b"), null).toString(), "the list read again: it's there");
    }

    /** 1.6.1-beta.5: Codex's beta.4 recheck (the column jump, F5's order, four test gaps) and the RC5-RC6 review P3s. */
    private static void v161Beta5Checks(String home) throws Exception {
        String settings = readSource("SettingsActivity.java"), gm = readSource("GlassMenu.java"), intro = readSource("IntroSky.java");

        // P3: Up/Down from a just-refilled row waits for the layout on both sides (Codex's beta.4 recheck). Its grid:
        // the side switch, A, B, C; B removed while focused, C takes its place (the third column) as a new card.
        truth(Glide.awaitLayout(false, 0, new int[] {200, 200, 200, 200}), "the card you're on still 0 wide: wait (the beta.4 gap)");
        truth(Glide.awaitLayout(true, 200, new int[] {200, 200, 200, 200}), "a row still to be laid out: wait");
        truth(Glide.awaitLayout(false, 200, new int[] {200, 0, 200, 200}), "a card it could land on 0 wide: wait (beta.3)");
        truth(!Glide.awaitLayout(false, 200, new int[] {200, 200, 200, 200}), "both laid out: go at once");
        int[] svcL = {0, 200, 400, 600}, svcR = {200, 400, 600, 800};
        equal(0, Glide.column(svcL, svcR, 0), "without the wait: C, still at the row's start, counts as the first column (service A)");
        equal(2, Glide.column(svcL, svcR, 500), "after the layout: C's own column (service C)");
        equal(3, Glide.LAYOUT_WAITS, "a few frames at most, then it goes with what's there");
        String mv = cut(home, "private boolean moveByColumn(final View f, final boolean down, int waited) {", "private static int[] widthsOf(");
        truth(ordered(mv, "int current = rows.indexOf((LinearLayout) f.getParent());", "LinearLayout from = rows.get(current);", "if (waited < Glide.LAYOUT_WAITS",
                "&& Glide.awaitLayout(from.isLayoutRequested() || row.isLayoutRequested(), f.getWidth(), widthsOf(cards))) {",
                "waitForColumn(f, down, waited + 1);", "return true;", "f.getLocationInWindow(locB);"),
                "both rows and both sides are checked before the column is chosen");
        truth(!mv.contains("row.post("), "no posted retry: it could run before the layout");
        truth(home.contains("    private static int[] widthsOf(List<View> cards) {\n        int[] w = new int[cards.size()];\n"
                + "        for (int i = 0; i < w.length; i++) w[i] = cards.get(i).getWidth();\n        return w;\n    }"),
                "widths as they are: an unmeasured card is 0 (Codex's surviving fault: width 1)");
        String wait = cut(home, "private void waitForColumn(final View f, final boolean down, final int waited) {", "private static int[] widthsOf(");
        truth(ordered(wait, "dropColumnWait();", "final int at = inputVersion;", "tree.addOnPreDrawListener(columnWait);", "f.invalidate();"),
                "one wait at a time, tied to the key that started it, with a frame to wait for");
        truth(ordered(wait, "@Override public boolean onPreDraw() {", "dropColumnWait();",
                "if (inputVersion == at && started && f.isAttachedToWindow() && f.isFocused()) moveByColumn(f, down, waited);", "return true;"),
                "just before the frame: once, only for the same key, card and Home in front; the frame is drawn either way");
        String dk = cut(home, "@Override public boolean dispatchKeyEvent(KeyEvent e) {", "private static boolean isDpad(int k) {");
        truth(dk.contains("if (e.getAction() == KeyEvent.ACTION_DOWN) { firstKeyDone = true; inputVersion++; dropColumnWait(); }"),
                "every key is a new input that ends a waiting move (Codex's surviving fault: no increment)");
        truth(cut(home, "@Override protected void onStop() {", "@Override public void onTrimMemory(").contains("dropColumnWait();"), "Home stopping ends it too");
        truth(dk.contains("if (moveByColumn(f, code == KeyEvent.KEYCODE_DPAD_DOWN, 0)) return true;"), "Down goes down, Up goes up (Codex's surviving fault: reversed)");
        int[] tops = {100, 400, 700}; // Continue watching, Watchlist, services
        equal(2, Glide.nextRow(tops, 1, true), "from the middle row, Down: the row below");
        equal(0, Glide.nextRow(tops, 1, false), "from the middle row, Up: the row above");
        equal(-1, Glide.nextRow(tops, 2, true), "below the last shelf: none (the usual route takes over)");

        // The spotlight's real countdown on a made-up clock, with a same-title refresh every 7 s (Codex's surviving fault)
        for (long speed : new long[] {8_000, 12_000}) {
            HomeActivity.Countdown c = new HomeActivity.Countdown();
            long start = 1_000, fireAt = start + c.arm(start, speed), changes = 0;
            for (long t = start + 500; t <= start + 30_000; t += 500) {
                if (t >= fireAt) { c.stop(); changes++; fireAt = t + c.arm(t, speed); } // trendTick: over, the next title, a fresh one
                if ((t - start) % 7_000 == 0) fireAt = t + c.arm(t, c.left(t, speed));  // the same title refreshed: it goes on
            }
            equal(30_000 / speed, changes, "the real countdown, refreshed every 7 s: a change every " + speed / 1000 + " s");
        }
        HomeActivity.Countdown cd = new HomeActivity.Countdown();
        equal(8_000L, cd.left(5_000, 8_000), "none running: a full one");
        equal(8_000L, cd.arm(10_000, 8_000), "armed: the wait to post");
        equal(3_000L, cd.left(15_000, 8_000), "running: what's left");
        cd.stop();
        equal(8_000L, cd.left(15_000, 8_000), "stopped: a full one again");
        truth(cut(home, "private void armTrend(long delayMs) {", "private void disarmTrend() {")
                .contains("U.MAIN.postDelayed(trendTick, trendClock.arm(SystemClock.uptimeMillis(), delayMs));"), "timer and countdown armed together, on uptime");

        // F5's order: listening before the dot is first read (Codex's beta.4 recheck)
        String resume = cut(settings, "@Override protected void onResume() {", "@Override protected void onPause() {");
        truth(ordered(resume, "prefs.registerOnSharedPreferenceChangeListener(updaterKeys);", "refreshAll();", "checkForUpdates(false);"),
                "an answer that lands while the dot is read still redraws it");
        equal(1, count(resume, "refreshAll();"), "one read, after the listener");

        // RC5-RC6 review P3-1: the update notice's quiet wait starts when the welcome lifts
        String gone = cut(home, "private void introGone() {", "private final Runnable updateOffer");
        truth(ordered(gone, "restUnderIntro(false);", "noteInput(); // it was just in front", "offerUpdateSoon(1300);"), "noted when it lifts");
        equal(2_800L, Updater.Meta.offerWait(1_300, HomeActivity.OFFER_QUIET_MS), "so the notice comes about 4 s after the welcome, not after 1.3 s");

        // P3-3: an offered menu's seen-check rests while Home is off the screen, and goes on when it's back
        equal(GlassMenu.AWAY, GlassMenu.seenAt(false, 1_000, 5_000, 1f), "off the screen: not seen, even fully faded in");
        equal(GlassMenu.AWAY, GlassMenu.seenAt(false, 1_000, 1_100, 0.4f), "Home went away mid-fade: not seen");
        equal(GlassMenu.armAt(1_000, 2_500, 1f), GlassMenu.seenAt(true, 1_000, 2_500, 1f), "on the screen: as before");
        equal(Long.MAX_VALUE, GlassMenu.seenAt(true, 1_000, 1_100, 0.4f), "on the screen, still fading in: the next frame");
        truth(GlassMenu.AWAY < 0, "away is neither 'next frame' nor a time");
        String offer = cut(gm, "void offer(String title,", "static final long ARM_MS");
        truth(ordered(offer, "if (at == AWAY) {", "ov.whenShown = this;", "return;", "if (at == Long.MAX_VALUE) {", "ov.postOnAnimation(this); // next frame",
                "armedAt = at;", "if (onSeen != null) onSeen.run();"), "away: parked, not asked again each frame, not marked seen");
        String ovc = cut(gm, "static final class Overlay extends FrameLayout {", "private FrameLayout newOverlay() {");
        truth(ordered(ovc, "super.onVisibilityAggregated(isVisible);", "if (!isVisible || whenShown == null) return;", "whenShown = null;", "postOnAnimation(check);"),
                "back on the screen: the check goes on, so OK works and Later keeps the focus");
        truth(gm.contains("final FrameLayout ov = new Overlay(act);") && count(gm, "whenShown = this") == 1, "every menu's layer; only an offer parks a check");

        // P3-5: a key that reaches Home before the welcome's window has the focus is the welcome's
        IntroSky.KeyGate g = new IntroSky.KeyGate();
        int dn = KeyEvent.ACTION_DOWN, up = KeyEvent.ACTION_UP;
        truth(!g.take(dn, KeyEvent.KEYCODE_VOLUME_UP, 3, 10) && !g.take(dn, KeyEvent.KEYCODE_VOLUME_MUTE, 3, 11) && !g.holding(),
                "volume and mute aren't the welcome's, and aren't noted");
        truth(g.take(dn, KeyEvent.KEYCODE_DPAD_DOWN, 3, 20) && g.holding(), "a Down before the welcome has the focus: the welcome's, noted");
        truth(g.take(dn, KeyEvent.KEYCODE_DPAD_DOWN, 3, 20) && g.swallow(dn, KeyEvent.KEYCODE_DPAD_DOWN, 3, 20), "its repeats: the welcome's, and dropped after it");
        truth(g.swallow(up, KeyEvent.KEYCODE_DPAD_DOWN, 3, 20) && !g.holding(), "its release: dropped, and that press is over");
        truth(!g.swallow(dn, KeyEvent.KEYCODE_DPAD_DOWN, 3, 40), "a fresh press after it: Home's");
        g.clear();
        truth(g.take(up, KeyEvent.KEYCODE_DPAD_CENTER, 3, 50) && !g.holding(), "a release from before the welcome: the welcome's, nothing noted");
        truth(ordered(dk, "if (introKeys.swallow(", "if (introUp() && introKeys.take(e.getAction(), e.getKeyCode(), e.getDeviceId(), e.getDownTime())) {",
                "if (e.getAction() == KeyEvent.ACTION_DOWN) intro.skip();", "return true;", "inputVersion++;", "if (ambient) {", "navigated = true;"),
                "Home hands it to the welcome before anything of its own hears it: no move, no navigation, no new input");

        // P3-4: unknown start counts stay the same start, on purpose (written down)
        equal(5_000L, IntroSky.lastShown(IntroSky.shownNote(-1, 5_000), -1, 9_000), "unknown both times: the same start (a missed welcome beats two)");
        truth(intro.contains("Unknown on both sides counts as the same start, on purpose"), "the trade-off is written where it's decided");
    }

    /** 1.6.1-beta.4: Codex's beta.3 review (F1-F5) and its nine surviving faults. */
    private static void v161Beta4Checks(String home) throws Exception {
        String settings = readSource("SettingsActivity.java");

        // F3: a refresh that leaves the same title up keeps the countdown (fake clock)
        equal(8_000L, HomeActivity.trendLeft(0, 5_000, 8_000), "no countdown running: a full one");
        equal(1_000L, HomeActivity.trendLeft(8_000, 7_000, 8_000), "a refresh at 7 s keeps the 8 s change at 8 s");
        equal(0L, HomeActivity.trendLeft(8_000, 9_000, 8_000), "overdue: at once");
        equal(8_000L, HomeActivity.trendLeft(40_000, 7_000, 8_000), "never longer than a full one (a faster speed)");
        for (long speed : new long[] {8_000, 12_000}) {
            long due = speed, changes = 0;
            for (long t = 0; t <= 30_000; t += 500) {
                if (t >= due) { changes++; due = t + speed; }               // the title moves on: a fresh countdown
                if (t > 0 && t % 7_000 == 0) due = t + HomeActivity.trendLeft(due, t, speed); // a refresh every 7 s
            }
            equal(30_000 / speed, changes, "refreshes every 7 s: still a change every " + speed / 1000 + " s");
        }
        String sync = cut(home, "private void syncTrendHero() {", "/** Continue watching without clutter");
        truth(sync.contains("showTrend(trendIdx, !now.equals(requested)); // the same title stays up: its countdown goes on"),
                "a same-title refresh keeps the countdown; a new title gets a fresh one");
        String show = cut(home, "private void showTrend(int i, boolean restart) {", "/** Prefetches TMDB wordmark");
        truth(show.contains("armTrend(restart ? trendMs() : trendClock.left(SystemClock.uptimeMillis(), trendMs()));")
                && show.contains("} else {\n            disarmTrend();"), "armed only while More info has focus");
        truth(home.contains("private void showTrend(int i) { showTrend(i, true); }"), "every other caller starts a fresh countdown");
        truth(home.contains("if (has) { updateDockCaption(null); showTrend(trendIdx); } // focus gained: a fresh countdown"),
                "focus arriving on More info arms it (Codex's surviving fault)");
        truth(home.contains("if (spotBtn != null && spotBtn.hasFocus()) armTrend(trendMs()); // a new speed starts a new countdown"), "a new speed: fresh");
        String tick = cut(home, "private final Runnable trendTick = new Runnable() {", "private boolean spotReady()");
        truth(ordered(tick, "trendClock.stop();", "showTrend(trendIdx + 1);"), "a fired countdown is over; moving on starts the next");
        equal(2, count(home, "U.MAIN.removeCallbacks(trendTick)"), "the timer is only stopped through disarm/arm");
        equal(1, count(home, "U.MAIN.postDelayed(trendTick"), "and only started through arm: one deadline to keep");

        // F1: Home's own start-up work leaves focus alone once you've navigated
        String dk = cut(home, "@Override public boolean dispatchKeyEvent(KeyEvent e) {", "private static boolean isDpad(int k) {");
        truth(ordered(dk, "if (ambient) {", "if (sheetOpen()) return super.dispatchKeyEvent(e);", "if (isDpad(code)) navigated = true;"),
                "navigation = a D-pad key on Home: not a wake from Ambient, not inside a sheet");
        truth(!dk.substring(0, dk.indexOf("if (ambient) {")).contains("navigated"), "not the welcome's swallowed keys either");
        truth(home.contains("if (!had && (!firstKeyDone || f == null || (!navigated && f.getId() == oldDefault))) focusDefault();"),
                "Spotlight arriving doesn't pull you off a card you moved to");
        String fd = cut(home, "private void focusDefault() {", "// --- continue watching");
        truth(ordered(fd, "final int at = inputVersion;", "v.post(() -> {",
                "if (inputVersion != at || !v.isAttachedToWindow() || v.getId() != defaultFocusId) return;", "if (!takeFocus(v)) return;", "smoothScrollTo(0, 0)"),
                "a queued move to the start gives way to a newer key, before focusing or scrolling");
        truth(!fd.contains("spotRow.setVisibility"), "More info isn't shown ahead of the move");
        // 1.8.0: the Watchlist drawn again has new cards; the starting point was one that's gone (Classic, no TMDB key)
        String sp = cut(home, "private View startingPoint() {", "\n    }\n");
        truth(ordered(sp, "findViewById(defaultFocusId)", "if (v != null) return v;", "if (spotReady()) v = spotBtn;", "dockRow.getChildAt(0)", "v = firstShelfItem();",
                "v = appsRow.getChildAt(0);", "if (v != null) defaultFocusId = v.getId();"), "a starting point that's gone is found again, and remembered");
        equal(1, count(home, "findViewById(defaultFocusId)"), "nobody else looks for it by a number that may be old");
        truth(home.contains("if (name.getPaint().measureText(cap) > tw - V.dp(14)) name.setText(it.title);"), "a year that doesn't fit on a card is left out whole");
        truth(fd.contains("final View v = startingPoint();") && home.contains("if (f != null && f != startingPoint()) focusDefault();"), "Home, What's new and Back all use it");

        // F2: More info shows only when it's what takes focus
        String rel = cut(home, "private void releaseFocus(HeldFocus h) {", "private boolean takeFocus(View t) {");
        truth(!rel.contains("spotRow.setVisibility") && rel.contains("if (!takeFocus(t)) continue;"), "looking for a fallback doesn't show More info");
        truth(rel.contains("if (i >= 0) tries.add(cards.get(i));"), "the first card counts too (Codex's surviving fault)");
        equal(0, HomeActivity.preservedIndex(Arrays.asList("a", "b", "c"), "a", 2), "the first card, found by its tag");
        String take = cut(home, "private boolean takeFocus(View t) {", "\n    }\n");
        truth(ordered(take, "boolean reveal = t == spotBtn && spotReady() && was != View.VISIBLE;", "if (reveal) spotRow.setVisibility(View.VISIBLE);",
                "if (t.requestFocus()) return true;", "if (reveal) spotRow.setVisibility(was);"), "shown for More info only, and put back if it can't take focus");

        // F4: a just-refilled row waits for its layout before Up/Down chooses a card
        truth(Glide.unplaced(3, new int[] {0, 0, 0}), "all 0 wide: not laid out");
        truth(Glide.unplaced(3, new int[] {120, 0, 120}), "one 0 wide: not laid out");
        truth(!Glide.unplaced(3, new int[] {120, 96, 120}), "laid out");
        String mv = cut(home, "private boolean moveByColumn(final View f, final boolean down, int waited) {", "private static int[] widthsOf(");
        truth(ordered(mv, "if (waited < Glide.LAYOUT_WAITS", "waitForColumn(f, down, waited + 1);", "return true;",
                "int pick = Glide.column(lefts, rights, centre);"), "chosen after layout (beta.5: waits for both rows, see v161Beta5Checks)");

        // F5: what the updater learns redraws the dot while Settings is in front
        String resume = cut(settings, "@Override protected void onResume() {", "@Override protected void onPause() {");
        String pause = cut(settings, "@Override protected void onPause() {", "private final Runnable updaterRefresh");
        truth(resume.contains("prefs.registerOnSharedPreferenceChangeListener(updaterKeys);"), "listens while in front");
        truth(pause.contains("prefs.unregisterOnSharedPreferenceChangeListener(updaterKeys);") && pause.contains("U.MAIN.removeCallbacks(updaterRefresh);"),
                "and stops when it isn't");
        String keys = cut(settings, "private final SharedPreferences.OnSharedPreferenceChangeListener updaterKeys", "private void refreshAll() {");
        truth(ordered(keys, "if (key == null || !key.startsWith(\"upd_\")) return;", "U.MAIN.removeCallbacks(updaterRefresh);", "U.MAIN.post(updaterRefresh);"),
                "only the updater's keys, one redraw for a check's few writes");
        truth(settings.contains("private final Runnable updaterRefresh = () -> { if (!isFinishing() && !isDestroyed()) refreshAll(); };"), "never on a closed screen");

        // Codex's other surviving faults: the effects, not just the words around them
        String wl = cut(home, "private void fillWatchlist() {", "/** An add-on title's card tag");
        truth(wl.contains("if (focusTag.equals(wlRow.getChildAt(i).getTag())) target = wlRow.getChildAt(i);"), "the Watchlist finds the same title by its tag");
        truth(wl.contains("scroll.restoreFocusAfterRefresh(target, WL_SWITCH.equals(focusTag) ? 0 : scrollX, target::isFocused);"),
                "the row's scroll comes back (0 only for the side switch)");
        truth(settings.contains("badge.setText(hasUpdate() ? \"\\u25cf\" : \"\");"), "the menu's dot is the updater's answer");
        String tg = cut(settings, "private View toggle(String title, String subtitle, final String key, final boolean def) {", "interface On {");
        truth(tg.contains("prefs.edit().putBoolean(key, !prefs.getBoolean(key, def)).apply();"), "a switch writes its new value");
    }

    /** 1.6.1-beta.3: Hide setup checklist (GitHub #5), the update dot, and two more Fire TV focus gaps. */
    private static void v161Beta3Checks(String home) throws Exception {
        String settings = readSource("SettingsActivity.java");
        String[] saved = {null, "", "setup", "sources", "look", "layout", "backup", "kids"};

        // Default (not hidden): exactly the 1.6.0 rules, for every step count and saved page
        for (int done = 0; done <= 4; done++) {
            for (String last : saved) {
                for (boolean extra : new boolean[] {false, true}) {
                    for (String ep : new String[] {null, "profiles", "add_profile"}) {
                        equal(SettingsActivity.initialCategory(extra, ep, done, last),
                                SettingsActivity.initialCategory(extra, ep, done, last, false),
                                "not hidden: the 1.6.0 rules (" + done + "/4, saved " + last + ", extra " + extra + ", " + ep + ")");
                    }
                }
                equal(done < 4, SettingsActivity.setupInRail(false, done, false), "not hidden: in the menu below 4/4 (" + done + ")");
            }
        }
        // Hidden: never opens on the checklist by itself, at 0-4 steps, whatever was saved
        for (int done = 0; done <= 4; done++) {
            for (String last : saved) {
                String got = SettingsActivity.initialCategory(false, null, done, last, true);
                truth(!"setup".equals(got), "hidden: Settings doesn't open on the checklist (" + done + "/4, saved " + last + ")");
                String want = last != null && !last.isEmpty() && !"setup".equals(last) && !"kids".equals(last) ? last : SettingsActivity.FIRST_PAGE;
                equal(want, got, "hidden: the last page it can show, else Layout & weather (" + done + "/4, saved " + last + ")");
                equal("profiles", SettingsActivity.initialCategory(false, "profiles", done, last, true), "hidden: a profile request still opens Profiles");
                equal("profiles", SettingsActivity.initialCategory(false, "add_profile", done, last, true), "hidden: adding a profile still opens Profiles");
                equal("setup", SettingsActivity.initialCategory(true, null, done, last, true), "hidden: Home's own setup request still opens it");
            }
            truth(!SettingsActivity.setupInRail(false, done, true), "hidden: not in the menu (" + done + "/4)");
            truth(SettingsActivity.setupInRail(true, done, true), "hidden: in the menu while opened on purpose (" + done + "/4)");
        }
        equal("setup", SettingsActivity.initialCategory(false, null, 2, "sources", false), "switched back: an unfinished TV opens it again");
        equal("layout", SettingsActivity.initialCategory(false, null, 4, "setup", false), "switched back: a finished checklist stays out");
        truth(!SettingsActivity.setupInRail(false, 4, false), "switched back: 4/4 stays out of the menu");

        // Settings uses it the same way
        truth(settings.contains("boolean setupHidden = prefs.getBoolean(P_HIDE_SETUP, false);")
                && settings.contains("showSetupCat = setupInRail(openSetupExtra, setupDoneCount(), setupHidden);")
                && settings.contains("page = initialCategory(openSetupExtra, ep, setupDoneCount(), prefs.getString(P_LAST_PAGE, null), setupHidden);"),
                "Settings opens by the same rules it's tested with");
        equal(3, count(settings, "P_HIDE_SETUP"), "named three times: its key, where Settings opens, and its switch");
        String list = cut(settings, "private void buildSetupChecklist() {", "private void openGuidedAccessibility() {");
        truth(list.contains("toggle(Tr.s(R.string.check_hide),") && list.contains("P_HIDE_SETUP, false);"), "the switch, off by default");
        truth(ordered(list, "R.string.check_4", "R.string.check_hide"), "at the bottom of the checklist");
        truth(Tr.s(R.string.check_hide_help).contains("It stays in Backup & updates"), "it says where the checklist always is");
        truth(ordered(list, "R.string.check_1", "R.string.check_2", "R.string.check_3", "R.string.check_4")
                && !list.contains("setupHidden"), "the steps stay as they are");
        equal("4. Continue watching access", Tr.s(R.string.check_4), "the steps keep their English");
        String count = cut(settings, "private int setupDoneCount() {", "private void buildSetupChecklist() {");
        truth(!count.contains("P_HIDE_SETUP") && !count.contains("hidden"), "hiding never counts as a step done");
        truth(settings.contains("action(SettingsIndex.CHECKLIST, () -> Tr.s(R.string.check_done, setupDoneCount(), 4), () -> selectCategory(\"setup\", true));"),
                "Backup & updates still opens it");
        truth(SettingsIndex.defs().contains(SettingsIndex.CHECKLIST), "Search settings still finds it");
        String sel = cut(settings, "private void selectCategory(String catId, boolean focusDetail) {", "updateRailSelectionStyle();");
        truth(sel.contains("if (\"setup\".equals(catId) && !showSetupCat) {\n            showSetupCat = true;\n            buildRail();"),
                "opened on purpose, it's in the menu while you're there");
        truth(!sel.contains("P_HIDE_SETUP"), "opening it never changes the switch");

        // This TV's: profiles share it, backups leave it out, a restore keeps it
        String key = SettingsActivity.P_HIDE_SETUP;
        for (String[] l : new String[][] {Profiles.PERSONAL_STRINGS, Profiles.PERSONAL_INTS}) truth(!Arrays.asList(l).contains(key), "not a profile setting");
        truth(!Arrays.asList(Profiles.PERSONAL_BOOLEANS).contains(key), "not a profile setting (switches)");
        truth(Backup.Policy.isTransientKey(key), "never in a backup");
        truth(!Backup.Policy.shouldExportSharedKey(key, true) && !Backup.Policy.shouldExportSharedKey(key, false, true), "never exported");
        truth(!Backup.Policy.shouldRestoreKey(key), "an edited backup can't set it");
        truth(Arrays.asList(Backup.Policy.KEPT_ON_RESTORE).contains(key), "a restore keeps this TV's choice");
        String restore = cut(readSource("Backup.java"), "private static int restoreLocked(", "// Restore per-profile stores");
        truth(ordered(restore, "hed.clear();", "for (String k : Policy.KEPT_ON_RESTORE) {\n            Object v = prevAll.get(k);\n            if (v instanceof Boolean) hed.putBoolean(k, (Boolean) v);",
                "applyTypedObject(shared, hed);") && !restore.contains("hed.remove("),
                "put back after the restore clears the settings");

        // The update dot: where a download stops, the menu is refreshed too; progress stays cheap
        String upd = cut(settings, "private void startInAppUpdate() {", "private void checkForUpdates(");
        String ready = cut(upd, "@Override public void onReady() {", "@Override public void onNeedPermission() {");
        String perm = cut(upd, "@Override public void onNeedPermission() {", "glassMenu.confirm(Tr.s(R.string.upd_perm_title),");
        String err = cut(upd, "@Override public void onError(String message) {", "\n            }\n");
        String prog = cut(upd, "@Override public void onProgress(int pct) {", "@Override public void onReady() {");
        truth(ready.contains("if (!isFinishing() && !isDestroyed()) refreshAll();"), "ready: both panes");
        truth(ordered(perm, "if (isFinishing() || isDestroyed()) return;", "refreshAll();"), "permission: both panes, while open");
        truth(err.contains("if (!isFinishing() && !isDestroyed()) refreshAll();"), "nothing newer, or a failure: both panes");
        truth(!prog.contains("refreshAll") && !prog.contains("railRefreshers"), "progress: the page's rows only");
        truth(cut(settings, "private void refreshAll() {", "private void build() {").contains("for (Runnable r : railRefreshers) r.run();"),
                "refreshAll redraws the menu's dot");
        truth(readSource("Updater.java").contains("return Meta.isNewerVersion(currentVersion(c), latestRelease(c));"), "the dot is what the updater knows");
        truth(!Updater.Meta.isNewerVersion("1.6.0", "1.6.0"), "fixture: GitHub's newest is this version: no dot");
        truth(Updater.Meta.isNewerVersion("1.6.0", "1.6.1"), "fixture: a real update kept after a failure: the dot stays");

        // Fire TV: the Watchlist row holds focus too
        String wl = cut(home, "private void fillWatchlist() {", "/** An add-on title's card tag");
        truth(wl.contains("final HeldFocus held = hadFocus ? holdFocus(wlRow) : null;")
                && ordered(wl, "holdFocus(wlRow)", "wlRow.removeAllViews();"), "the Watchlist holds focus before it's emptied");
        truth(wl.contains("} finally {\n            releaseFocus(held);"), "and always lets go");
        truth(wl.contains("if (target != null && held != null && target.requestFocus()) {"), "the card takes focus back at once");
        truth(wl.contains("if (next != null && held != null) next.requestFocus();"), "an emptied row hands focus on at once");
        equal(count(home, "holdFocus(") - 1, count(home, "releaseFocus(held)"), "every hold has its release");
        // Fire TV: the first app list doesn't pull back a viewer who already moved
        String fill = cut(home, "private void fillRows() {", "private void focusDefault() {");
        truth(fill.contains("boolean youMoved = navigated && now != null && now != focusPark && ui.hasFocus();"),
                "moved = a D-pad move on Home (the top bar counts too)");
        truth(fill.contains("if (!hadFocus || (!firstFocusDone && !apps.isEmpty() && !youMoved)) focusDefault();"), "the first focus waits for nobody, but takes nobody back");
        truth(ordered(fill, "focusDefault();", "if (!apps.isEmpty()) firstFocusDone = true;"), "the first app list counts as done either way");
    }

    /** 1.6.1-beta.2: a picked spotlight speed is kept in Evening mode (13 Dec; two Reddit reports). */
    private static void v161SpotlightChecks(String home) throws Exception {
        // Untouched: 12 s by day, 20 s in Evening mode (as before)
        equal(12_000L, HomeActivity.spotlightMs(false, 12, false), "untouched by day: 12 s");
        equal(20_000L, HomeActivity.spotlightMs(false, 12, true), "untouched in Evening mode: 20 s");
        // Picked: the same day and night, 12 s included
        for (int s : new int[] {8, 12, 20, 30, 60}) {
            equal(s * 1000L, HomeActivity.spotlightMs(true, s, false), "picked " + s + " s by day");
            equal(s * 1000L, HomeActivity.spotlightMs(true, s, true), "picked " + s + " s in Evening mode stays " + s + " s");
        }
        // Existing bounds stay
        equal(5_000L, HomeActivity.spotlightMs(true, 1, true), "a stray tiny value still waits 5 s");
        equal(20_000L, HomeActivity.spotlightMs(false, 3, true), "an untouched stray value still waits 20 s at night");

        // Home reads "picked" from the key being there, never from the value
        String ms = cut(home, "private long trendMs() {", "private List<Nuvio.Item> trend");
        truth(ms.contains("spotlightMs(prefs.contains(U.P_HERO_SECS), prefs.getInt(U.P_HERO_SECS, 12), evening)"),
                "picked = the profile has the key (an explicit 12 s counts)");
        truth(!ms.contains("== 12") && !ms.contains("!= 12"), "never inferred from the value");
        // Only Settings writes the key; profile swaps and backups keep a missing key missing
        String settings = readSource("SettingsActivity.java");
        equal(2, count(settings, "U.P_HERO_SECS"), "Settings names the speed twice: its row and the row's ring icon");
        truth(settings.contains("choice(SettingsIndex.SPOT_SPEED, U.P_HERO_SECS, 12,")
                && settings.contains("labelFns.put(U.P_HERO_SECS, (v, lab) ->"), "the row writes it, the icon only reads it");
        String row = cut(settings, "private LinearLayout choice(final String title, final String subtitle, final String key,", "private View boolChoice(");
        equal(1, count(row, "putInt("), "a choice row writes only when you change it");
        truth(row.contains("indexOf(values, v, def)") && row.contains("indexOf(values, prefs.getInt(key, def), def)"),
                "a saved value the row doesn't offer reads as the default, on the row and in its list (1.8.0: the sizes go small to large)");
        truth(ordered(row, "glassMenu.show(", "prefs.edit().putInt(key, values[which]).apply();"), "written by picking an option, never by showing the row");
        String personal = cut(readSource("Profiles.java"), "static void writePersonal(", "for (String k : PERSONAL_STRING_SETS)");
        truth(personal.contains("for (String k : PERSONAL_INTS) {\n            if (src.contains(k)) dst.putInt(k, src.getInt(k, 0));\n            else dst.remove(k);"),
                "a profile without a picked speed swaps in without one");
        // The help says what it does
        truth(SettingsIndex.EVENING.help().contains("unless you picked its speed"), "Evening mode's help names the exception");
        // Rotation stays tied to More info: each countdown is armed only while it has focus
        String tick = cut(home, "private final Runnable trendTick = new Runnable() {", "private boolean spotReady()");
        truth(tick.contains("if (!started || spotBtn == null || !spotBtn.hasFocus()) return;"), "no rotation while browsing another row");
        equal(1, count(home, "private final Runnable trendTick"), "one timer");
    }

    /** A 48 x 27 picture of {@code base} with {@code paint} over the part l, t, r, b (parts of the picture). */
    private static int[] picture(int base, int paint, float l, float t, float r, float b) {
        int w = Tone.SAMPLE_W, h = Tone.SAMPLE_H;
        int[] px = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                boolean in = x >= l * w && x < r * w && y >= t * h && y < b * h;
                px[y * w + x] = in ? paint : base;
            }
        }
        return px;
    }

    /** 1.6.0: extra shade behind Home's text only where the backdrop is bright. */
    /** 1.6.0-beta.2, from the Shield checks: the title shade's edges, More from's layout, Reduced motion's shelves. */
    private static void v160Beta2Checks() throws Exception {
        // The title shade: as dark as before where the text sits, nothing at its top and right edges, no steps.
        equal(184, Tone.scrim(0f, 0f), "darkest in the bottom-left corner, as before");
        truth(Tone.oldScrim(0f, 1f) > 120f, "the old box ended about half dark along its top (the line on bright art)");
        truth(Tone.oldScrim(1f, 0f) > 30f, "and visibly dark along its right side");
        float tall = Tone.SCRIM_H_DP / (float) Tone.SCRIM_OLD_H_DP;
        int worstText = 0;
        for (int i = 0; i <= 45; i++) {
            for (int j = 0; j <= 80; j++) {
                float u = i / 100f, vOld = j / 100f;
                worstText = Math.max(worstText, Math.abs(Tone.scrim(u, vOld / tall) - Math.round(Tone.oldScrim(u, vOld))));
            }
        }
        truth(worstText <= 1, "where the title, its line and buttons sit it's as dark as before (off by " + worstText + ")");
        int worstEdge = 0;
        for (int i = 0; i <= 100; i++) {
            worstEdge = Math.max(worstEdge, Math.max(Tone.scrim(i / 100f, 1f), Tone.scrim(1f, i / 100f)));
        }
        equal(0, worstEdge, "nothing left along the top and the right edge");
        int w = Tone.SCRIM_PX_W, h = Tone.SCRIM_PX_H;
        int[] px = Tone.scrimPixels(w, h, 0x0A0C10);
        equal(w * h, px.length, "one pixel each");
        int step = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int a = px[y * w + x] >>> 24;
                if (x + 1 < w) step = Math.max(step, Math.abs(a - (px[y * w + x + 1] >>> 24)));
                if (y + 1 < h) step = Math.max(step, Math.abs(a - (px[(y + 1) * w + x] >>> 24)));
            }
        }
        // Each of its pixels is stretched (and smoothed) over about 10 screen pixels, so 10 here is under 1 per screen
        // pixel; the old box's top edge jumped about 140 in one.
        truth(step <= 10, "a smooth fade, no visible step between neighbouring pixels (largest " + step + ")");
        truth((px[0] >>> 24) <= 1 && (px[w - 1] >>> 24) <= 1 && (px[(h - 1) * w + w - 1] >>> 24) <= 1,
                "the top corners and the bottom-right corner are clear");
        truth((px[(h - 1) * w] >>> 24) >= 180, "the bottom-left corner is dark");
        equal(0x0A0C10, px[(h - 1) * w] & 0xFFFFFF, "in the shade's colour");

        String home = new String(java.nio.file.Files.readAllBytes(
                new java.io.File("launcher/src/com/vesper/home/HomeActivity.java").toPath()), java.nio.charset.StandardCharsets.UTF_8);
        truth(home.contains("Tone.scrimPixels(") && !home.contains("Orientation.BL_TR"), "Home draws the baked shade, not the old gradient box");
        truth(home.contains("V.dp(Tone.SCRIM_W_DP), V.dp(Tone.SCRIM_H_DP)"), "in the taller box the fade needs");
        // Reduced motion: the shelves and the dock fade in place
        equal(4, count(home, "* rise"), "every slide of the shelves and the dock goes through Reduced motion");
        truth(home.contains("return reducedMotion ? 0f : 1f;"), "and Reduced motion takes it to nothing");
        truth(SettingsIndex.REDUCED_MOTION.help().contains("sliding shelves"), "its help says so");
        truth(SettingsIndex.find(SettingsIndex.defs(), "shelves sliding", "shield", 3).contains(SettingsIndex.REDUCED_MOTION),
                "and Search finds it by that");

        // More from <collection>: rows as wide as their posters, the heading in capitals like More Like This
        String det = new String(java.nio.file.Files.readAllBytes(
                new java.io.File("launcher/src/com/vesper/home/DetailsSheet.java").toPath()), java.nio.charset.StandardCharsets.UTF_8);
        truth(det.contains("franchiseCol.addView(franchiseRow, new LinearLayout.LayoutParams(U.WRAP, U.WRAP));"),
                "the collection's row isn't squeezed to its heading's width");
        truth(det.contains("simGroup.addView(simRow, new LinearLayout.LayoutParams(U.WRAP, U.WRAP));"),
                "nor More Like This's beside it");
        int single = det.indexOf("franchiseCaps.setSingleLine(true);"), caps = det.indexOf("franchiseCaps.setAllCaps(true);");
        truth(single >= 0 && caps > single, "capitals set again after setSingleLine, which replaces them");
    }

    /** 1.6.0-beta.3: Codex's review of beta.2 (picture lanes, Home's card and backdrop requests, Settings focus, Details, Seal). */
    private static void v160Beta3Checks() throws Exception {
        Object home = new Object(), card = new Object();
        // 1. A newer request for a card, asked for while an older one moves between the lanes, stays (runtime, real Lane).
        Img.Lane fetch = new Img.Lane(8), decode = new Img.Lane(8);
        fetch.add("u", Img.Lane.SHOWN, waiter(home, card, "old"), "U");
        List<Img.Lane.Waiter> handed = fetch.finish(fetch.poll()); // the download is done: its waiters leave FETCH
        decode.add("v@160", Img.Lane.SHOWN, waiter(home, card, "newer"), "V"); // meanwhile the card asks for another picture
        decode.forward("u@160", Img.Lane.SHOWN, handed, "U"); // the old one arrives in DECODE
        equal("[newer]", names(decode.job("v@160").waiters), "a newer request survives the older one moving on");
        equal("[old]", names(decode.job("u@160").waiters), "the older one moves on, to be skipped when answered");
        Img.Lane d2 = new Img.Lane(8), f2 = new Img.Lane(8);
        d2.add("w@160", Img.Lane.SHOWN, waiter(home, card, "first"), "W");
        List<Img.Lane.Waiter> toFetch = d2.finish(d2.poll()); // not on the TV: on to downloading
        f2.add("x", Img.Lane.SHOWN, waiter(home, card, "second"), "X");
        f2.forward("w", Img.Lane.SHOWN, toFetch, "W");
        equal("[second]", names(f2.job("x").waiters), "and the other way, decoding to downloading");
        Img.Lane same = new Img.Lane(8);
        same.add("u@160", Img.Lane.SHOWN, waiter(home, card, "newer"), "U");
        same.forward("u@160", Img.Lane.SHOWN, handed, "U");
        equal("[newer, old]", names(same.job("u@160").waiters), "the same picture again: both wait, the newer is answered");
        same.add("y@160", Img.Lane.SHOWN, waiter(home, card, "newest"), "Y");
        truth(same.job("u@160") == null || !names(same.job("u@160").waiters).contains("newer"), "a new request still replaces older ones");

        // 2. Cards ask from their row; one taken off lets go (forget: runtime; Home's wiring: source).
        Img.Lane cap = new Img.Lane(4);
        Object[] old = new Object[6];
        for (int i = 0; i < old.length; i++) cap.add("c" + i + "@160", Img.Lane.SHOWN, waiter(home, old[i] = new Object(), "c" + i), "");
        for (Object t : old) cap.forget(t); // the row refilled: the old cards were taken off
        equal(0, cap.queued(), "work for cards taken off their row doesn't stay queued");
        equal(Img.Lane.AHEAD, Img.Lane.cardPrio(false, false, 20), "a card far along a row not laid out yet waits");
        String homeSrc = readSource("HomeActivity.java");
        String loadArt = homeSrc.substring(homeSrc.indexOf("private void loadArt("), homeSrc.indexOf("private void askArt("));
        truth(loadArt.contains("if (!iv.isAttachedToWindow()) {") && loadArt.contains("Img.cached(uri, reqW)")
                && !loadArt.contains("Img.load("), "a card not in its row yet asks for nothing but a picture in memory");
        truth(loadArt.contains("public void onViewAttachedToWindow") && loadArt.contains("askArt((ImageView) v")
                && loadArt.contains("Img.forget(v);"), "it asks once in its row, and lets go when taken off");
        truth(homeSrc.contains("Img.cancel(this); // the last profile's pictures"), "a profile switch drops the last profile's pictures");

        // 3. The backdrop through the lanes: shown only when its picture is in, the poster only after (runtime helper).
        final List<java.util.function.Consumer<String>> held = new ArrayList<>();
        final List<String> ev = new ArrayList<>();
        final List<Boolean> got = new ArrayList<>();
        HomeActivity.BackdropSource<String> slow = new HomeActivity.BackdropSource<String>() {
            public void load(String url, boolean download, java.util.function.Consumer<String> done) { ev.add("load:" + url); held.add(done); }
            public void show(String picture) { ev.add("show:" + picture); }
        };
        HomeActivity.backdropPictures("wide", "poster", true, slow, got::add);
        equal(Arrays.asList("load:wide"), ev, "nothing shows while the backdrop is on its way");
        held.get(0).accept(null);
        equal(Arrays.asList("load:wide", "load:poster"), ev, "no backdrop: then the poster is asked for");
        held.get(1).accept("poster");
        equal(Arrays.asList("load:wide", "load:poster", "show:poster"), ev, "and shown when it comes");
        equal(Arrays.asList(false), got, "the backdrop counts as missing");
        String backdrop = homeSrc.substring(homeSrc.indexOf("private void showWallpaperId("), homeSrc.indexOf("interface BackdropSource<T>"));
        truth(!backdrop.contains("Img.loadSync") && !backdrop.contains("U.IMG"), "backdrops and wallpapers no longer wait in the old picture pool");
        truth(count(backdrop, "Img.Lane.HERO, this, backdropSlot") + count(backdrop, "Img.Lane.HERO, HomeActivity.this, backdropSlot") == 2,
                "both go through the lanes first in line, a newer one replacing the older");
        truth(count(backdrop, "U.ART.execute(") == 2, "their colour and brightness are worked out on their own thread");

        // 4. Settings' focus that waits: cancelled by Back, another page and closing (runtime helper; wiring: source).
        final List<String> ran = new ArrayList<>();
        SettingsIndex.FocusLater later = new SettingsIndex.FocusLater();
        Runnable jump = later.arm(() -> ran.add("jump"));
        truth(later.waiting(), "a search jump's focus waits for the next frame");
        equal(jump, later.cancel(), "Back cancels it (and gets it to take off the queue)");
        jump.run();
        equal(0, ran.size(), "a cancelled focus does nothing even if it still runs");
        Runnable a = later.arm(() -> ran.add("a")), b = later.arm(() -> ran.add("b"));
        a.run();
        b.run();
        b.run();
        equal(Arrays.asList("b"), ran, "only the newest runs, and once");
        truth(later.cancel() == null && !later.waiting(), "nothing left waiting");
        String settings = readSource("SettingsActivity.java");
        truth(settings.contains("public void onBackPressed() {\n        cancelPendingFocus();")
                && settings.contains("protected void onDestroy() {\n        cancelPendingFocus();")
                && settings.contains("private void selectCategory(String catId, boolean focusDetail) {\n        cancelPendingFocus();"),
                "Back, another page and Settings closing cancel it");

        // 5. Details show at once; the collection follows (Franchise.same: runtime; the order: source).
        Streaming.Collection c1 = new Streaming.Collection(), c2 = new Streaming.Collection();
        c1.heading = c2.heading = "More from Dune";
        Nuvio.Item i1 = new Nuvio.Item(), i2 = new Nuvio.Item();
        i1.tmdbId = i2.tmdbId = 438631;
        i1.title = i2.title = "Dune";
        c1.films.add(i1);
        c2.films.add(i2);
        c1.notes.add(null);
        c2.notes.add(null);
        truth(Streaming.Franchise.same(c1, c2), "the same row twice: nothing is redrawn");
        c2.notes.set(0, "2026");
        truth(!Streaming.Franchise.same(c1, c2), "a changed note is new");
        truth(!Streaming.Franchise.same(null, c1) && Streaming.Franchise.same(null, null), "none, then one: new");
        String det = readSource("DetailsSheet.java");
        int shown = det.indexOf("applyDetails(it, d, saved, token);"), net = det.indexOf("Streaming.tmdbCollection(app, d.collectionId, d.collectionName, it.tmdbId);");
        truth(shown > 0 && net > shown, "the details are posted before the collection is asked for over the network");
        truth(det.contains("Streaming.tmdbCollection(app, d.collectionId, d.collectionName, it.tmdbId, true)"),
                "with the copy already on the TV, however old");

        // 6. Locked backups: sizes before decoding, a lower ceiling on rounds (runtime).
        equal(24, Backup.Seal.base64Chars(Backup.Seal.SALT_BYTES), "a salt is 24 base64 characters");
        equal(16, Backup.Seal.base64Chars(Backup.Seal.IV_BYTES), "an IV is 16");
        truth(Backup.Seal.MAX_ITERATIONS <= 4 * Backup.Seal.ITERATIONS, "a changed file can ask for at most about 3x a new backup's rounds");
        java.security.SecureRandom rnd = new java.security.SecureRandom();
        Backup.Seal.Box ok = Backup.Seal.seal("{\"k\":\"v\"}", "correct horse".toCharArray(), rnd, Backup.Seal.MIN_ITERATIONS);
        truth(throwsDamaged(new Backup.Seal.Box(ok.iterations, ok.salt + "AAAA", ok.iv, ok.data), "correct horse"), "a longer salt is refused");
        truth(throwsDamaged(new Backup.Seal.Box(ok.iterations, ok.salt, null, ok.data), "correct horse"), "a missing IV is refused");
        StringBuilder huge = new StringBuilder(Backup.Seal.MAX_SEALED_CHARS + 4);
        while (huge.length() <= Backup.Seal.MAX_SEALED_CHARS) huge.append("AAAA");
        truth(throwsDamaged(new Backup.Seal.Box(ok.iterations, ok.salt, ok.iv, huge.toString()), "correct horse"),
                "an oversized locked part is refused before it's decoded");
        truth(throwsDamaged(new Backup.Seal.Box(Backup.Seal.MAX_ITERATIONS + 1, ok.salt, ok.iv, ok.data), "correct horse"),
                "and too many rounds before any work");
        equal("{\"k\":\"v\"}", Backup.Seal.open(ok, "correct horse".toCharArray()), "a good one still opens");
    }

    /** 1.6.0-beta.4: Home steps back while Settings is open (source checks: it's all Android views). */
    private static void v160Beta4Checks() throws Exception {
        String home = readSource("HomeActivity.java");
        equal(count(home, "SettingsActivity.class"), count(home, "openSettings(new Intent(") + count(home, "openSettings(i);"),
                "Home opens Settings only through openSettings, which first fades Home's own layer");
        String open = home.substring(home.indexOf("private void openSettings(Intent i) {"), home.indexOf("private void fadeUi(boolean in) {"));
        truth(open.indexOf("fadeUi(false);") < open.indexOf("startActivity(i);") && open.contains("settingsOver = false;\n            fadeUi(true);"),
                "faded as Settings opens; back at once if it can't open");
        truth(open.contains("U.MAIN.postDelayed(settingsDidntOpen, 1500);"), "and back if Home was never left");
        String resume = home.substring(home.indexOf("@Override protected void onResume() {"));
        resume = resume.substring(0, resume.indexOf("\n    }\n")); // onResume alone (Codex: the old cut ran on into settingsDidntOpen)
        truth(resume.contains("if (settingsOver) {") && resume.contains("else fadeUi(true);") && !resume.contains("fadeUi(false)"),
                "back on Home, its own things return");
        truth(home.contains("if (settingsOver) ui.setAlpha(0f);"), "a rebuild behind Settings (theme, layout) stays out of its way");
        truth(home.contains("ui.animate().alpha(settingsOver ? 0f : 1f)"), "so does the art frame ending behind it");
        truth(home.contains("if (reducedMotion) { ui.setAlpha(in ? 1f : 0f); return; }"), "Reduced motion: in or out at once");
        String fade = home.substring(home.indexOf("private void fadeUi(boolean in) {"));
        fade = fade.substring(0, fade.indexOf("\n    }\n"));
        truth(!fade.contains("setVisibility"), "only faded, never hidden: the focused card keeps its focus for the return");
    }

    /** 1.6.0-beta.5: Codex's review of beta.4 (wallpaper slot, More from's thread, the art frame behind Settings, tile art). */
    private static void v160Beta5Checks() throws Exception {
        String home = readSource("HomeActivity.java");
        // 1. A film backdrop that waited out its 420 ms doesn't take a wallpaper's place (source: Android timing)
        String backdrop = home.substring(home.indexOf("private void showBackdrop("), home.indexOf("private final Object backdropSlot"));
        truth(backdrop.contains("if (token != heroToken || wallpaperMode()) return;")
                && backdrop.indexOf("wallpaperMode()") < backdrop.indexOf("backdropPictures("),
                "a delayed film backdrop asks for nothing once wallpapers are on");

        // 2. The art frame: only with Home itself in front (runtime) and wired in (source)
        long idle = 6 * 60000L;
        truth(HomeActivity.ambientDue(false, false, true, false, 5, idle), "idle on Home: the art frame starts");
        truth(!HomeActivity.ambientDue(false, false, false, false, 5, idle), "Home paused (something over it): it doesn't");
        truth(!HomeActivity.ambientDue(false, false, true, true, 5, idle), "Settings over Home: it doesn't");
        truth(!HomeActivity.ambientDue(false, false, true, false, 5, 4 * 60000L), "not idle long enough: it doesn't");
        truth(!HomeActivity.ambientDue(false, false, true, false, 0, idle), "switched off: it doesn't");
        truth(!HomeActivity.ambientDue(false, true, true, false, 5, idle), "What's new open: it waits");
        truth(!HomeActivity.ambientDue(true, false, true, false, 5, idle), "already on: not again");
        String tick = home.substring(home.indexOf("private final Runnable idleTick"));
        tick = tick.substring(0, tick.indexOf("U.MAIN.postDelayed(this, 10000);"));
        truth(tick.contains("if (ambientDue(ambient, reading, resumed, settingsOver, mins,") && count(tick, "enterAmbient()") == 1,
                "the idle timer asks ambientDue");
        String resume = home.substring(home.indexOf("@Override protected void onResume() {"));
        resume = resume.substring(0, resume.indexOf("\n    }\n"));
        truth(resume.contains("if (ambient) exitAmbient(true);"), "back from Settings with the art frame up: it ends");

        // 3. More from's network copy on its own thread, never one of U.IO's (source: needs Android and the network)
        String det = readSource("DetailsSheet.java");
        int worker = det.indexOf("U.IO.execute(() -> {"), more = det.indexOf("admit(U.MAIN::post, () -> token == loadToken && open, MORE, () -> {");
        int net = det.indexOf("Streaming.tmdbCollection(app, d.collectionId, d.collectionName, it.tmdbId);");
        truth(worker > 0 && more > worker && net > more, "the collection's network request runs on MORE, after the details");
        truth(det.contains("static final java.util.concurrent.ExecutorService MORE = newestOnly();"),
                "one thread: at most one stuck request, the rest skip once their title is gone");
        String moreTask = det.substring(more, net);
        truth(moreTask.contains("if (token != loadToken || !open) return;"), "a refresh for a title no longer shown is skipped");

        // 4. Same row: the picture the tile shows counts (runtime)
        Nuvio.Item p = new Nuvio.Item();
        p.poster = "p";
        equal("p", p.tileArt(), "a tile shows the poster");
        p.thumb = "t";
        equal("t", p.tileArt(), "the card's picture before it");
        p.posterTall = "tall";
        equal("tall", p.tileArt(), "and the tall poster first");
        p.posterTall = "";
        equal("t", p.tileArt(), "an empty tall poster doesn't count");
        Streaming.Collection a = new Streaming.Collection(), b = new Streaming.Collection();
        a.heading = b.heading = "More from Dune";
        Nuvio.Item x = new Nuvio.Item(), y = new Nuvio.Item();
        x.tmdbId = y.tmdbId = 438631;
        x.title = y.title = "Dune";
        x.poster = y.poster = "same-wide";
        x.posterTall = "old-tall";
        y.posterTall = "new-tall";
        a.films.add(x);
        b.films.add(y);
        a.notes.add(null);
        b.notes.add(null);
        truth(!Streaming.Franchise.same(a, b), "only the tall poster changed: the row is redrawn");
        y.posterTall = "old-tall";
        y.poster = "other-wide";
        truth(Streaming.Franchise.same(a, b), "a picture the tile doesn't show changed: nothing to redraw");
        truth(det.contains("String artUrl = rec.tileArt();"), "the tile and the comparison use the same picture");
    }

    /** A fault whose stack passes through the given classes (innermost first). */
    private static Throwable faultIn(String... classes) {
        Throwable t = new IllegalStateException("test");
        StackTraceElement[] st = new StackTraceElement[classes.length];
        for (int i = 0; i < classes.length; i++) st[i] = new StackTraceElement(classes[i], "m", "F.java", 1);
        t.setStackTrace(st);
        return t;
    }

    private static void v160CrashGuardChecks() throws Exception {
        final int v = 105995;
        final long min = 60_000L, t0 = 1_800_000_000_000L;
        CrashGuard.Tally none = CrashGuard.Tally.EMPTY;

        // 1. The tally: three stops within five minutes hold Home back, anything less doesn't
        CrashGuard.Tally one = none.afterCrash(t0, v), two = one.afterCrash(t0 + 2000, v), three = two.afterCrash(t0 + 4000, v);
        truth(!one.holds(v) && !two.holds(v), "one or two stops: Home starts as usual");
        truth(three.holds(v), "three stops in a row: Home is held back");
        equal(3, CrashGuard.LIMIT, "three stops");
        equal(5 * min, CrashGuard.WINDOW_MS, "within five minutes");
        CrashGuard.Tally daily = none.afterCrash(t0, v).afterCrash(t0 + 6 * min, v).afterCrash(t0 + 12 * min, v);
        truth(!daily.holds(v), "stops more than five minutes apart never add up");
        equal(1, daily.times.length, "an old stop is forgotten");
        CrashGuard.Tally sliding = none.afterCrash(t0, v).afterCrash(t0 + 4 * min, v).afterCrash(t0 + 8 * min, v);
        truth(!sliding.holds(v), "the first of three had aged out");
        truth(sliding.afterCrash(t0 + 8 * min + 30_000, v).holds(v), "three within the last five minutes: held");
        CrashGuard.Tally edge = none.afterCrash(t0, v).afterCrash(t0 + 1, v).afterCrash(t0 + CrashGuard.WINDOW_MS, v);
        truth(edge.holds(v), "exactly five minutes still counts");
        truth(!none.afterCrash(t0, v).afterCrash(t0 + 1, v).afterCrash(t0 + CrashGuard.WINDOW_MS + 1, v).holds(v), "a moment longer doesn't");
        CrashGuard.Tally back = none.afterCrash(t0, v).afterCrash(t0 + 1000, v).afterCrash(t0 - 3_600_000L, v);
        truth(!back.holds(v), "the TV's clock was set back: stops 'in the future' don't count");
        equal(1, back.times.length, "only the stop that just happened is kept");
        truth(three.afterCrash(t0 + 60 * min, v).holds(v), "held stays held, however long until the next stop");
        equal(3, three.afterCrash(t0 + 5000, v).afterCrash(t0 + 6000, v).times.length, "never more than three times kept");

        // 2. A hold belongs to one version: an update gets its own tries
        truth(!three.holds(v + 5), "another version isn't held");
        truth(!three.holds(0) && !none.holds(0), "no version, no hold");
        CrashGuard.Tally updated = three.afterCrash(t0 + 10 * min, v + 5);
        truth(!updated.holds(v + 5) && !updated.holds(v), "the new version's first stop: the old hold is gone, no new one yet");
        truth(three.afterCrash(t0 + 5000, v + 5).holds(v + 5), "but three in a row are three in a row, across an update too");

        // 3. "Try Vesper again" is one try
        CrashGuard.Tally trial = CrashGuard.Tally.onProbation(t0);
        truth(!trial.holds(v), "Try again: Home may start");
        truth(trial.afterCrash(t0 + 3000, v).holds(v), "it stops again at once: held again after one stop");
        truth(!trial.afterCrash(t0 + 6 * min, v).holds(v), "it ran for more than five minutes: a later stop is a first one");
        truth(CrashGuard.Tally.held(t0, v).holds(v) && !CrashGuard.Tally.held(t0, v).holds(v + 1), "the ADB test hold is a real one");

        // 4. The file: what's written is read back, anything else is an empty tally
        CrashGuard.Tally again = CrashGuard.Tally.parse(three.format());
        truth(again.holds(v) && java.util.Arrays.equals(three.times, again.times), "written and read back the same");
        equal("2 0 0", none.format(), "an empty tally");
        truth(CrashGuard.Tally.parse(two.format()).afterCrash(t0 + 5000, v).holds(v), "the count carries on across a restart");
        for (String bad : new String[] {null, "", "   ", "x", "2", "2 0", "1 0 5", "1 " + v + " 5 6 7", "3 0 0 5", "2 x 0 5", "2 0 x 5",
                "2 0 0 x", "2 -4 0 5", "2 0 -2 5", "2 0 0 -5", "2 0 0 5 9999999999999999999999"}) {
            CrashGuard.Tally t = CrashGuard.Tally.parse(bad);
            truth(t.times.length == 0 && !t.holds(v) && !t.holds(0), "an unreadable tally is an empty one: " + bad);
        }
        CrashGuard.Tally many = CrashGuard.Tally.parse("2 0 0 1 2 3 4 5");
        truth(many.times.length == 3 && many.times[0] == 3 && many.times[2] == 5, "a longer file: the newest three");
        equal(v, CrashGuard.Tally.parse(" 2 " + v + " 0 7 \n").heldVersion, "spaces and a line end don't matter");

        // 5. Whose fault: Home's when Home is up, or when it came out of Home's own code
        String home = "com.vesper.home.HomeActivity";
        truth(CrashGuard.fromHome(faultIn("android.view.View", home, "android.app.Activity")), "through Home's code");
        truth(CrashGuard.fromHome(faultIn(home + "$1")) && CrashGuard.fromHome(faultIn(home + "$$ExternalSyntheticLambda3")),
                "through one of Home's inner classes");
        truth(!CrashGuard.fromHome(faultIn(home + "Helper", "com.vesper.home.SettingsActivity", "com.vesper.home.Img$Lane")),
                "another screen or class isn't Home");
        Throwable wrapped = new RuntimeException("Unable to start activity", faultIn("com.vesper.home.V", home));
        wrapped.setStackTrace(new StackTraceElement[] {new StackTraceElement("android.app.ActivityThread", "performLaunchActivity", "ActivityThread.java", 1)});
        truth(CrashGuard.fromHome(wrapped), "Android's wrapper around a fault in Home's onCreate");
        truth(!CrashGuard.fromHome(null) && !CrashGuard.fromHome(faultIn()), "nothing to read: not Home's");
        truth(CrashGuard.counts(true, faultIn("com.vesper.home.Img")), "Home in front: any stop is Home's");
        truth(!CrashGuard.counts(false, faultIn("com.vesper.home.SettingsActivity")), "Home not in front, Settings at fault: not Home's");
        truth(CrashGuard.counts(false, faultIn(home)), "Home not in front yet, its own code at fault: Home's");

        // 5b. One line for a bug report: kind and place, never the message
        Throwable secret = new IllegalArgumentException("token=abc123 for Jane at https://example.invalid/x");
        secret.setStackTrace(new StackTraceElement[] {new StackTraceElement("org.json.JSONObject", "get", "JSONObject.java", 7),
                new StackTraceElement("com.vesper.home.Streaming", "parse", "Streaming.java", 88)});
        equal("IllegalArgumentException at Streaming.parse:88", CrashGuard.where(secret), "the first of Vesper's frames");
        truth(!CrashGuard.where(secret).contains("abc123") && !CrashGuard.where(secret).contains("Jane")
                && !CrashGuard.where(secret).contains("example"), "nothing of the message is kept");
        equal("IllegalArgumentException at Streaming.parse:88", CrashGuard.where(new RuntimeException("Unable to start: token=abc123", secret)),
                "under Android's wrapper: the cause, and still no message");
        equal("IllegalStateException at java.lang.Thread.m:1", CrashGuard.where(faultIn("java.lang.Thread", "android.os.Handler")),
                "no frame of Vesper's: where it started");
        equal("IllegalStateException", CrashGuard.where(faultIn()), "no frames at all: the kind");
        equal("", CrashGuard.where(null), "nothing to describe");
        Throwable odd = new IllegalStateException("x");
        odd.setStackTrace(new StackTraceElement[] {new StackTraceElement("com.vesper.home.Wei\u00dfe\nZeile", "m\"<init>", null, -1)});
        equal("IllegalStateException at Wei?e?Zeile.m?<init>", CrashGuard.where(odd), "one plain line, no line number when there's none");
        StringBuilder longName = new StringBuilder("com.vesper.home.");
        for (int i = 0; i < 40; i++) longName.append("VeryLongName");
        truth(CrashGuard.where(faultIn(longName.toString())).length() == CrashGuard.NOTE_MAX, "never longer than the limit");
        equal("", CrashGuard.tidy(null), "no note");
        CrashGuard.Tally noted = none.afterCrash(t0, v, "NullPointerException at HomeActivity.buildUi:1234");
        equal("2 0 0 " + t0 + "\nNullPointerException at HomeActivity.buildUi:1234", noted.format(), "the note is the file's second line");
        equal(noted.note, CrashGuard.Tally.parse(noted.format()).note, "and comes back from it");
        equal("a?b?c", CrashGuard.Tally.parse("2 0 0 5\na\u0007b\nc").note, "a note read from a file is tidied too: one plain line");
        equal("", CrashGuard.Tally.parse("2 0 0 5").note, "a file without a note has none");
        equal("", noted.afterCrash(t0 + 1, v).note, "a stop without a place clears the old one");
        truth(CrashGuard.passedThrough(faultIn("com.vesper.home.SafeActivity$1"), "com.vesper.home.SafeActivity")
                && !CrashGuard.passedThrough(faultIn(home), "com.vesper.home.SafeActivity"), "the plain screen's own code is told apart");

        // 6. The handler: notes the stop, always hands on to Android's own, never throws itself
        java.io.File dir = java.nio.file.Files.createTempDirectory("vesper-guard").toFile();
        java.io.File file = new java.io.File(dir, "crash_guard");
        final long[] clock = {t0};
        final java.util.List<Throwable> handedOn = new java.util.ArrayList<>();
        Thread.UncaughtExceptionHandler android = (thread, error) -> handedOn.add(error);
        // each stop is its own process, with its own handler (install), as on the TV
        java.util.function.Supplier<Thread.UncaughtExceptionHandler> process = () -> CrashGuard.handler(file, v, 0L, () -> clock[0], android);
        try {
            truth(CrashGuard.read(file).times.length == 0, "no file yet: an empty tally");
            CrashGuard.homeUp(HOME_COPY, false);
            Throwable elsewhere = faultIn("com.vesper.home.SettingsActivity");
            process.get().uncaughtException(Thread.currentThread(), elsewhere);
            truth(!file.exists(), "a stop with Home not in front writes nothing");
            truth(handedOn.size() == 1 && handedOn.get(0) == elsewhere, "and still reaches Android's own handler");
            process.get().uncaughtException(Thread.currentThread(), faultIn(home));
            equal(1, CrashGuard.read(file).times.length, "a fault in Home's own code is noted");
            CrashGuard.homeUp(HOME_COPY, true);
            clock[0] += 2000;
            process.get().uncaughtException(Thread.currentThread(), faultIn("java.lang.Thread"));
            truth(!CrashGuard.read(file).holds(v), "two stops: not held yet");
            clock[0] += 2000;
            process.get().uncaughtException(Thread.currentThread(), new OutOfMemoryError("test"));
            truth(CrashGuard.read(file).holds(v), "the third stop with Home in front: held, in the file");
            equal(4, handedOn.size(), "every stop reached Android's own handler");
            truth(file.length() < 200, "the file stays small: three times and one short line");

            // a file that can't be written (a folder in its place), and no handler behind ours
            java.io.File blocked = new java.io.File(dir, "blocked");
            truth(blocked.mkdir(), "test setup");
            handedOn.clear();
            CrashGuard.handler(blocked, v, 0L, () -> clock[0], android).uncaughtException(Thread.currentThread(), faultIn(home));
            equal(1, handedOn.size(), "noting it failed: the stop still reaches Android's handler");
            CrashGuard.handler(blocked, v, 0L, () -> { throw new IllegalStateException("clock"); }, android)
                    .uncaughtException(Thread.currentThread(), faultIn(home));
            equal(2, handedOn.size(), "whatever goes wrong inside ours");
            CrashGuard.handler(file, v, 0L, () -> clock[0], null).uncaughtException(Thread.currentThread(), faultIn(home));
            truth(CrashGuard.read(blocked).times.length == 0, "a folder isn't a tally");

            // Android's own handler is called once, and what it throws is its own
            final int[] calls = {0};
            Thread.UncaughtExceptionHandler throwing = (thread, error) -> { calls[0]++; throw new IllegalStateException("android's"); };
            boolean cameOut = false;
            try {
                CrashGuard.handler(file, v, 0L, () -> clock[0], throwing).uncaughtException(Thread.currentThread(), faultIn(home));
            } catch (IllegalStateException expected) {
                cameOut = "android's".equals(expected.getMessage());
            }
            truth(cameOut && calls[0] == 1, "Android's handler runs once, outside ours' safety net");

            // a fault in the plain screen itself: never a trap, everything is forgotten
            truth(CrashGuard.read(file).holds(v), "test setup: held");
            process.get().uncaughtException(Thread.currentThread(), faultIn("android.widget.TextView", "com.vesper.home.SafeActivity"));
            truth(!file.exists(), "the plain screen stopped: the hold is dropped so Home gets its tries back");
            process.get().uncaughtException(Thread.currentThread(), faultIn("com.vesper.home.SafeActivity$1", home));
            truth(!file.exists(), "and that stop isn't counted against Home either");

            // where it happened is kept with the stop, and replaced by the next one
            Throwable npe = new NullPointerException("https://example.invalid/secret?key=abc");
            npe.setStackTrace(new StackTraceElement[] {new StackTraceElement("android.view.View", "draw", "View.java", 9),
                    new StackTraceElement(home, "buildUi", "HomeActivity.java", 1234)});
            process.get().uncaughtException(Thread.currentThread(), npe);
            equal("NullPointerException at HomeActivity.buildUi:1234", CrashGuard.read(file).note, "kind and place, read back from the file");
            process.get().uncaughtException(Thread.currentThread(), faultIn("com.vesper.home.Img$Lane"));
            equal("IllegalStateException at Img$Lane.m:1", CrashGuard.read(file).note, "the newest stop's place replaces it");

            // junk in the file
            java.nio.file.Files.write(file.toPath(), new byte[4096]);
            truth(CrashGuard.read(file).times.length == 0 && !CrashGuard.read(file).holds(v), "a damaged file: an empty tally");
            CrashGuard.write(file, CrashGuard.Tally.onProbation(clock[0]));
            clock[0] += 1000;
            process.get().uncaughtException(Thread.currentThread(), faultIn(home));
            truth(CrashGuard.read(file).holds(v), "Try again, then one stop: held again, through the file");
        } finally {
            CrashGuard.homeUp(HOME_COPY, false);
            file.delete();
            new java.io.File(dir, "blocked").delete();
            dir.delete();
        }

        // 7. Wired in (source: these are Android's own calls)
        String manifest = new String(java.nio.file.Files.readAllBytes(new java.io.File("launcher/AndroidManifest.xml").toPath()),
                java.nio.charset.StandardCharsets.UTF_8);
        truth(manifest.contains("<application\n        android:name=\".App\""), "the guard's Application class is the app's");
        String safeEntry = manifest.substring(manifest.indexOf("android:name=\".SafeActivity\""));
        safeEntry = safeEntry.substring(0, safeEntry.indexOf("/>"));
        truth(safeEntry.contains("android:exported=\"false\""), "only Vesper can open the plain screen");
        String app = readSource("App.java");
        truth(app.contains("try {\n            CrashGuard.install(this);\n        } catch (Throwable ignored) {"),
                "putting the guard in place can't stop Vesper itself");
        String guard = readSource("CrashGuard.java");
        String handler = guard.substring(guard.indexOf("static Thread.UncaughtExceptionHandler handler("), guard.indexOf("static synchronized void install("));
        truth(handler.indexOf("} catch (Throwable ignored) {") < handler.indexOf("next.uncaughtException(thread, error);"),
                "Android's handler runs outside ours' try: its own errors stay its own");
        truth(guard.contains("Thread.getDefaultUncaughtExceptionHandler()"), "Android's own handler is kept behind ours");

        String homeSrc = readSource("HomeActivity.java");
        String create = homeSrc.substring(homeSrc.indexOf("@Override protected void onCreate(Bundle b) {"));
        create = create.substring(0, create.indexOf("V.init(this);"));
        int stray = create.indexOf("if (strayCopy()) return;"), held = create.indexOf("if (heldBack()) return;"),
                up = create.indexOf("CrashGuard.homeUp(this, true);"), init = create.indexOf("U.init(this);");
        truth(stray > 0 && stray < held && held < up && up < init, "Home checks the hold before it sets anything up");
        String heldBack = homeSrc.substring(homeSrc.indexOf("private boolean heldBack() {"));
        heldBack = heldBack.substring(0, heldBack.indexOf("\n    }\n"));
        truth(heldBack.contains("if (!CrashGuard.holds(this)) return false;") && heldBack.contains("SafeActivity.class")
                && heldBack.contains("Intent.FLAG_ACTIVITY_CLEAR_TOP") && heldBack.contains("Intent.FLAG_ACTIVITY_SINGLE_TOP")
                && heldBack.contains("return false; // no plain screen") && heldBack.contains("finish();"),
                "held: the one plain screen opens and this Home closes; if it can't open, Home goes on");
        String destroy = homeSrc.substring(homeSrc.indexOf("@Override protected void onDestroy() {"));
        truth(destroy.startsWith("@Override protected void onDestroy() {\n        super.onDestroy();\n        CrashGuard.homeUp(this, false);")
                && destroy.indexOf("if (heldBack) return;") < destroy.indexOf("Screens.clearOnNoneShown(noneShown);"),
                "a Home that stepped aside runs none of Home's teardown (only its guard mark is cleared)");
        String resume = homeSrc.substring(homeSrc.indexOf("@Override protected void onResume() {"), homeSrc.indexOf("@Override protected void onPause() {"));
        String pause = homeSrc.substring(homeSrc.indexOf("@Override protected void onPause() {"), homeSrc.indexOf("@Override protected void onStop() {"));
        String stop = homeSrc.substring(homeSrc.indexOf("@Override protected void onStop() {"));
        truth(resume.contains("CrashGuard.homeUp(this, true);") && pause.contains("CrashGuard.homeUp(this, false);")
                && stop.substring(0, 200).contains("CrashGuard.homeUp(this, false);"), "Home says when it's in front and when it isn't");
        equal(2, count(homeSrc, "CrashGuard.homeUp(this, true);"), "starting and in front, nowhere else");
        equal(0, count(homeSrc, "CrashGuard.homeUp(true)") + count(homeSrc, "CrashGuard.homeUp(false)"), "always as this copy of Home");

        // 8. The plain screen stands on Android alone
        String safe = readSource("SafeActivity.java");
        String safeCode = safe.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\n]*", "");
        java.util.regex.Matcher own = java.util.regex.Pattern.compile("\\b([A-Z][A-Za-z]*)\\.(?:[a-z]\\w*\\(|[A-Z_]{2,}\\b|class\\b)").matcher(safeCode);
        java.util.Set<String> used = new java.util.TreeSet<>();
        java.util.Set<String> vesper = new java.util.HashSet<>();
        for (java.io.File f : new java.io.File("launcher/src/com/vesper/home").listFiles()) {
            if (f.getName().endsWith(".java")) vesper.add(f.getName().replace(".java", ""));
        }
        while (own.find()) if (vesper.contains(own.group(1))) used.add(own.group(1));
        equal("[CrashGuard, SettingsActivity]", used.toString(), "the plain screen uses the guard and opens Settings, nothing else of Vesper");
        truth(!safeCode.contains("Tr.") && !java.util.regex.Pattern.compile("getString\\(R\\.string\\.\\w+,").matcher(safeCode).find()
                && count(safeCode, "getString(R.string.") >= 10, "its texts through Android's own getString, nothing filled in (a bad translation can't stop it)");
        truth(!safeCode.contains("getSharedPreferences") && !safeCode.contains("java.net") && !safeCode.contains("Bitmap")
                && !safeCode.contains("getFilesDir"), "no saved settings, no network, no pictures");
        truth(safeCode.contains("new Intent(this, SettingsActivity.class)"), "Settings by class literal: that doesn't load it");
        truth(safe.contains("@Override protected void onResume() {\n        super.onResume();\n        if (!CrashGuard.holds(this)) goHome();"),
                "no longer held (an update): the plain screen makes way for Home");
        truth(safe.contains("CrashGuard.release(this);\n        goHome();"), "Try Vesper again: release, then Home");
        truth(safe.contains("@Override public void onBackPressed() {}"), "Back has nowhere to go from a home screen");
        truth(safe.contains("getString(R.string.safe_bug_report) + \" \" + reportLine()") && safe.contains("CrashGuard.lastNote(this)"),
                "the plain screen shows the version and where Home stopped");

        // 9. The ADB test switch answers before anything saved is read
        String config = readSource("ConfigReceiver.java");
        truth(config.indexOf("intent.getStringExtra(\"crash_guard\")") > 0
                && config.indexOf("intent.getStringExtra(\"crash_guard\")") < config.indexOf("U.prefs(context)"),
                "crash_guard over ADB is handled before settings are opened");
        truth(manifest.contains("android:name=\".ConfigReceiver\"\n            android:exported=\"true\"\n            android:permission=\"android.permission.DUMP\""),
                "and only the shell can send it");
    }

    /** 1.6.0-beta.6: Vesper settings over the plain screen. Settings is see-through glass, so the plain screen steps aside. */
    private static void v160Beta6Checks() throws Exception {
        String safe = readSource("SafeActivity.java");
        String code = safe.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\n]*", "");
        truth(code.contains("button(getString(R.string.hm_settings), v -> openSettings())"), "the Vesper settings button goes through openSettings");
        truth(code.contains("button(getString(R.string.safe_android_settings), v -> open(new Intent(android.provider.Settings.ACTION_SETTINGS)))"),
                "Android settings is opaque: the plain screen stays as it is");
        int at = code.indexOf("private void openSettings() {");
        truth(at > 0, "openSettings exists");
        String open = code.substring(at, code.indexOf("\n    }\n", at));
        int hide = open.indexOf("content.setAlpha(0f);"), start = open.indexOf("open(new Intent(this, SettingsActivity.class))");
        truth(hide > 0 && start > hide, "the content is hidden before Settings starts (no frame of text under the glass)");
        int failed = open.indexOf("if (!open(new Intent(this, SettingsActivity.class))) {");
        truth(failed > 0 && open.indexOf("content.setAlpha(1f);", failed) > failed
                && open.indexOf("content.setAlpha(1f);", failed) < open.indexOf("return;", failed),
                "Settings couldn't be started: the content comes straight back");
        truth(open.contains("content.postDelayed(() -> { if (resumed) content.setAlpha(1f); }, 1500);"),
                "Settings never came to the front (still resumed a moment later): the content comes back");
        int r = code.indexOf("protected void onResume() {");
        String resume = code.substring(r, code.indexOf("\n    }\n", r));
        truth(resume.contains("resumed = true;") && resume.contains("content.setAlpha(1f);"), "back in front: the content shows again");
        int p = code.indexOf("protected void onPause() {");
        truth(p > 0 && code.substring(p, code.indexOf("\n    }\n", p)).contains("resumed = false;"), "paused: the fallback knows Settings is up");
        truth(!code.contains("content.setVisibility("), "alpha, not visibility: hiding the views would take focus off the button");
        truth(code.contains("content = col;"), "content is everything but the plain background");
    }

    /** An object of {@code c} made without running its constructor (Android's are stubs on the host). */
    private static <T> T bare(Class<T> c) throws Exception {
        java.lang.reflect.Field f = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe");
        f.setAccessible(true);
        Object unsafe = f.get(null);
        return c.cast(unsafe.getClass().getMethod("allocateInstance", Class.class).invoke(unsafe, c));
    }

    /** The plain screen with Android's side replaced: records what goHome asks of Android, in order. */
    static class SafeDouble extends SafeActivity {
        java.util.List<String> did;
        android.content.Intent home, started;
        @Override android.content.Intent homeIntent() { return home; }
        @Override public void startActivity(android.content.Intent i) { did.add("start"); started = i; }
        @Override public void finish() { did.add("finish"); }
        @Override public boolean isFinishing() { return false; }
    }

    /** Codex's review of beta.8 (1.6.0-beta.9). */
    private static void v160Beta9Checks() throws Exception {
        // 1. More from: a late worker for an older title can't push out the refresh of the one on screen (Codex's P2)
        for (boolean lateAfter : new boolean[] {true, false}) {
            java.util.concurrent.ThreadPoolExecutor more = DetailsSheet.newestOnly();
            java.util.concurrent.ExecutorService main = java.util.concurrent.Executors.newSingleThreadExecutor(); // the main thread
            try {
                final java.util.concurrent.atomic.AtomicInteger onScreen = new java.util.concurrent.atomic.AtomicInteger(1);
                final java.util.concurrent.CountDownLatch hold = new java.util.concurrent.CountDownLatch(1), running = new java.util.concurrent.CountDownLatch(1);
                final java.util.List<Integer> fetched = java.util.Collections.synchronizedList(new java.util.ArrayList<Integer>());
                more.execute(() -> { running.countDown(); try { hold.await(); } catch (InterruptedException ignored) {} });
                truth(running.await(5, java.util.concurrent.TimeUnit.SECONDS), "test setup: a slow request is running");
                Runnable a = () -> { if (onScreen.get() == 1) fetched.add(1); }, b = () -> { if (onScreen.get() == 2) fetched.add(2); };
                final Thread mainThread = main.submit(Thread::currentThread).get();
                final java.util.List<Thread> checkedOn = java.util.Collections.synchronizedList(new java.util.ArrayList<Thread>());
                if (!lateAfter) DetailsSheet.admit(main, () -> { checkedOn.add(Thread.currentThread()); return onScreen.get() == 1; }, more, a); // A in time
                main.submit(() -> onScreen.set(2)).get(); // B comes on screen
                DetailsSheet.admit(main, () -> { checkedOn.add(Thread.currentThread()); return onScreen.get() == 2; }, more, b);
                if (lateAfter) DetailsSheet.admit(main, () -> { checkedOn.add(Thread.currentThread()); return onScreen.get() == 1; }, more, a); // A's worker was late
                main.submit(() -> {}).get();
                truth(checkedOn.size() == 2 && checkedOn.get(0) == mainThread && checkedOn.get(1) == mainThread,
                        "whether it's still the title on screen is asked on the main thread, where that changes");
                equal(1, more.getQueue().size(), "one waiting");
                hold.countDown();
                more.shutdown();
                truth(more.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS), "test setup: done");
                equal(java.util.Arrays.asList(2), new java.util.ArrayList<>(fetched),
                        lateAfter ? "A's worker late: A isn't let in, B's refresh runs" : "A in time: B takes its place and runs");
            } finally {
                more.shutdownNow();
                main.shutdownNow();
            }
        }
        // for comparison, the way beta.8 let it in (straight from the worker): the late A pushes B out
        java.util.concurrent.ThreadPoolExecutor old = DetailsSheet.newestOnly();
        try {
            final java.util.concurrent.CountDownLatch hold = new java.util.concurrent.CountDownLatch(1), running = new java.util.concurrent.CountDownLatch(1);
            final java.util.List<Integer> fetched = java.util.Collections.synchronizedList(new java.util.ArrayList<Integer>());
            old.execute(() -> { running.countDown(); try { hold.await(); } catch (InterruptedException ignored) {} });
            truth(running.await(5, java.util.concurrent.TimeUnit.SECONDS), "test setup: a slow request is running");
            old.execute(() -> fetched.add(2));
            old.execute(() -> { /* A: skipped, its title is gone */ });
            hold.countDown();
            old.shutdown();
            truth(old.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS), "test setup: done");
            truth(fetched.isEmpty(), "the case Codex found: let in from the worker, B's refresh is lost");
        } finally {
            old.shutdownNow();
        }
        String det = readSource("DetailsSheet.java").replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\n]*", "");
        truth(det.contains("admit(U.MAIN::post, () -> token == loadToken && open, MORE, () -> {"), "the refresh is let in from the main thread");
        equal(0, count(det, "MORE.execute("), "and nowhere straight from a worker");

        // 2. The start of the TV: Android's count, read once per process, never guessed (Codex's P3)
        equal(17L, CrashGuard.bootCount(() -> 17), "the count Android has");
        equal(18L, CrashGuard.bootCount(() -> 18), "the next start is another one");
        equal(0L, CrashGuard.bootCount(() -> 0), "0 is a count too");
        equal(CrashGuard.UNKNOWN_BOOT, CrashGuard.bootCount(() -> -1), "missing: unknown");
        equal(CrashGuard.UNKNOWN_BOOT, CrashGuard.bootCount(() -> -5), "any other negative count: unknown too");
        equal(CrashGuard.UNKNOWN_BOOT, CrashGuard.bootCount(() -> null), "nothing: unknown");
        equal(CrashGuard.UNKNOWN_BOOT, CrashGuard.bootCount(() -> { throw new SecurityException("test"); }), "can't be read: unknown");
        final int v = 105999;
        final long u = CrashGuard.UNKNOWN_BOOT;
        CrashGuard.Tally none = CrashGuard.Tally.EMPTY;
        CrashGuard.Tally blind = none.afterCrash(1000, u, v, "").afterCrash(2000, u, v, "").afterCrash(3000, u, v, "");
        truth(!blind.holds(v) && blind.times.length == 1, "start unknown: three stops never add up (no guess that could add up two starts)");
        truth(!CrashGuard.Tally.onProbation(1000, u).afterCrash(2000, u, v, "").holds(v), "start unknown: Try again, then a stop, isn't held either");
        CrashGuard.Tally adb = CrashGuard.Tally.held(1000, u, v);
        truth(adb.holds(v) && CrashGuard.Tally.parse(adb.format()).holds(v), "the ADB hold still works with the start unknown, also read back");
        equal(u, CrashGuard.Tally.parse(adb.format()).boot, "unknown is kept as unknown");
        CrashGuard.Tally held = none.afterCrash(1000, 5, v, "").afterCrash(2000, 5, v, "").afterCrash(3000, 5, v, "");
        truth(held.holds(v) && held.afterCrash(500, u, v, "").holds(v), "a hold already there stays, whatever the start");
        truth(!none.afterCrash(1000, 5, v, "").afterCrash(1500, u, v, "").afterCrash(1600, 5, v, "").holds(v),
                "an unknown start in between counts as another start");
        String g = readSource("CrashGuard.java").replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\n]*", "");
        String boot = g.substring(g.indexOf("    static long bootId(Context c) {"));
        boot = boot.substring(0, boot.indexOf("\n    }\n"));
        truth(boot.contains("long b = processBoot;") && boot.contains("if (b == Long.MIN_VALUE) {") && boot.contains("processBoot = b;"),
                "read once per process: the handler, Try again and the ADB hold agree");

        // 3. The installed version, run for real (Codex's surviving variant kept the source text)
        equal(105999, CrashGuard.versionOf(() -> 105999), "the version Android has");
        equal(1, CrashGuard.versionOf(() -> 0), "0 would mean 'not held': 1");
        equal(1, CrashGuard.versionOf(() -> null), "nothing: 1");
        equal(1, CrashGuard.versionOf(() -> { throw new IllegalStateException("test"); }), "can't be read: 1");

        // 4. The plain screen's goHome, run for real: Home is started, then the plain screen closes
        SafeDouble safe = bare(SafeDouble.class);
        safe.did = new java.util.ArrayList<>();
        safe.home = bare(android.content.Intent.class);
        java.lang.reflect.Method goHome = SafeActivity.class.getDeclaredMethod("goHome");
        goHome.setAccessible(true);
        goHome.invoke(safe);
        equal(java.util.Arrays.asList("start", "finish"), safe.did, "going Home: started once, then closed once");
        truth(safe.started == safe.home, "with the plain screen's Home intent");
        String safeCode = readSource("SafeActivity.java").replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\n]*", "");
        String intent = safeCode.substring(safeCode.indexOf("Intent homeIntent() {"));
        intent = intent.substring(0, intent.indexOf("\n    }"));
        truth(intent.contains("new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(getPackageName())")
                && intent.contains(".addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);"), "Vesper's own Home, in a task of its own");

        // 5. Writing the tally when the spare file or the rename fails
        java.io.File dir = java.nio.file.Files.createTempDirectory("vesper-guard9").toFile();
        java.io.File file = new java.io.File(dir, "crash_guard"), spare = new java.io.File(dir, "crash_guard.new");
        try {
            truth(file.mkdir(), "test setup: a folder where the tally goes");
            boolean threw = false;
            try {
                CrashGuard.write(file, CrashGuard.Tally.held(1000, 5, v));
            } catch (java.io.IOException expected) {
                threw = true;
            }
            truth(threw, "neither the rename nor writing in place works: it says so (the handler then hands on)");
            truth(!spare.exists(), "and no spare is left behind");
            truth(file.delete() && spare.mkdir() && new java.io.File(spare, "x").createNewFile(), "test setup: no spare file can be made");
            CrashGuard.write(file, CrashGuard.Tally.held(1000, 5, v));
            truth(CrashGuard.read(file).holds(v), "no spare: written in place");
        } finally {
            new java.io.File(spare, "x").delete();
            spare.delete();
            file.delete();
            dir.delete();
        }

        // 6. Wording (source)
        truth(g.contains("static final long UNKNOWN_BOOT = -1;"), "unknown has its own value");
        String rawGuard = readSource("CrashGuard.java");
        truth(!rawGuard.contains("so the shell only") && rawGuard.contains("only senders holding android.permission.DUMP"),
                "the ADB hook says who can reach it");
    }

    /** Found on the Shield with beta.9 (1.6.0-beta.10). */
    private static void v160Beta10Checks() throws Exception {
        // 1. Up out of the shelves: the shared ring goes with them at once, not after its wait and fade
        String home = readSource("HomeActivity.java").replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\n]*", "");
        String shelves = home.substring(home.indexOf("private void setShelvesOpen(boolean open, boolean animate) {"));
        shelves = shelves.substring(0, shelves.indexOf("\n    }\n"));
        int opening = shelves.indexOf("if (open) {"), closing = shelves.indexOf("} else {", opening);
        String openPart = shelves.substring(opening, closing), closePart = shelves.substring(closing);
        String hide = "if (focusRing != null) focusRing.hide(0);";
        truth(closePart.contains(hide), "closing the shelves hides the ring at once");
        truth(closePart.indexOf(hide) < closePart.indexOf("if (animate) {")
                && closePart.indexOf(hide) < closePart.indexOf("shelvesBox.animate().alpha(0f)"), "before the shelves start to go, animated or not (Home leaving too)");
        truth(!openPart.contains("focusRing"), "opening them leaves the ring to the card that takes focus");
        equal(2, count(home, "focusRing.hide("), "the only places Home hides the ring itself: closing the shelves, and going to another one (1.8.0)");
        String ring = readSource("FocusRing.java").replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\n]*", "");
        String ringHide = ring.substring(ring.indexOf("void hide(int ms) {"));
        ringHide = ringHide.substring(0, ringHide.indexOf("\n    }"));
        truth(ringHide.contains("removeCallbacks(lost);") && ringHide.contains("shown = false;") && ringHide.contains("target = null;")
                && ringHide.contains("if (step == HIDE_NOW) setAlpha(0f);"), "hide(0): no waiting fade left, gone in the same frame");
        truth(ringHide.indexOf("removeCallbacks(lost);") < ringHide.indexOf("if (step == HIDE_NONE) return;"),
                "a wait already under way is dropped too");

        // 2. A new search starts each results row at its first card
        String search = readSource("SearchSheet.java").replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\n]*", "");
        String empty = search.substring(search.indexOf("private static void emptyRow(LinearLayout row) {"));
        empty = empty.substring(0, empty.indexOf("\n    }"));
        truth(empty.contains("row.removeAllViews();") && empty.contains("((View) row.getParent()).scrollTo(0, 0);"),
                "emptying a row scrolls it back to its start");
        equal(1, count(search, ".removeAllViews()"), "no row is emptied any other way");
        for (String row : new String[] {"appsRow", "titlesRow", "peopleRow", "recentRow"}) {
            truth(search.contains("emptyRow(" + row + ");"), row + " goes through it");
        }
        String perform = search.substring(search.indexOf("private void performSearch() {"));
        perform = perform.substring(0, perform.indexOf("if (q.length() < 2) {"));
        truth(perform.contains("emptyRow(appsRow);") && perform.contains("emptyRow(titlesRow);") && perform.contains("emptyRow(peopleRow);"),
                "every new query, before its results come in");
        String hRow = search.substring(search.indexOf("private LinearLayout hRow(Activity a, LinearLayout parent) {"));
        hRow = hRow.substring(0, hRow.indexOf("\n    }\n"));
        truth(hRow.contains("hs.addView(row);") && hRow.contains("return row;"), "each row's parent is its own scroller");
    }

    /** From Codex's beta.10 review (1.6.0-beta.11). */
    private static void v160Beta11Checks() throws Exception {
        // 1. hide(0) during a fade already on its way: cleared at once, not left to finish (run for real)
        equal(FocusRing.HIDE_NOW, FocusRing.hideStep(true, 0), "a ring that's up, at once");
        equal(FocusRing.HIDE_NOW, FocusRing.hideStep(false, 0), "a ring already fading (shown went false when it began), at once too");
        equal(FocusRing.HIDE_NOW, FocusRing.hideStep(false, -1), "below 0 counts as at once");
        equal(FocusRing.HIDE_FADE, FocusRing.hideStep(true, 160), "a ring that's up fades");
        equal(FocusRing.HIDE_NONE, FocusRing.hideStep(false, 160), "a fade over a fade: the one on its way goes on");
        boolean shown = true;
        int first = FocusRing.hideStep(shown, V_FOCUS_FADE);
        if (first != FocusRing.HIDE_NONE) shown = false;
        equal(FocusRing.HIDE_FADE, first, "focus left a card: the lose() fade starts");
        equal(FocusRing.HIDE_NOW, FocusRing.hideStep(shown, 0), "then the shelves close: Codex's sequence clears it");
        String ring = readSource("FocusRing.java").replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\n]*", "");
        String hide = ring.substring(ring.indexOf("void hide(int ms) {"));
        hide = hide.substring(0, hide.indexOf("\n    }"));
        truth(!hide.contains("if (!shown) return;") && !hide.contains("ms <= 0"), "hide decides only through hideStep");
        int step = hide.indexOf("int step = hideStep(shown, ms);"), none = hide.indexOf("if (step == HIDE_NONE) return;"),
                cancel = hide.indexOf("animate().cancel();"), now = hide.indexOf("if (step == HIDE_NOW) setAlpha(0f);"),
                fade = hide.indexOf("else animate().alpha(0f).setDuration(ms).start();");
        truth(step >= 0 && none > step && cancel > none && now > cancel && fade > now,
                "the step, then the running fade is stopped, then clear at once or fade");
        truth(hide.contains("if (step == HIDE_NONE) return;\n        shown = false;\n        target = null;\n        animate().cancel();"),
                "at once or faded, the ring lets go of its card (a later glide fades in from nothing), then the fade on its way stops");

        // 2. Test builds past beta.9 share 105999: the hold goes by number and name, so an update between them ends it
        int b9 = CrashGuard.buildKey(105999, "1.6.0-beta.9"), b10 = CrashGuard.buildKey(105999, "1.6.0-beta.10"),
                b11 = CrashGuard.buildKey(105999, "1.6.0-beta.11"), rel = CrashGuard.buildKey(106000, "1.6.0");
        truth(b9 != b10 && b10 != b11 && b9 != b11, "same number, another name: another build");
        truth(rel != b11 && rel != CrashGuard.buildKey(106000, "1.6.0-beta.11"), "another number: another build");
        equal(b10, CrashGuard.buildKey(105999, "1.6.0-beta.10"), "the same build again: the same key (a reinstall keeps a hold)");
        equal(31 * 105000, CrashGuard.buildKey(105000, null), "no name: the number alone");
        equal(1, CrashGuard.versionOf(() -> CrashGuard.buildKey(0, null)), "a key of 0 would mean 'not held': 1");
        String[] names = {"1.6.0", "1.6.0-beta.1", "1.6.0-beta.10", "1.6.0-beta.11", "x", "\u00ff\u00ff\u00ff\u00ff\u00ff\u00ff", "zzzzzzzzzzzzzzzz"};
        int[] codes = {0, 1, 105999, 106000, Integer.MAX_VALUE, Integer.MIN_VALUE, -1};
        boolean signed = false;
        for (String n : names) for (int c : codes) {
            int k = CrashGuard.buildKey(c, n);
            truth(k >= 0, "never negative: " + c + " " + n);
            if (31 * c + n.hashCode() < 0) signed = true;
        }
        truth(signed, "the loop did meet a sum that's negative before the mask");
        CrashGuard.Tally held = CrashGuard.Tally.parse(CrashGuard.Tally.held(5000, 7, b10).format());
        truth(held.holds(b10), "a hold for beta.10 reads back from the file");
        truth(!held.holds(b11), "beta.11 over it starts Home normally");
        java.io.File dir = java.nio.file.Files.createTempDirectory("vesper-guard11").toFile();
        java.io.File file = new java.io.File(dir, "crash_guard");
        int big = CrashGuard.buildKey(Integer.MAX_VALUE, "zzzzzzzzzzzzzzzz");
        CrashGuard.write(file, CrashGuard.Tally.held(5000, 7, big));
        truth(CrashGuard.read(file).holds(big), "a key near the top still reads back (parse refuses negatives)");
        file.delete();
        dir.delete();
    }

    private static void v160Rc2Checks() throws Exception {
        // 1. The strip under Details clips its own sides: on the Chromecast (RC) More from drew over Top Cast once it scrolled
        int tileW = 56 + 2 * 3, tileH = 82 + 2 * 3;
        int sideGrow = (int) Math.ceil(tileW * (DetailsSheet.POSTER_ZOOM - 1f) / 2f);
        int liftGrow = (int) Math.ceil(tileH * (DetailsSheet.POSTER_ZOOM - 1f) / 2f);
        truth(sideGrow >= 2 && DetailsSheet.STRIP_SIDE_DP >= sideGrow, "a focused poster at the strip's edge keeps its zoom (" + sideGrow + " dp a side)");
        truth(DetailsSheet.STRIP_SIDE_DP < 14 - 3, "and less than the gap to Top Cast (14 dp margin, the scroll view 3 dp out), so nothing shows over it");
        truth(DetailsSheet.STRIP_LIFT_DP >= liftGrow, "room above and below for the zoom (" + liftGrow + " dp)");
        String details = readSource("DetailsSheet.java");
        truth(details.contains("int pw = V.dp(56), ph = V.dp(lblMode == 0 ? 82 : 74), pad = V.dp(3);"), "the tile size those sums use");
        truth(details.contains("bottom.addView(simCol, lp(0, U.WRAP, 14, 0, 0, 0));")
                && details.contains("simCol.addView(simScroll, lp(U.MATCH, U.WRAP, -3, 5, 0, 0));"), "the gap those sums use");
        truth(details.contains("wrap.animate().scaleX(has ? POSTER_ZOOM : 1f).scaleY(has ? POSTER_ZOOM : 1f)") && !details.contains("1.07f : 1f"),
                "the zoom those sums use is the one posters get");
        String detailsCode = details.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\n]*", "");
        truth(detailsCode.contains("simScroll.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) ->\n"
                + "                v.setClipBounds(new android.graphics.Rect(-V.dp(STRIP_SIDE_DP), -V.dp(STRIP_LIFT_DP),\n"
                + "                        (r - l) + V.dp(STRIP_SIDE_DP), (b - t) + V.dp(STRIP_LIFT_DP))));"),
                "the scroll view clips to its own size (not moving with the scroll), a little out on each side, at every layout");

        // 2. Text every device shows: no Shield, no add-on names, "add-on" spelled so in sentences. The names are
        // checked by hash (SHA-256, first 16 hex digits, lower case), so they aren't written here either (Codex, RC4);
        // a hit names the file and the hash. Strings that are web hosts are left out (art hosts aren't names on screen).
        java.util.Set<String> addonNames = new java.util.HashSet<>(java.util.Arrays.asList("8fbb7b1c4a0ade51", "5e5861da0fbaaff2", "89248a488962a0eb"));
        java.security.MessageDigest sha = java.security.MessageDigest.getInstance("SHA-256");
        java.util.regex.Pattern literal = java.util.regex.Pattern.compile("\"((?:[^\"\\\\\n]|\\\\.)*)\"");
        java.util.Set<String> deviceNames = new java.util.HashSet<>(java.util.Arrays.asList(
                "NVIDIA Shield", "Shield settings|Projector settings|System settings")); // shown only on a Shield
        int strings = 0;
        java.util.List<String> shield = new java.util.ArrayList<>(), named = new java.util.ArrayList<>(), addon = new java.util.ArrayList<>();
        for (java.io.File f : new java.io.File("launcher/src/com/vesper/home").listFiles()) {
            if (!f.getName().endsWith(".java")) continue;
            String code = readSource(f.getName()).replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("(?m)^\\s*//[^\n]*", "");
            java.util.regex.Matcher m = literal.matcher(code);
            while (m.find()) {
                String text = m.group(1);
                strings++;
                if (text.contains("Shield") && !deviceNames.contains(text)) shield.add(f.getName() + ": " + text);
                if (!text.matches("[a-z0-9-]+(\\.[a-z0-9-]+)+")) for (String hit : namedWords(sha, addonNames, text)) named.add(f.getName() + ": " + hit);
                // On-screen sentences and labels start with a capital; search words, keys and script start lower case
                if (text.contains(" ") && Character.isUpperCase(text.charAt(0)) && text.matches("(?s).*\\b[Aa]ddons?\\b.*"))
                    addon.add(f.getName() + ": " + text);
            }
        }
        equal("[]", shield.toString(), "no text names the Shield on every device (the device's own name and its Settings label aside)");
        equal("[]", named.toString(), "no text names an add-on");
        java.util.List<String> namedDocs = new java.util.ArrayList<>();
        java.util.List<String> docs = new java.util.ArrayList<>(java.util.Arrays.asList("README.md", "CHANGELOG.md"));
        // the translators' public notes too (Codex's last 1.7.0 review, F7)
        java.io.File[] trDocs = new java.io.File("launcher/translations").listFiles((dir, name) -> name.endsWith(".md"));
        truth(trDocs != null && trDocs.length > 0, "the translation notes are found");
        for (java.io.File f : trDocs) docs.add("launcher/translations/" + f.getName());
        // and the README's guide pages (docs/, since main's README makeover)
        java.io.File[] guides = new java.io.File("docs").listFiles((dir, name) -> name.endsWith(".md"));
        truth(guides != null && guides.length >= 3, "the guide pages are found");
        for (java.io.File f : guides) docs.add("docs/" + f.getName());
        for (String doc : docs) {
            String text = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(doc)), java.nio.charset.StandardCharsets.UTF_8);
            for (String hit : namedWords(sha, addonNames, text)) namedDocs.add(doc + ": " + hit);
        }
        equal("[]", namedDocs.toString(), "the README, its guide pages, the changelog and the translation notes name no add-on either");
        // The check itself, on a made-up word and its test-only hash: no real name is spelled here (RC5-RC6 review, P3-7)
        java.util.Set<String> withProbe = new java.util.HashSet<>(addonNames);
        withProbe.add("36fe88fdc31ef9e4"); // "zzvesperprobe"
        truth(namedWords(sha, withProbe, "Lists from Zzvesperprobe, say").size() == 1
                && namedWords(sha, addonNames, "Lists from Zzvesperprobe, say").isEmpty()
                && namedWords(sha, addonNames, "Lists from your add-ons").isEmpty(), "the name check finds a name, and only a name");
        equal("[]", addon.toString(), "on-screen text spells it add-on");
        truth(strings > 3000, "the scan read the sources (" + strings + " strings)");
        equal("This device and the TV go to sleep: OK for 30, 60 or 90 minutes or after your film", SettingsIndex.SLEEP.help(), "the sleep timer, any device");
        truth(readSource("SettingsActivity.java").contains("helpText.setText(SettingsIndex.SLEEP.help());"), "the same words on the rail");
        truth(readSource("SearchSheet.java").contains("Tr.s(R.string.sr_press_voice, Tr.s(R.string.sr_voice))")
                && "Press Voice or type to search movies, series, actors, directors, and apps.".equals(Tr.s(R.string.sr_press_voice, Tr.s(R.string.sr_voice))),
                "search: the Voice button, any remote");
        truth(SettingsIndex.NUVIO_LIVE.help().contains("“TV GUIDE” link"), "Nuvio's own link name, quoted as its label");
        truth(SettingsIndex.SHELF_LISTS.help().startsWith("Up to 3 film or series lists from add-ons on the Watchlist shelf"), "lists, no names");
    }

    /** The words of {@code text} whose hash (SHA-256 of the lower-case word, first 16 hex digits) is in {@code hashes}: their hashes. */
    private static java.util.List<String> namedWords(java.security.MessageDigest sha, java.util.Set<String> hashes, String text) {
        java.util.List<String> hits = new java.util.ArrayList<>();
        for (String word : text.split("[^A-Za-z0-9]+")) {
            if (word.isEmpty()) continue;
            byte[] d = sha.digest(word.toLowerCase(java.util.Locale.ROOT).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder h = new StringBuilder();
            for (int i = 0; i < 8; i++) h.append(String.format("%02x", d[i]));
            if (hashes.contains(h.toString())) hits.add(h.toString());
        }
        return hits;
    }

    private static void v160Rc3Checks() throws Exception {
        // ---- 1. The welcome when the TV starts (IntroSky): when it shows
        long w0 = 50_000;
        truth(IntroSky.due(true, w0, w0 + 300, 0), "Home in front right after the TV starts: the welcome");
        truth(IntroSky.due(true, w0, w0 + IntroSky.START_WINDOW_MS, 0), "up to the end of the start window");
        truth(!IntroSky.due(true, w0, w0 + IntroSky.START_WINDOW_MS + 1, 0), "later (back from an app the TV woke into): not the start any more");
        truth(!IntroSky.due(false, w0, w0 + 300, 0), "switched off: never");
        truth(!IntroSky.due(true, 0, w0, 0) && !IntroSky.due(true, w0, w0 - 1, 0), "no start, or a start still to come: no");
        truth(!IntroSky.due(true, w0, w0 + 300, w0 - 1000), "shown a moment ago (the same start told twice): not again");
        truth(IntroSky.due(true, w0, w0 + 300, w0 - IntroSky.AGAIN_AFTER_MS - 1), "a new start after a while: again");
        truth(IntroSky.START_WINDOW_MS <= Profiles.Wake.WAKE_WINDOW_MS, "never later than who's watching would ask");
        long w1 = 900_000;
        truth(!IntroSky.due(true, w1, w1 + 300, w1 + 300 - IntroSky.AGAIN_AFTER_MS), "shown exactly two minutes ago: not yet");
        truth(IntroSky.due(true, w1, w1 + 300, w1 + 299 - IntroSky.AGAIN_AFTER_MS), "a moment more: again");
        // RC5 (Codex, RC4): a first Home is the TV starting only right after the box started
        truth(IntroSky.bootStart(30_000) && IntroSky.bootStart(0) && IntroSky.bootStart(IntroSky.BOOT_START_MS), "a first Home soon after the box started: the TV starting");
        truth(!IntroSky.bootStart(IntroSky.BOOT_START_MS + 1) && !IntroSky.bootStart(-1), "later: Android started Vesper again, or the box started into an app");
        truth(IntroSky.BOOT_START_MS < Profiles.Wake.BOOT_WINDOW_MS && IntroSky.BOOT_START_MS >= 60_000,
                "shorter than who's watching's window, long enough for a slow box to show Home");
        // the TV's own note of when it showed: kept when Android restarts Vesper, not across a new start of the box
        equal(5000L, IntroSky.lastShown(IntroSky.shownNote(12, 5000), 12, 9000), "this start of the box: its time");
        equal(0L, IntroSky.lastShown(IntroSky.shownNote(11, 5000), 12, 9000), "an earlier start of the box: doesn't count");
        equal(0L, IntroSky.lastShown(IntroSky.shownNote(12, 9500), 12, 9000), "a time still to come: from another start");
        equal(9000L, IntroSky.lastShown(IntroSky.shownNote(12, 9000), 12, 9000), "just now: counts");
        equal(5000L, IntroSky.lastShown(IntroSky.shownNote(-1, 5000), -1, 9000), "start count unknown both times: the time alone");
        for (String bad : new String[] {null, "", "12", "12 x", "12 5000 7", "x 5000", "12 0", "12 -5"}) {
            equal(0L, IntroSky.lastShown(bad, 12, 9000), "a broken note counts as never: " + bad);
        }
        truth(!IntroSky.due(true, w0, w0 + 300, IntroSky.lastShown(IntroSky.shownNote(3, w0 - 1000), 3, w0 + 300)),
                "Vesper restarted a moment after it showed: not again");

        // ---- 2. The sky: the same on every TV, clear of the mark and the words, in the brain's colours
        equal(8, IntroSky.HUES.length, "the brain icon's eight colours");
        equal(8, new java.util.HashSet<>(java.util.Arrays.asList(IntroSky.HUES[0], IntroSky.HUES[1], IntroSky.HUES[2], IntroSky.HUES[3],
                IntroSky.HUES[4], IntroSky.HUES[5], IntroSky.HUES[6], IntroSky.HUES[7])).size(), "all different");
        float[][] tvs = {{1920, 1080}, {1280, 720}, {3840, 2160}, {1920, 1200}};
        for (float[] tv : tvs) for (boolean low : new boolean[] {false, true}) {
            IntroSky.Scene sc = new IntroSky.Scene(tv[0], tv[1], false, low, IntroSky.SKY_SEED);
            String at = (int) tv[0] + "x" + (int) tv[1] + (low ? " low" : "") + ": ";
            IntroSky.Scene again = new IntroSky.Scene(tv[0], tv[1], false, low, IntroSky.SKY_SEED);
            truth(sc.nc == again.nc && java.util.Arrays.equals(sc.sx, again.sx) && java.util.Arrays.equals(sc.dy, again.dy), at + "the same sky every time");
            truth(sc.nd == (low ? 90 : 160) && sc.nc >= IntroSky.GROUPS.length * 3, at + "dust and coloured stars (" + sc.nd + ", " + sc.nc + ")");
            truth(sc.nl >= IntroSky.GROUPS.length * 2, at + "every constellation has lines");
            // what has to stay clear, from the sizes themselves (not the scene's own keep-out area)
            float ringOut = sc.ring2 + sc.dotR * 4.5f, wordHalf = sc.wordSize * 1.45f;
            float wordTop = sc.wordY - sc.wordSize * 0.85f, wordBottom = sc.homeY + sc.homeSize * 0.5f;
            String bad = null; // the first star out of place (one check per TV, not one per star)
            for (int i = 0; i < sc.nc && bad == null; i++) {
                float x = sc.sx[i], y = sc.sy[i], g = sc.sr[i] * 4.5f;
                if (Math.hypot(x - sc.cx, y - sc.cy) <= ringOut + g) bad = "coloured star " + i + " on the rings";
                else if (x + g > sc.cx - wordHalf && x - g < sc.cx + wordHalf && y + g > wordTop && y - g < wordBottom) bad = "coloured star " + i + " on the words";
                else if (x - sc.sr[i] < 0 || x + sc.sr[i] > sc.w || y - sc.sr[i] < 0 || y > sc.h * 0.85f) bad = "coloured star " + i + " off the sky";
                else if (sc.sHue[i] < 0 || sc.sHue[i] >= IntroSky.HUES.length) bad = "coloured star " + i + " not a brain colour";
            }
            truth(bad == null, at + "every coloured star on the sky, clear of the mark and the words, in a brain colour" + (bad == null ? "" : ": " + bad));
            bad = null;
            for (int i = 0; i < sc.nc && bad == null; i++) for (int j = i + 1; j < sc.nc && bad == null; j++) {
                if (Math.hypot(sc.sx[i] - sc.sx[j], sc.sy[i] - sc.sy[j]) < sc.h * 0.035f) bad = "stars " + i + " and " + j;
            }
            truth(bad == null, at + "no coloured star on top of another" + (bad == null ? "" : ": " + bad));
            bad = null;
            for (int i = 0; i < sc.nl && bad == null; i++) if (sc.sHue[sc.la[i]] != sc.sHue[sc.lb[i]]) bad = "line " + i;
            truth(bad == null, at + "lines join stars of one constellation (one colour)" + (bad == null ? "" : ": " + bad));
            int inWords = 0;
            bad = null;
            for (int i = 0; i < sc.nd && bad == null; i++) {
                if (sc.dx[i] < 0 || sc.dx[i] > sc.w || sc.dy[i] < 0 || sc.dy[i] > sc.h * 0.88f) bad = "dust " + i + " off the sky";
                else if (sc.insideWords(sc.dx[i], sc.dy[i])) { inWords++; if (sc.dBase[i] > 0.34f) bad = "dust " + i + " bright behind the words"; }
            }
            truth(bad == null, at + "dust on the sky, faint behind the words" + (bad == null ? "" : ": " + bad));
            truth(inWords <= sc.nd / 8, at + "the words are mostly clear of dust (" + inWords + ")");
            // shooting stars: high up, never across the mark or the words
            IntroSky.Frame fr = sc.newFrame();
            bad = null;
            for (int k = 0; k < 40 && bad == null; k++) for (float q : new float[] {0.1f, 0.5f, 0.9f}) {
                sc.shoot(fr, IntroSky.SHOOT_FROM + k * (float) IntroSky.SHOOT_EVERY + q * IntroSky.SHOOT_MS);
                if (fr.shootA <= 0f) bad = "shooting star " + k + " missing";
                for (float[] pt : new float[][] {{fr.sx1, fr.sy1}, {fr.sx2, fr.sy2}}) {
                    if (Math.hypot(pt[0] - sc.cx, pt[1] - sc.cy) <= ringOut || pt[1] >= sc.h * 0.5f) bad = "shooting star " + k + " low or across the mark";
                }
            }
            truth(bad == null, at + "40 shooting stars, all up high and clear of the mark" + (bad == null ? "" : ": " + bad));
            sc.shoot(fr, IntroSky.SHOOT_FROM + IntroSky.SHOOT_MS + 10);
            truth(fr.shootA == 0f, at + "and gone between them");
            sc.shoot(fr, IntroSky.SHOOT_FROM - 10);
            truth(fr.shootA == 0f, at + "none while it builds up");
        }

        // ---- 3. The timeline: built in under three seconds, holds a moment, lifts off by itself; a button skips it
        IntroSky.Scene sc = new IntroSky.Scene(1920, 1080, false, false, IntroSky.SKY_SEED);
        IntroSky.Frame f = sc.newFrame();
        sc.fill(f, 0, -1);
        truth(f.sky == 0f && f.mark == 0f && f.word == 0f && f.home == 0f && f.all == 1f, "it starts dark (over black: Home isn't seen)");
        int last = IntroSky.BUILT_MS;
        truth(IntroSky.MARK_AT + IntroSky.MARK_MS <= last && IntroSky.RINGS_AT + IntroSky.RINGS_MS <= last
                && IntroSky.DOTS_AT + 7 * IntroSky.DOT_STEP_MS + IntroSky.DOT_MS <= last
                && IntroSky.WORD_AT + IntroSky.WORD_MS <= last && IntroSky.HOME_AT + IntroSky.HOME_MS <= last
                && IntroSky.COLOURS_AT + (sc.nc - 1) * IntroSky.COLOUR_STEP_MS + IntroSky.POP_MS <= last
                && IntroSky.LINES_AT + (sc.nl - 1) * IntroSky.LINE_STEP_MS + IntroSky.LINE_MS <= last, "everything arrives by BUILT_MS");
        truth(last <= 3000 && IntroSky.SHOOT_FROM >= last && IntroSky.SHOOT_FROM + IntroSky.SHOOT_MS <= IntroSky.LIFT_AT,
                "built in three seconds; a shooting star while it holds, gone before it lifts off");
        truth(IntroSky.LIFT_AT - last >= 1000 && IntroSky.LIFT_AT + IntroSky.LIFT_MS <= 6000, "it holds a moment; Home is there within six seconds");
        sc.fill(f, last, -1);
        truth(f.sky == 1f && f.mark == 1f && Math.abs(f.markScale - 1f) < 1e-4 && Math.abs(f.markRot) < 1e-3 && f.rings == 1f
                && f.word == 1f && f.wordDy == 0f && f.home == 1f && f.all == 1f, "at BUILT_MS: the mark, rings and words in place");
        boolean lit = true;
        for (int i = 0; i < sc.nc; i++) lit &= f.sA[i] >= 0.7f && f.sS[i] == 1f;
        for (int i = 0; i < sc.nl; i++) lit &= f.lP[i] == 1f;
        for (int i = 0; i < 8; i++) lit &= f.dotA[i] == 1f;
        truth(lit, "every coloured star lit, every line drawn, every dot on the ring");
        sc.fill(f, IntroSky.SHOOT_FROM + IntroSky.SHOOT_MS / 2f, -1);
        truth(f.shootA > 0f && f.all == 1f, "the shooting star goes by while it holds");
        sc.fill(f, IntroSky.LIFT_AT, -1);
        equal(1f, f.all, "all there until it lifts off");
        // it lives while it holds: dust twinkles, the dots go round
        IntroSky.Frame g1 = sc.newFrame(), g2 = sc.newFrame();
        sc.fill(g1, last, -1);
        sc.fill(g2, IntroSky.LIFT_AT, -1);
        truth(Math.hypot(g1.dotX[0] - g2.dotX[0], g1.dotY[0] - g2.dotY[0]) > sc.ring2 * 0.05f, "the dots go round the ring");
        int changed = 0;
        for (int i = 0; i < sc.nd; i++) if (Math.abs(g1.dA[i] - g2.dA[i]) > 0.02f) changed++;
        truth(changed > sc.nd / 3, "the dust twinkles (" + changed + ")");
        // lifting off by itself
        float prev = 2f;
        boolean fades = true;
        for (int t = IntroSky.LIFT_AT; t <= IntroSky.LIFT_AT + IntroSky.LIFT_MS; t += 50) {
            sc.fill(f, t, -1);
            fades &= f.all <= prev && f.scale >= 1f;
            prev = f.all;
        }
        truth(fades, "lifting off only fades (and comes closer)");
        sc.fill(f, IntroSky.LIFT_AT + IntroSky.LIFT_MS, -1);
        equal(0f, f.all, "lifted by itself: nothing of it left over Home");
        sc.fill(f, IntroSky.LIFT_AT + IntroSky.LIFT_MS / 2f, -1);
        truth(f.all > 0f && f.all < 1f, "halfway: half there");
        // a button: from where it is, quicker
        sc.fill(f, 1000, 0);
        equal(1f, f.all, "a button during the build-up lifts it from where it is");
        prev = 2f;
        fades = true;
        for (int r = 0; r <= IntroSky.SKIP_MS; r += 50) {
            sc.fill(f, 1000 + r, r);
            fades &= f.all <= prev;
            prev = f.all;
        }
        sc.fill(f, 1000 + IntroSky.SKIP_MS, IntroSky.SKIP_MS);
        truth(fades && f.all == 0f && IntroSky.SKIP_MS < IntroSky.LIFT_MS, "skipped: gone sooner than lifting off by itself");
        float during = IntroSky.lifted(false, IntroSky.LIFT_AT + 300, -1);
        truth(during > 0f && IntroSky.lifted(false, IntroSky.LIFT_AT + 300, 0) == during, "a button while it lifts off: no jump back");
        // when it ends (the window's timer): never before it has faded, never after
        equal(1000L + IntroSky.LIFT_AT + IntroSky.LIFT_MS, IntroSky.goneAt(false, 1000, -1), "by itself: about five seconds after it started");
        equal(2000L + IntroSky.SKIP_MS, IntroSky.goneAt(false, 1000, 2000), "skipped: its fade after the button");
        equal(1000L + IntroSky.LIFT_AT + IntroSky.LIFT_MS, IntroSky.goneAt(false, 1000, 1000 + IntroSky.LIFT_AT + 900), "skipped near the end: no later than by itself");
        equal(1000L + IntroSky.LIFT_REDUCED_AT + IntroSky.LIFT_REDUCED_MS, IntroSky.goneAt(true, 1000, -1), "reduced motion: its own times");
        equal(1500L + IntroSky.SKIP_REDUCED_MS, IntroSky.goneAt(true, 1000, 1500), "reduced motion skipped");
        String odd = null;
        for (boolean red : new boolean[] {false, true}) for (long skip : new long[] {-1, 0, 400, 2900, IntroSky.LIFT_AT - 1, IntroSky.LIFT_AT + 500, 20_000}) {
            long gone = IntroSky.goneAt(red, 0, skip);
            float at = IntroSky.lifted(red, gone, skip < 0 ? -1 : gone - skip), before = IntroSky.lifted(red, gone - 1, skip < 0 || gone - 1 < skip ? -1 : gone - 1 - skip);
            if (at != 1f || before >= 1f) odd = (red ? "reduced " : "") + "skip " + skip + ": " + before + " then " + at;
        }
        truth(odd == null, "it ends just as it has faded completely" + (odd == null ? "" : ": " + odd));

        // ---- 4. Reduced motion: it fades in and out; nothing moves, scales, twinkles or shoots
        IntroSky.Scene rs = new IntroSky.Scene(1920, 1080, true, false, IntroSky.SKY_SEED);
        IntroSky.Frame r1 = rs.newFrame(), r2 = rs.newFrame();
        rs.fill(r1, IntroSky.FADE_REDUCED_MS, -1);
        rs.fill(r2, 60_000, -1);
        truth(r1.markScale == 1f && r1.markRot == 0f && r1.ringScale == 1f && r1.wordDy == 0f && r1.sky == 1f, "in place at once");
        truth(java.util.Arrays.equals(r1.dotX, r2.dotX) && java.util.Arrays.equals(r1.dA, r2.dA), "still: no orbit, no twinkle");
        boolean noShoot = true;
        for (int t = 0; t < 60_000; t += 250) { rs.fill(r2, t, -1); noShoot &= r2.shootA == 0f; }
        truth(noShoot, "no shooting stars");
        rs.fill(r2, IntroSky.LIFT_REDUCED_AT, -1);
        equal(1f, r2.all, "there until it fades off");
        rs.fill(r2, IntroSky.LIFT_REDUCED_AT + IntroSky.LIFT_REDUCED_MS, -1);
        truth(r2.all == 0f && r2.scale == 1f, "faded off by itself, without coming closer");
        rs.fill(r2, 1000, IntroSky.SKIP_REDUCED_MS);
        truth(r2.all == 0f && r2.scale == 1f, "a button: a short fade off");
        truth(IntroSky.LIFT_REDUCED_AT + IntroSky.LIFT_REDUCED_MS <= IntroSky.LIFT_AT + IntroSky.LIFT_MS
                && IntroSky.LIFT_REDUCED_AT >= IntroSky.FADE_REDUCED_MS + 1500, "shorter than the moving one, but there long enough to see");

        // ---- 5. Drawn without making garbage, in its own window, any button lifts it
        String intro = readSource("IntroSky.java");
        // ---- A TV banner that's only a colour (Fire TV: Amazon's troubleshooting stub) gives its tile back its name
        String appsSrc = readSource("Apps.java");
        truth(appsSrc.contains("    static boolean plainBanner(Drawable d) {\n        return d instanceof ColorDrawable || d instanceof GradientDrawable;\n    }"),
                "a colour or a gradient counts as a plain banner");
        truth(appsSrc.contains("                try { a.banner = pm.getApplicationBanner(pkg); } catch (Throwable ignored) {}\n            }\n            if (plainBanner(a.banner)) a.banner = null;"),
                "after both ways of loading an app's banner, a plain one is set aside: icon and name instead");
        int pick = appsSrc.indexOf("Bitmap custom = loadCustomIconBitmap(c, pkg);"), plain = appsSrc.indexOf("if (plainBanner(a.banner)) a.banner = null;");
        truth(pick > 0 && plain > appsSrc.indexOf("} else {", appsSrc.indexOf("} else if (packed != null) {", pick)),
                "only the app's own banner: your own pictures and icon packs stay as they are");
        truth(readSource("AllAppsActivity.java").contains("if (a.banner != null) {") && readSource("Ui.java").contains("if (a.banner != null) {"),
                "the tiles still choose by a.banner, so they get the icon tile");
        String fillCode = intro.substring(intro.indexOf("        void fill(Frame f, float t, float skipT) {"), intro.indexOf("    /** A number in [0, 1) that depends only"));
        truth(!fillCode.contains("new "), "fill() and shoot() allocate nothing (they run every frame)");
        String drawCode = intro.substring(intro.indexOf("        @Override protected void onDraw(Canvas c) {"), intro.indexOf("    // ------------------------------------------------------------------ the window over Home"));
        truth(!drawCode.contains("new "), "drawing a frame allocates nothing either (the trail's gradient is laid on by a matrix)");
        truth(intro.contains("trail.setLocalMatrix(trailAt);") && intro.contains("line.setAlpha(Math.round(255 * clamp01(0.95f * f.shootA * all)));"),
                "the trail fades with the shooting star");
        truth(intro.contains("if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN || code == KeyEvent.KEYCODE_VOLUME_MUTE) return false;")
                && intro.contains("if (!keys.take(e.getAction(), e.getKeyCode(), e.getDeviceId(), e.getDownTime())) {\n                            return super.dispatchKeyEvent(e); // volume and mute\n                        }\n                        if (e.getAction() == KeyEvent.ACTION_DOWN) skip();")
                && intro.contains("return true; // the press only skips the welcome: it doesn't go on to Home"),
                "volume still works; every other button only skips the welcome, and Home hears which one");
        truth(intro.contains("                dialog.show();\n                U.MAIN.postAtTime(finish, goneAt(reduced, sky.startAt, -1));")
                && intro.contains("            U.MAIN.removeCallbacks(finish);\n            U.MAIN.postAtTime(finish, goneAt(reduced, sky.startAt, sky.skipAt));"),
                "it ends by the main thread's clock, by itself or after a skip: not when a frame happens to be drawn");
        truth(intro.contains("        private void finish() {\n            if (done) return;\n            done = true;\n            close();\n            if (onGone != null) onGone.run();")
                && intro.contains("        void dismissNow() {\n            done = true;\n            U.MAIN.removeCallbacks(finish);\n            close();"),
                "taken away: what follows it never runs (Codex, RC4)");
        truth(!intro.contains("onTick") && !intro.contains("HINT") && !intro.contains("Press any button"), "nothing to press, and nothing timed by frames");
        // a held button that skipped it: its repeats and release stay out of Home (Codex, RC4; more in v160Rc5Checks)
        IntroSky.KeyGate gate = new IntroSky.KeyGate();
        int dn = KeyEvent.ACTION_DOWN, up = KeyEvent.ACTION_UP, ok = KeyEvent.KEYCODE_DPAD_CENTER, down = KeyEvent.KEYCODE_DPAD_DOWN;
        truth(!gate.holding() && !gate.swallow(dn, ok, 5, 100), "nothing held: Home's");
        gate.took(ok, 5, 1000);
        truth(gate.swallow(dn, ok, 5, 1000) && gate.swallow(dn, ok, 5, 1000), "its repeats: not Home's");
        truth(!gate.swallow(dn, down, 5, 1200) && !gate.swallow(up, down, 5, 1200) && gate.holding(), "another button's press and release: Home's, still held");
        truth(gate.swallow(up, ok, 5, 1000) && !gate.holding(), "its release: not Home's, and then it's over");
        truth(!gate.swallow(up, ok, 5, 1000), "after that: Home's");
        gate.took(ok, 5, 1000);
        truth(!gate.swallow(dn, ok, 5, 3000) && gate.holding(), "pressed again (a new down time): Home's; the old one still waits for its release");
        truth(!gate.swallow(dn, ok, 6, 1000) && gate.holding(), "another remote: a new press, Home's");
        truth(gate.swallow(dn, ok, 5, 1000) && gate.holding(), "its own press told twice: still held");
        gate.clear();
        truth(!gate.holding() && !gate.swallow(dn, ok, 5, 1000), "cleared: nothing held");
        truth(intro.contains("sky = new Sky(act, reduced, low, SKY_SEED);"), "the one tested sky");
        truth(intro.contains("win.setWindowAnimations(0);") && intro.contains("win.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);"),
                "its own window: no system animation, Home not dimmed when it lifts");

        // ---- 6. Home: the welcome goes first after a TV start, the picker and What's new after it
        String home = readSource("HomeActivity.java");
        truth(home.contains("        long now = SystemClock.elapsedRealtime(), at = wakeAt, introStart = introAt;\n"
                + "        boolean fresh = Profiles.Wake.isFresh(at, now);\n        wakeAt = 0;\n        introAt = 0;\n"
                + "        if (introUp()) return; // the same start told twice (the screen, then the helper): the welcome asks when it lifts\n"
                + "        if (!fresh) return;\n"
                + "        if (IntroSky.due(prefs.getBoolean(U.P_INTRO, true), introStart, now, introLastShown(now)) && showIntro(at)) return;\n"
                + "        askWhosWatching();"), "start: the welcome if due (its own start), else who's watching; each start once");
        truth(home.contains("            if (Profiles.Wake.isBootStart(now)) wakeAt = Math.max(1L, now);\n"
                + "            if (IntroSky.bootStart(now)) introAt = Math.max(1L, now);"), "a first Home: who's watching by its own window, the welcome only right after the box started");
        equal(2, count(home, "wakeAt = introAt = Math.max(1L, SystemClock.elapsedRealtime());"), "the screen coming on and the helper's wake: both");
        equal(4, count(home, "introAt = "), "nothing else starts it: the first Home, the screen, the helper; cleared once used");
        equal(1, count(home, "introAt = 0;"), "cleared in one place");
        truth(home.contains("        if (!askWhosWatching()) {\n            U.MAIN.removeCallbacks(whatsNewCheck);\n            U.MAIN.postDelayed(whatsNewCheck, 500);\n            offerUpdateSoon(1300);"),
                "lifted: who's watching, else What's new and the update notice");
        truth(home.contains("        return introUp()\n                || (profileOverlay != null && profileOverlay.isOpen())"), "it counts as open: no art frame behind it");
        truth(home.contains("boolean pause = !started || ambient || introUp()"), "the atmosphere rests behind it");
        truth(home.contains("if (wakeAt != 0 || introUp() || (profileOverlay"), "What's new waits for it");
        truth(home.contains("if (!wakeAsk && introUp()) intro.skip();"), "the remote's Home skips it, the helper's wake intent doesn't");
        int dk = home.indexOf("    @Override public boolean dispatchKeyEvent(KeyEvent e) {");
        truth(dk > 0 && home.indexOf("        noteInput();\n        // The button that skipped the welcome, still held after it has gone: its repeats and release aren't Home's\n"
                + "        if (introKeys.swallow(e.getAction(), e.getKeyCode(), e.getDeviceId(), e.getDownTime())) return true;") == home.indexOf("\n", dk) + 1,
                "Home asks first, before anything else hears the key");
        truth(home.contains("new IntroSky.Intro(this, reducedMotion, U.lowRam(this), introKeys, this::introGone);"), "the welcome tells Home's gate");
        // gone while Home was away: who's watching when it's back (Codex, RC4)
        truth(home.contains("        if (!resumed || isFinishing() || isDestroyed()) {\n            keepWakeForLater(); // Home is away: who's watching is asked when it's back\n            return;\n        }\n        introWake = 0;")
                && home.contains("        intro.dismissNow();\n        intro = null;\n        introKeys.clear();\n        keepWakeForLater();")
                && home.contains("        if (wakeAt == 0) wakeAt = introWake;\n        introWake = 0;")
                && home.contains("        intro = in;\n        introWake = wake;\n"), "lifted or taken away while Home was away: its start is asked about on Home's return");
        truth(home.contains("        if (ambient) exitAmbient(false);\n        dropIntro();") && home.contains("        U.MAIN.removeCallbacks(wakePicker);\n        dropIntro();"),
                "the TV sleeping or Home going away takes it away");
        truth(home.contains(".putString(K_INTRO_SHOWN, IntroSky.shownNote(CrashGuard.bootId(this), SystemClock.elapsedRealtime())).apply();")
                && home.contains("IntroSky.lastShown(getSharedPreferences(INTRO_PREFS, MODE_PRIVATE).getString(K_INTRO_SHOWN, null),\n                CrashGuard.bootId(this), now)")
                && !home.contains("introShownAt"), "once per start, also when Android restarts Vesper: a note in a file of this TV's own");
        truth(!HomeActivity.INTRO_PREFS.equals("home") && !HomeActivity.INTRO_PREFS.equals("whats_new") && !readSource("Backup.java").contains("INTRO_PREFS"),
                "not Home's settings (a backup replaces those), not in a backup");
        // Home rests under it (found on the Fire TV: the drift and the glass blur kept the graphics busy behind the sky)
        truth(home.contains(".apply();\n        restUnderIntro(true);")
                && home.contains("        intro = null;\n        restUnderIntro(false);"), "Home's motion rests while it's up and picks up when it lifts");
        truth(home.contains("        if (rest) {\n            if (wall != null) wall.pause();\n            Glass.stop();\n        } else if (started && !ambient && wall != null) {\n            wall.resume();\n            Glass.start();"),
                "resting = no drift, no glass blur; picking up only on a Home that's in front and not in Ambient");
        truth(home.contains("if (started && !ambient && !introUp()) {") && home.contains("if (wall != null && !introUp()) wall.resume();"),
                "nothing else wakes the drift while it's up");
        truth(home.contains("                    || introUp()) { // no new picture behind the welcome either\n                armTrend(trendMs());"),
                "the spotlight doesn't turn to a new film behind it");
        truth(intro.contains("else postOnAnimationDelayed(nextFrame, HOLD_BEAT_MS);") && !intro.contains("postInvalidateDelayed(33)")
                && intro.contains("private final Runnable nextFrame = this::invalidate;"), "the slow part keeps to the screen's beat");
        truth(intro.contains("            removeCallbacks(nextFrame);\n            super.onDetachedFromWindow();"), "and stops asking once the welcome is gone");
        // the wait lands on the 2nd beat after a frame: later than one beat (+ the frame's own few ms), not past two
        for (double hz : new double[] {60, 59.94, 50}) {
            double beat = 1000 / hz;
            truth(IntroSky.HOLD_BEAT_MS + 1 > beat && IntroSky.HOLD_BEAT_MS + 8 <= 2 * beat, "hold beat lands on the 2nd beat at " + hz + " Hz");
        }
        // the switch: Settings › Look & feel (Icons & motion), on by default, the same for every profile, in backups
        String settings = readSource("SettingsActivity.java");
        truth(settings.contains("        toggle(SettingsIndex.REDUCED_MOTION, U.P_REDUCED_MOTION, false);\n"
                + "        toggle(SettingsIndex.INTRO, U.P_INTRO, true);"), "on by default, under Icons & motion in Look & feel");
        truth(!java.util.Arrays.asList(Profiles.PERSONAL_BOOLEANS).contains(U.P_INTRO), "the TV's, not a profile's: it shows before one is picked");
        equal("b", Backup.Policy.expectedType(U.P_INTRO), "backs up as a switch");
        truth(!Backup.Policy.isTransientKey(U.P_INTRO), "and is in a backup");
        for (String q : new String[] {"welcome", "intro", "splash", "boot"}) equal("layout.intro", firstHit(q, ""), "search: " + q);
        truth(SettingsIndex.find(SettingsIndex.defs(), "startup", "shield", 6).contains(SettingsIndex.INTRO), "and next to who's watching at startup");
        truth(SettingsIndex.find(SettingsIndex.defs(), "animation", "shield", 6).contains(SettingsIndex.INTRO), "and by animation");

        // ---- 7. The update notice: once per version, on Home with nothing open, Install now goes to Settings
        truth(Updater.Meta.offerDue(true, "1.6.0", "1.7.0", ""), "a newer version, not offered yet: offer it");
        truth(!Updater.Meta.offerDue(true, "1.6.0", "1.7.0", "1.7.0"), "offered already: not again");
        truth(Updater.Meta.offerDue(true, "1.6.0", "1.7.1", "1.7.0"), "the next one: offered once too");
        truth(!Updater.Meta.offerDue(false, "1.6.0", "1.7.0", ""), "update checks off: never");
        truth(!Updater.Meta.offerDue(true, "1.6.0", "1.6.0", "") && !Updater.Meta.offerDue(true, "1.7.0", "1.6.0", ""), "the same or older: no");
        truth(!Updater.Meta.offerDue(true, "1.6.0", "", ""), "nothing known yet: no");
        truth(Updater.Meta.offerDue(true, "1.6.0-beta.11", "1.6.0", ""), "a test build is offered its release");
        truth(!Updater.Meta.offerDue(true, "1.6.0", "1.6.5", "1.7.0"), "a release taken back (latest went down): not offered again");
        truth(Updater.Meta.offerDue(true, "1.6.0", "1.10.0", "1.9.0") && !Updater.Meta.offerDue(true, "1.6.0", "1.9.0", "1.10.0"), "numbers, not letters");
        truth(Updater.Meta.offerDue(true, "1.6.0", "2.0.0", "1.9.9"), "a new major version: offered");
        equal("1.10.0", Updater.Meta.highest("1.9.0", "1.10.0"), "the newest offered is kept");
        equal("1.7.0", Updater.Meta.highest("1.7.0", "1.6.5"), "an older one doesn't replace it");
        equal("1.7.0", Updater.Meta.highest("", "1.7.0") + "", "the first one");
        equal("1.7.0", Updater.Meta.highest("1.7.0", ""), "nothing new");
        String updSrc = readSource("Updater.java");
        truth(updSrc.contains("return c.getSharedPreferences(OFFERS, Context.MODE_PRIVATE);") && !Updater.OFFERS.equals("home")
                && updSrc.contains("offers(c).edit().putString(K_OFFERED, Meta.highest(offered(c), version)).apply();")
                && !updSrc.contains("U.prefs(c).getString(K_OFFERED"), "what was offered is in this TV's own file: a restore can't bring an offer back or hold one off");
        truth(Backup.Policy.isTransientKey(Updater.K_OFFERED) && "s".equals(Backup.Policy.expectedType(Updater.K_OFFERED)), "what was offered is this TV's, not in a backup");
        truth(home.contains("        if (!resumed || isFinishing() || isDestroyed() || ambient || settingsOver || wakeAt != 0 || sheetOpen() || glassMenu == null) return;"),
                "only on Home with nothing open (the welcome, the picker, What's new, a menu, Details, search)");
        int shows = home.indexOf("glassMenu.offer(Tr.s(R.string.hm_update_title, latest), Tr.s(R.string.hm_update_text),\n"
                + "                new String[] {Tr.s(R.string.upd_install_now_button), Tr.s(R.string.later)}, 1,\n"
                + "                () -> Updater.markOffered(this, latest), which -> {\n"
                + "                    if (which == 0) {\n                        Intent i = new Intent(this, SettingsActivity.class);\n");
        truth(shows > 0 && count(home, "Updater.markOffered(") == 1 && count(home, "glassMenu.offer(") == 1,
                "marked once it's there to see (leaving Home with it open doesn't bring it back), not when it couldn't show; Install now is the first option");
        int focusWait = home.indexOf("        if (!hasWindowFocus()) { // something of Android's is over Home (or Home is still coming to the front)\n"
                + "            offerUpdateSoon(2000);\n            return;\n        }\n");
        truth(focusWait > home.indexOf("    private void maybeOfferUpdate() {") && focusWait < shows, "only when Home has the remote: nothing of Android's over it");
        truth(home.contains("i.putExtra(SettingsActivity.EXTRA_INSTALL_UPDATE, Updater.issueInstallTicket());"), "Install now: Settings, with Home's ticket");
        // Later has the focus, and a press from before it could be seen picks nothing (Codex, RC4)
        truth(GlassMenu.early(KeyEvent.KEYCODE_DPAD_CENTER, 999, 1000) && GlassMenu.early(KeyEvent.KEYCODE_ENTER, 0, 1000)
                && GlassMenu.early(KeyEvent.KEYCODE_NUMPAD_ENTER, 0, 1000) && GlassMenu.early(KeyEvent.KEYCODE_BUTTON_A, 0, 1000),
                "an OK that began before it was armed: nothing");
        truth(!GlassMenu.early(KeyEvent.KEYCODE_DPAD_CENTER, 1000, 1000) && !GlassMenu.early(KeyEvent.KEYCODE_DPAD_CENTER, 1500, 1000), "a press from then on: picks");
        truth(!GlassMenu.early(KeyEvent.KEYCODE_DPAD_CENTER, 5, 0) && !GlassMenu.early(KeyEvent.KEYCODE_DPAD_CENTER, 0, 0), "a menu opened by a press: as before");
        truth(!GlassMenu.early(KeyEvent.KEYCODE_DPAD_DOWN, 5, 1000) && !GlassMenu.early(KeyEvent.KEYCODE_BACK, 5, 1000), "moving and Back: always");
        truth(GlassMenu.ARM_MS >= 190 + 50 && GlassMenu.ARM_MS <= 600, "armed once it has grown in, not much later");
        String gm = readSource("GlassMenu.java");
        truth(gm.contains("|| early(code, ev.getDownTime(), armedAt)); // its press and its release: no pick")
                && gm.contains("        dismissImmediate(false);\n        armedAt = 0; // offer() arms its own after this")
                && gm.contains("        showInternal(title, message, options, initialFocus, -1, pick);\n        if (!(overlay instanceof Overlay)) return;\n        final Overlay ov = (Overlay) overlay;\n"
                        + "        final long openedAt = android.os.SystemClock.uptimeMillis();\n        armedAt = Long.MAX_VALUE; // no OK counts yet"),
                "each option asks; only the offered menu is armed late");
        // Settings starts the update only for Home's ticket (Codex, RC4: Settings can be opened by other apps)
        truth(!Updater.takeInstallTicket(0), "no ticket: nothing");
        long t1 = Updater.issueInstallTicket();
        truth(t1 != 0 && !Updater.takeInstallTicket(t1 + 1) && Updater.takeInstallTicket(t1) && !Updater.takeInstallTicket(t1), "Home's ticket, once");
        long t2 = Updater.issueInstallTicket(), t3 = Updater.issueInstallTicket();
        truth(t2 != t3 && !Updater.takeInstallTicket(t2) && Updater.takeInstallTicket(t3), "only the last one");
        truth(home.contains("if (hasNew) offerUpdateSoon(1500);") && home.contains("offerUpdateSoon(2500); // a version found earlier")
                && count(home, "offerUpdateSoon(1400);") == 2 && home.contains("offerUpdateSoon(800);"),
                "after a check finds one, on Home, and after the picker or What's new");
        truth(home.contains("        U.MAIN.removeCallbacks(wakePicker);\n        U.MAIN.removeCallbacks(updateOffer);"), "not while Home is away");
        truth(settings.contains("long ticket = getIntent().getLongExtra(EXTRA_INSTALL_UPDATE, 0L);")
                && settings.contains("if (Updater.takeInstallTicket(ticket)) root.post(this::installFromHome);")
                && !settings.contains("getBooleanExtra(EXTRA_INSTALL_UPDATE"), "Settings: only with Home's ticket");
        truth(settings.contains("getIntent().removeExtra(EXTRA_INSTALL_UPDATE); // once") && settings.contains("        jumpTo(SettingsIndex.ABOUT);\n"
                + "        if (Updater.isDownloading()) return;\n        if (hasUpdate()) startInAppUpdate();"), "Settings: About & updates, then the one-click update (once)");
        truth(!Tr.s(R.string.hm_update_text).contains("Shield") && Tr.s(R.string.hm_update_text).contains("Settings › Backup & updates"),
                "it says where to find it later");
        equal(0L, Updater.Meta.offerWait(4000, 4000), "a remote still for the whole wait: now");
        equal(0L, Updater.Meta.offerWait(60_000, 4000), "still for long: now");
        equal(101L, Updater.Meta.offerWait(3999, 4000), "a moment short: the rest of the wait");
        equal(4100L, Updater.Meta.offerWait(0, 4000), "a button just now: the whole wait");
        equal(4100L, Updater.Meta.offerWait(-5, 4000), "a time that makes no sense: the whole wait");
        truth(home.contains("long wait = Updater.Meta.offerWait(SystemClock.elapsedRealtime() - lastKeyAt, OFFER_QUIET_MS);")
                && home.contains("        lastInput = System.currentTimeMillis();\n        lastKeyAt = SystemClock.elapsedRealtime();") && HomeActivity.OFFER_QUIET_MS >= 3000,
                "it waits for a still remote, on the clock that never jumps: an OK meant for a card never lands on Install now");
        truth(home.indexOf("long wait = Updater.Meta.offerWait(") < shows, "and isn't shown or marked while it waits");
        String upd = readSource("Updater.java");
        int nn = upd.indexOf("if (block != null) throw new IOException(block);");
        truth(upd.contains("block = Meta.downloadBlock(currentVersion(app), fresh.version);") && nn > 0 && nn < upd.indexOf("con = openGitHub(dlUrl);"),
                "Install now asks GitHub again and downloads nothing that isn't newer");
        truth(upd.contains("                    if (fresh == null) {\n                        block = Meta.downloadBlock(currentVersion(app), \"\");\n"
                + "                        forgetRelease(app); // and Home doesn't offer it again\n                    }"), "GitHub answered with nothing to install: nothing, and it isn't offered again");
        equal("Couldn't read this Vesper's version. Try again in a moment", Updater.Meta.downloadBlock("", "1.7.0"), "its own version unread: says so (not \"latest version (v)\")");
        equal("Couldn't read this Vesper's version. Try again in a moment", Updater.Meta.downloadBlock(null, "1.7.0"), "and when it's missing");
        equal("You're on the latest version (v1.6.0)", Updater.Meta.downloadBlock("1.6.0", "1.6.0"), "the same version: nothing");
        equal("You're on the latest version (v1.7.0)", Updater.Meta.downloadBlock("1.7.0", "1.6.0"), "an older one: nothing");
        truth(Updater.Meta.downloadBlock("1.6.0", "") != null, "no version from GitHub: nothing");
        truth(Updater.Meta.downloadBlock("1.6.0", "1.7.0") == null && Updater.Meta.downloadBlock("1.6.0-beta.11", "1.6.0") == null, "newer: it downloads");
        // only a release, titled with a plain version (Codex, RC4)
        String apk = ",\"assets\":[{\"name\":\"VesperHome.apk\",\"size\":700000,"
                + "\"browser_download_url\":\"https://github.com/KC900/vesper-home/releases/download/latest/VesperHome.apk\"}]}";
        for (String title : new String[] {"Vesper Home v1.7.0", "v1.7.0", "1.7.0", " v1.7.0 "}) {
            Updater.Meta.Release r = Updater.Meta.parseRelease("{\"tag_name\":\"latest\",\"name\":\"" + title + "\"" + apk);
            equal("1.7.0", r == null ? null : r.version, "a release titled " + title);
        }
        for (String title : new String[] {"Vesper Home v1.7.0-beta.1", "1.7.0-beta.1", "12.12.2026", "v1.7", "Vesper Home v1.7.0 (test)",
                "Release 1.7.0", "vesper home v1.7.0", "1.7.0.1", "1234.1.1", ""}) {
            truth(Updater.Meta.parseRelease("{\"tag_name\":\"latest\",\"name\":\"" + title + "\"" + apk) == null, "not a plain version: " + title);
        }
        truth(Updater.Meta.parseRelease("{\"tag_name\":\"latest\",\"name\":\"v1.7.0\",\"prerelease\":true" + apk) == null, "a pre-release: never");
        truth(Updater.Meta.parseRelease("{\"tag_name\":\"latest\",\"name\":\"v1.7.0\",\"draft\": true " + apk) == null, "a draft: never");
        truth(Updater.Meta.parseRelease("{\"tag_name\":\"latest\",\"name\":\"v1.7.0\",\"prerelease\":false,\"draft\":false" + apk) != null, "a release: yes");
        truth(Updater.Meta.parseRelease("{\"author\":{\"prerelease\":true},\"tag_name\":\"latest\",\"name\":\"v1.7.0\"" + apk) != null, "only the release's own flag counts");
        equal("1.7.0", Updater.Meta.parseVersion("{\"tag_name\":\"v1.7.0\",\"name\":\"Spring update\"}"), "a plain tag when the title isn't one");
        // the adb switch to see the notice before a newer release exists (behind the DUMP permission, like crash_guard)
        String cfg = readSource("ConfigReceiver.java");
        int un = cfg.indexOf("String notice = intent.getStringExtra(\"update_notice\");");
        truth(un > 0 && un < cfg.indexOf("SharedPreferences.Editor ed") && cfg.contains("Updater.fromAdb(context, notice);\n            return;"),
                "adb: update_notice is read on its own, before any other setting");
        truth(upd.contains("if (\"clear\".equals(v)) e.remove(K_LATEST).remove(K_CHECKED_AT);")
                && upd.contains("e.putString(K_LATEST, v);\n        else return;\n        offers(c).edit().remove(K_OFFERED).apply(); // offered again"),
                "adb: a version number (offered again) or clear, nothing else");
        truth("9.9.9".matches("\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}") && !"9.9.9-x".matches("\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}") && upd.contains("v.matches(\"\\\\d{1,3}\\\\.\\\\d{1,3}\\\\.\\\\d{1,3}\")"),
                "adb: only plain version numbers");
    }

    /** RC5 rechecked by Codex (its run stopped before the report; these are what it had found): held keys, the notice's arming, versions. */
    private static void v160Rc5Checks() throws Exception {
        String intro = readSource("IntroSky.java"), home = readSource("HomeActivity.java"), gm = readSource("GlassMenu.java");
        String upd = readSource("Updater.java"), settings = readSource("SettingsActivity.java");
        int dn = KeyEvent.ACTION_DOWN, up = KeyEvent.ACTION_UP, many = KeyEvent.ACTION_MULTIPLE;
        int ok = KeyEvent.KEYCODE_DPAD_CENTER, upKey = KeyEvent.KEYCODE_DPAD_UP, back = KeyEvent.KEYCODE_BACK;

        // ---- 1. Held buttons: each one stays out of Home until its own release
        IntroSky.KeyGate g = new IntroSky.KeyGate();
        g.took(upKey, 5, 8800);
        truth(g.swallow(dn, upKey, 5, 8800) && g.swallow(dn, upKey, 5, 8800) && g.holding(), "Up held: however many repeats");
        truth(g.swallow(many, upKey, 5, 8800) && g.swallow(dn, upKey, 5, 8800), "an ACTION_MULTIPLE of it doesn't end it (Codex, RC5)");
        g.took(ok, 5, 9020); // OK pressed on the welcome while Up is still held
        truth(g.swallow(up, ok, 5, 9020), "OK's release: not Home's");
        truth(g.swallow(dn, upKey, 5, 8800), "Up still held after a second button on the welcome: not Home's (Codex, RC5: the focus moved)");
        truth(!g.swallow(dn, ok, 6, 9380) && g.swallow(dn, upKey, 5, 8800), "a second remote's new press on Home: Home's, and Up stays out (Codex, RC5)");
        truth(!g.swallow(dn, back, 5, 9500) && g.swallow(dn, upKey, 5, 8800), "a new press of another button: Home's, and Up stays out");
        truth(g.swallow(up, upKey, 5, 8800) && !g.holding() && !g.swallow(dn, upKey, 5, 9600), "Up's release ends it; Up pressed again is Home's");
        long late = 3_000_000_123L; // uptime past 2^31 ms (25 days up)
        g.took(ok, 5, late);
        truth(g.swallow(dn, ok, 5, late) && !g.swallow(dn, ok, 5, late + (1L << 32)) && !g.swallow(dn, ok, 5, (int) late),
                "down times are kept whole (a TV up for weeks)");
        truth(g.swallow(up, ok, 5, late) && !g.holding(), "and released");
        int downKey = KeyEvent.KEYCODE_DPAD_DOWN;
        g.took(upKey, 5, 100);
        g.took(downKey, 5, 110);
        for (int i = 0; i < 20; i++) g.took(upKey, 5, 100); // Up's repeats, each noted again by the welcome
        truth(g.swallow(dn, downKey, 5, 110) && g.swallow(dn, upKey, 5, 100), "one held button's repeats don't push another held one out");
        for (int i = 1; i <= IntroSky.KeyGate.MAX - 2; i++) g.took(ok, 5, 200 + i); // now full
        g.took(ok, 5, 999);
        truth(!g.swallow(dn, upKey, 5, 100) && g.swallow(dn, downKey, 5, 110) && g.swallow(dn, ok, 5, 200 + IntroSky.KeyGate.MAX - 2)
                && g.swallow(dn, ok, 5, 999), "more held than it keeps: the oldest goes, the rest stay");
        g.clear();
        g.took(ok, 5, 50);
        truth(g.swallow(up, ok, 5, 50) && !g.swallow(dn, ok, 5, -1) && !g.swallow(up, ok, 5, -1), "no down time: never one of them, not even a freed place");
        truth(intro.contains("            if (action == KeyEvent.ACTION_DOWN) took(code, device, downTime);\n"
                + "            else swallow(action, code, device, downTime); // let go while it's still up\n            return true;"),
                "the welcome's own window: a release just ends that press");

        // ---- 2. The welcome's clock and its end, exactly once
        long big = 5_000_000_000L;
        equal(big + IntroSky.LIFT_AT + IntroSky.LIFT_MS, IntroSky.goneAt(false, big, -1), "a TV up for weeks: the same five seconds");
        equal(big + 100 + IntroSky.SKIP_MS, IntroSky.goneAt(false, big, big + 100), "and skipped");
        equal(big, IntroSky.lastShown(IntroSky.shownNote(7, big), 7, big + 100), "the shown note keeps big times whole");
        truth(intro.contains("                sky.startAt = SystemClock.uptimeMillis();") && !intro.contains("startAt = SystemClock.elapsedRealtime()")
                && intro.contains("        void skip() {\n            if (done || sky.skipAt >= 0) return;\n            sky.skipAt = SystemClock.uptimeMillis();\n"),
                "one clock (uptime, the main thread's): skipped once, a second button doesn't push its end later");
        truth(intro.contains("        private void finish() {\n            if (done) return;\n            done = true;\n            close();\n            if (onGone != null) onGone.run();\n        }\n"),
                "what follows it runs once");

        // ---- 3. Who's watching after it, when Home is back in front
        truth(home.contains("        if (wakeAt == 0 || !resumed || isFinishing() || isDestroyed()) return; // not in front: next onResume\n"),
                "only on a Home in front");
        truth(home.contains("            else fadeUi(true);\n        }\n        if (wakeAt != 0) U.MAIN.post(wakePicker);\n    }"), "a start still to ask about: asked when Home is back");

        // ---- 4. The update notice: OK counts once it's there to see (Codex, RC5: a slow first frame)
        equal(1300L, GlassMenu.armAt(1000, 1100, 1f), "faded in early: never sooner than ARM_MS");
        equal(2500L, GlassMenu.armAt(1000, 2500, 1f), "a TV slow to draw it: from the frame it's there");
        equal(Long.MAX_VALUE, GlassMenu.armAt(1000, 2500, 0.5f), "half faded in: not yet");
        equal(Long.MAX_VALUE, GlassMenu.armAt(1000, 1000, 0f), "not drawn yet: not yet");
        equal(Long.MAX_VALUE, GlassMenu.armAt(1000, 5000, 0.97f), "almost: not yet");
        equal(1301L, GlassMenu.armAt(1000, 1301, GlassMenu.SEEN_ALPHA), "fully there by its own measure");
        truth(GlassMenu.early(ok, 2499, GlassMenu.armAt(1000, 2500, 1f)) && !GlassMenu.early(ok, 2500, GlassMenu.armAt(1000, 2500, 1f)),
                "an OK from before the slow frame: nothing; from then on: picks");
        truth(GlassMenu.early(ok, Long.MAX_VALUE - 1, Long.MAX_VALUE), "while it isn't there: no OK counts");
        truth(GlassMenu.early(KeyEvent.KEYCODE_SPACE, 0, 1000), "a keyboard's space counts as OK too");
        truth(gm.contains("                if (overlay != ov) return; // closed or replaced before it was seen\n"
                + "                long at = seenAt(ov.isShown() && ov.getWindowVisibility() == View.VISIBLE, openedAt,\n"
                + "                        android.os.SystemClock.uptimeMillis(), ov.getAlpha());\n")
                && gm.contains("                    ov.whenShown = this;\n                    return;\n                }\n"
                + "                if (at == Long.MAX_VALUE) {\n                    ov.postOnAnimation(this); // next frame\n                    return;\n                }\n"
                + "                armedAt = at;\n                if (onSeen != null) onSeen.run();\n") && count(gm, "onSeen.run()") == 1,
                "checked each frame; armed and marked as seen once, never after it went, never before it's there");
        truth(gm.contains("            if (i == wantFocus || focusBtn == null) focusBtn = row;"), "the focus starts where it's asked to (Later)");
        truth(home.contains("        if (wait > 0) { // someone is pressing buttons"), "any wait still to go: later");
        truth(home.contains("                        openSettings(i);\n                    }\n                });\n    }"), "Later does nothing");
        truth(upd.contains("    static String offered(Context c) {\n        return offers(c).getString(K_OFFERED, \"\");\n    }"), "what was offered is read back from this TV's file");

        // ---- 5. Versions: never made up, never from a backup
        equal("Couldn't read this Vesper's version. Try again in a moment", Updater.Meta.upToDate(""), "unread: says so");
        equal("Couldn't read this Vesper's version. Try again in a moment", Updater.Meta.upToDate(null), "missing: says so");
        equal("You're on the latest version (v1.6.0)", Updater.Meta.upToDate("1.6.0"), "read: says which");
        equal("GitHub has no version to install right now. Try again later", Updater.Meta.downloadBlock("1.6.0", null), "no version from GitHub (null)");
        equal("Couldn't read this Vesper's version. Try again in a moment", Updater.Meta.downloadBlock("", ""), "its own version unread comes first");
        truth(settings.contains("say(Updater.Meta.upToDate(Updater.currentVersion(this)), Toast.LENGTH_SHORT);")
                && !settings.contains("return \"1.0\";") && !settings.contains("latest version (v\" + version()"),
                "Settings' own check: the same words, never \"v1.0\" for a version it couldn't read (Codex, RC5)");
        truth(settings.contains("        String v = Updater.currentVersion(this);\n        return v.isEmpty() ? \"?\" : v;"), "and it shows \"?\" for one it can't read");
        equal("1.7.0", Updater.Meta.plainVersion("1.7.0"), "a plain version is kept");
        for (String v : new String[] {"1.9.9-beta.1", "v1.7.0", " 1.7.0", "1.7", "1.7.0.1", "1234.1.1", "", null}) {
            equal("", Updater.Meta.plainVersion(v), "not kept as GitHub's latest: " + v);
        }
        truth(upd.contains("return Meta.plainVersion(U.prefs(c).getString(K_LATEST, \"\"));"), "what's stored is checked when it's read");
        for (String k : new String[] {"upd_latest", "upd_apk_url", "upd_apk_sha", "upd_checked_at", Updater.K_OFFERED, null}) {
            truth(!Backup.Policy.shouldRestoreKey(k), "never restored from a backup: " + k);
        }
        truth(Backup.Policy.shouldRestoreKey(U.P_AUTO_UPD_CHECK) && Backup.Policy.shouldRestoreKey("theme"), "the update switch itself is a setting: restored");
        truth(upd.contains("            boolean got = false;\n            try {\n                String body = Http.get(RELEASE_API); // only a 200 from GitHub gets here\n                got = true;\n                rel = Meta.parseRelease(body);")
                && upd.contains("                } else if (answered) {\n                    forgetRelease(app); // GitHub has nothing to install now")
                && upd.contains("        U.prefs(app).edit().remove(K_LATEST).remove(K_APK_URL).remove(K_APK_SHA)\n"),
                "GitHub answered without a release to install: what it had before isn't offered (Codex, RC5)");
        truth(upd.contains("                // version couldn't be read (RC5): nothing to install\n                if (block != null) throw new IOException(block);")
                && count(upd, "block = null") == 1 && count(upd, "block = Meta.downloadBlock(") == 2, "a blocked download stops before it starts");
    }

    /** A fade length for v160Beta11Checks (FocusRing's real one is V.FOCUS_MS, an Android class). */
    private static final int V_FOCUS_FADE = 160;

    /** Stand-ins for a copy of Home and of the plain screen (the guard only compares them). */
    private static final Object HOME_COPY = new Object(), SAFE_COPY = new Object();

    /** Two copies of Home overlapping, found on the Shield with beta.7 (1.6.0-beta.8). */
    private static void v160Beta8Checks() throws Exception {
        final int v = 105998;
        java.io.File dir = java.nio.file.Files.createTempDirectory("vesper-guard8").toFile();
        java.io.File file = new java.io.File(dir, "crash_guard");
        Throwable looper = faultIn("android.os.Handler", "android.os.Looper"); // no Home code in the trace
        final Object first = new Object(), second = new Object(), plain = new Object(), plain2 = new Object();
        try {
            // a new copy comes up (onCreate, onResume), then the old one stops: Home is still up
            CrashGuard.homeUp(first, true);
            CrashGuard.homeUp(first, false); // first's onPause
            CrashGuard.homeUp(second, true);
            CrashGuard.homeUp(second, true);
            CrashGuard.homeUp(first, false); // first's onStop, after second's onResume
            CrashGuard.homeUp(first, false); // and its onDestroy
            CrashGuard.handler(file, v, 3, () -> 1000L, null).uncaughtException(Thread.currentThread(), looper);
            equal(1, CrashGuard.read(file).times.length, "an old copy closing after a new one came up: a stop is still Home's");
            CrashGuard.homeUp(second, false);
            CrashGuard.handler(file, v, 3, () -> 2000L, null).uncaughtException(Thread.currentThread(), looper);
            equal(1, CrashGuard.read(file).times.length, "the copy in front left too: not Home's");
            CrashGuard.homeUp(second, true);
            CrashGuard.homeUp(first, true);
            CrashGuard.homeUp(first, false);
            CrashGuard.handler(file, v, 3, () -> 3000L, null).uncaughtException(Thread.currentThread(), looper);
            equal(1, CrashGuard.read(file).times.length, "the last copy to come up is the one: when it leaves, Home isn't up");

            // the plain screen the same way: an old copy going away leaves the new one marked
            file.delete();
            CrashGuard.write(file, CrashGuard.Tally.held(1000L, 3, v));
            CrashGuard.safeUp(plain, true);
            CrashGuard.safeUp(plain, false);
            CrashGuard.safeUp(plain2, true);
            CrashGuard.safeUp(plain, false);
            CrashGuard.handler(file, v, 3, () -> 4000L, null).uncaughtException(Thread.currentThread(), looper);
            truth(!file.exists(), "a newer plain screen up: its fault, the hold is dropped");
            CrashGuard.safeUp(plain2, false);
            CrashGuard.write(file, CrashGuard.Tally.held(1000L, 3, v));
            CrashGuard.handler(file, v, 3, () -> 5000L, null).uncaughtException(Thread.currentThread(), faultIn("com.vesper.home.SettingsActivity"));
            truth(CrashGuard.read(file).holds(v), "no plain screen up: a fault in Settings keeps the hold");

            java.util.concurrent.atomic.AtomicReference<Object> ref = new java.util.concurrent.atomic.AtomicReference<>();
            CrashGuard.mark(ref, first, true);
            CrashGuard.mark(ref, second, false);
            truth(ref.get() == first, "another copy leaving doesn't clear it");
            CrashGuard.mark(ref, first, false);
            truth(ref.get() == null, "its own copy leaving does");
        } finally {
            CrashGuard.homeUp(first, false);
            CrashGuard.homeUp(second, false);
            CrashGuard.safeUp(plain, false);
            CrashGuard.safeUp(plain2, false);
            file.delete();
            new java.io.File(dir, "crash_guard.new").delete();
            dir.delete();
        }
        String guard = readSource("CrashGuard.java").replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\n]*", "");
        truth(guard.contains("int w = whose(homeUp.get() != null, safeUp.get() != null, error);"), "the handler reads both marks");
        truth(!guard.contains("volatile boolean homeUp") && !guard.contains("volatile boolean safeUp"), "no shared on/off flag left");
    }

    /** Codex's review of beta.6 (1.6.0-beta.7). */
    private static void v160Beta7Checks() throws Exception {
        final int v = 105997;
        final long t0 = 600_000L, min = 60_000L;
        CrashGuard.Tally none = CrashGuard.Tally.EMPTY;
        String home = "com.vesper.home.HomeActivity";

        // 1. The plain screen up: any fault is its own, even one only Android's drawing code shows (Codex's first P2)
        Throwable drawing = faultIn("android.view.View", "android.view.ViewRootImpl", "android.os.Looper");
        equal(CrashGuard.PLAIN_SCREENS, CrashGuard.whose(false, true, drawing), "plain screen up, a fault in Android's drawing: its own");
        equal(CrashGuard.PLAIN_SCREENS, CrashGuard.whose(true, true, faultIn(home)), "plain screen up: comes first, even with Home's marker left on");
        equal(CrashGuard.PLAIN_SCREENS, CrashGuard.whose(true, false, faultIn("com.vesper.home.SafeActivity")), "its own code in the trace: its own");
        equal(CrashGuard.NOBODYS, CrashGuard.whose(false, false, faultIn("com.vesper.home.SettingsActivity")),
                "the plain screen paused under Vesper settings, Settings at fault: nobody's, the hold stays");
        equal(CrashGuard.HOMES, CrashGuard.whose(true, false, drawing), "Home up: Home's, as before");
        equal(CrashGuard.HOMES, CrashGuard.whose(false, false, faultIn(home)), "Home's own code: Home's, as before");

        java.io.File dir = java.nio.file.Files.createTempDirectory("vesper-guard7").toFile();
        java.io.File file = new java.io.File(dir, "crash_guard");
        final long[] clock = {t0};
        final java.util.List<Throwable> handedOn = new java.util.ArrayList<>();
        Thread.UncaughtExceptionHandler android = (thread, error) -> handedOn.add(error);
        try {
            CrashGuard.write(file, CrashGuard.Tally.held(t0, 7, v));
            CrashGuard.safeUp(SAFE_COPY, true);
            CrashGuard.handler(file, v, 7, () -> clock[0], android).uncaughtException(Thread.currentThread(), drawing);
            truth(!file.exists(), "the plain screen up and a drawing fault: the hold is dropped, Home gets its tries back");
            CrashGuard.write(file, CrashGuard.Tally.held(t0, 7, v));
            CrashGuard.safeUp(SAFE_COPY, false);
            CrashGuard.handler(file, v, 7, () -> clock[0], android).uncaughtException(Thread.currentThread(), drawing);
            truth(CrashGuard.read(file).holds(v), "paused under Vesper settings: a fault there keeps the hold");
            equal(2, handedOn.size(), "both reached Android's own handler");

            // 2. One stop per process: a second failing thread isn't a second stop (side note: lost counts)
            file.delete();
            CrashGuard.homeUp(HOME_COPY, true);
            Thread.UncaughtExceptionHandler once = CrashGuard.handler(file, v, 7, () -> clock[0], android);
            once.uncaughtException(Thread.currentThread(), faultIn(home));
            clock[0] += 1;
            once.uncaughtException(Thread.currentThread(), faultIn(home));
            once.uncaughtException(Thread.currentThread(), faultIn(home));
            equal(1, CrashGuard.read(file).times.length, "three threads failing in one process: one stop");
            equal(5, handedOn.size(), "and every one still reaches Android's handler");
            final java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1);
            final Thread.UncaughtExceptionHandler race = CrashGuard.handler(file, v, 7, () -> clock[0], (t, e) -> {});
            Thread[] threads = new Thread[8];
            for (int i = 0; i < threads.length; i++) {
                threads[i] = new Thread(() -> {
                    try { go.await(); } catch (InterruptedException ignored) {}
                    race.uncaughtException(Thread.currentThread(), faultIn(home));
                });
                threads[i].start();
            }
            go.countDown();
            for (Thread t : threads) t.join(5000);
            equal(2, CrashGuard.read(file).times.length, "eight at once in the next process: one more stop, the file whole");

            // 3. Counted from the TV's start (Codex's P3): a clock that's set, or a restart, never makes old stops recent
            CrashGuard.Tally a = none.afterCrash(t0, 7, v, ""), b = a.afterCrash(t0 + min, 7, v, "");
            truth(!b.afterCrash(t0 + 2 * min, 8, v, "").holds(v) && b.afterCrash(t0 + 2 * min, 8, v, "").times.length == 1,
                    "two stops, the TV restarts, a stop right after: a first stop, not a third");
            truth(b.afterCrash(t0 + 2 * min, 7, v, "").holds(v), "the same start: three in a row");
            CrashGuard.Tally held = b.afterCrash(t0 + 2 * min, 7, v, "");
            truth(held.afterCrash(5_000L, 8, v, "").holds(v), "a hold stays across a restart");
            truth(CrashGuard.Tally.parse(held.format()).holds(v), "and across reading it back");
            equal(7L, CrashGuard.Tally.parse(held.format()).boot, "the start is kept in the file");
            truth(!CrashGuard.Tally.onProbation(t0, 7).afterCrash(t0 + 1000, 8, v, "").holds(v),
                    "Try again, then a restart: the next stop is a first one");
            truth(CrashGuard.Tally.onProbation(t0, 7).afterCrash(t0 + 1000, 7, v, "").holds(v), "the same start: held again after one");
            equal(7L, CrashGuard.Tally.held(t0, 7, v).boot, "the ADB hold is in this start");
            truth(CrashGuard.Tally.parse("1 " + v + " 5 6 7").times.length == 0 && !CrashGuard.Tally.parse("1 " + v + " 5 6 7").holds(v),
                    "a beta.5/beta.6 file (wall clock) isn't read as times since the start");

            // 4. Written whole: no half file, nothing left beside it
            file.delete();
            CrashGuard.write(file, held);
            truth(CrashGuard.read(file).holds(v) && !new java.io.File(dir, "crash_guard.new").exists(), "written, and the spare is gone");
            CrashGuard.write(file, none);
            equal("2 0 0", new String(java.nio.file.Files.readAllBytes(file.toPath()), java.nio.charset.StandardCharsets.US_ASCII),
                    "replaced, not added to");
            String guard = readSource("CrashGuard.java");
            int w = guard.indexOf("static void write(File f, Tally t)");
            String write = guard.substring(w, guard.indexOf("\n    }\n", w));
            truth(write.contains("File next = new File(f.getPath() + \".new\");") && write.indexOf("next.renameTo(f)") > write.indexOf("out.write(bytes);"),
                    "the new tally goes to a file beside it first, then takes its place");
        } finally {
            CrashGuard.homeUp(HOME_COPY, false);
            CrashGuard.safeUp(SAFE_COPY, false);
            file.delete();
            new java.io.File(dir, "crash_guard.new").delete();
            dir.delete();
        }

        // 5. Wired in (source)
        String safe = readSource("SafeActivity.java");
        String code = safe.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\n]*", "");
        String create = code.substring(code.indexOf("protected void onCreate(Bundle b) {"));
        truth(create.indexOf("CrashGuard.safeUp(this, true);") >= 0 && create.indexOf("CrashGuard.safeUp(this, true);") < create.indexOf("setContentView("),
                "the plain screen is marked before its first layout");
        String resume = code.substring(code.indexOf("protected void onResume() {"), code.indexOf("protected void onPause() {"));
        truth(resume.contains("CrashGuard.safeUp(this, true);"), "and again when it's back in front");
        String pause = code.substring(code.indexOf("protected void onPause() {"));
        pause = pause.substring(0, pause.indexOf("\n    }"));
        truth(pause.contains("CrashGuard.safeUp(this, false);"), "and unmarked when it's paused");
        String gone = code.substring(code.indexOf("protected void onDestroy() {"));
        gone = gone.substring(0, gone.indexOf("\n    }"));
        truth(gone.contains("CrashGuard.safeUp(this, false);"), "and when it's gone");
        String goHome = code.substring(code.indexOf("private void goHome() {"));
        goHome = goHome.substring(0, goHome.indexOf("} catch"));
        truth(goHome.indexOf("finish();") > goHome.indexOf("startActivity("), "going Home closes the plain screen (Codex's surviving mutation)");
        String guard = readSource("CrashGuard.java");
        String g = guard.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\n]*", "");
        String version = g.substring(g.indexOf("private static int version(Context c) {"));
        version = version.substring(0, version.indexOf("\n    }"));
        truth(version.contains("return versionOf(() -> {") && version.contains("c.getPackageManager().getPackageInfo(c.getPackageName(), 0);")
                && version.contains("return buildKey(p.versionCode, p.versionName);"),
                "the hold belongs to the installed build (Codex's surviving mutation; versionOf runs in v160Beta9Checks, buildKey in v160Beta11Checks)");
        truth(g.contains("handler(file(app), version(app), bootId(app),\n                android.os.SystemClock::elapsedRealtime,"),
                "installed with the installed version, this start and the time since it");
        truth(!g.contains("System.currentTimeMillis()"), "the wall clock isn't used at all (beta.9: not even to guess the start)");
        truth(g.contains("bootCount(() -> android.provider.Settings.Global.getInt(c.getContentResolver(), android.provider.Settings.Global.BOOT_COUNT, -1));"),
                "Android's count of starts");
        truth(g.contains("Tally.onProbation(android.os.SystemClock.elapsedRealtime(), bootId(c))")
                && g.contains("Tally.held(android.os.SystemClock.elapsedRealtime(), bootId(c), version(c))"), "Try again and the ADB hold too");

        // 6. Photos off before the first one is up: back to the film in focus (Codex's second P2)
        truth(HomeActivity.leavingWallpapers(false, false, true), "a photo on its way, photos off: the film comes back");
        truth(HomeActivity.leavingWallpapers(false, true, false), "a photo up, photos off: as before");
        truth(!HomeActivity.leavingWallpapers(false, false, false), "nothing of the photos left: nothing to do");
        truth(!HomeActivity.leavingWallpapers(true, true, true), "photos still on: they stay");
        String h = readSource("HomeActivity.java").replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//[^\n]*", "");
        String show = h.substring(h.indexOf("private void showWallpaperId("));
        show = show.substring(0, show.indexOf("\n    }\n"));
        truth(show.indexOf("wpAsked = true;") > show.indexOf("final int token = ++wpToken;") && show.indexOf("wpAsked = false;") > show.indexOf("wpActive = true;"),
                "asked for with its token, no longer only asked once it's up");
        String changed = h.substring(h.indexOf("void wallpapersChanged("));
        changed = changed.substring(0, changed.indexOf("\n    }\n"));
        truth(changed.contains("} else if (leavingWallpapers(false, wpActive, wpAsked)) {"), "photos switched off: also while one is on its way");
        truth(h.contains("if (leavingWallpapers(wallpaperMode(), wpActive, wpAsked)) leaveWallpapers();"), "a profile without photos: the same");
        String leave = h.substring(h.indexOf("private void leaveWallpapers() {"));
        leave = leave.substring(0, leave.indexOf("\n    }\n"));
        truth(leave.contains("wpToken++;") && leave.contains("wpAsked = false;") && leave.contains("showBackdrop(lastHero.key, lastHero.art, heroToken);"),
                "the photo on its way is dropped, the film in focus asked for");
        truth(count(h, "wpAsked = false;") >= 4, "cleared wherever the film or Live TV takes the backdrop, and when pictures are let go");

        // 7. The art frame waits while a sheet is open (Codex's side note: decided as waiting)
        String tick = h.substring(h.indexOf("private final Runnable idleTick"));
        tick = tick.substring(0, tick.indexOf("enterAmbient()"));
        truth(tick.contains("boolean reading = sheetOpen();"), "the idle tick counts any sheet as reading");
        String open = h.substring(h.indexOf("private boolean sheetOpen() {"));
        open = open.substring(0, open.indexOf("\n    }\n"));
        for (String sheet : new String[] {"profileOverlay", "whatsNew", "glassMenu", "detailsSheet", "searchSheet"})
            truth(open.contains("(" + sheet + " != null && " + sheet + ".isOpen())"), "a sheet that holds the art frame back: " + sheet);
        truth(h.contains("if (sheetOpen()) return super.dispatchKeyEvent(e);"), "the same sheets the keys go to");

        // 8. More from: only the newest waiting refresh (side note: an unbounded queue)
        java.util.concurrent.ThreadPoolExecutor more = DetailsSheet.newestOnly();
        try {
            final java.util.concurrent.CountDownLatch hold = new java.util.concurrent.CountDownLatch(1), started = new java.util.concurrent.CountDownLatch(1);
            final java.util.List<Integer> ran = java.util.Collections.synchronizedList(new java.util.ArrayList<Integer>());
            more.execute(() -> { started.countDown(); try { hold.await(); } catch (InterruptedException ignored) {} ran.add(0); });
            truth(started.await(5, java.util.concurrent.TimeUnit.SECONDS), "test setup: one running");
            for (int i = 1; i <= 20; i++) { final int n = i; more.execute(() -> ran.add(n)); }
            equal(1, more.getQueue().size(), "twenty titles later: one waiting");
            hold.countDown();
            more.shutdown();
            truth(more.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS), "test setup: done");
            equal(java.util.Arrays.asList(0, 20), new java.util.ArrayList<>(ran), "the one running finishes, then the newest");
        } finally {
            more.shutdownNow();
        }
        truth(DetailsSheet.MORE instanceof java.util.concurrent.ThreadPoolExecutor
                && ((java.util.concurrent.ThreadPoolExecutor) DetailsSheet.MORE).getMaximumPoolSize() == 1
                && ((java.util.concurrent.ThreadPoolExecutor) DetailsSheet.MORE).getQueue().remainingCapacity() == 1, "MORE is that queue");
    }

    private static String readSource(String file) throws Exception {
        return new String(java.nio.file.Files.readAllBytes(new java.io.File("launcher/src/com/vesper/home/" + file).toPath()),
                java.nio.charset.StandardCharsets.UTF_8);
    }

    /** Every part is there, in this order (a missing one fails: indexOf's -1 can't pass an ordering check). */
    private static boolean ordered(String s, String... parts) {
        int at = -1;
        for (String part : parts) {
            int i = s.indexOf(part, at + 1);
            if (i < 0 || i <= at) return false;
            at = i;
        }
        return true;
    }

    private static int count(String s, String part) {
        int n = 0;
        for (int at = s.indexOf(part); at >= 0; at = s.indexOf(part, at + part.length())) n++;
        return n;
    }

    private static void v160GlideChecks() throws Exception {
        // the ring's glide
        equal(0, Glide.glideMs(true, true, false, 300, 300), "Reduced motion: the ring jumps");
        equal(0, Glide.glideMs(false, false, false, 300, 300), "a ring that wasn't showing appears in place");
        equal(0, Glide.glideMs(false, true, true, 300, 300), "a run of presses doesn't wait for the ring");
        equal(Glide.GLIDE_MS, Glide.glideMs(false, true, false, 300, 300), "one card over");
        equal(Glide.GLIDE_MS, Glide.glideMs(false, true, false, 0, 300), "the same place (a refilled row)");
        equal(Glide.GLIDE_MS, Glide.glideMs(false, true, false, 300, 0), "an unmeasured card counts as one");
        equal(Glide.GLIDE_MS + Glide.GLIDE_STEP_MS, Glide.glideMs(false, true, false, 600, 300), "two cards over");
        equal(Glide.GLIDE_MAX_MS, Glide.glideMs(false, true, false, 30000, 300), "far away still lands quickly");
        equal(Glide.GLIDE_MS, Glide.glideMs(false, true, false, -300, 300), "leftwards is the same");
        truth(Glide.GLIDE_MAX_MS <= 200 && Glide.GLIDE_MS < Glide.QUICK_MS + 60, "the glide stays short");
        truth(Glide.ZOOM > 1f && Glide.ZOOM < V.FOCUS_ZOOM, "the shelves' zoom is subtler than elsewhere");
        // key runs
        truth(Glide.repeating(1, 5000), "a held key repeats");
        truth(Glide.repeating(0, 90), "presses 90 ms apart are a run");
        truth(!Glide.repeating(0, Glide.QUICK_MS), "a press after a pause glides");
        truth(!Glide.repeating(0, -1), "the first press glides");
        // easing
        equal(0f, Glide.ease(-1f), "eases from the start");
        equal(1f, Glide.ease(2f), "lands exactly");
        truth(Glide.ease(0.5f) > 0.5f, "fast start");
        float prev = 0f;
        boolean up = true;
        for (int i = 1; i <= 20; i++) {
            float v = Glide.ease(i / 20f);
            if (v < prev) up = false;
            prev = v;
        }
        truth(up && Math.abs(prev - 1f) < 1e-6, "eases steadily up to the card");
        // the card under this one
        int[] l = {0, 200, 400, 600}, r = {180, 380, 580, 780};
        equal(1, Glide.column(l, r, 250), "inside a card");
        equal(0, Glide.column(l, r, 0), "a card's left edge is its own");
        equal(0, Glide.column(l, r, 180), "just past a card's right edge: still the nearest");
        equal(1, Glide.column(l, r, 191), "in a gap: the nearer card");
        equal(0, Glide.column(l, r, 189), "in a gap: the nearer card, the other way");
        equal(0, Glide.column(l, r, 190), "halfway between two cards: the left one");
        equal(3, Glide.column(l, r, 5000), "past the row's end: its last card");
        equal(0, Glide.column(l, r, -300), "before the start (the row scrolled): the first card");
        equal(-1, Glide.column(new int[0], new int[0], 100), "an empty row");
        int[] wl = {-500, -300, -100, 100, 300}, wr = {-320, -120, 80, 280, 480};
        equal(3, Glide.column(wl, wr, 150), "a scrolled row picks the card on screen under focus");
        // GitHub #14 (1.8.1): the first card wholly under the one you're on, else the one under its middle
        int[] pl = {-3, 111, 225, 339}, pr = {106, 220, 334, 448}; // posters at Compact (Classic), frames 3 px wider
        int cwL = 0, cwR = 217;                                     // the Continue watching card above them, at the row's start
        equal(1, Glide.column(pl, pr, Glide.centreOf(cwL, cwR - cwL, 1f)), "Compact: its middle is past the first poster");
        equal(0, Glide.firstUnder(pl, pr, cwL, cwR), "so the first poster, under its start, goes first");
        equal(0, Glide.firstUnder(new int[] {-3, 127, 257}, new int[] {122, 252, 382}, 0, 216), "Normal: the same poster as before");
        equal(0, Glide.firstUnder(new int[] {0, 200, 400}, new int[] {180, 380, 580}, 0, 180), "one width, in line: the card the middle rule picks too");
        equal(-1, Glide.firstUnder(new int[] {30, 230}, new int[] {210, 410}, 0, 180), "one width, out of line: the middle rule");
        equal(-1, Glide.firstUnder(new int[] {0, 230}, new int[] {217, 447}, -3, 106), "Up from a poster: no wide card fits under it");
        equal(-1, Glide.firstUnder(new int[] {0, 0}, new int[] {0, 0}, 0, 217), "cards not laid out yet don't count");
        equal(3, Glide.firstUnder(new int[] {-500, -300, -100, 100}, new int[] {-397, -197, 3, 203}, 0, 217), "a scrolled row: the poster on screen under it");
        String col = cut(readSource("HomeActivity.java"), "private boolean moveByColumn(final View f, final boolean down, int waited) {",
                "private static int[] widthsOf(");
        truth(ordered(col, "int pick = Glide.column(lefts, rights, centre);",
                "int under = Glide.firstUnder(lefts, rights, fromLeft, fromLeft + f.getWidth());", "if (under >= 0) pick = under;",
                "return pick >= 0 && cards.get(pick).requestFocus();"), "the card under its start goes before the middle rule (#14)");
        // the next row by height
        int[] tops = {600, 300, 900};
        equal(2, Glide.nextRow(tops, 0, true), "down to the next one below");
        equal(1, Glide.nextRow(tops, 0, false), "up to the next one above");
        equal(-1, Glide.nextRow(tops, 2, true), "nothing below the bottom row");
        equal(-1, Glide.nextRow(tops, 1, false), "nothing above the top row");
        equal(0, Glide.nextRow(new int[] {500, 100, 700}, 1, true), "the nearest, not the first listed");
        equal(2, Glide.nextRow(new int[] {500, 100, 300}, 0, false), "the nearest above, even out of order");
        // focus kept by identity (shared with Continue watching)
        equal(2, HomeActivity.preservedIndex(Arrays.asList("svc:a", "svc:b", "svc:c"), "svc:c", 0), "a pinned service moved: focus follows it");
        equal(1, HomeActivity.preservedIndex(Arrays.asList("app:a", "app:c", "app:*all"), "app:b", 1), "an app that left: the one in its place");
        // Reduced motion: per profile, in backups, and in Search settings
        truth(Arrays.asList(Profiles.PERSONAL_BOOLEANS).contains(U.P_REDUCED_MOTION), "Reduced motion is per profile");
        equal("b", Backup.Policy.expectedType(U.P_REDUCED_MOTION), "Reduced motion backs up as a switch");
        SettingsIndex.Def rm = SettingsIndex.byId("look.reduced_motion");
        truth(rm != null && "look".equals(rm.cat), "Reduced motion is under Look & feel");
        truth(SettingsIndex.find(SettingsIndex.defs(), "motion", "shield", 3).get(0) == rm, "search finds it");
        // 1.6.0 RC3: the Welcome animation shares the word, so Reduced motion is 4th of the 6 results Settings shows
        truth(SettingsIndex.find(SettingsIndex.defs(), "animation", "shield", 4).contains(rm), "and next to Animation speed");
        truth(SettingsIndex.find(SettingsIndex.defs(), "zoom", "shield", 3).contains(rm), "and by what it does");
        // Home's focus animations all go through Reduced motion
        String home = new String(java.nio.file.Files.readAllBytes(
                java.nio.file.Paths.get("launcher/src/com/vesper/home/HomeActivity.java")), "UTF-8");
        truth(!home.contains("setDuration(V.FOCUS_MS)"), "every focus fade on Home follows Reduced motion");
        truth(!home.contains("? V.FOCUS_ZOOM : 1f"), "every zoom on Home follows cardZoom");
    }

    private static void v160ToneChecks() {
        int w = Tone.SAMPLE_W, h = Tone.SAMPLE_H;
        int black = 0xFF000000, white = 0xFFFFFFFF, grey = 0xFF808080, night = 0xFF141820;
        truth(Tone.luma(picture(black, black, 0, 0, 0, 0), w, h, Tone.HERO) < 0.02f, "black is dark");
        truth(Tone.luma(picture(white, white, 0, 0, 0, 0), w, h, Tone.HERO) > 0.98f, "white is bright");
        float g = Tone.luma(picture(grey, grey, 0, 0, 0, 0), w, h, Tone.HERO);
        truth(g > 0.46f && g < 0.54f, "mid grey is in the middle: " + g);
        equal("0/0", Tone.of(picture(night, night, 0, 0, 0, 0), w, h).toString(), "a dark film still: no extra shade at all");
        equal("100/100", Tone.of(picture(white, white, 0, 0, 0, 0), w, h).toString(), "an all-white picture: both scrims full");
        // a white sky over the top only: the top bar gets shade, the hero's text doesn't
        equal("0/100", Tone.of(picture(night, white, 0, 0, 1, 0.2f), w, h).toString(), "snow at the top: only the top scrim");
        // bright on the right, where no text is: nothing
        equal("0/0", Tone.of(picture(night, white, 0.7f, 0.3f, 1, 1), w, h).toString(), "bright off to the right: nothing");
        // a bright patch behind the title (lower left)
        Tone.Levels hero = Tone.of(picture(night, white, 0, 0.4f, 0.66f, 0.94f), w, h);
        truth(hero.hero == 1f && hero.top == 0f, "bright behind the title: the hero scrim only");
        // a few bright pixels don't count, a bright quarter does
        truth(Tone.luma(picture(night, white, 0.1f, 0.5f, 0.15f, 0.55f), w, h, Tone.HERO) < 0.1f, "a small highlight is ignored");
        truth(Tone.luma(picture(night, white, 0, 0.4f, 0.66f, 0.6f), w, h, Tone.HERO) > 0.9f, "a bright third of the area counts");
        // the ramp: none to full, smoothly and in order
        equal(0f, Tone.ramp(0.45f, 0.75f, 0.3f), "below: none");
        equal(1f, Tone.ramp(0.45f, 0.75f, 0.9f), "above: full");
        truth(Math.abs(Tone.ramp(0.45f, 0.75f, 0.6f) - 0.5f) < 1e-4f, "halfway: half");
        float prev = -1f;
        for (int i = 0; i <= 20; i++) {
            float v = Tone.levels(i / 20f, 0f).hero;
            truth(v >= prev, "more brightness never means less shade");
            prev = v;
        }
        equal("0/0", Tone.of(null, w, h).toString(), "no picture: nothing");
        equal("0/0", Tone.of(new int[3], w, h).toString(), "a short pixel array: nothing");
    }

    private static Img.Lane.Waiter waiter(Object owner, Object target, String name) {
        return new Img.Lane.Waiter(owner, target, name, 160);
    }

    private static String names(List<Img.Lane.Waiter> ws) {
        List<String> out = new ArrayList<>();
        for (Img.Lane.Waiter w : ws) out.add((String) w.cb);
        return out.toString();
    }

    /** 1.6.0: the picture lanes (decode / download), merging, order, bounds and letting go; the memory split. */
    private static void v160LaneChecks() throws Exception {
        Object home = "home", details = "details", cardA = "cardA", cardB = "cardB";
        Img.Lane lane = new Img.Lane(4);
        lane.add("a@160", Img.Lane.SHOWN, waiter(home, cardA, "a1"), "A");
        lane.add("a@160", Img.Lane.SHOWN, waiter(details, null, "a2"), "A again");
        equal(1, lane.queued(), "the same picture at the same size is one job");
        equal("A", lane.job("a@160").data, "made by the first request");
        lane.add("a@320", Img.Lane.SHOWN, waiter(home, null, "a3"), "A big");
        equal(2, lane.queued(), "another size is its own job");
        lane.add("b@160", Img.Lane.AHEAD, waiter(home, cardB, "b1"), "B");
        lane.add("h@1920", Img.Lane.HERO, waiter(home, null, "hero"), "H");
        Img.Lane.Job first = lane.poll();
        equal("h@1920", first.key, "the hero first");
        equal("a@160", lane.poll().key, "then what's on screen, oldest first");
        lane.add("c@160", Img.Lane.SHOWN, waiter(home, null, "c1"), "C");
        // a card further along its row is now on screen: its job moves up, keeping its place in line
        lane.add("b@160", Img.Lane.SHOWN, waiter(home, cardB, "b2"), "B");
        equal(1, lane.job("b@160").waiters.size(), "the card's newer request replaced its older one");
        equal("a@320", lane.poll().key, "on screen, oldest first");
        equal("b@160", lane.poll().key, "raised: ahead of c, asked for after it but before the raise");
        equal("c@160", lane.poll().key, "and then the rest");
        equal(null, lane.poll(), "nothing left");
        equal("[hero]", names(lane.finish(first)), "the hero's waiter is answered");
        equal(null, lane.job("h@1920"), "a finished job is gone");

        // waiters that join while a job runs are answered too
        Img.Lane l2 = new Img.Lane(8);
        l2.add("x", Img.Lane.SHOWN, waiter(home, null, "x1"), "X");
        Img.Lane.Job x = l2.poll();
        l2.add("x", Img.Lane.SHOWN, waiter(details, null, "x2"), "X");
        equal(0, l2.queued(), "joining a running job adds no work");
        equal("[x1, x2]", names(l2.finish(x)), "both are answered");

        // a newer request for the same card replaces the older one
        Img.Lane l3 = new Img.Lane(8);
        l3.add("old", Img.Lane.SHOWN, waiter(home, cardA, "old"), "O");
        l3.add("new", Img.Lane.SHOWN, waiter(home, cardA, "new"), "N");
        equal(null, l3.job("old"), "the card's old picture isn't fetched any more");
        equal(1, l3.queued(), "only the new one waits");
        Img.Lane.Job run = l3.poll();
        l3.add("newer", Img.Lane.SHOWN, waiter(home, cardA, "newer"), "N2");
        equal("[]", names(l3.finish(run)), "a running job keeps going, but the card waits for its newest picture now");

        // closing a screen drops what only it wanted
        Img.Lane l4 = new Img.Lane(8);
        l4.add("p1", Img.Lane.SHOWN, waiter(details, null, "p1"), "1");
        l4.add("p2", Img.Lane.SHOWN, waiter(details, null, "p2"), "2");
        l4.add("p2", Img.Lane.SHOWN, waiter(home, null, "p2 home"), "2");
        Img.Lane.Job p1 = l4.poll();
        equal(2, l4.cancel(details), "Details lets go of both");
        truth(l4.job("p1") != null, "p1 was already running: it finishes (its picture is cached for next time)");
        truth(l4.job("p2") != null, "p2 stays: Home still wants it");
        equal("[]", names(l4.finish(p1)), "and nobody is answered for p1");
        equal(1, l4.queued(), "p2 still waits");

        // bounded: over the cap, the oldest work for further along a row goes first; what's on screen stays
        Img.Lane l5 = new Img.Lane(3);
        l5.add("s1", Img.Lane.SHOWN, waiter(home, null, "s1"), "");
        l5.add("f1", Img.Lane.AHEAD, waiter(home, null, "f1"), "");
        l5.add("f2", Img.Lane.AHEAD, waiter(home, null, "f2"), "");
        equal("[f1]", names(l5.add("f3", Img.Lane.AHEAD, waiter(home, null, "f3"), "")), "the oldest ahead job is dropped");
        equal(3, l5.queued(), "back to the cap");
        equal("[f2]", names(l5.add("s2", Img.Lane.SHOWN, waiter(home, null, "s2"), "")), "on-screen work pushes ahead work out");
        equal("[f3]", names(l5.add("s3", Img.Lane.SHOWN, waiter(home, null, "s3"), "")), "and the next");
        equal("[]", names(l5.add("s4", Img.Lane.HERO, waiter(home, null, "s4"), "")), "with nothing ahead left, nothing on screen is dropped");
        equal(4, l5.queued(), "the cap bends for what's on screen");
        equal("s4", l5.poll().key, "the hero still goes first");

        // which cards count as on screen
        truth(Img.Lane.onScreen(0, 100, 0, 1000, 0) && !Img.Lane.onScreen(1100, 1200, 0, 1000, 0), "in the row's window or not");
        truth(Img.Lane.onScreen(1100, 1200, 0, 1000, 333), "the next card or so counts as on screen");
        truth(Img.Lane.onScreen(-150, -10, 0, 1000, 333), "and just past the left edge too");
        equal(Img.Lane.SHOWN, Img.Lane.cardPrio(true, true, 20), "laid out and on screen");
        equal(Img.Lane.AHEAD, Img.Lane.cardPrio(true, false, 1), "laid out, scrolled away");
        equal(Img.Lane.SHOWN, Img.Lane.cardPrio(false, false, 6), "a new row: its first cards show");
        equal(Img.Lane.AHEAD, Img.Lane.cardPrio(false, false, Img.Lane.GUESS), "the ones further along wait");

        // the memory split: backdrops can't push the posters out, under each tier's cap
        equal(8100, Img.Split.wallKb(1920), "a 1080p backdrop");
        equal(3600, Img.Split.wallKb(1280), "a 720p backdrop");
        long bigHeap = 512 * 1024;
        int high = Img.Budget.kb(Img.Budget.HIGH, bigHeap), mid = Img.Budget.kb(Img.Budget.MID, bigHeap), low = Img.Budget.kb(Img.Budget.LOW, bigHeap);
        equal(49152, high, "48 MB on a big TV");
        equal(16456, Img.Split.kb(high, Img.Split.wallKb(1920)), "two 1080p backdrops (and a little) on a big TV");
        equal(16384, Img.Split.kb(mid, Img.Split.wallKb(1920)), "half of 32 MB on a 2 GB TV");
        equal(7456, Img.Split.kb(low, Img.Split.wallKb(1280)), "two 720p backdrops on a low-RAM TV");
        for (int total : new int[] {low, mid, high, 6000}) {
            for (int wall : new int[] {Img.Split.wallKb(1280), Img.Split.wallKb(1920)}) {
                int b = Img.Split.kb(total, wall);
                truth(b >= total * 3 / 10 && b <= total / 2, "backdrops get 30-50% of " + total + " KB");
                truth(total - b >= total / 2, "posters always keep half or more");
            }
        }
    }

    private static List<SettingsIndex.Def> searchAll() {
        List<SettingsIndex.Def> all = new ArrayList<>(SettingsIndex.defs());
        for (SettingsActivity.Cat c : SettingsActivity.categories(false)) all.add(SettingsIndex.page(c.id, c.labelId, c.subtitleId));
        SettingsActivity.Cat prof = SettingsActivity.profilesCategory();
        all.add(SettingsIndex.page(prof.id, prof.labelId, prof.subtitleId));
        return all;
    }

    private static String firstHit(String q, String device) {
        List<SettingsIndex.Def> got = SettingsIndex.find(searchAll(), q, device, 6);
        return got.isEmpty() ? "" : got.get(0).id;
    }

    /** 1.6.0: Search settings, from the definitions the rows are built from. */
    private static void v160SearchChecks() throws Exception {
        Set<String> cats = new HashSet<>();
        for (SettingsActivity.Cat c : SettingsActivity.categories(true)) cats.add(c.id);
        equal("[]", SettingsIndex.check(searchAll(), cats).toString(), "the definitions are sound (ids, pages, no links or keys)");
        for (String id : new String[] {"look.theme", "look.atmosphere", "spotlight.language", "layout.weather", "layout.clock_24h",
                "sources.addons", "sources.tmdb_key", "livetv.playlist", "device.ambient", "backup.phone", "rail.sleep"}) {
            truth(SettingsIndex.byId(id) != null, "stable id kept: " + id);
        }

        equal("wi fi ethernet", SettingsIndex.norm("Wi-Fi & Ethernet"), "punctuation goes");
        equal("creme brulee", SettingsIndex.norm("Cr\u00e8me Br\u00fbl\u00e9e"), "accents go");
        equal("[clock]", SettingsIndex.tokens("How do I change the clock?").toString(), "question words are left out");
        equal("[show]", SettingsIndex.tokens("show").toString(), "unless they're all there is");

        equal("layout.weather", firstHit("weather", ""), "weather");
        equal("layout.weather", firstHit("weath", ""), "while typing");
        equal("layout.clock_24h", firstHit("how do I change the clock", ""), "a spoken question");
        equal("layout.temp_unit", firstHit("fahrenheit", ""), "a word from the help line");
        equal("layout.temp_unit", firstHit("celsius", ""), "and the other one");
        equal("device.network", firstHit("wifi", ""), "a synonym");
        equal("device.screensaver", firstHit("screensaver", ""), "screensaver is the TV screensaver row (1.7.0)");
        equal("sources.tmdb_key", firstHit("tmdb", ""), "the title beats help lines that mention it");
        equal("livetv.home", firstHit("live tv", ""), "live tv finds Live TV on Home (merged into Apps & Live TV)");
        equal("livetv.playlist", firstHit("m3u", ""), "m3u finds the playlist");
        equal("look.wallpapers", firstHit("wallpapers", ""), "plural");
        equal("look.wallpapers", firstHit("wallpaper", ""), "singular");
        equal("spotlight.language", firstHit("language", ""), "language");
        equal("layout.evening", firstHit("night", ""), "night is Evening mode");
        equal("sources.hidden_items", firstHit("show hidden", ""), "Show hidden finds collapsed Hidden items row");
        equal("device.home_screen", firstHit("home button", ""), "home button finds collapsed Home screen & button row");
        equal("page.profiles", firstHit("profiles", ""), "profiles still finds the Profiles page");
        equal("device.remote", firstHit("netflix", ""), "\"netflix\" finds Remote buttons");
        equal("device.remote", firstHit("netflix", "shield"), "on a Shield too (Netflix toggle lives inside Remote buttons)");
        equal("", firstHit("power button", "shield"), "the XGIMI power button isn't offered on a Shield");
        equal("", firstHit("subtitles", ""), "nothing for a word no setting has");
        equal("", firstHit("   ", ""), "nothing for nothing");
        truth(SettingsIndex.find(searchAll(), "s", "", 6).size() == 6, "one letter: a handful, capped");
        equal("", firstHit("https://addon.example/manifest.json", ""), "a link finds nothing");
        equal("", firstHit("0123456789abcdef0123456789abcdef", ""), "a key finds nothing");

        List<SettingsIndex.Def> weather = SettingsIndex.find(searchAll(), "weather", "", 6);
        truth(weather.contains(SettingsIndex.TEMP_UNIT) && weather.contains(SettingsIndex.WEATHER_PLACE), "and the rows that belong to it");
        equal("Weather", SettingsIndex.byId(SettingsIndex.TEMP_UNIT.parent).title(), "Temperature shows once Weather is on");
        equal("[Shield settings, Projector settings, System settings]", SettingsIndex.tags(SettingsIndex.SYSTEM).toString(),
                "the system settings row has a name per device");
        equal("[]", SettingsIndex.tags(SettingsIndex.THEME).toString(), "the theme: the page's own first focus");
        equal("Look & theme  \u00b7  Colours your accents and the subtle tint of the glass", SettingsIndex.THEME.detail("Look & theme"),
                "a result's second line");
        equal("Layout & weather", SettingsIndex.EDGE.detail("Layout & weather"), "no help line: just the page");

        List<SettingsIndex.Def> broken = new ArrayList<>(SettingsIndex.defs());
        broken.add(new SettingsIndex.Def("layout.weather", "layout", "Weather", "Weather", "x", "", null, null, null));
        broken.add(new SettingsIndex.Def("layout.secret", "layout", "Secret", "Secret", "see https://x.example/a", "", null, null, null));
        broken.add(new SettingsIndex.Def("layout.orphan", "layout", "Orphan", "Orphan", "x", "", "layout.none", "x", null));
        broken.add(new SettingsIndex.Def("Bad Id", "nowhere", "Odd", "Odd", "x", "", null, null, "roku"));
        String problems = SettingsIndex.check(broken, cats).toString();
        truth(problems.contains("layout.weather: id twice") && problems.contains("layout.weather: title twice"), "the check finds a repeat");
        truth(problems.contains("layout.secret: looks like a link"), "and a link");
        truth(problems.contains("layout.orphan: parent"), "and a missing parent");
        truth(problems.contains("Bad Id: id") && problems.contains("no page nowhere") && problems.contains("Bad Id: only"), "and the rest");

        // every setting Search can find is a row Settings builds from that same definition
        java.io.File src = new java.io.File("launcher/src/com/vesper/home/SettingsActivity.java");
        truth(src.exists(), "run from the repository root: " + src.getAbsolutePath());
        String code = new String(java.nio.file.Files.readAllBytes(src.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        for (java.lang.reflect.Field f : SettingsIndex.class.getDeclaredFields()) {
            if (f.getType() != SettingsIndex.Def.class) continue;
            truth(code.contains("SettingsIndex." + f.getName()), "Settings builds its row from SettingsIndex." + f.getName());
        }
        // 1.5.1 shows Google TV recommendations only with Android TV's launcher (not on Google TV, not its stub):
        // Search mustn't offer it where Settings doesn't build it
        truth(code.contains("if (withRecommendations(googleHomeHere(), installed(TVREC))) {")
                && code.contains("if (!withRecommendations(googleHomeHere(), installed(TVREC))) all.remove(SettingsIndex.TV_RECS);"),
                "Search leaves out the recommendations row where Settings doesn't build it");
    }

    /** 1.6.0: add-on health from the requests Vesper makes anyway; shown in Settings, never on Home. */
    private static void v160HealthChecks() {
        long now = 1_000_000_000L;
        Addons.Health h = new Addons.Health();
        equal("Not used since the TV started", Addons.Health.describe(h, now), "nothing asked yet");
        equal("Not used since the TV started", Addons.Health.describe(null, now), "no record");
        h.ok(now - 5 * 60_000);
        equal("Working \u00b7 5 min ago", Addons.Health.describe(h, now), "worked 5 minutes ago");
        h.failed("couldn't reach https://secret.example/abc123/manifest.json now", true, now - 60_000);
        String d = Addons.Health.describe(h, now);
        equal("Problem 1 min ago: couldn't reach (link hidden) now \u00b7 showing saved lists", d, "a failure covered by saved lists");
        truth(!d.contains("secret") && !d.contains("abc123"), "never any part of a link");
        h.failed("an older request", false, now - 10 * 60_000);
        truth(h.error.contains("link hidden") && h.cached, "a failure older than the last success is ignored (the newer failure stays)");
        Addons.Health u = new Addons.Health();
        u.ok(now);
        u.failed("old", false, now - 1);
        truth(!u.failing(), "a failure that started before the last success doesn't count");
        h.ok(now);
        equal("Working \u00b7 just now", Addons.Health.describe(h, now), "recovered");
        truth(!h.cached && h.error == null, "a success clears the error and the saved-list note");
        Addons.Health b = new Addons.Health();
        b.ok(now - 3 * 86_400_000L);
        b.failed("the add-on is busy (too many requests); try again in a minute", false, now - 2 * 3600_000L);
        equal("Problem 2 h ago: the add-on is busy (too many requests); try again in a minute \u00b7 last worked 3 days ago",
                Addons.Health.describe(b, now), "a problem, and when it last worked");
        equal("1 with a problem", Addons.Health.problems(Arrays.asList(h, b)), "the row counts problems");
        equal("a problem", Addons.Health.problems(Arrays.asList(b)), "one add-on with a problem");
        equal("", Addons.Health.problems(Arrays.asList(h)), "none: nothing added to the row");
        equal("", Addons.Health.problems(null), "no add-ons");
        equal("yesterday", Addons.Health.ago(now - 86_400_000L - 5, now), "a day");
        equal("just now", Addons.Health.ago(now + 5000, now), "a clock step back reads just now");
        equal("it didn't answer", Addons.Health.safe("  "), "an empty message");
        truth(Addons.Health.safe(new String(new char[300]).replace('\0', 'x')).length() <= 90, "a long message is cut");
        equal("a b", Addons.Health.safe("a\n  b"), "one line");
        truth(Addons.Health.safe("see stremio://x.example/manifest.json").contains("(link hidden)"), "stremio links too");

        String base = "https://addon.example/very-secret-config/";
        Addons.noteFailed(base, "the add-on refused (HTTP 403); check its settings", false);
        truth(Addons.health(base).failing(), "a failed request is remembered for its add-on");
        Addons.noteCached(base);
        truth(Addons.health(base).cached, "the guide showed its saved channels");
        Addons.noteOk(base);
        truth(!Addons.health(base).failing() && Addons.health(base).okAt > 0, "the next request that works clears it");
        truth(!Addons.health("https://other.example/").failing() && Addons.health("https://other.example/").okAt == 0,
                "another add-on isn't affected");
        Addons.health(base).failed("x", false, Long.MAX_VALUE);
        truth(!Addons.health(base).failing(), "health() hands out a copy");
    }

    private static boolean throwsWrong(Backup.Seal.Box b, String pass) {
        try {
            Backup.Seal.open(b, pass == null ? null : pass.toCharArray());
            return false;
        } catch (Backup.Seal.WrongPassphrase e) {
            return true;
        }
    }

    private static boolean throwsDamaged(Backup.Seal.Box b, String pass) throws Exception {
        try {
            Backup.Seal.open(b, pass.toCharArray());
            return false;
        } catch (IllegalArgumentException e) {
            return e.getMessage().contains("Nothing on the TV was changed");
        }
    }

    /** 1.6.0: a backup's secrets sealed with a passphrase (PBKDF2-HMAC-SHA256 + AES-256-GCM). */
    private static void v160SealChecks() throws Exception {
        java.security.SecureRandom rnd = new java.security.SecureRandom();
        String secrets = "{\"tmdb_key\":{\"t\":\"s\",\"v\":\"abc123\"},\"addons_v1\":{\"t\":\"s\",\"v\":\"https://x.example/\u00e9\"}}";
        Backup.Seal.Box b = Backup.Seal.seal(secrets, "correct horse".toCharArray(), rnd);
        equal(Backup.Seal.ITERATIONS, b.iterations, "a new backup uses the full iteration count");
        equal(secrets, Backup.Seal.open(b, "correct horse".toCharArray()), "round trip, accents included");
        truth(!b.data.contains("abc123") && !b.data.contains("tmdb_key"), "the sealed part doesn't show the key");
        truth(throwsWrong(b, "correct horsf"), "a wrong passphrase opens nothing");
        truth(throwsWrong(b, "correct horse "), "a trailing space is a different passphrase");
        truth(throwsWrong(b, ""), "no passphrase opens nothing");
        truth(throwsWrong(b, null), "a missing passphrase opens nothing");

        Backup.Seal.Box quick = Backup.Seal.seal(secrets, "pässwörd-ünïcode".toCharArray(), rnd, Backup.Seal.MIN_ITERATIONS);
        equal(secrets, Backup.Seal.open(quick, "pässwörd-ünïcode".toCharArray()), "a passphrase with accents");
        java.util.Base64.Decoder dec = java.util.Base64.getDecoder();
        java.util.Base64.Encoder enc = java.util.Base64.getEncoder();
        byte[] raw = dec.decode(quick.data);
        raw[3] ^= 1;
        truth(throwsWrong(new Backup.Seal.Box(quick.iterations, quick.salt, quick.iv, enc.encodeToString(raw)), "pässwörd-ünïcode"),
                "a changed byte in the sealed data fails like a wrong passphrase");
        byte[] cut = java.util.Arrays.copyOf(dec.decode(quick.data), dec.decode(quick.data).length - 1);
        truth(throwsWrong(new Backup.Seal.Box(quick.iterations, quick.salt, quick.iv, enc.encodeToString(cut)), "pässwörd-ünïcode"),
                "a sealed part cut short fails");
        byte[] iv = dec.decode(quick.iv);
        iv[0] ^= 1;
        truth(throwsWrong(new Backup.Seal.Box(quick.iterations, quick.salt, enc.encodeToString(iv), quick.data), "pässwörd-ünïcode"),
                "a changed IV fails");
        byte[] salt = dec.decode(quick.salt);
        salt[0] ^= 1;
        truth(throwsWrong(new Backup.Seal.Box(quick.iterations, enc.encodeToString(salt), quick.iv, quick.data), "pässwörd-ünïcode"),
                "a changed salt fails");
        truth(throwsWrong(new Backup.Seal.Box(quick.iterations + 1, quick.salt, quick.iv, quick.data), "pässwörd-ünïcode"),
                "a changed iteration count fails (it's bound to the data)");
        truth(throwsDamaged(new Backup.Seal.Box(50, quick.salt, quick.iv, quick.data), "pässwörd-ünïcode"),
                "too few iterations: not one of ours");
        truth(throwsDamaged(new Backup.Seal.Box(Backup.Seal.MAX_ITERATIONS + 1, quick.salt, quick.iv, quick.data), "x"),
                "a file asking for endless work is refused before any of it");
        truth(throwsDamaged(new Backup.Seal.Box(quick.iterations, "%%%", quick.iv, quick.data), "x"), "bad base64 is damaged");
        truth(throwsDamaged(new Backup.Seal.Box(quick.iterations, enc.encodeToString(new byte[8]), quick.iv, quick.data), "x"),
                "a short salt is damaged");
        Backup.Seal.Box again = Backup.Seal.seal(secrets, "pässwörd-ünïcode".toCharArray(), rnd, Backup.Seal.MIN_ITERATIONS);
        truth(!again.salt.equals(quick.salt) && !again.iv.equals(quick.iv) && !again.data.equals(quick.data),
                "every backup gets its own salt and IV");

        truth(!Backup.Seal.acceptable("1234567".toCharArray()) && Backup.Seal.acceptable("12345678".toCharArray()),
                "a passphrase needs 8 characters");
        truth(!Backup.Seal.acceptable(new char[257]) && !Backup.Seal.acceptable(null), "and at most 256");
        boolean refused = false;
        try {
            Backup.Seal.seal(secrets, "short".toCharArray(), rnd);
        } catch (IllegalArgumentException e) {
            refused = true;
        }
        truth(refused, "sealing refuses a short passphrase");
        truth(new Backup.Seal.WrongPassphrase().getMessage().contains("Nothing on the TV was changed"), "a wrong passphrase says nothing changed");
        truth(new Backup.Seal.NeedsPassphrase().getMessage().contains("passphrase"), "a locked backup asks for its passphrase");

        truth(PhoneSetup.Restore.isWrapped("{\"vesperRestore\":1,\"passphrase\":\"p\",\"backup\":\"{}\"}"), "the page's wrapped restore");
        truth(!PhoneSetup.Restore.isWrapped("{\n  \"format\": \"vesper-home-backup\""), "a backup file itself isn't wrapped");
        truth(!PhoneSetup.Restore.isWrapped(null) && !PhoneSetup.Restore.isWrapped(""), "nothing isn't wrapped");
        for (String k : new String[] {"tmdb_key", "nextdns_id", "nextdns_key", Playlist.P_URL, Playlist.P_GUIDE, Addons.P_LIST}) {
            truth(Backup.Policy.isSecretKey(k), "sealed restore takes only secret keys: " + k);
        }
        truth(!Backup.Policy.isSecretKey("theme") && !Backup.Policy.isSecretKey(U.P_PROFILES), "and nothing else");
    }

    /** 1.6.0: "More from <collection>" on Details. */
    private static void v160FranchiseChecks() {
        java.time.LocalDate today = java.time.LocalDate.of(2026, 12, 10);
        long[] ids = {10, 11, 12, 13, 11, 0};
        String[] dates = {"2001-05-01", "1999-01-01", "", "2027-03-01", "1999-01-01", "2000-01-01"};
        equal(Arrays.asList(1, 3, 2), Streaming.Franchise.order(ids, dates, 10),
                "oldest first, the film on screen left out, a repeated id once, no id skipped, undated last");
        equal(Arrays.asList(1, 0, 3, 2), Streaming.Franchise.order(ids, dates, 99), "a film outside the collection: all of them, in order");
        equal(new ArrayList<Integer>(), Streaming.Franchise.order(new long[] {10}, new String[] {"2001-05-01"}, 10),
                "a collection of one: no row");
        equal(new ArrayList<Integer>(), Streaming.Franchise.order(null, null, 10), "nothing from TMDB: no row");
        equal(Arrays.asList(0, 1), Streaming.Franchise.order(new long[] {5, 6}, new String[] {"2010-01-01", "2010-01-01"}, 7),
                "same-day films keep TMDB's order");
        equal(Arrays.asList(0, 1), Streaming.Franchise.order(new long[] {5, 6}, new String[] {"", null}, 7),
                "films without dates keep TMDB's order");
        long[] many = new long[30];
        String[] manyDates = new String[30];
        for (int i = 0; i < 30; i++) {
            many[i] = 100 + i;
            manyDates[i] = (1970 + i) + "-01-01";
        }
        List<Integer> first = Streaming.Franchise.order(many, manyDates, 0);
        equal(Streaming.Franchise.MAX, first.size(), "a long series is cut to the row's size");
        equal(0, (int) first.get(0), "a long series keeps its first films");
        equal("More from Dune", Streaming.Franchise.heading("Dune Collection"), "TMDB's Collection ending goes");
        equal("More from Dune", Streaming.Franchise.heading("Dune - Collectie"), "Dutch ending too");
        equal("Good afternoon", HomeActivity.greeting(16), "the afternoon until 17:00");
        equal("Good evening", HomeActivity.greeting(19), "the evening");
        equal("Good evening", HomeActivity.greeting(23), "the late evening says the same in English");
        equal("More from Dune", Streaming.Franchise.heading("Dune - Saga"), "French ending");
        equal("More from Dune", Streaming.Franchise.heading("Dune - Collezione"), "Italian ending");
        equal("More from Dune", Streaming.Franchise.heading("Dune - Colecci\u00f3n"), "Spanish ending");
        equal("More from Duna", Streaming.Franchise.heading("Duna - Cole\u00e7\u00e3o"), "Portuguese ending");
        equal("More from Diuna", Streaming.Franchise.heading("Diuna - Kolekcja"), "Polish ending");
        equal("More from The Twilight Saga", Streaming.Franchise.heading("The Twilight Saga"), "a Saga without the dash is the name");
        equal("More in this series", Streaming.Franchise.heading("Saga"), "only the word");
        equal("More from Star Wars", Streaming.Franchise.heading("  Star Wars  "), "a name without the ending stays");
        equal("More in this series", Streaming.Franchise.heading(null), "no name");
        equal("More in this series", Streaming.Franchise.heading("Collection"), "only the ending");
        truth(Streaming.Franchise.heading("The Extraordinarily Long Adventures of Somebody Collection").length() <= 38,
                "a long name is cut to fit the strip");
        equal("2027", Streaming.Franchise.upcoming("2027-03-01", today), "a film not out yet shows its year");
        equal("Announced", Streaming.Franchise.upcoming("", today), "a film without a date is announced");
        equal(null, Streaming.Franchise.upcoming("2026-12-10", today), "out today: its title shows");
        equal(null, Streaming.Franchise.upcoming("1999-01-01", today), "a released film: its title shows");
    }

    private static List<String[]> rel(String... cells) {
        List<String[]> out = new ArrayList<>();
        for (int i = 0; i + 2 < cells.length; i += 3) out.add(new String[] {cells[i], cells[i + 1], cells[i + 2]});
        return out;
    }

    /** 1.6.0: the spotlight's New at home list and the one date note on Details. */
    private static void v160DatesChecks() {
        java.time.LocalDate today = java.time.LocalDate.of(2026, 12, 10); // a Thursday
        String api = "https://api.themoviedb.org/3/";
        equal("2026-10-26", Streaming.Spot.homeFrom("2026-12-10", "x"), "New at home looks 45 days back");
        equal("2026-10-09", Streaming.Spot.homeFrom("not a date", "2026-10-09"), "a bad end date keeps the old start");
        String be = Streaming.Spot.newAtHome(api, "KEY", "nl-BE", "BE", "2026-10-11", "2026-12-10");
        truth(be.contains("&region=BE&with_release_type=4&release_date.gte=2026-10-26&release_date.lte=2026-12-10")
                && be.contains("&without_genres=99") && !be.contains("|"), "Belgium: digital releases there, no raw pipe");
        String[] beUrls = Streaming.Spot.urls(api, "KEY", "nl-BE", "BE", 0, "2026-10-11", "2026-12-10", "2025-12-10", "2024-12-10");
        equal(be, beUrls[3], "the spotlight's list 3 is New at home");
        String[] seriesOnly = Streaming.Spot.urls(api, "KEY", "nl-BE", "BE", 2, "2026-10-11", "2026-12-10", "2025-12-10", "2024-12-10");
        equal(null, seriesOnly[3], "a series-only spotlight asks for no films");
        equal("New at home", Tr.t(Streaming.SPOT_HOME), "the spotlight's label for them");

        List<String[]> film = rel("BE", "3", "2026-09-01T00:00:00.000Z", "BE", "4", "2026-10-14T00:00:00.000Z", "US", "4", "2026-09-20");
        equal("At home since 14 Oct", Dates.film(film, "BE", today), "out to stream in Belgium since 14 Oct");
        equal("At home since 14 Oct", Dates.film(film, "be", today), "region case doesn't matter");
        equal(null, Dates.film(film, "FR", today), "no dates for France: nothing, never another country's date");
        equal(null, Dates.film(film, "BE", java.time.LocalDate.of(2027, 6, 1)), "no longer news after 120 days");
        equal("At home since 20 Sep", Dates.film(film, "US", today), "the US has its own date");
        equal("At home since 14 Oct 2026", Dates.film(film, "BE", java.time.LocalDate.of(2027, 1, 5)), "the year once it's another year");
        equal("In cinemas", Dates.film(rel("BE", "3", "2026-11-20", "BE", "4", "2027-01-03"), "BE", today), "in cinemas, not at home yet");
        equal("In cinemas", Dates.film(rel("BE", "2", "2026-11-20"), "BE", today), "a limited release counts as cinemas");
        equal(null, Dates.film(rel("BE", "3", "2026-01-20"), "BE", today), "a cinema release long ago isn't 'in cinemas'");
        equal("At home from 3 Jan 2027", Dates.film(rel("BE", "4", "2027-01-03"), "BE", today), "straight to streaming, announced");
        equal("In cinemas from 24 Dec", Dates.film(rel("BE", "3", "2026-12-24"), "BE", today), "an announced cinema release");
        equal(null, Dates.film(rel("BE", "3", "2028-12-24"), "BE", today), "too far ahead to mention");
        equal("At home since 10 Dec", Dates.film(rel("BE", "4", "2026-12-10", "BE", "4", "2026-12-30"), "BE", today), "the earliest digital date, today");
        equal(null, Dates.film(rel("BE", "4", "garbage", "BE", "1", "2026-12-01"), "BE", today), "bad dates and premieres say nothing");
        equal(null, Dates.film(null, "BE", today), "no rows");
        equal(null, Dates.film(film, "", today), "no region");

        equal("New episode Sat 12 Dec · S2 E5",
                Dates.series("Returning Series", "2024-01-01", "2026-12-12", 2, 5, "2026-12-05", 2, 4, today), "next episode");
        equal("New episode today · S2 E4",
                Dates.series("Returning Series", "2024-01-01", "2026-12-17", 2, 5, "2026-12-10", 2, 4, today), "aired today (TMDB moved it to last)");
        equal("New episode today · S2 E5",
                Dates.series("Returning Series", "2024-01-01", "2026-12-10", 2, 5, "2026-12-03", 2, 4, today), "airs today (still next)");
        equal("New episode tomorrow",
                Dates.series("Returning Series", "2024-01-01", "2026-12-11", 0, 0, null, 0, 0, today), "no numbers: no S/E");
        equal("Ended", Dates.series("Ended", "2010-01-01", null, 0, 0, "2015-01-01", 5, 10, today), "ended");
        equal("Ended", Dates.series("Canceled", "2010-01-01", "", 0, 0, "", 0, 0, today), "cancelled reads ended");
        equal("Starts Thu 7 Jan 2027",
                Dates.series("In Production", "2027-01-07", "2027-01-07", 1, 1, null, 0, 0, today), "a new series starts");
        equal("Starts Thu 7 Jan 2027", Dates.series("Planned", "2027-01-07", null, 0, 0, null, 0, 0, today), "a start without episodes");
        equal(null, Dates.series("Returning Series", "2020-01-01", null, 0, 0, "2026-11-01", 3, 8, today), "between seasons: nothing");
        equal(null, Dates.series("Returning Series", "2020-01-01", "2026-12-01", 3, 9, "2026-11-24", 3, 8, today),
                "a stale next date (cached) says nothing rather than something wrong");
        equal(null, Dates.series("Returning Series", "2020-01-01", "2027-09-01", 4, 1, "2026-01-01", 3, 8, today), "too far ahead");
        equal(null, Dates.parse("2026-1x-01"), "a bad date");
        equal(null, Dates.parse("20261201"), "no dashes");
        equal("Thu 31 Dec", Dates.weekday(java.time.LocalDate.of(2026, 12, 31), today), "weekday names");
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
