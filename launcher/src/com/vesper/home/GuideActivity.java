package com.vesper.home;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Full-screen TV guide for the Nuvio Live TV addon: a TiviMate-style grid (channels down the side,
 * time across), a live preview, full-screen playback with channel zapping and a see-through guide,
 * and a jump back to the channel's page in Nuvio. Opened from Nuvio's "TV GUIDE" link
 * (vesper://guide?cc=..&ch=..&src=..) or from the Live TV tile on the home screen.
 */
public class GuideActivity extends Activity {
    private static final String TAG = "VesperGuide";

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (U.isNetflixButton(e)) return true;
        return super.dispatchKeyEvent(e);
    }
    static final String P_SRC = "guide_src", P_FAV = "guide_fav", P_LAST = "guide_last", P_CAT = "guide_cat", P_LANG = "guide_lang", P_CC = "guide_cc", P_SRC_F = "guide_srcf";
    static final Map<String, String> SOURCES = new LinkedHashMap<>();
    static {
        String[] l = {Playlist.SRC, "", "samsung","Samsung TV Plus","pluto","Pluto TV","roku","Roku Channel","freetv","Free-TV",
                "validated","","online","","iptv","iptv-org"}; // my, validated and online: srcName says what they are, in the TV's language
        for (int i = 0; i < l.length; i += 2) SOURCES.put(l[i], l[i + 1]);
    }
    /** Your Live TV addon link (set during setup); empty until then. */
    static final String DEFAULT_SRC = "";
    static final String RAW = "https://raw.githubusercontent.com/jyotiprakash101/nuvio-livetv/data/";

    static String src(Context c) { return U.prefs(c).getString(P_SRC, DEFAULT_SRC); }

    /** Countries configured in your Live TV addon's settings (the link's last part is its base64url JSON config). */
    static List<String> configuredCountries(Context c) {
        List<String> out = new ArrayList<>();
        try {
            String seg = Uri.parse(src(c)).getLastPathSegment();
            if (TextUtils.isEmpty(seg)) return out;
            byte[] b = android.util.Base64.decode(seg, android.util.Base64.URL_SAFE | android.util.Base64.NO_WRAP);
            JSONArray cc = new JSONObject(new String(b, StandardCharsets.UTF_8)).optJSONArray("cc");
            if (cc != null) for (int i = 0; i < cc.length(); i++) {
                String v = cc.optString(i, null);
                if (!TextUtils.isEmpty(v)) out.add(v.toLowerCase(Locale.ROOT));
            }
        } catch (Throwable ignored) {}
        return out;
    }

    /** First country in your Live TV addon's settings. */
    static String firstCountry(Context c) {
        List<String> list = configuredCountries(c);
        return list.isEmpty() ? null : list.get(0);
    }

    /** Lightweight "On Now" snapshot for the home screen Live TV hero preview. */
    static final class LiveNow {
        final String channel, program, category, nextProgram, alsoLive;
        final long startSec, endSec;
        /** "cc:id" of the channel on now, its stream links, and up to three other live channels as {name, logo}. */
        String chKey;
        /** For a channel from your playlist: {@link Playlist#id} of that playlist, so Home can tell it was removed. */
        String plId;
        JSONArray streams;
        final List<String[]> others = new ArrayList<>();

        LiveNow(String channel, String program, String category, String nextProgram, String alsoLive, long startSec, long endSec) {
            this.channel = channel;
            this.program = program;
            this.category = category;
            this.nextProgram = nextProgram;
            this.alsoLive = alsoLive;
            this.startSec = startSec;
            this.endSec = endSec;
        }

        boolean isCurrent() {
            long now = System.currentTimeMillis() / 1000;
            return !TextUtils.isEmpty(program) && endSec > now;
        }

        float progress() {
            long now = System.currentTimeMillis() / 1000;
            if (endSec <= startSec) return 0f;
            return Math.max(0.02f, Math.min(1f, (now - startSec) / (float) (endSec - startSec)));
        }

        String titleLine() {
            if (TextUtils.isEmpty(channel)) return program;
            if (!TextUtils.isEmpty(program) && program.toLowerCase(Locale.ROOT).startsWith(channel.toLowerCase(Locale.ROOT))) return program;
            return channel + " \u2014 " + program;
        }

        String subtitleLine() {
            StringBuilder sb = new StringBuilder();
            if (!TextUtils.isEmpty(category)) sb.append(category);
            if (!TextUtils.isEmpty(alsoLive)) {
                if (sb.length() > 0) sb.append("  \u00b7  ");
                sb.append(Tr.s(R.string.gd_also_live_on, alsoLive));
            }
            return sb.length() > 0 ? sb.toString() : Tr.s(R.string.gd_press_ok_guide);
        }

        /** Category plus "Also live" when the other channels are shown as chips beside it. */
        String subtitleShort() {
            if (others.isEmpty()) return subtitleLine();
            return TextUtils.isEmpty(category) ? Tr.s(R.string.gd_also_live) : category + "  \u00b7  " + Tr.s(R.string.gd_also_live);
        }

        String remainingLine() {
            long now = System.currentTimeMillis() / 1000;
            long left = Math.max(1, (endSec - now + 30) / 60);
            String s = Tr.n(R.plurals.gd_min_left, (int) left);
            if (!TextUtils.isEmpty(nextProgram)) s += "  \u00b7  " + Tr.s(R.string.gd_up_next, nextProgram);
            return s;
        }
    }

    /** Loads the best currently airing program for the home screen preview (call on background thread). */
    static LiveNow loadOnNow(Context c) {
        try {
            SharedPreferences p = U.prefs(c);
            // the guide was last on your playlist: what's on there (nothing when it has no guide)
            if (Playlist.CC.equals(p.getString(P_CC, null)) && Playlist.configured(c)) return playlistOnNow(c, p);
            String cc = firstCountry(c);
            // the guide was last on a Stremio add-on: its schedules come one channel at a time, so Home shows the
            // plain Live TV tile (or your Live TV addon's first country)
            if (TextUtils.isEmpty(cc) && Addons.isTvCc(p.getString(P_CC, null))) return null;
            if (TextUtils.isEmpty(cc)) cc = p.getString(P_CC, null);
            if (TextUtils.isEmpty(cc) || Playlist.CC.equals(cc)) cc = "in";
            File fc = new File(c.getCacheDir(), "guide_c_" + cc + ".json");
            File fn = new File(c.getCacheDir(), "guide_now_" + cc + ".json");
            long nowMs = System.currentTimeMillis();
            String chJson = null, nowJson = null;
            if (fc.exists() && nowMs - fc.lastModified() < 12L * 3600_000L) {
                chJson = new String(Files.readAllBytes(fc.toPath()), StandardCharsets.UTF_8);
            }
            if (fn.exists() && nowMs - fn.lastModified() < 10L * 60_000L) {
                nowJson = new String(Files.readAllBytes(fn.toPath()), StandardCharsets.UTF_8);
            }
            if (TextUtils.isEmpty(chJson)) {
                try {
                    chJson = Http.get(RAW + "c/" + cc + ".json");
                    if (!TextUtils.isEmpty(chJson)) write(fc, chJson);
                } catch (Throwable ignored) {
                    if (fc.exists()) chJson = new String(Files.readAllBytes(fc.toPath()), StandardCharsets.UTF_8);
                }
            }
            if (TextUtils.isEmpty(nowJson)) {
                try {
                    nowJson = Http.get(RAW + "now/" + cc + ".json");
                    if (!TextUtils.isEmpty(nowJson)) write(fn, nowJson);
                } catch (Throwable ignored) {
                    if (fn.exists()) nowJson = new String(Files.readAllBytes(fn.toPath()), StandardCharsets.UTF_8);
                }
            }
            if (TextUtils.isEmpty(chJson) || TextUtils.isEmpty(nowJson)) return null;

            JSONArray a = new JSONArray(chJson);
            JSONObject nowObj = new JSONObject(nowJson).optJSONObject("p");
            if (nowObj == null) return null;

            String lastKey = p.getString(P_LAST, null);
            Set<String> favSet = p.getStringSet(P_FAV, Collections.emptySet());
            long nowSec = nowMs / 1000;

            String bestCh = null, bestKey = null;
            JSONArray bestStreams = null;
            Map<String, String> logos = new HashMap<>();
            Prog bestCur = null, bestNext = null;
            int bestRank = -1;
            List<String> favOthers = new ArrayList<>();
            List<String> workOthers = new ArrayList<>();

            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null || o.optInt("x") == 1) continue;
                String id = o.optString("id", "");
                if (TextUtils.isEmpty(id)) continue;
                JSONArray pa = nowObj.optJSONArray(id);
                if (pa == null || pa.length() == 0) continue;
                List<Prog> progs = parseProgs(pa);
                Prog cur = null, next = null;
                for (Prog pr : progs) {
                    if (pr.s <= nowSec && pr.e > nowSec) cur = pr;
                    else if (pr.s > nowSec && next == null) next = pr;
                }
                if (cur == null || TextUtils.isEmpty(cur.t)) continue;
                String name = clean(o.optString("n", ""));
                if (TextUtils.isEmpty(name)) continue;
                String key = cc + ":" + id;
                boolean isLast = key.equals(lastKey);
                boolean isFav = favSet.contains(key);
                boolean works = o.optInt("v") == 1;
                boolean guide = o.optInt("g") == 1;
                int rank = isLast ? 4 : (isFav ? 3 : (works && guide ? 2 : (works ? 1 : 0)));
                if (rank > bestRank) {
                    bestRank = rank;
                    bestCh = name;
                    bestKey = key;
                    bestStreams = o.optJSONArray("s");
                    bestCur = cur;
                    bestNext = next;
                }
                String logo = o.optString("l", null);
                if (!TextUtils.isEmpty(logo)) logos.put(name, logo);
                if (isFav) favOthers.add(name);
                else if (works && guide) workOthers.add(name);
            }
            if (bestCur == null) return null;

            List<String> others = new ArrayList<>();
            for (String n : favOthers) if (!n.equals(bestCh) && !others.contains(n) && others.size() < 3) others.add(n);
            for (String n : workOthers) if (!n.equals(bestCh) && !others.contains(n) && others.size() < 3) others.add(n);
            String also = others.isEmpty() ? null : TextUtils.join(", ", others);
            LiveNow ln = new LiveNow(bestCh, bestCur.t, bestCur.cat, bestNext != null ? bestNext.t : null, also, bestCur.s, bestCur.e);
            ln.chKey = bestKey;
            ln.streams = bestStreams;
            for (String n : others) ln.others.add(new String[] {n, logos.get(n)});
            return ln;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /**
     * "On now" from your playlist and its guide; null (Home shows the plain Live TV tile) when nothing has a listing.
     * Reads only what's saved: a day-old list or guide is downloaded on the playlist thread, for next time.
     */
    private static LiveNow playlistOnNow(Context c, SharedPreferences p) {
        String plId = Playlist.id(c);
        PlaylistParser.Result r = Playlist.cached(c);
        Playlist.refreshLater(c);
        if (r == null) return null;
        Map<String, List<PlaylistParser.Prog>> g = Playlist.guide(c, r, false, false, true);
        if (g.isEmpty()) return null;
        String lastKey = p.getString(P_LAST, null);
        Set<String> favSet = p.getStringSet(P_FAV, Collections.emptySet());
        long nowSec = System.currentTimeMillis() / 1000;
        PlaylistParser.Entry best = null;
        String bestName = null;
        PlaylistParser.Prog bestCur = null, bestNext = null;
        int bestRank = -1;
        Map<String, String> logos = new HashMap<>();
        List<String> favOthers = new ArrayList<>(), guideOthers = new ArrayList<>();
        for (PlaylistParser.Entry e : r.channels) {
            List<PlaylistParser.Prog> l = g.get(PlaylistParser.guideKey(e));
            if (l == null || e.streams.isEmpty()) continue;
            PlaylistParser.Prog cur = null, next = null;
            for (PlaylistParser.Prog pr : l) {
                if (pr.s <= nowSec && pr.e > nowSec) cur = pr;
                else if (pr.s > nowSec && next == null) next = pr;
            }
            if (cur == null || TextUtils.isEmpty(cur.t)) continue;
            String name = clean(e.name);
            if (TextUtils.isEmpty(name)) name = e.name;
            String key = Playlist.CC + ":" + e.id;
            boolean isFav = favSet.contains(key);
            int rank = key.equals(lastKey) ? 2 : (isFav ? 1 : 0);
            if (rank > bestRank) { bestRank = rank; best = e; bestName = name; bestCur = cur; bestNext = next; }
            if (!TextUtils.isEmpty(e.logo)) logos.put(name, e.logo);
            if (isFav) favOthers.add(name);
            else if (guideOthers.size() < 4) guideOthers.add(name);
        }
        if (best == null) return null;
        List<String> others = new ArrayList<>();
        for (String n : favOthers) if (!n.equals(bestName) && !others.contains(n) && others.size() < 3) others.add(n);
        for (String n : guideOthers) if (!n.equals(bestName) && !others.contains(n) && others.size() < 3) others.add(n);
        LiveNow ln = new LiveNow(bestName, bestCur.t, bestCur.cat, bestNext != null ? bestNext.t : null,
                others.isEmpty() ? null : TextUtils.join(", ", others), bestCur.s, bestCur.e);
        ln.chKey = Playlist.CC + ":" + best.id;
        ln.plId = plId;
        JSONArray streams = new JSONArray();
        for (PlaylistParser.Stream s : best.streams) streams.put(streamJson(s));
        ln.streams = streams;
        for (String n : others) ln.others.add(new String[] {n, logos.get(n)});
        return ln;
    }

    // ------------------------------------------------------------------ logos

    private static final Map<Bitmap, Boolean> DARK_LOGOS = new java.util.WeakHashMap<>();

    /**
     * A dark logo on a see-through background (a black wordmark, say), which would vanish on the guide's dark
     * tiles. Colourful logos and logos on their own solid badge keep their colours.
     */
    static boolean darkLogo(Bitmap b) {
        if (b == null) return false;
        synchronized (DARK_LOGOS) {
            Boolean k = DARK_LOGOS.get(b);
            if (k != null) return k;
        }
        boolean dark = false;
        try {
            if (b.hasAlpha() && b.getWidth() >= 4 && b.getHeight() >= 4) {
                int w = b.getWidth() - 1, h = b.getHeight() - 1, clear = 0, total = 0, n = 0;
                long lum = 0;
                for (int y = 0; y < 16; y++)
                    for (int x = 0; x < 24; x++, total++) {
                        int px = b.getPixel(x * w / 23, y * h / 15), a = px >>> 24;
                        if (a <= 24) { clear++; continue; }
                        if (a < 140) continue;
                        lum += (((px >> 16) & 255) * 299 + ((px >> 8) & 255) * 587 + (px & 255) * 114) / 1000;
                        n++;
                    }
                dark = clear >= total * 0.25f && n > 0 && lum / n < 72;
            }
        } catch (RuntimeException ignored) {
            // a hardware bitmap can't be read: draw it as it is
        }
        synchronized (DARK_LOGOS) { DARK_LOGOS.put(b, dark); }
        return dark;
    }

    /** Sets a logo on an image view, as a white silhouette when it is dark on a see-through background. */
    static void showLogo(ImageView v, Bitmap b) {
        v.setImageBitmap(b);
        if (darkLogo(b)) v.setColorFilter(0xEBFFFFFF, android.graphics.PorterDuff.Mode.SRC_IN);
        else v.clearColorFilter();
    }

    /** "Omroep Brabant" -> "OB", "Cartoons" -> "CA": stands in for a missing logo. */
    static String monogram(String name) {
        StringBuilder sb = new StringBuilder();
        for (String w : (name == null ? "" : name).split("[^\\p{L}\\p{N}]+")) {
            if (w.isEmpty()) continue;
            sb.appendCodePoint(w.codePointAt(0));
            if (sb.length() >= 2) break;
        }
        if (sb.length() == 1 && name != null) {
            String w = name.replaceAll("[^\\p{L}\\p{N}]+", "");
            if (w.length() > 1) sb.appendCodePoint(w.codePointAt(w.offsetByCodePoints(0, 1)));
        }
        return sb.toString().toUpperCase(Locale.getDefault());
    }

    // ------------------------------------------------------------------ data

    static final class Prog {
        long s, e; String t, img, desc, sub, cat;
    }

    static final class Ch {
        String cc, id, name, logo; String[] cats = new String[0], langs = new String[0], srcs = new String[0];
        boolean works;
        JSONArray streams; boolean guide; int num;
        List<Prog> progs = new ArrayList<>();
        boolean full; // full schedule (with descriptions) loaded
        long fullAt;  // when the full schedule was fetched
        String epgKey; // My playlist: where its programmes are in the playlist's guide
        // A Stremio add-on's channel: its add-on (the link stays in memory only), whether the add-on gives a schedule
        // and links, the add-on's own text about it, and when its links (which carry expiring tokens) were fetched
        String aoBase, about;
        boolean aoMeta, aoStream, loadingFull;
        long streamsAt, aoFailAt; // aoFailAt: when its schedule last failed for a passing reason (a busy add-on)
        String key() { return cc + ":" + id; }
    }

    private final List<Ch> all = new ArrayList<>();
    private final List<Ch> rows = new ArrayList<>();
    private final Map<String, String> catNames = new HashMap<>();
    private SharedPreferences prefs;
    private Set<String> favs = new HashSet<>();
    private String cat = "news", lang = "hin", country = "in", srcF = "working";
    private final Map<String, String[]> countries = new LinkedHashMap<>(); // cc -> {flag, name, channels, guide}
    /** TV channel lists of your Stremio add-ons, each one more choice in the country chip (see {@link Addons}). */
    private List<Addons.TvList> tvLists = new ArrayList<>(); // main thread only
    private int shownAddonRev, shownRestoreGen;
    /**
     * Whether the add-ons' saved manifests are in memory. On a cold start they're read in the background first
     * (never on the main thread); until then an add-on list waits instead of looking removed.
     */
    private boolean addonsReady;
    /** An intent for an add-on channel that came before the add-ons were read: handled once they are. */
    private Intent waitingIntent;
    /** An add-on list was asked for before the add-ons were read: addonsRead loads it. */
    private boolean loadWaiting;
    private volatile int loadToken; // also read by add-on loads on other threads, to stop when it changes
    /** The channel list's language codes and their English names; another language names them itself (LANG_ISO). */
    static final Map<String, String> LANGS = new LinkedHashMap<>();
    /** Each language's ISO 639-1 code (Bhojpuri has none: its 639-2 one), for its name in the TV's language. */
    static final Map<String, String> LANG_ISO = new HashMap<>();
    static {
        String[] l = {"hin","hi","Hindi", "eng","en","English", "ben","bn","Bengali", "tam","ta","Tamil", "tel","te","Telugu",
                "mar","mr","Marathi", "kan","kn","Kannada", "mal","ml","Malayalam", "guj","gu","Gujarati", "pan","pa","Punjabi",
                "urd","ur","Urdu", "ori","or","Odia", "asm","as","Assamese", "bho","bho","Bhojpuri", "san","sa","Sanskrit",
                "nep","ne","Nepali", "nld","nl","Dutch", "spa","es","Spanish", "fra","fr","French", "ara","ar","Arabic",
                "deu","de","German", "por","pt","Portuguese"};
        for (int i = 0; i < l.length; i += 3) {
            LANGS.put(l[i], l[i + 2]);
            LANG_ISO.put(l[i], l[i + 1]);
        }
    }

    // ------------------------------------------------------------------ views

    private static final int GRID = 0, PLAYER = 1, OVERLAY = 2;
    private int mode = GRID;
    private FrameLayout root, videoBox;
    private LiveVideo video;
    private LinearLayout panel, info, menu;
    private View previewHole;
    private Grid grid;
    private TextView iTitle, iMeta, iDesc, iNext, iChan, clock, status, chipCat, chipLang, chipCount, chipCc, chipSrc;
    private LinearLayout chipBar, middle;
    private android.widget.ScrollView dropScroll;
    private LinearLayout drop;
    private ImageView iLogo;
    private View iBar, iBarFill;
    private LinearLayout banner;
    private TextView bChan, bTitle, bTime, bNext;
    private ImageView bLogo;
    private View bFill;

    private Ch playing; private int streamIdx;
    private LinearLayout cover;
    private View coverIcon;
    private TextView statusSub;
    /** The current link has shown its first frame. */
    private boolean rendered;
    /** What covers the picture now (COVER_NONE … COVER_AUDIO). */
    private int coverKind;
    /** How long a link may stay on "Tuning…" (or buffer before its first frame) before the next one is tried. */
    static final long TUNE_LIMIT_MS = 15_000;
    static final int COVER_NONE = 0, COVER_TUNING = 1, COVER_BUFFERING = 2, COVER_ERROR = 3, COVER_AUDIO = 4;
    private final Runnable audioCheck = () -> {
        // From the view, not the player: a player being released on another thread would block this call.
        int h = video.videoHeight();
        if (rendered || playing == null || !video.isPlaying()) return;
        if (h == 0) showCover(COVER_AUDIO, playing.name, Tr.s(R.string.gd_audio_only));
        // a stream that never reports its first frame but plays with a picture: don't keep it covered
        else if (h > 0) { rendered = true; showCover(COVER_NONE, null, null); }
    };
    private String pendingCh;
    private boolean softPending; // last-watched channel: focus it only if the filters already show it
    private boolean pendingWatch; // Home's live preview: carry on full screen on that channel
    private final Runnable previewTask = this::previewFocused;
    private final Runnable infoTask = this::loadFullForFocus;
    private final Runnable hideBanner = () -> banner.animate().alpha(0f).setDuration(250).start();
    private final Runnable tick = new Runnable() { public void run() { clock.setText(fmt(System.currentTimeMillis() / 1000)); grid.invalidate(); updateInfo(); U.MAIN.postDelayed(this, 30000); } };

    private final SimpleDateFormat HM24 = new SimpleDateFormat("HH:mm", Locale.getDefault());
    private final SimpleDateFormat HM12 = new SimpleDateFormat("h:mm a", Locale.getDefault());
    private final SimpleDateFormat DAY = new SimpleDateFormat(Tr.datePattern(Locale.getDefault(), "EEE d MMM", "EEEdMMM"), Locale.getDefault());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        V.init(this);
        U.init(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = U.prefs(this);
        favs = new HashSet<>(prefs.getStringSet(P_FAV, new HashSet<>()));
        if (!prefs.getBoolean("guide_home_v1", false)) {
            // First run of this version: start on the first country of your Live TV addon (not the kit's India default).
            String cc0 = firstCountry(this);
            if (!TextUtils.isEmpty(cc0) && !Playlist.CC.equals(prefs.getString(P_CC, null))) prefs.edit().putString(P_CC, cc0).remove(P_CAT + "_" + cc0).remove(P_LANG + "_" + cc0).apply();
            prefs.edit().putBoolean("guide_home_v1", true).apply();
        }
        country = prefs.getString(P_CC, "in");
        shownAddonRev = Addons.revision(this);
        shownRestoreGen = Backup.restoreGeneration();
        addonsReady = Addons.warmed(this);
        tvLists = Addons.tvLists(this); // what's in memory: all of it, unless this is a cold start
        if (sourceGone()) {
            String cc0 = firstCountry(this);
            country = TextUtils.isEmpty(cc0) ? "in" : cc0;
        }
        final Context app = getApplicationContext();
        U.IO.execute(() -> Addons.refreshStale(app)); // a day-old manifest: new lists show next time
        srcF = savedSrcF();
        loadFilters();
        build();
        handle(getIntent());
        load(); // an add-on list waits for addonsRead
        if (!addonsReady) Addons.warmThen(this, this::addonsRead);
    }

    /** The playlist or add-on list on screen is gone (only said of an add-on list once the add-ons are read). */
    private boolean sourceGone() {
        return (Playlist.CC.equals(country) && !Playlist.configured(this))
                || (addonsReady && Addons.isTvCc(country) && Addons.find(tvLists, country) == null);
    }

    /** The add-ons' manifests are in memory now (a cold start): the add-on lists, and what waited for them. */
    private void addonsRead() {
        if (isFinishing() || isDestroyed() || addonsReady) return;
        if (!Addons.warmed(this)) { // the add-ons changed while they were read (a restore): read the new ones too
            Addons.warmThen(this, this::addonsRead);
            return;
        }
        addonsReady = true;
        tvLists = Addons.tvLists(this);
        Intent i = waitingIntent;
        waitingIntent = null;
        int before = loadToken;
        if (i != null) handle(i); // may switch to its add-on list
        if (sourceGone()) { // the add-on list it was on was removed meanwhile: back to a country (and load it)
            reloadAfterPlaylistChange();
            return;
        }
        updateChips();
        if (loadToken == before && loadWaiting) load();
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (sourceChanged()) reloadAfterPlaylistChange();
        handle(i);
        if (!all.isEmpty()) { applyGroup(); focusPending(); }
    }

    /**
     * This screen stays alive in the background: the playlist or add-on it shows may have been removed or replaced
     * since. Also picks up the add-on lists as they are now.
     */
    private boolean sourceChanged() {
        int rev = Addons.revision(this), restoreGen = Backup.restoreGeneration();
        // a restore can replace the add-ons too, and it starts their counter afresh: either one changing counts
        if (rev != shownAddonRev || restoreGen != shownRestoreGen) {
            shownAddonRev = rev;
            shownRestoreGen = restoreGen;
            if (addonsReady) {
                if (Addons.warmed(this)) {
                    tvLists = Addons.tvLists(this);
                } else {
                    // New add-ons (a restore) whose saved copies aren't read yet: wait for them as on a cold start
                    // (addonsRead loads what waited). Their lists would be missing meanwhile, and the list on screen
                    // would look removed and be swapped for a country.
                    addonsReady = false;
                    Addons.warmThen(this, this::addonsRead);
                }
            }
            if (Addons.isTvCc(country)) return true; // removed, or reloaded with other lists
        }
        return Playlist.CC.equals(country) && !Playlist.id(this).equals(shownPlId);
    }

    private void reloadAfterPlaylistChange() {
        stopVideo();
        playing = null;
        favs = new HashSet<>(prefs.getStringSet(P_FAV, new HashSet<>()));
        if (sourceGone()) {
            // removed: back to the country it replaced (Remove put that back), else your Live TV addon's first one
            String cc = prefs.getString(P_CC, null);
            if (TextUtils.isEmpty(cc) || Playlist.CC.equals(cc) || Addons.isTvCc(cc)) cc = firstCountry(this);
            country = TextUtils.isEmpty(cc) ? "in" : cc;
        }
        srcF = savedSrcF();
        loadFilters();
        all.clear(); rows.clear(); grid.setRows(rows);
        iTitle.setText(Tr.s(R.string.gd_loading_channels)); iMeta.setText(""); iDesc.setText(""); iNext.setText(""); iChan.setText("");
        iLogo.setImageDrawable(null);
        updateChips();
        load();
    }

    private void handle(Intent i) {
        Uri d = i != null ? i.getData() : null;
        if (d == null) return;
        String s = d.getQueryParameter("src");
        // the add-on's own link only says which countries it offers: the channels on screen stay (sweep, 21 Dec: they
        // were dropped from the list without a new one being read)
        if (!TextUtils.isEmpty(s) && s.startsWith("https://") && !s.equals(src(this))) prefs.edit().putString(P_SRC, s).apply();
        String cc = d.getQueryParameter("cc"), ch = d.getQueryParameter("ch");
        if (!validCc(cc)) cc = null; // any web page can open this link: only a country, your playlist or an add-on list
        // Only the newest channel asked for counts: one that waited for the add-ons to be read (a cold start) is
        // dropped when another one comes (onNewIntent), and so is a channel to focus or play from before.
        if (cc != null || ch != null) waitingIntent = null;
        // a channel from a playlist that was removed or replaced since Home picked it
        if (Playlist.CC.equals(cc) && !Playlist.configured(this)) cc = null;
        if (Addons.isTvCc(cc) && !addonsReady) { // not read yet (a cold start): handled again by addonsRead
            waitingIntent = i;
            pendingCh = null;
            pendingWatch = false;
            cc = null;
        }
        if (Addons.isTvCc(cc) && Addons.find(tvLists, cc) == null) cc = null; // an add-on that was removed
        if (cc != null && ch != null) {
            pendingCh = cc + ":" + ch; softPending = false;
            pendingWatch = "1".equals(d.getQueryParameter("play"));
            // loaded here once something was (or waited to be: an add-on list on a cold start); onCreate loads the first
            if (!cc.equals(country)) { country = cc; prefs.edit().putString(P_CC, country).apply(); loadFilters(); if (loadToken > 0 || loadWaiting) { all.clear(); load(); } }
        }
        setMode(GRID);
    }

    /** A guide code a link may ask for: a country (two or three small letters), your playlist or an add-on list. */
    static boolean validCc(String cc) {
        return cc != null && (Playlist.CC.equals(cc) || (Addons.isTvCc(cc) && cc.length() < 80) || cc.matches("[a-z]{2,3}"));
    }

    private boolean stopped;
    private long loadedAt;
    private static final long STALE_GUIDE_MS = 15 * 60_000L;

    @Override protected void onStart() { super.onStart(); stopped = false; }
    @Override protected void onResume() { super.onResume(); U.MAIN.post(tick); }
    @Override protected void onPause() { super.onPause(); U.MAIN.removeCallbacks(tick); }

    @Override
    protected void onStop() {
        super.onStop();
        stopped = true;
        stopVideo();
        boolean gone = playing != null && Playlist.CC.equals(playing.cc) && !Playlist.id(this).equals(shownPlId);
        if (playing != null && !gone) prefs.edit().putString(P_LAST, playing.key()).apply();
    }

    @Override
    protected void onRestart() {
        super.onRestart();
        if (mode != GRID) setMode(GRID);
        if (sourceChanged()) { reloadAfterPlaylistChange(); return; }
        favs = new HashSet<>(prefs.getStringSet(P_FAV, new HashSet<>()));
        if (loadedAt > 0 && System.currentTimeMillis() - loadedAt > STALE_GUIDE_MS) {
            // schedules are fetched again (an add-on channel only when its add-on has them)
            for (Ch c : all) if (!Playlist.CC.equals(c.cc) && (!Addons.isTvCc(c.cc) || c.aoMeta)) { c.full = false; c.fullAt = 0; }
            load();
        }
        schedulePreview(600);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        scheduleWanted = new ArrayList<>(); // schedules still queued are skipped, and let go of this screen
        U.MAIN.removeCallbacks(previewTask);
        U.MAIN.removeCallbacks(infoTask);
        U.MAIN.removeCallbacks(hideBanner);
        U.MAIN.removeCallbacks(tick);
        U.MAIN.removeCallbacks(audioCheck);
    }

    // ------------------------------------------------------------------ layout

    private void build() {
        root = new FrameLayout(this);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[] {0xFF140B10, 0xFF0A0B12, 0xFF07080C}));
        setContentView(root);

        videoBox = new FrameLayout(this);
        videoBox.setBackgroundColor(0xFF000000);
        video = new LiveVideo(this);
        videoBox.addView(video, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        // over the picture: black while tuning (so the last channel's frame doesn't linger), and the error state
        cover = new LinearLayout(this);
        cover.setOrientation(LinearLayout.VERTICAL);
        cover.setGravity(Gravity.CENTER);
        cover.setPadding(V.dp(24), V.dp(16), V.dp(24), V.dp(16));
        coverIcon = new NoSignal(this);
        cover.addView(coverIcon, lp(V.dp(46), V.dp(46), 0, 0, 0, 10));
        status = V.text(this, "", 13, 600, 0xCCFFFFFF);
        status.setGravity(Gravity.CENTER);
        cover.addView(status, new LinearLayout.LayoutParams(-2, -2));
        statusSub = V.text(this, "", 11, 500, 0xA6FFFFFF);
        statusSub.setGravity(Gravity.CENTER);
        statusSub.setLineSpacing(V.dpf(2), 1f);
        statusSub.setMaxWidth(V.dp(360));
        cover.addView(statusSub, lp(-2, -2, 0, 6, 0, 0));
        videoBox.addView(cover, new FrameLayout.LayoutParams(-1, -1));
        cover.setVisibility(View.GONE);
        root.addView(videoBox, new FrameLayout.LayoutParams(1, 1));
        video.setOnPreparedListener(mp -> {
            mp.setLooping(false);
            // radio and other audio-only links never show a first frame: say so instead of a black box
            U.MAIN.removeCallbacks(audioCheck);
            U.MAIN.postDelayed(audioCheck, 3000);
        });
        video.setOnErrorListener((mp, what, extra) -> { failStream(); return true; });
        video.setOnCompletionListener(mp -> { if (playing != null) play(playing, streamIdx); });
        video.setOnInfoListener((mp, what, extra) -> {
            if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) {
                rendered = true;
                showCover(COVER_NONE, null, null);
                if (playing != null) LINKS.worked(playing.key(), urlAt(playing, streamIdx)); // first next time
            }
            else if (what == MediaPlayer.MEDIA_INFO_BUFFERING_START) showCover(rendered ? COVER_BUFFERING : COVER_TUNING, Tr.s(R.string.gd_buffering), null);
            else if (what == MediaPlayer.MEDIA_INFO_BUFFERING_END && rendered) showCover(COVER_NONE, null, null);
            return false;
        });

        // guide panel: info on top, grid below
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        root.addView(panel, new FrameLayout.LayoutParams(-1, -1));

        int pad = V.edge(this);
        int px = V.px(pad * 0.75f);
        root.setFocusable(true);

        // top bar: filters as dropdown chips
        chipBar = new LinearLayout(this);
        chipBar.setGravity(Gravity.CENTER_VERTICAL);
        chipBar.setPadding(px, V.dp(18), px, V.dp(12));
        chipBar.addView(V.caps(this, "\u25cf " + Tr.s(R.string.gd_live_tv), 10, 0xFFFF5A5A));
        chipCc = chip();
        chipBar.addView(chipCc, lp(-2, -2, 16, 0, 0, 0));
        chipCat = chip();
        chipBar.addView(chipCat, lp(-2, -2, 8, 0, 0, 0));
        chipLang = chip();
        chipBar.addView(chipLang, lp(-2, -2, 8, 0, 0, 0));
        chipSrc = chip();
        chipBar.addView(chipSrc, lp(-2, -2, 8, 0, 0, 0));
        chipCount = V.text(this, "", 11, 600, 0x80FFFFFF);
        chipBar.addView(chipCount, lp(-2, -2, 14, 0, 0, 0));
        chipBar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        clock = V.text(this, "", 13, 600, V.TEXT);
        clock.setPadding(V.dp(12), V.dp(5), V.dp(12), V.dp(5));
        GradientDrawable clkBg = V.shape(0x160C1018, 14, 0);
        clkBg.setStroke(Math.max(1, V.dp(0.8f)), 0x38FFFFFF);
        clock.setBackground(Finish.onPicture(clock, V.dpf(14), false, clkBg));
        chipBar.addView(clock);
        panel.addView(chipBar, new LinearLayout.LayoutParams(-1, -2));

        // info + big live preview. At Large the preview gives way, so three channels still fit under it (1.8.0)
        final boolean large = V.scale > V.base;
        middle = new LinearLayout(this);
        middle.setOrientation(LinearLayout.HORIZONTAL);
        middle.setPadding(px, 0, px, V.dp(4));
        panel.addView(middle, new LinearLayout.LayoutParams(-1, -2));

        info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        middle.addView(info, new LinearLayout.LayoutParams(0, -1, 1f));
        LinearLayout chRow = new LinearLayout(this);
        chRow.setGravity(Gravity.CENTER_VERTICAL);
        iLogo = V.image(this, ImageView.ScaleType.FIT_CENTER);
        chRow.addView(iLogo, new LinearLayout.LayoutParams(V.dp(40), V.dp(24)));
        iChan = V.text(this, "", 11.5f, 700, 0xB3FFFFFF);
        chRow.addView(iChan, lp(-2, -2, 8, 0, 0, 0));
        info.addView(chRow, lp(-1, -2, 0, 6, 0, 0));
        iTitle = V.text(this, Tr.s(R.string.gd_loading_channels), 22, 800, V.TEXT);
        iTitle.setMaxLines(2);
        iTitle.setEllipsize(TextUtils.TruncateAt.END);
        iTitle.setLineSpacing(V.dpf(2), 1f);
        info.addView(iTitle, lp(-1, -2, 0, 12, 0, 0));
        iMeta = V.text(this, "", 11.5f, 600, 0xB3FFFFFF);
        iMeta.setLineSpacing(V.dpf(3), 1f);
        info.addView(iMeta, lp(-1, -2, 0, 9, 0, 0));
        FrameLayout bar = new FrameLayout(this);
        iBar = bar;
        bar.setBackground(V.shape(0x26FFFFFF, 2, 0));
        iBarFill = new View(this);
        iBarFill.setBackground(V.shape(V.accent(), 2, 0));
        bar.addView(iBarFill, new FrameLayout.LayoutParams(0, -1));
        info.addView(bar, lp(V.dp(180), V.dp(3), 0, 10, 0, 0));
        iDesc = V.text(this, "", 11.5f, 500, 0xA6FFFFFF);
        iDesc.setLineSpacing(V.dpf(3), 1f);
        iDesc.setMaxLines(large ? 2 : 6);
        iDesc.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(iDesc, lp(-1, -2, 0, 12, 0, 0));
        iNext = V.text(this, "", 11, 600, 0x80FFFFFF);
        iNext.setMaxLines(2);
        iNext.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(iNext, lp(-1, -2, 0, 10, 0, 0));

        previewHole = new View(this);
        middle.addView(previewHole, lp(large ? V.px(464) : V.dp(528), large ? V.px(261) : V.dp(297), 20, 0, 0, 0));

        grid = new Grid(this);
        panel.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1f));

        // player banner
        banner = new LinearLayout(this);
        banner.setOrientation(LinearLayout.HORIZONTAL);
        banner.setGravity(Gravity.CENTER_VERTICAL);
        banner.setPadding(px, V.dp(20), px, V.dp(26));
        banner.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[] {0xF0000000, 0xB0000000, 0x00000000}));
        bLogo = V.image(this, ImageView.ScaleType.FIT_CENTER);
        banner.addView(bLogo, new LinearLayout.LayoutParams(V.dp(70), V.dp(44)));
        LinearLayout bt = new LinearLayout(this);
        bt.setOrientation(LinearLayout.VERTICAL);
        banner.addView(bt, lp(0, -2, 16, 0, 0, 0));
        ((LinearLayout.LayoutParams) bt.getLayoutParams()).weight = 1;
        bChan = V.text(this, "", 11.5f, 700, 0xB3FFFFFF);
        bt.addView(bChan);
        bTitle = V.text(this, "", 20, 800, V.TEXT);
        bTitle.setSingleLine(true);
        bTitle.setEllipsize(TextUtils.TruncateAt.END);
        bt.addView(bTitle, lp(-1, -2, 0, 5, 0, 0));
        FrameLayout bb = new FrameLayout(this);
        bb.setBackground(V.shape(0x33FFFFFF, 2, 0));
        bFill = new View(this);
        bFill.setBackground(V.shape(V.accent(), 2, 0));
        bb.addView(bFill, new FrameLayout.LayoutParams(0, -1));
        bt.addView(bb, lp(V.dp(260), V.dp(3), 0, 8, 0, 0));
        bNext = V.text(this, "", 11, 600, 0x99FFFFFF);
        bNext.setSingleLine(true);
        bNext.setEllipsize(TextUtils.TruncateAt.END);
        bt.addView(bNext, lp(-1, -2, 0, 7, 0, 0));
        bTime = V.text(this, "", 12, 700, 0xCCFFFFFF);
        banner.addView(bTime, lp(-2, -2, 16, 0, 0, 0));
        banner.setAlpha(0f);
        root.addView(banner, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        // dropdown for the filter chips
        drop = new LinearLayout(this);
        drop.setOrientation(LinearLayout.VERTICAL);
        drop.setPadding(V.dp(8), V.dp(8), V.dp(8), V.dp(8));
        dropScroll = new android.widget.ScrollView(this);
        dropScroll.setVerticalScrollBarEnabled(false);
        dropScroll.setBackground(Finish.panel(dropScroll, V.dpf(14), V.shape(0xF71A1C22, 14, 0)));
        dropScroll.setElevation(V.dpf(12));
        dropScroll.addView(drop);
        dropScroll.setVisibility(View.GONE);
        root.addView(dropScroll, new FrameLayout.LayoutParams(V.dp(250), -2));

        // context menu
        menu = new LinearLayout(this);
        menu.setOrientation(LinearLayout.VERTICAL);
        menu.setPadding(V.dp(10), V.dp(10), V.dp(10), V.dp(10));
        menu.setBackground(Finish.panel(menu, V.dpf(16), V.shape(0xF2181A20, 16, 0)));
        menu.setVisibility(View.GONE);
        root.addView(menu, new FrameLayout.LayoutParams(V.dp(300), -2, Gravity.CENTER));

        setMode(GRID);
        root.requestFocus();
    }

    private LinearLayout.LayoutParams lp(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(V.dp(l), V.dp(t), V.dp(r), V.dp(b));
        return p;
    }

    private void setMode(int m) {
        mode = m;
        boolean g = m == GRID;
        if (chipBar != null) { chipBar.setVisibility(g ? View.VISIBLE : View.GONE); middle.setVisibility(g ? View.VISIBLE : View.GONE); }
        if (m == GRID) {
            panel.setVisibility(View.VISIBLE);
            panel.setBackgroundColor(0x00000000);
            root.setBackgroundColor(0xFF07080B);
            info.setVisibility(View.VISIBLE);
            banner.setAlpha(0f);
            panel.post(this::placePreview);
        } else if (m == PLAYER) {
            panel.setVisibility(View.GONE);
            videoBox.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
            showBanner();
        } else {
            panel.setVisibility(View.VISIBLE);
            panel.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[] {0xF507080B, 0xE607080B, 0x8007080B}));
            videoBox.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
            banner.setAlpha(0f);
            if (playing != null) grid.focus(playing);
        }
        grid.invalidate();
    }

    private void placePreview() {
        if (mode != GRID) return;
        int[] at = new int[2];
        previewHole.getLocationInWindow(at);
        int[] r = new int[2];
        root.getLocationInWindow(r);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(previewHole.getWidth(), previewHole.getHeight());
        p.leftMargin = at[0] - r[0];
        p.topMargin = at[1] - r[1];
        videoBox.setLayoutParams(p);
        videoBox.setClipToOutline(true);
        videoBox.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), V.dpf(10)); }
        });
    }

    // ------------------------------------------------------------------ loading

    private File cacheFile(String name) { return new File(getCacheDir(), "guide_" + name + ".json"); }

    private void loadFilters() {
        if (Playlist.CC.equals(country) || Addons.isTvCc(country)) {
            // your playlist's groups (an add-on's genres) are its categories; neither says which language a channel is in
            cat = prefs.getString(P_CAT + "_" + country, "all");
            lang = "all";
            return;
        }
        String defLang = "in".equals(country) ? "hin" : ("us".equals(country) || "uk".equals(country) || "ca".equals(country) || "au".equals(country) ? "eng" : "all");
        cat = prefs.getString(P_CAT + "_" + country, "in".equals(country) ? "news" : "all");
        lang = prefs.getString(P_LANG + "_" + country, defLang);
    }

    private void load() {
        final String cc = country;
        if (Addons.isTvCc(cc) && !addonsReady) { // addonsRead loads it
            loadWaiting = true;
            return;
        }
        loadWaiting = false;
        final int token = ++loadToken;
        loadedAt = System.currentTimeMillis();
        if (Playlist.CC.equals(cc)) shownPlId = Playlist.id(this);
        // which add-on list: looked up here, as tvLists is only read and replaced on the main thread
        final Addons.TvList addon = Addons.isTvCc(cc) ? Addons.find(tvLists, cc) : null;
        U.IO.execute(() -> {
            if (Playlist.CC.equals(cc)) loadPlaylist(cc, token);
            else if (Addons.isTvCc(cc)) loadAddon(cc, addon, token);
            else loadCountry(cc, token);
            loadMeta();
        });
    }

    private void loadCountry(final String cc, final int token) {
        File fc = cacheFile("c_" + cc), fn = cacheFile("now_" + cc);
        try {
            if (fc.exists()) {
                final String c1 = new String(Files.readAllBytes(fc.toPath()), StandardCharsets.UTF_8);
                final String n1 = fn.exists() ? new String(Files.readAllBytes(fn.toPath()), StandardCharsets.UTF_8) : null;
                U.MAIN.post(() -> { if (token == loadToken) apply(cc, c1, n1); });
            }
        } catch (Exception ignored) {}
        try {
            final String c2 = Http.get(RAW + "c/" + cc + ".json");
            final String n2 = Http.get(RAW + "now/" + cc + ".json");
            write(fc, c2); write(fn, n2);
            U.MAIN.post(() -> { if (token == loadToken) apply(cc, c2, n2); });
        } catch (Exception e) {
            Log.w(TAG, "load failed", e);
            U.MAIN.post(() -> { if (token == loadToken && all.isEmpty()) iTitle.setText(Tr.s(R.string.gd_load_failed)); });
        }
    }

    /** Countries and category names for the chips (once per screen). */
    private void loadMeta() {
        if (countries.isEmpty()) {
            try {
                JSONObject o = new JSONObject(Http.get(RAW + "countries.json"));
                final Map<String, String[]> m = new LinkedHashMap<>();
                List<String> keys = new ArrayList<>();
                for (java.util.Iterator<String> it = o.keys(); it.hasNext(); ) keys.add(it.next());
                final List<String> favCc = configuredCountries(getApplicationContext());
                Collections.sort(keys, (x, y) -> {
                    int ix = favCc.indexOf(x), iy = favCc.indexOf(y);
                    if (ix >= 0 || iy >= 0) {
                        if (ix < 0) return 1;
                        if (iy < 0) return -1;
                        return ix - iy;
                    }
                    return o.optJSONObject(y).optInt("channels") - o.optJSONObject(x).optInt("channels");
                });
                for (String k : keys) {
                    JSONObject c = o.optJSONObject(k);
                    m.put(k, new String[] {c.optString("flag"), Tr.countryName(k, c.optString("name"), Tr.locale()),
                            String.valueOf(c.optInt("channels")), String.valueOf(c.optInt("guide"))});
                }
                U.MAIN.post(() -> { countries.putAll(m); updateChips(); });
            } catch (Exception ignored) {}
        }
        if (catNames.isEmpty()) {
            try {
                JSONObject cats = new JSONObject(Http.get(RAW + "categories.json"));
                final Map<String, String> m = new HashMap<>();
                for (java.util.Iterator<String> it = cats.keys(); it.hasNext(); ) { String k = it.next(); m.put(k, cats.optString(k)); }
                U.MAIN.post(() -> { catNames.putAll(m); updateChips(); });
            } catch (Exception ignored) {}
        }
    }

    // ------------------------------------------------------------------ my playlist

    private boolean plGuideLoading;
    private int plGuideCount;
    /** {@link Playlist#id} of the playlist on screen, to notice a Remove or a new list while this screen waited. */
    private String shownPlId;

    /**
     * Your own playlist: the saved channels and guide at once, then (on the playlist thread, so the shared pool
     * isn't held up by a big download) a fresh copy when they're a day old.
     */
    private void loadPlaylist(final String cc, final int token) {
        final Context app = getApplicationContext();
        final PlaylistParser.Result saved = Playlist.cached(app);
        if (saved != null) {
            final List<Ch> list = playlistChannels(saved);
            final Map<String, List<PlaylistParser.Prog>> g0 = Playlist.guide(app, saved, false, false, false);
            U.MAIN.post(() -> {
                if (token != loadToken) return;
                plGuideLoading = true;
                setChannels(cc, list);
                if (!g0.isEmpty()) applyPlaylistGuide(g0); // the saved guide; a fresh one may follow
            });
        }
        Playlist.BG.execute(() -> {
            final PlaylistParser.Result r;
            try {
                r = Playlist.channels(app, true);
            } catch (Playlist.Failure f) {
                final String why = f.getMessage(); // never contains the link
                U.MAIN.post(() -> {
                    if (token != loadToken) return;
                    plGuideLoading = false;
                    updateCount();
                    if (!all.isEmpty()) return;
                    iTitle.setText(Tr.s(R.string.gd_playlist_failed_title));
                    iMeta.setText(Tr.s(R.string.gd_playlist_failed, why));
                });
                return;
            }
            if (r != saved) {
                final List<Ch> list = playlistChannels(r);
                U.MAIN.post(() -> {
                    if (token != loadToken) return;
                    plGuideLoading = true;
                    setChannels(cc, list);
                });
            }
            final Map<String, List<PlaylistParser.Prog>> g = Playlist.guide(app, r, true, true, false);
            U.MAIN.post(() -> { if (token == loadToken) applyPlaylistGuide(g); });
        });
    }

    private static List<Ch> playlistChannels(PlaylistParser.Result r) {
        List<Ch> list = new ArrayList<>();
        for (PlaylistParser.Entry e : r.channels) {
            Ch c = new Ch();
            c.cc = Playlist.CC;
            c.id = e.id;
            String n = clean(e.name);
            c.name = n.isEmpty() ? e.name : n;
            c.logo = e.logo;
            c.cats = groupCats(e.group);
            c.srcs = new String[] {Playlist.SRC};
            c.works = true;   // your own list: no health check to go by
            c.full = true;    // the playlist's guide already has descriptions
            c.epgKey = PlaylistParser.guideKey(e);
            JSONArray a = new JSONArray();
            for (PlaylistParser.Stream s : e.streams) a.put(streamJson(s));
            c.streams = a;
            c.num = list.size() + 1;
            list.add(c);
        }
        return list;
    }

    /**
     * A playlist's group-title as categories; "News;Sports" (iptv-org style) counts in both. No group, "Undefined"
     * and "Other" all become {@link #OTHER}, shown as "Other" at the end of the list.
     */
    static String[] groupCats(String group) {
        List<String> out = new ArrayList<>();
        for (String part : group.split(";")) {
            String g = part.trim();
            if (g.isEmpty()) continue;
            String k = g.equalsIgnoreCase("undefined") || g.equalsIgnoreCase("other") ? OTHER : "g:" + g;
            if (!out.contains(k)) out.add(k);
        }
        if (out.isEmpty()) out.add(OTHER);
        return out.toArray(new String[0]);
    }

    static final String OTHER = "g:";

    static JSONObject streamJson(PlaylistParser.Stream s) {
        JSONObject o = new JSONObject();
        try {
            o.put("u", s.url);
            if (s.ua != null) o.put("a", s.ua);
            if (s.ref != null) o.put("r", s.ref);
            if (!s.extra.isEmpty()) o.put("h", new JSONObject(s.extra));
        } catch (Exception ignored) {}
        return o;
    }

    private void applyPlaylistGuide(Map<String, List<PlaylistParser.Prog>> g) {
        plGuideLoading = false;
        int n = 0;
        for (Ch c : all) {
            if (!Playlist.CC.equals(c.cc)) continue;
            c.progs = toProgs(c.epgKey == null ? null : g.get(c.epgKey));
            c.guide = !c.progs.isEmpty();
            if (c.guide) n++;
        }
        plGuideCount = n;
        updateCount();
        updateChips();
        grid.invalidate();
        updateInfo();
    }

    private static List<Prog> toProgs(List<PlaylistParser.Prog> l) {
        List<Prog> out = new ArrayList<>();
        if (l == null) return out;
        for (PlaylistParser.Prog q : l) {
            Prog p = new Prog();
            p.s = q.s; p.e = q.e; p.t = q.t; p.sub = q.sub; p.desc = q.desc; p.cat = q.cat; p.img = q.icon;
            out.add(p);
        }
        return out;
    }

    // ------------------------------------------------------------------ Stremio TV add-ons

    /**
     * A TV list of one of your Stremio add-ons: the saved copy at once, then a fresh one. Links aren't in the list
     * (TV add-ons hand out links with short-lived tokens): they're fetched when a channel is tuned.
     */
    private void loadAddon(final String cc, final Addons.TvList t, final int token) {
        if (t == null) {
            U.MAIN.post(() -> {
                if (token != loadToken) return;
                iTitle.setText(Tr.s(R.string.gd_addon_removed));
                iMeta.setText(Tr.s(R.string.gd_pick_other_list));
            });
            return;
        }
        File f = cacheFile(cc);
        int savedCount = 0;
        try {
            if (f.exists()) {
                final List<Ch> saved = addonChannels(t, new JSONArray(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)));
                savedCount = saved.size();
                U.MAIN.post(() -> { if (token == loadToken) setChannels(cc, saved); });
            }
        } catch (Throwable ignored) {}
        String failed;
        try {
            Addons.Channels got = Addons.channels(t, () -> token != loadToken || isDestroyed());
            if (token != loadToken || isDestroyed()) return; // another list (or none) meanwhile
            final List<Ch> list = addonChannels(t, got.metas);
            // An add-on that answers with nothing, or only part of its list (a server having a bad moment),
            // doesn't replace the channels saved last time.
            if (savedCount > 0 && (list.isEmpty() || (!got.complete && list.size() < savedCount))) return;
            write(f, got.metas.toString());
            Addons.noteCount(cc, list.size());
            U.MAIN.post(() -> { if (token == loadToken) setChannels(cc, list); });
            return;
        } catch (Stremio.Failure e) {
            failed = e.getMessage(); // never contains the link
            if (savedCount > 0) Addons.noteCached(t.base); // Settings: "showing saved lists"
        } catch (Throwable e) { // a list too big for this TV's memory, say
            failed = Tr.s(R.string.gd_addon_unreadable); // starts small: a capital is added where it's shown
        }
        final String why = failed;
        U.MAIN.post(() -> {
            if (token != loadToken || !all.isEmpty()) return;
            iTitle.setText(Tr.s(R.string.gd_addon_failed_title, t.label));
            iMeta.setText(Tr.s(R.string.gd_addon_failed, Character.toUpperCase(why.charAt(0)) + why.substring(1)));
        });
    }

    /** An add-on's channels in the add-on's own order; its genres are the categories. */
    private static List<Ch> addonChannels(Addons.TvList t, JSONArray metas) {
        List<Ch> list = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < metas.length(); i++) {
            JSONObject o = metas.optJSONObject(i);
            if (o == null) continue;
            String id = o.optString("id", "");
            String name = clean(o.optString("name", ""));
            if (id.isEmpty() || name.isEmpty() || !seen.add(id)) continue;
            Ch c = new Ch();
            c.cc = t.cc;
            c.id = id;
            c.name = name;
            String logo = o.optString("logo", "");
            if (!logo.startsWith("http")) logo = o.optString("poster", "");
            c.logo = logo.startsWith("http") ? logo : null;
            // the genres the add-on listed it under (a list it only gives per genre) first, then its own
            List<String> names = new ArrayList<>();
            JSONArray asked = o.optJSONArray("_genres");
            if (asked != null) for (int k = 0; k < asked.length(); k++) names.add(asked.optString(k, ""));
            names.add(o.optString("_genre", "")); // how a list saved by an earlier beta says it
            JSONArray g = o.optJSONArray("genres");
            if (g != null) for (int k = 0; k < g.length(); k++) names.add(g.optString(k, ""));
            List<String> cats = new ArrayList<>();
            for (String v : names) {
                v = v.trim();
                if (!v.isEmpty() && !cats.contains("g:" + v)) cats.add("g:" + v);
            }
            if (cats.isEmpty()) cats.add(OTHER);
            c.cats = cats.toArray(new String[0]);
            c.srcs = new String[] {Addons.SRC};
            c.works = true;   // no health check to go by
            c.aoBase = t.base;
            c.aoMeta = t.meta;
            c.aoStream = t.stream;
            c.full = !t.meta; // nothing more to fetch when the add-on has no schedules
            String about = o.optString("description", "").trim();
            c.about = about.isEmpty() || "null".equals(about) ? null : about;
            c.num = list.size() + 1;
            list.add(c);
        }
        return list;
    }

    /** A busy add-on (or one that timed out) isn't asked for that channel's schedule again for this long. */
    private static final long SCHEDULE_RETRY_MS = 60_000L;

    /**
     * The channels whose schedules are wanted now: the focused one and the next few. Schedules queued for channels
     * that have scrolled away are skipped, so a long scroll through a slow add-on doesn't leave a queue behind.
     */
    private volatile List<Ch> scheduleWanted = new ArrayList<>();

    private boolean scheduleWanted(Ch c) {
        for (Ch w : scheduleWanted) if (w == c) return true;
        return false;
    }

    /** The schedule of an add-on channel from its meta (TV add-ons with an EPG list programmes as "videos"). */
    private void loadAddonSchedule(final Ch c) {
        if (c.loadingFull || c.aoBase == null) return;
        if (System.currentTimeMillis() - c.aoFailAt < SCHEDULE_RETRY_MS) return;
        c.loadingFull = true;
        final String base = c.aoBase, id = c.id;
        SCHEDULES.execute(() -> {
            if (!scheduleWanted(c)) {
                U.MAIN.post(() -> {
                    c.loadingFull = false;
                    // back in view before this was skipped: ask again
                    if (!isDestroyed() && scheduleWanted(c)) loadAddonSchedule(c);
                });
                return;
            }
            List<Stremio.Show> got = null;
            boolean passing = false;
            try {
                got = Stremio.schedule(base, "tv", id);
                Addons.noteOk(base);
            } catch (Stremio.Failure f) {
                passing = f.temporary;
                // a channel without a schedule is normal; only not reaching the add-on is a problem
                if (f.temporary) Addons.noteFailed(base, f.getMessage(), false);
            }
            final List<Prog> l = new ArrayList<>();
            if (got != null) for (Stremio.Show sh : got) {
                Prog p = new Prog();
                p.s = sh.s; p.e = sh.e; p.t = sh.title; p.desc = sh.desc; p.img = sh.img;
                l.add(p);
            }
            final boolean retry = passing;
            U.MAIN.post(() -> {
                c.loadingFull = false;
                // a refresh of the list meanwhile put a new copy of this channel on screen: it gets the schedule too
                Ch copy = current(c);
                long at = System.currentTimeMillis();
                for (Ch t : copy == c ? new Ch[] {c} : new Ch[] {c, copy}) {
                    if (retry) {
                        t.aoFailAt = at;
                    } else {
                        t.full = true;
                        t.fullAt = at;
                        if (!l.isEmpty()) { t.progs = l; t.guide = true; }
                    }
                }
                if (isFinishing() || isDestroyed()) return;
                if (retry) {
                    // asked again in a minute while it's still in view (the guide's text says so)
                    U.MAIN.postDelayed(() -> {
                        Ch t = current(c);
                        if (!isDestroyed() && !t.full && (scheduleWanted(t) || scheduleWanted(c))) loadAddonSchedule(t);
                    }, SCHEDULE_RETRY_MS + 500);
                }
                grid.invalidate();
                if (grid.sel() == c || grid.sel() == copy) updateInfo();
                updateCount();
            });
        });
    }

    /** Add-on schedules load one at a time, so a quick scroll doesn't flood the add-on (or the shared pool). */
    private static final java.util.concurrent.ExecutorService SCHEDULES = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread th = new Thread(r, "vesper-addon-epg");
        th.setDaemon(true);
        return th;
    });

    /** Add-on links carry tokens that run out (often within the hour): fetch them again after this long. */
    private static final long ADDON_LINKS_MS = 10 * 60_000L;

    private static boolean needsLinks(Ch c) {
        return Addons.isTvCc(c.cc) && (c.streams == null || System.currentTimeMillis() - c.streamsAt > ADDON_LINKS_MS);
    }

    /** Fetches an add-on channel's links, then tunes it ({@link #play}). */
    private void tuneAddon(final Ch c) {
        // New links start again at the first one: the old ones (and their order) may have run out
        playing = c; streamIdx = 0;
        final int token = ++playToken;
        rendered = false;
        U.MAIN.removeCallbacks(audioCheck);
        try { video.stopPlayback(); } catch (Exception ignored) {}
        if (c.aoBase == null || !c.aoStream) {
            showCover(COVER_ERROR, Tr.s(R.string.gd_no_link), Tr.s(R.string.gd_addon_no_links));
            return;
        }
        showCover(COVER_TUNING, Tr.s(R.string.gd_tuning, c.name), null);
        if (mode == PLAYER) showBanner();
        final String base = c.aoBase, id = c.id;
        U.IO.execute(() -> {
            JSONArray got = null;
            String err = null;
            try {
                got = Stremio.streams(base, "tv", id);
                Addons.noteOk(base);
            } catch (Stremio.Failure f) {
                err = f.getMessage(); // never contains the link
                Addons.noteFailed(base, err, false);
            }
            final JSONArray links = got;
            final String why = err;
            U.MAIN.post(() -> {
                if (token != playToken || stopped || isFinishing()) return;
                if (links == null) {
                    String tip = mode == GRID ? Tr.s(R.string.gd_tip_retry) : Tr.s(R.string.gd_tip_other);
                    showCover(COVER_ERROR, Tr.s(R.string.gd_addon_get_failed),
                            Tr.s(R.string.sentence, Character.toUpperCase(why.charAt(0)) + why.substring(1)) + " " + tip);
                    return;
                }
                // a refreshed list may have put a new copy of this channel on screen meanwhile
                Ch cur = playing != null && playing.key().equals(c.key()) ? playing : c;
                cur.streams = links;
                cur.streamsAt = System.currentTimeMillis();
                play(cur, 0);
            });
        });
    }

    /** The country chip's choices: your playlist first (when set), then your add-ons' TV lists, then the countries. */
    private Map<String, String[]> countryOptions() {
        if (!Playlist.configured(this) && tvLists.isEmpty()) return countries;
        Map<String, String[]> m = new LinkedHashMap<>();
        if (Playlist.configured(this)) {
            int n = Playlist.CC.equals(country) && !all.isEmpty() ? all.size() : Playlist.count(this);
            int g = Playlist.CC.equals(country) && !all.isEmpty() ? plGuideCount : Playlist.guideCount(this);
            m.put(Playlist.CC, new String[] {"\uD83D\uDCFA", Tr.t(Playlist.NAME), String.valueOf(n), String.valueOf(g)});
        }
        for (Addons.TvList t : tvLists) {
            int n = t.cc.equals(country) && !all.isEmpty() ? all.size() : Addons.knownCount(t.cc);
            m.put(t.cc, new String[] {"\uD83D\uDCE1", t.label, n >= 0 ? String.valueOf(n) : Tr.s(R.string.gd_addon_unknown_count), "0"});
        }
        m.putAll(countries);
        return m;
    }

    /**
     * Written whole or not at all: a copy cut short (the TV off mid-write) would hide the list until the next download.
     * Each write has its own temporary file, so two loads of one country never mix their halves (Codex's fifth recheck).
     */
    private static void write(File f, String s) {
        File tmp = null;
        try {
            tmp = File.createTempFile(f.getName(), ".part", f.getParentFile());
            try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(s.getBytes(StandardCharsets.UTF_8)); }
            if (tmp.renameTo(f)) tmp = null;
        } catch (Exception ignored) {
        } finally {
            if (tmp != null) tmp.delete();
        }
    }

    private void apply(String cc, String chJson, String nowJson) {
        try {
            if (!cc.equals(country)) return;
            Map<String, Ch> old = new HashMap<>();
            for (Ch c : all) old.put(c.key(), c);
            JSONArray a = new JSONArray(chJson);
            JSONObject now = nowJson != null ? new JSONObject(nowJson).optJSONObject("p") : null;
            if (now == null) now = new JSONObject();
            List<Ch> list = new ArrayList<>();
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Ch c = new Ch();
                if (o.optInt("x") == 1) continue; // adult channels stay out
                c.cc = cc; c.id = o.optString("id"); c.name = clean(o.optString("n"));
                c.logo = o.optString("l", null);
                JSONArray cs = o.optJSONArray("c");
                if (cs != null) { c.cats = new String[cs.length()]; for (int k = 0; k < cs.length(); k++) c.cats[k] = cs.optString(k); }
                JSONArray la = o.optJSONArray("la");
                if (la != null) { c.langs = new String[la.length()]; for (int k = 0; k < la.length(); k++) c.langs[k] = la.optString(k); }
                c.streams = o.optJSONArray("s");
                JSONArray so = o.optJSONArray("o");
                if (so != null) { c.srcs = new String[so.length()]; for (int k = 0; k < so.length(); k++) c.srcs[k] = so.optString(k); }
                else c.srcs = new String[] {"iptv"};
                c.works = o.optInt("v") == 1;
                c.guide = o.optInt("g") == 1;
                Ch prev = old.get(c.key());
                if (prev != null && prev.full && System.currentTimeMillis() - prev.fullAt < STALE_GUIDE_MS) {
                    c.progs = prev.progs; c.full = true; c.fullAt = prev.fullAt;
                } else {
                    c.progs = parseProgs(now.optJSONArray(c.id));
                }
                list.add(c);
            }
            // guide channels first, then the rest; alphabetical inside each
            Collections.sort(list, (x, y) -> x.works != y.works ? (x.works ? -1 : 1)
                    : x.guide != y.guide ? (x.guide ? -1 : 1) : x.name.compareToIgnoreCase(y.name));
            for (int i = 0; i < list.size(); i++) list.get(i).num = i + 1;
            setChannels(cc, list);
        } catch (Exception e) {
            Log.w(TAG, "apply", e);
        }
    }

    private void setChannels(String cc, List<Ch> list) {
        if (!cc.equals(country)) return;
        Ch keepFocus = grid.sel();
        if (Addons.isTvCc(cc)) carryOver(list, all, System.currentTimeMillis());
        all.clear();
        all.addAll(list);
        // a refreshed copy of the same list: keep the preview running instead of tuning it again
        if (playing != null) {
            String pk = playing.key();
            for (Ch c : list) if (c.key().equals(pk)) { playing = c; break; }
        }
        if (pendingCh == null && keepFocus != null) pendingCh = keepFocus.key();
        if (pendingCh == null) { pendingCh = prefs.getString(P_LAST, null); softPending = true; }
        // start from the saved choices (an earlier empty view may have widened them)
        srcF = savedSrcF();
        loadFilters();
        applyGroup();
        focusPending();
    }

    /**
     * A refreshed add-on list brings new copies of its channels (the saved list first, then the add-on's). The new
     * copies keep what the old ones already fetched while it's fresh: links for {@link #ADDON_LINKS_MS} (so the
     * channel playing keeps "Try another link") and schedules for {@link #STALE_GUIDE_MS} (so the guide doesn't go
     * back to "Loading the guide…"), as {@link #apply} does for the free channels.
     */
    static void carryOver(List<Ch> fresh, List<Ch> old, long now) {
        if (old == null || old.isEmpty() || fresh == null) return;
        Map<String, Ch> byKey = new HashMap<>();
        for (Ch c : old) byKey.put(c.key(), c);
        for (Ch c : fresh) {
            Ch prev = byKey.get(c.key());
            if (prev == null || prev == c) continue;
            if (prev.streams != null && prev.streamsAt > 0 && now - prev.streamsAt < ADDON_LINKS_MS) {
                c.streams = prev.streams;
                c.streamsAt = prev.streamsAt;
            }
            if (prev.full && prev.fullAt > 0 && now - prev.fullAt < STALE_GUIDE_MS) {
                c.progs = prev.progs;
                c.guide = prev.guide;
                c.full = true;
                c.fullAt = prev.fullAt;
            }
            c.aoFailAt = Math.max(c.aoFailAt, prev.aoFailAt); // a busy add-on stays left alone for its minute
        }
    }

    /** The channel on screen now with the same key as {@code c} (a refresh may have replaced it), or {@code c}. */
    private Ch current(Ch c) {
        String k = c.key();
        for (Ch x : all) if (x != c && x.key().equals(k)) return x;
        return c;
    }

    /** Drops iptv-org style tags such as "(1080p)", "[Not 24/7]" and "[Geo-blocked]" from channel names. */
    static String clean(String n) {
        return n.replaceAll("(?i)\\s*(\\((\\d{3,4}p|geo-?blocked|not 24/7)[^)]*\\)|\\[(geo-?blocked|not 24/7)[^\\]]*\\])", "").trim();
    }

    private static List<Prog> parseProgs(JSONArray a) {
        List<Prog> l = new ArrayList<>();
        if (a == null) return l;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            Prog p = new Prog();
            p.s = o.optLong("s"); p.e = o.optLong("e"); p.t = o.optString("t");
            p.img = o.optString("i", null); p.desc = o.optString("d", null); p.sub = o.optString("st", null);
            JSONArray c = o.optJSONArray("c");
            if (c != null && c.length() > 0) p.cat = c.optString(0);
            l.add(p);
        }
        return l;
    }

    private void focusPending() {
        final String want = pendingCh;
        final boolean watchIt = pendingWatch;
        pendingWatch = false;
        if (pendingCh != null) {
            for (Ch c : rows) if (c.key().equals(pendingCh)) { grid.focus(c); break; }
            if (grid.sel() == null || !grid.sel().key().equals(pendingCh)) {
                // not in the current group: switch to all channels
                if (!softPending) for (Ch c : all) if (c.key().equals(pendingCh)) { cat = "all"; lang = "all"; srcF = "all"; applyGroup(); grid.focus(c); break; }
            }
            pendingCh = null;
            softPending = false;
        }
        onFocusChanged();
        if (watchIt && want != null) for (Ch c : all) if (c.key().equals(want)) { watch(c); break; }
    }

    // ------------------------------------------------------------------ filters

    private TextView chip() {
        final TextView t = V.text(this, "", 11.5f, 700, V.TEXT);
        t.setPadding(V.dp(13), V.dp(7), V.dp(13), V.dp(7));
        t.setFocusable(true);
        final GradientDrawable idle = V.shape(0x16FFFFFF, 16, 0);
        idle.setStroke(Math.max(1, V.dp(0.85f)), 0x36FFFFFF);
        t.setBackground(idle);
        t.setOnFocusChangeListener((v, has) -> {
            t.setBackground(has ? V.shape(V.TEXT, 16, 0) : idle);
            t.setTextColor(has ? V.INK : V.TEXT);
            t.animate().scaleX(has ? 1.04f : 1f).scaleY(has ? 1.04f : 1f).setDuration(140).start();
        });
        t.setOnClickListener(v -> openDrop(t));
        return t;
    }

    private boolean matchCat(Ch c, String k) {
        if ("all".equals(k)) return true;
        if ("fav".equals(k)) return favs.contains(c.key());
        for (String x : c.cats) if (x.equals(k)) return true;
        return false;
    }

    private boolean matchSrc(Ch c, String k) {
        if ("all".equals(k)) return true;
        if ("working".equals(k)) return c.works;
        for (String x : c.srcs) if (x.equals(k)) return true;
        return false;
    }

    private boolean matchLang(Ch c, String k) {
        if ("all".equals(k)) return true;
        for (String x : c.langs) if (x.equals(k)) return true;
        return false;
    }

    private void applyGroup() {
        rows.clear();
        for (Ch c : all) if (matchCat(c, cat) && matchLang(c, lang) && matchSrc(c, srcF)) rows.add(c);
        if (rows.isEmpty() && !all.isEmpty() && !"fav".equals(cat)) {
            if (!"all".equals(srcF)) { srcF = "all"; applyGroup(); return; }
            // nothing for this country with these filters: widen, without changing what's saved
            if (!"all".equals(lang)) { lang = "all"; applyGroup(); return; }
            if (!"all".equals(cat)) { cat = "all"; applyGroup(); return; }
        }
        updateChips();
        updateCount();
        grid.setRows(rows);
        if (rows.isEmpty() && !all.isEmpty()) {
            iTitle.setText(Tr.s(R.string.gd_no_channels));
            iMeta.setText(Tr.s(R.string.gd_pick_other_filter));
            iDesc.setText(""); iNext.setText(""); iChan.setText(""); iLogo.setImageDrawable(null);
            iBar.setVisibility(View.INVISIBLE);
        }
    }

    private void updateCount() {
        int g = 0;
        for (Ch c : rows) if (c.guide) g++;
        String channels = Tr.n(R.plurals.gd_channels, rows.size());
        String s = channels + "  \u00b7  " + Tr.s(R.string.gd_with_guide, g);
        Addons.TvList ao = Addons.isTvCc(country) ? Addons.find(tvLists, country) : null;
        if (ao != null) s = channels + "  \u00b7  " + Tr.s(R.string.gd_from_addon, ao.addonName)
                + (g > 0 ? "  \u00b7  " + Tr.s(R.string.gd_with_guide, g) : "");
        if (Playlist.CC.equals(country)) {
            if (plGuideLoading) s = channels + "  \u00b7  " + Tr.s(R.string.gd_loading_guide_more);
            long at = Playlist.updatedAt(this);
            if (at > 0) s += "  \u00b7  " + Tr.s(R.string.gd_updated, sameDay(at / 1000, System.currentTimeMillis() / 1000) ? fmt(at / 1000) : DAY.format(at));
        }
        chipCount.setText(s);
    }

    private void updateChips() {
        String[] c = countryOptions().get(country);
        chipCc.setText((c != null ? c[0] + "  " + c[1] : country.toUpperCase(Locale.ROOT)) + "  ▾");
        chipCat.setText(catName(cat) + "  ▾");
        chipLang.setText(langName(lang) + "  ▾");
        chipSrc.setText(srcName(srcF) + "  ▾");
        // a playlist or add-on rarely says which language a channel is in, and has no health check to filter on
        int v = Playlist.CC.equals(country) || Addons.isTvCc(country) ? View.GONE : View.VISIBLE;
        chipLang.setVisibility(v);
        chipSrc.setVisibility(v);
    }

    /**
     * The source filter to start from: "all" on your playlist or an add-on (one source and no health check, and
     * isn't saved, so the free countries keep theirs), else what you picked for the free channels.
     */
    private String savedSrcF() {
        if (Playlist.CC.equals(country) || Addons.isTvCc(country)) return "all";
        String s = prefs.getString(P_SRC_F, "working");
        return Playlist.SRC.equals(s) ? "working" : s;
    }

    private String srcName(String k) {
        if ("all".equals(k)) return Tr.s(R.string.gd_all_sources);
        if ("working".equals(k)) return "\u2713 " + Tr.s(R.string.gd_working);
        if (Playlist.SRC.equals(k)) return Tr.t(Playlist.NAME);
        if (Addons.SRC.equals(k)) return Tr.s(R.string.gd_my_addons); // like "My playlist"
        if ("validated".equals(k)) return Tr.s(R.string.gd_src_validated);
        if ("online".equals(k)) return Tr.s(R.string.gd_src_online);
        String n = SOURCES.get(k);
        return n != null ? n : k;
    }

    private String catName(String k) {
        if ("all".equals(k)) return Tr.s(R.string.gd_all_categories);
        if ("fav".equals(k)) return "\u2605 " + Tr.s(R.string.gd_favourites);
        if (k.startsWith("g:")) return k.length() > 2 ? k.substring(2) : Tr.s(R.string.gd_other); // a group from your playlist (OTHER: none)
        String n = catNames.get(k);
        return n != null ? n : Character.toUpperCase(k.charAt(0)) + k.substring(1);
    }

    private String langName(String k) {
        if ("all".equals(k)) return Tr.s(R.string.gd_all_languages);
        String n = LANGS.get(k);
        return n != null ? Tr.languageName(LANG_ISO.get(k), n, Tr.locale()) : k.toUpperCase(Locale.ROOT);
    }

    private TextView openChip;

    private void openDrop(final TextView chip) {
        if (chip == chipCc) { openCountries(); return; }
        if (chip == chipSrc) { openSources(); return; }
        final boolean isCat = chip == chipCat;
        drop.removeAllViews();
        // counts follow the other filter, so the numbers match what you'll see
        LinkedHashMap<String, Integer> opts = new LinkedHashMap<>();
        Map<String, Integer> cnt = new HashMap<>();
        int total = 0, fav = 0;
        for (Ch c : all) {
            if (!matchSrc(c, srcF) || (isCat ? !matchLang(c, lang) : !matchCat(c, cat))) continue;
            total++;
            if (favs.contains(c.key())) fav++;
            for (String k : isCat ? c.cats : c.langs) cnt.put(k, cnt.containsKey(k) ? cnt.get(k) + 1 : 1);
        }
        if (isCat) { opts.put("fav", fav); opts.put("all", total); }
        else opts.put("all", total);
        List<Map.Entry<String, Integer>> l = new ArrayList<>(cnt.entrySet());
        // biggest first; "Other" (no group) always last
        Collections.sort(l, (a, b) -> OTHER.equals(a.getKey()) != OTHER.equals(b.getKey()) ? (OTHER.equals(a.getKey()) ? 1 : -1)
                : b.getValue() - a.getValue());
        for (Map.Entry<String, Integer> e : l) opts.put(e.getKey(), e.getValue());
        final String cur = isCat ? cat : lang;
        View focusMe = null;
        for (final Map.Entry<String, Integer> e : opts.entrySet()) {
            final LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(V.dp(12), V.dp(9), V.dp(12), V.dp(9));
            r.setFocusable(true);
            boolean on = e.getKey().equals(cur);
            final TextView n = V.text(this, (on ? "✓  " : "") + (isCat ? catName(e.getKey()) : langName(e.getKey())), 13, 700, on ? V.accent() : V.TEXT);
            r.addView(n, new LinearLayout.LayoutParams(0, -2, 1f));
            final TextView c = V.text(this, String.valueOf(e.getValue()), 11, 600, 0x80FFFFFF);
            r.addView(c);
            r.setOnFocusChangeListener((v, has) -> v.setBackground(has ? V.shape(0x29FFFFFF, 10, 0) : null));
            r.setOnClickListener(v -> {
                if (isCat) { cat = e.getKey(); prefs.edit().putString(P_CAT + "_" + country, cat).apply(); }
                else { lang = e.getKey(); prefs.edit().putString(P_LANG + "_" + country, lang).apply(); }
                Ch keep = grid.sel();
                applyGroup();
                if (keep != null) grid.focus(keep);
                closeDrop();
                onFocusChanged();
            });
            drop.addView(r, new LinearLayout.LayoutParams(-1, -2));
            if (on) focusMe = r;
        }
        showDrop(chip, opts.size(), focusMe);
    }

    private void showDrop(TextView chip, int n, View focusMe) {
        int[] at = new int[2], rt = new int[2];
        chip.getLocationInWindow(at);
        root.getLocationInWindow(rt);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(V.dp(270), Math.min(V.dp(36) * n + V.dp(16), V.dp(400)));
        p.leftMargin = at[0] - rt[0];
        p.topMargin = at[1] - rt[1] + chip.getHeight() + V.dp(6);
        p.height = Math.min(p.height, U.H - p.topMargin - V.dp(8)); // a long list ends on the screen at every size
        dropScroll.setLayoutParams(p);
        dropScroll.setVisibility(View.VISIBLE);
        dropScroll.bringToFront();
        dropScroll.scrollTo(0, 0);
        openChip = chip;
        (focusMe != null ? focusMe : drop.getChildAt(0)).requestFocus();
    }

    private void openSources() {
        drop.removeAllViews();
        LinkedHashMap<String, Integer> opts = new LinkedHashMap<>();
        int total = 0, ok = 0;
        Map<String, Integer> cnt = new HashMap<>();
        for (Ch c : all) {
            if (!matchCat(c, cat) || !matchLang(c, lang)) continue;
            total++;
            if (c.works) ok++;
            for (String x : c.srcs) cnt.put(x, cnt.containsKey(x) ? cnt.get(x) + 1 : 1);
        }
        opts.put("working", ok);
        opts.put("all", total);
        for (String k : SOURCES.keySet()) if (cnt.containsKey(k)) opts.put(k, cnt.get(k));
        View focusMe = null;
        for (final Map.Entry<String, Integer> e : opts.entrySet()) {
            final LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(V.dp(12), V.dp(9), V.dp(12), V.dp(9));
            r.setFocusable(true);
            boolean on = e.getKey().equals(srcF);
            r.addView(V.text(this, (on ? "✓  " : "") + srcName(e.getKey()).replace("✓ ", ""), 13, 700, on ? V.accent() : V.TEXT), new LinearLayout.LayoutParams(0, -2, 1f));
            r.addView(V.text(this, String.valueOf(e.getValue()), 11, 600, 0x80FFFFFF));
            r.setOnFocusChangeListener((v, has) -> v.setBackground(has ? V.shape(0x29FFFFFF, 10, 0) : null));
            r.setOnClickListener(v -> {
                srcF = e.getKey();
                if (!Playlist.CC.equals(country) && !Addons.isTvCc(country)) prefs.edit().putString(P_SRC_F, srcF).apply();
                Ch keep = grid.sel();
                applyGroup();
                if (keep != null) grid.focus(keep);
                closeDrop();
                onFocusChanged();
            });
            drop.addView(r, new LinearLayout.LayoutParams(-1, -2));
            if (on) focusMe = r;
        }
        showDrop(chipSrc, opts.size(), focusMe);
    }

    private void openCountries() {
        drop.removeAllViews();
        View focusMe = null;
        final Map<String, String[]> opts = countryOptions();
        for (final Map.Entry<String, String[]> e : opts.entrySet()) {
            final String[] c = e.getValue();
            final LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(V.dp(12), V.dp(9), V.dp(12), V.dp(9));
            r.setFocusable(true);
            boolean on = e.getKey().equals(country);
            TextView n = V.text(this, (on ? "✓  " : "") + c[0] + "  " + c[1], 13, 700, on ? V.accent() : V.TEXT);
            n.setSingleLine(true);
            n.setEllipsize(TextUtils.TruncateAt.END);
            r.addView(n, new LinearLayout.LayoutParams(0, -2, 1f));
            String guides = Integer.parseInt(c[3]) > 0 ? "  \u00b7  " + Tr.s(R.string.gd_country_guide, Integer.parseInt(c[3])) : "";
            r.addView(V.text(this, c[2] + guides, 10.5f, 600, 0x80FFFFFF));
            r.setOnFocusChangeListener((v, has) -> v.setBackground(has ? V.shape(0x29FFFFFF, 10, 0) : null));
            r.setOnClickListener(v -> {
                closeDrop();
                if (e.getKey().equals(country)) return;
                waitingIntent = null; // picked here: a channel that waited for the add-ons (a cold start) is dropped
                country = e.getKey();
                prefs.edit().putString(P_CC, country).apply();
                srcF = savedSrcF();
                loadFilters();
                all.clear(); rows.clear(); grid.setRows(rows);
                iTitle.setText(Tr.s(R.string.gd_loading_country, c[1])); iMeta.setText(""); iDesc.setText(""); iNext.setText(""); iChan.setText("");
                updateChips();
                load();
            });
            drop.addView(r, new LinearLayout.LayoutParams(-1, -2));
            if (on) focusMe = r;
        }
        if (opts.isEmpty()) return;
        showDrop(chipCc, opts.size(), focusMe);
    }

    private void closeDrop() {
        dropScroll.setVisibility(View.GONE);
        if (openChip != null) openChip.requestFocus();
    }

    private boolean dropOpen() { return dropScroll.getVisibility() == View.VISIBLE; }

    private void focusChips() {
        if (mode != GRID) setMode(GRID);
        chipCc.requestFocus();
    }

    private void focusGrid() { root.requestFocus(); }

    // ------------------------------------------------------------------ menu

    private void openMenu(final Ch c) {
        if (c == null) return;
        menu.removeAllViews();
        menu.addView(V.text(this, c.name, 14, 800, V.TEXT), lp(-1, -2, 10, 6, 10, 10));
        final boolean fav = favs.contains(c.key());
        menuItem(fav ? "\u2605  " + Tr.s(R.string.gd_fav_remove) : "\u2606  " + Tr.s(R.string.gd_fav_add), () -> {
            if (fav) favs.remove(c.key()); else favs.add(c.key());
            prefs.edit().putStringSet(P_FAV, new HashSet<>(favs)).apply();
            if ("fav".equals(cat)) applyGroup();
            grid.invalidate();
        });
        menuItem("\u25b6  " + Tr.s(R.string.gd_watch_full), () -> watch(c));
        // the Nuvio link and languages are the free channels' (Vesper's own Live TV add-on)
        boolean free = !Playlist.CC.equals(c.cc) && !Addons.isTvCc(c.cc);
        if (free) menuItem("\u25c6  " + Tr.s(R.string.open_in, "Nuvio"), () -> openInNuvio(c));
        menuItem("\u2630  " + Tr.s(R.string.gd_category), () -> { focusChips(); openDrop(chipCat); });
        if (free) menuItem("\u6587  " + Tr.s(R.string.gd_language), () -> { focusChips(); chipLang.requestFocus(); openDrop(chipLang); });
        if (c.streams != null && c.streams.length() > 1)
            menuItem("\u21c4  " + Tr.s(R.string.gd_try_link, c.streams.length()), () -> { if (playing == c) nextStream(); else play(c, 1); });
        menu.setVisibility(View.VISIBLE);
        menu.getChildAt(1).requestFocus();
    }

    private void menuItem(String label, final Runnable r) {
        TextView t = V.text(this, label, 13, 700, V.TEXT);
        t.setPadding(V.dp(12), V.dp(10), V.dp(12), V.dp(10));
        t.setFocusable(true);
        t.setOnFocusChangeListener((v, has) -> v.setBackground(has ? V.shape(0x26FFFFFF, 10, 0) : null));
        t.setOnClickListener(v -> { closeMenu(); focusGrid(); r.run(); });
        menu.addView(t, new LinearLayout.LayoutParams(-1, -2));
    }

    private void closeMenu() { menu.setVisibility(View.GONE); }
    private boolean menuOpen() { return menu.getVisibility() == View.VISIBLE; }

    private void openInNuvio(Ch c) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("nuvio://meta?type=tv&id=" + Uri.encode("nltv:" + c.cc + ":" + c.id, ":.")));
            i.setPackage(U.nuvioPkg(this));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            stopVideo();
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, Tr.s(R.string.gd_nuvio_missing), Toast.LENGTH_SHORT).show();
        }
    }

    // ------------------------------------------------------------------ playback

    private void watch(Ch c) {
        if (playing != c || !video.isPlaying()) play(c, 0);
        setMode(PLAYER);
    }

    private int playToken;
    private String playingQuality;

    private void play(Ch c, int idx) {
        if (needsLinks(c)) { tuneAddon(c); return; }
        if (idx == 0) c.streams = tryOrder(c); // a new tune: the link that worked last first, ones that just failed last
        if (c.streams == null || idx >= c.streams.length()) {
            U.MAIN.removeCallbacks(audioCheck);
            video.stopPlayback();
            int links = c.streams == null ? 0 : c.streams.length();
            if (links == 0) { showCover(COVER_ERROR, Tr.s(R.string.gd_no_link), null); return; }
            String tip = mode == GRID ? Tr.s(R.string.gd_tip_retry) : Tr.s(R.string.gd_tip_other);
            showCover(COVER_ERROR, Tr.s(R.string.gd_not_working),
                    (links > 1 ? Tr.n(R.plurals.gd_links_failed, links) + " " : "") + Tr.s(R.string.gd_off_air) + " " + tip);
            return;
        }
        playing = c; streamIdx = idx;
        JSONObject s = c.streams.optJSONObject(idx);
        if (s == null) { nextStream(); return; }
        final Map<String, String> h = headers(s);
        final String url = s.optString("u");
        final int token = ++playToken;
        rendered = false;
        U.MAIN.removeCallbacks(audioCheck);
        showCover(COVER_TUNING, Tr.s(R.string.gd_tuning, c.name), null);
        try { video.stopPlayback(); } catch (Exception ignored) {}
        // Android's built-in player starts HLS on the lowest quality and rarely steps up,
        // so pick the sharpest variant (up to 1080p) ourselves and play that directly.
        // Your playlist's (and add-ons') other links (.ts, Xtream /live/ ...) go straight to the player: paid lists
        // often allow one connection at a time or hand out one-time redirect tokens, so an extra look could break them.
        final boolean probe = shouldProbe(c.cc, url);
        final boolean own = Playlist.CC.equals(c.cc) || Addons.isTvCc(c.cc);
        U.IO.execute(() -> {
            String[] best = probe ? bestVariant(url, h, Math.max(1088, U.H + 32), own) : new String[] {url, null};
            U.MAIN.post(() -> {
                if (token != playToken || stopped || isFinishing()) return;
                playingQuality = best[1];
                try {
                    video.setVideoURI(Uri.parse(best[0]), h);
                    video.start();
                    // a link that connects but never sends a picture would say "Tuning…" for ever
                    checkTuning(token, TUNE_LIMIT_MS);
                } catch (Exception e) { failStream(); }
                if (mode == PLAYER) showBanner();
            });
        });
        if (mode == PLAYER) showBanner();
    }

    /** Request headers for a stream link: "a" user agent, "r" referrer, "h" any others (from your playlist). */
    static Map<String, String> headers(JSONObject s) {
        Map<String, String> h = new HashMap<>();
        if (s == null) return h;
        JSONObject x = s.optJSONObject("h");
        if (x != null) {
            for (java.util.Iterator<String> it = x.keys(); it.hasNext() && h.size() < Stremio.MAX_HEADERS; ) {
                String k = it.next(), v = x.optString(k);
                if (Stremio.headerOk(k, v)) h.put(k, v);
            }
        }
        // a header Android's HTTP stack would refuse is left out, rather than the channel failing to tune
        if (s.has("a") && Stremio.headerOk("User-Agent", s.optString("a"))) h.put("User-Agent", s.optString("a"));
        if (s.has("r") && Stremio.headerOk("Referer", s.optString("r"))) h.put("Referer", s.optString("r"));
        return h;
    }

    /**
     * {variant link as written, quality label or null} from an HLS master playlist: the sharpest no taller than
     * {@code maxH} (the most bandwidth among equals), else, when every one is taller, the least tall (sweep, 21 Dec: the
     * tallest won then, a 4K stream on a 1080p TV). One without a size (HLS lets it leave that out) comes after those,
     * the most bandwidth first, and one that says it's sound only comes last: never over a picture (Codex's fifth
     * recheck). Null when it lists none.
     */
    static String[] pickVariant(String text, int maxH) {
        String[] lines = text.split("\r?\n");
        java.util.regex.Pattern res = java.util.regex.Pattern.compile("RESOLUTION=(\\d+)x(\\d+)");
        java.util.regex.Pattern band = java.util.regex.Pattern.compile("[^-]BANDWIDTH=(\\d+)");
        java.util.regex.Pattern codecs = java.util.regex.Pattern.compile("CODECS=\"([^\"]*)\"");
        String fitUri = null, overUri = null, openUri = null, soundUri = null;
        int fitH = -1, overH = Integer.MAX_VALUE;
        long fitBw = -1, overBw = -1, openBw = -1, soundBw = -1;
        for (int i = 0; i < lines.length; i++) {
            String l = lines[i];
            if (!l.startsWith("#EXT-X-STREAM-INF")) continue;
            int hgt = 0; long bw = 0;
            java.util.regex.Matcher m = res.matcher(l);
            if (m.find()) hgt = Integer.parseInt(m.group(2));
            java.util.regex.Matcher mb = band.matcher(l);
            if (mb.find()) bw = Long.parseLong(mb.group(1));
            java.util.regex.Matcher mc = codecs.matcher(l);
            String cs = mc.find() ? mc.group(1) : null;
            String uri = null;
            for (int j = i + 1; j < lines.length; j++) {
                String u = lines[j].trim();
                if (u.isEmpty() || u.startsWith("#")) continue;
                uri = u; break;
            }
            if (uri == null) continue;
            if (hgt > maxH) {
                if (hgt < overH || (hgt == overH && bw > overBw)) { overH = hgt; overBw = bw; overUri = uri; }
            } else if (hgt > 0) {
                if (hgt > fitH || (hgt == fitH && bw > fitBw)) { fitH = hgt; fitBw = bw; fitUri = uri; }
            } else if (soundOnly(cs)) {
                if (bw > soundBw) { soundBw = bw; soundUri = uri; }
            } else if (bw > openBw) { openBw = bw; openUri = uri; }
        }
        if (fitUri != null) return new String[] {fitUri, fitH + "p"};
        if (overUri != null) return new String[] {overUri, overH + "p"};
        if (openUri != null) return new String[] {openUri, null};
        return soundUri == null ? null : new String[] {soundUri, null};
    }

    /** The codecs that are sound, as an HLS list names them (RFC 6381), and a few loose spellings providers write. */
    private static final String[] SOUND_CODECS = {"mp4a", "aac", "ac-3", "ac3", "ec-3", "ec3", "eac3", "ac-4", "opus", "flac", "alac",
            "dts", "mha1", "mha2", "mhm1", "mhm2", "mp3", "vorbis", "ipcm", "fpcm", "lpcm", "iamf"};

    /**
     * A variant whose CODECS name only sound (mp4a, ac-3…): no picture. Only codecs known to be sound make it so: no
     * CODECS, or one Vesper doesn't know (vp08, a picture codec newer than this list), counts as a picture. Subtitles
     * say nothing either way.
     */
    static boolean soundOnly(String codecs) {
        if (codecs == null) return false;
        boolean sound = false;
        for (String c : codecs.split(",")) {
            String k = c.trim().toLowerCase(java.util.Locale.ROOT);
            if (k.isEmpty() || k.startsWith("stpp") || k.startsWith("wvtt")) continue;
            boolean known = false;
            for (String a : SOUND_CODECS) if (k.startsWith(a)) { known = true; break; }
            if (!known) return false;
            sound = true;
        }
        return sound;
    }

    /** Whether to look inside a link for HLS variants first: always for the free lists, only HLS links for your playlist or an add-on. */
    static boolean shouldProbe(String cc, String url) {
        return (!Playlist.CC.equals(cc) && !Addons.isTvCc(cc)) || PlaylistParser.looksHls(url);
    }

    /**
     * {url to play, quality label} for the sharpest variant no taller than maxH; falls back to the original link.
     * {@code keepOriginal} (your playlist): when no variant is picked, play the link as given rather than where it
     * redirected to, whose one-time token this look may already have used.
     */
    static String[] bestVariant(String url, Map<String, String> headers, int maxH, boolean keepOriginal) {
        java.net.HttpURLConnection conn = null;
        java.io.InputStream in = null;
        try {
            conn = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            conn.setInstanceFollowRedirects(true);
            for (Map.Entry<String, String> e : headers.entrySet()) conn.setRequestProperty(e.getKey(), e.getValue());
            if (!headers.containsKey("User-Agent")) conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 11) AppleWebKit/537.36 Chrome/120 Safari/537.36");
            int code = conn.getResponseCode();
            String finalUrl = conn.getURL().toString();
            if (code >= 400) return new String[] {url, null};
            // A video stream rather than a playlist: hand the original link to the player at once (not the
            // redirected one, whose token this look may already have used up).
            String ct = conn.getContentType();
            ct = ct == null ? "" : ct.toLowerCase(Locale.ROOT);
            if ((ct.startsWith("video/") || ct.startsWith("audio/")) && !ct.contains("mpegurl")) return new String[] {url, null};
            in = conn.getInputStream();
            byte[] buf = new byte[131072];
            int n = 0, r;
            while (n < 16 && (r = in.read(buf, n, 16 - n)) > 0) n += r;
            int lead = 0;
            while (lead < n && (buf[lead] == (byte) 0xEF || buf[lead] == (byte) 0xBB || buf[lead] == (byte) 0xBF || buf[lead] <= ' ')) lead++;
            if (!new String(buf, lead, n - lead, StandardCharsets.ISO_8859_1).startsWith("#EXTM3U")) return new String[] {url, null};
            while (n < buf.length && (r = in.read(buf, n, buf.length - n)) > 0) n += r;
            String text = new String(buf, lead, n - lead, StandardCharsets.UTF_8);
            String asIs = keepOriginal ? url : finalUrl;
            if (!text.startsWith("#EXTM3U") || !text.contains("#EXT-X-STREAM-INF")) return new String[] {asIs, null};
            // separate audio tracks only work through the master playlist
            if (text.contains("TYPE=AUDIO") && text.contains("URI=")) return new String[] {asIs, null};
            String[] pick = pickVariant(text, maxH);
            if (pick == null) return new String[] {asIs, null};
            String abs = new java.net.URL(new java.net.URL(finalUrl), pick[0]).toString();
            return new String[] {abs, pick[1]};
        } catch (Exception e) {
            return new String[] {url, null};
        } finally {
            // closed, not only disconnected: a gzipped answer holds an Inflater that only close() lets go of
            if (in != null) try { in.close(); } catch (Exception ignored) {}
            else if (conn != null) try { java.io.InputStream err = conn.getErrorStream(); if (err != null) err.close(); } catch (Exception ignored) {}
            if (conn != null) conn.disconnect();
        }
    }

    private void nextStream() {
        if (playing == null) return;
        play(playing, streamIdx + 1);
    }

    /** The link on now failed (an error, or no picture in time): remembered (see {@link LinkMemory}), then the next. */
    private void failStream() {
        if (playing == null) return;
        LINKS.failed(playing.key(), urlAt(playing, streamIdx), android.os.SystemClock.elapsedRealtime()); // not the wall clock (see LinkMemory)
        nextStream();
    }

    private static String urlAt(Ch c, int idx) {
        JSONObject s = c.streams == null ? null : c.streams.optJSONObject(idx);
        return s == null ? "" : s.optString("u");
    }

    /** A channel's links in the order to try them (see {@link LinkMemory}); the same array when nothing moves. */
    private static JSONArray tryOrder(Ch c) {
        if (c.streams == null || c.streams.length() < 2) return c.streams;
        List<String> urls = new ArrayList<>();
        for (int i = 0; i < c.streams.length(); i++) urls.add(urlAt(c, i));
        int[] order = LINKS.order(c.key(), urls, android.os.SystemClock.elapsedRealtime());
        boolean moved = false;
        for (int i = 0; i < order.length; i++) if (order[i] != i) moved = true;
        if (!moved) return c.streams;
        JSONArray out = new JSONArray();
        for (int i : order) out.put(c.streams.opt(i));
        return out;
    }

    private static final LinkMemory LINKS = new LinkMemory();

    /**
     * What tuning learned about each channel's links while Vesper runs: the link that last showed a picture is tried
     * first next time, and one that failed in the last {@link #FAILED_MS} is tried last (the one that failed longest
     * ago first), so a channel doesn't start on a dead link on every visit. A link is known by a hash of it without
     * its query (an add-on's links carry tokens that change with every fetch), so no link, and no playlist login in
     * one, is kept; in memory only, for at most {@link #MAX_CHANNELS} channels. Times are the TV's uptime
     * (SystemClock.elapsedRealtime), which a clock correction after boot can't move. A failed link stays behind the
     * others until the channel's links are read again, also once its 3 hours are up. Plain Java, so the host checks
     * run it; main thread.
     */
    static final class LinkMemory {
        static final long FAILED_MS = 3 * 60 * 60_000L;
        static final int MAX_CHANNELS = 300, MAX_FAILED = 12;

        private static final class Seen {
            String good;
            final java.util.LinkedHashMap<String, Long> failed = new java.util.LinkedHashMap<>();
        }

        private final java.util.LinkedHashMap<String, Seen> byChannel = new java.util.LinkedHashMap<String, Seen>(16, 0.75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<String, Seen> e) {
                return size() > MAX_CHANNELS;
            }
        };

        /** A link as it's remembered: a hash of it up to its query, and its length. */
        static String linkKey(String url) {
            if (url == null) url = "";
            int end = url.length(), q = url.indexOf('?'), h = url.indexOf('#');
            if (q >= 0) end = q;
            if (h >= 0 && h < end) end = h;
            String bare = url.substring(0, end);
            return Integer.toHexString(bare.hashCode()) + ":" + bare.length();
        }

        private Seen seen(String channel) {
            Seen s = byChannel.get(channel);
            if (s == null) {
                s = new Seen();
                byChannel.put(channel, s);
            }
            return s;
        }

        void worked(String channel, String url) {
            Seen s = seen(channel);
            String k = linkKey(url);
            s.good = k;
            s.failed.remove(k);
        }

        void failed(String channel, String url, long now) {
            Seen s = seen(channel);
            String k = linkKey(url);
            if (k.equals(s.good)) s.good = null;
            s.failed.remove(k); // to the end: the newest failure
            s.failed.put(k, now);
            while (s.failed.size() > MAX_FAILED) {
                java.util.Iterator<String> it = s.failed.keySet().iterator();
                it.next();
                it.remove();
            }
        }

        /** The order to try {@code urls} in, as their indices. */
        int[] order(String channel, List<String> urls, long now) {
            int n = urls.size();
            Seen s = byChannel.get(channel);
            List<Integer> first = new ArrayList<>(), rest = new ArrayList<>(), last = new ArrayList<>();
            final long[] failedAt = new long[n];
            for (int i = 0; i < n; i++) {
                String k = linkKey(urls.get(i));
                Long f = s == null ? null : s.failed.get(k);
                if (f != null && now - f < FAILED_MS) {
                    failedAt[i] = f;
                    last.add(i);
                } else if (s != null && k.equals(s.good) && first.isEmpty()) {
                    first.add(i);
                } else {
                    rest.add(i);
                }
            }
            java.util.Collections.sort(last, (a, b) -> Long.compare(failedAt[a], failedAt[b]));
            int[] out = new int[n];
            int j = 0;
            for (int i : first) out[j++] = i;
            for (int i : rest) out[j++] = i;
            for (int i : last) out[j++] = i;
            return out;
        }
    }

    /** What covers the picture: nothing, a black tuning screen, "Buffering…" over the picture, an error or "Audio only". */
    /**
     * Moves on to the next link once this one has tuned for {@link #TUNE_LIMIT_MS} without a picture. The limit counts
     * from when its player really opened: a link that first waited for an older player to let go of the picture
     * gets its full time (1.7.0; before, the wait ate into it).
     */
    private void checkTuning(final int token, long delay) {
        U.MAIN.postDelayed(() -> {
            if (token != playToken || stopped || isFinishing()) return;
            long left = LiveVideo.Surfaces.tuneLeft(video.waiting(), android.os.SystemClock.elapsedRealtime(), video.openedAt(), TUNE_LIMIT_MS);
            if (left > 0) checkTuning(token, left);
            else if (tuneStuck(rendered, coverKind)) failStream();
        }, delay);
    }

    /** After {@link #TUNE_LIMIT_MS}: still no first frame, and it isn't a radio station playing its sound. */
    static boolean tuneStuck(boolean rendered, int coverKind) {
        return !rendered && coverKind != COVER_AUDIO && coverKind != COVER_ERROR;
    }

    private void showCover(int kind, String title, String sub) {
        coverKind = kind;
        if (kind == COVER_NONE) { cover.setVisibility(View.GONE); return; }
        boolean big = kind == COVER_ERROR || kind == COVER_AUDIO;
        cover.setBackgroundColor(kind == COVER_BUFFERING ? 0x00000000 : kind == COVER_ERROR ? 0xFF07080B : 0xFF000000);
        coverIcon.setVisibility(kind == COVER_ERROR ? View.VISIBLE : View.GONE);
        status.setText(title == null ? "" : title);
        status.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, V.dpf(big ? 15 : 13));
        status.setTypeface(V.font(this, big ? 800 : 600));
        status.setTextColor(big ? V.TEXT : 0xCCFFFFFF);
        statusSub.setText(sub == null ? "" : sub);
        statusSub.setVisibility(TextUtils.isEmpty(sub) ? View.GONE : View.VISIBLE);
        cover.setVisibility(View.VISIBLE);
    }

    /** A small "no signal" mark for the error state: three arcs with a line through them, on a faint disc. */
    static final class NoSignal extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF o = new RectF();
        NoSignal(Context c) { super(c); p.setStrokeCap(Paint.Cap.ROUND); }
        @Override protected void onDraw(Canvas cv) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f, r = Math.min(getWidth(), getHeight()) / 2f;
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x14FFFFFF);
            cv.drawCircle(cx, cy, r, p);
            p.setColor(0xFFF4F5F7);
            float base = cy + r * 0.3f;
            cv.drawCircle(cx, base, r * 0.06f, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(r * 0.08f);
            for (int i = 1; i <= 3; i++) {
                float rr = r * 0.19f * i;
                o.set(cx - rr, base - rr, cx + rr, base + rr);
                cv.drawArc(o, 225, 90, false, p);
            }
            cv.drawLine(cx - r * 0.42f, cy - r * 0.46f, cx + r * 0.42f, cy + r * 0.38f, p);
        }
    }

    private void stopVideo() {
        playToken++;
        U.MAIN.removeCallbacks(previewTask);
        U.MAIN.removeCallbacks(audioCheck);
        try { video.stopPlayback(); } catch (Exception ignored) {}
        // the last frame would otherwise show when you come back, before the preview restarts
        if (cover != null) showCover(COVER_TUNING, "", null);
    }

    private void zap(int dir) {
        if (rows.isEmpty()) return;
        int i = rows.indexOf(playing);
        i = ((i < 0 ? 0 : i + dir) % rows.size() + rows.size()) % rows.size();
        Ch c = rows.get(i);
        grid.focus(c);
        play(c, 0);
        showBanner();
    }

    private void showBanner() {
        Ch c = playing;
        if (c == null) return;
        long t = System.currentTimeMillis() / 1000;
        Prog[] cn = curNext(c, t);
        bChan.setText(c.num + "   " + c.name);
        bTitle.setText(cn[0] != null ? cn[0].t : c.name);
        bTime.setText((playingQuality != null ? playingQuality + "   ·   " : "") + (cn[0] != null ? fmt(cn[0].s) + " – " + fmt(cn[0].e) : fmt(t)));
        bNext.setText(cn[1] != null ? Tr.s(R.string.gd_next) + "  " + fmt(cn[1].s) + "  " + cn[1].t : "");
        setFill(bFill, V.dp(260), cn[0]);
        bLogo.setImageDrawable(null);
        if (c.logo != null) Img.load(this, c.logo, V.dp(140), b -> { if (b != null && playing == c) showLogo(bLogo, b); });
        banner.animate().cancel();
        banner.setAlpha(1f);
        U.MAIN.removeCallbacks(hideBanner);
        U.MAIN.postDelayed(hideBanner, 5000);
    }

    private void schedulePreview(long ms) {
        U.MAIN.removeCallbacks(previewTask);
        U.MAIN.postDelayed(previewTask, ms);
    }

    private void previewFocused() {
        if (mode != GRID || isFinishing()) return;
        Ch c = grid.sel();
        if (c != null && (c != playing || !video.isPlaying())) play(c, 0);
    }

    // ------------------------------------------------------------------ info panel

    private void onFocusChanged() {
        updateInfo();
        U.MAIN.removeCallbacks(infoTask);
        U.MAIN.postDelayed(infoTask, 350);
        if (mode == GRID) schedulePreview(1500);
    }

    private void loadFullForFocus() {
        final Ch c = grid.sel();
        if (c == null) return;
        if (Addons.isTvCc(c.cc)) {
            // the focused channel first, then the next few on screen, so their rows fill in as well
            int at = rows.indexOf(c);
            List<Ch> want = new ArrayList<>();
            for (int i = Math.max(0, at); i >= 0 && i < rows.size() && i <= at + 6; i++) want.add(rows.get(i));
            if (want.isEmpty()) want.add(c);
            scheduleWanted = want;
            for (Ch r : want) if (!r.full && r.aoMeta) loadAddonSchedule(r);
            return;
        }
        if (!scheduleWanted.isEmpty()) scheduleWanted = new ArrayList<>(); // another list now: skip what's queued
        if (c.full || !c.guide || c.loadingFull) return; // once at a time: moving on and back doesn't ask twice
        c.loadingFull = true;
        final String url = RAW + "g/" + c.cc + "/" + enc(c.id) + ".json";
        U.IO.execute(() -> {
            try {
                final List<Prog> l = parseProgs(new JSONArray(Http.get(url)));
                U.MAIN.post(() -> {
                    c.loadingFull = false;
                    if (!l.isEmpty()) { c.progs = l; c.fullAt = System.currentTimeMillis(); }
                    c.full = true;
                    grid.invalidate();
                    if (grid.sel() == c) updateInfo();
                });
            } catch (Exception e) { U.MAIN.post(() -> { c.loadingFull = false; c.full = true; }); }
        });
    }

    private static String enc(String s) {
        try { return URLEncoder.encode(s, "UTF-8").replace("+", "%20"); } catch (Exception e) { return s; }
    }

    private void updateInfo() {
        Ch c = grid.sel();
        if (c == null) return;
        Prog p = grid.selProg();
        long t = System.currentTimeMillis() / 1000;
        if (p == null) {
            // the name is the title here, so the line above says where it's from instead of repeating it
            String cat1 = c.cats.length > 0 ? catName(c.cats[0]) : null;
            boolean showCat = cat1 != null && !"Other".equals(cat1) && !Tr.s(R.string.gd_other).equals(cat1);
            iChan.setText(c.num + (showCat ? "  ·  " + cat1 : "") + (favs.contains(c.key()) ? "  ★" : ""));
            iTitle.setText(c.name);
            boolean aoBusy = Addons.isTvCc(c.cc) && !c.full && !c.loadingFull
                    && System.currentTimeMillis() - c.aoFailAt < SCHEDULE_RETRY_MS;
            boolean loadingGuide = (plGuideLoading && Playlist.CC.equals(c.cc) && !c.guide)
                    || (Addons.isTvCc(c.cc) && !c.full && !aoBusy);
            iMeta.setText(aoBusy ? Tr.s(R.string.gd_addon_guide_busy)
                    : loadingGuide ? Tr.s(R.string.gd_loading_the_guide) : c.guide ? Tr.s(R.string.gd_no_listing) : Tr.s(R.string.gd_no_guide_channel));
            iDesc.setText(c.about != null ? c.about : ""); // an add-on's own text: often what's on now and next
            int links = c.streams == null ? 0 : c.streams.length();
            iNext.setText(links > 1 ? Tr.n(R.plurals.gd_links, links) + "  \u00b7  " + Tr.s(R.string.gd_hold_ok_other) : "");
            iBar.setVisibility(View.INVISIBLE);
        } else {
            iChan.setText(c.num + "  ·  " + c.name + (favs.contains(c.key()) ? "  ★" : ""));
            iTitle.setText(p.t);
            String when = p.s <= t && p.e > t ? Tr.s(R.string.gd_on_now) + "  \u00b7  " + Tr.n(R.plurals.gd_min_left, (int) Math.max(1, (p.e - t) / 60))
                    : (p.s > t ? (sameDay(p.s, t) ? Tr.s(R.string.gd_today) : DAY.format(p.s * 1000)) : Tr.s(R.string.gd_ended)); // the times follow
            iMeta.setText(when + "  ·  " + fmt(p.s) + " – " + fmt(p.e) + (p.cat != null ? "  ·  " + p.cat : ""));
            iDesc.setText(p.desc != null ? p.desc : (p.sub != null ? p.sub : ""));
            Prog n = after(c, p);
            iNext.setText(n != null ? Tr.s(R.string.gd_then) + "  " + fmt(n.s) + "  " + n.t : "");
            boolean live = p.s <= t && p.e > t;
            iBar.setVisibility(live ? View.VISIBLE : View.INVISIBLE);
            if (live) setFill(iBarFill, V.dp(180), p);
        }
        iLogo.setImageDrawable(null);
        if (c.logo != null) {
            final Ch target = c;
            Bitmap b = Img.cached(c.logo, V.dp(64));
            if (b != null) showLogo(iLogo, b);
            else Img.load(this, c.logo, V.dp(64), bm -> { if (bm != null && grid.sel() == target) showLogo(iLogo, bm); });
        }
    }

    private void setFill(View fill, int width, Prog p) {
        long t = System.currentTimeMillis() / 1000;
        float f = p == null || p.e <= p.s ? 0 : Math.max(0, Math.min(1, (t - p.s) / (float) (p.e - p.s)));
        ViewGroup.LayoutParams lp = fill.getLayoutParams();
        lp.width = Math.round(width * f);
        fill.setLayoutParams(lp);
    }

    private boolean sameDay(long a, long b) { return DAY.format(a * 1000).equals(DAY.format(b * 1000)); }
    private String fmt(long ts) {
        boolean h24 = prefs == null || prefs.getBoolean(U.P_CLOCK_24H, true);
        return (h24 ? HM24 : HM12).format(ts * 1000);
    }

    static Prog[] curNext(Ch c, long t) {
        Prog cur = null, next = null;
        for (Prog p : c.progs) {
            if (p.s <= t && p.e > t) cur = p;
            else if (p.s > t && next == null) next = p;
        }
        return new Prog[] {cur, next};
    }

    private static Prog after(Ch c, Prog p) {
        int i = c.progs.indexOf(p);
        return i >= 0 && i + 1 < c.progs.size() ? c.progs.get(i + 1) : null;
    }

    // ------------------------------------------------------------------ keys

    private boolean okDown;

    @Override
    public boolean onKeyDown(int code, KeyEvent e) {
        if (dropOpen()) {
            if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT) { closeDrop(); return true; }
            return super.onKeyDown(code, e);
        }
        if (menuOpen()) {
            if (code == KeyEvent.KEYCODE_BACK) { closeMenu(); focusGrid(); return true; }
            return super.onKeyDown(code, e);
        }
        if (chipBar.hasFocus()) {
            if (code == KeyEvent.KEYCODE_DPAD_DOWN || code == KeyEvent.KEYCODE_BACK) { focusGrid(); return true; }
            if (code == KeyEvent.KEYCODE_DPAD_UP) return true;
            return super.onKeyDown(code, e);
        }
        boolean center = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER;
        if (mode == PLAYER) {
            switch (code) {
                case KeyEvent.KEYCODE_DPAD_UP: case KeyEvent.KEYCODE_CHANNEL_UP: zap(-1); return true;
                case KeyEvent.KEYCODE_DPAD_DOWN: case KeyEvent.KEYCODE_CHANNEL_DOWN: zap(1); return true;
                case KeyEvent.KEYCODE_DPAD_LEFT: setMode(OVERLAY); onFocusChanged(); return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT: case KeyEvent.KEYCODE_INFO: showBanner(); return true;
                case KeyEvent.KEYCODE_MENU: openMenu(playing); return true;
                case KeyEvent.KEYCODE_BACK: setMode(GRID); return true;
            }
            if (center) { if (e.getRepeatCount() == 0) { e.startTracking(); okDown = true; } return true; }
            return super.onKeyDown(code, e);
        }
        // GRID / OVERLAY
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP:
                if (mode == GRID && grid.atTop()) { focusChips(); return true; }
                grid.move(-1); onFocusChanged(); return true;
            case KeyEvent.KEYCODE_DPAD_DOWN: grid.move(1); onFocusChanged(); return true;
            case KeyEvent.KEYCODE_CHANNEL_UP: case KeyEvent.KEYCODE_PAGE_UP: grid.move(-grid.visibleRows()); onFocusChanged(); return true;
            case KeyEvent.KEYCODE_CHANNEL_DOWN: case KeyEvent.KEYCODE_PAGE_DOWN: grid.move(grid.visibleRows()); onFocusChanged(); return true;
            case KeyEvent.KEYCODE_DPAD_LEFT: if (!grid.step(-1)) { if (mode == GRID) focusChips(); } else onFocusChanged(); return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT: grid.step(1); onFocusChanged(); return true;
            case KeyEvent.KEYCODE_MENU: openMenu(grid.sel()); return true;
            case KeyEvent.KEYCODE_BACK:
                if (mode == OVERLAY) { setMode(PLAYER); return true; }
                if (grid.offNow()) { grid.toNow(); onFocusChanged(); return true; }
                finish(); return true;
        }
        if (center) { if (e.getRepeatCount() == 0) { e.startTracking(); okDown = true; } return true; }
        return super.onKeyDown(code, e);
    }

    @Override
    public boolean onKeyLongPress(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
            okDown = false;
            openMenu(mode == PLAYER ? playing : grid.sel());
            return true;
        }
        return super.onKeyLongPress(code, e);
    }

    @Override
    public boolean onKeyUp(int code, KeyEvent e) {
        boolean center = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER;
        if (center && okDown && !dropOpen() && !menuOpen() && !chipBar.hasFocus()) {
            okDown = false;
            if (e.isCanceled()) return true;
            if (mode == PLAYER) { setMode(OVERLAY); onFocusChanged(); }
            else if (rows.isEmpty()) focusChips();
            else { Ch c = grid.sel(); if (c != null) watch(c); }
            return true;
        }
        return super.onKeyUp(code, e);
    }

    // ------------------------------------------------------------------ the grid

    final class Grid extends View {
        private List<Ch> list = new ArrayList<>();
        private int sel = 0, top = 0;
        private long cursor;          // time the focus follows across rows
        private long t0;              // left edge of the time axis
        private final float rowH = V.dpf(44), headH = V.dpf(28), chanW = V.dpf(196), pxMin = V.dpf(4.2f);
        private final float padX = V.pxf(V.edge(GuideActivity.this) * 0.75f);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final TextPaint txt = new TextPaint(Paint.ANTI_ALIAS_FLAG), small = new TextPaint(Paint.ANTI_ALIAS_FLAG), num = new TextPaint(Paint.ANTI_ALIAS_FLAG),
                mono = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        /** Draws a dark logo as a white silhouette (the treatment Home's "Also live" chips use). */
        private final Paint silhouette = new Paint(Paint.FILTER_BITMAP_FLAG);
        private LinearGradient bottomFade;

        Grid(Context c) {
            super(c);
            txt.setTypeface(V.font(c, 700)); txt.setTextSize(V.dpf(12.5f)); txt.setColor(V.TEXT);
            small.setTypeface(V.font(c, 600)); small.setTextSize(V.dpf(10.5f)); small.setColor(0x99FFFFFF);
            num.setTypeface(V.font(c, 700)); num.setTextSize(V.dpf(10.5f)); num.setColor(0x80FFFFFF);
            mono.setTypeface(V.font(c, 800)); mono.setTextSize(V.dpf(10)); mono.setTextAlign(Paint.Align.CENTER);
            silhouette.setColorFilter(new android.graphics.PorterDuffColorFilter(0xEBFFFFFF, android.graphics.PorterDuff.Mode.SRC_IN));
            toNowEdge();
        }

        void setRows(List<Ch> l) {
            Ch keep = sel();
            list = new ArrayList<>(l);
            sel = 0; top = 0;
            if (keep != null) { int i = list.indexOf(keep); if (i >= 0) sel = i; }
            ensureVisible();
            invalidate();
        }

        boolean atTop() { return sel <= 0; }

        Ch sel() { return sel >= 0 && sel < list.size() ? list.get(sel) : null; }

        void focus(Ch c) {
            int i = list.indexOf(c);
            if (i >= 0) { sel = i; cursor = Math.max(cursor, now()); ensureVisible(); invalidate(); }
        }

        int visibleRows() { return Math.max(1, (int) ((getHeight() - headH) / rowH)); }

        private long now() { return System.currentTimeMillis() / 1000; }

        private void toNowEdge() {
            long n = now();
            t0 = n - (n % 1800);
            cursor = n;
        }

        boolean offNow() { return cursor > now() + 60 || t0 > leftEdge(); }
        void toNow() { toNowEdge(); invalidate(); }

        Prog selProg() {
            Ch c = sel();
            if (c == null) return null;
            if (cursor < now()) cursor = now();
            for (Prog p : c.progs) if (p.s <= cursor && p.e > cursor) return p;
            return null;
        }

        void move(int d) {
            if (list.isEmpty()) return;
            sel = Math.max(0, Math.min(list.size() - 1, sel + d));
            ensureVisible();
            invalidate();
        }

        private long leftEdge() { long n = now(); return n - (n % 1800); }

        /** Moves to the previous/next programme; returns false at the left edge. */
        boolean step(int d) {
            Ch c = sel();
            if (c == null) return d > 0;
            long n = now(), le = leftEdge();
            Prog p = selProg();
            if (d < 0) {
                if (p != null) {
                    if (p.s <= le) return false;
                    Prog prev = null;
                    for (Prog q : c.progs) if (q.e <= p.s) prev = q;
                    cursor = prev != null ? Math.max(prev.s, le) : Math.max(le, p.s - 1800);
                    if (cursor <= n && (prev == null || prev.e > n)) cursor = Math.max(cursor, n);
                } else {
                    if (cursor - 1800 < le) { if (cursor <= n + 60) return false; cursor = n; }
                    else cursor -= 1800;
                }
            } else {
                if (p != null) {
                    Prog nx = null;
                    for (Prog q : c.progs) if (q.s >= p.e) { nx = q; break; }
                    cursor = nx != null ? nx.s : p.e;
                } else cursor += 1800;
                cursor = Math.min(cursor, n + 3 * 86400);
            }
            keepCursorVisible();
            invalidate();
            return true;
        }

        private void keepCursorVisible() {
            float w = getWidth() - padX * 2 - chanW;
            long span = (long) (w / pxMin * 60);
            if (cursor < t0) t0 = cursor - (cursor % 1800);
            if (cursor > t0 + span - 1800) t0 = cursor - (cursor % 1800) - 1800;
            t0 = Math.max(t0, leftEdge());
        }

        private void ensureVisible() {
            int vis = visibleRows();
            if (sel < top + 1) top = Math.max(0, sel - 1);
            if (sel > top + vis - 2) top = Math.max(0, sel - vis + 2);
            top = Math.max(0, Math.min(top, Math.max(0, list.size() - vis)));
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            ensureVisible();
            bottomFade = new LinearGradient(0, h - V.dpf(12), 0, h, 0x0007080B, 0xFF07080B, Shader.TileMode.CLAMP);
        }

        @Override
        protected void onDraw(Canvas cv) {
            float W = getWidth(), H = getHeight();
            t0 = Math.max(t0, leftEdge());
            float gx = padX + chanW;           // where programmes start
            float gw = W - padX - gx;
            long n = now();
            int accent = V.accent();
            boolean overlay = mode == OVERLAY;

            // time header
            small.setColor(0x99FFFFFF);
            for (long t = t0; ; t += 1800) {
                float x = gx + (t - t0) / 60f * pxMin;
                if (x > W - padX) break;
                cv.drawText(fmt(t), x + V.dpf(6), headH - V.dpf(10), small);
                fill.setColor(0x1FFFFFFF);
                cv.drawRect(x, headH - V.dpf(6), x + V.dpf(1), headH, fill);
            }
            if (sel() != null && !sameDay(t0, n)) cv.drawText(DAY.format(t0 * 1000), padX, headH - V.dpf(10), small);

            // now line, behind the rows so it never runs through a title (the dot on top marks it)
            float nx = gx + (n - t0) / 60f * pxMin;
            boolean nowShown = nx >= gx && nx <= W - padX;
            if (nowShown) {
                fill.setColor(0x73FF5A5A);
                cv.drawRect(nx - V.dpf(1), headH, nx + V.dpf(1), H, fill);
            }
            boolean plLoading = plGuideLoading && Playlist.CC.equals(country);

            int vis = (int) Math.ceil((H - headH) / rowH);
            for (int i = 0; i < vis && top + i < list.size(); i++) {
                Ch c = list.get(top + i);
                float y = headH + i * rowH;
                boolean isSel = top + i == sel;
                // channel cell
                r.set(padX, y + V.dpf(2), padX + chanW - V.dpf(6), y + rowH - V.dpf(2));
                fill.setColor(isSel ? 0x2EFFFFFF : (overlay ? 0x14FFFFFF : 0x0DFFFFFF));
                cv.drawRoundRect(r, V.dpf(8), V.dpf(8), fill);
                num.setColor(c == playing ? accent : 0x80FFFFFF);
                cv.drawText(String.valueOf(c.num), padX + V.dpf(8), y + rowH / 2 + V.dpf(4), num);
                float lx = padX + V.dpf(34);
                Bitmap b = c.logo == null || failed.contains(c.logo) ? null : Img.cached(c.logo, V.dp(64));
                if (b != null) {
                    float bh = rowH - V.dpf(16), bw = Math.min(V.dpf(44), bh * b.getWidth() / Math.max(1f, b.getHeight()));
                    float bx = lx + (V.dpf(44) - bw) / 2;
                    r.set(bx, y + (rowH - bh) / 2, bx + bw, y + (rowH + bh) / 2);
                    cv.drawBitmap(b, null, r, darkLogo(b) ? silhouette : null);
                } else {
                    if (c.logo != null && !failed.contains(c.logo) && !loading.contains(c.logo)) {
                        final String u = c.logo;
                        loading.add(u);
                        Img.load(GuideActivity.this, u, V.dp(64), bm -> { loading.remove(u); if (bm == null) failed.add(u); invalidate(); });
                    }
                    if (c.logo == null || failed.contains(c.logo)) {
                        // no logo (or a broken one): the channel's initials on a small tile
                        float side = rowH - V.dpf(16);
                        float mx = lx + (V.dpf(44) - side) / 2;
                        r.set(mx, y + (rowH - side) / 2, mx + side, y + (rowH + side) / 2);
                        fill.setColor(0x1AFFFFFF);
                        cv.drawRoundRect(r, V.dpf(6), V.dpf(6), fill);
                        mono.setColor(isSel ? V.TEXT : 0xCCFFFFFF);
                        cv.drawText(monogram(c.name), r.centerX(), r.centerY() + V.dpf(3.5f), mono);
                    }
                }
                drawName(cv, (favs.contains(c.key()) ? "★ " : "") + c.name, lx + V.dpf(52), y, chanW - V.dpf(100), isSel);

                // programmes
                cv.save();
                cv.clipRect(gx, y, W - padX, y + rowH);
                boolean any = false;
                for (Prog p : c.progs) {
                    float x1 = gx + (p.s - t0) / 60f * pxMin, x2 = gx + (p.e - t0) / 60f * pxMin;
                    if (x2 < gx || x1 > W - padX) continue;
                    any = true;
                    boolean focused = isSel && p.s <= cursor && p.e > cursor;
                    boolean live = p.s <= n && p.e > n;
                    r.set(Math.max(x1, gx - V.dpf(8)) + V.dpf(2), y + V.dpf(2), x2 - V.dpf(2), y + rowH - V.dpf(2));
                    fill.setColor(focused ? accent : live ? (overlay ? 0x29FFFFFF : 0x1FFFFFFF) : (overlay ? 0x14FFFFFF : 0x0DFFFFFF));
                    cv.drawRoundRect(r, V.dpf(8), V.dpf(8), fill);
                    if (live && !focused && nx > r.left) {
                        // the part already shown, a shade lighter (the now line itself stays behind the text)
                        cv.save();
                        cv.clipRect(r.left, r.top, Math.min(nx, r.right), r.bottom);
                        fill.setColor(0x0FFFFFFF);
                        cv.drawRoundRect(r, V.dpf(8), V.dpf(8), fill);
                        cv.restore();
                    }
                    float tx = Math.max(x1, gx) + V.dpf(10), avail = x2 - V.dpf(10) - tx;
                    // too narrow for a readable title ("S…"): leave the cell empty, the info panel names it
                    if (avail >= V.dpf(34)) {
                        txt.setColor(focused ? V.INK : (p.e <= n ? 0x73FFFFFF : 0xE6FFFFFF));
                        cv.drawText(TextUtils.ellipsize(p.t, txt, avail, TextUtils.TruncateAt.END).toString(), tx, y + rowH / 2 - V.dpf(1), txt);
                        String when = fmt(p.s) + " – " + fmt(p.e);
                        if (small.measureText(when) <= avail) {
                            small.setColor(focused ? 0xB3000000 : 0x80FFFFFF);
                            cv.drawText(when, tx, y + rowH / 2 + V.dpf(13), small);
                        }
                    }
                }
                if (!any) {
                    // no programmes: say why, quietly (the name is already in the channel cell)
                    r.set(gx + V.dpf(2), y + V.dpf(2), W - padX - V.dpf(2), y + rowH - V.dpf(2));
                    fill.setColor(isSel ? accent : (overlay ? 0x14FFFFFF : 0x0DFFFFFF));
                    cv.drawRoundRect(r, V.dpf(8), V.dpf(8), fill);
                    String why = plLoading && Playlist.CC.equals(c.cc) && !c.guide ? Tr.s(R.string.gd_loading_guide)
                            : c.guide ? Tr.s(R.string.gd_no_listing) : Tr.s(R.string.gd_no_guide);
                    txt.setColor(isSel ? V.INK : 0x66FFFFFF);
                    cv.drawText(why, gx + V.dpf(12), y + rowH / 2 + V.dpf(4.5f), txt);
                }
                cv.restore();
            }

            // the now line's head, on top
            if (nowShown) {
                fill.setColor(0xFFFF5A5A);
                cv.drawRect(nx - V.dpf(1), headH - V.dpf(4), nx + V.dpf(1), headH + V.dpf(2), fill);
                cv.drawCircle(nx, headH - V.dpf(4), V.dpf(3.5f), fill);
            }
            // fade the bottom edge
            if (!overlay && bottomFade != null) {
                fill.setShader(bottomFade);
                cv.drawRect(0, H - V.dpf(12), W, H, fill);
                fill.setShader(null);
            }
        }

        private final Set<String> loading = new HashSet<>(), failed = new HashSet<>();

        /** A channel name on one line, or on two smaller ones when it doesn't fit (so "Omroep Braba…" names differ). */
        private void drawName(Canvas cv, String nm, float x, float y, float w, boolean isSel) {
            txt.setColor(isSel ? V.TEXT : 0xD9FFFFFF);
            if (txt.measureText(nm) <= w) {
                cv.drawText(nm, x, y + rowH / 2 + V.dpf(4.5f), txt);
                return;
            }
            float size = txt.getTextSize();
            txt.setTextSize(V.dpf(11.5f));
            int fit = Math.max(1, txt.breakText(nm, true, w, null));
            int cut = fit;
            if (fit < nm.length()) {
                int sp = nm.lastIndexOf(' ', fit);
                if (sp > 0) cut = sp;
            }
            String a = nm.substring(0, cut).trim(), b = nm.substring(cut).trim();
            cv.drawText(a, x, y + rowH / 2 - V.dpf(2), txt);
            txt.setColor(isSel ? 0xD9FFFFFF : 0xA6FFFFFF);
            cv.drawText(TextUtils.ellipsize(b, txt, w, TextUtils.TruncateAt.END).toString(), x, y + rowH / 2 + V.dpf(12), txt);
            txt.setTextSize(size);
        }
    }
}
