package com.vesper.home;

import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.URLEncoder;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The Stremio add-on protocol, as far as Vesper uses it: an add-on's manifest, its catalogs (TV channels for the
 * guide, films and series for the Home shelf), a TV channel's schedule (its meta's "videos") and its stream links.
 * See github.com/Stremio/stremio-addon-sdk/tree/master/docs/api.
 *
 * An add-on link often carries a personal config (an API key, a proxy password), so a link is never logged or
 * shown, and no error message here ever contains it.
 */
final class Stremio {
    private Stremio() {}

    /** Something went wrong talking to an add-on. The message is safe to show: it never contains the link. */
    static final class Failure extends Exception {
        /** Worth trying again later (no connection, a timeout, a server error), not a broken or unusable add-on. */
        final boolean temporary;

        Failure(String message, boolean temporary) {
            super(message);
            this.temporary = temporary;
        }
    }

    static final String UA = "VesperHome (Android TV; Stremio add-on client)";
    static final long MAX_MANIFEST = 1L << 20, MAX_CATALOG = 8L << 20, MAX_META = 2L << 20, MAX_STREAMS = 1L << 20;
    /**
     * Most read of one catalog page, its episode lists included (see {@link Trim}): series lists of some add-ons carry
     * every episode of every series, megabytes each. What's kept of it still counts against {@link #MAX_CATALOG}.
     */
    static final long MAX_CATALOG_READ = 32L << 20;

    // ------------------------------------------------------------------ links (pure, host-testable)

    /**
     * The add-on's base link from what was pasted: its manifest link (https://…/manifest.json), the same as a
     * stremio:// link, the link without /manifest.json, or the add-on's /configure page. Null when it isn't a web
     * link. A query or #fragment is dropped: Stremio builds every resource link from the path alone.
     */
    static String baseUrl(String raw) {
        if (raw == null) return null;
        String v = raw.trim();
        if (v.isEmpty()) return null;
        for (int i = 0; i < v.length(); i++) {
            char ch = v.charAt(i);
            if (Character.isWhitespace(ch) || Character.isISOControl(ch)) return null;
        }
        String low = v.toLowerCase(Locale.ROOT);
        if (low.startsWith("stremio://")) v = "https://" + v.substring("stremio://".length());
        else if (!low.startsWith("https://") && !low.startsWith("http://")) {
            if (v.contains("://")) return null;
            v = "https://" + v;
        }
        int schemeEnd = v.indexOf("://") + 3;
        int cut = v.length();
        int q = v.indexOf('?'), h = v.indexOf('#');
        if (q >= 0) cut = q;
        if (h >= 0 && h < cut) cut = h;
        v = trimSlashes(v.substring(0, cut));
        String path = v.toLowerCase(Locale.ROOT);
        if (path.endsWith("/manifest.json")) v = trimSlashes(v.substring(0, v.length() - "/manifest.json".length()));
        else if (path.endsWith("/configure")) v = trimSlashes(v.substring(0, v.length() - "/configure".length()));
        if (v.length() <= schemeEnd) return null;
        int slash = v.indexOf('/', schemeEnd);
        String host = slash < 0 ? v.substring(schemeEnd) : v.substring(schemeEnd, slash);
        if (host.isEmpty() || host.indexOf('@') >= 0) return null; // no user:password@ in front of the host
        boolean port = host.matches(".*:\\d{1,5}");
        String name = port ? host.substring(0, host.lastIndexOf(':')) : host;
        if (!name.matches("[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*")) return null;
        if (name.indexOf('.') < 0 && !port && !name.equalsIgnoreCase("localhost")) return null; // one word isn't a link
        return v;
    }

