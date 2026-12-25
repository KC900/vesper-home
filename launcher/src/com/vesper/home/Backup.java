package com.vesper.home;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * Single-file JSON backup & restore for Vesper Home settings, profiles, watchlists, Live TV
 * favourites, and custom avatar photos (exported/restored locally through Phone setup).
 * Secrets (TMDB key, NextDNS ID and API key, My playlist links, Stremio add-on links, collections) are excluded by default
 * unless opted in.
 */
final class Backup {
    static final String FORMAT = "vesper-home-backup";
    static final int VERSION = 1;

    private static final Set<String> SECRET_KEYS = new HashSet<>(Arrays.asList(
            "tmdb_key",
            "nextdns_id",
            "nextdns_key", // a NextDNS API key the Mac install script can set; nothing in Vesper reads it
            Playlist.P_URL,
            Playlist.P_GUIDE,
            Addons.P_LIST, // Stremio add-on links often hold an API key or a password in their config
            Folders.P_FILE // your collections (1.9.2): a picture's link can hold a key, and they need those add-ons
    ));

    private static final Set<String> TRANSIENT_KEYS = new HashSet<>(Arrays.asList(
            "upd_latest", "upd_apk_url", "upd_apk_sha", "upd_checked_at", Updater.K_OFFERED,
            "wx_code", "wx_day", "wx_temp", "wx_at", "wx_lat", "wx_lon", "wx_name", Weather.P_CC,
            "pl_count", "pl_at", "pl_fp", "pl_guide_at", "pl_guide_fp", "pl_guide_n",
            "pl_err", "pl_guide_err", "pl_guide_try",
            U.P_PROFILE_REV, U.P_ICON_REV, U.P_WX_REV, U.P_CW_SEEN, Addons.P_REV,
            Wallpapers.P_REV, // the pictures themselves aren't in a backup
            SettingsActivity.P_LAST_PAGE, // where Settings was left: this TV's, not a setting
            SettingsActivity.P_HIDE_SETUP, // this TV's own setup checklist, hidden or not (1.6.1, GitHub #5)
            SettingsActivity.P_DREAM_BEFORE, // the screensaver this TV had before Vesper's: no other TV's business
            SettingsActivity.P_DREAM_WAS_OFF, // and whether it was switched off
            U.P_HDMI_LAST, // this TV's own inputs (1.9.1)
            U.P_CW_SHARED, // what this TV's players do (1.9.2)
            U.P_NO_KEYS, // how this TV treats its Volume button (1.9.2)
            U.P_NIGHT_DIM // until this TV's morning (1.9.1)
    ));

    private static final Set<String> MANUAL_CITY_KEYS = new HashSet<>(Arrays.asList("wx_lat", "wx_lon", Weather.P_CC));

    private Backup() {}

    /** Pure host-JVM testable key classification & format validation helpers. */
    static final class Policy {
        /** A counter after a restore: one more than it was, whatever the backup held (it's never in one). */
        static int nextRevision(Object before) {
            return (before instanceof Integer ? (Integer) before : 0) + 1;
        }

        private Policy() {}

        static boolean isSecretKey(String key) {
            return key != null && SECRET_KEYS.contains(key);
        }

        static boolean isTransientKey(String key) {
            if (key == null || key.isEmpty()) return true;
            if (TRANSIENT_KEYS.contains(key)) return true;
            return key.startsWith("last_") || key.startsWith("count_") || key.startsWith("sleep_");
        }

        static boolean shouldExportSharedKey(String key, boolean includeSecrets) {
            if (isTransientKey(key)) return false;
            if (!includeSecrets && isSecretKey(key)) return false;
            return true;
        }

        /**
         * The Settings navigation position belongs to this session, even in an older or hand-edited backup. So does
         * what this TV last heard from GitHub (the update keys, "upd_"): a backup never has them, and one that does
         * (edited, or older) can't make Home offer a version GitHub didn't (Codex, RC5). So does the screensaver this TV
         * had before Vesper's (1.7.0): it's a command for this TV's shell later.
         */
        static boolean shouldRestoreKey(String key) {
            return key != null && !SettingsActivity.P_LAST_PAGE.equals(key) && !key.startsWith("upd_")
                    && !SettingsActivity.P_HIDE_SETUP.equals(key) && !SettingsActivity.P_DREAM_BEFORE.equals(key)
                    && !SettingsActivity.P_DREAM_WAS_OFF.equals(key)
                    && !U.P_HDMI_LAST.equals(key) && !U.P_NIGHT_DIM.equals(key) // this TV's own too (1.9.1)
                    && !U.P_CW_SHARED.equals(key) && !U.P_NO_KEYS.equals(key); // (1.9.2)
        }

