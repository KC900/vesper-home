package com.vesper.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Temporary local-Wi-Fi web server for phone-based setup (TMDB key, Weather city, Live TV URL,
 * your own playlist, Stremio add-ons, NextDNS, and custom app icons). Runs only while the Setup from phone dialog is open, gated by a
 * per-session random URL token, and never exposes keys outside your home network.
 *
 * It also serves Search's own page (1.9.2, {@link PhoneSearch}), made with that instead of the setup: then only that answers.
 */
final class PhoneSetup {
    interface Listener {
        void onEvent(String message);
        default void onStatus(String status) {}
    }

    static final int MAX_BODY = 5 * 1024 * 1024;
    /** A backup with up to 6 photos (512 px PNGs, base64) can pass 5 MB; only Restore may send this much. */
    static final int MAX_RESTORE_BODY = 16 * 1024 * 1024;
    static final int HEAD_TIMEOUT_MS = 5000;
    static final int BODY_TIMEOUT_MS = 20000;

    static final class Head {
        final String method;
        final String target;
        final int contentLen;
        final boolean tooLarge;
        Head(String method, String target, int contentLen, boolean tooLarge) {
            this.method = method;
            this.target = target;
            this.contentLen = contentLen;
            this.tooLarge = tooLarge;
        }
    }

    private final class ConnTask implements Runnable {
        final Socket socket;
        ConnTask(Socket socket) { this.socket = socket; }
        @Override public void run() { handle(socket); }
        void reject() {
            synchronized (activeSockets) { activeSockets.remove(socket); }
            closeQuietly(socket);
        }
    }

    private final Context app;
    private final Listener listener;
    private final PhoneSearch search; // null: Setup from phone
    private final Set<Socket> activeSockets = new HashSet<>();
    private volatile ServerSocket server;
    private volatile ThreadPoolExecutor pool;
    private volatile boolean running;
    private volatile boolean phoneConnected;
    /** Vesper is on the TV, not gone behind another app: from there Android lets it open the TV's own settings, else it quietly doesn't. */
    volatile boolean onTv = true;
    private String token = "";

    PhoneSetup(Context ctx, Listener listener) {
        this.app = ctx.getApplicationContext();
        this.listener = listener;
        this.search = null;
    }

    /** Type on your phone: only {@code search} answers, and there's no Context here for anything else. */
    PhoneSetup(PhoneSearch search) {
        this.app = null;
        this.listener = null;
        this.search = search;
    }

    static ThreadPoolExecutor newConnPool(String namePrefix) {
        ThreadPoolExecutor p = new ThreadPoolExecutor(
                8, 12, 30, TimeUnit.SECONDS,
                new LinkedBlockingQueue<>(64),
                r -> { Thread t = new Thread(r, namePrefix); t.setDaemon(true); return t; },
                (r, ex) -> { if (r instanceof ConnTask) ((ConnTask) r).reject(); });
        p.allowCoreThreadTimeOut(true);
        return p;
    }

    /** Starts the temporary local HTTP server and returns the full setup URL, or null if offline. */
    synchronized String start() {
        stop();
        String ip = localIpv4();
        if (ip == null) return null;
        ServerSocket ss = null;
        ThreadPoolExecutor exec = null;
        try {
            try { ss = new ServerSocket(8765); } catch (Throwable busy) { ss = new ServerSocket(0); }
            byte[] rnd = new byte[4];
            new SecureRandom().nextBytes(rnd);
            StringBuilder tb = new StringBuilder(8);
            for (byte b : rnd) tb.append(String.format(Locale.ROOT, "%02x", b & 0xFF));
            token = tb.toString();
            exec = newConnPool("vesper-phone-conn");
            pool = exec;
            server = ss;
            phoneConnected = false;
            running = true;
            String url = "http://" + ip + ":" + ss.getLocalPort() + "/" + token;
            final ServerSocket listen = ss;
            final ThreadPoolExecutor workerPool = exec;
            Thread t = new Thread(() -> acceptLoop(listen, workerPool), "vesper-phone-setup");
            t.setDaemon(true);
            t.start();
            return url;
        } catch (Throwable e) {
            if (exec != null) exec.shutdownNow();
            try { if (ss != null) ss.close(); } catch (Throwable ignored) {}
            return null;
        }
    }

    synchronized void stop() {
        running = false;
        ServerSocket ss = server;
        server = null;
        if (ss != null) try { ss.close(); } catch (Throwable ignored) {}
        ThreadPoolExecutor exec = pool;
        pool = null;
        if (exec != null) exec.shutdownNow();
        List<Socket> toClose;
        synchronized (activeSockets) {
            toClose = new ArrayList<>(activeSockets);
            activeSockets.clear();
        }
        for (Socket s : toClose) closeQuietly(s);
    }

    private void acceptLoop(ServerSocket ss, ThreadPoolExecutor workerPool) {
        while (running) {
            try {
                final Socket s = ss.accept();
                if (!running) { closeQuietly(s); break; }
                synchronized (activeSockets) { activeSockets.add(s); }
                try {
                    workerPool.execute(new ConnTask(s));
                } catch (Throwable rejected) {
                    synchronized (activeSockets) { activeSockets.remove(s); }
                    closeQuietly(s);
                }
            } catch (Throwable closed) {
                break;
            }
        }
    }

