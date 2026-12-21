package com.vesper.home;

import org.xmlpull.v1.XmlPullParser;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.Writer;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * "My playlist" parsing with no Android dependencies, so the host regression checks can run it:
 * M3U/M3U8 channel lists, XMLTV guides (streamed through any {@link XmlPullParser}), and the two small
 * on-device cache formats. Playlist links and stream links often carry the provider's username and
 * password, so nothing here logs or formats a URL into a message.
 */
final class PlaylistParser {
    private PlaylistParser() {}

    /** Live channels kept from one playlist (provider lists can hold 100k+ films and episodes). */
    static final int MAX_CHANNELS = 20000;
    /**
     * Programmes kept per channel and in total (shared fairly between the matched channels, so a big list keeps
     * fewer hours each rather than none for the channels late in the file), and the longest description kept.
     */
    // at least now and next for each channel: with 6, a list of more than 6,667 channels ran out before its last ones (sweep, 21 Dec)
    static final int MAX_PER_CHANNEL = 80, MIN_PER_CHANNEL = 2, MAX_PROGS = 40000, MAX_DESC = 300;

    /**
     * Programmes kept per channel for this many channels with a guide. A guide that declares no channels (XMLTV allows
     * that) counts the playlist's own channels instead, so the last ones still get theirs (Codex's fifth recheck).
     */
    static int perChannel(int channels) {
        return Math.max(MIN_PER_CHANNEL, Math.min(MAX_PER_CHANNEL, MAX_PROGS / Math.max(1, channels)));
    }

    /** Cuts each channel's programmes to {@code budget}, keeping the first ones; returns how many are left in all. */
    static int cutTo(Map<String, List<Prog>> out, int budget) {
        int left = 0;
        for (List<Prog> l : out.values()) {
            if (l.size() > budget) l.subList(budget, l.size()).clear();
            left += l.size();
        }
        return left;
    }

    static final class Stream {
        String url, ua, ref;
        /** Other request headers, e.g. Origin or Cookie from Kodi-style "url|Header=value" links. */
        final Map<String, String> extra = new LinkedHashMap<>();
    }

    static final class Entry {
        /** Unique within the playlist: the display name, with " #2" etc. when two different channels share it. */
        String id;
        String name, tvgId = "", tvgName = "", logo, group = "";
        final List<Stream> streams = new ArrayList<>();
    }

    static final class Result {
        final List<Entry> channels = new ArrayList<>();
        /** The guide named in the #EXTM3U header (url-tvg / x-tvg-url), or null. */
        String tvgUrl;
        int skippedVod, skippedOther;
        boolean truncated;
        /** The link is a single HLS stream, not a channel list. */
        boolean hlsStream;
        /** The text didn't look like an M3U playlist at all. */
        boolean notPlaylist;
        /** Fingerprint of the link this list came from (set by Playlist), so stale work can tell it was replaced. */
        String srcFp;
    }

    static final class Prog {
        long s, e;
        String t, sub, desc, cat, icon;
    }

    // ------------------------------------------------------------------ links

    /**
     * A playlist or guide link as typed: blank stays blank, http:// and https:// are kept (many IPTV providers only
     * serve plain HTTP), a bare internet host gets https:// and a bare home-network host (192.168.x.x, nas:34400,
     * tvheadend.local ...) gets http://, as servers on your own network rarely have a certificate. Returns null for
     * spaces, line breaks or any other scheme.
     */
    static String normalizeUrl(String raw) {
        if (raw == null) return "";
        String v = stripBlank(raw);
        if (v.isEmpty()) return "";
        for (int i = 0; i < v.length(); i++) if (blank(v.charAt(i)) || Character.isISOControl(v.charAt(i))) return null;
        String low = v.toLowerCase(Locale.ROOT);
        if (low.startsWith("https://")) return v.length() > 8 ? v : null;
        if (low.startsWith("http://")) return v.length() > 7 ? v : null;
        if (v.contains("://")) return null;
        int slash = v.indexOf('/');
        String host = slash < 0 ? v : v.substring(0, slash);
        if (!host.matches("[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*(:\\d{1,5})?")) return null;
        String name = host.replaceFirst(":\\d+$", "").toLowerCase(Locale.ROOT);
        boolean port = name.length() != host.length();
        if (name.indexOf('.') < 0 && !port && !name.equals("localhost")) return null; // one word with no port isn't a link
        return (lanHost(name) ? "http://" : "https://") + v;
    }