        /**
         * This TV's own switches and records a restore leaves as they are: never in a backup, and not cleared by one.
         * 1.6.1: the setup checklist, hidden or not. 1.7.0: the screensaver it had before Vesper's, and whether it was
         * off, so "give it back" still can after a restore. 1.9.1: the input picked last, and Night dim's end (a restore
         * at night doesn't make the TV bright). 1.9.2: which players here share what you're watching, and the fix for
         * holding Volume.
         */
        static final String[] KEPT_ON_RESTORE = {SettingsActivity.P_HIDE_SETUP,
                SettingsActivity.P_DREAM_BEFORE, SettingsActivity.P_DREAM_WAS_OFF, U.P_HDMI_LAST, U.P_NIGHT_DIM,
                U.P_NO_KEYS, U.P_CW_SHARED};

        /**
         * Where a city picked by hand is (wx_lat, wx_lon, wx_cc) is part of that setting, so a backup keeps it.
         * The same keys are only a cache for an automatic location and stay out.
         */
        static boolean shouldExportSharedKey(String key, boolean includeSecrets, boolean manualCity) {
            if (manualCity && MANUAL_CITY_KEYS.contains(key)) return true;
            return shouldExportSharedKey(key, includeSecrets);
        }

        /** The value type a key must have, from its personal-key list; null when only the TV's own value can tell. */
        static String expectedType(String key) {
            // Optional settings may never have been written on this TV. Their stored value cannot tell us
            // their type then; accepting a different backup type would make the next typed getter crash.
            if (key == null) return null;
            switch (key) {
                case "ambient_art": case "ambient_clock": case "apps_first": case "art_colours":
                case "auto_upd_check": case "bright_svc": case "cinema_dock": case "clock_24h": case "clock_date":
                case "evening": case "fy_on": case "guide_home_v1": case "hero_fill":
                case "hdmi_button": case "home_in_front": case "home_no_keys": case "intro_on": case "list_shelves": case "live_home": case "one_shelf": case "profile_wake": case "quiet_netflix": case "recently_opened": case "services_shelf":
                case "spot_mix_fy": case "temp_f": case "v41_artframe": case "v4_ambient_off":
                case "weather": case "wl_fy": case "wx_day": case "wx_manual": return "b";
                case "addons_rev": case "ambient_min": case "atmosphere": case "bedtime": case "dock_shape": case "edge": case "ui_size":
                case "hero_secs": case "icon_rev": case "pl_count": case "pl_guide_n":
                case "poster_labels": case "profile_rev": case "sleep_boots": case "sleep_mode": case "song_top":
                case "spot_batch_min": case "spot_min_rating": case "spot_refresh_min": case "spot_type":
                case "sun_rise_min": case "sun_set_min": case "wp_rev": case "wx_code":
                case "wx_rev": case "wx_temp": return "i";
                case "night_dim_until": case "pl_at": case "pl_guide_at": case "pl_guide_try": case "self_update_at":
                case "sleep_at": case "sleep_boot": case "sleep_end": case "sleep_skip": case "sleep_up": case "upd_checked_at":
                case "wx_lat": case "wx_loc_at": case "wx_lon": return "l";
                case "addon_shelf_side": case "addon_shelf_v1": case "addons_v1": case "cw_hidden_v1":
                case "cw_owners_v1": case "cw_shared_v1": case "opened_v1": case "apps_order": case "dock_order": case "fy_cache_v1": case "fy_hidden_v1":
                case "guide_cc": case "guide_last": case "guide_src": case "guide_srcf": case "hdmi_last_input":
                case "fill_off": case "icon_pack": case "last_seen_ver": case "live_opens": case "name": case "nextdns_id":
                case "nextdns_key": case "nuvio_pkg": case "pl_err": case "pl_fp":
                case "pl_guide_err": case "pl_guide_fp": case "pl_guide_url": case "pl_prev_cc":
                case "pl_url": case "player_pkg": case "profile_active": case "profiles_v1":
                case "recent_searches_v1": case "remap_v1": case "settings_page": case "collections_v1": case "sleep_label": case "spot_batch_key": case "spot_cur_keys":
                case "spot_prev_keys": case "theme": case "tmdb_key": case "tmdb_lang":
                case "tmdb_region": case "tmdb_region2": case "upd_apk_sha": case "upd_apk_url": case "upd_latest": case "upd_offered":
                case "wall_mode": case "watchlist_v1": case "wx_cc": case "wx_city": case "wx_fail": return "s";
                case "cw_seen_v1": case "guide_fav": return "ss";
            }
            if (key.startsWith("hide_") || key.startsWith("pin_") || key.startsWith("svc_hide_") || key.startsWith("svc_pin_")) return "b";
            if (key.startsWith("cat_") || key.startsWith("guide_cat_") || key.startsWith("guide_lang_")) return "s";
            if (key.startsWith("last_")) return "l";
            if (key.startsWith("count_")) return "i";
            if (U.P_PROFILES.equals(key) || U.P_PROFILE_ACTIVE.equals(key)) return "s";
            // shared settings new in 1.5.0: a TV that never set them has no value to compare a backup's with
            if (Addons.P_LIST.equals(key) || IconPacks.P_PACK.equals(key)) return "s";
            if (U.P_LIVE_HOME.equals(key)) return "b";
            for (String k : Profiles.PERSONAL_STRINGS) if (k.equals(key)) return "s";
            for (String k : Profiles.PERSONAL_BOOLEANS) if (k.equals(key)) return "b";
            for (String k : Profiles.PERSONAL_INTS) if (k.equals(key)) return "i";
            for (String k : Profiles.PERSONAL_STRING_SETS) if (k.equals(key)) return "ss";
            return null;
        }