    /**
     * A link to an add-on's settings page that still holds your choices in its query ("…/configure?cfg=…"). Those
     * aren't part of the add-on's link until its Install or Copy link button makes one, so this link isn't saved.
     */
    static boolean isConfigurePage(String raw) {
        if (raw == null) return false;
        String v = raw.trim();
        int q = v.indexOf('?');
        if (q < 0 || q == v.length() - 1) return false;
        return trimSlashes(v.substring(0, q)).toLowerCase(Locale.ROOT).endsWith("/configure");
    }

    private static String trimSlashes(String s) {
        int e = s.length();
        while (e > 0 && s.charAt(e - 1) == '/') e--;
        return s.substring(0, e);
    }

    static String manifestUrl(String base) {
        return base + "/manifest.json";
    }

    /** encodeURIComponent, as Stremio's own client encodes a type, an id and extra values in a resource link. */
    static String enc(String s) {
        if (s == null) return "";
        try {
            return URLEncoder.encode(s, "UTF-8").replace("+", "%20").replace("%21", "!").replace("%27", "'")
                    .replace("%28", "(").replace("%29", ")").replace("%7E", "~");
        } catch (Exception e) {
            return s;
        }
    }

    /**
     * {base}/{resource}/{type}/{id}[/{extra}].json, where extra is name=value pairs (genre, skip) joined by "&".
     * Pairs with an empty value are left out.
     */
    static String resourceUrl(String base, String resource, String type, String id, String... extra) {
        StringBuilder sb = new StringBuilder(base).append('/').append(resource).append('/').append(enc(type))
                .append('/').append(enc(id));
        StringBuilder ex = new StringBuilder();
        for (int i = 0; i + 1 < extra.length; i += 2) {
            if (extra[i + 1] == null || extra[i + 1].isEmpty()) continue;
            if (ex.length() > 0) ex.append('&');
            ex.append(enc(extra[i])).append('=').append(enc(extra[i + 1]));
        }
        if (ex.length() > 0) sb.append('/').append(ex);
        return sb.append(".json").toString();
    }

    /**
     * Seconds since 1970 for a schedule time: ISO 8601 ("2026-12-10T05:00:00.000Z", or with an offset), or a
     * number of seconds or milliseconds. -1 when it can't be read.
     */
    static long epochSeconds(String t) {
        if (t == null) return -1;
        String s = t.trim();
        if (s.isEmpty()) return -1;
        if (s.matches("\\d{9,13}")) {
            long n = Long.parseLong(s);
            return n > 100_000_000_000L ? n / 1000 : n;
        }
        try {
            return java.time.OffsetDateTime.parse(s).toEpochSecond();
        } catch (Throwable ignored) {}
        try {
            return java.time.Instant.parse(s).getEpochSecond();
        } catch (Throwable ignored) {}
        try {
            // a local time with no zone ("2026-12-10T05:00:00"): read as UTC, as Stremio's own times are
            return java.time.LocalDateTime.parse(s).toEpochSecond(java.time.ZoneOffset.UTC);
        } catch (Throwable ignored) {}
        return -1;
    }

    private static final java.util.regex.Pattern HOURS = java.util.regex.Pattern.compile("(\\d+)\\s*h(?:ours?|rs?)?\\s*(?:(\\d+)\\s*m)?");
    private static final java.util.regex.Pattern DIGITS = java.util.regex.Pattern.compile("(\\d+)");

    /** Minutes in a runtime such as "55 min", "1h 30m" or "90", at most a day; 0 when there's none. */
    static int runtimeMinutes(String r) {
        if (r == null) return 0;
        String s = r.trim().toLowerCase(Locale.ROOT);
        long min;
        java.util.regex.Matcher hm = HOURS.matcher(s);
        if (hm.find()) {
            min = digits(hm.group(1)) * 60 + (hm.group(2) != null ? digits(hm.group(2)) : 0);
        } else {
            java.util.regex.Matcher m = DIGITS.matcher(s);
            min = m.find() ? digits(m.group(1)) : 0;
        }
        return (int) Math.min(24 * 60, min);
    }