    private void handle(Socket s) {
        try (Socket sock = s) {
            sock.setSoTimeout(HEAD_TIMEOUT_MS);
            BufferedInputStream in = new BufferedInputStream(sock.getInputStream());
            OutputStream out = sock.getOutputStream();

            Head head = readHead(in);
            if (head == null) return;
            if (head.tooLarge) {
                if (search != null) sendText(out, 413, "text/plain", ""); // none of the setup's own words there (1.9.2)
                else sendJson(out, 413, error(isRestore(head.target) ? Tr.s(R.string.ps_err_backup_too_large) : Tr.s(R.string.ps_err_file_too_large)));
                return;
            }
            if (head.contentLen > 0) sock.setSoTimeout(BODY_TIMEOUT_MS);

            String method = head.method;
            String rawTarget = head.target;
            int contentLen = head.contentLen;

            int qIdx = rawTarget.indexOf('?');
            String path = qIdx >= 0 ? rawTarget.substring(0, qIdx) : rawTarget;
            String query = qIdx >= 0 ? rawTarget.substring(qIdx + 1) : "";
            String prefix = "/" + token;
            if (!path.equals(prefix) && !path.startsWith(prefix + "/")) {
                if ("/favicon.ico".equals(path) || "/apple-touch-icon.png".equals(path)) {
                    sendText(out, 404, "text/plain", "Not found");
                } else {
                    sendText(out, 404, "text/html; charset=utf-8", search != null ? PhoneSearch.expiredPage() : expiredPage());
                }
                return;
            }
            String sub = path.length() == prefix.length() ? "/" : path.substring(prefix.length());
            if (search != null) { // nothing below answers then: no keys, backup, photos or apps
                search.answer(out, token, method, sub, query, contentLen > PhoneSearch.MAX_BODY ? null : readBody(in, contentLen));
                return;
            }

            if ("GET".equals(method) && "/".equals(sub)) {
                if (!phoneConnected) {
                    phoneConnected = true;
                    emitStatus(Tr.s(R.string.ps_phone_connected));
                }
                sendText(out, 200, "text/html; charset=utf-8", buildPage());
            } else if ("POST".equals(method) && "/developer-options".equals(sub)) {
                if (!HomeUnlock.offered(app)) {
                    sendJson(out, 409, error(Tr.s(R.string.ps_failed)));
                } else if (!onTv) {
                    sendJson(out, 409, error(Tr.s(R.string.ps_home_away, path(R.string.search_rail_page, R.string.page_backup, R.string.set_backup_phone))));
                } else if (Apps.start(app, HomeUnlock.developerOptions())) {
                    homeStarted = true;
                    sendJson(out, 200, "{\"ok\":true}");
                } else {
                    sendJson(out, 500, error(Tr.s(R.string.ps_failed)));
                }
            } else if ("POST".equals(method) && "/home-button".equals(sub)) {
                handleHomeButton(sock, out, new String(readBody(in, contentLen), StandardCharsets.UTF_8));
            } else if ("GET".equals(method) && "/apps".equals(sub)) {
                sendJson(out, 200, buildAppsJson());
            } else if ("GET".equals(method) && "/icon".equals(sub)) {
                String pkg = queryParam(query, "pkg");
                byte[] png = Apps.iconPngBytes(app, pkg);
                if (png == null) sendText(out, 404, "text/plain", "No icon");
                else sendBytes(out, 200, "image/png", png);
            } else if ("POST".equals(method) && "/config".equals(sub)) {
                byte[] body = readBody(in, contentLen);
                handleConfig(out, new String(body, StandardCharsets.UTF_8));
            } else if ("POST".equals(method) && "/icon".equals(sub)) {
                String pkg = queryParam(query, "pkg");
                byte[] body = readBody(in, contentLen);
                if (Apps.saveCustomIcon(app, pkg, body)) {
                    emit(Tr.s(R.string.ps_icon_updated, appLabel(pkg)));
                    sendJson(out, 200, "{\"ok\":true}");
                } else {
                    sendJson(out, 400, error(Tr.s(R.string.ps_err_icon_unreadable)));
                }
            } else if ("POST".equals(method) && "/reset-icon".equals(sub)) {
                String pkg = queryParam(query, "pkg");
                if (U.isValidPackageName(pkg)) {
                    Apps.clearCustomIcon(app, pkg);
                    emit(Tr.s(R.string.ps_icon_restored, appLabel(pkg)));
                    sendJson(out, 200, "{\"ok\":true}");
                } else {
                    sendJson(out, 400, error(Tr.s(R.string.ps_err_package)));
                }
            } else if ("GET".equals(method) && "/wallpapers".equals(sub)) {
                JSONArray ids = new JSONArray();
                for (String id : Wallpapers.ids(app)) ids.put(id);
                sendJson(out, 200, new JSONObject().put("ids", ids).put("max", Wallpapers.MAX).toString());
            } else if ("GET".equals(method) && "/wallpaper".equals(sub)) {
                byte[] jpg = Wallpapers.thumb(app, queryParam(query, "id"));
                if (jpg == null) sendText(out, 404, "text/plain", "No wallpaper");
                else sendBytes(out, 200, "image/jpeg", jpg);
            } else if ("POST".equals(method) && "/wallpaper".equals(sub)) {
                byte[] body = readBody(in, contentLen);
                if (Wallpapers.count(app) >= Wallpapers.MAX) {
                    sendJson(out, 409, error(Tr.n(R.plurals.ps_err_wp_full, Wallpapers.MAX)));
                } else {
                    try {
                        String id = Wallpapers.save(app, body);
                        emit(Tr.s(R.string.ps_wp_added_tv));
                        sendJson(out, 200, "{\"ok\":true,\"id\":" + JSONObject.quote(id) + "}");
                    } catch (Throwable t) {
                        String msg = t.getMessage();
                        if (msg == null || msg.trim().isEmpty()) msg = Tr.s(R.string.ps_err_wp_unreadable);
                        sendJson(out, 400, "{\"error\":" + JSONObject.quote(msg) + "}");
                    }
                }
            } else if ("POST".equals(method) && "/wallpaper-remove".equals(sub)) {
                if (Wallpapers.remove(app, queryParam(query, "id"))) {
                    emit(Tr.s(R.string.ps_wp_removed_tv));
                    sendJson(out, 200, "{\"ok\":true}");
                } else {
                    sendJson(out, 404, error(Tr.s(R.string.ps_err_wp_gone)));
                }
            } else if ("POST".equals(method) && "/collections".equals(sub)) {
                byte[] body = readBody(in, contentLen);
                try {
                    String state = Folders.state(Folders.save(app, new String(body, StandardCharsets.UTF_8)));
                    emit(state);
                    sendJson(out, 200, new JSONObject().put("state", state).put("note", Tr.s(R.string.ps_saved_done)).toString());
                } catch (Folders.Bad b) { // what was there stays
                    sendJson(out, 400, error(b.getMessage()));
                }
            } else if ("POST".equals(method) && "/collections-remove".equals(sub)) {
                Folders.remove(app);
                emit(Tr.s(R.string.ps_col_removed));
                sendJson(out, 200, new JSONObject().put("state", "").put("note", Tr.s(R.string.ps_col_removed)).toString());
            } else if ("GET".equals(method) && "/profiles".equals(sub)) {
                sendJson(out, 200, buildProfilesJson());
            } else if ("GET".equals(method) && "/profile-photo".equals(sub)) {
                String pid = queryParam(query, "id");
                byte[] png = AvatarArt.photoBytes(app, pid);
                if (png == null) sendText(out, 404, "text/plain", "No photo");
                else sendBytes(out, 200, "image/png", png);
            } else if ("POST".equals(method) && "/profile-photo".equals(sub)) {
                String pid = queryParam(query, "id");
                byte[] body = readBody(in, contentLen);
                Profiles.Profile prof = Profiles.Model.find(Profiles.list(app), pid);
                if (prof != null && prof.id.equals(pid) && AvatarArt.savePhoto(app, pid, body)) {
                    Profiles.update(app, pid, null, null, "photo");
                    emit(Tr.s(R.string.ps_photo_updated, prof.name));
                    sendJson(out, 200, "{\"ok\":true}");
                } else {
                    sendJson(out, 400, error(Tr.s(R.string.ps_err_photo_unreadable)));
                }
            } else if ("POST".equals(method) && "/profile-photo-clear".equals(sub)) {
                String pid = queryParam(query, "id");
                Profiles.Profile prof = Profiles.Model.find(Profiles.list(app), pid);
                if (prof != null && prof.id.equals(pid)) {
                    AvatarArt.clearPhoto(app, pid);
                    Profiles.update(app, pid, null, null, "");
                    emit(Tr.s(R.string.ps_photo_removed_tv, prof.name));
                    sendJson(out, 200, "{\"ok\":true}");
                } else {
                    sendJson(out, 400, error(Tr.s(R.string.ps_err_profile)));
                }
            } else if ("POST".equals(method) && "/profile-rename".equals(sub)) {
                String pid = queryParam(query, "id");
                byte[] body = readBody(in, contentLen);
                String newName = "";
                try {
                    newName = new JSONObject(new String(body, StandardCharsets.UTF_8)).optString("name", "").trim();
                } catch (Throwable ignored) {}
                Profiles.Profile prof = Profiles.Model.find(Profiles.list(app), pid);
                if (prof != null && prof.id.equals(pid) && !newName.isEmpty()) {
                    String clean = Profiles.Model.sanitizeName(newName);
                    Profiles.update(app, pid, clean, null, null);
                    emit(Tr.s(R.string.ps_renamed_tv, clean));
                    sendJson(out, 200, "{\"ok\":true,\"name\":" + JSONObject.quote(clean) + "}");
                } else {
                    sendJson(out, 400, error(Tr.s(R.string.ps_err_name)));
                }
            } else if ("GET".equals(method) && "/backup".equals(sub)) {
                boolean incSecrets = "1".equals(queryParam(query, "secrets"));
                try {
                    sendBackup(out, Backup.exportJson(app, incSecrets));
                    emit(Tr.s(R.string.ps_backup_exported));
                } catch (Throwable t) {
                    sendJson(out, 500, error(Tr.s(R.string.ps_err_backup)));
                }
            } else if ("POST".equals(method) && "/backup".equals(sub)) {
                // With secrets sealed by a passphrase (1.6.0): it comes in the body, never in the link, and isn't kept.
                byte[] body = readBody(in, contentLen);
                char[] pass = null;
                try {
                    JSONObject o = new JSONObject(new String(body, StandardCharsets.UTF_8));
                    pass = o.optString("passphrase", "").toCharArray();
                    if (!Backup.Seal.acceptable(pass)) {
                        sendJson(out, 400, error(Tr.s(R.string.ps_err_pass_len)));
                    } else {
                        sendBackup(out, Backup.exportJson(app, true, pass));
                        emit(Tr.s(R.string.ps_backup_exported_locked));
                    }
                } catch (Throwable t) {
                    sendJson(out, 500, error(Tr.s(R.string.ps_err_backup)));
                } finally {
                    if (pass != null) Arrays.fill(pass, '\0');
                }
            } else if ("POST".equals(method) && "/restore".equals(sub)) {
                byte[] body = readBody(in, contentLen);
                char[] pass = null;
                try {
                    String raw = new String(body, StandardCharsets.UTF_8);
                    // A sealed backup comes wrapped with its passphrase: {"vesperRestore":1,"passphrase":…,"backup":…}
                    if (Restore.isWrapped(raw)) {
                        JSONObject w = new JSONObject(raw);
                        pass = w.optString("passphrase", "").toCharArray();
                        raw = w.optString("backup", "");
                    }
                    String summary = Backup.restoreJson(app, raw, pass);
                    emit(summary);
                    sendJson(out, 200, "{\"ok\":true,\"note\":" + JSONObject.quote(Tr.s(R.string.ps_restored_note, summary)) + "}");
                } catch (Backup.Seal.NeedsPassphrase | Backup.Seal.WrongPassphrase t) {
                    sendJson(out, 400, "{\"error\":" + JSONObject.quote(t.getMessage()) + ",\"passphrase\":true}");
                } catch (Throwable t) {
                    String msg = t.getMessage();
                    if (msg == null || msg.trim().isEmpty()) msg = Tr.s(R.string.ps_err_backup_invalid);
                    sendJson(out, 400, "{\"error\":" + JSONObject.quote(msg) + "}");
                } finally {
                    if (pass != null) Arrays.fill(pass, '\0');
                }
            } else {
                sendText(out, 404, "text/plain", "Not found");
            }
        } catch (Throwable ignored) {
        } finally {
            synchronized (activeSockets) { activeSockets.remove(s); }
        }
    }

    /** Parses the HTTP request line and headers (Content-Length), rejecting oversize bodies or TLS ClientHello bytes. */
    static Head readHead(InputStream in) throws Exception {
        // a phone sends its head at once: 10 s for all of it, the first line included and counted byte by byte, so a
        // trickle (one byte now and then, or endless lines) can't hold a worker (sweep, 21 Dec; Codex's fifth recheck)
        return readHead(in, System.nanoTime() + HEAD_TOTAL_NS);
    }

    static final long HEAD_TOTAL_NS = 10_000_000_000L;

    /** {@link #readHead(InputStream)}, given until when ({@link System#nanoTime}); past it, a SocketTimeoutException. */
    static Head readHead(InputStream in, long untilNs) throws Exception {
        String reqLine = readLine(in, untilNs);
        if (reqLine == null || reqLine.isEmpty()) return null;
        // Fast-fail if the client accidentally sent a TLS ClientHello (e.g. https:// typed manually).
        char first = reqLine.charAt(0);
        if (first < 0x20 || first > 0x7E) return null;
        String[] parts = reqLine.split(" ");
        if (parts.length < 2) return null;
        String method = parts[0];
        String target = parts[1];

        int contentLen = 0;
        boolean tooLarge = false;
        String line;
        int count = 0; // a phone sends about a dozen
        while ((line = readLine(in, untilNs)) != null && !line.isEmpty()) {
            if (++count > 100) return null;
            int colon = line.indexOf(':');
            if (colon > 0 && "content-length".equalsIgnoreCase(line.substring(0, colon).trim())) {
                try {
                    long parsed = Long.parseLong(line.substring(colon + 1).trim());
                    if (parsed < 0 || parsed > (isRestore(target) ? MAX_RESTORE_BODY : MAX_BODY)) tooLarge = true;
                    else contentLen = (int) parsed;
                } catch (Throwable ignored) {}
            }
        }
        return new Head(method, target, contentLen, tooLarge);
    }

    /** The restore request's body, as plain Java for the host checks. */
    static final class Restore {
        private Restore() {}

        /** The phone page wraps a sealed backup with its passphrase; a backup file itself starts otherwise. */
        static boolean isWrapped(String body) {
            return body != null && body.startsWith("{\"vesperRestore\":1,");
        }
    }

    /** A backup file to the phone, as a download. */
    private static void sendBackup(OutputStream out, String json) throws Exception {
        byte[] data = json.getBytes(StandardCharsets.UTF_8);
        String hdr = "HTTP/1.1 200 OK\r\n"
                + "Content-Type: application/json; charset=utf-8\r\n"
                + "Content-Disposition: attachment; filename=\"vesper-backup.json\"\r\n"
                + "Content-Length: " + data.length + "\r\n"
                + "Cache-Control: no-store\r\n"
                + "Connection: close\r\n\r\n";
        out.write(hdr.getBytes(StandardCharsets.US_ASCII));
        out.write(data);
        out.flush();
    }

    /** "/<token>/restore", with or without a query. */
    static boolean isRestore(String target) {
        if (target == null) return false;
        int q = target.indexOf('?');
        return (q >= 0 ? target.substring(0, q) : target).endsWith("/restore");
    }

    private static void closeQuietly(Socket s) {
        if (s != null) try { s.close(); } catch (Throwable ignored) {}
    }

    static String expiredPage() {
        return "<!doctype html><html><head><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'>"
                + "<title>" + escHtml(Tr.s(R.string.ps_page_title)) + "</title><style>"
                + "body{margin:0;background:#0b0f18;color:#f3f5fa;font-family:-apple-system,BlinkMacSystemFont,sans-serif;padding:40px 20px;text-align:center}"
                + ".card{max-width:420px;margin:0 auto;background:rgba(255,255,255,.05);border:1px solid rgba(255,255,255,.12);border-radius:16px;padding:24px}"
                + "h1{font-size:20px;margin:0 0 10px;color:#ffb36b}p{font-size:14px;color:#c9d1e0;line-height:1.5;margin:0}"
                + "</style></head><body><div class=card><h1>" + html(Tr.s(R.string.ps_expired_title)) + "</h1>"
                + "<p>" + html(Tr.s(R.string.ps_expired_text, MARK1), bold(path(R.string.search_rail_page, R.string.page_backup, R.string.set_backup_phone)))
                + "</p></div></body></html>";
    }

    /** Strips whitespace/newlines accidentally copied or typed inside a TMDB key/token. */
    static String cleanTmdbKey(String raw) {
        return raw == null ? "" : raw.replaceAll("\\s+", "");
    }