        /** The backup type tag of a value the TV holds now, or null. */
        static String typeOf(Object current) {
            if (current instanceof String) return "s";
            if (current instanceof Boolean) return "b";
            if (current instanceof Integer) return "i";
            if (current instanceof Long) return "l";
            if (current instanceof Float) return "f";
            if (current instanceof Set) return "ss";
            return null;
        }

        /**
         * Whether a key may be restored with this type: its listed type if it has one, else the type of the value
         * the TV has now. A wrong type would make Android's typed getters throw, and Home crash, on every start.
         */
        static boolean typeFits(String key, String t, Object current) {
            String want = expectedType(key);
            if (want == null) want = typeOf(current);
            return want == null || want.equals(t);
        }

        /** Whether a parsed JSON value is what the type tag says (numbers may come back as Integer, Long or Double). */
        static boolean valueFits(String t, Object v) {
            if (t == null || v == null) return false;
            switch (t) {
                case "s": return v instanceof String;
                case "b": return v instanceof Boolean;
                case "i": return isWhole(v) && ((Number) v).doubleValue() >= Integer.MIN_VALUE
                        && ((Number) v).doubleValue() <= Integer.MAX_VALUE;
                case "l": return isWhole(v);
                case "f": return v instanceof Number && !Double.isNaN(((Number) v).doubleValue());
                case "ss": return v instanceof JSONArray;
                default: return false;
            }
        }

        private static boolean isWhole(Object v) {
            if (v instanceof Integer || v instanceof Long) return true;
            if (!(v instanceof Number)) return false;
            double d = ((Number) v).doubleValue();
            return !Double.isNaN(d) && !Double.isInfinite(d) && d == Math.rint(d);
        }

        static boolean isValidHeader(String format, int version) {
            return FORMAT.equals(format) && version == VERSION;
        }
    }

    /** Largest avatar photo carried in a backup: a 512 px PNG is at most ~1 MB, so every photo fits. */
    static final int MAX_PHOTO_BYTES = 2 * 1024 * 1024;

    /** Exports shared preferences, all profile stores, and local avatar PNGs into one JSON string. */
    static String exportJson(Context c, boolean includeSecrets) throws Exception {
        return exportJson(c, includeSecrets, null);
    }

    /**
     * As above; with secrets and a passphrase, the secrets leave the readable settings and go in a part sealed with
     * that passphrase (see {@link Seal}). A Vesper before 1.6.0 restores such a backup without them, and keeps the
     * TV's own, as it does with a backup made without secrets.
     */
    static String exportJson(Context c, boolean includeSecrets, char[] passphrase) throws Exception {
        JSONObject root;
        // Under the Profiles lock (as Profiles' own edits): the phone page runs this on its server thread, and a
        // switch on the TV halfway through would mix two profiles' data.
        synchronized (Profiles.class) {
            root = exportLocked(c, includeSecrets);
        }
        // Outside the lock: making the key takes a moment, and a profile switch shouldn't wait for it.
        if (includeSecrets && passphrase != null && passphrase.length > 0) seal(root, passphrase);
        return root.toString(2);
    }