    /** A run of digits as a number; anything past a million (an add-on that sends a timestamp, say) stays a million. */
    private static long digits(String d) {
        return d.length() > 7 ? 1_000_000L : Long.parseLong(d);
    }

    // ------------------------------------------------------------------ manifest

    static final class Catalog {
        String type = "", id = "", name = "";
        final List<String> genres = new ArrayList<>();
        /** The add-on only answers with a genre picked (TV add-ons that list their channels per group). */
        boolean genreRequired;
        /** Needs something Vesper can't give (a search text, say): not shown. */
        boolean otherRequired;
        boolean skip;
    }

    static final class Manifest {
        String id = "", name = "", version = "", description = "", logo;
        boolean configurationRequired;
        final List<Catalog> catalogs = new ArrayList<>();
        /** Resources: {name, types (null: the manifest's), idPrefixes (null: the manifest's)}. */
        private final List<Object[]> resources = new ArrayList<>();
        private final List<String> types = new ArrayList<>();
        private List<String> idPrefixes;

        /** Whether the add-on answers {@code resource} for an item of this type and id. */
        boolean supports(String resource, String type, String id) {
            for (Object[] r : resources) {
                if (!resource.equals(r[0])) continue;
                @SuppressWarnings("unchecked") List<String> ts = r[1] != null ? (List<String>) r[1] : types;
                @SuppressWarnings("unchecked") List<String> ps = r[2] != null ? (List<String>) r[2] : idPrefixes;
                if (!ts.isEmpty() && !ts.contains(type)) continue;
                if (ps == null || ps.isEmpty() || id == null) return true;
                for (String p : ps) if (id.startsWith(p)) return true;
            }
            return false;
        }

        /** Whether the add-on answers {@code resource} for some items of this type (whatever their id). */
        boolean supportsType(String resource, String type) {
            return supports(resource, type, null);
        }
    }

    static Manifest parseManifest(JSONObject o) {
        Manifest m = new Manifest();
        m.id = o.optString("id", "");
        m.name = o.optString("name", "").trim();
        m.version = o.optString("version", "");
        m.description = o.optString("description", "");
        String logo = o.optString("logo", "");
        m.logo = logo.startsWith("https://") || logo.startsWith("http://") ? logo : null;
        JSONObject hints = o.optJSONObject("behaviorHints");
        m.configurationRequired = hints != null && hints.optBoolean("configurationRequired", false);
        m.types.addAll(strings(o.optJSONArray("types")));
        JSONArray prefixes = o.optJSONArray("idPrefixes");
        m.idPrefixes = prefixes == null ? null : strings(prefixes);
        JSONArray res = o.optJSONArray("resources");
        if (res != null) {
            for (int i = 0; i < res.length() && m.resources.size() < MAX_RESOURCES; i++) {
                Object r = res.opt(i);
                if (r instanceof String) {
                    m.resources.add(new Object[] {r, null, null});
                } else if (r instanceof JSONObject) {
                    JSONObject ro = (JSONObject) r;
                    String name = ro.optString("name", "");
                    if (name.isEmpty()) continue;
                    JSONArray ts = ro.optJSONArray("types"), ps = ro.optJSONArray("idPrefixes");
                    m.resources.add(new Object[] {name, ts == null ? null : strings(ts), ps == null ? null : strings(ps)});
                }
            }
        }
        JSONArray cats = o.optJSONArray("catalogs");
        if (cats != null) {
            Set<String> seen = new HashSet<>();
            for (int i = 0; i < cats.length() && m.catalogs.size() < MAX_CATALOGS; i++) {
                JSONObject co = cats.optJSONObject(i);
                if (co == null) continue;
                Catalog c = new Catalog();
                c.type = co.optString("type", "");
                c.id = co.optString("id", "");
                if (c.type.isEmpty() || c.id.isEmpty() || !seen.add(c.type + "\n" + c.id)) continue;
                c.name = co.optString("name", "").trim();
                if (c.name.isEmpty()) c.name = c.id;
                // Two ways to say which extras there are: "extra" objects (current SDK), or the older
                // extraSupported / extraRequired name lists, with "genres" for the options.
                JSONArray extra = co.optJSONArray("extra");
                if (extra != null) {
                    for (int k = 0; k < extra.length() && k < MAX_LIST; k++) {
                        JSONObject e = extra.optJSONObject(k);
                        if (e == null) continue;
                        String n = e.optString("name", "");
                        boolean req = e.optBoolean("isRequired", false);
                        if ("genre".equals(n)) {
                            if (c.genres.isEmpty()) c.genres.addAll(strings(e.optJSONArray("options")));
                            c.genreRequired = req;
                        } else if ("skip".equals(n)) {
                            c.skip = true;
                        } else if (req) {
                            c.otherRequired = true;
                        }
                    }
                }
                List<String> supported = strings(co.optJSONArray("extraSupported"));
                for (String n : strings(co.optJSONArray("extraRequired"))) {
                    if ("genre".equals(n)) c.genreRequired = true;
                    else if (!"skip".equals(n)) c.otherRequired = true;
                }
                if (supported.contains("skip")) c.skip = true;
                if (c.genres.isEmpty()) c.genres.addAll(strings(co.optJSONArray("genres")));
                // a required genre with nothing to pick from can't be asked for
                if (c.genreRequired && c.genres.isEmpty()) c.otherRequired = true;
                m.catalogs.add(c);
            }
        }
        return m;
    }

