package com.vesper.home;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Build;
import android.provider.Settings;
import android.text.TextUtils;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Quiet once-a-day update checker and 1-click in-app updater (downloads VesperHome.apk from GitHub's
 * latest release, verifies ZIP magic + SHA-256 digest when published, checks that the APK is Vesper,
 * signed with the installed app's key and a higher version, and launches Android's native package
 * installer — no Downloader app required).
 */
final class Updater {
    /**
     * GitHub's Latest release (1.9.1): never a draft or a pre-release. From 1.9.1 on every version has a release of its
     * own; the old one tagged "latest" still gets each version's title and APK, for the TVs on 1.9.0 and older, which
     * ask for it by its tag. One address, no second request: the "latest" release is the fallback, for those TVs.
     */
    static final String RELEASE_API = "https://api.github.com/repos/KC900/vesper-home/releases/latest";
    static final String DEFAULT_APK_URL = "https://github.com/KC900/vesper-home/releases/latest/download/VesperHome.apk";
    private static final long CHECK_INTERVAL_MS = 24 * 3600_000L, RETRY_MS = 3600_000L;
    private static final long MIN_APK_BYTES = 100_000L;
    private static final long MAX_APK_BYTES = 25L << 20;

    private static final String K_LATEST = "upd_latest";
    private static final String K_APK_URL = "upd_apk_url";
    private static final String K_APK_SHA = "upd_apk_sha";
    private static final String K_CHECKED_AT = "upd_checked_at";
    /**
     * The newest version Home has offered (1.6.0): each version is offered once per TV. Kept in a file of this TV's own
     * ({@link #OFFERS}): not in a backup, and a restore can't bring an offer back or hold one off (Codex, RC4).
     * Before RC5 it was in Home's settings, which a backup replaces.
     */
    static final String K_OFFERED = "upd_offered", OFFERS = "updates";

    /** Android 12's and 13's flags: this compiles against Android 11. */
    private static final int FLAG_MUTABLE = 1 << 25, RECEIVER_NOT_EXPORTED_FLAG = 0x4;

    private static volatile boolean checking;
    private static volatile boolean downloading;

    private Updater() {}

    /** Pure host-JVM testable release metadata parsing & validation helpers. */
    static final class Meta {
        static final class Release {
            final String version;
            final String apkUrl;
            final String sha256;
            final long size;

            Release(String version, String apkUrl, String sha256, long size) {
                this.version = version;
                this.apkUrl = apkUrl;
                this.sha256 = sha256;
                this.size = size;
            }
        }

        private Meta() {}

        /**
         * A release title that is a version and nothing else: "Vesper Home v1.5.1", "v1.6.0" or "1.6.0". Anything
         * more (a test build's "-beta.1", a date, a sentence) isn't taken for a version (Codex, RC4). The whole title
         * has to match ({@link Matcher#matches()}).
         */
        static final Pattern TITLE = Pattern.compile("(?:Vesper Home )?v?(\\d{1,3}\\.\\d{1,3}\\.\\d{1,3})");

        /** The version in GitHub's release JSON: its top-level "name" (the title), else "tag_name"; "" when neither is one. */
        static String parseVersion(String json) {
            if (json == null || json.isEmpty()) return "";
            for (String field : new String[] {"name", "tag_name"}) {
                String val = topLevelString(json, field);
                if (val != null) {
                    Matcher m = TITLE.matcher(val.trim());
                    if (m.matches()) return m.group(1);
                }
            }
            return "";
        }

        /**
         * Parses version and the VesperHome.apk asset (URL, size, sha256 digest) from GitHub release JSON. A draft or
         * a pre-release is never one to install (null), nor is a release without a plain version for a title.
         */
        static Release parseRelease(String json) {
            if ("true".equals(trimmed(topLevelRaw(json, "prerelease"))) || "true".equals(trimmed(topLevelRaw(json, "draft")))) return null;
            String ver = parseVersion(json);
            if (ver.isEmpty()) return null;
            String apkUrl = DEFAULT_APK_URL;
            String sha = "";
            long size = 0;
            String assetsRaw = topLevelRaw(json, "assets");
            if (assetsRaw != null) {
                for (String asset : splitArrayObjects(assetsRaw)) {
                    if (!"VesperHome.apk".equals(topLevelString(asset, "name"))) continue;
                    String candidate = topLevelString(asset, "browser_download_url");
                    if (candidate != null && isAllowedDownloadUrl(candidate)) apkUrl = candidate;
                    String digest = topLevelString(asset, "digest");
                    if (digest != null) {
                        Matcher dm = Pattern.compile("^sha256:([0-9a-fA-F]{64})$").matcher(digest.trim());
                        if (dm.matches()) sha = dm.group(1).toLowerCase(Locale.ROOT);
                    }
                    String sz = topLevelRaw(asset, "size");
                    if (sz != null) {
                        try { size = Long.parseLong(sz.trim()); } catch (NumberFormatException ignored) {}
                    }
                    break;
                }
            }
            return new Release(ver, apkUrl, sha, size);
        }