    /** Moves the secrets out of the readable settings into the sealed part; nothing to seal leaves it as it is. */
    private static void seal(JSONObject root, char[] passphrase) throws Exception {
        JSONObject shared = root.getJSONObject("shared");
        JSONObject secrets = new JSONObject();
        for (String k : SECRET_KEYS) {
            if (!shared.has(k)) continue;
            secrets.put(k, shared.get(k));
            shared.remove(k);
        }
        if (secrets.length() == 0) return;
        Seal.Box b = Seal.seal(secrets.toString(), passphrase, new java.security.SecureRandom());
        JSONObject box = new JSONObject();
        box.put("kdf", Seal.KDF);
        box.put("cipher", Seal.CIPHER);
        box.put("iterations", b.iterations);
        box.put("salt", b.salt);
        box.put("iv", b.iv);
        box.put("data", b.data);
        root.put("sealed", box);
    }

    private static JSONObject exportLocked(Context c, boolean includeSecrets) throws Exception {
        Profiles.snapshotActive(c);
        SharedPreferences home = U.prefs(c);

        JSONObject root = new JSONObject();
        root.put("format", FORMAT);
        root.put("version", VERSION);
        root.put("appVersion", Updater.currentVersion(c));
        root.put("exportedAt", System.currentTimeMillis());
        root.put("includesSecrets", includeSecrets);

        JSONObject shared = new JSONObject();
        Map<String, ?> all = home.getAll();
        boolean manualCity = Boolean.TRUE.equals(all.get("wx_manual"));
        for (Map.Entry<String, ?> e : all.entrySet()) {
            String k = e.getKey();
            if (!Policy.shouldExportSharedKey(k, includeSecrets, manualCity)) continue;
            putTypedValue(shared, k, e.getValue());
        }
        root.put("shared", shared);

        JSONObject profStores = new JSONObject();
        JSONObject avatars = new JSONObject();
        for (Profiles.Profile p : Profiles.list(c)) {
            SharedPreferences sp = Profiles.profilePrefs(c, p.id);
            JSONObject po = new JSONObject();
            for (Map.Entry<String, ?> e : sp.getAll().entrySet()) {
                putTypedValue(po, e.getKey(), e.getValue());
            }
            profStores.put(p.id, po);
            if (p.hasPhoto()) {
                byte[] png = AvatarArt.photoBytes(c, p.id);
                if (png != null && png.length > 0 && png.length <= MAX_PHOTO_BYTES) {
                    avatars.put(p.id, Base64.encodeToString(png, Base64.NO_WRAP));
                }
            }
        }
        root.put("profileStores", profStores);
        if (avatars.length() > 0) root.put("avatars", avatars);
        return root;
    }

    /**
     * Validates and restores a JSON backup. Preserves existing secrets on the TV when the backup
     * does not contain them. Returns a human-readable summary or throws on invalid backup files.
     */
    static String restoreJson(Context c, String rawJson) throws Exception {
        return restoreJson(c, rawJson, null);
    }

    /**
     * As above, for a backup whose secrets may be sealed: they're opened with the passphrase and checked with the rest
     * before anything on the TV changes. No passphrase for a sealed backup throws {@link Seal.NeedsPassphrase}, a wrong
     * one {@link Seal.WrongPassphrase}; either way the TV keeps everything it has.
     */
    static String restoreJson(Context c, String rawJson, char[] passphrase) throws Exception {
        if (rawJson == null || rawJson.trim().isEmpty()) throw new IllegalArgumentException(Tr.s(R.string.bk_empty));
        JSONObject root = new JSONObject(rawJson);
        if (!Policy.isValidHeader(root.optString("format", ""), root.optInt("version", 0))) {
            throw new IllegalArgumentException(Tr.s(R.string.bk_not_vesper));
        }
        JSONObject shared = root.optJSONObject("shared");
        if (shared == null) throw new IllegalArgumentException(Tr.s(R.string.bk_no_settings));
        if (root.has("sealed")) unseal(root.opt("sealed"), shared, passphrase); // before the lock: see exportJson
        int count;
        synchronized (Profiles.class) { // see exportJson
            validate(c, root, shared); // all of it, before anything on the TV is cleared
            count = restoreLocked(c, root, shared);
        }
        Streaming.clearMemCache(); // outside the lock, as in Profiles.switchTo
        return count > 1 ? Tr.n(R.plurals.bk_restored_profiles, count) : Tr.s(R.string.bk_restored);
    }

    /** The backup is damaged: in the TV's language at the moment it's said. */
    private static String damaged() {
        return Tr.s(R.string.bk_damaged);
    }