    /**
     * Normalizes a Live TV add-on URL: blank stays blank, auto-prepends https:// when scheme is omitted,
     * strips trailing slashes and /manifest.json, and returns null if the URL uses an unsupported scheme or contains spaces.
     */
    static String normalizeLiveTvUrl(String raw) {
        if (raw == null) return "";
        String v = raw.trim().replaceAll("/+$", "");
        if (v.toLowerCase(Locale.ROOT).endsWith("/manifest.json")) {
            v = v.substring(0, v.length() - "/manifest.json".length()).replaceAll("/+$", "");
        }
        if (v.isEmpty()) return "";
        if (v.matches(".*\\s+.*")) return null;
        if (v.startsWith("https://")) return v.length() > 8 ? v : null;
        if (v.startsWith("http://")) return null;
        if (v.contains("://")) return null;
        if (!v.contains(".")) return null;
        return "https://" + v;
    }

    private void handleHomeButton(Socket sock, OutputStream out, String jsonText) throws Exception {
        String code = HomeUnlock.digits(new JSONObject(jsonText).optString("digits", ""));
        if (code == null || !HomeUnlock.offered(app)) {
            sendJson(out, 409, error(code == null ? Tr.s(R.string.ps_home_digits) : Tr.s(R.string.ps_failed)));
            return;
        }
        homeStarted = true;
        // Once it works Vesper's Home comes up, and that closes this page: the phone still gets its answer (Chromecast, 17 Dec).
        synchronized (activeSockets) { activeSockets.remove(sock); }
        int r = HomeUnlock.run(app, code);
        if (r == HomeUnlock.DONE) {
            String on = HomeUnlock.leftOn(app);
            sendJson(out, 200, "{\"ok\":true,\"note\":" + JSONObject.quote(on) + "}");
            emit(Tr.s(R.string.ps_home_done_tv));
        } else if (r == HomeUnlock.FAILED) {
            sendJson(out, 409, error((Tr.s(R.string.ps_home_failed) + " " + HomeUnlock.leftOn(app)).trim()));
        } else {
            sendJson(out, 409, error(r == HomeUnlock.NO_SCREEN ? Tr.s(R.string.ps_home_none) : Tr.s(R.string.ps_home_wrong)));
        }
    }

    /** The Home button's steps were started from this page, so Wireless debugging can be on because of them. */
    private volatile boolean homeStarted;

    /** What the TV says when the page closes: that those steps left Wireless debugging on, else "". */
    String leftOn() { return homeStarted ? HomeUnlock.leftOn(app) : ""; }

    private void handleConfig(OutputStream out, String jsonText) throws Exception {
        JSONObject o = new JSONObject(jsonText);
        SharedPreferences prefs = U.prefs(app);
        SharedPreferences.Editor ed = prefs.edit();
        List<String> updated = new ArrayList<>();
        List<String> cleared = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        List<String> notes = new ArrayList<>();
        boolean tmdbSaved = false, playlistSaved = false, playlistFailed = false, guideSaved = false;

        if (o.has("tmdb")) {
            String v = cleanTmdbKey(o.optString("tmdb", ""));
            if (!v.isEmpty()) {
                String fmtErr = validateTmdbKeyFormat(v);
                if (fmtErr != null) {
                    errors.add(fmtErr);
                } else {
                    int code = verifyTmdbKeyOnline(v);
                    if (code == 401 || code == 403) {
                        errors.add(Tr.s(R.string.ps_tmdb_rejected));
                    } else {
                        ed.putString("tmdb_key", v);
                        tmdbSaved = true;
                        updated.add(code == 200 ? Tr.s(R.string.ps_f_tmdb_verified) : code == 0 ? Tr.s(R.string.ps_f_tmdb_unchecked)
                                : Tr.s(R.string.ps_f_tmdb));
                    }
                }
            }
        }
        if (o.has("livetv")) {
            String raw = o.optString("livetv", "");
            String norm = normalizeLiveTvUrl(raw);
            if (norm == null) {
                errors.add(Tr.s(R.string.ps_err_livetv_url));
            } else {
                String prev = prefs.getString(GuideActivity.P_SRC, "");
                if (!norm.equals(prev)) {
                    ed.putString(GuideActivity.P_SRC, norm);
                    if (norm.isEmpty()) cleared.add(Tr.s(R.string.ps_f_livetv));
                    else updated.add(Tr.s(R.string.ps_f_livetv));
                }
            }
        }
        // Your own playlist. Blank keeps the saved one (it's never sent back to the page); remove it on the TV.
        if (o.has("playlist")) {
            String raw = o.optString("playlist", "").trim();
            if (!raw.isEmpty()) {
                String norm = PlaylistParser.normalizeUrl(raw);
                if (norm == null || norm.isEmpty()) {
                    errors.add(Tr.s(R.string.ps_err_pl_url));
                    playlistFailed = true;
                } else {
                    try {
                        int n = Playlist.save(app, norm);
                        updated.add(Tr.n(R.plurals.ps_f_playlist_n, n));
                        playlistSaved = true;
                    } catch (Playlist.Failure f) {
                        // never contains the link
                        if (f.temporary) {
                            Playlist.saveUnchecked(app, norm);
                            updated.add(Tr.s(R.string.ps_f_playlist));
                            playlistSaved = true;
                            notes.add(Tr.s(R.string.ps_pl_later, Tr.lowerFirst(f.getMessage())));
                        } else {
                            errors.add(Tr.s(R.string.ps_pl_failed, Tr.lowerFirst(f.getMessage())));
                            playlistFailed = true;
                        }
                    }
                }
            }
        }
        // "Use the playlist's own guide": drops just the separate guide link
        if (o.optBoolean("xmltv_clear", false) && !Playlist.guideUrl(app).isEmpty()) {
            Playlist.setGuideUrl(app, "");
            cleared.add(Tr.s(R.string.ps_f_guide));
        }
        if (o.has("xmltv")) {
            String raw = o.optString("xmltv", "").trim();
            if (!raw.isEmpty()) {
                String norm = PlaylistParser.normalizeUrl(raw);
                if (norm == null || norm.isEmpty()) {
                    errors.add(Tr.s(R.string.ps_err_guide_url));
                } else if (playlistFailed) {
                    // it goes with the new playlist, not with the one that's still saved
                    errors.add(Tr.s(R.string.ps_err_guide_with));
                } else if (!Playlist.configured(app) && !playlistSaved) {
                    errors.add(Tr.s(R.string.ps_err_guide_first));
                } else {
                    if (!norm.equals(Playlist.guideUrl(app))) Playlist.setGuideUrl(app, norm);
                    updated.add(Tr.s(R.string.ps_f_guide));
                    guideSaved = true;
                }
            }
        }
        // A Stremio add-on (its own button on the page). Its manifest is read first: only an add-on Vesper can use is
        // saved. Like a playlist link, the link is never sent back to the page.
        if (o.has("addon")) {
            String raw = o.optString("addon", "").trim();
            if (!raw.isEmpty()) {
                try {
                    Addons.Addon a = Addons.add(app, raw);
                    Stremio.Manifest m = Addons.manifest(app, a);
                    String use = m == null ? "" : Addons.uses(m);
                    updated.add(use.isEmpty() ? Tr.s(R.string.ps_f_addon, a.name) : Tr.s(R.string.ps_f_addon_use, a.name, use));
                    // the lists are picked on the TV, in another place than where add-ons are: say where
                    if (Addons.homeCount(m) > 0) {
                        notes.add(Tr.s(R.string.ps_addon_lists_note, path(R.string.search_rail_page, R.string.page_spotlight, R.string.set_spotlight_shelf_lists)));
                    }
                } catch (Stremio.Failure f) {
                    errors.add(Tr.s(R.string.ps_addon_failed, f.getMessage())); // never contains the link
                }
            }
        }
        if (o.has("nextdns_id")) {
            String v = o.optString("nextdns_id", "").trim().toLowerCase(Locale.ROOT);
            if (v.isEmpty() || U.isValidNextDnsId(v)) {
                String prev = prefs.getString("nextdns_id", "");
                if (!v.equals(prev)) {
                    ed.putString("nextdns_id", v);
                    if (v.isEmpty()) cleared.add(Tr.s(R.string.ps_f_nextdns));
                    else updated.add(Tr.s(R.string.ps_f_nextdns));
                }
            } else {
                errors.add(Tr.s(R.string.ps_err_nextdns));
            }
        }
        Weather.GeoMatch weatherPick = null;
        boolean clearWeatherCity = false;
        if (o.has("weather_city")) {
            String v = o.optString("weather_city", "").trim();
            boolean wasManual = prefs.getBoolean("wx_manual", false);
            String prevCity = prefs.getString("wx_city", "");
            if (v.isEmpty()) {
                if (wasManual) clearWeatherCity = true;
            } else if (!wasManual || !v.equalsIgnoreCase(prevCity)) {
                try {
                    List<Weather.GeoMatch> matches = Weather.searchCity(v);
                    if (matches.isEmpty()) {
                        errors.add(Tr.s(R.string.ps_err_city, v));
                    } else {
                        weatherPick = matches.get(0);
                    }
                } catch (Throwable offline) {
                    errors.add(Tr.s(R.string.ps_err_city_offline));
                }
            }
        }

        // Save all valid fields even if another field had an error.
        ed.apply();
        if (weatherPick != null) {
            Weather.saveManualCity(prefs, weatherPick);
            updated.add(Tr.s(R.string.ps_f_weather, weatherPick.label()));
        } else if (clearWeatherCity) {
            Weather.clearManualCity(prefs);
            updated.add(Tr.s(R.string.ps_f_weather_auto));
        }

        String summary = formatChangeSummary(updated, cleared);
        if (!summary.isEmpty()) emit(summary);
        int changeCount = updated.size() + cleared.size();

        String plNotes = TextUtils.join(" ", notes);
        if (!errors.isEmpty() && changeCount == 0) {
            JSONObject resp = playlistState(new JSONObject()
                    .put("ok", false)
                    .put("saved", 0)
                    .put("tmdb_saved", tmdbSaved)
                    .put("pl_saved", playlistSaved)
                    .put("xmltv_saved", guideSaved)
                    .put("error", TextUtils.join(" ", errors)));
            sendJson(out, 400, resp.toString());
            return;
        }

        JSONObject resp = playlistState(new JSONObject()
                .put("ok", true)
                .put("saved", changeCount)
                .put("tmdb_saved", tmdbSaved)
                .put("pl_saved", playlistSaved)
                .put("xmltv_saved", guideSaved));
        if (!errors.isEmpty()) {
            // some fields saved, some not: one calm note instead of a red error that hides what did save
            resp.put("partial", true);
            resp.put("warn", Tr.s(R.string.sentence, summary) + " " + TextUtils.join(" ", errors)
                    + (plNotes.isEmpty() ? "" : " " + plNotes));
        } else if (!summary.isEmpty()) {
            resp.put("note", Tr.s(R.string.sentence, summary) + (plNotes.isEmpty() ? "" : " " + plNotes)
                    + " " + Tr.s(R.string.ps_done_or_icons));
        } else {
            resp.put("note", Tr.s(R.string.ps_no_changes));
        }
        sendJson(out, 200, resp.toString());
    }

    /**
     * What the page shows about the playlist after a save (whether one and a guide link are set, and its size) and
     * the add-ons on the TV (names and what they're used for; never their links).
     */
    private JSONObject playlistState(JSONObject o) throws org.json.JSONException {
        JSONArray addons = new JSONArray();
        for (Addons.Addon a : Addons.list(app)) {
            Stremio.Manifest m = Addons.manifest(app, a);
            addons.put(new JSONObject().put("n", a.name).put("u", m == null ? "" : Addons.uses(m)));
        }
        return o.put("pl_set", Playlist.configured(app))
                .put("pl_label", Playlist.label(app))
                .put("xmltv_set", !Playlist.guideUrl(app).isEmpty())
                .put("addons", addons);
    }