    private static List<String> strings(JSONArray a) {
        List<String> out = new ArrayList<>();
        if (a == null) return out;
        List<Object> values = new ArrayList<>();
        for (int i = 0; i < a.length() && i < MAX_LIST_SCAN; i++) values.add(a.opt(i));
        return distinct(values, MAX_LIST);
    }

    /** Most entries kept from one list in a manifest (types, genres, id prefixes...), and most looked at for them. */
    static final int MAX_LIST = 1000, MAX_LIST_SCAN = 20_000;
    /** Most catalogs and resources read from one manifest. */
    static final int MAX_CATALOGS = 300, MAX_RESOURCES = 100;

    /**
     * The non-empty texts among {@code values}, each once, in their order, at most {@code max}: in one pass, so a
     * manifest with a huge list (tens of thousands of genres) is read in a moment.
     */
    static List<String> distinct(List<?> values, int max) {
        java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
        for (Object v : values) {
            if (out.size() >= max) break;
            if (v instanceof String && !((String) v).isEmpty()) out.add((String) v);
        }
        return new ArrayList<>(out);
    }

    /** Downloads and reads an add-on's manifest. Throws a {@link Failure} that's safe to show. */
    static Manifest fetchManifest(String base) throws Failure {
        String body = fetch(manifestUrl(base), MAX_MANIFEST);
        Manifest m;
        try {
            m = parseManifest(new JSONObject(body));
        } catch (Throwable e) {
            throw new Failure("that link isn't a Stremio-compatible add-on (no manifest there)", false);
        }
        if (m.id.isEmpty() || m.name.isEmpty()) throw new Failure("that link isn't a Stremio-compatible add-on (no manifest there)", false);
        return m;
    }

    // ------------------------------------------------------------------ catalogs, schedules, streams

    /** One page of a catalog's items (its "metas"), as the add-on sent them. */
    static JSONArray catalogPage(String base, Catalog c, String genre, int skip) throws Failure {
        String url = resourceUrl(base, "catalog", c.type, c.id, "genre", genre, "skip", skip > 0 ? String.valueOf(skip) : null);
        try {
            // without the items' episode lists ("videos"): nothing here uses them (a channel's schedule comes from its meta)
            JSONArray a = new JSONObject(fetch(url, MAX_CATALOG, "videos", MAX_CATALOG_READ)).optJSONArray("metas");
            return a == null ? new JSONArray() : a;
        } catch (Failure f) {
            throw f;
        } catch (Throwable e) { // also a list too big for memory, or nested too deep to read
            throw new Failure("the add-on sent a list Vesper can't read", false);
        }
    }