    /** Opens the sealed secrets into {@code shared}, where validate checks them like every other value. */
    private static void unseal(Object raw, JSONObject shared, char[] passphrase) throws Exception {
        if (!(raw instanceof JSONObject)) throw new IllegalArgumentException(damaged());
        JSONObject box = (JSONObject) raw;
        if (!Seal.KDF.equals(box.optString("kdf", "")) || !Seal.CIPHER.equals(box.optString("cipher", ""))) {
            throw new IllegalArgumentException(Tr.s(R.string.bk_unknown_lock));
        }
        if (passphrase == null || passphrase.length == 0) throw new Seal.NeedsPassphrase();
        String plain = Seal.open(new Seal.Box(box.optInt("iterations", 0), box.optString("salt", ""),
                box.optString("iv", ""), box.optString("data", "")), passphrase);
        JSONObject secrets;
        try {
            secrets = new JSONObject(plain);
        } catch (Throwable t) {
            throw new IllegalArgumentException(damaged());
        }
        for (Iterator<String> it = secrets.keys(); it.hasNext(); ) {
            String k = it.next();
            // only secrets belong there, and none may also be in the readable settings
            if (!Policy.isSecretKey(k) || shared.has(k)) throw new IllegalArgumentException(damaged());
            shared.put(k, secrets.get(k));
        }
    }

    /**
     * Seals a backup's secrets (TMDB key, NextDNS key, playlist and add-on links) with a passphrase the user picks:
     * PBKDF2-HMAC-SHA256 with a random salt makes the key, AES-256-GCM with a random IV encrypts. The header values
     * are bound to the ciphertext, so changing any of them fails like a wrong passphrase. Only the JDK's own crypto;
     * plain Java, for the host checks. The passphrase and the opened secrets are never logged.
     */
    static final class Seal {
        private Seal() {}

        static final String KDF = "PBKDF2WithHmacSHA256", CIPHER = "AES/GCM/NoPadding";
        /** Iterations for a new backup; a backup says how many it used. */
        static final int ITERATIONS = 310_000;
        /**
         * What a backup may ask for: fewer is too weak to be ours; more than about three times a new backup's would
         * keep a slow TV busy far too long for a file that may have been changed (2,000,000 until 1.6.0-beta.3).
         */
        static final int MIN_ITERATIONS = 100_000, MAX_ITERATIONS = 1_000_000;
        /** The most base64 a sealed part may hold (about 768 KB sealed): keys and links take a few KB. */
        static final int MAX_SEALED_CHARS = 1 << 20;
        /** One key worked out at a time, so overlapping requests from the phone can't each keep a core busy. */
        private static final Object WORK = new Object();
        static final int SALT_BYTES = 16, IV_BYTES = 12, TAG_BITS = 128, KEY_BITS = 256;
        /** Shortest and longest passphrase the phone page takes. */
        static final int MIN_PASSPHRASE = 8, MAX_PASSPHRASE = 256;

        /** A sealed backup restored without its passphrase. */
        static final class NeedsPassphrase extends Exception {
            NeedsPassphrase() {
                super(Tr.s(R.string.bk_needs_passphrase));
            }
        }

        /** A wrong passphrase, or a sealed part that was changed or cut short: either way nothing can be opened. */
        static final class WrongPassphrase extends Exception {
            WrongPassphrase() {
                super(Tr.s(R.string.bk_wrong_passphrase));
            }
        }

        /** A sealed part as stored in the backup: all base64 except the iteration count. */
        static final class Box {
            final int iterations;
            final String salt, iv, data;

            Box(int iterations, String salt, String iv, String data) {
                this.iterations = iterations;
                this.salt = salt;
                this.iv = iv;
                this.data = data;
            }
        }

        /** Whether a passphrase can seal a backup (spaces count; nothing is trimmed). */
        static boolean acceptable(char[] pass) {
            return pass != null && pass.length >= MIN_PASSPHRASE && pass.length <= MAX_PASSPHRASE;
        }

        static Box seal(String plain, char[] pass, java.security.SecureRandom rnd) throws java.security.GeneralSecurityException {
            return seal(plain, pass, rnd, ITERATIONS);
        }

