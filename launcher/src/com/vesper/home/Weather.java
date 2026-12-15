package com.vesper.home;

import android.content.SharedPreferences;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Weather location & Open-Meteo geocoding helpers.
 * Uses pure-Java JSON extraction so all parsing/fallback logic can run identically on Android and host-JVM tests.
 */
final class Weather {
    static final long LOC_TTL_MS = 7L * 24 * 3600_000L;
    static final long REFRESH_OK_MS = 20 * 60_000L;
    static final String[] IP_PROVIDERS = {
            "https://ipapi.co/json/",
            "https://get.geojs.io/v1/ip/geo.json",
            "https://ipwho.is/"
    };

    /** Two-letter country of the weather location ("" = unknown). Content region "Auto" uses it before the TV's language. */
    static final String P_CC = "wx_cc";

    static final class Location {
        final double lat, lon;
        final String city;
        final String cc; // ISO country code, "" if the provider didn't say
        Location(double lat, double lon, String city) {
            this(lat, lon, city, "");
        }
        Location(double lat, double lon, String city, String cc) {
            this.lat = lat;
            this.lon = lon;
            this.city = city == null ? "" : city.trim();
            this.cc = countryCode(cc);
        }
    }

    /** "be" -> "BE"; anything that isn't two letters -> "". */
    static String countryCode(String s) {
        if (s == null) return "";
        String c = s.trim().toUpperCase(Locale.ROOT);
        return c.matches("[A-Z]{2}") ? c : "";
    }

    static final class GeoMatch {
        final String name, admin1, country, cc;
        final double lat, lon;
        GeoMatch(String name, String admin1, String country, double lat, double lon) {
            this(name, admin1, country, "", lat, lon);
        }
        GeoMatch(String name, String admin1, String country, String cc, double lat, double lon) {
            this.name = name == null ? "" : name.trim();
            this.admin1 = admin1 == null ? "" : admin1.trim();
            this.country = country == null ? "" : country.trim();
            this.cc = countryCode(cc);
            this.lat = lat;
            this.lon = lon;
        }

