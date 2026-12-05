package com.vesper.home;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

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
        System.out.println("PASS: " + checks + " refresh regression checks");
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
        equal(6, Apps.dockPkgs("nuvio,smarttube,tidal,nordvpn,netflix,youtube,kodi", null, installed, seed).size(),
                "dock never holds more than 6 apps");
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