        static Box seal(String plain, char[] pass, java.security.SecureRandom rnd, int iterations)
                throws java.security.GeneralSecurityException {
            if (!acceptable(pass)) throw new IllegalArgumentException(Tr.s(R.string.bk_passphrase_length, 8, 256));
            byte[] salt = new byte[SALT_BYTES], iv = new byte[IV_BYTES];
            rnd.nextBytes(salt);
            rnd.nextBytes(iv);
            byte[] key;
            synchronized (WORK) {
                key = key(pass, salt, iterations);
            }
            try {
                javax.crypto.Cipher c = javax.crypto.Cipher.getInstance(CIPHER);
                c.init(javax.crypto.Cipher.ENCRYPT_MODE, new javax.crypto.spec.SecretKeySpec(key, "AES"),
                        new javax.crypto.spec.GCMParameterSpec(TAG_BITS, iv));
                c.updateAAD(aad(iterations, salt, iv));
                byte[] out = c.doFinal(plain.getBytes(StandardCharsets.UTF_8));
                java.util.Base64.Encoder b = java.util.Base64.getEncoder();
                return new Box(iterations, b.encodeToString(salt), b.encodeToString(iv), b.encodeToString(out));
            } finally {
                Arrays.fill(key, (byte) 0);
            }
        }

        /** The sealed text, or WrongPassphrase; IllegalArgumentException when the part isn't one of ours at all. */
        static String open(Box box, char[] pass) throws WrongPassphrase {
            String damaged = Tr.s(R.string.bk_lock_damaged);
            if (box == null || box.iterations < MIN_ITERATIONS || box.iterations > MAX_ITERATIONS) {
                throw new IllegalArgumentException(damaged);
            }
            // sizes first, before anything is decoded (1.6.0-beta.3)
            if (box.salt == null || box.iv == null || box.data == null || box.salt.length() != base64Chars(SALT_BYTES)
                    || box.iv.length() != base64Chars(IV_BYTES) || box.data.length() > MAX_SEALED_CHARS) {
                throw new IllegalArgumentException(damaged);
            }
            byte[] salt, iv, data;
            try {
                java.util.Base64.Decoder d = java.util.Base64.getDecoder();
                salt = d.decode(box.salt);
                iv = d.decode(box.iv);
                data = d.decode(box.data);
            } catch (RuntimeException e) {
                throw new IllegalArgumentException(damaged);
            }
            if (salt.length != SALT_BYTES || iv.length != IV_BYTES || data.length < TAG_BITS / 8) {
                throw new IllegalArgumentException(damaged);
            }
            if (pass == null || pass.length == 0 || pass.length > MAX_PASSPHRASE) throw new WrongPassphrase();
            byte[] key = null;
            try {
                synchronized (WORK) {
                    key = key(pass, salt, box.iterations);
                }
                javax.crypto.Cipher c = javax.crypto.Cipher.getInstance(CIPHER);
                c.init(javax.crypto.Cipher.DECRYPT_MODE, new javax.crypto.spec.SecretKeySpec(key, "AES"),
                        new javax.crypto.spec.GCMParameterSpec(TAG_BITS, iv));
                c.updateAAD(aad(box.iterations, salt, iv));
                return new String(c.doFinal(data), StandardCharsets.UTF_8);
            } catch (java.security.GeneralSecurityException e) {
                throw new WrongPassphrase(); // AEADBadTagException: the tag didn't match
            } finally {
                if (key != null) Arrays.fill(key, (byte) 0);
            }
        }

        /** Length of {@code bytes} in padded base64, as {@link #seal} writes it. */
        static int base64Chars(int bytes) {
            return (bytes + 2) / 3 * 4;
        }

        private static byte[] key(char[] pass, byte[] salt, int iterations) throws java.security.GeneralSecurityException {
            javax.crypto.spec.PBEKeySpec spec = new javax.crypto.spec.PBEKeySpec(pass, salt, iterations, KEY_BITS);
            try {
                return javax.crypto.SecretKeyFactory.getInstance(KDF).generateSecret(spec).getEncoded();
            } finally {
                spec.clearPassword();
            }
        }

        private static byte[] aad(int iterations, byte[] salt, byte[] iv) {
            java.util.Base64.Encoder b = java.util.Base64.getEncoder();
            return ("vesper-home-backup/seal/1/" + KDF + "/" + iterations + "/" + b.encodeToString(salt) + "/"
                    + b.encodeToString(iv)).getBytes(StandardCharsets.UTF_8);
        }
    }