    /** The add-ons on the TV for the page (names only), escaped. */
    private String addonListHtml() {
        StringBuilder sb = new StringBuilder();
        for (Addons.Addon a : Addons.list(app)) {
            Stremio.Manifest m = Addons.manifest(app, a);
            String use = m == null ? "" : Addons.uses(m);
            sb.append("<div class=aoi>\u2713 ").append(escHtml(a.name));
            if (!use.isEmpty()) sb.append(" \u00b7 ").append(escHtml(use));
            sb.append("</div>");
        }
        return sb.length() == 0 ? escHtml(Tr.s(R.string.ps_no_addons)) : sb.toString();
    }

    /** "Saved TMDB key, Guide link; cleared NextDNS ID": what a save changed, or "" for nothing. */
    static String formatChangeSummary(List<String> saved, List<String> cleared) {
        boolean any = saved != null && !saved.isEmpty(), gone = cleared != null && !cleared.isEmpty();
        if (any && gone) return Tr.s(R.string.ps_saved_cleared, String.join(", ", saved), String.join(", ", cleared));
        if (any) return Tr.s(R.string.ps_saved_what, String.join(", ", saved));
        if (gone) return Tr.s(R.string.ps_cleared_what, String.join(", ", cleared));
        return "";
    }

    /** Accepts both TMDB's short 32-char v3 API Key and its long JWT v4 Read Access Token. */
    static String validateTmdbKeyFormat(String key) {
        if (key == null) return Tr.s(R.string.ps_tmdb_empty);
        String k = key.trim();
        if (k.startsWith("eyJ")) {
            if (k.length() >= 60 && k.matches("[a-zA-Z0-9_.-]+") && k.indexOf('.') > 0) return null;
            return Tr.s(R.string.ps_tmdb_token_short);
        }
        if (k.length() >= 16 && k.length() <= 64 && k.matches("[a-zA-Z0-9]+")) return null;
        return Tr.s(R.string.ps_tmdb_bad);
    }

