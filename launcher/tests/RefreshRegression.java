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
        v112Checks();
        v12Checks();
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