    /**
     * Checks the whole backup before a restore clears anything: every value well-formed and of the type the TV
     * reads it as, a settings store for every profile in the backup's profile list, and readable avatar photos.
     * Throws (and the TV keeps everything it has) on the first problem.
     */
    private static void validate(Context c, JSONObject root, JSONObject shared) {
        Map<String, ?> current = U.prefs(c).getAll();
        checkStore(shared, current);
        Object psRaw = root.opt("profileStores");
        if (psRaw != null && !(psRaw instanceof JSONObject)) throw new IllegalArgumentException(damaged());
        JSONObject stores = (JSONObject) psRaw;
        if (stores != null) {
            for (Iterator<String> it = stores.keys(); it.hasNext(); ) {
                String pid = it.next();
                Object store = stores.opt(pid);
                if (!Profiles.Model.isValidId(pid) || !(store instanceof JSONObject)) throw new IllegalArgumentException(damaged());
                checkStore((JSONObject) store, current);
            }
        }
        // Each profile the backup lists must come with its own store, or restoring would wipe its Watchlist.
        JSONObject listBox = shared.optJSONObject(U.P_PROFILES);
        String listRaw = listBox != null ? listBox.optString("v", "") : "";
        for (Profiles.Profile p : Profiles.Model.parse(listRaw, null)) {
            if (stores == null || !(stores.opt(p.id) instanceof JSONObject)) throw new IllegalArgumentException(damaged());
        }
        Object avRaw = root.opt("avatars");
        if (avRaw != null && !(avRaw instanceof JSONObject)) throw new IllegalArgumentException(damaged());
        JSONObject avatars = (JSONObject) avRaw;
        if (avatars != null) {
            for (Iterator<String> it = avatars.keys(); it.hasNext(); ) {
                String pid = it.next();
                Object b64 = avatars.opt(pid);
                if (!Profiles.Model.isValidId(pid) || !(b64 instanceof String)) throw new IllegalArgumentException(damaged());
                byte[] png;
                try {
                    png = Base64.decode((String) b64, Base64.DEFAULT);
                } catch (Throwable t) {
                    throw new IllegalArgumentException(damaged());
                }
                if (png == null || png.length == 0 || png.length > MAX_PHOTO_BYTES) throw new IllegalArgumentException(damaged());
            }
        }
    }

    private static void checkStore(JSONObject store, Map<String, ?> current) {
        for (Iterator<String> it = store.keys(); it.hasNext(); ) {
            String k = it.next();
            JSONObject box = store.optJSONObject(k);
            if (box == null) throw new IllegalArgumentException(damaged());
            String t = box.optString("t", "");
            Object v = box.opt("v");
            if (!Policy.valueFits(t, v) || !Policy.typeFits(k, t, current.get(k))) throw new IllegalArgumentException(damaged());
            if (k.equals(Folders.P_FILE) && ((String) v).length() > Folders.MAX_RAW) throw new IllegalArgumentException(damaged());
            if ("ss".equals(t)) {
                JSONArray a = (JSONArray) v;
                for (int i = 0; i < a.length(); i++) {
                    if (!(a.opt(i) instanceof String)) throw new IllegalArgumentException(damaged());
                }
            }
        }
    }

    private static volatile int restores;

    /** Goes up at the start and the end of each restore, so Home reloads everything even when the active profile
     *  stays the same: the first change Home sees mid-restore, and again (from onResume) once it is all written. */
    static int restoreGeneration() { return restores; }