    /** One programme in a TV channel's schedule. */
    static final class Show {
        long s, e;
        String title, desc, img;
    }

    /**
     * A TV channel's schedule from its meta: the "videos" with a start time (TV add-ons give startTime/endTime, or
     * released and a runtime). Sorted, without overlaps; empty when the add-on has none.
     */
    static List<Show> schedule(String base, String type, String id) throws Failure {
        try {
            return schedule(new JSONObject(fetch(resourceUrl(base, "meta", type, id), MAX_META)).optJSONObject("meta"));
        } catch (Failure f) {
            throw f;
        } catch (Throwable e) { // also odd values in the programmes: a schedule is never worth a crash
            throw new Failure("the add-on sent a schedule Vesper can't read", false);
        }
    }

    /** The programmes in a channel's meta; see {@link #schedule(String, String, String)}. */
    static List<Show> schedule(JSONObject meta) {
        List<Show> out = new ArrayList<>();
        JSONArray v = meta == null ? null : meta.optJSONArray("videos");
        if (v == null) return out;
        for (int i = 0; i < v.length(); i++) {
            JSONObject o = v.optJSONObject(i);
            if (o == null) continue;
            long s = epochSeconds(o.optString("startTime", null));
            if (s < 0) s = epochSeconds(o.optString("released", null));
            if (s < 0) continue;
            long e = epochSeconds(o.optString("endTime", null));
            if (e <= s) {
                int min = runtimeMinutes(o.optString("runtime", null));
                e = min > 0 ? s + min * 60L : -1;
            }
            Show sh = new Show();
            sh.s = s;
            sh.e = e;
            sh.title = firstText(o, "title", "name");
            if (TextUtils.isEmpty(sh.title)) continue;
            sh.desc = firstText(o, "overview", "description");
            String img = o.optString("thumbnail", "");
            sh.img = img.startsWith("https://") || img.startsWith("http://") ? img : null;
            out.add(sh);
        }
        Collections.sort(out, (a, b) -> Long.compare(a.s, b.s));
        // A programme with no end runs until the next one; one that runs into the next is cut there.
        List<Show> clean = new ArrayList<>();
        for (int i = 0; i < out.size(); i++) {
            Show sh = out.get(i);
            Show next = i + 1 < out.size() ? out.get(i + 1) : null;
            if (next != null && next.s == sh.s) continue; // the same slot twice: keep the later entry
            if (next != null && (sh.e < 0 || sh.e > next.s)) sh.e = next.s;
            if (sh.e <= sh.s) continue;
            clean.add(sh);
        }
        return clean;
    }

    private static String firstText(JSONObject o, String a, String b) {
        String v = o.optString(a, "").trim();
        if (v.isEmpty() || "null".equals(v)) v = o.optString(b, "").trim();
        return v.isEmpty() || "null".equals(v) ? null : v;
    }