        String label() {
            StringBuilder sb = new StringBuilder(name);
            if (!admin1.isEmpty() && !admin1.equalsIgnoreCase(name)) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(admin1);
            }
            if (!country.isEmpty()) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(country);
            }
            return sb.toString();
        }
    }

    private Weather() {}

    static boolean validCoords(double lat, double lon) {
        if (Double.isNaN(lat) || Double.isInfinite(lat) || Double.isNaN(lon) || Double.isInfinite(lon)) return false;
        if (Math.abs(lat) > 90.0 || Math.abs(lon) > 180.0) return false;
        return !(lat == 0.0 && lon == 0.0);
    }

    /** Retry backoff after a failed weather attempt: 2 min -> 5 min -> 20 min. */
    static long retryDelayMs(int failures) {
        if (failures <= 0) return REFRESH_OK_MS;
        if (failures == 1) return 2 * 60_000L;
        if (failures == 2) return 5 * 60_000L;
        return REFRESH_OK_MS;
    }

    /** Returns which IP geolocation URLs to try (empty when a manual city is active). */
    static List<String> providerPlan(boolean manual) {
        if (manual) return Collections.emptyList();
        return Arrays.asList(IP_PROVIDERS);
    }

    /** Resolves coordinates from manual city, fresh saved auto location (<7 days), or IP provider fallback chain. */
    static Location resolveLocation(SharedPreferences prefs) {
        boolean manual = prefs.getBoolean("wx_manual", false);
        double savedLat = Double.longBitsToDouble(prefs.getLong("wx_lat", Double.doubleToLongBits(Double.NaN)));
        double savedLon = Double.longBitsToDouble(prefs.getLong("wx_lon", Double.doubleToLongBits(Double.NaN)));
        String savedCity = prefs.getString("wx_city", "");
        boolean hasSaved = validCoords(savedLat, savedLon);

        if (manual && hasSaved) {
            return new Location(savedLat, savedLon, savedCity);
        }
        if (manual && !savedCity.isEmpty()) {
            // A backup made before 1.4.0-beta.15 has a hand-picked city's name but not where it is. Find it again by
            // name rather than by IP, which would quietly swap the city for wherever the internet provider seems to be.
            try {
                List<GeoMatch> found = searchCity(savedCity);
                if (!found.isEmpty()) {
                    GeoMatch g = found.get(0);
                    // Only if nobody picked another city while this lookup ran.
                    boolean unchanged = prefs.getBoolean("wx_manual", false)
                            && savedCity.equals(prefs.getString("wx_city", ""))
                            && !prefs.contains("wx_lat");
                    if (unchanged) {
                        prefs.edit()
                                .putLong("wx_lat", Double.doubleToLongBits(g.lat))
                                .putLong("wx_lon", Double.doubleToLongBits(g.lon))
                                .putString(P_CC, g.cc)
                                .apply();
                    }
                    return new Location(g.lat, g.lon, savedCity, g.cc);
                }
            } catch (Throwable ignored) {}
            return null; // try again on the next refresh; the city stays as picked
        }
        long locAt = prefs.getLong("wx_loc_at", 0L);
        long now = System.currentTimeMillis();
        // Locations saved before 1.4.0-beta.12 have no country yet: look them up once more to get it.
        if (hasSaved && locAt > 0L && now - locAt < LOC_TTL_MS && prefs.contains(P_CC)) {
            return new Location(savedLat, savedLon, savedCity);
        }

        for (String url : providerPlan(false)) {
            try {
                String body = Http.get(url, 5000, 5000);
                Location loc = parseIpLocation(url, body);
                if (loc != null) {
                    // Re-check in case the user picked a manual city while this IP lookup was in flight.
                    if (prefs.getBoolean("wx_manual", false)) {
                        double mLat = Double.longBitsToDouble(prefs.getLong("wx_lat", Double.doubleToLongBits(Double.NaN)));
                        double mLon = Double.longBitsToDouble(prefs.getLong("wx_lon", Double.doubleToLongBits(Double.NaN)));
                        if (validCoords(mLat, mLon)) return new Location(mLat, mLon, prefs.getString("wx_city", ""));
                    }
                    prefs.edit()
                            .putLong("wx_lat", Double.doubleToLongBits(loc.lat))
                            .putLong("wx_lon", Double.doubleToLongBits(loc.lon))
                            .putString("wx_city", loc.city)
                            .putString(P_CC, loc.cc)
                            .putLong("wx_loc_at", now)
                            .apply();
                    return loc;
                }
            } catch (Throwable ignored) {}
        }
        // If a 7-day auto-refresh failed, keep using the last known coordinates rather than blanking weather.
        if (hasSaved) return new Location(savedLat, savedLon, savedCity);
        return null;
    }

    /** Searches Open-Meteo's free geocoding API for up to 5 city matches. */
    static List<GeoMatch> searchCity(String query) throws Exception {
        if (query == null) return Collections.emptyList();
        String q = query.trim();
        if (q.isEmpty()) return Collections.emptyList();
        String lang = Locale.getDefault().getLanguage();
        if (lang == null || lang.isEmpty()) lang = "en";
        String url = "https://geocoding-api.open-meteo.com/v1/search?name=" + URLEncoder.encode(q, "UTF-8")
                + "&count=5&language=" + URLEncoder.encode(lang, "UTF-8") + "&format=json";
        return parseGeocoding(Http.get(url, 5000, 5000));
    }

    static void saveManualCity(SharedPreferences prefs, GeoMatch match) {
        int rev = prefs.getInt(U.P_WX_REV, 0) + 1;
        prefs.edit()
                .putLong("wx_lat", Double.doubleToLongBits(match.lat))
                .putLong("wx_lon", Double.doubleToLongBits(match.lon))
                .putString("wx_city", match.name)
                .putString(P_CC, match.cc)
                .putBoolean("wx_manual", true)
                .remove("wx_fail")
                .remove("wx_fail_at")
                .putInt(U.P_WX_REV, rev)
                .apply();
    }

    static void clearManualCity(SharedPreferences prefs) {
        int rev = prefs.getInt(U.P_WX_REV, 0) + 1;
        prefs.edit()
                .putBoolean("wx_manual", false)
                .remove("wx_lat")
                .remove("wx_lon")
                .remove("wx_city")
                .remove(P_CC)
                .remove("wx_loc_at")
                .remove("wx_fail")
                .remove("wx_fail_at")
                .putInt(U.P_WX_REV, rev)
                .apply();
    }

    static String locationValue(SharedPreferences prefs) {
        boolean manual = prefs.getBoolean("wx_manual", false);
        String city = prefs.getString("wx_city", "");
        String fail = prefs.getString("wx_fail", "");
        if (manual && !city.isEmpty()) return city;
        if (!city.isEmpty()) return Tr.s(R.string.wx_automatic) + " \u00b7 " + city;
        if ("location".equals(fail)) return Tr.s(R.string.wx_no_location);
        if ("forecast".equals(fail)) return Tr.s(R.string.wx_service_down);
        return Tr.s(R.string.wx_automatic);
    }

    static Location parseIpLocation(String providerUrl, String json) {
        if (json == null || json.isEmpty()) return null;
        if (providerUrl != null && providerUrl.contains("ipwho.is")) {
            Boolean ok = jsonBool(json, "success");
            if (Boolean.FALSE.equals(ok)) return null;
        }
        double lat = jsonDouble(json, "latitude");
        double lon = jsonDouble(json, "longitude");
        if (!validCoords(lat, lon)) {
            String loc = jsonString(json, "loc");
            if (loc != null) {
                int comma = loc.indexOf(',');
                if (comma > 0) {
                    try {
                        lat = Double.parseDouble(loc.substring(0, comma).trim());
                        lon = Double.parseDouble(loc.substring(comma + 1).trim());
                    } catch (Throwable ignored) {}
                }
            }
        }
        if (!validCoords(lat, lon)) return null;
        String city = jsonString(json, "city");
        // All three providers send "country_code"; ipapi.co's "country" is the code as well.
        String cc = countryCode(jsonString(json, "country_code"));
        if (cc.isEmpty()) cc = countryCode(jsonString(json, "country"));
        return new Location(lat, lon, city == null ? "" : city, cc);
    }

    static List<GeoMatch> parseGeocoding(String json) {
        List<GeoMatch> out = new ArrayList<>();
        if (json == null || json.isEmpty()) return out;
        int arrStart = findValueStart(json, "results");
        if (arrStart < 0 || arrStart >= json.length() || json.charAt(arrStart) != '[') return out;
        int i = arrStart + 1;
        int len = json.length();
        while (i < len && out.size() < 5) {
            char ch = json.charAt(i);
            if (ch == ']') break;
            if (ch == '{') {
                int end = findMatchingBrace(json, i);
                if (end < 0) break;
                String obj = json.substring(i, end + 1);
                String name = jsonString(obj, "name");
                String admin1 = jsonString(obj, "admin1");
                String country = jsonString(obj, "country");
                String cc = jsonString(obj, "country_code");
                double lat = jsonDouble(obj, "latitude");
                double lon = jsonDouble(obj, "longitude");
                if (name != null && !name.isEmpty() && validCoords(lat, lon)) {
                    out.add(new GeoMatch(name, admin1, country, cc, lat, lon));
                }
                i = end + 1;
            } else {
                i++;
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- lightweight JSON helpers

    private static int findMatchingBrace(String s, int openIdx) {
        int depth = 0;
        boolean inStr = false;
        boolean esc = false;
        for (int i = openIdx; i < s.length(); i++) {
            char c = s.charAt(i);
            if (inStr) {
                if (esc) esc = false;
                else if (c == '\\') esc = true;
                else if (c == '"') inStr = false;
            } else {
                if (c == '"') inStr = true;
                else if (c == '{') depth++;
                else if (c == '}') {
                    depth--;
                    if (depth == 0) return i;
                }
            }
        }
        return -1;
    }

    /** Finds the start index of the JSON value for a top-level (or object-level) key. */
    private static int findValueStart(String json, String key) {
        int len = json.length();
        int depth = 0;
        int i = 0;
        while (i < len) {
            char c = json.charAt(i);
            if (c == '{' || c == '[') {
                depth++;
                i++;
            } else if (c == '}' || c == ']') {
                depth--;
                i++;
            } else if (c == '"') {
                int[] next = new int[1];
                String str = readJsonString(json, i, next);
                i = next[0];
                int j = skipWs(json, i);
                if (j < len && json.charAt(j) == ':') {
                    int val = skipWs(json, j + 1);
                    if (depth == 1 && key.equals(str)) return val;
                    i = val;
                }
            } else {
                i++;
            }
        }
        return -1;
    }

    private static int skipWs(String s, int i) {
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == ' ' || c == '\t' || c == '\r' || c == '\n') i++;
            else break;
        }
        return i;
    }

    private static String readJsonString(String s, int quoteIdx, int[] nextOut) {
        StringBuilder sb = new StringBuilder();
        int i = quoteIdx + 1;
        int len = s.length();
        while (i < len) {
            char c = s.charAt(i++);
            if (c == '"') break;
            if (c == '\\' && i < len) {
                char e = s.charAt(i++);
                switch (e) {
                    case '"': case '\\': case '/': sb.append(e); break;
                    case 'b': sb.append('\b'); break;
                    case 'f': sb.append('\f'); break;
                    case 'n': sb.append('\n'); break;
                    case 'r': sb.append('\r'); break;
                    case 't': sb.append('\t'); break;
                    case 'u':
                        if (i + 4 <= len) {
                            try { sb.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); } catch (Throwable ignored) {}
                            i += 4;
                        }
                        break;
                    default: sb.append(e); break;
                }
            } else {
                sb.append(c);
            }
        }
        if (nextOut != null) nextOut[0] = i;
        return sb.toString();
    }

    static String jsonString(String json, String key) {
        int pos = findValueStart(json, key);
        if (pos < 0 || pos >= json.length() || json.charAt(pos) != '"') return null;
        return readJsonString(json, pos, null);
    }

    static Boolean jsonBool(String json, String key) {
        int pos = findValueStart(json, key);
        if (pos < 0 || pos >= json.length()) return null;
        if (json.startsWith("true", pos)) return Boolean.TRUE;
        if (json.startsWith("false", pos)) return Boolean.FALSE;
        return null;
    }

    static double jsonDouble(String json, String key) {
        int pos = findValueStart(json, key);
        if (pos < 0 || pos >= json.length()) return Double.NaN;
        if (json.charAt(pos) == '"') {
            String v = readJsonString(json, pos, null);
            try { return Double.parseDouble(v.trim()); } catch (Throwable ignored) { return Double.NaN; }
        }
        int end = pos;
        while (end < json.length()) {
            char c = json.charAt(end);
            if ((c >= '0' && c <= '9') || c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E') end++;
            else break;
        }
        if (end == pos) return Double.NaN;
        try { return Double.parseDouble(json.substring(pos, end)); } catch (Throwable ignored) { return Double.NaN; }
    }
}