    private static int restoreLocked(Context c, JSONObject root, JSONObject shared) {
        restores++; // before the first write: Home may see the first changed key while this is still running
        // Snapshot existing secrets so a secret-free backup never wipes the TV's TMDB key or playlist.
        SharedPreferences home = U.prefs(c);
        Map<String, ?> prevAll = home.getAll();

        // Clear old inactive profile stores first.
        for (Profiles.Profile old : Profiles.list(c)) {
            Profiles.profilePrefs(c, old.id).edit().clear().commit();
            AvatarArt.clearPhoto(c, old.id);
        }

        // Restore shared prefs (keeping existing secrets if backup doesn't include them).
        SharedPreferences.Editor hed = home.edit();
        hed.clear();
        for (String sec : SECRET_KEYS) {
            if (!shared.has(sec) && prevAll.containsKey(sec)) {
                Object v = prevAll.get(sec);
                if (v instanceof String) hed.putString(sec, (String) v);
            }
        }
        for (String k : Policy.KEPT_ON_RESTORE) {
            Object v = prevAll.get(k);
            if (v instanceof Boolean) hed.putBoolean(k, (Boolean) v);
            else if (v instanceof String) hed.putString(k, (String) v);
            else if (v instanceof Long) hed.putLong(k, (Long) v);
        }
        applyTypedObject(shared, hed);

        // Restore per-profile stores
        JSONObject profStores = root.optJSONObject("profileStores");
        if (profStores != null) {
            for (Iterator<String> it = profStores.keys(); it.hasNext(); ) {
                String pid = it.next();
                if (!Profiles.Model.isValidId(pid)) continue;
                JSONObject po = profStores.optJSONObject(pid);
                if (po == null) continue;
                SharedPreferences.Editor ped = Profiles.profilePrefs(c, pid).edit();
                ped.clear();
                applyTypedObject(po, ped);
                ped.commit();
            }
        }

        // Restore avatar PNGs
        JSONObject avatars = root.optJSONObject("avatars");
        if (avatars != null) {
            for (Iterator<String> it = avatars.keys(); it.hasNext(); ) {
                String pid = it.next();
                if (!Profiles.Model.isValidId(pid)) continue;
                String b64 = avatars.optString(pid, "");
                if (!b64.isEmpty()) {
                    try {
                        byte[] bytes = Base64.decode(b64, Base64.DEFAULT);
                        AvatarArt.savePhoto(c, pid, bytes);
                    } catch (Throwable ignored) {}
                }
            }
        }

        // Apply restored active profile's personal store into "home" and bump revision counters.
        hed.putInt(U.P_PROFILE_REV, ((prevAll.get(U.P_PROFILE_REV) instanceof Integer) ? (Integer) prevAll.get(U.P_PROFILE_REV) : 0) + 1);
        hed.putInt(U.P_ICON_REV, ((prevAll.get(U.P_ICON_REV) instanceof Integer) ? (Integer) prevAll.get(U.P_ICON_REV) : 0) + 1);
        // The add-on list may be another one now: its counter (never in a backup) goes up too, so a TV guide left
        // open on a removed add-on's channels lets them go.
        hed.putInt(Addons.P_REV, Policy.nextRevision(prevAll.get(Addons.P_REV)));
        hed.commit();

        // The restored active profile's own store wins for its personal keys, as on a profile switch: a key its
        // store doesn't have goes back to its default. Only when the backup has that store.
        String activeId = Profiles.activeId(c);
        if (profStores != null && profStores.optJSONObject(activeId) != null) {
            SharedPreferences.Editor aed = home.edit();
            Profiles.writePersonal(Profiles.profilePrefs(c, activeId), aed);
            aed.putInt(U.P_PROFILE_REV, home.getInt(U.P_PROFILE_REV, 0) + 1);
            aed.commit();
        }
        restores++;
        Sleep.arm(c); // a Bedtime from the backup counts from now, not from the next time Home opens
        return Profiles.list(c).size();
    }

    private static void putTypedValue(JSONObject dst, String key, Object val) throws Exception {
        if (val == null) return;
        JSONObject box = new JSONObject();
        if (val instanceof String) {
            box.put("t", "s"); box.put("v", val);
        } else if (val instanceof Boolean) {
            box.put("t", "b"); box.put("v", val);
        } else if (val instanceof Integer) {
            box.put("t", "i"); box.put("v", val);
        } else if (val instanceof Long) {
            box.put("t", "l"); box.put("v", val);
        } else if (val instanceof Float) {
            box.put("t", "f"); box.put("v", ((Float) val).doubleValue());
        } else if (val instanceof Set) {
            JSONArray a = new JSONArray();
            for (Object item : (Set<?>) val) if (item != null) a.put(item.toString());
            box.put("t", "ss"); box.put("v", a);
        } else {
            return;
        }
        dst.put(key, box);
    }

    private static void applyTypedObject(JSONObject src, SharedPreferences.Editor ed) {
        for (Iterator<String> it = src.keys(); it.hasNext(); ) {
            String k = it.next();
            if (!Policy.shouldRestoreKey(k)) continue;
            JSONObject box = src.optJSONObject(k);
            if (box == null) continue;
            String t = box.optString("t", "");
            switch (t) {
                case "s": ed.putString(k, box.optString("v", "")); break;
                case "b": ed.putBoolean(k, box.optBoolean("v", false)); break;
                case "i": ed.putInt(k, box.optInt("v", 0)); break;
                case "l": ed.putLong(k, box.optLong("v", 0L)); break;
                case "f": ed.putFloat(k, (float) box.optDouble("v", 0.0)); break;
                case "ss": {
                    JSONArray a = box.optJSONArray("v");
                    Set<String> set = new HashSet<>();
                    if (a != null) for (int i = 0; i < a.length(); i++) set.add(a.optString(i, ""));
                    ed.putStringSet(k, set);
                    break;
                }
                default: break;
            }
        }
    }
}