    /**
     * Stream links for an item, in the guide's form: {"u": link, "h": {request headers}}. Only links a player can
     * open directly (http/https); torrents, YouTube ids and "open on the web" links are left out.
     */
    static JSONArray streams(String base, String type, String id) throws Failure {
        JSONArray a;
        try {
            a = new JSONObject(fetch(resourceUrl(base, "stream", type, id), MAX_STREAMS)).optJSONArray("streams");
        } catch (Failure f) {
            throw f;
        } catch (Throwable e) {
            throw new Failure("the add-on sent links Vesper can't read", false);
        }
        JSONArray out = new JSONArray();
        if (a == null) return out;
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject s = a.optJSONObject(i);
            if (s == null) continue;
            String u = s.optString("url", "").trim();
            String low = u.toLowerCase(Locale.ROOT);
            if (!(low.startsWith("https://") || low.startsWith("http://")) || !seen.add(u)) continue;
            try {
                JSONObject g = new JSONObject();
                g.put("u", u);
                JSONObject hints = s.optJSONObject("behaviorHints");
                JSONObject proxy = hints == null ? null : hints.optJSONObject("proxyHeaders");
                JSONObject req = proxy == null ? null : proxy.optJSONObject("request");
                if (req != null && req.length() > 0) {
                    JSONObject h = new JSONObject();
                    for (Iterator<String> it = req.keys(); it.hasNext() && h.length() < MAX_HEADERS; ) {
                        String k = it.next();
                        Object v = req.opt(k);
                        if (v instanceof String && headerOk(k, (String) v)) h.put(k, v);
                    }
                    if (h.length() > 0) g.put("h", h);
                }
                out.put(g);
            } catch (Exception ignored) {}
        }
        return out;
    }

    /** Request headers an add-on can give one stream link at most, and how long a header's name and value can be. */
    static final int MAX_HEADERS = 16, MAX_HEADER_NAME = 64, MAX_HEADER_VALUE = 2048;

    /**
     * Whether a request header (an add-on's, or your playlist's) can be sent: a plain header name (RFC 9110 token
     * characters), and a value of printable ASCII and tabs. A line break in a value would end the header early and add
     * others to the request, and Android's HTTP stack refuses control and non-ASCII characters outright, which would
     * stop the channel from tuning.
     */
    static boolean headerOk(String name, String value) {
        if (name == null || value == null || name.isEmpty() || name.length() > MAX_HEADER_NAME
                || value.length() > MAX_HEADER_VALUE) {
            return false;
        }
        for (int i = 0; i < name.length(); i++) {
            char ch = name.charAt(i);
            boolean ok = (ch >= 'a' && ch <= 'z') || (ch >= 'A' && ch <= 'Z') || (ch >= '0' && ch <= '9')
                    || "!#$%&'*+-.^_`|~".indexOf(ch) >= 0;
            if (!ok) return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if ((ch < 0x20 && ch != '\t') || ch >= 0x7F) return false;
        }
        return true;
    }

    // ------------------------------------------------------------------ network

    /** Redirects one fetch follows at most. */
    static final int MAX_REDIRECTS = 3;

    static boolean isRedirect(int code) {
        return code == 301 || code == 302 || code == 303 || code == 307 || code == 308;
    }

    /**
     * Where a redirect from {@code from} to {@code location} (which may be relative) leads, or null when it isn't
     * followed: only web links, and never from https back to http.
     */
    static String redirectTarget(String from, String location) {
        if (from == null || location == null || location.trim().isEmpty()) return null;
        try {
            URL base = new URL(from);
            URL next = new URL(base, location.trim());
            String was = base.getProtocol().toLowerCase(Locale.ROOT), now = next.getProtocol().toLowerCase(Locale.ROOT);
            if (!"http".equals(now) && !"https".equals(now)) return null;
            if ("https".equals(was) && !"https".equals(now)) return null;
            if (next.getHost() == null || next.getHost().isEmpty() || next.getUserInfo() != null) return null;
            return next.toString();
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * GET with a size cap. Errors say what happened, never where: the link may hold the add-on's config.
     */
    static String fetch(String url, long maxBytes) throws Failure {
        return fetch(url, maxBytes, null, maxBytes);
    }

    /**
     * GET with a size cap, with the value of every {@code dropKey} field left out as it arrives (null: all of it):
     * up to {@code maxRead} is read, and what's kept counts against {@code maxBytes}. See {@link Trim}.
     */
    static String fetch(String url, long maxBytes, String dropKey, long maxRead) throws Failure {
        HttpURLConnection con = null;
        try {
            String at = url;
            int code;
            // Redirects by hand: Android's own handling won't follow http -> https, which add-ons moved to https
            // (and an old http:// link someone pastes) rely on.
            for (int hop = 0; ; hop++) {
                con = (HttpURLConnection) new URL(at).openConnection();
                con.setConnectTimeout(8000);
                con.setReadTimeout(15000);
                con.setInstanceFollowRedirects(false);
                con.setRequestProperty("User-Agent", UA);
                con.setRequestProperty("Accept", "application/json");
                code = con.getResponseCode();
                if (!isRedirect(code)) break;
                String next = redirectTarget(at, con.getHeaderField("Location"));
                con.disconnect();
                con = null;
                if (next == null) throw new Failure("the add-on sent Vesper somewhere it can't follow", false);
                if (hop >= MAX_REDIRECTS) throw new Failure("the add-on redirected too many times", false);
                at = next;
            }
            if (code == 404) throw new Failure("the add-on has no answer there (HTTP 404)", false);
            if (code == 401 || code == 403) throw new Failure("the add-on refused (HTTP " + code + "); check its settings", false);
            if (code == 429) throw new Failure("the add-on is busy (too many requests); try again in a minute", true);
            if (code >= 500) throw new Failure("the add-on's server had a problem (HTTP " + code + ")", true);
            if (code != 200) throw new Failure("the add-on answered HTTP " + code, false);
            long len = con.getContentLengthLong();
            if (len > (dropKey == null ? maxBytes : maxRead)) throw new Failure("the add-on's answer is too large", false);
            try (InputStream in = con.getInputStream()) {
                if (dropKey != null) return Trim.read(in, dropKey, maxBytes, maxRead);
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] b = new byte[16384];
                int n;
                long total = 0;
                while ((n = in.read(b)) > 0) {
                    total += n;
                    if (total > maxBytes) throw new Failure("the add-on's answer is too large", false);
                    bo.write(b, 0, n);
                }
                return bo.toString("UTF-8");
            }
        } catch (Failure f) {
            throw f;
        } catch (UnknownHostException e) {
            throw new Failure("couldn't find the add-on's server (no internet, or a typo in the link)", true);
        } catch (SocketTimeoutException e) {
            throw new Failure("the add-on took too long to answer", true);
        } catch (java.net.MalformedURLException e) {
            throw new Failure("that isn't a valid link", false);
        } catch (javax.net.ssl.SSLException e) {
            throw new Failure("couldn't open a secure connection to the add-on", true);
        } catch (Trim.TooLarge e) {
            throw new Failure("the add-on's answer is too large", false);
        } catch (IOException e) {
            throw new Failure("couldn't reach the add-on", true);
        } catch (Throwable t) {
            throw new Failure("couldn't reach the add-on", true);
        } finally {
            if (con != null) con.disconnect();
        }
    }

    /**
     * Reads a JSON answer with the value of every field named {@code key} replaced by null, as it arrives, so a part
     * Vesper doesn't use is never held in memory: a page of 20 series that carry all their episodes can be 10 MB,
     * and a few hundred KB without them. Keys are matched as written (an escaped key isn't recognised, and is kept).
     * A broken answer stays broken (the JSON reader then says so). Plain Java, so the host checks run it.
     */
    static final class Trim {
        /** More was sent than may be read. */
        static final class TooLarge extends IOException {}

        private final java.io.Reader r;
        private final StringBuilder out = new StringBuilder();
        private final long maxOut;
        private long keptBytes;
        private final char[] buf = new char[16384];
        private int pos, end, pushed = -1;

        private Trim(java.io.Reader r, long maxOut) {
            this.r = r;
            this.maxOut = maxOut;
        }

        /** {@code in} as UTF-8, at most {@code maxIn} bytes of it, keeping at most {@code maxOut} UTF-8 bytes. */
        static String read(InputStream in, String key, long maxOut, long maxIn) throws IOException, Failure {
            return read(new java.io.InputStreamReader(new Counted(in, maxIn), java.nio.charset.StandardCharsets.UTF_8), key, maxOut);
        }

        static String read(java.io.Reader reader, String key, long maxOut) throws IOException, Failure {
            Trim t = new Trim(reader, maxOut);
            String candidate = null; // the text that just ended: a key when ':' comes next
            int c;
            while ((c = t.next()) >= 0) {
                if (c == '"') {
                    t.put(c);
                    candidate = t.copyString(key.length());
                    continue;
                }
                t.put(c);
                if (c == ':') {
                    if (key.equals(candidate)) {
                        t.skipValue();
                        t.put('n'); t.put('u'); t.put('l'); t.put('l');
                    }
                    candidate = null;
                } else if (!space(c)) {
                    candidate = null;
                }
            }
            return t.out.toString();
        }

        private int next() throws IOException {
            if (pushed >= 0) { int c = pushed; pushed = -1; return c; }
            if (pos == end) {
                end = r.read(buf, 0, buf.length);
                pos = 0;
                if (end <= 0) { end = 0; return -1; }
            }
            return buf[pos++];
        }

        private void put(int c) throws Failure {
            // Reader gives UTF-16 chars. Count their UTF-8 size, including a supplementary character's pair,
            // so non-Latin catalogs cannot retain three times the advertised byte budget.
            int bytes = c <= 0x7F ? 1 : c <= 0x7FF ? 2
                    : Character.isLowSurrogate((char) c) && out.length() > 0
                    && Character.isHighSurrogate(out.charAt(out.length() - 1)) ? 1 : 3;
            if (keptBytes + bytes > maxOut) throw new Failure("the add-on's answer is too large", false);
            keptBytes += bytes;
            out.append((char) c);
        }

        /** Copies the rest of a text (after its opening quote) to the output; its content when at most {@code limit} long. */
        private String copyString(int limit) throws IOException, Failure {
            StringBuilder s = new StringBuilder();
            boolean esc = false;
            int c;
            while ((c = next()) >= 0) {
                put(c);
                if (esc) {
                    esc = false;
                } else if (c == '\\') {
                    esc = true;
                } else if (c == '"') {
                    return s.length() <= limit ? s.toString() : null;
                }
                if (s.length() <= limit) s.append((char) c);
            }
            return null;
        }

        /** Reads past one value (after a key's ':') without keeping it. */
        private void skipValue() throws IOException {
            int c = next();
            while (c >= 0 && space(c)) c = next();
            if (c < 0) return;
            if (c == '"') { skipString(); return; }
            if (c == '{' || c == '[') {
                int depth = 1;
                while (depth > 0 && (c = next()) >= 0) {
                    if (c == '"') skipString();
                    else if (c == '{' || c == '[') depth++;
                    else if (c == '}' || c == ']') depth--;
                }
                return;
            }
            // a number, true, false or null: up to what follows it, which is kept
            while ((c = next()) >= 0) {
                if (c == ',' || c == '}' || c == ']' || space(c)) { pushed = c; return; }
            }
        }

        private void skipString() throws IOException {
            boolean esc = false;
            int c;
            while ((c = next()) >= 0) {
                if (esc) esc = false;
                else if (c == '\\') esc = true;
                else if (c == '"') return;
            }
        }

        private static boolean space(int c) {
            return c == ' ' || c == '\n' || c == '\r' || c == '\t';
        }

        /** Stops reading past {@code max} bytes. */
        private static final class Counted extends java.io.FilterInputStream {
            private final long max;
            private long n;

            Counted(InputStream in, long max) {
                super(in);
                this.max = max;
            }

            @Override public int read() throws IOException {
                int b = super.read();
                if (b >= 0 && ++n > max) throw new TooLarge();
                return b;
            }

            @Override public int read(byte[] b, int off, int len) throws IOException {
                int k = super.read(b, off, len);
                if (k > 0 && (n += k) > max) throw new TooLarge();
                return k;
            }
        }
    }
}