    /** A host on your own network: a private or loopback IPv4 address, localhost, a .local/.lan/.home name, or one word. */
    static boolean lanHost(String name) {
        if (name.indexOf('.') < 0) return true;
        if (name.equals("localhost") || name.endsWith(".local") || name.endsWith(".lan") || name.endsWith(".home")
                || name.endsWith(".home.arpa") || name.endsWith(".internal") || name.endsWith(".localdomain")) return true;
        if (!name.matches("\\d{1,3}(\\.\\d{1,3}){3}")) return false;
        String[] o = name.split("\\.");
        int a = Integer.parseInt(o[0]), b = Integer.parseInt(o[1]);
        return a == 10 || a == 127 || (a == 192 && b == 168) || (a == 172 && b >= 16 && b <= 31) || (a == 169 && b == 254)
                || (a == 100 && b >= 64 && b <= 127);
    }

    /** Spaces, no-break spaces and zero-width characters, which pasted links sometimes carry. */
    private static boolean blank(char c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c) || c == '\u200B' || c == '\u200C' || c == '\u200D' || c == '\uFEFF';
    }

    private static String stripBlank(String s) {
        int a = 0, b = s.length();
        while (a < b && (blank(s.charAt(a)) || Character.isISOControl(s.charAt(a)))) a++;
        while (b > a && (blank(s.charAt(b - 1)) || Character.isISOControl(s.charAt(b - 1)))) b--;
        return s.substring(a, b);
    }

    /** Short one-way fingerprint of a link, so caches can tell when it changed without storing it twice. */
    static String fingerprint(String url) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest((url == null ? "" : url).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8; i++) sb.append(String.format(Locale.ROOT, "%02x", d[i] & 0xFF));
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(url == null ? 0 : url.hashCode());
        }
    }

    // ------------------------------------------------------------------ M3U

    static Result parseM3u(BufferedReader r) throws IOException {
        Result res = new Result();
        Map<String, Entry> byKey = new HashMap<>();
        java.util.Set<String> ids = new java.util.HashSet<>();
        Map<String, String> attrs = null;
        String extinfName = null, grp = null, ua = null, ref = null;
        Map<String, String> extra = null;
        boolean first = true;
        String line;
        while ((line = r.readLine()) != null) {
            if (first && !line.isEmpty() && line.charAt(0) == '﻿') line = line.substring(1);
            line = line.trim();
            if (line.isEmpty()) continue;
            if (first) {
                first = false;
                // an error page, JSON, or a video stream rather than a list
                if (!line.startsWith("#") && !isPlayable(line)) {
                    res.notPlaylist = true;
                    return res;
                }
            }
            if (line.startsWith("#")) {
                String up = line.toUpperCase(Locale.ROOT);
                if (up.startsWith("#EXTM3U")) {
                    if (res.tvgUrl == null) {
                        Map<String, String> h = new HashMap<>();
                        parseAttrs(line.substring(7), 0, h);
                        res.tvgUrl = firstHttp(h.get("url-tvg"), h.get("x-tvg-url"), h.get("tvg-url"));
                    }
                } else if (up.startsWith("#EXTINF")) {
                    // options may come before or after #EXTINF; only an #EXTINF that never got a link drops them
                    if (attrs != null) { grp = null; ua = null; ref = null; extra = null; }
                    attrs = new HashMap<>();
                    extinfName = parseExtinf(line, attrs);
                } else if (up.startsWith("#EXTGRP:")) {
                    grp = line.substring(8).trim();
                } else if (up.startsWith("#EXTVLCOPT:")) {
                    String kv = line.substring(11);
                    int eq = kv.indexOf('=');
                    if (eq > 0) {
                        String k = kv.substring(0, eq).trim().toLowerCase(Locale.ROOT), v = kv.substring(eq + 1).trim();
                        if (v.isEmpty()) continue;
                        if (k.equals("http-user-agent")) ua = v;
                        else if (k.equals("http-referrer") || k.equals("http-referer")) ref = v;
                        else if (k.equals("http-origin")) { if (extra == null) extra = new LinkedHashMap<>(); extra.put("Origin", v); }
                    }
                } else if (up.startsWith("#EXT-X-TARGETDURATION") || up.startsWith("#EXT-X-STREAM-INF")
                        || up.startsWith("#EXT-X-MEDIA-SEQUENCE")) {
                    // An HLS stream (master or media playlist), not a list of channels.
                    if (res.channels.isEmpty()) { res.hlsStream = true; return res; }
                }
                continue;
            }
            // a link line closes the entry
            Map<String, String> a = attrs != null ? attrs : Collections.<String, String>emptyMap();
            String name = extinfName;
            String group = firstNonEmpty(a.get("group-title"), grp);
            Stream st = new Stream();
            String link = line;
            int bar = link.indexOf('|');
            if (bar > 0 && link.indexOf('=', bar) > bar) {
                pipeHeaders(link.substring(bar + 1), st);
                link = link.substring(0, bar).trim();
            }
            st.url = link;
            if (st.ua == null) st.ua = firstNonEmpty(ua, a.get("http-user-agent"), a.get("user-agent"));
            if (st.ref == null) st.ref = firstNonEmpty(ref, a.get("http-referrer"), a.get("http-referer"), a.get("referrer"));
            if (extra != null) for (Map.Entry<String, String> x : extra.entrySet()) if (!st.extra.containsKey(x.getKey())) st.extra.put(x.getKey(), x.getValue());
            attrs = null; extinfName = null; grp = null; ua = null; ref = null; extra = null;

            if (!isPlayable(link)) { res.skippedOther++; continue; }
            if (isVod(link)) { res.skippedVod++; continue; }
            String tvgId = nz(a.get("tvg-id")), tvgName = nz(a.get("tvg-name"));
            if (name == null || name.isEmpty()) name = !tvgName.isEmpty() ? tvgName : !tvgId.isEmpty() ? tvgId : "Channel " + (res.channels.size() + 1);
            String key = name.toLowerCase(Locale.ROOT) + "\u0001" + tvgId.toLowerCase(Locale.ROOT);
            Entry e = byKey.get(key);
            if (e == null) {
                if (res.channels.size() >= MAX_CHANNELS) { res.truncated = true; continue; }
                e = new Entry();
                e.name = name;
                e.tvgId = tvgId;
                e.tvgName = tvgName;
                e.logo = emptyToNull(firstNonEmpty(a.get("tvg-logo"), a.get("logo")));
                e.group = nz(group);
                // unique even when a channel is literally called "A #2" and two others are called "A"
                String id = name;
                for (int n = 2; !ids.add(id.toLowerCase(Locale.ROOT)); n++) id = name + " #" + n;
                e.id = id;
                byKey.put(key, e);
                res.channels.add(e);
            }
            boolean dup = false;
            for (Stream o : e.streams) if (o.url.equals(st.url)) { dup = true; break; }
            if (!dup && e.streams.size() < 8) e.streams.add(st);
        }
        return res;
    }

    /** "#EXTINF:-1 key="value" ...,Display name" -> attributes into {@code out}, returns the display name. */
    static String parseExtinf(String line, Map<String, String> out) {
        int colon = line.indexOf(':');
        if (colon < 0) return null;
        String s = line.substring(colon + 1);
        int i = 0, n = s.length();
        // duration (-1, 0, 10.0 ...)
        while (i < n && !Character.isWhitespace(s.charAt(i)) && s.charAt(i) != ',') i++;
        int comma = parseAttrs(s, i, out);
        if (comma < 0 || comma >= n) return null;
        String name = s.substring(comma + 1).trim();
        return name.isEmpty() ? null : name;
    }

    /** Reads key=value attributes from {@code i}; returns the index of the comma that starts the name, or -1. */
    private static int parseAttrs(String s, int i, Map<String, String> out) {
        int n = s.length();
        while (i < n) {
            char c = s.charAt(i);
            if (c == ',') return i;
            if (Character.isWhitespace(c)) { i++; continue; }
            int ks = i;
            while (i < n && s.charAt(i) != '=' && s.charAt(i) != ',' && !Character.isWhitespace(s.charAt(i))) i++;
            String key = s.substring(ks, i).toLowerCase(Locale.ROOT);
            if (i < n && s.charAt(i) == '=') {
                i++;
                String val;
                if (i < n && (s.charAt(i) == '"' || s.charAt(i) == '\'')) {
                    char q = s.charAt(i++);
                    int end = s.indexOf(q, i);
                    if (end < 0) end = n;
                    val = s.substring(i, end);
                    i = Math.min(n, end + 1);
                } else {
                    int vs = i;
                    while (i < n && s.charAt(i) != ',' && !Character.isWhitespace(s.charAt(i))) i++;
                    val = s.substring(vs, i);
                }
                if (!key.isEmpty() && !out.containsKey(key)) out.put(key, val.trim());
            }
        }
        return -1;
    }

    /** Kodi-style "User-Agent=..&Referer=.." after a '|' in the link. */
    private static void pipeHeaders(String s, Stream st) {
        for (String part : s.split("&")) {
            int eq = part.indexOf('=');
            if (eq <= 0) continue;
            String k = part.substring(0, eq).trim(), v = part.substring(eq + 1).trim();
            try { v = URLDecoder.decode(v.replace("+", "%2B"), "UTF-8"); } catch (Exception ignored) {}
            if (k.isEmpty() || v.isEmpty()) continue;
            String low = k.toLowerCase(Locale.ROOT);
            if (low.equals("user-agent")) st.ua = v;
            else if (low.equals("referer") || low.equals("referrer")) st.ref = v;
            else if (k.matches("[A-Za-z0-9-]+")) st.extra.put(k, v);
        }
    }

    static boolean isPlayable(String link) {
        String l = link.toLowerCase(Locale.ROOT);
        return l.startsWith("http://") || l.startsWith("https://") || l.startsWith("rtsp://");
    }

    /**
     * Films and series in provider lists: Xtream-style /movie/ and /series/ paths, or file-only formats. Not .mp4
     * or .flv: live channels use those too (HTTP-FLV, live MP4).
     */
    static boolean isVod(String link) {
        String l = link.toLowerCase(Locale.ROOT);
        int q = l.indexOf('?');
        String path = q >= 0 ? l.substring(0, q) : l;
        if (path.contains("/movie/") || path.contains("/series/") || path.contains("/movies/")) return true;
        return path.endsWith(".mkv") || path.endsWith(".avi") || path.endsWith(".mov") || path.endsWith(".m4v") || path.endsWith(".wmv");
    }

    /** An HLS manifest link (.m3u8 / .m3u path), as opposed to a raw .ts, Xtream /live/ or other video stream. */
    static boolean looksHls(String link) {
        if (link == null) return false;
        String l = link.toLowerCase(Locale.ROOT);
        int cut = l.length();
        int q = l.indexOf('?'), h = l.indexOf('#');
        if (q >= 0) cut = q;
        if (h >= 0 && h < cut) cut = h;
        String path = l.substring(0, cut);
        return path.endsWith(".m3u8") || path.endsWith(".m3u");
    }

    /** Writes a parsed list back as a compact M3U (live channels only) that {@link #parseM3u} reads back the same. */
    static void writeM3u(Result r, Writer w) throws IOException {
        w.write("#EXTM3U");
        if (r.tvgUrl != null) w.write(" url-tvg=\"" + attr(r.tvgUrl) + "\"");
        w.write("\n");
        for (Entry e : r.channels) {
            for (Stream s : e.streams) {
                StringBuilder sb = new StringBuilder("#EXTINF:-1");
                if (!e.tvgId.isEmpty()) sb.append(" tvg-id=\"").append(attr(e.tvgId)).append('"');
                if (!e.tvgName.isEmpty()) sb.append(" tvg-name=\"").append(attr(e.tvgName)).append('"');
                if (e.logo != null) sb.append(" tvg-logo=\"").append(attr(e.logo)).append('"');
                if (!e.group.isEmpty()) sb.append(" group-title=\"").append(attr(e.group)).append('"');
                sb.append(',').append(e.name.replace('\n', ' ').replace('\r', ' ')).append('\n');
                if (s.ua != null) sb.append("#EXTVLCOPT:http-user-agent=").append(line(s.ua)).append('\n');
                if (s.ref != null) sb.append("#EXTVLCOPT:http-referrer=").append(line(s.ref)).append('\n');
                sb.append(line(s.url));
                if (!s.extra.isEmpty()) {
                    char sep = '|';
                    for (Map.Entry<String, String> x : s.extra.entrySet()) {
                        sb.append(sep).append(x.getKey()).append('=').append(URLEncoder.encode(x.getValue(), "UTF-8").replace("+", "%20"));
                        sep = '&';
                    }
                }
                sb.append('\n');
                w.write(sb.toString());
            }
        }
        w.flush();
    }

    private static String attr(String s) { return line(s).replace('"', '\''); }
    private static String line(String s) { return s.replace('\n', ' ').replace('\r', ' '); }

    // ------------------------------------------------------------------ matching

    /** The key a channel's programmes are stored under: its tvg-id, or else its name. */
    static String guideKey(Entry e) {
        if (!e.tvgId.isEmpty()) return "i:" + e.tvgId.toLowerCase(Locale.ROOT);
        return "n:" + normName(!e.tvgName.isEmpty() ? e.tvgName : e.name);
    }

    /**
     * What a guide may be matched against: tvg-ids (with and without an "@feed" suffix, so a guide's plain "One.be"
     * fills both One.be@HD and One.be@SD) and normalised names (first channel wins).
     */
    static final class Want {
        final Map<String, List<String>> ids = new HashMap<>();
        final Map<String, String> names = new HashMap<>();
        boolean isEmpty() { return ids.isEmpty() && names.isEmpty(); }
        private void addId(String id, String key) {
            List<String> l = ids.get(id);
            if (l == null) { l = new ArrayList<>(2); ids.put(id, l); }
            if (!l.contains(key)) l.add(key);
        }
    }

    static Want want(List<Entry> channels) {
        Want w = new Want();
        for (Entry e : channels) {
            String key = guideKey(e);
            if (!e.tvgId.isEmpty()) {
                String id = e.tvgId.toLowerCase(Locale.ROOT);
                w.addId(id, key);
                int at = id.indexOf('@');
                if (at > 0) w.addId(id.substring(0, at), key);
            }
            for (String nm : new String[] {e.tvgName, e.name}) {
                String nn = normName(nm);
                if (!nn.isEmpty() && !w.names.containsKey(nn)) w.names.put(nn, key);
            }
        }
        return w;
    }

    /** "BE: VRT 1 HD (1080p)" -> "vrt1" for matching guide channels by name. */
    static String normName(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
        n = n.replaceAll("\\([^)]*\\)|\\[[^\\]]*\\]", " ");
        n = n.replaceFirst("^\\s*[a-z]{2,4}\\s*[:|]\\s*", "");
        n = n.replaceAll("\\b(uhd|fhd|hd|sd|hevc|4k|1080p|720p|576p|480p)\\b", " ");
        return n.replaceAll("[^a-z0-9]+", "");
    }

    // ------------------------------------------------------------------ XMLTV

    /** "20261207183000 +0100" (or shorter, or without a zone = UTC) -> epoch seconds, or -1. */
    static long xmltvTime(String s) {
        if (s == null) return -1;
        s = s.trim();
        int i = 0;
        while (i < s.length() && Character.isDigit(s.charAt(i))) i++;
        if (i < 8) return -1;
        StringBuilder d = new StringBuilder(s.substring(0, Math.min(i, 14)));
        while (d.length() < 14) d.append('0');
        try {
            int y = Integer.parseInt(d.substring(0, 4)), mo = Integer.parseInt(d.substring(4, 6)), da = Integer.parseInt(d.substring(6, 8));
            int h = Integer.parseInt(d.substring(8, 10)), mi = Integer.parseInt(d.substring(10, 12)), se = Integer.parseInt(d.substring(12, 14));
            if (mo < 1 || mo > 12 || da < 1 || da > 31 || h > 23 || mi > 59 || se > 60) return -1;
            long t = daysFromCivil(y, mo, da) * 86400L + h * 3600L + mi * 60L + se;
            String z = s.substring(i).trim().replace(":", "");
            if (z.length() >= 5 && (z.charAt(0) == '+' || z.charAt(0) == '-')) {
                int off = Integer.parseInt(z.substring(1, 3)) * 3600 + Integer.parseInt(z.substring(3, 5)) * 60;
                t -= z.charAt(0) == '+' ? off : -off;
            }
            return t;
        } catch (Exception e) {
            return -1;
        }
    }

    /** Days since 1970-01-01 for a proleptic Gregorian date (H. Hinnant's algorithm). */
    private static long daysFromCivil(int y, int m, int d) {
        y -= m <= 2 ? 1 : 0;
        long era = (y >= 0 ? y : y - 399) / 400;
        long yoe = y - era * 400;
        long doy = (153L * (m + (m > 2 ? -3 : 9)) + 2) / 5 + d - 1;
        long doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
        return era * 146097 + doe - 719468;
    }

    /**
     * Streams an XMLTV guide and keeps only the programmes of channels in {@code want} that end after
     * {@code from} and start before {@code to}, keyed by {@link #guideKey}. Channels are matched on their id
     * first and on their display names otherwise.
     */
    static Map<String, List<Prog>> parseXmltv(XmlPullParser p, Want want, long from, long to) throws Exception {
        return parseXmltv(p, want, from, to, null);
    }

    /**
     * As above; when the guide stops early, what was read so far is returned and {@code cut[0]} says why: "big"
     * over the size cap, else "cut" (the connection dropped or the XML broke off).
     */
    static Map<String, List<Prog>> parseXmltv(XmlPullParser p, Want want, long from, long to, String[] cut) throws Exception {
        Map<String, List<Prog>> out = new HashMap<>();
        Map<String, List<String>> chan = new HashMap<>();   // guide channel id -> keys
        Map<String, Boolean> byId = new HashMap<>();  // key -> claimed through an id match
        java.util.Set<String> seen = new java.util.HashSet<>(); // the playlist channels a programme can land on so far
        int total = 0, budget = -1;
        String chId = null;
        List<String> names = null;
        Prog cur = null;
        List<String> curKeys = null;
        int field = 0; // 1 display-name, 2 title, 3 sub-title, 4 desc, 5 category
        StringBuilder text = new StringBuilder();
        int ev = p.getEventType();
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                String n = p.getName();
                if ("channel".equals(n)) {
                    chId = p.getAttributeValue(null, "id");
                    names = new ArrayList<>();
                } else if ("programme".equals(n)) {
                    cur = null;
                    // channels come before programmes in XMLTV, so by now we know how many matched; a guide that
                    // declares none starts at the largest share, which shrinks as its channels turn up
                    if (budget < 0) budget = perChannel(seen.size());
                    String id = p.getAttributeValue(null, "channel");
                    curKeys = id == null ? null : chan.get(id);
                    if (curKeys == null && id != null) {
                        curKeys = idKeys(want, id);
                        // a channel the guide never declared (XMLTV allows it) or spells another way: one more playlist
                        // channel to share with is a smaller share for each, and what the others took beyond it goes
                        if (curKeys != null && seen.addAll(curKeys) && budget > perChannel(seen.size())) {
                            budget = perChannel(seen.size());
                            total = cutTo(out, budget);
                        }
                    }
                    if (curKeys != null && total < MAX_PROGS) {
                        long s = xmltvTime(p.getAttributeValue(null, "start"));
                        long e = xmltvTime(p.getAttributeValue(null, "stop"));
                        if (s > 0 && s < to && (e <= 0 ? s > from - 6 * 3600 : e > from && e > s)) {
                            cur = new Prog();
                            cur.s = s;
                            cur.e = e > 0 ? e : 0;
                        }
                    }
                } else if (chId != null && "display-name".equals(n)) {
                    field = 1;
                } else if (cur != null) {
                    if ("title".equals(n) && cur.t == null) field = 2;
                    else if ("sub-title".equals(n) && cur.sub == null) field = 3;
                    else if ("desc".equals(n) && cur.desc == null) field = 4;
                    else if ("category".equals(n) && cur.cat == null) field = 5;
                    else if ("icon".equals(n) && cur.icon == null) {
                        String src = p.getAttributeValue(null, "src");
                        if (src != null && src.startsWith("http")) cur.icon = src;
                    }
                }
                text.setLength(0);
            } else if (ev == XmlPullParser.TEXT) {
                if (field != 0 && text.length() < 4000) text.append(p.getText());
            } else if (ev == XmlPullParser.END_TAG) {
                String n = p.getName();
                if (field != 0) {
                    String v = text.toString().replaceAll("\\s+", " ").trim();
                    if (!v.isEmpty()) {
                        if (field == 1 && names != null) names.add(v);
                        else if (cur != null) {
                            if (field == 2) cur.t = v;
                            else if (field == 3) cur.sub = v;
                            else if (field == 4) cur.desc = v.length() > MAX_DESC ? v.substring(0, MAX_DESC - 1).trim() + "…" : v;
                            else if (field == 5) cur.cat = v;
                        }
                    }
                    field = 0;
                } else if ("channel".equals(n) && chId != null) {
                    List<String> keys = idKeys(want, chId);
                    boolean viaId = keys != null;
                    if (keys == null && names != null) {
                        for (String dn : names) {
                            String k = want.names.get(normName(dn));
                            if (k != null) { keys = Collections.singletonList(k); break; }
                        }
                    }
                    if (keys != null) {
                        for (String key : keys) {
                            Boolean had = byId.get(key);
                            if (had != null && (!viaId || had)) continue; // an id match beats a name match; else first wins
                            if (had != null) for (List<String> l : chan.values()) l.remove(key);
                            List<String> mine = chan.get(chId);
                            if (mine == null) { mine = new ArrayList<>(2); chan.put(chId, mine); }
                            mine.add(key);
                            byId.put(key, viaId);
                            seen.add(key);
                        }
                    }
                    // a channel declared after programmes began (against XMLTV's order): a smaller share for each too
                    if (budget > perChannel(seen.size())) {
                        budget = perChannel(seen.size());
                        total = cutTo(out, budget);
                    }
                    chId = null;
                    names = null;
                } else if ("programme".equals(n)) {
                    if (cur != null && cur.t != null) {
                        for (String key : curKeys) {
                            if (total >= MAX_PROGS) break;
                            List<Prog> l = out.get(key);
                            if (l == null) { l = new ArrayList<>(); out.put(key, l); }
                            if (l.size() < budget) { l.add(cur); total++; }
                        }
                    }
                    cur = null;
                    curKeys = null;
                }
                text.setLength(0);
            }
            try {
                ev = p.next();
            } catch (Exception broken) {
                // a guide that breaks off (or goes malformed) late still gives what was read so far
                if (out.isEmpty()) throw broken;
                if (cut != null) cut[0] = "too large".equals(broken.getMessage()) ? "big" : "cut";
                break;
            }
        }
        // order, drop overlaps from duplicate feeds, fill in missing stop times, keep the window
        for (Map.Entry<String, List<Prog>> e : out.entrySet()) {
            List<Prog> l = e.getValue();
            Collections.sort(l, (a, b) -> Long.compare(a.s, b.s));
            List<Prog> keep = new ArrayList<>();
            for (int i = 0; i < l.size(); i++) {
                Prog pr = l.get(i);
                if (pr.e <= 0) {
                    // up to the next programme that starts later (a duplicate with the same start doesn't count)
                    int j = i + 1;
                    while (j < l.size() && l.get(j).s <= pr.s) j++;
                    pr.e = j < l.size() ? l.get(j).s : pr.s + 3600;
                }
                if (!keep.isEmpty() && pr.s < keep.get(keep.size() - 1).e) continue;
                if (pr.e > from && keep.size() < MAX_PER_CHANNEL) keep.add(pr);
            }
            e.setValue(keep);
        }
        out.values().removeIf(List::isEmpty);
        return out;
    }

    private static List<String> idKeys(Want w, String id) {
        String low = id.toLowerCase(Locale.ROOT);
        List<String> k = w.ids.get(low);
        if (k == null) {
            int at = low.indexOf('@');
            if (at > 0) k = w.ids.get(low.substring(0, at));
        }
        return k;
    }

    // ------------------------------------------------------------------ guide cache

    static final String GUIDE_MAGIC = "VGUIDE1";

    /** One programme per line: key, start, stop, title, sub-title, category, icon, description (tab separated). */
    static void writeGuide(Map<String, List<Prog>> g, Writer w) throws IOException {
        w.write(GUIDE_MAGIC + "\n");
        for (Map.Entry<String, List<Prog>> e : g.entrySet()) {
            String k = cell(e.getKey());
            for (Prog p : e.getValue()) {
                w.write(k + '\t' + p.s + '\t' + p.e + '\t' + cell(p.t) + '\t' + cell(p.sub) + '\t' + cell(p.cat) + '\t'
                        + cell(p.icon) + '\t' + cell(p.desc) + '\n');
            }
        }
        w.flush();
    }

    /**
     * Reads {@link #writeGuide} output, keeping programmes that end after {@code from}. With {@code nowOnly} only
     * the first two of each channel are kept (what's on and what's next), for the home screen.
     */
    static Map<String, List<Prog>> readGuide(BufferedReader r, long from, boolean nowOnly) throws IOException {
        Map<String, List<Prog>> out = new HashMap<>();
        String line = r.readLine();
        if (line == null || !line.startsWith(GUIDE_MAGIC)) return out;
        while ((line = r.readLine()) != null) {
            String[] c = line.split("\t", -1);
            if (c.length < 8) continue;
            long s, e;
            try { s = Long.parseLong(c[1]); e = Long.parseLong(c[2]); } catch (NumberFormatException ex) { continue; }
            if (e <= from) continue;
            List<Prog> l = out.get(c[0]);
            if (l == null) { l = new ArrayList<>(); out.put(c[0], l); }
            if (nowOnly && l.size() >= 2) continue;
            Prog p = new Prog();
            p.s = s; p.e = e; p.t = un(c[3]); p.sub = un(c[4]); p.cat = un(c[5]); p.icon = un(c[6]); p.desc = un(c[7]);
            l.add(p);
        }
        return out;
    }

    private static String cell(String s) { return s == null ? "" : s.replace('\t', ' ').replace('\n', ' ').replace('\r', ' '); }
    private static String un(String s) { return s.isEmpty() ? null : s; }

    // ------------------------------------------------------------------ streams

    /** Unwraps gzip (by its magic bytes, whatever the file is called). */
    static InputStream maybeGunzip(InputStream in) throws IOException {
        BufferedInputStream b = new BufferedInputStream(in, 65536);
        b.mark(2);
        int x = b.read(), y = b.read();
        b.reset();
        return x == 0x1f && y == 0x8b ? new BufferedInputStream(new GZIPInputStream(b, 65536), 65536) : b;
    }

    /** Stops reading after {@code max} bytes, so a wrong link (a live video stream, say) can't run forever. */
    static final class Capped extends FilterInputStream {
        private long left;
        Capped(InputStream in, long max) { super(in); left = max; }
        @Override public int read() throws IOException {
            if (left <= 0) throw new IOException("too large");
            int r = super.read();
            if (r >= 0) left--;
            return r;
        }
        @Override public int read(byte[] b, int off, int len) throws IOException {
            if (left <= 0) throw new IOException("too large");
            int r = super.read(b, off, (int) Math.min(len, left));
            if (r > 0) left -= r;
            return r;
        }
    }

    // ------------------------------------------------------------------ helpers

    private static String firstHttp(String... v) {
        for (String s : v) {
            if (s == null) continue;
            for (String part : s.split("[,\\s]+")) {
                String t = part.trim();
                String low = t.toLowerCase(Locale.ROOT);
                if (low.startsWith("http://") || low.startsWith("https://")) return t;
            }
        }
        return null;
    }

    private static String firstNonEmpty(String... v) {
        for (String s : v) if (s != null && !s.trim().isEmpty()) return s.trim();
        return null;
    }

    private static String nz(String s) { return s == null ? "" : s.trim(); }
    private static String emptyToNull(String s) { return s == null || s.trim().isEmpty() ? null : s.trim(); }
}