        private static String trimmed(String raw) {
            return raw == null ? null : raw.trim();
        }

        /** Returns the decoded value of a top-level string field in a JSON object, or null. */
        private static String topLevelString(String obj, String key) {
            String raw = topLevelRaw(obj, key);
            if (raw == null || raw.length() < 2 || raw.charAt(0) != '"') return null;
            return decodeJsonString(raw, 0, raw.length());
        }

        /** Returns the raw JSON token of a top-level field in a JSON object (ignoring nested objects/arrays), or null. */
        private static String topLevelRaw(String obj, String wantKey) {
            if (obj == null) return null;
            int n = obj.length();
            int i = skipWs(obj, 0);
            if (i >= n || obj.charAt(i) != '{') return null;
            i++;
            while (i < n) {
                i = skipWs(obj, i);
                if (i >= n || obj.charAt(i) == '}') return null;
                if (obj.charAt(i) == ',') { i++; continue; }
                if (obj.charAt(i) != '"') return null;
                int keyEnd = scanJsonStringEnd(obj, i);
                if (keyEnd < 0) return null;
                String key = decodeJsonString(obj, i, keyEnd);
                i = skipWs(obj, keyEnd);
                if (i >= n || obj.charAt(i) != ':') return null;
                i = skipWs(obj, i + 1);
                if (i >= n) return null;
                int valStart = i;
                int valEnd = scanJsonValueEnd(obj, valStart);
                if (valEnd < 0) return null;
                if (wantKey.equals(key)) return obj.substring(valStart, valEnd);
                i = valEnd;
            }
            return null;
        }

        /** Splits a JSON array of objects into individual raw "{...}" element strings. */
        private static java.util.List<String> splitArrayObjects(String arr) {
            java.util.List<String> out = new java.util.ArrayList<>();
            if (arr == null) return out;
            int n = arr.length();
            int i = skipWs(arr, 0);
            if (i >= n || arr.charAt(i) != '[') return out;
            i++;
            while (i < n) {
                i = skipWs(arr, i);
                if (i >= n || arr.charAt(i) == ']') break;
                if (arr.charAt(i) == ',') { i++; continue; }
                int valEnd = scanJsonValueEnd(arr, i);
                if (valEnd < 0) break;
                if (arr.charAt(i) == '{') out.add(arr.substring(i, valEnd));
                i = valEnd;
            }
            return out;
        }

        private static int skipWs(String s, int i) {
            int n = s.length();
            while (i < n) {
                char c = s.charAt(i);
                if (c != ' ' && c != '\t' && c != '\r' && c != '\n') break;
                i++;
            }
            return i;
        }

        private static int scanJsonStringEnd(String s, int start) {
            int n = s.length();
            for (int i = start + 1; i < n; i++) {
                char c = s.charAt(i);
                if (c == '\\') { i++; continue; }
                if (c == '"') return i + 1;
            }
            return -1;
        }

        private static int scanJsonValueEnd(String s, int start) {
            int n = s.length();
            if (start >= n) return -1;
            char first = s.charAt(start);
            if (first == '"') return scanJsonStringEnd(s, start);
            if (first == '{' || first == '[') {
                int depth = 0;
                for (int i = start; i < n; i++) {
                    char c = s.charAt(i);
                    if (c == '"') {
                        int end = scanJsonStringEnd(s, i);
                        if (end < 0) return -1;
                        i = end - 1;
                    } else if (c == '{' || c == '[') {
                        depth++;
                    } else if (c == '}' || c == ']') {
                        depth--;
                        if (depth == 0) return i + 1;
                    }
                }
                return -1;
            }
            int i = start;
            while (i < n) {
                char c = s.charAt(i);
                if (c == ',' || c == '}' || c == ']' || c == ' ' || c == '\t' || c == '\r' || c == '\n') break;
                i++;
            }
            return i;
        }