    /** Returns HTTP status (200 = valid, 401/403 = rejected), or 0 if offline/timeout. */
    static int verifyTmdbKeyOnline(String key) {
        HttpURLConnection conn = null;
        try {
            boolean bearer = key.startsWith("eyJ");
            URL u = new URL(bearer ? "https://api.themoviedb.org/3/configuration"
                    : "https://api.themoviedb.org/3/configuration?api_key=" + URLEncoder.encode(key, "UTF-8"));
            conn = (HttpURLConnection) u.openConnection();
            conn.setConnectTimeout(4000);
            conn.setReadTimeout(4000);
            conn.setRequestMethod("GET");
            if (bearer) conn.setRequestProperty("Authorization", "Bearer " + key);
            return conn.getResponseCode();
        } catch (Throwable offline) {
            return 0;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private String buildAppsJson() {
        List<Apps.App> all = Apps.load(app);
        List<String> dock = Apps.dockPkgs(app, all);
        Set<String> dockSet = new HashSet<>(dock);
        Map<String, Apps.App> byPkg = new HashMap<>();
        for (Apps.App a : all) byPkg.put(a.pkg, a);

        List<Apps.App> ordered = new ArrayList<>();
        for (String p : dock) {
            Apps.App a = byPkg.get(p);
            if (a != null) ordered.add(a);
        }
        for (Apps.App a : all) if (!dockSet.contains(a.pkg)) ordered.add(a);

        JSONArray arr = new JSONArray();
        // Built-in Vesper dock/header buttons first so monochrome icon setups can theme them too
        String[][] tiles = {
                {Apps.ICON_LIVETV, Tr.s(R.string.hm_live_tv)},
                {Apps.ICON_ALLAPPS, Tr.s(R.string.hm_all_apps)},
                {Apps.ICON_SETTINGS, Tr.s(R.string.search_rail_page)}
        };
        for (String[] t : tiles) {
            try {
                JSONObject obj = new JSONObject();
                obj.put("pkg", t[0]);
                obj.put("label", t[1]);
                obj.put("badge", "Vesper");
                obj.put("custom", Apps.hasCustomIcon(app, t[0]));
                arr.put(obj);
            } catch (Throwable ignored) {}
        }
        for (Apps.App a : ordered) {
            try {
                JSONObject obj = new JSONObject();
                obj.put("pkg", a.pkg);
                obj.put("label", a.label);
                if (dockSet.contains(a.pkg)) obj.put("badge", Tr.s(R.string.ps_badge_dock));
                obj.put("custom", Apps.hasCustomIcon(app, a.pkg));
                arr.put(obj);
            } catch (Throwable ignored) {}
        }
        return arr.toString();
    }

    private String appLabel(String pkg) {
        if (Apps.ICON_LIVETV.equals(pkg)) return Tr.s(R.string.hm_live_tv);
        if (Apps.ICON_ALLAPPS.equals(pkg)) return Tr.s(R.string.hm_all_apps);
        if (Apps.ICON_SETTINGS.equals(pkg)) return Tr.s(R.string.search_rail_page);
        try {
            CharSequence l = app.getPackageManager().getApplicationLabel(app.getPackageManager().getApplicationInfo(pkg, 0));
            if (l != null && l.length() > 0) return l.toString();
        } catch (Throwable ignored) {}
        return pkg;
    }

    /** An error answer for the page: {"error": its text}. */
    private static String error(String msg) {
        return "{\"error\":" + JSONObject.quote(msg) + "}";
    }

    private void emit(final String msg) {
        if (listener != null) U.MAIN.post(() -> listener.onEvent(msg));
    }

    private void emitStatus(final String status) {
        if (listener != null) U.MAIN.post(() -> listener.onStatus(status));
    }

    static String maskSecret(String s) {
        if (s == null || s.trim().isEmpty()) return "";
        String t = s.trim();
        if (t.length() <= 4) return "••••";
        return Tr.s(R.string.ps_saved_secret, t.substring(t.length() - 4));
    }

    static String queryParam(String query, String key) {
        if (query == null || query.isEmpty()) return "";
        for (String pair : query.split("&")) {
            int eq = pair.indexOf('=');
            if (eq <= 0) continue;
            if (key.equals(pair.substring(0, eq))) {
                try { return URLDecoder.decode(pair.substring(eq + 1), "UTF-8"); } catch (Throwable e) { return pair.substring(eq + 1); }
            }
        }
        return "";
    }

    static String escHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }

    /**
     * The Home button's steps ({@link HomeUnlock}). The names are rows of the TV's own settings; {@code developer}: the
     * row to switch on first, null where developer options are on already.
     */
    static String homeCard(String wireless, String enabled, String pair, String developer, boolean wifi) {
        return "<div class=card id=homecard><h2>" + html(Tr.s(R.string.ps_home_title)) + "</h2>"
                + "<p class=sub style='margin-bottom:10px'>" + html(Tr.s(R.string.ps_home_intro)) + "</p>"
                + (wifi ? "" : "<div class='msg warn' style='margin:0 0 10px'>" + html(Tr.s(R.string.ps_home_wifi, MARK1), bold(wireless)) + "</div>")
                + "<ol class=steps style='font-size:14px'>"
                + "<li>" + html(Tr.s(R.string.ps_home_step1))
                + (developer == null ? "" : " " + html(Tr.s(R.string.ps_home_step1_dev, MARK1), bold(developer)))
                + "<div style='margin:8px 0 10px'><button type=button class=ghost onclick='homeOpen()'>" + html(Tr.s(R.string.ps_home_open))
                + "</button></div></li>"
                + "<li>" + html(Tr.s(R.string.ps_home_step2, MARK1, MARK2), bold(wireless), bold(enabled)) + "</li>"
                + "<li>" + html(Tr.s(R.string.ps_home_step3, MARK1), bold(pair)) + "</li>"
                + "<li>" + html(Tr.s(R.string.ps_home_step4)) + "</li></ol>"
                + "<input id=homedigits type=text inputmode=numeric maxlength=7 autocomplete=off placeholder='123456' "
                + "style='font-size:22px;letter-spacing:.2em;margin:8px 0 12px'>"
                + "<button id=homebtn type=button onclick='homeGo()'>" + html(Tr.s(R.string.ps_home_go)) + "</button>"
                + "<div id=homemsg class=msg></div></div>";
    }

    private String buildPage() {
        SharedPreferences p = U.prefs(app);
        String tmdbHint = maskSecret(p.getString("tmdb_key", ""));
        String liveTv = escHtml(p.getString(GuideActivity.P_SRC, ""));
        String nextId = escHtml(p.getString("nextdns_id", ""));
        String weatherCity = p.getBoolean("wx_manual", false) ? escHtml(p.getString("wx_city", "")) : "";
        // Playlist and guide links often hold a login: never put them back into the page, only say they're saved.
        boolean plSet = Playlist.configured(app), guideSet = !Playlist.guideUrl(app).isEmpty();
        return page(token, tmdbHint, liveTv, nextId, weatherCity, plSet, guideSet, Playlist.label(app), addonListHtml(), HomeUnlock.card(app),
                Folders.state(Folders.load(app)));
    }

    static final String TMDB_KEYS = "https://www.themoviedb.org/settings/api";
    static final String LIVE_TV_GUIDE = "https://github.com/KC900/vesper-home/blob/main/docs/features.md#live-tv-optional";

    /**
     * The setup page (1.7.0: in the language of Vesper's texts). Every text is made safe for HTML, or for the script in
     * T; links and bold names go in where a text has a placeholder for them, so no translation carries markup.
     * {@code liveTv}, {@code nextId} and {@code weatherCity} come escaped; {@code addonsHtml} and {@code homeCard} are
     * markup; {@code collections} is plain text ("" without any). Plain Java, so the checks build it.
     */
    static String page(String token, String tmdbHint, String liveTv, String nextId, String weatherCity, boolean plSet,
            boolean guideSet, String plLabel, String addonsHtml, String homeCard, String collections) {
        String plHint = plSet ? Tr.s(R.string.ps_replace) : Tr.s(R.string.ps_pl_example);
        String guideHint = guideSet ? Tr.s(R.string.ps_replace) : plSet ? Tr.s(R.string.ps_guide_example) : Tr.s(R.string.ps_guide_first);
        boolean advOpen = !liveTv.isEmpty() || !nextId.isEmpty() || plSet;
        String base = "/" + token;
        String getKey = link(TMDB_KEYS, Tr.s(R.string.ps_get_key));
        String saved = "\u2713 " + Tr.s(R.string.ps_saved);
        return "<!doctype html><html><head><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'>"
                + "<title>" + escHtml(Tr.s(R.string.ps_page_title)) + "</title><style>"
                + "body{margin:0;background:#0b0f18;color:#f3f5fa;font-family:-apple-system,BlinkMacSystemFont,sans-serif;padding:20px 16px 48px}"
                + ".wrap{max-width:520px;margin:0 auto}"
                + "h1{font-size:22px;margin:0 0 4px}p.sub{color:#9ca5b8;font-size:14px;margin:0 0 20px}"
                + ".card{background:rgba(255,255,255,.05);border:1px solid rgba(255,255,255,.12);border-radius:16px;padding:16px;margin-bottom:16px}"
                + "h2{font-size:13px;letter-spacing:.1em;text-transform:uppercase;color:#ffb36b;margin:0 0 12px}"
                + "label{display:block;font-size:13px;color:#c9d1e0;margin:12px 0 4px}"
                + ".hint{font-size:12px;color:#8e98ad;margin:4px 0 0;line-height:1.45}"
                + "input[type=text],input[type=password]{width:100%;box-sizing:border-box;padding:11px 12px;border-radius:10px;border:1px solid rgba(255,255,255,.18);background:#121826;color:#fff;font-size:15px}"
                + "a{color:#ffb36b;text-decoration:none}"
                + "details{margin-top:10px;border-radius:10px;background:rgba(255,255,255,.03);border:1px solid rgba(255,255,255,.08);padding:8px 12px}"
                + "summary{font-size:12.5px;color:#c9d1e0;cursor:pointer;font-weight:600;list-style:none}"
                + "summary::-webkit-details-marker{display:none}"
                + "summary::before{content:'\u25b8 ';color:#ffb36b}details[open]>summary::before{content:'\u25be '}"
                + "ol.steps{margin:8px 0 2px;padding-left:18px;font-size:12.5px;color:#b4bdd0;line-height:1.55}"
                + "ol.steps li{margin-bottom:3px}"
                + "button,.filebtn{background:#ffb36b;color:#111520;border:0;border-radius:10px;padding:11px 16px;font-weight:700;font-size:14px;cursor:pointer}"
                + ".ghost{background:rgba(255,255,255,.1);color:#eef2fa;font-weight:600;padding:7px 11px;font-size:12px}"
                + ".msg{margin-top:10px;font-size:13px;color:#8be29b;min-height:18px;line-height:1.4}.err{color:#ff8686}"
                + ".msg.warn{color:#ffcf8a;background:rgba(255,179,107,.10);border:1px solid rgba(255,179,107,.28);border-radius:10px;padding:10px 12px}"
                + ".ok{display:inline-block;font-size:11px;font-weight:700;padding:2px 7px;border-radius:6px;background:rgba(139,226,155,.16);color:#8be29b;margin-left:8px;vertical-align:1px}"
                + "input:disabled{opacity:.5;border-style:dashed}"
                + ".rmsg{font-size:12px;color:#8be29b;margin-top:2px;line-height:1.35}.rmsg.err{color:#ff8686}"
                + ".app{display:flex;align-items:center;gap:12px;padding:9px 0;border-top:1px solid rgba(255,255,255,.08)}"
                + ".app:first-child{border-top:0}.app img{width:42px;height:42px;border-radius:10px;background:#161c2a;object-fit:contain}"
                + ".meta{flex:1;min-width:0}.name{font-size:14px;font-weight:600;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}"
                + ".badge{display:inline-block;font-size:10px;padding:2px 6px;border-radius:6px;background:rgba(255,179,107,.2);color:#ffb36b;margin-left:6px;vertical-align:middle}"
                + ".acts{display:flex;gap:6px;align-items:center}"
                // a label: a file field inside a button isn't allowed, and a browser may not open it
                + ".filebtn{position:relative;overflow:hidden;display:inline-block;margin:0;line-height:normal}.filebtn:focus-within{outline:2px solid #fff}"
                + ".filebtn input{position:absolute;inset:0;opacity:0;cursor:pointer}"
                + ".aoi{font-size:13px;color:#c9d1e0;padding:3px 0}"
                + ".wpgrid{display:grid;grid-template-columns:repeat(2,1fr);gap:8px;margin:4px 0 12px}"
                + ".wp{position:relative}.wp img{width:100%;aspect-ratio:16/9;object-fit:cover;border-radius:8px;display:block;background:#1a2030}"
                + ".wp button{position:absolute;right:6px;top:6px}"
                + "</style></head><body><div class=wrap>"
                + "<h1>Vesper Home</h1><p class=sub>" + html(Tr.s(R.string.ps_sub)) + "</p>"
                + (tmdbHint.isEmpty() ? "" : homeCard) // a new TV: the TMDB key first
                + "<div class=card><h2>" + html(Tr.s(R.string.ps_card_setup)) + "</h2>"
                + "<label style='margin-top:0'>" + html(Tr.s(R.string.ps_tmdb_label)) + " \u00b7 " + getKey + "</label>"
                + "<input id=tmdb type=text autocomplete=off autocapitalize=none autocorrect=off spellcheck=false placeholder='"
                + html(tmdbHint.isEmpty() ? Tr.s(R.string.ps_tmdb_paste) : Tr.s(R.string.ps_tmdb_replace, tmdbHint)) + "'>"
                + "<details><summary>" + html(Tr.s(R.string.ps_key_how)) + "</summary>"
                + "<ol class=steps>"
                + "<li>" + html(Tr.s(R.string.ps_key_step1, MARK1), getKey) + "</li>"
                + "<li>" + html(Tr.s(R.string.ps_key_step2, MARK1), bold("Settings \u2192 API \u2192 Create \u2192 Developer")) + "</li>"
                + "<li>" + html(Tr.s(R.string.ps_key_step3)) + "</li>"
                + "<li>" + html(Tr.s(R.string.ps_key_step4, MARK1), bold("API Key")) + "</li>"
                + "</ol></details>"
                + "<label>" + html(Tr.s(R.string.ps_city_label)) + "</label>"
                + "<input id=wcity type=text autocomplete=off autocorrect=off spellcheck=false value='" + weatherCity + "' placeholder='"
                + html(Tr.s(R.string.ps_city_example)) + "'>"
                + "<details" + (advOpen ? " open" : "") + " style='margin-top:14px'><summary>" + html(Tr.s(R.string.ps_advanced)) + "</summary>"
                + "<label>" + html(Tr.s(R.string.ps_livetv_label)) + "</label>"
                + "<input id=livetv type=text autocomplete=off autocapitalize=none autocorrect=off spellcheck=false value='" + liveTv
                + "' placeholder='your-worker.workers.dev'>"
                + "<div class=hint>" + html(Tr.s(R.string.ps_livetv_hint, MARK1), link(LIVE_TV_GUIDE, Tr.s(R.string.ps_setup_guide))) + "</div>"
                + "<label>" + html(Tr.s(R.string.ps_pl_label)) + "<span id=plb class=ok" + (plSet ? "" : " style='display:none'") + ">"
                + escHtml(plSet ? saved + (plLabel.isEmpty() ? "" : " \u00b7 " + plLabel) : "") + "</span></label>"
                + "<input id=pl type=text autocomplete=off autocapitalize=none autocorrect=off spellcheck=false placeholder='" + escHtml(plHint) + "'>"
                + "<div class=hint>" + html(Tr.s(R.string.ps_pl_hint)) + "</div>"
                + "<label>" + html(Tr.s(R.string.ps_guide_label)) + "<span id=xb class=ok" + (guideSet ? "" : " style='display:none'") + ">"
                + escHtml(saved) + "</span></label>"
                + "<input id=xmltv type=text autocomplete=off autocapitalize=none autocorrect=off spellcheck=false placeholder='" + escHtml(guideHint) + "'"
                + (plSet ? "" : " disabled") + ">"
                + "<div class=hint>" + html(Tr.s(R.string.ps_guide_hint)) + "</div>"
                + "<div id=xcw style='margin-top:8px" + (guideSet ? "" : ";display:none") + "'>"
                + "<button class=ghost type=button onclick='clearGuide()'>" + html(Tr.s(R.string.ps_guide_own)) + "</button></div>"
                + "<label>" + html(Tr.s(R.string.ps_nextdns_label)) + "</label>"
                + "<input id=ndid type=text autocomplete=off autocapitalize=none autocorrect=off spellcheck=false value='" + nextId + "' placeholder='"
                + html(Tr.s(R.string.ps_nextdns_example)) + "'>"
                + "<div class=hint>" + html(Tr.s(R.string.ps_nextdns_hint, MARK1, MARK2, MARK3), link("https://my.nextdns.io", "my.nextdns.io"),
                        bold(Tr.s(R.string.set_device_dns)), bold(path(R.string.search_rail_page, R.string.page_device, R.string.fold_tv))) + "</div>"
                + "</details>"
                + "<div style='margin-top:14px'><button id=savebtn onclick='saveCfg()'>" + html(Tr.s(R.string.ps_save)) + "</button></div>"
                + "<div id=cmsg class=msg></div></div>"
                + (tmdbHint.isEmpty() ? homeCard : "")
                + "<div class=card><h2>" + html(Tr.s(R.string.set_sources_addons)) + "</h2>"
                + "<p class=sub style='margin-bottom:10px'>" + html(Tr.s(R.string.ps_addons_p1, MARK1, MARK2), bold("manifest.json"), bold("Copy link"))
                + " " + html(Tr.s(R.string.ps_addons_p2))
                + " " + html(Tr.s(R.string.ps_addons_p3, MARK1), bold(path(R.string.search_rail_page, R.string.page_spotlight, R.string.set_spotlight_shelf_lists)))
                + " " + html(Tr.s(R.string.ps_addons_p4)) + "</p>"
                + "<div id=aol class=hint style='margin:0 0 4px'>" + addonsHtml + "</div>"
                + "<label>" + html(Tr.s(R.string.ps_addon_label)) + "</label>"
                + "<input id=ao type=text autocomplete=off autocapitalize=none autocorrect=off spellcheck=false placeholder='https://\u2026/manifest.json'>"
                + "<div style='margin-top:12px'><button id=aobtn type=button onclick='addAddon()'>" + html(Tr.s(R.string.ps_addon_add)) + "</button></div>"
                + "<div class=hint>" + html(Tr.s(R.string.ps_addon_remove_hint,
                        path(R.string.search_rail_page, R.string.page_spotlight, R.string.set_sources_addons))) + "</div>"
                + "<div id=aomsg class=msg></div></div>"
                // your Nuvio collections (1.9.2, {@link Folders})
                + "<div class=card><h2>" + html(Tr.s(R.string.ps_col_title)) + "</h2>"
                + "<p class=sub style='margin-bottom:10px'>" + html(Tr.s(R.string.ps_col_intro))
                + " " + html(Tr.s(R.string.ps_col_needs, MARK1), bold(path(R.string.search_rail_page, R.string.page_layout, R.string.set_layout_dock))) + "</p>"
                + "<div id=colst class=hint style='margin:0 0 12px" + (collections.isEmpty() ? ";display:none" : "") + "'>" + escHtml(collections) + "</div>"
                + "<div style='display:flex;gap:10px;flex-wrap:wrap'>"
                + "<label class=filebtn>" + html(Tr.s(R.string.ps_col_pick))
                + "<input type=file accept='.json,application/json' onchange='if(this.files[0])cols(\"/collections\",this.files[0]);this.value=\"\"'></label>"
                + "<button id=colx type=button class=ghost" + (collections.isEmpty() ? " style='display:none'" : "") + " onclick='cols(\"/collections-remove\")'>"
                + html(Tr.s(R.string.remove)) + "</button></div>"
                + "<div id=colmsg class=msg></div></div>"
                + "<div class=card><h2>" + html(Tr.s(R.string.ps_card_wallpapers)) + "</h2>"
                + "<p class=sub style='margin-bottom:10px'>" + html(Tr.s(R.string.ps_wp_intro, Wallpapers.MAX, MARK1),
                        bold(path(R.string.search_rail_page, R.string.page_look, R.string.set_look_backdrop))) + "</p>"
                + "<div id=wps class=wpgrid></div>"
                + "<label class=filebtn>" + html(Tr.s(R.string.ps_wp_add))
                + "<input type=file accept='image/png,image/jpeg,image/webp' multiple "
                + "onchange='addWps(this.files);this.value=\"\"'></label>"
                + "<div id=wpmsg class=msg></div></div>"
                + "<div class=card><h2>" + html(Tr.s(R.string.ps_card_profiles)) + "</h2>"
                + "<p class=sub style='margin-bottom:10px'>" + html(Tr.s(R.string.ps_profiles_intro)) + "</p>"
                + "<div id=profs>" + html(Tr.s(R.string.ps_loading_profiles)) + "</div></div>"
                + "<div class=card><h2>" + html(Tr.s(R.string.ps_card_backup)) + "</h2>"
                + "<p class=sub style='margin-bottom:10px'>" + html(Tr.s(R.string.ps_backup_intro)) + "</p>"
                + "<label style='display:flex;align-items:center;gap:8px;margin:0 0 12px;color:#e5e7eb;font-size:13px'>"
                + "<input id=bksec type=checkbox style='width:auto;margin:0' onchange='secToggle()'>" + html(Tr.s(R.string.ps_backup_secrets)) + "</label>"
                // 1.6.0: a passphrase seals them in the file (Backup.Seal); it only ever travels in a request body.
                + "<div id=bkpw style='display:none;margin:0 0 12px'>"
                + "<input id=bkpw1 type=password autocomplete=new-password maxlength=256 placeholder='" + html(Tr.s(R.string.ps_pass_new))
                + "' style='margin:0 0 8px'>"
                + "<input id=bkpw2 type=password autocomplete=new-password maxlength=256 placeholder='" + html(Tr.s(R.string.ps_pass_again)) + "'>"
                + "<p class=hint>" + html(Tr.s(R.string.ps_pass_hint)) + "</p></div>"
                + "<div style='display:flex;gap:10px;flex-wrap:wrap'>"
                + "<button type=button onclick='downloadBackup()'>" + html(Tr.s(R.string.ps_backup_download)) + "</button>"
                // this.value="": after Cancel (or an error) the same file can be picked again; otherwise no onchange.
                + "<label class='ghost filebtn'>" + html(Tr.s(R.string.ps_restore_file))
                + "<input id=rstfile type=file accept='.json,application/json' onchange='restoreBackup(this.files[0]);this.value=\"\"'></label>"
                + "</div><div id=rspw style='display:none;margin-top:12px'>"
                + "<input id=rspw1 type=password autocomplete=off maxlength=256 placeholder='" + html(Tr.s(R.string.ps_pass_restore))
                + "' style='margin:0 0 8px'>"
                + "<button type=button onclick='restoreSealed()'>" + html(Tr.s(R.string.ps_unlock_restore)) + "</button></div>"
                + "<div id=bkmsg class=msg></div></div>"
                + "<div class=card><h2>" + html(Tr.s(R.string.ps_card_icons)) + "</h2>"
                + "<p class=sub style='margin-bottom:10px'>" + html(Tr.s(R.string.ps_icons_intro)) + "</p>"
                + "<div id=apps>" + html(Tr.s(R.string.ps_loading_apps)) + "</div></div>"
                + "</div><script>"
                + "const B='" + base + "';"
                + "const T=" + scriptTexts() + ";"
                + "let plSet=" + plSet + ";"
                // The rest never changes: one piece of markup (so the texts check passes over it), sharing B, T and plSet.
                + "</script><script>"
                // fills a text's %s, %d, %1$s\u2026 the way Android does
                + "function f(t){const a=arguments;let i=0;return t.replace(/%(?:(\\d)\\$)?([sd])/g,(m,n)=>String(a[n?+n:++i]));}"
                + "function aoState(d){if(!d.addons)return;aol.innerHTML='';if(!d.addons.length){aol.textContent=T.noAddons;return;}"
                + "d.addons.forEach(a=>{const r=document.createElement('div');r.className='aoi';r.textContent='\u2713 '+a.n+(a.u?' \u00b7 '+a.u:'');aol.appendChild(r);});}"
                + "async function addAddon(){const m=document.getElementById('aomsg'),btn=document.getElementById('aobtn');"
                + "if(btn.disabled)return;if(!ao.value.trim()){m.className='msg err';m.textContent=T.pasteAddon;return;}"
                + "btn.disabled=true;btn.style.opacity='.6';m.className='msg';m.textContent=T.checkingAddon;"
                + "try{const r=await fetch(B+'/config',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({addon:ao.value})});"
                + "const d=await r.json();aoState(d);if(!r.ok){m.className='msg err';m.textContent=d.error||T.failed;return;}"
                + "ao.value='';m.textContent=d.note||T.addedDone;}catch(e){m.className='msg err';m.textContent=T.noTv;}"
                + "finally{btn.disabled=false;btn.style.opacity='';}}"
                + "function plState(d){aoState(d);if(d.pl_set===undefined)return;plSet=d.pl_set;"
                + "plb.textContent=d.pl_set?'\u2713 '+T.saved+(d.pl_label?' \u00b7 '+d.pl_label:''):'';plb.style.display=d.pl_set?'':'none';"
                + "pl.placeholder=d.pl_set?T.replace:T.plExample;"
                + "xb.style.display=d.xmltv_set?'':'none';xcw.style.display=d.xmltv_set?'':'none';guideField();"
                + "if(d.xmltv_set)xmltv.placeholder=T.replace;}"
                // the guide link goes with a playlist: usable once one is saved or being pasted
                + "function guideField(){xmltv.disabled=!plSet&&!pl.value.trim();"
                + "if(xb.style.display==='none')xmltv.placeholder=xmltv.disabled?T.guideFirst:T.guideExample;}"
                + "async function clearGuide(){const m=document.getElementById('cmsg');m.className='msg';m.textContent=T.saving;"
                + "try{const r=await fetch(B+'/config',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({xmltv_clear:true})});"
                + "const d=await r.json();plState(d);if(!r.ok){m.className='msg err';m.textContent=d.error||T.failed;return;}"
                + "m.textContent=T.ownGuide;}"
                + "catch(e){m.className='msg err';m.textContent=T.noTv;}}"
                + "async function saveCfg(){"
                + "const m=document.getElementById('cmsg'),btn=document.getElementById('savebtn');"
                + "if(btn.disabled)return;btn.disabled=true;btn.style.opacity='.6';"
                + "m.className='msg';m.textContent=T.saving;"
                + "const body={tmdb:tmdb.value,weather_city:wcity.value,livetv:livetv.value,playlist:pl.value,xmltv:xmltv.value,nextdns_id:ndid.value};"
                + "if(pl.value.trim())m.textContent=T.checkingPl;"
                + "try{const r=await fetch(B+'/config',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(body)});"
                + "const d=await r.json();if(d.tmdb_saved)tmdb.value='';"
                + "if(d.pl_saved)pl.value='';if(d.xmltv_saved)xmltv.value='';plState(d);"
                + "if(!r.ok){m.className='msg err';m.textContent=d.error||T.failed;return;}"
                + "if(d.partial){m.className='msg warn';m.textContent=d.warn;return;}"
                + "m.textContent=d.note||T.savedDone;}catch(e){m.className='msg err';m.textContent=T.noTv;}"
                + "finally{btn.disabled=false;btn.style.opacity='';}}"
                // the Home button ({@link HomeUnlock})
                + "function homeSay(t,bad){const m=document.getElementById('homemsg');m.className=bad?'msg err':'msg';m.textContent=t;}"
                + "async function homeOpen(){homeSay('');try{const r=await fetch(B+'/developer-options',{method:'POST'});"
                + "if(r.ok)homeSay(T.homeLook);else homeSay((await r.json()).error||T.failed,1);}catch(e){homeSay(T.noTv,1);}}"
                + "async function homeGo(){const i=document.getElementById('homedigits'),btn=document.getElementById('homebtn');if(btn.disabled)return;"
                + "if(i.value.replace(/[^0-9]/g,'').length!==6){homeSay(T.homeDigits,1);return;}"
                + "btn.disabled=true;btn.style.opacity='.6';homeSay(T.homeBusy);"
                + "try{const r=await fetch(B+'/home-button',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({digits:i.value})});"
                + "const d=await r.json();i.value='';if(r.ok)homeSay('\u2713 '+T.homeDone+(d.note?' '+d.note:''));else homeSay(d.error||T.failed,1);}"
                + "catch(e){homeSay(T.noTv,1);}finally{btn.disabled=false;btn.style.opacity='';}}"
                // a collections file sent, or the ones here taken away
                + "async function cols(to,file){const m=document.getElementById('colmsg');m.className='msg';m.textContent=file?T.uploading:T.removing;"
                + "try{const r=await fetch(B+to,{method:'POST',body:file});const d=await r.json();"
                + "if(!r.ok){m.className='msg err';m.textContent=d.error||T.failed;return;}"
                + "colst.textContent=d.state;colst.style.display=colx.style.display=d.state?'':'none';m.textContent=d.note;}"
                + "catch(e){m.className='msg err';m.textContent=T.noTv;}}"
                + "async function loadApps(){"
                + "const box=document.getElementById('apps');try{const list=await (await fetch(B+'/apps')).json();box.innerHTML='';"
                + "list.forEach(a=>{const row=document.createElement('div');row.className='app';"
                + "const img=document.createElement('img');img.loading='lazy';img.src=B+'/icon?pkg='+encodeURIComponent(a.pkg)+'&t='+Date.now();"
                + "const meta=document.createElement('div');meta.className='meta';"
                + "const nm=document.createElement('div');nm.className='name';nm.textContent=a.label;"
                + "if(a.badge){const b=document.createElement('span');b.className='badge';b.textContent=a.badge;nm.appendChild(b);}"
                + "const rmsg=document.createElement('div');rmsg.className='rmsg';"
                + "meta.appendChild(nm);meta.appendChild(rmsg);"
                + "const acts=document.createElement('div');acts.className='acts';"
                + "const up=document.createElement('label');up.className='ghost filebtn';up.textContent=T.change;"
                + "const inp=document.createElement('input');inp.type='file';inp.accept='image/png,image/jpeg,image/webp';"
                + "inp.onchange=()=>uploadIcon(a.pkg,a.label,inp.files[0],img,rst,rmsg);up.appendChild(inp);acts.appendChild(up);"
                + "const rst=document.createElement('button');rst.className='ghost';rst.textContent=T.reset;rst.style.display=a.custom?'':'none';"
                + "rst.onclick=()=>resetIcon(a.pkg,a.label,img,rst,rmsg);acts.appendChild(rst);"
                + "row.appendChild(img);row.appendChild(meta);row.appendChild(acts);box.appendChild(row);});}catch(e){box.textContent=T.appsFailed;}}"
                + "async function uploadIcon(pkg,label,file,img,rst,rmsg){if(!file)return;"
                + "rmsg.className='rmsg';rmsg.textContent=T.uploading;"
                + "try{const r=await fetch(B+'/icon?pkg='+encodeURIComponent(pkg),{method:'POST',body:file});"
                + "const d=await r.json();if(!r.ok){rmsg.className='rmsg err';rmsg.textContent=d.error||T.uploadFailed;return;}"
                + "img.src=B+'/icon?pkg='+encodeURIComponent(pkg)+'&t='+Date.now();rst.style.display='';rmsg.textContent=T.updated;}"
                + "catch(e){rmsg.className='rmsg err';rmsg.textContent=T.uploadFailed;}}"
                + "async function resetIcon(pkg,label,img,rst,rmsg){"
                + "rmsg.className='rmsg';rmsg.textContent=T.resetting;"
                + "try{const r=await fetch(B+'/reset-icon?pkg='+encodeURIComponent(pkg),{method:'POST'});"
                + "if(r.ok){img.src=B+'/icon?pkg='+encodeURIComponent(pkg)+'&t='+Date.now();rst.style.display='none';rmsg.textContent=T.restoredDefault;}}"
                + "catch(e){rmsg.className='rmsg err';rmsg.textContent=T.resetFailed;}}"
                + "async function loadProfiles(){"
                + "const box=document.getElementById('profs');try{const list=await (await fetch(B+'/profiles')).json();box.innerHTML='';"
                + "if(!list.length){box.textContent=T.profilesOff;return;}"
                + "list.forEach(p=>{const row=document.createElement('div');row.className='app';"
                + "const av=document.createElement('div');av.style.cssText='width:42px;height:42px;border-radius:50%;overflow:hidden;display:flex;align-items:center;justify-content:center;font-weight:700;color:#fff;flex-shrink:0;background:'+p.color;"
                + "const renderAv=(hasPh)=>{av.innerHTML='';if(hasPh){const im=document.createElement('img');im.src=B+'/profile-photo?id='+encodeURIComponent(p.id)+'&t='+Date.now();im.style.cssText='width:42px;height:42px;border-radius:50%;object-fit:cover';av.appendChild(im);}else{av.textContent=p.initial;}};"
                + "renderAv(p.hasPhoto);"
                + "const meta=document.createElement('div');meta.className='meta';"
                + "const nm=document.createElement('div');nm.className='name';nm.textContent=p.name;"
                + "const rmsg=document.createElement('div');rmsg.className='rmsg';"
                + "meta.appendChild(nm);meta.appendChild(rmsg);"
                + "const acts=document.createElement('div');acts.className='acts';"
                + "const ren=document.createElement('button');ren.className='ghost';ren.textContent=T.rename;"
                + "ren.onclick=async()=>{const n=prompt(T.profileName,p.name);if(!n||!n.trim())return;"
                + "rmsg.className='rmsg';rmsg.textContent=T.saving;"
                + "try{const r=await fetch(B+'/profile-rename?id='+encodeURIComponent(p.id),{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({name:n.trim()})});"
                + "const d=await r.json();if(!r.ok){rmsg.className='rmsg err';rmsg.textContent=d.error||T.failed;return;}"
                + "p.name=d.name;nm.textContent=d.name;p.initial=d.name[0].toUpperCase();if(!p.hasPhoto)renderAv(false);rmsg.textContent=T.renamed;}"
                + "catch(e){rmsg.className='rmsg err';rmsg.textContent=T.failed;}};acts.appendChild(ren);"
                + "const up=document.createElement('label');up.className='ghost filebtn';up.textContent=T.photo;"
                + "const inp=document.createElement('input');inp.type='file';inp.accept='image/png,image/jpeg,image/webp';"
                + "inp.onchange=()=>uploadProfilePhoto(p,inp.files[0],renderAv,clr,rmsg);up.appendChild(inp);acts.appendChild(up);"
                + "const clr=document.createElement('button');clr.className='ghost';clr.textContent=T.remove;clr.style.display=p.hasPhoto?'':'none';"
                + "clr.onclick=async()=>{rmsg.className='rmsg';rmsg.textContent=T.removing;"
                + "try{const r=await fetch(B+'/profile-photo-clear?id='+encodeURIComponent(p.id),{method:'POST'});"
                + "if(r.ok){p.hasPhoto=false;renderAv(false);clr.style.display='none';rmsg.textContent=T.photoRemoved;}}"
                + "catch(e){rmsg.className='rmsg err';rmsg.textContent=T.failed;}};acts.appendChild(clr);"
                + "row.appendChild(av);row.appendChild(meta);row.appendChild(acts);box.appendChild(row);});}catch(e){box.textContent=T.profilesFailed;}}"
                + "async function uploadProfilePhoto(p,file,renderAv,clr,rmsg){if(!file)return;"
                + "rmsg.className='rmsg';rmsg.textContent=T.preparing;"
                + "try{const bmp=await createImageBitmap(file);const s=Math.min(bmp.width,bmp.height);"
                + "const cv=document.createElement('canvas');cv.width=512;cv.height=512;const g=cv.getContext('2d');"
                + "g.imageSmoothingEnabled=true;g.imageSmoothingQuality='high';"
                + "g.drawImage(bmp,(bmp.width-s)/2,(bmp.height-s)/2,s,s,0,0,512,512);"
                + "const blob=await new Promise(res=>cv.toBlob(res,'image/jpeg',0.92));"
                + "rmsg.textContent=T.uploading;"
                + "const r=await fetch(B+'/profile-photo?id='+encodeURIComponent(p.id),{method:'POST',body:blob||file});"
                + "const d=await r.json();if(!r.ok){rmsg.className='rmsg err';rmsg.textContent=d.error||T.uploadFailed;return;}"
                + "p.hasPhoto=true;renderAv(true);clr.style.display='';rmsg.textContent=T.updated;}"
                + "catch(e){try{const r=await fetch(B+'/profile-photo?id='+encodeURIComponent(p.id),{method:'POST',body:file});"
                + "const d=await r.json();if(!r.ok){rmsg.className='rmsg err';rmsg.textContent=d.error||T.uploadFailed;return;}"
                + "p.hasPhoto=true;renderAv(true);clr.style.display='';rmsg.textContent=T.updated;}catch(e2){rmsg.className='rmsg err';rmsg.textContent=T.uploadFailed;}}}"
                + "function secToggle(){document.getElementById('bkpw').style.display=document.getElementById('bksec').checked?'':'none';}"
                + "async function downloadBackup(){const sec=document.getElementById('bksec').checked;"
                + "const m=document.getElementById('bkmsg');m.className='msg';"
                + "const p1=document.getElementById('bkpw1').value,p2=document.getElementById('bkpw2').value;"
                + "if(!sec||(!p1&&!p2)){m.textContent=T.downloading;"
                + "window.location.href=B+'/backup?secrets='+(sec?'1':'0');setTimeout(()=>{m.textContent=T.downloaded;},700);return;}"
                + "if(p1.length<8){m.className='msg err';m.textContent=T.passShort;return;}"
                + "if(p1!==p2){m.className='msg err';m.textContent=T.passDiffer;return;}"
                + "m.textContent=T.locking;"
                + "try{const r=await fetch(B+'/backup',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({secrets:true,passphrase:p1})});"
                + "if(!r.ok){let e=T.backupFailed;try{e=(await r.json()).error||e;}catch(x){}m.className='msg err';m.textContent=e;return;}"
                + "const b=await r.blob();const a=document.createElement('a');a.href=URL.createObjectURL(b);a.download='vesper-backup.json';"
                + "document.body.appendChild(a);a.click();a.remove();setTimeout(()=>URL.revokeObjectURL(a.href),5000);"
                + "document.getElementById('bkpw1').value='';document.getElementById('bkpw2').value='';"
                + "m.textContent=T.downloadedLocked;}"
                + "catch(e){m.className='msg err';m.textContent=T.backupFailed;}}"
                + "let sealedTxt=null;"
                + "async function restoreBackup(file){if(!file)return;const m=document.getElementById('bkmsg');"
                + "if(!confirm(T.restoreAsk))return;"
                + "let txt;try{txt=await file.text();}catch(e){m.className='msg err';m.textContent=T.fileUnreadable;return;}"
                + "let sealed=false;try{sealed=!!JSON.parse(txt).sealed;}catch(e){}"
                + "if(sealed){askPass(txt,T.locked);return;}"
                + "sendRestore(txt,txt);}"
                + "function askPass(txt,msg){sealedTxt=txt;const m=document.getElementById('bkmsg');m.className='msg';m.textContent=msg;"
                + "document.getElementById('rspw').style.display='';document.getElementById('rspw1').focus();}"
                + "function restoreSealed(){const p=document.getElementById('rspw1').value;if(!sealedTxt)return;"
                + "if(!p){const m=document.getElementById('bkmsg');m.className='msg err';m.textContent=T.passEnter;return;}"
                + "sendRestore(JSON.stringify({vesperRestore:1,passphrase:p,backup:sealedTxt}),sealedTxt);}"
                + "async function sendRestore(body,txt){const m=document.getElementById('bkmsg');m.className='msg';m.textContent=T.restoring;"
                + "try{const r=await fetch(B+'/restore',{method:'POST',headers:{'Content-Type':'application/json'},body:body});"
                + "const d=await r.json();if(!r.ok){if(d.passphrase){askPass(txt,'');}m.className='msg err';m.textContent=d.error||T.restoreFailed;return;}"
                + "sealedTxt=null;document.getElementById('rspw').style.display='none';document.getElementById('rspw1').value='';"
                + "m.textContent=d.note||T.restoredDone;loadProfiles();}"
                + "catch(e){m.className='msg err';m.textContent=T.restoreUnreachable;}}"
                + "async function loadWps(){const g=document.getElementById('wps');"
                + "try{const d=await (await fetch(B+'/wallpapers')).json();g.innerHTML='';"
                + "if(!d.ids.length){g.style.display='block';g.className='hint';g.textContent=T.noWps;return;}"
                + "g.style.display='';g.className='wpgrid';"
                + "d.ids.forEach(id=>{const w=document.createElement('div');w.className='wp';"
                + "const im=document.createElement('img');im.loading='lazy';im.alt='';im.src=B+'/wallpaper?id='+encodeURIComponent(id);"
                + "const x=document.createElement('button');x.type='button';x.className='ghost';x.textContent=T.remove;"
                + "x.onclick=async()=>{x.disabled=true;try{const r=await fetch(B+'/wallpaper-remove?id='+encodeURIComponent(id),{method:'POST'});"
                + "if(r.ok||r.status===404){w.remove();if(!g.children.length)loadWps();}else x.disabled=false;}catch(e){x.disabled=false;}};"
                + "w.appendChild(im);w.appendChild(x);g.appendChild(w);});}catch(e){g.textContent=T.wpsFailed;}}"
                // cropped to 16:9 and sized for the TV on the phone: a small upload, and the picture as the phone shows it
                // The decoded photo and the canvas are let go of after each picture (also for one that's too small):
                // Safari on a phone runs out of picture memory after a few 12 MP photos otherwise.
                + "async function wpBlob(file){let bmp;try{bmp=await createImageBitmap(file);}catch(e){return file;}"
                + "let cv=null;try{if(bmp.width<640||bmp.height<360)throw new Error('small');"
                + "try{const W=1920,H=1080,s=Math.max(W/bmp.width,H/bmp.height),sw=W/s,sh=H/s;"
                + "cv=document.createElement('canvas');cv.width=W;cv.height=H;const g=cv.getContext('2d');"
                + "g.imageSmoothingEnabled=true;g.imageSmoothingQuality='high';"
                + "g.drawImage(bmp,(bmp.width-sw)/2,(bmp.height-sh)/2,sw,sh,0,0,W,H);"
                + "const b=await new Promise(res=>cv.toBlob(res,'image/jpeg',0.9));return b||file;}catch(e){return file;}}"
                + "finally{try{if(bmp.close)bmp.close();}catch(e){}if(cv){cv.width=0;cv.height=0;}}}"
                + "async function addWps(files){const m=document.getElementById('wpmsg');if(!files||!files.length)return;"
                + "const list=Array.from(files);let ok=0,err='';"
                + "for(let i=0;i<list.length;i++){m.className='msg';m.textContent=f(T.adding,i+1,list.length);"
                + "try{const body=await wpBlob(list[i]);const r=await fetch(B+'/wallpaper',{method:'POST',body:body});"
                + "let d={};try{d=await r.json();}catch(e){}"
                + "if(r.ok)ok++;else{err=d.error||T.uploadFailed;if(r.status===409)break;}}"
                + "catch(e){err=e&&e.message==='small'?T.tooSmall:T.noTv;}}"
                + "loadWps();m.className=err?'msg err':'msg';"
                + "m.textContent=(ok?T.wpAdded[Math.min(ok,T.wpAdded.length)-1]:'')+(err?(ok?' ':'')+err:'')"
                + "+(ok&&!err?' '+T.wpTurnOn:'');}"
                + "pl.addEventListener('input',guideField);loadProfiles();loadApps();loadWps();</script></body></html>";
    }

    /** Stand-ins Tr fills in for markup, so a text can be made safe for HTML first: see html. */
    static final String MARK1 = "\u0001", MARK2 = "\u0002", MARK3 = "\u0003";

    /** A text for the page: safe as HTML, with MARK1, MARK2, MARK3 replaced by the markup given for them. */
    static String html(String text, String... markup) {
        String out = escHtml(text);
        String[] marks = {MARK1, MARK2, MARK3};
        for (int i = 0; i < markup.length && i < marks.length; i++) out = out.replace(marks[i], markup[i]);
        return out;
    }

    static String bold(String text) {
        return "<b>" + escHtml(text) + "</b>";
    }

    static String link(String href, String text) {
        return "<a href='" + escHtml(href) + "' target=_blank>" + escHtml(text) + "</a>";
    }

    /** Where something is on the TV, as its Settings show it: "Settings \u2192 Look & feel \u2192 Backdrop". */
    static String path(int... names) {
        StringBuilder b = new StringBuilder();
        for (int id : names) b.append(b.length() == 0 ? "" : " \u2192 ").append(Tr.t(id));
        return b.toString();
    }

    /** A text as a JavaScript string, safe anywhere in the page's script (no closing tag can come out of it). */
    static String js(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '"' || ch == '\\') b.append('\\').append(ch);
            else if (ch < 0x20 || ch == '<' || ch == '>' || ch == '&' || ch == '\u2028' || ch == '\u2029') {
                b.append(String.format(Locale.ROOT, "\\u%04x", (int) ch));
            } else b.append(ch);
        }
        return b.append('"').toString();
    }

    /** The words the page's script shows, as a JavaScript object; wpAdded[n - 1] says that n wallpapers were added. */
    static String scriptTexts() {
        String[] t = {
                "noAddons", Tr.s(R.string.ps_no_addons), "pasteAddon", Tr.s(R.string.ps_paste_addon),
                "checkingAddon", Tr.s(R.string.ps_checking_addon), "failed", Tr.s(R.string.ps_failed),
                "addedDone", Tr.s(R.string.ps_added_done), "noTv", Tr.s(R.string.ps_no_tv), "saved", Tr.s(R.string.ps_saved),
                "replace", Tr.s(R.string.ps_replace), "plExample", Tr.s(R.string.ps_pl_example),
                "guideFirst", Tr.s(R.string.ps_guide_first), "guideExample", Tr.s(R.string.ps_guide_example),
                "saving", Tr.s(R.string.ps_saving), "ownGuide", Tr.s(R.string.ps_own_guide_done),
                "checkingPl", Tr.s(R.string.ps_checking_pl), "savedDone", Tr.s(R.string.ps_saved_done),
                "homeLook", Tr.s(R.string.ps_home_look), "homeDigits", Tr.s(R.string.ps_home_digits),
                "homeBusy", Tr.s(R.string.ps_home_busy), "homeDone", Tr.s(R.string.ps_home_done),
                "change", Tr.s(R.string.ps_change), "reset", Tr.s(R.string.ps_reset), "appsFailed", Tr.s(R.string.ps_apps_failed),
                "uploading", Tr.s(R.string.ps_uploading), "uploadFailed", Tr.s(R.string.ps_upload_failed),
                "updated", Tr.s(R.string.ps_updated), "resetting", Tr.s(R.string.ps_resetting),
                "restoredDefault", Tr.s(R.string.ps_restored_default), "resetFailed", Tr.s(R.string.ps_reset_failed),
                "profilesOff", Tr.s(R.string.ps_profiles_off, path(R.string.search_rail_page, R.string.page_profiles)),
                "rename", Tr.s(R.string.prof_rename), "profileName", Tr.s(R.string.ps_profile_name),
                "renamed", Tr.s(R.string.ps_renamed), "photo", Tr.s(R.string.ps_photo), "remove", Tr.s(R.string.remove),
                "removing", Tr.s(R.string.ps_removing), "photoRemoved", Tr.s(R.string.ps_photo_removed),
                "profilesFailed", Tr.s(R.string.ps_profiles_failed), "preparing", Tr.s(R.string.ps_preparing_photo),
                "downloading", Tr.s(R.string.ps_downloading), "downloaded", Tr.s(R.string.ps_downloaded),
                "passShort", Tr.s(R.string.ps_pass_short), "passDiffer", Tr.s(R.string.ps_pass_differ),
                "locking", Tr.s(R.string.ps_locking), "backupFailed", Tr.s(R.string.ps_err_backup),
                "downloadedLocked", Tr.s(R.string.ps_downloaded_locked), "restoreAsk", Tr.s(R.string.ps_restore_ask),
                "fileUnreadable", Tr.s(R.string.ps_file_unreadable), "locked", Tr.s(R.string.ps_locked),
                "passEnter", Tr.s(R.string.ps_pass_enter), "restoring", Tr.s(R.string.ps_restoring),
                "restoreFailed", Tr.s(R.string.ps_restore_failed), "restoredDone", Tr.s(R.string.ps_restored_done),
                "restoreUnreachable", Tr.s(R.string.ps_restore_unreachable), "noWps", Tr.s(R.string.ps_no_wps),
                "wpsFailed", Tr.s(R.string.ps_wps_failed), "adding", Tr.s(R.string.ps_adding, "%1$s", "%2$s"),
                "tooSmall", Tr.s(R.string.ps_too_small),
                "wpTurnOn", Tr.s(R.string.ps_wp_turn_on, path(R.string.search_rail_page, R.string.page_look, R.string.set_look_backdrop))};
        StringBuilder b = new StringBuilder("{");
        for (int i = 0; i < t.length; i += 2) b.append(t[i]).append(':').append(js(t[i + 1])).append(',');
        b.append("wpAdded:[");
        for (int k = 1; k <= Wallpapers.MAX; k++) b.append(k > 1 ? "," : "").append(js(Tr.n(R.plurals.ps_wp_added, k)));
        return b.append("]}").toString();
    }

    private String buildProfilesJson() {
        JSONArray arr = new JSONArray();
        if (!Profiles.hasProfiles(app)) return arr.toString(); // profiles off: no stand-in "Me" to rename
        for (Profiles.Profile p : Profiles.list(app)) {
            try {
                JSONObject o = new JSONObject();
                o.put("id", p.id);
                o.put("name", p.name);
                o.put("initial", p.initial());
                o.put("color", String.format(Locale.ROOT, "#%06X", p.color & 0xFFFFFF));
                o.put("avatar", p.avatar);
                java.io.File pf = AvatarArt.photoFile(app, p.id);
                o.put("hasPhoto", p.hasPhoto() && pf != null && pf.exists());
                arr.put(o);
            } catch (Throwable ignored) {}
        }
        return arr.toString();
    }

    /** True for VPN / tunnel / cellular virtual interfaces that phones on LAN cannot reach. */
    static boolean isVpnInterface(String name) {
        if (name == null) return false;
        String n = name.toLowerCase(Locale.ROOT);
        return n.startsWith("tun") || n.startsWith("tap") || n.startsWith("wg") || n.startsWith("ppp")
                || n.startsWith("nordlynx") || n.startsWith("tailscale") || n.startsWith("utun")
                || n.startsWith("ipsec") || n.startsWith("rmnet") || n.startsWith("ccmni") || n.startsWith("dummy");
    }

    /** Picks the TV's real LAN IPv4 address (preferring eth/wlan and skipping VPN tunnel interfaces). */
    private static String localIpv4() {
        String preferred = null, otherLan = null, fallback = null;
        try {
            Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            if (ifaces == null) return null;
            for (NetworkInterface ni : Collections.list(ifaces)) {
                if (!ni.isUp() || ni.isLoopback() || ni.isVirtual() || isVpnInterface(ni.getName())) continue;
                String name = ni.getName() == null ? "" : ni.getName().toLowerCase(Locale.ROOT);
                boolean lanIf = name.startsWith("eth") || name.startsWith("wlan") || name.startsWith("en");
                for (InetAddress addr : Collections.list(ni.getInetAddresses())) {
                    if (!(addr instanceof Inet4Address) || addr.isLoopbackAddress()) continue;
                    String ip = addr.getHostAddress();
                    if (ip == null) continue;
                    boolean priv = ip.startsWith("192.168.") || ip.startsWith("10.") || ip.startsWith("172.");
                    if (lanIf && priv) return ip;
                    if (lanIf && preferred == null) preferred = ip;
                    else if (priv && otherLan == null) otherLan = ip;
                    else if (fallback == null) fallback = ip;
                }
            }
        } catch (Throwable ignored) {}
        return preferred != null ? preferred : (otherLan != null ? otherLan : fallback);
    }

    private static String readLine(InputStream in, long untilNs) throws Exception {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) != -1) {
            if (System.nanoTime() - untilNs > 0) throw new java.net.SocketTimeoutException("the head took too long");
            if (b == '\n') break;
            if (b != '\r') buf.write(b);
            if (buf.size() > 8192) break;
        }
        return (b == -1 && buf.size() == 0) ? null : buf.toString("UTF-8");
    }

    private static byte[] readBody(InputStream in, int len) throws Exception {
        byte[] out = new byte[len];
        int off = 0;
        while (off < len) {
            int n = in.read(out, off, len - off);
            if (n <= 0) break;
            off += n;
        }
        if (off == len) return out;
        byte[] trim = new byte[off];
        System.arraycopy(out, 0, trim, 0, off);
        return trim;
    }

    static void sendText(OutputStream out, int code, String type, String body) throws Exception {
        sendBytes(out, code, type, body.getBytes(StandardCharsets.UTF_8));
    }

    static void sendJson(OutputStream out, int code, String json) throws Exception {
        sendBytes(out, code, "application/json; charset=utf-8", json.getBytes(StandardCharsets.UTF_8));
    }

    static void sendBytes(OutputStream out, int code, String type, byte[] data) throws Exception {
        String status = code == 200 ? "OK" : code == 400 ? "Bad Request" : code == 409 ? "Conflict" : code == 413 ? "Payload Too Large"
                : code == 500 ? "Internal Server Error" : "Not Found";
        String hdr = "HTTP/1.1 " + code + " " + status + "\r\n"
                + "Content-Type: " + type + "\r\n"
                + "Content-Length: " + data.length + "\r\n"
                + "Cache-Control: no-store\r\n"
                + "Connection: close\r\n\r\n";
        out.write(hdr.getBytes(StandardCharsets.US_ASCII));
        out.write(data);
        out.flush();
    }
}