        private static String decodeJsonString(String s, int start, int end) {
            StringBuilder sb = new StringBuilder(Math.max(0, end - start - 2));
            for (int i = start + 1; i < end - 1; i++) {
                char c = s.charAt(i);
                if (c == '\\' && i + 1 < end - 1) {
                    char next = s.charAt(++i);
                    switch (next) {
                        case '"': sb.append('"'); break;
                        case '\\': sb.append('\\'); break;
                        case '/': sb.append('/'); break;
                        case 'n': sb.append('\n'); break;
                        case 'r': sb.append('\r'); break;
                        case 't': sb.append('\t'); break;
                        case 'b': sb.append('\b'); break;
                        case 'f': sb.append('\f'); break;
                        case 'u':
                            if (i + 4 < end - 1) {
                                try {
                                    sb.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16));
                                    i += 4;
                                } catch (NumberFormatException ignored) {
                                    sb.append('u');
                                }
                            }
                            break;
                        default: sb.append(next); break;
                    }
                } else {
                    sb.append(c);
                }
            }
            return sb.toString();
        }

        /** True when {@code latest} is strictly higher than {@code current} (major.minor.patch). A test build
         *  (1.4.0-beta.2) is older than its release (1.4.0), so a TV running one is offered the release. */
        static boolean isNewerVersion(String current, String latest) {
            if (current == null || latest == null || current.isEmpty() || latest.isEmpty()) return false;
            String[] a = coreVersion(current).split("\\."), b = coreVersion(latest).split("\\.");
            int len = Math.max(a.length, b.length);
            for (int i = 0; i < len; i++) {
                int va = i < a.length ? parseIntSafe(a[i]) : 0;
                int vb = i < b.length ? parseIntSafe(b[i]) : 0;
                if (vb != va) return vb > va;
            }
            return current.indexOf('-') >= 0 && latest.indexOf('-') < 0;
        }

        /**
         * Whether Home offers {@code latest} now (1.6.0): update checks are on, it's newer than this version, and newer
         * than the newest this TV was offered ({@code offered}, "" = none). Each version is offered once, and a
         * release taken back (latest goes down) isn't offered again.
         */
        static boolean offerDue(boolean checksOn, String current, String latest, String offered) {
            return checksOn && isNewerVersion(current, latest)
                    && (offered == null || offered.isEmpty() || isNewerVersion(offered, latest));
        }

        /** The newer of two versions ("" counts as none). */
        static String highest(String a, String b) {
            if (a == null || a.isEmpty()) return b == null ? "" : b;
            if (b == null || b.isEmpty()) return a;
            return isNewerVersion(a, b) ? b : a;
        }

        /**
         * How long the update notice still waits (0: it may show), {@code sinceKey} ms after the last button: it
         * waits for a remote that has been still for {@code quiet} ms, so an OK meant for a card isn't Install now.
         */
        static long offerWait(long sinceKey, long quiet) {
            return sinceKey >= 0 && sinceKey >= quiet ? 0 : quiet - Math.max(0, sinceKey) + 100;
        }

        /**
         * Why Install now downloads nothing (null: it may go on), with GitHub's version just read: this Vesper's own
         * version can't be read (then it can't tell what's newer: try again), or what GitHub has isn't newer.
         */
        static String downloadBlock(String current, String latest) {
            if (current == null || current.isEmpty()) return upToDate(current);
            if (latest == null || latest.isEmpty()) return Tr.s(R.string.upd_none_on_github);
            if (!isNewerVersion(current, latest)) return upToDate(current);
            return null;
        }

        /**
         * What a check that found nothing newer says: the version this Vesper is on, or that it couldn't be read (then
         * nothing newer can be told either: try again). Never a made-up version (Codex, RC5: Settings said "v1.0").
         */
        static String upToDate(String current) {
            if (current == null || current.isEmpty()) return Tr.s(R.string.upd_own_version_unread);
            return Tr.s(R.string.upd_latest, current);
        }

        /** Only a plain version ("1.6.0") is kept as GitHub's latest; anything else (a hand-edited or older value) is none. */
        static String plainVersion(String v) {
            return v != null && PLAIN.matcher(v).matches() ? v : "";
        }

        private static final Pattern PLAIN = Pattern.compile("\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}");

        /** "1.4.0-beta.2" -> "1.4.0" */
        private static String coreVersion(String v) {
            int dash = v.indexOf('-');
            return dash < 0 ? v : v.substring(0, dash);
        }

        /** Restricts APK downloads & redirects strictly to official HTTPS GitHub release hosts. */
        static boolean isAllowedDownloadUrl(String url) {
            if (url == null || !url.startsWith("https://")) return false;
            try {
                URL u = new URL(url);
                String host = u.getHost().toLowerCase(Locale.ROOT);
                String path = u.getPath();
                if ("github.com".equals(host)) {
                    return path != null && path.startsWith("/KC900/vesper-home/releases/");
                }
                return host.equals("objects.githubusercontent.com")
                        || host.equals("release-assets.githubusercontent.com")
                        || host.equals("github-releases.githubusercontent.com");
            } catch (Exception e) {
                return false;
            }
        }

        static boolean isZipMagic(byte[] b) {
            return b != null && b.length >= 4 && b[0] == 'P' && b[1] == 'K' && b[2] == 3 && b[3] == 4;
        }

        /**
         * May the downloaded APK replace the installed app? {@code null} when it may, otherwise the reason to show.
         * Signers are SHA-256 digests of the signing certificates. {@code apkSigners} may include the APK's
         * signing-key history (key rotation): like Android itself, it must contain every current signer of the
         * installed app. Fails closed when either side's signers can't be read.
         */
        static String installVerdict(String installedPkg, long installedCode, Set<String> installedSigners,
                                     String apkPkg, long apkCode, Set<String> apkSigners) {
            if (apkPkg == null || apkPkg.isEmpty()) return Tr.s(R.string.upd_not_apk);
            if (!apkPkg.equals(installedPkg)) return Tr.s(R.string.upd_not_vesper);
            if (installedSigners == null || installedSigners.isEmpty() || apkSigners == null || apkSigners.isEmpty()) {
                return Tr.s(R.string.upd_signer_unread);
            }
            if (!apkSigners.containsAll(installedSigners)) {
                return Tr.s(R.string.upd_other_signer);
            }
            if (apkCode <= installedCode) return Tr.s(R.string.upd_not_newer);
            return null;
        }

        /**
         * How the update reaches Android's installer. From Android 13 on, an app installed from an APK file has its
         * accessibility service locked ("restricted setting") and switched off, at every update again; an install
         * session does neither (1.7.2, GitHub #9). Only while the service is on, as it then brings Home back itself:
         * without it a session leaves you on Google's home, where the old way ends on Android's "App installed" page
         * with Open. Older Android has no such lock.
         */
        static boolean useSession(int sdk, boolean homeButtonOn) { return sdk >= 33 && homeButtonOn; }

        /** What an install session's answer asks of us. */
        static final int ASK = 0, NOTHING = 1, SAY_FAILED = 2;

        static int sessionAnswer(int status) {
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) return ASK; // Android's own "update this app?"
            // Done (Vesper is being replaced), or Cancel in that question
            if (status == PackageInstaller.STATUS_SUCCESS || status == PackageInstaller.STATUS_FAILURE_ABORTED) return NOTHING;
            return SAY_FAILED;
        }

        private static int parseIntSafe(String s) {
            try { return Integer.parseInt(s.replaceAll("[^0-9]", "")); } catch (Throwable e) { return 0; }
        }
    }

    interface CheckCb { void onResult(boolean ok, boolean hasUpdate, String latestVer); }
    interface DownloadCb {
        void onProgress(int pct);
        void onReady();
        void onNeedPermission();
        void onError(String message);
    }

    static String currentVersion(Context c) {
        try {
            String v = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
            return v == null ? "" : v;
        } catch (Throwable t) {
            return "";
        }
    }

    static String latestRelease(Context c) {
        return Meta.plainVersion(U.prefs(c).getString(K_LATEST, ""));
    }

    /**
     * GitHub answered, but not with a release to install (a pre-release, a draft, or a title without a plain version):
     * what was found before goes, so Home doesn't offer what the download would then refuse. The day's check counts.
     */
    private static void forgetRelease(Context app) {
        U.prefs(app).edit().remove(K_LATEST).remove(K_APK_URL).remove(K_APK_SHA)
                .putLong(K_CHECKED_AT, System.currentTimeMillis()).apply();
    }

    static boolean hasUpdate(Context c) {
        if (!U.prefs(c).getBoolean(U.P_AUTO_UPD_CHECK, true) && TextUtils.isEmpty(latestRelease(c))) return false;
        return Meta.isNewerVersion(currentVersion(c), latestRelease(c));
    }

    /**
     * adb only (ConfigReceiver, behind the DUMP permission), to see Home's update notice before a newer release
     * exists: "9.9.9" acts as if that version had been found (and not offered yet), "clear" forgets what the last
     * check found, so the next check asks GitHub again.
     */
    static void fromAdb(Context c, String value) {
        String v = value == null ? "" : value.trim();
        SharedPreferences.Editor e = U.prefs(c).edit();
        if ("clear".equals(v)) e.remove(K_LATEST).remove(K_CHECKED_AT);
        else if (v.matches("\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}")) e.putString(K_LATEST, v);
        else return;
        offers(c).edit().remove(K_OFFERED).apply(); // offered again
        e.apply();
    }

    private static SharedPreferences offers(Context c) {
        return c.getSharedPreferences(OFFERS, Context.MODE_PRIVATE);
    }

    static String offered(Context c) {
        return offers(c).getString(K_OFFERED, "");
    }

    /** Home has shown the notice for {@code version}: the newest one offered is kept. */
    static void markOffered(Context c, String version) {
        offers(c).edit().putString(K_OFFERED, Meta.highest(offered(c), version)).apply();
    }

    /**
     * Home's Install now hands Settings this one-use ticket (1.6.0 RC5, Codex's review of RC4): other apps can open
     * Vesper's Settings, and without it they could have it start a download. 0 is never a ticket.
     */
    private static long installTicket;

    static synchronized long issueInstallTicket() {
        long t = 0;
        java.security.SecureRandom r = new java.security.SecureRandom();
        while (t == 0) t = r.nextLong();
        installTicket = t;
        return t;
    }

    /** True once for the ticket Home gave out last; then it's used up. */
    static synchronized boolean takeInstallTicket(long ticket) {
        if (ticket == 0 || ticket != installTicket) return false;
        installTicket = 0;
        return true;
    }

    static boolean isChecking() { return checking; }
    static boolean isDownloading() { return downloading; }

    /**
     * Checks GitHub once per 24 h (unless manual=true or auto check is off).
     * Returns {@code true} if a check was started (callback will fire), or {@code false} if skipped.
     */
    static boolean check(Context c, final boolean manual, final CheckCb cb) {
        final Context app = c.getApplicationContext();
        SharedPreferences p = U.prefs(app);
        if (!manual && !p.getBoolean(U.P_AUTO_UPD_CHECK, true)) return false;
        if (checking) return false;
        long last = p.getLong(K_CHECKED_AT, 0L);
        if (!manual && System.currentTimeMillis() - last < CHECK_INTERVAL_MS) return false;
        checking = true;
        U.IO.execute(() -> {
            Meta.Release rel = null;
            boolean got = false;
            try {
                String body = Http.get(RELEASE_API); // only a 200 from GitHub gets here
                got = true;
                rel = Meta.parseRelease(body);
            } catch (Throwable ignored) {}
            final Meta.Release found = rel;
            final boolean answered = got;
            U.MAIN.post(() -> {
                checking = false;
                SharedPreferences prefs = U.prefs(app);
                if (found != null && !found.version.isEmpty()) {
                    prefs.edit()
                            .putString(K_LATEST, found.version)
                            .putString(K_APK_URL, found.apkUrl)
                            .putString(K_APK_SHA, found.sha256)
                            .putLong(K_CHECKED_AT, System.currentTimeMillis())
                            .apply();
                } else if (answered) {
                    forgetRelease(app); // GitHub has nothing to install now: no offer of what it had before (Codex, RC5)
                } else if (!manual) {
                    // no answer (the TV offline just after it woke): asked again in an hour, not a day (sweep, 21 Dec)
                    prefs.edit().putLong(K_CHECKED_AT, System.currentTimeMillis() - CHECK_INTERVAL_MS + RETRY_MS).apply();
                }
                if (cb != null) {
                    boolean ok = found != null && !found.version.isEmpty();
                    String ver = ok ? found.version : latestRelease(app);
                    cb.onResult(ok, Meta.isNewerVersion(currentVersion(app), ver), ver);
                }
            });
        });
        return true;
    }

    /** Refreshes latest release metadata, downloads the APK, verifies ZIP magic + SHA-256, and opens Android's installer. */
    static void downloadAndInstall(final Activity act, final DownloadCb cb) {
        if (downloading || act == null) return;
        final Context app = act.getApplicationContext();
        SharedPreferences p = U.prefs(app);
        final String cachedUrl = p.getString(K_APK_URL, DEFAULT_APK_URL);
        final String cachedSha = p.getString(K_APK_SHA, "");
        downloading = true;
        U.IO.execute(() -> {
            File out = ApkProvider.apkFile(app);
            File tmp = new File(out.getParentFile(), "VesperHome.apk.part");
            String err = null;
            HttpURLConnection con = null;
            try {
                // Refresh release metadata right before downloading so a newer release (GitHub's Latest moves
                // on) never fails integrity verification against an older cached checksum.
                String dlUrl = cachedUrl;
                String expectedSha = cachedSha;
                String block = null;
                try {
                    Meta.Release fresh = Meta.parseRelease(Http.get(RELEASE_API));
                    // GitHub answered, but not with a release to install (a pre-release, or no plain version)
                    if (fresh == null) {
                        block = Meta.downloadBlock(currentVersion(app), "");
                        forgetRelease(app); // and Home doesn't offer it again
                    }
                    else if (Meta.isAllowedDownloadUrl(fresh.apkUrl)) {
                        dlUrl = fresh.apkUrl;
                        expectedSha = fresh.sha256;
                        U.prefs(app).edit()
                                .putString(K_LATEST, fresh.version)
                                .putString(K_APK_URL, fresh.apkUrl)
                                .putString(K_APK_SHA, fresh.sha256)
                                .putLong(K_CHECKED_AT, System.currentTimeMillis())
                                .apply();
                        block = Meta.downloadBlock(currentVersion(app), fresh.version);
                    }
                } catch (Throwable ignored) {} // no answer from GitHub: the release found earlier, checked as before
                // 1.6.0: what GitHub has now isn't newer (a release taken back, or a test value), or this Vesper's own
                // version couldn't be read (RC5): nothing to install
                if (block != null) throw new IOException(block);
                if (!Meta.isAllowedDownloadUrl(dlUrl)) {
                    throw new IOException(Tr.s(R.string.upd_odd_link));
                }
                con = openGitHub(dlUrl);
                long total = con.getContentLengthLong();
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                byte[] head = new byte[4];
                int headGot = 0;
                long got = 0;
                int lastPct = -1;
                try (InputStream in = con.getInputStream(); FileOutputStream os = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        if (headGot < 4) {
                            int take = Math.min(4 - headGot, n);
                            System.arraycopy(buf, 0, head, headGot, take);
                            headGot += take;
                        }
                        got += n;
                        if (got > MAX_APK_BYTES) throw new IOException(Tr.s(R.string.upd_too_large));
                        md.update(buf, 0, n);
                        os.write(buf, 0, n);
                        if (total > 0 && cb != null) {
                            int pct = (int) Math.min(100, got * 100 / total);
                            if (pct != lastPct && (pct - lastPct >= 4 || pct == 100)) {
                                lastPct = pct;
                                final int fp = pct;
                                U.MAIN.post(() -> cb.onProgress(fp));
                            }
                        }
                    }
                }
                if (got < MIN_APK_BYTES || !Meta.isZipMagic(head)) {
                    throw new IOException(Tr.s(R.string.upd_not_apk));
                }
                if (!expectedSha.isEmpty()) {
                    String actual = hex(md.digest());
                    if (!expectedSha.equalsIgnoreCase(actual)) {
                        throw new IOException(Tr.s(R.string.upd_integrity));
                    }
                }
                if (out.exists()) out.delete();
                if (!tmp.renameTo(out)) throw new IOException(Tr.s(R.string.upd_save_failed));
                String verdict = checkApk(app, out);
                if (verdict != null) {
                    out.delete();
                    throw new IOException(verdict);
                }
            } catch (Throwable t) {
                tmp.delete();
                err = t.getMessage();
                if (err == null || err.trim().isEmpty()) err = Tr.s(R.string.upd_download_failed);
            } finally {
                if (con != null) con.disconnect();
            }
            final String fail = err;
            U.MAIN.post(() -> {
                downloading = false;
                if (fail != null) {
                    if (cb != null) cb.onError(fail);
                    return;
                }
                if (Build.VERSION.SDK_INT >= 26 && !act.getPackageManager().canRequestPackageInstalls()) {
                    if (cb != null) cb.onNeedPermission();
                    return;
                }
                if (launchInstaller(act)) {
                    if (cb != null) cb.onReady();
                } else if (cb != null) {
                    cb.onError(Tr.s(R.string.upd_installer_failed));
                }
            });
        });
    }

    static boolean launchInstaller(Activity act) {
        if (act == null) return false;
        File f = ApkProvider.apkFile(act);
        if (!f.exists() || f.length() < MIN_APK_BYTES) return false;
        boolean homeButtonOn = SettingsActivity.hasAccessibilityService(
                Settings.Secure.getString(act.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES),
                act.getPackageName(), HomeButtonService.class.getName());
        if (!Meta.useSession(Build.VERSION.SDK_INT, homeButtonOn)) return openApk(act);
        U.IO.execute(() -> oneAtATime(() -> installSession(act, f)));
        return true;
    }

    /** Its own lock: the one on this class is also taken on the main thread (the install tickets). */
    private static final Object STARTING = new Object();

    /**
     * Two updates started close together take turns. Each first clears the sessions before it, and one that's still
     * being written would fail and go the old way (Codex, 1.7.2).
     */
    static void oneAtATime(Runnable start) {
        synchronized (STARTING) { start.run(); }
    }

    /** Through an install session (Android 13+, Home button service on). Android asks the same question; if no session can start, the old way. */
    private static void installSession(Activity act, File apk) {
        final Context app = act.getApplicationContext();
        PackageInstaller pi = null;
        BroadcastReceiver rx = null;
        int id = -1;
        try {
            pi = app.getPackageManager().getPackageInstaller();
            // An update that was never answered would wait for days
            for (PackageInstaller.SessionInfo old : pi.getMySessions()) abandon(pi, old.getSessionId());
            PackageInstaller.SessionParams p =
                    new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            p.setAppPackageName(app.getPackageName());
            p.setSize(apk.length());
            id = pi.createSession(p);
            try (PackageInstaller.Session s = pi.openSession(id)) {
                try (InputStream in = new FileInputStream(apk);
                     OutputStream out = s.openWrite(ApkProvider.APK_NAME, 0, apk.length())) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    s.fsync(out);
                }
                String action = app.getPackageName() + ".update." + id; // its own: an abandoned session answers too
                rx = sessionReceiver(pi, id);
                app.registerReceiver(rx, new IntentFilter(action), RECEIVER_NOT_EXPORTED_FLAG);
                // Mutable: Android writes its answer into it
                s.commit(PendingIntent.getBroadcast(app, id, new Intent(action).setPackage(app.getPackageName()),
                        FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT).getIntentSender());
            }
        } catch (Throwable t) {
            android.util.Log.w("VesperUpdate", "no install session: " + t.getClass().getSimpleName());
            if (rx != null) try { app.unregisterReceiver(rx); } catch (Throwable ignored) {}
            if (id != -1) abandon(pi, id);
            U.MAIN.post(() -> { if (!openApk(act)) sayFailed(app); });
        }
    }

    /** Holds no screen: a question can stay unanswered for as long as Vesper runs. */
    private static BroadcastReceiver sessionReceiver(PackageInstaller pi, int id) {
        return new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                int what = Meta.sessionAnswer(i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE));
                if (what == Meta.ASK) {
                    Intent ask = i.getParcelableExtra(Intent.EXTRA_INTENT);
                    // A question left open from an earlier try belongs to a session that's gone, and Android would
                    // bring that one back: start over
                    if (ask != null && Apps.start(c, ask.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK))) {
                        HomeButtonService.noteSelfUpdate(c); // as in openApk
                        return; // the answer still comes
                    }
                }
                try { c.unregisterReceiver(this); } catch (Throwable ignored) {}
                if (what == Meta.ASK) abandon(pi, id); // the question couldn't be shown: don't leave it waiting
                if (what != Meta.NOTHING) sayFailed(c);
            }
        };
    }

    private static void abandon(PackageInstaller pi, int id) {
        try { pi.abandonSession(id); } catch (Throwable ignored) {}
    }

    private static void sayFailed(Context c) {
        Toast.makeText(c.getApplicationContext(), Tr.s(R.string.upd_installer_failed), Toast.LENGTH_LONG).show();
    }

    /** The APK itself, handed to Android's installer. */
    private static boolean openApk(Activity act) {
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(ApkProvider.APK_URI, "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        boolean started = Apps.start(act, i);
        // The update stops Vesper while Settings is in front; this tells the Home button service to bring Home back.
        if (started) HomeButtonService.noteSelfUpdate(act);
        return started;
    }

    /** Compares the downloaded APK with the installed app; {@code null} when it may be installed (see Meta.installVerdict). */
    private static String checkApk(Context c, File apk) {
        try {
            PackageManager pm = c.getPackageManager();
            int flags = Build.VERSION.SDK_INT >= 28
                    ? PackageManager.GET_SIGNING_CERTIFICATES | PackageManager.GET_SIGNATURES
                    : PackageManager.GET_SIGNATURES;
            PackageInfo mine = pm.getPackageInfo(c.getPackageName(), flags);
            PackageInfo theirs = pm.getPackageArchiveInfo(apk.getPath(), flags);
            if (theirs == null) return Tr.s(R.string.upd_not_apk);
            return Meta.installVerdict(mine.packageName, versionCode(mine), signers(mine, false),
                    theirs.packageName, versionCode(theirs), signers(theirs, true));
        } catch (Throwable t) {
            return Tr.s(R.string.upd_check_apk_failed);
        }
    }

    private static long versionCode(PackageInfo pi) {
        return Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
    }

    /** SHA-256 digests of the signing certificates; with {@code history}, also the keys this one replaced. */
    private static Set<String> signers(PackageInfo pi, boolean history) {
        Signature[] sigs = null;
        if (Build.VERSION.SDK_INT >= 28 && pi.signingInfo != null) {
            SigningInfo si = pi.signingInfo;
            sigs = si.hasMultipleSigners() || !history ? si.getApkContentsSigners() : si.getSigningCertificateHistory();
        }
        if (sigs == null || sigs.length == 0) sigs = pi.signatures;
        Set<String> out = new HashSet<>();
        if (sigs == null) return out;
        for (Signature s : sigs) {
            if (s == null) continue;
            try {
                out.add(hex(MessageDigest.getInstance("SHA-256").digest(s.toByteArray())));
            } catch (Exception ignored) {}
        }
        return out;
    }

    private static HttpURLConnection openGitHub(String url) throws IOException {
        String u = url;
        for (int hop = 0; hop < 6; hop++) {
            if (!Meta.isAllowedDownloadUrl(u)) throw new IOException(Tr.s(R.string.upd_blocked_redirect));
            HttpURLConnection con = (HttpURLConnection) new URL(u).openConnection();
            con.setInstanceFollowRedirects(false);
            con.setConnectTimeout(12000);
            con.setReadTimeout(30000);
            con.setRequestProperty("User-Agent", "VesperHome");
            int code = con.getResponseCode();
            if (code >= 300 && code < 400 && code != 304) {
                String loc = con.getHeaderField("Location");
                con.disconnect();
                if (loc == null) throw new IOException(Tr.s(R.string.upd_empty_redirect));
                u = new URL(new URL(u), loc).toString();
                continue;
            }
            if (code != 200) {
                con.disconnect();
                throw new IOException(Tr.s(R.string.upd_http, code));
            }
            return con;
        }
        throw new IOException(Tr.s(R.string.upd_redirects));
    }

    private static String hex(byte[] d) {
        StringBuilder sb = new StringBuilder(d.length * 2);
        for (byte b : d) sb.append(String.format(Locale.ROOT, "%02x", b & 0xFF));
        return sb.toString();
    }
}
